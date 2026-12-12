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
        assertEquals(d, DayEnd.nutritionDateOf(d.atTime(0, 0)))
        assertEquals(d, DayEnd.nutritionDateOf(d.atTime(8, 0)))
        assertEquals(d, DayEnd.nutritionDateOf(d.atTime(23, 59)))
    }

    @Test fun aNutritionEntryAfterMidnightButBeforeTheDayEndKeepsCronometersDay() {
        // A vitamin on Cronometer's diary for the 11th, timed 12:33am: Cronometer already filed
        // it under the 11th, so the 4am day end must not move it back to the 10th.
        val diaryDay = LocalDate.of(2026, 12, 11)
        assertEquals(diaryDay, DayEnd.nutritionDateOf(diaryDay.atTime(0, 33)))
        assertEquals(diaryDay, DayEnd.nutritionDateOf(diaryDay.atTime(3, 59)))
        // The same clock reading is still the night before for everything else.
        assertEquals(diaryDay.minusDays(1), DayEnd.dateOf(diaryDay.atTime(0, 33), 4))
        // Read from an instant on the phone's clock, too.
        val zone = ZoneOffset.ofHours(-5)
        assertEquals(diaryDay, DayEnd.nutritionDateOf(diaryDay.atTime(0, 33).atZone(zone).toInstant(), zone))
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
