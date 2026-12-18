package com.breakingbadhabits.core

import java.time.LocalDate

/** What was done with one card in the end-of-day wrap. */
/** What became of a wrap card. NOT_NEEDED: another quest done in the wrap covered it. */
enum class WrapChoice { DONE, SKIP, SNOOZE, LATER, NOT_NEEDED }

/**
 * One quest in the wrap's deck, with the swipes it allows: right finishes it (hand quests only),
 * left skips it and up snoozes it (only while it's untouched, as on Today).
 */
data class WrapCard(
    val row: HabitDay,
    val canDone: Boolean,
    val canSkip: Boolean,
    val canSnooze: Boolean,
) {
    val id: Long get() = row.habit.id
}

/** A streak named on the recap: kept by a Done, lost to a skip, or ending at 4am if left open. */
data class WrapStreak(val name: String, val emoji: String, val days: Int)

/** The closing screen of the wrap, read from the replay before and after it. Nothing is stored. */
data class WrapRecap(
    val done: Int,
    val skipped: Int,
    val snoozed: Int,
    /** Cards passed over with "Not now", plus any not reached: still open, a miss at day's end. */
    val leftOpen: Int,
    /** Cards covered by another quest done in the wrap: not needed, streak held. */
    val notNeeded: Int = 0,
    /** What total XP moved by during the wrap. */
    val xp: Long,
    /** The day's XP as it stands now. */
    val dayXp: Long,
    /** Where heat ends up tonight, before and after the wrap. */
    val heatTonightBefore: Int,
    val heatTonightAfter: Int,
    val perfect: Boolean,
    val kept: List<WrapStreak>,
    val lost: List<WrapStreak>,
    val atRisk: List<WrapStreak>,
)

/**
 * The end-of-day wrap: Today's still-open quests one card at a time, each swiped Done, Skip or
 * Snooze with the same actions (and costs) as Today. Display and choice only; the actions it
 * takes are the ordinary check-ins and marks, so the replay scores them as usual.
 */
object EndOfDayWrap {
    /** Whether [row] still asks for something today: due and untouched by a decision. */
    fun isOpen(row: HabitDay): Boolean =
        row.due && !(row.complete || row.notOwed || row.putAway || row.skipped || row.snoozed || row.excused)

    /**
     * The deck: open quests in Today's order, each with the swipes it allows. Quests with none are
     * left out. A quest that covers another ([Habit.coveredBy]) is dealt before it ([CoverOrder]), so swiping it done
     * can take the covered one (push-ups after a workout) off the deck before it comes up.
     */
    fun deck(rows: List<HabitDay>): List<WrapCard> = CoverOrder.parentsFirst(rows.filter(::isOpen)) { it.habit }.map { row ->
        val untouched = row.progress == 0
        WrapCard(
            row = row,
            canDone = row.habit.checkableByHand,
            canSkip = untouched && row.canSkip,
            canSnooze = untouched && row.canSnooze,
        )
    }.filter { it.canDone || it.canSkip || it.canSnooze }

    /**
     * The first card from [from] on that still needs a decision, read from the [live] rows (a
     * card whose quest isn't open any more, like push-ups after a workout, is passed over).
     * [deck]'s size when none is left.
     */
    fun nextOpen(deck: List<WrapCard>, from: Int, live: List<HabitDay>): Int {
        val byId = live.associateBy { it.habit.id }
        var i = from.coerceAtLeast(0)
        while (i < deck.size) {
            val row = byId[deck[i].id]
            if (row == null || isOpen(row)) return i
            i++
        }
        return deck.size
    }

    /**
     * Where the deck goes after the card with [thrownId] was handled: the place just past that
     * card, never back behind [index]. Worked out from the card itself, not from the card on show,
     * because by the time a swiped card has flown off, its check-in may already have landed and
     * moved the card on show along (see [nextOpen]); stepping past that one would skip it unseen.
     * [index] unchanged when the card isn't in the deck.
     */
    fun afterThrow(deck: List<WrapCard>, index: Int, thrownId: Long): Int {
        val at = deck.indexOfFirst { it.id == thrownId }
        return if (at < 0) index else maxOf(index, at + 1)
    }

    private fun rowOn(l: Ledger, date: LocalDate, id: Long): HabitDay? =
        l.day(date)?.habits?.firstOrNull { it.habit.id == id }

    private fun streakOn(l: Ledger, date: LocalDate, id: Long): Int =
        rowOn(l, date, id)?.streak ?: l.streaks[id] ?: 0

    /**
     * The recap for [deck], from the replay [before] the wrap opened and [after] it ended. Each
     * card is read from what actually landed, so a check that didn't go through (YNAB not clear,
     * the app not opened) shows as still open, not done.
     */
    fun recap(before: Ledger, after: Ledger, date: LocalDate, deck: List<WrapCard>): WrapRecap {
        fun streak(card: WrapCard, days: Int) = WrapStreak(card.row.habit.name, card.row.habit.emoji, days)
        val kept = mutableListOf<WrapStreak>()
        val lost = mutableListOf<WrapStreak>()
        val atRisk = mutableListOf<WrapStreak>()
        var done = 0
        var skipped = 0
        var snoozed = 0
        var open = 0
        var notNeeded = 0
        for (card in deck) {
            val was = streakOn(before, date, card.id)
            val now = streakOn(after, date, card.id)
            val row = rowOn(after, date, card.id)
            when (choiceOf(row)) {
                WrapChoice.DONE -> { done++; if (now > 1) kept += streak(card, now) }
                WrapChoice.SKIP -> { skipped++; if (was > now) lost += streak(card, was) }
                WrapChoice.SNOOZE -> { snoozed++; if (was > now) lost += streak(card, was) }
                WrapChoice.LATER -> { open++; if (was > 0) atRisk += streak(card, was) }
                WrapChoice.NOT_NEEDED -> notNeeded++
            }
        }
        return WrapRecap(
            done = done,
            skipped = skipped,
            snoozed = snoozed,
            leftOpen = open,
            notNeeded = notNeeded,
            xp = after.totalXp - before.totalXp,
            dayXp = after.day(date)?.xp ?: 0,
            heatTonightBefore = before.tonightHeat,
            heatTonightAfter = after.tonightHeat,
            perfect = after.day(date)?.perfect == true,
            kept = kept.sortedByDescending { it.days },
            lost = lost.sortedByDescending { it.days },
            atRisk = atRisk.sortedByDescending { it.days },
        )
    }

    /** What became of a card's quest, read from its row after the wrap; missing reads as still open. */
    fun choiceOf(row: HabitDay?): WrapChoice = when {
        row == null -> WrapChoice.LATER
        row.coveredBy != null -> WrapChoice.NOT_NEEDED
        row.complete -> WrapChoice.DONE
        row.skipped -> WrapChoice.SKIP
        row.snoozed -> WrapChoice.SNOOZE
        else -> WrapChoice.LATER
    }
}
