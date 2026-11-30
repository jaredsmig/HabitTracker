package com.breakingbadhabits.app.ui.vitals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.InfoTip
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.CalendarDay
import com.breakingbadhabits.core.DayCalendar
import com.breakingbadhabits.core.DayGrade
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.Ledger
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** The colour that marks how a day went; null for days with no mark (rest, today so far, none). */
internal fun gradeColor(grade: DayGrade): Color? = when (grade) {
    DayGrade.PERFECT -> Bbh.Crystal
    DayGrade.OK -> Bbh.Success
    DayGrade.WEAK -> Bbh.Warning
    DayGrade.BLANK -> Bbh.Danger
    DayGrade.PAUSED -> Bbh.Sand
    DayGrade.REST, DayGrade.OPEN, DayGrade.NONE -> null
}

private fun monthTitle(m: YearMonth): String =
    m.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + m.year

/**
 * The calendar at the top of Stats. Folded, it is one row: this month and a chevron. Open, it is
 * the month's grid with arrows to other months (up to next month); each day is tinted by how it
 * went. Days before history began can't be tapped. A day still to come shows how many quests it
 * will ask for, or ⏸ when it is paused ahead. Tapping a day calls [onPick]: a past day opens its
 * summary, a future one what's coming up.
 */
@Composable
internal fun DayCalendarPanel(ledger: Ledger, habits: List<Habit>, onPick: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val months = remember(ledger) { DayCalendar.months(ledger) }
    var shownKey by rememberSaveable { mutableStateOf(YearMonth.from(ledger.today).toString()) }
    val shown = YearMonth.parse(shownKey).let { m -> if (m in months) m else months.last() }

    BbhCard(Modifier.fillMaxWidth(), contentPadding = Space.md) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                .clickable(onClickLabel = if (open) "Fold the calendar" else "Open the calendar") { open = !open }
                .heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (open) {
                IconButton(onClick = { shownKey = shown.minusMonths(1).toString() }, enabled = shown != months.first()) {
                    Icon(Icons.Filled.ChevronLeft, "Previous month",
                        tint = if (shown != months.first()) Bbh.Text else Bbh.Muted.copy(alpha = .3f))
                }
            }
            Text(
                if (open) monthTitle(shown) else "📅  " + monthTitle(YearMonth.from(ledger.today)),
                Modifier.weight(1f), style = BbhType.Title, color = Bbh.Text,
                textAlign = if (open) TextAlign.Center else TextAlign.Start,
            )
            if (open) {
                IconButton(onClick = { shownKey = shown.plusMonths(1).toString() }, enabled = shown != months.last()) {
                    Icon(Icons.Filled.ChevronRight, "Next month",
                        tint = if (shown != months.last()) Bbh.Text else Bbh.Muted.copy(alpha = .3f))
                }
            }
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = Bbh.Muted)
        }
        if (open) {
            // Worked out once per month shown (and again only when the game changes): each future
            // day's count runs the Coming up list, which is too much to redo on every frame.
            val weeks = remember(ledger, habits, shown) { DayCalendar.month(ledger, shown, habits) }
            Spacer(Modifier.size(Space.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                DayOfWeek.entries.forEach { d ->
                    Text(d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f),
                        style = BbhType.Caption, color = Bbh.Muted, textAlign = TextAlign.Center)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                weeks.forEach { week ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        week.forEach { cell ->
                            if (cell == null) Spacer(Modifier.weight(1f).aspectRatio(1f))
                            else DayCell(cell, isToday = cell.date == ledger.today, Modifier.weight(1f), onPick)
                        }
                    }
                }
            }
            CalendarLegend()
        }
    }
}

@Composable
private fun DayCell(cell: CalendarDay, isToday: Boolean, modifier: Modifier, onPick: (LocalDate) -> Unit) {
    val shape = RoundedCornerShape(Radius.sm)
    // A day paused ahead wears the pause colour now, as it will once it's history.
    val mark = if (cell.plannedPause) Bbh.Sand else gradeColor(cell.grade)
    Column(
        modifier.aspectRatio(1f).clip(shape)
            .background(mark?.copy(alpha = .18f) ?: Color.Transparent)
            .border(if (isToday) 1.5.dp else 0.dp, if (isToday) Bbh.Primary else Color.Transparent, shape)
            .clickable(enabled = cell.enabled, onClickLabel = if (cell.future) "See what's coming up" else "Open this day") {
                onPick(cell.date)
            }
            // Days to come are tappable but quieter than the days that happened.
            .alpha(if (!cell.enabled) .3f else if (cell.future) .6f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("${cell.date.dayOfMonth}", fontSize = 13.sp, color = Bbh.Text,
            fontWeight = if (isToday || cell.grade == DayGrade.PERFECT) FontWeight.Bold else FontWeight.Normal)
        when {
            cell.plannedPause -> Text("⏸", fontSize = 9.sp, lineHeight = 10.sp, color = Bbh.Sand)
            cell.upcoming != null -> Text(
                if (cell.upcoming == 0) "–" else "${cell.upcoming}",
                fontSize = 9.sp, lineHeight = 10.sp, color = Bbh.Muted,
            )
            else -> Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(mark ?: Color.Transparent))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarLegend() {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        listOf(DayGrade.PERFECT, DayGrade.OK, DayGrade.WEAK, DayGrade.BLANK, DayGrade.PAUSED).forEach { g ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(gradeColor(g)!!))
                Spacer(Modifier.width(Space.xs))
                Text(g.label, style = BbhType.Caption, color = Bbh.Muted)
            }
        }
        InfoTip(GRADE_HELP, Modifier.align(Alignment.CenterVertically), title = "How a day is marked")
    }
}

internal const val GRADE_HELP =
    "Perfect: everything due was done. Good: at or above your difficulty's safe line, so no XP was lost. " +
        "Weak: some done, but below the safe line, so the night took XP (unless a shield took the day). " +
        "Blank: something was due and nothing was done. Paused: a pause day, nothing judged. " +
        "Days with nothing due, and today until it's perfect, have no mark. Tap a day to see it, or a day " +
        "still to come to see what's coming up. Days to come show how many quests they will ask for, as " +
        "things stand now, or ⏸ if you paused them ahead."
