package com.bloombrew.app.data

import android.content.Context
import com.bloombrew.core.AidenResult
import com.bloombrew.core.CoffeeEntry
import com.bloombrew.core.Designer
import com.bloombrew.core.EspressoResult
import com.bloombrew.core.FellowDropPost
import com.bloombrew.core.Machine
import com.bloombrew.core.Names
import com.bloombrew.core.ProfileSource
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.Instant

/**
 * Your coffees. The truth lives in the repo's `inbox/coffees/` folder, so Claude's scheduled
 * session and this phone see the same list; a copy is kept on the phone so the list shows
 * instantly and offline. Logins stay in the [Vault] and never go into an entry.
 */
class Store(context: Context, private val github: GitHub, private val fellow: Fellow, private val drops: FellowDrops, private val bottomless: Bottomless) {
    private val cacheFile = File(context.filesDir, "coffees.json")
    private val shas = mutableMapOf<String, String>()

    fun cached(): List<CoffeeEntry> = runCatching {
        CoffeeEntry.json.decodeFromString(ListSerializer(CoffeeEntry.serializer()), cacheFile.readText())
    }.getOrDefault(emptyList()).sortedForList()

    private fun keep(list: List<CoffeeEntry>) {
        runCatching { cacheFile.writeText(CoffeeEntry.json.encodeToString(ListSerializer(CoffeeEntry.serializer()), list)) }
    }

    private fun List<CoffeeEntry>.sortedForList() = sortedByDescending { it.addedAt }

    /** Reads every coffee from the repo (only files that changed since last time). */
    suspend fun refresh(): List<CoffeeEntry> = coroutineScope {
        val old = cached().associateBy { it.id }
        val files = github.list("inbox/coffees").filter { it.name.endsWith(".json") }
        val entries = files.map { f ->
            async {
                val id = f.name.removeSuffix(".json")
                val known = old[id]
                if (known != null && shas[id] == f.sha) known
                else github.read(f.path)?.let { (text, sha) ->
                    shas[id] = sha
                    runCatching { CoffeeEntry.parse(text) }.getOrNull()
                }
            }
        }.mapNotNull { it.await() }
        // Coffees added before GitHub was set up live only on the phone: upload them now.
        val remoteIds = entries.map { it.id }.toSet()
        val uploaded = old.values.filter { it.id !in remoteIds && it.id !in shas }.mapNotNull { local ->
            runCatching { put(local, "Bloom: add ${local.displayName}") }.getOrNull()
        }
        val all = (entries + uploaded).sortedForList()
        keep(all)
        all
    }

    /** Writes one coffee back to the repo, updating the phone's copy too. */
    suspend fun put(entry: CoffeeEntry, message: String): CoffeeEntry {
        val stamped = entry.copy(updatedAt = now())
        if (!github.configured) {
            // No GitHub yet: keep it on the phone. It uploads on the first refresh with a token.
            keep((cached().filter { it.id != entry.id } + stamped).sortedForList())
            return stamped
        }
        val path = CoffeeEntry.pathFor(entry.id)
        val sha = shas[entry.id] ?: github.read(path)?.second
        val newSha = github.write(path, stamped.encode().toByteArray(), message, sha)
        if (newSha.isNotBlank()) shas[entry.id] = newSha else shas.remove(entry.id)
        keep((cached().filter { it.id != entry.id } + stamped).sortedForList())
        return stamped
    }

    /**
     * Adds a coffee. Fills in, right away: Fellow's own recipe if it's a Fellow Drop, otherwise
     * Bloom's starter profiles so there's something to brew before Claude's next run.
     */
    suspend fun add(entry: CoffeeEntry, photo: ByteArray? = null): CoffeeEntry {
        var e = entry.copy(addedAt = entry.addedAt.ifBlank { now() })
        if (photo != null && github.configured) {
            val path = CoffeeEntry.photoPathFor(e.id)
            github.write(path, photo, "Bloom: photo of ${e.displayName}", github.read(path)?.second)
            e = e.copy(photo = path)
        }
        e = withFellowDrop(e)
        e = withStarters(e)
        return put(e, "Bloom: add ${e.displayName}")
    }

    /** Starter profiles for whatever is still empty. Claude replaces these on its next run. */
    fun withStarters(e: CoffeeEntry): CoffeeEntry {
        val title = e.name.ifBlank { e.displayName }
        val facts = e.toFacts()
        val aiden = e.aiden ?: Designer.aiden(title, facts).let { AidenResult(ProfileSource.STARTER, it.profile, it.why, designedAt = now()) }
        val espresso = e.espresso ?: Designer.espresso(title, e.roaster.ifBlank { null }, facts)
            .let { EspressoResult(ProfileSource.STARTER, it.profile, it.why, designedAt = now()) }
        return e.copy(aiden = aiden, espresso = espresso)
    }

    /** If Fellow posted a recipe for this coffee, use it, with Fellow's own import links. */
    suspend fun withFellowDrop(e: CoffeeEntry): CoffeeEntry {
        if (e.name.isBlank()) return e
        val post: FellowDropPost = runCatching { drops.match(e.roaster, e.name) }.getOrNull() ?: return withAccountDrop(e)
        var out = e.copy(fellowDrop = true)
        post.aidenLink?.let { link ->
            fellow.resolveAiden(link.code)?.let { p ->
                out = out.copy(aiden = AidenResult(ProfileSource.FELLOW, p, "Fellow's own recipe for this Fellow Drop.", post.url, link.url, designedAt = now()))
            }
        }
        post.espressoLink?.let { link ->
            fellow.resolveEspresso(link.code)?.let { p ->
                out = out.copy(espresso = EspressoResult(ProfileSource.FELLOW, p, "Fellow's own shot profile for this Fellow Drop.", post.url, link.url, designedAt = now()))
            }
        }
        return out
    }

    /** Fellow Drops also arrive on the Series 1 itself (folder "drops"): share the matching one. */
    private suspend fun withAccountDrop(e: CoffeeEntry): CoffeeEntry {
        if (!fellow.configured || e.espresso?.source == ProfileSource.FELLOW) return e
        val match = runCatching { fellow.profiles(Machine.ESPRESSO) }.getOrDefault(emptyList())
            .filter { it.folder == "drops" }
            .maxByOrNull { Names.similarity(it.title, e.name) + 0.3 * Names.similarity(it.roaster, e.roaster) }
            ?.takeIf { Names.similarity(it.title, e.name) >= 0.75 } ?: return e
        val profile = fellow.espressoFrom(match.raw) ?: return e
        val link = runCatching { fellow.share(Machine.ESPRESSO, match.id) }.getOrNull()
        return e.copy(
            fellowDrop = true,
            espresso = EspressoResult(ProfileSource.FELLOW, profile, "Fellow's Drop profile, already on your Series 1.", "Fellow Drops on your Series 1", link, match.id, now()),
        )
    }

    /**
     * Saves designed profiles to the Aiden and Series 1 and records the brew.link links.
     * Fellow recipes already have Fellow's link, so they're skipped unless [includeStarters].
     */
    suspend fun saveToMachines(e: CoffeeEntry, includeStarters: Boolean = false): Pair<CoffeeEntry, List<String>> {
        val problems = mutableListOf<String>()
        var out = e
        e.aiden?.let { r ->
            if (r.link == null && (r.source != ProfileSource.STARTER || includeStarters)) {
                runCatching { fellow.saveAiden(r.profile) }
                    .onSuccess { (id, link) -> out = out.copy(aiden = r.copy(fellowId = id, link = link)) }
                    .onFailure { problems += "Aiden: ${it.message}" }
            }
        }
        e.espresso?.let { r ->
            if (r.link == null && (r.source != ProfileSource.STARTER || includeStarters)) {
                runCatching { fellow.saveEspresso(r.profile) }
                    .onSuccess { (id, link) -> out = out.copy(espresso = r.copy(fellowId = id, link = link)) }
                    .onFailure { problems += "Series 1: ${it.message}" }
            }
        }
        if (out != e) out = put(out, "Bloom: saved ${e.displayName} to the machines")
        return out to problems
    }

    /** Every coffee Claude has designed that isn't on the machines yet. */
    suspend fun saveAllPending(): List<String> {
        val problems = mutableListOf<String>()
        for (e in cached().filter { it.needsSaving }) problems += saveToMachines(e).second.map { "${e.displayName}: $it" }
        return problems
    }

    suspend fun askRedo(e: CoffeeEntry, feedback: String): CoffeeEntry =
        put(e.copy(redo = true, feedback = feedback.trim()), "Bloom: redo ${e.displayName}")

    /** New Bottomless coffees become inbox entries. Returns how many were added. */
    suspend fun syncBottomless(): Int {
        val have = cached().associateBy { it.id }
        var added = 0
        for (c in bottomless.recentCoffees().take(12)) {
            val id = CoffeeEntry.idFor(c.roaster, c.name)
            if (id in have) continue
            add(CoffeeEntry(id = id, via = "bottomless", roaster = c.roaster, name = c.name, imageUrl = c.imageUrl,
                bottomlessOrderId = c.orderId, addedAt = c.orderedAt.ifBlank { now() }))
            added++
        }
        return added
    }

    companion object {
        fun now(): String = Instant.now().toString()
    }
}
