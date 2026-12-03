package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HandTooTest {
    private val yoga = AutoRule.Exercise(setOf(ExerciseKind.YOGA))

    @Test fun `the by-hand switch round-trips with the rule`() {
        val code = HabitCodec.encodeAuto(yoga, handToo = true)
        assertEquals(yoga, HabitCodec.decodeAutoRule(code))
        assertTrue(HabitCodec.decodeHandToo(code))
    }

    @Test fun `old stored rules read as sync-only`() {
        assertEquals(AutoRule.BudgetClean(), HabitCodec.decodeAutoRule("ynabclean"))
        assertFalse(HabitCodec.decodeHandToo("ynabclean"))
    }

    @Test fun `a manual quest never stores the switch`() {
        assertEquals("none", HabitCodec.encodeAuto(AutoRule.None, handToo = true))
    }

    @Test fun `who can be checked by hand`() {
        val day = LocalDate.of(2026, 1, 5)
        fun habit(rule: AutoRule, hand: Boolean) = Habit(1, "x", "x", Schedule.Daily, autoRule = rule, createdOn = day, handToo = hand)
        assertTrue(habit(AutoRule.None, false).checkableByHand)
        assertFalse(habit(AutoRule.BudgetClean(), false).checkableByHand)
        assertTrue(habit(yoga, true).checkableByHand)
    }

    @Test fun `starter workouts allow a tap, synced chores do not`() {
        val starters = StarterHabits.list(LocalDate.of(2026, 1, 5))
        assertTrue(starters.filter { it.autoRule is AutoRule.Exercise }.all { it.handToo })
        assertTrue(starters.filter { it.autoRule is AutoRule.BudgetClean }.none { it.handToo })
        // The food diary is a hand check by nature, without the switch.
        val diary = starters.single { it.autoRule == AutoRule.FoodDiaryComplete }
        assertFalse(diary.handToo)
        assertTrue(diary.checkableByHand)
    }
}
