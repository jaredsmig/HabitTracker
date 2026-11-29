package com.breakingbadhabits.core

import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** What you tapped for one habit on one day. Auto progress is never stored here — see [AutoRule]. */
data class Checkin(val habitId: Long, val date: LocalDate, val count: Int)

/** One habit on one day, as the Today screen shows it. */
data class HabitDay(
    val habit: Habit,
    val due: Boolean,
    /** What you tapped. */
    val manual: Int,
    /** What Health Connect earned, before capping. */
    val auto: Int,
    /** What counts: the larger of the two, capped at the target. */
    val progress: Int,
    val streak: Int,
    val xp: Long,
) {
    val target: Int get() = habit.target
    val complete: Boolean get() = progress >= habit.target
    /** True when Health Connect, not a tap, is what completed it. */
    val autoCompleted: Boolean get() = complete && auto >= habit.target && manual < habit.target
}

data class DaySummary(
    val date: LocalDate,
    val habits: List<HabitDay>,
    val xp: Long,
    val perfect: Boolean,
    val heatAtStart: Int,
) {
    val dueUnits: Int get() = habits.filter { it.due }.sumOf { it.target }
    val doneUnits: Int get() = habits.filter { it.due }.sumOf { it.progress }
}

/**
 * Everything the game knows, recomputed from history: nothing is stored but what you tapped and
 * what Health Connect reported. Change or delete a check-in and every number re-derives — the
 * same "the log is the truth" rule InfinityBottle uses for its bottle.
 */
class Ledger private constructor(
    val today: LocalDate,
    val days: Map<LocalDate, DaySummary>,
    val totalXp: Long,
    val heat: Int,
    val streaks: Map<Long, Int>,
    val statPoints: Map<Stat, Int>,
) {
    val level: Leveling.Progress = Leveling.progressFor(totalXp)
    val rank: Rank get() = Rank.forLevel(level.level)
    val heatLevel: HeatLevel get() = HeatLevel.of(heat)

    /** Cash stacked — XP in dollars, because a level bar is less fun than a pile of money. */
    val cash: Long get() = totalXp * 100

    fun day(date: LocalDate): DaySummary? = days[date]

    /**
     * The habits to show for [date]. Past days and today come from the replay; a future day
     * (the week strip shows the whole week) lists what will be due, with nothing done yet.
     */
    fun habitsOn(date: LocalDate, habits: List<Habit>): List<HabitDay> =
        days[date]?.habits ?: habits
            .filter { !it.archived && !date.isBefore(it.createdOn) && it.schedule.isDue(date) }
            .filterNot { it.schedule is Schedule.UntilDone && days.values.any { d -> d.habits.any { h -> h.habit.id == it.id && h.complete } } }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { HabitDay(it, due = true, manual = 0, auto = 0, progress = 0, streak = streaks[it.id] ?: 0, xp = 0) }

    /**
     * Purity: share of due units done over the last 7 finished days (today excluded, so the
     * number doesn't crater every morning). Null until there is a finished day to judge.
     */
    val purity: Double?
        get() {
            val closed = (1L..7L).mapNotNull { days[today.minusDays(it)] }.filter { it.dueUnits > 0 }
            val due = closed.sumOf { it.dueUnits }
            if (due == 0) return null
            return closed.sumOf { it.doneUnits } * 100.0 / due
        }

    /** Consecutive perfect days, counting today only once it is perfect. */
    val cleanStreak: Int
        get() {
            var n = 0
            var d = if (days[today]?.perfect == true) today else today.minusDays(1)
            while (days[d]?.perfect == true) { n++; d = d.minusDays(1) }
            return n
        }

    fun statLevel(stat: Stat): Int = 1 + floor(sqrt((statPoints[stat] ?: 0).toDouble())).toInt()

    companion object {
        const val HEAT_PER_MISS = 8
        const val HEAT_COOL_PERFECT = 25
        const val HEAT_COOL_ACTIVE = 5
        const val HEAT_MAX = 100

        /**
         * Replay every day from [since] to [today].
         *
         * @param since the first day tracking counts — normally the install date — so the days
         *   before you had the app can't build heat.
         */
        fun compute(
            habits: List<Habit>,
            checkins: List<Checkin>,
            health: Map<LocalDate, HealthDay>,
            since: LocalDate,
            today: LocalDate,
        ): Ledger {
            val manual = HashMap<Pair<Long, LocalDate>, Int>()
            checkins.forEach { manual[it.habitId to it.date] = (manual[it.habitId to it.date] ?: 0) + it.count }

            val streaks = HashMap<Long, Int>()
            val finishedOnce = HashSet<Long>()
            val stats = Stat.entries.associateWith { 0 }.toMutableMap()
            val days = LinkedHashMap<LocalDate, DaySummary>()
            var heat = 0
            var totalXp = 0L

            // A check-in from before tracking started (backfilling last week) still counts.
            val start = (checkins.map { it.date } + since).min().let { minOf(it, today) }
            var date = start
            while (!date.isAfter(today)) {
                val heatLevel = HeatLevel.of(heat)
                val healthDay = health[date]
                val rows = ArrayList<HabitDay>()

                for (habit in habits.sortedWith(compareBy({ it.sortOrder }, { it.id }))) {
                    if (date.isBefore(habit.createdOn)) continue
                    val due = !habit.archived && habit.schedule.isDue(date) &&
                        !(habit.schedule is Schedule.UntilDone && habit.id in finishedOnce)
                    val tapped = (manual[habit.id to date] ?: 0).coerceAtLeast(0)
                    val auto = if (habit.archived) 0 else habit.autoRule.progress(healthDay, habit.target)
                    val progress = maxOf(tapped, auto).coerceAtMost(habit.target)
                    // Not due and nothing done: nothing to show for this habit today.
                    if (!due && progress == 0) continue

                    val streakBefore = streaks[habit.id] ?: 0
                    val complete = progress >= habit.target
                    val xp = progress * Leveling.XP_PER_UNIT + if (complete) Leveling.XP_HABIT_COMPLETE else 0
                    val earned = (xp * Leveling.streakMultiplier(streakBefore)).roundToLong()

                    val streakAfter = when {
                        !due -> streakBefore
                        complete -> streakBefore + 1
                        date == today -> streakBefore // the day isn't over yet
                        else -> 0
                    }
                    streaks[habit.id] = streakAfter
                    if (complete && habit.schedule is Schedule.UntilDone) finishedOnce += habit.id
                    stats[habit.stat] = stats.getValue(habit.stat) + progress

                    rows += HabitDay(habit, due, tapped, auto, progress, streakAfter, earned)
                }

                val due = rows.filter { it.due }
                val perfect = due.isNotEmpty() && due.all { it.complete }
                var dayXp = rows.sumOf { it.xp } + if (perfect) Leveling.XP_PERFECT_DAY.toLong() else 0L
                dayXp = (dayXp * heatLevel.xpMultiplier).roundToLong()
                totalXp += dayXp
                days[date] = DaySummary(date, rows, dayXp, perfect, heat)

                // Heat only moves when a day is over. One-offs never build it.
                if (date.isBefore(today)) {
                    val misses = due.count { !it.complete && it.habit.schedule !is Schedule.UntilDone }
                    heat += misses * HEAT_PER_MISS
                    heat -= when {
                        perfect -> HEAT_COOL_PERFECT
                        rows.any { it.progress > 0 } -> HEAT_COOL_ACTIVE
                        else -> 0
                    }
                    heat = heat.coerceIn(0, HEAT_MAX)
                }
                date = date.plusDays(1)
            }

            return Ledger(today, days, totalXp, heat, streaks, stats)
        }
    }
}
