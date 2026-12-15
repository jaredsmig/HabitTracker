package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StandingTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val habits = (1L..4L).map { Habit(it, "Quest $it", "•", Schedule.Daily, createdOn = mon) }

    /** Mon and Tue all done; Wed two done, two skipped; today (Thu) one done so far. */
    private fun ledger(): Ledger {
        val checkins = ArrayList<Checkin>()
        listOf(mon, mon.plusDays(1)).forEach { d -> habits.forEach { checkins += Checkin(it.id, d, 1) } }
        checkins += Checkin(1, mon.plusDays(2), 1)
        checkins += Checkin(2, mon.plusDays(2), 1)
        checkins += Checkin(1, mon.plusDays(3), 1)
        val marks = listOf(DayMark(3, mon.plusDays(2), MarkKind.SKIP), DayMark(4, mon.plusDays(2), MarkKind.SKIP))
        return Ledger.compute(habits, checkins, emptyMap(), mon, mon.plusDays(3), marks, rules = PenaltyRules.COOK)
    }

    @Suppress("UNCHECKED_CAST")
    private fun Any?.obj() = this as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Any?.list() = this as List<Any?>

    @Test fun `the report carries the standing the app shows`() {
        val l = ledger()
        val r = Standing.report(l, habits)
        assertEquals(Standing.VERSION, r["version"])
        assertEquals(l.today.toString(), r["asOf"])
        assertEquals("COOK", r["difficulty"].obj()["name"])
        val xp = r["xp"].obj()
        assertEquals(l.totalXp, xp["total"])
        assertEquals(l.level.level, xp["level"])
        assertEquals(l.rank.title, xp["rank"])
        val heat = r["heat"].obj()
        assertEquals(l.heat, heat["now"])
        assertEquals(l.heatLevel.label, heat["level"])
        assertEquals(l.tonightHeat, heat["afterTonight"])
        assertEquals(l.shields, r["shields"].obj()["held"])
        val streaks = r["streaks"].list().map { it.obj() }
        assertEquals(listOf(1L, 2L, 3L, 4L), streaks.map { it["questId"] })
        streaks.forEach { assertEquals(l.streaks[it["questId"]] ?: 0, it["streak"]) }
    }

    @Test fun `every day explains its heat and XP`() {
        val l = ledger()
        val days = Standing.report(l, habits)["days"].list().map { it.obj() }
        assertEquals(4, days.size)
        // Each day starts where the one before ended, so the file can be followed by hand.
        days.zipWithNext().forEach { (a, b) ->
            assertEquals(a["heat"].obj()["after"], b["heat"].obj()["before"])
            assertEquals(a["xp"].obj()["after"], b["xp"].obj()["before"])
        }
        assertEquals(l.heat, days.last()["heat"].obj()["after"])
        assertEquals(l.totalXp, days.last()["xp"].obj()["after"])

        // Wednesday: two of four skipped, both cheap (a third of a miss each).
        val wed = days[2]
        assertEquals(2, wed["quests"].obj()["skipped"])
        assertEquals(Ledger.heatFor(0, 2, 4), wed["heat"].obj()["added"])
        val rows = wed["rows"].list().map { it.obj() }
        assertEquals(listOf(false, false, true, true), rows.map { it["skipped"] })
        assertEquals(listOf(0, 0, 1, 1), rows.map { it["skipsCounted"] })
        assertEquals("Quest 3", rows[2]["name"])

        // Today isn't finished: no night's cooling yet.
        assertEquals(false, days.last()["finished"])
        assertEquals(0, days.last()["heat"].obj()["cooled"])
    }

    @Test fun `the report is plain JSON values`() {
        fun check(v: Any?) {
            when (v) {
                null, is String, is Number, is Boolean -> Unit
                is Map<*, *> -> v.forEach { (k, x) -> assertTrue("key $k", k is String); check(x) }
                is List<*> -> v.forEach(::check)
                else -> throw AssertionError("not a JSON value: ${v::class}")
            }
        }
        check(Standing.report(ledger(), habits))
    }

    @Test fun `a day without a redemption quest says so`() {
        val first = Standing.report(ledger(), habits)["days"].list().first().obj()
        assertNull(first["redemption"])
    }
}
