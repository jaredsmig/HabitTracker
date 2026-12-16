package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * N-a-week quests judged on pace: a session done counts the day it's done, and a session that
 * can no longer be made up is a miss the night that becomes true, in that day's count, worth the
 * same as any other quest. See [Ledger.paceLost].
 */
class PerWeekPaceTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val week = (0L..6L).map { mon.plusDays(it) }
    private val tue = week[1]
    private val wed = week[2]
    private val thu = week[3]
    private val fri = week[4]
    private val sat = week[5]
    private val sun = week[6]
    private val nextMon = mon.plusDays(7)

    private fun perWeek(id: Long, times: Int, createdOn: LocalDate = mon, rule: AutoRule = AutoRule.None) =
        Habit(id, "w$id", "•", Schedule.TimesPerWeek(times), autoRule = rule, createdOn = createdOn)

    private fun daily(id: Long) = Habit(id, "d$id", "•", Schedule.Daily, createdOn = mon)

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin> = emptyList(),
        today: LocalDate = nextMon,
        rules: PenaltyRules = PenaltyRules.KNOCKS,
        paused: Set<LocalDate> = emptySet(),
        health: Map<LocalDate, HealthDay> = emptyMap(),
    ) = Ledger.compute(habits, checkins, health, mon.minusWeeks(1), today, rules = rules, paused = paused)

    private fun did(id: Long, vararg days: LocalDate) = days.map { Checkin(id, it, 1) }

    private fun missesOn(l: Ledger, id: Long) = week.map { l.day(it)!!.heatMissedBy[id] ?: 0 }
    private fun judgedOn(l: Ledger, id: Long) = week.map { l.day(it)!!.heatJudgedBy[id] ?: 0 }

    // ------------------------------------------------------------------ when sessions are lost

    @Test fun `a week with none done misses one each on Friday, Saturday and Sunday`() {
        val l = ledger(listOf(perWeek(1, 3)))
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 1), missesOn(l, 1))
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 1), judgedOn(l, 1))
    }

    @Test fun `once a week can only be lost on Sunday`() {
        val l = ledger(listOf(perWeek(1, 1)))
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 1), missesOn(l, 1))
    }

    @Test fun `a session done counts on the day it was done`() {
        val l = ledger(listOf(perWeek(1, 3)), did(1, mon, tue))
        assertEquals(listOf(1, 1, 0, 0, 0, 0, 1), judgedOn(l, 1))
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 1), missesOn(l, 1))
        // It pays that day, like any quest.
        assertTrue(l.day(mon)!!.habits.first { it.habit.id == 1L }.xp > 0)
    }

    @Test fun `catching up after a loss refunds nothing and loses nothing more`() {
        val l = ledger(listOf(perWeek(1, 3)), did(1, sat, sun))
        assertEquals(listOf(0, 0, 0, 0, 1, 0, 0), missesOn(l, 1))
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 1), judgedOn(l, 1))
    }

    @Test fun `sessions past the quota are judged once`() {
        val l = ledger(listOf(perWeek(1, 3)), did(1, mon, tue, wed, thu))
        assertEquals(3, judgedOn(l, 1).sum())
        assertEquals(0, missesOn(l, 1).sum())
    }

    @Test fun `a week totals the same as judging it all on Sunday`() {
        for (times in 1..3) for (mask in 0 until 128) {
            val days = week.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
            val l = ledger(listOf(perWeek(1, times)), did(1, *days.toTypedArray()))
            assertEquals("judged, $times a week, $days", times, judgedOn(l, 1).sum())
            assertEquals("missed, $times a week, $days", (times - days.size).coerceAtLeast(0), missesOn(l, 1).sum())
        }
    }

    // ------------------------------------------------------------------ worth the same as any quest

    @Test fun `a lost session weighs what a missed daily weighs`() {
        val dailies = (10L..21L).map { daily(it) }
        val all = dailies.flatMap { d -> week.map { Checkin(d.id, it, 1) } }
        val l = ledger(dailies + perWeek(1, 3), all)
        val friday = l.day(fri)!!
        assertEquals(13, friday.heatJudged)
        assertEquals(1, friday.heatMisses)
        assertEquals(3, Ledger.heatFor(friday.heatMisses, friday.heatSkips, friday.heatJudged))
        assertEquals(Ledger.heatFor(1, 0, 12), Ledger.heatFor(friday.heatMisses, 0, friday.heatJudged))
        // Sunday is no longer swollen by the whole week's sessions.
        assertEquals(13, l.day(sun)!!.heatJudged)
    }

    // ------------------------------------------------------------------ pause days and mid-week starts

    @Test fun `a pause day leaves one fewer day to fit the sessions in`() {
        // Saturday paused: after Thursday only Friday and Sunday are left for three sessions.
        val l = ledger(listOf(perWeek(1, 3)), paused = setOf(sat))
        assertEquals(listOf(0, 0, 0, 1, 1, 0, 1), missesOn(l, 1))
    }

    @Test fun `a quest started on Saturday owes its prorated share`() {
        // Two days left of three a week: one session, lost only on Sunday.
        val l = ledger(listOf(perWeek(1, 3, createdOn = sat)))
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 1), missesOn(l, 1))
    }

    // ------------------------------------------------------------------ Health Connect silence

    private val yoga = AutoRule.Exercise(setOf(ExerciseKind.YOGA))

    @Test fun `a loss waits while the source is silent and catches up when it speaks`() {
        val health = mapOf(sun to HealthDay(sun, steps = 100))
        val l = ledger(listOf(perWeek(1, 3, rule = yoga)), rules = PenaltyRules.COOK, health = health)
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 3), missesOn(l, 1))
    }

    @Test fun `a week the source was silent all through is never judged short`() {
        val l = ledger(listOf(perWeek(1, 3, rule = yoga)), rules = PenaltyRules.COOK)
        assertEquals(0, missesOn(l, 1).sum())
        assertEquals(0, judgedOn(l, 1).sum())
    }

    // ------------------------------------------------------------------ Today

    @Test fun `Friday with none done is a last-chance day and tonight's loss is pending`() {
        val l = ledger(listOf(perWeek(1, 3)), today = fri)
        val row = l.habitsOn(fri, listOf(perWeek(1, 3))).first()
        assertTrue(row.mustToday)
        assertTrue(row.strict)
        assertFalse(row.canSnooze)
        assertEquals(1, row.weekLost)
        assertEquals(40, l.pendingHeat)
        assertEquals(0, l.heat)
    }

    @Test fun `Thursday with none done still has room`() {
        val l = ledger(listOf(perWeek(1, 3)), today = thu)
        val row = l.habitsOn(thu, listOf(perWeek(1, 3))).first()
        assertFalse(row.mustToday)
        assertFalse(row.strict)
        assertTrue(row.canSnooze)
        assertEquals(0, row.weekLost)
        assertEquals(0, l.pendingHeat)
    }

    // ------------------------------------------------------------------ perfect days and streaks

    @Test fun `a day that loses a session isn't perfect`() {
        val habits = listOf(daily(10), perWeek(1, 3))
        val l = ledger(habits, did(10, *week.toTypedArray()))
        assertTrue(l.day(thu)!!.perfect)
        assertFalse(l.day(fri)!!.perfect)
    }

    @Test fun `the streak breaks the night the first session is lost`() {
        val lastMon = mon.minusWeeks(1)
        val checkins = did(1, lastMon, lastMon.plusDays(1), lastMon.plusDays(2), sat)
        val l = ledger(listOf(perWeek(1, 3, createdOn = lastMon)), checkins)
        fun streakOn(d: LocalDate) = l.day(d)!!.habits.first { it.habit.id == 1L }.streak
        assertEquals(3, streakOn(thu))
        assertEquals(0, streakOn(fri))
        // A session after the loss starts the new streak.
        assertEquals(1, streakOn(sat))
    }
}
