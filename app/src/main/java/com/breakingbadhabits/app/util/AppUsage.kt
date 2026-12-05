package com.breakingbadhabits.app.util

import com.breakingbadhabits.app.util.GameClock
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import java.time.LocalDate
import java.time.ZoneId

/**
 * How long another app was on screen on a day, from Android's usage stats. Used only for the
 * "open the app first" gate on a quest (core AppGate): asked when the quest is tapped, never
 * stored, never sent anywhere.
 *
 * Needs "Usage access", which the owner grants by hand in Android's settings ([openSettings]).
 */
object AppUsage {
    /** Whether Usage access is granted to this app. */
    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Android's Usage access screen, where the owner turns it on for this app. */
    fun openSettings(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /**
     * Milliseconds [packages] spent in the foreground on [date] (up to now for today), or null
     * when Usage access isn't granted: the gate then never blocks.
     */
    fun foregroundMs(context: Context, packages: Set<String>, date: LocalDate): Long? {
        if (!hasAccess(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        // The day as the game counts it: from the day-end hour to the same hour next day.
        val start = GameClock.startOf(date).atZone(zone).toInstant().toEpochMilli()
        val end = minOf(GameClock.startOf(date.plusDays(1)).atZone(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
        if (end <= start) return 0
        val events = runCatching { usm.queryEvents(start, end) }.getOrNull() ?: return 0
        val event = UsageEvents.Event()
        var total = 0L
        // Per package: when its screen came to the front, if it's still there.
        val since = HashMap<String, Long>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (pkg !in packages) continue
            when (event.eventType) {
                // Same values as ACTIVITY_RESUMED / ACTIVITY_PAUSED on newer Androids.
                @Suppress("DEPRECATION") UsageEvents.Event.MOVE_TO_FOREGROUND -> since[pkg] = event.timeStamp
                @Suppress("DEPRECATION") UsageEvents.Event.MOVE_TO_BACKGROUND ->
                    since.remove(pkg)?.let { total += event.timeStamp - it }
            }
        }
        // Still open (or open since before the day ended): count up to the end.
        since.values.forEach { total += end - it }
        return total
    }
}
