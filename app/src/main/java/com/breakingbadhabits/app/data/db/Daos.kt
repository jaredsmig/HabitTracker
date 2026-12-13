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

@Dao
interface DayLimitDao {
    @Query("SELECT * FROM day_limits")
    fun observeAll(): Flow<List<DayLimitEntity>>

    @Query("SELECT * FROM day_limits")
    suspend fun all(): List<DayLimitEntity>

    @Upsert
    suspend fun upsert(limit: DayLimitEntity)

    @Upsert
    suspend fun upsertAll(limits: List<DayLimitEntity>)

    @Query("DELETE FROM day_limits WHERE date = :date")
    suspend fun delete(date: String)

    @Query("DELETE FROM day_limits")
    suspend fun deleteAll()
}

@Dao
interface TypedWeightDao {
    @Query("SELECT * FROM typed_weights")
    fun observeAll(): Flow<List<TypedWeightEntity>>

    @Query("SELECT * FROM typed_weights")
    suspend fun all(): List<TypedWeightEntity>

    @Upsert
    suspend fun upsert(weight: TypedWeightEntity)

    @Upsert
    suspend fun upsertAll(weights: List<TypedWeightEntity>)

    @Query("DELETE FROM typed_weights WHERE date = :date")
    suspend fun delete(date: String)

    @Query("DELETE FROM typed_weights")
    suspend fun deleteAll()
}

@Dao
interface MilestoneDao {
    @Query("SELECT * FROM milestones ORDER BY dueDate, id")
    fun observeAll(): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM milestones")
    suspend fun all(): List<MilestoneEntity>

    @Query("SELECT * FROM milestones WHERE id = :id")
    suspend fun byId(id: Long): MilestoneEntity?

    @Insert
    suspend fun insert(milestone: MilestoneEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(milestones: List<MilestoneEntity>)

    @Update
    suspend fun update(milestone: MilestoneEntity)

    @Query("DELETE FROM milestones WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM milestones")
    suspend fun deleteAll()
}

@Dao
interface MilestoneEntryDao {
    @Query("SELECT * FROM milestone_entries")
    fun observeAll(): Flow<List<MilestoneEntryEntity>>

    @Query("SELECT * FROM milestone_entries")
    suspend fun all(): List<MilestoneEntryEntity>

    @Upsert
    suspend fun upsert(entry: MilestoneEntryEntity)

    @Upsert
    suspend fun upsertAll(entries: List<MilestoneEntryEntity>)

    @Query("DELETE FROM milestone_entries WHERE milestoneId = :milestoneId AND date = :date")
    suspend fun delete(milestoneId: Long, date: String)

    @Query("DELETE FROM milestone_entries WHERE milestoneId = :milestoneId")
    suspend fun deleteFor(milestoneId: Long)

    @Query("DELETE FROM milestone_entries")
    suspend fun deleteAll()
}
