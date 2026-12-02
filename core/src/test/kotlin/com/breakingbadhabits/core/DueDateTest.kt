package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** One-offs with a due date: hidden until close, then a growing miss once due. */
class DueDateTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday

    private fun task(due: LocalDate?, createdOn: LocalDate = mon, archived: Boolean = false) =
        Habit(1, "Buy a thing", "🛒", Schedule.UntilDone, createdOn = createdOn, archived = archived, dueOn = due)

    private val daily = Habit(2, "Daily", "•", Schedule.Daily, createdOn = mon)

    /** The daily quest done every day up to [today], so each day has a size. */
    private fun dailyDone(today: LocalDate) =
        generateSequence(mon) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map { Checkin(2, it, 1) }.toList()

    private fun ledger(
        task: Habit,
        today: LocalDate,
        extra: List<Checkin> = emptyList(),
        marks: List<DayMark> = emptyList(),
        paused: Set<LocalDate> = emptySet(),
    ) = Ledger.compute(listOf(task, daily), dailyDone(today) + extra, emptyMap(), mon, today,
        marks = marks, paused = paused)

    private fun Ledger.judged(d: LocalDate) = day(d)!!.heatJudgedBy[1L]
    private fun Ledger.row(d: LocalDate) = day(d)!!.habits.firstOrNull { it.habit.id == 1L }

    @Test fun `no due date is never judged`() {
        val l = ledger(task(null), today = mon.plusDays(6))
        (0L..6L).forEach { assertNull(l.judged(mon.plusDays(it))) }
        assertEquals(0, l.day(mon.plusDays(3))!!.heatMisses)
    }

    @Test fun `before the due date it costs nothing`() {
        val l = ledger(task(mon.plusDays(3)), today = mon.plusDays(3))
        (0L..2L).forEach { assertNull(l.judged(mon.plusDays(it))) }
    }

    @Test fun `due day undone is one miss`() {
        val l = ledger(task(mon), today = mon.plusDays(1))
        assertEquals(1, l.judged(mon))
        assertEquals(1, l.day(mon)!!.heatMisses)
    }

    @Test fun `each later day adds one more miss`() {
        val l = ledger(task(mon), today = mon.plusDays(3))
        (0L..3L).forEach {
            assertEquals(it.toInt() + 1, l.judged(mon.plusDays(it)))
            assertEquals(it.toInt() + 1, l.day(mon.plusDays(it))!!.heatMisses)
        }
    }

    @Test fun `a pause day is not judged and does not grow the count`() {
        val l = ledger(task(mon), today = mon.plusDays(2), paused = setOf(mon.plusDays(1)))
        assertEquals(0, l.day(mon.plusDays(1))!!.heatJudged)
        assertEquals(2, l.judged(mon.plusDays(2)))
    }

    @Test fun `done late stops it`() {
        val l = ledger(task(mon), today = mon.plusDays(4), extra = listOf(Checkin(1, mon.plusDays(2), 1)))
        assertEquals(1, l.judged(mon.plusDays(2)))
        assertEquals(0, l.day(mon.plusDays(2))!!.heatMisses)
        assertNull(l.judged(mon.plusDays(3)))
        assertNull(l.row(mon.plusDays(4)))
    }

    @Test fun `done early is not judged`() {
        val l = ledger(task(mon.plusDays(3)), today = mon.plusDays(5), extra = listOf(Checkin(1, mon, 1)))
        (0L..5L).forEach { assertNull(l.judged(mon.plusDays(it))) }
    }

    @Test fun `archived is never judged`() {
        val l = ledger(task(mon, archived = true), today = mon.plusDays(3))
        (0L..3L).forEach { assertNull(l.judged(mon.plusDays(it))) }
    }

    @Test fun `a snooze mark does not dodge it`() {
        val l = ledger(task(mon), today = mon.plusDays(2),
            marks = listOf(DayMark(1, mon.plusDays(1), MarkKind.SNOOZE)))
        assertEquals(2, l.judged(mon.plusDays(1)))
        assertFalse(l.row(mon.plusDays(1))!!.snoozed)
    }

    @Test fun `due before it was created counts from the day it was created`() {
        val l = ledger(task(mon, createdOn = mon.plusDays(2)), today = mon.plusDays(3))
        assertEquals(1, l.judged(mon.plusDays(2)))
        assertEquals(2, l.judged(mon.plusDays(3)))
    }

    @Test fun `hidden until seven days before the due date`() {
        val l = ledger(task(mon.plusDays(10)), today = mon.plusDays(3))
        assertNull(l.row(mon.plusDays(2)))
        assertTrue(l.row(mon.plusDays(3))!!.due)
    }

    @Test fun `checked off early on a hidden day still shows as done`() {
        val l = ledger(task(mon.plusDays(10)), today = mon.plusDays(2), extra = listOf(Checkin(1, mon.plusDays(1), 1)))
        assertTrue(l.row(mon.plusDays(1))!!.complete)
        assertNull(l.judged(mon.plusDays(1)))
        assertNull(l.row(mon.plusDays(2)))
    }

    @Test fun `coming up lists it from seven days before`() {
        val t = task(mon.plusDays(10))
        val l = ledger(t, today = mon)
        assertTrue(l.upcoming(mon.plusDays(2), listOf(t, daily)).none { it.habit.id == 1L })
        assertTrue(l.upcoming(mon.plusDays(3), listOf(t, daily)).any { it.habit.id == 1L && it.reason == UpcomingReason.ONE_OFF })
    }

    @Test fun `snooze works before the due date and not from it`() {
        val l = ledger(task(mon.plusDays(5)), today = mon.plusDays(5),
            marks = listOf(DayMark(1, mon.plusDays(1), MarkKind.SNOOZE)))
        assertTrue(l.row(mon.plusDays(1))!!.snoozed)
        assertNull(l.judged(mon.plusDays(1)))
        assertTrue(l.row(mon)!!.canSnooze)
        assertFalse(l.row(mon.plusDays(5))!!.canSnooze)
    }

    @Test fun `an undated one-off can be snoozed`() {
        val l = ledger(task(null), today = mon)
        assertTrue(l.row(mon)!!.canSnooze)
    }

    @Test fun `a paused due day doesn't count as the first miss`() {
        val l = ledger(task(mon), today = mon.plusDays(1), paused = setOf(mon))
        assertEquals(0, l.day(mon)!!.heatJudged)
        assertEquals(1, l.judged(mon.plusDays(1)))
    }

    @Test fun `a future day doesn't list a far-off one-off`() {
        val t = task(mon.plusDays(20))
        val l = ledger(t, today = mon)
        assertTrue(l.habitsOn(mon.plusDays(1), listOf(t, daily)).none { it.habit.id == 1L })
        assertTrue(l.habitsOn(mon.plusDays(13), listOf(t, daily)).any { it.habit.id == 1L })
    }

    @Test fun `knows when a one-off is finished`() {
        assertFalse(ledger(task(mon.plusDays(20)), today = mon).isFinished(1))
        assertTrue(ledger(task(mon.plusDays(20)), today = mon, extra = listOf(Checkin(1, mon, 1))).isFinished(1))
    }

    @Test fun `an overdue one-off spoils a perfect day and builds heat`() {
        val l = ledger(task(mon), today = mon.plusDays(1))
        assertFalse(l.day(mon)!!.perfect)
        assertTrue(l.heat > 0)
    }
}
