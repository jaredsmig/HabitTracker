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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SystemPanel(Modifier.fillMaxWidth(), title = if (vm.isLab) "SWITCH BUILD" else "FEATURE LAB", accent = Bbh.Hazmat) {
            if (vm.isLab) {
                Text("Pick another feature to try. It installs over this test build; your real app is untouched.")
                Button(onClick = onBackToMain,
                    colors = ButtonDefaults.buttonColors(containerColor = Bbh.Hazmat, contentColor = Color.Black)) {
                    Text("← Back to main app")
                }
            } else {
                Text("Every change I make arrives as a pull request with its own build. Pick one to try it in " +
                    "BBH Lab — a separate test app with a hazard banner that starts from a copy of your progress " +
                    "and saves nothing. Like it? Merge the PR and it ships here as an update.")
                if (ui.lab.installed) {
                    Text("BBH Lab is installed" + (ui.lab.labPr?.let { " · running PR #$it" } ?: ""),
                        color = Bbh.Hazmat, fontSize = 13.sp)
                    OutlinedButton(onClick = { vm.openLab() }) { Text("Open BBH Lab") }
                }
            }
            if (!ui.canInstall) {
                Text("First, allow this app to install apps (Android asks once).", color = Bbh.Hazmat, fontSize = 13.sp)
                OutlinedButton(onClick = vm::allowInstalls) { Text("Allow installs") }
            }
        }

        when {
            ui.loading -> CircularProgressIndicator()
            ui.builds.isEmpty() -> Text("No feature builds right now. When I open a PR, it shows up here.", color = Bbh.TextDim)
        }
        ui.error?.let { Text(it, color = Bbh.Heat) }

        ui.builds.forEach { build ->
            BuildCard(
                build = build,
                inLab = vm.isInLab(build),
                stale = vm.isStale(build),
                isLab = vm.isLab,
                installing = ui.installingPr == build.pr,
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
        Text(build.label, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (stale) Text("A newer build of this feature is ready.", color = Bbh.Hazmat, fontSize = 13.sp)
        Text(
            listOfNotNull(
                "PR #${build.pr}",
                build.branch.takeIf { it.isNotBlank() },
                ago(build.builtAt),
                build.speed.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            color = Bbh.TextDim, fontSize = 12.sp, fontFamily = SystemFont,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = when {
                installing -> "Downloading…"
                stale -> "Update to newer build"
                isLab && inLab -> "Running now"
                inLab -> "Open in Lab"
                else -> "Try it"
            }
            Button(onClick = onTry, enabled = !installing && (stale || !(isLab && inLab))) { Text(label) }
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
