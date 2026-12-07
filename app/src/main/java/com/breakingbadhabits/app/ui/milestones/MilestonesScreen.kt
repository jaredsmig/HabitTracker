package com.breakingbadhabits.app.ui.milestones

import androidx.compose.material3.FilterChip
import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.MilestoneMeasure
import com.breakingbadhabits.core.MilestoneState
import com.breakingbadhabits.core.MilestoneStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

/** Every milestone, open ones first. */
@Composable
fun MilestonesScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    vm: MilestonesViewModel = hiltViewModel(),
) {
    val list by vm.milestones.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        ScreenHeader("Milestones", onBack = onBack, edge = 0.dp) {
            IconButton(onClick = onNew) { Icon(Icons.Filled.Add, "New milestone", tint = Bbh.Primary) }
        }
        val items = list ?: return@Column
        if (items.isEmpty()) {
            EmptyState(
                emoji = "🎯",
                title = "No milestones yet",
                body = "A milestone is a goal with a deadline, like reaching a weight by a date. Reaching one pays a " +
                    "big XP reward and wipes your heat.",
                action = { Button(onClick = onNew) { Text("Set a milestone") } },
            )
        }
        items.forEach { status -> MilestoneCard(status, onClick = { onOpen(status.milestone.id) }) }
    }
}

/** One milestone: where it stands, its chart, its reward, and what you can do with it. */
@Composable
fun MilestoneDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpen: (Long) -> Unit,
    vm: MilestoneDetailViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var extending by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        val status = ui.status
        ScreenHeader(status?.milestone?.name ?: "Milestone", onBack = onBack, edge = 0.dp) {
            if (status != null && status.state != MilestoneState.REACHED && status.state != MilestoneState.MISSED) {
                IconButton(onClick = { onEdit(status.milestone.id) }) { Icon(Icons.Filled.Edit, "Edit", tint = Bbh.Muted) }
            }
        }
        if (!ui.loaded) return@Column
        if (status == null) {
            Text("This milestone no longer exists.", color = Bbh.TextDim)
            return@Column
        }
        val m = status.milestone
        val unit = if (m.unit.isBlank()) "" else " ${m.unit}"
        val color = stateColor(status)

        SystemPanel(Modifier.fillMaxWidth(), accent = color) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(m.emoji, fontSize = 28.sp)
                Text("${(status.shown * 100).roundToInt()}%", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = color)
                Chip(
                    when (status.state) {
                        MilestoneState.OPEN -> if (status.aheadOfPace) "On pace" else "Behind pace"
                        MilestoneState.REACHED -> "Reached"
                        MilestoneState.MISSED -> "Date passed"
                        MilestoneState.UPCOMING -> "Not started"
                    },
                    color,
                )
            }
            CheckpointBar(status, height = 14.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Figure("Start", formatValue(m.startValue) + unit)
                Figure("Now", formatValue(status.value) + unit)
                Figure("Target", formatValue(m.targetValue) + unit)
            }
            Text(statusLine(status), color = Bbh.TextDim, fontSize = 13.sp)
            if (status.slidBack) {
                Text(
                    "Best so far: ${(status.best * 100).roundToInt()}% (the faint part of the bar). " +
                        "If the date passes, you're paid on your best.",
                    color = Bbh.TextDim, fontSize = 12.sp,
                )
            }
            Text(
                "${formatDate(m.startDate)} to ${formatDate(m.dueDate)} · ${m.measure.label}" +
                    (ui.quest?.let { ": ${it.emoji} ${it.name}" } ?: ""),
                color = Bbh.TextDim, fontSize = 12.sp,
            )
            if (m.measure.needsQuest && ui.quest == null) {
                Text("The quest this counted has been removed, so it can't move any more.", color = Bbh.Hazmat, fontSize = 12.sp)
            }
        }

        SystemPanel(
            Modifier.fillMaxWidth(), title = "PROGRESS",
            info = "Solid line: what happened. Dashed line: the pace needed to finish on time. " +
                "Recent zooms to your last ${MilestoneStatus.RECENT_DAYS} days so small changes show; " +
                "Whole goal spans the start to the due date.",
        ) {
            val recent by vm.chartRecent.collectAsStateWithLifecycle()
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = recent, onClick = { vm.setChartRecent(true) }, label = { Text("Recent") })
                FilterChip(selected = !recent, onClick = { vm.setChartRecent(false) }, label = { Text("Whole goal") })
            }
            MilestoneChart(status, recent = recent)
        }

        if (m.measure == MilestoneMeasure.MANUAL) {
            SystemPanel(Modifier.fillMaxWidth(), title = "YOUR NUMBERS") {
                if (status.state == MilestoneState.OPEN) {
                    Button(onClick = { adding = true }) { Text("Enter today's number") }
                }
                if (ui.entries.isEmpty()) Text("Nothing entered yet.", color = Bbh.TextDim, fontSize = 13.sp)
                ui.entries.take(8).forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatDate(entry.date), Modifier.weight(1f), fontFamily = SystemFont, fontSize = 12.sp)
                        Text(formatValue(entry.value) + unit, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { vm.removeEntry(entry) }) { Text("Remove", color = Bbh.TextDim, fontSize = 12.sp) }
                    }
                }
            }
        }

        SystemPanel(
            Modifier.fillMaxWidth(), title = "REWARD",
            info = "Reaching it pays +${"%,d".format(m.rewardXp)} XP and wipes your heat to zero. Checkpoints at " +
                "25%, 50% and 75% are noted on Today but pay nothing. If the date passes " +
                "first, you're paid for how far you got and can set a new date for the rest.",
        ) {
            Text("Reaching it: +${"%,d".format(m.rewardXp)} XP, heat to zero", fontWeight = FontWeight.SemiBold)
            Text(
                "Checkpoints at 25%, 50%, 75% (no XP)" +
                    if (status.checkpoints.isEmpty()) "" else " · passed ${status.checkpoints.sorted().joinToString { "$it%" }}",
                fontSize = 13.sp,
            )
            Text("Earned so far: +${"%,d".format(status.xpEarned)} XP", color = Bbh.Crystal, fontFamily = SystemFont, fontSize = 13.sp)
        }

        if (status.state == MilestoneState.MISSED) {
            SystemPanel(Modifier.fillMaxWidth(), title = "KEEP GOING", accent = Bbh.Hazmat) {
                if (ui.extended) {
                    Text("You set a new date for the rest of this one. It continues as its own milestone.", fontSize = 13.sp)
                } else {
                    Text("You got ${(status.best * 100).roundToInt()}% of the way and were paid for it. Set a new date " +
                        "for the rest: it's worth the +${"%,d".format(status.remainingXp)} XP that's left.", fontSize = 13.sp)
                    Button(onClick = { extending = true }) { Text("Set a new date") }
                }
            }
        }

        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Delete milestone", color = Bbh.Heat)
        }
    }

    if (adding) {
        NumberDialog(
            title = "Today's number",
            unit = ui.status?.milestone?.unit.orEmpty(),
            onDismiss = { adding = false },
            onSave = { adding = false; vm.addEntry(it) },
        )
    }
    if (extending) {
        DueDateDialog(
            initial = GameClock.today().plusDays(30),
            onDismiss = { extending = false },
            onPick = { date ->
                extending = false
                if (date.isAfter(GameClock.today())) vm.extend(date, onOpen)
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this milestone?") },
            text = { Text("It disappears, along with any XP it paid. Your quests and other progress are untouched.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("Delete", color = Bbh.Heat) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface,
        )
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Column {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(label, color = Bbh.TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun NumberDialog(title: String, unit: String, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by remember { mutableStateOf("") }
    val value = text.toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' || it == '-' }.take(12) },
                singleLine = true,
                suffix = { if (unit.isNotBlank()) Text(unit, fontSize = 12.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = { TextButton(onClick = { value?.let(onSave) }, enabled = value != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = Bbh.Surface,
    )
}

/** Android's calendar picker, handing back a plain date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DueDateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // The picker works in UTC midnights, whatever the phone's zone.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis != null) onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                else onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}

/** Compact list: a few open milestones and a way to see them all. */
@Composable
fun MilestonesPanel(
    all: List<MilestoneStatus>,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
    max: Int = 3,
    onOpen: (Long) -> Unit = { onOpenAll() },
) {
    val open = all.forDisplay().filter { it.state == MilestoneState.OPEN || it.state == MilestoneState.UPCOMING }
    SystemPanel(modifier.fillMaxWidth(), title = "MILESTONES") {
        if (open.isEmpty()) {
            Text("A goal with a deadline, like a weight by a date. Reaching one pays big and wipes heat.",
                color = Bbh.TextDim, fontSize = 13.sp)
        }
        open.take(max).forEach { MilestoneCard(it, onClick = { onOpen(it.milestone.id) }) }
        OutlinedButton(onClick = onOpenAll) {
            Text(
                when {
                    all.isEmpty() -> "Set a milestone"
                    open.size > max -> "All ${all.size} milestones"
                    else -> "Open milestones"
                }
            )
        }
    }
}
