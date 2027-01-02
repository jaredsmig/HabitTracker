package com.breakingbadhabits.app.ui.settings

import com.breakingbadhabits.app.util.GameClock
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.budget.PlanDto
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.budget.YnabState
import com.breakingbadhabits.app.data.health.BackgroundAccess
import com.breakingbadhabits.app.data.health.FoodEntry
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.health.HealthStatus
import com.breakingbadhabits.app.data.lift.RestClock
import com.breakingbadhabits.app.data.sync.SyncCenter
import com.breakingbadhabits.app.data.sync.SyncStatus
import com.breakingbadhabits.app.data.settings.CalorieRingStyle
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.data.settings.ReminderSettings
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.data.snapshot.SnapshotStore
import com.breakingbadhabits.app.data.snapshot.withStanding
import com.breakingbadhabits.app.data.update.UpdateRepository
import com.breakingbadhabits.app.data.update.UpdateStatus
import com.breakingbadhabits.app.ui.theme.AppTheme
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.Design
import com.breakingbadhabits.app.ui.theme.PanelFrame
import com.breakingbadhabits.app.ui.theme.RowDensity
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.AutoSource
import com.breakingbadhabits.core.GoalMode
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.MilestoneState
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Pause
import com.breakingbadhabits.core.DayEnd
import com.breakingbadhabits.core.Difficulty
import com.breakingbadhabits.core.Schedule
import com.breakingbadhabits.core.Stat
import com.breakingbadhabits.core.Target
import com.breakingbadhabits.core.TargetKind
import com.breakingbadhabits.core.Targets
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

/**
 * Everything Settings shows and changes. The hub and each of its pages get their own instance,
 * but every value lives in a repository, so they always agree.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val store: SnapshotStore,
    private val ynabRepo: YnabRepository,
    private val habits: HabitRepository,
    private val updates: UpdateRepository,
    private val health: HealthConnectManager,
    private val syncCenter: SyncCenter,
    private val restClock: RestClock,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    // ---- Sync & connections: everything about Health Connect, YNAB and syncing lives on that page.
    val sync: StateFlow<SyncStatus> =
        syncCenter.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus())

    fun syncNow() = syncCenter.syncNow()

    val healthStatus: StateFlow<HealthStatus> = health.status
    val healthBackground: StateFlow<BackgroundAccess> = health.background
    val todayFood: StateFlow<List<FoodEntry>> = health.todayFood
    val healthPermissionContract = health.permissionContract()
    val healthPermissions = health.permissions
    val backgroundPermission = setOf(health.backgroundPermission)

    /** Re-read what Health Connect allows; after the permission dialog, or on opening the page. */
    fun refreshHealth() {
        viewModelScope.launch {
            health.refreshStatus()
            health.refreshBackgroundAccess()
        }
    }

    fun openHealthConnect(activity: Context) {
        runCatching { activity.startActivity(health.settingsIntent()) }
    }

    val ynab: StateFlow<YnabState> = ynabRepo.state

    /** The quests already driven by YNAB, so Settings can offer to add the missing ones. */
    val ynabQuests: StateFlow<List<Habit>> = habits.state
        .map { game -> game.habits.filter { it.autoRule.source == AutoSource.BUDGET } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val updateStatus: StateFlow<UpdateStatus> = updates.status

    /** The Settings button: ask GitHub now, and bring back the banner even if you waved it off. */
    fun checkForUpdates() {
        viewModelScope.launch {
            settings.dismissUpdate(0)
            updates.checkProduction(force = true)
        }
    }

    /** Add one of the two YNAB quests: categorize daily, or reconcile weekly / monthly. */
    fun addYnabQuest(rule: AutoRule, schedule: Schedule) {
        viewModelScope.launch {
            val name = if (rule is AutoRule.BudgetClean) "Categorize & cover overspending" else "Reconcile accounts"
            val emoji = if (rule is AutoRule.BudgetClean) "💰" else "🧾"
            habits.save(
                Habit(
                    id = 0, name = name, emoji = emoji, schedule = schedule, stat = Stat.DISCIPLINE,
                    autoRule = rule, createdOn = GameClock.today(),
                    link = "app:com.youneedabudget.evergreen.app|https://app.ynab.com",
                ),
            )
            ynabRepo.sync(force = true)
        }
    }

    fun connectYnab(token: String) { viewModelScope.launch { ynabRepo.connect(token) } }
    fun checkYnab() { viewModelScope.launch { ynabRepo.sync(force = true) } }
    fun chooseYnabPlan(plan: PlanDto) { viewModelScope.launch { ynabRepo.choosePlan(plan) } }
    fun disconnectYnab() { viewModelScope.launch { ynabRepo.disconnect() } }

    val difficulty: StateFlow<Difficulty> =
        settings.difficulty.stateIn(viewModelScope, SharingStarted.Eagerly, Difficulty.DEFAULT)

    fun setDifficulty(difficulty: Difficulty) {
        viewModelScope.launch { settings.setDifficulty(difficulty) }
    }

    /** When the day ends: 0 is midnight, 4am by default (core DayEnd). */
    val dayEndHour: StateFlow<Int> =
        settings.dayEndHour.stateIn(viewModelScope, SharingStarted.Eagerly, DayEnd.DEFAULT_HOUR)

    fun setDayEndHour(hour: Int) {
        viewModelScope.launch { settings.setDayEndHour(hour) }
    }

    /** The last day of the pause running today, or null when not paused. */
    val pausedUntil: StateFlow<LocalDate?> = settings.pausedDays
        .map { Pause.until(it, GameClock.today()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun pause(until: LocalDate) { viewModelScope.launch { settings.pauseUntil(until) } }
    fun resume() { viewModelScope.launch { settings.resumeFromPause() } }

    /**
     * Read-only here, for the hub's one-line summary. The Reminders page changes them through
     * RemindersViewModel, which also re-queues the notifications.
     */
    val reminders: StateFlow<ReminderSettings?> =
        settings.reminders.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val popupStyle: StateFlow<PopupStyle> =
        settings.popupStyle.stateIn(viewModelScope, SharingStarted.Eagerly, PopupStyle.SYSTEM_CARD)

    /** True once a quest was dragged on Today: your own order is kept instead of the usual-time one. */
    val manualOrder: StateFlow<Boolean> =
        settings.manualOrder.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Back to the usual-time order on Today. */
    fun resetOrder() {
        viewModelScope.launch { settings.setManualOrder(false) }
    }

    /** Whether skipped and snoozed quests stay on Today's list. Off: tucked away (the default). */
    val showParked: StateFlow<Boolean> =
        settings.showParked.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setShowParked(show: Boolean) {
        viewModelScope.launch { settings.setShowParked(show) }
    }

    /** Whether Player and Stats share one tab. Off: two tabs (the default). */
    val playerStatsCombined: StateFlow<Boolean> =
        settings.playerStatsCombined.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setPlayerStatsCombined(combined: Boolean) {
        viewModelScope.launch { settings.setPlayerStatsCombined(combined) }
    }

    /** Whether not-needed quests (done earlier in their week or month) stay on Today's list. */
    val showNotNeeded: StateFlow<Boolean> =
        settings.showNotNeeded.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setShowNotNeeded(show: Boolean) {
        viewModelScope.launch { settings.setShowNotNeeded(show) }
    }

    fun setPopupStyle(style: PopupStyle) {
        viewModelScope.launch { settings.setPopupStyle(style) }
    }

    val targets: StateFlow<List<Target>> =
        settings.targets.stateIn(viewModelScope, SharingStarted.Eagerly, Target.defaults)
    val targetStyle: StateFlow<TargetStyle> =
        settings.targetStyle.stateIn(viewModelScope, SharingStarted.Eagerly, TargetStyle.RINGS)

    fun setTargetStyle(style: TargetStyle) {
        viewModelScope.launch { settings.setTargetStyle(style) }
    }

    fun updateTarget(kind: TargetKind, change: (Target) -> Target) {
        viewModelScope.launch { settings.setTargets(targets.value.map { if (it.kind == kind) change(it) else it }) }
    }

    /** Milestones still running, for the Milestones row under Goals & targets. */
    val openMilestones: StateFlow<Int> = habits.state
        .map { game -> game.ledger.milestones.count { it.state == MilestoneState.OPEN } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /**
     * What Health Connect has recorded, by day: smart goals start from it and preview with it.
     * Each day carries the replay's food-diary verdict, so a calorie median prefers complete days
     * the same way the replay does.
     */
    val healthHistory: StateFlow<Map<LocalDate, HealthDay>> = habits.state
        .map { game ->
            game.health.mapValues { (date, day) ->
                game.ledger.days[date]?.diaryComplete?.let { day.copy(diaryComplete = it) } ?: day
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /**
     * Switch a target between Fixed, Ramp and Beat recent. A smart mode records today as its start
     * (and a ramp its baseline, from the recent median), so the past keeps the goals it had.
     */
    fun setGoalMode(kind: TargetKind, mode: GoalMode) {
        val current = targets.value.firstOrNull { it.kind == kind } ?: return
        if (current.mode == mode) {
            // The calorie target's chips also switch it back on from Off.
            if (!current.enabled) updateTarget(kind) { it.copy(enabled = true) }
            return
        }
        val today = GameClock.today()
        updateTarget(kind) { Targets.choose(it, mode, today, healthHistory.value).copy(enabled = true) }
    }

    val calorieRing: StateFlow<CalorieRingStyle> =
        settings.calorieRing.stateIn(viewModelScope, SharingStarted.Eagerly, CalorieRingStyle.BUDGET)

    fun setCalorieRing(style: CalorieRingStyle) {
        viewModelScope.launch { settings.setCalorieRing(style) }
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun setTheme(theme: AppTheme) {
        Bbh.theme = theme
        viewModelScope.launch { settings.setTheme(theme) }
    }

    /** Look-only switches. Applied at once through [Bbh], then saved. */
    fun setRowDensity(density: RowDensity) {
        Bbh.density = density
        viewModelScope.launch { settings.setRowDensity(density) }
    }

    /** Whether Lift shows. Off (the default) only hides it; nothing saved is touched. */
    val liftOn: StateFlow<Boolean> =
        settings.liftOn.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setLiftOn(on: Boolean) {
        // A rest timer still running would buzz later with nothing on screen to explain it.
        if (!on) restClock.skip()
        viewModelScope.launch { settings.setLiftOn(on) }
    }

    fun setLiftPlayful(on: Boolean) {
        Bbh.liftPlayful = on
        viewModelScope.launch { settings.setLiftPlayful(on) }
    }

    fun setDesign(design: Design) {
        Bbh.design = design
        viewModelScope.launch { settings.setDesign(design) }
    }

    fun setPanelFrame(frame: PanelFrame) {
        Bbh.frame = frame
        viewModelScope.launch { settings.setPanelFrame(frame) }
    }

    fun backupFileName() = "breaking-bad-habits-${GameClock.today()}.json"

    fun export(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching {
                // History plus what the game made of it, so the file explains the standing alone.
                val game = habits.state.first()
                val text = store.encode(store.build().withStanding(game.ledger, game.habits))
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                }
                "Progress exported."
            }.getOrElse { "Export failed: ${it.message}" }
        }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                }
                val snap = store.decode(text)
                require(snap.habits.isNotEmpty()) { "that file has no quests in it" }
                store.replaceAll(snap)
                "Imported ${snap.habits.size} quests and ${snap.checkins.size} check-ins."
            }.getOrElse { "Import failed: ${it.message}" }
        }
    }
}
