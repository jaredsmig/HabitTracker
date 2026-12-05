package com.breakingbadhabits.app.ui.components

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Pause mode's switch, shared by the Player tab and Settings: pause for today, pause until a
 * date picked from a calendar, or resume. What a pause does to the game lives in core (Pause,
 * Ledger); this only chooses the days.
 *
 * @param pausedUntil the last day of the pause running today, or null when not paused
 * @param onPause pause from today through the given day
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PauseControl(
    pausedUntil: LocalDate?,
    onPause: (LocalDate) -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by remember { mutableStateOf(false) }
    val today = GameClock.today()

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (pausedUntil != null) {
            Text(
                if (pausedUntil == today) "⏸ Paused for today"
                else "⏸ Paused until " + pausedUntil.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                fontWeight = FontWeight.Bold, color = Bbh.Hazmat,
            )
            HintLine("Nothing is judged", "Nothing is judged while paused: no heat, no broken streaks. Quests " +
                "you check off still pay XP.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onResume) { Text("Resume now") }
                OutlinedButton(onClick = { picking = true }) { Text("Change date") }
            }
        } else {
            HintLine("Sick or travelling? Pause.", "Pause, and nothing is judged: no heat, no broken streaks. " +
                "Quests you check off still pay XP.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onPause(today) }) { Text("Pause today") }
                OutlinedButton(onClick = { picking = true }) { Text("Pause until…") }
            }
        }
    }

    if (picking) {
        // The picker speaks UTC midnights; convert at the edges and nowhere else.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (pausedUntil ?: today.plusDays(2))
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.selectedDateMillis
                        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    // A day already gone can't be paused: ignore it and leave the dialog.
                    if (picked != null && !picked.isBefore(today)) onPause(picked)
                    picking = false
                }) { Text("Pause through this day") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = state)
        }
    }
}
