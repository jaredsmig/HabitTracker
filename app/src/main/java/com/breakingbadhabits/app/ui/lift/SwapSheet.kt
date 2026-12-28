package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.LibraryExercise
import com.breakingbadhabits.core.QuickWorkout

/** One suggestion in the swap list, and what the coach would have you do on it. */
data class SwapChoice(val option: QuickWorkout.SwapOption, val target: String)

/**
 * Swap with suggestions: every lift that could stand in, closest first, grouped as closest
 * match, also good and loose fit, each with why it is there, its picture and its weight.
 * [onSearch] adds "Pick any exercise" at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapSheet(
    name: String,
    choices: List<SwapChoice>,
    onPick: (LibraryExercise) -> Unit,
    onDismiss: () -> Unit,
    onSearch: (() -> Unit)? = null,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var howTo by remember { mutableStateOf<LibraryExercise?>(null) }
    howTo?.let { e -> HowToSheet(e.id, e.name, e.equipment) { howTo = null } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Bbh.Surface1) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            item {
                Text("Swap $name", style = BbhType.Title.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text)
                Text(
                    if (choices.isEmpty()) "Nothing in the library fits your gear. Pick any exercise instead."
                    else "${choices.size} lifts fit your gear, closest first. Tap a picture to see how it's done.",
                    style = BbhType.Caption, color = Bbh.Muted,
                )
            }
            QuickWorkout.Fit.entries.forEach { fit ->
                val group = choices.filter { it.option.fit == fit }
                if (group.isEmpty()) return@forEach
                item(key = "head-$fit") {
                    Text(
                        fit.label, Modifier.padding(top = Space.md, bottom = Space.xxs),
                        style = BbhType.Body.copy(fontWeight = FontWeight.ExtraBold),
                        color = when (fit) {
                            QuickWorkout.Fit.CLOSE -> LiftColors.Go
                            QuickWorkout.Fit.GOOD -> LiftColors.Easy
                            QuickWorkout.Fit.LOOSE -> LiftColors.Hard
                        },
                    )
                }
                items(group, key = { it.option.exercise.id }) { c ->
                    val e = c.option.exercise
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(Radius.md))
                            .background(Bbh.Surface2).clickable(onClickLabel = "Swap to ${e.name}") { onPick(e) }
                            .padding(Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        // The picture opens the how-to; the rest of the row swaps.
                        DemoThumb(e.id, e.equipment, size = 52.dp, onClick = { howTo = e })
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = BbhType.Body, fontWeight = FontWeight.Bold, color = Bbh.Text)
                            Text(c.option.reason, style = BbhType.Caption, color = Bbh.Muted)
                            if (c.target.isNotBlank()) Text(c.target, style = BbhType.Caption, color = Bbh.Text)
                        }
                    }
                }
            }
            if (onSearch != null) {
                item {
                    OutlinedButton(onClick = onSearch, modifier = Modifier.fillMaxWidth().padding(top = Space.md)) {
                        Text("Pick any exercise")
                    }
                }
            }
        }
    }
}
