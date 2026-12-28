package com.breakingbadhabits.app.data.snapshot

import com.breakingbadhabits.app.data.db.BudgetDayEntity
import com.breakingbadhabits.app.data.db.CheckinEntity
import com.breakingbadhabits.app.data.db.DayLimitEntity
import com.breakingbadhabits.app.data.db.TypedWeightEntity
import com.breakingbadhabits.app.data.db.DayMarkEntity
import com.breakingbadhabits.app.data.db.HabitEntity
import com.breakingbadhabits.app.data.db.HealthDayEntity
import com.breakingbadhabits.app.data.db.MilestoneEntity
import com.breakingbadhabits.app.data.db.MilestoneEntryEntity
import com.breakingbadhabits.app.data.db.ExerciseEntity
import com.breakingbadhabits.app.data.db.RoutineEntity
import com.breakingbadhabits.app.data.db.RoutineExerciseEntity
import com.breakingbadhabits.app.data.db.WorkoutEntity
import com.breakingbadhabits.app.data.db.WorkoutSetEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * All of your progress, as one JSON document. The real app hands this to BBH Lab at launch so a
 * test build starts from where you actually are; Lab loads it into memory and never writes back.
 */
@Serializable
data class Snapshot(
    val version: Int = 1,
    val trackingSince: String? = null,
    val habits: List<HabitEntity> = emptyList(),
    val checkins: List<CheckinEntity> = emptyList(),
    val healthDays: List<HealthDayEntity> = emptyList(),
    /** Added in v2; older snapshots simply have none. */
    val marks: List<DayMarkEntity> = emptyList(),
    /** Added in v4. Per-day results only: the YNAB token itself is never in a snapshot. */
    val budgetDays: List<BudgetDayEntity> = emptyList(),
    /** Pause days as ISO dates, and the penalty style's name. Both live in settings, not Room. */
    val pausedDays: List<String> = emptyList(),
    val penaltyStyle: String? = null,
    /**
     * The difficulty tier's name (core Difficulty). Older snapshots have none; then their
     * [penaltyStyle] is mapped (CLASSIC → The One Who Knocks, FORGIVING → The Cook).
     */
    val difficulty: String? = null,
    /** Added with database v5; older snapshots simply have none. */
    val milestones: List<MilestoneEntity> = emptyList(),
    val milestoneEntries: List<MilestoneEntryEntity> = emptyList(),
    /**
     * The daily targets in their settings form (core: Target.encode), so a smart goal's start
     * date and baseline travel with the history they judge. Older snapshots have none, and then
     * whatever targets are set here stay.
     */
    val targets: String? = null,
    /** The Lift tab, added with database v7; older snapshots simply have none. */
    val exercises: List<ExerciseEntity> = emptyList(),
    val routines: List<RoutineEntity> = emptyList(),
    val routineExercises: List<RoutineExerciseEntity> = emptyList(),
    val workouts: List<WorkoutEntity> = emptyList(),
    val workoutSets: List<WorkoutSetEntity> = emptyList(),
    /**
     * Whether Today keeps the order you dragged (the habits' sortOrder) instead of the
     * usual-time order. Added with database v8, like each check-in's doneAtMinute (a field of
     * [checkins] with a default, so older snapshots load with no times). Null: leave as is.
     */
    val manualOrder: Boolean? = null,
    /*
     * Database v9 added HealthDayEntity.supplements (vitamin quest matches: rule keys and times,
     * no food names). It rides inside [healthDays] with a null default, so older snapshots load.
     */
    /** Calorie limits typed for a day, added with database v11; older snapshots have none. */
    val dayLimits: List<DayLimitEntity> = emptyList(),
    /** Weights typed for a day without the scale, added with database v15; older snapshots have none. */
    val typedWeights: List<TypedWeightEntity> = emptyList(),
    /**
     * True once [milestones] carry rewards on the current rule (database v12). Older snapshots
     * and backups have false, and their rewards are resized once as they load.
     */
    val rewardsResized: Boolean = false,
    /**
     * The hour the day ends (core DayEnd), which decides which day a tap or a meal counts for.
     * Older snapshots have none: then whatever is set here stays.
     */
    val dayEndHour: Int? = null,
    /**
     * The Lift coach's setup (core CoachSetup.encode): gear, days a week, session length, lifts
     * swapped out. Database v16 also added WorkoutSetEntity.rir and WorkoutEntity.coachDay, which
     * ride in [workoutSets] and [workouts] with null defaults. Older snapshots have none: then
     * whatever is set here stays.
     */
    val coach: String? = null,
    /**
     * What the app worked out from all of the above (core Standing): XP, level, heat, shields,
     * streaks, milestones, and each day's score step by step. Only the export file has it, so the
     * file explains the standing on its own. Never read back: import ignores it and replays the
     * history, and BBH Lab's copy leaves it out.
     */
    val computed: JsonElement? = null,
)
