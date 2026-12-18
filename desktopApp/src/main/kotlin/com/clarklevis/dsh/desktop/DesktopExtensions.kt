package com.clarklevis.dsh.desktop

import com.clarklevis.dsh.shared.protocol.JsonValue
import com.clarklevis.dsh.shared.protocol.ScheduleTaskPresentation
import java.util.Locale

private val hiddenProfileBundles = setOf(
    "@deepseek-ai/dsh-base", "@deepseek-ai/dsh-web-app", "@deepseek-ai/dsh-headless",
    "@deepseek-ai/dsh-sdk-app", "@deepseek-ai/dsh-acp-app", "@deepseek-ai/dsh-sdk-minimal"
)

private fun localized(value: JsonValue?): String? {
    value?.stringValue?.takeIf { it.isNotBlank() }?.let { return it }
    val translations = value?.objectValue ?: return null
    val locale = Locale.getDefault()
    val preferred = if (locale.language == "zh") {
        listOf(locale.toLanguageTag(), "zh-Hans", "zh-CN", "zh", "en")
    } else {
        listOf(locale.toLanguageTag(), "en", "zh", "zh-Hans", "zh-CN")
    }
    return (preferred.mapNotNull { translations[it] } + translations.values)
        .firstNotNullOfOrNull { it.stringValue?.takeIf(String::isNotBlank) }
}

data class DesktopPluginBundle(val raw: JsonValue) {
    val name: String = raw["name"]?.stringValue.orEmpty()
    val version: String? = raw["version"]?.stringValue
    val enabled: Boolean = raw["enabled"]?.booleanValue == true
    val installed: Boolean = raw["installed"]?.booleanValue == true
    val optional: Boolean = raw["optional"]?.booleanValue == true
    val experimental: Boolean = raw["experimental"]?.booleanValue == true
    val updatable: Boolean = raw["updatable"]?.booleanValue == true
    val readOnlyReason: String? = raw["readOnlyReason"]?.stringValue
    val error: String? = raw["error"]?.get("diagnostic")?.stringValue ?: raw["error"]?.get("code")?.stringValue
    val title: String = localized(raw["meta"]?.get("title")) ?: name
    val description: String = localized(raw["meta"]?.get("description")) ?: raw["description"]?.stringValue.orEmpty()
    val rows: List<JsonValue> = raw["rows"]?.arrayValue.orEmpty()
    val visible: Boolean get() = name !in hiddenProfileBundles && (installed || optional || error != null)
    val isOfficial: Boolean get() = optional && !installed

    fun rowModels(entries: List<DesktopPluginEntry>): List<DesktopPluginRow> =
        rows.map { rowRaw ->
            val entryId = rowRaw["entryId"]?.stringValue
            DesktopPluginRow(rowRaw, entries.firstOrNull { it.entryId == entryId && entryId != null })
        }
}

data class DesktopPluginEntry(val raw: JsonValue) {
    val entryId: String = raw["entryId"]?.stringValue ?: raw["id"]?.stringValue.orEmpty()
    val name: String = localized(raw["meta"]?.get("title")) ?: raw["name"]?.stringValue ?: entryId
    val description: String = localized(raw["meta"]?.get("description")) ?: raw["description"]?.stringValue.orEmpty()
    val enabled: Boolean = raw["enabled"]?.booleanValue == true
    val readOnlyReason: String? = raw["readOnlyReason"]?.stringValue
}

data class DesktopPluginRow(val raw: JsonValue, val live: DesktopPluginEntry?) {
    val rowId: String = raw["rowId"]?.stringValue.orEmpty()
    val entryId: String? = raw["entryId"]?.stringValue
    val moduleName: String = raw["moduleName"]?.stringValue.orEmpty()
    val name: String = localized(raw["meta"]?.get("title")) ?: live?.name ?: rowId
    val description: String = localized(raw["meta"]?.get("description")) ?: live?.description.orEmpty()
    val enabled: Boolean = live?.enabled == true
    val phase: String? = live?.raw?.get("fiberPhase")?.stringValue
    val readOnlyReason: String? = live?.readOnlyReason
    val statusText: String get() = when {
        !enabled -> "已停用"
        phase == "active" -> "运行中"
        phase == "failed" -> "运行失败"
        phase == "loading" -> "加载中"
        phase == "unloading" -> "卸载中"
        phase == "pending" -> "待启动"
        else -> "空闲"
    }
}

data class DesktopOfficialPlugin(val raw: JsonValue) {
    val id: String = raw["id"]?.stringValue.orEmpty()
    val namespaces: List<String> = raw["namespaces"]?.arrayValue.orEmpty().mapNotNull { it.stringValue }
    val title: String get() = when (id) {
        "shell" -> "终端"
        "agent-loop" -> "Agent 循环"
        "subagent" -> "子智能体"
        "web-search" -> "网页搜索"
        else -> id
    }
    val description: String get() = when (id) {
        "shell" -> "限制每条命令最多能跑多久、最多输出多少内容。"
        "agent-loop" -> "控制 Agent 派发工具调用的方式。"
        "subagent" -> "设置子智能体的递归层级、数量和模型。"
        "web-search" -> "设置 DeepSeek 的搜索提供方。"
        else -> ""
    }
}

data class DesktopPluginCatalog(
    val managementAvailable: Boolean,
    val settingsWritable: Boolean,
    val bundles: List<DesktopPluginBundle>,
    val plugins: List<DesktopPluginEntry>,
    val officialItems: List<DesktopOfficialPlugin>
) {
    val officialBundles: List<DesktopPluginBundle>
        get() = bundles.filter { it.visible && it.isOfficial }
            .sortedWith(compareBy<DesktopPluginBundle> { it.name.shortPluginName() }.thenBy { it.name })
    val installedBundles: List<DesktopPluginBundle>
        get() = bundles.filter { it.visible && !it.isOfficial }
            .sortedWith(compareBy<DesktopPluginBundle> { it.name.shortPluginName() }.thenBy { it.name })
}

private fun String.shortPluginName(): String {
    val unscoped = if (startsWith('@')) substringAfter('/') else this
    return when {
        unscoped.startsWith("dsh-host-") -> unscoped.removePrefix("dsh-host-")
        unscoped.startsWith("dsh-client-") -> unscoped.removePrefix("dsh-client-")
        else -> unscoped.removePrefix("dsh-")
    }
}

data class DesktopScheduledTask(
    val id: String,
    val sessionId: String,
    val title: String,
    val prompt: String,
    val kind: String,
    val status: String,
    val scheduledAt: String,
    val raw: JsonValue,
    val lastDelivery: JsonValue?
) {
    val targetKind: String? get() = raw["target"]?.get("kind")?.stringValue
    val linkedSessionId: String? get() = ScheduleTaskPresentation.linkedSessionId(
        targetKind, raw["target"]?.get("sessionId")?.stringValue, sessionId
    )
    val hasDelivery: Boolean get() = lastDelivery is JsonValue.ObjectValue ||
        raw["deliveryHistory"]?.get("records")?.arrayValue?.isNotEmpty() == true
    val canEdit: Boolean get() = ScheduleTaskPresentation.canEdit(status)
    val statusLabel: String get() = when (status) {
        "active" -> "运行中"
        "paused" -> "已暂停"
        "ended" -> "已结束"
        else -> status
    }
    val targetLabel: String get() = when (targetKind) {
        "new" -> "每次新建会话"
        "new_once" -> "首次运行新建会话"
        "session" -> linkedSessionId?.let { "会话 $it" } ?: "关联会话"
        else -> linkedSessionId?.let { "会话 $it" } ?: "默认"
    }

    companion object {
        fun from(raw: JsonValue): DesktopScheduledTask? = DesktopScheduledTask(
            id = raw["id"]?.stringValue ?: return null,
            sessionId = raw["target"]?.get("sessionId")?.stringValue ?: raw["sessionId"]?.stringValue
                ?: raw["involvedSessionIds"]?.arrayValue?.firstOrNull()?.stringValue.orEmpty(),
            title = raw["title"]?.stringValue ?: return null,
            prompt = raw["prompt"]?.stringValue ?: return null,
            kind = raw["kind"]?.stringValue ?: raw["timing"]?.get("kind")?.stringValue ?: "unknown",
            status = raw["status"]?.stringValue ?: return null,
            scheduledAt = raw["scheduledAt"]?.stringValue.orEmpty(),
            raw = raw,
            lastDelivery = raw["lastDelivery"]
        )
    }
}

fun scheduleTimingLabel(raw: JsonValue): String {
    val timing = raw["timing"] ?: raw
    val kind = timing["kind"]?.stringValue ?: raw["kind"]?.stringValue.orEmpty()
    val params = timing[kind]
    val time = params?.get("time")?.stringValue.orEmpty()
    val zone = params?.get("time_zone")?.stringValue.orEmpty()
    val weekdays = (params?.get("weekdays") ?: raw["weekdays"])?.arrayValue.orEmpty()
        .mapNotNull { it.doubleValue?.toInt()?.toString() }.joinToString(",")
    return when (kind) {
        "at" -> "单次 ${params?.get("date")?.stringValue.orEmpty()} $time $zone".trim()
        "after" -> "延时 ${params?.get("seconds")?.doubleValue ?: timing["every_seconds"]?.doubleValue ?: raw["everySeconds"]?.doubleValue ?: 0.0} 秒"
        "daily" -> "每天 $time ($zone)".trim()
        "weekly" -> "每周 [$weekdays] $time ($zone)".trim()
        "every" -> {
            val seconds = (timing["every_seconds"] ?: raw["everySeconds"])?.doubleValue ?: 0.0
            "每 ${seconds.toLong()} 秒"
        }
        "cron" -> "Cron: ${params?.get("expression")?.stringValue ?: raw["expression"]?.stringValue.orEmpty()}"
        "rrule" -> {
            val rule = params?.get("rrule")?.stringValue ?: raw["rrule"]?.stringValue.orEmpty()
            rule.lineSequence().lastOrNull { it.startsWith("RRULE:") } ?: "RRULE"
        }
        else -> kind.ifBlank { "定时" }
    } + params?.get("time_zone")?.stringValue?.takeIf { kind == "at" || kind == "daily" || kind == "weekly" }?.let { "" }.orEmpty()
}
