package com.breakingbadhabits.app.ui.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.ui.components.BuildNotesView
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.core.PreviewBuild
import java.time.Duration
import java.time.Instant

@Composable
fun LabScreen(onBackToMain: () -> Unit, vm: LabViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Coming back from the system installer: re-read what's installed.
    LaunchedEffect(lifecycle) {
        var first = true
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!first) vm.refresh()
            first = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.stack),
    ) {
        SystemPanel(Modifier.fillMaxWidth(), title = if (vm.isLab) "SWITCH BUILD" else "FEATURE LAB", accent = Bbh.Hazmat) {
            if (vm.isLab) {
                Text("Pick another feature to try. It installs over this test build; your real app is untouched.")
                Button(onClick = onBackToMain,
                    colors = ButtonDefaults.buttonColors(containerColor = Bbh.Hazmat, contentColor = Color.Black)) {
                    Text("← Back to main app")
                }
            } else {
                Text("Every change I make arrives as a pull request with its own build. They're listed here; " +
                    "you install and update them inside BBH Lab, a separate test app with a hazard banner that " +
                    "starts from a copy of your progress and saves nothing. Like one? Merge the PR and it ships " +
                    "here as an update.")
                if (ui.lab.installed) {
                    Text("BBH Lab is installed" + (ui.lab.labPr?.let { " · running PR #$it" } ?: ""),
                        color = Bbh.Hazmat, fontSize = 13.sp)
                    OutlinedButton(onClick = { vm.openLab() }) { Text("Open BBH Lab") }
                } else {
                    Text("BBH Lab isn't installed. Tap Download on a build: its page opens in your browser. Tap " +
                        "the .apk file there, then open it to install. After that, builds install inside Lab.", color = Bbh.Hazmat, fontSize = 13.sp)
                }
            }
            if (vm.isLab && !ui.canInstall) {
                Text("First, allow this app to install apps (Android asks once).", color = Bbh.Hazmat, fontSize = 13.sp)
                OutlinedButton(onClick = vm::allowInstalls) { Text("Allow installs") }
            }
        }

        when {
            ui.loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Looking for builds…", style = BbhType.BodySmall, color = Bbh.Muted)
            }
            ui.builds.isEmpty() -> EmptyState(
                emoji = "⚗️",
                title = "No feature builds right now",
                body = "When a new feature is opened as a pull request, its test build shows up here.",
            )
        }
        ui.error?.let { Text(it, color = Bbh.Heat) }

        ui.builds.forEach { build ->
            BuildCard(
                build = build,
                inLab = vm.isInLab(build),
                stale = vm.isStale(build),
                isLab = vm.isLab,
                installing = ui.installingPr == build.pr,
                labInstalled = ui.lab.installed,
                onTry = { vm.tryBuild(build) },
                onPr = { vm.openPr(build.pr) },
            )
        }

        TextButton(onClick = vm::refresh) { Text("Refresh", color = Bbh.Crystal) }
        Text("Version ${vm.version}", color = Bbh.TextDim, fontSize = 11.sp, fontFamily = SystemFont)
    }
}

@Composable
private fun BuildCard(
    build: PreviewBuild,
    inLab: Boolean,
    stale: Boolean,
    isLab: Boolean,
    installing: Boolean,
    labInstalled: Boolean,
    onTry: () -> Unit,
    onPr: () -> Unit,
    notesVm: BuildNotesViewModel = hiltViewModel(),
) {
    // The notes are fetched from GitHub on first opening, then kept for the session.
    var showNotes by rememberSaveable(build.pr) { mutableStateOf(false) }
    val allNotes by notesVm.notes.collectAsStateWithLifecycle()
    LaunchedEffect(showNotes, build.pr) {
        if (showNotes) notesVm.load(build.pr, build.branch)
    }
    SystemPanel(Modifier.fillMaxWidth(), accent = if (inLab) Bbh.Hazmat else Bbh.Crystal) {
        Text(build.label, style = BbhType.Title)
        if (stale) Text("A newer build of this feature is ready.", color = Bbh.Hazmat, fontSize = 13.sp)
        Text(
            listOfNotNull(
                "PR #${build.pr}",
                build.branch.takeIf { it.isNotBlank() },
                ago(build.builtAt),
                build.speed.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            color = Bbh.Muted, style = BbhType.Caption,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = when {
                installing -> "Downloading…"
                !isLab && !labInstalled -> "Download"
                !isLab && stale -> "Update in Lab"
                !isLab -> "Open in Lab"
                stale -> "Update to newer build"
                inLab -> "Running now"
                else -> "Try it"
            }
            Button(onClick = onTry, enabled = !installing && (!isLab || stale || !inLab)) { Text(label) }
            OutlinedButton(onClick = onPr) { Text("Review & merge") }
        }
        TextButton(onClick = { showNotes = !showNotes }) {
            Text(if (showNotes) "Hide notes ▴" else "Notes ▾", color = Bbh.Crystal)
        }
        if (showNotes) {
            BuildNotesView(
                state = allNotes[build.pr],
                color = Bbh.Text,
                codeBackground = Bbh.SurfaceHigh,
                onRetry = { notesVm.load(build.pr, build.branch) },
            )
        }
    }
}

private fun ago(iso: String): String? = runCatching {
    val d = Duration.between(Instant.parse(iso), Instant.now())
    when {
        d.toMinutes() < 1 -> "just now"
        d.toMinutes() < 60 -> "${d.toMinutes()}m ago"
        d.toHours() < 24 -> "${d.toHours()}h ago"
        else -> "${d.toDays()}d ago"
    }
}.getOrNull()
