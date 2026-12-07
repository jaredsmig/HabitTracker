package com.breakingbadhabits.app.ui.milestones

import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.util.GameClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.MilestoneRepository
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.MilestoneEntry
import com.breakingbadhabits.core.MilestoneState
import com.breakingbadhabits.core.MilestoneStatus
import com.breakingbadhabits.core.Milestones
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Milestones in the order they're worth looking at: open ones by due date, then closed ones. */
fun List<MilestoneStatus>.forDisplay(): List<MilestoneStatus> = sortedWith(
    compareBy<MilestoneStatus> {
        when (it.state) {
            MilestoneState.OPEN -> 0
            MilestoneState.UPCOMING -> 1
            MilestoneState.MISSED -> 2
            MilestoneState.REACHED -> 3
        }
    }.thenBy { it.milestone.dueDate }
)

@HiltViewModel
class MilestonesViewModel @Inject constructor(
    repo: HabitRepository,
) : ViewModel() {
    /** Null while loading. */
    val milestones: StateFlow<List<MilestoneStatus>?> = repo.state
        .map { it.ledger.milestones.forDisplay() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

data class MilestoneDetailUi(
    val loaded: Boolean = false,
    val status: MilestoneStatus? = null,
    /** The quest a quest-based milestone counts, if it still exists. */
    val quest: Habit? = null,
    val entries: List<MilestoneEntry> = emptyList(),
    /** True once a follow-on milestone exists, so the extend offer isn't shown twice. */
    val extended: Boolean = false,
)

@HiltViewModel
class MilestoneDetailViewModel @Inject constructor(
    repo: HabitRepository,
    private val milestones: MilestoneRepository,
    private val settings: SettingsRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    /** The chart's view: the latest numbers (true) or the whole goal. Kept between visits. */
    val chartRecent: StateFlow<Boolean> = settings.milestoneChartRecent
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setChartRecent(recent: Boolean) {
        viewModelScope.launch { settings.setMilestoneChartRecent(recent) }
    }

    private val id: Long = handle.get<Long>("id") ?: 0L

    val ui: StateFlow<MilestoneDetailUi> = combine(repo.state, milestones.entries(id)) { game, entries ->
        val status = game.ledger.milestones.firstOrNull { it.milestone.id == id }
        MilestoneDetailUi(
            loaded = true,
            status = status,
            quest = status?.milestone?.habitId?.let { hid -> game.habits.firstOrNull { it.id == hid } },
            entries = entries,
            extended = game.ledger.milestones.any { it.milestone.extendedFrom == id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MilestoneDetailUi())

    fun addEntry(value: Double) {
        viewModelScope.launch { milestones.setEntry(id, GameClock.today(), value) }
    }

    fun removeEntry(entry: MilestoneEntry) {
        viewModelScope.launch { milestones.setEntry(id, entry.date, null) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            milestones.delete(id)
            onDone()
        }
    }

    /** The date passed: make a new milestone for the rest, due on [newDue]. */
    fun extend(newDue: LocalDate, onCreated: (Long) -> Unit) {
        val missed = ui.value.status ?: return
        viewModelScope.launch {
            onCreated(milestones.save(Milestones.extend(missed, GameClock.today(), newDue)))
        }
    }
}
