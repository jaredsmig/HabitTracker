package com.breakingbadhabits.app.ui.edit

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import com.breakingbadhabits.app.util.Links
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.breakingbadhabits.app.util.AppUsage
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.breakingbadhabits.core.Habit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.height
import com.breakingbadhabits.app.ui.components.HintLine
import com.breakingbadhabits.app.ui.components.IconPickerSheet
import com.breakingbadhabits.app.ui.components.IconTile
import com.breakingbadhabits.app.ui.components.LabelWithInfo
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.Stepper
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.today.DueDateDialog
import com.breakingbadhabits.app.ui.today.dueDateText
import java.time.LocalDate
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.ExerciseKind
import com.breakingbadhabits.core.Supplements
import com.breakingbadhabits.core.Schedule
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditHabitScreen(onDone: () -> Unit, vm: EditHabitViewModel = hiltViewModel()) {
    val f by vm.form.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var pickApp by remember { mutableStateOf(false) }
    var pickingDue by remember { mutableStateOf(false) }
    var pickIcon by remember { mutableStateOf(false) }
    val yourIcons by vm.yourIcons.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (!f.loaded) return

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(
            if (f.id == 0L) "New quest" else "Edit quest",
            onBack = onDone,
            subtitle = if (f.id == 0L) "[SYSTEM] a new daily quest" else null,
        )
        Column(
            Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {

            SystemPanel(title = "QUEST") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(f.emoji, selected = true, size = 56.dp) { pickIcon = true }
                    OutlinedTextField(f.name, { v -> vm.edit { it.copy(name = v) } }, label = { Text("Name") },
                        modifier = Modifier.weight(1f), singleLine = true)
                }
                LinkPicker(f, vm, onPickInstalledApp = { pickApp = true })
                if (f.linkKind == LinkKind.APP && f.appLink.isNotBlank()) AppGateSwitch(f, vm)
            }

            SystemPanel(title = "SCHEDULE") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScheduleKind.entries.forEach { k ->
                        FilterChip(selected = f.scheduleKind == k, onClick = { vm.edit { it.copy(scheduleKind = k) } },
                            label = { Text(k.label) })
                    }
                }
                if (f.scheduleKind == ScheduleKind.WEEKLY) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DayOfWeek.entries.forEach { d ->
                            FilterChip(selected = d in f.days,
                                onClick = { vm.edit { it.copy(days = if (d in it.days) it.days - d else it.days + d) } },
                                label = { Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault())) })
                        }
                    }
                    HintLine("If it's not done that day", "Must be done that day: like garbage night. Not done = a " +
                        "miss; Move to tomorrow is there for a holiday. Can slide: like laundry. It stays on your " +
                        "list until done, costs nothing until its next day, and Snooze hides it till tomorrow (not on the day before its next one). " +
                        "Still not done by then: one miss.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(false to "Must be done that day", true to "Can slide until next time")
                            .forEach { (slides, label) ->
                                FilterChip(selected = f.slides == slides,
                                    onClick = { vm.edit { it.copy(slides = slides) } }, label = { Text(label) })
                            }
                    }
                }
                if (f.scheduleKind == ScheduleKind.ONCE) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Due date", style = BbhType.Body, color = Bbh.Text, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickingDue = true }) { Text(f.dueOn?.let(::dueDateText) ?: "None") }
                        if (f.dueOn != null) TextButton(onClick = { vm.edit { it.copy(dueOn = null) } }) { Text("Clear") }
                    }
                    HintLine("If it's not done by then", "Not done by the end of this day counts as a missed quest, " +
                        "and one more each day after, until it's done. It shows on Today from a week before. " +
                        "No due date: it stays on your list, no pressure.")
                }
                if (f.scheduleKind == ScheduleKind.PER_WEEK) {
                    Stepper(
                        "Days per week", f.timesPerWeek,
                        onMinus = { vm.edit { it.copy(timesPerWeek = (it.timesPerWeek - 1).coerceAtLeast(1)) } },
                        onPlus = { vm.edit { it.copy(timesPerWeek = (it.timesPerWeek + 1).coerceAtMost(7)) } },
                    )
                    HintLine("Shows daily until done", "Shows up every day until the week's quota is done. " +
                        "Each session counts on the day you do it. Once the days left can't fit what's still " +
                        "owed, a session is lost that night and counts as a miss, like any other quest.")
                }
                if (f.scheduleKind == ScheduleKind.PER_MONTH) {
                    Stepper(
                        "Times per month", f.timesPerMonth,
                        onMinus = { vm.edit { it.copy(timesPerMonth = (it.timesPerMonth - 1).coerceAtLeast(1)) } },
                        onPlus = { vm.edit { it.copy(timesPerMonth = (it.timesPerMonth + 1).coerceAtMost(31)) } },
                    )
                    HintLine("Shows daily until done", "Shows up every day until the month's quota is done. " +
                        "Only a month that ends short counts as missed.")
                }
                Stepper(
                    "Times per day", f.target,
                    onMinus = { vm.edit { it.copy(target = (it.target - 1).coerceAtLeast(1)) } },
                    onPlus = { vm.edit { it.copy(target = (it.target + 1).coerceAtMost(20)) } },
                )
                val others by vm.otherQuests.collectAsStateWithLifecycle()
                val coverable = f.scheduleKind == ScheduleKind.DAILY || f.scheduleKind == ScheduleKind.WEEKLY
                if (coverable && others.isNotEmpty()) {
                    QuestLinkRow(
                        label = "Not needed on days you finish",
                        info = "Pick a quest (or a few). On a day any of them is done, this one isn't needed: " +
                            "no XP, no heat, and the streak keeps going. Other days it's due as usual.\n\n" +
                            "Example: push-ups not needed on days you finish Workout. For a Health Connect " +
                            "workout to count, give that quest its auto-complete (and Also check off by hand).",
                        choices = others,
                        selected = f.coveredBy,
                        onChange = { ids -> vm.edit { it.copy(coveredBy = ids) } },
                    )
                }
                val coverTargets = others.filter { it.schedule is Schedule.Daily || it.schedule is Schedule.Weekly }
                if (coverTargets.isNotEmpty()) {
                    QuestLinkRow(
                        label = "Also covers",
                        info = "The other way round: on a day this quest is done, the quests you pick here aren't " +
                            "needed. Same as setting \"Not needed on days you finish\" on each of them.",
                        choices = coverTargets,
                        selected = f.covers,
                        onChange = { ids -> vm.edit { it.copy(covers = ids) } },
                    )
                }
            }

            SystemPanel(title = "AUTO-COMPLETE") {
                val liftOn by vm.liftOn.collectAsStateWithLifecycle()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // If Lift is off (Settings → Look): not offered, but a quest that already
                    // uses it still shows its choice, so it can be kept or changed.
                    AutoKind.entries.filter { it != AutoKind.LIFT || liftOn == true || f.autoKind == it }.forEach { k ->
                        FilterChip(selected = f.autoKind == k,
                            onClick = { if (k == AutoKind.SUPPLEMENT) vm.chooseSupplement() else vm.edit { it.copy(autoKind = k) } },
                            label = { Text(k.label) })
                    }
                }
                // A vitamin-sounding quest with no auto rule yet: one tap makes it complete itself.
                if (f.autoKind == AutoKind.NONE && Supplements.soundsLikeSupplement(f.name)) {
                    OutlinedButton(onClick = { vm.chooseSupplement() }) { Text("Complete it when logged in Cronometer") }
                }
                if (f.autoKind == AutoKind.SUPPLEMENT) SupplementFields(f, vm)
                if (f.autoKind == AutoKind.STEPS || f.autoKind == AutoKind.CALORIES) {
                    OutlinedTextField(
                        f.autoNumber, { v -> vm.edit { it.copy(autoNumber = v.filter(Char::isDigit).take(6)) } },
                        label = {
                            Text(when (f.autoKind) {
                                AutoKind.STEPS -> "Steps"
                                else -> "Max kcal"
                            })
                        },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                if (f.autoKind == AutoKind.EXERCISE) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ExerciseKind.entries.forEach { e ->
                            FilterChip(selected = e in f.exercises,
                                onClick = { vm.edit { it.copy(exercises = if (e in it.exercises) it.exercises - e else it.exercises + e) } },
                                label = { Text(e.label) })
                        }
                    }
                }
                if (f.autoKind == AutoKind.YNAB_CLEAN) {
                    HintLine("Needs YNAB connected in Settings", "Completes each day YNAB has nothing left to " +
                        "categorize or approve and no category is overspent. Connect YNAB in Settings first.")
                }
                if (f.autoKind == AutoKind.YNAB_RECONCILED) {
                    HintLine("Pick the accounts", "Completes once the accounts below have all been reconciled " +
                        "since the period began: since Monday for once a week, since the 1st for once a month. " +
                        "Pick one account, a group, or all. Want them separate? Make one reconcile quest per " +
                        "account or group.")
                    val accounts by vm.ynabAccounts.collectAsStateWithLifecycle()
                    val connected by vm.ynabConnected.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { vm.loadYnabAccounts() }
                    when {
                        !connected -> Text("Connect YNAB in Settings to pick accounts.", color = Bbh.Hazmat, fontSize = 13.sp)
                        accounts.isEmpty() -> Text("Loading accounts from YNAB…", color = Bbh.TextDim, fontSize = 13.sp)
                        else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = f.reconAccounts.isEmpty(),
                                onClick = { vm.edit { it.copy(reconAccounts = emptySet()) } },
                                label = { Text("All accounts") },
                            )
                            accounts.forEach { a ->
                                FilterChip(
                                    selected = a.id in f.reconAccounts,
                                    onClick = {
                                        vm.edit {
                                            it.copy(reconAccounts = if (a.id in it.reconAccounts) it.reconAccounts - a.id else it.reconAccounts + a.id)
                                        }
                                    },
                                    label = { Text(a.name) },
                                )
                            }
                        }
                    }
                    // An account picked earlier that YNAB no longer lists (closed) is simply ignored.
                    if (f.reconAccounts.isNotEmpty() && accounts.isNotEmpty() && f.reconAccounts.none { id -> accounts.any { it.id == id } }) {
                        Text("None of the chosen accounts are open any more; pick again.", color = Bbh.Hazmat, fontSize = 13.sp)
                    }
                }
                if (f.autoKind == AutoKind.LIFT) {
                    if (liftOn == false) {
                        HintLine("Lift is off, so this won't complete itself", "Lift is hidden in Settings → Look. " +
                            "Logging workouts in another app that shares with Health Connect? Pick \"Workout of " +
                            "type…\" above, then Strength training.")
                    }
                    HintLine("Pick a routine, or any workout", "Completes when you finish a workout in the Lift " +
                        "tab with at least one set checked off. Pick a routine to count only workouts started from it.")
                    val routines by vm.liftRoutines.collectAsStateWithLifecycle()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = f.liftRoutine == null,
                            onClick = { vm.edit { it.copy(liftRoutine = null) } },
                            label = { Text("Any workout") },
                        )
                        routines.forEach { (id, name) ->
                            FilterChip(
                                selected = f.liftRoutine == id,
                                onClick = { vm.edit { it.copy(liftRoutine = id) } },
                                label = { Text(name) },
                            )
                        }
                    }
                    if (f.liftRoutine != null && routines.isNotEmpty() && routines.none { it.first == f.liftRoutine }) {
                        Text("That routine was deleted; pick again.", color = Bbh.Hazmat, fontSize = 13.sp)
                    }
                }
                if (f.autoKind != AutoKind.NONE && f.autoKind != AutoKind.DIARY) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LabelWithInfo(
                            "Also check off by hand",
                            "On: completes from the data, or when you tap it. For days the data won't show it.\n\n" +
                                "Off: only the data completes it; tapping explains what it's waiting for.",
                            Modifier.weight(1f),
                        )
                        Switch(checked = f.handToo, onCheckedChange = { on -> vm.edit { it.copy(handToo = on) } })
                    }
                }
                if (f.autoKind == AutoKind.DIARY) {
                    HintLine("Once a day, not per meal", "Check it once your whole day is in Cronometer. It isn't per meal.")
                }
            }

            Button(
                onClick = { vm.save(onDone) }, enabled = f.valid,
                modifier = Modifier.fillMaxWidth().height(Space.touch + Space.xs),
            ) { Text(if (f.id == 0L) "Add quest" else "Save") }
            if (f.id != 0L) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Remove quest", color = Bbh.Heat)
                }
            }
        }
    }

    if (pickIcon) {
        IconPickerSheet(current = f.emoji, name = f.name, yours = yourIcons,
            onPick = { icon -> vm.edit { it.copy(emoji = icon) }; pickIcon = false }, onDismiss = { pickIcon = false })
    }
    if (pickingDue) {
        val today = remember { GameClock.today() }
        DueDateDialog(initial = f.dueOn ?: today.plusDays(2), today = today,
            onPick = { d -> vm.edit { it.copy(dueOn = d) }; pickingDue = false }, onDismiss = { pickingDue = false })
    }
    if (pickApp) {
        val apps = remember { Links.launchableApps(context) }
        AlertDialog(
            onDismissRequest = { pickApp = false },
            title = { Text("Open which app?") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(apps, key = { it.first }) { (pkg, label) ->
                        Text(
                            label,
                            Modifier.fillMaxWidth().clickable {
                                vm.edit { it.copy(linkKind = LinkKind.APP, appLink = Links.appLink(pkg)) }
                                pickApp = false
                            }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickApp = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove \"${f.name}\"?") },
            text = { Text("It stops showing up. XP it already earned stays earned.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onDone) }) { Text("Remove", color = Bbh.Heat) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}

/**
 * The vitamin quest's one field: what the entry's name must contain. Names Health Connect sent
 * recently are offered as one-tap fills, and a line says whether today's entries match.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupplementFields(f: EditForm, vm: EditHabitViewModel) {
    val today by vm.todayEntries.collectAsStateWithLifecycle()
    val names by vm.recentNames.collectAsStateWithLifecycle()
    HintLine("Completes when Cronometer sends it", "Log the vitamin in Cronometer as usual. When Health Connect " +
        "has an entry for the day whose name contains this text (any letter case), the quest completes itself. " +
        "Settings → Sync & connections shows today's entries as they arrive.")
    OutlinedTextField(
        f.suppName, { v -> vm.edit { it.copy(suppName = v.take(80)) } },
        label = { Text("Name contains") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    if (names.isNotEmpty()) {
        Text("Recent entries from Health Connect:", color = Bbh.TextDim, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            names.forEach { n ->
                FilterChip(selected = f.suppName.trim().equals(n, ignoreCase = true),
                    onClick = { vm.edit { it.copy(suppName = n) } }, label = { Text(n) })
            }
        }
    }
    val name = f.suppName.trim()
    if (name.isNotEmpty()) {
        val at = AutoRule.SupplementLogged(name).firstMatch(today)
        Text(
            at?.let { "Today: matched at " + Supplements.clock(it) } ?: "Today: no match",
            color = if (at != null) Bbh.Text else Bbh.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * "Only after opening the app": no hand check until the linked app was opened that day (under a
 * minute checks off with a warning). Turning it on needs Android's Usage access; without it the
 * switch sends you there first.
 */
@Composable
private fun AppGateSwitch(f: EditForm, vm: EditHabitViewModel) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(AppUsage.hasAccess(context)) }
    // Back from Android's settings: look again.
    LifecycleResumeEffect(Unit) {
        access = AppUsage.hasAccess(context)
        onPauseOrDispose { }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LabelWithInfo(
            "Only after opening the app",
            "You still check it off yourself; it never completes on its own. It can't be checked until " +
                "the app has been opened that day. Under a minute in it still checks off, with a heads-up.\n\n" +
                "Needs Usage access (Android settings). If that is ever turned off, the quest checks off " +
                "as usual: missing data never blocks you.",
            Modifier.weight(1f),
        )
        Switch(
            checked = f.appGate && access,
            onCheckedChange = { on ->
                if (on && !access) AppUsage.openSettings(context)
                else vm.edit { it.copy(appGate = on) }
            },
        )
    }
    if (f.appGate && !access) {
        HintLine("Needs Usage access", "Turn on Usage access for Breaking Bad Habits in Android settings, " +
            "then come back. Until then this quest checks off as usual.")
    }
}

/**
 * One quiet line for linking quests ("Not needed on days you finish", "Also covers"): the label
 * and what's picked. Tapping opens a checklist, so the edit page doesn't list every quest.
 */
@Composable
private fun QuestLinkRow(
    label: String,
    info: String,
    choices: List<Habit>,
    selected: Set<Long>,
    onChange: (Set<Long>) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val picked = choices.filter { it.id in selected }
    val summary = when (picked.size) {
        0 -> "None"
        1, 2 -> picked.joinToString(", ") { it.name }
        else -> "${picked.size} quests"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LabelWithInfo(label, info, Modifier.weight(1f))
        TextButton(onClick = { open = true }) { Text("$summary ›", maxLines = 1) }
    }
    if (open) {
        var draft by remember { mutableStateOf(selected) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(choices, key = { it.id }) { q ->
                        val on = q.id in draft
                        Row(
                            Modifier.fillMaxWidth().clickable { draft = if (on) draft - q.id else draft + q.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = { draft = if (on) draft - q.id else draft + q.id })
                            Text("${q.emoji} ${q.name}", maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onChange(draft); open = false }) { Text("Done") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}
