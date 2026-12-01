package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TargetsTest {
    private val mon = LocalDate.of(2026, 11, 23)
    private val steps = Target(TargetKind.STEPS, 10_000)
    private val kcal = Target(TargetKind.CALORIES_MAX, 2_200)

    private fun one(t: Target, day: HealthDay?, over: Boolean) = Targets.evaluate(listOf(t), day, over).single()

    @Test fun `a do-at-least target is hit the moment the number is reached`() {
        assertFalse(one(steps, HealthDay(mon, steps = 9_999), over = false).hit)
        val p = one(steps, HealthDay(mon, steps = 10_000), over = false)
        assertTrue(p.hit)
        assertEquals(1f, p.fraction)
    }

    @Test fun `no data is not a hit and reads as empty`() {
        val p = one(steps, null, over = true)
        assertFalse(p.hit)
        assertEquals("—", p.valueText)
        assertEquals(0f, p.fraction)
    }

    @Test fun `staying under calories only counts once the day is over`() {
        val day = HealthDay(mon, caloriesIn = 1_900.0, mealsLogged = 3)
        val live = one(kcal, day, over = false)
        assertFalse(live.hit)
        assertFalse(live.settled)
        assertTrue(one(kcal, day, over = true).hit)
    }

    @Test fun `over the limit or nothing logged is not a hit`() {
        val over = one(kcal, HealthDay(mon, caloriesIn = 2_500.0), over = true)
        assertFalse(over.hit)
        assertTrue(over.over)
        assertFalse(one(kcal, HealthDay(mon), over = true).hit)
    }

    @Test fun `disabled targets are left out`() {
        assertTrue(Targets.evaluate(listOf(steps.copy(enabled = false)), HealthDay(mon, steps = 20_000), true).isEmpty())
    }

    @Test fun `targets are measures only - a hit pays no xp and a miss costs nothing`() {
        val habit = Habit(1, "h", "•", Schedule.Daily, createdOn = mon)
        val checkins = listOf(Checkin(1, mon, 1), Checkin(1, mon.plusDays(1), 1))
        val health = mapOf(mon to HealthDay(mon, steps = 12_000))
        val with = Ledger.compute(listOf(habit), checkins, health, mon, mon.plusDays(2), targets = listOf(steps))
        val without = Ledger.compute(listOf(habit), checkins, health, mon, mon.plusDays(2))
        assertEquals("XP is quests done; a hit target adds nothing", without.totalXp, with.totalXp)
        assertEquals(Leveling.GOOD_DAY_XP.toLong(), with.day(mon)!!.habits.sumOf { it.xp })
        assertEquals(Leveling.dayXp(1.0), with.day(mon)!!.xp)
        // Tuesday missed the step target: still a perfect day, still no heat.
        assertTrue(with.day(mon.plusDays(1))!!.perfect)
        assertEquals(0, with.heat)
        assertTrue(with.day(mon)!!.targets.single().hit)
    }

    @Test fun `settings round trip and tolerate damage`() {
        val list = listOf(steps.copy(goal = 8_000), kcal.copy(enabled = false))
        val back = Target.decode(Target.encode(list))
        assertEquals(8_000, back.first { it.kind == TargetKind.STEPS }.goal)
        assertFalse(back.first { it.kind == TargetKind.CALORIES_MAX }.enabled)
        assertEquals(Target.defaults, Target.decode(null))
        assertEquals(Target.defaults, Target.decode("STEPS:lots:1;JUGGLING:3:1"))
    }

    @Test fun `a calorie limit typed for the day wins over the setting, that day only`() {
        val typed = HealthDay(mon, caloriesIn = 1_900.0, typedCalories = 1_850)
        val p = Targets.evaluate(listOf(kcal), typed, dayOver = true, date = mon).single()
        assertEquals(1_850, p.goal)
        assertEquals(GoalBasis.TYPED, p.basis)
        assertFalse(p.hit)
        // The next day has no typed number: back to the setting.
        val next = Targets.evaluate(listOf(kcal), HealthDay(mon.plusDays(1), caloriesIn = 1_900.0), true, mon.plusDays(1)).single()
        assertEquals(2_200, next.goal)
        assertEquals(GoalBasis.FIXED, next.basis)
    }

    @Test fun `a typed limit wins over a smart goal too`() {
        val ramp = Target(TargetKind.CALORIES_MAX, 2_400, mode = GoalMode.RAMP, endGoal = 2_000,
            endDate = mon.plusWeeks(4), baseline = 2_400, startDate = mon)
        val p = Targets.evaluate(listOf(ramp), HealthDay(mon, typedCalories = 2_310), false, mon).single()
        assertEquals(2_310, p.goal)
        assertEquals(GoalBasis.TYPED, p.basis)
    }

    @Test fun `a typed limit turns on a limit for the day when calories are show only`() {
        val showOnly = Target(TargetKind.CALORIES_MAX, 2_200, mode = GoalMode.SHOW_ONLY)
        val p = Targets.evaluate(listOf(showOnly), HealthDay(mon, caloriesIn = 1_700.0, typedCalories = 1_800), true, mon).single()
        assertEquals(1_800, p.goal)
        assertTrue(p.hit)
        // Without one, show only judges nothing.
        assertTrue(Targets.evaluate(listOf(showOnly), HealthDay(mon, caloriesIn = 1_700.0), true, mon).isEmpty())
        // A calorie target switched off stays off.
        assertTrue(Targets.evaluate(listOf(kcal.copy(enabled = false)), HealthDay(mon, typedCalories = 1_800), true, mon).isEmpty())
    }

    @Test fun `a typed number only touches the calorie limit`() {
        val p = Targets.evaluate(listOf(steps), HealthDay(mon, steps = 9_000, typedCalories = 1_800), false, mon).single()
        assertEquals(10_000, p.goal)
    }

    @Test fun `typed limits are checked for a sensible range`() {
        assertEquals(2_140, Targets.parseTyped("2140"))
        assertEquals(2_140, Targets.parseTyped(" 2,140 "))
        assertEquals(500, Targets.parseTyped("500"))
        assertEquals(9_999, Targets.parseTyped("9999"))
        assertEquals(null, Targets.parseTyped("499"))
        assertEquals(null, Targets.parseTyped("10000"))
        assertEquals(null, Targets.parseTyped("abc"))
        assertEquals(null, Targets.parseTyped(""))
    }
}
