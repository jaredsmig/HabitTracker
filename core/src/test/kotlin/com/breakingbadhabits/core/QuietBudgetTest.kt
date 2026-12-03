package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** "Categorize & cover" on a day YNAB never had anything for you: not needed, not done. */
class QuietBudgetTest {
    private val mon = LocalDate.of(2026, 11, 30)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val read = Habit(1, "Read", "•", Schedule.Daily, createdOn = mon)
    private val ynab = Habit(2, "Categorize", "•", Schedule.Daily, autoRule = AutoRule.BudgetClean(), createdOn = mon)

    private fun clean(date: LocalDate, hadWork: Boolean) =
        HealthDay(date, budgetChecked = true, budgetClean = true, budgetHadWork = hadWork)

    @Test fun `a check that finds work marks the day as having had work`() {
        assertFalse(CleanDay().fold(nowClean = true).fold(nowClean = true).hadWork)
        val worked = CleanDay().fold(nowClean = true).fold(nowClean = false).fold(nowClean = true)
        assertTrue(worked.hadWork)
        assertTrue(worked.clean)
        assertTrue(CleanDay().fold(nowClean = false).hadWork)
    }

    @Test fun `a quiet day is not needed and out of the count, a day with work is done`() {
        val health = mapOf(mon to clean(mon, hadWork = false), tue to clean(tue, hadWork = true))
        val taps = listOf(Checkin(1, mon, 1), Checkin(1, tue, 1))
        val l = Ledger.compute(listOf(read, ynab), taps, health, mon, wed)

        val quiet = l.habitsOn(mon, listOf(read, ynab)).single { it.habit.id == 2L }
        assertTrue(quiet.notNeeded)
        assertFalse(quiet.due)
        assertEquals(1, l.day(mon)!!.heatJudged) // only Read

        val worked = l.habitsOn(tue, listOf(read, ynab)).single { it.habit.id == 2L }
        assertTrue(worked.due)
        assertTrue(worked.complete)
        assertFalse(worked.notNeeded)
        assertEquals(2, l.day(tue)!!.heatJudged)
        // The quiet day kept the streak going rather than breaking it.
        assertEquals(1, worked.streak)
        // Both days are perfect: a quiet day doesn't hold one back.
        assertTrue(l.day(mon)!!.perfect)
    }

    @Test fun `a day recorded before work was kept scores as it always did`() {
        val health = mapOf(mon to HealthDay(mon, budgetChecked = true, budgetClean = true))
        val l = Ledger.compute(listOf(ynab), emptyList(), health, mon, tue)
        val row = l.habitsOn(mon, listOf(ynab)).single()
        assertTrue(row.due)
        assertTrue(row.complete)
    }

    @Test fun `work that comes in and is left undone is a miss as before`() {
        val dirty = HealthDay(mon, budgetChecked = true, budgetClean = false, budgetHadWork = true,
            budgetUncategorized = 2)
        val l = Ledger.compute(listOf(ynab), emptyList(), mapOf(mon to dirty), mon, tue)
        val row = l.habitsOn(mon, listOf(ynab)).single()
        assertTrue(row.due)
        assertFalse(row.complete)
        assertEquals(1, l.day(mon)!!.heatMisses)
    }

    @Test fun `the status says nothing came in`() {
        assertEquals("Nothing came in today · not needed", AutoRule.BudgetClean().status(clean(mon, false), 1))
        assertEquals("All clear: nothing to categorize, approve or cover", AutoRule.BudgetClean().status(clean(mon, true), 1))
    }
}
