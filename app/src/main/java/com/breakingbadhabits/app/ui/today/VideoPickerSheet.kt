package com.breakingbadhabits.app.ui.today

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.data.video.NoYoutubeKey
import com.breakingbadhabits.app.data.video.YoutubeRepository
import com.breakingbadhabits.app.ui.components.BbhCard
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Radius
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.util.Links
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.LinkSpec
import com.breakingbadhabits.core.Video
import com.breakingbadhabits.core.VideoLength
import com.breakingbadhabits.core.VideoPick
import com.breakingbadhabits.core.YouTubeChannel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

/** What the picker sheet shows. */
data class VideoPickerUi(
    val channel: String = "",
    val channelTitle: String = "",
    val noKey: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val length: VideoLength? = null,
    val video: Video? = null,
    val thumb: Bitmap? = null,
    /** Videos that fit the chosen length, and on the whole channel. */
    val fitting: Int = 0,
    val total: Int = 0,
    val fetchedAt: Long? = null,
)

@HiltViewModel
class VideoPickerViewModel @Inject constructor(
    private val repo: YoutubeRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(VideoPickerUi())
    val ui: StateFlow<VideoPickerUi> = _ui.asStateFlow()

    private var videos: List<Video> = emptyList()
    private var loadJob: Job? = null

    /** A fresh sheet for [spec]: its default length chosen (and a pick made) once the list is in. */
    fun start(spec: LinkSpec.VideoPicker) {
        val sameChannel = spec.channel == _ui.value.channel && videos.isNotEmpty()
        _ui.value = VideoPickerUi(
            channel = spec.channel,
            channelTitle = if (sameChannel) _ui.value.channelTitle else "",
            length = spec.length,
            total = if (sameChannel) videos.size else 0,
            fetchedAt = if (sameChannel) _ui.value.fetchedAt else null,
        )
        if (!sameChannel) videos = emptyList()
        load(force = false, thenPick = true)
    }

    fun refresh() = load(force = true, thenPick = false)

    private fun load(force: Boolean, thenPick: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!repo.hasKey) {
                _ui.update { it.copy(noKey = true, loading = false) }
                return@launch
            }
            if (videos.isEmpty() || force) {
                _ui.update { it.copy(loading = true, error = null) }
                val result = runCatching { repo.catalog(_ui.value.channel, force) }
                val catalog = result.getOrElse { e ->
                    if (e is CancellationException) throw e
                    _ui.update { it.copy(loading = false, noKey = e is NoYoutubeKey, error = e.message ?: "Couldn't reach YouTube") }
                    return@launch
                }
                videos = catalog.toVideos()
                _ui.update {
                    it.copy(loading = false, channelTitle = catalog.title, total = videos.size, fetchedAt = catalog.fetchedAt,
                        error = repo.state.value.error)
                }
            }
            val length = _ui.value.length
            if (thenPick && length != null) pickNow(length)
            else if (length != null) _ui.update { it.copy(fitting = VideoPick.fitting(videos, length).size) }
        }
    }

    fun choose(length: VideoLength) {
        _ui.update { it.copy(length = length) }
        if (videos.isEmpty()) {
            // A load already under way picks with this length when it lands.
            if (loadJob?.isActive != true) load(force = false, thenPick = true)
            return
        }
        viewModelScope.launch { pickNow(length) }
    }

    fun another() {
        val length = _ui.value.length ?: return
        viewModelScope.launch { pickNow(length) }
    }

    private suspend fun pickNow(length: VideoLength) {
        val pick = VideoPick.pick(videos, length, repo.recent(), Random.Default)
        _ui.update { it.copy(video = pick, thumb = null, fitting = VideoPick.fitting(videos, length).size) }
        if (pick == null) return
        repo.remember(pick.id)
        val bitmap = repo.thumbnail(pick.thumbnail)
        // Only if it's still the one on screen (Another one may have been tapped meanwhile).
        _ui.update { if (it.video?.id == pick.id) it.copy(thumb = bitmap) else it }
    }

    fun open(context: Context): String? = _ui.value.video?.let { Links.openVideo(context, it.id) }
}

/**
 * "How long have you got?": a random video from the quest's channel, of the length chosen.
 * Opened by a video-picker quest's open button, in place of opening a link.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoPickerSheet(
    habit: Habit,
    spec: LinkSpec.VideoPicker,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
    vm: VideoPickerViewModel = hiltViewModel(),
) {
    LaunchedEffect(habit.id, spec) { vm.start(spec) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Bbh.Surface1,
        contentColor = Bbh.Text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Bbh.Outline) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(Radius.md)).background(Bbh.Surface3)
                        .border(1.dp, Bbh.Outline, RoundedCornerShape(Radius.md)),
                    contentAlignment = Alignment.Center,
                ) { Text(habit.emoji, fontSize = 26.sp) }
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text("How long have you got?", style = BbhType.Title, color = Bbh.Text)
                    Text(ui.channelTitle.ifBlank { spec.channel }, style = BbhType.Caption, color = Bbh.Muted)
                }
            }

            if (ui.noKey) {
                BbhCard(Modifier.fillMaxWidth(), accent = Bbh.Hazmat) {
                    com.breakingbadhabits.app.ui.components.LabelWithInfo(
                        "Add a YouTube key in Settings → Sync & connections",
                        "With a key, this picks a random video of the length you choose. Until then you can " +
                            "browse the channel yourself.",
                        fontWeight = FontWeight.SemiBold, infoTitle = "YouTube key",
                    )
                    TextButton(onClick = {
                        Links.open(context, YouTubeChannel.url(spec.channel))?.let(onError) ?: onDismiss()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Space.xs))
                        Text("Open channel")
                    }
                }
            } else {
                PickerBody(ui, vm, onDismiss, onError)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickerBody(ui: VideoPickerUi, vm: VideoPickerViewModel, onDismiss: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            VideoLength.entries.forEach { l ->
                FilterChip(selected = ui.length == l, onClick = { vm.choose(l) }, label = { Text(l.label) })
            }
        }

        when {
            ui.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Bbh.Primary)
                Spacer(Modifier.width(Space.md))
                Text(
                    if (ui.total == 0) "Getting the channel's video list… The first time takes a few seconds."
                    else "Refreshing the video list…",
                    style = BbhType.BodySmall, color = Bbh.Muted,
                )
            }
            ui.total == 0 && ui.error != null -> Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(ui.error!!, style = BbhType.BodySmall, color = Bbh.Hazmat)
                OutlinedButton(onClick = vm::refresh) { Text("Try again") }
            }
            ui.length == null -> Text("Pick a length and a random video comes up.", style = BbhType.BodySmall,
                color = Bbh.Muted)
            ui.video == null -> Text(
                "No videos ${ui.length!!.band} on this channel. Try another length.",
                style = BbhType.BodySmall, color = Bbh.Muted,
            )
            else -> PickedVideo(ui, onOpen = {
                vm.open(context)?.let(onError) ?: onDismiss()
            }, onAnother = vm::another)
        }

        if (ui.total > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "%,d videos on the channel".format(ui.total) +
                        (ui.fetchedAt?.let { " · list from " + listAge(it) } ?: ""),
                    Modifier.weight(1f), style = BbhType.Caption, color = Bbh.Muted,
                )
                TextButton(onClick = vm::refresh, enabled = !ui.loading) {
                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text("Refresh list")
                }
            }
            if (ui.error != null && !ui.loading) {
                Text("Couldn't refresh: ${ui.error}", style = BbhType.Caption, color = Bbh.Hazmat)
            }
        }
    }
}

@Composable
private fun PickedVideo(ui: VideoPickerUi, onOpen: () -> Unit, onAnother: () -> Unit) {
    val video = ui.video ?: return
    BbhCard(Modifier.fillMaxWidth(), contentPadding = Space.sm) {
        val shape = RoundedCornerShape(Radius.md)
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Bbh.Surface3),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = ui.thumb
            val image = remember(bitmap) { bitmap?.asImageBitmap() }
            if (image != null) {
                Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            } else {
                Icon(Icons.Filled.PlayArrow, null, tint = Bbh.Muted, modifier = Modifier.size(40.dp))
            }
            Text(
                VideoPick.clock(video.seconds),
                Modifier.align(Alignment.BottomEnd).padding(Space.sm)
                    .clip(RoundedCornerShape(Radius.xs)).background(Bbh.Surface1.copy(alpha = .85f))
                    .padding(horizontal = Space.xs + Space.xxs, vertical = Space.xxs),
                style = BbhType.Caption, fontWeight = FontWeight.Bold, color = Bbh.Text,
            )
        }
        Column(Modifier.padding(horizontal = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Text(video.title, style = BbhType.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${video.seconds / 60} min · one of ${ui.fitting} that are ${ui.length?.band ?: ""}",
                style = BbhType.Caption, color = Bbh.Muted,
            )
        }
        Row(Modifier.padding(Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Button(onClick = onOpen, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Space.xs))
                Text("Open")
            }
            OutlinedButton(onClick = onAnother, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Space.xs))
                Text("Another one")
            }
        }
    }
}

/** "today", "3 days ago". */
private fun listAge(at: Long): String {
    val days = ((System.currentTimeMillis() - at) / 86_400_000L).coerceAtLeast(0)
    return when (days) {
        0L -> "today"
        1L -> "yesterday"
        else -> "$days days ago"
    }
}
