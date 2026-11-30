package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Random

/**
 * A made-up but realistic history for pacing tests: the starter quest list plus two (about 15
 * quests a day), every quest checkable by hand, done with a fixed chance on each due day. A seeded random
 * makes it the same history on every run. No real data.
 */
object SyntheticHistory {
    val start: LocalDate = LocalDate.of(2026, 6, 1) // a Monday

    /**
     * The starter list plus two more daily quests, so about 15 are due a day (13 daily, and the
     * weekly and N-a-week ones average out to 2 more). Every quest is a plain hand check.
     */
    val habits: List<Habit> = (StarterHabits.list(start) + listOf(
        Habit(0, "Stretch", "•", Schedule.Daily, createdOn = start),
        Habit(0, "Journal", "•", Schedule.Daily, createdOn = start),
    )).mapIndexed { i, h -> h.copy(id = i + 1L, autoRule = AutoRule.None, handToo = false, sortOrder = i) }

    /**
     * Check-ins for [days] days from [start]: each due occurrence is done with chance [rate].
     * One day in ten is a bad day, done at [badRate]. N-a-week quests are tried Monday,
     * Wednesday and Friday (Saturday for once a week).
     */
    fun checkins(days: Int, rate: Double = 0.85, badRate: Double = 0.4, seed: Long = 42L): List<Checkin> {
        val rnd = Random(seed)
        val out = ArrayList<Checkin>()
        for (i in 0 until days) {
            val date = start.plusDays(i.toLong())
            val p = if (rnd.nextInt(10) == 0) badRate else rate
            for (h in habits) {
                val tryToday = when (val s = h.schedule) {
                    is Schedule.TimesPerWeek -> date.dayOfWeek in
                        if (s.times == 1) setOf(DayOfWeek.SATURDAY)
                        else setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
                    else -> s.isDue(date)
                }
                if (!tryToday) continue
                // Every unit of a multi-count quest is its own chance (Brush teeth 2/day).
                val count = (1..h.target).count { rnd.nextDouble() < p }
                if (count > 0) out += Checkin(h.id, date, count)
            }
        }
        return out
    }

    fun ledger(days: Int, rules: PenaltyRules = PenaltyRules.COOK, rate: Double = 0.85, badRate: Double = 0.4): Ledger =
        Ledger.compute(habits, checkins(days, rate, badRate), emptyMap(), start, start.plusDays(days - 1L), rules = rules)
}
