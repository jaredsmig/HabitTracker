package com.breakingbadhabits.core

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Everything [Ledger.compute] takes, kept together so the game can be replayed with one thing
 * changed: "what if I checked this off?" Display only; nothing is stored.
 */
data class Replay(
    val habits: List<Habit>,
    val checkins: List<Checkin>,
    val health: Map<LocalDate, HealthDay>,
    val since: LocalDate,
    val today: LocalDate,
    val marks: List<DayMark> = emptyList(),
    val targets: List<Target> = emptyList(),
    val rules: PenaltyRules = PenaltyRules.KNOCKS,
    val paused: Set<LocalDate> = emptySet(),
    val milestones: List<Milestone> = emptyList(),
    val milestoneEntries: List<MilestoneEntry> = emptyList(),
) {
    fun run(): Ledger = Ledger.compute(
        habits, checkins, health, since, today, marks, targets, rules, paused, milestones, milestoneEntries,
    )

    /** The same history with [habitId]'s count on [date] set to [count], as a tap stores it. */
    fun withCount(habitId: Long, date: LocalDate, count: Int): Replay = copy(
        checkins = checkins.filterNot { it.habitId == habitId && it.date == date } +
            listOfNotNull(Checkin(habitId, date, count).takeIf { count > 0 }),
    )

    /** The same history with [habitId] skipped or snoozed on [date]. */
    fun withMark(habitId: Long, date: LocalDate, kind: MarkKind): Replay = copy(
        marks = marks.filterNot { it.habitId == habitId && it.date == date } + DayMark(habitId, date, kind),
    )
}

/**
 * What one action would do, worked out by replaying the game with it ([WhatIf]), so it can't
 * promise a different number from what then happens.
 */
data class ActionPreview(
    /** Change to total XP the moment it lands: what the popup will say. */
    val xp: Long,
    /** Change to heat the moment it lands (a skip's heat shows at once). */
    val heatNow: Int,
    /** Change to where heat ends up tonight, if nothing else changes. Negative is good. */
    val heatTonight: Int,
    /** Change to the XP a weak day loses tonight. Negative is good. */
    val lossTonight: Long,
    /** This makes today a perfect day (everything done): the +[Leveling.PERFECT_BONUS] boost. */
    val perfect: Boolean = false,
    /** For a quest done several times a day: how far it gets with this one (2 of 3). */
    val progress: Int = 0,
    val target: Int = 1,
    /** How much of the quest's streak this would wipe out (a skip that resets it). */
    val streakLost: Int = 0,
) {
    /** A multi-count quest that this tap doesn't finish yet. */
    val partial: Boolean get() = progress < target
}

/** The three swipes on a quest row. A null action isn't offered for that row. */
data class SwipePreview(
    val done: ActionPreview?,
    val skip: ActionPreview?,
    val snooze: ActionPreview?,
)

/** A change in heat for a label: "+2 heat", "+0 heat", "−3 heat" (a past day's miss turned into a skip). */
fun heatChange(by: Int): String = (if (by < 0) "−${-by}" else "+$by") + " heat"

object WhatIf {
    /**
     * What checking off, skipping and snoozing [row] on [date] would each do, from three replays
     * of [replay] against [base] (the replay as it stands). The check-off mirrors a tap: one more
     * on top of whatever shows, as Today stores it; with [full] it finishes the quest in one go
     * (the end-of-day wrap's right swipe).
     */
    fun preview(
        replay: Replay,
        base: Ledger,
        row: HabitDay,
        date: LocalDate,
        canCheck: Boolean,
        canSkip: Boolean,
        canSnooze: Boolean,
        full: Boolean = false,
    ): SwipePreview {
        val id = row.habit.id
        val done = if (!canCheck) null else {
            val next = if (full) maxOf(row.target, row.progress + 1) else row.progress + 1
            diff(base, replay.withCount(id, date, next).run(), date, id).copy(
                progress = next.coerceAtMost(row.target), target = row.target,
            )
        }
        val skip = if (!canSkip) null else diff(base, replay.withMark(id, date, MarkKind.SKIP).run(), date, id)
        val snooze = if (!canSnooze) null else diff(base, replay.withMark(id, date, MarkKind.SNOOZE).run(), date, id)
        return SwipePreview(done, skip, snooze)
    }

    private fun streakOn(l: Ledger, date: LocalDate, id: Long): Int =
        l.day(date)?.habits?.firstOrNull { it.habit.id == id }?.streak ?: l.streaks[id] ?: 0

    private fun diff(before: Ledger, after: Ledger, date: LocalDate, id: Long): ActionPreview = ActionPreview(
        xp = after.totalXp - before.totalXp,
        heatNow = after.heat - before.heat,
        heatTonight = after.tonightHeat - before.tonightHeat,
        lossTonight = after.tonightLoss - before.tonightLoss,
        perfect = after.day(date)?.perfect == true && before.day(date)?.perfect != true,
        streakLost = (streakOn(before, date, id) - streakOn(after, date, id)).coerceAtLeast(0),
    )
}

/**
 * What one day is worth and what each quest in it moves, in round numbers for a phone: the
 * "why" behind a day's XP and heat. Taken from the day's [DayAudit], so it uses the same count
 * the replay did.
 *
 *  - A day pays [Leveling.GOOD_DAY_XP] when everything counted is done, so each of the
 *    [paidCount] quests is worth [xpEach]. More quests never pay more; each one is a smaller slice.
 *  - A day where everything counted is missed adds [Ledger.HEAT_FOR_BLANK_DAY] heat, so each miss
 *    adds [heatPerMiss]. The day's first two skips add a third of that each, later ones a full
 *    miss ([Ledger.missThirds]); [heatPerSkip] is what the next skip adds.
 */
data class DayWorth(
    /** Occurrences the day's XP is split over: the quests that count today (snoozes too). */
    val paidCount: Int,
    /** Of those, done so far. */
    val paidDone: Int,
    /** Occurrences the day's heat is split over. */
    val judged: Int,
    /** The heat tax on the day's XP, as a whole percent (0 when cool). */
    val taxPercent: Int,
    /** Occurrences skipped so far: past [Ledger.CHEAP_SKIPS_PER_DAY], a skip costs a full miss. */
    val skipped: Int = 0,
) {
    val fullDayXp: Int get() = Leveling.GOOD_DAY_XP
    val perfectBonus: Int get() = Leveling.PERFECT_BONUS

    /** XP one quest is worth today, before any heat tax. */
    val xpEach: Double get() = if (paidCount <= 0) 0.0 else Leveling.GOOD_DAY_XP.toDouble() / paidCount

    /** Heat one miss adds tonight. */
    val heatPerMiss: Double get() = if (judged <= 0) 0.0 else Ledger.HEAT_FOR_BLANK_DAY.toDouble() / judged

    /** Heat the next skip adds: a third of a miss while the day's cheap skips last, then a full miss. */
    val heatPerSkip: Double get() = heatPerMiss * (Ledger.skipWeight(skipped + 1) - Ledger.skipWeight(skipped))

    /** Cheap skips left today, at a third of a miss each. */
    val cheapSkipsLeft: Int get() = (Ledger.CHEAP_SKIPS_PER_DAY - skipped).coerceAtLeast(0)

    companion object {
        /** Null when the day asked nothing (nothing to split). */
        fun of(day: DayAudit): DayWorth? {
            val paid = day.judged + day.snoozed
            if (paid <= 0) return null
            val share = day.paidShare ?: 0.0
            return DayWorth(paid, (share * paid).roundToInt(), day.judged, day.taxPercent, day.skipped)
        }

        /** "12.5", "20", "1.7": a per-quest figure, to a tenth, without a trailing ".0". */
        fun number(x: Double): String {
            val tenths = (x * 10).roundToInt()
            return if (tenths % 10 == 0) (tenths / 10).toString() else (tenths / 10.0).toString()
        }
    }
}
