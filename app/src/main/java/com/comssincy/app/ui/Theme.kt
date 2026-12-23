package com.comssincy.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val BgDark = Color(0xFF111413)
val SurfaceDark = Color(0xFF1B201E)
val SurfaceElevated = Color(0xFF29322E)
val BorderSubtle = Color(0xFF7D8B83)
val Accent = Color(0xFFA9D6BC)
val AccentGreen = Color(0xFF9BD8BC)
val AccentAmber = Color(0xFFEAC184)
val AccentRed = Color(0xFFFFA59A)
val TextPrimary = Color(0xFFF0F3EF)
val TextSecondary = Color(0xFFB6C1BA)

private val AppColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF042F2E),
    secondary = AccentGreen,
    onSecondary = Color(0xFF052E16),
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = AccentRed,
    outline = BorderSubtle
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, color = TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, color = TextSecondary),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = TextSecondary)
)

@Composable
fun ComssIncyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = AppTypography,
        content = content
    )
}
