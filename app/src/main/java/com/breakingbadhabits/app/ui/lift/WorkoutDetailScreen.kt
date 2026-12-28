package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Radius
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.lift.LiftExercise
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.app.data.lift.WorkoutRecord
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.SectionLabel
import com.breakingbadhabits.app.ui.components.StatTile
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.LiftSet
import com.breakingbadhabits.core.Lifting
import com.breakingbadhabits.core.PrHit
import com.breakingbadhabits.core.PrKind
import com.breakingbadhabits.core.WorkoutSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WorkoutDetailUi(
    val loaded: Boolean = false,
    val record: WorkoutRecord? = null,
    val summary: WorkoutSummary? = null,
    /** Each exercise's sets in the order done, by position. */
    val blocks: List<Pair<Long, List<LiftSet>>> = emptyList(),
    val exercises: Map<Long, LiftExercise> = emptyMap(),
)

@HiltViewModel
class WorkoutDetailViewModel @Inject constructor(
    private val repo: LiftRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val id: Long = handle.get<Long>("id") ?: 0L

    val ui: StateFlow<WorkoutDetailUi> = combine(repo.workouts, repo.exercises) { all, exercises ->
        val record = all.firstOrNull { it.id == id }
        val core = record?.toCore()
        WorkoutDetailUi(
            loaded = true,
            record = record,
            summary = core?.let { w -> Lifting.summary(w, all.filter { it.entity.endedAt != null }.map { it.toCore() }) },
            blocks = core?.sets.orEmpty().groupBy { it.position }.toSortedMap().values
                .map { sets -> sets.first().exerciseId to sets.sortedBy { it.setIndex } },
            exercises = exercises.associateBy { it.id },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutDetailUi())

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.deleteWorkout(id)
            onDone()
        }
    }
}

/**
 * One finished workout. Opened right after Finish ([justFinished]) it leads with the summary:
 * time, volume, sets and any PRs.
 */
@Composable
fun WorkoutDetailScreen(
    justFinished: Boolean,
    onBack: () -> Unit,
    onExercise: (Long) -> Unit,
    vm: WorkoutDetailViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        val record = ui.record
        ScreenHeader(
            record?.entity?.name ?: "Workout", onBack = onBack, edge = 0.dp,
            subtitle = record?.let { workoutDate(it.entity.startedAt) },
        ) {
            if (record != null) {
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete workout", tint = Bbh.Muted) }
            }
        }
        if (!ui.loaded) return@Column
        val summary = ui.summary
        if (record == null || summary == null) {
            Text("This workout no longer exists.", color = Bbh.TextDim)
            return@Column
        }

        if (playful && justFinished) PlayfulFinish(summary.durationMillis, summary.volume, summary.sets, summary.prs.size)
        if (playful && justFinished) {
            summary.prs.forEach { pr ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(LiftColors.Gold.copy(alpha = 0.16f)).padding(Space.md),
                ) { PrLine(pr, ui.exercises[pr.exerciseId]?.name ?: "Exercise") }
            }
            Text("Any quest set to \"Workout logged in Lift\" counts this.", style = BbhType.Caption, color = Bbh.Muted)
        } else SystemPanel(
            Modifier.fillMaxWidth(),
            title = if (justFinished) "WORKOUT COMPLETE" else "SUMMARY",
            accent = if (justFinished) Bbh.Success else Bbh.Crystal,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(Lifting.formatDuration(summary.durationMillis), "Time", Modifier.weight(1f))
                StatTile(volumeText(summary.volume), "Volume", Modifier.weight(1f))
                StatTile("${summary.sets}", "Sets", Modifier.weight(1f))
            }
            if (summary.prs.isEmpty()) {
                Text(
                    if (justFinished) "No new records this time. Every set still counts." else "No records set in this workout.",
                    style = BbhType.BodySmall, color = Bbh.Muted,
                )
            } else {
                Text("🏆 ${summary.prs.size} personal ${if (summary.prs.size == 1) "record" else "records"}",
                    style = BbhType.Title, color = Bbh.Hazmat)
                summary.prs.forEach { pr -> PrLine(pr, ui.exercises[pr.exerciseId]?.name ?: "Exercise") }
            }
            if (justFinished) {
                Text("Any quest set to \"Workout logged in Lift\" counts this.", style = BbhType.Caption, color = Bbh.Muted)
            }
        }

        // Done right under the numbers, not below every exercise.
        if (justFinished) {
            if (playful) {
                ChunkyButton(onBack, Modifier.fillMaxWidth(), height = 60.dp) { ChunkyLabel("Done", size = 20.sp) }
            } else {
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(Space.touch + Space.xs)) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (record.entity.note.isNotBlank()) {
            BbhCard(Modifier.fillMaxWidth()) {
                Text("Notes", style = BbhType.Caption, color = Bbh.Muted)
                Text(record.entity.note, style = BbhType.Body, color = Bbh.Text)
            }
        }

        SectionLabel("Exercises")
        ui.blocks.forEach { (exerciseId, sets) ->
            val ex = ui.exercises[exerciseId]
            BbhCard(Modifier.fillMaxWidth(), onClick = { onExercise(exerciseId) }, spacing = Space.xs) {
                Text(ex?.name ?: "Exercise", style = BbhType.Title, color = Bbh.Primary)
                SetLines(sets)
                Lifting.bestSet(sets)?.let { best ->
                    val e = Lifting.e1rm(best)
                    Text(
                        "Best: ${Lifting.describe(best)}" + if (e > 0) " · est. 1RM ${Lifting.formatWeight(Math.round(e).toDouble())} lb" else "",
                        style = BbhType.Caption, color = Bbh.Muted,
                    )
                }
            }
        }

    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this workout?") },
            text = { Text("Its sets leave your history and records. A quest it completed today won't count it any more.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("Delete", color = Bbh.Danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}

/** The end of a workout in the playful look: one big moment, then the numbers. */
@Composable
private fun PlayfulFinish(millis: Long, volume: Double, sets: Int, prs: Int) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Box(
            Modifier.size(104.dp).clip(CircleShape).background(if (prs > 0) LiftColors.Gold else LiftColors.Go),
            contentAlignment = Alignment.Center,
        ) { Text(if (prs > 0) "🏆" else "✓", fontSize = 52.sp, color = LiftColors.Ink, fontWeight = FontWeight.Black) }
        Text("Workout done!", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Bbh.Text)
        Text(
            when {
                prs == 1 -> "And a new personal record."
                prs > 1 -> "And $prs new personal records."
                else -> "Every set counts. See you next time."
            },
            style = BbhType.Body, color = Bbh.Muted,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Bubble(Lifting.formatDuration(millis), "time", LiftColors.Easy, Modifier.weight(1f))
            Bubble(volumeText(volume), "lifted", LiftColors.Hard, Modifier.weight(1f))
            Bubble("$sets", "sets", LiftColors.Go, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Bubble(value: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(Radius.lg)).background(color.copy(alpha = 0.16f)).padding(vertical = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        Text(label, style = BbhType.Caption, color = Bbh.Muted)
    }
}

/** "1   185 × 5", "W   95 × 10": one line per set. */
@Composable
fun SetLines(sets: List<LiftSet>) {
    var n = 0
    sets.forEach { s ->
        val label = if (s.kind == com.breakingbadhabits.core.SetKind.NORMAL) "${++n}" else s.kind.short
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.width(28.dp), style = BbhType.BodySmall, color = Bbh.Muted, fontWeight = FontWeight.Bold)
            Text(Lifting.describe(s), style = BbhType.Body, color = Bbh.Text)
        }
    }
}

@Composable
private fun PrLine(pr: PrHit, name: String) {
    val what = when (pr.kind) {
        PrKind.HEAVIEST -> "${Lifting.formatWeight(pr.set.weight)} lb (was ${Lifting.formatWeight(pr.previous)})"
        PrKind.BEST_E1RM -> "${Lifting.formatWeight(Math.round(Lifting.e1rm(pr.set)).toDouble())} lb from ${Lifting.describe(pr.set)} " +
            "(was ${Lifting.formatWeight(Math.round(pr.previous).toDouble())})"
        PrKind.MOST_REPS -> "${pr.set.reps} reps" +
            (if (pr.set.weight > 0) " at ${Lifting.formatWeight(pr.set.weight)} lb" else "") + " (was ${pr.previous.toInt()})"
    }
    Column(Modifier.fillMaxWidth()) {
        Text("$name · ${pr.kind.label}", style = BbhType.BodySmall, fontWeight = FontWeight.SemiBold, color = Bbh.Text)
        Text(what, style = BbhType.Caption, color = Bbh.Muted)
    }
}
