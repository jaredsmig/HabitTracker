package com.breakingbadhabits.core

import java.time.Duration
import java.time.LocalTime

/**
 * The three main meals a day can have logged. A day with all three is fully logged, which is what
 * a calorie limit needs before it can pass (see [AutoRule.CaloriesAtMost]): logging must always beat
 * not logging.
 */
enum class MealSlot(val label: String, val code: String) {
    BREAKFAST("Breakfast", "B"),
    LUNCH("Lunch", "L"),
    DINNER("Dinner", "D");

    companion object {
        /** Before this is breakfast; from here until [DINNER_FROM] is lunch. */
        val LUNCH_FROM: LocalTime = LocalTime.of(11, 0)
        val DINNER_FROM: LocalTime = LocalTime.of(16, 0)

        /** The slot a meal label fills: Breakfast, Lunch or Dinner. A Snack, or anything else, fills none. */
        fun forLabel(label: String?): MealSlot? = entries.firstOrNull { it.label.equals(label?.trim(), ignoreCase = true) }

        /** The slot a time of day falls in, for food with no meal label. */
        fun forTime(time: LocalTime): MealSlot = when {
            time.isBefore(LUNCH_FROM) -> BREAKFAST
            time.isBefore(DINNER_FROM) -> LUNCH
            else -> DINNER
        }

        /** "B,L,D", for storage. */
        fun encode(slots: Set<MealSlot>): String = entries.filter { it in slots }.joinToString(",") { it.code }

        /** Null stays null: a day stored before slots were kept. */
        fun decode(text: String?): Set<MealSlot>? = text?.split(',')
            ?.mapNotNull { c -> entries.firstOrNull { it.code == c.trim() } }?.toSet()
    }
}

/**
 * How many meals a day's food log holds, and which main meals it fills. Cronometer files food
 * under diary groups that arrive as meal types (Breakfast, Lunch…), but some records come with
 * no meal type at all.
 *
 *  - Labelled records: one meal per distinct meal type.
 *  - Unlabelled records are grouped by time: a record less than [GAP_MINUTES] after the previous
 *    unlabelled one belongs to the same sitting.
 *  - An unlabelled sitting with any record less than [GAP_MINUTES] from a labelled record joins
 *    that meal (the nearest one) instead of counting again.
 *
 * Slots: a Breakfast, Lunch or Dinner label fills that slot; a Snack fills none. An unlabelled
 * sitting fills the slot of the labelled meal it joined, or else the slot its first record's
 * time falls in ([MealSlot.forTime]).
 */
object Meals {
    const val GAP_MINUTES = 45L

    /** One food record: when it was eaten, and its meal type if it had one. */
    data class Record(val time: LocalTime, val mealType: String?)

    /**
     * @param meals how many meals the day counts as
     * @param countedAs for each input record, in input order, the meal it was counted under:
     *   its meal type ("Lunch"), or "Meal 2 (no label)" for an unlabelled sitting of its own
     * @param slots the main meals the day has logged
     * @param slotOf for each input record, in input order, the slot it filled, or null (a snack)
     */
    data class Count(
        val meals: Int,
        val countedAs: List<String>,
        val slots: Set<MealSlot> = emptySet(),
        val slotOf: List<MealSlot?> = emptyList(),
    )

    private fun minutesApart(a: LocalTime, b: LocalTime): Long = kotlin.math.abs(Duration.between(a, b).toMinutes())

    fun count(records: List<Record>): Count {
        if (records.isEmpty()) return Count(0, emptyList())
        val countedAs = arrayOfNulls<String>(records.size)
        val slotOf = arrayOfNulls<MealSlot>(records.size)
        val labelled = records.withIndex().filter { !it.value.mealType.isNullOrBlank() }
        labelled.forEach {
            countedAs[it.index] = it.value.mealType
            slotOf[it.index] = MealSlot.forLabel(it.value.mealType)
        }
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
            // Labels win; a sitting that joined a snack, or none, goes by when it started.
            val slot = near?.let { MealSlot.forLabel(it.value.mealType) } ?: MealSlot.forTime(sitting.first().value.time)
            sitting.forEach {
                countedAs[it.index] = name
                slotOf[it.index] = slot
            }
        }
        return Count(types.size + ownMeals, countedAs.map { it!! }, slotOf.filterNotNull().toSet(), slotOf.toList())
    }
}
