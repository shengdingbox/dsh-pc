package com.clarklevis.dsh.desktop

import com.clarklevis.dsh.desktop.platform.DesktopHtmlSanitizer
import com.clarklevis.dsh.desktop.platform.DesktopHtmlView
import com.clarklevis.dsh.desktop.platform.DesktopMediaController
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopRenderersTest {
    @Test
    fun htmlSanitizerKeepsInlineScriptsAndRemovesExternalResources() {
        val html = """
            <html><head>
            <script src="https://evil.example/a.js"></script>
            <link rel="stylesheet" href="https://evil.example/a.css">
            </head><body style="background:url(https://evil.example/bg.png)">
            <img src="https://evil.example/x.png"><a href="https://evil.example/link">link</a>
            <script>window.ok = true;</script>
            </body></html>
        """.trimIndent()
        val sanitized = DesktopHtmlSanitizer.sanitize(html)
        assertTrue("evil.example" !in sanitized)
        assertTrue(sanitized.contains("window.ok = true"))
        assertTrue(sanitized.contains("Content-Security-Policy"))
    }

    @Test
    fun javafxHtmlViewAndMediaPlayerInitialize() {
        val html = DesktopHtmlView("<html><body><p id=\"x\">ok</p><script>window.ok = true;</script></body></html>")
        assertNotNull(html.panel)
        var rendered = false
        var attempts = 0
        while (!rendered && attempts < 100) {
            Thread.sleep(50)
            rendered = runCatching {
                val field = html.javaClass.getDeclaredField("webView").apply { isAccessible = true }
                field.get(html) != null
            }.getOrDefault(false)
            attempts++
        }
        assertTrue(rendered, "JavaFX WebView 未初始化")
        html.dispose()

        val wav = File(Files.createTempDirectory("whaleness-media").toFile(), "tone.wav")
        wav.writeBytes(simpleWav())
        val media = DesktopMediaController(wav)
        media.start()
        var waited = 0
        while (!media.state.value.ready && media.state.value.error == null && waited < 200) {
            Thread.sleep(50)
            waited++
        }
        assertNull(media.state.value.error, "媒体错误：${media.state.value.error}")
        assertTrue(media.state.value.ready, "JavaFX MediaPlayer 未就绪")
        media.dispose()
    }

    private fun simpleWav(): ByteArray {
        val sampleRate = 8000
        val samples = sampleRate / 4
        val dataSize = samples * 2
        val out = ByteArrayOutputStream()
        fun le16(value: Int) { out.write(value and 0xff); out.write((value shr 8) and 0xff) }
        fun le32(value: Int) { le16(value and 0xffff); le16((value shr 16) and 0xffff) }
        out.write("RIFF".toByteArray())
        le32(36 + dataSize)
        out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray())
        le32(16); le16(1); le16(1); le32(sampleRate); le32(sampleRate * 2); le16(2); le16(16)
        out.write("data".toByteArray())
        le32(dataSize)
        repeat(samples) { le16(0) }
        return out.toByteArray()
    }
}
