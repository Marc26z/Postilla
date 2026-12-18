package com.darkwisp.app.performance

import android.content.Context
import android.net.ConnectivityManager
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Mode { SMART, SAVE, FAST }

internal object PerformanceMode {
    private val selected = MutableStateFlow(Mode.SMART)
    val mode = selected.asStateFlow()
    val foreground = MutableStateFlow(false)
    val restricted = MutableStateFlow(false)
    @Volatile private var pressureUntil = 0L

    private fun prefs(context: Context) =
        context.getSharedPreferences("postilla_performance", Context.MODE_PRIVATE)

    @Synchronized fun load(context: Context) {
        val stored = prefs(context).getString("mode", null)
        selected.value = Mode.entries.firstOrNull { it.name == stored } ?: Mode.SMART
    }

    @Synchronized fun save(context: Context, value: Mode) {
        prefs(context).edit().putString("mode", value.name).apply()
        selected.value = value
    }

    fun refresh(context: Context) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        restricted.value = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true ||
            cm?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    fun pressure() { pressureUntil = SystemClock.elapsedRealtime() + 60_000L }
    fun constrained() = selected.value == Mode.SAVE || restricted.value || !foreground.value ||
        SystemClock.elapsedRealtime() < pressureUntil
}
