package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Made-up gear and weights throughout. */
class QuickWorkoutTest {
    private val monday = LocalDate.of(2026, 1, 5)
    private val home = CoachSetup(
        dumbbells = listOf(5.0, 10.0, 15.0, 20.0, 25.0, 30.0),
        gear = setOf(Gear.BENCH),
        daysPerWeek = 3, minutes = 45, start = monday,
    )

    @Test fun lengthSetsTheNumberOfLiftsPlusAbs() {
        assertEquals(3, QuickWorkout.build(home, Focus.FULL, 30, emptyList()).lifts.size)
        assertEquals(4, QuickWorkout.build(home, Focus.FULL, 45, emptyList()).lifts.size)
        assertEquals(5, QuickWorkout.build(home, Focus.FULL, 60, emptyList()).lifts.size)
        assertEquals(1, QuickWorkout.build(home, Focus.FULL, 45, emptyList()).core.size)
        assertTrue(QuickWorkout.build(home.copy(core = false), Focus.FULL, 45, emptyList()).core.isEmpty())
    }

    @Test fun fullBodyHasALowerAPushAndAPull() {
        val day = QuickWorkout.build(home, Focus.FULL, 30, emptyList())
        val ps = day.lifts.map { it.pattern }.toSet()
        assertTrue(ps.any { it == Pattern.SQUAT || it == Pattern.HINGE })
        assertTrue(ps.any { it == Pattern.PUSH_H || it == Pattern.PUSH_V })
        assertTrue(ps.any { it == Pattern.PULL_H || it == Pattern.PULL_V })
        assertEquals(QuickWorkout.LETTER, day.letter)
    }

    @Test fun fullBodyPicksTheMovementTrainedLongestAgo() {
        // Squatted yesterday, never hinged: today hinges.
        val squat = CoachWorkout(1, monday.minusDays(1), "A", listOf(LiftSet(57, 20.0, 10)))
        val day = QuickWorkout.build(home, Focus.FULL, 30, listOf(squat))
        assertTrue(day.lifts.any { it.pattern == Pattern.HINGE })
        assertFalse(day.lifts.any { it.pattern == Pattern.SQUAT })
    }

    @Test fun noLiftTwice() {
        Focus.entries.forEach { f ->
            listOf(30, 45, 60).forEach { m ->
                val ids = QuickWorkout.build(home, f, m, emptyList()).all.map { it.exercise.id }
                assertEquals("$f $m", ids.size, ids.toSet().size)
            }
        }
    }

    @Test fun everyLiftFitsTheGearAndHasAWeightWhenItTakesOne() {
        Focus.entries.forEach { f ->
            QuickWorkout.build(home, f, 60, emptyList()).all.forEach { l ->
                assertTrue("${l.exercise.name} fits", QuickWorkout.fits(l.exercise, home))
                if (l.exercise.equipment == Equipment.DUMBBELL) {
                    val w = l.target.weight
                    assertTrue("${l.exercise.name} has a weight", w != null && w in home.dumbbells)
                }
            }
        }
    }

    @Test fun pushIsAllPushing() {
        val day = QuickWorkout.build(home.copy(core = false), Focus.PUSH, 45, emptyList())
        day.lifts.forEach { assertTrue(it.exercise.name, it.exercise.muscle in setOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)) }
    }

    @Test fun absIsAllAbs() {
        val day = QuickWorkout.build(home, Focus.ABS, 45, emptyList())
        assertTrue(day.lifts.isNotEmpty())
        day.lifts.forEach { assertEquals(MuscleGroup.CORE, it.exercise.muscle) }
    }

    @Test fun shuffleAndSwapChangeTheLifts() {
        val a = QuickWorkout.build(home, Focus.FULL, 45, emptyList())
        val b = QuickWorkout.build(home, Focus.FULL, 45, emptyList(), seed = 1)
        assertNotEquals(a.lifts.map { it.exercise.id }, b.lifts.map { it.exercise.id })
        val swapped = QuickWorkout.build(home, Focus.FULL, 45, emptyList(), swaps = mapOf(0 to 1))
        assertNotEquals(a.lifts[0].exercise.id, swapped.lifts[0].exercise.id)
        assertEquals(a.lifts[1].pattern, swapped.lifts[1].pattern)
    }

    @Test fun weightsFollowWhatWasLogged() {
        // Goblet squats at 20 felt easy at the top of the range: next time goes up.
        val easy = CoachWorkout(1, monday.minusDays(3), null, (0..2).map { LiftSet(57, 20.0, 12, setIndex = it, rir = 3) })
        val day = QuickWorkout.build(home, Focus.LOWER, 30, listOf(easy))
        val goblet = day.lifts.first { it.exercise.id == 57L }
        assertEquals(25.0, goblet.target.weight!!, 0.0)
    }

    @Test fun similarKeepsTheMovementFirstAndFitsTheGear() {
        val like = QuickWorkout.similar(4, home) // dumbbell bench press
        assertTrue(like.isNotEmpty())
        assertFalse(like.any { it.id == 4L })
        assertTrue(like.first().muscle == MuscleGroup.CHEST || like.first().muscle == MuscleGroup.SHOULDERS)
        like.forEach { assertTrue(it.name, QuickWorkout.fits(it, home)) }
        // No barbell, cables or bar in this setup.
        assertFalse(like.any { it.equipment == Equipment.BARBELL || it.equipment == Equipment.CABLE })
    }

    @Test fun similarForAnExtraUsesItsMuscle() {
        val like = QuickWorkout.similar(40, home, exclude = setOf(41)) // dumbbell curl
        assertTrue(like.isNotEmpty())
        // Biceps lifts first; back lifts only after them, as loose fits.
        assertEquals(MuscleGroup.BICEPS, like.first().muscle)
        val firstOther = like.indexOfFirst { it.muscle != MuscleGroup.BICEPS }
        if (firstOther >= 0) assertTrue(like.drop(firstOther).none { it.muscle == MuscleGroup.BICEPS })
        assertFalse(like.any { it.id == 41L })
    }
}

class SwapOptionsTest {
    private val dumbbellsOnly = CoachSetup(
        dumbbells = listOf(5.0, 10.0, 15.0, 20.0, 25.0), gear = emptySet(),
        start = LocalDate.of(2026, 1, 5),
    )

    @Test fun floorPressWithOnlyDumbbellsStillHasChoicesAtEveryLevel() {
        val opts = QuickWorkout.swapOptions(96, dumbbellsOnly)
        val fits = opts.map { it.fit }.toSet()
        assertTrue(QuickWorkout.Fit.CLOSE in fits)
        assertTrue(QuickWorkout.Fit.GOOD in fits)
        assertTrue(QuickWorkout.Fit.LOOSE in fits)
        assertTrue(opts.size >= 6)
        assertTrue(opts.any { it.exercise.id == 10L }) // push-up
        assertTrue(opts.any { it.exercise.id == 29L }) // dumbbell shoulder press
        opts.forEach { assertTrue(it.exercise.name, QuickWorkout.fits(it.exercise, dumbbellsOnly)) }
        // Closest first.
        assertEquals(opts.sortedBy { it.fit.ordinal }, opts)
    }

    @Test fun pickedLiftWinsInTheBuild() {
        val day = QuickWorkout.build(dumbbellsOnly, Focus.PUSH, 30, emptyList(), picked = mapOf(0 to 10L))
        assertEquals(10L, day.lifts[0].exercise.id)
    }

    @Test fun `the ab wheel is never suggested, since setup can't say you own one`() {
        val gym = CoachSetup(
            dumbbells = listOf(10.0, 20.0, 30.0), gear = Gear.entries.toSet(), start = LocalDate.of(2026, 1, 5),
        )
        (0 until 20).forEach { seed ->
            val day = QuickWorkout.build(gym, Focus.ABS, 60, emptyList(), seed = seed)
            assertTrue(day.all.none { it.exercise.id == 82L })
        }
        assertTrue(QuickWorkout.swapOptions(79L, gym).none { it.exercise.id == 82L })
    }

    @Test fun `the library has a big home list, each with a picture and steps`() {
        val home = ExerciseLibrary.all.filter { it.equipment == Equipment.DUMBBELL || it.equipment == Equipment.BODYWEIGHT }
        assertTrue("only ${home.size}", home.size >= 200)
        assertTrue(home.all { ExerciseDemos.demoFor(it.id) != null })
        assertTrue(home.all { ExerciseDemos.steps(it.id).isNotEmpty() })
        assertEquals(ExerciseLibrary.all.size, ExerciseLibrary.all.map { it.id }.toSet().size)
        assertEquals(ExerciseLibrary.all.size, ExerciseLibrary.all.map { it.name }.toSet().size)
    }

    @Test fun `bench lifts need a bench and bar lifts need a bar`() {
        val noBench = CoachSetup(dumbbells = listOf(10.0, 20.0), start = LocalDate.of(2026, 1, 5))
        val incline = ExerciseLibrary.all.first { it.name == "Incline Fly (Dumbbell)" }
        val squat = ExerciseLibrary.all.first { it.name == "Squat (Dumbbell)" }
        val pike = ExerciseLibrary.all.first { it.name == "Hanging Pike" }
        assertFalse(QuickWorkout.fits(incline, noBench))
        assertTrue(QuickWorkout.fits(incline, noBench.copy(gear = setOf(Gear.BENCH))))
        assertTrue(QuickWorkout.fits(squat, noBench))
        assertFalse(QuickWorkout.fits(pike, noBench.copy(gear = setOf(Gear.BENCH))))
    }

    @Test fun `swap lists stay short and put the same move first`() {
        val gym = CoachSetup(dumbbells = listOf(10.0, 20.0, 30.0), gear = Gear.entries.toSet(), start = LocalDate.of(2026, 1, 5))
        ExerciseLibrary.all.forEach { e ->
            assertTrue(e.name, QuickWorkout.swapOptions(e.id, gym).size <= 22)
        }
        val pushUp = QuickWorkout.swapOptions(10L, gym)
        val diamond = ExerciseLibrary.all.first { it.name == "Wide Push-up" }.id
        assertEquals(QuickWorkout.Fit.CLOSE, pushUp.first { it.exercise.id == diamond }.fit)
    }
}
