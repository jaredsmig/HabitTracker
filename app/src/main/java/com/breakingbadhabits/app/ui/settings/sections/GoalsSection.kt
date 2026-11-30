package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.ui.components.Stepper
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.milestones.DueDateDialog
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.GoalBasis
import com.breakingbadhabits.core.GoalMode
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Target
import com.breakingbadhabits.core.TargetKind
import com.breakingbadhabits.core.Targets
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Goals & targets: the daily targets measured by the phone, and how Today draws them. */
@Composable
fun GoalsSection(vm: SettingsViewModel) {
    val targets by vm.targets.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val history by vm.healthHistory.collectAsStateWithLifecycle()

    SystemPanel(Modifier.fillMaxWidth(), title = "DAILY TARGETS") {
        Text("Measured by your phone, not checked off. Hitting one earns bonus XP; missing one costs nothing.",
            color = Bbh.TextDim, fontSize = 12.sp)
        targets.forEachIndexed { i, t ->
            if (i > 0) HorizontalDivider(color = Bbh.Outline)
            TargetEditor(t, history, vm)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Show as", Modifier.padding(end = 4.dp))
            TargetStyle.entries.forEach { st ->
                FilterChip(selected = targetStyle == st, onClick = { vm.setTargetStyle(st) }, label = { Text(st.label) })
            }
        }
    }
}

/**
 * One target: on/off and its goal. An "at least" target also picks how its goal is set: Fixed,
 * Ramp to goal, or Beat recent, showing only the fields that mode needs and a one-line preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetEditor(t: Target, history: Map<LocalDate, HealthDay>, vm: SettingsViewModel) {
    val today = LocalDate.now()
    val smartOn = t.kind.canBeSmart && t.enabled
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = t.enabled, onCheckedChange = { on -> vm.updateTarget(t.kind) { it.copy(enabled = on) } })
            Column(Modifier.weight(1f)) {
                Text(t.kind.label, fontWeight = FontWeight.SemiBold)
                Text(if (t.kind.atMost) "stay at or under" else "reach at least", color = Bbh.TextDim, fontSize = 11.sp)
            }
            if (!smartOn || t.mode == GoalMode.FIXED) {
                GoalField(t.goal, t.kind, enabled = t.enabled) { g -> vm.updateTarget(t.kind) { it.copy(goal = g) } }
            }
        }
        if (smartOn) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                GoalMode.entries.forEach { m ->
                    FilterChip(selected = t.mode == m, onClick = { vm.setGoalMode(t.kind, m) }, label = { Text(m.label) })
                }
            }
            when (t.mode) {
                GoalMode.FIXED -> Unit
                GoalMode.RAMP -> {
                    Caption("Climbs from where you are now to your goal, a step each Monday.")
                    LabeledRow("Goal") {
                        GoalField(t.endGoal ?: t.goal, t.kind) { g -> vm.updateTarget(t.kind) { it.copy(endGoal = g) } }
                    }
                    var picking by remember { mutableStateOf(false) }
                    LabeledRow("By") {
                        OutlinedButton(onClick = { picking = true }) {
                            Text(t.endDate?.format(longDate) ?: "Pick a date")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        listOf(4L, 8L, 12L).forEach { weeks ->
                            val date = today.plusWeeks(weeks)
                            FilterChip(
                                selected = t.endDate == date,
                                onClick = { vm.updateTarget(t.kind) { it.copy(endDate = date) } },
                                label = { Text("$weeks weeks") },
                            )
                        }
                    }
                    Preview(rampPreview(t, history, today))
                    if (picking) {
                        DueDateDialog(
                            initial = t.endDate ?: today.plusWeeks(Targets.DEFAULT_RAMP_WEEKS),
                            onDismiss = { picking = false },
                            onPick = { picked ->
                                // A ramp ends in the future; an earlier day is ignored.
                                if (picked.isAfter(today)) vm.updateTarget(t.kind) { it.copy(endDate = picked) }
                                picking = false
                            },
                        )
                    }
                }
                GoalMode.BEAT_RECENT -> {
                    Caption("Each Monday: your median of the last 14 days with data, plus a bit.")
                    Stepper(
                        "Above your median, %", t.pct,
                        onMinus = { vm.updateTarget(t.kind) { it.copy(pct = (it.pct - PCT_STEP).coerceAtLeast(0)) } },
                        onPlus = { vm.updateTarget(t.kind) { it.copy(pct = (it.pct + PCT_STEP).coerceAtMost(Targets.MAX_PCT)) } },
                    )
                    LabeledRow("Never below") {
                        GoalField(t.floor ?: t.kind.defaultFloor, t.kind) { g -> vm.updateTarget(t.kind) { it.copy(floor = g) } }
                    }
                    Preview(beatPreview(t, history, today))
                }
            }
        }
    }
}

private const val PCT_STEP = 5
private val shortDate = DateTimeFormatter.ofPattern("MMM d")
private val longDate = DateTimeFormatter.ofPattern("MMM d, yyyy")

/**
 * A goal number. It holds its own text while you type, so "1", "10", "100" are all typable. Keyed
 * on the stored value too: the targets start as the defaults until the saved ones load, and keying
 * on the kind alone kept showing the default.
 */
@Composable
private fun GoalField(stored: Int, kind: TargetKind, enabled: Boolean = true, onValue: (Int) -> Unit) {
    var text by remember(kind, stored) { mutableStateOf(stored.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            text = v.filter(Char::isDigit).take(6)
            text.toIntOrNull()?.takeIf { it > 0 }?.let(onValue)
        },
        singleLine = true, enabled = enabled,
        suffix = { Text(kind.unit, fontSize = 11.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(140.dp),
    )
}

@Composable
private fun LabeledRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = BbhType.Body, color = Bbh.Text)
        content()
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = BbhType.Caption, color = Bbh.Muted)
}

@Composable
private fun Preview(text: String) {
    if (text.isNotBlank()) Text(text, style = BbhType.BodySmall, color = Bbh.Primary, fontWeight = FontWeight.Medium)
}

private fun n(value: Int) = "%,d".format(value)

/** "Starts at 6,200 (your recent median) → 10,000 steps by Mar 1, +475 a week." */
private fun rampPreview(t: Target, history: Map<LocalDate, HealthDay>, today: LocalDate): String {
    val end = t.endGoal ?: return ""
    val endDate = t.endDate ?: return ""
    val baseline = t.baseline ?: return ""
    val start = t.startDate ?: today
    val unit = t.kind.unit
    val by = endDate.format(shortDate)
    // The baseline was the median if there was enough history before the start, else the typed goal.
    val median = Targets.recentMedian(t.kind, history, before = start)
    val from = if (median != null) "your recent median" else "your old goal; too little recent data"
    if (baseline >= end) {
        return "Your starting point (${n(baseline)}, $from) is already at ${n(end)} $unit, so the goal is ${n(end)} every day."
    }
    if (today.isAfter(endDate)) return "Reached ${n(end)} $unit on $by. It stays there."
    val first = Targets.goalFor(t, start, history)
    val perWeek = Targets.rampPerWeek(t)?.roundToInt()
    val line = "Starts at ${n(first)} ($from) → ${n(end)} $unit by $by" +
        (if (perWeek != null && perWeek > 0) ", +${n(perWeek)} a week." else ".")
    val now = Targets.goalFor(t, today, history)
    return if (now != first) "$line This week: ${n(now)}." else line
}

/** "This week: 7,200 steps (your median 6,500 + 10%)." */
private fun beatPreview(t: Target, history: Map<LocalDate, HealthDay>, today: LocalDate): String {
    val g = Targets.goalDetail(t, today, history)
    val unit = t.kind.unit
    val median = g.median?.roundToInt()
    return when {
        g.basis == GoalBasis.MEDIAN && median != null ->
            "This week: ${n(g.goal)} $unit (your median ${n(median)} + ${t.pct}%). Sets itself again each Monday."
        g.basis == GoalBasis.FLOOR && median != null ->
            "This week: ${n(g.goal)} $unit, your floor (your median ${n(median)} + ${t.pct}% is lower)."
        g.basis == GoalBasis.FLOOR ->
            "This week: ${n(g.goal)} $unit, your floor. Too little recent data for a median yet."
        else -> ""
    }
}
