package com.clarklevis.dsh.desktop.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.clarklevis.dsh.shared.facade.SharedWorkspaceFileCompletion
import com.clarklevis.dsh.shared.facade.WorkspaceCodeDocument
import com.clarklevis.dsh.shared.facade.WorkspaceCodePreviewSupport
import com.clarklevis.dsh.shared.facade.WorkspaceHtmlPreviewSupport
import java.awt.Color
import java.awt.Desktop
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.awt.image.RenderedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

sealed interface WorkspaceFilePreview {
    val path: String
    val name: String
    val size: Long
    val mediaType: String
    val localFile: File

    data class Code(
        override val path: String,
        override val name: String,
        override val size: Long,
        override val mediaType: String,
        override val localFile: File,
        val document: WorkspaceCodeDocument
    ) : WorkspaceFilePreview

    data class Markdown(
        override val path: String,
        override val name: String,
        override val size: Long,
        override val mediaType: String,
        override val localFile: File,
        val text: String
    ) : WorkspaceFilePreview

    data class Html(
        override val path: String,
        override val name: String,
        override val size: Long,
        override val mediaType: String,
        override val localFile: File,
        val html: String
    ) : WorkspaceFilePreview

    data class Image(
        override val path: String,
        override val name: String,
        override val size: Long,
        override val mediaType: String,
        override val localFile: File,
        val bitmap: ImageBitmap
    ) : WorkspaceFilePreview

    data class Pdf(
        override val path: String,
        override val name: String,
        override val size: Long,
        override val mediaType: String,
        override val localFile: File
    ) : WorkspaceFilePreview

    data class Media(
        override val path: String,
        override val name: String,
        override val size: Long,
        override val mediaType: String,
        override val localFile: File,
        val kind: String
    ) : WorkspaceFilePreview

    data class External(
        override val path: String,
        override val name: String,
        override val size: Long,
        override val mediaType: String,
        override val localFile: File,
        val kind: String
    ) : WorkspaceFilePreview
}

/** 预览下载的临时分块与最终缓存文件；校验与状态机由共享 SharedWorkspaceFileStore 完成。 */
class DesktopPreviewFiles(homeDir: File) {
    private val cacheRoot = File(File(homeDir, "cache"), "previews").apply { mkdirs() }
    private val tmpDir = File(cacheRoot, "_tmp").apply { mkdirs() }

    @Synchronized
    fun appendBase64(transferId: String, data: String): Boolean = runCatching {
        val bytes = Base64.getDecoder().decode(data)
        val file = File(tmpDir, safeId(transferId))
        file.appendBytes(bytes)
        true
    }.getOrDefault(false)

    @Synchronized
    fun discard(transferId: String) {
        runCatching { File(tmpDir, safeId(transferId)).delete() }
    }

    @Synchronized
    fun commit(transferId: String, completion: SharedWorkspaceFileCompletion): File? = runCatching {
        val temp = File(tmpDir, safeId(transferId))
        if (!temp.isFile) return null
        if (temp.length() != completion.size) {
            temp.delete()
            return null
        }
        val dir = File(cacheRoot, completion.sha256).apply { mkdirs() }
        val target = File(dir, safeName(completion.name))
        if (target.isFile && target.length() == completion.size) {
            temp.delete()
            return target
        }
        if (!temp.renameTo(target)) {
            target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }
        target
    }.getOrNull()

    fun saveCopy(source: File, destination: File): Boolean = runCatching {
        destination.parentFile?.mkdirs()
        source.copyTo(destination, overwrite = true)
        true
    }.getOrDefault(false)

    private fun safeId(value: String): String =
        value.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }.joinToString("").take(120)

    private fun safeName(value: String): String {
        val cleaned = value.map { char ->
            if (char in "\\/:*?\"<>|" || char.code < 32) '_' else char
        }.joinToString("").trim().trimEnd('.')
        return cleaned.ifBlank { "file" }.take(120)
    }
}

/** 图片附件预处理：限制最长边并按体积预算压缩，避免超出网关内联图片限制。 */
object DesktopImageProcessing {
    const val MAX_SIDE = 1600
    const val MAX_BYTES = 3_500_000

    data class PreparedImage(
        val name: String,
        val mediaType: String,
        val bytes: ByteArray,
        val width: Int,
        val height: Int
    )

    fun mediaTypeFor(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        else -> null
    }

    fun isSupportedImage(name: String): Boolean = mediaTypeFor(name) != null

    fun prepare(file: File): PreparedImage? = runCatching {
        val mediaType = mediaTypeFor(file.name) ?: return runCatching { null }.getOrNull()
        val image = ImageIO.read(file) ?: return null
        prepareImage(image, file.name, mediaType)
    }.getOrNull()

    fun prepareBytes(bytes: ByteArray, name: String, mediaType: String? = null): PreparedImage? = runCatching {
        val image = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
        prepareImage(image, name, mediaType ?: mediaTypeFor(name) ?: "image/png")
    }.getOrNull()

    fun hasClipboardImage(): Boolean = runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        if (clipboard.isDataFlavorAvailable(DataFlavor.imageFlavor)) return true
        val flavors = clipboard.availableDataFlavors
        if (flavors.any { runCatching { it.mimeType }.getOrDefault("").startsWith("image/") }) return true
        val htmlFlavor = flavors.firstOrNull { runCatching { it.isMimeTypeEqual("text/html") }.getOrDefault(false) }
        if (htmlFlavor != null) {
            val html = runCatching { clipboard.getData(htmlFlavor) as? String }.getOrNull()
            if (html != null && imageBytesFromHtml(html) != null) return true
        }
        false
    }.getOrDefault(false)

    /** 从浏览器复制 HTML 片段中提取内联 data:image/...;base64 图片。 */
    fun imageBytesFromHtml(html: String): ByteArray? {
        val match = HTML_DATA_IMAGE_REGEX.find(html) ?: return null
        val base64 = match.groupValues[2].filterNot { it.isWhitespace() }
        if (base64.length < 8) return null
        return runCatching { Base64.getDecoder().decode(base64) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun readClipboardImage(): PreparedImage? = runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        if (clipboard.isDataFlavorAvailable(DataFlavor.imageFlavor)) {
            val raw = clipboard.getData(DataFlavor.imageFlavor)
            val image = when (raw) {
                is BufferedImage -> raw
                is RenderedImage -> {
                    val copy = BufferedImage(raw.width, raw.height, BufferedImage.TYPE_INT_ARGB)
                    val g = copy.createGraphics()
                    g.drawRenderedImage(raw, null)
                    g.dispose()
                    copy
                }
                else -> null
            }
            if (image != null) {
                val stamp = System.currentTimeMillis()
                prepareImage(image, "clipboard-$stamp.png", "image/png")?.let { return it }
            }
        }
        // 部分浏览器/应用只提供 image/png 流式格式或 HTML 内联 data URL。
        for (flavor in clipboard.availableDataFlavors) {
            val mime = runCatching { flavor.mimeType }.getOrDefault("")
            if (!mime.startsWith("image/")) continue
            val bytes = runCatching {
                when {
                    flavor.representationClass == java.io.InputStream::class.java ->
                        (clipboard.getData(flavor) as? java.io.InputStream)?.use { it.readBytes() }
                    flavor.representationClass == ByteArray::class.java -> clipboard.getData(flavor) as? ByteArray
                    else -> null
                }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                prepareBytes(bytes, "clipboard.png", mime)?.let { return it }
            }
        }
        val htmlFlavor = clipboard.availableDataFlavors.firstOrNull {
            runCatching { it.isMimeTypeEqual("text/html") }.getOrDefault(false)
        }
        if (htmlFlavor != null) {
            val html = runCatching { clipboard.getData(htmlFlavor) as? String }.getOrNull()
            val bytes = html?.let(::imageBytesFromHtml)
            if (bytes != null) prepareBytes(bytes, "clipboard.png", "image/png")?.let { return it }
        }
        null
    }.getOrNull()

    private val HTML_DATA_IMAGE_REGEX =
        Regex("(?is)<img[^>]+src\\s*=\\s*[\"']?\\s*data:image/(png|jpe?g|gif|webp|bmp);base64,([A-Za-z0-9+/=\\s]+)[\"']?[^>]*>")

    private fun prepareImage(source: BufferedImage, name: String, originalMediaType: String): PreparedImage? {
        var image = scaleToMaxSide(source, MAX_SIDE)
        val hasAlpha = image.colorModel.hasAlpha() || originalMediaType == "image/png"
        if (originalMediaType != "image/gif") {
            // 动图/透明图保留 PNG，其余统一按高质量 JPEG 压缩。
            if (hasAlpha) {
                val png = encodePng(image)
                if (png.size <= MAX_BYTES) {
                    return PreparedImage(renameExtension(name, "png"), "image/png", png, image.width, image.height)
                }
            }
            for (quality in floatArrayOf(0.88f, 0.78f, 0.68f, 0.58f, 0.48f, 0.38f)) {
                val encoded = encodeJpeg(image, quality)
                if (encoded.size <= MAX_BYTES) {
                    return PreparedImage(renameExtension(name, "jpg"), "image/jpeg", encoded, image.width, image.height)
                }
            }
            repeat(3) {
                image = scaleToMaxSide(image, maxOf(320, (maxOf(image.width, image.height) * 0.75f).toInt()))
                val encoded = encodeJpeg(image, 0.72f)
                if (encoded.size <= MAX_BYTES) {
                    return PreparedImage(renameExtension(name, "jpg"), "image/jpeg", encoded, image.width, image.height)
                }
            }
            return null
        }
        val gif = encodePng(image)
        return if (gif.size <= MAX_BYTES) {
            PreparedImage(name, "image/png", gif, image.width, image.height)
        } else null
    }

    private fun scaleToMaxSide(source: BufferedImage, maxSide: Int): BufferedImage {
        val longest = maxOf(source.width, source.height)
        if (longest <= maxSide) {
            return if (source.type == BufferedImage.TYPE_INT_ARGB || source.type == BufferedImage.TYPE_INT_RGB) {
                source
            } else copyImage(source, source.width, source.height)
        }
        val scale = maxSide.toDouble() / longest.toDouble()
        val width = maxOf(1, (source.width * scale).toInt())
        val height = maxOf(1, (source.height * scale).toInt())
        return copyImage(source, width, height)
    }

    private fun copyImage(source: BufferedImage, width: Int, height: Int): BufferedImage {
        val target = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = target.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.drawImage(source, 0, 0, width, height, null)
        g.dispose()
        return target
    }

    private fun encodePng(image: BufferedImage): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }

    private fun encodeJpeg(image: BufferedImage, quality: Float): ByteArray {
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        val g = rgb.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, rgb.width, rgb.height)
        g.drawImage(image, 0, 0, null)
        g.dispose()
        val writers = ImageIO.getImageWritersByFormatName("jpeg")
        if (!writers.hasNext()) {
            val out = ByteArrayOutputStream()
            ImageIO.write(rgb, "jpg", out)
            return out.toByteArray()
        }
        val writer = writers.next()
        return try {
            val out = ByteArrayOutputStream()
            ImageIO.createImageOutputStream(out).use { stream ->
                writer.output = stream
                val param = writer.defaultWriteParam
                if (param.canWriteCompressed()) {
                    param.compressionMode = ImageWriteParam.MODE_EXPLICIT
                    param.compressionQuality = quality
                }
                writer.write(null, IIOImage(rgb, null, null), param)
            }
            out.toByteArray()
        } finally {
            writer.dispose()
        }
    }

    private fun renameExtension(name: String, extension: String): String {
        val base = name.substringBeforeLast('.', name).ifBlank { "image" }
        return "$base.$extension"
    }

    fun openWithSystem(file: File): Boolean = runCatching {
        if (!Desktop.isDesktopSupported()) return false
        val desktop = Desktop.getDesktop()
        if (!desktop.isSupported(Desktop.Action.OPEN)) return false
        desktop.open(file)
        true
    }.getOrDefault(false)
}

object DesktopWorkspacePreviews {
    fun build(completion: SharedWorkspaceFileCompletion, file: File): WorkspaceFilePreview {
        val name = completion.name
        val mediaType = completion.mediaType
        val ext = name.substringAfterLast('.', "").lowercase()
        fun base(kind: String) = when (kind) {
            "code" -> WsPreviewBase(completion, file, kind)
            else -> WsPreviewBase(completion, file, kind)
        }
        return when {
            ext in setOf("md", "markdown", "mdx") || mediaType.startsWith("text/markdown") -> {
                val info = base("markdown")
                WorkspaceFilePreview.Markdown(info.path, info.name, info.size, info.mediaType, file, readText(file))
            }
            WorkspaceHtmlPreviewSupport.isSupported(name, mediaType) -> {
                val info = base("html")
                WorkspaceFilePreview.Html(info.path, info.name, info.size, info.mediaType, file, readText(file))
            }
            mediaType.startsWith("image/") && ext != "svg" -> {
                val bitmap = runCatching { DesktopImages.decode(file.readBytes()) }.getOrNull()
                if (bitmap != null) {
                    val info = base("image")
                    WorkspaceFilePreview.Image(info.path, info.name, info.size, info.mediaType, file, bitmap)
                } else {
                    val info = base("external")
                    WorkspaceFilePreview.External(info.path, info.name, info.size, info.mediaType, file, "image")
                }
            }
            ext == "pdf" || mediaType == "application/pdf" ->
                WorkspaceFilePreview.Pdf(completion.path, completion.name, completion.size, completion.mediaType, file)
            mediaType.startsWith("audio/") || ext in setOf("mp3", "wav", "flac", "m4a", "aac", "ogg") ->
                WorkspaceFilePreview.Media(completion.path, completion.name, completion.size, completion.mediaType, file, "audio")
            mediaType.startsWith("video/") || ext in setOf("mp4", "mov", "mkv", "webm", "avi", "m4v") ->
                WorkspaceFilePreview.Media(completion.path, completion.name, completion.size, completion.mediaType, file, "video")
            WorkspaceCodePreviewSupport.isSupported(name, mediaType) || mediaType.startsWith("text/") -> {
                val info = base("code")
                val text = readText(file)
                val document = WorkspaceCodePreviewSupport.prepare(text, name, mediaType)
                WorkspaceFilePreview.Code(info.path, info.name, info.size, info.mediaType, file, document)
            }
            else -> external(completion, file, "other")
        }
    }

    private data class WsPreviewBase(
        val path: String,
        val name: String,
        val size: Long,
        val mediaType: String
    ) {
        constructor(completion: SharedWorkspaceFileCompletion, file: File, kind: String) : this(
            completion.path, completion.name, completion.size, completion.mediaType
        )
    }

    private fun external(completion: SharedWorkspaceFileCompletion, file: File, kind: String) =
        WorkspaceFilePreview.External(
            completion.path, completion.name, completion.size, completion.mediaType, file, kind
        )

    private fun readText(file: File): String {
        val bytes = if (file.length() > MAX_TEXT_BYTES) {
            file.inputStream().use { input -> input.readNBytes(MAX_TEXT_BYTES.toInt()) }
        } else file.readBytes()
        return String(bytes, Charsets.UTF_8)
    }

    private const val MAX_TEXT_BYTES = 4L * 1024 * 1024
}
