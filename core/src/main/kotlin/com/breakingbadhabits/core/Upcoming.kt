package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Why a quest is on a future day's list ([Ledger.upcoming]). The order here is the order the
 * list is shown in: what you pushed there first, then what is left over, then the day's own.
 */
enum class UpcomingReason {
    /** Moved to tomorrow (a deadline quest) or snoozed onto it (an old daily snooze). */
    MOVED,
    /** A sliding quest still open from an earlier due day. */
    SLIDING,
    /** Due that day by its schedule. */
    DUE,
    /** N a week, still short this week (or a new week). */
    PER_WEEK,
    /** N a month, still short this month (or a new month). */
    PER_MONTH,
    /** A one-off not done yet. */
    ONE_OFF,
}

/**
 * One quest a future day will ask for, and why. Display only: nothing here is scored.
 *
 * @param from for [UpcomingReason.MOVED], the day it was moved from; for
 *   [UpcomingReason.SLIDING], the due day it is sliding from.
 * @param owed units owed that day: the target, or twice it when a moved quest is also due.
 * @param done sessions done so far in the period, for N a week / N a month.
 * @param needed the period's count, for N a week / N a month.
 * @param samePeriod whether the period is the current one (so [done] counts what is already done).
 */
data class UpcomingQuest(
    val habit: Habit,
    val reason: UpcomingReason,
    val from: LocalDate? = null,
    val owed: Int = habit.target,
    val done: Int? = null,
    val needed: Int? = null,
    val samePeriod: Boolean = true,
) {
    /** A short, plain reason for the list, as seen from [today]. */
    fun describe(today: LocalDate): String = when (reason) {
        UpcomingReason.MOVED -> {
            val base = if (habit.schedule is Schedule.Daily) "Snoozed from ${dayWord(from, today)}"
                else "Moved from ${dayWord(from, today)}"
            if (owed > habit.target) "$base · owed twice" else base
        }
        UpcomingReason.SLIDING -> if (from == today) "Still sliding from today, if not done today"
            else "Still sliding from ${dayWord(from, today)}"
        UpcomingReason.DUE -> when (val s = habit.schedule) {
            is Schedule.Weekly -> if (s.slides) "Due · ${dayList(s.days)} · can slide" else "Due · ${dayList(s.days)} · deadline"
            else -> "Due every day"
        }
        UpcomingReason.PER_WEEK -> if (samePeriod) "$done of $needed done this week" else "$needed a week · new week"
        UpcomingReason.PER_MONTH -> if (samePeriod) "$done of $needed done this month" else "$needed a month · new month"
        UpcomingReason.ONE_OFF -> "One-off, still open"
    }

    private companion object {
        private val dated = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

        fun dayWord(d: LocalDate?, today: LocalDate): String = when (d) {
            null -> "earlier"
            today -> "today"
            today.minusDays(1) -> "yesterday"
            else -> d.format(dated)
        }

        fun dayList(days: Set<DayOfWeek>): String =
            days.sorted().joinToString(" & ") { it.getDisplayName(TextStyle.SHORT, Locale.US) }
    }
}
