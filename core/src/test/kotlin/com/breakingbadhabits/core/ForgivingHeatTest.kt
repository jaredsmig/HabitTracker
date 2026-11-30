package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The Forgiving penalty style, and pause mode (which applies under both styles). Classic is the
 * default of [Ledger.compute], so every older test still pins the original behaviour.
 */
class ForgivingHeatTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val fri = mon.plusDays(4)

    private val forgiving = PenaltyRules.FORGIVING
    private val classic = PenaltyRules.CLASSIC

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

    // ------------------------------------------------------------------ the numbers

    @Test fun `forgiving taxes less than classic at the same heat levels`() {
        assertEquals(10, forgiving.taxPercent(HeatLevel.HOT))
        assertEquals(25, forgiving.taxPercent(HeatLevel.WANTED))
        assertEquals(15, classic.taxPercent(HeatLevel.HOT))
        assertEquals(40, classic.taxPercent(HeatLevel.WANTED))
        assertEquals(0, forgiving.taxPercent(HeatLevel.WARM))
    }

    @Test fun `the blurb words the tax that applies`() {
        assertTrue(forgiving.blurb(HeatLevel.WANTED).contains("−25%"))
        assertTrue(classic.blurb(HeatLevel.WANTED).contains("−40%"))
        assertEquals(HeatLevel.COLD.blurb, forgiving.blurb(HeatLevel.COLD))
    }

    @Test fun `xp is taxed by the forgiving multiplier once wanted`() {
        val habits = (1L..10L).map { habit(it) }
        // Ten misses on Monday: 80, less the daily fade.
        val l = ledger(habits, listOf(Checkin(1, tue, 1)), today = tue)
        assertEquals(10 * Ledger.HEAT_PER_MISS - forgiving.dailyDecay, l.day(tue)!!.heatAtStart)
        val raw = Leveling.XP_PER_UNIT + Leveling.XP_HABIT_COMPLETE
        assertEquals(Math.round(raw * forgiving.wantedMultiplier), l.day(tue)!!.xp)
    }

    @Test fun `heat fades a little every finished day under forgiving only`() {
        val habits = (1L..5L).map { habit(it) }
        assertEquals(5 * Ledger.HEAT_PER_MISS - forgiving.dailyDecay, ledger(habits, today = tue).heat)
        assertEquals(5 * Ledger.HEAT_PER_MISS, ledger(habits, today = tue, rules = classic).heat)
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
        assertEquals(Ledger.HEAT_PER_MISS - forgiving.dailyDecay, l.heat)
        assertEquals(0, l.streaks[1L])
    }

    @Test fun `classic never excuses missing data`() {
        val h = habit(1, auto = AutoRule.WeightLogged)
        val l = ledger(listOf(h), today = tue, rules = classic)
        assertFalse(l.day(mon)!!.habits.single().excused)
        assertEquals(Ledger.HEAT_PER_MISS, l.heat)
    }

    @Test fun `a budget quest is excused only when ynab was never checked that day`() {
        val h = habit(1, auto = AutoRule.BudgetClean)
        assertEquals(0, ledger(listOf(h), today = tue).heat)
        val checked = mapOf(mon to HealthDay(mon, budgetChecked = true, budgetClean = false))
        assertEquals(Ledger.HEAT_PER_MISS - forgiving.dailyDecay, ledger(listOf(h), health = checked, today = tue).heat)
    }

    @Test fun `a manual quest is never excused`() {
        val l = ledger(listOf(habit(1)), today = tue)
        assertFalse(l.day(mon)!!.habits.single().excused)
        assertEquals(Ledger.HEAT_PER_MISS - forgiving.dailyDecay, l.heat)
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
        // One day of data, no yoga: the week is judged, three sessions short.
        val health = mapOf(wed to HealthDay(wed, steps = 5_000))
        val judged = ledger(listOf(h), health = health, today = nextMon)
        // 24 heat on Sunday night, less one day's fade (heat was zero until then).
        assertEquals(3 * Ledger.HEAT_PER_MISS - forgiving.dailyDecay, judged.heat)
    }

    // ------------------------------------------------------------------ shields

    @Test fun `three perfect days earn a shield`() {
        val l = ledger(listOf(habit(1)), all(1L..1L, mon, tue, wed), today = thu)
        assertEquals(1, l.shields)
        assertEquals(0, l.shieldProgress)
        assertEquals(2, ledger(listOf(habit(1)), all(1L..1L, mon, tue), today = wed).shieldProgress)
    }

    @Test fun `a shield absorbs a day of misses and keeps the streak`() {
        val l = ledger(listOf(habit(1)), all(1L..1L, mon, tue, wed), today = fri) // Thursday missed
        assertTrue(l.day(thu)!!.shieldUsed)
        assertEquals(0, l.shields)
        assertEquals(0, l.heat)
        assertEquals(3, l.streaks[1L])
        assertEquals(3, l.day(thu)!!.habits.single().streak)
    }

    @Test fun `without a shield the same day costs heat and the streak`() {
        val l = ledger(listOf(habit(1)), all(1L..1L, mon, tue), today = thu) // Wednesday missed, no shield yet
        assertFalse(l.day(wed)!!.shieldUsed)
        assertEquals(Ledger.HEAT_PER_MISS - forgiving.dailyDecay, l.heat)
        assertEquals(0, l.streaks[1L])
    }

    @Test fun `shields cap at two and are never earned under classic`() {
        val days = (0L..8L).map { mon.plusDays(it) }.toTypedArray()
        val l = ledger(listOf(habit(1)), all(1L..1L, *days), today = mon.plusDays(9))
        assertEquals(forgiving.maxShields, l.shields)
        assertEquals(0, l.shieldProgress)
        assertEquals(0, ledger(listOf(habit(1)), all(1L..1L, *days), today = mon.plusDays(9), rules = classic).shields)
    }

    @Test fun `a shield does not cover a skip, which was a choice`() {
        val habits = listOf(habit(1), habit(2))
        val l = ledger(
            habits, all(1L..2L, mon, tue, wed), today = fri,
            marks = listOf(DayMark(1, thu, MarkKind.SKIP)), // and quest 2 is simply missed on Thursday
        )
        assertTrue(l.day(thu)!!.shieldUsed)
        assertEquals(Ledger.HEAT_PER_SKIP - forgiving.dailyDecay, l.heat)
    }

    // ------------------------------------------------------------------ pause

    @Test fun `a paused day is not judged, under either style`() {
        val habits = (1L..5L).map { habit(it) }
        for (rules in listOf(classic, forgiving)) {
            val l = ledger(habits, today = tue, rules = rules, paused = setOf(mon))
            assertTrue(l.day(mon)!!.paused)
            assertEquals(0, l.heat)
        }
    }

    @Test fun `pause freezes heat both ways and pays xp without the perfect bonus`() {
        val habits = (1L..5L).map { habit(it) }
        // Monday: five misses. Tuesday: paused, everything done anyway.
        val l = ledger(habits, all(1L..5L, tue), today = wed, rules = classic, paused = setOf(tue))
        assertEquals("no cooling on a pause day", 5 * Ledger.HEAT_PER_MISS, l.heat)
        assertFalse(l.day(tue)!!.perfect)
        val each = (Leveling.XP_PER_UNIT + Leveling.XP_HABIT_COMPLETE).toLong()
        assertEquals(5 * each, l.day(tue)!!.xp)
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
        val start = 10 * Ledger.HEAT_PER_MISS - forgiving.dailyDecay // after Monday
        // Tuesday: five done, five missed.
        val l = ledger(habits, all(1L..5L, tue), today = wed)
        val quest = l.day(tue)!!.redemption!!
        assertEquals(forgiving.redemptionQuests, quest.needed)
        assertTrue(quest.met)
        val expected = start + 5 * Ledger.HEAT_PER_MISS - Ledger.HEAT_COOL_ACTIVE -
            forgiving.redemptionCool - forgiving.dailyDecay
        assertEquals(expected, l.heat)
    }

    @Test fun `the redemption quest shows progress while the day is still open`() {
        val habits = (1L..10L).map { habit(it) }
        val quest = ledger(habits, all(1L..2L, tue), today = tue).day(tue)!!.redemption!!
        assertEquals(2, quest.done)
        assertFalse(quest.met)
    }

    @Test fun `it never asks for more quests than the day has`() {
        val habits = listOf(habit(1), habit(2))
        // Four days of two misses: (16 - 2) a day reaches 56.
        val l = ledger(habits, today = fri)
        assertEquals(2, l.day(fri)!!.redemption!!.needed)
    }

    @Test fun `no redemption when cool, when paused, or under classic`() {
        val habits = (1L..10L).map { habit(it) }
        assertNull(ledger(habits, today = mon).day(mon)!!.redemption)
        assertNull(ledger(habits, today = tue, paused = setOf(tue)).day(tue)!!.redemption)
        assertNull(ledger(habits, today = tue, rules = classic).day(tue)!!.redemption)
    }
}
