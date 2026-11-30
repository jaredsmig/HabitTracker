package com.breakingbadhabits.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY sortOrder, id")
    suspend fun all(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun byId(id: Long): HabitEntity?

    @Query("SELECT COUNT(*) FROM habits")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM habits")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(habit: HabitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(habits: List<HabitEntity>)

    @Update
    suspend fun update(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
}

@Dao
interface CheckinDao {
    @Query("SELECT * FROM checkins")
    fun observeAll(): Flow<List<CheckinEntity>>

    @Query("SELECT * FROM checkins")
    suspend fun all(): List<CheckinEntity>

    @Query("SELECT * FROM checkins WHERE habitId = :habitId AND date = :date")
    suspend fun get(habitId: Long, date: String): CheckinEntity?

    @Upsert
    suspend fun upsert(checkin: CheckinEntity)

    @Upsert
    suspend fun upsertAll(checkins: List<CheckinEntity>)

    @Query("DELETE FROM checkins WHERE habitId = :habitId AND date = :date")
    suspend fun delete(habitId: Long, date: String)

    @Query("DELETE FROM checkins WHERE habitId = :habitId")
    suspend fun deleteForHabit(habitId: Long)

    @Query("DELETE FROM checkins")
    suspend fun deleteAll()
}

@Dao
interface HealthDayDao {
    @Query("SELECT * FROM health_days ORDER BY date")
    fun observeAll(): Flow<List<HealthDayEntity>>

    @Query("SELECT * FROM health_days")
    suspend fun all(): List<HealthDayEntity>

    @Upsert
    suspend fun upsertAll(days: List<HealthDayEntity>)

    @Query("DELETE FROM health_days")
    suspend fun deleteAll()
}

@Dao
interface DayMarkDao {
    @Query("SELECT * FROM day_marks")
    fun observeAll(): Flow<List<DayMarkEntity>>

    @Query("SELECT * FROM day_marks")
    suspend fun all(): List<DayMarkEntity>

    @Upsert
    suspend fun upsert(mark: DayMarkEntity)

    @Upsert
    suspend fun upsertAll(marks: List<DayMarkEntity>)

    @Query("DELETE FROM day_marks WHERE habitId = :habitId AND date = :date")
    suspend fun delete(habitId: Long, date: String)

    @Query("DELETE FROM day_marks")
    suspend fun deleteAll()
}

@Dao
interface BudgetDayDao {
    @Query("SELECT * FROM budget_days")
    fun observeAll(): Flow<List<BudgetDayEntity>>

    @Query("SELECT * FROM budget_days")
    suspend fun all(): List<BudgetDayEntity>

    @Query("SELECT * FROM budget_days WHERE date = :date")
    suspend fun get(date: String): BudgetDayEntity?

    @Upsert
    suspend fun upsert(day: BudgetDayEntity)

    @Upsert
    suspend fun upsertAll(days: List<BudgetDayEntity>)

    @Query("DELETE FROM budget_days")
    suspend fun deleteAll()
}
