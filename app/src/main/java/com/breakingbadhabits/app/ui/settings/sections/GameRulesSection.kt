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
import com.breakingbadhabits.app.ui.components.OptionRow
import com.breakingbadhabits.app.ui.components.PauseControl
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.core.Difficulty

/** Game rules: the difficulty, pausing, and the guide to how it all works. */
@Composable
fun GameRulesSection(vm: SettingsViewModel) {
    val difficulty by vm.difficulty.collectAsStateWithLifecycle()
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }

    SystemPanel(Modifier.fillMaxWidth(), title = "DIFFICULTY") {
        Text("Every tier earns XP the same way. The tier sets what a weak day costs and the ways back. " +
            "Switching re-scores your whole history under the new tier; you can switch back.",
            color = Bbh.TextDim, fontSize = 12.sp)
        Difficulty.entries.forEach { tier ->
            OptionRow(
                title = "${tier.title} (${tier.kind})",
                blurb = tier.blurb,
                selected = difficulty == tier,
                onClick = { vm.setDifficulty(tier) },
            )
        }
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "PAUSE") {
        PauseControl(pausedUntil, onPause = vm::pause, onResume = vm::resume)
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "HOW IT WORKS") {
        Text("XP, levels, heat, shields and streaks, explained in one page.", color = Bbh.TextDim, fontSize = 12.sp)
        OutlinedButton(onClick = { guide = true }) { Text("How the game works") }
    }

    if (guide) GameGuideDialog(rules = difficulty.rules, onDismiss = { guide = false })
}
