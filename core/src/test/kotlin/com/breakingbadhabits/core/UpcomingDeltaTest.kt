package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Day-over-day changes in Coming up ([Ledger.upcomingDelta]) and the All quests groups. Made-up quests only. */
class UpcomingDeltaTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private fun day(n: Long): LocalDate = mon.plusDays(n)

    private fun habit(id: Long, schedule: Schedule, order: Int = id.toInt(), archived: Boolean = false) =
        Habit(id, "h$id", "•", schedule, createdOn = mon, sortOrder = order, archived = archived)

    private fun ledger(
        habits: List<Habit>,
        today: LocalDate,
        checkins: List<Checkin> = emptyList(),
        marks: List<DayMark> = emptyList(),
    ) = Ledger.compute(habits, checkins, emptyMap(), mon, today, marks)

    private fun ids(list: List<UpcomingQuest>) = list.map { it.habit.id }

    @Test fun `today and earlier have no delta`() {
        val habits = listOf(habit(1, Schedule.Daily))
        val l = ledger(habits, today = day(1))
        assertNull(l.upcomingDelta(day(1), habits))
        assertNull(l.upcomingDelta(mon, habits))
    }

    @Test fun `a later day is compared with the day before it`() {
        val habits = listOf(
            habit(1, Schedule.Daily),
            habit(2, Schedule.Weekly(setOf(DayOfWeek.WEDNESDAY))),
            habit(3, Schedule.Weekly(setOf(DayOfWeek.THURSDAY))),
        )
        val l = ledger(habits, today = mon)
        // Thursday against Wednesday: the Thursday quest is new, the Wednesday one is gone.
        val d = l.upcomingDelta(day(3), habits)!!
        assertEquals(day(2), d.previous)
        assertEquals(listOf(3L), ids(d.new))
        assertEquals(listOf(1L), ids(d.continuing))
        assertEquals(listOf(2L), d.gone.map { it.id })
        assertEquals(listOf(3L, 1L), ids(d.all))
    }

    @Test fun `tomorrow is compared with today's whole list`() {
        val habits = listOf(
            habit(1, Schedule.Daily), // done today and due tomorrow: continuing, not new
            habit(2, Schedule.Daily), // open today and due tomorrow: continuing
            habit(3, Schedule.Weekly(setOf(DayOfWeek.MONDAY))), // today only: gone
            habit(4, Schedule.Weekly(setOf(DayOfWeek.MONDAY))), // skipped today, today only: gone
            habit(5, Schedule.Weekly(setOf(DayOfWeek.TUESDAY))), // tomorrow's own: new
        )
        val l = ledger(
            habits, today = mon,
            checkins = listOf(Checkin(1, mon, 1)),
            marks = listOf(DayMark(4, mon, MarkKind.SKIP)),
        )
        assertEquals(listOf(1L, 2L, 3L, 4L), l.onToday(habits).map { it.id })
        val d = l.upcomingDelta(day(1), habits)!!
        assertEquals(mon, d.previous)
        assertEquals(listOf(5L), ids(d.new))
        assertEquals(setOf(1L, 2L), ids(d.continuing).toSet())
        assertEquals(listOf(3L, 4L), d.gone.map { it.id })
    }

    @Test fun `a quest moved to tomorrow carries on, marked as moved`() {
        val garbage = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        val l = ledger(listOf(garbage), today = mon, marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)))
        assertEquals(listOf(1L), l.onToday(listOf(garbage)).map { it.id })
        val d = l.upcomingDelta(day(1), listOf(garbage))!!
        assertEquals(listOf(1L), ids(d.continuing))
        assertEquals(UpcomingReason.MOVED, d.continuing.single().reason)
        assertTrue(d.new.isEmpty() && d.gone.isEmpty())
    }

    @Test fun `a sliding quest still open today carries on into tomorrow`() {
        val laundry = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), slides = true))
        val l = ledger(listOf(laundry), today = mon)
        assertEquals(listOf(1L), l.onToday(listOf(laundry)).map { it.id })
        val d = l.upcomingDelta(day(1), listOf(laundry))!!
        assertEquals(listOf(1L), ids(d.continuing))
        assertEquals(UpcomingReason.SLIDING, d.continuing.single().reason)
        assertTrue(d.new.isEmpty() && d.gone.isEmpty())
    }

    @Test fun `a sliding quest open yesterday as well as today is still sliding the next day`() {
        val laundry = habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), slides = true))
        val l = ledger(listOf(laundry), today = mon)
        // Wednesday against Tuesday: still sliding both days. Thursday: due again, so it carries on.
        val wed = l.upcomingDelta(day(2), listOf(laundry))!!
        assertEquals(listOf(1L), ids(wed.continuing))
        val thu = l.upcomingDelta(day(3), listOf(laundry))!!
        assertEquals(UpcomingReason.DUE, thu.continuing.single().reason)
    }

    @Test fun `archived quests are in neither day`() {
        val habits = listOf(habit(1, Schedule.Daily, archived = true), habit(2, Schedule.Daily))
        val l = ledger(habits, today = mon)
        val d = l.upcomingDelta(day(1), habits)!!
        assertEquals(listOf(2L), ids(d.continuing))
        assertTrue(d.new.isEmpty() && d.gone.isEmpty())
    }

    @Test fun `gone keeps your own order`() {
        val habits = listOf(
            habit(1, Schedule.Weekly(setOf(DayOfWeek.TUESDAY)), order = 2),
            habit(2, Schedule.Weekly(setOf(DayOfWeek.TUESDAY)), order = 1),
        )
        val l = ledger(habits, today = mon)
        assertEquals(listOf(2L, 1L), l.upcomingDelta(day(2), habits)!!.gone.map { it.id })
    }

    @Test fun `all quests are grouped by schedule with archived last`() {
        val habits = listOf(
            habit(1, Schedule.UntilDone),
            habit(2, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))),
            habit(3, Schedule.Daily, archived = true),
            habit(4, Schedule.TimesPerMonth(1)),
            habit(5, Schedule.Weekly(DayOfWeek.entries.toSet())),
            habit(6, Schedule.TimesPerWeek(3)),
            habit(7, Schedule.Daily, order = 0),
        )
        val groups = QuestGroups.of(habits)
        assertEquals(
            listOf(
                QuestGroupKind.DAILY, QuestGroupKind.SET_DAYS, QuestGroupKind.PER_WEEK,
                QuestGroupKind.PER_MONTH, QuestGroupKind.UNTIL_DONE, QuestGroupKind.ARCHIVED,
            ),
            groups.map { it.kind },
        )
        assertEquals(listOf(7L, 5L), groups.first().habits.map { it.id })
        assertEquals(listOf(3L), groups.last().habits.map { it.id })
    }

    @Test fun `set days say whether they slide`() {
        assertEquals("weekly on Mon, Thu · must be done that day",
            QuestGroups.scheduleLine(habit(1, Schedule.Weekly(setOf(DayOfWeek.THURSDAY, DayOfWeek.MONDAY)))))
        assertEquals("weekly on Mon · can slide",
            QuestGroups.scheduleLine(habit(1, Schedule.Weekly(setOf(DayOfWeek.MONDAY), slides = true))))
        assertEquals("3× a week", QuestGroups.scheduleLine(habit(1, Schedule.TimesPerWeek(3))))
    }
}
