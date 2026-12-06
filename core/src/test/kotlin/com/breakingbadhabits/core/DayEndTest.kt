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

    @Test fun aNutritionEntryStampedAtMidnightKeepsItsCalendarDay() {
        // Cronometer stamps an entry with no time at 12:00am of the day it was logged for.
        assertEquals(d, DayEnd.nutritionDateOf(d.atTime(0, 0), 4))
        // A real after-midnight snack still counts for the night before.
        assertEquals(d.minusDays(1), DayEnd.nutritionDateOf(d.atTime(0, 1), 4))
        assertEquals(d.minusDays(1), DayEnd.nutritionDateOf(d.atTime(1, 30), 4))
        assertEquals(d, DayEnd.nutritionDateOf(d.atTime(8, 0), 4))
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

    private fun tap(habit: Long, date: LocalDate, count: Int = 1, minute: Int? = null) = DayEnd.Tap(habit, date, count, minute)

    @Test fun lateTapsMoveBackADay() {
        val m = DayEnd.carryBack(listOf(tap(1, d, minute = 60)), 4, d.minusDays(1))
        assertEquals(listOf(1L to d), m.remove)
        assertEquals(listOf(tap(1, d.minusDays(1), minute = 60)), m.write)
    }

    @Test fun lateTapsAddToTheNightBefore() {
        val m = DayEnd.carryBack(listOf(tap(1, d.minusDays(1), 1, 8 * 60), tap(1, d, 1, 30)), 4, d.minusDays(1))
        assertEquals(listOf(1L to d), m.remove)
        assertEquals(listOf(tap(1, d.minusDays(1), 2, 30)), m.write)
    }

    @Test fun daytimeEditedAndOlderTapsStay() {
        val m = DayEnd.carryBack(
            listOf(tap(1, d, minute = 4 * 60), tap(2, d, minute = null), tap(3, d.minusDays(2), minute = 60)),
            4, d.minusDays(1),
        )
        assertEquals(true, m.isEmpty)
    }

    @Test fun nightsInARowEachMoveOnce() {
        val m = DayEnd.carryBack(listOf(tap(1, d, minute = 60), tap(1, d.minusDays(1), minute = 90)), 4, d.minusDays(1))
        assertEquals(listOf(1L to d), m.remove)
        assertEquals(setOf(tap(1, d.minusDays(1), minute = 60), tap(1, d.minusDays(2), minute = 90)), m.write.toSet())
    }

    @Test fun midnightMovesNothing() {
        assertEquals(true, DayEnd.carryBack(listOf(tap(1, d, minute = 60)), 0, d.minusDays(1)).isEmpty)
    }
}
