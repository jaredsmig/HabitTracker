package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Forgiving heat (The Cook and the Chemistry Teacher) against classic heat (The One Who Knocks),
 * and pause mode, which applies in every tier. The One Who Knocks is the default of
 * [Ledger.compute], so older tests still pin classic heat. Shields are in ShieldsTest.
 */
class ForgivingHeatTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val fri = mon.plusDays(4)

    private val forgiving = PenaltyRules.COOK
    private val classic = PenaltyRules.KNOCKS

    private fun habit(id: Long, schedule: Schedule = Schedule.Daily, auto: AutoRule = AutoRule.None) =
        Habit(id, "h$id", "•", schedule, autoRule = auto, createdOn = mon)

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin> = emptyList(),
        today: LocalDate,
        rules: PenaltyRules = forgiving,
        health: Map<LocalDate, HealthDay> = emptyMap(),
        marks: List<DayMark> = emptyList(),
        paused: Set<LocalDate> = emptySet(),
    ) = Ledger.compute(habits, checkins, health, mon, today, marks, rules = rules, paused = paused)

    private fun all(ids: LongRange, vararg days: LocalDate) =
        days.flatMap { d -> ids.map { Checkin(it, d, 1) } }

    /** One blank day under Forgiving: the full 40, less the night's fade. */
    private val blankDay = Ledger.HEAT_FOR_BLANK_DAY - forgiving.dailyDecay

    // ------------------------------------------------------------------ the numbers

    @Test fun `forgiving taxes less than classic at the same heat levels`() {
        assertEquals(10, forgiving.taxPercent(HeatLevel.HOT))
        assertEquals(25, forgiving.taxPercent(HeatLevel.WANTED))
        assertEquals(25, classic.taxPercent(HeatLevel.HOT))
        assertEquals(50, classic.taxPercent(HeatLevel.WANTED))
        assertEquals(0, forgiving.taxPercent(HeatLevel.WARM))
    }

    @Test fun `the blurb words the tax that applies`() {
        assertTrue(forgiving.blurb(HeatLevel.WANTED).contains("−25%"))
        assertTrue(classic.blurb(HeatLevel.WANTED).contains("−50%"))
        assertEquals(HeatLevel.COLD.blurb, forgiving.blurb(HeatLevel.COLD))
    }

    @Test fun `xp is taxed by the forgiving multiplier once wanted`() {
        val habits = (1L..10L).map { habit(it) }
        // Monday and Tuesday blank: 2 × (40 − 2) = 76, Wanted.
        val l = ledger(habits, listOf(Checkin(1, wed, 1)), today = wed)
        assertEquals(2 * blankDay, l.day(wed)!!.heatAtStart)
        assertEquals(HeatLevel.WANTED, HeatLevel.of(l.day(wed)!!.heatAtStart))
        // One of ten done so far: 10 XP, × 0.75 = 7.5, rounded to 8.
        assertEquals(Math.round(Leveling.dayXp(0.1) * forgiving.wantedMultiplier), l.day(wed)!!.xp)
        assertEquals(8L, l.day(wed)!!.xp)
    }

    @Test fun `heat fades a little every finished day under forgiving only`() {
        val habits = (1L..5L).map { habit(it) }
        assertEquals(blankDay, ledger(habits, today = tue).heat)
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY, ledger(habits, today = tue, rules = classic).heat)
    }

    // ------------------------------------------------------------------ no data, no penalty

    @Test fun `an auto quest missed on a day health connect said nothing is excused`() {
        val h = habit(1, auto = AutoRule.WeightLogged)
        val health = mapOf(mon to HealthDay(mon, weightLb = 180.0)) // nothing at all for Tuesday
        val l = ledger(listOf(h), health = health, today = wed)
        val row = l.day(tue)!!.habits.single()
        assertTrue(row.excused)
        assertFalse(row.complete)
        assertEquals(0, l.heat)
        assertEquals("streak paused, not broken", 1, l.streaks[1L])
        assertFalse("undone is still not a perfect day", l.day(tue)!!.perfect)
    }

    @Test fun `it is a real miss when the day did report but the quest wasn't done`() {
        val h = habit(1, auto = AutoRule.WeightLogged)
        val health = mapOf(
            mon to HealthDay(mon, weightLb = 180.0),
            tue to HealthDay(tue, steps = 4_000), // the phone reported; the scale wasn't used
        )
        val l = ledger(listOf(h), health = health, today = wed)
        assertFalse(l.day(tue)!!.habits.single().excused)
        assertEquals(blankDay, l.heat)
        assertEquals(0, l.streaks[1L])
    }

    @Test fun `classic never excuses missing data`() {
        val h = habit(1, auto = AutoRule.WeightLogged)
        val l = ledger(listOf(h), today = tue, rules = classic)
        assertFalse(l.day(mon)!!.habits.single().excused)
        assertEquals(Ledger.HEAT_FOR_BLANK_DAY, l.heat)
    }

    @Test fun `a budget quest is excused only when ynab was never checked that day`() {
        val h = habit(1, auto = AutoRule.BudgetClean())
        assertEquals(0, ledger(listOf(h), today = tue).heat)
        val checked = mapOf(mon to HealthDay(mon, budgetChecked = true, budgetClean = false))
        assertEquals(blankDay, ledger(listOf(h), health = checked, today = tue).heat)
    }

    @Test fun `a manual quest is never excused`() {
        val l = ledger(listOf(habit(1)), today = tue)
        assertFalse(l.day(mon)!!.habits.single().excused)
        assertEquals(blankDay, l.heat)
    }

    @Test fun `excused quests are left out of purity`() {
        val habits = listOf(habit(1), habit(2, auto = AutoRule.WeightLogged))
        val l = ledger(habits, listOf(Checkin(1, mon, 1)), today = tue)
        assertEquals(100.0, l.purity!!, 1e-9)
    }

    @Test fun `an n-a-week auto quest isn't judged for a week its source was silent`() {
        val h = habit(1, Schedule.TimesPerWeek(3), AutoRule.Exercise(setOf(ExerciseKind.YOGA)))
        val nextMon = mon.plusDays(7)
        assertEquals(0, ledger(listOf(h), today = nextMon).heat)
        // One day of data, no yoga: the week is judged, three sessions short of three, lost on
        // pace Friday, Saturday and Sunday nights: three blank days, each less a day's fade.
        val health = mapOf(wed to HealthDay(wed, steps = 5_000))
        val judged = ledger(listOf(h), health = health, today = nextMon)
        assertEquals(1, judged.day(mon.plusDays(4))!!.heatMisses)
        assertEquals(blankDay, ledger(listOf(h), health = health, today = mon.plusDays(5)).heat)
        assertEquals(Ledger.HEAT_MAX, judged.heat)
    }

    // ------------------------------------------------------------------ pause

    @Test fun `a paused day is not judged, in any tier`() {
        val habits = (1L..5L).map { habit(it) }
        for (rules in Difficulty.entries.map { it.rules }) {
            val l = ledger(habits, today = tue, rules = rules, paused = setOf(mon))
            assertTrue(l.day(mon)!!.paused)
            assertEquals(0, l.heat)
        }
    }

    @Test fun `pause freezes heat both ways and still pays for quests done`() {
        val habits = (1L..5L).map { habit(it) }
        // Monday: five misses. Tuesday: paused, everything done anyway.
        val l = ledger(habits, all(1L..5L, tue), today = wed, rules = classic, paused = setOf(tue))
        assertEquals("no cooling on a pause day", Ledger.HEAT_FOR_BLANK_DAY, l.heat)
        assertFalse(l.day(tue)!!.perfect)
        // Hot (40 heat is Warm: no tax): a whole day done, with the boost, and nothing lost.
        assertEquals(Leveling.dayXp(1.0), l.day(tue)!!.xp)
        assertEquals(0L, l.day(tue)!!.xpLost)
        assertNull(l.day(tue)!!.doneShare)
    }

    @Test fun `a pause keeps streaks alive`() {
        val l = ledger(listOf(habit(1)), all(1L..1L, mon, thu), today = thu, rules = classic, paused = setOf(tue, wed))
        assertEquals(2, l.streaks[1L])
    }

    @Test fun `pause days are stepped over when counting clean days`() {
        val l = ledger(listOf(habit(1)), all(1L..1L, mon, wed), today = wed, paused = setOf(tue))
        assertEquals(2, l.cleanStreak)
    }

    @Test fun `a paused week asks nothing of an n-a-week quest`() {
        assertEquals(2, Ledger.weeklyQuota(3, mon, mon, pausedDays = 4))
        assertEquals(0, Ledger.weeklyQuota(3, mon, mon, pausedDays = 7))
        val week = Pause.range(mon, mon.plusDays(6))
        val l = ledger(listOf(habit(1, Schedule.TimesPerWeek(3))), today = mon.plusDays(7), rules = classic, paused = week)
        assertEquals(0, l.heat)
    }

    @Test fun `pause helpers`() {
        assertEquals(listOf(mon, tue, wed), Pause.range(mon, wed).toList())
        assertTrue(Pause.range(wed, mon).isEmpty())
        assertEquals(tue, Pause.until(setOf(mon, tue, thu), mon))
        assertNull(Pause.until(setOf(mon, tue, thu), wed))
        assertEquals(setOf(mon.minusDays(1)), Pause.resume(setOf(mon.minusDays(1), mon, tue), mon))
    }

    // ------------------------------------------------------------------ redemption

    @Test fun `running hot offers a redemption quest, and meeting it burns extra heat`() {
        val habits = (1L..10L).map { habit(it) }
        val start = 2 * blankDay // after a blank Monday and Tuesday: 76
        // Wednesday: five done, five missed, half the day: 20.
        val l = ledger(habits, all(1L..5L, wed), today = thu)
        val quest = l.day(wed)!!.redemption!!
        // Half of ten quests.
        assertEquals(5, quest.needed)
        assertTrue(quest.met)
        // Half done is not a strong day: no cooling for the work, only redemption and the fade.
        val expected = start + Ledger.HEAT_FOR_BLANK_DAY / 2 -
            forgiving.redemptionCool - forgiving.dailyDecay
        assertEquals(expected, l.heat)
    }

    @Test fun `redemption asks for half the day's quests, rounded up`() {
        assertEquals(8, forgiving.redemptionNeeded(quests = 15, open = 15))
        assertEquals(5, forgiving.redemptionNeeded(quests = 10, open = 10))
        assertEquals(1, forgiving.redemptionNeeded(quests = 1, open = 1))
        // Never more than are left to do (skipped ones can't be finished).
        assertEquals(3, forgiving.redemptionNeeded(quests = 15, open = 3))
        assertEquals("half the day's quests", forgiving.redemptionAsk)
    }

    @Test fun `with many quests the redemption quest asks for more than five`() {
        val habits = (1L..16L).map { habit(it) }
        // Two blank days to run hot, then Wednesday with five done: not enough of sixteen.
        val l = ledger(habits, all(1L..5L, wed), today = thu)
        val quest = l.day(wed)!!.redemption!!
        assertEquals(8, quest.needed)
        assertTrue(!quest.met)
    }

    @Test fun `the redemption quest shows progress while the day is still open`() {
        val habits = (1L..10L).map { habit(it) }
        // Two blank days first, to run hot.
        val quest = ledger(habits, all(1L..2L, wed), today = wed).day(wed)!!.redemption!!
        assertEquals(2, quest.done)
        assertFalse(quest.met)
    }

    @Test fun `a small day asks for half of it`() {
        val habits = listOf(habit(1), habit(2))
        // Four blank days: (40 − 2) a day passes 50 by Wednesday. Half of two is one.
        val l = ledger(habits, today = fri)
        assertEquals(1, l.day(fri)!!.redemption!!.needed)
    }

    @Test fun `no redemption when cool, when paused, or under classic`() {
        val habits = (1L..10L).map { habit(it) }
        assertNull(ledger(habits, today = mon).day(mon)!!.redemption)
        // Two blank days would run hot by Wednesday.
        assertTrue(ledger(habits, today = wed).day(wed)!!.redemption != null)
        assertNull(ledger(habits, today = wed, paused = setOf(wed)).day(wed)!!.redemption)
        assertNull(ledger(habits, today = wed, rules = classic).day(wed)!!.redemption)
    }
}
