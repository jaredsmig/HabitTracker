package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * How a whole day went, for the Stats calendar: one mark per day, read off the replay. The line
 * between [OK] and [WEAK] is the tier's safe line ([PenaltyRules.safeShare]): a weak day is one
 * that lost XP, or would have without a shield.
 */
enum class DayGrade(val label: String) {
    /** Everything judged was done. */
    PERFECT("Perfect"),
    /** At or above the safe line, not everything. */
    OK("Good"),
    /** Some done, below the safe line. */
    WEAK("Weak"),
    /** Something was due and nothing was done. */
    BLANK("Blank"),
    /** A pause day: nothing judged. */
    PAUSED("Paused"),
    /** Nothing was judged that day (a rest day). */
    REST("Nothing due"),
    /** Today, not perfect yet: midnight hasn't judged it. */
    OPEN("Today"),
    /** Before history began (not tappable) or after today (no grade yet). */
    NONE(""),
}

/**
 * One day on the calendar. [enabled] is false for days before history began. A [future] day is
 * enabled too: it opens what that day will ask for ([Ledger.upcoming]), with no grade.
 *
 * @param upcoming for a future day, how many quests it will ask for as things stand; null for
 *   today and earlier.
 * @param plannedPause a future day already set as a pause day.
 */
data class CalendarDay(
    val date: LocalDate,
    val grade: DayGrade,
    val enabled: Boolean,
    val future: Boolean = false,
    val upcoming: Int? = null,
    val plannedPause: Boolean = false,
)

/** One quest on one day, for the Day summary. */
data class DayQuest(val habit: Habit, val state: QuestDayState, val progress: Int, val target: Int)

/**
 * Everything the Day summary shows for [date]: how it went, every quest that counted with what
 * happened to it, the day's XP and heat math ([audit], the same rows as the score audit), and
 * what was measured. Read-only; nothing here is stored.
 */
data class DayReport(
    val date: LocalDate,
    val grade: DayGrade,
    val quests: List<DayQuest>,
    /** Null only when the replay has no such day. */
    val audit: DayAudit?,
    val health: HealthDay?,
    /** Whether the food diary was marked complete; null when there is no Food diary complete quest. */
    val diaryComplete: Boolean?,
    /** Why the day came out as it did, quest by quest. Null only when the replay has no such day. */
    val breakdown: DayBreakdown? = null,
)

object DayCalendar {
    /** How [day] went, under [rules]. [today] is never [DayGrade.BLANK] or [DayGrade.WEAK]: it isn't over. */
    fun grade(day: DaySummary?, date: LocalDate, today: LocalDate, rules: PenaltyRules): DayGrade {
        if (day == null || date.isAfter(today)) return DayGrade.NONE
        if (day.paused) return DayGrade.PAUSED
        val share = day.doneShare
        if (date == today) return if (share != null && day.perfectShare) DayGrade.PERFECT else DayGrade.OPEN
        return when {
            share == null -> DayGrade.REST
            day.perfectShare -> DayGrade.PERFECT
            share >= rules.safeShare - 1e-9 -> DayGrade.OK
            share > 1e-9 -> DayGrade.WEAK
            else -> DayGrade.BLANK
        }
    }

    /** The first day of history: the first day the replay has. Null before there is one. */
    fun firstDay(ledger: Ledger): LocalDate? = ledger.days.keys.minOrNull()

    /**
     * The months the calendar can show, oldest first: from the one history began in to next
     * month, so the days coming up can be looked at across a month's end.
     */
    fun months(ledger: Ledger): List<YearMonth> {
        val last = YearMonth.from(ledger.today).plusMonths(1)
        var m = YearMonth.from(firstDay(ledger) ?: ledger.today).let { if (it.isAfter(last)) last else it }
        val out = ArrayList<YearMonth>()
        while (!m.isAfter(last)) {
            out += m
            m = m.plusMonths(1)
        }
        return out
    }

    /**
     * [month] as calendar rows, Monday first, seven cells each; a null cell belongs to the
     * neighbouring month and is left blank. Each future day carries how many quests it will ask
     * for ([Ledger.upcoming] over [habits]) and whether it is a planned pause day. Worked out
     * here once for the whole month, so the screen can keep the result per month shown.
     */
    fun month(ledger: Ledger, month: YearMonth, habits: List<Habit> = emptyList()): List<List<CalendarDay?>> {
        val first = firstDay(ledger)
        val gridStart = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val last = month.atEndOfMonth()
        val weeks = ArrayList<List<CalendarDay?>>()
        var monday = gridStart
        while (!monday.isAfter(last)) {
            weeks += (0L..6L).map { offset ->
                val date = monday.plusDays(offset)
                if (YearMonth.from(date) != month) null
                else {
                    val inHistory = first != null && !date.isBefore(first) && !date.isAfter(ledger.today)
                    val future = date.isAfter(ledger.today)
                    CalendarDay(date, if (inHistory) grade(ledger.day(date), date, ledger.today, ledger.rules) else DayGrade.NONE,
                        enabled = inHistory || future, future = future,
                        upcoming = if (future) ledger.upcoming(date, habits).size else null,
                        plannedPause = future && ledger.isPaused(date))
                }
            }
            monday = monday.plusWeeks(1)
        }
        return weeks
    }

    /** The order quests are listed in on the Day summary: what happened first, then what didn't. */
    private val order = listOf(
        QuestDayState.DONE, QuestDayState.PARTIAL, QuestDayState.OPEN, QuestDayState.MISSED, QuestDayState.HONEST,
        QuestDayState.SKIPPED, QuestDayState.SNOOZED, QuestDayState.EXCUSED, QuestDayState.PAUSED,
    )

    /**
     * The Day summary for [date]. Quests that weren't owed that day and weren't touched (not due,
     * a free day of an N-a-week quest) are left out; the rest keep the Today screen's order
     * within each state.
     */
    fun report(ledger: Ledger, health: Map<LocalDate, HealthDay>, date: LocalDate): DayReport {
        val day = ledger.day(date)
        val quests = day?.habits.orEmpty()
            .map { row -> DayQuest(row.habit, QuestHistory.stateOn(day, row.habit.id, date, ledger.today), row.progress, row.target) }
            .filter { it.state in order }
            .sortedBy { order.indexOf(it.state) }
        return DayReport(
            date = date,
            grade = grade(day, date, ledger.today, ledger.rules),
            quests = quests,
            audit = ledger.audit.firstOrNull { it.date == date },
            health = health[date],
            diaryComplete = day?.diaryComplete,
            breakdown = DayBreakdown.of(ledger, date),
        )
    }
}
