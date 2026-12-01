package com.bloombrew.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bloombrew.app.BuildConfig
import com.bloombrew.app.MainViewModel
import com.bloombrew.app.data.PullRequest
import com.bloombrew.app.data.Vault
import com.bloombrew.core.PreviewBuild

@Composable
fun LabScreen(vm: MainViewModel) {
    LaunchedEffect(Unit) { vm.loadLab() }
    var notesFor by remember { mutableStateOf<PullRequest?>(null) }
    var confirmMerge by remember { mutableStateOf<PullRequest?>(null) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Lab builds", style = MaterialTheme.typography.headlineSmall)
        Text("Every open pull request is a feature you can try. Try it installs that build into Bloom Lab (yellow icon), beside the real app. " +
            "Like it? Review & merge ships it here as an update and removes the Lab build.", style = MaterialTheme.typography.bodyMedium)
        vm.labError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedButton(onClick = { vm.loadLab() }) { Text("Refresh") }
        if (vm.labBuilds.isEmpty() && vm.pulls.isEmpty() && vm.labError == null) Text("No open features right now.")

        val byPr = vm.labBuilds.associateBy { it.pr }
        vm.pulls.forEach { pr -> LabCard(vm, pr, byPr[pr.number], onNotes = { notesFor = pr }, onMerge = { confirmMerge = pr }) }
        // Builds whose PR the token can't list (shouldn't happen, but keep them reachable).
        vm.labBuilds.filter { b -> vm.pulls.none { it.number == b.pr } }.forEach { b ->
            LabCard(vm, PullRequest(number = b.pr, title = b.label, htmlUrl = b.releaseUrl), b, onNotes = {}, onMerge = {})
        }
        if (vm.updates.isLab) OutlinedButton(onClick = { vm.updates.openOtherApp() }) { Text("← Back to Bloom") }
        else vm.updates.labInstalledVersion()?.let { v ->
            OutlinedButton(onClick = { vm.updates.openOtherApp() }) { Text("Open Bloom Lab ($v)") }
        }
        Spacer(Modifier.height(24.dp))
    }

    notesFor?.let { pr ->
        AlertDialog(
            onDismissRequest = { notesFor = null },
            title = { Text(pr.title) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(pr.body?.ifBlank { null } ?: "No notes on this PR.") } },
            confirmButton = { TextButton(onClick = { notesFor = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { vm.updates.openUrl(pr.htmlUrl) }) { Text("Open on GitHub") } },
        )
    }
    confirmMerge?.let { pr ->
        AlertDialog(
            onDismissRequest = { confirmMerge = null },
            title = { Text("Merge \"${pr.title}\"?") },
            text = { Text("This ships it to the real Bloom app. CI deletes the Lab build and publishes the update; Bloom offers it in a few minutes.") },
            confirmButton = { Button(onClick = { vm.merge(pr.number, pr.title); confirmMerge = null }) { Text("Merge") } },
            dismissButton = { TextButton(onClick = { confirmMerge = null }) { Text("Not yet") } },
        )
    }
}

@Composable
private fun LabCard(vm: MainViewModel, pr: PullRequest, build: PreviewBuild?, onNotes: () -> Unit, onMerge: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(pr.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "#${pr.number} · " + when {
                    build == null -> "no Lab build yet (still building, or nothing to install)"
                    build.isCurrent -> "running in Bloom Lab now · ${build.versionName}"
                    else -> build.versionName.ifBlank { "build ready" }
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (build != null) Button(onClick = { vm.install(build.apkAssetUrl, build.releaseUrl) }) { Text(if (build.isCurrent) "Reinstall" else "Try it") }
                OutlinedButton(onClick = onNotes) { Text("Notes") }
            }
            OutlinedButton(onClick = onMerge, modifier = Modifier.fillMaxWidth()) { Text("Review & merge") }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val v = vm.vaultVersion // recompose after saves
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Text("Logins are stored only on this phone, encrypted with a key that can't leave it. They never go into the repo, the inbox, or Claude's runs.",
            style = MaterialTheme.typography.bodySmall)

        Section("GitHub (required)", "A fine-grained token for ${vm.github.repoName} with Contents and Pull requests set to Read and write. It's how Bloom reads its inbox, its updates and the Lab list.")
        SecretField(vm, Vault.Slot.GITHUB_TOKEN, "Token", password = true)

        HorizontalDivider()
        Section("Fellow", "Your Fellow app login. Used to save profiles to your Aiden and Series 1 and to make brew.link import links.")
        SecretField(vm, Vault.Slot.FELLOW_EMAIL, "Email", password = false)
        SecretField(vm, Vault.Slot.FELLOW_PASSWORD, "Password", password = true)
        OutlinedButton(onClick = { vm.testFellow() }, enabled = vm.fellow.configured) { Text("Test Fellow login") }

        HorizontalDivider()
        Section("Bottomless", "Your Bottomless login. Bloom reads your recent orders and adds each new coffee.")
        SecretField(vm, Vault.Slot.BOTTOMLESS_EMAIL, "Email", password = false)
        SecretField(vm, Vault.Slot.BOTTOMLESS_PASSWORD, "Password", password = true)

        HorizontalDivider()
        Text("Bloom ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.UPDATE_CHANNEL}", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { vm.checkUpdate(); vm.message = "Checked for updates." }) { Text("Check for update") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(body, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun SecretField(vm: MainViewModel, slot: Vault.Slot, label: String, password: Boolean) {
    var text by remember(slot) { mutableStateOf("") }
    val saved = vm.vault.has(slot)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            text, { text = it }, Modifier.weight(1f),
            label = { Text(if (saved) "$label (saved ✓)" else label) },
            singleLine = true,
            visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Email),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { vm.saveSecret(slot, text); text = "" }, enabled = text.isNotBlank()) { Text("Save") }
        if (saved) OutlinedButton(onClick = { vm.clearSecret(slot) }) { Text("Remove") }
    }
}
