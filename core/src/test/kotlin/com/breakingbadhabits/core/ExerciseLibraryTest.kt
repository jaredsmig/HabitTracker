package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseLibraryTest {
    private val all = ExerciseLibrary.all

    @Test fun `about eighty lifts with unique ids and names`() {
        assertTrue(all.size in 75..100)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(all.size, all.map { it.name.lowercase() }.toSet().size)
        assertTrue(all.all { ExerciseLibrary.isBuiltIn(it.id) })
        assertFalse(ExerciseLibrary.isBuiltIn(ExerciseLibrary.CUSTOM_BASE))
    }

    @Test fun `ids never move`() {
        // Logged sets point at these ids. Changing one would rename every past set.
        assertEquals("Bench Press (Barbell)", all.first { it.id == 1L }.name)
        assertEquals("Deadlift (Barbell)", all.first { it.id == 13L }.name)
        assertEquals("Squat (Barbell)", all.first { it.id == 55L }.name)
    }

    @Test fun `every muscle group has something`() {
        MuscleGroup.entries.forEach { m -> assertTrue(m.label, all.any { it.muscle == m }) }
    }

    @Test fun `search matches every word in any order, within a muscle group`() {
        fun find(q: String, m: MuscleGroup? = null) =
            ExerciseLibrary.search(all, q, m) { Triple(it.name, it.muscle, it.equipment) }.map { it.name }
        assertTrue("Bench Press (Dumbbell)" in find("dumbbell bench"))
        assertTrue(find("BENCH").size >= 4)
        assertEquals(emptyList<String>(), find("bench", MuscleGroup.QUADS))
        assertTrue(find("", MuscleGroup.CALVES).all { it.contains("Calf") })
        assertTrue("Lat Pulldown (Cable)" in find("back cable"))
    }
}
