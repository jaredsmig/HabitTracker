package com.breakingbadhabits.core

/**
 * What YNAB's own app means by "uncategorized" and "overspent". Its API is looser than its app:
 * asking it for uncategorized transactions also returns transfers between budget accounts and
 * everything in tracking accounts, none of which the app asks you to categorize; and a month's
 * categories include YNAB's hidden built-in ones ("Uncategorized", "Inflow: Ready to Assign"),
 * whose balance can go below zero without anything showing as overspent. These rules count only
 * what the app would show you.
 */
object YnabRules {
    /** The hidden group that holds YNAB's built-in categories. */
    const val INTERNAL_GROUP = "Internal Master Category"

    data class Tx(
        val accountId: String,
        val categoryId: String?,
        val transferAccountId: String? = null,
        val deleted: Boolean = false,
        val subtransactions: List<Sub> = emptyList(),
    )

    data class Sub(val categoryId: String?, val transferAccountId: String? = null, val deleted: Boolean = false)

    /**
     * Whether YNAB would show [tx] as needing a category. [onBudget] holds the ids of open
     * budget accounts.
     *  - Transactions in tracking accounts never take a category.
     *  - A transfer to another budget account takes none; a transfer to a tracking account does.
     *  - A split needs one only if one of its parts does.
     */
    fun needsCategory(tx: Tx, onBudget: Set<String>): Boolean {
        if (tx.deleted || tx.accountId !in onBudget) return false
        val live = tx.subtransactions.filterNot { it.deleted }
        if (live.isNotEmpty()) return live.any { lacks(it.categoryId, it.transferAccountId, onBudget) }
        return lacks(tx.categoryId, tx.transferAccountId, onBudget)
    }

    private fun lacks(categoryId: String?, transferTo: String?, onBudget: Set<String>): Boolean =
        categoryId == null && (transferTo == null || transferTo !in onBudget)

    /** Whether a category counts as overspent the way YNAB's app shows it: red, and yours. */
    fun overspent(balance: Long, hidden: Boolean, deleted: Boolean, groupName: String?): Boolean =
        balance < 0 && !hidden && !deleted && groupName != INTERNAL_GROUP
}
