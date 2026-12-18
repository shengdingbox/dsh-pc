package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.AppModal
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.ProfileUi
import com.clarklevis.dsh.desktop.platform.DesktopProfile
import com.clarklevis.dsh.desktop.util.formatBytes
import com.clarklevis.dsh.desktop.util.formatDuration
import com.clarklevis.dsh.desktop.util.formatNumber
import com.clarklevis.dsh.desktop.util.methodLabel
import com.clarklevis.dsh.desktop.util.pickSaveFile
import com.clarklevis.dsh.desktop.util.readClipboardText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.clarklevis.dsh.shared.gateway.GatewayConnectionState
import com.clarklevis.dsh.shared.projection.TrajectoryNode
import com.clarklevis.dsh.shared.projection.TrajectoryNodeKind

@Composable
fun DialogCard(
    palette: AppPalette,
    width: Dp,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .width(width)
            .heightIn(max = 720.dp)
            .clip(shape)
            .background(palette.surfaceRaised)
            .border(1.dp, palette.borderStrong, shape)
            .verticalScroll(rememberScrollState())
    ) {
        content()
    }
}

@Composable
fun DialogHeader(title: String, onClose: () -> Unit, palette: AppPalette) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        DeskIconButton(DeskIcon.CLOSE, palette, onClick = onClose, size = 30.dp, iconSize = 15.dp)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
}

@Composable
fun HostsDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.Hosts) {
    DialogCard(palette, 760.dp) {
        DialogHeader("主机管理", { controller.closeModal() }, palette)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (controller.profiles.isEmpty()) {
                Text("还没有主机，在下方粘贴配对内容添加第一台主机。", color = palette.subtle, fontSize = 12.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    controller.profiles.forEach { profile -> HostRow(profile, controller, palette) }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("添加主机 / 重新配对", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    "在桌面端 WebUI 的移动端配对页面复制配对内容（Base64URL），粘贴到这里完成配对。重新配对同一网关会更新地址并刷新设备凭据。",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 19.sp
                )
            }
            PairInput(controller.pairDraft, { controller.updatePairDraft(it) }, palette)
            val error = controller.pairError ?: modal.error.takeIf { it.isNotBlank() }
            if (error != null) Text(error, color = palette.danger, fontSize = 12.sp, lineHeight = 18.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DeskButton("关闭", { controller.closeModal() }, palette, kind = DeskButtonKind.GHOST)
            }
        }
    }
}

@Composable
private fun HostRow(profile: ProfileUi, controller: DesktopAppController, palette: AppPalette) {
    val p = profile.profile
    val state = controller.gatewayState
    val activeId = controller.activeProfileId
    val isCurrent = activeId == p.localId
    val activeConnection = activeId == p.localId &&
        state.connection in setOf(GatewayConnectionState.CONNECTED, GatewayConnectionState.CONNECTING, GatewayConnectionState.AUTHENTICATING)
    val dotColor: Color
    val statusText: String
    if (activeId == p.localId) {
        when (state.connection) {
            GatewayConnectionState.CONNECTED -> {
                dotColor = palette.success
                statusText = "已连接"
            }
            GatewayConnectionState.CONNECTING, GatewayConnectionState.AUTHENTICATING -> {
                dotColor = palette.warning
                statusText = "正在连接…"
            }
            GatewayConnectionState.FAILED -> {
                dotColor = palette.danger
                statusText = "连接失败"
            }
            else -> {
                dotColor = palette.subtle
                statusText = if (profile.hasToken) "已保存凭据" else "缺少凭据，请重新配对"
            }
        }
    } else if (!profile.hasToken) {
        dotColor = palette.danger
        statusText = "缺少凭据，请重新配对"
    } else {
        dotColor = palette.subtle
        statusText = "已保存凭据"
    }
    val shape = RoundedCornerShape(13.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (isCurrent) palette.accentSoft else palette.surfaceHover)
            .border(1.dp, if (isCurrent) palette.accent.copy(alpha = 0.34f) else palette.border, shape)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(palette.accentSoft)
                    .border(1.dp, palette.border, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                ResourceImage("brand/app-icon.png", Modifier.size(22.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(dotColor, size = 7.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(p.displayName, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    p.preferredEndpoint ?: p.endpoints.firstOrNull().orEmpty(),
                    color = palette.subtle,
                    fontSize = 10.sp,
                    fontFamily = MonoFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("$statusText · ${p.endpoints.size} 个地址", color = palette.subtle, fontSize = 10.5.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (p.endpoints.size > 1) {
                EndpointDropdown(p, controller, palette)
            }
            Spacer(Modifier.weight(1f))
            if (activeConnection) {
                DeskButton("断开", { controller.disconnectActive() }, palette, kind = DeskButtonKind.GHOST, height = 28.dp)
            } else {
                DeskButton(
                    text = "连接",
                    onClick = { controller.connectProfile(p.localId) },
                    palette = palette,
                    kind = DeskButtonKind.SECONDARY,
                    height = 28.dp,
                    enabled = profile.hasToken
                )
            }
            DeskButton("改名", { controller.openRenameProfile(p.localId) }, palette, kind = DeskButtonKind.GHOST, height = 28.dp)
            DeskIconButton(
                DeskIcon.TRASH,
                palette,
                onClick = { controller.removeProfile(p.localId) },
                tint = palette.danger,
                size = 28.dp,
                iconSize = 14.dp
            )
        }
    }
}

@Composable
private fun EndpointDropdown(profile: DesktopProfile, controller: DesktopAppController, palette: AppPalette) {
    var expanded by remember { mutableStateOf(false) }
    val current = profile.preferredEndpoint ?: profile.endpoints.firstOrNull().orEmpty()
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(palette.surfaceHover)
                .border(1.dp, palette.border, RoundedCornerShape(8.dp)).clickable { expanded = true }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${methodLabel(current)} · ${current.removePrefix("wss://").removePrefix("ws://").substringBefore("/")}",
                color = palette.muted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 170.dp)
            )
            Spacer(Modifier.width(4.dp))
            DeskIconView(DeskIcon.CHEVRON_DOWN, palette.subtle, size = 11.dp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.width(320.dp).background(palette.surfaceRaised)) {
            profile.endpoints.forEach { endpoint ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(methodLabel(endpoint), color = if (endpoint == current) palette.accent else palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(endpoint, color = palette.subtle, fontSize = 10.sp, fontFamily = MonoFont)
                        }
                    },
                    onClick = {
                        expanded = false
                        controller.setPreferredEndpoint(profile.localId, endpoint)
                    }
                )
            }
        }
    }
}

@Composable
fun NewSessionDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.NewSession) {
    DialogCard(palette, 540.dp) {
        DialogHeader("新建会话", { controller.closeModal() }, palette)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (modal.browserOpen) "新建工作区 · 选择目录" else "选择工作区",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (modal.browserOpen) "在 DeepSeek Harness 主机上浏览目录，可新建文件夹并在此目录注册为工作区。"
                    else "会话将归属于所选工作区，Agent 默认在该工作区目录下工作。",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 19.sp
                )
            }
            if (modal.browserOpen) {
                WorkspaceDirectoryBrowser(controller, palette)
                if (modal.error.isNotBlank()) Text(modal.error, color = palette.danger, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    DeskButton("返回工作区列表", { controller.toggleNewSessionWorkspaceBrowser() }, palette, kind = DeskButtonKind.GHOST)
                    Spacer(Modifier.width(9.dp))
                    DeskButton(
                        text = if (controller.directoryBrowser.creatingWorkspace) "正在创建工作区…" else "在此目录新建工作区",
                        onClick = { controller.createWorkspaceInBrowser() },
                        palette = palette,
                        kind = DeskButtonKind.PRIMARY,
                        icon = if (controller.directoryBrowser.creatingWorkspace) null else DeskIcon.PLUS,
                        enabled = !controller.directoryBrowser.creatingWorkspace &&
                            !controller.directoryBrowser.creatingDirectory &&
                            !controller.directoryBrowser.loading &&
                            !(controller.directoryBrowser.path ?: controller.directoryBrowser.home).isNullOrBlank()
                    )
                }
            } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (controller.workspaceList.isEmpty()) {
                    Text("网关尚未返回工作区列表，可直接不指定工作区创建。", color = palette.subtle, fontSize = 12.sp)
                }
                controller.workspaceList.forEach { workspace ->
                    WorkspacePickRow(
                        title = workspace.title.ifBlank { workspace.path.ifBlank { workspace.workspaceId } },
                        path = workspace.path,
                        selected = modal.workspaceId == workspace.workspaceId,
                        palette = palette,
                        onClick = { controller.selectNewSessionWorkspace(workspace.workspaceId) }
                    )
                }
                WorkspacePickRow(
                    title = "不指定工作区",
                    path = "使用网关默认配置创建会话",
                    selected = modal.workspaceId.isNullOrBlank() || controller.workspaceList.none { it.workspaceId == modal.workspaceId },
                    palette = palette,
                    onClick = { controller.selectNewSessionWorkspace(null) }
                )
                Row(Modifier.fillMaxWidth()) {
                    DeskButton(
                        "新建工作区…",
                        { controller.toggleNewSessionWorkspaceBrowser() },
                        palette,
                        kind = DeskButtonKind.SECONDARY,
                        height = 32.dp,
                        icon = DeskIcon.PLUS
                    )
                }
            }
            if (modal.error.isNotBlank()) Text(modal.error, color = palette.danger, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DeskButton("取消", { controller.closeModal() }, palette, kind = DeskButtonKind.GHOST, enabled = !modal.creating)
                Spacer(Modifier.width(9.dp))
                DeskButton(
                    text = if (modal.creating) "正在创建…" else "创建会话",
                    onClick = { controller.confirmNewSession() },
                    palette = palette,
                    kind = DeskButtonKind.PRIMARY,
                    icon = if (modal.creating) null else DeskIcon.PLUS,
                    enabled = !modal.creating
                )
            }
            }
        }
    }
}

@Composable
private fun WorkspacePickRow(title: String, path: String, selected: Boolean, palette: AppPalette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) palette.accentSoft else palette.surfaceHover)
            .border(1.dp, if (selected) palette.accent.copy(alpha = 0.45f) else palette.border, shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(16.dp).clip(CircleShape)
                .background(if (selected) palette.accent else Color.Transparent)
                .border(1.5.dp, if (selected) palette.accent else palette.borderStrong, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(path, color = palette.subtle, fontSize = 10.5.sp, fontFamily = MonoFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RenameDialog(
    title: String,
    initial: String,
    error: String?,
    placeholder: String,
    palette: AppPalette,
    onCancel: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(title, initial) { mutableStateOf(initial) }
    DialogCard(palette, 460.dp) {
        DialogHeader(title, onCancel, palette)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DeskTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = placeholder,
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
                onPreviewKey = { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                        onConfirm(value)
                        true
                    } else false
                }
            )
            if (!error.isNullOrBlank()) Text(error, color = palette.danger, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DeskButton("取消", onCancel, palette, kind = DeskButtonKind.GHOST)
                Spacer(Modifier.width(9.dp))
                DeskButton("保存", { onConfirm(value) }, palette, kind = DeskButtonKind.PRIMARY, icon = DeskIcon.CHECK)
            }
        }
    }
}

@Composable
fun SettingsDialog(controller: DesktopAppController, palette: AppPalette) {
    val settings = controller.settings
    DialogCard(palette, 680.dp) {
        DialogHeader("设置", { controller.closeModal() }, palette)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SettingsGroup("外观", palette) {
                SettingsRow("主题", "深色、浅色或跟随 Windows 系统外观", palette) {
                    SegmentControl(
                        options = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"),
                        selected = settings.theme,
                        palette = palette,
                        onSelect = { value -> controller.updateSettings { it.copy(theme = value) } }
                    )
                }
                var fontValue by remember(settings.fontSize) { mutableStateOf(settings.fontSize) }
                SettingsRow("应用字号", "调整界面与对话文字大小", palette) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(
                            value = fontValue.toFloat(),
                            onValueChange = { fontValue = it.toInt() },
                            onValueChangeFinished = { controller.updateSettings { it.copy(fontSize = fontValue) } },
                            valueRange = 85f..140f,
                            steps = 0,
                            modifier = Modifier.width(180.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accent,
                                inactiveTrackColor = palette.border
                            )
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("$fontValue%", color = palette.muted, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                    }
                }
            }
            SettingsGroup("通知", palette) {
                SettingsRow("桌面通知", "窗口未聚焦时通知回复完成、Agent 提问和工具审批", palette) {
                    DeskSwitch(settings.notifications, { checked -> controller.updateSettings { it.copy(notifications = checked) } }, palette)
                }
            }
            SettingsGroup("对话", palette) {
                SettingsRow("显示思考过程", "在对话中展示模型的推理内容折叠块", palette) {
                    DeskSwitch(settings.showReasoning, { checked -> controller.updateSettings { it.copy(showReasoning = checked) } }, palette)
                }
                SettingsRow("显示上下文消息", "展示内部工具上下文和延迟回答上下文", palette) {
                    DeskSwitch(settings.showContext, { checked -> controller.updateSettings { it.copy(showContext = checked) } }, palette)
                }
                SettingsRow("默认发送模式", "排队：等当前回合结束后处理；插话：立即影响当前回合", palette) {
                    SegmentControl(
                        options = listOf("queue" to "排队", "steer" to "插话"),
                        selected = settings.sendMode,
                        palette = palette,
                        onSelect = { value -> controller.updateSettings { it.copy(sendMode = value) } }
                    )
                }
            }
            SettingsGroup("存储与诊断", palette) {
                val ioScope = rememberCoroutineScope()
                var cacheBytes by remember { mutableStateOf<Long?>(null) }
                var cacheRefresh by remember { mutableStateOf(0) }
                LaunchedEffect(cacheRefresh) {
                    cacheBytes = withContext(Dispatchers.IO) { controller.cacheUsageBytes() }
                }
                SettingsRow("缓存占用", "附件缓存、文件预览缓存与上传草稿占用的磁盘空间", palette) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            cacheBytes?.let { formatBytes(it) } ?: "计算中…",
                            color = palette.muted,
                            fontSize = 11.5.sp,
                            fontFamily = MonoFont
                        )
                        DeskButton(
                            "刷新",
                            { cacheRefresh += 1 },
                            palette,
                            kind = DeskButtonKind.GHOST,
                            height = 28.dp,
                            icon = DeskIcon.REFRESH
                        )
                        DeskButton(
                            "清理缓存",
                            {
                                ioScope.launch {
                                    val freed = withContext(Dispatchers.IO) { controller.clearCaches() }
                                    cacheBytes = withContext(Dispatchers.IO) { controller.cacheUsageBytes() }
                                    controller.toast("已清理 ${formatBytes(freed)} 缓存", "success")
                                }
                            },
                            palette,
                            kind = DeskButtonKind.SECONDARY,
                            height = 28.dp,
                            icon = DeskIcon.TRASH
                        )
                    }
                }
                SettingsRow("诊断日志", "导出连接状态、能力列表、当前设置与最近事件日志（不包含设备 token）", palette) {
                    DeskButton(
                        "导出日志",
                        {
                            val file = pickSaveFile("whaleness-diagnostics.txt")
                            if (file != null) {
                                val ok = controller.exportDiagnosticsTo(file)
                                controller.toast(if (ok) "诊断日志已导出" else "导出失败", if (ok) "success" else "error")
                            }
                        },
                        palette,
                        kind = DeskButtonKind.SECONDARY,
                        height = 28.dp
                    )
                }
            }
            SettingsGroup("关于", palette) {
                SettingsRow("Whaleness Desktop", "DeepSeek Harness 第三方 Windows 桌面客户端（KMP 共享核心 + Compose Desktop）· 协议 dsh-mobile-v1 · 最低网关 0.13.0", palette) {
                    Tag("v1.0.0", palette, palette.accentSoft, palette.accent)
                }
                SettingsRow("KMP 共享模块", "依赖 :shared（commonMain 协议/网关/Reducer/Projection），桌面端仅提供 WebSocket、存储、通知与 Compose UI", palette) {
                    Tag("shared", palette, palette.successSoft, palette.success)
                }
                SettingsRow("数据与隐私", "Provider API Key 由 Harness Host 管理，本客户端不保存；主机配置位于用户目录，设备 token / device id 使用 Windows DPAPI 加密。", palette) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(palette.success))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DeskButton("完成", { controller.closeModal() }, palette, kind = DeskButtonKind.PRIMARY)
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, palette: AppPalette, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionLabel(title.uppercase(), palette, Modifier.padding(start = 2.dp, bottom = 4.dp))
        content()
    }
}

@Composable
private fun SettingsRow(label: String, description: String, palette: AppPalette, control: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = palette.subtle, fontSize = 11.sp, lineHeight = 17.sp)
        }
        control()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
}

@Composable
fun SegmentControl(options: List<Pair<String, String>>, selected: String, palette: AppPalette, onSelect: (String) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(11.dp)).background(palette.surfaceHover)
            .border(1.dp, palette.border, RoundedCornerShape(11.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) palette.accent else Color.Transparent)
                    .clickable { onSelect(value) }.padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(label, color = if (active) palette.onAccent else palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun TrajectoryDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.Trajectory) {
    val nodes = remember(modal.sessionId, controller.conversationUi.version) {
        controller.trajectoryNodes(modal.sessionId)
    }
    DialogCard(palette, 840.dp) {
        DialogHeader("Agent 轨迹 · ${controller.sessionTitle(modal.sessionId)}", { controller.closeModal() }, palette)
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (nodes.isEmpty()) {
                Text("当前会话还没有可展示的轨迹事件。", color = palette.subtle, fontSize = 12.sp)
            } else {
                nodes.forEach { node -> TrajectoryNodeCard(node, palette) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DeskButton("关闭", { controller.closeModal() }, palette, kind = DeskButtonKind.GHOST)
            }
        }
    }
}

@Composable
private fun TrajectoryNodeCard(node: TrajectoryNode, palette: AppPalette) {
    val kindLabel = when (node.kind) {
        TrajectoryNodeKind.INPUT -> "输入"
        TrajectoryNodeKind.CONTEXT -> "上下文"
        TrajectoryNodeKind.REQUEST -> "请求"
        TrajectoryNodeKind.ASSISTANT -> "助手"
        TrajectoryNodeKind.TOOL -> "工具"
        TrajectoryNodeKind.SUBTOOL -> "子工具"
    }
    val accent = when (node.kind) {
        TrajectoryNodeKind.INPUT -> palette.accent
        TrajectoryNodeKind.CONTEXT -> palette.subtle
        TrajectoryNodeKind.REQUEST -> palette.warning
        TrajectoryNodeKind.ASSISTANT -> palette.accent
        TrajectoryNodeKind.TOOL -> palette.success
        TrajectoryNodeKind.SUBTOOL -> palette.muted
    }
    val duration = (node.endEpochSeconds - node.startEpochSeconds).coerceAtLeast(0.0)
    val snippet = remember(node.id) {
        node.records.mapNotNull { record ->
            val event = record.event
            event.text ?: event.reasoning ?: event.preview ?: event.output ?: event.error
        }.joinToString(" ") { it.replace('\n', ' ') }.take(320)
    }
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        palette = palette,
        raised = true,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tag(kindLabel, palette, accent.copy(alpha = 0.16f), accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    node.title,
                    color = palette.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (duration > 0.05) {
                    Text(formatDuration(duration * 1000), color = palette.subtle, fontSize = 10.sp)
                }
            }
            if (node.subtitle.isNotBlank()) {
                Text(
                    node.subtitle,
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            node.request?.let { request ->
                val modelText = listOfNotNull(request.provider, request.model).filter { it.isNotBlank() }.joinToString(" · ")
                val usage = request.usage
                Text(
                    buildString {
                        if (modelText.isNotBlank()) append(modelText).append(" · ")
                        append("输入 ").append(formatNumber(usage.totalInput))
                        append(" / 输出 ").append(formatNumber(usage.output))
                        if (usage.reasoning > 0) append(" / 思考 ").append(formatNumber(usage.reasoning))
                        append(" · 工具调用 ").append(request.toolCalls)
                    },
                    color = palette.subtle,
                    fontSize = 10.5.sp
                )
            }
            node.tool?.let { tool ->
                Text(
                    "工具层级：${tool.hierarchy}",
                    color = palette.subtle,
                    fontSize = 10.5.sp,
                    fontFamily = MonoFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (snippet.isNotBlank()) {
                SelectionContainer {
                    Text(
                        snippet,
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun WorkspaceChangesDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.WorkspaceChanges) {
    val snapshot = controller.workspaceChanges
    DialogCard(palette, 900.dp) {
        DialogHeader("工作区改动", { controller.closeWorkspaceChanges() }, palette)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val summary = snapshot.summary
            when {
                snapshot.loading && summary == null -> Text("正在加载改动摘要…", color = palette.subtle, fontSize = 12.sp)
                snapshot.error != null && summary == null -> {
                    Text("加载工作区改动失败：${snapshot.error}", color = palette.danger, fontSize = 12.sp)
                    DeskButton("重试", { controller.retryWorkspaceChanges() }, palette, kind = DeskButtonKind.SECONDARY, height = 32.dp)
                }
                summary == null || summary.files.isEmpty() -> Text("当前会话没有可评审的工作区改动。", color = palette.subtle, fontSize = 12.sp)
                snapshot.selectedIndex != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeskButton("← 文件列表", { controller.closeWorkspaceDiff() }, palette, kind = DeskButtonKind.GHOST, height = 30.dp)
                        val file = snapshot.selectedIndex?.let { summary.files.getOrNull(it) }
                        Text(
                            file?.display ?: file?.path ?: "改动详情",
                            color = palette.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = MonoFont,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val diff = snapshot.diff
                        if (diff != null) {
                            Tag("+${file?.added ?: 0}", palette, palette.successSoft, palette.success)
                            Tag("-${file?.deleted ?: 0}", palette, palette.dangerSoft, palette.danger)
                        }
                    }
                    when {
                        snapshot.diffLoading -> Text("正在加载 diff…", color = palette.subtle, fontSize = 12.sp)
                        snapshot.diffError != null -> Text("diff 加载失败：${snapshot.diffError}", color = palette.danger, fontSize = 12.sp)
                        snapshot.rows.isEmpty() -> Text("该文件没有可展示的文本 diff（可能是二进制或过大文件）。", color = palette.subtle, fontSize = 12.sp)
                        else -> {
                            val shape = RoundedCornerShape(12.dp)
                            Column(
                                Modifier.fillMaxWidth().clip(shape).background(palette.codeBg)
                                    .border(1.dp, palette.border, shape)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                snapshot.rows.forEach { row ->
                                    val bg = when (row.kind) {
                                        "added" -> palette.successSoft
                                        "deleted" -> palette.dangerSoft
                                        "hunk" -> palette.accentSoft
                                        else -> androidx.compose.ui.graphics.Color.Transparent
                                    }
                                    val fg = when (row.kind) {
                                        "added" -> palette.success
                                        "deleted" -> palette.danger
                                        "hunk" -> palette.accent
                                        "annotation" -> palette.subtle
                                        else -> palette.muted
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().background(bg).padding(vertical = 1.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            row.oldLine?.toString() ?: "",
                                            color = palette.subtle,
                                            fontSize = 10.sp,
                                            fontFamily = MonoFont,
                                            modifier = Modifier.width(36.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            row.newLine?.toString() ?: "",
                                            color = palette.subtle,
                                            fontSize = 10.sp,
                                            fontFamily = MonoFont,
                                            modifier = Modifier.width(36.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        SelectionContainer(Modifier.weight(1f)) {
                                            Text(
                                                row.text,
                                                color = fg,
                                                fontSize = 11.sp,
                                                lineHeight = 17.sp,
                                                fontFamily = MonoFont,
                                                softWrap = false,
                                                modifier = Modifier.horizontalScroll(rememberScrollState())
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("第 ${summary.turn} 轮 · 共 ${summary.total} 个文件", color = palette.muted, fontSize = 12.sp)
                        Tag("+${summary.added}", palette, palette.successSoft, palette.success)
                        Tag("-${summary.deleted}", palette, palette.dangerSoft, palette.danger)
                        Spacer(Modifier.weight(1f))
                        DeskButton("刷新", { controller.retryWorkspaceChanges() }, palette, kind = DeskButtonKind.GHOST, height = 28.dp)
                    }
                    if (snapshot.error != null) {
                        Text("刷新失败：${snapshot.error}", color = palette.danger, fontSize = 11.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        summary.files.forEachIndexed { index, file ->
                            val shape = RoundedCornerShape(10.dp)
                            Row(
                                Modifier.fillMaxWidth().clip(shape).background(palette.surfaceHover)
                                    .border(1.dp, palette.border, shape)
                                    .clickable { controller.selectWorkspaceChange(index) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DeskIconView(DeskIcon.FOLDER, palette.accent, size = 13.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    file.display.ifBlank { file.path },
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    fontFamily = MonoFont,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (file.binary) Tag("二进制", palette, palette.surfaceHover, palette.subtle)
                                if (file.oversized) Tag("过大", palette, palette.surfaceHover, palette.subtle)
                                Spacer(Modifier.width(6.dp))
                                Text("+${file.added}", color = palette.success, fontSize = 11.sp, fontFamily = MonoFont)
                                Spacer(Modifier.width(6.dp))
                                Text("-${file.deleted}", color = palette.danger, fontSize = 11.sp, fontFamily = MonoFont)
                                Spacer(Modifier.width(6.dp))
                                Text("›", color = palette.subtle, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DeskButton("关闭", { controller.closeWorkspaceChanges() }, palette, kind = DeskButtonKind.GHOST)
            }
        }
    }
}

@Composable
fun ImagePreviewDialog(bitmap: androidx.compose.ui.graphics.ImageBitmap) {
    Image(
        bitmap = bitmap,
        contentDescription = "图片预览",
        contentScale = ContentScale.Fit,
        modifier = Modifier.widthIn(max = 1000.dp).heightIn(max = 740.dp).padding(10.dp)
    )
}
