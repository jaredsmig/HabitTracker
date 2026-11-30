package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Heat relative to the size of the day: a blank day adds 40 however many quests it had, half a
 * day adds 20, and a skip weighs a third of a miss. See [Ledger.heatFor].
 */
class RelativeHeatTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val sun = mon.plusDays(6)

    private fun habit(id: Long, schedule: Schedule = Schedule.Daily, target: Int = 1) =
        Habit(id, "h$id", "•", schedule, target = target, createdOn = mon)

    private val twelve = (1L..12L).map { habit(it) }

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin> = emptyList(),
        today: LocalDate,
        marks: List<DayMark> = emptyList(),
        rules: PenaltyRules = PenaltyRules.KNOCKS,
    ) = Ledger.compute(habits, checkins, emptyMap(), mon, today, marks, rules = rules)

    private fun done(ids: LongRange, day: LocalDate) = ids.map { Checkin(it, day, 1) }
    private fun skip(ids: LongRange, day: LocalDate) = ids.map { DayMark(it, day, MarkKind.SKIP) }

    // ------------------------------------------------------------------ the formula

    @Test fun `the formula`() {
        assertEquals(40, Ledger.heatFor(misses = 12, skips = 0, judged = 12))
        assertEquals(40, Ledger.heatFor(misses = 1, skips = 0, judged = 1))
        assertEquals(20, Ledger.heatFor(misses = 6, skips = 0, judged = 12))
        assertEquals(13, Ledger.heatFor(misses = 0, skips = 12, judged = 12))
        assertEquals(3, Ledger.heatFor(misses = 1, skips = 0, judged = 12))
        assertEquals(0, Ledger.heatFor(misses = 0, skips = 0, judged = 0))
        assertEquals(0, Ledger.heatFor(misses = 0, skips = 0, judged = 12))
    }

    // ------------------------------------------------------------------ finished days

    @Test fun `a blank day is 40 however many quests it had`() {
        assertEquals(40, ledger(twelve, today = tue).heat)
        assertEquals(40, ledger(listOf(habit(1)), today = tue).heat)
        val day = ledger(twelve, today = tue).day(mon)!!
        assertEquals(12, day.heatJudged)
        assertEquals(12, day.heatMisses)
    }

    @Test fun `missing half the day is 20`() {
        val l = ledger(twelve, done(1L..6L, mon), today = tue)
        val day = l.day(mon)!!
        assertEquals(12, day.heatJudged)
        assertEquals(6, day.heatMisses)
        assertEquals(20, Ledger.heatFor(day.heatMisses, day.heatSkips, day.heatJudged))
        // The work done cools 5 the same night.
        assertEquals(20 - Ledger.HEAT_COOL_ACTIVE, l.heat)
    }

    @Test fun `a skip weighs a third of a miss`() {
        // All twelve skipped: a third of a blank day.
        assertEquals(13, ledger(twelve, marks = skip(1L..12L, mon), today = tue).heat)
        // Three skipped, nine missed: 40 × (9 + 3/3) / 12 = 33.
        assertEquals(33, ledger(twelve, marks = skip(1L..3L, mon), today = tue).heat)
        // Three skipped, nine done: 40 × (3/3) / 12 = 3, which the work then cools away.
        val mostlyDone = ledger(twelve, done(4L..12L, mon), today = tue, marks = skip(1L..3L, mon)).day(mon)!!
        assertEquals(3, Ledger.heatFor(mostlyDone.heatMisses, mostlyDone.heatSkips, mostlyDone.heatJudged))
    }

    @Test fun `a day with nothing judged adds nothing`() {
        // Only flexible quests mid-week, a one-off, and a snoozed quest: nothing judged on Monday.
        val habits = listOf(habit(1, Schedule.TimesPerWeek(3)), habit(2, Schedule.UntilDone), habit(3))
        val l = ledger(habits, today = tue, marks = listOf(DayMark(3, mon, MarkKind.SNOOZE)))
        assertEquals(0, l.day(mon)!!.heatJudged)
        assertEquals(0, l.heat)
    }

    @Test fun `a shield still absorbs a whole day`() {
        val habits = twelve
        // The Chemistry Teacher starts with a shield; Thursday is blank.
        val checkins = listOf(mon, tue, wed).flatMap { done(1L..12L, it) }
        val l = ledger(habits, checkins, today = thu.plusDays(1), rules = PenaltyRules.TEACHER)
        assertTrue(l.day(thu)!!.shieldUsed)
        assertEquals(0, l.heat)
    }

    @Test fun `a doubled quest counts twice in the day`() {
        // Snoozed Monday, owed twice on Tuesday beside one other quest; nothing done Tuesday.
        val l = ledger(listOf(habit(1), habit(2)), done(2L..2L, mon), today = wed,
            marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)))
        val day = l.day(tue)!!
        assertEquals(3, day.heatJudged)
        assertEquals(3, day.heatMisses)
    }

    // ------------------------------------------------------------------ today

    @Test fun `a twelve-quest day left blank shows 40 tonight, not 96`() {
        val l = ledger(twelve, today = mon)
        assertEquals(0, l.heat)
        assertEquals(40, l.pendingHeat)
    }

    @Test fun `pending heat is what midnight then applies`() {
        // Nothing done today: tonight's figure is tomorrow's heat (no work, so no cooling).
        val today = ledger(twelve, today = mon)
        assertEquals(today.heat + today.pendingHeat, ledger(twelve, today = tue).heat)

        // With three skipped: their 3 shows at once, the other 30 waits for midnight.
        val marks = skip(1L..3L, mon)
        val skipped = ledger(twelve, today = mon, marks = marks)
        assertEquals(3, skipped.heat)
        assertEquals(30, skipped.pendingHeat)
        assertEquals(33, ledger(twelve, today = tue, marks = marks).heat)
    }

    @Test fun `pending heat counts a make-up whose window closes tonight`() {
        val h = habit(1, Schedule.Weekly(setOf(DayOfWeek.TUESDAY), graceDays = 1))
        val inWindow = ledger(listOf(h), today = wed)
        assertEquals(40, inWindow.pendingHeat)
        assertEquals(40, ledger(listOf(h), today = thu).heat)
        // On Tuesday itself nothing is owed tonight: the make-up window opens instead.
        assertEquals(0, ledger(listOf(h), today = tue).pendingHeat)
    }

    @Test fun `pending heat counts a week judged tonight`() {
        val sundayOnly = habit(1, Schedule.Weekly(setOf(DayOfWeek.SUNDAY)))
        val flex = habit(2, Schedule.TimesPerWeek(3))
        val habits = listOf(sundayOnly, flex)
        val checkins = listOf(Checkin(2, mon, 1))
        // Sunday: one Sunday quest plus three sessions of the week judged; one session done.
        val l = ledger(habits, checkins, today = sun)
        assertEquals(30, l.pendingHeat)
        assertEquals(30, ledger(habits, checkins, today = sun.plusDays(1)).heat)
    }

    @Test fun `a banked shield shows nothing pending, and takes it at midnight`() {
        val checkins = listOf(mon, tue, wed).flatMap { done(1L..12L, it) }
        val l = ledger(twelve, checkins, today = thu, rules = PenaltyRules.TEACHER)
        assertEquals(1, l.shields)
        assertEquals(0, l.pendingHeat)
        assertEquals(0, ledger(twelve, checkins, today = thu.plusDays(1), rules = PenaltyRules.TEACHER).heat)
    }

    @Test fun `the skip menu's figure is what the skip then adds`() {
        val before = ledger(twelve, today = mon)
        val row = before.day(mon)!!.habits.first()
        val cost = before.heatForSkip(row)
        assertEquals(1, cost) // 40 × (1/3) / 12
        val after = ledger(twelve, today = mon, marks = skip(1L..1L, mon))
        assertEquals(before.heat + cost, after.heat)
        assertEquals(cost, after.heatForSkip(after.day(mon)!!.habits.first { it.habit.id == 1L }))

        // A one-quest day: the skip is the whole day's third.
        val alone = ledger(listOf(habit(1)), today = mon)
        assertEquals(13, alone.heatForSkip(alone.day(mon)!!.habits.single()))
    }
}
