package com.breakingbadhabits.app.data.settings

import com.breakingbadhabits.app.util.GameClock
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.ui.theme.AppTheme
import com.breakingbadhabits.app.ui.theme.Design
import com.breakingbadhabits.app.ui.theme.PanelFrame
import com.breakingbadhabits.app.ui.theme.RowDensity
import com.breakingbadhabits.core.CoachSetup
import com.breakingbadhabits.core.DayEnd
import com.breakingbadhabits.core.Pause
import com.breakingbadhabits.core.Difficulty
import com.breakingbadhabits.core.Reminders
import com.breakingbadhabits.core.Target
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** How quest-progress rewards appear. A look choice: switchable in Settings. */
enum class PopupStyle(val label: String, val blurb: String) {
    SYSTEM_CARD("System card", "A status window slides down from the top"),
    MINIMAL("Minimal", "A small pill at the bottom"),
    OFF("Off", "No popups; level-ups still show"),
}

/** How daily targets are drawn on Today. A look choice: switchable in Settings. */
enum class TargetStyle(val label: String) { RINGS("Rings"), BARS("Bars") }

/**
 * How the calorie limit's ring or bar is drawn. A look choice: switchable in Settings → Look.
 * Either way, going over shows the red warning on Today.
 */
enum class CalorieRingStyle(val label: String, val blurb: String) {
    BUDGET("Budget (empties)", "Shows what's left; red past the limit"),
    EATEN("Eaten (fills)", "Fills up as you eat, like the other rings"),
}

/** How Today sorts the quests still to do. Look-only; picked on Today above the list. */
enum class TodaySort(val label: String) {
    USUAL("Usual time"),
    MINE("My order"),
    STREAK("Longest streak"),
    NAME("A–Z"),
}

/** How a reminder looks in the notification shade. Look-only; Settings → Reminders. */
enum class NotificationStyle(val label: String, val blurb: String) {
    PROGRESS("Progress", "A ring with a filling beaker, a bar and plain words"),
    CLEAN("Logo", "The app's logo inside the ring, a bar and plain words"),
    CLASSIC("Classic", "The old [SYSTEM] wording"),
}

/** The two daily reminders. Times are minutes after midnight. */
data class ReminderSettings(
    val morningOn: Boolean,
    val morningMinutes: Int,
    val eveningOn: Boolean,
    val eveningMinutes: Int,
) {
    val anyOn: Boolean get() = morningOn || eveningOn
}

private val Context.dataStore by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val trackingSince = stringPreferencesKey("tracking_since")
        val dismissedUpdate = intPreferencesKey("dismissed_update")
        val lastSeenBuild = stringPreferencesKey("last_seen_build")
        val theme = stringPreferencesKey("theme")
        val rowDensity = stringPreferencesKey("row_density")
        val panelFrame = stringPreferencesKey("panel_frame")
        val design = stringPreferencesKey("design")
        val popupStyle = stringPreferencesKey("popup_style")
        val targets = stringPreferencesKey("targets")
        val targetStyle = stringPreferencesKey("target_style")
        val calorieRing = stringPreferencesKey("calorie_ring")
        val hideCompleted = booleanPreferencesKey("hide_completed")
        val milestoneChartRecent = booleanPreferencesKey("milestone_chart_recent")
        val showParked = booleanPreferencesKey("show_parked")
        val playerStatsCombined = booleanPreferencesKey("player_stats_combined")
        val showNotNeeded = booleanPreferencesKey("show_not_needed")
        val manualOrder = booleanPreferencesKey("manual_order")
        val todaySort = stringPreferencesKey("today_sort")
        val ynabOverspent = stringPreferencesKey("ynab_overspent")
        val ynabPlanId = stringPreferencesKey("ynab_plan_id")
        val ynabPlanName = stringPreferencesKey("ynab_plan_name")
        val morningOn = booleanPreferencesKey("reminder_morning_on")
        val morningAt = intPreferencesKey("reminder_morning_at")
        val eveningOn = booleanPreferencesKey("reminder_evening_on")
        val eveningAt = intPreferencesKey("reminder_evening_at")
        val notificationsAsked = booleanPreferencesKey("notifications_asked")
        val notificationStyle = stringPreferencesKey("notification_style")
        val nudgeSentOn = stringPreferencesKey("nudge_sent_on")
        val diaryRenameDone = booleanPreferencesKey("diary_rename_done")
        val ynabHandDone = booleanPreferencesKey("ynab_hand_done")
        val dayEndHour = intPreferencesKey("day_end_hour")
        /** The Lift coach's setup (core CoachSetup.encode): gear, days, length. No personal data. */
        val coachSetup = stringPreferencesKey("coach_setup")
        /** A look choice: the workout one set at a time (true, the default) or as a table. */
        val liftFocus = booleanPreferencesKey("lift_focus")
        val liftPlayful = booleanPreferencesKey("lift_playful")
        val liftOn = booleanPreferencesKey("lift_on")
        val lateTapsMoved = booleanPreferencesKey("late_taps_moved")
        /** The old Forgiving / Classic setting: still read when [difficulty] was never written. */
        val penaltyStyle = stringPreferencesKey("penalty_style")
        val difficulty = stringPreferencesKey("difficulty")
        val lastSeenShield = stringPreferencesKey("last_seen_shield")
        val pausedDays = stringSetPreferencesKey("paused_days")
        val lastSeenLevel = intPreferencesKey("last_seen_level")
        val lastSeenDrained = longPreferencesKey("last_seen_drained")
        val lastSeenCurve = intPreferencesKey("last_seen_curve")
    }

    /**
     * The level the owner last saw, and the total XP lost to missed days by then, so a level
     * gained or lost while the app was closed is announced once on the next open. (The DataStore
     * key keeps its old name, last_seen_drained.) Not game data (the
     * level is always replayed), so it is in no backup or snapshot.
     *
     * BBH Lab never writes it: Lab keeps its own copy in memory, so each Lab run starts from
     * whatever level it first shows, and nothing it does can touch the real app's record.
     */
    data class SeenLevel(val level: Int, val drained: Long)

    /** Bumped when levels are re-measured (2: Difficulty and the good-days curve). */
    private val CURVE_VERSION = 2

    @Volatile private var labSeenLevel: SeenLevel? = null

    suspend fun lastSeenLevel(): SeenLevel? {
        if (AppChannel.isLab) return labSeenLevel
        val prefs = context.dataStore.data.first()
        // A level seen on an older curve means nothing now: the first open after the change
        // just records the new level, with no LEVEL UP or LEVEL LOST.
        if ((prefs[Keys.lastSeenCurve] ?: 1) != CURVE_VERSION) return null
        val level = prefs[Keys.lastSeenLevel] ?: return null
        return SeenLevel(level, prefs[Keys.lastSeenDrained] ?: 0L)
    }

    suspend fun setLastSeenLevel(seen: SeenLevel) {
        if (AppChannel.isLab) {
            labSeenLevel = seen
            return
        }
        context.dataStore.edit { prefs ->
            prefs[Keys.lastSeenLevel] = seen.level
            prefs[Keys.lastSeenDrained] = seen.drained
            prefs[Keys.lastSeenCurve] = CURVE_VERSION
        }
    }

    /**
     * How hard the game is. The Cook unless the owner picks another tier. Before Difficulty there
     * was a penalty style: when no tier was ever written, a stored CLASSIC reads as The One Who
     * Knocks and FORGIVING (or nothing) as The Cook.
     */
    val difficulty: Flow<Difficulty> = context.dataStore.data.map { prefs ->
        Difficulty.of(prefs[Keys.difficulty]) ?: Difficulty.fromPenaltyStyle(prefs[Keys.penaltyStyle])
    }

    suspend fun setDifficulty(difficulty: Difficulty) {
        context.dataStore.edit { it[Keys.difficulty] = difficulty.name }
    }

    @Volatile private var labSeenShield: String? = null

    /**
     * The last day whose shield was announced on open ("🛡 Shield used yesterday"), so it is said
     * once. Lab keeps it in memory, like the last seen level.
     */
    suspend fun lastSeenShield(): LocalDate? {
        val text = if (AppChannel.isLab) labSeenShield else context.dataStore.data.first()[Keys.lastSeenShield]
        return text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }

    suspend fun setLastSeenShield(day: LocalDate) {
        if (AppChannel.isLab) {
            labSeenShield = day.toString()
            return
        }
        context.dataStore.edit { it[Keys.lastSeenShield] = day.toString() }
    }

    /** Pause days (sick, travelling): never judged. Past ones are kept, as history. */
    val pausedDays: Flow<Set<LocalDate>> = context.dataStore.data.map { prefs ->
        prefs[Keys.pausedDays].orEmpty().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
    }

    suspend fun setPausedDays(days: Set<LocalDate>) {
        context.dataStore.edit { prefs -> prefs[Keys.pausedDays] = days.map { it.toString() }.toSet() }
    }

    /** Pause from today through [until]. Replaces any pause already running. */
    suspend fun pauseUntil(until: LocalDate) {
        val today = GameClock.today()
        setPausedDays(Pause.resume(pausedDays.first(), today) + Pause.range(today, until))
    }

    suspend fun resumeFromPause() {
        setPausedDays(Pause.resume(pausedDays.first(), GameClock.today()))
    }

    /** Pause or unpause one day still to come (the Coming up sheet). Today and earlier are left alone. */
    suspend fun setDayPaused(date: LocalDate, pause: Boolean) {
        setPausedDays(Pause.planDay(pausedDays.first(), date, pause, GameClock.today()))
    }

    /** The overspent-category count from the latest YNAB check, and the day it was taken. */
    val ynabOverspent: Flow<Pair<LocalDate, Int>?> = context.dataStore.data.map { prefs ->
        prefs[Keys.ynabOverspent]?.split(':')?.takeIf { it.size == 2 }?.let { (d, n) ->
            val date = runCatching { LocalDate.parse(d) }.getOrNull()
            val count = n.toIntOrNull()
            if (date != null && count != null) date to count else null
        }
    }

    suspend fun setYnabOverspent(date: LocalDate, count: Int) {
        context.dataStore.edit { it[Keys.ynabOverspent] = "$date:$count" }
    }

    /**
     * Reminders are on by default in the real app and off in BBH Lab, where a test build should
     * not start notifying on its own.
     */
    val reminders: Flow<ReminderSettings> = context.dataStore.data.map { prefs ->
        ReminderSettings(
            morningOn = prefs[Keys.morningOn] ?: !AppChannel.isLab,
            morningMinutes = prefs[Keys.morningAt] ?: Reminders.DEFAULT_MORNING_MINUTES,
            eveningOn = prefs[Keys.eveningOn] ?: !AppChannel.isLab,
            eveningMinutes = prefs[Keys.eveningAt] ?: Reminders.DEFAULT_EVENING_MINUTES,
        )
    }

    suspend fun setReminders(value: ReminderSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.morningOn] = value.morningOn
            prefs[Keys.morningAt] = value.morningMinutes
            prefs[Keys.eveningOn] = value.eveningOn
            prefs[Keys.eveningAt] = value.eveningMinutes
        }
    }

    val notificationStyle: Flow<NotificationStyle> = context.dataStore.data.map { prefs ->
        NotificationStyle.entries.firstOrNull { it.name == prefs[Keys.notificationStyle] } ?: NotificationStyle.PROGRESS
    }

    suspend fun setNotificationStyle(style: NotificationStyle) {
        context.dataStore.edit { it[Keys.notificationStyle] = style.name }
    }

    /** The day the nudge last went out: it sends at most one a day. Bookkeeping only. */
    val nudgeSentOn: Flow<LocalDate?> = context.dataStore.data.map { prefs ->
        prefs[Keys.nudgeSentOn]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }

    suspend fun setNudgeSentOn(date: LocalDate) {
        context.dataStore.edit { it[Keys.nudgeSentOn] = date.toString() }
    }

    /** Whether the app has already asked for the notification permission once, unprompted. */
    val notificationsAsked: Flow<Boolean> = context.dataStore.data.map { it[Keys.notificationsAsked] ?: false }

    suspend fun markNotificationsAsked() {
        context.dataStore.edit { it[Keys.notificationsAsked] = true }
    }

    /** Whether the old meal quest has had its one rename to "Food diary complete" (real app only). */
    suspend fun diaryRenameDone(): Boolean = context.dataStore.data.first()[Keys.diaryRenameDone] ?: false

    /** Whether "categorize & cover" has had its one switch to a hand check (real app only). */
    suspend fun ynabHandDone(): Boolean = context.dataStore.data.first()[Keys.ynabHandDone] ?: false

    suspend fun markYnabHandDone() {
        context.dataStore.edit { it[Keys.ynabHandDone] = true }
    }

    /**
     * The hour the day ends (core DayEnd): 0 is midnight, 4am when never set. Until then the
     * clock still belongs to the day before. Game data: it decides which day a tap counts for.
     */
    val dayEndHour: Flow<Int> = context.dataStore.data.map { DayEnd.clamp(it[Keys.dayEndHour] ?: DayEnd.DEFAULT_HOUR) }

    suspend fun setDayEndHour(hour: Int) {
        context.dataStore.edit { it[Keys.dayEndHour] = DayEnd.clamp(hour) }
    }

    /** The Lift coach's setup, or null before it was set up (core CoachSetup). */
    val coachSetup: Flow<CoachSetup?> = context.dataStore.data.map { CoachSetup.decode(it[Keys.coachSetup]) }

    suspend fun setCoachSetup(setup: CoachSetup) {
        context.dataStore.edit { it[Keys.coachSetup] = setup.encode() }
    }

    /**
     * Whether Lift shows: its tab and the "Workout logged in Lift" auto-complete choice. Off by
     * default. Off only hides it: workouts, routines, the coach's setup and the backup fields all
     * stay, and a quest already using that rule still loads and still counts workouts logged in
     * Lift. Set in Settings → Look.
     */
    val liftOn: Flow<Boolean> = context.dataStore.data.map { it[Keys.liftOn] ?: false }

    suspend fun setLiftOn(on: Boolean) {
        context.dataStore.edit { it[Keys.liftOn] = on }
    }

    /** Look only: the Lift tab's playful look (default) or the plain one. */
    val liftPlayful: Flow<Boolean> = context.dataStore.data.map { it[Keys.liftPlayful] ?: true }

    suspend fun setLiftPlayful(on: Boolean) {
        context.dataStore.edit { it[Keys.liftPlayful] = on }
    }

    /** Look only: the workout one set at a time, like Liftoff (default), or the set table. */
    val liftFocus: Flow<Boolean> = context.dataStore.data.map { it[Keys.liftFocus] ?: true }

    suspend fun setLiftFocus(focus: Boolean) {
        context.dataStore.edit { it[Keys.liftFocus] = focus }
    }

    /** True once the older app's after-midnight check-ins were moved to the night before (core DayEnd.carryBack). */
    suspend fun lateTapsMoved(): Boolean = context.dataStore.data.first()[Keys.lateTapsMoved] ?: false

    suspend fun markLateTapsMoved() {
        context.dataStore.edit { it[Keys.lateTapsMoved] = true }
    }

    suspend fun markDiaryRenameDone() {
        context.dataStore.edit { it[Keys.diaryRenameDone] = true }
    }

    /** Which YNAB budget to watch (id to name); null until one is chosen. Not a secret. */
    val ynabPlan: Flow<Pair<String, String>?> = context.dataStore.data.map { prefs ->
        prefs[Keys.ynabPlanId]?.let { it to prefs[Keys.ynabPlanName].orEmpty() }
    }

    suspend fun setYnabPlan(id: String?, name: String = "") {
        context.dataStore.edit { prefs ->
            if (id == null) {
                prefs.remove(Keys.ynabPlanId); prefs.remove(Keys.ynabPlanName)
            } else {
                prefs[Keys.ynabPlanId] = id; prefs[Keys.ynabPlanName] = name
            }
        }
    }

    /**
     * Whether done quests are tucked away on Today (the eye button). On unless the owner turned
     * it off: an install that never touched the eye button has nothing stored and gets the default.
     */
    val hideCompleted: Flow<Boolean> = context.dataStore.data.map { it[Keys.hideCompleted] ?: true }

    suspend fun setHideCompleted(hide: Boolean) {
        context.dataStore.edit { it[Keys.hideCompleted] = hide }
    }

    /** A milestone's chart zoomed to the latest numbers (true) or across the whole goal. Look only. */
    val milestoneChartRecent: Flow<Boolean> = context.dataStore.data.map { it[Keys.milestoneChartRecent] ?: true }

    suspend fun setMilestoneChartRecent(recent: Boolean) {
        context.dataStore.edit { it[Keys.milestoneChartRecent] = recent }
    }

    /**
     * Whether skipped and snoozed (or moved to tomorrow) quests stay on Today's list. Off by
     * default: they're tucked away, as they always were. Set from the row at the end of Today's
     * list or Settings → Look.
     */
    val showParked: Flow<Boolean> = context.dataStore.data.map { it[Keys.showParked] ?: false }

    suspend fun setShowParked(show: Boolean) {
        context.dataStore.edit { it[Keys.showParked] = show }
    }

    /**
     * Whether Player and Stats are one tab (the Player tab, with Stats' calendar and charts under
     * a short player summary) instead of two. Look-only. Off by default: two tabs, as before.
     * Set in Settings → Look.
     */
    val playerStatsCombined: Flow<Boolean> = context.dataStore.data.map { it[Keys.playerStatsCombined] ?: false }

    suspend fun setPlayerStatsCombined(combined: Boolean) {
        context.dataStore.edit { it[Keys.playerStatsCombined] = combined }
    }

    /**
     * Whether quests that are ticked but needed nothing today (a weekly reconcile already done
     * earlier in the week) stay on Today's list. Off by default: tucked away under "not needed",
     * apart from what you did. Set from the row at the end of Today's list or Settings → Look.
     */
    val showNotNeeded: Flow<Boolean> = context.dataStore.data.map { it[Keys.showNotNeeded] ?: false }

    suspend fun setShowNotNeeded(show: Boolean) {
        context.dataStore.edit { it[Keys.showNotNeeded] = show }
    }

    /**
     * Today's order: false (the default) sorts open quests by the time you usually do them; true
     * keeps the order you dragged them into (the habits' sortOrder). A drag turns it on; the
     * reset in Settings → Look or on Today turns it off.
     */
    val manualOrder: Flow<Boolean> = context.dataStore.data.map { it[Keys.manualOrder] ?: false }

    suspend fun setManualOrder(manual: Boolean) {
        context.dataStore.edit {
            it[Keys.manualOrder] = manual
            it[Keys.todaySort] = (if (manual) TodaySort.MINE else TodaySort.USUAL).name
        }
    }

    /**
     * How Today sorts what's still to do. Before this existed only [manualOrder] was kept, so
     * with nothing saved it follows that. [manualOrder] stays true exactly when this is MINE.
     */
    val todaySort: Flow<TodaySort> = context.dataStore.data.map { prefs ->
        TodaySort.entries.firstOrNull { it.name == prefs[Keys.todaySort] }
            ?: if (prefs[Keys.manualOrder] == true) TodaySort.MINE else TodaySort.USUAL
    }

    suspend fun setTodaySort(sort: TodaySort) {
        context.dataStore.edit {
            it[Keys.todaySort] = sort.name
            it[Keys.manualOrder] = sort == TodaySort.MINE
        }
    }

    /** Daily targets (steps, calories, …) and their goals. */
    val targets: Flow<List<Target>> = context.dataStore.data.map { Target.decode(it[Keys.targets]) }

    suspend fun setTargets(targets: List<Target>) {
        context.dataStore.edit { it[Keys.targets] = Target.encode(targets) }
    }

    val targetStyle: Flow<TargetStyle> = context.dataStore.data.map { prefs ->
        TargetStyle.entries.firstOrNull { it.name == prefs[Keys.targetStyle] } ?: TargetStyle.RINGS
    }

    suspend fun setTargetStyle(style: TargetStyle) {
        context.dataStore.edit { it[Keys.targetStyle] = style.name }
    }

    /** Budget (what's left) unless the owner picks Eaten. Look-only. */
    val calorieRing: Flow<CalorieRingStyle> = context.dataStore.data.map { prefs ->
        CalorieRingStyle.entries.firstOrNull { it.name == prefs[Keys.calorieRing] } ?: CalorieRingStyle.BUDGET
    }

    suspend fun setCalorieRing(style: CalorieRingStyle) {
        context.dataStore.edit { it[Keys.calorieRing] = style.name }
    }

    val popupStyle: Flow<PopupStyle> = context.dataStore.data.map { prefs ->
        PopupStyle.entries.firstOrNull { it.name == prefs[Keys.popupStyle] } ?: PopupStyle.SYSTEM_CARD
    }

    suspend fun setPopupStyle(style: PopupStyle) {
        context.dataStore.edit { it[Keys.popupStyle] = style.name }
    }

    val theme: Flow<AppTheme> = context.dataStore.data.map { prefs ->
        AppTheme.entries.firstOrNull { it.name == prefs[Keys.theme] } ?: AppTheme.HEISENBERG
    }

    suspend fun setTheme(theme: AppTheme) {
        context.dataStore.edit { it[Keys.theme] = theme.name }
    }

    /** How tightly rows are packed. Look-only. */
    val rowDensity: Flow<RowDensity> = context.dataStore.data.map { prefs ->
        RowDensity.entries.firstOrNull { it.name == prefs[Keys.rowDensity] } ?: RowDensity.COMFORTABLE
    }

    suspend fun setRowDensity(density: RowDensity) {
        context.dataStore.edit { it[Keys.rowDensity] = density.name }
    }

    /** Whether cards wear the system-window corner brackets. Look-only. */
    val panelFrame: Flow<PanelFrame> = context.dataStore.data.map { prefs ->
        PanelFrame.entries.firstOrNull { it.name == prefs[Keys.panelFrame] } ?: PanelFrame.BRACKETS
    }

    suspend fun setPanelFrame(frame: PanelFrame) {
        context.dataStore.edit { it[Keys.panelFrame] = frame.name }
    }

    /**
     * Classic or Fresh. Look-only. Fresh unless Classic was picked (the owner chose Fresh, Dec 2026).
     */
    val design: Flow<Design> = context.dataStore.data.map { prefs ->
        Design.entries.firstOrNull { it.name == prefs[Keys.design] }
            ?: Design.FRESH
    }

    suspend fun setDesign(design: Design) {
        context.dataStore.edit { it[Keys.design] = design.name }
    }

    /** First day the game counts — set once, on first launch. Days before it can't build heat. */
    val trackingSince: Flow<LocalDate> = context.dataStore.data.map { prefs ->
        prefs[Keys.trackingSince]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: GameClock.today()
    }

    suspend fun trackingSinceOrNull(): LocalDate? =
        context.dataStore.data.first()[Keys.trackingSince]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    suspend fun setTrackingSince(date: LocalDate) {
        context.dataStore.edit { it[Keys.trackingSince] = date.toString() }
    }

    val dismissedUpdate: Flow<Int> = context.dataStore.data.map { it[Keys.dismissedUpdate] ?: 0 }

    suspend fun dismissUpdate(versionCode: Int) {
        context.dataStore.edit { it[Keys.dismissedUpdate] = versionCode }
    }

    /** builtAt of the newest Lab build you've looked at; anything newer gets the badge. */
    val lastSeenBuild: Flow<String> = context.dataStore.data.map { it[Keys.lastSeenBuild].orEmpty() }

    suspend fun markBuildsSeen(builtAt: String) {
        context.dataStore.edit { prefs ->
            if (builtAt > prefs[Keys.lastSeenBuild].orEmpty()) prefs[Keys.lastSeenBuild] = builtAt
        }
    }
}
