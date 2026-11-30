package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** What a future day will ask for ([Ledger.upcoming]). Made-up quests only. */
class UpcomingTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private fun day(n: Long): LocalDate = mon.plusDays(n)

    private fun habit(id: Long, schedule: Schedule, order: Int = id.toInt()) =
        Habit(id, "h$id", "•", schedule, createdOn = mon, sortOrder = order)

    private fun ledger(
        habits: List<Habit>,
        today: LocalDate,
        checkins: List<Checkin> = emptyList(),
        marks: List<DayMark> = emptyList(),
        paused: Set<LocalDate> = emptySet(),
    ) = Ledger.compute(habits, checkins, emptyMap(), mon, today, marks, paused = paused)

    private fun Ledger.reasons(date: LocalDate, habits: List<Habit>) =
        upcoming(date, habits).associate { it.habit.id to it.reason }

    @Test fun `today and earlier have no upcoming list`() {
        val habits = listOf(habit(1, Schedule.Daily))
        val l = ledger(habits, today = day(2))
        assertTrue(l.upcoming(day(2), habits).isEmpty())
        assertTrue(l.upcoming(day(1), habits).isEmpty())
    }

    @Test fun `quests due by schedule show on their days only`() {
        val habits = listOf(
            habit(1, Schedule.Daily),
            habit(2, Schedule.Weekly(setOf(DayOfWeek.THURSDAY))),
        )
        val l = ledger(habits, today = mon)
        assertEquals(mapOf(1L to UpcomingReason.DUE), l.reasons(day(1), habits))
        assertEquals(mapOf(1L to UpcomingReason.DUE, 2L to UpcomingReason.DUE), l.reasons(day(3), habits))
        assertEquals("Due · Thu · deadline", l.upcoming(day(3), habits).first { it.habit.id == 2L }.describe(mon))
    }

    @Test fun `a deadline moved to tomorrow shows on tomorrow as moved from today`() {
        val garbage = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        val l = ledger(listOf(garbage), today = mon, marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)))
        val tomorrow = l.upcoming(day(1), listOf(garbage)).single()
        assertEquals(UpcomingReason.MOVED, tomorrow.reason)
        assertEquals(mon, tomorrow.from)
        assertEquals(1, tomorrow.owed)
        assertEquals("Moved from today", tomorrow.describe(mon))
        // Only tomorrow carries it; the day after has nothing.
        assertTrue(l.upcoming(day(2), listOf(garbage)).isEmpty())
    }

    @Test fun `a moved quest that is also due tomorrow is owed twice and listed first`() {
        val habits = listOf(
            habit(1, Schedule.Daily, order = 0),
            habit(2, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)), order = 1),
        )
        val l = ledger(habits, today = mon, marks = listOf(DayMark(2, mon, MarkKind.SNOOZE)))
        val list = l.upcoming(day(1), habits)
        assertEquals(listOf(2L, 1L), list.map { it.habit.id })
        assertEquals(2, list.first().owed)
        assertEquals("Moved from today · owed twice", list.first().describe(mon))
    }

    @Test fun `a sliding quest left undone today shows as still sliding until its next day`() {
        val laundry = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), slides = true))
        val l = ledger(listOf(laundry), today = mon)
        listOf(day(1), day(2)).forEach { d ->
            val q = l.upcoming(d, listOf(laundry)).single()
            assertEquals(UpcomingReason.SLIDING, q.reason)
            assertEquals(mon, q.from)
        }
        assertEquals("Still sliding from today, if not done today", l.upcoming(day(1), listOf(laundry)).single().describe(mon))
        // Thursday is its next day: due again, not sliding.
        assertEquals(UpcomingReason.DUE, l.upcoming(day(3), listOf(laundry)).single().reason)
        // Past Thursday it's a new window, which depends on Thursday: not shown.
        assertTrue(l.upcoming(day(4), listOf(laundry)).isEmpty())
    }

    @Test fun `an older slide shows with the day it slides from`() {
        val laundry = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), slides = true))
        val l = ledger(listOf(laundry), today = day(1))
        val q = l.upcoming(day(2), listOf(laundry)).single()
        assertEquals(UpcomingReason.SLIDING, q.reason)
        assertEquals(mon, q.from)
        assertEquals("Still sliding from yesterday", q.describe(day(1)))
    }

    @Test fun `a sliding quest done, skipped or paused today doesn't slide on`() {
        val laundry = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), slides = true))
        val done = ledger(listOf(laundry), today = mon, checkins = listOf(Checkin(1, mon, 1)))
        assertTrue(done.upcoming(day(1), listOf(laundry)).isEmpty())
        val skipped = ledger(listOf(laundry), today = mon, marks = listOf(DayMark(1, mon, MarkKind.SKIP)))
        assertTrue(skipped.upcoming(day(1), listOf(laundry)).isEmpty())
        val paused = ledger(listOf(laundry), today = mon, paused = setOf(mon))
        assertTrue(paused.upcoming(day(1), listOf(laundry)).isEmpty())
        // Done on a later day: the window closes.
        val late = ledger(listOf(laundry), today = day(1), checkins = listOf(Checkin(1, day(1), 1)))
        assertTrue(late.upcoming(day(2), listOf(laundry)).isEmpty())
    }

    @Test fun `a snoozed sliding quest is only hidden today and still slides on`() {
        val laundry = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), slides = true))
        val l = ledger(listOf(laundry), today = mon, marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)))
        assertEquals(UpcomingReason.SLIDING, l.upcoming(day(1), listOf(laundry)).single().reason)
    }

    @Test fun `n a week quests show while the week is short, and reset next week`() {
        val gym = habit(1, Schedule.TimesPerWeek(2))
        val oneDone = ledger(listOf(gym), today = mon, checkins = listOf(Checkin(1, mon, 1)))
        val q = oneDone.upcoming(day(1), listOf(gym)).single()
        assertEquals(UpcomingReason.PER_WEEK, q.reason)
        assertEquals(1, q.done)
        assertEquals(2, q.needed)
        assertEquals("1 of 2 done this week", q.describe(mon))
        val nextWeek = oneDone.upcoming(day(7), listOf(gym)).single()
        assertEquals(0, nextWeek.done)
        assertEquals("2 a week · new week", nextWeek.describe(mon))

        val met = ledger(listOf(gym), today = day(1), checkins = listOf(Checkin(1, mon, 1), Checkin(1, day(1), 1)))
        assertTrue(met.upcoming(day(2), listOf(gym)).isEmpty())
        assertEquals(1, met.upcoming(day(7), listOf(gym)).size)
    }

    @Test fun `n a month quests show while the month is short`() {
        val bills = habit(1, Schedule.TimesPerMonth(1))
        val open = ledger(listOf(bills), today = mon)
        assertEquals("0 of 1 done this month", open.upcoming(day(1), listOf(bills)).single().describe(mon))
        val done = ledger(listOf(bills), today = mon, checkins = listOf(Checkin(1, mon, 1)))
        assertTrue(done.upcoming(day(1), listOf(bills)).isEmpty())
        // December is a new month.
        assertEquals(UpcomingReason.PER_MONTH, done.upcoming(LocalDate.of(2026, 12, 1), listOf(bills)).single().reason)
    }

    @Test fun `open one-offs show, finished ones don't`() {
        val habits = listOf(habit(1, Schedule.UntilDone), habit(2, Schedule.UntilDone))
        val l = ledger(habits, today = mon, checkins = listOf(Checkin(2, mon, 1)))
        assertEquals(mapOf(1L to UpcomingReason.ONE_OFF), l.reasons(day(1), habits))
    }

    @Test fun `archived quests and quests not yet created are left out`() {
        val habits = listOf(
            habit(1, Schedule.Daily).copy(archived = true),
            habit(2, Schedule.Daily).copy(createdOn = day(5)),
        )
        val l = ledger(habits, today = mon)
        assertTrue(l.upcoming(day(1), habits).isEmpty())
        assertEquals(listOf(2L), l.upcoming(day(5), habits).map { it.habit.id })
    }

    @Test fun `an old daily snooze reads as snoozed and owed twice`() {
        val h = habit(1, Schedule.Daily)
        val l = ledger(listOf(h), today = mon, marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)))
        val q = l.upcoming(day(1), listOf(h)).single()
        assertEquals(UpcomingReason.MOVED, q.reason)
        assertEquals("Snoozed from today · owed twice", q.describe(mon))
        assertNull(q.done)
    }

    @Test fun `a day paused ahead of time is judged as a pause day when it arrives`() {
        val habits = listOf(habit(1, Schedule.Daily), habit(2, Schedule.Daily))
        val trip = day(2)
        // Planned on Monday for Wednesday: Monday itself is not paused, Wednesday is.
        val planned = Pause.planDay(emptySet(), trip, pause = true, today = mon)
        val before = ledger(habits, today = mon, paused = planned)
        assertFalse(before.day(mon)!!.paused)
        assertTrue(before.isPaused(trip))
        assertTrue(before.pendingHeat > 0) // Monday is still judged as usual

        // Wednesday comes and nothing is done. Tuesday (also nothing done) is judged; Wednesday is not.
        val arrived = ledger(habits, today = trip, paused = planned)
        val wed = arrived.day(trip)!!
        assertTrue(wed.paused)
        assertEquals(0, arrived.pendingHeat)
        assertEquals(0L, arrived.tonightLoss)
        // Thursday, looking back: Wednesday added no heat and took no XP, and stays a pause day.
        val after = ledger(habits, today = day(3), paused = planned)
        val unplanned = ledger(habits, today = day(3))
        assertTrue(after.day(trip)!!.paused)
        assertEquals(0L, after.day(trip)!!.xpLost)
        assertTrue(after.heat < unplanned.heat)
        assertEquals(DayGrade.PAUSED, DayCalendar.grade(after.day(trip), trip, after.today, after.rules))
    }

    @Test fun `only days after today can be paused ahead, and unpausing one keeps the rest`() {
        val set = setOf(day(-1), day(3), day(4))
        assertEquals(set, Pause.planDay(set, mon, pause = true, today = mon))
        assertEquals(set, Pause.planDay(set, day(-1), pause = false, today = mon))
        assertEquals(setOf(day(-1), day(4)), Pause.planDay(set, day(3), pause = false, today = mon))
        assertEquals(set + day(1), Pause.planDay(set, day(1), pause = true, today = mon))
    }

    @Test fun `ending today's pause keeps a pause planned for later`() {
        val paused = setOf(day(-1), mon, day(1), day(5))
        assertEquals(setOf(day(-1), day(5)), Pause.resume(paused, mon))
        // Not paused today: nothing to end, the plan stays.
        assertEquals(setOf(day(5)), Pause.resume(setOf(day(5)), mon))
    }

    @Test fun `the calendar counts what future days ask for and marks planned pauses`() {
        val habits = listOf(habit(1, Schedule.Daily), habit(2, Schedule.Weekly(setOf(DayOfWeek.THURSDAY))))
        val l = ledger(habits, today = mon, paused = setOf(day(2)))
        val cells = DayCalendar.month(l, java.time.YearMonth.of(2026, 11), habits).flatten().filterNotNull()
        val byDate = cells.associateBy { it.date }
        assertNull(byDate.getValue(mon).upcoming)
        assertEquals(1, byDate.getValue(day(1)).upcoming)
        assertTrue(byDate.getValue(day(2)).plannedPause)
        assertEquals(2, byDate.getValue(day(3)).upcoming)
        assertFalse(byDate.getValue(day(3)).plannedPause)
    }
}
