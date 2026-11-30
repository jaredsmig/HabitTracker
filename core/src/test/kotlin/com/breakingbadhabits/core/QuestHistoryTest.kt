package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class QuestHistoryTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private fun day(n: Long) = mon.plusDays(n)

    private fun habit(id: Long, schedule: Schedule = Schedule.Daily, target: Int = 1, createdOn: LocalDate = mon) =
        Habit(id, "h$id", "•", schedule, target = target, createdOn = createdOn)

    private fun state(l: Ledger, id: Long, date: LocalDate) = QuestHistory.stateOn(l, id, date)

    @Test fun `done, missed, skipped and snoozed days read back from the replay`() {
        val h = habit(1)
        val l = Ledger.compute(
            listOf(h),
            checkins = listOf(Checkin(1, day(0), 1), Checkin(1, day(4), 2)),
            health = emptyMap(), since = mon, today = day(5),
            marks = listOf(DayMark(1, day(2), MarkKind.SKIP), DayMark(1, day(3), MarkKind.SNOOZE)),
        )
        assertEquals(QuestDayState.DONE, state(l, 1, day(0)))
        assertEquals(QuestDayState.MISSED, state(l, 1, day(1)))
        assertEquals(QuestDayState.SKIPPED, state(l, 1, day(2)))
        assertEquals(QuestDayState.SNOOZED, state(l, 1, day(3)))
        // Owed twice after the snooze, and both were done.
        assertEquals(QuestDayState.DONE, state(l, 1, day(4)))
        assertEquals(QuestDayState.OPEN, state(l, 1, day(5)))
        assertEquals(QuestDayState.FUTURE, state(l, 1, day(6)))
    }

    @Test fun `part of a multi-count quest is partial`() {
        val l = Ledger.compute(listOf(habit(1, target = 3)), listOf(Checkin(1, mon, 1)), emptyMap(), mon, day(1))
        assertEquals(QuestDayState.PARTIAL, state(l, 1, mon))
        assertEquals(QuestDayState.OPEN, state(l, 1, day(1)))
    }

    @Test fun `days off the schedule and before the quest existed are not due`() {
        val weekly = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        val late = habit(2, createdOn = day(2))
        val l = Ledger.compute(listOf(weekly, late), emptyList(), emptyMap(), mon, day(3))
        assertEquals(QuestDayState.MISSED, state(l, 1, mon))
        assertEquals(QuestDayState.NOT_DUE, state(l, 1, day(1)))
        assertEquals(QuestDayState.NOT_DUE, state(l, 2, day(1)))
        assertEquals(QuestDayState.MISSED, state(l, 2, day(2)))
        // Before tracking began there is no replay at all.
        assertEquals(QuestDayState.NOT_DUE, state(l, 1, mon.minusDays(3)))
    }

    @Test fun `a paused day reads as paused, not missed`() {
        val l = Ledger.compute(
            listOf(habit(1)), emptyList(), emptyMap(), mon, day(2),
            rules = PenaltyRules.FORGIVING, paused = setOf(day(1)),
        )
        assertEquals(QuestDayState.MISSED, state(l, 1, mon))
        assertEquals(QuestDayState.PAUSED, state(l, 1, day(1)))
    }

    @Test fun `an auto quest whose source sent nothing is excused under forgiving rules`() {
        val h = habit(1).copy(autoRule = AutoRule.Steps(5000))
        val l = Ledger.compute(listOf(h), emptyList(), emptyMap(), mon, day(1), rules = PenaltyRules.FORGIVING)
        assertEquals(QuestDayState.EXCUSED, state(l, 1, mon))
    }

    @Test fun `a free day of an N-a-week quest is optional, and gone once the quota is met`() {
        val h = habit(1, Schedule.TimesPerWeek(1))
        val l = Ledger.compute(listOf(h), listOf(Checkin(1, day(1), 1)), emptyMap(), mon, day(3))
        assertEquals(QuestDayState.OPTIONAL, state(l, 1, mon))
        assertEquals(QuestDayState.DONE, state(l, 1, day(1)))
        assertEquals(QuestDayState.NOT_DUE, state(l, 1, day(2)))
    }

    @Test fun `weeks are Monday-first, oldest first, ending with the week holding the day`() {
        val l = Ledger.compute(listOf(habit(1)), emptyList(), emptyMap(), mon, day(9)) // Wed of week 2
        val grid = QuestHistory.weeks(l, 1, weeks = 5)
        assertEquals(5, grid.size)
        grid.forEach { week ->
            assertEquals(7, week.size)
            assertEquals(DayOfWeek.MONDAY, week.first().first.dayOfWeek)
        }
        assertEquals(mon.plusWeeks(1), grid.last().first().first)
        assertEquals(mon.plusWeeks(1).minusWeeks(4), grid.first().first().first)
        assertEquals(QuestDayState.OPEN, grid.last()[2].second)
        assertEquals(QuestDayState.FUTURE, grid.last()[3].second)
    }

    @Test fun `totals add up xp, days done and the best streak`() {
        val checkins = listOf(Checkin(1, day(0), 1), Checkin(1, day(1), 1), Checkin(1, day(3), 1))
        val l = Ledger.compute(listOf(habit(1)), checkins, emptyMap(), mon, day(4))
        val t = QuestHistory.totals(l, 1)
        assertEquals(3, t.daysDone)
        assertEquals(2, t.bestStreak)
        assertEquals(l.days.values.sumOf { d -> d.habits.filter { it.habit.id == 1L }.sumOf { it.xp } }, t.xp)
        assertEquals(QuestHistory.Totals(0, 0, 0), QuestHistory.totals(l, 99))
    }
}
