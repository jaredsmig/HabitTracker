package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.ui.components.GameGuideDialog
import com.breakingbadhabits.app.ui.components.PauseControl
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.core.HeatLevel
import com.breakingbadhabits.core.PenaltyRules
import com.breakingbadhabits.core.PenaltyStyle

/** Game rules: how hard a miss lands, pausing, and the guide to how it all works. */
@Composable
fun GameRulesSection(vm: SettingsViewModel) {
    val penaltyStyle by vm.penaltyStyle.collectAsStateWithLifecycle()
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }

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

    SystemPanel(Modifier.fillMaxWidth(), title = "HOW IT WORKS") {
        Text("XP, levels, heat, shields and streaks, explained in one page.", color = Bbh.TextDim, fontSize = 12.sp)
        OutlinedButton(onClick = { guide = true }) { Text("How the game works") }
    }

    if (guide) GameGuideDialog(rules = PenaltyRules.of(penaltyStyle), onDismiss = { guide = false })
}
