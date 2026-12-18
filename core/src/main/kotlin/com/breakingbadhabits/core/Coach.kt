package com.breakingbadhabits.core

import java.time.LocalDate

/** The movement a main lift trains. Each day has one lower, one push and one pull. */
enum class Pattern(val label: String) {
    SQUAT("Squat"),
    HINGE("Hinge"),
    PUSH_H("Push"),
    PUSH_V("Overhead push"),
    PULL_H("Row"),
    PULL_V("Vertical pull"),
    CORE("Core"),
    ;

    /** The pattern to borrow from when nothing of this one fits the gear. */
    val sibling: Pattern?
        get() = when (this) {
            SQUAT -> HINGE
            HINGE -> SQUAT
            PUSH_H -> PUSH_V
            PUSH_V -> PUSH_H
            PULL_H -> PULL_V
            PULL_V -> PULL_H
            CORE -> null
        }
}

/** A finished workout as the coach reads it: the day it counts for, its plan day letter if any. */
data class CoachWorkout(val startedAt: Long, val date: LocalDate, val day: String?, val sets: List<LiftSet>)

/** One lift on a plan day, with what to aim for. */
data class PlanLift(val exercise: LibraryExercise, val pattern: Pattern, val range: RepRange, val target: LiftTarget)

/** One plan day: warm-up, the main lifts, the cardio finisher, core (some days) and a stretch. */
data class PlanDay(
    val letter: String,
    /** Warm-up moves, in order (see [Coach.warmUpFor]). */
    val warmUp: List<String>,
    val lifts: List<PlanLift>,
    val cardio: String,
    val core: List<PlanLift>,
    val stretch: String,
    val restSeconds: Int,
    val done: Boolean,
) {
    val all: List<PlanLift> get() = lifts + core
}

/**
 * One plan week. [number] counts complete weeks since setup, plus one (a week with missed days
 * is repeated, so it keeps its number). [weekInBlock] is 1 to 5; 5 is the deload.
 */
data class PlanWeek(
    val monday: LocalDate,
    val number: Int,
    val block: Int,
    val weekInBlock: Int,
    val deload: Boolean,
    val days: List<PlanDay>,
) {
    /** The first day not done yet, or null when the week is done. */
    val nextDay: PlanDay? get() = days.firstOrNull { !it.done }
}

/**
 * The coach (approved by the owner, Dec 2026). Nothing about the plan is stored: it is worked
 * out again from the [CoachSetup] and the logged workouts, like the game's replay.
 *
 * - Weeks run Monday to Sunday from the setup's start. A week is complete when every plan day
 *   (A, B, C…) has a finished workout. Only complete weeks move the plan on, so a week with
 *   missed days is repeated.
 * - A block is 4 work weeks and a deload week (every 5th), and keeps the same lifts. The next
 *   block picks new ones where the gear allows. If 2 or more main lifts stalled (3 sessions at
 *   the same weight, reps not up, RIR going down), the week becomes the deload early.
 * - Each day: one lower (squat and hinge alternate), one push (horizontal and overhead
 *   alternate) and one pull (vertical and row alternate), 8–12 reps. Core (12–20 reps, 2 sets)
 *   on every day up to 3 a week, on every other day from 4 a week: 4 to 6 core sets a week.
 * - Session length sets the work: 30 min = 3 sets, 60 s rest, 4 min cardio; 45 = 3 sets, 90 s,
 *   6 min; 60 = 4 sets, 90 s, 8 min.
 */
object Coach {
    val MAIN = RepRange(8, 12)
    val CORE = RepRange(12, 20)
    const val WORK_WEEKS = 4
    const val CORE_SETS = 2
    val LETTERS = listOf("A", "B", "C", "D", "E")

    internal enum class Need { DUMBBELLS, BENCH, BARBELL, PULL_UP_BAR, CABLES }

    internal data class Option(val id: Long, val needs: Set<Need> = emptySet())

    internal fun o(id: Long, vararg needs: Need) = Option(id, needs.toSet())

    /** Candidates per pattern, best first. Ids are [ExerciseLibrary] ids. */
    internal val catalog: Map<Pattern, List<Option>> = mapOf(
        Pattern.SQUAT to listOf(
            o(57, Need.DUMBBELLS), o(61, Need.DUMBBELLS, Need.BENCH), o(62, Need.DUMBBELLS),
            o(63, Need.DUMBBELLS, Need.BENCH), o(55, Need.BARBELL), o(58, Need.CABLES),
            o(89), o(90),
        ),
        Pattern.HINGE to listOf(
            o(66, Need.DUMBBELLS), o(95, Need.DUMBBELLS), o(65, Need.BARBELL), o(70, Need.BARBELL, Need.BENCH),
            o(13, Need.BARBELL), o(68, Need.CABLES), o(71), o(91),
        ),
        Pattern.PUSH_H to listOf(
            o(4, Need.DUMBBELLS, Need.BENCH), o(5, Need.DUMBBELLS, Need.BENCH), o(96, Need.DUMBBELLS),
            o(1, Need.BARBELL, Need.BENCH), o(8, Need.CABLES), o(10),
        ),
        Pattern.PUSH_V to listOf(
            o(29, Need.DUMBBELLS), o(30, Need.DUMBBELLS), o(28, Need.BARBELL), o(31, Need.CABLES), o(92),
        ),
        Pattern.PULL_H to listOf(
            o(17, Need.DUMBBELLS), o(98, Need.DUMBBELLS), o(14, Need.BARBELL), o(21, Need.CABLES),
            o(25, Need.PULL_UP_BAR), o(93),
        ),
        Pattern.PULL_V to listOf(
            o(18, Need.PULL_UP_BAR), o(19, Need.PULL_UP_BAR), o(20, Need.CABLES), o(94, Need.DUMBBELLS, Need.BENCH),
        ),
        Pattern.CORE to listOf(
            o(97), o(79), o(83), o(80, Need.PULL_UP_BAR), o(81, Need.CABLES), o(84),
        ),
    )

    internal val byId = ExerciseLibrary.all.associateBy { it.id }

    /**
     * A safe first weight for each lift that takes weight: per dumbbell for dumbbell lifts, the
     * bar or stack for the rest. They also say how lifts compare (an incline press starts lighter
     * than a flat one), which is how a lift you've logged sets the start of one you haven't.
     */
    internal val startWeights: Map<Long, Double> = mapOf(
        // Squat
        57L to 20.0, 61L to 10.0, 62L to 10.0, 63L to 10.0, 55L to 45.0, 58L to 90.0,
        // Hinge
        66L to 20.0, 95L to 10.0, 65L to 65.0, 70L to 65.0, 13L to 95.0, 68L to 40.0,
        // Push
        4L to 20.0, 5L to 15.0, 96L to 20.0, 1L to 45.0, 8L to 40.0,
        29L to 15.0, 30L to 10.0, 28L to 45.0, 31L to 30.0,
        // Pull
        17L to 20.0, 98L to 10.0, 14L to 65.0, 21L to 50.0, 20L to 50.0, 94L to 15.0,
        // Core
        81L to 40.0,
        // Extras for one-off workouts (QuickWorkout)
        32L to 5.0, 33L to 10.0, 35L to 5.0, 37L to 20.0, 40L to 10.0, 41L to 10.0, 44L to 20.0,
        46L to 30.0, 48L to 10.0, 52L to 5.0, 60L to 40.0, 77L to 15.0,
    )

    /** How much lighter than the estimate a first session starts: start safe, work up. */
    const val START_SAFETY = 0.85

    /**
     * The weight to start [exercise] at when it has never been logged (asked for by the owner,
     * Dec 2026: the coach picks, starting safe). From the newest lift of the same movement you
     * have logged (else the sibling movement): what its best set says you can do for 10, scaled
     * by how the two lifts compare, less 15%. With nothing like it logged, the lift's own safe
     * start. Always rounded down to a weight you own (or your lightest). Null for lifts without
     * weights.
     */
    fun startWeight(exercise: LibraryExercise, pattern: Pattern, setup: CoachSetup, newestFirst: List<CoachWorkout>): Double? {
        val base = startWeights[exercise.id] ?: return null
        if (setup.weightsFor(exercise.equipment).isEmpty()) return null
        val estimate = listOfNotNull(pattern, pattern.sibling).firstNotNullOfOrNull { p ->
            val related = catalog.getValue(p).map { it.id }.filter { it != exercise.id && it in startWeights }.toSet()
            newestFirst.firstNotNullOfOrNull { w ->
                w.sets.filter { it.counts && it.weight > 0 && it.exerciseId in related }
                    .maxByOrNull { Lifting.e1rm(it) }
                    ?.let { best -> Lifting.e1rm(best) / (1 + 10 / 30.0) * base / startWeights.getValue(best.exerciseId) * START_SAFETY }
            }
        }
        return setup.atOrBelow(exercise.equipment, estimate ?: base)
    }

    internal fun has(setup: CoachSetup, need: Need) = when (need) {
        Need.DUMBBELLS -> setup.dumbbells.any { it > 0 }
        Need.BENCH -> Gear.BENCH in setup.gear
        Need.BARBELL -> Gear.BARBELL in setup.gear
        Need.PULL_UP_BAR -> Gear.PULL_UP_BAR in setup.gear
        Need.CABLES -> Gear.CABLES in setup.gear
    }

    /**
     * The lifts the coach may pick for [pattern] with this gear, best first, minus swapped-out
     * ones. Lifts that need no gear at all (bodyweight squats, push-ups) are only a fallback for
     * when nothing with gear fits, so owning dumbbells never rotates you onto them. Core is the
     * exception: most ab exercises need no gear.
     */
    fun candidates(pattern: Pattern, setup: CoachSetup): List<LibraryExercise> {
        val fits = catalog.getValue(pattern).filter { opt -> opt.id !in setup.avoid && opt.needs.all { has(setup, it) } }
        val chosen = if (pattern == Pattern.CORE) fits else fits.filter { it.needs.isNotEmpty() }.ifEmpty { fits }
        return chosen.mapNotNull { byId[it.id] }
    }

    /** The rep range the coach uses for an exercise: core 12–20, everything else 8–12. */
    fun rangeFor(exercise: LibraryExercise): RepRange = if (exercise.muscle == MuscleGroup.CORE) CORE else MAIN

    fun setsFor(minutes: Int): Int = if (minutes >= 60) 4 else 3
    fun restFor(minutes: Int): Int = if (minutes <= 30) 60 else 90
    fun cardioMinutes(minutes: Int): Int = when {
        minutes <= 30 -> 4
        minutes >= 60 -> 8
        else -> 6
    }

    /** Which plan days (0-based) carry the core block. */
    fun coreDays(days: Int): Set<Int> = if (days <= 3) (0 until days).toSet() else (0 until days).filter { it % 2 == 0 }.toSet()

    /** The main patterns of day [index]: lower, push, pull. */
    fun patternsFor(index: Int): List<Pattern> =
        if (index % 2 == 0) listOf(Pattern.SQUAT, Pattern.PUSH_H, Pattern.PULL_V)
        else listOf(Pattern.HINGE, Pattern.PUSH_V, Pattern.PULL_H)

    /**
     * The main lifts of each day for [block]. A pattern used on two days a week gets two
     * different lifts when the gear allows; each new block moves on through the list.
     */
    fun liftsFor(setup: CoachSetup, block: Int): List<List<Pair<LibraryExercise, Pattern>>> {
        // The movement each slot really uses: the one wanted, else its sibling when nothing fits.
        fun actual(wanted: Pattern): Pattern? = when {
            candidates(wanted, setup).isNotEmpty() -> wanted
            wanted.sibling?.let { candidates(it, setup).isNotEmpty() } == true -> wanted.sibling
            else -> null
        }
        val days = (0 until setup.daysPerWeek).map { d -> patternsFor(d).mapNotNull { actual(it) } }
        val perWeek = days.flatten().groupingBy { it }.eachCount()
        // Lifts are placed by their slot in the list as if nothing were swapped out, so swapping
        // one lift changes only that slot: it takes an allowed lift no other slot uses this week.
        val noSwaps = setup.copy(avoid = emptySet())
        val seen = mutableMapOf<Pattern, Int>()
        val placed = days.map { patterns ->
            patterns.map { pattern ->
                val full = candidates(pattern, noSwaps)
                val k = seen.getOrDefault(pattern, 0).also { seen[pattern] = it + 1 }
                Triple(pattern, k, full.getOrNull((block * perWeek.getValue(pattern) + k) % full.size.coerceAtLeast(1)))
            }
        }
        val used = placed.flatten().mapNotNull { (p, _, ex) -> ex?.takeIf { it in candidates(p, setup) }?.id }.toMutableSet()
        return placed.map { slots ->
            slots.map { (pattern, k, ex) ->
                val allowed = candidates(pattern, setup)
                if (ex != null && ex in allowed) return@map ex to pattern
                val pick = allowed.indices.map { allowed[(it + k) % allowed.size] }.firstOrNull { it.id !in used }
                    ?: allowed[k % allowed.size]
                used += pick.id
                pick to pattern
            }
        }
    }

    private fun coreFor(setup: CoachSetup, block: Int, day: Int): LibraryExercise? {
        if (!setup.core || day !in coreDays(setup.daysPerWeek)) return null
        val list = candidates(Pattern.CORE, setup)
        if (list.isEmpty()) return null
        val k = coreDays(setup.daysPerWeek).sorted().indexOf(day)
        return list[(block * coreDays(setup.daysPerWeek).size + k) % list.size]
    }

    /** This week and next, worked out from the setup and every finished workout. */
    fun weeks(setup: CoachSetup, workouts: List<CoachWorkout>, today: LocalDate): List<PlanWeek> {
        val start = CoachSetup.mondayOf(setup.start)
        val thisMonday = maxOf(CoachSetup.mondayOf(today), start)
        val newestFirst = workouts.sortedByDescending { it.startedAt }

        // Each week is judged against the days a week it had (a change doesn't reset the plan).
        fun daysIn(monday: LocalDate) = if (monday == thisMonday) setup.daysPerWeek else setup.daysIn(monday)
        fun doneIn(monday: LocalDate): Set<String> {
            val letters = LETTERS.take(daysIn(monday)).toSet()
            return workouts
                .filter { !it.date.isBefore(monday) && it.date.isBefore(monday.plusDays(7)) }
                // After a start over, days done before it don't count.
                .filter { !it.date.isBefore(setup.start) }
                .mapNotNull { it.day }.filter { it in letters }.toSet()
        }

        fun deloadAt(monday: LocalDate, block: Int, inBlock: Int): Boolean =
            inBlock == WORK_WEEKS || (inBlock in 1 until WORK_WEEKS && stalled(setup, block, newestFirst.filter { it.date.isBefore(monday) }))

        var block = 0
        var inBlock = 0
        var number = 1
        var monday = start
        while (monday.isBefore(thisMonday)) {
            val deload = deloadAt(monday, block, inBlock)
            if (doneIn(monday).size == daysIn(monday)) {
                if (deload) { block++; inBlock = 0 } else inBlock++
                number++
            }
            monday = monday.plusWeeks(1)
        }

        val deloadNow = deloadAt(thisMonday, block, inBlock)
        val current = week(setup, thisMonday, number, block, inBlock, deloadNow, doneIn(thisMonday), newestFirst)
        val (nb, ni) = if (deloadNow) block + 1 to 0 else block to inBlock + 1
        val next = week(setup, thisMonday.plusWeeks(1), number + 1, nb, ni, ni == WORK_WEEKS, emptySet(), newestFirst)
        return listOf(current, next)
    }

    /** Sets of [exerciseId], one list per workout that logged it, newest first. */
    internal fun sessionsOf(exerciseId: Long, newestFirst: List<CoachWorkout>): List<List<LiftSet>> =
        newestFirst.map { w -> w.sets.filter { it.exerciseId == exerciseId && it.counts } }.filter { it.isNotEmpty() }

    private fun week(
        setup: CoachSetup, monday: LocalDate, number: Int, block: Int, inBlock: Int, deload: Boolean,
        done: Set<String>, newestFirst: List<CoachWorkout>,
    ): PlanWeek {
        val sets = setsFor(setup.minutes)
        val lifts = liftsFor(setup, block)
        val days = lifts.mapIndexed { i, dayLifts ->
            fun plan(ex: LibraryExercise, pattern: Pattern, count: Int): PlanLift {
                val range = rangeFor(ex)
                val sessions = sessionsOf(ex.id, newestFirst)
                val start = startWeight(ex, pattern, setup, newestFirst)
                val target = Progression.next(sessions, range, count, setup, ex.equipment, deload, start)
                return PlanLift(ex, pattern, range, target)
            }
            val main = dayLifts.map { (ex, p) -> plan(ex, p, sets) }
            val core = listOfNotNull(coreFor(setup, block, i)).map { plan(it, Pattern.CORE, CORE_SETS) }
            PlanDay(
                letter = LETTERS[i],
                warmUp = warmUpFor(main, setup),
                lifts = main,
                cardio = cardio(setup.minutes, i + block),
                core = core,
                stretch = stretch(main),
                restSeconds = restFor(setup.minutes),
                done = LETTERS[i] in done,
            )
        }
        return PlanWeek(monday, number, block, inBlock + 1, deload, days)
    }

    /**
     * Stalled: 2 or more of the block's main lifts whose last 3 sessions ended at the same
     * weight, with reps not up from the oldest to the newest and RIR lower in the newest.
     */
    fun stalled(setup: CoachSetup, block: Int, newestFirst: List<CoachWorkout>): Boolean {
        val ids = liftsFor(setup, block).flatten().map { it.first.id }.distinct()
        return ids.count { id ->
            val last3 = sessionsOf(id, newestFirst).take(3)
            if (last3.size < 3) return@count false
            val ends = last3.map { s -> s.sortedWith(compareBy({ it.position }, { it.setIndex })).last().weight }
            if (ends.any { it != ends[0] }) return@count false
            val reps = last3.map { s -> s.filter { it.weight == ends[0] }.sumOf { it.reps } }
            val rir = last3.map { s -> s.filter { it.weight == ends[0] }.mapNotNull { it.rir }.takeIf { r -> r.isNotEmpty() }?.average() }
            val newest = rir[0]
            val oldest = rir[2]
            reps[0] <= reps[2] && newest != null && oldest != null && newest < oldest
        } >= 2
    }

    /** Warm-up moves for each movement, the one to do first listed first. */
    private val drills: Map<Pattern, List<String>> = mapOf(
        Pattern.SQUAT to listOf("Bodyweight squats × 10", "Leg swings, front to back × 10 each leg"),
        Pattern.HINGE to listOf("Hip hinges, hands on hips × 10", "Glute bridges × 10"),
        Pattern.PUSH_H to listOf("Arm circles × 10 each way", "Incline push-ups (hands on a bench or wall) × 8"),
        Pattern.PUSH_V to listOf("Wall slides × 10", "Arm circles × 10 each way"),
        Pattern.PULL_H to listOf("Shoulder blade squeezes × 10", "Cat-cow × 8"),
        Pattern.PULL_V to listOf("Shoulder blade squeezes × 10", "Side reach stretch × 8 each side"),
        Pattern.CORE to listOf("Dead bugs × 6 each side"),
    )

    /**
     * A warm-up made for the day, like Liftoff's: a minute to get warm, two moves for the
     * muscles the first lift hits hardest (the day's lower-body lift), one for each other lift,
     * then a light set of the first lift at about half its weight, on a weight you own.
     */
    fun warmUpFor(lifts: List<PlanLift>, setup: CoachSetup): List<String> {
        val moves = mutableListOf("1 min: march or jog in place")
        lifts.forEachIndexed { i, lift ->
            val forIt = drills[lift.pattern].orEmpty()
            val take = if (i == 0) forIt else forIt.filter { it !in moves }.take(1)
            moves += take.filter { it !in moves }
        }
        val first = lifts.firstOrNull() ?: return moves
        val w = first.target.weight
        val light = w?.let { setup.atOrBelow(first.exercise.equipment, it / 2) }?.takeIf { it < w }
        val each = if (first.exercise.equipment == Equipment.DUMBBELL) " each" else ""
        moves += if (light != null) {
            "Light set: ${first.exercise.name}, ${Lifting.formatWeight(light)} lb$each × 8"
        } else {
            "Light set: ${first.exercise.name} × 8, easy"
        }
        return moves
    }

    private val finishers = listOf("burpees", "jumping jacks", "mountain climbers", "high knees")

    internal fun cardio(minutes: Int, seed: Int): String {
        val m = cardioMinutes(minutes)
        return "$m min: 30 s ${finishers[seed.mod(finishers.size)]}, 30 s easy, repeat."
    }

    internal fun stretch(lifts: List<PlanLift>): String {
        val parts = lifts.map {
            when (it.pattern) {
                Pattern.SQUAT -> "quads"
                Pattern.HINGE -> "hamstrings"
                Pattern.PUSH_H -> "chest"
                Pattern.PUSH_V -> "shoulders"
                Pattern.PULL_H, Pattern.PULL_V -> "lats"
                Pattern.CORE -> "hips"
            }
        }.distinct()
        return "5 min: stretch ${parts.joinToString(", ")} and hips, 30 s each side."
    }
}
