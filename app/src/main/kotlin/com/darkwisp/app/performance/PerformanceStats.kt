package com.darkwisp.app.performance

import android.os.Debug
import android.os.SystemClock
import com.darkwisp.app.BuildConfig
import com.darkwisp.app.images.ImageTraffic
import java.util.concurrent.atomic.AtomicLongArray

/** Only numeric, process-local aggregates. No subscription IDs, URLs, keys or messages. */
internal object PerformanceStats {
    val preview = BuildConfig.BUILD_TYPE == "staging"
    private enum class Metric {
        REQ, REPLAY_SKIP, RETRY, INVALID, EVENT, DUP, DROP, EOSE, EOSE_MS,
        SEED, SKIP, WS_UTF16, WS_BG_UTF16, CLIP_HIT, CLIP_MISS, TRIM, OPEN
    }
    private val values = AtomicLongArray(Metric.entries.size)
    private var start = 0L
    @Volatile private var firstDraw = -1L
    @Volatile private var firstFeed = -1L
    @Volatile var compiled: Boolean? = null
    @Volatile var connections = 0
    @Volatile var offline = false
    private fun add(m: Metric, n: Long = 1) {
        if (preview) values.addAndGet(m.ordinal, n)
    }
    fun started() { if (preview) start = SystemClock.elapsedRealtime() }
    fun drawn() { if (preview && firstDraw < 0) firstDraw = SystemClock.elapsedRealtime() - start }
    fun paint() { if (preview && firstFeed < 0) firstFeed = SystemClock.elapsedRealtime() - start }
    fun seed(n: Int) = add(Metric.SEED, n.toLong())
    fun skipped() = add(Metric.SKIP)
    fun request() = add(Metric.REQ)
    fun coalesced() = add(Metric.REPLAY_SKIP)
    fun retry() = add(Metric.RETRY)
    fun invalid() = add(Metric.INVALID)
    fun dropped() = add(Metric.DROP)
    fun opened() = add(Metric.OPEN)
    fun event(emitted: Boolean) {
        add(Metric.EVENT)
        if (!emitted) add(Metric.DUP)
    }
    fun trim() = add(Metric.TRIM)
    fun received(size: Int) {
        if (!preview) return
        add(Metric.WS_UTF16, size.toLong())
        if (!PerformanceMode.foreground.value) add(Metric.WS_BG_UTF16, size.toLong())
    }
    fun clip(hit: Boolean) = add(if (hit) Metric.CLIP_HIT else Metric.CLIP_MISS)
    fun eose(ms: Long) {
        if (ms >= 0) {
            add(Metric.EOSE)
            add(Metric.EOSE_MS, ms)
        }
    }
    private val imageCounters get() = listOf(ImageTraffic.ram, ImageTraffic.disk, ImageTraffic.misses, ImageTraffic.bytes)
    private var initial = LongArray(4)
    @Synchronized fun reset() {
        Metric.entries.forEach { values.set(it.ordinal, 0L) }
        initial = imageCounters.map { it.get() }.toLongArray()
    }
    @Synchronized fun report(): String {
        if (!preview) return ""
        val runtime = Runtime.getRuntime()
        val image = imageCounters.mapIndexed { i, counter -> counter.get() - initial[i] }
        return listOf(
            "Postilla ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${PerformanceMode.mode.value}",
            "APP → DRAW / FEED ms   ${firstDraw.takeIf { it >= 0 } ?: "–"} / ${firstFeed.takeIf { it >= 0 } ?: "–"}",
            "PSS KiB   ${Debug.getPss()} · JVM KiB   ${(runtime.totalMemory() - runtime.freeMemory()) / 1024}",
            "AOT   ${compiled ?: "–"} · WS   $connections · OFF   $offline",
            "IMG RAM / DISK / MISS / B   ${image.joinToString(" / ")}",
            Metric.entries.chunked(3).joinToString("\n") { row ->
                row.joinToString("   ") { "${it.name} ${values.get(it.ordinal)}" }
            }
        ).joinToString("\n")
    }
}
