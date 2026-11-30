package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * When a habit is due. Mirrors the shapes Finch offers, because that is what the list being
 * migrated uses: every day, certain days of the week, or once and kept until it's done.
 */
sealed interface Schedule {
    fun isDue(date: LocalDate): Boolean

    companion object {
        /**
         * The most grace a set-day quest can have. Its next due day always comes within six days
         * and closes the make-up, so this means "until its next day comes round".
         */
        const val UNTIL_NEXT_TIME = 6
    }

    data object Daily : Schedule {
        override fun isDue(date: LocalDate) = true
    }

    /**
     * Pinned to certain weekdays. With [graceDays] > 0, a missed day can still be made up for
     * that many days afterwards (for the usual XP) before it counts as a miss.
     */
    data class Weekly(val days: Set<DayOfWeek>, val graceDays: Int = 0) : Schedule {
        init {
            require(days.isNotEmpty()) { "A weekly habit needs at least one day" }
            require(graceDays in 0..6) { "graceDays must be 0..6" }
        }
        override fun isDue(date: LocalDate) = date.dayOfWeek in days
    }

    /**
     * Any [times] days a week (Monday–Sunday). Shows up every day until the week's quota is met;
     * only a week that ends short counts as missed.
     */
    /**
     * Any [times] days a calendar month. Like [TimesPerWeek], it shows up every day until the
     * month's quota is met, and only a month that ends short counts as missed. Built for things
     * like "reconcile accounts once a month".
     */
    data class TimesPerMonth(val times: Int) : Schedule {
        init { require(times in 1..31) { "times must be 1..31" } }
        override fun isDue(date: LocalDate) = true
    }

    data class TimesPerWeek(val times: Int) : Schedule {
        init { require(times in 1..7) { "times must be 1..7" } }
        override fun isDue(date: LocalDate) = true
    }

    /**
     * A one-off: due every day from creation until it is completed once, then never again.
     * It never builds heat — nagging someone for a to-do they haven't reached is not the point.
     */
    data object UntilDone : Schedule {
        override fun isDue(date: LocalDate) = true
    }
}

/**
 * The attribute a habit used to "train". No longer shown anywhere (the owner dropped the
 * feature); kept only so stored quests, backups and Lab snapshots still load.
 */
enum class Stat(val label: String, val symbol: String, val number: Int) {
    CHEMISTRY("Chemistry", "Cm", 96),
    MUSCLE("Muscle", "Mu", 12),
    STAMINA("Stamina", "St", 38),
    DISCIPLINE("Discipline", "Di", 66),
}

data class Habit(
    val id: Long,
    val name: String,
    val emoji: String,
    val schedule: Schedule,
    /** How many times a day counts as done: "Brush teeth" is 2, "Track meal" is 3. */
    val target: Int = 1,
    val stat: Stat = Stat.DISCIPLINE,
    val autoRule: AutoRule = AutoRule.None,
    /** Not due — and so can't build heat — before the day it was created. */
    val createdOn: LocalDate,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    /**
     * Optional place to go to do the habit: a web URL, `app:<package>[|fallback URL]` to launch an
     * installed app, or `yt:<channel>[|length]` to pick a random video (see [LinkSpec]). Tapping the
     * open button follows it.
     */
    val link: String? = null,
    /**
     * An automatic quest that may also be checked off by hand, for days the data doesn't show it
     * (a yoga video Health Connect never hears about). Off by default: a synced quest is done
     * when its data says so.
     */
    val handToo: Boolean = false,
) {
    init { require(target >= 1) { "target must be at least 1" } }

    /** Whether a tap or swipe may check it off. */
    val checkableByHand: Boolean get() = autoRule == AutoRule.None || autoRule.manual || handToo
}
