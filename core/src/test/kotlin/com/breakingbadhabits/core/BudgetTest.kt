package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BudgetTest {
    private val today = LocalDate.of(2026, 11, 30)

    @Test fun `clean means nothing uncategorized and nothing unapproved`() {
        assertTrue(BudgetCheck(0, 0, emptyList()).clean)
        assertFalse(BudgetCheck(1, 0, emptyList()).clean)
        assertFalse(BudgetCheck(0, 2, emptyList()).clean)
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

    @Test fun `a day once clean stays clean, and keeps its best reconcile age`() {
        assertTrue(BudgetCheck.mergeClean(before = true, now = false))
        assertTrue(BudgetCheck.mergeClean(before = null, now = true))
        assertFalse(BudgetCheck.mergeClean(before = false, now = false))
        assertEquals(3, BudgetCheck.mergeAge(before = 3, now = 8))
        assertEquals(8, BudgetCheck.mergeAge(before = null, now = 8))
        assertEquals(3, BudgetCheck.mergeAge(before = 3, now = null))
    }

    @Test fun `budget rules complete quests from the day's facts`() {
        val clean = HealthDay(today, budgetClean = true, reconcileAgeDays = 5)
        assertEquals(1, AutoRule.BudgetClean.progress(clean, 1))
        assertEquals(0, AutoRule.BudgetClean.progress(HealthDay(today), 1))
        assertEquals(0, AutoRule.BudgetClean.progress(null, 1))
        assertEquals(1, AutoRule.BudgetReconciled(7).progress(clean, 1))
        assertEquals(0, AutoRule.BudgetReconciled(3).progress(clean, 1))
        assertEquals(0, AutoRule.BudgetReconciled(7).progress(HealthDay(today), 1))
    }

    @Test fun `budget rules round trip through storage`() {
        listOf(AutoRule.BudgetClean, AutoRule.BudgetReconciled(7)).forEach {
            assertEquals(it, HabitCodec.decodeAutoRule(HabitCodec.encode(it)))
        }
        assertEquals(AutoRule.None, HabitCodec.decodeAutoRule("ynabrecon:soon"))
    }
}
