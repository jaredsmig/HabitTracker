package com.breakingbadhabits.app.ui.vitals

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.health.BackgroundAccess
import com.breakingbadhabits.app.data.health.FoodEntry
import com.breakingbadhabits.app.data.health.HealthStatus
import com.breakingbadhabits.app.data.health.SyncReport
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.HealthDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class VitalsViewModel @Inject constructor(
    private val health: HealthConnectManager,
    repo: HabitRepository,
) : ViewModel() {
    val status: StateFlow<HealthStatus> = health.status
    val error: StateFlow<String?> = health.lastError
    val report: StateFlow<SyncReport?> = health.report
    val todayFood: StateFlow<List<FoodEntry>> = health.todayFood

    fun openHealthConnect(context: android.content.Context) {
        runCatching { context.startActivity(health.settingsIntent()) }
    }
    private val _healthDays = MutableStateFlow<List<HealthDay>>(emptyList())
    val healthDays: StateFlow<List<HealthDay>> = _healthDays.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    val permissionContract = health.permissionContract()
    val permissions = health.permissions

    val background: StateFlow<BackgroundAccess> = health.background
    val backgroundPermission = setOf(health.backgroundPermission)

    fun refreshBackground() {
        viewModelScope.launch { health.refreshBackgroundAccess() }
    }

    init {
        refreshBackground()
        viewModelScope.launch { health.refreshStatus() }
        viewModelScope.launch {
            repo.healthDays.collect { list -> _healthDays.value = list.sortedByDescending { it.date }.take(14) }
        }
    }

    fun sync() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            try { health.sync(days = 30) } finally { _syncing.value = false }
        }
    }
}

@Composable
fun VitalsScreen(vm: VitalsViewModel = hiltViewModel()) {
    val status by vm.status.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val days by vm.healthDays.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val food by vm.todayFood.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(vm.permissionContract) { vm.sync() }
    val background by vm.background.collectAsStateWithLifecycle()
    val backgroundLauncher = rememberLauncherForActivityResult(vm.permissionContract) { vm.refreshBackground() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        ScreenHeader("Vitals", subtitle = "What your phone measured", edge = 0.dp)
        SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
            when (status) {
                HealthStatus.CONNECTED -> {
                    Text("Connected. Steps, food (Cronometer), weight and workouts sync each time you open the app.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = vm::sync, enabled = !syncing) { Text(if (syncing) "Syncing…" else "Sync now") }
                        OutlinedButton(onClick = {
                            // (A new data type added by an update shows as not allowed until you grant it.)
                            // All granted → the HC dialog has nothing to ask and returns at once,
                            // which looked like a dead button. Open Health Connect itself instead.
                            if (report?.granted?.values?.all { it } == true) vm.openHealthConnect(context)
                            else launcher.launch(vm.permissions)
                        }) { Text("Permissions") }
                    }
                }
                HealthStatus.NEEDS_PERMISSION -> {
                    Text("Let the app read steps, nutrition, weight and workouts. It never writes anything back.")
                    Button(onClick = { launcher.launch(vm.permissions) }) { Text("Connect Health Connect") }
                }
                HealthStatus.NEEDS_UPDATE -> Text("Health Connect needs an update from the Play Store first.")
                HealthStatus.UNAVAILABLE -> Text("Health Connect isn't available on this phone.")
            }
            if (status == HealthStatus.CONNECTED) {
                when (background) {
                    BackgroundAccess.GRANTED ->
                        Text("✓ Background sync is on: quests and targets update about hourly with the app closed.",
                            fontSize = 12.sp)
                    BackgroundAccess.NOT_GRANTED -> {
                        Text("Background sync is off. Allow it and quests can complete themselves without " +
                            "opening the app.", color = Bbh.Hazmat, fontSize = 12.sp)
                        OutlinedButton(onClick = { backgroundLauncher.launch(vm.backgroundPermission) }) {
                            Text("Allow background sync")
                        }
                    }
                    BackgroundAccess.UNSUPPORTED ->
                        Text("This phone's Health Connect can't be read in the background, so syncing happens " +
                            "when you open the app.", color = Bbh.TextDim, fontSize = 12.sp)
                }
            }
            report?.let { r -> SyncSummary(r) }
            if (report == null) error?.let { Text("Last sync failed: $it", color = Bbh.Heat, fontSize = 12.sp) }
            Text("In Cronometer: Settings → Health Connect → turn on nutrition export.", color = Bbh.TextDim, fontSize = 12.sp)
        }

        val today = days.firstOrNull { it.date == LocalDate.now() }
        SystemPanel(Modifier.fillMaxWidth(), title = "TODAY") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(today?.steps?.let { "%,d".format(it) } ?: "—", "Steps", Modifier.weight(1f), color = Bbh.Primary)
                StatTile(today?.caloriesIn?.let { "%,.0f".format(it) } ?: "—", "kcal eaten", Modifier.weight(1f))
                StatTile(today?.weightLb?.let { "%.1f".format(it) } ?: "—", "lb", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(today?.mealsLogged?.takeIf { it > 0 }?.toString() ?: "—", "Meals", Modifier.weight(1f))
                StatTile(today?.exercises?.takeIf { it.isNotEmpty() }?.joinToString { it.label } ?: "—", "Workouts",
                    Modifier.weight(2f))
            }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "FOOD LOG RECEIVED TODAY") {
            if (food.isEmpty()) {
                Text("Nothing from Health Connect yet today. Log something in Cronometer, open Cronometer once so it " +
                    "exports, then tap Sync now. In Cronometer, Health Connect needs Nutrition allowed for export.",
                    color = Bbh.TextDim, fontSize = 13.sp)
            } else {
                val fmt = DateTimeFormatter.ofPattern("h:mm a")
                Text("${food.size} entr${if (food.size == 1) "y" else "ies"} → counted as ${today?.mealsLogged ?: 0} " +
                    "meal${if (today?.mealsLogged == 1) "" else "s"}", fontWeight = FontWeight.Bold)
                food.take(40).forEach { e ->
                    Text(
                        listOfNotNull(
                            e.time.format(fmt), e.mealType, e.name?.takeIf { it.isNotBlank() },
                            e.kcal?.let { "%,.0f kcal".format(it) }, "via ${e.source}",
                        ).joinToString(" · "),
                        fontSize = 12.sp, fontFamily = SystemFont,
                    )
                }
                Text("This is exactly what the source app sent, one line per record.", color = Bbh.TextDim, fontSize = 11.sp)
            }
        }

        if (days.isEmpty()) {
            EmptyState(
                emoji = "📡",
                title = "Nothing synced yet",
                body = "Once Health Connect is connected, the last two weeks of steps, food and weight show up here.",
            )
        } else {
            SystemPanel(Modifier.fillMaxWidth(), title = "LAST 14 DAYS") {
                Row(Modifier.fillMaxWidth()) {
                    listOf("Day" to 1.1f, "Steps" to 1f, "kcal" to 1f, "lb" to .8f).forEach { (h, w) ->
                        Text(h.uppercase(), Modifier.weight(w), style = BbhType.Label, letterSpacing = 1.sp, color = Bbh.Muted)
                    }
                }
                days.forEachIndexed { i, d ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.xs))
                            .background(if (i % 2 == 0) Bbh.Surface2 else Color.Transparent)
                            .padding(vertical = Space.xs),
                    ) {
                        Text(d.date.format(DateTimeFormatter.ofPattern("EEE M/d")), Modifier.weight(1.1f), style = BbhType.Caption)
                        Text(d.steps?.let { "%,d".format(it) } ?: "—", Modifier.weight(1f), style = BbhType.Caption)
                        Text(d.caloriesIn?.let { "%,.0f".format(it) } ?: "—", Modifier.weight(1f), style = BbhType.Caption)
                        Text(d.weightLb?.let { "%.1f".format(it) } ?: "—", Modifier.weight(.8f), style = BbhType.Caption)
                    }
                }
            }
        }
    }
}

/** Exactly what the last sync saw: per type, whether it's allowed and how many days had data. */
@Composable
private fun SyncSummary(r: SyncReport) {
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(r.at))
    Text("Last sync $time · looked at ${r.days} days", fontFamily = SystemFont, fontSize = 12.sp, color = Bbh.TextDim)
    r.error?.let { Text("Sync failed: $it", color = Bbh.Heat, fontSize = 12.sp) }
    if (r.granted.isNotEmpty()) {
        listOf("Steps", "Food", "Weight", "Workouts", "Activity burn").forEach { type ->
            val allowed = r.granted[type] == true
            val days = r.found[type]
            Text(
                when {
                    !allowed -> "✗ $type: not allowed. Tap Permissions."
                    days == null -> "· $type: allowed"
                    days == 0 -> "○ $type: allowed, but Health Connect has none. Is the source app sharing to it?"
                    else -> "✓ $type: found on $days day${if (days == 1) "" else "s"}"
                },
                fontSize = 12.sp,
                color = when {
                    !allowed -> Bbh.Heat
                    days == 0 -> Bbh.Hazmat
                    else -> Bbh.Text
                },
            )
        }
    }
}
