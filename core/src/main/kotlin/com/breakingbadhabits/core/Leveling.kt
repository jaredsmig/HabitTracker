package com.breakingbadhabits.core

import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * XP and levels, in one rule each.
 *
 * **XP means quests done.** Every finished quest pays [XP_PER_QUEST], whatever it is, whatever
 * its streak, on time or as a make-up. A quest that counts more than once a day (Brush teeth
 * 0/2) pays its share per unit: `20 × units ÷ target`, rounded, so the whole day still pays 20.
 * Nothing else pays XP except a milestone's one-off reward (see [Milestones]). Heat taxes what
 * quests pay ([PenaltyRules.xpMultiplier]); Classic's nightly drain takes some back
 * ([PenaltyRules.xpDrain]).
 *
 * **A level costs good days.** A good day is every quest due that day done. The curve is sized
 * for about [TYPICAL_QUESTS] quests a day, so one good day is [GOOD_DAY_XP] XP. Level 1 takes one
 * good day, each level after it a third of a good day more, and from level 19 on every level
 * takes a week of good days ([MAX_GOOD_DAYS]).
 *
 * Why a fixed size and not one that follows how many quests you have: the replay recomputes
 * every day from the current quest list, and that list isn't versioned. Archiving a quest or
 * changing its schedule rewrites the past, so a curve sized from the quest load would move
 * levels already reached. A fixed curve means a level, once reached, is only ever lost to
 * Classic's drain. The Player screen still says what a good day is worth for *your* list.
 */
object Leveling {
    /** What one finished quest pays. */
    const val XP_PER_QUEST = 20

    /** The daily quest load the curve is sized for. */
    const val TYPICAL_QUESTS = 15

    /** One good day at [TYPICAL_QUESTS] quests: every one of them done. */
    const val GOOD_DAY_XP = XP_PER_QUEST * TYPICAL_QUESTS // 300

    /** Each level costs this much more than the one before: a third of a good day. */
    const val XP_STEP_PER_LEVEL = GOOD_DAY_XP / 3 // 100

    /** The most good days any one level takes: a week. */
    const val MAX_GOOD_DAYS = 7

    /**
     * XP a quest earns for [progress] units when a day asks for [target] of them:
     * `XP_PER_QUEST × progress ÷ target`, rounded half up. A quest owed twice (snoozed from
     * yesterday) can earn up to twice [XP_PER_QUEST].
     */
    fun questXp(progress: Int, target: Int): Long {
        require(target >= 1)
        if (progress <= 0) return 0
        val twice = 2L * XP_PER_QUEST * progress
        return (twice + target) / (2L * target)
    }

    /** XP needed to go from [level] to level + 1: one good day, a third more each level, up to a week. */
    fun xpToNext(level: Int): Long {
        require(level >= 1)
        return minOf(GOOD_DAY_XP + XP_STEP_PER_LEVEL * (level - 1L), MAX_GOOD_DAYS.toLong() * GOOD_DAY_XP)
    }

    /** The level from which every level takes [MAX_GOOD_DAYS] good days (19). */
    val FLAT_FROM_LEVEL: Int = 1 + (MAX_GOOD_DAYS * GOOD_DAY_XP - GOOD_DAY_XP) / XP_STEP_PER_LEVEL

    /** Total XP needed to reach [level] from zero. */
    fun totalXpFor(level: Int): Long {
        require(level >= 1)
        val n = (level - 1).toLong()
        // Rising part: Σ_{l=1}^{k} (300 + 100(l−1)) = 300k + 50k(k−1), then a flat week a level.
        val rising = minOf(n, FLAT_FROM_LEVEL - 1L)
        val flat = n - rising
        return GOOD_DAY_XP * rising + XP_STEP_PER_LEVEL * rising * (rising - 1) / 2 +
            flat * MAX_GOOD_DAYS * GOOD_DAY_XP
    }

    /** [xpToNext] in good days: 1 at level 1, 4 at level 10, 7 from level 19. */
    fun goodDaysFor(level: Int): Double = xpToNext(level).toDouble() / GOOD_DAY_XP

    data class Progress(val level: Int, val xpIntoLevel: Long, val xpForLevel: Long) {
        val fraction: Float get() = if (xpForLevel == 0L) 0f else xpIntoLevel.toFloat() / xpForLevel
        val xpToGo: Long get() = (xpForLevel - xpIntoLevel).coerceAtLeast(0)
    }

    fun progressFor(totalXp: Long): Progress {
        var level = 1
        while (totalXpFor(level + 1) <= totalXp) level++
        return Progress(level, totalXp - totalXpFor(level), xpToNext(level))
    }

    /**
     * XP a good day of [habits] pays, on average: every quest due on a typical day, done. Daily
     * quests count once, fixed weekdays by how many days a week they fall on, N a week as N÷7,
     * N a month as N÷30. One-offs and archived quests don't count. For explaining the pace;
     * levels never depend on it.
     */
    fun goodDayXpFor(habits: List<Habit>): Long {
        val perDay = habits.filter { !it.archived }.sumOf { h ->
            when (val s = h.schedule) {
                Schedule.Daily -> 1.0
                is Schedule.Weekly -> s.days.size / 7.0
                is Schedule.TimesPerWeek -> s.times / 7.0
                is Schedule.TimesPerMonth -> s.times / 30.0
                Schedule.UntilDone -> 0.0
            }
        }
        return (perDay * XP_PER_QUEST).roundToLong()
    }

    /** About how many quests a day [goodDayXp] is: for "your list is about 13 quests a day". */
    fun questsPerDay(goodDayXp: Long): Int = (goodDayXp.toDouble() / XP_PER_QUEST).roundToInt()

    /**
     * Good days still needed to reach the next level from [totalXp], at [goodDayXp] a good day
     * and with [multiplier] taken off by heat. Null when a good day earns nothing.
     */
    fun goodDaysToNext(totalXp: Long, goodDayXp: Long, multiplier: Double = 1.0): Double? {
        val perDay = goodDayXp * multiplier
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
}
