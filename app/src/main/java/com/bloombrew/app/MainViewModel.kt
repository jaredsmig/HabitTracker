package com.bloombrew.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bloombrew.app.data.Bottomless
import com.bloombrew.app.data.Fellow
import com.bloombrew.app.data.FellowDrops
import com.bloombrew.app.data.GitHub
import com.bloombrew.app.data.PullRequest
import com.bloombrew.app.data.Store
import com.bloombrew.app.data.UpdateOffer
import com.bloombrew.app.data.Updates
import com.bloombrew.app.data.Vault
import com.bloombrew.core.CoffeeEntry
import com.bloombrew.core.FellowDropPost
import com.bloombrew.core.PreviewBuild
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

enum class Tab(val label: String) { COFFEES("Coffees"), ADD("Add"), LAB("Lab"), SETTINGS("Settings") }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    val vault = Vault(app)
    val github = GitHub(http) { vault.read(Vault.Slot.GITHUB_TOKEN) }
    val fellow = Fellow(http, { vault.read(Vault.Slot.FELLOW_EMAIL) }, { vault.read(Vault.Slot.FELLOW_PASSWORD) })
    val bottomless = Bottomless(http, { vault.read(Vault.Slot.BOTTOMLESS_EMAIL) }, { vault.read(Vault.Slot.BOTTOMLESS_PASSWORD) })
    val drops = FellowDrops(http)
    val store = Store(app, github, fellow, drops, bottomless)
    val updates = Updates(app, github)

    var tab by mutableStateOf(Tab.COFFEES)
    var coffees by mutableStateOf(store.cached())
        private set
    var selectedId by mutableStateOf<String?>(null)
    var busy by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var update by mutableStateOf<UpdateOffer?>(null)
        private set
    var labBuilds by mutableStateOf<List<PreviewBuild>>(emptyList())
        private set
    var labError by mutableStateOf<String?>(null)
        private set
    var pulls by mutableStateOf<List<PullRequest>>(emptyList())
        private set
    var dropResults by mutableStateOf<List<FellowDropPost>>(emptyList())
        private set
    var vaultVersion by mutableStateOf(0)
        private set
    /** Text or a photo shared into Bloom from another app, waiting on the Add screen. */
    var sharedPhoto by mutableStateOf<ByteArray?>(null)
    var sharedText by mutableStateOf("")

    val selected: CoffeeEntry? get() = coffees.firstOrNull { it.id == selectedId }

    init {
        if (github.configured) {
            refresh(quiet = true)
            checkUpdate()
        }
    }

    private fun work(label: String, quiet: Boolean = false, block: suspend () -> String?) {
        viewModelScope.launch {
            if (!quiet) busy = label
            try {
                block()?.let { message = it }
            } catch (e: Exception) {
                message = e.message ?: "Something went wrong."
            } finally {
                if (!quiet) busy = null
            }
        }
    }

    fun refresh(quiet: Boolean = false) = work("Refreshing…", quiet) {
        if (!github.configured) { coffees = store.cached(); return@work "Without a GitHub token, coffees stay on this phone and Claude can't see them yet. Add one in Settings." }
        coffees = store.refresh()
        null
    }

    fun checkUpdate() = work("", quiet = true) {
        update = runCatching { updates.check() }.getOrNull()
        null
    }

    fun syncBottomless() = work("Checking Bottomless…") {
        val n = store.syncBottomless()
        coffees = store.cached()
        if (n == 0) "No new Bottomless coffees." else "Added $n coffee${if (n == 1) "" else "s"} from Bottomless."
    }

    fun add(entry: CoffeeEntry, photo: ByteArray?) = work("Adding ${entry.displayName}…") {
        val saved = store.add(entry, photo)
        coffees = store.cached()
        selectedId = saved.id
        sharedPhoto = null; sharedText = ""
        tab = Tab.COFFEES
        if (saved.fellowDrop) "Fellow Drop found: Fellow's recipe is ready." else "Added. Starter profiles are ready now; Claude designs the real ones on its next run."
    }

    fun saveToMachines(entry: CoffeeEntry, includeStarters: Boolean) = work("Saving to your machines…") {
        val (saved, problems) = store.saveToMachines(entry, includeStarters)
        coffees = store.cached()
        selectedId = saved.id
        if (problems.isEmpty()) "Saved. Links are ready." else problems.joinToString("\n")
    }

    fun saveAllPending() = work("Saving new profiles to your machines…") {
        val problems = store.saveAllPending()
        coffees = store.cached()
        if (problems.isEmpty()) "All designed profiles are on your machines." else problems.joinToString("\n")
    }

    fun askRedo(entry: CoffeeEntry, feedback: String) = work("Asking Claude…") {
        store.askRedo(entry, feedback)
        coffees = store.cached()
        "Claude will redesign this on its next run."
    }

    fun searchDrops(query: String) = work("Searching Fellow Drops…") {
        dropResults = drops.search(query)
        if (dropResults.isEmpty()) "No Fellow Drop matches that (or Fellow's blog didn't answer)." else null
    }

    fun loadLab() = work("Loading Lab builds…") {
        labError = null
        runCatching {
            labBuilds = updates.labBuilds()
            pulls = github.openPulls()
        }.onFailure { labError = it.message }
        null
    }

    fun install(apkUrl: String, releaseUrl: String) = work("Downloading…") {
        if (!updates.canInstall()) {
            updates.openInstallPermission()
            return@work "Allow Bloom to install apps, then tap again."
        }
        if (updates.install(apkUrl, releaseUrl)) null else "Couldn't start the installer; opened the release page instead."
    }

    fun merge(pr: Int, title: String) = work("Merging #$pr…") {
        github.merge(pr, title)
        loadLab()
        "Merged. The production update builds now and shows up here in a few minutes."
    }

    fun saveSecret(slot: Vault.Slot, value: String) {
        vault.save(slot, value)
        if (slot != Vault.Slot.GITHUB_TOKEN) fellow.forget()
        vaultVersion++
        if (slot == Vault.Slot.GITHUB_TOKEN && value.isNotBlank()) { refresh(); checkUpdate() }
    }

    fun clearSecret(slot: Vault.Slot) {
        vault.clear(slot)
        fellow.forget()
        vaultVersion++
    }

    fun testFellow() = work("Checking Fellow…") {
        fellow.forget()
        fellow.describe()
    }
}
