package com.breakingbadhabits.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.breakingbadhabits.app.data.settings.ReminderSettings
import com.breakingbadhabits.core.Reminders
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class ReminderKind(val workName: String, val notificationId: Int) {
    MORNING("reminder-morning", 1001),
    EVENING("reminder-evening", 1002),
}

/**
 * Queues the background work with WorkManager, which keeps it across reboots.
 *
 *  - Background sync: hourly, so auto-complete quests and targets fill in with the app closed.
 *  - Reminders: each is a one-off job delayed until its time of day; when it runs it queues the
 *    next day's. Timing is inexact by design (no exact-alarm permission): Android may deliver a
 *    reminder late while the phone is dozing.
 */
@Singleton
class WorkScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val work get() = WorkManager.getInstance(context)

    /** Safe to call on every app start: an already-queued job is left alone. */
    fun ensureBackgroundSync() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(SYNC_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        work.enqueueUniquePeriodicWork(SYNC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /**
     * Queue (or cancel) both reminders to match [settings].
     *
     * @param replace true after a settings change, so a new time takes effect at once. False on
     *   app start, where replacing would needlessly restart a job that is already waiting.
     */
    fun applyReminders(settings: ReminderSettings, replace: Boolean) {
        val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        schedule(ReminderKind.MORNING, settings.morningOn, settings.morningMinutes, policy)
        schedule(ReminderKind.EVENING, settings.eveningOn, settings.eveningMinutes, policy)
    }

    /**
     * Called by a reminder as it finishes, to queue tomorrow's. APPEND_OR_REPLACE chains the new
     * job after the one still running, where REPLACE would cancel the caller itself.
     */
    fun scheduleNext(kind: ReminderKind, settings: ReminderSettings) {
        when (kind) {
            ReminderKind.MORNING ->
                if (settings.morningOn) schedule(kind, true, settings.morningMinutes, ExistingWorkPolicy.APPEND_OR_REPLACE)
            ReminderKind.EVENING ->
                if (settings.eveningOn) schedule(kind, true, settings.eveningMinutes, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
    }

    private fun schedule(kind: ReminderKind, on: Boolean, minutesOfDay: Int, policy: ExistingWorkPolicy) {
        if (!on) {
            work.cancelUniqueWork(kind.workName)
            return
        }
        val delay = Reminders.delayMillis(LocalDateTime.now(), minutesOfDay)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReminderWorker.KEY_KIND to kind.name))
            .build()
        work.enqueueUniqueWork(kind.workName, policy, request)
    }

    private companion object {
        const val SYNC_WORK = "background-sync"
        const val SYNC_INTERVAL_MINUTES = 60L
    }
}
