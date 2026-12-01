package com.breakingbadhabits.app.work

import android.content.Context
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.health.BackgroundAccess
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.snapshot.Bootstrapper
import com.breakingbadhabits.app.data.usage.AppUsageRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * What the background workers need. WorkManager builds workers itself, so they reach the app's
 * singletons through this entry point (the same way SnapshotProvider does) rather than by
 * constructor injection.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkerDeps {
    fun bootstrapper(): Bootstrapper
    fun habits(): HabitRepository
    fun health(): HealthConnectManager
    fun ynab(): YnabRepository
    fun settings(): SettingsRepository
    fun scheduler(): WorkScheduler
    fun appUsage(): AppUsageRepository
}

fun workerDeps(context: Context): WorkerDeps =
    EntryPointAccessors.fromApplication(context.applicationContext, WorkerDeps::class.java)

/**
 * Bring the measured data up to date from a worker. Health Connect is read only when the owner
 * has granted background access; without it a background read is refused, so it is not tried.
 * YNAB spaces its own checks out and does nothing without a token. Time in watched apps is read
 * when usage access is on, and skipped quietly when it isn't.
 */
suspend fun WorkerDeps.refreshMeasuredData(days: Long = 3) {
    bootstrapper().ensure()
    if (health().refreshBackgroundAccess() == BackgroundAccess.GRANTED) {
        runCatching { health().sync(days = days) }
    }
    runCatching { ynab().sync() }
    runCatching { appUsage().sync() }
}
