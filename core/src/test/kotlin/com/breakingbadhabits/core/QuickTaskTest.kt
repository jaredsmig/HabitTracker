package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuickTaskTest {
    private val wed = LocalDate.of(2026, 12, 2) // a Wednesday

    @Test fun `guesses an icon from the name`() {
        assertEquals("🛒", QuickTask.guessIcon("Buy contacts"))
        assertEquals("🎁", QuickTask.guessIcon("Gift for Sam"))
        assertEquals("📞", QuickTask.guessIcon("CALL the bank"))
        assertEquals("✅", QuickTask.guessIcon("Rebuy"))
        assertEquals("✅", QuickTask.guessIcon(""))
        assertEquals("🛒", QuickTask.guessIcon("pick up dry cleaning"))
    }

    @Test fun `every guess is in the grid`() {
        listOf("buy", "gift", "call", "email", "pay", "doctor", "book", "clean", "fix", "zzz")
            .forEach { assertTrue(it, QuickTask.guessIcon(it) in QuickTask.ICONS) }
    }

    @Test fun `due labels`() {
        assertEquals("Due today", QuickTask.dueLabel(wed, wed))
        assertEquals("Due tomorrow", QuickTask.dueLabel(wed.plusDays(1), wed))
        assertEquals("Due Fri", QuickTask.dueLabel(wed.plusDays(2), wed))
        assertEquals("Due Tue", QuickTask.dueLabel(wed.plusDays(6), wed))
        assertEquals("Due Dec 18", QuickTask.dueLabel(wed.plusDays(16), wed))
        assertEquals("Overdue · 1 day", QuickTask.dueLabel(wed.minusDays(1), wed))
        assertEquals("Overdue · 3 days", QuickTask.dueLabel(wed.minusDays(3), wed))
        assertTrue(QuickTask.isOverdue(wed.minusDays(1), wed))
        assertFalse(QuickTask.isOverdue(wed, wed))
    }

    private data class Q(val name: String, val oneOff: Boolean, val due: LocalDate? = null)

    @Test fun `one-offs go first, by due date, undated after`() {
        val a = Q("a", false)
        val b = Q("b", true)
        val c = Q("c", true, LocalDate.of(2026, 12, 5))
        val d = Q("d", false)
        val e = Q("e", true, LocalDate.of(2026, 12, 1))
        val out = QuickTask.pinOneOffs(listOf(a, b, c, d, e), { it.oneOff }, { it.due }).map { it.name }
        assertEquals(listOf("e", "c", "b", "a", "d"), out)
    }
}
