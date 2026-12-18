package com.clarklevis.dsh.desktop.util

import com.clarklevis.dsh.shared.protocol.GatewayHostSnapshot
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

fun normalizeEpochSeconds(value: Double): Double = if (value > 10_000_000_000) value / 1000.0 else value

fun relativeTime(epochSeconds: Double): String {
    val seconds = normalizeEpochSeconds(epochSeconds)
    val now = System.currentTimeMillis() / 1000.0
    val diff = maxOf(0.0, now - seconds)
    return when {
        diff < 60 -> "刚刚"
        diff < 3600 -> "${(diff / 60).toInt()} 分钟前"
        diff < 86400 -> "${(diff / 3600).toInt()} 小时前"
        diff < 86400 * 7 -> "${(diff / 86400).toInt()} 天前"
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date((seconds * 1000).toLong()))
    }
}

fun formatClock(epochSeconds: Double): String {
    val date = Date((normalizeEpochSeconds(epochSeconds) * 1000).toLong())
    val now = Date()
    val sameDay = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(date) ==
        SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(now)
    return if (sameDay) SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(date)
}

fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes < 0) return ""
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun formatNumber(value: Number?): String {
    val number = value?.toLong() ?: 0L
    return String.format(Locale.US, "%,d", number)
}

fun formatDuration(ms: Double?): String {
    if (ms == null || !ms.isFinite()) return "—"
    return when {
        ms < 1000 -> "${ms.toInt()} ms"
        ms < 60_000 -> String.format(Locale.US, "%.1f 秒", ms / 1000.0)
        else -> "${(ms / 60_000).toInt()} 分 ${((ms % 60_000) / 1000).toInt()} 秒"
    }
}

fun methodLabel(endpoint: String?): String {
    if (endpoint.isNullOrBlank()) return ""
    val host = runCatching {
        val authority = endpoint.substringAfter("://").substringBefore("/")
        if (authority.startsWith("[")) authority.substringAfter("[").substringBefore("]")
        else authority.substringBefore(":")
    }.getOrDefault("").trimEnd('.').lowercase()
    if (host.isEmpty()) return ""
    val tailscale = host.endsWith(".ts.net") || host.startsWith("fd7a:115c:a1e0:") ||
        run {
            val octets = host.split(".")
            octets.size == 4 && octets[0] == "100" && isLocal(host)
        }
    if (tailscale) return "Tailscale"
    return if (isLocal(host)) "局域网" else "公网"
}

private fun isLocal(host: String): Boolean {
    if (host == "localhost" || host == "::1" || host.endsWith(".local")) return true
    if (host.contains(":")) return host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")
    val parts = host.split(".")
    if (parts.size != 4) return false
    val octets = parts.map { it.toIntOrNull() ?: return false }
    if (octets.any { it !in 0..255 }) return false
    return when (octets[0]) {
        10, 127 -> true
        100 -> octets[1] in 64..127
        192 -> octets[1] == 168
        172 -> octets[1] in 16..31
        169 -> octets[1] == 254
        else -> false
    }
}

fun reasonLabel(displayReason: Map<String, String>?, reason: String?): String {
    if (displayReason != null) {
        for (key in listOf("zh-CN", "zh", "en")) {
            val value = displayReason[key]
            if (!value.isNullOrBlank()) return value
        }
        displayReason.values.firstOrNull { it.isNotBlank() }?.let { return it }
    }
    return reason?.takeIf { it.isNotBlank() } ?: ""
}

fun hostVersionText(host: GatewayHostSnapshot?): String =
    host?.dshVersion ?: host?.version ?: "—"

fun copyToClipboard(text: String) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}

fun readClipboardText(): String? = runCatching {
    val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
        clipboard.getData(DataFlavor.stringFlavor) as? String
    } else null
}.getOrNull()

fun openExternalUrl(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI(url))
    }
}

fun pickSaveFile(defaultName: String): File? {
    val chooser = JFileChooser()
    chooser.dialogTitle = "保存文件"
    chooser.selectedFile = File(defaultName.ifBlank { "file" })
    val result = chooser.showSaveDialog(null)
    if (result != JFileChooser.APPROVE_OPTION) return null
    return chooser.selectedFile
}

fun pickUploadFiles(): List<File> {
    val chooser = JFileChooser()
    chooser.dialogTitle = "选择要上传的文件（最多 20 个，单个不超过 512 MiB）"
    chooser.isMultiSelectionEnabled = true
    chooser.fileSelectionMode = JFileChooser.FILES_ONLY
    val result = chooser.showOpenDialog(null)
    if (result != JFileChooser.APPROVE_OPTION) return emptyList()
    return (chooser.selectedFiles?.toList() ?: emptyList()).take(20)
}

fun pickImageFiles(): List<File> {
    val chooser = JFileChooser()
    chooser.dialogTitle = "选择图片（最多 4 张，单张约 3.5 MB 内）"
    chooser.isMultiSelectionEnabled = true
    chooser.fileSelectionMode = JFileChooser.FILES_ONLY
    chooser.fileFilter = FileNameExtensionFilter("图片 (png, jpg, gif, webp, bmp)", "png", "jpg", "jpeg", "gif", "webp", "bmp")
    val result = chooser.showOpenDialog(null)
    if (result != JFileChooser.APPROVE_OPTION) return emptyList()
    return (chooser.selectedFiles?.toList() ?: emptyList()).take(8)
}
