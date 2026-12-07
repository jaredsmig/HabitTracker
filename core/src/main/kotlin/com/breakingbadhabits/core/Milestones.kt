package com.breakingbadhabits.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** What a milestone counts. */
enum class MilestoneMeasure(val label: String, val defaultUnit: String, val needsQuest: Boolean = false) {
    /** The latest weigh-in from Health Connect. Works for a lower or a higher target. */
    WEIGHT("Weight", "lb"),
    /** A number you type in yourself, whenever it changes. */
    MANUAL("A number I enter", ""),
    /** Steps added up from the start date. */
    STEPS_TOTAL("Total steps", "steps"),
    /** Workout minutes added up from the start date. */
    WORKOUT_MINUTES_TOTAL("Total workout minutes", "min"),
    /** Days a chosen quest was completed, from the start date. */
    QUEST_COUNT("Times a quest is done", "times", needsQuest = true),
    /** The chosen quest's current streak. */
    QUEST_STREAK("A quest streak", "in a row", needsQuest = true),
}

/**
 * A goal with a deadline: get from [startValue] to [targetValue] by [dueDate].
 *
 * [rewardXp] is fixed when the milestone is made (see [Milestones.payoutFor]). It is a property
 * of the goal, not a record of anything paid: what was actually earned is always re-derived in
 * the [Ledger] replay.
 */
data class Milestone(
    val id: Long,
    val name: String,
    val emoji: String,
    val measure: MilestoneMeasure,
    val startValue: Double,
    val targetValue: Double,
    val startDate: LocalDate,
    val dueDate: LocalDate,
    val unit: String = measure.defaultUnit,
    /** For the quest measures: which quest. */
    val habitId: Long? = null,
    val rewardXp: Long = Milestones.payoutFor(startDate, dueDate),
    /** Set when this milestone continues one whose date passed. */
    val extendedFrom: Long? = null,
) {
    /** How far [value] is from start to target, 0 to 1. Works in either direction. */
    fun fractionAt(value: Double): Double {
        val span = targetValue - startValue
        if (span == 0.0) return 1.0
        return ((value - startValue) / span).coerceIn(0.0, 1.0)
    }

    /** Where a straight line from start to target puts you on [date], 0 to 1. */
    fun expectedFractionOn(date: LocalDate): Double {
        val total = ChronoUnit.DAYS.between(startDate, dueDate)
        if (total <= 0) return 1.0
        return (ChronoUnit.DAYS.between(startDate, date).toDouble() / total).coerceIn(0.0, 1.0)
    }
}

/** A dated value for a [MilestoneMeasure.MANUAL] milestone. */
data class MilestoneEntry(val milestoneId: Long, val date: LocalDate, val value: Double)

enum class MilestoneState { UPCOMING, OPEN, REACHED, MISSED }

enum class MilestoneEventKind { CHECKPOINT, REACHED, PARTIAL }

/** Something a milestone paid out, on the day it happened. */
data class MilestoneEvent(
    val milestoneId: Long,
    val name: String,
    val emoji: String,
    val kind: MilestoneEventKind,
    /** 25/50/75 for a checkpoint, 100 when reached, how far you got for partial credit. */
    val percent: Int,
    val xp: Long,
    val date: LocalDate,
)

/** The dates and values a milestone chart spans ([MilestoneStatus.chartWindow]). */
data class ChartWindow(val from: LocalDate, val to: LocalDate, val low: Double, val high: Double)

/** Where a milestone stands today, as the screens show it. */
data class MilestoneStatus(
    val milestone: Milestone,
    val state: MilestoneState,
    /** The measured value now (or when it closed). */
    val value: Double,
    /** Furthest progress reached, 0 to 1. Rewards go by this, so a bad week can't un-earn one. */
    val best: Double,
    /** Checkpoints passed: any of 25, 50, 75. */
    val checkpoints: Set<Int>,
    val reachedOn: LocalDate?,
    /** Everything this milestone has paid so far. */
    val xpEarned: Long,
    /** Where the straight-line pace says you should be today, 0 to 1. */
    val expected: Double,
    val daysLeft: Int,
    /** The value on each day since the start, for the chart. */
    val history: List<Pair<LocalDate, Double>>,
) {
    /** Progress right now, 0 to 1 (can dip below [best] if the number slid back). */
    val fraction: Double get() = milestone.fractionAt(value)

    /**
     * The progress the screens show: where you are now while it runs, so sliding back shows. Once
     * it has closed, the best it reached (what it was paid on); a reached one shows 100%.
     * Rewards always go by [best], so a bad week never takes back what was paid.
     */
    val shown: Double get() = when (state) {
        MilestoneState.REACHED -> 1.0
        MilestoneState.MISSED -> best
        MilestoneState.OPEN, MilestoneState.UPCOMING -> fraction.coerceIn(0.0, 1.0)
    }

    /** True when the number has slid back from its best by a whole percent or more. */
    val slidBack: Boolean get() = state == MilestoneState.OPEN && best - shown >= 0.005

    /**
     * Where the chart looks. [recent] zooms to the latest [RECENT_DAYS] of numbers, with the value
     * axis fitted to them alone, so day-to-day changes show (the pace line may run off the edge).
     * Otherwise it spans the whole goal: start date to due date, start value to target.
     */
    fun chartWindow(recent: Boolean): ChartWindow {
        val m = milestone
        if (!recent || history.isEmpty()) {
            val values = history.map { it.second } + m.startValue + m.targetValue
            return ChartWindow(m.startDate, maxOf(m.dueDate, m.startDate.plusDays(1)), values.min(), values.max())
        }
        val last = history.last().first
        val from = maxOf(history.first().first, last.minusDays(RECENT_DAYS - 1L))
        val shownPoints = history.filter { !it.first.isBefore(from) }
        val values = shownPoints.map { it.second }
        var lo = values.min()
        var hi = values.max()
        // A flat stretch still gets some height, so a small change isn't blown up to the full chart.
        val minSpan = abs(m.targetValue - m.startValue) * 0.02
        if (hi - lo < minSpan) {
            val mid = (hi + lo) / 2
            lo = mid - minSpan / 2
            hi = mid + minSpan / 2
        }
        val margin = (hi - lo) * 0.1
        return ChartWindow(from, if (last.isAfter(from)) last else from.plusDays(1), lo - margin, hi + margin)
    }

    /** Where the straight-line pace says the value should be on [date]. */
    fun paceAt(date: LocalDate): Double {
        val m = milestone
        val total = ChronoUnit.DAYS.between(m.startDate, m.dueDate).coerceAtLeast(1).toDouble()
        val t = (ChronoUnit.DAYS.between(m.startDate, date) / total).coerceIn(0.0, 1.0)
        return m.startValue + (m.targetValue - m.startValue) * t
    }

    companion object {
        /** How many days the chart's recent view shows. */
        const val RECENT_DAYS = 30
    }
    val aheadOfPace: Boolean get() = fraction >= expected
    /** How far off the pace line you are, in the milestone's own unit (always positive). */
    val paceGap: Double get() = abs(fraction - expected) * abs(milestone.targetValue - milestone.startValue)
    /** What is still unpaid of the full reward: what an extension is worth. */
    val remainingXp: Long get() = (milestone.rewardXp - (best * milestone.rewardXp).roundToLong()).coerceAtLeast(0)
}

object Milestones {
    const val PAYOUT_BASE = 200L
    const val PAYOUT_PER_DAY = 2L
    const val PAYOUT_MAX = 400L
    /** Passing these is noted on Today, but pays nothing: the reward waits for the goal. */
    val CHECKPOINTS = listOf(25, 50, 75)

    /**
     * The reward for reaching a milestone: a small boost of 2 to 4 good days. 200 XP plus 2 for
     * every day it runs, up to 400 (decided by the owner: the old 500 + 80 a day, up to 15,000,
     * made one goal worth weeks of quests).
     */
    fun payoutFor(start: LocalDate, due: LocalDate): Long {
        val days = ChronoUnit.DAYS.between(start, due).coerceAtLeast(1)
        return (PAYOUT_BASE + PAYOUT_PER_DAY * days).coerceAtMost(PAYOUT_MAX)
    }

    /**
     * A saved reward brought onto the current rule, once (database v12, and old backups when they
     * are loaded). A milestone's own reward is worked out again from its dates. An extension is
     * worth what the earlier one left unpaid, which can't be worked out from its own row, so it
     * keeps that but never more than its dates would pay. Running it twice changes nothing.
     */
    fun resized(stored: Long, start: LocalDate, due: LocalDate, extended: Boolean): Long {
        val fresh = payoutFor(start, due)
        return if (extended) stored.coerceIn(1, fresh) else fresh
    }

    /**
     * What a missed milestone pays when its date passes: the share of the reward matching how
     * far you got. Never negative.
     */
    fun partialXp(m: Milestone, best: Double): Long = (best * m.rewardXp).roundToLong().coerceAtLeast(0)

    /**
     * A new milestone for the rest of one whose date passed: it starts where that one ended and
     * is worth what that one left unpaid, so nothing is paid twice and nothing is lost.
     */
    fun extend(missed: MilestoneStatus, today: LocalDate, newDue: LocalDate): Milestone =
        missed.milestone.copy(
            id = 0,
            startValue = missed.value,
            startDate = today,
            dueDate = newDue,
            rewardXp = missed.remainingXp.coerceAtLeast(1),
            extendedFrom = missed.milestone.id,
        )
}

/**
 * Walks milestones through the [Ledger] replay one day at a time and says what each day paid.
 * It holds no stored awards: run it again over the same history and it pays the same things on
 * the same days.
 *
 * A reward goes by the furthest point reached, so each threshold pays once, on the day it is
 * first crossed, and sliding back never takes one away.
 */
internal class MilestoneTracker(
    milestones: List<Milestone>,
    entries: List<MilestoneEntry>,
    private val health: Map<LocalDate, HealthDay>,
    /** First day the replay will hand to [advance]. */
    replayStart: LocalDate,
    private val today: LocalDate,
) {
    private class Run(val m: Milestone) {
        var value = m.startValue
        var total = 0.0
        var best = 0.0
        val paid = sortedSetOf<Int>()
        var reachedOn: LocalDate? = null
        var missed = false
        var xp = 0L
        val history = ArrayList<Pair<LocalDate, Double>>()
    }

    class DayResult(val events: List<MilestoneEvent>) {
        val xp: Long get() = events.sumOf { it.xp }
        /** Reaching a milestone clears heat. */
        val wipeHeat: Boolean get() = events.any { it.kind == MilestoneEventKind.REACHED }
    }

    private val runs = milestones.sortedBy { it.id }.map { Run(it) }
    private val entryOn: Map<Long, Map<LocalDate, Double>> =
        entries.groupBy { it.milestoneId }.mapValues { (_, list) -> list.associate { it.date to it.value } }

    /** Paid on days before the replay began (a milestone started earlier); handed out on its first day. */
    private val backlog = ArrayList<MilestoneEvent>()

    init {
        for (run in runs) {
            var d = run.m.startDate
            while (d.isBefore(replayStart)) {
                step(run, d, emptyList(), backlog)
                d = d.plusDays(1)
            }
        }
    }

    fun advance(date: LocalDate, rows: List<HabitDay>): DayResult {
        val events = ArrayList<MilestoneEvent>(backlog)
        backlog.clear()
        for (run in runs) step(run, date, rows, events)
        return DayResult(events)
    }

    private fun step(run: Run, date: LocalDate, rows: List<HabitDay>, out: MutableList<MilestoneEvent>) {
        val m = run.m
        if (run.reachedOn != null || run.missed) return
        if (date.isBefore(m.startDate) || date.isAfter(m.dueDate)) return

        val day = health[date]
        when (m.measure) {
            MilestoneMeasure.WEIGHT -> day?.weightLb?.let { run.value = it }
            MilestoneMeasure.MANUAL -> entryOn[m.id]?.get(date)?.let { run.value = it }
            MilestoneMeasure.STEPS_TOTAL -> {
                run.total += (day?.steps ?: 0L).toDouble()
                run.value = m.startValue + run.total
            }
            MilestoneMeasure.WORKOUT_MINUTES_TOTAL -> {
                run.total += (day?.exerciseMinutes ?: 0L).toDouble()
                run.value = m.startValue + run.total
            }
            MilestoneMeasure.QUEST_COUNT -> {
                if (rows.any { it.habit.id == m.habitId && it.complete }) run.total += 1.0
                run.value = m.startValue + run.total
            }
            // No row means the quest wasn't due that day: the streak stands.
            MilestoneMeasure.QUEST_STREAK -> {
                val row = rows.firstOrNull { it.habit.id == m.habitId }
                if (row != null) run.value = row.streak.toDouble()
            }
        }
        run.history += date to run.value
        run.best = maxOf(run.best, m.fractionAt(run.value))

        fun pay(kind: MilestoneEventKind, percent: Int, xp: Long) {
            run.xp += xp
            out += MilestoneEvent(m.id, m.name, m.emoji, kind, percent, xp, date)
        }

        for (pct in Milestones.CHECKPOINTS) {
            if (run.best >= pct / 100.0 && run.paid.add(pct)) {
                pay(MilestoneEventKind.CHECKPOINT, pct, 0)
            }
        }
        if (run.best >= 1.0) {
            run.reachedOn = date
            pay(MilestoneEventKind.REACHED, 100, m.rewardXp)
        } else if (date == m.dueDate && date.isBefore(today)) {
            // The date has passed: pay for the distance covered and close it.
            run.missed = true
            pay(
                MilestoneEventKind.PARTIAL, floor(run.best * 100).toInt(),
                Milestones.partialXp(m, run.best),
            )
        }
    }

    fun statuses(): List<MilestoneStatus> = runs.map { run ->
        val m = run.m
        MilestoneStatus(
            milestone = m,
            state = when {
                run.reachedOn != null -> MilestoneState.REACHED
                run.missed -> MilestoneState.MISSED
                today.isBefore(m.startDate) -> MilestoneState.UPCOMING
                else -> MilestoneState.OPEN
            },
            value = run.value,
            best = run.best,
            checkpoints = run.paid.toSet(),
            reachedOn = run.reachedOn,
            xpEarned = run.xp,
            expected = m.expectedFractionOn(today),
            daysLeft = ChronoUnit.DAYS.between(today, m.dueDate).toInt().coerceAtLeast(0),
            history = run.history.toList(),
        )
    }
}
