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
import com.breakingbadhabits.app.ui.theme.PanelFrame
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.RowDensity
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.theme.paletteFor

/**
 * Look: theme, row density, card frames, the calorie ring and the XP popup style. Look-only; nothing in the game
 * depends on any of them, and every choice applies at once.
 */
@Composable
fun LookSection(vm: SettingsViewModel) {
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    val calorieRing by vm.calorieRing.collectAsStateWithLifecycle()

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

    SystemPanel(Modifier.fillMaxWidth(), title = "ROW DENSITY") {
        RowDensity.entries.forEach { d ->
            OptionRow(d.label, d.blurb, selected = Bbh.density == d, onClick = { vm.setRowDensity(d) })
        }
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "CARD FRAMES") {
        PanelFrame.entries.forEach { f ->
            OptionRow(f.label, f.blurb, selected = Bbh.frame == f, onClick = { vm.setPanelFrame(f) })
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
