package com.breakingbadhabits.app.data.update

import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.core.PreviewBuild
import com.breakingbadhabits.core.PreviewBuilds
import com.breakingbadhabits.core.ReleaseAssets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class UpdateOffer(
    val versionCode: Int,
    val versionName: String,
    val apkAssetUrl: String,
    val releaseUrl: String,
)

/** The production update check, as Settings and the update banner see it. */
data class UpdateStatus(
    val checking: Boolean = false,
    /** When the last check finished (epoch millis), or null before the first. */
    val checkedAt: Long? = null,
    /** The newest production build GitHub reported, whether or not it is newer than this one. */
    val latest: UpdateOffer? = null,
    val error: String? = null,
)

@Singleton
class UpdateRepository @Inject constructor(
    private val github: GithubReleases,
) {
    private val _status = MutableStateFlow(UpdateStatus())

    /** What the last production check found; Settings shows it, the update banner reads it. */
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    /**
     * Look for a newer production build. Cheap enough to run on every app resume: it does nothing
     * if the last answer is under 15 minutes old, unless [force] (the Settings button).
     *
     * `releases/latest` excludes prereleases, so a Lab build can never be offered as an update to
     * the real app.
     */
    suspend fun checkProduction(force: Boolean = false) {
        if (!AppChannel.isProduction) return
        val before = _status.value
        if (before.checking) return
        val now = System.currentTimeMillis()
        if (!force && before.checkedAt != null && now - before.checkedAt < 15 * 60_000) return
        _status.value = before.copy(checking = true, error = null)
        val result = runCatching { fetchLatest() }
        _status.value = UpdateStatus(
            checking = false,
            checkedAt = now,
            // A failed check keeps what an earlier one found rather than hiding a known update.
            latest = result.getOrNull() ?: before.latest,
            error = result.exceptionOrNull()?.let { it.message ?: "Couldn't reach GitHub" },
        )
    }

    private suspend fun fetchLatest(): UpdateOffer {
        val release = github.latest()
        val manifestAsset = release.assets.firstOrNull { it.name == "latest.json" }
            ?: error("The newest release (${release.tagName}) is still uploading")
        val manifest = github.manifest(manifestAsset.url)
        if (manifest.versionCode <= 0) error("The newest release has no version number")
        val apkName = ReleaseAssets.pickApkName(release.assets.map { it.name }, manifest.apkName)
            ?: error("The newest release (${release.tagName}) has no APK yet")
        val apk = release.assets.first { it.name == apkName }
        return UpdateOffer(manifest.versionCode, manifest.versionName.ifBlank { release.tagName }, apk.url,
            manifest.releaseUrl.ifBlank { release.htmlUrl })
    }

    /** Every open PR's build, newest first. Both apps can list them. */
    suspend fun labBuilds(): Result<List<PreviewBuild>> {
        if (!github.enabled) return Result.success(emptyList())
        return runCatching {
            PreviewBuilds.from(
                releases = github.all().map { r ->
                    PreviewBuilds.ReleaseSummary(
                        tag = r.tagName,
                        body = r.body.orEmpty(),
                        webUrl = r.htmlUrl,
                        assets = r.assets.map { PreviewBuilds.Asset(it.name, it.url) },
                    )
                },
                parseMeta = github::parseMeta,
                currentPr = AppChannel.labPr,
            )
        }
    }
}
