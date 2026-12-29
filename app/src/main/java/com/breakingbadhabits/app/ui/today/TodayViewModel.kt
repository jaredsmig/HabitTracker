package com.breakingbadhabits.app.ui.today

import com.breakingbadhabits.app.util.GameClock
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.settings.CalorieRingStyle
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.data.settings.TodaySort
import com.breakingbadhabits.app.data.sync.SyncCenter
import com.breakingbadhabits.app.data.sync.SyncStatus
import com.breakingbadhabits.app.util.Links
import com.breakingbadhabits.core.CoverOrder
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.Leveling
import com.breakingbadhabits.core.MilestoneEvent
import com.breakingbadhabits.core.NameCount
import com.breakingbadhabits.core.Rank
import com.breakingbadhabits.core.Schedule
import com.breakingbadhabits.core.Target
import com.breakingbadhabits.core.TargetKind
import com.breakingbadhabits.core.UsualTime
import com.breakingbadhabits.core.QuickTask
import com.breakingbadhabits.core.Habit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import com.breakingbadhabits.core.SwipePreview
import com.breakingbadhabits.core.WhatIf
import com.breakingbadhabits.core.EndOfDayWrap
import com.breakingbadhabits.core.WrapCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.breakingbadhabits.core.Targets
import com.breakingbadhabits.core.TypedWeight
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.core.AppGate
import com.breakingbadhabits.app.util.AppUsage
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

/** The end-of-day wrap while open: the cards dealt and the replay before the first swipe. Not stored. */
data class WrapSession(val date: LocalDate, val before: Ledger, val deck: List<WrapCard>)

data class TodayUi(
    val game: GameState? = null,
    val date: LocalDate = GameClock.today(),
    val rows: List<HabitDay> = emptyList(),
    /** Every row for the day, finished ones included even while they're hidden: the detail view reads these. */
    val allRows: List<HabitDay> = emptyList(),
    /**
     * Whether done rows are left out of [rows] right now: the setting (the eye button), unless the
     * owner tapped "Show" on the done part of the row at the end of the list ([peeking]).
     */
    val hideCompleted: Boolean = true,
    /** The stored setting (the eye button), whatever the row at the end of the list did. */
    val hideSetting: Boolean = true,
    /** Done rows are shown for now by the row at the end of the list; not stored. */
    val peeking: Boolean = false,
    /** Whether skipped and snoozed (or moved) rows stay in [rows]: a stored setting, off by default. */
    val showParked: Boolean = false,
    /** Whether not-needed rows stay in [rows]: a stored setting, off by default. */
    val showNotNeeded: Boolean = false,
    /** Done quests for the day, shown or hidden: what the done part of the end row counts. */
    val doneRows: Int = 0,
    /** Ticked, but nothing was needed today (core [HabitDay.notNeeded]): not in [doneRows]. */
    val notNeededRows: Int = 0,
    /** Skipped quests for the day, shown or hidden. */
    val skippedRows: Int = 0,
    /** Snoozed (or moved to tomorrow) quests for the day, shown or hidden. */
    val snoozedRows: Int = 0,
    /** Counts for the header, taken before hiding anything. */
    val doneCount: Int = 0,
    val dueCount: Int = 0,
    /** Skipped or snoozed today: in [dueCount], not done. */
    val parkedCount: Int = 0,
    /** Habit id → what its automatic rule sees right now ("6,212 of 8,000 steps"). */
    val autoStatus: Map<Long, String> = emptyMap(),
    /**
     * True once you've dragged a quest: Today keeps your own order. False (the default): open
     * quests go by the time you usually do them, quests with no history yet after, automatic
     * quests last.
     */
    val manualOrder: Boolean = false,
    /** How the quests still to do are sorted (the picker above the list). */
    val sort: TodaySort = TodaySort.USUAL,
)

/** "[SYSTEM]" messages: quest progress, level ups, rank ups. */
sealed interface SystemEvent {
    /**
     * A check or un-check. [xpDelta] is what the total moved by, after any heat tax. [questXp] is
     * the quest's own share of the day before the tax, [dayShare] how much of the day is done now
     * (its source: "+70 XP · 70% done", "+120 XP · all done today"), and [taxPercent] the heat
     * tax on the day it landed (0 when none).
     */
    data class Progress(
        val name: String,
        val emoji: String,
        val xpDelta: Long,
        val done: Boolean,
        val questXp: Long = xpDelta,
        val taxPercent: Int = 0,
        val progress: Int = 0,
        val target: Int = 1,
        val makeUp: Boolean = false,
        val dayShare: Double? = null,
        val dayXp: Long = 0,
    ) : SystemEvent
    /** A skip or snooze. [heat] is what a skip moves heat by, the same figure its swipe showed; null for a snooze. */
    data class Parked(val name: String, val emoji: String, val kind: MarkKind, val heat: Int? = null) : SystemEvent
    data class LevelUp(val level: Int, val newRank: Rank?) : SystemEvent
    /** XP lost to missed days dropped a level. [newRank] is set when the rank fell too. */
    data class LevelLost(val level: Int, val newRank: Rank?) : SystemEvent
    /** The day just became perfect: everything judged, done. Once a day. */
    data class PerfectDay(val date: LocalDate, val bonus: Int) : SystemEvent
    /** A shield took a finished day: told once, on the next open. */
    data class ShieldUsed(val date: LocalDate) : SystemEvent
    /** A milestone checkpoint, completion, or partial payout that just landed. */
    data class MilestoneHit(val event: MilestoneEvent) : SystemEvent
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val repo: HabitRepository,
    private val settingsRepo: SettingsRepository,
    private val syncCenter: SyncCenter,
    private val ynab: YnabRepository,
    @ApplicationContext private val context: Context,
    handle: SavedStateHandle,
) : ViewModel() {
    /**
     * The past day being edited, when opened from the Day summary ("day/{date}"); null on the
     * Today tab, which always shows today.
     */
    val editing: LocalDate? = handle.get<String>("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** The day the screen shows: the one being edited, or today as the replay sees it. */
    private fun shownDate(): LocalDate = editing ?: lastGame?.ledger?.today ?: GameClock.today()

    val popupStyle: StateFlow<PopupStyle> =
        settingsRepo.popupStyle.stateIn(viewModelScope, SharingStarted.Eagerly, PopupStyle.SYSTEM_CARD)

    val targetStyle: StateFlow<TargetStyle> =
        settingsRepo.targetStyle.stateIn(viewModelScope, SharingStarted.Eagerly, TargetStyle.RINGS)

    val calorieRing: StateFlow<CalorieRingStyle> =
        settingsRepo.calorieRing.stateIn(viewModelScope, SharingStarted.Eagerly, CalorieRingStyle.BUDGET)

    /** The calorie target's settings: a limit, Show only (the food tile), or off. */
    val calorieTarget: StateFlow<Target?> = settingsRepo.targets
        .map { list -> list.firstOrNull { it.kind == TargetKind.CALORIES_MAX } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Whether Health Connect lets the app read food, as of the last sync. */
    val foodAllowed: StateFlow<Boolean> = syncCenter.status
        .map { it.report?.granted?.get("Food") == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Opens Cronometer (the Gold app or any sibling), or its website when it isn't installed. */
    fun openCronometer() {
        Links.open(context, Links.CRONOMETER)?.let { _linkError.trySend("Cronometer: $it") }
    }

    /**
     * Set the calorie limit for [date] from the box behind a press and hold on the calorie ring.
     * Blank clears it (the day goes back to the setting). False when it isn't a number in range.
     */
    fun setDayCalories(date: LocalDate, text: String): Boolean {
        val value = if (text.isBlank()) null else Targets.parseTyped(text.trim()) ?: return false
        viewModelScope.launch { repo.setTypedCalories(date, value) }
        return true
    }

    /** How to take back the last check, skip or snooze; the popup's Undo button runs it. */
    private var lastUndo: (suspend () -> Unit)? = null

    fun undo() {
        val action = lastUndo ?: return
        lastUndo = null
        pending = null // the reversal needs no announcement of its own
        viewModelScope.launch { action() }
    }

    private val _events = Channel<SystemEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var lastXp: Long? = null
    private var lastLevel: Int? = null
    private var lastMilestoneXp: Long? = null
    private var lastDrained: Long? = null
    private var seenMilestoneHits: Set<String>? = null
    private var pending: HabitDay? = null

    private val hideCompleted = settingsRepo.hideCompleted

    /**
     * "Show" on the done part of the row at the end of the list: the done rows, for now. Not
     * stored, so the list is tidy again next time; the eye button is the lasting choice.
     */
    private val peek = MutableStateFlow(false)

    /** The eye button: the lasting choice. Clears a "Show" from the end of the list. */
    fun setHideCompleted(hide: Boolean) {
        peek.value = false
        viewModelScope.launch { settingsRepo.setHideCompleted(hide) }
    }

    /** The done part of the row at the end of the list: show done rows for now, or tuck them away again. */
    fun showHidden(show: Boolean) {
        if (show) {
            peek.value = true
        } else if (peek.value) {
            peek.value = false
        } else {
            // Shown because the setting is off: "Hide" turns it back on.
            setHideCompleted(true)
        }
    }

    /**
     * The skipped & snoozed part of the row at the end of the list: a lasting choice, the same
     * one as in Settings → Look.
     */
    fun setShowParked(show: Boolean) {
        viewModelScope.launch { settingsRepo.setShowParked(show) }
    }

    /** The not-needed part of the row at the end of the list: the same choice as in Settings → Look. */
    fun setShowNotNeeded(show: Boolean) {
        viewModelScope.launch { settingsRepo.setShowNotNeeded(show) }
    }

    /**
     * The +1 / −1 beside a quest name with one number in it ("23 push-ups" → "24 push-ups").
     * Only the name changes, like an edit; nothing else is kept.
     */
    fun bumpNameCount(habitId: Long, delta: Int) {
        viewModelScope.launch {
            val habit = repo.habit(habitId) ?: return@launch
            val name = NameCount.bump(habit.name, delta) ?: return@launch
            repo.save(habit.copy(name = name))
        }
    }

    /**
     * "Check off by hand" on a synced quest its data missed (a walk without the watch). Turns on
     * "Also check off by hand" for the quest, then checks it off like any tap. A tap is stored
     * apart from synced data and the day counts whichever is more, so a later sync can't undo it.
     */
    fun checkOffByHand(row: HabitDay) {
        if (!row.habit.canAllowHand) {
            finish(row)
            return
        }
        viewModelScope.launch {
            val fresh = repo.habit(row.habit.id) ?: return@launch
            repo.save(fresh.allowingHand())
            tapOrFinish(row.copy(habit = row.habit.allowingHand()), full = true)
        }
    }

    /**
     * Save a weight typed for the day shown (no scale that day). It completes the weigh-in quest
     * like a weigh-in from the scale and is stored apart from Health Connect, so a sync can't undo
     * it. Blank clears it. False when it isn't a weight (core TypedWeight).
     */
    fun setTypedWeight(text: String): Boolean {
        val date = shownDate()
        if (date.isAfter(GameClock.today())) return false
        val value = if (text.isBlank()) null else TypedWeight.parse(text) ?: return false
        viewModelScope.launch { repo.setTypedWeight(date, value) }
        return true
    }

    /** Pause or unpause a day still to come, from the Coming up sheet. */
    fun setDayPaused(date: LocalDate, pause: Boolean) {
        viewModelScope.launch { settingsRepo.setDayPaused(date, pause) }
    }

    /** End a pause from the banner on Today. */
    fun resumeFromPause() {
        viewModelScope.launch { settingsRepo.resumeFromPause() }
    }

    /**
     * A drag ended: put [moved] next to its new neighbours, and keep your own order from now on.
     * The first drag starts from the usual-time order you were looking at, so nothing else jumps.
     * Either way it starts from the order on screen, one-off tasks pinned on top, so a drop next
     * to one lands where you see it.
     */
    fun reorder(moved: Long, after: Long?, before: Long?) {
        val game = lastGame
        val shown = if (game == null) null else {
            val stored = game.habits.filter { !it.archived }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
            val base = if (manual) stored else sorted(stored, sort, game, { it })
            QuickTask.pinOneOffs(base, { it.schedule is Schedule.UntilDone && !game.ledger.isFinished(it.id) }, { it.dueOn })
                .map { it.id }
        }
        viewModelScope.launch { repo.reorder(moved, after, before, shown) }
    }

    /** Quick add: a one-off task, with a due date or none. A blank name does nothing. */
    fun addQuickTask(name: String, emoji: String, due: LocalDate?) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val today = GameClock.today()
        viewModelScope.launch {
            repo.save(Habit(id = 0, name = clean, emoji = emoji, schedule = Schedule.UntilDone, createdOn = today,
                // Never in the past: the picker doesn't offer it, and this keeps it so.
                dueOn = due?.let { maxOf(it, today) }))
        }
    }

    /** Drop your own order and go back to the usual-time order. */
    fun resetOrder() {
        viewModelScope.launch { settingsRepo.setManualOrder(false) }
    }

    /** The order setting as last seen, for [reorder]. */
    private var manual = false
    private var sort = TodaySort.USUAL

    /** Pick how Today sorts what's still to do. "My order" is the last one you dragged. */
    fun setSort(next: TodaySort) {
        viewModelScope.launch { settingsRepo.setTodaySort(next) }
    }

    /**
     * [items] in [by]'s order. Usual time: the times you usually check them off, no-history ones
     * after, automatic ones last. Streak: longest first. A–Z: by name. Ties keep your own order.
     */
    private fun <T> sorted(items: List<T>, by: TodaySort, game: GameState, habit: (T) -> Habit): List<T> {
        val streaks = game.ledger.day(game.ledger.today)?.habits?.associate { it.habit.id to it.streak }.orEmpty()
        return when (by) {
            TodaySort.MINE -> items
            TodaySort.USUAL -> UsualTime.order(
                items,
                usual = { game.usualTimes[habit(it).id] },
                automatic = { !habit(it).checkableByHand },
            )
            TodaySort.STREAK -> items.sortedByDescending { streaks[habit(it).id] ?: 0 }
            TodaySort.NAME -> items.sortedBy { habit(it).name.lowercase() }
        }
    }

    val ui: StateFlow<TodayUi> = combine(
        repo.state, hideCompleted, peek, settingsRepo.todaySort,
        combine(settingsRepo.showParked, settingsRepo.showNotNeeded) { a, b -> a to b },
    ) { game, setting, peeking, todaySort, (showParked, showNotNeeded) ->
        val manualOrder = todaySort == TodaySort.MINE
        manual = manualOrder
        sort = todaySort
        val hide = setting && !peeking
        announce(game)
        val date = editing ?: game.ledger.today
        // Still-to-do first, then skipped and snoozed (moved to tomorrow included: the end row
        // counts it as snoozed), then done, and last whatever isn't owed today (a weekly quest
        // already done this week, or covered by another quest) — each group keeps your own order
        // (sortedBy is stable).
        val grouped = game.ledger.habitsOn(date, game.habits).sortedBy { row ->
            when {
                row.notOwed || row.coveredBy != null -> 3
                row.complete -> 2
                row.skipped || row.snoozed || row.putAway -> 1
                else -> 0
            }
        }
        fun isOpen(row: HabitDay) =
            !(row.complete || row.notOwed || row.putAway || row.skipped || row.snoozed || row.coveredBy != null)
        // The still-to-do quests in the order picked above the list (see sorted). The rest keep
        // their groups.
        // A covering quest (Workout) sits above the quests it covers (Push-ups), whatever the sort.
        val ordered = CoverOrder.parentsFirst(sorted(grouped.filter(::isOpen), todaySort, game) { it.habit }) { it.habit }
        // One-off tasks always sit on top of what's still to do: overdue first, then by due date.
        val rows = QuickTask.pinOneOffs(ordered, { it.habit.schedule is Schedule.UntilDone }, { it.habit.dueOn }) +
            grouped.filterNot(::isOpen)
        val done = rows.count { it.due && it.complete }
        // What the rules see: the day's data plus whether the food diary was checked complete.
        val day = game.health[date]?.copy(diaryComplete = game.ledger.day(date)?.diaryComplete)
        val status = rows.filter { it.habit.autoRule != AutoRule.None }.mapNotNull { row ->
            val h = row.habit
            val since = Ledger.periodStartFor(h.schedule, date, h.createdOn)
            h.autoRule.status(day, row.target, since)?.let { h.id to it }
        }.toMap()
        // Done rows and parked rows (skipped, snoozed or moved) are tucked away separately: the
        // eye button and the done part of the end row for done, a setting for the parked ones.
        // A row is never both: complete means not skipped and not snoozed.
        fun parked(row: HabitDay) = !row.complete && (row.skipped || row.snoozed || row.putAway)
        // Not-needed rows (ticked, but nothing was owed or tapped today) have a part of their own,
        // so "done" only counts what you did.
        fun tucked(row: HabitDay) = if (row.notNeeded) !showNotNeeded
            else (hide && row.complete) || (!showParked && parked(row))
        TodayUi(
            autoStatus = status,
            manualOrder = manualOrder,
            sort = todaySort,
            game = game, date = date,
            rows = rows.filterNot(::tucked),
            allRows = rows,
            hideCompleted = hide,
            hideSetting = setting,
            peeking = peeking && setting,
            showParked = showParked,
            showNotNeeded = showNotNeeded,
            doneRows = rows.count { it.complete && !it.notNeeded },
            notNeededRows = rows.count { it.notNeeded },
            skippedRows = rows.count { it.skipped },
            snoozedRows = rows.count { !it.complete && !it.skipped && (it.snoozed || it.putAway) },
            doneCount = done,
            // The count is what today's % is worked out on: skipped quests stay in it (they pay
            // nothing, so they count as not done); a flexible quest sliding, a snoozed one or a
            // deadline moved to tomorrow isn't owed today, so it's left out unless it gets done.
            dueCount = rows.count { it.due && (it.strict || it.complete || it.skipped || it.snoozeCosts) },
            parkedCount = rows.count { it.skipped || it.snoozeCosts },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi())

    private var lastGame: GameState? = null

    private fun announce(game: GameState) {
        // Changing a setting re-emits the same game state; only a new one is news.
        if (game === lastGame) return
        lastGame = game
        if (editing != null) {
            announceTap(game)
            return
        }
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

        // XP lost to missed days overnight is not a quest's doing: keep it out of the popup.
        val drained = game.ledger.days.values.sumOf { it.xpLost }
        val drainDelta = drained - (lastDrained ?: drained)
        lastDrained = drained

        // The day turning perfect gets its own moment, once a day.
        val todayDay = game.ledger.day(game.ledger.today)
        if (todayDay?.perfectShare == true && perfectAnnounced != game.ledger.today && lastXp != null &&
            lastGamePerfect == false) {
            perfectAnnounced = game.ledger.today
            _events.trySend(SystemEvent.PerfectDay(game.ledger.today, Leveling.PERFECT_BONUS))
        }
        lastGamePerfect = todayDay?.perfectShare == true

        val tapped = pending
        val before = lastXp
        if (tapped != null && before != null) {
            // The first new state after a tap answers it, even when the tap earned nothing (a
            // quest Health Connect had already completed) — otherwise the message would wait and
            // attach itself to some later, unrelated change.
            val delta = xp - before - milestoneDelta + drainDelta
            if (delta != 0L) {
                val day = game.ledger.day(shownDate())
                val now = day?.habits?.firstOrNull { it.habit.id == tapped.habit.id }
                val tax = day?.let { game.ledger.rules.taxPercent(HeatLevel.of(it.heatAtStart)) } ?: 0
                _events.trySend(SystemEvent.Progress(
                    tapped.habit.name, tapped.habit.emoji, delta, now?.complete == true,
                    questXp = (now?.xp ?: 0L) - tapped.xp, taxPercent = tax,
                    progress = now?.progress ?: 0, target = now?.target ?: tapped.target,
                    makeUp = (now?.lateFor ?: tapped.lateFor) != null,
                    dayShare = day?.paidShare, dayXp = day?.xp ?: 0L,
                ))
            }
            pending = null
        }
        val previous = lastLevel
        if (previous != null && level > previous) {
            val rankBefore = Rank.forLevel(previous)
            val rankNow = Rank.forLevel(level)
            _events.trySend(SystemEvent.LevelUp(level, rankNow.takeIf { it != rankBefore }))
        }
        // Announced only when missed days did it, not when undoing a check takes a level back.
        if (previous != null && level < previous && drainDelta > 0) {
            val rankBefore = Rank.forLevel(previous)
            val rankNow = Rank.forLevel(level)
            _events.trySend(SystemEvent.LevelLost(level, rankNow.takeIf { it != rankBefore }))
        }
        rememberSeen(level, drained, first = previous == null)
        if (previous == null) announceShield(game)
        lastXp = xp
        lastLevel = level
    }

    /**
     * Editing a past day: only the popup for a tap, skip or snooze (with its Undo). Level,
     * milestone and shield news is left to the Today tab, which announces it when it's back, so
     * nothing is told twice.
     */
    private fun announceTap(game: GameState) {
        val xp = game.ledger.totalXp
        val milestoneXp = game.ledger.milestones.sumOf { it.xpEarned }
        val drained = game.ledger.days.values.sumOf { it.xpLost }
        val tapped = pending
        val before = lastXp
        if (tapped != null && before != null) {
            val delta = xp - before - (milestoneXp - (lastMilestoneXp ?: milestoneXp)) + (drained - (lastDrained ?: drained))
            if (delta != 0L) {
                val day = game.ledger.day(shownDate())
                val now = day?.habits?.firstOrNull { it.habit.id == tapped.habit.id }
                val tax = day?.let { game.ledger.rules.taxPercent(HeatLevel.of(it.heatAtStart)) } ?: 0
                _events.trySend(SystemEvent.Progress(
                    tapped.habit.name, tapped.habit.emoji, delta, now?.complete == true,
                    questXp = (now?.xp ?: 0L) - tapped.xp, taxPercent = tax,
                    progress = now?.progress ?: 0, target = now?.target ?: tapped.target,
                    makeUp = (now?.lateFor ?: tapped.lateFor) != null,
                    dayShare = day?.paidShare, dayXp = day?.xp ?: 0L,
                ))
            }
            pending = null
        }
        lastXp = xp
        lastMilestoneXp = milestoneXp
        lastDrained = drained
    }

    /** Today's perfect day was already celebrated (in this run of the app). */
    private var perfectAnnounced: LocalDate? = null
    private var lastGamePerfect: Boolean? = null

    /**
     * On the first state after opening: a shield that took yesterday is told once ("🛡 Shield used
     * yesterday"), remembered in settings so it isn't told again.
     */
    private fun announceShield(game: GameState) {
        val yesterday = game.ledger.today.minusDays(1)
        if (game.ledger.day(yesterday)?.shieldUsed != true) return
        viewModelScope.launch {
            seenLock.withLock {
                if (settingsRepo.lastSeenShield() == yesterday) return@withLock
                settingsRepo.setLastSeenShield(yesterday)
                _events.trySend(SystemEvent.ShieldUsed(yesterday))
            }
        }
    }

    private val seenLock = Mutex()
    /** What was last put on record, so an unchanged state writes nothing. */
    private var recorded: SettingsRepository.SeenLevel? = null

    /**
     * Keeps the last seen level on record, and on the first state after opening compares with
     * it: a level gained while the app was closed shows LEVEL UP once, and a level lost to missed
     * days shows LEVEL LOST once. Only a level lost while the total lost grew is announced as
     * lost; anything else (an edited past day, a restored backup) just updates the record.
     */
    private fun rememberSeen(level: Int, drained: Long, first: Boolean) {
        val now = SettingsRepository.SeenLevel(level, drained)
        if (!first && now == recorded) return
        recorded = now
        // The lock keeps the first read ahead of any later write.
        viewModelScope.launch {
            seenLock.withLock {
                if (first) {
                    val seen = settingsRepo.lastSeenLevel()
                    if (seen != null && level != seen.level) {
                        val rankBefore = Rank.forLevel(seen.level)
                        val rankNow = Rank.forLevel(level)
                        val changed = rankNow.takeIf { it != rankBefore }
                        when {
                            level > seen.level -> _events.trySend(SystemEvent.LevelUp(level, changed))
                            drained > seen.drained -> _events.trySend(SystemEvent.LevelLost(level, changed))
                        }
                    }
                }
                settingsRepo.setLastSeenLevel(now)
            }
        }
    }

    val sync: StateFlow<SyncStatus> =
        syncCenter.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus())

    /** Pull fresh data from Health Connect and YNAB now. Automatic quests update themselves from it. */
    fun syncNow() = syncCenter.syncNow()

    /** Tap: one more, or back to zero once it's complete — the way Finch's check works. */
    fun tap(row: HabitDay) {
        tapOrFinish(row, full = false)
    }

    /**
     * The end-of-day wrap's right swipe: the quest finished in one go (3 of 3), through the same
     * checks as a tap. False when one of them stopped it (the reason is in [linkErrors]); a
     * "Categorize & cover" check waits on YNAB and counts as sent.
     */
    fun finish(row: HabitDay): Boolean = tapOrFinish(row, full = true)

    private fun tapOrFinish(row: HabitDay, full: Boolean): Boolean {
        val date = shownDate()
        if (date.isAfter(GameClock.today()) || row.skipped || row.snoozed) return false
        // The weigh-in is checked off by hand only with a weight typed in: ask for one.
        if (row.habit.typesWeight && row.progress < row.target) {
            _askWeight.trySend(Unit)
            return false
        }
        // Automatic quests complete from their data, never from a tap.
        if (!row.habit.checkableByHand) return false
        // Finishing something already finished does nothing (a tap would clear it).
        if (full && row.progress >= row.target) return false
        // The food diary can only be checked once Cronometer has sent some food with calories.
        if (row.progress < row.target && !row.habit.autoRule.allowsHand(lastGame?.health?.get(date))) {
            _linkError.trySend("${row.habit.name}: no food with calories from Cronometer for this day yet. Log it " +
                "in Cronometer, open Cronometer so it exports, then Sync.")
            return false
        }
        // "Open the app first": no check until the quest's app was opened that day; a brief visit
        // still checks off, with a heads-up.
        val gateApp = row.habit.gateApp
        if (gateApp != null && row.progress < row.target) {
            val ms = AppUsage.foregroundMs(context, Links.installedIds(context, gateApp), date)
            val app = row.habit.link?.let { Links.describe(context, it) } ?: "the app"
            when (AppGate.check(ms)) {
                AppGate.Verdict.NOT_OPENED -> {
                    _linkError.trySend("${row.habit.name}: open $app first. It hasn't been opened today.")
                    return false
                }
                AppGate.Verdict.SHORT ->
                    _linkError.trySend("${row.habit.name}: checked off. Heads up: only ${(ms ?: 0) / 1000}s in $app today.")
                AppGate.Verdict.OK -> Unit
            }
        }
        // "Categorize & cover" by hand: today's check only goes through if YNAB is clear right now.
        // A past day being edited can't be looked at again, so it isn't asked.
        val budget = row.habit.autoRule as? AutoRule.BudgetClean
        if (budget != null && budget.byHand(date) && date == GameClock.today() && row.progress < row.target) {
            viewModelScope.launch {
                _linkError.trySend("Checking YNAB…")
                ynab.sync(force = true)
                val now = ynab.state.value
                val check = now.lastCheck
                when {
                    now.error != null || check == null ->
                        _linkError.trySend("${row.habit.name}: couldn't reach YNAB (${now.error ?: "no answer"}). Try again.")
                    !check.clean -> {
                        val waiting = listOfNotNull(
                            check.uncategorized.takeIf { it > 0 }?.let { "$it uncategorized" },
                            check.unapproved.takeIf { it > 0 }?.let { "$it unapproved" },
                            check.overspent.takeIf { it > 0 }?.let { "$it overspent" },
                        ).joinToString(", ")
                        _linkError.trySend("Not yet: $waiting in YNAB. Clear it there, then check it off.")
                    }
                    else -> commitTap(row, date, full)
                }
            }
            return true
        }
        commitTap(row, date, full)
        return true
    }

    /** Record one more tap on [row] for [date] (or back to zero when it's complete). */
    private fun commitTap(row: HabitDay, date: LocalDate, full: Boolean = false) {
        val next = when {
            full -> maxOf(row.target, row.progress + 1)
            row.progress >= row.target -> 0
            else -> row.progress + 1
        }
        // Auto progress already counts; tapping builds on top of whatever is showing.
        pending = row
        // The time of day of this tap, for the usual-time order. Only today's: a tap on a past
        // day being edited says nothing about when it was done, so that keeps its old time.
        val minute = if (date == GameClock.today()) LocalTime.now().let { it.hour * 60 + it.minute } else null
        viewModelScope.launch {
            val before = repo.checkin(row.habit.id, date)
            lastUndo = { repo.restoreCheckin(row.habit.id, date, before) }
            repo.setCount(row.habit.id, date, next, minute)
        }
    }

    /** Swipe right on a finished quest: clear its hand checks, with the popup's Undo to put them back. */
    fun uncheck(row: HabitDay) {
        val date = shownDate()
        if (date.isAfter(GameClock.today()) || row.manual <= 0) return
        pending = row
        viewModelScope.launch {
            val before = repo.checkin(row.habit.id, date)
            lastUndo = { repo.restoreCheckin(row.habit.id, date, before) }
            repo.setCount(row.habit.id, date, 0)
        }
    }

    fun minusOne(row: HabitDay) {
        val date = shownDate()
        pending = row
        viewModelScope.launch { repo.setCount(row.habit.id, date, (row.manual - 1).coerceAtLeast(0)) }
    }

    /** Skip (a little heat; streak held once a week) or snooze (owed twice tomorrow); null undoes either. */
    fun mark(row: HabitDay, kind: MarkKind?) {
        val date = shownDate()
        if (kind != null) {
            lastUndo = { repo.setMark(row.habit.id, date, null) }
            val quick = if (kind == MarkKind.SKIP) lastGame?.ledger?.heatForSkip(row, date) else null
            viewModelScope.launch {
                // The popup says what the swipe said: both come from the same "what if" replay,
                // asked here before the skip is stored.
                val heat = if (kind == MarkKind.SKIP) {
                    preview(row, canCheck = false, canSkip = true, canSnooze = false)?.skip?.heatNow ?: quick
                } else null
                _events.trySend(SystemEvent.Parked(row.habit.name, row.habit.emoji, kind, heat))
            }
        }
        viewModelScope.launch { repo.setMark(row.habit.id, date, kind) }
    }

    /**
     * What Done, Skip and Snooze would each do to [row] on the day shown, from replays of the
     * game with that one change (core WhatIf). Run off the main thread when a swipe starts; null
     * when there's no game yet. Nothing is stored.
     */
    suspend fun preview(
        row: HabitDay, canCheck: Boolean, canSkip: Boolean, canSnooze: Boolean, full: Boolean = false,
    ): SwipePreview? {
        val game = lastGame ?: return null
        val replay = game.replay ?: return null
        val date = shownDate()
        return withContext(Dispatchers.Default) {
            runCatching { WhatIf.preview(replay, game.ledger, row, date, canCheck, canSkip, canSnooze, full) }.getOrNull()
        }
    }

    private val _wrap = MutableStateFlow<WrapSession?>(null)

    /** The end-of-day wrap, while it's open: the deck as it was dealt and the game before it. */
    val wrap: StateFlow<WrapSession?> = _wrap

    /** Deal the wrap from today's open quests, in Today's order. False when there's nothing to swipe. */
    fun openWrap(): Boolean {
        val game = lastGame ?: return false
        if (editing != null) return false
        val deck = EndOfDayWrap.deck(ui.value.allRows)
        if (deck.isEmpty()) return false
        _wrap.value = WrapSession(shownDate(), game.ledger, deck)
        return true
    }

    fun closeWrap() {
        _wrap.value = null
    }

    private val _linkError = Channel<String>(Channel.BUFFERED)
    val linkErrors = _linkError.receiveAsFlow()

    /** A tap on the weigh-in quest asks for a weight instead of checking off (core Habit.typesWeight). */
    private val _askWeight = Channel<Unit>(Channel.CONFLATED)
    val askWeight = _askWeight.receiveAsFlow()

    fun openLink(row: HabitDay) {
        val link = row.habit.link ?: return
        Links.open(context, link)?.let { _linkError.trySend("${row.habit.name}: $it") }
    }
}
