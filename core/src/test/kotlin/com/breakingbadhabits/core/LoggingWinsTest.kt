package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Logging food must always beat not logging it, even on a bad day. */
class LoggingWinsTest {
    private val mon = LocalDate.of(2026, 11, 23)
    private val tue = mon.plusDays(1)
    private val limit = 2000

    private val meals = Habit(1, "Track all 3 meals", "🍽", Schedule.Daily, target = 3, autoRule = AutoRule.MealsLogged,
        createdOn = mon)
    private val calories = Habit(2, "Stay under", "🔥", Schedule.Daily, autoRule = AutoRule.CaloriesAtMost(limit),
        createdOn = mon)

    private val all3 = setOf(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.DINNER)
    private fun day(kcal: Double?, slots: Set<MealSlot>?, steps: Long? = 5000) =
        HealthDay(mon, steps = steps, caloriesIn = kcal, mealsLogged = slots?.size ?: 0, mealSlots = slots)

    private fun ledger(health: HealthDay?, rules: PenaltyRules = PenaltyRules.FORGIVING, streakDays: Int = 0): Ledger {
        // Optionally a run of good days first, so a broken streak shows.
        val start = mon.minusDays(streakDays.toLong())
        val good = (0 until streakDays).associate { i ->
            val d = start.plusDays(i.toLong())
            d to HealthDay(d, steps = 1, caloriesIn = 1500.0, mealsLogged = 3, mealSlots = all3)
        }
        val hs = good + (if (health != null) mapOf(mon to health) else emptyMap())
        val habits = listOf(meals.copy(createdOn = start), calories.copy(createdOn = start))
        return Ledger.compute(habits, emptyList(), hs, start, tue, rules = rules)
    }

    private fun heatFrom(l: Ledger) = l.day(mon)!!.let { it.heatMisses to it.heatJudged }

    // ------------------------------------------------------------------ slots

    @Test fun `labels fill their slot, a snack fills none, unlabelled food goes by time`() {
        fun at(t: String, type: String? = null) = Meals.Record(LocalTime.parse(t), type)
        val c = Meals.count(listOf(at("08:00", "Breakfast"), at("12:00", "Snack"), at("18:30")))
        assertEquals(setOf(MealSlot.BREAKFAST, MealSlot.DINNER), c.slots)
        assertEquals(listOf(MealSlot.BREAKFAST, null, MealSlot.DINNER), c.slotOf)
        // An unlabelled sitting starting 10:50 is breakfast even if it runs past 11.
        assertEquals(setOf(MealSlot.BREAKFAST), Meals.count(listOf(at("10:50"), at("11:20"))).slots)
        // Unlabelled food that joins a labelled Lunch fills lunch, whatever the clock says.
        assertEquals(setOf(MealSlot.LUNCH), Meals.count(listOf(at("10:40", "Lunch"), at("10:30"))).slots)
        // Window edges.
        assertEquals(MealSlot.LUNCH, MealSlot.forTime(LocalTime.of(11, 0)))
        assertEquals(MealSlot.DINNER, MealSlot.forTime(LocalTime.of(16, 0)))
        assertEquals(MealSlot.BREAKFAST, MealSlot.forTime(LocalTime.of(10, 59)))
    }

    @Test fun `slots round-trip through storage, and old days fall back to the meal count`() {
        assertEquals("B,L,D", MealSlot.encode(all3))
        assertEquals(all3, MealSlot.decode("B,L,D"))
        assertNull(MealSlot.decode(null))
        assertTrue(HealthDay(mon, mealsLogged = 3).fullyLogged)
        assertFalse(HealthDay(mon, mealsLogged = 2).fullyLogged)
        assertFalse(HealthDay(mon, mealsLogged = 5, mealSlots = setOf(MealSlot.LUNCH)).fullyLogged)
    }

    // ------------------------------------------------------------------ rules

    @Test fun `the meal quest counts breakfast, lunch and dinner and names what's missing`() {
        val d = day(1200.0, setOf(MealSlot.BREAKFAST, MealSlot.LUNCH))
        assertEquals(2, AutoRule.MealsLogged.progress(d, 3))
        assertEquals("Breakfast ✓ · Lunch ✓ · Dinner missing", AutoRule.MealsLogged.status(d, 3))
    }

    @Test fun `the calorie limit only passes on a fully logged day`() {
        val rule = AutoRule.CaloriesAtMost(limit)
        assertEquals(1, rule.progress(day(1800.0, all3), 1))
        assertEquals(0, rule.progress(day(2400.0, all3), 1))
        // Stopped logging at lunch: low intake, but it doesn't count.
        val partial = day(900.0, setOf(MealSlot.BREAKFAST, MealSlot.LUNCH))
        assertEquals(0, rule.progress(partial, 1))
        assertEquals("Log breakfast, lunch and dinner to count · dinner missing", rule.status(partial, 1))
        assertEquals(400, rule.overBy(day(2400.0, all3)))
        assertNull(rule.overBy(day(1800.0, all3)))
    }

    // ------------------------------------------------------------------ honest miss

    @Test fun `over the limit on a fully logged day is an honest miss - judged, no heat`() {
        val l = ledger(day(2600.0, all3), streakDays = 2)
        val row = l.day(mon)!!.habits.first { it.habit.id == 2L }
        assertTrue(row.honestMiss)
        assertEquals(600, row.overByKcal)
        assertEquals(0L, row.xp)
        assertEquals(0, row.streak) // its own streak still breaks
        assertFalse(l.day(mon)!!.perfect)
        val (misses, judged) = heatFrom(l)
        assertEquals(0, misses)
        assertEquals(2, judged) // the meal quest (done) and the calorie quest (honest) both count
        assertEquals(QuestDayState.HONEST, QuestHistory.stateOn(l, 2, mon))
    }

    @Test fun `on a day that isn't fully logged the calorie miss is a normal miss`() {
        val l = ledger(day(900.0, setOf(MealSlot.BREAKFAST, MealSlot.LUNCH)))
        val row = l.day(mon)!!.habits.first { it.habit.id == 2L }
        assertFalse(row.honestMiss)
        assertEquals(2 to 2, heatFrom(l)) // meal quest and calorie quest, both missed
    }

    @Test fun `a partial food log is never excused, an empty day still is`() {
        val partial = ledger(day(900.0, setOf(MealSlot.BREAKFAST), steps = null))
        assertTrue(partial.day(mon)!!.habits.none { it.excused })
        val empty = ledger(null)
        assertTrue(empty.day(mon)!!.habits.all { it.excused })
    }

    @Test fun `logging always wins - full under, then full over, then partial, then nothing`() {
        fun heatAdded(h: HealthDay?): Int {
            // Classic: no fade or excuses, so each day's heat is exactly what it added.
            val l = ledger(h, PenaltyRules.CLASSIC)
            val d = l.day(mon)!!
            return Ledger.heatFor(d.heatMisses, d.heatSkips, d.heatJudged)
        }
        val fullUnder = heatAdded(day(1800.0, all3))
        val fullOver = heatAdded(day(2600.0, all3))
        val partial = heatAdded(day(900.0, setOf(MealSlot.BREAKFAST, MealSlot.LUNCH)))
        val nothing = heatAdded(day(null, null))
        assertEquals(0, fullUnder)
        assertEquals(0, fullOver)
        assertTrue(partial > fullOver)
        assertTrue(nothing >= partial)

        // Full + under also beats full + over on XP and the perfect day.
        val under = ledger(day(1800.0, all3), PenaltyRules.CLASSIC)
        val over = ledger(day(2600.0, all3), PenaltyRules.CLASSIC)
        assertTrue(under.day(mon)!!.perfect)
        assertFalse(over.day(mon)!!.perfect)
        assertTrue(under.day(mon)!!.xp > over.day(mon)!!.xp)
    }
}
