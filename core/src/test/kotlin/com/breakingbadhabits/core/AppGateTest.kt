package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AppGateTest {
    private val day = LocalDate.of(2026, 12, 1)
    private fun duo(gate: Boolean = true, link: String? = "app:com.duolingo|https://www.duolingo.com/learn") =
        Habit(1, "Duolingo", "🦉", Schedule.Daily, createdOn = day, link = link, appGate = gate)

    @Test fun `a gated quest names the app it waits for`() {
        assertEquals("com.duolingo", duo().gateApp)
        assertNull(duo(gate = false).gateApp)
        // Only an app link can gate: a website or no link means no gate.
        assertNull(duo(link = "https://www.duolingo.com").gateApp)
        assertNull(duo(link = null).gateApp)
    }

    @Test fun `a minute in the app opens the gate`() {
        assertFalse(AppGate.allows(0))
        assertFalse(AppGate.allows(59_999))
        assertTrue(AppGate.allows(60_000))
        assertTrue(AppGate.allows(25 * 60_000))
    }

    @Test fun `without usage access the gate stays open`() {
        // Missing data never blocks a check.
        assertTrue(AppGate.allows(null))
    }

    @Test fun `the gate rides along in the stored rule and round trips`() {
        val none = HabitCodec.encodeAuto(AutoRule.None, handToo = false, appGate = true)
        assertTrue(HabitCodec.decodeAppGate(none))
        assertFalse(HabitCodec.decodeHandToo(none))
        assertEquals(AutoRule.None, HabitCodec.decodeAutoRule(none))
        val both = HabitCodec.encodeAuto(AutoRule.Steps(8_000), handToo = true, appGate = true)
        assertTrue(HabitCodec.decodeAppGate(both))
        assertTrue(HabitCodec.decodeHandToo(both))
        assertEquals(AutoRule.Steps(8_000), HabitCodec.decodeAutoRule(both))
        // Stored before the gate existed: off.
        assertFalse(HabitCodec.decodeAppGate(HabitCodec.encodeAuto(AutoRule.Steps(8_000), handToo = true)))
        assertTrue(HabitCodec.decodeHandToo(HabitCodec.encodeAuto(AutoRule.Steps(8_000), handToo = true)))
    }
}
