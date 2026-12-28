package com.breakingbadhabits.app.ui.lift

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Radius
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.SectionLabel
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.core.Coach
import com.breakingbadhabits.core.CoachSetup
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.Gear
import com.breakingbadhabits.core.Lifting
import com.breakingbadhabits.core.PlanDay
import com.breakingbadhabits.core.PlanLift
import com.breakingbadhabits.core.PlanWeek
import com.breakingbadhabits.core.Verdict
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CoachUi(
    val loaded: Boolean = false,
    val setup: CoachSetup? = null,
    /** This week, then next. Empty before setup. */
    val weeks: List<PlanWeek> = emptyList(),
    val workoutGoing: Boolean = false,
    /** Weights already logged on dumbbell lifts: offered (and ticked the first time) in setup. */
    val loggedDumbbells: List<Double> = emptyList(),
)

/** The coach's plan, worked out from the setup and the logged workouts (core Coach). */
@HiltViewModel
class CoachViewModel @Inject constructor(
    private val repo: LiftRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    init {
        viewModelScope.launch { repo.ensureLibrary() }
    }

    val ui: StateFlow<CoachUi> = combine(settings.coachSetup, repo.coachWorkouts, repo.active, GameClock.hour) { setup, workouts, active, _ ->
        CoachUi(
            loaded = true,
            setup = setup,
            weeks = setup?.let { Coach.weeks(it, workouts, GameClock.today()) }.orEmpty(),
            workoutGoing = active != null,
            loggedDumbbells = CoachSetup.loggedDumbbells(workouts),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoachUi())

    fun start(day: PlanDay, week: PlanWeek, then: () -> Unit) {
        viewModelScope.launch {
            repo.startCoachWorkout(day, week.number)
            then()
        }
    }

    /** The lift hurts: never plan it again; the next lift of the same movement takes its place. */
    fun swap(exerciseId: Long) {
        viewModelScope.launch {
            val setup = settings.coachSetup.first() ?: return@launch
            settings.setCoachSetup(setup.copy(avoid = setup.avoid + exerciseId))
        }
    }

    /** A fresh plan from today: week 1, swapped lifts back. Gear and logged workouts stay. */
    fun startOver(from: CoachSetup? = null, then: () -> Unit) {
        val setup = from ?: ui.value.setup ?: return
        viewModelScope.launch {
            settings.setCoachSetup(setup.startOver(GameClock.today()))
            then()
        }
    }

    fun save(setup: CoachSetup, then: () -> Unit) {
        viewModelScope.launch {
            settings.setCoachSetup(setup)
            then()
        }
    }
}

/** "35 lb each × 10, 10, 9" or "3 × 10" for the plan. */
fun targetText(lift: PlanLift): String {
    val t = lift.target
    val reps = if (t.reps.distinct().size == 1) "${t.sets} × ${t.reps.first()}" else t.reps.joinToString(", ")
    val w = t.weight
    return when {
        w == null && t.verdict == Verdict.NEW && lift.exercise.equipment != Equipment.BODYWEIGHT ->
            "$reps · pick a weight"
        w == null || w <= 0 -> "$reps reps"
        else -> "${Lifting.formatWeight(w)} lb${if (lift.exercise.equipment == Equipment.DUMBBELL) " each" else ""} · $reps"
    }
}

/** The Coach card at the top of the Lift tab: the next day to do, or the way to set it up. */
@Composable
fun CoachCard(onPlan: () -> Unit, onSetup: () -> Unit, onWorkout: () -> Unit, vm: CoachViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    if (!ui.loaded) return
    val week = ui.weeks.firstOrNull()
    if (ui.setup == null || week == null) {
        SystemPanel(Modifier.fillMaxWidth(), title = "COACH", accent = Bbh.Primary) {
            Text("Plans your week from what you log, and tells you the weight and reps for next time.",
                style = BbhType.BodySmall, color = Bbh.Muted)
            Button(onClick = onSetup, modifier = Modifier.fillMaxWidth().height(Space.touch)) {
                Text("Set up your coach", fontWeight = FontWeight.Bold)
            }
        }
        return
    }
    val next = week.nextDay
    if (playful) {
        PlayfulCoachCard(week, next, ui.workoutGoing, onPlan, onStart = { d -> vm.start(d, week, onWorkout) })
        return
    }
    SystemPanel(Modifier.fillMaxWidth(), title = "COACH · ${weekTitle(week)}", accent = Bbh.Primary) {
        Text(
            week.days.joinToString("   ") { (if (it.done) "✓ " else "") + "Day ${it.letter}" },
            style = BbhType.BodySmall, color = Bbh.Muted,
        )
        if (next == null) {
            Text("Week done. Next week's plan is ready on Monday.", style = BbhType.Body, color = Bbh.Text)
        } else {
            Text("Next: Day ${next.letter}", style = BbhType.Title, color = Bbh.Text)
            next.lifts.forEach { lift ->
                Text("${lift.exercise.name}: ${targetText(lift)}", style = BbhType.BodySmall, color = Bbh.Text)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (next != null) {
                Button(
                    onClick = { vm.start(next, week, onWorkout) },
                    enabled = !ui.workoutGoing,
                    modifier = Modifier.weight(1f).height(Space.touch),
                ) { Text("Start Day ${next.letter}") }
            }
            OutlinedButton(onClick = onPlan, modifier = Modifier.weight(1f).height(Space.touch)) { Text("See plan") }
        }
        if (next != null && ui.workoutGoing) {
            Text("Finish the workout in progress to start this.", style = BbhType.Caption, color = Bbh.Muted)
        }
    }
}

/** The coach card in the playful look: the week as dots, the next day's lifts, one big Start. */
@Composable
private fun PlayfulCoachCard(week: PlanWeek, next: PlanDay?, going: Boolean, onPlan: () -> Unit, onStart: (PlanDay) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Bbh.Surface1).padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your plan", style = BbhType.Title.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text)
                Text(
                    if (week.deload) "Week ${week.number}, an easy week to recover"
                    else "Week ${week.number}, ${week.weekInBlock} of ${Coach.WORK_WEEKS} in this block",
                    style = BbhType.Caption, color = Bbh.Muted,
                )
            }
            TextButton(onClick = onPlan) { Text("See plan") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            week.days.forEach { d ->
                val isNext = d == next
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(
                        when {
                            d.done -> LiftColors.Go
                            isNext -> LiftColors.Gold
                            else -> Bbh.Surface3
                        },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (d.done) "✓" else d.letter.toString(),
                        color = if (d.done || isNext) LiftColors.Ink else Bbh.Muted,
                        fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                    )
                }
            }
        }
        if (next == null) {
            Text("Week done. Next week's plan is ready on Monday.", style = BbhType.Body, color = Bbh.Text)
        } else {
            Text("Day ${next.letter}", style = BbhType.Body.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text)
            next.lifts.forEach { lift ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(lift.exercise.name, Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(targetText(lift), style = BbhType.BodySmall, color = Bbh.Muted, maxLines = 1)
                }
            }
            ChunkyButton({ onStart(next) }, Modifier.fillMaxWidth(), enabled = !going, height = 60.dp) {
                ChunkyLabel("Start Day ${next.letter}", size = 20.sp)
            }
            if (going) Text("Finish the workout in progress to start this.", style = BbhType.Caption, color = Bbh.Muted)
        }
    }
}

private fun weekTitle(week: PlanWeek): String =
    if (week.deload) "WEEK ${week.number} · DELOAD" else "WEEK ${week.number} · ${week.weekInBlock} OF ${Coach.WORK_WEEKS}"

/** This week and next, day by day. */
@Composable
fun CoachPlanScreen(onBack: () -> Unit, onSetup: () -> Unit, onWorkout: () -> Unit, vm: CoachViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var swapping by remember { mutableStateOf<PlanLift?>(null) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Coach", onBack = onBack)
        if (!ui.loaded) return@Column
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            item(key = "setup") {
                OutlinedButton(onClick = onSetup, modifier = Modifier.fillMaxWidth().height(Space.touch)) {
                    Icon(Icons.Filled.Settings, null)
                    Text("  Plan settings: gear, days, length")
                }
            }
            ui.weeks.forEachIndexed { i, week ->
                item(key = "week-$i") {
                    SectionLabel(
                        (if (i == 0) "This week · " else "Next week · ") + weekTitle(week).lowercase()
                            .replaceFirstChar { it.uppercase() },
                    )
                }
                if (i == 0 && week.deload) {
                    item(key = "deload") {
                        Text("Deload: same weights, half the sets, easy reps. Lets you recover so the next block moves.",
                            style = BbhType.BodySmall, color = Bbh.Muted)
                    }
                }
                items(week.days, key = { "day-$i-${it.letter}" }) { day ->
                    DayCard(
                        day = day,
                        current = i == 0,
                        canStart = i == 0 && !day.done && !ui.workoutGoing,
                        onStart = { vm.start(day, week, onWorkout) },
                        onSwap = { swapping = it },
                        blocked = i == 0 && !day.done && ui.workoutGoing,
                    )
                }
            }
            if (ui.setup != null) {
                item(key = "over") { StartOverButton { vm.startOver {} } }
            }
        }
    }
    swapping?.let { lift ->
        AlertDialog(
            onDismissRequest = { swapping = null },
            title = { Text("Stop planning ${lift.exercise.name}?") },
            text = { Text("The coach won't plan it again and picks another ${lift.pattern.label.lowercase()} lift for your gear, from now on. If it hurts, this is the way out: never push through pain. You can bring it back in Plan settings. To change it for one workout only, use Swap for today during the workout.") },
            confirmButton = { TextButton(onClick = { vm.swap(lift.exercise.id); swapping = null }) { Text("Stop planning it") } },
            dismissButton = { TextButton(onClick = { swapping = null }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}

@Composable
private fun DayCard(day: PlanDay, current: Boolean, canStart: Boolean, onStart: () -> Unit, onSwap: (PlanLift) -> Unit, blocked: Boolean = false) {
    BbhCard(Modifier.fillMaxWidth(), spacing = Space.xs) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Day ${day.letter}", Modifier.weight(1f), style = BbhType.Title,
                color = if (day.done) Bbh.Success else Bbh.Text)
            if (day.done) Text("✓ Done", style = BbhType.Caption, color = Bbh.Success)
        }
        Block("Warm-up", day.warmUp.joinToString("\n") { "• $it" })
        day.lifts.forEach { LiftLine(it, showTarget = current, onSwap = onSwap) }
        Text("Rest ${Lifting.formatDuration(day.restSeconds * 1000L)} between sets.", style = BbhType.Caption, color = Bbh.Muted)
        Block("Cardio finisher", day.cardio)
        if (day.core.isNotEmpty()) Text("Abs", style = BbhType.Caption, color = Bbh.Primary)
        day.core.forEach { LiftLine(it, showTarget = current, onSwap = onSwap) }
        Block("Cool-down", day.stretch)
        if (canStart) {
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(Space.touch)) { Text("Start Day ${day.letter}") }
        } else if (blocked) {
            Text("Finish the workout in progress to start this.", style = BbhType.Caption, color = Bbh.Muted)
        }
    }
}

@Composable
private fun Block(title: String, text: String) {
    Column {
        Text(title, style = BbhType.Caption, color = Bbh.Primary)
        Text(text, style = BbhType.BodySmall, color = Bbh.Muted)
    }
}

@Composable
private fun LiftLine(lift: PlanLift, showTarget: Boolean, onSwap: (PlanLift) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(lift.exercise.name, style = BbhType.Body, color = Bbh.Text)
            Text(
                if (showTarget) targetText(lift) + " · " + lift.target.why
                else "${lift.target.sets} sets of ${lift.range.label}",
                style = BbhType.Caption, color = Bbh.Muted,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Lift options", tint = Bbh.Muted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Stop planning this lift") }, onClick = { menu = false; onSwap(lift) })
            }
        }
    }
}

/** Gear, days a week, session length. Saving keeps the start date and swapped-out lifts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachSetupScreen(onDone: () -> Unit, onFirstPlan: () -> Unit = onDone, vm: CoachViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    if (!ui.loaded) return
    val start = ui.setup ?: CoachSetup(start = CoachSetup.mondayOf(GameClock.today()))
    // The first time, the dumbbells you've already logged are ticked for you.
    var dumbbells by remember(ui.setup) {
        mutableStateOf(if (ui.setup == null) ui.loggedDumbbells.toSet() else start.dumbbells.toSet())
    }
    var gear by remember(ui.setup) { mutableStateOf(start.gear) }
    var days by remember(ui.setup) { mutableStateOf(start.daysPerWeek) }
    var minutes by remember(ui.setup) { mutableStateOf(start.minutes) }
    var core by remember(ui.setup) { mutableStateOf(start.core) }
    var avoid by remember(ui.setup) { mutableStateOf(start.avoid) }
    var other by remember { mutableStateOf("") }
    var leaving by remember { mutableStateOf(false) }

    fun built(): CoachSetup {
        // A weight typed but not yet added counts too.
        val all = dumbbells + listOfNotNull(CoachSetup.parseWeight(other))
        // A days change is kept with the week it starts, so past weeks keep theirs.
        return start.withDays(days, GameClock.today()).copy(
            dumbbells = all.sorted(), gear = gear, minutes = minutes, core = core, avoid = avoid,
        )
    }
    val changed = ui.setup == null || built() != ui.setup
    val back: () -> Unit = { if (changed && ui.setup != null) { leaving = true } else { onDone() } }
    BackHandler(enabled = changed && ui.setup != null) { leaving = true }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            if (ui.setup == null) "Set up your coach" else "Plan settings",
            subtitle = if (ui.setup == null) "Tell the coach what you have. It plans the rest."
            else "${days} days a week, ${minutes} min, ${dumbbells.size} dumbbell pairs. Saving rebuilds the plan; logged workouts stay.",
            onBack = back,
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            item {
                SectionLabel("Dumbbells you own (lb each)")
                Text("Tap each weight you have. Ones you've logged before are listed too.",
                    style = BbhType.Caption, color = Bbh.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (CoachSetup.COMMON_DUMBBELLS + ui.loggedDumbbells + dumbbells).distinct().sorted().forEach { w ->
                        FilterChip(
                            selected = w in dumbbells,
                            onClick = { dumbbells = if (w in dumbbells) dumbbells - w else dumbbells + w },
                            label = { Text(Lifting.formatWeight(w)) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    OutlinedTextField(
                        other, { other = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                        label = { Text("Another, like 17.5") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(160.dp), singleLine = true,
                    )
                    TextButton(onClick = {
                        CoachSetup.parseWeight(other)?.let { dumbbells = dumbbells + it }
                        other = ""
                    }) { Text("Add") }
                }
            }
            item {
                SectionLabel("Other gear")
                Gear.entries.forEach { g ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.label, Modifier.weight(1f), style = BbhType.Body, color = Bbh.Text)
                        Switch(checked = g in gear, onCheckedChange = { on -> gear = if (on) gear + g else gear - g })
                    }
                }
            }
            item {
                SectionLabel("Days a week")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoachSetup.DAYS.forEach { n ->
                        FilterChip(selected = days == n, onClick = { days = n }, label = { Text("$n") })
                    }
                }
            }
            item {
                SectionLabel("Session length")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoachSetup.LENGTHS.forEach { m ->
                        FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") })
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Abs", style = BbhType.Body, color = Bbh.Text)
                        Text("Adds one ab exercise (like dead bugs or crunches), 2 sets, after the cardio on some days. 4 to 6 sets a week.",
                            style = BbhType.Caption, color = Bbh.Muted)
                    }
                    Switch(checked = core, onCheckedChange = { core = it })
                }
            }
            if (avoid.isNotEmpty()) {
                item {
                    SectionLabel("Lifts you swapped out")
                    val names = com.breakingbadhabits.core.ExerciseLibrary.all.associateBy { it.id }
                    avoid.sorted().forEach { id ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(names[id]?.name ?: "Lift", Modifier.weight(1f), style = BbhType.Body, color = Bbh.Text)
                            TextButton(onClick = { avoid = avoid - id }) { Text("Bring back") }
                        }
                    }
                }
            }
            if (ui.setup != null) {
                // With the edits on this page, so none are lost.
                item { StartOverButton { vm.startOver(built(), onDone) } }
            }
        }
        // Save stays on screen, so a change is never lost below the fold.
        Box(Modifier.fillMaxWidth().background(Bbh.Background).padding(horizontal = Space.screen, vertical = Space.sm)) {
            if (playful) {
                ChunkyButton({ vm.save(built(), if (ui.setup == null) onFirstPlan else onDone) }, Modifier.fillMaxWidth(), enabled = changed) {
                    ChunkyLabel(if (ui.setup == null) "Build my plan" else "Save changes")
                }
            } else {
                Button(
                    onClick = { vm.save(built(), if (ui.setup == null) onFirstPlan else onDone) },
                    enabled = changed,
                    modifier = Modifier.fillMaxWidth().height(Space.touch + Space.sm),
                ) { Text(if (ui.setup == null) "Build my plan" else "Save changes", fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text("Save your changes?") },
            text = { Text("Saving rebuilds the plan with them. Your logged workouts stay.") },
            confirmButton = { TextButton(onClick = { leaving = false; vm.save(built(), onDone) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { leaving = false; onDone() }) { Text("Don't save") } },
            containerColor = Bbh.Surface1,
        )
    }
}

/** "Start the plan over", with a check first. On the plan and in Plan settings. */
@Composable
private fun StartOverButton(onConfirm: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    TextButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().height(Space.touch)) {
        Text("Start the plan over", color = Bbh.Muted)
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Start the plan over?") },
            text = {
                Text("Back to week 1 from today, with any lifts you swapped out brought back. " +
                    "Your gear and logged workouts stay, so the coach still knows your weights.")
            },
            confirmButton = { TextButton(onClick = { confirm = false; onConfirm() }) { Text("Start over") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}
