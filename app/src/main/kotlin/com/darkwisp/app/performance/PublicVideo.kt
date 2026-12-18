package com.darkwisp.app.performance

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import okhttp3.Cache
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal val LocalPublicVideo = staticCompositionLocalOf { false }

/** Only explicit public, content-addressed progressive clips in the feed.
 * Neither the normal media client nor the DM client has access to this directory. */
internal object PublicVideo {
    private val path = Regex("/[0-9a-f]{64}\\.(mp4|webm)")
    private const val MIB = 1_048_576L
    @Volatile private var disk: Cache? = null
    @Volatile private var generation = 0L

    @Synchronized fun initialize(context: Context) {
        if (disk != null) return
        try {
            val directory = context.cacheDir.resolve("public-clips-v1")
            val bytes = minOf(128 * MIB, context.cacheDir.usableSpace / 50)
            if (bytes >= 16 * MIB) disk = Cache(directory, bytes)
        } catch (_: Exception) { /* streaming still works */ }
    }

    fun usage(): Pair<Long, Long>? = disk?.let { it.size() to it.maxSize() }
    fun clear() {
        generation++
        disk?.evictAll()
    }

    fun eligible(request: Request): Boolean = with(request.url) {
        request.method == "GET" && isHttps && username.isEmpty() && password.isEmpty() &&
            query == null && fragment == null && path.matches(encodedPath) &&
            !request.cacheControl.noStore && request.headers.names().all {
                it.lowercase() in allowedHeaders
            }
    }

    private val allowedHeaders = setOf("user-agent", "accept", "accept-encoding", "cache-control")

    fun storable(response: Response, origin: HttpUrl): Boolean = with(response) {
        code == 200 && request.url == origin && header("Set-Cookie") == null &&
            header("Content-Range") == null && header("Vary") == null &&
            header("Content-Encoding") == null && header("Location") == null &&
            request.header("Authorization") == null && request.header("Cookie") == null &&
            header("Content-Length")?.toLongOrNull()?.let { it in 1L..(12 * MIB) } == true &&
            header("Content-Type")?.substringBefore(';')?.lowercase() in setOf("video/mp4", "video/webm") &&
            cacheControl.isPublic && cacheControl.maxAgeSeconds > 0 &&
            !cacheControl.noStore && !cacheControl.isPrivate && !cacheControl.noCache
    }

    fun factory(base: OkHttpClient): Call.Factory = object : Call.Factory {
        override fun newCall(request: Request): Call {
            val cache = disk ?: return base.newCall(request)
            if (!eligible(request)) return base.newCall(request)
            val epoch = generation
            val client = base.newBuilder().cache(cache).addInterceptor { chain ->
                chain.proceed(chain.request()).also { PerformanceStats.clip(it.cacheResponse != null) }
            }.addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                if (epoch == generation && storable(response, request.url)) response
                else response.newBuilder().header("Cache-Control", "no-store").build()
            }.build()
            return client.newCall(request)
        }
    }
}
