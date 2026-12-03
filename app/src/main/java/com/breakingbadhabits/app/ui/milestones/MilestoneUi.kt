package com.breakingbadhabits.app.ui.milestones

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.MilestoneState
import com.breakingbadhabits.core.MilestoneStatus
import com.breakingbadhabits.core.Milestones
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** "192.4" or "25,000": one decimal only when the number has one. */
fun formatValue(v: Double): String =
    if (abs(v - v.roundToLong()) < 0.05) "%,d".format(v.roundToLong()) else "%,.1f".format(v)

fun formatDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))

fun stateColor(s: MilestoneStatus): Color = when (s.state) {
    MilestoneState.REACHED -> Bbh.Cash
    MilestoneState.MISSED -> Bbh.Hazmat
    else -> Bbh.Crystal
}

/** One plain line saying where the milestone stands. */
fun statusLine(s: MilestoneStatus): String {
    val m = s.milestone
    val unit = if (m.unit.isBlank()) "" else " ${m.unit}"
    // Built by joining, not String.format: the text itself contains a percent sign.
    val earned = "+" + "%,d".format(s.xpEarned) + " XP"
    return when (s.state) {
        MilestoneState.REACHED ->
            "Reached" + (s.reachedOn?.let { " ${formatDate(it)}" } ?: "") + " · " + earned
        MilestoneState.MISSED ->
            "Date passed · got ${(s.best * 100).roundToInt()}% of the way · " + earned
        MilestoneState.UPCOMING -> "Starts ${formatDate(m.startDate)}"
        MilestoneState.OPEN -> {
            val days = when (s.daysLeft) {
                0 -> "due today"
                1 -> "1 day left"
                else -> "${s.daysLeft} days left"
            }
            val pace = if (s.aheadOfPace) "on pace" else "behind by ${formatValue(s.paceGap)}$unit"
            "${formatValue(s.value)} → ${formatValue(m.targetValue)}$unit · $days · $pace"
        }
    }
}

/**
 * Progress with the three checkpoints marked, and a thin marker where the pace line says you
 * should be today.
 */
@Composable
fun CheckpointBar(status: MilestoneStatus, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val fill = stateColor(status)
    val track = Bbh.Surface3
    val tick = Bbh.Surface1
    val paceColor = Bbh.Text
    val showPace = status.state == MilestoneState.OPEN
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, size = size, cornerRadius = r)
        val w = size.width * status.best.toFloat().coerceIn(0f, 1f)
        if (w > 0f) drawRoundRect(fill, size = Size(w, size.height), cornerRadius = r)
        for (pct in Milestones.CHECKPOINTS) {
            val x = size.width * pct / 100f
            drawLine(tick, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
        }
        if (showPace) {
            val x = (size.width * status.expected.toFloat()).coerceIn(0f, size.width)
            drawLine(paceColor, Offset(x, -2.dp.toPx()), Offset(x, size.height + 2.dp.toPx()),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** A milestone as a card: name, bar, one status line. */
@Composable
fun MilestoneCard(status: MilestoneStatus, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val color = stateColor(status)
    if (Bbh.fresh) {
        // Fresh: one slim row on Today; the full story is a tap away.
        BbhCard(modifier.fillMaxWidth(), accent = color, onClick = onClick, contentPadding = Space.sm + Space.xxs,
            spacing = Space.xs + Space.xxs) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status.milestone.emoji, fontSize = 16.sp)
                Text(
                    "  " + status.milestone.name, Modifier.weight(1f), style = BbhType.Body,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("${(status.best * 100).roundToInt()}%", color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            CheckpointBar(status, height = 6.dp)
        }
        return
    }
    BbhCard(modifier.fillMaxWidth(), accent = color, onClick = onClick, contentPadding = Space.md, spacing = Space.sm) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(status.milestone.emoji, fontSize = 20.sp)
            Text(
                "  " + status.milestone.name, Modifier.weight(1f), style = BbhType.Title,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("${(status.best * 100).roundToInt()}%", color = color, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        CheckpointBar(status)
        Text(statusLine(status), color = Bbh.Muted, style = BbhType.Caption)
    }
}

/**
 * The value over time against the straight line from start to target. The dashed line is the
 * pace; the solid line is what actually happened.
 */
@Composable
fun MilestoneChart(status: MilestoneStatus, modifier: Modifier = Modifier) {
    val m = status.milestone
    val line = stateColor(status)
    val paceColor = Bbh.TextDim
    val grid = Bbh.Outline
    Canvas(modifier.fillMaxWidth().height(150.dp)) {
        val totalDays = ChronoUnit.DAYS.between(m.startDate, m.dueDate).coerceAtLeast(1).toFloat()
        val values = status.history.map { it.second } + m.startValue + m.targetValue
        val lo = values.min()
        val hi = values.max()
        val span = (hi - lo).takeIf { it > 0.0 } ?: 1.0
        val pad = 6.dp.toPx()
        fun x(date: LocalDate) =
            pad + (size.width - 2 * pad) * (ChronoUnit.DAYS.between(m.startDate, date) / totalDays).coerceIn(0f, 1f)
        fun y(v: Double) = pad + (size.height - 2 * pad) * (1f - ((v - lo) / span).toFloat())

        // Target level.
        drawLine(grid, Offset(pad, y(m.targetValue)), Offset(size.width - pad, y(m.targetValue)), strokeWidth = 1.dp.toPx())
        // Pace: start to target by the due date.
        drawLine(
            paceColor, Offset(x(m.startDate), y(m.startValue)), Offset(x(m.dueDate), y(m.targetValue)),
            strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
        )
        // What happened.
        val points = status.history.map { (date, v) -> Offset(x(date), y(v)) }
        for (i in 1 until points.size) {
            drawLine(line, points[i - 1], points[i], strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
        points.lastOrNull()?.let { drawCircle(line, radius = 4.dp.toPx(), center = it) }
    }
}
