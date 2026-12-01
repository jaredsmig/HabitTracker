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

    /**
     * Whether this rule's data was read for [day] at all. Usually the same as its source's; an
     * [AppTime] rule asks about its own app, since each watched app is read on its own.
     */
    fun arrived(day: HealthDay?): Boolean = source.arrived(day)

    /** Checked by hand by its nature, not completed by the data: [FoodDiaryComplete]. */
    val manual: Boolean get() = false

    /** Whether a hand check counts on [day]. Only the food diary waits for food to arrive. */
    fun allowsHand(day: HealthDay?): Boolean = true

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
     * Done once the day's time with [packageName] open on screen reaches [minutes] (Android's
     * usage access: foreground time from local midnight). For apps with no API of their own,
     * like Pianote or Duolingo. The app records a number, 0 included, for each watched app on
     * every day it could read usage; a day with no number means usage wasn't read (no access,
     * or the phone never got to it), and is treated like any other source that sent nothing.
     */
    data class AppTime(val packageName: String, val minutes: Int) : AutoRule {
        /** The app's name as people know it: from the known list, else from its id. */
        val appName: String get() = AppNames.of(packageName)

        private fun spent(day: HealthDay?): Int? = day?.appMinutes?.get(packageName)

        override fun progress(day: HealthDay?, target: Int, periodStart: LocalDate?): Int {
            val m = spent(day) ?: return 0
            return if (m >= minutes) target else 0
        }

        override fun status(day: HealthDay?, target: Int, periodStart: LocalDate?): String {
            val m = spent(day) ?: return "No time in $appName read yet"
            return if (m >= minutes) "Done: $m min in $appName" else "$m of $minutes min in $appName today"
        }

        override fun arrived(day: HealthDay?): Boolean = spent(day) != null

        override val describe get() = "Auto: $minutes min in $appName"
        override val explain get() =
            "Done when $appName has been open on screen for $minutes minutes in the day (from midnight)."
        override val source get() = AutoSource.APP_TIME

        companion object {
            const val DEFAULT_MINUTES = 15
            const val MAX_MINUTES = 24 * 60

            private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

            /** Whether [name] looks like an Android package id ("com.duolingo"). */
            fun validPackage(name: String): Boolean = PACKAGE.matches(name)
        }
    }
}

/** Friendly names for app ids, for an [AutoRule.AppTime] quest's status line. */
object AppNames {
    private val known = mapOf(
        "com.drumeo" to "Pianote",
        "com.pianote2" to "Pianote",
        "com.duolingo" to "Duolingo",
    )

    /** Pianote and Duolingo by name; any other app by the last part of its id ("com.foo.bar" → "Bar"). */
    fun of(packageName: String): String = known[packageName]
        ?: KnownLinks.apps.firstOrNull { LinkSpec.decode(it.link).let { s -> s is LinkSpec.App && s.packageName == packageName } }?.name
        ?: packageName.split('.').lastOrNull { it.isNotBlank() && it != "android" && it != "app" }
            ?.replaceFirstChar { it.uppercase() }
        ?: packageName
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

    /**
     * Time in another app, from Android's usage access. Each watched app is judged by its own
     * number (see [AutoRule.AppTime.arrived]); here, any app read that day counts as arrived.
     */
    APP_TIME,
    ;

    /** Whether this source said anything on [day]. A manual quest always "has its data". */
    fun arrived(day: HealthDay?): Boolean = when (this) {
        NONE -> true
        HEALTH -> day?.healthReported == true
        BUDGET -> day?.budgetChecked == true
        LIFTING -> true
        APP_TIME -> day?.appMinutes?.isNotEmpty() == true
    }
}
