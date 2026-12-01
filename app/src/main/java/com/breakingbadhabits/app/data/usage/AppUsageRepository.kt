package com.breakingbadhabits.app.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.breakingbadhabits.app.data.db.AppTimeDayEntity
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.toHabit
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.KnownLinks
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Time spent in other apps, for "Time in an app" quests (core AutoRule.AppTime). Android's usage
 * access gives each app's time on screen; only the apps a quest watches are ever looked at or
 * kept, one number per app per day. Nothing here is logged or sent anywhere.
 *
 * Without usage access nothing is read and nothing is written: those days simply have no number,
 * the same as a day Health Connect sent nothing (see core AutoSource.APP_TIME).
 */
@Singleton
class AppUsageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: BbhDatabase,
) {
    private val _granted = MutableStateFlow(hasAccess())

    /** Whether the owner has turned on usage access for this app. Re-checked on every [sync]. */
    val granted: StateFlow<Boolean> = _granted.asStateFlow()

    fun refreshAccess(): Boolean = hasAccess().also { _granted.value = it }

    private fun hasAccess(): Boolean = runCatching {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** Opens Android's usage access screen (on this app's own row where the phone supports it). */
    fun openAccessSettings(from: Context) {
        val own = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
        val list = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        listOf(own, list).firstOrNull { intent ->
            runCatching {
                from.startActivity(if (from is android.app.Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        }
    }

    /**
     * Read today's and yesterday's minutes for every app a quest watches and store them.
     * Yesterday is read again so a day's last stretch is caught even if the app last looked
     * before midnight. A stored number never goes down: Android can drop old detail, and a
     * smaller later reading must not undo a quest that was done.
     */
    suspend fun sync() = withContext(Dispatchers.IO) {
        if (!refreshAccess()) return@withContext
        val watched = db.habits().all().asSequence().filter { !it.archived }.map { it.toHabit().autoRule }
            .filterIsInstance<AutoRule.AppTime>().map { it.packageName }.toSet()
        if (watched.isEmpty()) return@withContext
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return@withContext
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = System.currentTimeMillis()
        val rows = ArrayList<AppTimeDayEntity>()
        for (date in listOf(today.minusDays(1), today)) {
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = minOf(date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), now)
            // Pianote has gone by two ids: time in either counts for the one the quest names.
            val ids = watched.associateWith { listOf(it) + KnownLinks.alsoTry(it) }
            val ms = runCatching { foregroundMs(usm, start, end, ids.values.flatten().toSet()) }.getOrNull() ?: continue
            val before = db.appTimeDays().on(date.toString()).associateBy { it.packageName }
            ids.forEach { (pkg, all) ->
                val minutes = (all.sumOf { ms[it] ?: 0L } / 60_000L).toInt()
                val kept = maxOf(minutes, before[pkg]?.minutes ?: 0)
                rows += AppTimeDayEntity(date.toString(), pkg, kept, now)
            }
        }
        if (rows.isNotEmpty()) db.appTimeDays().upsertAll(rows)
    }

    /**
     * Foreground time per package between [start] and [end], from the event stream: an app is
     * on screen from its first activity resuming until its last one pauses, the screen goes off,
     * or the phone shuts down. Only [packages] are counted; every other event is passed over.
     */
    private fun foregroundMs(usm: UsageStatsManager, start: Long, end: Long, packages: Set<String>): Map<String, Long> {
        val events = usm.queryEvents(start, end) ?: return emptyMap()
        val total = HashMap<String, Long>()
        val since = HashMap<String, Long>()
        val open = HashMap<String, MutableSet<String>>()
        val seen = HashSet<String>()
        val e = UsageEvents.Event()

        fun close(pkg: String, at: Long) {
            val from = since.remove(pkg) ?: return
            open.remove(pkg)
            total[pkg] = (total[pkg] ?: 0L) + (at - from).coerceAtLeast(0L)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val at = e.timeStamp
            when (e.eventType) {
                RESUMED -> {
                    val pkg = e.packageName ?: continue
                    if (pkg !in packages) continue
                    seen += pkg
                    if (pkg !in since) since[pkg] = at
                    open.getOrPut(pkg) { HashSet() } += e.className.orEmpty()
                }
                PAUSED, STOPPED -> {
                    val pkg = e.packageName ?: continue
                    if (pkg !in packages) continue
                    if (pkg !in seen) {
                        // Already on screen at the window's start (open across midnight).
                        seen += pkg
                        if (e.eventType == PAUSED) total[pkg] = (total[pkg] ?: 0L) + (at - start).coerceAtLeast(0L)
                        continue
                    }
                    val classes = open[pkg] ?: continue
                    classes -= e.className.orEmpty()
                    if (classes.isEmpty()) close(pkg, at)
                }
                SCREEN_OFF, SHUTDOWN -> since.keys.toList().forEach { close(it, at) }
            }
        }
        // Still on screen now.
        since.keys.toList().forEach { close(it, end) }
        return total
    }

    private companion object {
        // UsageEvents.Event types, by value: the named constants arrived in different API levels.
        const val RESUMED = 1 // ACTIVITY_RESUMED (was MOVE_TO_FOREGROUND)
        const val PAUSED = 2 // ACTIVITY_PAUSED (was MOVE_TO_BACKGROUND)
        const val SCREEN_OFF = 16 // SCREEN_NON_INTERACTIVE
        const val STOPPED = 23 // ACTIVITY_STOPPED
        const val SHUTDOWN = 26 // DEVICE_SHUTDOWN
    }
}
