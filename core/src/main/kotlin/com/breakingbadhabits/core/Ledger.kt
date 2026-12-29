package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** What you tapped for one habit on one day. Auto progress is never stored here — see [AutoRule]. */
data class Checkin(val habitId: Long, val date: LocalDate, val count: Int)

/**
 * A decision about one habit on one day, other than doing it:
 *  - SKIP: not doing it today. The day's first [Ledger.CHEAP_SKIPS_PER_DAY] cost a third of what a
 *    miss would ([Ledger.SKIPS_PER_MISS]); any more cost a full miss ([Ledger.missThirds]). Earns
 *    nothing, and the day can't be perfect. A quest's first skip of the week holds its streak; a
 *    second that week, or one straight after a skipped occurrence, resets it
 *    ([Ledger.FREE_SKIPS_PER_WEEK]).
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
     * week, unless today is its last chance before a session is lost: see [mustToday]),
     * one-offs, and make-ups of a missed day.
     */
    val strict: Boolean = true,
    /** Set when this row is a sliding quest still open from an earlier due day: which day. */
    val lateFor: LocalDate? = null,
    /** For N-a-week (or N-a-month) quests: sessions done this period, including today's. */
    val weekDone: Int? = null,
    val weekTarget: Int? = null,
    /** "week" or "month": the period [weekDone] counts over. */
    val period: String = "week",
    /** Units owed today: the habit's target, doubled when yesterday's was snoozed onto it. */
    val owed: Int = habit.target,
    val skipped: Boolean = false,
    /** With [skipped]: the week's second skip, or back to back with the last, so the streak reset. */
    val skipBrokeStreak: Boolean = false,
    val snoozed: Boolean = false,
    /** Carrying a snoozed occurrence from yesterday. */
    val carried: Boolean = false,
    /**
     * Left undone on a finished day when its data source reported nothing: not held against
     * you (no heat, streak kept). Only under rules that excuse missing data.
     */
    val excused: Boolean = false,
    /**
     * A calorie limit missed on a fully logged day: judged, but no heat. Logging everything and
     * going over must still beat not logging. Its streak breaks and it earns nothing.
     */
    val honestMiss: Boolean = false,
    /** With [honestMiss]: how many kcal over the limit the day went. */
    val overByKcal: Int? = null,
    /**
     * N a week / N a month: more days left in the period than sessions still needed, so today
     * can be let go at no cost.
     */
    val periodSlack: Boolean = false,
    /**
     * N a week: sessions lost so far this week, including any tonight would lose if the day ended
     * now. A session is lost the night the days left in the week can't fit what is still owed.
     */
    val weekLost: Int = 0,
    /**
     * N a week, on the week's last open day (Sunday, unless it's paused): the sessions still owed
     * that tonight settles. Skip covers all of them, each as its own skip. 0 on any other day.
     */
    val lastDayOwed: Int = 0,
    /** A one-off with a due date still ahead of this day (or none at all): it may be snoozed. */
    val dueAhead: Boolean = false,
    /**
     * A can-slide quest still undone the day before its next one is due: left like this, it is
     * one miss tomorrow. So it can be done or skipped, but not snoozed. False when tomorrow is
     * a pause day, which drops the miss.
     */
    val lastDay: Boolean = false,
    /**
     * The quest that covered this one today ([Habit.coveredBy]): not needed, not owed, no XP, no
     * heat, streak kept. Shown under "not needed". Null when not covered.
     */
    val coveredBy: Habit? = null,
) {
    val target: Int get() = owed
    val complete: Boolean get() = !skipped && !snoozed && progress >= owed
    /**
     * On the list but not owed this day: an N-a-week or N-a-month quest already done for its
     * period (an automatic one keeps reading as done), or work on a day it isn't due. Today shows
     * it last, and it isn't in the day's count or %.
     */
    val notOwed: Boolean get() = !due && progress > 0
    /**
     * Ticked today without anything done today: not owed, and no tap of yours that day (a weekly
     * reconcile already done earlier in the week keeps reading as done). Today files these
     * under "not needed" rather than "done". Read from the replay; nothing is stored.
     */
    val notNeeded: Boolean get() = (notOwed && manual == 0) || coveredBy != null
    /** True when Health Connect, not a tap, is what completed it. */
    val autoCompleted: Boolean get() = complete && auto >= owed && manual < owed
    /**
     * Skip is offered for fixed-schedule quests, and for an N-a-week quest on the week's last day
     * while sessions are still owed ([lastDayOwed]). Otherwise N a week is already flexible.
     */
    val canSkip: Boolean get() = habit.schedule is Schedule.Daily || habit.schedule is Schedule.Weekly ||
        (habit.schedule is Schedule.TimesPerWeek && (lastDayOwed > 0 || skipped))

    /**
     * Occurrences a skip of this row covers: what it owes today, or for an N-a-week quest on its
     * last day, every session still owed ([lastDayOwed]). Each one is its own skip.
     */
    val skipOccurrences: Int get() = when {
        habit.schedule is Schedule.TimesPerWeek && !skipped -> lastDayOwed.coerceAtLeast(1)
        habit.target > 0 -> maxOf(1, owed / habit.target)
        else -> 1
    }
    private val setDays: Schedule.Weekly? get() = (habit.schedule as? Schedule.Weekly)?.takeIf { it.days.size < 7 }

    /** A set-day quest that can slide until its next day ([Schedule.Weekly.slides]). */
    val flexible: Boolean get() = setDays?.slides == true

    /**
     * N a week or N a month: counted over the period. N a month is judged on its last night; N a
     * week on pace, each session on the day it is done or the night it can no longer be made up.
     */
    val periodQuest: Boolean get() = habit.schedule is Schedule.TimesPerWeek || habit.schedule is Schedule.TimesPerMonth

    /**
     * Snooze: hide it from today's list, at no cost; it comes back tomorrow. For a flexible quest
     * (it keeps sliding until its next day, so not on its [lastDay]), and for an N-a-week / N-a-month quest while the period
     * has room for it (more days left than sessions needed), and for a one-off before its due
     * date (or with none).
     */
    /**
     * N a month: a session done pays when the month is judged, on its last night. (N a week pays
     * on the day it's done.)
     */
    val paysAtPeriodEnd: Boolean get() = habit.schedule is Schedule.TimesPerMonth

    /**
     * N a week, still owed, and today is the last chance: left undone, a session is lost tonight.
     * Such a row is [strict], so leaving it undone also spoils a perfect day.
     */
    val mustToday: Boolean get() = habit.schedule is Schedule.TimesPerWeek && due && !complete && !skipped && !periodSlack

    val canSnooze: Boolean get() = !carried && ((canSkip && flexible && !lastDay) || (periodQuest && periodSlack && !complete) ||
        (habit.schedule is Schedule.UntilDone && dueAhead && !complete))

    /**
     * Move to tomorrow, for a deadline quest (set days, no sliding): for the rare day the day
     * itself moves, like garbage pickup after a holiday. Nothing is owed today; tomorrow it is a
     * deadline again. Daily quests get Skip only. (Old daily snoozes still replay as they were.)
     */
    val canMove: Boolean get() = canSkip && !carried && lateFor == null && setDays != null && !flexible

    /** A snooze that still costs today (the old daily snooze): in the paid count, not done. */
    val snoozeCosts: Boolean get() = snoozed && habit.schedule is Schedule.Daily

    /** Snoozed (flexible) or moved to tomorrow (deadline): off today's board, at no cost. */
    val putAway: Boolean get() = snoozed && !snoozeCosts && habit.schedule !is Schedule.UntilDone

    /**
     * Moved to tomorrow (a deadline quest), not snoozed. A flexible quest's or an N-a-week /
     * N-a-month quest's put-away is a snooze: it costs nothing and isn't due tomorrow.
     */
    val moved: Boolean get() = putAway && !flexible && !periodQuest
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
    /**
     * The count behind the day's heat ([Ledger.heatFor]), in occurrences: how many were judged
     * this day, and how many of those were missed or skipped. For today, what midnight would
     * judge if nothing more were done. All zero on a pause day.
     */
    val heatJudged: Int = 0,
    val heatMisses: Int = 0,
    val heatSkips: Int = 0,
    /** Habit id to its occurrences in [heatJudged]. */
    val heatJudgedBy: Map<Long, Int> = emptyMap(),
    /** Habit id to its occurrences in [heatMisses]: which quests the day's misses were. */
    val heatMissedBy: Map<Long, Int> = emptyMap(),
    /** Habit id to its occurrences in [heatSkips]. */
    val heatSkippedBy: Map<Long, Int> = emptyMap(),
    /**
     * XP lost to missed days at the end of this day ([PenaltyRules.decayFor]). Never part of
     * [xp], which is only what the day earned.
     */
    val xpLost: Long = 0,
    /**
     * The share of the day done, from the heat count ([Leveling.doneShare]): what the day's XP
     * and loss come from. Null when nothing was judged (or on a pause day). For today, as if the
     * day ended now.
     */
    val doneShare: Double? = null,
    /**
     * The share that pays XP ([Leveling.paidShare]): skips and snoozes count as not done. Null
     * when nothing was owed today. For today, as if the day ended now.
     */
    val paidShare: Double? = null,
    /**
     * Whether a Food diary complete quest was checked this day (and food had arrived), or null
     * when there is no such quest. What a calorie limit was judged against.
     */
    val diaryComplete: Boolean? = null,
) {

    /** Everything owed was done, nothing skipped or snoozed: the day earns the perfect-day boost. */
    val perfectShare: Boolean get() = Leveling.isPerfectShare(paidShare)

    /** [Leveling.STRONG_SHARE] or better done: what earns shields. */
    val strong: Boolean get() = doneShare != null && doneShare >= Leveling.STRONG_SHARE - 1e-9
}

/**
 * Everything the game knows, recomputed from history: nothing is stored but what you tapped and
 * what Health Connect reported. Change or delete a check-in and every number re-derives — the
 * same "the log is the truth" rule InfinityBottle uses for its bottle.
 *
 * When a miss is judged depends on the schedule:
 *  - daily / fixed weekdays: at the end of the day
 *  - fixed weekdays that slide: when done, skipped, or when the next due day comes round
 *  - N a week: at the end of Sunday, by however many sessions the week fell short
 *  - until done: never, unless it has a due date ([Habit.dueOn]): from that day on, every night
 *    it's still undone, as one more miss than the night before
 *
 * How hard a miss lands, and the ways back from one, come from [PenaltyRules] (the
 * [Difficulty]). Pause days are never judged in any tier. A finished day below the tier's safe
 * line loses XP ([DaySummary.xpLost]), so levels can go down too.
 */
class Ledger private constructor(
    val today: LocalDate,
    val days: Map<LocalDate, DaySummary>,
    val totalXp: Long,
    val heat: Int,
    val streaks: Map<Long, Int>,
    private val weekCounts: Map<Long, Int>,
    private val finishedOnce: Set<Long>,
    /** Snoozes made today, owed tomorrow. */
    private val carryTomorrow: Map<Long, Int>,
    /** The penalty rules this replay ran under. */
    val rules: PenaltyRules,
    /** Shields banked right now. Always 0 under rules without shields. */
    val shields: Int,
    /**
     * Toward the next shield: strong days in a row (a tier without a window), or strong days
     * among the finished days since the last shield, at most the window's length.
     */
    val shieldProgress: Int,
    private val monthCounts: Map<Long, Int> = emptyMap(),
    /**
     * Heat today's still-open quests would add at midnight if left undone, after a banked
     * shield. Today's skips are already in [heat]: a skip is a decision, so it shows at once.
     * Both come from [heatFor] on today's count, so this plus today's skip heat is exactly what
     * midnight adds (before the night's cooling).
     */
    val pendingHeat: Int = 0,
    /** Where every milestone stands today. */
    val milestones: List<MilestoneStatus> = emptyList(),
    /**
     * Heat after tonight if the day ended now: today's misses and skips added, tonight's cooling
     * taken off, a milestone's wipe applied. 0 on a pause day.
     */
    val tonightHeat: Int = 0,
    /**
     * XP tonight would lose to missed days if the day ended now ([PenaltyRules.decayFor]): what
     * the Today chip warns about. 0 at or above the safe line, when a shield would take the day,
     * on a pause day, or with nothing judged.
     */
    val tonightLoss: Long = 0,
    /** Every replayed day's score, step by step, oldest first ([DayAudit]). Display only. */
    val audit: List<DayAudit> = emptyList(),
    /**
     * Sliding quests still open tonight, by habit, with the due day they slide from: earlier
     * windows not yet settled, plus today's own due day if it is still undone. Read by [upcoming].
     */
    private val openSlides: Map<Long, LocalDate> = emptyMap(),
    /** Every pause day, past and planned, as the replay was given them. Read by [isPaused]. */
    private val pausedDays: Set<LocalDate> = emptySet(),
) {
    /** Whether [date] is a pause day: one already replayed, or one planned ahead. */
    fun isPaused(date: LocalDate): Boolean = date in pausedDays

    /** A one-off ([Schedule.UntilDone]) that has been done: it's off every list for good. */
    fun isFinished(habitId: Long): Boolean = habitId in finishedOnce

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
            // A dated one-off joins the list a week before it's due, as on Today.
            .filterNot { h ->
                h.schedule is Schedule.UntilDone && h.dueOn != null &&
                    date.isBefore(maxOf(h.dueOn, h.createdOn).minusDays(QuickTask.LEAD_DAYS))
            }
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
     * What a future [date] will ask for, given history so far: quests due by schedule, anything
     * moved onto it, sliding quests still open, N-a-week and N-a-month quests still short, and
     * open one-offs. Read-only and score-free: it shows no XP or heat. Empty for today and
     * earlier (those come from the replay). See [UpcomingQuest] for the order.
     */
    fun upcoming(date: LocalDate, habits: List<Habit>): List<UpcomingQuest> {
        if (!date.isAfter(today)) return emptyList()
        val monday = { d: LocalDate -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        val sameWeek = monday(date) == monday(today)
        val sameMonth = date.withDayOfMonth(1) == today.withDayOfMonth(1)
        val carry = if (date == today.plusDays(1)) carryTomorrow else emptyMap()
        return habits
            .filter { !it.archived && !date.isBefore(it.createdOn) }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .mapNotNull { h ->
                when (val s = h.schedule) {
                    Schedule.Daily, is Schedule.Weekly -> {
                        val moved = carry[h.id] ?: 0
                        val due = s.isDue(date)
                        val from = openSlides[h.id]
                        when {
                            moved > 0 -> UpcomingQuest(h, UpcomingReason.MOVED, from = today,
                                owed = h.target * (moved + if (due) 1 else 0))
                            due -> UpcomingQuest(h, UpcomingReason.DUE)
                            // A slide lasts until the quest's next due day; past that it is a new window.
                            from != null && (s as? Schedule.Weekly)?.slides == true &&
                                generateSequence(today.plusDays(1)) { it.plusDays(1) }.takeWhile { it.isBefore(date) }
                                    .none { s.isDue(it) } -> UpcomingQuest(h, UpcomingReason.SLIDING, from = from)
                            else -> null
                        }
                    }
                    is Schedule.TimesPerWeek -> {
                        val done = if (sameWeek) weekCounts[h.id] ?: 0 else 0
                        if (done >= s.times) null
                        else UpcomingQuest(h, UpcomingReason.PER_WEEK, done = done, needed = s.times, samePeriod = sameWeek)
                    }
                    is Schedule.TimesPerMonth -> {
                        val done = if (sameMonth) monthCounts[h.id] ?: 0 else 0
                        if (done >= s.times) null
                        else UpcomingQuest(h, UpcomingReason.PER_MONTH, done = done, needed = s.times, samePeriod = sameMonth)
                    }
                    Schedule.UntilDone -> when {
                        h.id in finishedOnce -> null
                        // A dated one-off joins the list a week before it's due.
                        h.dueOn != null && date.isBefore(maxOf(h.dueOn, h.createdOn).minusDays(QuickTask.LEAD_DAYS)) -> null
                        else -> UpcomingQuest(h, UpcomingReason.ONE_OFF)
                    }
                }
            }
            .sortedBy { it.reason.ordinal }
    }

    /**
     * Everything on today's list, in your own order: due today (or sliding in from an earlier
     * day), whether it's done, skipped, snoozed or still open, plus anything worked on today.
     * What tomorrow's [upcomingDelta] is compared with, so a daily quest done today isn't "new"
     * tomorrow. Display only.
     */
    fun onToday(habits: List<Habit>): List<Habit> {
        val live = habits.filter { !it.archived }.associateBy { it.id }
        return days[today]?.habits.orEmpty()
            .filter { it.due || it.progress > 0 }
            .mapNotNull { live[it.habit.id] }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
    }

    /**
     * What changes on a future [date] compared with the day before: quests new that day, quests
     * gone since, and those carrying on. The day before tomorrow is today, so tomorrow is
     * compared with today's whole list ([onToday]). Null for today and earlier.
     */
    fun upcomingDelta(date: LocalDate, habits: List<Habit>): UpcomingDelta? {
        if (!date.isAfter(today)) return null
        val previous = date.minusDays(1)
        val list = upcoming(date, habits)
        val before: List<Habit> =
            if (previous == today) onToday(habits) else upcoming(previous, habits).map { it.habit }
        val beforeIds = before.map { it.id }.toSet()
        val ids = list.map { it.habit.id }.toSet()
        val (continuing, new) = list.partition { it.habit.id in beforeIds }
        return UpcomingDelta(
            date = date,
            previous = previous,
            new = new,
            continuing = continuing,
            gone = before.filter { it.id !in ids }.sortedWith(compareBy({ it.sortOrder }, { it.id })),
        )
    }

    /**
     * Purity: the average, over the last 7 finished days, of each day's paid share (the % its XP
     * came from: skips and snoozes count as not done). Today is left out so the number doesn't
     * crater every morning; pause days and days that asked nothing are left out too. Null until
     * there is a finished day to judge.
     */
    val purity: Double?
        get() {
            val shares = (1L..7L).mapNotNull { days[today.minusDays(it)]?.paidShare }
            if (shares.isEmpty()) return null
            return shares.average() * 100.0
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

    /**
     * Heat a skip of [row] on [date] adds: the day's skip heat with it, less the day's skip heat
     * without it. For a row already skipped, its share of what the day's skips cost. Worked out
     * from the same count the replay uses, so the skip menu can't promise a different number.
     */
    fun heatForSkip(row: HabitDay, date: LocalDate = today): Int {
        val day = days[date] ?: return 0
        if (day.paused) return 0
        val occurrences = row.skipOccurrences
        if (row.skipped) {
            return heatFor(0, day.heatSkips, day.heatJudged) -
                heatFor(0, (day.heatSkips - occurrences).coerceAtLeast(0), day.heatJudged)
        }
        // A quest not yet in the day's count (one still sliding) joins it when skipped.
        val already = day.heatJudgedBy[row.habit.id] ?: 0
        val judged = day.heatJudged + (occurrences - already).coerceAtLeast(0)
        val adds = heatFor(0, day.heatSkips + occurrences, judged) - heatFor(0, day.heatSkips, day.heatJudged)
        // Heat stops at its maximum, so a skip up there adds only what still fits.
        return if (date == today) adds.coerceAtMost(HEAT_MAX - heat) else adds
    }

    companion object {
        /**
         * Heat a finished day adds when every quest judged that day was missed. Missing part of
         * the day adds that share of it: see [heatFor].
         */
        const val HEAT_FOR_BLANK_DAY = 40

        /** A cheap skip weighs a third of a miss. */
        const val SKIPS_PER_MISS = 3

        /**
         * Skips a day allows at a third of a miss. Past these, a skip weighs a full miss: a couple
         * of skips is a choice, skipping most of the day is just not doing it.
         */
        const val CHEAP_SKIPS_PER_DAY = 2

        /**
         * Skips a quest gets each week (Monday to Sunday) that hold its streak. Past these, or
         * skipping straight after a skipped occurrence, the streak resets to 0.
         */
        const val FREE_SKIPS_PER_WEEK = 1
        const val HEAT_COOL_PERFECT = 25

        /** What a strong day ([Leveling.STRONG_SHARE] or better done) that isn't perfect cools. */
        const val HEAT_COOL_STRONG = 5
        const val HEAT_MAX = 100

        /**
         * Sliding quests still open after [todayRow]'s day: the windows the replay holds open
         * ([sliding]), plus a sliding quest due today and still undone, which slides on tonight
         * unless the day is a pause day.
         */
        private fun openSlidesTonight(sliding: Map<Long, LocalDate>, todayRow: DaySummary?, pausedToday: Boolean): Map<Long, LocalDate> {
            val out = HashMap(sliding)
            if (todayRow == null || pausedToday) return out
            todayRow.habits.forEach { r ->
                val slides = (r.habit.schedule as? Schedule.Weekly)?.slides == true
                if (slides && !r.habit.archived && r.lateFor == null && r.habit.schedule.isDue(todayRow.date) &&
                    !r.complete && !r.skipped && !r.honestMiss && !r.excused) {
                    out.putIfAbsent(r.habit.id, todayRow.date)
                }
            }
            return out
        }

        /**
         * The heat one day adds: `round(HEAT_FOR_BLANK_DAY × (misses + skip weight) / judged)`, where
         * the day's first [CHEAP_SKIPS_PER_DAY] skips weigh a third of a miss and the rest a full one
         * ([missThirds]).
         *
         * Heat is relative to how much the day asked, so twelve quests left undone add the same
         * 40 as one quest left undone, and missing half of them adds 20.
         *
         * Every count is in occurrences, the unit a miss is counted in: a quest owed twice
         * (snoozed from yesterday) is two. An occurrence is [judged] once, on the day its outcome
         * is final, whether it was done or not:
         *  - daily and fixed-weekday quests: on their day. A skip is judged too.
         *  - quests that slide: on the day if done then; otherwise on the day it is done or
         *    skipped, or when its next due day comes round, so it is never judged twice.
         *  - a snoozed quest: not today. It is owed, and judged, tomorrow.
         *  - N-a-week quests, on pace: a session done is judged that day, up to the week's quota.
         *    A session that can no longer be made up (more still owed than days left after this
         *    one) is judged, and missed, that night. Sunday night settles the rest ([paceLost]).
         *  - N-a-month quests: every session of the period's quota, on its last night.
         *  - one-offs: never.
         * Never judged: an excused quest (its source sent nothing that day, Forgiving only), a
         * week or month its source was silent all through, and anything on a pause day.
         *
         * [misses] and [skips] are parts of [judged], so the share never passes 1. A day with
         * nothing judged adds nothing.
         */
        fun heatFor(misses: Int, skips: Int, judged: Int, blankDay: Int = HEAT_FOR_BLANK_DAY): Int {
            if (judged <= 0) return 0
            val share = missThirds(misses, skips).toDouble() / (judged * SKIPS_PER_MISS)
            return (blankDay * share.coerceIn(0.0, 1.0)).roundToInt()
        }

        /**
         * A day's misses and skips as thirds of a miss: a miss is 3, each of the first
         * [CHEAP_SKIPS_PER_DAY] skips is 1, and every skip past those is 3, a full miss. Kept in
         * whole thirds so heat rounds the same on every phone.
         */
        fun missThirds(misses: Int, skips: Int): Int {
            val cheap = skips.coerceIn(0, CHEAP_SKIPS_PER_DAY)
            val full = (skips - CHEAP_SKIPS_PER_DAY).coerceAtLeast(0)
            return misses.coerceAtLeast(0) * SKIPS_PER_MISS + cheap + full * SKIPS_PER_MISS
        }

        /** What [skips] weigh in misses: a third each for the first [CHEAP_SKIPS_PER_DAY], one each after. */
        fun skipWeight(skips: Int): Double = missThirds(0, skips).toDouble() / SKIPS_PER_MISS

        /**
         * N-a-week sessions lost by the end of a day: those still owed that the open days left in
         * the week after it ([daysAfter], pause days not counted) can no longer fit, at one a day.
         * A week with none done loses one each on Friday, Saturday and Sunday at three a week.
         * Sunday ([daysAfter] 0) loses whatever is still short.
         */
        fun paceLost(quota: Int, done: Int, daysAfter: Int): Int = (quota - done - daysAfter).coerceAtLeast(0)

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
         * @param rules the difficulty's rules. Defaults to the hardest tier (no shields, no
         *   excuses); the app passes whichever the owner chose (The Cook unless changed).
         * @param paused pause days, never judged in any tier.
         */
        fun compute(
            habits: List<Habit>,
            checkins: List<Checkin>,
            health: Map<LocalDate, HealthDay>,
            since: LocalDate,
            today: LocalDate,
            marks: List<DayMark> = emptyList(),
            targets: List<Target> = emptyList(),
            rules: PenaltyRules = PenaltyRules.KNOCKS,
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
            /** Per quest, skips this week (Monday to Sunday) on days that weren't forgiven. */
            val weekSkips = HashMap<Long, Int>()
            /** Quests whose last due occurrence was skipped: skipping the next resets the streak. */
            val lastWasSkip = HashSet<Long>()
            val finishedOnce = HashSet<Long>()
            val weekCount = HashMap<Long, Int>()
            /** N-a-week quests: sessions judged so far this week, done or lost (never past the quota). */
            val weekSettled = HashMap<Long, Int>()
            /** N-a-week quests: sessions lost so far this week ([paceLost]). */
            val weekLost = HashMap<Long, Int>()
            /** N-a-week quests whose data source reported on at least one day this week. */
            val weekReported = HashSet<Long>()
            val monthCount = HashMap<Long, Int>()
            val monthReported = HashSet<Long>()
            var pendingHeat = 0
            var tonightHeat = 0
            var tonightLoss = 0L
            // The whole history replays under today's tier, from its starting shields.
            var shields = if (rules.shields) rules.startShields.coerceAtMost(rules.maxShields) else 0
            var shieldProgress = 0
            /** A windowed tier: whether each finished day since the last shield was strong. */
            val shieldDays = ArrayDeque<Boolean>()
            /** Set-day quests that slide: the missed due day still open. */
            val sliding = HashMap<Long, LocalDate>()
            val days = LinkedHashMap<LocalDate, DaySummary>()
            val audits = ArrayList<DayAudit>()
            var heat = 0
            var totalXp = 0L

            // A check-in from before tracking started (backfilling last week) still counts.
            val start = (checkins.map { it.date } + since).min().let { minOf(it, today) }
            val ordered = habits.sortedWith(compareBy({ it.sortOrder }, { it.id }))
            val byId = habits.associateBy { it.id }
            val diaryQuests = ordered.filter { it.autoRule is AutoRule.FoodDiaryComplete }
            val milestoneTracker = MilestoneTracker(milestones, milestoneEntries, health, start, today)
            // The health history smart targets read, with each replayed day's food-diary verdict
            // filled in as it is reached, so a calorie median can prefer complete days. A day's
            // goal only reads days before its Monday, which are already in here.
            val judgedHealth = HashMap(health)
            var date = start
            while (!date.isAfter(today)) {
                val heatLevel = HeatLevel.of(heat)
                // For the audit: where the day started.
                val xpBefore = totalXp
                val shieldsBefore = shields
                val healthDay = health[date]
                // What the quests' rules see: the day's data, plus whether the food diary was
                // checked complete (a hand check on another quest), which a calorie limit needs.
                val diaryToday = diaryQuests.filter { !it.archived && !date.isBefore(it.createdOn) }
                val diaryComplete = if (diaryToday.isEmpty()) null else
                    healthDay?.foodLogged == true && diaryToday.any { (manual[it.id to date] ?: 0) > 0 }
                val ruleDay = if (diaryComplete == null) healthDay
                    else (healthDay ?: HealthDay(date)).copy(diaryComplete = diaryComplete)
                if (diaryComplete != null) judgedHealth[date] = ruleDay!!
                val dayOver = date.isBefore(today)
                val rows = ArrayList<HabitDay>()
                // The day's heat count (see heatFor). Today's is what midnight would judge if
                // nothing more were done; only a finished day's is applied in full.
                var settledMisses = 0
                var skips = 0
                /** Occurrences snoozed to tomorrow: not judged today, and not paid today either. */
                var snoozes = 0
                var judgedCount = 0
                val judgedBy = HashMap<Long, Int>()
                /** Per quest, for sharing the day's XP out among the rows that earned it. */
                val missedBy = HashMap<Long, Int>()
                val skippedBy = HashMap<Long, Int>()
                /** Per quest, the misses that add heat (honest misses don't). */
                val heatMissBy = HashMap<Long, Int>()
                fun judge(id: Long, n: Int) {
                    if (n <= 0) return
                    judgedCount += n
                    judgedBy[id] = (judgedBy[id] ?: 0) + n
                }
                fun miss(id: Long, n: Int) {
                    if (n <= 0) return
                    settledMisses += n
                    missedBy[id] = (missedBy[id] ?: 0) + n
                    heatMissBy[id] = (heatMissBy[id] ?: 0) + n
                }
                /** Honest misses: judged, no heat, but not done, so they earn nothing. */
                var honestMisses = 0
                fun skip(id: Long, n: Int) {
                    if (n <= 0) return
                    skips += n
                    skippedBy[id] = (skippedBy[id] ?: 0) + n
                }
                val pausedDay = date in paused
                /** Streaks broken today (habit to its value before), in case the day is forgiven. */
                val breaks = ArrayList<Pair<Long, Int>>()
                /** Make-up windows opened today, likewise. */
                val slideOpened = ArrayList<Long>()
                /** Quests skipped today: counted toward the week once the day isn't forgiven. */
                val skippedToday = ArrayList<Long>()

                /** N-a-week sessions lost tonight: such a day can't be perfect. */
                var paceLosses = 0
                if (date.dayOfWeek == DayOfWeek.MONDAY) {
                    weekCount.clear()
                    weekSettled.clear()
                    weekLost.clear()
                    weekReported.clear()
                    weekSkips.clear()
                }
                if (date.dayOfMonth == 1) {
                    monthCount.clear()
                    monthReported.clear()
                }

                /**
                 * Whether the quest with [id] was checked off today, by hand or by its own data. An
                 * archived quest still counts for the days it was done (archiving keeps what it
                 * earned), read the way its own row is: hand checks only.
                 */
                fun questDone(id: Long): Boolean {
                    val q = byId[id] ?: return false
                    if (date.isBefore(q.createdOn)) return false
                    val hand = if (q.autoRule.allowsHand(ruleDay)) manual[id to date] ?: 0 else 0
                    val data = if (q.archived) 0
                        else q.autoRule.progress(ruleDay, q.target, periodStartFor(q.schedule, date, q.createdOn))
                    return maxOf(hand, data) >= q.target
                }

                for (habit in ordered) {
                    if (date.isBefore(habit.createdOn)) continue
                    val schedule = habit.schedule
                    // A hand check only counts where the rule allows it (the diary needs food first).
                    val tapped = if (habit.autoRule.allowsHand(ruleDay)) (manual[habit.id to date] ?: 0).coerceAtLeast(0) else 0
                    val periodStart = periodStartFor(schedule, date, habit.createdOn)
                    val auto = if (habit.archived) 0 else habit.autoRule.progress(ruleDay, habit.target, periodStart)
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

                    // A row's XP is filled in once the day's share is known (see below).
                    fun xpFor(): Long = 0L

                    fun record(row: HabitDay) {
                        rows += row
                    }

                    /**
                     * A skip's effect on the streak: the week's first holds it; a second in the
                     * week, or one straight after a skipped occurrence, resets it. [count] skips at
                     * once (an N-a-week quest's last day) are each their own. Returns the streak
                     * after, and whether the skip broke it.
                     */
                    fun skipStreak(count: Int = 1): Pair<Int, Boolean> {
                        repeat(count) { skippedToday += habit.id }
                        val now = streaks[habit.id] ?: 0
                        val free = (weekSkips[habit.id] ?: 0) + count <= FREE_SKIPS_PER_WEEK && habit.id !in lastWasSkip
                        if (free) return now to false
                        if (now > 0) breaks += habit.id to now
                        streaks[habit.id] = 0
                        return 0 to true
                    }

                    when (schedule) {
                        is Schedule.TimesPerMonth -> {
                            val before = monthCount[habit.id] ?: 0
                            val open = !habit.archived && before < schedule.times
                            val after = if (complete) before + 1 else before
                            monthCount[habit.id] = after
                            if (complete) streaks[habit.id] = streakBefore + 1
                            if (open || progress > 0) {
                                val daysLeft = date.lengthOfMonth() - date.dayOfMonth + 1
                                val hidden = open && !complete && progress == 0 &&
                                    markOf[habit.id to date]?.kind == MarkKind.SNOOZE
                                record(HabitDay(habit, open, tapped, auto, progress, streaks[habit.id] ?: 0, xpFor(),
                                    strict = false, weekDone = after, weekTarget = schedule.times, period = "month",
                                    snoozed = hidden, periodSlack = daysLeft > schedule.times - before))
                            }
                            // Last night of the month: judge it. (Counted today too, for tonight's
                            // projection; the streak only breaks once the night is over.)
                            if (date.dayOfMonth == date.lengthOfMonth() && !habit.archived) {
                                val activeFrom = maxOf(habit.createdOn, start)
                                val pausedInMonth = (0L until date.lengthOfMonth().toLong()).map { date.minusDays(it) }
                                    .count { it in paused && !it.isBefore(activeFrom) }
                                val quota = monthlyQuota(schedule.times, date, activeFrom, pausedInMonth)
                                val short = (quota - after).coerceAtLeast(0)
                                val silentMonth = rules.excuseMissingData && source != AutoSource.NONE &&
                                    habit.id !in monthReported
                                if (!silentMonth) judge(habit.id, quota)
                                if (short > 0 && !silentMonth) {
                                    miss(habit.id, short)
                                    if (dayOver) {
                                        breaks += habit.id to (streaks[habit.id] ?: 0)
                                        streaks[habit.id] = 0
                                    }
                                }
                            }
                        }

                        is Schedule.TimesPerWeek -> {
                            val before = weekCount[habit.id] ?: 0
                            val open = !habit.archived && before < schedule.times
                            val after = if (complete) before + 1 else before
                            weekCount[habit.id] = after
                            if (complete) {
                                streaks[habit.id] = streakBefore + 1
                                lastWasSkip -= habit.id
                            }
                            // Judged on pace (see heatFor): the week's quota, prorated for a quest
                            // that started mid-week and for pause days, against the open days left.
                            val activeFrom = maxOf(habit.createdOn, start)
                            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                            val pausedInWeek = (0L..6L).map { monday.plusDays(it) }
                                .count { it in paused && !it.isBefore(activeFrom) }
                            val quota = weeklyQuota(schedule.times, date, activeFrom, pausedInWeek)
                            val daysAfter = (1L..DayOfWeek.SUNDAY.value - date.dayOfWeek.value.toLong())
                                .count { date.plusDays(it) !in paused }
                            val lostBefore = weekLost[habit.id] ?: 0
                            // What today asks: sessions still owed, not done and not already lost.
                            val needed = (quota - before - lostBefore).coerceAtLeast(0)
                            val lostNow = if (habit.archived || pausedDay) lostBefore
                                else paceLost(quota, after, daysAfter).coerceAtLeast(lostBefore)
                            // The source has said nothing yet this week: a loss waits for it (it
                            // catches up the first day it speaks), and a week silent all through is
                            // never judged short.
                            val silent = rules.excuseMissingData && source != AutoSource.NONE &&
                                habit.id !in weekReported
                            // The week's last open day: what tonight settles can be skipped instead.
                            val lastDay = daysAfter == 0 && !pausedDay
                            var lastDayOwed = 0
                            var skippedNow = 0
                            var skipBroke = false
                            if (!habit.archived) {
                                var settled = weekSettled[habit.id] ?: 0
                                // A session done is judged the day it's done, up to the week's quota.
                                if (complete && settled < quota) {
                                    judge(habit.id, 1)
                                    settled++
                                }
                                val newlyLost = if (silent) 0
                                    else (lostNow - lostBefore).coerceAtMost(quota - settled).coerceAtLeast(0)
                                if (lastDay && !complete) lastDayOwed = newlyLost
                                // A skip made before today's session got done (a late sync) still
                                // covers the rest, so doing one never makes the day cost more.
                                if (lastDay && newlyLost > 0 && markOf[habit.id to date]?.kind == MarkKind.SKIP) {
                                    // Skipped on its last day: every session still owed is its own
                                    // skip, priced by the day's skip count (the day's first two a
                                    // third of a miss, the rest a full miss). Never more than leaving
                                    // them undone, and settled the same way.
                                    skippedNow = newlyLost
                                    judge(habit.id, newlyLost)
                                    skip(habit.id, newlyLost)
                                    settled += newlyLost
                                    weekLost[habit.id] = lostBefore + newlyLost
                                    skipBroke = skipStreak(newlyLost).second
                                } else if (newlyLost > 0) {
                                    judge(habit.id, newlyLost)
                                    miss(habit.id, newlyLost)
                                    settled += newlyLost
                                    weekLost[habit.id] = lostBefore + newlyLost
                                    paceLosses += newlyLost
                                    // The week can't be met any more: the streak breaks tonight.
                                    if (dayOver) {
                                        breaks += habit.id to (streaks[habit.id] ?: 0)
                                        streaks[habit.id] = 0
                                    }
                                }
                                weekSettled[habit.id] = settled
                            }
                            // Skipped sessions are settled, but they read as skipped, not lost.
                            val shownLost = (weekLost[habit.id] ?: 0) - skippedNow
                            if (skippedNow > 0 && !complete) {
                                record(HabitDay(habit, true, tapped, auto, 0, streaks[habit.id] ?: 0, 0,
                                    strict = false, weekDone = after, weekTarget = schedule.times,
                                    owed = habit.target * skippedNow, skipped = true, skipBrokeStreak = skipBroke,
                                    weekLost = shownLost, lastDayOwed = skippedNow))
                            } else if (open || progress > 0) {
                                // A snooze only hides it for today: tonight's loss, if any, still lands.
                                val hidden = open && !complete && progress == 0 &&
                                    markOf[habit.id to date]?.kind == MarkKind.SNOOZE
                                val slack = needed <= daysAfter
                                record(HabitDay(habit, open, tapped, auto, progress, streaks[habit.id] ?: 0, xpFor(),
                                    strict = open && !slack && !silent, weekDone = after, weekTarget = schedule.times,
                                    snoozed = hidden, periodSlack = slack, weekLost = shownLost,
                                    lastDayOwed = lastDayOwed))
                            }
                        }

                        is Schedule.Weekly, Schedule.Daily -> {
                            val slides = (schedule as? Schedule.Weekly)?.slides == true
                            // Its next one is due tomorrow: still undone tonight, it's a miss then.
                            val next = date.plusDays(1)
                            val closesNext = slides && schedule.isDue(next) && next !in paused
                            val carry = carryIn[habit.id] ?: 0
                            // A day the data says asked nothing of you (YNAB quiet all day) isn't
                            // owed: it plays out like a day the quest isn't due. Not for a day
                            // carrying a snooze, or one you skipped or snoozed yourself.
                            // A quest done today that covers this one (a workout covering push-ups)
                            // makes it not needed: it plays out the same way, and the day's own skip
                            // or snooze is ignored (you did the 2-for-1). A snooze carried in is
                            // still owed. Only the coverer's own check counts, never its being covered.
                            // Two quests that cover each other and were both done both count as done.
                            val doneItself = questDone(habit.id)
                            val coverer = if (carry > 0) null else habit.coveredBy
                                .filter { id -> id != habit.id && questDone(id) &&
                                    !(doneItself && habit.id in byId[id]?.coveredBy.orEmpty()) }
                                .sorted().firstOrNull()?.let(byId::get)
                            val covered = coverer != null
                            val quiet = covered || (carry == 0 && markOf[habit.id to date] == null &&
                                habit.autoRule.notNeeded(ruleDay))
                            val occurrences = if (habit.archived || quiet) 0 else (if (schedule.isDue(date)) 1 else 0) + carry
                            val pending = sliding[habit.id]
                            when {
                                occurrences > 0 -> {
                                    // A new due day closes any older make-up window.
                                    if (pending != null) {
                                        miss(habit.id, 1)
                                        judge(habit.id, 1)
                                        breaks += habit.id to streakBefore
                                        streaks[habit.id] = 0
                                        sliding.remove(habit.id)
                                    }
                                    val rawMark = markOf[habit.id to date]?.kind
                                    // On a flexible quest a snooze only hides it: the day plays out
                                    // as if untouched (it slides, at no cost).
                                    val hideOnly = rawMark == MarkKind.SNOOZE && slides
                                    when (if (hideOnly) null else rawMark) {
                                        MarkKind.SKIP -> {
                                            skip(habit.id, occurrences)
                                            judge(habit.id, occurrences)
                                            val (streak, broke) = skipStreak()
                                            record(HabitDay(habit, true, tapped, auto, 0, streak, 0,
                                                strict = false, skipped = true, carried = carry > 0,
                                                owed = habit.target * occurrences, skipBrokeStreak = broke))
                                        }
                                        MarkKind.SNOOZE -> {
                                            lastWasSkip -= habit.id
                                            // Only one occurrence can ride over; anything beyond it is
                                            // a miss (the UI doesn't offer snoozing a carried quest).
                                            carryOut[habit.id] = 1
                                            // Moving a deadline quest is free today: it isn't due.
                                            // The old daily snooze still costs, as it did.
                                            if (schedule is Schedule.Daily) snoozes++
                                            if (occurrences > 1) {
                                                miss(habit.id, occurrences - 1)
                                                judge(habit.id, occurrences - 1)
                                            }
                                            record(HabitDay(habit, true, tapped, auto, 0, streakBefore, 0,
                                                strict = false, snoozed = true, carried = carry > 0,
                                                owed = habit.target * occurrences))
                                        }
                                        null -> {
                                            lastWasSkip -= habit.id
                                            val owed = habit.target * occurrences
                                            val got = maxOf(tapped, auto).coerceAtMost(owed)
                                            val done = got >= owed
                                            val xp = 0L
                                            val excused = excusable && dayOver && !done
                                            // Logging always wins: a calorie limit missed on a fully
                                            // logged day is honest. Judged, no heat, no sliding.
                                            val calories = habit.autoRule as? AutoRule.CaloriesAtMost
                                            val honest = !done && calories != null && ruleDay?.diaryComplete == true &&
                                                ruleDay.foodLogged
                                            val streakAfter = when {
                                                done -> streakBefore + 1
                                                !dayOver -> streakBefore
                                                excused -> streakBefore // paused, not broken
                                                honest -> 0
                                                slides -> streakBefore // judged when it stops sliding
                                                else -> 0
                                            }
                                            if (streakAfter == 0 && streakBefore > 0) breaks += habit.id to streakBefore
                                            streaks[habit.id] = streakAfter
                                            // A flexible quest not done on its day isn't judged today, so
                                            // it doesn't hold the day back from perfect.
                                            val stillSliding = slides && !done && !honest && !excused
                                            record(HabitDay(habit, true, tapped, auto, got, streakAfter, xp,
                                                strict = !stillSliding, snoozed = hideOnly && !done,
                                                owed = owed, carried = carry > 0, excused = excused,
                                                honestMiss = honest, overByKcal = if (honest) calories?.overBy(ruleDay) else null,
                                                lastDay = closesNext && stillSliding))
                                            // Today is counted as if it ended now: an undone quest is
                                            // what midnight would judge a miss.
                                            if (done || honest) {
                                                // An honest miss is judged (it counts in the day's size)
                                                // but is not a miss: it adds no heat. It isn't done
                                                // either, so it earns no share of the day's XP.
                                                judge(habit.id, occurrences)
                                                if (honest) {
                                                    honestMisses += occurrences
                                                    missedBy[habit.id] = (missedBy[habit.id] ?: 0) + occurrences
                                                }
                                            } else if (!excusable) {
                                                val missed = occurrences - got / habit.target
                                                if (slides) {
                                                    // One occurrence slides on, and is judged when it stops.
                                                    judge(habit.id, occurrences - 1)
                                                    miss(habit.id, missed - 1)
                                                    if (dayOver) {
                                                        sliding[habit.id] = date
                                                        slideOpened += habit.id
                                                    }
                                                } else {
                                                    judge(habit.id, occurrences)
                                                    miss(habit.id, missed)
                                                }
                                            }
                                        }
                                    }
                                }
                                pending != null && !habit.archived -> {
                                    if (markOf[habit.id to date]?.kind == MarkKind.SKIP) {
                                        // Skipping a sliding quest settles it at skip price instead of a miss.
                                        skip(habit.id, 1)
                                        judge(habit.id, 1)
                                        sliding.remove(habit.id)
                                        val (streak, broke) = skipStreak()
                                        record(HabitDay(habit, true, tapped, auto, 0, streak, 0,
                                            strict = false, lateFor = pending, skipped = true, skipBrokeStreak = broke))
                                    } else {
                                        if (complete) {
                                            lastWasSkip -= habit.id
                                            streaks[habit.id] = streakBefore + 1
                                            sliding.remove(habit.id)
                                            judge(habit.id, 1)
                                        }
                                        val hidden = !complete && markOf[habit.id to date]?.kind == MarkKind.SNOOZE
                                        record(HabitDay(habit, true, tapped, auto, progress, streaks[habit.id] ?: 0,
                                            xpFor(), strict = false, lateFor = pending, snoozed = hidden,
                                            lastDay = closesNext && !complete))
                                    }
                                }
                                progress > 0 -> {
                                    // An archived quest isn't due any more, but a day it was done
                                    // still counts as done, so archiving keeps the XP it earned.
                                    if (habit.archived && complete) judge(habit.id, 1)
                                    record(HabitDay(habit, false, tapped, auto, progress, streakBefore, xpFor()))
                                }
                                covered && !habit.archived && schedule.isDue(date) ->
                                    record(HabitDay(habit, false, tapped, auto, 0, streakBefore, 0,
                                        strict = false, coveredBy = coverer))
                            }
                        }

                        Schedule.UntilDone -> {
                            val open = !habit.archived && habit.id !in finishedOnce
                            if (!open && progress == 0) continue
                            // A due date counts from the day it existed, never before.
                            val from = habit.dueOn?.let { maxOf(it, habit.createdOn) }
                            // Far off: not on Today yet (unless it was done that day).
                            if (from != null && progress == 0 && date.isBefore(from.minusDays(QuickTask.LEAD_DAYS))) continue
                            val owedNow = open && from != null && !date.isBefore(from)
                            // A snooze hides it for the day, but only before it's due: never a way out.
                            if (open && !owedNow && progress == 0 && markOf[habit.id to date] != null) {
                                record(HabitDay(habit, true, tapped, auto, 0, streakBefore, 0, strict = false,
                                    snoozed = true, dueAhead = true))
                                continue
                            }
                            if (complete) {
                                finishedOnce += habit.id
                                streaks[habit.id] = streakBefore + 1
                            }
                            if (owedNow) {
                                if (complete) judge(habit.id, 1)
                                else {
                                    // One for each unpaused day from the due day to this one: one on the
                                    // due day, one more each day after. A paused due day isn't the first.
                                    var n = 0
                                    var d = from!!
                                    while (!d.isAfter(date)) {
                                        if (d !in paused) n++
                                        d = d.plusDays(1)
                                    }
                                    judge(habit.id, n)
                                    miss(habit.id, n)
                                }
                            }
                            record(HabitDay(habit, open, tapped, auto, progress, streaks[habit.id] ?: 0, xpFor(),
                                strict = owedNow, dueAhead = open && !owedNow))
                        }

                    }
                }

                // What the day earns comes from its share done. A pause day still pays for what was
                // done (worked out before its count is dropped below), but is never judged.
                val earnShare = Leveling.doneShare(judgedCount, settledMisses + honestMisses, skips)
                // What pays XP: a skip earns nothing (in losses the first two cost a third of a miss).
                // A snooze is owed (and paid) tomorrow, so today it sits in the paid count undone:
                // it can't lift today's share, and the day can't be perfect.
                val paidShare = Leveling.paidShare(judgedCount + snoozes, settledMisses + honestMisses, skips + snoozes)
                val earnJudged = judgedCount + snoozes
                val daySnoozes = snoozes
                val earnBy = judgedBy.toMap()
                val earnMissed = missedBy.toMap()
                val earnSkipped = skippedBy.toMap()

                // A pause day is not judged: whatever went undone is dropped, not carried.
                if (pausedDay) {
                    settledMisses = 0
                    skips = 0
                    judgedCount = 0
                    judgedBy.clear()
                    missedBy.clear()
                    skippedBy.clear()
                    heatMissBy.clear()
                    slideOpened.forEach { sliding.remove(it) }
                }

                val judged = rows.filter { it.due && it.strict }
                // A day that loses an N-a-week session isn't perfect, even with every row done.
                val perfect = !pausedDay && judged.isNotEmpty() && judged.all { it.complete } && rows.none { it.skipped } &&
                    daySnoozes == 0 && paceLosses == 0
                // Targets are measures: judged hit or missed for the record, never paid. Days before
                // tracking started don't count. A smart target's goal for the day comes from its
                // settings and the health history, so a replay gives each day the goal it had.
                val targetRows = if (date.isBefore(since)) emptyList() else
                    Targets.evaluate(targets, healthDay, dayOver, date = date, history = judgedHealth)
                // XP is the share of the day done (Leveling.dayXp), however many quests it had, plus
                // the perfect-day boost at 100%. Targets are measures and pay nothing. Heat taxes
                // the lot. For today: as if the day ended now. [share] is what the day is judged by
                // (losses, shields); a pause day has none.
                val share = if (pausedDay) null else earnShare
                val dayXp = (Leveling.dayXp(paidShare) * rules.xpMultiplier(heatLevel)).roundToLong()
                totalXp += dayXp
                // Each row shows its part of the share (before tax and boost): what the quest
                // history adds up. The day's total above is what counts.
                if (earnJudged > 0) {
                    val seen = HashSet<Long>()
                    rows.indices.forEach { i ->
                        val id = rows[i].habit.id
                        if (!seen.add(id)) return@forEach
                        val n = earnBy[id] ?: return@forEach
                        val done = (n - (earnMissed[id] ?: 0) - (earnSkipped[id] ?: 0)).toDouble()
                        val xp = (Leveling.GOOD_DAY_XP * done / earnJudged).roundToLong()
                        if (xp > 0 && !rows[i].skipped) rows[i] = rows[i].copy(xp = xp)
                    }
                }
                // Milestone payouts are added after the heat tax: a long-earned reward isn't docked.
                val milestoneDay = milestoneTracker.advance(date, rows)
                totalXp += milestoneDay.xp

                // Running hot? The day offers a way to burn some off: finish a handful of quests.
                val heatAtStart = heat
                val open = rows.count { it.due && !it.skipped && !it.snoozed }
                val redemption = if (rules.redemption && !pausedDay && heatAtStart >= rules.redemptionFromHeat && open > 0) {
                    Redemption(rules.redemptionNeeded(rows.count { it.due && !it.snoozed }, open),
                        rows.count { it.due && it.complete }, rules.redemptionCool)
                } else null

                // The day's heat, relative to how much it asked: see heatFor. The skips' part is
                // worked out alone too, because a shield takes the misses but never the skips.
                val dayHeat = heatFor(settledMisses, skips, judgedCount)
                val skipHeat = heatFor(0, skips, judgedCount)

                // What the night burns off: a perfect or strong day, a met redemption, the fade. A day
                // below strong cools only by the fade, so small daily slips build up instead of
                // vanishing under any bit of work.
                val cooling = when {
                    perfect -> HEAT_COOL_PERFECT
                    share != null && share >= Leveling.STRONG_SHARE - 1e-9 -> HEAT_COOL_STRONG
                    else -> 0
                } + (if (redemption?.met == true) redemption.coolsBy else 0) + rules.dailyDecay
                // A banked shield takes a day below the safe line: its misses and its XP loss. Skips
                // were a choice; they still cost heat. A day at or above the line never spends one.
                val shieldTakes = rules.shields && shields > 0 && share != null && share < rules.safeShare - 1e-9

                // Heat only moves when a day is over, and never on a pause day.
                var shieldUsed = false
                if (dayOver && !pausedDay) {
                    var added = dayHeat
                    if (shieldTakes) {
                        shields--
                        shieldUsed = true
                        added = skipHeat
                    }
                    heat = (heat + added - cooling).coerceIn(0, HEAT_MAX)

                    // Shields are earned by strong days, never bought. A day with nothing judged is
                    // neither strong nor weak. At the cap, nothing accrues and progress holds.
                    if (rules.shields && share != null && shields < rules.maxShields) {
                        val strong = share >= Leveling.STRONG_SHARE - 1e-9
                        val window = rules.shieldWindow
                        if (window == null) {
                            // In a row: a day that isn't strong starts the count again.
                            shieldProgress = if (strong) shieldProgress + 1 else 0
                            if (shieldProgress >= rules.strongDaysPerShield) {
                                shields++
                                shieldProgress = 0
                            }
                        } else {
                            // A rolling window over the days since the last shield.
                            shieldDays.addLast(strong)
                            while (shieldDays.size > window) shieldDays.removeFirst()
                            shieldProgress = shieldDays.count { it }
                            if (shieldProgress >= rules.strongDaysPerShield) {
                                shields++
                                shieldDays.clear()
                                shieldProgress = 0
                            }
                        }
                    }
                }
                // Today isn't over, but a skip is a decision already made: its heat shows now. What
                // the still-open quests would add at midnight is reported, not applied.
                if (!dayOver && !pausedDay) {
                    heat = (heat + skipHeat).coerceIn(0, HEAT_MAX)
                    pendingHeat = if (shieldTakes) 0 else dayHeat - skipHeat
                    // Where midnight would leave heat if the day ended now: for the record.
                    tonightHeat = (heatAtStart + (if (shieldTakes) skipHeat else dayHeat) - cooling).coerceIn(0, HEAT_MAX)
                }

                // Reaching a milestone wipes heat clean, there and then (paused or not), after every
                // other change to the day's heat — today's skips included.
                if (milestoneDay.wipeHeat) {
                    heat = 0
                    tonightHeat = 0
                }

                // Missed days cost XP: a finished day below the tier's safe line loses part of the
                // current level's span, after the day's gains. Never on a pause day, a day with
                // nothing judged, or a day a shield took. Kept apart from the day's earned XP.
                var xpLost = 0L
                if (share != null) {
                    if (dayOver) {
                        if (!shieldUsed) {
                            xpLost = rules.decayFor(share, totalXp)
                            totalXp -= xpLost
                        }
                    } else {
                        tonightLoss = if (shieldTakes) 0 else rules.decayFor(share, totalXp)
                    }
                }

                // A forgiven day (paused or shielded) gives back the streaks it would have broken.
                if ((pausedDay || shieldUsed) && breaks.isNotEmpty()) {
                    breaks.forEach { (id, before) ->
                        // A completion later the same day may already have rebuilt it; keep the larger.
                        streaks[id] = maxOf(streaks[id] ?: 0, before)
                        rows.indices.filter { rows[it].habit.id == id }
                            .forEach { rows[it] = rows[it].copy(streak = maxOf(rows[it].streak, before), skipBrokeStreak = false) }
                    }
                }
                // A forgiven day's skips don't count toward the week's free one, or as back to back.
                if (!pausedDay && !shieldUsed) skippedToday.forEach {
                    weekSkips[it] = (weekSkips[it] ?: 0) + 1
                    lastWasSkip += it
                }

                days[date] = DaySummary(date, rows, dayXp + milestoneDay.xp, perfect, heatAtStart, targetRows,
                    paused = pausedDay, shieldUsed = shieldUsed, redemption = redemption,
                    milestoneEvents = milestoneDay.events,
                    heatJudged = judgedCount, heatMisses = settledMisses, heatSkips = skips,
                    heatJudgedBy = judgedBy.toMap(), heatMissedBy = heatMissBy.toMap(),
                    heatSkippedBy = skippedBy.toMap(), xpLost = xpLost, diaryComplete = diaryComplete, doneShare = share,
                    paidShare = if (pausedDay) null else paidShare)
                // The audit: the numbers above, written down as they were used (see DayAudit).
                val baseXp = if (paidShare == null) 0L else (Leveling.GOOD_DAY_XP * paidShare).roundToLong()
                val bonus = if (Leveling.isPerfectShare(paidShare)) Leveling.PERFECT_BONUS.toLong() else 0L
                val moved = !pausedDay && dayOver
                audits += DayAudit(
                    date = date, finished = dayOver, paused = pausedDay,
                    questsDue = rows.count { it.due },
                    questsDone = rows.count { it.due && it.complete },
                    questsSkipped = rows.count { it.skipped },
                    questsSnoozed = rows.count { it.snoozed },
                    questsMissed = if (!dayOver || pausedDay) 0 else rows.count {
                        it.due && !it.complete && !it.skipped && !it.snoozed && !it.excused &&
                            (it.strict || it.honestMiss)
                    },
                    questsExcused = rows.count { it.excused },
                    judged = judgedCount, missed = settledMisses + honestMisses, skipped = skips,
                    doneShare = share, paidShare = paidShare, snoozed = daySnoozes,
                    baseXp = baseXp, perfectBonus = bonus, taxPercent = rules.taxPercent(heatLevel),
                    taxXp = baseXp + bonus - dayXp, milestoneXp = milestoneDay.xp, decayXp = xpLost,
                    xpBefore = xpBefore, xpAfter = totalXp,
                    levelBefore = Leveling.progressFor(xpBefore).level, levelAfter = Leveling.progressFor(totalXp).level,
                    heatBefore = heatAtStart,
                    heatAdded = when {
                        pausedDay -> 0
                        !dayOver -> skipHeat
                        shieldUsed -> skipHeat
                        else -> dayHeat
                    },
                    heatSaved = if (shieldUsed) dayHeat - skipHeat else 0,
                    heatCooled = if (moved) cooling else 0,
                    heatWiped = milestoneDay.wipeHeat,
                    heatAfter = heat,
                    shieldsBefore = shieldsBefore,
                    shieldEarned = shields > shieldsBefore - (if (shieldUsed) 1 else 0),
                    shieldUsed = shieldUsed,
                    shieldsAfter = shields,
                )
                carryIn = carryOut
                carryOut = HashMap()
                date = date.plusDays(1)
            }

            return Ledger(today, days, totalXp, heat, streaks, weekCount, finishedOnce, carryIn,
                rules, shields, shieldProgress, monthCount, pendingHeat, milestoneTracker.statuses(),
                tonightHeat, tonightLoss, audits, openSlides = openSlidesTonight(sliding, days[today], today in paused),
                pausedDays = paused)
        }
    }
}
