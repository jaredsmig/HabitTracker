package com.breakingbadhabits.app.data.update

import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.core.PreviewBuilds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/** Adds the optional token, if this build has one. */
fun Request.Builder.withToken(): Request.Builder = apply {
    if (BuildConfig.UPDATE_TOKEN.isNotBlank()) header("Authorization", "Bearer ${BuildConfig.UPDATE_TOKEN}")
}

@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String? = null,
    val prerelease: Boolean = false,
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
data class GithubAsset(val name: String = "", val url: String = "")

/** latest.json, written by CI next to each production APK. */
@Serializable
data class ReleaseManifest(
    val versionCode: Int = 0,
    val versionName: String = "",
    val apkName: String = "",
    val releaseUrl: String = "",
)

@Serializable
data class PreviewMetaDto(
    val pr: Int = 0,
    val title: String = "",
    val branch: String = "",
    val commit: String = "",
    val versionName: String = "",
    val speed: String = "",
    val builtAt: String = "",
)

/**
 * The few GitHub calls the app makes, all reads of this public repo's releases. No token is
 * needed; one baked in at build time (optional) only raises the API rate limit.
 * See docs/IN_APP_UPDATES.md.
 */
@Singleton
class GithubReleases @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
) {
    /** Local builds (channel "none") don't talk to GitHub at all. */
    val enabled: Boolean get() = BuildConfig.UPDATE_CHANNEL != "none"

    private val api = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}"

    private suspend fun get(url: String, accept: String = "application/vnd.github+json"): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url)
                .header("Accept", accept)
                .header("X-GitHub-Api-Version", "2022-11-28")
                .apply { withToken() }
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    // Without a token GitHub allows 60 calls an hour per network; say so plainly.
                    val limited = response.code == 429 ||
                        (response.code == 403 && response.header("X-RateLimit-Remaining") == "0")
                    error(if (limited) "GitHub's hourly limit is used up on this network; it will retry later"
                        else "GitHub said ${response.code}")
                }
                response.body?.string() ?: error("Empty response")
            }
        }

    suspend fun latest(): GithubRelease =
        json.decodeFromString(GithubRelease.serializer(), get("$api/releases/latest"))

    suspend fun all(): List<GithubRelease> =
        json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(GithubRelease.serializer()),
            get("$api/releases?per_page=100"),
        )

    suspend fun manifest(assetApiUrl: String): ReleaseManifest =
        json.decodeFromString(ReleaseManifest.serializer(), get(assetApiUrl, "application/octet-stream"))

    fun parseMeta(raw: String): PreviewBuilds.Meta? = runCatching {
        val dto = json.decodeFromString(PreviewMetaDto.serializer(), raw)
        PreviewBuilds.Meta(dto.pr, dto.title, dto.branch, dto.commit, dto.versionName, dto.speed, dto.builtAt)
    }.getOrNull()
}
