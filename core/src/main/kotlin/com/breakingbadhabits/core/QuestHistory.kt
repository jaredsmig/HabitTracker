package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * How one quest went on one day, for the quest detail's calendar. Read straight off the replay
 * ([Ledger.day]); nothing new is stored.
 */
enum class QuestDayState(val label: String) {
    DONE("Done"),
    /** Some of it, not all (2 of 3 brushings), or a flexible quest started but not finished. */
    PARTIAL("Part done"),
    /** Due, judged, and not done. */
    MISSED("Missed"),
    /** A calorie limit missed on a fully logged day: judged, but no heat. */
    HONEST("Honest miss"),
    SKIPPED("Skipped"),
    SNOOZED("Snoozed"),
    /** A pause day: nothing was judged. */
    PAUSED("Paused"),
    /** An automatic quest whose source sent nothing that day: not held against you. */
    EXCUSED("No data"),
    /** Today, still to do. */
    OPEN("To do"),
    /** Offered but not owed: a day of an N-a-week quest, a one-off, or a make-up day left alone. */
    OPTIONAL("Free day"),
    /** Not scheduled that day, or the quest didn't exist yet. */
    NOT_DUE("Not due"),
    FUTURE("Ahead"),
}

object QuestHistory {
    /** What happened to quest [habitId] on [date], given that day's replay ([day], or null). */
    fun stateOn(day: DaySummary?, habitId: Long, date: LocalDate, today: LocalDate): QuestDayState {
        if (date.isAfter(today)) return QuestDayState.FUTURE
        val row = day?.habits?.firstOrNull { it.habit.id == habitId } ?: return QuestDayState.NOT_DUE
        val isToday = date == today
        return when {
            row.complete -> QuestDayState.DONE
            row.skipped -> QuestDayState.SKIPPED
            row.snoozed -> QuestDayState.SNOOZED
            day?.paused == true && row.due -> QuestDayState.PAUSED
            row.excused -> QuestDayState.EXCUSED
            !row.due -> if (row.progress > 0) QuestDayState.PARTIAL else QuestDayState.NOT_DUE
            row.honestMiss && !isToday -> QuestDayState.HONEST
            row.progress > 0 -> QuestDayState.PARTIAL
            isToday -> QuestDayState.OPEN
            row.strict -> QuestDayState.MISSED
            else -> QuestDayState.OPTIONAL
        }
    }

    fun stateOn(ledger: Ledger, habitId: Long, date: LocalDate): QuestDayState =
        stateOn(ledger.day(date), habitId, date, ledger.today)

    /**
     * The last [weeks] calendar weeks (Monday first) up to and including the week holding
     * [endingOn], oldest first: one list of seven days per week.
     */
    fun weeks(
        days: Map<LocalDate, DaySummary>,
        habitId: Long,
        today: LocalDate,
        endingOn: LocalDate = today,
        weeks: Int = 5,
    ): List<List<Pair<LocalDate, QuestDayState>>> {
        val lastMonday = endingOn.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val first = lastMonday.minusWeeks((weeks - 1).toLong().coerceAtLeast(0))
        return (0 until weeks.coerceAtLeast(1)).map { w ->
            (0L..6L).map { d ->
                val date = first.plusWeeks(w.toLong()).plusDays(d)
                date to stateOn(days[date], habitId, date, today)
            }
        }
    }

    fun weeks(ledger: Ledger, habitId: Long, endingOn: LocalDate = ledger.today, weeks: Int = 5) =
        weeks(ledger.days, habitId, ledger.today, endingOn, weeks)

    /**
     * A quest's lifetime numbers. [xp] is what its check-ins earned before any heat tax (the tax
     * is taken off the whole day, not per quest).
     */
    data class Totals(val xp: Long, val daysDone: Int, val bestStreak: Int)

    fun totals(days: Collection<DaySummary>, habitId: Long): Totals {
        var xp = 0L
        var done = 0
        var best = 0
        for (day in days) {
            val row = day.habits.firstOrNull { it.habit.id == habitId } ?: continue
            xp += row.xp
            if (row.complete) done++
            if (row.streak > best) best = row.streak
        }
        return Totals(xp, done, best)
    }

    fun totals(ledger: Ledger, habitId: Long): Totals = totals(ledger.days.values, habitId)
}
