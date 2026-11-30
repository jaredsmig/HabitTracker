package com.breakingbadhabits.app.ui.quests

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.QuestGroup
import com.breakingbadhabits.core.QuestGroupKind
import com.breakingbadhabits.core.QuestGroups
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Null until the quests have loaded. */
data class AllQuestsUi(val groups: List<QuestGroup>? = null)

@HiltViewModel
class AllQuestsViewModel @Inject constructor(repo: HabitRepository) : ViewModel() {
    val ui: StateFlow<AllQuestsUi> = repo.state
        .map { AllQuestsUi(QuestGroups.of(it.habits)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AllQuestsUi())
}

/**
 * Every quest, whatever day it is due, grouped by schedule ([QuestGroups]): daily, certain days,
 * N a week, N a month, until done, and archived ones folded away at the bottom. Opened from the
 * list icon at the top of Today. Tapping a quest opens its editor ([onEdit]); + adds one.
 */
@Composable
fun AllQuestsScreen(onBack: () -> Unit, onEdit: (Long) -> Unit, vm: AllQuestsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var archivedOpen by rememberSaveable { mutableStateOf(false) }
    val groups = ui.groups
    val active = groups?.filter { it.kind != QuestGroupKind.ARCHIVED }.orEmpty().sumOf { it.habits.size }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "All quests",
            onBack = onBack,
            subtitle = groups?.let { "$active active · tap one to edit" },
            actions = {
                IconButton(onClick = { onEdit(0) }) { Icon(Icons.Filled.Add, "New quest", tint = Bbh.Primary) }
            },
        )
        when {
            groups == null -> Unit
            groups.isEmpty() -> EmptyState(
                "🧪", "No quests yet", "Tap + to add your first one.", Modifier.padding(Space.screen),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.xl, top = Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.stack),
            ) {
                groups.forEach { group ->
                    item(key = group.kind.name) {
                        if (group.kind == QuestGroupKind.ARCHIVED) {
                            ArchivedGroup(group, archivedOpen, onToggle = { archivedOpen = !archivedOpen }, onEdit = onEdit)
                        } else {
                            SystemPanel(Modifier.fillMaxWidth(), title = "${group.kind.title.uppercase()} · ${group.habits.size}") {
                                group.habits.forEach { QuestLine(it, onEdit) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Archived quests, folded by default: they are kept for their history, not on any day's list. */
@Composable
private fun ArchivedGroup(group: QuestGroup, open: Boolean, onToggle: () -> Unit, onEdit: (Long) -> Unit) {
    SystemPanel(Modifier.fillMaxWidth(), accent = Bbh.Outline) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
                .clickable(onClickLabel = if (open) "Hide archived" else "Show archived", onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("ARCHIVED · ${group.habits.size}", Modifier.weight(1f), style = BbhType.Label, color = Bbh.Muted)
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = Bbh.Muted)
        }
        if (open) group.habits.forEach { QuestLine(it, onEdit) }
    }
}

@Composable
private fun QuestLine(habit: Habit, onEdit: (Long) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
            .clickable(onClickLabel = "Edit quest") { onEdit(habit.id) }
            .padding(vertical = Space.xxs),
    ) {
        Text("${habit.emoji}  ${habit.name}", style = BbhType.BodySmall,
            color = if (habit.archived) Bbh.Muted else Bbh.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(QuestGroups.scheduleLine(habit), style = BbhType.Caption, color = Bbh.Muted)
    }
}
