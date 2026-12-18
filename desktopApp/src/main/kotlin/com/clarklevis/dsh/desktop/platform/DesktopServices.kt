package com.clarklevis.dsh.desktop.platform

import com.clarklevis.dsh.shared.platform.GatewayAttachmentCache
import org.jetbrains.skia.Image as SkiaImage
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.Image
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

class DesktopAttachmentCache(homeDir: File) : GatewayAttachmentCache {
    private val dir = File(File(homeDir, "cache"), "attachments").also { it.mkdirs() }

    override suspend fun read(attachmentId: String): ByteArray? = runCatching {
        val file = File(dir, fileName(attachmentId))
        if (file.isFile) file.readBytes() else null
    }.getOrNull()

    override suspend fun write(attachmentId: String, bytes: ByteArray): Boolean = runCatching {
        dir.mkdirs()
        val target = File(dir, fileName(attachmentId))
        val temp = File(dir, fileName(attachmentId) + ".tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(target)) {
            target.delete()
            if (!temp.renameTo(target)) {
                temp.delete()
                return false
            }
        }
        true
    }.getOrDefault(false)

    override suspend fun removeExpired() {
        runCatching {
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
            dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
    }

    private fun fileName(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

object DesktopImages {
    fun loadResource(path: String): ByteArray? =
        Thread.currentThread().contextClassLoader?.getResourceAsStream(path)?.use { it.readBytes() }

    fun decode(bytes: ByteArray): ImageBitmap? = runCatching {
        val image = SkiaImage.makeFromEncoded(bytes)
        image.toComposeImageBitmap()
    }.getOrNull()

    fun decodeAwt(bytes: ByteArray): Image? = runCatching {
        ImageIO.read(bytes.inputStream())
    }.getOrNull()
}

/** 桌面通知：优先系统托盘气泡；不可用时静默降级。 */
class DesktopNotifier {
    private var trayIcon: TrayIcon? = null
    private var unavailable = false

    @Synchronized
    private fun ensureTrayIcon(): TrayIcon? {
        trayIcon?.let { return it }
        if (unavailable) return null
        val tray = SystemTray.getSystemTray()
        if (!SystemTray.isSupported()) {
            unavailable = true
            return null
        }
        val bytes = DesktopImages.loadResource("brand/app-icon.png") ?: return null
        val image = Toolkit.getDefaultToolkit().createImage(bytes) ?: return null
        val icon = TrayIcon(image, "Whaleness Desktop")
        icon.isImageAutoSize = true
        return runCatching {
            tray.add(icon)
            trayIcon = icon
            icon
        }.getOrNull() ?: run {
            unavailable = true
            null
        }
    }

    fun notify(title: String, body: String) {
        runCatching {
            val icon = ensureTrayIcon() ?: return
            icon.displayMessage(title, body, TrayIcon.MessageType.INFO)
        }
    }

    @Synchronized
    fun dispose() {
        runCatching { trayIcon?.let { SystemTray.getSystemTray().remove(it) } }
        trayIcon = null
    }
}
