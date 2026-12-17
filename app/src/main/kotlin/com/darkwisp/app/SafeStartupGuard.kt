package com.darkwisp.app

import android.content.Context

/** Version-scoped recovery latch; no account or background settings are changed. */
internal data class CrashLoopState(
    val version: Int = -1,
    val lastCrashMs: Long = 0L,
    val count: Int = 0,
    val recoveryRequired: Boolean = false
) {
    fun shouldRecover(currentVersion: Int): Boolean =
        version == currentVersion && recoveryRequired

    fun afterCrash(currentVersion: Int, nowMs: Long): CrashLoopState {
        if (shouldRecover(currentVersion)) return this
        val recent = version == currentVersion && count > 0 &&
            nowMs >= lastCrashMs && nowMs - lastCrashMs <= WINDOW_MS
        val next = if (recent) 2 else 1
        return CrashLoopState(currentVersion, nowMs, next, next >= 2)
    }

    // One explicit normal retry; another rapid crash restores recovery.
    fun afterRetry(currentVersion: Int, nowMs: Long): CrashLoopState =
        if (shouldRecover(currentVersion)) CrashLoopState(currentVersion, nowMs, 1, false)
        else CrashLoopState(currentVersion)

    companion object {
        const val WINDOW_MS = 5 * 60 * 1000L
    }
}

internal object SafeStartupGuard {
    private const val PREFS = "postilla_safe_startup"
    private var normalToken: Any? = null
    private var fatalRecorded = false

    @Synchronized
    fun enterNormal(token: Any) {
        if (!fatalRecorded) normalToken = token
    }

    @Synchronized
    fun leaveNormal(token: Any) {
        if (normalToken === token) normalToken = null
    }

    fun shouldRecover(context: Context): Boolean =
        runCatching { read(context).shouldRecover(BuildConfig.VERSION_CODE) }.getOrDefault(false)

    @Synchronized
    fun recordFatalCrash(context: Context) {
        if (normalToken == null || fatalRecorded) return
        fatalRecorded = true
        normalToken = null
        // Commit before the platform terminates this process. No exception
        // text or user identifiers are persisted in the recovery state.
        runCatching { persist(context, read(context).afterCrash(BuildConfig.VERSION_CODE, System.currentTimeMillis())) }
    }

    fun requestNormalRetry(context: Context): Boolean =
        runCatching {
            persist(context, read(context).afterRetry(BuildConfig.VERSION_CODE, System.currentTimeMillis()))
        }.getOrDefault(false)

    private fun read(context: Context): CrashLoopState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return CrashLoopState(
            version = prefs.getInt("version", -1),
            lastCrashMs = prefs.getLong("last_crash_ms", 0L),
            count = prefs.getInt("count", 0),
            recoveryRequired = prefs.getBoolean("recovery_required", false)
        )
    }

    private fun persist(context: Context, state: CrashLoopState): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("version", state.version)
            .putLong("last_crash_ms", state.lastCrashMs)
            .putInt("count", state.count)
            .putBoolean("recovery_required", state.recoveryRequired)
            .commit()
}
