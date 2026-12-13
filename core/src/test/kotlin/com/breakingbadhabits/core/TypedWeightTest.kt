package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * "No scale? Type your weight": a typed weight checks off the weigh-in quest, counts like the
 * scale for XP and streaks, and a later sync can't undo it. Made-up numbers only.
 */
class TypedWeightTest {
    private val mon = LocalDate.of(2026, 3, 2)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val weigh = Habit(1, "Weigh myself", "⚖️", Schedule.Daily, autoRule = AutoRule.WeightLogged, createdOn = mon)

    private fun scale(d: LocalDate, lb: Double = 170.0) = HealthDay(d, steps = 5_000, weightLb = lb)
    /** What a sync brings on a day without the scale: the phone's steps, no weight. */
    private fun noScale(d: LocalDate) = HealthDay(d, steps = 5_000)

    private fun ledger(health: Map<LocalDate, HealthDay>, checkins: List<Checkin> = emptyList()) =
        Ledger.compute(listOf(weigh), checkins, health, mon, wed, rules = PenaltyRules.COOK)

    @Test fun `parses a typed weight`() {
        assertEquals(182.4, TypedWeight.parse("182.4")!!, 0.0)
        assertEquals(182.4, TypedWeight.parse(" 182,4 ")!!, 0.0)
        assertEquals(182.0, TypedWeight.parse("182")!!, 0.0)
        assertEquals(182.0, TypedWeight.parse("182 lb")!!, 0.0)
        assertEquals(182.0, TypedWeight.parse("182lbs")!!, 0.0)
        assertEquals(182.5, TypedWeight.parse("182.46")!!, 0.0)
        listOf("", "abc", "1.2.3", "-180", "12", "999", "18o").forEach { assertNull(it, TypedWeight.parse(it)) }
    }

    @Test fun `a typed weight completes the weigh-in like the scale`() {
        val typed = HealthDay(tue, typedWeightLb = 171.2)
        assertEquals(1, AutoRule.WeightLogged.progress(typed, 1))
        assertEquals("Typed in: 171.2 lb", AutoRule.WeightLogged.status(typed, 1))
        assertEquals(0, AutoRule.WeightLogged.progress(noScale(tue), 1))
    }

    @Test fun `the scale wins over a typed weight the same day`() {
        val both = scale(tue, 170.0).copy(typedWeightLb = 175.0)
        assertEquals(170.0, both.weighIn!!, 0.0)
        assertEquals("Weighed in: 170.0 lb", AutoRule.WeightLogged.status(both, 1))
    }

    @Test fun `a typed weight alone doesn't say Health Connect reported the day`() {
        assertFalse(HealthDay(tue, typedWeightLb = 171.0).healthReported)
    }

    @Test fun `a typed weight counts like the scale for XP and the streak`() {
        val byScale = ledger(mapOf(mon to scale(mon), tue to scale(tue), wed to scale(wed)))
        val byHand = ledger(mapOf(mon to scale(mon), tue to TypedWeight.merge(noScale(tue), tue, 171.0)!!, wed to scale(wed)))
        val row = byHand.day(tue)!!.habits.single()
        assertTrue(row.complete)
        assertEquals(2, row.streak)
        assertEquals(byScale.day(tue)!!.xp, byHand.day(tue)!!.xp)
        assertEquals(byScale.totalXp, byHand.totalXp)
        assertEquals(byScale.streaks, byHand.streaks)
    }

    @Test fun `a later sync with no weight doesn't undo a typed weight`() {
        // Typed before Health Connect sent anything for the day, then the sync arrives.
        val beforeSync = ledger(mapOf(mon to scale(mon), tue to TypedWeight.merge(null, tue, 171.0)!!))
        val afterSync = ledger(mapOf(mon to scale(mon), tue to TypedWeight.merge(noScale(tue), tue, 171.0)!!))
        for (l in listOf(beforeSync, afterSync)) assertTrue(l.day(tue)!!.habits.single().complete)
        assertEquals(beforeSync.day(tue)!!.xp, afterSync.day(tue)!!.xp)
    }

    @Test fun `merge leaves a day alone without a typed weight`() {
        val day = noScale(tue)
        assertEquals(day, TypedWeight.merge(day, tue, null))
        assertNull(TypedWeight.merge(null, tue, null))
    }

    @Test fun `the weigh-in takes a typed weight, never a bare tap`() {
        assertTrue(weigh.typesWeight)
        assertFalse(weigh.canAllowHand)
        assertFalse(weigh.copy(handToo = true).canAllowHand)
        assertFalse(Habit(2, "Walk", "🚶", Schedule.Daily, autoRule = AutoRule.Exercise(setOf(ExerciseKind.WALKING)),
            createdOn = mon).typesWeight)
    }

    @Test fun `a typed weight moves a weight milestone`() {
        val goal = Milestone(1, "Goal", "🎯", MilestoneMeasure.WEIGHT, 180.0, 170.0, mon, wed.plusDays(30))
        val health = mapOf(tue to TypedWeight.merge(noScale(tue), tue, 175.0)!!)
        val l = Ledger.compute(listOf(weigh), emptyList(), health, mon, wed, rules = PenaltyRules.COOK, milestones = listOf(goal))
        assertEquals(175.0, l.milestones.single().value, 0.0)
    }
}
