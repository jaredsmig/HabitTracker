package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WhatIfTest {
    private val mon = LocalDate.of(2026, 11, 23)

    private fun habit(id: Long, target: Int = 1, schedule: Schedule = Schedule.Daily) =
        Habit(id, "h$id", "•", schedule, target = target, createdOn = mon)

    private fun replay(habits: List<Habit>, checkins: List<Checkin> = emptyList(), marks: List<DayMark> = emptyList()) =
        Replay(habits, checkins, emptyMap(), mon, mon, marks, rules = PenaltyRules.COOK)

    private fun preview(r: Replay, id: Long, snooze: Boolean = false): SwipePreview {
        val base = r.run()
        val row = base.day(mon)!!.habits.first { it.habit.id == id }
        return WhatIf.preview(r, base, row, mon, canCheck = true, canSkip = true, canSnooze = snooze)
    }

    @Test fun `checking one of four off pays a quarter of the day`() {
        val r = replay((1L..4L).map { habit(it) })
        val p = preview(r, 1).done!!
        assertEquals(25L, p.xp)
        assertFalse(p.perfect)
        // Done instead of left open: tonight's heat goes down.
        assertTrue(p.heatTonight < 0)
    }

    @Test fun `the last one pays its share plus the perfect bonus`() {
        val r = replay((1L..4L).map { habit(it) }, checkins = (1L..3L).map { Checkin(it, mon, 1) })
        val p = preview(r, 4).done!!
        assertEquals(25L + Leveling.PERFECT_BONUS, p.xp)
        assertTrue(p.perfect)
        // And it matches what actually happens once it is checked.
        val after = r.withCount(4, mon, 1).run()
        assertEquals(r.run().totalXp + p.xp, after.totalXp)
    }

    @Test fun `a skip shows its heat now and pays nothing`() {
        val r = replay((1L..4L).map { habit(it) })
        val p = preview(r, 1).skip!!
        assertEquals(0L, p.xp)
        assertEquals(Ledger.heatFor(0, 1, 4), p.heatNow)
        assertEquals(r.run().heatForSkip(r.run().day(mon)!!.habits.first()), p.heatNow)
    }

    @Test fun `one tap of three shows progress, not yet XP`() {
        val r = replay(listOf(habit(1, target = 3), habit(2)))
        val p = preview(r, 1).done!!
        assertTrue(p.partial)
        assertEquals(1, p.progress)
        assertEquals(3, p.target)
        assertEquals(0L, p.xp)
    }

    @Test fun `actions not offered have no preview`() {
        val r = replay(listOf(habit(1)))
        assertNull(preview(r, 1).snooze)
    }

    @Test fun `a day of eight is worth 12_5 XP a quest and 5 heat a miss`() {
        val r = replay((1L..8L).map { habit(it) }, checkins = listOf(Checkin(1, mon, 1)))
        val w = DayWorth.of(r.run().audit.last())!!
        assertEquals(8, w.paidCount)
        assertEquals(1, w.paidDone)
        assertEquals("12.5", DayWorth.number(w.xpEach))
        assertEquals("5", DayWorth.number(w.heatPerMiss))
        assertEquals("1.7", DayWorth.number(w.heatPerSkip))
    }

    @Test fun `a day that asked nothing has no worth to split`() {
        val r = replay(listOf(habit(1, schedule = Schedule.UntilDone)))
        assertNull(DayWorth.of(r.run().audit.last()))
    }
}
