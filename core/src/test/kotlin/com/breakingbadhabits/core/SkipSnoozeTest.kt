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

    @Test fun `daily quests offer skip only`() {
        val row = ledger(listOf(habit(1)), today = mon).day(mon)!!.habits.single()
        assertTrue(row.canSkip)
        assertFalse(row.canSnooze)
        assertFalse(row.canMove)
    }

    @Test fun `a deadline quest can be moved, a flexible one snoozed`() {
        val deadline = ledger(listOf(habit(2, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))), today = mon)
            .day(mon)!!.habits.single()
        assertTrue(deadline.canMove)
        assertFalse(deadline.canSnooze)
        val flexible = ledger(listOf(habit(3, Schedule.Weekly(setOf(DayOfWeek.MONDAY), slides = true))), today = mon)
            .day(mon)!!.habits.single()
        assertTrue(flexible.canSnooze)
        assertFalse(flexible.canMove)
    }

    // ---- deadline quests: move to tomorrow

    private val garbage = habit(9, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))

    @Test fun `moving a deadline quest costs nothing today`() {
        // Garbage moved, the other quest done: Monday is a full, perfect day.
        val l = ledger(listOf(habit(1), garbage), listOf(Checkin(1, mon, 1)),
            listOf(DayMark(9, mon, MarkKind.SNOOZE)), today = tue)
        val day = l.day(mon)!!
        assertTrue(day.perfect)
        assertEquals(Leveling.dayXp(1.0), day.xp)
        assertEquals(0, day.heatJudged - 1) // only the done quest was judged
    }

    @Test fun `a moved deadline quest is owed once tomorrow and missed if not done`() {
        val marks = listOf(DayMark(9, mon, MarkKind.SNOOZE))
        val owed = ledger(listOf(garbage), marks = marks, today = tue).day(tue)!!.habits.single()
        assertEquals(1, owed.owed)
        assertTrue(owed.carried)
        assertFalse(owed.canMove) // only once
        val missed = ledger(listOf(garbage), marks = marks, today = wed)
        assertTrue(missed.heat > 0)
        val done = ledger(listOf(garbage), listOf(Checkin(9, tue, 1)), marks, today = wed)
        assertEquals(0, done.heat)
    }

    // ---- flexible quests: snooze hides, at no cost

    private val laundry = habit(8, Schedule.Weekly(setOf(DayOfWeek.MONDAY), slides = true))

    @Test fun `an untouched flexible quest doesn't hold the day back`() {
        val l = ledger(listOf(habit(1), laundry), listOf(Checkin(1, mon, 1)), today = tue)
        assertTrue(l.day(mon)!!.perfect)
        assertEquals(0, l.heat)
    }

    @Test fun `snoozing a flexible quest hides it and costs nothing`() {
        val l = ledger(listOf(habit(1), laundry), listOf(Checkin(1, mon, 1)),
            listOf(DayMark(8, mon, MarkKind.SNOOZE)), today = tue)
        val mon = l.day(mon)!!
        assertTrue(mon.habits.single { it.habit.id == 8L }.snoozed)
        assertTrue(mon.perfect)
        assertEquals(0, l.heat)
        // Back the next day as a make-up, not hidden, and it can be snoozed again.
        val tueRow = l.day(tue)!!.habits.single { it.habit.id == 8L }
        assertFalse(tueRow.snoozed)
        assertTrue(tueRow.canSnooze)
    }

    @Test fun `a flexible quest left all week is one miss`() {
        val nextMon = mon.plusDays(7)
        val l = ledger(listOf(laundry), today = nextMon.plusDays(1))
        // It waits all week and is judged once, when its next day comes: one miss in total.
        (0L..6L).forEach { assertEquals(0, l.day(mon.plusDays(it))!!.heatMisses) }
        assertEquals(1, l.day(nextMon)!!.heatMisses)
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
        // One miss of two owed is half the day: 20. Half done isn't strong, so nothing cools.
        assertEquals(20, l.heat)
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

    @Test fun `per-week quests don't offer skip before the week's last day`() {
        val l = ledger(listOf(habit(1, Schedule.TimesPerWeek(3))), today = mon)
        assertFalse(l.day(mon)!!.habits.single().canSkip)
    }

    // ---- N a week / N a month: snooze hides it while the period has room

    @Test fun `a 3-a-week quest can be snoozed while the week has room, at no cost`() {
        val yoga = habit(5, Schedule.TimesPerWeek(3))
        val marks = listOf(DayMark(5, mon, MarkKind.SNOOZE))
        val l = ledger(listOf(yoga), marks = marks, today = tue)
        val monRow = l.day(mon)!!.habits.single()
        assertTrue(monRow.snoozed)
        assertTrue(monRow.putAway)
        // A snooze, not a move: Today says "snoozed", never "moved to tomorrow".
        assertFalse(monRow.moved)
        assertEquals(0, l.heat)
        // Back on Tuesday, and still snoozable: 6 days left, 3 sessions needed.
        val tueRow = l.day(tue)!!.habits.single()
        assertFalse(tueRow.snoozed)
        assertTrue(tueRow.canSnooze)
        assertFalse(tueRow.canSkip)
    }

    @Test fun `no snooze once the week has no room left`() {
        val yoga = habit(5, Schedule.TimesPerWeek(3))
        val fri = mon.plusDays(4)
        // Friday, nothing done: 3 days left (Fri, Sat, Sun), 3 sessions needed.
        assertFalse(ledger(listOf(yoga), today = fri).day(fri)!!.habits.single().canSnooze)
        assertTrue(ledger(listOf(yoga), today = mon.plusDays(3)).day(mon.plusDays(3))!!.habits.single().canSnooze)
    }

    @Test fun `only a deadline quest's put-away reads as moved`() {
        val deadline = habit(2, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        val laundry = habit(3, Schedule.Weekly(setOf(DayOfWeek.MONDAY), slides = true))
        val monthly = habit(4, Schedule.TimesPerMonth(2))
        val marks = listOf(2L, 3L, 4L).map { DayMark(it, mon, MarkKind.SNOOZE) }
        val rows = ledger(listOf(deadline, laundry, monthly), marks = marks, today = mon).day(mon)!!.habits
            .associateBy { it.habit.id }
        assertTrue(rows.getValue(2).moved)
        assertFalse(rows.getValue(3).moved)
        assertFalse(rows.getValue(4).moved)
        assertTrue(rows.values.all { it.snoozed && it.putAway })
    }
}
