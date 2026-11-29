package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AutoRuleTest {
    private val day = LocalDate.of(2026, 11, 29)

    @Test fun `steps complete at the threshold`() {
        val rule = AutoRule.Steps(8000)
        assertEquals(0, rule.progress(HealthDay(day, steps = 7999), 1))
        assertEquals(1, rule.progress(HealthDay(day, steps = 8000), 1))
        assertEquals(0, rule.progress(HealthDay(day), 1))
        assertEquals(0, rule.progress(null, 1))
    }

    @Test fun `any weigh-in counts, no weigh-in does not`() {
        assertEquals(1, AutoRule.WeightLogged.progress(HealthDay(day, weightLb = 181.2), 1))
        assertEquals(0, AutoRule.WeightLogged.progress(HealthDay(day), 1))
    }

    @Test fun `meals count one unit each`() {
        assertEquals(2, AutoRule.MealsLogged.progress(HealthDay(day, mealsLogged = 2), 3))
    }

    @Test fun `calorie cap needs something logged`() {
        val rule = AutoRule.CaloriesAtMost(2200)
        assertEquals(0, rule.progress(HealthDay(day), 1))
        assertEquals(0, rule.progress(HealthDay(day, caloriesIn = 0.0), 1))
        assertEquals(1, rule.progress(HealthDay(day, caloriesIn = 1900.0, mealsLogged = 3), 1))
        assertEquals(0, rule.progress(HealthDay(day, caloriesIn = 2500.0, mealsLogged = 3), 1))
    }

    @Test fun `exercise matches any listed kind`() {
        val rule = AutoRule.Exercise(setOf(ExerciseKind.YOGA, ExerciseKind.PILATES))
        assertEquals(1, rule.progress(HealthDay(day, exercises = setOf(ExerciseKind.PILATES)), 1))
        assertEquals(0, rule.progress(HealthDay(day, exercises = setOf(ExerciseKind.RUNNING)), 1))
    }
}
