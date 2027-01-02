package com.breakingbadhabits.app.ui.edit

import com.breakingbadhabits.app.util.GameClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.budget.YnabAccount
import com.breakingbadhabits.app.data.budget.YnabRepository
import com.breakingbadhabits.app.data.video.YoutubeRepository
import com.breakingbadhabits.core.IconCatalog
import com.breakingbadhabits.core.LinkSpec
import com.breakingbadhabits.core.KnownLinks
import com.breakingbadhabits.core.NutritionEntry
import com.breakingbadhabits.app.data.health.HealthConnectManager
import com.breakingbadhabits.app.data.sync.SyncCenter
import com.breakingbadhabits.core.VideoLength
import com.breakingbadhabits.core.YouTubeChannel
import com.breakingbadhabits.app.data.lift.LiftRepository
import com.breakingbadhabits.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.ExerciseKind
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.Schedule
import com.breakingbadhabits.core.Stat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

enum class ScheduleKind(val label: String) {
    DAILY("Daily"), WEEKLY("Certain days"), PER_WEEK("N times a week"), PER_MONTH("N times a month"), ONCE("Until done")
}
enum class AutoKind(val label: String) {
    NONE("Manual only"),
    STEPS("Steps reach…"),
    WEIGHT("Any weigh-in"),
    DIARY("Food diary complete (Cronometer)"),
    CALORIES("Calories at most…"),
    EXERCISE("Workout of type…"),
    YNAB_CLEAN("YNAB: categorized & covered"),
    YNAB_RECONCILED("YNAB: accounts reconciled"),
    LIFT("Workout logged in Lift"),
    SUPPLEMENT("Vitamin / supplement (Health Connect)"),
}

/** What a quest's open button does, as the editor's Link picker offers it. */
enum class LinkKind(val label: String) {
    NONE("None"), WEB("Website"), APP("App"), VIDEO("YouTube video picker")
}

data class EditForm(
    val loaded: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val emoji: String = "⭐",
    val scheduleKind: ScheduleKind = ScheduleKind.DAILY,
    val days: Set<DayOfWeek> = emptySet(),
    /** Fixed days only: how many days late a missed day can still be made up (for the usual XP). */
    /** Set days only: can slide until next time (laundry) rather than a deadline (garbage). */
    val slides: Boolean = false,
    /** N-a-week only. */
    val timesPerWeek: Int = 3,
    /** N-a-month only. */
    val timesPerMonth: Int = 1,
    val target: Int = 1,
    /** Not shown any more (attributes were dropped); carried through so a save keeps the stored value. */
    val stat: Stat = Stat.DISCIPLINE,
    val autoKind: AutoKind = AutoKind.NONE,
    val autoNumber: String = "",
    val exercises: Set<ExerciseKind> = emptySet(),
    /** An automatic quest that may also be checked off by hand. */
    val handToo: Boolean = false,
    /** Only checkable after a minute in the linked app that day (core Habit.appGate). */
    val appGate: Boolean = false,
    /** Reconcile quests only: YNAB account ids it watches; empty means all accounts. */
    val reconAccounts: Set<String> = emptySet(),
    /** A YNAB "categorize & cover" quest's hand-check start, kept as is so saving never rewrites the past. */
    val ynabHandFrom: LocalDate? = null,
    val linkKind: LinkKind = LinkKind.NONE,
    /** Kept per kind, so flicking between kinds doesn't lose what was typed. */
    val webUrl: String = "",
    /** `app:<package>[|fallback]`. */
    val appLink: String = "",
    val channel: String = "",
    /** The picker's default length; null asks each time. */
    val videoLength: VideoLength? = null,
    /** Vitamin quests only: what the nutrition entry's name must contain. */
    val suppName: String = "",
    /** Lift quests only: the routine a workout must come from; null means any workout. */
    val liftRoutine: Long? = null,
    /** Daily and set-day quests: quests whose check-off makes this one not needed (core Habit.coveredBy). */
    val coveredBy: Set<Long> = emptySet(),
    /** The other way round: quests this one makes not needed. Saved onto those quests. */
    val covers: Set<Long> = emptySet(),
    val createdOn: LocalDate = GameClock.today(),
    val sortOrder: Int = 0,
    /** Until done only: the day it must be done by; null for none. */
    val dueOn: LocalDate? = null,
) {
    val valid: Boolean
        get() = name.isNotBlank() &&
            (scheduleKind != ScheduleKind.WEEKLY || days.isNotEmpty()) &&
            (autoKind != AutoKind.STEPS && autoKind != AutoKind.CALORIES ||
                (autoNumber.toIntOrNull() ?: 0) > 0) &&
            (autoKind != AutoKind.EXERCISE || exercises.isNotEmpty()) &&
            (autoKind != AutoKind.SUPPLEMENT || suppName.isNotBlank()) &&
            (linkKind != LinkKind.VIDEO || YouTubeChannel.normalize(channel) != null)

    /** The link as it will be stored (see core LinkSpec), or null for none. */
    val link: String?
        get() = when (linkKind) {
            LinkKind.NONE -> null
            LinkKind.WEB -> webUrl.trim().ifBlank { null }
            LinkKind.APP -> appLink.trim().takeIf { it.startsWith("app:") && it.length > 4 }
            LinkKind.VIDEO -> YouTubeChannel.normalize(channel)?.let { LinkSpec.VideoPicker(it, videoLength).encode() }
        }

    /** This form with [link] (any stored form) loaded into the Link picker. */
    fun withLink(link: String?): EditForm = when (val spec = LinkSpec.decode(link)) {
        LinkSpec.None -> copy(linkKind = LinkKind.NONE)
        is LinkSpec.Web -> copy(linkKind = LinkKind.WEB, webUrl = spec.url)
        is LinkSpec.App -> copy(linkKind = LinkKind.APP, appLink = spec.encode().orEmpty())
        is LinkSpec.VideoPicker -> copy(linkKind = LinkKind.VIDEO, channel = spec.channel, videoLength = spec.length)
    }
}

@HiltViewModel
class EditHabitViewModel @Inject constructor(
    private val repo: HabitRepository,
    private val ynab: YnabRepository,
    private val youtube: YoutubeRepository,
    lift: LiftRepository,
    private val health: HealthConnectManager,
    private val syncCenter: SyncCenter,
    settings: SettingsRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    /** Today's nutrition entries (memory only), for the vitamin quest's live preview. */
    val todayEntries: StateFlow<List<NutritionEntry>> =
        health.todayFood.map { list -> list.map { it.asEntry } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Recent entry names from Health Connect (memory only): one-tap fills for the name field. */
    val recentNames: StateFlow<List<String>> = health.recentNames

    /** Whether Lift shows (Settings → Look). Null until the setting has been read. */
    val liftOn: StateFlow<Boolean?> = settings.liftOn.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Lift routines to pick from for a "Workout logged" quest, as (id, name). */
    val liftRoutines: StateFlow<List<Pair<Long, String>>> =
        lift.routines.map { rs -> rs.map { it.id to it.name } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The other live quests, for the "covered by" and "also covers" pickers. */
    val otherQuests: StateFlow<List<Habit>> =
        repo.state.map { s -> s.habits.filter { !it.archived && it.id != id } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** YNAB budget accounts to pick from for a reconcile quest (names stay on the phone). */
    val ynabAccounts: StateFlow<List<YnabAccount>> =
        ynab.state.map { it.accounts }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val ynabConnected: StateFlow<Boolean> =
        ynab.state.map { it.connected }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The account list comes from a YNAB check; ask for one if none has happened yet. */
    fun loadYnabAccounts() {
        if (ynab.state.value.accounts.isEmpty()) viewModelScope.launch { ynab.sync() }
    }

    /** Icons already on your quests, most used first: the picker's "Yours" row. */
    val yourIcons: StateFlow<List<String>> =
        repo.icons.map { IconCatalog.yours(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Whether a YouTube key is saved, for the video picker's preview line. */
    val youtubeConnected: StateFlow<Boolean> =
        youtube.state.map { it.connected }.stateIn(viewModelScope, SharingStarted.Eagerly, youtube.hasKey)

    private val id: Long = handle.get<Long>("id") ?: 0L
    private val _form = MutableStateFlow(EditForm(loaded = id == 0L))
    val form: StateFlow<EditForm> = _form.asStateFlow()

    private var original: Habit? = null

    init {
        if (id != 0L) viewModelScope.launch {
            val h = repo.habit(id) ?: return@launch
            original = h
            val covers = repo.state.first().habits.filter { !it.archived && id in it.coveredBy }.map { it.id }.toSet()
            _form.value = EditForm(
                loaded = true,
                id = h.id,
                name = h.name,
                emoji = h.emoji,
                scheduleKind = when (h.schedule) {
                    Schedule.Daily -> ScheduleKind.DAILY
                    Schedule.UntilDone -> ScheduleKind.ONCE
                    is Schedule.Weekly -> ScheduleKind.WEEKLY
                    is Schedule.TimesPerWeek -> ScheduleKind.PER_WEEK
                    is Schedule.TimesPerMonth -> ScheduleKind.PER_MONTH
                },
                days = (h.schedule as? Schedule.Weekly)?.days.orEmpty(),
                slides = (h.schedule as? Schedule.Weekly)?.slides == true,
                timesPerWeek = (h.schedule as? Schedule.TimesPerWeek)?.times ?: 3,
                timesPerMonth = (h.schedule as? Schedule.TimesPerMonth)?.times ?: 1,
                target = h.target,
                stat = h.stat,
                autoKind = when (val r = h.autoRule) {
                    AutoRule.None -> AutoKind.NONE
                    AutoRule.WeightLogged -> AutoKind.WEIGHT
                    AutoRule.FoodDiaryComplete -> AutoKind.DIARY
                    is AutoRule.Steps -> AutoKind.STEPS
                    is AutoRule.CaloriesAtMost -> AutoKind.CALORIES
                    is AutoRule.Exercise -> AutoKind.EXERCISE
                    is AutoRule.BudgetClean -> AutoKind.YNAB_CLEAN
                    is AutoRule.BudgetReconciled -> AutoKind.YNAB_RECONCILED
                    is AutoRule.WorkoutLogged -> AutoKind.LIFT
                    is AutoRule.SupplementLogged -> AutoKind.SUPPLEMENT
                },
                autoNumber = when (val r = h.autoRule) {
                    is AutoRule.Steps -> r.min.toString()
                    is AutoRule.CaloriesAtMost -> r.maxKcal.toString()
                    else -> ""
                },
                exercises = (h.autoRule as? AutoRule.Exercise)?.kinds.orEmpty(),
                handToo = h.handToo,
                appGate = h.appGate,
                reconAccounts = (h.autoRule as? AutoRule.BudgetReconciled)?.accounts.orEmpty(),
                ynabHandFrom = (h.autoRule as? AutoRule.BudgetClean)?.handFrom,
                liftRoutine = (h.autoRule as? AutoRule.WorkoutLogged)?.routineId,
                coveredBy = h.coveredBy,
                covers = covers,
                suppName = (h.autoRule as? AutoRule.SupplementLogged)?.nameContains.orEmpty(),
                createdOn = h.createdOn,
                sortOrder = h.sortOrder,
                dueOn = h.dueOn,
            ).withLink(h.link)
        }
    }

    fun edit(change: (EditForm) -> EditForm) = _form.update(change)

    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (!f.valid) return
        val schedule = when (f.scheduleKind) {
            ScheduleKind.DAILY -> Schedule.Daily
            ScheduleKind.ONCE -> Schedule.UntilDone
            ScheduleKind.WEEKLY -> Schedule.Weekly(f.days, f.slides)
            ScheduleKind.PER_WEEK -> Schedule.TimesPerWeek(f.timesPerWeek.coerceIn(1, 7))
            ScheduleKind.PER_MONTH -> Schedule.TimesPerMonth(f.timesPerMonth.coerceIn(1, 31))
        }
        val coverable = f.scheduleKind == ScheduleKind.DAILY || f.scheduleKind == ScheduleKind.WEEKLY
        val auto = when (f.autoKind) {
            AutoKind.NONE -> AutoRule.None
            AutoKind.WEIGHT -> AutoRule.WeightLogged
            AutoKind.DIARY -> AutoRule.FoodDiaryComplete
            AutoKind.STEPS -> AutoRule.Steps(f.autoNumber.toLong())
            AutoKind.CALORIES -> AutoRule.CaloriesAtMost(f.autoNumber.toInt())
            AutoKind.EXERCISE -> AutoRule.Exercise(f.exercises)
            // Always a hand check now: an old automatic one switches from today when saved.
            AutoKind.YNAB_CLEAN -> AutoRule.BudgetClean(f.ynabHandFrom ?: GameClock.today())
            AutoKind.YNAB_RECONCILED -> AutoRule.BudgetReconciled(f.reconAccounts)
            AutoKind.LIFT -> AutoRule.WorkoutLogged(f.liftRoutine)
            AutoKind.SUPPLEMENT -> AutoRule.SupplementLogged(f.suppName.trim())
        }
        val habit = Habit(
            id = f.id,
            name = f.name.trim(),
            emoji = f.emoji.ifBlank { "⭐" },
            schedule = schedule,
            // The food diary is one check a day.
            target = if (auto == AutoRule.FoodDiaryComplete) 1 else f.target,
            stat = f.stat,
            autoRule = auto,
            createdOn = if (f.id == 0L) GameClock.today() else f.createdOn,
            sortOrder = f.sortOrder,
            link = f.link,
            // A due date only means something on a one-off.
            dueOn = if (f.scheduleKind == ScheduleKind.ONCE) f.dueOn else null,
            handToo = f.handToo && auto != AutoRule.None && !auto.manual,
            // The gate needs an app to wait for.
            appGate = f.appGate && LinkSpec.decode(f.link) is LinkSpec.App,
            // Only a daily or set-day quest can be covered.
            // A quest can't cover the one that covers it: the cover-by side wins.
            coveredBy = if (coverable) f.coveredBy - f.id else emptySet(),
        )
        viewModelScope.launch {
            val savedId = repo.save(habit)
            // "Also covers" is stored on the other quests: add or remove this one on each.
            repo.state.first().habits.filter { !it.archived && it.id != savedId }.forEach { other ->
                val want = other.id in f.covers && other.id !in habit.coveredBy && other.schedule.let { it is Schedule.Daily || it is Schedule.Weekly }
                val has = savedId in other.coveredBy
                if (want != has) repo.save(other.copy(coveredBy = if (want) other.coveredBy + savedId else other.coveredBy - savedId))
            }
            // A vitamin quest's matches are worked out at sync time: sync now, so the last two
            // weeks and today get them (it runs in its own scope, past this screen).
            if (auto is AutoRule.SupplementLogged && auto != original?.autoRule) syncCenter.syncNow()
            onDone()
        }
    }

    /**
     * Picks the vitamin quest: links Cronometer when there's no link yet, and reads Health
     * Connect once if nothing has been read since the app opened, so today's names are there.
     */
    fun chooseSupplement() {
        edit { f ->
            val linked = if (f.linkKind == LinkKind.NONE) f.withLink(KnownLinks.CRONOMETER) else f
            linked.copy(autoKind = AutoKind.SUPPLEMENT)
        }
        if (health.report.value == null) syncCenter.syncNow()
    }

    fun delete(onDone: () -> Unit) {
        val h = original ?: return onDone()
        viewModelScope.launch {
            repo.remove(h)
            onDone()
        }
    }
}
