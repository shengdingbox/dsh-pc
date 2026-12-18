package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import com.clarklevis.dsh.desktop.util.copyToClipboard
import com.clarklevis.dsh.desktop.util.pickSaveFile
import com.clarklevis.dsh.shared.facade.CodeSyntaxHighlighting
import com.clarklevis.dsh.shared.facade.MarkdownTableExport
import kotlinx.coroutines.delay
import java.io.File

sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class Image(val alt: String, val src: String) : MdBlock
    data class ListBlock(val ordered: Boolean, val start: Int, val items: List<MdListItem>) : MdBlock
    data class Quote(val blocks: List<MdBlock>) : MdBlock
    data class Table(val headers: List<String>, val aligns: List<Int>, val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

data class MdListItem(val task: Boolean?, val text: String)

private val FENCE_REGEX = Regex("^\\s{0,3}(`{3,}|~{3,})\\s*([\\w.+#-]*)\\s*$")
private val HEADING_REGEX = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$")
private val RULE_REGEX = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")
private val LIST_REGEX = Regex("^\\s{0,3}([-*+]|\\d+[.)])\\s+(.*)$")
private val TABLE_SEPARATOR_CELL = Regex("^:?-{2,}:?$")
private val IMAGE_LINE_REGEX = Regex("^\\s*!\\[([^\\]]*)]\\((\\S+?)(?:\\s+\"[^\"]*\")?\\)\\s*$")

internal fun parseMarkdownImageLine(line: String): MdBlock.Image? {
    val match = IMAGE_LINE_REGEX.find(line) ?: return null
    return MdBlock.Image(match.groupValues[1], match.groupValues[2])
}

fun parseMarkdown(markdown: String): List<MdBlock> {
    val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n")
    return parseBlocks(lines, 0)
}

private fun parseBlocks(lines: List<String>, depth: Int): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    var index = 0
    while (index < lines.size) {
        val line = lines[index]
        if (line.isBlank()) {
            index += 1
            continue
        }
        val fence = FENCE_REGEX.find(line)
        if (fence != null) {
            val marker = fence.groupValues[1]
            val language = fence.groupValues[2]
            val body = mutableListOf<String>()
            index += 1
            while (index < lines.size) {
                val close = FENCE_REGEX.find(lines[index])
                if (close != null && close.groupValues[2].isEmpty() &&
                    close.groupValues[1][0] == marker[0] && close.groupValues[1].length >= marker.length
                ) {
                    index += 1
                    break
                }
                body.add(lines[index])
                index += 1
            }
            while (body.isNotEmpty() && body.last().isEmpty()) body.removeAt(body.size - 1)
            out.add(MdBlock.Code(language, body.joinToString("\n")))
            continue
        }
        val heading = HEADING_REGEX.find(line)
        if (heading != null) {
            out.add(MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2]))
            index += 1
            continue
        }
        if (RULE_REGEX.matches(line)) {
            out.add(MdBlock.Rule)
            index += 1
            continue
        }
        val imageLine = parseMarkdownImageLine(line)
        if (imageLine != null) {
            out.add(imageLine)
            index += 1
            continue
        }
        if (Regex("^\\s{0,3}>\\s?").containsMatchIn(line)) {
            val quoteLines = mutableListOf<String>()
            while (index < lines.size && Regex("^\\s{0,3}>\\s?").containsMatchIn(lines[index])) {
                quoteLines.add(lines[index].replace(Regex("^\\s{0,3}>\\s?"), ""))
                index += 1
            }
            val inner = if (depth < 3) parseBlocks(quoteLines, depth + 1) else listOf(MdBlock.Paragraph(quoteLines.joinToString("\n")))
            out.add(MdBlock.Quote(inner))
            continue
        }
        if (line.contains('|') && index + 1 < lines.size && isTableSeparator(lines[index + 1])) {
            val headers = parseTableRow(line)
            val separator = parseTableRow(lines[index + 1])
            if (headers.isNotEmpty() && headers.size == separator.size) {
                val aligns = separator.map {
                    val cell = it.trim()
                    when {
                        cell.startsWith(":") && cell.endsWith(":") -> 1
                        cell.endsWith(":") -> 2
                        else -> 0
                    }
                }
                index += 2
                val rows = mutableListOf<List<String>>()
                while (index < lines.size && lines[index].isNotBlank() && lines[index].contains('|')) {
                    rows.add(parseTableRow(lines[index]))
                    index += 1
                }
                out.add(MdBlock.Table(headers, aligns, rows))
                continue
            }
        }
        val listMatch = LIST_REGEX.find(line)
        if (listMatch != null) {
            val ordered = listMatch.groupValues[1].first().isDigit()
            val start = if (ordered) listMatch.groupValues[1].takeWhile { it.isDigit() }.toIntOrNull() ?: 1 else 1
            val items = mutableListOf<MdListItem>()
            while (index < lines.size) {
                val match = LIST_REGEX.find(lines[index]) ?: break
                if (match.groupValues[1].first().isDigit() != ordered) break
                var content = match.groupValues[2]
                var task: Boolean? = null
                val taskMatch = Regex("^\\[([ xX])]\\s+(.*)$").find(content)
                if (taskMatch != null) {
                    task = taskMatch.groupValues[1].lowercase() == "x"
                    content = taskMatch.groupValues[2]
                }
                index += 1
                while (index < lines.size) {
                    val next = lines[index]
                    if (next.isBlank() || !Regex("^\\s{2,}\\S").containsMatchIn(next) || LIST_REGEX.matches(next.trim())) break
                    content += "\n" + next.trim()
                    index += 1
                }
                items.add(MdListItem(task, content))
            }
            out.add(MdBlock.ListBlock(ordered, start, items))
            continue
        }
        val paragraph = mutableListOf(line)
        index += 1
        while (index < lines.size) {
            val next = lines[index]
            if (next.isBlank() || isBlockStart(next)) break
            if (next.contains('|') && index + 1 < lines.size && isTableSeparator(lines[index + 1])) break
            paragraph.add(next)
            index += 1
        }
        appendParagraphWithImages(paragraph.joinToString("\n"), out)
    }
    return out
}

private val INLINE_IMAGE_REGEX = Regex("!\\[([^\\]]*)]\\((\\S+?)(?:\\s+\"[^\"]*\")?\\)")

private fun appendParagraphWithImages(text: String, out: MutableList<MdBlock>) {
    val matches = INLINE_IMAGE_REGEX.findAll(text).toList()
    if (matches.isEmpty()) {
        out.add(MdBlock.Paragraph(text))
        return
    }
    var cursor = 0
    for (match in matches) {
        val before = text.substring(cursor, match.range.first).trim()
        if (before.isNotEmpty()) out.add(MdBlock.Paragraph(before))
        out.add(MdBlock.Image(match.groupValues[1], match.groupValues[2]))
        cursor = match.range.last + 1
    }
    val rest = text.substring(cursor).trim()
    if (rest.isNotEmpty()) out.add(MdBlock.Paragraph(rest))
}

private fun isBlockStart(line: String): Boolean =
    FENCE_REGEX.containsMatchIn(line) ||
        HEADING_REGEX.containsMatchIn(line) ||
        RULE_REGEX.matches(line) ||
        IMAGE_LINE_REGEX.matches(line) ||
        Regex("^\\s{0,3}>\\s?").containsMatchIn(line) ||
        LIST_REGEX.containsMatchIn(line)

private fun isTableSeparator(line: String): Boolean {
    if (!line.contains('-') || !line.contains('|')) return false
    val cells = parseTableRow(line)
    return cells.isNotEmpty() && cells.all { TABLE_SEPARATOR_CELL.matches(it.replace(" ", "")) }
}

private fun parseTableRow(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith("|")) trimmed = trimmed.removePrefix("|")
    if (trimmed.endsWith("|")) trimmed = trimmed.removeSuffix("|")
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var escaped = false
    for (char in trimmed) {
        when {
            escaped -> {
                if (char != '|') current.append('\\')
                current.append(char)
                escaped = false
            }
            char == '\\' -> escaped = true
            char == '|' -> {
                cells.add(current.toString().trim())
                current.clear()
            }
            else -> current.append(char)
        }
    }
    if (escaped) current.append('\\')
    cells.add(current.toString().trim())
    return cells
}

private fun safeUrl(raw: String): String? {
    val url = raw.trim()
    return if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true) ||
        url.startsWith("mailto:", ignoreCase = true)
    ) url else null
}

private fun buildInline(text: String, palette: AppPalette, baseWeight: FontWeight = FontWeight.Normal, baseItalic: Boolean = false): AnnotatedString {
    val builder = AnnotatedString.Builder()
    appendInline(builder, text, palette, baseWeight, baseItalic)
    return builder.toAnnotatedString()
}

private fun appendInline(
    builder: AnnotatedString.Builder,
    text: String,
    palette: AppPalette,
    weight: FontWeight,
    italic: Boolean
) {
    var index = 0
    val normalStyle = SpanStyle(fontWeight = weight, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal)
    builder.withStyle(normalStyle) {
        while (index < text.length) {
            val char = text[index]
            if (char == '`') {
                val close = text.indexOf('`', index + 1)
                if (close > index + 1) {
                    withStyle(SpanStyle(fontFamily = MonoFont, background = palette.inlineCode, color = palette.text)) {
                        append(text.substring(index + 1, close))
                    }
                    index = close + 1
                    continue
                }
            }
            if (text.startsWith("**", index) || text.startsWith("__", index)) {
                val marker = text.substring(index, index + 2)
                val close = text.indexOf(marker, index + 2)
                if (close > index + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendInline(this, text.substring(index + 2, close), palette, FontWeight.Bold, italic)
                    }
                    index = close + 2
                    continue
                }
            }
            if (text.startsWith("~~", index)) {
                val close = text.indexOf("~~", index + 2)
                if (close > index + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendInline(this, text.substring(index + 2, close), palette, weight, italic)
                    }
                    index = close + 2
                    continue
                }
            }
            if (char == '*') {
                val close = text.indexOf('*', index + 1)
                if (close > index + 1 && text.getOrNull(index + 1) != '*') {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendInline(this, text.substring(index + 1, close), palette, weight, true)
                    }
                    index = close + 1
                    continue
                }
            }
            if (char == '[') {
                val closeBracket = text.indexOf("](", index + 1)
                if (closeBracket > index + 1) {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(index + 1, closeBracket)
                        val url = safeUrl(text.substring(closeBracket + 2, closeParen))
                        if (url != null) {
                            val link = LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(color = palette.accent, textDecoration = TextDecoration.Underline)
                                )
                            )
                            withLink(link) {
                                appendInline(this, label, palette, weight, italic)
                            }
                        } else {
                            appendInline(this, label, palette, weight, italic)
                        }
                        index = closeParen + 1
                        continue
                    }
                }
            }
            if ((text.startsWith("http://", index) || text.startsWith("https://", index)) &&
                (index == 0 || text[index - 1].isWhitespace() || text[index - 1] == '(')
            ) {
                var end = index
                while (end < text.length && !text[end].isWhitespace() && text[end] != ')' && text[end] != '<' && text[end] != '>') end += 1
                var url = text.substring(index, end).trimEnd('.', ',', ';', ':', '。', '，')
                if (url.endsWith("]")) url = url.trimEnd(']')
                if (url.length > 8) {
                    val link = LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(color = palette.accent, textDecoration = TextDecoration.Underline)
                        )
                    )
                    withLink(link) { append(url) }
                    index += url.length
                    continue
                }
            }
            append(char)
            index += 1
        }
    }
}

data class MarkdownImageState(
    val bitmap: (String) -> ImageBitmap?,
    val failed: (String) -> Boolean = { false },
    val onRequest: (String) -> Unit = {},
    val onClick: (ImageBitmap) -> Unit = {}
)

@Composable
fun MarkdownContent(
    text: String,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    color: Color = palette.text,
    streaming: Boolean = false,
    imageState: MarkdownImageState? = null
) {
    val blocks = remember(text) { parseMarkdown(text) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RenderBlocks(blocks, palette, fontSize, color, imageState)
            }
        }
        if (streaming) {
            Text("▍", color = palette.accent, fontSize = fontSize, lineHeight = fontSize * 1.2f)
        }
    }
}

@Composable
private fun RenderBlocks(
    blocks: List<MdBlock>,
    palette: AppPalette,
    fontSize: TextUnit,
    color: Color,
    imageState: MarkdownImageState?
) {
    for (block in blocks) {
        when (block) {
            is MdBlock.Heading -> {
                val size = when (block.level) {
                    1 -> fontSize * 1.5f
                    2 -> fontSize * 1.32f
                    3 -> fontSize * 1.18f
                    else -> fontSize * 1.06f
                }
                InlineText(
                    text = block.text,
                    palette = palette,
                    style = TextStyle(color = palette.text, fontSize = size, lineHeight = size * 1.35f, fontWeight = FontWeight.Bold)
                )
            }
            is MdBlock.Paragraph -> InlineText(
                text = block.text,
                palette = palette,
                style = TextStyle(color = color, fontSize = fontSize, lineHeight = fontSize * 1.72f)
            )
            is MdBlock.Code -> CodeBlock(block.language, block.code, palette, fontSize)
            is MdBlock.Image -> MarkdownImageBlock(block, palette, imageState)
            is MdBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                block.items.forEachIndexed { itemIndex, item ->
                    Row(verticalAlignment = Alignment.Top) {
                        if (item.task != null) {
                            Box(
                                Modifier.padding(top = 3.dp).size(14.dp).clip(RoundedCornerShape(4.dp))
                                    .background(if (item.task) palette.successSoft else Color.Transparent)
                                    .border(1.dp, if (item.task) palette.success else palette.borderStrong, RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.task) Text("✓", color = palette.success, fontSize = 9.sp, lineHeight = 10.sp)
                            }
                        } else {
                            Text(
                                if (block.ordered) "${block.start + itemIndex}." else "•",
                                color = palette.subtle,
                                fontSize = fontSize,
                                lineHeight = fontSize * 1.72f,
                                modifier = Modifier.width(if (block.ordered) 24.dp else 16.dp)
                            )
                        }
                        Spacer(Modifier.width(if (item.task != null) 6.dp else 0.dp))
                        InlineText(
                            text = item.text,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            style = TextStyle(color = color, fontSize = fontSize, lineHeight = fontSize * 1.72f)
                        )
                    }
                }
            }
            is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(palette.accent))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RenderBlocks(block.blocks, palette, fontSize, palette.muted, imageState)
                }
            }
            is MdBlock.Table -> TableBlock(block, palette, fontSize, color)
            MdBlock.Rule -> Box(Modifier.fillMaxWidth().height(1.dp).background(palette.borderStrong))
        }
    }
}

@Composable
private fun InlineText(
    text: String,
    palette: AppPalette,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val annotated = remember(text, palette) { buildInline(text, palette) }
    Text(text = annotated, style = style, modifier = modifier)
}

@Composable
private fun MarkdownImageBlock(block: MdBlock.Image, palette: AppPalette, imageState: MarkdownImageState?) {
    if (imageState == null) {
        Text(
            "图片：${block.alt.ifBlank { block.src }}",
            color = palette.subtle,
            fontSize = 12.sp
        )
        return
    }
    LaunchedEffect(block.src) { imageState.onRequest(block.src) }
    val bitmap = imageState.bitmap(block.src)
    val failed = imageState.failed(block.src)
    val shape = RoundedCornerShape(12.dp)
    when {
        bitmap != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.widthIn(max = 420.dp).clip(shape).border(1.dp, palette.border, shape)
                    .clickable { imageState.onClick(bitmap) }
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = block.alt.ifBlank { "图片" },
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.widthIn(max = 420.dp)
                )
            }
            if (block.alt.isNotBlank()) {
                Text(block.alt, color = palette.subtle, fontSize = 10.5.sp)
            }
        }
        failed -> Box(
            Modifier.widthIn(max = 420.dp).clip(shape).background(palette.surfaceHover)
                .border(1.dp, palette.border, shape).padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text("图片加载失败：${block.alt.ifBlank { block.src }}", color = palette.subtle, fontSize = 11.sp)
        }
        else -> Box(
            Modifier.widthIn(max = 320.dp).clip(shape).background(palette.surfaceHover)
                .border(1.dp, palette.border, shape).padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = palette.accent, strokeWidth = 1.6.dp, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(7.dp))
                Text("正在加载图片…", color = palette.subtle, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun CodeBlock(language: String, code: String, palette: AppPalette, fontSize: TextUnit) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    val highlighted = remember(code, language, palette.dark) {
        highlightCode(code, language.takeIf { it.isNotBlank() }, palette.dark)
    }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(palette.codeBg).border(1.dp, palette.border, shape)
    ) {
        Row(
            Modifier.fillMaxWidth().background(palette.codeHead).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(language.ifBlank { "text" }, color = palette.muted, fontSize = 10.sp, fontFamily = MonoFont)
            Spacer(Modifier.weight(1f))
            Text(
                if (copied) "已复制" else "复制",
                color = if (copied) palette.success else palette.subtle,
                fontSize = 10.sp,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                    copyToClipboard(code)
                    copied = true
                }.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
        Text(
            text = highlighted,
            color = palette.text,
            fontFamily = MonoFont,
            fontSize = (fontSize.value * 0.88f).sp,
            lineHeight = (fontSize.value * 1.58f).sp,
            softWrap = false,
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)
        )
    }
}

private fun highlightCode(code: String, language: String?, dark: Boolean): AnnotatedString {
    val tokens = runCatching { CodeSyntaxHighlighting.highlight(code, language) }.getOrDefault(emptyList())
    if (tokens.isEmpty()) return AnnotatedString(code)
    return buildAnnotatedString {
        var cursor = 0
        tokens.sortedBy { it.start }.forEach { token ->
            val start = token.start.coerceIn(0, code.length)
            val end = token.endExclusive.coerceIn(start, code.length)
            if (start < cursor) return@forEach
            if (start > cursor) append(code.substring(cursor, start))
            val color = Color(CodeSyntaxHighlighting.color(token.kind, dark))
            withStyle(SpanStyle(color = color)) { append(code.substring(start, end)) }
            cursor = end
        }
        if (cursor < code.length) append(code.substring(cursor))
    }
}

@Composable
private fun TableAction(text: String, palette: AppPalette, onClick: () -> Unit) {
    Text(
        text,
        color = palette.muted,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp)
    )
}

@Composable
private fun TableBlock(block: MdBlock.Table, palette: AppPalette, fontSize: TextUnit, color: Color) {
    var fullscreen by remember(block) { mutableStateOf(false) }
    var feedback by remember(block) { mutableStateOf<String?>(null) }
    val rows = remember(block) { listOf(block.headers) + block.rows }
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(1500)
            feedback = null
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, palette.border, shape)) {
        Row(
            Modifier.fillMaxWidth().background(palette.surfaceHover).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("表格 · ${block.rows.size} 行 × ${block.headers.size} 列", color = palette.subtle, fontSize = 10.sp)
            Spacer(Modifier.weight(1f))
            feedback?.let {
                Text(it, color = palette.success, fontSize = 10.sp)
                Spacer(Modifier.width(6.dp))
            }
            TableAction("全屏", palette) { fullscreen = true }
            TableAction("导出 CSV", palette) {
                val file = pickSaveFile("table.csv")
                if (file != null) {
                    val ok = runCatching { file.writeText(MarkdownTableExport.csv(rows), Charsets.UTF_8) }.isSuccess
                    feedback = if (ok) "已导出" else "导出失败"
                }
            }
            TableAction("复制", palette) {
                copyToClipboard(MarkdownTableExport.plainText(rows))
                feedback = "已复制"
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        TableGrid(block, palette, fontSize, color)
    }
    if (fullscreen) {
        DialogWindow(
            onCloseRequest = { fullscreen = false },
            state = rememberDialogState(width = 1120.dp, height = 760.dp),
            title = "表格预览"
        ) {
            Box(Modifier.fillMaxSize().background(palette.surfaceRaised)) {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "表格预览（${block.rows.size} 行 × ${block.headers.size} 列）",
                            color = palette.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        DeskButton(
                            "导出 CSV",
                            {
                                val file = pickSaveFile("table.csv")
                                if (file != null) {
                                    val ok = runCatching { file.writeText(MarkdownTableExport.csv(rows), Charsets.UTF_8) }.isSuccess
                                    feedback = if (ok) "已导出" else "导出失败"
                                }
                            },
                            palette,
                            kind = DeskButtonKind.SECONDARY,
                            height = 30.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        DeskButton("关闭", { fullscreen = false }, palette, kind = DeskButtonKind.GHOST, height = 30.dp)
                    }
                    Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                        TableGrid(
                            block,
                            palette,
                            fontSize,
                            color,
                            Modifier.fillMaxWidth().clip(shape).border(1.dp, palette.border, shape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TableGrid(
    block: MdBlock.Table,
    palette: AppPalette,
    fontSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier
) {
    val columnCount = block.headers.size
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val baseWidths: List<Dp> = (0 until columnCount).map { column ->
            val headerLength = block.headers.getOrNull(column)?.length ?: 0
            val maxCell = block.rows.maxOfOrNull { (it.getOrNull(column) ?: "").length } ?: 0
            val chars = maxOf(headerLength, maxCell).coerceIn(5, 36)
            (chars * 8 + 26).coerceIn(84, 300).dp
        }
        val totalBase = baseWidths.fold(0.dp) { acc, width -> acc + width }
        val extras = maxWidth - totalBase
        val widths: List<Dp> = if (extras > 0.dp && totalBase > 0.dp) {
            baseWidths.map { width -> width + extras * (width.value / totalBase.value) }
        } else baseWidths
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.background(palette.surfaceHover)) {
                block.headers.forEachIndexed { column, cell ->
                    val align = when (block.aligns.getOrNull(column) ?: 0) {
                        1 -> androidx.compose.ui.text.style.TextAlign.Center
                        2 -> androidx.compose.ui.text.style.TextAlign.End
                        else -> androidx.compose.ui.text.style.TextAlign.Start
                    }
                    Box(Modifier.width(widths[column]).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = buildInline(cell, palette, FontWeight.SemiBold),
                            color = palette.muted,
                            fontSize = (fontSize.value * 0.86f).sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = align,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            block.rows.forEach { row ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                Row {
                    for (column in 0 until columnCount) {
                        val cell = row.getOrElse(column) { "" }
                        val align = when (block.aligns.getOrNull(column) ?: 0) {
                            1 -> androidx.compose.ui.text.style.TextAlign.Center
                            2 -> androidx.compose.ui.text.style.TextAlign.End
                            else -> androidx.compose.ui.text.style.TextAlign.Start
                        }
                        Box(Modifier.width(widths[column]).padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = buildInline(cell, palette),
                                color = color,
                                fontSize = (fontSize.value * 0.88f).sp,
                                lineHeight = (fontSize.value * 1.45f).sp,
                                textAlign = align,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
