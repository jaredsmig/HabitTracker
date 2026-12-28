package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class ExerciseDemosTest {
    private fun dist(a: Pt, b: Pt) = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())

    @Test fun everyMotionHasADemo() {
        Motion.entries.forEach { assertNotNull("$it has no demo", ExerciseDemos.demos[it]) }
    }

    @Test fun everyCoachLiftHasPicturesAndSteps() {
        ExerciseLibrary.all.forEach { e ->
            assertTrue("${e.name} has no steps", ExerciseDemos.steps(e.id).isNotEmpty())
        }
        // Only a couple of machine-only lifts go without a picture.
        val missing = ExerciseLibrary.all.filter { ExerciseDemos.demoFor(it.id) == null }.map { it.name }
        assertTrue("no picture: $missing", missing.size <= 3)
    }

    @Test fun customExercisesHaveNothing() {
        assertNull(ExerciseDemos.demoFor(ExerciseLibrary.CUSTOM_BASE + 1))
        assertTrue(ExerciseDemos.steps(ExerciseLibrary.CUSTOM_BASE + 1).isEmpty())
    }

    @Test fun limbsKeepTheirLength() {
        ExerciseDemos.demos.forEach { (m, d) ->
            listOf(d.start, d.end).forEach { p ->
                val j = ExerciseDemos.joints(p)
                assertEquals("$m thigh", 20.0, dist(j.hip, j.knee), 0.01)
                assertEquals("$m shin", 20.0, dist(j.knee, j.foot), 0.01)
                assertEquals("$m forearm", 14.0, dist(j.elbow, j.hand), 0.01)
            }
        }
    }

    @Test fun standingPosesStandOnTheFloor() {
        val j = ExerciseDemos.joints(ExerciseDemos.demos.getValue(Motion.SQUAT_GOBLET).end)
        assertEquals(ExerciseDemos.FLOOR.toDouble(), j.foot.y.toDouble(), 0.01)
    }

    @Test fun figuresStayInThePicture() {
        ExerciseDemos.demos.forEach { (m, d) ->
            listOf(d.start, d.end).forEach { p ->
                val j = ExerciseDemos.joints(p)
                listOf(j.head, j.hand, j.hand2, j.foot, j.foot2, j.knee, j.knee2).forEach {
                    assertTrue("$m out of picture: $it", it.x in -2f..102f && it.y in (ExerciseDemos.TOP - 2f)..100f)
                }
            }
        }
    }
}
