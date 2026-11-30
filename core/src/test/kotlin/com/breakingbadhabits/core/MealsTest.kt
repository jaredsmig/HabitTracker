package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class MealsTest {
    private fun r(hhmm: String, type: String? = null) = Meals.Record(LocalTime.parse(hhmm), type)

    @Test fun `nothing logged is no meals`() {
        assertEquals(Meals.Count(0, emptyList()), Meals.count(emptyList()))
    }

    @Test fun `labelled records count once per meal type`() {
        val c = Meals.count(listOf(r("08:00", "Breakfast"), r("08:10", "Breakfast"), r("12:30", "Lunch"), r("19:00", "Lunch")))
        assertEquals(2, c.meals)
        assertEquals(listOf("Breakfast", "Breakfast", "Lunch", "Lunch"), c.countedAs)
    }

    @Test fun `unlabelled records either side of the hour are one sitting`() {
        val c = Meals.count(listOf(r("12:55"), r("13:05")))
        assertEquals(1, c.meals)
        assertEquals(listOf("Meal 1 (no label)", "Meal 1 (no label)"), c.countedAs)
    }

    @Test fun `a sitting runs on while each record is under 45 minutes after the last`() {
        assertEquals(1, Meals.count(listOf(r("12:00"), r("12:40"), r("13:20"))).meals)
        // Exactly 45 minutes is a new sitting.
        assertEquals(2, Meals.count(listOf(r("12:00"), r("12:45"))).meals)
    }

    @Test fun `unlabelled sittings far apart are separate meals, numbered in time order`() {
        val c = Meals.count(listOf(r("18:30"), r("07:45")))
        assertEquals(2, c.meals)
        assertEquals(listOf("Meal 2 (no label)", "Meal 1 (no label)"), c.countedAs)
    }

    @Test fun `an unlabelled sitting near a labelled meal joins it`() {
        val c = Meals.count(listOf(r("12:10", "Lunch"), r("12:30"), r("12:50"), r("19:00")))
        assertEquals(2, c.meals)
        assertEquals(listOf("Lunch", "Lunch", "Lunch", "Meal 1 (no label)"), c.countedAs)
    }

    @Test fun `an unlabelled sitting joins the nearest labelled meal`() {
        val c = Meals.count(listOf(r("09:00", "Breakfast"), r("09:50", "Snack"), r("09:40")))
        assertEquals(2, c.meals)
        assertEquals("Snack", c.countedAs[2])
    }
}
