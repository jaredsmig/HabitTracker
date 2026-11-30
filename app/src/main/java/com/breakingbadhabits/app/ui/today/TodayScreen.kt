package com.breakingbadhabits.app.ui.today

import android.widget.Toast
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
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
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.Reward
import com.breakingbadhabits.app.ui.components.RewardPopup
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.MarkKind
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun TodayScreen(onEdit: (Long) -> Unit, onSettings: () -> Unit, vm: TodayViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    var reward by remember { mutableStateOf<Reward?>(null) }
    var levelUp by remember { mutableStateOf<SystemEvent.LevelUp?>(null) }

    LaunchedEffect(Unit) {
        var n = 0L
        vm.events.collect { event ->
            when (event) {
                is SystemEvent.Progress -> reward = Reward(++n, event.name, event.emoji, event.xpDelta, event.done)
                is SystemEvent.LevelUp -> levelUp = event
            }
        }
    }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        vm.linkErrors.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(reward?.id) {
        if (reward != null) {
            delay(1800)
            reward = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ui.game?.let { game -> item { PlayerBar(game, onSettings) } }
            item { WeekStrip(ui.date, onSelect = vm::select) }
            item {
                val done = ui.rows.count { it.due && it.complete }
                val due = ui.rows.count { it.due && !it.skipped && !it.snoozed }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dayTitle(ui.date), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("$done / $due quests · ${ui.game?.ledger?.day(ui.date)?.xp ?: 0} XP",
                            color = Bbh.TextDim, fontSize = 13.sp, fontFamily = SystemFont)
                    }
                    IconButton(onClick = { onEdit(0) }) { Icon(Icons.Filled.Add, "New quest", tint = Bbh.Crystal) }
                }
            }
            if (ui.rows.isEmpty()) {
                item { Text("Nothing due. Rest day.", color = Bbh.TextDim, modifier = Modifier.padding(16.dp)) }
            }
            items(ui.rows, key = { it.habit.id }) { row ->
                var actionsFor by remember { mutableStateOf(false) }
                val future = ui.date.isAfter(LocalDate.now())
                val parked = row.skipped || row.snoozed
                SwipeRow(
                    canCheck = !future && !parked && !row.complete,
                    canPark = !future && !parked && !row.complete && row.progress == 0 && row.canSkip,
                    onCheck = { vm.tap(row) },
                    onPark = { actionsFor = true },
                ) {
                HabitRow(
                    row = row,
                    future = ui.date.isAfter(LocalDate.now()),
                    onTap = { vm.tap(row) },
                    onMinus = { vm.minusOne(row) },
                    onEdit = { onEdit(row.habit.id) },
                    onLink = { vm.openLink(row) },
                    onMove = { up -> vm.move(row, up) },
                    onMark = { kind -> vm.mark(row, kind) },
                    isToday = ui.date == LocalDate.now(),
                )
                }
                if (actionsFor) {
                    ParkDialog(
                        row = row,
                        canSnooze = row.canSnooze && ui.date == LocalDate.now(),
                        onPick = { kind -> actionsFor = false; vm.mark(row, kind) },
                        onDismiss = { actionsFor = false },
                    )
                }
            }
        }
        RewardPopup(reward, popupStyle)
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Heat: ${heat.label}", heatColor(heat))
                ledger.purity?.let { Chip("Purity %.1f%%".format(it), Bbh.Crystal) }
                if (ledger.cleanStreak > 0) Chip("🔥 ${ledger.cleanStreak}", Bbh.Hazmat)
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
    future: Boolean,
    onTap: () -> Unit,
    onMinus: () -> Unit,
    onEdit: () -> Unit,
    onLink: () -> Unit,
    onMove: (Boolean) -> Unit,
    onMark: (MarkKind?) -> Unit,
    isToday: Boolean,
) {
    var menu by remember { mutableStateOf(false) }
    val parked = row.skipped || row.snoozed
    val border = if (row.complete) Bbh.ElementGreen else Bbh.Outline
    Row(
        Modifier.fillMaxWidth().alpha(if (future || parked) .55f else 1f)
            .clip(RoundedCornerShape(12.dp)).background(if (row.complete) Bbh.SurfaceHigh else Bbh.Surface)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(enabled = !future, onClick = onTap)
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
                    row.skipped -> "⏭ skipped today · +${Ledger.HEAT_PER_SKIP} heat"
                    row.snoozed -> "💤 snoozed to tomorrow"
                    row.carried -> "⏩ 2× today · snoozed from yesterday"
                    row.lateFor != null -> "⏰ make-up for " +
                        row.lateFor!!.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " · half XP"
                    row.weekTarget != null -> "↻ ${row.weekDone ?: 0} / ${row.weekTarget} this week"
                    else -> "↻ " + HabitCodec.describe(row.habit.schedule)
                }
                Text(sub, color = if (row.lateFor != null || row.carried) Bbh.Hazmat else Bbh.TextDim, fontSize = 13.sp)
                if (row.streak > 1) Text("🔥${row.streak}", fontSize = 12.sp, color = Bbh.Hazmat)
                if (row.autoCompleted) Chip("⚡ auto", Bbh.Crystal)
                else if (row.habit.autoRule.describe.isNotEmpty()) Text("⚡", fontSize = 12.sp, color = Bbh.CrystalDim)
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
                        text = { Text("Skip today (+${Ledger.HEAT_PER_SKIP} heat)") },
                        onClick = { menu = false; onMark(MarkKind.SKIP) })
                    if (row.canSnooze && isToday) DropdownMenuItem(
                        text = { Text("Snooze to tomorrow (owe 2×)") },
                        onClick = { menu = false; onMark(MarkKind.SNOOZE) })
                }
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                if (row.manual > 0) DropdownMenuItem(text = { Text("Undo one") }, onClick = { menu = false; onMinus() })
                if (row.habit.link != null) DropdownMenuItem(text = { Text("Open link") }, onClick = { menu = false; onLink() })
                DropdownMenuItem(text = { Text("Move up") }, onClick = { menu = false; onMove(true) })
                DropdownMenuItem(text = { Text("Move down") }, onClick = { menu = false; onMove(false) })
            }
        }
    }
}

/**
 * Swipe right to check a quest off (+1), swipe left for skip / snooze. The row always springs
 * back: the swipe is a gesture, not a dismissal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(
    canCheck: Boolean,
    canPark: Boolean,
    onCheck: () -> Unit,
    onPark: () -> Unit,
    content: @Composable () -> Unit,
) {
    // One swipe, one action: confirmValueChange can fire more than once for a single gesture.
    val last = remember { longArrayOf(0L) }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            val now = System.currentTimeMillis()
            if (value != SwipeToDismissBoxValue.Settled && now - last[0] < 600) return@rememberSwipeToDismissBoxState false
            if (value != SwipeToDismissBoxValue.Settled) last[0] = now
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onCheck()
                SwipeToDismissBoxValue.EndToStart -> onPark()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false // spring back
        },
        positionalThreshold = { distance -> distance * 0.35f },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = canCheck,
        enableDismissFromEndToStart = canPark,
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val toLeft = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            toRight -> Bbh.ElementGreen
                            toLeft -> Bbh.Hazmat.copy(alpha = .85f)
                            else -> Color.Transparent
                        }
                    )
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toLeft) Arrangement.End else Arrangement.Start,
            ) {
                if (toRight) Text("✓  Done", color = Color.White, fontWeight = FontWeight.Bold)
                if (toLeft) Text("Skip / Snooze  ⏭", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
    ) { content() }
}

@Composable
private fun ParkDialog(row: HabitDay, canSnooze: Boolean, onPick: (MarkKind) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${row.habit.emoji}  ${row.habit.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onPick(MarkKind.SKIP) }, modifier = Modifier.fillMaxWidth()) {
                    Text("⏭  Skip today  (+${Ledger.HEAT_PER_SKIP} heat, streak paused)")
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
