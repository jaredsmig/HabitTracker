package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EndOfDayWrapTest {
    private val mon = LocalDate.of(2026, 11, 23)

    private fun habit(id: Long, target: Int = 1, schedule: Schedule = Schedule.Daily, auto: AutoRule = AutoRule.None) =
        Habit(id, "h$id", "•", schedule, target = target, autoRule = auto, createdOn = mon.minusDays(10))

    private fun replay(habits: List<Habit>, checkins: List<Checkin> = emptyList(), marks: List<DayMark> = emptyList()) =
        Replay(habits, checkins, emptyMap(), mon.minusDays(10), mon, marks, rules = PenaltyRules.COOK)

    private fun rows(r: Replay) = r.run().day(mon)!!.habits

    @Test fun `the deck holds only open quests`() {
        val r = replay(
            (1L..4L).map { habit(it) },
            checkins = listOf(Checkin(1, mon, 1)),
            marks = listOf(DayMark(2, mon, MarkKind.SKIP)),
        )
        assertEquals(listOf(3L, 4L), EndOfDayWrap.deck(rows(r)).map { it.id })
    }

    @Test fun `a card done while it flies off moves the deck on by one, not two`() {
        val r = replay((1L..3L).map { habit(it) })
        val deck = EndOfDayWrap.deck(rows(r))
        // Card 1 is swiped done and its check-in lands before the fly-off ends.
        val live = rows(r.withCount(1, mon, 1))
        // Card 2 is already on show by then...
        assertEquals(1, EndOfDayWrap.nextOpen(deck, 0, live))
        // ...and the swipe finishing must leave it there, not skip past it.
        val index = EndOfDayWrap.afterThrow(deck, 0, thrownId = 1)
        assertEquals(2L, deck[EndOfDayWrap.nextOpen(deck, index, live)].id)
    }

    @Test fun `the last card done mid-flight still ends on the recap, not before`() {
        val r = replay((1L..2L).map { habit(it) })
        val deck = EndOfDayWrap.deck(rows(r))
        val live = rows(r.withCount(1, mon, 1))
        val index = EndOfDayWrap.afterThrow(deck, 0, thrownId = 1)
        assertEquals(1, EndOfDayWrap.nextOpen(deck, index, live))
    }

    @Test fun `a late fly-off never sends the deck back`() {
        val r = replay((1L..3L).map { habit(it) })
        val deck = EndOfDayWrap.deck(rows(r))
        // Card 2 was already passed on before card 1's fly-off finished.
        assertEquals(2, EndOfDayWrap.afterThrow(deck, 2, thrownId = 1))
        assertEquals(2, EndOfDayWrap.afterThrow(deck, 2, thrownId = 99))
    }

    @Test fun `a started multi-count quest can be finished but not skipped`() {
        val r = replay(listOf(habit(1, target = 3)), checkins = listOf(Checkin(1, mon, 1)))
        val card = EndOfDayWrap.deck(rows(r)).single()
        assertTrue(card.canDone)
        assertFalse(card.canSkip)
        assertFalse(card.canSnooze)
    }

    @Test fun `an automatic quest can be skipped but not swiped done`() {
        val r = replay(listOf(habit(1, auto = AutoRule.Steps(8000))))
        val card = EndOfDayWrap.deck(rows(r)).single()
        assertFalse(card.canDone)
        assertTrue(card.canSkip)
    }

    @Test fun `finishing in one go matches what storing the full count does`() {
        val r = replay(listOf(habit(1, target = 3), habit(2)))
        val base = r.run()
        val row = base.day(mon)!!.habits.first { it.habit.id == 1L }
        val p = WhatIf.preview(r, base, row, mon, canCheck = true, canSkip = false, canSnooze = false, full = true).done!!
        assertFalse(p.partial)
        assertEquals(r.withCount(1, mon, 3).run().totalXp - base.totalXp, p.xp)
        assertTrue(p.xp > 0)
    }

    @Test fun `the recap counts each choice and the XP and heat they moved`() {
        val habits = (1L..4L).map { habit(it) }
        val r = replay(habits)
        val before = r.run()
        val deck = EndOfDayWrap.deck(before.day(mon)!!.habits)
        val after = r.withCount(1, mon, 1).withCount(2, mon, 1).withMark(3, mon, MarkKind.SKIP).run()
        val recap = EndOfDayWrap.recap(before, after, mon, deck)
        assertEquals(2, recap.done)
        assertEquals(1, recap.skipped)
        assertEquals(0, recap.snoozed)
        assertEquals(1, recap.leftOpen)
        assertEquals(after.totalXp - before.totalXp, recap.xp)
        assertTrue(recap.heatTonightAfter < recap.heatTonightBefore)
        assertFalse(recap.perfect)
    }

    @Test fun `a check that never landed reads as still open`() {
        val r = replay((1L..2L).map { habit(it) })
        val before = r.run()
        val deck = EndOfDayWrap.deck(before.day(mon)!!.habits)
        val recap = EndOfDayWrap.recap(before, r.withCount(1, mon, 1).run(), mon, deck)
        assertEquals(1, recap.done)
        assertEquals(1, recap.leftOpen)
    }

    @Test fun `streaks kept, lost and at risk`() {
        val habits = (1L..3L).map { habit(it) }
        // Three days in a row done for every quest before today.
        val past = (1L..3L).flatMap { id -> (1L..3L).map { d -> Checkin(id, mon.minusDays(d), 1) } }
        val r = replay(habits, checkins = past)
        val before = r.run()
        val deck = EndOfDayWrap.deck(before.day(mon)!!.habits)
        // A skip already used this week holds the streak once, so skip quest 2 twice in a row.
        val r2 = r.copy(marks = listOf(DayMark(2, mon.minusDays(1), MarkKind.SKIP)))
        val before2 = r2.run()
        val after = r2.withCount(1, mon, 1).withMark(2, mon, MarkKind.SKIP).run()
        val recap = EndOfDayWrap.recap(before2, after, mon, deck)
        assertEquals(listOf("h1"), recap.kept.map { it.name })
        assertTrue(recap.kept.single().days >= 2)
        assertEquals(listOf("h3"), recap.atRisk.map { it.name })
        assertTrue(recap.atRisk.single().days > 0)
        // Quest 2 had a streak going into the wrap only if yesterday's skip held it.
        recap.lost.forEach { assertEquals("h2", it.name) }
        assertEquals(1, recap.skipped)
    }
}
