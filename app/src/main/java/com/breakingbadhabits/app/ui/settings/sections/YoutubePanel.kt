package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.video.YoutubeRepository
import com.breakingbadhabits.app.data.video.YoutubeState
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.agoText
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.util.Links
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.LinkSpec
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The YouTube key and the saved video lists. Its own view model, so Settings' stays as it was. */
@HiltViewModel
class YoutubeSettingsViewModel @Inject constructor(
    private val repo: YoutubeRepository,
    habits: HabitRepository,
) : ViewModel() {
    val state: StateFlow<YoutubeState> = repo.state

    /** Quests whose link is a video picker. */
    val pickerQuests: StateFlow<List<Habit>> = habits.state
        .map { game -> game.habits.filter { LinkSpec.decode(it.link) is LinkSpec.VideoPicker } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { repo.loadLists() }
    }

    fun connect(key: String) {
        viewModelScope.launch { repo.connect(key) }
    }

    fun disconnect() {
        viewModelScope.launch { repo.disconnect() }
    }

    fun refresh() {
        viewModelScope.launch { repo.refreshAll() }
    }
}

/**
 * Settings → Sync & connections → YouTube: paste an API key so a quest can pick a random video
 * from a channel. The key is kept like the YNAB token: encrypted on this phone, nowhere else.
 */
@Composable
fun YoutubePanel(vm: YoutubeSettingsViewModel = hiltViewModel()) {
    val yt by vm.state.collectAsStateWithLifecycle()
    val quests by vm.pickerQuests.collectAsStateWithLifecycle()
    val context = LocalContext.current

    SystemPanel(Modifier.fillMaxWidth(), title = "YOUTUBE") {
        if (!yt.connected) {
            Text("Lets a quest pick a random video from a YouTube channel, by how long you've got: a 20-minute " +
                "Yoga With Adriene, say. The app only reads public video lists.", style = BbhType.BodySmall)
            Text("HOW TO GET A KEY (free, about 5 minutes)", color = Bbh.Crystal, style = BbhType.Caption,
                fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                listOf(
                    "Open console.cloud.google.com and sign in with any Google account.",
                    "Project picker at the top → New project. Any name. Create, then select it.",
                    "APIs & Services → Library → search \"YouTube Data API v3\" → Enable.",
                    "APIs & Services → Credentials → Create credentials → API key.",
                    "Edit the key → API restrictions → Restrict key → tick YouTube Data API v3 → Save.",
                    "Copy the key and paste it below.",
                ).forEachIndexed { i, step ->
                    Text("${i + 1}. $step", style = BbhType.Caption, color = Bbh.Muted)
                }
            }
            TextButton(onClick = { Links.open(context, CONSOLE) }) { Text("Open Google Cloud console") }
            Text("It's stored encrypted on this phone only and never leaves it. A full channel list costs about " +
                "40 of the 10,000 free units a day, and is fetched again at most weekly.",
                color = Bbh.TextDim, style = BbhType.Caption)
            var key by remember { mutableStateOf("") }
            OutlinedTextField(
                value = key, onValueChange = { key = it.trim() }, singleLine = true,
                label = { Text("API key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { vm.connect(key); key = "" }, enabled = key.length >= 30 && !yt.busy) {
                Text(if (yt.busy) "Checking…" else "Connect")
            }
        } else {
            Text("Connected", fontWeight = FontWeight.Bold)
            if (yt.lists.isEmpty()) {
                Text("No video lists saved yet. A list is fetched the first time a video quest is opened.",
                    color = Bbh.TextDim, style = BbhType.Caption)
            } else {
                yt.lists.forEach { l ->
                    Text("✓ ${l.title.ifBlank { l.channel }} · " + "%,d videos".format(l.count) + " · fetched " + agoText(l.fetchedAt),
                        style = BbhType.BodySmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (yt.lists.isNotEmpty()) {
                    Button(onClick = vm::refresh, enabled = !yt.busy) { Text(if (yt.busy) "Refreshing…" else "Refresh lists") }
                }
                OutlinedButton(onClick = vm::disconnect) { Text("Disconnect") }
            }
            Text("Disconnect forgets the key and the saved video lists.", color = Bbh.TextDim, style = BbhType.Caption)
        }
        yt.error?.let { Text(it, color = Bbh.Heat, style = BbhType.Caption) }

        Text("QUESTS", color = Bbh.Crystal, style = BbhType.Caption, fontWeight = FontWeight.Bold)
        if (quests.isEmpty()) {
            Text("No quest picks videos yet. In a quest's editor: Link → YouTube video picker.",
                color = Bbh.TextDim, style = BbhType.Caption)
        } else {
            quests.mapNotNull { h -> (LinkSpec.decode(h.link) as? LinkSpec.VideoPicker)?.let { h to it } }.forEach { (h, spec) ->
                Text("▶ ${h.emoji} ${h.name} · ${spec.channel}" + (spec.length?.let { " · ${it.label}" } ?: ""),
                    style = BbhType.BodySmall)
            }
        }
    }
}

private const val CONSOLE = "https://console.cloud.google.com/apis/library/youtube.googleapis.com"
