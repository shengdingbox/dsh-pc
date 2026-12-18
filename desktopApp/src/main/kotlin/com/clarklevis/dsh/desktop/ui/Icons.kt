package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.platform.DesktopImages

enum class DeskIcon {
    PLUS, SEARCH, CHEVRON_DOWN, FOLDER, SEND, STOP, IMAGE, SETTINGS, REFRESH, CLOSE, COPY,
    EDIT, ARCHIVE, INFO, CHECK, WARN, LINK, PASTE, HOSTS, TRASH, MINUS, PIN, QUOTE, LIST, PAPERCLIP, PLAY, CLOCK
}

@Composable
fun DeskIconView(
    icon: DeskIcon,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.7f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * s, y * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = 1.7f) {
            drawLine(tint, p(x1, y1), p(x2, y2), strokeWidth = width * s, cap = StrokeCap.Round)
        }
        fun circle(cx: Float, cy: Float, r: Float, width: Float = 1.7f) {
            drawCircle(tint, radius = r * s, center = p(cx, cy), style = Stroke(width = width * s))
        }
        fun poly(vararg points: Float) {
            val path = Path()
            var i = 0
            while (i + 1 < points.size) {
                if (i == 0) path.moveTo(points[i] * s, points[i + 1] * s)
                else path.lineTo(points[i] * s, points[i + 1] * s)
                i += 2
            }
            drawPath(path, tint, style = stroke)
        }
        when (icon) {
            DeskIcon.PLUS -> {
                line(12f, 5f, 12f, 19f, 2f)
                line(5f, 12f, 19f, 12f, 2f)
            }
            DeskIcon.MINUS -> line(5f, 12f, 19f, 12f, 2f)
            DeskIcon.SEARCH -> {
                circle(11f, 11f, 7f)
                line(20f, 20f, 16.5f, 16.5f, 2f)
            }
            DeskIcon.CHEVRON_DOWN -> poly(6f, 9f, 12f, 15f, 18f, 9f)
            DeskIcon.FOLDER -> poly(3f, 7f, 3f, 19f, 21f, 19f, 21f, 9f, 12f, 9f, 10f, 6f, 3f, 6f, 3f, 7f)
            DeskIcon.SEND -> {
                line(12f, 19f, 12f, 5f, 2f)
                poly(6f, 11f, 12f, 5f, 18f, 11f)
            }
            DeskIcon.STOP -> drawRect(tint, topLeft = p(7f, 7f), size = androidx.compose.ui.geometry.Size(10f * s, 10f * s), style = Stroke(2f * s))
            DeskIcon.IMAGE -> {
                drawRoundRect(tint, topLeft = p(3f, 4f), size = androidx.compose.ui.geometry.Size(18f * s, 16f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * s), style = stroke)
                drawCircle(tint, radius = 1.5f * s, center = p(8.5f, 9.5f))
                poly(21f, 15f, 16f, 10.5f, 5f, 20f)
            }
            DeskIcon.SETTINGS -> {
                circle(12f, 12f, 3f)
                circle(12f, 12f, 7.5f)
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    val c = kotlin.math.cos(angle).toFloat()
                    val sn = kotlin.math.sin(angle).toFloat()
                    line(12f + c * 8f, 12f + sn * 8f, 12f + c * 10f, 12f + sn * 10f, 1.8f)
                }
            }
            DeskIcon.REFRESH -> {
                poly(20f, 11f, 15f, 6.5f, 9f, 6.5f, 4.5f, 10f, 4f, 13f)
                line(20f, 5f, 20f, 11f, 1.8f)
                line(16f, 11f, 20f, 11f, 1.8f)
                poly(4f, 13f, 9f, 17.5f, 15f, 17.5f, 19.5f, 14f, 20f, 11f)
                line(4f, 19f, 4f, 13f, 1.8f)
                line(8f, 13f, 4f, 13f, 1.8f)
            }
            DeskIcon.CLOSE -> {
                line(6f, 6f, 18f, 18f, 2f)
                line(18f, 6f, 6f, 18f, 2f)
            }
            DeskIcon.COPY -> {
                drawRoundRect(tint, topLeft = p(9f, 9f), size = androidx.compose.ui.geometry.Size(11f * s, 11f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * s), style = stroke)
                poly(5f, 15f, 5f, 5f, 6f, 5f, 15f, 5f)
            }
            DeskIcon.EDIT -> {
                poly(4f, 20f, 8f, 20f, 19f, 9f, 15f, 5f, 4f, 16f, 4f, 20f)
                line(13.5f, 6.5f, 17.5f, 10.5f, 1.8f)
            }
            DeskIcon.ARCHIVE -> {
                drawRoundRect(tint, topLeft = p(3f, 4f), size = androidx.compose.ui.geometry.Size(18f * s, 4f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * s), style = stroke)
                poly(5f, 8f, 5f, 19f, 19f, 19f, 19f, 8f)
                line(10f, 12f, 14f, 12f, 1.8f)
            }
            DeskIcon.INFO -> {
                circle(12f, 12f, 9f)
                line(12f, 11f, 12f, 16f, 2f)
                drawCircle(tint, radius = 1.1f * s, center = p(12f, 7.8f))
            }
            DeskIcon.CHECK -> poly(5f, 12.5f, 9.5f, 17f, 19f, 7.5f)
            DeskIcon.WARN -> {
                poly(12f, 3f, 21.5f, 20f, 2.5f, 20f, 12f, 3f)
                line(12f, 9f, 12f, 14f, 2f)
                drawCircle(tint, radius = 1.1f * s, center = p(12f, 17f))
            }
            DeskIcon.LINK -> {
                drawArc(tint, startAngle = -40f, sweepAngle = 220f, useCenter = false, topLeft = p(3f, 9f), size = androidx.compose.ui.geometry.Size(9f * s, 8f * s), style = stroke)
                drawArc(tint, startAngle = 140f, sweepAngle = 220f, useCenter = false, topLeft = p(12f, 7f), size = androidx.compose.ui.geometry.Size(9f * s, 8f * s), style = stroke)
                line(9f, 13f, 15f, 11f, 1.6f)
            }
            DeskIcon.PASTE -> {
                drawRoundRect(tint, topLeft = p(8f, 3f), size = androidx.compose.ui.geometry.Size(8f * s, 4f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * s), style = stroke)
                poly(8f, 5f, 5f, 5f, 5f, 21f, 19f, 21f, 19f, 5f, 16f, 5f)
            }
            DeskIcon.HOSTS -> {
                drawRoundRect(tint, topLeft = p(3f, 4f), size = androidx.compose.ui.geometry.Size(18f * s, 7f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * s), style = stroke)
                drawRoundRect(tint, topLeft = p(3f, 13f), size = androidx.compose.ui.geometry.Size(18f * s, 7f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * s), style = stroke)
                drawCircle(tint, radius = 1f * s, center = p(7f, 7.5f))
                drawCircle(tint, radius = 1f * s, center = p(7f, 16.5f))
            }
            DeskIcon.TRASH -> {
                line(4f, 7f, 20f, 7f, 1.8f)
                poly(9f, 7f, 9f, 5f, 15f, 5f, 15f, 7f)
                poly(6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f)
                line(10f, 11f, 10f, 16f, 1.6f)
                line(14f, 11f, 14f, 16f, 1.6f)
            }
            DeskIcon.PIN -> {
                line(12f, 3f, 12f, 21f, 1.8f)
                poly(12f, 5f, 19f, 8f, 12f, 11f)
            }
            DeskIcon.QUOTE -> {
                drawRoundRect(tint, topLeft = p(5f, 9f), size = androidx.compose.ui.geometry.Size(4f * s, 8f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.6f * s))
                drawRoundRect(tint, topLeft = p(15f, 9f), size = androidx.compose.ui.geometry.Size(4f * s, 8f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.6f * s))
            }
            DeskIcon.LIST -> {
                drawCircle(tint, radius = 1.2f * s, center = p(6f, 7f))
                drawCircle(tint, radius = 1.2f * s, center = p(6f, 12f))
                drawCircle(tint, radius = 1.2f * s, center = p(6f, 17f))
                line(10f, 7f, 19f, 7f, 1.7f)
                line(10f, 12f, 19f, 12f, 1.7f)
                line(10f, 17f, 19f, 17f, 1.7f)
            }
            DeskIcon.PAPERCLIP -> {
                poly(
                    10f, 7f, 10f, 16f, 11f, 18f, 13f, 18f, 14.5f, 16f, 14.5f, 5.5f,
                    13.5f, 3.5f, 11f, 3.5f, 9.5f, 5.5f, 9.5f, 15f, 10.5f, 16f, 11.5f, 15f, 11.5f, 7f
                )
            }
            DeskIcon.PLAY -> poly(8f, 5f, 19f, 12f, 8f, 19f, 8f, 5f)
            DeskIcon.CLOCK -> {
                circle(12f, 12f, 8.5f)
                line(12f, 7f, 12f, 12f, 1.8f)
                line(12f, 12f, 15.5f, 14f, 1.8f)
            }
        }
    }
}

@Composable
fun ResourceImage(path: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit): ImageBitmap? {
    val bitmap = remember(path) {
        DesktopImages.loadResource(path)?.let { DesktopImages.decode(it) }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = modifier, contentScale = contentScale)
    }
    return bitmap
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Tag(text: String, palette: AppPalette, background: Color, foreground: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(99.dp)).background(background).padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = foreground, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif, lineHeight = 12.sp)
    }
}

@Composable
fun BrandBadge(palette: AppPalette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.clip(RoundedCornerShape(5.dp)).background(palette.text).padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text("DESKTOP", color = if (palette.dark) Color(0xFF06111F) else Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
        }
        Spacer(Modifier.width(4.dp))
    }
}
