package com.breakingbadhabits.core

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * One quest on one day, with what it did to the day's score: the XP it earned and the heat it
 * added. Worked out from the same replay as the totals ([DaySummary] and [DayAudit]).
 */
data class QuestLine(
    val habit: Habit,
    val state: QuestDayState,
    val progress: Int,
    val target: Int,
    /** XP it earned, before the day's heat tax (the tax and the boost belong to the whole day). */
    val xp: Long,
    /** XP it would have paid had it been done, before the tax: what it left on the table. */
    val xpMissed: Double,
    /**
     * Heat it added. For today, what it adds tonight if it stays as it is. 0 for the misses a
     * shield took ([shielded]); a skip's heat is never taken.
     */
    val heat: Double,
    /** Its misses were taken by a shield: no heat for them. */
    val shielded: Boolean = false,
    /** Done on a day that doesn't pay it: an N-a-week or N-a-month quest pays when its period is judged. */
    val paysLater: Boolean = false,
    /** An N-a-week or N-a-month quest paid tonight for its whole week or month. */
    val forPeriod: Boolean = false,
)

/**
 * One day, explained: one plain sentence on why it came out as it did ([why]), the day's math
 * ([audit]), and every quest with its part in it, split into what was missed, what was done and
 * what didn't count. Read-only; nothing here is stored.
 */
data class DayBreakdown(
    val date: LocalDate,
    val audit: DayAudit,
    val why: String,
    /** Missed, part done, honest misses, still to do (today), skipped and snoozed: what cost something. */
    val missed: List<QuestLine>,
    val done: List<QuestLine>,
    /** Excused (no data came in) and pause days: held against nothing. */
    val notCounted: List<QuestLine>,
    /** The day's XP split: a full day over how many counted. Null when nothing counted. */
    val worth: DayWorth?,
    /**
     * On a weak day (or one a shield took): the share done one more quest would have made, when
     * that clears the safe line. Null otherwise.
     */
    val oneMoreShare: Double?,
) {
    val finished: Boolean get() = audit.finished

    companion object {
        private val missedOrder = listOf(
            QuestDayState.OPEN, QuestDayState.MISSED, QuestDayState.PARTIAL, QuestDayState.HONEST,
            QuestDayState.SKIPPED, QuestDayState.SNOOZED,
        )
        private val notCountedStates = setOf(QuestDayState.EXCUSED, QuestDayState.PAUSED)

        /** The breakdown of [date], or null when the replay has no such day. */
        fun of(ledger: Ledger, date: LocalDate): DayBreakdown? {
            val day = ledger.day(date) ?: return null
            val audit = ledger.audit.firstOrNull { it.date == date } ?: return null
            val worth = DayWorth.of(audit)
            val xpEach = worth?.xpEach ?: 0.0
            val heatPerThird = if (day.heatJudged > 0) {
                Ledger.HEAT_FOR_BLANK_DAY.toDouble() / (day.heatJudged * Ledger.SKIPS_PER_MISS)
            } else 0.0

            var skipsSeen = 0
            val seen = HashSet<Long>()
            val lines = day.habits.mapNotNull { row ->
                val id = row.habit.id
                if (!seen.add(id)) return@mapNotNull null
                val misses = day.heatMissedBy[id] ?: 0
                val skips = day.heatSkippedBy[id] ?: 0
                var state = QuestHistory.stateOn(day, id, date, ledger.today)
                // A sliding or N-a-week quest judged on this day shows as missed here.
                if (misses > 0 && state in setOf(QuestDayState.OPTIONAL, QuestDayState.NOT_DUE)) {
                    state = QuestDayState.MISSED
                }
                if (state != QuestDayState.DONE && state !in missedOrder && state !in notCountedStates) {
                    return@mapNotNull null
                }
                // Skips weigh by the day's count: the first few a third of a miss, the rest whole.
                var skipThirds = 0
                repeat(skips) {
                    skipThirds += if (skipsSeen < Ledger.CHEAP_SKIPS_PER_DAY) 1 else Ledger.SKIPS_PER_MISS
                    skipsSeen++
                }
                val shielded = audit.shieldUsed && misses > 0
                val missThirds = if (shielded) 0 else misses * Ledger.SKIPS_PER_MISS
                val unpaid = when (state) {
                    QuestDayState.DONE -> 0
                    QuestDayState.HONEST -> day.heatJudgedBy[id] ?: 1
                    QuestDayState.SNOOZED -> if (row.habit.schedule is Schedule.Daily) 1 else 0
                    else -> misses + skips
                }
                QuestLine(
                    habit = row.habit,
                    state = state,
                    progress = row.progress,
                    target = row.target,
                    xp = row.xp,
                    xpMissed = unpaid * xpEach,
                    heat = (missThirds + skipThirds) * heatPerThird,
                    shielded = shielded,
                    paysLater = state == QuestDayState.DONE && row.xp == 0L && row.weekTarget != null,
                    forPeriod = row.weekTarget != null && row.xp > 0L,
                )
            }.toMutableList()
            // An N-a-week (or month) quest whose sessions were all done earlier is judged and paid
            // tonight without a row of its own: give it a line, so the day's XP is all accounted for.
            val paidCount = audit.judged + audit.snoozed
            day.heatJudgedBy.forEach { (id, judged) ->
                if (id in seen || paidCount <= 0) return@forEach
                val habit = ledger.days.values.asSequence().flatMap { it.habits.asSequence() }
                    .firstOrNull { it.habit.id == id }?.habit ?: return@forEach
                val done = judged - (day.heatMissedBy[id] ?: 0) - (day.heatSkippedBy[id] ?: 0)
                if (done <= 0) return@forEach
                val xp = Math.round(Leveling.GOOD_DAY_XP.toDouble() * done / paidCount)
                lines += QuestLine(habit, QuestDayState.DONE, habit.target, habit.target, xp, 0.0, 0.0, forPeriod = true)
            }
            val missed = lines.filter { it.state in missedOrder }.sortedBy { missedOrder.indexOf(it.state) }
            val done = lines.filter { it.state == QuestDayState.DONE }
            val notCounted = lines.filter { it.state in notCountedStates }

            val oneMore = if (audit.finished && !audit.paused && (audit.decayXp > 0 || audit.shieldUsed) && audit.missed > 0) {
                Leveling.doneShare(audit.judged, audit.missed - 1, audit.skipped)
                    ?.takeIf { it >= ledger.rules.safeShare - 1e-9 }
            } else null

            return DayBreakdown(date, audit, why(ledger, audit), missed, done, notCounted, worth, oneMore)
        }

        private fun percent(share: Double): String = "${(share * 100).roundToInt()}%"

        /** One or two plain sentences: why the day came out as it did. */
        fun why(ledger: Ledger, a: DayAudit): String {
            if (a.paused) return "A pause day: nothing was judged, so no heat and no loss. What you did still paid."
            if (a.questsDue == 0 && a.judged == 0 && a.snoozed == 0) return "Nothing was due."
            val share = a.doneShare?.let { " (${percent(it)})" } ?: ""
            val skipped = if (a.questsSkipped > 0) ", ${a.questsSkipped} skipped" else ""
            val safe = percent(ledger.rules.safeShare)
            val out = ArrayList<String>()
            if (!a.finished) {
                out += "So far ${a.questsDone} of ${a.questsDue} done$skipped$share."
                if (ledger.pendingHeat > 0 || ledger.tonightLoss > 0) {
                    val parts = listOfNotNull(
                        ledger.pendingHeat.takeIf { it > 0 }?.let { "adds $it heat" },
                        ledger.tonightLoss.takeIf { it > 0 }?.let { "takes back $it XP" },
                    )
                    out += "Left as it is, tonight ${parts.joinToString(" and ")}."
                } else if (a.perfectBonus > 0) {
                    out += "Everything done: the +${a.perfectBonus} perfect-day boost is in."
                }
                return out.joinToString(" ")
            }
            out += "You did ${a.questsDone} of ${a.questsDue}$skipped$share."
            when {
                a.perfectBonus > 0 -> out += "Everything done: the +${a.perfectBonus} perfect-day boost."
                a.shieldUsed -> out += "Under $safe is a weak day, but a shield took it: no XP lost, no heat for the misses."
                a.decayXp > 0 -> out += "Under $safe is a weak day, so the night took ${a.decayXp} XP back."
            }
            if (a.heatAdded > 0) {
                out += when {
                    a.missed == 0 -> "Your skips added ${a.heatAdded} heat."
                    a.skipped == 0 -> "Your ${a.missed} ${if (a.missed == 1) "miss" else "misses"} added ${a.heatAdded} heat."
                    else -> "Misses and skips added ${a.heatAdded} heat."
                }
            }
            if (a.heatCooled > 0) out += "Heat cooled ${a.heatCooled}."
            if (a.taxPercent > 0) out += "Heat tax took ${a.taxPercent}% of the day's XP."
            if (a.milestoneXp > 0) out += "A milestone paid ${a.milestoneXp} XP."
            return out.joinToString(" ")
        }
    }
}
