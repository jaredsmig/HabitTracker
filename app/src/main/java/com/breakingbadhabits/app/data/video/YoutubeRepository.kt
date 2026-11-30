package com.breakingbadhabits.app.data.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.breakingbadhabits.app.data.budget.TokenVault
import com.breakingbadhabits.core.IsoDuration
import com.breakingbadhabits.core.Video
import com.breakingbadhabits.core.VideoPick
import com.breakingbadhabits.core.YouTubeChannel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// ---- What the YouTube Data API v3 answers. Only the fields used are declared.
@Serializable private data class ChannelsEnvelope(val items: List<ChannelItem> = emptyList())
@Serializable private data class ChannelItem(
    val id: String = "",
    val snippet: ChannelSnippet = ChannelSnippet(),
    val contentDetails: ChannelContent = ChannelContent(),
)
@Serializable private data class ChannelSnippet(val title: String = "")
@Serializable private data class ChannelContent(val relatedPlaylists: RelatedPlaylists = RelatedPlaylists())
@Serializable private data class RelatedPlaylists(val uploads: String = "")

@Serializable private data class PlaylistPage(
    val items: List<PlaylistItem> = emptyList(),
    val nextPageToken: String? = null,
)
@Serializable private data class PlaylistItem(val contentDetails: PlaylistItemContent = PlaylistItemContent())
@Serializable private data class PlaylistItemContent(val videoId: String = "")

@Serializable private data class VideosEnvelope(val items: List<VideoItem> = emptyList())
@Serializable private data class VideoItem(
    val id: String = "",
    val snippet: VideoSnippet = VideoSnippet(),
    val contentDetails: VideoContent = VideoContent(),
)
@Serializable private data class VideoSnippet(
    val title: String = "",
    val publishedAt: String = "",
    val thumbnails: Thumbnails = Thumbnails(),
    /** "live" or "upcoming" for streams; their length isn't a workout's. */
    val liveBroadcastContent: String = "none",
)
@Serializable private data class Thumbnails(
    val medium: Thumb? = null,
    val high: Thumb? = null,
    @SerialName("default") val small: Thumb? = null,
)
@Serializable private data class Thumb(val url: String = "")
@Serializable private data class VideoContent(val duration: String = "")

// ---- The saved list, one file per channel under filesDir/videos. Public data only.
@Serializable data class CachedVideo(
    val id: String,
    val title: String = "",
    val seconds: Int = 0,
    val thumbnail: String = "",
    val published: String = "",
)
@Serializable data class CachedCatalog(
    val channel: String,
    val channelId: String = "",
    val title: String = "",
    val fetchedAt: Long = 0,
    val videos: List<CachedVideo> = emptyList(),
) {
    fun toVideos(): List<Video> = videos.map { Video(it.id, it.title, it.seconds, it.thumbnail, it.published) }
}

/** A saved video list, as Settings shows it. */
data class CatalogInfo(val channel: String, val title: String, val count: Int, val fetchedAt: Long)

/** What Settings shows about the YouTube link. The key itself is never in here. */
data class YoutubeState(
    val connected: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val lists: List<CatalogInfo> = emptyList(),
)

/** No key saved: the picker can only offer the channel's page. */
class NoYoutubeKey : Exception("Add a YouTube key in Settings → Sync & connections")

private val Context.videoPrefs by preferencesDataStore(name = "video_picker")

/**
 * Reads a channel's public video list from the YouTube Data API v3 with the owner's API key, and
 * keeps it in a file so a pick costs nothing. The key is held only in [TokenVault] and travels
 * only in a request header to googleapis.com: never in a URL, a log line or an error message.
 *
 * Quota: one call finds the channel, one call per 50 uploads lists them, one per 50 videos reads
 * their lengths. A ~1,000-video channel is about 40 calls of the 10,000 free units a day, and a
 * list is refreshed at most weekly unless the owner asks.
 */
@Singleton
class YoutubeRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: TokenVault,
    private val client: OkHttpClient,
    private val json: Json,
) {
    private val _state = MutableStateFlow(YoutubeState(connected = vault.has(TokenVault.Slot.YOUTUBE)))
    val state: StateFlow<YoutubeState> = _state.asStateFlow()

    /** Read which video lists are saved, for Settings. */
    suspend fun loadLists() {
        val lists = withContext(Dispatchers.IO) { savedLists() }
        _state.value = _state.value.copy(lists = lists)
    }

    private val fetching = Mutex()

    private class BadKey : Exception("YouTube rejected that key. Check it was copied whole and paste it again.")
    private class HttpFailure(val code: Int) : Exception("YouTube answered $code")

    private suspend fun get(key: String, path: String, params: List<Pair<String, String>>): String =
        withContext(Dispatchers.IO) {
            val url = "https://www.googleapis.com/youtube/v3/$path".toHttpUrl().newBuilder()
                .apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }
                .build()
            val request = Request.Builder().url(url)
                // In a header, not the URL, so the key can't turn up in an exception message.
                .header("X-Goog-Api-Key", key)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> body.ifEmpty { error("Empty response from YouTube") }
                    "API_KEY_INVALID" in body || "API key not valid" in body || "keyInvalid" in body -> throw BadKey()
                    "quotaExceeded" in body || "dailyLimitExceeded" in body ->
                        error("YouTube's free daily allowance is used up. Try again tomorrow.")
                    "accessNotConfigured" in body || "SERVICE_DISABLED" in body ->
                        error("The YouTube Data API isn't turned on for this key's project. In Google Cloud console: " +
                            "APIs & Services → Library → YouTube Data API v3 → Enable.")
                    response.code == 403 ->
                        error("YouTube refused the key. If you restricted it, make sure YouTube Data API v3 is allowed.")
                    response.code == 404 -> error("YouTube couldn't find that channel's videos")
                    else -> throw HttpFailure(response.code)
                }
            }
        }

    /** Check a pasted key with one cheap request, then keep it. */
    suspend fun connect(key: String): Boolean {
        val k = key.trim()
        _state.value = _state.value.copy(busy = true, error = null)
        return runCatching {
            // Checked first: OkHttp's complaint about a bad header character would quote the value.
            require(k.matches(Regex("[A-Za-z0-9_-]{20,100}"))) { "That doesn't look like an API key. Copy it again from Credentials." }
            get(k, "channels", listOf("part" to "id", "forHandle" to "@YouTube"))
            vault.save(TokenVault.Slot.YOUTUBE, k)
            _state.value = _state.value.copy(connected = true, busy = false, error = null)
            true
        }.getOrElse {
            _state.value = _state.value.copy(busy = false, error = it.message ?: "Couldn't reach YouTube")
            false
        }
    }

    /** Forget the key and the saved video lists. */
    suspend fun disconnect() {
        vault.clear(TokenVault.Slot.YOUTUBE)
        withContext(Dispatchers.IO) { dir().deleteRecursively() }
        _state.value = YoutubeState(connected = false)
    }

    val hasKey: Boolean get() = vault.has(TokenVault.Slot.YOUTUBE)

    /**
     * [channel]'s videos: the saved list while it's under a week old, otherwise fetched again.
     * A failed refresh falls back to the saved list. Throws [NoYoutubeKey] when there's no key.
     */
    suspend fun catalog(channel: String, force: Boolean = false): CachedCatalog {
        val key = vault.read(TokenVault.Slot.YOUTUBE) ?: run {
            if (_state.value.connected) _state.value = _state.value.copy(connected = false)
            throw NoYoutubeKey()
        }
        return fetching.withLock {
            val saved = load(channel)
            if (!force && saved != null && saved.videos.isNotEmpty() &&
                !VideoPick.stale(saved.fetchedAt, System.currentTimeMillis())
            ) return@withLock saved
            _state.value = _state.value.copy(busy = true, error = null)
            runCatching { fetch(key, channel) }
                .onSuccess {
                    store(it)
                    val lists = withContext(Dispatchers.IO) { savedLists() }
                    _state.value = _state.value.copy(busy = false, error = null, lists = lists)
                }
                .getOrElse {
                    if (it is CancellationException) {
                        _state.value = _state.value.copy(busy = false)
                        throw it
                    }
                    if (it is BadKey) vault.clear(TokenVault.Slot.YOUTUBE)
                    _state.value = _state.value.copy(connected = it !is BadKey, busy = false,
                        error = it.message ?: "Couldn't reach YouTube")
                    if (saved != null && it !is BadKey) saved else throw it
                }
        }
    }

    /** Settings' Refresh button: fetch every saved list again now. */
    suspend fun refreshAll() {
        withContext(Dispatchers.IO) { savedLists() }.forEach { runCatching { catalog(it.channel, force = true) } }
    }

    private suspend fun fetch(key: String, channel: String): CachedCatalog {
        val found = YouTubeChannel.lookups(channel).firstNotNullOfOrNull { (param, value) ->
            json.decodeFromString(
                ChannelsEnvelope.serializer(),
                get(key, "channels", listOf("part" to "snippet,contentDetails", param to value)),
            ).items.firstOrNull { it.contentDetails.relatedPlaylists.uploads.isNotBlank() }
        } ?: error("YouTube has no channel called $channel")

        val ids = mutableListOf<String>()
        var page: String? = null
        do {
            val params = mutableListOf(
                "part" to "contentDetails",
                "playlistId" to found.contentDetails.relatedPlaylists.uploads,
                "maxResults" to "50",
            )
            page?.let { params += "pageToken" to it }
            val result = json.decodeFromString(PlaylistPage.serializer(), get(key, "playlistItems", params))
            ids += result.items.map { it.contentDetails.videoId }.filter { it.isNotBlank() }
            page = result.nextPageToken
        } while (page != null && ids.size < MAX_VIDEOS)

        val videos = ids.distinct().chunked(50).flatMap { batch ->
            json.decodeFromString(
                VideosEnvelope.serializer(),
                get(key, "videos", listOf("part" to "contentDetails,snippet", "id" to batch.joinToString(","), "maxResults" to "50")),
            ).items
        }.filter { it.snippet.liveBroadcastContent == "none" }.mapNotNull { v ->
            val seconds = IsoDuration.seconds(v.contentDetails.duration) ?: return@mapNotNull null
            val thumbs = v.snippet.thumbnails
            CachedVideo(
                id = v.id, title = v.snippet.title, seconds = seconds,
                thumbnail = (thumbs.medium ?: thumbs.high ?: thumbs.small)?.url.orEmpty(),
                published = v.snippet.publishedAt,
            )
        }
        return CachedCatalog(channel, found.id, found.snippet.title, System.currentTimeMillis(), videos)
    }

    // ---- The saved lists: one JSON file per channel.
    private fun dir() = File(context.filesDir, "videos")
    private fun file(channel: String) = File(dir(), channel.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    private suspend fun load(channel: String): CachedCatalog? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(CachedCatalog.serializer(), file(channel).readText()) }.getOrNull()
    }

    private suspend fun store(catalog: CachedCatalog) {
        withContext(Dispatchers.IO) {
            runCatching {
                dir().mkdirs()
                val target = file(catalog.channel)
                val tmp = File(dir(), target.name + ".tmp")
                tmp.writeText(json.encodeToString(CachedCatalog.serializer(), catalog))
                if (!tmp.renameTo(target)) {
                    target.delete()
                    tmp.renameTo(target)
                }
                Unit
            }
        }
    }

    private fun savedLists(): List<CatalogInfo> =
        (dir().listFiles { f -> f.name.endsWith(".json") } ?: emptyArray()).mapNotNull { f ->
            runCatching { json.decodeFromString(CachedCatalog.serializer(), f.readText()) }.getOrNull()
                ?.let { CatalogInfo(it.channel, it.title, it.videos.size, it.fetchedAt) }
        }.sortedBy { it.channel.lowercase() }

    // ---- Recent picks, newest first: public video ids in plain DataStore.
    private val recentKey = stringPreferencesKey("recent_video_ids")

    suspend fun recent(): List<String> =
        context.videoPrefs.data.first()[recentKey].orEmpty().split(',').filter { it.isNotBlank() }

    suspend fun remember(videoId: String) {
        context.videoPrefs.edit { prefs ->
            val now = prefs[recentKey].orEmpty().split(',').filter { it.isNotBlank() }
            prefs[recentKey] = VideoPick.remember(now, videoId).joinToString(",")
        }
    }

    /** A video's thumbnail picture. No key is sent: thumbnails are plain public images. */
    suspend fun thumbnail(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        runCatching {
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) null else r.body?.byteStream()?.use { BitmapFactory.decodeStream(it) }
            }
        }.getOrNull()
    }

    private companion object {
        /** A ceiling on one channel's list, so a huge channel can't eat the day's quota. */
        const val MAX_VIDEOS = 3000
    }
}
