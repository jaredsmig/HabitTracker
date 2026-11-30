package com.breakingbadhabits.core

/**
 * A habit that Health Connect can tick off on its own. Each rule turns a [HealthDay] into how
 * many of the habit's daily units are done, so a 3-meal habit can show 2/3 from Cronometer.
 *
 * Auto progress never takes anything away: the app shows the larger of what you tapped and what
 * the rule found.
 */
sealed interface AutoRule {
    /** Units of progress this day's health data earns, before capping at the habit's target. */
    fun progress(day: HealthDay?, target: Int): Int

    /** Short "how this completes itself" line for the habit row. */
    val describe: String

    /** Where the rule's data comes from, so a day the source said nothing can be told apart. */
    val source: AutoSource get() = AutoSource.HEALTH

    data object None : AutoRule {
        override fun progress(day: HealthDay?, target: Int) = 0
        override val describe = ""
        override val source get() = AutoSource.NONE
    }

    /** Done once the day's step count reaches [min]. */
    data class Steps(val min: Long) : AutoRule {
        override fun progress(day: HealthDay?, target: Int): Int {
            val steps = day?.steps ?: return 0
            return if (steps >= min) target else 0
        }
        override val describe get() = "Auto: ${"%,d".format(min)} steps"
    }

    /** Done by any weigh-in that day. */
    data object WeightLogged : AutoRule {
        override fun progress(day: HealthDay?, target: Int) =
            if (day?.weightLb != null) target else 0
        override val describe = "Auto: any weigh-in"
    }

    /** One unit per meal logged (Cronometer writes one nutrition record per meal). */
    data object MealsLogged : AutoRule {
        override fun progress(day: HealthDay?, target: Int) = day?.mealsLogged ?: 0
        override val describe = "Auto: meals logged in Cronometer"
    }

    /**
     * Done when the day's intake is logged and at or under [maxKcal]. It needs at least one meal
     * logged — an empty diary is not a successful diet.
     */
    data class CaloriesAtMost(val maxKcal: Int) : AutoRule {
        override fun progress(day: HealthDay?, target: Int): Int {
            val kcal = day?.caloriesIn ?: return 0
            if (day.mealsLogged == 0 && kcal <= 0.0) return 0
            return if (kcal <= maxKcal) target else 0
        }
        override val describe get() = "Auto: ≤ ${"%,d".format(maxKcal)} kcal"
    }

    /** Done by any workout of one of these kinds that day. */
    data class Exercise(val kinds: Set<ExerciseKind>) : AutoRule {
        override fun progress(day: HealthDay?, target: Int): Int {
            val done = day?.exercises ?: return 0
            return if (done.any { it in kinds }) target else 0
        }
        override val describe get() = "Auto: " + kinds.joinToString(" / ") { it.label.lowercase() }
    }

    /** Done once YNAB shows nothing left to categorize or approve that day. */
    data object BudgetClean : AutoRule {
        override fun progress(day: HealthDay?, target: Int) = if (day?.budgetClean == true) target else 0
        override val describe = "Auto: YNAB has nothing to categorize"
        override val source get() = AutoSource.BUDGET
    }

    /** Done while every budget account has been reconciled within the last [withinDays] days. */
    data class BudgetReconciled(val withinDays: Int) : AutoRule {
        override fun progress(day: HealthDay?, target: Int): Int {
            val age = day?.reconcileAgeDays ?: return 0
            return if (age <= withinDays) target else 0
        }
        override val describe get() = "Auto: YNAB reconciled within $withinDays day${if (withinDays == 1) "" else "s"}"
        override val source get() = AutoSource.BUDGET
    }
}

/** What an [AutoRule] listens to. */
enum class AutoSource {
    /** No auto rule: only a tap completes it. */
    NONE,

    /** Health Connect: steps, food, weight, workouts. */
    HEALTH,

    /** YNAB. */
    BUDGET,
    ;

    /** Whether this source said anything on [day]. A manual quest always "has its data". */
    fun arrived(day: HealthDay?): Boolean = when (this) {
        NONE -> true
        HEALTH -> day?.healthReported == true
        BUDGET -> day?.budgetChecked == true
    }
}
