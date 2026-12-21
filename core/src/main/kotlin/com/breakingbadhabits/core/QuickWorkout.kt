package com.breakingbadhabits.core

import java.time.LocalDate

/** What a one-off workout works. */
enum class Focus(val label: String) {
    FULL("Full body"),
    UPPER("Upper body"),
    LOWER("Legs"),
    PUSH("Push"),
    PULL("Pull"),
    ABS("Abs"),
}

/**
 * A workout for one day, outside the plan, like Liftoff's "Generate workout" (asked for by the
 * owner, Dec 2026). Nothing is stored: it is built from the coach setup (gear, owned weights)
 * and the logged workouts, and weights come from the same rules as the plan
 * ([Progression.next], [Coach.startWeight]). It is logged as a coach workout with day "Q", so
 * Easy / Right / Hard and its weights feed the coach, but it never ticks off a plan day.
 *
 * - Length sets how many lifts: 30 min 3, 45 min 4, 60 min 5, plus one ab move when abs are on
 *   (not for the Abs focus, which is all abs).
 * - Full body picks one lower, one push and one pull, each the movement you trained longest
 *   ago (squat or hinge, flat or overhead press, row or vertical pull); more lifts add the
 *   other movements, freshest first.
 * - Upper, legs, push and pull use their main movements, then extras for that focus (raises,
 *   curls, triceps work, lunges, calves).
 * - [seed] picks other lifts of the same kind (the Shuffle button). [swaps] holds Swap for
 *   similar taps per slot.
 */
object QuickWorkout {
    const val LETTER = "Q"
    private const val NAME_HINT = "quick"

    fun liftCount(minutes: Int): Int = when {
        minutes <= 30 -> 3
        minutes >= 60 -> 5
        else -> 4
    }

    private fun o(id: Long, vararg needs: Coach.Need) = Coach.Option(id, needs.toSet())
    private val DUMBBELLS = Coach.Need.DUMBBELLS
    private val CABLES = Coach.Need.CABLES

    private val extras: Map<Focus, List<Coach.Option>> = run {
        mapOf(
            Focus.UPPER to listOf(o(32, DUMBBELLS), o(40, DUMBBELLS), o(48, DUMBBELLS), o(46, CABLES), o(44, CABLES)),
            Focus.PUSH to listOf(o(32, DUMBBELLS), o(48, DUMBBELLS), o(52, DUMBBELLS), o(46, CABLES), o(33, CABLES), o(10)),
            Focus.PULL to listOf(o(40, DUMBBELLS), o(35, DUMBBELLS), o(41, DUMBBELLS), o(37, CABLES), o(44, CABLES), o(93)),
            Focus.LOWER to listOf(o(62, DUMBBELLS), o(77, DUMBBELLS), o(60, CABLES), o(71), o(90)),
        )
    }

    /** The day a lift of [pattern] was last done, or null if never. */
    fun lastTrained(pattern: Pattern, newestFirst: List<CoachWorkout>): LocalDate? {
        val ids = Coach.catalog.getValue(pattern).map { it.id }.toSet()
        return newestFirst.firstOrNull { w -> w.sets.any { it.counts && it.exerciseId in ids } }?.date
    }

    /** Of two movements, the one trained longest ago (never beats any day). */
    private fun fresher(a: Pattern, b: Pattern, newestFirst: List<CoachWorkout>): Pattern {
        val da = lastTrained(a, newestFirst)
        val db = lastTrained(b, newestFirst)
        return when {
            da == null -> a
            db == null -> b
            db < da -> b
            else -> a
        }
    }

    /** The main movements of a focus, in order; extras fill the rest. */
    fun patterns(focus: Focus, newestFirst: List<CoachWorkout>): List<Pattern> = when (focus) {
        Focus.FULL -> {
            val pairs = listOf(Pattern.SQUAT to Pattern.HINGE, Pattern.PUSH_H to Pattern.PUSH_V, Pattern.PULL_H to Pattern.PULL_V)
            val first = pairs.map { (a, b) -> fresher(a, b, newestFirst) }
            val second = pairs.map { (a, b) -> if (first.contains(a)) b else a }
                .sortedBy { lastTrained(it, newestFirst) ?: LocalDate.MIN }
            first + second
        }
        Focus.UPPER -> listOf(Pattern.PUSH_H, Pattern.PULL_H, Pattern.PUSH_V, Pattern.PULL_V)
        Focus.LOWER -> listOf(Pattern.SQUAT, Pattern.HINGE)
        Focus.PUSH -> listOf(Pattern.PUSH_H, Pattern.PUSH_V)
        Focus.PULL -> listOf(Pattern.PULL_V, Pattern.PULL_H)
        Focus.ABS -> List(5) { Pattern.CORE }
    }

    /** One slot of the workout: a movement (or null for an extra) and the lifts that fit it, best first. */
    data class Slot(val pattern: Pattern?, val options: List<LibraryExercise>)

    fun slots(setup: CoachSetup, focus: Focus, minutes: Int, newestFirst: List<CoachWorkout>): List<Slot> {
        val count = liftCount(minutes)
        val main = patterns(focus, newestFirst).mapNotNull { wanted ->
            val p = when {
                Coach.candidates(wanted, setup).isNotEmpty() -> wanted
                wanted.sibling?.let { Coach.candidates(it, setup).isNotEmpty() } == true -> wanted.sibling
                else -> null
            } ?: return@mapNotNull null
            Slot(p, Coach.candidates(p, setup))
        }
        val extra = extras[focus].orEmpty()
            .filter { opt -> opt.id !in setup.avoid && opt.needs.all { Coach.has(setup, it) } }
            .mapNotNull { Coach.byId[it.id] }
        val slots = (main + extra.map { Slot(null, listOf(it) + extra.filter { e -> e != it }) }).take(count)
        val abs = if (setup.core && focus != Focus.ABS) {
            Coach.candidates(Pattern.CORE, setup).takeIf { it.isNotEmpty() }?.let { listOf(Slot(Pattern.CORE, it)) }
        } else null
        return slots + abs.orEmpty()
    }

    /**
     * The workout. Each slot takes the lift at ([seed] + its swaps) in its list, skipping lifts
     * already in the workout, so two slots of one movement get two different lifts.
     */
    fun build(
        setup: CoachSetup, focus: Focus, minutes: Int, workouts: List<CoachWorkout>,
        seed: Int = 0, swaps: Map<Int, Int> = emptyMap(),
        /** Lifts picked from the swap list, by slot: these win over the slot's own list. */
        picked: Map<Int, Long> = emptyMap(),
    ): PlanDay {
        val newestFirst = workouts.sortedByDescending { it.startedAt }
        val sets = Coach.setsFor(minutes)
        val used = mutableSetOf<Long>()
        val lifts = slots(setup, focus, minutes, newestFirst).mapIndexedNotNull { i, slot ->
            val n = slot.options.size
            if (n == 0) return@mapIndexedNotNull null
            val start = seed + (swaps[i] ?: 0)
            val chosen = picked[i]?.let { Coach.byId[it] }?.takeIf { it.id !in used }
            val pick = chosen ?: (0 until n).map { slot.options[(start + it).mod(n)] }.firstOrNull { it.id !in used }
                ?: return@mapIndexedNotNull null
            used += pick.id
            planLift(pick, slot.pattern, if (slot.pattern == Pattern.CORE && focus != Focus.ABS) Coach.CORE_SETS else sets, setup, newestFirst)
        }
        val main = lifts.filter { it.pattern != Pattern.CORE || focus == Focus.ABS }
        val core = lifts - main.toSet()
        return PlanDay(
            letter = LETTER,
            warmUp = Coach.warmUpFor(main, setup),
            lifts = main,
            cardio = Coach.cardio(minutes, seed),
            core = core,
            stretch = Coach.stretch(main),
            restSeconds = Coach.restFor(minutes),
            done = false,
        )
    }

    /** The movement a lift belongs to in the coach's lists, if any. */
    fun patternOf(exerciseId: Long): Pattern? =
        Coach.catalog.entries.firstOrNull { (_, opts) -> opts.any { it.id == exerciseId } }?.key

    /** What to aim for on [ex] today: the plan's rules, for any lift (used by Swap for similar too). */
    fun planLift(ex: LibraryExercise, pattern: Pattern?, count: Int, setup: CoachSetup, newestFirst: List<CoachWorkout>): PlanLift {
        val range = Coach.rangeFor(ex)
        val start = if (pattern != null) Coach.startWeight(ex, pattern, setup, newestFirst)
        else Coach.startWeights[ex.id]?.takeIf { setup.weightsFor(ex.equipment).isNotEmpty() }?.let { setup.atOrBelow(ex.equipment, it) }
        val target = Progression.next(Coach.sessionsOf(ex.id, newestFirst), range, count, setup, ex.equipment, false, start)
        return PlanLift(ex, pattern ?: Pattern.CORE.takeIf { ex.muscle == MuscleGroup.CORE } ?: patternGuess(ex), range, target)
    }

    /** Extras have no movement of their own; this is only used to label and warm them up. */
    internal fun patternGuess(ex: LibraryExercise): Pattern = when (ex.muscle) {
        MuscleGroup.QUADS, MuscleGroup.CALVES -> Pattern.SQUAT
        MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES -> Pattern.HINGE
        MuscleGroup.BACK, MuscleGroup.BICEPS, MuscleGroup.FOREARMS -> Pattern.PULL_H
        MuscleGroup.SHOULDERS -> Pattern.PUSH_V
        else -> Pattern.PUSH_H
    }

    private const val CLOSE_MAX = 8
    private const val GOOD_MAX = 8
    private const val LOOSE_MAX = 6

    /** How close a swap is to the lift it replaces. */
    enum class Fit(val label: String) {
        CLOSE("Closest match"),
        GOOD("Also good"),
        LOOSE("Loose fit"),
    }

    /** One choice in the swap list, with why it is there. */
    data class SwapOption(val exercise: LibraryExercise, val fit: Fit, val reason: String)

    /** Muscles near enough to stand in for each other when nothing closer fits. */
    private val related: Map<MuscleGroup, List<MuscleGroup>> = mapOf(
        MuscleGroup.CHEST to listOf(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
        MuscleGroup.SHOULDERS to listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
        MuscleGroup.TRICEPS to listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
        MuscleGroup.BACK to listOf(MuscleGroup.BICEPS, MuscleGroup.SHOULDERS),
        MuscleGroup.BICEPS to listOf(MuscleGroup.BACK, MuscleGroup.FOREARMS),
        MuscleGroup.FOREARMS to listOf(MuscleGroup.BICEPS, MuscleGroup.BACK),
        MuscleGroup.QUADS to listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
        MuscleGroup.HAMSTRINGS to listOf(MuscleGroup.GLUTES, MuscleGroup.QUADS),
        MuscleGroup.GLUTES to listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.QUADS),
        MuscleGroup.CALVES to listOf(MuscleGroup.QUADS),
        MuscleGroup.CORE to listOf(MuscleGroup.FULL_BODY),
        MuscleGroup.FULL_BODY to listOf(MuscleGroup.QUADS, MuscleGroup.CORE),
    )

    /**
     * Everything that could stand in for [exerciseId] with this gear, closest first (asked for
     * by the owner: suggestions, and loose ones rather than none):
     * - Closest: the same movement in the coach's lists, bodyweight ones included.
     * - Also good: the other angle of that movement (overhead for flat, row for pull-down), then
     *   any library lift for the same muscle.
     * - Loose fit: lifts for the muscles that work alongside it (triceps and shoulders for a press).
     * Never the lift itself or anything in [exclude].
     */
    fun swapOptions(exerciseId: Long, setup: CoachSetup, exclude: Set<Long> = emptySet()): List<SwapOption> {
        val self = Coach.byId[exerciseId]
        val pattern = patternOf(exerciseId)
        val out = LinkedHashMap<Long, SwapOption>()
        fun add(list: List<LibraryExercise>, fit: Fit, reason: (LibraryExercise) -> String) {
            list.filter { it.id != exerciseId && it.id !in exclude && it.id !in out && fits(it, setup) }
                .forEach { out[it.id] = SwapOption(it, fit, reason(it)) }
        }
        fun movement(p: Pattern) = Coach.catalog.getValue(p).filter { it.id !in setup.avoid }.mapNotNull { Coach.byId[it.id] }
        if (pattern != null) add(movement(pattern), Fit.CLOSE) { "Same movement" }
        if (self != null) add(ExerciseLibrary.all.filter { it.muscle == self.muscle && patternOf(it.id) == pattern && pattern != null }, Fit.CLOSE) { "Same movement" }
        // The same move done another way (grip, angle, one arm): same picture, same muscle.
        val motion = ExerciseDemos.motionFor(exerciseId)
        if (self != null && motion != null) {
            add(ExerciseLibrary.all.filter { it.muscle == self.muscle && ExerciseDemos.motionFor(it.id) == motion }, Fit.CLOSE) { "Same move, another way" }
        }
        pattern?.sibling?.let { sib -> add(movement(sib), Fit.GOOD) { "${sib.label}: same muscles, other angle" } }
        if (self != null) {
            add(ExerciseLibrary.all.filter { it.muscle == self.muscle }, Fit.GOOD) { "Works your ${it.muscle.label.lowercase()} too" }
            related[self.muscle].orEmpty().forEach { m ->
                add(ExerciseLibrary.all.filter { it.muscle == m }, Fit.LOOSE) { "Works ${m.label.lowercase()}, which helps here" }
            }
        }
        // Keep the list short enough to scan; "Pick any exercise" has the rest.
        val byFit = out.values.groupBy { it.fit }
        return byFit[Fit.CLOSE].orEmpty().take(CLOSE_MAX) + byFit[Fit.GOOD].orEmpty().take(GOOD_MAX) + byFit[Fit.LOOSE].orEmpty().take(LOOSE_MAX)
    }

    /** Swap options, just the lifts, closest first (Swap for similar in a workout cycles these). */
    fun similar(exerciseId: Long, setup: CoachSetup, exclude: Set<Long> = emptySet()): List<LibraryExercise> =
        swapOptions(exerciseId, setup, exclude).map { it.exercise }

    /** Whether the gear allows a library lift, going by its equipment. */
    fun fits(e: LibraryExercise, setup: CoachSetup): Boolean {
        Coach.catalog.values.flatten().firstOrNull { it.id == e.id }?.let { opt -> return opt.needs.all { Coach.has(setup, it) } }
        if (e.id in NEEDS_STATION) return false
        if (e.id in NEEDS_BENCH && Gear.BENCH !in setup.gear) return false
        return fitsEquipment(e, setup)
    }

    /** Lifts that need a dip station or a bar this app can't know you have. */
    private val NEEDS_STATION = setOf(11L, 51L, 18L, 19L, 80L, 25L, 24L, 9L, 36L, 72L, 141L, 179L)

    /** Lifts done lying or leaning on a bench (a couch or chair won't do). */
    private val NEEDS_BENCH = setOf(
        1L, 2L, 3L, 4L, 5L, 6L, 12L, 43L, 49L, 50L, 67L, 94L,
        103L, 105L, 106L, 108L, 112L, 120L, 122L, 123L, 124L, 126L, 128L, 132L, 137L, 140L, 143L, 144L, 145L, 146L, 147L, 148L, 155L, 159L, 160L, 162L, 163L, 166L, 167L, 170L, 206L, 212L, 214L, 229L, 230L, 246L,
    )

    private fun fitsEquipment(e: LibraryExercise, setup: CoachSetup): Boolean = when (e.equipment) {
        Equipment.BODYWEIGHT -> true
        // Setup has no switch for bands, kettlebells or other kit (like an ab wheel): never assume them.
        Equipment.BAND, Equipment.KETTLEBELL, Equipment.OTHER -> false
        else -> setup.weightsFor(e.equipment).isNotEmpty()
    }

    /** The name a one-off workout is logged under. */
    fun name(focus: Focus): String = "${focus.label} ($NAME_HINT)"
}
