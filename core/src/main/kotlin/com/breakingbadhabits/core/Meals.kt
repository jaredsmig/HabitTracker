package com.breakingbadhabits.core

import java.time.Duration
import java.time.LocalTime

/**
 * How many meals a day's food log holds. Cronometer files food under diary groups that arrive
 * as meal types (Breakfast, Lunch…), but some records come with no meal type at all.
 *
 *  - Labelled records: one meal per distinct meal type.
 *  - Unlabelled records are grouped by time: a record less than [GAP_MINUTES] after the previous
 *    unlabelled one belongs to the same sitting.
 *  - An unlabelled sitting with any record less than [GAP_MINUTES] from a labelled record joins
 *    that meal (the nearest one) instead of counting again.
 */
object Meals {
    const val GAP_MINUTES = 45L

    /** One food record: when it was eaten, and its meal type if it had one. */
    data class Record(val time: LocalTime, val mealType: String?)

    /**
     * @param meals how many meals the day counts as
     * @param countedAs for each input record, in input order, the meal it was counted under:
     *   its meal type ("Lunch"), or "Meal 2 (no label)" for an unlabelled sitting of its own
     */
    data class Count(val meals: Int, val countedAs: List<String>)

    private fun minutesApart(a: LocalTime, b: LocalTime): Long = kotlin.math.abs(Duration.between(a, b).toMinutes())

    fun count(records: List<Record>): Count {
        if (records.isEmpty()) return Count(0, emptyList())
        val countedAs = arrayOfNulls<String>(records.size)
        val labelled = records.withIndex().filter { !it.value.mealType.isNullOrBlank() }
        labelled.forEach { countedAs[it.index] = it.value.mealType }
        val types = labelled.map { it.value.mealType!! }.toSet()

        // Unlabelled records in time order, split into sittings.
        val unlabelled = records.withIndex().filter { it.value.mealType.isNullOrBlank() }.sortedBy { it.value.time }
        val sittings = ArrayList<MutableList<IndexedValue<Record>>>()
        for (r in unlabelled) {
            val last = sittings.lastOrNull()?.last()
            if (last != null && Duration.between(last.value.time, r.value.time).toMinutes() < GAP_MINUTES) {
                sittings.last() += r
            } else {
                sittings += mutableListOf(r)
            }
        }

        var ownMeals = 0
        for (sitting in sittings) {
            // The nearest labelled record within the gap, if any: the sitting is part of that meal.
            val near = sitting.flatMap { u -> labelled.map { l -> minutesApart(u.value.time, l.value.time) to l } }
                .filter { it.first < GAP_MINUTES }
                .minByOrNull { it.first }?.second
            val name = if (near != null) near.value.mealType!! else "Meal ${++ownMeals} (no label)"
            sitting.forEach { countedAs[it.index] = name }
        }
        return Count(types.size + ownMeals, countedAs.map { it!! })
    }
}
