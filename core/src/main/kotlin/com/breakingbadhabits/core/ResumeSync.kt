package com.breakingbadhabits.core

/**
 * When to look at Health Connect after coming back to the app.
 *
 * Coming back is the moment an entry just made in another app (a vitamin in Cronometer) is
 * expected to count, but that app may hand it to Health Connect a little later. So one look isn't
 * enough: the app looks on the way in, then a few more times while it stays open and something
 * could still fill in.
 */
object ResumeSync {
    /** Opening the app calls for a look twice within a moment; the second one is dropped. */
    const val REPEAT_GUARD_MS = 5_000L

    /**
     * Waits between the looks after the first, in milliseconds: 5, 15, 30, 60 and 120 seconds
     * after coming back.
     */
    val FOLLOW_UP_WAITS_MS: List<Long> = listOf(5_000L, 10_000L, 15_000L, 30_000L, 60_000L)

    /** Whether to look now, given when the last look started (0 when there was none). */
    fun lookNow(now: Long, lastStarted: Long): Boolean = now - lastStarted !in 0 until REPEAT_GUARD_MS

    /**
     * Whether another look could still change something today: a quest that Health Connect
     * completes (or, like the food diary, unlocks) is still open.
     */
    fun worthAnotherLook(rows: List<HabitDay>): Boolean =
        rows.any { it.habit.autoRule.source in FROM_HEALTH_CONNECT && EndOfDayWrap.isOpen(it) }

    private val FROM_HEALTH_CONNECT = setOf(AutoSource.HEALTH, AutoSource.NUTRITION)
}
