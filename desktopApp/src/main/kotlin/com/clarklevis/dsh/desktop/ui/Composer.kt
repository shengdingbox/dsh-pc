package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.PendingImage
import com.clarklevis.dsh.desktop.platform.DesktopImageProcessing
import com.clarklevis.dsh.desktop.platform.DesktopImages
import com.clarklevis.dsh.desktop.util.formatBytes
import com.clarklevis.dsh.desktop.util.pickImageFiles
import com.clarklevis.dsh.desktop.util.pickUploadFiles
import com.clarklevis.dsh.shared.facade.SharedUploadDraft
import kotlinx.coroutines.delay
import java.util.Base64

@Composable
fun Composer(controller: DesktopAppController, palette: AppPalette) {
    val connected = controller.isConnected
    // 只订阅布尔结果：流式文本变化不会让整个输入区重组。
    val pendingSending by remember { derivedStateOf { controller.conversationUi.pendingSending } }
    val running by remember { derivedStateOf { controller.conversationUi.running && !controller.conversationUi.pendingSending } }
    var elapsedTick by remember { mutableStateOf(0L) }
    LaunchedEffect(running, controller.selectedSessionId) {
        while (running) {
            elapsedTick = System.currentTimeMillis()
            delay(500)
        }
    }
    val elapsedText = remember(running, elapsedTick, controller.selectedSessionId) {
        if (running) controller.activeTurnElapsedSeconds(controller.selectedSessionId)?.let(::formatElapsed) else null
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (controller.pendingImages.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                controller.pendingImages.forEachIndexed { index, image ->
                    PendingImageChip(
                        image = image,
                        palette = palette,
                        onRemove = { controller.removePendingImage(index) }
                    )
                }
            }
        }
        if (controller.uploadDrafts.isNotEmpty() || controller.uploadPreparing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                controller.uploadDrafts.forEach { draft ->
                    UploadDraftChip(
                        draft = draft,
                        status = controller.uploadDraftStatusText(draft),
                        palette = palette,
                        onRetry = { controller.retryUpload(draft.id) },
                        onRemove = { controller.removeUpload(draft.id) }
                    )
                }
                if (controller.uploadPreparing) {
                    Text("准备文件…", color = palette.subtle, fontSize = 11.sp)
                }
            }
        }
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            palette = palette,
            raised = true,
            shape = RoundedCornerShape(22.dp),
            borderColor = palette.borderStrong,
            contentPadding = PaddingValues(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 28.dp, max = 200.dp)) {
                    if (controller.composerText.isEmpty()) {
                        Text("描述你想要构建的内容…", color = palette.subtle, fontSize = 14.sp, lineHeight = 22.sp)
                    }
                    BasicTextField(
                        value = controller.composerText,
                        onValueChange = { controller.updateComposerText(it) },
                        textStyle = TextStyle(color = palette.text, fontSize = 14.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp, max = 200.dp)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.V &&
                                    event.isCtrlPressed && !event.isShiftPressed && !event.isAltPressed &&
                                    DesktopImageProcessing.hasClipboardImage()
                                ) {
                                    if (connected) controller.pasteClipboardImage()
                                    true
                                } else if (event.type == KeyEventType.KeyDown && event.key == Key.Enter &&
                                    !event.isShiftPressed && !event.isCtrlPressed && !event.isAltPressed
                                ) {
                                    if (connected && controller.selectedSessionId != null) {
                                        controller.sendMessage()
                                        true
                                    } else false
                                } else false
                            }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeskIconButton(
                        icon = DeskIcon.PAPERCLIP,
                        palette = palette,
                        onClick = {
                            if (!connected) {
                                controller.toast("尚未连接网关", "error")
                            } else if (!controller.uploadSupported) {
                                controller.toast("当前网关不支持文件上传", "info")
                            } else {
                                val files = pickUploadFiles()
                                if (files.isNotEmpty()) controller.importUploads(files)
                            }
                        },
                        enabled = connected,
                        tint = palette.muted,
                        size = 32.dp,
                        iconSize = 17.dp
                    )
                    Spacer(Modifier.width(2.dp))
                    DeskIconButton(
                        icon = DeskIcon.IMAGE,
                        palette = palette,
                        onClick = {
                            if (!connected) {
                                controller.toast("尚未连接网关", "error")
                            } else {
                                val files = pickImageFiles()
                                if (files.isNotEmpty()) controller.addPendingImages(files)
                            }
                        },
                        enabled = connected,
                        tint = palette.muted,
                        size = 32.dp,
                        iconSize = 17.dp
                    )
                    Spacer(Modifier.width(4.dp))
                    val modelLabel = controller.hostSnapshot?.model
                        ?: controller.info.modelSelection?.model
                        ?: "默认模型"
                    ComposerPill(
                        text = modelLabel,
                        palette = palette,
                        onClick = { controller.toggleInfoDrawer() },
                        maxWidth = 190.dp
                    )
                    Spacer(Modifier.width(7.dp))
                    val steer = controller.settings.sendMode == "steer"
                    ComposerPill(
                        text = if (steer) "插话" else "排队",
                        palette = palette,
                        active = steer,
                        onClick = {
                            controller.updateSettings { it.copy(sendMode = if (steer) "queue" else "steer") }
                        }
                    )
                    Spacer(Modifier.weight(1f))
                    val statusText = when {
                        !connected -> "未连接"
                        pendingSending -> "发送中…"
                        controller.uploadPreparing -> "准备文件…"
                        controller.uploadDrafts.isNotEmpty() && !controller.uploadCanSend -> "文件上传中…"
                        running -> if (elapsedText != null) "Agent 运行中 · $elapsedText" else "Agent 运行中"
                        else -> ""
                    }
                    if (statusText.isNotEmpty()) {
                        Text(statusText, color = palette.subtle, fontSize = 11.sp, maxLines = 1)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (running) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(palette.surfaceHover)
                                .border(1.dp, palette.borderStrong, CircleShape)
                                .clickable { controller.stopGeneration() },
                            contentAlignment = Alignment.Center
                        ) {
                            DeskIconView(DeskIcon.STOP, palette.danger, size = 14.dp)
                        }
                        Spacer(Modifier.width(7.dp))
                    }
                    val canSend = connected && !pendingSending &&
                        controller.uploadReady &&
                        (controller.composerText.isNotBlank() || controller.pendingImages.isNotEmpty() || controller.uploadDrafts.isNotEmpty())
                    Box(
                        Modifier.size(38.dp).alpha(if (canSend) 1f else 0.4f).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(palette.accent, palette.accentStrong)), CircleShape)
                            .clickable(enabled = canSend) { controller.sendMessage() },
                        contentAlignment = Alignment.Center
                    ) {
                        DeskIconView(DeskIcon.SEND, palette.onAccent, size = 17.dp)
                    }
                }
            }
        }
    }
}

@Composable
fun SlashCommandPanel(controller: DesktopAppController, palette: AppPalette) {
    val snapshot = controller.slashSnapshot
    val sessionId = controller.selectedSessionId ?: return
    if (snapshot.sessionId != sessionId) return
    val commands = snapshot.filteredCommands.take(8)
    val showCatalog = snapshot.catalogVisible && commands.isNotEmpty()
    val showOptions = snapshot.optionsCommand != null && (snapshot.options.isNotEmpty() || snapshot.optionsLoading)
    val active = snapshot.activeCommand
    if (!showCatalog && !showOptions && active == null) return
    Column(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showCatalog) {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                palette = palette,
                raised = true,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                Column {
                    if (snapshot.catalogLoading) {
                        Text("正在加载命令…", color = palette.subtle, fontSize = 10.5.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                    commands.forEach { command ->
                        Row(
                            Modifier.fillMaxWidth().clickable { controller.selectSlashItem(command.stableId) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "/${command.name}",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = MonoFont
                            )
                            Spacer(Modifier.width(9.dp))
                            Text(
                                command.description.ifBlank { command.whenToUse.orEmpty() },
                                color = palette.muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        if (showOptions) {
            val command = snapshot.optionsCommand ?: return@Column
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                palette = palette,
                raised = true,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("/${command.name}", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = MonoFont)
                        Spacer(Modifier.weight(1f))
                        DeskIconButton(DeskIcon.CLOSE, palette, onClick = { controller.dismissSlashMenus() }, size = 24.dp, iconSize = 11.dp)
                    }
                    if (snapshot.optionsLoading) {
                        Text("正在加载选项…", color = palette.subtle, fontSize = 10.5.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                    snapshot.options.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clickable { controller.selectSlashOption(option.id) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(option.label.ifBlank { option.id }, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.width(8.dp))
                            val hint = option.detail ?: option.description
                            if (!hint.isNullOrBlank()) {
                                Text(
                                    hint,
                                    color = palette.subtle,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (option.selected == true) {
                                Spacer(Modifier.width(6.dp))
                                DeskIconView(DeskIcon.CHECK, palette.success, size = 12.dp)
                            }
                        }
                    }
                }
            }
        }
        if (active != null && !showOptions) {
            val hint = active.ui.displayHint ?: active.ui.hint ?: snapshot.argumentHint
            val selected = snapshot.selections.filter { it.command == active.name }
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                palette = palette,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("/${active.name}", color = palette.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = MonoFont)
                    if (!hint.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(hint, color = palette.muted, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    selected.forEach { selection ->
                        Spacer(Modifier.width(6.dp))
                        Tag("${selection.command}: ${selection.option.label}", palette, palette.accentSoft, palette.accent)
                    }
                    if (snapshot.selectionLoading) {
                        Spacer(Modifier.width(6.dp))
                        Text("保存中…", color = palette.subtle, fontSize = 10.5.sp)
                    }
                    if (selected.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        DeskIconButton(DeskIcon.CLOSE, palette, onClick = { controller.dismissSlashMenus() }, size = 22.dp, iconSize = 10.dp)
                    }
                }
            }
        }
    }
}

@Composable
fun QueuedMessages(controller: DesktopAppController, palette: AppPalette) {
    val sessionId = controller.selectedSessionId ?: return
    val items = controller.queueSnapshot.queues[sessionId].orEmpty()
    if (items.isEmpty()) return
    val pending = controller.queueSnapshot.pendingItemId
    Column(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("排队消息（${items.size}）· 当前回合结束后自动发送", color = palette.subtle, fontSize = 10.5.sp)
        items.forEach { item ->
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                palette = palette,
                raised = true,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        controller.queuePreview(item),
                        color = palette.text,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    DeskButton(
                        "编辑",
                        { controller.queueAction(sessionId, item.id, "edit") },
                        palette,
                        kind = DeskButtonKind.GHOST,
                        height = 28.dp,
                        enabled = pending == null && item.editable
                    )
                    Spacer(Modifier.width(5.dp))
                    DeskButton(
                        "移除",
                        { controller.queueAction(sessionId, item.id, "remove") },
                        palette,
                        kind = DeskButtonKind.GHOST,
                        height = 28.dp,
                        enabled = pending == null
                    )
                    Spacer(Modifier.width(5.dp))
                    DeskButton(
                        "插话",
                        { controller.queueAction(sessionId, item.id, "steer") },
                        palette,
                        kind = DeskButtonKind.SECONDARY,
                        height = 28.dp,
                        enabled = pending == null
                    )
                }
            }
        }
    }
}

private fun formatElapsed(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0)
    return if (total < 60) "${total}s" else "${total / 60}分${"%02d".format(total % 60)}秒"
}

@Composable
private fun ComposerPill(
    text: String,
    palette: AppPalette,
    onClick: () -> Unit,
    active: Boolean = false,
    maxWidth: androidx.compose.ui.unit.Dp = 140.dp
) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        Modifier
            .clip(shape)
            .background(if (active) palette.warning.copy(alpha = 0.14f) else palette.surfaceHover)
            .border(1.dp, if (active) palette.warning.copy(alpha = 0.32f) else palette.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            color = if (active) palette.warning else palette.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.widthIn(max = maxWidth)
        )
    }
}

@Composable
private fun UploadDraftChip(
    draft: SharedUploadDraft,
    status: String,
    palette: AppPalette,
    onRetry: () -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val error = draft.status == "error"
    val ready = draft.status == "ready"
    val progress = when {
        ready -> 1f
        draft.size > 0 -> (draft.confirmedBytes.toFloat() / draft.size.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    Column(
        Modifier.clip(shape).background(palette.surfaceRaised)
            .border(1.dp, if (error) palette.danger.copy(alpha = 0.5f) else palette.border, shape)
            .padding(start = 9.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DeskIconView(
                DeskIcon.FOLDER,
                if (ready) palette.success else if (error) palette.danger else palette.muted,
                size = 13.dp
            )
            Spacer(Modifier.width(6.dp))
            Text(
                draft.name,
                color = palette.text,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.widthIn(max = 160.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(status, color = if (error) palette.danger else if (ready) palette.success else palette.subtle, fontSize = 10.sp, maxLines = 1)
            if (error) {
                Spacer(Modifier.width(4.dp))
                DeskButton("重试", onRetry, palette, kind = DeskButtonKind.GHOST, height = 22.dp)
            }
            DeskIconButton(DeskIcon.CLOSE, palette, onClick = onRemove, tint = palette.subtle, size = 22.dp, iconSize = 10.dp)
        }
        if (!ready && !error && draft.size > 0) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().widthIn(min = 150.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(palette.surfaceHover)) {
                Box(Modifier.fillMaxWidth(progress).height(3.dp).clip(RoundedCornerShape(2.dp)).background(palette.accent))
            }
            Spacer(Modifier.height(2.dp))
            Text("${formatBytes(draft.confirmedBytes)} / ${formatBytes(draft.size)}", color = palette.subtle, fontSize = 9.5.sp)
        }
    }
}

@Composable
private fun PendingImageChip(image: PendingImage, palette: AppPalette, onRemove: () -> Unit) {
    val bitmap = remember(image.base64) {
        runCatching { DesktopImages.decode(Base64.getDecoder().decode(image.base64)) }.getOrNull()
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.clip(shape).background(palette.surfaceRaised).border(1.dp, palette.border, shape)
            .padding(start = 5.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(palette.surfaceHover),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(bitmap, contentDescription = image.name, contentScale = ContentScale.Crop, modifier = Modifier.size(38.dp))
            } else {
                Text("IMG", color = palette.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(image.name, color = palette.muted, fontSize = 11.sp, maxLines = 1, modifier = Modifier.widthIn(max = 130.dp))
        Spacer(Modifier.width(4.dp))
        DeskIconButton(DeskIcon.CLOSE, palette, onClick = onRemove, tint = palette.subtle, size = 22.dp, iconSize = 10.dp)
    }
}
