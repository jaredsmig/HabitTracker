package com.breakingbadhabits.app.ui.vitals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.character.DayAuditMath
import com.breakingbadhabits.app.ui.character.Slices
import com.breakingbadhabits.app.ui.character.auditSigned
import com.breakingbadhabits.app.ui.character.auditWhole
import com.breakingbadhabits.app.ui.components.InfoTip
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.today.stateColors
import com.breakingbadhabits.core.DayAudit
import com.breakingbadhabits.core.DayBreakdown
import com.breakingbadhabits.core.DayGrade
import com.breakingbadhabits.core.DayReport
import com.breakingbadhabits.core.DayWorth
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.Leveling
import com.breakingbadhabits.core.QuestDayState
import com.breakingbadhabits.core.QuestLine
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val summaryDay = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")

/**
 * One day, read-only, opened from the Stats calendar and from the score audit on the Player tab.
 * It answers why the day came out as it did: the verdict in a sentence, where the XP and the
 * heat came from, then every quest with its part in it (what was missed first). The full math is
 * folded away under "Show every number". [onEdit] opens that day's check-ins for editing;
 * changing anything happens there, never here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DaySummarySheet(report: DayReport, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var everyNumber by remember(report.date) { mutableStateOf(false) }
    val b = report.breakdown
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Bbh.Surface1,
        contentColor = Bbh.Text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Bbh.Outline) },
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            item(key = "head") { Header(report) }
            if (b == null) {
                item(key = "none") { Text("No score for this day.", style = BbhType.BodySmall, color = Bbh.Muted) }
            } else {
                item(key = "verdict") { Verdict(b) }
                if (!b.audit.paused && (b.audit.judged > 0 || b.audit.snoozed > 0 || b.audit.netXp != 0L)) {
                    item(key = "xp") { XpPart(b) }
                    item(key = "heat") { HeatPart(b.audit) }
                }
                if (b.missed.isNotEmpty()) item(key = "missed") { MissedPart(b) }
                if (b.done.isNotEmpty()) item(key = "done") { DonePart(b) }
                if (b.notCounted.isNotEmpty()) item(key = "other") { NotCountedPart(b.notCounted) }
            }
            item(key = "measured") { Measured(report) }
            report.audit?.let { audit ->
                item(key = "every") {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(
                            if (everyNumber) "Hide every number" else "Show every number ›",
                            style = BbhType.BodySmall, color = Bbh.Primary, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(Radius.sm))
                                .clickable(onClickLabel = if (everyNumber) "Hide the full math" else "Show the full math") {
                                    everyNumber = !everyNumber
                                }
                                .padding(vertical = Space.xs),
                        )
                        if (everyNumber) SystemPanel(Modifier.fillMaxWidth(), title = "EVERY NUMBER") { DayAuditMath(audit) }
                    }
                }
            }
            item(key = "edit") {
                Button(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text("Edit this day's check-ins") }
            }
        }
    }
}

@Composable
private fun Header(report: DayReport) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Text(report.date.format(summaryDay), style = BbhType.ScreenTitle, color = Bbh.Text)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val mark = gradeColor(report.grade)
            if (mark != null) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(mark))
                Spacer(Modifier.width(Space.xs))
            }
            Text(gradeWords(report.grade), style = BbhType.BodySmall, color = Bbh.Muted)
            InfoTip(GRADE_HELP, title = "How a day is marked")
        }
    }
}

private fun gradeWords(grade: DayGrade): String = when (grade) {
    DayGrade.PERFECT -> "A perfect day"
    DayGrade.OK -> "A good day"
    DayGrade.WEAK -> "A weak day"
    DayGrade.BLANK -> "A blank day"
    DayGrade.PAUSED -> "A pause day"
    DayGrade.REST -> "Nothing was due"
    DayGrade.OPEN -> "Today, so far"
    DayGrade.NONE -> "No history for this day"
}

/** The answer first: the day's XP and heat, a slice per quest, and one sentence on why. */
@Composable
private fun Verdict(b: DayBreakdown) {
    val a = b.audit
    SystemPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Column(Modifier.weight(1f)) {
                Text("XP", style = BbhType.Label, color = Bbh.Muted)
                Text(auditSigned(a.netXp), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                    color = when {
                        a.netXp > 0 -> Bbh.Primary
                        a.netXp < 0 -> Bbh.Danger
                        else -> Bbh.Muted
                    })
            }
            Column(Modifier.weight(1f)) {
                Text("HEAT", style = BbhType.Label, color = Bbh.Muted)
                Text(
                    if (a.heatChange == 0) "${a.heatAfter}" else "${a.heatBefore} → ${a.heatAfter}",
                    fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                    color = if (a.heatChange > 0) Bbh.Danger else if (a.heatChange < 0) Bbh.Success else Bbh.Text,
                )
            }
        }
        val counted = b.done.size + b.missed.size
        if (counted > 0) Slices(counted, b.done.size, Bbh.Success)
        Text(b.why, style = BbhType.Body, color = Bbh.Text)
    }
}

/** Where the day's XP came from: the quests, then what the day as a whole added or took. */
@Composable
private fun XpPart(b: DayBreakdown) {
    val a = b.audit
    val worth = b.worth
    SystemPanel(Modifier.fillMaxWidth(), title = "WHERE THE XP CAME FROM") {
        Line(
            if (worth != null) "${worth.paidDone} ${if (worth.paidDone == 1) "quest" else "quests"} done × ${DayWorth.number(worth.xpEach)} each"
            else "Quests done",
            auditSigned(a.baseXp), if (a.baseXp > 0) Bbh.Success else Bbh.Muted,
        )
        if (a.perfectBonus > 0) Line("Perfect-day boost", auditSigned(a.perfectBonus), Bbh.Cash)
        if (a.taxXp > 0) Line("Heat tax (${a.taxPercent}%, heat was ${a.heatBefore})", auditSigned(-a.taxXp), Bbh.Warning)
        if (a.milestoneXp > 0) Line("Milestones", auditSigned(a.milestoneXp), Bbh.Cash)
        if (a.decayXp > 0) Line("Weak day: the night took some back", auditSigned(-a.decayXp), Bbh.Danger)
        Divider()
        Line(if (a.finished) "The day" else "The day so far", auditSigned(a.netXp) + " XP", Bbh.Primary, bold = true)
        Text(
            "Total ${auditWhole(a.xpBefore)} → ${auditWhole(a.xpAfter)} · " +
                if (a.levelAfter == a.levelBefore) "level ${a.levelAfter}" else "level ${a.levelBefore} → ${a.levelAfter}",
            style = BbhType.Caption, color = if (a.levelAfter < a.levelBefore) Bbh.Danger else Bbh.Muted,
        )
    }
}

/** Where the day's heat came from: where it started, what was added and cooled, where it ended. */
@Composable
private fun HeatPart(a: DayAudit) {
    SystemPanel(Modifier.fillMaxWidth(), title = "WHERE THE HEAT CAME FROM", accent = Bbh.Heat) {
        Line("Start of day", "${a.heatBefore}")
        val added = when {
            !a.finished -> "Skips so far"
            a.missed > 0 && a.skipped > 0 -> "${a.missed} missed, ${a.skipped} skipped"
            a.skipped > 0 -> "${a.skipped} skipped"
            else -> "${a.missed} missed"
        }
        if (a.heatAdded > 0 || a.missed > 0 || a.skipped > 0) {
            Line(added, "+${a.heatAdded}", if (a.heatAdded > 0) Bbh.Danger else Bbh.Text)
        }
        if (a.heatSaved > 0) Line("Kept off by a shield", "${a.heatSaved}", Bbh.Crystal)
        if (a.heatCooled > 0) Line("Cooled overnight", "−${a.heatCooled}", Bbh.Success)
        if (a.heatCapped) Line("Held between 0 and ${Ledger.HEAT_MAX}", "")
        if (a.heatWiped) Line("Milestone reached: wiped to 0", "", Bbh.Success)
        Divider()
        Line(if (a.finished) "End of day" else "Now", "${a.heatAfter}", Bbh.Danger.takeIf { a.heatAfter > 0 } ?: Bbh.Text, bold = true)
        if (!a.finished) Text("Misses are judged tonight; each quest below says what it would add.",
            style = BbhType.Caption, color = Bbh.Muted)
    }
}

/** What cost something: missed, part done, skipped, snoozed, or (today) still to do. */
@Composable
private fun MissedPart(b: DayBreakdown) {
    val title = if (b.finished) "WHAT YOU MISSED · ${b.missed.size}" else "STILL TO DO · ${b.missed.size}"
    SystemPanel(Modifier.fillMaxWidth(), title = title, accent = Bbh.Heat) {
        b.missed.forEach { q -> MissedLine(q, today = !b.finished) }
        b.oneMoreShare?.let {
            Text(
                "One more done would have made it ${(it * 100).roundToInt()}%: no weak-day loss" +
                    (b.worth?.let { w -> ", and ${DayWorth.number(w.xpEach)} more XP." } ?: "."),
                style = BbhType.Caption, color = Bbh.Muted,
            )
        }
    }
}

@Composable
private fun MissedLine(q: QuestLine, today: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Dot(stateColors(q.state).first)
            Text("${q.habit.emoji}  ${q.habit.name}", Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (q.target > 1) Text("${q.progress}/${q.target}", style = BbhType.Caption, color = Bbh.Muted)
            Text(
                when {
                    q.shielded -> "shield"
                    q.heat > 0 -> "+${DayWorth.number(q.heat)} heat"
                    else -> "no heat"
                },
                style = BbhType.Caption, fontWeight = FontWeight.SemiBold,
                color = when {
                    q.shielded -> Bbh.Crystal
                    q.heat > 0 -> Bbh.Danger
                    else -> Bbh.Muted
                },
            )
        }
        val note = listOfNotNull(
            missedWord(q.state, today),
            q.xpMissed.takeIf { it > 0 }?.let { "worth ${DayWorth.number(it)} XP" },
            q.xp.takeIf { it > 0 }?.let { "earned $it" },
            if (today && q.heat > 0) "heat comes tonight if left" else null,
        ).joinToString(" · ")
        if (note.isNotEmpty()) Text(note, style = BbhType.Caption, color = Bbh.Muted,
            modifier = Modifier.padding(start = Space.md))
    }
}

private fun missedWord(state: QuestDayState, today: Boolean): String? = when (state) {
    QuestDayState.OPEN -> "to do"
    QuestDayState.MISSED -> if (today) "to do" else "missed"
    QuestDayState.PARTIAL -> "part done"
    QuestDayState.HONEST -> "honest miss: logged, over the limit"
    QuestDayState.SKIPPED -> "skipped"
    QuestDayState.SNOOZED -> "snoozed to the next day"
    else -> null
}

@Composable
private fun DonePart(b: DayBreakdown) {
    SystemPanel(Modifier.fillMaxWidth(), title = "WHAT YOU DID · ${b.done.size}", accent = Bbh.Success) {
        b.done.forEach { q ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Dot(Bbh.Success)
                Text("${q.habit.emoji}  ${q.habit.name}", Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        q.paysLater -> "pays at the end of its ${periodWord(q)}"
                        q.forPeriod -> "+${q.xp} XP for the ${periodWord(q)}"
                        else -> "+${q.xp} XP"
                    },
                    style = BbhType.Caption, fontWeight = FontWeight.SemiBold,
                    color = if (q.paysLater) Bbh.Muted else Bbh.Success, textAlign = TextAlign.End,
                )
            }
        }
        b.worth?.let {
            Text(
                "A full day is ${Leveling.GOOD_DAY_XP} XP split over the ${it.paidCount} that counted" +
                    (if (b.audit.taxXp > 0) ", before the heat tax." else "."),
                style = BbhType.Caption, color = Bbh.Muted,
            )
        }
    }
}

private fun periodWord(q: QuestLine): String =
    if (q.habit.schedule is com.breakingbadhabits.core.Schedule.TimesPerMonth) "month" else "week"

@Composable
private fun NotCountedPart(lines: List<QuestLine>) {
    SystemPanel(Modifier.fillMaxWidth(), title = "NOT COUNTED · ${lines.size}", accent = Bbh.Outline) {
        lines.forEach { q ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Dot(Bbh.Muted)
                Text("${q.habit.emoji}  ${q.habit.name}", Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (q.state == QuestDayState.PAUSED) "Paused" else "No data: excused",
                    style = BbhType.Caption, color = Bbh.Muted)
            }
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Bbh.Outline))
}

@Composable
private fun Line(label: String, value: String, color: Color = Bbh.Text, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = BbhType.BodySmall, color = if (bold) Bbh.Text else Bbh.Muted, modifier = Modifier.weight(1f),
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
        Text(value, style = BbhType.BodySmall, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Measured(report: DayReport) {
    val h = report.health
    val tiles = listOfNotNull(
        h?.steps?.let { "%,d".format(it) to "Steps" },
        h?.caloriesIn?.let { "%,.0f".format(it) to "kcal eaten" },
        h?.exerciseMinutes?.takeIf { it > 0 }?.let { "$it" to "Active min" },
        h?.weightLb?.let { "%.1f".format(it) to "lb" },
    )
    if (tiles.isEmpty() && report.diaryComplete == null) return
    SystemPanel(Modifier.fillMaxWidth(), title = "MEASURED") {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { (value, label) -> StatTile(value, label, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (tiles.isEmpty()) Text("Nothing came in from Health Connect.", style = BbhType.BodySmall, color = Bbh.Muted)
        report.diaryComplete?.let { complete ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (complete) "✓ Food diary complete" else "Food diary not marked complete",
                    style = BbhType.BodySmall, color = if (complete) Bbh.Success else Bbh.Muted,
                )
                InfoTip(
                    "Food diary complete is a hand check, and it only counts once Cronometer has sent food with " +
                        "calories. A calorie limit is judged only on a day it's checked.",
                    title = "Food diary",
                )
            }
        }
    }
}
