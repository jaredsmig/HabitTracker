package com.breakingbadhabits.app.ui.character

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import com.breakingbadhabits.app.ui.components.InfoTip
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.vitals.DaySummarySheet
import com.breakingbadhabits.core.DayAudit
import com.breakingbadhabits.core.DayCalendar
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Ledger
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val auditDay = DateTimeFormatter.ofPattern("EEE, MMM d")


/**
 * The score audit: every day the ledger replayed, newest first, one line each. Tap a day for
 * the Day summary, the same screen the Stats calendar opens: why the day came out as it did,
 * quest by quest. The rows come from the same replay as the totals ([Ledger.audit]), so they
 * always add up to them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreAuditSheet(
    ledger: Ledger,
    health: Map<LocalDate, HealthDay>,
    onEditDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val days = remember(ledger) { ledger.audit.asReversed() }
    var open by remember { mutableStateOf<LocalDate?>(null) }
    open?.let { date ->
        val report = remember(ledger, health, date) { DayCalendar.report(ledger, health, date) }
        DaySummarySheet(report, onEdit = { open = null; onEditDay(date) }, onDismiss = { open = null })
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Bbh.Surface1,
        contentColor = Bbh.Text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Bbh.Outline) },
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            item(key = "head") { AuditHeader(ledger, days.size) }
            items(days, key = { it.date.toEpochDay() }) { day ->
                AuditRow(day, onOpen = { open = day.date })
            }
        }
    }
}

@Composable
private fun AuditHeader(ledger: Ledger, count: Int) {
    Column(Modifier.fillMaxWidth().padding(bottom = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Score audit", style = BbhType.ScreenTitle, color = Bbh.Text, modifier = Modifier.weight(1f, fill = false))
            InfoTip(
                "Nothing is stored but what you did. XP, level, heat and shields are worked out again from your " +
                    "history, one day at a time, oldest first. Each row here is one of those days, written down " +
                    "while it was worked out, so the rows always add up to your totals. Tap a day to see why.",
                title = "Where the numbers come from",
            )
        }
        Text(
            "${auditWhole(ledger.totalXp)} XP · level ${ledger.level.level} · heat ${ledger.heat} / ${Ledger.HEAT_MAX}" +
                " · $count ${if (count == 1) "day" else "days"}",
            style = BbhType.BodySmall, color = Bbh.Muted,
        )
        ledger.purity?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Purity (last 7 days): %.1f%%".format(it), style = BbhType.BodySmall, color = Bbh.Crystal)
                InfoTip(
                    "Your XP % (the share of each day done, with skips and snoozes as not done), averaged " +
                        "over the last 7 finished days. Today doesn't count until it's over. Pause days are " +
                        "left out. Just a score: it changes nothing.",
                    title = "Purity",
                )
            }
        }
    }
}

/** One day, one line: tap it for the Day summary. */
@Composable
private fun AuditRow(day: DayAudit, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Radius.md)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Bbh.Surface2)
            .border(1.dp, Bbh.Outline, shape)
            .clickable(onClickLabel = "Show why", onClick = onOpen)
            .padding(horizontal = Space.md, vertical = Space.sm + Space.xxs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Column(Modifier.weight(1f)) {
                Text(
                    day.date.format(auditDay) + when {
                        !day.finished -> " · today"
                        day.paused -> " · paused"
                        else -> ""
                    },
                    style = BbhType.Body, fontWeight = FontWeight.SemiBold, color = Bbh.Text, maxLines = 1,
                )
                Text(summary(day), style = BbhType.Caption, color = Bbh.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                auditSigned(day.netXp) + " XP", style = BbhType.Body, fontWeight = FontWeight.Bold, textAlign = TextAlign.End,
                color = when {
                    day.netXp > 0 -> Bbh.Primary
                    day.netXp < 0 -> Bbh.Danger
                    else -> Bbh.Muted
                },
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Bbh.Muted,
                modifier = Modifier.size(20.dp))
        }
    }
}

/** "8 of 10 done · heat 12 → 20 · 🛡 used". */
private fun summary(day: DayAudit): String = buildList {
    add(if (day.questsDue == 0) "nothing due" else "${day.questsDone} of ${day.questsDue} done")
    add(if (day.heatChange == 0) "heat ${day.heatAfter}" else "heat ${day.heatBefore} → ${day.heatAfter}")
    if (day.levelAfter != day.levelBefore) add("level ${day.levelBefore} → ${day.levelAfter}")
    if (day.shieldUsed) add("shield used")
    if (day.shieldEarned) add("shield earned")
}.joinToString(" · ")
