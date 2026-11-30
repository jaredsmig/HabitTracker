package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Leveling that makes sense: XP is quests done (a flat 20 each), a level costs a predictable
 * number of good days, and the ranks land at real-time milestones under typical play.
 */
class LevelPaceTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday

    private fun habit(id: Long, schedule: Schedule = Schedule.Daily, target: Int = 1) =
        Habit(id, "h$id", "•", schedule, target, createdOn = mon.minusDays(30))

    // ------------------------------------------------------------------ the XP rule

    @Test fun `a finished quest pays a flat 20`() {
        assertEquals(20, Leveling.XP_PER_QUEST)
        assertEquals(20L, Leveling.questXp(1, 1))
        assertEquals(0L, Leveling.questXp(0, 1))
    }

    @Test fun `a multi-count quest pays its share per unit and 20 in all`() {
        assertEquals(10L, Leveling.questXp(1, 2))
        assertEquals(20L, Leveling.questXp(2, 2))
        // Thirds round: 7, 13, 20. The whole day is still exactly 20.
        assertEquals(7L, Leveling.questXp(1, 3))
        assertEquals(13L, Leveling.questXp(2, 3))
        assertEquals(20L, Leveling.questXp(3, 3))
        assertEquals(5L, Leveling.questXp(1, 4))
        // Owed twice (snoozed from yesterday): two quests' worth.
        assertEquals(40L, Leveling.questXp(4, 2))
    }

    @Test fun `the removed bonuses are really gone`() {
        // A long streak, a perfect day, a hit target and a make-up, all on one day: the day pays
        // exactly 20 per quest done, and nothing else.
        val graceTue = Schedule.Weekly(setOf(DayOfWeek.TUESDAY), graceDays = 2)
        val habits = listOf(habit(1), habit(2, target = 2), habit(3, graceTue))
        val wed = mon.plusDays(2)
        val streakDays = (0L..9L).map { mon.minusDays(it) } + mon.plusDays(1) + wed
        val checkins = streakDays.flatMap { listOf(Checkin(1, it, 1), Checkin(2, it, 2)) } +
            Checkin(3, wed, 1) // Tuesday's quest, made up on Wednesday
        val health = mapOf(wed to HealthDay(wed, steps = 20_000))
        val targets = listOf(Target(TargetKind.STEPS, 10_000))
        val l = Ledger.compute(habits, checkins, health, mon.minusDays(9), wed.plusDays(1),
            targets = targets, rules = PenaltyRules.FORGIVING)
        val day = l.day(wed)!!
        assertTrue(day.perfect)
        assertTrue(day.targets.single().hit)
        assertTrue((l.streaks[1L] ?: 0) >= 10)
        val makeUp = day.habits.single { it.habit.id == 3L }
        assertEquals(mon.plusDays(1), makeUp.lateFor)
        assertEquals("a make-up pays like any quest", 20L, makeUp.xp)
        assertEquals("three quests done: 60, no streak, perfect-day or target bonus", 60L, day.xp)
    }

    @Test fun `the heat tax applies to the flat amount`() {
        val classic = PenaltyRules.CLASSIC
        val forgiving = PenaltyRules.FORGIVING
        assertEquals(15, classic.taxPercent(HeatLevel.HOT))
        assertEquals(40, classic.taxPercent(HeatLevel.WANTED))
        // What one quest pays at each heat level.
        fun pays(r: PenaltyRules, h: HeatLevel) = Math.round(Leveling.XP_PER_QUEST * r.xpMultiplier(h))
        assertEquals(20L, pays(classic, HeatLevel.WARM))
        assertEquals(17L, pays(classic, HeatLevel.HOT))
        assertEquals(12L, pays(classic, HeatLevel.WANTED))
        assertEquals(18L, pays(forgiving, HeatLevel.HOT))
        assertEquals(15L, pays(forgiving, HeatLevel.WANTED))
        // In the replay: five blank days (Classic, no fade) put ten quests at 100, Wanted.
        val habits = (1L..10L).map { habit(it) }
        val fri = mon.plusDays(4)
        val l = Ledger.compute(habits, habits.map { Checkin(it.id, fri, 1) }, emptyMap(), mon, fri,
            rules = classic)
        assertEquals(HeatLevel.WANTED, HeatLevel.of(l.day(fri)!!.heatAtStart))
        assertEquals(120L, l.day(fri)!!.xp) // 10 × 20 × 0.6
    }

    // ------------------------------------------------------------------ the curve

    @Test fun `a level costs good days - 1 at first, 4 around level 10, a week from 19`() {
        assertEquals(300, Leveling.GOOD_DAY_XP)
        assertEquals(1.0, Leveling.goodDaysFor(1), 1e-9)
        assertEquals(2.33, Leveling.goodDaysFor(5), 0.01)
        assertEquals(4.0, Leveling.goodDaysFor(10), 1e-9)
        assertEquals(7.0, Leveling.goodDaysFor(19), 1e-9)
        assertEquals(7.0, Leveling.goodDaysFor(20), 1e-9)
        assertEquals(7.0, Leveling.goodDaysFor(60), 1e-9)
        assertEquals(19, Leveling.FLAT_FROM_LEVEL)
        // Early levels: one to two good days each.
        (1..4).forEach { assertTrue("level $it", Leveling.goodDaysFor(it) in 1.0..2.0) }
    }

    @Test fun `the curve only ever rises and is the same every time`() {
        var last = 0L
        for (level in 1..80) {
            val span = Leveling.xpToNext(level)
            assertTrue("level $level", span >= last)
            assertTrue(Leveling.totalXpFor(level + 1) > Leveling.totalXpFor(level))
            assertEquals(span, Leveling.xpToNext(level))
            last = span
        }
        // Totals in good days: the hat (level 7) after 11, the top rank (27) after 125.
        assertEquals(11.0, Leveling.totalXpFor(7) / 300.0, 1e-9)
        assertEquals(125.0, Leveling.totalXpFor(27) / 300.0, 1e-9)
    }

    @Test fun `a good day of your own list and the days left to the next level`() {
        assertEquals(300L, Leveling.goodDayXpFor(SyntheticHistory.habits))
        assertEquals(15, Leveling.questsPerDay(300))
        val list = listOf(habit(1), habit(2, Schedule.TimesPerWeek(7)), habit(3, Schedule.UntilDone),
            habit(4, Schedule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))),
            habit(5).copy(archived = true))
        assertEquals(46L, Leveling.goodDayXpFor(list)) // 20 + 20 + 0 + 20 × 2/7 (5.7)
        // Level 1 needs 300: with 150 in hand at 300 a good day, half a good day to go.
        assertEquals(0.5, Leveling.goodDaysToNext(150, 300)!!, 1e-9)
        assertEquals(1.0, Leveling.goodDaysToNext(150, 150)!!, 1e-9)
        // Taxed 40%: a good day earns 180.
        assertEquals(150.0 / 180.0, Leveling.goodDaysToNext(150, 300, 0.6)!!, 1e-9)
        assertNull(Leveling.goodDaysToNext(150, 0))
    }

    @Test fun `good days in words`() {
        assertEquals("less than a good day", Leveling.goodDaysText(0.5))
        assertEquals("≈ 1 good day", Leveling.goodDaysText(0.9))
        assertEquals("≈ 1.5 good days", Leveling.goodDaysText(1.4))
        assertEquals("≈ 3 good days", Leveling.goodDaysText(2.9))
        assertEquals("≈ 4 good days", Leveling.goodDaysText(4.3))
    }

    // ------------------------------------------------------------------ in real time

    /** The day (1-based) each level is first reached in [ledger]'s history. */
    private fun firstDays(ledger: Ledger): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        var xp = 0L
        ledger.days.values.forEachIndexed { i, d ->
            xp += d.xp - d.xpDrained
            val lv = Leveling.progressFor(xp).level
            (1..lv).forEach { out.putIfAbsent(it, i + 1) }
        }
        return out
    }

    @Test fun `ranks land at real-time milestones under typical play`() {
        val first = firstDays(SyntheticHistory.ledger(170))
        fun rankDay(r: Rank) = first.getValue(r.minLevel)
        assertTrue(rankDay(Rank.DESERT_COOK) in 2..5)           // a few days
        assertTrue(rankDay(Rank.RISING) in 6..10)               // about a week
        assertTrue(rankDay(Rank.HEISENBERG) in 11..17)          // about two weeks
        assertTrue(rankDay(Rank.SUPERLAB) in 25..35)            // about a month
        assertTrue(rankDay(Rank.EMPIRE) in 52..68)              // about two months
        assertTrue(rankDay(Rank.THE_ONE_WHO_KNOCKS) in 82..100) // about three months
        assertTrue(rankDay(Rank.SAY_MY_NAME) in 140..165)       // about five months
    }

    @Test fun `better play gets there sooner, worse play later`() {
        val hat = Rank.HEISENBERG.minLevel
        val all = firstDays(SyntheticHistory.ledger(60, rate = 1.0)).getValue(hat)
        val typical = firstDays(SyntheticHistory.ledger(60)).getValue(hat)
        val half = firstDays(SyntheticHistory.ledger(60, rate = 0.6)).getValue(hat)
        assertTrue("$all < $typical < $half", all < typical && typical < half)
    }

    @Test fun `a level once reached stays reached under forgiving`() {
        // Replay the same history up to each day in turn: the level never goes down.
        val checkins = SyntheticHistory.checkins(45)
        var last = 1
        for (d in 0L until 45L) {
            val l = Ledger.compute(SyntheticHistory.habits, checkins.filter { !it.date.isAfter(SyntheticHistory.start.plusDays(d)) },
                emptyMap(), SyntheticHistory.start, SyntheticHistory.start.plusDays(d), rules = PenaltyRules.FORGIVING)
            assertTrue("day $d", l.level.level >= last)
            last = l.level.level
        }
        // And the same history gives the same answer twice, whatever order it is stored in.
        val a = SyntheticHistory.ledger(45)
        val b = Ledger.compute(SyntheticHistory.habits, checkins.reversed(), emptyMap(), SyntheticHistory.start,
            SyntheticHistory.start.plusDays(44), rules = PenaltyRules.FORGIVING)
        assertEquals(a.totalXp, b.totalXp)
        assertEquals(a.level, b.level)
    }

    /**
     * Before and after, on the same made-up history (about 15 quests a day, 85% done, one bad
     * day in ten, Forgiving). "Before" was measured on main before this change: 10 XP a unit,
     * +15 a finished quest, +50 a perfect day, up to +50% for streaks, +30 a target, the old
     * 150 + 40/level curve and the old rank levels (hat at 15, top at 50).
     */
    @Test fun `before and after on a realistic history`() {
        data class Row(val days: Int, val oldXp: Long, val oldLevel: Int, val oldRank: String, val level: Int, val rank: Rank)
        val rows = listOf(
            Row(14, 5_344, 14, "Heisenberg Rising", 7, Rank.HEISENBERG),
            Row(30, 11_855, 22, "The Superlab", 11, Rank.SUPERLAB),
            Row(61, 23_292, 32, "Empire Business", 16, Rank.EMPIRE),
            Row(91, 34_737, 39, "Empire Business", 19, Rank.EMPIRE),
            Row(152, 57_423, 51, "Say My Name", 26, Rank.THE_ONE_WHO_KNOCKS),
        )
        for (r in rows) {
            val l = SyntheticHistory.ledger(r.days)
            assertEquals("level after ${r.days} days", r.level, l.level.level)
            assertEquals("rank after ${r.days} days", r.rank, l.rank)
            // Less XP than before (no bonuses on top of the quests), and a lower level number:
            // the ladder is shorter now, with the same real-time milestones.
            assertTrue(l.totalXp < r.oldXp)
            assertTrue(r.level < r.oldLevel)
            println("PACE ${r.days} days: before ${r.oldXp} XP, level ${r.oldLevel}, ${r.oldRank}; " +
                "after ${l.totalXp} XP, level ${l.level.level}, ${l.rank.title}")
        }
    }
}
