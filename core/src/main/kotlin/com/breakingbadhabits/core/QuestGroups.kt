package com.breakingbadhabits.core

/** The groups of the All quests list, in the order shown. Archived quests always go last. */
enum class QuestGroupKind(val title: String) {
    DAILY("Daily"),
    SET_DAYS("Certain days"),
    PER_WEEK("N a week"),
    PER_MONTH("N a month"),
    UNTIL_DONE("Until done"),
    ARCHIVED("Archived"),
}

data class QuestGroup(val kind: QuestGroupKind, val habits: List<Habit>)

/** Every quest, grouped by its schedule for the All quests list. Display only. */
object QuestGroups {
    /** The group [habit] belongs in. Set days covering the whole week count as daily. */
    fun kindOf(habit: Habit): QuestGroupKind = when {
        habit.archived -> QuestGroupKind.ARCHIVED
        else -> when (val s = habit.schedule) {
            Schedule.Daily -> QuestGroupKind.DAILY
            is Schedule.Weekly -> if (s.days.size == 7) QuestGroupKind.DAILY else QuestGroupKind.SET_DAYS
            is Schedule.TimesPerWeek -> QuestGroupKind.PER_WEEK
            is Schedule.TimesPerMonth -> QuestGroupKind.PER_MONTH
            Schedule.UntilDone -> QuestGroupKind.UNTIL_DONE
        }
    }

    /** Non-empty groups in [QuestGroupKind] order, each in your own quest order. */
    fun of(habits: List<Habit>): List<QuestGroup> {
        val byKind = habits.sortedWith(compareBy({ it.sortOrder }, { it.id })).groupBy(::kindOf)
        return QuestGroupKind.entries.mapNotNull { kind -> byKind[kind]?.let { QuestGroup(kind, it) } }
    }

    /**
     * The short schedule line under a quest's name ([HabitCodec.describe]). Set days say whether
     * they can slide or must be done that day.
     */
    fun scheduleLine(habit: Habit): String {
        val base = HabitCodec.describe(habit.schedule)
        val s = habit.schedule
        return if (s is Schedule.Weekly && s.days.size < 7 && !s.slides) "$base · must be done that day" else base
    }
}
