package com.breakingbadhabits.core

import java.time.LocalDate

/** Kinds of workout Health Connect can report that a habit might want to match. */
enum class ExerciseKind(val label: String) {
    WALKING("Walking"),
    RUNNING("Running"),
    YOGA("Yoga"),
    PILATES("Pilates"),
    STRENGTH("Strength training"),
    CALISTHENICS("Calisthenics"),
    HIIT("HIIT"),
    CYCLING("Cycling"),
    OTHER("Other workout"),
}

/**
 * One day of what Health Connect knows, already summed up. Null means "nothing recorded", which
 * is different from zero: no weight entry is not a weight of 0.
 */
data class HealthDay(
    val date: LocalDate,
    val steps: Long? = null,
    /** Energy eaten, in kcal — what Cronometer writes as nutrition records. */
    val caloriesIn: Double? = null,
    /** Distinct meals logged (breakfast, lunch, dinner, snack…). */
    val mealsLogged: Int = 0,
    /** The last weigh-in of the day, in pounds. */
    val weightLb: Double? = null,
    val exercises: Set<ExerciseKind> = emptySet(),
    val exerciseMinutes: Long = 0,
    /** Energy burned by activity (not resting), in kcal — Samsung Health's "activity calories". */
    val activeCalories: Double? = null,
)
