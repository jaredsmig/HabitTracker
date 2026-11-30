package com.breakingbadhabits.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [HabitEntity::class, CheckinEntity::class, HealthDayEntity::class, DayMarkEntity::class],
    version = 2,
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
    }
}
