package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class LiftingTest {
    private val bench = 1L
    private val pullup = 18L
    private val hour = 3_600_000L

    private fun set(w: Double, r: Int, kind: SetKind = SetKind.NORMAL, done: Boolean = true, ex: Long = bench, i: Int = 0) =
        LiftSet(ex, w, r, kind, done, setIndex = i)

    private fun workout(id: Long, at: Long, vararg sets: LiftSet, ended: Boolean = true, routine: Long? = null) =
        LiftWorkout(id, at, if (ended) at + hour else null, routine, sets.toList())

    @Test fun `epley one rep max`() {
        assertEquals(225.0, Lifting.e1rm(225.0, 1), 1e-9)
        // 200 × (1 + 5/30) = 233.33
        assertEquals(233.333, Lifting.e1rm(200.0, 5), 1e-3)
        assertEquals(266.667, Lifting.e1rm(200.0, 10), 1e-3)
        assertEquals(0.0, Lifting.e1rm(0.0, 12), 1e-9)
        assertEquals(0.0, Lifting.e1rm(135.0, 0), 1e-9)
    }

    @Test fun `volume counts checked working sets only`() {
        val sets = listOf(
            set(95.0, 10, SetKind.WARMUP),
            set(185.0, 5),
            set(185.0, 5),
            set(135.0, 8, SetKind.DROP),
            set(185.0, 5, done = false),
        )
        assertEquals(185.0 * 5 * 2 + 135.0 * 8, Lifting.volume(sets), 1e-9)
    }

    @Test fun `best set is the highest estimated max, or most reps with no weight`() {
        val best = Lifting.bestSet(listOf(set(225.0, 1), set(205.0, 5), set(185.0, 8)))
        assertEquals(set(205.0, 5), best) // 239.2 beats 234.3 and 225
        assertEquals(12, Lifting.bestSet(listOf(set(0.0, 8, ex = pullup), set(0.0, 12, ex = pullup)))!!.reps)
        assertNull(Lifting.bestSet(listOf(set(100.0, 5, SetKind.WARMUP))))
    }

    @Test fun `records keep the heaviest, the best e1rm and most reps at each weight`() {
        val r = Lifting.records(listOf(set(225.0, 1), set(205.0, 5), set(205.0, 6), set(185.0, 8), set(300.0, 3, SetKind.WARMUP)))
        assertEquals(225.0, r.heaviest!!.weight, 1e-9)
        assertEquals(set(205.0, 6), r.bestE1rm)
        assertEquals(listOf(225.0, 205.0, 185.0), r.mostReps.keys.toList())
        assertEquals(6, r.mostReps[205.0]!!.reps)
    }

    @Test fun `a first workout only sets the bar`() {
        val first = workout(1, 0, set(135.0, 5))
        assertTrue(Lifting.prs(first, listOf(first)).isEmpty())
    }

    @Test fun `prs beat earlier workouts, one per kind per exercise`() {
        val w1 = workout(1, 0, set(185.0, 5), set(185.0, 5))
        val w2 = workout(2, 48 * hour, set(195.0, 3), set(185.0, 7), set(185.0, 6))
        val prs = Lifting.prs(w2, listOf(w1, w2))
        val kinds = prs.associateBy { it.kind }
        assertEquals(3, prs.size)
        assertEquals(195.0, kinds.getValue(PrKind.HEAVIEST).set.weight, 1e-9)
        assertEquals(185.0, kinds.getValue(PrKind.HEAVIEST).previous, 1e-9)
        // 185 × 7 = 228.2 beats 195 × 3 = 214.5 and the old 215.8
        assertEquals(set(185.0, 7), kinds.getValue(PrKind.BEST_E1RM).set)
        assertEquals(7, kinds.getValue(PrKind.MOST_REPS).set.reps)
        assertEquals(5.0, kinds.getValue(PrKind.MOST_REPS).previous, 1e-9)
    }

    @Test fun `a later workout is not judged against itself or anything after it`() {
        val w1 = workout(1, 0, set(185.0, 5))
        val w2 = workout(2, 48 * hour, set(200.0, 5))
        val w3 = workout(3, 96 * hour, set(190.0, 5))
        assertTrue(Lifting.prs(w3, listOf(w1, w2, w3)).isEmpty())
        assertEquals(2, Lifting.prs(w2, listOf(w1, w2, w3)).size) // heaviest and e1RM; no set at 200 before
    }

    @Test fun `bodyweight exercises earn rep prs only`() {
        val w1 = workout(1, 0, set(0.0, 8, ex = pullup))
        val w2 = workout(2, 48 * hour, set(0.0, 10, ex = pullup))
        val prs = Lifting.prs(w2, listOf(w1, w2))
        assertEquals(listOf(PrKind.MOST_REPS), prs.map { it.kind })
    }

    @Test fun `warm-ups and unchecked sets never make a pr`() {
        val w1 = workout(1, 0, set(185.0, 5))
        val w2 = workout(2, 48 * hour, set(300.0, 5, SetKind.WARMUP), set(300.0, 5, done = false))
        assertTrue(Lifting.prs(w2, listOf(w1, w2)).isEmpty())
    }

    @Test fun `summary adds up the workout`() {
        val w1 = workout(1, 0, set(185.0, 5))
        val w2 = workout(2, 48 * hour, set(45.0, 10, SetKind.WARMUP), set(190.0, 5), set(0.0, 10, ex = pullup))
        val s = Lifting.summary(w2, listOf(w1, w2))
        assertEquals(hour, s.durationMillis)
        assertEquals(950.0, s.volume, 1e-9)
        assertEquals(2, s.sets)
        assertEquals(2, s.exercises)
        assertEquals(setOf(PrKind.HEAVIEST, PrKind.BEST_E1RM), s.prs.map { it.kind }.toSet())
    }

    @Test fun `previous comes from the last finished workout that did the exercise`() {
        val old = workout(1, 0, set(175.0, 5, i = 0), set(175.0, 5, i = 1))
        val other = workout(2, 24 * hour, set(0.0, 10, ex = pullup))
        val last = workout(3, 48 * hour, set(185.0, 5, i = 0), set(185.0, 4, i = 1), set(185.0, 3, done = false, i = 2))
        val active = workout(4, 72 * hour, ended = false)
        val unfinished = workout(5, 60 * hour, set(500.0, 1), ended = false)
        val prev = Lifting.lastSessionSets(listOf(old, other, last, active, unfinished), bench, active.startedAt, active.id)
        assertEquals(listOf(5, 4), prev.map { it.reps })
        assertTrue(Lifting.lastSessionSets(listOf(old), pullup, 99 * hour).isEmpty())
    }

    @Test fun `previous matches warm-ups to warm-ups and working sets in order`() {
        val previous = listOf(set(95.0, 10, SetKind.WARMUP), set(185.0, 5), set(185.0, 4))
        val current = listOf(set(0.0, 0, SetKind.WARMUP), set(135.0, 5, SetKind.WARMUP), set(0.0, 0), set(0.0, 0), set(0.0, 0))
        val matched = Lifting.previousFor(current, previous)
        assertEquals(95.0, matched[0]!!.weight, 1e-9)
        assertNull(matched[1])
        assertEquals(5, matched[2]!!.reps)
        assertEquals(4, matched[3]!!.reps)
        assertNull(matched[4])
    }

    @Test fun `days count finished workouts with a checked set, by the day they started`() {
        val day = LocalDate.of(2026, 11, 30)
        val start = day.atTime(23, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val ws = listOf(
            workout(1, start, set(135.0, 5), routine = 7), // ends after midnight: still the 30th
            workout(2, start - 2 * hour, set(135.0, 5, done = false)), // nothing checked
            workout(3, start - 3 * hour, set(135.0, 5), ended = false), // still going
        )
        val days = Lifting.days(ws, ZoneOffset.UTC)
        assertEquals(setOf(day), days.keys)
        assertEquals(LiftDay(1, setOf(7L)), days[day])
    }

    @Test fun `a workout started before the day ends counts for the night before`() {
        val day = LocalDate.of(2026, 11, 30)
        val oneAm = day.plusDays(1).atTime(1, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val ws = listOf(workout(1, oneAm, set(135.0, 5)))
        assertEquals(setOf(day), Lifting.days(ws, ZoneOffset.UTC, dayEndHour = 4).keys)
        assertEquals(setOf(day.plusDays(1)), Lifting.days(ws, ZoneOffset.UTC).keys)
    }

    @Test fun `weights print without trailing zeros`() {
        assertEquals("185", Lifting.formatWeight(185.0))
        assertEquals("187.5", Lifting.formatWeight(187.5))
        assertEquals("22.25", Lifting.formatWeight(22.25))
        assertEquals("185 × 5", Lifting.describe(set(185.0, 5)))
        assertEquals("× 12", Lifting.describe(set(0.0, 12)))
        assertEquals("1:02:05", Lifting.formatDuration((3600 + 125) * 1000L))
        assertEquals("4:05", Lifting.formatDuration(245_000L))
    }

    @Test fun `rest timer runs on timestamps`() {
        val t = RestTimer.start(now = 1_000, seconds = 90)
        assertEquals(90_000, t.totalMillis)
        // Backgrounded for a minute: still exactly right when the app comes back.
        assertEquals(30_000, t.remainingMillis(61_000))
        assertFalse(t.finished(61_000))
        assertEquals(45_000, t.adjust(15, 61_000).remainingMillis(61_000))
        // Taking off more than is left ends it now, not in the past.
        val cut = t.adjust(-60, 61_000)
        assertEquals(0, cut.remainingMillis(61_000))
        assertTrue(cut.finished(61_000))
        assertEquals(0, t.remainingMillis(500_000))
    }

    @Test fun `set kinds decode safely`() {
        assertEquals(SetKind.DROP, SetKind.of("DROP"))
        assertEquals(SetKind.NORMAL, SetKind.of("SUPERSET"))
    }
}
