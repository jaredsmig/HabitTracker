package com.breakingbadhabits.app.ui.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.breakingbadhabits.app.ui.components.GameGuideDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.ui.components.Avatar
import com.breakingbadhabits.app.ui.components.ElementTile
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.PauseControl
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.milestones.MilestonesPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.app.ui.today.heatColor
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.Pause
import com.breakingbadhabits.core.Rank
import com.breakingbadhabits.core.Stat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class CharacterViewModel @Inject constructor(
    repo: HabitRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<GameState?> = repo.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The last day of the pause running today, or null when not paused. */
    val pausedUntil: StateFlow<LocalDate?> = settings.pausedDays
        .map { Pause.until(it, LocalDate.now()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun pause(until: LocalDate) { viewModelScope.launch { settings.pauseUntil(until) } }
    fun resume() { viewModelScope.launch { settings.resumeFromPause() } }
}

@Composable
fun CharacterScreen(onMilestones: () -> Unit, vm: CharacterViewModel = hiltViewModel()) {
    val game by vm.state.collectAsStateWithLifecycle()
    val ledger = game?.ledger ?: return
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }
    if (guide) GameGuideDialog(rules = ledger.rules, onDismiss = { guide = false })
    val money = NumberFormat.getCurrencyInstance(java.util.Locale.US).apply { maximumFractionDigits = 0 }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(ledger.rank, size = 200.dp)
        Text(ledger.rank.title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(ledger.rank.tagline, color = Bbh.TextDim, textAlign = TextAlign.Center)
        TextButton(onClick = { guide = true }) { Text("How does this work?", color = Bbh.Crystal) }

        SystemPanel(Modifier.fillMaxWidth(), title = "STATUS") {
            Text("Level ${ledger.level.level}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            MeterBar(ledger.level.fraction)
            Text("${ledger.level.xpIntoLevel} / ${ledger.level.xpForLevel} XP to level ${ledger.level.level + 1}",
                color = Bbh.TextDim, fontFamily = SystemFont, fontSize = 12.sp)
            ledger.rank.next?.let {
                Text("Next rank: ${it.title} at level ${it.minLevel}", color = Bbh.Hazmat, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatBlock("Total XP", NumberFormat.getIntegerInstance().format(ledger.totalXp))
                StatBlock("Cash stacked", money.format(ledger.cash))
                StatBlock("Clean days", "${ledger.cleanStreak}")
            }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "ATTRIBUTES") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat.entries.forEach { s ->
                    ElementTile(s.symbol, s.number, s.label, size = 72.dp, value = "${ledger.statLevel(s)}")
                }
            }
        }

        MilestonesPanel(ledger.milestones, onOpenAll = onMilestones)

        HeatPanel(ledger, pausedUntil, onPause = vm::pause, onResume = vm::resume)

        SystemPanel(Modifier.fillMaxWidth(), title = "THE LADDER") {
            Rank.entries.forEach { r ->
                val reached = ledger.level.level >= r.minLevel
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (reached) "■" else "□", color = if (reached) Bbh.Crystal else Bbh.TextDim, fontFamily = SystemFont)
                    Text("  Lv ${r.minLevel}", Modifier.padding(end = 8.dp), color = Bbh.TextDim, fontFamily = SystemFont, fontSize = 12.sp)
                    Text(r.title, fontWeight = if (r == ledger.rank) FontWeight.Bold else FontWeight.Normal,
                        color = if (reached) Bbh.Text else Bbh.TextDim)
                }
            }
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(label, color = Bbh.TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun HeatPanel(ledger: Ledger, pausedUntil: LocalDate?, onPause: (LocalDate) -> Unit, onResume: () -> Unit) {
    val level = ledger.heatLevel
    val rules = ledger.rules
    SystemPanel(Modifier.fillMaxWidth(), title = "HEAT", accent = heatColor(level)) {
        Text("${level.label} · ${ledger.heat}/100", fontWeight = FontWeight.Bold, color = heatColor(level))
        MeterBar(ledger.heat / 100f, color = heatColor(level))
        Text(rules.blurb(level), color = Bbh.TextDim, fontSize = 13.sp)
        Text(
            "A day with everything missed adds ${Ledger.HEAT_FOR_BLANK_DAY}; half missed adds " +
                "${Ledger.heatFor(misses = 1, skips = 0, judged = 2)}. A skip costs a third of a miss. A perfect day burns off " +
                "${Ledger.HEAT_COOL_PERFECT}; any work burns off ${Ledger.HEAT_COOL_ACTIVE}." +
                if (rules.dailyDecay > 0) " It also fades by ${rules.dailyDecay} a day on its own." else "",
            color = Bbh.TextDim, fontSize = 12.sp,
        )
        if (rules.drainPercent(HeatLevel.HOT) > 0 || rules.drainPercent(HeatLevel.WANTED) > 0) {
            Text(
                "A night that ends Hot drains ${rules.drainPercent(HeatLevel.HOT)}% of your level's XP span; Wanted " +
                    "drains ${rules.drainPercent(HeatLevel.WANTED)}%. Stay hot and you can drop a level.",
                color = Bbh.Heat, fontSize = 12.sp,
            )
        }
        if (rules.shields) {
            Text("🛡 Shields: ${ledger.shields} of ${rules.maxShields}", fontWeight = FontWeight.Bold, color = Bbh.Crystal)
            Text(
                "A shield takes a day of missed quests for you: no heat, no broken streaks. " +
                    if (ledger.shields >= rules.maxShields) "You are holding the most you can."
                    else "Next one in ${rules.perfectDaysPerShield - ledger.shieldProgress} perfect " +
                        "day${if (rules.perfectDaysPerShield - ledger.shieldProgress == 1) "" else "s"}.",
                color = Bbh.TextDim, fontSize = 12.sp,
            )
        }
        if (rules.redemption) {
            Text(
                "At ${rules.redemptionFromHeat} heat or more, finishing ${rules.redemptionQuests} quests in a day burns " +
                    "off ${rules.redemptionCool} extra.",
                color = Bbh.TextDim, fontSize = 12.sp,
            )
        }
        ledger.purity?.let { Text("Purity (last 7 days): %.1f%%".format(it), color = Bbh.Crystal) }
        Text("Penalty style: ${rules.style.label}. Change it in Settings.", color = Bbh.TextDim, fontSize = 12.sp)
        PauseControl(pausedUntil, onPause, onResume)
    }
}
