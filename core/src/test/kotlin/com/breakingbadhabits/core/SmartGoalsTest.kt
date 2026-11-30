package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SmartGoalsTest {
    // Made-up numbers throughout. 2026-11-23 is a Monday.
    private val mon = LocalDate.of(2026, 11, 23)
    private val wed = mon.plusDays(2)

    private fun steps(vararg byDay: Pair<LocalDate, Long>): Map<LocalDate, HealthDay> =
        byDay.associate { (d, n) -> d to HealthDay(d, steps = n) }

    /** [n] days of steps ending the day before [before], all equal to [value]. */
    private fun flat(before: LocalDate, n: Int, value: Long): Map<LocalDate, HealthDay> =
        (1..n).associate { i -> before.minusDays(i.toLong()).let { it to HealthDay(it, steps = value) } }

    private fun ramp(
        baseline: Int, end: Int, endDate: LocalDate, kind: TargetKind = TargetKind.STEPS, typed: Int = 8_000,
    ) = Target(kind, typed, mode = GoalMode.RAMP, endGoal = end, endDate = endDate, baseline = baseline, startDate = wed)

    private fun goal(t: Target, d: LocalDate, h: Map<LocalDate, HealthDay> = emptyMap()) = Targets.goalFor(t, d, h)

    // ---- Ramp

    @Test fun `a ramp steps up once a week on Mondays and reaches the goal in the end date's week`() {
        // Started Wednesday; ends Wednesday four weeks on: four Mondays to climb 4,000.
        val t = ramp(6_000, 10_000, wed.plusWeeks(4))
        assertEquals(8_000, goal(t, mon.plusDays(1))) // before it started: the typed goal
        assertEquals(6_000, goal(t, wed))
        assertEquals(6_000, goal(t, mon.plusDays(6))) // still the first week on Sunday
        assertEquals(7_000, goal(t, mon.plusWeeks(1)))
        assertEquals(7_000, goal(t, mon.plusWeeks(1).plusDays(6)))
        assertEquals(8_000, goal(t, mon.plusWeeks(2)))
        assertEquals(9_000, goal(t, mon.plusWeeks(3)))
        assertEquals(10_000, goal(t, mon.plusWeeks(4))) // the end date's week is at the goal
        assertEquals(10_000, goal(t, wed.plusWeeks(4)))
        assertEquals(1_000.0, Targets.rampPerWeek(t)!!, 0.0)
    }

    @Test fun `after the end date the goal stays at the end goal`() {
        val t = ramp(6_000, 10_000, wed.plusWeeks(4))
        assertEquals(10_000, goal(t, wed.plusWeeks(4).plusDays(1)))
        assertEquals(10_000, goal(t, wed.plusWeeks(30)))
        assertEquals(GoalBasis.RAMP_DONE, Targets.goalDetail(t, wed.plusWeeks(9), emptyMap()).basis)
        assertEquals(GoalBasis.RAMPING, Targets.goalDetail(t, wed, emptyMap()).basis)
    }

    @Test fun `ramp values are rounded by kind`() {
        val s = ramp(6_234, 10_000, wed.plusWeeks(4))
        assertEquals(listOf(6_200, 7_200, 8_100, 9_100, 10_000), (0..4L).map { goal(s, mon.plusWeeks(it).plusDays(3)) })
        val m = ramp(21, 30, wed.plusWeeks(4), TargetKind.ACTIVE_MINUTES, typed = 30)
        assertEquals(listOf(21, 23, 26, 28, 30), (0..4L).map { goal(m, mon.plusWeeks(it).plusDays(3)) })
        val k = ramp(333, 400, wed.plusWeeks(4), TargetKind.ACTIVE_CALORIES, typed = 400)
        assertEquals(listOf(330, 350, 370, 380, 400), (0..4L).map { goal(k, mon.plusWeeks(it).plusDays(3)) })
    }

    @Test fun `rounding never takes a step past the goal`() {
        // 9,960 rounds to 10,000, which must not overshoot a 9,990 goal.
        val t = ramp(9_960, 9_990, wed.plusWeeks(4))
        assertEquals(9_990, goal(t, wed))
    }

    @Test fun `a baseline already at or above the goal means the goal from the start`() {
        val t = ramp(11_000, 10_000, wed.plusWeeks(8))
        assertEquals(10_000, goal(t, wed))
        assertEquals(10_000, goal(t, mon.plusWeeks(3)))
        assertEquals(10_000, goal(ramp(10_000, 10_000, wed.plusWeeks(8)), wed))
        assertNull(Targets.rampPerWeek(t))
    }

    @Test fun `an end date in the starting week is the goal at once`() {
        assertEquals(10_000, goal(ramp(6_000, 10_000, wed.plusDays(3)), wed))
    }

    @Test fun `choosing a ramp records today and the recent median as its baseline`() {
        val today = wed
        // 14 days of 6,000 before today, and a big day today that must not count.
        val history = flat(today, 14, 6_000) + steps(today to 30_000L, today.minusDays(20) to 50_000L)
        val t = Targets.choose(Target(TargetKind.STEPS, 8_000), GoalMode.RAMP, today, history)
        assertEquals(GoalMode.RAMP, t.mode)
        assertEquals(today, t.startDate)
        assertEquals(6_000, t.baseline)
        assertEquals(8_000, t.endGoal) // offered: the typed goal
        assertEquals(today.plusWeeks(Targets.DEFAULT_RAMP_WEEKS), t.endDate)
    }

    @Test fun `with too little history the ramp starts from the typed goal`() {
        val history = flat(wed, 2, 3_000)
        val t = Targets.choose(Target(TargetKind.STEPS, 8_000, endGoal = 12_000), GoalMode.RAMP, wed, history)
        assertEquals(8_000, t.baseline)
        assertEquals(12_000, t.endGoal)
        assertEquals(8_000, goal(t, wed))
    }

    @Test fun `a ramp missing its settings falls back to the typed goal`() {
        val t = Target(TargetKind.STEPS, 8_000, mode = GoalMode.RAMP, startDate = wed)
        assertEquals(8_000, goal(t, wed.plusWeeks(2)))
    }

    // ---- Beat recent

    private fun beat(pct: Int = 10, floor: Int? = 5_000) =
        Target(TargetKind.STEPS, 8_000, mode = GoalMode.BEAT_RECENT, startDate = mon, pct = pct, floor = floor)

    @Test fun `the median is the middle day, or the mean of the middle two`() {
        assertEquals(5.0, Targets.median(listOf(9.0, 1.0, 5.0)), 0.0)
        assertEquals(4.5, Targets.median(listOf(9.0, 1.0, 4.0, 5.0)), 0.0)
    }

    @Test fun `beat recent is the median of 14 data days before Monday plus the percentage`() {
        // 14 days before Monday: seven of 6,000 and seven of 7,000 → median 6,500; +10% → 7,150 → 7,200.
        val history = (1..14).associate { i ->
            val d = mon.minusDays(i.toLong())
            d to HealthDay(d, steps = if (i % 2 == 0) 6_000L else 7_000L)
        }
        val g = Targets.goalDetail(beat(), mon, history)
        assertEquals(7_200, g.goal)
        assertEquals(GoalBasis.MEDIAN, g.basis)
        assertEquals(6_500.0, g.median!!, 0.0)
        assertEquals(7_800, goal(beat(pct = 20), mon, history))
        assertEquals(6_500, goal(beat(pct = 0), mon, history))
    }

    @Test fun `only the 14 most recent days with data count, and gaps are skipped`() {
        // Every other day has data: the 14 most recent data days reach back 28 days.
        val history = (1..40).filter { it % 2 == 0 }.associate { i ->
            val d = mon.minusDays(i.toLong())
            d to HealthDay(d, steps = if (i <= 28) 6_000L else 20_000L)
        } + steps(mon.minusDays(1) to 0L) // a zero-step record is not data
        assertEquals(6_600, goal(beat(), mon, history))
    }

    @Test fun `beat recent never goes below the floor`() {
        val history = flat(mon, 14, 3_000)
        val g = Targets.goalDetail(beat(floor = 5_000), mon, history)
        assertEquals(5_000, g.goal)
        assertEquals(GoalBasis.FLOOR, g.basis)
        assertEquals(3_000.0, g.median!!, 0.0)
    }

    @Test fun `with fewer than three data days beat recent uses the floor`() {
        val g = Targets.goalDetail(beat(floor = 5_000), mon.plusDays(3), flat(mon, 2, 12_000))
        assertEquals(5_000, g.goal)
        assertEquals(GoalBasis.FLOOR, g.basis)
        assertNull(g.median)
    }

    @Test fun `beat recent is set on Monday and holds all week`() {
        val before = flat(mon, 14, 6_000)
        // Big days during the week don't move this week's goal...
        val during = before + (0..6L).associate { i -> mon.plusDays(i).let { it to HealthDay(it, steps = 12_000L) } }
        (0..6L).forEach { assertEquals(6_600, goal(beat(), mon.plusDays(it), during)) }
        // ...but next Monday they count: 7 days of 12,000 and the 7 latest of 6,000 → median 9,000.
        assertEquals(9_900, goal(beat(), mon.plusWeeks(1), during))
    }

    @Test fun `active time counts a reported day without a workout as zero`() {
        val history = (1..14).associate { i ->
            val d = mon.minusDays(i.toLong())
            d to HealthDay(d, steps = 5_000, exerciseMinutes = if (i <= 5) 40 else 0)
        }
        assertEquals(0.0, Targets.recentMedian(TargetKind.ACTIVE_MINUTES, history, mon)!!, 0.0)
        assertNull(Targets.recentMedian(TargetKind.ACTIVE_MINUTES, emptyMap(), mon))
    }

    @Test fun `before a smart mode started the typed goal applies`() {
        assertEquals(8_000, goal(beat(), mon.minusDays(1), flat(mon, 14, 6_000)))
    }

    @Test fun `a calorie limit is never smart`() {
        val t = Targets.choose(Target(TargetKind.CALORIES_MAX, 2_200), GoalMode.RAMP, wed, emptyMap())
        assertEquals(GoalMode.FIXED, t.mode)
        val forced = Target(TargetKind.CALORIES_MAX, 2_200, mode = GoalMode.BEAT_RECENT, floor = 3_000, startDate = mon)
        assertEquals(2_200, goal(forced, wed))
    }

    // ---- Storage

    @Test fun `old encodings decode as Fixed`() {
        val back = Target.decode("STEPS:8000:1;CALORIES_MAX:2100:0;ACTIVE_MINUTES:25:1")
        assertTrue(back.all { it.mode == GoalMode.FIXED && !it.smart })
        assertEquals(8_000, back.first { it.kind == TargetKind.STEPS }.goal)
        assertEquals(Target(TargetKind.ACTIVE_MINUTES, 25), back.first { it.kind == TargetKind.ACTIVE_MINUTES })
    }

    @Test fun `a plain Fixed target keeps the old three-field form`() {
        assertEquals("STEPS:8000:1", Target.encode(listOf(Target(TargetKind.STEPS, 8_000))))
    }

    @Test fun `smart settings round trip`() {
        val list = listOf(
            ramp(6_234, 10_000, wed.plusWeeks(8)),
            Target(TargetKind.ACTIVE_MINUTES, 30, mode = GoalMode.BEAT_RECENT, startDate = mon, pct = 15, floor = 20),
            Target(TargetKind.ACTIVE_CALORIES, 400, enabled = false, endGoal = 500, pct = 25), // Fixed, settings kept
            ramp(0, 30, wed.plusWeeks(4), TargetKind.ACTIVE_MINUTES), // a zero baseline is real
        )
        val back = Target.decode(Target.encode(list.take(3)))
        list.take(3).forEach { t -> assertEquals(t, back.first { it.kind == t.kind }) }
        assertEquals(list[3], Target.decode(Target.encode(listOf(list[3]))).first { it.kind == TargetKind.ACTIVE_MINUTES })
    }

    @Test fun `damaged smart fields read as unset`() {
        val back = Target.decode("STEPS:8000:1:WARP:x:not-a-date:::lots:;CALORIES_MAX:2200:1:RAMP:3000:2026-12-01:2000:2026-11-01:10:")
        val s = back.first { it.kind == TargetKind.STEPS }
        assertEquals(GoalMode.FIXED, s.mode)
        assertNull(s.endGoal)
        assertNull(s.endDate)
        assertEquals(Targets.DEFAULT_PCT, s.pct)
        // A smart calorie limit can't exist: it reads as Fixed.
        assertEquals(GoalMode.FIXED, back.first { it.kind == TargetKind.CALORIES_MAX }.mode)
    }

    // ---- Progress and the replay

    @Test fun `progress is judged against the day's goal`() {
        val t = ramp(6_000, 10_000, wed.plusWeeks(4))
        val p = Targets.evaluate(listOf(t), HealthDay(wed, steps = 6_500), dayOver = false, history = emptyMap()).single()
        assertTrue(p.hit)
        assertEquals(6_000, p.goal)
        assertEquals(1f, p.fraction)
        assertEquals(GoalBasis.RAMPING, p.basis)
    }

    @Test fun `calorie budget left and over`() {
        val kcal = Target(TargetKind.CALORIES_MAX, 2_000)
        val under = Targets.evaluate(listOf(kcal), HealthDay(wed, caloriesIn = 500.0), false).single()
        assertEquals(1_500.0, under.left, 0.0)
        assertEquals(.75f, under.leftFraction)
        assertEquals(0f, under.overFraction)
        val over = Targets.evaluate(listOf(kcal), HealthDay(wed, caloriesIn = 2_500.0), true).single()
        assertTrue(over.over)
        assertEquals(500.0, over.overBy, 0.0)
        assertEquals(0f, over.leftFraction)
        assertEquals(.25f, over.overFraction)
        // Capped at one extra lap.
        assertEquals(1f, Targets.evaluate(listOf(kcal), HealthDay(wed, caloriesIn = 9_000.0), true).single().overFraction)
        val empty = Targets.evaluate(listOf(kcal), null, false, date = wed).single()
        assertEquals(1f, empty.leftFraction)
    }

    @Test fun `the replay gives past days the same goals every time`() {
        val habit = Habit(1, "h", "•", Schedule.Daily, createdOn = mon.minusWeeks(4))
        val since = mon.minusWeeks(4)
        val health = (0..60L).associate { i ->
            val d = since.plusDays(i)
            d to HealthDay(d, steps = 5_000L + (i * 137) % 4_000, exerciseMinutes = (i * 7) % 50)
        }
        val targets = listOf(
            Target(TargetKind.STEPS, 8_000, mode = GoalMode.RAMP, endGoal = 10_000, endDate = mon.plusWeeks(4),
                baseline = 6_300, startDate = wed),
            Target(TargetKind.ACTIVE_MINUTES, 30, mode = GoalMode.BEAT_RECENT, startDate = mon.minusWeeks(2),
                pct = 10, floor = 15),
        )
        fun run(today: LocalDate) =
            Ledger.compute(listOf(habit), emptyList(), health, since, today, targets = targets)
        val early = run(mon.plusWeeks(2))
        val later = run(mon.plusWeeks(5))
        val again = run(mon.plusWeeks(5))
        var d = since
        while (d.isBefore(mon.plusWeeks(2))) {
            val a = early.day(d)!!.targets
            assertEquals(a.map { it.goal }, later.day(d)!!.targets.map { it.goal })
            assertEquals(a.map { it.hit }, later.day(d)!!.targets.map { it.hit })
            d = d.plusDays(1)
        }
        assertEquals(later.totalXp, again.totalXp)
        // A day before the ramp started kept the typed goal; one inside it had the ramp's.
        assertEquals(8_000, later.day(mon)!!.targets.first().goal)
        assertEquals(6_300, later.day(wed)!!.targets.first().goal)
        assertEquals(10_000, later.day(mon.plusWeeks(5))!!.targets.first().goal)
    }

    @Test fun `the day's smart goal decides the hit, and a hit pays no xp`() {
        val habit = Habit(1, "h", "•", Schedule.Daily, createdOn = wed)
        val t = ramp(6_000, 10_000, wed.plusWeeks(4))
        val health = steps(wed to 6_100L)
        val with = Ledger.compute(listOf(habit), emptyList(), health, wed, wed, targets = listOf(t))
        val fixed = Ledger.compute(listOf(habit), emptyList(), health, wed, wed, targets = listOf(t.copy(mode = GoalMode.FIXED)))
        assertTrue(with.day(wed)!!.targets.single().hit)
        assertFalse(fixed.day(wed)!!.targets.single().hit)
        // Targets are measures: hitting one changes nothing about XP.
        assertEquals(fixed.totalXp, with.totalXp)
    }
}
