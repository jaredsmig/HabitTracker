package com.breakingbadhabits.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.snapshot.Bootstrapper
import com.breakingbadhabits.app.data.snapshot.LabSeed
import com.breakingbadhabits.app.data.update.ApkInstaller
import com.breakingbadhabits.app.data.update.AppSwitcher
import com.breakingbadhabits.app.data.update.UpdateOffer
import com.breakingbadhabits.app.data.update.UpdateRepository
import com.breakingbadhabits.app.work.WorkScheduler
import com.breakingbadhabits.core.PreviewBuild
import com.breakingbadhabits.core.PreviewBuilds
import com.breakingbadhabits.core.ResumeSync
import com.breakingbadhabits.core.UpdateAvailability
import com.breakingbadhabits.core.UpdateCheck
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** App-wide state: is the data ready, is there an update, are there new builds to test. */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val bootstrapper: Bootstrapper,
    private val repo: HabitRepository,
    private val health: HealthConnectManager,
    private val updates: UpdateRepository,
    private val settings: SettingsRepository,
    private val installer: ApkInstaller,
    private val switcher: AppSwitcher,
    private val ynab: YnabRepository,
    private val scheduler: WorkScheduler,
) : ViewModel() {

    private val ready = CompletableDeferred<Unit>()

    private val _seed = MutableStateFlow<LabSeed?>(null)
    /** Null while loading. */
    val seed: StateFlow<LabSeed?> = _seed.asStateFlow()

    /** A production build newer than this one that you haven't waved off. */
    val updateOffer: StateFlow<UpdateOffer?> = combine(updates.status, settings.dismissedUpdate) { status, dismissed ->
        status.latest?.takeIf {
            UpdateCheck.evaluate(BuildConfig.VERSION_CODE, it.versionCode, dismissed) == UpdateAvailability.AVAILABLE
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Whether Player and Stats share one tab (Settings → Look). */
    val playerStatsCombined: StateFlow<Boolean> =
        settings.playerStatsCombined.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Whether Lift shows (Settings → Look). Null until the setting has been read. */
    val liftOn: StateFlow<Boolean?> =
        settings.liftOn.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _installing = MutableStateFlow(false)
    val installing: StateFlow<Boolean> = _installing.asStateFlow()

    private val builds = MutableStateFlow<List<PreviewBuild>>(emptyList())

    /** Lab builds you haven't looked at yet — the badge on the Settings tab and its Lab builds row. */
    val unseenBuilds: StateFlow<Int> = combine(builds, settings.lastSeenBuild) { list, seen ->
        if (AppChannel.isLab) 0 else PreviewBuilds.unseen(list, seen).size
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** In BBH Lab: the PR it's running has a newer build than the one installed. */
    val labUpdateAvailable: StateFlow<Boolean> = builds.map { list ->
        AppChannel.isLab && list.any {
            it.isCurrent && it.versionName.isNotBlank() && it.versionName != BuildConfig.VERSION_NAME
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * True when a reminder is switched on but the app has never asked to show notifications.
     * The screen then asks once; after that the choice lives in Settings.
     */
    val shouldAskForNotifications: StateFlow<Boolean> =
        combine(settings.reminders, settings.notificationsAsked) { reminders, asked ->
            reminders.anyOn && !asked
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun notificationsAsked() {
        viewModelScope.launch { settings.markNotificationsAsked() }
    }

    private var lastSync = 0L
    private var lastBuildCheck = 0L

    init {
        viewModelScope.launch {
            val seed = bootstrapper.ensure()
            runCatching { repo.renameOldMealQuestOnce() }
            runCatching { repo.switchYnabToHandOnce() }
            _seed.value = seed
            ready.complete(Unit)
            syncHealth(force = true)
        }
        viewModelScope.launch {
            // Queue the background jobs. Both calls leave an already-waiting job alone, so this
            // is safe on every start. BBH Lab keeps no data, so a background sync there would
            // only wake the real app for nothing.
            runCatching {
                if (!AppChannel.isLab) scheduler.ensureBackgroundSync()
                scheduler.applyReminders(settings.reminders.first(), replace = false)
            }
        }
        viewModelScope.launch { updates.checkProduction() }
        refreshBuilds()
    }

    /** At most every 10 minutes: unauthenticated GitHub calls are limited to 60 an hour. */
    private fun refreshBuilds() {
        val now = System.currentTimeMillis()
        if (now - lastBuildCheck < 10 * 60_000) return
        lastBuildCheck = now
        viewModelScope.launch { updates.labBuilds().onSuccess { builds.value = it } }
    }

    fun onResume() {
        repo.refreshToday()
        refreshBuilds()
        // The activity outlives many "opens" of the app, so checking only at start-up meant a
        // phone could sit on an old version for days. Every resume asks again (15-minute floor).
        viewModelScope.launch { updates.checkProduction() }
        viewModelScope.launch {
            ready.await()
            syncHealth(force = false)
            ynab.sync() // spaces itself out; does nothing without a token
        }
        lookAgain()
    }

    fun onPause() {
        followUps?.cancel()
    }

    private var followUps: Job? = null

    /**
     * A few more looks at Health Connect while the app stays open: an entry made in Cronometer a
     * moment ago can reach it after the look on the way in (core ResumeSync). Stops once no
     * open quest is waiting on it, and when the app is left; coming back starts over.
     */
    private fun lookAgain() {
        followUps?.cancel()
        followUps = viewModelScope.launch {
            ready.await()
            for (wait in ResumeSync.FOLLOW_UP_WAITS_MS) {
                delay(wait)
                val ledger = repo.state.first().ledger
                if (!ResumeSync.worthAnotherLook(ledger.day(ledger.today)?.habits.orEmpty())) return@launch
                // In a coroutine of its own, so leaving the app stops the waiting, never a read
                // half done (which would show as a sync error).
                viewModelScope.launch { syncHealth(force = true) }.join()
            }
        }
    }

    private suspend fun syncHealth(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && !ResumeSync.lookNow(now, lastSync)) return
        lastSync = now
        health.sync()
    }

    fun dismissUpdate() {
        val offer = updateOffer.value ?: return
        viewModelScope.launch { settings.dismissUpdate(offer.versionCode) }
    }

    fun installUpdate() {
        val offer = updateOffer.value ?: return
        if (_installing.value) return
        viewModelScope.launch {
            _installing.value = true
            try {
                installer.install(offer.apkAssetUrl, offer.releaseUrl)
            } finally {
                _installing.value = false
            }
        }
    }

    fun openProduction(): Boolean = switcher.openProduction()

    private val _openBuilds = MutableStateFlow(false)
    /** True when Lab was opened from the real app to pick a build: show the builds list once. */
    val openBuilds: StateFlow<Boolean> = _openBuilds.asStateFlow()
    fun requestOpenBuilds() { _openBuilds.value = true }
    fun openBuildsShown() { _openBuilds.value = false }
}
