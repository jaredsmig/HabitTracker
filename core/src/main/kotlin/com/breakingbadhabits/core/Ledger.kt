package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** What you tapped for one habit on one day. Auto progress is never stored here — see [AutoRule]. */
data class Checkin(val habitId: Long, val date: LocalDate, val count: Int)

/** One habit on one day, as the Today screen shows it. */
data class HabitDay(
    val habit: Habit,
    /** Shown as something to do today. */
    val due: Boolean,
    /** What you tapped. */
    val manual: Int,
    /** What Health Connect earned, before capping. */
    val auto: Int,
    /** What counts: the larger of the two, capped at the target. */
    val progress: Int,
    val streak: Int,
    val xp: Long,
    /**
     * Whether leaving it undone today spoils a perfect day. False for flexible quests (N a
     * week), one-offs, and make-ups of a missed day.
     */
    val strict: Boolean = true,
    /** Set when this row is a make-up for a missed due day (grace period): which day. */
    val lateFor: LocalDate? = null,
    /** For N-a-week quests: sessions done this week, including today's if complete. */
    val weekDone: Int? = null,
    val weekTarget: Int? = null,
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
    private val judged get() = habits.filter { it.due && it.strict }
    val dueUnits: Int get() = judged.sumOf { it.target }
    val doneUnits: Int get() = judged.sumOf { it.progress }
}

/**
 * Everything the game knows, recomputed from history: nothing is stored but what you tapped and
 * what Health Connect reported. Change or delete a check-in and every number re-derives — the
 * same "the log is the truth" rule InfinityBottle uses for its bottle.
 *
 * When a miss is judged depends on the schedule:
 *  - daily / fixed weekdays: at the end of the day
 *  - fixed weekdays with grace: when the grace period runs out (a make-up earns half XP)
 *  - N a week: at the end of Sunday, by however many sessions the week fell short
 *  - until done: never
 */
class Ledger private constructor(
    val today: LocalDate,
    val days: Map<LocalDate, DaySummary>,
    val totalXp: Long,
    val heat: Int,
    val streaks: Map<Long, Int>,
    val statPoints: Map<Stat, Int>,
    private val weekCounts: Map<Long, Int>,
    private val finishedOnce: Set<Long>,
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
    fun habitsOn(date: LocalDate, habits: List<Habit>): List<HabitDay> {
        days[date]?.let { return it.habits }
        val sameWeek = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) ==
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return habits
            .filter { !it.archived && !date.isBefore(it.createdOn) && it.schedule.isDue(date) }
            .filterNot { it.schedule is Schedule.UntilDone && it.id in finishedOnce }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .mapNotNull { h ->
                val perWeek = h.schedule as? Schedule.TimesPerWeek
                val doneThisWeek = if (perWeek != null && sameWeek) weekCounts[h.id] ?: 0 else 0
                if (perWeek != null && doneThisWeek >= perWeek.times) return@mapNotNull null
                HabitDay(
                    h, due = true, manual = 0, auto = 0, progress = 0, streak = streaks[h.id] ?: 0, xp = 0,
                    strict = perWeek == null && h.schedule !is Schedule.UntilDone,
                    weekDone = perWeek?.let { doneThisWeek }, weekTarget = perWeek?.times,
                )
            }
    }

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
        const val LATE_XP_FACTOR = 0.5

        /**
         * Sessions an N-a-week quest needs in the week containing [date], prorated when it only
         * existed for part of that week (created mid-week, or tracking started mid-week).
         */
        internal fun weeklyQuota(times: Int, date: LocalDate, activeFrom: LocalDate): Int {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(6)
            val first = maxOf(monday, activeFrom)
            if (first.isAfter(sunday)) return 0
            val available = ChronoUnit.DAYS.between(first, sunday) + 1
            return minOf(times, ceil(times * available / 7.0).toInt(), available.toInt())
        }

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
            val weekCount = HashMap<Long, Int>()
            /** Fixed-day quests with grace: the missed due day still open for a make-up. */
            val pendingLate = HashMap<Long, LocalDate>()
            val stats = Stat.entries.associateWith { 0 }.toMutableMap()
            val days = LinkedHashMap<LocalDate, DaySummary>()
            var heat = 0
            var totalXp = 0L

            // A check-in from before tracking started (backfilling last week) still counts.
            val start = (checkins.map { it.date } + since).min().let { minOf(it, today) }
            val ordered = habits.sortedWith(compareBy({ it.sortOrder }, { it.id }))
            var date = start
            while (!date.isAfter(today)) {
                val heatLevel = HeatLevel.of(heat)
                val healthDay = health[date]
                val dayOver = date.isBefore(today)
                val rows = ArrayList<HabitDay>()
                var settledMisses = 0

                if (date.dayOfWeek == DayOfWeek.MONDAY) weekCount.clear()

                for (habit in ordered) {
                    if (date.isBefore(habit.createdOn)) continue
                    val schedule = habit.schedule
                    val tapped = (manual[habit.id to date] ?: 0).coerceAtLeast(0)
                    val auto = if (habit.archived) 0 else habit.autoRule.progress(healthDay, habit.target)
                    val progress = maxOf(tapped, auto).coerceAtMost(habit.target)
                    val complete = progress >= habit.target
                    val streakBefore = streaks[habit.id] ?: 0

                    fun xpFor(factor: Double = 1.0): Long {
                        val base = progress * Leveling.XP_PER_UNIT + if (complete) Leveling.XP_HABIT_COMPLETE else 0
                        return (base * Leveling.streakMultiplier(streakBefore) * factor).roundToLong()
                    }

                    fun record(row: HabitDay) {
                        rows += row
                        stats[habit.stat] = stats.getValue(habit.stat) + row.progress
                    }

                    when (schedule) {
                        is Schedule.TimesPerWeek -> {
                            val before = weekCount[habit.id] ?: 0
                            val open = !habit.archived && before < schedule.times
                            val after = if (complete) before + 1 else before
                            weekCount[habit.id] = after
                            if (complete) streaks[habit.id] = streakBefore + 1
                            if (open || progress > 0) {
                                record(HabitDay(habit, open, tapped, auto, progress, streaks[habit.id] ?: 0, xpFor(),
                                    strict = false, weekDone = after, weekTarget = schedule.times))
                            }
                            // Sunday night: judge the week.
                            if (dayOver && date.dayOfWeek == DayOfWeek.SUNDAY && !habit.archived) {
                                val quota = weeklyQuota(schedule.times, date, maxOf(habit.createdOn, start))
                                val short = (quota - after).coerceAtLeast(0)
                                if (short > 0) {
                                    settledMisses += short
                                    streaks[habit.id] = 0
                                }
                            }
                        }

                        is Schedule.Weekly -> {
                            val dueToday = !habit.archived && schedule.isDue(date)
                            val pending = pendingLate[habit.id]
                            when {
                                dueToday -> {
                                    // A new due day closes any older make-up window.
                                    if (pending != null) {
                                        settledMisses++
                                        streaks[habit.id] = 0
                                        pendingLate.remove(habit.id)
                                    }
                                    val s = streaks[habit.id] ?: 0
                                    val streakAfter = when {
                                        complete -> s + 1
                                        !dayOver -> s
                                        schedule.graceDays > 0 -> s // judged when grace runs out
                                        else -> 0
                                    }
                                    streaks[habit.id] = streakAfter
                                    record(HabitDay(habit, true, tapped, auto, progress, streakAfter, xpFor()))
                                    if (dayOver && !complete) {
                                        if (schedule.graceDays > 0) pendingLate[habit.id] = date else settledMisses++
                                    }
                                }
                                pending != null && !habit.archived -> {
                                    if (complete) {
                                        streaks[habit.id] = streakBefore + 1
                                        pendingLate.remove(habit.id)
                                    }
                                    record(HabitDay(habit, true, tapped, auto, progress, streaks[habit.id] ?: 0,
                                        xpFor(LATE_XP_FACTOR), strict = false, lateFor = pending))
                                    val windowOver = !date.isBefore(pending.plusDays(schedule.graceDays.toLong()))
                                    if (dayOver && !complete && windowOver) {
                                        settledMisses++
                                        streaks[habit.id] = 0
                                        pendingLate.remove(habit.id)
                                    }
                                }
                                progress > 0 -> record(HabitDay(habit, false, tapped, auto, progress, streakBefore, xpFor()))
                            }
                        }

                        Schedule.UntilDone -> {
                            val open = !habit.archived && habit.id !in finishedOnce
                            if (!open && progress == 0) continue
                            if (complete) {
                                finishedOnce += habit.id
                                streaks[habit.id] = streakBefore + 1
                            }
                            record(HabitDay(habit, open, tapped, auto, progress, streaks[habit.id] ?: 0, xpFor(),
                                strict = false))
                        }

                        Schedule.Daily -> {
                            val due = !habit.archived
                            if (!due && progress == 0) continue
                            val streakAfter = when {
                                !due -> streakBefore
                                complete -> streakBefore + 1
                                !dayOver -> streakBefore // the day isn't over yet
                                else -> 0
                            }
                            streaks[habit.id] = streakAfter
                            record(HabitDay(habit, due, tapped, auto, progress, streakAfter, xpFor()))
                            if (due && dayOver && !complete) settledMisses++
                        }
                    }
                }

                val judged = rows.filter { it.due && it.strict }
                val perfect = judged.isNotEmpty() && judged.all { it.complete }
                var dayXp = rows.sumOf { it.xp } + if (perfect) Leveling.XP_PERFECT_DAY.toLong() else 0L
                dayXp = (dayXp * heatLevel.xpMultiplier).roundToLong()
                totalXp += dayXp
                days[date] = DaySummary(date, rows, dayXp, perfect, heat)

                // Heat only moves when a day is over.
                if (dayOver) {
                    heat += settledMisses * HEAT_PER_MISS
                    heat -= when {
                        perfect -> HEAT_COOL_PERFECT
                        rows.any { it.progress > 0 } -> HEAT_COOL_ACTIVE
                        else -> 0
                    }
                    heat = heat.coerceIn(0, HEAT_MAX)
                }
                date = date.plusDays(1)
            }

            return Ledger(today, days, totalXp, heat, streaks, stats, weekCount, finishedOnce)
        }
    }
}
