package com.breakingbadhabits.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.Motion
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.TargetProgress
import com.breakingbadhabits.core.Targets

/**
 * The day's measured targets (steps, calories, active time…) as rings or bars. They fill from
 * Health Connect; nothing here is tapped.
 */
@Composable
fun TargetsStrip(targets: List<TargetProgress>, style: TargetStyle, modifier: Modifier = Modifier) {
    if (targets.isEmpty()) return
    BbhCard(modifier.fillMaxWidth(), contentPadding = Space.md, spacing = Space.sm) {
        when (style) {
            TargetStyle.RINGS -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                targets.forEach { Ring(it) }
            }
            TargetStyle.BARS -> targets.forEach { Bar(it) }
        }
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
    p.target.kind.atMost -> "max %,d".format(p.target.goal)
    else -> "of %,d".format(p.target.goal)
}

@Composable
private fun Ring(p: TargetProgress) {
    val color = colorOf(p)
    val track = Bbh.Surface3
    val swept by animateFloatAsState(p.fraction.toFloat().coerceIn(0f, 1f), tween(Motion.slow), label = "ring")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(62.dp)) {
                val stroke = 7.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(color, -90f, 360f * swept, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(short(p.value), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Text(p.target.kind.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(status(p), fontSize = 10.sp, color = if (p.hit || p.over) color else Bbh.TextDim,
            textAlign = TextAlign.Center)
    }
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
    }
}
