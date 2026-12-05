package com.breakingbadhabits.app.ui.today

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.components.IconPickerPanel
import com.breakingbadhabits.app.ui.components.IconTile
import com.breakingbadhabits.core.IconCatalog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val chipDate = DateTimeFormatter.ofPattern("EEE, MMM d")

/** "Fri, Dec 18": how a picked due date reads on a chip or a row. */
fun dueDateText(date: LocalDate): String = date.format(chipDate)

/**
 * Quick add: a one-off task in a few taps. A name, an optional due date (Today, Tomorrow, or a
 * picked day — never one in the past), and an icon picked from the name unless you choose one:
 * the other icons that fit sit beside it, and More opens the full picker (search, or your own).
 * Enter or Save adds it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickTaskSheet(
    onSave: (name: String, icon: String, due: LocalDate?) -> Unit,
    onDismiss: () -> Unit,
    yours: List<String> = emptyList(),
) {
    val today = remember { GameClock.today() }
    var name by rememberSaveable { mutableStateOf("") }
    var due by remember { mutableStateOf<LocalDate?>(null) }
    // Follows the name until you pick one yourself.
    var chosenIcon by rememberSaveable { mutableStateOf<String?>(null) }
    var iconsOpen by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val suggestions = remember(name) { IconCatalog.suggest(name) }
    val icon = chosenIcon ?: suggestions.firstOrNull() ?: IconCatalog.DEFAULT
    val focus = remember { FocusRequester() }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun save() {
        if (name.isBlank()) return
        onSave(name, icon, due)
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Bbh.Surface1) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("New task", style = BbhType.Title, color = Bbh.Text)
            // Inside the sheet, so the box is there to take focus: the keyboard comes up with it.
            LaunchedEffect(Unit) {
                withFrameNanos { }
                runCatching { focus.requestFocus() }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("What needs doing?") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tomorrow = today.plusDays(1)
                FilterChip(selected = due == today, onClick = { due = if (due == today) null else today },
                    label = { Text("Today") })
                FilterChip(selected = due == tomorrow, onClick = { due = if (due == tomorrow) null else tomorrow },
                    label = { Text("Tomorrow") })
                val picked = due?.takeIf { it != today && it != tomorrow }
                FilterChip(selected = picked != null, onClick = { picking = true },
                    label = { Text(picked?.let(::dueDateText) ?: "Pick a day…") })
            }
            Text(
                if (due == null) "No due date: it stays on your list, no pressure."
                else "Not done by the end of that day counts as a missed quest, and one more each day after.",
                style = BbhType.Caption, color = Bbh.Muted,
            )
            // The icon follows the name; the others that fit are one tap away, the rest in More.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconTile(icon, selected = true) { iconsOpen = !iconsOpen }
                suggestions.filter { it != icon }.take(3).forEach { other ->
                    IconTile(other, selected = false, size = 40.dp) { chosenIcon = other }
                }
                TextButton(onClick = { iconsOpen = !iconsOpen }) { Text(if (iconsOpen) "Close" else "More icons") }
            }
            if (iconsOpen) {
                IconPickerPanel(current = icon, name = name, yours = yours, gridHeight = 220.dp, onPick = {
                    chosenIcon = it
                    iconsOpen = false
                })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(onClick = { save() }, enabled = name.isNotBlank()) { Text("Save") }
            }
        }
    }

    if (picking) {
        DueDateDialog(initial = due ?: today.plusDays(2), today = today,
            onPick = { due = it; picking = false }, onDismiss = { picking = false })
    }
}

/**
 * A date picker for a due date: today or later only. The picker speaks UTC midnights; convert at
 * the edges and nowhere else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DueDateDialog(initial: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val first = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = maxOf(initial, today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= first
            override fun isSelectableYear(year: Int) = year >= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val picked = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                if (picked != null && !picked.isBefore(today)) onPick(picked) else onDismiss()
            }) { Text("Set due date") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}
