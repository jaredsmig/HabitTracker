package com.breakingbadhabits.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToLong

/**
 * The Lift tab's rules: estimated one-rep max, volume, personal records and "what did I do last
 * time". Weights are pounds. Nothing here is stored: records and PRs are worked out again from
 * the logged sets every time, the same way the game is replayed from check-ins.
 */

/** What kind of set it was. Warm-ups never count toward volume, records or PRs. */
enum class SetKind(val short: String, val label: String) {
    WARMUP("W", "Warm-up"),
    NORMAL("", "Normal"),
    DROP("D", "Drop set"),
    FAILURE("F", "To failure"),
    ;

    val working: Boolean get() = this != WARMUP

    companion object {
        fun of(name: String): SetKind = entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

/**
 * One logged set. [position] is where its exercise sits in the workout; [setIndex] its row.
 * [rir] is reps in reserve as logged (0 to 4, 4 meaning "4 or more"), or null if not given.
 */
data class LiftSet(
    val exerciseId: Long,
    val weight: Double,
    val reps: Int,
    val kind: SetKind = SetKind.NORMAL,
    val done: Boolean = true,
    val setIndex: Int = 0,
    val position: Int = 0,
    val rir: Int? = null,
) {
    /** A checked-off working set with at least one rep: the only kind that counts. */
    val counts: Boolean get() = done && kind.working && reps > 0
}

/** One workout. [endedAt] is null while it is still going. Times are epoch millis. */
data class LiftWorkout(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long?,
    val routineId: Long? = null,
    val sets: List<LiftSet> = emptyList(),
) {
    val finished: Boolean get() = endedAt != null
}

/** The kinds of personal record the app keeps. */
enum class PrKind(val label: String) {
    HEAVIEST("Heaviest weight"),
    BEST_E1RM("Best est. 1RM"),
    MOST_REPS("Most reps at a weight"),
}

/** A record beaten in one workout: the set that did it, and the old best it beat. */
data class PrHit(val exerciseId: Long, val kind: PrKind, val set: LiftSet, val previous: Double)

/** An exercise's all-time bests. [mostReps] maps a weight to the most reps done at it. */
data class LiftRecords(
    val heaviest: LiftSet?,
    val bestE1rm: LiftSet?,
    val mostReps: Map<Double, LiftSet>,
)

/** What the finish screen shows. */
data class WorkoutSummary(
    val durationMillis: Long,
    val volume: Double,
    val sets: Int,
    val exercises: Int,
    val prs: List<PrHit>,
)

/** A day's finished workouts, for the game's [AutoRule.WorkoutLogged]. */
data class LiftDay(val workouts: Int, val routines: Set<Long>)

object Lifting {
    /**
     * Estimated one-rep max by the Epley formula: weight × (1 + reps / 30). A single is its own
     * max. Zero for no weight or no reps.
     */
    fun e1rm(weight: Double, reps: Int): Double = when {
        weight <= 0.0 || reps <= 0 -> 0.0
        reps == 1 -> weight
        else -> weight * (1 + reps / 30.0)
    }

    fun e1rm(set: LiftSet): Double = e1rm(set.weight, set.reps)

    /** Pounds moved: weight × reps over the sets that count (checked, not warm-ups). */
    fun volume(sets: List<LiftSet>): Double = sets.filter { it.counts }.sumOf { it.weight * it.reps }

    /**
     * The best set of a group: highest e1RM, then heaviest, then most reps. With no weight on
     * any set (pull-ups, push-ups) that means most reps.
     */
    fun bestSet(sets: List<LiftSet>): LiftSet? =
        sets.filter { it.counts }.maxWithOrNull(compareBy<LiftSet>({ e1rm(it) }, { it.weight }, { it.reps }))

    /** Weights are compared to the hundredth of a pound, so 2.5 + 2.5 equals 5.0. */
    private fun weightKey(w: Double): Long = (w * 100).roundToLong()

    /** All-time bests for one exercise across [sets] (any workouts; only counting sets are used). */
    fun records(sets: List<LiftSet>): LiftRecords {
        val counted = sets.filter { it.counts }
        val heaviest = counted.filter { it.weight > 0 }.maxWithOrNull(compareBy({ it.weight }, { it.reps }))
        val best = counted.filter { e1rm(it) > 0 }.maxWithOrNull(compareBy({ e1rm(it) }, { it.weight }))
        val reps = counted.groupBy { weightKey(it.weight) }
            .mapValues { (_, at) -> at.maxBy { it.reps } }
            .values.associateBy { it.weight }
            .toSortedMap(compareByDescending { it })
        return LiftRecords(heaviest, best, reps)
    }

    /**
     * Records [workout] beat, judged against every workout in [history] that started before it.
     * An exercise's first workout only sets the bar, so it has no PRs. At most one PR of each
     * kind per exercise: the best set that earned it. A rep PR needs an earlier set at the same
     * weight to beat; a new weight is a heaviest-weight PR instead.
     */
    fun prs(workout: LiftWorkout, history: List<LiftWorkout>): List<PrHit> {
        val earlier = history.filter { it.id != workout.id && it.finished && it.startedAt < workout.startedAt }
            .flatMap { it.sets }.filter { it.counts }.groupBy { it.exerciseId }
        val out = mutableListOf<PrHit>()
        val byExercise = workout.sets.filter { it.counts }.groupBy { it.exerciseId }
        for ((exerciseId, sets) in byExercise.entries.sortedBy { (_, s) -> s.minOf { it.position } }) {
            val before = earlier[exerciseId].orEmpty()
            if (before.isEmpty()) continue
            val old = records(before)

            val heaviest = sets.filter { it.weight > 0 }.maxWithOrNull(compareBy({ it.weight }, { it.reps }))
            val oldHeaviest = old.heaviest?.weight ?: 0.0
            if (heaviest != null && weightKey(heaviest.weight) > weightKey(oldHeaviest)) {
                out += PrHit(exerciseId, PrKind.HEAVIEST, heaviest, oldHeaviest)
            }

            val best = sets.filter { e1rm(it) > 0 }.maxWithOrNull(compareBy({ e1rm(it) }, { it.weight }))
            val oldBest = old.bestE1rm?.let { e1rm(it) } ?: 0.0
            if (best != null && oldBest > 0 && e1rm(best) > oldBest + 1e-9) {
                out += PrHit(exerciseId, PrKind.BEST_E1RM, best, oldBest)
            }

            val oldReps = old.mostReps.entries.associate { (w, s) -> weightKey(w) to s.reps }
            val repPr = sets.filter { s -> oldReps[weightKey(s.weight)]?.let { s.reps > it } == true }
                .maxWithOrNull(compareBy({ it.reps - (oldReps[weightKey(it.weight)] ?: 0) }, { it.weight }))
            if (repPr != null) {
                out += PrHit(exerciseId, PrKind.MOST_REPS, repPr, (oldReps[weightKey(repPr.weight)] ?: 0).toDouble())
            }
        }
        return out
    }

    /** Duration, volume, sets and PRs for the finish screen. */
    fun summary(workout: LiftWorkout, history: List<LiftWorkout>, now: Long = workout.endedAt ?: 0L): WorkoutSummary {
        val counted = workout.sets.filter { it.counts }
        return WorkoutSummary(
            durationMillis = ((workout.endedAt ?: now) - workout.startedAt).coerceAtLeast(0),
            volume = volume(workout.sets),
            sets = counted.size,
            exercises = counted.map { it.exerciseId }.distinct().size,
            prs = prs(workout, history),
        )
    }

    /**
     * The sets of [exerciseId] from the last finished workout before [beforeStartedAt] that
     * logged it, in the order they were done. Empty if it has never been done.
     */
    fun lastSessionSets(history: List<LiftWorkout>, exerciseId: Long, beforeStartedAt: Long, excludeId: Long? = null): List<LiftSet> =
        history.asSequence()
            .filter { it.finished && it.id != excludeId && it.startedAt < beforeStartedAt }
            .sortedByDescending { it.startedAt }
            .map { w -> w.sets.filter { it.exerciseId == exerciseId && it.done }.sortedWith(compareBy({ it.position }, { it.setIndex })) }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

    /**
     * The "previous" column: for each of [current] (one exercise's rows, in order), the matching
     * set from [previous]. Warm-ups match warm-ups and working sets match working sets, by their
     * order within that group, so adding a warm-up doesn't shift every row's "previous".
     */
    fun previousFor(current: List<LiftSet>, previous: List<LiftSet>): List<LiftSet?> {
        val prevWarm = previous.filter { !it.kind.working }
        val prevWork = previous.filter { it.kind.working }
        var warm = 0
        var work = 0
        return current.map { s ->
            if (s.kind.working) prevWork.getOrNull(work++) else prevWarm.getOrNull(warm++)
        }
    }

    /**
     * Finished workouts with at least one checked set, by the day they started (in [zone], with
     * the day ending at [dayEndHour], see [DayEnd]). This is what a "Workout logged" quest reads.
     */
    fun days(workouts: List<LiftWorkout>, zone: ZoneId, dayEndHour: Int = 0): Map<LocalDate, LiftDay> =
        workouts.filter { w -> w.finished && w.sets.any { it.done } }
            .groupBy { DayEnd.dateOf(Instant.ofEpochMilli(it.startedAt), zone, dayEndHour) }
            .mapValues { (_, ws) -> LiftDay(ws.size, ws.mapNotNull { it.routineId }.toSet()) }

    /** "185", "187.5", "22.25": no trailing zeros. */
    fun formatWeight(w: Double): String {
        val hundredths = weightKey(w)
        return when {
            hundredths % 100 == 0L -> (hundredths / 100).toString()
            hundredths % 10 == 0L -> String.format(Locale.US, "%.1f", w)
            else -> String.format(Locale.US, "%.2f", w)
        }
    }

    /** "185 × 5", or "× 12" for a set with no weight. */
    fun describe(set: LiftSet): String =
        if (set.weight > 0) "${formatWeight(set.weight)} × ${set.reps}" else "× ${set.reps}"

    /** "1:02:05" or "42:10". */
    fun formatDuration(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

/**
 * A rest countdown, kept as timestamps rather than a ticking counter, so it stays right while
 * the phone is locked or the app is in the background: what's left is always [endsAt] − now.
 */
data class RestTimer(val startedAt: Long, val endsAt: Long, val exerciseId: Long? = null) {
    val totalMillis: Long get() = (endsAt - startedAt).coerceAtLeast(0)

    fun remainingMillis(now: Long): Long = (endsAt - now).coerceAtLeast(0)

    fun finished(now: Long): Boolean = now >= endsAt

    /** Add (or with a negative number, take away) seconds. Never ends before [now]. */
    fun adjust(seconds: Int, now: Long): RestTimer =
        copy(endsAt = (endsAt + seconds * 1000L).coerceAtLeast(now))

    companion object {
        fun start(now: Long, seconds: Int, exerciseId: Long? = null) =
            RestTimer(now, now + seconds.coerceAtLeast(0) * 1000L, exerciseId)
    }
}
