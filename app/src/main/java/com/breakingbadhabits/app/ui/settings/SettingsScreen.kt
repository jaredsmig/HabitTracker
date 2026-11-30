package com.breakingbadhabits.app.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.app.data.budget.YnabState
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.data.settings.ReminderSettings
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.data.update.UpdateStatus
import com.breakingbadhabits.app.ui.lab.LabScreen
import com.breakingbadhabits.app.ui.settings.sections.AboutSection
import com.breakingbadhabits.app.ui.settings.sections.BackupSection
import com.breakingbadhabits.app.ui.settings.sections.GameRulesSection
import com.breakingbadhabits.app.ui.settings.sections.GoalsSection
import com.breakingbadhabits.app.ui.settings.sections.LookSection
import com.breakingbadhabits.app.ui.settings.sections.SyncSection
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.core.PenaltyStyle
import com.breakingbadhabits.core.Reminders
import com.breakingbadhabits.core.Target
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The pages under the Settings tab, in the order the hub lists them. Each is its own route. */
enum class SettingsSection(val route: String, val title: String, val icon: ImageVector) {
    SYNC("settings/sync", "Sync & connections", Icons.Filled.Sync),
    GOALS("settings/goals", "Goals & targets", Icons.Filled.TrackChanges),
    REMINDERS("settings/reminders", "Reminders", Icons.Filled.Notifications),
    RULES("settings/rules", "Game rules", Icons.Filled.Gavel),
    LOOK("settings/look", "Look", Icons.Filled.Palette),
    LAB("settings/lab", "Lab builds", Icons.Filled.Science),
    BACKUP("settings/backup", "Backup", Icons.Filled.Backup),
    ABOUT("settings/about", "About", Icons.Filled.Info),
}

/**
 * The Settings tab: a short menu, one row per page, each with a line saying how it is set now.
 *
 * @param unseenBuilds Lab builds the owner hasn't looked at yet (real app only)
 * @param labUpdate in BBH Lab: the PR it's running has a newer build
 */
@Composable
fun SettingsScreen(
    unseenBuilds: Int,
    labUpdate: Boolean,
    onOpen: (SettingsSection) -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val ynab by vm.ynab.collectAsStateWithLifecycle()
    val targets by vm.targets.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val penaltyStyle by vm.penaltyStyle.collectAsStateWithLifecycle()
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val updateStatus by vm.updateStatus.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(4.dp))
        SettingsSection.entries.forEach { section ->
            val summary = when (section) {
                SettingsSection.SYNC -> syncSummary(ynab)
                SettingsSection.GOALS -> goalsSummary(targets, targetStyle)
                SettingsSection.REMINDERS -> remindersSummary(reminders)
                SettingsSection.RULES -> rulesSummary(penaltyStyle, pausedUntil)
                SettingsSection.LOOK -> lookSummary(popupStyle)
                SettingsSection.LAB -> labSummary(unseenBuilds, labUpdate)
                SettingsSection.BACKUP ->
                    if (AppChannel.isLab) "An import here lasts until Lab closes" else "Export or import your progress"
                SettingsSection.ABOUT -> aboutSummary(updateStatus)
            }
            val badge = when {
                section != SettingsSection.LAB -> null
                labUpdate -> "↑"
                unseenBuilds > 0 -> "$unseenBuilds"
                else -> null
            }
            SettingsRow(section, summary, badge, onClick = { onOpen(section) })
        }
    }
}

@Composable
private fun SettingsRow(section: SettingsSection, summary: String, badge: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Bbh.Surface).border(1.dp, Bbh.Outline, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(section.icon, contentDescription = null, tint = Bbh.Crystal)
        Column(Modifier.weight(1f)) {
            Text(section.title, fontWeight = FontWeight.Bold)
            if (summary.isNotBlank()) {
                Text(summary, color = Bbh.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (badge != null) Badge { Text(badge) }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Bbh.TextDim)
    }
}

/**
 * One Settings page: a back arrow and the page's name, then its panels. The bottom tabs are
 * hidden here (AppRoot), so the arrow and the phone's Back are the way out.
 */
@Composable
fun SettingsPage(
    section: SettingsSection,
    onBack: () -> Unit,
    onBackToMain: () -> Unit,
    onOpenVitals: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text(section.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (section == SettingsSection.LAB) {
            // The Lab screen scrolls and pads itself, and keeps its own ViewModel.
            Box(Modifier.weight(1f).fillMaxWidth()) { LabScreen(onBackToMain = onBackToMain) }
        } else {
            val vm: SettingsViewModel = hiltViewModel()
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (section) {
                    SettingsSection.SYNC -> SyncSection(vm, onOpenVitals)
                    SettingsSection.GOALS -> GoalsSection(vm)
                    SettingsSection.REMINDERS -> RemindersPanel()
                    SettingsSection.RULES -> GameRulesSection(vm)
                    SettingsSection.LOOK -> LookSection(vm)
                    SettingsSection.BACKUP -> BackupSection(vm)
                    SettingsSection.ABOUT -> AboutSection(vm)
                    SettingsSection.LAB -> Unit
                }
            }
        }
    }
}

private fun syncSummary(ynab: YnabState): String = when {
    !ynab.connected -> "YNAB not connected"
    ynab.error != null -> "YNAB connected · last check failed"
    else -> "YNAB connected · checked " + (ynab.checkedAt?.let { agoText(it) } ?: "not yet")
}

private fun goalsSummary(targets: List<Target>, style: TargetStyle): String {
    val on = targets.count { it.enabled }
    return if (on == 0) "No targets on" else "$on of ${targets.size} targets on · shown as ${style.label.lowercase()}"
}

private fun remindersSummary(r: ReminderSettings?): String = when {
    r == null -> ""
    !r.anyOn -> "Off"
    else -> listOfNotNull(
        if (r.morningOn) "Morning ${Reminders.timeLabel(r.morningMinutes)}" else null,
        if (r.eveningOn) "Evening ${Reminders.timeLabel(r.eveningMinutes)}" else null,
    ).joinToString(" · ")
}

private fun rulesSummary(style: PenaltyStyle, pausedUntil: LocalDate?): String = style.label + " · " + when {
    pausedUntil == null -> "not paused"
    pausedUntil == LocalDate.now() -> "paused today"
    else -> "paused until " + pausedUntil.format(DateTimeFormatter.ofPattern("MMM d"))
}

private fun lookSummary(popups: PopupStyle): String =
    "${Bbh.theme.label} theme · " + if (popups == PopupStyle.OFF) "no XP popups" else "${popups.label} popups"

private fun labSummary(unseen: Int, update: Boolean): String = when {
    AppChannel.isLab && update -> "A newer build of this feature is ready"
    AppChannel.isLab -> "Running " + (AppChannel.labPr?.let { "PR #$it" } ?: "a test build") + " · switch or go back"
    unseen == 1 -> "1 new build to try"
    unseen > 1 -> "$unseen new builds to try"
    else -> "Try new features before they ship"
}

private fun aboutSummary(status: UpdateStatus): String {
    val latest = status.latest
    return "Version ${BuildConfig.VERSION_NAME}" + when {
        !AppChannel.isProduction -> " · ${BuildConfig.UPDATE_CHANNEL}"
        latest != null && latest.versionCode > BuildConfig.VERSION_CODE -> " · update ready"
        latest != null -> " · up to date"
        else -> ""
    }
}

/** "just now", "5 min ago", "3 h ago", "2 days ago". */
internal fun agoText(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / (24 * 60)} days ago"
    }
}
