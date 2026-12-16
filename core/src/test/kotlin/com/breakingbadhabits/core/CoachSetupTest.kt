package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CoachSetupTest {
    private val setup = CoachSetup(
        dumbbells = listOf(30.0, 12.5, 20.0),
        gear = setOf(Gear.PULL_UP_BAR, Gear.BENCH),
        daysPerWeek = 4, minutes = 60, core = false,
        start = LocalDate.of(2026, 1, 5), avoid = setOf(57L, 17L),
    )

    @Test fun `round trips through its stored line`() {
        assertEquals(setup, CoachSetup.decode(setup.encode()))
        val bare = CoachSetup(start = LocalDate.of(2026, 1, 5))
        assertEquals(bare, CoachSetup.decode(bare.encode()))
    }

    @Test fun `nothing or nonsense reads as no setup`() {
        assertNull(CoachSetup.decode(null))
        assertNull(CoachSetup.decode(""))
        assertNull(CoachSetup.decode("hello"))
        assertNull(CoachSetup.decode("v1;d=abc;s=2026-01-05"))
    }

    @Test fun `owned dumbbells step up and down in order`() {
        val db = Equipment.DUMBBELL
        assertEquals(listOf(12.5, 20.0, 30.0), setup.weightsFor(db))
        assertEquals(30.0, setup.nextUp(db, 20.0)!!, 1e-9)
        assertNull(setup.nextUp(db, 30.0))
        assertEquals(12.5, setup.nextDown(db, 20.0)!!, 1e-9)
        assertNull(setup.nextDown(db, 12.5))
        assertEquals(20.0, setup.atOrBelow(db, 27.5)!!, 1e-9)
        assertEquals(12.5, setup.atOrBelow(db, 5.0)!!, 1e-9) // the lightest when all are heavier
    }

    @Test fun `bodyweight and missing gear have no weights`() {
        assertEquals(emptyList<Double>(), setup.weightsFor(Equipment.BODYWEIGHT))
        assertEquals(emptyList<Double>(), setup.weightsFor(Equipment.BARBELL))
        assertEquals(50.0, setup.copy(gear = setOf(Gear.BARBELL)).nextUp(Equipment.BARBELL, 45.0)!!, 1e-9)
    }

    @Test fun `plan weeks start on Monday`() {
        assertEquals(LocalDate.of(2026, 1, 5), CoachSetup.mondayOf(LocalDate.of(2026, 1, 11)))
    }
}
