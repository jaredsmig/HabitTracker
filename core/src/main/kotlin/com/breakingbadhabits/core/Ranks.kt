package com.breakingbadhabits.core

/**
 * The ladder you climb: a chemistry teacher's road to the top, one look at a time. Each rank
 * unlocks at a level and changes how the avatar is drawn.
 *
 * Placed by real time under typical play: about 15 quests a day, most of them done most days
 * (85%, with one bad day in ten). The comment on each is the day it lands on in that history
 * (see LevelPaceTest). Doing everything gets there a little sooner; doing half, much later.
 */
enum class Rank(
    val minLevel: Int,
    val title: String,
    val tagline: String,
) {
    MR_WHITE(1, "Mr. White", "Chemistry teacher. Overqualified, underpaid."),
    DESERT_COOK(3, "Desert Cook", "An RV, a desert, and nowhere near a road."), // a few days
    RISING(5, "Heisenberg Rising", "Shaved head. Goatee. Something has changed."), // about a week
    HEISENBERG(7, "Heisenberg", "The hat goes on."), // about two weeks
    SUPERLAB(11, "The Superlab", "Industrial scale. Hazmat yellow."), // about a month
    EMPIRE(16, "Empire Business", "Not in the habit business. In the empire business."), // about two months
    THE_ONE_WHO_KNOCKS(20, "The One Who Knocks", "Nobody tells you when to quit."), // about three months
    SAY_MY_NAME(27, "Say My Name", "You're goddamn right."), // about five months
    ;

    val next: Rank? get() = entries.getOrNull(ordinal + 1)

    companion object {
        fun forLevel(level: Int): Rank = entries.last { level >= it.minLevel }
    }
}

/**
 * How hot things are. Misses build heat; clean days burn it off. Heat taxes the XP you earn.
 *
 * [xpMultiplier] is the Classic tax. What actually applies depends on the penalty style: ask
 * [PenaltyRules.xpMultiplier] and [PenaltyRules.blurb], which also word the tax.
 */
enum class HeatLevel(val min: Int, val label: String, val xpMultiplier: Double, val blurb: String) {
    COLD(0, "Cold", 1.0, "Nobody's looking."),
    WARM(25, "Warm", 1.0, "Someone noticed a missed day or two."),
    HOT(50, "Hot", 0.85, "The DEA has questions."),
    WANTED(75, "Wanted", 0.6, "Your face is on a board."),
    ;

    companion object {
        fun of(heat: Int): HeatLevel = entries.last { heat >= it.min }
    }
}
