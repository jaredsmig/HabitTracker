package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.breakingbadhabits.app.data.lift.LiftExercise
import com.breakingbadhabits.app.ui.components.Chip
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.ExerciseLibrary
import com.breakingbadhabits.core.MuscleGroup

/**
 * The exercise library: a search box, a row of muscle-group chips, and the list. Tapping one
 * calls [onPick]. If nothing fits, "Create …" makes a custom exercise.
 */
@Composable
fun ExerciseList(
    exercises: List<LiftExercise>,
    onPick: (LiftExercise) -> Unit,
    onCreate: ((name: String, muscle: MuscleGroup, equipment: Equipment) -> Unit)?,
    modifier: Modifier = Modifier,
    fits: ((LiftExercise) -> Boolean)? = null,
) {
    var query by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var creating by remember { mutableStateOf(false) }
    // With [fits], the list starts at what your gear allows; "Show all" lifts the filter.
    var mine by remember { mutableStateOf(fits != null) }
    var howTo by remember { mutableStateOf<LiftExercise?>(null) }
    val shown = remember(exercises, query, muscle, mine) {
        val pool = if (mine && fits != null) exercises.filter { it.isCustom || fits(it) } else exercises
        ExerciseLibrary.search(pool, query, muscle) { Triple(it.name, it.muscle, it.equipment) }
    }
    Column(modifier) {
        OutlinedTextField(
            query, { query = it },
            placeholder = { Text("Search exercises") },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = Bbh.Muted) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.screen, vertical = Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.xs + Space.xxs),
        ) {
            if (fits != null) {
                item {
                    FilterChip(selected = mine, onClick = { mine = !mine }, label = { Text(if (mine) "My gear ✓" else "My gear") })
                }
            }
            item {
                FilterChip(selected = muscle == null, onClick = { muscle = null }, label = { Text("All muscles") })
            }
            items(MuscleGroup.entries) { m ->
                FilterChip(selected = muscle == m, onClick = { muscle = if (muscle == m) null else m }, label = { Text(m.label) })
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xl),
        ) {
            if (shown.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "🔎",
                        title = "No match",
                        body = if (mine) "Nothing that fits your gear. Tap My gear to see every lift."
                        else "Nothing in the library fits. Make your own and it's here from now on.",
                    )
                }
            }
            items(shown, key = { it.id }) { ex ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onPick(ex) }.padding(vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    DemoThumb(ex.id, ex.equipment, onClick = if (ex.isCustom) null else ({ howTo = ex }))
                    Column(Modifier.weight(1f)) {
                        Text(ex.name, style = BbhType.Body, fontWeight = FontWeight.SemiBold, color = Bbh.Text)
                        Text(ex.subtitle, style = BbhType.Caption, color = Bbh.Muted)
                    }
                    if (ex.isCustom) Chip("custom", Bbh.Primary)
                }
            }
            if (onCreate != null) {
                item {
                    TextButton(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (query.isBlank()) "+ Create a custom exercise" else "+ Create \"${query.trim()}\"")
                    }
                }
            }
        }
    }
    howTo?.let { e -> HowToSheet(e.id, e.name, e.equipment) { howTo = null } }
    if (creating && onCreate != null) {
        CustomExerciseDialog(
            initialName = query.trim(),
            initialMuscle = muscle,
            onDismiss = { creating = false },
            onCreate = { name, m, eq ->
                creating = false
                onCreate(name, m, eq)
            },
        )
    }
}

/** The library as a full-screen picker over the current page. */
@Composable
fun ExercisePickerDialog(
    exercises: List<LiftExercise>,
    onPick: (LiftExercise) -> Unit,
    onCreate: ((name: String, muscle: MuscleGroup, equipment: Equipment) -> Unit)?,
    onDismiss: () -> Unit,
    fits: ((LiftExercise) -> Boolean)? = null,
    title: String = "Add exercise",
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Bbh.Background) {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(title, onBack = onDismiss)
                ExerciseList(exercises, onPick, onCreate, Modifier.weight(1f), fits = fits)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomExerciseDialog(
    initialName: String,
    initialMuscle: MuscleGroup?,
    onDismiss: () -> Unit,
    onCreate: (String, MuscleGroup, Equipment) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var muscle by remember { mutableStateOf(initialMuscle ?: MuscleGroup.CHEST) }
    var equipment by remember { mutableStateOf(Equipment.DUMBBELL) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New exercise") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Text("Muscle group", style = BbhType.Caption, color = Bbh.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    MuscleGroup.entries.forEach { m ->
                        FilterChip(selected = muscle == m, onClick = { muscle = m }, label = { Text(m.label) })
                    }
                }
                Text("Equipment", style = BbhType.Caption, color = Bbh.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Equipment.entries.forEach { e ->
                        FilterChip(selected = equipment == e, onClick = { equipment = e }, label = { Text(e.label) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.trim(), muscle, equipment) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = Bbh.Surface1,
    )
}
