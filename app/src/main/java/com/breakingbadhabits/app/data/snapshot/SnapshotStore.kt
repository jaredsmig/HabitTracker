package com.breakingbadhabits.app.data.snapshot

import com.breakingbadhabits.core.Milestones
import com.breakingbadhabits.app.data.db.MilestoneEntity
import androidx.room.withTransaction
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.core.CoachSetup
import com.breakingbadhabits.core.Difficulty
import com.breakingbadhabits.core.Target
import kotlinx.coroutines.flow.first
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
        dayLimits = db.dayLimits().all(),
        typedWeights = db.typedWeights().all(),
        rewardsResized = true,
        pausedDays = settings.pausedDays.first().map { it.toString() }.sorted(),
        // The old field too, so an older build reading this still gets the nearest style.
        penaltyStyle = if (settings.difficulty.first() == Difficulty.KNOCKS) "CLASSIC" else "FORGIVING",
        difficulty = settings.difficulty.first().name,
        milestones = db.milestones().all(),
        milestoneEntries = db.milestoneEntries().all(),
        targets = Target.encode(settings.targets.first()),
        exercises = db.lift().allExercises(),
        routines = db.lift().allRoutines(),
        routineExercises = db.lift().allRoutineExercises(),
        workouts = db.lift().allWorkouts(),
        workoutSets = db.lift().allSets(),
        manualOrder = settings.manualOrder.first(),
        dayEndHour = settings.dayEndHour.first(),
        coach = settings.coachSetup.first()?.encode(),
    )

    /** Replace everything with [snap]. All or nothing. */
    suspend fun replaceAll(snap: Snapshot) {
        db.withTransaction {
            db.checkins().deleteAll()
            db.healthDays().deleteAll()
            db.dayMarks().deleteAll()
            db.budgetDays().deleteAll()
            db.dayLimits().deleteAll()
            db.typedWeights().deleteAll()
            db.milestoneEntries().deleteAll()
            db.milestones().deleteAll()
            db.habits().deleteAll()
            db.habits().insertAll(snap.habits)
            db.checkins().upsertAll(snap.checkins)
            db.healthDays().upsertAll(snap.healthDays)
            db.dayMarks().upsertAll(snap.marks)
            db.budgetDays().upsertAll(snap.budgetDays)
            db.dayLimits().upsertAll(snap.dayLimits)
            db.typedWeights().upsertAll(snap.typedWeights)
            // An older snapshot or backup still has the old, bigger rewards: resize them once.
            db.milestones().insertAll(if (snap.rewardsResized) snap.milestones else snap.milestones.map { it.resized() })
            db.milestoneEntries().upsertAll(snap.milestoneEntries)
            // The Lift tab. The built-in exercises come back on their own when it opens.
            db.lift().deleteAllSets()
            db.lift().deleteAllWorkouts()
            db.lift().deleteAllRoutineExercises()
            db.lift().deleteAllRoutines()
            db.lift().deleteAllExercises()
            db.lift().upsertExercises(snap.exercises)
            db.lift().insertRoutines(snap.routines)
            db.lift().upsertRoutineExercises(snap.routineExercises)
            db.lift().insertWorkouts(snap.workouts)
            db.lift().insertSets(snap.workoutSets)
        }
        snap.trackingSince?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { settings.setTrackingSince(it) }
        settings.setPausedDays(snap.pausedDays.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet())
        // The tier, or for an older snapshot its penalty style mapped; with neither, whatever is
        // set here stays.
        (Difficulty.of(snap.difficulty) ?: snap.penaltyStyle?.let { Difficulty.fromPenaltyStyle(it) })
            ?.let { settings.setDifficulty(it) }
        snap.targets?.let { settings.setTargets(Target.decode(it)) }
        snap.manualOrder?.let { settings.setManualOrder(it) }
        snap.dayEndHour?.let { settings.setDayEndHour(it) }
        CoachSetup.decode(snap.coach)?.let { settings.setCoachSetup(it) }
    }

    fun encode(snap: Snapshot): String = SnapshotProvider.json.encodeToString(Snapshot.serializer(), snap)

    fun decode(text: String): Snapshot = SnapshotProvider.json.decodeFromString(Snapshot.serializer(), text)
}

/** This milestone's saved reward on the current rule (see core Milestones.resized). */
private fun MilestoneEntity.resized(): MilestoneEntity {
    val start = runCatching { LocalDate.parse(startDate) }.getOrNull() ?: return this
    val due = runCatching { LocalDate.parse(dueDate) }.getOrNull() ?: return this
    return copy(rewardXp = Milestones.resized(rewardXp, start, due, extended = extendedFrom != null))
}
