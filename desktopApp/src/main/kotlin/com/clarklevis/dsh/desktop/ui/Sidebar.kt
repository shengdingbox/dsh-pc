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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.util.methodLabel
import com.clarklevis.dsh.desktop.util.relativeTime
import com.clarklevis.dsh.shared.domain.SessionSummary
import com.clarklevis.dsh.shared.gateway.GatewayConnectionState
import com.clarklevis.dsh.shared.protocol.GatewayWorkspace

private data class SessionGroup(val id: String, val title: String, val path: String, val sessions: List<SessionSummary>)

@Composable
fun Sidebar(controller: DesktopAppController, palette: AppPalette, modifier: Modifier = Modifier) {
    GlassSurface(modifier = modifier.width(300.dp).fillMaxHeight(), palette = palette) {
        Column(Modifier.fillMaxHeight()) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HostSwitcher(controller, palette)
                NewSessionButton(controller, palette)
                DeskTextField(
                    value = controller.searchQuery,
                    onValueChange = { controller.updateSearchQuery(it) },
                    placeholder = "搜索会话（支持服务端全文）",
                    palette = palette,
                    fontSize = 12,
                    modifier = Modifier.fillMaxWidth(),
                    leading = { DeskIconView(DeskIcon.SEARCH, palette.subtle, size = 14.dp) }
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                SessionList(controller, palette)
            }
            SidebarFooter(controller, palette)
        }
    }
}

@Composable
private fun HostSwitcher(controller: DesktopAppController, palette: AppPalette) {
    val profile = controller.activeProfile
    val state = controller.gatewayState
    val dotColor = when (state.connection) {
        GatewayConnectionState.CONNECTED -> palette.success
        GatewayConnectionState.CONNECTING, GatewayConnectionState.AUTHENTICATING -> palette.warning
        GatewayConnectionState.FAILED -> palette.danger
        else -> palette.subtle
    }
    val name = profile?.profile?.displayName ?: "添加主机"
    val subtitle = when {
        profile == null -> "粘贴配对内容连接 DeepSeek Harness"
        state.connection == GatewayConnectionState.CONNECTED -> "已连接 · ${methodLabel(state.endpoint)}"
        state.connection == GatewayConnectionState.CONNECTING || state.connection == GatewayConnectionState.AUTHENTICATING -> "正在连接…"
        state.connection == GatewayConnectionState.FAILED -> "连接失败"
        !profile.hasToken -> "缺少凭据，请重新配对"
        else -> "点击连接主机"
    }
    val shape = RoundedCornerShape(13.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(palette.surfaceHover).border(1.dp, palette.border, shape)
            .clickable { controller.openHostsModal() }.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(palette.accentSoft)
                .border(1.dp, palette.border, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (profile != null) ResourceImage("brand/app-icon.png", Modifier.size(22.dp))
            else DeskIconView(DeskIcon.PLUS, palette.accent, size = 16.dp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(dotColor, size = 7.dp)
                Spacer(Modifier.width(6.dp))
                Text(name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(subtitle, color = palette.subtle, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DeskIconView(DeskIcon.CHEVRON_DOWN, palette.subtle, size = 14.dp)
    }
}

@Composable
private fun NewSessionButton(controller: DesktopAppController, palette: AppPalette) {
    val enabled = controller.isConnected
    val shape = RoundedCornerShape(13.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(palette.accent.copy(alpha = 0.26f), palette.accentStrong.copy(alpha = 0.16f))
                ),
                shape
            )
            .border(1.dp, palette.accent.copy(alpha = 0.34f), shape)
            .clickable(enabled = enabled) { controller.openNewSessionModal() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            DeskIconView(DeskIcon.PLUS, if (enabled) palette.text else palette.subtle, size = 15.dp)
            Spacer(Modifier.width(7.dp))
            Text("新建会话", color = if (enabled) palette.text else palette.subtle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SessionList(controller: DesktopAppController, palette: AppPalette) {
    val query = controller.searchQuery.trim().lowercase()
    val remoteIds = controller.remoteSearchResults.map { it.sessionId }.toSet()
    val filtered = if (query.isEmpty()) {
        controller.visibleSessions
    } else {
        val matched = controller.sessionListState.sessions.filter { session ->
            session.isVisibleInHistory && session.id !in controller.sessionListState.archivedSessionIds &&
                (session.id in remoteIds || session.title.lowercase().contains(query) ||
                    session.id.lowercase().contains(query) || (session.cwd?.lowercase()?.contains(query) == true))
        }
        sortSessions(matched, controller)
    }
    if (controller.profiles.isEmpty()) {
        EmptyHint("还没有主机\n在右侧粘贴配对内容即可开始", palette)
        return
    }
    if (!controller.isConnected && filtered.isEmpty()) {
        val hint = when (controller.gatewayState.connection) {
            GatewayConnectionState.CONNECTING, GatewayConnectionState.AUTHENTICATING -> "正在连接网关…"
            GatewayConnectionState.FAILED -> "连接失败，请在主机管理中重试或重新配对"
            else -> "连接网关后显示会话列表"
        }
        EmptyHint(hint, palette)
        return
    }
    if (filtered.isEmpty()) {
        EmptyHint(if (query.isNotEmpty()) "没有匹配的会话" else "还没有会话\n点击「新建会话」开始", palette)
        return
    }
    val groups = if (query.isNotEmpty()) {
        listOf(SessionGroup("__search__", "搜索结果", "", filtered))
    } else {
        buildGroups(controller.workspaceList, filtered, controller.pinnedSessionIds.toSet())
    }
    val pendingCounts = (controller.questions.pendingRequests.map { it.sessionId } + controller.approvals.pendingRequests.map { it.sessionId })
        .groupingBy { it }.eachCount()
    LazyColumn(
        Modifier.fillMaxHeight().fillMaxWidth(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        groups.forEach { group ->
            item(key = "group-${group.id}") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DeskIconView(if (group.id == "__search__") DeskIcon.SEARCH else DeskIcon.FOLDER, palette.subtle, size = 12.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        group.title,
                        color = palette.subtle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${group.sessions.size}", color = palette.subtle, fontSize = 10.5.sp)
                }
            }
            items(group.sessions.size, key = { index -> group.sessions[index].id }) { index ->
                val session = group.sessions[index]
                SessionRow(
                    session = session,
                    active = controller.selectedSessionId == session.id,
                    pendingCount = pendingCounts[session.id] ?: 0,
                    pinned = controller.isPinned(session.id),
                    snippet = if (query.isNotEmpty()) controller.searchSnippet(session.id) else null,
                    palette = palette,
                    onClick = { controller.selectSession(session.id) }
                )
            }
        }
    }
}

private fun sortSessions(sessions: List<SessionSummary>, controller: DesktopAppController): List<SessionSummary> {
    val pinned = controller.pinnedSessionIds.toSet()
    return sessions.sortedWith(
        compareByDescending<SessionSummary> { it.id in pinned }.thenByDescending { it.lastActivityEpochSeconds }
    )
}

private fun buildGroups(
    workspaces: List<GatewayWorkspace>,
    sessions: List<SessionSummary>,
    pinned: Set<String>
): List<SessionGroup> {
    val groups = mutableListOf<SessionGroup>()
    val assigned = mutableSetOf<String>()
    fun order(list: List<SessionSummary>) = list.sortedWith(
        compareByDescending<SessionSummary> { it.id in pinned }.thenByDescending { it.lastActivityEpochSeconds }
    )
    for (workspace in workspaces) {
        val inWorkspace = sessions.filter { session ->
            workspace.sessionIds.contains(session.id) || (session.cwd != null && workspace.path == session.cwd)
        }
        inWorkspace.forEach { assigned.add(it.id) }
        if (inWorkspace.isNotEmpty()) {
            groups.add(
                SessionGroup(
                    id = workspace.workspaceId,
                    title = workspace.title.ifBlank { workspace.path.ifBlank { "工作区" } },
                    path = workspace.path,
                    sessions = order(inWorkspace)
                )
            )
        }
    }
    val rest = sessions.filterNot { it.id in assigned }
    if (rest.isNotEmpty()) {
        groups.add(SessionGroup("__ungrouped__", "未分组", "", order(rest)))
    }
    return groups
}

@Composable
private fun SessionRow(
    session: SessionSummary,
    active: Boolean,
    pendingCount: Int,
    pinned: Boolean,
    snippet: String?,
    palette: AppPalette,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (active) palette.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, if (active) palette.accent.copy(alpha = 0.28f) else androidx.compose.ui.graphics.Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    session.title,
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (session.isRunning) {
                    Spacer(Modifier.width(6.dp))
                    StatusDot(palette.success, size = 7.dp)
                }
                if (pendingCount > 0) {
                    Spacer(Modifier.width(5.dp))
                    Box(
                        Modifier.size(16.dp).clip(RoundedCornerShape(99.dp)).background(palette.warning),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (pendingCount > 1) "$pendingCount" else "!", color = androidx.compose.ui.graphics.Color(0xFF2E1B00), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (session.origin == "subagent") {
                    Spacer(Modifier.width(5.dp))
                    Tag("子代理", palette, palette.surfaceHover, palette.subtle)
                }
                if (pinned) {
                    Spacer(Modifier.width(5.dp))
                    DeskIconView(DeskIcon.PIN, palette.accent, size = 11.dp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (snippet.isNullOrBlank()) {
                    Text(
                        session.id,
                        color = palette.subtle,
                        fontSize = 9.5.sp,
                        fontFamily = MonoFont,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        snippet.replace('\n', ' '),
                        color = palette.muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(relativeTime(session.lastActivityEpochSeconds), color = palette.subtle, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String, palette: AppPalette) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp), contentAlignment = Alignment.TopCenter) {
        Text(text, color = palette.subtle, fontSize = 12.sp, lineHeight = 19.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun SidebarFooter(controller: DesktopAppController, palette: AppPalette) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val state = controller.gatewayState
                when (state.connection) {
                    GatewayConnectionState.CONNECTED -> {
                        Text("已连接 · ${methodLabel(state.endpoint)}", color = palette.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        val detail = buildString {
                            append("协议 v${state.protocolVersion ?: 1}")
                            state.clientCount?.let { append(" · $it 个客户端") }
                        }
                        Text(detail, color = palette.subtle, fontSize = 10.5.sp)
                    }
                    GatewayConnectionState.CONNECTING, GatewayConnectionState.AUTHENTICATING -> {
                        Text("正在连接 · ${state.endpoint.orEmpty()}", color = palette.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    GatewayConnectionState.FAILED -> {
                        Text("连接失败 · ${state.lastError ?: "未知错误"}", color = palette.danger, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    else -> {
                        val profile = controller.activeProfile
                        Text(
                            when {
                                profile == null -> "未连接"
                                profile.hasToken -> "已保存凭据，点击主机连接"
                                else -> "缺少设备凭据，请重新配对"
                            },
                            color = palette.subtle,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeskButton(
                    text = "设置",
                    onClick = { controller.openSettingsModal() },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    icon = DeskIcon.SETTINGS,
                    height = 34.dp,
                    modifier = Modifier.weight(1f)
                )
                DeskButton(
                    text = "主机",
                    onClick = { controller.openHostsModal() },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    icon = DeskIcon.HOSTS,
                    height = 34.dp,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeskButton(
                    text = "插件",
                    onClick = { controller.openPluginsModal() },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    icon = DeskIcon.LIST,
                    height = 34.dp,
                    modifier = Modifier.weight(1f)
                )
                DeskButton(
                    text = "定时任务",
                    onClick = { controller.openSchedulesModal() },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    icon = DeskIcon.CLOCK,
                    height = 34.dp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
