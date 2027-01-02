package com.breakingbadhabits.app.ui.character

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.app.ui.today.heatColor
import com.breakingbadhabits.core.DayWorth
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
import com.breakingbadhabits.app.ui.components.LabelWithInfo
import com.breakingbadhabits.app.ui.components.HintLine
import com.breakingbadhabits.app.ui.components.InfoTip
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState

@HiltViewModel
class CharacterViewModel @Inject constructor(
    repo: HabitRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<GameState?> = repo.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The last day of the pause running today, or null when not paused. */
    val pausedUntil: StateFlow<LocalDate?> = settings.pausedDays
        .map { Pause.until(it, GameClock.today()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun pause(until: LocalDate) { viewModelScope.launch { settings.pauseUntil(until) } }
    fun resume() { viewModelScope.launch { settings.resumeFromPause() } }
}

@Composable
fun CharacterScreen(vm: CharacterViewModel = hiltViewModel(), onEditDay: (LocalDate) -> Unit = {}) {
    val game by vm.state.collectAsStateWithLifecycle()
    val ledger = game?.ledger ?: return
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }
    if (guide) GameGuideDialog(rules = ledger.rules, onDismiss = { guide = false })
    // The score audit: a line per day, opened by tapping XP, level, heat or purity; a day opens its Day summary.
    var audit by remember { mutableStateOf(false) }
    if (audit) ScoreAuditSheet(ledger, game?.health.orEmpty(),
        onEditDay = { audit = false; onEditDay(it) }, onDismiss = { audit = false })
    val openAudit: () -> Unit = { audit = true }
    var why by remember { mutableStateOf(false) }
    if (why) ScoreWhySheet(ledger, onDismiss = { why = false })
    val openWhy: () -> Unit = { why = true }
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
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                    .clickable(onClickLabel = "Show the score audit", onClick = openAudit),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text("Level ${ledger.level.level}", style = BbhType.Title, modifier = Modifier.weight(1f))
                Text("${ledger.level.xpIntoLevel} / ${ledger.level.xpForLevel} XP", style = BbhType.Caption, color = Bbh.Muted)
            }
            MeterBar(ledger.level.fraction)
            AuditLink(openAudit)
            ledger.rank.next?.let {
                Text("Next rank: ${it.title} at level ${it.minLevel}", color = Bbh.Hazmat, style = BbhType.BodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(NumberFormat.getIntegerInstance().format(ledger.totalXp), "Total XP ›",
                    Modifier.weight(1f).clip(RoundedCornerShape(Radius.md))
                        .clickable(onClickLabel = "Show the score audit", onClick = openAudit),
                    color = Bbh.Primary)
                StatTile(money.format(ledger.cash), "Cash stacked", Modifier.weight(1f), color = Bbh.Cash)
                StatTile("${ledger.cleanStreak}", "Clean days", Modifier.weight(1f), color = Bbh.Rust)
            }
        }

        XpPanel(ledger, game?.habits.orEmpty(), onAudit = openAudit, onWhy = openWhy)

        HeatPanel(ledger, pausedUntil, onPause = vm::pause, onResume = vm::resume, onAudit = openAudit, onWhy = openWhy)

        LadderPanel(ledger)
    }
}

/** Every rank and the level it starts at, with the one you hold picked out. */
@Composable
private fun LadderPanel(ledger: Ledger) {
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

/**
 * How XP works, with your own numbers: what a day pays (its share done), the perfect-day boost,
 * how far the next level is, today's XP so far, the heat tax, and what tonight would cost.
 */
@Composable
private fun XpPanel(ledger: Ledger, @Suppress("UNUSED_PARAMETER") habits: List<Habit>, onAudit: () -> Unit, onWhy: () -> Unit) {
    val rules = ledger.rules
    // Today's tax comes from the heat the day started at, the same as the replay uses.
    val todayHeat = HeatLevel.of(ledger.day(ledger.today)?.heatAtStart ?: ledger.heat)
    val tax = rules.taxPercent(todayHeat)
    val multiplier = rules.xpMultiplier(todayHeat)
    val todayXp = ledger.day(ledger.today)?.xp ?: 0L
    val share = ledger.day(ledger.today)?.paidShare
    val next = ledger.level.level + 1
    val daysLeft = Leveling.goodDaysToNext(ledger.totalXp, multiplier)
    val count = NumberFormat.getIntegerInstance()

    SystemPanel(Modifier.fillMaxWidth(), title = "HOW XP WORKS") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("+${Leveling.GOOD_DAY_XP} XP", style = BbhType.Title, color = Bbh.Primary, fontFamily = SystemFont)
            Spacer(Modifier.width(Space.sm))
            Text("for a good day: everything due, done", style = BbhType.Body, color = Bbh.Text)
        }
        Text("Perfect day: +${Leveling.PERFECT_BONUS}", color = Bbh.Cash, fontWeight = FontWeight.SemiBold)
        // Today's 100, cut into one slice per quest that counts: why each check pays what it does.
        ledger.audit.lastOrNull { it.date == ledger.today }?.let { DayWorth.of(it) }?.let { w ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                    .clickable(onClickLabel = "How today scores", onClick = onWhy),
                verticalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                Slices(w.paidCount, w.paidDone, Bbh.Success)
                Text("Today: ${w.paidCount} quests split the ${Leveling.GOOD_DAY_XP} · " +
                    "${DayWorth.number(w.xpEach)} XP each ›", style = BbhType.Caption, color = Bbh.Muted)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatTile("+" + count.format(todayXp), "XP today ›",
                Modifier.weight(1f).clip(RoundedCornerShape(Radius.md))
                    .clickable(onClickLabel = "Show the score audit", onClick = onAudit),
                color = Bbh.Primary)
            StatTile(share?.let { "${Math.round(it * 100)}%" } ?: "—", "Done today", Modifier.weight(1f), color = Bbh.Crystal)
            StatTile(count.format(ledger.level.xpToGo), "XP to level $next", Modifier.weight(1f), color = Bbh.Hazmat)
        }
        val levelCost = "A level costs good days: ${Leveling.daysNumber(Leveling.goodDays(1))} for level 1, " +
            "${Leveling.daysNumber(Leveling.goodDays(5))} at level 5, ${Leveling.daysNumber(Leveling.goodDays(10))} " +
            "at level 10, ${Leveling.daysNumber(Leveling.goodDays(20))} at level 20, then one more each level."
        if (daysLeft != null) {
            LabelWithInfo("${Leveling.goodDaysText(daysLeft)} to Level $next", levelCost, color = Bbh.Hazmat,
                fontWeight = FontWeight.SemiBold, infoTitle = "What a level costs")
        } else {
            HintLine("What a level costs", levelCost)
        }
        if (tax > 0) {
            LabelWithInfo(
                "Heat tax: −$tax% while ${todayHeat.label}",
                "A good day pays ${Math.round(Leveling.GOOD_DAY_XP * multiplier)} XP until you cool off.",
                style = BbhType.BodySmall, color = heatColor(todayHeat), fontWeight = FontWeight.SemiBold,
            )
        }
        val blankCost = Math.round(Leveling.xpToNext(ledger.level.level) * rules.decayShare)
        LabelWithInfo(
            if (ledger.tonightLoss > 0) "Tonight: −${ledger.tonightLoss} XP if the day ended now"
            else "A blank day costs $blankCost XP",
            "${rules.difficulty.title}: ${rules.decaySummary}. At your level a blank day costs $blankCost XP.",
            style = BbhType.Caption, color = if (ledger.tonightLoss > 0) Bbh.Danger else Bbh.Muted,
            fontWeight = if (ledger.tonightLoss > 0) FontWeight.SemiBold else FontWeight.Normal,
            infoTitle = "Weak days",
        )
    }
}

@Composable
private fun HeatPanel(
    ledger: Ledger,
    pausedUntil: LocalDate?,
    onPause: (LocalDate) -> Unit,
    onResume: () -> Unit,
    onAudit: () -> Unit,
    onWhy: () -> Unit,
) {
    val level = ledger.heatLevel
    val rules = ledger.rules
    SystemPanel(Modifier.fillMaxWidth(), title = "HEAT", accent = heatColor(level)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                .clickable(onClickLabel = "Show the score audit", onClick = onAudit),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(level.label, style = BbhType.Title, color = heatColor(level), modifier = Modifier.weight(1f))
            Text("${ledger.heat} / 100 ›", style = BbhType.Caption, color = Bbh.Muted)
        }
        MeterBar(ledger.heat / 100f, color = heatColor(level))
        Text(rules.blurb(level), style = BbhType.BodySmall, color = Bbh.Text)
        // The numbers, not a paragraph: a blank day, and today's miss and skip.
        val worth = ledger.audit.lastOrNull { it.date == ledger.today }?.let { DayWorth.of(it) }
        Text(
            "Blank day +${Ledger.HEAT_FOR_BLANK_DAY}" + (worth?.takeIf { it.judged > 0 }?.let {
                " · today a miss +${DayWorth.number(it.heatPerMiss)}, next skip +${DayWorth.number(it.heatPerSkip)}"
            } ?: "") + " ›",
            style = BbhType.Caption, color = Bbh.Muted,
            modifier = Modifier.clip(RoundedCornerShape(Radius.sm)).clickable(onClickLabel = "How today scores", onClick = onWhy),
        )
        Text(
            "Cools: perfect day −${Ledger.HEAT_COOL_PERFECT} · strong day −${Ledger.HEAT_COOL_STRONG}" +
                if (rules.dailyDecay > 0) " · −${rules.dailyDecay} a night" else "",
            style = BbhType.Caption, color = Bbh.Success,
        )
        // The one way to lose progress, set apart: weak days.
        LabelWithInfo(
            "A day below ${Math.round(rules.safeShare * 100)}% done loses XP",
            "${rules.decaySummary.replaceFirstChar { it.uppercase() }}. Lose enough and you can drop a level.",
            color = Bbh.Danger, style = BbhType.Caption, fontWeight = FontWeight.SemiBold, infoTitle = "Weak days",
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                .background(Bbh.Danger.copy(alpha = .12f)).padding(horizontal = Space.sm, vertical = Space.xxs),
        )
        rules.shieldChip(ledger.shields, ledger.shieldProgress)?.let { chip ->
            LabelWithInfo(
                "$chip · hold ${rules.maxShields}",
                "A strong day is ${Math.round(Leveling.STRONG_SHARE * 100)}% done or more; one shield per " +
                    "${rules.shieldRule}. A shield is spent on its own on a day below " +
                    "${Math.round(rules.safeShare * 100)}%: no XP lost, no heat for the misses, no broken streaks.",
                fontWeight = FontWeight.Bold, color = Bbh.Crystal, infoTitle = "Shields",
            )
        }
        if (rules.redemption) {
            HintLine(
                "Redemption at ${rules.redemptionFromHeat}+ heat",
                "At ${rules.redemptionFromHeat} heat or more, finishing ${rules.redemptionAsk} burns " +
                    "off ${rules.redemptionCool} extra.",
            )
        }
        ledger.purity?.let {
            Text("Purity (last 7 days): %.1f%% ›".format(it), color = Bbh.Crystal,
                modifier = Modifier.clip(RoundedCornerShape(Radius.sm))
                    .clickable(onClickLabel = "Show the score audit", onClick = onAudit))
        }
        HintLine("Difficulty: ${rules.difficulty.title}", "Change it in Settings → Game rules.")
        PauseControl(pausedUntil, onPause, onResume)
    }
}

/** "See the math, day by day ›": the plain way into the score audit, for anyone who doesn't tap numbers. */
@Composable
private fun AuditLink(onClick: () -> Unit) {
    Text(
        "See the math, day by day ›",
        style = BbhType.BodySmall, color = Bbh.Primary, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(Radius.sm)).clickable(onClick = onClick)
            .padding(vertical = Space.xxs),
    )
}

/**
 * The top of the combined Player tab (Settings → Look → Player and Stats: Combined): who you
 * are, your totals and your heat, in about a third of a screen. Stats' calendar and charts sit
 * under it. Tapping the player card or the heat row opens [PlayerDetailsSheet], which holds the
 * rest of the separate Player tab, so nothing is lost by combining. Looks only.
 */
@Composable
fun PlayerSummary(vm: CharacterViewModel = hiltViewModel(), onEditDay: (LocalDate) -> Unit = {}) {
    val game by vm.state.collectAsStateWithLifecycle()
    val ledger = game?.ledger ?: return
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var audit by remember { mutableStateOf(false) }
    if (audit) ScoreAuditSheet(ledger, game?.health.orEmpty(),
        onEditDay = { audit = false; onEditDay(it) }, onDismiss = { audit = false })
    var details by remember { mutableStateOf(false) }
    if (details) PlayerDetailsSheet(vm, onEditDay = { details = false; onEditDay(it) }, onDismiss = { details = false })
    val money = NumberFormat.getCurrencyInstance(java.util.Locale.US).apply { maximumFractionDigits = 0 }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.stack)) {
        BbhCard(Modifier.fillMaxWidth(), onClick = { details = true }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Bbh.Primary.copy(alpha = .18f), Color.Transparent))),
                    contentAlignment = Alignment.Center,
                ) { Avatar(ledger.rank, size = 64.dp) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Text("LV ${ledger.level.level} · RANK ${ledger.rank.ordinal + 1} OF ${Rank.entries.size}",
                        style = BbhType.Label, color = Bbh.Primary)
                    Text(ledger.rank.title, style = BbhType.Title, color = Bbh.Text)
                    MeterBar(ledger.level.fraction)
                    Text("${ledger.level.xpIntoLevel} / ${ledger.level.xpForLevel} XP · XP, heat and ranks ›",
                        style = BbhType.Caption, color = Bbh.Muted)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatTile(NumberFormat.getIntegerInstance().format(ledger.totalXp), "Total XP ›",
                Modifier.weight(1f).clip(RoundedCornerShape(Radius.md))
                    .clickable(onClickLabel = "Show the score audit") { audit = true },
                color = Bbh.Primary)
            StatTile(money.format(ledger.cash), "Cash stacked", Modifier.weight(1f), color = Bbh.Cash)
            StatTile("${ledger.cleanStreak}", "Clean days", Modifier.weight(1f), color = Bbh.Rust)
        }

        val level = ledger.heatLevel
        SystemPanel(Modifier.fillMaxWidth(), title = "HEAT", accent = heatColor(level)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                    .clickable(onClickLabel = "Show heat and XP details") { details = true },
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(level.label, style = BbhType.Title, color = heatColor(level), modifier = Modifier.weight(1f))
                Text("${ledger.heat} / 100 ›", style = BbhType.Caption, color = Bbh.Muted)
            }
            MeterBar(ledger.heat / 100f, color = heatColor(level))
            PauseControl(pausedUntil, vm::pause, vm::resume)
        }
    }
}

/**
 * Everything the separate Player tab shows below its status card (how XP works, heat in full and
 * the ladder), as a sheet for the combined tab. The same panels, so the numbers match.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerDetailsSheet(vm: CharacterViewModel, onEditDay: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val game by vm.state.collectAsStateWithLifecycle()
    val ledger = game?.ledger ?: return
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }
    if (guide) GameGuideDialog(rules = ledger.rules, onDismiss = { guide = false })
    var audit by remember { mutableStateOf(false) }
    if (audit) ScoreAuditSheet(ledger, game?.health.orEmpty(),
        onEditDay = { audit = false; onEditDay(it) }, onDismiss = { audit = false })
    val openAudit: () -> Unit = { audit = true }
    var why by remember { mutableStateOf(false) }
    if (why) ScoreWhySheet(ledger, onDismiss = { why = false })
    val openWhy: () -> Unit = { why = true }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Bbh.Surface1,
        contentColor = Bbh.Text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Bbh.Outline) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(ledger.rank.title, style = BbhType.ScreenTitle, color = Bbh.Text, textAlign = TextAlign.Center)
                Text(ledger.rank.tagline, style = BbhType.BodySmall, color = Bbh.Muted, textAlign = TextAlign.Center)
                ledger.rank.next?.let {
                    Text("Next rank: ${it.title} at level ${it.minLevel}", color = Bbh.Hazmat, style = BbhType.BodySmall)
                }
                TextButton(onClick = { guide = true }) { Text("How does this work?", color = Bbh.Primary) }
            }
            AuditLink(openAudit)
            XpPanel(ledger, game?.habits.orEmpty(), onAudit = openAudit, onWhy = openWhy)
            HeatPanel(ledger, pausedUntil, onPause = vm::pause, onResume = vm::resume, onAudit = openAudit, onWhy = openWhy)
            LadderPanel(ledger)
        }
    }
}
