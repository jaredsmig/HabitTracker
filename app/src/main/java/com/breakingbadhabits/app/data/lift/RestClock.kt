package com.breakingbadhabits.app.data.lift

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.breakingbadhabits.core.RestTimer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The rest timer between sets. App-wide, so it keeps running while you look at an exercise's
 * history or the home screen. It is two timestamps (core RestTimer), never a counter, so the
 * time left is right however long the phone was locked. When it runs out the phone buzzes, if
 * the app is still running; there is no notification.
 */
@Singleton
class RestClock @Inject constructor(@ApplicationContext private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _timer = MutableStateFlow<RestTimer?>(null)
    val timer: StateFlow<RestTimer?> = _timer.asStateFlow()

    fun start(seconds: Int, exerciseId: Long?) {
        if (seconds <= 0) return skip()
        set(RestTimer.start(System.currentTimeMillis(), seconds, exerciseId))
    }

    /** ±15 s and the like. Taking off more than is left ends it. */
    fun adjust(seconds: Int) {
        val t = _timer.value ?: return
        val next = t.adjust(seconds, System.currentTimeMillis())
        if (next.finished(System.currentTimeMillis())) skip() else set(next)
    }

    fun skip() {
        job?.cancel()
        _timer.value = null
    }

    private fun set(t: RestTimer) {
        job?.cancel()
        _timer.value = t
        job = scope.launch {
            delay(t.remainingMillis(System.currentTimeMillis()))
            if (_timer.value == t) {
                _timer.value = null
                buzz()
            }
        }
    }

    /** Two short pulses. Silent if the phone can't, or won't, vibrate. */
    private fun buzz() {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 150, 350), -1))
        }
    }
}
