package com.breakingbadhabits.core

/**
 * The old meal quest ("Track meals", "Log food"…) became Food diary complete, a check for the whole
 * day rather than per meal, but kept its old name. The app renames it once (see the app's
 * HabitRepository); this decides which names count as the old one.
 */
object DiaryRename {
    const val NEW_NAME = "Food diary complete"

    /** Old names, compared without case, spaces at the ends or a trailing full stop. */
    private val OLD_NAMES = setOf(
        "track meal", "track meals", "track all meals", "track my meals", "track every meal",
        "log meal", "log meals", "log all meals", "log my meals",
        "track food", "log food", "track my food", "log my food",
        "meal tracking", "food tracking", "track calories", "log calories",
    )

    fun looksOld(name: String): Boolean =
        name.trim().trimEnd('.', '!').trim().lowercase() in OLD_NAMES

    /** Whether [habit] is a Food diary complete quest still wearing an old meal name. */
    fun needsRename(habit: Habit): Boolean = habit.autoRule == AutoRule.FoodDiaryComplete && looksOld(habit.name)

    /** Only the name changes: emoji, schedule, link and everything else stay as they are. */
    fun renamed(habit: Habit): Habit = habit.copy(name = NEW_NAME)
}
