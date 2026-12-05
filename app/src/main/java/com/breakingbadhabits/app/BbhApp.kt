package com.breakingbadhabits.app

import android.app.Application
import com.breakingbadhabits.app.data.HabitRepository
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.util.GameClock
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@HiltAndroidApp
class BbhApp : Application() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var habits: dagger.Lazy<HabitRepository>

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // When the day ends (Settings → Game rules), known before any screen or reminder asks
        // what today is. One small DataStore read.
        runCatching { GameClock.setHour(runBlocking { settings.dayEndHour.first() }) }
        scope.launch {
            settings.dayEndHour.drop(1).collect { hour ->
                GameClock.setHour(hour)
                habits.get().refreshToday()
            }
        }
    }
}
