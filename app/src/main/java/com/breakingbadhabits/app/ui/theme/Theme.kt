package com.breakingbadhabits.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Desert night, periodic-table green, crystal blue, hazmat yellow. Dark only. */
object Bbh {
    val Background = Color(0xFF0A0F0D)
    val Surface = Color(0xFF111A16)
    val SurfaceHigh = Color(0xFF18241F)
    val Outline = Color(0xFF29402F)
    val ElementGreen = Color(0xFF2F7D4A)
    val ElementGreenDark = Color(0xFF1C5232)
    val Crystal = Color(0xFF5CC8F5)
    val CrystalDim = Color(0xFF2A6F8F)
    val Hazmat = Color(0xFFF5C518)
    val Heat = Color(0xFFE5533D)
    val Text = Color(0xFFE6F1EC)
    val TextDim = Color(0xFF8FA69A)
    val Cash = Color(0xFF7BC47F)
}

val SystemFont = FontFamily.Monospace

private val colors = darkColorScheme(
    primary = Bbh.Crystal,
    onPrimary = Color(0xFF00222F),
    secondary = Bbh.ElementGreen,
    onSecondary = Color.White,
    tertiary = Bbh.Hazmat,
    onTertiary = Color.Black,
    background = Bbh.Background,
    onBackground = Bbh.Text,
    surface = Bbh.Surface,
    onSurface = Bbh.Text,
    surfaceVariant = Bbh.SurfaceHigh,
    onSurfaceVariant = Bbh.TextDim,
    surfaceContainer = Bbh.Surface,
    surfaceContainerHigh = Bbh.SurfaceHigh,
    outline = Bbh.Outline,
    error = Bbh.Heat,
)

private val base = Typography()
private val typography = base.copy(
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontFamily = SystemFont, fontSize = 11.sp, letterSpacing = 1.sp),
)

@Composable
fun BbhTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
