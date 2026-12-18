@file:OptIn(coil3.annotation.ExperimentalCoilApi::class)

package com.darkwisp.app.images

import android.content.Context
import android.net.ConnectivityManager
import android.os.PowerManager
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.intercept.Interceptor
import coil3.network.CacheStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.httpHeaders
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.Options
import coil3.request.SuccessResult
import com.darkwisp.app.relay.ConnectivityFlow
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath

internal object PublicImages : Interceptor, CacheStrategy {
    private val policy = CacheControlCacheStrategy()
    private val mutableSettings = MutableStateFlow(ImageSettings())
    val settings = mutableSettings.asStateFlow()
    private val serial = AtomicLong()
    private val refresh = LinkedHashMap<String, Long>()
    private val versions = MutableStateFlow<Map<String, Long>>(emptyMap())
    val avatarVersions = versions.asStateFlow()

    // Keep only freshness metadata. Coil owns all encoded data and decoded bitmaps.
    private data class Lease(val until: Long, val generation: Long)
    private val leases = LinkedHashMap<String, Lease>(128, 0.75f, true)
    private fun <T> LinkedHashMap<String, T>.trim(limit: Int) {
        while (size > limit) remove(keys.first())
    }

    private fun prefs(context: Context) = context.getSharedPreferences("postilla_images", Context.MODE_PRIVATE)

    @Synchronized fun load(context: Context): ImageSettings {
        val p = prefs(context)
        return ImageSettings(
            Quality.entries.getOrNull(p.getInt("quality", 0)) ?: Quality.SMART,
            p.getInt("limit", 512).takeIf { it in listOf(256, 512, 1024, 2048) } ?: 512,
            p.getBoolean("wifi", true)
        ).also { mutableSettings.value = it }
    }

    @Synchronized fun save(context: Context, value: ImageSettings) {
        prefs(context).edit().putInt("quality", value.quality.ordinal)
            .putInt("limit", value.limitMb).putBoolean("wifi", value.wifiOnly).apply()
        mutableSettings.value = value
    }

    fun disk(context: Context): DiskCache? {
        val bytes = load(context).bytes(context.cacheDir.usableSpace)
        if (bytes < 8 * MIB) return null
        return DiskCache.Builder().directory(context.cacheDir.resolve("image_cache").toOkioPath())
            .maxSizeBytes(bytes).build()
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        val loader = SingletonImageLoader.get(context)
        loader.diskCache?.clear()
        loader.memoryCache?.clear()
        synchronized(this@PublicImages) { leases.clear() }
        // Only the obsolete account avatar files created by ProfileRepository.
        context.filesDir.resolve("avatars").listFiles()?.filter {
            it.name.matches(Regex("[a-fA-F0-9]{64}(\\.url)?")) && it.isFile
        }?.forEach { it.delete() }
        Unit
    }

    @Synchronized fun changedAvatar(url: String) {
        if (remoteImage(url) == null) return
        leases.remove(url)
        refresh[url] = serial.incrementAndGet()
        refresh.trim(512)
        versions.value = LinkedHashMap(versions.value).apply {
            put(url, serial.get())
            trim(512)
        }
    }

    // Memory hits must not bypass mandatory revalidation or keep a mutable URL forever.
    @Synchronized private fun rememberResponse(url: String, response: NetworkResponse) {
        val headers = response.headers
        val control = headers.getAll("Cache-Control").joinToString(",").lowercase()
        val age = headers["Age"]?.toLongOrNull()?.coerceAtLeast(0) ?: 0
        val lifetime = Regex("""(?:^|,)\s*max-age\s*=\s*"?(\d+)""").find(control)
            ?.groupValues?.get(1)?.toLongOrNull() ?: if (headers["Expires"] == null) 300L else 0L
        if (control.contains("no-cache") || control.contains("no-store") ||
            headers["Expires"] != null || age >= lifetime) {
            leases.remove(url)
            return
        }
        val until = response.responseMillis + minOf(300L, lifetime - age) * 1000
        if (until > System.currentTimeMillis()) {
            leases[url] = Lease(until, leases[url]?.generation ?: serial.incrementAndGet())
            leases.trim(2048)
        }
    }

    // Without an origin freshness policy, use a bounded lifetime. Never override an explicit directive.
    private fun withFreshness(response: NetworkResponse): NetworkResponse {
        val h = response.headers
        if (h["Cache-Control"] != null || h["Expires"] != null || h["Pragma"] != null) return response
        return response.copy(headers = h.newBuilder().add("Cache-Control", "max-age=21600").build())
    }

    override suspend fun read(cacheResponse: NetworkResponse, networkRequest: NetworkRequest,
                              options: Options): CacheStrategy.ReadResult {
        val req = networkRequest
        val offline = req.headers["Cache-Control"]?.contains("only-if-cached") == true
        val force = synchronized(this) { refresh.containsKey(req.url) }
        val adjusted = if (offline) req else req.copy(headers = req.headers.newBuilder()
            .add("Cache-Control", if (force) "max-age=0" else "max-age=86400").build())
        val result = policy.read(withFreshness(cacheResponse), adjusted, options)
        result.response?.let { if (!offline) rememberResponse(req.url, it) }
        return result
    }

    override suspend fun write(cacheResponse: NetworkResponse?, networkRequest: NetworkRequest,
                               networkResponse: NetworkResponse, options: Options): CacheStrategy.WriteResult {
        val headers = networkResponse.headers
        val url = networkRequest.url
        val result = if (headers["Vary"] == "*" || headers["Set-Cookie"] != null ||
            networkRequest.headers["Authorization"] != null ||
            networkResponse.code !in listOf(200, 304)) CacheStrategy.WriteResult.DISABLED
        else policy.write(cacheResponse, networkRequest, networkResponse, options)
        synchronized(this) {
            if (networkResponse.code != 304) leases.remove(url)
            result.response?.let { rememberResponse(url, it) }
        }
        return result
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data.toString()
        if (!url.startsWith("https:", true)) return chain.proceed()
        val parsed = remoteImage(url) ?: return ErrorResult(null, request, IOException("Invalid image URL"))
        if (!sharedImage(parsed, request.diskCachePolicy == CachePolicy.DISABLED,
                request.httpHeaders["Authorization"] != null || request.httpHeaders["Cookie"] != null)) {
            return chain.withRequest(request.newBuilder().diskCachePolicy(CachePolicy.DISABLED)
                .memoryCachePolicy(CachePolicy.DISABLED).build()).proceed()
        }
        val start = System.nanoTime()
        return ImageTraffic.flights.run(url) {
            val pending = synchronized(this) { refresh[url] }
            val generation = synchronized(this) {
                if ((leases[url]?.until ?: 0L) <= System.currentTimeMillis()) leases.remove(url)
                leases[url]?.generation ?: serial.incrementAndGet()
            }
            val prefetch = request.memoryCacheKeyExtras.containsKey("prefetch")
            val next = request.newBuilder()
                .memoryCacheKeyExtra("prefetch", null)
                .memoryCacheKeyExtra("generation", generation.toString()).build()
            val work = chain.withRequest(next)
            var result = work.proceed()
            val failure = (result as? ErrorResult)?.throwable
            if ((failure is java.net.SocketTimeoutException || failure is java.net.SocketException) &&
                settings.value.quality != Quality.SAVE) {
                delay(350)
                result = work.proceed()
            }
            val success = result as? SuccessResult
            if (result is ErrorResult && failure is IllegalArgumentException) {
                withContext(Dispatchers.IO) {
                    SingletonImageLoader.get(request.context).diskCache?.remove(request.diskCacheKey ?: url)
                }
            }
            val source = success?.dataSource
            synchronized(this) {
                if (source == DataSource.NETWORK && refresh[url] == pending) refresh.remove(url)
                if (source != DataSource.MEMORY_CACHE && refresh[url] == null) {
                    leases[url]?.let { leases[url] = it.copy(generation = generation) }
                }
            }
            if (success != null && synchronized(this) { leases[url] == null }) {
                success.memoryCacheKey?.let { SingletonImageLoader.get(request.context).memoryCache?.remove(it) }
            }
            if (ImageTraffic.preview) with(ImageTraffic) {
                if (source == DataSource.NETWORK) misses.incrementAndGet()
                if (source == DataSource.MEMORY_CACHE) ram.incrementAndGet()
                if (source == DataSource.DISK) disk.incrementAndGet()
                if (result is ErrorResult) failures.incrementAndGet()
                if (request.memoryCacheKeyExtras.containsKey("avatar") && !prefetch && success != null) {
                    avatars.incrementAndGet()
                    if (source == DataSource.MEMORY_CACHE || source == DataSource.DISK) reused.incrementAndGet()
                }
                elapsed.addAndGet((System.nanoTime() - start) / 1_000_000)
                samples.incrementAndGet()
            }
            result
        }
    }

    suspend fun prefetch(context: Context, urls: List<String>, cellularAllowed: Boolean) {
        val performance = com.darkwisp.app.performance.PerformanceMode
        if (performance.constrained()) return
        delay(if (performance.mode.value == com.darkwisp.app.performance.Mode.FAST) 90L else 180L)
        withContext(Dispatchers.IO) {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@withContext
            val power = context.getSystemService(PowerManager::class.java)
            for (url in urls.distinct().take(2)) {
                if (performance.constrained()) break
                val wifi = ConnectivityFlow.isWifiConnected(context)
                val cellular = cellularAllowed && ConnectivityFlow.isCellularConnected(context)
                if (!settings.value.allowPrefetch(wifi, cellular, power?.isPowerSaveMode == true ||
                    cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED ||
                    (wifi && cm.isActiveNetworkMetered))) break
                if (remoteImage(url)?.hasCredentials() != false) continue
                SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url)
                    .size(128).memoryCacheKey("avatar:$url:128:${avatarVersions.value[url] ?: 0}").memoryCacheKeyExtra("avatar", "128")
                    .memoryCacheKeyExtra("revision", avatarVersions.value[url]?.toString())
                    .memoryCacheKeyExtra("prefetch", "true").build())
            }
        }
    }
}
