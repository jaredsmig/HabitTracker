package com.breakingbadhabits.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.UpcomingQuest
import com.breakingbadhabits.core.UpcomingReason
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val upcomingDay = DateTimeFormatter.ofPattern("EEEE, MMMM d")

/**
 * "Coming up": what a future [date] will ask for ([com.breakingbadhabits.core.Ledger.upcoming]),
 * each quest with a short reason. No XP or heat: the day hasn't happened. The one thing it can
 * change is whether the day is a pause day ([onSetPaused]), planned ahead for travel or sickness;
 * that uses the same pause days as Pause on the Player tab. Opened from a future day on the Stats
 * calendar and from "Tomorrow ›" at the bottom of Today.
 *
 * @param paused whether [date] is already a pause day
 * @param onSetPaused pause (true) or unpause (false) [date]
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingSheet(
    date: LocalDate,
    today: LocalDate,
    quests: List<UpcomingQuest>,
    paused: Boolean,
    onSetPaused: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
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
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Text(
                        (if (date == today.plusDays(1)) "Tomorrow · " else "") + date.format(upcomingDay),
                        style = BbhType.ScreenTitle, color = Bbh.Text,
                    )
                    Text("Coming up, as things stand now. Nothing here is scored yet.",
                        style = BbhType.BodySmall, color = Bbh.Muted)
                }
            }
            item(key = "pause") {
                if (paused) {
                    SystemPanel(Modifier.fillMaxWidth(), title = "PAUSED", accent = Bbh.Hazmat) {
                        Text("This day is paused. Nothing will be judged that day: no heat, no XP lost, " +
                            "no broken streaks. Quests you check off still pay.",
                            style = BbhType.BodySmall, color = Bbh.Text)
                        OutlinedButton(onClick = { onSetPaused(false) }) { Text("Unpause") }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Travelling or sick that day?", Modifier.weight(1f),
                            style = BbhType.BodySmall, color = Bbh.Muted)
                        OutlinedButton(onClick = { onSetPaused(true) }) { Text("Pause this day") }
                    }
                }
            }
            item(key = "quests") {
                SystemPanel(Modifier.fillMaxWidth(), title = if (paused) "WOULD BE ON THE LIST" else "COMING UP") {
                    if (quests.isEmpty()) {
                        Text("Nothing on the list for this day.", style = BbhType.BodySmall, color = Bbh.Muted)
                    } else {
                        quests.forEach { UpcomingLine(it, today) }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpcomingLine(q: UpcomingQuest, today: LocalDate) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${q.habit.emoji}  ${q.habit.name}", style = BbhType.BodySmall, color = Bbh.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(q.describe(today), style = BbhType.Caption, color = Bbh.Muted)
        }
        tagFor(q.reason)?.let { (word, color) ->
            Text(
                word, style = BbhType.Caption, color = color, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = Space.xs).clip(RoundedCornerShape(Radius.sm))
                    .background(color.copy(alpha = .15f))
                    .padding(horizontal = Space.sm, vertical = Space.xxs),
            )
        }
    }
}

/** A small tag for the reasons worth spotting at a glance: what you pushed there, and what's left over. */
private fun tagFor(reason: UpcomingReason): Pair<String, Color>? = when (reason) {
    UpcomingReason.MOVED -> "Moved" to Bbh.Hazmat
    UpcomingReason.SLIDING -> "Sliding" to Bbh.Sand
    else -> null
}
