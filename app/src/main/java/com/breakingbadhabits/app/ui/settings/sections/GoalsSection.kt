package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.settings.TargetStyle
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.theme.Bbh

/** Goals & targets: the daily targets measured by the phone, and how Today draws them. */
@Composable
fun GoalsSection(vm: SettingsViewModel) {
    val targets by vm.targets.collectAsStateWithLifecycle()
    val targetStyle by vm.targetStyle.collectAsStateWithLifecycle()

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
                // Holds its own text while you type, so "1", "10", "100" are all typable. Keyed on the
                // goal too: the targets start as the defaults until the saved ones load, and keying
                // on the kind alone kept showing the default.
                var text by remember(t.kind, t.goal) { mutableStateOf(t.goal.toString()) }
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
}
