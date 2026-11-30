package com.breakingbadhabits.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HabitEntity::class, CheckinEntity::class, HealthDayEntity::class, DayMarkEntity::class,
        BudgetDayEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class BbhDatabase : RoomDatabase() {
    abstract fun habits(): HabitDao
    abstract fun checkins(): CheckinDao
    abstract fun healthDays(): HealthDayDao
    abstract fun dayMarks(): DayMarkDao
    abstract fun budgetDays(): BudgetDayDao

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
    }
}
