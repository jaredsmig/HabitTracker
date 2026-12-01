package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MilestonesTest {
    private val day0 = LocalDate.of(2026, 11, 2) // a Monday
    private fun d(n: Long) = day0.plusDays(n)

    /** Made-up numbers: 200 down to 180 over 40 days. */
    private fun weightGoal(due: LocalDate = d(40), id: Long = 1) = Milestone(
        id = id, name = "Lighter", emoji = "⚖️", measure = MilestoneMeasure.WEIGHT,
        startValue = 200.0, targetValue = 180.0, startDate = day0, dueDate = due,
    )

    private fun weights(vararg pairs: Pair<Long, Double>): Map<LocalDate, HealthDay> =
        pairs.associate { (n, lb) -> d(n) to HealthDay(d(n), weightLb = lb) }

    private fun ledger(
        milestones: List<Milestone>,
        today: LocalDate,
        health: Map<LocalDate, HealthDay> = emptyMap(),
        habits: List<Habit> = emptyList(),
        checkins: List<Checkin> = emptyList(),
        entries: List<MilestoneEntry> = emptyList(),
        since: LocalDate = day0,
    ) = Ledger.compute(habits, checkins, health, since, today, milestones = milestones, milestoneEntries = entries)

    // ------------------------------------------------------------------ the numbers

    @Test fun `payout is a small boost, 2 to 4 good days, growing a little with length`() {
        assertEquals(260L, Milestones.payoutFor(day0, d(30)))
        assertEquals(380L, Milestones.payoutFor(day0, d(90)))
        assertEquals(400L, Milestones.payoutFor(day0, d(1000)))
        assertEquals(202L, Milestones.payoutFor(day0, day0)) // never less than one day's worth
    }

    @Test fun `a reward saved under the old numbers is worked out again from its dates`() {
        // 90 days under the old rule paid 7,700; the new rule pays 380.
        assertEquals(380L, Milestones.resized(7_700, day0, d(90), extended = false))
        // Already on the new rule: unchanged, so running it twice does nothing more.
        assertEquals(380L, Milestones.resized(380, day0, d(90), extended = false))
    }

    @Test fun `an extension keeps what was left unpaid, but never more than its dates would pay`() {
        assertEquals(260L, Milestones.resized(3_000, day0, d(30), extended = true))
        assertEquals(120L, Milestones.resized(120, day0, d(30), extended = true))
        assertEquals(1L, Milestones.resized(0, day0, d(30), extended = true))
    }

    @Test fun `progress works toward a lower or a higher target`() {
        val down = weightGoal()
        assertEquals(0.5, down.fractionAt(190.0), 1e-9)
        assertEquals(0.0, down.fractionAt(205.0), 1e-9)
        assertEquals(1.0, down.fractionAt(175.0), 1e-9)
        val up = down.copy(startValue = 100.0, targetValue = 140.0)
        assertEquals(0.25, up.fractionAt(110.0), 1e-9)
    }

    @Test fun `pace is the straight line from start to due date`() {
        val m = weightGoal()
        assertEquals(0.0, m.expectedFractionOn(day0), 1e-9)
        assertEquals(0.5, m.expectedFractionOn(d(20)), 1e-9)
        assertEquals(1.0, m.expectedFractionOn(d(99)), 1e-9)
    }

    // ------------------------------------------------------------------ checkpoints

    @Test fun `each checkpoint pays once, on the day it is first crossed`() {
        val m = weightGoal()
        val l = ledger(listOf(m), today = d(12), health = weights(3L to 195.0, 6L to 189.0, 9L to 196.0, 11L to 189.0))
        assertEquals(listOf(25), l.day(d(3))!!.milestoneEvents.map { it.percent })
        assertEquals(listOf(50), l.day(d(6))!!.milestoneEvents.map { it.percent })
        // Sliding back and crossing 50% again pays nothing more.
        assertTrue(l.day(d(9))!!.milestoneEvents.isEmpty())
        assertTrue(l.day(d(11))!!.milestoneEvents.isEmpty())
        // Checkpoints are a note, not a payout.
        assertTrue(l.day(d(3))!!.milestoneEvents.all { it.xp == 0L })
        assertEquals(0L, l.totalXp)
        val s = l.milestones.single()
        assertEquals(setOf(25, 50), s.checkpoints)
        assertEquals(MilestoneState.OPEN, s.state)
        assertEquals(0.55, s.best, 1e-9)
    }

    @Test fun `a jump past several checkpoints pays them all`() {
        val m = weightGoal()
        val l = ledger(listOf(m), today = d(5), health = weights(4L to 184.0))
        assertEquals(listOf(25, 50, 75), l.day(d(4))!!.milestoneEvents.map { it.percent })
    }

    // ------------------------------------------------------------------ reaching it

    @Test fun `reaching the target pays the full reward and wipes heat`() {
        val m = weightGoal()
        val habit = Habit(1, "h", "•", Schedule.Daily, createdOn = day0)
        // Never checked off: heat builds. Target reached on day 10.
        val l = ledger(listOf(m), today = d(12), health = weights(10L to 179.5), habits = listOf(habit))
        val reachedDay = l.day(d(10))!!
        assertTrue(reachedDay.heatAtStart > 0)
        assertEquals(MilestoneEventKind.REACHED, reachedDay.milestoneEvents.last().kind)
        assertEquals(0, l.day(d(11))!!.heatAtStart)
        val s = l.milestones.single()
        assertEquals(MilestoneState.REACHED, s.state)
        assertEquals(d(10), s.reachedOn)
        assertEquals(m.rewardXp, s.xpEarned)
        // Blank days lose XP once there is some to lose; the payout itself is not docked.
        assertEquals(s.xpEarned - l.days.values.sumOf { it.xpLost }, l.totalXp)
    }

    @Test fun `reaching it today wipes heat at once`() {
        val habit = Habit(1, "h", "•", Schedule.Daily, createdOn = day0)
        val l = ledger(listOf(weightGoal()), today = d(4), health = weights(4L to 180.0), habits = listOf(habit))
        assertEquals(0, l.heat)
    }

    @Test fun `once reached it stays reached and pays nothing more`() {
        val m = weightGoal()
        val l = ledger(listOf(m), today = d(20), health = weights(5L to 180.0, 8L to 190.0, 12L to 179.0))
        assertEquals(MilestoneState.REACHED, l.milestones.single().state)
        assertEquals(m.rewardXp, l.totalXp)
    }

    @Test fun `milestone xp is not docked by heat`() {
        val m = weightGoal()
        val habits = (1L..10L).map { Habit(it, "h$it", "•", Schedule.Daily, createdOn = day0) }
        // Ten misses a day: Wanted by day 2. Reaching it on day 3 still pays in full.
        val l = ledger(listOf(m), today = d(4), health = weights(3L to 179.0), habits = habits)
        assertEquals(HeatLevel.WANTED, HeatLevel.of(l.day(d(3))!!.heatAtStart))
        assertEquals(m.rewardXp, l.day(d(3))!!.xp)
    }

    // ------------------------------------------------------------------ missing the date

    @Test fun `a passed date pays for the distance covered and closes it`() {
        val m = weightGoal(due = d(10))
        val l = ledger(listOf(m), today = d(11), health = weights(4L to 188.0)) // 60% of the way
        val s = l.milestones.single()
        assertEquals(MilestoneState.MISSED, s.state)
        val partial = l.day(d(10))!!.milestoneEvents.single { it.kind == MilestoneEventKind.PARTIAL }
        assertEquals(60, partial.percent)
        // 60% of the reward (the checkpoints paid nothing).
        assertEquals(Math.round(0.6 * m.rewardXp), s.xpEarned)
        assertEquals(0, l.heat)
    }

    @Test fun `nothing is judged until the due date is over`() {
        val m = weightGoal(due = d(10))
        val l = ledger(listOf(m), today = d(10), health = weights(4L to 188.0))
        assertEquals(MilestoneState.OPEN, l.milestones.single().state)
        assertEquals(0, l.milestones.single().daysLeft)
    }

    @Test fun `no progress pays nothing and never goes negative`() {
        val m = weightGoal(due = d(5))
        val l = ledger(listOf(m), today = d(9))
        assertEquals(0L, l.totalXp)
        assertEquals(0L, Milestones.partialXp(m, best = 0.0))
    }

    @Test fun `an extension starts where the first ended and is worth what was left`() {
        val m = weightGoal(due = d(10))
        val l = ledger(listOf(m), today = d(11), health = weights(4L to 188.0))
        val missed = l.milestones.single()
        val next = Milestones.extend(missed, today = d(11), newDue = d(41))
        assertEquals(188.0, next.startValue, 1e-9)
        assertEquals(180.0, next.targetValue, 1e-9)
        assertEquals(m.id, next.extendedFrom)
        assertEquals(m.rewardXp - missed.xpEarned, next.rewardXp)
    }

    // ------------------------------------------------------------------ the other measures

    @Test fun `a hand-entered number carries forward from its latest entry`() {
        val m = Milestone(2, "Savings", "💰", MilestoneMeasure.MANUAL, 0.0, 1000.0, day0, d(30), unit = "saved")
        val entries = listOf(MilestoneEntry(2, d(2), 300.0), MilestoneEntry(2, d(7), 520.0), MilestoneEntry(9, d(3), 999.0))
        val l = ledger(listOf(m), today = d(8), entries = entries)
        val s = l.milestones.single()
        assertEquals(520.0, s.value, 1e-9)
        assertEquals(setOf(25, 50), s.checkpoints)
        assertEquals(300.0, s.history.first { it.first == d(5) }.second, 1e-9)
    }

    @Test fun `step totals add up from the start date only`() {
        val m = Milestone(3, "Walk", "👟", MilestoneMeasure.STEPS_TOTAL, 0.0, 30_000.0, d(2), d(20))
        val health = (0L..6L).associate { d(it) to HealthDay(d(it), steps = 5_000) }
        val l = ledger(listOf(m), today = d(6), health = health)
        // Days 2..6 count: five days of 5,000.
        assertEquals(25_000.0, l.milestones.single().value, 1e-9)
        assertEquals(setOf(25, 50, 75), l.milestones.single().checkpoints)
    }

    @Test fun `workout minutes add up`() {
        val m = Milestone(4, "Move", "🏃", MilestoneMeasure.WORKOUT_MINUTES_TOTAL, 0.0, 100.0, day0, d(20))
        val health = mapOf(d(1) to HealthDay(d(1), exerciseMinutes = 40), d(3) to HealthDay(d(3), exerciseMinutes = 60))
        val l = ledger(listOf(m), today = d(4), health = health)
        assertEquals(MilestoneState.REACHED, l.milestones.single().state)
        assertEquals(d(3), l.milestones.single().reachedOn)
    }

    @Test fun `a quest count counts completed days of the chosen quest`() {
        val yoga = Habit(7, "Yoga", "🧘", Schedule.Daily, createdOn = day0)
        val other = Habit(8, "Other", "•", Schedule.Daily, createdOn = day0)
        val m = Milestone(5, "Yoga x4", "🧘", MilestoneMeasure.QUEST_COUNT, 0.0, 4.0, day0, d(20), habitId = 7)
        val checkins = listOf(Checkin(7, d(0), 1), Checkin(7, d(2), 1), Checkin(8, d(2), 1), Checkin(7, d(3), 1))
        val l = ledger(listOf(m), today = d(4), habits = listOf(yoga, other), checkins = checkins)
        val s = l.milestones.single()
        assertEquals(3.0, s.value, 1e-9)
        assertEquals(setOf(25, 50, 75), s.checkpoints)
    }

    @Test fun `a streak milestone follows the quest's streak and keeps its best`() {
        val h = Habit(7, "Read", "📚", Schedule.Daily, createdOn = day0)
        val m = Milestone(6, "Read 4 in a row", "📚", MilestoneMeasure.QUEST_STREAK, 0.0, 4.0, day0, d(20), habitId = 7)
        val checkins = listOf(0L, 1L, 2L).map { Checkin(7, d(it), 1) } // then a miss on day 3
        val l = ledger(listOf(m), today = d(5), habits = listOf(h), checkins = checkins)
        val s = l.milestones.single()
        assertEquals(0.0, s.value, 1e-9)       // the streak broke
        assertEquals(0.75, s.best, 1e-9)       // but the furthest point stands
        assertEquals(setOf(25, 50, 75), s.checkpoints)
    }

    // ------------------------------------------------------------------ edges

    @Test fun `a milestone that started before tracking still counts those days`() {
        val m = Milestone(3, "Walk", "👟", MilestoneMeasure.STEPS_TOTAL, 0.0, 20_000.0, day0, d(30))
        val health = (0L..9L).associate { d(it) to HealthDay(d(it), steps = 1_000) }
        val l = ledger(listOf(m), today = d(9), health = health, since = d(6))
        assertEquals(10_000.0, l.milestones.single().value, 1e-9)
        // Checkpoints crossed before the replay began are paid on its first day.
        assertEquals(listOf(25), l.day(d(6))!!.milestoneEvents.map { it.percent })
        assertEquals(d(4), l.day(d(6))!!.milestoneEvents.single().date)
    }

    @Test fun `a milestone not started yet is upcoming and untouched`() {
        val m = weightGoal().copy(startDate = d(5), dueDate = d(45))
        val l = ledger(listOf(m), today = d(2), health = weights(1L to 150.0))
        val s = l.milestones.single()
        assertEquals(MilestoneState.UPCOMING, s.state)
        assertEquals(0.0, s.best, 1e-9)
        assertNull(s.reachedOn)
    }

    @Test fun `pace reading says ahead or behind and by how much`() {
        val m = weightGoal() // 20 lb over 40 days: half a pound a day
        val ahead = ledger(listOf(m), today = d(10), health = weights(9L to 192.0)).milestones.single()
        assertTrue(ahead.aheadOfPace)                 // 8 lb down, pace says 5
        assertEquals(3.0, ahead.paceGap, 1e-9)
        val behind = ledger(listOf(m), today = d(20), health = weights(9L to 196.0)).milestones.single()
        assertFalse(behind.aheadOfPace)               // 4 lb down, pace says 10
        assertEquals(6.0, behind.paceGap, 1e-9)
        assertEquals(20, behind.daysLeft)
    }

    @Test fun `no milestones changes nothing`() {
        val habit = Habit(1, "h", "•", Schedule.Daily, createdOn = day0)
        val checkins = listOf(Checkin(1, day0, 1))
        val plain = Ledger.compute(listOf(habit), checkins, emptyMap(), day0, d(2))
        val with = ledger(emptyList(), today = d(2), habits = listOf(habit), checkins = checkins)
        assertEquals(plain.totalXp, with.totalXp)
        assertEquals(plain.heat, with.heat)
        assertTrue(with.milestones.isEmpty())
    }
}
