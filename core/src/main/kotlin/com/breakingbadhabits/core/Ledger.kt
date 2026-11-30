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

/**
 * A decision about one habit on one day, other than doing it:
 *  - SKIP: not doing it today. Costs a little heat ([Ledger.HEAT_PER_SKIP], less than a miss),
 *    pauses the streak, earns nothing, and the day can't be perfect.
 *  - SNOOZE: push it to tomorrow. No miss today; tomorrow it's owed twice.
 */
enum class MarkKind { SKIP, SNOOZE }

data class DayMark(val habitId: Long, val date: LocalDate, val kind: MarkKind)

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
    /** For N-a-week (or N-a-month) quests: sessions done this period, including today's. */
    val weekDone: Int? = null,
    val weekTarget: Int? = null,
    /** "week" or "month": the period [weekDone] counts over. */
    val period: String = "week",
    /** Units owed today: the habit's target, doubled when yesterday's was snoozed onto it. */
    val owed: Int = habit.target,
    val skipped: Boolean = false,
    val snoozed: Boolean = false,
    /** Carrying a snoozed occurrence from yesterday. */
    val carried: Boolean = false,
    /**
     * Left undone on a finished day when its data source reported nothing: not held against
     * you (no heat, streak kept). Only under rules that excuse missing data.
     */
    val excused: Boolean = false,
) {
    val target: Int get() = owed
    val complete: Boolean get() = !skipped && !snoozed && progress >= owed
    /** True when Health Connect, not a tap, is what completed it. */
    val autoCompleted: Boolean get() = complete && auto >= owed && manual < owed
    /** Skip and snooze are offered for fixed-schedule quests only (N-a-week is already flexible). */
    val canSkip: Boolean get() = habit.schedule is Schedule.Daily || habit.schedule is Schedule.Weekly
    val canSnooze: Boolean get() = canSkip && !carried
}

data class DaySummary(
    val date: LocalDate,
    val habits: List<HabitDay>,
    val xp: Long,
    val perfect: Boolean,
    val heatAtStart: Int,
    val targets: List<TargetProgress> = emptyList(),
    /** A pause day: nothing was judged. */
    val paused: Boolean = false,
    /** A shield absorbed this day's misses. */
    val shieldUsed: Boolean = false,
    /** The day's redemption quest, when heat was high enough to offer one. */
    val redemption: Redemption? = null,
    /** Milestone checkpoints and payouts that landed on this day. Their XP is part of [xp]. */
    val milestoneEvents: List<MilestoneEvent> = emptyList(),
) {
    // A paused day and an excused quest are both "not judged", so neither counts toward purity.
    private val judged get() = if (paused) emptyList() else habits.filter { it.due && it.strict && !it.excused }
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
 *
 * How hard a miss lands, and the ways back from one, come from [PenaltyRules]. Pause days are
 * never judged under either style.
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
    /** Snoozes made today, owed tomorrow. */
    private val carryTomorrow: Map<Long, Int>,
    /** The penalty rules this replay ran under. */
    val rules: PenaltyRules,
    /** Shields banked right now. Always 0 under rules without shields. */
    val shields: Int,
    /** Perfect days counted toward the next shield. */
    val shieldProgress: Int,
    private val monthCounts: Map<Long, Int> = emptyMap(),
    /**
     * Heat today's still-open quests would add at midnight if left undone, after a banked
     * shield. Today's skips are already in [heat]: a skip is a decision, so it shows at once.
     */
    val pendingHeat: Int = 0,
    /** Where every milestone stands today. */
    val milestones: List<MilestoneStatus> = emptyList(),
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
        val sameMonth = date.withDayOfMonth(1) == today.withDayOfMonth(1)
        val carry = if (date == today.plusDays(1)) carryTomorrow else emptyMap()
        return habits
            .filter { !it.archived && !date.isBefore(it.createdOn) && (it.schedule.isDue(date) || (carry[it.id] ?: 0) > 0) }
            .filterNot { it.schedule is Schedule.UntilDone && it.id in finishedOnce }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .mapNotNull { h ->
                val perWeek = h.schedule as? Schedule.TimesPerWeek
                val perMonth = h.schedule as? Schedule.TimesPerMonth
                val doneThisWeek = if (perWeek != null && sameWeek) weekCounts[h.id] ?: 0 else 0
                val doneThisMonth = if (perMonth != null && sameMonth) monthCounts[h.id] ?: 0 else 0
                if (perWeek != null && doneThisWeek >= perWeek.times) return@mapNotNull null
                if (perMonth != null && doneThisMonth >= perMonth.times) return@mapNotNull null
                val carried = carry[h.id] ?: 0
                val occurrences = (if (h.schedule.isDue(date)) 1 else 0) + carried
                HabitDay(
                    h, due = true, manual = 0, auto = 0, progress = 0, streak = streaks[h.id] ?: 0, xp = 0,
                    strict = perWeek == null && perMonth == null && h.schedule !is Schedule.UntilDone,
                    weekDone = perWeek?.let { doneThisWeek } ?: perMonth?.let { doneThisMonth },
                    weekTarget = perWeek?.times ?: perMonth?.times,
                    period = if (perMonth != null) "month" else "week",
                    owed = h.target * maxOf(1, occurrences), carried = carried > 0,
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

    /**
     * Consecutive perfect days, counting today only once it is perfect. Pause days are stepped
     * over: they neither add to the run nor end it.
     */
    val cleanStreak: Int
        get() {
            var n = 0
            var d = if (days[today]?.perfect == true || days[today]?.paused == true) today else today.minusDays(1)
            while (true) {
                val day = days[d] ?: break
                if (day.perfect) n++ else if (!day.paused) break
                d = d.minusDays(1)
            }
            return n
        }

    fun statLevel(stat: Stat): Int = 1 + floor(sqrt((statPoints[stat] ?: 0).toDouble())).toInt()

    companion object {
        const val HEAT_PER_MISS = 8
        const val HEAT_PER_SKIP = 3
        const val HEAT_COOL_PERFECT = 25
        const val HEAT_COOL_ACTIVE = 5
        const val HEAT_MAX = 100
        const val LATE_XP_FACTOR = 0.5

        /**
         * Sessions an N-a-week quest needs in the week containing [date], prorated when it only
         * existed for part of that week (created mid-week, or tracking started mid-week).
         */
        internal fun weeklyQuota(times: Int, date: LocalDate, activeFrom: LocalDate, pausedDays: Int = 0): Int {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(6)
            val first = maxOf(monday, activeFrom)
            if (first.isAfter(sunday)) return 0
            // Pause days are days the quest could not be asked for, same as days before it existed.
            val available = ChronoUnit.DAYS.between(first, sunday) + 1 - pausedDays
            if (available <= 0) return 0
            return minOf(times, ceil(times * available / 7.0).toInt(), available.toInt())
        }

        /**
         * Sessions an N-a-month quest needs in the month containing [date], prorated the same
         * way as [weeklyQuota] when the quest only existed for part of it.
         */
        internal fun monthlyQuota(times: Int, date: LocalDate, activeFrom: LocalDate, pausedDays: Int = 0): Int {
            val first = maxOf(date.withDayOfMonth(1), activeFrom)
            val last = date.withDayOfMonth(date.lengthOfMonth())
            if (first.isAfter(last)) return 0
            val available = ChronoUnit.DAYS.between(first, last) + 1 - pausedDays
            if (available <= 0) return 0
            return minOf(times, ceil(times * available / date.lengthOfMonth().toDouble()).toInt(), available.toInt())
        }

        /**
         * The first day of the period [date] falls in, for a quest on [schedule]: the day itself
         * for a daily quest, the day after the previous due day for fixed weekdays, Monday for
         * N-a-week, the 1st for N-a-month. Never before [createdOn].
         */
        fun periodStartFor(schedule: Schedule, date: LocalDate, createdOn: LocalDate): LocalDate {
            val start = when (schedule) {
                Schedule.Daily -> date
                is Schedule.Weekly -> {
                    var d = date.minusDays(1)
                    var steps = 0
                    while (steps < 7 && !schedule.isDue(d)) { d = d.minusDays(1); steps++ }
                    d.plusDays(1)
                }
                is Schedule.TimesPerWeek -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                is Schedule.TimesPerMonth -> date.withDayOfMonth(1)
                Schedule.UntilDone -> createdOn
            }
            return maxOf(start, createdOn)
        }

        /**
         * Replay every day from [since] to [today].
         *
         * @param since the first day tracking counts — normally the install date — so the days
         *   before you had the app can't build heat.
         * @param rules the penalty style. Defaults to Classic, the original numbers; the app
         *   passes whichever the owner chose (Forgiving unless changed).
         * @param paused pause days, never judged under either style.
         */
        fun compute(
            habits: List<Habit>,
            checkins: List<Checkin>,
            health: Map<LocalDate, HealthDay>,
            since: LocalDate,
            today: LocalDate,
            marks: List<DayMark> = emptyList(),
            targets: List<Target> = emptyList(),
            rules: PenaltyRules = PenaltyRules.CLASSIC,
            paused: Set<LocalDate> = emptySet(),
            milestones: List<Milestone> = emptyList(),
            milestoneEntries: List<MilestoneEntry> = emptyList(),
        ): Ledger {
            val markOf = marks.associateBy { it.habitId to it.date }
            /** Snoozed occurrences owed today, and the ones being pushed to tomorrow. */
            var carryIn = HashMap<Long, Int>()
            var carryOut = HashMap<Long, Int>()
            val manual = HashMap<Pair<Long, LocalDate>, Int>()
            checkins.forEach { manual[it.habitId to it.date] = (manual[it.habitId to it.date] ?: 0) + it.count }

            val streaks = HashMap<Long, Int>()
            val finishedOnce = HashSet<Long>()
            val weekCount = HashMap<Long, Int>()
            /** N-a-week quests whose data source reported on at least one day this week. */
            val weekReported = HashSet<Long>()
            val monthCount = HashMap<Long, Int>()
            val monthReported = HashSet<Long>()
            var pendingHeat = 0
            var shields = 0
            var shieldProgress = 0
            /** Fixed-day quests with grace: the missed due day still open for a make-up. */
            val pendingLate = HashMap<Long, LocalDate>()
            val stats = Stat.entries.associateWith { 0 }.toMutableMap()
            val days = LinkedHashMap<LocalDate, DaySummary>()
            var heat = 0
            var totalXp = 0L

            // A check-in from before tracking started (backfilling last week) still counts.
            val start = (checkins.map { it.date } + since).min().let { minOf(it, today) }
            val ordered = habits.sortedWith(compareBy({ it.sortOrder }, { it.id }))
            val milestoneTracker = MilestoneTracker(milestones, milestoneEntries, health, start, today)
            var date = start
            while (!date.isAfter(today)) {
                val heatLevel = HeatLevel.of(heat)
                val healthDay = health[date]
                val dayOver = date.isBefore(today)
                val rows = ArrayList<HabitDay>()
                var settledMisses = 0
                var skips = 0
                val pausedDay = date in paused
                /** Streaks broken today (habit to its value before), in case the day is forgiven. */
                val breaks = ArrayList<Pair<Long, Int>>()
                /** Make-up windows opened today, likewise. */
                val lateOpened = ArrayList<Long>()

                if (date.dayOfWeek == DayOfWeek.MONDAY) {
                    weekCount.clear()
                    weekReported.clear()
                }
                if (date.dayOfMonth == 1) {
                    monthCount.clear()
                    monthReported.clear()
                }

                for (habit in ordered) {
                    if (date.isBefore(habit.createdOn)) continue
                    val schedule = habit.schedule
                    val tapped = (manual[habit.id to date] ?: 0).coerceAtLeast(0)
                    val periodStart = periodStartFor(schedule, date, habit.createdOn)
                    val auto = if (habit.archived) 0 else habit.autoRule.progress(healthDay, habit.target, periodStart)
                    val progress = maxOf(tapped, auto).coerceAtMost(habit.target)
                    val complete = progress >= habit.target
                    val streakBefore = streaks[habit.id] ?: 0
                    val source = habit.autoRule.source
                    val arrived = source.arrived(healthDay)
                    if (arrived) {
                        weekReported += habit.id
                        monthReported += habit.id
                    }
                    // An auto quest can't be failed on a day its source never spoke.
                    val excusable = rules.excuseMissingData && source != AutoSource.NONE && !arrived

                    fun xpFor(factor: Double = 1.0): Long {
                        val base = progress * Leveling.XP_PER_UNIT + if (complete) Leveling.XP_HABIT_COMPLETE else 0
                        return (base * Leveling.streakMultiplier(streakBefore) * factor).roundToLong()
                    }

                    fun record(row: HabitDay) {
                        rows += row
                        stats[habit.stat] = stats.getValue(habit.stat) + row.progress
                    }

                    when (schedule) {
                        is Schedule.TimesPerMonth -> {
                            val before = monthCount[habit.id] ?: 0
                            val open = !habit.archived && before < schedule.times
                            val after = if (complete) before + 1 else before
                            monthCount[habit.id] = after
                            if (complete) streaks[habit.id] = streakBefore + 1
                            if (open || progress > 0) {
                                record(HabitDay(habit, open, tapped, auto, progress, streaks[habit.id] ?: 0, xpFor(),
                                    strict = false, weekDone = after, weekTarget = schedule.times, period = "month"))
                            }
                            // Last night of the month: judge it.
                            if (dayOver && date.dayOfMonth == date.lengthOfMonth() && !habit.archived) {
                                val activeFrom = maxOf(habit.createdOn, start)
                                val pausedInMonth = (0L until date.lengthOfMonth().toLong()).map { date.minusDays(it) }
                                    .count { it in paused && !it.isBefore(activeFrom) }
                                val quota = monthlyQuota(schedule.times, date, activeFrom, pausedInMonth)
                                val short = (quota - after).coerceAtLeast(0)
                                val silentMonth = rules.excuseMissingData && source != AutoSource.NONE &&
                                    habit.id !in monthReported
                                if (short > 0 && !silentMonth) {
                                    settledMisses += short
                                    breaks += habit.id to (streaks[habit.id] ?: 0)
                                    streaks[habit.id] = 0
                                }
                            }
                        }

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
                                val activeFrom = maxOf(habit.createdOn, start)
                                val pausedInWeek = (0L..6L).map { date.minusDays(it) }
                                    .count { it in paused && !it.isBefore(activeFrom) }
                                val quota = weeklyQuota(schedule.times, date, activeFrom, pausedInWeek)
                                val short = (quota - after).coerceAtLeast(0)
                                // The source was silent all week: the shortfall can't be judged.
                                val silentWeek = rules.excuseMissingData && source != AutoSource.NONE &&
                                    habit.id !in weekReported
                                if (short > 0 && !silentWeek) {
                                    settledMisses += short
                                    breaks += habit.id to (streaks[habit.id] ?: 0)
                                    streaks[habit.id] = 0
                                }
                            }
                        }

                        is Schedule.Weekly, Schedule.Daily -> {
                            val grace = (schedule as? Schedule.Weekly)?.graceDays ?: 0
                            val carry = carryIn[habit.id] ?: 0
                            val occurrences = if (habit.archived) 0 else (if (schedule.isDue(date)) 1 else 0) + carry
                            val pending = pendingLate[habit.id]
                            when {
                                occurrences > 0 -> {
                                    // A new due day closes any older make-up window.
                                    if (pending != null) {
                                        settledMisses++
                                        breaks += habit.id to streakBefore
                                        streaks[habit.id] = 0
                                        pendingLate.remove(habit.id)
                                    }
                                    when (markOf[habit.id to date]?.kind) {
                                        MarkKind.SKIP -> {
                                            skips += occurrences
                                            record(HabitDay(habit, true, tapped, auto, 0, streakBefore, 0,
                                                strict = false, skipped = true, carried = carry > 0,
                                                owed = habit.target * occurrences))
                                        }
                                        MarkKind.SNOOZE -> {
                                            // Only one occurrence can ride over; anything beyond it is
                                            // a miss (the UI doesn't offer snoozing a carried quest).
                                            carryOut[habit.id] = 1
                                            if (occurrences > 1) settledMisses += occurrences - 1
                                            record(HabitDay(habit, true, tapped, auto, 0, streakBefore, 0,
                                                strict = false, snoozed = true, carried = carry > 0,
                                                owed = habit.target * occurrences))
                                        }
                                        null -> {
                                            val owed = habit.target * occurrences
                                            val got = maxOf(tapped, auto).coerceAtMost(owed)
                                            val done = got >= owed
                                            val base = got * Leveling.XP_PER_UNIT +
                                                (got / habit.target) * Leveling.XP_HABIT_COMPLETE
                                            val xp = (base * Leveling.streakMultiplier(streakBefore)).roundToLong()
                                            val excused = excusable && dayOver && !done
                                            val streakAfter = when {
                                                done -> streakBefore + 1
                                                !dayOver -> streakBefore
                                                excused -> streakBefore // paused, not broken
                                                grace > 0 -> streakBefore // judged when grace runs out
                                                else -> 0
                                            }
                                            if (streakAfter == 0 && streakBefore > 0) breaks += habit.id to streakBefore
                                            streaks[habit.id] = streakAfter
                                            record(HabitDay(habit, true, tapped, auto, got, streakAfter, xp,
                                                owed = owed, carried = carry > 0, excused = excused))
                                            if (dayOver && !done && !excused) {
                                                val missed = occurrences - got / habit.target
                                                if (grace > 0) {
                                                    pendingLate[habit.id] = date
                                                    lateOpened += habit.id
                                                    settledMisses += missed - 1
                                                } else {
                                                    settledMisses += missed
                                                }
                                            }
                                        }
                                    }
                                }
                                pending != null && !habit.archived -> {
                                    if (markOf[habit.id to date]?.kind == MarkKind.SKIP) {
                                        // Skipping a make-up settles it at skip price instead of a miss.
                                        skips++
                                        pendingLate.remove(habit.id)
                                        record(HabitDay(habit, true, tapped, auto, 0, streakBefore, 0,
                                            strict = false, lateFor = pending, skipped = true))
                                    } else {
                                        if (complete) {
                                            streaks[habit.id] = streakBefore + 1
                                            pendingLate.remove(habit.id)
                                        }
                                        record(HabitDay(habit, true, tapped, auto, progress, streaks[habit.id] ?: 0,
                                            xpFor(LATE_XP_FACTOR), strict = false, lateFor = pending))
                                        val windowOver = !date.isBefore(pending.plusDays(grace.toLong()))
                                        if (dayOver && !complete && windowOver) {
                                            settledMisses++
                                            breaks += habit.id to streakBefore
                                            streaks[habit.id] = 0
                                            pendingLate.remove(habit.id)
                                        }
                                    }
                                }
                                progress > 0 -> record(HabitDay(habit, false, tapped, auto, progress, streakBefore, xpFor()))
                            }
                        }

                        Schedule.UntilDone -> {
                            val open = !habit.archived && habit.id !in finishedOnce
                            if (!open && progress == 0) continue
                            if (open && progress == 0 && markOf[habit.id to date] != null) {
                                record(HabitDay(habit, true, tapped, auto, 0, streakBefore, 0, strict = false,
                                    snoozed = true))
                                continue
                            }
                            if (complete) {
                                finishedOnce += habit.id
                                streaks[habit.id] = streakBefore + 1
                            }
                            record(HabitDay(habit, open, tapped, auto, progress, streaks[habit.id] ?: 0, xpFor(),
                                strict = false))
                        }

                    }
                }

                // A pause day is not judged: whatever went undone is dropped, not carried.
                if (pausedDay) {
                    settledMisses = 0
                    skips = 0
                    lateOpened.forEach { pendingLate.remove(it) }
                }

                val judged = rows.filter { it.due && it.strict }
                val perfect = !pausedDay && judged.isNotEmpty() && judged.all { it.complete } && rows.none { it.skipped }
                // Targets are bonus only: XP when hit, nothing at all when missed. Days before
                // tracking started don't count.
                val targetRows = if (date.isBefore(since)) emptyList() else Targets.evaluate(targets, healthDay, dayOver)
                var dayXp = rows.sumOf { it.xp } + targetRows.sumOf { it.xp } +
                    if (perfect) Leveling.XP_PERFECT_DAY.toLong() else 0L
                dayXp = (dayXp * rules.xpMultiplier(heatLevel)).roundToLong()
                totalXp += dayXp
                // Milestone payouts are added after the heat tax: a long-earned reward isn't docked.
                val milestoneDay = milestoneTracker.advance(date, rows)
                totalXp += milestoneDay.xp

                // Running hot? The day offers a way to burn some off: finish a handful of quests.
                val heatAtStart = heat
                val open = rows.count { it.due && !it.skipped && !it.snoozed }
                val redemption = if (rules.redemption && !pausedDay && heatAtStart >= rules.redemptionFromHeat && open > 0) {
                    Redemption(minOf(rules.redemptionQuests, open), rows.count { it.due && it.complete }, rules.redemptionCool)
                } else null

                // Heat only moves when a day is over, and never on a pause day.
                var shieldUsed = false
                if (dayOver && !pausedDay) {
                    var missHeat = settledMisses * HEAT_PER_MISS
                    // A banked shield takes the whole day's misses. Skips were a choice; they still cost.
                    if (rules.shields && settledMisses > 0 && shields > 0) {
                        shields--
                        shieldUsed = true
                        missHeat = 0
                    }
                    heat += missHeat + skips * HEAT_PER_SKIP
                    heat -= when {
                        perfect -> HEAT_COOL_PERFECT
                        rows.any { it.progress > 0 } -> HEAT_COOL_ACTIVE
                        else -> 0
                    }
                    if (redemption?.met == true) heat -= redemption.coolsBy
                    heat -= rules.dailyDecay
                    heat = heat.coerceIn(0, HEAT_MAX)

                    // Shields are earned by perfect days, never bought. At the cap, nothing accrues.
                    if (rules.shields && perfect && shields < rules.maxShields) {
                        shieldProgress++
                        if (shieldProgress >= rules.perfectDaysPerShield) {
                            shields++
                            shieldProgress = 0
                        }
                    }
                }
                // Today isn't over, but a skip is a decision already made: its heat shows now. What
                // the still-open quests would add at midnight is reported, not applied.
                if (!dayOver && !pausedDay) {
                    heat = (heat + skips * HEAT_PER_SKIP).coerceIn(0, HEAT_MAX)
                    val stillOpen = rows.count {
                        it.due && it.strict && !it.complete && !it.skipped && !it.snoozed && it.lateFor == null &&
                            ((it.habit.schedule as? Schedule.Weekly)?.graceDays ?: 0) == 0
                    }
                    pendingHeat = if (stillOpen > 0 && rules.shields && shields > 0) 0 else stillOpen * HEAT_PER_MISS
                }

                // Reaching a milestone wipes heat clean, there and then (paused or not), after every
                // other change to the day's heat — today's skips included.
                if (milestoneDay.wipeHeat) heat = 0

                // A forgiven day (paused or shielded) gives back the streaks it would have broken.
                if ((pausedDay || shieldUsed) && breaks.isNotEmpty()) {
                    breaks.forEach { (id, before) ->
                        // A completion later the same day may already have rebuilt it; keep the larger.
                        streaks[id] = maxOf(streaks[id] ?: 0, before)
                        rows.indices.filter { rows[it].habit.id == id }
                            .forEach { rows[it] = rows[it].copy(streak = maxOf(rows[it].streak, before)) }
                    }
                }

                days[date] = DaySummary(date, rows, dayXp + milestoneDay.xp, perfect, heatAtStart, targetRows,
                    paused = pausedDay, shieldUsed = shieldUsed, redemption = redemption,
                    milestoneEvents = milestoneDay.events)
                carryIn = carryOut
                carryOut = HashMap()
                date = date.plusDays(1)
            }

            return Ledger(today, days, totalXp, heat, streaks, stats, weekCount, finishedOnce, carryIn,
                rules, shields, shieldProgress, monthCount, pendingHeat, milestoneTracker.statuses())
        }
    }
}
