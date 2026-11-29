package com.breakingbadhabits.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Looks you can switch between in Settings. Purely cosmetic: nothing else depends on it. */
enum class AppTheme(val label: String, val blurb: String) {
    HEISENBERG("Heisenberg", "Desert night, periodic-table green, crystal blue"),
    SYSTEM("System", "Leveling-anime status windows: deep navy and electric blue"),
}

data class Palette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val elementGreen: Color,
    val elementGreenDark: Color,
    val crystal: Color,
    val crystalDim: Color,
    val text: Color,
    val textDim: Color,
)

private val heisenberg = Palette(
    background = Color(0xFF0A0F0D),
    surface = Color(0xFF111A16),
    surfaceHigh = Color(0xFF18241F),
    outline = Color(0xFF29402F),
    elementGreen = Color(0xFF2F7D4A),
    elementGreenDark = Color(0xFF1C5232),
    crystal = Color(0xFF5CC8F5),
    crystalDim = Color(0xFF2A6F8F),
    text = Color(0xFFE6F1EC),
    textDim = Color(0xFF8FA69A),
)

private val system = Palette(
    background = Color(0xFF05070D),
    surface = Color(0xFF0B1120),
    surfaceHigh = Color(0xFF121A30),
    outline = Color(0xFF1E2C52),
    elementGreen = Color(0xFF2B4FD8),
    elementGreenDark = Color(0xFF172A73),
    crystal = Color(0xFF4DA3FF),
    crystalDim = Color(0xFF1E4E8C),
    text = Color(0xFFE3ECFF),
    textDim = Color(0xFF8A9BC2),
)

fun paletteFor(theme: AppTheme): Palette = when (theme) {
    AppTheme.HEISENBERG -> heisenberg
    AppTheme.SYSTEM -> system
}

/**
 * The app's colours. Every property reads the current [theme], which is Compose state, so
 * switching themes recomposes everything that used a colour — no screen has to know.
 */
object Bbh {
    var theme by mutableStateOf(AppTheme.HEISENBERG)
    private val p: Palette get() = paletteFor(theme)

    val Background get() = p.background
    val Surface get() = p.surface
    val SurfaceHigh get() = p.surfaceHigh
    val Outline get() = p.outline
    val ElementGreen get() = p.elementGreen
    val ElementGreenDark get() = p.elementGreenDark
    val Crystal get() = p.crystal
    val CrystalDim get() = p.crystalDim
    val Text get() = p.text
    val TextDim get() = p.textDim

    /** Fixed in every theme: hazard yellow means "test build" and "warning", always. */
    val Hazmat = Color(0xFFF5C518)
    val Heat = Color(0xFFE5533D)
    val Cash = Color(0xFF7BC47F)
}

val SystemFont = FontFamily.Monospace

private fun colorsFor(p: Palette) = darkColorScheme(
    primary = p.crystal,
    onPrimary = Color(0xFF00222F),
    secondary = p.elementGreen,
    onSecondary = Color.White,
    tertiary = Bbh.Hazmat,
    onTertiary = Color.Black,
    background = p.background,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceHigh,
    onSurfaceVariant = p.textDim,
    surfaceContainer = p.surface,
    surfaceContainerHigh = p.surfaceHigh,
    outline = p.outline,
    error = Bbh.Heat,
)

private val base = Typography()
private val typography = base.copy(
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontFamily = SystemFont, fontSize = 11.sp, letterSpacing = 1.sp),
)

@Composable
fun BbhTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorsFor(paletteFor(Bbh.theme)), typography = typography, content = content)
}
