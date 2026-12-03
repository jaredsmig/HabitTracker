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

    /**
     * A reminder for the newer notification styles: plain words, plus the counts that draw the
     * ring and bar ([done] of [total] quests asked of you today). [classic] is the same reminder
     * in the old "[SYSTEM]" wording, for the Classic style. Counts only, like every reminder.
     */
    data class Card(
        val title: String,
        val body: String,
        val done: Int,
        val total: Int,
        /** Midnight would add heat: the notification is tinted as a warning. */
        val urgent: Boolean,
        val classic: Message,
    )

    /** Done today, among quests asked of you today (skipped and snoozed ones are left out). */
    private fun doneToday(day: DaySummary): Int =
        if (day.paused) 0 else day.habits.count { it.due && it.complete }

    /** Morning card: null exactly when [morning] would say nothing. */
    fun morningCard(day: DaySummary?): Card? {
        val classic = morning(day) ?: return null
        val left = open(day).size
        val done = doneToday(day!!)
        val body = if (done == 0) "Nothing checked off yet." else "$done of ${done + left} done already."
        return Card("${quests(left)} today", body, done, done + left, urgent = false, classic = classic)
    }

    /** Evening card, with the same stakes as [evening]: null exactly when it would say nothing. */
    fun eveningCard(ledger: Ledger): Card? {
        val classic = evening(ledger) ?: return null
        val day = ledger.day(ledger.today)!!
        val left = open(day).size
        val done = doneToday(day)
        return Card(
            "${quests(left)} left today", classic.body, done, done + left,
            urgent = ledger.pendingHeat > 0, classic = classic,
        )
    }

    /** Made-up reminders for "Send a test notification" on a day with nothing left to remind about. */
    val sampleMorning = Card(
        "5 quests today", "2 of 7 done already.", 2, 7, urgent = false,
        classic = Message("[SYSTEM] Daily quests available", "5 quests today."),
    )
    val sampleEvening = Card(
        "3 quests left today", "+16 heat at midnight. Finish 2 more to keep your level.", 4, 7, urgent = true,
        classic = Message("[SYSTEM] 3 quests left", "+16 heat at midnight. Finish 2 more to keep your level."),
    )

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
