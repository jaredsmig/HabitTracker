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
import com.breakingbadhabits.core.UpdateAvailability
import com.breakingbadhabits.core.UpdateCheck
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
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

    private val _offer = MutableStateFlow<UpdateOffer?>(null)
    val updateOffer: StateFlow<UpdateOffer?> = _offer.asStateFlow()

    private val _installing = MutableStateFlow(false)
    val installing: StateFlow<Boolean> = _installing.asStateFlow()

    private val builds = MutableStateFlow<List<PreviewBuild>>(emptyList())

    /** Lab builds you haven't looked at yet — the badge on the Lab tab. */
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
            _seed.value = bootstrapper.ensure()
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
        viewModelScope.launch { checkForUpdate() }
        refreshBuilds()
    }

    /** At most every couple of minutes: unauthenticated GitHub calls are limited per hour. */
    private fun refreshBuilds() {
        val now = System.currentTimeMillis()
        if (now - lastBuildCheck < 120_000) return
        lastBuildCheck = now
        viewModelScope.launch { updates.labBuilds().onSuccess { builds.value = it } }
    }

    fun onResume() {
        repo.refreshToday()
        refreshBuilds()
        viewModelScope.launch {
            ready.await()
            syncHealth(force = false)
            ynab.sync() // spaces itself out; does nothing without a token
        }
    }

    private suspend fun syncHealth(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSync < 60_000) return
        lastSync = now
        health.sync()
    }

    private suspend fun checkForUpdate() {
        val latest = updates.latestProduction() ?: return
        val dismissed = runCatching { settings.dismissedUpdate.first() }.getOrDefault(0)
        val availability = UpdateCheck.evaluate(BuildConfig.VERSION_CODE, latest.versionCode, dismissed)
        _offer.value = latest.takeIf { availability == UpdateAvailability.AVAILABLE }
    }

    fun dismissUpdate() {
        val offer = _offer.value ?: return
        viewModelScope.launch {
            settings.dismissUpdate(offer.versionCode)
            _offer.value = null
        }
    }

    fun installUpdate() {
        val offer = _offer.value ?: return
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
}
