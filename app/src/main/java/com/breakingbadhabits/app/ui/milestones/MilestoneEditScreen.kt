package com.breakingbadhabits.app.ui.milestones

import com.breakingbadhabits.app.util.GameClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.MilestoneRepository
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.components.ScreenHeader
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.Milestone
import com.breakingbadhabits.core.MilestoneMeasure
import com.breakingbadhabits.core.Milestones
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import com.breakingbadhabits.app.ui.components.LabelWithInfo

data class MilestoneForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val emoji: String = "🎯",
    val measure: MilestoneMeasure = MilestoneMeasure.WEIGHT,
    val unit: String = MilestoneMeasure.WEIGHT.defaultUnit,
    val start: String = "",
    val target: String = "",
    val startDate: LocalDate = GameClock.today(),
    val dueDate: LocalDate = GameClock.today().plusDays(30),
    val habitId: Long? = null,
    /** Kept as is for a continued milestone, whose reward is what the first one left unpaid. */
    val fixedReward: Long? = null,
    val extendedFrom: Long? = null,
    /** Quests that a quest-based milestone can count. */
    val quests: List<Habit> = emptyList(),
) {
    /** Totals and quest measures always count up from zero, so there's no start to type. */
    val asksForStart: Boolean get() = measure == MilestoneMeasure.WEIGHT || measure == MilestoneMeasure.MANUAL
    val startValue: Double? get() = if (asksForStart) start.toDoubleOrNull() else 0.0
    val targetValue: Double? get() = target.toDoubleOrNull()
    val reward: Long get() = fixedReward ?: Milestones.payoutFor(startDate, dueDate)

    /** What's wrong, in words, or null when it can be saved. */
    val problem: String?
        get() {
            val s = startValue
            val t = targetValue
            return when {
                name.isBlank() -> "Give it a name."
                measure.needsQuest && habitId == null -> "Pick the quest it counts."
                s == null -> "Enter where you're starting from."
                t == null -> "Enter the target."
                s == t -> "The target has to differ from the start."
                !asksForStart && t <= 0.0 -> "The target has to be above zero."
                !dueDate.isAfter(startDate) -> "The date has to be after the start."
                else -> null
            }
        }
}

@HiltViewModel
class MilestoneEditViewModel @Inject constructor(
    private val repo: HabitRepository,
    private val milestones: MilestoneRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val id: Long = handle.get<Long>("id") ?: 0L
    private val _form = MutableStateFlow(MilestoneForm())
    val form: StateFlow<MilestoneForm> = _form.asStateFlow()

    /** The latest weigh-in, offered as the starting point for a weight milestone. */
    private var latestWeight: Double? = null

    init {
        viewModelScope.launch {
            val game = repo.state.first()
            val quests = game.habits.filter { !it.archived }
            latestWeight = repo.healthDays.first().filter { it.weightLb != null }.maxByOrNull { it.date }?.weightLb
            val existing = if (id != 0L) milestones.byId(id) else null
            _form.value = if (existing != null) {
                MilestoneForm(
                    loaded = true, id = existing.id, name = existing.name, emoji = existing.emoji,
                    measure = existing.measure, unit = existing.unit,
                    start = formatPlain(existing.startValue), target = formatPlain(existing.targetValue),
                    startDate = existing.startDate, dueDate = existing.dueDate, habitId = existing.habitId,
                    fixedReward = existing.rewardXp.takeIf { existing.extendedFrom != null },
                    extendedFrom = existing.extendedFrom, quests = quests,
                )
            } else {
                MilestoneForm(loaded = true, quests = quests, start = latestWeight?.let { w -> formatPlain(w) }.orEmpty())
            }
        }
    }

    fun edit(change: (MilestoneForm) -> MilestoneForm) = _form.update(change)

    /** Switching what it counts resets the unit and, for weight, offers the latest weigh-in. */
    fun setMeasure(measure: MilestoneMeasure) = _form.update {
        it.copy(
            measure = measure,
            unit = measure.defaultUnit,
            start = if (measure == MilestoneMeasure.WEIGHT) latestWeight?.let { w -> formatPlain(w) }.orEmpty() else "",
            habitId = if (measure.needsQuest) it.habitId else null,
        )
    }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (f.problem != null) return
        val milestone = Milestone(
            id = f.id,
            name = f.name.trim(),
            emoji = f.emoji.ifBlank { "🎯" },
            measure = f.measure,
            startValue = f.startValue ?: return,
            targetValue = f.targetValue ?: return,
            startDate = f.startDate,
            dueDate = f.dueDate,
            unit = f.unit.trim(),
            habitId = f.habitId,
            rewardXp = f.reward,
            extendedFrom = f.extendedFrom,
        )
        viewModelScope.launch {
            milestones.save(milestone)
            onDone()
        }
    }

    private companion object {
        /** A number as you'd type it: no thousands separators, no trailing ".0". */
        fun formatPlain(v: Double): String = if (v == Math.floor(v)) v.toLong().toString() else v.toString()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MilestoneEditScreen(onDone: () -> Unit, vm: MilestoneEditViewModel = hiltViewModel()) {
    val f by vm.form.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    if (!f.loaded) return
    val isNew = f.id == 0L

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        ScreenHeader(if (isNew) "New milestone" else "Edit milestone", onBack = onDone, edge = 0.dp)

        SystemPanel(title = "MILESTONE") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(f.emoji, { v -> vm.edit { it.copy(emoji = v.take(4)) } }, label = { Text("Icon") },
                    modifier = Modifier.width(84.dp), singleLine = true)
                OutlinedTextField(f.name, { v -> vm.edit { it.copy(name = v) } }, label = { Text("Name") },
                    modifier = Modifier.weight(1f), singleLine = true)
            }
        }

        SystemPanel(
            title = "WHAT IT COUNTS",
            info = when (f.measure) {
                MilestoneMeasure.WEIGHT -> "Your latest weigh-in from Health Connect. The target can be lower or higher."
                MilestoneMeasure.MANUAL -> "Any number you update yourself: a lift, a balance, pages read."
                MilestoneMeasure.STEPS_TOTAL -> "Steps from Health Connect, added up from today."
                MilestoneMeasure.WORKOUT_MINUTES_TOTAL -> "Workout minutes from Health Connect, added up from today."
                MilestoneMeasure.QUEST_COUNT -> "How many days you complete one quest, counted from today."
                MilestoneMeasure.QUEST_STREAK -> "How many times in a row you complete one quest."
            },
        ) {
            if (isNew) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MilestoneMeasure.entries.forEach { m ->
                        FilterChip(selected = f.measure == m, onClick = { vm.setMeasure(m) }, label = { Text(m.label) })
                    }
                }
            } else {
                Text(f.measure.label, fontWeight = FontWeight.SemiBold)
            }
            if (f.measure.needsQuest) {
                if (isNew) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        f.quests.forEach { q ->
                            FilterChip(selected = f.habitId == q.id, onClick = { vm.edit { it.copy(habitId = q.id) } },
                                label = { Text("${q.emoji} ${q.name}") })
                        }
                    }
                } else {
                    Text(f.quests.firstOrNull { it.id == f.habitId }?.let { "${it.emoji} ${it.name}" } ?: "Quest removed",
                        fontWeight = FontWeight.SemiBold)
                }
            }
            if (f.measure == MilestoneMeasure.MANUAL) {
                OutlinedTextField(f.unit, { v -> vm.edit { it.copy(unit = v.take(12)) } },
                    label = { Text("Unit (optional), e.g. lb, pages") }, singleLine = true)
            }
        }

        SystemPanel(title = "FROM, TO, BY") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (f.asksForStart) {
                    OutlinedTextField(
                        f.start, { v -> vm.edit { it.copy(start = v.filter { c -> c.isDigit() || c == '.' }.take(10)) } },
                        label = { Text("Start") }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                OutlinedTextField(
                    f.target, { v -> vm.edit { it.copy(target = v.filter { c -> c.isDigit() || c == '.' }.take(10)) } },
                    label = { Text("Target") }, singleLine = true, modifier = Modifier.weight(1f),
                    suffix = { if (f.unit.isNotBlank()) Text(f.unit, fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            Text("By ${formatDate(f.dueDate)}", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(14L to "2 weeks", 30L to "1 month", 90L to "3 months", 180L to "6 months").forEach { (days, label) ->
                    FilterChip(
                        selected = f.dueDate == f.startDate.plusDays(days),
                        onClick = { vm.edit { it.copy(dueDate = it.startDate.plusDays(days)) } },
                        label = { Text(label) },
                    )
                }
                OutlinedButton(onClick = { picking = true }) { Text("Pick a date") }
            }
        }

        SystemPanel(title = "REWARD", accent = Bbh.Hazmat) {
            LabelWithInfo(
                "+${"%,d".format(f.reward)} XP and heat wiped to zero",
                (if (f.fixedReward != null) "This continues an earlier milestone, so it's worth what that one left unpaid."
                else "${Milestones.PAYOUT_BASE} XP plus ${Milestones.PAYOUT_PER_DAY} for each day it runs. Longer milestones pay more.") +
                    " Reaching it also wipes your heat to zero.",
                fontWeight = FontWeight.SemiBold, infoTitle = "How the reward is set",
            )
        }

        f.problem?.let { Text(it, color = Bbh.Hazmat, fontSize = 13.sp) }
        Button(onClick = { vm.save(onDone) }, enabled = f.problem == null, modifier = Modifier.fillMaxWidth()) { Text("Save") }
    }

    if (picking) {
        DueDateDialog(
            initial = f.dueDate,
            onDismiss = { picking = false },
            onPick = { date -> picking = false; vm.edit { it.copy(dueDate = date) } },
        )
    }
}
