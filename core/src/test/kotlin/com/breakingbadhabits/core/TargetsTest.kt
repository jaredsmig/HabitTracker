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
}
