package com.breakingbadhabits.app.ui.character

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.DayAudit
import com.breakingbadhabits.core.DayWorth
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.Leveling
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * "How today scores": the numbers behind the day, as short lines and one picture rather than a
 * paragraph. What a full day pays and why, what each quest is worth today, what a miss or a
 * skip costs in heat, what tonight holds, and what the player bar's chips mean. Every number
 * comes from the same replay as the totals (the day's [DayAudit] and [DayWorth]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreWhySheet(ledger: Ledger, date: LocalDate = ledger.today, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Bbh.Surface1,
        contentColor = Bbh.Text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Bbh.Outline) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(if (date == ledger.today) "How today scores" else "How this day scored",
                style = BbhType.ScreenTitle, color = Bbh.Text)
            val day = ledger.audit.lastOrNull { it.date == date }
            XpPart(ledger, day)
            HeatPart(ledger, day, isToday = date == ledger.today)
            ChipsPart(ledger)
        }
    }
}

@Composable
private fun XpPart(ledger: Ledger, day: DayAudit?) {
    val worth = day?.let { DayWorth.of(it) }
    Part("XP") {
        Big("A full day = ${Leveling.GOOD_DAY_XP} XP", "+${Leveling.PERFECT_BONUS} if perfect")
        if (worth == null) {
            Small("Nothing counts today, so nothing to split.")
        } else {
            Slices(worth.paidCount, worth.paidDone, Bbh.Success)
            Fact("${worth.paidCount} quests count today", "${DayWorth.number(worth.xpEach)} XP each")
            Fact("Done so far: ${worth.paidDone}", "${auditWhole(day.baseXp + day.perfectBonus)} XP")
            if (day.taxPercent > 0) Fact("Heat tax", "−${day.taxPercent}%", Bbh.Warning)
            if (day.skipped > 0 || day.snoozed > 0) Small("Skips and snoozes pay 0.")
        }
        Small("More quests never pay more: each is a smaller slice of the same ${Leveling.GOOD_DAY_XP}.")
        val level = ledger.level.level
        Fact(
            "Why ${Leveling.GOOD_DAY_XP}? Level $level → ${level + 1}",
            "${Leveling.daysNumber(Leveling.goodDays(level))} full days",
        )
        Small("A level is counted in full days: ${auditWhole(ledger.level.xpForLevel)} XP here.")
    }
}

@Composable
private fun HeatPart(ledger: Ledger, day: DayAudit?, isToday: Boolean) {
    val worth = day?.let { DayWorth.of(it) }
    Part("HEAT") {
        Big("A blank day = +${Ledger.HEAT_FOR_BLANK_DAY} heat", "max ${Ledger.HEAT_MAX}")
        if (worth != null && worth.judged > 0) {
            Fact("Each miss", "+${DayWorth.number(worth.heatPerMiss)}", Bbh.Danger)
            Fact(if (worth.cheapSkipsLeft > 0) "Next skip (a third, ${worth.cheapSkipsLeft} cheap left)" else "Next skip (a full miss)",
                "+${DayWorth.number(worth.heatPerSkip)}", Bbh.Warning)
            Fact("Done or snoozed", "0", Bbh.Success)
        }
        val level = ledger.heatLevel
        Fact("Heat now", "${ledger.heat} · ${level.label}")
        HeatLevel.entries.filter { ledger.rules.taxPercent(it) > 0 }.forEach {
            Fact("${it.label} (${it.min}+)", "XP −${ledger.rules.taxPercent(it)}%", if (it == level) Bbh.Warning else Bbh.Muted)
        }
        if (isToday) {
            if (ledger.pendingHeat > 0) Fact("Tonight if open ones stay undone", "+${ledger.pendingHeat}", Bbh.Hazmat)
            Small("A perfect day cools ${Ledger.HEAT_COOL_PERFECT}, a strong day (${(Leveling.STRONG_SHARE * 100).roundToInt()}%+) cools ${Ledger.HEAT_COOL_STRONG}" +
                if (ledger.rules.dailyDecay > 0) ", and it fades ${ledger.rules.dailyDecay} a night." else ".")
            if (ledger.tonightLoss > 0) {
                Fact("XP lost tonight as it stands", "−${auditWhole(ledger.tonightLoss)}", Bbh.Danger)
                Small("Under ${(ledger.rules.safeShare * 100).roundToInt()}% done, the night takes some XP back.")
            }
        }
    }
}

@Composable
private fun ChipsPart(ledger: Ledger) {
    Part("THE CHIPS") {
        ledger.purity?.let { Fact("Purity %.0f%%".format(it), "avg day %, last 7") }
        Fact("🔥 clean", "perfect days in a row")
        ledger.rules.shieldRule?.let { Fact("🛡 shield", "one per $it") }
        if (ledger.rules.shields) Small("A shield takes a weak day: no XP loss, no heat for its misses.")
    }
}

// ---------------------------------------------------------------- pieces

@Composable
private fun Part(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bbh.Surface2)
            .padding(horizontal = Space.md, vertical = Space.sm + Space.xxs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Text(title, style = BbhType.Label, color = Bbh.Muted)
        content()
    }
}

/** The headline of a part: the one number to remember, with a small aside. */
@Composable
private fun Big(text: String, aside: String?) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(text, style = BbhType.Title, fontWeight = FontWeight.Bold, color = Bbh.Text, modifier = Modifier.weight(1f, fill = false))
        aside?.let { Text(it, style = BbhType.Caption, color = Bbh.Cash) }
    }
}

/** A label on the left, its number on the right. */
@Composable
private fun Fact(label: String, value: String, color: Color = Bbh.Text) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = BbhType.BodySmall, color = Bbh.Muted, modifier = Modifier.weight(1f))
        Text(value, style = BbhType.BodySmall, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Small(text: String) {
    Text(text, style = BbhType.Caption, color = Bbh.Muted, fontSize = 12.sp)
}

/** The day as [count] equal slices, the first [filled] lit: what each quest is worth, at a glance. */
@Composable
internal fun Slices(count: Int, filled: Int, color: Color) {
    // Past a few dozen the slices are too thin to see; the bar is then just a bar.
    val shown = count.coerceAtMost(40)
    val lit = if (count == shown) filled else (filled.toDouble() / count * shown).roundToInt()
    Row(Modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(shown) { i ->
            Box(
                Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (i < lit) color else Bbh.Surface3),
            )
        }
    }
}
