package com.breakingbadhabits.core

import java.time.LocalDate

/**
 * A habit that Health Connect can tick off on its own. Each rule turns a [HealthDay] into how
 * many of the habit's daily units are done, so a 3-meal habit can show 2/3 from Cronometer.
 *
 * Auto progress never takes anything away: the app shows the larger of what you tapped and what
 * the rule found.
 */
sealed interface AutoRule {
    /**
     * Units of progress the day's data earns, before capping at the habit's target.
     *
     * @param periodStart the first day of the quest's current period (the day itself for a daily
     *   quest, Monday for once-a-week, the 1st for once-a-month). Only rules about "since"
     *   something use it.
     */
    fun progress(day: HealthDay?, target: Int, periodStart: LocalDate? = null): Int

    /** Short "how this completes itself" line for the habit row. */
    val describe: String

    /** One sentence for the explain sheet: exactly what has to be true. */
    val explain: String get() = describe.removePrefix("Auto: ")

    /**
     * What the data says right now, in plain words ("6,212 of 8,000 steps"), or null when there
     * is nothing to show. This is what makes an automatic quest's state visible.
     */
    fun status(day: HealthDay?, target: Int, periodStart: LocalDate? = null): String?

    /** Where the rule's data comes from, so a day the source said nothing can be told apart. */
    val source: AutoSource get() = AutoSource.HEALTH

    data object None : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) = 0
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String? = null
        override val describe = ""
        override val source get() = AutoSource.NONE
    }

    /** Done once the day's step count reaches [min]. */
    data class Steps(val min: Long) : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?): Int {
            val steps = day?.steps ?: return 0
            return if (steps >= min) target else 0
        }
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?) =
            day?.steps?.let { "%,d of %,d steps".format(it, min) } ?: "No steps from Health Connect yet"
        override val describe get() = "Auto: ${"%,d".format(min)} steps"
        override val explain get() = "Done when Health Connect shows ${"%,d".format(min)} steps for the day."
    }

    /** Done by any weigh-in that day. */
    data object WeightLogged : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) =
            if (day?.weightLb != null) target else 0
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?) =
            day?.weightLb?.let { "Weighed in: %.1f lb".format(it) } ?: "No weigh-in yet today"
        override val describe = "Auto: any weigh-in"
        override val explain = "Done when any weigh-in for the day reaches Health Connect."
    }

    /**
     * One unit per main meal logged: breakfast, lunch and dinner (see [Meals] for how food fills
     * them). "Track all 3 meals" is this with a target of 3.
     */
    data object MealsLogged : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) = day?.slotsFilled ?: 0
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            if (day == null) return "No food logged yet"
            val slots = day.mealSlots
                ?: return "${day.mealsLogged} of $target meal${if (target == 1) "" else "s"} logged in Cronometer"
            return MealSlot.entries.joinToString(" · ") { if (it in slots) "${it.label} ✓" else "${it.label} missing" }
        }
        override val describe = "Auto: breakfast, lunch and dinner logged"
        override val explain = "Each of breakfast, lunch and dinner logged in Cronometer counts once. Food with no " +
            "meal label counts by the time it was eaten: before 11 is breakfast, 11 to 4 is lunch, after 4 is dinner. " +
            "A snack doesn't fill a meal."
    }

    /**
     * Done on a fully logged day ([HealthDay.fullyLogged]: breakfast, lunch and dinner) whose intake
     * is at or under [maxKcal]. A day that isn't fully logged never passes: stopping logging at
     * lunch must not look like a good day. Missing it on a fully logged day is an honest miss
     * (no heat; see [Ledger]).
     */
    data class CaloriesAtMost(val maxKcal: Int) : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?): Int {
            val kcal = day?.caloriesIn ?: return 0
            if (!day.fullyLogged) return 0
            return if (kcal <= maxKcal) target else 0
        }
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            if (day == null || (day.caloriesIn == null && day.slotsFilled == 0)) return "No food logged yet"
            val kcal = day.caloriesIn ?: 0.0
            if (!day.fullyLogged) {
                val missing = day.missingSlots.joinToString(" and ") { it.label.lowercase() }
                return "Log breakfast, lunch and dinner to count · $missing missing"
            }
            val over = overBy(day)
            return "%,.0f of %,d kcal".format(kcal, maxKcal) + (over?.let { " · over by %,d".format(it) } ?: "")
        }
        override val describe get() = "Auto: ≤ ${"%,d".format(maxKcal)} kcal"
        override val explain get() = "Done when breakfast, lunch and dinner are all logged and the day's food is at " +
            "or under ${"%,d".format(maxKcal)} kcal. Logged everything and went over? That's an honest miss: no heat."

        /** Kcal over the limit on a fully logged day, or null when under it or not fully logged. */
        fun overBy(day: HealthDay?): Int? {
            val kcal = day?.caloriesIn ?: return null
            if (!day.fullyLogged || kcal <= maxKcal) return null
            return kotlin.math.ceil(kcal - maxKcal).toInt()
        }
    }

    /** Done by any workout of one of these kinds that day. */
    data class Exercise(val kinds: Set<ExerciseKind>) : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?): Int {
            val done = day?.exercises ?: return 0
            return if (done.any { it in kinds }) target else 0
        }
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            val hit = day?.exercises.orEmpty().filter { it in kinds }
            return if (hit.isNotEmpty()) "Logged: " + hit.joinToString { it.label }
            else "No " + kinds.joinToString(" or ") { it.label.lowercase() } + " workout yet"
        }
        override val describe get() = "Auto: " + kinds.joinToString(" / ") { it.label.lowercase() }
        override val explain get() =
            "Done when Health Connect has a " + kinds.joinToString(" or ") { it.label.lowercase() } + " workout for the day."
    }

    /**
     * Done once YNAB has been seen clean that day: nothing uncategorized, nothing unapproved, and
     * no category overspent.
     */
    data object BudgetClean : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) =
            if (day?.budgetClean == true) target else 0
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            if (day?.budgetChecked != true) return "YNAB not checked yet today"
            if (day.budgetClean) return "All clear: nothing to categorize, approve or cover"
            val parts = listOfNotNull(
                day.budgetUncategorized?.takeIf { it > 0 }?.let { "$it uncategorized" },
                day.budgetUnapproved?.takeIf { it > 0 }?.let { "$it unapproved" },
                day.budgetOverspent?.takeIf { it > 0 }?.let { "$it overspent" },
            )
            return if (parts.isEmpty()) "Not clean yet" else parts.joinToString(" · ")
        }
        override val describe = "Auto: YNAB clean"
        override val explain = "Done when YNAB has nothing to categorize or approve and no category is overspent."
        override val source get() = AutoSource.BUDGET
    }

    /**
     * Done once every account it watches has been reconciled since the quest's period began:
     * since Monday for a once-a-week quest, since the 1st for once a month. [accounts] holds YNAB
     * account ids; empty means every open budget account. One quest can watch a single account,
     * a group, or all of them, so reconciling can be split into several quests.
     */
    data class BudgetReconciled(val accounts: Set<String> = emptySet()) : AutoRule {
        /** Each watched account's last reconcile date (null: never), or null when not known. */
        private fun dates(day: HealthDay): List<LocalDate?>? {
            if (accounts.isEmpty()) {
                if (day.reconciledOn.isNotEmpty()) return day.reconciledOn.values.toList()
                if (day.reconcileAgeDays == null) return null
                return listOf(day.stalestReconciled)
            }
            if (day.reconciledOn.isEmpty()) return null
            // An account that has since closed simply drops out of the group.
            return accounts.filter { it in day.reconciledOn }.map { day.reconciledOn[it] }.takeIf { it.isNotEmpty() }
        }

        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?): Int {
            if (day == null) return 0
            val since = periodStart ?: day.date
            val all = dates(day) ?: return 0
            return if (all.all { it != null && !it.isBefore(since) }) target else 0
        }

        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            if (day?.budgetChecked != true) return "YNAB not checked yet today"
            val since = periodStart ?: day.date
            val all = dates(day) ?: return "No account data from YNAB yet"
            val done = all.count { it != null && !it.isBefore(since) }
            val noun = if (all.size == 1) "account" else "accounts"
            if (done == all.size) {
                return (if (all.size == 1) "Reconciled" else "All ${all.size} $noun reconciled") +
                    " since ${shortDate(since)}"
            }
            val oldest = all.filter { it == null || it.isBefore(since) }
                .minWithOrNull(nullsFirst(naturalOrder<LocalDate>()))
            val tail = if (oldest == null) "one never reconciled" else "oldest ${shortDate(oldest)}"
            return if (all.size == 1) "Needs a reconcile since ${shortDate(since)} · last ${oldest?.let(::shortDate) ?: "never"}"
            else "$done of ${all.size} reconciled since ${shortDate(since)} · $tail"
        }

        override val describe get() =
            if (accounts.isEmpty()) "Auto: all YNAB accounts reconciled"
            else "Auto: ${accounts.size} YNAB account${if (accounts.size == 1) "" else "s"} reconciled"

        override val explain get() = when (accounts.size) {
            0 -> "Done once every budget account in YNAB has"
            1 -> "Done once the chosen account has"
            else -> "Done once all ${accounts.size} chosen accounts have"
        } + " been reconciled since this period began (Monday for weekly, the 1st for monthly)."

        override val source get() = AutoSource.BUDGET
    }
}

private fun shortDate(d: LocalDate): String =
    d.month.name.take(1) + d.month.name.substring(1, 3).lowercase() + " " + d.dayOfMonth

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
