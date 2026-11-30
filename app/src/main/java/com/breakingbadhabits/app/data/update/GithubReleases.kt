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

/** The bits of a pull request the Lab notes read. */
@Serializable
data class GithubPull(
    val body: String? = null,
    val head: GithubRef = GithubRef(),
)

@Serializable
data class GithubRef(val ref: String = "")

/** `compare/main...<branch>`: the commits on the branch that main doesn't have, oldest first. */
@Serializable
data class GithubCompare(
    @SerialName("total_commits") val totalCommits: Int = 0,
    val commits: List<GithubCompareCommit> = emptyList(),
)

@Serializable
data class GithubCompareCommit(
    val commit: GithubCommitDetail = GithubCommitDetail(),
    val parents: List<GithubParent> = emptyList(),
)

@Serializable
data class GithubCommitDetail(val message: String = "")

@Serializable
data class GithubParent(val sha: String = "")

/** A GitHub reply that wasn't a success. [message] is plain words for the screen. */
class GithubHttpException(val code: Int, message: String) : Exception(message)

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
                    // Unauthenticated GitHub calls are limited to 60 an hour per IP address.
                    val limited = response.code == 429 ||
                        (response.code == 403 && response.header("X-RateLimit-Remaining") == "0")
                    throw GithubHttpException(
                        response.code,
                        if (limited) "GitHub's limit of 60 checks an hour is used up. Try again in a while."
                        else "GitHub said ${response.code}",
                    )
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

    /** A pull request: its description and branch. */
    suspend fun pull(number: Int): GithubPull =
        json.decodeFromString(GithubPull.serializer(), get("$api/pulls/$number"))

    /**
     * What [head] has that [base] doesn't. A branch's slashes stay as they are (GitHub reads them
     * as part of the name); anything else unusual in it is escaped.
     */
    suspend fun compare(base: String, head: String): GithubCompare =
        json.decodeFromString(GithubCompare.serializer(), get("$api/compare/${pathOf(base)}...${pathOf(head)}"))

    private fun pathOf(branch: String): String = branch.split('/').joinToString("/") {
        java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20")
    }

    fun parseMeta(raw: String): PreviewBuilds.Meta? = runCatching {
        val dto = json.decodeFromString(PreviewMetaDto.serializer(), raw)
        PreviewBuilds.Meta(dto.pr, dto.title, dto.branch, dto.commit, dto.versionName, dto.speed, dto.builtAt)
    }.getOrNull()
}
