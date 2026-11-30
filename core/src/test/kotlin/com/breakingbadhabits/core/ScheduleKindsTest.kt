package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ScheduleKindsTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val sun = mon.plusDays(6)

    private fun habit(id: Long, schedule: Schedule, createdOn: LocalDate = mon) =
        Habit(id, "h$id", "•", schedule, createdOn = createdOn)

    private fun ledger(habits: List<Habit>, checkins: List<Checkin>, today: LocalDate, since: LocalDate = mon) =
        Ledger.compute(habits, checkins, emptyMap(), since, today)

    // ------------------------------------------------------------------ N times a week

    @Test fun `per-week quest shows daily until the quota is met`() {
        val h = habit(1, Schedule.TimesPerWeek(2))
        val checkins = listOf(Checkin(1, mon, 1), Checkin(1, mon.plusDays(2), 1))
        val l = ledger(listOf(h), checkins, today = mon.plusDays(3))
        assertEquals(1, l.day(mon)!!.habits.single().weekDone)
        assertTrue(l.day(mon.plusDays(1))!!.habits.single().due)
        assertEquals(2, l.day(mon.plusDays(2))!!.habits.single().weekDone)
        assertTrue("quota met, nothing to show", l.day(mon.plusDays(3))!!.habits.isEmpty())
        assertTrue(l.habitsOn(mon.plusDays(4), listOf(h)).isEmpty())
    }

    @Test fun `per-week quest never builds heat mid-week or spoils a perfect day`() {
        val daily = habit(1, Schedule.Daily)
        val flex = habit(2, Schedule.TimesPerWeek(3))
        val checkins = (0L..3L).map { Checkin(1, mon.plusDays(it), 1) }
        val l = ledger(listOf(daily, flex), checkins, today = mon.plusDays(4))
        assertEquals(0, l.heat)
        assertTrue(l.day(mon)!!.perfect)
    }

    @Test fun `a week that ends short is judged on sunday night`() {
        val flex = habit(1, Schedule.TimesPerWeek(3))
        val l = ledger(listOf(flex), listOf(Checkin(1, mon, 1)), today = sun.plusDays(1))
        // One session of three: two of the three judged on Sunday night are misses, 40 × 2/3.
        // (The active Monday cooled 5 off nothing.)
        assertEquals(27, l.heat)
        assertEquals(0, l.streaks[1L])
    }

    @Test fun `a met week builds no heat and the count resets on monday`() {
        val flex = habit(1, Schedule.TimesPerWeek(2))
        val l = ledger(listOf(flex), listOf(Checkin(1, mon, 1), Checkin(1, mon.plusDays(4), 1)), today = sun.plusDays(1))
        assertEquals(0, l.heat)
        assertEquals(0, l.day(sun.plusDays(1))!!.habits.single().weekDone)
    }

    @Test fun `a partial first week only asks for its share`() {
        assertEquals(3, Ledger.weeklyQuota(3, mon, mon))
        assertEquals(1, Ledger.weeklyQuota(3, mon, mon.plusDays(5))) // Sat + Sun → ceil(6/7) = 1
        assertEquals(2, Ledger.weeklyQuota(3, mon, mon.plusDays(3))) // Thu..Sun → ceil(12/7) = 2
        assertEquals(1, Ledger.weeklyQuota(3, mon, sun))
    }

    // ------------------------------------------------------------------ fixed days + grace

    private val tueGrace = Schedule.Weekly(setOf(DayOfWeek.TUESDAY), graceDays = 1)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)

    @Test fun `a missed day with grace can be made up next day for the usual xp`() {
        val h = habit(1, tueGrace)
        val l = ledger(listOf(h), listOf(Checkin(1, wed, 1)), today = wed.plusDays(1))
        val late = l.day(wed)!!.habits.single()
        assertEquals(tue, late.lateFor)
        assertTrue(late.complete)
        // A make-up is judged the day it's done, and counts in full: no half XP any more.
        assertEquals(Leveling.GOOD_DAY_XP.toLong(), late.xp)
        assertEquals(0, l.heat)
        assertEquals(1, l.streaks[1L])
    }

    @Test fun `grace that runs out counts as one miss`() {
        val h = habit(1, tueGrace)
        val l = ledger(listOf(h), emptyList(), today = wed.plusDays(1))
        // Judged once, on Wednesday when the window closed: the only thing judged, so 40.
        assertEquals(0, l.day(tue)!!.heatJudged)
        assertEquals(1, l.day(wed)!!.heatJudged)
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY, l.heat)
        assertNull(l.day(wed.plusDays(1))!!.habits.singleOrNull())
    }

    @Test fun `while in grace the late row is shown and not judged until it closes`() {
        val h = habit(1, tueGrace)
        val l = ledger(listOf(h), emptyList(), today = wed)
        assertEquals(0, l.heat)
        val row = l.day(wed)!!.habits.single()
        assertEquals(tue, row.lateFor)
        assertFalse(row.strict)
        // A flexible quest's make-up can be skipped, or snoozed (hidden for the day); never moved.
        assertTrue(row.canSkip)
        assertTrue(row.canSnooze)
        assertFalse(row.canMove)
    }

    @Test fun `without grace a fixed day is judged that night`() {
        val h = habit(1, Schedule.Weekly(setOf(DayOfWeek.TUESDAY)))
        val l = ledger(listOf(h), emptyList(), today = wed)
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY, l.heat)
        assertTrue(l.day(wed)!!.habits.isEmpty())
    }

    @Test fun `codec round trips the new schedules`() {
        listOf(Schedule.TimesPerWeek(3), Schedule.Weekly(setOf(DayOfWeek.TUESDAY)),
            Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), Schedule.UNTIL_NEXT_TIME))
            .forEach { assertEquals(it, HabitCodec.decodeSchedule(HabitCodec.encode(it))) }
        assertEquals("weekly:TUE+1", HabitCodec.encode(tueGrace))
        // An old +1 / +2 window is read back as the full slide ("can slide until next time").
        assertEquals(Schedule.Weekly(setOf(DayOfWeek.TUESDAY), Schedule.UNTIL_NEXT_TIME),
            HabitCodec.decodeSchedule("weekly:TUE+1"))
        assertEquals(Schedule.Weekly(setOf(DayOfWeek.TUESDAY)), HabitCodec.decodeSchedule("weekly:TUE"))
        assertEquals("3× a week", HabitCodec.describe(Schedule.TimesPerWeek(3)))
        assertEquals("weekly on Tue · can slide", HabitCodec.describe(tueGrace))
        assertEquals("weekly on Tue · can slide",
            HabitCodec.describe(Schedule.Weekly(setOf(DayOfWeek.TUESDAY), Schedule.UNTIL_NEXT_TIME)))
        assertEquals(Schedule.Daily, HabitCodec.decodeSchedule("perweek:9"))
    }

    @Test fun `until next time stays open until the next due day, then is one miss`() {
        val h = habit(1, Schedule.Weekly(setOf(DayOfWeek.TUESDAY), Schedule.UNTIL_NEXT_TIME))
        // Missed Tuesday: still a make-up the following Monday, no heat yet.
        val mondayAfter = tue.plusDays(6)
        val open = ledger(listOf(h), emptyList(), today = mondayAfter)
        assertEquals(tue, open.day(mondayAfter)!!.habits.single().lateFor)
        assertEquals(0, open.heat)
        // Done on that Monday: counts, no miss.
        val done = ledger(listOf(h), listOf(Checkin(1, mondayAfter, 1)), today = mondayAfter.plusDays(1))
        assertEquals(0, done.heat)
        // Left until the next Tuesday: one miss, and a fresh Tuesday quest (not two).
        val nextTue = tue.plusDays(7)
        val missed = ledger(listOf(h), emptyList(), today = nextTue)
        assertEquals(1, missed.day(nextTue)!!.habits.count { it.habit.id == 1L })
        assertTrue(missed.heat > 0)
    }
}
