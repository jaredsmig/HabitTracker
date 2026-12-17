package com.breakingbadhabits.app.data.lift

import com.breakingbadhabits.app.util.GameClock
import androidx.room.withTransaction
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.ExerciseEntity
import com.breakingbadhabits.app.data.db.RoutineEntity
import com.breakingbadhabits.app.data.db.RoutineExerciseEntity
import com.breakingbadhabits.app.data.db.WorkoutEntity
import com.breakingbadhabits.app.data.db.WorkoutSetEntity
import com.breakingbadhabits.core.CoachWorkout
import com.breakingbadhabits.core.DayEnd
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.ExerciseLibrary
import com.breakingbadhabits.core.LiftDay
import com.breakingbadhabits.core.LiftSet
import com.breakingbadhabits.core.LiftWorkout
import com.breakingbadhabits.core.Lifting
import com.breakingbadhabits.core.MuscleGroup
import com.breakingbadhabits.core.PlanDay
import com.breakingbadhabits.core.SetKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** An exercise as the screens see it. */
data class LiftExercise(
    val id: Long,
    val name: String,
    val muscle: MuscleGroup,
    val equipment: Equipment,
    val isCustom: Boolean,
) {
    val subtitle: String get() = "${muscle.label} · ${equipment.label}"
}

/** A routine and its exercises, in order. */
data class Routine(val entity: RoutineEntity, val items: List<RoutineExerciseEntity>) {
    val id: Long get() = entity.id
    val name: String get() = entity.name
}

/** A workout with its sets, as stored. */
data class WorkoutRecord(val entity: WorkoutEntity, val sets: List<WorkoutSetEntity>) {
    val id: Long get() = entity.id
    fun toCore(): LiftWorkout = LiftWorkout(entity.id, entity.startedAt, entity.endedAt, entity.routineId, sets.map { it.toCore() })

    /** As the coach reads it: the day it counts for (the day ends at [dayEndHour]) and its plan day. */
    fun toCoach(dayEndHour: Int, zone: ZoneId = ZoneId.systemDefault()): CoachWorkout = CoachWorkout(
        entity.startedAt,
        DayEnd.dateOf(Instant.ofEpochMilli(entity.startedAt), zone, dayEndHour),
        entity.coachDay,
        sets.map { it.toCore() },
    )
}

fun WorkoutSetEntity.toCore() = LiftSet(exerciseId, weight, reps, SetKind.of(kind), done, setIndex, position, rir)

fun ExerciseEntity.toExercise() =
    LiftExercise(id, name, MuscleGroup.of(muscleGroup), Equipment.of(equipment), isCustom)

/** Rest between sets when a routine doesn't say. */
const val DEFAULT_REST_SECONDS = 90

/**
 * Everything the Lift tab reads and writes. A workout in progress is saved as you go: every
 * tap writes its row, so closing the app or a restart loses nothing.
 */
@Singleton
class LiftRepository @Inject constructor(private val db: BbhDatabase) {
    private val dao get() = db.lift()

    /**
     * Write the built-in exercises (core ExerciseLibrary) by id. Cheap, and safe to repeat, so
     * it simply runs whenever a Lift screen opens: a new build's additions arrive, and a backup
     * or Lab copy without them gets them back.
     */
    suspend fun ensureLibrary() {
        dao.upsertExercises(
            ExerciseLibrary.all.map {
                ExerciseEntity(it.id, it.name, it.muscle.name, it.equipment.name, isCustom = false)
            }
        )
    }

    val exercises: Flow<List<LiftExercise>> = dao.observeExercises().map { rows -> rows.map { it.toExercise() } }

    suspend fun addCustomExercise(name: String, muscle: MuscleGroup, equipment: Equipment): Long {
        val id = maxOf(dao.maxExerciseId() + 1, ExerciseLibrary.CUSTOM_BASE)
        dao.upsertExercises(listOf(ExerciseEntity(id, name.trim(), muscle.name, equipment.name, isCustom = true)))
        return id
    }

    // ---- routines

    val routines: Flow<List<Routine>> = combine(dao.observeRoutines(), dao.observeRoutineExercises()) { rs, items ->
        val byRoutine = items.groupBy { it.routineId }
        rs.map { Routine(it, byRoutine[it.id].orEmpty().sortedBy { item -> item.position }) }
    }

    suspend fun routine(id: Long): Routine? {
        val r = dao.routine(id) ?: return null
        return Routine(r, dao.routineExercises(id))
    }

    /** Save a routine and its exercises in order (positions are rewritten 0, 1, 2…). */
    suspend fun saveRoutine(id: Long, name: String, items: List<RoutineExerciseEntity>): Long = db.withTransaction {
        val routineId = if (id == 0L) {
            dao.insertRoutine(RoutineEntity(name = name.trim(), sortOrder = dao.maxRoutineOrder() + 1))
        } else {
            val old = dao.routine(id)
            if (old != null) dao.updateRoutine(old.copy(name = name.trim()))
            id
        }
        dao.deleteRoutineExercises(routineId)
        dao.upsertRoutineExercises(items.mapIndexed { i, it -> it.copy(routineId = routineId, position = i) })
        routineId
    }

    /** Past workouts keep their sets; they just no longer point at a routine that exists. */
    suspend fun deleteRoutine(id: Long) = db.withTransaction {
        dao.deleteRoutineExercises(id)
        dao.deleteRoutine(id)
    }

    // ---- workouts

    /** Every workout with its sets, newest first. The active one is included (endedAt null). */
    val workouts: Flow<List<WorkoutRecord>> = combine(dao.observeWorkouts(), dao.observeSets()) { ws, sets ->
        val byWorkout = sets.groupBy { it.workoutId }
        ws.map { WorkoutRecord(it, byWorkout[it.id].orEmpty()) }
    }

    val active: Flow<WorkoutEntity?> = dao.observeActive()

    /** Finished workouts as the coach reads them (core Coach.weeks). */
    val coachWorkouts: Flow<List<CoachWorkout>> = combine(workouts, GameClock.hour) { all, hour ->
        all.filter { it.entity.endedAt != null && it.sets.any { s -> s.done } }.map { it.toCoach(hour) }
    }

    /**
     * The per-day facts a "Workout logged" quest reads: finished workouts with a checked set, by
     * the day they started. Only changes when those do, so typing a weight doesn't replay the game.
     */
    val liftDays: Flow<Map<LocalDate, LiftDay>> = combine(workouts, GameClock.hour) { all, hour ->
        Lifting.days(all.map { it.toCore() }, ZoneId.systemDefault(), hour)
    }
        .distinctUntilChanged()

    /**
     * Start a workout, empty or from a routine (its exercises and target number of sets, ready to
     * fill in). If one is already going, that one is returned instead: only one at a time.
     */
    suspend fun startWorkout(routineId: Long?, now: Long = System.currentTimeMillis()): Long = db.withTransaction {
        dao.active()?.let { return@withTransaction it.id }
        val routine = routineId?.let { routine(it) }
        val id = dao.insertWorkout(
            WorkoutEntity(name = routine?.name ?: "Workout", startedAt = now, routineId = routine?.id)
        )
        val sets = routine?.items.orEmpty().flatMapIndexed { position, item ->
            (0 until item.targetSets.coerceAtLeast(1)).map { i ->
                WorkoutSetEntity(workoutId = id, exerciseId = item.exerciseId, position = position, setIndex = i)
            }
        }
        if (sets.isNotEmpty()) dao.insertSets(sets)
        id
    }

    /**
     * Start a coach plan day: its lifts in order, each set filled in with the coach's weight and
     * reps (change them to what you actually did before ticking). Like [startWorkout], an
     * active workout wins.
     */
    suspend fun startCoachWorkout(
        day: PlanDay, weekNumber: Int, now: Long = System.currentTimeMillis(),
        name: String = "Coach · Week $weekNumber · Day ${day.letter}",
    ): Long = db.withTransaction {
        dao.active()?.let { return@withTransaction it.id }
        val id = dao.insertWorkout(WorkoutEntity(name = name, startedAt = now, coachDay = day.letter))
        val sets = day.all.flatMapIndexed { position, lift ->
            lift.target.reps.mapIndexed { i, reps ->
                WorkoutSetEntity(
                    workoutId = id, exerciseId = lift.exercise.id, position = position, setIndex = i,
                    weight = lift.target.weight ?: 0.0, reps = reps,
                )
            }
        }
        if (sets.isNotEmpty()) dao.insertSets(sets)
        id
    }

    /** Swap for similar: the lift at [position] becomes [exerciseId] on the sets not ticked yet. */
    suspend fun swapOpenSets(workoutId: Long, position: Int, exerciseId: Long, weight: Double, reps: Int) =
        dao.swapOpenSets(workoutId, position, exerciseId, weight.coerceIn(0.0, 9999.0), reps.coerceIn(0, 999))

    suspend fun setRir(setId: Long, rir: Int?) = dao.setRir(setId, rir?.coerceIn(0, 4))

    /** The coach's in-workout change: [weight] for the sets of the lift at [position] not ticked yet. */
    suspend fun setOpenWeights(workoutId: Long, position: Int, weight: Double) =
        dao.setOpenWeights(workoutId, position, weight.coerceIn(0.0, 9999.0))

    suspend fun set(id: Long): WorkoutSetEntity? = dao.set(id)

    suspend fun setsFor(workoutId: Long): List<WorkoutSetEntity> = dao.setsFor(workoutId)

    suspend fun setNote(workoutId: Long, note: String) = dao.setNote(workoutId, note)

    suspend fun setWeight(setId: Long, weight: Double) = dao.setWeight(setId, weight.coerceIn(0.0, 9999.0))

    suspend fun setReps(setId: Long, reps: Int) = dao.setReps(setId, reps.coerceIn(0, 9999))

    suspend fun setKind(setId: Long, kind: SetKind) = dao.setKind(setId, kind.name)

    suspend fun setDone(setId: Long, done: Boolean, weight: Double, reps: Int) = dao.setDone(setId, done, weight, reps)

    /** A new empty set at the end of the exercise at [position], of the same kind as the last normal one. */
    suspend fun addSet(workoutId: Long, position: Int) {
        val sets = dao.setsFor(workoutId).filter { it.position == position }
        val last = sets.maxByOrNull { it.setIndex } ?: return
        dao.insertSet(
            WorkoutSetEntity(
                workoutId = workoutId, exerciseId = last.exerciseId, position = position,
                setIndex = last.setIndex + 1,
                kind = if (last.kind == SetKind.WARMUP.name) SetKind.NORMAL.name else last.kind,
            )
        )
    }

    /** Add an exercise at the end of the workout, with one empty set. */
    suspend fun addExercise(workoutId: Long, exerciseId: Long) {
        val next = (dao.setsFor(workoutId).maxOfOrNull { it.position } ?: -1) + 1
        dao.insertSet(WorkoutSetEntity(workoutId = workoutId, exerciseId = exerciseId, position = next, setIndex = 0))
    }

    suspend fun removeSet(id: Long) = dao.deleteSet(id)

    suspend fun removeExercise(workoutId: Long, position: Int) = dao.deleteExerciseSets(workoutId, position)

    /** Undo of a remove: the same rows back, with their ids. */
    suspend fun putBack(sets: List<WorkoutSetEntity>) = dao.insertSets(sets)

    /** Finish: sets never checked off are dropped, and the clock stops. */
    suspend fun finish(workoutId: Long, now: Long = System.currentTimeMillis()) = db.withTransaction {
        val w = dao.workout(workoutId) ?: return@withTransaction
        dao.deleteUndoneSets(workoutId)
        dao.updateWorkout(w.copy(endedAt = now))
    }

    /** Throw a workout away (in progress or finished) with all its sets. */
    suspend fun deleteWorkout(workoutId: Long) = db.withTransaction {
        dao.deleteSetsFor(workoutId)
        dao.deleteWorkout(workoutId)
    }

    /** Rest for an exercise: what the workout's routine says for it, else [DEFAULT_REST_SECONDS]. */
    suspend fun restSeconds(routineId: Long?, exerciseId: Long): Int {
        if (routineId == null) return DEFAULT_REST_SECONDS
        return dao.routineExercises(routineId).firstOrNull { it.exerciseId == exerciseId }?.restSeconds
            ?: DEFAULT_REST_SECONDS
    }
}
