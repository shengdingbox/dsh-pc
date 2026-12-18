package com.clarklevis.dsh.desktop.platform

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
import com.clarklevis.dsh.shared.facade.WorkspaceHtmlPreviewSupport
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color as FxColor
import javafx.scene.web.WebView
import javafx.util.Duration
import org.apache.pdfbox.pdmodel.PDDocument
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** PDF 页面渲染：按页面尺寸等比缩放到预览预算内，输出 Compose ImageBitmap。 */
object DesktopPdfRenderer {
    fun pageCount(file: File): Int = runCatching {
        PDDocument.load(file).use { it.numberOfPages }
    }.getOrDefault(0)

    fun renderPage(file: File, index: Int, maxWidth: Int = 1400, maxHeight: Int = 1800): ImageBitmap? = runCatching {
        PDDocument.load(file).use { document ->
            if (index !in 0 until document.numberOfPages) return null
            val page = document.getPage(index)
            val box = page.cropBox
            val width = box.width.takeIf { it > 0f } ?: 595f
            val height = box.height.takeIf { it > 0f } ?: 842f
            val scale = minOf(maxWidth / width, maxHeight / height).coerceIn(0.25f, 4f)
            val rendered = org.apache.pdfbox.rendering.PDFRenderer(document).renderImage(index, scale) ?: return null
            val out = ByteArrayOutputStream()
            ImageIO.write(rendered, "png", out)
            DesktopImages.decode(out.toByteArray())
        }
    }.getOrNull()
}

/** JavaFX 运行时统一入口：媒体播放与 HTML WebView 共用一次工具包启动。 */
object DesktopFx {
    @Volatile
    private var started = false

    @Synchronized
    fun ensureStarted() {
        if (started) return
        started = true
        runCatching {
            Platform.setImplicitExit(false)
            Platform.startup { }
        }
    }

    fun run(block: () -> Unit): Boolean {
        ensureStarted()
        return runCatching {
            if (Platform.isFxApplicationThread()) block() else Platform.runLater(block)
        }.isSuccess
    }
}

data class MediaPlaybackState(
    val ready: Boolean = false,
    val playing: Boolean = false,
    val currentMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null,
    val volume: Double = 0.8
)

/** JavaFX MediaPlayer 封装：Compose 只读取状态并调用控制方法。 */
class DesktopMediaController(val file: File) {
    val state = mutableStateOf(MediaPlaybackState())

    private var player: MediaPlayer? = null
    private var mediaView: MediaView? = null
    private var panel: JFXPanel? = null
    @Volatile
    private var disposed = false
    @Volatile
    private var scrubbing = false

    fun start() {
        DesktopFx.run {
            if (disposed || player != null) return@run
            runCatching {
                val media = Media(file.toURI().toString())
                val created = MediaPlayer(media)
                created.volume = state.value.volume
                created.setOnReady {
                    val duration = created.totalDuration?.toMillis()?.toLong()?.takeIf { it > 0 } ?: 0L
                    update { it.copy(ready = true, durationMs = duration, error = null) }
                }
                created.setOnError {
                    val message = created.error?.message ?: "无法播放此媒体文件"
                    update { it.copy(error = message) }
                }
                created.setOnEndOfMedia {
                    created.stop()
                    update { it.copy(playing = false, currentMs = 0L) }
                }
                created.currentTimeProperty().addListener { _, _, value ->
                    if (scrubbing) return@addListener
                    val ms = value.toMillis().toLong()
                    update { it.copy(currentMs = ms) }
                }
                created.setOnPlaying { update { it.copy(playing = true) } }
                created.setOnPaused { update { it.copy(playing = false) } }
                created.setOnStopped { update { it.copy(playing = false, currentMs = 0L) } }
                val view = MediaView(created).apply {
                    isPreserveRatio = true
                    isSmooth = true
                }
                player = created
                mediaView = view
                attachPanelLocked()
            }.onFailure { failure ->
                update { it.copy(error = failure.message ?: "媒体初始化失败") }
            }
        }
    }

    fun bindPanel(target: JFXPanel) {
        panel = target
        DesktopFx.run {
            if (disposed) return@run
            attachPanelLocked()
        }
    }

    private fun attachPanelLocked() {
        val target = panel ?: return
        val view = mediaView ?: return
        if (target.scene != null) return
        val root = StackPane(view)
        view.fitWidthProperty().bind(root.widthProperty())
        view.fitHeightProperty().bind(root.heightProperty())
        target.scene = Scene(root, FxColor.BLACK)
    }

    fun togglePlay() {
        DesktopFx.run {
            val current = player ?: return@run
            runCatching {
                if (current.status == MediaPlayer.Status.PLAYING) {
                    current.pause()
                    update { it.copy(playing = false) }
                } else {
                    if (current.status == MediaPlayer.Status.STOPPED) current.seek(Duration.ZERO)
                    current.play()
                    update { it.copy(playing = true) }
                }
            }.onFailure { failure -> update { it.copy(error = failure.message ?: "无法播放") } }
        }
    }

    fun beginScrub() {
        scrubbing = true
    }

    fun seek(ms: Long) {
        scrubbing = false
        DesktopFx.run {
            val current = player ?: return@run
            val duration = state.value.durationMs
            val target = ms.coerceIn(0L, maxOf(0L, duration))
            runCatching { current.seek(Duration.millis(target.toDouble())) }
            update { it.copy(currentMs = target) }
        }
    }

    fun setVolume(volume: Double) {
        val clamped = volume.coerceIn(0.0, 1.0)
        DesktopFx.run { runCatching { player?.volume = clamped } }
        update { it.copy(volume = clamped) }
    }

    fun dispose() {
        disposed = true
        DesktopFx.run {
            runCatching {
                player?.stop()
                player?.dispose()
            }
            player = null
            mediaView = null
            panel?.scene = null
        }
    }

    private fun update(block: (MediaPlaybackState) -> MediaPlaybackState) {
        Snapshot.withMutableSnapshot {
            state.value = block(state.value)
        }
    }
}

/** JavaFX WebView 承载 HTML 预览：允许内联脚本/样式，外部资源在注入前被清理。 */
class DesktopHtmlView(rawHtml: String) {
    val panel = JFXPanel()
    private var webView: WebView? = null
    @Volatile
    private var disposed = false

    init {
        load(rawHtml)
    }

    fun load(rawHtml: String) {
        DesktopFx.run {
            if (disposed) return@run
            runCatching {
                val view = webView ?: WebView().also { created ->
                    created.isContextMenuEnabled = false
                    webView = created
                }
                val scene = Scene(view, FxColor.WHITE)
                view.prefWidthProperty().bind(scene.widthProperty())
                view.prefHeightProperty().bind(scene.heightProperty())
                panel.scene = scene
                view.engine.isJavaScriptEnabled = true
                view.engine.loadContent(DesktopHtmlSanitizer.sanitize(rawHtml), "text/html")
            }
        }
    }

    fun dispose() {
        disposed = true
        DesktopFx.run {
            runCatching { webView?.engine?.load("about:blank") }
            panel.scene = null
            webView = null
        }
    }
}

/** 与移动端同一 CSP 语义：只允许内联脚本/样式与 data/blob 资源，外部地址一律剥离。 */
object DesktopHtmlSanitizer {
    fun sanitize(html: String): String {
        var result = html
        result = Regex("(?is)<script\\b[^>]*\\bsrc\\s*=\\s*[\"'][^\"']*[\"'][^>]*>.*?</script>").replace(result, "")
        result = Regex("(?is)<script\\b[^>]*\\bsrc\\s*=\\s*[\"'][^\"']*[\"'][^>]*/?>").replace(result, "")
        result = Regex("(?is)<link\\b[^>]*>").replace(result, "")
        result = Regex("(?is)<meta\\b[^>]*http-equiv\\s*=\\s*[\"']refresh[\"'][^>]*>").replace(result, "")
        result = Regex("(?is)@import\\s+[^;]+;").replace(result, "")
        result = Regex("(?i)url\\(\\s*[\"']?\\s*(?:https?:)?//[^)]*\\)").replace(result, "url('')")
        result = Regex("(?i)\\b(src|srcset|poster|data|href|xlink:href)\\s*=\\s*([\"'])\\s*(?:https?:)?//[^\"']*\\2")
            .replace(result) { match -> "${match.groupValues[1]}=\"\"" }
        val csp = "<meta http-equiv=\"Content-Security-Policy\" content=\"${WorkspaceHtmlPreviewSupport.contentSecurityPolicy}\">"
        val head = Regex("(?i)<head\\b[^>]*>").find(result)
        result = if (head != null) {
            result.substring(0, head.range.last + 1) + csp + result.substring(head.range.last + 1)
        } else {
            csp + result
        }
        return result
    }
}
