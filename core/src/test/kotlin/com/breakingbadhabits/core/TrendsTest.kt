package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrendsTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private fun day(n: Long) = mon.plusDays(n)

    @Test fun `periods end today and run oldest first`() {
        val week = Trends.dates(day(6), TrendPeriod.WEEK)
        assertEquals(7, week.size)
        assertEquals(mon, week.first())
        assertEquals(day(6), week.last())
        assertEquals(30, Trends.dates(mon, TrendPeriod.MONTH).size)
        assertEquals(91, Trends.dates(mon, TrendPeriod.QUARTER).size)
    }

    @Test fun `the moving average reads back past the period and leaves gaps where nothing was weighed`() {
        val weights = mapOf(day(-3) to 200.0, day(0) to 198.0, day(1) to 196.0)
        val dates = (0L..12L).map { day(it) }
        val avg = Trends.movingAverage(weights, dates)
        // Monday already sees last Friday's weigh-in.
        assertEquals(199.0, avg[0]!!, 1e-9)
        assertEquals((200.0 + 198.0 + 196.0) / 3, avg[1]!!, 1e-9)
        // Day 3 is the last day the Friday one is in the 7-day window.
        assertEquals((200.0 + 198.0 + 196.0) / 3, avg[3]!!, 1e-9)
        assertEquals(197.0, avg[4]!!, 1e-9)
        assertEquals(196.0, avg[7]!!, 1e-9)
        // A week after the last weigh-in, nothing: a gap, not a zero.
        assertNull(avg[8])
        assertNull(avg[12])
    }

    @Test fun `weight change runs from the first weigh-in of the period to the last`() {
        val weights = mapOf(day(-5) to 210.0, day(1) to 201.4, day(3) to 200.0, day(28) to 198.2)
        val change = Trends.weightChange(weights, (0L..29L).map { day(it) })!!
        assertEquals(day(1), change.from)
        assertEquals(day(28), change.to)
        assertEquals(-3.2, change.deltaLb, 1e-9)
        assertEquals(27, change.days)
        // One weigh-in is not a change.
        assertNull(Trends.weightChange(mapOf(day(1) to 200.0), (0L..6L).map { day(it) }))
    }

    @Test fun `step bars take each day's goal from the replay, not from today's setting`() {
        val health = mapOf(
            day(0) to HealthDay(day(0), steps = 9_000),
            day(1) to HealthDay(day(1), steps = 12_000),
            day(2) to HealthDay(day(2), steps = 6_000),
        )
        fun summary(date: LocalDate, goal: Int) = DaySummary(date, emptyList(), 0, false, 0,
            targets = Targets.evaluate(listOf(Target(TargetKind.STEPS, goal)), health[date], dayOver = true))
        // A goal that moved from day to day (as smart goals will make it).
        val days = mapOf(day(0) to summary(day(0), 8_000), day(1) to summary(day(1), 12_500), day(2) to summary(day(2), 5_000))
        val bars = Trends.dailyBars(TargetKind.STEPS, (0L..3L).map { day(it) }, days, health)
        assertEquals(listOf(8_000.0, 12_500.0, 5_000.0, null), bars.map { it.goal })
        assertEquals(listOf(true, false, true, false), bars.map { it.hit })
        // No data is no bar, not a zero.
        assertNull(bars[3].value)
        assertFalse(bars.any { it.over })
    }

    @Test fun `a smart goal's bars carry the goal each day had, not the typed one`() {
        // Ramp from 6,000 to 10,000 over four weeks, starting this Monday; typed goal 8,000.
        val ramp = Target(TargetKind.STEPS, 8_000, mode = GoalMode.RAMP, endGoal = 10_000,
            endDate = mon.plusWeeks(4), baseline = 6_000, startDate = mon)
        val dates = listOf(day(0), day(7), day(28))
        val health = dates.associateWith { HealthDay(it, steps = 6_500) }
        val ledger = Ledger.compute(emptyList(), emptyList(), health, mon, day(28), targets = listOf(ramp))
        val bars = Trends.dailyBars(TargetKind.STEPS, dates, ledger.days, health)
        assertEquals(dates.map { Targets.goalFor(ramp, it, health).toDouble() }, bars.map { it.goal })
        assertEquals(6_000.0, bars[0].goal)
        assertEquals(10_000.0, bars[2].goal)
        assertEquals(listOf(true, false, false), bars.map { it.hit })
    }

    @Test fun `calorie bars are red over the limit and faded when the diary wasn't complete`() {
        val diary = Habit(1, "Food diary complete", "📔", Schedule.Daily, autoRule = AutoRule.FoodDiaryComplete, createdOn = mon)
        val health = mapOf(
            day(0) to HealthDay(day(0), caloriesIn = 1_900.0, mealsLogged = 3),
            day(1) to HealthDay(day(1), caloriesIn = 2_600.0, mealsLogged = 4),
            day(2) to HealthDay(day(2), caloriesIn = 1_500.0, mealsLogged = 1),
        )
        val ledger = Ledger.compute(
            listOf(diary), listOf(Checkin(1, day(0), 1), Checkin(1, day(1), 1)), health, mon, day(3),
            targets = listOf(Target(TargetKind.CALORIES_MAX, 2_200)),
        )
        val bars = Trends.dailyBars(TargetKind.CALORIES_MAX, (0L..2L).map { day(it) }, ledger.days, health)
        assertEquals(listOf(false, true, false), bars.map { it.over })
        assertEquals(listOf(true, false, true), bars.map { it.hit })
        // Day 2 wasn't marked complete.
        assertEquals(listOf(false, false, true), bars.map { it.dimmed })
        assertTrue(bars.all { it.goal == 2_200.0 })
    }

    @Test fun `without a food diary quest nothing is faded`() {
        val health = mapOf(mon to HealthDay(mon, caloriesIn = 1_900.0))
        val ledger = Ledger.compute(emptyList(), emptyList(), health, mon, day(1),
            targets = listOf(Target(TargetKind.CALORIES_MAX, 2_200)))
        assertFalse(Trends.dailyBars(TargetKind.CALORIES_MAX, listOf(mon), ledger.days, health).single().dimmed)
    }

    @Test fun `three months is thirteen seven-day bars, the newest ending today`() {
        val today = day(90)
        val health = (0L..90L).associate { day(it) to HealthDay(day(it), steps = if (it % 2 == 0L) 12_000 else 6_000) }
        val ledger = Ledger.compute(emptyList(), emptyList(), health, mon, today, targets = listOf(Target(TargetKind.STEPS, 10_000)))
        val bars = Trends.bars(TargetKind.STEPS, today, TrendPeriod.QUARTER, ledger.days, health)
        assertEquals(13, bars.size)
        assertEquals(today, bars.last().to)
        assertEquals(today.minusDays(6), bars.last().from)
        assertTrue(bars.all { it.days == 7 && it.dataDays == 7 })
        // 12,000 and 6,000 alternate: the weekly average misses 10,000 even though some days hit.
        assertFalse(bars.last().hit)
        assertTrue(bars.last().hitDays in 3..4)
        assertEquals(10_000.0, bars.last().goal!!, 1e-9)
    }

    @Test fun `a seven-day calorie bar is over when its average is, and faded when most days were`() {
        val bars = (0L..6L).map { n ->
            TrendBar(day(n), day(n), 2_000.0 + n * 100, 2_200.0, hit = false, over = false, dimmed = n < 4)
        }
        val week = Trends.bucket(bars, 7, atMost = true).single()
        assertEquals(2_300.0, week.value!!, 1e-9)
        assertTrue(week.over)
        assertFalse(week.hit)
        assertTrue(week.dimmed)
        assertEquals(4, week.dimDays)
    }

    @Test fun `xp bars show each day's XP, the heat it ended on, and level-ups`() {
        // Fifteen quests all done: a good day and the perfect boost (120 XP), a few levels in ten days.
        val habits = (1L..15L).map { Habit(it, "h$it", "•", Schedule.Daily, createdOn = mon) }
        val checkins = habits.flatMap { h -> (0L..9L).map { Checkin(h.id, day(it), 1) } }
        val ledger = Ledger.compute(habits, checkins, emptyMap(), mon, day(12))
        val bars = Trends.xpBars(ledger.days, (0L..12L).map { day(it) }, ledger.today, ledger.heat)
        assertEquals(ledger.days.values.sumOf { it.xp }, bars.sumOf { it.xp })
        // Level-ups land on the days the running total first passes each level's threshold.
        var total = 0L
        val expected = (0L..12L).mapNotNull { n ->
            val before = Leveling.progressFor(total).level
            total += ledger.day(day(n))!!.xp - ledger.day(day(n))!!.xpLost
            val after = Leveling.progressFor(total).level
            if (after > before) day(n) to after else null
        }
        assertTrue(expected.size >= 2)
        assertEquals(expected, bars.filter { it.levelUp != null }.map { it.from to it.levelUp })
        // The blank days after it lose XP; the level never ends above the highest one reached.
        assertTrue(ledger.level.level <= expected.last().second)
        // Missed days after the streak add heat; each bar ends on the next day's starting heat.
        assertEquals(ledger.day(day(11))!!.heatAtStart, bars[10].heat)
        assertEquals(ledger.heat, bars.last().heat)
        assertTrue(bars[11].heat!! > 0)
    }

    @Test fun `days before tracking began have no heat and earn nothing`() {
        val ledger = Ledger.compute(emptyList(), emptyList(), emptyMap(), mon, day(1))
        val bars = Trends.xpBars(ledger.days, listOf(day(-2), mon, day(1)), ledger.today, ledger.heat)
        assertNull(bars[0].heat)
        assertEquals(0L, bars[0].xp)
        assertEquals(0, bars[1].heat)
    }

    @Test fun `seven-day xp bars add the XP up and keep the last heat and the highest level`() {
        val bars = (0L..6L).map { XpBar(day(it), day(it), 10L * it, heat = it.toInt(), levelUp = if (it == 2L) 3 else if (it == 5L) 4 else null) }
        val week = Trends.bucketXp(bars, 7).single()
        assertEquals(210L, week.xp)
        assertEquals(6, week.heat)
        assertEquals(4, week.levelUp)
        assertEquals(7, week.days)
    }

    @Test fun `charts start at the first day with data, not with a blank run before it`() {
        // Tracking began on day 27 of a 30-day month; steps came in from day 25.
        val today = day(29)
        val start = day(27)
        val health = (25L..29L).associate { day(it) to HealthDay(day(it), steps = 9_000) }
        val ledger = Ledger.compute(
            listOf(Habit(1, "h", "•", Schedule.Daily, createdOn = start)), listOf(Checkin(1, start, 1)), health, start, today,
            targets = listOf(Target(TargetKind.STEPS, 8_000)),
        )
        val steps = Trends.bars(TargetKind.STEPS, today, TrendPeriod.MONTH, ledger.days, health)
        assertEquals(day(25), steps.first().from)
        assertEquals(5, steps.size)
        val xp = Trends.xpBars(ledger, TrendPeriod.MONTH)
        assertEquals(start, xp.first().from)
        assertEquals(3, xp.size)
        assertTrue(xp.all { it.heat != null })
        // Three months: one short group for the oldest days, the newest still ending today.
        val quarter = Trends.xpBars(ledger, TrendPeriod.QUARTER)
        assertEquals(1, quarter.size)
        assertEquals(start, quarter.single().from)
        assertEquals(today, quarter.single().to)
        // Nothing at all: no bars, so the chart shows its empty state.
        assertTrue(Trends.bars(TargetKind.ACTIVE_CALORIES, today, TrendPeriod.MONTH, ledger.days, health).isEmpty())
    }

    @Test fun `the weight chart starts where its average line does`() {
        val dates = (0L..29L).map { day(it) }
        val weights = mapOf(day(20) to 200.0, day(25) to 199.0)
        assertEquals(day(20), Trends.weightDates(weights, dates).first())
        assertEquals(10, Trends.weightDates(weights, dates).size)
        // A weigh-in just before the period already puts a point on the line on its first day.
        assertEquals(day(0), Trends.weightDates(mapOf(day(-2) to 201.0), dates).first())
        assertTrue(Trends.weightDates(emptyMap(), dates).isEmpty())
    }

    @Test fun `axis tops are round numbers`() {
        assertEquals(10_000.0, Trends.niceCeil(8_412.0), 1e-9)
        assertEquals(2_500.0, Trends.niceCeil(2_350.0), 1e-9)
        assertEquals(20_000.0, Trends.niceCeil(12_000.0), 1e-9)
        assertEquals(50.0, Trends.niceCeil(50.0), 1e-9)
        assertEquals(1.0, Trends.niceCeil(0.0), 1e-9)
    }
}
