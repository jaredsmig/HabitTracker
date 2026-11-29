package com.breakingbadhabits.app.data.update

import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.core.PreviewBuild
import com.breakingbadhabits.core.PreviewBuilds
import com.breakingbadhabits.core.ReleaseAssets
import javax.inject.Inject
import javax.inject.Singleton

data class UpdateOffer(
    val versionCode: Int,
    val versionName: String,
    val apkAssetUrl: String,
    val releaseUrl: String,
)

@Singleton
class UpdateRepository @Inject constructor(
    private val github: GithubReleases,
) {
    /**
     * The newest production build, or null for any reason at all — no token, no network, a
     * release still uploading. `releases/latest` excludes prereleases, so a Lab build can never be
     * offered as an update to the real app.
     */
    suspend fun latestProduction(): UpdateOffer? {
        if (!AppChannel.isProduction || !github.enabled) return null
        return runCatching {
            val release = github.latest()
            val manifestAsset = release.assets.firstOrNull { it.name == "latest.json" } ?: return null
            val manifest = github.manifest(manifestAsset.url)
            if (manifest.versionCode <= 0) return null
            val apkName = ReleaseAssets.pickApkName(release.assets.map { it.name }, manifest.apkName) ?: return null
            val apk = release.assets.first { it.name == apkName }
            UpdateOffer(manifest.versionCode, manifest.versionName.ifBlank { release.tagName }, apk.url,
                manifest.releaseUrl.ifBlank { release.htmlUrl })
        }.getOrNull()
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
