package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Made-up weights throughout. Dumbbells are per dumbbell. */
class ProgressionTest {
    private val setup = CoachSetup(dumbbells = listOf(20.0, 25.0, 30.0, 35.0), start = LocalDate.of(2026, 1, 5))
    private val main = RepRange(8, 12)
    private val db = Equipment.DUMBBELL

    private fun s(w: Double, reps: Int, rir: Int? = null, i: Int = 0) = LiftSet(4, w, reps, setIndex = i, rir = rir)
    private fun session(w: Double, vararg reps: Int, rir: Int? = null) = reps.mapIndexed { i, r -> s(w, r, rir, i) }
    private fun next(vararg sessions: List<LiftSet>, sets: Int = 3, deload: Boolean = false, eq: Equipment = db) =
        Progression.next(sessions.toList(), main, sets, setup, eq, deload)

    @Test fun `no history suggests no weight and the middle of the range`() {
        val t = next()
        assertNull(t.weight)
        assertEquals(listOf(10, 10, 10), t.reps)
        assertEquals(Verdict.NEW, t.verdict)
    }

    @Test fun `way too hard is judged by the short set, not a strong first set`() {
        // Review finding: 12, 9, 5 at 20 once said "already the lightest" and cut a set though 15 was owned.
        val owns = setup.copy(dumbbells = listOf(15.0, 20.0, 22.5, 25.0, 30.0))
        val t = Progression.next(listOf(session(20.0, 12, 9, 5)), main, 3, owns, db)
        assertEquals(15.0, t.weight!!, 1e-9)
        assertEquals(3, t.sets)
        assertEquals(Verdict.WAY_TOO_HARD, t.verdict)
        // A set just short enough whose e1RM still fits the same weight: at least one step down.
        val one = Progression.next(listOf(listOf(s(25.0, 5))), main, 3, owns, db)
        assertEquals(22.5, one.weight!!, 1e-9)
    }

    @Test fun `sets ticked at 0 lb don't turn a dumbbell lift into a bodyweight one`() {
        val zero = Progression.next(listOf(session(0.0, 10, 10, 10)), main, 3, setup, db, start = 20.0)
        assertEquals(20.0, zero.weight!!, 1e-9)
        assertEquals(Verdict.NEW, zero.verdict)
        // A last set left at 0 doesn't hide the real weight.
        val mixed = Progression.next(listOf(listOf(s(25.0, 10, 2, 0), s(25.0, 10, 2, 1), s(0.0, 10, 2, 2))), main, 3, setup, db)
        assertEquals(25.0, mixed.weight!!, 1e-9)
    }

    @Test fun `a new lift takes the coach's starting weight`() {
        val t = Progression.next(emptyList(), main, 3, setup, db, start = 20.0)
        assertEquals(20.0, t.weight!!, 1e-9)
        assertEquals(Verdict.NEW, t.verdict)
    }

    @Test fun `3 reps when 8 were asked drops to the owned weight the e1rm allows`() {
        // 30 × (1 + 3/30) = 33 e1RM; for 8 reps: 33 / (1 + 8/30) = 26.05 → 25 owned.
        val t = next(session(30.0, 3, 3, 2))
        assertEquals(25.0, t.weight!!, 1e-9)
        assertEquals(listOf(8, 8, 8), t.reps)
        assertEquals(Verdict.WAY_TOO_HARD, t.verdict)
    }

    @Test fun `way too hard can drop more than one step`() {
        // A single at 35 is a 35 e1RM; for 8 reps: 35 / 1.2667 = 27.6 → 25, two steps down.
        val t = next(listOf(s(35.0, 1)))
        assertEquals(25.0, t.weight!!, 1e-9)
    }

    @Test fun `way too hard on the lightest keeps it and cuts a set`() {
        val t = next(session(20.0, 2, 2, 2))
        assertEquals(20.0, t.weight!!, 1e-9)
        assertEquals(2, t.sets)
    }

    @Test fun `one or two short holds the weight and aims for the bottom`() {
        val t = next(session(30.0, 8, 7, 7))
        assertEquals(30.0, t.weight!!, 1e-9)
        assertEquals(listOf(8, 8, 8), t.reps)
        assertEquals(Verdict.TOO_HARD, t.verdict)
    }

    @Test fun `RIR 0 below the top is too hard`() {
        val t = next(session(30.0, 9, 9, 8, rir = 0))
        assertEquals(Verdict.TOO_HARD, t.verdict)
        assertEquals(30.0, t.weight!!, 1e-9)
    }

    @Test fun `too hard twice at the same weight drops one step`() {
        val t = next(session(30.0, 8, 7, 7), session(30.0, 8, 7, 6))
        assertEquals(25.0, t.weight!!, 1e-9)
        assertEquals(listOf(8, 8, 8), t.reps)
    }

    @Test fun `too hard twice on the lightest cuts a set`() {
        val t = next(session(20.0, 8, 7, 7), session(20.0, 7, 7, 6))
        assertEquals(20.0, t.weight!!, 1e-9)
        assertEquals(2, t.sets)
    }

    @Test fun `top of the range at RPE 7 or lower jumps to the next owned weight`() {
        val t = next(session(30.0, 12, 12, 12, rir = 3))
        assertEquals(35.0, t.weight!!, 1e-9)
        assertEquals(listOf(8, 8, 8), t.reps)
        assertEquals(Verdict.TOO_EASY, t.verdict)
    }

    @Test fun `too easy on the heaviest owned adds reps instead`() {
        val t = next(session(35.0, 12, 12, 12, rir = 4))
        assertEquals(35.0, t.weight!!, 1e-9)
        assertEquals(listOf(13, 13, 13), t.reps)
    }

    @Test fun `top of the range at RPE 8 or 9 holds, twice moves up`() {
        val once = next(session(30.0, 12, 12, 12, rir = 2))
        assertEquals(30.0, once.weight!!, 1e-9)
        assertEquals(Verdict.TOP_HOLD, once.verdict)
        val twice = next(session(30.0, 12, 12, 12, rir = 1), session(30.0, 12, 12, 12, rir = 2))
        assertEquals(35.0, twice.weight!!, 1e-9)
    }

    @Test fun `in range adds reps by how many were left`() {
        assertEquals(listOf(11, 11, 10), next(session(25.0, 9, 9, 8, rir = 3)).reps)
        assertEquals(listOf(10, 10, 9), next(session(25.0, 9, 9, 8, rir = 1)).reps)
        assertEquals(listOf(10, 10, 9), next(session(25.0, 9, 9, 8)).reps) // blank counts as 1-2
        assertEquals(listOf(12, 12, 12), next(session(25.0, 11, 11, 11, rir = 4)).reps) // capped at the top
        assertEquals(Verdict.IN_RANGE, next(session(25.0, 9, 9, 8, rir = 3)).verdict)
    }

    @Test fun `RIR 0 at the top of the range still holds`() {
        val t = next(session(25.0, 12, 12, 12, rir = 0))
        assertEquals(25.0, t.weight!!, 1e-9)
        assertEquals(Verdict.TOP_HOLD, t.verdict)
    }

    @Test fun `the weight it ended on is the one that counts`() {
        // Dropped from 35 to 30 mid-workout and hit 10s there.
        val t = next(listOf(s(35.0, 3, i = 0), s(30.0, 10, 2, 1), s(30.0, 10, 2, 2)))
        assertEquals(30.0, t.weight!!, 1e-9)
        assertEquals(Verdict.IN_RANGE, t.verdict)
    }

    @Test fun `a weight not owned moves to owned ones`() {
        val t = next(session(27.5, 12, 12, 12, rir = 3))
        assertEquals(30.0, t.weight!!, 1e-9)
    }

    @Test fun `bodyweight lifts add reps with no cap`() {
        val t = next(listOf(s(0.0, 15, 3), s(0.0, 15, 3, 1), s(0.0, 14, 3, 2)), eq = Equipment.BODYWEIGHT)
        assertNull(t.weight)
        assertEquals(listOf(17, 17, 16), t.reps)
    }

    @Test fun `warm-ups and unchecked sets are ignored`() {
        val sets = listOf(LiftSet(4, 10.0, 15, SetKind.WARMUP), LiftSet(4, 30.0, 3, done = false)) + session(25.0, 9, 9, 9, rir = 3)
        assertEquals(25.0, next(sets).weight!!, 1e-9)
    }

    @Test fun `effort reads back from stored reps left`() {
        assertEquals(Effort.EASY, Effort.of(4))
        assertEquals(Effort.EASY, Effort.of(3))
        assertEquals(Effort.RIGHT, Effort.of(1))
        assertEquals(Effort.HARD, Effort.of(0))
        assertNull(Effort.of(null))
    }

    @Test fun `Easy, Right and Hard feed next time like reps left`() {
        val easy = session(25.0, 9, 9, 9, rir = Effort.EASY.rir)
        assertEquals(listOf(11, 11, 11), next(easy).reps)
        assertEquals(listOf(10, 10, 10), next(session(25.0, 9, 9, 9, rir = Effort.RIGHT.rir)).reps)
        val hard = next(session(25.0, 9, 9, 9, rir = Effort.HARD.rir))
        assertEquals(Verdict.TOO_HARD, hard.verdict)
        assertEquals(listOf(8, 8, 8), hard.reps)
    }

    @Test fun `deload keeps the weight, halves the sets, bottom of the range`() {
        val t = next(session(30.0, 10, 10, 10, rir = 2), sets = 3, deload = true)
        assertEquals(30.0, t.weight!!, 1e-9)
        assertEquals(listOf(8, 8), t.reps)
        assertEquals(Verdict.DELOAD, t.verdict)
    }

    @Test fun `in the workout way short offers the drop`() {
        assertEquals(25.0, Progression.afterSet(s(30.0, 3), main, setup, db)!!, 1e-9)
    }

    @Test fun `in the workout Easy goes up to the next owned weight at any reps`() {
        assertEquals(35.0, Progression.afterSet(s(30.0, 12, 4), main, setup, db)!!, 1e-9)
        assertEquals(35.0, Progression.afterSet(s(30.0, 8, Effort.EASY.rir), main, setup, db)!!, 1e-9)
        assertNull(Progression.afterSet(s(35.0, 9, Effort.EASY.rir), main, setup, db)) // the heaviest owned
        assertNull(Progression.afterSet(s(30.0, 12, 2), main, setup, db))
        assertNull(Progression.afterSet(s(30.0, 12), main, setup, db))
    }

    @Test fun `in the workout a little short or in range offers nothing`() {
        assertNull(Progression.afterSet(s(30.0, 7, 0), main, setup, db))
        assertNull(Progression.afterSet(s(30.0, 10, Effort.RIGHT.rir), main, setup, db))
        assertNull(Progression.afterSet(s(30.0, 9, Effort.HARD.rir), main, setup, db))
        // Way short but rated Easy disagree: no change, and never a drop on Easy.
        assertNull(Progression.afterSet(s(30.0, 3, Effort.EASY.rir), main, setup, db))
        assertNull(Progression.afterSet(s(20.0, 5, Effort.EASY.rir), main, setup.copy(dumbbells = listOf(15.0, 20.0)), db))
        assertNull(Progression.afterSet(s(0.0, 3), main, setup, Equipment.BODYWEIGHT))
    }
}
