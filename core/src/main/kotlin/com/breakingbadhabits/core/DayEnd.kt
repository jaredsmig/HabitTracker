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

    /** The local clock reading when [date] begins. It ends where the next day begins. */
    fun startOf(date: LocalDate, hour: Int): LocalDateTime = date.atTime(clamp(hour), 0)

    /** "midnight", "4am": for settings rows and sentences. */
    fun label(hour: Int): String = when (val h = clamp(hour)) {
        0 -> "midnight"
        else -> "${h}am"
    }
}
