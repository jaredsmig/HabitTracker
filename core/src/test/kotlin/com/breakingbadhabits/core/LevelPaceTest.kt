package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The curve and the pace: what a level costs in good days, and how long the made-up history
 * ([SyntheticHistory], about 15 quests a day) takes to climb it in each tier.
 */
class LevelPaceTest {
    // ------------------------------------------------------------------ the curve

    @Test fun `the curve passes through its points`() {
        assertEquals(3.0, Leveling.goodDays(1), 1e-9)
        assertEquals(5.0, Leveling.goodDays(3), 1e-9)
        assertEquals(7.0, Leveling.goodDays(5), 1e-9)
        assertEquals(9.8, Leveling.goodDays(7), 1e-9)
        assertEquals(14.0, Leveling.goodDays(10), 1e-9)
        assertEquals(22.0, Leveling.goodDays(15), 1e-9)
        assertEquals(30.0, Leveling.goodDays(20), 1e-9)
        // Then one good day more each level.
        assertEquals(31.0, Leveling.goodDays(21), 1e-9)
        assertEquals(40.0, Leveling.goodDays(30), 1e-9)
        // A good day is 100 XP.
        assertEquals(300L, Leveling.xpToNext(1))
        assertEquals(1_400L, Leveling.xpToNext(10))
        assertEquals(3_000L, Leveling.xpToNext(20))
    }

    @Test fun `the curve only ever rises and is the same every time`() {
        var last = 0.0
        for (level in 1..80) {
            val d = Leveling.goodDays(level)
            assertTrue("level $level", d > last)
            last = d
        }
        assertEquals((1..80).map { Leveling.xpToNext(it) }, (1..80).map { Leveling.xpToNext(it) })
        assertEquals(1_800L, Leveling.totalXpFor(5)) // 3 + 4 + 5 + 6 good days
        assertEquals(18.0, Leveling.goodDaysTo(5), 1e-9)
    }

    @Test fun `good days to the next level and in words`() {
        assertEquals(3.0, Leveling.goodDaysToNext(0)!!, 1e-9)
        assertEquals(4.0, Leveling.goodDaysToNext(0, multiplier = 0.75)!!, 1e-9)
        assertEquals(null, Leveling.goodDaysToNext(0, multiplier = 0.0))
        assertEquals("less than a good day", Leveling.goodDaysText(0.5))
        assertEquals("≈ 1 good day", Leveling.goodDaysText(1.1))
        assertEquals("≈ 1.5 good days", Leveling.goodDaysText(1.4))
        assertEquals("≈ 4 good days", Leveling.goodDaysText(4.2))
    }

    // ------------------------------------------------------------------ the pace

    private fun firstDays(ledger: Ledger): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        var xp = 0L
        ledger.days.values.forEachIndexed { i, d ->
            xp += d.xp - d.xpLost
            val lv = Leveling.progressFor(xp).level
            (1..lv).forEach { out.putIfAbsent(it, i + 1) }
        }
        return out
    }

    /** [rate] of everything done every day (no bad days), in [tier]. */
    private fun pace(tier: Difficulty, rate: Double, days: Int = 320) =
        firstDays(SyntheticHistory.ledger(days, tier.rules, rate, badRate = rate))

    @Test fun `ranks land at real-time milestones under strong play`() {
        // About 90% of every day done, as The Cook.
        val first = pace(Difficulty.COOK, 0.9, days = 400)
        fun rankDay(r: Rank) = first.getValue(r.minLevel)
        assertTrue(rankDay(Rank.DESERT_COOK) in 2..6)              // a few days
        assertTrue(rankDay(Rank.RISING) in 6..11)                  // about a week
        assertTrue(rankDay(Rank.HEISENBERG) in 16..25)             // about three weeks
        assertTrue(rankDay(Rank.SUPERLAB) in 38..52)               // about six weeks
        assertTrue(rankDay(Rank.EMPIRE) in 80..100)                // about three months
        assertTrue(rankDay(Rank.THE_ONE_WHO_KNOCKS) in 150..185)   // five to six months
        assertTrue(rankDay(Rank.SAY_MY_NAME) in 340..400)          // about a year
    }

    @Test fun `doing everything climbs the same in every tier`() {
        val all = Difficulty.entries.map { pace(it, 1.0, days = 120) }
        assertEquals(all[0], all[1])
        assertEquals(all[1], all[2])
        assertEquals(15, all[0].getValue(5)) // 18 good days: 15 days at 120 XP
    }

    @Test fun `a harder tier is slower on the same weaker play`() {
        val lv = 5
        val teacher = pace(Difficulty.TEACHER, 0.75, days = 120)[lv]!!
        val cook = pace(Difficulty.COOK, 0.75, days = 120)[lv]!!
        assertTrue("$teacher < $cook", teacher < cook)
        // The One Who Knocks loses half a level on a blank day and starts losing below 90%:
        // three quarters a day never gets there.
        assertEquals(null, pace(Difficulty.KNOCKS, 0.75, days = 120)[lv])
    }

    @Test fun `better play gets there sooner, worse play later`() {
        val hat = Rank.HEISENBERG.minLevel
        val all = pace(Difficulty.COOK, 1.0, days = 60).getValue(hat)
        val strong = pace(Difficulty.COOK, 0.9, days = 60).getValue(hat)
        val weaker = pace(Difficulty.COOK, 0.75, days = 60).getValue(hat)
        assertTrue("$all < $strong < $weaker", all < strong && strong < weaker)
    }

    /**
     * Before and after, on the same made-up history (about 15 quests a day, 85% of each quest
     * done, one bad day in ten). Before: Leveling that makes sense (20 XP a quest, 300 XP good
     * days, hat at level 7). After: the share of the day, the good-days curve and The Cook's
     * losses. Numbers from this replay; [SyntheticHistory] is seeded, so they don't move.
     */
    @Test fun `before and after on a realistic history`() {
        val l = SyntheticHistory.ledger(120)
        val first = firstDays(l)
        // A month in: around level 6, Heisenberg already.
        assertEquals(Rank.HEISENBERG, Rank.forLevel(Leveling.progressFor(
            l.days.values.take(30).sumOf { it.xp - it.xpLost }).level))
        assertTrue(first.getValue(5) in 18..26)
        assertTrue(first.getValue(10) in 85..100)
        assertTrue(l.days.values.any { it.xpLost > 0 }) // bad days cost something
    }
}
