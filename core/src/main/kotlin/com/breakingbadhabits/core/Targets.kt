package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * A daily target: something measured, not checked off. Health Connect fills it in and it shows as
 * a ring or bar. Hitting one earns bonus XP; missing one costs nothing (no heat, and it can't
 * spoil a perfect day).
 *
 * @param roundTo what a smart goal's daily number is rounded to: steps to the nearest 100,
 *   minutes to whole minutes, kcal to the nearest 10.
 */
enum class TargetKind(
    val label: String,
    val unit: String,
    val atMost: Boolean,
    val defaultGoal: Int,
    val roundTo: Int,
) {
    STEPS("Steps", "steps", false, 10_000, 100),
    CALORIES_MAX("Calories", "kcal", true, 2_200, 10),
    ACTIVE_MINUTES("Active time", "min", false, 30, 1),
    ACTIVE_CALORIES("Activity burn", "kcal", false, 400, 10),
    ;

    /** Only "reach at least" targets can be smart. A calorie limit stays the number you typed. */
    val canBeSmart: Boolean get() = !atMost

    /** Beat-recent's floor until the owner sets one: half the usual goal (5,000 steps, 15 min…). */
    val defaultFloor: Int get() = defaultGoal / 2
}

/** How an "at least" target picks each day's goal. */
enum class GoalMode(val label: String) {
    /** The number you typed, every day. */
    FIXED("Fixed"),

    /** From your recent median up to an end goal by an end date, a step each Monday. */
    RAMP("Ramp to goal"),

    /** Each week: your median of the 14 days with data before Monday, plus a percentage. */
    BEAT_RECENT("Beat recent"),
}

/**
 * One target's settings. [goal] is the number typed for Fixed. It also stays the goal for the days
 * before a smart mode started, and is the ramp's starting point when there was too little history.
 *
 * Smart settings ([mode] and the rest) are kept when switching back to Fixed, so switching again
 * offers the same end goal, date, percentage and floor. Choosing a smart mode records [baseline]
 * and [startDate] afresh (see [Targets.choose]).
 */
data class Target(
    val kind: TargetKind,
    val goal: Int,
    val enabled: Boolean = true,
    val mode: GoalMode = GoalMode.FIXED,
    /** Ramp: where it ends up. */
    val endGoal: Int? = null,
    /** Ramp: the day it gets there. */
    val endDate: LocalDate? = null,
    /** Ramp: the recent median when the ramp was chosen (or [goal], with too little history). */
    val baseline: Int? = null,
    /** The day the smart mode was chosen. Days before it keep the Fixed [goal]. */
    val startDate: LocalDate? = null,
    /** Beat recent: percent above the median. */
    val pct: Int = Targets.DEFAULT_PCT,
    /** Beat recent: never below this. */
    val floor: Int? = null,
) {
    val smart: Boolean get() = mode != GoalMode.FIXED && kind.canBeSmart

    companion object {
        val defaults: List<Target> = listOf(
            Target(TargetKind.STEPS, TargetKind.STEPS.defaultGoal),
            Target(TargetKind.CALORIES_MAX, TargetKind.CALORIES_MAX.defaultGoal),
            Target(TargetKind.ACTIVE_MINUTES, TargetKind.ACTIVE_MINUTES.defaultGoal),
            // Off until the sync shows your phone actually reports it.
            Target(TargetKind.ACTIVE_CALORIES, TargetKind.ACTIVE_CALORIES.defaultGoal, enabled = false),
        )

        /**
         * "STEPS:10000:1;CALORIES_MAX:2200:1" — how the list is kept in settings. A target with
         * smart settings adds seven more fields:
         * `KIND:goal:on:MODE:endGoal:endDate:baseline:startDate:pct:floor` (empty when unset;
         * dates as 2026-03-01). A plain Fixed target keeps the old three-field form, and older
         * builds simply ignore the extra fields.
         */
        fun encode(targets: List<Target>): String = targets.joinToString(";") { t ->
            val base = "${t.kind.name}:${t.goal}:${if (t.enabled) 1 else 0}"
            val plain = t.mode == GoalMode.FIXED && t.endGoal == null && t.endDate == null &&
                t.baseline == null && t.startDate == null && t.pct == Targets.DEFAULT_PCT && t.floor == null
            if (plain) base
            else listOf(
                base, t.mode.name, t.endGoal?.toString().orEmpty(), t.endDate?.toString().orEmpty(),
                t.baseline?.toString().orEmpty(), t.startDate?.toString().orEmpty(), t.pct.toString(),
                t.floor?.toString().orEmpty(),
            ).joinToString(":")
        }

        /**
         * Unknown or damaged entries are dropped; kinds missing from [text] get their default. Old
         * three-field entries decode as Fixed. A damaged smart field is read as unset, and a mode
         * the kind can't have (a smart calorie limit) as Fixed.
         */
        fun decode(text: String?): List<Target> {
            val parsed = text.orEmpty().split(';').mapNotNull { part ->
                val bits = part.split(':')
                val kind = TargetKind.entries.firstOrNull { it.name == bits.getOrNull(0) } ?: return@mapNotNull null
                val goal = bits.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                fun int(i: Int) = bits.getOrNull(i)?.toIntOrNull()?.takeIf { it > 0 }
                fun date(i: Int) = bits.getOrNull(i)?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val mode = GoalMode.entries.firstOrNull { it.name == bits.getOrNull(3) }
                    ?.takeIf { kind.canBeSmart } ?: GoalMode.FIXED
                Target(
                    kind, goal, bits.getOrNull(2) != "0",
                    mode = mode,
                    endGoal = int(4),
                    endDate = date(5),
                    baseline = bits.getOrNull(6)?.toIntOrNull()?.takeIf { it >= 0 },
                    startDate = date(7),
                    pct = bits.getOrNull(8)?.toIntOrNull()?.coerceIn(0, Targets.MAX_PCT) ?: Targets.DEFAULT_PCT,
                    floor = int(9),
                )
            }.associateBy { it.kind }
            return defaults.map { parsed[it.kind] ?: it }
        }
    }
}

/** Where a day's goal came from, for the caption under a smart ring. */
enum class GoalBasis {
    /** The typed number: a Fixed target, or a smart one on a day before it started. */
    FIXED,
    /** Somewhere on the way up a ramp. */
    RAMPING,
    /** The ramp's end goal: the end date has passed, or the baseline was already there. */
    RAMP_DONE,
    /** Beat recent: the median plus the percentage. */
    MEDIAN,
    /** Beat recent: the floor, because the median was too low or there wasn't enough of it. */
    FLOOR,
}

/** A day's goal and how it was reached. [median] is set for Beat recent when there was enough history. */
data class DayGoal(val goal: Int, val basis: GoalBasis, val median: Double? = null)

data class TargetProgress(
    val target: Target,
    /** Null when Health Connect has nothing for this yet. */
    val value: Double?,
    val hit: Boolean,
    /**
     * False while the answer can still change: "at most" targets (calories) are only settled
     * once the day is over.
     */
    val settled: Boolean,
    val xp: Long,
    /** The goal that applied on this day: [Target.goal] unless the target is smart. */
    val goal: Int = target.goal,
    val basis: GoalBasis = GoalBasis.FIXED,
    /** Beat recent: the median the week's goal was built from. */
    val median: Double? = null,
) {
    /** 0..1 for drawing. For an "at most" target this is how much of the allowance is used. */
    val fraction: Float
        get() = ((value ?: 0.0) / goal).toFloat().coerceIn(0f, 1f)

    /** Over the limit on an "at most" target. */
    val over: Boolean get() = target.kind.atMost && (value ?: 0.0) > goal

    /** An "at most" target: what's left of the allowance (0 once over). */
    val left: Double get() = (goal - (value ?: 0.0)).coerceAtLeast(0.0)

    /** An "at most" target: how far past the limit (0 while under). */
    val overBy: Double get() = ((value ?: 0.0) - goal).coerceAtLeast(0.0)

    /** 0..1: the share of the allowance still left. 1 with nothing eaten, 0 at or over the limit. */
    val leftFraction: Float get() = (left / goal).toFloat().coerceIn(0f, 1f)

    /** 0..1: how far over, as a share of the limit, capped at one extra lap. */
    val overFraction: Float get() = (overBy / goal).toFloat().coerceIn(0f, 1f)

    val valueText: String get() = value?.roundToInt()?.let { "%,d".format(it) } ?: "—"
}

object Targets {
    const val XP_PER_TARGET = 30

    /** Beat recent: how many days with data make up "recent", and the fewest that count. */
    const val RECENT_DAYS = 14
    const val MIN_DATA_DAYS = 3

    /**
     * How far back to look for those days. Gaps (a phone left at home) are skipped, but data
     * from months ago is not "recent".
     */
    const val LOOKBACK_DAYS = 56L

    const val DEFAULT_PCT = 10
    const val MAX_PCT = 100

    /** Ramp: the end date offered first, in weeks from today. */
    const val DEFAULT_RAMP_WEEKS = 8L

    /**
     * @param dayOver whether the day has ended. Reaching a "do at least" goal counts the moment
     *   it happens; staying under a limit only counts once the day is over, and only if
     *   something was logged — an empty food diary is not a successful diet.
     * @param date the day being judged; smart goals need it (and [history]) to know their goal.
     *   Without it every target uses its typed goal.
     */
    fun evaluate(
        targets: List<Target>,
        day: HealthDay?,
        dayOver: Boolean,
        date: LocalDate? = day?.date,
        history: Map<LocalDate, HealthDay> = emptyMap(),
    ): List<TargetProgress> =
        targets.filter { it.enabled }.map { t ->
            val value: Double? = when (t.kind) {
                TargetKind.STEPS -> day?.steps?.toDouble()
                TargetKind.CALORIES_MAX -> day?.caloriesIn
                TargetKind.ACTIVE_MINUTES -> day?.exerciseMinutes?.takeIf { it > 0 }?.toDouble()
                TargetKind.ACTIVE_CALORIES -> day?.activeCalories
            }
            val dayGoal = if (date == null) DayGoal(t.goal, GoalBasis.FIXED) else goalDetail(t, date, history)
            val goal = dayGoal.goal
            val hit = when {
                value == null -> false
                t.kind.atMost -> dayOver && value > 0.0 && value <= goal
                else -> value >= goal
            }
            TargetProgress(
                t, value, hit, settled = !t.kind.atMost || dayOver, xp = if (hit) XP_PER_TARGET.toLong() else 0L,
                goal = goal, basis = dayGoal.basis, median = dayGoal.median,
            )
        }

    /**
     * The goal [target] asks for on [date]. Worked out from the stored settings and the health
     * history alone, so replaying the past gives every day the goal it had at the time.
     */
    fun goalFor(target: Target, date: LocalDate, history: Map<LocalDate, HealthDay>): Int =
        goalDetail(target, date, history).goal

    /** [goalFor], with where the number came from. */
    fun goalDetail(target: Target, date: LocalDate, history: Map<LocalDate, HealthDay>): DayGoal {
        val fixed = DayGoal(target.goal, GoalBasis.FIXED)
        if (!target.smart) return fixed
        val start = target.startDate
        if (start != null && date.isBefore(start)) return fixed
        return when (target.mode) {
            GoalMode.FIXED -> fixed
            GoalMode.RAMP -> ramp(target, date) ?: fixed
            GoalMode.BEAT_RECENT -> beatRecent(target, date, history)
        }
    }

    /**
     * Ramp: one step each Monday, in a straight line from the baseline (the week it started) to
     * the end goal (the week of the end date), so the end date is already at the goal. After the
     * end date it stays at the goal, and a baseline already at the goal means the goal from the
     * start. Steps in between are rounded ([TargetKind.roundTo]) and never pass the goal.
     */
    private fun ramp(t: Target, date: LocalDate): DayGoal? {
        val end = t.endGoal ?: return null
        val endDate = t.endDate ?: return null
        val baseline = t.baseline ?: return null
        val start = t.startDate ?: return null
        if (baseline >= end) return DayGoal(end, GoalBasis.RAMP_DONE)
        val weeks = weeksBetween(start, endDate)
        val k = weeksBetween(start, date)
        if (k >= weeks || date.isAfter(endDate)) return DayGoal(end, GoalBasis.RAMP_DONE)
        val raw = baseline + (end - baseline).toDouble() * k / weeks
        val goal = round(t.kind, raw).coerceAtMost(end).coerceAtLeast(t.kind.roundTo)
        return DayGoal(goal, GoalBasis.RAMPING)
    }

    /**
     * Beat recent: the week's goal is set on its Monday, from the median of the 14 days with
     * data before that Monday, times 1 + pct, rounded, and never below the floor. With fewer than
     * 3 days of data, the floor.
     */
    private fun beatRecent(t: Target, date: LocalDate, history: Map<LocalDate, HealthDay>): DayGoal {
        val floor = t.floor ?: t.kind.defaultFloor
        val median = recentMedian(t.kind, history, before = mondayOf(date))
            ?: return DayGoal(floor, GoalBasis.FLOOR)
        val goal = round(t.kind, median * (1 + t.pct / 100.0))
        return if (goal < floor) DayGoal(floor, GoalBasis.FLOOR, median) else DayGoal(goal, GoalBasis.MEDIAN, median)
    }

    /** The Monday a week's goal is set on. */
    fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Mondays passed from [from]'s week to [to]'s week (0 in the same week; negative before it). */
    fun weeksBetween(from: LocalDate, to: LocalDate): Int =
        ChronoUnit.WEEKS.between(mondayOf(from), mondayOf(to)).toInt()

    /** Steps to the nearest 100, minutes to whole minutes, kcal to the nearest 10. Half rounds up. */
    fun round(kind: TargetKind, value: Double): Int = (value / kind.roundTo).roundToInt() * kind.roundTo

    /**
     * What a day counts as "data" for a measure: steps above zero; active time on any day the
     * phone reported anything (a day of no workouts is a real 0, not a gap); activity calories
     * whenever reported. Null means no data that day.
     */
    fun measured(kind: TargetKind, day: HealthDay?): Double? = when {
        day == null -> null
        kind == TargetKind.STEPS -> day.steps?.takeIf { it > 0 }?.toDouble()
        kind == TargetKind.ACTIVE_MINUTES -> if (day.healthReported) day.exerciseMinutes.toDouble() else null
        kind == TargetKind.ACTIVE_CALORIES -> day.activeCalories
        else -> day.caloriesIn?.takeIf { it > 0 }
    }

    /**
     * The median of the last [RECENT_DAYS] days with data before [before] (that day not
     * included), looking back at most [LOOKBACK_DAYS]. Null with fewer than [MIN_DATA_DAYS].
     */
    fun recentMedian(kind: TargetKind, history: Map<LocalDate, HealthDay>, before: LocalDate): Double? {
        val values = ArrayList<Double>(RECENT_DAYS)
        var d = before.minusDays(1)
        val stop = before.minusDays(LOOKBACK_DAYS)
        while (values.size < RECENT_DAYS && !d.isBefore(stop)) {
            measured(kind, history[d])?.let { values += it }
            d = d.minusDays(1)
        }
        return if (values.size < MIN_DATA_DAYS) null else median(values)
    }

    fun median(values: List<Double>): Double {
        val s = values.sorted()
        val mid = s.size / 2
        return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2
    }

    /**
     * Switch [target] to [mode] on [today]. A smart mode records today as its start, and a ramp
     * records its baseline: the median of the last 14 days with data before today, or the typed
     * goal when there are fewer than 3. Missing settings get their defaults: the ramp ends at the
     * typed goal 8 weeks from now; beat recent is +10% with a floor of half the usual goal.
     */
    fun choose(target: Target, mode: GoalMode, today: LocalDate, history: Map<LocalDate, HealthDay>): Target {
        if (mode == GoalMode.FIXED || !target.kind.canBeSmart) return target.copy(mode = GoalMode.FIXED)
        val median = recentMedian(target.kind, history, before = today)
        return target.copy(
            mode = mode,
            startDate = today,
            baseline = if (mode == GoalMode.RAMP) median?.roundToInt() ?: target.goal else target.baseline,
            endGoal = target.endGoal ?: target.goal,
            endDate = target.endDate?.takeIf { it.isAfter(today) } ?: today.plusWeeks(DEFAULT_RAMP_WEEKS),
            floor = target.floor ?: target.kind.defaultFloor,
        )
    }

    /** A ramp's step per week before rounding, or null when it isn't climbing. */
    fun rampPerWeek(t: Target): Double? {
        val end = t.endGoal ?: return null
        val baseline = t.baseline ?: return null
        val start = t.startDate ?: return null
        val endDate = t.endDate ?: return null
        val weeks = weeksBetween(start, endDate)
        if (baseline >= end || weeks <= 0) return null
        return (end - baseline).toDouble() / weeks
    }
}
