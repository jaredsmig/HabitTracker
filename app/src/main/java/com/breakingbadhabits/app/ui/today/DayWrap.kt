package com.breakingbadhabits.app.ui.today

import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.core.EndOfDayWrap
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.SwipePreview
import com.breakingbadhabits.core.WrapCard
import com.breakingbadhabits.core.WrapRecap
import com.breakingbadhabits.core.WrapStreak
import com.breakingbadhabits.core.heatChange
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** How far a card has to travel before letting go acts. Distance only, never speed, as on Today. */
private val ThrowAt = 110.dp

/** The card on Today that opens the wrap: shown any time of day while quests are still open. */
@Composable
fun WrapEntryCard(open: Int, onClick: () -> Unit) {
    BbhCard(Modifier.fillMaxWidth(), accent = Bbh.Primary, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🌙", fontSize = 26.sp)
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text("Wrap up the day", style = BbhType.Title, color = Bbh.Text)
                Text(
                    if (open == 1) "1 quest left. Swipe right if done, left for not now."
                    else "$open quests left. Swipe right if done, left for not now.",
                    style = BbhType.Caption, color = Bbh.Muted,
                )
            }
            Text("›", fontSize = 28.sp, color = Bbh.Muted)
        }
    }
}

/** The four ways a card goes: Done, Skip, Snooze, or Not now (left open and untouched). */
private enum class Throw { DONE, SKIP, SNOOZE, LATER }

/**
 * The end-of-day wrap: today's open quests as a deck of cards. Swipe right for Done (the whole
 * quest), left for Not now (it stays open and untouched, and is dealt
 * again the next time the wrap opens), up to skip and down to snooze, each only where Today would
 * allow it; the buttons do the same. Each
 * card says what each swipe is worth, from the same replay Today's swipes use. After the last
 * card, a recap read from the replay.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayWrapDialog(vm: TodayViewModel, onClose: () -> Unit) {
    val session by vm.wrap.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val s = session ?: return
    var index by remember(s) { mutableStateOf(0) }
    // The card on show: the first from [index] still open (a workout done can take push-ups off).
    val shown = EndOfDayWrap.nextOpen(s.deck, index, ui.allRows)
    /** The card before the last one handled, and whether that one was an action (vs. Not now). */
    var undoTo by remember(s) { mutableStateOf<Int?>(null) }
    var undoAction by remember(s) { mutableStateOf(false) }

    // The system bars' sizes, read from the app's own window. Android 15 (target SDK 35) draws
    // every window edge to edge, this dialog's too, but the dialog's Compose content was told the
    // bars take no space, so "Back to Today" ended up under the gesture handle. The app's window
    // always knows the real sizes, so they're read here, outside the dialog, and padded by below
    // (whichever is larger per side, in case the dialog does get its own).
    val hostView = LocalView.current
    val config = LocalConfiguration.current
    val bars = remember(hostView, config) {
        ViewCompat.getRootWindowInsets(hostView)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
    }
    val hostInsets = WindowInsets(bars?.left ?: 0, bars?.top ?: 0, bars?.right ?: 0, bars?.bottom ?: 0)

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        FillScreen()
        Column(
            Modifier.fillMaxSize().background(Bbh.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing.union(hostInsets))
                .padding(horizontal = Space.screen, vertical = Space.sm),
        ) {
            // Top bar: close, title with the count, undo.
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close", tint = Bbh.Muted) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Wrap up the day", style = BbhType.Title, color = Bbh.Text)
                    if (shown < s.deck.size) {
                        Text("${shown + 1} of ${s.deck.size}", style = BbhType.Caption, color = Bbh.Muted)
                    }
                }
                val back = undoTo
                IconButton(
                    onClick = {
                        if (back != null) {
                            if (undoAction) vm.undo()
                            index = back
                            undoTo = null
                        }
                    },
                    enabled = back != null,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo last card",
                        tint = if (back != null) Bbh.Text else Bbh.Muted.copy(alpha = .3f))
                }
            }
            if (shown < s.deck.size) {
                // Progress dots as a thin bar.
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Bbh.Surface2)) {
                    Box(
                        Modifier.fillMaxWidth(shown.toFloat() / s.deck.size).height(3.dp).clip(CircleShape)
                            .background(Bbh.Primary),
                    )
                }
                Spacer(Modifier.height(Space.lg))
                val card = s.deck[shown]
                val row = ui.allRows.firstOrNull { it.habit.id == card.id } ?: card.row
                val next = s.deck.getOrNull(EndOfDayWrap.nextOpen(s.deck, shown + 1, ui.allRows))
                // Moves on from the card that was handled, named by id. A swiped card only calls
                // this once it has flown off, and by then its check-in may have landed and put the
                // next card on show; moving on from "the card on show" skipped that one unseen.
                fun advance(done: WrapCard, acted: Boolean) {
                    val to = EndOfDayWrap.afterThrow(s.deck, index, done.id)
                    if (to == index) return
                    undoTo = to - 1
                    undoAction = acted
                    index = to
                }
                fun act(on: WrapCard, t: Throw): Boolean {
                    val r = ui.allRows.firstOrNull { it.habit.id == on.id } ?: on.row
                    return when (t) {
                        Throw.DONE -> vm.finish(r)
                        Throw.SKIP -> { vm.mark(r, MarkKind.SKIP); true }
                        Throw.SNOOZE -> { vm.mark(r, MarkKind.SNOOZE); true }
                        // Not now changes nothing: the quest stays open, as if the card was never dealt.
                        Throw.LATER -> true
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // The next card waits underneath, a little smaller.
                    if (next != null) {
                        val nextRow = ui.allRows.firstOrNull { it.habit.id == next.id } ?: next.row
                        Box(Modifier.graphicsLayer { scaleX = .94f; scaleY = .94f; translationY = 28f; alpha = .7f }) {
                            WrapCardFace(nextRow, next, worth = null, skipHeat = 0)
                        }
                    }
                    SwipeCard(
                        key = card.id,
                        card = card,
                        row = row,
                        ledger = ui.game?.ledger,
                        preview = { vm.preview(row, card.canDone, card.canSkip, card.canSnooze, full = true) },
                        skipHeat = skipHeatFor(ui.game?.ledger, row, s.date),
                        onThrow = { c, t -> act(c, t) },
                        onGone = { c, t -> advance(c, acted = t != Throw.LATER) },
                    )
                }
                Spacer(Modifier.height(Space.lg))
                WrapButtons(
                    card = card,
                    onSkip = { if (act(card, Throw.SKIP)) advance(card, true) },
                    onSnooze = { if (act(card, Throw.SNOOZE)) advance(card, true) },
                    onLater = { if (act(card, Throw.LATER)) advance(card, false) },
                    onDone = { if (act(card, Throw.DONE)) advance(card, true) },
                )
                Spacer(Modifier.height(Space.sm))
            } else {
                val ledger = ui.game?.ledger
                if (ledger != null) {
                    val recap = remember(ledger, s) { EndOfDayWrap.recap(s.before, ledger, s.date, s.deck) }
                    WrapRecapView(recap, Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Back to Today") }
                Spacer(Modifier.height(Space.sm))
            }
        }
    }
}

/**
 * Makes the wrap's pop-up window cover the whole screen, bars included. Without this the window
 * is kept out of the status and navigation bars by Android, yet its content is measured as tall
 * as the whole screen, so the bottom (the round buttons, "Back to Today") ran off the end. With
 * the window over the full screen, the content's height is the window's, and the padding by the
 * bars' sizes in [DayWrapDialog] keeps everything clear of them. Newer Compose versions set the
 * same flags themselves for an edge-to-edge dialog; this one doesn't.
 */
@Composable
private fun FillScreen() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window) {
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
        )
        val attrs = window.attributes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            attrs.fitInsetsTypes = 0
            attrs.fitInsetsSides = 0
        }
        window.attributes = attrs
        onDispose { }
    }
}

/**
 * The top card: dragged freely, tilting as it goes. Let go past [ThrowAt] right (Done), left
 * (Skip) or up (Snooze), where that swipe is allowed, and it flies off and [onThrow] acts; short
 * of it, or if [onThrow] says no (a check that was stopped), it springs back. Both callbacks
 * name the card the gesture started on.
 */
@Composable
private fun SwipeCard(
    key: Long,
    card: WrapCard,
    row: HabitDay,
    /** The replay as it stands: a new one means [preview]'s figures have to be worked out again. */
    ledger: Ledger?,
    preview: suspend () -> SwipePreview?,
    skipHeat: Int,
    onThrow: (WrapCard, Throw) -> Boolean,
    onGone: (WrapCard, Throw) -> Unit,
) {
    val x = remember(key) { Animatable(0f) }
    val y = remember(key) { Animatable(0f) }
    var worth by remember(key) { mutableStateOf<SwipePreview?>(null) }
    val ask by rememberUpdatedState(preview)
    // What each swipe is worth, worked out again whenever the game moves. The last card's skip can
    // land after this card is already up, and it changes what this one costs without changing
    // this quest's own row, so the row alone isn't enough to go by.
    LaunchedEffect(key, row, ledger) { worth = ask() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val at = with(density) { ThrowAt.toPx() }
    val doThrow by rememberUpdatedState(onThrow)
    val gone by rememberUpdatedState(onGone)

    fun aimed(dx: Float, dy: Float): Throw? = when {
        // Up and down win when the drag is mostly vertical; right and left otherwise.
        -dy > at && -dy > abs(dx) -> if (card.canSkip) Throw.SKIP else null
        dy > at && dy > abs(dx) -> if (card.canSnooze) Throw.SNOOZE else null
        dx > at && card.canDone -> Throw.DONE
        dx < -at -> Throw.LATER
        else -> null
    }
    var aim by remember(key) { mutableStateOf<Throw?>(null) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = with(density) { maxWidth.toPx() }
        Box(
            Modifier
                .offset { IntOffset(x.value.roundToInt(), y.value.roundToInt()) }
                .graphicsLayer { rotationZ = (x.value / w) * 14f }
                .pointerInput(key) {
                    // The card this gesture belongs to, held so the throw acts on it and moves on
                    // from it even if another card is on show by the time it has flown off.
                    val mine = card
                    // Where the drag has got to, kept here so fast moves within one frame all count.
                    var px = 0f
                    var py = 0f
                    detectDragGestures(
                        onDragStart = {
                            aim = null
                            px = x.value
                            py = y.value
                        },
                        onDragEnd = {
                            val t = aimed(px, py)
                            aim = null
                            scope.launch {
                                if (t != null && doThrow(mine, t)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val tx = when (t) { Throw.DONE -> w * 1.5f; Throw.LATER -> -w * 1.5f; Throw.SKIP, Throw.SNOOZE -> px }
                                    val ty = when (t) { Throw.SKIP -> -w * 2.2f; Throw.SNOOZE -> w * 2.2f; else -> py }
                                    launch { x.animateTo(tx, tween(220)) }
                                    y.animateTo(ty, tween(220))
                                    gone(mine, t)
                                } else {
                                    launch { x.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                    y.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                        },
                        onDragCancel = {
                            aim = null
                            scope.launch { x.animateTo(0f) }
                            scope.launch { y.animateTo(0f) }
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            px += drag.x
                            py += drag.y
                            val nx = px
                            val ny = py
                            scope.launch { x.snapTo(nx) }
                            scope.launch { y.snapTo(ny) }
                            val next = aimed(nx, ny)
                            if (next != aim) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                aim = next
                            }
                        },
                    )
                },
        ) {
            WrapCardFace(row, card, worth, skipHeat, aim = aim, pull = (abs(x.value) + abs(y.value)) / at)
        }
    }
}

/** The words and colour of a swipe's stamp on the card and its line at the bottom. */
private data class WrapStamp(val icon: ImageVector, val title: String, val sub: String, val color: Color)

private fun stampFor(t: Throw, worth: SwipePreview?, skipHeat: Int): WrapStamp = when (t) {
    Throw.DONE -> {
        val p = worth?.done
        WrapStamp(
            Icons.Filled.Check,
            if (p != null && p.xp != 0L) (if (p.xp > 0) "+${p.xp} XP" else "−${-p.xp} XP") else "Done",
            when {
                p == null -> "done"
                p.perfect -> "perfect day!"
                p.heatTonight < 0 -> "done · ${p.heatTonight} heat tonight".replace("-", "−")
                else -> "done"
            },
            Bbh.Success,
        )
    }
    Throw.SKIP -> {
        val p = worth?.skip
        val heat = p?.heatNow ?: skipHeat
        WrapStamp(Icons.Filled.SkipNext, heatChange(heat), if ((p?.streakLost ?: 0) > 0) "skip · streak resets" else "skip · 0 XP", Bbh.Warning)
    }
    Throw.LATER -> WrapStamp(Icons.Filled.Schedule, "Not now", "stays open · comes back", Bbh.Muted)
    Throw.SNOOZE -> {
        val p = worth?.snooze
        WrapStamp(
            Icons.Filled.Snooze,
            if (p != null && p.heatNow > 0) "+${p.heatNow} heat" else "Snooze",
            if ((p?.streakLost ?: 0) > 0) "tomorrow · streak resets" else "back tomorrow",
            Bbh.Primary,
        )
    }
}

/**
 * One card: the quest big, its streak, and along the bottom what each allowed swipe is worth.
 * While dragging, the aimed swipe's stamp shows on the card, fading in with [pull].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WrapCardFace(
    row: HabitDay,
    card: WrapCard,
    worth: SwipePreview?,
    skipHeat: Int,
    aim: Throw? = null,
    pull: Float = 0f,
) {
    val shape = RoundedCornerShape(Radius.xl)
    Box(
        Modifier
            .fillMaxWidth()
            // Up to 420dp tall, less on a short screen, so it never runs into the buttons below.
            .heightIn(max = 420.dp)
            .fillMaxHeight()
            .shadow(10.dp, shape)
            .clip(shape)
            .background(Bbh.Surface1)
            .semantics { contentDescription = "${row.habit.name}. Swipe right for done, left for not now, up to skip, down to snooze." },
    ) {
        Column(
            Modifier.fillMaxSize().padding(Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(Bbh.Surface2),
                contentAlignment = Alignment.Center,
            ) { Text(row.habit.emoji, fontSize = 48.sp) }
            Spacer(Modifier.height(Space.lg))
            Text(
                row.habit.name, style = BbhType.ScreenTitle, color = Bbh.Text, textAlign = TextAlign.Center,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Space.sm))
            Text(subline(row, skipHeat), style = BbhType.Caption, color = Bbh.Muted, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (row.streak > 0) {
                Spacer(Modifier.height(Space.sm))
                Text(
                    "🔥 ${row.streak}-day streak", color = Bbh.Rust, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                )
            }
            if (row.target > 1) {
                Spacer(Modifier.height(Space.xs))
                Text("${row.progress} of ${row.target} so far · done finishes it", style = BbhType.Caption, color = Bbh.Muted)
            }
            Spacer(Modifier.weight(1f))
            // What each swipe is worth, in the direction it goes.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                WorthHint(stampFor(Throw.LATER, worth, skipHeat), "←", Alignment.Start)
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    WorthHint(if (card.canSkip) stampFor(Throw.SKIP, worth, skipHeat) else null, "↑", Alignment.CenterHorizontally)
                    WorthHint(if (card.canSnooze) stampFor(Throw.SNOOZE, worth, skipHeat) else null, "↓", Alignment.CenterHorizontally)
                }
                WorthHint(if (card.canDone) stampFor(Throw.DONE, worth, skipHeat) else null, "→", Alignment.End)
            }
            if (!card.canDone) {
                Spacer(Modifier.height(Space.sm))
                Text("⚡ Checks itself off from its data", style = BbhType.Caption, color = Bbh.Primary)
            }
        }
        // The stamp for the swipe being aimed at.
        if (aim != null) {
            val st = stampFor(aim, worth, skipHeat)
            val a = pull.coerceIn(0f, 1f)
            Box(
                Modifier
                    .align(
                        when (aim) {
                            Throw.DONE -> Alignment.TopStart
                            Throw.LATER -> Alignment.TopEnd
                            Throw.SKIP -> Alignment.BottomCenter
                            Throw.SNOOZE -> Alignment.TopCenter
                        },
                    )
                    .padding(Space.xl)
                    .graphicsLayer {
                        alpha = a
                        rotationZ = when (aim) { Throw.DONE -> -12f; Throw.LATER -> 12f; Throw.SKIP, Throw.SNOOZE -> 0f }
                    }
                    .clip(RoundedCornerShape(Radius.sm))
                    .background(st.color.copy(alpha = .16f))
                    .padding(horizontal = Space.md, vertical = Space.sm),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(st.icon, null, tint = st.color, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(Space.xs))
                        Text(st.title, color = st.color, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                    }
                    Text(st.sub, color = st.color, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun WorthHint(stamp: WrapStamp?, arrow: String, align: Alignment.Horizontal) {
    Column(Modifier.width(96.dp), horizontalAlignment = align) {
        if (stamp != null) {
            Text(arrow, color = stamp.color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(stamp.title, color = stamp.color, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Text(stamp.sub, color = Bbh.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The same four choices as buttons, for one hand or no swiping. */
@Composable
private fun WrapButtons(card: WrapCard, onSkip: () -> Unit, onSnooze: () -> Unit, onLater: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundAction(Icons.Filled.Schedule, "Not now", Bbh.Muted, true, onLater)
        RoundAction(Icons.Filled.SkipNext, "Skip", Bbh.Warning, card.canSkip, onSkip)
        RoundAction(Icons.Filled.Snooze, "Snooze", Bbh.Primary, card.canSnooze, onSnooze)
        RoundAction(Icons.Filled.Check, "Done", Bbh.Success, card.canDone, onDone, big = true)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, color: Color, enabled: Boolean, onClick: () -> Unit, big: Boolean = false) {
    val size = if (big) 64.dp else 52.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(if (enabled) color.copy(alpha = .18f) else Bbh.Surface1)
                .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = if (enabled) color else Bbh.Muted.copy(alpha = .35f), modifier = Modifier.size(if (big) 30.dp else 24.dp))
        }
        Text(label, style = BbhType.Caption, color = if (enabled) Bbh.Text else Bbh.Muted.copy(alpha = .5f))
    }
}

/** The closing screen: what the wrap did to the day, from the replay. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WrapRecapView(recap: WrapRecap, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (recap.perfect) "🏆" else "🌙", fontSize = 56.sp)
        Text(
            if (recap.perfect) "Perfect day" else "Day wrapped",
            style = BbhType.ScreenTitle, color = Bbh.Text,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatTile("${recap.done}", "done", Modifier.weight(1f), color = Bbh.Success)
            StatTile("${recap.skipped}", "skipped", Modifier.weight(1f), color = Bbh.Warning)
            StatTile("${recap.snoozed}", "snoozed", Modifier.weight(1f), color = Bbh.Primary)
            StatTile("${recap.leftOpen}", "still open", Modifier.weight(1f), color = if (recap.leftOpen > 0) Bbh.Danger else Bbh.Muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            val xp = recap.xp
            StatTile(
                (if (xp >= 0) "+$xp" else "−${-xp}") + " XP", "from the wrap", Modifier.weight(1f),
                color = if (xp >= 0) Bbh.Success else Bbh.Danger,
            )
            StatTile("${recap.dayXp} XP", "today", Modifier.weight(1f))
            val before = recap.heatTonightBefore
            val after = recap.heatTonightAfter
            StatTile(
                if (before == after) "$after" else "$before → $after", "heat tonight", Modifier.weight(1f),
                color = when {
                    after < before -> Bbh.Success
                    after > before -> Bbh.Danger
                    else -> Bbh.Text
                },
            )
        }
        StreakGroup("Streaks kept", recap.kept, Bbh.Rust)
        StreakGroup("Streaks reset", recap.lost, Bbh.Warning)
        StreakGroup("Ends at ${dayEndLabel()} unless done", recap.atRisk, Bbh.Danger)
        if (recap.leftOpen > 0) {
            Text(
                "Still-open quests count as misses when the day ends at ${dayEndLabel()}.",
                style = BbhType.Caption, color = Bbh.Muted, textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreakGroup(title: String, streaks: List<WrapStreak>, color: Color) {
    if (streaks.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(title, style = BbhType.Label, color = Bbh.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            streaks.forEach { st ->
                Text(
                    "${st.emoji} ${st.name} · 🔥 ${st.days}",
                    color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(color.copy(alpha = .14f))
                        .padding(horizontal = Space.md, vertical = Space.xs + Space.xxs),
                )
            }
        }
    }
}

/** "4am", "midnight": when the day ends, from Settings → Game rules. */
private fun dayEndLabel(): String = when (val h = GameClock.dayEndHour) {
    0 -> "midnight"
    12 -> "noon"
    else -> if (h < 12) "${h}am" else "${h - 12}pm"
}
