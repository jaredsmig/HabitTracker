package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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

/** Sync & connections: YNAB, and how the app keeps itself up to date in the background. */
@Composable
fun SyncSection(vm: SettingsViewModel, onOpenVitals: () -> Unit) {
    YnabPanel(vm)

    SystemPanel(Modifier.fillMaxWidth(), title = "BACKGROUND SYNC") {
        if (AppChannel.isLab) {
            Text("BBH Lab saves nothing, so it doesn't sync in the background. The real app does, every hour.",
                fontSize = 13.sp)
        } else {
            Text("About once an hour, even with the app closed, the app reads Health Connect and YNAB so " +
                "automatic quests and targets fill in by themselves. It waits while the battery is low.",
                fontSize = 13.sp)
        }
        Text("Health Connect permissions, including background access, are on the Vitals tab.",
            color = Bbh.TextDim, fontSize = 12.sp)
        OutlinedButton(onClick = onOpenVitals) { Text("Open Vitals") }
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
                YnabLine(check.unapproved == 0, "Unapproved transactions: ${check.unapproved}")
                YnabLine(check.overspent == 0, "Overspent categories this month: ${check.overspent}")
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
            val recon = ynabQuests.filter { it.autoRule == AutoRule.BudgetReconciled }
            (clean + recon).forEach { h ->
                Text("✓ ${h.emoji} ${h.name} · ${HabitCodec.describe(h.schedule)}", fontSize = 13.sp)
            }
            if (clean.isEmpty()) {
                Text("💰 Categorize & cover: done each day nothing is uncategorized, unapproved or overspent.",
                    fontSize = 13.sp)
                OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetClean, Schedule.Daily) }) {
                    Text("Add daily quest")
                }
            }
            if (recon.isEmpty()) {
                Text("🧾 Reconcile accounts: done once every tracked account is reconciled since the week " +
                    "(or month) began.", fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetReconciled, Schedule.TimesPerWeek(1)) }) {
                        Text("Weekly")
                    }
                    OutlinedButton(onClick = { vm.addYnabQuest(AutoRule.BudgetReconciled, Schedule.TimesPerMonth(1)) }) {
                        Text("Monthly")
                    }
                }
            }
            Text("To change how often, edit the quest on Today.", color = Bbh.TextDim, fontSize = 12.sp)

            if (ynab.accounts.isNotEmpty()) {
                Text("ACCOUNTS TO RECONCILE", color = Bbh.Crystal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Untick accounts you never reconcile (a loan, say). None ticked means all of them.",
                    color = Bbh.TextDim, fontSize = 12.sp)
                ynab.accounts.forEach { a ->
                    val on = ynab.reconcileIds.isEmpty() || a.id in ynab.reconcileIds
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = { tick ->
                            val current = if (ynab.reconcileIds.isEmpty()) ynab.accounts.map { it.id }.toSet() else ynab.reconcileIds
                            val next = if (tick) current + a.id else current - a.id
                            // Ticking everything is the same as "all", which also picks up new accounts.
                            vm.setReconcileAccounts(if (next.size == ynab.accounts.size) emptySet() else next)
                        })
                        Text(a.name, fontSize = 13.sp)
                    }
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
