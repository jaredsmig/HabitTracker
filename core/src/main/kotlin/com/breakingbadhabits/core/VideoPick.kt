package com.breakingbadhabits.core

import kotlin.random.Random

/** One video from a channel's uploads, as the picker keeps it. All public information. */
data class Video(
    val id: String,
    val title: String,
    val seconds: Int,
    val thumbnail: String = "",
    /** ISO date-time from YouTube, kept as text. */
    val published: String = "",
)

/**
 * Choosing a random video of the right length, without repeating the last few. Pure, so the
 * choice can be tested with a seeded [Random].
 */
object VideoPick {
    /** How many recent picks to steer away from. */
    const val RECENT = 10

    /** A channel's video list is refreshed at most this often unless asked. */
    const val REFRESH_MILLIS = 7L * 24 * 60 * 60 * 1000

    fun fitting(videos: List<Video>, length: VideoLength): List<Video> = videos.filter { length.fits(it.seconds) }

    /**
     * A random video that fits [length] and isn't among [recent]. When every fitting video is
     * recent (a small band), any of them but the very last pick will do; null only if none fit.
     */
    fun pick(videos: List<Video>, length: VideoLength, recent: List<String>, random: Random): Video? {
        val fits = fitting(videos, length)
        if (fits.isEmpty()) return null
        val pool = fits.filter { it.id !in recent }
            .ifEmpty { fits.filter { it.id != recent.firstOrNull() } }
            .ifEmpty { fits }
        return pool[random.nextInt(pool.size)]
    }

    /** [recent] with [id] put first, newest first, at most [keep] long. */
    fun remember(recent: List<String>, id: String, keep: Int = RECENT): List<String> =
        (listOf(id) + recent.filter { it != id }).take(keep)

    /** Whether a list fetched at [fetchedAt] is due a refresh. A clock that went back counts too. */
    fun stale(fetchedAt: Long, now: Long): Boolean = now < fetchedAt || now - fetchedAt >= REFRESH_MILLIS

    /** "8:05", "24:10", "1:02:03". */
    fun clock(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

/** ISO-8601 durations as YouTube sends them: `PT24M10S`, `PT1H2M3S`, `P0D`, `P1DT2H`. */
object IsoDuration {
    private val PATTERN = Regex("""^P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)(?:\.\d+)?S)?)?$""")

    /** Whole seconds, or null if [iso] isn't a duration. */
    fun seconds(iso: String): Int? {
        val s = iso.trim().uppercase()
        if (s == "P" || s.endsWith("T")) return null
        val m = PATTERN.matchEntire(s) ?: return null
        val (w, d, h, min, sec) = m.destructured
        fun n(x: String) = x.toLongOrNull() ?: 0L
        val total = n(w) * 7 * 86_400 + n(d) * 86_400 + n(h) * 3_600 + n(min) * 60 + n(sec)
        return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
