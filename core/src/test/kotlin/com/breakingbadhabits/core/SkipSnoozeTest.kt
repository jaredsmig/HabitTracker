package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class SkipSnoozeTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)

    private fun habit(id: Long, schedule: Schedule = Schedule.Daily, target: Int = 1) =
        Habit(id, "h$id", "•", schedule, target = target, createdOn = mon)

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin> = emptyList(),
        marks: List<DayMark> = emptyList(),
        today: LocalDate,
    ) = Ledger.compute(habits, checkins, emptyMap(), mon, today, marks)

    // ------------------------------------------------------------------ skip

    @Test fun `a skip costs a little heat instead of a miss`() {
        val l = ledger(listOf(habit(1)), marks = listOf(DayMark(1, mon, MarkKind.SKIP)), today = tue)
        // The day's one quest skipped: a third of the 40 a missed day costs.
        assertEquals(13, l.heat)
        assertTrue(l.day(mon)!!.habits.single().skipped)
        // For losses a skip counts two thirds done (a third of a miss, as for heat)...
        assertEquals(2.0 / 3, l.day(mon)!!.doneShare!!, 1e-9)
        // ...but it earns no XP, so skipping can't be farmed.
        assertEquals(0L, l.day(mon)!!.xp)
        assertEquals(0L, l.day(mon)!!.habits.single().xp)
    }

    @Test fun `a skip pauses the streak rather than breaking it`() {
        val checkins = listOf(Checkin(1, mon, 1), Checkin(1, wed, 1))
        val l = ledger(listOf(habit(1)), checkins, listOf(DayMark(1, tue, MarkKind.SKIP)), today = wed)
        assertEquals(1, l.day(tue)!!.habits.single().streak)
        assertEquals(2, l.streaks[1L])
    }

    @Test fun `a day with a skip can't be perfect`() {
        val habits = listOf(habit(1), habit(2))
        val l = ledger(habits, listOf(Checkin(1, mon, 1)), listOf(DayMark(2, mon, MarkKind.SKIP)), today = tue)
        assertFalse(l.day(mon)!!.perfect)
    }

    @Test fun `skipping today costs its heat at once`() {
        // A skip is a decision already made, so its heat shows immediately (it used to wait for
        // midnight, which looked like nothing happened).
        val l = ledger(listOf(habit(1)), marks = listOf(DayMark(1, mon, MarkKind.SKIP)), today = mon)
        assertTrue(l.day(mon)!!.habits.single().skipped)
        assertEquals(13, l.heat)
        assertEquals(0, l.pendingHeat)
    }

    @Test fun `skip heat is not charged twice once the day is over`() {
        val l = ledger(listOf(habit(1)), marks = listOf(DayMark(1, mon, MarkKind.SKIP)), today = tue)
        assertEquals(13, l.heat)
    }

    @Test fun `open quests today report the heat they would add tonight`() {
        val l = ledger(listOf(habit(1), habit(2), habit(3)), listOf(Checkin(1, mon, 1)), today = mon)
        assertEquals(0, l.heat)
        // Two of three left: two thirds of 40.
        assertEquals(27, l.pendingHeat)
    }

    // ------------------------------------------------------------------ snooze

    @Test fun `a snooze costs nothing today and doubles tomorrow`() {
        val h = habit(1)
        val l = ledger(listOf(h), marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)), today = tue)
        assertEquals(0, l.heat)
        assertTrue(l.day(mon)!!.habits.single().snoozed)
        val tomorrow = l.day(tue)!!.habits.single()
        assertEquals(2, tomorrow.owed)
        assertTrue(tomorrow.carried)
        assertFalse(tomorrow.canSnooze)
    }

    @Test fun `a snooze can't lift today's XP or make it perfect`() {
        // Nine done, the tenth snoozed: today pays 90, no boost, and cools like any active day.
        val ten = (1L..10L).map { habit(it) }
        val l = ledger(ten, (1L..9L).map { Checkin(it, mon, 1) }, listOf(DayMark(10, mon, MarkKind.SNOOZE)), today = tue)
        val day = l.day(mon)!!
        assertFalse(day.perfect)
        assertEquals(90L, day.xp)
        // No heat today for the snooze: the nine judged were all done.
        assertEquals(0, l.heat)
        assertEquals(1.0, day.doneShare!!, 1e-9)
        // Not announced or graded as perfect either, and the audit shows 90 paid with no tax.
        assertFalse(day.perfectShare)
        val audit = l.audit.first()
        assertEquals(90L, audit.baseXp)
        assertEquals(0L, audit.perfectBonus)
        assertEquals(0L, audit.taxXp)
        assertEquals(1, audit.snoozed)
    }

    @Test fun `snoozing the only quest pays nothing today`() {
        val l = ledger(listOf(habit(1)), marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)), today = tue)
        assertEquals(0L, l.day(mon)!!.xp)
        assertFalse(l.day(mon)!!.perfect)
    }

    @Test fun `daily quests offer skip but not snooze`() {
        val l = ledger(listOf(habit(1)), today = mon)
        val row = l.day(mon)!!.habits.single()
        assertTrue(row.canSkip)
        assertFalse(row.canSnooze)
        val weekly = ledger(listOf(habit(2, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))), today = mon)
        assertTrue(weekly.day(mon)!!.habits.single().canSnooze)
    }

    @Test fun `doing both the next day clears everything`() {
        val l = ledger(listOf(habit(1)), listOf(Checkin(1, tue, 2)), listOf(DayMark(1, mon, MarkKind.SNOOZE)), today = wed)
        assertTrue(l.day(tue)!!.habits.single().complete)
        assertEquals(0, l.heat)
        // Two occurrences owed and done: the whole day done, with the perfect-day boost.
        assertEquals(Leveling.dayXp(1.0), l.day(tue)!!.xp)
    }

    @Test fun `doing only one of two owed is one miss`() {
        val l = ledger(listOf(habit(1)), listOf(Checkin(1, tue, 1)), listOf(DayMark(1, mon, MarkKind.SNOOZE)), today = wed)
        assertFalse(l.day(tue)!!.habits.single().complete)
        // One miss of two owed is half the day: 20, and the active day cools 5.
        assertEquals(20 - Ledger.HEAT_COOL_ACTIVE, l.heat)
    }

    @Test fun `snoozing a weekly quest makes it due the next day`() {
        val h = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        val l = ledger(listOf(h), marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)), today = tue)
        val row = l.day(tue)!!.habits.single()
        assertTrue(row.due)
        assertEquals(1, row.owed)
    }

    @Test fun `snoozing today shows tomorrow as doubled in the week strip`() {
        val h = habit(1)
        val l = ledger(listOf(h), marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)), today = mon)
        val tomorrow = l.habitsOn(tue, listOf(h)).single()
        assertEquals(2, tomorrow.owed)
        assertTrue(tomorrow.carried)
    }

    @Test fun `per-week quests don't offer skip or snooze`() {
        val l = ledger(listOf(habit(1, Schedule.TimesPerWeek(3))), today = mon)
        assertFalse(l.day(mon)!!.habits.single().canSkip)
    }
}
