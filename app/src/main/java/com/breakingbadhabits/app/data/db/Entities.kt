package com.breakingbadhabits.app.data.db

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
)

/** What you tapped for one habit on one day. One row per (habit, day). */
@Serializable
@Entity(tableName = "checkins", primaryKeys = ["habitId", "date"], indices = [Index("date")])
data class CheckinEntity(
    val habitId: Long,
    val date: String,
    val count: Int,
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
    /** Seen at least once that day with nothing to categorize or approve. */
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
)

/**
 * Minutes one watched app was open on screen on one day (Android usage access), for "Time in an
 * app" quests. Only apps some quest watches are ever written, never a list of all apps. A row
 * means usage was read that day, so 0 is a real "not opened". Never leaves the phone except
 * inside a Lab snapshot or a backup the owner makes. Added in v8.
 */
@Serializable
@Entity(tableName = "app_time_days", primaryKeys = ["date", "packageName"])
data class AppTimeDayEntity(
    val date: String,
    val packageName: String,
    val minutes: Int,
    val checkedAt: Long = 0,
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
