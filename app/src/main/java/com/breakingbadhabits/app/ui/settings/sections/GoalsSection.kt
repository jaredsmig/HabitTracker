package com.breakingbadhabits.app.ui.settings.sections

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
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
import com.breakingbadhabits.app.ui.components.NavRow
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
import com.breakingbadhabits.app.ui.components.HintLine
import com.breakingbadhabits.app.ui.components.LabelWithInfo

/**
 * Goals & targets: milestones (goals with a deadline, on their own pages), the daily targets
 * measured by the phone, and how Today draws them.
 */
@Composable
fun GoalsSection(vm: SettingsViewModel, onMilestones: () -> Unit) {
    val targets by vm.targets.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val history by vm.healthHistory.collectAsStateWithLifecycle()
    val openMilestones by vm.openMilestones.collectAsStateWithLifecycle()

    NavRow(
        icon = Icons.Filled.Flag,
        title = "Milestones",
        summary = when (openMilestones) {
            0 -> "None open · a goal with a deadline"
            1 -> "1 open · add or edit goals with a deadline"
            else -> "$openMilestones open · add or edit goals with a deadline"
        },
        onClick = onMilestones,
    )

    SystemPanel(
        Modifier.fillMaxWidth(), title = "DAILY TARGETS",
        info = "Measured by your phone, not checked off. They pay no XP and missing one costs nothing.",
    ) {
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
 * One target and how its goal is set: Fixed, Ramp, or Beat recent, showing only the fields that
 * mode needs and a one-line preview. An "at least" target has an on/off switch. The calorie
 * target picks one of Off, Show only (no goal), Fixed, Ramp down or Below your recent self.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetEditor(t: Target, history: Map<LocalDate, HealthDay>, vm: SettingsViewModel) {
    val today = GameClock.today()
    val down = t.kind.atMost
    // The calorie target always shows its choices (Off is one of them); the others only when on.
    val showModes = down || t.enabled
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!down) {
                Switch(checked = t.enabled, onCheckedChange = { on -> vm.updateTarget(t.kind) { it.copy(enabled = on) } })
            }
            Column(Modifier.weight(1f)) {
                Text(t.kind.label, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        down && !t.enabled -> "off"
                        down && t.mode == GoalMode.SHOW_ONLY -> "what you logged, no limit"
                        down -> "stay at or under"
                        else -> "reach at least"
                    },
                    color = Bbh.TextDim, fontSize = 11.sp,
                )
            }
            if ((t.mode == GoalMode.FIXED && t.enabled) || (!down && !t.enabled)) {
                GoalField(t.goal, t.kind, enabled = t.enabled) { g -> vm.updateTarget(t.kind) { it.copy(goal = g) } }
            }
        }
        if (showModes) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (down) {
                    FilterChip(
                        selected = !t.enabled,
                        onClick = { vm.updateTarget(t.kind) { it.copy(enabled = false) } },
                        label = { Text("Off") },
                    )
                }
                t.kind.modes.forEach { m ->
                    FilterChip(
                        selected = t.enabled && t.mode == m,
                        onClick = { vm.setGoalMode(t.kind, m) },
                        label = { Text(m.labelFor(t.kind)) },
                    )
                }
            }
        }
        if (t.enabled) {
            when (t.mode) {
                GoalMode.FIXED -> Unit
                GoalMode.SHOW_ONLY ->
                    HintLine("No limit", "Today shows what Cronometer logged; tap it there to open Cronometer.")
                GoalMode.RAMP -> {
                    HintLine(
                        "A step each Monday",
                        if (down) "Comes down from what you eat now to your goal, a step each Monday."
                        else "Climbs from where you are now to your goal, a step each Monday.",
                    )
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
                    HintLine(
                        "Resets each Monday",
                        if (down) "Each Monday: your median intake of the last 14 days with food logged, minus a bit."
                        else "Each Monday: your median of the last 14 days with data, plus a bit.",
                    )
                    Stepper(
                        if (down) "Below your median, %" else "Above your median, %", t.pct,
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

/** A goal preview: one short line in view, the full sentence behind the ⓘ. */
private data class GoalPreview(val short: String, val detail: String)

@Composable
private fun Preview(p: GoalPreview?) {
    if (p == null) return
    LabelWithInfo(p.short, p.detail, style = BbhType.BodySmall, color = Bbh.Primary, fontWeight = FontWeight.Medium,
        infoTitle = "How it's worked out")
}

private fun n(value: Int) = "%,d".format(value)

/**
 * "Starts at 6,200 (your recent median) → 10,000 steps by Mar 1, +475 a week." The calorie limit
 * reads the same way going down: "Starts at 2,350 (your recent median) → 1,900 kcal by Mar 1,
 * −50 a week."
 */
private fun rampPreview(t: Target, history: Map<LocalDate, HealthDay>, today: LocalDate): GoalPreview? {
    val end = t.endGoal ?: return null
    val endDate = t.endDate ?: return null
    val baseline = t.baseline ?: return null
    val start = t.startDate ?: today
    val unit = t.kind.unit
    val by = endDate.format(shortDate)
    // The baseline was the median if there was enough history before the start, else the typed goal.
    val median = Targets.recentMedian(t.kind, history, before = start)
    val from = if (median != null) "your recent median" else "your old goal; too little recent data"
    if (if (t.kind.atMost) baseline <= end else baseline >= end) {
        return GoalPreview("Goal: ${n(end)} $unit every day",
            "Your starting point (${n(baseline)}, $from) is already at ${n(end)} $unit, so the goal is ${n(end)} every day.")
    }
    if (today.isAfter(endDate)) return GoalPreview("Reached ${n(end)} $unit", "Reached ${n(end)} $unit on $by. It stays there.")
    val first = Targets.goalFor(t, start, history)
    val perWeek = Targets.rampPerWeek(t)?.roundToInt()
    val line = "Starts at ${n(first)} ($from) → ${n(end)} $unit by $by" + when {
        perWeek != null && perWeek > 0 -> ", +${n(perWeek)} a week."
        perWeek != null && perWeek < 0 -> ", −${n(-perWeek)} a week."
        else -> "."
    }
    val now = Targets.goalFor(t, today, history)
    return GoalPreview(
        "This week: ${n(now)} → ${n(end)} $unit by $by",
        if (now != first) "$line This week: ${n(now)}." else line,
    )
}

/**
 * "This week: 7,200 steps (your median 6,500 + 10%)." For the calorie limit: "This week:
 * 1,890 kcal (your median 2,100 − 10%)."
 */
private fun beatPreview(t: Target, history: Map<LocalDate, HealthDay>, today: LocalDate): GoalPreview? {
    val g = Targets.goalDetail(t, today, history)
    val unit = t.kind.unit
    val median = g.median?.roundToInt()
    val sign = if (t.kind.atMost) "−" else "+"
    val detail = when {
        g.basis == GoalBasis.MEDIAN && median != null ->
            "This week: ${n(g.goal)} $unit (your median ${n(median)} $sign ${t.pct}%). Sets itself again each Monday."
        g.basis == GoalBasis.FLOOR && median != null && t.kind.atMost ->
            "This week: ${n(g.goal)} $unit, your \"never below\" (your median ${n(median)} $sign ${t.pct}% is lower)."
        g.basis == GoalBasis.FLOOR && median != null ->
            "This week: ${n(g.goal)} $unit, your floor (your median ${n(median)} $sign ${t.pct}% is lower)."
        g.basis == GoalBasis.FLOOR ->
            "This week: ${n(g.goal)} $unit, your floor. Too little recent data for a median yet."
        t.kind.atMost ->
            "This week: ${n(g.goal)} $unit, your typed limit. Too little food logged for a median yet."
        else -> return null
    }
    return GoalPreview("This week: ${n(g.goal)} $unit", detail)
}
