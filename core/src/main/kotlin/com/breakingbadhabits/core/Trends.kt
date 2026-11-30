package com.breakingbadhabits.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * How far back the Stats charts look. A week and a month show one bar per day; three months
 * would be bars a few pixels wide on a phone, so it shows one bar per 7 days instead.
 */
enum class TrendPeriod(val label: String, val days: Int, val bucketDays: Int) {
    WEEK("Week", 7, 1),
    MONTH("Month", 30, 1),
    QUARTER("3 months", 91, 7),
}

/**
 * One bar on a Stats chart: a day, or [days] days added up. Read from what is already stored
 * (Health Connect days and the replay); nothing here is saved.
 */
data class TrendBar(
    val from: LocalDate,
    val to: LocalDate,
    /** The day's figure, or the average of the days that had one. Null: no data at all. */
    val value: Double?,
    /** The day's goal or limit as the replay judged it (or the average of those). Null: no target. */
    val goal: Double?,
    /** Goal reached, or kept under the limit. */
    val hit: Boolean,
    /** Over a limit ("at most" targets only). */
    val over: Boolean,
    /** Drawn faded: a calorie day whose food diary wasn't marked complete. */
    val dimmed: Boolean,
    val days: Int = 1,
    /** Days with a figure, days that hit, and days dimmed, for the tap readout of a 7-day bar. */
    val dataDays: Int = if (value != null) 1 else 0,
    val hitDays: Int = if (hit) 1 else 0,
    val dimDays: Int = if (dimmed) 1 else 0,
)

/** XP earned in a day (or a run of days), the heat it ended on, and any level reached. */
data class XpBar(
    val from: LocalDate,
    val to: LocalDate,
    val xp: Long,
    /** Heat at the end of the day (the last day of the run); null before tracking began. */
    val heat: Int?,
    /** The highest new level reached in the run, or null when there was no level-up. */
    val levelUp: Int?,
    val days: Int = 1,
)

/** Weight from the first weigh-in of a period to the last one. */
data class WeightChange(val from: LocalDate, val to: LocalDate, val fromLb: Double, val toLb: Double) {
    val deltaLb: Double get() = toLb - fromLb
    val days: Int get() = ChronoUnit.DAYS.between(from, to).toInt()
}

object Trends {
    /** Days in the moving average drawn through the weigh-ins. */
    const val AVERAGE_DAYS = 7

    /** The [period]'s days, oldest first, ending with [today]. */
    fun dates(today: LocalDate, period: TrendPeriod): List<LocalDate> =
        (period.days - 1 downTo 0).map { today.minusDays(it.toLong()) }

    /**
     * For each of [dates], the average of the values in the [window] days ending on it, reading
     * further back than [dates] where [values] has data. Null where those days had nothing, so
     * the line has a gap rather than dropping to zero.
     */
    fun movingAverage(values: Map<LocalDate, Double>, dates: List<LocalDate>, window: Int = AVERAGE_DAYS): List<Double?> =
        dates.map { d ->
            val seen = (0 until window.coerceAtLeast(1)).mapNotNull { values[d.minusDays(it.toLong())] }
            if (seen.isEmpty()) null else seen.average()
        }

    /** The first and last weigh-in among [dates]; null with fewer than two. */
    fun weightChange(weights: Map<LocalDate, Double>, dates: List<LocalDate>): WeightChange? {
        val seen = dates.filter { weights[it] != null }
        if (seen.size < 2) return null
        val first = seen.first()
        val last = seen.last()
        return WeightChange(first, last, weights.getValue(first), weights.getValue(last))
    }

    /** What Health Connect reported for [kind] on [day], the same reading [Targets.evaluate] uses. */
    fun valueOf(kind: TargetKind, day: HealthDay?): Double? = when (kind) {
        TargetKind.STEPS -> day?.steps?.toDouble()
        TargetKind.CALORIES_MAX -> day?.caloriesIn
        TargetKind.ACTIVE_MINUTES -> day?.exerciseMinutes?.takeIf { it > 0 }?.toDouble()
        TargetKind.ACTIVE_CALORIES -> day?.activeCalories
    }

    /** Whether the replay judged [kind] on [date]: the target was switched on for that day. */
    fun targetOn(days: Map<LocalDate, DaySummary>, date: LocalDate, kind: TargetKind): Boolean =
        days[date]?.targets?.any { it.target.kind == kind } == true

    /**
     * One bar per day for [kind]. The figure comes from Health Connect; the goal and whether it
     * was hit come from that day's evaluated targets in the replay, so a goal that changes from
     * day to day is drawn as it was on each day. Calorie days whose food diary was not marked
     * complete are [TrendBar.dimmed] (only when there is a Food diary complete quest).
     */
    fun dailyBars(
        kind: TargetKind,
        dates: List<LocalDate>,
        days: Map<LocalDate, DaySummary>,
        health: Map<LocalDate, HealthDay>,
    ): List<TrendBar> = dates.map { date ->
        val judged = days[date]?.targets?.firstOrNull { it.target.kind == kind }
        val value = valueOf(kind, health[date]) ?: judged?.value
        val goal = judged?.goal?.toDouble()
        val over = kind.atMost && value != null && goal != null && value > goal
        val hit = judged?.hit == true && !over
        val dimmed = kind == TargetKind.CALORIES_MAX && value != null && days[date]?.diaryComplete == false
        TrendBar(date, date, value, goal, hit, over, dimmed)
    }

    /**
     * [bars] gathered [size] at a time, oldest first, the last group ending on the last bar. A
     * group's figure is the average of its days with data, its goal the average of its goals; it
     * counts as hit when that average reaches the average goal (or stays under the limit).
     */
    fun bucket(bars: List<TrendBar>, size: Int, atMost: Boolean): List<TrendBar> {
        if (size <= 1) return bars
        // Group from the end, so the newest group is always a full one.
        return bars.reversed().chunked(size).map { it.reversed() }.reversed().map { group ->
            val values = group.mapNotNull { it.value }
            val goals = group.mapNotNull { it.goal }
            val value = values.takeIf { it.isNotEmpty() }?.average()
            val goal = goals.takeIf { it.isNotEmpty() }?.average()
            val over = atMost && value != null && goal != null && value > goal
            val hit = value != null && goal != null && if (atMost) !over else value >= goal
            val dimDays = group.count { it.dimmed }
            TrendBar(
                group.first().from, group.last().to, value, goal, hit, over,
                dimmed = values.isNotEmpty() && dimDays * 2 > values.size,
                days = group.size, dataDays = values.size, hitDays = group.count { it.hit }, dimDays = dimDays,
            )
        }
    }

    /**
     * [dailyBars], starting at the first day with a figure or a goal (a chart doesn't open on a
     * blank run from before your data began), then bucketed as the [period] wants. Empty when no
     * day of the period has either.
     */
    fun bars(
        kind: TargetKind,
        today: LocalDate,
        period: TrendPeriod,
        days: Map<LocalDate, DaySummary>,
        health: Map<LocalDate, HealthDay>,
    ): List<TrendBar> = bucket(
        dailyBars(kind, dates(today, period), days, health).dropWhile { it.value == null && it.goal == null },
        period.bucketDays, kind.atMost,
    )

    /**
     * The weight chart's days: [dates] from the first one with a weigh-in in its moving-average
     * window, so the chart starts where the line does. Empty when there is none.
     */
    fun weightDates(weights: Map<LocalDate, Double>, dates: List<LocalDate>, window: Int = AVERAGE_DAYS): List<LocalDate> {
        val first = movingAverage(weights, dates, window).indexOfFirst { it != null }
        return if (first < 0) emptyList() else dates.drop(first)
    }

    /**
     * XP earned each day of [dates], the heat each day ended on, and the level reached when a day
     * took you past one. Levels are worked out from the running total of the whole replay (XP
     * earned minus any lost to missed days), so the first day shown knows where it started from.
     *
     * @param currentHeat heat right now, which is where today "ends" so far.
     */
    fun xpBars(days: Map<LocalDate, DaySummary>, dates: List<LocalDate>, today: LocalDate, currentHeat: Int): List<XpBar> {
        val wanted = dates.toSet()
        val levelAfter = HashMap<LocalDate, Int>()
        val levelUp = HashMap<LocalDate, Int>()
        var total = 0L
        var level = Leveling.progressFor(0).level
        for (day in days.values.sortedBy { it.date }) {
            total = (total + day.xp - day.xpLost).coerceAtLeast(0)
            val now = Leveling.progressFor(total).level
            if (now > level && day.date in wanted) levelUp[day.date] = now
            level = now
            levelAfter[day.date] = now
        }
        return dates.map { date ->
            val day = days[date]
            val heat = when {
                day == null -> null
                date == today -> currentHeat
                else -> days[date.plusDays(1)]?.heatAtStart ?: currentHeat
            }
            XpBar(date, date, day?.xp ?: 0L, heat, levelUp[date])
        }
    }

    /** [xpBars] gathered [size] days at a time: XP added up, heat as the run ended. */
    fun bucketXp(bars: List<XpBar>, size: Int): List<XpBar> {
        if (size <= 1) return bars
        return bars.reversed().chunked(size).map { it.reversed() }.reversed().map { group ->
            XpBar(
                group.first().from, group.last().to, group.sumOf { it.xp },
                heat = group.lastOrNull { it.heat != null }?.heat,
                levelUp = group.mapNotNull { it.levelUp }.maxOrNull(),
                days = group.size,
            )
        }
    }

    /**
     * The XP and heat charts' bars for [period], starting on the first day the replay has (the
     * day tracking began, when that is inside the period): days before it have no XP and no heat
     * to draw, so they are left off rather than shown blank.
     */
    fun xpBars(ledger: Ledger, period: TrendPeriod): List<XpBar> = bucketXp(
        xpBars(ledger.days, dates(ledger.today, period), ledger.today, ledger.heat).dropWhile { it.heat == null },
        period.bucketDays,
    )

    /**
     * A round number at or above [value] for the top of a chart's axis: 1, 2, 2.5 or 5 times a
     * power of ten (so 8,412 steps tops out at 10,000 and 2,350 kcal at 2,500).
     */
    fun niceCeil(value: Double): Double {
        if (value <= 0.0 || value.isNaN()) return 1.0
        val power = 10.0.pow(floor(log10(value)))
        val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * power >= value * (1 - 1e-9) }
        return step * power
    }
}
