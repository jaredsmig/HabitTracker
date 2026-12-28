package com.breakingbadhabits.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToLong

/** Gear besides dumbbells that the coach can plan around. */
enum class Gear(val label: String) {
    BENCH("Bench"),
    BARBELL("Barbell and plates"),
    PULL_UP_BAR("Pull-up bar"),
    CABLES("Gym cables and machines"),
    ;

    companion object {
        fun of(name: String): Gear? = entries.firstOrNull { it.name == name }
    }
}

/**
 * The coach's setup, the only thing about the plan that is stored (in settings and snapshots).
 * The plan itself is worked out again from this and the logged workouts (see [Coach]).
 *
 * [dumbbells] are the weights of the dumbbell pairs owned, per dumbbell, in pounds. [start] is
 * the Monday of the week the coach was first set up: plan weeks count from it. [avoid] holds
 * lifts swapped out because they hurt; the plan never picks them.
 */
data class CoachSetup(
    val dumbbells: List<Double> = emptyList(),
    val gear: Set<Gear> = emptySet(),
    val daysPerWeek: Int = 3,
    val minutes: Int = 45,
    val core: Boolean = true,
    val start: LocalDate,
    val avoid: Set<Long> = emptySet(),
    /**
     * When days a week changed: (the Monday it took effect, the days from then). Past weeks are
     * judged complete against the days they had, so a change doesn't reset the plan. Empty: the
     * same days all along.
     */
    val daysFrom: List<Pair<LocalDate, Int>> = emptyList(),
) {
    init {
        require(daysPerWeek in DAYS) { "days per week must be 2 to 5" }
    }

    /** The days a week in force in the week starting [monday]. */
    fun daysIn(monday: LocalDate): Int =
        daysFrom.sortedBy { it.first }.lastOrNull { !it.first.isAfter(monday) }?.second
            ?: daysFrom.minByOrNull { it.first }?.second ?: daysPerWeek

    /** Change days a week from [today]'s week on; earlier weeks keep what they had. */
    fun withDays(days: Int, today: LocalDate): CoachSetup {
        if (days == daysPerWeek) return this
        val monday = mondayOf(today)
        val before = daysFrom.ifEmpty { listOf(mondayOf(start) to daysPerWeek) }.filter { it.first.isBefore(monday) }
        return copy(daysPerWeek = days, daysFrom = before + (monday to days))
    }

    /**
     * A fresh plan from [today]: week 1 again, swapped-out lifts back, days history gone. Gear,
     * days and length stay. Logged workouts stay too (they set the weights), but coach days
     * done before [today] no longer count toward the plan.
     */
    fun startOver(today: LocalDate): CoachSetup = copy(start = today, avoid = emptySet(), daysFrom = emptyList())

    /** The weights the coach may suggest for [equipment], lightest first. Empty: reps only. */
    fun weightsFor(equipment: Equipment): List<Double> = when (equipment) {
        Equipment.DUMBBELL -> dumbbells.filter { it > 0 }.map(::tidy).distinct().sorted()
        Equipment.BARBELL -> if (Gear.BARBELL in gear) (BAR..400 step 5).map { it.toDouble() } else emptyList()
        // Lighter bars: an EZ bar is about 20 lb, a Smith bar 15 to 25.
        Equipment.EZ_BAR, Equipment.SMITH ->
            if (Gear.BARBELL in gear || Gear.CABLES in gear) (15..300 step 5).map { it.toDouble() } else emptyList()
        Equipment.CABLE, Equipment.MACHINE ->
            if (Gear.CABLES in gear) (10..300 step 5).map { it.toDouble() } else emptyList()
        else -> emptyList()
    }

    /** The next weight up that's owned, or null at the top (or with no weights at all). */
    fun nextUp(equipment: Equipment, weight: Double): Double? =
        weightsFor(equipment).firstOrNull { key(it) > key(weight) }

    /** The next weight down that's owned, or null at the lightest. */
    fun nextDown(equipment: Equipment, weight: Double): Double? =
        weightsFor(equipment).lastOrNull { key(it) < key(weight) }

    /** The heaviest owned weight at or below [weight]; the lightest one if all are heavier. */
    fun atOrBelow(equipment: Equipment, weight: Double): Double? {
        val ws = weightsFor(equipment)
        return ws.lastOrNull { key(it) <= key(weight) } ?: ws.firstOrNull()
    }

    /** One line for settings and snapshots. Unknown parts are ignored when read back. */
    fun encode(): String = listOf(
        "v1",
        "d=" + dumbbells.joinToString(",") { Lifting.formatWeight(it) },
        "g=" + gear.sortedBy { it.ordinal }.joinToString(",") { it.name },
        "n=$daysPerWeek",
        "m=$minutes",
        "c=" + if (core) "1" else "0",
        "s=$start",
        "a=" + avoid.sorted().joinToString(","),
        "h=" + daysFrom.joinToString(",") { (d, n) -> "$d:$n" },
    ).joinToString(";")

    companion object {
        val DAYS = 2..5
        val LENGTHS = listOf(30, 45, 60)
        /** Dumbbell weights offered as chips in setup, per dumbbell: 5 to 50 in 2.5 lb steps. */
        val COMMON_DUMBBELLS: List<Double> = (0..18).map { 5.0 + it * 2.5 }

        /**
         * Every weight logged on a built-in dumbbell lift (checked working sets), lightest first:
         * what setup ticks for you the first time, since you must own them.
         */
        fun loggedDumbbells(workouts: List<CoachWorkout>): List<Double> {
            val dumbbell = ExerciseLibrary.all.filter { it.equipment == Equipment.DUMBBELL }.map { it.id }.toSet()
            return workouts.flatMap { it.sets }
                .filter { it.counts && it.weight > 0 && it.exerciseId in dumbbell }
                .map { tidy(it.weight) }.distinct().sorted()
        }

        /** A typed weight: "7.5" or "7,5". Null unless it's above 0 and under 500. */
        fun parseWeight(text: String): Double? =
            text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 500 }?.let { tidy(it) }
        private const val BAR = 45

        private fun key(w: Double): Long = (w * 100).roundToLong()
        private fun tidy(w: Double): Double = key(w) / 100.0

        /** The Monday of [date]'s week: where plan weeks begin. */
        fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        /** Null for nothing stored or anything that doesn't read as a setup. */
        fun decode(text: String?): CoachSetup? {
            if (text.isNullOrBlank() || !text.startsWith("v1;")) return null
            val parts = text.split(';').drop(1).mapNotNull {
                val i = it.indexOf('=')
                if (i < 0) null else it.substring(0, i) to it.substring(i + 1)
            }.toMap()
            fun list(k: String) = parts[k].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            return runCatching {
                CoachSetup(
                    dumbbells = list("d").map { it.toDouble() },
                    gear = list("g").mapNotNull { Gear.of(it) }.toSet(),
                    daysPerWeek = parts["n"]?.toInt()?.coerceIn(DAYS) ?: 3,
                    minutes = parts["m"]?.toInt() ?: 45,
                    core = parts["c"] != "0",
                    start = LocalDate.parse(parts.getValue("s")),
                    avoid = list("a").map { it.toLong() }.toSet(),
                    daysFrom = list("h").map { e ->
                        val (d, n) = e.split(':')
                        LocalDate.parse(d) to n.toInt().coerceIn(DAYS)
                    },
                )
            }.getOrNull()
        }
    }
}
