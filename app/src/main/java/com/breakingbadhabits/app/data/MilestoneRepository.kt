package com.breakingbadhabits.app.data

import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.MilestoneEntryEntity
import com.breakingbadhabits.app.data.db.toEntity
import com.breakingbadhabits.app.data.db.toEntry
import com.breakingbadhabits.app.data.db.toMilestone
import com.breakingbadhabits.core.Milestone
import com.breakingbadhabits.core.MilestoneEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes for milestones. Only the goal and any hand-entered numbers are stored; where a
 * milestone stands and what it has paid come out of the Ledger replay (HabitRepository.state).
 */
@Singleton
class MilestoneRepository @Inject constructor(
    private val db: BbhDatabase,
) {
    suspend fun byId(id: Long): Milestone? = db.milestones().byId(id)?.toMilestone()

    /** Insert when the id is 0, else update. Returns the row's id. */
    suspend fun save(milestone: Milestone): Long =
        if (milestone.id == 0L) {
            db.milestones().insert(milestone.toEntity())
        } else {
            db.milestones().update(milestone.toEntity())
            milestone.id
        }

    /** Removes the goal and its entries. Anything it paid goes with it, since XP is re-derived. */
    suspend fun delete(id: Long) {
        db.milestoneEntries().deleteFor(id)
        db.milestones().delete(id)
    }

    fun entries(milestoneId: Long): Flow<List<MilestoneEntry>> =
        db.milestoneEntries().observeAll().map { rows ->
            rows.filter { it.milestoneId == milestoneId }.map { it.toEntry() }.sortedByDescending { it.date }
        }

    /** Record the number for a day; null removes that day's entry. */
    suspend fun setEntry(milestoneId: Long, date: LocalDate, value: Double?) {
        if (value == null) db.milestoneEntries().delete(milestoneId, date.toString())
        else db.milestoneEntries().upsert(MilestoneEntryEntity(milestoneId, date.toString(), value))
    }
}
