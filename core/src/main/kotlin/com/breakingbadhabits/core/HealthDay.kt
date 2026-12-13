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
    /**
     * Food records with calories the day has (vitamins and other zero-kcal records left out).
     * Cronometer sends no meal names and its times aren't reliable, so this is not a meal count.
     */
    val mealsLogged: Int = 0,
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
     * True once YNAB was seen that day with nothing left to categorize, approve or cover. New
     * work can uncheck it once a day; after that it stays true (see [CleanDay]).
     */
    val budgetClean: Boolean = false,
    /**
     * Whether any YNAB check that day found something to categorize, approve or cover (core
     * [CleanDay.hadWork]). True when not known (days recorded before it was kept), so those days
     * score as they always did.
     */
    val budgetHadWork: Boolean = true,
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
    /**
     * Whether the day's food diary was marked complete by hand (the [AutoRule.FoodDiaryComplete]
     * quest). Never stored: the replay fills it in from that quest's check-ins. Null when there is
     * no such quest, and then a calorie limit goes by the logged total alone.
     */
    val diaryComplete: Boolean? = null,
    /**
     * Workouts finished in the Lift tab that day with at least one set checked, and the routines
     * they were started from. Never stored here: worked out from the workouts table (see
     * [Lifting.days]). Not Health Connect data, so [healthReported] ignores them.
     */
    val liftWorkouts: Int = 0,
    val liftRoutines: Set<Long> = emptySet(),
    /**
     * Vitamin quests ([AutoRule.SupplementLogged]) matched that day: rule key → minute of the
     * first matching entry. Null when no nutrition entry at all arrived (or the day was synced
     * before this existed); empty when entries arrived but none matched. See [Supplements].
     */
    val supplementsAt: Map<String, Int>? = null,
    /**
     * The calorie limit typed for this day (press and hold the calorie ring on Today), usually
     * the number Cronometer gave after the morning weigh-in. Not Health Connect data: stored per
     * date apart from it. Null: the calorie target's own setting decides.
     */
    val typedCalories: Int? = null,
    /**
     * A weight typed in by hand for this day, on a day the scale wasn't there ("No scale? Type
     * your weight" on the weigh-in quest). Stored per date apart from Health Connect, so a sync
     * never replaces it. Not Health Connect data, so [healthReported] ignores it. See [weighIn].
     */
    val typedWeightLb: Double? = null,
) {
    /** The day's weight: the scale's weigh-in when there is one, otherwise the one typed in. */
    val weighIn: Double? get() = weightLb ?: typedWeightLb

    /**
     * The date the least recently reconciled account was last reconciled, or null when an
     * account has never been reconciled or nothing is known.
     */
    val stalestReconciled: LocalDate?
        get() = reconcileAgeDays?.takeIf { it < BudgetCheck.NEVER }?.let { date.minusDays(it.toLong()) }

    /** Some food with calories was logged that day. A vitamin alone doesn't count. */
    val foodLogged: Boolean get() = (caloriesIn ?: 0.0) > 0.0

    /** Whether any nutrition entry arrived for the day, a zero-kcal vitamin included. */
    val nutritionReported: Boolean
        get() = supplementsAt != null || caloriesIn != null || mealsLogged > 0

    /**
     * Whether Health Connect delivered anything at all for the day. A day with steps but no
     * weigh-in still counts as reported: the scale was simply not stepped on.
     */
    val healthReported: Boolean
        get() = steps != null || caloriesIn != null || mealsLogged > 0 || weightLb != null ||
            exercises.isNotEmpty() || activeCalories != null
}
