package com.breakingbadhabits.app.ui.today

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.breakingbadhabits.app.data.settings.TodaySort
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import android.widget.Toast
import androidx.compose.foundation.background
import com.breakingbadhabits.core.IconCatalog
import com.breakingbadhabits.core.Targets
import com.breakingbadhabits.core.TypedWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.GameState
import com.breakingbadhabits.app.ui.components.Avatar
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.CalorieOverWarning
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.components.DayStatusCards
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.FoodLogged
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.components.QuickSyncLine
import com.breakingbadhabits.app.ui.components.Reward
import com.breakingbadhabits.app.ui.components.RewardPopup
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.TargetsStrip
import com.breakingbadhabits.app.ui.components.calorieLimit
import com.breakingbadhabits.app.ui.milestones.MilestoneCard
import com.breakingbadhabits.app.ui.milestones.forDisplay
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.HabitDay
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.LinkSpec
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.MilestoneEvent
import com.breakingbadhabits.core.MilestoneEventKind
import com.breakingbadhabits.core.MilestoneState
import com.breakingbadhabits.core.heatChange
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import com.breakingbadhabits.app.ui.character.ScoreWhySheet
import com.breakingbadhabits.core.EndOfDayWrap
import androidx.compose.material.icons.outlined.Info

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onEdit: (Long) -> Unit,
    onMilestones: () -> Unit,
    /** Opens one milestone straight away, from its card on Today. */
    onMilestone: (Long) -> Unit = { onMilestones() },
    /** Opens Settings → Sync & connections, where everything about syncing lives. */
    onOpenSync: () -> Unit,
    /** Opens a quest's full history page (from its detail view). */
    onQuestHistory: (Long) -> Unit = {},
    /**
     * Set when this screen edits a past day (opened from the Day summary on Stats): a back arrow
     * replaces the player bar. The Today tab leaves it null and always shows today.
     */
    onBack: (() -> Unit)? = null,
    /** Opens the All quests list (the list icon in the header). Null hides the icon. */
    onAllQuests: (() -> Unit)? = null,
    vm: TodayViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val calorieRing by vm.calorieRing.collectAsStateWithLifecycle()
    val calorieTarget by vm.calorieTarget.collectAsStateWithLifecycle()
    val foodAllowed by vm.foodAllowed.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val wrapSession by vm.wrap.collectAsStateWithLifecycle()
    /** The quest whose detail view is open, by id: the row itself is looked up fresh each time. */
    var detailId by remember { mutableStateOf<Long?>(null) }
    /** Whether the "Coming up" sheet for tomorrow is open. */
    var upcomingOpen by remember { mutableStateOf(false) }
    /** Whether quick add (a one-off task) is open. */
    var quickOpen by remember { mutableStateOf(false) }
    /** The quest whose video picker is open: its link is a `yt:` channel, not a page to open. */
    var pickerId by remember { mutableStateOf<Long?>(null) }
    fun openLink(row: HabitDay) {
        if (LinkSpec.decode(row.habit.link) is LinkSpec.VideoPicker) {
            detailId = null
            pickerId = row.habit.id
        } else {
            vm.openLink(row)
        }
    }
    var reward by remember { mutableStateOf<Reward?>(null) }
    var levelUp by remember { mutableStateOf<SystemEvent.LevelUp?>(null) }
    var limitOpen by remember { mutableStateOf(false) }
    // "No scale? Type your weight" on the weigh-in quest, for the day shown.
    var weightOpen by remember { mutableStateOf(false) }
    var levelLost by remember { mutableStateOf<SystemEvent.LevelLost?>(null) }
    var perfectDay by remember { mutableStateOf<SystemEvent.PerfectDay?>(null) }
    var shieldUsed by remember { mutableStateOf<SystemEvent.ShieldUsed?>(null) }
    var milestoneHits by remember { mutableStateOf<List<MilestoneEvent>>(emptyList()) }
    var whyOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        var n = 0L
        vm.events.collect { event ->
            when (event) {
                is SystemEvent.Progress -> reward = Reward(
                    id = ++n,
                    header = when {
                        event.xpDelta < 0 -> "UNDONE"
                        event.done -> "QUEST CLEARED"
                        else -> "PROGRESS"
                    },
                    name = event.name, emoji = event.emoji,
                    amount = (if (event.xpDelta >= 0) "+" else "−") + kotlin.math.abs(event.xpDelta) + " XP",
                    positive = event.xpDelta >= 0, undoable = true,
                    detail = xpSource(event),
                )
                is SystemEvent.Parked -> reward = Reward(
                    id = ++n,
                    header = if (event.kind == MarkKind.SKIP) "SKIPPED" else "SNOOZED TO TOMORROW",
                    name = event.name, emoji = event.emoji,
                    amount = if (event.kind == MarkKind.SKIP) heatChange(event.heat ?: 0) else null,
                    positive = false, undoable = true,
                )
                is SystemEvent.LevelUp -> levelUp = event
                is SystemEvent.LevelLost -> levelLost = event
                is SystemEvent.PerfectDay -> perfectDay = event
                is SystemEvent.ShieldUsed -> shieldUsed = event
                // Several can land at once (a jump past two checkpoints): show them together.
                is SystemEvent.MilestoneHit -> milestoneHits = milestoneHits + event.event
            }
        }
    }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        vm.linkErrors.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(Unit) { vm.askWeight.collect { weightOpen = true } }
    LaunchedEffect(reward?.id) {
        if (reward != null) {
            delay(3500) // long enough to reach Undo
            reward = null
        }
    }

    val fabWatcher = remember { FabScrollWatcher() }
    Box(Modifier.fillMaxSize().nestedScroll(fabWatcher)) {
        // Dragging reorders a local copy for instant feedback; the drop is then saved, and the
        // saved order flows back in. While a drag is in flight, incoming updates wait.
        var local by remember { mutableStateOf(ui.rows) }
        var draggedId by remember { mutableStateOf<Long?>(null) }
        // Keyed on the saved rows only: a drop is followed by the saved order arriving, which is
        // what re-syncs. Re-syncing on the drop itself would snap the row back for a moment.
        LaunchedEffect(ui.rows) { if (draggedId == null) local = ui.rows }
        val listState = rememberLazyListState()
        val reorderState = rememberReorderableLazyListState(listState) { from, to ->
            val f = local.indexOfFirst { it.habit.id == from.key }
            val t = local.indexOfFirst { it.habit.id == to.key }
            // Only quest rows trade places; the header items above them are not movable.
            if (f >= 0 && t >= 0) local = local.toMutableList().apply { add(t, removeAt(f)) }
        }
        val onDropped: () -> Unit = {
            val id = draggedId
            if (id != null) {
                val i = local.indexOfFirst { it.habit.id == id }
                if (i >= 0) vm.reorder(id, local.getOrNull(i - 1)?.habit?.id, local.getOrNull(i + 1)?.habit?.id)
            }
            draggedId = null
        }
        val ledger = ui.game?.ledger
        val today = GameClock.today()
        val future = ui.date.isAfter(today)

        // Pull down from the top of the list to sync, like the sync icon.
        PullToRefreshBox(
            isRefreshing = sync.busy,
            onRefresh = vm::syncNow,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.md, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Space.stack),
            ) {
                val editing = vm.editing
                if (editing != null) {
                    item(key = "editing") {
                        ScreenHeader(
                            "Edit check-ins", onBack = onBack, edge = 0.dp,
                            subtitle = editing.format(DateTimeFormatter.ofPattern("EEEE, MMMM d")) +
                                " · your score is worked out again from them",
                        )
                    }
                } else if (Bbh.fresh) {
                    // Fresh: one compact block for the player, the day and sync, so quests start higher.
                    ui.game?.let { game ->
                        val top = ledger?.day(ui.date)
                        item(key = "fresh-header") {
                            FreshHeader(
                                title = dayTitle(ui.date),
                                game = game,
                                done = ui.doneCount,
                                due = ui.dueCount,
                                xp = top?.xp ?: 0L,
                                share = top?.paidShare,
                                lost = top?.xpLost ?: 0L,
                                sync = if (ui.rows.any { it.habit.autoRule != AutoRule.None }) sync else null,
                                onSync = vm::syncNow,
                                onSyncDetails = onOpenSync,
                                hideCompleted = ui.hideCompleted,
                                onToggleHide = { vm.setHideCompleted(!ui.hideCompleted) },
                                onAllQuests = onAllQuests,
                                onWhy = { whyOpen = true },
                            )
                        }
                    }
                } else {
                    ui.game?.let { game -> item { PlayerBar(game, onWhy = { whyOpen = true }) } }
                }
                // Under Fresh the header above already holds the day line and sync.
                val freshTop = Bbh.fresh && editing == null && ui.game != null
                val dayTargets = ledger?.day(ui.date)?.targets.orEmpty()
                // No calorie limit (Show only): a food tile shows what Cronometer logged instead, once
                // food can be read or has ever arrived.
                val health = ui.game?.health.orEmpty()
                // A limit typed for the day puts the calorie ring back, so no food tile beside it.
                val food = if (calorieTarget?.showOnly == true && dayTargets.calorieLimit() == null &&
                    (foodAllowed || health.values.any { it.foodLogged })) FoodLogged(health[ui.date]?.caloriesIn) else null
                if (dayTargets.isNotEmpty() || food != null) item {
                    TargetsStrip(dayTargets, targetStyle, calorieStyle = calorieRing, food = food, onCalories = vm::openCronometer,
                        onCaloriesHold = if (ui.date == today) ({ limitOpen = true }) else null)
                }
                // Past the calorie limit: a red warning right under the rings, whichever way they're drawn.
                dayTargets.calorieLimit()?.takeIf { it.over }?.let { limit ->
                    item(key = "calorie-over") { CalorieOverWarning(limit, isToday = ui.date == today) }
                }
                // The one or two milestones closest to their date; the rest are under Settings → Goals & targets → Milestones.
                val openMilestones = if (editing != null) emptyList() else ledger?.milestones.orEmpty().forDisplay()
                    .filter { it.state == MilestoneState.OPEN }.take(if (Bbh.fresh) 1 else 2)
                items(openMilestones, key = { "milestone-${it.milestone.id}" }) { status ->
                    MilestoneCard(status, onClick = { onMilestone(status.milestone.id) })
                }
                // What is special about this day's judging: paused, shielded, or a redemption quest.
                val daySummary = ledger?.day(ui.date)
                if (daySummary != null && (daySummary.paused || daySummary.shieldUsed || daySummary.redemption != null)) {
                    item {
                        DayStatusCards(daySummary, isToday = ui.date == today, onResume = vm::resumeFromPause)
                    }
                }
                if (!freshTop && ui.rows.any { it.habit.autoRule != AutoRule.None }) {
                    item { QuickSyncLine(sync, onSync = vm::syncNow, onOpen = onOpenSync) }
                }
                if (!freshTop) item {
                    DayHeader(
                        date = ui.date,
                        done = ui.doneCount,
                        due = ui.dueCount,
                        parked = ui.parkedCount,
                        xp = daySummary?.xp ?: 0L,
                        share = daySummary?.paidShare,
                        lost = daySummary?.xpLost ?: 0L,
                        // The eye shows what you see; tapping it makes the opposite the lasting choice.
                        hideCompleted = ui.hideCompleted,
                        onToggleHide = { vm.setHideCompleted(!ui.hideCompleted) },
                        onAllQuests = onAllQuests,
                        onWhy = if (ledger != null) ({ whyOpen = true }) else null,
                    )
                }
                // The wrap: any time of day, while anything is left to swipe.
                if (editing == null && ui.game != null) {
                    val cards = EndOfDayWrap.deck(ui.allRows).size
                    if (cards > 0) {
                        item(key = "day-wrap") { WrapEntryCard(cards, onClick = { vm.openWrap() }) }
                    }
                }
                // How the quests still to do are sorted, right by the list.
                if (editing == null && local.isNotEmpty()) {
                    item(key = "sort-order") { SortPicker(ui.sort, vm::setSort) }
                }
                if (local.isEmpty()) {
                    item {
                        when {
                            ui.game != null && ui.game!!.habits.none { !it.archived } -> EmptyState(
                                emoji = "🧪",
                                title = "No quests yet",
                                body = "Add your first habit and start cooking. Each one you check off earns XP.",
                                action = { Button(onClick = { onEdit(0) }) { Text("+ New quest") } },
                            )
                            // The row below says what's tucked away and shows it.
                            ui.allRows.isNotEmpty() -> EmptyState(
                                emoji = "✅",
                                title = "All done for the day",
                                body = "Nothing left to do. Finished quests are tucked away below.",
                            )
                            else -> EmptyState(
                                emoji = "🏜️",
                                title = "Nothing due",
                                body = "A rest day. Nothing is on the list for this day.",
                            )
                        }
                    }
                }
                items(local, key = { it.habit.id }) { row ->
                    ReorderableItem(reorderState, key = row.habit.id) { isDragging ->
                        val skipHeat = skipHeatFor(ledger, row, ui.date)
                        val canCheck = !future && !row.skipped && !row.snoozed && !row.complete && row.habit.checkableByHand
                        val canSkip = canPark(row, future) && row.canSkip
                        // Snoozing is for today only, and never for a quest already carried from yesterday.
                        val canSnooze = canPark(row, future) && row.canSnooze && ui.date == today
                        SwipeRow(
                            canCheck = canCheck,
                            canSkip = canSkip,
                            canSnooze = canSnooze,
                            skipHeat = skipHeat,
                            period = row.period.takeIf { row.paysAtPeriodEnd },
                            preview = { vm.preview(row, canCheck, canSkip, canSnooze) },
                            ledger = ledger,
                            onCheck = { vm.tap(row) },
                            onSkip = { vm.mark(row, MarkKind.SKIP) },
                            onSnooze = { vm.mark(row, MarkKind.SNOOZE) },
                            // Swipe the same way again to take it back.
                            undo = swipeUndoFor(row, future),
                            onUndo = { if (row.skipped || row.snoozed) vm.mark(row, null) else vm.uncheck(row) },
                        ) {
                            QuestRow(
                                row = row,
                                future = future,
                                autoStatus = ui.autoStatus[row.habit.id],
                                skipHeat = skipHeat,
                                lifted = isDragging,
                                onOpen = { detailId = row.habit.id },
                                onCheck = { vm.tap(row) },
                                onLink = { openLink(row) },
                                handle = {
                                    // Its own strip at the row's start, so reordering never lands on a tap target.
                                    Box(
                                        Modifier.size(width = 30.dp, height = 44.dp).draggableHandle(
                                            onDragStarted = { draggedId = row.habit.id },
                                            onDragStopped = onDropped,
                                        ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.DragIndicator, "Drag to reorder",
                                            tint = Bbh.Muted.copy(alpha = .7f), modifier = Modifier.size(20.dp))
                                    }
                                },
                            )
                        }
                    }
                }
                // The row at the end of the list, in parts that work on their own: done (shown for
                // now, or tucked away again without scrolling back up to the eye), skipped & snoozed,
                // and not needed (ticked, but nothing was asked of you today); the last two are
                // lasting choices, the same ones as in Settings → Look. A part with nothing to count
                // isn't there.
                val parkedRows = ui.skippedRows + ui.snoozedRows
                if (ui.doneRows > 0 || parkedRows > 0 || ui.notNeededRows > 0) {
                    item(key = "hidden-row") {
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            if (ui.doneRows > 0) {
                                HiddenRow("✓ ${ui.doneRows} done — " + if (ui.hideCompleted) "Show" else "Hide") {
                                    vm.showHidden(ui.hideCompleted)
                                }
                            }
                            if (parkedRows > 0) {
                                HiddenRow(parkedSummary(ui.skippedRows, ui.snoozedRows) + " — " + if (ui.showParked) "Hide" else "Show") {
                                    vm.setShowParked(!ui.showParked)
                                }
                            }
                            if (ui.notNeededRows > 0) {
                                HiddenRow("○ ${ui.notNeededRows} not needed — " + if (ui.showNotNeeded) "Hide" else "Show") {
                                    vm.setShowNotNeeded(!ui.showNotNeeded)
                                }
                            }
                        }
                    }
                }
                // A peek at tomorrow: what's due, what you moved there, what's still sliding.
                if (editing == null && ledger != null && ui.date == ledger.today) {
                    item(key = "tomorrow") {
                        TextButton(onClick = { upcomingOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Tomorrow ›", color = Bbh.Primary)
                        }
                    }
                }
            }
        }
        AddFab(visible = fabWatcher.visible, onQuickTask = { quickOpen = true }, onNewQuest = { onEdit(0) })
        RewardPopup(reward, popupStyle, onUndo = { reward = null; vm.undo() })
        if (wrapSession != null) DayWrapDialog(vm, onClose = vm::closeWrap)
    }

    val game = ui.game
    if (whyOpen && game != null) {
        ScoreWhySheet(game.ledger, ui.date, onDismiss = { whyOpen = false })
    }
    if (quickOpen) {
        val yours = remember(game) { IconCatalog.yours(game?.habits.orEmpty().map { it.emoji }) }
        QuickTaskSheet(onSave = vm::addQuickTask, onDismiss = { quickOpen = false }, yours = yours)
    }
    if (upcomingOpen && game != null) {
        val tomorrow = game.ledger.today.plusDays(1)
        val delta = remember(game) { game.ledger.upcomingDelta(tomorrow, game.habits) }
        if (delta != null) UpcomingSheet(
            game.ledger.today, delta, paused = game.ledger.isPaused(tomorrow),
            onSetPaused = { vm.setDayPaused(tomorrow, it) },
            onEdit = { id -> upcomingOpen = false; onEdit(id) },
            onDismiss = { upcomingOpen = false },
        )
    }

    val detailRow: HabitDay? = detailId?.let { id -> ui.allRows.firstOrNull { it.habit.id == id } }
    // The quest left the day shown (another day picked, or it was removed): close quietly.
    LaunchedEffect(detailId, detailRow == null) { if (detailId != null && detailRow == null) detailId = null }
    if (detailRow != null) {
        val shownDate = ui.date
        QuestDetailSheet(
            row = detailRow,
            ledger = ui.game?.ledger,
            date = shownDate,
            autoStatus = ui.autoStatus[detailRow.habit.id],
            sync = sync,
            skipHeat = skipHeatFor(ui.game?.ledger, detailRow, shownDate),
            onDismiss = { detailId = null },
            onCheck = { vm.tap(detailRow) },
            onMinus = { vm.minusOne(detailRow) },
            onMark = { kind -> vm.mark(detailRow, kind) },
            onEdit = { onEdit(detailRow.habit.id) },
            onLink = { openLink(detailRow) },
            onSync = vm::syncNow,
            onHistory = { onQuestHistory(detailRow.habit.id) },
            onBumpCount = { delta -> vm.bumpNameCount(detailRow.habit.id, delta) },
            usualMinute = ui.game?.usualTimes?.get(detailRow.habit.id),
            preview = { c, k, z -> vm.preview(detailRow, c, k, z) },
            onCheckByHand = { vm.checkOffByHand(detailRow) },
            typedWeight = ui.game?.health?.get(shownDate)?.typedWeightLb,
            onTypeWeight = { weightOpen = true },
        )
    }

    val pickerHabit = pickerId?.let { id -> ui.allRows.firstOrNull { it.habit.id == id }?.habit }
    val pickerSpec = LinkSpec.decode(pickerHabit?.link) as? LinkSpec.VideoPicker
    if (pickerHabit != null && pickerSpec != null) {
        VideoPickerSheet(
            habit = pickerHabit,
            spec = pickerSpec,
            onDismiss = { pickerId = null },
            onError = { Toast.makeText(context, "${pickerHabit.name}: $it", Toast.LENGTH_LONG).show() },
        )
    }

    if (milestoneHits.isNotEmpty()) {
        val reached = milestoneHits.any { it.kind == MilestoneEventKind.REACHED }
        AlertDialog(
            onDismissRequest = { milestoneHits = emptyList() },
            confirmButton = { TextButton(onClick = { milestoneHits = emptyList() }) { Text("Continue") } },
            title = {
                Text(if (reached) "[SYSTEM] MILESTONE REACHED" else "[SYSTEM] MILESTONE", style = BbhType.Label,
                    fontSize = 14.sp, color = if (reached) Bbh.Success else Bbh.Primary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.md), modifier = Modifier.fillMaxWidth()) {
                    milestoneHits.forEach { hit ->
                        Column {
                            Text("${hit.emoji}  ${hit.name}", style = BbhType.Title)
                            Text(
                                when (hit.kind) {
                                    MilestoneEventKind.CHECKPOINT -> "${hit.percent}% of the way there. The reward comes when you reach it."
                                    MilestoneEventKind.REACHED -> "You made it. Heat wiped to zero."
                                    MilestoneEventKind.PARTIAL ->
                                        "The date passed at ${hit.percent}%. You're paid for how far you got, and you can set a new date for the rest."
                                },
                                style = BbhType.BodySmall, color = Bbh.Muted,
                            )
                            if (hit.xp > 0) Text("+" + "%,d".format(hit.xp) + " XP", color = Bbh.Hazmat,
                                fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                    }
                }
            },
            containerColor = Bbh.Surface1,
        )
    }

    if (weightOpen) {
        WeightDialog(
            current = ui.game?.health?.get(ui.date)?.typedWeightLb,
            onSet = { text -> vm.setTypedWeight(text).also { ok -> if (ok) weightOpen = false } },
            onDismiss = { weightOpen = false },
        )
    }

    if (limitOpen) {
        val today = GameClock.today()
        DayLimitDialog(
            current = ui.game?.health?.get(today)?.typedCalories,
            onSet = { text -> vm.setDayCalories(today, text).also { ok -> if (ok) limitOpen = false } },
            onDismiss = { limitOpen = false },
        )
    }

    levelUp?.let { event ->
        AlertDialog(
            onDismissRequest = { levelUp = null },
            confirmButton = { TextButton(onClick = { levelUp = null }) { Text("Continue") } },
            title = { Text("[SYSTEM] LEVEL UP", style = BbhType.Label, fontSize = 14.sp, color = Bbh.Primary) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    event.newRank?.let { Avatar(it, size = 120.dp) }
                    Text("You reached level ${event.level}.", style = BbhType.Title, fontSize = 20.sp)
                    event.newRank?.let {
                        Spacer(Modifier.size(Space.sm))
                        Text("New rank: ${it.title}", color = Bbh.Hazmat, fontWeight = FontWeight.Bold)
                        Text(it.tagline, color = Bbh.Muted, style = BbhType.BodySmall)
                    }
                }
            },
            containerColor = Bbh.Surface1,
        )
    }

    perfectDay?.let { event ->
        // Once a day, apart from the XP popup: the moment the last due quest is checked.
        PerfectDayCard(event, onDismiss = { perfectDay = null })
    }

    shieldUsed?.let {
        AlertDialog(
            onDismissRequest = { shieldUsed = null },
            confirmButton = { TextButton(onClick = { shieldUsed = null }) { Text("Continue") } },
            title = { Text("[SYSTEM] SHIELD USED", style = BbhType.Label, fontSize = 14.sp, color = Bbh.Crystal) },
            text = { Text("🛡 Shield used yesterday: no XP lost, streaks kept.", style = BbhType.Title, fontSize = 18.sp) },
            containerColor = Bbh.Surface1,
        )
    }

    levelLost?.let { event ->
        AlertDialog(
            onDismissRequest = { levelLost = null },
            confirmButton = { TextButton(onClick = { levelLost = null }) { Text("Continue") } },
            title = { Text("[SYSTEM] LEVEL LOST", style = BbhType.Label, fontSize = 14.sp, color = Bbh.Danger) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    event.newRank?.let { Avatar(it, size = 120.dp) }
                    Text("Missed days took you back to level ${event.level}.", style = BbhType.Title, fontSize = 20.sp)
                    event.newRank?.let {
                        Spacer(Modifier.size(Space.sm))
                        Text("Rank lost. Back to: ${it.title}", color = Bbh.Danger, fontWeight = FontWeight.Bold)
                        Text(it.tagline, color = Bbh.Muted, style = BbhType.BodySmall)
                    }
                    Spacer(Modifier.size(Space.sm))
                    Text("XP lost to missed days. A day ${"%d".format(Math.round(ui.game?.ledger?.rules?.safeShare?.times(100) ?: 75.0))}% done or better loses nothing.",
                        color = Bbh.Muted, style = BbhType.BodySmall)
                }
            },
            containerColor = Bbh.Surface1,
        )
    }
}

/**
 * Where a popup's XP came from: the day's XP now and how much of it is done — "+100 XP · all
 * done today", "+70 XP · 70% done" — with "· −15% heat tax" when heat took a cut. A quest that
 * isn't complete yet says how far it got. Null when nothing moved.
 */
internal fun xpSource(event: SystemEvent.Progress): String? {
    if (event.xpDelta == 0L && event.questXp == 0L) return null
    val share = event.dayShare
    val what = when {
        !event.done && event.target > 1 && event.xpDelta >= 0 -> "${event.progress} of ${event.target} done"
        share == null -> return null
        share >= 1.0 - 1e-9 -> "all done today"
        else -> "${Math.round(share * 100)}% done"
    }
    val tax = if (event.taxPercent > 0) " · −${event.taxPercent}% heat tax" else ""
    return "+${event.dayXp} XP · $what$tax"
}

private fun dayTitle(date: LocalDate): String {
    val today = GameClock.today()
    val label = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    return "$label, " + date.format(DateTimeFormatter.ofPattern("MMM d"))
}

/** "✓ 5 done · 2 skipped · 1 snoozed": what the end-of-list row says is tucked away. */
private fun parkedSummary(skipped: Int, snoozed: Int): String = listOfNotNull(
    skipped.takeIf { it > 0 }?.let { "⏭ $it skipped" },
    snoozed.takeIf { it > 0 }?.let { "💤 $it snoozed" },
).joinToString(" · ")

/** One part of the compact row at the end of Today's list: shows or tucks away its rows. */
@Composable
private fun HiddenRow(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = Bbh.Muted, style = BbhType.BodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The day's name, how far along it is, and the all-quests and hide-finished buttons. Adding is the + at the bottom right. */
@Composable
private fun DayHeader(
    date: LocalDate,
    done: Int,
    due: Int,
    parked: Int,
    xp: Long,
    /** The share of the day done (null when nothing was judged): what [xp] is worked out from. */
    share: Double?,
    /** XP lost to missed days the night after this day. Shown apart: the day didn't earn it. */
    lost: Long,
    hideCompleted: Boolean,
    onToggleHide: () -> Unit,
    onAllQuests: (() -> Unit)? = null,
    /** Opens "How today scores" (the numbers line under the title is the way in). */
    onWhy: (() -> Unit)? = null,
) {
    Column(Modifier.padding(top = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).then(
                    if (onWhy != null) Modifier.clip(RoundedCornerShape(Radius.sm)).clickable(onClickLabel = "How today scores", onClick = onWhy)
                    else Modifier,
                ),
            ) {
                Text(dayTitle(date), style = BbhType.ScreenTitle, fontSize = 21.sp, color = Bbh.Text)
                Text("$done of $due quests · " + (if (parked > 0) "$parked skipped/snoozed · " else "") + (share?.let { "${Math.round(it * 100)}% done · " } ?: "") + "$xp XP" + if (onWhy != null) " ⓘ" else "",
                    style = BbhType.Caption, color = Bbh.Muted)
                if (lost > 0) {
                    Text("−$lost XP lost to missed days that night", style = BbhType.Caption, color = Bbh.Danger,
                        fontWeight = FontWeight.SemiBold)
                }
            }
            if (onAllQuests != null) {
                IconButton(onClick = onAllQuests) {
                    Icon(Icons.AutoMirrored.Filled.List, "All quests", tint = Bbh.Muted)
                }
            }
            IconButton(onClick = onToggleHide) {
                Icon(
                    if (hideCompleted) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    if (hideCompleted) "Show done quests" else "Hide done quests",
                    tint = if (hideCompleted) Bbh.Hazmat else Bbh.Muted,
                )
            }
        }
        // The bar is the share the XP comes from, so it and the % always agree.
        if (due > 0) MeterBar((share ?: (done.toDouble() / due)).toFloat(), color = Bbh.Success, height = 4.dp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerBar(game: GameState, onWhy: () -> Unit) {
    val ledger = game.ledger
    val heat = ledger.heatLevel
    BbhCard(Modifier.fillMaxWidth(), contentPadding = Space.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(60.dp).clip(CircleShape).background(Bbh.Surface3)
                    .border(1.5.dp, Bbh.Primary.copy(alpha = .6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Avatar(ledger.rank, size = 56.dp) }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LV ${ledger.level.level}", style = BbhType.Label, color = Bbh.Primary)
                    Spacer(Modifier.width(Space.sm))
                    Text(ledger.rank.title, style = BbhType.Title, color = Bbh.Text, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                MeterBar(ledger.level.fraction)
                Text("${ledger.level.xpIntoLevel} / ${ledger.level.xpForLevel} XP to level ${ledger.level.level + 1}",
                    style = BbhType.Caption, color = Bbh.Muted)
            }
        }
        // Wraps: with shields there can be five chips, more than a narrow phone fits in a row.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs + Space.xxs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Chip("Heat ${ledger.heat} · ${heat.label}", heatColor(heat))
            if (ledger.pendingHeat > 0) Chip("+${ledger.pendingHeat} heat tonight", Bbh.Hazmat)
            // A day below the safe line loses XP tonight (unless a shield takes it).
            if (ledger.tonightLoss > 0) Chip("−${ledger.tonightLoss} XP tonight", Bbh.Danger)
            ledger.purity?.let { Chip("Purity %.1f%%".format(it), Bbh.Crystal) }
            if (ledger.cleanStreak > 0) Chip("🔥 ${ledger.cleanStreak} clean", Bbh.Rust)
            ledger.rules.shieldChip(ledger.shields, ledger.shieldProgress)?.let { Chip(it, Bbh.Crystal) }
            // The why lives in one sheet with the numbers, not a paragraph in a popup.
            Box(
                Modifier.align(Alignment.CenterVertically).size(Space.touch - Space.sm).clip(CircleShape)
                    .clickable(onClickLabel = "How today scores", onClick = onWhy),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Info, "How today scores", tint = Bbh.Muted, modifier = Modifier.size(16.dp)) }
        }
    }
}

fun heatColor(heat: HeatLevel): Color = when (heat) {
    HeatLevel.COLD -> Bbh.Crystal
    HeatLevel.WARM -> Bbh.Hazmat
    HeatLevel.HOT -> Bbh.Rust
    HeatLevel.WANTED -> Bbh.Heat
}

internal fun ago(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}


/**
 * "[SYSTEM] PERFECT DAY": everything due today, done. A short, loud card of its own, separate
 * from the XP popup; it pops in and goes away on a tap or after a few seconds.
 */
@Composable
private fun PerfectDayCard(event: SystemEvent.PerfectDay, onDismiss: () -> Unit) {
    val scale = remember(event) { androidx.compose.animation.core.Animatable(0.6f) }
    LaunchedEffect(event) {
        scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 380f))
        kotlinx.coroutines.delay(3_500)
        onDismiss()
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                .clip(RoundedCornerShape(Radius.lg))
                .background(Bbh.Surface1)
                .border(2.dp, Bbh.Cash, RoundedCornerShape(Radius.lg))
                .clickable(onClick = onDismiss)
                .padding(horizontal = Space.lg, vertical = Space.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Text("[SYSTEM] PERFECT DAY", style = BbhType.Label, fontSize = 14.sp, color = Bbh.Cash)
            Text("💎", fontSize = 44.sp)
            Text("Everything done.", style = BbhType.Title, fontSize = 20.sp, color = Bbh.Text)
            Text("+${event.bonus} XP perfect-day bonus", color = Bbh.Hazmat, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("99.1% pure.", style = BbhType.Caption, color = Bbh.Muted)
        }
    }
}

/**
 * One number box for today's calorie limit (Cronometer's number after the morning weigh-in).
 * Empty clears it. [onSet] returns false when the number isn't accepted.
 */
@Composable
private fun DayLimitDialog(current: Int?, onSet: (String) -> Boolean, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.toString().orEmpty()) }
    var bad by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { bad = !onSet(text) }) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Today's calorie limit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(
                    text, { text = it.filter(Char::isDigit).take(4); bad = false },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true, suffix = { Text("kcal") }, isError = bad,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { bad = !onSet(text) }),
                )
                Text(
                    if (bad) "Type a number from %,d to %,d.".format(Targets.TYPED_MIN, Targets.TYPED_MAX)
                    else "For today only. Tomorrow goes back to your usual limit. Leave it empty to clear.",
                    style = BbhType.BodySmall, color = if (bad) Bbh.Danger else Bbh.Muted,
                )
            }
        },
        containerColor = Bbh.Surface1,
    )
}

/**
 * "No scale? Type your weight": the weigh-in quest's only hand check. The weight is kept for the
 * day apart from Health Connect (core TypedWeight); a scale weigh-in that day wins.
 */
@Composable
private fun WeightDialog(current: Double?, onSet: (String) -> Boolean, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.let { "%.1f".format(it) }.orEmpty()) }
    var bad by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { bad = !onSet(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("No scale? Type your weight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(
                    text, { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6); bad = false },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true, suffix = { Text("lb") }, isError = bad,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { bad = !onSet(text) }),
                )
                Text(
                    if (bad) "Type a weight from %.0f to %.0f lb.".format(TypedWeight.MIN_LB, TypedWeight.MAX_LB)
                    else "Checks off the weigh-in and saves the weight for this day. A sync won't undo it. " +
                        "Leave it empty to clear.",
                    style = BbhType.BodySmall, color = if (bad) Bbh.Danger else Bbh.Muted,
                )
            }
        },
        containerColor = Bbh.Surface1,
    )
}

/** "Sort: Usual time ▾" above the list; tap for the choices. Dragging a quest picks My order. */
@Composable
private fun SortPicker(current: TodaySort, onPick: (TodaySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text("Sort: ${current.label} ▾", style = BbhType.Caption, color = Bbh.Primary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            TodaySort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text((if (option == current) "✓ " else "") + option.label) },
                    onClick = {
                        open = false
                        onPick(option)
                    },
                )
            }
        }
    }
}
