package com.breakingbadhabits.core

import java.time.LocalDate

/**
 * One day of the score, worked out step by step: what the [Ledger] replay did on [date], written
 * down while it did it. Nothing here is computed a second time, so the audit can't disagree with
 * the totals: [xpBefore] of each day is [xpAfter] of the day before, and the last day's
 * [xpAfter] and [heatAfter] are the ledger's [Ledger.totalXp] and [Ledger.heat].
 *
 * Display only. Nothing reads it back into the game.
 */
data class DayAudit(
    val date: LocalDate,
    /** False for today: the night hasn't judged it yet, so misses, cooling and loss are still to come. */
    val finished: Boolean,
    /** A pause day: nothing judged, no heat, no loss. What was done still pays. */
    val paused: Boolean,

    // ---- the quests, as rows on the Today screen
    /** Quests that were due (or open) that day. */
    val questsDue: Int,
    /** Of those, done. */
    val questsDone: Int,
    val questsSkipped: Int,
    /** Pushed to the next day: not judged here. */
    val questsSnoozed: Int,
    /** Left undone on a finished day and held against you. Includes honest calorie misses. */
    val questsMissed: Int,
    /** Left undone when their data source sent nothing (forgiving tiers only): not held against you. */
    val questsExcused: Int,

    // ---- the count behind the day's XP and heat, in occurrences (see [Ledger.heatFor])
    val judged: Int,
    val missed: Int,
    val skipped: Int,
    /** The share done that losses are judged on, 0..1 (the first two skips count a third, more count whole). Null when nothing was judged. */
    val doneShare: Double?,
    /** The share the day pays XP on, 0..1: skips and snoozes count as not done. */
    val paidShare: Double? = doneShare,
    /** Occurrences snoozed to the next day: not judged today, not paid today. */
    val snoozed: Int = 0,

    // ---- XP
    /** The share of a good day: `round(GOOD_DAY_XP × paidShare)`. */
    val baseXp: Long,
    /** The perfect-day boost, when everything judged was done. */
    val perfectBonus: Long,
    /** The heat tax, as a whole percent, from the heat the day started at. */
    val taxPercent: Int,
    /** XP the heat tax took off [baseXp] + [perfectBonus]. */
    val taxXp: Long,
    /** Milestone payouts that landed this day: never taxed. */
    val milestoneXp: Long,
    /** XP lost to a weak day ([PenaltyRules.decayFor]), after the day's gains. 0 for today. */
    val decayXp: Long,
    val xpBefore: Long,
    val xpAfter: Long,
    val levelBefore: Int,
    val levelAfter: Int,

    // ---- heat
    val heatBefore: Int,
    /** Heat the day's misses and skips added (only skips when a shield took the day). Today: skips only. */
    val heatAdded: Int,
    /** Heat a spent shield kept off: the misses' part. */
    val heatSaved: Int,
    /** What the night burned off: a perfect or strong day, a met redemption, the daily fade. 0 for today. */
    val heatCooled: Int,
    /** Reaching a milestone wiped heat to 0. */
    val heatWiped: Boolean,
    val heatAfter: Int,

    // ---- shields
    val shieldsBefore: Int,
    val shieldEarned: Boolean,
    val shieldUsed: Boolean,
    val shieldsAfter: Int,
) {
    /** What the day earned after the tax, before milestones and loss. */
    val earnedXp: Long get() = baseXp + perfectBonus - taxXp

    /** The day's change to total XP: earned, plus milestones, less loss. */
    val netXp: Long get() = xpAfter - xpBefore

    /** The day's change to heat. */
    val heatChange: Int get() = heatAfter - heatBefore

    /** Heat stopped at 0 or [Ledger.HEAT_MAX], so added − cooled isn't the whole change. */
    val heatCapped: Boolean get() = !heatWiped && heatBefore + heatAdded - heatCooled != heatAfter
}
