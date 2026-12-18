package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.ConversationUi
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.util.formatNumber
import com.clarklevis.dsh.desktop.util.hostVersionText
import com.clarklevis.dsh.desktop.util.methodLabel
import com.clarklevis.dsh.desktop.util.readClipboardText
import com.clarklevis.dsh.desktop.util.relativeTime
import com.clarklevis.dsh.shared.domain.SessionSummary
import com.clarklevis.dsh.shared.gateway.GatewayConnectionState
import com.clarklevis.dsh.shared.protocol.GatewayWorkspace
import kotlinx.coroutines.flow.collectLatest

@Composable
fun PairInput(
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    placeholder: String = "粘贴配对内容（以 eyJ... 开头的 Base64URL 字符串）"
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier.fillMaxWidth().clip(shape).background(palette.surfaceHover)
            .border(1.dp, palette.border, shape).padding(13.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = palette.subtle, fontSize = 12.sp, fontFamily = MonoFont, lineHeight = 19.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(color = palette.text, fontSize = 12.sp, fontFamily = MonoFont, lineHeight = 19.sp),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth().heightIn(min = 86.dp, max = 200.dp)
        )
    }
}

@Composable
fun OnboardingScreen(controller: DesktopAppController, palette: AppPalette) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 880.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(62.dp).clip(RoundedCornerShape(20.dp)).background(palette.accentSoft)
                        .border(1.dp, palette.borderStrong, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    ResourceImage("brand/app-icon.png", Modifier.size(40.dp))
                }
                Text("WHALENESS FOR DESKTOP", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text("探索未至之境", color = palette.text, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                Text(
                    "基于 KMP 共享核心的 DeepSeek Harness 桌面客户端。通过 Mobile Gateway 连接你桌面上的 Harness，继续实时会话、回答 Agent 提问并审批工具调用。",
                    color = palette.muted,
                    fontSize = 15.sp,
                    lineHeight = 25.sp,
                    modifier = Modifier.widthIn(max = 680.dp)
                )
            }
            GlassSurface(Modifier.fillMaxWidth(), palette, raised = true, contentPadding = PaddingValues(22.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("添加并连接主机", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "在桌面端 DeepSeek Harness 的 WebUI 中打开移动端配对，复制二维码对应的配对内容，然后粘贴到下方。",
                            color = palette.muted,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        StepRow("1", "在桌面端安装并启用 dsh-plugin-mobile-gateway（0.13.0 或更高版本）。", palette)
                        StepRow("2", "打开 WebUI 的移动端配对页面，复制配对内容 / 配对码（Base64URL 文本）。", palette)
                        StepRow("3", "粘贴到下方并配对。长期设备凭据会通过 Windows DPAPI 加密保存在本机，后续自动连接。", palette)
                    }
                    PairInput(controller.pairDraft, { controller.updatePairDraft(it) }, palette)
                    controller.pairError?.let { error ->
                        Text(error, color = palette.danger, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DeskButton(
                            text = "配对并连接",
                            onClick = { controller.submitPair(controller.pairDraft) },
                            palette = palette,
                            kind = DeskButtonKind.PRIMARY,
                            icon = DeskIcon.LINK,
                            enabled = !controller.pairingBusy
                        )
                        DeskButton(
                            text = "从剪贴板粘贴",
                            onClick = {
                                val text = readClipboardText()
                                if (text.isNullOrBlank()) controller.toast("剪贴板为空", "info")
                                else controller.updatePairDraft(text.trim())
                            },
                            palette = palette,
                            kind = DeskButtonKind.GHOST,
                            icon = DeskIcon.PASTE
                        )
                        DeskButton(
                            text = "设置",
                            onClick = { controller.openSettingsModal() },
                            palette = palette,
                            kind = DeskButtonKind.GHOST,
                            icon = DeskIcon.SETTINGS
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                DeskIconView(DeskIcon.INFO, palette.subtle, size = 14.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "配对内容只包含一次性配对码和网关地址，不包含 Provider API Key。当前协议为 dsh-mobile-v1，要求网关 0.13.0+。",
                    color = palette.subtle,
                    fontSize = 11.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun StepRow(number: String, text: String, palette: AppPalette) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(palette.accentSoft)
                .border(1.dp, palette.accent.copy(alpha = 0.24f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(11.dp))
        Text(text, color = palette.muted, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun WelcomeScreen(controller: DesktopAppController, palette: AppPalette) {
    val connected = controller.isConnected
    val state = controller.gatewayState
    val profile = controller.activeProfile
    val host = controller.hostSnapshot
    val hostTitle = profile?.profile?.displayName ?: "DeepSeek Harness"
    val subText = when {
        connected -> "已连接 $hostTitle" + (hostVersionText(host).takeIf { it != "—" }?.let { " · DeepSeek Harness $it" } ?: "")
        state.connection == GatewayConnectionState.CONNECTING || state.connection == GatewayConnectionState.AUTHENTICATING -> "正在连接网关，请稍候…"
        profile != null && !profile.hasToken -> "这台主机缺少设备凭据，请在主机管理中重新配对。"
        else -> "连接你的 DeepSeek Harness 主机，随时继续会话。"
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 880.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DeskIconView(DeskIcon.LINK, palette.accent, size = 13.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("DEEPSEEK HARNESS · DESKTOP", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    }
                    Text("探索未至之境", color = palette.text, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                    Text(subText, color = palette.muted, fontSize = 14.sp, lineHeight = 21.sp)
                }
                Spacer(Modifier.width(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (connected) {
                        DeskButton(
                            text = "新建会话",
                            onClick = { controller.openNewSessionModal() },
                            palette = palette,
                            kind = DeskButtonKind.PRIMARY,
                            icon = DeskIcon.PLUS
                        )
                    } else {
                        DeskButton(
                            text = "连接主机",
                            onClick = {
                                val active = controller.activeProfile
                                if (active != null) controller.connectProfile(active.profile.localId) else controller.openHostsModal()
                            },
                            palette = palette,
                            kind = DeskButtonKind.PRIMARY,
                            icon = DeskIcon.REFRESH,
                            enabled = !controller.pairingBusy
                        )
                    }
                    DeskButton("主机管理", { controller.openHostsModal() }, palette, kind = DeskButtonKind.SECONDARY, icon = DeskIcon.HOSTS)
                    DeskButton("设置", { controller.openSettingsModal() }, palette, kind = DeskButtonKind.GHOST, icon = DeskIcon.SETTINGS)
                }
            }

            if (connected) {
                GlassSurface(Modifier.fillMaxWidth(), palette, raised = true, contentPadding = PaddingValues(16.dp)) {
                    val stats = listOf(
                        "主机" to hostTitle,
                        "DSH 版本" to hostVersionText(host),
                        "默认模型" to (host?.model ?: "—"),
                        "连接方式" to (methodLabel(state.endpoint).ifBlank { "—" }),
                        "端点" to (state.endpoint ?: "—"),
                        "客户端 / 端口" to "${state.clientCount ?: "—"} / ${state.serverPort ?: "—"}"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        stats.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { (label, value) ->
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(label, color = palette.subtle, fontSize = 10.5.sp)
                                        Text(value, color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (state.connection == GatewayConnectionState.CONNECTING || state.connection == GatewayConnectionState.AUTHENTICATING) {
                GlassSurface(Modifier.fillMaxWidth(), palette, raised = true, contentPadding = PaddingValues(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                if (state.connection == GatewayConnectionState.AUTHENTICATING) "正在认证设备凭据…" else "正在连接网关…",
                                color = palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            state.endpoint?.let { Text(it, color = palette.subtle, fontSize = 11.sp, fontFamily = MonoFont) }
                        }
                    }
                }
            } else if (state.connection == GatewayConnectionState.FAILED) {
                GlassSurface(
                    Modifier.fillMaxWidth(),
                    palette,
                    raised = true,
                    borderColor = palette.warning.copy(alpha = 0.3f),
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(palette.warning.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                DeskIconView(DeskIcon.WARN, palette.warning, size = 18.dp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("无法连接到网关", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    failureText(state.lastError),
                                    color = palette.muted,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp
                                )
                                state.endpoint?.let { Text(it, color = palette.subtle, fontSize = 11.sp, fontFamily = MonoFont) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            DeskButton("立即重试", { controller.reconnectActive() }, palette, kind = DeskButtonKind.SECONDARY, icon = DeskIcon.REFRESH)
                            DeskButton("重新配对 / 添加主机", { controller.openHostsModal() }, palette, kind = DeskButtonKind.GHOST, icon = DeskIcon.PASTE)
                        }
                    }
                }
            } else {
                GlassSurface(Modifier.fillMaxWidth(), palette, raised = true, contentPadding = PaddingValues(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(palette.warning.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                DeskIconView(DeskIcon.WARN, palette.warning, size = 18.dp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(if (profile != null) "主机尚未连接" else "还没有主机", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    when {
                                        profile == null -> "请先在主机管理中粘贴配对内容添加主机。"
                                        !profile.hasToken -> "这台主机缺少设备凭据，请在主机管理中重新配对。"
                                        else -> "点击「连接主机」通过 ${profile.profile.endpoints.firstOrNull().orEmpty()} 建立连接。"
                                    },
                                    color = palette.muted,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            DeskButton("打开主机管理", { controller.openHostsModal() }, palette, kind = DeskButtonKind.SECONDARY, icon = DeskIcon.HOSTS)
                        }
                    }
                }
            }

            if (connected) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("工作区", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (controller.workspacesLoaded) "${controller.workspaceList.size} 个工作区" else "加载中…",
                        color = palette.subtle,
                        fontSize = 11.sp
                    )
                }
                when {
                    !controller.workspacesLoaded -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("正在加载工作区…", color = palette.subtle, fontSize = 12.sp)
                    }
                    controller.workspaceList.isEmpty() -> GlassSurface(Modifier.fillMaxWidth(), palette, raised = true, contentPadding = PaddingValues(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("尚未获取到工作区", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("仍可新建会话并直接发送消息。", color = palette.subtle, fontSize = 11.sp)
                            }
                            DeskButton("新建会话", { controller.openNewSessionModal() }, palette, kind = DeskButtonKind.PRIMARY, icon = DeskIcon.PLUS)
                        }
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        controller.workspaceList.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { workspace ->
                                    WorkspaceCard(workspace, controller, palette, Modifier.weight(1f))
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("最近会话", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                val recent = controller.visibleSessions.sortedWith(
                    compareByDescending<SessionSummary> { controller.isPinned(it.id) }
                        .thenByDescending { it.lastActivityEpochSeconds }
                ).take(6)
                if (recent.isEmpty()) {
                    GlassSurface(Modifier.fillMaxWidth(), palette, raised = true, contentPadding = PaddingValues(16.dp)) {
                        Text("还没有会话，点击「新建会话」开始与 Agent 对话。", color = palette.muted, fontSize = 12.sp)
                    }
                } else {
                    GlassSurface(Modifier.fillMaxWidth(), palette, raised = true) {
                        Column {
                            recent.forEachIndexed { index, session ->
                                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                                Row(
                                    Modifier.fillMaxWidth().clickable { controller.selectSession(session.id) }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusDot(if (session.isRunning) palette.success else palette.subtle, size = 7.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        session.title,
                                        color = palette.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(relativeTime(session.lastActivityEpochSeconds), color = palette.subtle, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceCard(workspace: GatewayWorkspace, controller: DesktopAppController, palette: AppPalette, modifier: Modifier = Modifier) {
    val count = workspace.sessionIds.count { it !in controller.sessionListState.archivedSessionIds }
    GlassSurface(modifier, palette, raised = true, contentPadding = PaddingValues(15.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskIconView(DeskIcon.FOLDER, palette.accent, size = 15.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    workspace.title.ifBlank { workspace.path.ifBlank { "工作区" } },
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                workspace.path,
                color = palette.subtle,
                fontSize = 10.5.sp,
                fontFamily = MonoFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$count 个会话", color = palette.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                DeskButton(
                    text = "新建会话",
                    onClick = { controller.openNewSessionModal(workspace.workspaceId) },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    icon = DeskIcon.PLUS,
                    height = 28.dp
                )
            }
        }
    }
}

private fun failureText(code: String?): String = when (code) {
    "authentication-required" -> "鉴权失败：设备凭据无效或已过期，请重新配对。"
    "gateway-unavailable" -> "移动网关暂未开启（HTTP 503），开启网关后会自动重连。"
    "gateway-disabled" -> "移动网关已关闭（WS 4004），重新开启后会自动重连。"
    "gateway-identity-mismatch", "gateway-identity-invalid" -> "网关身份校验失败，请重新配对。"
    "pair-token-missing" -> "配对未返回长期设备凭据，请重新生成二维码。"
    "credential-access-failed" -> "无法读写本机设备凭据。"
    "websocket-failure", "transport-failed" -> "WebSocket 连接失败，请检查网关是否启动、地址是否可达。"
    "recovery-timeout" -> "重连超时，请检查网络后重试。"
    "connection-timeout" -> "连接网关超时，请检查网络。"
    "network-lost" -> "网络不可用。"
    else -> "连接失败：${code ?: "未知错误"}"
}

@Composable
fun ChatScreen(controller: DesktopAppController, palette: AppPalette) {
    val sessionId = controller.selectedSessionId ?: return
    Column(Modifier.fillMaxSize()) {
        ChatHeader(controller, palette, sessionId)
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    MessagesArea(controller, palette, sessionId)
                }
                PendingCards(controller, palette)
                QueuedMessages(controller, palette)
                SlashCommandPanel(controller, palette)
                Composer(controller, palette)
            }
            InfoDrawer(controller, palette)
        }
    }
}

@Composable
private fun ChatHeader(
    controller: DesktopAppController,
    palette: AppPalette,
    sessionId: String
) {
    val session = controller.sessionListState.sessions.firstOrNull { it.id == sessionId }
    val workspace = session?.let { controller.workspaceForSession(it) }
    val subParts = buildList {
        workspace?.let { add(it.title.ifBlank { it.path }) }
        if (session?.origin == "subagent") add("子代理")
        add(sessionId)
    }
    val running by remember { derivedStateOf { controller.conversationUi.running } }
    Row(
        Modifier.fillMaxWidth().height(58.dp).padding(start = 20.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusDot(if (running) palette.success else palette.subtle, size = 9.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                session?.title ?: controller.sessionTitle(sessionId),
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subParts.joinToString(" · "),
                color = palette.subtle,
                fontSize = 10.5.sp,
                fontFamily = MonoFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val pinned = controller.isPinned(sessionId)
        val changes = controller.workspaceChanges
        HeaderButton("文件", DeskIcon.FOLDER, palette, active = controller.modal is com.clarklevis.dsh.desktop.AppModal.WorkspaceFiles, onClick = { controller.openWorkspaceFiles() })
        if (controller.sessionGalleryImages(sessionId).isNotEmpty()) {
            HeaderButton("图库", DeskIcon.IMAGE, palette, active = controller.modal is com.clarklevis.dsh.desktop.AppModal.SessionGallery || controller.modal is com.clarklevis.dsh.desktop.AppModal.Gallery, onClick = { controller.openSessionGallery() })
        }
        if (changes.visible) {
            HeaderButton("改动 ${changes.summary?.total ?: 0}", DeskIcon.FOLDER, palette, onClick = { controller.openWorkspaceChanges() })
        }
        HeaderButton(if (pinned) "取消置顶" else "置顶", DeskIcon.PIN, palette, active = pinned, onClick = { controller.togglePinned(sessionId) })
        HeaderButton("轨迹", DeskIcon.LIST, palette, onClick = { controller.openTrajectory() })
        HeaderButton("重命名", DeskIcon.EDIT, palette, onClick = { controller.openRenameSession() })
        HeaderButton("归档", DeskIcon.ARCHIVE, palette, onClick = { controller.archiveSession(sessionId) })
        HeaderButton("信息", DeskIcon.INFO, palette, active = controller.infoOpen, onClick = { controller.toggleInfoDrawer() })
    }
}

@Composable
private fun HeaderButton(
    text: String,
    icon: DeskIcon,
    palette: AppPalette,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier.clip(shape).background(if (active) palette.accentSoft else Color.Transparent)
            .border(1.dp, if (active) palette.accent.copy(alpha = 0.28f) else Color.Transparent, shape)
            .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DeskIconView(icon, palette.muted, size = 14.dp)
        Spacer(Modifier.width(5.dp))
        Text(text, color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MessagesArea(
    controller: DesktopAppController,
    palette: AppPalette,
    sessionId: String
) {
    val conv = controller.conversationUi
    val listState = rememberLazyListState()
    var stickToBottom by remember(sessionId) { mutableStateOf(true) }
    LaunchedEffect(listState, sessionId) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collectLatest { (index, offset) ->
            if (listState.isScrollInProgress) stickToBottom = index == 0 && offset < 90
        }
    }
    val reversed = remember(conv.items) { conv.items.asReversed() }
    val last = conv.items.lastOrNull()
    LaunchedEffect(sessionId, conv.items.size, last?.text?.length, conv.loading, conv.error, conv.hasMore) {
        if (stickToBottom && reversed.isNotEmpty() &&
            (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0)
        ) {
            listState.scrollToItem(0)
        }
    }
    if (conv.items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                conv.loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("正在加载历史记录…", color = palette.subtle, fontSize = 12.sp)
                }
                conv.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DeskIconView(DeskIcon.WARN, palette.warning, size = 26.dp)
                    Text("加载历史失败", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(conv.error, color = palette.muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 360.dp))
                    DeskButton("重试", { controller.retryHistory() }, palette, kind = DeskButtonKind.SECONDARY, icon = DeskIcon.REFRESH)
                }
                else -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(palette.accentSoft)
                            .border(1.dp, palette.accent.copy(alpha = 0.24f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        ResourceImage("brand/app-icon.png", Modifier.size(32.dp))
                    }
                    Text("开始新的对话", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "在下方描述你想让 Agent 完成的任务，支持 Markdown 回复、实时流式输出、工具调用审批与提问。",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 340.dp)
                    )
                }
            }
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom)
        ) {
            items(reversed, key = { item -> item.id + "|" + item.kind.name }) { item ->
                MessageItem(item, sessionId, controller, palette, controller.settings)
            }
            if (conv.hasMore || conv.loadingOlder) {
                item(key = "load-older") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        if (conv.loadingOlder) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("正在加载更早的消息…", color = palette.subtle, fontSize = 11.sp)
                            }
                        } else {
                            DeskButton(
                                text = "加载更早的消息",
                                onClick = { controller.loadOlderHistory() },
                                palette = palette,
                                kind = DeskButtonKind.GHOST,
                                height = 32.dp
                            )
                        }
                    }
                }
            }
        }
    }
}
