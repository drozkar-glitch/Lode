package cz.mares.lode

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

@Immutable
data class PaperPalette(
    val paperBackground: Color,
    val gridLine: Color,
    val gridMajorLine: Color,
    val marginLine: Color,
    val axisText: Color,
    val penBlue: Color,
    val penShipFill: Color,
    val hitRed: Color,
    val hitFill: Color,
    val sunkFill: Color,
    val missDot: Color,
    val haloTick: Color,
    val validGreen: Color,
    val validFill: Color,
    val conflictRed: Color,
    val conflictFill: Color,
    val selectedOutline: Color
)

private val LightPaperPalette = PaperPalette(
    paperBackground = Color(0xFFFCFBF7),
    gridLine = Color(0xFFBBD4EE),
    gridMajorLine = Color(0xFF8BB5E0),
    marginLine = Color(0xFFE89B9B),
    axisText = Color(0xFF2C4A6E),
    penBlue = Color(0xFF17469E),
    penShipFill = Color(0x2417469E),
    hitRed = Color(0xFFD32F2F),
    hitFill = Color(0x26D32F2F),
    sunkFill = Color(0x38B71C1C),
    missDot = Color(0xFF1E5AA8),
    haloTick = Color(0xFF7B93B0),
    validGreen = Color(0xFF1B8A4B),
    validFill = Color(0x332ECC71),
    conflictRed = Color(0xFFD32F2F),
    conflictFill = Color(0x38E53935),
    selectedOutline = Color(0xFFE67E22)
)

private val DarkPaperPalette = PaperPalette(
    paperBackground = Color(0xFF0E1A2B),
    gridLine = Color(0xFF1F3654),
    gridMajorLine = Color(0xFF2E4F7A),
    marginLine = Color(0xFF6E3542),
    axisText = Color(0xFF9AB8DB),
    penBlue = Color(0xFF64B5F6),
    penShipFill = Color(0x2E42A5F5),
    hitRed = Color(0xFFFF5252),
    hitFill = Color(0x33FF5252),
    sunkFill = Color(0x47FF1744),
    missDot = Color(0xFF81D4FA),
    haloTick = Color(0xFF4F6B8E),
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
    background = Color(0xFFF2F5FA),
    onBackground = Color(0xFF101C2C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101C2C),
    surfaceVariant = Color(0xFFE4ECF5),
    onSurfaceVariant = Color(0xFF3F5269),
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
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val paper = if (darkTheme) DarkPaperPalette else LightPaperPalette

    CompositionLocalProvider(LocalPaperPalette provides paper) {
        MaterialTheme(
            colorScheme = colors,
            content = content
        )
    }
}
