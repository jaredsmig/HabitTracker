package com.breakingbadhabits.core

/**
 * The ladder you climb: a chemistry teacher's road to the top, one look at a time. Each rank
 * unlocks at a level and changes how the avatar is drawn.
 *
 * Placed by real time under strong play: about 90% of every day done, as The Cook (the curve is
 * the same in every tier; a harder tier loses more on weak days). The comment on each is the day
 * it lands on in that made-up history (see LevelPaceTest). Doing everything gets there sooner;
 * doing three quarters, much later.
 */
enum class Rank(
    val minLevel: Int,
    val title: String,
    val tagline: String,
) {
    MR_WHITE(1, "Mr. White", "Chemistry teacher. Overqualified, underpaid."),
    DESERT_COOK(2, "Desert Cook", "An RV, a desert, and nowhere near a road."), // a few days
    RISING(3, "Heisenberg Rising", "Shaved head. Goatee. Something has changed."), // about a week
    HEISENBERG(5, "Heisenberg", "The hat goes on."), // about three weeks
    SUPERLAB(8, "The Superlab", "Industrial scale. Hazmat yellow."), // about six weeks
    EMPIRE(11, "Empire Business", "Not in the habit business. In the empire business."), // about three months
    THE_ONE_WHO_KNOCKS(15, "The One Who Knocks", "Nobody tells you when to quit."), // about five and a half months
    SAY_MY_NAME(22, "Say My Name", "You're goddamn right."), // about a year
    ;

    val next: Rank? get() = entries.getOrNull(ordinal + 1)

    companion object {
        fun forLevel(level: Int): Rank = entries.last { level >= it.minLevel }
    }
}

/**
 * How hot things are. Misses build heat; clean days burn it off. Heat taxes the XP you earn.
 *
 * [xpMultiplier] is only a default. What actually applies depends on the difficulty: ask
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
