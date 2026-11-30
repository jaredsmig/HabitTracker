package com.breakingbadhabits.app.ui.vitals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.ui.character.DayAuditMath
import com.breakingbadhabits.app.ui.components.InfoTip
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.today.stateColors
import com.breakingbadhabits.core.DayGrade
import com.breakingbadhabits.core.DayQuest
import com.breakingbadhabits.core.DayReport
import com.breakingbadhabits.core.QuestDayState
import java.time.format.DateTimeFormatter

private val summaryDay = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")

/**
 * One day, read-only: how it went, every quest with what happened to it, the day's XP and heat
 * math (the same rows as the score audit), and what was measured. [onEdit] opens that day's
 * check-ins for editing; changing anything happens there, never here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DaySummarySheet(report: DayReport, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            item(key = "quests") { Quests(report.quests) }
            item(key = "math") {
                SystemPanel(Modifier.fillMaxWidth(), title = "XP AND HEAT") {
                    val audit = report.audit
                    if (audit == null) Text("No score for this day.", style = BbhType.BodySmall, color = Bbh.Muted)
                    else DayAuditMath(audit)
                }
            }
            item(key = "measured") { Measured(report) }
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

@Composable
private fun Quests(quests: List<DayQuest>) {
    SystemPanel(Modifier.fillMaxWidth(), title = "QUESTS") {
        if (quests.isEmpty()) {
            Text("No quests were due.", style = BbhType.BodySmall, color = Bbh.Muted)
            return@SystemPanel
        }
        val counts = quests.groupingBy { it.state }.eachCount()
        Text(
            listOfNotNull(
                counts[QuestDayState.DONE]?.let { "$it done" },
                counts[QuestDayState.PARTIAL]?.let { "$it part done" },
                counts[QuestDayState.OPEN]?.let { "$it to do" },
                ((counts[QuestDayState.MISSED] ?: 0) + (counts[QuestDayState.HONEST] ?: 0)).takeIf { it > 0 }?.let { "$it missed" },
                counts[QuestDayState.SKIPPED]?.let { "$it skipped" },
                counts[QuestDayState.SNOOZED]?.let { "$it snoozed" },
                counts[QuestDayState.EXCUSED]?.let { "$it excused" },
            ).joinToString(" · "),
            style = BbhType.Caption, color = Bbh.Muted,
        )
        quests.forEach { QuestLine(it) }
    }
}

@Composable
private fun QuestLine(q: DayQuest) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${q.habit.emoji}  ${q.habit.name}", Modifier.weight(1f), style = BbhType.BodySmall, color = Bbh.Text,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (q.target > 1 && q.state != QuestDayState.DONE) {
            Text("${q.progress}/${q.target}", style = BbhType.Caption, color = Bbh.Muted,
                modifier = Modifier.padding(end = Space.xs))
        }
        val (bg, fg) = stateColors(q.state)
        Text(
            statusWord(q.state), style = BbhType.Caption, color = fg, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(Radius.sm)).background(bg)
                .padding(horizontal = Space.sm, vertical = Space.xxs),
        )
    }
}

private fun statusWord(state: QuestDayState): String = when (state) {
    QuestDayState.EXCUSED -> "Excused"
    else -> state.label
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
