package com.breakingbadhabits.app.ui.vitals

import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.app.ui.today.UpcomingSheet
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.health.HealthStatus
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.sync.SyncCenter
import com.breakingbadhabits.app.data.sync.SyncStatus
import com.breakingbadhabits.app.ui.components.QuickSyncLine
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.DayCalendar
import com.breakingbadhabits.app.ui.character.PlayerSummary
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Target
import com.breakingbadhabits.core.TargetKind
import com.breakingbadhabits.core.TrendBar
import com.breakingbadhabits.core.TrendPeriod
import com.breakingbadhabits.core.Trends
import com.breakingbadhabits.core.WeightChange
import com.breakingbadhabits.core.XpBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import com.breakingbadhabits.app.ui.components.LabelWithInfo

/**
 * The Stats charts for one period, worked out from the replay and the stored Health Connect days
 * (see core [Trends]). Nothing here is stored.
 */
data class StatsUi(
    val loaded: Boolean = false,
    val period: TrendPeriod = TrendPeriod.MONTH,
    /** The weight chart's days, oldest first, from the first one its line reaches: one slot each. */
    val dates: List<LocalDate> = emptyList(),
    val weights: List<Double?> = emptyList(),
    /** 7-day moving average of the weigh-ins; null where there were none that week. */
    val average: List<Double?> = emptyList(),
    val weightChange: WeightChange? = null,
    val steps: List<TrendBar> = emptyList(),
    /**
     * Null while the calorie target is Off. With Show only the bars have no limit; a day's limit
     * (and red over it) only appears on days the limit was set.
     */
    val calories: List<TrendBar>? = null,
    /** Null while that target is switched off. */
    val activeMinutes: List<TrendBar>? = null,
    val activeCalories: List<TrendBar>? = null,
    val xp: List<XpBar> = emptyList(),
)

private fun statsFor(game: GameState, period: TrendPeriod, targets: List<Target>): StatsUi {
    val ledger = game.ledger
    val today = ledger.today
    val periodDates = Trends.dates(today, period)
    val weights = game.health.values.mapNotNull { d -> d.weighIn?.let { d.date to it } }.toMap()
    // Each chart starts at its own first day with data, not with a blank run before it.
    val dates = Trends.weightDates(weights, periodDates)
    fun bars(kind: TargetKind) = Trends.bars(kind, today, period, ledger.days, game.health)
    fun ifOn(kind: TargetKind) = if (Trends.targetOn(ledger.days, today, kind)) bars(kind) else null
    return StatsUi(
        loaded = true,
        period = period,
        dates = dates,
        weights = dates.map { weights[it] },
        average = Trends.movingAverage(weights, dates),
        weightChange = Trends.weightChange(weights, dates),
        steps = bars(TargetKind.STEPS),
        calories = if (targets.any { it.kind == TargetKind.CALORIES_MAX && it.enabled }) bars(TargetKind.CALORIES_MAX) else null,
        activeMinutes = ifOn(TargetKind.ACTIVE_MINUTES),
        activeCalories = ifOn(TargetKind.ACTIVE_CALORIES),
        xp = Trends.xpBars(ledger, period),
    )
}

@HiltViewModel
class VitalsViewModel @Inject constructor(
    health: HealthConnectManager,
    private val syncCenter: SyncCenter,
    repo: HabitRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val status: StateFlow<HealthStatus> = health.status
    val sync: StateFlow<SyncStatus> =
        syncCenter.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus())

    private val _healthDays = MutableStateFlow<List<HealthDay>>(emptyList())
    val healthDays: StateFlow<List<HealthDay>> = _healthDays.asStateFlow()

    /** Week, month or three months; a month to start with. Not saved: it's how you look, not a setting. */
    private val period = MutableStateFlow(TrendPeriod.MONTH)

    val stats: StateFlow<StatsUi> = combine(repo.state, period, settings.targets) { game, p, t -> statsFor(game, p, t) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUi())

    /** The replay and the measured days, for the calendar and the Day summary. */
    val game: StateFlow<GameState?> = repo.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPeriod(p: TrendPeriod) {
        period.value = p
    }

    val permissionContract = health.permissionContract()
    val permissions = health.permissions

    init {
        viewModelScope.launch { health.refreshStatus() }
        viewModelScope.launch {
            repo.healthDays.collect { list -> _healthDays.value = list.sortedByDescending { it.date }.take(14) }
        }
    }

    fun syncNow() = syncCenter.syncNow()

    /** Pause or unpause a day still to come, from the Coming up sheet. */
    fun setDayPaused(date: LocalDate, pause: Boolean) {
        viewModelScope.launch { settings.setDayPaused(date, pause) }
    }
}

/**
 * The Stats tab (route "vitals", its old name): today's numbers, then how things went over a
 * week, a month or three months: weight, steps, calories, active time, XP, heat, all drawn
 * from what is already stored. How syncing went, source by source, is in Settings → Sync &
 * connections ([onOpenSync]); here it's one line.
 */
@Composable
fun VitalsScreen(
    onOpenSync: () -> Unit,
    /** Opens a past day's check-ins for editing (the Day summary's button). */
    onEditDay: (LocalDate) -> Unit,
    /** Opens the quest editor, from a quest in Coming up. */
    onEditQuest: (Long) -> Unit = {},
    /**
     * The combined Player tab (Settings → Look → Player and Stats: Combined): a player summary
     * on top and the XP and heat charts first. Everything else is as on Stats. Looks only.
     */
    combined: Boolean = false,
    vm: VitalsViewModel = hiltViewModel(),
) {
    val status by vm.status.collectAsStateWithLifecycle()
    val days by vm.healthDays.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val game by vm.game.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(vm.permissionContract) { vm.syncNow() }
    /** The day whose summary is open, from the calendar. */
    var picked by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        if (combined) {
            ScreenHeader("Player", subtitle = "Where you stand, and how you got here", edge = 0.dp)
            PlayerSummary(onEditDay = onEditDay)
        } else {
            ScreenHeader("Stats", subtitle = "How you're doing over time", edge = 0.dp)
        }
        game?.let { g -> DayCalendarPanel(g.ledger, g.habits, onPick = { picked = it.toString() }) }
        when (status) {
            HealthStatus.CONNECTED -> QuickSyncLine(sync, onSync = vm::syncNow, onOpen = onOpenSync)
            HealthStatus.NEEDS_PERMISSION -> SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
                LabelWithInfo("Reads steps, food, weight, workouts", "Let the app read steps, nutrition, weight " +
                    "and workouts. It never writes anything back.", style = BbhType.BodySmall)
                Button(onClick = { launcher.launch(vm.permissions) }) { Text("Connect Health Connect") }
            }
            HealthStatus.NEEDS_UPDATE -> SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
                Text("Health Connect needs an update from the Play Store first.", style = BbhType.BodySmall)
            }
            HealthStatus.UNAVAILABLE -> SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
                Text("Health Connect isn't available on this phone.", style = BbhType.BodySmall)
            }
        }

        val today = days.firstOrNull { it.date == GameClock.today() }
        SystemPanel(Modifier.fillMaxWidth(), title = "TODAY") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(today?.steps?.let { "%,d".format(it) } ?: "—", "Steps", Modifier.weight(1f), color = Bbh.Primary)
                StatTile(today?.caloriesIn?.let { "%,.0f".format(it) } ?: "—", "kcal eaten", Modifier.weight(1f))
                StatTile(today?.weighIn?.let { "%.1f".format(it) } ?: "—", "lb", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(today?.mealsLogged?.takeIf { it > 0 }?.toString() ?: "—", "Food entries", Modifier.weight(1f))
                StatTile(today?.exercises?.takeIf { it.isNotEmpty() }?.joinToString { it.label } ?: "—", "Workouts",
                    Modifier.weight(2f))
            }
        }

        // ---- over time
        PeriodSwitch(stats.period, onPick = vm::setPeriod)
        if (stats.loaded) {
            if (combined) {
                XpChart(stats.xp, stats.period)
                HeatChart(stats.xp, stats.period)
            }
            WeightChart(stats)
            TargetChart(TargetKind.STEPS, "STEPS", stats.steps, stats.period,
                "Steps from your phone or watch show up here once Health Connect sends them.")
            stats.calories?.let {
                TargetChart(TargetKind.CALORIES_MAX, "CALORIES", it, stats.period,
                    "Log food in Cronometer and each day's total shows up here, against your limit when you set one.")
            }
            stats.activeMinutes?.let {
                TargetChart(TargetKind.ACTIVE_MINUTES, "ACTIVE TIME", it, stats.period,
                    "Workouts from Health Connect show up here as minutes a day.")
            }
            stats.activeCalories?.let {
                TargetChart(TargetKind.ACTIVE_CALORIES, "ACTIVITY BURN", it, stats.period,
                    "Activity calories from Health Connect show up here.")
            }
            if (!combined) {
                XpChart(stats.xp, stats.period)
                HeatChart(stats.xp, stats.period)
            }
        }
    }

    val g = game
    val day = picked?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    if (g != null && day != null && day.isAfter(g.ledger.today)) {
        // A day still to come: what it will ask for, read-only.
        val delta = remember(g, day) { g.ledger.upcomingDelta(day, g.habits) }
        if (delta != null) UpcomingSheet(
            g.ledger.today, delta, paused = g.ledger.isPaused(day),
            onSetPaused = { vm.setDayPaused(day, it) },
            onEdit = { id -> picked = null; onEditQuest(id) },
            onDismiss = { picked = null },
        )
    } else if (g != null && day != null) {
        val report = remember(g, day) { DayCalendar.report(g.ledger, g.health, day) }
        DaySummarySheet(
            report,
            onEdit = {
                picked = null
                onEditDay(day)
            },
            onDismiss = { picked = null },
        )
    }
}
