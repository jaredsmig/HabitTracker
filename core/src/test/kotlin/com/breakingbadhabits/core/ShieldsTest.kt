package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Shields per difficulty tier. A strong day (90% or more done) builds toward one; a finished day
 * below the tier's safe line spends one: no XP lost, no heat for the misses, streaks kept.
 *  - Chemistry Teacher: hold 2, start with 1, earn one when 5 of the last 7 finished days were strong.
 *  - The Cook: hold 1, start with 0, earn one for 7 strong days in a row.
 *  - The One Who Knocks: none.
 */
class ShieldsTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val teacher = PenaltyRules.TEACHER
    private val cook = PenaltyRules.COOK
    private val knocks = PenaltyRules.KNOCKS

    private val ten = (1L..10L).map { Habit(it, "h$it", "•", Schedule.Daily, createdOn = mon) }
    private fun day(n: Int): LocalDate = mon.plusDays(n.toLong())

    /** Ten quests a day; [shares] says how many were done each day from Monday (10 = all). */
    private fun ledger(rules: PenaltyRules, vararg done: Int, paused: Set<LocalDate> = emptySet()): Ledger {
        val checkins = done.withIndex().flatMap { (i, n) -> (1L..n.toLong()).map { Checkin(it, day(i), 1) } }
        return Ledger.compute(ten, checkins, emptyMap(), mon, day(done.size), rules = rules, paused = paused)
    }

    // ------------------------------------------------------------------ the tiers

    @Test fun `each tier's shield numbers`() {
        assertEquals(2, teacher.maxShields)
        assertEquals(1, teacher.startShields)
        assertEquals(5, teacher.strongDaysPerShield)
        assertEquals(7, teacher.shieldWindow)
        assertEquals(1, cook.maxShields)
        assertEquals(0, cook.startShields)
        assertEquals(7, cook.strongDaysPerShield)
        assertEquals(null, cook.shieldWindow)
        assertFalse(knocks.shields)
        assertTrue(Difficulty.TEACHER.blurb.contains("5 strong days out of the last 7"))
        assertTrue(Difficulty.COOK.blurb.contains("7 strong days in a row"))
        assertTrue(Difficulty.KNOCKS.blurb.contains("no shields"))
    }

    @Test fun `the shield chip`() {
        assertEquals("🛡 1 · 4 of last 7 strong", teacher.shieldChip(1, 4))
        assertEquals("🛡 0 · 4/7 in a row", cook.shieldChip(0, 4))
        assertEquals("🛡 2 · full", teacher.shieldChip(2, 0))
        assertEquals(null, knocks.shieldChip(0, 0))
    }

    @Test fun `the teacher starts with one, the cook with none`() {
        assertEquals(1, ledger(teacher).shields)
        assertEquals(0, ledger(cook).shields)
        assertEquals(0, ledger(knocks).shields)
    }

    // ------------------------------------------------------------------ earning

    @Test fun `the cook earns one for seven strong days in a row`() {
        val six = ledger(cook, 10, 10, 9, 10, 10, 9)
        assertEquals(0, six.shields)
        assertEquals(6, six.shieldProgress)
        val seven = ledger(cook, 10, 10, 9, 10, 10, 9, 10)
        assertEquals(1, seven.shields)
        assertEquals(0, seven.shieldProgress)
    }

    @Test fun `for the cook a day that isn't strong starts the count again`() {
        // Six strong, one at 80% (not strong, but safe: no shield spent), then six more strong.
        val l = ledger(cook, 10, 10, 10, 10, 10, 10, 8, 10, 10, 10, 10, 10, 10)
        assertEquals(0, l.shields)
        assertEquals(6, l.shieldProgress)
        assertEquals(1, ledger(cook, 10, 10, 10, 10, 10, 10, 8, 10, 10, 10, 10, 10, 10, 10).shields)
    }

    @Test fun `a paused day neither breaks nor counts toward the cook's run`() {
        val l = ledger(cook, 10, 10, 10, 0, 10, 10, 10, 10, paused = setOf(day(3)))
        assertEquals(1, l.shields)
    }

    @Test fun `the teacher earns one when five of the last seven days were strong`() {
        // Starts with 1. Spend it on a weak Monday, then: S S W S W S S → the 7th day has 5 strong.
        val l = ledger(teacher, 3, 10, 10, 6, 10, 6, 10)
        assertTrue(l.day(mon)!!.shieldUsed)
        assertEquals(0, l.shields)
        assertEquals(4, l.shieldProgress)
        val earned = ledger(teacher, 3, 10, 10, 6, 10, 6, 10, 10)
        assertEquals(1, earned.shields)
        assertEquals(0, earned.shieldProgress)
    }

    @Test fun `after the teacher earns one the window starts again`() {
        // Spend the starting shield, earn one on the fifth strong day, then one more strong day
        // doesn't earn again: only days after the earning day count.
        val l = ledger(teacher, 3, 10, 10, 10, 10, 10, 10)
        assertEquals(1, l.shields)
        assertEquals(1, l.shieldProgress)
    }

    @Test fun `the teacher's window only looks at the last seven days`() {
        // Spend the start shield; then strong, strong, then four weak-but-safe days, then strong
        // twice: 4 strong in the whole run, and never 5 in any 7.
        val l = ledger(teacher, 3, 10, 10, 7, 7, 7, 7, 10, 10, 10)
        assertEquals(0, l.shields)
        assertEquals(3, l.shieldProgress)
    }

    @Test fun `shields cap and progress holds at the cap`() {
        val strong = IntArray(30) { 10 }
        val t = ledger(teacher, *strong)
        assertEquals(teacher.maxShields, t.shields)
        val c = ledger(cook, *strong)
        assertEquals(cook.maxShields, c.shields)
        assertEquals(0, c.shieldProgress)
    }

    @Test fun `the one who knocks never has a shield`() {
        val l = ledger(knocks, *IntArray(20) { 10 }, 0)
        assertEquals(0, l.shields)
        assertFalse(l.days.values.any { it.shieldUsed })
    }

    // ------------------------------------------------------------------ spending

    @Test fun `a shield is spent only below the safe line`() {
        // The teacher starts with one. 70% done is above her 60% line: kept.
        val safe = ledger(teacher, 7)
        assertFalse(safe.day(mon)!!.shieldUsed)
        assertEquals(1, safe.shields)
        // 50% is below it: spent.
        val weak = ledger(teacher, 5)
        assertTrue(weak.day(mon)!!.shieldUsed)
        assertEquals(0, weak.shields)
    }

    @Test fun `a safe day with misses keeps its shield and pays its heat`() {
        val l = ledger(teacher, 7, 10)
        assertFalse(l.day(mon)!!.shieldUsed)
        // 3 of 10 missed: 12 heat, less the night's cooling for a day with work in it.
        assertEquals(Ledger.heatFor(3, 0, 10) - Ledger.HEAT_COOL_ACTIVE - teacher.dailyDecay, l.day(day(1))!!.heatAtStart)
    }

    @Test fun `a shield takes the loss, the heat and the broken streaks`() {
        // Seven strong days earn the cook a shield; the eighth is blank.
        val shielded = ledger(cook, 10, 10, 10, 10, 10, 10, 10, 0)
        val blank = shielded.day(day(7))!!
        assertTrue(blank.shieldUsed)
        assertEquals(0L, blank.xpLost)
        assertEquals(0, shielded.heat)
        assertEquals(7, shielded.streaks[1L])
        assertEquals(0, shielded.shields)
        // The knocker's same week: the blank day costs XP, heat and every streak.
        val bare = ledger(knocks, 10, 10, 10, 10, 10, 10, 10, 0)
        assertTrue(bare.day(day(7))!!.xpLost > 0)
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY, bare.heat)
        assertEquals(0, bare.streaks[1L])
    }

    @Test fun `a shield doesn't cover skip heat`() {
        val marks = (6L..10L).map { DayMark(it, mon, MarkKind.SKIP) }
        // 5 skipped, 5 missed: (10 − 5 − 5/3) / 10 = 33% done, below the teacher's line.
        val l = Ledger.compute(ten, emptyList(), emptyMap(), mon, day(1), marks, rules = teacher)
        assertTrue(l.day(mon)!!.shieldUsed)
        // The misses' heat is taken; the skips' (7) is not. Then the night's fade.
        assertEquals(Ledger.heatFor(0, 5, 10) - teacher.dailyDecay, l.heat)
        assertEquals(5, l.heat)
    }

    @Test fun `today shows a shield would be spent, so tonight loses nothing`() {
        val l = Ledger.compute(ten, emptyList(), emptyMap(), mon, mon, rules = teacher)
        assertEquals(0L, l.tonightLoss)
        assertEquals(0, l.pendingHeat)
        val bare = Ledger.compute(ten, emptyList(), emptyMap(), mon, mon, rules = knocks)
        assertTrue(bare.tonightLoss == 0L) // nothing banked yet to lose
    }

    @Test fun `the replay is deterministic`() {
        val a = ledger(teacher, 3, 10, 10, 6, 10, 6, 10, 10, 0, 0, 10)
        val b = ledger(teacher, 3, 10, 10, 6, 10, 6, 10, 10, 0, 0, 10)
        assertEquals(a.shields, b.shields)
        assertEquals(a.shieldProgress, b.shieldProgress)
        assertEquals(a.days.mapValues { it.value.shieldUsed }, b.days.mapValues { it.value.shieldUsed })
        assertEquals(a.totalXp, b.totalXp)
    }
}
