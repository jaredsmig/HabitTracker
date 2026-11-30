package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DiaryRenameTest {
    private val day = LocalDate.of(2026, 11, 23)
    private fun quest(name: String, rule: AutoRule = AutoRule.FoodDiaryComplete) =
        Habit(7, name, "🥗", Schedule.Daily, autoRule = rule, createdOn = day, link = "app:example", sortOrder = 4)

    @Test fun `old meal names are recognised whatever the case`() {
        listOf("Track meal", "track meals", "TRACK ALL MEALS", " Log meals ", "Track food", "log food.").forEach {
            assertTrue(it, DiaryRename.looksOld(it))
        }
    }

    @Test fun `other names are left alone`() {
        listOf("Food diary complete", "Meal prep", "Track meals with Sam", "Cook dinner", "").forEach {
            assertFalse(it, DiaryRename.looksOld(it))
        }
    }

    @Test fun `only a Food diary complete quest is renamed`() {
        assertTrue(DiaryRename.needsRename(quest("Track all meals")))
        assertFalse(DiaryRename.needsRename(quest("Track all meals", AutoRule.None)))
        assertFalse(DiaryRename.needsRename(quest("Food diary complete")))
    }

    @Test fun `renaming changes the name and nothing else`() {
        val before = quest("Log meals")
        val after = DiaryRename.renamed(before)
        assertEquals("Food diary complete", after.name)
        assertEquals(before.copy(name = after.name), after)
        assertEquals("🥗", after.emoji)
    }
}
