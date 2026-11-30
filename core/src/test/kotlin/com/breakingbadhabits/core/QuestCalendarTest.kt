package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class QuestCalendarTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private fun day(n: Long) = mon.plusDays(n)

    private fun habit(id: Long, schedule: Schedule = Schedule.Daily, createdOn: LocalDate = mon) =
        Habit(id, "h$id", "•", schedule, createdOn = createdOn)

    @Test fun `a month is laid out Monday first with blanks for the neighbouring months`() {
        val h = habit(1)
        val l = Ledger.compute(listOf(h), listOf(Checkin(1, mon, 1)), emptyMap(), mon, day(2))
        val nov = QuestCalendar.month(l.days, 1, l.today, YearMonth.of(2026, 11))
        // November 2026 starts on a Sunday: six rows, the first holding only the 1st.
        assertEquals(6, nov.weeks.size)
        assertTrue(nov.weeks.all { it.size == 7 })
        assertTrue(nov.weeks.first().take(6).all { it == null })
        assertEquals(LocalDate.of(2026, 11, 1), nov.weeks.first()[6]!!.first)
        assertEquals(30, nov.weeks.flatten().count { it != null })
        // Same states as the five-week strip.
        val states = nov.weeks.flatten().filterNotNull().toMap()
        assertEquals(QuestDayState.DONE, states[mon])
        assertEquals(QuestDayState.MISSED, states[day(1)])
        assertEquals(QuestDayState.OPEN, states[day(2)])
        assertEquals(QuestDayState.FUTURE, states[day(3)])
        assertEquals(QuestDayState.NOT_DUE, states[mon.minusDays(1)])
    }

    @Test fun `months run newest first from the quest's first day to today`() {
        val h = habit(1, createdOn = LocalDate.of(2026, 9, 20))
        val today = LocalDate.of(2026, 11, 30)
        val l = Ledger.compute(listOf(h), emptyList(), emptyMap(), LocalDate.of(2026, 9, 1), today)
        // Tracking began on the 1st, but the quest only exists from the 20th.
        assertEquals(LocalDate.of(2026, 9, 20), QuestCalendar.firstDay(l.days, 1))
        val months = QuestCalendar.months(l, 1, fallbackFrom = today)
        assertEquals(listOf(YearMonth.of(2026, 11), YearMonth.of(2026, 10), YearMonth.of(2026, 9)), months.map { it.month })
        assertNull(QuestCalendar.firstDay(l.days, 99))
    }

    @Test fun `completion rate counts done days against owed days`() {
        val h = habit(1)
        val l = Ledger.compute(
            listOf(h),
            checkins = listOf(Checkin(1, day(0), 1), Checkin(1, day(2), 1), Checkin(1, day(5), 1)),
            health = emptyMap(), since = mon, today = day(5),
            marks = listOf(DayMark(1, day(1), MarkKind.SKIP), DayMark(1, day(3), MarkKind.SNOOZE)),
            rules = PenaltyRules.FORGIVING,
        )
        // Day 0 done, 1 skipped, 2 done, 3 snoozed (owed on day 4 instead), 4 missed, 5 (today) done.
        val r = QuestCalendar.rate(l, h, 30)
        assertEquals(3, r.done)
        assertEquals(5, r.owed)
        assertEquals(60, r.percent)
        // The window is honoured: only today.
        assertEquals(QuestCalendar.Rate(1, 1, false), QuestCalendar.rate(l, h, 1))
    }

    @Test fun `today still to do isn't counted against the rate`() {
        val h = habit(1)
        val l = Ledger.compute(listOf(h), listOf(Checkin(1, mon, 1)), emptyMap(), mon, day(1))
        val r = QuestCalendar.rate(l, h, 30)
        assertEquals(1, r.done)
        assertEquals(1, r.owed)
        assertEquals(100, r.percent)
    }

    @Test fun `a flexible quest has a count but no percentage`() {
        val h = habit(1, Schedule.TimesPerWeek(3))
        val l = Ledger.compute(listOf(h), listOf(Checkin(1, mon, 1), Checkin(1, day(2), 1)), emptyMap(), mon, day(3))
        val r = QuestCalendar.rate(l, h, 30)
        assertTrue(r.flexible)
        assertEquals(2, r.done)
        assertNull(r.percent)
    }

    @Test fun `nothing owed has no percentage`() {
        val h = habit(1)
        val l = Ledger.compute(listOf(h), emptyList(), emptyMap(), mon, mon)
        assertNull(QuestCalendar.rate(l, h, 30).percent)
    }
}
