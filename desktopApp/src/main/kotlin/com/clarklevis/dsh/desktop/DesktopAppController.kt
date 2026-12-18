package com.clarklevis.dsh.desktop

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.clarklevis.dsh.desktop.platform.DesktopAttachmentCache
import com.clarklevis.dsh.desktop.platform.DesktopClock
import com.clarklevis.dsh.desktop.platform.DesktopGatewayCredentialStore
import com.clarklevis.dsh.desktop.platform.DesktopGatewayPreferences
import com.clarklevis.dsh.desktop.platform.DesktopGatewayTransport
import com.clarklevis.dsh.desktop.platform.DesktopHostStore
import com.clarklevis.dsh.desktop.platform.DesktopImageProcessing
import com.clarklevis.dsh.desktop.platform.DesktopImages
import com.clarklevis.dsh.desktop.platform.DesktopNetworkMonitor
import com.clarklevis.dsh.desktop.platform.DesktopNotifier
import com.clarklevis.dsh.desktop.platform.DesktopPreviewFiles
import com.clarklevis.dsh.desktop.platform.DesktopProfile
import com.clarklevis.dsh.desktop.platform.DesktopSettings
import com.clarklevis.dsh.desktop.platform.DesktopUploadFiles
import com.clarklevis.dsh.desktop.platform.DesktopWorkspacePreviews
import com.clarklevis.dsh.desktop.platform.WorkspaceFilePreview
import com.clarklevis.dsh.desktop.platform.desktopJson
import com.clarklevis.dsh.desktop.util.pickSaveFile
import okhttp3.OkHttpClient
import okhttp3.Request
import com.clarklevis.dsh.shared.domain.SessionListAction
import com.clarklevis.dsh.shared.domain.SessionListLabels
import com.clarklevis.dsh.shared.domain.SessionListReducer
import com.clarklevis.dsh.shared.domain.SessionListState
import com.clarklevis.dsh.shared.domain.SessionSummary
import com.clarklevis.dsh.shared.facade.SharedPluginToggle
import com.clarklevis.dsh.shared.facade.SharedFileUploadStore
import com.clarklevis.dsh.shared.facade.MarkdownImageReferences
import com.clarklevis.dsh.shared.facade.SharedTurnBoundary
import com.clarklevis.dsh.shared.facade.SharedTurnTimingStore
import com.clarklevis.dsh.shared.facade.SharedWorkspaceFileSnapshot
import com.clarklevis.dsh.shared.facade.SharedWorkspaceFileStore
import com.clarklevis.dsh.shared.facade.SharedWorkspaceFileTransition
import com.clarklevis.dsh.shared.facade.SharedApprovalEffect
import com.clarklevis.dsh.shared.facade.SharedApprovalResult
import com.clarklevis.dsh.shared.facade.SharedApprovalSnapshot
import com.clarklevis.dsh.shared.facade.SharedApprovalStore
import com.clarklevis.dsh.shared.facade.SharedQuestionEffect
import com.clarklevis.dsh.shared.facade.SharedQuestionResult
import com.clarklevis.dsh.shared.facade.SharedQuestionSnapshot
import com.clarklevis.dsh.shared.facade.SharedQuestionStore
import com.clarklevis.dsh.shared.facade.SharedQueueItem
import com.clarklevis.dsh.shared.facade.SharedQueueSnapshot
import com.clarklevis.dsh.shared.facade.SharedQueueStore
import com.clarklevis.dsh.shared.facade.SharedSessionAgentPresetSnapshot
import com.clarklevis.dsh.shared.facade.SharedSessionAgentPresetStore
import com.clarklevis.dsh.shared.facade.SharedSessionAgentPresetTransition
import com.clarklevis.dsh.shared.facade.SharedSlashCommandSnapshot
import com.clarklevis.dsh.shared.facade.SharedSlashCommandStore
import com.clarklevis.dsh.shared.facade.SharedSlashCommandTransition
import com.clarklevis.dsh.shared.facade.SharedUploadDraft
import com.clarklevis.dsh.shared.facade.SharedUploadTransition
import com.clarklevis.dsh.shared.facade.SharedWorkspaceChangesSnapshot
import com.clarklevis.dsh.shared.facade.SharedWorkspaceChangesStore
import com.clarklevis.dsh.shared.facade.SharedWorkspaceChangesTransition
import com.clarklevis.dsh.shared.gateway.GatewayConnectionState
import com.clarklevis.dsh.shared.gateway.GatewayOutgoingImage
import com.clarklevis.dsh.shared.gateway.GatewayPairingPayloadException
import com.clarklevis.dsh.shared.gateway.GatewayPairingPayloadParser
import com.clarklevis.dsh.shared.gateway.GatewayRequest
import com.clarklevis.dsh.shared.gateway.GatewayRequestLanePolicy
import com.clarklevis.dsh.shared.gateway.GatewayRequests
import com.clarklevis.dsh.shared.gateway.GatewayRuntime
import com.clarklevis.dsh.shared.gateway.GatewayRuntimeEvent
import com.clarklevis.dsh.shared.gateway.GatewayRuntimeState
import com.clarklevis.dsh.shared.gateway.SplitGatewayTransport
import com.clarklevis.dsh.shared.i18n.UiMessage
import com.clarklevis.dsh.shared.i18n.UiMessageException
import com.clarklevis.dsh.shared.projection.ConversationItem
import com.clarklevis.dsh.shared.projection.ConversationProjectionLabels
import com.clarklevis.dsh.shared.projection.ConversationProjector
import com.clarklevis.dsh.shared.protocol.GatewayAgentPreset
import com.clarklevis.dsh.shared.protocol.GatewayApprovalOutcome
import com.clarklevis.dsh.shared.protocol.GatewayContextSnapshot
import com.clarklevis.dsh.shared.protocol.GatewayDirectoryItem
import com.clarklevis.dsh.shared.protocol.GatewayEvent
import com.clarklevis.dsh.shared.protocol.GatewayFrame
import com.clarklevis.dsh.shared.protocol.GatewayHostSnapshot
import com.clarklevis.dsh.shared.protocol.GatewayImageAttachment
import com.clarklevis.dsh.shared.protocol.GatewayModelCatalog
import com.clarklevis.dsh.shared.protocol.GatewayModelGroup
import com.clarklevis.dsh.shared.protocol.GatewayModelSelection
import com.clarklevis.dsh.shared.protocol.GatewayPendingApprovalRequest
import com.clarklevis.dsh.shared.protocol.GatewayPendingQuestionRequest
import com.clarklevis.dsh.shared.protocol.GatewayQuestionAnswer
import com.clarklevis.dsh.shared.protocol.GatewayQuoteTextParts
import com.clarklevis.dsh.shared.protocol.GatewaySearchItem
import com.clarklevis.dsh.shared.projection.TrajectoryNode
import com.clarklevis.dsh.shared.projection.TrajectoryProjection

import com.clarklevis.dsh.shared.protocol.GatewaySessionPermissions
import com.clarklevis.dsh.shared.protocol.GatewaySessionStatsSnapshot
import com.clarklevis.dsh.shared.protocol.GatewaySessionSummary
import com.clarklevis.dsh.shared.protocol.GatewaySessionTokenUsage
import com.clarklevis.dsh.shared.protocol.GatewayWorkspace
import com.clarklevis.dsh.shared.protocol.JsonValue
import com.clarklevis.dsh.shared.protocol.SessionEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.TreeMap
import java.util.UUID

data class ProfileUi(
    val profile: DesktopProfile,
    val hasToken: Boolean
)

data class ToastMessage(
    val id: Long,
    val text: String,
    val kind: String = "info"
)

data class PendingImage(
    val name: String,
    val mediaType: String,
    val bytes: Long,
    val base64: String
)

data class ModelChoice(
    val provider: String,
    val model: String,
    val effort: String?
)

data class InfoState(
    val sessionId: String? = null,
    val modelsLoading: Boolean = false,
    val modelsError: String? = null,
    val modelCatalog: GatewayModelCatalog? = null,
    val modelSelection: ModelChoice? = null,
    val permissionsLoading: Boolean = false,
    val permissionsError: String? = null,
    val permissions: GatewaySessionPermissions? = null,
    val usageLoading: Boolean = false,
    val usageError: String? = null,
    val context: GatewayContextSnapshot? = null,
    val stats: GatewaySessionStatsSnapshot? = null
)

data class ConversationUi(
    val sessionId: String? = null,
    val items: List<ConversationItem> = emptyList(),
    val loading: Boolean = false,
    val loadingOlder: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
    val running: Boolean = false,
    val pendingSending: Boolean = false,
    val version: Long = 0
)

sealed interface AppModal {
    data class Hosts(val error: String = "") : AppModal
    data class NewSession(
        val workspaceId: String?,
        val requestId: String? = null,
        val creating: Boolean = false,
        val error: String = "",
        val browserOpen: Boolean = false
    ) : AppModal
    data class RenameSession(val sessionId: String, val value: String, val error: String = "") : AppModal
    data class RenameProfile(val profileId: String, val value: String, val error: String = "") : AppModal
    data class Settings(val dummy: Unit = Unit) : AppModal
    data class Trajectory(val sessionId: String) : AppModal
    data class WorkspaceChanges(val sessionId: String) : AppModal
    data class WorkspaceFiles(val sessionId: String) : AppModal
    data class Gallery(
        val sessionId: String,
        val images: List<GatewayImageAttachment>,
        val index: Int,
        val returnToGallery: Boolean = false
    ) : AppModal
    data class SessionGallery(val sessionId: String) : AppModal
    data class ImagePreview(val bitmap: ImageBitmap) : AppModal
    data class Plugins(val dummy: Unit = Unit) : AppModal
    data class PluginDetail(val name: String) : AppModal
    data class Schedules(val dummy: Unit = Unit) : AppModal
    data class ScheduleEdit(val task: DesktopScheduledTask? = null, val error: String = "") : AppModal
}

data class WorkspaceDirectoryBrowserState(
    val open: Boolean = false,
    val path: String? = null,
    val home: String? = null,
    val crumbs: List<GatewayDirectoryItem> = emptyList(),
    val entries: List<GatewayDirectoryItem> = emptyList(),
    val loading: Boolean = false,
    val creatingDirectory: Boolean = false,
    val creatingWorkspace: Boolean = false,
    val error: String? = null,
    val createdDirectoryPath: String? = null,
    val createdWorkspacePath: String? = null
)

private class MarkdownImageTask(
    val sessionId: String,
    val source: String,
    val key: String,
    val store: SharedWorkspaceFileStore,
    val buffer: ByteArrayOutputStream = ByteArrayOutputStream()
) {
    val requestIds = mutableSetOf<String>()
    var failed = false
}

private data class PendingSend(
    val requestId: String,
    val sessionId: String,
    val text: String,
    val images: List<PendingImage>,
    val time: Long
)

private data class PendingCreate(
    val workspaceId: String?,
    val timeout: Job
)

private val SESSION_LABELS = SessionListLabels(
    newSessionTitle = "新会话",
    remoteSessionPrefix = "会话 ",
    blankSessionPrefix = "新会话 "
)

private fun desktopBlankTitle(sessionId: String): String =
    "新会话 " + sessionId.removePrefix("session-").take(8)

private val PROJECTION_LABELS = ConversationProjectionLabels(
    userMessage = "你",
    context = "上下文 · ",
    streamingAssistant = "DeepSeek · 输出中",
    streamingReasoning = "思考中",
    finalAssistant = "DeepSeek",
    finalReasoning = "思考过程",
    assemblingTool = "工具调用",
    toolResultDone = "工具结果",
    toolResultFailed = "工具失败",
    commandRunning = "运行中…",
    commandCompacting = "正在压缩上下文…",
    commandCompleted = "已完成",
    commandFailed = "执行失败",
    compactedHistory = "已压缩 {items} 条上下文记录（约 {tokens} tokens）",
    interrupted = "生成已中断",
    modelAttemptFailed = "模型请求失败",
    modelRetrying = "正在重试模型请求",
    modelRetried = "模型请求已重试",
    generationFailed = "生成失败",
    generationCancelled = "生成已取消",
    outputTruncated = "输出已截断，仅显示开头和结尾"
)

private class SessionConversation(val sessionId: String) {
    val events = TreeMap<Int, SessionEvent>()
    val projector = ConversationProjector(PROJECTION_LABELS)
    var items: List<ConversationItem> = emptyList()
    var loaded = false
    var loading = false
    var loadingOlder = false
    var hasMore = false
    var nextBeforeSeq: Int? = null
    var historyFormatVersion: Int? = null
    var error: String? = null
    var running = false
    var subscribed = false
    val pendingSends = mutableListOf<PendingSend>()
    var pendingSending = false

    fun rebuild() {
        projector.rebuild(events.values.toList())
        items = projector.items
    }
}

private class ActiveRuntime(
    val profileId: String,
    val runtime: GatewayRuntime,
    val runtimeScope: CoroutineScope
) {
    var jobs: Job? = null
}

/**
 * 桌面端状态与动作入口：网络、凭据、会话目录、会话控制与对话投影全部由共享 KMP 层提供，
 * 本类只负责平台 I/O 编排、草稿/弹窗/图片等桌面 UI 状态。
 */
@Stable
class DesktopAppController(
    private val hostStore: DesktopHostStore = DesktopHostStore(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val deviceName: String = defaultDeviceName()
) {
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val notifier = DesktopNotifier()
    private val questionStore = SharedQuestionStore()
    private val approvalStore = SharedApprovalStore()
    private val queueStore = SharedQueueStore()
    private val slashStore = SharedSlashCommandStore()
    private val presetStore = SharedSessionAgentPresetStore()
    private val changesStore = SharedWorkspaceChangesStore()
    private val uploadStore = SharedFileUploadStore()
    private val uploadFiles = DesktopUploadFiles(hostStore.home)
    private val turnTimingStore = SharedTurnTimingStore()
    private val diagnosticsLog = ArrayDeque<String>()
    private val uploadTimeouts = mutableMapOf<String, Job>()
    private val workspaceFileStore = SharedWorkspaceFileStore()
    private val previewFiles = DesktopPreviewFiles(hostStore.home)
    private val httpClient = OkHttpClient()
    private val markdownReferences = mutableMapOf<String, Map<String, GatewayImageAttachment>>()
    private val markdownImageTasks = mutableMapOf<String, MarkdownImageTask>()
    private val markdownAttachmentWaiters = mutableMapOf<String, MutableSet<String>>()
    private var activeWorkspaceTransferId: String? = null
    private var workspaceFileDownloadDest: File? = null
    private var pendingDirectoryParent: String? = null
    private var pendingWorkspaceDirectoryParent: String? = null
    private var pluginCatalogRequestId: String? = null
    private var pluginToggle: SharedPluginToggle? = null
    private var pluginToggleRequestId: String? = null
    private var pluginDetailRequestId: String? = null
    private var pluginVersionsRequestId: String? = null
    private var pluginUpdateRequestId: String? = null
    private var scheduleListRequestId: String? = null
    private var scheduleMutationRequestId: String? = null
    private var scheduleMutationKind: String? = null
    private var uploadConnectionKey: String? = null
    private var uploadSessionId: String? = null
    private var uploadContext: String = UUID.randomUUID().toString()
    private val conversations = mutableMapOf<String, SessionConversation>()
    private val drafts = mutableMapOf<String, String>()
    private val imagesBySession = mutableMapOf<String, List<PendingImage>>()
    private val pendingCreates = mutableMapOf<String, PendingCreate>()
    private val imageRequests = mutableSetOf<String>()
    private var currentRuntime: ActiveRuntime? = null
    private var pendingHistorySessionId: String? = null
    private var restoreSessionId: String? = null
    private var lastToastText: String = ""
    private var lastToastAt: Long = 0L
    private var toastSequence: Long = 0L
    private var conversationVersion: Long = 0L
    private var lastNotifiedError: String? = null
    private var lastConversationUiSyncAt: Long = 0L
    private var streamingUiFlushJob: Job? = null
    private var conversationUiDirty: Boolean = false
    private var searchJob: Job? = null

    /* ----------------------------- observable state ----------------------------- */

    var profiles by mutableStateOf<List<ProfileUi>>(emptyList())
        private set
    var selectedProfileId by mutableStateOf<String?>(null)
        private set
    var activeProfileId by mutableStateOf<String?>(null)
        private set
    var settings by mutableStateOf(DesktopSettings())
        private set
    var gatewayState by mutableStateOf(GatewayRuntimeState())
        private set
    var pairingBusy by mutableStateOf(false)
        private set
    var pairDraft by mutableStateOf("")
    var pairError by mutableStateOf<String?>(null)
        private set
    var workspaceList by mutableStateOf<List<GatewayWorkspace>>(emptyList())
        private set
    var workspacesLoaded by mutableStateOf(false)
        private set
    var sessionsLoaded by mutableStateOf(false)
        private set
    var sessionListState by mutableStateOf(SessionListState())
        private set
    var hostSnapshot by mutableStateOf<GatewayHostSnapshot?>(null)
        private set
    var questions by mutableStateOf(SharedQuestionSnapshot())
        private set
    var approvals by mutableStateOf(SharedApprovalSnapshot())
        private set
    var conversationUi by mutableStateOf(ConversationUi())
        private set
    var info by mutableStateOf(InfoState())
        private set
    var infoOpen by mutableStateOf(false)
        private set
    var modal by mutableStateOf<AppModal?>(null)
        private set
    var searchQuery by mutableStateOf("")
        private set
    var pinnedSessionIds by mutableStateOf<List<String>>(emptyList())
        private set
    var queueSnapshot by mutableStateOf(SharedQueueSnapshot())
        private set
    var remoteSearchResults by mutableStateOf<List<GatewaySearchItem>>(emptyList())
        private set
    var slashSnapshot by mutableStateOf(SharedSlashCommandSnapshot())
        private set
    var presetSnapshot by mutableStateOf(SharedSessionAgentPresetSnapshot())
        private set
    var workspaceChanges by mutableStateOf(SharedWorkspaceChangesSnapshot())
        private set
    var uploadDrafts by mutableStateOf<List<SharedUploadDraft>>(emptyList())
        private set
    var uploadPreparing by mutableStateOf(false)
        private set
    val uploadSupported: Boolean get() = isConnected && "file-upload-v1" in gatewayState.capabilities
    val uploadCanSend: Boolean get() = !uploadPreparing && uploadDrafts.isNotEmpty() && uploadStore.canSend()
    val uploadReady: Boolean get() = uploadDrafts.isEmpty() || uploadCanSend
    var workspaceFiles by mutableStateOf(SharedWorkspaceFileSnapshot())
        private set
    var workspaceFilePreview by mutableStateOf<WorkspaceFilePreview?>(null)
        private set
    var workspaceFilePreviewError by mutableStateOf<String?>(null)
        private set
    var workspaceFileOpening by mutableStateOf<String?>(null)
        private set
    var workspaceFileDownloading by mutableStateOf<String?>(null)
        private set
    var directoryBrowser by mutableStateOf(WorkspaceDirectoryBrowserState())
        private set
    val markdownImages = mutableStateMapOf<String, ImageBitmap>()
    val markdownImageFailed = mutableStateMapOf<String, Boolean>()
    var pluginCatalog by mutableStateOf<DesktopPluginCatalog?>(null)
        private set
    var pluginsLoading by mutableStateOf(false)
        private set
    var pluginsError by mutableStateOf<String?>(null)
        private set
    var pluginNotice by mutableStateOf<String?>(null)
        private set
    var pluginPendingName by mutableStateOf<String?>(null)
        private set
    var pluginDetailLoading by mutableStateOf(false)
        private set
    var pluginDetail by mutableStateOf<JsonValue?>(null)
        private set
    var pluginVersions by mutableStateOf<JsonValue?>(null)
        private set
    var pluginUpdating by mutableStateOf(false)
        private set
    var pluginUpdateStep by mutableStateOf<String?>(null)
        private set
    var pluginUpdateLogs by mutableStateOf<List<String>>(emptyList())
        private set
    var pluginUpdateResult by mutableStateOf<JsonValue?>(null)
        private set
    var scheduledTasks by mutableStateOf<List<DesktopScheduledTask>>(emptyList())
        private set
    var scheduledTasksLoading by mutableStateOf(false)
        private set
    var scheduledTasksError by mutableStateOf<String?>(null)
        private set
    var scheduledTasksTotal by mutableStateOf(0)
        private set
    var scheduleActiveFilter by mutableStateOf<Boolean?>(null)
        private set
    var scheduleMutationPending by mutableStateOf(false)
        private set
    var scheduleNotice by mutableStateOf<String?>(null)
        private set
    var composerText by mutableStateOf("")
    var pendingImages by mutableStateOf<List<PendingImage>>(emptyList())
        private set

    val images = mutableStateMapOf<String, ImageBitmap>()
    val imageFailed = mutableStateMapOf<String, Boolean>()
    val toasts = mutableStateListOf<ToastMessage>()

    val selectedSessionId: String? get() = sessionListState.selectedSessionId
    val isConnected: Boolean get() = gatewayState.connection == GatewayConnectionState.CONNECTED
    val activeProfile: ProfileUi?
        get() = profiles.firstOrNull { it.profile.localId == activeProfileId }
            ?: profiles.firstOrNull { it.profile.localId == selectedProfileId }
    val visibleSessions: List<SessionSummary>
        get() = sessionListState.sessions.filter { it.isVisibleInHistory && it.id !in sessionListState.archivedSessionIds }

    init {
        refreshProfiles()
        settings = hostStore.settings()
        questionStore.snapshot().snapshotJson?.let { decodeQuestions(it) }
        approvalStore.snapshot().snapshotJson?.let { decodeApprovals(it) }
        slashSnapshot = slashStore.snapshot()
        presetSnapshot = presetStore.snapshot()
        workspaceChanges = changesStore.snapshot()
    }

    /* ----------------------------- lifecycle ----------------------------- */

    fun autoConnectIfNeeded() {
        if (currentRuntime != null) return
        val profileId = selectedProfileId ?: selectedProfileId() ?: return
        if (profiles.any { it.profile.localId == profileId && it.hasToken }) {
            connectProfile(profileId)
        }
    }

    private fun selectedProfileId(): String? {
        val selected = hostStore.selectedProfileId()
        if (profiles.none { it.profile.localId == selected }) return null
        return selected
    }

    private fun refreshProfiles() {
        profiles = hostStore.profiles().map { ProfileUi(it, hostStore.hasToken(it.localId)) }
        selectedProfileId = hostStore.selectedProfileId()
    }

    fun dispose() {
        currentRuntime?.let { active ->
            active.jobs?.cancel()
            active.runtimeScope.cancel()
        }
        currentRuntime = null
        notifier.dispose()
        scope.cancel()
    }

    /* ----------------------------- toasts ----------------------------- */

    fun toast(message: String, kind: String = "info", timeoutMs: Long = 4200) {
        diag("[toast:$kind] $message")
        val now = System.currentTimeMillis()
        if (message == lastToastText && now - lastToastAt < 900) return
        lastToastText = message
        lastToastAt = now
        val id = ++toastSequence
        toasts.add(ToastMessage(id, message, kind))
        while (toasts.size > 5) toasts.removeAt(0)
        scope.launch {
            delay(timeoutMs)
            toasts.removeAll { it.id == id }
        }
    }

    fun dismissToast(id: Long) {
        toasts.removeAll { it.id == id }
    }

    /* ----------------------------- runtime management ----------------------------- */

    fun submitPair(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            pairError = "请粘贴配对内容"
            return
        }
        val payload = try {
            GatewayPairingPayloadParser.parse(trimmed, System.currentTimeMillis())
        } catch (error: GatewayPairingPayloadException) {
            pairError = uiMessageText(error.uiMessage)
            return
        } catch (_: Throwable) {
            pairError = "配对内容无效"
            return
        }
        pairError = null
        val profile = try {
            hostStore.upsertProfileFromPairing(payload)
        } catch (error: GatewayPairingPayloadException) {
            pairError = uiMessageText(error.uiMessage)
            return
        } catch (_: Throwable) {
            pairError = "无法保存主机信息"
            return
        }
        pairDraft = ""
        if (modal is AppModal.Hosts) modal = null
        refreshProfiles()
        startRuntime(profile, pairingPayload = trimmed)
    }

    fun updatePairDraft(value: String) {
        pairDraft = value
        if (pairError != null) pairError = null
    }

    fun connectProfile(profileId: String) {
        val profile = hostStore.profile(profileId)
        if (profile == null) {
            toast("主机不存在，可能已被删除", "error")
            return
        }
        if (!hostStore.hasToken(profileId)) {
            toast("该主机缺少设备凭据，请重新配对", "error")
            return
        }
        val endpoint = profile.preferredEndpoint?.takeIf { it in profile.endpoints } ?: profile.endpoints.firstOrNull()
        if (endpoint == null) {
            toast("该主机没有可用的网关地址，请重新配对", "error")
            return
        }
        hostStore.selectProfile(profileId)
        refreshProfiles()
        startRuntime(profile, pairingPayload = null)
    }

    private fun startRuntime(profile: DesktopProfile, pairingPayload: String?) {
        stopCurrentRuntime()
        resetGatewayData()
        activeProfileId = profile.localId
        selectedProfileId = profile.localId
        pairingBusy = pairingPayload != null
        val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val preferences = DesktopGatewayPreferences(hostStore, profile.localId)
        val credentials = DesktopGatewayCredentialStore(hostStore)
        val runtime = GatewayRuntime(
            transport = SplitGatewayTransport(
                DesktopGatewayTransport(deviceName),
                DesktopGatewayTransport(deviceName)
            ),
            preferences = preferences,
            credentials = credentials,
            attachmentCache = DesktopAttachmentCache(hostStore.home),
            networkMonitor = DesktopNetworkMonitor,
            clock = DesktopClock,
            scope = runtimeScope,
            frameDecodingDispatcher = Dispatchers.Default,
            expectedGatewayId = profile.gatewayId,
            trustedEndpoints = profile.endpoints,
            onIdentity = { frame, _ ->
                val gatewayId = frame.gatewayId
                val gatewayName = frame.gatewayName
                if (!gatewayId.isNullOrBlank() || !gatewayName.isNullOrBlank()) {
                    hostStore.updateIdentity(profile.localId, gatewayId, gatewayName)
                    scope.launch { refreshProfiles() }
                }
            }
        )
        val active = ActiveRuntime(profile.localId, runtime, runtimeScope)
        currentRuntime = active
        active.jobs = scope.launch {
            launch {
                runtime.state.collect { state ->
                    if (currentRuntime === active) onGatewayState(state)
                }
            }
            launch {
                runtime.events.collect { event ->
                    if (currentRuntime === active) handleRuntimeEvent(active, event)
                }
            }
            launch {
                runtime.conversationEvents.collect { event ->
                    if (currentRuntime === active) handleRuntimeEvent(active, event)
                }
            }
        }
        scope.launch {
            val result = runCatching {
                if (pairingPayload != null) {
                    runtime.pair(pairingPayload)
                } else {
                    val endpoint = profile.preferredEndpoint?.takeIf { it in profile.endpoints } ?: profile.endpoints.firstOrNull()
                        ?: throw IllegalStateException("no-endpoint")
                    runtime.connect(endpoint)
                }
            }
            pairingBusy = false
            result.exceptionOrNull()?.let { error ->
                if (error is CancellationException) throw error
                toast(errorMessage(error), "error")
            }
        }
    }

    private fun stopCurrentRuntime() {
        val old = currentRuntime ?: return
        currentRuntime = null
        old.jobs?.cancel()
        scope.launch {
            runCatching { old.runtime.disconnect() }
            old.runtimeScope.cancel()
        }
    }

    fun disconnectActive() {
        restoreSessionId = null
        val active = currentRuntime
        if (active == null) {
            resetGatewayData()
            return
        }
        scope.launch {
            runCatching { active.runtime.disconnect() }
            active.runtimeScope.cancel()
            active.jobs?.cancel()
            if (currentRuntime === active) currentRuntime = null
            pairingBusy = false
            activeProfileId = null
            resetGatewayData()
            gatewayState = gatewayState.copy(connection = GatewayConnectionState.DISCONNECTED, endpoint = null, lastError = null)
        }
    }

    fun reconnectActive() {
        val active = currentRuntime
        if (active == null) {
            activeProfile?.let { connectProfile(it.profile.localId) }
            return
        }
        val endpoint = gatewayState.endpoint
            ?: hostStore.profile(active.profileId)?.preferredEndpoint
            ?: return
        lastNotifiedError = null
        scope.launch {
            runCatching { active.runtime.connect(endpoint) }.onFailure { toast(errorMessage(it), "error") }
        }
    }

    private fun onGatewayState(next: GatewayRuntimeState) {
        val previous = gatewayState
        if (previous == next) return
        gatewayState = next
        if (previous.connection != next.connection) {
            diag("connection ${previous.connection} -> ${next.connection} endpoint=${next.endpoint ?: "-"} error=${next.lastError ?: "-"}")
        }
        // Runtime 会直接消费 session-pins 快照并放进 GatewayRuntimeState.pinnedSessionIds。
        next.pinnedSessionIds?.let { ids ->
            if (ids != pinnedSessionIds) pinnedSessionIds = ids
        }
        val active = currentRuntime
        if (next.connection == GatewayConnectionState.CONNECTED && previous.connection != GatewayConnectionState.CONNECTED) {
            lastNotifiedError = null
            restoreQuestionStateFresh()
            queueStore.reset()
            queueSnapshot = queueStore.snapshot()
            pinnedSessionIds = emptyList()
            uploadConnectionKey = UUID.randomUUID().toString()
            refreshUploadBinding()
            if (searchQuery.isNotBlank()) {
                updateSearchQuery(searchQuery)
            }
            workspacesLoaded = false
            sessionsLoaded = false
            workspaceList = emptyList()
            hostSnapshot = null
            sessionsLoaded = false
            if (active != null) {
                scope.launch {
                    runCatching {
                        active.runtime.sendRequest(GatewayRequests.simple("workspaces"))
                        active.runtime.sendRequest(GatewayRequests.simple("sessions"))
                        active.runtime.sendRequest(GatewayRequests.simple("host"))
                    }
                }
                next.endpoint?.let { endpoint ->
                    hostStore.recordConnected(active.profileId, endpoint)
                    refreshProfiles()
                }
            }
        } else if (previous.connection == GatewayConnectionState.CONNECTED && next.connection != GatewayConnectionState.CONNECTED) {
            if (selectedSessionId != null) restoreSessionId = selectedSessionId
            resetGatewayData()
            if (next.connection == GatewayConnectionState.FAILED) {
                notifyFailure(next)
            } else if (next.connection == GatewayConnectionState.DISCONNECTED) {
                activeProfileId = null
                restoreSessionId = null
            }
            refreshProfiles()
        } else if (next.connection == GatewayConnectionState.FAILED && previous.connection != GatewayConnectionState.FAILED) {
            notifyFailure(next)
            refreshProfiles()
        } else if (next.connection == GatewayConnectionState.DISCONNECTED && previous.connection != GatewayConnectionState.DISCONNECTED) {
            if (previous.connection != GatewayConnectionState.CONNECTED) {
                activeProfileId = null
                resetGatewayData()
            }
            refreshProfiles()
        }
    }

    private fun notifyFailure(state: GatewayRuntimeState) {
        val code = state.lastError ?: return
        if (lastNotifiedError == code) return
        lastNotifiedError = code
        toast(
            if (code == "authentication-required") {
                "鉴权失败：设备凭据无效或已过期，请重新配对"
            } else {
                failureMessage(code)
            },
            "error",
            6200
        )
    }

    private fun restoreQuestionStateFresh() {
        val q = questionStore.reset()
        if (q.snapshotJson != null) decodeQuestions(q.snapshotJson!!) else questions = SharedQuestionSnapshot()
        val a = approvalStore.reset()
        if (a.snapshotJson != null) decodeApprovals(a.snapshotJson!!) else approvals = SharedApprovalSnapshot()
    }

    private fun resetGatewayData() {
        streamingUiFlushJob?.cancel()
        streamingUiFlushJob = null
        conversationUiDirty = false
        searchJob?.cancel()
        searchJob = null
        remoteSearchResults = emptyList()
        queueSnapshot = queueStore.reset()
        pinnedSessionIds = emptyList()
        sessionListState = SessionListState()
        workspaceList = emptyList()
        workspacesLoaded = false
        sessionsLoaded = false
        hostSnapshot = null
        conversations.keys.forEach { turnTimingStore.clear(it) }
        conversations.clear()
        conversationUi = ConversationUi()
        images.clear()
        imageFailed.clear()
        imageRequests.clear()
        infoOpen = false
        info = InfoState()
        pendingHistorySessionId = null
        composerText = ""
        pendingImages = emptyList()
        pendingCreates.values.forEach { it.timeout.cancel() }
        pendingCreates.clear()
        if (modal is AppModal.NewSession || modal is AppModal.RenameSession ||
            modal is AppModal.WorkspaceChanges || modal is AppModal.Trajectory ||
            modal is AppModal.WorkspaceFiles || modal is AppModal.Gallery || modal is AppModal.SessionGallery ||
            modal is AppModal.Plugins || modal is AppModal.PluginDetail ||
            modal is AppModal.Schedules || modal is AppModal.ScheduleEdit
        ) modal = null
        activeWorkspaceTransferId?.let { previewFiles.discard(it) }
        activeWorkspaceTransferId = null
        workspaceFileStore.cancel()
        workspaceFiles = SharedWorkspaceFileSnapshot()
        workspaceFilePreview = null
        workspaceFilePreviewError = null
        workspaceFileOpening = null
        workspaceFileDownloading = null
        workspaceFileDownloadDest = null
        pendingDirectoryParent = null
        pendingWorkspaceDirectoryParent = null
        directoryBrowser = WorkspaceDirectoryBrowserState()
        markdownReferences.clear()
        markdownImageTasks.values.forEach { task -> task.store.cancel(); task.failed = true }
        markdownImageTasks.clear()
        markdownAttachmentWaiters.clear()
        markdownImages.clear()
        markdownImageFailed.clear()
        pluginCatalogRequestId = null
        pluginToggle = null
        pluginToggleRequestId = null
        pluginDetailRequestId = null
        pluginVersionsRequestId = null
        pluginUpdateRequestId = null
        pluginCatalog = null
        pluginsLoading = false
        pluginsError = null
        pluginNotice = null
        pluginPendingName = null
        pluginDetail = null
        pluginDetailLoading = false
        pluginVersions = null
        pluginUpdating = false
        pluginUpdateStep = null
        pluginUpdateLogs = emptyList()
        pluginUpdateResult = null
        scheduleListRequestId = null
        scheduleMutationRequestId = null
        scheduleMutationKind = null
        scheduledTasks = emptyList()
        scheduledTasksTotal = 0
        scheduledTasksLoading = false
        scheduledTasksError = null
        scheduleMutationPending = false
        scheduleNotice = null
        slashSnapshot = slashStore.reset(null).snapshot
        presetStore.disconnected()
        presetStore.leave()
        presetSnapshot = presetStore.snapshot()
        applyChanges(changesStore.open(null, false, false))
        if (modal is AppModal.Settings) modal = modal
        uploadConnectionKey = null
        uploadContext = UUID.randomUUID().toString()
        uploadPreparing = false
        uploadTimeouts.values.forEach { it.cancel() }
        uploadTimeouts.clear()
        applyUpload(uploadStore.bind(uploadSessionId, null, false))
    }

    private fun refreshUploadBinding() {
        val sessionId = selectedSessionId
        val supported = isConnected && "file-upload-v1" in gatewayState.capabilities
        if (sessionId != uploadSessionId) {
            uploadContext = UUID.randomUUID().toString()
            uploadPreparing = false
            uploadTimeouts.values.forEach { it.cancel() }
            uploadTimeouts.clear()
            applyUpload(uploadStore.clear())
            uploadFiles.clear()
            uploadSessionId = sessionId
        }
        applyUpload(uploadStore.bind(sessionId, uploadConnectionKey, supported))
    }

    private fun handleRuntimeEvent(active: ActiveRuntime, event: GatewayRuntimeEvent) {
        when (event) {
            is GatewayRuntimeEvent.Frame -> handleFrame(active, event.frame, event.correlatedSessionId, event.rawJson)
            is GatewayRuntimeEvent.RequestRejected -> handleRequestRejected(event)
            is GatewayRuntimeEvent.RequestTimedOut -> {
                when (event.requestType) {
                    "history" -> failHistory(event.targetSessionId, "请求超时")
                    "message" -> {
                        restorePendingSend(event.targetSessionId, event.correlationId)
                        toast("发送超时，请重试", "error")
                    }
                    "session-create" -> failPendingCreate(event.correlationId, "创建会话超时，请重试")
                    "workspace-changes-summary", "workspace-changes-diff" -> {
                        applyChanges(changesStore.requestFailed(event.correlationId ?: ""))
                        toast("加载工作区改动超时", "error")
                    }
                    "commands", "command-options", "command-select" -> applySlash(slashStore.requestFailed(event.requestType, "timeout"))
                    "file-resolve", "file-list", "file-download-open", "file-download-read", "file-download-cancel" -> {
                        applyWorkspaceFile(workspaceFileStore.requestFailed(event.requestType, "请求超时", event.correlationId))
                        routeMarkdownFileFailure(event.requestType, event.correlationId, "请求超时")
                    }
                    "directories" -> directoryBrowser = directoryBrowser.copy(loading = false, error = "目录请求超时")
                    "plugin-catalog" -> {
                        pluginCatalogRequestId = null
                        pluginsLoading = false
                        pluginsError = "插件目录请求超时，请重试"
                    }
                    "plugin-detail" -> {
                        pluginDetailRequestId = null
                        pluginDetailLoading = false
                        pluginNotice = "插件详情加载超时，请重试"
                    }
                    "plugin-versions" -> {
                        pluginVersionsRequestId = null
                        pluginNotice = "检查更新超时，请重试"
                    }
                    "plugin-update" -> {
                        pluginUpdateRequestId = null
                        pluginUpdating = false
                        pluginPendingName = null
                        pluginUpdateStep = "unverified"
                        pluginNotice = "更新及恢复结果待核实，请刷新目录并检查 Host 日志"
                        refreshPlugins()
                    }
                    "plugin-bundle-set-enabled", "plugin-entry-set-enabled" -> {
                        pluginToggle?.interrupt()
                        pluginToggle = null
                        pluginToggleRequestId = null
                        pluginPendingName = null
                        pluginNotice = "操作结果待确认，请刷新插件目录"
                        refreshPlugins()
                    }
                    "schedule-catalog", "schedule-list" -> {
                        scheduleListRequestId = null
                        scheduledTasksLoading = false
                        scheduledTasksError = "定时任务加载超时，请重试"
                    }
                    "schedule-create", "schedule-edit", "schedule-run", "schedule-delete-inactive",
                    "schedule-update", "schedule-delete" -> {
                        if (scheduleMutationRequestId == event.correlationId) finishScheduleMutation("操作确认超时，请刷新列表")
                    }
                    "directory-create" -> {
                        pendingWorkspaceDirectoryParent = null
                        directoryBrowser = directoryBrowser.copy(creatingDirectory = false, error = "新建文件夹超时")
                    }
                    "workspace-create" -> directoryBrowser = directoryBrowser.copy(creatingWorkspace = false, error = "新建工作区超时")
                    else -> if (event.requestType.startsWith("file-upload-")) {
                        event.correlationId?.let(::uploadTimedOut)
                    } else {
                        toast("请求超时：${event.requestType}", "error")
                    }
                }
            }
            is GatewayRuntimeEvent.RequestCancelled -> Unit
            is GatewayRuntimeEvent.AttachmentCached -> Unit
            is GatewayRuntimeEvent.RequestQueued -> Unit
        }
    }

    private fun handleRequestRejected(event: GatewayRuntimeEvent.RequestRejected) {
        val reason = requestFailureText(event.requestType, event.reason)
        when (event.requestType) {
            "message" -> {
                restorePendingSend(event.targetSessionId, event.correlationId)
                toast(reason, "error")
            }
            "history" -> {
                failHistory(event.targetSessionId, reason)
                toast("加载历史失败：$reason", "error")
            }
            "session-create" -> {
                failPendingCreate(event.correlationId, reason)
            }
            "question-answer", "question-cancel" -> {
                val rpcId = event.correlationId
                if (rpcId != null) applyQuestionResult(questionStore.requestFailed(rpcId, reason))
                else event.targetSessionId?.let { applyQuestionResult(questionStore.sessionRequestsFailed(it, reason)) }
                toast(reason, "error")
            }
            "approval-response" -> {
                val rpcId = event.correlationId
                if (rpcId != null) applyApprovalResult(approvalStore.requestFailed(rpcId, reason))
                else event.targetSessionId?.let { applyApprovalResult(approvalStore.sessionRequestsFailed(it, reason)) }
                toast(reason, "error")
            }
            "session-rename" -> {
                val current = modal
                if (current is AppModal.RenameSession) modal = current.copy(error = reason)
                else toast("重命名失败：$reason", "error")
            }
            "session-archive" -> toast("归档失败：$reason", "error")
            "queue-update" -> {
                queueSnapshot = queueStore.failPending(UiMessage.raw(reason))
                toast("队列操作失败：$reason", "error")
            }
            "session-pin" -> toast("更新置顶失败：$reason", "error")
            "search" -> Unit
            "commands", "command-options", "command-select" -> applySlash(slashStore.requestFailed(event.requestType, reason))
            "command-execute" -> toast("命令执行失败：$reason", "error")
            "session-agent-preset", "select-agent-preset" -> applyPreset(
                presetStore.requestFailed(event.requestType, event.targetSessionId, event.correlationId, UiMessage.raw(reason))
            )
            "workspace-changes-summary", "workspace-changes-diff" -> {
                applyChanges(changesStore.requestFailed(event.correlationId ?: ""))
                toast("加载工作区改动失败：$reason", "error")
            }
            "attachment" -> {
                val pendingKeys = imageRequests.toList()
                imageRequests.clear()
                pendingKeys.forEach { imageFailed[it] = true }
            }
            "models" -> info = info.copy(modelsLoading = false, modelsError = reason)
            "permission-options", "permission" -> info = info.copy(permissionsLoading = false, permissionsError = reason)
            "context-usage", "session-stats" -> info = info.copy(usageLoading = false, usageError = reason)
            "file-upload-open", "file-upload-chunk", "file-upload-finish" -> event.correlationId?.let(::uploadTimedOut)
            "file-resolve", "file-list", "file-download-open", "file-download-read", "file-download-cancel" -> {
                applyWorkspaceFile(workspaceFileStore.requestFailed(event.requestType, reason, event.correlationId))
                routeMarkdownFileFailure(event.requestType, event.correlationId, reason)
            }
            "directories" -> directoryBrowser = directoryBrowser.copy(loading = false, error = reason)
            "plugin-catalog" -> {
                pluginCatalogRequestId = null
                pluginsLoading = false
                pluginsError = reason
            }
            "plugin-detail" -> {
                pluginDetailRequestId = null
                pluginDetailLoading = false
                pluginNotice = reason
            }
            "plugin-versions" -> {
                pluginVersionsRequestId = null
                pluginNotice = reason
            }
            "plugin-update" -> {
                pluginUpdateRequestId = null
                pluginUpdating = false
                pluginPendingName = null
                pluginUpdateStep = null
                pluginNotice = reason
                refreshPlugins()
            }
            "plugin-bundle-set-enabled", "plugin-entry-set-enabled" -> {
                pluginToggle = null
                pluginToggleRequestId = null
                pluginPendingName = null
                pluginNotice = reason
                refreshPlugins()
            }
            "schedule-catalog", "schedule-list" -> {
                scheduleListRequestId = null
                scheduledTasksLoading = false
                scheduledTasksError = reason
            }
            "schedule-create", "schedule-edit", "schedule-run", "schedule-delete-inactive",
            "schedule-update", "schedule-delete" -> {
                if (scheduleMutationRequestId == null || event.correlationId == null ||
                    event.correlationId == scheduleMutationRequestId
                ) finishScheduleMutation(reason)
            }
            "directory-create" -> {
                pendingWorkspaceDirectoryParent = null
                directoryBrowser = directoryBrowser.copy(creatingDirectory = false, error = reason)
            }
            "workspace-create" -> directoryBrowser = directoryBrowser.copy(creatingWorkspace = false, error = reason)
            else -> if (event.reason != "connection-replaced" && event.reason != "connection-closed") {
                toast(reason, "error")
            }
        }
    }

    private fun requestFailureText(requestType: String, reason: String): String = when (reason) {
        "not-connected" -> "网关尚未连接"
        "request-busy" -> "请求过于频繁，请稍后重试"
        "send-failed" -> "发送失败，请检查网络"
        "image-limits-exceeded" -> "图片超出限制（最多 4 张，单张不超过约 3.5 MB）"
        "connection-replaced" -> "连接已切换"
        "connection-closed" -> "连接已断开"
        "gateway-request-failed" -> "网关请求失败"
        "session-mismatch" -> "会话状态不一致，请重新打开会话"
        else -> "请求失败：$reason"
    }

    /* ----------------------------- pair / host actions ----------------------------- */

    fun openHostsModal() {
        modal = AppModal.Hosts()
    }

    fun openSettingsModal() {
        modal = AppModal.Settings()
    }

    private fun diag(message: String) {
        val line = "${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())} $message"
        diagnosticsLog.addLast(line)
        while (diagnosticsLog.size > 400) diagnosticsLog.removeFirst()
    }

    private fun monotonicSeconds(): Double = System.nanoTime() / 1_000_000_000.0

    fun activeTurnElapsedSeconds(sessionId: String?): Double? =
        sessionId?.let { turnTimingStore.snapshot(it)?.elapsedSeconds(monotonicSeconds()) }

    fun cacheUsageBytes(): Long {
        val cache = File(hostStore.home, "cache")
        val drafts = File(hostStore.home, "upload-drafts")
        return listOf(cache, drafts).sumOf { dir ->
            if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
    }

    fun clearCaches(): Long {
        val before = cacheUsageBytes()
        if (workspaceFileOpening != null || workspaceFileDownloading != null) cancelWorkspaceFileTransfer()
        val cache = File(hostStore.home, "cache")
        listOf(File(cache, "attachments"), File(cache, "previews")).forEach { dir ->
            if (dir.exists()) dir.walkBottomUp().forEach { item -> if (item.isFile) item.delete() }
        }
        images.clear()
        imageFailed.clear()
        imageRequests.clear()
        markdownImages.clear()
        markdownImageFailed.clear()
        val after = cacheUsageBytes()
        val freed = (before - after).coerceAtLeast(0L)
        diag("cache cleared: ${freed} bytes")
        return freed
    }

    fun exportDiagnosticsText(): String = buildString {
        appendLine("Whaleness Desktop 诊断信息")
        appendLine("时间: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        appendLine("系统: ${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})")
        appendLine("Java: ${System.getProperty("java.version")} ${System.getProperty("java.vendor")}")
        appendLine("配置目录: ${hostStore.home.absolutePath}")
        val state = gatewayState
        appendLine("连接状态: ${state.connection}")
        appendLine("网关地址: ${state.endpoint ?: "-"}")
        appendLine("协议版本: ${state.protocolVersion ?: "-"} · 客户端数: ${state.clientCount ?: "-"}")
        appendLine("能力: ${state.capabilities.sorted().joinToString(", ")}")
        appendLine("最近错误: ${state.lastError ?: "-"}")
        appendLine("主机数量: ${profiles.size} · 选中主机: ${activeProfile?.profile?.displayName ?: "-"}")
        appendLine("当前会话: ${selectedSessionId ?: "-"} · 可见会话: ${visibleSessions.size}")
        appendLine("设置: 主题=${settings.theme}, 字号=${settings.fontSize}%, 通知=${settings.notifications}, 发送模式=${settings.sendMode}")
        appendLine("缓存占用: ${cacheUsageBytes()} bytes")
        appendLine("--- 最近事件 ---")
        diagnosticsLog.forEach { appendLine(it) }
    }

    fun exportDiagnosticsTo(file: File): Boolean = runCatching {
        file.parentFile?.mkdirs()
        file.writeText(exportDiagnosticsText(), Charsets.UTF_8)
        true
    }.getOrDefault(false)

    fun closeModal() {
        when (val current = modal) {
            is AppModal.WorkspaceFiles -> closeWorkspaceFiles()
            is AppModal.Gallery -> closeGallery()
            is AppModal.SessionGallery -> modal = null
            is AppModal.NewSession -> {
                if (current.browserOpen) {
                    directoryBrowser = directoryBrowser.copy(open = false, error = null)
                    modal = current.copy(browserOpen = false, error = "")
                } else {
                    directoryBrowser = WorkspaceDirectoryBrowserState()
                    pendingDirectoryParent = null
                    modal = null
                }
            }
            else -> modal = null
        }
    }

    fun renameProfile(profileId: String, alias: String) {
        hostStore.renameProfile(profileId, alias)
        refreshProfiles()
        if (modal is AppModal.RenameProfile) modal = null
    }

    fun openRenameProfile(profileId: String) {
        val profile = hostStore.profile(profileId) ?: return
        modal = AppModal.RenameProfile(profileId, profile.alias.orEmpty())
    }

    fun removeProfile(profileId: String) {
        val active = currentRuntime
        if (active?.profileId == profileId) {
            stopCurrentRuntime()
            resetGatewayData()
            activeProfileId = null
        }
        hostStore.removeProfile(profileId)
        refreshProfiles()
        toast("主机已删除", "success")
    }

    fun setPreferredEndpoint(profileId: String, endpoint: String) {
        hostStore.setPreferredEndpoint(profileId, endpoint)
        refreshProfiles()
    }

    fun updateSettings(transform: (DesktopSettings) -> DesktopSettings) {
        hostStore.updateSettings(transform(settings))
        settings = hostStore.settings()
    }

    /* ----------------------------- modal actions ----------------------------- */

    fun openNewSessionModal(workspaceId: String? = null) {
        if (!isConnected) {
            toast("尚未连接网关，无法新建会话", "error")
            return
        }
        val profile = activeProfile?.profile ?: hostStore.profile(activeProfileId ?: selectedProfileId ?: "")
        val chosen = workspaceId
            ?: profile?.lastWorkspaceId?.takeIf { id -> workspaceList.any { it.workspaceId == id } }
            ?: workspaceList.firstOrNull()?.workspaceId
            ?: ""
        modal = AppModal.NewSession(workspaceId = chosen)
        directoryBrowser = WorkspaceDirectoryBrowserState()
        pendingDirectoryParent = null
    }

    fun selectNewSessionWorkspace(workspaceId: String?) {
        val current = modal
        if (current is AppModal.NewSession && !current.creating) {
            modal = current.copy(workspaceId = workspaceId)
        }
    }

    /* ----------------------------- workspace directory picker ----------------------------- */

    fun toggleNewSessionWorkspaceBrowser() {
        val current = modal as? AppModal.NewSession ?: return
        if (current.creating) return
        if (current.browserOpen) {
            directoryBrowser = directoryBrowser.copy(open = false, error = null)
            modal = current.copy(browserOpen = false, error = "")
            return
        }
        if (!isConnected) {
            modal = current.copy(error = "尚未连接网关")
            return
        }
        directoryBrowser = WorkspaceDirectoryBrowserState(open = true, loading = true)
        modal = current.copy(browserOpen = true, error = "")
        browseDirectories(null)
    }

    fun browseDirectories(path: String? = null) {
        val active = currentRuntime
        if (active == null || !isConnected) {
            directoryBrowser = directoryBrowser.copy(loading = false, error = "尚未连接网关")
            return
        }
        directoryBrowser = directoryBrowser.copy(loading = true, error = null)
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(GatewayRequests.directories(path)) }.getOrDefault(false)
            if (!ok) directoryBrowser = directoryBrowser.copy(loading = false, error = "目录请求失败，请稍后重试")
        }
    }

    fun createDirectoryInBrowser(name: String) {
        val current = directoryBrowser
        val parent = current.path ?: current.home ?: "."
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            directoryBrowser = current.copy(error = "文件夹名称不能为空")
            return
        }
        if (current.creatingDirectory || current.creatingWorkspace) return
        val active = currentRuntime
        if (active == null || !isConnected) {
            directoryBrowser = current.copy(error = "尚未连接网关")
            return
        }
        pendingDirectoryParent = parent
        directoryBrowser = current.copy(creatingDirectory = true, error = null, createdDirectoryPath = null)
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(GatewayRequests.createDirectory(parent, trimmed)) }.getOrDefault(false)
            if (!ok) directoryBrowser = directoryBrowser.copy(creatingDirectory = false, error = "无法提交新建文件夹请求")
        }
    }

    fun createWorkspaceInBrowser() {
        val current = directoryBrowser
        val path = current.path ?: current.home
        if (path.isNullOrBlank()) {
            directoryBrowser = current.copy(error = "请先选择目录")
            return
        }
        if (current.creatingDirectory || current.creatingWorkspace) return
        val active = currentRuntime
        if (active == null || !isConnected) {
            directoryBrowser = current.copy(error = "尚未连接网关")
            return
        }
        directoryBrowser = current.copy(creatingWorkspace = true, error = null, createdWorkspacePath = null)
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(GatewayRequests.createWorkspace(path)) }.getOrDefault(false)
            if (!ok) directoryBrowser = directoryBrowser.copy(creatingWorkspace = false, error = "无法提交新建工作区请求")
        }
    }

    private fun handleDirectoriesFrame(frame: GatewayFrame) {
        directoryBrowser = directoryBrowser.copy(
            open = true,
            path = frame.path,
            home = frame.home,
            crumbs = frame.crumbs.orEmpty(),
            entries = frame.entries.orEmpty(),
            loading = false,
            error = null
        )
    }

    private fun handleDirectoryCreateFrame(frame: GatewayFrame) {
        val workspaceParent = pendingWorkspaceDirectoryParent
        if (workspaceParent != null) {
            pendingWorkspaceDirectoryParent = null
            toast("文件夹已创建", "success", 1800)
            refreshWorkspaceFiles()
            return
        }
        val parent = pendingDirectoryParent
        pendingDirectoryParent = null
        directoryBrowser = directoryBrowser.copy(
            creatingDirectory = false,
            createdDirectoryPath = frame.path,
            error = null
        )
        if (parent != null) browseDirectories(parent)
        toast("文件夹已创建", "success", 1800)
    }

    private fun handleWorkspaceCreateFrame(frame: GatewayFrame) {
        val workspace = frame.workspace
        if (workspace == null) {
            directoryBrowser = directoryBrowser.copy(creatingWorkspace = false, error = "网关未返回创建后的工作区")
            return
        }
        workspaceList = if (workspaceList.any { it.workspaceId == workspace.workspaceId }) {
            workspaceList.map { if (it.workspaceId == workspace.workspaceId) workspace else it }
        } else workspaceList + workspace
        directoryBrowser = directoryBrowser.copy(
            open = false,
            creatingWorkspace = false,
            createdWorkspacePath = workspace.path,
            error = null
        )
        val current = modal
        if (current is AppModal.NewSession) {
            modal = current.copy(workspaceId = workspace.workspaceId, browserOpen = false, error = "")
        }
        toast("工作区已创建", "success")
        currentRuntime?.let { active ->
            if (isConnected) scope.launch { runCatching { active.runtime.sendRequest(GatewayRequests.simple("workspaces")) } }
        }
    }

    fun confirmNewSession() {
        val current = modal as? AppModal.NewSession ?: return
        if (current.creating) return
        if (!isConnected) {
            modal = current.copy(error = "尚未连接网关")
            return
        }
        val requestId = UUID.randomUUID().toString()
        val workspaceId = current.workspaceId?.takeIf { it.isNotBlank() }
        val timeout = scope.launch {
            delay(20_000)
            val pending = pendingCreates.remove(requestId) ?: return@launch
            void(pending)
            val m = modal
            if (m is AppModal.NewSession && m.requestId == requestId) {
                modal = m.copy(creating = false, error = "创建会话超时，请重试")
            }
            toast("创建会话超时，请重试", "error")
        }
        pendingCreates[requestId] = PendingCreate(workspaceId, timeout)
        modal = current.copy(requestId = requestId, creating = true, error = "")
        val active = currentRuntime
        if (active == null) {
            timeout.cancel()
            pendingCreates.remove(requestId)
            modal = current.copy(creating = false, error = "尚未连接网关")
            return
        }
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.createSession(requestId, workspaceId, null))
            }.getOrDefault(false)
            if (!ok) {
                pendingCreates.remove(requestId)?.timeout?.cancel()
                failPendingCreate(requestId, "无法提交创建会话请求")
            }
        }
    }

    private fun failPendingCreate(requestId: String?, message: String) {
        val key = requestId?.takeIf { pendingCreates.containsKey(it) } ?: pendingCreates.keys.firstOrNull()
        if (key != null) {
            pendingCreates.remove(key)?.timeout?.cancel()
        }
        val current = modal
        if (current is AppModal.NewSession && (requestId == null || current.requestId == requestId || key != null)) {
            modal = current.copy(creating = false, error = message)
        }
        toast("创建会话失败：$message", "error")
    }

    fun openRenameSession() {
        val sessionId = selectedSessionId ?: return
        modal = AppModal.RenameSession(sessionId, sessionTitle(sessionId))
    }

    fun confirmRenameSession(title: String) {
        val current = modal as? AppModal.RenameSession ?: return
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            modal = current.copy(error = "标题不能为空")
            return
        }
        val active = currentRuntime
        if (active == null) {
            modal = current.copy(error = "尚未连接网关")
            return
        }
        modal = null
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.renameSession(current.sessionId, trimmed))
            }.getOrDefault(false)
            if (!ok) toast("重命名失败", "error")
        }
    }

    fun archiveSession(sessionId: String) {
        val active = currentRuntime
        if (active == null) {
            toast("尚未连接网关", "error")
            return
        }
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(GatewayRequests.archiveSession(sessionId)) }.getOrDefault(false)
            if (ok) {
                sessionListState = SessionListReducer.reduce(
                    sessionListState,
                    SessionListAction.SetArchivedSessionIds(sessionListState.archivedSessionIds + sessionId)
                )
                if (selectedSessionId == sessionId) selectSession(null)
                toast("会话已归档", "success")
            } else {
                toast("归档失败", "error")
            }
        }
    }

    fun openImagePreview(bitmap: ImageBitmap) {
        modal = AppModal.ImagePreview(bitmap)
    }

    fun openImageGallery(sessionId: String, images: List<GatewayImageAttachment>, index: Int, returnToGallery: Boolean = false) {
        if (images.isEmpty()) return
        images.forEach { requestAttachment(sessionId, it) }
        modal = AppModal.Gallery(sessionId, images, index.coerceIn(images.indices), returnToGallery)
    }

    fun openSessionGallery() {
        val sessionId = selectedSessionId ?: return
        modal = AppModal.SessionGallery(sessionId)
    }

    fun sessionGalleryImages(sessionId: String? = null): List<GatewayImageAttachment> =
        conversationUi.items
            .flatMap { it.images }
            .filter { it.attachmentId.isNotBlank() }
            .distinctBy { it.attachmentId }

    fun openSessionGalleryImage(index: Int) {
        val sessionId = selectedSessionId ?: return
        openImageGallery(sessionId, sessionGalleryImages(sessionId), index, returnToGallery = true)
    }

    fun moveGallery(delta: Int) {
        val current = modal as? AppModal.Gallery ?: return
        val next = (current.index + delta).coerceIn(current.images.indices)
        modal = current.copy(index = next)
    }

    fun galleryIndex(): Int = (modal as? AppModal.Gallery)?.index ?: 0

    fun closeGallery() {
        val current = modal as? AppModal.Gallery ?: return
        modal = if (current.returnToGallery) AppModal.SessionGallery(current.sessionId) else null
    }

    /* ----------------------------- workspace files ----------------------------- */

    fun openWorkspaceFiles() {
        val sessionId = selectedSessionId ?: return
        if (!isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        if ("file-downloads" !in gatewayState.capabilities) {
            toast("当前网关不支持文件浏览与下载，请升级并重启网关", "info")
            return
        }
        cancelWorkspaceFileTransfer()
        workspaceFilePreview = null
        workspaceFilePreviewError = null
        workspaceFileStore.reset(sessionId)
        workspaceFiles = workspaceFileStore.snapshot()
        modal = AppModal.WorkspaceFiles(sessionId)
        loadWorkspaceFiles(".")
    }

    fun loadWorkspaceFiles(path: String? = null) {
        val sessionId = selectedSessionId ?: (modal as? AppModal.WorkspaceFiles)?.sessionId ?: return
        val active = currentRuntime
        if (active == null || !isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        cancelWorkspaceFileTransfer()
        workspaceFilePreviewError = null
        applyWorkspaceFile(workspaceFileStore.load(sessionId, path, UUID.randomUUID().toString()))
    }

    fun refreshWorkspaceFiles() {
        loadWorkspaceFiles(workspaceFiles.path.ifBlank { "." })
    }

    fun openWorkspaceDirectory(entry: GatewayDirectoryItem) {
        loadWorkspaceFiles(entry.path)
    }

    fun openWorkspaceFile(entry: GatewayDirectoryItem) {
        if (entry.kind == "directory") {
            loadWorkspaceFiles(entry.path)
            return
        }
        val sessionId = selectedSessionId ?: (modal as? AppModal.WorkspaceFiles)?.sessionId ?: return
        if (!isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        if ("file-downloads" !in gatewayState.capabilities) {
            toast("当前网关不支持文件下载，请升级并重启网关", "info")
            return
        }
        if (workspaceFileOpening != null || workspaceFileDownloading != null) return
        cancelWorkspaceFileTransfer()
        workspaceFilePreviewError = null
        workspaceFilePreview = null
        workspaceFileOpening = entry.path
        val requestId = UUID.randomUUID().toString()
        val supportsResolve = "file-references-v1" in gatewayState.capabilities
        applyWorkspaceFile(workspaceFileStore.resolve(sessionId, entry.path, requestId, supportsResolve, useCache = false))
    }

    fun downloadWorkspaceFile(entry: GatewayDirectoryItem, destination: File? = null) {
        val sessionId = selectedSessionId ?: (modal as? AppModal.WorkspaceFiles)?.sessionId ?: return
        if (entry.kind != "file") return
        if (!isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        if ("file-downloads" !in gatewayState.capabilities) {
            toast("当前网关不支持文件下载，请升级并重启网关", "info")
            return
        }
        if (workspaceFileOpening != null || workspaceFileDownloading != null) return
        val target = destination ?: pickSaveFile(entry.name) ?: return
        cancelWorkspaceFileTransfer()
        workspaceFileDownloadDest = target
        workspaceFileDownloading = entry.path
        workspaceFilePreviewError = null
        applyWorkspaceFile(workspaceFileStore.download(sessionId, entry.path, UUID.randomUUID().toString(), "download"))
    }

    fun cancelWorkspaceFilePreview() {
        cancelWorkspaceFileTransfer()
        workspaceFilePreviewError = null
        workspaceFilePreview = null
    }

    fun closeWorkspaceFiles() {
        cancelWorkspaceFileTransfer()
        workspaceFileStore.reset(null)
        workspaceFiles = SharedWorkspaceFileSnapshot()
        workspaceFilePreview = null
        workspaceFilePreviewError = null
        markdownImageTasks.keys.filter { it.startsWith("preview:") }.forEach { key ->
            markdownImageTasks.remove(key)?.store?.cancel()
        }
        markdownImages.keys.filter { it.startsWith("preview:") }.forEach { markdownImages.remove(it) }
        markdownImageFailed.keys.filter { it.startsWith("preview:") }.forEach { markdownImageFailed.remove(it) }
        if (modal is AppModal.WorkspaceFiles) modal = null
    }

    fun createWorkspaceDirectory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            toast("文件夹名称不能为空", "error")
            return
        }
        val sessionId = selectedSessionId ?: (modal as? AppModal.WorkspaceFiles)?.sessionId ?: return
        val root = workspaceRootForSession(sessionId)
        if (root.isNullOrBlank()) {
            toast("无法确定当前工作区根目录", "error")
            return
        }
        val active = currentRuntime
        if (active == null || !isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        if (pendingWorkspaceDirectoryParent != null) return
        val relative = workspaceFiles.path.takeIf { it.isNotBlank() && it != "." }
        val parent = if (relative == null) root.trimEnd('/') else root.trimEnd('/') + "/" + relative
        pendingWorkspaceDirectoryParent = parent
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(GatewayRequests.createDirectory(parent, trimmed)) }.getOrDefault(false)
            if (!ok) {
                pendingWorkspaceDirectoryParent = null
                toast("无法提交新建文件夹请求", "error")
            }
        }
    }

    fun openWorkspacePreviewExternally() {
        val preview = workspaceFilePreview ?: return
        if (!DesktopImageProcessing.openWithSystem(preview.localFile)) {
            toast("无法调用系统默认应用打开此文件", "error")
        }
    }

    private fun cancelWorkspaceFileTransfer() {
        activeWorkspaceTransferId?.let { previewFiles.discard(it) }
        activeWorkspaceTransferId = null
        workspaceFileStore.cancel()
        workspaceFileOpening = null
        workspaceFileDownloading = null
        workspaceFileDownloadDest = null
    }

    private fun applyWorkspaceFile(transition: SharedWorkspaceFileTransition) {
        val activeId = transition.snapshot.activeDownload?.transferId ?: activeWorkspaceTransferId
        transition.appendBase64Data?.let { data ->
            if (activeId != null) previewFiles.appendBase64(activeId, data)
        }
        transition.discardTransferId?.let { id ->
            previewFiles.discard(id)
            if (activeWorkspaceTransferId == id) activeWorkspaceTransferId = null
        }
        workspaceFiles = transition.snapshot
        transition.snapshot.activeDownload?.let { activeWorkspaceTransferId = it.transferId }
        transition.snapshot.lastError?.let { code ->
            if (workspaceFileOpening != null) {
                workspaceFilePreviewError = workspaceFileErrorText(code)
                workspaceFileOpening = null
            }
            if (workspaceFileDownloading != null) {
                workspaceFileDownloading = null
                workspaceFileDownloadDest = null
                toast("下载失败：${workspaceFileErrorText(code)}", "error")
            }
        }
        transition.request?.let { request ->
            val active = currentRuntime
            if (active == null || !isConnected) {
                applyWorkspaceFile(workspaceFileStore.requestFailed(request.requestType, "尚未连接网关", request.correlationId))
            } else {
                scope.launch {
                    val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
                    if (!ok) {
                        applyWorkspaceFile(
                            workspaceFileStore.requestFailed(request.requestType, "无法提交文件请求", request.correlationId)
                        )
                    }
                }
            }
        }
        transition.completion?.let { completion ->
            val file = previewFiles.commit(activeId ?: completion.sha256, completion)
            val destination = workspaceFileDownloadDest
            if (destination != null) {
                workspaceFileDownloadDest = null
                workspaceFileDownloading = null
                if (file != null && previewFiles.saveCopy(file, destination)) {
                    toast("已保存到 ${destination.absolutePath}", "success")
                } else {
                    toast("保存文件失败", "error")
                }
            } else {
                workspaceFileOpening = null
                if (file != null) {
                    workspaceFilePreview = DesktopWorkspacePreviews.build(completion, file)
                    workspaceFilePreviewError = null
                } else {
                    workspaceFilePreviewError = "无法保存预览文件"
                }
            }
            if (activeWorkspaceTransferId == activeId) activeWorkspaceTransferId = null
        }
    }

    private fun workspaceFileErrorText(code: String): String = when (code) {
        "file-download-open-invalid" -> "文件下载打开失败"
        "file-download-integrity-failed" -> "文件 SHA-256 校验失败"
        "file-download-offset-mismatch", "file-download-base64-invalid", "file-download-size-invalid" -> "文件分块数据异常"
        "file-download-path-invalid", "file-resolve-invalid", "file-entry-invalid", "file-list-path-invalid" -> "文件路径无效"
        "error", "file-not-regular", "file-not-found" -> "文件不存在或不可访问"
        "file-list-unexpected" -> "目录响应异常"
        else -> code
    }

    /* ----------------------------- plugins ----------------------------- */

    fun openPluginsModal() {
        if (!isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        modal = AppModal.Plugins()
        refreshPlugins()
    }

    fun refreshPlugins() {
        val active = currentRuntime
        if (active == null || !isConnected) {
            pluginsLoading = false
            pluginsError = "连接网关后可查看插件"
            return
        }
        val requestId = UUID.randomUUID().toString()
        pluginCatalogRequestId = requestId
        pluginsLoading = true
        pluginsError = null
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(GatewayRequests.pluginCatalog(requestId)) }.getOrDefault(false)
            if (!ok && pluginCatalogRequestId == requestId) {
                pluginCatalogRequestId = null
                pluginsLoading = false
                pluginsError = "插件目录请求未发送，请重试"
            }
        }
        scope.launch {
            delay(12_000)
            if (pluginCatalogRequestId == requestId && pluginsLoading) {
                pluginCatalogRequestId = null
                pluginsLoading = false
                pluginsError = "插件目录请求超时，请重试"
            }
        }
    }

    fun clearPluginNotice() {
        pluginNotice = null
    }

    fun openPluginDetail(name: String) {
        modal = AppModal.PluginDetail(name)
        pluginDetail = null
        pluginDetailLoading = true
        pluginVersions = null
        pluginUpdateResult = null
        pluginUpdateLogs = emptyList()
        pluginUpdateStep = null
        pluginNotice = null
        loadPluginDetail(name)
    }

    fun backToPlugins() {
        pluginDetailRequestId = null
        pluginVersionsRequestId = null
        pluginDetail = null
        pluginDetailLoading = false
        pluginVersions = null
        modal = AppModal.Plugins()
        refreshPlugins()
    }

    fun loadPluginDetail(name: String) {
        val active = currentRuntime
        if (active == null || !isConnected) {
            pluginDetailLoading = false
            pluginNotice = "连接网关后可查看插件详情"
            return
        }
        val requestId = UUID.randomUUID().toString()
        pluginDetailRequestId = requestId
        pluginDetailLoading = true
        pluginNotice = null
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.pluginDetail(requestId, name, localeTag()))
            }.getOrDefault(false)
            if (!ok && pluginDetailRequestId == requestId) {
                pluginDetailRequestId = null
                pluginDetailLoading = false
                pluginNotice = "请求未发送，请重试"
            }
        }
        scope.launch {
            delay(12_000)
            if (pluginDetailRequestId == requestId && pluginDetailLoading) {
                pluginDetailRequestId = null
                pluginDetailLoading = false
                pluginNotice = "插件详情加载超时，请重试"
            }
        }
    }

    fun loadPluginVersions(name: String) {
        if ("plugin-updates-v1" !in gatewayState.capabilities) return
        val active = currentRuntime
        if (active == null || !isConnected) return
        val requestId = UUID.randomUUID().toString()
        pluginVersionsRequestId = requestId
        pluginVersions = null
        pluginNotice = null
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(GatewayRequests.pluginVersions(requestId, name)) }.getOrDefault(false)
            if (!ok && pluginVersionsRequestId == requestId) {
                pluginVersionsRequestId = null
                pluginNotice = "请求未发送，请重试"
            }
        }
        scope.launch {
            delay(15_000)
            if (pluginVersionsRequestId == requestId) {
                pluginVersionsRequestId = null
                pluginNotice = "检查更新超时，请重试"
            }
        }
    }

    fun setPluginEnabled(name: String, enabled: Boolean, entryId: String? = null) {
        val active = currentRuntime
        if (active == null || !isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        val catalog = pluginCatalog
        if (catalog?.managementAvailable != true || pluginPendingName != null || pluginUpdating) return
        if (catalog.bundles.any { it.name == "dsh-plugin-mobile-gateway" && !it.enabled }) {
            pluginNotice = "桌面/移动网关插件已停用，请先在 Host 中恢复该插件后再操作"
            refreshPlugins()
            return
        }
        val requestId = UUID.randomUUID().toString()
        pluginToggle = SharedPluginToggle(requestId, name, entryId, enabled)
        pluginToggleRequestId = requestId
        pluginPendingName = entryId ?: name
        pluginNotice = null
        scope.launch {
            val request = if (entryId == null) {
                GatewayRequests.pluginBundleSetEnabled(requestId, name, enabled)
            } else {
                GatewayRequests.pluginEntrySetEnabled(requestId, entryId, enabled)
            }
            val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
            if (!ok && pluginToggleRequestId == requestId) {
                pluginToggle = null
                pluginToggleRequestId = null
                pluginPendingName = null
                pluginNotice = "操作未发送，请重试"
            }
        }
        scope.launch {
            delay(15_000)
            if (pluginToggleRequestId == requestId) {
                pluginToggle?.interrupt()
                pluginToggleRequestId = null
                pluginPendingName = null
                pluginNotice = "操作结果待确认，请刷新插件目录"
                refreshPlugins()
            }
        }
    }

    fun updatePlugin(name: String, version: String) {
        if ("plugin-updates-v1" !in gatewayState.capabilities || pluginUpdateRequestId != null || pluginPendingName != null) return
        val active = currentRuntime
        if (active == null || !isConnected) {
            pluginNotice = "连接网关后才能更新插件"
            return
        }
        val requestId = UUID.randomUUID().toString()
        pluginUpdateRequestId = requestId
        pluginPendingName = name
        pluginUpdateStep = "checking"
        pluginUpdateLogs = emptyList()
        pluginUpdateResult = null
        pluginNotice = null
        val registry = pluginVersions?.get("registry")?.stringValue
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.pluginUpdate(requestId, name, version, registry))
            }.getOrDefault(false)
            if (!ok && pluginUpdateRequestId == requestId) {
                pluginUpdateRequestId = null
                pluginPendingName = null
                pluginUpdateStep = null
                pluginNotice = "更新未发送，请重试"
            }
        }
        scope.launch {
            delay(600_000)
            if (pluginUpdateRequestId == requestId) {
                pluginUpdateRequestId = null
                pluginPendingName = null
                pluginUpdateStep = "unverified"
                pluginNotice = "更新及恢复结果待核实，请刷新目录并检查 Host 日志"
                refreshPlugins()
            }
        }
    }

    private fun handlePluginFrame(frame: GatewayFrame) {
        when {
            frame.kind == "error" && frame.requestType == "plugin-catalog" &&
                frame.requestId == pluginCatalogRequestId -> {
                pluginCatalogRequestId = null
                pluginsLoading = false
                pluginsError = frame.message ?: "插件目录加载失败"
            }
            frame.kind == "plugin-catalog" && frame.requestId != null && frame.requestId == pluginCatalogRequestId -> {
                val catalog = DesktopPluginCatalog(
                    managementAvailable = frame.managementAvailable == true,
                    settingsWritable = frame.settingsWritable == true,
                    bundles = frame.bundles.orEmpty().map(::DesktopPluginBundle),
                    plugins = frame.plugins.orEmpty().map(::DesktopPluginEntry),
                    officialItems = frame.officialItems.orEmpty().map(::DesktopOfficialPlugin)
                )
                pluginCatalog = catalog
                confirmInterruptedPluginToggle(catalog)
                pluginCatalogRequestId = null
                pluginsLoading = false
                pluginsError = if (catalog.managementAvailable) null else "当前 Host 不支持插件管理"
            }
            frame.requestId != null && frame.requestId == pluginDetailRequestId &&
                frame.kind in setOf("plugin-detail", "error") -> {
                pluginDetailRequestId = null
                pluginDetailLoading = false
                pluginDetail = frame.result
                if (frame.kind == "error") pluginNotice = frame.message ?: "插件详情加载失败"
            }
            frame.requestId != null && frame.requestId == pluginVersionsRequestId &&
                frame.kind in setOf("plugin-versions", "error") -> {
                pluginVersionsRequestId = null
                pluginVersions = frame.result
                if (frame.kind == "error") pluginNotice = frame.message ?: "检查更新失败"
            }
            frame.requestId != null && frame.requestId == pluginUpdateRequestId -> when (frame.kind) {
                "plugin-update-state", "plugin-install-state" -> pluginUpdateStep = frame.step ?: pluginUpdateStep
                "plugin-install-log" -> {
                    pluginUpdateLogs = (pluginUpdateLogs + frame.text.orEmpty().takeLast(16_384).lines()).takeLast(200)
                }
                "plugin-update-result", "error" -> {
                    pluginUpdateResult = frame.result
                    val app = frame.result?.get("result")?.get("application")?.stringValue
                    val restore = frame.result?.get("restore")?.get("application")?.stringValue
                    pluginNotice = when {
                        restore == "failed" -> "更新失败，旧版本恢复失败。请刷新目录并检查 Host 日志。"
                        app == "restart-required" -> "请重启 DSH 后刷新目录确认实际版本"
                        app in setOf("failed", "cancelled", "overridden") -> "目标版本更新未生效，请检查更新及恢复结果"
                        else -> frame.message ?: pluginNotice
                    }
                    pluginUpdateRequestId = null
                    pluginPendingName = null
                    pluginUpdateStep = null
                    refreshPlugins()
                }
            }
            frame.kind in setOf("plugin-bundle-set-enabled", "plugin-entry-set-enabled") &&
                pluginToggle?.accepts(frame.requestId) == true -> {
                val application = frame.result?.get("application")?.stringValue
                pluginNotice = when (application) {
                    "applied" -> null
                    "restart-required" -> "设置已保存，请重启 DSH Web 后刷新目录"
                    "overridden" -> "插件状态被其他配置覆盖，请检查 Host 配置"
                    else -> frame.result?.get("error")?.stringValue ?: "插件操作未生效"
                }
                pluginToggle = null
                pluginToggleRequestId = null
                pluginPendingName = null
                refreshPlugins()
            }
            frame.kind == "error" && frame.requestType in setOf(
                "plugin-bundle-set-enabled", "plugin-entry-set-enabled"
            ) && pluginToggle?.accepts(frame.requestId) == true -> {
                pluginToggle = null
                pluginToggleRequestId = null
                pluginPendingName = null
                pluginNotice = if (frame.code == "plugin-management/gateway-disabled") {
                    "网关插件已停用，无法执行该操作"
                } else frame.message ?: "插件操作失败"
                refreshPlugins()
            }
            frame.kind == "plugins-changed" && modal is AppModal.Plugins && pluginToggleRequestId == null -> refreshPlugins()
        }
    }

    private fun confirmInterruptedPluginToggle(catalog: DesktopPluginCatalog) {
        val toggle = pluginToggle ?: return
        if (!catalog.managementAvailable || toggle.requestId != null) return
        val row = if (toggle.isEntry) {
            catalog.plugins.firstOrNull { toggle.matchesRow(it.entryId, entry = true) }?.raw
        } else {
            catalog.bundles.firstOrNull { toggle.matchesRow(it.name, entry = false) }?.raw
        }
        val actual = row?.get("enabled")?.booleanValue
        pluginToggle = null
        pluginToggleRequestId = null
        pluginPendingName = null
        if (actual == null) {
            pluginNotice = "操作结果待确认，请刷新插件目录"
            return
        }
        pluginNotice = if (toggle.confirmed(actual)) null else "插件操作未生效"
    }

    /* ----------------------------- schedules ----------------------------- */

    fun openSchedulesModal() {
        if (!isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        modal = AppModal.Schedules()
        refreshScheduledTasks()
    }

    fun refreshScheduledTasks() = loadScheduledTasks(0)

    fun filterScheduledTasks(active: Boolean?) {
        scheduleActiveFilter = active
        refreshScheduledTasks()
    }

    private fun loadScheduledTasks(offset: Int) {
        val active = currentRuntime
        if (active == null || !isConnected) {
            scheduledTasksLoading = false
            scheduledTasksError = "连接网关后可查看定时任务"
            return
        }
        scheduledTasksLoading = true
        scheduledTasksError = null
        val requestId = UUID.randomUUID().toString()
        scheduleListRequestId = requestId
        val request = if ("schedule-management-v2" in gatewayState.capabilities) {
            GatewayRequests.hostScheduleList(requestId, active = scheduleActiveFilter, offset = offset)
        } else {
            GatewayRequests.scheduleCatalog()
        }
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
            if (!ok && (requestId == scheduleListRequestId)) {
                scheduleListRequestId = null
                scheduledTasksLoading = false
                scheduledTasksError = "定时任务请求未发送，请重试"
            }
        }
        scope.launch {
            delay(12_000)
            if (scheduleListRequestId == requestId && scheduledTasksLoading) {
                scheduleListRequestId = null
                scheduledTasksLoading = false
                scheduledTasksError = "定时任务加载超时，请重试"
            }
        }
    }

    fun openScheduleEditor(task: DesktopScheduledTask? = null) {
        if (!isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        if (task == null && "schedule-management-v2" !in gatewayState.capabilities) {
            toast("当前网关不支持创建定时任务，请升级网关", "info")
            return
        }
        scheduleNotice = null
        modal = AppModal.ScheduleEdit(task)
    }

    fun closeScheduleEditor() {
        modal = AppModal.Schedules()
    }

    fun createScheduledTask(
        title: String,
        prompt: String,
        timingJson: String,
        targetKind: String,
        sessionId: String?
    ): String? {
        if ("schedule-management-v2" !in gatewayState.capabilities) return "当前网关不支持创建定时任务"
        if (scheduleMutationPending) return "有定时任务操作正在进行，请稍候"
        val titleText = title.trim()
        val promptText = prompt.trim()
        if (titleText.isEmpty()) return "标题不能为空"
        if (promptText.isEmpty()) return "任务内容不能为空"
        val timing = runCatching { JsonValue.fromJsonElement(desktopJson.parseToJsonElement(timingJson)) }.getOrNull()
            ?: return "执行规则无效"
        val target = mutableMapOf<String, JsonValue>("kind" to JsonValue.StringValue(targetKind))
        if (targetKind == "session") {
            if (sessionId.isNullOrBlank()) return "请选择目标会话"
            target["sessionId"] = JsonValue.StringValue(sessionId)
        }
        val requestId = UUID.randomUUID().toString()
        val request = runCatching {
            GatewayRequests.scheduleCreate(requestId, titleText, promptText, timing, JsonValue.ObjectValue(target))
        }.getOrNull() ?: return "标题或任务内容无效"
        beginScheduleMutation(requestId, "schedule-create")
        val active = currentRuntime
        if (active == null) {
            finishScheduleMutation("尚未连接网关")
            return "尚未连接网关"
        }
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
            if (!ok && scheduleMutationRequestId == requestId) finishScheduleMutation("操作未发送，请重试")
        }
        scope.launch {
            delay(20_000)
            if (scheduleMutationRequestId == requestId) finishScheduleMutation("操作确认超时，请刷新列表")
        }
        return null
    }

    fun updateScheduledTask(
        task: DesktopScheduledTask,
        title: String,
        prompt: String,
        timingChangeJson: String?,
        targetChangeJson: String? = null
    ): String? {
        if (scheduleMutationPending) return "有定时任务操作正在进行，请稍候"
        val active = currentRuntime
        if (active == null || !isConnected) return "连接网关后才能修改定时任务"
        val titleText = title.trim()
        val promptText = prompt.trim()
        if (titleText.isEmpty()) return "标题不能为空"
        if (promptText.isEmpty()) return "任务内容不能为空"
        val v2 = "schedule-management-v2" in gatewayState.capabilities
        val requestId = UUID.randomUUID().toString()
        val timingChange = timingChangeJson?.let {
            runCatching { JsonValue.fromJsonElement(desktopJson.parseToJsonElement(it)) }.getOrNull()
        }
        val targetChange = targetChangeJson?.let {
            runCatching { JsonValue.fromJsonElement(desktopJson.parseToJsonElement(it)) }.getOrNull()
        }
        val request = if (v2) {
            val patch = mutableMapOf<String, JsonValue>(
                "title" to JsonValue.StringValue(titleText),
                "prompt" to JsonValue.StringValue(promptText)
            )
            timingChange?.let { patch["timing"] = it }
            targetChange?.let { patch["target"] = it }
            GatewayRequests.scheduleEdit(requestId, task.id, task.raw["updatedAt"], JsonValue.ObjectValue(patch))
        } else {
            GatewayRequests.scheduleUpdate(
                task.sessionId, task.id, task.raw,
                title = titleText, prompt = promptText, change = timingChange, requestId = requestId
            )
        }
        beginScheduleMutation(requestId, if (v2) "schedule-edit" else "schedule-update")
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
            if (!ok && scheduleMutationRequestId == requestId) finishScheduleMutation("操作未发送，请重试")
        }
        scope.launch {
            delay(20_000)
            if (scheduleMutationRequestId == requestId) finishScheduleMutation("操作确认超时，请刷新列表")
        }
        return null
    }

    fun setScheduledTaskActive(task: DesktopScheduledTask, active: Boolean) {
        if ("schedule-management-v2" !in gatewayState.capabilities) {
            toast("当前网关不支持修改定时任务，请升级网关", "info")
            return
        }
        sendScheduleMutation(
            "schedule-edit",
            GatewayRequests.scheduleEdit(
                UUID.randomUUID().toString(), task.id, task.raw["updatedAt"],
                JsonValue.ObjectValue(mapOf("active" to JsonValue.BooleanValue(active)))
            )
        )
    }

    fun runScheduledTask(task: DesktopScheduledTask) {
        sendScheduleMutation("schedule-run", GatewayRequests.scheduleRun(UUID.randomUUID().toString(), task.id))
    }

    fun deleteScheduledTask(task: DesktopScheduledTask) {
        if ("schedule-management-v2" in gatewayState.capabilities) {
            sendScheduleMutation(
                "schedule-edit",
                GatewayRequests.scheduleEdit(UUID.randomUUID().toString(), task.id, task.raw["updatedAt"], delete = true)
            )
        } else {
            sendScheduleMutation("schedule-delete", GatewayRequests.scheduleDelete(task.sessionId, task.id, UUID.randomUUID().toString()))
        }
    }

    fun clearScheduleNotice() {
        scheduleNotice = null
    }

    private fun sendScheduleMutation(kind: String, request: GatewayRequest) {
        if (scheduleMutationPending) return
        val active = currentRuntime
        if (active == null || !isConnected) {
            toast("连接网关后才能操作定时任务", "error")
            return
        }
        beginScheduleMutation(request.correlationId ?: UUID.randomUUID().toString(), kind)
        val requestId = scheduleMutationRequestId
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
            if (!ok && scheduleMutationRequestId == requestId) finishScheduleMutation("操作未发送，请重试")
        }
        scope.launch {
            delay(20_000)
            if (scheduleMutationRequestId == requestId) finishScheduleMutation("操作确认超时，请刷新列表")
        }
    }

    private fun beginScheduleMutation(requestId: String, kind: String) {
        scheduleMutationRequestId = requestId
        scheduleMutationKind = kind
        scheduleMutationPending = true
        scheduleNotice = null
    }

    private fun finishScheduleMutation(error: String?) {
        val kind = scheduleMutationKind
        scheduleMutationRequestId = null
        scheduleMutationKind = null
        scheduleMutationPending = false
        if (error != null) {
            scheduleNotice = error
            toast("定时任务操作失败：$error", "error")
        } else if (kind == "schedule-create" || kind == "schedule-edit") {
            val current = modal
            if (current is AppModal.ScheduleEdit) modal = AppModal.Schedules()
        }
        refreshScheduledTasks()
    }

    private fun scheduleFailureMessage(code: String?, message: String?): String {
        if (!message.isNullOrBlank()) return message
        return when (code) {
            "schedule/not-found" -> "定时任务不存在或已删除"
            "schedule/stale" -> "任务已被其他客户端修改，请刷新后重试"
            "schedule/invalid" -> "任务参数无效"
            else -> code ?: "操作失败"
        }
    }

    private fun handleScheduleFrame(frame: GatewayFrame) {
        when (frame.kind) {
            "schedule-list", "schedule-catalog" -> {
                if (frame.kind == "schedule-list" && frame.requestId != null &&
                    scheduleListRequestId != null && frame.requestId != scheduleListRequestId
                ) return
                val tasks = frame.items.orEmpty().mapNotNull(DesktopScheduledTask::from)
                scheduledTasks = tasks.distinctBy { it.id }
                    .sortedWith(compareBy<DesktopScheduledTask> { it.status != "active" }.thenBy { it.scheduledAt })
                scheduledTasksTotal = frame.total ?: scheduledTasks.size
                scheduleListRequestId = null
                scheduledTasksLoading = false
                scheduledTasksError = null
            }
            "schedule-create", "schedule-edit", "schedule-run", "schedule-delete-inactive",
            "schedule-update", "schedule-delete" -> {
                if (scheduleMutationRequestId == null) return
                if (frame.requestId != null && frame.requestId != scheduleMutationRequestId) return
                val succeeded = when (frame.kind) {
                    "schedule-update" -> frame.updated == true
                    "schedule-delete" -> frame.deleted == true
                    else -> frame.code == null
                }
                finishScheduleMutation(if (succeeded) null else scheduleFailureMessage(frame.code, frame.message))
            }
            "schedule-changed" -> {
                if (modal is AppModal.Schedules || modal is AppModal.ScheduleEdit) refreshScheduledTasks()
            }
        }
    }

    /* ----------------------------- markdown images ----------------------------- */

    fun markdownImageFor(sessionId: String, source: String): ImageBitmap? =
        markdownImages["$sessionId:$source"]

    fun markdownImageFailedFor(sessionId: String, source: String): Boolean =
        markdownImageFailed["$sessionId:$source"] == true

    fun requestMarkdownImage(sessionId: String, source: String) {
        val src = source.trim()
        if (src.isEmpty()) return
        beginImageLoad(sessionId, "$sessionId:$src", src, src, allowReference = true)
    }

    private fun previewImageKey(sessionId: String, basePath: String, source: String) =
        "preview:$sessionId:$basePath:$source"

    fun workspacePreviewImageFor(sessionId: String, basePath: String, source: String): ImageBitmap? =
        markdownImages[previewImageKey(sessionId, basePath, source)]

    fun workspacePreviewImageFailedFor(sessionId: String, basePath: String, source: String): Boolean =
        markdownImageFailed[previewImageKey(sessionId, basePath, source)] == true

    fun requestWorkspacePreviewImage(sessionId: String, basePath: String, source: String) {
        val src = source.trim()
        if (src.isEmpty()) return
        val key = previewImageKey(sessionId, basePath, source)
        val resolved = resolvePreviewRelativePath(basePath, src)
        beginImageLoad(sessionId, key, src, resolved, allowReference = false)
    }

    private fun resolvePreviewRelativePath(basePath: String, source: String): String {
        val decoded = runCatching { java.net.URLDecoder.decode(source, "UTF-8") }.getOrDefault(source)
        val clean = decoded.trim()
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true) ||
            clean.startsWith("data:", true) || clean.startsWith("/") ||
            Regex("^[A-Za-z]:[/\\\\]").containsMatchIn(clean)
        ) return clean
        val directory = basePath.substringBeforeLast('/', "")
        val combined = if (directory.isEmpty()) clean else "$directory/$clean"
        val segments = ArrayDeque<String>()
        combined.replace('\\', '/').split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeLast()
                else -> segments.addLast(segment)
            }
        }
        return segments.joinToString("/")
    }

    private fun beginImageLoad(
        sessionId: String,
        key: String,
        source: String,
        resolvedPath: String,
        allowReference: Boolean
    ) {
        if (markdownImages.containsKey(key) || markdownImageFailed[key] == true || markdownImageTasks.containsKey(key)) return
        val active = currentRuntime ?: return
        if (!isConnected) return
        if (source.startsWith("data:image/", true)) {
            val bytes = runCatching {
                val header = source.substringAfter("data:", "").substringBefore(',')
                if (";base64" !in header) return@runCatching null
                Base64.getDecoder().decode(source.substringAfter(',').filterNot { it.isWhitespace() })
            }.getOrNull()
            val bitmap = bytes?.let { DesktopImages.decode(it) }
            if (bitmap != null) markdownImages[key] = bitmap else markdownImageFailed[key] = true
            return
        }
        if (source.startsWith("http://", true) || source.startsWith("https://", true)) {
            markdownImageTasks[key] = MarkdownImageTask(sessionId, source, key, SharedWorkspaceFileStore())
            scope.launch {
                val bytes = runCatching {
                    withContext(Dispatchers.IO) {
                        httpClient.newCall(Request.Builder().url(source).build()).execute().use { response ->
                            if (!response.isSuccessful) error("http ${response.code}")
                            response.body?.bytes() ?: error("empty")
                        }
                    }
                }.getOrNull()
                val bitmap = bytes?.let { withContext(Dispatchers.Default) { DesktopImages.decode(it) } }
                markdownImageTasks.remove(key)
                if (bitmap != null) markdownImages[key] = bitmap else markdownImageFailed[key] = true
            }
            return
        }
        val reference = if (allowReference) markdownReferenceFor(sessionId, source) else null
        val attachmentId = reference?.attachmentId?.takeIf(String::isNotBlank)
        if (attachmentId != null) {
            val attachmentKey = "$sessionId:$attachmentId"
            images[attachmentKey]?.let {
                markdownImages[key] = it
                return
            }
            markdownImageTasks[key] = MarkdownImageTask(sessionId, source, key, SharedWorkspaceFileStore())
            markdownAttachmentWaiters.getOrPut(attachmentKey) { mutableSetOf() }.add(key)
            scope.launch {
                val ok = runCatching { active.runtime.requestAttachment(sessionId, attachmentId) }.getOrDefault(false)
                if (!ok) failMarkdownImage(key)
            }
            return
        }
        val task = MarkdownImageTask(sessionId, source, key, SharedWorkspaceFileStore())
        markdownImageTasks[key] = task
        applyMarkdownTask(
            task,
            task.store.resolveReference(
                sessionId,
                resolvedPath,
                UUID.randomUUID().toString(),
                "file-references-v1" in gatewayState.capabilities,
                workspaceRootForSession(sessionId)
            )
        )
    }

    fun workspaceRootForSession(sessionId: String): String? =
        workspaceList.firstOrNull { sessionId in it.sessionIds }?.path

    private fun markdownReferenceFor(sessionId: String, source: String): GatewayImageAttachment? {
        val map = markdownReferences.getOrPut(sessionId) {
            val events = conversations[sessionId]?.events?.values?.toList().orEmpty()
            runCatching { MarkdownImageReferences.from(events) }.getOrDefault(emptyMap())
        }
        if (map.isEmpty()) return null
        map[source]?.let { return it }
        val path = runCatching { com.clarklevis.dsh.shared.facade.ConversationFileReferences.filePath(source) }.getOrNull()
        if (path != null) {
            map[path]?.let { return it }
            map[path.removePrefix("./")]?.let { return it }
        }
        return map.entries.firstOrNull { (key, _) -> key.endsWith("/$source") }?.value
    }

    private fun failMarkdownImage(key: String) {
        markdownImageFailed[key] = true
        markdownImageTasks.remove(key)
        markdownAttachmentWaiters.values.forEach { it.remove(key) }
    }

    private fun applyMarkdownTask(task: MarkdownImageTask, transition: SharedWorkspaceFileTransition) {
        if (task.failed) return
        transition.appendBase64Data?.let { data ->
            runCatching { task.buffer.write(Base64.getDecoder().decode(data)) }
        }
        transition.cacheLookup?.let { lookup ->
            applyMarkdownTask(task, task.store.completeCacheLookup(lookup.requestId, false))
            return
        }
        transition.request?.let { request ->
            request.correlationId?.let { task.requestIds.add(it) }
            val active = currentRuntime
            if (active == null || !isConnected) {
                applyMarkdownTask(
                    task,
                    task.store.requestFailed(request.requestType, "尚未连接网关", request.correlationId)
                )
                return
            }
            scope.launch {
                val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
                if (!ok) {
                    applyMarkdownTask(
                        task,
                        task.store.requestFailed(request.requestType, "无法提交文件请求", request.correlationId)
                    )
                }
            }
        }
        if (transition.snapshot.lastError != null) {
            task.failed = true
            markdownImageFailed[task.key] = true
            markdownImageTasks.remove(task.key)
            return
        }
        transition.completion?.let {
            val bytes = task.buffer.toByteArray()
            val bitmap = runCatching { DesktopImages.decode(bytes) }.getOrNull()
            task.failed = true
            markdownImageTasks.remove(task.key)
            if (bitmap != null) markdownImages[task.key] = bitmap else markdownImageFailed[task.key] = true
        }
    }

    private fun routeMarkdownFileFrame(frame: GatewayFrame, rawJson: String) {
        if (markdownImageTasks.isEmpty() || rawJson.isBlank()) return
        val frameIds = listOfNotNull(frame.requestId, frame.transferId).toSet()
        val matched = markdownImageTasks.values.filter { task -> frameIds.any { it in task.requestIds } }
        for (task in matched) {
            applyMarkdownTask(task, task.store.acceptFrame(rawJson))
        }
    }

    private fun routeMarkdownFileFailure(requestType: String, correlationId: String?, message: String) {
        val matched = markdownImageTasks.values.filter { task ->
            correlationId == null || correlationId in task.requestIds
        }
        for (task in matched) {
            applyMarkdownTask(task, task.store.requestFailed(requestType, message, correlationId))
        }
    }

    private fun handleFileFrames(frame: GatewayFrame, rawJson: String) {
        val frameIds = listOfNotNull(frame.requestId, frame.transferId).toSet()
        val markdownOwned = frameIds.isNotEmpty() &&
            markdownImageTasks.values.any { task -> frameIds.any { it in task.requestIds } }
        if (!markdownOwned && rawJson.isNotBlank() && modal is AppModal.WorkspaceFiles) {
            applyWorkspaceFile(workspaceFileStore.acceptFrame(rawJson))
        }
        if (markdownOwned) routeMarkdownFileFrame(frame, rawJson)
    }

    fun openTrajectory() {
        val sessionId = selectedSessionId ?: return
        modal = AppModal.Trajectory(sessionId)
    }

    fun trajectoryNodes(sessionId: String): List<TrajectoryNode> {
        val conv = conversations[sessionId] ?: return emptyList()
        return runCatching { TrajectoryProjection.make(conv.events.values.toList()) }.getOrDefault(emptyList())
    }

    fun isPinned(sessionId: String): Boolean = sessionId in pinnedSessionIds

    fun togglePinned(sessionId: String) {
        val active = currentRuntime
        if (active == null || !isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        val target = !isPinned(sessionId)
        val requestId = UUID.randomUUID().toString()
        val previous = pinnedSessionIds
        pinnedSessionIds = if (target) (previous + sessionId).distinct() else previous - sessionId
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.setSessionPinned(sessionId, target, requestId))
            }.getOrDefault(false)
            if (!ok) {
                pinnedSessionIds = previous
                toast("更新置顶失败", "error")
            }
        }
    }

    fun updateSearchQuery(value: String) {
        searchQuery = value
        searchJob?.cancel()
        searchJob = null
        val query = value.trim()
        if (query.isEmpty()) {
            remoteSearchResults = emptyList()
            return
        }
        val active = currentRuntime
        if (active == null || !isConnected) {
            remoteSearchResults = emptyList()
            return
        }
        searchJob = scope.launch {
            delay(350)
            runCatching { active.runtime.sendRequest(GatewayRequests.search(query)) }
        }
    }

    private fun handleSearchFrame(frame: GatewayFrame) {
        val query = frame.query?.trim()
        if (!query.isNullOrEmpty() && query != searchQuery.trim()) return
        remoteSearchResults = frame.items.orEmpty().mapNotNull { item ->
            runCatching { desktopJson.decodeFromJsonElement(GatewaySearchItem.serializer(), item.toJsonElement()) }.getOrNull()
        }
    }

    fun searchSnippet(sessionId: String): String? =
        remoteSearchResults.firstOrNull { it.sessionId == sessionId }?.snippet?.takeIf { it.isNotBlank() }

    private fun handleQueueFrame(rawJson: String, frame: GatewayFrame) {
        if (rawJson.isNotBlank()) {
            queueSnapshot = runCatching { queueStore.acceptFrame(rawJson) }.getOrDefault(queueSnapshot)
        }
        if (frame.kind == "queue-item-updated") {
            val sessionId = frame.sessionId ?: return
            val draft = queueStore.takeDraft(sessionId)?.trim()
            if (!draft.isNullOrEmpty() && selectedSessionId == sessionId) {
                val next = if (composerText.isBlank()) draft else composerText.trimEnd() + "\n\n" + draft
                updateComposerText(next)
            }
        }
    }

    fun queueAction(sessionId: String, itemId: String, action: String) {
        val request = queueStore.beginAction(sessionId, itemId, action)
        queueSnapshot = queueStore.snapshot()
        if (request == null) return
        val active = currentRuntime
        if (active == null || !isConnected) {
            queueSnapshot = queueStore.failPending(UiMessage.raw("尚未连接网关"))
            return
        }
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
            if (!ok) {
                queueSnapshot = queueStore.failPending(UiMessage.raw("发送队列操作失败"))
                toast("队列操作失败", "error")
            }
        }
    }

    fun queuePreview(item: SharedQueueItem): String {
        if (item.preview.key == UiMessage.RAW_KEY) return item.preview.args.firstOrNull().orEmpty()
        return if (item.attachmentCount > 0) "附件 × ${item.attachmentCount}" else "（空消息）"
    }

    fun insertQuote(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        if ("message-quotes-v1" !in gatewayState.capabilities) {
            toast("当前网关不支持引用回复", "info")
            return
        }
        val quoted = trimmed.lines().joinToString("\n") { "> $it" }
        val next = if (composerText.isBlank()) "$quoted\n\n" else "$quoted\n\n$composerText"
        updateComposerText(next)
    }

    /* ---------- 斜杠命令 / Agent 预设 / 工作区改动 ---------- */

    private fun slashSupported(): Boolean = "commands" in gatewayState.capabilities
    private fun presetSupported(): Boolean = "session-agent-preset" in gatewayState.capabilities
    private fun changesSupported(): Boolean = "workspace-changes-v1" in gatewayState.capabilities
    private fun localeTag(): String = Locale.getDefault().toLanguageTag()

    private fun setComposerTextRaw(text: String, saveDraft: Boolean = true) {
        composerText = text
        val sessionId = selectedSessionId
        if (sessionId != null) {
            if (saveDraft) drafts[sessionId] = text else drafts.remove(sessionId)
        }
    }

    private fun sendStoreRequest(request: GatewayRequest, onFailed: (String) -> Unit) {
        val active = currentRuntime
        if (active == null || !isConnected) {
            onFailed("尚未连接网关")
            return
        }
        scope.launch {
            val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
            if (!ok) onFailed("发送请求失败")
        }
    }

    private fun applySlash(transition: SharedSlashCommandTransition) {
        slashSnapshot = transition.snapshot
        transition.snapshot.lastError?.let { toast(slashErrorText(it), "error") }
        val replacement = transition.replacementText
        if (replacement != null) {
            setComposerTextRaw(replacement, saveDraft = false)
        } else if (transition.clearDraft) {
            setComposerTextRaw("", saveDraft = true)
        }
        transition.selectedModel?.let { selection ->
            info = info.copy(
                modelSelection = ModelChoice(selection.provider, selection.model, selection.reasoningEffort),
                modelCatalog = info.modelCatalog?.copy(current = selection)
            )
        }
        transition.commandExecution?.let { execution ->
            executeSlashCommand(execution.line, execution.allowsImages)
        }
        transition.submitText?.let { text ->
            setComposerTextRaw(text, saveDraft = false)
            sendMessage()
        }
        transition.request?.let { request ->
            sendStoreRequest(request) { message ->
                applySlash(slashStore.requestFailed(request.requestType, message))
            }
        }
        if (transition.submitText != null || transition.commandExecution != null) {
            slashSnapshot = slashStore.clearActiveCommand().snapshot
        }
    }

    private fun executeSlashCommand(line: String, allowsImages: Boolean) {
        val sessionId = selectedSessionId ?: return
        val active = currentRuntime
        if (active == null || !isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        val images = if (allowsImages) pendingImages.map { GatewayOutgoingImage(it.mediaType, it.base64, it.name) } else emptyList()
        if (allowsImages && images.isNotEmpty()) {
            drafts.remove(sessionId)
            imagesBySession.remove(sessionId)
            pendingImages = emptyList()
        }
        scope.launch {
            val ok = runCatching { active.runtime.executeCommand(line, images, sessionId) }.getOrDefault(false)
            if (!ok) toast("命令执行失败", "error")
        }
    }

    private fun applyPreset(transition: SharedSessionAgentPresetTransition) {
        presetSnapshot = transition.snapshot
        transition.error?.let { toast(uiMessageText(it), "error") }
        if (transition.refreshCommands) {
            transition.snapshot.sessionId?.let { sessionId ->
                applySlash(slashStore.invalidateCatalog(sessionId, slashSupported(), localeTag()))
            }
        }
        transition.requests.forEach { request ->
            sendStoreRequest(request) { message ->
                applyPreset(
                    presetStore.requestFailed(
                        request.requestType,
                        request.targetSessionId,
                        request.correlationId,
                        UiMessage.raw(message)
                    )
                )
            }
        }
    }

    fun selectSlashItem(id: String) {
        applySlash(slashStore.selectItem(id))
    }

    fun selectSlashOption(optionId: String) {
        applySlash(slashStore.selectOption(optionId))
    }

    fun dismissSlashMenus() {
        applySlash(slashStore.dismissMenus())
    }

    fun selectAgentPreset(presetId: String) {
        applyPreset(presetStore.select(presetId))
    }

    private fun slashErrorText(code: String): String = when (code) {
        "command-unknown" -> "未知命令"
        "command-options-unsupported" -> "该命令不支持选项"
        "command-submit-unsupported" -> "该命令暂不支持在桌面端执行"
        else -> "命令请求失败：$code"
    }

    private fun applyChanges(transition: SharedWorkspaceChangesTransition) {
        workspaceChanges = transition.snapshot
        transition.requests.forEach { request ->
            sendStoreRequest(request) { message ->
                applyChanges(changesStore.requestFailed(request.correlationId ?: ""))
                toast("加载工作区改动失败：$message", "error")
            }
        }
    }

    fun openWorkspaceChanges() {
        val sessionId = selectedSessionId ?: return
        if (!changesSupported()) {
            toast("当前网关不支持工作区改动评审", "info")
            return
        }
        modal = AppModal.WorkspaceChanges(sessionId)
        applyChanges(changesStore.open(sessionId, true, isConnected))
    }

    fun closeWorkspaceChanges() {
        modal = null
        applyChanges(changesStore.closeDiff())
    }

    fun selectWorkspaceChange(index: Int) {
        applyChanges(changesStore.selectFile(index))
    }

    fun closeWorkspaceDiff() {
        applyChanges(changesStore.closeDiff())
    }

    fun retryWorkspaceChanges() {
        applyChanges(changesStore.retrySummary())
    }

    /* ----------------------------- session list ----------------------------- */

    fun selectSession(sessionId: String?) {
        streamingUiFlushJob?.cancel()
        streamingUiFlushJob = null
        conversationUiDirty = false
        if (modal is AppModal.WorkspaceChanges || modal is AppModal.Trajectory) modal = null
        if (sessionId != null && sessionListState.sessions.none { it.id == sessionId }) {
            sessionListState = SessionListReducer.reduce(
                sessionListState,
                SessionListAction.KnownSessionAdded(sessionId, nowEpochSeconds(), hasConversation = true),
                SESSION_LABELS
            )
        }
        if (selectedSessionId != sessionId) {
            selectedSessionId?.let { drafts[it] = composerText; imagesBySession[it] = pendingImages }
        }
        sessionListState = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.Select(sessionId),
            SESSION_LABELS
        )
        if (sessionId != null) {
            sessionListState = SessionListReducer.reduce(
                sessionListState,
                SessionListAction.MarkRead(sessionId),
                SESSION_LABELS
            )
        }
        infoOpen = false
        info = InfoState()
        composerText = if (sessionId != null) drafts[sessionId].orEmpty() else ""
        pendingImages = if (sessionId != null) imagesBySession[sessionId].orEmpty() else emptyList()
        if (sessionId != null) {
            val conv = getOrCreateConversation(sessionId)
            if (conv.running) turnTimingStore.awaitStart(sessionId, conv.projector.lastSequence)
            syncConversationUi()
            if (isConnected) {
                beginSession(conv)
            }
        } else {
            conversationUi = ConversationUi()
        }
        val slashStart = if (sessionId != null && isConnected && slashSupported()) {
            slashStore.invalidateCatalog(sessionId, true, localeTag())
        } else {
            slashStore.reset(sessionId)
        }
        applySlash(slashStart)
        applyPreset(presetStore.open(sessionId, presetSupported(), isConnected))
        applyChanges(changesStore.open(sessionId, changesSupported(), isConnected))
        refreshUploadBinding()
        restoreSessionId = null
    }

    private fun beginSession(conv: SessionConversation) {
        val active = currentRuntime ?: return
        conv.subscribed = false
        scope.launch {
            runCatching { active.runtime.sendRequest(subscribeRequest(conv.sessionId)) }
            requestHistoryLatestInternal(active.runtime, conv)
        }
    }

    private fun requestHistoryLatestInternal(runtime: GatewayRuntime, conv: SessionConversation) {
        if (conv.loaded && conv.loading) return
        if (!conv.loaded) {
            conv.loading = true
            conv.error = null
        }
        conv.loadingOlder = false
        pendingHistorySessionId = conv.sessionId
        if (selectedSessionId == conv.sessionId) syncConversationUi()
        scope.launch {
            val ok = runCatching {
                runtime.requestHistory(
                    sessionId = conv.sessionId,
                    beforeSequence = null,
                    maxMessages = 60,
                    maxBytes = 4 * 1024 * 1024
                )
            }.getOrDefault(false)
            if (!ok) {
                conv.loading = false
                conv.error = "发送历史请求失败"
                if (selectedSessionId == conv.sessionId) syncConversationUi()
            }
        }
    }

    fun retryHistory() {
        val conv = selectedSessionId?.let { conversations[it] } ?: return
        conv.error = null
        conv.loading = true
        syncConversationUi()
        beginSession(conv)
    }

    fun loadOlderHistory() {
        val conv = selectedSessionId?.let { conversations[it] } ?: return
        if (conv.loadingOlder || conv.loading) return
        val before = conv.nextBeforeSeq
        if (before == null) {
            conv.hasMore = false
            syncConversationUi()
            return
        }
        val active = currentRuntime
        if (active == null || !isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        conv.loadingOlder = true
        pendingHistorySessionId = conv.sessionId
        syncConversationUi()
        scope.launch {
            val ok = runCatching {
                active.runtime.requestHistory(
                    sessionId = conv.sessionId,
                    beforeSequence = before,
                    maxMessages = 60,
                    maxBytes = 4 * 1024 * 1024,
                    historyFormatVersion = conv.historyFormatVersion ?: 1
                )
            }.getOrDefault(false)
            if (!ok) {
                conv.loadingOlder = false
                if (selectedSessionId == conv.sessionId) syncConversationUi()
            }
        }
    }

    private fun subscribeRequest(sessionId: String): GatewayRequest = GatewayRequest(
        requestType = "subscribe",
        responseKind = "subscribed",
        targetSessionId = sessionId,
        lanePolicy = GatewayRequestLanePolicy.COALESCE_LATEST,
        payload = buildJsonObject {
            put("type", JsonPrimitive("subscribe"))
            put("sessionId", JsonPrimitive(sessionId))
        }.toString()
    )

    /* ----------------------------- message send ----------------------------- */

    fun updateComposerText(value: String) {
        composerText = value
        selectedSessionId?.let { drafts[it] = value }
        applySlash(slashStore.updateInput(selectedSessionId, value, isConnected, slashSupported(), localeTag()))
    }

    fun addPendingImages(files: List<File>) {
        if (files.isEmpty()) return
        val sessionId = selectedSessionId ?: return
        scope.launch {
            var rejected = 0
            val prepared = withContext(Dispatchers.IO) {
                files.mapNotNull { file ->
                    val image = DesktopImageProcessing.prepare(file)
                    if (image == null) { rejected += 1; null } else image
                }
            }
            if (rejected > 0) toast("有 $rejected 个文件无法作为图片读取", "error")
            if (prepared.isEmpty()) return@launch
            appendPreparedImages(sessionId, prepared)
        }
    }

    fun pasteClipboardImage() {
        val sessionId = selectedSessionId ?: return
        if (!DesktopImageProcessing.hasClipboardImage()) return
        scope.launch {
            val image = withContext(Dispatchers.IO) { DesktopImageProcessing.readClipboardImage() }
            if (image == null) {
                toast("剪贴板图片读取失败", "error")
                return@launch
            }
            appendPreparedImages(sessionId, listOf(image))
        }
    }

    fun handleDroppedFiles(files: List<File>) {
        if (files.isEmpty()) return
        if (selectedSessionId == null) {
            toast("请先打开一个会话", "info")
            return
        }
        val images = files.filter { DesktopImageProcessing.isSupportedImage(it.name) }
        val others = files.filterNot { DesktopImageProcessing.isSupportedImage(it.name) }
        if (images.isNotEmpty()) addPendingImages(images)
        if (others.isNotEmpty()) importUploads(others)
    }

    private fun appendPreparedImages(sessionId: String, prepared: List<DesktopImageProcessing.PreparedImage>) {
        val existing = pendingImages
        val accepted = prepared.take((4 - existing.size).coerceAtLeast(0))
        if (prepared.size > accepted.size) toast("最多添加 4 张图片", "error")
        if (accepted.isEmpty()) return
        val next = existing + accepted.map { image ->
            PendingImage(
                name = image.name,
                mediaType = image.mediaType,
                bytes = image.bytes.size.toLong(),
                base64 = Base64.getEncoder().encodeToString(image.bytes)
            )
        }
        pendingImages = next
        imagesBySession[sessionId] = next
    }

    fun removePendingImage(index: Int) {
        val sessionId = selectedSessionId ?: return
        val next = pendingImages.toMutableList()
        if (index !in next.indices) return
        next.removeAt(index)
        pendingImages = next
        if (next.isEmpty()) imagesBySession.remove(sessionId) else imagesBySession[sessionId] = next
    }

    fun sendMessage() {
        val sessionId = selectedSessionId ?: return
        if (!isConnected) {
            toast("尚未连接网关", "error")
            return
        }
        val active = currentRuntime ?: return
        val conv = getOrCreateConversation(sessionId)
        if (conv.pendingSending) return
        val text = composerText.trim()
        val imagesToSend = pendingImages
        val uploadIds = uploadDrafts.map { it.id }
        if (text.isEmpty() && imagesToSend.isEmpty() && uploadIds.isEmpty()) return
        val slashExecution = slashStore.commandExecutionForInput(text)
        if (slashExecution != null) {
            executeSlashCommand(slashExecution.line, slashExecution.allowsImages)
            drafts.remove(sessionId)
            imagesBySession.remove(sessionId)
            composerText = ""
            pendingImages = emptyList()
            slashSnapshot = slashStore.clearActiveCommand().snapshot
            return
        }
        if (uploadIds.isNotEmpty()) {
            if (uploadPreparing || uploadSessionId != sessionId) {
                toast("文件正在准备中，请稍候", "info")
                return
            }
            if (!uploadStore.canSend()) {
                toast("文件尚未上传完成，请稍候或重试", "info")
                return
            }
        }
        val uploadReceipts = if (uploadIds.isNotEmpty()) uploadStore.receipts() else emptyList()
        val requestId = if (uploadIds.isEmpty()) {
            UUID.randomUUID().toString()
        } else {
            val imageKey = imagesToSend.joinToString("|") { it.name + ":" + it.base64.length }
            uploadStore.submission(text, "$imageKey|${settings.sendMode}", UUID.randomUUID().toString())
        }
        val outgoing = imagesToSend.map { GatewayOutgoingImage(it.mediaType, it.base64, it.name) }
        conv.pendingSends.add(PendingSend(requestId, sessionId, text, imagesToSend, System.currentTimeMillis()))
        conv.pendingSending = true
        drafts.remove(sessionId)
        imagesBySession.remove(sessionId)
        composerText = ""
        pendingImages = emptyList()
        syncConversationUi()
        val zone = TimeZone.getDefault().id
        val textParts = if ("message-quotes-v1" in gatewayState.capabilities) GatewayQuoteTextParts.parse(text) else null
        scope.launch {
            val ok = runCatching {
                active.runtime.sendMessage(
                    text = text,
                    images = outgoing,
                    sessionId = sessionId,
                    workspaceId = null,
                    clientTimeZone = zone,
                    mode = settings.sendMode,
                    receipts = uploadReceipts,
                    requestId = requestId,
                    textParts = textParts
                )
            }.getOrDefault(false)
            if (ok) {
                if (uploadIds.isNotEmpty()) acceptedUploads(uploadIds)
            } else {
                restorePendingSend(sessionId, requestId)
                toast("发送失败，请重试", "error")
            }
        }
    }

    private fun restorePendingSend(sessionId: String?, requestId: String?) {
        val candidates = if (sessionId != null) listOfNotNull(conversations[sessionId]) else conversations.values.toList()
        for (conv in candidates) {
            val index = when {
                requestId != null -> conv.pendingSends.indexOfFirst { it.requestId == requestId }
                conv.pendingSends.isNotEmpty() -> 0
                else -> -1
            }
            if (index < 0) continue
            val pending = conv.pendingSends.removeAt(index)
            conv.pendingSending = conv.pendingSends.isNotEmpty()
            if (selectedSessionId == conv.sessionId && composerText.isBlank() && pendingImages.isEmpty()) {
                composerText = pending.text
                drafts[conv.sessionId] = pending.text
                pendingImages = pending.images
                if (pending.images.isNotEmpty()) imagesBySession[conv.sessionId] = pending.images
            }
            if (selectedSessionId == conv.sessionId) syncConversationUi()
            return
        }
    }

    fun stopGeneration() {
        val sessionId = selectedSessionId ?: return
        val active = currentRuntime ?: return
        scope.launch {
            runCatching { active.runtime.sendRequest(GatewayRequests.sessionCancel(sessionId)) }
        }
    }

    /* ----------------------------- info drawer ----------------------------- */

    fun toggleInfoDrawer() {
        val sessionId = selectedSessionId ?: return
        if (infoOpen) {
            infoOpen = false
            return
        }
        infoOpen = true
        info = InfoState(
            sessionId = sessionId,
            modelsLoading = true,
            permissionsLoading = true,
            usageLoading = true
        )
        requestInfo(sessionId)
    }

    fun refreshInfo() {
        val sessionId = selectedSessionId ?: return
        info = info.copy(
            sessionId = sessionId,
            modelsLoading = info.modelCatalog == null,
            permissionsLoading = info.permissions == null,
            usageLoading = true,
            modelsError = null,
            permissionsError = null,
            usageError = null
        )
        requestInfo(sessionId)
    }

    private fun requestInfo(sessionId: String) {
        val active = currentRuntime ?: return
        scope.launch {
            runCatching {
                active.runtime.sendRequest(GatewayRequests.sessionControl("models", sessionId))
                active.runtime.sendRequest(GatewayRequests.sessionControl("permission-options", sessionId))
                active.runtime.sendRequest(GatewayRequests.sessionControl("context-usage", sessionId))
                active.runtime.sendRequest(GatewayRequests.sessionControl("session-stats", sessionId))
            }.onFailure {
                info = info.copy(
                    modelsLoading = false,
                    permissionsLoading = false,
                    usageLoading = false,
                    modelsError = errorMessage(it),
                    permissionsError = errorMessage(it),
                    usageError = errorMessage(it)
                )
            }
        }
    }

    fun selectModel(provider: String, model: String, effort: String?) {
        val sessionId = selectedSessionId ?: return
        val active = currentRuntime ?: return
        info = info.copy(modelSelection = ModelChoice(provider, model, effort))
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.selectModel(sessionId, provider, model, effort))
            }.getOrDefault(false)
            if (!ok) toast("切换模型失败", "error")
        }
    }

    fun selectPermission(value: String) {
        val sessionId = selectedSessionId ?: return
        val active = currentRuntime ?: return
        info = info.copy(permissions = info.permissions?.copy(currentValue = value))
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.setPermission(sessionId, value))
            }.getOrDefault(false)
            if (!ok) toast("切换权限失败", "error")
        }
    }

    fun saveDefaultModel() {
        val selection = info.modelSelection ?: return
        val active = currentRuntime ?: return
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(GatewayRequests.saveDefaultModel(selection.provider, selection.model, selection.effort))
            }.getOrDefault(false)
            if (ok) toast("已保存为默认模型", "success") else toast("保存默认模型失败", "error")
        }
    }

    /* ----------------------------- question / approval ----------------------------- */

    fun submitQuestion(rpcId: String, answers: List<GatewayQuestionAnswer>) {
        val active = currentRuntime ?: return
        val connected = isConnected
        val answersJson = desktopJson.encodeToString(ListSerializer(GatewayQuestionAnswer.serializer()), answers)
        val result = questionStore.submitAnswer(rpcId, answersJson, connected)
        applyQuestionResult(result)
        val effectJson = result.effectJson ?: return
        val effect = runCatching { desktopJson.decodeFromString(SharedQuestionEffect.serializer(), effectJson) }.getOrNull() ?: return
        if (effect.action != "answer") return
        scope.launch {
            val ok = runCatching {
                active.runtime.answerQuestion(effect.rpcId, effect.sessionId, effect.answers.orEmpty())
            }.getOrDefault(false)
            if (!ok) applyQuestionResult(questionStore.requestFailed(rpcId, "发送回答失败"))
        }
    }

    fun cancelQuestion(rpcId: String) {
        val active = currentRuntime ?: return
        val result = questionStore.submitCancel(rpcId, isConnected)
        applyQuestionResult(result)
        val effectJson = result.effectJson ?: return
        val effect = runCatching { desktopJson.decodeFromString(SharedQuestionEffect.serializer(), effectJson) }.getOrNull() ?: return
        if (effect.action != "cancel") return
        scope.launch {
            val ok = runCatching { active.runtime.cancelQuestion(effect.rpcId, effect.sessionId) }.getOrDefault(false)
            if (!ok) applyQuestionResult(questionStore.requestFailed(rpcId, "发送取消失败"))
        }
    }

    private fun applyQuestionResult(result: SharedQuestionResult) {
        result.snapshotJson?.let(::decodeQuestions)
        if (!result.isSuccess) {
            result.errorMessage?.let { toast(it, "error") }
        }
    }

    fun answerApproval(rpcId: String, outcome: String) {
        val active = currentRuntime ?: return
        val result = approvalStore.submitDecision(rpcId, outcome, isConnected)
        applyApprovalResult(result)
        val effectJson = result.effectJson ?: return
        val effect = runCatching { desktopJson.decodeFromString(SharedApprovalEffect.serializer(), effectJson) }.getOrNull() ?: return
        if (effect.action != "respond") return
        val wireOutcome = when (effect.outcome) {
            "allowed-once" -> GatewayApprovalOutcome.ALLOWED_ONCE
            "rejected" -> GatewayApprovalOutcome.REJECTED
            else -> return
        }
        scope.launch {
            val ok = runCatching {
                active.runtime.sendRequest(
                    GatewayRequests.approvalResponse(effect.rpcId, effect.sessionId, effect.approvalId, wireOutcome)
                )
            }.getOrDefault(false)
            if (!ok) applyApprovalResult(approvalStore.requestFailed(rpcId, "发送审批结果失败"))
        }
    }

    private fun applyApprovalResult(result: SharedApprovalResult) {
        result.snapshotJson?.let(::decodeApprovals)
        if (!result.isSuccess) {
            result.errorMessage?.let { toast(it, "error") }
        }
    }

    /* ----------------------------- file uploads ----------------------------- */

    fun importUploads(files: List<File>) {
        if (files.isEmpty()) return
        val sessionId = selectedSessionId
        if (!uploadSupported) {
            toast("当前网关不支持文件上传", "info")
            return
        }
        if (sessionId == null || uploadConnectionKey == null) {
            toast("尚未连接网关", "error")
            return
        }
        if (uploadPreparing) return
        val token = uploadContext
        uploadPreparing = true
        scope.launch {
            try {
                val capacity = (20 - uploadDrafts.size).coerceAtLeast(0)
                for (source in files.take(capacity)) {
                    val id = UUID.randomUUID().toString()
                    try {
                        val prepared = withContext(Dispatchers.IO) { uploadFiles.prepare(source, id) }
                        if (uploadContext != token) {
                            uploadFiles.delete(id)
                            continue
                        }
                        applyUpload(uploadStore.add(id, prepared.name, prepared.size, prepared.sha256))
                    } catch (failure: Exception) {
                        if (failure is CancellationException) throw failure
                        uploadFiles.delete(id)
                        toast(
                            if (failure is UiMessageException) uiMessageText(failure.uiMessage)
                            else failure.message ?: "文件准备失败",
                            "error"
                        )
                    }
                }
            } finally {
                if (uploadContext == token) uploadPreparing = false
            }
        }
    }

    fun retryUpload(id: String) {
        applyUpload(uploadStore.retry(id))
    }

    fun removeUpload(id: String) {
        applyUpload(uploadStore.remove(id))
        uploadFiles.delete(id)
    }

    fun clearUploads() {
        uploadContext = UUID.randomUUID().toString()
        uploadPreparing = false
        uploadTimeouts.values.forEach { it.cancel() }
        uploadTimeouts.clear()
        applyUpload(uploadStore.clear())
        uploadFiles.clear()
    }

    fun uploadDraftStatusText(draft: SharedUploadDraft): String = when (draft.status) {
        "waiting" -> "等待上传"
        "opening" -> "准备上传…"
        "uploading" -> if (draft.size > 0) {
            "上传中 ${(draft.confirmedBytes * 100 / draft.size).coerceIn(0, 100)}%"
        } else "上传中…"
        "committing" -> "校验中…"
        "ready" -> "已就绪"
        "error" -> draft.error?.let(::uiMessageText) ?: "上传失败"
        else -> draft.status
    }

    private fun acceptedUploads(ids: List<String>) {
        for (id in ids) {
            applyUpload(uploadStore.remove(id))
            uploadFiles.delete(id)
        }
    }

    private fun applyUpload(transition: SharedUploadTransition) {
        uploadDrafts = transition.drafts
        for (request in transition.requests) {
            val active = currentRuntime
            if (active == null || !isConnected) {
                if (request.requestType != "file-upload-cancel") request.correlationId?.let(::uploadTimedOut)
                continue
            }
            scope.launch {
                val ok = runCatching { active.runtime.sendRequest(request) }.getOrDefault(false)
                if (!ok && request.requestType != "file-upload-cancel") request.correlationId?.let(::uploadTimedOut)
            }
        }
        transition.watch?.let(::watchUpload)
        val read = transition.read ?: return
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { uploadFiles.readChunk(read.id, read.offset, read.length) }
            }
            result.onSuccess { data ->
                applyUpload(uploadStore.chunkReady(read.token, data, read.length))
            }.onFailure { failure ->
                if (failure is CancellationException) throw failure
                applyUpload(
                    uploadStore.readFailed(
                        read.token,
                        failure.message?.let(UiMessage::raw) ?: UiMessage("upload.readFailed")
                    )
                )
            }
        }
    }

    private fun watchUpload(request: GatewayRequest) {
        if (request.requestType == "file-upload-cancel") return
        val id = request.correlationId ?: return
        uploadTimeouts.remove(id)?.cancel()
        val job = scope.launch {
            delay(request.timeoutMilliseconds ?: 30_000)
            uploadTimeouts.remove(id)
            uploadTimedOut(id)
        }
        uploadTimeouts[id] = job
    }

    private fun uploadTimedOut(requestId: String) {
        applyUpload(uploadStore.timedOut(requestId))
    }

    /* ----------------------------- attachment loading ----------------------------- */

    fun requestAttachment(sessionId: String, attachment: GatewayImageAttachment) {
        val key = "$sessionId:${attachment.attachmentId}"
        if (images.containsKey(key) || imageFailed.containsKey(key) || !imageRequests.add(key)) return
        val active = currentRuntime ?: run {
            imageRequests.remove(key)
            return
        }
        scope.launch {
            val ok = runCatching { active.runtime.requestAttachment(sessionId, attachment.attachmentId) }.getOrDefault(false)
            if (!ok) {
                imageRequests.remove(key)
                imageFailed[key] = true
            }
        }
    }

    /* ----------------------------- frame handling ----------------------------- */

    private fun handleFrame(active: ActiveRuntime, frame: GatewayFrame, correlatedSessionId: String?, rawJson: String = "") {
        when (frame.kind) {
            "commands", "command-options", "command-selected", "command-executed" -> {
                if (rawJson.isNotBlank()) applySlash(slashStore.acceptFrame(rawJson))
            }
            "file-upload-opened", "file-upload-chunk-accepted", "file-upload-completed", "file-upload-cancelled" -> {
                frame.requestId?.let { uploadTimeouts.remove(it)?.cancel() }
                applyUpload(uploadStore.accept(frame))
            }
            "file-list", "file-resolved", "file-download-opened", "file-download-chunk", "file-download-cancelled" -> {
                handleFileFrames(frame, rawJson)
            }
            "plugin-catalog", "plugin-detail", "plugin-versions", "plugin-bundle-set-enabled",
            "plugin-entry-set-enabled", "plugin-update-state", "plugin-install-state",
            "plugin-install-log", "plugin-update-result", "plugins-changed" -> {
                handlePluginFrame(frame)
            }
            "schedule-list", "schedule-catalog", "schedule-create", "schedule-edit", "schedule-run",
            "schedule-delete-inactive", "schedule-update", "schedule-delete", "schedule-changed" -> {
                handleScheduleFrame(frame)
            }
            "agent-presets", "session-agent-preset", "session-agent-preset-updated", "select-agent-preset" -> {
                applyPreset(presetStore.accept(frame))
            }
            "event", "history", "session-snapshot", "workspace-changes-summary", "workspace-changes-diff", "error" -> {
                applyChanges(changesStore.accept(frame))
            }
            else -> Unit
        }
        if (frame.kind == "sent" || frame.kind == "command-executed") {
            applyPreset(presetStore.accept(frame))
        }
        when (frame.kind) {
            "session-pins" -> {
                pinnedSessionIds = frame.pinnedSessionIds.orEmpty()
                return
            }
            "session-pin-set", "queue-item-updated", "session-queues", "session-queue" -> {
                if (frame.kind != "session-pin-set") handleQueueFrame(rawJson, frame)
                return
            }
            "search" -> {
                handleSearchFrame(frame)
                return
            }
            else -> Unit
        }
        when (frame.kind) {
            "workspaces" -> handleWorkspaces(frame)
            "directories" -> handleDirectoriesFrame(frame)
            "directory-create" -> handleDirectoryCreateFrame(frame)
            "workspace-create" -> handleWorkspaceCreateFrame(frame)
            "sessions" -> handleSessions(frame)
            "session-archives", "session-archived" -> handleArchived(frame)
            "session-title-changed", "session-renamed" -> handleTitleChanged(frame)
            "session-status" -> handleSessionStatus(frame)
            "session-created" -> handleSessionCreated(active, frame)
            "sent" -> handleSent(frame)
            "event" -> handleLiveEvent(frame)
            "history" -> handleHistory(frame, correlatedSessionId)
            "subscribed" -> {
                frame.sessionId?.let { conversations[it]?.subscribed = true }
            }
            "host" -> {
                hostSnapshot = GatewayHostSnapshot(
                    version = frame.version,
                    dshVersion = frame.dshVersion,
                    cwd = frame.cwd,
                    provider = frame.provider,
                    model = frame.model,
                    attachedSessions = frame.attachedSessions,
                    canOpenPath = frame.canOpenPath
                )
            }
            "models" -> handleModelsFrame(frame)
            "select-model" -> {
                val selected = frame.selected?.let {
                    runCatching { desktopJson.decodeFromJsonElement(GatewayModelSelection.serializer(), it.toJsonElement()) }.getOrNull()
                }
                if (selected != null && (frame.sessionId == null || frame.sessionId == selectedSessionId)) {
                    info = info.copy(
                        modelCatalog = info.modelCatalog?.copy(current = selected),
                        modelSelection = ModelChoice(selected.provider, selected.model, selected.reasoningEffort)
                    )
                }
            }
            "permission-options", "permission" -> handlePermissionsFrame(frame)
            "context-usage" -> {
                if (frame.sessionId == null || frame.sessionId == selectedSessionId) {
                    info = info.copy(
                        context = GatewayContextSnapshot(
                            asOfSeq = frame.asOfSeq,
                            tokenUsage = frame.tokenUsage,
                            pressure = frame.contextPressure
                        ),
                        usageLoading = false,
                        usageError = null
                    )
                }
            }
            "session-stats" -> {
                if (frame.sessionId == null || frame.sessionId == selectedSessionId) {
                    info = info.copy(
                        stats = GatewaySessionStatsSnapshot(
                            asOfSeq = frame.asOfSeq,
                            stats = frame.sessionStats,
                            tokenUsage = frame.tokenUsage?.let { GatewaySessionTokenUsage(it.totals) },
                            contextPressure = frame.contextPressure
                        ),
                        usageLoading = false,
                        usageError = null
                    )
                }
            }
            "save-default-model" -> toast("已保存为默认模型", "success")
            "question-requested" -> handleQuestionRequested(frame)
            "question-response" -> handleQuestionResponse(frame)
            "question-resolved" -> frame.rpcId?.let { applyQuestionResult(questionStore.resolved(it)) }
            "approval-requested" -> handleApprovalRequested(frame)
            "approval-response" -> handleApprovalResponse(frame)
            "approval-resolved" -> frame.rpcId?.let { applyApprovalResult(approvalStore.resolved(it)) }
            "attachment" -> handleAttachmentFrame(active, frame, correlatedSessionId)
            "session-cancelled" -> if (frame.accepted == false) toast("当前没有可停止的生成", "info")
            "error" -> handleErrorFrame(frame, rawJson)
            else -> Unit
        }
    }

    private fun handleWorkspaces(frame: GatewayFrame) {
        val items = frame.items.orEmpty().mapNotNull { item ->
            runCatching { desktopJson.decodeFromJsonElement(GatewayWorkspace.serializer(), item.toJsonElement()) }.getOrNull()
        }.filter { it.workspaceId.isNotBlank() }
        workspaceList = items
        workspacesLoaded = true
        frame.archivedSessionIds?.let { ids ->
            sessionListState = SessionListReducer.reduce(
                sessionListState,
                SessionListAction.SetArchivedSessionIds(ids.toSet()),
                SESSION_LABELS
            )
        }
    }

    private fun handleSessions(frame: GatewayFrame) {
        val items = frame.items.orEmpty().mapNotNull { item ->
            runCatching { desktopJson.decodeFromJsonElement(GatewaySessionSummary.serializer(), item.toJsonElement()) }.getOrNull()
        }.filter { it.sessionId.isNotBlank() }
        val reduced = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.RemoteSessionsReceived(items),
            SESSION_LABELS
        )
        // 空白会话没有可展示标题：共享 reducer 的路径末段兜底对 Windows 路径和普通目录名不够友好，
        // 桌面端统一展示为“新会话 + 短 ID”。
        sessionListState = reduced.copy(
            sessions = reduced.sessions.map { session ->
                if (session.hasConversation == false) session.copy(title = desktopBlankTitle(session.id)) else session
            }
        )
        sessionsLoaded = true
        val restore = restoreSessionId
        if (restore != null && selectedSessionId == null) {
            restoreSessionId = null
            if (sessionListState.sessions.any { it.id == restore } && restore !in sessionListState.archivedSessionIds) {
                selectSession(restore)
            }
        }
    }

    private fun handleArchived(frame: GatewayFrame) {
        val archived = frame.archivedSessionIds?.toSet()
            ?: frame.sessionId?.let { sessionListState.archivedSessionIds + it }
            ?: return
        sessionListState = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.SetArchivedSessionIds(archived),
            SESSION_LABELS
        )
        if (selectedSessionId != null && selectedSessionId in archived) {
            selectSession(null)
        }
    }

    private fun handleTitleChanged(frame: GatewayFrame) {
        val id = frame.sessionId ?: return
        val title = frame.title?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val seq = maxOf(frame.seq ?: 0, (sessionListState.titleSequences[id] ?: -1) + 1)
        val record = SessionEvent(
            id,
            seq,
            normalizeEpoch(frame.time ?: nowEpochSeconds()),
            GatewayEvent(type = "session/title", text = title)
        )
        sessionListState = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.EventReceived(record, nowEpochSeconds()),
            SESSION_LABELS
        )
    }

    private fun handleSessionStatus(frame: GatewayFrame) {
        val id = frame.sessionId ?: return
        val running = frame.running ?: return
        updateSessionSummary(id) { it.copy(isRunning = running) }
        conversations[id]?.let { conv ->
            conv.running = running
            if (selectedSessionId == id) syncConversationUi()
        }
    }

    private fun handleSessionCreated(active: ActiveRuntime, frame: GatewayFrame) {
        val requestId = frame.requestId
        val pending = if (requestId != null) pendingCreates.remove(requestId) else pendingCreates.keys.firstOrNull()?.let { pendingCreates.remove(it) }
        pending?.timeout?.cancel()
        val sessionId = frame.sessionId ?: return
        val workspaceId = pending?.workspaceId
        val current = modal
        if (current is AppModal.NewSession && (requestId == null || current.requestId == requestId || pending != null)) {
            modal = null
        }
        if (workspaceId != null) {
            workspaceList = workspaceList.map { workspace ->
                if (workspace.workspaceId == workspaceId && sessionId !in workspace.sessionIds) {
                    workspace.copy(sessionIds = listOf(sessionId) + workspace.sessionIds)
                } else workspace
            }
            hostStore.updateEndpointState(active.profileId, null, workspaceId)
        }
        sessionListState = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.KnownSessionAdded(sessionId, nowEpochSeconds(), hasConversation = false),
            SESSION_LABELS
        )
        selectSession(sessionId)
        scope.launch {
            runCatching {
                active.runtime.sendRequest(GatewayRequests.simple("workspaces"))
                active.runtime.sendRequest(GatewayRequests.simple("sessions"))
            }
        }
    }

    private fun handleSent(frame: GatewayFrame) {
        val sessionId = frame.sessionId ?: return
        sessionListState = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.MessageSent(
                sessionId = sessionId,
                agentPreset = frame.agentPreset,
                insertedAtEpochSeconds = normalizeEpoch(frame.time ?: nowEpochSeconds())
            ),
            SESSION_LABELS
        )
        val conv = getOrCreateConversation(sessionId)
        val requestId = frame.requestId
        val index = if (requestId != null) conv.pendingSends.indexOfFirst { it.requestId == requestId }
        else if (conv.pendingSends.isNotEmpty()) 0 else -1
        if (index >= 0) conv.pendingSends.removeAt(index)
        conv.pendingSending = conv.pendingSends.isNotEmpty()
        if (selectedSessionId == sessionId) syncConversationUi()
    }

    private fun handleLiveEvent(frame: GatewayFrame) {
        val sessionId = frame.sessionId ?: return
        val seq = frame.seq ?: return
        val time = frame.time ?: return
        val event = frame.event ?: return
        val record = SessionEvent(sessionId, seq, time, event)
        applyLiveEvent(record)
    }

    private fun applyLiveEvent(record: SessionEvent) {
        val sessionId = record.sessionId
        val event = record.event
        turnTimingStore.receiveLiveEvent(
            sessionId, record.seq, normalizeEpoch(record.time), event.type, monotonicSeconds()
        )
        // 流式 chunk 只影响对话投影：不重建会话列表，避免侧栏每个 token 都重组。
        val metadataEvent = event.type in SESSION_METADATA_EVENTS
        if (metadataEvent || sessionListState.sessions.none { it.id == sessionId }) {
            sessionListState = SessionListReducer.reduce(
                sessionListState,
                SessionListAction.EventReceived(record, normalizeEpoch(record.time)),
                SESSION_LABELS
            )
            if (sessionListState.sessions.none { it.id == sessionId }) {
                sessionListState = SessionListReducer.reduce(
                    sessionListState,
                    SessionListAction.KnownSessionAdded(sessionId, normalizeEpoch(record.time), hasConversation = true),
                    SESSION_LABELS
                )
            }
        }
        if (event.type == "turn/start" || event.type == "user/message") {
            updateSessionSummary(sessionId) { it.copy(isRunning = true) }
        } else if (event.type == "turn/end") {
            updateSessionSummary(sessionId) { it.copy(isRunning = false) }
        }
        val conv = getOrCreateConversation(sessionId)
        if (!conv.events.containsKey(record.seq)) {
            conv.events[record.seq] = record
            if (record.seq > conv.projector.lastSequence) {
                runCatching { conv.projector.foldWithOperations(listOf(record)) }
                    .onFailure { conv.rebuild() }
                conv.items = conv.projector.items
            } else {
                conv.rebuild()
            }
            conv.loaded = true
            conv.running = when (event.type) {
                "turn/start", "user/message" -> true
                "turn/end" -> false
                else -> conv.running
            }
        }
        if (event.type == "turn/end") {
            val focused = selectedSessionId == sessionId
            if (!focused && settings.notifications) {
                notifier.notify("回复已完成", sessionTitle(sessionId))
            }
        }
        if (selectedSessionId == sessionId) {
            if (event.type == "assistant/chunk") {
                scheduleStreamingUiSync()
            } else {
                syncConversationUi()
            }
        }
    }

    /** 流式 token 合并刷新：投影仍在每个事件上顺序累计，UI 快照最多约 20 次/秒提交。 */
    private fun scheduleStreamingUiSync() {
        conversationUiDirty = true
        val now = System.currentTimeMillis()
        val elapsed = now - lastConversationUiSyncAt
        if (elapsed >= STREAMING_UI_INTERVAL_MS) {
            streamingUiFlushJob?.cancel()
            streamingUiFlushJob = null
            syncConversationUi()
            return
        }
        if (streamingUiFlushJob?.isActive == true) return
        streamingUiFlushJob = scope.launch {
            delay(STREAMING_UI_INTERVAL_MS - elapsed)
            streamingUiFlushJob = null
            if (conversationUiDirty) syncConversationUi()
        }
    }

    private fun handleHistory(frame: GatewayFrame, correlatedSessionId: String?) {
        val sessionId = frame.sessionId ?: correlatedSessionId ?: pendingHistorySessionId ?: return
        val conv = getOrCreateConversation(sessionId)
        val incoming = frame.events.orEmpty().mapNotNull { raw ->
            runCatching { raw.normalized(sessionId) }.getOrNull()
        }
        for (record in incoming) conv.events[record.seq] = record
        val boundaries = incoming.mapNotNull { record ->
            when (record.event.type) {
                "turn/start" -> SharedTurnBoundary(record.seq, normalizeEpoch(record.time), true)
                "turn/end" -> SharedTurnBoundary(record.seq, normalizeEpoch(record.time), false)
                else -> null
            }
        }
        if (boundaries.isNotEmpty()) turnTimingStore.receiveHistory(sessionId, boundaries)
        conv.rebuild()
        if (frame.historyFormatVersion != null) conv.historyFormatVersion = frame.historyFormatVersion
        else if (conv.historyFormatVersion == null) conv.historyFormatVersion = 1
        conv.hasMore = frame.hasMore == true
        conv.nextBeforeSeq = frame.nextBeforeSeq
        if (!conv.hasMore) conv.nextBeforeSeq = null
        conv.loaded = true
        conv.loading = false
        conv.loadingOlder = false
        conv.error = null
        sessionListState = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.KnownSessionAdded(
                sessionId,
                nowEpochSeconds(),
                hasConversation = incoming.any {
                    it.event.type in setOf("user/message", "assistant/message", "turn/start", "turn/end")
                }
            ),
            SESSION_LABELS
        )
        sessionListState = SessionListReducer.reduce(
            sessionListState,
            SessionListAction.HistoryReceived(sessionId, incoming),
            SESSION_LABELS
        )
        if (selectedSessionId == sessionId) syncConversationUi()
    }

    private fun handleModelsFrame(frame: GatewayFrame) {
        if (!infoOpen) return
        if (frame.sessionId != null && frame.sessionId != selectedSessionId) return
        val groups = frame.groups.orEmpty().mapNotNull { group ->
            runCatching { desktopJson.decodeFromJsonElement(GatewayModelGroup.serializer(), group.toJsonElement()) }.getOrNull()
        }
        val catalog = GatewayModelCatalog(current = frame.current, routable = frame.routable != false, groups = groups)
        val selection = frame.current?.let { ModelChoice(it.provider, it.model, it.reasoningEffort) }
            ?: info.modelSelection?.takeIf { choice ->
                groups.any { group -> group.id == choice.provider && group.models.any { it.id == choice.model } }
            }
        info = info.copy(
            modelsLoading = false,
            modelsError = null,
            modelCatalog = catalog,
            modelSelection = selection
        )
    }

    private fun handlePermissionsFrame(frame: GatewayFrame) {
        if (!infoOpen) return
        if (frame.sessionId != null && frame.sessionId != selectedSessionId) return
        val previous = info.permissions
        val next = frame.sessionPermissions?.let { permissions ->
            if (frame.kind == "permission" && permissions.currentValue == null) {
                permissions.copy(currentValue = frame.set ?: previous?.currentValue)
            } else permissions
        } ?: previous?.let { p -> if (frame.kind == "permission" && frame.set != null) p.copy(currentValue = frame.set) else p }
        info = info.copy(
            permissionsLoading = false,
            permissionsError = null,
            permissions = next
        )
    }

    private fun handleQuestionRequested(frame: GatewayFrame) {
        val rpcId = frame.rpcId ?: return
        val sessionId = frame.sessionId ?: return
        val questionsList = frame.questions.orEmpty()
        if (questionsList.isEmpty()) return
        val request = GatewayPendingQuestionRequest(rpcId, sessionId, questionsList, frame.replay == true)
        val result = questionStore.requestReceived(desktopJson.encodeToString(GatewayPendingQuestionRequest.serializer(), request))
        applyQuestionResult(result)
        if (selectedSessionId != sessionId && frame.replay != true && settings.notifications) {
            notifier.notify("Agent 需要你的回答", sessionTitle(sessionId))
        }
    }

    private fun handleQuestionResponse(frame: GatewayFrame) {
        val rpcId = frame.rpcId ?: return
        val action = frame.action ?: "answer"
        val accepted = frame.accepted == true
        val reason = frame.reason
        if (accepted && action == "cancel") {
            // 取消成功后由 question-resolved 移除；若网关未发送 resolved，这里也清理一次。
            applyQuestionResult(questionStore.resolved(rpcId))
        } else {
            applyQuestionResult(questionStore.responseReceived(rpcId, action, accepted, reason))
            if (!accepted && reason == "not-pending") {
                applyQuestionResult(questionStore.resolved(rpcId))
                toast("该问题已不再等待回答", "info")
            }
        }
    }

    private fun handleApprovalRequested(frame: GatewayFrame) {
        val rpcId = frame.rpcId ?: return
        val sessionId = frame.sessionId ?: return
        val approvalId = frame.approvalId ?: return
        val toolName = frame.toolName ?: return
        val request = GatewayPendingApprovalRequest(
            rpcId = rpcId,
            sessionId = sessionId,
            approvalId = approvalId,
            toolName = toolName,
            callId = frame.callId,
            reason = frame.reason,
            displayReason = frame.displayReason,
            replay = frame.replay == true
        )
        applyApprovalResult(approvalStore.requestReceived(desktopJson.encodeToString(GatewayPendingApprovalRequest.serializer(), request)))
        if (selectedSessionId != sessionId && frame.replay != true && settings.notifications) {
            notifier.notify("工具审批请求", "${toolName} · ${sessionTitle(sessionId)}")
        }
    }

    private fun handleApprovalResponse(frame: GatewayFrame) {
        val rpcId = frame.rpcId ?: return
        val outcome = frame.outcome ?: return
        applyApprovalResult(approvalStore.responseReceived(rpcId, outcome, frame.accepted == true, frame.reason))
    }

    private fun handleAttachmentFrame(active: ActiveRuntime, frame: GatewayFrame, correlatedSessionId: String?) {
        val attachment = frame.attachment ?: return
        val sessionId = frame.sessionId ?: correlatedSessionId ?: return
        val key = "$sessionId:${attachment.attachmentId}"
        scope.launch {
            val bytes = runCatching { active.runtime.readCachedAttachment(sessionId, attachment.attachmentId) }.getOrNull()
            val bitmap = if (bytes != null) withContext(Dispatchers.Default) { DesktopImages.decode(bytes) } else null
            imageRequests.remove(key)
            val waiters = markdownAttachmentWaiters.remove(key)
            if (bitmap != null) {
                images[key] = bitmap
                waiters?.forEach { markdownKey ->
                    markdownImages[markdownKey] = bitmap
                    markdownImageTasks.remove(markdownKey)
                }
            } else {
                imageFailed[key] = true
                waiters?.forEach { markdownKey ->
                    markdownImageFailed[markdownKey] = true
                    markdownImageTasks.remove(markdownKey)
                }
            }
        }
    }

    private fun handleErrorFrame(frame: GatewayFrame, rawJson: String = "") {
        val requestType = frame.requestType
        val message = frame.message ?: frame.code ?: "网关请求失败"
        when (requestType) {
            "plugin-catalog", "plugin-detail", "plugin-versions", "plugin-bundle-set-enabled",
            "plugin-entry-set-enabled", "plugin-update" -> {
                handlePluginFrame(frame)
                return
            }
            "schedule-catalog", "schedule-list" -> {
                scheduleListRequestId = null
                scheduledTasksLoading = false
                scheduledTasksError = message
                return
            }
            "schedule-create", "schedule-edit", "schedule-run", "schedule-delete-inactive",
            "schedule-update", "schedule-delete" -> {
                if (scheduleMutationRequestId == null || frame.requestId == null || frame.requestId == scheduleMutationRequestId) {
                    finishScheduleMutation(scheduleFailureMessage(frame.code, message))
                }
                return
            }
            "file-resolve", "file-list", "file-download-open", "file-download-read", "file-download-cancel" -> {
                handleFileFrames(frame, rawJson)
                return
            }
            "directories" -> {
                directoryBrowser = directoryBrowser.copy(loading = false, error = message)
                return
            }
            "directory-create" -> {
                if (pendingWorkspaceDirectoryParent != null) {
                    pendingWorkspaceDirectoryParent = null
                    toast("新建文件夹失败：$message", "error")
                }
                directoryBrowser = directoryBrowser.copy(creatingDirectory = false, error = message)
                return
            }
            "workspace-create" -> {
                directoryBrowser = directoryBrowser.copy(creatingWorkspace = false, error = message)
                return
            }
            "queue-update" -> {
                if (rawJson.isNotBlank()) {
                    queueSnapshot = runCatching { queueStore.acceptFrame(rawJson) }.getOrDefault(queueSnapshot)
                } else {
                    queueSnapshot = queueStore.failPending(UiMessage.raw(message))
                }
                return
            }
            "search" -> return
            "session-pin" -> {
                toast("更新置顶失败：$message", "error")
                return
            }
            "commands", "command-options", "command-select" -> {
                applySlash(slashStore.requestFailed(requestType, message))
                return
            }
            "command-execute" -> {
                toast("命令执行失败：$message", "error")
                return
            }
            "session-agent-preset", "select-agent-preset" -> {
                applyPreset(presetStore.requestFailed(requestType, frame.sessionId, frame.requestId, UiMessage.raw(message)))
                return
            }
            "workspace-changes-summary", "workspace-changes-diff" -> {
                applyChanges(changesStore.requestFailed(frame.requestId ?: ""))
                toast("加载工作区改动失败：$message", "error")
                return
            }
            "file-upload-open", "file-upload-chunk", "file-upload-finish" -> {
                frame.requestId?.let { uploadTimeouts.remove(it)?.cancel() }
                applyUpload(uploadStore.accept(frame))
                return
            }
            "message" -> {
                if (frame.code == "session/attachment-invalid") applyUpload(uploadStore.invalidateReceipts())
                restorePendingSend(frame.sessionId ?: selectedSessionId, frame.requestId)
                toast(message, "error")
            }
            "history" -> {
                failHistory(frame.sessionId ?: pendingHistorySessionId, message)
                toast("加载历史失败：$message", "error")
            }
            "session-create" -> failPendingCreate(frame.requestId, message)
            "question-answer", "question-cancel" -> {
                val rpcId = frame.rpcId
                if (rpcId != null) applyQuestionResult(questionStore.requestFailed(rpcId, message))
                else frame.sessionId?.let { applyQuestionResult(questionStore.sessionRequestsFailed(it, message)) }
            }
            "approval-response" -> {
                val rpcId = frame.rpcId
                if (rpcId != null) applyApprovalResult(approvalStore.requestFailed(rpcId, message))
                else frame.sessionId?.let { applyApprovalResult(approvalStore.sessionRequestsFailed(it, message)) }
            }
            "models" -> info = info.copy(modelsLoading = false, modelsError = message)
            "permission-options", "permission" -> info = info.copy(permissionsLoading = false, permissionsError = message)
            "context-usage", "session-stats" -> info = info.copy(usageLoading = false, usageError = message)
            "session-rename" -> {
                val current = modal
                if (current is AppModal.RenameSession) modal = current.copy(error = message)
                else toast(message, "error")
            }
            "session-archive" -> toast("归档失败：$message", "error")
            "attachment" -> {
                // 清理仍在等待的附件请求，避免占位一直转圈。
                val pendingKeys = imageRequests.toList()
                imageRequests.clear()
                pendingKeys.forEach { imageFailed[it] = true }
            }
            else -> toast(message, "error")
        }
    }

    private fun failHistory(sessionId: String?, message: String) {
        val id = sessionId ?: pendingHistorySessionId ?: return
        val conv = conversations[id] ?: return
        conv.loading = false
        conv.loadingOlder = false
        conv.error = message
        if (selectedSessionId == id) syncConversationUi()
    }

    /* ----------------------------- projections & helpers ----------------------------- */

    private fun getOrCreateConversation(sessionId: String): SessionConversation =
        conversations.getOrPut(sessionId) { SessionConversation(sessionId) }

    private fun syncConversationUi() {
        lastConversationUiSyncAt = System.currentTimeMillis()
        conversationUiDirty = false
        val sessionId = selectedSessionId
        val conv = sessionId?.let { conversations[it] }
        conversationVersion += 1
        conversationUi = if (conv == null) {
            ConversationUi(sessionId = sessionId, version = conversationVersion)
        } else {
            ConversationUi(
                sessionId = sessionId,
                items = conv.items,
                loading = conv.loading,
                loadingOlder = conv.loadingOlder,
                hasMore = conv.hasMore,
                error = conv.error,
                running = conv.running || (sessionListState.sessions.firstOrNull { it.id == sessionId }?.isRunning == true),
                pendingSending = conv.pendingSending,
                version = conversationVersion
            )
        }
    }

    private fun updateSessionSummary(sessionId: String, transform: (SessionSummary) -> SessionSummary) {
        val sessions = sessionListState.sessions.map { if (it.id == sessionId) transform(it) else it }
        sessionListState = sessionListState.copy(
            sessions = sessions.sortedByDescending { it.lastActivityEpochSeconds }
        )
    }

    fun sessionTitle(sessionId: String): String {
        val session = visibleSessions.firstOrNull { it.id == sessionId } ?: sessionListState.sessions.firstOrNull { it.id == sessionId }
        if (session != null) return session.title
        return "会话 ${sessionId.take(12)}"
    }

    fun workspaceTitle(workspaceId: String?): String? =
        workspaceId?.let { id -> workspaceList.firstOrNull { it.workspaceId == id }?.title }

    fun workspaceForSession(session: SessionSummary): GatewayWorkspace? =
        workspaceList.firstOrNull { workspace ->
            session.id in workspace.sessionIds || (session.cwd != null && workspace.path == session.cwd)
        }

    suspend fun selectSessionAndAwaitConnected(sessionId: String) {
        selectSession(sessionId)
    }

    private fun decodeQuestions(json: String) {
        runCatching { desktopJson.decodeFromString(SharedQuestionSnapshot.serializer(), json) }.getOrNull()?.let { questions = it }
    }

    private fun decodeApprovals(json: String) {
        runCatching { desktopJson.decodeFromString(SharedApprovalSnapshot.serializer(), json) }.getOrNull()?.let { approvals = it }
    }

    private fun normalizeEpoch(value: Double): Double = if (value > 10_000_000_000) value / 1000.0 else value
    private fun nowEpochSeconds(): Double = System.currentTimeMillis() / 1000.0

    private fun errorMessage(error: Throwable): String = when (error) {
        is GatewayPairingPayloadException -> uiMessageText(error.uiMessage)
        is SerializationException -> "数据解析失败：${error.message ?: "格式错误"}"
        else -> error.message ?: error::class.simpleName ?: "操作失败"
    }

    fun messageText(message: UiMessage): String = uiMessageText(message)

    private fun uiMessageText(message: UiMessage): String = when (message.key) {
        "pairing.notBase64Url" -> "配对内容不是有效的 Base64URL 字符串"
        "pairing.invalidJson" -> "Base64URL 解码后的内容不是有效的配对 JSON"
        "pairing.unsupportedVersion" -> "不支持的配对协议版本 ${message.args.getOrNull(0) ?: ""}，当前需要 version 2"
        "pairing.invalidCode" -> "二维码中的一次性 pairingCode 无效"
        "pairing.expired" -> "二维码配对码已经过期，请在 WebUI 中重新生成"
        "pairing.invalidPublicUrl" -> "地址不是有效的 ws:// 或 wss:// 地址"
        "gateway.endpointHasQuery" -> "地址不能包含查询参数、片段或反斜杠"
        "gateway.listenAddress" -> "不能使用监听地址 0.0.0.0 或 :: 连接，请改用局域网或公网地址"
        "gateway.wssRequired" -> "公网连接必须使用 wss:// 加密地址"
        "gateway.identityInvalid" -> "网关身份标识格式无效"
        "gateway.identityMismatch" -> "网关身份不一致，可能连到了另一台主机，请重新配对"
        "gateway.tooManyEndpoints" -> "候选地址超过 16 个"
        "gateway.endpointUntrusted" -> "地址未经此主机确认，请重新配对"
        "upload.sessionChanged" -> "连接或会话已变化，请重新上传"
        "upload.invalidName" -> "文件名无效"
        "upload.tooLarge" -> "文件不能超过 512 MiB"
        "upload.invalidDigest" -> "文件摘要无效"
        "upload.failed" -> "上传失败"
        "upload.responseMismatch" -> "上传响应不匹配"
        "upload.responseInvalid" -> "上传响应无效"
        "upload.offsetInvalid" -> "上传确认偏移无效，请重试"
        "upload.verifyFailed" -> "上传校验失败，请重试"
        "upload.readFailed" -> "文件读取失败，请重新选择"
        "upload.timeout" -> "上传确认超时，请重试"
        "schedule.timing.advancedEmpty" -> "高级规则不能为空"
        "schedule.timing.advancedShape" -> "高级规则需为 5 段 cron 表达式或 DTSTART/RRULE 两行"
        "schedule.timing.frequencyMissing" -> "请选择执行频率"
        "schedule.timing.intervalRange" -> "执行间隔需为 1-10000 的整数"
        "schedule.timing.invalidDate" -> "日期无效"
        "schedule.timing.timeFormat" -> "时间格式应为 HH:mm:ss"
        "schedule.timing.wholeSeconds" -> "该频率仅支持整秒"
        "schedule.timing.weekdayMissing" -> "请填写 1-7 的星期（逗号分隔）"
        "schedule.timing.monthDayRange" -> "每月日期需为 1-31"
        "schedule.timing.invalidTimeZone" -> "时区无效（如 Asia/Shanghai 或 UTC）"
        else -> message.args.firstOrNull() ?: "操作失败"
    }

    private fun failureMessage(code: String): String = when (code) {
        "authentication-required" -> "鉴权失败：设备凭据无效或已过期，请重新配对"
        "gateway-unavailable" -> "移动网关暂未开启（HTTP 503），开启后会自动重连"
        "gateway-disabled" -> "移动网关已关闭（WS 4004），重新开启后会自动重连"
        "transport-failed", "websocket-failure" -> "WebSocket 连接失败，请检查网络与网关地址"
        "recovery-timeout" -> "重连超时，请检查网络后重试"
        "connection-timeout" -> "连接网关超时，请检查网络"
        "pair-token-missing" -> "配对未返回长期设备凭据，请重新生成二维码"
        "gateway-identity-mismatch", "gateway-identity-invalid" -> "网关身份校验失败，请重新配对"
        "credential-access-failed" -> "无法读写本机设备凭据"
        "network-lost" -> "网络不可用"
        "open-failed" -> "无法打开 WebSocket 连接"
        "gateway-request-failed" -> "网关请求失败"
        else -> "连接失败：$code"
    }

    private fun void(any: Any?) {
        // 保留引用，避免未使用变量警告。
    }

    companion object {
        private const val STREAMING_UI_INTERVAL_MS = 50L
        private val SESSION_METADATA_EVENTS = setOf(
            "user/message", "session/title", "turn/start", "turn/end", "assistant/message"
        )

        private fun defaultDeviceName(): String =
            System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME") ?: "Windows PC"
    }
}
