package com.breakingbadhabits.core

import java.time.LocalDate

/**
 * The time of day a quest is usually checked off, from the times its hand check-ins were made.
 * Only used to order Today's list and to say "usually around 7:40am": it never touches XP,
 * heat or streaks.
 *
 * Times are minutes after local midnight (0..1439). The day is read as running from 4am to 4am,
 * so a check at 12:30am counts as late the night before, not as the earliest thing of the day.
 */
object UsualTime {
    /** How far back check-ins count, in days, today included. */
    const val WINDOW_DAYS = 30

    /** Fewer check-ins than this and there is no usual time yet. */
    const val MIN_SAMPLES = 3

    /** Times before this (4am) belong to the night before. */
    const val DAY_STARTS_AT = 4 * 60

    private const val DAY = 24 * 60

    /** Where [minute] falls in a 4am-to-4am day: 12:30am sorts after 11pm. */
    fun sortKey(minute: Int): Int = if (minute < DAY_STARTS_AT) minute + DAY else minute

    /**
     * The median of [times] (minutes after midnight), or null with fewer than [MIN_SAMPLES].
     * Two middle values are averaged, rounded down.
     */
    fun of(times: List<Int>): Int? {
        val valid = times.filter { it in 0 until DAY }
        if (valid.size < MIN_SAMPLES) return null
        val keys = valid.map(::sortKey).sorted()
        val mid = keys.size / 2
        val median = if (keys.size % 2 == 1) keys[mid] else (keys[mid - 1] + keys[mid]) / 2
        return median % DAY
    }

    /** The usual time from dated check-in times, counting only the last [WINDOW_DAYS] up to [today]. */
    fun recent(samples: List<Pair<LocalDate, Int>>, today: LocalDate): Int? {
        val from = today.minusDays(WINDOW_DAYS - 1L)
        return of(samples.filter { (date, _) -> !date.isBefore(from) && !date.isAfter(today) }.map { it.second })
    }

    /**
     * Today's default order for open quests: hand quests with a usual time first, earliest
     * first; then hand quests with none yet; then automatic quests (by usual time when known).
     * Ties and unknowns keep the order [items] came in (the owner's own order).
     */
    fun <T> order(items: List<T>, usual: (T) -> Int?, automatic: (T) -> Boolean): List<T> {
        fun byTime(list: List<T>): List<T> {
            val (known, unknown) = list.partition { usual(it) != null }
            return known.sortedBy { sortKey(usual(it)!!) } + unknown
        }
        val (auto, hand) = items.partition(automatic)
        return byTime(hand) + byTime(auto)
    }

    /** "7:40am", "12:05pm", "12:30am". */
    fun format(minute: Int): String {
        val m = ((minute % DAY) + DAY) % DAY
        val h = m / 60
        val hour12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d%s".format(hour12, m % 60, if (h < 12) "am" else "pm")
    }
}
