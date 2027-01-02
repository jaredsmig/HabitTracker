package com.breakingbadhabits.app.ui.lift

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.db.WorkoutEntity
import com.breakingbadhabits.app.data.db.WorkoutSetEntity
import com.breakingbadhabits.app.data.lift.DEFAULT_REST_SECONDS
import com.breakingbadhabits.app.data.lift.LiftExercise
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.app.data.lift.RestClock
import com.breakingbadhabits.app.data.lift.toCore
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.core.Coach
import com.breakingbadhabits.core.CoachSetup
import com.breakingbadhabits.core.Effort
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.LibraryExercise
import com.breakingbadhabits.core.SessionExtras
import com.breakingbadhabits.core.Progression
import com.breakingbadhabits.core.QuickWorkout
import kotlinx.coroutines.flow.map
import com.breakingbadhabits.core.ExerciseLibrary
import com.breakingbadhabits.core.LiftSet
import com.breakingbadhabits.core.Lifting
import com.breakingbadhabits.core.MuscleGroup
import com.breakingbadhabits.core.RestTimer
import com.breakingbadhabits.core.SetKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** One row of an exercise's set table. */
data class SetRow(
    val set: WorkoutSetEntity,
    val kind: SetKind,
    /** "1", "2"… for working sets, "W", "D", "F" for the others. */
    val label: String,
    /** The matching set from the last time this exercise was done. */
    val previous: LiftSet?,
    /** What an empty box shows faintly, and what ticking it fills in. */
    val weightHint: Double?,
    val repsHint: Int?,
)

/** One exercise in the workout, with its rows. */
data class ExerciseBlock(
    val position: Int,
    val exerciseId: Long,
    val exercise: LiftExercise?,
    val rows: List<SetRow>,
    val restSeconds: Int,
    /** Dumbbell lifts are logged per dumbbell, like Liftoff, not as a total. */
    val perDumbbell: Boolean = false,
)

/**
 * A weight the coach just changed for the rest of a lift's sets after [fromSet] was rated: the
 * new [weight] and each changed set's old weight, for Undo.
 */
data class WeightChange(val fromSet: Long, val weight: Double, val text: String, val previous: List<Pair<Long, Double>>)

/** Something removed from the workout, kept so Undo can put it back. */
data class Removed(val text: String, val sets: List<WorkoutSetEntity>)

data class WorkoutUi(
    val loaded: Boolean = false,
    val workout: WorkoutEntity? = null,
    val blocks: List<ExerciseBlock> = emptyList(),
    val volume: Double = 0.0,
    val doneSets: Int = 0,
    val exercises: List<LiftExercise> = emptyList(),
)

@HiltViewModel
class ActiveWorkoutViewModel @Inject constructor(
    private val repo: LiftRepository,
    private val rest: RestClock,
    private val settings: SettingsRepository,
) : ViewModel() {
    init {
        viewModelScope.launch { repo.ensureLibrary() }
    }

    val restTimer: StateFlow<RestTimer?> = rest.timer

    val ui: StateFlow<WorkoutUi> = combine(repo.active, repo.workouts, repo.exercises, repo.routines, settings.coachSetup) { active, all, exercises, routines, coach ->
        if (active == null) return@combine WorkoutUi(loaded = true, exercises = exercises)
        val byId = exercises.associateBy { it.id }
        val history = all.filter { it.entity.endedAt != null }.map { it.toCore() }
        val sets = all.firstOrNull { it.id == active.id }?.sets.orEmpty()
        val routineItems = routines.firstOrNull { it.id == active.routineId }?.items.orEmpty()
        val blocks = sets.groupBy { it.position }.toSortedMap().map { (position, rows) ->
            val ordered = rows.sortedBy { it.setIndex }
            val exerciseId = ordered.first().exerciseId
            val plan = routineItems.firstOrNull { it.exerciseId == exerciseId }
            val last = Lifting.lastSessionSets(history, exerciseId, active.startedAt, active.id)
            val previous = Lifting.previousFor(ordered.map { it.toCore() }, last)
            var working = 0
            val out = ordered.mapIndexed { i, s ->
                val kind = SetKind.of(s.kind)
                // Normal sets are numbered; warm-up, drop and failure sets show their letter.
                val label = if (kind == SetKind.NORMAL) "${++working}" else kind.short
                val above = ordered.getOrNull(i - 1)
                SetRow(
                    set = s, kind = kind, label = label, previous = previous[i],
                    weightHint = previous[i]?.weight ?: above?.weight?.takeIf { it > 0 },
                    repsHint = previous[i]?.reps ?: above?.reps?.takeIf { it > 0 } ?: plan?.targetReps,
                )
            }
            val exercise = byId[exerciseId]
            val restSeconds = plan?.restSeconds ?: coach?.takeIf { active.coachDay != null }?.let { Coach.restFor(it.minutes) }
                ?: DEFAULT_REST_SECONDS
            ExerciseBlock(
                position, exerciseId, exercise, out, restSeconds,
                perDumbbell = exercise?.equipment == Equipment.DUMBBELL,
            )
        }
        val core = sets.map { it.toCore() }
        WorkoutUi(
            loaded = true, workout = active, blocks = blocks,
            volume = Lifting.volume(core), doneSets = core.count { it.counts }, exercises = exercises,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutUi())

    /** Look only: one set at a time (default) or the set table. Remembered in settings. */
    val focus: StateFlow<Boolean> = settings.liftFocus.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setFocus(on: Boolean) {
        viewModelScope.launch { settings.setLiftFocus(on) }
    }

    private val _change = MutableStateFlow<WeightChange?>(null)
    /** Changes still undoable, by the set whose rating made them. Touched only inside [write]. */
    private val pending = mutableMapOf<Long, WeightChange>()
    /** The last weight the coach changed mid-workout, shown with Undo until dismissed. */
    val change: StateFlow<WeightChange?> = _change.asStateFlow()

    /**
     * How a ticked set felt. Stored as reps left (core Effort). In a coach workout the coach then
     * acts at once (core Progression.afterSet): Easy moves the rest of this lift's sets up to the
     * next weight you own; 3+ reps short moves them down. Undo puts the old weights back. The
     * same answer again clears it.
     */
    fun rate(row: SetRow, block: ExerciseBlock, effort: Effort) {
        val workout = ui.value.workout ?: return
        write {
            val cur = repo.set(row.set.id) ?: return@write
            val again = Effort.of(cur.rir) == effort
            repo.setRir(cur.id, if (again) null else effort.rir)
            // A new answer (or clearing it) takes back what the old answer changed.
            pending.remove(cur.id)?.let { restore(it) }
            if (_change.value?.fromSet == cur.id) _change.value = null
            if (again || !cur.done || workout.coachDay == null) return@write
            val setup = settings.coachSetup.first() ?: return@write
            val exercise = block.exercise ?: return@write
            val lib = LibraryExercise(exercise.id, exercise.name, exercise.muscle, exercise.equipment)
            val rated = cur.toCore().copy(rir = effort.rir)
            val w = Progression.afterSet(rated, Coach.rangeFor(lib), setup, exercise.equipment) ?: return@write
            val open = repo.setsFor(workout.id)
                .filter { it.position == block.position && !it.done && it.kind.let { k -> k == "NORMAL" || k == "FAILURE" } && it.weight != w }
            if (open.isEmpty()) return@write
            repo.setOpenWeights(workout.id, block.position, w)
            val each = if (exercise.equipment == Equipment.DUMBBELL) " each" else ""
            val way = if (w > cur.weight) "Up" else "Down"
            val change = WeightChange(cur.id, w, "$way to ${Lifting.formatWeight(w)} lb$each for the next sets", open.map { it.id to it.weight })
            pending[cur.id] = change
            _change.value = change
        }
    }

    fun undoChange() {
        val c = _change.value ?: return
        _change.value = null
        write { pending.remove(c.fromSet)?.let { restore(it) } }
    }

    /** Put back the old weights, but only on sets still open and still at the coach's weight. */
    private suspend fun restore(c: WeightChange) {
        c.previous.forEach { (id, old) ->
            val s = repo.set(id) ?: return@forEach
            if (!s.done && s.weight == c.weight) repo.setWeight(id, old)
        }
    }

    private val setupNow = settings.coachSetup.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Whether your gear (coach setup) allows a lift. Without a setup, everything does. */
    fun fitsGear(e: LiftExercise): Boolean {
        val setup = setupNow.value ?: return true
        val lib = ExerciseLibrary.all.firstOrNull { it.id == e.id } ?: return true
        return QuickWorkout.fits(lib, setup)
    }
    private val historyNow = repo.coachWorkouts.map { all -> all.sortedByDescending { it.startedAt } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * The warm-up, cardio finisher and cool-down of a workout the coach laid out (a plan day or
     * a generated one), from the lifts in it now. Null for an empty workout or a routine.
     */
    val extras: StateFlow<SessionExtras?> = combine(ui, settings.coachSetup, historyNow) { u, setup, history ->
        val w = u.workout
        if (w?.coachDay == null || setup == null) return@combine null
        val lifts = u.blocks.mapNotNull { b ->
            val e = b.exercise ?: return@mapNotNull null
            val lib = ExerciseLibrary.all.firstOrNull { it.id == e.id } ?: LibraryExercise(e.id, e.name, e.muscle, e.equipment)
            val first = b.rows.firstOrNull { it.kind == SetKind.NORMAL } ?: b.rows.firstOrNull()
            lib to (first?.set?.weight?.takeIf { it > 0 } ?: first?.weightHint)
        }
        val block = Coach.weeks(setup, history, GameClock.today()).firstOrNull()?.block ?: 0
        SessionExtras.of(lifts, setup, w.coachDay, block)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Swap with suggestions (core QuickWorkout.swapOptions): every lift that could stand in for
     * this one with your gear, closest first, with the coach's weight for each.
     */
    fun swapChoices(block: ExerciseBlock): List<SwapChoice> {
        val setup = setupNow.value ?: CoachSetup(start = GameClock.today())
        val inWorkout = ui.value.blocks.map { it.exerciseId }.toSet()
        val sets = block.rows.count { it.kind == SetKind.NORMAL }.coerceAtLeast(1)
        return QuickWorkout.swapOptions(block.exerciseId, setup, exclude = inWorkout).map { o ->
            val plan = QuickWorkout.planLift(o.exercise, QuickWorkout.patternOf(o.exercise.id), sets, setup, historyNow.value)
            SwapChoice(o, targetText(plan))
        }
    }

    /** Whether a lift can still be swapped: none of its sets ticked. */
    fun canSwap(block: ExerciseBlock): Boolean = block.rows.none { it.set.done }

    /**
     * The lift becomes [exerciseId] on its sets, with the coach's weight and reps for it (a
     * custom lift keeps the reps and starts with no weight). [onResult] says what happened.
     */
    fun swapTo(block: ExerciseBlock, exerciseId: Long, name: String, onResult: (String) -> Unit) {
        val workout = ui.value.workout ?: return
        if (!canSwap(block)) {
            onResult("Untick its sets to swap it")
            return
        }
        write {
            val setup = setupNow.value ?: CoachSetup(start = GameClock.today())
            val lib = ExerciseLibrary.all.firstOrNull { it.id == exerciseId }
            val sets = block.rows.count { it.kind == SetKind.NORMAL }.coerceAtLeast(1)
            val target = lib?.let { QuickWorkout.planLift(it, QuickWorkout.patternOf(it.id), sets, setup, historyNow.value).target }
            val reps = target?.reps?.firstOrNull() ?: block.rows.firstOrNull()?.set?.reps ?: 0
            repo.swapOpenSets(workout.id, block.position, exerciseId, target?.weight ?: 0.0, reps)
            onResult("Swapped to $name")
        }
    }

    /** A weight or reps typed into the one-set view. */
    fun typeWeight(row: SetRow, text: String) = write {
        val w = if (text.isBlank()) 0.0 else CoachSetup.parseWeight(text) ?: return@write
        repo.setWeight(row.set.id, w)
    }

    fun typeReps(row: SetRow, text: String) = write {
        text.trim().toIntOrNull()?.takeIf { it in 0..999 }?.let { repo.setReps(row.set.id, it) }
    }

    fun dismissChange() {
        _change.value = null
    }

    /**
     * − / + on the weight: through the weights you own for this kind of lift (coach setup),
     * else 2.5 lb.
     */
    fun stepOwned(row: SetRow, block: ExerciseBlock, up: Boolean) = write {
        val now = repo.set(row.set.id)?.weight ?: return@write
        val from = now.takeIf { it > 0 } ?: row.weightHint ?: 0.0
        val eq = block.exercise?.equipment
        val owned = settings.coachSetup.first()?.let { s -> eq?.let { s.weightsFor(it) } }.orEmpty()
        val next = if (owned.isNotEmpty()) {
            (if (up) owned.firstOrNull { it > from + 1e-9 } else owned.lastOrNull { it < from - 1e-9 }) ?: from
        } else {
            (from + if (up) 2.5 else -2.5).coerceAtLeast(0.0)
        }
        repo.setWeight(row.set.id, next)
    }

    /** Writes happen one at a time, in the order they were made. */
    private val writes = Mutex()
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch { writes.withLock { block() } }
    }

    fun setWeight(id: Long, text: String) = write { repo.setWeight(id, text.toDoubleOrNull() ?: 0.0) }

    fun setReps(id: Long, text: String) = write { repo.setReps(id, text.toIntOrNull() ?: 0) }

    // Steps read the stored value inside the write queue, so quick double taps both count.
    fun stepWeight(row: SetRow, delta: Double) = write {
        val now = repo.set(row.set.id)?.weight ?: return@write
        val from = now.takeIf { it > 0 } ?: row.weightHint ?: 0.0
        repo.setWeight(row.set.id, (from + delta).coerceAtLeast(0.0))
    }

    fun stepReps(row: SetRow, delta: Int) = write {
        val now = repo.set(row.set.id)?.reps ?: return@write
        val from = now.takeIf { it > 0 } ?: row.repsHint ?: 0
        repo.setReps(row.set.id, (from + delta).coerceAtLeast(0))
    }

    /** Copy last time's numbers into the row. */
    fun usePrevious(row: SetRow) {
        val p = row.previous ?: return
        write {
            repo.setWeight(row.set.id, p.weight)
            repo.setReps(row.set.id, p.reps)
        }
    }

    /**
     * Tick or untick a set. Ticking fills empty boxes from the faint hints and starts the rest
     * timer. Returns false when there are no reps to log.
     */
    fun toggleDone(row: SetRow, block: ExerciseBlock): Boolean {
        val s = row.set
        // The stored row is read inside the write queue, so a weight typed a moment ago is kept.
        if (s.done) {
            write {
                val cur = repo.set(s.id) ?: return@write
                repo.setDone(s.id, false, cur.weight, cur.reps)
            }
            return true
        }
        if (s.reps <= 0 && (row.repsHint ?: 0) <= 0) return false
        write {
            val cur = repo.set(s.id) ?: return@write
            val weight = cur.weight.takeIf { it > 0 } ?: row.weightHint ?: 0.0
            val reps = cur.reps.takeIf { it > 0 } ?: row.repsHint ?: 0
            if (reps > 0) repo.setDone(s.id, true, weight, reps)
        }
        // No rest after the last set: nothing is left to rest for.
        if (ui.value.blocks.any { b -> b.rows.any { !it.set.done && it.set.id != s.id } }) {
            rest.start(block.restSeconds, block.exerciseId)
        }
        return true
    }

    fun setKind(row: SetRow, kind: SetKind) = write { repo.setKind(row.set.id, kind) }



    private val _removed = MutableStateFlow<Removed?>(null)
    /** The last set or exercise removed, shown with Undo for a few seconds. */
    val removed: StateFlow<Removed?> = _removed.asStateFlow()

    fun removeSet(row: SetRow) {
        _removed.value = Removed("Set removed", listOf(row.set))
        write { repo.removeSet(row.set.id) }
    }

    fun undoRemove() {
        val r = _removed.value ?: return
        _removed.value = null
        write { repo.putBack(r.sets) }
    }

    fun dismissRemoved() { _removed.value = null }

    fun addSet(block: ExerciseBlock) {
        val id = ui.value.workout?.id ?: return
        write { repo.addSet(id, block.position) }
    }

    fun removeExercise(block: ExerciseBlock) {
        val id = ui.value.workout?.id ?: return
        _removed.value = Removed("${block.exercise?.name ?: "Exercise"} removed", block.rows.map { it.set })
        write { repo.removeExercise(id, block.position) }
    }

    fun addExercise(exerciseId: Long) {
        val id = ui.value.workout?.id ?: return
        write { repo.addExercise(id, exerciseId) }
    }

    fun createExercise(name: String, muscle: MuscleGroup, equipment: Equipment) {
        val id = ui.value.workout?.id ?: return
        write { repo.addExercise(id, repo.addCustomExercise(name, muscle, equipment)) }
    }

    fun setNote(text: String) {
        val id = ui.value.workout?.id ?: return
        write { repo.setNote(id, text.take(500)) }
    }

    fun adjustRest(seconds: Int) = rest.adjust(seconds)
    fun skipRest() = rest.skip()

    fun finish(onFinished: (Long) -> Unit) {
        val id = ui.value.workout?.id ?: return
        rest.skip()
        viewModelScope.launch {
            writes.withLock { repo.finish(id) }
            onFinished(id)
        }
    }

    fun discard(onDone: () -> Unit) {
        val id = ui.value.workout?.id ?: return
        rest.skip()
        viewModelScope.launch {
            writes.withLock { repo.deleteWorkout(id) }
            onDone()
        }
    }
}

/** The workout in progress: the clock, a set table per exercise, and the rest timer. */
@Composable
fun ActiveWorkoutScreen(
    onBack: () -> Unit,
    onFinished: (Long) -> Unit,
    onExercise: (Long) -> Unit,
    vm: ActiveWorkoutViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val timer by vm.restTimer.collectAsStateWithLifecycle()
    val focus by vm.focus.collectAsStateWithLifecycle()
    val change by vm.change.collectAsStateWithLifecycle()
    val removed by vm.removed.collectAsStateWithLifecycle()
    val extras by vm.extras.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Long?>(null) }
    var picking by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    if (!ui.loaded) return
    val workout = ui.workout
    if (workout == null) {
        // Finished or thrown away elsewhere (or never started): nothing to show here.
        LaunchedEffect(Unit) { onBack() }
        return
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader(workout.name, onBack = onBack) {
            Button(onClick = { confirmFinish = true }, modifier = Modifier.height(40.dp)) {
                Text("Finish", fontWeight = FontWeight.Bold)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Bbh.Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (focus) "Show as a list" else "Show one set at a time") },
                        onClick = { menu = false; vm.setFocus(!focus) },
                    )
                    DropdownMenuItem(
                        text = { Text("Discard workout", color = Bbh.Danger) },
                        onClick = { menu = false; confirmDiscard = true },
                    )
                }
            }
        }
        val useFocus = focus && ui.blocks.isNotEmpty()
        // The one-set view keeps the time and count in its drawer handle, to leave room for the set.
        if (!useFocus) Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.screen),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            ElapsedTile(workout.startedAt, Modifier.weight(1f))
            StatTile(volumeText(ui.volume), "Volume", Modifier.weight(1f))
            StatTile("${ui.doneSets}", "Sets done", Modifier.weight(1f))
        }
        if (useFocus) {
            FocusWorkout(
                ui = ui, timer = timer, vm = vm, extras = extras,
                onExercise = onExercise,
                onAddExercise = { picking = true },
                onNoReps = { Toast.makeText(context, "Enter the reps first", Toast.LENGTH_SHORT).show() },
                // Every set is ticked here, so nothing would be left out: no need to ask.
                onFinish = { vm.finish(onFinished) },
                modifier = Modifier.weight(1f),
            )
        } else LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.md, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            if (ui.blocks.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "🏋️",
                        title = "Empty workout",
                        body = "Add your first exercise. Each set is saved the moment you enter it.",
                    )
                }
            }
            extras?.let { x ->
                item(key = "warm-up") { ExtrasCard("Warm-up", x.warmUp.joinToString("\n") { "• $it" }) }
            }
            items(ui.blocks, key = { "block-${it.position}" }) { block ->
                ExerciseBlockCard(
                    block = block,
                    selected = selected,
                    onSelect = { selected = it },
                    onExercise = { onExercise(block.exerciseId) },
                    vm = vm,
                    onNoReps = { Toast.makeText(context, "Enter the reps first", Toast.LENGTH_SHORT).show() },
                )
            }
            extras?.let { x ->
                item(key = "finish") { ExtrasCard("To finish", "Cardio: ${x.cardio}\nCool-down: ${x.stretch}") }
            }
            item {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().height(Space.touch + Space.xs)) {
                    Text("+ Add exercise", fontWeight = FontWeight.SemiBold)
                }
            }
            item {
                var note by remember(workout.id) { mutableStateOf(workout.note) }
                OutlinedTextField(
                    note, { note = it; vm.setNote(it) },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        change?.let { c ->
            LaunchedEffect(c) {
                kotlinx.coroutines.delay(10_000)
                vm.dismissChange()
            }
            Row(
                Modifier.fillMaxWidth().background(Bbh.Surface3).padding(horizontal = Space.screen, vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Coach: ${c.text}", Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text)
                TextButton(onClick = vm::undoChange) { Text("Undo", fontWeight = FontWeight.Bold) }
            }
        }
        removed?.let { r ->
            LaunchedEffect(r) {
                kotlinx.coroutines.delay(8_000)
                vm.dismissRemoved()
            }
            Row(
                Modifier.fillMaxWidth().background(Bbh.Surface3).padding(horizontal = Space.screen, vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(r.text, Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text)
                TextButton(onClick = vm::undoRemove) { Text("Undo", fontWeight = FontWeight.Bold) }
            }
        }
        val t = timer
        // The one-set view shows rest as its own screen.
        if (t != null && !useFocus) RestBar(t, onAdjust = vm::adjustRest, onSkip = vm::skipRest)
    }

    if (picking) {
        ExercisePickerDialog(
            exercises = ui.exercises,
            onPick = { vm.addExercise(it.id); picking = false },
            onCreate = { name, m, eq -> vm.createExercise(name, m, eq); picking = false },
            onDismiss = { picking = false },
            fits = vm::fitsGear,
        )
    }
    if (confirmFinish) {
        val none = ui.doneSets == 0
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(if (none) "No sets checked off" else "Finish workout?") },
            text = {
                Text(
                    if (none) "Nothing to save yet. Tick ✓ on the sets you did, or throw this workout away."
                    else "Sets you didn't tick are left out."
                )
            },
            confirmButton = {
                if (none) {
                    TextButton(onClick = { confirmFinish = false; vm.discard(onBack) }) { Text("Discard", color = Bbh.Danger) }
                } else {
                    TextButton(onClick = { confirmFinish = false; vm.finish(onFinished) }) { Text("Finish") }
                }
            },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep going") } },
            containerColor = Bbh.Surface1,
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this workout?") },
            text = { Text("Every set in it is deleted. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; vm.discard(onBack) }) { Text("Discard", color = Bbh.Danger) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}

/**
 * The pull-up drawer of the one-set view, like Liftoff's: the whole workout as the set table
 * (the list view). Tap an exercise name to jump to its next set.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkoutDrawer(
    ui: WorkoutUi,
    vm: ActiveWorkoutViewModel,
    current: Long?,
    onExercise: (Long) -> Unit,
    onNoReps: () -> Unit,
    onJump: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var selected by remember { mutableStateOf<Long?>(null) }
    val removed by vm.removed.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Bbh.Surface1) {
        // The screen's Undo bar is under this sheet, so the drawer shows its own.
        removed?.let { r ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.screen).clip(RoundedCornerShape(Radius.sm))
                    .background(Bbh.Surface3).padding(start = Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(r.text, Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text)
                TextButton(onClick = vm::undoRemove) { Text("Undo", fontWeight = FontWeight.Bold) }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            item {
                Text("Whole workout", style = BbhType.Title, color = Bbh.Text)
                Text("Tap an exercise name to go to it.", style = BbhType.Caption, color = Bbh.Muted)
            }
            items(ui.blocks, key = { "drawer-${it.position}" }) { block ->
                ExerciseBlockCard(
                    block = block,
                    selected = selected,
                    onSelect = { selected = it },
                    onExercise = {
                        val target = block.rows.firstOrNull { !it.set.done } ?: block.rows.firstOrNull()
                        target?.let { onJump(it.set.id) }
                    },
                    vm = vm,
                    onNoReps = onNoReps,
                    current = current,
                    onHistory = { onExercise(block.exerciseId) },
                )
            }
        }
    }
}

@Composable
private fun ElapsedTile(startedAt: Long, modifier: Modifier) {
    val now = rememberNow()
    StatTile(Lifting.formatDuration(now - startedAt), "Time", modifier, color = Bbh.Primary)
}

@Composable
private fun ExerciseBlockCard(
    block: ExerciseBlock,
    selected: Long?,
    onSelect: (Long) -> Unit,
    onExercise: () -> Unit,
    vm: ActiveWorkoutViewModel,
    onNoReps: () -> Unit,
    current: Long? = null,
    onHistory: () -> Unit = onExercise,
) {
    var menu by remember { mutableStateOf(false) }
    var howTo by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove) {
        val n = block.rows.count { it.set.done }
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove ${block.exercise?.name ?: "this exercise"}?") },
            text = { Text("Its $n ticked ${if (n == 1) "set goes" else "sets go"} too.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; vm.removeExercise(block) }) { Text("Remove", color = Bbh.Danger) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Keep it") } },
            containerColor = Bbh.Surface1,
        )
    }
    if (swapping) SwapFlow(block, vm) { swapping = false }
    if (howTo) HowToSheet(block.exerciseId, block.exercise?.name ?: "Exercise", block.exercise?.equipment) { howTo = false }
    BbhCard(Modifier.fillMaxWidth(), spacing = Space.xs) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            DemoThumb(block.exerciseId, block.exercise?.equipment, onClick = { howTo = true })
            Column(Modifier.weight(1f).clickable(onClick = onExercise).padding(vertical = Space.xs)) {
                Text(block.exercise?.name ?: "Exercise", style = BbhType.Title, color = Bbh.Primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Rest ${Lifting.formatDuration(block.restSeconds * 1000L)}", style = BbhType.Caption, color = Bbh.Muted)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Exercise options", tint = Bbh.Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("How to do it") }, onClick = { menu = false; howTo = true })
                    if (vm.canSwap(block)) DropdownMenuItem(
                        text = { Text("Swap for today") },
                        onClick = { menu = false; swapping = true },
                    )
                    DropdownMenuItem(text = { Text("History and records") }, onClick = { menu = false; onHistory() })
                    DropdownMenuItem(
                        text = { Text("Remove exercise", color = Bbh.Danger) },
                        onClick = {
                            menu = false
                            if (block.rows.any { it.set.done }) confirmRemove = true else vm.removeExercise(block)
                        },
                    )
                }
            }
        }
        // Column heads.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs + Space.xxs)) {
            Head("SET", Modifier.width(40.dp))
            Head("PREVIOUS", Modifier.weight(1f))
            Head(if (block.perDumbbell) "LB EACH" else "LB", Modifier.width(76.dp))
            Head("REPS", Modifier.width(60.dp))
            Head("✓", Modifier.width(48.dp))
        }
        block.rows.forEach { row -> key(row.set.id) {
            if (row.set.id == current) {
                Text("▶ You are here", style = BbhType.Caption, color = Bbh.Primary)
            }
            SetRowView(
                row = row,
                onSelect = { onSelect(row.set.id) },
                onWeight = { vm.setWeight(row.set.id, it) },
                onReps = { vm.setReps(row.set.id, it) },
                onToggle = { if (!vm.toggleDone(row, block)) onNoReps() },
                onKind = { vm.setKind(row, it) },
                onRemove = { vm.removeSet(row) },
                onPrevious = { vm.usePrevious(row); onSelect(row.set.id) },
            )
            if (row.set.done && row.kind.working && (row.set.rir == null || selected == row.set.id)) {
                EffortRow(Effort.of(row.set.rir), onPick = { vm.rate(row, block, it) }, modifier = Modifier.padding(start = 46.dp))
            }
            if (selected == row.set.id) {
                // Quick one-handed entry for the row being worked on.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    // The same steps as the one-set view: the next weight you own.
                    StepButton("− lb", { vm.stepOwned(row, block, up = false) }, Modifier.weight(1f))
                    StepButton("+ lb", { vm.stepOwned(row, block, up = true) }, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    StepButton("−1 rep", { vm.stepReps(row, -1) }, Modifier.weight(1f))
                    StepButton("+1 rep", { vm.stepReps(row, 1) }, Modifier.weight(1f))
                }
            }
        } }
        TextButton(onClick = { vm.addSet(block) }, modifier = Modifier.fillMaxWidth().heightIn(min = Space.touch)) {
            Text("+ Add set")
        }
    }
}

/** How a rating reads on screen: "Just right" rather than "Right", which reads as "correct". */
fun effortLabel(e: Effort): String = if (e == Effort.RIGHT) "Just right" else e.label

/** "How was that?" after a ticked set: Easy, Just right or Hard (core Effort). */
@Composable
fun EffortRow(current: Effort?, onPick: (Effort) -> Unit, modifier: Modifier = Modifier, big: Boolean = false) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        Effort.entries.forEach { e ->
            val on = current == e
            val tint = LiftColors.effort(e)
            Box(
                Modifier.weight(1f).height(if (big) 56.dp else 48.dp).clip(RoundedCornerShape(Radius.sm))
                    .background(if (on) tint else Bbh.Surface3)
                    .clickable(onClickLabel = effortLabel(e)) { onPick(e) },
                contentAlignment = Alignment.Center,
            ) {
                Text(effortLabel(e), fontWeight = FontWeight.Bold, fontSize = if (big) 18.sp else 14.sp,
                    color = if (on) Color.Black else tint)
            }
        }
    }
}

@Composable
private fun Head(text: String, modifier: Modifier) {
    Text(text, modifier, style = BbhType.Caption, color = Bbh.Muted, textAlign = TextAlign.Center, maxLines = 1)
}

@Composable
private fun SetRowView(
    row: SetRow,
    onSelect: () -> Unit,
    onWeight: (String) -> Unit,
    onReps: (String) -> Unit,
    onToggle: () -> Unit,
    onKind: (SetKind) -> Unit,
    onRemove: () -> Unit,
    onPrevious: () -> Unit,
) {
    val s = row.set
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.sm)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (s.done) Bbh.Success.copy(alpha = .08f) else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs + Space.xxs),
    ) {
        Box(Modifier.width(40.dp).height(48.dp).clip(shape).clickable { menu = true }, contentAlignment = Alignment.Center) {
            Text(
                row.label, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                color = when (row.kind) {
                    SetKind.WARMUP -> Bbh.Hazmat
                    SetKind.DROP -> Bbh.Primary
                    SetKind.FAILURE -> Bbh.Danger
                    SetKind.NORMAL -> Bbh.Text
                },
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                SetKind.entries.forEach { k ->
                    DropdownMenuItem(
                        text = { Text((if (k == row.kind) "✓ " else "") + k.label) },
                        onClick = { menu = false; onKind(k) },
                    )
                }
                DropdownMenuItem(text = { Text("Remove set", color = Bbh.Danger) }, onClick = { menu = false; onRemove() })
            }
        }
        Text(
            row.previous?.let { Lifting.describe(it) } ?: "—",
            Modifier.weight(1f).clickable(enabled = row.previous != null, onClick = onPrevious).padding(vertical = Space.sm),
            style = BbhType.BodySmall, color = Bbh.Muted, textAlign = TextAlign.Center, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NumberCell(
            value = if (s.weight > 0) Lifting.formatWeight(s.weight) else "",
            placeholder = row.weightHint?.let { Lifting.formatWeight(it) } ?: "0",
            onValue = onWeight, decimal = true, done = s.done,
            modifier = Modifier.width(76.dp), onFocused = onSelect,
        )
        NumberCell(
            value = if (s.reps > 0) "${s.reps}" else "",
            placeholder = row.repsHint?.toString() ?: "0",
            onValue = onReps, decimal = false, done = s.done,
            modifier = Modifier.width(60.dp), onFocused = onSelect,
        )
        Box(
            Modifier.size(48.dp).clip(shape)
                .background(if (s.done) Bbh.Success else Bbh.Surface3)
                .clickable(onClickLabel = if (s.done) "Untick set" else "Tick set done") { onSelect(); onToggle() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Check, null, tint = if (s.done) Color.Black else Bbh.Muted, modifier = Modifier.size(26.dp))
        }
    }
}

/** The rest countdown along the bottom: time left, a bar, ±15 s and Skip. */
@Composable
private fun RestBar(timer: RestTimer, onAdjust: (Int) -> Unit, onSkip: () -> Unit) {
    val now = rememberNow(200)
    val left = timer.remainingMillis(now)
    Column(
        Modifier.fillMaxWidth().background(Bbh.Surface2).padding(horizontal = Space.screen, vertical = Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Column(Modifier.weight(1f)) {
                Text("REST", style = BbhType.Label, color = Bbh.Primary)
                Text(Lifting.formatDuration(left + 999), style = BbhType.Figure, color = Bbh.Text)
            }
            StepButton("−15", { onAdjust(-15) }, Modifier.width(64.dp))
            StepButton("+15", { onAdjust(15) }, Modifier.width(64.dp))
            Button(onClick = onSkip, modifier = Modifier.height(48.dp)) { Text("Skip") }
        }
        val total = timer.totalMillis.coerceAtLeast(1)
        MeterBar(left.toFloat() / total, color = Bbh.Primary, height = 6.dp)
    }
}

/**
 * Swap a lift in a workout: the suggestion list, and "Pick any exercise" from the whole
 * library. Only before any of its sets is ticked.
 */
@Composable
fun SwapFlow(block: ExerciseBlock, vm: ActiveWorkoutViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    var searching by remember { mutableStateOf(false) }
    val say: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    if (!vm.canSwap(block)) {
        LaunchedEffect(Unit) { say("Untick its sets to swap it"); onDone() }
        return
    }
    if (searching) {
        ExercisePickerDialog(
            exercises = ui.exercises,
            onPick = { vm.swapTo(block, it.id, it.name, say); onDone() },
            onCreate = null,
            onDismiss = onDone,
            fits = vm::fitsGear,
            title = "Swap ${block.exercise?.name ?: "exercise"} for…",
        )
    } else {
        SwapSheet(
            name = block.exercise?.name ?: "exercise",
            choices = remember(block.exerciseId) { vm.swapChoices(block) },
            onPick = { vm.swapTo(block, it.id, it.name, say); onDone() },
            onDismiss = onDone,
            onSearch = { searching = true },
        )
    }
}

/** The warm-up, or the finisher and cool-down, as a card in the list view. */
@Composable
private fun ExtrasCard(title: String, text: String) {
    BbhCard(Modifier.fillMaxWidth(), spacing = Space.xs) {
        Text(title, style = BbhType.Title, color = Bbh.Text)
        Text(text, style = BbhType.Body, color = Bbh.Muted)
    }
}
