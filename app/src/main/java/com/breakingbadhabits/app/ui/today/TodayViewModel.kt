package com.breakingbadhabits.app.ui.today

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.budget.YnabState
import com.breakingbadhabits.app.data.health.SyncReport
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.util.Links
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.MilestoneEvent
import com.breakingbadhabits.core.Rank
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class TodayUi(
    val game: GameState? = null,
    val date: LocalDate = LocalDate.now(),
    val rows: List<HabitDay> = emptyList(),
    /** Every row for the day, finished ones included even while they're hidden: the detail view reads these. */
    val allRows: List<HabitDay> = emptyList(),
    val hideCompleted: Boolean = false,
    /** Finished quests left out of [rows] because they're hidden. */
    val hiddenDone: Int = 0,
    /** Counts for the header, taken before hiding anything. */
    val doneCount: Int = 0,
    val dueCount: Int = 0,
    /** Habit id → what its automatic rule sees right now ("6,212 of 8,000 steps"). */
    val autoStatus: Map<Long, String> = emptyMap(),
)

/** When each automatic source last answered, for the line above the quest list. */
data class SyncStatus(
    val healthAt: Long? = null,
    val healthError: String? = null,
    val ynabConnected: Boolean = false,
    val ynabAt: Long? = null,
    val ynabError: String? = null,
    val busy: Boolean = false,
    /** What a sync started here is doing right now ("Reading Health Connect…"), or null. */
    val phase: String? = null,
    /** The last Health Connect sync in full: which kinds of data are allowed and found. */
    val report: SyncReport? = null,
    val ynab: YnabState = YnabState(),
)

/** "[SYSTEM]" messages: quest progress, level ups, rank ups. */
sealed interface SystemEvent {
    data class Progress(val name: String, val emoji: String, val xpDelta: Long, val done: Boolean) : SystemEvent
    /** A skip or snooze. [heat] is what a skip adds, worked out before it lands; null for a snooze. */
    data class Parked(val name: String, val emoji: String, val kind: MarkKind, val heat: Int? = null) : SystemEvent
    data class LevelUp(val level: Int, val newRank: Rank?) : SystemEvent
    /** Heat drained enough XP to drop a level (Classic). [newRank] is set when the rank fell too. */
    data class LevelLost(val level: Int, val newRank: Rank?) : SystemEvent
    /** A milestone checkpoint, completion, or partial payout that just landed. */
    data class MilestoneHit(val event: MilestoneEvent) : SystemEvent
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val repo: HabitRepository,
    private val settingsRepo: SettingsRepository,
    private val health: HealthConnectManager,
    private val ynab: YnabRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val popupStyle: StateFlow<PopupStyle> =
        settingsRepo.popupStyle.stateIn(viewModelScope, SharingStarted.Eagerly, PopupStyle.SYSTEM_CARD)

    val targetStyle: StateFlow<TargetStyle> =
        settingsRepo.targetStyle.stateIn(viewModelScope, SharingStarted.Eagerly, TargetStyle.RINGS)

    /** How to take back the last check, skip or snooze; the popup's Undo button runs it. */
    private var lastUndo: (suspend () -> Unit)? = null

    fun undo() {
        val action = lastUndo ?: return
        lastUndo = null
        pending = null // the reversal needs no announcement of its own
        viewModelScope.launch { action() }
    }

    private val selected = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = selected.asStateFlow()

    private val _events = Channel<SystemEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var lastXp: Long? = null
    private var lastLevel: Int? = null
    private var lastMilestoneXp: Long? = null
    private var lastDrained: Long? = null
    private var seenMilestoneHits: Set<String>? = null
    private var pending: HabitDay? = null

    private val hideCompleted = settingsRepo.hideCompleted

    fun setHideCompleted(hide: Boolean) {
        viewModelScope.launch { settingsRepo.setHideCompleted(hide) }
    }

    /** End a pause from the banner on Today. */
    fun resumeFromPause() {
        viewModelScope.launch { settingsRepo.resumeFromPause() }
    }

    /** A drag ended: put [moved] next to its new neighbours in the overall order. */
    fun reorder(moved: Long, after: Long?, before: Long?) {
        viewModelScope.launch { repo.reorder(moved, after, before) }
    }

    val ui: StateFlow<TodayUi> = combine(repo.state, selected, hideCompleted) { game, date, hide ->
        announce(game)
        // Still-to-do first, then skipped/snoozed, then done — each group keeps your own order
        // (sortedBy is stable).
        val rows = game.ledger.habitsOn(date, game.habits).sortedBy { row ->
            when {
                row.complete -> 2
                row.skipped || row.snoozed -> 1
                else -> 0
            }
        }
        val done = rows.count { it.due && it.complete }
        val day = game.health[date]
        val status = rows.filter { it.habit.autoRule != AutoRule.None }.mapNotNull { row ->
            val h = row.habit
            val since = Ledger.periodStartFor(h.schedule, date, h.createdOn)
            h.autoRule.status(day, row.target, since)?.let { h.id to it }
        }.toMap()
        TodayUi(
            autoStatus = status,
            game = game, date = date,
            rows = if (hide) rows.filterNot { it.complete } else rows,
            allRows = rows,
            hideCompleted = hide,
            hiddenDone = if (hide) rows.count { it.complete } else 0,
            doneCount = done,
            dueCount = rows.count { it.due && !it.skipped && !it.snoozed },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi())

    private var lastGame: GameState? = null

    private fun announce(game: GameState) {
        // Changing the selected day re-emits the same game state; only a new one is news.
        if (game === lastGame) return
        lastGame = game
        val xp = game.ledger.totalXp
        val level = game.ledger.level.level

        // Milestone payouts announce themselves, and are kept out of the quest popup's figure.
        val milestoneXp = game.ledger.milestones.sumOf { it.xpEarned }
        val milestoneDelta = milestoneXp - (lastMilestoneXp ?: milestoneXp)
        lastMilestoneXp = milestoneXp
        val hits = game.ledger.days.values.flatMap { it.milestoneEvents }
            .associateBy { "${it.milestoneId}:${it.kind}:${it.percent}" }
        val seen = seenMilestoneHits
        // The first state is the baseline: only what lands after it is news.
        if (seen != null) hits.filterKeys { it !in seen }.values.forEach { _events.trySend(SystemEvent.MilestoneHit(it)) }
        seenMilestoneHits = hits.keys

        // XP heat drained overnight (Classic) is not a quest's doing: keep it out of the popup.
        val drained = game.ledger.days.values.sumOf { it.xpDrained }
        val drainDelta = drained - (lastDrained ?: drained)
        lastDrained = drained

        val tapped = pending
        val before = lastXp
        if (tapped != null && before != null) {
            // The first new state after a tap answers it, even when the tap earned nothing (a
            // quest Health Connect had already completed) — otherwise the message would wait and
            // attach itself to some later, unrelated change.
            val delta = xp - before - milestoneDelta + drainDelta
            if (delta != 0L) {
                val now = game.ledger.day(selected.value)?.habits?.firstOrNull { it.habit.id == tapped.habit.id }
                _events.trySend(SystemEvent.Progress(tapped.habit.name, tapped.habit.emoji, delta, now?.complete == true))
            }
            pending = null
        }
        val previous = lastLevel
        if (previous != null && level > previous) {
            val rankBefore = Rank.forLevel(previous)
            val rankNow = Rank.forLevel(level)
            _events.trySend(SystemEvent.LevelUp(level, rankNow.takeIf { it != rankBefore }))
        }
        // Announced only when a drain did it, not when undoing a check takes a level back.
        if (previous != null && level < previous && drainDelta > 0) {
            val rankBefore = Rank.forLevel(previous)
            val rankNow = Rank.forLevel(level)
            _events.trySend(SystemEvent.LevelLost(level, rankNow.takeIf { it != rankBefore }))
        }
        lastXp = xp
        lastLevel = level
    }

    /** Null when idle; otherwise the step a sync started from Today is on. */
    private val phase = MutableStateFlow<String?>(null)

    val sync: StateFlow<SyncStatus> = combine(health.report, health.lastError, ynab.state, phase) { report, hErr, y, step ->
        SyncStatus(
            healthAt = report?.at, healthError = hErr ?: report?.error,
            ynabConnected = y.connected, ynabAt = y.checkedAt, ynabError = y.error,
            busy = step != null || y.busy,
            phase = step ?: if (y.busy) "Asking YNAB…" else null,
            report = report, ynab = y,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus())

    /** Pull fresh data from Health Connect and YNAB now. Automatic quests update themselves from it. */
    fun syncNow() {
        if (phase.value != null) return
        phase.value = "Reading Health Connect…"
        viewModelScope.launch {
            try {
                runCatching { health.sync() }
                if (ynab.state.value.connected) {
                    phase.value = "Asking YNAB…"
                    runCatching { ynab.sync(force = true) }
                }
                phase.value = "Updating quests…"
                repo.refreshToday()
            } finally {
                phase.value = null
            }
        }
    }

    fun select(date: LocalDate) {
        selected.value = date
    }

    /** Tap: one more, or back to zero once it's complete — the way Finch's check works. */
    fun tap(row: HabitDay) {
        val date = selected.value
        if (date.isAfter(LocalDate.now()) || row.skipped || row.snoozed) return
        // Automatic quests complete from their data, never from a tap.
        if (!row.habit.checkableByHand) return
        val next = if (row.progress >= row.target) 0 else row.progress + 1
        // Auto progress already counts; tapping builds on top of whatever is showing.
        pending = row
        val before = row.manual
        lastUndo = { repo.setCount(row.habit.id, date, before) }
        viewModelScope.launch { repo.setCount(row.habit.id, date, next) }
    }

    fun minusOne(row: HabitDay) {
        val date = selected.value
        pending = row
        viewModelScope.launch { repo.setCount(row.habit.id, date, (row.manual - 1).coerceAtLeast(0)) }
    }

    /** Skip (a little heat, streak paused) or snooze (owed twice tomorrow); null undoes either. */
    fun mark(row: HabitDay, kind: MarkKind?) {
        val date = selected.value
        if (kind != null) {
            lastUndo = { repo.setMark(row.habit.id, date, null) }
            // Heat is relative to the day's size, so the popup asks the ledger what this skip costs.
            val heat = if (kind == MarkKind.SKIP) lastGame?.ledger?.heatForSkip(row, date) else null
            _events.trySend(SystemEvent.Parked(row.habit.name, row.habit.emoji, kind, heat))
        }
        viewModelScope.launch { repo.setMark(row.habit.id, date, kind) }
    }

    private val _linkError = Channel<String>(Channel.BUFFERED)
    val linkErrors = _linkError.receiveAsFlow()

    fun openLink(row: HabitDay) {
        val link = row.habit.link ?: return
        Links.open(context, link)?.let { _linkError.trySend("${row.habit.name}: $it") }
    }
}
