package com.breakingbadhabits.app.ui.character

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.PauseControl
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.milestones.MilestonesPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.app.ui.today.heatColor
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.Leveling
import com.breakingbadhabits.core.Pause
import com.breakingbadhabits.core.Rank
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, top = Space.md, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        // The hero: who you are right now.
        BbhCard(Modifier.fillMaxWidth(), contentPadding = Space.lg) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Box(
                    Modifier.size(200.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Bbh.Primary.copy(alpha = .18f), Color.Transparent))),
                    contentAlignment = Alignment.Center,
                ) { Avatar(ledger.rank, size = 184.dp) }
                Text("LV ${ledger.level.level} · RANK ${ledger.rank.ordinal + 1} OF ${Rank.entries.size}",
                    style = BbhType.Label, color = Bbh.Primary)
                Text(ledger.rank.title, style = BbhType.ScreenTitle, fontSize = 26.sp, color = Bbh.Text,
                    textAlign = TextAlign.Center)
                Text(ledger.rank.tagline, style = BbhType.BodySmall, color = Bbh.Muted, textAlign = TextAlign.Center)
                TextButton(onClick = { guide = true }) { Text("How does this work?", color = Bbh.Primary) }
            }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "STATUS") {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Level ${ledger.level.level}", style = BbhType.Title, modifier = Modifier.weight(1f))
                Text("${ledger.level.xpIntoLevel} / ${ledger.level.xpForLevel} XP", style = BbhType.Caption, color = Bbh.Muted)
            }
            MeterBar(ledger.level.fraction)
            ledger.rank.next?.let {
                Text("Next rank: ${it.title} at level ${it.minLevel}", color = Bbh.Hazmat, style = BbhType.BodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(NumberFormat.getIntegerInstance().format(ledger.totalXp), "Total XP", Modifier.weight(1f),
                    color = Bbh.Primary)
                StatTile(money.format(ledger.cash), "Cash stacked", Modifier.weight(1f), color = Bbh.Cash)
                StatTile("${ledger.cleanStreak}", "Clean days", Modifier.weight(1f), color = Bbh.Rust)
            }
        }

        XpPanel(ledger, game?.habits.orEmpty())

        MilestonesPanel(ledger.milestones, onOpenAll = onMilestones)

        HeatPanel(ledger, pausedUntil, onPause = vm::pause, onResume = vm::resume)

        SystemPanel(Modifier.fillMaxWidth(), title = "THE LADDER") {
            Rank.entries.forEach { r ->
                val reached = ledger.level.level >= r.minLevel
                val current = r == ledger.rank
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                        .background(if (current) Bbh.Primary.copy(alpha = .12f) else Color.Transparent)
                        .padding(horizontal = Space.sm, vertical = Space.xs + Space.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (reached) "■" else "□", color = if (reached) Bbh.Primary else Bbh.Muted, fontFamily = SystemFont)
                    Text("  LV ${r.minLevel}", Modifier.width(64.dp), color = Bbh.Muted, style = BbhType.Label,
                        letterSpacing = 1.sp)
                    Text(r.title, style = BbhType.Body, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (reached) Bbh.Text else Bbh.Muted)
                }
            }
        }
    }
}

/**
 * How XP works, with your own numbers: what a quest pays, what a good day of your list is worth,
 * how far the next level is, today's XP so far, and the heat tax or Classic drain when they apply.
 */
@Composable
private fun XpPanel(ledger: Ledger, habits: List<Habit>) {
    val rules = ledger.rules
    // Today's tax comes from the heat the day started at, the same as the replay uses.
    val todayHeat = HeatLevel.of(ledger.day(ledger.today)?.heatAtStart ?: ledger.heat)
    val tax = rules.taxPercent(todayHeat)
    val multiplier = rules.xpMultiplier(todayHeat)
    val goodDay = Leveling.goodDayXpFor(habits)
    val todayXp = ledger.day(ledger.today)?.xp ?: 0L
    val next = ledger.level.level + 1
    val daysLeft = Leveling.goodDaysToNext(ledger.totalXp, goodDay, multiplier)
    val count = NumberFormat.getIntegerInstance()

    SystemPanel(Modifier.fillMaxWidth(), title = "HOW XP WORKS") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("+${Leveling.XP_PER_QUEST} XP", style = BbhType.Title, color = Bbh.Primary, fontFamily = SystemFont)
            Spacer(Modifier.width(Space.sm))
            Text("for each quest you finish", style = BbhType.Body, color = Bbh.Text)
        }
        Text(
            "A quest done more than once a day pays its share each time: Brush teeth 0/2 pays " +
                "+${Leveling.questXp(1, 2)} a brush. A make-up pays the same. Nothing else pays: no streak or " +
                "perfect-day bonus, and targets are just measures. Milestones pay their own one-off reward.",
            style = BbhType.Caption, color = Bbh.Muted,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatTile("+" + count.format(todayXp), "XP today", Modifier.weight(1f), color = Bbh.Primary)
            StatTile(count.format(goodDay), "A good day", Modifier.weight(1f), color = Bbh.Crystal)
            StatTile(count.format(ledger.level.xpToGo), "XP to level $next", Modifier.weight(1f), color = Bbh.Hazmat)
        }
        if (daysLeft != null) {
            Text("${Leveling.goodDaysText(daysLeft)} to Level $next", style = BbhType.Body, color = Bbh.Hazmat,
                fontWeight = FontWeight.SemiBold)
        }
        Text(
            "A good day is every quest due that day done: about ${Leveling.questsPerDay(goodDay)} quests on your list. " +
                "Levels are sized for ${Leveling.TYPICAL_QUESTS} quests a day (${Leveling.GOOD_DAY_XP} XP): level 1 " +
                "takes one good day, each level a little more, and from level ${Leveling.FLAT_FROM_LEVEL} every " +
                "level takes a week.",
            style = BbhType.Caption, color = Bbh.Muted,
        )
        if (tax > 0) {
            Text(
                "Heat tax: −$tax% while ${todayHeat.label}. A quest pays " +
                    "${Math.round(Leveling.XP_PER_QUEST * multiplier)} XP until you cool off.",
                style = BbhType.BodySmall, color = heatColor(todayHeat), fontWeight = FontWeight.SemiBold,
            )
        }
        if (rules.drainPercent(HeatLevel.HOT) > 0 || rules.drainPercent(HeatLevel.WANTED) > 0) {
            Text(
                "${rules.style.label} drain: at your level a night that ends Hot takes " +
                    "${rules.xpDrain(HeatLevel.HOT.min, ledger.totalXp)} XP, Wanted " +
                    "${rules.xpDrain(HeatLevel.WANTED.min, ledger.totalXp)}." +
                    if (ledger.tonightDrain > 0) " Tonight: −${ledger.tonightDrain} XP if the day ended now." else "",
                style = BbhType.Caption, color = Bbh.Danger, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun HeatPanel(ledger: Ledger, pausedUntil: LocalDate?, onPause: (LocalDate) -> Unit, onResume: () -> Unit) {
    val level = ledger.heatLevel
    val rules = ledger.rules
    SystemPanel(Modifier.fillMaxWidth(), title = "HEAT", accent = heatColor(level)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(level.label, style = BbhType.Title, color = heatColor(level), modifier = Modifier.weight(1f))
            Text("${ledger.heat} / 100", style = BbhType.Caption, color = Bbh.Muted)
        }
        MeterBar(ledger.heat / 100f, color = heatColor(level))
        Text(rules.blurb(level), color = Bbh.Text, style = BbhType.BodySmall)
        Text(
            "A day with everything missed adds ${Ledger.HEAT_FOR_BLANK_DAY}; half missed adds " +
                "${Ledger.heatFor(misses = 1, skips = 0, judged = 2)}. A skip costs a third of a miss. A perfect day burns off " +
                "${Ledger.HEAT_COOL_PERFECT}; any work burns off ${Ledger.HEAT_COOL_ACTIVE}." +
                if (rules.dailyDecay > 0) " It also fades by ${rules.dailyDecay} a day on its own." else "",
            color = Bbh.Muted, style = BbhType.Caption,
        )
        if (rules.drainPercent(HeatLevel.HOT) > 0 || rules.drainPercent(HeatLevel.WANTED) > 0) {
            // Classic's level-down rule, set apart: it is the one way to lose progress.
            Text(
                "A night that ends Hot drains ${rules.drainPercent(HeatLevel.HOT)}% of your level's XP span; Wanted " +
                    "drains ${rules.drainPercent(HeatLevel.WANTED)}%. Stay hot and you can drop a level.",
                color = Bbh.Danger, style = BbhType.Caption, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                    .background(Bbh.Danger.copy(alpha = .12f)).padding(Space.sm),
            )
        }
        if (rules.shields) {
            Text("🛡 Shields: ${ledger.shields} of ${rules.maxShields}", fontWeight = FontWeight.Bold, color = Bbh.Crystal)
            Text(
                "A shield takes a day of missed quests for you: no heat, no broken streaks. " +
                    if (ledger.shields >= rules.maxShields) "You are holding the most you can."
                    else "Next one in ${rules.perfectDaysPerShield - ledger.shieldProgress} perfect " +
                        "day${if (rules.perfectDaysPerShield - ledger.shieldProgress == 1) "" else "s"}.",
                color = Bbh.Muted, style = BbhType.Caption,
            )
        }
        if (rules.redemption) {
            Text(
                "At ${rules.redemptionFromHeat} heat or more, finishing ${rules.redemptionQuests} quests in a day burns " +
                    "off ${rules.redemptionCool} extra.",
                color = Bbh.Muted, style = BbhType.Caption,
            )
        }
        ledger.purity?.let { Text("Purity (last 7 days): %.1f%%".format(it), color = Bbh.Crystal) }
        Text("Penalty style: ${rules.style.label}. Change it in Settings.", color = Bbh.TextDim, fontSize = 12.sp)
        PauseControl(pausedUntil, onPause, onResume)
    }
}
