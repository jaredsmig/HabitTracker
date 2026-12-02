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

    private const val DEFAULT_ICON = "✅"

    /** Words a name starts a word with, and the icon they pick. First match wins. */
    private val guesses: List<Pair<List<String>, String>> = listOf(
        listOf("buy", "shop", "order", "pick up") to "🛒",
        listOf("gift", "present", "birthday") to "🎁",
        listOf("call", "phone", "text") to "📞",
        listOf("email", "mail", "send") to "✉️",
        listOf("pay", "bill", "rent") to "💳",
        listOf("doctor", "dentist", "appointment", "pharmacy") to "🩺",
        listOf("book", "schedule", "reserve") to "📅",
        listOf("clean", "tidy", "wash") to "🧹",
        listOf("fix", "repair") to "🔧",
    )

    /** The icon grid in quick add: every guess first, then common extras. */
    val ICONS: List<String> = (listOf(DEFAULT_ICON) + guesses.map { it.second } + listOf(
        "📝", "📦", "🏠", "🚗", "✈️", "💊", "🐶", "🌱", "🍽️", "🧺", "💻", "📚",
        "💡", "🎉", "❤️", "⭐", "🔑", "🏦", "🧾", "👕", "✂️",
    )).distinct()

    /** An icon from the task's name ("Buy contacts" → 🛒), or ✅ when nothing matches. */
    fun guessIcon(name: String): String {
        val text = " " + name.lowercase(Locale.ROOT).trim().replace(Regex("\\s+"), " ")
        return guesses.firstOrNull { (words, _) -> words.any { text.contains(" $it") } }?.second ?: DEFAULT_ICON
    }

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
