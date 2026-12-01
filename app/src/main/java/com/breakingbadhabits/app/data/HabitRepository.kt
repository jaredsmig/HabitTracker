package com.breakingbadhabits.app.data

import com.breakingbadhabits.app.data.db.AppTimeDayEntity
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.BudgetDayEntity
import com.breakingbadhabits.app.data.db.CheckinEntity
import com.breakingbadhabits.app.data.db.DayMarkEntity
import com.breakingbadhabits.app.data.db.HabitEntity
import com.breakingbadhabits.app.data.db.HealthDayEntity
import com.breakingbadhabits.app.data.db.toMark
import com.breakingbadhabits.app.data.db.toCheckin
import com.breakingbadhabits.app.data.db.toEntity
import com.breakingbadhabits.app.data.db.toHabit
import com.breakingbadhabits.app.data.db.toHealthDay
import com.breakingbadhabits.app.data.db.toEntry
import com.breakingbadhabits.app.data.db.toMilestone
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.core.LiftDay
import com.breakingbadhabits.core.BudgetCheck
import com.breakingbadhabits.core.DiaryRename
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.Milestone
import com.breakingbadhabits.core.MilestoneEntry
import com.breakingbadhabits.core.PenaltyRules
import com.breakingbadhabits.core.Reorder
import com.breakingbadhabits.core.Target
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
    /** Each day's measured facts (Health Connect plus YNAB), for explaining automatic quests. */
    val health: Map<LocalDate, HealthDay> = emptyMap(),
)

@Singleton
class HabitRepository @Inject constructor(
    private val db: BbhDatabase,
    private val settings: SettingsRepository,
    private val lift: LiftRepository,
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
        val budget: List<BudgetDayEntity>,
        /** Workouts finished in the Lift tab, per day (from the workouts table). */
        val lifts: Map<LocalDate, LiftDay> = emptyMap(),
        /** Minutes in watched apps, per day and app. */
        val appTime: List<AppTimeDayEntity> = emptyList(),
    )

    private val inputs: Flow<Inputs> = combine(
        combine(
            db.habits().observeAll(),
            db.checkins().observeAll(),
            db.healthDays().observeAll(),
            db.dayMarks().observeAll(),
            db.budgetDays().observeAll(),
        ) { h, c, hd, m, b -> Inputs(h, c, hd, m, b) },
        lift.liftDays,
        db.appTimeDays().observeAll(),
    ) { input, lifts, appTime -> input.copy(lifts = lifts, appTime = appTime) }

    /** Milestones and their hand-entered values, already in core form. */
    private val milestoneInputs: Flow<Pair<List<Milestone>, List<MilestoneEntry>>> = combine(
        db.milestones().observeAll(),
        db.milestoneEntries().observeAll(),
    ) { goals, entries -> goals.mapNotNull { it.toMilestone() } to entries.map { it.toEntry() } }

    /** The settings the replay depends on, gathered so `state` stays within combine's arity. */
    private data class Play(
        val since: LocalDate,
        val targets: List<Target>,
        val rules: PenaltyRules,
        val paused: Set<LocalDate>,
    )

    private val play: Flow<Play> = combine(
        settings.trackingSince, settings.targets, settings.difficulty, settings.pausedDays,
    ) { since, targets, difficulty, paused -> Play(since, targets, difficulty.rules, paused) }

    val state: Flow<GameState> = combine(inputs, play, today, milestoneInputs, settings.ynabOverspent) { input, play, day, goals, overspent ->
        val (milestones, milestoneEntries) = goals
        val habits = input.habits.map { it.toHabit() }
        val health = input.health.map { it.toHealthDay() }.associateBy { it.date }.toMutableMap()
        // YNAB's per-day facts ride on the same per-day record the auto rules read.
        input.budget.forEach { b ->
            val date = runCatching { LocalDate.parse(b.date) }.getOrNull() ?: return@forEach
            health[date] = (health[date] ?: HealthDay(date)).copy(
                budgetClean = b.clean, reconcileAgeDays = b.reconcileAgeDays, budgetChecked = true,
                budgetUncategorized = b.uncategorized, budgetUnapproved = b.unapproved,
                budgetOverspent = overspent?.takeIf { it.first == date }?.second,
                budgetCheckedAt = b.checkedAt,
                reconciledOn = BudgetCheck.decodeReconciled(b.reconciled),
            )
        }
        // So do the Lift tab's finished workouts, for "Workout logged" quests.
        input.lifts.forEach { (date, l) ->
            health[date] = (health[date] ?: HealthDay(date)).copy(liftWorkouts = l.workouts, liftRoutines = l.routines)
        }
        // And the minutes in watched apps, for "Time in an app" quests.
        input.appTime.groupBy { it.date }.forEach { (iso, rows) ->
            val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return@forEach
            health[date] = (health[date] ?: HealthDay(date)).copy(appMinutes = rows.associate { it.packageName to it.minutes })
        }
        val ledger = Ledger.compute(
            habits, input.checkins.map { it.toCheckin() }, health, play.since, day,
            input.marks.mapNotNull { it.toMark() },
            play.targets,
            play.rules,
            play.paused,
            milestones,
            milestoneEntries,
        )
        GameState(habits, ledger, health)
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

    /**
     * Once, in the real app only: a Food diary complete quest still named like the old meal quest
     * ("Track meals", "Log food"…) becomes "Food diary complete". Only the name changes. Lab never
     * does it: its data is a copy that dies with it, and the real app does it on its own.
     */
    suspend fun renameOldMealQuestOnce() {
        if (AppChannel.isLab || settings.diaryRenameDone()) return
        db.habits().all().map { it.toHabit() }.filter(DiaryRename::needsRename).forEach { save(DiaryRename.renamed(it)) }
        settings.markDiaryRenameDone()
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

    /**
     * Move one quest next to a neighbour after a drag (see core Reorder). Only rows whose
     * position actually changed are written.
     */
    suspend fun reorder(moved: Long, after: Long?, before: Long?) {
        val all = db.habits().all()
        val order = Reorder.move(all.map { it.id }, moved, after, before)
        val byId = all.associateBy { it.id }
        order.forEachIndexed { index, id ->
            val row = byId.getValue(id)
            if (row.sortOrder != index) db.habits().update(row.copy(sortOrder = index))
        }
    }
}
