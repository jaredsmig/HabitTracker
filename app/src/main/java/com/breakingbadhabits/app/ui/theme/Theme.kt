package com.breakingbadhabits.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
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
    DESERT("Desert", "Dusk over the RV: warm sand, rust and crystal blue"),
    GRAPHITE("Graphite", "Quiet neutral greys with a soft sky blue and mint"),
}

/**
 * The overall design language. Classic is the status-window look (corner brackets, console type,
 * "[ TITLE ]" headers); Fresh is flat cards, big type and softer corners. Look-only, Settings →
 * Look; every theme works with either.
 */
enum class Design(val label: String, val blurb: String) {
    CLASSIC("Classic", "Status windows: corner brackets, console type, [ TITLE ] headers"),
    FRESH("Fresh", "Flat cards, big type, rounder corners, plain headings"),
}

/** How tightly quest rows and cards are packed. Look-only; switchable in Settings → Look. */
enum class RowDensity(val label: String, val blurb: String) {
    COMFORTABLE("Comfortable", "Roomy rows, big emoji tiles"),
    COMPACT("Compact", "More quests on screen at once"),
}

/** Whether cards wear the "[SYSTEM] window" corner brackets. Look-only; Settings → Look. */
enum class PanelFrame(val label: String, val blurb: String) {
    BRACKETS("System brackets", "Glowing corners, like a status window"),
    PLAIN("Plain", "A quiet thin border"),
}

/**
 * One theme's colours. Surfaces climb in three steps (surface → surfaceHigh → surfaceTop); the
 * rest are roles, not hues: [crystal] is the primary, [elementGreen] the periodic-table tiles.
 */
data class Palette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceTop: Color,
    val outline: Color,
    val elementGreen: Color,
    val elementGreenDark: Color,
    val crystal: Color,
    val crystalDim: Color,
    val text: Color,
    val textDim: Color,
)

private val heisenberg = Palette(
    background = Color(0xFF080C0A),
    surface = Color(0xFF101814),
    surfaceHigh = Color(0xFF17221D),
    surfaceTop = Color(0xFF1F2D26),
    outline = Color(0xFF2A3F33),
    elementGreen = Color(0xFF2F7D4A),
    elementGreenDark = Color(0xFF1C5232),
    crystal = Color(0xFF5CC8F5),
    crystalDim = Color(0xFF235E79),
    text = Color(0xFFE8F2ED),
    textDim = Color(0xFF8FA69A),
)

private val system = Palette(
    background = Color(0xFF05070D),
    surface = Color(0xFF0B1120),
    surfaceHigh = Color(0xFF111A30),
    surfaceTop = Color(0xFF18233E),
    outline = Color(0xFF1F2E55),
    elementGreen = Color(0xFF2B4FD8),
    elementGreenDark = Color(0xFF172A73),
    crystal = Color(0xFF4DA3FF),
    crystalDim = Color(0xFF1C4A86),
    text = Color(0xFFE3ECFF),
    textDim = Color(0xFF8A9BC2),
)

private val desert = Palette(
    background = Color(0xFF0F0B08),
    surface = Color(0xFF1A1410),
    surfaceHigh = Color(0xFF241B15),
    surfaceTop = Color(0xFF30241B),
    outline = Color(0xFF47352A),
    elementGreen = Color(0xFFB0552C),
    elementGreenDark = Color(0xFF6A3219),
    crystal = Color(0xFF63CBF2),
    crystalDim = Color(0xFF285F75),
    text = Color(0xFFF4E8DA),
    textDim = Color(0xFFB39C88),
)

private val graphite = Palette(
    background = Color(0xFF0D0E10),
    surface = Color(0xFF16181B),
    surfaceHigh = Color(0xFF1E2125),
    surfaceTop = Color(0xFF282C31),
    outline = Color(0xFF30353B),
    elementGreen = Color(0xFF2FB884),
    elementGreenDark = Color(0xFF17694A),
    crystal = Color(0xFF8CCBFF),
    crystalDim = Color(0xFF2E5577),
    text = Color(0xFFF1F3F5),
    textDim = Color(0xFF9AA1A9),
)

fun paletteFor(theme: AppTheme): Palette = when (theme) {
    AppTheme.HEISENBERG -> heisenberg
    AppTheme.SYSTEM -> system
    AppTheme.DESERT -> desert
    AppTheme.GRAPHITE -> graphite
}

/**
 * The app's colours. Every property reads the current [theme], which is Compose state, so
 * switching themes recomposes everything that used a colour — no screen has to know.
 *
 * Prefer the role names (Primary, Success, Warning, Danger, Muted, Surface1–3) in new code; the
 * older hue names stay as aliases of the same values.
 */
object Bbh {
    var theme by mutableStateOf(AppTheme.HEISENBERG)
    var density by mutableStateOf(RowDensity.COMFORTABLE)
    var frame by mutableStateOf(PanelFrame.BRACKETS)
    var design by mutableStateOf(Design.CLASSIC)
    /** The Lift tab's playful look (chunky buttons, celebrations) or the plain one. Settings → Look. */
    var liftPlayful by mutableStateOf(true)
    /** The Fresh design is on: flat cards, big type, plain headings. */
    val fresh: Boolean get() = design == Design.FRESH
    private val p: Palette get() = paletteFor(theme)

    val Background get() = p.background
    val Surface get() = p.surface
    val SurfaceHigh get() = p.surfaceHigh
    val SurfaceTop get() = p.surfaceTop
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
    /** Desert tones, fixed: the sand of the cook site and the rust of the RV. */
    val Sand = Color(0xFFD9B07A)
    val Rust = Color(0xFFFF8A3D)

    // ---- roles
    /** Surface levels: cards sit on 1, rows and inputs inside cards on 2, pressed/raised on 3. */
    val Surface1 get() = p.surface
    val Surface2 get() = p.surfaceHigh
    val Surface3 get() = p.surfaceTop
    val Primary get() = p.crystal
    val PrimaryDim get() = p.crystalDim
    val Success get() = Cash
    val Warning get() = Hazmat
    val Danger get() = Heat
    val Muted get() = p.textDim

    val compact: Boolean get() = density == RowDensity.COMPACT
}

/** "Breaking Bad" console type: kept for [SYSTEM] labels and headers only. */
val SystemFont = FontFamily.Monospace

private fun colorsFor(p: Palette) = darkColorScheme(
    primary = p.crystal,
    onPrimary = Color(0xFF00222F),
    primaryContainer = p.crystalDim,
    onPrimaryContainer = p.text,
    secondary = p.elementGreen,
    onSecondary = Color.White,
    secondaryContainer = p.crystalDim,
    onSecondaryContainer = p.text,
    tertiary = Bbh.Hazmat,
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF3A3108),
    onTertiaryContainer = Bbh.Hazmat,
    background = p.background,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceHigh,
    onSurfaceVariant = p.textDim,
    surfaceTint = Color.Transparent,
    inverseSurface = p.text,
    inverseOnSurface = p.background,
    inversePrimary = p.crystalDim,
    error = Bbh.Heat,
    onError = Color.Black,
    errorContainer = Color(0xFF4A1610),
    onErrorContainer = Color(0xFFFFB4A8),
    outline = p.outline,
    outlineVariant = p.outline,
    scrim = Color.Black,
    surfaceBright = p.surfaceTop,
    surfaceDim = p.background,
    surfaceContainerLowest = p.background,
    surfaceContainerLow = p.surface,
    surfaceContainer = p.surface,
    surfaceContainerHigh = p.surfaceHigh,
    surfaceContainerHighest = p.surfaceTop,
)

private val base = Typography()
private fun typography() = base.copy(
    titleLarge = BbhType.ScreenTitle,
    titleMedium = BbhType.Title,
    bodyLarge = BbhType.Body,
    bodyMedium = BbhType.BodySmall,
    bodySmall = BbhType.Caption,
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, letterSpacing = 0.5.sp, fontWeight = FontWeight.Medium),
)

/** Every Material component takes its corners from here, so chips, fields and sheets agree. */
private fun shapes() = Shapes(
    extraSmall = RoundedCornerShape(Radius.xs),
    small = RoundedCornerShape(Radius.sm),
    medium = RoundedCornerShape(Radius.md),
    large = RoundedCornerShape(Radius.lg),
    extraLarge = RoundedCornerShape(Radius.xl),
)

@Composable
fun BbhTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colorsFor(paletteFor(Bbh.theme)),
        // Both read Bbh.design (Compose state), so switching the design restyles everything.
        typography = typography(),
        shapes = shapes(),
        content = content,
    )
}
