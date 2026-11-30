package com.breakingbadhabits.app.ui.vitals

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Motion
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.TrendPeriod
import kotlin.math.ceil

/**
 * What one chart draws, every number already scaled to 0..1 of the plot's height (null: nothing
 * that day, so nothing is drawn: no zero bar, no dip in a line). All lists have [count] entries,
 * one per slot left to right; a list left empty draws nothing.
 */
internal class ChartSeries(
    val count: Int,
    val bars: List<Float?> = emptyList(),
    val barColors: List<Color> = emptyList(),
    /** Faded bars (a calorie day whose food diary wasn't complete). */
    val faded: List<Boolean> = emptyList(),
    /** A short line across each bar: that day's goal or limit. */
    val ticks: List<Float?> = emptyList(),
    val tickColor: Color = Color.Unspecified,
    /** Dots (weigh-ins). */
    val points: List<Float?> = emptyList(),
    val pointColor: Color = Color.Unspecified,
    /** A line through the slots, broken where a value is null (moving average, heat). */
    val line: List<Float?> = emptyList(),
    val lineColor: Color = Color.Unspecified,
    /** A marker at the top of a slot (a level-up). */
    val marks: List<Boolean> = emptyList(),
    val markColor: Color = Color.Unspecified,
    /** A small figure over each bar ("+56"); null leaves that bar unlabelled. */
    val barLabels: List<String?> = emptyList(),
)

/** Animates a chart in from empty when it first shows and whenever the period changes. */
@Composable
internal fun rememberChartReveal(period: TrendPeriod): Animatable<Float, AnimationVector1D> {
    val reveal = remember(period) { Animatable(0f) }
    LaunchedEffect(period) { reveal.animateTo(1f, tween(Motion.slow, easing = FastOutSlowInEasing)) }
    return reveal
}

/**
 * The plot itself. Tapping picks the slot under the finger ([onSelect] with its index, or null
 * when the picked one is tapped again); the picked slot gets a highlight behind it.
 */
@Composable
internal fun ChartCanvas(
    series: ChartSeries,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    reveal: () -> Float,
    modifier: Modifier = Modifier,
) {
    val grid = Bbh.Outline
    val highlight = Bbh.Primary.copy(alpha = .14f)
    val measurer = rememberTextMeasurer()
    val labelStyle = BbhType.Caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Bbh.Text)
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val n = series.count.coerceAtLeast(1)
    Canvas(
        modifier.pointerInput(n) {
            detectTapGestures(onTap = { at ->
                val slot = size.width.toFloat() / n
                val i = (at.x / slot).toInt().coerceIn(0, n - 1)
                select(if (i == current) null else i)
            })
        },
    ) {
        val w = size.width
        val h = size.height
        val slot = w / n
        val p = reveal().coerceIn(0f, 1f)
        val hair = 1.dp.toPx()

        // Grid: just the top and the baseline, matching the two axis labels beside the plot.
        listOf(0f, 1f).forEach { f ->
            drawLine(grid.copy(alpha = if (f == 1f) 1f else .45f), Offset(0f, h * f), Offset(w, h * f), strokeWidth = hair)
        }

        current?.takeIf { it in 0 until n }?.let { i ->
            drawRoundRect(highlight, Offset(slot * i, 0f), Size(slot, h), CornerRadius(3.dp.toPx()))
        }

        // A few days on a wide screen would make slabs; past MaxBar a bar just gets more room around it.
        val barW = (slot * .66f).coerceAtMost(MaxBar.toPx()).coerceAtLeast(1.5.dp.toPx())
        val inset = (slot - barW) / 2
        series.bars.forEachIndexed { i, f ->
            if (f == null || f <= 0f) return@forEachIndexed
            val top = h * (1f - f.coerceIn(0f, 1f) * p)
            val faded = series.faded.getOrNull(i) == true
            val base = series.barColors.getOrNull(i) ?: Bbh.Primary
            val color = if (faded) base.copy(alpha = .32f) else if (current == null || current == i) base else base.copy(alpha = .75f)
            val radius = (barW / 2).coerceAtMost(3.dp.toPx())
            drawRoundRect(color, Offset(slot * i + inset, top), Size(barW, h - top), CornerRadius(radius))
        }

        // Each bar's figure sits just above it, or just inside its top when there's no room above.
        series.barLabels.forEachIndexed { i, text ->
            if (text == null || p < 1f) return@forEachIndexed
            val f = series.bars.getOrNull(i)?.coerceIn(0f, 1f) ?: 0f
            val layout = measurer.measure(text, labelStyle)
            val top = h * (1f - f)
            val gap = 2.dp.toPx()
            val above = top - gap - layout.size.height
            val y = if (above >= 0f) above else (top + gap).coerceAtMost(h - layout.size.height)
            val x = (slot * (i + .5f) - layout.size.width / 2f).coerceIn(0f, (w - layout.size.width).coerceAtLeast(0f))
            drawText(layout, topLeft = Offset(x, y))
        }

        val tickOut = (2.dp.toPx()).coerceAtMost(inset)
        series.ticks.forEachIndexed { i, f ->
            if (f == null) return@forEachIndexed
            val y = h * (1f - f.coerceIn(0f, 1f))
            drawLine(
                series.tickColor.copy(alpha = .9f * p),
                Offset(slot * i + inset - tickOut, y), Offset(slot * i + inset + barW + tickOut, y),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
            )
        }

        // Lines and dots draw left to right as the chart reveals.
        clipRect(right = w * p) {
            if (series.line.isNotEmpty()) {
                val path = Path()
                var drawing = false
                var lone: Offset? = null
                series.line.forEachIndexed { i, f ->
                    if (f == null) {
                        lone?.let { drawCircle(series.lineColor, 2.dp.toPx(), it) }
                        drawing = false
                        lone = null
                        return@forEachIndexed
                    }
                    val at = Offset(slot * (i + .5f), h * (1f - f.coerceIn(0f, 1f)))
                    if (drawing) {
                        path.lineTo(at.x, at.y)
                        lone = null
                    } else {
                        path.moveTo(at.x, at.y)
                        lone = at
                    }
                    drawing = true
                }
                lone?.let { drawCircle(series.lineColor, 2.dp.toPx(), it) }
                drawPath(path, series.lineColor, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            series.points.forEachIndexed { i, f ->
                if (f == null) return@forEachIndexed
                val at = Offset(slot * (i + .5f), h * (1f - f.coerceIn(0f, 1f)))
                val big = current == i
                val faint = current != null && !big
                drawCircle(series.pointColor.copy(alpha = if (faint) .6f else 1f), (if (big) 5 else 3).dp.toPx(), at)
            }
        }

        series.marks.forEachIndexed { i, on ->
            if (!on) return@forEachIndexed
            val x = slot * (i + .5f)
            drawLine(series.markColor.copy(alpha = .45f * p), Offset(x, 0f), Offset(x, h), strokeWidth = hair * 1.5f)
            drawCircle(series.markColor.copy(alpha = p), 4.dp.toPx(), Offset(x, 4.dp.toPx()))
        }
    }
}

/** The narrowest a day (or bar) is drawn. More days than fit scroll sideways instead of squeezing. */
internal val ChartSlot = 28.dp

/** The widest a bar is drawn, however few days there are. */
private val MaxBar = 32.dp

/** Room for one date under the plot ("Nov 24"), for spacing them out. */
private val DateLabelWidth = 56.dp

/**
 * A plot with its axes labelled: the top and bottom values down the left, an optional pair down
 * the right for a second scale, and dates along the bottom. [labels] has one date per slot.
 *
 * Each slot is at least [ChartSlot] wide. When that's wider than the screen the plot and its
 * dates scroll sideways (the axes stay put), starting at the newest end.
 */
@Composable
internal fun ChartFrame(
    left: List<String>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    right: List<String>? = null,
    rightColor: Color = Bbh.Muted,
    height: Dp = 180.dp,
    plot: @Composable (Modifier) -> Unit,
) {
    val axis = 44.dp
    val count = labels.size.coerceAtLeast(1)
    val scroll = rememberScrollState()
    // Start at the newest end, and go back there when the period (so the width) changes.
    LaunchedEffect(scroll.maxValue) {
        if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue)
    }
    Row(modifier.fillMaxWidth()) {
        AxisColumn(left, Modifier.width(axis).height(height), TextAlign.End, Bbh.Muted)
        Spacer(Modifier.width(Space.xs))
        BoxWithConstraints(Modifier.weight(1f)) {
            val slot = maxOf(ChartSlot, maxWidth / count)
            val plotWidth = slot * count
            val viewport = maxWidth
            Column(Modifier.fillMaxWidth().horizontalScroll(scroll), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                plot(Modifier.width(plotWidth).height(height))
                DateLabels(labels, slot, plotWidth, visibleFrom = { scroll.value }, viewport = viewport)
            }
        }
        if (right != null) {
            Spacer(Modifier.width(Space.xs))
            AxisColumn(right, Modifier.width(axis).height(height), TextAlign.Start, rightColor)
        }
    }
}

/**
 * Dates under the plot, each centred on its slot, spaced so they never touch. Counted back from
 * the newest slot, so the latest day always has its date.
 *
 * A date is drawn whole or not at all: one that would run past either end of the plot is nudged
 * inside it, and one that only part of shows in the scrolled view ([visibleFrom], in px, and
 * [viewport] wide) is left out until it scrolls fully into view. Otherwise the edge of the view
 * cuts a date down to a stray stroke.
 */
@Composable
private fun DateLabels(labels: List<String>, slot: Dp, total: Dp, visibleFrom: () -> Int, viewport: Dp) {
    if (labels.isEmpty()) return
    val every = ceil((DateLabelWidth + Space.sm) / slot).toInt().coerceAtLeast(1)
    val measurer = rememberTextMeasurer()
    val style = BbhType.Caption.copy(color = Bbh.Muted)
    val density = LocalDensity.current
    val shown = labels.indices.filter { (labels.lastIndex - it) % every == 0 }
    Box(Modifier.width(total).height(18.dp)) {
        val from = with(density) { visibleFrom().toDp() }
        shown.forEach { i ->
            val width = with(density) { measurer.measure(labels[i], style).size.width.toDp() }
            if (width > total) return@forEach
            val x = (slot * i + slot / 2 - width / 2).coerceIn(0.dp, total - width)
            if (x < from || x + width > from + viewport) return@forEach
            Text(labels[i], Modifier.offset(x = x), style = style, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun AxisColumn(labels: List<String>, modifier: Modifier, align: TextAlign, color: Color) {
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        labels.forEach {
            Text(it, Modifier.fillMaxWidth(), style = BbhType.Caption, color = color, textAlign = align, maxLines = 1)
        }
    }
}

/**
 * The line above a chart: what the tapped bar or point holds, or a hint to tap one. Kept at
 * two lines' height so the chart doesn't jump when the text changes.
 */
@Composable
internal fun Readout(text: String?, hint: String = "Tap a bar or point to see its numbers.") {
    Text(
        text ?: hint,
        Modifier.fillMaxWidth().heightIn(min = 36.dp),
        style = BbhType.BodySmall,
        color = if (text != null) Bbh.Text else Bbh.Muted,
        fontWeight = if (text != null) FontWeight.SemiBold else FontWeight.Normal,
    )
}

/** A key under a chart: a swatch and what it means. [line] draws the swatch as a short line. */
@Composable
internal fun LegendItem(color: Color, label: String, line: Boolean = false, dot: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            line -> Box(Modifier.width(14.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(color))
            dot -> Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            else -> Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
        Spacer(Modifier.width(Space.xs))
        Text(label, style = BbhType.Caption, color = Bbh.Muted)
    }
}

/** Week / Month / 3 months, as one segmented control. */
@Composable
internal fun PeriodSwitch(period: TrendPeriod, onPick: (TrendPeriod) -> Unit, modifier: Modifier = Modifier) {
    val outer = RoundedCornerShape(Radius.md)
    Row(
        modifier.fillMaxWidth().clip(outer).background(Bbh.Surface2).border(1.dp, Bbh.Outline, outer).padding(Space.xxs),
        horizontalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        TrendPeriod.entries.forEach { p ->
            val on = p == period
            val inner = RoundedCornerShape(Radius.sm)
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(inner)
                    .background(if (on) Bbh.Primary.copy(alpha = .16f) else Color.Transparent)
                    .border(1.dp, if (on) Bbh.Primary.copy(alpha = .8f) else Color.Transparent, inner)
                    .clickable { onPick(p) },
                contentAlignment = Alignment.Center,
            ) {
                Text(p.label, style = BbhType.BodySmall, fontWeight = FontWeight.SemiBold,
                    color = if (on) Bbh.Primary else Bbh.Muted)
            }
        }
    }
}
