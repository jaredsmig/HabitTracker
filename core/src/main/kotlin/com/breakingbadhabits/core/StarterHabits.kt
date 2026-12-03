package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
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
            Extra(stat = Stat.CHEMISTRY, link = "app:com.duolingo|https://www.duolingo.com/learn"),
        Triple("Piano practice", "🎹", Schedule.Daily) to
            Extra(stat = Stat.CHEMISTRY, link = KnownLinks.PIANOTE),
        Triple("Complete 22 pushups", "💪", Schedule.Daily) to Extra(stat = Stat.MUSCLE),
        Triple("Do 22 situps", "🦵", Schedule.Daily) to Extra(stat = Stat.MUSCLE),
        Triple("Walk around a park in my neighborhood", "🏞️", Schedule.Daily) to
            Extra(stat = Stat.STAMINA, auto = AutoRule.Exercise(setOf(ExerciseKind.WALKING))),
        Triple("Weigh myself", "⚖️", Schedule.Daily) to
            Extra(stat = Stat.DISCIPLINE, auto = AutoRule.WeightLogged),
        Triple("Food diary complete", "📔", Schedule.Daily) to
            Extra(stat = Stat.DISCIPLINE, auto = AutoRule.FoodDiaryComplete,
                link = "app:com.cronometer.android.gold|https://cronometer.com"),
        Triple("Categorize & cover overspending", "💰", Schedule.Daily) to
            Extra(stat = Stat.DISCIPLINE, auto = AutoRule.BudgetClean(AutoRule.BudgetClean.ALWAYS),
                link = "app:com.youneedabudget.evergreen.app|https://app.ynab.com"),
        Triple("Reconcile accounts", "🧾", Schedule.TimesPerWeek(1)) to
            Extra(stat = Stat.DISCIPLINE, auto = AutoRule.BudgetReconciled(),
                link = "app:com.youneedabudget.evergreen.app|https://app.ynab.com"),
        Triple("Darebee", "🏋️", Schedule.TimesPerWeek(3)) to Extra(stat = Stat.MUSCLE,
            link = "https://darebee.com"),
        Triple("Yoga", "🧘", Schedule.TimesPerWeek(3)) to
            Extra(stat = Stat.STAMINA, auto = AutoRule.Exercise(setOf(ExerciseKind.YOGA)),
                link = KnownLinks.YOGA_WITH_ADRIENE),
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
            // A workout is sometimes done without a tracker (a video at home): let a tap count too.
            handToo = extra.auto is AutoRule.Exercise,
        )
    }

    private data class Extra(
        val stat: Stat,
        val target: Int = 1,
        val auto: AutoRule = AutoRule.None,
        val link: String? = null,
    )
}
