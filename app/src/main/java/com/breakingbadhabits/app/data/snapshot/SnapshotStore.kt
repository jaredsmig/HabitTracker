package com.breakingbadhabits.app.data.snapshot

import androidx.room.withTransaction
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.settings.SettingsRepository
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * All progress in and out as one [Snapshot]: what BBH Lab copies at launch, and what the
 * export/import backup buttons write and read.
 */
@Singleton
class SnapshotStore @Inject constructor(
    private val db: BbhDatabase,
    private val settings: SettingsRepository,
) {
    suspend fun build(): Snapshot = Snapshot(
        trackingSince = settings.trackingSinceOrNull()?.toString(),
        habits = db.habits().all(),
        checkins = db.checkins().all(),
        healthDays = db.healthDays().all(),
        marks = db.dayMarks().all(),
        budgetDays = db.budgetDays().all(),
        milestones = db.milestones().all(),
        milestoneEntries = db.milestoneEntries().all(),
    )

    /** Replace everything with [snap]. All or nothing. */
    suspend fun replaceAll(snap: Snapshot) {
        db.withTransaction {
            db.checkins().deleteAll()
            db.healthDays().deleteAll()
            db.dayMarks().deleteAll()
            db.budgetDays().deleteAll()
            db.milestoneEntries().deleteAll()
            db.milestones().deleteAll()
            db.habits().deleteAll()
            db.habits().insertAll(snap.habits)
            db.checkins().upsertAll(snap.checkins)
            db.healthDays().upsertAll(snap.healthDays)
            db.dayMarks().upsertAll(snap.marks)
            db.budgetDays().upsertAll(snap.budgetDays)
            db.milestones().insertAll(snap.milestones)
            db.milestoneEntries().upsertAll(snap.milestoneEntries)
        }
        snap.trackingSince?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { settings.setTrackingSince(it) }
    }

    fun encode(snap: Snapshot): String = SnapshotProvider.json.encodeToString(Snapshot.serializer(), snap)

    fun decode(text: String): Snapshot = SnapshotProvider.json.decodeFromString(Snapshot.serializer(), text)
}
