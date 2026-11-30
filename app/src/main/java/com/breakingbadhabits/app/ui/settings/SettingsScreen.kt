package com.breakingbadhabits.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.breakingbadhabits.app.data.budget.PlanDto
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.update.UpdateRepository
import com.breakingbadhabits.app.data.update.UpdateStatus
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.budget.YnabState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.ui.text.input.KeyboardType
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.ui.components.GameGuideDialog
import com.breakingbadhabits.app.ui.components.PauseControl
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.AutoSource
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.Schedule
import com.breakingbadhabits.core.Stat
import com.breakingbadhabits.core.Pause
import com.breakingbadhabits.core.PenaltyRules
import com.breakingbadhabits.core.PenaltyStyle
import kotlinx.coroutines.flow.map
import com.breakingbadhabits.core.Target
import com.breakingbadhabits.core.TargetKind
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.snapshot.SnapshotStore
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.AppTheme
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.app.ui.theme.paletteFor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val store: SnapshotStore,
    private val ynabRepo: YnabRepository,
    private val habits: HabitRepository,
    private val updates: UpdateRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val ynab: StateFlow<YnabState> = ynabRepo.state

    /** The quests already driven by YNAB, so Settings can offer to add the missing ones. */
    val ynabQuests: StateFlow<List<Habit>> = habits.state
        .map { game -> game.habits.filter { it.autoRule.source == AutoSource.BUDGET } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val updateStatus: StateFlow<UpdateStatus> = updates.status

    /** The Settings button: ask GitHub now, and bring back the banner even if you waved it off. */
    fun checkForUpdates() {
        viewModelScope.launch {
            settings.dismissUpdate(0)
            updates.checkProduction(force = true)
        }
    }

    fun setReconcileAccounts(ids: Set<String>) { viewModelScope.launch { ynabRepo.setReconcileAccounts(ids) } }

    /** Add one of the two YNAB quests: categorize daily, or reconcile weekly / monthly. */
    fun addYnabQuest(rule: AutoRule, schedule: Schedule) {
        viewModelScope.launch {
            val name = if (rule == AutoRule.BudgetClean) "Categorize & cover overspending" else "Reconcile accounts"
            val emoji = if (rule == AutoRule.BudgetClean) "💰" else "🧾"
            habits.save(
                Habit(
                    id = 0, name = name, emoji = emoji, schedule = schedule, stat = Stat.DISCIPLINE,
                    autoRule = rule, createdOn = LocalDate.now(),
                    link = "app:com.youneedabudget.evergreen.app|https://app.ynab.com",
                ),
            )
            ynabRepo.sync(force = true)
        }
    }

    fun connectYnab(token: String) { viewModelScope.launch { ynabRepo.connect(token) } }
    fun checkYnab() { viewModelScope.launch { ynabRepo.sync(force = true) } }
    fun chooseYnabPlan(plan: PlanDto) { viewModelScope.launch { ynabRepo.choosePlan(plan) } }
    fun disconnectYnab() { viewModelScope.launch { ynabRepo.disconnect() } }

    val penaltyStyle: StateFlow<PenaltyStyle> =
        settings.penaltyStyle.stateIn(viewModelScope, SharingStarted.Eagerly, PenaltyStyle.FORGIVING)

    fun setPenaltyStyle(style: PenaltyStyle) {
        viewModelScope.launch { settings.setPenaltyStyle(style) }
    }

    /** The last day of the pause running today, or null when not paused. */
    val pausedUntil: StateFlow<LocalDate?> = settings.pausedDays
        .map { Pause.until(it, LocalDate.now()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun pause(until: LocalDate) { viewModelScope.launch { settings.pauseUntil(until) } }
    fun resume() { viewModelScope.launch { settings.resumeFromPause() } }

    val popupStyle: StateFlow<PopupStyle> =
        settings.popupStyle.stateIn(viewModelScope, SharingStarted.Eagerly, PopupStyle.SYSTEM_CARD)

    fun setPopupStyle(style: PopupStyle) {
        viewModelScope.launch { settings.setPopupStyle(style) }
    }

    val targets: StateFlow<List<Target>> =
        settings.targets.stateIn(viewModelScope, SharingStarted.Eagerly, Target.defaults)
    val targetStyle: StateFlow<TargetStyle> =
        settings.targetStyle.stateIn(viewModelScope, SharingStarted.Eagerly, TargetStyle.RINGS)

    fun setTargetStyle(style: TargetStyle) {
        viewModelScope.launch { settings.setTargetStyle(style) }
    }

    fun updateTarget(kind: TargetKind, change: (Target) -> Target) {
        viewModelScope.launch { settings.setTargets(targets.value.map { if (it.kind == kind) change(it) else it }) }
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun setTheme(theme: AppTheme) {
        Bbh.theme = theme
        viewModelScope.launch { settings.setTheme(theme) }
    }

    fun backupFileName() = "breaking-bad-habits-${LocalDate.now()}.json"

    fun export(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching {
                val text = store.encode(store.build())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                }
                "Progress exported."
            }.getOrElse { "Export failed: ${it.message}" }
        }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                }
                val snap = store.decode(text)
                require(snap.habits.isNotEmpty()) { "that file has no quests in it" }
                store.replaceAll(snap)
                "Imported ${snap.habits.size} quests and ${snap.checkins.size} check-ins."
            }.getOrElse { "Import failed: ${it.message}" }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val message by vm.message.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val targets by vm.targets.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val ynab by vm.ynab.collectAsStateWithLifecycle()
    val ynabQuests by vm.ynabQuests.collectAsStateWithLifecycle()
    val updateStatus by vm.updateStatus.collectAsStateWithLifecycle()
    val penaltyStyle by vm.penaltyStyle.collectAsStateWithLifecycle()
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::export)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "LOOK") {
            AppTheme.entries.forEach { theme ->
                val selected = Bbh.theme == theme
                val p = paletteFor(theme)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .border(1.dp, if (selected) Bbh.Crystal else Bbh.Outline, RoundedCornerShape(8.dp))
                        .clickable { vm.setTheme(theme) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(p.background, p.surfaceHigh, p.elementGreen, p.crystal).forEach {
                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)).background(it))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(theme.label + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold)
                        Text(theme.blurb, color = Bbh.TextDim, fontSize = 12.sp)
                    }
                }
            }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "PENALTY STYLE") {
            Text("How hard a missed quest lands. Switching re-scores your whole history under the other rules; " +
                "nothing is lost and you can switch back.", color = Bbh.TextDim, fontSize = 12.sp)
            PenaltyStyle.entries.forEach { style ->
                val selected = penaltyStyle == style
                val rules = PenaltyRules.of(style)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .border(1.dp, if (selected) Bbh.Crystal else Bbh.Outline, RoundedCornerShape(8.dp))
                        .clickable { vm.setPenaltyStyle(style) }.padding(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(style.label + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold)
                        Text(style.blurb, color = Bbh.TextDim, fontSize = 12.sp)
                        Text(
                            "XP tax: ${rules.taxPercent(HeatLevel.HOT)}% when Hot, " +
                                "${rules.taxPercent(HeatLevel.WANTED)}% when Wanted",
                            color = Bbh.TextDim, fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "PAUSE") {
            PauseControl(pausedUntil, onPause = vm::pause, onResume = vm::resume)
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "DAILY TARGETS") {
            Text("Measured by your phone, not checked off. Hitting one earns bonus XP; missing one costs nothing.",
                color = Bbh.TextDim, fontSize = 12.sp)
            targets.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = t.enabled, onCheckedChange = { on -> vm.updateTarget(t.kind) { it.copy(enabled = on) } })
                    Column(Modifier.weight(1f)) {
                        Text(t.kind.label, fontWeight = FontWeight.SemiBold)
                        Text(if (t.kind.atMost) "stay at or under" else "reach at least", color = Bbh.TextDim, fontSize = 11.sp)
                    }
                    // Holds its own text while you type, so "1", "10", "100" are all typable.
                    var text by remember(t.kind) { mutableStateOf(t.goal.toString()) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v ->
                            text = v.filter(Char::isDigit).take(6)
                            text.toIntOrNull()?.takeIf { it > 0 }?.let { g -> vm.updateTarget(t.kind) { it.copy(goal = g) } }
                        },
                        singleLine = true, enabled = t.enabled,
                        suffix = { Text(t.kind.unit, fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(140.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Show as", Modifier.padding(end = 4.dp))
                TargetStyle.entries.forEach { st ->
                    FilterChip(selected = targetStyle == st, onClick = { vm.setTargetStyle(st) }, label = { Text(st.label) })
                }
            }
        }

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

        SystemPanel(Modifier.fillMaxWidth(), title = "XP POPUPS") {
            PopupStyle.entries.forEach { style ->
                val selected = popupStyle == style
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .border(1.dp, if (selected) Bbh.Crystal else Bbh.Outline, RoundedCornerShape(8.dp))
                        .clickable { vm.setPopupStyle(style) }.padding(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(style.label + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold)
                        Text(style.blurb, color = Bbh.TextDim, fontSize = 12.sp)
                    }
                }
            }
        }

        RemindersPanel()

        SystemPanel(Modifier.fillMaxWidth(), title = "BACKUP") {
            Text("Android backs this app up to your Google account automatically when Backup is on in the " +
                "phone's settings, and restores it when you reinstall on a new phone. For a copy you control, " +
                "export a file:", fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exporter.launch(vm.backupFileName()) }) { Text("Export progress") }
                OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                    Text("Import…")
                }
            }
            if (AppChannel.isLab) {
                Text("This is BBH Lab: an import here only lasts until Lab closes.", color = Bbh.Hazmat, fontSize = 12.sp)
            }
            message?.let { Text(it, color = Bbh.Crystal, fontSize = 13.sp) }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "ABOUT") {
            OutlinedButton(onClick = { guide = true }) { Text("How the game works") }
            Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontFamily = SystemFont, fontSize = 12.sp)
            Text("Channel: ${BuildConfig.UPDATE_CHANNEL}", fontFamily = SystemFont, fontSize = 12.sp, color = Bbh.TextDim)
            if (AppChannel.isProduction) {
                val latest = updateStatus.latest
                Text(
                    when {
                        updateStatus.checking -> "Checking for updates…"
                        latest == null && updateStatus.checkedAt == null -> "Not checked for updates yet"
                        latest == null -> "Couldn't read the newest version"
                        latest.versionCode > BuildConfig.VERSION_CODE -> "Update available: ${latest.versionName}. Use the banner at the top."
                        else -> "Up to date (newest is ${latest.versionName})"
                    } + (updateStatus.checkedAt?.let { " · checked " + agoText(it) } ?: ""),
                    fontSize = 13.sp,
                )
                updateStatus.error?.let { Text(it, color = Bbh.Hazmat, fontSize = 12.sp) }
                OutlinedButton(onClick = vm::checkForUpdates, enabled = !updateStatus.checking) {
                    Text("Check for updates")
                }
            }
        }
    }

    if (guide) GameGuideDialog(rules = PenaltyRules.of(penaltyStyle), onDismiss = { guide = false })

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all progress?") },
            text = { Text("Everything in the app is replaced by what's in the file. Export first if you might want it back.") },
            confirmButton = { TextButton(onClick = { pendingImport = null; vm.import(uri) }) { Text("Replace", color = Bbh.Heat) } },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
            containerColor = Bbh.Surface,
        )
    }
}

@Composable
private fun YnabLine(ok: Boolean, text: String) {
    Text((if (ok) "✓ " else "✗ ") + text, color = if (ok) Bbh.Cash else Bbh.Hazmat, fontSize = 13.sp)
}

private fun agoText(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / (24 * 60)} days ago"
    }
}
