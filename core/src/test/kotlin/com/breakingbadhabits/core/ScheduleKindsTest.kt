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

    @Test fun `a week that ends short loses its sessions on pace`() {
        val flex = habit(1, Schedule.TimesPerWeek(3))
        val l = ledger(listOf(flex), listOf(Checkin(1, mon, 1)), today = sun.plusDays(1))
        // One session of three: Monday's counts that day. The second is lost Saturday night and
        // the third Sunday night, each the only quest judged that day: 40 each.
        assertEquals(1, l.day(sun.minusDays(1))!!.heatMisses)
        assertEquals(1, l.day(sun)!!.heatMisses)
        assertEquals(80, l.heat)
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

    // ------------------------------------------------------------------ set days: deadline or slides

    private val tueSlides = Schedule.Weekly(setOf(DayOfWeek.TUESDAY), slides = true)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val nextTue = tue.plusDays(7)

    @Test fun `a sliding quest done late counts in full`() {
        val h = habit(1, tueSlides)
        val l = ledger(listOf(h), listOf(Checkin(1, wed, 1)), today = wed.plusDays(1))
        val late = l.day(wed)!!.habits.single()
        assertEquals(tue, late.lateFor)
        assertTrue(late.complete)
        // Judged the day it's done, and counts in full.
        assertEquals(Leveling.GOOD_DAY_XP.toLong(), late.xp)
        assertEquals(0, l.heat)
        assertEquals(1, l.streaks[1L])
    }

    @Test fun `a sliding quest left all week is one miss when its next day comes`() {
        val h = habit(1, tueSlides)
        val l = ledger(listOf(h), emptyList(), today = nextTue.plusDays(1))
        // Nothing judged while it slides; then one miss, on the next Tuesday, and one fresh quest.
        (0L..6L).forEach { assertEquals(0, l.day(tue.plusDays(it))!!.heatJudged) }
        assertEquals(1, l.day(nextTue)!!.heatMisses)
        assertEquals(1, l.day(nextTue)!!.habits.count { it.habit.id == 1L })
    }

    @Test fun `a sliding quest is shown, not judged, and can be skipped or snoozed`() {
        val h = habit(1, tueSlides)
        val l = ledger(listOf(h), emptyList(), today = wed)
        assertEquals(0, l.heat)
        val row = l.day(wed)!!.habits.single()
        assertEquals(tue, row.lateFor)
        assertFalse(row.strict)
        assertTrue(row.canSkip)
        assertTrue(row.canSnooze)
        assertFalse(row.canMove)
    }

    @Test fun `a deadline quest is judged that night`() {
        val h = habit(1, Schedule.Weekly(setOf(DayOfWeek.TUESDAY)))
        val l = ledger(listOf(h), emptyList(), today = wed)
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY, l.heat)
        assertTrue(l.day(wed)!!.habits.isEmpty())
    }

    @Test fun `codec round trips the schedules`() {
        listOf(Schedule.TimesPerWeek(3), Schedule.Weekly(setOf(DayOfWeek.TUESDAY)),
            Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), slides = true))
            .forEach { assertEquals(it, HabitCodec.decodeSchedule(HabitCodec.encode(it))) }
        assertEquals("weekly:TUE+slide", HabitCodec.encode(tueSlides))
        // An old grace window ("+1", "+2") is read as sliding.
        assertEquals(tueSlides, HabitCodec.decodeSchedule("weekly:TUE+1"))
        assertEquals(Schedule.Weekly(setOf(DayOfWeek.TUESDAY)), HabitCodec.decodeSchedule("weekly:TUE"))
        assertEquals("3× a week", HabitCodec.describe(Schedule.TimesPerWeek(3)))
        assertEquals("weekly on Tue · can slide", HabitCodec.describe(tueSlides))
        assertEquals(Schedule.Daily, HabitCodec.decodeSchedule("perweek:9"))
    }
}
