package com.breakingbadhabits.app.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.budget.YnabAccount
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.lift.LiftRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.ExerciseKind
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.Schedule
import com.breakingbadhabits.core.Stat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

enum class ScheduleKind(val label: String) {
    DAILY("Daily"), WEEKLY("Certain days"), PER_WEEK("N times a week"), PER_MONTH("N times a month"), ONCE("Until done")
}
enum class AutoKind(val label: String) {
    NONE("Manual only"),
    STEPS("Steps reach…"),
    WEIGHT("Any weigh-in"),
    DIARY("Food diary complete (Cronometer)"),
    CALORIES("Calories at most…"),
    EXERCISE("Workout of type…"),
    YNAB_CLEAN("YNAB: categorized & covered"),
    YNAB_RECONCILED("YNAB: accounts reconciled"),
    LIFT("Workout logged in Lift"),
}

data class EditForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val emoji: String = "⭐",
    val scheduleKind: ScheduleKind = ScheduleKind.DAILY,
    val days: Set<DayOfWeek> = emptySet(),
    /** Fixed days only: how many days late a missed day can still be made up (half XP). */
    val graceDays: Int = 0,
    /** N-a-week only. */
    val timesPerWeek: Int = 3,
    /** N-a-month only. */
    val timesPerMonth: Int = 1,
    val target: Int = 1,
    /** Not shown any more (attributes were dropped); carried through so a save keeps the stored value. */
    val stat: Stat = Stat.DISCIPLINE,
    val autoKind: AutoKind = AutoKind.NONE,
    val autoNumber: String = "",
    val exercises: Set<ExerciseKind> = emptySet(),
    /** An automatic quest that may also be checked off by hand. */
    val handToo: Boolean = false,
    /** Reconcile quests only: YNAB account ids it watches; empty means all accounts. */
    val reconAccounts: Set<String> = emptySet(),
    /** Lift quests only: the routine a workout must come from; null means any workout. */
    val liftRoutine: Long? = null,
    val link: String = "",
    val createdOn: LocalDate = LocalDate.now(),
    val sortOrder: Int = 0,
) {
    val valid: Boolean
        get() = name.isNotBlank() &&
            (scheduleKind != ScheduleKind.WEEKLY || days.isNotEmpty()) &&
            (autoKind != AutoKind.STEPS && autoKind != AutoKind.CALORIES ||
                (autoNumber.toIntOrNull() ?: 0) > 0) &&
            (autoKind != AutoKind.EXERCISE || exercises.isNotEmpty())
}

@HiltViewModel
class EditHabitViewModel @Inject constructor(
    private val repo: HabitRepository,
    private val ynab: YnabRepository,
    lift: LiftRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    /** Lift routines to pick from for a "Workout logged" quest, as (id, name). */
    val liftRoutines: StateFlow<List<Pair<Long, String>>> =
        lift.routines.map { rs -> rs.map { it.id to it.name } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** YNAB budget accounts to pick from for a reconcile quest (names stay on the phone). */
    val ynabAccounts: StateFlow<List<YnabAccount>> =
        ynab.state.map { it.accounts }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val ynabConnected: StateFlow<Boolean> =
        ynab.state.map { it.connected }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The account list comes from a YNAB check; ask for one if none has happened yet. */
    fun loadYnabAccounts() {
        if (ynab.state.value.accounts.isEmpty()) viewModelScope.launch { ynab.sync() }
    }

    private val id: Long = handle.get<Long>("id") ?: 0L
    private val _form = MutableStateFlow(EditForm(loaded = id == 0L))
    val form: StateFlow<EditForm> = _form.asStateFlow()

    private var original: Habit? = null

    init {
        if (id != 0L) viewModelScope.launch {
            val h = repo.habit(id) ?: return@launch
            original = h
            _form.value = EditForm(
                loaded = true,
                id = h.id,
                name = h.name,
                emoji = h.emoji,
                scheduleKind = when (h.schedule) {
                    Schedule.Daily -> ScheduleKind.DAILY
                    Schedule.UntilDone -> ScheduleKind.ONCE
                    is Schedule.Weekly -> ScheduleKind.WEEKLY
                    is Schedule.TimesPerWeek -> ScheduleKind.PER_WEEK
                    is Schedule.TimesPerMonth -> ScheduleKind.PER_MONTH
                },
                days = (h.schedule as? Schedule.Weekly)?.days.orEmpty(),
                graceDays = (h.schedule as? Schedule.Weekly)?.graceDays ?: 0,
                timesPerWeek = (h.schedule as? Schedule.TimesPerWeek)?.times ?: 3,
                timesPerMonth = (h.schedule as? Schedule.TimesPerMonth)?.times ?: 1,
                target = h.target,
                stat = h.stat,
                autoKind = when (val r = h.autoRule) {
                    AutoRule.None -> AutoKind.NONE
                    AutoRule.WeightLogged -> AutoKind.WEIGHT
                    AutoRule.FoodDiaryComplete -> AutoKind.DIARY
                    is AutoRule.Steps -> AutoKind.STEPS
                    is AutoRule.CaloriesAtMost -> AutoKind.CALORIES
                    is AutoRule.Exercise -> AutoKind.EXERCISE
                    AutoRule.BudgetClean -> AutoKind.YNAB_CLEAN
                    is AutoRule.BudgetReconciled -> AutoKind.YNAB_RECONCILED
                    is AutoRule.WorkoutLogged -> AutoKind.LIFT
                },
                autoNumber = when (val r = h.autoRule) {
                    is AutoRule.Steps -> r.min.toString()
                    is AutoRule.CaloriesAtMost -> r.maxKcal.toString()
                    else -> ""
                },
                exercises = (h.autoRule as? AutoRule.Exercise)?.kinds.orEmpty(),
                handToo = h.handToo,
                reconAccounts = (h.autoRule as? AutoRule.BudgetReconciled)?.accounts.orEmpty(),
                liftRoutine = (h.autoRule as? AutoRule.WorkoutLogged)?.routineId,
                link = h.link.orEmpty(),
                createdOn = h.createdOn,
                sortOrder = h.sortOrder,
            )
        }
    }

    fun edit(change: (EditForm) -> EditForm) = _form.update(change)

    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (!f.valid) return
        val schedule = when (f.scheduleKind) {
            ScheduleKind.DAILY -> Schedule.Daily
            ScheduleKind.ONCE -> Schedule.UntilDone
            ScheduleKind.WEEKLY -> Schedule.Weekly(f.days, f.graceDays)
            ScheduleKind.PER_WEEK -> Schedule.TimesPerWeek(f.timesPerWeek.coerceIn(1, 7))
            ScheduleKind.PER_MONTH -> Schedule.TimesPerMonth(f.timesPerMonth.coerceIn(1, 31))
        }
        val auto = when (f.autoKind) {
            AutoKind.NONE -> AutoRule.None
            AutoKind.WEIGHT -> AutoRule.WeightLogged
            AutoKind.DIARY -> AutoRule.FoodDiaryComplete
            AutoKind.STEPS -> AutoRule.Steps(f.autoNumber.toLong())
            AutoKind.CALORIES -> AutoRule.CaloriesAtMost(f.autoNumber.toInt())
            AutoKind.EXERCISE -> AutoRule.Exercise(f.exercises)
            AutoKind.YNAB_CLEAN -> AutoRule.BudgetClean
            AutoKind.YNAB_RECONCILED -> AutoRule.BudgetReconciled(f.reconAccounts)
            AutoKind.LIFT -> AutoRule.WorkoutLogged(f.liftRoutine)
        }
        val habit = Habit(
            id = f.id,
            name = f.name.trim(),
            emoji = f.emoji.ifBlank { "⭐" },
            schedule = schedule,
            // The food diary is one check a day.
            target = if (auto == AutoRule.FoodDiaryComplete) 1 else f.target,
            stat = f.stat,
            autoRule = auto,
            createdOn = if (f.id == 0L) LocalDate.now() else f.createdOn,
            sortOrder = f.sortOrder,
            link = f.link.trim().ifBlank { null },
            handToo = f.handToo && auto != AutoRule.None && !auto.manual,
        )
        viewModelScope.launch {
            repo.save(habit)
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val h = original ?: return onDone()
        viewModelScope.launch {
            repo.remove(h)
            onDone()
        }
    }
}
