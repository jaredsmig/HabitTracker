package com.breakingbadhabits.app.ui.today

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.ui.components.Avatar
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.components.DayStatusCards
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.Reward
import com.breakingbadhabits.app.ui.components.RewardPopup
import com.breakingbadhabits.app.ui.components.TargetsStrip
import com.breakingbadhabits.app.ui.milestones.MilestoneCard
import com.breakingbadhabits.app.ui.milestones.forDisplay
import com.breakingbadhabits.core.MilestoneEvent
import com.breakingbadhabits.core.MilestoneEventKind
import com.breakingbadhabits.core.MilestoneState
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.AutoSource
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.MarkKind
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun TodayScreen(
    onEdit: (Long) -> Unit,
    onSettings: () -> Unit,
    onMilestones: () -> Unit,
    vm: TodayViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    var explain by remember { mutableStateOf<HabitDay?>(null) }
    var syncPanel by remember { mutableStateOf(false) }
    var reward by remember { mutableStateOf<Reward?>(null) }
    var levelUp by remember { mutableStateOf<SystemEvent.LevelUp?>(null) }
    var levelLost by remember { mutableStateOf<SystemEvent.LevelLost?>(null) }
    var milestoneHits by remember { mutableStateOf<List<MilestoneEvent>>(emptyList()) }

    LaunchedEffect(Unit) {
        var n = 0L
        vm.events.collect { event ->
            when (event) {
                is SystemEvent.Progress -> reward = Reward(
                    id = ++n,
                    header = when {
                        event.xpDelta < 0 -> "UNDONE"
                        event.done -> "QUEST CLEARED"
                        else -> "PROGRESS"
                    },
                    name = event.name, emoji = event.emoji,
                    amount = (if (event.xpDelta >= 0) "+" else "−") + kotlin.math.abs(event.xpDelta) + " XP",
                    positive = event.xpDelta >= 0, undoable = true,
                )
                is SystemEvent.Parked -> reward = Reward(
                    id = ++n,
                    header = if (event.kind == MarkKind.SKIP) "SKIPPED" else "SNOOZED TO TOMORROW",
                    name = event.name, emoji = event.emoji,
                    amount = if (event.kind == MarkKind.SKIP) "+${event.heat ?: 0} heat" else null,
                    positive = false, undoable = true,
                )
                is SystemEvent.LevelUp -> levelUp = event
                is SystemEvent.LevelLost -> levelLost = event
                // Several can land at once (a jump past two checkpoints): show them together.
                is SystemEvent.MilestoneHit -> milestoneHits = milestoneHits + event.event
            }
        }
    }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        vm.linkErrors.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(reward?.id) {
        if (reward != null) {
            delay(3500) // long enough to reach Undo
            reward = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Dragging reorders a local copy for instant feedback; the drop is then saved, and the
        // saved order flows back in. While a drag is in flight, incoming updates wait.
        var local by remember { mutableStateOf(ui.rows) }
        var draggedId by remember { mutableStateOf<Long?>(null) }
        // Keyed on the saved rows only: a drop is followed by the saved order arriving, which is
        // what re-syncs. Re-syncing on the drop itself would snap the row back for a moment.
        LaunchedEffect(ui.rows) { if (draggedId == null) local = ui.rows }
        val listState = rememberLazyListState()
        val reorderState = rememberReorderableLazyListState(listState) { from, to ->
            val f = local.indexOfFirst { it.habit.id == from.key }
            val t = local.indexOfFirst { it.habit.id == to.key }
            // Only quest rows trade places; the header items above them are not movable.
            if (f >= 0 && t >= 0) local = local.toMutableList().apply { add(t, removeAt(f)) }
        }
        val onDropped: () -> Unit = {
            val id = draggedId
            if (id != null) {
                val i = local.indexOfFirst { it.habit.id == id }
                if (i >= 0) vm.reorder(id, local.getOrNull(i - 1)?.habit?.id, local.getOrNull(i + 1)?.habit?.id)
            }
            draggedId = null
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ui.game?.let { game -> item { PlayerBar(game, onSettings) } }
            val dayTargets = ui.game?.ledger?.day(ui.date)?.targets.orEmpty()
            if (dayTargets.isNotEmpty()) item { TargetsStrip(dayTargets, targetStyle) }
            // The one or two milestones closest to their date; the rest are on the Player tab.
            val openMilestones = ui.game?.ledger?.milestones.orEmpty().forDisplay()
                .filter { it.state == MilestoneState.OPEN }.take(2)
            items(openMilestones, key = { "milestone-${it.milestone.id}" }) { status ->
                MilestoneCard(status, onClick = onMilestones)
            }
            // What is special about this day's judging: paused, shielded, or a redemption quest.
            val daySummary = ui.game?.ledger?.day(ui.date)
            if (daySummary != null && (daySummary.paused || daySummary.shieldUsed || daySummary.redemption != null)) {
                item {
                    DayStatusCards(daySummary, isToday = ui.date == LocalDate.now(), onResume = vm::resumeFromPause)
                }
            }
            item { WeekStrip(ui.date, onSelect = vm::select) }
            if (ui.rows.any { it.habit.autoRule != AutoRule.None }) {
                item { SyncLine(sync, onSync = vm::syncNow, onOpen = { syncPanel = true }) }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dayTitle(ui.date), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${ui.doneCount} / ${ui.dueCount} quests · ${ui.game?.ledger?.day(ui.date)?.xp ?: 0} XP",
                            color = Bbh.TextDim, fontSize = 13.sp, fontFamily = SystemFont)
                        // Heat's nightly drain (Classic) is shown apart: it is not what the day earned.
                        val drained = ui.game?.ledger?.day(ui.date)?.xpDrained ?: 0L
                        if (drained > 0) {
                            Text("−$drained XP drained by heat that night", color = Bbh.Heat, fontSize = 13.sp,
                                fontFamily = SystemFont)
                        }
                    }
                    IconButton(onClick = { vm.setHideCompleted(!ui.hideCompleted) }) {
                        Icon(
                            if (ui.hideCompleted) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            if (ui.hideCompleted) "Show completed" else "Hide completed",
                            tint = if (ui.hideCompleted) Bbh.Hazmat else Bbh.TextDim,
                        )
                    }
                    IconButton(onClick = { onEdit(0) }) { Icon(Icons.Filled.Add, "New quest", tint = Bbh.Crystal) }
                }
            }
            if (local.isEmpty()) {
                item {
                    Text(if (ui.hiddenDone > 0) "All done for the day." else "Nothing due. Rest day.",
                        color = Bbh.TextDim, modifier = Modifier.padding(16.dp))
                }
            }
            items(local, key = { it.habit.id }) { row ->
                ReorderableItem(reorderState, key = row.habit.id) { isDragging ->
                var actionsFor by remember { mutableStateOf(false) }
                val future = ui.date.isAfter(LocalDate.now())
                val parked = row.skipped || row.snoozed
                // What a skip of this quest costs today, from the same count midnight uses.
                val skipHeat = ui.game?.ledger?.heatForSkip(row, ui.date) ?: 0
                // Synced quests complete from their data; only ones allowed "by hand too" can be checked.
                val isAuto = !row.habit.checkableByHand
                SwipeRow(
                    canCheck = !future && !parked && !row.complete && !isAuto,
                    canPark = !future && !parked && !row.complete && row.progress == 0 && row.canSkip,
                    onCheck = { vm.tap(row) },
                    onSkip = { vm.mark(row, MarkKind.SKIP) },
                    onOptions = { actionsFor = true },
                ) {
                HabitRow(
                    row = row,
                    skipHeat = skipHeat,
                    future = ui.date.isAfter(LocalDate.now()),
                    autoStatus = ui.autoStatus[row.habit.id],
                    onTap = { if (isAuto) explain = row else vm.tap(row) },
                    onMinus = { vm.minusOne(row) },
                    onEdit = { onEdit(row.habit.id) },
                    onLink = { vm.openLink(row) },
                    onMark = { kind -> vm.mark(row, kind) },
                    isToday = ui.date == LocalDate.now(),
                    lifted = isDragging,
                    handle = {
                        Icon(
                            Icons.Filled.DragIndicator, "Drag to reorder", tint = Bbh.TextDim,
                            modifier = Modifier.size(22.dp).draggableHandle(
                                onDragStarted = { draggedId = row.habit.id },
                                onDragStopped = onDropped,
                            ),
                        )
                    },
                )
                }
                if (actionsFor) {
                    ParkDialog(
                        row = row,
                        skipHeat = skipHeat,
                        canSnooze = row.canSnooze && ui.date == LocalDate.now(),
                        onPick = { kind -> actionsFor = false; vm.mark(row, kind) },
                        onDismiss = { actionsFor = false },
                    )
                }
                }
            }
            if (ui.hiddenDone > 0) {
                item {
                    TextButton(onClick = { vm.setHideCompleted(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text("✓ ${ui.hiddenDone} completed hidden · Show", color = Bbh.TextDim)
                    }
                }
            }
        }
        RewardPopup(reward, popupStyle, onUndo = { reward = null; vm.undo() })
    }

    if (syncPanel) {
        SyncDialog(
            sync = sync,
            day = ui.game?.health?.get(LocalDate.now()),
            autoRows = ui.rows.filter { it.habit.autoRule != AutoRule.None },
            autoStatus = ui.autoStatus,
            showingToday = ui.date == LocalDate.now(),
            onSync = vm::syncNow,
            onDismiss = { syncPanel = false },
        )
    }

    explain?.let { row ->
        AutoExplainDialog(
            row = row,
            status = ui.autoStatus[row.habit.id],
            sync = sync,
            onSync = vm::syncNow,
            onDismiss = { explain = null },
        )
    }

    if (milestoneHits.isNotEmpty()) {
        val reached = milestoneHits.any { it.kind == MilestoneEventKind.REACHED }
        AlertDialog(
            onDismissRequest = { milestoneHits = emptyList() },
            confirmButton = { TextButton(onClick = { milestoneHits = emptyList() }) { Text("Continue") } },
            title = {
                Text(if (reached) "[SYSTEM] MILESTONE REACHED" else "[SYSTEM] MILESTONE", fontFamily = SystemFont,
                    color = if (reached) Bbh.Cash else Bbh.Crystal)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    milestoneHits.forEach { hit ->
                        Column {
                            Text("${hit.emoji}  ${hit.name}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(
                                when (hit.kind) {
                                    MilestoneEventKind.CHECKPOINT -> "${hit.percent}% of the way there."
                                    MilestoneEventKind.REACHED -> "You made it. Heat wiped to zero."
                                    MilestoneEventKind.PARTIAL ->
                                        "The date passed at ${hit.percent}%. You're paid for how far you got, and you can set a new date for the rest."
                                },
                                color = Bbh.TextDim, fontSize = 13.sp,
                            )
                            Text("+" + "%,d".format(hit.xp) + " XP", color = Bbh.Hazmat, fontWeight = FontWeight.Bold,
                                fontFamily = SystemFont)
                        }
                    }
                }
            },
            containerColor = Bbh.Surface,
        )
    }

    levelUp?.let { event ->
        AlertDialog(
            onDismissRequest = { levelUp = null },
            confirmButton = { TextButton(onClick = { levelUp = null }) { Text("Continue") } },
            title = { Text("[SYSTEM] LEVEL UP", fontFamily = SystemFont, color = Bbh.Crystal) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    event.newRank?.let { Avatar(it, size = 120.dp) }
                    Text("You reached level ${event.level}.", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    event.newRank?.let {
                        Spacer(Modifier.size(8.dp))
                        Text("New rank: ${it.title}", color = Bbh.Hazmat, fontWeight = FontWeight.Bold)
                        Text(it.tagline, color = Bbh.TextDim)
                    }
                }
            },
            containerColor = Bbh.Surface,
        )
    }

    levelLost?.let { event ->
        AlertDialog(
            onDismissRequest = { levelLost = null },
            confirmButton = { TextButton(onClick = { levelLost = null }) { Text("Continue") } },
            title = { Text("[SYSTEM] LEVEL LOST", fontFamily = SystemFont, color = Bbh.Heat) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    event.newRank?.let { Avatar(it, size = 120.dp) }
                    Text("Heat drained you back to level ${event.level}.", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    event.newRank?.let {
                        Spacer(Modifier.size(8.dp))
                        Text("Rank lost. Back to: ${it.title}", color = Bbh.Heat, fontWeight = FontWeight.Bold)
                        Text(it.tagline, color = Bbh.TextDim)
                    }
                    Spacer(Modifier.size(8.dp))
                    Text("Cool off below Hot and the drain stops.", color = Bbh.TextDim)
                }
            },
            containerColor = Bbh.Surface,
        )
    }
}

private fun dayTitle(date: LocalDate): String {
    val today = LocalDate.now()
    val label = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    return "$label, " + date.format(DateTimeFormatter.ofPattern("MMM d"))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerBar(game: GameState, onSettings: () -> Unit) {
    val ledger = game.ledger
    val heat = ledger.heatLevel
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Bbh.Surface)
            .border(1.dp, Bbh.Crystal.copy(alpha = .4f), RoundedCornerShape(10.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(ledger.rank, size = 56.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Lv ${ledger.level.level} · ${ledger.rank.title}", fontWeight = FontWeight.Bold)
            MeterBar(ledger.level.fraction)
            // Wraps: with shields there can be four chips, more than a narrow phone fits in a row.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Chip("Heat ${ledger.heat} · ${heat.label}", heatColor(heat))
                if (ledger.pendingHeat > 0) Chip("+${ledger.pendingHeat} tonight if left undone", Bbh.Hazmat)
                // Classic only (Forgiving never drains): where tonight would leave heat costs XP.
                if (ledger.tonightDrain > 0) {
                    Chip("−${ledger.tonightDrain} XP tonight (${HeatLevel.of(ledger.tonightHeat).label})", Bbh.Heat)
                }
                ledger.purity?.let { Chip("Purity %.1f%%".format(it), Bbh.Crystal) }
                if (ledger.cleanStreak > 0) Chip("🔥 ${ledger.cleanStreak}", Bbh.Hazmat)
                if (ledger.rules.shields && ledger.shields > 0) Chip("🛡 ${ledger.shields}", Bbh.Crystal)
            }
        }
        IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Settings", tint = Bbh.TextDim) }
    }
}

fun heatColor(heat: HeatLevel): Color = when (heat) {
    HeatLevel.COLD -> Bbh.Crystal
    HeatLevel.WARM -> Bbh.Hazmat
    HeatLevel.HOT -> Color(0xFFFF8A3D)
    HeatLevel.WANTED -> Bbh.Heat
}

@Composable
private fun WeekStrip(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val monday = selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val today = LocalDate.now()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Bbh.ElementGreenDark).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onSelect(selected.minusWeeks(1)) }, Modifier.size(32.dp)) {
            Icon(Icons.Filled.ChevronLeft, "Previous week")
        }
        (0L..6L).map { monday.plusDays(it) }.forEach { day ->
            val isSel = day == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                    .background(if (isSel) Bbh.ElementGreen else Color.Transparent)
                    .clickable { onSelect(day) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), fontSize = 12.sp, color = Color.White.copy(alpha = .8f))
                Text("${day.dayOfMonth}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (day == today) Bbh.Hazmat else Color.Transparent))
            }
        }
        IconButton(onClick = { onSelect(selected.plusWeeks(1)) }, Modifier.size(32.dp)) {
            Icon(Icons.Filled.ChevronRight, "Next week")
        }
    }
    if (selected != today) {
        TextButton(onClick = { onSelect(today) }) { Text("Jump to today", color = Bbh.Crystal) }
    }
}

@Composable
private fun HabitRow(
    row: HabitDay,
    /** Heat a skip of this quest adds (or, once skipped, added). */
    skipHeat: Int,
    future: Boolean,
    autoStatus: String?,
    onTap: () -> Unit,
    onMinus: () -> Unit,
    onEdit: () -> Unit,
    onLink: () -> Unit,
    onMark: (MarkKind?) -> Unit,
    isToday: Boolean,
    lifted: Boolean,
    handle: @Composable () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val parked = row.skipped || row.snoozed
    val border = if (row.complete) Bbh.ElementGreen else Bbh.Outline
    Row(
        Modifier.fillMaxWidth().alpha(if (future || parked) .55f else 1f)
            .clip(RoundedCornerShape(12.dp)).background(if (row.complete) Bbh.SurfaceHigh else Bbh.Surface)
            .border(if (lifted) 2.dp else 1.dp, if (lifted) Bbh.Crystal else border, RoundedCornerShape(12.dp))
            .clickable(enabled = !future, onClick = onTap)
            .padding(start = 4.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        handle()
        Spacer(Modifier.width(4.dp))
        Box(Modifier.size(44.dp).clip(CircleShape).background(Bbh.SurfaceHigh), contentAlignment = Alignment.Center) {
            Text(row.habit.emoji, fontSize = 22.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.target > 1) {
                    Text("${row.progress} / ${row.target}  ", color = if (row.complete) Bbh.Cash else Bbh.Crystal,
                        fontWeight = FontWeight.Bold)
                }
                Text(row.habit.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontSize = 16.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val sub = when {
                    row.excused -> "○ no data that day · not counted"
                    row.skipped -> "⏭ skipped today · +$skipHeat heat"
                    row.snoozed -> "💤 snoozed to tomorrow"
                    row.carried -> "⏩ 2× today · snoozed from yesterday"
                    row.lateFor != null -> "⏰ make-up for " +
                        row.lateFor!!.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " · half XP"
                    row.weekTarget != null -> "↻ ${row.weekDone ?: 0} / ${row.weekTarget} this ${row.period}"
                    else -> "↻ " + HabitCodec.describe(row.habit.schedule)
                }
                Text(sub, color = if (row.lateFor != null || row.carried) Bbh.Hazmat else Bbh.TextDim, fontSize = 13.sp)
                if (row.streak > 1) Text("🔥${row.streak}", fontSize = 12.sp, color = Bbh.Hazmat)
                if (row.habit.autoRule != AutoRule.None) {
                    Chip("⚡ auto", Bbh.Crystal)
                }
            }
            if (autoStatus != null && !future) {
                Text(autoStatus, color = if (row.complete) Bbh.Cash else Bbh.Crystal, fontSize = 12.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (row.habit.link != null) {
            IconButton(onClick = onLink) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open", tint = Bbh.TextDim) }
        }
        Box(
            Modifier.size(28.dp).clip(CircleShape)
                .background(if (row.complete) Bbh.ElementGreen else Color.Transparent)
                .border(2.dp, if (row.complete) Bbh.ElementGreen else Bbh.Outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (row.complete) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Bbh.TextDim) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (parked) {
                    DropdownMenuItem(text = { Text(if (row.skipped) "Undo skip" else "Undo snooze") },
                        onClick = { menu = false; onMark(null) })
                } else if (!future && !row.complete && row.progress == 0) {
                    if (row.canSkip) DropdownMenuItem(
                        text = { Text("Skip today (+$skipHeat heat)") },
                        onClick = { menu = false; onMark(MarkKind.SKIP) })
                    if (row.canSnooze && isToday) DropdownMenuItem(
                        text = { Text("Snooze to tomorrow (owe 2×)") },
                        onClick = { menu = false; onMark(MarkKind.SNOOZE) })
                }
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                // An automatic quest can't be checked by hand, but an old hand-check can still be taken back.
                if (row.manual > 0) DropdownMenuItem(
                    text = { Text(if (row.habit.autoRule != AutoRule.None) "Clear hand check" else "Undo one") },
                    onClick = { menu = false; onMinus() })
                if (row.habit.link != null) DropdownMenuItem(text = { Text("Open link") }, onClick = { menu = false; onLink() })
            }
        }
    }
}

/**
 * Swipe gestures on a quest row. The row always springs back: a swipe is a command, not a dismissal.
 *  - right (any speed): check it off (+1)
 *  - left, quick flick: skip today
 *  - left, slow drag: open the options (skip / snooze)
 *
 * Velocity is measured on the outer box, which doesn't move. The row slides inside it, so its own
 * coordinates would read a moving finger as standing still.
 */
@Composable
private fun SwipeRow(
    canCheck: Boolean,
    canPark: Boolean,
    onCheck: () -> Unit,
    onSkip: () -> Unit,
    onOptions: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val threshold = with(density) { 90.dp.toPx() }
    val maxDrag = with(density) { 160.dp.toPx() }
    val fling = with(density) { 1100.dp.toPx() } // px per second that counts as a quick swipe

    Box(
        modifier.fillMaxWidth().pointerInput(canCheck, canPark) {
            val tracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onDragEnd = {
                    val v = tracker.calculateVelocity().x
                    val x = offset.value
                    when {
                        canCheck && x > threshold -> onCheck()
                        canPark && x < 0 && v < -fling && x < -threshold * 0.4f -> onSkip()
                        canPark && x < -threshold -> onOptions()
                    }
                    scope.launch { offset.animateTo(0f) }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f) } },
                onHorizontalDrag = { change, dx ->
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val next = (offset.value + dx).coerceIn(if (canPark) -maxDrag else 0f, if (canCheck) maxDrag else 0f)
                    scope.launch { offset.snapTo(next) }
                    change.consume()
                },
            )
        },
    ) {
        val x = offset.value
        if (x != 0f) {
            Row(
                Modifier.matchParentSize().clip(RoundedCornerShape(12.dp))
                    .background(if (x > 0) Bbh.ElementGreen else Bbh.Hazmat.copy(alpha = .85f))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (x < 0) Arrangement.End else Arrangement.Start,
            ) {
                if (x > 0) Text("✓  Done", color = Color.White, fontWeight = FontWeight.Bold)
                else Text("flick: Skip · drag: options", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

@Composable
private fun ParkDialog(
    row: HabitDay,
    skipHeat: Int,
    canSnooze: Boolean,
    onPick: (MarkKind) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${row.habit.emoji}  ${row.habit.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onPick(MarkKind.SKIP) }, modifier = Modifier.fillMaxWidth()) {
                    Text("⏭  Skip today  (+$skipHeat heat, streak paused)")
                }
                if (canSnooze) {
                    OutlinedButton(onClick = { onPick(MarkKind.SNOOZE) }, modifier = Modifier.fillMaxWidth()) {
                        Text("💤  Snooze to tomorrow  (owe it 2×)")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = Bbh.Surface,
    )
}

/** "Synced: Health Connect 3m ago · YNAB 5m ago" with a Sync button. Tap the line for details. */
@Composable
private fun SyncLine(sync: SyncStatus, onSync: () -> Unit, onOpen: () -> Unit) {
    val parts = buildList {
        add("Health Connect " + (sync.healthAt?.let(::ago) ?: "not synced yet"))
        if (sync.ynabConnected) add("YNAB " + (sync.ynabAt?.let(::ago) ?: "not checked yet"))
    }
    val error = sync.ynabError ?: sync.healthError
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Bbh.Surface)
            .clickable(onClick = onOpen).padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (sync.phase != null) {
                Text("⟳ " + sync.phase, color = Bbh.Crystal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("⚡ Synced: " + parts.joinToString(" · "), color = Bbh.TextDim, fontSize = 12.sp)
            }
            if (error != null) Text(error, color = Bbh.Hazmat, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Tap for what each source sent", color = Bbh.TextDim, fontSize = 11.sp)
        }
        TextButton(onClick = onSync, enabled = !sync.busy) {
            Icon(Icons.Filled.Refresh, null, tint = if (sync.busy) Bbh.TextDim else Bbh.Crystal, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (sync.busy) "Syncing" else "Sync", color = if (sync.busy) Bbh.TextDim else Bbh.Crystal)
        }
    }
}

/**
 * Everything the automatic sources said, in one place: what Health Connect is allowed to read and
 * what arrived today, what YNAB counted, and what that means for each automatic quest.
 */
@Composable
private fun SyncDialog(
    sync: SyncStatus,
    day: com.breakingbadhabits.core.HealthDay?,
    autoRows: List<HabitDay>,
    autoStatus: Map<Long, String>,
    showingToday: Boolean,
    onSync: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = onSync, enabled = !sync.busy) { Text(if (sync.busy) "Syncing…" else "Sync now") }
        },
        title = { Text("[SYSTEM] SYNC", fontFamily = SystemFont, color = Bbh.Crystal) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (sync.phase != null) item {
                    Text("⟳ " + sync.phase, color = Bbh.Crystal, fontWeight = FontWeight.Bold)
                }
                item { SyncHeading("HEALTH CONNECT", sync.healthAt) }
                val report = sync.report
                if (report?.error != null) item { Text(report.error, color = Bbh.Hazmat, fontSize = 13.sp) }
                if (report != null && report.granted.isNotEmpty()) {
                    items(report.granted.entries.toList(), key = { "hc-" + it.key }) { (kind, allowed) ->
                        val days = report.found[kind] ?: 0
                        SyncFact(
                            ok = allowed && days > 0,
                            text = "$kind: " + when {
                                !allowed -> "not allowed (grant it on Vitals)"
                                days == 0 -> "allowed, nothing in the last ${report.days} days"
                                else -> "found on $days of the last ${report.days} days"
                            },
                        )
                    }
                }
                item {
                    val today = buildList {
                        day?.steps?.let { add("%,d steps".format(it)) }
                        if (day != null && (day.mealsLogged > 0 || day.caloriesIn != null)) {
                            add("${day.mealsLogged} meal${if (day.mealsLogged == 1) "" else "s"}" +
                                (day.caloriesIn?.let { " · %,.0f kcal".format(it) } ?: ""))
                        }
                        day?.weightLb?.let { add("weighed %.1f lb".format(it)) }
                        if (day != null && day.exercises.isNotEmpty()) add(day.exercises.joinToString { it.label })
                    }
                    Text("Today: " + (today.joinToString(" · ").ifEmpty { "nothing yet" }), fontSize = 13.sp)
                }
                item { SyncHeading("YNAB", sync.ynabAt) }
                val y = sync.ynab
                if (!y.connected) {
                    item { Text("Not connected. Settings → YNAB to connect.", color = Bbh.TextDim, fontSize = 13.sp) }
                } else {
                    y.error?.let { item { Text(it, color = Bbh.Hazmat, fontSize = 13.sp) } }
                    y.lastCheck?.let { c ->
                        item { SyncFact(c.uncategorized == 0, "Uncategorized: ${c.uncategorized}") }
                        items(y.uncategorizedItems.take(10)) { SyncDetail(it) }
                        item { SyncFact(c.unapproved == 0, "Unapproved: ${c.unapproved}") }
                        items(y.unapprovedItems.take(10)) { SyncDetail(it) }
                        item { SyncFact(c.overspent == 0, "Overspent categories: ${c.overspent}") }
                        items(y.overspentItems) { SyncDetail(it) }
                        items(c.accounts, key = { "acct-" + it.name }) { a ->
                            SyncFact(a.lastReconciled != null,
                                "${a.name}: reconciled " + (a.lastReconciled?.format(DateTimeFormatter.ofPattern("MMM d")) ?: "never"))
                        }
                    }
                }
                if (autoRows.isNotEmpty()) {
                    item {
                        Text(if (showingToday) "AUTOMATIC QUESTS" else "AUTOMATIC QUESTS (day shown)",
                            color = Bbh.Crystal, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp))
                    }
                    items(autoRows, key = { "q-" + it.habit.id }) { row ->
                        SyncFact(row.complete, "${row.habit.emoji} ${row.habit.name}: " +
                            (if (row.complete) "done" else autoStatus[row.habit.id] ?: "waiting"))
                    }
                }
            }
        },
        containerColor = Bbh.Surface,
    )
}

@Composable
private fun SyncHeading(name: String, at: Long?) {
    Text(
        "$name · " + (at?.let { "synced " + ago(it) } ?: "not synced yet"),
        color = Bbh.Crystal, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp),
    )
}

/** One item behind a count, so a number that looks wrong can be checked against YNAB. */
@Composable
private fun SyncDetail(text: String) {
    Text("    " + text, color = Bbh.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SyncFact(ok: Boolean, text: String) {
    Text((if (ok) "✓ " else "• ") + text, color = if (ok) Bbh.Cash else Bbh.TextDim, fontSize = 13.sp)
}

private fun ago(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}

/** Tapping an automatic quest explains what completes it instead of checking it. */
@Composable
private fun AutoExplainDialog(row: HabitDay, status: String?, sync: SyncStatus, onSync: () -> Unit, onDismiss: () -> Unit) {
    val rule = row.habit.autoRule
    val source = if (rule.source == AutoSource.BUDGET) "YNAB" else "Health Connect"
    val at = if (rule.source == AutoSource.BUDGET) sync.ynabAt else sync.healthAt
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        dismissButton = {
            TextButton(onClick = { onSync() }, enabled = !sync.busy) { Text(if (sync.busy) "Syncing…" else "Sync now") }
        },
        title = { Text("${row.habit.emoji} ${row.habit.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("⚡ Automatic quest. It checks itself off from $source; you can't check it by hand.",
                    color = Bbh.TextDim, fontSize = 13.sp)
                Text(rule.explain, fontWeight = FontWeight.SemiBold)
                Text(
                    "Right now: " + (status ?: "no data yet"),
                    color = if (row.complete) Bbh.Cash else Bbh.Crystal,
                )
                Text(
                    if (row.complete) "✓ Done for this ${if (row.weekTarget != null) row.period else "day"}."
                    else "Not done yet.",
                    color = if (row.complete) Bbh.Cash else Bbh.TextDim,
                )
                Text("Last $source sync: " + (at?.let(::ago) ?: "never"), color = Bbh.TextDim, fontSize = 12.sp)
                Text("Some days the data won't show it? Edit the quest → Auto-complete → \"Let me also check it off by hand\".",
                    color = Bbh.TextDim, fontSize = 12.sp)
            }
        },
        containerColor = Bbh.Surface,
    )
}
