package com.aura.assistant.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val AuraViolet = Color(0xFF8B7CFF)
val AuraVioletDeep = Color(0xFF5B4BD6)
val AuraMint = Color(0xFF4EE1C1)
val AuraPink = Color(0xFFFF7AC8)
val AuraAmber = Color(0xFFFFC96B)
val AuraBg = Color(0xFF07070C)
val AuraSurface = Color(0xFF101018)
val AuraSurfaceHi = Color(0xFF181824)
val AuraTextDim = Color(0xFF8E8AA3)

private val DarkColors = darkColorScheme(
    primary = AuraViolet,
    onPrimary = Color(0xFF0B0918),
    primaryContainer = Color(0xFF2A2450),
    onPrimaryContainer = Color(0xFFE7E2FF),
    secondary = AuraMint,
    onSecondary = Color(0xFF002019),
    secondaryContainer = Color(0xFF0E3A32),
    onSecondaryContainer = Color(0xFFB8FFEF),
    tertiary = AuraPink,
    onTertiary = Color(0xFF2A071C),
    background = AuraBg,
    onBackground = Color(0xFFF2F0FA),
    surface = AuraSurface,
    onSurface = Color(0xFFF2F0FA),
    surfaceVariant = Color(0xFF1B1B28),
    onSurfaceVariant = Color(0xFFB9B6C9),
    outline = Color(0xFF3A3950),
    outlineVariant = Color(0xFF252435),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF2A0008),
    errorContainer = Color(0xFF4A1520),
    onErrorContainer = Color(0xFFFFD9DE),
    surfaceContainer = Color(0xFF12121C),
    surfaceContainerLow = Color(0xFF0D0D15),
    surfaceContainerHigh = Color(0xFF171722),
    surfaceContainerHighest = Color(0xFF1E1E2C),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B4BD6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E2FF),
    onPrimaryContainer = Color(0xFF1B1252),
    secondary = Color(0xFF008A72),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC9FFF1),
    onSecondaryContainer = Color(0xFF002019),
    tertiary = Color(0xFFB72E86),
    background = Color(0xFFF8F7FC),
    onBackground = Color(0xFF111018),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111018),
    surfaceVariant = Color(0xFFECEBF4),
    onSurfaceVariant = Color(0xFF4A4859),
    outline = Color(0xFFB8B6C8),
    outlineVariant = Color(0xFFDEDCE8),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun AuraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content,
    )
}
