package com.breakingbadhabits.app.util

import com.breakingbadhabits.core.DayEnd
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * "Today" for the whole app: the day ends at the hour picked in Settings → Game rules (4am by
 * default, see core [DayEnd]), so at 1am it is still yesterday. Use [today] wherever the app
 * used to ask the calendar. [com.breakingbadhabits.app.BbhApp] sets the hour at start and
 * whenever it changes in Settings.
 */
object GameClock {
    private val _hour = MutableStateFlow(DayEnd.DEFAULT_HOUR)

    /** The day-end hour, for flows that must work things out again when it changes. */
    val hour: StateFlow<Int> = _hour.asStateFlow()

    val dayEndHour: Int get() = _hour.value

    fun setHour(hour: Int) {
        _hour.value = DayEnd.clamp(hour)
    }

    fun today(): LocalDate = DayEnd.dateOf(LocalDateTime.now(), dayEndHour)

    /** The day [instant] belongs to on the phone's clock. */
    fun dateOf(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        DayEnd.dateOf(instant, zone, dayEndHour)

    /**
     * The day a nutrition entry belongs to: like [dateOf], but a 12:00am stamp keeps its calendar
     * day, unless it was written between midnight and the day end (see core [DayEnd.nutritionDateOf]).
     */
    fun nutritionDateOf(instant: Instant, writtenAt: Instant?, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        DayEnd.nutritionDateOf(instant, writtenAt, zone, dayEndHour)

    /** When [date] begins, on the phone's clock. */
    fun startOf(date: LocalDate): LocalDateTime = DayEnd.startOf(date, dayEndHour)
}
