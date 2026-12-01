package com.breakingbadhabits.core

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * One nutrition entry as Health Connect handed it over, cut down to what the vitamin quest and
 * the Settings list need. Only ever held in memory: names are never stored.
 *
 * @param minute local time of day, in minutes after midnight.
 */
data class NutritionEntry(val minute: Int, val name: String?, val kcal: Double?)

/**
 * The vitamin quest's day facts ([AutoRule.SupplementLogged]). At sync time each day's nutrition
 * entries are matched against the vitamin quests, and only the result is kept: per quest, the
 * time of the first matching entry. Food names and nutrient amounts are never stored.
 *
 * Stored on the day as one short text: one line per matched quest, `<minute> <key>`. An empty
 * text means "nutrition arrived that day, nothing matched"; null means no nutrition entries.
 */
object Supplements {
    /** Each watched rule's key → minute of its first matching entry. Rules that never matched are left out. */
    fun firstMatches(entries: List<NutritionEntry>, rules: Collection<AutoRule.SupplementLogged>): Map<String, Int> =
        rules.mapNotNull { rule -> rule.firstMatch(entries)?.let { rule.key to it } }.toMap()

    /**
     * The day's stored value after a fresh read. Watched rules get the fresh result; a rule no
     * longer watched keeps what it had (so undoing an edit brings its history back). No entries at
     * all now means no nutrition for the day: null.
     */
    fun merge(stored: Map<String, Int>?, fresh: Map<String, Int>, watched: Set<String>, hadEntries: Boolean): Map<String, Int>? {
        if (!hadEntries) return null
        return stored.orEmpty().filterKeys { it !in watched } + fresh
    }

    fun encode(matches: Map<String, Int>?): String? =
        matches?.entries?.sortedBy { it.key }?.joinToString("\n") { "${it.value} ${it.key}" }

    /** Lines that can't be read are dropped; a bad row never stops the app. */
    fun decode(text: String?): Map<String, Int>? {
        if (text == null) return null
        return text.lines().mapNotNull { line ->
            val minute = line.substringBefore(' ').toIntOrNull()?.takeIf { it in 0 until 24 * 60 } ?: return@mapNotNull null
            val key = line.substringAfter(' ', "").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            key to minute
        }.toMap()
    }

    /** "8:12am", "12:05pm". */
    fun clock(minute: Int): String {
        val h = (minute / 60) % 24
        val m = minute % 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d%s".format(h12, m, if (h < 12) "am" else "pm")
    }

    /**
     * Distinct entry names, most recent first, for the editor's one-tap suggestions. Blank names
     * are left out; the same name in other letter case counts once.
     */
    fun nameSuggestions(entries: List<Pair<java.time.LocalDate, NutritionEntry>>, limit: Int = 12): List<String> =
        entries.sortedWith(compareByDescending<Pair<java.time.LocalDate, NutritionEntry>> { it.first }.thenByDescending { it.second.minute })
            .mapNotNull { it.second.name?.trim()?.takeIf { n -> n.isNotEmpty() } }
            .distinctBy { it.lowercase() }
            .take(limit)

    /** Whether a quest name sounds like a vitamin quest, for the editor's one-tap suggestion. */
    fun soundsLikeSupplement(questName: String): Boolean {
        val n = questName.lowercase()
        return listOf("vitamin", "supplement", "multivit", "pill", "fish oil", "omega").any { it in n }
    }

    internal fun urlEncode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    internal fun urlDecode(s: String): String? = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrNull()
}
