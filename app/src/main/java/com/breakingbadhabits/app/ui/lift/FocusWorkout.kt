package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.components.MeterBar
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Effort
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.Lifting
import com.breakingbadhabits.core.RestTimer
import com.breakingbadhabits.core.SetKind

/**
 * The workout one set at a time, like Liftoff: swipe between sets, a big ✓, then "How was
 * that?" (Easy, Right, Hard), then a rest screen that moves on to the next set when it ends.
 * A look choice: "List" in the header switches to the set table.
 */
@Composable
fun FocusWorkout(
    ui: WorkoutUi,
    timer: RestTimer?,
    vm: ActiveWorkoutViewModel,
    onExercise: (Long) -> Unit,
    onAddExercise: () -> Unit,
    onNoReps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = ui.blocks.flatMap { b -> b.rows.map { b to it } }
    if (pages.isEmpty()) return
    val firstOpen = pages.indexOfFirst { !it.second.set.done }.let { if (it < 0) pages.lastIndex else it }
    val pager = rememberPagerState(initialPage = firstOpen) { pages.size }
    // Set after a rating (or Skip): once the rest is over, go to the next set not done.
    var advance by remember { mutableStateOf(false) }

    fun nextOpen(from: Int): Int? =
        pages.indices.firstOrNull { it > from && !pages[it].second.set.done }
            ?: pages.indices.firstOrNull { !pages[it].second.set.done }

    LaunchedEffect(advance, timer == null) {
        if (advance && timer == null) {
            advance = false
            nextOpen(pager.currentPage)?.let { pager.animateScrollToPage(it) }
        }
    }

    Column(modifier.fillMaxSize()) {
        val t = timer
        if (advance && t != null) {
            RestScreen(t, nextOpen(pager.currentPage)?.let { pages[it] }, vm, Modifier.weight(1f))
        } else {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = Space.screen),
                pageSpacing = Space.md,
                key = { pages[it].second.set.id },
            ) { i ->
                val (block, row) = pages[i]
                SetPage(block, row, vm, onExercise, onNoReps, onRated = { advance = true })
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.screen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val done = pages.count { it.second.set.done }
            Text("$done of ${pages.size} sets done · swipe for others", Modifier.weight(1f),
                style = BbhType.Caption, color = Bbh.Muted)
            TextButton(onClick = onAddExercise) { Text("+ Exercise") }
        }
    }
}

@Composable
private fun SetPage(
    block: ExerciseBlock,
    row: SetRow,
    vm: ActiveWorkoutViewModel,
    onExercise: (Long) -> Unit,
    onNoReps: () -> Unit,
    onRated: () -> Unit,
) {
    val s = row.set
    val working = block.rows.count { it.kind == SetKind.NORMAL }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(
            block.exercise?.name ?: "Exercise",
            Modifier.clickable { onExercise(block.exerciseId) },
            style = BbhType.ScreenTitle, color = Bbh.Primary, textAlign = TextAlign.Center,
        )
        Text(
            if (row.kind == SetKind.NORMAL) "Set ${row.label} of $working" else row.kind.label,
            style = BbhType.Label, color = Bbh.Muted,
        )
        row.previous?.let { Text("Last time: ${Lifting.describe(it)}", style = BbhType.Caption, color = Bbh.Muted) }

        val bodyweight = block.exercise?.equipment == Equipment.BODYWEIGHT && s.weight <= 0
        if (!bodyweight) {
            val shown = s.weight.takeIf { it > 0 } ?: row.weightHint
            BigNumber(
                value = shown?.let { Lifting.formatWeight(it) } ?: "0",
                unit = if (block.perDumbbell) "lb each" else "lb",
                faint = s.weight <= 0,
                enabled = !s.done,
                onMinus = { vm.stepOwned(row, block, up = false) },
                onPlus = { vm.stepOwned(row, block, up = true) },
                onType = { vm.typeWeight(row, it) },
                decimal = true,
            )
        }
        BigNumber(
            value = (s.reps.takeIf { it > 0 } ?: row.repsHint ?: 0).toString(),
            unit = "reps",
            faint = s.reps <= 0,
            enabled = !s.done,
            onMinus = { vm.stepReps(row, -1) },
            onPlus = { vm.stepReps(row, 1) },
            onType = { vm.typeReps(row, it) },
            decimal = false,
        )

        if (!s.done) {
            Box(
                Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(Radius.lg)).background(Bbh.Success)
                    .clickable(onClickLabel = "Tick set done") { if (!vm.toggleDone(row, block)) onNoReps() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, "Done", tint = Color.Black, modifier = Modifier.size(40.dp))
            }
        } else {
            Text("How was that?", style = BbhType.Title, color = Bbh.Text)
            EffortRow(Effort.of(s.rir), onPick = { vm.rate(row, block, it); onRated() }, big = true)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                TextButton(onClick = onRated) { Text("Skip") }
                TextButton(onClick = { vm.toggleDone(row, block) }) { Text("Untick", color = Bbh.Muted) }
            }
        }
    }
}

/** A big number with − and + on either side. Tap the number to type one. */
@Composable
private fun BigNumber(
    value: String, unit: String, faint: Boolean, enabled: Boolean,
    onMinus: () -> Unit, onPlus: () -> Unit, onType: (String) -> Unit, decimal: Boolean,
) {
    var typing by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        RoundStep("−", enabled, onMinus)
        Column(
            Modifier.widthIn(min = 120.dp).clip(RoundedCornerShape(Radius.md))
                .clickable(enabled = enabled, onClickLabel = "Type $unit") { typing = true },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, fontSize = 48.sp, fontWeight = FontWeight.Bold, color = if (faint) Bbh.Muted else Bbh.Text)
            Text(unit, style = BbhType.Caption, color = Bbh.Muted)
        }
        RoundStep("+", enabled, onPlus)
    }
    if (typing) {
        var text by remember { mutableStateOf(if (faint) "" else value) }
        AlertDialog(
            onDismissRequest = { typing = false },
            title = { Text(unit.replaceFirstChar { it.uppercase() }) },
            text = {
                OutlinedTextField(
                    text, { t -> text = t.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.take(6) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
                )
            },
            confirmButton = { TextButton(onClick = { onType(text); typing = false }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { typing = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}

@Composable
private fun RoundStep(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(if (enabled) Bbh.Surface3 else Bbh.Surface2)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = if (enabled) Bbh.Text else Bbh.Muted)
    }
}

/** Between sets: a big countdown, ±15 s, Skip, and what's next. Ends by itself. */
@Composable
private fun RestScreen(timer: RestTimer, upNext: Pair<ExerciseBlock, SetRow>?, vm: ActiveWorkoutViewModel, modifier: Modifier) {
    val now = rememberNow(200)
    val left = timer.remainingMillis(now)
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
    ) {
        Text("Rest", style = BbhType.Label, color = Bbh.Primary)
        Text(Lifting.formatDuration(left + 999), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Bbh.Text)
        MeterBar(left.toFloat() / timer.totalMillis.coerceAtLeast(1), color = Bbh.Primary, height = 8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            StepButton("−15", { vm.adjustRest(-15) }, Modifier.width(72.dp))
            StepButton("+15", { vm.adjustRest(15) }, Modifier.width(72.dp))
            Button(onClick = vm::skipRest, modifier = Modifier.height(48.dp)) { Text("Skip rest") }
        }
        upNext?.let { (block, row) ->
            Text("Up next", style = BbhType.Caption, color = Bbh.Muted)
            Text(block.exercise?.name ?: "Exercise", style = BbhType.Title, color = Bbh.Text, textAlign = TextAlign.Center)
            val w = row.set.weight.takeIf { it > 0 } ?: row.weightHint
            val reps = row.set.reps.takeIf { it > 0 } ?: row.repsHint
            val each = if (block.perDumbbell) " each" else ""
            Text(
                listOfNotNull(w?.let { "${Lifting.formatWeight(it)} lb$each" }, reps?.let { "$it reps" }).joinToString(" × "),
                style = BbhType.Body, color = Bbh.Muted,
            )
        }
    }
}
