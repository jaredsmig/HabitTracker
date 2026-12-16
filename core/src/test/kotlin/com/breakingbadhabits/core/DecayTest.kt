package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Earning and losing XP: a day pays for its share done, and a day below the tier's safe line loses
 * part of the current level's span. (These replaced Classic's nightly drain; the old drain tests
 * are restated here as decay tests.)
 */
class DecayTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val thu = mon.plusDays(3)
    private val fri = mon.plusDays(4)

    private val teacher = PenaltyRules.TEACHER
    private val cook = PenaltyRules.COOK
    private val knocks = PenaltyRules.KNOCKS

    private fun habit(id: Long) = Habit(id, "h$id", "•", Schedule.Daily, createdOn = mon)
    private fun quests(n: Int) = (1L..n.toLong()).map { habit(it) }

    private fun ledger(
        habits: List<Habit>,
        checkins: List<Checkin>,
        today: LocalDate,
        rules: PenaltyRules = knocks,
        paused: Set<LocalDate> = emptySet(),
    ) = Ledger.compute(habits, checkins, emptyMap(), mon, today, rules = rules, paused = paused)

    private fun done(ids: LongRange, vararg days: LocalDate) = days.flatMap { d -> ids.map { Checkin(it, d, 1) } }
    private fun days(from: LocalDate, n: Int) = (0 until n).map { from.plusDays(it.toLong()) }.toTypedArray()

    // ------------------------------------------------------------------ earning

    @Test fun `a day pays for its share done, however many quests it has`() {
        // Five quests all done and fifty all done pay the same.
        val five = ledger(quests(5), done(1L..5L, mon), today = tue)
        val fifty = ledger(quests(50), done(1L..50L, mon), today = tue)
        assertEquals(Leveling.dayXp(1.0), five.day(mon)!!.xp)
        assertEquals(five.day(mon)!!.xp, fifty.day(mon)!!.xp)
        // And 9 of 10 pays what 45 of 50 does: 90.
        val nine = ledger(quests(10), done(1L..9L, mon), today = tue)
        val fortyFive = ledger(quests(50), done(1L..45L, mon), today = tue)
        assertEquals(90L, nine.day(mon)!!.xp)
        assertEquals(nine.day(mon)!!.xp, fortyFive.day(mon)!!.xp)
    }

    @Test fun `the perfect-day boost is paid only at 100 percent`() {
        assertEquals(120L, Leveling.dayXp(1.0))
        assertEquals(99L, Leveling.dayXp(0.99))
        assertEquals(0L, Leveling.dayXp(null))
        assertEquals(120L, ledger(quests(4), done(1L..4L, mon), today = tue).day(mon)!!.xp)
        assertEquals(75L, ledger(quests(4), done(1L..3L, mon), today = tue).day(mon)!!.xp)
    }

    @Test fun `the heat tax applies to the boost too`() {
        // Monday to Wednesday blank: Wanted. Thursday all done: 120 × 0.5 under the hardest tier.
        val l = ledger(quests(2), done(1L..2L, thu), today = fri)
        assertEquals(HeatLevel.WANTED, HeatLevel.of(l.day(thu)!!.heatAtStart))
        assertEquals(Math.round(120 * knocks.wantedMultiplier), l.day(thu)!!.xp)
        assertEquals(60L, l.day(thu)!!.xp)
    }

    @Test fun `a skip counts as two thirds done for losses but earns nothing`() {
        val l = ledger(quests(3), done(1L..2L, mon), today = tue).day(mon)!!
        assertEquals(2.0 / 3, l.doneShare!!, 1e-9)
        val skipped = Ledger.compute(quests(3), done(1L..2L, mon), emptyMap(), mon, tue,
            marks = listOf(DayMark(3, mon, MarkKind.SKIP))).day(mon)!!
        // Judged (3 − 1/3) / 3 = 0.889, but the skip pays nothing: 2 of 3 done earns 67.
        assertEquals(8.0 / 9, skipped.doneShare!!, 1e-9)
        assertEquals(67L, skipped.xp)
    }

    @Test fun `a day with nothing judged earns and loses nothing`() {
        val weekly = Habit(1, "w", "•", Schedule.TimesPerWeek(3), createdOn = mon)
        // A session done Tuesday counts Tuesday; Wednesday, with the week still on pace, has nothing judged.
        val l = ledger(listOf(weekly), done(1L..1L, tue), today = thu)
        assertNull(l.day(wed)!!.doneShare)
        assertEquals(0L, l.day(wed)!!.xp)
        assertEquals(0L, l.day(wed)!!.xpLost)
    }

    // ------------------------------------------------------------------ the numbers

    @Test fun `the loss is a share of the current level's span`() {
        val level5 = Leveling.totalXpFor(5) + 50 // level 5's span: 7 good days, 700
        assertEquals(700L, Leveling.xpToNext(5))
        // A blank day: ¼, ⅓, ½ of the span.
        assertEquals(175L, teacher.decayFor(0.0, level5))
        assertEquals(233L, cook.decayFor(0.0, level5))
        assertEquals(350L, knocks.decayFor(0.0, level5))
        // At the safe line or above: nothing.
        assertEquals(0L, teacher.decayFor(0.60, level5))
        assertEquals(0L, cook.decayFor(0.75, level5))
        assertEquals(0L, knocks.decayFor(0.90, level5))
        assertEquals(0L, cook.decayFor(1.0, level5))
        // Halfway down from the line: half the blank-day loss.
        assertEquals(88L, teacher.decayFor(0.30, level5))  // 175 × 0.5
        assertEquals(117L, cook.decayFor(0.375, level5))   // 233.3 × 0.5
        assertEquals(175L, knocks.decayFor(0.45, level5))  // 350 × 0.5
    }

    // ------------------------------------------------------------------ the replay

    @Test fun `a blank day loses a third of the span under the cook`() {
        // One quest: Monday done (120 XP, level 1, span 300), Tuesday blank: −100.
        val l = ledger(quests(1), done(1L..1L, mon), today = wed, rules = cook)
        assertEquals(0L, l.day(tue)!!.xp)
        assertEquals(100L, l.day(tue)!!.xpLost)
        assertEquals("earned XP is not mixed with the loss", 120L, l.day(mon)!!.xp)
        assertEquals(20L, l.totalXp)
    }

    @Test fun `three quarters done loses nothing under the cook, half done loses a little`() {
        val four = quests(4)
        val base = done(1L..4L, mon) // 120 XP
        val good = ledger(four, base + done(1L..3L, tue), today = wed, rules = cook)
        assertEquals(0L, good.day(tue)!!.xpLost)
        val half = ledger(four, base + done(1L..2L, tue), today = wed, rules = cook)
        // 300 / 3 × (0.75 − 0.5) / 0.75 = 33.
        assertEquals(33L, half.day(tue)!!.xpLost)
        assertEquals(120L + 50L - 33L, half.totalXp)
    }

    @Test fun `three blank days from mid-level drop the level`() {
        // Eight good days of one quest: 960 XP, halfway into level 3 (700 to 1,200). Then nothing.
        val good = done(1L..1L, *days(mon, 8))
        for (rules in listOf(cook, knocks)) {
            val before = ledger(quests(1), good, today = mon.plusDays(8), rules = rules)
            assertEquals(960L, before.totalXp)
            assertEquals(3, before.level.level)
            val after = ledger(quests(1), good, today = mon.plusDays(11), rules = rules)
            assertTrue("${rules.difficulty}: ${after.totalXp}", after.level.level < 3)
        }
        // The Chemistry Teacher holds two shields by then; three blank days after those are spent
        // drop the level too.
        val teacherAfter = ledger(quests(1), good, today = mon.plusDays(13), rules = teacher)
        assertEquals(2, teacherAfter.days.values.count { it.shieldUsed })
        assertTrue(teacherAfter.level.level < 3)
    }

    @Test fun `xp never goes below zero`() {
        val l = ledger(quests(1), done(1L..1L, mon), today = mon.plusDays(22))
        assertEquals(0L, l.totalXp)
        assertEquals(120L, l.days.values.sumOf { it.xpLost })
        assertTrue(l.days.values.all { it.xpLost >= 0 })
        assertEquals(1, l.level.level)
    }

    @Test fun `a pause day loses nothing`() {
        val l = ledger(quests(2), done(1L..2L, mon), today = fri, paused = setOf(wed))
        assertTrue(l.day(tue)!!.xpLost > 0)
        assertEquals(0L, l.day(wed)!!.xpLost)
        assertNull(l.day(wed)!!.doneShare)
    }

    @Test fun `heat no longer drains xp in any tier`() {
        // Running Wanted with every day done: nothing is lost.
        val two = quests(2)
        val l = ledger(two, done(1L..2L, mon, thu, fri), today = fri.plusDays(1))
        assertEquals(HeatLevel.WANTED, HeatLevel.of(l.day(thu)!!.heatAtStart))
        assertEquals(0L, l.day(thu)!!.xpLost)
        assertEquals(0L, l.day(fri)!!.xpLost)
    }

    @Test fun `the replay is deterministic`() {
        val checkins = done(1L..2L, mon, tue) + done(1L..1L, thu)
        for (rules in Difficulty.entries.map { it.rules }) {
            val a = ledger(quests(2), checkins, today = mon.plusDays(12), rules = rules)
            val b = ledger(quests(2), checkins.reversed(), today = mon.plusDays(12), rules = rules)
            assertEquals(a.totalXp, b.totalXp)
            assertEquals(a.days.mapValues { it.value.xpLost }, b.days.mapValues { it.value.xpLost })
            assertEquals(a.level, b.level)
            // The same history replayed up to any day gives that day's numbers.
            val mid = ledger(quests(2), checkins, today = mon.plusDays(6), rules = rules)
            (0L..5L).forEach { n ->
                val d = mon.plusDays(n)
                assertEquals(a.day(d)!!.xpLost, mid.day(d)!!.xpLost)
                assertEquals(a.day(d)!!.xp, mid.day(d)!!.xp)
            }
        }
    }

    // ------------------------------------------------------------------ tonight

    @Test fun `tonight's loss is what midnight then takes`() {
        val two = quests(2)
        // Monday done (120). Today is Tuesday, nothing done yet: a blank day so far.
        val today = ledger(two, done(1L..2L, mon), today = tue, rules = cook)
        assertEquals(100L, today.tonightLoss)
        assertEquals(today.tonightLoss, ledger(two, done(1L..2L, mon), today = wed, rules = cook).day(tue)!!.xpLost)
        // Doing the whole day: nothing tonight.
        val worked = ledger(two, done(1L..2L, mon, tue), today = tue, rules = cook)
        assertEquals(0L, worked.tonightLoss)
        assertFalse(worked.day(tue)!!.doneShare == null)
    }

    @Test fun `a milestone's payout is not docked and losses still follow the day's share`() {
        val goal = Milestone(
            id = 1, name = "Lighter", emoji = "•", measure = MilestoneMeasure.WEIGHT,
            startValue = 200.0, targetValue = 180.0, startDate = mon, dueDate = mon.plusDays(40),
        )
        val reached = mon.plusDays(6)
        val health = mapOf(reached to HealthDay(reached, weightLb = 179.0))
        val l = Ledger.compute(quests(2), done(1L..2L, mon), health, mon, mon.plusDays(8), rules = knocks,
            milestones = listOf(goal))
        assertEquals(0, l.day(reached.plusDays(1))!!.heatAtStart)
        assertTrue(l.day(reached)!!.xp >= goal.rewardXp)
        // The reached day was blank, so it still loses.
        assertTrue(l.day(reached)!!.xpLost > 0)
    }
}
