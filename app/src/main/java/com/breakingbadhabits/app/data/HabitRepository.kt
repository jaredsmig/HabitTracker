package com.breakingbadhabits.app.data

import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.BudgetDayEntity
import com.breakingbadhabits.app.data.db.CheckinEntity
import com.breakingbadhabits.app.data.db.DayLimitEntity
import com.breakingbadhabits.app.data.db.DayMarkEntity
import com.breakingbadhabits.app.data.db.HabitEntity
import com.breakingbadhabits.app.data.db.HealthDayEntity
import com.breakingbadhabits.app.data.db.TypedWeightEntity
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
import com.breakingbadhabits.core.TypedWeight
import com.breakingbadhabits.core.BudgetCheck
import com.breakingbadhabits.core.DiaryRename
import com.breakingbadhabits.core.YnabByHand
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.Milestone
import com.breakingbadhabits.core.MilestoneEntry
import com.breakingbadhabits.core.PenaltyRules
import com.breakingbadhabits.core.Reorder
import com.breakingbadhabits.core.Replay
import com.breakingbadhabits.core.Target
import com.breakingbadhabits.core.UsualTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    /**
     * Habit id → the time of day (minutes after midnight) it's usually checked off by hand, over
     * the last 30 days (core UsualTime). Missing until a quest has 3 timed check-ins.
     */
    val usualTimes: Map<Long, Int> = emptyMap(),
    /** What the ledger was replayed from: lets a swipe preview "what if" without touching data. */
    val replay: Replay? = null,
)

@Singleton
class HabitRepository @Inject constructor(
    private val db: BbhDatabase,
    private val settings: SettingsRepository,
    private val lift: LiftRepository,
) {
    /** Bumped when the app comes back to the foreground, so the game notices the day ending (4am by default). */
    private val today = MutableStateFlow(GameClock.today())

    fun refreshToday() {
        today.value = GameClock.today()
    }

    private data class Inputs(
        val habits: List<HabitEntity>,
        val checkins: List<CheckinEntity>,
        val health: List<HealthDayEntity>,
        val marks: List<DayMarkEntity>,
        val budget: List<BudgetDayEntity>,
        /** Workouts finished in the Lift tab, per day (from the workouts table). */
        val lifts: Map<LocalDate, LiftDay> = emptyMap(),
        /** Calorie limits typed for a day on Today. */
        val limits: List<DayLimitEntity> = emptyList(),
        /** Weights typed for a day without the scale. */
        val weights: List<TypedWeightEntity> = emptyList(),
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
        db.dayLimits().observeAll(),
        db.typedWeights().observeAll(),
    ) { input, lifts, limits, weights -> input.copy(lifts = lifts, limits = limits, weights = weights) }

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
                budgetClean = b.clean, budgetHadWork = b.hadWork, reconcileAgeDays = b.reconcileAgeDays, budgetChecked = true,
                budgetUncategorized = b.uncategorized, budgetUnapproved = b.unapproved,
                budgetOverspent = overspent?.takeIf { it.first == date }?.second,
                budgetCheckedAt = b.checkedAt,
                reconciledOn = BudgetCheck.decodeReconciled(b.reconciled),
            )
        }
        // So does a calorie limit typed for the day.
        input.limits.forEach { l ->
            val date = runCatching { LocalDate.parse(l.date) }.getOrNull() ?: return@forEach
            health[date] = (health[date] ?: HealthDay(date)).copy(typedCalories = l.calories)
        }
        // So does a weight typed for a day without the scale. A sync never touches it.
        mergeTypedWeights(health, input.weights)
        // So do the Lift tab's finished workouts, for "Workout logged" quests.
        input.lifts.forEach { (date, l) ->
            health[date] = (health[date] ?: HealthDay(date)).copy(liftWorkouts = l.workouts, liftRoutines = l.routines)
        }
        val replay = Replay(
            habits, input.checkins.map { it.toCheckin() }, health, play.since, day,
            input.marks.mapNotNull { it.toMark() },
            play.targets,
            play.rules,
            play.paused,
            milestones,
            milestoneEntries,
        )
        val ledger = replay.run()
        val usual = input.checkins.filter { it.doneAtMinute != null }.groupBy { it.habitId }
            .mapNotNull { (id, rows) ->
                val samples = rows.mapNotNull { c ->
                    runCatching { LocalDate.parse(c.date) }.getOrNull()?.let { it to c.doneAtMinute!! }
                }
                UsualTime.recent(samples, day)?.let { id to it }
            }.toMap()
        GameState(habits, ledger, health, usual, replay)
    }

    /** The icon on every quest, archived ones too: the picker's "Yours" row. */
    val icons: Flow<List<String>> = db.habits().observeAll().map { rows -> rows.map { it.emoji } }

    /** Health Connect's days, with any weight typed by hand merged in (core HealthDay.weighIn). */
    val healthDays: Flow<List<HealthDay>> =
        combine(db.healthDays().observeAll(), db.typedWeights().observeAll()) { rows, weights ->
            val health = rows.map { it.toHealthDay() }.associateBy { it.date }.toMutableMap()
            mergeTypedWeights(health, weights)
            health.values.toList()
        }

    private fun mergeTypedWeights(health: MutableMap<LocalDate, HealthDay>, weights: List<TypedWeightEntity>) {
        weights.forEach { w ->
            val date = runCatching { LocalDate.parse(w.date) }.getOrNull() ?: return@forEach
            TypedWeight.merge(health[date], date, w.weightLb)?.let { health[date] = it }
        }
    }

    /** Type a weight for [date] (the weigh-in quest, no scale); null clears it. */
    suspend fun setTypedWeight(date: LocalDate, weightLb: Double?) {
        if (weightLb == null) db.typedWeights().delete(date.toString())
        else db.typedWeights().upsert(TypedWeightEntity(date.toString(), weightLb))
    }

    suspend fun habit(id: Long): Habit? = db.habits().byId(id)?.toHabit()

    /** Set the calorie limit for one day (Cronometer's number); null goes back to the setting. */
    suspend fun setTypedCalories(date: LocalDate, calories: Int?) {
        if (calories == null) db.dayLimits().delete(date.toString())
        else db.dayLimits().upsert(DayLimitEntity(date.toString(), calories))
    }

    /** Skip or snooze a habit for a day; null clears whichever was set. */
    suspend fun setMark(habitId: Long, date: LocalDate, kind: MarkKind?) {
        if (kind == null) db.dayMarks().delete(habitId, date.toString())
        else db.dayMarks().upsert(DayMarkEntity(habitId, date.toString(), kind.name))
    }

    /**
     * Set what you tapped for a habit on a day. Zero removes the row, and its time with it.
     * [doneAtMinute] is the time of day of this tap; null keeps whatever time the row had (a
     * minus, or a past day being edited, where now is not when it was done).
     */
    suspend fun setCount(habitId: Long, date: LocalDate, count: Int, doneAtMinute: Int? = null) {
        if (count <= 0) {
            db.checkins().delete(habitId, date.toString())
            return
        }
        val at = doneAtMinute ?: db.checkins().get(habitId, date.toString())?.doneAtMinute
        db.checkins().upsert(CheckinEntity(habitId, date.toString(), count, at))
    }

    /** The stored check-in for a habit on a day, if any: what an undo puts back. */
    suspend fun checkin(habitId: Long, date: LocalDate): CheckinEntity? =
        db.checkins().get(habitId, date.toString())

    /** Put a habit's day back exactly as [before] had it (count and time); null removes it. */
    suspend fun restoreCheckin(habitId: Long, date: LocalDate, before: CheckinEntity?) {
        if (before == null || before.count <= 0) db.checkins().delete(habitId, date.toString())
        else db.checkins().upsert(before)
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

    /**
     * The owner's switch of "categorize & cover" from automatic to a hand check (Dec 2026): each
     * automatic one becomes a hand check from today, so earlier days keep their credit. Once in
     * the real app. In BBH Lab on every start, since its data is a fresh copy of the real app's,
     * which may not have switched yet.
     */
    suspend fun switchYnabToHandOnce() {
        if (!AppChannel.isLab && settings.ynabHandDone()) return
        val today = GameClock.today()
        db.habits().all().map { it.toHabit() }.filter(YnabByHand::needsSwitch).forEach { save(YnabByHand.switched(it, today)) }
        if (!AppChannel.isLab) settings.markYnabHandDone()
    }

    suspend fun save(habit: Habit): Long =
        if (habit.id == 0L) {
            val order = db.habits().maxSortOrder() + 1
            val id = db.habits().insert(habit.copy(sortOrder = order).toEntity())
            // With your own dragged order on, a new quest goes after the last hand quest rather
            // than below the automatic ones at the very end.
            if (habit.checkableByHand && settings.manualOrder.first()) {
                val all = db.habits().all().map { it.toHabit() }
                val lastHand = all.lastOrNull { it.id != id && !it.archived && it.checkableByHand }?.id
                if (lastHand != null) writeOrder(Reorder.move(all.map { it.id }, id, lastHand, null))
            }
            id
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
     * Move one quest next to a neighbour after a drag (see core Reorder), and keep your own
     * order on Today from now on. [shown] is the order the drag started from when it wasn't
     * yours yet (the usual-time order): it is saved first, so the drop lands where you see it
     * and everything else stays where it was on screen. Only rows whose position changed are
     * written.
     */
    suspend fun reorder(moved: Long, after: Long?, before: Long?, shown: List<Long>? = null) {
        val stored = db.habits().all().map { it.id }
        val start = if (shown == null) stored else shown.filter { it in stored } + stored.filter { it !in shown }
        writeOrder(Reorder.move(start, moved, after, before))
        settings.setManualOrder(true)
    }

    private suspend fun writeOrder(order: List<Long>) {
        val byId = db.habits().all().associateBy { it.id }
        order.forEachIndexed { index, id ->
            val row = byId[id] ?: return@forEachIndexed
            if (row.sortOrder != index) db.habits().update(row.copy(sortOrder = index))
        }
    }
}
