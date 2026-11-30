package com.breakingbadhabits.core

import java.time.LocalDate
import kotlin.math.roundToInt

/** Which set of penalty rules is in force. A setting; both are replayable from the same history. */
enum class PenaltyStyle(val label: String, val blurb: String) {
    FORGIVING("Forgiving", "Lighter XP tax, heat fades on its own, shields and a redemption quest"),
    CLASSIC("Classic", "The original rules: full XP tax, no shields, no redemption"),
}

/**
 * The numbers behind heat. Misses and skips cost the same in both styles; what differs is how
 * hard heat bites and how many ways there are back from a bad day.
 *
 * The Forgiving defaults follow the evidence on streaks: a broken streak is where people quit,
 * the damage shrinks when it can be repaired, and punishing a miss the user could not have
 * prevented (a sync that never delivered) is the fastest way to lose their trust.
 */
data class PenaltyRules(
    val style: PenaltyStyle,
    /** XP multiplier while Hot and while Wanted. */
    val hotMultiplier: Double,
    val wantedMultiplier: Double,
    /** Heat that fades at the end of every finished day, whatever happened in it. */
    val dailyDecay: Int,
    /** A missed auto quest is not a miss on a day its source reported nothing. */
    val excuseMissingData: Boolean,
    /** Perfect days earn shields; a shield absorbs one day of misses. */
    val shields: Boolean,
    val perfectDaysPerShield: Int,
    val maxShields: Int,
    /** At or above [redemptionFromHeat], a day offers a redemption quest. */
    val redemption: Boolean,
    val redemptionFromHeat: Int,
    /** Quests to finish that day (fewer if fewer are due). */
    val redemptionQuests: Int,
    /** Extra heat burned at day end when it is met. */
    val redemptionCool: Int,
) {
    fun xpMultiplier(level: HeatLevel): Double = when (level) {
        HeatLevel.COLD, HeatLevel.WARM -> 1.0
        HeatLevel.HOT -> hotMultiplier
        HeatLevel.WANTED -> wantedMultiplier
    }

    /** The XP tax at [level] as a whole percent: 15 for a 0.85 multiplier. */
    fun taxPercent(level: HeatLevel): Int = ((1.0 - xpMultiplier(level)) * 100).roundToInt()

    /** The level's one-liner, with the tax that applies under these rules. */
    fun blurb(level: HeatLevel): String {
        val tax = taxPercent(level)
        return if (tax == 0) level.blurb else "${level.blurb} XP −$tax% until you cool off."
    }

    companion object {
        val CLASSIC = PenaltyRules(
            style = PenaltyStyle.CLASSIC,
            hotMultiplier = HeatLevel.HOT.xpMultiplier,
            wantedMultiplier = HeatLevel.WANTED.xpMultiplier,
            dailyDecay = 0,
            excuseMissingData = false,
            shields = false, perfectDaysPerShield = 3, maxShields = 0,
            redemption = false, redemptionFromHeat = 50, redemptionQuests = 5, redemptionCool = 0,
        )

        val FORGIVING = PenaltyRules(
            style = PenaltyStyle.FORGIVING,
            hotMultiplier = 0.90,
            wantedMultiplier = 0.75,
            dailyDecay = 2,
            excuseMissingData = true,
            shields = true, perfectDaysPerShield = 3, maxShields = 2,
            redemption = true, redemptionFromHeat = 50, redemptionQuests = 5, redemptionCool = 20,
        )

        fun of(style: PenaltyStyle): PenaltyRules = when (style) {
            PenaltyStyle.FORGIVING -> FORGIVING
            PenaltyStyle.CLASSIC -> CLASSIC
        }
    }
}

/** A day's redemption quest: finish [needed] quests today to burn [coolsBy] extra heat. */
data class Redemption(val needed: Int, val done: Int, val coolsBy: Int) {
    val met: Boolean get() = done >= needed
}

/**
 * Pause mode: days the owner marked as off (sick, travelling). A paused day is not judged: no
 * heat either way, no streak broken, no perfect-day bonus. Quests can still be checked for XP.
 */
object Pause {
    /** Every day from [from] to [until], both included. Empty if [until] is before [from]. */
    fun range(from: LocalDate, until: LocalDate): Set<LocalDate> {
        val days = LinkedHashSet<LocalDate>()
        var d = from
        while (!d.isAfter(until)) { days += d; d = d.plusDays(1) }
        return days
    }

    /** The last day of the pause that covers [today], or null if today is not paused. */
    fun until(paused: Set<LocalDate>, today: LocalDate): LocalDate? {
        if (today !in paused) return null
        var d = today
        while (d.plusDays(1) in paused) d = d.plusDays(1)
        return d
    }

    /** Ending a pause: today and every later paused day go; past ones stay, as history. */
    fun resume(paused: Set<LocalDate>, today: LocalDate): Set<LocalDate> =
        paused.filterTo(LinkedHashSet()) { it.isBefore(today) }
}
