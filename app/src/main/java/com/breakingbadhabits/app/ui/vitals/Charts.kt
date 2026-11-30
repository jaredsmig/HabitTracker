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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Motion
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.TrendPeriod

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

        // Grid: top, middle, bottom, matching the axis labels beside the plot.
        listOf(0f, .5f, 1f).forEach { f ->
            drawLine(grid.copy(alpha = if (f == 1f) 1f else .6f), Offset(0f, h * f), Offset(w, h * f), strokeWidth = hair)
        }

        current?.takeIf { it in 0 until n }?.let { i ->
            drawRoundRect(highlight, Offset(slot * i, 0f), Size(slot, h), CornerRadius(3.dp.toPx()))
        }

        val barW = (slot * .66f).coerceAtLeast(1.5.dp.toPx())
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
                drawCircle(series.pointColor.copy(alpha = if (big) 1f else .6f), (if (big) 5 else 3).dp.toPx(), at)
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

/**
 * A plot with its axes labelled: three values down the left (top, middle, bottom of the grid),
 * an optional three down the right for a second scale, and dates along the bottom.
 */
@Composable
internal fun ChartFrame(
    left: List<String>,
    bottom: List<String>,
    modifier: Modifier = Modifier,
    right: List<String>? = null,
    rightColor: Color = Bbh.Muted,
    height: Dp = 168.dp,
    plot: @Composable (Modifier) -> Unit,
) {
    val axis = 44.dp
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(Modifier.fillMaxWidth().height(height)) {
            AxisColumn(left, Modifier.width(axis), TextAlign.End, Bbh.Muted)
            Spacer(Modifier.width(Space.xs))
            plot(Modifier.weight(1f).fillMaxHeight())
            if (right != null) {
                Spacer(Modifier.width(Space.xs))
                AxisColumn(right, Modifier.width(axis), TextAlign.Start, rightColor)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = axis + Space.xs, end = if (right != null) axis + Space.xs else 0.dp),
        ) {
            bottom.forEachIndexed { i, label ->
                Text(
                    label, Modifier.weight(1f), style = BbhType.Caption, fontSize = 10.sp, color = Bbh.Muted, maxLines = 1,
                    textAlign = when (i) {
                        0 -> TextAlign.Start
                        bottom.lastIndex -> TextAlign.End
                        else -> TextAlign.Center
                    },
                )
            }
        }
    }
}

@Composable
private fun AxisColumn(labels: List<String>, modifier: Modifier, align: TextAlign, color: Color) {
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
        labels.forEach {
            Text(it, Modifier.fillMaxWidth(), style = BbhType.Caption, fontSize = 10.sp, color = color,
                textAlign = align, maxLines = 1)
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
