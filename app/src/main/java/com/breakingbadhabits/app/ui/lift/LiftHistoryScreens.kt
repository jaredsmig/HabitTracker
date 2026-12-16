package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.lift.LiftExercise
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.app.data.lift.WorkoutRecord
import com.breakingbadhabits.app.data.lift.toCore
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.SectionLabel
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.LiftRecords
import com.breakingbadhabits.core.LiftSet
import com.breakingbadhabits.core.ExerciseDemos
import com.breakingbadhabits.core.Lifting
import com.breakingbadhabits.core.MuscleGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToLong

// ---- workout history

@HiltViewModel
class WorkoutHistoryViewModel @Inject constructor(repo: LiftRepository) : ViewModel() {
    val workouts: StateFlow<List<WorkoutRecord>?> = repo.workouts
        .map { all -> all.filter { it.entity.endedAt != null } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Every finished workout, newest first. */
@Composable
fun WorkoutHistoryScreen(onBack: () -> Unit, onSession: (Long) -> Unit, vm: WorkoutHistoryViewModel = hiltViewModel()) {
    val list by vm.workouts.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Workout history", onBack = onBack, subtitle = list?.let { "${it.size} finished" })
        val all = list ?: return@Column
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            if (all.isEmpty()) {
                item {
                    EmptyState(emoji = "🏋️", title = "No workouts yet", body = "Finish a workout and it's kept here.")
                }
            }
            items(all, key = { it.id }) { w -> WorkoutCard(w, onClick = { onSession(w.id) }) }
        }
    }
}

// ---- the exercise library, browsed

@HiltViewModel
class ExercisesViewModel @Inject constructor(private val repo: LiftRepository) : ViewModel() {
    init {
        viewModelScope.launch { repo.ensureLibrary() }
    }

    val exercises: StateFlow<List<LiftExercise>> =
        repo.exercises.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(name: String, muscle: MuscleGroup, equipment: Equipment, then: (Long) -> Unit) {
        viewModelScope.launch { then(repo.addCustomExercise(name, muscle, equipment)) }
    }
}

/** Browse the library; tapping a lift opens its records and history. */
@Composable
fun ExercisesScreen(onBack: () -> Unit, onExercise: (Long) -> Unit, vm: ExercisesViewModel = hiltViewModel()) {
    val exercises by vm.exercises.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Exercises", onBack = onBack)
        ExerciseList(
            exercises = exercises,
            onPick = { onExercise(it.id) },
            onCreate = { name, m, eq -> vm.create(name, m, eq, onExercise) },
            modifier = Modifier.weight(1f),
        )
    }
}

// ---- one exercise

/** One workout's sets of the exercise. */
data class ExerciseSession(val workoutId: Long, val name: String, val startedAt: Long, val sets: List<LiftSet>) {
    val best: LiftSet? get() = Lifting.bestSet(sets)
}

data class ExerciseDetailUi(
    val loaded: Boolean = false,
    val exercise: LiftExercise? = null,
    val sessions: List<ExerciseSession> = emptyList(),
    val records: LiftRecords? = null,
)

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    repo: LiftRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val id: Long = handle.get<Long>("id") ?: 0L

    val ui: StateFlow<ExerciseDetailUi> = combine(repo.workouts, repo.exercises) { all, exercises ->
        val sessions = all.filter { it.entity.endedAt != null }.mapNotNull { w ->
            val sets = w.sets.filter { it.exerciseId == id && it.done }
                .sortedWith(compareBy({ it.position }, { it.setIndex })).map { it.toCore() }
            if (sets.isEmpty()) null else ExerciseSession(w.id, w.entity.name, w.entity.startedAt, sets)
        }
        ExerciseDetailUi(
            loaded = true,
            exercise = exercises.firstOrNull { it.id == id },
            sessions = sessions,
            records = Lifting.records(sessions.flatMap { it.sets }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseDetailUi())
}

private fun lb(w: Double): String = Lifting.formatWeight(w.roundToLong().toDouble()) + " lb"

/** An exercise's records (heaviest, best est. 1RM, most reps at each weight) and every session. */
@Composable
fun ExerciseDetailScreen(onBack: () -> Unit, onSession: (Long) -> Unit, vm: ExerciseDetailViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        item {
            ScreenHeader(ui.exercise?.name ?: "Exercise", onBack = onBack, edge = 0.dp, subtitle = ui.exercise?.subtitle)
        }
        ui.exercise?.let { e ->
            if (ExerciseDemos.steps(e.id).isNotEmpty()) {
                item {
                    SystemPanel(Modifier.fillMaxWidth(), title = "HOW TO", accent = Bbh.Primary) {
                        HowToContent(e.id, e.name, e.equipment)
                    }
                }
            }
        }
        if (!ui.loaded) return@LazyColumn
        val records = ui.records
        if (ui.sessions.isEmpty() || records == null) {
            item {
                EmptyState(
                    emoji = "📈",
                    title = "Not done yet",
                    body = "Once you finish a workout with this exercise, its records and history show up here.",
                )
            }
            return@LazyColumn
        }
        item {
            SystemPanel(Modifier.fillMaxWidth(), title = "RECORDS", accent = Bbh.Hazmat) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    StatTile(records.heaviest?.let { lb(it.weight) } ?: "—", "Heaviest", Modifier.weight(1f))
                    StatTile(records.bestE1rm?.let { lb(Lifting.e1rm(it)) } ?: "—", "Best est. 1RM", Modifier.weight(1f))
                    StatTile("${ui.sessions.size}", "Sessions", Modifier.weight(1f))
                }
                records.bestE1rm?.let {
                    Text("Best set: ${Lifting.describe(it)}", style = BbhType.BodySmall, color = Bbh.Text,
                        fontWeight = FontWeight.SemiBold)
                }
                Text("Estimated 1RM uses the Epley formula: weight × (1 + reps ÷ 30).", style = BbhType.Caption, color = Bbh.Muted)
            }
        }
        if (records.mostReps.isNotEmpty()) {
            item { SectionLabel("Most reps at each weight") }
            item {
                BbhCard(Modifier.fillMaxWidth(), spacing = Space.xs) {
                    records.mostReps.entries.take(12).forEach { (w, s) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(if (w > 0) "${Lifting.formatWeight(w)} lb" else "Bodyweight", Modifier.weight(1f),
                                style = BbhType.Body, color = Bbh.Text)
                            Text("${s.reps} reps", style = BbhType.Body, color = Bbh.Text, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item { SectionLabel("History") }
        items(ui.sessions, key = { it.workoutId }) { s ->
            BbhCard(Modifier.fillMaxWidth(), onClick = { onSession(s.workoutId) }, spacing = Space.xs) {
                Row(Modifier.fillMaxWidth()) {
                    Text(s.name, Modifier.weight(1f), style = BbhType.Title, color = Bbh.Text)
                    Text(workoutDate(s.startedAt), style = BbhType.Caption, color = Bbh.Muted)
                }
                SetLines(s.sets)
                s.best?.let { best ->
                    val e = Lifting.e1rm(best)
                    Text("Best: ${Lifting.describe(best)}" + if (e > 0) " · est. 1RM ${lb(e)}" else "",
                        style = BbhType.Caption, color = Bbh.Muted)
                }
            }
        }
    }
}
