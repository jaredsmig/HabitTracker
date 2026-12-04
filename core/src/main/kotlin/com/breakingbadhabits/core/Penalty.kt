package com.breakingbadhabits.core

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * How hard the game is: one setting that decides what a bad day costs and the ways back from one.
 * Every tier earns XP the same way and climbs the same curve ([Leveling]); only the losses (heat,
 * its XP tax, the XP a weak day loses) and the safety nets (shields, redemption, excused data)
 * differ. It replaces the old Forgiving / Classic penalty style: a stored FORGIVING (or nothing)
 * reads as [COOK], CLASSIC as [KNOCKS] ([fromPenaltyStyle]).
 *
 * The whole history replays under the tier chosen now, so switching tier re-judges the past the
 * same way switching penalty style did: shields start at [PenaltyRules.startShields] on the first
 * day of tracking, whatever tier was set back then.
 */
enum class Difficulty(val emoji: String, val label: String, val kind: String) {
    TEACHER("🧪", "Chemistry Teacher", "gentle"),
    COOK("⚗️", "The Cook", "the default"),
    KNOCKS("🎩", "The One Who Knocks", "hardened"),
    ;

    val rules: PenaltyRules
        get() = when (this) {
            TEACHER -> PenaltyRules.TEACHER
            COOK -> PenaltyRules.COOK
            KNOCKS -> PenaltyRules.KNOCKS
        }

    /** "🧪 Chemistry Teacher" */
    val title: String get() = "$emoji $label"

    /** The one-liner Settings shows, every number taken from [rules]. */
    val blurb: String get() = rules.summary

    companion object {
        val DEFAULT = COOK

        fun of(name: String?): Difficulty? = entries.firstOrNull { it.name == name }

        /** The old penalty style setting: CLASSIC becomes [KNOCKS]; FORGIVING or nothing, [COOK]. */
        fun fromPenaltyStyle(old: String?): Difficulty = if (old == "CLASSIC") KNOCKS else COOK
    }
}

/**
 * The numbers behind a [Difficulty]. Misses and skips build the same heat in every tier; what
 * differs is how hard heat bites, how much XP a weak day loses, and how many ways back there are.
 *
 * The gentler tiers follow the evidence on streaks: a broken streak is where people quit, the
 * damage shrinks when it can be repaired, and punishing a miss the user could not have prevented
 * (a sync that never delivered) is the fastest way to lose their trust.
 */
data class PenaltyRules(
    val difficulty: Difficulty,
    /** XP multiplier while Hot and while Wanted. */
    val hotMultiplier: Double,
    val wantedMultiplier: Double,
    /** Heat that fades at the end of every finished day, whatever happened in it. */
    val dailyDecay: Int,
    /** A missed auto quest is not a miss on a day its source reported nothing. */
    val excuseMissingData: Boolean,
    /** The most shields held at once. 0: no shields at all. */
    val maxShields: Int,
    /** Shields held on the first day of tracking. */
    val startShields: Int,
    /** Strong days a shield takes ([Leveling.STRONG_SHARE] or better done). */
    val strongDaysPerShield: Int,
    /**
     * How those strong days are counted: in a window of this many finished days (rolling: the
     * last N non-paused days since the last shield), or, when null, in a row.
     */
    val shieldWindow: Int?,
    /** At or above [redemptionFromHeat], a day offers a redemption quest. */
    val redemption: Boolean,
    val redemptionFromHeat: Int,
    /** Share of the day's quests (snoozed ones aside) to finish that day, rounded up. */
    val redemptionShare: Double,
    /** Extra heat burned at day end when it is met. */
    val redemptionCool: Int,
    /** A blank day (nothing done) loses this share of the current level's XP span. */
    val decayShare: Double,
    /**
     * The safe line: a day with at least this share done loses nothing. Below it the loss grows
     * in a straight line to [decayShare] of the span on a blank day. Also the line below which a
     * shield is spent.
     */
    val safeShare: Double,
) {
    val shields: Boolean get() = maxShields > 0

    fun xpMultiplier(level: HeatLevel): Double = when (level) {
        HeatLevel.COLD, HeatLevel.WARM -> 1.0
        HeatLevel.HOT -> hotMultiplier
        HeatLevel.WANTED -> wantedMultiplier
    }

    /** The XP tax at [level] as a whole percent: 25 for a 0.75 multiplier. */
    fun taxPercent(level: HeatLevel): Int = ((1.0 - xpMultiplier(level)) * 100).roundToInt()

    /**
     * Quests a redemption quest asks for: [redemptionShare] of the day's [quests] (snoozed ones
     * aside), rounded up, but never more than the [open] ones left to do, and at least one.
     */
    fun redemptionNeeded(quests: Int, open: Int): Int =
        ceil(quests * redemptionShare - 1e-9).toInt().coerceAtMost(open).coerceAtLeast(1)

    /** The redemption ask in words: "half the day's quests". */
    val redemptionAsk: String
        get() = if (abs(redemptionShare - 0.5) < 1e-9) "half the day's quests" else "${pct(redemptionShare)} of the day's quests"

    /** The level's one-liner, with the tax that applies under these rules. */
    fun blurb(level: HeatLevel): String {
        val tax = taxPercent(level)
        return if (tax <= 0) level.blurb else "${level.blurb} XP −$tax% until you cool off."
    }

    /** The share of the span a day with [doneShare] done loses: 0 at or above [safeShare]. */
    fun decayFraction(doneShare: Double): Double =
        decayShare * ((safeShare - doneShare) / safeShare).coerceIn(0.0, 1.0)

    /**
     * XP lost to missed days at the end of a day with [doneShare] done, with [totalXp] banked:
     * [decayFraction] of the span of the level [totalXp] is in, rounded, never more than there is.
     * Levels come from total XP, so a loss can take you down a level.
     */
    fun decayFor(doneShare: Double, totalXp: Long): Long {
        val fraction = decayFraction(doneShare)
        if (fraction <= 0.0 || totalXp <= 0) return 0
        val span = Leveling.xpToNext(Leveling.progressFor(totalXp).level)
        return (span * fraction).roundToLong().coerceIn(0, totalXp)
    }

    /** "every 5 strong days in a window of 7", "7 strong days in a row", or null. */
    val shieldRule: String?
        get() = when {
            !shields -> null
            shieldWindow != null -> "$strongDaysPerShield strong days out of the last $shieldWindow"
            else -> "$strongDaysPerShield strong days in a row"
        }

    /**
     * The shield chip: "🛡 1 · 4 of last 7 strong" (a window), "🛡 0 · 4/7 in a row", or
     * "🛡 2 · full". Null in a tier without shields.
     */
    fun shieldChip(held: Int, progress: Int): String? {
        if (!shields) return null
        val toward = when {
            held >= maxShields -> "full"
            shieldWindow != null -> "$progress of last $shieldWindow strong"
            else -> "$progress/$strongDaysPerShield in a row"
        }
        return "🛡 $held · $toward"
    }

    private fun pct(share: Double) = "${(share * 100).roundToInt()}%"

    private fun fraction(share: Double): String = when ((1 / share).roundToInt()) {
        2 -> "½"
        3 -> "⅓"
        4 -> "¼"
        else -> pct(share)
    }

    /** What a blank day costs, in words: "a blank day loses ⅓ of a level, 75%+ done loses nothing". */
    val decaySummary: String
        get() = "a blank day loses ${fraction(decayShare)} of a level; ${pct(safeShare)} done or better loses nothing"

    /** The tier's line in Settings, every number from the fields above. */
    val summary: String
        get() = listOf(
            decaySummary.replaceFirstChar { it.uppercase() },
            "heat tax −${taxPercent(HeatLevel.HOT)}% Hot, −${taxPercent(HeatLevel.WANTED)}% Wanted",
            if (shields) "shields: one per $shieldRule, hold $maxShields" +
                (if (startShields > 0) ", start with $startShields" else "") else "no shields",
            if (redemption) "a redemption quest when hot" else null,
            if (excuseMissingData) "no blame when your phone sends nothing" else "missing data counts as a miss",
        ).filterNotNull().joinToString(" · ") + "."

    companion object {
        /** Gentle: forgiving heat, two shields, and only a quarter of a level lost on a blank day. */
        val TEACHER = PenaltyRules(
            difficulty = Difficulty.TEACHER,
            hotMultiplier = 0.90, wantedMultiplier = 0.75,
            dailyDecay = 2,
            excuseMissingData = true,
            maxShields = 2, startShields = 1, strongDaysPerShield = 5, shieldWindow = 7,
            redemption = true, redemptionFromHeat = 50, redemptionShare = 0.5, redemptionCool = 20,
            decayShare = 1.0 / 4, safeShare = 0.60,
        )

        /** The default: forgiving heat, one shield for a week of strong days in a row. */
        val COOK = PenaltyRules(
            difficulty = Difficulty.COOK,
            hotMultiplier = 0.90, wantedMultiplier = 0.75,
            dailyDecay = 2,
            excuseMissingData = true,
            maxShields = 1, startShields = 0, strongDaysPerShield = 7, shieldWindow = null,
            redemption = true, redemptionFromHeat = 50, redemptionShare = 0.5, redemptionCool = 20,
            decayShare = 1.0 / 3, safeShare = 0.75,
        )

        /** Hardened: classic heat (no fade, no shields, no redemption, no excuses) and a heavier tax. */
        val KNOCKS = PenaltyRules(
            difficulty = Difficulty.KNOCKS,
            hotMultiplier = 0.75, wantedMultiplier = 0.50,
            dailyDecay = 0,
            excuseMissingData = false,
            maxShields = 0, startShields = 0, strongDaysPerShield = 0, shieldWindow = null,
            redemption = false, redemptionFromHeat = 50, redemptionShare = 0.5, redemptionCool = 0,
            decayShare = 1.0 / 2, safeShare = 0.90,
        )

        fun of(difficulty: Difficulty): PenaltyRules = difficulty.rules
    }
}

/** A day's redemption quest: finish [needed] quests today to burn [coolsBy] extra heat. */
data class Redemption(val needed: Int, val done: Int, val coolsBy: Int) {
    val met: Boolean get() = done >= needed
}

/**
 * Pause mode: days the owner marked as off (sick, travelling). A paused day is not judged: no
 * heat either way, no streak broken, no perfect day. Quests can still be checked for XP.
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

    /**
     * Ending a pause: the run covering today (today through [until]) goes. Past days stay, as
     * history, and so does a separate pause planned for later (a gap of at least one day).
     */
    fun resume(paused: Set<LocalDate>, today: LocalDate): Set<LocalDate> {
        val end = until(paused, today) ?: return paused.toCollection(LinkedHashSet())
        return paused.filterTo(LinkedHashSet()) { it.isBefore(today) || it.isAfter(end) }
    }

    /**
     * Pausing or unpausing one day ahead of time, from the Coming up sheet. Only days after
     * [today] can be changed here: past days are history, and today has its own switch.
     */
    fun planDay(paused: Set<LocalDate>, date: LocalDate, pause: Boolean, today: LocalDate): Set<LocalDate> {
        if (!date.isAfter(today)) return paused.toCollection(LinkedHashSet())
        return LinkedHashSet(paused).apply { if (pause) add(date) else remove(date) }
    }
}
