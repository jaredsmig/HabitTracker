package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The vitamin quest: matching by name, its codec, its day facts, and missing data. Made-up names only. */
class SupplementTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)
    private val rule = AutoRule.SupplementLogged("Sunny Drops")

    private fun e(minute: Int, name: String?, kcal: Double? = 0.0) = NutritionEntry(minute, name, kcal)

    // ------------------------------------------------------------------ matching

    @Test fun `the name matches anywhere in the entry, in any letter case`() {
        assertTrue(rule.matches(e(0, "Brand X sunny drops 1000 IU")))
        assertTrue(rule.matches(e(0, "SUNNY DROPS")))
        assertFalse(rule.matches(e(0, "Sunny")))
        assertFalse(rule.matches(e(0, null)))
        assertFalse(AutoRule.SupplementLogged("  ").matches(e(0, "anything")))
    }

    @Test fun `the first match of the day is the one kept`() {
        val entries = listOf(e(13 * 60, "Toast", 120.0), e(20 * 60 + 5, "Sunny Drops"), e(8 * 60 + 12, "sunny drops"))
        assertEquals(8 * 60 + 12, rule.firstMatch(entries))
        assertNull(rule.firstMatch(listOf(e(60, "Toast", 120.0))))
        val other = AutoRule.SupplementLogged("Fishy Gel")
        assertEquals(mapOf(rule.key to 492), Supplements.firstMatches(entries, listOf(rule, other)))
    }

    @Test fun `progress and status read the stored match`() {
        val day = HealthDay(mon, supplementsAt = mapOf(rule.key to 8 * 60 + 12))
        assertEquals(1, rule.progress(day, 1))
        assertEquals("Logged at 8:12am", rule.status(day, 1))
        val none = HealthDay(mon, caloriesIn = 900.0, supplementsAt = emptyMap())
        assertEquals(0, rule.progress(none, 1))
        assertEquals("Not logged yet today", rule.status(none, 1))
        assertEquals(0, rule.progress(null, 1))
        assertEquals(AutoSource.NUTRITION, rule.source)
    }

    @Test fun `the key ignores letter case and spaces around the name`() {
        assertEquals(rule.key, AutoRule.SupplementLogged(" SUNNY drops ").key)
    }

    @Test fun `clock times read like a phone`() {
        assertEquals("12:00am", Supplements.clock(0))
        assertEquals("8:12am", Supplements.clock(492))
        assertEquals("12:05pm", Supplements.clock(12 * 60 + 5))
        assertEquals("11:59pm", Supplements.clock(24 * 60 - 1))
    }

    // ------------------------------------------------------------------ codec and storage

    @Test fun `the rule round-trips through the codec, by-hand switch too`() {
        val odd = AutoRule.SupplementLogged("B-50 + hand; x=1%")
        for (r in listOf(rule, odd)) {
            assertEquals(r, HabitCodec.decodeAutoRule(HabitCodec.encode(r)))
            val stored = HabitCodec.encodeAuto(r, handToo = true)
            assertEquals(r, HabitCodec.decodeAutoRule(stored))
            assertTrue(HabitCodec.decodeHandToo(stored))
            assertFalse(HabitCodec.decodeHandToo(HabitCodec.encodeAuto(r, handToo = false)))
        }
        assertEquals("supp:name=Sunny%20Drops", HabitCodec.encode(rule))
    }

    @Test fun `bad or empty codes decode to no rule`() {
        listOf("supp", "supp:", "supp:name=", "supp:name=%20", "supp:name=%zz", "supp:n=VITAMIN_D;min=25", "supplement")
            .forEach { assertEquals(it, AutoRule.None, HabitCodec.decodeAutoRule(it)) }
    }

    @Test fun `day facts round-trip, and bad lines are dropped`() {
        val m = mapOf(rule.key to 492, AutoRule.SupplementLogged("Fishy Gel").key to 1200)
        assertEquals(m, Supplements.decode(Supplements.encode(m)))
        assertEquals(emptyMap<String, Int>(), Supplements.decode(Supplements.encode(emptyMap())))
        assertNull(Supplements.decode(Supplements.encode(null)))
        assertEquals(mapOf("k" to 5), Supplements.decode("5 k\nx y\n9999 z\n7"))
    }

    @Test fun `a fresh read replaces watched rules and keeps the rest`() {
        val stored = mapOf("old" to 100, "watched" to 200)
        assertEquals(mapOf("old" to 100, "watched" to 300),
            Supplements.merge(stored, mapOf("watched" to 300), setOf("watched"), hadEntries = true))
        assertEquals(mapOf("old" to 100), Supplements.merge(stored, emptyMap(), setOf("watched"), hadEntries = true))
        assertNull(Supplements.merge(stored, emptyMap(), setOf("watched"), hadEntries = false))
    }

    @Test fun `name suggestions are distinct, recent first, never blank`() {
        val list = listOf(
            mon to e(60, "Toast", 120.0), tue to e(30, "Sunny Drops"), tue to e(600, "sunny drops"),
            tue to e(700, " "), tue to e(800, null),
        )
        assertEquals(listOf("sunny drops", "Toast"), Supplements.nameSuggestions(list))
    }

    @Test fun `a vitamin-sounding quest is offered the Cronometer link`() {
        assertEquals(KnownLinks.CRONOMETER, KnownLinks.suggestion("Take vitamin", null)?.link)
        assertNull(KnownLinks.suggestion("Take vitamin", KnownLinks.CRONOMETER))
    }

    // ------------------------------------------------------------------ the replay

    private fun habit(auto: AutoRule) = Habit(1, "Vitamin", "💊", Schedule.Daily, autoRule = auto, createdOn = mon)

    @Test fun `a day with no nutrition at all is excused under a forgiving tier`() {
        val health = mapOf(
            mon to HealthDay(mon, steps = 3_000), // steps but no nutrition
        )
        val l = Ledger.compute(listOf(habit(rule)), emptyList(), health, mon, tue, rules = PenaltyRules.COOK)
        assertTrue(l.day(mon)!!.habits.single().excused)
        assertEquals(0, l.heat)
    }

    @Test fun `a day with food but no match is a real miss`() {
        val health = mapOf(mon to HealthDay(mon, caloriesIn = 1500.0, mealsLogged = 4, supplementsAt = emptyMap()))
        val l = Ledger.compute(listOf(habit(rule)), emptyList(), health, mon, tue, rules = PenaltyRules.COOK)
        assertFalse(l.day(mon)!!.habits.single().excused)
        assertFalse(l.day(mon)!!.habits.single().complete)
        assertTrue(l.heat > 0)
    }

    @Test fun `a vitamin alone counts as nutrition arriving`() {
        assertTrue(HealthDay(mon, supplementsAt = emptyMap()).nutritionReported)
        assertFalse(HealthDay(mon, steps = 10).nutritionReported)
        assertTrue(HealthDay(mon, caloriesIn = 10.0).nutritionReported)
    }

    @Test fun `past days replay from the stored matches`() {
        val health = mapOf(
            mon to HealthDay(mon, supplementsAt = mapOf(rule.key to 480)),
            tue to HealthDay(tue, caloriesIn = 900.0, supplementsAt = emptyMap()),
            wed to HealthDay(wed, supplementsAt = mapOf(rule.key to 500)),
        )
        val l = Ledger.compute(listOf(habit(rule)), emptyList(), health, mon, wed, rules = PenaltyRules.COOK)
        assertTrue(l.day(mon)!!.habits.single().complete)
        assertFalse(l.day(tue)!!.habits.single().complete)
        assertTrue(l.day(wed)!!.habits.single().complete)
    }

    @Test fun `it can't be checked by hand unless the switch is on`() {
        assertFalse(habit(rule).checkableByHand)
        assertTrue(habit(rule).copy(handToo = true).checkableByHand)
    }
}
