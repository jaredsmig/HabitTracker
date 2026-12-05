package com.breakingbadhabits.app.ui.settings

import com.breakingbadhabits.app.util.GameClock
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
import com.breakingbadhabits.app.ui.settings.sections.YoutubeSettingsViewModel
import com.breakingbadhabits.app.ui.components.NavRow
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Difficulty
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
    val youtube by hiltViewModel<YoutubeSettingsViewModel>().state.collectAsStateWithLifecycle()
    val targets by vm.targets.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()
    val openMilestones by vm.openMilestones.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val difficulty by vm.difficulty.collectAsStateWithLifecycle()
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val updateStatus by vm.updateStatus.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Settings", subtitle = "[SYSTEM] configuration")
        Column(
            Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            SettingsSection.entries.forEach { section ->
                val summary = when (section) {
                    SettingsSection.SYNC -> syncSummary(ynab) + if (youtube.connected) " · YouTube on" else ""
                    SettingsSection.GOALS -> goalsSummary(targets, targetStyle, openMilestones)
                    SettingsSection.REMINDERS -> remindersSummary(reminders)
                    SettingsSection.RULES -> rulesSummary(difficulty, pausedUntil)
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
                NavRow(
                    icon = section.icon,
                    title = section.title,
                    summary = summary,
                    badge = badge,
                    // The Lab row wears hazard yellow, like the Lab itself.
                    tint = if (section == SettingsSection.LAB) Bbh.Hazmat else Bbh.Primary,
                    onClick = { onOpen(section) },
                )
            }
        }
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
    onMilestones: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(section.title, onBack = onBack)
        if (section == SettingsSection.LAB) {
            // The Lab screen scrolls and pads itself, and keeps its own ViewModel.
            Box(Modifier.weight(1f).fillMaxWidth()) { LabScreen(onBackToMain = onBackToMain) }
        } else {
            val vm: SettingsViewModel = hiltViewModel()
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.stack),
            ) {
                when (section) {
                    SettingsSection.SYNC -> SyncSection(vm)
                    SettingsSection.GOALS -> GoalsSection(vm, onMilestones)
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

private fun goalsSummary(targets: List<Target>, style: TargetStyle, openMilestones: Int): String {
    val on = targets.count { it.judged }
    val smart = targets.count { it.judged && it.smart }
    val milestones = when (openMilestones) {
        0 -> "milestones"
        1 -> "1 open milestone"
        else -> "$openMilestones open milestones"
    }
    return if (on == 0) "No targets on · $milestones" else "$on of ${targets.size} targets on · " +
        (if (smart > 0) "$smart smart · " else "") + "shown as ${style.label.lowercase()} · $milestones"
}

private fun remindersSummary(r: ReminderSettings?): String = when {
    r == null -> ""
    !r.anyOn -> "Off"
    else -> listOfNotNull(
        if (r.morningOn) "Nudge from ${Reminders.timeLabel(r.morningMinutes)}" else null,
        if (r.eveningOn) "Evening ${Reminders.timeLabel(r.eveningMinutes)}" else null,
    ).joinToString(" · ")
}

private fun rulesSummary(difficulty: Difficulty, pausedUntil: LocalDate?): String = difficulty.title + " · " + when {
    pausedUntil == null -> "not paused"
    pausedUntil == GameClock.today() -> "paused today"
    else -> "paused until " + pausedUntil.format(DateTimeFormatter.ofPattern("MMM d"))
}

private fun lookSummary(popups: PopupStyle): String =
    "${Bbh.theme.label} theme · ${Bbh.density.label.lowercase()} · " +
        if (popups == PopupStyle.OFF) "no XP popups" else "${popups.label} popups"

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
