package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** The Stats calendar and Day summary, read off the replay. Made-up data only. */
class DayCalendarTest {
    private val start = LocalDate.of(2026, 11, 23) // a Monday
    private val ten = (1L..10L).map { Habit(it, "h$it", "•", Schedule.Daily, createdOn = start) }
    private fun day(n: Int): LocalDate = start.plusDays(n.toLong())

    /** Ten quests a day; [done] is how many were done each day from [start]. Today is the day after. */
    private fun ledger(vararg done: Int, paused: Set<LocalDate> = emptySet(), rules: PenaltyRules = PenaltyRules.COOK): Ledger {
        val checkins = done.withIndex().flatMap { (i, n) -> (1L..n.toLong()).map { Checkin(it, day(i), 1) } }
        return Ledger.compute(ten, checkins, emptyMap(), start, day(done.size), rules = rules, paused = paused)
    }

    @Test fun `days are graded perfect, good, weak, blank and paused`() {
        // COOK's safe line is 75%: 8 of 10 is good, 5 of 10 weak.
        val ledger = ledger(10, 8, 5, 0, 3, paused = setOf(day(4)))
        fun grade(n: Int) = DayCalendar.grade(ledger.day(day(n)), day(n), ledger.today, ledger.rules)
        assertEquals(DayGrade.PERFECT, grade(0))
        assertEquals(DayGrade.OK, grade(1))
        assertEquals(DayGrade.WEAK, grade(2))
        assertEquals(DayGrade.BLANK, grade(3))
        assertEquals(DayGrade.PAUSED, grade(4))
        // Today isn't over: nothing done yet is not a blank day.
        assertEquals(DayGrade.OPEN, grade(5))
        assertEquals(DayGrade.NONE, DayCalendar.grade(null, day(9), ledger.today, ledger.rules))
    }

    @Test fun `the safe line follows the tier`() {
        // 8 of 10 is good under COOK (75%) but weak under KNOCKS (90%).
        assertEquals(DayGrade.OK, ledger(8, rules = PenaltyRules.COOK).let {
            DayCalendar.grade(it.day(start), start, it.today, it.rules)
        })
        assertEquals(DayGrade.WEAK, ledger(8, rules = PenaltyRules.KNOCKS).let {
            DayCalendar.grade(it.day(start), start, it.today, it.rules)
        })
    }

    @Test fun `a day with nothing due is a rest day`() {
        val mondays = listOf(Habit(1, "m", "•", Schedule.Weekly(setOf(java.time.DayOfWeek.MONDAY)), createdOn = start))
        val ledger = Ledger.compute(mondays, listOf(Checkin(1, start, 1)), emptyMap(), start, day(3))
        assertEquals(DayGrade.REST, DayCalendar.grade(ledger.day(day(1)), day(1), ledger.today, ledger.rules))
    }

    @Test fun `the month grid disables days before history and opens future days ungraded`() {
        val ledger = ledger(10, 8) // history: Nov 23 to Nov 25 (today)
        val weeks = DayCalendar.month(ledger, YearMonth.of(2026, 11))
        val cells = weeks.flatten().filterNotNull()
        assertEquals(30, cells.size)
        assertTrue(weeks.all { it.size == 7 })
        // November 2026 starts on a Sunday: six blank cells first.
        assertEquals(6, weeks.first().count { it == null })
        val past = cells.filter { it.enabled && !it.future }.map { it.date }
        assertEquals(listOf(day(0), day(1), day(2)), past)
        assertTrue(cells.filter { !it.enabled }.all { it.grade == DayGrade.NONE && it.date.isBefore(day(0)) })
        // Days after today open what's coming up: tappable, never graded.
        val future = cells.filter { it.future }
        assertEquals((3L..7L).map { day(0).plusDays(it) }, future.map { it.date })
        assertTrue(future.all { it.enabled && it.grade == DayGrade.NONE })
        assertEquals(DayGrade.PERFECT, cells.first { it.date == day(0) }.grade)
    }

    @Test fun `months run from the one history began in to next month`() {
        val habits = listOf(Habit(1, "h", "•", Schedule.Daily, createdOn = LocalDate.of(2026, 10, 30)))
        val ledger = Ledger.compute(habits, emptyList(), emptyMap(), LocalDate.of(2026, 10, 30), LocalDate.of(2026, 12, 2))
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11), YearMonth.of(2026, 12), YearMonth.of(2027, 1)),
            DayCalendar.months(ledger))
    }

    @Test fun `the day report lists quests by what happened and carries the day's audit`() {
        val checkins = (1L..6L).map { Checkin(it, start, 1) }
        val marks = listOf(DayMark(7, start, MarkKind.SKIP))
        val health = mapOf(start to HealthDay(start, steps = 4_321, weightLb = 180.5))
        val ledger = Ledger.compute(ten, checkins, health, start, day(1), marks = marks)
        val report = DayCalendar.report(ledger, health, start)
        assertEquals(10, report.quests.size)
        assertEquals(6, report.quests.count { it.state == QuestDayState.DONE })
        assertEquals(QuestDayState.SKIPPED, report.quests.single { it.habit.id == 7L }.state)
        assertEquals(3, report.quests.count { it.state == QuestDayState.MISSED })
        // Done first, then missed, then skipped.
        assertEquals(QuestDayState.DONE, report.quests.first().state)
        assertEquals(QuestDayState.SKIPPED, report.quests.last().state)
        assertEquals(ledger.audit.first(), report.audit)
        assertEquals(4_321L, report.health?.steps)
        assertNull(report.diaryComplete)
        assertEquals(DayGrade.WEAK, report.grade)
    }

    @Test fun `quests that weren't owed and weren't touched are left out`() {
        val flexible = listOf(Habit(1, "3 a week", "•", Schedule.TimesPerWeek(3), createdOn = start))
        val ledger = Ledger.compute(flexible, emptyList(), emptyMap(), start, day(2))
        assertTrue(DayCalendar.report(ledger, emptyMap(), start).quests.isEmpty())
        assertFalse(DayCalendar.report(ledger, emptyMap(), start).audit == null)
    }
}
