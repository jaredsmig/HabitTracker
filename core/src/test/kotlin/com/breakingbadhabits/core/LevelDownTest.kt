package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Level down: under Classic, a night that ends Hot drains 2% of the current level's span, and
 * one that ends Wanted drains 5%. Forgiving never drains.
 */
class LevelDownTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val fri = mon.plusDays(4)

    private val classic = PenaltyRules.CLASSIC
    private val forgiving = PenaltyRules.FORGIVING

    private fun habit(id: Long) = Habit(id, "h$id", "•", Schedule.Daily, createdOn = mon)
    private val two = listOf(habit(1), habit(2))
    private val ten = (1L..10L).map { habit(it) }

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin>,
        today: LocalDate,
        rules: PenaltyRules = classic,
    ) = Ledger.compute(habits, checkins, emptyMap(), mon, today, rules = rules)

    private fun done(ids: LongRange, vararg days: LocalDate) = days.flatMap { d -> ids.map { Checkin(it, d, 1) } }

    // ------------------------------------------------------------------ the numbers

    @Test fun `the drain is a share of the current level's span`() {
        val level20 = Leveling.totalXpFor(20) + 10 // a week of good days: 7 × 300 = 2,100
        assertEquals(2_100L, Leveling.xpToNext(20))
        assertEquals(42L, classic.xpDrain(heat = 50, totalXp = level20))   // 2% of 2,100
        assertEquals(105L, classic.xpDrain(heat = 75, totalXp = level20))  // 5% of 2,100
        assertEquals(0L, classic.xpDrain(heat = 49, totalXp = level20))    // Warm: nothing
        assertEquals(0L, forgiving.xpDrain(heat = 100, totalXp = level20))
        // Level 1 (one good day, 300): 6 and 15.
        assertEquals(6L, classic.xpDrain(heat = 50, totalXp = 100))
        assertEquals(15L, classic.xpDrain(heat = 75, totalXp = 100))
        assertEquals(0, forgiving.drainPercent(HeatLevel.WANTED))
        assertEquals(2, classic.drainPercent(HeatLevel.HOT))
        assertEquals(5, classic.drainPercent(HeatLevel.WANTED))
        assertTrue(classic.blurb(HeatLevel.HOT).contains("2% of your level drained each night"))
        assertTrue(!forgiving.blurb(HeatLevel.WANTED).contains("drained"))
    }

    // ------------------------------------------------------------------ the replay

    @Test fun `a night that ends hot drains 2 percent of the span`() {
        // Monday perfect (2 × 20 = 40 XP), Tuesday blank (heat 40, Warm: no drain), Wednesday
        // half done: 40 + 20 − 5 = 55, Hot. Level 1's span is 300: 2% is 6.
        val l = ledger(two, done(1L..2L, mon) + done(1L..1L, wed), today = thu)
        assertEquals(0L, l.day(tue)!!.xpDrained)
        val wedDay = l.day(wed)!!
        assertEquals(55, l.heat)
        assertEquals(6L, wedDay.xpDrained)
        assertEquals("earned XP is not mixed with the drain", 20L, wedDay.xp)
        assertEquals(40L + 20L - 6L, l.totalXp)
    }

    @Test fun `a night that ends wanted drains 5 percent of the span`() {
        // Monday perfect (40 XP), Tuesday and Wednesday blank: 80, Wanted. 5% of 300 is 15.
        val l = ledger(two, done(1L..2L, mon), today = thu)
        assertEquals(80, l.heat)
        assertEquals(15L, l.day(wed)!!.xpDrained)
        assertEquals(25L, l.totalXp)
    }

    @Test fun `forgiving drains nothing`() {
        val l = ledger(two, done(1L..2L, mon), today = mon.plusDays(10), rules = forgiving)
        assertEquals(HeatLevel.WANTED, l.heatLevel)
        assertTrue(l.days.values.all { it.xpDrained == 0L })
        assertEquals(40L, l.totalXp)
        assertEquals(0L, l.tonightDrain)
    }

    @Test fun `the drain can take you down a level`() {
        // Ten quests, Monday and Tuesday perfect: 2 × 200 = 400 XP, level 2 (from 300). Then blank.
        val checkins = done(1L..10L, mon, tue)
        val before = ledger(ten, checkins, today = wed)
        assertEquals(400L, before.totalXp)
        assertEquals(2, before.level.level)
        // Thursday night on: Wanted, 5% of level 2's span (400) = 20 a night, until below 300.
        val after = ledger(ten, checkins, today = mon.plusDays(10))
        assertEquals(1, after.level.level)
        assertEquals(Rank.MR_WHITE, after.rank)
        val drained = after.days.values.sumOf { it.xpDrained }
        assertEquals(after.days.values.sumOf { it.xp } - drained, after.totalXp)
        assertTrue(after.days.values.any { it.xpDrained == 20L })
        // Back in level 1, the drain is 5% of its span (300): 15.
        assertTrue(after.days.values.any { it.xpDrained == 15L })
    }

    @Test fun `xp never goes below zero`() {
        // One quest done once (20 XP), then three weeks of nothing.
        val l = ledger(listOf(habit(1)), done(1L..1L, mon), today = mon.plusDays(22))
        assertEquals(0L, l.totalXp)
        assertEquals(20L, l.days.values.sumOf { it.xpDrained })
        assertTrue(l.days.values.all { it.xpDrained >= 0 })
        assertEquals(1, l.level.level)
    }

    @Test fun `cooling below hot stops the drain`() {
        // Tue, Wed blank (80, Wanted). Thursday perfect: 80 − 25 = 55, still Hot. Friday perfect:
        // 30, Warm, and the drain stops.
        val l = ledger(two, done(1L..2L, mon, thu, fri), today = fri.plusDays(1))
        assertEquals(15L, l.day(wed)!!.xpDrained)
        // Thursday's 40 XP is taxed 40% while Wanted: 24. Then 2% of level 1's 300 is 6.
        assertEquals(24L, l.day(thu)!!.xp)
        assertEquals(6L, l.day(thu)!!.xpDrained)
        // Friday starts Hot: 40 taxed 15% is 34. It ends Warm, so nothing drains.
        assertEquals(34L, l.day(fri)!!.xp)
        assertEquals(0L, l.day(fri)!!.xpDrained)
        assertEquals(30, l.heat)
    }

    @Test fun `a pause day drains nothing`() {
        val l = Ledger.compute(two, done(1L..2L, mon), emptyMap(), mon, fri, rules = classic, paused = setOf(thu))
        assertEquals(15L, l.day(wed)!!.xpDrained)
        assertEquals(0L, l.day(thu)!!.xpDrained)
    }

    @Test fun `the replay is deterministic`() {
        val checkins = done(1L..2L, mon, tue) + done(1L..1L, thu)
        val a = ledger(two, checkins, today = mon.plusDays(12))
        val b = ledger(two, checkins.reversed(), today = mon.plusDays(12))
        assertEquals(a.totalXp, b.totalXp)
        assertEquals(a.days.mapValues { it.value.xpDrained }, b.days.mapValues { it.value.xpDrained })
        assertEquals(a.level, b.level)
        // And the same history replayed up to any day gives that day's numbers.
        val mid = ledger(two, checkins, today = mon.plusDays(6))
        (0L..5L).forEach { n ->
            val d = mon.plusDays(n)
            assertEquals(a.day(d)!!.xpDrained, mid.day(d)!!.xpDrained)
        }
    }

    // ------------------------------------------------------------------ tonight

    @Test fun `tonight's drain is what midnight then takes`() {
        // Tuesday blank (40). Today is Wednesday, nothing done yet: tonight would end at 80.
        val today = ledger(two, done(1L..2L, mon), today = wed)
        assertEquals(80, today.tonightHeat)
        assertEquals(15L, today.tonightDrain)
        assertEquals(today.tonightDrain, ledger(two, done(1L..2L, mon), today = thu).day(wed)!!.xpDrained)
        // Doing the whole day cools it to 15: no drain tonight.
        val worked = ledger(two, done(1L..2L, mon, wed), today = wed)
        assertEquals(15, worked.tonightHeat)
        assertEquals(0L, worked.tonightDrain)
    }

    @Test fun `reaching a milestone wipes heat, and with it that night's drain`() {
        val day0 = mon
        val goal = Milestone(
            id = 1, name = "Lighter", emoji = "•", measure = MilestoneMeasure.WEIGHT,
            startValue = 200.0, targetValue = 180.0, startDate = day0, dueDate = day0.plusDays(40),
        )
        val habits = ten
        val checkins = done(1L..10L, day0) // 200 XP on day 0, then nothing: Wanted from day 2
        val reached = day0.plusDays(6)
        val health = mapOf(reached to HealthDay(reached, weightLb = 179.0))
        val without = Ledger.compute(habits, checkins, health, day0, day0.plusDays(8), rules = classic)
        assertTrue(without.day(reached)!!.xpDrained > 0)
        val with = Ledger.compute(habits, checkins, health, day0, day0.plusDays(8), rules = classic,
            milestones = listOf(goal))
        assertTrue(with.day(reached.minusDays(1))!!.xpDrained > 0)
        assertEquals(0L, with.day(reached)!!.xpDrained)
        assertEquals(0, with.day(reached.plusDays(1))!!.heatAtStart)
    }
}
