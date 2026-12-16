package com.breakingbadhabits.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/*
 * The Lift tab's tables (database v7). Only what was lifted is stored; volume, records and PRs
 * are worked out again from the sets every time (core: Lifting). Like the other entities these
 * are @Serializable because they ride in the Snapshot that backups and BBH Lab use, so don't
 * rename fields. Each must match MIGRATION_6_7 exactly: Room checks it.
 */

/**
 * One exercise. The built-in library (core: ExerciseLibrary) is written here by id whenever the
 * Lift tab opens; custom ones get ids from ExerciseLibrary.CUSTOM_BASE up.
 */
@Serializable
@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey val id: Long,
    val name: String,
    /** core MuscleGroup name. */
    val muscleGroup: String,
    /** core Equipment name. */
    val equipment: String,
    val isCustom: Boolean = false,
)

@Serializable
@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0,
)

/** One exercise in a routine, at [position] (0 first), with what to aim for. */
@Serializable
@Entity(tableName = "routine_exercises", primaryKeys = ["routineId", "position"])
data class RoutineExerciseEntity(
    val routineId: Long,
    val position: Int,
    val exerciseId: Long,
    val targetSets: Int = 3,
    val targetReps: Int = 10,
    val restSeconds: Int = 90,
)

/** A workout. [endedAt] is null while it's still going: that is the active workout. Epoch millis. */
@Serializable
@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The routine's name when it was started, or "Workout"; kept so history reads right after a rename. */
    val name: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val routineId: Long? = null,
    val note: String = "",
    /** The coach's plan day ("A".."E") this workout was started from, or null (database v16). */
    val coachDay: String? = null,
)

/**
 * One set. [position] is where its exercise sits in the workout; [setIndex] orders the sets
 * within it. [weight] is pounds; 0 with [done] false means "not entered yet".
 */
@Serializable
@Entity(tableName = "workout_sets", indices = [Index("workoutId"), Index("exerciseId")])
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val position: Int,
    val setIndex: Int,
    val weight: Double = 0.0,
    val reps: Int = 0,
    /** core SetKind name. */
    val kind: String = "NORMAL",
    val done: Boolean = false,
    /** Reps in reserve as logged, 0 to 4 (4 = "4 or more"), or null if not given (database v16). */
    val rir: Int? = null,
)

@Dao
interface LiftDao {
    // ---- exercises
    @Query("SELECT * FROM exercises ORDER BY name COLLATE NOCASE")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises")
    suspend fun allExercises(): List<ExerciseEntity>

    @Query("SELECT COALESCE(MAX(id), 0) FROM exercises")
    suspend fun maxExerciseId(): Long

    @Upsert
    suspend fun upsertExercises(rows: List<ExerciseEntity>)

    @Query("DELETE FROM exercises")
    suspend fun deleteAllExercises()

    // ---- routines
    @Query("SELECT * FROM routines ORDER BY sortOrder, id")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines")
    suspend fun allRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun routine(id: Long): RoutineEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM routines")
    suspend fun maxRoutineOrder(): Int

    @Insert
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutines(routines: List<RoutineEntity>)

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun deleteRoutine(id: Long)

    @Query("DELETE FROM routines")
    suspend fun deleteAllRoutines()

    @Query("SELECT * FROM routine_exercises ORDER BY routineId, position")
    fun observeRoutineExercises(): Flow<List<RoutineExerciseEntity>>

    @Query("SELECT * FROM routine_exercises")
    suspend fun allRoutineExercises(): List<RoutineExerciseEntity>

    @Query("SELECT * FROM routine_exercises WHERE routineId = :routineId ORDER BY position")
    suspend fun routineExercises(routineId: Long): List<RoutineExerciseEntity>

    @Upsert
    suspend fun upsertRoutineExercises(rows: List<RoutineExerciseEntity>)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun deleteRoutineExercises(routineId: Long)

    @Query("DELETE FROM routine_exercises")
    suspend fun deleteAllRoutineExercises()

    // ---- workouts
    @Query("SELECT * FROM workouts ORDER BY startedAt DESC")
    fun observeWorkouts(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts")
    suspend fun allWorkouts(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun workout(id: Long): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActive(): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workouts WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun active(): WorkoutEntity?

    @Insert
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkouts(workouts: List<WorkoutEntity>)

    @Update
    suspend fun updateWorkout(workout: WorkoutEntity)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: Long)

    @Query("DELETE FROM workouts")
    suspend fun deleteAllWorkouts()

    // ---- sets
    @Query("SELECT * FROM workout_sets ORDER BY workoutId, position, setIndex")
    fun observeSets(): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets")
    suspend fun allSets(): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE workoutId = :workoutId ORDER BY position, setIndex")
    suspend fun setsFor(workoutId: Long): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE id = :id")
    suspend fun set(id: Long): WorkoutSetEntity?

    @Insert
    suspend fun insertSet(set: WorkoutSetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Update
    suspend fun updateSet(set: WorkoutSetEntity)

    // One column at a time, so a weight typed and a box ticked at once can't undo each other.
    @Query("UPDATE workout_sets SET weight = :weight WHERE id = :id")
    suspend fun setWeight(id: Long, weight: Double)

    @Query("UPDATE workout_sets SET reps = :reps WHERE id = :id")
    suspend fun setReps(id: Long, reps: Int)

    @Query("UPDATE workout_sets SET kind = :kind WHERE id = :id")
    suspend fun setKind(id: Long, kind: String)

    @Query("UPDATE workout_sets SET done = :done, weight = :weight, reps = :reps WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean, weight: Double, reps: Int)

    @Query("UPDATE workout_sets SET rir = :rir WHERE id = :id")
    suspend fun setRir(id: Long, rir: Int?)

    /** The coach's in-workout change: a new weight for the sets of one lift not ticked yet. */
    @Query("UPDATE workout_sets SET weight = :weight WHERE workoutId = :workoutId AND position = :position AND done = 0 AND kind IN ('NORMAL', 'FAILURE')")
    suspend fun setOpenWeights(workoutId: Long, position: Int, weight: Double)

    @Query("UPDATE workout_sets SET exerciseId = :exerciseId, weight = :weight, reps = :reps, rir = NULL WHERE workoutId = :workoutId AND position = :position AND done = 0")
    suspend fun swapOpenSets(workoutId: Long, position: Int, exerciseId: Long, weight: Double, reps: Int)

    @Query("UPDATE workouts SET note = :note WHERE id = :id")
    suspend fun setNote(id: Long, note: String)

    @Query("DELETE FROM workout_sets WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query("DELETE FROM workout_sets WHERE workoutId = :workoutId AND position = :position")
    suspend fun deleteExerciseSets(workoutId: Long, position: Int)

    @Query("DELETE FROM workout_sets WHERE workoutId = :workoutId AND done = 0")
    suspend fun deleteUndoneSets(workoutId: Long)

    @Query("DELETE FROM workout_sets WHERE workoutId = :workoutId")
    suspend fun deleteSetsFor(workoutId: Long)

    @Query("DELETE FROM workout_sets")
    suspend fun deleteAllSets()
}
