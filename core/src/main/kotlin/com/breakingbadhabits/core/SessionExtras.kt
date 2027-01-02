package com.breakingbadhabits.core

/**
 * What goes around the lifts in a workout the coach laid out: the warm-up before the first set,
 * then the cardio finisher and the cool-down after the last. Worked out from the lifts in the
 * workout as it stands (so a swapped lift gets its own warm-up), never stored.
 */
data class SessionExtras(val warmUp: List<String>, val cardio: String, val stretch: String) {
    companion object {
        /**
         * [lifts] are the workout's exercises in order with the weight of their first set (0 or
         * null when none). Ab moves don't shape the warm-up or the stretch. [day] is the plan
         * day's letter, which picks the finisher the way the plan does; null for a one-off.
         */
        fun of(lifts: List<Pair<LibraryExercise, Double?>>, setup: CoachSetup, day: String?, block: Int = 0): SessionExtras? {
            val main = lifts.filter { (e, _) -> e.muscle != MuscleGroup.CORE }.map { (e, w) ->
                val pattern = QuickWorkout.patternOf(e.id)?.takeIf { it != Pattern.CORE } ?: QuickWorkout.patternGuess(e)
                PlanLift(e, pattern, Coach.rangeFor(e), LiftTarget(w?.takeIf { it > 0 }, emptyList(), Verdict.NEW, ""))
            }
            if (main.isEmpty()) return null
            val index = day?.let { Coach.LETTERS.indexOf(it) }?.takeIf { it >= 0 } ?: 0
            return SessionExtras(
                warmUp = Coach.warmUpFor(main, setup),
                cardio = Coach.cardio(setup.minutes, index + block),
                stretch = Coach.stretch(main),
            )
        }
    }
}
