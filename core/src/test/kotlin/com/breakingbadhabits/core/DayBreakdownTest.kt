package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

/**
 * The day breakdown splits a day's XP and heat out to its quests. Its lines must add up to the
 * day's own math (the score audit). Made-up data only.
 */
class DayBreakdownTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val ten = (1L..10L).map { Habit(it, "h$it", "•", Schedule.Daily, createdOn = mon) }
    private fun day(n: Int): LocalDate = mon.plusDays(n.toLong())

    private fun ledger(
        rules: PenaltyRules,
        vararg done: Int,
        marks: List<DayMark> = emptyList(),
        paused: Set<LocalDate> = emptySet(),
    ): Ledger {
        val checkins = done.withIndex().flatMap { (i, n) -> (1L..n.toLong()).map { Checkin(it, day(i), 1) } }
        return Ledger.compute(ten, checkins, emptyMap(), mon, day(done.size), marks = marks, rules = rules, paused = paused)
    }

    private fun assertLinesAddUp(b: DayBreakdown) {
        val a = b.audit
        val all = b.missed + b.done + b.notCounted
        // Each quest's XP is rounded on its own, so the lines can be a point or so off the day's base.
        val xp = all.sumOf { it.xp }
        assertTrue("${a.date} xp $xp vs ${a.baseXp}", abs(xp - a.baseXp) <= (all.size + 1) / 2)
        if (a.finished) {
            val heat = all.sumOf { it.heat }
            assertTrue("${a.date} heat $heat vs ${a.heatAdded}", abs(heat - a.heatAdded) <= 0.5 + 1e-9)
        }
    }

    @Test fun `a weak day splits its xp and heat by quest`() {
        val l = ledger(PenaltyRules.COOK, 5)
        val b = DayBreakdown.of(l, day(0))!!
        assertEquals(5, b.done.size)
        assertEquals(5, b.missed.size)
        b.done.forEach { assertEquals(10L, it.xp) }
        b.missed.forEach {
            assertEquals(QuestDayState.MISSED, it.state)
            assertEquals(4.0, it.heat, 1e-9)
            assertEquals(10.0, it.xpMissed, 1e-9)
        }
        assertLinesAddUp(b)
        assertTrue(b.why, b.why.startsWith("You did 5 of 10 (50%)."))
        assertTrue(b.why, b.why.contains("5 misses added 20 heat"))
    }

    @Test fun `a weak day says when one more would have cleared it`() {
        val l = ledger(PenaltyRules.COOK, 5)
        val b = DayBreakdown.of(l, day(0))!!
        val a = b.audit
        if (a.decayXp > 0 && Leveling.doneShare(10, 4, 0)!! >= l.rules.safeShare) {
            assertEquals(0.6, b.oneMoreShare!!, 1e-9)
            assertTrue(b.why, b.why.contains("took ${a.decayXp} XP back"))
        } else {
            assertNull(b.oneMoreShare)
        }
    }

    @Test fun `skips cost a third of a miss for the first two, then a full miss`() {
        val skips = (8L..10L).map { DayMark(it, day(0), MarkKind.SKIP) }
        val l = ledger(PenaltyRules.COOK, 7, marks = skips)
        val b = DayBreakdown.of(l, day(0))!!
        val skipped = b.missed.filter { it.state == QuestDayState.SKIPPED }
        assertEquals(3, skipped.size)
        val third = Ledger.HEAT_FOR_BLANK_DAY / 30.0
        assertEquals(listOf(third, third, third * 3), skipped.map { it.heat })
        skipped.forEach { assertEquals(0L, it.xp); assertEquals(10.0, it.xpMissed, 1e-9) }
        assertLinesAddUp(b)
        assertTrue(b.why, b.why.contains("3 skipped"))
    }

    @Test fun `a perfect day has nothing missed and says so`() {
        val l = ledger(PenaltyRules.KNOCKS, 10)
        val b = DayBreakdown.of(l, day(0))!!
        assertTrue(b.missed.isEmpty())
        assertEquals(10, b.done.size)
        assertNull(b.oneMoreShare)
        assertTrue(b.why, b.why.contains("perfect-day boost"))
        assertLinesAddUp(b)
    }

    @Test fun `today shows what is still to do and what it would cost`() {
        val l = ledger(PenaltyRules.COOK, 10, 3)
        // Today is day(2): nothing done yet, so its open quests are "still to do".
        val b = DayBreakdown.of(l, l.today)!!
        assertTrue(!b.finished)
        assertTrue(b.missed.all { it.state == QuestDayState.OPEN })
        assertEquals(10, b.missed.size)
        assertTrue(b.why, b.why.startsWith("So far 0 of 10 done"))
    }

    @Test fun `a pause day counts nothing against you`() {
        val l = ledger(PenaltyRules.COOK, 2, paused = setOf(day(0)))
        val b = DayBreakdown.of(l, day(0))!!
        assertTrue(b.missed.isEmpty())
        assertEquals(8, b.notCounted.size)
        assertTrue(b.notCounted.all { it.heat == 0.0 })
        assertTrue(b.why, b.why.startsWith("A pause day"))
    }

    @Test fun `long histories add up day by day in every tier`() {
        for (rules in listOf(PenaltyRules.TEACHER, PenaltyRules.COOK, PenaltyRules.KNOCKS)) {
            for (l in listOf(SyntheticHistory.ledger(120, rules), SyntheticHistory.ledger(90, rules, rate = 0.4, badRate = 0.1))) {
                l.days.keys.forEach { d ->
                    val b = DayBreakdown.of(l, d)
                    assertNotNull(b)
                    assertLinesAddUp(b!!)
                }
            }
        }
    }
}
