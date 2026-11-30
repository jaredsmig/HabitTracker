package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space

/**
 * A small ⓘ that explains something when tapped. The explanation opens in a card next to the
 * icon and closes on a tap anywhere (the card included) or on Back.
 *
 * This is how the app stays short: a screen shows a label and at most one short line, and the
 * longer "why" and "how" sit behind this icon. Error messages never go in here; they stay on
 * screen.
 *
 * Built on Compose's plain [Popup] rather than Material's experimental TooltipBox, which opens on
 * a long press by default and whose API is still changing.
 */
@Composable
fun InfoTip(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    tint: Color = Bbh.Muted,
    size: Dp = 16.dp,
) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(size + Space.md + Space.xs)
            .clip(CircleShape)
            .clickable(onClickLabel = "Explain") { open = !open },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = if (title != null) "About $title" else "More info",
            tint = tint,
            modifier = Modifier.size(size),
        )
        if (open) {
            val density = LocalDensity.current
            val position = remember(density) {
                InfoTipPosition(
                    margin = with(density) { Space.screen.roundToPx() },
                    gap = with(density) { Space.xs.roundToPx() },
                )
            }
            Popup(
                popupPositionProvider = position,
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) { InfoCard(text, title, onClose = { open = false }) }
        }
    }
}

/** The card the ⓘ opens: a raised surface with a thin border, in the app's own colours. */
@Composable
private fun InfoCard(text: String, title: String?, onClose: () -> Unit) {
    val shape = RoundedCornerShape(Radius.md)
    Column(
        Modifier
            .widthIn(max = 300.dp)
            .shadow(8.dp, shape)
            .clip(shape)
            .background(Bbh.Surface3)
            .border(1.dp, Bbh.Primary.copy(alpha = .35f), shape)
            .clickable(onClick = onClose)
            .padding(horizontal = Space.md, vertical = Space.sm + Space.xxs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        if (title != null) Text(title, style = BbhType.BodySmall, fontWeight = FontWeight.Bold, color = Bbh.Text)
        Text(text, style = BbhType.BodySmall, color = Bbh.Text)
    }
}

/** Below the ⓘ, centred on it, kept on screen; above it when there is no room below. */
private class InfoTipPosition(private val margin: Int, private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val x = (anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2).coerceIn(margin, maxX)
        val below = anchorBounds.bottom + gap
        val y = if (below + popupContentSize.height <= windowSize.height - margin) below
        else (anchorBounds.top - gap - popupContentSize.height).coerceAtLeast(margin)
        return IntOffset(x, y)
    }
}

/**
 * A short label with an ⓘ right after it: "Grace days ⓘ". The label stays one line of plain
 * words; [info] is everything that used to be the paragraph under it. With [info] null or blank
 * it is just the label. [trailing] (a switch, say) goes at the end of the row.
 */
@Composable
fun LabelWithInfo(
    label: String,
    info: String?,
    modifier: Modifier = Modifier,
    style: TextStyle = BbhType.Body,
    color: Color = Bbh.Text,
    fontWeight: FontWeight? = null,
    infoTitle: String? = label,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = style, color = color, fontWeight = fontWeight, modifier = Modifier.weight(1f, fill = false))
        if (!info.isNullOrBlank()) InfoTip(info, title = infoTitle)
        if (trailing != null) trailing()
    }
}

/** One short, muted helper line, with the longer story behind an ⓘ. */
@Composable
fun HintLine(text: String, info: String? = null, modifier: Modifier = Modifier) {
    LabelWithInfo(text, info, modifier, style = BbhType.Caption, color = Bbh.Muted, infoTitle = null)
}
