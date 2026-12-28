package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Made-up gear and weights throughout. */
class CoachTest {
    private val monday = LocalDate.of(2026, 1, 5)
    private val home = CoachSetup(
        dumbbells = listOf(15.0, 20.0, 25.0, 30.0, 35.0),
        gear = setOf(Gear.BENCH, Gear.PULL_UP_BAR),
        daysPerWeek = 3, minutes = 45, start = monday,
    )
    private var clock = 0L

    /** A finished coach day: every main lift of that day logged at [w] for [reps]. */
    private fun did(date: LocalDate, letter: String?, setup: CoachSetup = home, block: Int = 0, w: Double = 25.0, reps: Int = 10, rir: Int? = 2): CoachWorkout {
        val index = letter?.let { Coach.LETTERS.indexOf(it) } ?: 0
        val sets = Coach.liftsFor(setup, block)[index].flatMapIndexed { pos, (ex, _) ->
            (0 until 3).map { i -> LiftSet(ex.id, w, reps, position = pos, setIndex = i, rir = rir) }
        }
        clock += 1000
        return CoachWorkout(clock, date, letter, sets)
    }

    private fun fullWeek(monday: LocalDate, setup: CoachSetup = home, block: Int = 0) =
        Coach.LETTERS.take(setup.daysPerWeek).mapIndexed { i, l -> did(monday.plusDays(i * 2L), l, setup, block) }

    @Test fun `each day is one lower, one push, one pull, alternating`() {
        val days = Coach.liftsFor(home, 0)
        assertEquals(3, days.size)
        assertEquals(listOf(Pattern.SQUAT, Pattern.PUSH_H, Pattern.PULL_V), days[0].map { it.second })
        assertEquals(listOf(Pattern.HINGE, Pattern.PUSH_V, Pattern.PULL_H), days[1].map { it.second })
        assertEquals(listOf(Pattern.SQUAT, Pattern.PUSH_H, Pattern.PULL_V), days[2].map { it.second })
        // Two squat days get two different squats.
        assertNotEquals(days[0][0].first.id, days[2][0].first.id)
        val all = days.flatten().map { it.second }
        val push = all.count { it == Pattern.PUSH_H || it == Pattern.PUSH_V }
        val pull = all.count { it == Pattern.PULL_H || it == Pattern.PULL_V }
        assertEquals(push, pull)
    }

    @Test fun `core is 4 to 6 sets a week`() {
        for (n in CoachSetup.DAYS) {
            val setup = home.copy(daysPerWeek = n)
            val week = Coach.weeks(setup, emptyList(), monday)[0]
            val coreSets = week.days.sumOf { d -> d.core.sumOf { it.target.sets } }
            assertTrue("$n days: $coreSets", coreSets in 4..6)
        }
        val off = Coach.weeks(home.copy(core = false), emptyList(), monday)[0]
        assertTrue(off.days.all { it.core.isEmpty() })
    }

    @Test fun `with no gear at all every pattern still gets a bodyweight lift`() {
        val bare = CoachSetup(start = monday, daysPerWeek = 2)
        val days = Coach.liftsFor(bare, 0)
        assertTrue(days.all { it.size == 3 })
        assertTrue(days.flatten().all { it.first.equipment == Equipment.BODYWEIGHT })
    }

    @Test fun `dumbbells without a bench avoid bench lifts`() {
        val noBench = home.copy(gear = emptySet())
        val ids = Coach.liftsFor(noBench, 0).flatten().map { it.first.id }
        assertFalse(4L in ids) // dumbbell bench press
        assertTrue(96L in ids) // floor press instead
    }

    @Test fun `owning dumbbells never rotates onto bodyweight lifts`() {
        val noBench = home.copy(gear = emptySet())
        for (block in 0..5) {
            val lifts = Coach.liftsFor(noBench, block).flatten().map { it.first }
            assertTrue("block $block: ${lifts.map { it.name }}", lifts.none { it.equipment == Equipment.BODYWEIGHT })
        }
    }

    @Test fun `the warm-up is made for the day's lifts`() {
        val squatDay = Coach.weeks(home, emptyList(), monday)[0].days[0]
        val hingeDay = Coach.weeks(home, emptyList(), monday)[0].days[1]
        assertTrue(squatDay.warmUp.first().contains("march"))
        // Two moves for the first (hardest) lift, one for each other lift.
        assertTrue("Bodyweight squats × 10" in squatDay.warmUp)
        assertTrue("Leg swings, front to back × 10 each leg" in squatDay.warmUp)
        assertTrue("Arm circles × 10 each way" in squatDay.warmUp)
        assertTrue("Shoulder blade squeezes × 10" in squatDay.warmUp)
        assertTrue("Hip hinges, hands on hips × 10" in hingeDay.warmUp)
        assertFalse(hingeDay.warmUp.any { it.contains("squat", ignoreCase = true) && !it.contains("Light set") })
        assertEquals(squatDay.warmUp.size, squatDay.warmUp.distinct().size)
        // No history: the coach starts the goblet squat at 20, so the light set is the lightest owned, 15.
        assertEquals("Light set: ${squatDay.lifts[0].exercise.name}, 15 lb each × 8", squatDay.warmUp.last())
        // A lift with no weight gets an easy set instead.
        val bare = Coach.weeks(CoachSetup(start = monday), emptyList(), monday)[0].days[0]
        assertEquals("Light set: ${bare.lifts[0].exercise.name} × 8, easy", bare.warmUp.last())
    }

    @Test fun `the light warm-up set is about half the working weight, on a dumbbell you own`() {
        val squat = Coach.liftsFor(home, 0)[0][0].first
        val history = listOf(CoachWorkout(1, monday.minusDays(3), null, (0..2).map { LiftSet(squat.id, 35.0, 10, setIndex = it, rir = 2) }))
        val day = Coach.weeks(home, history, monday)[0].days[0]
        // 35 / 2 = 17.5 → 15 is the heaviest owned at or below it.
        assertEquals("Light set: ${squat.name}, 15 lb each × 8", day.warmUp.last())
    }

    @Test fun `bodyweight lifts come back when every gear lift is swapped out`() {
        val noBench = home.copy(gear = emptySet(), avoid = setOf(57L, 62L))
        assertEquals(Equipment.BODYWEIGHT, Coach.liftsFor(noBench, 0)[0][0].first.equipment)
    }

    @Test fun `a lift that hurts is swapped for another of the same movement`() {
        val first = Coach.liftsFor(home, 0)[0][0]
        val swapped = Coach.liftsFor(home.copy(avoid = setOf(first.first.id)), 0)[0][0]
        assertNotEquals(first.first.id, swapped.first.id)
        assertEquals(first.second, swapped.second)
    }

    @Test fun `lifts stay for 4 weeks, week 5 deloads, then new lifts`() {
        val history = (0 until 5).flatMap { fullWeek(monday.plusWeeks(it.toLong())) }
        fun weekAt(k: Long) = Coach.weeks(home, history.filter { it.date.isBefore(monday.plusWeeks(k)) }, monday.plusWeeks(k))[0]
        val w1 = weekAt(0)
        assertEquals(1, w1.number)
        for (k in 1L..3L) assertEquals(w1.days.map { d -> d.lifts.map { it.exercise.id } }, weekAt(k).days.map { d -> d.lifts.map { it.exercise.id } })
        val w5 = weekAt(4)
        assertTrue(w5.deload)
        assertEquals(5, w5.weekInBlock)
        assertEquals((3 + 1) / 2, w5.days[0].lifts[0].target.sets) // 3 sets halved, rounded up
        val w6 = weekAt(5)
        assertFalse(w6.deload)
        assertEquals(1, w6.block)
        assertNotEquals(w1.days[0].lifts[0].exercise.id, w6.days[0].lifts[0].exercise.id)
    }

    @Test fun `a week with a missed day is repeated`() {
        val history = listOf(did(monday, "A"), did(monday.plusDays(2), "B")) // no C
        val week = Coach.weeks(home, history, monday.plusWeeks(1))[0]
        assertEquals(1, week.number)
        assertEquals(1, week.weekInBlock)
        assertTrue(week.days.none { it.done })
    }

    @Test fun `the same day twice counts once`() {
        val history = listOf(did(monday, "A"), did(monday.plusDays(1), "A"), did(monday.plusDays(2), "B"))
        val week = Coach.weeks(home, history, monday.plusDays(3))[0]
        assertEquals(listOf(true, true, false), week.days.map { it.done })
        assertEquals("C", week.nextDay!!.letter)
        assertEquals(1, Coach.weeks(home, history, monday.plusWeeks(1))[0].number)
    }

    @Test fun `workouts outside the plan count for progression but not for days`() {
        val squat = Coach.liftsFor(home, 0)[0][0].first
        val loose = CoachWorkout(1, monday, null, listOf(LiftSet(squat.id, 30.0, 12, rir = 4)))
        val week = Coach.weeks(home, listOf(loose), monday.plusDays(1))[0]
        assertTrue(week.days.none { it.done })
        assertEquals(35.0, week.days[0].lifts[0].target.weight!!, 1e-9)
    }

    @Test fun `fewer days per week mid-week ignores the extra letters`() {
        val four = home.copy(daysPerWeek = 4)
        val history = listOf(did(monday, "A", four), did(monday.plusDays(1), "D", four))
        val week = Coach.weeks(home, history, monday.plusDays(2))[0]
        assertEquals(3, week.days.size)
        assertEquals(listOf(true, false, false), week.days.map { it.done })
    }

    @Test fun `changing days a week keeps your place in the plan`() {
        // Review finding: three full 3-day weeks, then 4 days a week, once showed week 1 again.
        val history = (0 until 3).flatMap { fullWeek(monday.plusWeeks(it.toLong())) }
        val today = monday.plusWeeks(3)
        val four = home.withDays(4, today)
        val week = Coach.weeks(four, history, today)[0]
        assertEquals(4, week.number)
        assertEquals(4, week.weekInBlock)
        assertEquals(4, week.days.size)
        // And the other way: a 4-day week with D missed stays incomplete after going to 3.
        val fourDays = home.copy(daysPerWeek = 4)
        val partial = listOf("A", "B", "C").mapIndexed { i, l -> did(monday.plusDays(i.toLong()), l, fourDays) }
        val three = fourDays.withDays(3, monday.plusWeeks(1))
        assertEquals(1, Coach.weeks(three, partial, monday.plusWeeks(1))[0].number)
    }

    @Test fun `with no bar or bench the rows are spread over the days`() {
        // Review finding: dumbbells only, 3 days, once gave Day A and Day B the same row.
        val dbOnly = home.copy(gear = emptySet())
        val days = Coach.liftsFor(dbOnly, 0)
        assertNotEquals(days[0][2].first.id, days[1][2].first.id)
    }

    @Test fun `swapping a lift changes only that lift`() {
        val before = Coach.liftsFor(home, 0)
        val after = Coach.liftsFor(home.copy(avoid = setOf(before[0][0].first.id)), 0)
        assertNotEquals(before[0][0].first.id, after[0][0].first.id)
        // Day C's squat stays as it was.
        assertEquals(before[2][0].first.id, after[2][0].first.id)
        assertNotEquals(after[0][0].first.id, after[2][0].first.id)
    }

    @Test fun `next week is shown too`() {
        val weeks = Coach.weeks(home, emptyList(), monday)
        assertEquals(2, weeks.size)
        assertEquals(monday.plusWeeks(1), weeks[1].monday)
        assertEquals(2, weeks[1].number)
    }

    @Test fun `before the start date the plan shows the first week`() {
        val week = Coach.weeks(home, emptyList(), monday.minusDays(3))[0]
        assertEquals(monday, week.monday)
    }

    @Test fun `session length sets sets, rest and cardio`() {
        val short = Coach.weeks(home.copy(minutes = 30), emptyList(), monday)[0].days[0]
        val long = Coach.weeks(home.copy(minutes = 60), emptyList(), monday)[0].days[0]
        assertEquals(3, short.lifts[0].target.sets)
        assertEquals(60, short.restSeconds)
        assertTrue(short.cardio.startsWith("4 min"))
        assertEquals(4, long.lifts[0].target.sets)
        assertTrue(long.cardio.startsWith("8 min"))
    }

    @Test fun `two stalled lifts bring the deload early`() {
        // Weeks 1-3 complete, each with the same weight and reps and RIR dropping.
        val history = mutableListOf<CoachWorkout>()
        for ((k, rir) in listOf(3, 2, 1).withIndex()) {
            val m = monday.plusWeeks(k.toLong())
            history += Coach.LETTERS.take(3).mapIndexed { i, l -> did(m.plusDays(i * 2L), l, reps = 9, rir = rir) }
        }
        val week = Coach.weeks(home, history, monday.plusWeeks(3))[0]
        assertTrue(week.deload)
        assertEquals(4, week.weekInBlock)
    }

    @Test fun `with no history the coach still picks a safe weight`() {
        val lift = Coach.weeks(home, emptyList(), monday)[0].days[0].lifts[0]
        assertEquals(57L, lift.exercise.id) // goblet squat
        assertEquals(20.0, lift.target.weight!!, 1e-9)
        assertEquals(Verdict.NEW, lift.target.verdict)
        assertEquals(listOf(10, 10, 10), lift.target.reps)
    }

    private val lib = ExerciseLibrary.all.associateBy { it.id }

    @Test fun `some lifts start lighter than others`() {
        fun start(id: Long, p: Pattern) = Coach.startWeight(lib.getValue(id), p, home, emptyList())
        assertEquals(20.0, start(4, Pattern.PUSH_H)!!, 1e-9) // dumbbell bench
        assertEquals(15.0, start(5, Pattern.PUSH_H)!!, 1e-9) // incline: lighter
        assertEquals(15.0, start(61, Pattern.SQUAT)!!, 1e-9) // split squat 10, but the lightest owned is 15
        assertNull(start(10, Pattern.PUSH_H)) // push-ups: no weight
    }

    @Test fun `a lift you've logged sets the start of a related one, less 15 percent`() {
        // Floor press 35 × 10 → good for 35 × 10 → dumbbell bench (same start) 35 × 0.85 = 29.75 → 25 owned.
        val floor = CoachWorkout(1, monday.minusDays(2), null, listOf(LiftSet(96, 35.0, 10)))
        assertEquals(25.0, Coach.startWeight(lib.getValue(4), Pattern.PUSH_H, home, listOf(floor))!!, 1e-9)
        // Incline starts at 15/20 of flat: 35 × 0.75 × 0.85 = 22.3 → 20.
        assertEquals(20.0, Coach.startWeight(lib.getValue(5), Pattern.PUSH_H, home, listOf(floor))!!, 1e-9)
        // An overhead press borrows from the push you logged when it has nothing of its own: 35 × 15/20 × 0.85 → 20.
        assertEquals(20.0, Coach.startWeight(lib.getValue(29), Pattern.PUSH_V, home, listOf(floor))!!, 1e-9)
    }

    @Test fun `the newest related lift wins`() {
        val old = CoachWorkout(1, monday.minusDays(9), null, listOf(LiftSet(96, 20.0, 10)))
        val new = CoachWorkout(2, monday.minusDays(2), null, listOf(LiftSet(5, 30.0, 10)))
        // Incline 30 × 10 → flat bench: 30 × 20/15 × 0.85 = 34 → 30.
        assertEquals(30.0, Coach.startWeight(lib.getValue(4), Pattern.PUSH_H, home, listOf(new, old))!!, 1e-9)
    }

    @Test fun `start over begins at week 1 and forgets days done before it`() {
        val history = fullWeek(monday) + fullWeek(monday.plusWeeks(1)) + did(monday.plusWeeks(2), "A")
        val today = monday.plusWeeks(2).plusDays(2)
        assertEquals(3, Coach.weeks(home, history, today)[0].number)
        val fresh = home.copy(avoid = setOf(10L)).startOver(today)
        val week = Coach.weeks(fresh, history, today)[0]
        assertEquals(1, week.number)
        assertTrue(week.days.none { it.done })
        assertTrue(fresh.avoid.isEmpty())
        assertEquals(home.dumbbells, fresh.dumbbells)
    }
}
