package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class MonthlyTest {
    private val nov1 = LocalDate.of(2026, 11, 1)

    private fun habit(times: Int, createdOn: LocalDate = nov1) =
        Habit(1, "Monthly", "•", Schedule.TimesPerMonth(times), createdOn = createdOn)

    @Test fun `a monthly quest shows until done, then hides for the month`() {
        val l = Ledger.compute(listOf(habit(1)), listOf(Checkin(1, nov1.plusDays(4), 1)), emptyMap(), nov1, nov1.plusDays(6))
        assertTrue(l.day(nov1)!!.habits.single().due)
        assertEquals("month", l.day(nov1)!!.habits.single().period)
        assertTrue(l.day(nov1.plusDays(5))!!.habits.isEmpty())
        assertTrue(l.habitsOn(nov1.plusDays(10), listOf(habit(1))).isEmpty())
    }

    @Test fun `a month that ends short is judged on its last night, never mid-month`() {
        val h = habit(2)
        val midMonth = Ledger.compute(listOf(h), emptyList(), emptyMap(), nov1, nov1.plusDays(20))
        assertEquals(0, midMonth.heat)
        val dec1 = LocalDate.of(2026, 12, 1)
        val after = Ledger.compute(listOf(h), listOf(Checkin(1, nov1.plusDays(3), 1)), emptyMap(), nov1, dec1)
        // One of two sessions done: half the month-end judgement, 20.
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY / 2, after.heat)
        assertEquals(0, after.day(dec1)!!.habits.single().weekDone)
    }

    @Test fun `a partial first month asks for its share`() {
        assertEquals(1, Ledger.monthlyQuota(1, nov1, nov1.plusDays(20)))
        assertEquals(1, Ledger.monthlyQuota(4, nov1, nov1.plusDays(25))) // 5 of 30 days: ceil(0.67)
        assertEquals(4, Ledger.monthlyQuota(4, nov1, nov1))
    }

    @Test fun `period start follows the schedule`() {
        val wed = LocalDate.of(2026, 11, 25)
        val made = LocalDate.of(2026, 1, 1)
        assertEquals(wed, Ledger.periodStartFor(Schedule.Daily, wed, made))
        assertEquals(LocalDate.of(2026, 11, 23), Ledger.periodStartFor(Schedule.TimesPerWeek(1), wed, made))
        assertEquals(nov1, Ledger.periodStartFor(Schedule.TimesPerMonth(1), wed, made))
        // Due Sundays: the period runs from the Monday after the last Sunday.
        assertEquals(LocalDate.of(2026, 11, 23), Ledger.periodStartFor(Schedule.Weekly(setOf(DayOfWeek.SUNDAY)), wed, made))
        // Never before the quest existed.
        assertEquals(LocalDate.of(2026, 11, 24), Ledger.periodStartFor(Schedule.TimesPerMonth(1), wed, LocalDate.of(2026, 11, 24)))
    }

    @Test fun `monthly schedules round trip`() {
        assertEquals(Schedule.TimesPerMonth(1), HabitCodec.decodeSchedule(HabitCodec.encode(Schedule.TimesPerMonth(1))))
        assertEquals("once a month", HabitCodec.describe(Schedule.TimesPerMonth(1)))
        assertEquals("2× a month", HabitCodec.describe(Schedule.TimesPerMonth(2)))
        assertEquals(Schedule.Daily, HabitCodec.decodeSchedule("permonth:40"))
    }
}
