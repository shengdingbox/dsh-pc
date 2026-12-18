package com.clarklevis.dsh.desktop

import com.clarklevis.dsh.desktop.platform.DesktopHostStore
import com.clarklevis.dsh.desktop.platform.DesktopHtmlSanitizer
import com.clarklevis.dsh.desktop.platform.DesktopImageProcessing
import com.clarklevis.dsh.desktop.platform.DesktopPdfRenderer
import com.clarklevis.dsh.desktop.platform.WorkspaceFilePreview
import com.clarklevis.dsh.desktop.ui.MdBlock
import com.clarklevis.dsh.desktop.ui.parseMarkdown
import com.clarklevis.dsh.desktop.ui.parseMarkdownImageLine
import com.clarklevis.dsh.desktop.util.methodLabel
import com.clarklevis.dsh.shared.protocol.GatewayDirectoryItem
import com.clarklevis.dsh.shared.projection.ConversationItemKind
import com.clarklevis.dsh.shared.projection.TrajectoryNodeKind
import com.clarklevis.dsh.shared.protocol.GatewayQuestionAnswer
import com.clarklevis.dsh.shared.protocol.GatewayQuoteTextParts
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 端到端验证桌面控制器与共享 KMP 层的集成：真实 OkHttp WebSocket + GatewayRuntime +
 * SplitGatewayTransport + SharedQuestionStore/SharedApprovalStore + ConversationProjector。
 */
class DesktopAppControllerIntegrationTest {
    private val gatewayId = "3f8d9f8e-5d2b-4bd8-9c3e-6a5c1d2e3f4a"
    private val token = "test-token"
    private val samplePng = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    )

    private lateinit var home: File
    private lateinit var server: MockWebServer
    private lateinit var executor: ExecutorService
    private lateinit var dispatcher: CoroutineDispatcher
    private lateinit var controller: DesktopAppController
    private val receivedTypes = mutableListOf<String>()
    private val executedLines = mutableListOf<String?>()
    private val messageReceipts = mutableListOf<List<String>>()
    private val uploads = mutableMapOf<String, UploadState>()
    private var uploadSerial = 0
    private val virtualFiles = mutableMapOf<String, VirtualFile>()
    private val transferFiles = mutableMapOf<String, VirtualFile>()
    private var transferSerial = 0
    private val extraDirectories = mutableMapOf<String, MutableList<String>>()

    private data class VirtualFile(val name: String, val mediaType: String, val bytes: ByteArray)

    private data class UploadState(
        val sessionId: String,
        val name: String,
        val size: Long,
        val sha256: String,
        var confirmed: Long = 0L
    )
    @Volatile
    private var createdNewSession = false
    @Volatile
    private var newSessionHasMessages = false
    @Volatile
    private var createdWorkspacePath: String? = null
    @Volatile
    private var mockWebSearchEnabled = false
    @Volatile
    private var mockGatewayEntryEnabled = true

    @BeforeTest
    fun setUp() {
        home = Files.createTempDirectory("whaleness-desktop-it").toFile().also { it.deleteOnExit() }
        virtualFiles["notes.md"] = VirtualFile(
            "notes.md", "text/markdown",
            "# 项目说明\n\n- 预览测试\n- 下载测试\n".toByteArray(Charsets.UTF_8)
        )
        virtualFiles["pic.png"] = VirtualFile("pic.png", "image/png", samplePng)
        server = MockWebServer()
        server.dispatcher = gatewayDispatcher()
        server.start(java.net.InetAddress.getByName("127.0.0.1"), 0)
        executor = Executors.newSingleThreadExecutor()
        dispatcher = executor.asCoroutineDispatcher()
        controller = DesktopAppController(DesktopHostStore(home), dispatcher, "Test PC")
    }

    @AfterTest
    fun tearDown() {
        runCatching { controller.disconnectActive() }
        Thread.sleep(350)
        controller.dispose()
        executor.shutdownNow()
        runCatching { server.shutdown() }
    }

    @Test
    fun pairingConnectHistoryStreamingQuestionApprovalInfoAndSessionActions() {
        val endpoint = "ws://127.0.0.1:${server.port}/ws"
        val pairingPayload = buildJsonObject {
            put("version", 2)
            put("publicUrl", endpoint)
            put("pairingCode", "pair-123")
            put("expiresAt", (System.currentTimeMillis() + 60_000).toDouble())
            put("gatewayId", gatewayId)
            put("gatewayName", "Studio Workstation")
            put("endpoints", buildJsonArray { add(JsonPrimitive(endpoint)) })
        }
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(pairingPayload.toString().toByteArray(Charsets.UTF_8))

        // 无效配对内容被共享解析器拒绝
        controller.submitPair("not-valid-pairing")
        assertNotNull(controller.pairError)

        // 配对 → 收到 paired token（DPAPI 保存）→ hello → 自动请求目录
        controller.submitPair(encoded)
        waitUntil("connected with catalogs") {
            controller.isConnected && controller.workspacesLoaded && controller.sessionsLoaded
        }
        waitUntil("profile token saved") { controller.profiles.any { it.hasToken } }
        val profileId = controller.profiles.first().profile.localId
        val store = DesktopHostStore(home)
        assertEquals(token, store.loadToken(profileId))
        assertEquals("Studio Workstation", controller.activeProfile?.profile?.gatewayName)
        assertEquals(2, controller.workspaceList.size)
        assertEquals("局域网", methodLabel(controller.gatewayState.endpoint))
        // 与 Android/iOS 一致：子代理会话在原始列表中保留，但不出现在历史/侧栏可见会话中
        assertTrue(controller.sessionListState.sessions.any { it.id == "session-sub1" && it.isSubagent })
        assertTrue(controller.visibleSessions.none { it.id == "session-sub1" })
        assertEquals(listOf("session-1"), controller.visibleSessions.map { it.id })
        assertTrue(receivedTypes.containsAll(listOf("workspaces", "sessions", "host")))
        assertTrue(store.profileForEndpoint(endpoint) != null)

        // 打开会话：历史加载 + 投影
        controller.selectSession("session-1")
        waitUntil("history projected") { controller.conversationUi.items.size >= 2 }
        val historyItems = controller.conversationUi.items
        assertEquals(ConversationItemKind.USER, historyItems[0].kind)
        assertEquals("历史提问", historyItems[0].text)
        assertEquals(ConversationItemKind.ASSISTANT, historyItems[1].kind)
        assertEquals("历史回答", historyItems[1].text)
        assertEquals("session-1", controller.selectedSessionId)
        assertTrue(controller.trajectoryNodes("session-1").any { it.kind == TrajectoryNodeKind.INPUT })

        // 引用回复：插入 quote 到草稿后可由共享 GatewayQuoteTextParts 解析
        controller.insertQuote("历史回答片段")
        assertTrue(controller.composerText.startsWith("> 历史回答片段"))
        assertNotNull(GatewayQuoteTextParts.parse(controller.composerText))
        controller.updateComposerText("")

        // 服务端搜索
        controller.updateSearchQuery("测试")
        waitUntil("search frame") { controller.remoteSearchResults.isNotEmpty() }
        assertEquals("命中的正文片段", controller.searchSnippet("session-1"))
        controller.updateSearchQuery("")
        assertTrue(controller.remoteSearchResults.isEmpty())

        // 置顶
        controller.togglePinned("session-1")
        waitUntil("session pinned") { controller.isPinned("session-1") }

        // Agent 预设与斜杠命令
        waitUntil("agent presets loaded") {
            controller.presetSnapshot.presets.isNotEmpty() && controller.presetSnapshot.agentPreset == "default"
        }
        controller.selectAgentPreset("researcher")
        waitUntil("agent preset selected") { controller.presetSnapshot.agentPreset == "researcher" }
        assertTrue(receivedTypes.contains("select-agent-preset"))
        controller.updateComposerText("/")
        waitUntil("slash catalog") { controller.slashSnapshot.catalogVisible && controller.slashSnapshot.filteredCommands.isNotEmpty() }
        assertEquals("compact", controller.slashSnapshot.filteredCommands.first().name)
        controller.updateComposerText("/review")
        waitUntil("slash active command") { controller.slashSnapshot.activeCommand?.name == "review" }
        controller.sendMessage()
        waitUntil("slash command executed") {
            synchronized(executedLines) { executedLines.contains("/review") } && controller.composerText.isEmpty()
        }
        controller.updateComposerText("/")
        waitUntil("slash catalog reopened") { controller.slashSnapshot.catalogVisible }
        controller.selectSlashItem("compact")
        waitUntil("immediate slash command executed") {
            synchronized(executedLines) { executedLines.contains("/compact") } && controller.composerText.isEmpty()
        }

        // 文件上传：选择文件 → 分块上传 → 回执随消息发送 → 发送成功清理草稿
        val uploadSource = File(home, "report.txt").apply { writeBytes(ByteArray(9000) { (it % 251).toByte() }) }
        controller.importUploads(listOf(uploadSource))
        waitUntil("upload ready") {
            controller.uploadDrafts.size == 1 && controller.uploadDrafts.first().status == "ready" && controller.uploadCanSend
        }
        assertEquals("report.txt", controller.uploadDrafts.first().name)
        assertEquals(9000L, controller.uploadDrafts.first().size)
        assertTrue(receivedTypes.contains("file-upload-finish"))

        // 发送消息：流式 chunk 归并 + 最终消息 + turn/end
        controller.updateComposerText("测试消息")
        controller.sendMessage()
        waitUntil("streaming reply projected") {
            controller.conversationUi.items.any { it.kind == ConversationItemKind.ASSISTANT && it.text == "你好，世界" }
        }
        val finalAssistant = controller.conversationUi.items.last { it.kind == ConversationItemKind.ASSISTANT }
        assertEquals("DeepSeek", finalAssistant.title)
        assertEquals("", controller.composerText)
        assertTrue(receivedTypes.contains("message"))
        waitUntil("uploaded receipts sent with message") {
            synchronized(messageReceipts) { messageReceipts.any { it.contains("receipt-1") } }
        }
        waitUntil("upload drafts cleared after send") { controller.uploadDrafts.isEmpty() }

        // 排队消息：session-queue 快照 + 移除操作
        waitUntil("queue loaded") { controller.queueSnapshot.queues["session-1"]?.any { it.id == "queue-1" } == true }
        assertEquals("排队的消息", controller.queuePreview(controller.queueSnapshot.queues["session-1"]!!.first()))
        controller.queueAction("session-1", "queue-1", "remove")
        waitUntil("queue removed") { controller.queueSnapshot.queues["session-1"].orEmpty().isEmpty() }
        assertTrue(receivedTypes.contains("queue-update"))

        // Human Question：多选回答 → question-response accepted → resolved → approval-requested
        waitUntil("question requested") { controller.questions.pendingRequests.isNotEmpty() }
        val question = controller.questions.pendingRequests.first()
        assertEquals("rpc-q1", question.rpcId)
        assertEquals("q1", question.questions.first().id)
        controller.submitQuestion("rpc-q1", listOf(GatewayQuestionAnswer("q1", listOf("选项 A"), "补充")))
        waitUntil("question resolved and approval requested") {
            controller.questions.pendingRequests.isEmpty() && controller.approvals.pendingRequests.isNotEmpty()
        }
        assertTrue(receivedTypes.contains("question-answer"))

        // 工具审批：允许一次 → approval-response accepted → resolved
        val approval = controller.approvals.pendingRequests.first()
        assertEquals("run_command", approval.toolName)
        assertEquals("执行命令需要确认", approval.displayReason?.get("zh-CN"))
        controller.answerApproval("rpc-a1", "allowed-once")
        waitUntil("approval resolved") { controller.approvals.pendingRequests.isEmpty() }
        assertTrue(receivedTypes.contains("approval-response"))

        // 工作区改动评审：事件发现 → summary → diff
        waitUntil("workspace changes visible") { controller.workspaceChanges.visible }
        controller.openWorkspaceChanges()
        waitUntil("workspace summary") { controller.workspaceChanges.summary?.files?.size == 1 }
        controller.selectWorkspaceChange(0)
        waitUntil("workspace diff rows") { controller.workspaceChanges.rows.any { it.kind == "added" } }
        assertTrue(controller.workspaceChanges.rows.any { it.kind == "deleted" })
        controller.closeWorkspaceChanges()

        // 附件按需拉取 + 解码
        controller.requestAttachment("session-1", com.clarklevis.dsh.shared.protocol.GatewayImageAttachment(
            attachmentId = "att-1", mediaType = "image/png", bytes = samplePng.size, width = 1, height = 1, name = "dot.png"
        ))
        waitUntil("attachment image decoded") { controller.images.containsKey("session-1:att-1") }

        // 会话信息抽屉：模型 / 权限 / 用量 / 统计
        controller.toggleInfoDrawer()
        waitUntil("info loaded") {
            controller.info.modelCatalog != null && controller.info.permissions != null &&
                controller.info.context != null && controller.info.stats != null
        }
        assertEquals(listOf("DeepSeek-V4", "DeepSeek-R1"), controller.info.modelCatalog?.groups?.flatMap { group -> group.models.map { it.name } })
        assertEquals("DeepSeek-V4", controller.info.modelSelection?.model)
        assertEquals("workspace-write", controller.info.permissions?.currentValue)
        assertEquals(3, controller.info.permissions?.options?.size)
        assertEquals(21600, controller.info.context?.pressure?.projectedTokens)
        assertEquals(7, controller.info.stats?.stats?.steps)

        controller.selectModel("deepseek", "DeepSeek-R1", null)
        waitUntil("model selected") { controller.info.modelSelection?.model == "DeepSeek-R1" }
        controller.selectPermission("read-only")
        waitUntil("permission selected") { controller.info.permissions?.currentValue == "read-only" }
        controller.saveDefaultModel()

        // 新建会话 / 重命名 / 归档
        controller.openNewSessionModal()
        assertTrue(controller.modal is AppModal.NewSession)
        controller.confirmNewSession()
        waitUntil("new session selected") { controller.selectedSessionId == "session-new123" && controller.modal == null }
        // Android/iOS 规则：空白会话在发出首条消息前不出现在侧栏列表（Chat 页仍可直接输入）。
        waitUntil("blank session hidden from sidebar") { controller.visibleSessions.none { it.id == "session-new123" } }
        controller.updateComposerText("新会话第一条消息")
        controller.sendMessage()
        waitUntil("new session visible after first message") {
            controller.visibleSessions.any { it.id == "session-new123" && it.title.startsWith("新会话") }
        }

        controller.openRenameSession()
        controller.confirmRenameSession("重命名后的会话")
        waitUntil("session renamed") { controller.sessionTitle("session-new123") == "重命名后的会话" }

        controller.archiveSession("session-new123")
        waitUntil("session archived") { controller.selectedSessionId == null && "session-new123" in controller.sessionListState.archivedSessionIds && controller.visibleSessions.none { it.id == "session-new123" } }

        // 断开
        controller.disconnectActive()
        waitUntil("disconnected") { !controller.isConnected && controller.profiles.isNotEmpty() }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun workspaceFilesDirectoryPickerImageProcessingAndMarkdownImages() {
        val endpoint = "ws://127.0.0.1:${server.port}/ws"
        val pairingPayload = buildJsonObject {
            put("version", 2)
            put("publicUrl", endpoint)
            put("pairingCode", "pair-456")
            put("expiresAt", (System.currentTimeMillis() + 60_000).toDouble())
            put("gatewayId", gatewayId)
            put("gatewayName", "Studio Workstation")
            put("endpoints", buildJsonArray { add(JsonPrimitive(endpoint)) })
        }
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(pairingPayload.toString().toByteArray(Charsets.UTF_8))
        controller.submitPair(encoded)
        waitUntil("connected") { controller.isConnected && controller.workspacesLoaded && controller.sessionsLoaded }
        controller.selectSession("session-1")
        waitUntil("history loaded") { controller.conversationUi.items.size >= 2 }

        // 工作区文件浏览：目录排序、进入子目录、Markdown 预览、下载保存
        controller.openWorkspaceFiles()
        waitUntil("workspace files listed") {
            controller.modal is AppModal.WorkspaceFiles && controller.workspaceFiles.entries.size == 3
        }
        val entries = controller.workspaceFiles.entries
        assertEquals("src", entries.first().name)
        assertEquals("directory", entries.first().kind)
        val notes = entries.first { it.name == "notes.md" }
        controller.openWorkspaceFile(notes)
        waitUntil("markdown preview ready") {
            (controller.workspaceFilePreview as? WorkspaceFilePreview.Markdown)?.text?.contains("预览测试") == true
        }
        assertTrue(receivedTypes.contains("file-resolve"))
        assertTrue(receivedTypes.contains("file-download-open"))
        assertTrue(receivedTypes.contains("file-download-read"))
        val saved = File(home, "downloaded-notes.md")
        controller.downloadWorkspaceFile(notes, saved)
        waitUntil("file downloaded and saved") { saved.isFile && saved.readText().contains("下载测试") }
        assertEquals(virtualFiles.getValue("notes.md").bytes.size.toLong(), saved.length())
        controller.loadWorkspaceFiles("src")
        waitUntil("subdirectory listed") { controller.workspaceFiles.path == "src" && controller.workspaceFiles.entries.single().name == "Main.kt" }

        // 新建文件夹（工作区文件树）
        val directoriesBefore = synchronized(receivedTypes) { receivedTypes.count { it == "directory-create" } }
        controller.createWorkspaceDirectory("created-dir")
        waitUntil("workspace directory create requested") {
            synchronized(receivedTypes) { receivedTypes.count { it == "directory-create" } } > directoriesBefore
        }

        // HTML 预览识别与外部资源清理
        virtualFiles["page.html"] = VirtualFile(
            "page.html", "text/html",
            ("<html><head><script src=\"https://cdn.example.com/a.js\"></script>" +
                "<link rel=\"stylesheet\" href=\"https://cdn.example.com/a.css\"></head>" +
                "<body><img src=\"https://cdn.example.com/a.png\"><script>window.inlineOk = true;</script></body></html>")
                .toByteArray(Charsets.UTF_8)
        )
        controller.openWorkspaceFile(GatewayDirectoryItem(name = "page.html", path = "page.html", kind = "file", bytes = 10))
        waitUntil("html preview ready") { controller.workspaceFilePreview is WorkspaceFilePreview.Html }
        val htmlPreview = controller.workspaceFilePreview as WorkspaceFilePreview.Html
        val sanitized = DesktopHtmlSanitizer.sanitize(htmlPreview.html)
        assertTrue("cdn.example.com" !in sanitized)
        assertTrue(sanitized.contains("window.inlineOk = true"))
        assertTrue(sanitized.contains("Content-Security-Policy"))

        // PDF 内置渲染（PDFBox）
        val pdfFile = File(home, "sample.pdf")
        org.apache.pdfbox.pdmodel.PDDocument().use { document ->
            val page = org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle(300f, 200f))
            document.addPage(page)
            org.apache.pdfbox.pdmodel.PDPageContentStream(document, page).use { stream ->
                stream.beginText()
                stream.setFont(org.apache.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 14f)
                stream.newLineAtOffset(20f, 100f)
                stream.showText("Hello PDF")
                stream.endText()
            }
            document.save(pdfFile)
        }
        virtualFiles["sample.pdf"] = VirtualFile("sample.pdf", "application/pdf", pdfFile.readBytes())
        controller.openWorkspaceFile(GatewayDirectoryItem(name = "sample.pdf", path = "sample.pdf", kind = "file", bytes = pdfFile.length()))
        waitUntil("pdf preview ready") { controller.workspaceFilePreview is WorkspaceFilePreview.Pdf }
        val pdfPreview = controller.workspaceFilePreview as WorkspaceFilePreview.Pdf
        assertEquals(1, DesktopPdfRenderer.pageCount(pdfPreview.localFile))
        assertNotNull(DesktopPdfRenderer.renderPage(pdfPreview.localFile, 0))

        // 音频文件识别（JavaFX Media）
        virtualFiles["tone.wav"] = VirtualFile("tone.wav", "audio/wav", generateWavBytes())
        controller.openWorkspaceFile(GatewayDirectoryItem(name = "tone.wav", path = "tone.wav", kind = "file", bytes = 44))
        waitUntil("audio preview ready") { controller.workspaceFilePreview is WorkspaceFilePreview.Media }
        assertEquals("audio", (controller.workspaceFilePreview as WorkspaceFilePreview.Media).kind)

        controller.closeWorkspaceFiles()
        assertNull(controller.modal)

        // 插件管理：目录 → 启用/停用 → 详情 → 检查更新 → 更新流程
        controller.openPluginsModal()
        waitUntil("plugin catalog loaded") {
            controller.pluginCatalog != null && !controller.pluginsLoading && controller.modal is AppModal.Plugins
        }
        val catalog = controller.pluginCatalog!!
        assertTrue(catalog.managementAvailable)
        assertEquals(1, catalog.officialBundles.size)
        assertEquals("dsh-plugin-mobile-gateway", catalog.installedBundles.single().name)
        assertEquals(listOf("shell"), catalog.officialItems.single().namespaces)
        val recordedPluginsBefore = synchronized(receivedTypes) { receivedTypes.count { it == "plugin-catalog" } }
        controller.setPluginEnabled("@deepseek-ai/dsh-web-search", true)
        waitUntil("plugin enabled") {
            mockWebSearchEnabled && controller.pluginsLoading == false && controller.pluginPendingName == null &&
                controller.pluginCatalog?.officialBundles?.firstOrNull()?.enabled == true &&
                synchronized(receivedTypes) { receivedTypes.count { it == "plugin-catalog" } } > recordedPluginsBefore
        }
        controller.openPluginDetail("dsh-plugin-mobile-gateway")
        waitUntil("plugin detail loaded") {
            controller.modal is AppModal.PluginDetail && !controller.pluginDetailLoading &&
                controller.pluginDetail?.get("markdown")?.stringValue?.contains("插件说明") == true
        }
        controller.loadPluginVersions("dsh-plugin-mobile-gateway")
        waitUntil("plugin versions loaded") {
            controller.pluginVersions?.get("versions")?.arrayValue?.firstOrNull()?.get("version")?.stringValue == "1.3.0"
        }
        controller.updatePlugin("dsh-plugin-mobile-gateway", "1.3.0")
        waitUntil("plugin update finished") {
            receivedTypes.contains("plugin-update") && !controller.pluginUpdating &&
                controller.pluginPendingName == null && controller.pluginUpdateLogs.any { it.contains("下载中") } &&
                controller.pluginNotice?.contains("重启") == true
        }
        val detailEntry = controller.pluginCatalog!!.plugins.single()
        controller.setPluginEnabled("dsh-plugin-mobile-gateway", false, detailEntry.entryId)
        waitUntil("plugin entry toggled") {
            !mockGatewayEntryEnabled && controller.pluginPendingName == null && !controller.pluginsLoading &&
                controller.pluginCatalog?.plugins?.single()?.enabled == false
        }
        controller.backToPlugins()
        assertTrue(controller.modal is AppModal.Plugins)
        controller.closeModal()

        // 定时任务：目录、创建、暂停/恢复、运行、删除
        controller.openSchedulesModal()
        waitUntil("schedules loaded") {
            controller.modal is AppModal.Schedules && !controller.scheduledTasksLoading && controller.scheduledTasks.size == 2
        }
        val firstTask = controller.scheduledTasks.first()
        assertEquals("task-1", firstTask.id)
        assertEquals("运行中", firstTask.statusLabel)
        assertEquals("每日检查", firstTask.title)
        assertEquals("已暂停", controller.scheduledTasks.last().statusLabel)
        val timingJson = com.clarklevis.dsh.shared.protocol.ScheduleTimingEditor.timingJson(
            com.clarklevis.dsh.shared.protocol.ScheduleTimingDraft(
                frequency = "once", interval = "1", date = "2026-12-20",
                time = "10:30:00", timeZone = "Asia/Shanghai", weekdays = "1", monthDay = "20", advanced = ""
            )
        )
        assertNotNull(timingJson)
        assertNull(controller.createScheduledTask("新任务", "执行新任务", timingJson!!, "new_once", null))
        waitUntil("schedule created") {
            receivedTypes.contains("schedule-create") && !controller.scheduleMutationPending &&
                controller.modal is AppModal.Schedules
        }
        controller.setScheduledTaskActive(firstTask, false)
        waitUntil("schedule paused") {
            receivedTypes.contains("schedule-edit") && !controller.scheduleMutationPending
        }
        controller.runScheduledTask(firstTask)
        waitUntil("schedule run") { receivedTypes.contains("schedule-run") && !controller.scheduleMutationPending }
        controller.deleteScheduledTask(controller.scheduledTasks.last())
        waitUntil("schedule deleted") {
            synchronized(receivedTypes) { receivedTypes.count { it == "schedule-edit" } } >= 2 && !controller.scheduleMutationPending
        }
        assertNull(controller.updateScheduledTask(firstTask, "每日检查（改）", "检查构建产物", null))
        waitUntil("schedule updated") {
            receivedTypes.contains("schedule-edit") && !controller.scheduleMutationPending &&
                controller.scheduledTasksLoading == false
        }
        controller.closeModal()

        // 目录选择器 + 新建文件夹 + 新建工作区
        controller.openNewSessionModal()
        assertTrue(controller.modal is AppModal.NewSession)
        controller.toggleNewSessionWorkspaceBrowser()
        waitUntil("root directory listed") {
            controller.directoryBrowser.path == "/work/whaleness" &&
                controller.directoryBrowser.entries.any { it.name == "projects" }
        }
        controller.browseDirectories("/work/whaleness/projects")
        waitUntil("projects listed") { controller.directoryBrowser.path == "/work/whaleness/projects" && controller.directoryBrowser.entries.any { it.name == "demo" } }
        controller.createDirectoryInBrowser("new-folder")
        waitUntil("directory created and refreshed") {
            controller.directoryBrowser.createdDirectoryPath == "/work/whaleness/projects/new-folder" &&
                !controller.directoryBrowser.creatingDirectory &&
                controller.directoryBrowser.entries.any { it.name == "new-folder" }
        }
        controller.createWorkspaceInBrowser()
        waitUntil("workspace created and selected") {
            val current = controller.modal
            current is AppModal.NewSession && current.workspaceId == "ws-new" && !current.browserOpen &&
                controller.workspaceList.any { it.workspaceId == "ws-new" && it.path == "/work/whaleness/projects" }
        }
        controller.closeModal()

        // 图片附件预处理：超大图缩放并压缩到预算内
        val sourceImage = java.awt.image.BufferedImage(2200, 1100, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val g = sourceImage.createGraphics()
        g.color = java.awt.Color(40, 120, 220)
        g.fillRect(0, 0, sourceImage.width, sourceImage.height)
        g.dispose()
        val imageFile = File(home, "large.png")
        javax.imageio.ImageIO.write(sourceImage, "png", imageFile)
        controller.addPendingImages(listOf(imageFile))
        waitUntil("image preprocessed") { controller.pendingImages.size == 1 }
        val pending = controller.pendingImages.first()
        val processed = Base64.getDecoder().decode(pending.base64)
        assertTrue(processed.size <= 3_500_000)
        val decoded = javax.imageio.ImageIO.read(processed.inputStream())
        assertNotNull(decoded)
        assertTrue(maxOf(decoded.width, decoded.height) <= 1600)
        controller.removePendingImage(0)

        // 消息内 Markdown 图片：解析独占一行的图片语法并经共享 WorkspaceFileStore 解析下载
        val imageBlock = parseMarkdownImageLine("![图示](pic.png)")
        assertEquals("图示", imageBlock?.alt)
        assertEquals("pic.png", imageBlock?.src)
        val inlineBlocks = parseMarkdown("说明文字 ![内联](pic.png) 后续文字")
        assertTrue(inlineBlocks.any { it is MdBlock.Image && it.src == "pic.png" })
        assertTrue(inlineBlocks.any { it is MdBlock.Paragraph && it.text == "说明文字" })
        assertTrue(inlineBlocks.any { it is MdBlock.Paragraph && it.text == "后续文字" })
        controller.requestMarkdownImage("session-1", "pic.png")
        waitUntil("markdown image decoded") { controller.markdownImageFor("session-1", "pic.png") != null }
        assertTrue(receivedTypes.count { it == "file-resolve" } >= 3)

        // Markdown 文件预览中的相对路径图片
        virtualFiles["docs/pic.png"] = VirtualFile("pic.png", "image/png", samplePng)
        controller.openWorkspaceFiles()
        waitUntil("workspace files listed again") { controller.workspaceFiles.entries.size == 3 }
        controller.requestWorkspacePreviewImage("session-1", "docs/notes.md", "pic.png")
        waitUntil("preview markdown image decoded") {
            controller.workspacePreviewImageFor("session-1", "docs/notes.md", "pic.png") != null
        }
        controller.closeWorkspaceFiles()

        // 会话图库入口
        controller.openSessionGallery()
        assertTrue(controller.modal is AppModal.SessionGallery)
        controller.closeModal()

        // 浏览器 HTML 剪贴板图片 data URL 提取
        val htmlFragment = "<img src=\"data:image/png;base64,${Base64.getEncoder().encodeToString(samplePng)}\">"
        val extracted = DesktopImageProcessing.imageBytesFromHtml(htmlFragment)
        assertNotNull(extracted)
        assertTrue(extracted.contentEquals(samplePng))

        // 缓存统计/清理与诊断日志导出
        val cached = File(home, "cache/attachments/sample.bin").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(256))
        }
        assertTrue(controller.cacheUsageBytes() >= 256)
        assertTrue(controller.clearCaches() >= 256)
        assertTrue(!cached.exists())
        val diagnostics = File(home, "diagnostics.txt")
        assertTrue(controller.exportDiagnosticsTo(diagnostics))
        val diagnosticsText = diagnostics.readText()
        assertTrue(diagnosticsText.contains("能力:"))
        assertTrue(diagnosticsText.contains("plugin-updates-v1"))
        assertTrue(diagnosticsText.contains("file-uploads") || diagnosticsText.contains("file-downloads"))
        assertNull(controller.activeTurnElapsedSeconds("session-1"))
    }

    private fun generateWavBytes(): ByteArray {
        val sampleRate = 8000
        val samples = sampleRate / 4
        val dataSize = samples * 2
        val out = java.io.ByteArrayOutputStream()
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

    private fun gatewayDispatcher(): Dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val protocol = request.getHeader("Sec-WebSocket-Protocol").orEmpty()
            val channel = request.getHeader("X-DSH-Channel") ?: "control"
            val pairing = protocol.contains("dsh-pair.")
            if (!pairing && request.getHeader("Authorization") != "Bearer $token") {
                return MockResponse().setResponseCode(401)
            }
            return MockResponse()
                .setHeader("Sec-WebSocket-Protocol", "dsh-mobile-v1")
                .withWebSocketUpgrade(object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        if (pairing) {
                            send(
                                webSocket,
                                buildJsonObject {
                                    put("kind", "paired")
                                    put("gatewayId", gatewayId)
                                    put("token", token)
                                    put("device", buildJsonObject { put("id", "device-1"); put("name", "Test PC") })
                                }
                            )
                        }
                        send(
                            webSocket,
                            buildJsonObject {
                                put("kind", "hello")
                                put("gatewayId", gatewayId)
                                put("gatewayName", "Studio Workstation")
                                put("protocol", 1)
                                put("capabilities", buildJsonArray {
                                    add(JsonPrimitive("split-channels"))
                                    add(JsonPrimitive("message-quotes-v1"))
                                    add(JsonPrimitive("commands"))
                                    add(JsonPrimitive("session-agent-preset"))
                                    add(JsonPrimitive("workspace-changes-v1"))
                                    add(JsonPrimitive("file-upload-v1"))
                                    add(JsonPrimitive("file-downloads"))
                                    add(JsonPrimitive("file-references-v1"))
                                    add(JsonPrimitive("plugin-updates-v1"))
                                    add(JsonPrimitive("schedule-management-v2"))
                                })
                                put("port", 18800)
                                put("clients", 2)
                                put("dshVersion", "1.9.0")
                            }
                        )
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        handleMessage(webSocket, channel, text)
                    }
                })
        }
    }

    private fun handleMessage(webSocket: WebSocket, channel: String, text: String) {
        val json = runCatching { com.clarklevis.dsh.desktop.platform.desktopJson.parseToJsonElement(text) as JsonObject }.getOrNull() ?: return
        val type = json["type"]?.jsonPrimitive?.contentOrNull ?: return
        synchronized(receivedTypes) { receivedTypes.add(type) }
        val sessionId = json["sessionId"]?.jsonPrimitive?.contentOrNull
        if (type == "ping") {
            send(webSocket, buildJsonObject { put("kind", "pong"); put("at", System.currentTimeMillis()) })
            return
        }
        if (channel == "conversation") {
            when (type) {
                "subscribe" -> send(webSocket, buildJsonObject { put("kind", "subscribed"); put("sessionId", sessionId) })
                "history" -> {
                    send(
                        webSocket,
                        buildJsonObject {
                            put("kind", "history")
                            put("sessionId", sessionId)
                            put("historyFormatVersion", 1)
                            put("hasMore", false)
                            put("bytes", 128)
                            put("events", buildJsonArray {
                                if (sessionId != "session-new123") {
                                    add(rawEvent("user/message", 1, 1700000000.0, buildJsonObject {
                                        put("turn", 1)
                                        put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "历史提问") }) })
                                    }))
                                    add(rawEvent("assistant/message", 2, 1700000001.0, buildJsonObject {
                                        put("turn", 1); put("step", 1)
                                        put("message", buildJsonObject {
                                            put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "历史回答") }) })
                                        })
                                    }))
                                    add(rawEvent("turn/end", 3, 1700000002.0, buildJsonObject { put("turn", 1); put("reason", "completed") }))
                                }
                            })
                        }
                    )
                    if (sessionId == "session-1") {
                        send(
                            webSocket,
                            buildJsonObject {
                                put("kind", "session-queue")
                                put("sessionId", "session-1")
                                put("items", buildJsonArray {
                                    add(buildJsonObject {
                                        put("id", "queue-1"); put("placement", "queued")
                                        put("message", buildJsonObject {
                                            put("content", buildJsonArray {
                                                add(buildJsonObject { put("type", "text"); put("text", "排队的消息") })
                                            })
                                        })
                                    })
                                })
                            }
                        )
                    }
                }
                "message" -> {
                    if (sessionId == "session-new123") newSessionHasMessages = true
                    val receipts = (json["files"] as? JsonArray)?.mapNotNull {
                        (it as? JsonObject)?.get("receiptId")?.jsonPrimitive?.contentOrNull
                    }.orEmpty()
                    synchronized(messageReceipts) { messageReceipts.add(receipts) }
                    sendMessageFlow(webSocket, sessionId, json["requestId"]?.jsonPrimitive?.contentOrNull)
                }
            }
            return
        }
        when (type) {
            "workspaces" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "workspaces")
                    put("archivedSessionIds", buildJsonArray { })
                    put("items", buildJsonArray {
                        add(buildJsonObject {
                            put("workspaceId", "ws-1"); put("path", "/work/whaleness"); put("title", "Whaleness 客户端")
                            put("sessionIds", buildJsonArray { add(JsonPrimitive("session-1")) })
                            put("createdAt", "2026-12-01T00:00:00Z"); put("updatedAt", "2026-12-18T00:00:00Z")
                        })
                        add(buildJsonObject {
                            put("workspaceId", "ws-2"); put("path", "/work/infra"); put("title", "Infra 运维")
                            put("sessionIds", buildJsonArray { })
                            put("createdAt", "2026-12-01T00:00:00Z"); put("updatedAt", "2026-12-18T00:00:00Z")
                        })
                        createdWorkspacePath?.let { path ->
                            add(buildJsonObject {
                                put("workspaceId", "ws-new"); put("path", path)
                                put("title", path.substringAfterLast('/').ifBlank { path })
                                put("sessionIds", buildJsonArray { })
                                put("createdAt", "2026-12-18T00:00:00Z"); put("updatedAt", "2026-12-18T00:00:00Z")
                            })
                        }
                    })
                }
            )
            "sessions" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "sessions")
                    put("items", buildJsonArray {
                        add(buildJsonObject {
                            put("sessionId", "session-1")
                            put("updatedAt", 1700000000.0)
                            put("running", false); put("blank", false)
                            put("cwd", "/work/whaleness"); put("agentPreset", "default")
                            put("projections", buildJsonObject { put("values", buildJsonObject { put("title", "集成测试会话") }) })
                        })
                        if (createdNewSession) {
                            add(buildJsonObject {
                                put("sessionId", "session-new123")
                                put("updatedAt", 1700000100.0)
                                put("running", false); put("blank", !newSessionHasMessages)
                                put("cwd", "/work/whaleness"); put("agentPreset", "default")
                                put("projections", buildJsonObject {
                                    put("values", buildJsonObject {
                                        if (newSessionHasMessages) put("title", "新会话测试")
                                    })
                                })
                            })
                        }
                        add(buildJsonObject {
                            put("sessionId", "session-sub1")
                            put("updatedAt", 1700000090.0)
                            put("running", false); put("blank", false)
                            put("origin", "subagent"); put("parentSessionId", "session-1")
                            put("cwd", "/work/whaleness"); put("agentPreset", "default")
                            put("projections", buildJsonObject { put("values", buildJsonObject { put("title", "子代理会话") }) })
                        })
                    })
                }
            )
            "host" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "host"); put("version", "1.0.0"); put("dshVersion", "1.9.0")
                    put("cwd", "/work/whaleness"); put("provider", "deepseek"); put("model", "DeepSeek-V4")
                    put("attachedSessions", 1); put("canOpenPath", false)
                }
            )
            "models" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "models"); put("sessionId", sessionId)
                    put("current", buildJsonObject { put("provider", "deepseek"); put("model", "DeepSeek-V4"); put("reasoningEffort", "high") })
                    put("routable", true)
                    put("groups", buildJsonArray {
                        add(buildJsonObject {
                            put("id", "deepseek"); put("name", "DeepSeek")
                            put("models", buildJsonArray {
                                add(buildJsonObject {
                                    put("id", "DeepSeek-V4"); put("name", "DeepSeek-V4")
                                    put("reasoning", buildJsonObject {
                                        put("efforts", buildJsonArray {
                                            add(buildJsonObject { put("id", "low"); put("name", "Low") })
                                            add(buildJsonObject { put("id", "high"); put("name", "High") })
                                        })
                                        put("defaultEffort", "high")
                                    })
                                })
                                add(buildJsonObject { put("id", "DeepSeek-R1"); put("name", "DeepSeek-R1") })
                            })
                        })
                    })
                }
            )
            "permission-options" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "permission-options"); put("sessionId", sessionId)
                    put("sessionPermissions", buildJsonObject {
                        put("options", buildJsonArray {
                            add(buildJsonObject { put("value", "read-only"); put("name", "只读"); put("description", "只读访问") })
                            add(buildJsonObject { put("value", "workspace-write"); put("name", "工作区可写"); put("description", "允许修改工作区") })
                            add(buildJsonObject { put("value", "danger-full-access"); put("name", "完全访问") })
                        })
                        put("currentValue", "workspace-write")
                        put("preset", "default"); put("sandbox", "workspace-write"); put("approval", "on-request")
                    })
                }
            )
            "permission" -> send(
                webSocket,
                buildJsonObject { put("kind", "permission"); put("sessionId", sessionId); put("set", json["name"]?.jsonPrimitive?.contentOrNull); put("accepted", true) }
            )
            "context-usage" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "context-usage"); put("sessionId", sessionId); put("asOfSeq", 105)
                    put("tokenUsage", buildJsonObject {
                        put("totals", buildJsonObject { put("inputTokens", 18432); put("outputTokens", 2304); put("cacheReadTokens", 11200) })
                    })
                    put("contextPressure", buildJsonObject { put("pressureTokens", 18000); put("projectedTokens", 21600); put("contextWindow", 128000) })
                }
            )
            "session-stats" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "session-stats"); put("sessionId", sessionId); put("asOfSeq", 105)
                    put("sessionStats", buildJsonObject { put("turns", 3); put("steps", 7); put("llmMs", 8200.0); put("toolMs", 2400.0); put("ttftMs", 640.0) })
                    put("tokenUsage", buildJsonObject { put("totals", buildJsonObject { put("inputTokens", 18432); put("outputTokens", 2304) }) })
                    put("contextPressure", buildJsonObject { put("pressureTokens", 18000); put("projectedTokens", 21600); put("contextWindow", 128000) })
                }
            )
            "select-model" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "select-model"); put("sessionId", sessionId)
                    put("selected", buildJsonObject {
                        put("provider", json["provider"]?.jsonPrimitive?.contentOrNull)
                        put("model", json["model"]?.jsonPrimitive?.contentOrNull)
                        put("reasoningEffort", json["reasoningEffort"]?.jsonPrimitive?.contentOrNull)
                    })
                }
            )
            "save-default-model" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "save-default-model")
                    put("saved", buildJsonObject {
                        put("provider", json["provider"]?.jsonPrimitive?.contentOrNull)
                        put("model", json["model"]?.jsonPrimitive?.contentOrNull)
                    })
                }
            )
            "question-answer" -> {
                val rpcId = json["rpcId"]?.jsonPrimitive?.contentOrNull
                send(webSocket, buildJsonObject { put("kind", "question-response"); put("rpcId", rpcId); put("action", "answer"); put("accepted", true) })
                send(webSocket, buildJsonObject { put("kind", "question-resolved"); put("rpcId", rpcId); put("sessionId", sessionId); put("outcome", "answered") })
                sendApprovalRequest(webSocket, sessionId)
            }
            "approval-response" -> {
                val rpcId = json["rpcId"]?.jsonPrimitive?.contentOrNull
                val outcome = json["outcome"]?.jsonPrimitive?.contentOrNull
                send(webSocket, buildJsonObject { put("kind", "approval-response"); put("rpcId", rpcId); put("outcome", outcome); put("accepted", true) })
                send(webSocket, buildJsonObject { put("kind", "approval-resolved"); put("rpcId", rpcId); put("sessionId", sessionId); put("outcome", outcome) })
            }
            "attachment" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "attachment"); put("sessionId", sessionId)
                    put("attachment", buildJsonObject {
                        put("attachmentId", json["attachmentId"]?.jsonPrimitive?.contentOrNull)
                        put("mediaType", "image/png"); put("bytes", samplePng.size)
                        put("width", 1); put("height", 1); put("name", "dot.png")
                    })
                    put("data", Base64.getEncoder().encodeToString(samplePng))
                }
            )
            "session-create" -> {
                createdNewSession = true
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "session-created")
                        put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                        put("sessionId", "session-new123")
                        put("agentPreset", "default")
                    }
                )
            }
            "session-rename" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "session-renamed"); put("sessionId", sessionId)
                    put("title", json["title"]?.jsonPrimitive?.contentOrNull); put("seq", 10)
                }
            )
            "session-pin" -> {
                val pinnedId = json["sessionId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                send(webSocket, buildJsonObject { put("kind", "session-pins"); put("pinnedSessionIds", buildJsonArray { add(JsonPrimitive(pinnedId)) }) })
            }
            "search" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "search"); put("query", json["query"]?.jsonPrimitive?.contentOrNull)
                    put("items", buildJsonArray {
                        add(buildJsonObject { put("sessionId", "session-1"); put("snippet", "命中的正文片段") })
                    })
                    put("hasMore", false)
                }
            )
            "queue-update" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "queue-item-updated")
                    put("sessionId", sessionId)
                    put("itemId", json["itemId"]?.jsonPrimitive?.contentOrNull)
                    put("action", json["action"]?.jsonPrimitive?.contentOrNull)
                    put("accepted", true)
                }
            )
            "commands" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "commands"); put("sessionId", sessionId)
                    put("groups", buildJsonArray {
                        add(buildJsonObject {
                            put("id", "builtin"); put("title", "内置")
                            put("items", buildJsonArray {
                                add(buildJsonObject {
                                    put("id", "compact"); put("name", "compact"); put("description", "压缩上下文")
                                    put("ui", buildJsonObject {
                                        put("kind", "immediate"); put("submitRequest", "command-execute"); put("submitText", "/compact")
                                    })
                                })
                                add(buildJsonObject {
                                    put("id", "review"); put("name", "review"); put("description", "代码审查")
                                    put("ui", buildJsonObject {
                                        put("kind", "input"); put("submitRequest", "command-execute"); put("insertText", "/review ")
                                    })
                                })
                            })
                        })
                    })
                    put("skills", buildJsonArray { })
                }
            )
            "command-execute" -> {
                val line = json["line"]?.jsonPrimitive?.contentOrNull
                synchronized(executedLines) { executedLines.add(line) }
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "command-executed"); put("sessionId", sessionId)
                        put("command", buildJsonObject { put("name", "compact") })
                        put("line", line)
                    }
                )
            }
            "agent-presets" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "agent-presets")
                    put("presets", buildJsonArray {
                        add(buildJsonObject { put("id", "default"); put("name", "Default"); put("description", "标准模式") })
                        add(buildJsonObject { put("id", "researcher"); put("name", "Researcher"); put("description", "研究模式") })
                    })
                    put("authorable", true); put("hasDocument", true); put("modeSelectionEnabled", true)
                }
            )
            "session-agent-preset" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "session-agent-preset"); put("sessionId", sessionId)
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("agentPreset", "default"); put("locked", false)
                }
            )
            "select-agent-preset" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "select-agent-preset"); put("sessionId", sessionId)
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("agentPreset", json["agentPreset"]?.jsonPrimitive?.contentOrNull)
                }
            )
            "file-upload-open" -> {
                val uploadId = "upload-${++uploadSerial}"
                val state = UploadState(
                    sessionId = sessionId ?: "session-1",
                    name = json["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    size = json["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                    sha256 = json["sha256"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
                synchronized(uploads) { uploads[uploadId] = state }
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "file-upload-opened"); put("sessionId", state.sessionId)
                        put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                        put("uploadId", uploadId); put("size", state.size)
                        put("chunkBytes", 4 * 1024 * 1024); put("maxBytes", 512L * 1024 * 1024)
                    }
                )
            }
            "file-upload-chunk" -> {
                val uploadId = json["uploadId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val data = json["data"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val state = synchronized(uploads) { uploads[uploadId] }
                val offset = json["offset"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val bytes = Base64.getDecoder().decode(data).size
                state?.confirmed = offset + bytes
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "file-upload-chunk-accepted"); put("sessionId", state?.sessionId ?: "session-1")
                        put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                        put("uploadId", uploadId); put("nextOffset", offset + bytes)
                    }
                )
            }
            "file-upload-finish" -> {
                val uploadId = json["uploadId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val state = synchronized(uploads) { uploads[uploadId] }
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "file-upload-completed"); put("sessionId", state?.sessionId ?: "session-1")
                        put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                        put("uploadId", uploadId); put("receiptId", "receipt-1")
                        put("sha256", state?.sha256)
                        put("file", buildJsonObject {
                            put("path", state?.name); put("attachmentId", "att-upload-1")
                            put("name", state?.name); put("bytes", state?.size)
                        })
                    }
                )
            }
            "file-upload-cancel" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "file-upload-cancelled"); put("sessionId", sessionId ?: "session-1")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("uploadId", json["uploadId"]?.jsonPrimitive?.contentOrNull)
                }
            )
            "file-list" -> {
                val path = json["path"]?.jsonPrimitive?.contentOrNull ?: "."
                val entries = buildJsonArray {
                    if (path == ".") {
                        add(buildJsonObject {
                            put("name", "src"); put("path", "src"); put("kind", "directory")
                        })
                        add(buildJsonObject {
                            put("name", "notes.md"); put("path", "notes.md"); put("kind", "file")
                            put("bytes", virtualFiles.getValue("notes.md").bytes.size); put("mediaType", "text/markdown")
                        })
                        add(buildJsonObject {
                            put("name", "pic.png"); put("path", "pic.png"); put("kind", "file")
                            put("bytes", virtualFiles.getValue("pic.png").bytes.size); put("mediaType", "image/png")
                        })
                    } else if (path == "src") {
                        add(buildJsonObject {
                            put("name", "Main.kt"); put("path", "src/Main.kt"); put("kind", "file")
                            put("bytes", 128); put("mediaType", "text/x-kotlin")
                        })
                    } else {
                        synchronized(extraDirectories) { extraDirectories[path].orEmpty() }.forEach { name ->
                            add(buildJsonObject {
                                put("name", name); put("path", "$path/$name"); put("kind", "directory")
                            })
                        }
                    }
                }
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "file-list"); put("sessionId", sessionId)
                        put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                        put("path", path)
                        put("entries", entries)
                    }
                )
            }
            "file-resolve" -> {
                val path = json["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val file = virtualFiles[path]
                if (file == null) {
                    send(
                        webSocket,
                        buildJsonObject {
                            put("kind", "error"); put("requestType", "file-resolve")
                            put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                            put("sessionId", sessionId); put("code", "file-not-found"); put("message", "文件不存在")
                        }
                    )
                } else {
                    send(
                        webSocket,
                        buildJsonObject {
                            put("kind", "file-resolved"); put("sessionId", sessionId)
                            put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                            put("path", path); put("name", file.name); put("mediaType", file.mediaType)
                            put("size", file.bytes.size); put("modifiedAt", 1700000000.0)
                        }
                    )
                }
            }
            "file-download-open" -> {
                val path = json["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val file = virtualFiles[path]
                if (file == null) {
                    send(
                        webSocket,
                        buildJsonObject {
                            put("kind", "error"); put("requestType", "file-download-open")
                            put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                            put("sessionId", sessionId); put("code", "file-not-found"); put("message", "文件不存在")
                        }
                    )
                } else {
                    val transferId = "transfer-${++transferSerial}"
                    synchronized(transferFiles) { transferFiles[transferId] = file }
                    send(
                        webSocket,
                        buildJsonObject {
                            put("kind", "file-download-opened"); put("sessionId", sessionId)
                            put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                            put("transferId", transferId); put("path", path); put("name", file.name)
                            put("mediaType", file.mediaType); put("size", file.bytes.size); put("chunkBytes", 16)
                        }
                    )
                }
            }
            "file-download-read" -> {
                val transferId = json["transferId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val file = synchronized(transferFiles) { transferFiles[transferId] }
                if (file == null) {
                    send(
                        webSocket,
                        buildJsonObject {
                            put("kind", "error"); put("requestType", "file-download-read")
                            put("transferId", transferId); put("sessionId", sessionId)
                            put("code", "file-transfer-not-found"); put("message", "传输不存在")
                        }
                    )
                } else {
                    val offset = json["offset"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                    val start = offset.toInt().coerceIn(0, file.bytes.size)
                    val end = (start + 16).coerceAtMost(file.bytes.size)
                    val slice = file.bytes.copyOfRange(start, end)
                    val eof = end >= file.bytes.size
                    send(
                        webSocket,
                        buildJsonObject {
                            put("kind", "file-download-chunk"); put("sessionId", sessionId)
                            put("transferId", transferId); put("offset", offset)
                            put("data", Base64.getEncoder().encodeToString(slice)); put("eof", eof)
                            if (eof) put("sha256", sha256Hex(file.bytes))
                        }
                    )
                }
            }
            "file-download-cancel" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "file-download-cancelled"); put("sessionId", sessionId)
                    put("transferId", json["transferId"]?.jsonPrimitive?.contentOrNull)
                }
            )
            "directories" -> {
                val path = json["path"]?.jsonPrimitive?.contentOrNull ?: "/work/whaleness"
                val home = "/home/pengj"
                val dirs = when (path) {
                    "/work/whaleness" -> listOf("projects", "docs")
                    "/work/whaleness/projects" -> listOf("demo")
                    else -> emptyList()
                }
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "directories")
                        put("path", path)
                        put("home", home)
                        put("crumbs", buildJsonArray {
                            add(buildJsonObject { put("name", "pengj"); put("path", home); put("kind", "directory") })
                            if (path == "/work/whaleness" || path.startsWith("/work/whaleness/")) {
                                add(buildJsonObject { put("name", "whaleness"); put("path", "/work/whaleness"); put("kind", "directory") })
                            }
                            if (path.startsWith("/work/whaleness/projects")) {
                                add(buildJsonObject { put("name", "projects"); put("path", "/work/whaleness/projects"); put("kind", "directory") })
                            }
                        })
                        put("entries", buildJsonArray {
                            dirs.forEach { name ->
                                val childPath = if (path.endsWith("/")) path + name else "$path/$name"
                                add(buildJsonObject {
                                    put("name", name); put("path", childPath); put("kind", "directory")
                                })
                            }
                            synchronized(extraDirectories) { extraDirectories[path].orEmpty() }.forEach { name ->
                                add(buildJsonObject {
                                    put("name", name); put("path", "$path/$name"); put("kind", "directory")
                                })
                            }
                        })
                    }
                )
            }
            "directory-create" -> {
                val parent = json["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = json["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                synchronized(extraDirectories) {
                    extraDirectories.getOrPut(parent) { mutableListOf() }.add(name)
                }
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "directory-create")
                        put("path", if (parent.endsWith("/")) parent + name else "$parent/$name")
                    }
                )
            }
            "workspace-create" -> {
                val path = json["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                createdWorkspacePath = path
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "workspace-create")
                        put("workspace", buildJsonObject {
                            put("workspaceId", "ws-new"); put("path", path)
                            put("title", path.substringAfterLast('/').ifBlank { path })
                            put("sessionIds", buildJsonArray { })
                            put("createdAt", "2026-12-18T00:00:00Z"); put("updatedAt", "2026-12-18T00:00:00Z")
                        })
                    }
                )
            }
            "plugin-catalog" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "plugin-catalog")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("managementAvailable", true); put("settingsWritable", true)
                    put("bundles", buildJsonArray {
                        add(buildJsonObject {
                            put("name", "@deepseek-ai/dsh-web-search"); put("version", "1.0.0")
                            put("enabled", mockWebSearchEnabled)
                            put("optional", true); put("installed", false); put("updatable", false)
                            put("meta", buildJsonObject { put("title", "网页搜索"); put("description", "搜索能力") })
                        })
                        add(buildJsonObject {
                            put("name", "dsh-plugin-mobile-gateway"); put("version", "1.2.3")
                            put("enabled", true); put("installed", true); put("optional", false); put("updatable", true)
                            put("meta", buildJsonObject { put("title", "移动/桌面网关"); put("description", "远程连接插件") })
                            put("rows", buildJsonArray {
                                add(buildJsonObject {
                                    put("rowId", "row-1"); put("entryId", "entry-1"); put("moduleName", "gateway")
                                    put("meta", buildJsonObject { put("title", "网关组件"); put("description", "提供网关通道") })
                                })
                            })
                        })
                    })
                    put("plugins", buildJsonArray {
                        add(buildJsonObject {
                            put("entryId", "entry-1")
                            put("enabled", mockGatewayEntryEnabled)
                            put("fiberPhase", if (mockGatewayEntryEnabled) "active" else "pending")
                            put("meta", buildJsonObject { put("title", "网关组件"); put("description", "提供网关通道") })
                        })
                    })
                    put("officialItems", buildJsonArray {
                        add(buildJsonObject {
                            put("id", "shell"); put("namespaces", buildJsonArray { add(JsonPrimitive("shell")) })
                        })
                    })
                }
            )
            "plugin-detail" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "plugin-detail")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("result", buildJsonObject {
                        put("markdown", "# 插件说明\n\n- 网关能力\n- 更新流程\n")
                    })
                }
            )
            "plugin-versions" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "plugin-versions")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("result", buildJsonObject {
                        put("status", "listed"); put("registry", "npm")
                        put("versions", buildJsonArray {
                            add(buildJsonObject {
                                put("version", "1.3.0"); put("selectable", true); put("compatible", true)
                            })
                        })
                    })
                }
            )
            "plugin-bundle-set-enabled" -> {
                val name = json["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val enabled = json["enabled"]?.jsonPrimitive?.contentOrNull?.toBoolean()
                if (name == "@deepseek-ai/dsh-web-search") mockWebSearchEnabled = enabled == true
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "plugin-bundle-set-enabled")
                        put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                        put("result", buildJsonObject { put("application", "applied") })
                    }
                )
            }
            "plugin-entry-set-enabled" -> {
                val entryId = json["entryId"]?.jsonPrimitive?.contentOrNull
                val enabled = json["enabled"]?.jsonPrimitive?.contentOrNull?.toBoolean()
                if (entryId == "entry-1") mockGatewayEntryEnabled = enabled == true
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "plugin-entry-set-enabled")
                        put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                        put("result", buildJsonObject { put("application", "applied") })
                    }
                )
            }
            "plugin-update" -> {
                val requestId = json["requestId"]?.jsonPrimitive?.contentOrNull
                send(webSocket, buildJsonObject { put("kind", "plugin-update-state"); put("requestId", requestId); put("step", "downloading") })
                send(webSocket, buildJsonObject { put("kind", "plugin-install-log"); put("requestId", requestId); put("text", "下载中\n校验中") })
                send(
                    webSocket,
                    buildJsonObject {
                        put("kind", "plugin-update-result"); put("requestId", requestId)
                        put("result", buildJsonObject {
                            put("result", buildJsonObject { put("application", "restart-required") })
                        })
                    }
                )
            }
            "schedule-list" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "schedule-list")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("total", 2)
                    put("items", buildJsonArray {
                        add(buildJsonObject {
                            put("id", "task-1"); put("title", "每日检查"); put("prompt", "检查构建")
                            put("kind", "daily"); put("status", "active")
                            put("scheduledAt", "2026-12-19T09:00:00+08:00")
                            put("updatedAt", "2026-12-18T00:00:00Z")
                            put("timing", buildJsonObject {
                                put("kind", "daily")
                                put("daily", buildJsonObject { put("time", "09:00:00"); put("time_zone", "Asia/Shanghai") })
                            })
                            put("target", buildJsonObject { put("kind", "new_once") })
                        })
                        add(buildJsonObject {
                            put("id", "task-2"); put("title", "周报"); put("prompt", "生成周报")
                            put("kind", "weekly"); put("status", "paused")
                            put("scheduledAt", "2026-12-21T18:00:00+08:00")
                            put("updatedAt", "2026-12-18T00:00:00Z")
                            put("timing", buildJsonObject {
                                put("kind", "weekly")
                                put("weekly", buildJsonObject {
                                    put("time", "18:00:00"); put("time_zone", "Asia/Shanghai")
                                    put("weekdays", buildJsonArray { add(JsonPrimitive(1.0)) })
                                })
                            })
                            put("target", buildJsonObject { put("kind", "new_once") })
                        })
                    })
                }
            )
            "schedule-create" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "schedule-create")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                }
            )
            "schedule-edit" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "schedule-edit")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                }
            )
            "schedule-run" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "schedule-run")
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                }
            )
            "workspace-changes-summary" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "workspace-changes-summary"); put("sessionId", sessionId)
                    put("seq", json["seq"]?.jsonPrimitive?.contentOrNull?.toIntOrNull())
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("turn", 1)
                    put("summary", buildJsonObject {
                        put("turn", 1); put("total", 1); put("added", 3); put("deleted", 1)
                        put("files", buildJsonArray {
                            add(buildJsonObject {
                                put("path", "src/App.kt"); put("display", "src/App.kt")
                                put("added", 3); put("deleted", 1); put("binary", false); put("oversized", false)
                            })
                        })
                    })
                }
            )
            "workspace-changes-diff" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "workspace-changes-diff"); put("sessionId", sessionId)
                    put("seq", json["seq"]?.jsonPrimitive?.contentOrNull?.toIntOrNull())
                    put("requestId", json["requestId"]?.jsonPrimitive?.contentOrNull)
                    put("index", json["index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull())
                    put("diff", buildJsonObject {
                        put("kind", "text"); put("path", "src/App.kt"); put("display", "src/App.kt")
                        put("before", true); put("after", true); put("coarse", false)
                        put("hunks", buildJsonArray {
                            add(buildJsonObject {
                                put("oldStart", 1); put("oldLines", 1); put("newStart", 1); put("newLines", 2)
                                put("lines", buildJsonArray {
                                    add(JsonPrimitive("-old line"))
                                    add(JsonPrimitive("+new line"))
                                    add(JsonPrimitive("+extra line"))
                                })
                            })
                        })
                    })
                }
            )
            "session-archive" -> send(
                webSocket,
                buildJsonObject {
                    put("kind", "session-archived"); put("sessionId", sessionId)
                    put("archivedSessionIds", buildJsonArray { add(JsonPrimitive(sessionId.orEmpty())) })
                }
            )
        }
    }

    private fun sendMessageFlow(webSocket: WebSocket, sessionId: String?, requestId: String?) {
        val sid = sessionId ?: return
        send(
            webSocket,
            buildJsonObject {
                put("kind", "sent")
                put("sessionId", sid)
                put("agentPreset", "default")
                if (requestId != null) put("requestId", requestId)
            }
        )
        send(webSocket, eventFrame(sid, 100, buildJsonObject { put("type", "user/message"); put("source", "user"); put("text", "测试消息") }))
        send(webSocket, eventFrame(sid, 101, buildJsonObject { put("type", "turn/start"); put("turn", 1) }))
        send(webSocket, eventFrame(sid, 102, buildJsonObject { put("type", "assistant/chunk"); put("turn", 1); put("step", 1); put("chunkType", "text-delta"); put("text", "你好，") }))
        send(webSocket, eventFrame(sid, 103, buildJsonObject { put("type", "assistant/chunk"); put("turn", 1); put("step", 1); put("chunkType", "text-delta"); put("text", "世界") }))
        send(webSocket, eventFrame(sid, 104, buildJsonObject { put("type", "assistant/message"); put("turn", 1); put("step", 1); put("text", "你好，世界") }))
        send(webSocket, eventFrame(sid, 105, buildJsonObject { put("type", "turn/end"); put("turn", 1); put("reason", "completed") }))
        send(webSocket, eventFrame(sid, 106, buildJsonObject { put("type", "workspace/changes"); put("turn", 1) }))
        send(
            webSocket,
            buildJsonObject {
                put("kind", "question-requested"); put("rpcId", "rpc-q1"); put("sessionId", sid); put("replay", false)
                put("questions", buildJsonArray {
                    add(buildJsonObject {
                        put("id", "q1"); put("header", "下一步"); put("question", "是否继续？"); put("multiSelect", true)
                        put("options", buildJsonArray {
                            add(buildJsonObject { put("label", "选项 A"); put("description", "描述 A") })
                            add(buildJsonObject { put("label", "选项 B") })
                        })
                    })
                })
            }
        )
    }

    private fun sendApprovalRequest(webSocket: WebSocket, sessionId: String?) {
        send(
            webSocket,
            buildJsonObject {
                put("kind", "approval-requested"); put("rpcId", "rpc-a1"); put("sessionId", sessionId)
                put("approvalId", "approval-1"); put("toolName", "run_command"); put("callId", "call-1")
                put("reason", "run command")
                put("displayReason", buildJsonObject { put("zh-CN", "执行命令需要确认"); put("en", "Run command requires confirmation") })
                put("replay", false)
            }
        )
    }

    private fun rawEvent(type: String, seq: Int, time: Double, data: JsonObject): JsonObject = buildJsonObject {
        put("type", type); put("seq", seq); put("time", time); put("data", data)
    }

    private fun eventFrame(sessionId: String, seq: Int, event: JsonObject): JsonObject = buildJsonObject {
        put("kind", "event"); put("sessionId", sessionId); put("seq", seq); put("time", 1700000010.0 + seq / 100.0); put("event", event)
    }

    private fun send(webSocket: WebSocket, frame: JsonObject) {
        webSocket.send(frame.toString())
    }

    private fun waitUntil(label: String, timeoutMs: Long = 15_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (runCatching(condition).getOrDefault(false)) return
            Thread.sleep(80)
        }
        throw AssertionError("等待超时：$label（connection=${controller.gatewayState.connection}, error=${controller.gatewayState.lastError}, items=${controller.conversationUi.items.size}, pairError=${controller.pairError}, profiles=${controller.profiles.size}, hasToken=${controller.profiles.firstOrNull()?.hasToken}, toasts=${controller.toasts.map { it.text }}, requests=${server.requestCount}, received=$receivedTypes, composer=${controller.composerText}, selected=${controller.selectedSessionId}, sessions=${controller.sessionListState.sessions.map { it.id + "=" + it.title + "/conv=" + it.hasConversation }}, archived=${controller.sessionListState.archivedSessionIds}）")
    }
}
