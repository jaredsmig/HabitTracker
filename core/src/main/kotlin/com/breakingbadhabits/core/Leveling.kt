package com.breakingbadhabits.core

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * XP and levels. The same in every [Difficulty]: a tier only changes what a bad day costs.
 *
 * **A day pays for the share of it you did, not the number of quests.** A day earns
 * `GOOD_DAY_XP × paidShare`, where `paidShare = (judged − misses − skips) ÷ judged`: a skip earns
 * nothing. Losses are judged more gently: `doneShare = (judged − misses − skip weight) ÷ judged`, the
 * same count, in occurrences, that relative heat uses ([Ledger.heatFor]), so the day's first two
 * skips cost a third of a miss in heat, decay and strong days (any more cost a full miss) but
 * can't be farmed for XP. Ten quests all done and fifty
 * quests all done both earn [GOOD_DAY_XP], so adding quests never raises what a day pays. A day
 * with nothing judged earns nothing and loses nothing. Heat taxes what a day earns
 * ([PenaltyRules.xpMultiplier]); milestones pay their own one-off reward on top.
 *
 * **Perfect day: +[PERFECT_BONUS].** A day with everything judged done (`doneShare == 1` and at
 * least one quest judged) earns [PERFECT_BONUS] more: the one XP bonus there is. The tax applies
 * to it too.
 *
 * **A weak day loses XP.** Below the tier's safe line the night takes part of the current level's
 * span ([PenaltyRules.decayFor]), so a level, once reached, can be lost again.
 *
 * **A level costs good days.** [goodDays] is the curve, in good days of [GOOD_DAY_XP]: it runs
 * through 3 at level 1, 7 at level 5, 14 at level 10 and 30 at level 20 (straight lines in
 * between, rounded to a tenth of a day), then one more good day each level after that.
 */
object Leveling {
    /** What a good day (everything judged, done) pays. */
    const val GOOD_DAY_XP = 100

    /** The perfect-day boost: everything done earns this on top. */
    const val PERFECT_BONUS = 20

    /** A strong day: this share done or better. What earns shields. */
    const val STRONG_SHARE = 0.90

    /** The curve's anchors: (level, good days to the next level). */
    private val ANCHORS = listOf(1 to 3.0, 5 to 7.0, 10 to 14.0, 20 to 30.0)

    /** Past the last anchor, each level takes this many more good days than the one before. */
    const val GOOD_DAYS_STEP_AFTER = 1.0

    /** The share of a day done, from the heat count. Null when nothing was judged. */
    fun doneShare(judged: Int, misses: Int, skips: Int): Double? {
        if (judged <= 0) return null
        val missed = Ledger.missThirds(misses, skips).toDouble() / Ledger.SKIPS_PER_MISS
        return ((judged - missed) / judged).coerceIn(0.0, 1.0)
    }

    /** The share of a day that pays XP: a skip counts as not done. Null when nothing was judged. */
    fun paidShare(judged: Int, misses: Int, skips: Int): Double? {
        if (judged <= 0) return null
        return ((judged - misses - skips).toDouble() / judged).coerceIn(0.0, 1.0)
    }

    /** Whether a day with [doneShare] done earns the perfect-day boost. */
    fun isPerfectShare(doneShare: Double?): Boolean = doneShare != null && doneShare >= 1.0 - 1e-9

    /** XP a day with [doneShare] done earns before the heat tax: the share of a good day, plus the boost at 100%. */
    fun dayXp(doneShare: Double?): Long {
        if (doneShare == null) return 0
        return (GOOD_DAY_XP * doneShare).roundToLong() + if (isPerfectShare(doneShare)) PERFECT_BONUS else 0
    }

    /** Good days from [level] to the next level: 3 at level 1, 7 at 5, 14 at 10, 30 at 20, +1 a level after. */
    fun goodDays(level: Int): Double {
        require(level >= 1)
        val (lastLevel, lastDays) = ANCHORS.last()
        if (level >= lastLevel) return lastDays + GOOD_DAYS_STEP_AFTER * (level - lastLevel)
        val hi = ANCHORS.indexOfFirst { it.first >= level }
        val (l1, d1) = ANCHORS[maxOf(hi - 1, 0)]
        val (l2, d2) = ANCHORS[hi]
        val raw = if (l2 == l1) d2 else d1 + (d2 - d1) * (level - l1) / (l2 - l1)
        return floor(raw * 10 + 0.5) / 10
    }

    /** XP needed to go from [level] to level + 1: [goodDays] good days. */
    fun xpToNext(level: Int): Long = (goodDays(level) * GOOD_DAY_XP).roundToLong()

    /** Total XP needed to reach [level] from zero. */
    fun totalXpFor(level: Int): Long {
        require(level >= 1)
        var total = 0L
        for (l in 1 until level) total += xpToNext(l)
        return total
    }

    /** Good days to go from zero to [level]. */
    fun goodDaysTo(level: Int): Double = totalXpFor(level).toDouble() / GOOD_DAY_XP

    data class Progress(val level: Int, val xpIntoLevel: Long, val xpForLevel: Long) {
        val fraction: Float get() = if (xpForLevel == 0L) 0f else xpIntoLevel.toFloat() / xpForLevel
        val xpToGo: Long get() = (xpForLevel - xpIntoLevel).coerceAtLeast(0)
    }

    fun progressFor(totalXp: Long): Progress {
        var level = 1
        var reached = 0L
        while (true) {
            val step = xpToNext(level)
            if (reached + step > totalXp) break
            reached += step
            level++
        }
        return Progress(level, totalXp - reached, xpToNext(level))
    }

    /**
     * Good days still needed to reach the next level from [totalXp], with [multiplier] taken off
     * by heat. Null when a good day earns nothing.
     */
    fun goodDaysToNext(totalXp: Long, multiplier: Double = 1.0): Double? {
        val perDay = GOOD_DAY_XP * multiplier
        if (perDay <= 0.0) return null
        return progressFor(totalXp).xpToGo / perDay
    }

    /**
     * [days] in words for a phone: "less than a good day", "≈ 1.5 good days", "≈ 4 good days".
     * Halves below three, whole days from there.
     */
    fun goodDaysText(days: Double): String {
        if (days < 0.75) return "less than a good day"
        val shown = if (days < 3) (days * 2).roundToInt() / 2.0 else days.roundToInt().toDouble()
        val number = if (shown % 1.0 == 0.0) shown.toInt().toString() else shown.toString()
        return "≈ $number good day" + if (shown == 1.0) "" else "s"
    }

    /** "1", "2.5", "14": a good-days figure without a trailing ".0". */
    fun daysNumber(days: Double): String =
        if (days % 1.0 == 0.0) days.toInt().toString() else "%.1f".format(days)
}
