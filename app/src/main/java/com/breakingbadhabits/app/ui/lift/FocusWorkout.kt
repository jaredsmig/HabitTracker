package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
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
import com.breakingbadhabits.core.SessionExtras
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.launch

/**
 * The workout one set at a time, like Liftoff: swipe between sets, a big ✓, then "How was
 * that?" (Easy, Just right, Hard), then a rest screen that moves on to the next set when it
 * ends. Done and the effort tiles sit in a bar at the bottom, so they never need a scroll.
 * After the last set, an "All sets done" screen leads to Finish.
 */
@Composable
fun FocusWorkout(
    ui: WorkoutUi,
    timer: RestTimer?,
    vm: ActiveWorkoutViewModel,
    onExercise: (Long) -> Unit,
    onAddExercise: () -> Unit,
    onNoReps: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    extras: SessionExtras? = null,
) {
    val pages = ui.blocks.flatMap { b -> b.rows.map { b to it } }
    if (pages.isEmpty()) return
    val firstOpen = pages.indexOfFirst { !it.second.set.done }.let { if (it < 0) pages.lastIndex else it }
    // Back from a break with the last ticked set not yet rated: open there, so the rating isn't skipped.
    val allTicked = pages.all { it.second.set.done }
    val unrated = (if (allTicked) pages.indexOfLast { it.second.kind.working } else firstOpen - 1).takeIf { i ->
        i >= 0 && pages[i].second.let { it.set.done && it.set.rir == null && it.kind.working }
    }
    val pager = rememberPagerState(initialPage = unrated ?: firstOpen) { pages.size }
    val scope = rememberCoroutineScope()
    // The set to go to after a rating (or Skip). The pager moves there at once, under the rest
    // screen, so when the rest ends or is skipped the next set is already showing.
    // Back mid-rest (or a set ticked in the drawer): the rest screen shows again.
    // Held as the set's id, so removing or adding sets meanwhile can't point it at another set.
    var restingId by remember {
        mutableStateOf(if (timer != null && unrated == null) pages[firstOpen].second.set.takeIf { !it.done }?.id else null)
    }
    val resting: Int? = restingId?.let { id -> pages.indexOfFirst { it.second.set.id == id }.takeIf { it >= 0 } }
    var drawer by remember { mutableStateOf(false) }
    val allDone = pages.all { it.second.set.done }
    // Shown once the last set is rated (or when coming back to a workout with every set ticked).
    var wrapUp by remember { mutableStateOf(allDone && unrated == null) }
    // A set added after All done (or an unticked one) reopens the workout.
    LaunchedEffect(allDone) {
        if (!allDone && wrapUp) {
            wrapUp = false
            // Straight to the new exercise's first set.
            pages.indexOfFirst { !it.second.set.done }.takeIf { it >= 0 }?.let { pager.animateScrollToPage(it) }
        }
    }

    fun nextOpen(from: Int): Int? =
        pages.indices.firstOrNull { it > from && !pages[it].second.set.done }
            ?: pages.indices.firstOrNull { !pages[it].second.set.done }

    fun onRated() {
        val target = nextOpen(pager.currentPage)
        if (target == null) {
            wrapUp = true
            return
        }
        // No rest running (it already ran out): just move on.
        restingId = if (timer != null) pages[target].second.set.id else null
        scope.launch { pager.animateScrollToPage(target) }
    }

    fun jumpTo(index: Int) {
        restingId = null
        drawer = false
        wrapUp = false
        scope.launch { pager.animateScrollToPage(index) }
    }

    // The rest is over (it ran out, or Skip rest): drop the rest screen.
    LaunchedEffect(timer) { if (timer == null) restingId = null }

    val done = pages.count { it.second.set.done }
    Column(modifier.fillMaxSize()) {
        if (playful) {
            WorkoutProgress(done, pages.size, Modifier.padding(horizontal = Space.screen, vertical = Space.xs))
        }
        Box(Modifier.weight(1f)) {
            // The warm-up comes first, until a set is ticked or it's marked done (once per workout).
            val workoutId = ui.workout?.id
            var warmedUp by remember(workoutId) { mutableStateOf(workoutId in WarmUpSeen.ids) }
            val warming = extras != null && !warmedUp && pages.none { it.second.set.done }
            // Under a cover, the set is hidden from TalkBack and Switch Access too.
            val covered = (timer != null && resting != null) || (wrapUp && allDone) || warming
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().then(if (covered) Modifier.clearAndSetSemantics {} else Modifier),
                contentPadding = PaddingValues(horizontal = Space.screen),
                pageSpacing = Space.md,
                key = { pages[it].second.set.id },
            ) { i ->
                val (block, row) = pages[i]
                SetPage(block, row, vm, onExercise, onNoReps, onRated = ::onRated)
            }
            val t = timer
            val next = resting
            // The covers take every touch, so nothing reaches the set hidden under them.
            val cover = Modifier.fillMaxSize().background(Bbh.Background)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            if (warming && extras != null) {
                WarmUpScreen(extras.warmUp, cover) {
                    workoutId?.let { WarmUpSeen.ids += it }
                    warmedUp = true
                }
            } else if (t != null && next != null) {
                RestScreen(t, pages.getOrNull(next), vm, cover)
            } else if (wrapUp && allDone) {
                AllDone(
                    sets = done, volume = ui.volume, extras = extras,
                    onFinish = onFinish, onAdd = onAddExercise,
                    onReview = { wrapUp = false },
                    modifier = cover,
                )
            }
        }
        // The drawer handle: tap it or pull it up for the whole workout as a list.
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg))
                .background(Bbh.Surface2)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dy -> if (dy < -8f) drawer = true }
                }
                .clickable(onClickLabel = "Show the whole workout") { drawer = true }
                .padding(horizontal = Space.screen, vertical = Space.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Bbh.Muted))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ui.workout?.let { ElapsedText(it.startedAt, BbhType.BodySmall.copy(fontWeight = FontWeight.Bold), color = Bbh.Text) }
                Text("  ·  $done of ${pages.size} sets ▴", Modifier.weight(1f),
                    style = BbhType.BodySmall, color = Bbh.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val t = timer
                if (t != null && resting == null) {
                    // A rest still running with its screen closed: show it here, with a way to end it.
                    val now = rememberNow(500)
                    TextButton(onClick = vm::skipRest) {
                        Text("Rest ${Lifting.formatDuration(t.remainingMillis(now) + 999)} · Skip", color = LiftColors.Easy)
                    }
                } else {
                    TextButton(onClick = onAddExercise) { Text("+ Exercise") }
                }
            }
        }
    }

    if (drawer) {
        WorkoutDrawer(
            ui = ui, vm = vm, onExercise = onExercise, onNoReps = onNoReps,
            current = pages.getOrNull(pager.currentPage)?.second?.set?.id,
            onJump = { id -> pages.indexOfFirst { it.second.set.id == id }.takeIf { it >= 0 }?.let(::jumpTo) },
            onDismiss = { drawer = false },
        )
    }
}

/** Workouts whose warm-up was marked done, while the app runs (nothing is stored). */
internal object WarmUpSeen {
    val ids = mutableSetOf<Long>()
}

/** Before the first set: the day's warm-up, tick each move, then on to the lifts. */
@Composable
private fun WarmUpScreen(moves: List<String>, modifier: Modifier, onDone: () -> Unit) {
    var ticked by remember { mutableStateOf(setOf<Int>()) }
    Column(modifier.padding(horizontal = Space.screen)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Text("Warm-up", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Bbh.Text)
            Text("About 5 minutes. Tap each one as you go.", style = BbhType.Body, color = Bbh.Muted)
            moves.forEachIndexed { i, m ->
                val on = i in ticked
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(Radius.md))
                        .background(if (on) LiftColors.Go.copy(alpha = 0.18f) else Bbh.Surface2)
                        .clickable(onClickLabel = if (on) "Untick" else "Done") { ticked = if (on) ticked - i else ticked + i }
                        .padding(horizontal = Space.md, vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(if (on) LiftColors.Go else Bbh.Surface3),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Text("✓", color = LiftColors.Ink, fontWeight = FontWeight.Black) }
                    Text(m, style = BbhType.Body, color = if (on) Bbh.Muted else Bbh.Text)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical = Space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            if (playful) {
                ChunkyButton(onDone, Modifier.fillMaxWidth(), height = 60.dp) { ChunkyLabel("Start lifting", size = 20.sp) }
            } else {
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Start lifting", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
            TextButton(onClick = onDone, modifier = Modifier.height(48.dp)) { Text("Skip warm-up", color = Bbh.Muted) }
        }
    }
}

/** After the last set: the one celebration of the workout, and the way out. */
@Composable
private fun AllDone(
    sets: Int, volume: Double, onFinish: () -> Unit, onAdd: () -> Unit, onReview: () -> Unit, modifier: Modifier,
    extras: SessionExtras? = null,
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.screen, vertical = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(96.dp).clip(CircleShape).background(LiftColors.Go),
            contentAlignment = Alignment.Center,
        ) { Text("✓", color = LiftColors.Ink, fontSize = 52.sp, fontWeight = FontWeight.Black) }
        Text("All sets done!", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Bbh.Text)
        Text(
            "$sets sets" + if (volume > 0) "  ·  ${volumeText(volume)} lifted" else "",
            style = BbhType.Body, color = Bbh.Muted,
        )
        // The plan's finisher and cool-down, before Finish.
        extras?.let { x ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Bbh.Surface2).padding(Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Text("Before you finish", style = BbhType.Title.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text)
                Text("Cardio: ${x.cardio}", style = BbhType.Body, color = Bbh.Text)
                Text("Cool-down: ${x.stretch}", style = BbhType.Body, color = Bbh.Text)
            }
        }
        if (playful) {
            ChunkyButton(onFinish, Modifier.fillMaxWidth(), height = 64.dp) { ChunkyLabel("Finish workout", size = 22.sp) }
        } else {
            Button(onClick = onFinish, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Finish workout", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
            TextButton(onClick = onAdd, modifier = Modifier.height(48.dp)) { Text("+ Add an exercise") }
            TextButton(onClick = onReview, modifier = Modifier.height(48.dp)) { Text("Look over sets", color = Bbh.Muted) }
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
    val context = LocalContext.current
    // A lift with weights but none set yet ("pick a weight"): no ticking it at 0 lb.
    val needsWeight = block.exercise?.equipment.let { it != null && it != Equipment.BODYWEIGHT } &&
        s.weight <= 0 && (row.weightHint ?: 0.0) <= 0
    val tick: () -> Unit = {
        if (needsWeight) {
            Toast.makeText(context, "Set the weight first: tap + or the number", Toast.LENGTH_SHORT).show()
        } else if (!vm.toggleDone(row, block)) {
            onNoReps()
        }
    }
    // Tapping the rating already picked keeps it (the drawer can change it).
    val pick: (Effort) -> Unit = { e ->
        if (Effort.of(s.rir) != e) vm.rate(row, block, e)
        onRated()
    }
    var howTo by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf(false) }
    if (swapping) SwapFlow(block, vm) { swapping = false }
    if (howTo) HowToSheet(block.exerciseId, block.exercise?.name ?: "Exercise", block.exercise?.equipment) { howTo = false }
    Column(Modifier.fillMaxSize()) {
        // What to do: scrolls if a small phone needs it. The buttons below never move.
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = Space.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            // The picture until the set is ticked; after that the rating needs the room.
            if (!s.done) {
                DemoPair(
                    block.exerciseId, block.exercise?.equipment, height = if (playful) 104.dp else 88.dp,
                    modifier = Modifier.clip(RoundedCornerShape(Radius.lg)).clickable(onClickLabel = "How to do it") { howTo = true },
                )
            }
            Text(
                block.exercise?.name ?: "Exercise",
                style = BbhType.ScreenTitle.copy(fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 28.sp),
                color = Bbh.Text, textAlign = TextAlign.Center, maxLines = 2,
            )
            Text(
                if (row.kind == SetKind.NORMAL) "Set ${row.label} of $working" else row.kind.label,
                style = BbhType.Body, color = Bbh.Muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Pill("How to") { howTo = true }
                Pill("History") { onExercise(block.exerciseId) }
                if (vm.canSwap(block)) Pill("⇄ Swap") { swapping = true }
            }
            row.previous?.let { Text("Last time: ${Lifting.describe(it)}", style = BbhType.Body, color = Bbh.Muted) }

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
        }

        // The action bar: always on screen, under the thumb.
        Column(
            Modifier.fillMaxWidth().padding(top = Space.sm, bottom = Space.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            if (!s.done) {
                if (playful) {
                    ChunkyButton(
                        onClick = tick,
                        modifier = Modifier.fillMaxWidth(), height = 64.dp,
                        color = if (needsWeight) Bbh.Surface3 else LiftColors.Go,
                    ) { ChunkyLabel(if (needsWeight) "Set a weight first" else "✓  Done", color = if (needsWeight) Bbh.Text else LiftColors.Ink, size = 22.sp) }
                } else {
                    Box(
                        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(Radius.lg))
                            .background(if (needsWeight) Bbh.Surface3 else Bbh.Success)
                            .clickable(onClickLabel = "Tick set done") { tick() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (needsWeight) Text("Set a weight first", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Bbh.Text)
                        else Icon(Icons.Filled.Check, "Done", tint = Color.Black, modifier = Modifier.size(40.dp))
                    }
                }
            } else {
                if (playful) SetCheer(s.id)
                Text("How was that?", style = BbhType.Title.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text)
                if (playful) {
                    EffortTiles(Effort.of(s.rir), onPick = pick)
                } else {
                    EffortRow(Effort.of(s.rir), onPick = pick, big = true)
                }
                // Skip and Untick at opposite ends, so a slip can't untick the set.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { vm.toggleDone(row, block) }, modifier = Modifier.height(48.dp)) {
                        Text("Undo tick", color = Bbh.Muted)
                    }
                    TextButton(onClick = onRated, modifier = Modifier.height(48.dp)) { Text(if (s.rir != null) "Next set" else "Skip rating") }
                }
            }
        }
    }
}

/** A small rounded choice under the exercise name. */
@Composable
private fun Pill(label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(48.dp).clip(CircleShape).background(Bbh.Surface2).clickable(onClick = onClick)
            .padding(horizontal = Space.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = BbhType.BodySmall.copy(fontWeight = FontWeight.Bold), color = Bbh.Text, maxLines = 1)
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
        if (playful) ChunkyStep("−", enabled, onMinus) else RoundStep("−", enabled, onMinus)
        Column(
            Modifier.widthIn(min = 120.dp).clip(RoundedCornerShape(Radius.md))
                .clickable(enabled = enabled, onClickLabel = "Type $unit") { typing = true },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, fontSize = if (playful) 52.sp else 46.sp, lineHeight = if (playful) 56.sp else 50.sp, fontWeight = if (playful) FontWeight.Black else FontWeight.Bold, color = if (faint) Bbh.Muted else Bbh.Text)
            Text(unit, style = BbhType.Caption, color = Bbh.Muted)
        }
        if (playful) ChunkyStep("+", enabled, onPlus) else RoundStep("+", enabled, onPlus)
    }
    if (typing) {
        var text by remember { mutableStateOf(if (faint) "" else value) }
        AlertDialog(
            onDismissRequest = { typing = false },
            title = { Text(if (decimal) "Weight ($unit)" else "Reps") },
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
    if (playful) {
        PlayfulRest(timer, upNext, vm, modifier)
        return
    }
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

/** The playful rest: a ring that empties, chunky ±15 and Skip, and the next set with its picture. */
@Composable
private fun PlayfulRest(timer: RestTimer, upNext: Pair<ExerciseBlock, SetRow>?, vm: ActiveWorkoutViewModel, modifier: Modifier) {
    val now = rememberNow(200)
    val left = timer.remainingMillis(now)
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.lg, Alignment.CenterVertically),
    ) {
        RestRing(left.toFloat() / timer.totalMillis.coerceAtLeast(1), Modifier.size(220.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Rest", style = BbhType.Label, color = Bbh.Muted)
                Text(Lifting.formatDuration(left + 999), fontSize = 56.sp, fontWeight = FontWeight.Black, color = Bbh.Text)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            ChunkyButton({ vm.adjustRest(-15) }, Modifier.width(76.dp), color = Bbh.Surface3, height = 48.dp, depth = 4.dp) {
                ChunkyLabel("−15", color = Bbh.Text, size = 16.sp)
            }
            ChunkyButton({ vm.adjustRest(15) }, Modifier.width(76.dp), color = Bbh.Surface3, height = 48.dp, depth = 4.dp) {
                ChunkyLabel("+15", color = Bbh.Text, size = 16.sp)
            }
            ChunkyButton(vm::skipRest, Modifier.width(140.dp), color = LiftColors.Easy, height = 48.dp, depth = 4.dp) {
                ChunkyLabel("Skip rest", size = 16.sp)
            }
        }
        upNext?.let { (block, row) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(Bbh.Surface2).padding(Space.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                DemoThumb(block.exerciseId, block.exercise?.equipment, size = 56.dp)
                Column(Modifier.weight(1f)) {
                    Text("Up next", style = BbhType.Caption, color = Bbh.Muted)
                    Text(block.exercise?.name ?: "Exercise", style = BbhType.Title.copy(fontWeight = FontWeight.ExtraBold), color = Bbh.Text)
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
    }
}
