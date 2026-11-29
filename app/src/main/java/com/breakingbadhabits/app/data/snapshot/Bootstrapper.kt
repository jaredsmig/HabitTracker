package com.breakingbadhabits.app.data.snapshot

import android.content.Context
import android.net.Uri
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.toEntity
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.core.StarterHabits
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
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
) {
    private val lock = Mutex()
    @Volatile private var done: LabSeed? = null

    suspend fun ensure(): LabSeed = lock.withLock {
        done?.let { return it }
        val result = withContext(Dispatchers.IO) {
            if (db.habits().count() > 0) return@withContext if (AppChannel.isLab) LabSeed.REAL_PROGRESS else LabSeed.NOT_LAB
            if (AppChannel.isLab && importFromRealApp()) return@withContext LabSeed.REAL_PROGRESS
            val today = LocalDate.now()
            db.habits().insertAll(StarterHabits.list(today).map { it.toEntity() })
            if (settings.trackingSinceOrNull() == null) settings.setTrackingSince(today)
            if (AppChannel.isLab) LabSeed.STARTER_LIST else LabSeed.NOT_LAB
        }
        done = result
        result
    }

    private suspend fun importFromRealApp(): Boolean = runCatching {
        val uri = Uri.parse("content://" + SnapshotProvider.authorityFor(BuildConfig.PRODUCTION_PACKAGE))
        val bundle = context.contentResolver.call(uri, SnapshotProvider.METHOD, null, null) ?: return false
        val json = bundle.getString(SnapshotProvider.KEY_JSON) ?: return false
        val snap = SnapshotProvider.json.decodeFromString(Snapshot.serializer(), json)
        if (snap.habits.isEmpty()) return false
        db.habits().insertAll(snap.habits)
        db.checkins().upsertAll(snap.checkins)
        db.healthDays().upsertAll(snap.healthDays)
        snap.trackingSince?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { settings.setTrackingSince(it) }
        true
    }.getOrDefault(false)
}
