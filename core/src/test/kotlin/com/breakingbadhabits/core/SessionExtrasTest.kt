package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SessionExtrasTest {
    private val today = LocalDate.of(2026, 3, 4)
    private val setup = CoachSetup(
        dumbbells = listOf(10.0, 15.0, 20.0, 25.0, 30.0), daysPerWeek = 3, minutes = 45, core = true,
        start = CoachSetup.mondayOf(today),
    )

    @Test
    fun `a workout started from a plan day gets that day's warm-up, finisher and cool-down`() {
        val week = Coach.weeks(setup, emptyList(), today).first()
        week.days.forEach { day ->
            val extras = SessionExtras.of(day.all.map { it.exercise to it.target.weight }, setup, day.letter, week.block)!!
            assertEquals(day.warmUp, extras.warmUp)
            assertEquals(day.cardio, extras.cardio)
            assertEquals(day.stretch, extras.stretch)
        }
    }

    @Test
    fun `a swapped first lift gets its own light set`() {
        val press = ExerciseLibrary.all.first { it.name == "Shoulder Press (Dumbbell)" }
        val extras = SessionExtras.of(listOf(press to 20.0), setup, null)!!
        assertTrue(extras.warmUp.last(), extras.warmUp.last().startsWith("Light set: Shoulder Press (Dumbbell), 10 lb each"))
    }

    @Test
    fun `nothing to warm up for an abs-only workout`() {
        val bug = ExerciseLibrary.all.first { it.name == "Dead Bug" }
        assertNull(SessionExtras.of(listOf(bug to null), setup, "A"))
    }
}
