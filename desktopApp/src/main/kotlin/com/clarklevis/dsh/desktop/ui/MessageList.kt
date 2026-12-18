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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.platform.DesktopSettings
import com.clarklevis.dsh.desktop.platform.desktopJson
import com.clarklevis.dsh.desktop.platform.desktopPrettyJson
import com.clarklevis.dsh.shared.projection.ConversationItem
import com.clarklevis.dsh.shared.projection.ConversationItemKind
import com.clarklevis.dsh.shared.projection.GenuiSegment
import com.clarklevis.dsh.shared.projection.GenuiSegmentState
import com.clarklevis.dsh.shared.projection.MarkdownSegment
import kotlinx.serialization.json.JsonElement
import com.clarklevis.dsh.desktop.util.copyToClipboard
import com.clarklevis.dsh.desktop.util.formatBytes
import com.clarklevis.dsh.desktop.util.formatClock

@Composable
fun MessageItem(
    item: ConversationItem,
    sessionId: String,
    controller: DesktopAppController,
    palette: AppPalette,
    settings: DesktopSettings
) {
    val time = formatClock(item.epochSeconds)
    var menuOpen by remember(item.id) { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().pointerInput(item.id) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                        menuOpen = true
                        event.changes.forEach { it.consume() }
                    }
                }
            }
        }
    ) {
        MessageItemBody(item, sessionId, controller, palette, settings, time)
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (item.text.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text("复制文字") },
                    onClick = {
                        copyToClipboard(item.text)
                        controller.toast("已复制", "success", 1600)
                        menuOpen = false
                    }
                )
            }
            if (item.text.isNotBlank() && item.kind in setOf(
                    ConversationItemKind.USER, ConversationItemKind.ASSISTANT, ConversationItemKind.REASONING
                )
            ) {
                DropdownMenuItem(
                    text = { Text("引用回复") },
                    onClick = {
                        controller.insertQuote(item.text)
                        menuOpen = false
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("关闭菜单") },
                onClick = { menuOpen = false }
            )
        }
    }
}

@Composable
private fun MessageItemBody(
    item: ConversationItem,
    sessionId: String,
    controller: DesktopAppController,
    palette: AppPalette,
    settings: DesktopSettings,
    time: String
) {
    when (item.kind) {
        ConversationItemKind.USER -> UserMessage(item, sessionId, controller, palette, time)
        ConversationItemKind.CONTEXT -> {
            if (settings.showContext) {
                ExpandableCard(
                    stateKey = item.id,
                    title = item.title.ifBlank { "上下文" },
                    palette = palette,
                    timeText = time
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectionContainer {
                            Text(item.text, color = palette.muted, fontSize = 12.sp, lineHeight = 19.sp)
                        }
                        AttachmentImages(sessionId, item.images, controller, palette)
                    }
                }
            }
        }
        ConversationItemKind.ASSISTANT -> AssistantMessage(item, sessionId, controller, palette, time)
        ConversationItemKind.REASONING -> {
            if (settings.showReasoning && item.text.isNotEmpty()) {
                ExpandableCard(
                    stateKey = item.id,
                    title = item.title.ifBlank { "思考过程" },
                    palette = palette,
                    isError = item.isError,
                    timeText = time
                ) {
                    MarkdownContent(
                        item.text,
                        palette,
                        fontSize = 13.sp,
                        color = palette.muted,
                        imageState = rememberMessageImageState(sessionId, controller)
                    )
                }
            }
        }
        ConversationItemKind.TOOL, ConversationItemKind.JSON_TOOL -> {
            ExpandableCard(
                stateKey = item.id,
                title = item.title.ifBlank { "工具调用" },
                palette = palette,
                isError = item.isError,
                dotColor = if (item.isError) palette.danger else palette.accent,
                trailingText = if (item.isError) "失败" else null,
                timeText = time
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("调用参数", palette)
                    SelectionContainer {
                        Text(
                            text = item.text.ifBlank { "（无参数）" },
                            color = palette.text,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                            fontFamily = MonoFont
                        )
                    }
                    AttachmentImages(sessionId, item.images, controller, palette)
                }
            }
        }
        ConversationItemKind.TOOL_RESULT -> {
            ExpandableCard(
                stateKey = item.id,
                title = item.title.ifBlank { "工具结果" },
                palette = palette,
                defaultExpanded = item.isError,
                isError = item.isError,
                dotColor = if (item.isError) palette.danger else palette.success,
                trailingText = if (item.isError) "失败" else "完成",
                timeText = time
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectionContainer {
                        Text(
                            text = item.text.ifBlank { "（无输出）" },
                            color = if (item.isError) palette.danger else palette.text,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                            fontFamily = MonoFont
                        )
                    }
                    AttachmentImages(sessionId, item.images, controller, palette)
                }
            }
        }
        ConversationItemKind.GENERATED_IMAGES -> {
            AttachmentImages(sessionId, item.images, controller, palette)
        }
        ConversationItemKind.STATUS, ConversationItemKind.SYSTEM -> {
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (item.isError) palette.dangerSoft else palette.surfaceHover)
                    .border(1.dp, if (item.isError) palette.danger.copy(alpha = 0.22f) else palette.border, shape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(6.dp).clip(CircleShape)
                        .background(if (item.isError) palette.danger else palette.accent)
                )
                Spacer(Modifier.width(8.dp))
                if (item.title.isNotBlank()) {
                    Text(
                        item.title,
                        color = if (item.isError) palette.danger else palette.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (item.text.isNotBlank()) Spacer(Modifier.width(8.dp))
                }
                if (item.text.isNotBlank()) {
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(item.text, color = palette.muted, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.width(8.dp))
                Text(time, color = palette.subtle, fontSize = 10.sp)
            }
        }
        else -> Unit
    }
}

@Composable
private fun UserMessage(
    item: ConversationItem,
    sessionId: String,
    controller: DesktopAppController,
    palette: AppPalette,
    time: String
) {
    if (item.text.isBlank() && item.images.isEmpty() && item.files.isEmpty()) return
    val shape = RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomEnd = 6.dp, bottomStart = 17.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 640.dp)) {
            Box(
                Modifier
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(palette.userBubbleStart, palette.userBubbleEnd)), shape)
                    .border(1.dp, palette.userBubbleBorder, shape)
                    .padding(horizontal = 15.dp, vertical = 11.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val parts = item.textParts
                    if (!parts.isNullOrEmpty() && parts.any { it.type == "quote" }) {
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                parts.forEach { part ->
                                    when (part.type) {
                                        "quote" -> Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                                            Box(
                                                Modifier.width(2.dp)
                                                    .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                                                    .background(Color.White.copy(alpha = 0.5f))
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                part.text,
                                                color = Color.White.copy(alpha = 0.82f),
                                                fontSize = 12.sp,
                                                lineHeight = 19.sp
                                            )
                                        }
                                        else -> Text(part.text, color = Color(0xFFF4F8FF), fontSize = 14.sp, lineHeight = 22.sp)
                                    }
                                }
                            }
                        }
                    } else if (item.text.isNotBlank()) {
                        SelectionContainer {
                            Text(item.text, color = Color(0xFFF4F8FF), fontSize = 14.sp, lineHeight = 22.sp)
                        }
                    }
                    AttachmentImages(sessionId, item.images, controller, palette)
                    FileChips(item.files, palette)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, start = 6.dp, end = 2.dp)) {
                Text(time, color = palette.subtle, fontSize = 10.sp)
                if (item.text.isNotBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "复制",
                        color = palette.subtle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                            copyToClipboard(item.text)
                            controller.toast("已复制", "success", 1600)
                        }.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    DeskIconButton(
                        DeskIcon.QUOTE,
                        palette,
                        onClick = { controller.insertQuote(item.text) },
                        size = 22.dp,
                        iconSize = 12.dp,
                        tint = palette.subtle
                    )
                }
            }
        }
    }
}

@Composable
private fun GenuiSegmentCard(segment: GenuiSegment, palette: AppPalette) {
    val stateText = when (segment.state) {
        GenuiSegmentState.STREAMING -> "生成中"
        GenuiSegmentState.READY -> "就绪"
        GenuiSegmentState.INVALID -> "无效"
    }
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        palette = palette,
        raised = true,
        shape = RoundedCornerShape(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskIconView(DeskIcon.LIST, palette.accent, size = 13.dp)
                Spacer(Modifier.width(7.dp))
                Text("交互式内容 · $stateText", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Tag("GenUI", palette, palette.accentSoft, palette.accent)
            }
            if (segment.fallbackMarkdown.isNotBlank()) {
                MarkdownContent(segment.fallbackMarkdown, palette, fontSize = 13.sp)
            } else if (segment.rawJson.isNotBlank()) {
                val pretty = remember(segment.rawJson) {
                    runCatching {
                        val element = desktopJson.parseToJsonElement(segment.rawJson)
                        desktopPrettyJson.encodeToString(JsonElement.serializer(), element)
                    }.getOrNull() ?: segment.rawJson
                }
                Text("桌面端暂不支持交互式渲染，以下为内容预览：", color = palette.subtle, fontSize = 10.sp)
                SelectionContainer {
                    Text(
                        pretty.take(4000),
                        color = palette.muted,
                        fontSize = 10.5.sp,
                        lineHeight = 16.sp,
                        fontFamily = MonoFont
                    )
                }
            } else {
                Text("正在生成交互式内容…", color = palette.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AssistantMessage(
    item: ConversationItem,
    sessionId: String,
    controller: DesktopAppController,
    palette: AppPalette,
    time: String
) {
    val streaming = item.title.contains("输出中") || item.title.contains("思考中")
    if (item.text.isBlank() && item.images.isEmpty() && item.files.isEmpty() && !streaming) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(palette.accentSoft)
                    .border(1.dp, palette.border, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                ResourceImage("brand/app-icon.png", Modifier.size(14.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                item.title.ifBlank { "DeepSeek" },
                color = if (item.isError) palette.danger else palette.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (item.isError) {
                Spacer(Modifier.width(8.dp))
                Tag("异常结束", palette, palette.dangerSoft, palette.danger)
            }
        }
        val segments = item.segments
        val imageState = rememberMessageImageState(sessionId, controller)
        if (!segments.isNullOrEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                segments.forEachIndexed { index, segment ->
                    when (segment) {
                        is MarkdownSegment -> if (segment.text.isNotBlank()) {
                            MarkdownContent(
                                segment.text,
                                palette,
                                fontSize = 14.sp,
                                streaming = streaming && index == segments.lastIndex,
                                imageState = imageState
                            )
                        }
                        is GenuiSegment -> GenuiSegmentCard(segment, palette)
                    }
                }
            }
        } else if (item.text.isNotBlank()) {
            MarkdownContent(item.text, palette, fontSize = 14.sp, streaming = streaming, imageState = imageState)
        } else if (streaming) {
            Text("正在生成回复…", color = palette.muted, fontSize = 13.sp)
        }
        AttachmentImages(sessionId, item.images, controller, palette)
        FileChips(item.files, palette)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(time, color = palette.subtle, fontSize = 10.sp)
            if (item.text.isNotBlank()) {
                Spacer(Modifier.width(4.dp))
                Text(
                    "复制",
                    color = palette.subtle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                        copyToClipboard(item.text)
                        controller.toast("已复制", "success", 1600)
                    }.padding(horizontal = 6.dp, vertical = 3.dp)
                )
                Spacer(Modifier.width(2.dp))
                DeskIconButton(
                    DeskIcon.QUOTE,
                    palette,
                    onClick = { controller.insertQuote(item.text) },
                    size = 22.dp,
                    iconSize = 12.dp,
                    tint = palette.subtle
                )
            }
        }
    }
}

@Composable
private fun rememberMessageImageState(sessionId: String, controller: DesktopAppController): MarkdownImageState =
    remember(sessionId, controller) {
        MarkdownImageState(
            bitmap = { source -> controller.markdownImageFor(sessionId, source) },
            failed = { source -> controller.markdownImageFailedFor(sessionId, source) },
            onRequest = { source -> controller.requestMarkdownImage(sessionId, source) },
            onClick = { bitmap -> controller.openImagePreview(bitmap) }
        )
    }

@Composable
fun AttachmentImages(
    sessionId: String,
    images: List<com.clarklevis.dsh.shared.protocol.GatewayImageAttachment>,
    controller: DesktopAppController,
    palette: AppPalette
) {
    if (images.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        images.take(4).forEachIndexed { index, image ->
            val key = "$sessionId:${image.attachmentId}"
            LaunchedEffect(key) { controller.requestAttachment(sessionId, image) }
            val bitmap = controller.images[key]
            val failed = controller.imageFailed[key] == true
            val ratio = if (image.height > 0) image.width.toFloat() / image.height else 1.6f
            val height = 150.dp
            val width = (150f * ratio).coerceIn(80f, 260f).dp
            val shape = RoundedCornerShape(11.dp)
            Box(
                Modifier
                    .size(width = width, height = height)
                    .clip(shape)
                    .background(palette.surfaceHover)
                    .border(1.dp, palette.border, shape),
                contentAlignment = Alignment.Center
            ) {
                when {
                    bitmap != null -> androidx.compose.foundation.Image(
                        bitmap = bitmap,
                        contentDescription = image.name ?: "图片",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(height)
                            .clickable { controller.openImageGallery(sessionId, images, index) }
                    )
                    failed -> Text("图片加载失败", color = palette.subtle, fontSize = 11.sp)
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 1.6.dp, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("正在加载图片…", color = palette.subtle, fontSize = 11.sp)
                    }
                }
                if (images.size > 1) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(99.dp))
                            .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("${index + 1}/${images.size}", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun FileChips(files: List<com.clarklevis.dsh.shared.protocol.PresentedFile>, palette: AppPalette) {
    if (files.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        files.forEach { file ->
            val label = file.name ?: file.path.takeIf { it.isNotBlank() } ?: file.attachmentId ?: return@forEach
            Row(
                Modifier.clip(RoundedCornerShape(9.dp)).background(palette.surfaceHover)
                    .border(1.dp, palette.border, RoundedCornerShape(9.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DeskIconView(DeskIcon.FOLDER, palette.accent, size = 12.dp)
                Spacer(Modifier.width(6.dp))
                Text(label, color = palette.muted, fontSize = 11.sp, maxLines = 1)
                if (file.bytes != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(formatBytes(file.bytes), color = palette.subtle, fontSize = 10.sp)
                }
            }
        }
    }
}
