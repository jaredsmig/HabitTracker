package com.breakingbadhabits.app

/**
 * Switches for features that are built but not shown yet. Turning one off only hides it: the
 * code, the database tables and the backup fields all stay, so turning it back on loses nothing.
 */
object Features {
    /**
     * The Lift tab and the "Workout logged in Lift" auto-complete choice. Hidden in the real app
     * until the owner wants it, shown in BBH Lab so it can be tried (Lab never writes back). A
     * quest that already uses that rule still loads and still completes.
     */
    val LIFT_ENABLED: Boolean get() = AppChannel.isLab
}
