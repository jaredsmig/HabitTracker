package com.bloombrew.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bloombrew.app.ui.AddScreen
import com.bloombrew.app.ui.BloomTheme
import com.bloombrew.app.ui.CoffeesScreen
import com.bloombrew.app.ui.Espresso
import com.bloombrew.app.ui.LabScreen
import com.bloombrew.app.ui.LabYellow
import com.bloombrew.app.ui.SettingsScreen
import com.bloombrew.app.ui.shrink

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShare(intent)
        setContent { BloomTheme { BloomApp(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.checkUpdate()
    }

    /** A bag photo or some text shared from another app opens the Add screen with it. */
    @Suppress("DEPRECATION")
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type.orEmpty()
        if (type.startsWith("image/")) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else intent.getParcelableExtra(Intent.EXTRA_STREAM)
            uri?.let { vm.sharedPhoto = shrink(this, it) }
        } else {
            vm.sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().take(80)
        }
        vm.selectedId = null
        vm.tab = Tab.ADD
    }
}

@Composable
private fun BloomApp(vm: MainViewModel) {
    BackHandler(enabled = vm.selectedId != null || vm.tab != Tab.COFFEES) {
        if (vm.selectedId != null) vm.selectedId = null else vm.tab = Tab.COFFEES
    }
    Scaffold(
        topBar = { Banners(vm) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = vm.tab == t,
                        onClick = { vm.tab = t; if (t == Tab.COFFEES) vm.selectedId = null },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.COFFEES -> Icons.Filled.LocalCafe
                                    Tab.ADD -> Icons.Filled.AddCircle
                                    Tab.LAB -> Icons.Filled.Science
                                    Tab.SETTINGS -> Icons.Filled.Settings
                                },
                                contentDescription = t.label,
                            )
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (vm.tab) {
                Tab.COFFEES -> CoffeesScreen(vm)
                Tab.ADD -> AddScreen(vm)
                Tab.LAB -> LabScreen(vm)
                Tab.SETTINGS -> SettingsScreen(vm)
            }
        }
    }
    vm.message?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.message = null },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { vm.message = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun Banners(vm: MainViewModel) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        if (vm.updates.isLab) {
            Row(
                Modifier.fillMaxWidth().background(LabYellow).clickable { vm.tab = Tab.LAB }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "BLOOM LAB · " + (vm.updates.labPr?.let { "#$it " } ?: "") + BuildConfig.PREVIEW_TITLE.ifBlank { "test build" },
                    color = Espresso, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                Text("← Bloom", color = Espresso, modifier = Modifier.clickable { vm.updates.openOtherApp() })
            }
        }
        vm.update?.let { u ->
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF2E7D32)).clickable { vm.install(u.apkUrl, u.releaseUrl) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Text("Update ready: Bloom ${u.versionName}. Tap to install.", color = Color.White, fontWeight = FontWeight.SemiBold) }
        }
        vm.busy?.let { label ->
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
