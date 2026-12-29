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

    /** What skipping [id] says it adds, and what it then really adds, from [r]. */
    private fun said(r: Replay, id: Long) = preview(r, id).skip!!.heatNow
    private fun added(r: Replay, id: Long) = r.withMark(id, mon, MarkKind.SKIP).run().heat - r.run().heat

    @Test fun `a figure from before the last skip landed is wrong for the next card`() {
        // 24 quests: the first two skips are cheap and the third weighs a full miss.
        val none = replay((1L..24L).map { habit(it) })
        val one = none.withMark(1, mon, MarkKind.SKIP)
        val two = one.withMark(2, mon, MarkKind.SKIP)
        assertEquals(listOf(1, 0, 2), listOf(added(none, 1), added(one, 2), added(two, 3)))

        // Card 3 comes up while skip 2 is still being stored: asked then, it says +0. The screen
        // has to ask again once it lands, and then it says what the skip adds.
        assertEquals(0, said(one, 3))
        assertEquals(2, said(two, 3))

        // Its own row can't be the signal to ask again: another quest's skip leaves it as it was.
        fun row(r: Replay, id: Long) = r.run().day(mon)!!.habits.first { it.habit.id == id }
        assertEquals(row(one, 3), row(two, 3))
    }

    @Test fun `once asked again, every skip of the day adds what it said`() {
        for (quests in listOf(1L, 5L, 12L, 24L, 30L)) {
            var r = replay((1L..quests).map { habit(it) })
            for (id in 1L..quests) {
                assertEquals("skip $id of $quests", added(r, id), said(r, id))
                assertEquals("skip $id of $quests", added(r, id), r.run().heatForSkip(r.run().day(mon)!!.habits.first { it.habit.id == id }))
                r = r.withMark(id, mon, MarkKind.SKIP)
            }
        }
    }

    @Test fun `at full heat a skip says plus 0, everywhere`() {
        // Nothing done for a week under the strictest rules: heat is at its maximum.
        val sun = mon.plusDays(6)
        val r = replay((1L..4L).map { habit(it) }).copy(today = sun, rules = PenaltyRules.KNOCKS)
        val base = r.run()
        assertEquals(Ledger.HEAT_MAX, base.heat)
        val row = base.day(sun)!!.habits.first()
        assertEquals(0, WhatIf.preview(r, base, row, sun, canCheck = false, canSkip = true, canSnooze = false).skip!!.heatNow)
        assertEquals(0, base.heatForSkip(row))
    }

    @Test fun `heat labels carry their sign`() {
        assertEquals(listOf("+2 heat", "+0 heat", "−3 heat"), listOf(2, 0, -3).map(::heatChange))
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
