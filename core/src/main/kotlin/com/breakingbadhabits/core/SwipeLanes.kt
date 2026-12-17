package com.breakingbadhabits.core

/** What letting go of a swiped quest row does. */
enum class SwipeStage { NONE, DONE, SKIP, SNOOZE, UNDO }

/**
 * The swipe on a quest row, by distance: where each stage starts and how far the row can be
 * pulled. Distances are in one unit (dp on screen; the app converts). Left: Skip, then Snooze
 * further out; with no Skip (N a week), Snooze is the first and only left stage. Right: Done.
 *
 * Every answer is worked out from the [Allowed] passed in, never kept from an earlier call, so
 * a row that couldn't be skipped when it first showed (snoozed, done) and can be now (the next
 * day) swipes the same as it is drawn.
 */
data class SwipeLanes(
    val skipAt: Float = 96f,
    val snoozeAt: Float = 196f,
    val doneAt: Float = 96f,
    val maxLeftSnooze: Float = 240f,
    val maxLeftSkip: Float = 160f,
    val maxRight: Float = 160f,
) {
    /**
     * What the row allows right now. [undoRight]: null when there's nothing to undo, true for an
     * undo by swiping right (un-check), false for one by swiping left (un-skip, un-snooze).
     */
    data class Allowed(
        val check: Boolean,
        val skip: Boolean,
        val snooze: Boolean,
        val undoRight: Boolean? = null,
    )

    /** Where Snooze starts: past Skip when both are offered, else where Skip would. */
    fun snoozeFrom(a: Allowed): Float = if (a.skip) snoozeAt else skipAt

    fun stageAt(x: Float, a: Allowed): SwipeStage = when {
        a.undoRight == true && x >= doneAt -> SwipeStage.UNDO
        a.undoRight == false && x <= -skipAt -> SwipeStage.UNDO
        x >= doneAt && a.check -> SwipeStage.DONE
        x <= -snoozeFrom(a) && a.snooze -> SwipeStage.SNOOZE
        x <= -skipAt && a.skip -> SwipeStage.SKIP
        else -> SwipeStage.NONE
    }

    /** How far left the row can go (a negative offset, or 0 for no left swipe). */
    fun minX(a: Allowed): Float = when {
        a.undoRight == false -> -maxLeftSkip
        !a.skip && !a.snooze -> 0f
        // Snooze needs the wider strip for its label, even when it's the only stage.
        a.snooze -> -maxLeftSnooze
        else -> -maxLeftSkip
    }

    fun maxX(a: Allowed): Float = if (a.check || a.undoRight == true) maxRight else 0f

    /** The last left stage: past it the row drags heavy, so it's clear there's nothing further. */
    fun lastLeft(a: Allowed): Float = if (a.snooze && a.undoRight == null) snoozeFrom(a) else skipAt

    /** The row's next offset after a drag of [dx] from [x]. */
    fun drag(x: Float, dx: Float, a: Allowed): Float {
        val resist = if ((x <= -lastLeft(a) && dx < 0) || (x >= doneAt && dx > 0)) RESIST else 1f
        return (x + dx * resist).coerceIn(minX(a), maxX(a))
    }

    companion object {
        /** How much of a drag moves the row past its last stage. */
        const val RESIST = 0.35f
    }
}
