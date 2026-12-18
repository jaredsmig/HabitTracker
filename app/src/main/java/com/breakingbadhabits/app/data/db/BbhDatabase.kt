package com.breakingbadhabits.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.breakingbadhabits.core.Milestones
import java.time.LocalDate

@Database(
    entities = [
        HabitEntity::class, CheckinEntity::class, HealthDayEntity::class, DayMarkEntity::class,
        BudgetDayEntity::class, MilestoneEntity::class, MilestoneEntryEntity::class,
        // v11: a calorie limit typed for a day.
        DayLimitEntity::class,
        // v15: a weight typed for a day without the scale.
        TypedWeightEntity::class,
        // v7: the Lift tab.
        ExerciseEntity::class, RoutineEntity::class, RoutineExerciseEntity::class,
        WorkoutEntity::class, WorkoutSetEntity::class,
    ],
    version = 16,
    exportSchema = false,
)
abstract class BbhDatabase : RoomDatabase() {
    abstract fun habits(): HabitDao
    abstract fun checkins(): CheckinDao
    abstract fun healthDays(): HealthDayDao
    abstract fun dayMarks(): DayMarkDao
    abstract fun budgetDays(): BudgetDayDao
    abstract fun dayLimits(): DayLimitDao
    abstract fun typedWeights(): TypedWeightDao
    abstract fun milestones(): MilestoneDao
    abstract fun milestoneEntries(): MilestoneEntryDao
    abstract fun lift(): LiftDao

    companion object {
        /** v2: skips and snoozes. Must match DayMarkEntity exactly — Room validates it. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `day_marks` (`habitId` INTEGER NOT NULL, " +
                        "`date` TEXT NOT NULL, `kind` TEXT NOT NULL, PRIMARY KEY(`habitId`, `date`))"
                )
            }
        }

        /** v3: activity calories on a health day, for the "Activity burn" target. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `health_days` ADD COLUMN `activeCalories` REAL")
            }
        }

        /** v4: per-day YNAB facts. Must match BudgetDayEntity exactly — Room validates it. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `budget_days` (`date` TEXT NOT NULL, `clean` INTEGER NOT NULL, " +
                        "`reconcileAgeDays` INTEGER, `uncategorized` INTEGER NOT NULL, " +
                        "`unapproved` INTEGER NOT NULL, `checkedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))"
                )
            }
        }

        /**
         * v5: milestones and their hand-entered values. Must match MilestoneEntity and
         * MilestoneEntryEntity exactly — Room validates it.
         */
        /** v6: per-account reconcile dates on a budget day. Matches BudgetDayEntity.reconciled. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `budget_days` ADD COLUMN `reconciled` TEXT")
            }
        }

        /**
         * v7: the Lift tab's exercises, routines, workouts and sets. Must match the entities in
         * LiftEntities.kt exactly — Room validates it. The built-in exercises are not inserted
         * here: the app writes them from code (core ExerciseLibrary).
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exercises` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                        "`muscleGroup` TEXT NOT NULL, `equipment` TEXT NOT NULL, `isCustom` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `routines` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `routine_exercises` (`routineId` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, `exerciseId` INTEGER NOT NULL, `targetSets` INTEGER NOT NULL, " +
                        "`targetReps` INTEGER NOT NULL, `restSeconds` INTEGER NOT NULL, PRIMARY KEY(`routineId`, `position`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `workouts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `routineId` INTEGER, " +
                        "`note` TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `workout_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`workoutId` INTEGER NOT NULL, `exerciseId` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                        "`setIndex` INTEGER NOT NULL, `weight` REAL NOT NULL, `reps` INTEGER NOT NULL, " +
                        "`kind` TEXT NOT NULL, `done` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_workoutId` ON `workout_sets` (`workoutId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_exerciseId` ON `workout_sets` (`exerciseId`)")
            }
        }

        /** v8: the time of day a check-in was made. Matches CheckinEntity.doneAtMinute. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `checkins` ADD COLUMN `doneAtMinute` INTEGER")
            }
        }

        /** v9: vitamin quest matches on a health day. Matches HealthDayEntity.supplements. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `health_days` ADD COLUMN `supplements` TEXT")
            }
        }

        /** v10: a clean budget day can be unchecked once. Matches BudgetDayEntity.reopened. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `budget_days` ADD COLUMN `reopened` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v11: a calorie limit typed for a day. Must match DayLimitEntity exactly. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `day_limits` (`date` TEXT NOT NULL, " +
                        "`calories` INTEGER NOT NULL, PRIMARY KEY(`date`))"
                )
            }
        }

        /**
         * v12: milestone rewards resized (a small boost, see core Milestones.payoutFor). No schema
         * change: each saved reward is rewritten once with core Milestones.resized.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val rows = mutableListOf<Pair<Long, Long>>()
                db.query("SELECT `id`, `rewardXp`, `startDate`, `dueDate`, `extendedFrom` FROM `milestones`").use { c ->
                    while (c.moveToNext()) {
                        val start = runCatching { LocalDate.parse(c.getString(2)) }.getOrNull() ?: continue
                        val due = runCatching { LocalDate.parse(c.getString(3)) }.getOrNull() ?: continue
                        rows += c.getLong(0) to Milestones.resized(c.getLong(1), start, due, extended = !c.isNull(4))
                    }
                }
                rows.forEach { (id, reward) ->
                    db.execSQL("UPDATE `milestones` SET `rewardXp` = ? WHERE `id` = ?", arrayOf<Any>(reward, id))
                }
            }
        }

        /** v13: whether a budget day ever had work. Matches BudgetDayEntity.hadWork. */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `budget_days` ADD COLUMN `hadWork` INTEGER NOT NULL DEFAULT 1")
            }
        }

        /** v14: a one-off's due date (core Habit.dueOn). Nullable, so it matches HabitEntity.dueOn. */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `dueOn` TEXT")
            }
        }

        /** v15: a weight typed for a day without the scale. Must match TypedWeightEntity exactly. */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `typed_weights` (`date` TEXT NOT NULL, " +
                        "`weightLb` REAL NOT NULL, PRIMARY KEY(`date`))"
                )
            }
        }

        /**
         * v16: the Lift coach. A set's reps in reserve and the plan day a workout came from.
         * Both nullable, matching WorkoutSetEntity.rir and WorkoutEntity.coachDay.
         */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_sets` ADD COLUMN `rir` INTEGER")
                db.execSQL("ALTER TABLE `workouts` ADD COLUMN `coachDay` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `emoji` TEXT NOT NULL, `measure` TEXT NOT NULL, " +
                        "`unit` TEXT NOT NULL, `startValue` REAL NOT NULL, `targetValue` REAL NOT NULL, " +
                        "`startDate` TEXT NOT NULL, `dueDate` TEXT NOT NULL, `habitId` INTEGER, " +
                        "`rewardXp` INTEGER NOT NULL, `extendedFrom` INTEGER)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `milestone_entries` (`milestoneId` INTEGER NOT NULL, " +
                        "`date` TEXT NOT NULL, `value` REAL NOT NULL, PRIMARY KEY(`milestoneId`, `date`))"
                )
            }
        }
    }
}
