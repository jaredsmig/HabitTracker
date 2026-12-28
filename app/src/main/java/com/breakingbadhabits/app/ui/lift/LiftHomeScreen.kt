package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.core.ExerciseLibrary
import com.breakingbadhabits.core.Focus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.db.WorkoutEntity
import com.breakingbadhabits.app.data.lift.LiftExercise
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.app.data.lift.Routine
import com.breakingbadhabits.app.data.lift.WorkoutRecord
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.NavRow
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.SectionLabel
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Lifting
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiftHomeUi(
    val loaded: Boolean = false,
    val active: WorkoutEntity? = null,
    val routines: List<Routine> = emptyList(),
    val recent: List<WorkoutRecord> = emptyList(),
    val finishedCount: Int = 0,
    val exercises: Map<Long, LiftExercise> = emptyMap(),
)

@HiltViewModel
class LiftHomeViewModel @Inject constructor(private val repo: LiftRepository) : ViewModel() {
    init {
        viewModelScope.launch { repo.ensureLibrary() }
    }

    val ui: StateFlow<LiftHomeUi> = combine(repo.active, repo.routines, repo.workouts, repo.exercises) { active, routines, workouts, exercises ->
        val finished = workouts.filter { it.entity.endedAt != null }
        LiftHomeUi(
            loaded = true,
            active = active,
            routines = routines,
            recent = finished.take(5),
            finishedCount = finished.size,
            exercises = exercises.associateBy { it.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiftHomeUi())

    /** Starts (or, if one is going, returns) the workout, then hands its id to [then]. */
    fun start(routineId: Long?, then: () -> Unit) {
        viewModelScope.launch {
            repo.startWorkout(routineId)
            then()
        }
    }
}

/** The Lift tab: start a workout, your routines, and what you did lately. */
@Composable
fun LiftHomeScreen(
    onWorkout: () -> Unit,
    onRoutine: (Long) -> Unit,
    onSession: (Long) -> Unit,
    onHistory: () -> Unit,
    onExercises: () -> Unit,
    onCoachPlan: () -> Unit,
    onCoachSetup: () -> Unit,
    onGenerate: (Focus?) -> Unit,
    vm: LiftHomeViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        item {
            ScreenHeader("Lift", subtitle = "Log your lifts. A finished workout can complete a quest.", edge = 0.dp) {
                IconButton(onClick = onHistory) { Icon(Icons.Filled.History, "Workout history", tint = Bbh.Muted) }
            }
        }
        if (!ui.loaded) return@LazyColumn

        // A workout already going comes first: it is what you came back for.
        ui.active?.let { active ->
            item(key = "active") {
                if (playful) {
                    ChunkyButton(onWorkout, Modifier.fillMaxWidth(), color = LiftColors.Gold, height = 76.dp) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Space.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                ChunkyLabel("Resume workout", size = 19.sp)
                                Text(active.name, color = LiftColors.Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            ElapsedText(active.startedAt, BbhType.Figure, color = LiftColors.Ink)
                        }
                    }
                } else {
                    SystemPanel(Modifier.fillMaxWidth(), title = "WORKOUT IN PROGRESS", accent = Bbh.Hazmat) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(active.name, style = BbhType.Title, color = Bbh.Text)
                                ElapsedText(active.startedAt, BbhType.Figure, color = Bbh.Hazmat)
                            }
                            Button(
                                onClick = onWorkout,
                                modifier = Modifier.height(Space.touch),
                                colors = ButtonDefaults.buttonColors(containerColor = Bbh.Hazmat, contentColor = Color.Black),
                            ) { Text("Resume", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        item { CoachCard(onPlan = onCoachPlan, onSetup = onCoachSetup, onWorkout = onWorkout) }

        if (playful) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("Quick workout", style = BbhType.Title.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text)
                    Text("Off-plan today? Pick one. The coach picks the lifts and weights.", style = BbhType.Caption, color = Bbh.Muted)
                }
            }
            item { QuickTiles(onGenerate) }
        } else {
            item {
                SystemPanel(Modifier.fillMaxWidth(), title = "ONE-OFF WORKOUT", accent = Bbh.Primary) {
                    Text("Off-plan today? Pick what to work and how long; the coach picks lifts and weights.",
                        style = BbhType.BodySmall, color = Bbh.Text)
                    Button(onClick = { onGenerate(null) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Generate a workout", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (ui.active == null) {
            item {
                TextButton(
                    onClick = { vm.start(null, onWorkout) },
                    modifier = Modifier.fillMaxWidth().height(Space.touch),
                ) { Text("Or start an empty workout and add lifts as you go", color = Bbh.Muted) }
            }
        }

        item {
            SectionLabel("Recent workouts") {
                if (ui.finishedCount > ui.recent.size) TextButton(onClick = onHistory) { Text("See all ${ui.finishedCount}") }
            }
        }
        if (ui.recent.isEmpty()) {
            item {
                EmptyState(
                    emoji = "🏋️",
                    title = "No workouts yet",
                    body = "Finished workouts show up here with their time, volume and any PRs.",
                )
            }
        }
        items(ui.recent, key = { "workout-${it.id}" }) { w -> WorkoutCard(w, onClick = { onSession(w.id) }) }

        item {
            SectionLabel("Routines") {
                TextButton(onClick = { onRoutine(0) }) { Text("+ New") }
            }
        }
        if (ui.routines.isEmpty()) {
            item {
                EmptyState(
                    emoji = "📋",
                    title = "No routines yet",
                    body = "Optional. A routine is your own saved list of lifts, for days you want to pick them yourself. The coach plans the rest.",
                    action = { OutlinedButton(onClick = { onRoutine(0) }) { Text("+ New routine") } },
                )
            }
        }
        items(ui.routines, key = { "routine-${it.id}" }) { r ->
            BbhCard(Modifier.fillMaxWidth()) {
                Text(r.name, style = BbhType.Title, color = Bbh.Text)
                val names = r.items.map { ui.exercises[it.exerciseId]?.name ?: "Exercise" }
                Text(
                    if (names.isEmpty()) "No exercises yet" else names.joinToString(", "),
                    style = BbhType.BodySmall, color = Bbh.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Button(
                        onClick = { vm.start(r.id, onWorkout) },
                        enabled = ui.active == null && r.items.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(Space.touch),
                    ) { Text("Start") }
                    OutlinedButton(onClick = { onRoutine(r.id) }, modifier = Modifier.weight(1f).height(Space.touch)) {
                        Text("Edit")
                    }
                }
                if (ui.active != null && r.items.isNotEmpty()) {
                    Text("Finish the workout in progress to start this.", style = BbhType.Caption, color = Bbh.Muted)
                }
            }
        }

        item {
            NavRow(Icons.Filled.FitnessCenter, "Exercises", "Records and history for each lift", onClick = onExercises)
        }
    }
}

/** One finished workout in a list: name, date, and how it went. */
@Composable
fun WorkoutCard(w: WorkoutRecord, onClick: () -> Unit) {
    val core = w.toCore().sets
    val sets = core.count { it.counts }
    val volume = Lifting.volume(core)
    BbhCard(Modifier.fillMaxWidth(), onClick = onClick, spacing = Space.xs) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.entity.name, Modifier.weight(1f), style = BbhType.Title, color = Bbh.Text, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(workoutDate(w.entity.startedAt), style = BbhType.Caption, color = Bbh.Muted)
        }
        val duration = (w.entity.endedAt ?: w.entity.startedAt) - w.entity.startedAt
        Text(
            "${Lifting.formatDuration(duration)} · ${volumeText(volume)} · $sets ${if (sets == 1) "set" else "sets"}",
            style = BbhType.BodySmall, color = Bbh.Muted,
        )
    }
}

/** Liftoff-style quick start: one chunky tile per focus, each with a lift that shows it. */
@Composable
private fun QuickTiles(onGenerate: (Focus?) -> Unit) {
    val tiles = listOf(
        Triple(Focus.FULL, 88L, LiftColors.Go),
        Triple(Focus.UPPER, 29L, LiftColors.Easy),
        Triple(Focus.LOWER, 62L, LiftColors.Hard),
        Triple(Focus.PUSH, 10L, Color(0xFFA77BF3)),
        Triple(Focus.PULL, 17L, Color(0xFF2BB7A9)),
        Triple(Focus.ABS, 79L, LiftColors.Gold),
    )
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                pair.forEach { (focus, demo, color) ->
                    ChunkyButton({ onGenerate(focus) }, Modifier.weight(1f), color = color, height = 76.dp) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        ) {
                            DemoThumb(demo, ExerciseLibrary.all.firstOrNull { it.id == demo }?.equipment, size = 52.dp)
                            ChunkyLabel(focus.label, size = 17.sp)
                        }
                    }
                }
            }
        }
    }
}
