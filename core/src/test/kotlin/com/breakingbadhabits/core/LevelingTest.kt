package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelingTest {
    @Test fun `level 1 starts at zero`() {
        assertEquals(0L, Leveling.totalXpFor(1))
        assertEquals(1, Leveling.progressFor(0).level)
    }

    @Test fun `total xp is the sum of each step`() {
        var sum = 0L
        for (level in 1..60) {
            assertEquals("level $level", sum, Leveling.totalXpFor(level))
            sum += Leveling.xpToNext(level)
        }
    }

    @Test fun `progress splits xp into level and remainder`() {
        val at = Leveling.totalXpFor(7) + 30
        val p = Leveling.progressFor(at)
        assertEquals(7, p.level)
        assertEquals(30L, p.xpIntoLevel)
        assertEquals(Leveling.xpToNext(7), p.xpForLevel)
    }

    @Test fun `exactly enough xp reaches the level`() {
        assertEquals(15, Leveling.progressFor(Leveling.totalXpFor(15)).level)
        assertEquals(14, Leveling.progressFor(Leveling.totalXpFor(15) - 1).level)
    }

    @Test fun `streak multiplier caps at fifty percent`() {
        assertEquals(1.0, Leveling.streakMultiplier(0), 1e-9)
        assertEquals(1.25, Leveling.streakMultiplier(5), 1e-9)
        assertEquals(1.5, Leveling.streakMultiplier(40), 1e-9)
    }

    @Test fun `ranks follow levels`() {
        assertEquals(Rank.MR_WHITE, Rank.forLevel(1))
        assertEquals(Rank.MR_WHITE, Rank.forLevel(4))
        assertEquals(Rank.HEISENBERG, Rank.forLevel(15))
        assertEquals(Rank.SAY_MY_NAME, Rank.forLevel(99))
        assertEquals(Rank.DESERT_COOK, Rank.MR_WHITE.next)
        assertEquals(null, Rank.SAY_MY_NAME.next)
    }

    @Test fun `heat levels`() {
        assertEquals(HeatLevel.COLD, HeatLevel.of(0))
        assertEquals(HeatLevel.WARM, HeatLevel.of(25))
        assertEquals(HeatLevel.HOT, HeatLevel.of(74))
        assertEquals(HeatLevel.WANTED, HeatLevel.of(100))
    }
}
