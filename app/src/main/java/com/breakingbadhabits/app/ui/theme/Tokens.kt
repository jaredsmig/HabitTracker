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
    val xs = 6.dp
    val sm = 10.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

/**
 * Type hierarchy: screen title, card/quest title, body, small body, caption, and the
 * monospace [SYSTEM] label (the only place [SystemFont] is used).
 */
object BbhType {
    val ScreenTitle = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val Title = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontSize = 15.sp, lineHeight = 21.sp)
    val BodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val Caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    /** Big numbers on stat tiles. */
    val Figure = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    /** "[ STATUS ]", "QUEST CLEARED": the [SYSTEM] voice. */
    val Label = TextStyle(fontFamily = SystemFont, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 2.sp,
        fontWeight = FontWeight.Bold)
}

/** Motion: short and quiet. Numbers in milliseconds. */
object Motion {
    const val quick = 150
    const val standard = 260
    const val slow = 600
}
