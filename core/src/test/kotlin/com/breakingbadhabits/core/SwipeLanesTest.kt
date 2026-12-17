package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class SwipeLanesTest {
    private val lanes = SwipeLanes()
    private val both = SwipeLanes.Allowed(check = true, skip = true, snooze = true)
    private val snoozeOnly = SwipeLanes.Allowed(check = true, skip = false, snooze = true)
    private val skipOnly = SwipeLanes.Allowed(check = true, skip = true, snooze = false)

    /** Drag left in small steps, as a finger does, for [finger] dp. */
    private fun dragLeft(finger: Float, a: SwipeLanes.Allowed): Float {
        var x = 0f
        repeat((finger / 4).toInt()) { x = lanes.drag(x, -4f, a) }
        return x
    }

    @Test fun `a sliding quest on its day swipes to Skip, then on to Snooze`() {
        assertEquals(SwipeStage.SKIP, lanes.stageAt(-120f, both))
        assertEquals(SwipeStage.SNOOZE, lanes.stageAt(-200f, both))
        // A long drag reaches Snooze at full speed: nothing goes heavy before it.
        val x = dragLeft(lanes.snoozeAt, both)
        assertEquals(-lanes.snoozeAt, x, 0.01f)
        assertEquals(SwipeStage.SNOOZE, lanes.stageAt(x, both))
    }

    @Test fun `with Skip and Snooze the drag only goes heavy past Snooze`() {
        assertEquals(lanes.snoozeAt, lanes.lastLeft(both), 0f)
        assertEquals(-lanes.maxLeftSnooze, lanes.minX(both), 0f)
        // At 150 dp, between Skip and Snooze, a step moves the row its full length.
        assertEquals(-154f, lanes.drag(-150f, -4f, both), 0.01f)
    }

    @Test fun `with Snooze only, Snooze is the first stage`() {
        assertEquals(SwipeStage.SNOOZE, lanes.stageAt(-100f, snoozeOnly))
        assertEquals(lanes.skipAt, lanes.lastLeft(snoozeOnly), 0f)
    }

    @Test fun `with Skip only the row stops short and never says Snooze`() {
        assertEquals(-lanes.maxLeftSkip, dragLeft(400f, skipOnly), 0.01f)
        assertEquals(SwipeStage.SKIP, lanes.stageAt(-lanes.maxLeftSkip, skipOnly))
    }

    @Test fun `the answer follows what the row allows now, not what it allowed before`() {
        // Shown first snoozed (nothing to swipe but the undo), then back the next day with both.
        val before = SwipeLanes.Allowed(check = false, skip = false, snooze = false, undoRight = false)
        assertEquals(SwipeStage.UNDO, lanes.stageAt(-120f, before))
        assertEquals(SwipeStage.SNOOZE, lanes.stageAt(-200f, both))
        assertEquals(SwipeStage.SKIP, lanes.stageAt(-120f, both))
    }

    @Test fun `nothing to skip or snooze means no left swipe`() {
        val none = SwipeLanes.Allowed(check = true, skip = false, snooze = false)
        assertEquals(0f, lanes.minX(none), 0f)
        assertEquals(SwipeStage.DONE, lanes.stageAt(100f, none))
    }

    @Test fun `a once-a-week sliding quest can be skipped or snoozed on its due day`() {
        val wed = LocalDate.of(2026, 12, 16) // a Wednesday
        val start = wed.minusDays(16)
        val waffle = Habit(5, "Waffle", "•", Schedule.Weekly(setOf(DayOfWeek.WEDNESDAY), slides = true), createdOn = start)
        // Last week's left undone and still sliding into today, too.
        for (checkins in listOf(emptyList(), listOf(Checkin(5, wed.minusDays(14), 1)))) {
            val row = Ledger.compute(listOf(waffle), checkins, emptyMap(), start, wed).day(wed)!!.habits.single()
            assertTrue(row.due)
            assertTrue(row.canSkip)
            assertTrue(row.canSnooze)
        }
    }
}
