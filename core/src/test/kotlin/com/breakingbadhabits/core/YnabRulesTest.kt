package com.breakingbadhabits.core

import com.breakingbadhabits.core.YnabRules.Sub
import com.breakingbadhabits.core.YnabRules.Tx
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class YnabRulesTest {
    private val budget = setOf("checking", "card")

    @Test fun `a plain purchase with no category needs one`() {
        assertTrue(YnabRules.needsCategory(Tx("checking", null), budget))
    }

    @Test fun `a categorized purchase does not`() {
        assertFalse(YnabRules.needsCategory(Tx("checking", "groceries"), budget))
    }

    @Test fun `a transfer between budget accounts needs no category`() {
        assertFalse(YnabRules.needsCategory(Tx("checking", null, transferAccountId = "card"), budget))
    }

    @Test fun `a transfer out to a tracking account needs one`() {
        assertTrue(YnabRules.needsCategory(Tx("checking", null, transferAccountId = "mortgage"), budget))
    }

    @Test fun `tracking accounts never need categories`() {
        assertFalse(YnabRules.needsCategory(Tx("brokerage", null), budget))
    }

    @Test fun `closed or deleted accounts and deleted transactions are ignored`() {
        assertFalse(YnabRules.needsCategory(Tx("old-account", null), budget))
        assertFalse(YnabRules.needsCategory(Tx("checking", null, deleted = true), budget))
    }

    @Test fun `a fully categorized split is fine even though its parent has no category`() {
        val split = Tx("card", null, subtransactions = listOf(Sub("groceries"), Sub("household")))
        assertFalse(YnabRules.needsCategory(split, budget))
    }

    @Test fun `a split with an uncategorized part needs attention`() {
        val split = Tx("card", null, subtransactions = listOf(Sub("groceries"), Sub(null)))
        assertTrue(YnabRules.needsCategory(split, budget))
    }

    @Test fun `deleted split parts do not count`() {
        val split = Tx("card", null, subtransactions = listOf(Sub("groceries"), Sub(null, deleted = true)))
        assertFalse(YnabRules.needsCategory(split, budget))
    }

    @Test fun `built-in categories are never overspent`() {
        assertFalse(YnabRules.overspent(-5_000, hidden = false, deleted = false, groupName = YnabRules.INTERNAL_GROUP))
    }

    @Test fun `a red category of yours is overspent`() {
        assertTrue(YnabRules.overspent(-5_000, hidden = false, deleted = false, groupName = "Everyday"))
    }

    @Test fun `hidden, deleted and zero categories are not`() {
        assertFalse(YnabRules.overspent(-5_000, hidden = true, deleted = false, groupName = "Everyday"))
        assertFalse(YnabRules.overspent(-5_000, hidden = false, deleted = true, groupName = "Everyday"))
        assertFalse(YnabRules.overspent(0, hidden = false, deleted = false, groupName = "Everyday"))
    }
}
