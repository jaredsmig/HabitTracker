package com.breakingbadhabits.app.ui.settings.sections

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.breakingbadhabits.app.data.health.BackgroundAccess
import com.breakingbadhabits.app.data.health.HealthStatus
import com.breakingbadhabits.app.data.health.SyncReport
import com.breakingbadhabits.app.ui.components.syncAgo
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.MealSlot
import com.breakingbadhabits.core.Meals
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.settings.agoText
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.Schedule
import java.time.LocalDate

/**
 * Sync & connections: the one place for everything about syncing. A Sync now button with each
 * step as it happens, Health Connect (status, permissions, background access, what each kind of
 * data brought), today's food exactly as Cronometer sent it and how it was counted into meals,
 * YNAB with every item behind its counts, and background sync.
 */
@Composable
fun SyncSection(vm: SettingsViewModel) {
    val sync by vm.sync.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshHealth() }

    SystemPanel(Modifier.fillMaxWidth(), title = "SYNC") {
        SourceLine("Health Connect", sync.healthAt, sync.healthError)
        if (sync.ynabConnected) SourceLine("YNAB", sync.ynabAt, sync.ynabError)
        sync.phase?.let { Text("⟳ $it", color = Bbh.Primary, style = BbhType.BodySmall, fontWeight = FontWeight.Bold) }
        Button(onClick = vm::syncNow, enabled = !sync.busy) { Text(if (sync.busy) "Syncing…" else "Sync now") }
    }

    HealthPanel(vm, sync.report)
    FoodPanel(vm)
    YnabPanel(vm)

    SystemPanel(Modifier.fillMaxWidth(), title = "BACKGROUND SYNC") {
        if (AppChannel.isLab) {
            Text("BBH Lab saves nothing, so it doesn't sync in the background. The real app does, every hour.",
                style = BbhType.BodySmall)
        } else {
            Text("About once an hour, even with the app closed, the app reads Health Connect and YNAB so " +
                "automatic quests and targets fill in by themselves. It waits while the battery is low.",
                style = BbhType.BodySmall)
        }
    }
}

@Composable
private fun SourceLine(name: String, at: Long?, error: String?) {
    Column {
        Text("$name · " + (at?.let { "synced " + syncAgo(it) } ?: "not synced yet"), style = BbhType.Body,
            fontWeight = FontWeight.SemiBold)
        error?.let { Text(it, color = Bbh.Hazmat, style = BbhType.Caption) }
    }
}

/** Health Connect: connected or not, permissions, background access, and what the last sync found. */
@Composable
private fun HealthPanel(vm: SettingsViewModel, report: SyncReport?) {
    val status by vm.healthStatus.collectAsStateWithLifecycle()
    val background by vm.healthBackground.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(vm.healthPermissionContract) { vm.refreshHealth(); vm.syncNow() }
    val backgroundLauncher = rememberLauncherForActivityResult(vm.healthPermissionContract) { vm.refreshHealth() }

    SystemPanel(Modifier.fillMaxWidth(), title = "HEALTH CONNECT") {
        when (status) {
            HealthStatus.CONNECTED -> {
                Text("Connected. Steps, food (Cronometer), weight and workouts sync each time you open the app.",
                    style = BbhType.BodySmall)
                OutlinedButton(onClick = {
                    // (A new data type added by an update shows as not allowed until you grant it.)
                    // All granted → the HC dialog has nothing to ask and returns at once, which
                    // looked like a dead button. Open Health Connect itself instead.
                    if (report?.granted?.values?.all { it } == true) vm.openHealthConnect(context)
                    else launcher.launch(vm.healthPermissions)
                }) { Text("Permissions") }
            }
            HealthStatus.NEEDS_PERMISSION -> {
                Text("Let the app read steps, nutrition, weight and workouts. It never writes anything back.",
                    style = BbhType.BodySmall)
                Button(onClick = { launcher.launch(vm.healthPermissions) }) { Text("Connect Health Connect") }
            }
            HealthStatus.NEEDS_UPDATE -> Text("Health Connect needs an update from the Play Store first.", style = BbhType.BodySmall)
            HealthStatus.UNAVAILABLE -> Text("Health Connect isn't available on this phone.", style = BbhType.BodySmall)
        }
        if (status == HealthStatus.CONNECTED) {
            when (background) {
                BackgroundAccess.GRANTED ->
                    Text("✓ Background sync is on: quests and targets update about hourly with the app closed.",
                        style = BbhType.Caption, color = Bbh.Success)
                BackgroundAccess.NOT_GRANTED -> {
                    Text("Background sync is off. Allow it and quests can complete themselves without " +
                        "opening the app.", color = Bbh.Hazmat, style = BbhType.Caption)
                    OutlinedButton(onClick = { backgroundLauncher.launch(vm.backgroundPermission) }) {
                        Text("Allow background sync")
                    }
                }
                BackgroundAccess.UNSUPPORTED ->
                    Text("This phone's Health Connect can't be read in the background, so syncing happens " +
                        "when you open the app.", color = Bbh.Muted, style = BbhType.Caption)
            }
        }
        report?.let { r ->
            val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(r.at))
            Text("Last sync $time · looked at ${r.days} days", style = BbhType.Caption, color = Bbh.Muted)
            r.error?.let { Text("Sync failed: $it", color = Bbh.Heat, style = BbhType.Caption) }
            listOf("Steps", "Food", "Weight", "Workouts", "Activity burn").filter { it in r.granted }.forEach { type ->
                val allowed = r.granted[type] == true
                val days = r.found[type]
                Text(
                    when {
                        !allowed -> "✗ $type: not allowed. Tap Permissions."
                        days == null -> "· $type: allowed"
                        days == 0 -> "○ $type: allowed, but Health Connect has none. Is the source app sharing to it?"
                        else -> "✓ $type: found on $days of the last ${r.days} days"
                    },
                    style = BbhType.Caption,
                    color = when {
                        !allowed -> Bbh.Heat
                        days == 0 -> Bbh.Hazmat
                        else -> Bbh.Text
                    },
                )
            }
        }
        Text("In Cronometer: Settings → Health Connect → turn on nutrition export.", color = Bbh.Muted,
            style = BbhType.Caption)
    }
}

/** Today's food records exactly as they arrived, and the meal each was counted under. */
@Composable
private fun FoodPanel(vm: SettingsViewModel) {
    val food by vm.todayFood.collectAsStateWithLifecycle()
    SystemPanel(Modifier.fillMaxWidth(), title = "TODAY'S FOOD FROM CRONOMETER") {
        if (food.isEmpty()) {
            Text("Nothing from Health Connect yet today. Log something in Cronometer, open Cronometer once so it " +
                "exports, then tap Sync now.", color = Bbh.Muted, style = BbhType.BodySmall)
        } else {
            val meals = food.map { it.countedAs }.filter { it.isNotBlank() }.distinct().size
            Text("${food.size} record${if (food.size == 1) "" else "s"} → counted as $meals " +
                "meal${if (meals == 1) "" else "s"}", style = BbhType.Body, fontWeight = FontWeight.Bold)
            val fmt = DateTimeFormatter.ofPattern("h:mm a")
            food.take(60).forEach { e ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm)).background(Bbh.Surface2)
                        .padding(horizontal = Space.sm, vertical = Space.xs),
                ) {
                    Text(
                        listOfNotNull(e.time.format(fmt), e.name?.takeIf { it.isNotBlank() } ?: "(no name)",
                            e.kcal?.let { "%,.0f kcal".format(it) }).joinToString(" · "),
                        style = BbhType.BodySmall,
                    )
                    Text("Label: ${e.mealType} · counted as ${e.countedAs.ifBlank { "—" }} · " +
                        (e.slot?.let { "fills ${it.label}" } ?: "fills no meal slot") + " · from ${e.source}",
                        style = BbhType.Caption, color = Bbh.Muted)
                }
            }
            val slots = food.mapNotNull { it.slot }.toSet()
            Text(
                MealSlot.entries.joinToString(" · ") { if (it in slots) "${it.label} ✓" else "${it.label} missing" },
                style = BbhType.BodySmall, fontWeight = FontWeight.SemiBold,
                color = if (slots.size == MealSlot.entries.size) Bbh.Success else Bbh.Hazmat,
            )
            Text("Records with no meal label are grouped by time: anything within " +
                "${Meals.GAP_MINUTES} minutes of the one before is the same meal, and joins a labelled meal " +
                "that close. A Breakfast, Lunch or Dinner label fills that meal; a Snack fills none; unlabelled " +
                "food fills breakfast before 11, lunch until 4, dinner after.", style = BbhType.Caption, color = Bbh.Muted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YnabPanel(vm: SettingsViewModel) {
    val ynab by vm.ynab.collectAsStateWithLifecycle()
    val ynabQuests by vm.ynabQuests.collectAsStateWithLifecycle()

    SystemPanel(Modifier.fillMaxWidth(), title = "YNAB") {
        if (!ynab.connected) {
            Text("Lets a quest complete itself when YNAB has nothing left to categorize, or when your accounts " +
                "are reconciled. The app only reads from YNAB; it never changes your budget.", fontSize = 13.sp)
            Text("In YNAB: Account Settings → Developer Settings → New Token. Paste it here. It gives full access " +
                "to your budget, so it is stored encrypted on this phone only and never leaves it.",
                color = Bbh.TextDim, fontSize = 12.sp)
            var token by remember { mutableStateOf("") }
            OutlinedTextField(
                value = token, onValueChange = { token = it.trim() }, singleLine = true,
                label = { Text("Personal access token") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { vm.connectYnab(token); token = "" }, enabled = token.length >= 20 && !ynab.busy) {
                Text(if (ynab.busy) "Checking…" else "Connect")
            }
        } else {
            Text("Connected" + if (ynab.planName.isNotBlank()) " · ${ynab.planName}" else "", fontWeight = FontWeight.Bold)
            if (ynab.plans.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ynab.plans.forEach { plan ->
                        FilterChip(selected = plan.name == ynab.planName, onClick = { vm.chooseYnabPlan(plan) },
                            label = { Text(plan.name) })
                    }
                }
            }
            Text(
                "Checked " + (ynab.checkedAt?.let { agoText(it) } ?: "not yet") +
                    ". It checks by itself when the app opens (at most every 10 minutes).",
                color = Bbh.TextDim, fontSize = 12.sp,
            )
            ynab.lastCheck?.let { check ->
                Text("WHAT IT SEES", color = Bbh.Crystal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                YnabLine(check.uncategorized == 0, "Uncategorized transactions: ${check.uncategorized}")
                ynab.uncategorizedItems.take(10).forEach { YnabItem(it) }
                YnabLine(check.unapproved == 0, "Unapproved transactions: ${check.unapproved}")
                ynab.unapprovedItems.take(10).forEach { YnabItem(it) }
                YnabLine(check.overspent == 0, "Overspent categories this month: ${check.overspent}")
                ynab.overspentItems.forEach { YnabItem(it) }
                check.accounts.forEach { a ->
                    YnabLine(
                        a.lastReconciled != null,
                        "\"${a.name}\" reconciled " + (a.lastReconciled?.let { d ->
                            val days = java.time.temporal.ChronoUnit.DAYS.between(d, LocalDate.now())
                            if (days == 0L) "today" else "$days day${if (days == 1L) "" else "s"} ago"
                        } ?: "never"),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::checkYnab, enabled = !ynab.busy) { Text(if (ynab.busy) "Checking…" else "Check now") }
                OutlinedButton(onClick = vm::disconnectYnab) { Text("Disconnect") }
            }

            Text("QUESTS", color = Bbh.Crystal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("These complete themselves from what YNAB says; they can't be checked by hand.",
                color = Bbh.TextDim, fontSize = 12.sp)
            val clean = ynabQuests.filter { it.autoRule == AutoRule.BudgetClean }
            val recon = ynabQuests.filter { it.autoRule is AutoRule.BudgetReconciled }
            (clean + recon).forEach { h ->
                Text("✓ ${h.emoji} ${h.name} · ${HabitCodec.describe(h.schedule)}" +
                    (if (h.autoRule is AutoRule.BudgetReconciled) " · " + h.autoRule.describe.removePrefix("Auto: ") else ""),
                    fontSize = 13.sp)
            }
            if (clean.isEmpty()) {
                Text("💰 Categorize & cover: done each day nothing is uncategorized, unapproved or overspent.",
                    fontSize = 13.sp)
                OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetClean, Schedule.Daily) }) {
                    Text("Add daily quest")
                }
            }
            Text("🧾 Reconcile accounts: done once its accounts are all reconciled since the week (or month) " +
                "began. Add one per account or group, and pick the accounts in each quest's editor.",
                fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetReconciled(), Schedule.TimesPerWeek(1)) }) {
                    Text("Weekly")
                }
                OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetReconciled(), Schedule.TimesPerMonth(1)) }) {
                    Text("Monthly")
                }
            }
            Text("To change how often or which accounts, edit the quest on Today.", color = Bbh.TextDim, fontSize = 12.sp)
        }
        ynab.error?.let { Text(it, color = Bbh.Heat, fontSize = 12.sp) }
    }
}

@Composable
private fun YnabLine(ok: Boolean, text: String) {
    Text((if (ok) "✓ " else "✗ ") + text, color = if (ok) Bbh.Cash else Bbh.Hazmat, fontSize = 13.sp)
}

/** One item behind a count, so a number that looks wrong can be checked against YNAB. */
@Composable
private fun YnabItem(text: String) {
    Text("    $text", color = Bbh.Muted, style = BbhType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
