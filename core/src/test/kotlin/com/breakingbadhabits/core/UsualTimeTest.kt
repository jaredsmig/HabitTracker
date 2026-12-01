package com.breakingbadhabits.core

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class UsualTimeTest {
    private fun t(h: Int, m: Int = 0) = h * 60 + m

    @Test fun `needs at least three check-ins`() {
        assertNull(UsualTime.of(emptyList()))
        assertNull(UsualTime.of(listOf(t(7), t(8))))
        assertEquals(t(8), UsualTime.of(listOf(t(7), t(8), t(9))))
    }

    @Test fun `takes the median, so one odd day doesn't drag it`() {
        // Even count: the average of the middle two.
        assertEquals((t(7, 40) + t(7, 45)) / 2, UsualTime.of(listOf(t(7, 30), t(7, 40), t(7, 45), t(22))))
        assertEquals(t(7, 40), UsualTime.of(listOf(t(7, 30), t(7, 40), t(21), t(7, 35), t(7, 50))))
    }

    @Test fun `just after midnight counts as late the night before`() {
        // 11pm, 11:30pm, 12:30am: usually around 11:30pm, not mid-morning.
        assertEquals(t(23, 30), UsualTime.of(listOf(t(23), t(23, 30), t(0, 30))))
        // Mostly after midnight: the usual time wraps back past midnight.
        assertEquals(t(0, 30), UsualTime.of(listOf(t(23, 30), t(0, 30), t(1))))
        // 4am is morning again.
        assertEquals(t(4), UsualTime.of(listOf(t(4), t(4), t(5))))
    }

    @Test fun `only the last 30 days count`() {
        val today = LocalDate.of(2026, 3, 31)
        val old = (40..45).map { today.minusDays(it.toLong()) to t(6) }
        val recent = listOf(today to t(9), today.minusDays(10) to t(9), today.minusDays(29) to t(9))
        assertEquals(t(9), UsualTime.recent(old + recent, today))
        assertNull(UsualTime.recent(old + recent.take(2), today))
        // Day 30 back is outside the window.
        assertNull(UsualTime.recent(recent.take(2) + (today.minusDays(30) to t(9)), today))
    }

    @Test fun `orders by usual time, then no history, then automatic quests`() {
        data class Q(val name: String, val at: Int?, val auto: Boolean = false)
        val qs = listOf(
            Q("steps", null, auto = true),
            Q("new", null),
            Q("night", t(0, 15)),
            Q("lunch", t(12)),
            Q("weigh", t(6), auto = true),
            Q("morning", t(7)),
            Q("also new", null),
        )
        val order = UsualTime.order(qs, { it.at }, { it.auto }).map { it.name }
        assertEquals(listOf("morning", "lunch", "night", "new", "also new", "weigh", "steps"), order)
    }

    @Test fun `reads as a clock time`() {
        assertEquals("7:40am", UsualTime.format(t(7, 40)))
        assertEquals("12:05pm", UsualTime.format(t(12, 5)))
        assertEquals("12:30am", UsualTime.format(t(0, 30)))
        assertEquals("11:00pm", UsualTime.format(t(23)))
    }
}
