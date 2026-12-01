package com.bloombrew.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bloombrew.app.MainViewModel
import com.bloombrew.core.CoffeeEntry
import com.bloombrew.core.ProfileSource

@Composable
fun CoffeesScreen(vm: MainViewModel) {
    val selected = vm.selected
    if (selected != null) { CoffeeDetail(vm, selected); return }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            OutlinedButton(onClick = { vm.refresh() }) { Text("Refresh") }
            OutlinedButton(onClick = { vm.syncBottomless() }, enabled = vm.bottomless.configured) { Text("Bottomless") }
            if (vm.coffees.any { it.needsSaving }) Button(onClick = { vm.saveAllPending() }) { Text("Save new") }
        }
        if (vm.coffees.isEmpty()) {
            Text(
                if (!vm.github.configured) "No coffees yet. Add one, or set up Bottomless in Settings. " +
                    "Until a GitHub token is added (Settings), coffees stay on this phone and only Fellow Drops and Bloom's starter profiles are available; Claude designs once it can see them."
                else "No coffees yet. Tap Add, or Bottomless to pull in your recent orders.",
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 24.dp),
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(vm.coffees, key = { it.id }) { c -> CoffeeRow(c) { vm.selectedId = c.id } }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoffeeRow(c: CoffeeEntry, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp)) {
            Text(c.name.ifBlank { "Unnamed coffee" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (c.roaster.isNotBlank()) Text(c.roaster, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (c.fellowDrop) Chip("Fellow Drop", sourceColor(ProfileSource.FELLOW))
                if (c.via == "bottomless") Chip("Bottomless", Color(0xFF8D6E63))
                when {
                    c.redo -> Chip("Redo asked", Color(0xFFEF6C00))
                    c.needsDesign -> Chip("Waiting for Claude", Color(0xFF757575))
                    c.needsSaving -> Chip("Ready to save", sourceColor(ProfileSource.CLAUDE))
                    else -> Chip("Links ready", sourceColor(ProfileSource.FELLOW))
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, color: Color) {
    Surface(color = color, shape = RoundedCornerShape(50)) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun CoffeeDetail(vm: MainViewModel, c: CoffeeEntry) {
    val context = LocalContext.current
    var feedback by remember(c.id) { mutableStateOf(c.feedback) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { vm.selectedId = null }) { Text("← All coffees") }
        Text(c.name.ifBlank { "Unnamed coffee" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        val facts = listOf(c.roaster, c.origin, c.region, c.process, c.variety, c.altitudeMasl?.let { "$it m" }.orEmpty(), c.roastLevel.let { if (it.isBlank()) "" else "$it roast" })
            .filter { it.isNotBlank() }.joinToString(" · ")
        if (facts.isNotBlank()) Text(facts, style = MaterialTheme.typography.bodyMedium)
        if (c.tastingNotes.isNotBlank()) Text("Notes: ${c.tastingNotes}", style = MaterialTheme.typography.bodyMedium)
        if (c.research.isNotBlank()) Text(c.research, style = MaterialTheme.typography.bodySmall)

        ProfileCard(
            machine = "Aiden",
            source = c.aiden?.source, summary = c.aiden?.profile?.summary(), why = c.aiden?.why, link = c.aiden?.link,
            reference = c.aiden?.reference, context = context,
        )
        ProfileCard(
            machine = "Espresso Series 1",
            source = c.espresso?.source, summary = c.espresso?.profile?.summary(), why = c.espresso?.why, link = c.espresso?.link,
            reference = c.espresso?.reference, context = context,
        )

        if (c.needsSaving) Button(onClick = { vm.saveToMachines(c, includeStarters = false) }, modifier = Modifier.fillMaxWidth()) {
            Text("Save to my machines and make links")
        }
        val startersUnsaved = (c.aiden?.source == ProfileSource.STARTER && c.aiden?.link == null) ||
            (c.espresso?.source == ProfileSource.STARTER && c.espresso?.link == null)
        if (startersUnsaved) OutlinedButton(onClick = { vm.saveToMachines(c, includeStarters = true) }, modifier = Modifier.fillMaxWidth()) {
            Text("Can't wait? Save the starters now")
        }

        Text("How did it taste?", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(feedback, { feedback = it }, Modifier.fillMaxWidth(), placeholder = { Text("e.g. sour and thin, or bitter finish") }, minLines = 2)
        OutlinedButton(onClick = { vm.askRedo(c, feedback) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (c.redo) "Redo already asked: update the note" else "Ask Claude to redesign with this")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProfileCard(machine: String, source: ProfileSource?, summary: String?, why: String?, link: String?, reference: String?, context: Context) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(machine, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (source != null) Chip(source.label, sourceColor(source))
            }
            if (summary == null) { Text("Not designed yet."); return@Column }
            Text(summary, style = MaterialTheme.typography.bodyMedium)
            if (!why.isNullOrBlank()) Text(why, style = MaterialTheme.typography.bodySmall)
            if (source == ProfileSource.FELLOW && !reference.isNullOrBlank()) Text("Straight from Fellow: $reference", style = MaterialTheme.typography.bodySmall)
            if (link != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { open(context, link) }) { Text("Open in Fellow") }
                    OutlinedButton(onClick = { copy(context, link) }) { Text("Copy link") }
                }
            } else if (source == ProfileSource.STARTER) {
                Text("Claude replaces this starter on its next run.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun open(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun copy(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("brew.link", text))
}
