package com.bloombrew.app.data

import android.util.Base64
import com.bloombrew.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException

class GitHubException(val code: Int, message: String) : IOException(message)

@Serializable
data class RepoFile(val name: String = "", val path: String = "", val sha: String = "", val type: String = "", val content: String? = null)

@Serializable
data class ReleaseAsset(val name: String = "", val url: String = "", @SerialName("browser_download_url") val browserUrl: String = "")

@Serializable
data class Release(
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<ReleaseAsset> = emptyList(),
)

@Serializable
data class PullRequest(
    val number: Int = 0,
    val title: String = "",
    val body: String? = null,
    val state: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val mergeable: Boolean? = null,
    val draft: Boolean = false,
)

/**
 * The private Bloom repo, through GitHub's REST API with the token you typed in Settings.
 * It holds the app's builds (releases), the open PRs (Lab), and the coffee inbox (files under
 * `inbox/`). The token never leaves the phone except in the Authorization header to GitHub.
 */
class GitHub(private val http: OkHttpClient, private val token: () -> String?) {
    private val repo = BuildConfig.APP_REPO
    private val api = "https://api.github.com/repos/$repo"
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    val configured: Boolean get() = !token().isNullOrBlank()
    val repoName: String get() = repo

    private fun request(url: String): Request.Builder {
        val b = Request.Builder().url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        token()?.let { b.header("Authorization", "Bearer $it") }
        return b
    }

    private suspend fun call(req: Request): String = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { r -> r.bodyOrThrow() }
    }

    private fun Response.bodyOrThrow(): String {
        val text = body?.string().orEmpty()
        if (!isSuccessful) {
            val hint = when (code) {
                401 -> "GitHub refused the token. Check it in Settings."
                403 -> "GitHub said no (403): the token may lack access to $repo, or the rate limit was hit."
                404 -> "Not found on GitHub ($repo). Is the repo name right, and can the token see it?"
                409 -> "Someone else changed this file at the same moment. Pull to refresh and try again."
                422 -> "GitHub couldn't do that (422)."
                else -> "GitHub error $code."
            }
            throw GitHubException(code, hint)
        }
        return text
    }

    // ---------------------------------------------------------------- files (the inbox)

    /** Files in a folder, or empty if the folder doesn't exist yet. */
    suspend fun list(path: String): List<RepoFile> = try {
        json.decodeFromString<List<RepoFile>>(call(request("$api/contents/$path").get().build()))
    } catch (e: GitHubException) {
        if (e.code == 404) emptyList() else throw e
    }

    /** A file's text and its sha (needed to update it), or null if it doesn't exist. */
    suspend fun read(path: String): Pair<String, String>? = try {
        val f = json.decodeFromString<RepoFile>(call(request("$api/contents/$path").get().build()))
        val bytes = Base64.decode(f.content.orEmpty().replace("\n", ""), Base64.DEFAULT)
        String(bytes) to f.sha
    } catch (e: GitHubException) {
        if (e.code == 404) null else throw e
    }

    /** Create or update a file. Pass the current sha to update. Returns the new sha. */
    suspend fun write(path: String, bytes: ByteArray, message: String, sha: String?): String {
        val body = buildJsonObject {
            put("message", message)
            put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            if (sha != null) put("sha", sha)
        }.toString()
        val text = call(request("$api/contents/$path").put(body.toRequestBody(JSON)).build())
        return Json.parseToJsonElement(text).let { root ->
            (root as? kotlinx.serialization.json.JsonObject)?.get("content")
                ?.let { (it as? kotlinx.serialization.json.JsonObject)?.get("sha") }
                ?.toString()?.trim('"').orEmpty()
        }
    }

    // ---------------------------------------------------------------- releases and PRs

    suspend fun latestRelease(): Release =
        json.decodeFromString(call(request("$api/releases/latest").get().build()))

    suspend fun releases(): List<Release> =
        json.decodeFromString(call(request("$api/releases?per_page=50").get().build()))

    suspend fun openPulls(): List<PullRequest> =
        json.decodeFromString(call(request("$api/pulls?state=open&per_page=50").get().build()))

    suspend fun pull(number: Int): PullRequest =
        json.decodeFromString(call(request("$api/pulls/$number").get().build()))

    /** Merge a PR. CI then deletes its Lab build and publishes the production update. */
    suspend fun merge(number: Int, title: String) {
        val body = buildJsonObject {
            put("merge_method", "squash")
            put("commit_title", "$title (#$number)")
        }.toString()
        call(request("$api/pulls/$number/merge").put(body.toRequestBody(JSON)).build())
    }

    /** Small text asset (latest.json). */
    suspend fun assetText(assetApiUrl: String): String =
        call(request(assetApiUrl).header("Accept", "application/octet-stream").get().build())

    /** Download a release asset (an APK) to [target]. Private repos need the API asset URL + token. */
    suspend fun download(assetApiUrl: String, target: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = request(assetApiUrl).header("Accept", "application/octet-stream").get().build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use false
                target.parentFile?.mkdirs()
                target.outputStream().use { out -> r.body!!.byteStream().copyTo(out) }
                true
            }
        }.getOrDefault(false)
    }

    companion object {
        private val JSON = "application/json".toMediaType()
    }
}
