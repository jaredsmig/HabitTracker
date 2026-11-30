package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The score audit is written during the ledger's replay, so its rows must add up to the
 * ledger's totals exactly: every tier, long synthetic histories, pause days, shields and the
 * heat tax. Made-up data only.
 */
class ScoreAuditTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val ten = (1L..10L).map { Habit(it, "h$it", "•", Schedule.Daily, createdOn = mon) }
    private fun day(n: Int): LocalDate = mon.plusDays(n.toLong())

    /** Ten quests a day; [done] says how many were done each day from Monday. Today is the day after. */
    private fun ledger(rules: PenaltyRules, vararg done: Int, paused: Set<LocalDate> = emptySet()): Ledger {
        val checkins = done.withIndex().flatMap { (i, n) -> (1L..n.toLong()).map { Checkin(it, day(i), 1) } }
        return Ledger.compute(ten, checkins, emptyMap(), mon, day(done.size), rules = rules, paused = paused)
    }

    /** Everything the audit promises about [ledger]. */
    private fun assertAddsUp(ledger: Ledger) {
        val audit = ledger.audit
        assertEquals(ledger.days.keys.toList(), audit.map { it.date })
        assertEquals(0L, audit.first().xpBefore)
        assertEquals(0, audit.first().heatBefore)
        assertEquals(ledger.totalXp, audit.sumOf { it.netXp })
        assertEquals(ledger.totalXp, audit.last().xpAfter)
        assertEquals(ledger.heat, audit.last().heatAfter)
        assertEquals(ledger.shields, audit.last().shieldsAfter)
        assertEquals(ledger.level.level, audit.last().levelAfter)
        assertEquals(ledger.heat, audit.sumOf { it.heatChange })
        audit.zipWithNext { a, b ->
            assertEquals("xp carries into ${b.date}", a.xpAfter, b.xpBefore)
            assertEquals("heat carries into ${b.date}", a.heatAfter, b.heatBefore)
            assertEquals("shields carry into ${b.date}", a.shieldsAfter, b.shieldsBefore)
        }
        audit.forEach { a ->
            val d = ledger.day(a.date)!!
            assertEquals("${a.date} net", a.earnedXp + a.milestoneXp - a.decayXp, a.netXp)
            assertEquals("${a.date} earned", d.xp, a.earnedXp + a.milestoneXp)
            assertEquals("${a.date} loss", d.xpLost, a.decayXp)
            assertEquals("${a.date} heat start", d.heatAtStart, a.heatBefore)
            assertEquals("${a.date} share", d.doneShare, a.doneShare)
            assertEquals("${a.date} shield", d.shieldUsed, a.shieldUsed)
            if (!a.heatCapped && !a.heatWiped) {
                assertEquals("${a.date} heat", a.heatBefore + a.heatAdded - a.heatCooled, a.heatAfter)
            }
            assertTrue(a.taxXp >= 0)
            assertEquals(Leveling.progressFor(a.xpBefore).level, a.levelBefore)
            assertEquals(Leveling.progressFor(a.xpAfter).level, a.levelAfter)
        }
    }

    @Test fun `long histories add up in every tier`() {
        for (rules in listOf(PenaltyRules.TEACHER, PenaltyRules.COOK, PenaltyRules.KNOCKS)) {
            assertAddsUp(SyntheticHistory.ledger(120, rules))
            assertAddsUp(SyntheticHistory.ledger(90, rules, rate = 0.4, badRate = 0.1))
        }
    }

    @Test fun `a perfect day shows its base and boost`() {
        val l = ledger(PenaltyRules.KNOCKS, 10)
        val a = l.audit.first()
        assertTrue(a.finished)
        assertEquals(10, a.questsDue)
        assertEquals(10, a.questsDone)
        assertEquals(0, a.questsMissed)
        assertEquals(Leveling.GOOD_DAY_XP.toLong(), a.baseXp)
        assertEquals(Leveling.PERFECT_BONUS.toLong(), a.perfectBonus)
        assertEquals(0L, a.taxXp)
        assertEquals(Ledger.HEAT_COOL_PERFECT, a.heatCooled)
        assertAddsUp(l)
    }

    @Test fun `a skip pays nothing and is not shown as tax`() {
        // Nine done, one skipped, no heat yet: the base is 90 and nothing is taxed.
        val checkins = (1L..9L).map { Checkin(it, mon, 1) }
        val l = Ledger.compute(ten, checkins, emptyMap(), mon, day(1), rules = PenaltyRules.COOK,
            marks = listOf(DayMark(10, mon, MarkKind.SKIP)))
        val a = l.audit.first()
        assertEquals(90L, a.baseXp)
        assertEquals(0L, a.perfectBonus)
        assertEquals(0L, a.taxXp)
        assertAddsUp(l)
    }

    @Test fun `a weak day shows its misses, heat and loss`() {
        val l = ledger(PenaltyRules.KNOCKS, 10, 10, 10, 10, 2)
        val a = l.audit[4]
        assertEquals(8, a.questsMissed)
        assertEquals(8, a.missed)
        assertEquals(10, a.judged)
        assertEquals(20L, a.baseXp)
        assertEquals(0L, a.perfectBonus)
        assertEquals(Ledger.heatFor(8, 0, 10), a.heatAdded)
        assertTrue(a.decayXp > 0)
        assertAddsUp(l)
    }

    @Test fun `heat tax shows on hot days`() {
        val l = ledger(PenaltyRules.KNOCKS, 0, 0, 0, 0, 5, 5)
        assertTrue(l.audit.any { it.taxPercent > 0 && it.taxXp > 0 })
        assertAddsUp(l)
    }

    @Test fun `a shield taking a day is written down`() {
        val l = ledger(PenaltyRules.TEACHER, 2)
        val a = l.audit.first()
        assertTrue(a.shieldUsed)
        assertEquals(1, a.shieldsBefore)
        assertEquals(0, a.shieldsAfter)
        assertEquals(0L, a.decayXp)
        assertEquals(0, a.heatAdded)
        assertEquals(Ledger.heatFor(8, 0, 10), a.heatSaved)
        assertAddsUp(l)
    }

    @Test fun `earning a shield is written down`() {
        val l = ledger(PenaltyRules.COOK, 10, 10, 10, 10, 10, 10, 10)
        assertEquals(1, l.audit.count { it.shieldEarned })
        assertTrue(l.audit[6].shieldEarned)
        assertAddsUp(l)
    }

    @Test fun `pause days and today`() {
        val l = ledger(PenaltyRules.COOK, 10, 0, 10, paused = setOf(day(1)))
        val paused = l.audit[1]
        assertTrue(paused.paused)
        assertEquals(0, paused.heatAdded)
        assertEquals(0, paused.questsMissed)
        assertEquals(0L, paused.decayXp)
        val today = l.audit.last()
        assertFalse(today.finished)
        assertEquals(l.today, today.date)
        assertEquals(0, today.heatCooled)
        assertEquals(0, today.questsMissed)
        assertAddsUp(l)
    }
}
