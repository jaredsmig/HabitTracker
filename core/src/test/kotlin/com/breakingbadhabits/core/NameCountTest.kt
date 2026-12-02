package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameCountTest {
    @Test fun `the one number in a name goes up and down`() {
        assertEquals(23, NameCount.of("23 push-ups"))
        assertEquals("24 push-ups", NameCount.bump("23 push-ups", 1))
        assertEquals("Sit-ups x 22", NameCount.bump("Sit-ups x 23", -1))
        assertEquals("Plank 100s", NameCount.bump("Plank 99s", 1))
    }

    @Test fun `no number, or more than one, means no count`() {
        assertNull(NameCount.of("Read"))
        assertNull(NameCount.bump("Read", 1))
        assertNull(NameCount.of("3 sets of 20"))
        assertNull(NameCount.bump("3 sets of 20", 1))
    }

    @Test fun `a count never drops below one`() {
        assertNull(NameCount.bump("1 push-up", -1))
        assertEquals("2 push-up", NameCount.bump("1 push-up", 1))
    }
}
