package com.breakingbadhabits.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.data.sync.SyncStatus
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.SectionLabel
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.AutoSource
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.LinkSpec
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.QuestDayState
import com.breakingbadhabits.core.QuestHistory
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import com.breakingbadhabits.app.ui.components.HintLine

/**
 * A quest up close, Finch-style: big emoji and name, the day's progress with large controls,
 * streak and XP, the last five weeks, how an automatic quest decides, and every action (skip,
 * snooze, undo, edit, open link). Everything shown is read from the replay; nothing is stored.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuestDetailSheet(
    row: HabitDay,
    ledger: Ledger?,
    date: LocalDate,
    autoStatus: String?,
    sync: SyncStatus,
    skipHeat: Int,
    onDismiss: () -> Unit,
    onCheck: () -> Unit,
    onMinus: () -> Unit,
    onMark: (MarkKind?) -> Unit,
    onEdit: () -> Unit,
    onLink: () -> Unit,
    onSync: () -> Unit,
    /** Opens the quest's full history page; the link is hidden when null. */
    onHistory: (() -> Unit)? = null,
    /** Whether usage access is on, for a "Time in an app" quest. */
    usageAccess: Boolean = true,
    /** Opens Android's usage access screen. */
    onUsageAccess: () -> Unit = {},
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() }
    }

    val today = LocalDate.now()
    val future = date.isAfter(today)
    val isToday = date == today
    val parked = row.skipped || row.snoozed
    val habit = row.habit
    val auto = habit.autoRule != AutoRule.None
    val byHand = habit.checkableByHand && !future && !parked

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
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            // ---- who
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(Radius.lg)).background(Bbh.Surface3)
                        .border(1.dp, Bbh.Outline, RoundedCornerShape(Radius.lg)),
                    contentAlignment = Alignment.Center,
                ) { Text(habit.emoji, fontSize = 38.sp) }
                Spacer(Modifier.width(Space.lg))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(habit.name, style = BbhType.ScreenTitle, color = Bbh.Text)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Chip("↻ " + HabitCodec.describe(habit.schedule), Bbh.Muted)
                        if (auto) Chip("⚡ auto", Bbh.Primary)
                    }
                }
            }

            // ---- the day
            BbhCard(Modifier.fillMaxWidth(), accent = if (row.complete) Bbh.Success else Bbh.Primary) {
                Text(if (isToday) "TODAY" else dayLabel(date).uppercase(), style = BbhType.Label, color = Bbh.Muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QuestCheck(row, future, onClick = { if (byHand) onCheck() }, target = 72.dp, ring = 56.dp)
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        Text("${row.progress} / ${row.target}", style = BbhType.Figure,
                            color = if (row.complete) Bbh.Success else Bbh.Text)
                        Text(dayStatus(row, future, skipHeat), style = BbhType.BodySmall, color = Bbh.Muted)
                    }
                }
                if (byHand) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        if (!row.complete) {
                            Button(onClick = onCheck, modifier = Modifier.weight(1f)) {
                                Text(if (row.target > 1) "+1" else "✓ Check off")
                            }
                        }
                        if (row.manual > 0) {
                            OutlinedButton(onClick = onMinus, modifier = Modifier.weight(1f)) {
                                Text(if (row.target > 1 || auto) "Undo one" else "Undo")
                            }
                        }
                    }
                } else if (auto && !habit.checkableByHand && !parked) {
                    HintLine("⚡ Checks itself off from ${sourceName(habit.autoRule.source)}",
                        "You can't check it by hand. Some days the data won't show it? Edit → Auto-complete → " +
                            "\"Also check off by hand\".")
                    if (row.manual > 0) {
                        TextButton(onClick = onMinus) { Text("Clear an old hand check", color = Bbh.Muted) }
                    }
                }
                if (parked) {
                    Button(
                        onClick = { onMark(null) },
                        colors = ButtonDefaults.buttonColors(containerColor = Bbh.Warning, contentColor = Color.Black),
                    ) { Text(if (row.skipped) "Undo skip" else "Undo snooze") }
                }
            }

            // ---- numbers
            val totals = remember(ledger, habit.id) { ledger?.let { QuestHistory.totals(it, habit.id) } }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile("🔥 ${row.streak}", "Streak", Modifier.weight(1f), color = if (row.streak > 1) Bbh.Rust else Bbh.Text)
                StatTile("${totals?.bestStreak ?: 0}", "Best streak", Modifier.weight(1f))
                StatTile("%,d".format(totals?.xp ?: 0L), "XP earned", Modifier.weight(1f), color = Bbh.Primary)
                StatTile("${totals?.daysDone ?: 0}", "Days done", Modifier.weight(1f))
            }
            if (row.weekTarget != null) {
                val done = row.weekDone ?: 0
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("This ${row.period}: $done of ${row.weekTarget}", style = BbhType.BodySmall,
                        fontWeight = FontWeight.SemiBold)
                    MeterBar(done.toFloat() / row.weekTarget!!, color = Bbh.Success)
                }
            }

            // ---- the last five weeks
            if (ledger != null) {
                SystemPanel(Modifier.fillMaxWidth(), title = "LAST 5 WEEKS") {
                    HistoryGrid(ledger, habit.id, date)
                    if (onHistory != null) {
                        TextButton(onClick = { close(onHistory) }) { Text("See full history →", color = Bbh.Primary) }
                    }
                }
            }
            Text("XP earned is before any heat tax.", style = BbhType.Caption, color = Bbh.Muted)

            // ---- how an automatic quest decides
            if (auto) {
                val rule = habit.autoRule
                val at = if (rule.source == AutoSource.BUDGET) sync.ynabAt else sync.healthAt
                SystemPanel(Modifier.fillMaxWidth(), title = "AUTO", accent = Bbh.Primary) {
                    Text(rule.explain, style = BbhType.Body, fontWeight = FontWeight.SemiBold)
                    if (!future) {
                        Text("Right now: " + (autoStatus ?: "no data yet"), style = BbhType.BodySmall,
                            color = if (row.complete) Bbh.Success else Bbh.Primary)
                    }
                    if (rule.source == AutoSource.APP_TIME && !usageAccess) {
                        Text("Needs usage access: without it the app can't see time in other apps.",
                            style = BbhType.BodySmall, color = Bbh.Hazmat)
                        Button(onClick = onUsageAccess) { Text("Turn on usage access") }
                    }
                    if (rule.source == AutoSource.APP_TIME) {
                        HintLine("Stays on this phone", "Only the minutes for the app this quest watches are " +
                            "kept, one number a day. They're never sent anywhere or logged. Updates each time " +
                            "you open this app, and about hourly in the background.")
                    }
                    // Lift workouts are logged in this app: there is nothing to sync.
                    if (rule.source != AutoSource.LIFTING && rule.source != AutoSource.APP_TIME) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Last ${sourceName(rule.source)} sync: " + (at?.let(::ago) ?: "never"),
                            Modifier.weight(1f), style = BbhType.Caption, color = Bbh.Muted)
                        TextButton(onClick = onSync, enabled = !sync.busy) {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(Space.xs))
                            Text(if (sync.busy) "Syncing…" else "Sync")
                        }
                    }
                    sync.phase?.let { Text("⟳ $it", style = BbhType.Caption, color = Bbh.Primary) }
                    if (!habit.checkableByHand) {
                        HintLine("Data won't show it some days?", "Edit → Auto-complete → \"Also check off by hand\", " +
                            "and you can tap it done yourself.")
                    }
                }
            }

            // ---- actions
            SectionLabel("Actions")
            val canPark = canPark(row, future)
            val canSkip = canPark && row.canSkip
            val canSnooze = canPark && row.canSnooze && isToday
            val canMove = canSkip && row.canMove && isToday
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (canSkip) {
                    OutlinedButton(onClick = { close { onMark(MarkKind.SKIP) } }) { Text("⏭  Skip today") }
                }
                if (canSnooze) {
                    OutlinedButton(onClick = { close { onMark(MarkKind.SNOOZE) } }) { Text("💤  Snooze till tomorrow") }
                }
                if (canMove) {
                    OutlinedButton(onClick = { close { onMark(MarkKind.SNOOZE) } }) { Text("➡  Move to tomorrow") }
                }
                if (parked) {
                    OutlinedButton(onClick = { onMark(null) }) {
                        Text(when {
                            row.skipped -> "Undo skip"
                            row.moved -> "Undo move"
                            else -> "Undo snooze"
                        })
                    }
                }
                OutlinedButton(onClick = { close(onEdit) }) {
                    Icon(Icons.Filled.Edit, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text("Edit")
                }
                if (habit.link != null) {
                    // A video picker opens its own sheet, so this one steps aside first.
                    val picker = LinkSpec.decode(habit.link) is LinkSpec.VideoPicker
                    OutlinedButton(onClick = { if (picker) close(onLink) else onLink() }) {
                        Icon(if (picker) Icons.Filled.PlayArrow else Icons.AutoMirrored.Filled.OpenInNew, null,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Space.xs))
                        Text(if (picker) "Pick a video" else "Open link")
                    }
                }
            }
            if (row.canSkip) {
                Text(
                    "Skip: +$skipHeat heat, the streak pauses, and no XP today; the day can't be perfect. " + when {
                        row.flexible -> "This quest can slide until its next day: leaving it costs nothing until " +
                            "then, and Snooze just hides it till tomorrow. Not done by then: one miss."
                        row.canMove -> "Must be done today. Move to tomorrow is for when the day itself moves " +
                            "(a holiday): no cost today, and tomorrow it's due."
                        else -> ""
                    },
                    style = BbhType.Caption, color = Bbh.Muted,
                )
            } else {
                if (row.periodQuest) {
                    HintLine("Snooze only", "This one counts sessions over the ${row.period}: a day without it costs " +
                        "nothing. Snooze hides it till tomorrow while the ${row.period} has room for it.")
                } else {
                    HintLine("No skip or snooze here", "Skip and snooze are for quests on a fixed schedule. This one is " +
                        "already flexible.")
                }
            }
        }
    }
}

/** Mon–Sun columns, five weeks down, each day coloured by what happened; a legend below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryGrid(ledger: Ledger, habitId: Long, shown: LocalDate) {
    val weeks = remember(ledger, habitId) { QuestHistory.weeks(ledger, habitId) }
    val today = ledger.today
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    Modifier.weight(1f), style = BbhType.Caption, color = Bbh.Muted, textAlign = TextAlign.Center,
                )
            }
        }
        weeks.forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                week.forEach { (date, state) ->
                    val (bg, fg) = stateColors(state)
                    val shape = RoundedCornerShape(Radius.xs)
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(shape).background(bg)
                            .border(
                                width = if (date == today || date == shown) 1.5.dp else 0.dp,
                                color = if (date == today) Bbh.Primary else if (date == shown) Bbh.Warning else Color.Transparent,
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
        Spacer(Modifier.height(Space.xs))
        val present = weeks.flatten().map { it.second }.toSet()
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
}

/** Background and text colour of one calendar day. Shared with the full history page. */
internal fun stateColors(state: QuestDayState): Pair<Color, Color> = when (state) {
    QuestDayState.DONE -> Bbh.Success to Color(0xFF0B1A0D)
    QuestDayState.PARTIAL -> Bbh.Success.copy(alpha = .35f) to Bbh.Text
    QuestDayState.MISSED -> Bbh.Danger.copy(alpha = .75f) to Color.White
    QuestDayState.HONEST -> Bbh.Sand.copy(alpha = .8f) to Color.Black
    QuestDayState.SKIPPED -> Bbh.Warning.copy(alpha = .75f) to Color.Black
    QuestDayState.SNOOZED -> Bbh.Primary.copy(alpha = .45f) to Bbh.Text
    QuestDayState.PAUSED -> Bbh.Sand.copy(alpha = .35f) to Bbh.Text
    QuestDayState.EXCUSED -> Bbh.Surface3 to Bbh.Muted
    QuestDayState.OPEN -> Bbh.Primary.copy(alpha = .12f) to Bbh.Text
    QuestDayState.OPTIONAL -> Bbh.Surface2 to Bbh.Muted
    QuestDayState.NOT_DUE -> Color.Transparent to Bbh.Muted.copy(alpha = .6f)
    QuestDayState.FUTURE -> Color.Transparent to Bbh.Muted.copy(alpha = .3f)
}

private fun sourceName(source: AutoSource): String = if (source == AutoSource.BUDGET) "YNAB" else "Health Connect"

private fun dayLabel(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + date.dayOfMonth

/** One line under the big progress figure. */
private fun dayStatus(row: HabitDay, future: Boolean, skipHeat: Int): String = when {
    future -> "Not here yet."
    row.skipped -> "Skipped · +$skipHeat heat, streak paused."
    row.snoozed && (row.flexible || row.periodQuest) -> "Snoozed: hidden till tomorrow, no cost."
    row.moved -> "Moved to tomorrow. Due then."
    row.snoozed -> "Snoozed to tomorrow. You'll owe it twice."
    row.complete && row.autoCompleted -> "Done, by its data."
    row.complete -> "Done."
    row.excused -> "No data that day, so it isn't counted."
    row.honestMiss -> "Honest miss: logged everything" + (row.overByKcal?.let { ", over by %,d kcal".format(it) } ?: "") +
        ". No heat for that."
    !row.due -> "Not due this day."
    row.progress > 0 -> "${row.target - row.progress} more to go."
    row.carried && row.owed > row.habit.target -> "Owed twice today: snoozed from yesterday."
    row.carried -> "Moved from yesterday: due today."
    row.lateFor != null -> "Still open from its day. It pays the usual XP; not done by its next day, it's one miss."
    else -> "Not done yet."
}
