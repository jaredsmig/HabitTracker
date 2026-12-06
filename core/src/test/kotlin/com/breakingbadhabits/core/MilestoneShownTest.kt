package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** What the milestone screens show: progress now, not the best, and the chart's two views. Made-up numbers. */
class MilestoneShownTest {
    private val day0 = LocalDate.of(2026, 11, 2)
    private fun d(n: Long) = day0.plusDays(n)

    /** 200 down to 180 over 40 days. */
    private val goal = Milestone(
        id = 1, name = "Lighter", emoji = "⚖️", measure = MilestoneMeasure.WEIGHT,
        startValue = 200.0, targetValue = 180.0, startDate = day0, dueDate = d(40),
    )

    private fun status(today: LocalDate, vararg pairs: Pair<Long, Double>): MilestoneStatus {
        val health = pairs.associate { (n, lb) -> d(n) to HealthDay(d(n), weightLb = lb) }
        return Ledger.compute(emptyList(), emptyList(), health, day0, today, milestones = listOf(goal)).milestones.single()
    }

    @Test fun `gaining back shows the progress now, while the best still stands`() {
        val s = status(d(10), 0L to 200.0, 5L to 188.0, 10L to 196.0)
        assertEquals(0.6, s.best, 1e-9)
        assertEquals(0.2, s.shown, 1e-9)
        assertTrue(s.slidBack)
    }

    @Test fun `a steady loss shows the same now and best`() {
        val s = status(d(10), 0L to 200.0, 10L to 190.0)
        assertEquals(0.5, s.shown, 1e-9)
        assertFalse(s.slidBack)
    }

    @Test fun `the whole-goal view spans start to due date and start to target`() {
        val s = status(d(10), 0L to 200.0, 10L to 190.0)
        val w = s.chartWindow(recent = false)
        assertEquals(day0, w.from)
        assertEquals(d(40), w.to)
        assertEquals(180.0, w.low, 1e-9)
        assertEquals(200.0, w.high, 1e-9)
    }

    @Test fun `the recent view fits the latest numbers`() {
        val s = status(d(39), 0L to 200.0, 9L to 190.0, 35L to 186.0, 39L to 185.0)
        val w = s.chartWindow(recent = true)
        assertEquals(d(39).minusDays(MilestoneStatus.RECENT_DAYS - 1L), w.from)
        assertEquals(d(39), w.to)
        // Fitted to the 185–190 it moved in, not the whole 180–200.
        assertTrue("low ${w.low}", w.low > 180.0)
        assertTrue("high ${w.high}", w.high < 200.0)
        assertTrue(w.low <= 185.0 && w.high >= 190.0)
    }

    @Test fun `early on the recent view still has a date span`() {
        val s = status(day0, 0L to 200.0)
        val w = s.chartWindow(recent = true)
        assertTrue(w.to.isAfter(w.from))
        assertTrue(w.high > w.low)
    }
}
