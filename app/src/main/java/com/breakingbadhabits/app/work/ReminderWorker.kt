package com.breakingbadhabits.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.breakingbadhabits.core.Reminders
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * One reminder firing. It refreshes the measured data first, so a quest that Health Connect or
 * YNAB has already completed isn't nagged about, decides from today's ledger whether there is
 * anything to say, and then queues tomorrow's reminder.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val kind = ReminderKind.entries.firstOrNull { it.name == inputData.getString(KEY_KIND) }
            ?: return Result.success()
        val deps = workerDeps(applicationContext)
        val settings = runCatching { deps.settings().reminders.first() }.getOrNull() ?: return Result.success()
        val on = when (kind) {
            ReminderKind.MORNING -> settings.morningOn
            ReminderKind.EVENING -> settings.eveningOn
        }
        if (!on) return Result.success() // switched off since this was queued: let the chain end

        runCatching {
            deps.refreshMeasuredData()
            // This process may have been alive since yesterday; make "today" today.
            deps.habits().refreshToday()
            val ledger = deps.habits().state.first().ledger
            val card = when (kind) {
                ReminderKind.MORNING -> Reminders.morningCard(ledger.day(LocalDate.now()))
                ReminderKind.EVENING -> Reminders.eveningCard(ledger)
            }
            val style = deps.settings().notificationStyle.first()
            if (card != null) Notifier.show(applicationContext, kind, card, style)
        }

        deps.scheduler().scheduleNext(kind, settings)
        return Result.success()
    }

    companion object {
        const val KEY_KIND = "kind"
    }
}
