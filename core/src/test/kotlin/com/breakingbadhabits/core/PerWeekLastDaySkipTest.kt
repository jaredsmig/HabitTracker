package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Skipping an N-a-week quest on the week's last day. Every session still owed that tonight
 * settles is its own skip: the day's first [Ledger.CHEAP_SKIPS_PER_DAY] skips (counting any on
 * other quests) cost a third of a miss, the rest a full miss. A skip never costs more than
 * leaving the same sessions undone.
 */
class PerWeekLastDaySkipTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val week = (0L..6L).map { mon.plusDays(it) }
    private val sat = week[5]
    private val sun = week[6]
    private val nextMon = mon.plusDays(7)

    private fun yoga(id: Long = 1, times: Int = 3, rule: AutoRule = AutoRule.None) =
        Habit(id, "Yoga", "•", Schedule.TimesPerWeek(times), autoRule = rule, createdOn = mon)

    private fun daily(id: Long) = Habit(id, "d$id", "•", Schedule.Daily, createdOn = mon)

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin> = emptyList(),
        marks: List<DayMark> = emptyList(),
        today: LocalDate = nextMon,
        rules: PenaltyRules = PenaltyRules.KNOCKS,
        paused: Set<LocalDate> = emptySet(),
        health: Map<LocalDate, HealthDay> = emptyMap(),
    ) = Ledger.compute(habits, checkins, health, mon, today, marks, rules = rules, paused = paused)

    private fun did(id: Long, vararg days: LocalDate) = days.map { Checkin(id, it, 1) }
    private fun skip(id: Long, day: LocalDate) = DayMark(id, day, MarkKind.SKIP)
    private fun row(l: Ledger, day: LocalDate, id: Long = 1) = l.day(day)!!.habits.first { it.habit.id == id }

    /** The day's misses and skips in thirds of a miss: what its heat comes from. */
    private fun thirds(l: Ledger, day: LocalDate) = l.day(day)!!.let { Ledger.missThirds(it.heatMisses, it.heatSkips) }

    // ------------------------------------------------------------------ when it's offered

    @Test fun `only the last day of the week offers skip`() {
        val habits = listOf(yoga())
        for (day in week.dropLast(1)) {
            assertFalse("$day", row(ledger(habits, today = day), day).canSkip)
        }
        val sunday = row(ledger(habits, today = sun), sun)
        assertTrue(sunday.canSkip)
        assertEquals(1, sunday.lastDayOwed)
    }

    @Test fun `a week already met has nothing to skip on Sunday`() {
        val l = ledger(listOf(yoga()), did(1, week[0], week[1], week[2]), today = sun)
        assertTrue(l.day(sun)!!.habits.none { it.habit.id == 1L && it.canSkip })
    }

    @Test fun `with Sunday paused, Saturday is the last day`() {
        val l = ledger(listOf(yoga()), today = sat, paused = setOf(sun))
        assertTrue(row(l, sat).canSkip)
    }

    @Test fun `a skip mark on an earlier day changes nothing`() {
        val plain = ledger(listOf(yoga()))
        val marked = ledger(listOf(yoga()), marks = listOf(skip(1, week[4])))
        assertEquals(plain.heat, marked.heat)
        assertFalse(row(marked, week[4]).skipped)
    }

    // ------------------------------------------------------------------ one session owed

    @Test fun `one session owed on Sunday costs a third of a miss when skipped`() {
        val undone = ledger(listOf(yoga()), today = nextMon)
        val skipped = ledger(listOf(yoga()), marks = listOf(skip(1, sun)), today = nextMon)
        val r = row(skipped, sun)
        assertTrue(r.skipped)
        assertEquals(0L, r.xp)
        assertEquals(3, thirds(undone, sun))
        assertEquals(1, thirds(skipped, sun))
        assertEquals(1, skipped.day(sun)!!.heatSkips)
        assertEquals(0, skipped.day(sun)!!.heatMisses)
        assertTrue(skipped.heat < undone.heat)
        // The session is settled tonight either way: it can't be judged again.
        assertEquals(undone.day(sun)!!.heatJudged, skipped.day(sun)!!.heatJudged)
    }

    @Test fun `the Sunday skip shares the day's two cheap skips with other quests`() {
        val habits = listOf(daily(2), daily(3), yoga())
        // Two daily skips first: the yoga skip is the day's third, a full miss.
        val l = ledger(habits, marks = listOf(skip(2, sun), skip(3, sun), skip(1, sun)), today = nextMon)
        assertEquals(3, l.day(sun)!!.heatSkips)
        assertEquals(1 + 1 + 3, thirds(l, sun))
    }

    // ------------------------------------------------------------------ several sessions owed

    /**
     * A yoga quest filled by Health Connect, under a tier that waits for silent data: nothing
     * reported all week, then data arrives on Sunday, so Sunday settles all three sessions.
     */
    private fun silentWeek(marks: List<DayMark>, extra: List<Habit> = emptyList()) = ledger(
        listOf(yoga(rule = AutoRule.Exercise(setOf(ExerciseKind.YOGA)))) + extra,
        marks = marks, today = nextMon, rules = PenaltyRules.COOK,
        health = mapOf(sun to HealthDay(sun, steps = 5_000)),
    )

    @Test fun `three sessions owed on Sunday are three skips`() {
        val undone = silentWeek(emptyList())
        val skipped = silentWeek(listOf(skip(1, sun)))
        assertEquals(3, row(undone, sun).lastDayOwed)
        val r = row(skipped, sun)
        assertTrue(r.skipped)
        assertEquals(3, r.skipOccurrences)
        assertEquals(3, skipped.day(sun)!!.heatSkips)
        // Two cheap skips (a third each) and one full miss, against three full misses.
        assertEquals(1 + 1 + 3, thirds(skipped, sun))
        assertEquals(9, thirds(undone, sun))
        assertTrue(skipped.heat < undone.heat)
    }

    @Test fun `a session synced after the skip keeps the rest skipped, so doing one never costs more`() {
        // Skipped all three, then Health Connect brings in a yoga session for Sunday.
        val synced = mapOf(sun to HealthDay(sun, steps = 5_000, exercises = setOf(ExerciseKind.YOGA)))
        val habit = yoga(rule = AutoRule.Exercise(setOf(ExerciseKind.YOGA)))
        val after = ledger(listOf(habit), marks = listOf(skip(1, sun)), today = nextMon,
            rules = PenaltyRules.COOK, health = synced)
        val skippedAll = silentWeek(listOf(skip(1, sun)))
        assertTrue(row(after, sun).complete)
        assertEquals(2, after.day(sun)!!.heatSkips)
        assertEquals(0, after.day(sun)!!.heatMisses)
        assertTrue(thirds(after, sun) <= thirds(skippedAll, sun))
        assertTrue(after.heat <= skippedAll.heat)
    }

    @Test fun `a skipped session reads as skipped, not lost`() {
        val l = ledger(listOf(yoga()), did(1, week[0], week[2]), marks = listOf(skip(1, sun)), today = sun)
        val r = row(l, sun)
        assertEquals(2, r.weekDone)
        assertEquals(0, r.weekLost)
        // Left undone, the same session reads as lost.
        assertEquals(1, row(ledger(listOf(yoga()), did(1, week[0], week[2]), today = sun), sun).weekLost)
    }

    @Test fun `several sessions skipped reset the streak, as several skips in a week do`() {
        val skipped = silentWeek(listOf(skip(1, sun)))
        assertTrue(row(skipped, sun).skipBrokeStreak)
    }

    @Test fun `one session skipped is the week's free skip and holds the streak`() {
        val l = ledger(listOf(yoga()), did(1, week[0], week[2]), marks = listOf(skip(1, sun)), today = nextMon)
        val r = row(l, sun)
        assertTrue(r.skipped)
        assertFalse(r.skipBrokeStreak)
        assertEquals(2, l.streaks[1L])
        // Left undone, the short week breaks it.
        assertEquals(0, ledger(listOf(yoga()), did(1, week[0], week[2]), today = nextMon).streaks[1L])
    }

    // ------------------------------------------------------------------ never dearer than undone

    @Test fun `skipping never costs more than leaving the same sessions undone`() {
        for (owed in 1..3) for (otherSkips in 0..3) {
            val others = (10L until 10L + otherSkips).map(::daily)
            val otherMarks = others.map { skip(it.id, sun) }
            val habits = listOf(yoga(times = owed)) + others
            val undone = ledger(habits, marks = otherMarks, today = nextMon)
            val skipped = ledger(habits, marks = otherMarks + skip(1, sun), today = nextMon)
            val sunOwed = undone.day(sun)!!.heatMissedBy[1L] ?: 0
            // Each session is its own skip, priced by its place in the day's skip count.
            assertEquals("owed $owed, other skips $otherSkips",
                Ledger.missThirds(0, otherSkips + sunOwed) - Ledger.missThirds(0, otherSkips),
                thirds(skipped, sun) - Ledger.missThirds(0, otherSkips))
            assertTrue("owed $owed, other skips $otherSkips", thirds(skipped, sun) <= thirds(undone, sun))
            assertTrue("owed $owed, other skips $otherSkips", skipped.heat <= undone.heat)
        }
    }

    // ------------------------------------------------------------------ today

    @Test fun `the skip menu promises the heat the skip adds`() {
        val before = ledger(listOf(yoga()), today = sun)
        val promised = before.heatForSkip(row(before, sun), sun)
        val after = ledger(listOf(yoga()), marks = listOf(skip(1, sun)), today = sun)
        assertEquals(promised, after.heat - before.heat)
        assertTrue(promised > 0)
        assertEquals(promised, after.heatForSkip(row(after, sun), sun))
    }

    @Test fun `a skipped Sunday no longer warns it's the last chance`() {
        val l = ledger(listOf(yoga()), marks = listOf(skip(1, sun)), today = sun)
        assertFalse(row(l, sun).mustToday)
        assertTrue(row(l, sun).canSkip)
    }

    @Test fun `the swipe preview offers the skip on Sunday`() {
        val replay = Replay(listOf(yoga()), emptyList(), emptyMap(), mon, sun)
        val base = replay.run()
        val p = WhatIf.preview(replay, base, row(base, sun), sun, canCheck = true, canSkip = true, canSnooze = false)
        assertNotNull(p.skip)
    }
}
