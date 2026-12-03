package com.breakingbadhabits.app.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The design system's sizes. Every gap, padding and corner in the app should come from here, so
 * screens line up with each other without anyone measuring.
 */
object Space {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Left and right edge of every screen. */
    val screen = 16.dp

    /** Inside a card. Tighter when Settings → Look → Row density is Compact. */
    val card: Dp get() = if (Bbh.compact) 12.dp else 16.dp

    /** Between cards on a screen, and between quest rows. */
    val stack: Dp get() = if (Bbh.compact) 8.dp else 12.dp

    /** Top and bottom padding of a quest row. */
    val rowV: Dp get() = if (Bbh.compact) 6.dp else 10.dp

    /** The emoji tile at the start of a quest row. */
    val emojiTile: Dp get() = if (Bbh.compact) 36.dp else 44.dp

    /** The smallest a thumb target may be. */
    val touch = 48.dp
}

/** Corner radii. Cards use [lg]; things inside cards use [md] or [sm]. */
object Radius {
    val xs: Dp get() = if (Bbh.fresh) 8.dp else 6.dp
    val sm: Dp get() = if (Bbh.fresh) 12.dp else 10.dp
    val md: Dp get() = if (Bbh.fresh) 16.dp else 12.dp
    val lg: Dp get() = if (Bbh.fresh) 24.dp else 16.dp
    val xl: Dp get() = if (Bbh.fresh) 28.dp else 24.dp
}

/**
 * Type hierarchy: screen title, card/quest title, body, small body, caption, and the
 * monospace [SYSTEM] label (the only place [SystemFont] is used).
 */
object BbhType {
    private val classicScreenTitle = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    private val freshScreenTitle = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
    private val classicTitle = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    private val freshTitle = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    private val classicBody = TextStyle(fontSize = 15.sp, lineHeight = 21.sp)
    private val freshBody = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    private val classicFigure = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    private val freshFigure = TextStyle(fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
    private val classicLabel = TextStyle(fontFamily = SystemFont, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 2.sp,
        fontWeight = FontWeight.Bold)
    private val freshLabel = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp, fontWeight = FontWeight.SemiBold)

    val ScreenTitle: TextStyle get() = if (Bbh.fresh) freshScreenTitle else classicScreenTitle
    val Title: TextStyle get() = if (Bbh.fresh) freshTitle else classicTitle
    val Body: TextStyle get() = if (Bbh.fresh) freshBody else classicBody
    val BodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val Caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    /** Big numbers on stat tiles. */
    val Figure: TextStyle get() = if (Bbh.fresh) freshFigure else classicFigure
    /**
     * "[ STATUS ]", "QUEST CLEARED": the [SYSTEM] voice. Under the Fresh design it is plain
     * semibold type instead of the console font.
     */
    val Label: TextStyle get() = if (Bbh.fresh) freshLabel else classicLabel
}

/**
 * "XP POPUPS" → "XP popups" for Fresh headings: words in lower case after the first, short
 * abbreviations kept in capitals.
 */
fun sentenceCase(text: String): String {
    val keep = setOf("XP", "YNAB", "HC", "AM", "PM", "PR", "API", "ID", "BBH", "TV")
    return text.split(" ").mapIndexed { i, word ->
        when {
            word.uppercase() in keep -> word.uppercase()
            i == 0 -> word.lowercase().replaceFirstChar { it.uppercase() }
            else -> word.lowercase()
        }
    }.joinToString(" ")
}

/** Motion: short and quiet. Numbers in milliseconds. */
object Motion {
    const val quick = 150
    const val standard = 260
    const val slow = 600
}
