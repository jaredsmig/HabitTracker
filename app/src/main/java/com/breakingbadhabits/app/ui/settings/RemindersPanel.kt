package com.breakingbadhabits.app.ui.settings

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import android.content.Context
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.settings.NotificationStyle
import com.breakingbadhabits.app.ui.components.OptionRow
import com.breakingbadhabits.app.work.ReminderKind
import com.breakingbadhabits.app.data.settings.ReminderSettings
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.work.Notifier
import com.breakingbadhabits.app.work.WorkScheduler
import com.breakingbadhabits.core.Reminders
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject
import com.breakingbadhabits.app.ui.components.HintLine

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val scheduler: WorkScheduler,
    private val habits: HabitRepository,
) : ViewModel() {
    val style: StateFlow<NotificationStyle> =
        settings.notificationStyle.stateIn(viewModelScope, SharingStarted.Eagerly, NotificationStyle.PROGRESS)

    fun setStyle(style: NotificationStyle) {
        viewModelScope.launch { settings.setNotificationStyle(style) }
    }

    /**
     * Posts the nudge and the evening reminder right now, in the chosen style. The nudge is the
     * one the app would send at this very moment; when it wouldn't send one now, a made-up one
     * marked "Example" stands in, so there is always something to look at. Marked as a test;
     * real reminders are untouched.
     */
    fun sendTest(context: Context) {
        val app = context.applicationContext
        viewModelScope.launch {
            val game = runCatching {
                habits.refreshToday()
                habits.state.first()
            }.getOrNull()
            val r = reminders.value
            val now = LocalTime.now().let { it.hour * 60 + it.minute }
            val manualOrder = runCatching { settings.manualOrder.first() }.getOrDefault(false)
            val nudge = game?.let {
                Reminders.nudge(
                    it.ledger, it.usualTimes, now,
                    r?.morningMinutes ?: Reminders.DEFAULT_MORNING_MINUTES,
                    r?.eveningMinutes ?: Reminders.DEFAULT_EVENING_MINUTES,
                    manualOrder,
                )
            } ?: Reminders.sampleNudge.let { it.copy(title = "Example: " + it.title) }
            val evening = game?.let { Reminders.eveningCard(it.ledger, it.replay) }
            val style = style.value
            Notifier.show(app, ReminderKind.MORNING, nudge, style, test = true)
            Notifier.show(app, ReminderKind.EVENING, evening ?: Reminders.sampleEvening, style, test = true)
        }
    }

    /** Null until the saved settings have loaded. */
    val reminders: StateFlow<ReminderSettings?> =
        settings.reminders.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Save a change and re-queue the reminders so a new time or switch takes effect at once. */
    fun update(change: (ReminderSettings) -> ReminderSettings) {
        val next = change(reminders.value ?: return)
        viewModelScope.launch {
            settings.setReminders(next)
            // The owner has now made a choice here, so the app never needs to ask unprompted.
            settings.markNotificationsAsked()
            runCatching { scheduler.applyReminders(next, replace = true) }
        }
    }
}

/**
 * The two daily reminders: a switch and a time for each. Switching one on asks Android for
 * permission to notify if it hasn't been given yet.
 */
@Composable
fun RemindersPanel(vm: RemindersViewModel = hiltViewModel()) {
    val saved by vm.reminders.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    val r = saved ?: return
    val context = LocalContext.current

    // Re-read on every return to the screen: the owner may have just changed it in Android's settings.
    var allowed by remember { mutableStateOf(Notifier.allowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = Notifier.allowed(context) }
    }

    // A switch-on that is waiting for the permission dialog to be answered.
    var pending by remember { mutableStateOf<((ReminderSettings) -> ReminderSettings)?>(null) }
    // A test notification waiting for the same dialog.
    var testPending by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = Notifier.allowed(context)
        // Switch it on either way. If permission was refused, the note below says what's missing.
        pending?.let(vm::update)
        pending = null
        if (testPending && allowed) vm.sendTest(context)
        testPending = false
    }

    fun sendTest() {
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(context)) {
            testPending = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.sendTest(context)
        }
    }

    fun switchOn(change: (ReminderSettings) -> ReminderSettings) {
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(context)) {
            pending = change
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.update(change)
        }
    }

    fun pickTime(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            current / 60,
            current % 60,
            DateFormat.is24HourFormat(context),
        ).show()
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "REMINDERS") {
        ReminderRow(
            label = "Nudge",
            detail = "One quest you're usually done with by now, or a streak at risk. At most one a day, from this time",
            on = r.morningOn,
            minutes = r.morningMinutes,
            onToggle = { on ->
                if (on) switchOn { it.copy(morningOn = true) } else vm.update { it.copy(morningOn = false) }
            },
            onTime = { pickTime(r.morningMinutes) { m -> vm.update { it.copy(morningMinutes = m) } } },
        )
        ReminderRow(
            label = "Evening",
            detail = "If quests are open: the heat at stake, and how many more mean no XP lost",
            on = r.eveningOn,
            minutes = r.eveningMinutes,
            onToggle = { on ->
                if (on) switchOn { it.copy(eveningOn = true) } else vm.update { it.copy(eveningOn = false) }
            },
            onTime = { pickTime(r.eveningMinutes) { m -> vm.update { it.copy(eveningMinutes = m) } } },
        )
        Text("Style", fontWeight = FontWeight.SemiBold)
        NotificationStyle.entries.forEach { s ->
            OptionRow(s.label, s.blurb, selected = style == s, onClick = { vm.setStyle(s) })
        }
        OutlinedButton(onClick = { sendTest() }, modifier = Modifier.fillMaxWidth()) {
            Text("Send a test notification")
        }
        Text(
            "Sends a nudge and the evening reminder now, from today's quests. Nothing to name? A made-up one stands in.",
            color = Bbh.TextDim, fontSize = 11.sp,
        )
        if (!allowed) {
            Text("Notifications are blocked for this app, so reminders can't show.", color = Bbh.Hazmat, fontSize = 12.sp)
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }) { Text("Open notification settings") }
        }
        HintLine(
            "Times are approximate",
            "Android may deliver a reminder a little late to save battery. A reminder shows quest counts only." +
                if (AppChannel.isLab) " In BBH Lab they are marked TEST." else "",
        )
    }
}

@Composable
private fun ReminderRow(
    label: String,
    detail: String,
    on: Boolean,
    minutes: Int,
    onToggle: (Boolean) -> Unit,
    onTime: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Switch(checked = on, onCheckedChange = onToggle)
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Bbh.TextDim, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onTime, enabled = on) { Text(Reminders.timeLabel(minutes)) }
    }
}
