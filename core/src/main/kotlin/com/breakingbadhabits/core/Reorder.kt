package com.breakingbadhabits.core

/**
 * Moving one quest in your overall order after a drag on the day's list.
 *
 * The day's list is not the overall order: it leaves out quests that aren't due and sinks
 * finished ones to the bottom. So a drop is read as "put this one next to that neighbour", and
 * only the dragged quest moves. Everything else keeps its place, including quests not on screen.
 */
object Reorder {
    /**
     * @param order every quest id, in the current overall order
     * @param moved the dragged quest
     * @param after the quest now directly above it on screen, if any
     * @param before the quest now directly below it on screen, if any
     */
    fun move(order: List<Long>, moved: Long, after: Long?, before: Long?): List<Long> {
        if (moved !in order) return order
        val rest = order.filter { it != moved }
        val at = when {
            after != null && after in rest -> rest.indexOf(after) + 1
            before != null && before in rest -> rest.indexOf(before)
            else -> return order
        }
        return rest.toMutableList().apply { add(at, moved) }
    }
}
