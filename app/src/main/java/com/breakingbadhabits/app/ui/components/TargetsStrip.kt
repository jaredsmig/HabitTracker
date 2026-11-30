package com.breakingbadhabits.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.data.settings.CalorieRingStyle
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Motion
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.GoalBasis
import com.breakingbadhabits.core.TargetKind
import com.breakingbadhabits.core.TargetProgress
import com.breakingbadhabits.core.Targets
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val RingSize = 66.dp
private val RingStroke = 7.dp

/**
 * The day's measured targets (steps, calories, active time…) as rings or bars. They fill from
 * Health Connect; nothing here is tapped. The calorie limit can instead show what's left
 * ([CalorieRingStyle.BUDGET]): full in the morning, draining as food is logged, red past the limit.
 * Smart goals get a line saying where the day's number came from.
 */
@Composable
fun TargetsStrip(
    targets: List<TargetProgress>,
    style: TargetStyle,
    modifier: Modifier = Modifier,
    calorieStyle: CalorieRingStyle = CalorieRingStyle.BUDGET,
) {
    if (targets.isEmpty()) return
    fun budget(p: TargetProgress) = p.target.kind.atMost && calorieStyle == CalorieRingStyle.BUDGET
    BbhCard(modifier.fillMaxWidth(), contentPadding = Space.md, spacing = Space.sm) {
        when (style) {
            TargetStyle.RINGS -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    targets.forEach { p ->
                        if (budget(p)) BudgetRing(p, Modifier.weight(1f)) else Ring(p, Modifier.weight(1f))
                    }
                }
                // Under the rings there's no room beside each one, so a smart goal's line names it.
                targets.forEach { p ->
                    smartCaption(p)?.let { SmartCaption("${p.target.kind.label} $it") }
                }
            }
            TargetStyle.BARS -> targets.forEach { p -> if (budget(p)) BudgetBar(p) else Bar(p) }
        }
    }
}

/**
 * The red warning on Today when the calorie limit is passed. Shown whichever way the ring is drawn.
 */
@Composable
fun CalorieOverWarning(p: TargetProgress, isToday: Boolean, modifier: Modifier = Modifier) {
    val by = "%,d".format(p.overBy.roundToInt())
    SystemPanel(modifier.fillMaxWidth(), title = "OVER LIMIT", accent = Bbh.Danger) {
        Text(
            if (isToday) "Over your calorie limit by $by kcal" else "Went over the calorie limit by $by kcal",
            style = BbhType.Body, fontWeight = FontWeight.SemiBold, color = Bbh.Danger,
        )
        Text(
            "${p.valueText} of %,d kcal eaten. The calorie target pays no XP on a day over the limit.".format(p.goal),
            style = BbhType.Caption, color = Bbh.Muted,
        )
    }
}

private fun colorOf(p: TargetProgress): Color = when {
    p.hit -> Bbh.Cash
    p.over -> Bbh.Heat
    else -> Bbh.Crystal
}

/** "7.4k" for the middle of a ring. */
private fun short(value: Double?): String = when {
    value == null -> "—"
    value >= 10_000 -> "%.0fk".format(value / 1000)
    value >= 1_000 -> "%.1fk".format(value / 1000)
    else -> "%.0f".format(value)
}

private fun status(p: TargetProgress): String = when {
    p.hit -> "✓ +${Targets.XP_PER_TARGET} XP"
    p.over -> "over limit"
    p.target.kind.atMost -> "max %,d".format(p.goal)
    else -> "of %,d".format(p.goal)
}

private val shortDate = DateTimeFormatter.ofPattern("MMM d")

/**
 * Where a smart goal's number came from: "↗ 7,200 · ramping to 10,000 by Mar 1". Null for a
 * Fixed target, and for a smart one on a day before it started.
 */
private fun smartCaption(p: TargetProgress): String? {
    val t = p.target
    if (!t.smart) return null
    val goal = "%,d".format(p.goal)
    return when (p.basis) {
        GoalBasis.FIXED -> null
        GoalBasis.RAMPING -> "↗ $goal · ramping to %,d by %s".format(t.endGoal ?: p.goal, t.endDate?.format(shortDate) ?: "")
        GoalBasis.RAMP_DONE -> "↗ $goal · your ramp's end goal"
        GoalBasis.MEDIAN -> "↗ $goal · your median %,d +%d%%".format(p.median?.roundToInt() ?: 0, t.pct)
        GoalBasis.FLOOR -> if (p.median == null) "↗ $goal · your floor (not enough recent data)"
            else "↗ $goal · your floor (median +${t.pct}% is lower)"
    }
}

@Composable
private fun SmartCaption(text: String) {
    Text(text, style = BbhType.Caption, color = Bbh.Muted, maxLines = 2)
}

@Composable
private fun RingCanvas(arcs: DrawScope.(topLeft: Offset, arcSize: Size, stroke: Float) -> Unit) {
    Canvas(Modifier.size(RingSize)) {
        val stroke = RingStroke.toPx()
        val inset = stroke / 2
        arcs(Offset(inset, inset), Size(size.width - stroke, size.height - stroke), stroke)
    }
}

@Composable
private fun Ring(p: TargetProgress, modifier: Modifier = Modifier) {
    val color = colorOf(p)
    val track = Bbh.Surface3
    val swept by animateFloatAsState(p.fraction.coerceIn(0f, 1f), tween(Motion.slow), label = "ring")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(contentAlignment = Alignment.Center) {
            RingCanvas { topLeft, arcSize, stroke ->
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                drawArc(color, -90f, 360f * swept, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(short(p.value), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Text(p.target.kind.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(status(p), fontSize = 10.sp, color = if (p.hit || p.over) color else Bbh.TextDim,
            textAlign = TextAlign.Center)
    }
}

/**
 * The calorie limit as a budget: the ring is what's left, ending at 12 o'clock, so it drains
 * toward the top as food is logged. Past the limit the ring is gone, its track turns red, and a
 * red arc grows clockwise from 12 o'clock by how far over (one lap at most).
 */
@Composable
private fun BudgetRing(p: TargetProgress, modifier: Modifier = Modifier) {
    val over = p.over
    val left by animateFloatAsState(p.leftFraction, tween(Motion.slow), label = "budgetLeft")
    val past by animateFloatAsState(p.overFraction, tween(Motion.slow), label = "budgetOver")
    val track by animateColorAsState(
        if (over) Bbh.Heat.copy(alpha = .30f) else Bbh.Surface3, tween(Motion.standard), label = "budgetTrack",
    )
    val fill = if (p.hit) Bbh.Cash else Bbh.Crystal
    val heat = Bbh.Heat
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(contentAlignment = Alignment.Center) {
            RingCanvas { topLeft, arcSize, stroke ->
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                if (left > 0f) {
                    drawArc(fill, -90f + 360f * (1f - left), 360f * left, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round))
                }
                if (past > 0f) {
                    drawArc(heat, -90f, 360f * past, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (over) "+%,d".format(p.overBy.roundToInt()) else "%,d".format(p.left.roundToInt()),
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (over) heat else Bbh.Text,
                )
                Text(if (over) "kcal over" else "kcal left", fontSize = 9.sp, lineHeight = 10.sp,
                    color = if (over) heat else Bbh.Muted)
            }
        }
        Text(p.target.kind.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(budgetStatus(p), fontSize = 10.sp, textAlign = TextAlign.Center,
            color = when { over -> heat; p.hit -> Bbh.Cash; else -> Bbh.TextDim })
    }
}

private fun budgetStatus(p: TargetProgress): String = when {
    p.over -> "Over by %,d kcal".format(p.overBy.roundToInt())
    p.hit -> "✓ +${Targets.XP_PER_TARGET} XP"
    else -> "max %,d".format(p.goal)
}

@Composable
private fun Bar(p: TargetProgress) {
    val color = colorOf(p)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(p.target.kind.label, Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("${p.valueText} ${p.target.kind.unit} · ${status(p)}", fontSize = 11.sp,
                color = if (p.hit || p.over) color else Bbh.TextDim)
        }
        MeterBar(p.fraction, color = color, height = 7.dp)
        smartCaption(p)?.let { SmartCaption(it) }
    }
}

/** The calorie limit as a budget bar: what's left drains to the left; past the limit it fills red. */
@Composable
private fun BudgetBar(p: TargetProgress) {
    val over = p.over
    val heat = Bbh.Heat
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(p.target.kind.label, Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (over) budgetStatus(p) else "%,d kcal left · %s".format(p.left.roundToInt(), budgetStatus(p)),
                fontSize = 11.sp, fontWeight = if (over) FontWeight.SemiBold else FontWeight.Normal,
                color = when { over -> heat; p.hit -> Bbh.Cash; else -> Bbh.TextDim },
            )
        }
        BudgetMeter(p.leftFraction, p.overFraction, if (p.hit) Bbh.Cash else Bbh.Crystal, height = 7.dp)
    }
}

@Composable
private fun BudgetMeter(left: Float, over: Float, color: Color, height: Dp) {
    val leftShown by animateFloatAsState(left.coerceIn(0f, 1f), tween(Motion.slow), label = "budgetBarLeft")
    val overShown by animateFloatAsState(over.coerceIn(0f, 1f), tween(Motion.slow), label = "budgetBarOver")
    val track by animateColorAsState(
        if (over > 0f) Bbh.Heat.copy(alpha = .30f) else Bbh.Surface3, tween(Motion.standard), label = "budgetBarTrack",
    )
    val shape = RoundedCornerShape(height / 2)
    Box(Modifier.fillMaxWidth().height(height).clip(shape).background(track)) {
        if (leftShown > 0f) {
            Box(
                Modifier.fillMaxWidth(leftShown).height(height).clip(shape)
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.55f), color))),
            )
        }
        if (overShown > 0f) {
            Box(Modifier.fillMaxWidth(overShown).height(height).clip(shape).background(Bbh.Heat))
        }
    }
}

/** The calorie limit's progress for a day, when it's on. */
fun List<TargetProgress>.calorieLimit(): TargetProgress? = firstOrNull { it.target.kind == TargetKind.CALORIES_MAX }
