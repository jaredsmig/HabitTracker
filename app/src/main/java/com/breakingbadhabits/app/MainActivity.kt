package com.breakingbadhabits.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.breakingbadhabits.app.ui.nav.AppRoot
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    @Inject lateinit var settings: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tiny local reads, done before the first frame so the saved look doesn't flash in late.
        runBlocking {
            Bbh.theme = settings.theme.first()
            Bbh.density = settings.rowDensity.first()
            Bbh.frame = settings.panelFrame.first()
            Bbh.design = settings.design.first()
        }
        enableEdgeToEdge()
        setContent {
            BbhTheme {
                AppRoot(vm, onBackToMain = {
                    // Leave the Lab for the real app; this process (and its in-memory data) goes.
                    if (vm.openProduction()) finishAndRemoveTask()
                })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }
}
