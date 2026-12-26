package cz.mares.lode

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class PaperPalette(
    val paperBackground: Color,
    val paperHole: Color,
    val gridLine: Color,
    val gridMajorLine: Color,
    val marginLine: Color,
    val axisText: Color,
    val axisHighlightFill: Color,
    val axisHighlightText: Color,
    val penBlue: Color,
    val penShipFill: Color,
    val hitRed: Color,
    val hitFill: Color,
    val sunkFill: Color,
    val missDot: Color,
    val haloTick: Color,
    val haloFill: Color,
    val validGreen: Color,
    val validFill: Color,
    val conflictRed: Color,
    val conflictFill: Color,
    val selectedOutline: Color
)

private val LightPaperPalette = PaperPalette(
    paperBackground = Color(0xFFFCFBF6),
    paperHole = Color(0xFFE2E8F0),
    gridLine = Color(0xFFAECBE8),
    gridMajorLine = Color(0xFF6A99CC),
    marginLine = Color(0xFFE58A8A),
    axisText = Color(0xFF1F3C5E),
    axisHighlightFill = Color(0x38E67E22),
    axisHighlightText = Color(0xFF9C4200),
    penBlue = Color(0xFF17469E),
    penShipFill = Color(0x2617469E),
    hitRed = Color(0xFFD32F2F),
    hitFill = Color(0x26D32F2F),
    sunkFill = Color(0x3AB71C1C),
    missDot = Color(0xFF1E5AA8),
    haloTick = Color(0xFF56789E),
    haloFill = Color(0x2890AFCF),
    validGreen = Color(0xFF1B8A4B),
    validFill = Color(0x332ECC71),
    conflictRed = Color(0xFFD32F2F),
    conflictFill = Color(0x38E53935),
    selectedOutline = Color(0xFFE67E22)
)

private val DarkPaperPalette = PaperPalette(
    paperBackground = Color(0xFF0D1829),
    paperHole = Color(0xFF1A2D49),
    gridLine = Color(0xFF28466C),
    gridMajorLine = Color(0xFF4778B2),
    marginLine = Color(0xFF8C3B4D),
    axisText = Color(0xFFB8D0EB),
    axisHighlightFill = Color(0x3DFFB74D),
    axisHighlightText = Color(0xFFFFD180),
    penBlue = Color(0xFF64B5F6),
    penShipFill = Color(0x2E42A5F5),
    hitRed = Color(0xFFFF5252),
    hitFill = Color(0x33FF5252),
    sunkFill = Color(0x47FF1744),
    missDot = Color(0xFF81D4FA),
    haloTick = Color(0xFF82A8D8),
    haloFill = Color(0x3335557D),
    validGreen = Color(0xFF4ADE80),
    validFill = Color(0x334ADE80),
    conflictRed = Color(0xFFFF5252),
    conflictFill = Color(0x40FF5252),
    selectedOutline = Color(0xFFFFB74D)
)

val LocalPaperPalette = staticCompositionLocalOf { LightPaperPalette }

private val LightColors = lightColorScheme(
    primary = Color(0xFF134074),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7E6FA),
    onPrimaryContainer = Color(0xFF09223F),
    secondary = Color(0xFF2E6F95),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5ECF8),
    onSecondaryContainer = Color(0xFF0B2C3D),
    background = Color(0xFFF0F4FA),
    onBackground = Color(0xFF101C2C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101C2C),
    surfaceVariant = Color(0xFFE3ECF5),
    onSurfaceVariant = Color(0xFF3E5168),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF70B5F9),
    onPrimary = Color(0xFF062342),
    primaryContainer = Color(0xFF163A63),
    onPrimaryContainer = Color(0xFFD7E8FF),
    secondary = Color(0xFF67C6E3),
    onSecondary = Color(0xFF052B38),
    secondaryContainer = Color(0xFF154254),
    onSecondaryContainer = Color(0xFFC9EEFA),
    background = Color(0xFF09111E),
    onBackground = Color(0xFFE5EEF8),
    surface = Color(0xFF121F33),
    onSurface = Color(0xFFE5EEF8),
    surfaceVariant = Color(0xFF1B2D47),
    onSurfaceVariant = Color(0xFFA6BCD6),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3B0606)
)

@Composable
fun LodeTheme(
    themeMode: ThemeMode = ThemeMode.AUTO,
    darkThemeOverride: Boolean? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = darkThemeOverride ?: when (themeMode) {
        ThemeMode.AUTO -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colors = if (useDark) DarkColors else LightColors
    val paper = if (useDark) DarkPaperPalette else LightPaperPalette

    CompositionLocalProvider(LocalPaperPalette provides paper) {
        MaterialTheme(
            colorScheme = colors,
            content = content
        )
    }
}
