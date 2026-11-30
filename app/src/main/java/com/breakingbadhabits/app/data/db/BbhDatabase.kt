package com.breakingbadhabits.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HabitEntity::class, CheckinEntity::class, HealthDayEntity::class, DayMarkEntity::class,
        BudgetDayEntity::class, MilestoneEntity::class, MilestoneEntryEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class BbhDatabase : RoomDatabase() {
    abstract fun habits(): HabitDao
    abstract fun checkins(): CheckinDao
    abstract fun healthDays(): HealthDayDao
    abstract fun dayMarks(): DayMarkDao
    abstract fun budgetDays(): BudgetDayDao
    abstract fun milestones(): MilestoneDao
    abstract fun milestoneEntries(): MilestoneEntryDao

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

        /** v7: which main meals each health day has logged. Nullable: older days have none. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `health_days` ADD COLUMN `mealSlots` TEXT")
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
