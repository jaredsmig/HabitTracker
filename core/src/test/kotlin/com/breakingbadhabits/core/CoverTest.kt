package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** "Y isn't needed on days X is done": push-ups and sit-ups covered by a workout. */
class CoverTest {
    private val mon = LocalDate.of(2026, 11, 30)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val workout = Habit(2, "Workout", "•", Schedule.Daily, createdOn = mon)
    private val pushups = Habit(1, "Push-ups", "•", Schedule.Daily, createdOn = mon, coveredBy = setOf(2))
    private val situps = Habit(3, "Sit-ups", "•", Schedule.Daily, createdOn = mon, coveredBy = setOf(2))
    private val all = listOf(pushups, workout, situps)

    private fun row(l: Ledger, d: LocalDate, id: Long) = l.day(d)!!.habits.single { it.habit.id == id }

    // --- Storage ---

    @Test fun `the covering quests ride on the rule string`() {
        assertEquals("none+coveredby:2,5", HabitCodec.encodeAuto(AutoRule.None, false, false, setOf(5, 2)))
        assertEquals("none", HabitCodec.encodeAuto(AutoRule.None, false, false, emptySet()))
    }

    @Test fun `every part decodes alongside the others`() {
        val code = "steps:8000+hand+app+coveredby:2,5"
        assertEquals(AutoRule.Steps(8000), HabitCodec.decodeAutoRule(code))
        assertTrue(HabitCodec.decodeHandToo(code))
        assertTrue(HabitCodec.decodeAppGate(code))
        assertEquals(setOf(2L, 5L), HabitCodec.decodeCoveredBy(code))
        assertEquals(emptySet<Long>(), HabitCodec.decodeCoveredBy("steps:8000+hand+app"))
        assertEquals(setOf(4L), HabitCodec.decodeCoveredBy("none+coveredby:x,4,-1"))
        assertEquals(AutoRule.None, HabitCodec.decodeAutoRule("none+coveredby:2"))
    }

    // --- The rule ---

    @Test fun `a workout covers push-ups and sit-ups`() {
        val l = Ledger.compute(all, listOf(Checkin(2, mon, 1)), emptyMap(), mon, tue)
        for (id in listOf(1L, 3L)) {
            val r = row(l, mon, id)
            assertTrue(r.notNeeded)
            assertFalse(r.due)
            assertEquals(2L, r.coveredBy?.id)
            assertEquals(0L, r.xp)
        }
        assertEquals(1, l.day(mon)!!.heatJudged) // only the workout
        assertTrue(l.day(mon)!!.perfect)
    }

    @Test fun `a workout done by its own data covers too`() {
        val auto = workout.copy(autoRule = AutoRule.Exercise(setOf(ExerciseKind.STRENGTH)))
        val health = mapOf(mon to HealthDay(mon, exercises = setOf(ExerciseKind.STRENGTH)))
        val l = Ledger.compute(listOf(pushups, auto), emptyList(), health, mon, tue)
        assertEquals(2L, row(l, mon, 1).coveredBy?.id)
    }

    @Test fun `any one of several covering quests is enough`() {
        val lift = Habit(4, "Lift", "•", Schedule.Daily, createdOn = mon, autoRule = AutoRule.WorkoutLogged())
        val p = pushups.copy(coveredBy = setOf(2, 4))
        val l = Ledger.compute(listOf(p, workout, lift), emptyList(), mapOf(mon to HealthDay(mon, liftWorkouts = 1)), mon, tue)
        assertEquals(4L, row(l, mon, 1).coveredBy?.id)
    }

    @Test fun `a day without the workout still owes push-ups`() {
        val l = Ledger.compute(all, emptyList(), emptyMap(), mon, tue)
        val r = row(l, mon, 1)
        assertTrue(r.due)
        assertNull(r.coveredBy)
        assertEquals(0, r.streak)
        assertEquals(3, l.day(mon)!!.heatJudged)
    }

    @Test fun `the streak carries over a covered day`() {
        val taps = listOf(Checkin(1, mon, 1), Checkin(2, tue, 1), Checkin(1, wed, 1))
        val l = Ledger.compute(all, taps, emptyMap(), mon, wed)
        assertEquals(1, row(l, tue, 1).streak)
        assertEquals(2, row(l, wed, 1).streak)
    }

    @Test fun `a skip on a covered day is ignored`() {
        val l = Ledger.compute(all, listOf(Checkin(2, mon, 1)), emptyMap(), mon, tue,
            marks = listOf(DayMark(1, mon, MarkKind.SKIP)))
        val r = row(l, mon, 1)
        assertTrue(r.notNeeded)
        assertFalse(r.skipped)
        assertEquals(0, l.day(mon)!!.heatSkips)
    }

    @Test fun `a snooze carried in is still owed`() {
        val l = Ledger.compute(all, listOf(Checkin(2, tue, 1)), emptyMap(), mon, tue,
            marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)))
        val r = row(l, tue, 1)
        assertTrue(r.due)
        assertTrue(r.carried)
        assertNull(r.coveredBy)
    }

    @Test fun `done anyway on a covered day counts once and earns no extra`() {
        val l = Ledger.compute(listOf(pushups, workout), listOf(Checkin(1, mon, 1), Checkin(2, mon, 1)),
            emptyMap(), mon, tue)
        val r = row(l, mon, 1)
        assertFalse(r.due)
        assertTrue(r.notOwed)
        assertEquals(1, l.day(mon)!!.heatJudged)
    }

    @Test fun `a set-day quest shows nothing on a day it isn't due`() {
        val mondays = pushups.copy(schedule = Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        val l = Ledger.compute(listOf(mondays, workout), listOf(Checkin(2, tue, 1)), emptyMap(), mon, tue)
        assertTrue(l.day(tue)!!.habits.none { it.habit.id == 1L })
    }

    @Test fun `a missing or self covering quest is ignored`() {
        for (p in listOf(pushups.copy(coveredBy = setOf(99)), pushups.copy(coveredBy = setOf(1)))) {
            val l = Ledger.compute(listOf(p), listOf(Checkin(1, mon, 1)), emptyMap(), mon, tue)
            assertNull(row(l, mon, 1).coveredBy)
        }
    }

    @Test fun `being covered doesn't cover anything else`() {
        // Sit-ups covered by the workout; push-ups covered by sit-ups. Only a real sit-up check counts.
        val p = pushups.copy(coveredBy = setOf(3))
        val l = Ledger.compute(listOf(p, workout, situps), listOf(Checkin(2, mon, 1)), emptyMap(), mon, tue)
        assertEquals(2L, row(l, mon, 3).coveredBy?.id)
        assertTrue(row(l, mon, 1).due)
    }

    @Test fun `archiving the workout keeps its past covered days`() {
        val taps = listOf(Checkin(1, mon, 1), Checkin(2, tue, 1), Checkin(1, wed, 1))
        val live = Ledger.compute(listOf(pushups, workout), taps, emptyMap(), mon, wed)
        val archived = Ledger.compute(listOf(pushups, workout.copy(archived = true)), taps, emptyMap(), mon, wed)
        assertEquals(2L, row(archived, tue, 1).coveredBy?.id)
        assertEquals(row(live, wed, 1).streak, row(archived, wed, 1).streak)
        assertEquals(live.heat, archived.heat)
        // From then on, nothing covers it: a day with no workout tap is owed.
        assertTrue(row(archived, wed, 1).due)
    }

    @Test fun `two quests that cover each other both count when both are done`() {
        val w = workout.copy(coveredBy = setOf(1))
        val habits = listOf(pushups, w)
        val both = Ledger.compute(habits, listOf(Checkin(1, mon, 1), Checkin(2, mon, 1)), emptyMap(), mon, tue)
        assertTrue(row(both, mon, 1).complete && row(both, mon, 1).due)
        assertTrue(row(both, mon, 2).complete && row(both, mon, 2).due)
        assertEquals(2, both.day(mon)!!.heatJudged)
        val one = Ledger.compute(habits, listOf(Checkin(2, mon, 1)), emptyMap(), mon, tue)
        assertEquals(2L, row(one, mon, 1).coveredBy?.id)
        // Doing more never earns less.
        assertTrue(both.totalXp >= one.totalXp)
    }

    // --- The wrap ---

    @Test fun `the wrap deals the workout first`() {
        val l = Ledger.compute(all, emptyList(), emptyMap(), mon, mon)
        assertEquals(listOf(2L, 1L, 3L), EndOfDayWrap.deck(l.day(mon)!!.habits).map { it.id })
    }

    @Test fun `the wrap passes over covered cards once the workout is done`() {
        val before = Ledger.compute(all, emptyList(), emptyMap(), mon, mon)
        val deck = EndOfDayWrap.deck(before.day(mon)!!.habits)
        val after = Ledger.compute(all, listOf(Checkin(2, mon, 1)), emptyMap(), mon, mon)
        assertEquals(deck.size, EndOfDayWrap.nextOpen(deck, 1, after.day(mon)!!.habits))
        assertEquals(1, EndOfDayWrap.nextOpen(deck, 1, before.day(mon)!!.habits))
    }

    @Test fun `the wrap recap counts covered cards as not needed, not left open`() {
        val p = pushups
        val before = Ledger.compute(listOf(p, workout), listOf(Checkin(1, tue, 1)), emptyMap(), tue, wed)
        val deck = EndOfDayWrap.deck(before.day(wed)!!.habits)
        val after = Ledger.compute(listOf(p, workout), listOf(Checkin(1, tue, 1), Checkin(2, wed, 1)), emptyMap(), tue, wed)
        val r = EndOfDayWrap.recap(before, after, wed, deck)
        assertEquals(1, r.done)
        assertEquals(0, r.leftOpen)
        assertEquals(1, r.notNeeded)
        assertTrue(r.atRisk.isEmpty())
    }
}
