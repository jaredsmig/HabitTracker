package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * How a habit's schedule and auto rule are stored: short strings in one column each, readable in
 * a database dump and stable across releases. Unknown or damaged values decode to the safest
 * thing (daily, no auto rule) instead of throwing — a bad row must never stop the app opening.
 */
object HabitCodec {
    fun encode(schedule: Schedule): String = when (schedule) {
        Schedule.Daily -> "daily"
        Schedule.UntilDone -> "once"
        is Schedule.TimesPerWeek -> "perweek:${schedule.times}"
        is Schedule.TimesPerMonth -> "permonth:${schedule.times}"
        is Schedule.Weekly -> "weekly:" + schedule.days.sorted().joinToString(",") { it.name.take(3) } +
            if (schedule.slides) "+slide" else ""
    }

    fun decodeSchedule(code: String): Schedule {
        val c = code.trim()
        return when {
            c == "once" -> Schedule.UntilDone
            c.startsWith("permonth:") ->
                c.removePrefix("permonth:").toIntOrNull()?.takeIf { it in 1..31 }?.let { Schedule.TimesPerMonth(it) }
                    ?: Schedule.Daily
            c.startsWith("perweek:") ->
                c.removePrefix("perweek:").toIntOrNull()?.takeIf { it in 1..7 }?.let { Schedule.TimesPerWeek(it) }
                    ?: Schedule.Daily
            c.startsWith("weekly:") -> {
                val body = c.removePrefix("weekly:")
                // "+slide" (or an old "+N" grace window, N > 0) means it can slide until next time.
                val suffix = body.substringAfter('+', "")
                val slides = suffix == "slide" || (suffix.toIntOrNull() ?: 0) > 0
                val days = body.substringBefore('+').split(',').mapNotNull { day(it) }.toSet()
                if (days.isEmpty()) Schedule.Daily else Schedule.Weekly(days, slides)
            }
            else -> Schedule.Daily
        }
    }

    fun encode(rule: AutoRule): String = when (rule) {
        AutoRule.None -> "none"
        AutoRule.WeightLogged -> "weight"
        AutoRule.FoodDiaryComplete -> "diary"
        is AutoRule.Steps -> "steps:${rule.min}"
        is AutoRule.CaloriesAtMost -> "kcalmax:${rule.maxKcal}"
        is AutoRule.Exercise -> "exercise:" + rule.kinds.sorted().joinToString(",") { it.name }
        // "ynabclean" alone is the automatic rule; with a date it's a hand check from that day.
        is AutoRule.BudgetClean -> "ynabclean" + (rule.handFrom?.let { ":$it" } ?: "")
        is AutoRule.BudgetReconciled -> "ynabrecon" + rule.accounts.sorted().joinToString(",").let { if (it.isEmpty()) "" else ":$it" }
        is AutoRule.WorkoutLogged -> "lift" + (rule.routineId?.let { ":$it" } ?: "")
        // The name URL-encoded, with spaces as %20 so a name never ends in the "+hand" suffix.
        is AutoRule.SupplementLogged -> "supp:name=" + Supplements.urlEncode(rule.nameContains.trim())
    }

    /** Suffix on a stored auto rule meaning "may also be checked off by hand". */
    private const val HAND_TOO = "+hand"

    private const val APP_GATE = "+app"

    /**
     * The auto rule as stored, with the by-hand switch and the app gate ([Habit.appGate]) riding
     * along (no schema change needed): `steps:8000+hand+app`.
     */
    fun encodeAuto(
        rule: AutoRule,
        handToo: Boolean,
        appGate: Boolean = false,
        offWorkout: Boolean = false,
        workoutQuestId: Long? = null,
    ): String =
        encode(rule) + (if (handToo && rule != AutoRule.None) HAND_TOO else "") + (if (appGate) APP_GATE else "") +
            (if (offWorkout) OFF_WORK + (workoutQuestId?.let { ":$it" } ?: "") else "")

    /**
     * Suffix meaning "not needed on workout days" ([Habit.offWorkout]), always last:
     * `+offwork` or `+offwork:12` (12 being the workout quest, [Habit.workoutQuestId]).
     */
    private const val OFF_WORK = "+offwork"
    private val OFF_WORK_TAIL = Regex("""\+offwork(:[^+]*)?$""")

    private fun stripOffWork(code: String): String = code.trim().replace(OFF_WORK_TAIL, "")

    fun decodeHandToo(code: String): Boolean = stripOffWork(code).removeSuffix(APP_GATE).endsWith(HAND_TOO)

    fun decodeAppGate(code: String): Boolean = stripOffWork(code).endsWith(APP_GATE)

    fun decodeOffWorkout(code: String): Boolean = OFF_WORK_TAIL.containsMatchIn(code.trim())

    fun decodeWorkoutQuestId(code: String): Long? =
        OFF_WORK_TAIL.find(code.trim())?.groupValues?.get(1)?.removePrefix(":")?.toLongOrNull()?.takeIf { it > 0 }

    fun decodeAutoRule(code: String): AutoRule {
        val c = stripOffWork(code).removeSuffix(APP_GATE).removeSuffix(HAND_TOO)
        val arg = c.substringAfter(':', "")
        return when (c.substringBefore(':')) {
            "weight" -> AutoRule.WeightLogged
            // "meals" was the old meal-count rule; those quests are the food diary now.
            "diary", "meals" -> AutoRule.FoodDiaryComplete
            "steps" -> arg.toLongOrNull()?.takeIf { it > 0 }?.let { AutoRule.Steps(it) } ?: AutoRule.None
            "ynabclean" -> AutoRule.BudgetClean(runCatching { LocalDate.parse(arg) }.getOrNull())
            // "ynabrecon:N" was the old "within N days" form; it now means "since this period began",
            // for every account. Otherwise the argument lists the account ids the quest watches.
            "ynabrecon" -> AutoRule.BudgetReconciled(
                if (arg.isEmpty() || arg.all(Char::isDigit)) emptySet()
                else arg.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            )
            // "lift" is any workout finished in the Lift tab; "lift:12" only routine 12.
            "lift" -> if (arg.isEmpty()) AutoRule.WorkoutLogged()
                else arg.toLongOrNull()?.takeIf { it > 0 }?.let { AutoRule.WorkoutLogged(it) } ?: AutoRule.None
            "kcalmax" -> arg.toIntOrNull()?.takeIf { it > 0 }?.let { AutoRule.CaloriesAtMost(it) } ?: AutoRule.None
            "exercise" -> arg.split(',')
                .mapNotNull { n -> ExerciseKind.entries.firstOrNull { it.name == n.trim() } }
                .toSet().takeIf { it.isNotEmpty() }?.let { AutoRule.Exercise(it) } ?: AutoRule.None
            // "supp:name=Vitamin%20D": a nutrition entry whose name contains it. No name: no rule.
            "supp" -> arg.split(';').firstOrNull { it.startsWith("name=") }?.removePrefix("name=")
                ?.let { Supplements.urlDecode(it) }?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { AutoRule.SupplementLogged(it) } ?: AutoRule.None
            else -> AutoRule.None
        }
    }

    fun decodeStat(name: String): Stat = Stat.entries.firstOrNull { it.name == name } ?: Stat.DISCIPLINE

    private fun day(abbrev: String): DayOfWeek? {
        val a = abbrev.trim().uppercase()
        if (a.length < 3) return null
        return DayOfWeek.entries.firstOrNull { it.name.startsWith(a.take(3)) }
    }

    /** "daily", "weekly on Tue", "weekly on Thu, Sun", "until done" — the row subtitle. */
    fun describe(schedule: Schedule): String = when (schedule) {
        Schedule.Daily -> "daily"
        Schedule.UntilDone -> "keep until complete"
        is Schedule.TimesPerWeek -> if (schedule.times == 1) "once a week" else "${schedule.times}× a week"
        is Schedule.TimesPerMonth -> if (schedule.times == 1) "once a month" else "${schedule.times}× a month"
        is Schedule.Weekly -> (if (schedule.days.size == 7) "daily" else
            "weekly on " + schedule.days.sorted().joinToString(", ") {
                it.name.take(1) + it.name.substring(1, 3).lowercase()
            }) + if (schedule.slides) " · can slide" else ""
    }
}
