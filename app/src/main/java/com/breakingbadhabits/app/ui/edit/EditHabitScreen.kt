package com.breakingbadhabits.app.ui.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import com.breakingbadhabits.app.util.Links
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
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.Stepper
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.core.ExerciseKind
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditHabitScreen(onDone: () -> Unit, vm: EditHabitViewModel = hiltViewModel()) {
    val f by vm.form.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var pickApp by remember { mutableStateOf(false) }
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(f.emoji, { v -> vm.edit { it.copy(emoji = v.take(4)) } }, label = { Text("Icon") },
                        modifier = Modifier.width(84.dp), singleLine = true)
                    OutlinedTextField(f.name, { v -> vm.edit { it.copy(name = v) } }, label = { Text("Name") },
                        modifier = Modifier.weight(1f), singleLine = true)
                }
                val isApp = f.link.startsWith("app:")
                if (isApp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Opens app: ${Links.describe(context, f.link)}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { vm.edit { it.copy(link = "") } }) { Text("Remove") }
                    }
                } else {
                    OutlinedTextField(f.link, { v -> vm.edit { it.copy(link = v) } },
                        label = { Text("Website (optional)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                }
                OutlinedButton(onClick = { pickApp = true }) { Text(if (isApp) "Pick a different app…" else "Open an app instead…") }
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
                    Text("Missed a day? Allow making it up later (half XP):", color = Bbh.TextDim, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "No grace", 1 to "+1 day", 2 to "+2 days").forEach { (g, label) ->
                            FilterChip(selected = f.graceDays == g, onClick = { vm.edit { it.copy(graceDays = g) } },
                                label = { Text(label) })
                        }
                    }
                }
                if (f.scheduleKind == ScheduleKind.PER_WEEK) {
                    Stepper(
                        "Days per week", f.timesPerWeek,
                        onMinus = { vm.edit { it.copy(timesPerWeek = (it.timesPerWeek - 1).coerceAtLeast(1)) } },
                        onPlus = { vm.edit { it.copy(timesPerWeek = (it.timesPerWeek + 1).coerceAtMost(7)) } },
                    )
                    Text("Shows up every day until the week's quota is done. Only a week that ends short counts as missed.",
                        color = Bbh.TextDim, fontSize = 13.sp)
                }
                if (f.scheduleKind == ScheduleKind.PER_MONTH) {
                    Stepper(
                        "Times per month", f.timesPerMonth,
                        onMinus = { vm.edit { it.copy(timesPerMonth = (it.timesPerMonth - 1).coerceAtLeast(1)) } },
                        onPlus = { vm.edit { it.copy(timesPerMonth = (it.timesPerMonth + 1).coerceAtMost(31)) } },
                    )
                    Text("Shows up every day until the month's quota is done. Only a month that ends short counts as missed.",
                        color = Bbh.TextDim, fontSize = 13.sp)
                }
                Stepper(
                    "Times per day", f.target,
                    onMinus = { vm.edit { it.copy(target = (it.target - 1).coerceAtLeast(1)) } },
                    onPlus = { vm.edit { it.copy(target = (it.target + 1).coerceAtMost(20)) } },
                )
            }

            SystemPanel(title = "AUTO-COMPLETE") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AutoKind.entries.forEach { k ->
                        FilterChip(selected = f.autoKind == k, onClick = { vm.edit { it.copy(autoKind = k) } },
                            label = { Text(k.label) })
                    }
                }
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
                    Text("Completes each day YNAB has nothing left to categorize or approve and no category is " +
                        "overspent. Connect YNAB in Settings first.", color = Bbh.TextDim, fontSize = 13.sp)
                }
                if (f.autoKind == AutoKind.YNAB_RECONCILED) {
                    Text("Completes once the accounts below have all been reconciled since the period began: since " +
                        "Monday for once a week, since the 1st for once a month. Pick one account, a group, or all. " +
                        "Want them separate? Make one reconcile quest per account or group.",
                        color = Bbh.TextDim, fontSize = 13.sp)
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
                    Text("Completes when you finish a workout in the Lift tab with at least one set checked off. " +
                        "Pick a routine to count only workouts started from it.", color = Bbh.TextDim, fontSize = 13.sp)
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
                        Column(Modifier.weight(1f)) {
                            Text("Let me also check it off by hand")
                            Text(
                                if (f.handToo) "Completes from the data, or when you tap it. For days the data won't show it."
                                else "Only the data completes it; tapping explains what it's waiting for.",
                                color = Bbh.TextDim, fontSize = 13.sp,
                            )
                        }
                        Switch(checked = f.handToo, onCheckedChange = { on -> vm.edit { it.copy(handToo = on) } })
                    }
                }
                if (f.autoKind == AutoKind.DIARY) {
                    Text("Check it off yourself once the whole day is in Cronometer. It can be checked once " +
                        "Cronometer has sent some food with calories. A calorie limit only counts on a day it's checked. " +
                        "(Cronometer doesn't send meal names to Health Connect, so the app doesn't guess meals.)",
                        color = Bbh.TextDim, fontSize = 13.sp)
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
                                vm.edit { it.copy(link = Links.appLink(pkg)) }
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
