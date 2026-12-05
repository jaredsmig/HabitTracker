package com.breakingbadhabits.app.data.snapshot

import com.breakingbadhabits.app.util.GameClock
import android.content.Context
import android.net.Uri
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.BuildConfig
import androidx.room.withTransaction
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.CheckinEntity
import com.breakingbadhabits.app.data.db.toEntity
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.core.DayEnd
import com.breakingbadhabits.core.StarterHabits
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Where Lab's data came from, for the banner. */
enum class LabSeed { REAL_PROGRESS, STARTER_LIST, NOT_LAB }

/**
 * Gets the database ready before the first screen reads it.
 *
 *  - Real app, first launch: your Finch list goes in, and today becomes day one.
 *  - BBH Lab, every launch: the database is in memory, so it starts empty. Your real progress is
 *    copied in from the real app; if that isn't installed (or is too old to answer), the starter
 *    list is used instead. Either way nothing outlives the process.
 */
@Singleton
class Bootstrapper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: BbhDatabase,
    private val settings: SettingsRepository,
    private val store: SnapshotStore,
) {
    private val lock = Mutex()
    @Volatile private var done: LabSeed? = null

    suspend fun ensure(): LabSeed = lock.withLock {
        done?.let { return it }
        val result = withContext(Dispatchers.IO) {
            if (db.habits().count() > 0) return@withContext if (AppChannel.isLab) LabSeed.REAL_PROGRESS else LabSeed.NOT_LAB
            if (AppChannel.isLab && importFromRealApp()) return@withContext LabSeed.REAL_PROGRESS
            val today = GameClock.today()
            db.habits().insertAll(StarterHabits.list(today).map { it.toEntity() })
            if (settings.trackingSinceOrNull() == null) settings.setTrackingSince(today)
            if (AppChannel.isLab) LabSeed.STARTER_LIST else LabSeed.NOT_LAB
        }
        runCatching { moveLateTapsOnce() }
        done = result
        result
    }

    /**
     * Once: the night the day moved to 4am (Dec 4 into Dec 5, 2026), check-ins the older app
     * filed under Dec 5 because they were tapped after midnight go back to Dec 4, where the new
     * rule puts them. Only that one date: older history stays as it is, and later late-night
     * taps are already filed under the right day.
     */
    private suspend fun moveLateTapsOnce() = withContext(Dispatchers.IO) {
        if (settings.lateTapsMoved()) return@withContext
        val hour = settings.dayEndHour.first()
        val taps = db.checkins().all().mapNotNull { c ->
            runCatching { LocalDate.parse(c.date) }.getOrNull()
                ?.takeIf { it == SWITCH_NIGHT || it == SWITCH_NIGHT.plusDays(1) }
                ?.let { DayEnd.Tap(c.habitId, it, c.count, c.doneAtMinute) }
        }
        val moves = DayEnd.carryBack(taps, hour, since = SWITCH_NIGHT.plusDays(1))
        if (!moves.isEmpty) db.withTransaction {
            moves.remove.forEach { (habit, date) -> db.checkins().delete(habit, date.toString()) }
            db.checkins().upsertAll(moves.write.map { CheckinEntity(it.habitId, it.date.toString(), it.count, it.minute) })
        }
        settings.markLateTapsMoved()
    }

    private suspend fun importFromRealApp(): Boolean = runCatching {
        val uri = Uri.parse("content://" + SnapshotProvider.authorityFor(BuildConfig.PRODUCTION_PACKAGE))
        val bundle = context.contentResolver.call(uri, SnapshotProvider.METHOD, null, null) ?: return false
        val json = bundle.getString(SnapshotProvider.KEY_JSON) ?: return false
        val snap = store.decode(json)
        if (snap.habits.isEmpty()) return false
        store.replaceAll(snap)
        true
    }.getOrDefault(false)
}

/** The last day that ended at midnight: its after-midnight taps were filed under the next date. */
private val SWITCH_NIGHT: LocalDate = LocalDate.of(2026, 12, 4)
