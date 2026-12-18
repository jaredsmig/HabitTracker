package com.breakingbadhabits.app.ui.lift

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.core.Effort

/**
 * The Lift tab's playful look (Settings → Look → Lift look), after Duolingo, Liftoff and Hevy:
 * one bold idea, chunky buttons that press down into their own edge. Everything else stays quiet
 * so those buttons, and the one celebration when a set is done, carry the joy.
 */
object LiftColors {
    /** Done, Start, Right: a game green. */
    val Go = Color(0xFF4CC35A)
    val Easy = Color(0xFF3FA9F5)
    val Hard = Color(0xFFFF7A3D)
    val Gold = Color(0xFFF5C518)
    val Ink = Color(0xFF14261A)

    /** The darker edge under a chunky button: the colour, a third of the way to black. */
    fun edge(c: Color): Color = lerp(c, Color.Black, 0.32f)

    fun effort(e: Effort): Color = when (e) {
        Effort.EASY -> Easy
        Effort.RIGHT -> Go
        Effort.HARD -> Hard
    }

    fun effortEmoji(e: Effort): String = when (e) {
        Effort.EASY -> "😌"
        Effort.RIGHT -> "💪"
        Effort.HARD -> "🥵"
    }
}

/** Whether the Lift tab uses the playful look. */
val playful: Boolean get() = Bbh.liftPlayful

/**
 * A chunky button: a face sitting on a darker edge. Pressing sinks the face into the edge,
 * and the phone gives a small tick.
 */
@Composable
fun ChunkyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = LiftColors.Go,
    height: Dp = 56.dp,
    enabled: Boolean = true,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    depth: Dp = 5.dp,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val sink by animateDpAsState(if (pressed && enabled) depth else 0.dp, tween(60), label = "sink")
    val haptics = LocalHapticFeedback.current
    val face = if (enabled) color else Bbh.Surface3
    Box(
        modifier.height(height + depth)
            .clickable(
                interactionSource = source, indication = null, enabled = enabled, role = Role.Button,
                onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
            ),
    ) {
        Box(Modifier.fillMaxWidth().height(height).offset(y = depth).clip(shape).background(LiftColors.edge(face)))
        Box(
            Modifier.fillMaxWidth().height(height).offset(y = sink).clip(shape).background(face),
            contentAlignment = Alignment.Center,
        ) {
            // A soft highlight across the top third, like a lit plastic key.
            Box(
                Modifier.fillMaxWidth().height(height / 3).align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)),
            )
            content()
        }
    }
}

/** The label of a chunky button: heavy, dark on bright faces. */
@Composable
fun ChunkyLabel(text: String, color: Color = LiftColors.Ink, size: TextUnit = 18.sp) {
    Text(text, color = color, fontSize = size, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp, textAlign = TextAlign.Center)
}

/** A round chunky − or + . */
@Composable
fun ChunkyStep(label: String, enabled: Boolean, onClick: () -> Unit) {
    ChunkyButton(
        onClick = onClick, enabled = enabled, color = Bbh.Surface3, height = 56.dp, depth = 4.dp,
        shape = CircleShape, modifier = Modifier.size(56.dp, 60.dp),
    ) {
        Text(label, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = if (enabled) Bbh.Text else Bbh.Muted)
    }
}

/**
 * How far through the workout: one chunky bar with a shine along the top, like a lesson's.
 * It springs forward when a set is ticked.
 */
@Composable
fun WorkoutProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val target = if (total == 0) 0f else done.toFloat() / total
    val shown by animateFloatAsState(target, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow), label = "progress")
    Box(modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(50)).background(Bbh.Surface3)) {
        if (shown > 0.001f) {
            Box(Modifier.fillMaxWidth(shown.coerceIn(0f, 1f)).height(16.dp).clip(RoundedCornerShape(50)).background(LiftColors.Go)) {
                Box(
                    Modifier.fillMaxWidth().height(5.dp).padding(horizontal = 8.dp).offset(y = 3.dp)
                        .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.3f)),
                )
            }
        }
    }
}

/** "How was that?" as three chunky tiles: Easy, Just right, Hard, each with its face. */
@Composable
fun EffortTiles(current: Effort?, onPick: (Effort) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Effort.entries.forEach { e ->
            val on = current == e
            val c = LiftColors.effort(e)
            ChunkyButton(
                onClick = { onPick(e) }, modifier = Modifier.weight(1f), height = 84.dp,
                color = if (on || current == null) c else Bbh.Surface3,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(LiftColors.effortEmoji(e), fontSize = 28.sp)
                    ChunkyLabel(effortLabel(e), color = if (on || current == null) LiftColors.Ink else Bbh.Muted, size = 16.sp)
                }
            }
        }
    }
}

/** The rest countdown as a ring that empties. */
@Composable
fun RestRing(fraction: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val track = Bbh.Surface3
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(250), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 16.dp.toPx()
            val inset = w / 2
            val arcSize = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(w))
            drawArc(
                LiftColors.Easy, -90f, 360f * shown, false, topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        content()
    }
}

private val cheers = listOf("Nice set!", "Strong!", "Locked in.", "Smooth.", "That's one!", "Keep it up!")

/**
 * The one celebration: a check badge that pops in with a cheer, for a moment, when a set is
 * ticked. [key] changes each time (the set's id), which replays it.
 */
@Composable
fun SetCheer(key: Any, modifier: Modifier = Modifier) {
    val pop = remember(key) { Animatable(0.4f) }
    LaunchedEffect(key) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
    val cheer = remember(key) { cheers[(key.hashCode() and 0x7fffffff) % cheers.size] }
    Row(
        modifier.scale(pop.value),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(LiftColors.Go), contentAlignment = Alignment.Center) {
            Text("✓", color = LiftColors.Ink, fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
        Text(cheer, color = LiftColors.Go, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}
