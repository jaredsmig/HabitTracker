package com.breakingbadhabits.app.data.sync

import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.budget.YnabState
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.health.SyncReport
import com.breakingbadhabits.app.data.usage.AppUsageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** When each automatic source last answered, and what a sync started by hand is doing now. */
data class SyncStatus(
    val healthAt: Long? = null,
    val healthError: String? = null,
    val ynabConnected: Boolean = false,
    val ynabAt: Long? = null,
    val ynabError: String? = null,
    val busy: Boolean = false,
    /** What a sync started by hand is doing right now ("Reading Health Connect…"), or null. */
    val phase: String? = null,
    /** The last Health Connect sync in full: which kinds of data are allowed and found. */
    val report: SyncReport? = null,
    val ynab: YnabState = YnabState(),
) {
    /** The oldest of the connected sources' last answers: "synced 3m ago" is true of all of them. Null if any never answered. */
    val oldestAt: Long?
        get() {
            val times = listOf(healthAt) + if (ynabConnected) listOf(ynabAt) else emptyList()
            return if (times.any { it == null }) null else times.filterNotNull().minOrNull()
        }

    val error: String? get() = ynabError ?: healthError
}

/**
 * The one "Sync now": Health Connect, then YNAB, then the quests. Today, Vitals and Settings all
 * start it from here and show the same status, so there is one sync in flight at a time. It runs
 * in its own scope, so leaving the screen that started it doesn't cut it short.
 */
@Singleton
class SyncCenter @Inject constructor(
    private val health: HealthConnectManager,
    private val ynab: YnabRepository,
    private val repo: HabitRepository,
    private val appUsage: AppUsageRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Null when idle; otherwise the step a sync started by hand is on. */
    private val phase = MutableStateFlow<String?>(null)

    val status: Flow<SyncStatus> = combine(health.report, health.lastError, ynab.state, phase) { report, hErr, y, step ->
        SyncStatus(
            healthAt = report?.at, healthError = hErr ?: report?.error,
            ynabConnected = y.connected, ynabAt = y.checkedAt, ynabError = y.error,
            busy = step != null || y.busy,
            phase = step ?: if (y.busy) "Asking YNAB…" else null,
            report = report, ynab = y,
        )
    }

    /** Pull fresh data from Health Connect and YNAB now. Automatic quests update themselves from it. */
    fun syncNow() {
        if (!phase.compareAndSet(null, "Reading Health Connect…")) return
        scope.launch {
            try {
                runCatching { health.sync() }
                if (ynab.state.value.connected) {
                    phase.value = "Asking YNAB…"
                    runCatching { ynab.sync(force = true) }
                }
                runCatching { appUsage.sync() }
                phase.value = "Updating quests…"
                repo.refreshToday()
            } finally {
                phase.value = null
            }
        }
    }
}
