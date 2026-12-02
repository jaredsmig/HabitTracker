package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NotOwedTest {
    private val mon = LocalDate.of(2026, 11, 30)
    private val tue = mon.plusDays(1)

    @Test fun `a weekly reconcile done on Monday shows on Tuesday as not owed`() {
        val h = Habit(1, "Reconcile", "•", Schedule.TimesPerWeek(1), autoRule = AutoRule.BudgetReconciled(), createdOn = mon)
        val reconciled = HealthDay(mon, budgetChecked = true, reconcileAgeDays = 0)
        val health = mapOf(mon to reconciled, tue to HealthDay(tue, budgetChecked = true, reconcileAgeDays = 1))
        val l = Ledger.compute(listOf(h), emptyList(), health, mon, tue)
        val monday = l.habitsOn(mon, listOf(h)).single()
        assertTrue(monday.due)
        assertFalse(monday.notOwed)
        val tuesday = l.habitsOn(tue, listOf(h)).single()
        assertTrue(tuesday.complete)
        assertTrue(tuesday.notOwed)
        assertFalse(monday.notNeeded)
        assertTrue(tuesday.notNeeded)
    }

    @Test fun `a quest tapped on a day it isn't due was done, not unneeded`() {
        val h = Habit(3, "Stretch", "•", Schedule.Weekly(setOf(java.time.DayOfWeek.MONDAY)), createdOn = mon)
        val l = Ledger.compute(listOf(h), listOf(Checkin(3, tue, 1)), emptyMap(), mon, tue)
        val row = l.habitsOn(tue, listOf(h)).single()
        assertTrue(row.notOwed)
        assertFalse(row.notNeeded)
    }

    @Test fun `a daily quest done today is owed, and an untouched one is not flagged`() {
        val h = Habit(2, "Read", "•", Schedule.Daily, createdOn = mon)
        val l = Ledger.compute(listOf(h), listOf(Checkin(2, tue, 1)), emptyMap(), mon, tue)
        assertFalse(l.habitsOn(tue, listOf(h)).single().notOwed)
        val open = Ledger.compute(listOf(h), emptyList(), emptyMap(), mon, tue).habitsOn(tue, listOf(h)).single()
        assertFalse(open.notOwed)
        assertEquals(true, open.due)
    }
}
