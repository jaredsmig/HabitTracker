package com.breakingbadhabits.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * The hourly background sync: Health Connect (if background access was granted) and YNAB (if
 * connected). It only reads, and every failure is quiet. A sync that can't run leaves the last
 * good numbers in place, and the next hour tries again.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { workerDeps(applicationContext).refreshMeasuredData() }
        return Result.success()
    }
}
