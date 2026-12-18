package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.platform.DesktopSettings

@Immutable
data class AppPalette(
    val dark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceHover: Color,
    val border: Color,
    val borderStrong: Color,
    val text: Color,
    val muted: Color,
    val subtle: Color,
    val accent: Color,
    val accentStrong: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerSoft: Color,
    val successSoft: Color,
    val codeBg: Color,
    val codeHead: Color,
    val inlineCode: Color,
    val quoteBg: Color,
    val userBubbleStart: Color,
    val userBubbleEnd: Color,
    val userBubbleBorder: Color,
    val scrim: Color
)

val DarkPalette = AppPalette(
    dark = true,
    bgTop = Color(0xFF000000),
    bgBottom = Color(0xFF000000),
    surface = Color(0xFF101010).copy(alpha = 0.90f),
    surfaceRaised = Color(0xFF1A1A1A).copy(alpha = 0.96f),
    surfaceHover = Color(0xFFFFFFFF).copy(alpha = 0.07f),
    border = Color(0xFFFFFFFF).copy(alpha = 0.12f),
    borderStrong = Color(0xFFFFFFFF).copy(alpha = 0.24f),
    text = Color(0xFFF5F5F5),
    muted = Color(0xFFB3B3B3),
    subtle = Color(0xFF808080),
    accent = Color(0xFF6AA8FF),
    accentStrong = Color(0xFF4A8BF5),
    accentSoft = Color(0xFF5591FF).copy(alpha = 0.18f),
    onAccent = Color.White,
    success = Color(0xFF4AD78A),
    warning = Color(0xFFFFB84D),
    danger = Color(0xFFFF7585),
    dangerSoft = Color(0xFFFF697A).copy(alpha = 0.14f),
    successSoft = Color(0xFF46D78A).copy(alpha = 0.14f),
    codeBg = Color(0xFF0A0A0A).copy(alpha = 0.92f),
    codeHead = Color(0xFF1C1C1E),
    inlineCode = Color(0xFFFFFFFF).copy(alpha = 0.08f),
    quoteBg = Color(0xFFFFFFFF).copy(alpha = 0.05f),
    userBubbleStart = Color(0xFF333336),
    userBubbleEnd = Color(0xFF1F1F22),
    userBubbleBorder = Color(0xFFFFFFFF).copy(alpha = 0.16f),
    scrim = Color(0xFF000000).copy(alpha = 0.68f)
)

val LightPalette = AppPalette(
    dark = false,
    bgTop = Color(0xFFF4F8FD),
    bgBottom = Color(0xFFE5EFFA),
    surface = Color.White.copy(alpha = 0.80f),
    surfaceRaised = Color.White.copy(alpha = 0.95f),
    surfaceHover = Color(0xFF2E6BE6).copy(alpha = 0.08f),
    border = Color(0xFF285CA6).copy(alpha = 0.14f),
    borderStrong = Color(0xFF285CA6).copy(alpha = 0.28f),
    text = Color(0xFF0E1C2F),
    muted = Color(0xFF48617F),
    subtle = Color(0xFF7189A5),
    accent = Color(0xFF2E6BE6),
    accentStrong = Color(0xFF2158C8),
    accentSoft = Color(0xFF2E6BE6).copy(alpha = 0.11f),
    onAccent = Color.White,
    success = Color(0xFF17944A),
    warning = Color(0xFFC77A09),
    danger = Color(0xFFD63C4F),
    dangerSoft = Color(0xFFD63C4F).copy(alpha = 0.10f),
    successSoft = Color(0xFF17944A).copy(alpha = 0.10f),
    codeBg = Color(0xFFECF3FC).copy(alpha = 0.94f),
    codeHead = Color(0xFFE0EBF9).copy(alpha = 0.96f),
    inlineCode = Color(0xFF2E6BE6).copy(alpha = 0.10f),
    quoteBg = Color(0xFF2E6BE6).copy(alpha = 0.07f),
    userBubbleStart = Color(0xFF3D7CF0),
    userBubbleEnd = Color(0xFF255BC9),
    userBubbleBorder = Color(0xFF1E52BE).copy(alpha = 0.3f),
    scrim = Color(0xFF0F223D).copy(alpha = 0.36f)
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun resolvePalette(themeSetting: String): AppPalette {
    val dark = when (themeSetting) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    return if (dark) DarkPalette else LightPalette
}

fun appTypography(): Typography = Typography(
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
)

val MonoFont = FontFamily.Monospace
