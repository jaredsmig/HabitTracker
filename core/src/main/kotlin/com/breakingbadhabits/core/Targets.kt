package com.breakingbadhabits.core

import kotlin.math.roundToInt

/**
 * A daily target: something measured, not checked off. Health Connect fills it in and it shows as
 * a ring or bar. Hitting one earns bonus XP; missing one costs nothing (no heat, and it can't
 * spoil a perfect day).
 */
enum class TargetKind(val label: String, val unit: String, val atMost: Boolean, val defaultGoal: Int) {
    STEPS("Steps", "steps", false, 10_000),
    CALORIES_MAX("Calories", "kcal", true, 2_200),
    ACTIVE_MINUTES("Active time", "min", false, 30),
    ACTIVE_CALORIES("Activity burn", "kcal", false, 400),
}

data class Target(val kind: TargetKind, val goal: Int, val enabled: Boolean = true) {
    companion object {
        val defaults: List<Target> = listOf(
            Target(TargetKind.STEPS, TargetKind.STEPS.defaultGoal),
            Target(TargetKind.CALORIES_MAX, TargetKind.CALORIES_MAX.defaultGoal),
            Target(TargetKind.ACTIVE_MINUTES, TargetKind.ACTIVE_MINUTES.defaultGoal),
            // Off until the sync shows your phone actually reports it.
            Target(TargetKind.ACTIVE_CALORIES, TargetKind.ACTIVE_CALORIES.defaultGoal, enabled = false),
        )

        /** "STEPS:10000:1;CALORIES_MAX:2200:1" — how the list is kept in settings. */
        fun encode(targets: List<Target>): String =
            targets.joinToString(";") { "${it.kind.name}:${it.goal}:${if (it.enabled) 1 else 0}" }

        /** Unknown or damaged entries are dropped; kinds missing from [text] get their default. */
        fun decode(text: String?): List<Target> {
            val parsed = text.orEmpty().split(';').mapNotNull { part ->
                val bits = part.split(':')
                val kind = TargetKind.entries.firstOrNull { it.name == bits.getOrNull(0) } ?: return@mapNotNull null
                val goal = bits.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                Target(kind, goal, bits.getOrNull(2) != "0")
            }.associateBy { it.kind }
            return defaults.map { parsed[it.kind] ?: it }
        }
    }
}

data class TargetProgress(
    val target: Target,
    /** Null when Health Connect has nothing for this yet. */
    val value: Double?,
    val hit: Boolean,
    /**
     * False while the answer can still change: "at most" targets (calories) are only settled
     * once the day is over.
     */
    val settled: Boolean,
    val xp: Long,
) {
    /** 0..1 for drawing. For an "at most" target this is how much of the allowance is used. */
    val fraction: Float
        get() = ((value ?: 0.0) / target.goal).toFloat().coerceIn(0f, 1f)

    /** Over the limit on an "at most" target. */
    val over: Boolean get() = target.kind.atMost && (value ?: 0.0) > target.goal

    val valueText: String get() = value?.roundToInt()?.let { "%,d".format(it) } ?: "—"
}

object Targets {
    const val XP_PER_TARGET = 30

    /**
     * @param dayOver whether the day has ended. Reaching a "do at least" goal counts the moment
     *   it happens; staying under a limit only counts once the day is over, and only if
     *   something was logged — an empty food diary is not a successful diet.
     */
    fun evaluate(targets: List<Target>, day: HealthDay?, dayOver: Boolean): List<TargetProgress> =
        targets.filter { it.enabled }.map { t ->
            val value: Double? = when (t.kind) {
                TargetKind.STEPS -> day?.steps?.toDouble()
                TargetKind.CALORIES_MAX -> day?.caloriesIn
                TargetKind.ACTIVE_MINUTES -> day?.exerciseMinutes?.takeIf { it > 0 }?.toDouble()
                TargetKind.ACTIVE_CALORIES -> day?.activeCalories
            }
            val hit = when {
                value == null -> false
                t.kind.atMost -> dayOver && value > 0.0 && value <= t.goal
                else -> value >= t.goal
            }
            TargetProgress(t, value, hit, settled = !t.kind.atMost || dayOver, xp = if (hit) XP_PER_TARGET.toLong() else 0L)
        }
}
