package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class LedgerTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday

    private fun habit(
        id: Long,
        schedule: Schedule = Schedule.Daily,
        target: Int = 1,
        auto: AutoRule = AutoRule.None,
        stat: Stat = Stat.DISCIPLINE,
        createdOn: LocalDate = mon,
        archived: Boolean = false,
    ) = Habit(id, "h$id", "•", schedule, target, stat, auto, createdOn, archived)

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin> = emptyList(),
        health: Map<LocalDate, HealthDay> = emptyMap(),
        today: LocalDate = mon,
        since: LocalDate = mon,
    ) = Ledger.compute(habits, checkins, health, since, today)

    @Test fun `a day with everything done earns a good day plus the perfect-day boost`() {
        val l = ledger(listOf(habit(1)), listOf(Checkin(1, mon, 1)))
        assertEquals((Leveling.GOOD_DAY_XP + Leveling.PERFECT_BONUS).toLong(), l.totalXp)
        assertEquals(120L, l.totalXp)
        assertTrue(l.day(mon)!!.perfect)
        assertTrue(l.day(mon)!!.perfectShare)
    }

    @Test fun `a quest counts toward the day's share once it is complete`() {
        // Half of a 2-a-day quest is still a miss in the day's count (as it is for heat).
        val l = ledger(listOf(habit(1, target = 2), habit(2)), listOf(Checkin(1, mon, 1)))
        val row = l.day(mon)!!.habits.first { it.habit.id == 1L }
        assertEquals(1, row.progress)
        assertFalse(row.complete)
        assertEquals(0L, l.totalXp)
        // Both units done: one of the two quests, half the day.
        val done = ledger(listOf(habit(1, target = 2), habit(2)), listOf(Checkin(1, mon, 2)))
        assertEquals(50L, done.totalXp)
        assertEquals(50L, done.day(mon)!!.habits.first { it.habit.id == 1L }.xp)
    }

    @Test fun `tapping past the target is capped`() {
        val l = ledger(listOf(habit(1, target = 2)), listOf(Checkin(1, mon, 5)))
        assertEquals(2, l.day(mon)!!.habits.single().progress)
    }

    @Test fun `weekly habit only appears on its days`() {
        val h = habit(1, schedule = Schedule.Weekly(setOf(DayOfWeek.WEDNESDAY)))
        val l = ledger(listOf(h), today = mon.plusDays(3))
        assertTrue(l.day(mon)!!.habits.isEmpty())
        assertTrue(l.day(mon.plusDays(2))!!.habits.single().due)
    }

    @Test fun `health connect completes an auto habit`() {
        val h = habit(1, auto = AutoRule.WeightLogged)
        val l = ledger(listOf(h), health = mapOf(mon to HealthDay(mon, weightLb = 180.0)))
        val row = l.day(mon)!!.habits.single()
        assertTrue(row.complete)
        assertTrue(row.autoCompleted)
    }

    @Test fun `manual and auto take the larger, not the sum`() {
        val h = habit(1, target = 10_000, auto = AutoRule.Steps(1))
        // Steps(1) gives the full target once any steps arrive; the hand count (3) doesn't add to it.
        val l = ledger(listOf(h), listOf(Checkin(1, mon, 3)), mapOf(mon to HealthDay(mon, steps = 5)))
        assertEquals(10_000, l.day(mon)!!.habits.single().progress)
    }

    @Test fun `streak grows on done days and resets on a missed past day`() {
        val h = habit(1)
        val checkins = listOf(Checkin(1, mon, 1), Checkin(1, mon.plusDays(1), 1), Checkin(1, mon.plusDays(3), 1))
        val l = ledger(listOf(h), checkins, today = mon.plusDays(3))
        assertEquals(2, l.day(mon.plusDays(1))!!.habits.single().streak)
        assertEquals(0, l.day(mon.plusDays(2))!!.habits.single().streak)
        assertEquals(1, l.streaks[1L])
    }

    @Test fun `an unfinished today does not break the streak`() {
        val l = ledger(listOf(habit(1)), listOf(Checkin(1, mon, 1)), today = mon.plusDays(1))
        assertEquals(1, l.streaks[1L])
    }

    @Test fun `a streak does not change what a quest pays`() {
        val checkins = (0L..2L).map { Checkin(1, mon.plusDays(it), 1) }
        val l = ledger(listOf(habit(1)), checkins, today = mon.plusDays(2))
        assertEquals(3, l.streaks[1L])
        (0L..2L).forEach { assertEquals(Leveling.GOOD_DAY_XP.toLong(), l.day(mon.plusDays(it))!!.habits.single().xp) }
        assertEquals(3L * Leveling.dayXp(1.0), l.totalXp)
    }

    @Test fun `misses build heat, perfect days burn it off`() {
        val habits = (1L..5L).map { habit(it) }
        // Monday: miss all five, a blank day. Tuesday: today, untouched.
        val l = ledger(habits, today = mon.plusDays(1))
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY, l.heat)

        val all = habits.map { Checkin(it.id, mon.plusDays(1), 1) }
        val cooled = ledger(habits, all, today = mon.plusDays(2))
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY - Ledger.HEAT_COOL_PERFECT, cooled.heat)
    }

    @Test fun `today never changes heat`() {
        val l = ledger((1L..5L).map { habit(it) })
        assertEquals(0, l.heat)
    }

    @Test fun `heat taxes xp once it is hot`() {
        val habits = (1L..10L).map { habit(it) }
        // Monday and Tuesday blank → 40 + 40 = 80, Wanted.
        val wed = mon.plusDays(2)
        val l = ledger(habits, listOf(Checkin(1, wed, 1)), today = wed)
        assertEquals(80, l.day(wed)!!.heatAtStart)
        assertEquals(HeatLevel.WANTED, HeatLevel.of(l.day(wed)!!.heatAtStart))
        // One of ten done so far is 10 XP; the hardest tier's Wanted tax is −50%, so 5.
        assertEquals(Math.round(Leveling.dayXp(0.1) * PenaltyRules.KNOCKS.wantedMultiplier), l.day(wed)!!.xp)
        assertEquals(5L, l.day(wed)!!.xp)
    }

    @Test fun `days before tracking started cannot build heat`() {
        val h = habit(1, createdOn = mon.minusDays(10))
        val l = ledger(listOf(h), today = mon, since = mon)
        assertEquals(0, l.heat)
    }

    @Test fun `a backfilled check-in before tracking started still counts`() {
        val l = ledger(listOf(habit(1, createdOn = mon.minusDays(3))), listOf(Checkin(1, mon.minusDays(2), 1)))
        assertTrue(l.day(mon.minusDays(2))!!.habits.single().complete)
    }

    @Test fun `a one-off is due until done, then gone, and never builds heat`() {
        val h = habit(1, schedule = Schedule.UntilDone)
        val l = ledger(listOf(h), listOf(Checkin(1, mon.plusDays(2), 1)), today = mon.plusDays(4))
        assertTrue(l.day(mon)!!.habits.single().due)
        assertEquals(0, l.day(mon.plusDays(1))!!.heatAtStart + l.day(mon.plusDays(2))!!.heatAtStart)
        assertTrue(l.day(mon.plusDays(3))!!.habits.isEmpty())
        assertTrue(l.habitsOn(mon.plusDays(5), listOf(h)).isEmpty())
    }

    @Test fun `archived habits keep past xp but stop being due`() {
        val h = habit(1, archived = true)
        val l = ledger(listOf(h), listOf(Checkin(1, mon, 1)), today = mon.plusDays(1))
        assertTrue(l.totalXp > 0)
        assertTrue(l.day(mon.plusDays(1))!!.habits.isEmpty())
        assertEquals(0, l.heat)
    }

    @Test fun `purity ignores today and covers the last seven days`() {
        val habits = listOf(habit(1), habit(2))
        val l = ledger(habits, listOf(Checkin(1, mon, 1)), today = mon.plusDays(1))
        assertEquals(50.0, l.purity!!, 1e-9)
        assertNull(ledger(habits).purity)
    }

    @Test fun `purity is the average of each day's XP share`() {
        val habits = listOf(habit(1), habit(2))
        val tue = mon.plusDays(1)
        // Monday 2 of 2, Tuesday 1 of 2: (100 + 50) / 2.
        val checkins = listOf(Checkin(1, mon, 1), Checkin(2, mon, 1), Checkin(1, tue, 1))
        assertEquals(75.0, ledger(habits, checkins, today = tue.plusDays(1)).purity!!, 1e-9)
    }

    @Test fun `a skip counts against purity`() {
        val habits = listOf(habit(1), habit(2))
        val l = Ledger.compute(habits, listOf(Checkin(1, mon, 1)), emptyMap(), mon, mon.plusDays(1),
            marks = listOf(DayMark(2, mon, MarkKind.SKIP)))
        assertEquals(50.0, l.purity!!, 1e-9)
    }

    @Test fun `clean streak counts consecutive perfect days`() {
        val checkins = (0L..2L).map { Checkin(1, mon.plusDays(it), 1) }
        assertEquals(3, ledger(listOf(habit(1)), checkins, today = mon.plusDays(2)).cleanStreak)
        assertEquals(2, ledger(listOf(habit(1)), checkins.take(2), today = mon.plusDays(2)).cleanStreak)
    }

    @Test fun `future days list what will be due`() {
        val h = habit(1, schedule = Schedule.Weekly(setOf(DayOfWeek.FRIDAY)))
        val l = ledger(listOf(h))
        assertEquals(1, l.habitsOn(mon.plusDays(4), listOf(h)).size)
        assertTrue(l.habitsOn(mon.plusDays(3), listOf(h)).isEmpty())
    }

    @Test fun `starter list carries the finch goals`() {
        val list = StarterHabits.list(mon)
        assertEquals(19, list.size)
        assertEquals(Schedule.TimesPerWeek(3), list.first { it.name == "Darebee" }.schedule)
        assertEquals(Schedule.TimesPerWeek(3), list.first { it.name == "Yoga" }.schedule)
        assertEquals(2, list.first { it.name == "Brush teeth" }.target)
        assertEquals(AutoRule.FoodDiaryComplete, list.first { it.name == "Food diary complete" }.autoRule)
        assertEquals(list.indices.toList(), list.map { it.sortOrder })
    }
}
