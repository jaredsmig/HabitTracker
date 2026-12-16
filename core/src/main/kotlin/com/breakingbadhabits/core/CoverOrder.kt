package com.breakingbadhabits.core

/**
 * Covering quests before the quests they cover ([Habit.coveredBy]): Workout above Push-ups, on
 * Today and in the wrap, so the one that decides goes first. A covering quest below one it covers
 * moves up to just above the first of them; everything else keeps its order. Look only.
 */
object CoverOrder {
    fun <T> parentsFirst(items: List<T>, habit: (T) -> Habit): List<T> {
        val out = items.toMutableList()
        val ids = items.map { habit(it).id }.toSet()
        val coverers = items.filter { c -> val id = habit(c).id; items.any { id in habit(it).coveredBy && habit(it).id != id } }
        for (c in coverers) {
            val id = habit(c).id
            val firstChild = out.indexOfFirst { habit(it).id != id && id in habit(it).coveredBy }
            val at = out.indexOf(c)
            if (firstChild in 0 until at) {
                out.removeAt(at)
                out.add(firstChild, c)
            }
        }
        check(out.size == items.size && out.map { habit(it).id }.toSet() == ids)
        return out
    }
}
