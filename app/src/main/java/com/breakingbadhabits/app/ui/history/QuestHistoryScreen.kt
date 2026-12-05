package com.breakingbadhabits.app.ui.history

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.today.dueDateText
import com.breakingbadhabits.app.ui.today.stateColors
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.QuestCalendar
import com.breakingbadhabits.core.QuestDayState
import com.breakingbadhabits.core.QuestHistory
import com.breakingbadhabits.core.Schedule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class QuestHistoryUi(
    val loaded: Boolean = false,
    /** Null once loaded means the quest is gone. */
    val habit: Habit? = null,
    val today: LocalDate = GameClock.today(),
    /** Newest month first. */
    val months: List<QuestCalendar.Month> = emptyList(),
    val streak: Int = 0,
    val totals: QuestHistory.Totals = QuestHistory.Totals(0, 0, 0),
    val last30: QuestCalendar.Rate = QuestCalendar.Rate(0, 0, false),
    val last90: QuestCalendar.Rate = QuestCalendar.Rate(0, 0, false),
)

@HiltViewModel
class QuestHistoryViewModel @Inject constructor(
    repo: HabitRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val id: Long = handle.get<Long>("id") ?: 0L

    val ui: StateFlow<QuestHistoryUi> = repo.state.map { game ->
        val habit = game.habits.firstOrNull { it.id == id }
        val ledger = game.ledger
        if (habit == null) QuestHistoryUi(loaded = true)
        else QuestHistoryUi(
            loaded = true,
            habit = habit,
            today = ledger.today,
            months = QuestCalendar.months(ledger, id, fallbackFrom = habit.createdOn),
            streak = ledger.day(ledger.today)?.habits?.firstOrNull { it.habit.id == id }?.streak ?: ledger.streaks[id] ?: 0,
            totals = QuestHistory.totals(ledger, id),
            last30 = QuestCalendar.rate(ledger, habit, 30),
            last90 = QuestCalendar.rate(ledger, habit, 90),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuestHistoryUi())
}

/**
 * A quest's whole history, opened from its detail view: streaks, how often it got done in the
 * last 30 and 90 days, the XP it earned, and every month as a calendar coloured like the
 * five-week strip. Read from the replay; nothing is stored.
 */
@Composable
fun QuestHistoryScreen(onBack: () -> Unit, vm: QuestHistoryViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val habit = ui.habit

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = habit?.let { "${it.emoji} ${it.name}" } ?: "History",
            onBack = onBack,
            subtitle = habit?.let { h ->
                "Full history · " + HabitCodec.describe(h.schedule) +
                    (h.dueOn?.takeIf { h.schedule is Schedule.UntilDone }?.let { " · due " + dueDateText(it) } ?: "")
            },
        )
        when {
            !ui.loaded -> Unit
            habit == null -> EmptyState("🧪", "This quest is gone", "It was removed, so there's no history to show.",
                Modifier.padding(Space.screen))
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xl, top = Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.stack),
            ) {
                item(key = "numbers") { Numbers(ui) }
                item(key = "legend") { Legend(ui.months) }
                items(ui.months, key = { it.month.toString() }) { month -> MonthCard(month, ui.today) }
            }
        }
    }
}

@Composable
private fun Numbers(ui: QuestHistoryUi) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatTile("🔥 ${ui.streak}", "Streak", Modifier.weight(1f), color = if (ui.streak > 1) Bbh.Rust else Bbh.Text)
            StatTile("${ui.totals.bestStreak}", "Best streak", Modifier.weight(1f))
            StatTile("%,d".format(ui.totals.xp), "XP earned", Modifier.weight(1f), color = Bbh.Primary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatTile(rateFigure(ui.last30), "Last 30 days", Modifier.weight(1f), color = rateColor(ui.last30))
            StatTile(rateFigure(ui.last90), "Last 90 days", Modifier.weight(1f), color = rateColor(ui.last90))
            StatTile("${ui.totals.daysDone}", "Days done", Modifier.weight(1f))
        }
        Text(rateNote(ui.last30, ui.last90), style = BbhType.Caption, color = Bbh.Muted)
    }
}

/** "86%", or "12×" for a quest that is never owed on a given day. */
private fun rateFigure(r: QuestCalendar.Rate): String = when {
    r.flexible -> "${r.done}×"
    else -> r.percent?.let { "$it%" } ?: "—"
}

private fun rateColor(r: QuestCalendar.Rate): Color {
    val p = r.percent ?: return Bbh.Text
    return when {
        p >= 80 -> Bbh.Success
        p >= 50 -> Bbh.Warning
        else -> Bbh.Danger
    }
}

private fun rateNote(r30: QuestCalendar.Rate, r90: QuestCalendar.Rate): String =
    if (r30.flexible) {
        "Done ${times(r30.done)} in the last 30 days and ${times(r90.done)} in the last 90. " +
            "XP earned is before any heat tax."
    } else {
        "Done on ${r30.done} of the ${days(r30.owed)} it was due in the last 30, and ${r90.done} of ${days(r90.owed)} " +
            "in the last 90. A skip counts as not done; snoozed, paused and no-data days aren't counted. " +
            "XP earned is before any heat tax."
    }

private fun times(n: Int) = if (n == 1) "once" else "$n times"
private fun days(n: Int) = if (n == 1) "1 day" else "$n days"

/** The day states that appear anywhere in the history, once, above the months. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(months: List<QuestCalendar.Month>) {
    val present = months.flatMap { m -> m.weeks.flatten().mapNotNull { it?.second } }.toSet()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        QuestDayState.entries.filter { it in present && it != QuestDayState.FUTURE }.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(stateColors(s).first)
                    .border(1.dp, Bbh.Outline, RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(Space.xs))
                Text(s.label, style = BbhType.Caption, color = Bbh.Muted)
            }
        }
    }
}

/** One month: Mon–Sun columns, each day coloured by what happened, like the five-week strip. */
@Composable
private fun MonthCard(month: QuestCalendar.Month, today: LocalDate) {
    val title = month.month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()).uppercase() + " " + month.month.year
    val cells = month.weeks.flatten().filterNotNull()
    val done = cells.count { it.second == QuestDayState.DONE }
    SystemPanel(Modifier.fillMaxWidth(), title = title) {
        Text(if (done == 1) "Done on 1 day" else "Done on $done days", style = BbhType.Caption, color = Bbh.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    Modifier.weight(1f), style = BbhType.Caption, color = Bbh.Muted, textAlign = TextAlign.Center,
                )
            }
        }
        month.weeks.forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                week.forEach { cell ->
                    if (cell == null) {
                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val (date, state) = cell
                        val (bg, fg) = stateColors(state)
                        val shape = RoundedCornerShape(Radius.xs)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(shape).background(bg)
                                .border(
                                    width = if (date == today) 1.5.dp else 0.dp,
                                    color = if (date == today) Bbh.Primary else Color.Transparent,
                                    shape = shape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${date.dayOfMonth}", color = fg, fontSize = 11.sp,
                                fontWeight = if (state == QuestDayState.DONE) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}
