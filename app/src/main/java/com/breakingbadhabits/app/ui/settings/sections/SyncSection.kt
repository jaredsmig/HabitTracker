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
import com.breakingbadhabits.app.ui.components.HintLine
import com.breakingbadhabits.app.ui.components.LabelWithInfo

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
    UsagePanel(vm)
    YoutubePanel()

    SystemPanel(Modifier.fillMaxWidth(), title = "BACKGROUND SYNC") {
        if (AppChannel.isLab) {
            LabelWithInfo("Off in BBH Lab", "BBH Lab saves nothing, so it doesn't sync in the background. " +
                "The real app does, every hour.", style = BbhType.BodySmall)
        } else {
            LabelWithInfo("About once an hour", "About once an hour, even with the app closed, the app reads " +
                "Health Connect and YNAB so automatic quests and targets fill in by themselves. It waits while " +
                "the battery is low.", style = BbhType.BodySmall)
        }
    }
}

/** Usage access: on or off, and the quests that need it. */
@Composable
private fun UsagePanel(vm: SettingsViewModel) {
    val granted by vm.usageAccess.collectAsStateWithLifecycle()
    val quests by vm.appTimeQuests.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.refreshUsageAccess() }
    SystemPanel(
        Modifier.fillMaxWidth(), title = "TIME IN APPS",
        info = "\"Time in an app\" quests (Pianote, Duolingo…) complete once you've spent enough minutes in " +
            "the app that day. Android's usage access is what tells the app. Only the minutes for apps a quest " +
            "watches are kept, one number a day. They never leave this phone and are never logged.",
    ) {
        if (granted) {
            Text("✓ Usage access is on", style = BbhType.BodySmall, color = Bbh.Success, fontWeight = FontWeight.SemiBold)
        } else {
            Text("Usage access is off", style = BbhType.BodySmall, color = Bbh.Hazmat, fontWeight = FontWeight.SemiBold)
            if (quests.isNotEmpty()) {
                Text("Time in an app quests can't complete themselves until it's on.", style = BbhType.Caption,
                    color = Bbh.Muted)
            }
        }
        OutlinedButton(onClick = { vm.openUsageAccess(context) }) {
            Text(if (granted) "Usage access settings" else "Turn on usage access")
        }
        quests.forEach { h ->
            Text("${h.emoji} ${h.name} · " + h.autoRule.describe.removePrefix("Auto: "), style = BbhType.Caption)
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
                LabelWithInfo("Connected", "Steps, food (Cronometer), weight and workouts sync each time you " +
                    "open the app.", style = BbhType.BodySmall, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = {
                    // (A new data type added by an update shows as not allowed until you grant it.)
                    // All granted → the HC dialog has nothing to ask and returns at once, which
                    // looked like a dead button. Open Health Connect itself instead.
                    if (report?.granted?.values?.all { it } == true) vm.openHealthConnect(context)
                    else launcher.launch(vm.healthPermissions)
                }) { Text("Permissions") }
            }
            HealthStatus.NEEDS_PERMISSION -> {
                LabelWithInfo("Reads steps, food, weight, workouts", "Let the app read steps, nutrition, weight " +
                    "and workouts. It never writes anything back.", style = BbhType.BodySmall)
                Button(onClick = { launcher.launch(vm.healthPermissions) }) { Text("Connect Health Connect") }
            }
            HealthStatus.NEEDS_UPDATE -> Text("Health Connect needs an update from the Play Store first.", style = BbhType.BodySmall)
            HealthStatus.UNAVAILABLE -> Text("Health Connect isn't available on this phone.", style = BbhType.BodySmall)
        }
        if (status == HealthStatus.CONNECTED) {
            when (background) {
                BackgroundAccess.GRANTED ->
                    LabelWithInfo("✓ Background sync on", "Quests and targets update about hourly with the " +
                        "app closed.", style = BbhType.Caption, color = Bbh.Success)
                BackgroundAccess.NOT_GRANTED -> {
                    LabelWithInfo("Background sync is off", "Allow it and quests can complete themselves " +
                        "without opening the app.", color = Bbh.Hazmat, style = BbhType.Caption)
                    OutlinedButton(onClick = { backgroundLauncher.launch(vm.backgroundPermission) }) {
                        Text("Allow background sync")
                    }
                }
                BackgroundAccess.UNSUPPORTED ->
                    HintLine("Syncs when you open the app", "This phone's Health Connect can't be read in the " +
                        "background, so syncing happens when you open the app.")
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
        HintLine("How to set up Cronometer", "In Cronometer: Settings → Health Connect → turn on nutrition export.")
    }
}

/** Today's food records exactly as they arrived: time, name, kcal and the app that sent them. */
@Composable
private fun FoodPanel(vm: SettingsViewModel) {
    val food by vm.todayFood.collectAsStateWithLifecycle()
    SystemPanel(
        Modifier.fillMaxWidth(), title = "TODAY'S FOOD FROM CRONOMETER",
        info = "Each record exactly as it arrived. Cronometer doesn't send meal names to Health Connect, so the " +
            "app doesn't guess meals.",
    ) {
        if (food.isEmpty()) {
            LabelWithInfo("Nothing yet today", "Log something in Cronometer, open Cronometer once so it exports, " +
                "then tap Sync now.", style = BbhType.BodySmall, color = Bbh.Muted)
        } else {
            val kcal = food.sumOf { it.kcal ?: 0.0 }
            LabelWithInfo("${food.size} record${if (food.size == 1) "" else "s"} · %,.0f kcal".format(kcal),
                "Records with no calories (a vitamin, say) don't count as food.",
                fontWeight = FontWeight.Bold, infoTitle = "What counts")
            val fmt = DateTimeFormatter.ofPattern("h:mm a")
            food.take(60).forEach { e ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm)).background(Bbh.Surface2)
                        .padding(horizontal = Space.sm, vertical = Space.xs),
                ) {
                    Text(
                        listOf(e.time.format(fmt), e.name?.takeIf { it.isNotBlank() } ?: "(no name)",
                            e.kcal?.let { "%,.0f kcal".format(it) } ?: "no kcal").joinToString(" · "),
                        style = BbhType.BodySmall,
                    )
                    Text("from ${e.source}", style = BbhType.Caption, color = Bbh.Muted)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YnabPanel(vm: SettingsViewModel) {
    val ynab by vm.ynab.collectAsStateWithLifecycle()
    val ynabQuests by vm.ynabQuests.collectAsStateWithLifecycle()

    SystemPanel(
        Modifier.fillMaxWidth(), title = "YNAB",
        info = "Lets a quest complete itself when YNAB has nothing left to categorize, or when your accounts are " +
            "reconciled. The app only reads from YNAB; it never changes your budget.",
    ) {
        if (!ynab.connected) {
            LabelWithInfo("How to set up", "In YNAB: Account Settings → Developer Settings → New Token. Paste it " +
                "here. It gives full access to your budget, so it is stored encrypted on this phone only and " +
                "never leaves it.", style = BbhType.BodySmall)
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
            HintLine(
                "Checked " + (ynab.checkedAt?.let { agoText(it) } ?: "not yet"),
                "It checks by itself when the app opens (at most every 10 minutes).",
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

            LabelWithInfo("QUESTS", "These complete themselves from what YNAB says; they can't be checked by " +
                "hand. To change how often or which accounts, edit the quest on Today.",
                color = Bbh.Crystal, style = BbhType.Caption, fontWeight = FontWeight.Bold, infoTitle = "YNAB quests")
            val clean = ynabQuests.filter { it.autoRule == AutoRule.BudgetClean }
            val recon = ynabQuests.filter { it.autoRule is AutoRule.BudgetReconciled }
            (clean + recon).forEach { h ->
                Text("✓ ${h.emoji} ${h.name} · ${HabitCodec.describe(h.schedule)}" +
                    (if (h.autoRule is AutoRule.BudgetReconciled) " · " + h.autoRule.describe.removePrefix("Auto: ") else ""),
                    fontSize = 13.sp)
            }
            if (clean.isEmpty()) {
                LabelWithInfo("💰 Categorize & cover", "Done each day nothing is uncategorized, unapproved or " +
                    "overspent.", style = BbhType.BodySmall)
                OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetClean, Schedule.Daily) }) {
                    Text("Add daily quest")
                }
            }
            LabelWithInfo("🧾 Reconcile accounts", "Done once its accounts are all reconciled since the week (or " +
                "month) began. Add one per account or group, and pick the accounts in each quest's editor.",
                style = BbhType.BodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetReconciled(), Schedule.TimesPerWeek(1)) }) {
                    Text("Weekly")
                }
                OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetReconciled(), Schedule.TimesPerMonth(1)) }) {
                    Text("Monthly")
                }
            }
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
