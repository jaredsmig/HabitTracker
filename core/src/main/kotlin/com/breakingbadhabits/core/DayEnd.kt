package com.breakingbadhabits.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * When a day ends. The owner picks an hour from midnight to 6am (4am by default): until then the
 * clock still belongs to the day before. A check-off, a snack, steps or a workout at 1am count
 * for the night before, and misses, heat and cooling are judged at that hour, not at midnight.
 */
object DayEnd {
    const val DEFAULT_HOUR = 4

    /** The hours that can be picked: 0 is midnight. */
    val HOURS = 0..6

    fun clamp(hour: Int): Int = hour.coerceIn(HOURS)

    /** The day [time] (a local clock reading) belongs to. */
    fun dateOf(time: LocalDateTime, hour: Int): LocalDate = time.minusHours(clamp(hour).toLong()).toLocalDate()

    /** The day [instant] belongs to, read on the clock of [zone]. */
    fun dateOf(instant: Instant, zone: ZoneId, hour: Int): LocalDate =
        dateOf(LocalDateTime.ofInstant(instant, zone), hour)

    /**
     * The day a nutrition entry belongs to. Cronometer sends an entry logged without a time
     * stamped at exactly 12:00am of the day it was logged for, so that stamp keeps its calendar
     * day; any other time follows [dateOf] (a real 1am snack counts for the night before).
     *
     * One exception, [writtenAt] (when the entry reached Health Connect): Cronometer's diary
     * turns to the new calendar day at midnight, but the game day only starts at [hour]. A
     * 12:00am stamp written after that midnight and before [hour] was logged during the night
     * before, so it counts there. Written at any other time, or not known: its calendar day.
     */
    fun nutritionDateOf(time: LocalDateTime, writtenAt: LocalDateTime?, hour: Int): LocalDate {
        if (time.toLocalTime() != java.time.LocalTime.MIDNIGHT) return dateOf(time, hour)
        val day = time.toLocalDate()
        val loggedBeforeTheDayStarted = writtenAt != null && writtenAt.toLocalDate() == day && dateOf(writtenAt, hour) != day
        return if (loggedBeforeTheDayStarted) day.minusDays(1) else day
    }

    fun nutritionDateOf(time: LocalDateTime, hour: Int): LocalDate = nutritionDateOf(time, null, hour)

    fun nutritionDateOf(instant: Instant, zone: ZoneId, hour: Int): LocalDate =
        nutritionDateOf(LocalDateTime.ofInstant(instant, zone), null, hour)

    fun nutritionDateOf(instant: Instant, writtenAt: Instant?, zone: ZoneId, hour: Int): LocalDate =
        nutritionDateOf(LocalDateTime.ofInstant(instant, zone), writtenAt?.let { LocalDateTime.ofInstant(it, zone) }, hour)

    /** The local clock reading when [date] begins. It ends where the next day begins. */
    fun startOf(date: LocalDate, hour: Int): LocalDateTime = date.atTime(clamp(hour), 0)

    /** "midnight", "4am": for settings rows and sentences. */
    fun label(hour: Int): String = when (val h = clamp(hour)) {
        0 -> "midnight"
        else -> "${h}am"
    }

    /** One hand check-in row: what was tapped for a quest on a day, and the clock minute of the last tap. */
    data class Tap(val habitId: Long, val date: LocalDate, val count: Int, val minute: Int?)

    /** What [carryBack] changes: rows to delete (habit id and date) and rows to write. */
    data class Moves(val remove: List<Pair<Long, LocalDate>>, val write: List<Tap>) {
        val isEmpty get() = remove.isEmpty() && write.isEmpty()
    }

    /**
     * The switch to a later day end, once: check-ins tapped after midnight but before [hour] by
     * the older app were filed under the new calendar day and belong to the night before. A
     * row's [Tap.minute] is its last tap, and only taps made on the day itself have one, so a
     * minute before [hour] means every tap in that row came after midnight. Only rows dated
     * [since] or later move, back one day, adding their count to a row already there.
     */
    fun carryBack(taps: List<Tap>, hour: Int, since: LocalDate): Moves {
        val cutoff = clamp(hour) * 60
        val key = { t: Tap -> t.habitId to t.date }
        val original = taps.associateBy(key)
        val result = LinkedHashMap(original)
        val late = taps.filter { t -> t.minute != null && t.minute < cutoff && !t.date.isBefore(since) }
            .sortedBy { it.date }
        for (t in late) {
            result.remove(key(t))
            val back = t.date.minusDays(1)
            val there = result[t.habitId to back]
            result[t.habitId to back] = there?.copy(count = there.count + t.count, minute = t.minute)
                ?: t.copy(date = back)
        }
        return Moves(
            remove = late.map(key).filter { it !in result },
            write = result.values.filter { original[key(it)] != it },
        )
    }
}
