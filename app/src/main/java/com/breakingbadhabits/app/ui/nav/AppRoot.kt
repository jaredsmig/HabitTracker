package com.breakingbadhabits.app.ui.nav

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.breakingbadhabits.app.work.Notifier
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.MainViewModel
import com.breakingbadhabits.app.ui.character.CharacterScreen
import com.breakingbadhabits.app.ui.components.LabBanner
import com.breakingbadhabits.app.ui.edit.EditHabitScreen
import com.breakingbadhabits.app.ui.history.QuestHistoryScreen
import com.breakingbadhabits.app.ui.milestones.MilestoneDetailScreen
import com.breakingbadhabits.app.ui.milestones.MilestoneEditScreen
import com.breakingbadhabits.app.ui.milestones.MilestonesScreen
import com.breakingbadhabits.app.ui.settings.SettingsPage
import com.breakingbadhabits.app.ui.settings.SettingsScreen
import com.breakingbadhabits.app.ui.settings.SettingsSection
import com.breakingbadhabits.app.ui.theme.Bbh
import androidx.compose.foundation.layout.height
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.today.TodayScreen
import com.breakingbadhabits.app.ui.quests.AllQuestsScreen
import com.breakingbadhabits.app.ui.vitals.VitalsScreen
import com.breakingbadhabits.app.ui.lift.LiftRoutes
import com.breakingbadhabits.app.ui.lift.liftGraph
import androidx.compose.material.icons.filled.FitnessCenter

private data class Tab(val route: String, val label: String, val icon: ImageVector)

/**
 * The bottom tabs. With Player and Stats combined (Settings → Look), the Stats tab goes and the
 * Player tab shows Stats with a player summary on top. Lift shows only when it's on (same page).
 */
private fun tabs(playerStatsCombined: Boolean, liftOn: Boolean) = listOfNotNull(
    Tab("today", "Today", Icons.Filled.Checklist),
    Tab("character", "Player", Icons.Filled.Person),
    if (liftOn) Tab(LiftRoutes.HOME, "Lift", Icons.Filled.FitnessCenter) else null,
    // Shown as Stats; the route keeps its old name.
    if (playerStatsCombined) null else Tab("vitals", "Stats", Icons.Filled.BarChart),
    Tab("settings", "Settings", Icons.Filled.Settings),
)

@Composable
fun AppRoot(vm: MainViewModel, onBackToMain: () -> Unit) {
    val nav = rememberNavController()
    val seed by vm.seed.collectAsStateWithLifecycle()
    val offer by vm.updateOffer.collectAsStateWithLifecycle()
    val installing by vm.installing.collectAsStateWithLifecycle()
    val unseen by vm.unseenBuilds.collectAsStateWithLifecycle()
    val labUpdate by vm.labUpdateAvailable.collectAsStateWithLifecycle()
    val playerStatsCombined by vm.playerStatsCombined.collectAsStateWithLifecycle()
    val liftOn by vm.liftOn.collectAsStateWithLifecycle()

    // Reminders are on by default, and Android 13+ shows nothing until the owner agrees. Ask
    // once, after the first screen is up; from then on it is a switch in Settings.
    val askForNotifications by vm.shouldAskForNotifications.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(askForNotifications, seed) {
        if (askForNotifications && seed != null) {
            vm.notificationsAsked()
            if (Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(context)) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    fun go(to: String) = nav.navigate(to) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    // Android can bring the app back on the page it was left on, like a Lift page from before Lift
    // was turned off. With no tab to leave it by, go to Today instead.
    LaunchedEffect(liftOn, route) {
        if (liftOn == false && (route == LiftRoutes.HOME || route?.startsWith("lift/") == true)) {
            nav.popBackStack("today", inclusive = false)
        }
    }

    // Lab builds live under the Settings tab: switch to it, then open the Lab page on top, so
    // Back from there lands on the Settings menu.
    fun openLabBuilds() {
        go("settings")
        nav.navigate(SettingsSection.LAB.route) { launchSingleTop = true }
    }

    // Opened from the real app's Lab list: go straight to the builds, where installs happen.
    val openBuilds by vm.openBuilds.collectAsStateWithLifecycle()
    LaunchedEffect(openBuilds) {
        if (openBuilds) {
            // The screens appear once Lab's copy of your progress has loaded: wait for them.
            snapshotFlow { nav.currentBackStackEntry }.first { it != null }
            runCatching { openLabBuilds() }
            vm.openBuildsShown()
        }
    }

    // Everything about syncing lives in Settings → Sync & connections; Today and Stats link there.
    fun openSyncSettings() {
        go("settings")
        nav.navigate(SettingsSection.SYNC.route) { launchSingleTop = true }
    }

    Scaffold(
        containerColor = Bbh.Background,
        topBar = {
            if (AppChannel.isLab) {
                LabBanner(
                    featureName = AppChannel.labTitle,
                    pr = AppChannel.labPr,
                    seed = seed ?: com.breakingbadhabits.app.data.snapshot.LabSeed.REAL_PROGRESS,
                    onBackToMain = onBackToMain,
                    onSwitchBuild = { openLabBuilds() },
                    updateAvailable = labUpdate,
                    branch = AppChannel.labBranch,
                )
            } else if (offer != null) {
                Row(
                    Modifier.fillMaxWidth().background(Bbh.Surface3).statusBarsPadding()
                        .padding(start = Space.screen, end = Space.xs, top = Space.xs, bottom = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (Bbh.fresh) "Update" else "[ SYSTEM ]", style = BbhType.Label, color = Bbh.Primary)
                        Text("Update ${offer!!.versionName} ready", style = BbhType.Body, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = vm::dismissUpdate) { Text("Not now", color = Bbh.Text) }
                    TextButton(onClick = vm::installUpdate, enabled = !installing) {
                        Text(if (installing) "Downloading…" else "Update", color = Bbh.Hazmat)
                    }
                }
            }
        },
        bottomBar = {
            // Shown on the tabs (the Settings menu included), hidden on the pages opened from them.
            if (route?.startsWith("edit") != true && route?.startsWith("settings/") != true && route?.startsWith("milestone") != true &&
                route?.startsWith("questHistory") != true && route?.startsWith("lift/") != true &&
                route?.startsWith("day/") != true && route != "quests") {
                Column {
                // Fresh: no rule, and the bar sits on the page colour.
                if (!Bbh.fresh) Box(Modifier.fillMaxWidth().height(1.dp).background(Bbh.Outline))
                NavigationBar(containerColor = if (Bbh.fresh) Bbh.Background else Bbh.Surface1, tonalElevation = 0.dp) {
                    tabs(playerStatsCombined, liftOn == true).forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { go(tab.route) },
                            icon = {
                                if (tab.route == "settings" && (unseen > 0 || labUpdate)) {
                                    BadgedBox(badge = { Badge { Text(if (labUpdate) "↑" else "$unseen") } }) { Icon(tab.icon, tab.label) }
                                } else Icon(tab.icon, tab.label)
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Bbh.Primary, selectedTextColor = Bbh.Primary,
                                indicatorColor = Bbh.Primary.copy(alpha = if (Bbh.fresh) .22f else .16f),
                                unselectedIconColor = Bbh.Muted, unselectedTextColor = Bbh.Muted,
                            ),
                        )
                    }
                }
                }
            }
        },
    ) { padding ->
        if (seed == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text(if (AppChannel.isLab) "Loading a copy of your progress…" else "Cooking…")
                }
            }
            return@Scaffold
        }
        NavHost(nav, startDestination = "today", modifier = Modifier.padding(padding)) {
            composable("today") {
                TodayScreen(
                    onEdit = { id -> nav.navigate("edit/$id") },
                    onMilestones = { nav.navigate("milestones") },
                    onMilestone = { id -> nav.navigate("milestone/$id") },
                    onOpenSync = { openSyncSettings() },
                    onQuestHistory = { id -> nav.navigate("questHistory/$id") },
                    onAllQuests = { nav.navigate("quests") },
                )
            }
            // Every quest, whatever day it's due, from the list icon on Today.
            composable("quests") {
                AllQuestsScreen(onBack = { nav.popBackStack() }, onEdit = { id -> nav.navigate("edit/$id") })
            }
            composable("questHistory/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                QuestHistoryScreen(onBack = { nav.popBackStack() })
            }
            composable("settings") {
                SettingsScreen(unseenBuilds = unseen, labUpdate = labUpdate, onOpen = { nav.navigate(it.route) })
            }
            SettingsSection.entries.forEach { section ->
                composable(section.route) {
                    SettingsPage(
                        section = section,
                        onBack = { nav.popBackStack() },
                        onBackToMain = onBackToMain,
                        // Milestones live under Goals & targets; Back from the list returns there.
                        onMilestones = { nav.navigate("milestones") },
                    )
                }
            }
            composable("character") {
                if (playerStatsCombined) {
                    VitalsScreen(
                        onOpenSync = { openSyncSettings() },
                        onEditDay = { date -> nav.navigate("day/$date") },
                        onEditQuest = { id -> nav.navigate("edit/$id") },
                        combined = true,
                    )
                } else {
                    CharacterScreen(onEditDay = { date -> nav.navigate("day/$date") })
                }
            }
            composable("milestones") {
                MilestonesScreen(
                    onBack = { nav.popBackStack() },
                    onOpen = { id -> nav.navigate("milestone/$id") },
                    onNew = { nav.navigate("milestoneEdit/0") },
                )
            }
            composable("milestone/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                MilestoneDetailScreen(
                    onBack = { nav.popBackStack() },
                    onEdit = { id -> nav.navigate("milestoneEdit/$id") },
                    // A continued milestone replaces this page, so Back returns to the list.
                    onOpen = { id -> nav.navigate("milestone/$id") { popUpTo("milestones") } },
                )
            }
            composable("milestoneEdit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                MilestoneEditScreen(onDone = { nav.popBackStack() })
            }
            // Always registered, even with Lift off: they're only reached from the Lift tab, and a
            // saved Lift page that Android restores must still exist.
            liftGraph(nav)
            composable("vitals") {
                VitalsScreen(
                    onOpenSync = { openSyncSettings() },
                    onEditDay = { date -> nav.navigate("day/$date") },
                    onEditQuest = { id -> nav.navigate("edit/$id") },
                )
            }
            // A past day's check-ins, opened from the Day summary on Stats (or the combined Player tab): the Today list for that
            // date. The Today tab itself always shows today.
            composable("day/{date}", arguments = listOf(navArgument("date") { type = NavType.StringType })) {
                TodayScreen(
                    onEdit = { id -> nav.navigate("edit/$id") },
                    onMilestones = { nav.navigate("milestones") },
                    onOpenSync = { openSyncSettings() },
                    onMilestone = { id -> nav.navigate("milestone/$id") },
                    onQuestHistory = { id -> nav.navigate("questHistory/$id") },
                    onBack = { nav.popBackStack() },
                )
            }
            composable("edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                EditHabitScreen(onDone = { nav.popBackStack() })
            }
        }
    }
}
