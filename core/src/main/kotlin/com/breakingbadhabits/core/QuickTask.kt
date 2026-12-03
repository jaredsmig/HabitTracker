package com.breakingbadhabits.core

import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * One-off tasks added from Today's quick add: the rules and labels around a due date that live
 * outside the replay. The penalty itself is in [Ledger].
 */
object QuickTask {
    /** A dated one-off shows on Today (and in Coming up) from this many days before it's due. */
    const val LEAD_DAYS = 7L

    fun isOverdue(due: LocalDate, today: LocalDate): Boolean = today.isAfter(due)

    /** "Due today", "Due tomorrow", "Due Fri", "Due Dec 18", "Overdue · 3 days". */
    fun dueLabel(due: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, due)
        return when {
            days < 0 -> "Overdue · ${-days} day" + if (days == -1L) "" else "s"
            days == 0L -> "Due today"
            days == 1L -> "Due tomorrow"
            days <= 6 -> "Due " + due.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            else -> "Due " + due.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + due.dayOfMonth
        }
    }

    /**
     * One-offs first: dated ones by due date (most overdue first), then undated ones, then
     * everything else. Each part keeps the order it came in.
     */
    fun <T> pinOneOffs(items: List<T>, oneOff: (T) -> Boolean, dueOn: (T) -> LocalDate?): List<T> {
        val (ones, rest) = items.partition(oneOff)
        val (dated, undated) = ones.partition { dueOn(it) != null }
        return dated.sortedBy { dueOn(it) } + undated + rest
    }
}
