package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ResumeSyncTest {
    private val mon = LocalDate.of(2026, 11, 23)
    private val vitamin = AutoRule.SupplementLogged("multivitamin")

    private fun habit(id: Long, auto: AutoRule = AutoRule.None) =
        Habit(id, "h$id", "•", Schedule.Daily, autoRule = auto, createdOn = mon)

    private fun rows(habits: List<Habit>, health: HealthDay? = null, marks: List<DayMark> = emptyList()): List<HabitDay> =
        Replay(habits, emptyList(), listOfNotNull(health).associateBy { it.date }, mon, mon, marks)
            .run().day(mon)!!.habits

    @Test fun `coming back from logging a vitamin looks again, however short the trip`() {
        // Opened, looked, went to Cronometer and was back in 20 seconds: used to be dropped.
        assertTrue(ResumeSync.lookNow(now = 1_020_000, lastStarted = 1_000_000))
    }

    @Test fun `the second look of the same opening is dropped`() {
        assertFalse(ResumeSync.lookNow(now = 1_000_200, lastStarted = 1_000_000))
        assertTrue(ResumeSync.lookNow(now = 1_005_000, lastStarted = 1_000_000))
    }

    @Test fun `a clock set back doesn't stop the looks`() {
        assertTrue(ResumeSync.lookNow(now = 500_000, lastStarted = 1_000_000))
    }

    @Test fun `it keeps looking for two minutes, further apart each time`() {
        val waits = ResumeSync.FOLLOW_UP_WAITS_MS
        assertEquals(120_000L, waits.sum())
        assertEquals(waits.sorted(), waits)
    }

    @Test fun `an open vitamin quest is worth another look, a logged one isn't`() {
        val habits = listOf(habit(1), habit(2, vitamin))
        assertTrue(ResumeSync.worthAnotherLook(rows(habits)))
        val logged = HealthDay(mon, supplementsAt = mapOf(vitamin.key to 9 * 60))
        assertFalse(ResumeSync.worthAnotherLook(rows(habits, logged)))
    }

    @Test fun `a skipped vitamin, hand quests and YNAB don't keep it looking`() {
        assertFalse(ResumeSync.worthAnotherLook(rows(listOf(habit(1), habit(2, AutoRule.BudgetClean())))))
        val skipped = listOf(DayMark(2, mon, MarkKind.SKIP))
        assertFalse(ResumeSync.worthAnotherLook(rows(listOf(habit(1), habit(2, vitamin)), marks = skipped)))
    }
}
