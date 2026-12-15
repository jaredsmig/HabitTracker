package com.breakingbadhabits.app.ui.settings.sections

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.components.LabelWithInfo
import com.breakingbadhabits.app.ui.theme.BbhType

/** Backup: export your progress to a file, or replace it from one. */
@Composable
fun BackupSection(vm: SettingsViewModel) {
    val message by vm.message.collectAsStateWithLifecycle()
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::export)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "BACKUP") {
        LabelWithInfo("Export a copy you control", "Android backs this app up to your Google account " +
            "automatically when Backup is on in the phone's settings, and restores it when you reinstall on a new " +
            "phone. For a copy you control, export a file. The file also lists your XP, level, heat, shields and " +
            "streaks, and how each day scored, so it explains where you stand on its own. Import reads only the " +
            "history and works those out again.", style = BbhType.BodySmall, infoTitle = "Backups")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { exporter.launch(vm.backupFileName()) }) { Text("Export progress") }
            OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                Text("Import…")
            }
        }
        if (AppChannel.isLab) {
            Text("This is BBH Lab: an import here only lasts until Lab closes.", color = Bbh.Hazmat, fontSize = 12.sp)
        }
        message?.let { Text(it, color = Bbh.Crystal, fontSize = 13.sp) }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all progress?") },
            text = { Text("Everything in the app is replaced by what's in the file. Export first if you might want it back.") },
            confirmButton = { TextButton(onClick = { pendingImport = null; vm.import(uri) }) { Text("Replace", color = Bbh.Heat) } },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
            containerColor = Bbh.Surface,
        )
    }
}
