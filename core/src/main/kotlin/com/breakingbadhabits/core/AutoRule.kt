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

    /** Checked by hand by its nature, not completed by the data: [FoodDiaryComplete]. */
    val manual: Boolean get() = false

    /** Whether a hand check counts on [day]. Only the food diary waits for food to arrive. */
    fun allowsHand(day: HealthDay?): Boolean = true

    /**
     * True when the data shows the day asked nothing of you, so the quest isn't owed that day:
     * no XP, no miss, streak kept, out of the day's count, like a weekly quest already done. Only
     * [BudgetClean] uses it: YNAB clean all day with nothing ever coming in.
     */
    fun notNeeded(day: HealthDay?): Boolean = false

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

    /**
     * Done by any weigh-in that day: from the scale through Health Connect, or a weight typed in
     * by hand on a day without the scale ([HealthDay.typedWeightLb]). Typing a weight is the only
     * way to check it off by hand; a typed weight is kept apart from synced data, so a sync can't
     * undo it.
     */
    data object WeightLogged : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) =
            if (day?.weighIn != null) target else 0
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?) = when {
            day?.weightLb != null -> "Weighed in: %.1f lb".format(day.weightLb)
            day?.typedWeightLb != null -> "Typed in: %.1f lb".format(day.typedWeightLb)
            else -> "No weigh-in yet today"
        }
        override val describe = "Auto: any weigh-in"
        override val explain = "Done when any weigh-in for the day reaches Health Connect. No scale? " +
            "Type your weight on the quest and that counts too."
    }

    /**
     * "Food diary complete": checked by hand once the whole day is in Cronometer. Cronometer sends
     * no meal names and its times aren't reliable, so the app never guesses meals; your tap says
     * the day is complete. The tap only counts on a day Health Connect has some food with calories
     * ([allowsHand]). A calorie limit needs it ticked to pass (see [CaloriesAtMost]).
     */
    data object FoodDiaryComplete : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) = 0
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String =
            if (day?.foodLogged == true) "%,.0f kcal logged in Cronometer today".format(day.caloriesIn)
            else "No food logged yet"
        override fun allowsHand(day: HealthDay?): Boolean = day?.foodLogged == true
        override val manual get() = true
        override val describe = "Food diary complete (Cronometer)"
        override val explain = "Check it off once the whole day is logged in Cronometer. It can be checked once " +
            "Cronometer has sent some food with calories for the day. A calorie limit only counts on a day it's checked."
    }

    /**
     * Done when the day's logged intake is at or under [maxKcal]. With a [FoodDiaryComplete] quest,
     * only on a day that quest is checked: stopping logging at lunch must not look like a good day.
     * Missing it on such a day is an honest miss (no heat; see [Ledger]). Without one, any day
     * with some food logged counts.
     */
    data class CaloriesAtMost(val maxKcal: Int) : AutoRule {
        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?): Int {
            if (day == null || !day.foodLogged) return 0
            if (day.diaryComplete == false) return 0
            return if (day.caloriesIn!! <= maxKcal) target else 0
        }
        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            if (day == null || !day.foodLogged) return "No food logged yet"
            val base = "%,.0f of %,d kcal".format(day.caloriesIn, maxKcal)
            if (day.diaryComplete == false) return "$base · Mark Food diary complete to count"
            val over = ((day.caloriesIn ?: 0.0) - maxKcal).takeIf { it > 0 }
            return base + (over?.let { " · over by %,.0f".format(it) } ?: "")
        }
        override val describe get() = "Auto: ≤ ${"%,d".format(maxKcal)} kcal"
        override val explain get() = "Done when the day's logged food is at or under ${"%,d".format(maxKcal)} kcal " +
            "and, if you have a Food diary complete quest, it's checked. Checked and still over? That's an honest " +
            "miss: no heat."

        /** Kcal over the limit on a day the diary is marked complete, or null otherwise. */
        fun overBy(day: HealthDay?): Int? {
            if (day?.diaryComplete != true || !day.foodLogged) return null
            val over = day.caloriesIn!! - maxKcal
            return if (over > 0) kotlin.math.ceil(over).toInt() else null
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
     * "Categorize & cover": YNAB with nothing uncategorized, nothing unapproved and no category
     * overspent.
     *
     * Two ways, by [handFrom]:
     *  - null (quests made before Dec 2026, and old backups): automatic. Done once YNAB has been
     *    seen clean that day; new work can uncheck it once (see [CleanDay]).
     *  - a date: from that day on it's a hand check, like the food diary. The app only lets the
     *    check through when a fresh look at YNAB is clean right then; once checked it stays
     *    checked, whatever imports later. Days before [handFrom] keep the automatic credit they
     *    had, so switching never rewrites the past.
     *
     * Either way, a day where nothing ever came in isn't needed ([notNeeded]).
     */
    data class BudgetClean(val handFrom: LocalDate? = null) : AutoRule {
        /** Whether [date] is judged by hand under this rule. */
        fun byHand(date: LocalDate?): Boolean = handFrom != null && (date == null || !date.isBefore(handFrom))

        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?): Int = when {
            day == null -> 0
            // By hand, only a quiet day (nothing ever came in) reads as done, so it files under
            // "not needed" as before; anything else waits for the tap.
            byHand(day.date) -> if (notNeeded(day)) target else 0
            day.budgetClean -> target
            else -> 0
        }

        override val manual get() = handFrom != null

        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            if (day?.budgetChecked != true) return "YNAB not checked yet today"
            if (notNeeded(day)) return "Nothing came in today · not needed"
            // What the day's last check found waiting, whether or not the day is already done.
            val parts = listOfNotNull(
                day.budgetUncategorized?.takeIf { it > 0 }?.let { "$it uncategorized" },
                day.budgetUnapproved?.takeIf { it > 0 }?.let { "$it unapproved" },
                day.budgetOverspent?.takeIf { it > 0 }?.let { "$it overspent" },
            )
            if (byHand(day.date)) {
                return if (parts.isEmpty()) "All clear in YNAB: check it off"
                else "Waiting in YNAB: ${parts.joinToString(", ")}"
            }
            if (day.budgetClean) {
                // Done earlier; something that imported later doesn't undo it (see CleanDay),
                // but it isn't "all clear" either.
                return if (parts.isEmpty()) "All clear: nothing to categorize, approve or cover"
                else "Done for today · since then: ${parts.joinToString(", ")}, which counts tomorrow"
            }
            return if (parts.isEmpty()) "Not clean yet" else parts.joinToString(" · ")
        }
        override fun notNeeded(day: HealthDay?) =
            day?.budgetChecked == true && day.budgetClean && !day.budgetHadWork
        override val describe get() = if (handFrom != null) "Check off when YNAB is clear" else "Auto: YNAB clean"
        override val explain get() =
            if (handFrom != null) {
                "Check it off once YNAB has nothing to categorize or approve and no category is overspent. " +
                    "Tapping it looks at YNAB first and only checks off if it's clear right then. " +
                    "Once checked it stays checked: anything that imports later counts tomorrow. " +
                    "A day nothing ever came in isn't needed."
            } else {
                "Done when YNAB has nothing to categorize or approve and no category is overspent. " +
                    "A day nothing ever came in isn't needed: it's left out of the day's count."
            }
        override val source get() = AutoSource.BUDGET

        companion object {
            /** For quests made as hand checks from the start: every day is judged by hand. */
            val ALWAYS: LocalDate = LocalDate.of(2000, 1, 1)
        }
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

    /**
     * Done once a workout with at least one checked set is finished in the Lift tab that day
     * (the day it started). With [routineId], only a workout started from that routine counts.
     * The app itself is the source, so a day with no workout is simply not done.
     */
    data class WorkoutLogged(val routineId: Long? = null) : AutoRule {
        private fun done(day: HealthDay?): Boolean =
            if (routineId == null) (day?.liftWorkouts ?: 0) > 0 else routineId in day?.liftRoutines.orEmpty()

        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) = if (done(day)) target else 0

        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            val n = day?.liftWorkouts ?: 0
            return when {
                done(day) && routineId != null -> "Routine finished in Lift"
                done(day) -> if (n == 1) "1 workout finished in Lift" else "$n workouts finished in Lift"
                n > 0 -> "A workout is logged, but not from the chosen routine"
                else -> "No workout finished in Lift yet"
            }
        }

        override val describe get() = if (routineId == null) "Auto: workout in Lift" else "Auto: a Lift routine"
        override val explain get() =
            if (routineId == null) "Done when you finish a workout in the Lift tab with at least one set checked off."
            else "Done when you finish a workout started from the chosen routine in the Lift tab, with at least one set checked off."
        override val source get() = AutoSource.LIFTING
    }
    /**
     * Done when an entry that day is named with [nameContains] (any letter case): a vitamin logged
     * in Cronometer arrives as its own nutrition entry. The match is worked out at sync time and
     * only the time of the first match is kept on the day ([HealthDay.supplementsAt], by [key]).
     */
    data class SupplementLogged(val nameContains: String) : AutoRule {
        /** What the day's facts are filed under: the name, trimmed and in lower case. */
        val key: String get() = "supp:name=" + Supplements.urlEncode(nameContains.trim().lowercase())

        fun matches(entry: NutritionEntry): Boolean {
            val want = nameContains.trim()
            return want.isNotEmpty() && entry.name?.contains(want, ignoreCase = true) == true
        }

        /** Minute of the first matching entry, or null. */
        fun firstMatch(entries: List<NutritionEntry>): Int? = entries.filter(::matches).minOfOrNull { it.minute }

        fun matchedAt(day: HealthDay?): Int? = day?.supplementsAt?.get(key)

        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?) =
            if (matchedAt(day) != null) target else 0

        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String =
            matchedAt(day)?.let { "Logged at " + Supplements.clock(it) } ?: "Not logged yet today"

        override val describe get() = "Auto: \"${nameContains.trim()}\" logged"
        override val explain get() = "Done when Health Connect has an entry for the day whose name contains " +
            "\"${nameContains.trim()}\" (any letter case), like a vitamin logged in Cronometer."
        override val source get() = AutoSource.NUTRITION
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

    /** The Lift tab: workouts logged in this app. Always "there", so a day without one is a miss. */
    LIFTING,

    /** Health Connect nutrition (Cronometer): only a day with some nutrition entry has spoken. */
    NUTRITION,
    ;

    /** Whether this source said anything on [day]. A manual quest always "has its data". */
    fun arrived(day: HealthDay?): Boolean = when (this) {
        NONE -> true
        HEALTH -> day?.healthReported == true
        BUDGET -> day?.budgetChecked == true
        LIFTING -> true
        NUTRITION -> day?.nutritionReported == true
    }
}
