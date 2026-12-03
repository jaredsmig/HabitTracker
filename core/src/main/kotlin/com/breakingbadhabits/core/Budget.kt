package com.breakingbadhabits.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One budget account as YNAB reports it, reduced to what the reconcile rule needs. */
data class BudgetAccount(val name: String, val lastReconciled: LocalDate?)

/**
 * Whether a day's "categorize & cover" is done, folded check by check through the day.
 *
 * The first clean check marks the day done. If new work shows up after that, the day is
 * unchecked once ([reopened]); clear it again and it stays done for the rest of the day. So the
 * quiet check just after midnight can't finish a day before the bank imports land, and a purchase
 * importing at 5pm can't undo what you cleared in the morning. A day where nothing ever shows up
 * stays done.
 *
 * [hadWork] says whether any check that day found something to do. A day that stays clean from
 * its first check to its last never asked anything of you: "categorize & cover" is then not
 * needed that day, rather than done (see [AutoRule.notNeeded]).
 */
data class CleanDay(val clean: Boolean = false, val reopened: Boolean = false, val hadWork: Boolean = false) {
    fun fold(nowClean: Boolean): CleanDay {
        val next = when {
            nowClean -> copy(clean = true)
            clean && !reopened -> copy(clean = false, reopened = true)
            else -> this
        }
        return next.copy(hadWork = hadWork || !nowClean)
    }
}

/** What a look at YNAB found, and what it means for today's quests. */
data class BudgetCheck(
    val uncategorized: Int,
    val unapproved: Int,
    val accounts: List<BudgetAccount>,
    /** Categories with a negative balance this month: spending not yet covered. */
    val overspent: Int = 0,
) {
    /**
     * Nothing waiting on you: every transaction has a category and is approved, and no category
     * is overspent this month.
     */
    val clean: Boolean get() = uncategorized == 0 && unapproved == 0 && overspent == 0

    /** The account reconciled longest ago (never-reconciled counts as longest), or null if none. */
    val stalest: BudgetAccount?
        get() = accounts.minWithOrNull(compareBy<BudgetAccount, LocalDate?>(nullsFirst()) { it.lastReconciled })

    /**
     * Days since the stalest account was reconciled. A never-reconciled account makes this
     * [NEVER]; no accounts at all makes it null (nothing to judge).
     */
    fun reconcileAgeDays(today: LocalDate): Int? {
        val worst = stalest ?: return null
        val on = worst.lastReconciled ?: return NEVER
        return ChronoUnit.DAYS.between(on, today).toInt().coerceAtLeast(0)
    }

    companion object {
        const val NEVER = 100_000

        /**
         * Per-account reconcile dates as stored on a budget day: `id=2026-11-28;id2=never`.
         * Ids only; account names are never stored.
         */
        fun encodeReconciled(map: Map<String, LocalDate?>): String? =
            map.entries.sortedBy { it.key }.joinToString(";") { (id, d) -> "$id=${d ?: "never"}" }.ifEmpty { null }

        fun decodeReconciled(text: String?): Map<String, LocalDate?> =
            text.orEmpty().split(';').mapNotNull { part ->
                val id = part.substringBefore('=', "").trim()
                if (id.isEmpty()) return@mapNotNull null
                val d = part.substringAfter('=').trim()
                id to (if (d == "never") null else runCatching { LocalDate.parse(d) }.getOrNull())
            }.toMap()

        /**
         * Folding a new look into the day's record: each account keeps the latest reconcile date
         * seen that day, so a later check can only add to what was done. Accounts that have since
         * closed are kept for that day.
         */
        fun mergeReconciled(before: Map<String, LocalDate?>, now: Map<String, LocalDate?>): Map<String, LocalDate?> =
            (before.keys + now.keys).associateWith { id ->
                listOfNotNull(before[id], now[id]).maxOrNull()
            }

        /** Folding a new look into the day: the best (smallest) reconcile age seen is kept. */
        fun mergeAge(before: Int?, now: Int?): Int? = when {
            before == null -> now
            now == null -> before
            else -> minOf(before, now)
        }
    }
}

/**
 * The owner's switch (Dec 2026) of "categorize & cover" from automatic to a hand check that only
 * goes through when YNAB is clear right then. The app does it once to each automatic quest, from
 * the day it runs, so earlier days keep the automatic credit they had.
 */
object YnabByHand {
    fun needsSwitch(habit: Habit): Boolean =
        (habit.autoRule as? AutoRule.BudgetClean)?.let { it.handFrom == null } == true

    fun switched(habit: Habit, from: LocalDate): Habit =
        habit.copy(autoRule = AutoRule.BudgetClean(from), handToo = false)
}
