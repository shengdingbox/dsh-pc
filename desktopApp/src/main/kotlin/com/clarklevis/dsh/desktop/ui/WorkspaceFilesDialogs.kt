package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.AppModal
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.platform.DesktopHtmlView
import com.clarklevis.dsh.desktop.platform.DesktopMediaController
import com.clarklevis.dsh.desktop.platform.DesktopPdfRenderer
import com.clarklevis.dsh.desktop.platform.MediaPlaybackState
import com.clarklevis.dsh.desktop.platform.WorkspaceFilePreview
import com.clarklevis.dsh.desktop.util.formatBytes
import com.clarklevis.dsh.shared.facade.CodeSyntaxHighlighting
import com.clarklevis.dsh.shared.facade.WorkspaceCodeDocument
import com.clarklevis.dsh.shared.protocol.GatewayDirectoryItem
import javafx.embed.swing.JFXPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/* ----------------------------- workspace directory browser ----------------------------- */

@Composable
fun WorkspaceDirectoryBrowser(controller: DesktopAppController, palette: AppPalette) {
    val state = controller.directoryBrowser
    var folderName by remember(state.path) { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DeskIconView(DeskIcon.FOLDER, palette.accent, size = 15.dp)
            Spacer(Modifier.width(7.dp))
            Text(
                state.path ?: state.home ?: "选择目录",
                color = palette.text,
                fontSize = 12.sp,
                fontFamily = MonoFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (state.crumbs.size > 1) {
                DescActionButton("上一级", palette) {
                    controller.browseDirectories(state.crumbs[state.crumbs.size - 2].path)
                }
            }
            Spacer(Modifier.width(6.dp))
            DescActionButton("刷新", palette) { controller.browseDirectories(state.path) }
        }
        if (state.crumbs.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                state.crumbs.forEachIndexed { index, crumb ->
                    if (index > 0) Text("/", color = palette.subtle, fontSize = 11.sp)
                    Text(
                        crumb.name,
                        color = if (index == state.crumbs.lastIndex) palette.text else palette.accent,
                        fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .clickable { controller.browseDirectories(crumb.path) }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
        val shape = RoundedCornerShape(12.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 230.dp).clip(shape)
                .background(palette.surfaceHover).border(1.dp, palette.border, shape)
                .verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            when {
                state.loading -> Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("正在读取目录…", color = palette.subtle, fontSize = 12.sp)
                }
                state.entries.none { it.kind == "directory" } -> Text(
                    "当前目录没有子文件夹",
                    color = palette.subtle,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
                else -> state.entries.filter { it.kind == "directory" }.forEach { entry ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .clickable { controller.browseDirectories(entry.path) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DeskIconView(DeskIcon.FOLDER, palette.accent, size = 13.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            entry.name,
                            color = palette.text,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            DeskTextField(
                value = folderName,
                onValueChange = { folderName = it },
                placeholder = "新建文件夹名称",
                palette = palette,
                modifier = Modifier.weight(1f),
                fontSize = 12
            )
            DeskButton(
                "新建文件夹",
                {
                    controller.createDirectoryInBrowser(folderName)
                    folderName = ""
                },
                palette,
                kind = DeskButtonKind.SECONDARY,
                height = 32.dp,
                enabled = !state.creatingDirectory && !state.creatingWorkspace && !state.loading
            )
        }
        if (state.creatingDirectory) Text("正在创建文件夹…", color = palette.subtle, fontSize = 11.sp)
        if (state.creatingWorkspace) Text("正在创建并注册工作区…", color = palette.subtle, fontSize = 11.sp)
        if (!state.createdDirectoryPath.isNullOrBlank()) {
            Text("已创建文件夹：${state.createdDirectoryPath}", color = palette.success, fontSize = 11.sp)
        }
        state.error?.let { Text(it, color = palette.danger, fontSize = 12.sp) }
    }
}

@Composable
private fun DescActionButton(text: String, palette: AppPalette, onClick: () -> Unit) {
    Text(
        text,
        color = palette.accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(7.dp)).clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    )
}

/* ----------------------------- workspace files dialog ----------------------------- */

@Composable
fun WorkspaceFilesDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.WorkspaceFiles) {
    DialogCard(palette, 980.dp) {
        DialogHeader("工作区文件", { controller.closeWorkspaceFiles() }, palette)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().height(560.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.width(310.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "目录：${controller.workspaceFiles.path.ifBlank { "." }}",
                            color = palette.muted,
                            fontSize = 12.sp,
                            fontFamily = MonoFont,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        DeskIconButton(
                            DeskIcon.REFRESH, palette,
                            onClick = { controller.refreshWorkspaceFiles() },
                            size = 28.dp, iconSize = 13.dp
                        )
                    }
                    val workspaceRoot = controller.workspaceRootForSession(modal.sessionId)
                    if (!workspaceRoot.isNullOrBlank()) {
                        WorkspaceNewFolderRow(controller, palette)
                    }
                    val fileState = controller.workspaceFiles
                    if (fileState.sessionId != modal.sessionId) {
                        Text("正在切换会话…", color = palette.subtle, fontSize = 12.sp)
                        return@Column
                    }
                    Box(
                        Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceHover).border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            when {
                                fileState.isLoading && fileState.entries.isEmpty() -> Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在加载目录…", color = palette.subtle, fontSize = 12.sp)
                                }
                                fileState.entries.isEmpty() -> Text(
                                    "目录为空",
                                    color = palette.subtle,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                                else -> fileState.entries.forEach { entry ->
                                    WorkspaceFileRow(controller, entry, palette)
                                }
                            }
                        }
                    }
                    fileState.lastError?.let { error ->
                        Text(controllerWorkspaceError(error), color = palette.danger, fontSize = 11.sp)
                    }
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(palette.border))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    WorkspaceFilePreviewPane(controller, palette, modal.sessionId)
                }
            }
        }
    }
}

@Composable
private fun WorkspaceNewFolderRow(controller: DesktopAppController, palette: AppPalette) {
    var folderName by remember(controller.workspaceFiles.path) { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DeskTextField(
            value = folderName,
            onValueChange = { folderName = it },
            placeholder = "新建文件夹名称",
            palette = palette,
            modifier = Modifier.weight(1f),
            fontSize = 12
        )
        DeskButton(
            "新建",
            {
                val name = folderName
                folderName = ""
                controller.createWorkspaceDirectory(name)
            },
            palette,
            kind = DeskButtonKind.SECONDARY,
            height = 32.dp,
            icon = DeskIcon.PLUS,
            enabled = folderName.isNotBlank()
        )
    }
}

private fun controllerWorkspaceError(code: String): String = when (code) {
    "file-download-open-invalid" -> "文件下载打开失败"
    "file-download-integrity-failed" -> "文件 SHA-256 校验失败"
    "file-list-unexpected" -> "目录响应异常"
    "file-download-path-invalid", "file-resolve-invalid", "file-entry-invalid", "file-list-path-invalid" -> "文件路径无效"
    "file-not-regular", "file-not-found", "error" -> "文件不存在或不可访问"
    else -> "加载失败：$code"
}

@Composable
private fun WorkspaceFileRow(controller: DesktopAppController, entry: GatewayDirectoryItem, palette: AppPalette) {
    val isDirectory = entry.kind == "directory"
    val selected = controller.workspaceFileOpening == entry.path ||
        controller.workspaceFilePreview?.path == entry.path ||
        controller.workspaceFileDownloading == entry.path
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) palette.accentSoft else Color.Transparent)
            .clickable { if (isDirectory) controller.openWorkspaceDirectory(entry) else controller.openWorkspaceFile(entry) }
            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DeskIconView(if (isDirectory) DeskIcon.FOLDER else DeskIcon.LIST, if (isDirectory) palette.accent else palette.muted, size = 13.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                entry.name + if (entry.hidden) "（隐藏）" else "",
                color = palette.text,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!isDirectory && entry.bytes != null) {
                Text(formatBytes(entry.bytes), color = palette.subtle, fontSize = 10.sp, maxLines = 1)
            }
        }
        if (!isDirectory) {
            Text(
                "下载",
                color = palette.accent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .clickable { controller.downloadWorkspaceFile(entry) }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun WorkspaceFilePreviewPane(controller: DesktopAppController, palette: AppPalette, sessionId: String) {
    val opening = controller.workspaceFileOpening
    val download = controller.workspaceFiles.activeDownload
    val preview = controller.workspaceFilePreview
    val error = controller.workspaceFilePreviewError
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxSize().clip(shape).background(palette.surfaceHover)
            .border(1.dp, palette.border, shape),
        contentAlignment = Alignment.Center
    ) {
        when {
            opening != null || (download != null && download.purpose == "preview") -> {
                val active = download?.takeIf { it.purpose == "preview" }
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val progress = when {
                        active == null || active.size <= 0 -> 0f
                        else -> (active.receivedBytes.toFloat() / active.size.toFloat()).coerceIn(0f, 1f)
                    }
                    Text(active?.name ?: opening.orEmpty(), color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.width(240.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(palette.surfaceRaised)) {
                        Box(Modifier.fillMaxWidth(progress).height(4.dp).clip(RoundedCornerShape(2.dp)).background(palette.accent))
                    }
                    Text(
                        if (active != null) "正在下载并校验 ${formatBytes(active.receivedBytes)} / ${formatBytes(active.size)}"
                        else "正在解析文件…",
                        color = palette.subtle,
                        fontSize = 11.sp
                    )
                    DeskButton("取消", { controller.cancelWorkspaceFilePreview() }, palette, kind = DeskButtonKind.GHOST, height = 28.dp)
                }
            }
            error != null -> Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DeskIconView(DeskIcon.WARN, palette.warning, size = 24.dp)
                Text("无法预览文件", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(error, color = palette.muted, fontSize = 12.sp)
                DeskButton("关闭", { controller.cancelWorkspaceFilePreview() }, palette, kind = DeskButtonKind.GHOST, height = 30.dp)
            }
            preview == null -> Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                DeskIconView(DeskIcon.FOLDER, palette.subtle, size = 26.dp)
                Text("选择左侧文件以预览或下载", color = palette.muted, fontSize = 13.sp)
                Text("支持代码高亮与行号、Markdown 预览切换、HTML 预览与图片；PDF/音视频可调用系统默认应用打开。", color = palette.subtle, fontSize = 11.sp)
            }
            else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(preview.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatBytes(preview.size)} · ${preview.mediaType} · ${preview.path}",
                            color = palette.subtle,
                            fontSize = 10.sp,
                            fontFamily = MonoFont,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DeskButton("系统应用打开", { controller.openWorkspacePreviewExternally() }, palette, kind = DeskButtonKind.GHOST, height = 28.dp)
                    Spacer(Modifier.width(4.dp))
                    DeskIconButton(DeskIcon.CLOSE, palette, onClick = { controller.cancelWorkspaceFilePreview() }, size = 26.dp, iconSize = 12.dp)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    WorkspacePreviewContent(preview, controller, palette, sessionId)
                }
            }
        }
    }
}

@Composable
private fun WorkspacePreviewContent(
    preview: WorkspaceFilePreview,
    controller: DesktopAppController,
    palette: AppPalette,
    sessionId: String
) {
    when (preview) {
        is WorkspaceFilePreview.Code -> CodePreviewContent(preview.document, palette)
        is WorkspaceFilePreview.Markdown -> MarkdownPreviewContent(preview, controller, palette, sessionId)
        is WorkspaceFilePreview.Html -> HtmlPreviewContent(preview, palette)
        is WorkspaceFilePreview.Pdf -> PdfPreviewContent(preview, controller, palette)
        is WorkspaceFilePreview.Media -> MediaPreviewContent(preview, palette)
        is WorkspaceFilePreview.Image -> Box(
            Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(10.dp)).background(palette.surfaceRaised)
                .clickable { controller.openImagePreview(preview.bitmap) },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = preview.bitmap,
                contentDescription = preview.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(6.dp)
            )
        }
        is WorkspaceFilePreview.External -> Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DeskIconView(
                when (preview.kind) {
                    "image" -> DeskIcon.IMAGE
                    else -> DeskIcon.FOLDER
                },
                palette.subtle,
                size = 28.dp
            )
            Text(preview.name, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("文件 · ${formatBytes(preview.size)}", color = palette.muted, fontSize = 12.sp)
            Text("桌面端内置预览不支持此格式，可使用系统默认应用打开。", color = palette.subtle, fontSize = 11.sp)
            DeskButton(
                "用系统默认应用打开",
                { controller.openWorkspacePreviewExternally() },
                palette,
                kind = DeskButtonKind.PRIMARY,
                icon = DeskIcon.LINK
            )
        }
    }
}

@Composable
private fun PdfPreviewContent(preview: WorkspaceFilePreview.Pdf, controller: DesktopAppController, palette: AppPalette) {
    val pageCount = remember(preview.path) { DesktopPdfRenderer.pageCount(preview.localFile) }
    var page by remember(preview.path) { mutableStateOf(0) }
    var bitmap by remember(preview.path) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(preview.path) { mutableStateOf(true) }
    LaunchedEffect(preview.path, page) {
        loading = true
        bitmap = withContext(Dispatchers.IO) { DesktopPdfRenderer.renderPage(preview.localFile, page) }
        loading = false
    }
    if (pageCount <= 0) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DeskIconView(DeskIcon.WARN, palette.warning, size = 26.dp)
            Text("无法解析 PDF 文档", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("可尝试使用系统默认应用打开。", color = palette.subtle, fontSize = 11.sp)
            DeskButton("用系统默认应用打开", { controller.openWorkspacePreviewExternally() }, palette, kind = DeskButtonKind.PRIMARY, icon = DeskIcon.LINK)
        }
        return
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeskButton("上一页", { if (page > 0) page -= 1 }, palette, kind = DeskButtonKind.SECONDARY, height = 28.dp, enabled = page > 0)
            DeskButton("下一页", { if (page < pageCount - 1) page += 1 }, palette, kind = DeskButtonKind.SECONDARY, height = 28.dp, enabled = page < pageCount - 1)
            Text("第 ${page + 1} / $pageCount 页", color = palette.muted, fontSize = 11.sp)
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(8.dp)).background(palette.surfaceRaised),
            contentAlignment = Alignment.Center
        ) {
            when {
                loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("正在渲染 PDF 页面…", color = palette.subtle, fontSize = 12.sp)
                }
                bitmap != null -> Image(
                    bitmap = bitmap!!,
                    contentDescription = "${preview.name} 第 ${page + 1} 页",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp)
                )
                else -> Text("PDF 页面渲染失败", color = palette.danger, fontSize = 12.sp)
            }
        }
    }
}

private fun formatPlaybackTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val minutes = total / 60
    val seconds = total % 60
    return "%02d:%02d".format(minutes, seconds)
}

@Composable
private fun MediaPreviewContent(preview: WorkspaceFilePreview.Media, palette: AppPalette) {
    val media = remember(preview.localFile) { DesktopMediaController(preview.localFile) }
    DisposableEffect(media) {
        media.start()
        onDispose { media.dispose() }
    }
    val state: MediaPlaybackState = media.state.value
    var scrubMs by remember(preview.localFile) { mutableStateOf<Long?>(null) }
    val videoPanel: JFXPanel? = if (preview.kind == "video") {
        remember(preview.localFile) { JFXPanel() }
    } else null
    LaunchedEffect(videoPanel) {
        if (videoPanel != null) media.bindPanel(videoPanel)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (preview.kind == "video") {
            val panel = videoPanel
            Box(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (panel != null) {
                    SwingPanel(
                        factory = { panel },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (state.error != null) {
                    Text(state.error, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                }
            }
        } else {
            Box(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp).clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceRaised),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(62.dp).clip(RoundedCornerShape(18.dp)).background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        DeskIconView(DeskIcon.PLAY, palette.accent, size = 26.dp)
                    }
                    Text(preview.name, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            state.error != null -> state.error
                            state.ready -> "音频 · ${formatBytes(preview.size)} · ${formatPlaybackTime(state.durationMs)}"
                            else -> "正在准备音频…"
                        },
                        color = if (state.error != null) palette.danger else palette.subtle,
                        fontSize = 11.5.sp
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DeskButton(
                if (state.playing) "暂停" else "播放",
                { media.togglePlay() },
                palette,
                kind = DeskButtonKind.PRIMARY,
                height = 32.dp,
                enabled = state.ready && state.error == null
            )
            Text(
                formatPlaybackTime(scrubMs ?: state.currentMs),
                color = palette.muted,
                fontSize = 11.sp,
                fontFamily = MonoFont
            )
            val total = state.durationMs.coerceAtLeast(1L)
            val position = ((scrubMs ?: state.currentMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
            Slider(
                value = position,
                onValueChange = { fraction ->
                    scrubMs = (fraction * total).toLong()
                },
                onValueChangeFinished = {
                    scrubMs?.let { media.seek(it) }
                    scrubMs = null
                },
                enabled = state.ready && state.durationMs > 0,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.border
                ),
                modifier = Modifier.weight(1f)
            )
            Text(formatPlaybackTime(state.durationMs), color = palette.subtle, fontSize = 11.sp, fontFamily = MonoFont)
        }
        if (state.error != null && preview.kind == "video") {
            Text(state.error, color = palette.danger, fontSize = 11.sp, modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
        }
    }
}

@Composable
private fun CodePreviewContent(document: WorkspaceCodeDocument, palette: AppPalette) {
    val lines = remember(document, palette.dark) { buildCodeLines(document, palette.dark) }
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(vertical).padding(8.dp)) {
        SelectionContainer {
            Column(Modifier.horizontalScroll(horizontal)) {
                lines.forEachIndexed { index, line ->
                    Row(Modifier.heightIn(min = 20.dp)) {
                        Text(
                            "${index + 1}",
                            color = palette.subtle,
                            fontSize = 11.sp,
                            fontFamily = MonoFont,
                            modifier = Modifier.width(44.dp).padding(end = 10.dp)
                        )
                        Text(
                            text = line,
                            color = palette.text,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            fontFamily = MonoFont,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private fun buildCodeLines(document: WorkspaceCodeDocument, dark: Boolean): List<AnnotatedString> {
    val text = document.text
    val tokens = document.tokens.sortedBy { it.start }
    val result = ArrayList<AnnotatedString>(document.lineCount)
    var lineStart = 0
    var tokenIndex = 0
    while (lineStart <= text.length) {
        val newline = text.indexOf('\n', lineStart)
        val lineEnd = if (newline < 0) text.length else newline
        while (tokenIndex < tokens.size && tokens[tokenIndex].endExclusive <= lineStart) tokenIndex++
        result += buildAnnotatedString {
            var cursor = lineStart
            var index = tokenIndex
            while (index < tokens.size && tokens[index].start < lineEnd) {
                val token = tokens[index]
                val start = maxOf(token.start, lineStart).coerceAtMost(lineEnd)
                val end = minOf(token.endExclusive, lineEnd).coerceAtLeast(start)
                if (start > cursor) append(text.substring(cursor, start))
                if (end > start) {
                    withStyle(SpanStyle(color = Color(CodeSyntaxHighlighting.color(token.kind, dark)))) {
                        append(text.substring(start, end))
                    }
                    cursor = end
                }
                index++
            }
            if (cursor < lineEnd) append(text.substring(cursor, lineEnd))
        }
        if (newline < 0) break
        lineStart = lineEnd + 1
    }
    return result
}

@Composable
private fun MarkdownPreviewContent(
    preview: WorkspaceFilePreview.Markdown,
    controller: DesktopAppController,
    palette: AppPalette,
    sessionId: String
) {
    var source by remember(preview.path, preview.name) { mutableStateOf(false) }
    val imageState = remember(sessionId, preview.path) {
        MarkdownImageState(
            bitmap = { source -> controller.workspacePreviewImageFor(sessionId, preview.path, source) },
            failed = { source -> controller.workspacePreviewImageFailedFor(sessionId, preview.path, source) },
            onRequest = { source -> controller.requestWorkspacePreviewImage(sessionId, preview.path, source) },
            onClick = { bitmap -> controller.openImagePreview(bitmap) }
        )
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeskButton("预览", { source = false }, palette, kind = if (!source) DeskButtonKind.SECONDARY else DeskButtonKind.GHOST, height = 26.dp)
            DeskButton("源码", { source = true }, palette, kind = if (source) DeskButtonKind.SECONDARY else DeskButtonKind.GHOST, height = 26.dp)
        }
        Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp)) {
            if (source) {
                SelectionContainer {
                    Text(
                        preview.text,
                        color = palette.text,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        fontFamily = MonoFont,
                        softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )
                }
            } else {
                MarkdownContent(preview.text, palette, fontSize = 13.sp, imageState = imageState)
            }
        }
    }
}

@Composable
private fun HtmlPreviewContent(preview: WorkspaceFilePreview.Html, palette: AppPalette) {
    val view = remember(preview.path, preview.html) { DesktopHtmlView(preview.html) }
    DisposableEffect(view) {
        onDispose { view.dispose() }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "内置 HTML 预览：支持内联脚本与样式，外部脚本、样式表与远程资源不会加载。",
            color = palette.subtle,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(start = 12.dp)
        )
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(8.dp))) {
            SwingPanel(
                factory = { view.panel },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/* ----------------------------- image gallery ----------------------------- */

@Composable
fun GalleryDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.Gallery) {
    val image = modal.images.getOrNull(modal.index) ?: return
    val key = "${modal.sessionId}:${image.attachmentId}"
    LaunchedEffect(key) { controller.requestAttachment(modal.sessionId, image) }
    val bitmap = controller.images[key]
    val failed = controller.imageFailed[key] == true
    DialogCard(palette, 920.dp) {
        DialogHeader(
            "${image.name ?: "图片"} · ${modal.index + 1}/${modal.images.size}",
            { controller.closeGallery() },
            palette
        )
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.fillMaxWidth().height(520.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    bitmap != null -> Image(
                        bitmap = bitmap,
                        contentDescription = image.name ?: "图片",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp)
                    )
                    failed -> Text("图片加载失败", color = palette.subtle, fontSize = 12.sp)
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("正在加载图片…", color = palette.subtle, fontSize = 12.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DeskButton(
                    "上一张",
                    { controller.moveGallery(-1) },
                    palette,
                    kind = DeskButtonKind.SECONDARY,
                    height = 32.dp,
                    enabled = modal.index > 0
                )
                Spacer(Modifier.width(8.dp))
                DeskButton(
                    "下一张",
                    { controller.moveGallery(1) },
                    palette,
                    kind = DeskButtonKind.SECONDARY,
                    height = 32.dp,
                    enabled = modal.index < modal.images.lastIndex
                )
                Spacer(Modifier.weight(1f))
                if (image.width > 0 && image.height > 0) {
                    Text("${image.width} × ${image.height} · ${formatBytes(image.bytes.toLong())}", color = palette.subtle, fontSize = 11.sp)
                }
            }
        }
    }
}

/* ----------------------------- session image gallery ----------------------------- */

@Composable
fun SessionGalleryDialog(controller: DesktopAppController, palette: AppPalette, modal: AppModal.SessionGallery) {
    DialogCard(palette, 920.dp) {
        DialogHeader("会话图片", { controller.closeModal() }, palette)
        val images = controller.sessionGalleryImages(modal.sessionId)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (images.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeskIconView(DeskIcon.IMAGE, palette.subtle, size = 28.dp)
                    Text("当前会话暂无可查看的图片", color = palette.muted, fontSize = 13.sp)
                    Text("已加载历史与实时消息中的图片附件会汇总到这里。", color = palette.subtle, fontSize = 11.sp)
                }
            } else {
                Text("共 ${images.size} 张图片 · 点击任意图片进入图库浏览", color = palette.subtle, fontSize = 11.sp)
                images.chunked(3).forEachIndexed { rowIndex, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { columnIndex, image ->
                            val index = rowIndex * 3 + columnIndex
                            SessionGalleryThumb(
                                controller = controller,
                                sessionId = modal.sessionId,
                                image = image,
                                palette = palette,
                                modifier = Modifier.weight(1f),
                                onClick = { controller.openSessionGalleryImage(index) }
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionGalleryThumb(
    controller: DesktopAppController,
    sessionId: String,
    image: com.clarklevis.dsh.shared.protocol.GatewayImageAttachment,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val key = "$sessionId:${image.attachmentId}"
    LaunchedEffect(key) { controller.requestAttachment(sessionId, image) }
    val bitmap = controller.images[key]
    val failed = controller.imageFailed[key] == true
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier.height(164.dp).clip(shape).background(palette.surfaceHover)
            .border(1.dp, palette.border, shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = image.name ?: "图片",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            failed -> Text("图片加载失败", color = palette.subtle, fontSize = 11.sp)
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = palette.accent, strokeWidth = 1.6.dp, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text("加载中…", color = palette.subtle, fontSize = 11.sp)
            }
        }
    }
}
