package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * A walk the watch didn't record, checked off by hand: it counts like the watch's check-off, and
 * a later sync that shows no walk can't take it back.
 */
class WalkByHandTest {
    private val mon = LocalDate.of(2026, 3, 2)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val walkRule = AutoRule.Exercise(setOf(ExerciseKind.WALKING))
    private val walk = Habit(1, "Walk", "🚶", Schedule.Daily, autoRule = walkRule, createdOn = mon)

    private fun walked(d: LocalDate) = HealthDay(d, steps = 6_000, exercises = setOf(ExerciseKind.WALKING))
    /** What a sync brings on a day the watch stayed home: the phone's steps, no walk. */
    private fun noWatch(d: LocalDate) = HealthDay(d, steps = 900)

    private fun ledger(habit: Habit, checkins: List<Checkin>, health: Map<LocalDate, HealthDay>) =
        Ledger.compute(listOf(habit), checkins, health, mon, wed, rules = PenaltyRules.COOK)

    @Test fun `a synced-only walk can be switched to allow a hand check`() {
        assertTrue(walk.canAllowHand)
        assertFalse(walk.checkableByHand)
        val allowed = walk.allowingHand()
        assertTrue(allowed.handToo)
        assertTrue(allowed.checkableByHand)
        assertFalse(allowed.canAllowHand)
        assertEquals(walk.copy(handToo = true), allowed)
    }

    @Test fun `quests that are already tappable are left alone`() {
        val plain = walk.copy(autoRule = AutoRule.None)
        val diary = walk.copy(autoRule = AutoRule.FoodDiaryComplete)
        listOf(plain, diary, walk.copy(handToo = true)).forEach {
            assertFalse(it.canAllowHand)
            assertSame(it, it.allowingHand())
        }
    }

    @Test fun `a hand check counts like the watch for XP and the streak`() {
        val quest = walk.allowingHand()
        val byWatch = ledger(quest, emptyList(), mapOf(mon to walked(mon), tue to walked(tue), wed to walked(wed)))
        val byHand = ledger(quest, listOf(Checkin(1, tue, 1)),
            mapOf(mon to walked(mon), tue to noWatch(tue), wed to walked(wed)))

        val tueRow = byHand.day(tue)!!.habits.single()
        assertTrue(tueRow.complete)
        assertEquals(1, tueRow.manual)
        assertEquals(0, tueRow.auto)
        assertEquals(2, tueRow.streak)
        assertEquals(byWatch.day(tue)!!.xp, byHand.day(tue)!!.xp)
        assertEquals(byWatch.totalXp, byHand.totalXp)
        assertEquals(3, byHand.streaks[1])
        assertEquals(byWatch.streaks, byHand.streaks)
    }

    @Test fun `a later sync showing no walk doesn't undo the hand check`() {
        val quest = walk.allowingHand()
        val tapped = listOf(Checkin(1, tue, 1))
        // Checked off before the sync came in, then after it: the same day either way.
        val beforeSync = ledger(quest, tapped, mapOf(mon to walked(mon)))
        val afterSync = ledger(quest, tapped, mapOf(mon to walked(mon), tue to noWatch(tue), wed to noWatch(wed)))
        for (l in listOf(beforeSync, afterSync)) {
            val row = l.day(tue)!!.habits.single()
            assertTrue(row.complete)
            assertEquals(2, row.streak)
        }
        assertEquals(beforeSync.day(tue)!!.xp, afterSync.day(tue)!!.xp)
    }

    @Test fun `watch and hand on the same day count once`() {
        val quest = walk.allowingHand()
        val both = ledger(quest, listOf(Checkin(1, tue, 1)), mapOf(mon to walked(mon), tue to walked(tue), wed to walked(wed)))
        val watchOnly = ledger(quest, emptyList(), mapOf(mon to walked(mon), tue to walked(tue), wed to walked(wed)))
        assertEquals(1, both.day(tue)!!.habits.single().progress)
        assertEquals(watchOnly.totalXp, both.totalXp)
    }
}
