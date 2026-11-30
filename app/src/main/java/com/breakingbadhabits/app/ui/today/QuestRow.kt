package com.breakingbadhabits.app.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Motion
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.Ledger
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What skipping [row] on [date] costs in heat. The one place the app asks, so a change to how
 * heat is counted only has to be made here.
 */
@Suppress("UNUSED_PARAMETER")
fun skipHeatFor(ledger: Ledger?, row: HabitDay, date: LocalDate): Int = Ledger.HEAT_PER_SKIP

/** Whether [row] can be skipped (or snoozed) on the day shown: due, untouched, fixed-schedule. */
fun canPark(row: HabitDay, future: Boolean): Boolean =
    !future && !row.skipped && !row.snoozed && !row.complete && row.progress == 0 && row.canSkip

/**
 * The check-off target: a ring that fills as the quest progresses, ticked when done. At least
 * 48dp to hit, it squeezes while pressed and pops when the quest completes.
 *
 * Quests that can't be checked by hand show ⚡ instead; skipped and snoozed ones show their mark.
 * What a tap does is the caller's [onClick]: check off, or open the detail view.
 */
@Composable
fun QuestCheck(
    row: HabitDay,
    future: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    target: Dp = Space.touch,
    ring: Dp = 32.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val auto = !row.habit.checkableByHand
    val fraction = if (row.target > 0) row.progress.toFloat() / row.target else 0f
    val swept by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(Motion.standard), label = "checkSweep")
    val fill by animateColorAsState(
        if (row.complete) Bbh.Success else Color.Transparent, tween(Motion.standard), label = "checkFill",
    )
    val press by animateFloatAsState(if (pressed) 0.84f else 1f, tween(Motion.quick), label = "checkPress")

    // A small pop the moment it becomes complete (not when it's drawn already complete).
    val pop = remember { Animatable(1f) }
    var wasComplete by remember(row.habit.id) { mutableStateOf(row.complete) }
    LaunchedEffect(row.complete) {
        if (row.complete && !wasComplete) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
        }
        wasComplete = row.complete
    }

    val track = when {
        pressed -> Bbh.Primary
        auto -> Bbh.PrimaryDim
        else -> Bbh.Outline
    }
    val arc = if (auto) Bbh.Primary else Bbh.Success
    val description = when {
        row.complete -> "Done"
        row.skipped -> "Skipped"
        row.snoozed -> "Snoozed"
        auto -> "Automatic quest, ${row.progress} of ${row.target}. Opens details"
        else -> "Check off, ${row.progress} of ${row.target}"
    }

    Box(
        modifier
            .size(target)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Checkbox,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .alpha(if (future) .45f else 1f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(ring)
                .graphicsLayer {
                    scaleX = pop.value * press
                    scaleY = pop.value * press
                }
                .drawBehind {
                    val stroke = 2.5.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawCircle(fill)
                    if (!row.complete) {
                        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                        if (swept > 0f) {
                            drawArc(arc, -90f, 360f * swept, false, Offset(inset, inset), arcSize,
                                style = Stroke(stroke, cap = StrokeCap.Round))
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                row.complete -> Icon(Icons.Filled.Check, null, tint = Bbh.Background, modifier = Modifier.size(ring * 0.6f))
                row.skipped -> Text("⏭", fontSize = (ring.value * 0.42f).sp)
                row.snoozed -> Text("💤", fontSize = (ring.value * 0.42f).sp)
                auto -> Text("⚡", fontSize = (ring.value * 0.42f).sp)
                row.target > 1 && row.progress > 0 ->
                    Text("${row.progress}/${row.target}", color = Bbh.Text, fontWeight = FontWeight.Bold,
                        fontSize = (ring.value * 0.3f).sp, maxLines = 1)
                else -> Unit
            }
        }
    }
}

/**
 * One quest on Today. Tapping the row opens its detail view; only [QuestCheck] checks it off.
 * The drag [handle] sits at the start and reorders.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestRow(
    row: HabitDay,
    future: Boolean,
    autoStatus: String?,
    skipHeat: Int,
    lifted: Boolean,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    onLink: () -> Unit,
    handle: @Composable () -> Unit,
) {
    val parked = row.skipped || row.snoozed
    val shape = RoundedCornerShape(Radius.lg)
    val strip = when {
        row.complete -> Bbh.Success
        row.lateFor != null || row.carried -> Bbh.Warning
        row.progress > 0 -> Bbh.Primary
        else -> Color.Transparent
    }
    val stripColor by animateColorAsState(strip, tween(Motion.standard), label = "rowStrip")
    val canHand = row.habit.checkableByHand && !future && !parked
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(if (lifted) 12.dp else 0.dp, shape)
            .clip(shape)
            .background(if (lifted) Bbh.Surface3 else Bbh.Surface1)
            .border(if (lifted) 2.dp else 1.dp, if (lifted) Bbh.Primary else Bbh.Outline, shape)
            .drawBehind { drawRect(stripColor, size = Size(3.dp.toPx(), size.height)) }
            .clickable(onClickLabel = "Open details", onClick = onOpen)
            .padding(top = Space.rowV, bottom = Space.rowV, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        handle()
        Box(
            Modifier.size(Space.emojiTile).clip(RoundedCornerShape(Radius.md)).background(Bbh.Surface2)
                .alpha(if (future || parked) .6f else 1f),
            contentAlignment = Alignment.Center,
        ) {
            Text(row.habit.emoji, fontSize = if (Bbh.compact) 18.sp else 22.sp)
        }
        Spacer(Modifier.width(Space.md))
        Column(
            Modifier.weight(1f).alpha(if (future || parked) .6f else 1f),
            verticalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            Text(
                row.habit.name,
                style = BbhType.Title,
                fontSize = if (Bbh.compact) 15.sp else 16.sp,
                color = if (row.complete) Bbh.Muted else Bbh.Text,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                val warn = row.lateFor != null || row.carried
                Text(subline(row, skipHeat), style = BbhType.Caption, color = if (warn) Bbh.Warning else Bbh.Muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (row.streak > 1) Text("🔥 ${row.streak}", style = BbhType.Caption, color = Bbh.Rust,
                    fontWeight = FontWeight.SemiBold)
                if (row.habit.autoRule != AutoRule.None) Chip("⚡ auto", Bbh.Primary)
            }
            if (autoStatus != null && !future && !Bbh.compact) {
                Text(autoStatus, style = BbhType.Caption, color = if (row.complete) Bbh.Success else Bbh.Primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (row.habit.link != null) {
            IconButton(onClick = onLink) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open link", tint = Bbh.Muted, modifier = Modifier.size(20.dp))
            }
        }
        QuestCheck(row, future, onClick = if (canHand) onCheck else onOpen)
    }
}

/** The short line under a quest's name: what's special about today, or how often it's due. */
fun subline(row: HabitDay, skipHeat: Int): String = when {
    row.excused -> "○ no data that day · not counted"
    row.skipped -> "⏭ skipped · +$skipHeat heat"
    row.snoozed -> "💤 snoozed to tomorrow"
    row.carried -> "⏩ 2× today · snoozed from yesterday"
    row.lateFor != null -> "⏰ make-up for " +
        row.lateFor!!.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " · half XP"
    row.weekTarget != null -> "↻ ${row.weekDone ?: 0} / ${row.weekTarget} this ${row.period}"
    row.target > 1 -> "${row.progress} / ${row.target} · " + HabitCodec.describe(row.habit.schedule)
    else -> "↻ " + HabitCodec.describe(row.habit.schedule)
}

/** How far a quest row has to travel for each swipe stage. */
object SwipeStages {
    /** Left: past this, release skips (or opens More when the quest can't be skipped). */
    val skip = 80.dp
    /** Left: past this, release opens More (the detail view). */
    val more = 170.dp
    /** Right: past this, release checks it off. */
    val done = 88.dp
    val maxLeft = 230.dp
    val maxRight = 130.dp
}

private enum class Stage { NONE, DONE, SKIP, MORE }

/**
 * Swipe a quest row by distance, never speed. The revealed strip always says what letting go
 * will do, with a haptic tick each time that changes:
 *  - right past [SwipeStages.done]: ✓ Done (only for quests checkable by hand)
 *  - left past [SwipeStages.skip]: ⏭ Skip (yellow), when the quest can be skipped
 *  - left past [SwipeStages.more]: ⋯ More (blue): opens the detail view
 * Letting go short of the first stage does nothing. The row always springs back.
 */
@Composable
fun SwipeRow(
    canCheck: Boolean,
    canSkip: Boolean,
    skipHeat: Int,
    onCheck: () -> Unit,
    onSkip: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val skipAt = with(density) { SwipeStages.skip.toPx() }
    val moreAt = with(density) { SwipeStages.more.toPx() }
    val doneAt = with(density) { SwipeStages.done.toPx() }
    val maxLeft = with(density) { SwipeStages.maxLeft.toPx() }
    val maxRight = with(density) { SwipeStages.maxRight.toPx() }

    // The gesture outlives recompositions; always act on the latest row and callbacks.
    val check by rememberUpdatedState(canCheck)
    val skip by rememberUpdatedState(canSkip)
    val doCheck by rememberUpdatedState(onCheck)
    val doSkip by rememberUpdatedState(onSkip)
    val doMore by rememberUpdatedState(onMore)

    fun stageAt(x: Float): Stage = when {
        x >= doneAt && check -> Stage.DONE
        x <= -moreAt -> Stage.MORE
        x <= -skipAt -> if (skip) Stage.SKIP else Stage.MORE
        else -> Stage.NONE
    }

    var stage by remember { mutableStateOf(Stage.NONE) }

    Box(
        modifier.fillMaxWidth().pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { stage = Stage.NONE },
                onDragEnd = {
                    when (stageAt(offset.value)) {
                        Stage.DONE -> doCheck()
                        Stage.SKIP -> doSkip()
                        Stage.MORE -> doMore()
                        Stage.NONE -> Unit
                    }
                    stage = Stage.NONE
                    scope.launch { offset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                },
                onDragCancel = {
                    stage = Stage.NONE
                    scope.launch { offset.animateTo(0f) }
                },
                onHorizontalDrag = { change, dx ->
                    val x = offset.value
                    // Past the last stage the row drags heavy, so it's clear there's nothing further.
                    val resist = if ((x <= -moreAt && dx < 0) || (x >= doneAt && dx > 0)) 0.35f else 1f
                    val next = (x + dx * resist).coerceIn(-maxLeft, if (check) maxRight else 0f)
                    val s = stageAt(next)
                    if (s != stage) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        stage = s
                    }
                    scope.launch { offset.snapTo(next) }
                    change.consume()
                },
            )
        },
    ) {
        val x = offset.value
        val current = stageAt(x)
        // Before the first stage, preview what it will be; it fills in once reached.
        val shown = when {
            current != Stage.NONE -> current
            x > 0f -> Stage.DONE
            canSkip -> Stage.SKIP
            else -> Stage.MORE
        }
        val bg by animateColorAsState(
            when (current) {
                Stage.NONE -> Bbh.Surface2
                Stage.DONE -> Bbh.Success
                Stage.SKIP -> Bbh.Warning
                Stage.MORE -> Bbh.Primary
            },
            tween(Motion.quick), label = "swipeBg",
        )
        val fg = when (current) {
            Stage.NONE -> Bbh.Muted
            Stage.DONE -> Color(0xFF0B1A0D)
            Stage.SKIP -> Color.Black
            Stage.MORE -> Color(0xFF00222F)
        }
        if (x != 0f) {
            val revealed = with(density) { abs(x).toDp() }
            // The label lives in the revealed strip, anchored to the edge being uncovered, and
            // only fades in once the strip is wide enough to hold all of it.
            val fit = ((revealed - 56.dp) / (SwipeStages.skip - 56.dp)).coerceIn(0f, 1f)
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(Radius.lg)).background(bg)) {
                Box(
                    Modifier.align(if (x < 0) Alignment.CenterEnd else Alignment.CenterStart)
                        .fillMaxHeight().width(revealed),
                    contentAlignment = Alignment.Center,
                ) {
                    StageLabel(
                        stage = shown,
                        color = fg,
                        alpha = if (current == Stage.NONE) fit * .7f else 1f,
                        skipHeat = skipHeat,
                        steps = if (x < 0 && canSkip) (if (current == Stage.MORE) 2 else if (current == Stage.SKIP) 1 else 0) else null,
                    )
                }
            }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

@Composable
private fun StageLabel(stage: Stage, color: Color, alpha: Float, skipHeat: Int, steps: Int?) {
    val (icon: ImageVector?, title: String) = when (stage) {
        Stage.DONE -> Icons.Filled.Check to "Done"
        Stage.SKIP -> Icons.Filled.SkipNext to "Skip"
        Stage.MORE -> Icons.Filled.MoreHoriz to "More"
        Stage.NONE -> null to ""
    }
    if (icon == null) return
    val scale = 0.85f + 0.15f * alpha
    Column(
        Modifier.graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Text(title, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
        if (stage == Stage.SKIP) {
            Text("+$skipHeat heat", color = color.copy(alpha = .8f), fontSize = 10.sp, maxLines = 1, softWrap = false)
        }
        if (steps != null) {
            // Two dots: how far along the left-hand stages you are.
            Row(Modifier.padding(top = Space.xxs), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                repeat(2) { i ->
                    Box(
                        Modifier.size(5.dp).clip(CircleShape)
                            .background(if (i < steps) color else Color.Transparent)
                            .border(1.dp, color, CircleShape),
                    )
                }
            }
        }
    }
}
