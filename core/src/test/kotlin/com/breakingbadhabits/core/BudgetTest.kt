package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BudgetTest {
    private val today = LocalDate.of(2026, 11, 30)

    @Test fun `clean means nothing uncategorized, unapproved or overspent`() {
        assertTrue(BudgetCheck(0, 0, emptyList()).clean)
        assertFalse(BudgetCheck(1, 0, emptyList()).clean)
        assertFalse(BudgetCheck(0, 2, emptyList()).clean)
        assertFalse(BudgetCheck(0, 0, emptyList(), overspent = 1).clean)
    }

    @Test fun `reconcile age follows the stalest account`() {
        val check = BudgetCheck(0, 0, listOf(
            BudgetAccount("Checking", today.minusDays(2)),
            BudgetAccount("Visa", today.minusDays(9)),
        ))
        assertEquals("Visa", check.stalest!!.name)
        assertEquals(9, check.reconcileAgeDays(today))
    }

    @Test fun `a never-reconciled account is the stalest of all`() {
        val check = BudgetCheck(0, 0, listOf(BudgetAccount("Checking", today), BudgetAccount("New card", null)))
        assertEquals("New card", check.stalest!!.name)
        assertEquals(BudgetCheck.NEVER, check.reconcileAgeDays(today))
    }

    @Test fun `no accounts means nothing to judge`() {
        assertNull(BudgetCheck(0, 0, emptyList()).reconcileAgeDays(today))
    }

    @Test fun `a clean day unchecks once when new work shows up, then locks once cleared`() {
        // The check just after midnight sees yesterday's tidy budget: done.
        val night = CleanDay().fold(nowClean = true)
        assertTrue(night.clean)
        // The bank imports at 7am: the quest unchecks.
        val morning = night.fold(nowClean = false)
        assertFalse(morning.clean)
        assertTrue(morning.reopened)
        // You categorize: done again.
        val cleared = morning.fold(nowClean = true)
        assertTrue(cleared.clean)
        // A purchase importing at 5pm does not uncheck it a second time.
        assertTrue(cleared.fold(nowClean = false).clean)
    }

    @Test fun `a day with nothing ever to fix stays done`() {
        val quiet = CleanDay().fold(nowClean = true).fold(nowClean = true).fold(nowClean = true)
        assertTrue(quiet.clean)
        assertFalse(quiet.reopened)
    }

    @Test fun `a day that starts with work is done once it is cleared, and stays done`() {
        val day = CleanDay().fold(nowClean = false)
        assertFalse(day.clean)
        assertFalse(day.reopened)
        val cleared = day.fold(nowClean = true)
        assertTrue(cleared.clean)
        // Its one uncheck is still available.
        assertFalse(cleared.fold(nowClean = false).clean)
    }

    @Test fun `a day keeps its best reconcile age`() {
        assertEquals(3, BudgetCheck.mergeAge(before = 3, now = 8))
        assertEquals(8, BudgetCheck.mergeAge(before = null, now = 8))
        assertEquals(3, BudgetCheck.mergeAge(before = 3, now = null))
    }

    @Test fun `budget rules complete quests from the day's facts`() {
        val clean = HealthDay(today, budgetClean = true, reconcileAgeDays = 5)
        assertEquals(1, AutoRule.BudgetClean().progress(clean, 1))
        assertEquals(0, AutoRule.BudgetClean().progress(HealthDay(today), 1))
        assertEquals(0, AutoRule.BudgetClean().progress(null, 1))
        // Stalest reconcile 5 days ago: counts for a period that began 5 or more days ago.
        assertEquals(1, AutoRule.BudgetReconciled().progress(clean, 1, periodStart = today.minusDays(6)))
        assertEquals(1, AutoRule.BudgetReconciled().progress(clean, 1, periodStart = today.minusDays(5)))
        assertEquals(0, AutoRule.BudgetReconciled().progress(clean, 1, periodStart = today.minusDays(4)))
        assertEquals(0, AutoRule.BudgetReconciled().progress(HealthDay(today), 1, periodStart = today.minusDays(30)))
        val never = HealthDay(today, budgetChecked = true, reconcileAgeDays = BudgetCheck.NEVER)
        assertEquals(0, AutoRule.BudgetReconciled().progress(never, 1, periodStart = today.minusDays(30)))
    }

    @Test fun `budget statuses say what is outstanding`() {
        val dirty = HealthDay(today, budgetChecked = true, budgetUncategorized = 3, budgetUnapproved = 0,
            budgetOverspent = 2)
        assertEquals("3 uncategorized · 2 overspent", AutoRule.BudgetClean().status(dirty, 1))
        assertEquals("YNAB not checked yet today", AutoRule.BudgetClean().status(HealthDay(today), 1))
        val old = HealthDay(today, budgetChecked = true, reconcileAgeDays = 9)
        assertEquals("Needs a reconcile since Nov 24 · last Nov 21",
            AutoRule.BudgetReconciled().status(old, 1, periodStart = today.minusDays(6)))
    }

    @Test fun `a day already done says what came in after, instead of all clear`() {
        // Cleared earlier, then a bill imported: the day stays done, but the status must not
        // claim nothing is waiting.
        val late = HealthDay(today, budgetChecked = true, budgetClean = true, budgetHadWork = true,
            budgetUncategorized = 0, budgetUnapproved = 1, budgetOverspent = 0)
        assertEquals(1, AutoRule.BudgetClean().progress(late, 1))
        assertEquals("Done for today · since then: 1 unapproved, which counts tomorrow",
            AutoRule.BudgetClean().status(late, 1))
    }

    @Test fun `a weekly reconcile quest completes on the day reconciling happens, not before`() {
        val mon = LocalDate.of(2026, 11, 23)
        val h = Habit(1, "Reconcile", "•", Schedule.TimesPerWeek(1), autoRule = AutoRule.BudgetReconciled(), createdOn = mon)
        // Last reconciled the Saturday before; reconciled again on Wednesday.
        val health = mapOf(
            mon to HealthDay(mon, budgetChecked = true, reconcileAgeDays = 2),
            mon.plusDays(2) to HealthDay(mon.plusDays(2), budgetChecked = true, reconcileAgeDays = 0),
        )
        val l = Ledger.compute(listOf(h), emptyList(), health, mon, mon.plusDays(3))
        assertFalse(l.day(mon)!!.habits.single().complete)
        assertTrue(l.day(mon.plusDays(2))!!.habits.single().complete)
        assertTrue("done for the week", l.day(mon.plusDays(3))!!.habits.isEmpty())
    }

    @Test fun `budget rules round trip through storage`() {
        listOf(AutoRule.BudgetClean(), AutoRule.BudgetReconciled()).forEach {
            assertEquals(it, HabitCodec.decodeAutoRule(HabitCodec.encode(it)))
        }
        // The old "within N days" form reads as the period rule.
        assertEquals(AutoRule.BudgetReconciled(), HabitCodec.decodeAutoRule("ynabrecon:7"))
    }
}
