package com.clarklevis.dsh.desktop.platform

import com.clarklevis.dsh.shared.gateway.GatewayIdentity
import com.clarklevis.dsh.shared.protocol.GatewayPairingPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.UUID

/** Desktop 专用 JSON 配置：放宽未知字段并保留默认值，与共享层 wire 语义一致。 */
val desktopJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

val desktopPrettyJson = Json(desktopJson) {
    prettyPrint = true
    prettyPrintIndent = "  "
}

object AppPaths {
    fun resolveHome(override: File? = null): File {
        if (override != null) return override
        val env = System.getenv("WHALENESS_DESKTOP_HOME")?.takeIf { it.isNotBlank() }
        if (env != null) return File(env)
        val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
        return if (appData != null) File(appData, "WhalenessDesktop")
        else File(System.getProperty("user.home"), ".whaleness-desktop")
    }
}

/** Windows 使用当前用户 DPAPI 保护 token / device id；其他系统退回 Base64 并显式标记。 */
object DesktopCrypto {
    private val isWindows: Boolean
        get() = System.getProperty("os.name", "").lowercase().contains("win")

    fun encrypt(plain: String): String {
        val bytes = plain.toByteArray(Charsets.UTF_8)
        if (isWindows) {
            val protected = runCatching {
                com.sun.jna.platform.win32.Crypt32Util.cryptProtectData(bytes)
            }.getOrNull()
            if (protected != null) {
                return "dpapi:" + Base64.getEncoder().encodeToString(protected)
            }
        }
        return "b64:" + Base64.getEncoder().encodeToString(bytes)
    }

    fun decrypt(encoded: String): String? = runCatching {
        when {
            encoded.startsWith("dpapi:") -> String(
                com.sun.jna.platform.win32.Crypt32Util.cryptUnprotectData(
                    Base64.getDecoder().decode(encoded.removePrefix("dpapi:"))
                ),
                Charsets.UTF_8
            )
            encoded.startsWith("b64:") -> String(
                Base64.getDecoder().decode(encoded.removePrefix("b64:")),
                Charsets.UTF_8
            )
            else -> null
        }
    }.getOrNull()
}

@Serializable
data class DesktopSettings(
    val theme: String = "system",
    val fontSize: Int = 100,
    val notifications: Boolean = true,
    val sendMode: String = "queue",
    val showReasoning: Boolean = true,
    val showContext: Boolean = true
)

@Serializable
data class DesktopProfile(
    val localId: String,
    val gatewayId: String? = null,
    val gatewayName: String = "DeepSeek Harness",
    val alias: String? = null,
    val endpoints: List<String> = emptyList(),
    val preferredEndpoint: String? = null,
    val recentSuccessfulEndpoints: List<String> = emptyList(),
    val lastConnectedAt: Long? = null,
    val lastWorkspaceId: String? = null
) {
    val displayName: String get() = alias?.takeIf { it.isNotBlank() } ?: gatewayName
}

@Serializable
data class DesktopConfig(
    val version: Int = 1,
    val deviceIdEnc: String? = null,
    val selectedProfileId: String? = null,
    val profiles: List<DesktopProfile> = emptyList(),
    val tokens: Map<String, String> = emptyMap(),
    val settings: DesktopSettings = DesktopSettings()
)

/** 主机档案、设备凭据与设置的本机持久化。所有方法串行访问，磁盘写入使用临时文件 + 原子替换。 */
class DesktopHostStore(homeDir: File? = null) {
    val home: File = AppPaths.resolveHome(homeDir).also { it.mkdirs() }
    private val configFile: File = File(home, "config.json")
    private val cacheDir: File = File(home, "cache").also { it.mkdirs() }
    private var config: DesktopConfig = DesktopConfig()

    init {
        load()
    }

    @Synchronized
    private fun load() {
        config = runCatching {
            if (!configFile.isFile) DesktopConfig()
            else desktopJson.decodeFromString(DesktopConfig.serializer(), configFile.readText(Charsets.UTF_8))
        }.getOrDefault(DesktopConfig())
        if (config.settings.fontSize !in 85..140) {
            config = config.copy(settings = config.settings.copy(fontSize = config.settings.fontSize.coerceIn(85, 140)))
        }
    }

    @Synchronized
    private fun saveLocked() {
        runCatching {
            home.mkdirs()
            val temp = File(home, "config.json.tmp")
            temp.writeText(desktopPrettyJson.encodeToString(DesktopConfig.serializer(), config), Charsets.UTF_8)
            try {
                Files.move(temp.toPath(), configFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Throwable) {
                Files.move(temp.toPath(), configFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    @Synchronized
    fun loadOrCreateDeviceId(): String {
        config.deviceIdEnc?.let(DesktopCrypto::decrypt)?.takeIf { it.isNotBlank() }?.let { return it }
        val value = UUID.randomUUID().toString().lowercase()
        config = config.copy(deviceIdEnc = DesktopCrypto.encrypt(value))
        saveLocked()
        return value
    }

    @Synchronized
    fun profiles(): List<DesktopProfile> = config.profiles

    @Synchronized
    fun profile(localId: String): DesktopProfile? = config.profiles.firstOrNull { it.localId == localId }

    @Synchronized
    fun selectedProfileId(): String? {
        val selected = config.selectedProfileId
        return if (selected != null && profile(selected) != null) selected else config.profiles.firstOrNull()?.localId
    }

    @Synchronized
    fun selectProfile(localId: String?) {
        val valid = localId?.takeIf { profile(it) != null }
        config = config.copy(selectedProfileId = valid)
        saveLocked()
    }

    @Synchronized
    fun settings(): DesktopSettings = config.settings

    @Synchronized
    fun updateSettings(next: DesktopSettings) {
        val clamped = next.copy(
            fontSize = next.fontSize.coerceIn(85, 140),
            theme = next.theme.takeIf { it in setOf("system", "light", "dark") } ?: "system",
            sendMode = next.sendMode.takeIf { it in setOf("queue", "steer") } ?: "queue"
        )
        config = config.copy(settings = clamped)
        saveLocked()
    }

    @Synchronized
    fun upsertProfileFromPairing(payload: GatewayPairingPayload): DesktopProfile {
        val gatewayId = payload.gatewayId?.lowercase()
        val scanned = GatewayIdentity.endpoints(payload)
        val existing = if (gatewayId != null) config.profiles.firstOrNull { it.gatewayId?.lowercase() == gatewayId } else null
        val mergedEndpoints = if (existing != null) GatewayIdentity.mergePairingEndpoints(scanned, existing.endpoints) else scanned
        val profile = existing?.copy(
            gatewayId = gatewayId ?: existing.gatewayId,
            gatewayName = payload.gatewayName?.takeIf { it.isNotBlank() } ?: existing.gatewayName,
            endpoints = mergedEndpoints,
            preferredEndpoint = payload.publicUrl,
            recentSuccessfulEndpoints = emptyList(),
            lastConnectedAt = null
        ) ?: DesktopProfile(
            localId = UUID.randomUUID().toString(),
            gatewayId = gatewayId,
            gatewayName = payload.gatewayName?.takeIf { it.isNotBlank() } ?: "DeepSeek Harness",
            endpoints = mergedEndpoints,
            preferredEndpoint = payload.publicUrl
        )
        config = config.copy(
            profiles = config.profiles.filterNot { it.localId == profile.localId } + profile,
            selectedProfileId = profile.localId
        )
        saveLocked()
        return profile
    }

    @Synchronized
    fun updateProfile(localId: String, transform: (DesktopProfile) -> DesktopProfile): DesktopProfile? {
        val existing = profile(localId) ?: return null
        val updated = transform(existing)
        config = config.copy(profiles = config.profiles.map { if (it.localId == localId) updated else it })
        saveLocked()
        return updated
    }

    fun renameProfile(localId: String, alias: String?): DesktopProfile? =
        updateProfile(localId) { it.copy(alias = alias?.trim()?.takeIf { value -> value.isNotEmpty() }) }

    fun setPreferredEndpoint(localId: String, endpoint: String): DesktopProfile? =
        updateProfile(localId) { profile ->
            if (endpoint in profile.endpoints) profile.copy(preferredEndpoint = endpoint) else profile
        }

    fun updateIdentity(localId: String, gatewayId: String?, gatewayName: String?) {
        updateProfile(localId) { profile ->
            profile.copy(
                gatewayId = gatewayId?.lowercase() ?: profile.gatewayId,
                gatewayName = gatewayName?.takeIf { it.isNotBlank() } ?: profile.gatewayName
            )
        }
    }

    fun recordConnected(localId: String, endpoint: String) {
        updateProfile(localId) { profile ->
            if (endpoint !in profile.endpoints) profile
            else {
                val previous = profile.recentSuccessfulEndpoints.filter { it != endpoint && it in profile.endpoints }
                profile.copy(
                    preferredEndpoint = endpoint,
                    recentSuccessfulEndpoints = (listOf(endpoint) + previous).take(16),
                    lastConnectedAt = System.currentTimeMillis()
                )
            }
        }
    }

    fun updateEndpointState(localId: String, endpoint: String?, workspaceId: String?) {
        updateProfile(localId) { profile ->
            profile.copy(
                preferredEndpoint = endpoint?.takeIf { it in profile.endpoints } ?: profile.preferredEndpoint,
                lastWorkspaceId = if (workspaceId != null) workspaceId else profile.lastWorkspaceId
            )
        }
    }

    @Synchronized
    fun removeProfile(localId: String) {
        val profile = profile(localId)
        val tokens = config.tokens.toMutableMap()
        tokens.remove("profile:$localId")
        profile?.endpoints?.forEach { tokens.remove("endpoint:${normalizeEndpoint(it)}") }
        val remaining = config.profiles.filterNot { it.localId == localId }
        config = config.copy(
            profiles = remaining,
            tokens = tokens,
            selectedProfileId = if (config.selectedProfileId == localId) remaining.firstOrNull()?.localId else config.selectedProfileId
        )
        saveLocked()
    }

    @Synchronized
    fun saveToken(localId: String, token: String) {
        config = config.copy(tokens = config.tokens + ("profile:$localId" to DesktopCrypto.encrypt(token)))
        saveLocked()
    }

    @Synchronized
    fun loadToken(localId: String): String? =
        config.tokens["profile:$localId"]?.let(DesktopCrypto::decrypt)?.takeIf { it.isNotBlank() }

    @Synchronized
    fun hasToken(localId: String): Boolean = loadToken(localId) != null

    @Synchronized
    fun deleteToken(localId: String) {
        val profile = profile(localId)
        val tokens = config.tokens.toMutableMap()
        tokens.remove("profile:$localId")
        profile?.endpoints?.forEach { tokens.remove("endpoint:${normalizeEndpoint(it)}") }
        config = config.copy(tokens = tokens)
        saveLocked()
    }

    @Synchronized
    fun saveEndpointToken(endpoint: String, token: String) {
        config = config.copy(tokens = config.tokens + ("endpoint:${normalizeEndpoint(endpoint)}" to DesktopCrypto.encrypt(token)))
        saveLocked()
    }

    @Synchronized
    fun loadEndpointToken(endpoint: String): String? =
        config.tokens["endpoint:${normalizeEndpoint(endpoint)}"]?.let(DesktopCrypto::decrypt)?.takeIf { it.isNotBlank() }

    @Synchronized
    fun deleteEndpointToken(endpoint: String) {
        config = config.copy(tokens = config.tokens - "endpoint:${normalizeEndpoint(endpoint)}")
        saveLocked()
    }

    @Synchronized
    fun profileForEndpoint(endpoint: String): DesktopProfile? {
        val normalized = normalizeEndpoint(endpoint)
        return config.profiles.firstOrNull { profile ->
            normalizeEndpoint(profile.preferredEndpoint.orEmpty()) == normalized ||
                profile.endpoints.any { normalizeEndpoint(it) == normalized }
        }
    }

    fun attachmentCacheDir(): File = File(cacheDir, "attachments").also { it.mkdirs() }

    private fun normalizeEndpoint(endpoint: String): String = endpoint.trim().trimEnd('/')
}

/** 按主机隔离的偏好视图：Runtime 通过它读写 endpoint / selectedWorkspace，并持久化到主机档案。 */
class DesktopGatewayPreferences(
    private val store: DesktopHostStore,
    private val profileId: String
) : com.clarklevis.dsh.shared.platform.GatewayPreferences {
    private val initialState: com.clarklevis.dsh.shared.platform.GatewayPreferencesSnapshot = run {
        val profile = store.profile(profileId)
        com.clarklevis.dsh.shared.platform.GatewayPreferencesSnapshot(
            endpoint = profile?.preferredEndpoint
                ?: profile?.endpoints?.firstOrNull()
                ?: "ws://127.0.0.1:3080/ws/mobile",
            selectedWorkspaceId = profile?.lastWorkspaceId,
            automaticallyConnect = true
        )
    }
    private val state = MutableStateFlow(initialState)

    override val snapshots: Flow<com.clarklevis.dsh.shared.platform.GatewayPreferencesSnapshot> = state

    override suspend fun load(): com.clarklevis.dsh.shared.platform.GatewayPreferencesSnapshot = state.value

    override suspend fun update(snapshot: com.clarklevis.dsh.shared.platform.GatewayPreferencesSnapshot) {
        val next = snapshot.copy(automaticallyConnect = true)
        state.value = next
        store.updateEndpointState(profileId, next.endpoint, next.selectedWorkspaceId)
    }
}

/** Runtime 以 endpoint 为索引读写凭据；桌面端将其映射到主机档案，并按 endpoint 回退。 */
class DesktopGatewayCredentialStore(
    private val store: DesktopHostStore
) : com.clarklevis.dsh.shared.platform.GatewayCredentialStore {
    override suspend fun loadOrCreateDeviceId(): String = store.loadOrCreateDeviceId()

    override suspend fun loadToken(endpoint: String): String? {
        val profile = store.profileForEndpoint(endpoint)
        return if (profile != null) store.loadToken(profile.localId) else store.loadEndpointToken(endpoint)
    }

    override suspend fun saveToken(endpoint: String, token: String) {
        require(token.isNotBlank()) { "token must not be blank" }
        val profile = store.profileForEndpoint(endpoint)
        if (profile != null) store.saveToken(profile.localId, token) else store.saveEndpointToken(endpoint, token)
    }

    override suspend fun deleteToken(endpoint: String) {
        val profile = store.profileForEndpoint(endpoint)
        if (profile != null) store.deleteToken(profile.localId) else store.deleteEndpointToken(endpoint)
    }
}
