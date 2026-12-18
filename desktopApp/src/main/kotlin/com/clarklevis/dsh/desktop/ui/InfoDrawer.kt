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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.util.formatDuration
import com.clarklevis.dsh.desktop.util.formatNumber
import com.clarklevis.dsh.shared.facade.SharedSessionAgentPresetSnapshot

@Composable
fun InfoDrawer(controller: DesktopAppController, palette: AppPalette, modifier: Modifier = Modifier) {
    if (!controller.infoOpen) return
    val info = controller.info
    val sessionId = controller.selectedSessionId ?: return
    val session = controller.sessionListState.sessions.firstOrNull { it.id == sessionId }
    val workspace = session?.let { controller.workspaceForSession(it) }
    Column(
        modifier
            .width(318.dp)
            .fillMaxHeight()
            .background(palette.surface.copy(alpha = if (palette.dark) 0.35f else 0.4f))
            .border(width = 1.dp, color = palette.border, shape = RoundedCornerShape(0.dp))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("会话信息", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            DeskIconButton(DeskIcon.CLOSE, palette, onClick = { controller.toggleInfoDrawer() }, size = 28.dp, iconSize = 14.dp)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoSection("会话", palette) {
                InfoRow("会话 ID", sessionId, palette, mono = true)
                workspace?.let { InfoRow("工作区", it.title, palette) }
                session?.cwd?.takeIf { it.isNotBlank() }?.let { InfoRow("目录", it, palette, mono = true) }
                session?.agentPreset?.takeIf { it.isNotBlank() }?.let { InfoRow("Agent 预设", it, palette) }
                InfoRow("状态", if (controller.conversationUi.running) "运行中" else "空闲", palette)
                InfoRow("消息项", "${controller.conversationUi.items.size}", palette)
            }

            InfoSection("模型", palette) {
                when {
                    info.modelsLoading && info.modelCatalog == null -> LoadingRow("正在读取模型列表…", palette)
                    info.modelsError != null && info.modelCatalog == null -> ErrorRow(info.modelsError, palette)
                    info.modelCatalog == null -> HintRow("尚未获取模型信息。", palette)
                    info.modelCatalog.groups.isEmpty() -> HintRow("网关没有返回可选模型。", palette)
                    else -> {
                        val groups = info.modelCatalog.groups
                        ModelSelector(groups, info, controller, palette)
                        val selectedGroup = groups.firstOrNull { group -> group.id == info.modelSelection?.provider }
                        val selectedModel = selectedGroup?.models?.firstOrNull { model -> model.id == info.modelSelection?.model }
                        val efforts = selectedModel?.reasoning?.efforts.orEmpty()
                        if (efforts.isNotEmpty()) {
                            EffortSelector(efforts, info.modelSelection?.effort, controller, palette)
                        }
                        HintRow(if (info.modelCatalog.routable) "模型目录可路由" else "当前选择不可路由或网关未提供目录", palette)
                        DeskButton(
                            text = "设为默认模型",
                            onClick = { controller.saveDefaultModel() },
                            palette = palette,
                            kind = DeskButtonKind.SECONDARY,
                            height = 32.dp,
                            enabled = info.modelSelection != null
                        )
                    }
                }
            }

            InfoSection("Agent 预设", palette) {
                PresetSection(controller.presetSnapshot, controller, palette)
            }

            InfoSection("权限", palette) {
                when {
                    info.permissionsLoading && info.permissions == null -> LoadingRow("正在读取权限选项…", palette)
                    info.permissionsError != null && info.permissions == null -> ErrorRow(info.permissionsError, palette)
                    info.permissions == null -> HintRow("尚未获取权限信息。", palette)
                    else -> {
                        val permissions = info.permissions
                        val options = permissions.options.orEmpty()
                        if (options.isNotEmpty()) {
                            PermissionSelector(options, permissions.currentValue, controller, palette)
                            val current = options.firstOrNull { it.value == permissions.currentValue }
                            if (!current?.description.isNullOrBlank()) HintRow(current?.description.orEmpty(), palette)
                        } else {
                            HintRow("网关没有返回可切换的权限选项。", palette)
                        }
                        permissions.preset?.takeIf { it.isNotBlank() }?.let { InfoRow("预设", it, palette) }
                        permissions.sandbox?.takeIf { it.isNotBlank() }?.let { InfoRow("沙箱", it, palette) }
                        permissions.approval?.takeIf { it.isNotBlank() }?.let { InfoRow("审批", it, palette) }
                        HintRow("这些是 Harness Agent 权限，不是 Windows 本机文件权限。", palette)
                    }
                }
            }

            InfoSection("上下文与用量", palette) {
                val pressure = info.context?.pressure ?: info.stats?.contextPressure
                val usageError = info.usageError
                if (info.usageLoading && info.context == null && info.stats == null) {
                    LoadingRow("正在读取用量…", palette)
                } else if (usageError != null && info.context == null && info.stats == null) {
                    ErrorRow(usageError, palette)
                } else {
                    if (pressure != null) {
                        val used = pressure.projectedTokens ?: pressure.pressureTokens
                        val window = pressure.contextWindow
                        if (used != null && window != null && window > 0) {
                            val percent = ((used.toFloat() / window) * 100f).coerceIn(0f, 100f)
                            InfoRow("上下文占用", "${formatNumber(used)} / ${formatNumber(window)} · ${percent.toInt()}%", palette)
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(palette.border)) {
                                Box(Modifier.fillMaxWidth(percent / 100f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(palette.accent))
                            }
                        } else if (used != null) {
                            InfoRow("上下文 tokens", formatNumber(used), palette)
                        }
                    }
                    val totals = info.context?.tokenUsage?.totals ?: info.stats?.tokenUsage?.totals
                    if (totals != null) {
                        InfoRow("输入 tokens", formatNumber(totals.inputTokens), palette)
                        InfoRow("输出 tokens", formatNumber(totals.outputTokens), palette)
                        InfoRow("缓存读取", formatNumber(totals.cacheReadTokens), palette)
                    }
                    val stats = info.stats?.stats
                    if (stats != null) {
                        InfoRow("回合 / 步骤", "${stats.turns ?: "—"} / ${stats.steps ?: "—"}", palette)
                        stats.llmMs?.let { InfoRow("模型耗时", formatDuration(it), palette) }
                        stats.toolMs?.let { InfoRow("工具耗时", formatDuration(it), palette) }
                        stats.ttftMs?.let { InfoRow("首 token", formatDuration(it), palette) }
                    }
                    DeskButton(
                        text = "刷新统计",
                        onClick = { controller.refreshInfo() },
                        palette = palette,
                        kind = DeskButtonKind.SECONDARY,
                        height = 32.dp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeskButton(
                    text = "重命名",
                    onClick = { controller.openRenameSession() },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    icon = DeskIcon.EDIT,
                    height = 34.dp,
                    modifier = Modifier.weight(1f)
                )
                DeskButton(
                    text = "归档会话",
                    onClick = { controller.archiveSession(sessionId) },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    icon = DeskIcon.ARCHIVE,
                    height = 34.dp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun InfoSection(title: String, palette: AppPalette, content: @Composable () -> Unit) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        palette = palette,
        raised = true,
        shape = RoundedCornerShape(13.dp),
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(title, palette)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, palette: AppPalette, mono: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, color = palette.subtle, fontSize = 11.sp, modifier = Modifier.width(78.dp))
        Text(
            value,
            color = palette.text,
            fontSize = if (mono) 10.sp else 12.sp,
            lineHeight = if (mono) 16.sp else 18.sp,
            fontFamily = if (mono) MonoFont else androidx.compose.ui.text.font.FontFamily.SansSerif,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun LoadingRow(text: String, palette: AppPalette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = palette.subtle, fontSize = 11.sp)
    }
}

@Composable
private fun ErrorRow(text: String, palette: AppPalette) {
    Text(text, color = palette.danger, fontSize = 11.sp, lineHeight = 17.sp)
}

@Composable
private fun HintRow(text: String, palette: AppPalette) {
    Text(text, color = palette.subtle, fontSize = 11.sp, lineHeight = 17.sp)
}

@Composable
private fun PresetSection(preset: SharedSessionAgentPresetSnapshot, controller: DesktopAppController, palette: AppPalette) {
    when {
        !preset.supported -> HintRow("当前网关不支持会话 Agent 预设切换。", palette)
        preset.loading && preset.presets.isEmpty() -> LoadingRow("正在读取 Agent 预设…", palette)
        preset.locked -> {
            InfoRow("当前预设", preset.agentPreset ?: "默认", palette)
            HintRow("会话已锁定预设，无法再切换。", palette)
        }
        preset.presets.isEmpty() -> HintRow("尚未获取可用预设。", palette)
        else -> {
            var expanded by remember { mutableStateOf(false) }
            val current = preset.presets.firstOrNull { it.id == preset.agentPreset }
            val currentLabel = current?.name?.takeIf { it.isNotBlank() } ?: preset.agentPreset ?: "默认"
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(palette.surfaceHover)
                        .border(1.dp, palette.border, RoundedCornerShape(9.dp))
                        .clickable(enabled = preset.canSelect) { expanded = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(currentLabel, color = palette.text, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    if (preset.saving) {
                        Text("保存中…", color = palette.subtle, fontSize = 10.sp)
                        Spacer(Modifier.width(6.dp))
                    }
                    DeskIconView(DeskIcon.CHEVRON_DOWN, palette.subtle, size = 13.dp)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.width(280.dp).background(palette.surfaceRaised)
                ) {
                    preset.presets.filter { it.broken != true }.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        item.name?.takeIf { it.isNotBlank() } ?: item.id,
                                        color = if (item.id == preset.agentPreset) palette.accent else palette.text,
                                        fontSize = 12.sp
                                    )
                                    val description = item.description
                                    if (!description.isNullOrBlank()) {
                                        Text(description.orEmpty(), color = palette.subtle, fontSize = 10.sp, maxLines = 2)
                                    }
                                }
                            },
                            onClick = {
                                expanded = false
                                controller.selectAgentPreset(item.id)
                            }
                        )
                    }
                }
            }
            val detail = current?.description
            if (!detail.isNullOrBlank()) HintRow(detail.orEmpty(), palette)
        }
    }
}

@Composable
private fun ModelSelector(
    groups: List<com.clarklevis.dsh.shared.protocol.GatewayModelGroup>,
    info: com.clarklevis.dsh.desktop.InfoState,
    controller: DesktopAppController,
    palette: AppPalette
) {
    var expanded by remember { mutableStateOf(false) }
    val selection = info.modelSelection
    val currentGroup = groups.firstOrNull { it.id == selection?.provider }
    val currentModel = currentGroup?.models?.firstOrNull { it.id == selection?.model }
    val label = currentModel?.name ?: selection?.model ?: "选择模型"
    Box(Modifier.fillMaxWidth()) {
        SelectField(label, palette, onClick = { expanded = true })
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(280.dp).background(palette.surfaceRaised)
        ) {
            groups.forEach { group ->
                Text(
                    group.name.ifBlank { group.id },
                    color = palette.subtle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                group.models.forEach { model ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                model.name.ifBlank { model.id },
                                color = if (model.id == selection?.model && group.id == selection?.provider) palette.accent else palette.text,
                                fontSize = 12.sp
                            )
                        },
                        onClick = {
                            expanded = false
                            controller.selectModel(group.id, model.id, model.reasoning?.defaultEffort ?: model.reasoning?.efforts?.firstOrNull()?.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EffortSelector(
    efforts: List<com.clarklevis.dsh.shared.protocol.GatewayReasoningEffort>,
    selected: String?,
    controller: DesktopAppController,
    palette: AppPalette
) {
    var expanded by remember { mutableStateOf(false) }
    val current = efforts.firstOrNull { it.id == selected } ?: efforts.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("思考强度", color = palette.subtle, fontSize = 11.sp)
        Box(Modifier.fillMaxWidth()) {
            SelectField(current?.name ?: current?.id ?: "默认", palette, onClick = { expanded = true })
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(palette.surfaceRaised)
            ) {
                efforts.forEach { effort ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                effort.name.ifBlank { effort.id },
                                color = if (effort.id == current?.id) palette.accent else palette.text,
                                fontSize = 12.sp
                            )
                        },
                        onClick = {
                            expanded = false
                            val selection = controller.info.modelSelection ?: return@DropdownMenuItem
                            controller.selectModel(selection.provider, selection.model, effort.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionSelector(
    options: List<com.clarklevis.dsh.shared.protocol.GatewayPermissionOption>,
    currentValue: String?,
    controller: DesktopAppController,
    palette: AppPalette
) {
    var expanded by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.value == currentValue } ?: options.firstOrNull()
    Box(Modifier.fillMaxWidth()) {
        SelectField(current?.name ?: current?.value ?: "选择权限", palette, onClick = { expanded = true })
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(280.dp).background(palette.surfaceRaised)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                option.name.ifBlank { option.value },
                                color = if (option.value == currentValue) palette.accent else palette.text,
                                fontSize = 12.sp
                            )
                            val description = option.description
                            if (!description.isNullOrBlank()) {
                                Text(description, color = palette.subtle, fontSize = 10.sp)
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        controller.selectPermission(option.value)
                    }
                )
            }
        }
    }
}

@Composable
private fun SelectField(label: String, palette: AppPalette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(palette.surfaceHover)
            .border(1.dp, palette.border, shape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.text, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
        DeskIconView(DeskIcon.CHEVRON_DOWN, palette.subtle, size = 13.dp)
    }
}
