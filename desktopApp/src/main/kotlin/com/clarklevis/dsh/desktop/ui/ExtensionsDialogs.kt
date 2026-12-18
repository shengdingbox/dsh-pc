package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.AppModal
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.DesktopPluginBundle
import com.clarklevis.dsh.desktop.DesktopPluginCatalog
import com.clarklevis.dsh.desktop.DesktopPluginRow
import com.clarklevis.dsh.desktop.DesktopScheduledTask
import com.clarklevis.dsh.desktop.scheduleTimingLabel
import com.clarklevis.dsh.shared.gateway.GatewayConnectionState
import com.clarklevis.dsh.shared.protocol.ScheduleTimingDraft
import com.clarklevis.dsh.shared.protocol.ScheduleTimingEditor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/* ----------------------------- plugins ----------------------------- */

@Composable
fun PluginsDialog(controller: DesktopAppController, palette: AppPalette) {
    DialogCard(palette, 820.dp) {
        DialogHeader("插件", { controller.closeModal() }, palette)
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "管理 DeepSeek Harness Host 的插件与官方能力配置",
                    color = palette.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                DeskButton(
                    "刷新",
                    { controller.refreshPlugins() },
                    palette,
                    kind = DeskButtonKind.SECONDARY,
                    height = 30.dp,
                    icon = DeskIcon.REFRESH,
                    enabled = !controller.pluginsLoading
                )
            }
            controller.pluginsError?.let { error ->
                NoticeLine(error, palette.danger, palette.dangerSoft, palette)
            }
            controller.pluginNotice?.let { notice ->
                NoticeLine(notice, palette.warning, palette.warning.copy(alpha = 0.12f), palette) {
                    controller.clearPluginNotice()
                }
            }
            if (controller.pluginsLoading && controller.pluginCatalog == null) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("正在加载插件目录…", color = palette.subtle, fontSize = 12.sp)
                }
            }
            val catalog = controller.pluginCatalog
            if (catalog != null) {
                if (catalog.officialBundles.isNotEmpty()) {
                    SectionLabel("官方插件（${catalog.officialBundles.size}）", palette)
                    catalog.officialBundles.forEach { bundle ->
                        PluginBundleRow(controller, bundle, catalog, palette, official = true)
                    }
                }
                if (catalog.installedBundles.isNotEmpty()) {
                    SectionLabel("已安装插件（${catalog.installedBundles.size}）", palette)
                    catalog.installedBundles.forEach { bundle ->
                        PluginBundleRow(controller, bundle, catalog, palette, official = false)
                    }
                }
                if (catalog.officialItems.isNotEmpty()) {
                    SectionLabel("官方能力配置（${catalog.officialItems.size}）", palette)
                    catalog.officialItems.forEach { item ->
                        val shape = RoundedCornerShape(12.dp)
                        Column(
                            Modifier.fillMaxWidth().clip(shape).background(palette.surfaceHover)
                                .border(1.dp, palette.border, shape).padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(item.title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (item.description.isNotBlank()) Text(item.description, color = palette.muted, fontSize = 11.5.sp)
                            if (item.namespaces.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item.namespaces.forEach { Tag(it, palette, palette.surfaceRaised, palette.subtle) }
                                }
                            }
                        }
                    }
                }
                if (catalog.officialBundles.isEmpty() && catalog.installedBundles.isEmpty() && catalog.officialItems.isEmpty()) {
                    Text("插件目录为空", color = palette.subtle, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }
            } else if (!controller.pluginsLoading && controller.pluginsError == null) {
                Text("尚未加载插件目录", color = palette.subtle, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun NoticeLine(
    text: String,
    color: Color,
    background: Color,
    palette: AppPalette,
    onDismiss: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(background).border(1.dp, color.copy(alpha = 0.35f), shape)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = color, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        if (onDismiss != null) {
            Spacer(Modifier.width(6.dp))
            DeskIconButton(DeskIcon.CLOSE, palette, onClick = onDismiss, tint = palette.subtle, size = 22.dp, iconSize = 10.dp)
        }
    }
}

@Composable
private fun PluginBundleRow(
    controller: DesktopAppController,
    bundle: DesktopPluginBundle,
    catalog: DesktopPluginCatalog,
    palette: AppPalette,
    official: Boolean
) {
    val shape = RoundedCornerShape(13.dp)
    val pending = controller.pluginPendingName
    val toggleEnabled = controller.gatewayState.connection == GatewayConnectionState.CONNECTED &&
        catalog.managementAvailable && bundle.readOnlyReason == null && pending == null && !controller.pluginUpdating
    Column(
        Modifier.fillMaxWidth().clip(shape).background(palette.surfaceRaised)
            .border(1.dp, palette.border, shape).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        bundle.title,
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (bundle.version != null) Tag("v${bundle.version}", palette, palette.surfaceHover, palette.subtle)
                    if (bundle.enabled) Tag(if (official) "已启用" else "运行中", palette, palette.successSoft, palette.success)
                    if (bundle.experimental) Tag("实验性", palette, palette.accentSoft, palette.accent)
                }
                Text(bundle.name, color = palette.subtle, fontSize = 10.5.sp, fontFamily = MonoFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                if (controller.pluginPendingName == bundle.name) "处理中…" else if (bundle.enabled) "停用" else "启用",
                color = if (toggleEnabled) palette.accent else palette.subtle,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = toggleEnabled) {
                        controller.setPluginEnabled(bundle.name, !bundle.enabled)
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "详情",
                color = palette.accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable { controller.openPluginDetail(bundle.name) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
        if (bundle.description.isNotBlank()) {
            Text(bundle.description, color = palette.muted, fontSize = 11.5.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        bundle.readOnlyReason?.let { Text(it, color = palette.warning, fontSize = 11.sp) }
        bundle.error?.let { Text(it, color = palette.danger, fontSize = 11.sp) }
    }
}

@Composable
fun PluginDetailDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.PluginDetail) {
    DialogCard(palette, 820.dp) {
        DialogHeader("插件详情 · ${modal.name}", { controller.closeModal() }, palette)
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskButton(
                    "返回插件列表",
                    { controller.backToPlugins() },
                    palette,
                    kind = DeskButtonKind.GHOST,
                    height = 30.dp
                )
                Spacer(Modifier.weight(1f))
                DeskButton(
                    "刷新",
                    {
                        controller.loadPluginDetail(modal.name)
                        if (controller.pluginVersions != null) controller.loadPluginVersions(modal.name)
                    },
                    palette,
                    kind = DeskButtonKind.SECONDARY,
                    height = 30.dp,
                    icon = DeskIcon.REFRESH
                )
            }
            controller.pluginNotice?.let { notice ->
                NoticeLine(notice, palette.warning, palette.warning.copy(alpha = 0.12f), palette) {
                    controller.clearPluginNotice()
                }
            }
            val catalog = controller.pluginCatalog
            val bundle = catalog?.bundles?.firstOrNull { it.name == modal.name }
            if (bundle != null) {
                val pending = controller.pluginPendingName
                val toggleEnabled = controller.gatewayState.connection == GatewayConnectionState.CONNECTED &&
                    catalog.managementAvailable && bundle.readOnlyReason == null && pending == null && !controller.pluginUpdating
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(bundle.title, color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (bundle.enabled) Tag("已启用", palette, palette.successSoft, palette.success) else Tag("已停用", palette, palette.surfaceHover, palette.subtle)
                        DeskButton(
                            if (controller.pluginPendingName == bundle.name) "处理中…" else if (bundle.enabled) "停用" else "启用",
                            { controller.setPluginEnabled(bundle.name, !bundle.enabled) },
                            palette,
                            kind = DeskButtonKind.SECONDARY,
                            height = 28.dp,
                            enabled = toggleEnabled
                        )
                    }
                    Text(bundle.name, color = palette.subtle, fontSize = 11.sp, fontFamily = MonoFont)
                    bundle.version?.let { Text("版本 v$it", color = palette.muted, fontSize = 11.5.sp) }
                    if (bundle.description.isNotBlank()) Text(bundle.description, color = palette.muted, fontSize = 12.sp, lineHeight = 18.sp)
                    bundle.readOnlyReason?.let { Text(it, color = palette.warning, fontSize = 11.5.sp) }
                    bundle.error?.let { Text(it, color = palette.danger, fontSize = 11.5.sp) }
                }
            } else if (!controller.pluginDetailLoading) {
                Text("未在目录中找到该插件（可能已被移除）", color = palette.subtle, fontSize = 12.sp)
            }
            if ("plugin-updates-v1" in controller.gatewayState.capabilities && bundle != null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                SectionLabel("更新", palette)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val updatable = bundle.raw.get("updatable")?.booleanValue == true
                    DeskButton(
                        "检查更新",
                        { controller.loadPluginVersions(modal.name) },
                        palette,
                        kind = DeskButtonKind.SECONDARY,
                        height = 30.dp,
                        enabled = updatable && !controller.pluginUpdating && controller.pluginPendingName == null
                    )
                    if (!updatable) Text("该插件不支持在线更新", color = palette.subtle, fontSize = 11.sp)
                    if (controller.pluginUpdating) {
                        Text("更新进度：${controller.pluginUpdateStep ?: "…"}", color = palette.muted, fontSize = 11.5.sp)
                    }
                }
                controller.pluginVersions?.let { result ->
                    val status = result.get("status")?.stringValue
                    val versions = result.get("versions")?.arrayValue.orEmpty()
                    if (status != null && status != "listed") {
                        Text("版本检查结果：$status", color = palette.muted, fontSize = 11.5.sp)
                    }
                    if (versions.isEmpty()) {
                        Text("暂无可更新版本", color = palette.subtle, fontSize = 11.5.sp)
                    }
                    versions.forEach { entry ->
                        val version = entry.get("version")?.stringValue ?: entry.stringValue
                        val selectable = entry.get("selectable")?.booleanValue != false && entry.get("compatible")?.booleanValue != false
                        if (version != null) {
                            val shape = RoundedCornerShape(9.dp)
                            Row(
                                Modifier.fillMaxWidth().clip(shape).background(palette.surfaceHover)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("版本 $version", color = palette.text, fontSize = 12.sp, fontFamily = MonoFont, modifier = Modifier.weight(1f))
                                if (!selectable) Text("不兼容/不可选", color = palette.subtle, fontSize = 10.5.sp)
                                DeskButton(
                                    "更新到此版本",
                                    { controller.updatePlugin(modal.name, version) },
                                    palette,
                                    kind = DeskButtonKind.SECONDARY,
                                    height = 26.dp,
                                    enabled = selectable && !controller.pluginUpdating && controller.pluginPendingName == null
                                )
                            }
                        }
                    }
                }
                if (controller.pluginUpdateLogs.isNotEmpty()) {
                    SelectionContainer {
                        Text(
                            controller.pluginUpdateLogs.takeLast(30).joinToString("\n"),
                            color = palette.muted,
                            fontSize = 10.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = MonoFont,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)
                                .clip(RoundedCornerShape(8.dp)).background(palette.surfaceHover).padding(9.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }
                controller.pluginUpdateResult?.let { result ->
                    SelectionContainer {
                        Text(
                            result.displayText(),
                            color = palette.subtle,
                            fontSize = 10.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = MonoFont,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(palette.surfaceHover).padding(9.dp)
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            SectionLabel("说明文档", palette)
            when {
                controller.pluginDetailLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("正在加载插件详情…", color = palette.subtle, fontSize = 12.sp)
                }
                controller.pluginDetail != null -> {
                    val markdown = controller.pluginDetail?.get("markdown")?.stringValue
                    if (!markdown.isNullOrBlank()) {
                        val sanitized = markdown.replace(Regex("!\\[([^]]*)]\\([^)]*\\)")) { "[图片 · ${it.groupValues[1]}]" }
                        MarkdownContent(sanitized, palette, fontSize = 12.5.sp)
                    } else {
                        SelectionContainer {
                            Text(
                                controller.pluginDetail?.displayText().orEmpty(),
                                color = palette.muted,
                                fontSize = 10.5.sp,
                                lineHeight = 16.sp,
                                fontFamily = MonoFont,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(palette.surfaceHover).padding(9.dp)
                            )
                        }
                    }
                }
                else -> Text("暂无详情", color = palette.subtle, fontSize = 12.sp)
            }
            if (bundle != null && catalog != null) {
                val rows = bundle.rowModels(catalog.plugins)
                if (rows.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                    SectionLabel("包含的组件（${rows.size}）", palette)
                    rows.forEach { row -> PluginComponentRow(controller, bundle.name, row, catalog, palette) }
                }
            }
        }
    }
}

@Composable
private fun PluginComponentRow(
    controller: DesktopAppController,
    bundleName: String,
    row: DesktopPluginRow,
    catalog: DesktopPluginCatalog,
    palette: AppPalette
) {
    val pending = controller.pluginPendingName
    val canToggle = controller.gatewayState.connection == GatewayConnectionState.CONNECTED &&
        catalog.managementAvailable && row.readOnlyReason == null && row.entryId != null &&
        pending == null && !controller.pluginUpdating
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(palette.surfaceHover)
            .border(1.dp, palette.border, shape).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(row.name, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Tag(
                    row.statusText,
                    palette,
                    when (row.phase.takeIf { row.enabled }) {
                        "active" -> palette.successSoft
                        "failed" -> palette.dangerSoft
                        else -> palette.surfaceRaised
                    },
                    when (row.phase.takeIf { row.enabled }) {
                        "active" -> palette.success
                        "failed" -> palette.danger
                        else -> palette.subtle
                    }
                )
                if (row.readOnlyReason != null) Tag("只读", palette, palette.surfaceRaised, palette.warning)
            }
            if (row.description.isNotBlank()) {
                Text(row.description, color = palette.muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("组件 ID: ${row.rowId}" + if (row.moduleName.isNotBlank()) " · 模块 ${row.moduleName}" else "", color = palette.subtle, fontSize = 10.sp, fontFamily = MonoFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        row.entryId?.let { entryId ->
            Text(
                if (pending == entryId) "处理中…" else if (row.enabled) "停用" else "启用",
                color = if (canToggle) palette.accent else palette.subtle,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(7.dp))
                    .clickable(enabled = canToggle) {
                        controller.setPluginEnabled(bundleName, !row.enabled, entryId)
                    }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            )
        }
    }
}

/* ----------------------------- schedules ----------------------------- */

@Composable
fun SchedulesDialog(controller: DesktopAppController, palette: AppPalette) {
    DialogCard(palette, 860.dp) {
        DialogHeader("定时任务", { controller.closeModal() }, palette)
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                FilterPill("全部", controller.scheduleActiveFilter == null, palette) { controller.filterScheduledTasks(null) }
                FilterPill("运行中", controller.scheduleActiveFilter == true, palette) { controller.filterScheduledTasks(true) }
                FilterPill("已暂停", controller.scheduleActiveFilter == false, palette) { controller.filterScheduledTasks(false) }
                Spacer(Modifier.weight(1f))
                DeskButton(
                    "刷新",
                    { controller.refreshScheduledTasks() },
                    palette,
                    kind = DeskButtonKind.GHOST,
                    height = 30.dp,
                    icon = DeskIcon.REFRESH,
                    enabled = !controller.scheduledTasksLoading
                )
                DeskButton(
                    "新建任务",
                    { controller.openScheduleEditor(null) },
                    palette,
                    kind = DeskButtonKind.PRIMARY,
                    height = 30.dp,
                    icon = DeskIcon.PLUS,
                    enabled = !controller.scheduleMutationPending
                )
            }
            controller.scheduleNotice?.let { notice ->
                NoticeLine(notice, palette.warning, palette.warning.copy(alpha = 0.12f), palette) {
                    controller.clearScheduleNotice()
                }
            }
            controller.scheduledTasksError?.let { error ->
                NoticeLine(error, palette.danger, palette.dangerSoft, palette)
            }
            if (controller.scheduledTasksLoading && controller.scheduledTasks.isEmpty()) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("正在加载定时任务…", color = palette.subtle, fontSize = 12.sp)
                }
            } else if (controller.scheduledTasks.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DeskIconView(DeskIcon.LIST, palette.subtle, size = 26.dp)
                    Text("暂无定时任务", color = palette.muted, fontSize = 13.sp)
                    Text("点击右上角「新建任务」创建按时间执行的 Agent 任务。", color = palette.subtle, fontSize = 11.sp)
                }
            } else {
                controller.scheduledTasks.forEach { task ->
                    ScheduleTaskCard(controller, task, palette)
                }
            }
            if (controller.scheduledTasksTotal > controller.scheduledTasks.size) {
                Text(
                    "共 ${controller.scheduledTasksTotal} 个任务，当前显示 ${controller.scheduledTasks.size} 个",
                    color = palette.subtle,
                    fontSize = 10.5.sp
                )
            }
        }
    }
}

@Composable
private fun FilterPill(text: String, active: Boolean, palette: AppPalette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        Modifier.clip(shape).background(if (active) palette.accentSoft else palette.surfaceHover)
            .border(1.dp, if (active) palette.accent.copy(alpha = 0.4f) else palette.border, shape)
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(text, color = if (active) palette.accent else palette.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ScheduleTaskCard(controller: DesktopAppController, task: DesktopScheduledTask, palette: AppPalette) {
    val shape = RoundedCornerShape(13.dp)
    val pending = controller.scheduleMutationPending
    Column(
        Modifier.fillMaxWidth().clip(shape).background(palette.surfaceRaised)
            .border(1.dp, palette.border, shape).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                task.title,
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Tag(
                task.statusLabel,
                palette,
                when (task.status) {
                    "active" -> palette.successSoft
                    "paused" -> palette.warning.copy(alpha = 0.16f)
                    else -> palette.surfaceHover
                },
                when (task.status) {
                    "active" -> palette.success
                    "paused" -> palette.warning
                    else -> palette.subtle
                }
            )
        }
        Text(
            "${scheduleTimingLabel(task.raw)} · ${task.targetLabel}" + if (task.scheduledAt.isNotBlank()) " · 下次 ${task.scheduledAt}" else "",
            color = palette.muted,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        if (task.prompt.isNotBlank()) {
            Text(task.prompt, color = palette.subtle, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (task.status == "paused") {
                DeskButton(
                    "恢复",
                    { controller.setScheduledTaskActive(task, true) },
                    palette,
                    kind = DeskButtonKind.SECONDARY,
                    height = 26.dp,
                    enabled = !pending
                )
            } else if (task.canEdit) {
                DeskButton(
                    "暂停",
                    { controller.setScheduledTaskActive(task, false) },
                    palette,
                    kind = DeskButtonKind.GHOST,
                    height = 26.dp,
                    enabled = !pending
                )
            }
            DeskButton(
                "立即运行",
                { controller.runScheduledTask(task) },
                palette,
                kind = DeskButtonKind.GHOST,
                height = 26.dp,
                enabled = !pending
            )
            if (task.canEdit) {
                DeskButton(
                    "编辑",
                    { controller.openScheduleEditor(task) },
                    palette,
                    kind = DeskButtonKind.GHOST,
                    height = 26.dp,
                    enabled = !pending
                )
            }
            Spacer(Modifier.weight(1f))
            DeskButton(
                "删除",
                { controller.deleteScheduledTask(task) },
                palette,
                kind = DeskButtonKind.GHOST,
                height = 26.dp,
                enabled = !pending
            )
        }
    }
}

private val FREQUENCY_OPTIONS = listOf(
    "once" to "单次",
    "daily" to "每天",
    "weekly" to "每周",
    "hourly" to "每小时",
    "minutely" to "每 N 分钟",
    "monthly" to "每月",
    "advanced" to "高级"
)

@Composable
fun ScheduleEditDialog(
    controller: DesktopAppController,
    palette: AppPalette,
    modal: AppModal.ScheduleEdit
) {
    val task = modal.task
    val localStart = remember {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
    }
    val zone = remember { TimeZone.getDefault().id }
    val originalDraft = remember(task?.id) {
        if (task != null) {
            runCatching { ScheduleTimingEditor.fromRecord(task.raw.displayText(), zone, localStart) }
                .getOrElse { defaultTimingDraft(localStart, zone) }
        } else defaultTimingDraft(localStart, zone)
    }
    var draft by remember(task?.id) { mutableStateOf(originalDraft) }
    var title by remember(task?.id) { mutableStateOf(task?.title.orEmpty()) }
    var prompt by remember(task?.id) { mutableStateOf(task?.prompt.orEmpty()) }
    var targetKind by remember(task?.id) { mutableStateOf("new_once") }
    var localError by remember(task?.id) { mutableStateOf<String?>(null) }
    val currentSessionId = controller.selectedSessionId

    DialogCard(palette, 680.dp) {
        DialogHeader(
            if (task == null) "新建定时任务" else "编辑定时任务",
            { controller.closeScheduleEditor() },
            palette
        )
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            FieldLabel("标题", palette)
            DeskTextField(
                value = title,
                onValueChange = { title = it; localError = null },
                placeholder = "例如：每日构建检查",
                palette = palette,
                modifier = Modifier.fillMaxWidth()
            )
            FieldLabel("任务内容", palette)
            DeskTextField(
                value = prompt,
                onValueChange = { prompt = it; localError = null },
                placeholder = "到点后发送给 Agent 的指令",
                palette = palette,
                modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                singleLine = false
            )
            FieldLabel("执行规则", palette)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FREQUENCY_OPTIONS.forEach { (value, label) ->
                    FilterPill(label, draft.frequency == value, palette) {
                        draft = draft.copy(frequency = value)
                        localError = null
                    }
                }
            }
            when (draft.frequency) {
                "once" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DeskTextField(
                            value = draft.date,
                            onValueChange = { draft = draft.copy(date = it); localError = null },
                            placeholder = "YYYY-MM-DD",
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            mono = true
                        )
                        DeskTextField(
                            value = draft.time,
                            onValueChange = { draft = draft.copy(time = it); localError = null },
                            placeholder = "HH:mm:ss",
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            mono = true
                        )
                    }
                }
                "advanced" -> {
                    FieldLabel("Cron（5 段）或 DTSTART/RRULE 两行", palette)
                    DeskTextField(
                        value = draft.advanced,
                        onValueChange = { draft = draft.copy(advanced = it); localError = null },
                        placeholder = "*/5 * * * * 或 DTSTART...\\nRRULE:...",
                        palette = palette,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
                        singleLine = false,
                        mono = true
                    )
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DeskTextField(
                            value = draft.date,
                            onValueChange = { draft = draft.copy(date = it); localError = null },
                            placeholder = "开始日期 YYYY-MM-DD",
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            mono = true
                        )
                        DeskTextField(
                            value = draft.time,
                            onValueChange = { draft = draft.copy(time = it); localError = null },
                            placeholder = "HH:mm:ss",
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            mono = true
                        )
                        DeskTextField(
                            value = draft.interval,
                            onValueChange = { draft = draft.copy(interval = it); localError = null },
                            placeholder = "间隔",
                            palette = palette,
                            modifier = Modifier.width(70.dp),
                            mono = true
                        )
                    }
                    if (draft.frequency == "weekly") {
                        FieldLabel("星期（1=周一 … 7=周日，逗号分隔）", palette)
                        DeskTextField(
                            value = draft.weekdays,
                            onValueChange = { draft = draft.copy(weekdays = it); localError = null },
                            placeholder = "1,3,5",
                            palette = palette,
                            modifier = Modifier.fillMaxWidth(),
                            mono = true
                        )
                    }
                    if (draft.frequency == "monthly") {
                        FieldLabel("每月第几天（1-31）", palette)
                        DeskTextField(
                            value = draft.monthDay,
                            onValueChange = { draft = draft.copy(monthDay = it); localError = null },
                            placeholder = "1",
                            palette = palette,
                            modifier = Modifier.fillMaxWidth(),
                            mono = true
                        )
                    }
                }
            }
            FieldLabel("时区（IANA，如 Asia/Shanghai 或 UTC）", palette)
            DeskTextField(
                value = draft.timeZone,
                onValueChange = { draft = draft.copy(timeZone = it); localError = null },
                placeholder = "Asia/Shanghai",
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
                mono = true
            )
            if (task == null) {
                FieldLabel("执行位置", palette)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterPill("首次运行新建会话", targetKind == "new_once", palette) { targetKind = "new_once"; localError = null }
                    FilterPill("每次新建会话", targetKind == "new", palette) { targetKind = "new"; localError = null }
                    FilterPill(
                        "当前会话（${currentSessionId ?: "未选择"}）",
                        targetKind == "session",
                        palette
                    ) { targetKind = "session"; localError = null }
                }
            } else {
                Text("执行位置保持不变：${task.targetLabel}", color = palette.subtle, fontSize = 11.sp)
            }
            val error = localError
                ?: ScheduleTimingEditor.validationError(draft)?.let { controller.messageText(it) }
            if (error != null) {
                Text(error, color = palette.danger, fontSize = 11.5.sp)
            }
            if (controller.scheduleMutationPending) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("正在提交任务…", color = palette.subtle, fontSize = 11.5.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DeskButton(
                    "取消",
                    { controller.closeScheduleEditor() },
                    palette,
                    kind = DeskButtonKind.GHOST,
                    enabled = !controller.scheduleMutationPending
                )
                Spacer(Modifier.width(9.dp))
                DeskButton(
                    if (task == null) "创建任务" else "保存修改",
                    {
                        val validation = ScheduleTimingEditor.validationError(draft)
                        if (validation != null) {
                            localError = controller.messageText(validation)
                        } else if (task == null) {
                            val timingJson = ScheduleTimingEditor.timingJson(draft)
                            if (timingJson == null) {
                                localError = "执行规则无效"
                            } else {
                                val targetSession = if (targetKind == "session") currentSessionId else null
                                val result = controller.createScheduledTask(title, prompt, timingJson, targetKind, targetSession)
                                if (result != null) localError = result
                            }
                        } else {
                            val timingChange = ScheduleTimingEditor.changeJson(draft, originalDraft)
                            val result = controller.updateScheduledTask(task, title, prompt, timingChange, null)
                            if (result != null) localError = result
                        }
                    },
                    palette,
                    kind = DeskButtonKind.PRIMARY,
                    icon = if (controller.scheduleMutationPending) null else DeskIcon.CHECK,
                    enabled = !controller.scheduleMutationPending
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String, palette: AppPalette) {
    Text(text, color = palette.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
}

private fun defaultTimingDraft(localStart: String, zone: String): ScheduleTimingDraft =
    ScheduleTimingDraft(
        frequency = "once",
        interval = "1",
        date = localStart.take(10),
        time = localStart.substringAfter('T').take(8).let { if (it.length == 8) it else "09:00:00" },
        timeZone = zone.ifBlank { "UTC" },
        weekdays = "1",
        monthDay = localStart.substring(8, 10).toIntOrNull()?.toString() ?: "1",
        advanced = ""
    )
