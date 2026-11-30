package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * A quest's whole history, for its "See full history" page: month calendars with the same day
 * states as the five-week strip ([QuestHistory.stateOn]), and how often it got done lately.
 * Read off the replay; nothing new is stored.
 */
object QuestCalendar {
    /**
     * One month, Monday first, one list of seven per calendar row. A null cell is a day of the
     * neighbouring month, left blank.
     */
    data class Month(val month: YearMonth, val weeks: List<List<Pair<LocalDate, QuestDayState>?>>)

    /**
     * Done days against owed days over a window. A flexible quest (N a week, N a month, one-off)
     * is never owed on a given day, so it has no [percent], only a count.
     */
    data class Rate(val done: Int, val owed: Int, val flexible: Boolean) {
        /** 0–100, or null when nothing was owed or the quest is flexible. */
        val percent: Int?
            get() = if (flexible || owed == 0) null else Math.round(done * 100.0 / owed).toInt()
    }

    /** The first day the replay shows the quest at all, or null when it never appears. */
    fun firstDay(days: Map<LocalDate, DaySummary>, habitId: Long): LocalDate? =
        days.values.filter { d -> d.habits.any { it.habit.id == habitId } }.minOfOrNull { it.date }

    /** One month of [habitId]'s days. */
    fun month(days: Map<LocalDate, DaySummary>, habitId: Long, today: LocalDate, month: YearMonth): Month {
        val first = month.atDay(1)
        val gridStart = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val last = month.atEndOfMonth()
        val weeks = ArrayList<List<Pair<LocalDate, QuestDayState>?>>()
        var monday = gridStart
        while (!monday.isAfter(last)) {
            weeks += (0L..6L).map { offset ->
                val date = monday.plusDays(offset)
                if (YearMonth.from(date) != month) null
                else date to QuestHistory.stateOn(days[date], habitId, date, today)
            }
            monday = monday.plusWeeks(1)
        }
        return Month(month, weeks)
    }

    /**
     * Every month from the one holding [from] to the one holding [today], newest first: what a
     * history page scrolls through.
     */
    fun months(days: Map<LocalDate, DaySummary>, habitId: Long, today: LocalDate, from: LocalDate): List<Month> {
        val newest = YearMonth.from(today)
        var m = YearMonth.from(minOf(from, today))
        val out = ArrayList<Month>()
        while (!m.isAfter(newest)) {
            out += month(days, habitId, today, m)
            m = m.plusMonths(1)
        }
        return out.reversed()
    }

    fun months(ledger: Ledger, habitId: Long, fallbackFrom: LocalDate): List<Month> =
        months(ledger.days, habitId, ledger.today, firstDay(ledger.days, habitId) ?: fallbackFrom)

    /** N a week, N a month and one-offs: never owed on any one day. */
    fun isFlexible(schedule: Schedule): Boolean = when (schedule) {
        is Schedule.TimesPerWeek, is Schedule.TimesPerMonth, Schedule.UntilDone -> true
        else -> false
    }

    /**
     * How [habit] went over the [window] days ending [today]. A day counts as owed when it was
     * done, missed, an honest miss, skipped, or only partly done; a snoozed day is owed the next
     * day instead, and paused, no-data, free and not-due days are left out. Today counts only
     * once it's done.
     */
    fun rate(days: Map<LocalDate, DaySummary>, habit: Habit, today: LocalDate, window: Int): Rate {
        var done = 0
        var owed = 0
        for (back in 0 until window.coerceAtLeast(0)) {
            val date = today.minusDays(back.toLong())
            when (QuestHistory.stateOn(days[date], habit.id, date, today)) {
                QuestDayState.DONE -> { done++; owed++ }
                QuestDayState.MISSED, QuestDayState.HONEST, QuestDayState.SKIPPED, QuestDayState.PARTIAL -> owed++
                else -> Unit
            }
        }
        return Rate(done, owed, isFlexible(habit.schedule))
    }

    fun rate(ledger: Ledger, habit: Habit, window: Int): Rate = rate(ledger.days, habit, ledger.today, window)
}
