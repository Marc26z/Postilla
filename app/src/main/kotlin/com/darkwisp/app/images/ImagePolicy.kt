package com.darkwisp.app.images

import java.net.InetAddress
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.sync.Mutex
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal const val MIB = 1024L * 1024
internal enum class Quality { SMART, SAVE, HIGH }

internal data class ImageSettings(
    val quality: Quality = Quality.SMART,
    val limitMb: Int = 512,
    val wifiOnly: Boolean = true
) {
    fun allowPrefetch(wifi: Boolean, cellularAllowed: Boolean, constrained: Boolean) =
        quality != Quality.SAVE && !constrained && (wifi || (!wifiOnly && cellularAllowed))

    fun pixels(target: Int, ceiling: Int): Int = when (quality) {
        Quality.SAVE -> minOf(target, ceiling * 2 / 3)
        Quality.SMART -> minOf(target, ceiling)
        Quality.HIGH -> minOf(target, ceiling * 2)
    }.coerceAtLeast(1)

    fun bytes(free: Long): Long =
        minOf(limitMb * MIB, (free - 128 * MIB).coerceAtLeast(0) / 4)
}

internal fun sharedImage(url: HttpUrl, privateContext: Boolean, authorized: Boolean) =
    !privateContext && !authorized && !url.hasCredentials()

internal fun sameAvatarUpdated(old: String?, oldTime: Long, new: String?, newTime: Long): Boolean =
    new != null && new == old && newTime > oldTime

internal fun validDimensions(width: Int, height: Int, animated: Boolean = false): Boolean =
    width in 1..32768 && height in 1..32768 &&
        width.toLong() * height <= (if (animated) 16_000_000L else 180_000_000L)

internal fun sampleFor(width: Int, height: Int, edge: Int): Int {
    require(validDimensions(width, height) && edge > 0)
    var sample = 1
    while (maxOf(width, height) / sample > edge) sample *= 2
    return sample
}

internal fun publicAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isSiteLocalAddress || address.isMulticastAddress) return false
    val bytes = address.address
    val first = bytes[0].toInt() and 255
    val second = bytes[1].toInt() and 255
    if (bytes.size == 16) return first in 32..63 && !(first == 32 && second == 2)
    return first in 1..223 && !(first == 100 && second in 64..127) &&
        !(first == 198 && second in 18..19)
}

internal fun remoteImage(value: String): HttpUrl? = value.toHttpUrlOrNull()?.takeIf {
    it.isHttps && it.username.isEmpty() && it.password.isEmpty() &&
        it.host != "localhost" && !it.host.endsWith(".localhost") && !it.host.endsWith(".local")
}

internal fun HttpUrl.hasCredentials() = queryParameterNames.any {
    it.lowercase() in setOf("token", "auth", "access_token", "key", "api_key", "signature", "sig",
        "x-amz-signature", "x-goog-signature", "jwt", "password", "authorization")
}

/** Serialize only requests for the same resource. Waiters recheck Coil after the writer closes.
 * Never share mutable animated drawables, errors or no-store bodies across callers. */
internal class ImageFlights {
    private class Entry(val mutex: Mutex = Mutex(), var users: Int = 0)
    private val entries = mutableMapOf<String, Entry>()
    val joined = AtomicLong()
    suspend fun <T> run(key: String, work: suspend () -> T): T {
        val entry = synchronized(entries) {
            entries.getOrPut(key) { Entry() }.also {
                if (it.users++ > 0) joined.incrementAndGet()
            }
        }
        try {
            entry.mutex.lock()
            try { return work() } finally { entry.mutex.unlock() }
        } finally {
            synchronized(entries) { if (--entry.users == 0) entries.remove(key) }
        }
    }
}
