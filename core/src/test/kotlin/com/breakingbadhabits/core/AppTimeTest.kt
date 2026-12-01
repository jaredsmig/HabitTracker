package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class AppTimeTest {
    private val day = LocalDate.of(2026, 11, 30)
    private val piano = AutoRule.AppTime("com.drumeo", 15)

    private fun d(minutes: Int?) = HealthDay(day, appMinutes = minutes?.let { mapOf("com.drumeo" to it) }.orEmpty())

    @Test fun `done once the day's minutes reach the goal`() {
        assertEquals(0, piano.progress(d(12), 1))
        assertEquals(1, piano.progress(d(15), 1))
        assertEquals(1, piano.progress(d(40), 1))
        assertEquals(0, piano.progress(d(null), 1))
        assertEquals(0, piano.progress(null, 1))
        // Another app's time doesn't count.
        assertEquals(0, piano.progress(HealthDay(day, appMinutes = mapOf("com.duolingo" to 60)), 1))
    }

    @Test fun `status lines say how far along it is`() {
        assertEquals("12 of 15 min in Pianote today", piano.status(d(12), 1))
        assertEquals("Done: 18 min in Pianote", piano.status(d(18), 1))
        assertEquals("No time in Pianote read yet", piano.status(null, 1))
        assertEquals("Auto: 15 min in Pianote", piano.describe)
        assertEquals("Duolingo", AutoRule.AppTime("com.duolingo", 10).appName)
        assertEquals("Reader", AutoRule.AppTime("org.example.reader", 10).appName)
    }

    @Test fun `codes round trip and bad codes decode to none`() {
        assertEquals("apptime:com.drumeo:15", HabitCodec.encode(piano))
        assertEquals(piano, HabitCodec.decodeAutoRule("apptime:com.drumeo:15"))
        assertEquals(piano, HabitCodec.decodeAutoRule("apptime:com.drumeo:15+hand"))
        assertTrue(HabitCodec.decodeHandToo(HabitCodec.encodeAuto(piano, handToo = true)))
        listOf(
            "apptime", "apptime:", "apptime:com.drumeo", "apptime:com.drumeo:", "apptime:com.drumeo:0",
            "apptime:com.drumeo:-5", "apptime:com.drumeo:abc", "apptime:com.drumeo:99999", "apptime:drumeo:15",
            "apptime::15", "apptime:com..drumeo:15", "apptime:com.drumeo:15:3", "apptime:1com.x:15",
        ).forEach { assertEquals(it, AutoRule.None, HabitCodec.decodeAutoRule(it)) }
    }

    @Test fun `its data arrives per app, and none of it is Health Connect`() {
        assertEquals(AutoSource.APP_TIME, piano.source)
        assertTrue(piano.arrived(d(0)))
        assertFalse(piano.arrived(d(null)))
        assertFalse(piano.arrived(null))
        assertFalse(piano.arrived(HealthDay(day, appMinutes = mapOf("com.duolingo" to 5))))
        assertFalse(d(30).healthReported)
        assertTrue(AutoSource.APP_TIME.arrived(d(0)))
        assertFalse(AutoSource.APP_TIME.arrived(null))
    }

    private fun quest(schedule: Schedule = Schedule.Daily) = Habit(id = 1, name = "Piano", emoji = "🎹",
        schedule = schedule, autoRule = piano, createdOn = day.minusDays(1))

    @Test fun `a read day with too little time is a real miss, never excused`() {
        // Usage was read both days: yesterday 0 minutes, today 20.
        val health = mapOf(
            day.minusDays(1) to HealthDay(day.minusDays(1), appMinutes = mapOf("com.drumeo" to 0)),
            day to d(20),
        )
        val ledger = Ledger.compute(listOf(quest()), emptyList(), health, day.minusDays(1), day, rules = PenaltyRules.COOK)
        assertTrue(ledger.day(day)!!.habits.single().complete)
        val yesterday = ledger.day(day.minusDays(1))!!.habits.single()
        assertFalse(yesterday.complete)
        assertFalse(yesterday.excused)
    }

    @Test fun `a day usage was never read is excused only where missing data is`() {
        // Health Connect spoke yesterday, but usage wasn't read: that says nothing about the app.
        val health = mapOf(day.minusDays(1) to HealthDay(day.minusDays(1), steps = 4000))
        val cook = Ledger.compute(listOf(quest()), emptyList(), health, day.minusDays(1), day, rules = PenaltyRules.COOK)
        assertTrue(cook.day(day.minusDays(1))!!.habits.single().excused)
        val knocks = Ledger.compute(listOf(quest()), emptyList(), health, day.minusDays(1), day, rules = PenaltyRules.KNOCKS)
        val y = knocks.day(day.minusDays(1))!!.habits.single()
        assertFalse(y.excused)
        assertFalse(y.complete)
    }

    @Test fun `a week usage was read at all is judged`() {
        val sunday = day.with(DayOfWeek.SUNDAY).plusWeeks(1)
        val monday = sunday.minusDays(6)
        val q = Habit(id = 1, name = "Piano", emoji = "🎹", schedule = Schedule.TimesPerWeek(3), autoRule = piano,
            createdOn = monday)
        val health = mapOf(monday to HealthDay(monday, appMinutes = mapOf("com.drumeo" to 20)),
            monday.plusDays(1) to HealthDay(monday.plusDays(1), appMinutes = mapOf("com.drumeo" to 3)))
        val read = Ledger.compute(listOf(q), emptyList(), health, monday, sunday.plusDays(1), rules = PenaltyRules.COOK)
        // Never read all week: the week can't be judged in a forgiving tier.
        val silent = Ledger.compute(listOf(q), emptyList(), emptyMap(), monday, sunday.plusDays(1), rules = PenaltyRules.COOK)
        assertEquals(0, silent.day(sunday)!!.heatMisses)
        assertTrue(read.day(sunday)!!.heatMisses > 0)
    }
}
