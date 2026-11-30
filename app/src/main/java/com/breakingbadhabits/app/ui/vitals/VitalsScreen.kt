package com.breakingbadhabits.app.ui.vitals

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.health.HealthStatus
import com.breakingbadhabits.app.data.sync.SyncCenter
import com.breakingbadhabits.app.data.sync.SyncStatus
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.QuickSyncLine
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.HealthDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class VitalsViewModel @Inject constructor(
    health: HealthConnectManager,
    private val syncCenter: SyncCenter,
    repo: HabitRepository,
) : ViewModel() {
    val status: StateFlow<HealthStatus> = health.status
    val sync: StateFlow<SyncStatus> =
        syncCenter.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus())

    private val _healthDays = MutableStateFlow<List<HealthDay>>(emptyList())
    val healthDays: StateFlow<List<HealthDay>> = _healthDays.asStateFlow()

    val permissionContract = health.permissionContract()
    val permissions = health.permissions

    init {
        viewModelScope.launch { health.refreshStatus() }
        viewModelScope.launch {
            repo.healthDays.collect { list -> _healthDays.value = list.sortedByDescending { it.date }.take(14) }
        }
    }

    fun syncNow() = syncCenter.syncNow()
}

/**
 * What your phone measured: today's numbers and the last two weeks. How syncing went, source by
 * source, is in Settings → Sync & connections ([onOpenSync]); here it's one line.
 */
@Composable
fun VitalsScreen(onOpenSync: () -> Unit, vm: VitalsViewModel = hiltViewModel()) {
    val status by vm.status.collectAsStateWithLifecycle()
    val days by vm.healthDays.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(vm.permissionContract) { vm.syncNow() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        ScreenHeader("Vitals", subtitle = "What your phone measured", edge = 0.dp)
        when (status) {
            HealthStatus.CONNECTED -> QuickSyncLine(sync, onSync = vm::syncNow, onOpen = onOpenSync)
            HealthStatus.NEEDS_PERMISSION -> SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
                Text("Let the app read steps, nutrition, weight and workouts. It never writes anything back.",
                    style = BbhType.BodySmall)
                Button(onClick = { launcher.launch(vm.permissions) }) { Text("Connect Health Connect") }
            }
            HealthStatus.NEEDS_UPDATE -> SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
                Text("Health Connect needs an update from the Play Store first.", style = BbhType.BodySmall)
            }
            HealthStatus.UNAVAILABLE -> SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
                Text("Health Connect isn't available on this phone.", style = BbhType.BodySmall)
            }
        }

        val today = days.firstOrNull { it.date == LocalDate.now() }
        SystemPanel(Modifier.fillMaxWidth(), title = "TODAY") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(today?.steps?.let { "%,d".format(it) } ?: "—", "Steps", Modifier.weight(1f), color = Bbh.Primary)
                StatTile(today?.caloriesIn?.let { "%,.0f".format(it) } ?: "—", "kcal eaten", Modifier.weight(1f))
                StatTile(today?.weightLb?.let { "%.1f".format(it) } ?: "—", "lb", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(today?.mealsLogged?.takeIf { it > 0 }?.toString() ?: "—", "Food entries", Modifier.weight(1f))
                StatTile(today?.exercises?.takeIf { it.isNotEmpty() }?.joinToString { it.label } ?: "—", "Workouts",
                    Modifier.weight(2f))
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
