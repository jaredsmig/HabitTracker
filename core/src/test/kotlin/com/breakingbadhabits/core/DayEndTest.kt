package com.breakingbadhabits.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Test
import org.junit.Assert.assertEquals

class DayEndTest {
    private val d = LocalDate.of(2026, 3, 10)

    @Test fun beforeTheHourIsTheNightBefore() {
        assertEquals(d.minusDays(1), DayEnd.dateOf(d.atTime(1, 0), 4))
        assertEquals(d.minusDays(1), DayEnd.dateOf(d.atTime(3, 59), 4))
    }

    @Test fun fromTheHourIsTheNewDay() {
        assertEquals(d, DayEnd.dateOf(d.atTime(4, 0), 4))
        assertEquals(d, DayEnd.dateOf(d.atTime(23, 59), 4))
    }

    @Test fun midnightIsTheCalendarDay() {
        assertEquals(d, DayEnd.dateOf(d.atTime(0, 0), 0))
        assertEquals(d.minusDays(1), DayEnd.dateOf(LocalDateTime.of(2026, 3, 9, 23, 59), 0))
    }

    @Test fun hoursOutsideTheRangeAreClamped() {
        assertEquals(d.minusDays(1), DayEnd.dateOf(d.atTime(5, 0), 9)) // read as 6am
        assertEquals(d, DayEnd.dateOf(d.atTime(0, 0), -3)) // read as midnight
    }

    @Test fun instantsUseTheZone() {
        val oneAm = d.atTime(1, 0).toInstant(ZoneOffset.UTC)
        assertEquals(d.minusDays(1), DayEnd.dateOf(oneAm, ZoneOffset.UTC, 4))
        assertEquals(d, DayEnd.dateOf(oneAm, ZoneOffset.ofHours(4), 4)) // 5am there
    }

    @Test fun startAndLabel() {
        assertEquals(d.atTime(4, 0), DayEnd.startOf(d, 4))
        assertEquals("midnight", DayEnd.label(0))
        assertEquals("4am", DayEnd.label(4))
    }
}
