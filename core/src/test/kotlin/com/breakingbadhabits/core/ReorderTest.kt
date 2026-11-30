package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ReorderTest {
    // Overall order; on screen today (not due: 4; finished and sunk: 1, 3) it reads 2 5 6 / 1 3.
    private val order = listOf(1L, 2L, 3L, 4L, 5L, 6L)

    @Test fun `dropped below a neighbour lands right after it`() {
        assertEquals(listOf(1L, 3L, 4L, 5L, 2L, 6L), Reorder.move(order, moved = 2, after = 5, before = 6))
    }

    @Test fun `dropped at the top lands right before the first row`() {
        assertEquals(listOf(1L, 6L, 2L, 3L, 4L, 5L), Reorder.move(order, moved = 6, after = null, before = 2))
    }

    @Test fun `only the dragged quest moves, hidden ones keep their place`() {
        val result = Reorder.move(order, moved = 5, after = null, before = 2)
        assertEquals(listOf(1L, 5L, 2L, 3L, 4L, 6L), result)
        assertEquals(listOf(1L, 2L, 3L, 4L, 6L), result.filter { it != 5L })
    }

    @Test fun `nothing to anchor to changes nothing`() {
        assertEquals(order, Reorder.move(order, moved = 2, after = null, before = null))
        assertEquals(order, Reorder.move(order, moved = 99, after = 1, before = 2))
        assertEquals(order, Reorder.move(order, moved = 2, after = 99, before = null))
    }
}
