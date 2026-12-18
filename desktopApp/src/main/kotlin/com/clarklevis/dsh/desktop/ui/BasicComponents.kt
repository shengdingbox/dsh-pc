package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AmbientBackground(palette: AppPalette) {
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val background = Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom))
            val glow1Center = Offset(size.width * 0.80f, size.height * 0.02f)
            val glow1Radius = size.width * 0.60f
            val glow1 = Brush.radialGradient(
                colors = listOf(
                    if (palette.dark) Color.White.copy(alpha = 0.055f) else palette.accent.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = glow1Center,
                radius = glow1Radius
            )
            val glow2Center = Offset(size.width * 0.05f, size.height * 0.90f)
            val glow2Radius = size.width * 0.45f
            val glow2 = Brush.radialGradient(
                colors = listOf(
                    if (palette.dark) Color.White.copy(alpha = 0.025f) else palette.accentStrong.copy(alpha = 0.07f),
                    Color.Transparent
                ),
                center = glow2Center,
                radius = glow2Radius
            )
            val step = 28.dp.toPx()
            val canvasWidth = size.width
            val canvasHeight = size.height
            val points = buildList {
                var x = 0f
                while (x <= canvasWidth) {
                    var y = 0f
                    while (y <= canvasHeight) {
                        add(Offset(x, y))
                        y += step
                    }
                    x += step
                }
            }
            val dotColor = if (palette.dark) Color.White.copy(alpha = 0.07f) else palette.accent.copy(alpha = 0.07f)
            val dotStroke = 2.2.dp.toPx()
            onDrawBehind {
                drawRect(brush = background)
                drawCircle(brush = glow1, radius = glow1Radius, center = glow1Center)
                drawCircle(brush = glow2, radius = glow2Radius, center = glow2Center)
                drawPoints(points = points, pointMode = PointMode.Points, color = dotColor, strokeWidth = dotStroke, cap = StrokeCap.Round)
            }
        }
    )
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    palette: AppPalette,
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    raised: Boolean = false,
    borderColor: Color = palette.border,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (raised) palette.surfaceRaised else palette.surface)
            .border(1.dp, borderColor, shape)
            .padding(contentPadding),
        content = content
    )
}

enum class DeskButtonKind { PRIMARY, SECONDARY, GHOST, DANGER }

@Composable
fun DeskButton(
    text: String,
    onClick: () -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    kind: DeskButtonKind = DeskButtonKind.PRIMARY,
    enabled: Boolean = true,
    icon: DeskIcon? = null,
    height: Dp = 38.dp
) {
    val textColor = when (kind) {
        DeskButtonKind.PRIMARY -> palette.onAccent
        DeskButtonKind.SECONDARY -> palette.text
        DeskButtonKind.GHOST -> palette.muted
        DeskButtonKind.DANGER -> palette.danger
    }
    val shape = RoundedCornerShape(11.dp)
    val interaction = remember { MutableInteractionSource() }
    val background: Modifier = when (kind) {
        DeskButtonKind.PRIMARY -> Modifier.background(Brush.linearGradient(listOf(palette.accent, palette.accentStrong)), shape)
        DeskButtonKind.SECONDARY -> Modifier.background(palette.accentSoft, shape).border(1.dp, palette.accent.copy(alpha = 0.28f), shape)
        DeskButtonKind.GHOST -> Modifier.background(Color.Transparent, shape).border(1.dp, palette.border, shape)
        DeskButtonKind.DANGER -> Modifier.background(palette.dangerSoft, shape).border(1.dp, palette.danger.copy(alpha = 0.28f), shape)
    }
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .height(height)
            .clip(shape)
            .then(background)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                DeskIconView(icon, textColor, size = 14.dp)
                Spacer(Modifier.width(6.dp))
            }
            Text(text, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
fun DeskIconButton(
    icon: DeskIcon,
    palette: AppPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = palette.muted,
    size: Dp = 32.dp,
    iconSize: Dp = 16.dp,
    background: Color = Color.Transparent
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        DeskIconView(icon, tint, size = iconSize)
    }
}

@Composable
fun DeskSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, palette: AppPalette) {
    val shape = RoundedCornerShape(99.dp)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .width(42.dp)
            .height(24.dp)
            .clip(shape)
            .background(if (checked) palette.accent else palette.surfaceHover)
            .border(1.dp, if (checked) palette.accent else palette.borderStrong, shape)
            .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) }
    ) {
        Box(
            Modifier
                .offset(x = if (checked) 18.dp else 2.dp, y = 2.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(if (checked) Color.White else palette.muted)
        )
    }
}

@Composable
fun DeskTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    mono: Boolean = false,
    fontSize: Int = 13,
    leading: (@Composable () -> Unit)? = null,
    onPreviewKey: ((KeyEvent) -> Boolean)? = null,
    textModifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(11.dp)
    val interaction = remember { MutableInteractionSource() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = TextStyle(
            color = palette.text,
            fontSize = fontSize.sp,
            fontFamily = if (mono) MonoFont else FontFamily.SansSerif,
            lineHeight = (fontSize * 1.55f).sp
        ),
        cursorBrush = SolidColor(palette.accent),
        modifier = modifier
            .then(if (onPreviewKey != null) Modifier.onPreviewKeyEvent(onPreviewKey) else Modifier),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(palette.surfaceHover)
                    .border(1.dp, palette.border, shape)
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
            ) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(8.dp))
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            color = palette.subtle,
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * 1.55f).sp,
                            modifier = Modifier.padding(vertical = 0.dp)
                        )
                    }
                    Box(textModifier) { inner() }
                }
            }
        }
    )
}

@Composable
fun ExpandableCard(
    stateKey: Any,
    title: String,
    palette: AppPalette,
    defaultExpanded: Boolean = false,
    isError: Boolean = false,
    dotColor: Color? = null,
    trailingText: String? = null,
    timeText: String? = null,
    headerLeading: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var expanded by remember(stateKey) { mutableStateOf(defaultExpanded) }
    val shape = RoundedCornerShape(13.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surfaceHover)
            .border(1.dp, if (isError) palette.danger.copy(alpha = 0.3f) else palette.border, shape)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dotColor != null) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                Spacer(Modifier.width(7.dp))
            }
            if (headerLeading != null) {
                headerLeading()
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = if (expanded) "▾" else "▸",
                color = palette.subtle,
                fontSize = 11.sp,
                modifier = Modifier.width(14.dp)
            )
            Text(
                text = title,
                color = if (isError) palette.danger else palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (headerLeading == null) MonoFont else FontFamily.SansSerif,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (trailingText != null) {
                Text(trailingText, color = palette.subtle, fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
            }
            if (timeText != null) {
                Text(timeText, color = palette.subtle, fontSize = 11.sp)
            }
        }
        if (expanded) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            Box(Modifier.fillMaxWidth().padding(12.dp)) {
                content()
            }
        }
    }
}

@Composable
fun SectionLabel(text: String, palette: AppPalette, modifier: Modifier = Modifier) {
    Text(
        text,
        color = palette.subtle,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        modifier = modifier
    )
}

@Composable
fun VerticalScrollbarFade() {
    Spacer(Modifier.height(0.dp))
}

fun DrawScope.drawSoftDivider(color: Color) {
    drawRect(color = color, topLeft = Offset.Zero, size = size)
}
