package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class RemindersTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday

    private fun habit(id: Long, schedule: Schedule = Schedule.Daily) =
        Habit(id, "h$id", "•", schedule, createdOn = mon)

    private fun day(
        habits: List<Habit>,
        checkins: List<Checkin> = emptyList(),
        marks: List<DayMark> = emptyList(),
        paused: Set<LocalDate> = emptySet(),
    ) = Ledger.compute(habits, checkins, emptyMap(), mon, mon, marks, paused = paused).day(mon)

    @Test fun `morning counts what is still to do`() {
        val m = Reminders.morning(day(listOf(habit(1), habit(2), habit(3)), listOf(Checkin(1, mon, 1))))!!
        assertEquals("[SYSTEM] Daily quests available", m.title)
        assertEquals("2 quests today.", m.body)
    }

    @Test fun `one quest is singular`() {
        assertEquals("1 quest today.", Reminders.morning(day(listOf(habit(1))))!!.body)
        assertEquals("[SYSTEM] 1 quest left", Reminders.evening(day(listOf(habit(1))))!!.title)
    }

    @Test fun `a rest day or a missing day says nothing`() {
        assertNull(Reminders.morning(day(emptyList())))
        assertNull(Reminders.evening(day(emptyList())))
        assertNull(Reminders.morning(null))
        assertNull(Reminders.evening(null))
    }

    @Test fun `evening says nothing once everything is done`() {
        val all = listOf(habit(1), habit(2))
        assertNull(Reminders.evening(day(all, listOf(Checkin(1, mon, 1), Checkin(2, mon, 1)))))
    }

    @Test fun `evening warns about heat when a fixed quest is undone`() {
        val e = Reminders.evening(day(listOf(habit(1), habit(2)), listOf(Checkin(1, mon, 1))))!!
        assertEquals("[SYSTEM] 1 quest left", e.title)
        assertEquals("Heat rises at midnight.", e.body)
    }

    @Test fun `skipped and snoozed quests are not nagged about`() {
        val marks = listOf(DayMark(1, mon, MarkKind.SKIP), DayMark(2, mon, MarkKind.SNOOZE))
        assertNull(Reminders.evening(day(listOf(habit(1), habit(2)), marks = marks)))
        assertNull(Reminders.morning(day(listOf(habit(1), habit(2)), marks = marks)))
    }

    @Test fun `a paused day sends nothing, morning or evening`() {
        val paused = day(listOf(habit(1), habit(2)), paused = setOf(mon))
        assertTrue(paused!!.paused)
        assertNull(Reminders.morning(paused))
        assertNull(Reminders.evening(paused))
    }

    @Test fun `only flexible quests left means no heat warning`() {
        val e = Reminders.evening(day(listOf(habit(1, Schedule.TimesPerWeek(3)))))!!
        assertEquals("No heat at stake tonight.", e.body)
    }

    @Test fun `messages carry counts only`() {
        val e = Reminders.evening(day(listOf(habit(1))))!!
        assertTrue((e.title + e.body).none { it == '$' || it == '%' })
    }

    // ------------------------------------------------------------------ timing

    private fun at(h: Int, m: Int) = LocalDateTime.of(mon, java.time.LocalTime.of(h, m))

    @Test fun `next fire is later today when the time is still ahead`() {
        assertEquals(at(20, 0), Reminders.nextFire(at(7, 30), 20 * 60))
    }

    @Test fun `next fire rolls to tomorrow once the time has passed`() {
        assertEquals(at(8, 0).plusDays(1), Reminders.nextFire(at(21, 15), 8 * 60))
    }

    @Test fun `firing exactly on time schedules tomorrow, not now again`() {
        assertEquals(at(8, 0).plusDays(1), Reminders.nextFire(at(8, 0), 8 * 60))
    }

    @Test fun `delay across midnight`() {
        // 23:50 → 00:10 is twenty minutes.
        assertEquals(20 * 60_000L, Reminders.delayMillis(at(23, 50), 10))
        assertEquals(24 * 60 * 60_000L, Reminders.delayMillis(at(8, 0), 8 * 60))
    }

    @Test fun `out of range times are clamped rather than thrown`() {
        assertEquals(at(23, 59), Reminders.nextFire(at(1, 0), 99_999))
        assertEquals(at(0, 0).plusDays(1), Reminders.nextFire(at(1, 0), -5))
    }

    @Test fun `time labels`() {
        assertEquals("8:00 AM", Reminders.timeLabel(8 * 60))
        assertEquals("8:05 PM", Reminders.timeLabel(20 * 60 + 5))
        assertEquals("12:00 AM", Reminders.timeLabel(0))
        assertEquals("12:30 PM", Reminders.timeLabel(12 * 60 + 30))
    }

    // ---- evening with the stakes (reads the ledger)

    private fun ten(done: Int, rules: PenaltyRules = PenaltyRules.COOK, history: Int = 0): Ledger {
        val habits = (1L..10L).map { habit(it) }
        // [history] perfect days before today, then [done] of ten today.
        val start = mon.minusDays(history.toLong())
        val checkins = (0 until history).flatMap { d -> (1L..10L).map { Checkin(it, start.plusDays(d.toLong()), 1) } } +
            (1L..done.toLong()).map { Checkin(it, mon, 1) }
        return Ledger.compute(habits.map { it.copy(createdOn = start) }, checkins, emptyMap(), start, mon, rules = rules)
    }

    @Test fun `evening names the heat and how many keep the level`() {
        val e = Reminders.evening(ten(5))!!
        assertEquals("[SYSTEM] 5 quests left", e.title)
        // 5 of 10 missed is half a blank day: +20. The Cook's safe line is 75%: 3 more.
        assertEquals("+20 heat at midnight. Finish 3 more to keep your level.", e.body)
    }

    @Test fun `evening above the safe line only names the heat`() {
        assertEquals("+4 heat at midnight.", Reminders.evening(ten(9))!!.body)
    }

    @Test fun `evening with a banked shield says it covers tonight`() {
        val l = ten(5, history = 7)
        assertEquals(1, l.shields)
        val body = Reminders.evening(l)!!.body
        assertTrue(body, body.contains("Your shield covers tonight. Finish 3 more to keep it."))
    }

    @Test fun `evening with the stakes says nothing when all is done`() {
        assertNull(Reminders.evening(ten(10)))
    }
}
