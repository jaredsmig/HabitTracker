package com.breakingbadhabits.app.ui.today

import android.widget.Toast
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.ui.components.Avatar
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.components.DayStatusCards
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.Reward
import com.breakingbadhabits.app.ui.components.RewardPopup
import com.breakingbadhabits.app.ui.components.TargetsStrip
import com.breakingbadhabits.app.ui.milestones.MilestoneCard
import com.breakingbadhabits.app.ui.milestones.forDisplay
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.MilestoneEvent
import com.breakingbadhabits.core.MilestoneEventKind
import com.breakingbadhabits.core.MilestoneState
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun TodayScreen(
    onEdit: (Long) -> Unit,
    onMilestones: () -> Unit,
    vm: TodayViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    /** The quest whose detail view is open, by id: the row itself is looked up fresh each time. */
    var detailId by remember { mutableStateOf<Long?>(null) }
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
        val ledger = ui.game?.ledger
        val today = LocalDate.now()
        val future = ui.date.isAfter(today)

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.md, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            ui.game?.let { game -> item { PlayerBar(game) } }
            val dayTargets = ledger?.day(ui.date)?.targets.orEmpty()
            if (dayTargets.isNotEmpty()) item { TargetsStrip(dayTargets, targetStyle) }
            // The one or two milestones closest to their date; the rest are on the Player tab.
            val openMilestones = ledger?.milestones.orEmpty().forDisplay()
                .filter { it.state == MilestoneState.OPEN }.take(2)
            items(openMilestones, key = { "milestone-${it.milestone.id}" }) { status ->
                MilestoneCard(status, onClick = onMilestones)
            }
            // What is special about this day's judging: paused, shielded, or a redemption quest.
            val daySummary = ledger?.day(ui.date)
            if (daySummary != null && (daySummary.paused || daySummary.shieldUsed || daySummary.redemption != null)) {
                item {
                    DayStatusCards(daySummary, isToday = ui.date == today, onResume = vm::resumeFromPause)
                }
            }
            item { WeekStrip(ui.date, onSelect = vm::select) }
            if (ui.rows.any { it.habit.autoRule != AutoRule.None }) {
                item { SyncLine(sync, onSync = vm::syncNow, onOpen = { syncPanel = true }) }
            }
            item {
                DayHeader(
                    date = ui.date,
                    done = ui.doneCount,
                    due = ui.dueCount,
                    xp = daySummary?.xp ?: 0L,
                    drained = daySummary?.xpDrained ?: 0L,
                    hideCompleted = ui.hideCompleted,
                    onToggleHide = { vm.setHideCompleted(!ui.hideCompleted) },
                    onAdd = { onEdit(0) },
                )
            }
            if (local.isEmpty()) {
                item {
                    when {
                        ui.game != null && ui.game!!.habits.none { !it.archived } -> EmptyState(
                            emoji = "🧪",
                            title = "No quests yet",
                            body = "Add your first habit and start cooking. Each one you check off earns XP.",
                            action = { Button(onClick = { onEdit(0) }) { Text("+ New quest") } },
                        )
                        ui.hiddenDone > 0 -> EmptyState(
                            emoji = "✅",
                            title = "All done for the day",
                            body = "Every quest is finished. The finished ones are tucked away.",
                            action = { TextButton(onClick = { vm.setHideCompleted(false) }) { Text("Show them") } },
                        )
                        else -> EmptyState(
                            emoji = "🏜️",
                            title = "Nothing due",
                            body = "A rest day. Nothing is on the list for this day.",
                        )
                    }
                }
            }
            items(local, key = { it.habit.id }) { row ->
                ReorderableItem(reorderState, key = row.habit.id) { isDragging ->
                    val skipHeat = skipHeatFor(ledger, row, ui.date)
                    SwipeRow(
                        canCheck = !future && !row.skipped && !row.snoozed && !row.complete && row.habit.checkableByHand,
                        canSkip = canPark(row, future),
                        // Snoozing is for today only, and never for a quest already carried from yesterday.
                        canSnooze = canPark(row, future) && row.canSnooze && ui.date == today,
                        skipHeat = skipHeat,
                        onCheck = { vm.tap(row) },
                        onSkip = { vm.mark(row, MarkKind.SKIP) },
                        onSnooze = { vm.mark(row, MarkKind.SNOOZE) },
                    ) {
                        QuestRow(
                            row = row,
                            future = future,
                            autoStatus = ui.autoStatus[row.habit.id],
                            skipHeat = skipHeat,
                            lifted = isDragging,
                            onOpen = { detailId = row.habit.id },
                            onCheck = { vm.tap(row) },
                            onLink = { vm.openLink(row) },
                            handle = {
                                // Its own strip at the row's start, so reordering never lands on a tap target.
                                Box(
                                    Modifier.size(width = 30.dp, height = 44.dp).draggableHandle(
                                        onDragStarted = { draggedId = row.habit.id },
                                        onDragStopped = onDropped,
                                    ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.DragIndicator, "Drag to reorder",
                                        tint = Bbh.Muted.copy(alpha = .7f), modifier = Modifier.size(20.dp))
                                }
                            },
                        )
                    }
                }
            }
            if (ui.hiddenDone > 0 && local.isNotEmpty()) {
                item {
                    TextButton(onClick = { vm.setHideCompleted(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text("✓ ${ui.hiddenDone} completed hidden · Show", color = Bbh.Muted)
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

    val detailRow: HabitDay? = detailId?.let { id -> ui.allRows.firstOrNull { it.habit.id == id } }
    // The quest left the day shown (another day picked, or it was removed): close quietly.
    LaunchedEffect(detailId, detailRow == null) { if (detailId != null && detailRow == null) detailId = null }
    if (detailRow != null) {
        val shownDate = ui.date
        QuestDetailSheet(
            row = detailRow,
            ledger = ui.game?.ledger,
            date = shownDate,
            autoStatus = ui.autoStatus[detailRow.habit.id],
            sync = sync,
            skipHeat = skipHeatFor(ui.game?.ledger, detailRow, shownDate),
            onDismiss = { detailId = null },
            onCheck = { vm.tap(detailRow) },
            onMinus = { vm.minusOne(detailRow) },
            onMark = { kind -> vm.mark(detailRow, kind) },
            onEdit = { onEdit(detailRow.habit.id) },
            onLink = { vm.openLink(detailRow) },
            onSync = vm::syncNow,
        )
    }

    if (milestoneHits.isNotEmpty()) {
        val reached = milestoneHits.any { it.kind == MilestoneEventKind.REACHED }
        AlertDialog(
            onDismissRequest = { milestoneHits = emptyList() },
            confirmButton = { TextButton(onClick = { milestoneHits = emptyList() }) { Text("Continue") } },
            title = {
                Text(if (reached) "[SYSTEM] MILESTONE REACHED" else "[SYSTEM] MILESTONE", style = BbhType.Label,
                    fontSize = 14.sp, color = if (reached) Bbh.Success else Bbh.Primary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.md), modifier = Modifier.fillMaxWidth()) {
                    milestoneHits.forEach { hit ->
                        Column {
                            Text("${hit.emoji}  ${hit.name}", style = BbhType.Title)
                            Text(
                                when (hit.kind) {
                                    MilestoneEventKind.CHECKPOINT -> "${hit.percent}% of the way there."
                                    MilestoneEventKind.REACHED -> "You made it. Heat wiped to zero."
                                    MilestoneEventKind.PARTIAL ->
                                        "The date passed at ${hit.percent}%. You're paid for how far you got, and you can set a new date for the rest."
                                },
                                style = BbhType.BodySmall, color = Bbh.Muted,
                            )
                            Text("+" + "%,d".format(hit.xp) + " XP", color = Bbh.Hazmat, fontWeight = FontWeight.Bold,
                                fontSize = 18.sp)
                        }
                    }
                }
            },
            containerColor = Bbh.Surface1,
        )
    }

    levelUp?.let { event ->
        AlertDialog(
            onDismissRequest = { levelUp = null },
            confirmButton = { TextButton(onClick = { levelUp = null }) { Text("Continue") } },
            title = { Text("[SYSTEM] LEVEL UP", style = BbhType.Label, fontSize = 14.sp, color = Bbh.Primary) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    event.newRank?.let { Avatar(it, size = 120.dp) }
                    Text("You reached level ${event.level}.", style = BbhType.Title, fontSize = 20.sp)
                    event.newRank?.let {
                        Spacer(Modifier.size(Space.sm))
                        Text("New rank: ${it.title}", color = Bbh.Hazmat, fontWeight = FontWeight.Bold)
                        Text(it.tagline, color = Bbh.Muted, style = BbhType.BodySmall)
                    }
                }
            },
            containerColor = Bbh.Surface1,
        )
    }

    levelLost?.let { event ->
        AlertDialog(
            onDismissRequest = { levelLost = null },
            confirmButton = { TextButton(onClick = { levelLost = null }) { Text("Continue") } },
            title = { Text("[SYSTEM] LEVEL LOST", style = BbhType.Label, fontSize = 14.sp, color = Bbh.Danger) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    event.newRank?.let { Avatar(it, size = 120.dp) }
                    Text("Heat drained you back to level ${event.level}.", style = BbhType.Title, fontSize = 20.sp)
                    event.newRank?.let {
                        Spacer(Modifier.size(Space.sm))
                        Text("Rank lost. Back to: ${it.title}", color = Bbh.Danger, fontWeight = FontWeight.Bold)
                        Text(it.tagline, color = Bbh.Muted, style = BbhType.BodySmall)
                    }
                    Spacer(Modifier.size(Space.sm))
                    Text("Cool off below Hot and the drain stops.", color = Bbh.Muted, style = BbhType.BodySmall)
                }
            },
            containerColor = Bbh.Surface1,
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

/** The day's name, how far along it is, and the hide-finished and new-quest buttons. */
@Composable
private fun DayHeader(
    date: LocalDate,
    done: Int,
    due: Int,
    xp: Long,
    /** XP heat drained the night after this day (Classic). Shown apart: the day didn't earn it. */
    drained: Long,
    hideCompleted: Boolean,
    onToggleHide: () -> Unit,
    onAdd: () -> Unit,
) {
    Column(Modifier.padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dayTitle(date), style = BbhType.ScreenTitle, fontSize = 21.sp, color = Bbh.Text)
                Text("$done of $due quests · $xp XP", style = BbhType.Caption, color = Bbh.Muted)
                if (drained > 0) {
                    Text("−$drained XP drained by heat that night", style = BbhType.Caption, color = Bbh.Danger,
                        fontWeight = FontWeight.SemiBold)
                }
            }
            IconButton(onClick = onToggleHide) {
                Icon(
                    if (hideCompleted) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    if (hideCompleted) "Show completed" else "Hide completed",
                    tint = if (hideCompleted) Bbh.Hazmat else Bbh.Muted,
                )
            }
            Box(
                Modifier.size(Space.touch).clip(CircleShape).background(Bbh.Primary).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Add, "New quest", tint = Color(0xFF00222F)) }
        }
        if (due > 0) MeterBar(done.toFloat() / due, color = Bbh.Success, height = 4.dp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerBar(game: GameState) {
    val ledger = game.ledger
    val heat = ledger.heatLevel
    BbhCard(Modifier.fillMaxWidth(), contentPadding = Space.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(60.dp).clip(CircleShape).background(Bbh.Surface3)
                    .border(1.5.dp, Bbh.Primary.copy(alpha = .6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Avatar(ledger.rank, size = 56.dp) }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LV ${ledger.level.level}", style = BbhType.Label, color = Bbh.Primary)
                    Spacer(Modifier.width(Space.sm))
                    Text(ledger.rank.title, style = BbhType.Title, color = Bbh.Text, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                MeterBar(ledger.level.fraction)
                Text("${ledger.level.xpIntoLevel} / ${ledger.level.xpForLevel} XP to level ${ledger.level.level + 1}",
                    style = BbhType.Caption, color = Bbh.Muted)
            }
        }
        // Wraps: with shields there can be five chips, more than a narrow phone fits in a row.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs + Space.xxs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Chip("Heat ${ledger.heat} · ${heat.label}", heatColor(heat))
            if (ledger.pendingHeat > 0) Chip("+${ledger.pendingHeat} tonight if left undone", Bbh.Hazmat)
            // Classic only (Forgiving never drains): where tonight would leave heat costs XP.
            if (ledger.tonightDrain > 0) {
                Chip("−${ledger.tonightDrain} XP tonight (${HeatLevel.of(ledger.tonightHeat).label})", Bbh.Danger)
            }
            ledger.purity?.let { Chip("Purity %.1f%%".format(it), Bbh.Crystal) }
            if (ledger.cleanStreak > 0) Chip("🔥 ${ledger.cleanStreak} clean", Bbh.Rust)
            if (ledger.rules.shields && ledger.shields > 0) Chip("🛡 ${ledger.shields}", Bbh.Crystal)
        }
    }
}

fun heatColor(heat: HeatLevel): Color = when (heat) {
    HeatLevel.COLD -> Bbh.Crystal
    HeatLevel.WARM -> Bbh.Hazmat
    HeatLevel.HOT -> Bbh.Rust
    HeatLevel.WANTED -> Bbh.Heat
}

@Composable
private fun WeekStrip(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val monday = selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val today = LocalDate.now()
    Column {
        BbhCard(Modifier.fillMaxWidth(), contentPadding = Space.xs, spacing = 0.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSelect(selected.minusWeeks(1)) }, Modifier.size(36.dp)) {
                    Icon(Icons.Filled.ChevronLeft, "Previous week", tint = Bbh.Muted)
                }
                (0L..6L).map { monday.plusDays(it) }.forEach { day ->
                    val isSel = day == selected
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(Radius.md))
                            .background(if (isSel) Bbh.Primary else Color.Transparent)
                            .clickable { onSelect(day) }.padding(vertical = Space.sm - Space.xxs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val ink = if (isSel) Color(0xFF00222F) else Bbh.Text
                        Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = BbhType.Caption,
                            color = if (isSel) ink.copy(alpha = .75f) else Bbh.Muted)
                        Text("${day.dayOfMonth}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = ink)
                        Box(
                            Modifier.size(5.dp).clip(CircleShape).background(
                                when {
                                    day != today -> Color.Transparent
                                    isSel -> ink
                                    else -> Bbh.Hazmat
                                },
                            ),
                        )
                    }
                }
                IconButton(onClick = { onSelect(selected.plusWeeks(1)) }, Modifier.size(36.dp)) {
                    Icon(Icons.Filled.ChevronRight, "Next week", tint = Bbh.Muted)
                }
            }
        }
        if (selected != today) {
            TextButton(onClick = { onSelect(today) }) { Text("← Jump to today", color = Bbh.Primary) }
        }
    }
}

/** "Synced: Health Connect 3m ago · YNAB 5m ago" with a Sync button. Tap the line for details. */
@Composable
private fun SyncLine(sync: SyncStatus, onSync: () -> Unit, onOpen: () -> Unit) {
    val parts = buildList {
        add("Health Connect " + (sync.healthAt?.let(::ago) ?: "not synced yet"))
        if (sync.ynabConnected) add("YNAB " + (sync.ynabAt?.let(::ago) ?: "not checked yet"))
    }
    val error = sync.ynabError ?: sync.healthError
    val shape = RoundedCornerShape(Radius.md)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Bbh.Surface1).border(1.dp, Bbh.Outline, shape)
            .clickable(onClick = onOpen).padding(start = Space.md, end = Space.xs, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (sync.phase != null) {
                Text("⟳ " + sync.phase, color = Bbh.Primary, style = BbhType.Caption, fontWeight = FontWeight.Bold)
            } else {
                Text("⚡ Synced: " + parts.joinToString(" · "), color = Bbh.Muted, style = BbhType.Caption)
            }
            if (error != null) Text(error, color = Bbh.Hazmat, style = BbhType.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Tap for what each source sent", color = Bbh.Muted.copy(alpha = .75f), fontSize = 11.sp)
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
        containerColor = Bbh.Surface1,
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

internal fun ago(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}

