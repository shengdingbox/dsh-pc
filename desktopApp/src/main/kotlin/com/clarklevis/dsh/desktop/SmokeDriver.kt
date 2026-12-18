package com.clarklevis.dsh.desktop

import com.clarklevis.dsh.desktop.platform.DesktopHostStore
import com.clarklevis.dsh.desktop.platform.DesktopSettings
import com.clarklevis.dsh.shared.projection.ConversationItemKind
import com.clarklevis.dsh.shared.protocol.GatewayPairingPayload
import com.clarklevis.dsh.shared.protocol.GatewayQuestionAnswer
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Window
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * 仅用于本地验证与回归：当设置 WHALENESS_DESKTOP_SMOKE_DIR 时启动后自动驱动界面、
 * 截图并把关键状态写入 result.json，然后退出。正常启动（未设置环境变量）不会走这里。
 */
data class SmokeEnv(
    val dir: File,
    val scenario: String,
    val shot: String,
    val seedEndpoint: String?,
    val seedToken: String?,
    val gatewayId: String?,
    val theme: String?
) {
    companion object {
        fun fromEnv(): SmokeEnv? {
            val dir = System.getenv("WHALENESS_DESKTOP_SMOKE_DIR")?.takeIf { it.isNotBlank() } ?: return null
            return SmokeEnv(
                dir = File(dir).also { it.mkdirs() },
                scenario = System.getenv("WHALENESS_DESKTOP_SCENARIO")?.takeIf { it.isNotBlank() } ?: "onboarding",
                shot = System.getenv("WHALENESS_DESKTOP_SHOT")?.takeIf { it.isNotBlank() } ?: "shot.png",
                seedEndpoint = System.getenv("WHALENESS_DESKTOP_SEED_ENDPOINT")?.takeIf { it.isNotBlank() },
                seedToken = System.getenv("WHALENESS_DESKTOP_SEED_TOKEN")?.takeIf { it.isNotBlank() },
                gatewayId = System.getenv("WHALENESS_DESKTOP_SEED_GATEWAY_ID")?.takeIf { it.isNotBlank() },
                theme = System.getenv("WHALENESS_DESKTOP_THEME")?.takeIf { it.isNotBlank() }
            )
        }
    }
}

fun seedSmokeConfig(env: SmokeEnv) {
    val endpoint = env.seedEndpoint ?: return
    val token = env.seedToken ?: return
    val store = DesktopHostStore()
    val payload = GatewayPairingPayload(
        version = 2,
        publicUrl = endpoint,
        pairingCode = "smoke-pair",
        expiresAt = System.currentTimeMillis().toDouble() + 60_000.0,
        gatewayId = env.gatewayId ?: "3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a",
        gatewayName = "Studio Workstation",
        endpoints = listOf(endpoint)
    )
    val profile = store.upsertProfileFromPairing(payload)
    store.saveToken(profile.localId, token)
    store.selectProfile(profile.localId)
    store.updateSettings(
        DesktopSettings(
            theme = env.theme ?: "dark",
            notifications = false,
            sendMode = "queue"
        )
    )
}

suspend fun runSmokeScenario(env: SmokeEnv, controller: DesktopAppController, window: Window, onFinish: () -> Unit) {
    var captured = false
    val result: JsonObject = try {
        when (env.scenario) {
            "onboarding" -> {
                delay(1000)
                buildJsonObject {
                    put("profiles", controller.profiles.size)
                    put("onboarding", controller.profiles.isEmpty())
                }
            }
            "welcome" -> {
                awaitConnected(controller)
                delay(400)
                buildJsonObject {
                    put("connected", controller.isConnected)
                    put("profileName", controller.activeProfile?.profile?.displayName ?: "")
                    put("workspaces", controller.workspaceList.size)
                    put("sessions", controller.visibleSessions.size)
                }
            }
            "pair" -> {
                val endpoint = env.seedEndpoint ?: error("missing seed endpoint")
                val gatewayId = env.gatewayId ?: "3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a"
                val payloadJson = """{"version":2,"publicUrl":"$endpoint","pairingCode":"smoke-pair-code","expiresAt":${System.currentTimeMillis() + 60_000},"gatewayId":"$gatewayId","gatewayName":"Studio Workstation","endpoints":["$endpoint"]}"""
                val encoded = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(payloadJson.toByteArray(Charsets.UTF_8))
                controller.updatePairDraft(encoded)
                val invalidFirst = run {
                    controller.submitPair("not-valid-pairing")
                    controller.pairError
                }
                controller.submitPair(encoded)
                awaitConnected(controller)
                await(10_000, "token saved") { controller.profiles.any { it.hasToken } }
                delay(300)
                buildJsonObject {
                    put("invalidRejected", !invalidFirst.isNullOrBlank())
                    put("pairError", controller.pairError ?: "")
                    put("profiles", controller.profiles.size)
                    put("hasToken", controller.profiles.firstOrNull()?.hasToken == true)
                    put("connected", controller.isConnected)
                    put("profileName", controller.activeProfile?.profile?.displayName ?: "")
                    put("sessions", controller.visibleSessions.size)
                }
            }
            "chat" -> {
                val (data, shot) = runChatScenario(env, controller, window)
                captured = shot
                data
            }
            "settings" -> {
                awaitConnected(controller)
                controller.openSettingsModal()
                delay(450)
                buildJsonObject {
                    put("modal", controller.modal?.let { it::class.simpleName } ?: "")
                }
            }
            "hosts" -> {
                awaitConnected(controller)
                controller.openHostsModal()
                delay(450)
                buildJsonObject {
                    put("modal", controller.modal?.let { it::class.simpleName } ?: "")
                    put("profiles", controller.profiles.size)
                }
            }
            "new-session" -> {
                awaitConnected(controller)
                controller.openNewSessionModal()
                delay(450)
                buildJsonObject {
                    put("modal", controller.modal?.let { it::class.simpleName } ?: "")
                    put("workspaces", controller.workspaceList.size)
                }
            }
            "create-flow" -> {
                val (data, shot) = runCreateScenario(env, controller, window)
                captured = shot
                data
            }
            "light-chat" -> {
                awaitConnected(controller)
                val session = controller.visibleSessions.firstOrNull { it.title.contains("部署脚本") } ?: controller.visibleSessions.first()
                controller.selectSession(session.id)
                await(12_000, "history") { controller.conversationUi.items.isNotEmpty() }
                delay(450)
                buildJsonObject {
                    put("sessionTitle", controller.sessionTitle(session.id))
                    put("items", controller.conversationUi.items.size)
                }
            }
            else -> buildJsonObject { put("error", "unknown scenario: ${env.scenario}") }
        }
    } catch (error: Throwable) {
        buildJsonObject { put("error", error.message ?: error::class.simpleName ?: "smoke-failed") }
    }
    val finalResult = if (captured) result else {
        delay(260)
        capture(env, window)
        JsonObject(result + ("shot" to kotlinx.serialization.json.JsonPrimitive(env.shot)))
    }
    File(env.dir, "result.json").writeText(finalResult.toString(), Charsets.UTF_8)
    println("SMOKE_RESULT " + finalResult.toString())
    delay(160)
    onFinish()
}

private suspend fun awaitConnected(controller: DesktopAppController) {
    await(20_000, "connected + catalogs") {
        controller.isConnected && controller.workspacesLoaded && controller.sessionsLoaded
    }
    delay(200)
}

private suspend fun runChatScenario(env: SmokeEnv, controller: DesktopAppController, window: Window): Pair<JsonObject, Boolean> {
    awaitConnected(controller)
    val target = controller.visibleSessions.firstOrNull { it.id == "session-9f3a2b1c" }
        ?: controller.visibleSessions.firstOrNull { it.title.contains("Windows") }
        ?: controller.visibleSessions.first()
    controller.selectSession(target.id)
    await(15_000, "history") { controller.conversationUi.items.size >= 3 }
    delay(350)
    val historyItems = controller.conversationUi.items
    val historyAssistant = historyItems.firstOrNull { it.kind == ConversationItemKind.ASSISTANT }
    val historyTool = historyItems.count { it.kind == ConversationItemKind.TOOL || it.kind == ConversationItemKind.TOOL_RESULT }
    val historyReasoning = historyItems.count { it.kind == ConversationItemKind.REASONING }

    controller.updateComposerText("请运行测试并告诉我结果")
    controller.sendMessage()
    await(15_000, "question requested") { controller.questions.pendingRequests.isNotEmpty() }
    delay(300)
    val pendingQuestions = controller.questions.pendingRequests.toList()
    val questionVisible = pendingQuestions.isNotEmpty()
    val answers = mutableListOf<GatewayQuestionAnswer>()
    for (question in pendingQuestions.first().questions) {
        val firstOption = question.options?.firstOrNull()?.label
        val selected = if (firstOption != null) listOf(firstOption) else emptyList()
        val custom = if (selected.isEmpty()) "希望体积尽量小" else null
        answers.add(GatewayQuestionAnswer(question.id, selected, custom))
    }
    controller.submitQuestion(pendingQuestions.first().rpcId, answers)
    await(10_000, "approval requested") { controller.approvals.pendingRequests.isNotEmpty() }
    delay(350)
    val approvals = controller.approvals.pendingRequests.toList()
    val approvalVisible = approvals.isNotEmpty()
    val approvalReason = approvals.firstOrNull()?.displayReason?.get("zh-CN") ?: ""
    controller.toggleInfoDrawer()
    await(8_000, "info loaded") {
        controller.info.modelCatalog != null && controller.info.permissions != null &&
            (controller.info.context != null || controller.info.stats != null)
    }
    delay(400)

    val infoSnap = controller.info
    val items = controller.conversationUi.items
    val assistantItems = items.filter { it.kind == ConversationItemKind.ASSISTANT }
    val toolCards = items.count { it.kind == ConversationItemKind.TOOL || it.kind == ConversationItemKind.TOOL_RESULT }
    val reasoningCards = items.count { it.kind == ConversationItemKind.REASONING }
    val imageAttachments = items.flatMap { it.images }.distinctBy { it.attachmentId }
    val loadedImages = controller.images.keys.filter { it.startsWith(target.id + ":") }
    val questionGone = controller.questions.pendingRequests.isEmpty()

    // 截图包含：历史 + 流式最终消息 + 工具卡片 + 审批卡片 + 信息抽屉
    delay(150)
    capture(env, window)

    val approvalResolved = if (approvals.isNotEmpty()) {
        controller.answerApproval(approvals.first().rpcId, "allowed-once")
        var resolved = false
        for (index in 0 until 60) {
            delay(100)
            if (controller.approvals.pendingRequests.isEmpty()) {
                resolved = true
                break
            }
        }
        resolved
    } else false

    val data = buildJsonObject {
        put("sessionTitle", controller.sessionTitle(target.id))
        put("historyAssistant", historyAssistant?.text?.take(60) ?: "")
        put("historyToolCount", historyTool)
        put("historyReasoningCount", historyReasoning)
        put("questionVisible", questionVisible)
        put("questionGone", questionGone)
        put("approvalVisible", approvalVisible)
        put("approvalReason", approvalReason)
        put("approvalResolved", approvalResolved)
        put("messagesCount", items.size)
        put("toolCards", toolCards)
        put("reasoningCards", reasoningCards)
        put("assistantText", assistantItems.lastOrNull()?.text?.take(80) ?: "")
        put("imageAttachments", imageAttachments.size)
        put("loadedImages", loadedImages.size)
        put("modelOptions", infoSnap.modelCatalog?.groups?.flatMap { group -> group.models.map { it.name } }.orEmpty().toString())
        put("permissionOptions", infoSnap.permissions?.options?.map { it.name }.orEmpty().toString())
        put("usageLoaded", infoSnap.context != null || infoSnap.stats != null)
        put("composerText", controller.composerText)
        put("shot", env.shot)
    }
    return data to true
}

private suspend fun runCreateScenario(env: SmokeEnv, controller: DesktopAppController, window: Window): Pair<JsonObject, Boolean> {
    awaitConnected(controller)
    val beforeCount = controller.visibleSessions.size
    val beforeIds = controller.visibleSessions.map { it.id }.toSet()
    controller.openNewSessionModal()
    delay(200)
    controller.confirmNewSession()
    await(12_000, "new session selected") {
        val id = controller.selectedSessionId
        controller.modal == null && id != null && id !in beforeIds
    }
    val newId = controller.selectedSessionId ?: error("no selected session")
    controller.updateComposerText("你好，测试一下新会话")
    controller.sendMessage()
    await(12_000, "assistant reply") {
        controller.conversationUi.items.any { it.kind == ConversationItemKind.ASSISTANT }
    }
    delay(1700)
    capture(env, window)
    val data = buildJsonObject {
        put("newSessionId", newId)
        put("sessionTitle", controller.sessionTitle(newId))
        put("sessionsBefore", beforeCount)
        put("sessionsAfter", controller.visibleSessions.size)
        put("userMessages", controller.conversationUi.items.count { it.kind == ConversationItemKind.USER })
        put("assistantMessages", controller.conversationUi.items.count { it.kind == ConversationItemKind.ASSISTANT })
        put("running", controller.conversationUi.running)
        put("shot", env.shot)
    }
    return data to true
}

private suspend fun await(timeoutMs: Long, label: String, condition: () -> Boolean) {
    val start = System.currentTimeMillis()
    while (System.currentTimeMillis() - start < timeoutMs) {
        if (runCatching(condition).getOrDefault(false)) return
        delay(120)
    }
    throw IllegalStateException("等待超时：$label")
}

private fun capture(env: SmokeEnv, window: Window) {
    val file = File(env.dir, env.shot)
    file.parentFile?.mkdirs()
    try {
        window.isAlwaysOnTop = true
        window.toFront()
        window.requestFocus()
        Thread.sleep(420)
        val bounds: Rectangle = window.bounds
        val capture = Robot().createScreenCapture(Rectangle(bounds.x, bounds.y, bounds.width.coerceAtLeast(1), bounds.height.coerceAtLeast(1)))
        ImageIO.write(capture, "png", file)
    } catch (error: Throwable) {
        val fallback = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        ImageIO.write(fallback, "png", file)
        println("SMOKE_CAPTURE_ERROR " + (error.message ?: error::class.simpleName))
    } finally {
        window.isAlwaysOnTop = false
    }
}
