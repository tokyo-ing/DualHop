package com.comssincy.app.ui

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.comssincy.app.model.ThemeMode

@Immutable
data class DualHopStatusColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color
)

private val DarkStatusColors = DualHopStatusColors(
    success = Color(0xFF83DFB1),
    successContainer = Color(0xFF163829),
    onSuccessContainer = Color(0xFFC8F3DC),
    warning = Color(0xFFF0C478),
    warningContainer = Color(0xFF3A2D13),
    onWarningContainer = Color(0xFFFCE4B8),
    danger = Color(0xFFFFA59A),
    dangerContainer = Color(0xFF4A1B17),
    onDangerContainer = Color(0xFFFFDAD5)
)

private val LightStatusColors = DualHopStatusColors(
    success = Color(0xFF14663E),
    successContainer = Color(0xFFD4F1E0),
    onSuccessContainer = Color(0xFF0A321F),
    warning = Color(0xFF835100),
    warningContainer = Color(0xFFFBE9CA),
    onWarningContainer = Color(0xFF3E2400),
    danger = Color(0xFFB3261E),
    dangerContainer = Color(0xFFF9DEDC),
    onDangerContainer = Color(0xFF410E0B)
)

val LocalDualHopColors = staticCompositionLocalOf { DarkStatusColors }
val LocalReduceMotion = staticCompositionLocalOf { false }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9AD8B8),
    onPrimary = Color(0xFF06281A),
    primaryContainer = Color(0xFF1B4332),
    onPrimaryContainer = Color(0xFFCBEFD9),
    secondary = Color(0xFF8CCFB0),
    onSecondary = Color(0xFF072B1C),
    secondaryContainer = Color(0xFF1F3B2F),
    onSecondaryContainer = Color(0xFFCDEEE0),
    background = Color(0xFF0F1312),
    onBackground = Color(0xFFEEF2EF),
    surface = Color(0xFF161C1A),
    onSurface = Color(0xFFEEF2EF),
    surfaceVariant = Color(0xFF252E2A),
    onSurfaceVariant = Color(0xFFB5C1BA),
    surfaceContainerLowest = Color(0xFF0B0E0D),
    surfaceContainerLow = Color(0xFF161C1A),
    surfaceContainer = Color(0xFF1C2320),
    surfaceContainerHigh = Color(0xFF252E2A),
    surfaceContainerHighest = Color(0xFF2F3A35),
    outline = Color(0xFF728179),
    outlineVariant = Color(0xFF2E3833),
    inverseSurface = Color(0xFF252E2A),
    inverseOnSurface = Color(0xFFEEF2EF),
    inversePrimary = Color(0xFF9AD8B8),
    error = Color(0xFFFFA59A),
    onError = Color(0xFF470E0A),
    errorContainer = Color(0xFF5C1A15),
    onErrorContainer = Color(0xFFFFDAD5)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1B6B4A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCBEFD9),
    onPrimaryContainer = Color(0xFF08291B),
    secondary = Color(0xFF28674C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD2EFE0),
    onSecondaryContainer = Color(0xFF0B2F1F),
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF141A17),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141A17),
    surfaceVariant = Color(0xFFE0E8E3),
    onSurfaceVariant = Color(0xFF44514A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFECF1EE),
    surfaceContainerHigh = Color(0xFFE1E9E4),
    surfaceContainerHighest = Color(0xFFD6DFDA),
    outline = Color(0xFF6B7971),
    outlineVariant = Color(0xFFCBD4CE),
    inverseSurface = Color(0xFF1F2723),
    inverseOnSurface = Color(0xFFEEF2EF),
    inversePrimary = Color(0xFF9AD8B8),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun isDarkThemeActive(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
}

@Composable
fun ComssIncyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = isDarkThemeActive(themeMode)
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    CompositionLocalProvider(
        LocalDualHopColors provides statusColors,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
