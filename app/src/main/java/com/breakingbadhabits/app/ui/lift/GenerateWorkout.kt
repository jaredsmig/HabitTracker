package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.layout.Arrangement
import com.breakingbadhabits.app.ui.theme.Radius
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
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
import com.breakingbadhabits.app.data.lift.LiftExercise
import com.breakingbadhabits.core.CoachSetup
import com.breakingbadhabits.core.CoachWorkout
import com.breakingbadhabits.core.ExerciseLibrary
import com.breakingbadhabits.core.Focus
import com.breakingbadhabits.core.PlanDay
import com.breakingbadhabits.core.QuickWorkout
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the generate page asks for. Kept while the page is open only. */
data class GenerateChoice(
    val focus: Focus = Focus.FULL,
    val minutes: Int? = null,
    val seed: Int = 0,
    /** Swap taps per lift, by its place in the list. */
    val swaps: Map<Int, Int> = emptyMap(),
    /** Lifts picked from the swap list, by place in the list. */
    val picked: Map<Int, Long> = emptyMap(),
)

data class GenerateUi(
    val loaded: Boolean = false,
    val setup: CoachSetup? = null,
    val choice: GenerateChoice = GenerateChoice(),
    val minutes: Int = 45,
    val day: PlanDay? = null,
    val workoutGoing: Boolean = false,
    val history: List<CoachWorkout> = emptyList(),
    val exercises: List<LiftExercise> = emptyList(),
)

/** A workout for one day, outside the plan (core QuickWorkout). */
@HiltViewModel
class GenerateWorkoutViewModel @Inject constructor(
    private val repo: LiftRepository,
    settings: SettingsRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    init {
        viewModelScope.launch { repo.ensureLibrary() }
    }

    private val choice = MutableStateFlow(
        GenerateChoice(focus = savedState.get<String>("focus")?.let { f -> Focus.entries.firstOrNull { it.name == f } } ?: Focus.FULL)
    )

    val ui: StateFlow<GenerateUi> = combine(settings.coachSetup, repo.coachWorkouts, repo.active, repo.exercises, choice) { setup, workouts, active, exercises, c ->
        val minutes = c.minutes ?: setup?.minutes ?: 45
        GenerateUi(
            loaded = true, setup = setup, choice = c, minutes = minutes,
            day = setup?.let { QuickWorkout.build(it, c.focus, minutes, workouts, c.seed, c.swaps, c.picked) },
            workoutGoing = active != null,
            history = workouts.sortedByDescending { it.startedAt },
            exercises = exercises,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GenerateUi())

    fun setFocus(f: Focus) = remake { GenerateChoice(focus = f, minutes = it.minutes) }
    fun setMinutes(m: Int) = remake { GenerateChoice(focus = it.focus, minutes = m) }

    /** A new list; if lifts were swapped by hand, Undo can bring them back. */
    private fun remake(next: (GenerateChoice) -> GenerateChoice) {
        val before = choice.value
        if (before.swaps.isNotEmpty() || before.picked.isNotEmpty()) _undo.value = before
        choice.value = next(before)
    }
    private val _undo = MutableStateFlow<GenerateChoice?>(null)
    /** The list before the last Shuffle, kept a few seconds so Undo can bring it back. */
    val undo: StateFlow<GenerateChoice?> = _undo.asStateFlow()

    fun shuffle() {
        _undo.value = choice.value
        choice.update { it.copy(seed = it.seed + 1, swaps = emptyMap(), picked = emptyMap()) }
    }

    fun undoShuffle() {
        _undo.value?.let { choice.value = it }
        _undo.value = null
    }

    fun dismissUndo() { _undo.value = null }
    fun pick(index: Int, exerciseId: Long) = choice.update { it.copy(picked = it.picked + (index to exerciseId)) }

    /** The swap list for the lift at [index]: suggestions with the coach's weight for each. */
    fun swapChoices(index: Int): List<SwapChoice> {
        val u = ui.value
        val setup = u.setup ?: return emptyList()
        val day = u.day ?: return emptyList()
        val lift = day.all.getOrNull(index) ?: return emptyList()
        val inWorkout = day.all.map { it.exercise.id }.toSet()
        return QuickWorkout.swapOptions(lift.exercise.id, setup, exclude = inWorkout).map { o ->
            val plan = QuickWorkout.planLift(o.exercise, QuickWorkout.patternOf(o.exercise.id), lift.target.sets, setup, u.history)
            SwapChoice(o, targetText(plan))
        }
    }

    fun start(then: () -> Unit) {
        val u = ui.value
        val day = u.day ?: return
        viewModelScope.launch {
            repo.startCoachWorkout(day, 0, name = QuickWorkout.name(u.choice.focus))
            then()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenerateWorkoutScreen(
    onBack: () -> Unit,
    onSetup: () -> Unit,
    onWorkout: () -> Unit,
    vm: GenerateWorkoutViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val undo by vm.undo.collectAsStateWithLifecycle()
    var howTo by remember { mutableStateOf<com.breakingbadhabits.core.LibraryExercise?>(null) }
    var swapping by remember { mutableStateOf<Int?>(null) }
    var searching by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.weight(1f),
        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        item { ScreenHeader("Generate a workout", onBack = onBack, edge = 0.dp, subtitle = "One day, outside your plan") }
        if (!ui.loaded) return@LazyColumn
        if (ui.setup == null) {
            item {
                SystemPanel(Modifier.fillMaxWidth(), title = "YOUR GEAR FIRST", accent = Bbh.Primary) {
                    Text("Tell the coach which dumbbells and gear you have, so it can pick lifts and weights.",
                        style = BbhType.BodySmall, color = Bbh.Text)
                    Button(onClick = onSetup, modifier = Modifier.fillMaxWidth()) { Text("Set up my gear") }
                }
            }
            return@LazyColumn
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionLabel("Work on")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Focus.entries.forEach { f ->
                        FilterChip(selected = ui.choice.focus == f, onClick = { vm.setFocus(f) }, label = { Text(f.label) })
                    }
                }
                SectionLabel("Length")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(30, 45, 60).forEach { m ->
                        FilterChip(selected = ui.minutes == m, onClick = { vm.setMinutes(m) }, label = { Text("$m min") })
                    }
                }
                if (ui.choice.focus == Focus.FULL) {
                    Text("Full body starts with the muscles you worked longest ago.", style = BbhType.Caption, color = Bbh.Muted)
                }
            }
        }
        val day = ui.day ?: return@LazyColumn
        item {
            Text(
                "${day.all.size} exercises · about ${ui.minutes} min",
                style = BbhType.Title.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text,
            )
        }
        itemsIndexed(day.all, key = { i, l -> "$i-${l.exercise.id}" }) { i, lift ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Bbh.Surface2).padding(Space.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                DemoThumb(lift.exercise.id, lift.exercise.equipment, size = if (playful) 64.dp else 52.dp, onClick = { howTo = lift.exercise })
                Column(Modifier.weight(1f)) {
                    Text("${lift.target.sets} × ${lift.exercise.name}", style = BbhType.Body, color = Bbh.Text, fontWeight = FontWeight.Bold)
                    Text(targetText(lift), style = BbhType.Caption, color = Bbh.Muted)
                }
                if (playful) {
                    ChunkyButton({ swapping = i }, Modifier.width(76.dp), color = Bbh.Surface3, height = 45.dp, depth = 3.dp) {
                        ChunkyLabel("Swap", color = Bbh.Text, size = 14.sp)
                    }
                } else {
                    TextButton(onClick = { swapping = i }) { Text("Swap") }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text("Warm-up: ${day.warmUp.joinToString(", ")}", style = BbhType.Caption, color = Bbh.Muted)
                Text("Finish with ${day.cardio}", style = BbhType.Caption, color = Bbh.Muted)
            }
        }
    }
    // Shuffle and Start stay on screen, under the thumb.
    val day = ui.day
    if (ui.loaded && ui.setup != null && day != null) {
        Column(
            Modifier.fillMaxWidth().background(Bbh.Background).padding(horizontal = Space.screen, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            undo?.let { u ->
                LaunchedEffect(u) {
                    kotlinx.coroutines.delay(6_000)
                    vm.dismissUndo()
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm)).background(Bbh.Surface3).padding(start = Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("New lifts picked", Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text)
                    TextButton(onClick = vm::undoShuffle) { Text("Undo", fontWeight = FontWeight.Bold) }
                }
            }
            if (ui.workoutGoing) {
                Text("A workout is already going. Finish it to start this one.", style = BbhType.Caption, color = Bbh.Muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.Bottom) {
                // With a workout going, the main button goes to it rather than starting another.
                val go = { if (ui.workoutGoing) onWorkout() else vm.start(onWorkout) }
                if (playful) {
                    ChunkyButton(vm::shuffle, Modifier.weight(1f), color = Bbh.Surface3, height = 56.dp) {
                        ChunkyLabel("Shuffle", color = Bbh.Text)
                    }
                    ChunkyButton(go, Modifier.weight(2f), height = 56.dp, enabled = day.all.isNotEmpty()) {
                        ChunkyLabel(if (ui.workoutGoing) "Go to workout" else "Start workout")
                    }
                } else {
                    OutlinedButton(onClick = vm::shuffle, modifier = Modifier.weight(1f).height(52.dp)) { Text("Shuffle") }
                    Button(onClick = go, modifier = Modifier.weight(2f).height(52.dp), enabled = day.all.isNotEmpty()) {
                        Text(if (ui.workoutGoing) "Go to workout" else "Start workout", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    }
    swapping?.let { i ->
        val lift = ui.day?.all?.getOrNull(i)
        if (lift == null) {
            swapping = null
        } else {
            SwapSheet(
                name = lift.exercise.name,
                choices = remember(i, ui.day) { vm.swapChoices(i) },
                onPick = { vm.pick(i, it.id); swapping = null },
                onDismiss = { swapping = null },
                onSearch = { searching = i; swapping = null },
            )
        }
    }
    searching?.let { i ->
        ExercisePickerDialog(
            exercises = ui.exercises.filter { ExerciseLibrary.isBuiltIn(it.id) },
            onPick = { vm.pick(i, it.id); searching = null },
            onCreate = null,
            title = "Swap ${ui.day?.all?.getOrNull(i)?.exercise?.name ?: "lift"} for…",
            fits = { e -> ui.setup?.let { st -> ExerciseLibrary.all.firstOrNull { it.id == e.id }?.let { QuickWorkout.fits(it, st) } } ?: true },
            onDismiss = { searching = null },
        )
    }
    howTo?.let { e -> HowToSheet(e.id, e.name, e.equipment) { howTo = null } }
}
