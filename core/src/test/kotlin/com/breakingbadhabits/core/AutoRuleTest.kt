package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test fun `the food diary is checked by hand, only once food with calories arrived`() {
        val rule = AutoRule.FoodDiaryComplete
        assertEquals(0, rule.progress(HealthDay(day, caloriesIn = 1200.0), 1))
        assertTrue(rule.allowsHand(HealthDay(day, caloriesIn = 1200.0)))
        // A vitamin alone (no calories) is not food.
        assertFalse(rule.allowsHand(HealthDay(day, caloriesIn = 0.0, mealsLogged = 0)))
        assertFalse(rule.allowsHand(null))
        assertEquals("1,200 kcal logged in Cronometer today", rule.status(HealthDay(day, caloriesIn = 1200.0), 1))
        assertEquals("No food logged yet", rule.status(HealthDay(day), 1))
    }

    @Test fun `calorie cap needs something logged`() {
        val rule = AutoRule.CaloriesAtMost(2200)
        assertEquals(0, rule.progress(HealthDay(day), 1))
        assertEquals(0, rule.progress(HealthDay(day, caloriesIn = 0.0), 1))
        assertEquals(1, rule.progress(HealthDay(day, caloriesIn = 1900.0, mealsLogged = 3), 1))
        assertEquals(0, rule.progress(HealthDay(day, caloriesIn = 2500.0, mealsLogged = 3), 1))
        // With a food diary quest, only a day it's checked counts.
        assertEquals(0, rule.progress(HealthDay(day, caloriesIn = 900.0, diaryComplete = false), 1))
        assertEquals("900 of 2,200 kcal · Mark Food diary complete to count",
            rule.status(HealthDay(day, caloriesIn = 900.0, diaryComplete = false), 1))
        assertEquals(1, rule.progress(HealthDay(day, caloriesIn = 900.0, diaryComplete = true), 1))
    }

    @Test fun `exercise matches any listed kind`() {
        val rule = AutoRule.Exercise(setOf(ExerciseKind.YOGA, ExerciseKind.PILATES))
        assertEquals(1, rule.progress(HealthDay(day, exercises = setOf(ExerciseKind.PILATES)), 1))
        assertEquals(0, rule.progress(HealthDay(day, exercises = setOf(ExerciseKind.RUNNING)), 1))
    }
}
