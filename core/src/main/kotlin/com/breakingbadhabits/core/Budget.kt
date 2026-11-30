package com.breakingbadhabits.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One budget account as YNAB reports it, reduced to what the reconcile rule needs. */
data class BudgetAccount(val name: String, val lastReconciled: LocalDate?)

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
         * Folding a new look into what was already recorded for the day: once clean, the day
         * stays clean, and the best (smallest) reconcile age seen that day is kept. A purchase
         * importing at 5pm must not undo the categorizing you finished at 9am.
         */
        fun mergeClean(before: Boolean?, now: Boolean): Boolean = before == true || now

        fun mergeAge(before: Int?, now: Int?): Int? = when {
            before == null -> now
            now == null -> before
            else -> minOf(before, now)
        }
    }
}
