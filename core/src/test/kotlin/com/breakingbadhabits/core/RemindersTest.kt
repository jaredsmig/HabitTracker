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
        assertEquals("+20 heat at midnight, less with each one you finish. Finish 3 more to lose no XP tonight.", e.body)
    }

    @Test fun `evening above the safe line only names the heat`() {
        assertEquals("+4 heat at midnight, less with each one you finish.", Reminders.evening(ten(9))!!.body)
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

    // ---- cards: the newer notification styles (a count ring and plain words)

    @Test fun `morning card counts what is left and what is done`() {
        val c = Reminders.morningCard(day(listOf(habit(1), habit(2), habit(3)), listOf(Checkin(1, mon, 1))))!!
        assertEquals("2 quests today", c.title)
        assertEquals("1 of 3 done already.", c.body)
        assertEquals(1, c.done)
        assertEquals(3, c.total)
        assertEquals("[SYSTEM] Daily quests available", c.classic.title)
    }

    @Test fun `morning card with nothing done yet`() {
        val c = Reminders.morningCard(day(listOf(habit(1))))!!
        assertEquals("1 quest today", c.title)
        assertEquals("Nothing checked off yet.", c.body)
        assertEquals(0, c.done)
        assertEquals(1, c.total)
    }

    @Test fun `cards leave skipped and snoozed quests out of the count`() {
        val marks = listOf(DayMark(2, mon, MarkKind.SKIP))
        val c = Reminders.morningCard(day(listOf(habit(1), habit(2), habit(3)), marks = marks))!!
        assertEquals(0, c.done)
        assertEquals(2, c.total)
    }

    @Test fun `cards say nothing when the classic message would say nothing`() {
        assertNull(Reminders.morningCard(day(emptyList())))
        assertNull(Reminders.morningCard(null))
        assertNull(Reminders.eveningCard(ten(10)))
    }

    @Test fun `evening card keeps the stakes and is urgent when heat is coming`() {
        val c = Reminders.eveningCard(ten(5))!!
        assertEquals("5 quests left today", c.title)
        assertEquals("+20 heat at midnight, less with each one you finish. Finish 3 more to lose no XP tonight.", c.body)
        assertEquals(5, c.done)
        assertEquals(10, c.total)
        assertTrue(c.urgent)
        assertEquals("[SYSTEM] 5 quests left", c.classic.title)
    }

    @Test fun `evening card with no heat at stake is calm`() {
        val c = Reminders.eveningCard(
            Ledger.compute(listOf(habit(1, Schedule.TimesPerWeek(3))), emptyList(), emptyMap(), mon, mon)
        )!!
        assertEquals("No heat at stake tonight.", c.body)
        assertTrue(!c.urgent)
    }

    @Test fun `samples are made up and complete`() {
        listOf(Reminders.sampleMorning, Reminders.sampleEvening).forEach {
            assertTrue(it.total > 0)
            assertTrue(it.done in 0 until it.total)
            assertTrue(it.title.isNotBlank() && it.body.isNotBlank() && it.classic.title.isNotBlank())
        }
    }

    @Test fun `cards carry counts only`() {
        val c = Reminders.eveningCard(ten(5))!!
        assertTrue((c.title + c.body).none { it == '$' || it == '%' })
    }

    // ---- nudge: one quest, when it's late or its streak is at risk

    /** Quests 1..n, [streakDays] perfect days before today, then the given check-ins today. */
    private fun streaky(n: Int, streakDays: Int, today: List<Long> = emptyList(), flexible: Set<Long> = emptySet()): Ledger {
        val start = mon.minusDays(streakDays.toLong())
        val habits = (1L..n).map {
            Habit(it, "Quest $it", "⭐", if (it in flexible) Schedule.TimesPerWeek(3) else Schedule.Daily, createdOn = start)
        }
        val checkins = (0 until streakDays).flatMap { d -> (1L..n).map { Checkin(it, start.plusDays(d.toLong()), 1) } } +
            today.map { Checkin(it, mon, 1) }
        return Ledger.compute(habits, checkins, emptyMap(), start, mon)
    }

    private val start = 8 * 60
    private val end = 20 * 60

    @Test fun `a quest past its usual time is named, with its streak`() {
        val n = Reminders.nudge(streaky(2, 4), mapOf(1L to 9 * 60 + 10), nowMinute = 9 * 60 + 40, startMinute = start, endMinute = end)!!
        assertEquals("⭐ Quest 1", n.title)
        assertEquals("You're usually done by 9:10am. Your 4-day streak ends at midnight.", n.body)
        assertTrue(n.urgent)
        assertEquals("[SYSTEM] Quest 1", n.classic.title)
    }

    @Test fun `not late until the grace period has passed`() {
        assertNull(Reminders.nudge(streaky(2, 4), mapOf(1L to 9 * 60), nowMinute = 9 * 60 + 29, startMinute = start, endMinute = end))
    }

    @Test fun `with no streak the late nudge just names the time`() {
        val n = Reminders.nudge(streaky(1, 0), mapOf(1L to 7 * 60 + 40), nowMinute = 9 * 60, startMinute = start, endMinute = end)!!
        assertEquals("You're usually done by 7:40am.", n.body)
        assertTrue(!n.urgent)
    }

    @Test fun `among late quests the one highest on Today's list wins, not the biggest streak`() {
        // Quest 2 is usually done first, so it sits above quest 1 on Today, even though
        // quest 2 is flexible and only quest 1's streak breaks tonight.
        val l = streaky(2, 5, flexible = setOf(2L))
        val n = Reminders.nudge(l, mapOf(1L to 10 * 60, 2L to 7 * 60), nowMinute = 11 * 60, startMinute = start, endMinute = end)!!
        assertEquals("⭐ Quest 2", n.title)
    }

    @Test fun `with your own dragged order, the first late quest in it wins`() {
        val l = streaky(2, 5)
        val n = Reminders.nudge(l, mapOf(1L to 10 * 60, 2L to 7 * 60), nowMinute = 11 * 60, startMinute = start,
            endMinute = end, manualOrder = true)!!
        assertEquals("⭐ Quest 1", n.title)
    }

    @Test fun `a quest isn't named for its streak before its usual time`() {
        // Quest 1 is usually done at 9pm: at 3pm it is neither late nor fair game for the streak nudge.
        val l = streaky(1, 6)
        assertNull(Reminders.nudge(l, mapOf(1L to 21 * 60), nowMinute = 15 * 60, startMinute = start, endMinute = end))
    }

    @Test fun `a done quest is never named`() {
        assertNull(Reminders.nudge(streaky(2, 4, today = listOf(1L)), mapOf(1L to 9 * 60), nowMinute = 11 * 60, startMinute = start, endMinute = end))
    }

    @Test fun `with nothing late, the biggest streak is named from midday`() {
        val l = streaky(2, 6)
        assertNull(Reminders.nudge(l, emptyMap(), nowMinute = 13 * 60, startMinute = start, endMinute = end))
        val n = Reminders.nudge(l, emptyMap(), nowMinute = 14 * 60, startMinute = start, endMinute = end)!!
        assertEquals("6-day streak on the line. It ends at midnight if this stays open.", n.body)
    }

    @Test fun `no late quest and no streak means no nudge`() {
        assertNull(Reminders.nudge(streaky(2, 1), emptyMap(), nowMinute = 19 * 60, startMinute = start, endMinute = end))
    }

    @Test fun `next check runs every half hour inside the window`() {
        assertEquals(at(8, 0), Reminders.nudgeNextCheck(at(6, 0), start, end, sentToday = false))
        assertEquals(at(10, 30), Reminders.nudgeNextCheck(at(10, 0), start, end, sentToday = false))
        assertEquals(at(8, 0).plusDays(1), Reminders.nudgeNextCheck(at(19, 45), start, end, sentToday = false))
        assertEquals(at(8, 0).plusDays(1), Reminders.nudgeNextCheck(at(10, 0), start, end, sentToday = true))
    }

    @Test fun `the sample nudge is made up and complete`() {
        assertTrue(Reminders.sampleNudge.title.isNotBlank() && Reminders.sampleNudge.total > 0)
    }

    // ---- evening: how many more keep heat from rising

    private fun tenReplay(done: Int, rules: PenaltyRules = PenaltyRules.COOK): Replay {
        val habits = (1L..10L).map { habit(it) }
        return Replay(habits, (1L..done.toLong()).map { Checkin(it, mon, 1) }, emptyMap(), mon, mon, rules = rules)
    }

    @Test fun `the heat count is the fewest quests that keep heat from rising`() {
        val r = tenReplay(2)
        val base = r.run()
        val k = Reminders.toKeepHeatDown(r, base)!!
        assertTrue(k in 1..8)
        fun heatUp(n: Int): Boolean {
            val l = tenReplay(2 + n).run()
            return l.tonightHeat > l.day(mon)!!.heatAtStart
        }
        assertTrue(!heatUp(k))
        assertTrue(heatUp(k - 1))
    }

    @Test fun `the evening card leads with the one number`() {
        val r = tenReplay(2)
        val base = r.run()
        val k = Reminders.toKeepHeatDown(r, base)!!
        val c = Reminders.eveningCard(base, r)!!
        assertEquals("Finish $k more to keep heat down tonight", c.title)
        assertTrue(c.body, c.body.startsWith("Otherwise heat goes up "))
        assertTrue(c.urgent)
        assertEquals(2, c.done)
        assertEquals(10, c.total)
    }

    @Test fun `when heat can't rise the card says so`() {
        val r = tenReplay(9)
        val base = r.run()
        assertEquals(0, Reminders.toKeepHeatDown(r, base))
        val c = Reminders.eveningCard(base, r)!!
        assertEquals("Heat won't rise tonight", c.title)
        assertEquals(false, c.urgent)
    }

    @Test fun `an automatic quest no tap can finish means heat rises regardless`() {
        val steps = Habit(1, "Walk", "•", Schedule.Daily, autoRule = AutoRule.Steps(5000), createdOn = mon)
        val r = Replay(listOf(steps, habit(2)), emptyList(), mapOf(mon to HealthDay(mon, steps = 100)), mon, mon,
            rules = PenaltyRules.COOK)
        val base = r.run()
        assertTrue(base.tonightHeat > base.day(mon)!!.heatAtStart)
        assertNull(Reminders.toKeepHeatDown(r, base))
        assertEquals("Heat goes up tonight", Reminders.eveningCard(base, r)!!.title)
    }
}
