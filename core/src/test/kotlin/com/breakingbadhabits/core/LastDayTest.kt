package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** A can-slide quest on the day before its next one is due: Skip only, and the miss that follows if left. */
class LastDayTest {
    private val wed = LocalDate.of(2026, 12, 16) // a Wednesday
    private val tue = wed.plusDays(6)
    private val nextWed = wed.plusDays(7)
    private val laundry = Habit(1, "Laundry", "•", Schedule.Weekly(setOf(DayOfWeek.WEDNESDAY), slides = true), createdOn = wed)
    private val daily = Habit(2, "Daily", "•", Schedule.Daily, createdOn = wed)

    private fun ledger(
        today: LocalDate,
        marks: List<DayMark> = emptyList(),
        habit: Habit = laundry,
        paused: Set<LocalDate> = emptySet(),
        checkins: List<Checkin> = emptyList(),
    ): Ledger {
        val dailyDone = generateSequence(wed) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map { Checkin(2, it, 1) }
        return Ledger.compute(listOf(habit, daily), checkins + dailyDone, emptyMap(), wed, today, marks, paused = paused)
    }

    private fun Ledger.laundry(date: LocalDate) = day(date)!!.habits.single { it.habit.id == 1L }

    @Test fun `the last day offers skip but no snooze`() {
        val row = ledger(tue).laundry(tue)
        assertTrue(row.lastDay)
        assertTrue(row.canSkip)
        assertFalse(row.canSnooze)
    }

    @Test fun `every earlier day can still be snoozed`() {
        (0L..5L).forEach {
            val row = ledger(wed.plusDays(it)).laundry(wed.plusDays(it))
            assertFalse(row.lastDay)
            assertTrue(row.canSnooze)
        }
    }

    @Test fun `a due day right before the next one is a last day too`() {
        val twoDays = laundry.copy(schedule = Schedule.Weekly(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY), slides = true))
        val row = ledger(wed, habit = twoDays).laundry(wed)
        assertNull(row.lateFor)
        assertTrue(row.lastDay)
        assertFalse(row.canSnooze)
    }

    @Test fun `done on the last day is not a last day any more`() {
        assertFalse(ledger(tue, checkins = listOf(Checkin(1, tue, 1))).laundry(tue).lastDay)
    }

    @Test fun `no miss is coming when the next due day is paused, so snooze stays`() {
        val row = ledger(tue, paused = setOf(nextWed)).laundry(tue)
        assertFalse(row.lastDay)
        assertTrue(row.canSnooze)
        assertEquals(0, ledger(nextWed.plusDays(1), paused = setOf(nextWed)).day(nextWed)!!.heatMisses)
    }

    @Test fun `a snooze stored on the last day is still one miss on the next due day`() {
        val snoozed = listOf(DayMark(1, tue, MarkKind.SNOOZE))
        val eve = ledger(tue, snoozed).laundry(tue)
        assertTrue(eve.snoozed)
        assertTrue(eve.lastDay)
        for (marks in listOf(emptyList(), snoozed)) {
            val l = ledger(nextWed.plusDays(1), marks)
            assertEquals(0, l.day(tue)!!.heatMisses)
            // The old one is the miss; the fresh one slides. With the daily done: one of two.
            assertEquals(1, l.day(nextWed)!!.heatMissedBy[1L])
            assertEquals(2, l.day(nextWed)!!.heatJudged)
            assertEquals(50L, l.day(nextWed)!!.xp)
            assertEquals(20, l.audit.single { it.date == nextWed }.heatAdded)
        }
    }

    @Test fun `skipping on the last day settles it, with no miss the next day`() {
        val l = ledger(nextWed.plusDays(1), listOf(DayMark(1, tue, MarkKind.SKIP)))
        assertEquals(1, l.day(tue)!!.heatSkips)
        assertEquals(0, l.day(nextWed)!!.heatMisses)
        assertEquals(120L, l.day(nextWed)!!.xp)
    }
}
