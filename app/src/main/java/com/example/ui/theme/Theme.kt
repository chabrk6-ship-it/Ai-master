package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = Color(0xFF1A1405),
    primaryContainer = Color(0xFF2D2412),
    onPrimaryContainer = Color(0xFFFBE2B0),
    secondary = ElectricCyan,
    onSecondary = Color(0xFF041C2B),
    secondaryContainer = ElectricCyanDim,
    onSecondaryContainer = Color(0xFFBDE8FE),
    tertiary = EmeraldPulse,
    onTertiary = Color(0xFF03211E),
    tertiaryContainer = Color(0xFF0E3733),
    onTertiaryContainer = Color(0xFF99F6E4),
    background = ObsidianBackground,
    onBackground = ObsidianText,
    surface = ObsidianSurface,
    onSurface = ObsidianText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianTextMuted,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F2739),
    error = CoralError,
    onError = Color(0xFF2A0808),
    errorContainer = Color(0xFF3E1418),
    onErrorContainer = Color(0xFFFECACA)
)

private val LightColors = lightColorScheme(
    primary = AntiqueGold,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFAEDD4),
    onPrimaryContainer = Color(0xFF382300),
    secondary = SapphireAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF1FC),
    onSecondaryContainer = Color(0xFF052E47),
    tertiary = DeepTealAccent,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF042F2E),
    background = AlabasterBackground,
    onBackground = AlabasterText,
    surface = AlabasterSurface,
    onSurface = AlabasterText,
    surfaceVariant = AlabasterSurfaceVariant,
    onSurfaceVariant = AlabasterTextMuted,
    surfaceContainerHigh = Color(0xFFE4E8F1),
    outline = AlabasterOutline,
    outlineVariant = Color(0xFFE5EAF2),
    error = CrimsonError,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val AiMasterShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AiMasterTheme(
    themeMode: String = "dark",
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkColors else LightColors,
        typography = AiMasterTypography,
        shapes = AiMasterShapes,
        content = content
    )
}
