package com.breakingbadhabits.core

import kotlin.math.roundToLong

/**
 * A weight typed in by hand on a day without the scale (the weigh-in quest's "No scale? Type
 * your weight"). It completes the quest like a weigh-in and is kept per date apart from Health
 * Connect ([HealthDay.typedWeightLb]); a weigh-in from the scale that day wins ([HealthDay.weighIn]).
 */
object TypedWeight {
    const val MIN_LB = 50.0
    const val MAX_LB = 700.0

    /** "182.4", "182,4" or "182" in pounds, to a tenth; null when it isn't a weight in range. */
    fun parse(text: String): Double? {
        val t = text.trim().removeSuffix("lb").removeSuffix("lbs").trim().replace(',', '.')
        if (t.isEmpty() || t.count { it == '.' } > 1 || t.any { !it.isDigit() && it != '.' }) return null
        val lb = t.toDoubleOrNull() ?: return null
        if (lb < MIN_LB || lb > MAX_LB) return null
        return (lb * 10).roundToLong() / 10.0
    }

    /** The day with [typed] merged in (null leaves it as it was). */
    fun merge(day: HealthDay?, date: java.time.LocalDate, typed: Double?): HealthDay? =
        if (typed == null) day else (day ?: HealthDay(date)).copy(typedWeightLb = typed)
}
