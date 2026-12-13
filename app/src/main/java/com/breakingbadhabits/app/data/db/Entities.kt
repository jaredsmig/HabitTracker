package com.breakingbadhabits.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Schedule and auto rule are stored as short codes (see core HabitCodec) rather than columns per
 * variant, so adding a new kind of rule never needs a migration.
 *
 * These are also @Serializable because they ARE the snapshot BBH Lab loads — see
 * data/snapshot. Renaming a field breaks Lab's view of older production builds, so don't.
 */
@Serializable
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    val schedule: String,
    val target: Int,
    val stat: String,
    val autoRule: String,
    /** ISO date. */
    val createdOn: String,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val link: String? = null,
    /** Added in v14: ISO date a one-off is due by; null = no due date. */
    val dueOn: String? = null,
)

/** What you tapped for one habit on one day. One row per (habit, day). */
@Serializable
@Entity(tableName = "checkins", primaryKeys = ["habitId", "date"], indices = [Index("date")])
data class CheckinEntity(
    val habitId: Long,
    val date: String,
    val count: Int,
    /**
     * Added in v8: the local time of day of the last tap, in minutes after midnight (the tap
     * that reached the target, when it did). Only for the usual-time order on Today and "usually
     * around …"; the game never reads it. Null on older rows and when a past day was edited.
     */
    val doneAtMinute: Int? = null,
)

/** One day of Health Connect data, summed up at sync time. */
@Serializable
@Entity(tableName = "health_days")
data class HealthDayEntity(
    @PrimaryKey val date: String,
    val steps: Long? = null,
    val caloriesIn: Double? = null,
    val mealsLogged: Int = 0,
    val weightLb: Double? = null,
    /** Comma-separated ExerciseKind names. */
    val exercises: String = "",
    val exerciseMinutes: Long = 0,
    val syncedAt: Long = 0,
    /** Added in v3. */
    val activeCalories: Double? = null,
    /**
     * Added in v9: which vitamin quests matched that day and when (core Supplements.encode):
     * rule keys and minutes only, never food names or amounts. Null: no nutrition entries.
     */
    val supplements: String? = null,
)

/** A skip or snooze of one habit on one day (core: DayMark). One row per (habit, day). */
@Serializable
@Entity(tableName = "day_marks", primaryKeys = ["habitId", "date"])
data class DayMarkEntity(
    val habitId: Long,
    val date: String,
    /** "SKIP" or "SNOOZE". */
    val kind: String,
)

/**
 * What YNAB looked like on one day (core: BudgetCheck, folded per day). Kept apart from
 * health_days so a Health Connect sync and a YNAB check can never overwrite each other.
 */
@Serializable
@Entity(tableName = "budget_days")
data class BudgetDayEntity(
    @PrimaryKey val date: String,
    /** Whether the day counts as clean (core CleanDay): done, unless new work reopened it. */
    val clean: Boolean,
    /** Best (smallest) days-since-reconcile seen that day; null if there were no accounts. */
    val reconcileAgeDays: Int? = null,
    /** As of the last check that day, for display. */
    val uncategorized: Int = 0,
    val unapproved: Int = 0,
    val checkedAt: Long = 0,
    /**
     * Each budget account's last reconcile date, by account id (see core
     * BudgetCheck.encodeReconciled). Ids only, never names or balances. Null on older rows.
     */
    val reconciled: String? = null,
    /** True once new work unchecked a clean day; it can only happen once a day (core CleanDay). */
    @ColumnInfo(defaultValue = "0") val reopened: Boolean = false,
    /**
     * Whether any check that day found something to do (core CleanDay.hadWork). A clean day
     * without it never needed "categorize & cover". True on rows from before it was kept, so
     * those days score as they did.
     */
    @ColumnInfo(defaultValue = "1") val hadWork: Boolean = true,
)

/**
 * A calorie limit typed for one day on Today (press and hold the calorie ring), usually what
 * Cronometer gave after the morning weigh-in. One row per date; tomorrow simply has none.
 */
@Serializable
@Entity(tableName = "day_limits")
data class DayLimitEntity(
    @PrimaryKey val date: String,
    val calories: Int,
)

/**
 * A weight typed in by hand for one day the scale wasn't there (the weigh-in quest's "No scale?
 * Type your weight"; core TypedWeight). Kept apart from health_days so a Health Connect sync
 * never replaces it. Must match MIGRATION_14_15 exactly.
 */
@Serializable
@Entity(tableName = "typed_weights")
data class TypedWeightEntity(
    @PrimaryKey val date: String,
    val weightLb: Double,
)

/**
 * A goal with a deadline (core: Milestone). Only the goal itself is stored: checkpoints and
 * payouts are worked out again from history every time, never saved.
 */
@Serializable
@Entity(tableName = "milestones")
data class MilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    /** MilestoneMeasure name. */
    val measure: String,
    val unit: String,
    val startValue: Double,
    val targetValue: Double,
    /** ISO dates. */
    val startDate: String,
    val dueDate: String,
    /** For the quest measures: which quest. */
    val habitId: Long? = null,
    /** The reward for reaching it, fixed when the milestone is made. */
    val rewardXp: Long,
    /** Set when this continues a milestone whose date passed. */
    val extendedFrom: Long? = null,
)

/** A number entered by hand for a milestone on a day. One row per (milestone, day). */
@Serializable
@Entity(tableName = "milestone_entries", primaryKeys = ["milestoneId", "date"])
data class MilestoneEntryEntity(
    val milestoneId: Long,
    val date: String,
    val value: Double,
)
