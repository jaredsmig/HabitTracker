package com.breakingbadhabits.core

/**
 * What tapping a quest's open button does, read from the one `Habit.link` string. Stored forms:
 *
 *  - nothing (blank or null): no button
 *  - a web address: `https://darebee.com`
 *  - an app, optionally with a web fallback after a bar: `app:com.duolingo|https://www.duolingo.com`
 *  - a video picker, a YouTube channel plus an optional default length:
 *    `yt:@yogawithadriene` or `yt:@yogawithadriene|20`
 *
 * The first two are the forms every earlier version wrote; they decode exactly as before. Anything
 * unrecognised is treated as a web address, the way the old code did, so no stored link is lost.
 */
sealed interface LinkSpec {
    data object None : LinkSpec
    data class Web(val url: String) : LinkSpec
    data class App(val packageName: String, val fallback: String? = null) : LinkSpec
    /** Pick a random video from [channel]'s uploads, [length] long unless chosen otherwise. */
    data class VideoPicker(val channel: String, val length: VideoLength? = null) : LinkSpec

    fun encode(): String? = when (this) {
        None -> null
        is Web -> url.trim().ifBlank { null }
        is App -> "app:$packageName" + (fallback?.trim()?.takeIf { it.isNotEmpty() }?.let { "|$it" } ?: "")
        is VideoPicker -> YouTubeChannel.normalize(channel)?.let { c -> "yt:$c" + (length?.let { "|${it.key}" } ?: "") }
    }

    companion object {
        fun decode(link: String?): LinkSpec {
            val l = link?.trim().orEmpty()
            if (l.isEmpty()) return None
            if (l.startsWith("app:")) {
                val body = l.removePrefix("app:")
                val pkg = body.substringBefore('|').trim()
                if (pkg.isEmpty()) return None
                return App(pkg, body.substringAfter('|', "").trim().ifBlank { null })
            }
            if (l.startsWith("yt:")) {
                val body = l.removePrefix("yt:")
                val channel = YouTubeChannel.normalize(body.substringBefore('|')) ?: return None
                return VideoPicker(channel, VideoLength.fromKey(body.substringAfter('|', "")))
            }
            return Web(l)
        }
    }
}

/**
 * The "How long have you got?" choices. A choice covers a band around its number (20 means
 * 15–25 min) so a 22-minute video counts. Any leaves out only clips under two minutes (trailers,
 * shorts) and streams that report no length.
 */
enum class VideoLength(val key: String, val label: String, val minSeconds: Int, val maxSeconds: Int?) {
    TEN("10", "10 min", 5 * 60, 15 * 60),
    TWENTY("20", "20 min", 15 * 60, 25 * 60),
    THIRTY("30", "30 min", 25 * 60, 35 * 60),
    FORTY_FIVE("45", "45 min", 36 * 60, 54 * 60),
    SIXTY_PLUS("60+", "60+ min", 55 * 60, null),
    ANY("any", "Any", 2 * 60, null);

    fun fits(seconds: Int): Boolean = seconds >= minSeconds && (maxSeconds == null || seconds <= maxSeconds)

    /** "15–25 min", "55 min or more", "any length". */
    val band: String
        get() = when {
            this == ANY -> "any length"
            maxSeconds == null -> "${minSeconds / 60} min or more"
            else -> "${minSeconds / 60}–${maxSeconds / 60} min"
        }

    companion object {
        fun fromKey(key: String): VideoLength? = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

/** YouTube channel references: a handle (`@yogawithadriene`) or a channel id (`UC…`). */
object YouTubeChannel {
    private val ID = Regex("^UC[A-Za-z0-9_-]{22}$")
    private val NAME = Regex("^[A-Za-z0-9._-]{1,100}$")

    fun isChannelId(channel: String): Boolean = ID.matches(channel)

    /**
     * What the owner typed or pasted, as a handle or id: `@name`, `name`, a channel id, or a
     * youtube.com address (`/@name`, `/channel/UC…`, `/user/name`, `/c/name`). Null if it isn't one.
     */
    fun normalize(input: String): String? {
        var s = input.trim()
        s = s.removePrefix("https://").removePrefix("http://")
        s = s.removePrefix("www.").removePrefix("m.")
        if (s.startsWith("youtube.com/", ignoreCase = true)) s = s.substring("youtube.com/".length)
        s = s.substringBefore('?').substringBefore('#').trimEnd('/')
        val parts = s.split('/').filter { it.isNotEmpty() }
        val name = when {
            parts.isEmpty() -> return null
            parts[0] == "channel" && parts.size > 1 -> parts[1]
            (parts[0] == "user" || parts[0] == "c") && parts.size > 1 -> "@" + parts[1]
            else -> parts[0]
        }
        if (isChannelId(name)) return name
        val bare = name.removePrefix("@")
        return if (NAME.matches(bare)) "@$bare" else null
    }

    /** The channel's page, for opening without a key. */
    fun url(channel: String): String =
        if (isChannelId(channel)) "https://www.youtube.com/channel/$channel" else "https://www.youtube.com/$channel"

    /**
     * How to ask the YouTube Data API for the channel, in order: a channel id directly; a handle
     * by `forHandle`, then by the older `forUsername`.
     */
    fun lookups(channel: String): List<Pair<String, String>> =
        if (isChannelId(channel)) listOf("id" to channel)
        else listOf("forHandle" to channel, "forUsername" to channel.removePrefix("@"))

    /** The address that plays one video, in the YouTube app when it's installed. */
    fun watchUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"
}

/** Apps and sites the quest editor offers by name, and the one-tap suggestions. */
object KnownLinks {
    data class Known(val name: String, val link: String)

    /**
     * Pianote's own Android app (com.pianote2) left the Play Store in 2024; Pianote now lives in
     * Musora's app, which kept Drumeo's id. The old app is still tried if it's installed.
     */
    const val PIANOTE = "app:com.drumeo|https://www.pianote.com"
    const val YOGA_WITH_ADRIENE = "yt:@yogawithadriene"
    const val CRONOMETER = "app:com.cronometer.android.gold|https://cronometer.com"

    val apps: List<Known> = listOf(
        Known("Duolingo", "app:com.duolingo|https://www.duolingo.com/learn"),
        Known("Cronometer", CRONOMETER),
        Known("YNAB", "app:com.youneedabudget.evergreen.app|https://app.ynab.com"),
        Known("Pianote", PIANOTE),
        Known("Darebee (web)", "https://darebee.com"),
    )

    /** Other ids the same app has gone by; tried when [packageName] isn't installed. */
    fun alsoTry(packageName: String): List<String> = when (packageName) {
        "com.drumeo" -> listOf("com.pianote2")
        "com.pianote2" -> listOf("com.drumeo")
        else -> emptyList()
    }

    data class Suggestion(val label: String, val link: String)

    /** A one-tap link for a quest with none yet, from its name: piano → Pianote, yoga → videos. */
    fun suggestion(name: String, link: String?): Suggestion? {
        if (!link.isNullOrBlank()) return null
        val n = name.lowercase()
        return when {
            "piano" in n -> Suggestion("Link to Pianote", PIANOTE)
            "yoga" in n -> Suggestion("Pick Yoga With Adriene videos", YOGA_WITH_ADRIENE)
            Supplements.soundsLikeSupplement(name) -> Suggestion("Link to Cronometer", CRONOMETER)
            else -> null
        }
    }
}
