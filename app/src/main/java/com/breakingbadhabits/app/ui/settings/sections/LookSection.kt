package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.settings.CalorieRingStyle
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.ui.components.OptionRow
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.theme.AppTheme
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Design
import com.breakingbadhabits.app.ui.theme.PanelFrame
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.RowDensity
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.theme.paletteFor

/**
 * Look: theme, whether Lift shows, Player and Stats as one tab or two, quest order on Today, skipped and snoozed quests on Today, row density, card frames, the calorie ring and the XP popup style. Look-only; nothing in the game
 * depends on any of them, and every choice applies at once.
 */
@Composable
fun LookSection(vm: SettingsViewModel) {
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val calorieRing by vm.calorieRing.collectAsStateWithLifecycle()
    val manualOrder by vm.manualOrder.collectAsStateWithLifecycle()
    val showParked by vm.showParked.collectAsStateWithLifecycle()
    val showNotNeeded by vm.showNotNeeded.collectAsStateWithLifecycle()
    val playerStatsCombined by vm.playerStatsCombined.collectAsStateWithLifecycle()
    val liftOn by vm.liftOn.collectAsStateWithLifecycle()

    SystemPanel(
        Modifier.fillMaxWidth(), title = "DESIGN",
        info = "The overall style: card shapes, headings and type. Each theme's colours work with either.",
    ) {
        Design.entries.forEach { d ->
            OptionRow(d.label, d.blurb, selected = Bbh.design == d, onClick = { vm.setDesign(d) })
        }
    }

    // Always here, so Lift can be brought back. Its look only matters while it shows.
    SystemPanel(
        Modifier.fillMaxWidth(), title = "LIFT TAB",
        info = "The workout log and coach. Off only hides it: your workouts, routines and coach setup are " +
            "kept, and an unfinished workout waits for you. A quest that completes from Lift can't " +
            "see workouts logged in another app. If that app shares with Health Connect, set the quest's " +
            "auto-complete to \"Workout of type…\" and pick Strength training.",
    ) {
        OptionRow("Off", "No Lift tab. Everything in it is kept.", selected = !liftOn, onClick = { vm.setLiftOn(false) })
        OptionRow("On", "Log and plan workouts in this app.", selected = liftOn, onClick = { vm.setLiftOn(true) })
    }

    if (liftOn) {
        SystemPanel(Modifier.fillMaxWidth(), title = "LIFT LOOK", info = "How the Lift tab and its workouts look. Both work the same.") {
            OptionRow("Playful", "Chunky buttons, a cheer for each set, big Easy / Right / Hard", selected = Bbh.liftPlayful, onClick = { vm.setLiftPlayful(true) })
            OptionRow("Simple", "Flat buttons, no cheers", selected = !Bbh.liftPlayful, onClick = { vm.setLiftPlayful(false) })
        }
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "THEME") {
        AppTheme.entries.forEach { theme ->
            val p = paletteFor(theme)
            OptionRow(
                title = theme.label,
                blurb = theme.blurb,
                selected = Bbh.theme == theme,
                onClick = { vm.setTheme(theme) },
                leading = {
                    // The theme's own colours, so you can see it before picking it.
                    Row(
                        Modifier.clip(RoundedCornerShape(Radius.xs)).background(p.background)
                            .border(1.dp, p.outline, RoundedCornerShape(Radius.xs)),
                    ) {
                        listOf(p.surfaceHigh, p.elementGreen, p.crystal).forEach {
                            Box(Modifier.size(width = 12.dp, height = 28.dp).background(it))
                        }
                    }
                },
            )
        }
    }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "QUEST ORDER ON TODAY",
        info = "By usual time: the quests you still have to do are sorted by the time you usually check " +
            "them off (the middle time of your last 30 days, once there are 3). Quests with no times yet " +
            "come next in your own order, and automatic quests go last. Drag a quest on Today and your " +
            "own order is kept from then on. Pick another order with Sort above the list on Today: " +
            "usual time, my order, longest streak or A–Z.",
    ) {
        if (manualOrder) {
            Text("Your own order: the one you dragged on Today.", style = BbhType.Body)
            OutlinedButton(onClick = vm::resetOrder) { Text("Reset to usual-time order") }
        } else {
            Text("Pick the order with Sort above the list on Today. Drag a quest to set your own.", style = BbhType.Body)
        }
    }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "PLAYER AND STATS",
        info = "Combined puts a short player summary on top of Stats' calendar and charts, in one " +
            "Player tab. Tap the summary for everything the old Player tab showed: XP, heat and the ladder.",
    ) {
        OptionRow("Separate", "Two tabs: Player and Stats.",
            selected = !playerStatsCombined, onClick = { vm.setPlayerStatsCombined(false) })
        OptionRow("Combined", "One Player tab: you on top, your charts below.",
            selected = playerStatsCombined, onClick = { vm.setPlayerStatsCombined(true) })
    }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "SKIPPED & SNOOZED ON TODAY",
        info = "Quests you skipped, snoozed or moved to tomorrow. Tucked away, they're counted in the " +
            "row at the end of Today's list; tap it to show them. Shown, they sit after the quests " +
            "still to do. Done quests have their own switch: the eye button on Today.",
    ) {
        OptionRow("Tuck away", "Only what's left to do, plus done if you show it.",
            selected = !showParked, onClick = { vm.setShowParked(false) })
        OptionRow("Show", "Skipped and snoozed quests stay on the list.",
            selected = showParked, onClick = { vm.setShowParked(true) })
    }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "NOT NEEDED ON TODAY",
        info = "Quests that read as done but needed nothing from you today, like a weekly reconcile " +
            "already done earlier in the week. They're kept apart from what you did. Tucked away, " +
            "they're counted in the row at the end of Today's list; tap it to show them.",
    ) {
        OptionRow("Tuck away", "Only what you did shows as done.",
            selected = !showNotNeeded, onClick = { vm.setShowNotNeeded(false) })
        OptionRow("Show", "Not-needed quests stay at the end of the list.",
            selected = showNotNeeded, onClick = { vm.setShowNotNeeded(true) })
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "ROW DENSITY") {
        RowDensity.entries.forEach { d ->
            OptionRow(d.label, d.blurb, selected = Bbh.density == d, onClick = { vm.setRowDensity(d) })
        }
    }

    // Fresh cards have no frame, so the switch only matters under Classic.
    if (!Bbh.fresh) {
        SystemPanel(Modifier.fillMaxWidth(), title = "CARD FRAMES") {
            PanelFrame.entries.forEach { f ->
                OptionRow(f.label, f.blurb, selected = Bbh.frame == f, onClick = { vm.setPanelFrame(f) })
            }
        }
    }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "CALORIE RING",
        info = "Budget starts full and drains as you eat. Either way, going over the limit shows a red warning on Today.",
    ) {
        CalorieRingStyle.entries.forEach { style ->
            OptionRow(style.label, style.blurb, selected = calorieRing == style, onClick = { vm.setCalorieRing(style) })
        }
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "XP POPUPS") {
        PopupStyle.entries.forEach { style ->
            OptionRow(style.label, style.blurb, selected = popupStyle == style, onClick = { vm.setPopupStyle(style) })
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text("Looks only. Nothing here changes the game.", style = BbhType.Caption, color = Bbh.Muted)
    }
}
