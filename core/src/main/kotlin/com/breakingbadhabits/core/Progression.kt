package com.breakingbadhabits.core

import kotlin.math.roundToLong

/** The reps a lift aims for: [lo] is the bottom of the range, [hi] the top. */
data class RepRange(val lo: Int, val hi: Int) {
    val middle: Int get() = (lo + hi) / 2
    val label: String get() = "$lo–$hi"
}

/**
 * How a set felt, asked right after it's ticked (like Liftoff). Stored as reps in reserve, so
 * the progression rules read it as RIR: Easy = 3 or more left, Right = 1–2, Hard = 0.
 */
enum class Effort(val label: String, val rir: Int) {
    EASY("Easy", 3),
    RIGHT("Right", 2),
    HARD("Hard", 0),
    ;

    companion object {
        /** Older sets logged 0 to 4 reps left; they read the same way. */
        fun of(rir: Int?): Effort? = when {
            rir == null -> null
            rir >= 3 -> EASY
            rir >= 1 -> RIGHT
            else -> HARD
        }
    }
}

/** How the last session of a lift went, as the coach read it. */
enum class Verdict(val label: String) {
    NEW("New lift"),
    WAY_TOO_HARD("Too heavy"),
    TOO_HARD("A bit hard"),
    TOO_EASY("Too easy"),
    TOP_HOLD("Top of the range"),
    IN_RANGE("On track"),
    DELOAD("Deload"),
}

/**
 * What to do next time: [weight] per dumbbell (null: no weights, or none known yet) and the reps
 * each set aims for. [why] is one plain sentence for the screen.
 */
data class LiftTarget(val weight: Double?, val reps: List<Int>, val verdict: Verdict, val why: String) {
    val sets: Int get() = reps.size
}

/**
 * The coach's progression (approved by the owner, Dec 2026). It reads the logged sets only:
 * working sets that were checked off, at the weight the lift ended on that session.
 *
 * - Way too hard (a set 3+ reps under the bottom): the heaviest owned weight at or below what
 *   the e1RM says you can do for the bottom of the range. Can be more than one step.
 * - A bit too hard (1–2 under, or RIR 0 below the top): same weight, every set aims for the
 *   bottom. Too hard the session before too, at the same weight: one step down. On the
 *   lightest already: one set fewer.
 * - Too easy (every set at the top, RIR 3 or more): the next weight up you own.
 * - At the top otherwise: hold; at the top twice in a row: the next weight up.
 * - In range: same weight, each set aims for its reps + 2 (RIR 3+), + 1 (RIR 1–2 or blank),
 *   + 0 (RIR 0), never past the top.
 * - Lifts with no weights (bodyweight, or gear not set up): reps only, no cap.
 */
object Progression {
    /** Sessions are newest first; each is the lift's sets that day, in any order. */
    fun next(
        sessions: List<List<LiftSet>>,
        range: RepRange,
        sets: Int,
        setup: CoachSetup,
        equipment: Equipment,
        deload: Boolean = false,
        /** For a lift never logged: the weight the coach starts it at (see Coach.startWeight). */
        start: Double? = null,
    ): LiftTarget {
        val sets = sets.coerceAtLeast(1)
        // A lift that takes weight ignores sets ticked at 0 lb (a weight never entered), so they
        // can't turn it into a reps-only lift; with nothing else logged it starts like a new one.
        val takesWeight = setup.weightsFor(equipment).isNotEmpty()
        val read = sessions.mapNotNull { s -> Session.of(if (takesWeight) s.filter { it.weight > 0 } else s) }
        val last = read.firstOrNull()
            ?: return if (start != null) {
                LiftTarget(start, List(sets) { range.middle }, Verdict.NEW,
                    "First time: starting light. Tap Easy and the next set goes up.")
            } else {
                LiftTarget(null, List(sets) { range.middle }, Verdict.NEW,
                    "New lift: pick a weight you can do ${range.middle} times with 2 or 3 left.")
            }
        val weighted = setup.weightsFor(equipment).isNotEmpty() && last.weight > 0

        if (!weighted) return bodyweight(last, range, sets, deload)
        val w = last.weight
        if (deload) {
            return LiftTarget(w, List((sets + 1) / 2) { range.lo }, Verdict.DELOAD,
                "Deload week: same weight, half the sets, easy reps.")
        }

        if (last.wayTooHard(range)) {
            // Judged by the set that fell short, not the best one.
            val short = last.sets.minBy { Lifting.e1rm(it) }
            val down = dropFor(short, range, setup, equipment)
            return if (down != null) {
                LiftTarget(down, List(sets) { range.lo }, Verdict.WAY_TOO_HARD,
                    "${short.reps} reps at ${Lifting.formatWeight(w)}: down to ${Lifting.formatWeight(down)} for ${range.lo}.")
            } else {
                LiftTarget(w, List((sets - 1).coerceAtLeast(1)) { range.lo }, Verdict.WAY_TOO_HARD,
                    "Already the lightest you own: one set fewer.")
            }
        }

        if (last.tooHard(range)) {
            val before = read.getOrNull(1)
            val twice = before != null && key(before.weight) == key(w) &&
                (before.tooHard(range) || before.wayTooHard(range))
            if (!twice) {
                return LiftTarget(w, List(sets) { range.lo }, Verdict.TOO_HARD,
                    "Hard last time: same weight, get every set to ${range.lo}.")
            }
            val down = setup.nextDown(equipment, w)
            return if (down != null) {
                LiftTarget(down, List(sets) { range.lo }, Verdict.TOO_HARD,
                    "Hard twice in a row: down to ${Lifting.formatWeight(down)}.")
            } else {
                LiftTarget(w, List((sets - 1).coerceAtLeast(1)) { range.lo }, Verdict.TOO_HARD,
                    "Hard twice on the lightest you own: one set fewer.")
            }
        }

        if (last.atTop(range)) {
            val easy = last.sets.all { (it.rir ?: -1) >= 3 }
            val before = read.getOrNull(1)
            val twice = before != null && key(before.weight) == key(w) && before.atTop(range)
            val up = setup.nextUp(equipment, w)
            return when {
                (easy || twice) && up != null -> LiftTarget(up, List(sets) { range.lo }, Verdict.TOO_EASY,
                    if (easy) "Too easy: up to ${Lifting.formatWeight(up)}." else "Top of the range twice: up to ${Lifting.formatWeight(up)}.")
                easy || twice -> LiftTarget(w, List(sets) { i -> last.repsAt(i) + 1 }, Verdict.TOO_EASY,
                    "The heaviest you own: add a rep.")
                else -> LiftTarget(w, List(sets) { range.hi }, Verdict.TOP_HOLD,
                    "Top of the range: hold ${Lifting.formatWeight(w)} and own it.")
            }
        }

        return LiftTarget(w, List(sets) { i -> (last.repsAt(i) + add(last.rirAt(i))).coerceAtMost(range.hi) },
            Verdict.IN_RANGE, "Same weight, a rep or two more.")
    }

    /**
     * During a workout, right after a set is ticked and rated: the weight for the rest of this
     * lift's sets, or null to stay. Way short (3+ under the bottom) → the drop [next] would make;
     * Easy (RIR 3+), at any reps → the next owned weight up, like Liftoff (asked for by the
     * owner, Dec 2026).
     */
    fun afterSet(set: LiftSet, range: RepRange, setup: CoachSetup, equipment: Equipment): Double? {
        if (set.weight <= 0 || setup.weightsFor(equipment).isEmpty() || set.reps <= 0) return null
        val easy = (set.rir ?: -1) >= 3
        return when {
            // Way short but rated Easy: the two disagree, so nothing changes (never a drop on Easy).
            set.reps <= range.lo - 3 -> if (easy) null else dropFor(set, range, setup, equipment)
            easy -> setup.nextUp(equipment, set.weight)
            else -> null
        }
    }

    /**
     * Way short: the heaviest owned weight at or below what [short]'s e1RM allows for the bottom
     * of the range; at least one step down. Null on the lightest owned already.
     */
    private fun dropFor(short: LiftSet, range: RepRange, setup: CoachSetup, equipment: Equipment): Double? {
        val fits = Lifting.e1rm(short) / (1 + range.lo / 30.0)
        val down = setup.atOrBelow(equipment, fits)?.takeIf { key(it) < key(short.weight) }
        return down ?: setup.nextDown(equipment, short.weight)
    }

    private fun bodyweight(last: Session, range: RepRange, sets: Int, deload: Boolean): LiftTarget = when {
        deload -> LiftTarget(null, List((sets + 1) / 2) { minOf(range.lo, last.repsAt(0)) }, Verdict.DELOAD,
            "Deload week: half the sets, easy reps.")
        else -> LiftTarget(null, List(sets) { i -> last.repsAt(i) + add(last.rirAt(i)) }, Verdict.IN_RANGE,
            "A rep or two more than last time.")
    }

    private fun add(rir: Int?): Int = when {
        rir == null -> 1
        rir >= 3 -> 2
        rir >= 1 -> 1
        else -> 0
    }

    private fun key(w: Double): Long = (w * 100).roundToLong()

    /** One session of a lift: the working sets at the weight it ended on, in order. */
    private class Session(val weight: Double, val sets: List<LiftSet>) {
        fun repsAt(i: Int) = (sets.getOrNull(i) ?: sets.last()).reps
        fun rirAt(i: Int) = (sets.getOrNull(i) ?: sets.last()).rir
        fun wayTooHard(r: RepRange) = sets.any { it.reps <= r.lo - 3 }
        fun tooHard(r: RepRange) = sets.any { it.reps < r.lo || (it.rir == 0 && it.reps < r.hi) }
        fun atTop(r: RepRange) = sets.all { it.reps >= r.hi }

        companion object {
            fun of(raw: List<LiftSet>): Session? {
                val working = raw.filter { it.counts }.sortedWith(compareBy({ it.position }, { it.setIndex }))
                val final = working.lastOrNull() ?: return null
                return Session(final.weight, working.filter { key(it.weight) == key(final.weight) })
            }
        }
    }
}
