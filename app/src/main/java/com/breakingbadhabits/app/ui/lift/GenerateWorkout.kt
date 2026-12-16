package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.breakingbadhabits.core.CoachSetup
import com.breakingbadhabits.core.Focus
import com.breakingbadhabits.core.PlanDay
import com.breakingbadhabits.core.QuickWorkout
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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
)

data class GenerateUi(
    val loaded: Boolean = false,
    val setup: CoachSetup? = null,
    val choice: GenerateChoice = GenerateChoice(),
    val minutes: Int = 45,
    val day: PlanDay? = null,
    val workoutGoing: Boolean = false,
)

/** A workout for one day, outside the plan (core QuickWorkout). */
@HiltViewModel
class GenerateWorkoutViewModel @Inject constructor(
    private val repo: LiftRepository,
    settings: SettingsRepository,
) : ViewModel() {
    init {
        viewModelScope.launch { repo.ensureLibrary() }
    }

    private val choice = MutableStateFlow(GenerateChoice())

    val ui: StateFlow<GenerateUi> = combine(settings.coachSetup, repo.coachWorkouts, repo.active, choice) { setup, workouts, active, c ->
        val minutes = c.minutes ?: setup?.minutes ?: 45
        GenerateUi(
            loaded = true, setup = setup, choice = c, minutes = minutes,
            day = setup?.let { QuickWorkout.build(it, c.focus, minutes, workouts, c.seed, c.swaps) },
            workoutGoing = active != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GenerateUi())

    fun setFocus(f: Focus) = choice.update { GenerateChoice(focus = f, minutes = it.minutes) }
    fun setMinutes(m: Int) = choice.update { GenerateChoice(focus = it.focus, minutes = m) }
    fun shuffle() = choice.update { it.copy(seed = it.seed + 1, swaps = emptyMap()) }
    fun swap(index: Int) = choice.update { it.copy(swaps = it.swaps + (index to (it.swaps[index] ?: 0) + 1)) }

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
    var howTo by remember { mutableStateOf<com.breakingbadhabits.core.LibraryExercise?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(),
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
        item { SectionLabel("${day.all.size} exercises") }
        itemsIndexed(day.all, key = { i, l -> "$i-${l.exercise.id}" }) { i, lift ->
            BbhCard(Modifier.fillMaxWidth(), spacing = Space.xxs) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    DemoThumb(lift.exercise.id, lift.exercise.equipment, size = 52.dp, onClick = { howTo = lift.exercise })
                    Column(Modifier.weight(1f)) {
                        Text("${lift.target.sets} × ${lift.exercise.name}", style = BbhType.Body, color = Bbh.Text, fontWeight = FontWeight.SemiBold)
                        Text(targetText(lift), style = BbhType.Caption, color = Bbh.Muted)
                    }
                    TextButton(onClick = { vm.swap(i) }) { Text("Swap") }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text("Warm-up: ${day.warmUp.joinToString(" · ")}", style = BbhType.Caption, color = Bbh.Muted)
                Text("Finish: ${day.cardio}", style = BbhType.Caption, color = Bbh.Muted)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedButton(onClick = vm::shuffle, modifier = Modifier.weight(1f).height(52.dp)) { Text("Shuffle") }
                Button(onClick = { vm.start(onWorkout) }, modifier = Modifier.weight(2f).height(52.dp), enabled = day.all.isNotEmpty()) {
                    Text(if (ui.workoutGoing) "Go to workout in progress" else "Start workout", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (ui.workoutGoing) {
            item { Text("A workout is already going. Finish it first to start this one.", style = BbhType.Caption, color = Bbh.Muted) }
        }
    }
    howTo?.let { e -> HowToSheet(e.id, e.name, e.equipment) { howTo = null } }
}
