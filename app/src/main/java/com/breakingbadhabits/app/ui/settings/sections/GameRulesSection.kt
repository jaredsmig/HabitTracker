package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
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
import com.breakingbadhabits.core.DayEnd
import com.breakingbadhabits.core.Difficulty
import com.breakingbadhabits.app.ui.components.InfoTip
import com.breakingbadhabits.core.HeatLevel
import androidx.compose.ui.Alignment

/** Game rules: the difficulty, when the day ends, pausing, and the guide to how it all works. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameRulesSection(vm: SettingsViewModel) {
    val difficulty by vm.difficulty.collectAsStateWithLifecycle()
    val dayEnd by vm.dayEndHour.collectAsStateWithLifecycle()
    val pausedUntil by vm.pausedUntil.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "DIFFICULTY",
        info = "Every tier earns XP the same way. The tier sets what a weak day costs and the ways back. " +
            "Switching re-scores your whole history under the new tier; you can switch back.",
    ) {
        Difficulty.entries.forEach { tier ->
            OptionRow(
                title = "${tier.title} (${tier.kind})",
                blurb = tierLine(tier),
                selected = difficulty == tier,
                onClick = { vm.setDifficulty(tier) },
                info = tier.blurb,
            )
        }
    }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "DAY ENDS AT",
        info = "Until this hour it's still the day before: a check-off, a snack, steps or a workout " +
            "at 1am count for last night, and misses and heat are worked out at this hour, not at midnight.",
    ) {
        Text(
            "Today ends at ${DayEnd.label(dayEnd)}.",
            style = BbhType.BodySmall, color = Bbh.Muted,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayEnd.HOURS.forEach { h ->
                FilterChip(
                    selected = dayEnd == h,
                    onClick = { vm.setDayEndHour(h) },
                    label = { Text(DayEnd.label(h)) },
                )
            }
        }
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "PAUSE") {
        PauseControl(pausedUntil, onPause = vm::pause, onResume = vm::resume)
    }

    SystemPanel(
        Modifier.fillMaxWidth(), title = "HOW IT WORKS",
        info = "XP, levels, heat, shields and streaks, explained in one page.",
    ) {
        OutlinedButton(onClick = { guide = true }) { Text("How the game works") }
    }

    if (guide) GameGuideDialog(rules = difficulty.rules, onDismiss = { guide = false })
}

/**
 * A tier in one short line: its shields and its worst heat tax. Every other number (heat fade, the
 * XP a weak day loses, redemption, missing data) is in the ⓘ, which shows the full [Difficulty.blurb].
 */
private fun tierLine(tier: Difficulty): String {
    val r = tier.rules
    val shields = when {
        !r.shields -> "No shields"
        r.maxShields == 1 -> "1 shield"
        else -> "Up to ${r.maxShields} shields"
    }
    return "$shields · heat tax up to −${r.taxPercent(HeatLevel.WANTED)}%" + if (r.redemption) " · redemption" else ""
}
