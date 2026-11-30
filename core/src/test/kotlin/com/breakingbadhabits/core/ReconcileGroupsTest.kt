package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Reconcile quests that watch one account or a group, rather than everything at once. */
class ReconcileGroupsTest {
    private val today = LocalDate.of(2026, 11, 30) // a Monday
    private val monday = today
    private val lastWeek = today.minusDays(5)

    private fun day(vararg pairs: Pair<String, LocalDate?>) =
        HealthDay(today, budgetChecked = true, reconcileAgeDays = 0, reconciledOn = mapOf(*pairs))

    @Test fun `a single-account quest only looks at that account`() {
        val d = day("checking" to today, "card" to lastWeek)
        assertEquals(1, AutoRule.BudgetReconciled(setOf("checking")).progress(d, 1, monday))
        assertEquals(0, AutoRule.BudgetReconciled(setOf("card")).progress(d, 1, monday))
    }

    @Test fun `a group needs every account in it`() {
        val group = AutoRule.BudgetReconciled(setOf("checking", "savings"))
        assertEquals(0, group.progress(day("checking" to today, "savings" to lastWeek), 1, monday))
        assertEquals(1, group.progress(day("checking" to today, "savings" to today, "card" to null), 1, monday))
    }

    @Test fun `all accounts means every account in the record`() {
        val all = AutoRule.BudgetReconciled()
        assertEquals(0, all.progress(day("checking" to today, "card" to null), 1, monday))
        assertEquals(1, all.progress(day("checking" to today, "card" to today), 1, monday))
    }

    @Test fun `a closed account drops out of its group`() {
        val group = AutoRule.BudgetReconciled(setOf("checking", "closed-one"))
        assertEquals(1, group.progress(day("checking" to today), 1, monday))
    }

    @Test fun `a group quest cannot be judged on days recorded before accounts were tracked`() {
        val old = HealthDay(today, budgetChecked = true, reconcileAgeDays = 0)
        assertEquals(0, AutoRule.BudgetReconciled(setOf("checking")).progress(old, 1, monday))
        assertEquals(1, AutoRule.BudgetReconciled().progress(old, 1, monday))
    }

    @Test fun `statuses count the group`() {
        val group = AutoRule.BudgetReconciled(setOf("a", "b", "c"))
        assertEquals("2 of 3 reconciled since Nov 30 · oldest Nov 25",
            group.status(day("a" to today, "b" to today, "c" to lastWeek), 1, monday))
        assertEquals("All 3 accounts reconciled since Nov 30",
            group.status(day("a" to today, "b" to today, "c" to today), 1, monday))
        assertEquals("Reconciled since Nov 30",
            AutoRule.BudgetReconciled(setOf("a")).status(day("a" to today), 1, monday))
    }

    @Test fun `codec keeps the chosen accounts and reads old forms as all`() {
        val rule = AutoRule.BudgetReconciled(setOf("b-id", "a-id"))
        assertEquals("ynabrecon:a-id,b-id", HabitCodec.encode(rule))
        assertEquals(rule, HabitCodec.decodeAutoRule(HabitCodec.encode(rule)))
        assertEquals(AutoRule.BudgetReconciled(), HabitCodec.decodeAutoRule("ynabrecon"))
        assertEquals(AutoRule.BudgetReconciled(), HabitCodec.decodeAutoRule("ynabrecon:14"))
        assertEquals(rule, HabitCodec.decodeAutoRule(HabitCodec.encodeAuto(rule, handToo = true)))
    }

    @Test fun `stored per-account dates round-trip and merge to the latest`() {
        val map = mapOf("a" to today, "b" to null)
        assertEquals(map, BudgetCheck.decodeReconciled(BudgetCheck.encodeReconciled(map)))
        val merged = BudgetCheck.mergeReconciled(mapOf("a" to lastWeek, "b" to null), mapOf("a" to today, "b" to lastWeek))
        assertEquals(mapOf("a" to today, "b" to lastWeek), merged)
        assertTrue(BudgetCheck.decodeReconciled(null).isEmpty())
    }
}
