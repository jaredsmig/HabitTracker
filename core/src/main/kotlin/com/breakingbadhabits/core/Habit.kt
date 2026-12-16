package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * When a habit is due. Mirrors the shapes Finch offers, because that is what the list being
 * migrated uses: every day, certain days of the week, or once and kept until it's done.
 */
sealed interface Schedule {
    fun isDue(date: LocalDate): Boolean

    data object Daily : Schedule {
        override fun isDue(date: LocalDate) = true
    }

    /**
     * Pinned to certain weekdays.
     *
     * Without [slides] it is a deadline (garbage night): not done that day is a miss. With
     * [slides] it can slide until its next day (laundry): left undone it stays on the list at no
     * cost, and is judged once, as one miss, when its next due day comes round.
     */
    data class Weekly(val days: Set<DayOfWeek>, val slides: Boolean = false) : Schedule {
        init {
            require(days.isNotEmpty()) { "A weekly habit needs at least one day" }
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
     * Without a due date it never builds heat — nagging someone for a to-do they haven't reached
     * is not the point. With one ([Habit.dueOn]) it stays off Today until [QuickTask.LEAD_DAYS]
     * before it, and from the due day on, undone, it is a miss that grows by one each day.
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
    /**
     * Only checkable by hand once [link]'s app was opened that day (Duolingo: opening it, not
     * finishing a lesson, which only you know); under [AppGate.MIN_MS] it checks off with a
     * warning. It never completes the quest. Needs an app link; checked when tapped, nothing stored.
     */
    val appGate: Boolean = false,
    /**
     * One-offs only ([Schedule.UntilDone]): the day it must be done by. Null: no due date, never
     * judged. Not done by the end of it is one miss, then one more each later day (pause days
     * aside) until it's done. See [Ledger].
     */
    val dueOn: LocalDate? = null,
    /**
     * Not needed on a workout day (push-ups when you lifted): not owed, no XP, no heat, streak
     * kept. A workout day is a strength or calisthenics session in Health Connect, a finished
     * Lift workout, or [workoutQuestId] checked off. Daily and set-day quests only. See [Ledger].
     */
    val offWorkout: Boolean = false,
    /** With [offWorkout]: the quest whose check-off also counts as a workout. Optional. */
    val workoutQuestId: Long? = null,
) {
    init { require(target >= 1) { "target must be at least 1" } }

    /** The app a tap waits for, or null when there is no gate (or no app link to gate on). */
    val gateApp: String? get() = if (!appGate) null else (LinkSpec.decode(link) as? LinkSpec.App)?.packageName

    /** Whether a tap or swipe may check it off. */
    val checkableByHand: Boolean get() = autoRule == AutoRule.None || autoRule.manual || handToo

    /**
     * A synced quest that only its data can complete right now (a walk the watch didn't record).
     * The quest's sheet offers to check it off by hand anyway, which turns on [handToo].
     */
    val canAllowHand: Boolean get() =
        autoRule != AutoRule.None && !autoRule.manual && !handToo && !typesWeight

    /**
     * The weigh-in quest: checked off by hand only by typing a weight ([TypedWeight]), never by a
     * bare tap, whatever [handToo] says.
     */
    val typesWeight: Boolean get() = autoRule is AutoRule.WeightLogged

    /** This quest with hand checks allowed ([handToo] on), when [canAllowHand]; otherwise unchanged. */
    fun allowingHand(): Habit = if (canAllowHand) copy(handToo = true) else this
}

/**
 * The "open the app first" gate on a hand check ([Habit.appGate]). Not opening the app at all
 * that day blocks the check; opening it for less than [MIN_MS] still checks off, with a warning
 * (a lesson can take 35 seconds, and the owner shouldn't have to sit and wait).
 */
object AppGate {
    /** Under this, a check gets a heads-up: one minute. */
    const val MIN_MS = 60_000L

    enum class Verdict(val allowed: Boolean) {
        /** Opened for a minute or more, or no usage data to judge by. */
        OK(true),
        /** Opened, but briefly: checks off with a warning. */
        SHORT(true),
        /** Not opened at all that day: no check. */
        NOT_OPENED(false),
    }

    /** What [foregroundMs] in the app that day allows. Null (no usage access) never blocks. */
    fun check(foregroundMs: Long?): Verdict = when {
        foregroundMs == null -> Verdict.OK
        foregroundMs <= 0 -> Verdict.NOT_OPENED
        foregroundMs < MIN_MS -> Verdict.SHORT
        else -> Verdict.OK
    }
}
