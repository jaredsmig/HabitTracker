package com.breakingbadhabits.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.breakingbadhabits.app.ui.nav.AppRoot
import com.breakingbadhabits.app.ui.theme.BbhTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
