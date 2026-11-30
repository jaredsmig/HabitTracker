package com.breakingbadhabits.app.ui.edit

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.util.Links
import com.breakingbadhabits.core.KnownLinks
import com.breakingbadhabits.core.LinkSpec
import com.breakingbadhabits.core.VideoLength
import com.breakingbadhabits.core.YouTubeChannel

/**
 * The quest editor's Link field: None, a website, an app (the known ones by name, or any
 * installed app), or a YouTube video picker. A line underneath says what tapping will do.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkPicker(f: EditForm, vm: EditHabitViewModel, onPickInstalledApp: () -> Unit) {
    val context = LocalContext.current
    val youtubeOn by vm.youtubeConnected.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text("LINK", style = BbhType.Label, color = Bbh.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm - Space.xxs)) {
            LinkKind.entries.forEach { k ->
                FilterChip(selected = f.linkKind == k, onClick = { vm.edit { it.copy(linkKind = k) } },
                    label = { Text(k.label) })
            }
        }

        when (f.linkKind) {
            LinkKind.NONE -> KnownLinks.suggestion(f.name, null)?.let { s ->
                // A piano quest with no link: one tap links it to Pianote (yoga: to the video picker).
                OutlinedButton(onClick = { vm.edit { it.withLink(s.link) } }) { Text(s.label) }
            }
            LinkKind.WEB -> OutlinedTextField(
                f.webUrl, { v -> vm.edit { it.copy(webUrl = v) } },
                label = { Text("Website address") }, placeholder = { Text("https://darebee.com") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            LinkKind.APP -> {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm - Space.xxs),
                    verticalArrangement = Arrangement.spacedBy(Space.xxs),
                ) {
                    KnownLinks.apps.forEach { app ->
                        FilterChip(
                            selected = f.appLink == app.link,
                            // A known website (Darebee) becomes a Website link.
                            onClick = { vm.edit { it.withLink(app.link) } },
                            label = { Text(app.name) },
                        )
                    }
                }
                val app = LinkSpec.decode(f.appLink) as? LinkSpec.App
                if (app != null && KnownLinks.apps.none { it.link == f.appLink }) {
                    Text("Opens: ${Links.describe(context, f.appLink)}", style = BbhType.BodySmall, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onPickInstalledApp) { Text("Another installed app…") }
            }
            LinkKind.VIDEO -> {
                OutlinedTextField(
                    f.channel, { v -> vm.edit { it.copy(channel = v.trim()) } },
                    label = { Text("YouTube channel") }, placeholder = { Text("@yogawithadriene") },
                    supportingText = { Text("A handle like @yogawithadriene, or the channel's address") },
                    isError = f.channel.isNotBlank() && YouTubeChannel.normalize(f.channel) == null,
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Text("Start on this length:", style = BbhType.BodySmall, color = Bbh.TextDim)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm - Space.xxs),
                    verticalArrangement = Arrangement.spacedBy(Space.xxs),
                ) {
                    FilterChip(selected = f.videoLength == null, onClick = { vm.edit { it.copy(videoLength = null) } },
                        label = { Text("Ask each time") })
                    VideoLength.entries.forEach { l ->
                        FilterChip(selected = f.videoLength == l, onClick = { vm.edit { it.copy(videoLength = l) } },
                            label = { Text(l.label) })
                    }
                }
            }
        }

        // Asking which apps are installed isn't free: only again when the link itself changes.
        val line = remember(f.link, f.linkKind, youtubeOn) { preview(context, f, youtubeOn) }
        Text(line, style = BbhType.Caption,
            color = if (f.linkKind == LinkKind.VIDEO && !youtubeOn) Bbh.Hazmat else Bbh.Muted)
    }
}

/** One line: what the quest's open button will do once saved. */
private fun preview(context: Context, f: EditForm, youtubeOn: Boolean): String =
    when (val spec = LinkSpec.decode(f.link)) {
        LinkSpec.None -> when (f.linkKind) {
            LinkKind.NONE -> "No open button on this quest."
            LinkKind.WEB -> "Type an address and tapping ↗ opens it."
            LinkKind.APP -> "Pick an app and tapping ↗ opens it."
            LinkKind.VIDEO -> "Type a channel and tapping ▶ picks a video from it."
        }
        is LinkSpec.Web -> "Tapping ↗ opens ${spec.url.removePrefix("https://").removePrefix("http://")} in the browser."
        is LinkSpec.App -> {
            val installed = Links.installed(context, spec.packageName)
            // Installed: the app's own label (Pianote shows as Musora). Not: the name we know it by.
            val name = KnownLinks.apps.firstOrNull { it.link == f.link }?.name?.takeIf { !installed }
                ?: Links.describe(context, f.link.orEmpty())
            when {
                installed -> "Tapping ↗ opens $name."
                else -> spec.fallback?.let { url ->
                    "Tapping ↗ opens $name. It isn't installed, so for now it opens " +
                        url.removePrefix("https://").removePrefix("http://") + " instead."
                } ?: "Tapping ↗ opens $name. It isn't installed, so for now it opens its Play Store page."
            }
        }
        is LinkSpec.VideoPicker ->
            "Tapping ▶ asks how long you've got" + (spec.length?.let { " (starting on ${it.label})" } ?: "") +
                ", then picks a random ${spec.channel} video that long." +
                if (youtubeOn) "" else " Needs a YouTube key: Settings → Sync & connections. Without one it opens the channel."
    }
