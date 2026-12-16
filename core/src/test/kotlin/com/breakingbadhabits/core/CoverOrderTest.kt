package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CoverOrderTest {
    private val day = LocalDate.of(2026, 11, 30)
    private fun h(id: Long, vararg by: Long) = Habit(id, "h$id", "•", Schedule.Daily, createdOn = day, coveredBy = by.toSet())
    private fun order(vararg hs: Habit) = CoverOrder.parentsFirst(hs.toList()) { it }.map { it.id }

    @Test fun `a covering quest moves up to just above the first quest it covers`() {
        // Read, Push-ups (covered by 5), Teeth, Sit-ups (covered by 5), Workout
        assertEquals(listOf(1L, 5L, 2L, 3L, 4L), order(h(1), h(2, 5), h(3), h(4, 5), h(5)))
    }

    @Test fun `already above, or covering nothing on the list, nothing moves`() {
        assertEquals(listOf(5L, 1L, 2L), order(h(5), h(1), h(2, 5)))
        assertEquals(listOf(1L, 2L, 3L), order(h(1), h(2, 9), h(3)))
    }

    @Test fun `two quests that cover each other settle without looping`() {
        assertEquals(2, order(h(1, 2), h(2, 1)).size)
    }
}
