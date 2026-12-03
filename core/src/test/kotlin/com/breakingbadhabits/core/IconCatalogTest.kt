package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconCatalogTest {
    @Test fun `the thing beats the verb`() {
        assertEquals("🎟️", IconCatalog.guess("Buy tickets"))
        assertEquals(listOf("🎟️", "🛒"), IconCatalog.suggest("buy tickets"))
        assertEquals("🏦", IconCatalog.guess("CALL the bank"))
        assertEquals("📞", IconCatalog.suggest("Call the bank")[1])
        assertEquals("🌱", IconCatalog.guess("Water the plants"))
        assertEquals("🐶", IconCatalog.guess("walk the dog"))
    }

    @Test fun `a verb alone still picks`() {
        assertEquals("🛒", IconCatalog.guess("buy stuff"))
        assertEquals("📞", IconCatalog.guess("Call Sam"))
        assertEquals("🎁", IconCatalog.guess("Gift for Sam"))
    }

    @Test fun `plurals and phrases`() {
        assertEquals("👁️", IconCatalog.guess("Buy contacts"))
        assertEquals("🛒", IconCatalog.guess("buy groceries"))
        assertEquals("👔", IconCatalog.guess("pick up dry cleaning"))
        assertEquals("🧽", IconCatalog.guess("do the dishes"))
        // "credit card" is a card to pay, not a greeting card.
        assertEquals("💳", IconCatalog.guess("Pay credit card"))
        assertEquals("🧮", IconCatalog.guess("file taxes"))
    }

    @Test fun `nothing fits`() {
        assertEquals("✅", IconCatalog.guess("Rebuy"))
        assertEquals("✅", IconCatalog.guess(""))
        assertEquals(emptyList<String>(), IconCatalog.suggest("   "))
    }

    @Test fun `search by word start or section`() {
        assertEquals("🎟️", IconCatalog.search("tick").first())
        assertTrue("🍕" in IconCatalog.search("food"))
        assertTrue("🐶" in IconCatalog.search("Dogs"))
        assertEquals(emptyList<String>(), IconCatalog.search(""))
        assertEquals(emptyList<String>(), IconCatalog.search("zzzq"))
        // Exact words first: "car" is the car before "card".
        assertEquals("🚗", IconCatalog.search("car").first())
    }

    @Test fun `each icon is offered once`() {
        val icons = IconCatalog.all.map { it.icon }
        assertEquals(icons.groupBy { it }.filterValues { it.size > 1 }.keys, emptySet<String>())
        assertTrue(icons.size > 250)
        assertTrue(IconCatalog.DEFAULT in icons)
    }

    @Test fun `your own icons, most used first`() {
        assertEquals(listOf("🦄", "🎟️", "⭐"), IconCatalog.yours(listOf("⭐", "🦄", "🎟️", "🦄", "", "🎟️", "🦄")))
    }

    @Test fun `typed emoji become your own icon`() {
        assertEquals("🦄", IconCatalog.customIcon("🦄"))
        assertEquals("🦄", IconCatalog.customIcon(" 🦄🐶 "))
        assertEquals("👍🏽", IconCatalog.customIcon("👍🏽 nice"))
        assertEquals("👨‍👩‍👧", IconCatalog.customIcon("👨‍👩‍👧"))
        assertEquals("🇨🇦", IconCatalog.customIcon("🇨🇦🇺🇸"))
        assertEquals("❤️", IconCatalog.customIcon("❤️"))
        assertEquals("1️⃣", IconCatalog.customIcon("1️⃣"))
        assertNull(IconCatalog.customIcon("ticket"))
        assertNull(IconCatalog.customIcon("12"))
        assertNull(IconCatalog.customIcon("  "))
    }
}
