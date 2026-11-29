package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

/**
 * The goal list carried over from Finch, so day one isn't an empty screen. Everything here is
 * editable in the app; this only runs on first launch.
 */
object StarterHabits {
    private fun weekly(vararg days: DayOfWeek) = Schedule.Weekly(days.toSet())

    fun list(createdOn: LocalDate): List<Habit> = listOf(
        Triple("Wash my face", "🧼", Schedule.Daily) to Extra(stat = Stat.DISCIPLINE),
        Triple("Brush teeth", "🪥", Schedule.Daily) to Extra(stat = Stat.DISCIPLINE, target = 2),
        Triple("Read a chapter", "📚", Schedule.Daily) to Extra(stat = Stat.CHEMISTRY),
        Triple("Duolingo", "🦉", Schedule.Daily) to
            Extra(stat = Stat.CHEMISTRY, link = "https://www.duolingo.com/learn"),
        Triple("Piano practice", "🎹", Schedule.Daily) to Extra(stat = Stat.CHEMISTRY),
        Triple("Complete 22 pushups", "💪", Schedule.Daily) to Extra(stat = Stat.MUSCLE),
        Triple("Do 22 situps", "🦵", Schedule.Daily) to Extra(stat = Stat.MUSCLE),
        Triple("Walk around a park in my neighborhood", "🏞️", Schedule.Daily) to
            Extra(stat = Stat.STAMINA, auto = AutoRule.Exercise(setOf(ExerciseKind.WALKING))),
        Triple("Weigh myself", "⚖️", Schedule.Daily) to
            Extra(stat = Stat.DISCIPLINE, auto = AutoRule.WeightLogged),
        Triple("Track meal", "😋", Schedule.Daily) to
            Extra(stat = Stat.DISCIPLINE, target = 3, auto = AutoRule.MealsLogged,
                link = "https://cronometer.com"),
        Triple("YNAB categorization", "💰", Schedule.Daily) to
            Extra(stat = Stat.DISCIPLINE, link = "https://app.ynab.com"),
        Triple("Darebee - 1", "🏋️", weekly(SUNDAY)) to Extra(stat = Stat.MUSCLE,
            link = "https://darebee.com"),
        Triple("Darebee - 2", "🏋️", weekly(TUESDAY)) to Extra(stat = Stat.MUSCLE,
            link = "https://darebee.com"),
        Triple("Darebee - 3", "🏋️", weekly(THURSDAY)) to Extra(stat = Stat.MUSCLE,
            link = "https://darebee.com"),
        Triple("Yoga - 1", "🧘", weekly(MONDAY)) to
            Extra(stat = Stat.STAMINA, auto = AutoRule.Exercise(setOf(ExerciseKind.YOGA))),
        Triple("Yoga - 2", "🧘", weekly(WEDNESDAY)) to
            Extra(stat = Stat.STAMINA, auto = AutoRule.Exercise(setOf(ExerciseKind.YOGA))),
        Triple("Yoga - 3", "🧘", weekly(FRIDAY)) to
            Extra(stat = Stat.STAMINA, auto = AutoRule.Exercise(setOf(ExerciseKind.YOGA))),
        Triple("Pilates", "🤸", weekly(MONDAY)) to
            Extra(stat = Stat.STAMINA, auto = AutoRule.Exercise(setOf(ExerciseKind.PILATES))),
        Triple("ASL", "🤟", weekly(THURSDAY)) to Extra(stat = Stat.CHEMISTRY),
        Triple("Waffle!", "🧇", weekly(WEDNESDAY)) to Extra(stat = Stat.DISCIPLINE),
        Triple("Pick 2", "⛏️", weekly(THURSDAY, SUNDAY)) to Extra(stat = Stat.DISCIPLINE),
        Triple("Fantasy football lineup", "🏈", weekly(THURSDAY, SUNDAY)) to
            Extra(stat = Stat.DISCIPLINE),
    ).mapIndexed { i, (basics, extra) ->
        val (name, emoji, schedule) = basics
        Habit(
            id = 0, name = name, emoji = emoji, schedule = schedule, target = extra.target,
            stat = extra.stat, autoRule = extra.auto, createdOn = createdOn, sortOrder = i,
            link = extra.link,
        )
    }

    private data class Extra(
        val stat: Stat,
        val target: Int = 1,
        val auto: AutoRule = AutoRule.None,
        val link: String? = null,
    )
}
