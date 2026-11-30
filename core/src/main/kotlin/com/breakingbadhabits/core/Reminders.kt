package com.breakingbadhabits.core

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * What the two daily reminders say, and when they next fire. Pure, so the wording and the
 * "say nothing" cases are tested here rather than discovered on a lock screen.
 *
 * A reminder only ever carries quest counts. Budget and health figures never go into one.
 */
object Reminders {
    data class Message(val title: String, val body: String)

    const val DEFAULT_MORNING_MINUTES = 8 * 60
    const val DEFAULT_EVENING_MINUTES = 20 * 60

    /**
     * Quests still asking for something today: due, and neither skipped nor snoozed. A pause
     * day (sick, travelling) asks for nothing, so neither reminder speaks on one.
     */
    private fun open(day: DaySummary?): List<HabitDay> =
        if (day == null || day.paused) emptyList()
        else day.habits.filter { it.due && !it.skipped && !it.snoozed && !it.complete }

    private fun quests(n: Int) = if (n == 1) "1 quest" else "$n quests"

    /** Morning: today's quests are available. Nothing to do today means no notification. */
    fun morning(day: DaySummary?): Message? {
        val left = open(day).size
        if (left == 0) return null
        return Message("[SYSTEM] Daily quests available", "${quests(left)} today.")
    }

    /**
     * Evening: a warning before the day closes, sent only while something is still undone.
     * Heat is mentioned only when a miss tonight would actually add some; flexible quests
     * (N a week, one-offs, make-ups) can be left without penalty.
     */
    fun evening(day: DaySummary?): Message? {
        val left = open(day)
        if (left.isEmpty()) return null
        val atRisk = left.count { it.strict }
        val body = if (atRisk > 0) "Heat rises at midnight." else "No heat at stake tonight."
        return Message("[SYSTEM] ${quests(left.size)} left", body)
    }

    /**
     * Evening, with the stakes: the heat midnight would add and how many more quests keep the
     * level (or the banked shield). Reads the same numbers the replay will use tonight, so the
     * reminder can't promise something midnight won't do. Null when nothing is left.
     */
    fun evening(ledger: Ledger): Message? {
        val day = ledger.day(ledger.today)
        val left = open(day)
        if (left.isEmpty() || day == null) return null
        val title = "[SYSTEM] ${quests(left.size)} left"
        val share = day.doneShare
        val judged = day.heatJudged
        val safe = ledger.rules.safeShare
        // Occurrences still to finish to reach the safe line (no level lost tonight).
        val toSafe = if (share == null || judged == 0 || share >= safe - 1e-9) 0
            else kotlin.math.ceil((safe - share) * judged - 1e-9).toInt().coerceIn(1, left.size)
        val shieldCovers = toSafe > 0 && ledger.rules.shields && ledger.shields > 0
        val heat = ledger.pendingHeat
        val parts = mutableListOf<String>()
        when {
            shieldCovers -> parts += "Your shield covers tonight. Finish ${more(toSafe)} to keep it."
            toSafe > 0 -> parts += "Finish ${more(toSafe)} to keep your level."
        }
        if (heat > 0) parts.add(0, "+$heat heat at midnight.")
        if (parts.isEmpty()) parts += if (left.any { it.strict }) "Level is safe tonight." else "No heat at stake tonight."
        return Message(title, parts.joinToString(" "))
    }

    private fun more(n: Int) = if (n == 1) "1 more" else "$n more"

    private fun clamp(minutesOfDay: Int) = minutesOfDay.coerceIn(0, 24 * 60 - 1)

    /** The next moment strictly after [now] when the clock reads [minutesOfDay]. */
    fun nextFire(now: LocalDateTime, minutesOfDay: Int): LocalDateTime {
        val m = clamp(minutesOfDay)
        val todayAt = now.toLocalDate().atTime(LocalTime.of(m / 60, m % 60))
        return if (todayAt.isAfter(now)) todayAt else todayAt.plusDays(1)
    }

    /** How long to wait from [now] until [nextFire]. Always positive, at most 24 hours. */
    fun delayMillis(now: LocalDateTime, minutesOfDay: Int): Long =
        Duration.between(now, nextFire(now, minutesOfDay)).toMillis().coerceAtLeast(1)

    /** "8:00 AM" for a settings row. */
    fun timeLabel(minutesOfDay: Int): String {
        val m = clamp(minutesOfDay)
        val h24 = m / 60
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        return "%d:%02d %s".format(h12, m % 60, if (h24 < 12) "AM" else "PM")
    }
}
