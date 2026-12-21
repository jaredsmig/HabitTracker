package com.breakingbadhabits.app

/**
 * Switches for features that are built but not shown yet. Turning one off only hides it: the
 * code, the database tables and the backup fields all stay, so turning it back on loses nothing.
 */
object Features {
    /**
     * The Lift tab and the "Workout logged in Lift" auto-complete choice. On in the real app and
     * in BBH Lab since the owner turned it on. Set it to false to hide it again: a quest that
     * already uses that rule still loads and still completes.
     */
    val LIFT_ENABLED: Boolean get() = true
}
