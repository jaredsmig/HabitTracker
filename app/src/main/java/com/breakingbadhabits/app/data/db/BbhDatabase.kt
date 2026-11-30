package com.breakingbadhabits.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [HabitEntity::class, CheckinEntity::class, HealthDayEntity::class, DayMarkEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class BbhDatabase : RoomDatabase() {
    abstract fun habits(): HabitDao
    abstract fun checkins(): CheckinDao
    abstract fun healthDays(): HealthDayDao
    abstract fun dayMarks(): DayMarkDao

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
    }
}
