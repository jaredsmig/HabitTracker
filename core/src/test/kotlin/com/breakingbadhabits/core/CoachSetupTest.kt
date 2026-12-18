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

    @Test fun `a days-a-week change is kept with the week it started`() {
        val changed = setup.withDays(3, LocalDate.of(2026, 2, 4))
        assertEquals(3, changed.daysPerWeek)
        assertEquals(4, changed.daysIn(LocalDate.of(2026, 1, 26)))
        assertEquals(3, changed.daysIn(LocalDate.of(2026, 2, 2)))
        assertEquals(changed, CoachSetup.decode(changed.encode()))
        // Changing back the same week replaces the change instead of piling up.
        val again = changed.withDays(5, LocalDate.of(2026, 2, 5))
        assertEquals(listOf(LocalDate.of(2026, 1, 5) to 4, LocalDate.of(2026, 2, 2) to 5), again.daysFrom)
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

    @Test fun `setup offers half steps like 7 and a half`() {
        assertEquals(listOf(5.0, 7.5, 10.0, 12.5), CoachSetup.COMMON_DUMBBELLS.take(4))
        assertEquals(50.0, CoachSetup.COMMON_DUMBBELLS.last(), 1e-9)
    }

    @Test fun `weights you logged on dumbbell lifts are found`() {
        val day = LocalDate.of(2026, 1, 5)
        val sets = listOf(
            LiftSet(4, 22.5, 10), LiftSet(4, 7.5, 12), LiftSet(4, 22.5, 9), // dumbbell bench
            LiftSet(1, 135.0, 5), // barbell bench: not a dumbbell
            LiftSet(4, 60.0, 0), LiftSet(4, 55.0, 8, done = false), // no reps, not ticked
            LiftSet(4, 2.5, 15, SetKind.WARMUP), // warm-up
        )
        assertEquals(listOf(7.5, 22.5), CoachSetup.loggedDumbbells(listOf(CoachWorkout(1, day, null, sets))))
    }

    @Test fun `typed weights take a dot or a comma`() {
        assertEquals(7.5, CoachSetup.parseWeight("7.5")!!, 1e-9)
        assertEquals(7.5, CoachSetup.parseWeight(" 7,5 ")!!, 1e-9)
        assertNull(CoachSetup.parseWeight("0"))
        assertNull(CoachSetup.parseWeight("abc"))
    }

    @Test fun `plan weeks start on Monday`() {
        assertEquals(LocalDate.of(2026, 1, 5), CoachSetup.mondayOf(LocalDate.of(2026, 1, 11)))
    }
}
