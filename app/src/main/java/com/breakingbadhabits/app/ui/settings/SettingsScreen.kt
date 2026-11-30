package com.breakingbadhabits.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.snapshot.SnapshotStore
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.AppTheme
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont
import com.breakingbadhabits.app.ui.theme.paletteFor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val store: SnapshotStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val popupStyle: StateFlow<PopupStyle> =
        settings.popupStyle.stateIn(viewModelScope, SharingStarted.Eagerly, PopupStyle.SYSTEM_CARD)

    fun setPopupStyle(style: PopupStyle) {
        viewModelScope.launch { settings.setPopupStyle(style) }
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun setTheme(theme: AppTheme) {
        Bbh.theme = theme
        viewModelScope.launch { settings.setTheme(theme) }
    }

    fun backupFileName() = "breaking-bad-habits-${LocalDate.now()}.json"

    fun export(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching {
                val text = store.encode(store.build())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                }
                "Progress exported."
            }.getOrElse { "Export failed: ${it.message}" }
        }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                }
                val snap = store.decode(text)
                require(snap.habits.isNotEmpty()) { "that file has no quests in it" }
                store.replaceAll(snap)
                "Imported ${snap.habits.size} quests and ${snap.checkins.size} check-ins."
            }.getOrElse { "Import failed: ${it.message}" }
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val message by vm.message.collectAsStateWithLifecycle()
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::export)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "LOOK") {
            AppTheme.entries.forEach { theme ->
                val selected = Bbh.theme == theme
                val p = paletteFor(theme)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .border(1.dp, if (selected) Bbh.Crystal else Bbh.Outline, RoundedCornerShape(8.dp))
                        .clickable { vm.setTheme(theme) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(p.background, p.surfaceHigh, p.elementGreen, p.crystal).forEach {
                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)).background(it))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(theme.label + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold)
                        Text(theme.blurb, color = Bbh.TextDim, fontSize = 12.sp)
                    }
                }
            }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "XP POPUPS") {
            PopupStyle.entries.forEach { style ->
                val selected = popupStyle == style
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .border(1.dp, if (selected) Bbh.Crystal else Bbh.Outline, RoundedCornerShape(8.dp))
                        .clickable { vm.setPopupStyle(style) }.padding(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(style.label + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold)
                        Text(style.blurb, color = Bbh.TextDim, fontSize = 12.sp)
                    }
                }
            }
        }

        SystemPanel(Modifier.fillMaxWidth(), title = "BACKUP") {
            Text("Android backs this app up to your Google account automatically when Backup is on in the " +
                "phone's settings, and restores it when you reinstall on a new phone. For a copy you control, " +
                "export a file:", fontSize = 13.sp)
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

        SystemPanel(Modifier.fillMaxWidth(), title = "ABOUT") {
            Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontFamily = SystemFont, fontSize = 12.sp)
            Text("Channel: ${BuildConfig.UPDATE_CHANNEL}", fontFamily = SystemFont, fontSize = 12.sp, color = Bbh.TextDim)
        }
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
