package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The calorie limit's modes: Off, Show only, Fixed, Ramp down, Below recent. Made-up numbers. */
class CalorieGoalsTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val kcal = TargetKind.CALORIES_MAX

    private fun food(vararg byDay: Pair<LocalDate, Double>): Map<LocalDate, HealthDay> =
        byDay.associate { (d, n) -> d to HealthDay(d, caloriesIn = n) }

    /** [n] days of intake ending the day before [before], all equal to [value]. */
    private fun flat(before: LocalDate, n: Int, value: Double): Map<LocalDate, HealthDay> =
        (1..n).associate { i -> before.minusDays(i.toLong()).let { it to HealthDay(it, caloriesIn = value) } }

    private fun rampDown(baseline: Int = 2_350, end: Int = 1_900, endDate: LocalDate = mon.plusWeeks(9)) =
        Target(kcal, 2_200, mode = GoalMode.RAMP, endGoal = end, endDate = endDate, baseline = baseline, startDate = mon)

    private fun below(pct: Int = 10, floor: Int? = null) =
        Target(kcal, 2_200, mode = GoalMode.BEAT_RECENT, startDate = mon, pct = pct, floor = floor)

    // ---- Ramp down

    @Test fun `the ramp steps down each Monday to the end goal`() {
        val t = rampDown()
        assertEquals(2_350, Targets.goalFor(t, mon, emptyMap()))
        assertEquals(2_350, Targets.goalFor(t, mon.plusDays(6), emptyMap()))
        assertEquals(2_300, Targets.goalFor(t, mon.plusWeeks(1), emptyMap()))
        assertEquals(2_100, Targets.goalFor(t, mon.plusWeeks(5), emptyMap()))
        assertEquals(1_900, Targets.goalFor(t, mon.plusWeeks(9), emptyMap()))
        assertEquals(1_900, Targets.goalFor(t, mon.plusWeeks(20), emptyMap()))
        assertEquals(-50.0, Targets.rampPerWeek(t)!!, 1e-9)
        assertEquals(GoalBasis.RAMPING, Targets.goalDetail(t, mon.plusWeeks(1), emptyMap()).basis)
        assertEquals(GoalBasis.RAMP_DONE, Targets.goalDetail(t, mon.plusWeeks(9), emptyMap()).basis)
    }

    @Test fun `the down ramp rounds to 10 kcal and never goes under the end goal`() {
        // 2,333 → 1,900 over 7 weeks: −61.86 a week.
        val t = rampDown(baseline = 2_333, endDate = mon.plusWeeks(7))
        val goals = (0L..8L).map { Targets.goalFor(t, mon.plusWeeks(it), emptyMap()) }
        assertTrue(goals.all { it % 10 == 0 })
        assertTrue(goals.all { it >= 1_900 })
        assertEquals(goals.sortedDescending(), goals)
    }

    @Test fun `a baseline already under the end goal is the goal from the start`() {
        val t = rampDown(baseline = 1_800)
        assertEquals(1_900, Targets.goalFor(t, mon, emptyMap()))
        assertNull(Targets.rampPerWeek(t))
    }

    @Test fun `choosing the ramp takes the median of logged days only`() {
        // Ten days of 2,350 and four blank days (0 kcal: a vitamin) that must not drag it down.
        val history = flat(mon, 10, 2_350.0) + (11..14).associate { i ->
            mon.minusDays(i.toLong()).let { it to HealthDay(it, caloriesIn = 0.0) }
        }
        val t = Targets.choose(Target(kcal, 1_900), GoalMode.RAMP, mon, history)
        assertEquals(GoalMode.RAMP, t.mode)
        assertEquals(2_350, t.baseline)
        assertEquals(mon, t.startDate)
    }

    @Test fun `with a diary quest, days marked complete are preferred`() {
        val complete = (1..5).associate { i -> mon.minusDays(i.toLong()).let { it to HealthDay(it, caloriesIn = 2_400.0, diaryComplete = true) } }
        val partial = (6..14).associate { i -> mon.minusDays(i.toLong()).let { it to HealthDay(it, caloriesIn = 900.0, diaryComplete = false) } }
        assertEquals(2_400.0, Targets.recentMedian(kcal, complete + partial, before = mon)!!, 1e-9)
        // Too few complete days: every logged day counts.
        val two = complete.entries.take(2).associate { it.key to it.value }
        assertEquals(900.0, Targets.recentMedian(kcal, two + partial, before = mon)!!, 1e-9)
    }

    // ---- Below recent

    @Test fun `below recent is the median minus the percentage`() {
        assertEquals(1_800, Targets.goalFor(below(), mon, flat(mon, 14, 2_000.0)))
        val d = Targets.goalDetail(below(), mon.plusDays(3), flat(mon, 14, 2_000.0))
        assertEquals(GoalBasis.MEDIAN, d.basis)
        assertEquals(2_000.0, d.median!!, 1e-9)
    }

    @Test fun `below recent never goes under the floor`() {
        // 1,300 − 10% is 1,170: held at the default "Never below" of 1,200.
        val d = Targets.goalDetail(below(), mon, flat(mon, 14, 1_300.0))
        assertEquals(1_200, d.goal)
        assertEquals(GoalBasis.FLOOR, d.basis)
        assertEquals(1_200, kcal.defaultFloor)
        assertEquals(1_500, Targets.goalFor(below(floor = 1_500), mon, flat(mon, 14, 1_300.0)))
    }

    @Test fun `below recent with too little food logged keeps the typed limit`() {
        assertEquals(2_200, Targets.goalFor(below(), mon, flat(mon, 2, 1_500.0)))
        // ...and the floor still wins over a typed limit under it.
        assertEquals(1_500, Targets.goalFor(below(floor = 1_500).copy(goal = 1_000), mon, emptyMap()))
    }

    @Test fun `the replay feeds the diary verdict into the median`() {
        val diary = Habit(1, "Food diary complete", "🍽", Schedule.Daily, autoRule = AutoRule.FoodDiaryComplete,
            createdOn = mon.minusWeeks(4))
        // Two weeks before Monday: complete days at 2,000, other days half-logged at 1,000.
        val days = (1L..14L).map { mon.minusDays(it) }
        val completeDays = days.filter { it.dayOfMonth % 2 == 0 }
        val health = days.associateWith { HealthDay(it, caloriesIn = if (it in completeDays) 2_000.0 else 1_000.0) } +
            (mon to HealthDay(mon, caloriesIn = 500.0))
        val checkins = completeDays.map { Checkin(1, it, 1) }
        val with = Ledger.compute(listOf(diary), checkins, health, mon.minusWeeks(3), mon, targets = listOf(below()))
        assertEquals(1_800, with.day(mon)!!.targets.single().goal)
        // Without the diary quest every logged day counts: median 1,500, limit 1,350.
        val without = Ledger.compute(emptyList(), emptyList(), health, mon.minusWeeks(3), mon, targets = listOf(below()))
        assertEquals(1_350, without.day(mon)!!.targets.single().goal)
    }

    // ---- Show only, Off and storage

    @Test fun `show only is the default and is never judged`() {
        val t = Target.defaults.first { it.kind == kcal }
        assertEquals(GoalMode.SHOW_ONLY, t.mode)
        assertTrue(t.enabled)
        assertTrue(t.showOnly)
        assertFalse(t.judged)
        assertEquals(GoalMode.SHOW_ONLY, Target.decode(null).first { it.kind == kcal }.mode)
        // A stored list without a calorie entry gets the new default too.
        assertEquals(GoalMode.SHOW_ONLY, Target.decode("STEPS:9000:1").first { it.kind == kcal }.mode)
        // Nothing to evaluate: no ring, no over-limit warning, no verdict.
        assertTrue(Targets.evaluate(listOf(t), HealthDay(mon, caloriesIn = 9_000.0), dayOver = true).isEmpty())
        val ledger = Ledger.compute(emptyList(), emptyList(), food(mon to 9_000.0), mon, mon.plusDays(1), targets = listOf(t))
        assertTrue(ledger.day(mon)!!.targets.isEmpty())
    }

    @Test fun `old stored calorie entries keep their meaning`() {
        val on = Target.decode("CALORIES_MAX:2100:1").first { it.kind == kcal }
        assertEquals(GoalMode.FIXED, on.mode)
        assertTrue(on.judged)
        assertEquals(2_100, on.goal)
        val off = Target.decode("CALORIES_MAX:2100:0").first { it.kind == kcal }
        assertEquals(GoalMode.FIXED, off.mode)
        assertFalse(off.enabled)
        assertFalse(off.judged)
        assertFalse(off.showOnly)
    }

    @Test fun `calorie modes round trip`() {
        listOf(
            Target.defaults.first { it.kind == kcal },
            rampDown(),
            below(pct = 15, floor = 1_400),
            Target(kcal, 2_000),
            Target(kcal, 2_000, enabled = false, mode = GoalMode.SHOW_ONLY),
        ).forEach { t -> assertEquals(t, Target.decode(Target.encode(listOf(t))).first { it.kind == kcal }) }
    }

    @Test fun `choosing a mode for the calorie limit`() {
        val history = flat(mon, 14, 2_100.0)
        val fixed = Target(kcal, 2_000)
        assertEquals(GoalMode.SHOW_ONLY, Targets.choose(fixed, GoalMode.SHOW_ONLY, mon, history).mode)
        val b = Targets.choose(fixed, GoalMode.BEAT_RECENT, mon, history)
        assertEquals(1_200, b.floor)
        assertEquals(1_890, Targets.goalFor(b, mon, history))
        val r = Targets.choose(fixed, GoalMode.RAMP, mon, history)
        assertEquals(2_100, r.baseline)
        assertEquals(2_000, r.endGoal)
    }

    @Test fun `a fixed limit is still judged by the day`() {
        val p = Targets.evaluate(listOf(Target(kcal, 2_000)), HealthDay(mon, caloriesIn = 1_800.0), dayOver = true).single()
        assertTrue(p.hit)
        val r = Targets.evaluate(listOf(rampDown()), HealthDay(mon.plusWeeks(1), caloriesIn = 2_320.0), dayOver = true,
            date = mon.plusWeeks(1)).single()
        assertEquals(2_300, r.goal)
        assertFalse(r.hit)
        assertTrue(r.over)
    }
}
