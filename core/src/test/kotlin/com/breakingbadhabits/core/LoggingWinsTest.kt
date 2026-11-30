package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Logging food must always beat not logging it, even on a bad day. "Fully logged" is the owner's
 * own word: the Food diary complete quest, checked by hand.
 */
class LoggingWinsTest {
    private val mon = LocalDate.of(2026, 11, 23)
    private val tue = mon.plusDays(1)
    private val limit = 2000

    private val diary = Habit(1, "Food diary complete", "📔", Schedule.Daily, autoRule = AutoRule.FoodDiaryComplete,
        createdOn = mon)
    private val calories = Habit(2, "Stay under", "🔥", Schedule.Daily, autoRule = AutoRule.CaloriesAtMost(limit),
        createdOn = mon)

    private fun food(kcal: Double?, steps: Long? = 5000) =
        HealthDay(mon, steps = steps, caloriesIn = kcal, mealsLogged = if ((kcal ?: 0.0) > 0) 3 else 0)

    private fun ledger(
        health: HealthDay?,
        diaryChecked: Boolean,
        rules: PenaltyRules = PenaltyRules.FORGIVING,
        habits: List<Habit> = listOf(diary, calories),
        streakDays: Int = 0,
    ): Ledger {
        // Optionally a run of good days first, so a broken streak shows.
        val start = mon.minusDays(streakDays.toLong())
        val good = (0 until streakDays).map { start.plusDays(it.toLong()) }
        val hs = good.associateWith { HealthDay(it, steps = 1, caloriesIn = 1500.0, mealsLogged = 3) } +
            (if (health != null) mapOf(mon to health) else emptyMap())
        val checkins = good.map { Checkin(1, it, 1) } + if (diaryChecked) listOf(Checkin(1, mon, 1)) else emptyList()
        return Ledger.compute(habits.map { it.copy(createdOn = start) }, checkins, hs, start, tue, rules = rules)
    }

    private fun row(l: Ledger, id: Long) = l.day(mon)!!.habits.first { it.habit.id == id }

    @Test fun `the diary check only counts once food with calories arrived`() {
        assertTrue(row(ledger(food(1200.0), diaryChecked = true), 1).complete)
        assertFalse(row(ledger(food(null), diaryChecked = true), 1).complete)
        // A vitamin (0 kcal) isn't food.
        assertFalse(row(ledger(food(0.0), diaryChecked = true), 1).complete)
        assertEquals(false, ledger(food(null), diaryChecked = true).day(mon)!!.diaryComplete)
    }

    @Test fun `the calorie limit needs the diary checked`() {
        assertTrue(row(ledger(food(1800.0), diaryChecked = true), 2).complete)
        assertFalse(row(ledger(food(1800.0), diaryChecked = false), 2).complete)
    }

    @Test fun `with no diary quest the calorie limit goes by the total, as before`() {
        val l = ledger(food(1800.0), diaryChecked = false, habits = listOf(calories))
        assertTrue(row(l, 2).complete)
        assertNull(l.day(mon)!!.diaryComplete)
        assertFalse(row(ledger(food(2600.0), diaryChecked = false, habits = listOf(calories)), 2).honestMiss)
    }

    @Test fun `over the limit with the diary checked is an honest miss - judged, no heat`() {
        val l = ledger(food(2600.0), diaryChecked = true, streakDays = 2)
        val cal = row(l, 2)
        assertTrue(cal.honestMiss)
        assertEquals(600, cal.overByKcal)
        assertEquals(0L, cal.xp)
        assertEquals(0, cal.streak) // its own streak still breaks
        assertFalse(l.day(mon)!!.perfect)
        val d = l.day(mon)!!
        assertEquals(0, d.heatMisses)
        assertEquals(2, d.heatJudged) // the diary (done) and the calorie quest (honest) both count
        assertEquals(QuestDayState.HONEST, QuestHistory.stateOn(l, 2, mon))
    }

    @Test fun `without the diary checked both quests are normal misses`() {
        val l = ledger(food(900.0), diaryChecked = false)
        assertFalse(row(l, 2).honestMiss)
        assertEquals(2, l.day(mon)!!.heatMisses)
        assertEquals(2, l.day(mon)!!.heatJudged)
    }

    @Test fun `some food logged is never excused, a day with no data still is`() {
        val partial = ledger(food(900.0, steps = null), diaryChecked = false)
        assertTrue(partial.day(mon)!!.habits.none { it.excused })
        val empty = ledger(null, diaryChecked = false)
        assertTrue(empty.day(mon)!!.habits.all { it.excused })
    }

    @Test fun `logging always wins - complete and under, then complete and over, then partial, then nothing`() {
        fun heatAdded(h: HealthDay?, checked: Boolean): Int {
            // Classic: no fade or excuses, so each day's heat is exactly what its count adds.
            val d = ledger(h, checked, PenaltyRules.CLASSIC).day(mon)!!
            return Ledger.heatFor(d.heatMisses, d.heatSkips, d.heatJudged)
        }
        val completeUnder = heatAdded(food(1800.0), checked = true)
        val completeOver = heatAdded(food(2600.0), checked = true)
        val partial = heatAdded(food(900.0), checked = false)
        val nothing = heatAdded(null, checked = false)
        assertEquals(0, completeUnder)
        assertEquals(0, completeOver)
        assertTrue(partial > completeOver)
        assertTrue(nothing >= partial)

        // Complete and under also beats complete and over on XP and the perfect day.
        val under = ledger(food(1800.0), true, PenaltyRules.CLASSIC).day(mon)!!
        val over = ledger(food(2600.0), true, PenaltyRules.CLASSIC).day(mon)!!
        assertTrue(under.perfect)
        assertFalse(over.perfect)
        assertTrue(under.xp > over.xp)
    }
}
