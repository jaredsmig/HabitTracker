package com.breakingbadhabits.core

/**
 * XP and levels. The curve is tuned so that doing most of a ~20-habit day (≈400 XP) puts the
 * hat on (level 15) in about two weeks and reaches the top rank in four to five months.
 */
object Leveling {
    /** Per unit of progress ("1 of 2" brushes is one unit). */
    const val XP_PER_UNIT = 10

    /** Extra for finishing a habit's whole target that day. */
    const val XP_HABIT_COMPLETE = 15

    /** Extra for a day where every due habit got done. */
    const val XP_PERFECT_DAY = 50

    /** XP needed to go from [level] to level + 1. */
    fun xpToNext(level: Int): Long {
        require(level >= 1)
        return 150L + 40L * (level - 1)
    }

    /** Total XP needed to reach [level] from zero. */
    fun totalXpFor(level: Int): Long {
        require(level >= 1)
        val n = (level - 1).toLong()
        // Σ_{l=1}^{n} (150 + 40(l-1)) = 150n + 20n(n-1)
        return 150L * n + 20L * n * (n - 1)
    }

    data class Progress(val level: Int, val xpIntoLevel: Long, val xpForLevel: Long) {
        val fraction: Float get() = if (xpForLevel == 0L) 0f else xpIntoLevel.toFloat() / xpForLevel
    }

    fun progressFor(totalXp: Long): Progress {
        var level = 1
        while (totalXpFor(level + 1) <= totalXp) level++
        return Progress(level, totalXp - totalXpFor(level), xpToNext(level))
    }

    /** A streak multiplier: +5% per consecutive day, capped at +50%. */
    fun streakMultiplier(streak: Int): Double = 1.0 + 0.05 * streak.coerceIn(0, 10)
}
