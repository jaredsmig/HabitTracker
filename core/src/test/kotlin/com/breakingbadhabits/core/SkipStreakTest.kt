package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** One free skip a week per quest; a second in the week, or two in a row, resets the streak. */
class SkipStreakTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private fun d(n: Long) = mon.plusDays(n)

    private fun habit(id: Long = 1, schedule: Schedule = Schedule.Daily) =
        Habit(id, "h$id", "•", schedule, createdOn = mon)

    private fun done(vararg days: Long) = days.map { Checkin(1, d(it), 1) }
    private fun skipped(vararg days: Long) = days.map { DayMark(1, d(it), MarkKind.SKIP) }

    private fun ledger(
        checkins: List<Checkin>,
        marks: List<DayMark>,
        today: LocalDate,
        schedule: Schedule = Schedule.Daily,
        paused: Set<LocalDate> = emptySet(),
    ) = Ledger.compute(listOf(habit(schedule = schedule)), checkins, emptyMap(), mon, today, marks, paused = paused)

    private fun Ledger.row(date: LocalDate) = day(date)!!.habits.single()

    @Test fun `the week's first skip holds the streak`() {
        val l = ledger(done(0, 1, 3), skipped(2), today = d(3))
        assertEquals(2, l.row(d(2)).streak)
        assertFalse(l.row(d(2)).skipBrokeStreak)
        assertEquals(3, l.streaks[1L])
    }

    @Test fun `a second skip in the same week resets the streak`() {
        val l = ledger(done(0, 2, 3, 5), skipped(1, 4), today = d(5))
        assertEquals(1, l.row(d(1)).streak)
        assertEquals(0, l.row(d(4)).streak)
        assertTrue(l.row(d(4)).skipBrokeStreak)
        assertEquals(1, l.streaks[1L])
    }

    @Test fun `two skips in a row reset the streak, even across a week`() {
        // Sunday then Monday: each is the first of its week, but they're back to back.
        val l = ledger(done(0, 1, 2, 3, 4, 5, 8), skipped(6, 7), today = d(8))
        assertEquals(6, l.row(d(6)).streak)
        assertEquals(0, l.row(d(7)).streak)
        assertEquals(1, l.streaks[1L])
    }

    @Test fun `a new week gives the free skip back`() {
        val l = ledger(done(0, 1, 3, 4, 5, 6, 7, 8, 10), skipped(2, 9), today = d(10))
        assertEquals(9, l.streaks[1L])
    }

    @Test fun `on a set-days quest, skipping two due days in a row resets it`() {
        // Mondays and Fridays: skip Friday, then the next Monday.
        val s = Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
        val l = ledger(done(0, 11), skipped(4, 7), today = d(11), schedule = s)
        assertEquals(1, l.row(d(4)).streak)
        assertEquals(0, l.row(d(7)).streak)
        assertEquals(1, l.streaks[1L])
    }

    @Test fun `skipping today shows the reset at once`() {
        val l = ledger(done(0, 1), skipped(2, 3), today = d(3))
        assertEquals(0, l.row(d(3)).streak)
        assertTrue(l.row(d(3)).skipBrokeStreak)
    }

    @Test fun `a skip on a paused day neither resets nor uses up the free skip`() {
        val l = ledger(done(0, 1, 3, 5), skipped(2, 4), today = d(5), paused = setOf(d(2)))
        assertEquals(2, l.row(d(2)).streak)
        assertFalse(l.row(d(2)).skipBrokeStreak)
        // Thursday's skip is the week's first that counts, and Wednesday's doesn't make it back to back.
        assertEquals(3, l.row(d(4)).streak)
        assertEquals(4, l.streaks[1L])
    }

    @Test fun `the skip preview says when it would reset the streak`() {
        val replay = Replay(listOf(habit()), done(0, 1), emptyMap(), mon, d(3), skipped(2))
        val base = replay.run()
        val p = WhatIf.preview(replay, base, base.row(d(3)), d(3), canCheck = true, canSkip = true, canSnooze = false)
        assertEquals(2, p.skip!!.streakLost)
        assertEquals(0, p.done!!.streakLost)
    }
}
