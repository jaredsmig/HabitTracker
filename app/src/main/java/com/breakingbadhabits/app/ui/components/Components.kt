package com.breakingbadhabits.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Motion
import com.breakingbadhabits.app.ui.theme.PanelFrame
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.theme.sentenceCase

/**
 * Draws the "[SYSTEM] window" corner brackets over a card: each rounded corner traced in the
 * accent colour with a short tail along both edges. Off when [on] is false.
 */
fun Modifier.systemFrame(accent: Color, radius: Dp, on: Boolean): Modifier =
    if (!on) this else drawWithContent {
        drawContent()
        val s = 2.dp.toPx()
        val half = s / 2
        val r = radius.toPx()
        val tail = 14.dp.toPx()
        val corner = Path().apply {
            moveTo(half, r + tail)
            lineTo(half, r)
            arcTo(Rect(half, half, 2 * r - half, 2 * r - half), 180f, 90f, false)
            lineTo(r + tail, half)
        }
        val stroke = Stroke(width = s, cap = StrokeCap.Round)
        val color = accent.copy(alpha = .9f)
        drawPath(corner, color, style = stroke)
        scale(-1f, 1f) { drawPath(corner, color, style = stroke) }
        scale(1f, -1f) { drawPath(corner, color, style = stroke) }
        scale(-1f, -1f) { drawPath(corner, color, style = stroke) }
    }

/**
 * The one card style. Surface level 1, a thin border, [Radius.lg] corners, and (Settings → Look)
 * the system-window brackets in [accent]. Tappable when [onClick] is given.
 */
@Composable
fun BbhCard(
    modifier: Modifier = Modifier,
    accent: Color = Bbh.Primary,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = Space.card,
    spacing: Dp = Space.sm,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Radius.lg)
    val fresh = Bbh.fresh
    // Fresh: a flat card with no border or brackets; the surface step alone sets it apart.
    val brackets = !fresh && Bbh.frame == PanelFrame.BRACKETS
    Column(
        modifier
            .clip(shape)
            .then(
                if (fresh) Modifier.background(Bbh.Surface1)
                else Modifier
                    .background(Brush.verticalGradient(listOf(Bbh.Surface2, Bbh.Surface1)))
                    .border(1.dp, if (brackets) accent.copy(alpha = .28f) else Bbh.Outline, shape)
            )
            .systemFrame(accent, Radius.lg, brackets)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** A "system window": the card, with an optional "[ TITLE ]" header in the accent colour. */
@Composable
fun SystemPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    accent: Color = Bbh.Crystal,
    /** What this panel is for, behind an ⓘ at the end of the title. */
    info: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BbhCard(modifier, accent = accent, spacing = Space.sm + Space.xxs) {
        if (title != null && Bbh.fresh) {
            // Fresh: a plain heading in sentence case, in the text colour.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sentenceCase(title), color = Bbh.Text, style = BbhType.Title,
                    modifier = Modifier.weight(1f, fill = false))
                if (!info.isNullOrBlank()) InfoTip(info, title = sentenceCase(title))
            }
        } else if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(Space.sm))
                Text("[ $title ]", color = accent, style = BbhType.Label, modifier = Modifier.weight(1f, fill = false))
                if (!info.isNullOrBlank()) InfoTip(info, title = title.lowercase().replaceFirstChar { it.uppercase() })
            }
        }
        content()
    }
}

/**
 * A label above a group of things, outside any card: "QUESTS ————". [SystemFont], muted,
 * with a hairline running to the edge.
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Bbh.Muted,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        if (Bbh.fresh) {
            // Fresh: a quiet heading, no capitals and no rule.
            Text(sentenceCase(text), color = color, style = BbhType.Label, modifier = Modifier.weight(1f))
        } else {
            Text(text.uppercase(), color = color, style = BbhType.Label)
            Spacer(Modifier.width(Space.sm))
            Box(Modifier.weight(1f).height(1.dp).background(Bbh.Outline))
        }
        if (trailing != null) {
            Spacer(Modifier.width(Space.xs))
            trailing()
        }
    }
}

/** The top of a page: a back arrow when there is somewhere to go back to, title, actions. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    /** Start padding without a back arrow; 0 when the header already sits in a padded column. */
    edge: Dp = Space.screen,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(
            start = if (onBack != null) Space.xs else edge, end = Space.xs, top = Space.sm, bottom = Space.xs,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Bbh.Text) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = BbhType.ScreenTitle, color = Bbh.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = BbhType.Caption, color = Bbh.Muted)
        }
        actions()
    }
}

/**
 * Nothing to show yet: a big emoji, a line saying what would be here, and what to do about it.
 * Drawn with a dashed outline, so it reads as a space waiting to be filled.
 */
@Composable
fun EmptyState(
    emoji: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val outline = Bbh.Outline
    Column(
        modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    outline,
                    cornerRadius = CornerRadius(Radius.lg.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
            }
            .padding(horizontal = Space.xl, vertical = Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Bbh.Surface2), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 30.sp)
        }
        Text(title, style = BbhType.Title, color = Bbh.Text, textAlign = TextAlign.Center)
        Text(body, style = BbhType.BodySmall, color = Bbh.Muted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(Space.xs))
            action()
        }
    }
}

/** One choice among several (a theme, a penalty style): highlighted and ticked when picked. */
@Composable
fun OptionRow(
    title: String,
    blurb: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
    /** The full story behind this choice, behind an ⓘ before the radio button. */
    info: String? = null,
) {
    val shape = RoundedCornerShape(Radius.md)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Bbh.Primary.copy(alpha = if (Bbh.fresh) .16f else .10f) else Bbh.Surface2)
            .then(
                if (Bbh.fresh) Modifier
                else Modifier.border(1.dp, if (selected) Bbh.Primary.copy(alpha = .8f) else Bbh.Outline, shape)
            )
            .clickable(onClick = onClick)
            .padding(start = Space.md, top = Space.sm, bottom = Space.sm, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (leading != null) leading()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Text(title, style = BbhType.Body, fontWeight = FontWeight.SemiBold, color = Bbh.Text)
            if (!blurb.isNullOrBlank()) Text(blurb, style = BbhType.Caption, color = Bbh.Muted)
            if (extra != null) extra()
        }
        if (!info.isNullOrBlank()) InfoTip(info, title = title)
        RadioButton(
            selected = selected, onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = Bbh.Primary, unselectedColor = Bbh.Muted),
            modifier = Modifier.padding(end = Space.xs),
        )
    }
}

/** A row that opens a page: icon, title, a line of how it is set now, an optional badge, ›. */
@Composable
fun NavRow(
    icon: ImageVector,
    title: String,
    summary: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    tint: Color = Bbh.Primary,
) {
    val shape = RoundedCornerShape(Radius.lg)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Bbh.Surface1)
            .then(if (Bbh.fresh) Modifier else Modifier.border(1.dp, Bbh.Outline, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = Space.lg, vertical = if (Bbh.compact) Space.sm + Space.xxs else Space.md + Space.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(
            Modifier.size(36.dp).clip(if (Bbh.fresh) CircleShape else RoundedCornerShape(Radius.sm))
                .background(tint.copy(alpha = .14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = BbhType.Body, fontWeight = FontWeight.SemiBold, color = Bbh.Text)
            if (!summary.isNullOrBlank()) {
                Text(summary, style = BbhType.Caption, color = Bbh.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (badge != null) Badge(containerColor = Bbh.Hazmat, contentColor = Color.Black) { Text(badge) }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Bbh.Muted)
    }
}

/** A figure with its label underneath, on a raised tile. */
@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, color: Color = Bbh.Text) {
    Column(
        modifier
            .clip(RoundedCornerShape(Radius.md))
            .background(Bbh.Surface2)
            .padding(horizontal = Space.md, vertical = Space.sm + Space.xxs),
        verticalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        Text(value, color = color, fontWeight = if (Bbh.fresh) FontWeight.ExtraBold else FontWeight.Bold,
            fontSize = if (Bbh.fresh) 20.sp else 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = BbhType.Caption, color = Bbh.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A periodic-table tile: number top-left, big symbol, label underneath. */
@Composable
fun ElementTile(
    symbol: String,
    number: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    value: String? = null,
) {
    Box(
        modifier
            .size(size)
            .background(Brush.verticalGradient(listOf(Bbh.ElementGreen, Bbh.ElementGreenDark)), RoundedCornerShape(Radius.xs))
            .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(Radius.xs))
            .padding(4.dp)
    ) {
        Text("$number", color = Color.White, fontSize = (size.value / 7).sp, modifier = Modifier.align(Alignment.TopStart))
        if (value != null) {
            Text(value, color = Color.White, fontSize = (size.value / 7).sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd))
        }
        Text(symbol, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value / 2.6).sp,
            modifier = Modifier.align(Alignment.Center))
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = (size.value / 8).sp,
            modifier = Modifier.align(Alignment.BottomCenter), maxLines = 1)
    }
}

/** Progress bar. Animates to a new value instead of jumping. */
@Composable
fun MeterBar(fraction: Float, modifier: Modifier = Modifier, color: Color = Bbh.Crystal, height: Dp = 8.dp) {
    val shown by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(Motion.slow),
        label = "meter",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(Bbh.Surface3)
    ) {
        if (shown > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(shown)
                    .height(height)
                    .clip(RoundedCornerShape(height / 2))
                    .background(
                        if (Bbh.fresh) Brush.horizontalGradient(listOf(color, color))
                        else Brush.horizontalGradient(listOf(color.copy(alpha = 0.55f), color))
                    )
            )
        }
    }
}

/** A small tinted label, e.g. a heat level or "⚡ auto". */
@Composable
fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        color = color,
        style = BbhType.Caption,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = if (Bbh.fresh) .18f else .12f))
            .then(if (Bbh.fresh) Modifier else Modifier.border(1.dp, color.copy(alpha = .35f), shape))
            .padding(horizontal = Space.sm, vertical = Space.xxs),
    )
}

/** "Br" "Ba" styled title: Breaking Bad Habits with two element tiles. */
@Composable
fun Logo(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ElementTile("Br", 35, "", size = 34.dp)
        Text("eaking ", color = Bbh.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        ElementTile("Ba", 56, "", size = 34.dp)
        Text("d Habits", color = Bbh.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

/** A number with − and + either side: "Times per day  − 2 +". */
@Composable
fun Stepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = BbhType.Body, color = Bbh.Text)
        StepButton("−", "Fewer", onMinus)
        Text("$value", Modifier.width(48.dp), textAlign = TextAlign.Center, color = Bbh.Text,
            fontWeight = FontWeight.Bold, fontSize = 20.sp)
        StepButton("+", "More", onPlus)
    }
}

@Composable
private fun StepButton(symbol: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Bbh.Surface3)
            .then(if (Bbh.fresh) Modifier else Modifier.border(1.dp, Bbh.Outline, CircleShape))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = Bbh.Primary, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
}
