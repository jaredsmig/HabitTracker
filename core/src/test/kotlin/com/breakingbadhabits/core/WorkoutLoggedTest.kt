package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WorkoutLoggedTest {
    private val day = LocalDate.of(2026, 11, 30)

    @Test fun `any finished workout completes it`() {
        val rule = AutoRule.WorkoutLogged()
        assertEquals(1, rule.progress(HealthDay(day, liftWorkouts = 1), 1))
        assertEquals(0, rule.progress(HealthDay(day), 1))
        assertEquals(0, rule.progress(null, 1))
        assertEquals("1 workout finished in Lift", rule.status(HealthDay(day, liftWorkouts = 1), 1))
        assertEquals("No workout finished in Lift yet", rule.status(null, 1))
    }

    @Test fun `a routine filter needs that routine`() {
        val rule = AutoRule.WorkoutLogged(routineId = 7)
        assertEquals(0, rule.progress(HealthDay(day, liftWorkouts = 1, liftRoutines = setOf(3)), 1))
        assertEquals(1, rule.progress(HealthDay(day, liftWorkouts = 2, liftRoutines = setOf(3, 7)), 1))
        assertEquals("A workout is logged, but not from the chosen routine",
            rule.status(HealthDay(day, liftWorkouts = 1, liftRoutines = setOf(3)), 1))
    }

    @Test fun `the app is its own source, so a day without a workout is never excused`() {
        assertEquals(AutoSource.LIFTING, AutoRule.WorkoutLogged().source)
        assertTrue(AutoSource.LIFTING.arrived(null))
        // Lift workouts are not Health Connect data.
        assertFalse(HealthDay(day, liftWorkouts = 1).healthReported)
    }

    @Test fun `codes round trip and old codes still decode`() {
        listOf(AutoRule.WorkoutLogged(), AutoRule.WorkoutLogged(12)).forEach {
            assertEquals(it, HabitCodec.decodeAutoRule(HabitCodec.encode(it)))
        }
        assertEquals("lift", HabitCodec.encode(AutoRule.WorkoutLogged()))
        assertEquals("lift:12", HabitCodec.encode(AutoRule.WorkoutLogged(12)))
        assertEquals(AutoRule.WorkoutLogged(12), HabitCodec.decodeAutoRule("lift:12+hand"))
        assertTrue(HabitCodec.decodeHandToo(HabitCodec.encodeAuto(AutoRule.WorkoutLogged(), handToo = true)))
        assertEquals(AutoRule.None, HabitCodec.decodeAutoRule("lift:legs"))
        // Everything that decoded before still does.
        assertEquals(AutoRule.Steps(8000), HabitCodec.decodeAutoRule("steps:8000"))
        assertEquals(AutoRule.BudgetClean, HabitCodec.decodeAutoRule("ynabclean"))
    }

    @Test fun `a lift quest completes in the replay and a missed day is a real miss`() {
        val quest = Habit(id = 1, name = "Strength", emoji = "🏋️", schedule = Schedule.Daily,
            autoRule = AutoRule.WorkoutLogged(), createdOn = day.minusDays(1))
        val health = mapOf(day to HealthDay(day, liftWorkouts = 1))
        val ledger = Ledger.compute(listOf(quest), emptyList(), health, day.minusDays(1), day,
            rules = PenaltyRules.FORGIVING)
        assertTrue(ledger.day(day)!!.habits.single().complete)
        val yesterday = ledger.day(day.minusDays(1))!!.habits.single()
        assertFalse(yesterday.complete)
        assertFalse(yesterday.excused)
    }
}
