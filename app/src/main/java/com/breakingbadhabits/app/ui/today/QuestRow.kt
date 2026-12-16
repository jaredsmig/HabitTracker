package com.breakingbadhabits.app.ui.today

import com.breakingbadhabits.app.util.GameClock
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Snooze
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
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.layout.onSizeChanged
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
import com.breakingbadhabits.app.ui.components.InfoTip
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Motion
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.LinkSpec
import com.breakingbadhabits.core.SwipePreview
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.breakingbadhabits.core.QuickTask
import com.breakingbadhabits.core.Schedule
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What skipping [row] on [date] costs in heat (or, once skipped, cost), from the same count
 * midnight uses. The one place the screens ask.
 */
fun skipHeatFor(ledger: Ledger?, row: HabitDay, date: LocalDate): Int = ledger?.heatForSkip(row, date) ?: 0

/** Whether [row] can be skipped (or snoozed) on the day shown: due, untouched, fixed-schedule. */
fun canPark(row: HabitDay, future: Boolean): Boolean =
    !future && !row.skipped && !row.snoozed && !row.complete && row.progress == 0 && (row.canSkip || row.canSnooze)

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
        row.moved -> "Moved to tomorrow"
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
    /** Covered by another quest done today (push-ups on a Workout day): greyed, at the bottom. */
    val covered = row.coveredBy != null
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
            // Fresh: flat rows, a border only while one is being dragged.
            .then(
                if (Bbh.fresh && !lifted) Modifier
                else Modifier.border(if (lifted) 2.dp else 1.dp, if (lifted) Bbh.Primary else Bbh.Outline, shape)
            )
            .drawBehind { drawRect(stripColor, size = Size(3.dp.toPx(), size.height)) }
            .clickable(onClickLabel = "Open details", onClick = onOpen)
            .padding(top = Space.rowV, bottom = Space.rowV, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        handle()
        Box(
            Modifier.size(Space.emojiTile).clip(if (Bbh.fresh) CircleShape else RoundedCornerShape(Radius.md))
                .background(Bbh.Surface2)
                .alpha(if (covered) .4f else if (future || parked) .6f else 1f),
            contentAlignment = Alignment.Center,
        ) {
            Text(row.habit.emoji, fontSize = if (Bbh.compact) 18.sp else 22.sp)
        }
        Spacer(Modifier.width(Space.md))
        Column(
            Modifier.weight(1f).alpha(if (covered) .5f else if (future || parked) .6f else 1f),
            verticalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            Text(
                row.habit.name,
                style = BbhType.Title,
                fontSize = if (Bbh.compact) 15.sp else 16.sp,
                color = if (row.complete || covered) Bbh.Muted else Bbh.Text,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                val due = row.habit.dueOn?.takeIf { row.habit.schedule is Schedule.UntilDone && !row.complete }
                val overdue = due != null && QuickTask.isOverdue(due, GameClock.today())
                val warn = row.lateFor != null || row.carried
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(subline(row, skipHeat), style = BbhType.Caption, color = when {
                        overdue -> Bbh.Danger
                        warn -> Bbh.Warning
                        else -> Bbh.Muted
                    }, fontWeight = if (overdue) FontWeight.SemiBold else null,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    notOwedWhy(row)?.let { InfoTip(it, title = "Not in today's count", size = 14.dp) }
                }
                if (row.streak > 1) Text("🔥 ${row.streak}", style = BbhType.Caption, color = Bbh.Rust,
                    fontWeight = FontWeight.SemiBold)
                if (row.habit.autoRule != AutoRule.None && !row.habit.autoRule.manual) Chip("⚡ auto", Bbh.Primary)
            }
            if (autoStatus != null && !future && !Bbh.compact) {
                Text(autoStatus, style = BbhType.Caption, color = if (row.complete) Bbh.Success else Bbh.Primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (row.habit.link != null) {
            IconButton(onClick = onLink) {
                if (LinkSpec.decode(row.habit.link) is LinkSpec.VideoPicker) {
                    Icon(Icons.Filled.PlayArrow, "Pick a video", tint = Bbh.Muted, modifier = Modifier.size(22.dp))
                } else {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open link", tint = Bbh.Muted, modifier = Modifier.size(20.dp))
                }
            }
        }
        QuestCheck(row, future, onClick = if (canHand) onCheck else onOpen,
            modifier = Modifier.alpha(if (covered) .35f else 1f))
    }
}

/** The short line under a quest's name: what's special about today, or how often it's due. */
fun subline(row: HabitDay, skipHeat: Int, today: LocalDate = GameClock.today()): String = when {
    row.coveredBy != null -> "○ not needed · ${row.coveredBy?.name} done"
    row.notNeeded && row.weekTarget != null -> "○ not needed today · done this ${row.period}"
    row.notOwed && row.weekTarget != null -> "✓ done this ${row.period}"
    row.notNeeded && row.habit.autoRule is AutoRule.BudgetClean -> "○ not needed today · nothing came in"
    row.notOwed -> "✓ extra · not due today"
    row.excused -> "○ no data that day · not counted"
    row.honestMiss -> "✓ honest miss: logged everything" + (row.overByKcal?.let { ", over by %,d kcal".format(it) } ?: "")
    row.skipped -> "⏭ skipped · +$skipHeat heat"
    // N a week / N a month and can-slide quests are snoozed, never "moved".
    row.snoozed && (row.flexible || row.periodQuest || row.habit.schedule is Schedule.UntilDone) ->
        "💤 snoozed · back tomorrow, no cost"
    row.moved -> "➡ moved to tomorrow"
    row.snoozed -> "💤 snoozed to tomorrow"
    row.carried && row.owed > row.habit.target -> "⏩ 2× today · snoozed from yesterday"
    row.carried -> "➡ moved from yesterday · due today"
    row.lateFor != null -> "⏰ sliding since " +
        row.lateFor!!.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    row.mustToday -> "⚠ ${row.weekDone ?: 0} / ${row.weekTarget} this week · do today or lose one" +
        (if (row.weekLost > 0) " · ${row.weekLost} lost" else "")
    row.weekTarget != null -> "↻ ${row.weekDone ?: 0} / ${row.weekTarget} this ${row.period}" +
        (if (row.weekLost > 0) " · ${row.weekLost} lost" else "")
    row.habit.dueOn != null && row.habit.schedule is Schedule.UntilDone && !row.complete ->
        "📅 " + QuickTask.dueLabel(row.habit.dueOn!!, today)
    row.target > 1 -> "${row.progress} / ${row.target} · " + HabitCodec.describe(row.habit.schedule)
    else -> "↻ " + HabitCodec.describe(row.habit.schedule)
}

/** Why a row that isn't owed today sits at the bottom and doesn't count; null for the rest. */
fun notOwedWhy(row: HabitDay): String? = when {
    row.coveredBy != null -> "${row.coveredBy?.name ?: "Another quest"} is done today, and it covers this one, " +
        "so today doesn't ask for it. It isn't in today's count or %, it earns no XP and adds no heat, " +
        "and your streak carries on. Uncheck ${row.coveredBy?.name ?: "it"} and this is due again."
    !row.notOwed -> null
    row.habit.autoRule is AutoRule.BudgetClean -> "Nothing came into YNAB today, so there was nothing to do. " +
        "It isn't in today's count or %, and your streak carries on. If something comes in, it's back on the list."
    row.weekTarget != null -> "You already did this for the ${row.period}, so today doesn't ask for it. " +
        "It counted on the day you did it, so it isn't in today's count or %. " +
        "It stays here, ticked, until the ${row.period} is over."
    else -> "This isn't due today, so it isn't in today's count or %. Doing it anyway is fine."
}

/** How far a quest row has to travel for each swipe stage. */
object SwipeStages {
    /** Left: past this, letting go skips. */
    val skip = 96.dp
    /** Left: past this, letting go snoozes to tomorrow (only where snoozing is allowed). */
    val snooze = 196.dp
    /** Right: past this, letting go checks it off. */
    val done = 96.dp
    /** How far the row can be pulled at all, with and without a second stage. */
    val maxLeftSnooze = 240.dp
    val maxLeftSkip = 160.dp
    val maxRight = 160.dp
}

private enum class Stage { NONE, DONE, SKIP, SNOOZE, UNDO }

/**
 * Taking an action back by swiping the way it was made: right on a quest checked off by hand
 * clears the check, left on a skipped, snoozed or moved quest puts it back on today's list.
 */
data class SwipeUndo(
    /** True when the undo is a right swipe (un-check); false for a left one (un-skip, un-snooze). */
    val right: Boolean,
    /** What the strip says, e.g. "Undo skip". */
    val label: String,
    /** The smaller line under it. */
    val sub: String,
)

/** The undo a row offers, if any. Only where the matching detail-view button would show. */
fun swipeUndoFor(row: HabitDay, future: Boolean): SwipeUndo? = when {
    future -> null
    row.skipped -> SwipeUndo(right = false, "Undo skip", "back on the list")
    row.snoozed -> SwipeUndo(right = false, if (row.moved) "Undo move" else "Undo snooze", "back on today")
    row.complete && row.manual > 0 && row.habit.checkableByHand ->
        SwipeUndo(right = true, "Undo", "not done")
    else -> null
}

/**
 * Swipe a quest row by distance, never speed. The revealed strip always says what letting go
 * will do, with a haptic tick each time that changes, and what it's worth: when the drag starts,
 * [preview] replays the game with each action (core WhatIf), so the strip shows the exact XP and
 * heat, the same numbers the popup will then show.
 *  - right past [SwipeStages.done]: ✓ +13 XP (green), only for quests checkable by hand
 *  - left past [SwipeStages.skip]: ⏭ +3 heat (yellow)
 *  - left past [SwipeStages.snooze]: 💤 Snooze (blue), only where snoozing is allowed
 * Quests that can't be skipped have no left swipe at all. Letting go short of the first stage
 * does nothing, and the row always springs back. The detail view is a tap away, not a swipe.
 *
 * [undo] takes an action back by swiping the same way it was made, past the first stage: right
 * on a quest checked off, left on a skipped or snoozed one (↩, neutral grey).
 */
@Composable
fun SwipeRow(
    canCheck: Boolean,
    canSkip: Boolean,
    canSnooze: Boolean,
    skipHeat: Int,
    onCheck: () -> Unit,
    onSkip: () -> Unit,
    onSnooze: () -> Unit,
    modifier: Modifier = Modifier,
    /** "month" for a quest that pays when its month is judged; null otherwise (N a week pays on the day). */
    period: String? = null,
    preview: (suspend () -> SwipePreview?)? = null,
    undo: SwipeUndo? = null,
    onUndo: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    var worth by remember { mutableStateOf<SwipePreview?>(null) }
    val askPreview by rememberUpdatedState(preview)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val skipAt = with(density) { SwipeStages.skip.toPx() }
    val snoozeAt = with(density) { SwipeStages.snooze.toPx() }
    val doneAt = with(density) { SwipeStages.done.toPx() }
    val maxLeftSnooze = with(density) { SwipeStages.maxLeftSnooze.toPx() }
    val maxLeftSkip = with(density) { SwipeStages.maxLeftSkip.toPx() }
    val maxRight = with(density) { SwipeStages.maxRight.toPx() }

    // The gesture outlives recompositions; always act on the latest row and callbacks.
    val check by rememberUpdatedState(canCheck)
    val skip by rememberUpdatedState(canSkip)
    val snooze by rememberUpdatedState(canSnooze)
    // With no skip (N a week), snooze is the first and only left stage.
    val snoozeFrom = if (canSkip) snoozeAt else skipAt
    val doCheck by rememberUpdatedState(onCheck)
    val doSkip by rememberUpdatedState(onSkip)
    val doSnooze by rememberUpdatedState(onSnooze)
    val back by rememberUpdatedState(undo)
    val doUndo by rememberUpdatedState(onUndo)
    val undoRight = undo?.right == true
    val undoLeft = undo?.right == false

    fun stageAt(x: Float): Stage = when {
        back?.right == true && x >= doneAt -> Stage.UNDO
        back?.right == false && x <= -skipAt -> Stage.UNDO
        x >= doneAt && check -> Stage.DONE
        x <= -snoozeFrom && snooze -> Stage.SNOOZE
        x <= -skipAt && skip -> Stage.SKIP
        else -> Stage.NONE
    }

    var stage by remember { mutableStateOf(Stage.NONE) }

    Box(
        modifier.fillMaxWidth().pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = {
                    stage = Stage.NONE
                    worth = null
                    askPreview?.let { ask -> scope.launch { worth = ask() } }
                },
                onDragEnd = {
                    when (stageAt(offset.value)) {
                        Stage.DONE -> doCheck()
                        Stage.SKIP -> doSkip()
                        Stage.SNOOZE -> doSnooze()
                        Stage.UNDO -> doUndo()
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
                    val undoing = back
                    val lastAt = if (snooze && undoing == null) snoozeFrom else skipAt
                    // Past the last stage the row drags heavy, so it's clear there's nothing further.
                    val resist = if ((x <= -lastAt && dx < 0) || (x >= doneAt && dx > 0)) 0.35f else 1f
                    val minX = when {
                        undoing?.right == false -> -maxLeftSkip
                        !skip && !snooze -> 0f
                        // Snooze needs the wider strip for its label, even when it's the only stage.
                        snooze -> -maxLeftSnooze
                        else -> -maxLeftSkip
                    }
                    val maxX = if (check || undoing?.right == true) maxRight else 0f
                    val next = (x + dx * resist).coerceIn(minX, maxX)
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
        // Short of the first stage, the strip previews it in muted colours.
        val shown = when {
            current != Stage.NONE -> current
            x > 0f -> if (undoRight) Stage.UNDO else Stage.DONE
            undoLeft -> Stage.UNDO
            skip -> Stage.SKIP
            else -> Stage.SNOOZE
        }
        val bg by animateColorAsState(
            when (current) {
                Stage.NONE -> Bbh.Surface2
                Stage.DONE -> Bbh.Success
                Stage.SKIP -> Bbh.Warning
                Stage.SNOOZE -> Bbh.Primary
                Stage.UNDO -> Bbh.Surface3
            },
            tween(Motion.quick), label = "swipeBg",
        )
        val ink = when (current) {
            Stage.NONE -> Bbh.Muted
            Stage.DONE -> Color(0xFF0B1A0D)
            Stage.SKIP -> Color.Black
            Stage.SNOOZE -> Color(0xFF00222F)
            Stage.UNDO -> Bbh.Text
        }
        if (x != 0f) {
            val revealed = with(density) { abs(x).toDp() }
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(Radius.lg)).background(bg)) {
                Box(
                    Modifier.align(if (x < 0) Alignment.CenterEnd else Alignment.CenterStart)
                        .fillMaxHeight().width(revealed).clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    val words = if (shown == Stage.UNDO && undo != null) {
                        StageText(Icons.AutoMirrored.Filled.Undo, undo.label, undo.sub)
                    } else stageText(shown, worth, skipHeat, period)
                    StageLabel(words, ink, revealed)
                }
            }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

/** What a swipe stage's strip says: a short headline and, under it, a smaller why. */
private data class StageText(val icon: ImageVector?, val title: String, val sub: String?)

/**
 * The words for [stage], from [worth] once the replay is back (until then, the plain action).
 * Kept tiny: the number first, the action under it.
 */
private fun stageText(stage: Stage, worth: SwipePreview?, skipHeat: Int, period: String?): StageText = when (stage) {
    Stage.DONE -> {
        val p = worth?.done
        when {
            p == null -> StageText(Icons.Filled.Check, "Done", null)
            p.partial -> StageText(Icons.Filled.Check, "${p.progress} / ${p.target}", "XP at ${p.target}/${p.target}")
            p.xp > 0 -> StageText(
                Icons.Filled.Check, "+${p.xp} XP",
                when {
                    p.perfect -> "perfect day!"
                    p.heatTonight < 0 -> "${p.heatTonight} heat tonight".replace("-", "−")
                    else -> "Done"
                },
            )
            period != null -> StageText(Icons.Filled.Check, "Done", "pays at the ${period}'s end")
            else -> StageText(Icons.Filled.Check, "Done", "no XP change")
        }
    }
    Stage.SKIP -> {
        val heat = worth?.skip?.heatNow ?: skipHeat
        val resets = (worth?.skip?.streakLost ?: 0) > 0
        StageText(Icons.Filled.SkipNext, "+$heat heat", if (resets) "skip · streak resets" else "skip · 0 XP")
    }
    Stage.SNOOZE -> {
        // Short, like skip, so it shows as soon as the snooze mark is reached.
        val p = worth?.snooze
        when {
            p == null -> StageText(Icons.Filled.Snooze, "Snooze", null)
            else -> StageText(Icons.Filled.Snooze, if (p.heatNow > 0) "+${p.heatNow} heat" else "0 heat", "snooze · 0 XP")
        }
    }
    Stage.NONE, Stage.UNDO -> StageText(null, "", null)
}

/**
 * Icon and headline side by side, the why in small type under the headline, never wrapped. It
 * is measured at its full width and stays invisible until the revealed strip can hold all of it
 * (plus a margin), so it is never drawn cut off.
 */
@Composable
private fun StageLabel(text: StageText, color: Color, room: Dp) {
    val icon = text.icon ?: return
    val density = LocalDensity.current
    var width by remember(text) { mutableStateOf<Dp?>(null) }
    val w = width
    val fits = w != null && room >= w + Space.lg
    val alpha by animateFloatAsState(if (fits) 1f else 0f, tween(Motion.quick), label = "stageLabel")
    Row(
        Modifier
            .wrapContentWidth(unbounded = true)
            .onSizeChanged { width = with(density) { it.width.toDp() } }
            .graphicsLayer { this.alpha = if (fits) alpha else 0f },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs + Space.xxs),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Column {
            Text(text.title, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false)
            text.sub?.let {
                Text(it, color = color.copy(alpha = .8f), fontSize = 11.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}
