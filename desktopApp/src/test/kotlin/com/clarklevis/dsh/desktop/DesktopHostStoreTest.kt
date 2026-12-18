package com.clarklevis.dsh.desktop

import com.clarklevis.dsh.desktop.platform.DesktopCrypto
import com.clarklevis.dsh.desktop.platform.DesktopHostStore
import com.clarklevis.dsh.desktop.platform.DesktopSettings
import com.clarklevis.dsh.desktop.ui.MdBlock
import com.clarklevis.dsh.desktop.ui.parseMarkdown
import com.clarklevis.dsh.shared.protocol.GatewayPairingPayload
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopHostStoreTest {
    private fun tempDir(): File = Files.createTempDirectory("whaleness-desktop-store-test").toFile().also { it.deleteOnExit() }

    @Test
    fun storesProfilesAndEncryptsTokens() {
        val dir = tempDir()
        val store = DesktopHostStore(dir)
        val payload = GatewayPairingPayload(
            version = 2,
            publicUrl = "ws://192.168.1.20:18800/ws",
            pairingCode = "code",
            expiresAt = 9999999999999.0,
            gatewayId = "3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a",
            gatewayName = "Studio PC",
            endpoints = listOf("ws://192.168.1.20:18800/ws", "wss://gw.example.com/ws")
        )
        val profile = store.upsertProfileFromPairing(payload)
        assertEquals("Studio PC", profile.gatewayName)
        assertEquals(listOf("ws://192.168.1.20:18800/ws", "wss://gw.example.com/ws"), profile.endpoints)
        assertEquals(profile.localId, store.selectedProfileId())

        store.saveToken(profile.localId, "secret-token")
        assertTrue(store.hasToken(profile.localId))
        assertEquals("secret-token", store.loadToken(profile.localId))
        assertFalse(store.profileForEndpoint("ws://192.168.1.20:18800/ws/") == null)

        val reloaded = DesktopHostStore(dir)
        assertEquals("secret-token", reloaded.loadToken(profile.localId))
        val rawConfig = File(dir, "config.json").readText()
        assertFalse(rawConfig.contains("secret-token"), "token 不应以明文写入配置")

        // 同一网关重新配对：按连接方式合并地址，保留未出现在新配对中的公网地址
        val merged = reloaded.upsertProfileFromPairing(
            payload.copy(
                publicUrl = "ws://192.168.1.21:18800/ws",
                endpoints = listOf("ws://192.168.1.21:18800/ws")
            )
        )
        assertEquals(profile.localId, merged.localId)
        assertTrue(merged.endpoints.contains("ws://192.168.1.21:18800/ws"))
        assertTrue(merged.endpoints.contains("wss://gw.example.com/ws"))
        assertFalse(merged.endpoints.contains("ws://192.168.1.20:18800/ws"))

        reloaded.renameProfile(profile.localId, "我的主机")
        assertEquals("我的主机", reloaded.profile(profile.localId)?.displayName)
        reloaded.renameProfile(profile.localId, "  ")
        assertEquals("Studio PC", reloaded.profile(profile.localId)?.displayName)

        reloaded.updateSettings(DesktopSettings(theme = "neon", fontSize = 999, sendMode = "weird"))
        val clamped = reloaded.settings()
        assertEquals("system", clamped.theme)
        assertEquals(140, clamped.fontSize)
        assertEquals("queue", clamped.sendMode)

        reloaded.removeProfile(profile.localId)
        assertNull(reloaded.profile(profile.localId))
        assertFalse(reloaded.hasToken(profile.localId))
        assertNull(reloaded.selectedProfileId())
    }

    @Test
    fun deviceIdIsStableAndEncrypted() {
        val dir = tempDir()
        val first = DesktopHostStore(dir).loadOrCreateDeviceId()
        val second = DesktopHostStore(dir).loadOrCreateDeviceId()
        assertEquals(first, second)
        assertTrue(Regex("^[0-9a-f-]{36}$").matches(first))
        assertFalse(File(dir, "config.json").readText().contains(first))
    }

    @Test
    fun cryptoRoundTrip() {
        val encoded = DesktopCrypto.encrypt("hello-token")
        assertNotNull(DesktopCrypto.decrypt(encoded))
        assertEquals("hello-token", DesktopCrypto.decrypt(encoded))
    }
}

class MarkdownParserTest {
    @Test
    fun parsesBlocks() {
        val blocks = parseMarkdown(
            """
            # 标题

            第一段 **加粗** 与 `code` 和 [链接](https://example.com)

            - 项一
            - [x] 已完成

            | A | B |
            | --- | ---: |
            | 1 | 2 |

            > 引用内容

            ```js
            console.log("<x>")
            ```
            """.trimIndent()
        )
        assertTrue(blocks.any { it is MdBlock.Heading && it.level == 1 && it.text == "标题" })
        assertTrue(blocks.any { it is MdBlock.Paragraph && it.text.contains("**加粗**") })
        val list = blocks.filterIsInstance<MdBlock.ListBlock>().first()
        assertEquals(2, list.items.size)
        assertEquals(true, list.items[1].task)
        val table = blocks.filterIsInstance<MdBlock.Table>().first()
        assertEquals(listOf("A", "B"), table.headers)
        assertEquals(listOf(0, 2), table.aligns)
        assertEquals(listOf(listOf("1", "2")), table.rows)
        assertTrue(blocks.any { it is MdBlock.Quote })
        val code = blocks.filterIsInstance<MdBlock.Code>().first()
        assertEquals("js", code.language)
        assertEquals("console.log(\"<x>\")", code.code)
    }

    @Test
    fun handlesStreamingUnclosedFence() {
        val blocks = parseMarkdown("```kotlin\nval a = 1\n")
        assertEquals(1, blocks.size)
        val code = blocks.first() as MdBlock.Code
        assertEquals("kotlin", code.language)
        assertEquals("val a = 1", code.code)
    }
}
