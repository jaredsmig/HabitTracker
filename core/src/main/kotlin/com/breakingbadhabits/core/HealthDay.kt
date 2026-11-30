package com.breakingbadhabits.core

import java.time.LocalDate

/** Kinds of workout Health Connect can report that a habit might want to match. */
enum class ExerciseKind(val label: String) {
    WALKING("Walking"),
    RUNNING("Running"),
    YOGA("Yoga"),
    PILATES("Pilates"),
    STRENGTH("Strength training"),
    CALISTHENICS("Calisthenics"),
    HIIT("HIIT"),
    CYCLING("Cycling"),
    OTHER("Other workout"),
}

/**
 * One day of what Health Connect knows, already summed up. Null means "nothing recorded", which
 * is different from zero: no weight entry is not a weight of 0.
 */
data class HealthDay(
    val date: LocalDate,
    val steps: Long? = null,
    /** Energy eaten, in kcal — what Cronometer writes as nutrition records. */
    val caloriesIn: Double? = null,
    /** Distinct meals logged (breakfast, lunch, dinner, snack…). */
    val mealsLogged: Int = 0,
    /**
     * Which of breakfast, lunch and dinner the day's food fills (see [Meals]). Null for days
     * stored before slots were kept: those fall back to [mealsLogged].
     */
    val mealSlots: Set<MealSlot>? = null,
    /** The last weigh-in of the day, in pounds. */
    val weightLb: Double? = null,
    val exercises: Set<ExerciseKind> = emptySet(),
    val exerciseMinutes: Long = 0,
    /** Energy burned by activity (not resting), in kcal — Samsung Health's "activity calories". */
    val activeCalories: Double? = null,
    /**
     * Budget facts for the day, from YNAB rather than Health Connect. They ride on the same
     * per-day record because an [AutoRule] sees exactly one of these per day.
     *
     * True once YNAB was seen that day with nothing left to categorize or approve. It stays
     * true for the day even if a new transaction imports later.
     */
    val budgetClean: Boolean = false,
    /** Days since the least recently reconciled account was reconciled; null if unknown. */
    val reconcileAgeDays: Int? = null,
    /** Whether YNAB was looked at on this day at all. Without it, "not clean" means "not known". */
    val budgetChecked: Boolean = false,
    /** As of the day's last YNAB check, for showing why a budget quest is or isn't done. */
    val budgetUncategorized: Int? = null,
    val budgetUnapproved: Int? = null,
    val budgetOverspent: Int? = null,
    /** When YNAB was last checked that day (epoch millis). */
    val budgetCheckedAt: Long? = null,
    /**
     * Budget account id → the date it was last reconciled (null: never), as of the best check
     * that day. Lets a reconcile quest watch one account or a group. Empty for days recorded
     * before accounts were tracked one by one.
     */
    val reconciledOn: Map<String, LocalDate?> = emptyMap(),
) {
    /**
     * The date the least recently reconciled account was last reconciled, or null when an
     * account has never been reconciled or nothing is known.
     */
    val stalestReconciled: LocalDate?
        get() = reconcileAgeDays?.takeIf { it < BudgetCheck.NEVER }?.let { date.minusDays(it.toLong()) }

    /** Main meals logged, 0 to 3. A day from before slots were kept counts its meals instead. */
    val slotsFilled: Int get() = mealSlots?.size ?: mealsLogged.coerceAtMost(MealSlot.entries.size)

    /**
     * Breakfast, lunch and dinner all logged: the day's calorie total is the whole day. A day from
     * before slots were kept counts as fully logged with three meals or more.
     */
    val fullyLogged: Boolean
        get() = mealSlots?.let { it.size == MealSlot.entries.size } ?: (mealsLogged >= MealSlot.entries.size)

    /** The main meals still missing, in order; empty on a fully logged day. */
    val missingSlots: List<MealSlot>
        get() = when {
            fullyLogged -> emptyList()
            mealSlots != null -> MealSlot.entries.filter { it !in mealSlots }
            else -> MealSlot.entries.drop(mealsLogged.coerceIn(0, MealSlot.entries.size))
        }

    /**
     * Whether Health Connect delivered anything at all for the day. A day with steps but no
     * weigh-in still counts as reported: the scale was simply not stepped on.
     */
    val healthReported: Boolean
        get() = steps != null || caloriesIn != null || mealsLogged > 0 || weightLb != null ||
            exercises.isNotEmpty() || activeCalories != null
}
