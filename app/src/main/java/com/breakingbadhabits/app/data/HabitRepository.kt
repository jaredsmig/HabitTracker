package com.breakingbadhabits.app.data

import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.CheckinEntity
import com.breakingbadhabits.app.data.db.DayMarkEntity
import com.breakingbadhabits.app.data.db.HabitEntity
import com.breakingbadhabits.app.data.db.HealthDayEntity
import com.breakingbadhabits.app.data.db.toMark
import com.breakingbadhabits.app.data.db.toCheckin
import com.breakingbadhabits.app.data.db.toEntity
import com.breakingbadhabits.app.data.db.toHabit
import com.breakingbadhabits.app.data.db.toHealthDay
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.MarkKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Everything a screen needs, recomputed whenever any of it changes. */
data class GameState(
    val habits: List<Habit>,
    val ledger: Ledger,
)

@Singleton
class HabitRepository @Inject constructor(
    private val db: BbhDatabase,
    private val settings: SettingsRepository,
) {
    /** Bumped when the app comes back to the foreground, so the game notices midnight. */
    private val today = MutableStateFlow(LocalDate.now())

    fun refreshToday() {
        today.value = LocalDate.now()
    }

    private data class Inputs(
        val habits: List<HabitEntity>,
        val checkins: List<CheckinEntity>,
        val health: List<HealthDayEntity>,
        val marks: List<DayMarkEntity>,
    )

    private val inputs: Flow<Inputs> = combine(
        db.habits().observeAll(),
        db.checkins().observeAll(),
        db.healthDays().observeAll(),
        db.dayMarks().observeAll(),
    ) { h, c, hd, m -> Inputs(h, c, hd, m) }

    val state: Flow<GameState> = combine(inputs, settings.trackingSince, today, settings.targets) { input, since, day, targets ->
        val habits = input.habits.map { it.toHabit() }
        val health = input.health.map { it.toHealthDay() }.associateBy { it.date }
        val ledger = Ledger.compute(
            habits, input.checkins.map { it.toCheckin() }, health, since, day,
            input.marks.mapNotNull { it.toMark() },
            targets,
        )
        GameState(habits, ledger)
    }

    val healthDays: Flow<List<HealthDay>> = db.healthDays().observeAll().map { rows -> rows.map { it.toHealthDay() } }

    suspend fun habit(id: Long): Habit? = db.habits().byId(id)?.toHabit()

    /** Skip or snooze a habit for a day; null clears whichever was set. */
    suspend fun setMark(habitId: Long, date: LocalDate, kind: MarkKind?) {
        if (kind == null) db.dayMarks().delete(habitId, date.toString())
        else db.dayMarks().upsert(DayMarkEntity(habitId, date.toString(), kind.name))
    }

    /** Set what you tapped for a habit on a day. Zero removes the row. */
    suspend fun setCount(habitId: Long, date: LocalDate, count: Int) {
        if (count <= 0) db.checkins().delete(habitId, date.toString())
        else db.checkins().upsert(CheckinEntity(habitId, date.toString(), count))
    }

    suspend fun save(habit: Habit): Long =
        if (habit.id == 0L) {
            val order = db.habits().maxSortOrder() + 1
            db.habits().insert(habit.copy(sortOrder = order).toEntity())
        } else {
            db.habits().update(habit.toEntity())
            habit.id
        }

    /**
     * Archive rather than delete when there's history, so the XP it earned stays earned. A habit
     * with no check-ins at all is simply removed.
     */
    suspend fun remove(habit: Habit) {
        val used = db.checkins().all().any { it.habitId == habit.id }
        if (used) db.habits().update(habit.copy(archived = true).toEntity())
        else db.habits().delete(habit.id)
    }

    /** Swap a habit's position with its neighbour in the visible list. */
    suspend fun move(habit: Habit, up: Boolean) {
        val list = db.habits().all().filter { !it.archived }
        val i = list.indexOfFirst { it.id == habit.id }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) return
        val a = list[i]
        val b = list[j]
        // Positions, not sortOrder values: starters can share values after edits.
        db.habits().update(a.copy(sortOrder = j))
        db.habits().update(b.copy(sortOrder = i))
        list.forEachIndexed { index, e ->
            if (index != i && index != j && e.sortOrder != index) db.habits().update(e.copy(sortOrder = index))
        }
    }
}
