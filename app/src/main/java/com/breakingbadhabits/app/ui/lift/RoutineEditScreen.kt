package com.breakingbadhabits.app.ui.lift

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.breakingbadhabits.app.data.db.RoutineExerciseEntity
import com.breakingbadhabits.app.data.lift.DEFAULT_REST_SECONDS
import com.breakingbadhabits.app.data.lift.LiftExercise
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.Stepper
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Equipment
import com.breakingbadhabits.core.MuscleGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import javax.inject.Inject

/** One exercise in the routine being edited. [key] is only for the list, so a lift can appear twice. */
data class DraftItem(val key: Long, val exerciseId: Long, val sets: Int = 3, val reps: Int = 10, val rest: Int = DEFAULT_REST_SECONDS)

data class RoutineDraft(
    val loaded: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val items: List<DraftItem> = emptyList(),
) {
    val valid: Boolean get() = name.isNotBlank()
}

@HiltViewModel
class RoutineEditViewModel @Inject constructor(
    private val repo: LiftRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val id: Long = handle.get<Long>("id") ?: 0L
    private var nextKey = 1L
    private val _draft = MutableStateFlow(RoutineDraft(loaded = id == 0L))
    val draft: StateFlow<RoutineDraft> = _draft.asStateFlow()

    val exercises: StateFlow<List<LiftExercise>> =
        repo.exercises.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val exerciseById: StateFlow<Map<Long, LiftExercise>> =
        repo.exercises.map { list -> list.associateBy { it.id } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        viewModelScope.launch {
            repo.ensureLibrary()
            if (id != 0L) {
                val r = repo.routine(id)
                _draft.value = if (r == null) RoutineDraft(loaded = true) else RoutineDraft(
                    loaded = true, id = r.id, name = r.name,
                    items = r.items.map { DraftItem(nextKey++, it.exerciseId, it.targetSets, it.targetReps, it.restSeconds) },
                )
            }
        }
    }

    fun rename(name: String) = _draft.update { it.copy(name = name.take(40)) }

    fun add(exerciseId: Long) = _draft.update { it.copy(items = it.items + DraftItem(nextKey++, exerciseId)) }

    fun change(key: Long, change: (DraftItem) -> DraftItem) =
        _draft.update { d -> d.copy(items = d.items.map { if (it.key == key) change(it) else it }) }

    fun remove(key: Long) = _draft.update { d -> d.copy(items = d.items.filter { it.key != key }) }

    fun move(fromKey: Any, toKey: Any) = _draft.update { d ->
        val f = d.items.indexOfFirst { it.key == fromKey }
        val t = d.items.indexOfFirst { it.key == toKey }
        if (f < 0 || t < 0) d else d.copy(items = d.items.toMutableList().apply { add(t, removeAt(f)) })
    }

    fun createExercise(name: String, muscle: MuscleGroup, equipment: Equipment) {
        viewModelScope.launch { add(repo.addCustomExercise(name, muscle, equipment)) }
    }

    fun save(onDone: () -> Unit) {
        val d = _draft.value
        if (!d.valid) return
        viewModelScope.launch {
            repo.saveRoutine(d.id, d.name, d.items.map {
                RoutineExerciseEntity(routineId = d.id, position = 0, exerciseId = it.exerciseId,
                    targetSets = it.sets, targetReps = it.reps, restSeconds = it.rest)
            })
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val d = _draft.value
        if (d.id == 0L) return onDone()
        viewModelScope.launch {
            repo.deleteRoutine(d.id)
            onDone()
        }
    }
}

/** Make or change a routine: its name, its exercises in order (drag to reorder), and their targets. */
@Composable
fun RoutineEditScreen(onDone: () -> Unit, vm: RoutineEditViewModel = hiltViewModel()) {
    val d by vm.draft.collectAsStateWithLifecycle()
    val exercises by vm.exercises.collectAsStateWithLifecycle()
    val byId by vm.exerciseById.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (!d.loaded) return

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to -> vm.move(from.key, to.key) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (d.id == 0L) "New routine" else "Edit routine", onBack = onDone) {
            TextButton(onClick = { vm.save(onDone) }, enabled = d.valid) { Text("Save", fontWeight = FontWeight.Bold) }
        }
        LazyColumn(
            Modifier.weight(1f),
            state = listState,
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.stack),
        ) {
            item {
                OutlinedTextField(
                    d.name, vm::rename, label = { Text("Routine name") }, placeholder = { Text("Push day") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            if (d.items.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "🏋️",
                        title = "No exercises yet",
                        body = "Add the lifts for this routine. Set how many sets and reps you aim for, and how long to rest.",
                    )
                }
            }
            items(d.items, key = { it.key }) { item ->
                ReorderableItem(reorderState, key = item.key) { isDragging ->
                    val ex = byId[item.exerciseId]
                    BbhCard(Modifier.fillMaxWidth(), accent = if (isDragging) Bbh.Hazmat else Bbh.Primary) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(width = 32.dp, height = 44.dp).draggableHandle(),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.DragIndicator, "Drag to reorder", tint = Bbh.Muted) }
                            Column(Modifier.weight(1f)) {
                                Text(ex?.name ?: "Exercise", style = BbhType.Title, color = Bbh.Text)
                                if (ex != null) Text(ex.subtitle, style = BbhType.Caption, color = Bbh.Muted)
                            }
                            IconButton(onClick = { vm.remove(item.key) }) { Icon(Icons.Filled.Close, "Remove", tint = Bbh.Muted) }
                        }
                        Stepper("Sets", item.sets,
                            onMinus = { vm.change(item.key) { it.copy(sets = (it.sets - 1).coerceAtLeast(1)) } },
                            onPlus = { vm.change(item.key) { it.copy(sets = (it.sets + 1).coerceAtMost(12)) } })
                        Stepper("Reps", item.reps,
                            onMinus = { vm.change(item.key) { it.copy(reps = (it.reps - 1).coerceAtLeast(1)) } },
                            onPlus = { vm.change(item.key) { it.copy(reps = (it.reps + 1).coerceAtMost(100)) } })
                        Stepper("Rest (seconds)", item.rest,
                            onMinus = { vm.change(item.key) { it.copy(rest = (it.rest - 15).coerceAtLeast(0)) } },
                            onPlus = { vm.change(item.key) { it.copy(rest = (it.rest + 15).coerceAtMost(600)) } })
                    }
                }
            }
            item {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().height(Space.touch)) {
                    Text("+ Add exercise")
                }
            }
            item {
                Button(onClick = { vm.save(onDone) }, enabled = d.valid, modifier = Modifier.fillMaxWidth().height(Space.touch + Space.xs)) {
                    Text(if (d.id == 0L) "Save routine" else "Save")
                }
            }
            if (d.id != 0L) {
                item {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Delete routine", color = Bbh.Danger)
                    }
                }
            }
        }
    }

    if (picking) {
        ExercisePickerDialog(
            exercises = exercises,
            onPick = { vm.add(it.id); picking = false },
            onCreate = { name, m, eq -> vm.createExercise(name, m, eq); picking = false },
            onDismiss = { picking = false },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${d.name}\"?") },
            text = { Text("Workouts you already did from it stay in your history. A quest set to this routine stops completing until you pick another.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onDone) }) { Text("Delete", color = Bbh.Danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}
