package com.breakingbadhabits.app

/**
 * Which app this is. One codebase builds two apps that live side by side on the phone:
 *
 *  - **Breaking Bad Habits** (production): your real progress, the update banner, and the Lab
 *    screen where you pick a feature build to try.
 *  - **BBH Lab** (every PR's build): a hazard banner across the top, your real progress loaded
 *    into memory at launch, and nothing ever written back. See docs/RELEASE_PROCESS.md.
 */
object AppChannel {
    val isLab: Boolean get() = BuildConfig.UPDATE_CHANNEL == "lab"
    val isProduction: Boolean get() = BuildConfig.UPDATE_CHANNEL == "production"

    /** The PR this Lab build came from, or null. */
    val labPr: Int? get() = BuildConfig.PREVIEW_PR.toIntOrNull()

    /** The branch this Lab build was made from, or blank. */
    val labBranch: String get() = BuildConfig.PREVIEW_BRANCH

    /** The feature's name, as the PR titled it. */
    val labTitle: String
        get() = BuildConfig.PREVIEW_TITLE.ifBlank { labPr?.let { "PR #$it" } ?: "Local test build" }
}
