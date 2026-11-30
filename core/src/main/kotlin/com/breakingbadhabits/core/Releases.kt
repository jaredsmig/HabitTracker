package com.breakingbadhabits.core

/** Whether the production update banner should show. Ported from InfinityBottle. */
enum class UpdateAvailability { UP_TO_DATE, AVAILABLE, DISMISSED }

object UpdateCheck {
    const val NOTHING_DISMISSED = 0

    fun evaluate(
        installedVersionCode: Int,
        latestVersionCode: Int?,
        dismissedVersionCode: Int = NOTHING_DISMISSED,
    ): UpdateAvailability {
        if (latestVersionCode == null) return UpdateAvailability.UP_TO_DATE
        if (latestVersionCode <= installedVersionCode) return UpdateAvailability.UP_TO_DATE
        if (latestVersionCode <= dismissedVersionCode) return UpdateAvailability.DISMISSED
        return UpdateAvailability.AVAILABLE
    }
}

object ReleaseAssets {
    /** The manifest's named APK if present, else the only APK; refuses to guess among several. */
    fun pickApkName(assetNames: List<String>, preferred: String = ""): String? {
        if (preferred.isNotBlank() && preferred in assetNames) return preferred
        return assetNames.filter { it.endsWith(".apk", ignoreCase = true) }.singleOrNull()
    }
}

/**
 * The feature builds you can try in BBH Lab — one per open PR.
 *
 * CI writes each build's details into its release body as JSON between markers, so listing every
 * open PR's build is one API call. JSON decoding lives in the app; this decides what the list is.
 */
object PreviewBuilds {
    const val TAG_PREFIX = "preview-pr-"
    private const val META_OPEN = "<!-- preview-meta "
    private const val META_CLOSE = " -->"

    data class Meta(
        val pr: Int = 0,
        val title: String = "",
        val branch: String = "",
        val commit: String = "",
        val versionName: String = "",
        val speed: String = "",
        val builtAt: String = "",
    )

    data class ReleaseSummary(
        val tag: String,
        val body: String = "",
        val webUrl: String = "",
        val assets: List<Asset> = emptyList(),
    )

    data class Asset(val name: String, val url: String)

    fun prNumberOf(tag: String): Int? {
        if (!tag.startsWith(TAG_PREFIX)) return null
        val rest = tag.removePrefix(TAG_PREFIX)
        if (rest.isEmpty() || !rest.all { it.isDigit() }) return null
        return rest.toIntOrNull()
    }

    /** The raw JSON CI left in a release body, or null. */
    fun metaJsonIn(body: String): String? {
        val start = body.indexOf(META_OPEN)
        if (start < 0) return null
        val from = start + META_OPEN.length
        val end = body.indexOf(META_CLOSE, from)
        if (end < 0) return null
        return body.substring(from, end)
    }

    /**
     * Releases → installable builds, most recently built first. Releases that aren't previews,
     * or whose APK is missing (a half-published build), are dropped.
     */
    fun from(
        releases: List<ReleaseSummary>,
        parseMeta: (String) -> Meta?,
        currentPr: Int? = null,
    ): List<PreviewBuild> = releases.mapNotNull { release ->
        val pr = prNumberOf(release.tag) ?: return@mapNotNull null
        val apk = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: return@mapNotNull null
        val meta = metaJsonIn(release.body)?.let { runCatching { parseMeta(it) }.getOrNull() }
        PreviewBuild(
            pr = pr,
            title = meta?.title.orEmpty().trim(),
            branch = meta?.branch.orEmpty(),
            versionName = meta?.versionName.orEmpty(),
            commit = meta?.commit.orEmpty(),
            speed = meta?.speed.orEmpty(),
            builtAt = meta?.builtAt.orEmpty(),
            apkAssetUrl = apk.url,
            releaseUrl = release.webUrl,
            isCurrent = currentPr != null && currentPr == pr,
        )
    }.sortedWith(
        compareByDescending<PreviewBuild> { it.builtAt.isNotEmpty() }
            .thenByDescending { it.builtAt }
            .thenByDescending { it.pr }
    )

    /** Builds made after [lastSeenBuiltAt] — the "new to test" badge. ISO-8601 sorts as text. */
    fun unseen(builds: List<PreviewBuild>, lastSeenBuiltAt: String): List<PreviewBuild> =
        builds.filter { it.builtAt.isNotEmpty() && it.builtAt > lastSeenBuiltAt }

    /** The PR a Lab build's versionName names ("1.0.41-pr12-fast" → 12), or null. */
    fun prInVersionName(versionName: String?): Int? =
        versionName?.let { Regex("""-pr(\d+)""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
}

data class PreviewBuild(
    val pr: Int,
    val title: String,
    val branch: String,
    val versionName: String,
    val commit: String,
    val speed: String,
    val builtAt: String,
    val apkAssetUrl: String,
    val releaseUrl: String,
    val isCurrent: Boolean,
) {
    /** The feature's name: the PR title, or "PR #12" when CI left none. */
    val label: String get() = title.ifEmpty { "PR #$pr" }
}
