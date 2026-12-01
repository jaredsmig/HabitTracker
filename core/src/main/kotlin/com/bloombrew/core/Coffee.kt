package com.bloombrew.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Where a profile came from. The app shows this on every profile so you always know whether a
 * recipe is Fellow's own, Claude's, or Bloom's instant starter.
 */
@Serializable
enum class ProfileSource {
    /** Fellow published it for a Fellow Drop: their recipe, untouched. */
    @SerialName("fellow") FELLOW,
    /** Claude designed it for this coffee in a scheduled (or on-demand) session. */
    @SerialName("claude") CLAUDE,
    /** Bloom's built-in rules made it on the phone, instantly, from the bag's facts. */
    @SerialName("starter") STARTER;

    val label: String get() = when (this) {
        FELLOW -> "From Fellow"
        CLAUDE -> "AI designed (Claude)"
        STARTER -> "Starter (Bloom rules)"
    }
}

@Serializable
data class AidenResult(
    val source: ProfileSource,
    val profile: AidenProfile,
    /** Plain-words reasoning: why this temperature, ratio, bloom, pulses. */
    val why: String = "",
    /** Where Fellow's recipe was found (a blog post or brew.link), when [source] is FELLOW. */
    val reference: String = "",
    /** The brew.link import link, once the app has made one (or Fellow's own link). */
    val link: String? = null,
    /** The profile's id on your Aiden after the app saved it there. */
    val fellowId: String? = null,
    val designedAt: String = "",
)

@Serializable
data class EspressoResult(
    val source: ProfileSource,
    val profile: EspressoProfile,
    val why: String = "",
    val reference: String = "",
    val link: String? = null,
    val fellowId: String? = null,
    val designedAt: String = "",
)

/**
 * One coffee in the inbox: `inbox/coffees/<id>.json` in the repo.
 *
 * The app adds coffees (typed in, from a photo, or from a Bottomless order). Claude's scheduled
 * session fills in [aiden] and [espresso] for coffees that still need them. The app then saves
 * those to the machines and writes the brew.link links back here. Never put credentials in it.
 */
@Serializable
data class CoffeeEntry(
    val id: String,
    val addedAt: String = "",
    /** "manual", "photo", "bottomless" or "search". */
    val via: String = "manual",
    val roaster: String = "",
    val name: String = "",
    val origin: String = "",
    val region: String = "",
    val producer: String = "",
    val process: String = "",
    val variety: String = "",
    val altitudeMasl: Int? = null,
    /** light, medium-light, medium, medium-dark, dark; free text is tolerated. */
    val roastLevel: String = "",
    val tastingNotes: String = "",
    val roastDate: String = "",
    val isDecaf: Boolean = false,
    /** Anything else you want Claude to know ("for milk drinks", "I like it bright"). */
    val note: String = "",
    /** Repo path of a bag photo (`inbox/photos/<id>.jpg`), for Claude to read the label. */
    val photo: String? = null,
    val imageUrl: String? = null,
    val bottomlessOrderId: String? = null,
    /** Is this a Fellow Drop? Set by the app or Claude when a match is found. */
    val fellowDrop: Boolean = false,
    val aiden: AidenResult? = null,
    val espresso: EspressoResult? = null,
    /** How the last brew tasted, to steer a redesign ("sour, thin", "bitter finish"). */
    val feedback: String = "",
    /** Ask Claude to redesign both profiles on its next run, using [feedback]. */
    val redo: Boolean = false,
    /** What Claude said on its last pass, e.g. what it found out about the coffee. */
    val research: String = "",
    val updatedAt: String = "",
) {
    val displayName: String get() = listOf(roaster, name).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { id }

    /** Waiting for Claude: something is missing, or only Bloom's starter is there, or a redo is asked. */
    val needsDesign: Boolean get() =
        redo || aiden == null || espresso == null ||
            aiden.source == ProfileSource.STARTER || espresso.source == ProfileSource.STARTER

    /** A designed profile exists that isn't on the machine yet (no link). */
    val needsSaving: Boolean get() =
        (aiden != null && aiden.source != ProfileSource.STARTER && aiden.link == null) ||
            (espresso != null && espresso.source != ProfileSource.STARTER && espresso.link == null)

    /**
     * Combines this phone's copy with the repo's copy after both changed (e.g. Claude designed
     * while you saved a link). Per machine, the better result wins: a designed one over a starter,
     * one with a link over one without, otherwise the newer design.
     */
    fun mergedWith(remote: CoffeeEntry): CoffeeEntry {
        fun <T> pick(mine: T?, theirs: T?, source: (T) -> ProfileSource, link: (T) -> String?, at: (T) -> String): T? = when {
            mine == null -> theirs
            theirs == null -> mine
            (source(mine) == ProfileSource.STARTER) != (source(theirs) == ProfileSource.STARTER) ->
                if (source(mine) == ProfileSource.STARTER) theirs else mine
            at(theirs) > at(mine) -> theirs
            at(mine) > at(theirs) -> mine
            link(mine) != null -> mine
            else -> theirs
        }
        val aiden = pick(aiden, remote.aiden, { it.source }, { it.link }, { it.designedAt })
        val espresso = pick(espresso, remote.espresso, { it.source }, { it.link }, { it.designedAt })
        // Claude clears `redo` when it redesigns: a newer remote design means the redo is done.
        val claudeRedid = remote.updatedAt > updatedAt && !remote.redo
        return copy(
            aiden = aiden,
            espresso = espresso,
            redo = if (claudeRedid) false else redo || remote.redo,
            research = research.ifBlank { remote.research },
            fellowDrop = fellowDrop || remote.fellowDrop,
            name = name.ifBlank { remote.name }, roaster = roaster.ifBlank { remote.roaster },
            origin = origin.ifBlank { remote.origin }, process = process.ifBlank { remote.process },
            variety = variety.ifBlank { remote.variety }, altitudeMasl = altitudeMasl ?: remote.altitudeMasl,
            roastLevel = roastLevel.ifBlank { remote.roastLevel }, tastingNotes = tastingNotes.ifBlank { remote.tastingNotes },
        )
    }

    fun encode(): String = json.encodeToString(serializer(), this) + "\n"

    fun toFacts(): CoffeeFacts = CoffeeFacts(
        roastLevel = Roast.parse(roastLevel),
        process = Process.parse(process),
        altitudeMasl = altitudeMasl,
        isDecaf = isDecaf || Names.normalize("$name $process").contains("decaf"),
        origin = origin,
        variety = variety,
        tastingNotes = tastingNotes,
    )

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
            explicitNulls = false
            coerceInputValues = true
        }

        fun parse(text: String): CoffeeEntry = json.decodeFromString(serializer(), text)

        /** A stable id from roaster + coffee, so the same coffee ordered twice is one entry. */
        fun idFor(roaster: String, name: String): String {
            val slug = Names.slug("$roaster $name")
            return slug.ifEmpty { "coffee" }.take(60).trim('-')
        }

        fun pathFor(id: String) = "inbox/coffees/$id.json"
        fun photoPathFor(id: String) = "inbox/photos/$id.jpg"
    }
}

/** Name handling: matching Fellow Drops to coffees and making ids. */
object Names {
    private val stop = setOf("the", "coffee", "coffees", "roasters", "roaster", "roasting", "co", "company", "by", "and", "of", "de", "la", "el")

    fun normalize(s: String): String = FellowText.ascii(s).lowercase()
        .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    fun slug(s: String): String = normalize(s).replace(' ', '-')

    fun tokens(s: String): Set<String> = normalize(s).split(' ').filter { it.length > 1 && it !in stop }.toSet()

    /** 0..1: share of the smaller name's words found in the other (handles "Hambela" vs "Hambela EA Decaf"). */
    fun similarity(a: String, b: String): Double {
        val x = tokens(a); val y = tokens(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        val shared = x.intersect(y).size.toDouble()
        return shared / minOf(x.size, y.size)
    }
}
