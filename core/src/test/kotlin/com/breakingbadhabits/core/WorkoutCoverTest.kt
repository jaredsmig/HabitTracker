package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Push-ups that aren't needed on a day you worked out. */
class WorkoutCoverTest {
    private val mon = LocalDate.of(2026, 11, 30)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val pushups = Habit(1, "Push-ups", "•", Schedule.Daily, createdOn = mon, offWorkout = true, workoutQuestId = 2)
    private val workout = Habit(2, "Workout", "•", Schedule.Daily, createdOn = mon)
    private val both = listOf(pushups, workout)

    private fun strength(d: LocalDate) = HealthDay(d, exercises = setOf(ExerciseKind.STRENGTH))
    private fun row(l: Ledger, d: LocalDate, id: Long = 1L, habits: List<Habit> = both) =
        l.habitsOn(d, habits).single { it.habit.id == id }

    // --- Storage ---

    @Test fun `the switch is stored on the rule string`() {
        assertEquals("none+offwork:12", HabitCodec.encodeAuto(AutoRule.None, false, false, true, 12))
        assertEquals("none+offwork", HabitCodec.encodeAuto(AutoRule.None, false, false, true, null))
        assertEquals("none", HabitCodec.encodeAuto(AutoRule.None, false, false, false, 12))
    }

    @Test fun `every part decodes alongside the others`() {
        val code = "steps:8000+hand+app+offwork:12"
        assertEquals(AutoRule.Steps(8000), HabitCodec.decodeAutoRule(code))
        assertTrue(HabitCodec.decodeHandToo(code))
        assertTrue(HabitCodec.decodeAppGate(code))
        assertTrue(HabitCodec.decodeOffWorkout(code))
        assertEquals(12L, HabitCodec.decodeWorkoutQuestId(code))

        assertFalse(HabitCodec.decodeOffWorkout("steps:8000+hand+app"))
        assertNull(HabitCodec.decodeWorkoutQuestId("steps:8000+hand+app"))
        assertTrue(HabitCodec.decodeOffWorkout("none+offwork:abc"))
        assertNull(HabitCodec.decodeWorkoutQuestId("none+offwork:abc"))
        assertEquals(AutoRule.None, HabitCodec.decodeAutoRule("none+offwork"))
    }

    // --- The rule ---

    @Test fun `a strength session covers push-ups`() {
        val l = Ledger.compute(both, listOf(Checkin(2, mon, 1)), mapOf(mon to strength(mon)), mon, tue)
        val r = row(l, mon)
        assertTrue(r.notNeeded)
        assertTrue(r.coveredByWorkout)
        assertFalse(r.due)
        assertEquals(1, l.day(mon)!!.heatJudged) // only the workout
        assertTrue(l.day(mon)!!.perfect)
    }

    @Test fun `calisthenics and a Lift workout count, a walk does not`() {
        val health = mapOf(
            mon to HealthDay(mon, exercises = setOf(ExerciseKind.CALISTHENICS)),
            tue to HealthDay(tue, liftWorkouts = 1),
            wed to HealthDay(wed, exercises = setOf(ExerciseKind.WALKING)),
        )
        val l = Ledger.compute(listOf(pushups), emptyList(), health, mon, thu)
        assertTrue(row(l, mon, habits = listOf(pushups)).coveredByWorkout)
        assertTrue(row(l, tue, habits = listOf(pushups)).coveredByWorkout)
        val walk = row(l, wed, habits = listOf(pushups))
        assertTrue(walk.due)
        assertFalse(walk.complete)
        assertEquals(1, l.day(wed)!!.heatJudged)
    }

    @Test fun `checking off the workout quest by hand covers push-ups`() {
        val l = Ledger.compute(both, listOf(Checkin(2, mon, 1)), emptyMap(), mon, tue)
        assertTrue(row(l, mon).coveredByWorkout)
    }

    @Test fun `a rest day still owes push-ups`() {
        val l = Ledger.compute(both, emptyList(), emptyMap(), mon, tue)
        val r = row(l, mon)
        assertTrue(r.due)
        assertFalse(r.notNeeded)
        assertEquals(0, r.streak)
        assertEquals(2, l.day(mon)!!.heatJudged)
    }

    @Test fun `the streak carries over a workout day`() {
        val taps = listOf(Checkin(1, mon, 1), Checkin(1, wed, 1))
        val l = Ledger.compute(both, taps, mapOf(tue to strength(tue)), mon, wed)
        assertEquals(1, row(l, tue).streak)
        assertEquals(2, row(l, wed).streak)
    }

    @Test fun `a skip on a workout day is ignored`() {
        val l = Ledger.compute(both, emptyList(), mapOf(mon to strength(mon)), mon, tue,
            marks = listOf(DayMark(1, mon, MarkKind.SKIP)))
        val r = row(l, mon)
        assertTrue(r.coveredByWorkout)
        assertFalse(r.skipped)
        assertEquals(1, l.day(mon)!!.heatJudged)
    }

    @Test fun `a snooze carried in is still owed`() {
        val l = Ledger.compute(both, emptyList(), mapOf(tue to strength(tue)), mon, tue,
            marks = listOf(DayMark(1, mon, MarkKind.SNOOZE)))
        val r = row(l, tue)
        assertTrue(r.due)
        assertTrue(r.carried)
        assertFalse(r.coveredByWorkout)
    }

    @Test fun `tapped and then worked out counts once`() {
        val l = Ledger.compute(listOf(pushups), listOf(Checkin(1, mon, 1)), mapOf(mon to strength(mon)), mon, tue)
        val r = row(l, mon, habits = listOf(pushups))
        assertFalse(r.due)
        assertTrue(r.notOwed)
        assertEquals(0, l.day(mon)!!.heatJudged)
    }

    @Test fun `a set-day quest shows nothing on a day it isn't due`() {
        val mondays = pushups.copy(schedule = Schedule.Weekly(setOf(DayOfWeek.MONDAY)))
        val l = Ledger.compute(listOf(mondays), emptyList(), mapOf(tue to strength(tue)), mon, tue)
        assertTrue(l.day(tue)!!.habits.none { it.habit.id == 1L })
    }

    @Test fun `a missing or self-pointing workout quest is ignored`() {
        for (id in listOf(99L, 1L)) {
            val p = pushups.copy(workoutQuestId = id)
            val off = Ledger.compute(listOf(p), listOf(Checkin(1, mon, 1)), emptyMap(), mon, tue)
            assertTrue(row(off, mon, habits = listOf(p)).due)
            val lifted = Ledger.compute(listOf(p), emptyList(), mapOf(mon to strength(mon)), mon, tue)
            assertTrue(row(lifted, mon, habits = listOf(p)).coveredByWorkout)
        }
    }

    @Test fun `without the switch a workout changes nothing`() {
        val plain = pushups.copy(offWorkout = false)
        val l = Ledger.compute(listOf(plain), emptyList(), mapOf(mon to strength(mon)), mon, tue)
        assertTrue(row(l, mon, habits = listOf(plain)).due)
    }

    // --- The wrap ---

    @Test fun `the wrap deals the workout before push-ups`() {
        val l = Ledger.compute(both, emptyList(), emptyMap(), mon, mon)
        assertEquals(listOf(2L, 1L), EndOfDayWrap.deck(l.day(mon)!!.habits).map { it.id })
    }

    @Test fun `the wrap passes over push-ups once the workout is done`() {
        val before = Ledger.compute(both, emptyList(), emptyMap(), mon, mon)
        val deck = EndOfDayWrap.deck(before.day(mon)!!.habits)
        val after = Ledger.compute(both, listOf(Checkin(2, mon, 1)), emptyMap(), mon, mon)
        val live = after.day(mon)!!.habits
        assertEquals(deck.size, EndOfDayWrap.nextOpen(deck, 1, live))
        assertEquals(1, EndOfDayWrap.nextOpen(deck, 1, before.day(mon)!!.habits))
    }
}
