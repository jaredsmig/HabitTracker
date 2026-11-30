package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.settings.agoText
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.SystemFont

/** About: which version this is, and (in the real app) whether a newer one is out. */
@Composable
fun AboutSection(vm: SettingsViewModel) {
    val updateStatus by vm.updateStatus.collectAsStateWithLifecycle()

    SystemPanel(Modifier.fillMaxWidth(), title = "ABOUT") {
        Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontFamily = SystemFont, fontSize = 12.sp)
        Text("Channel: ${BuildConfig.UPDATE_CHANNEL}", fontFamily = SystemFont, fontSize = 12.sp, color = Bbh.TextDim)
        if (AppChannel.isProduction) {
            val latest = updateStatus.latest
            Text(
                when {
                    updateStatus.checking -> "Checking for updates…"
                    latest == null && updateStatus.checkedAt == null -> "Not checked for updates yet"
                    latest == null -> "Couldn't read the newest version"
                    latest.versionCode > BuildConfig.VERSION_CODE -> "Update available: ${latest.versionName}. Use the banner at the top."
                    else -> "Up to date (newest is ${latest.versionName})"
                } + (updateStatus.checkedAt?.let { " · checked " + agoText(it) } ?: ""),
                fontSize = 13.sp,
            )
            updateStatus.error?.let { Text(it, color = Bbh.Hazmat, fontSize = 12.sp) }
            OutlinedButton(onClick = vm::checkForUpdates, enabled = !updateStatus.checking) {
                Text("Check for updates")
            }
        }
    }
}
