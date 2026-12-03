package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** "Categorize & cover" as a hand check from a date: the owner's Dec 2026 switch. */
class YnabByHandTest {
    private val mon = LocalDate.of(2026, 11, 30)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val read = Habit(1, "Read", "•", Schedule.Daily, createdOn = mon)
    private val auto = Habit(2, "Categorize", "•", Schedule.Daily, autoRule = AutoRule.BudgetClean(), createdOn = mon)
    private val byHand = YnabByHand.switched(auto, wed)

    /** Cleared at some point, with [waiting] unapproved at the day's last check. */
    private fun cleared(date: LocalDate, waiting: Int = 0) = HealthDay(
        date, budgetChecked = true, budgetClean = true, budgetHadWork = true, budgetUncategorized = 0,
        budgetUnapproved = waiting, budgetOverspent = 0,
    )

    private fun row(l: Ledger, date: LocalDate) = l.habitsOn(date, listOf(read, byHand)).single { it.habit.id == 2L }

    @Test fun `stored with its date, and the old code still reads as automatic`() {
        assertEquals("ynabclean:2026-12-02", HabitCodec.encode(byHand.autoRule))
        assertEquals(AutoRule.BudgetClean(wed), HabitCodec.decodeAutoRule("ynabclean:2026-12-02"))
        assertEquals(AutoRule.BudgetClean(null), HabitCodec.decodeAutoRule("ynabclean"))
        assertEquals("ynabclean", HabitCodec.encode(AutoRule.BudgetClean()))
        // A damaged date reads as the automatic rule rather than failing.
        assertEquals(AutoRule.BudgetClean(null), HabitCodec.decodeAutoRule("ynabclean:soon"))
    }

    @Test fun `the switch is one-way and only touches automatic ones`() {
        assertTrue(YnabByHand.needsSwitch(auto))
        assertFalse(YnabByHand.needsSwitch(byHand))
        assertFalse(YnabByHand.needsSwitch(read))
        assertTrue(byHand.checkableByHand)
        assertFalse(auto.checkableByHand)
    }

    @Test fun `days before the switch keep their automatic credit`() {
        val health = mapOf(mon to cleared(mon), tue to cleared(tue))
        val l = Ledger.compute(listOf(read, byHand), emptyList(), health, mon, thu)
        assertTrue(row(l, mon).complete)
        assertTrue(row(l, tue).complete)
    }

    @Test fun `from the switch on, only a tap completes it, and a later import can't undo it`() {
        // Wed: YNAB was clean at some point, but nobody tapped: not done.
        // Thu: tapped, then a bill imported (1 unapproved at the last check): still done.
        val health = mapOf(wed to cleared(wed), thu to cleared(thu, waiting = 1))
        val l = Ledger.compute(listOf(read, byHand), listOf(Checkin(2, thu, 1)), health, mon, thu)
        assertFalse(row(l, wed).complete)
        assertTrue(row(l, thu).complete)
    }

    @Test fun `a day nothing came in is still not needed`() {
        val quiet = HealthDay(wed, budgetChecked = true, budgetClean = true, budgetHadWork = false)
        val l = Ledger.compute(listOf(read, byHand), emptyList(), mapOf(wed to quiet), mon, thu)
        assertTrue(row(l, wed).notNeeded)
    }

    @Test fun `status says whether it can be checked off`() {
        val rule = byHand.autoRule
        assertEquals("All clear in YNAB: check it off", rule.status(cleared(thu), 1))
        assertEquals("Waiting in YNAB: 1 unapproved", rule.status(cleared(thu, waiting = 1), 1))
        // Before the switch it reads as it always did.
        assertEquals("Done for today · since then: 1 unapproved, which counts tomorrow",
            rule.status(cleared(tue, waiting = 1), 1))
    }

    @Test fun `new starter quests are hand checks from the start`() {
        val starter = StarterHabits.list(mon).single { it.autoRule is AutoRule.BudgetClean }
        assertEquals(AutoRule.BudgetClean.ALWAYS, (starter.autoRule as AutoRule.BudgetClean).handFrom)
        assertTrue(starter.checkableByHand)
    }
}
