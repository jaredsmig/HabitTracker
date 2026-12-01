package com.breakingbadhabits.app.ui.edit

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.ui.components.HintLine
import com.breakingbadhabits.app.ui.components.Stepper
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.app.util.Links
import com.breakingbadhabits.core.AppNames
import com.breakingbadhabits.core.AutoRule

/** The two apps the owner asked for, offered in one tap. */
private val SUGGESTED = listOf("com.drumeo", "com.duolingo")

/**
 * "Time in an app": which app (Pianote and Duolingo in one tap, or any installed app with an
 * icon), how many minutes a day, and whether usage access is on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppTimePicker(f: EditForm, vm: EditHabitViewModel) {
    val context = LocalContext.current
    val access by vm.usageAccess.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshUsageAccess() }

    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        HintLine("Done after enough minutes in an app", "Completes once the app has been open on screen for " +
            "the minutes below that day, counted from midnight. Android's usage access tells the app this.\n\n" +
            "Private: only the minutes for the app you pick are kept, one number a day. They never leave " +
            "this phone and are never logged. No list of your apps is saved.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm - Space.xxs)) {
            SUGGESTED.forEach { pkg ->
                FilterChip(selected = f.appPackage == pkg, onClick = { vm.edit { it.copy(appPackage = pkg) } },
                    label = { Text(AppNames.of(pkg)) })
            }
        }
        if (f.appPackage.isNotEmpty()) {
            val name = remember(f.appPackage) { label(context, f.appPackage) }
            val icon = remember(f.appPackage) { icon(context, f.appPackage) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon?.let { Image(it, null, Modifier.size(28.dp)); Spacer(Modifier.width(Space.sm)) }
                Column {
                    Text("Watching: $name", style = BbhType.BodySmall, fontWeight = FontWeight.SemiBold)
                    if (icon == null) {
                        Text("Not installed on this phone yet.", style = BbhType.Caption, color = Bbh.Hazmat)
                    }
                }
            }
        }
        TextButton(onClick = { picking = true }) { Text("Another installed app…") }
        Stepper(
            "Minutes a day", f.appMinutes,
            onMinus = { vm.edit { it.copy(appMinutes = (it.appMinutes - if (it.appMinutes > 5) 5 else 1).coerceAtLeast(1)) } },
            onPlus = { vm.edit { it.copy(appMinutes = (it.appMinutes + 5).coerceAtMost(AutoRule.AppTime.MAX_MINUTES)) } },
        )
        if (!access) {
            Text("Needs usage access. Turn it on for this app, then come back.", style = BbhType.BodySmall,
                color = Bbh.Hazmat)
            Button(onClick = { vm.openUsageAccess(context) }) { Text("Turn on usage access") }
        } else {
            Text("✓ Usage access is on", style = BbhType.Caption, color = Bbh.Success)
        }
    }

    if (picking) {
        // Label and icon of every launchable app, read only while this list is open; nothing is kept.
        val apps = remember { Links.launchableApps(context) }
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Time in which app?") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(apps, key = { it.first }) { (pkg, name) ->
                        val img = remember(pkg) { icon(context, pkg) }
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                vm.edit { it.copy(appPackage = pkg) }
                                picking = false
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (img != null) Image(img, null, Modifier.size(32.dp)) else Box(Modifier.size(32.dp))
                            Spacer(Modifier.width(Space.md))
                            Text(name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            containerColor = Bbh.Surface1,
        )
    }
}

/** The installed app's own label, or the name we know it by. */
private fun label(context: Context, pkg: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(AppNames.of(pkg))

/** The app's launcher icon, or null when it isn't installed. */
private fun icon(context: Context, pkg: String): ImageBitmap? = runCatching {
    context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
}.getOrNull()
