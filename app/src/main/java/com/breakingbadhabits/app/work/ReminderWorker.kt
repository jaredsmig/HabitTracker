package com.breakingbadhabits.app.work

import com.breakingbadhabits.app.util.GameClock
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.data.settings.ReminderSettings
import com.breakingbadhabits.core.Reminders
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * One reminder firing.
 *
 *  - Nudge (the morning slot): looks every half hour through the day for one quest worth naming
 *    (late against its usual time, or a streak at risk) and sends at most one a day. It reads
 *    the local data first and only refreshes Health Connect and YNAB when there is a candidate,
 *    so a quest they've already completed isn't named.
 *  - Evening: refreshes, then warns about the heat at stake if anything is still open.
 *
 * Each firing queues the next one.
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

        when (kind) {
            ReminderKind.MORNING -> nudge(deps, settings)
            ReminderKind.EVENING -> {
                runCatching {
                    deps.refreshMeasuredData()
                    // This process may have been alive since yesterday; make "today" today.
                    deps.habits().refreshToday()
                    val state = deps.habits().state.first()
                    val card = Reminders.eveningCard(state.ledger, state.replay)
                    val style = deps.settings().notificationStyle.first()
                    if (card != null) Notifier.show(applicationContext, kind, card, style)
                }
                deps.scheduler().scheduleNext(kind, settings)
            }
        }
        return Result.success()
    }

    private suspend fun nudge(deps: WorkerDeps, settings: ReminderSettings) {
        val today = GameClock.today()
        var sent = runCatching { deps.settings().nudgeSentOn.first() == today }.getOrDefault(false)
        if (!sent) runCatching {
            val now = LocalTime.now().let { it.hour * 60 + it.minute }
            val manualOrder = runCatching { deps.settings().manualOrder.first() }.getOrDefault(false)
            fun pick(state: GameState) = Reminders.nudge(
                state.ledger, state.usualTimes, now, settings.morningMinutes, settings.eveningMinutes, manualOrder,
            )
            deps.bootstrapper().ensure()
            deps.habits().refreshToday()
            // Only go to the network when there's someone to name.
            if (pick(deps.habits().state.first()) != null) {
                deps.refreshMeasuredData()
                deps.habits().refreshToday()
                val card = pick(deps.habits().state.first())
                if (card != null) {
                    val style = deps.settings().notificationStyle.first()
                    Notifier.show(applicationContext, ReminderKind.MORNING, card, style)
                    deps.settings().setNudgeSentOn(today)
                    sent = true
                }
            }
        }
        deps.scheduler().scheduleNudgeAt(
            Reminders.nudgeNextCheck(LocalDateTime.now(), settings.morningMinutes, settings.eveningMinutes, sent),
        )
    }

    companion object {
        const val KEY_KIND = "kind"
    }
}
