package com.darkwisp.app.images

import android.graphics.BitmapFactory
import com.darkwisp.app.BuildConfig
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer

internal object ImageTraffic {
    val preview = BuildConfig.BUILD_TYPE == "staging"
    val ram = AtomicLong()
    val disk = AtomicLong()
    val calls = AtomicLong()
    val misses = AtomicLong()
    val downloads = AtomicLong()
    val conditional = AtomicLong()
    val unchanged = AtomicLong()
    val bytes = AtomicLong()
    val failures = AtomicLong()
    val decodeErrors = AtomicLong()
    val elapsed = AtomicLong()
    val samples = AtomicLong()
    val avatars = AtomicLong()
    val reused = AtomicLong()
    val flights = ImageFlights()
    private const val MAX_BYTES = 32 * MIB
    private const val HEADER_BYTES = 512 * 1024L

    fun protect(builder: OkHttpClient.Builder, privateMedia: Boolean): OkHttpClient.Builder {
        if (!privateMedia) builder.dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = if (Runtime.getRuntime().maxMemory() <= 256 * MIB) 4 else 8
            maxRequestsPerHost = 3
        })
        builder.callTimeout(if (privateMedia) 75L else 40L, TimeUnit.SECONDS)
            .dns(object : Dns {
                override fun lookup(hostname: String) =
                    Dns.SYSTEM.lookup(hostname).filter(::publicAddress).ifEmpty {
                        throw UnknownHostException("No public image address")
                    }
            })
            .addNetworkInterceptor { chain ->
                val url = chain.request().url
                if (remoteImage(url.toString()) == null ||
                    chain.connection()?.route()?.socketAddress?.address?.let { !publicAddress(it) } == true
                ) throw IOException("Disallowed media destination")
                chain.proceed(chain.request())
            }
        if (privateMedia) return builder.followRedirects(false)
        return builder.addInterceptor { chain ->
            val notification = chain.request().header("X-Postilla-Avatar-Limit") != null
            val limit = if (notification) HEADER_BYTES else MAX_BYTES
            val request = chain.request().newBuilder().removeHeader("X-Postilla-Avatar-Limit").build()
            val measured = preview && !request.cacheControl.noStore && !request.url.hasCredentials()
            if (measured) {
                calls.incrementAndGet()
                if (request.header("If-None-Match") != null || request.header("If-Modified-Since") != null)
                    conditional.incrementAndGet()
            }
            val response = chain.proceed(request)
            if (response.code == 304 && measured) unchanged.incrementAndGet()
            if (!response.isSuccessful) return@addInterceptor response
            try {
                val body = response.body ?: throw IOException("Missing image")
                val type = body.contentType()
                val mime = type?.let { it.type + "/" + it.subtype }
                if (body.contentLength() > limit ||
                    (mime != null && !mime.startsWith("image/") && mime != "application/octet-stream" &&
                        mime != "binary/octet-stream" && mime != "text/plain" && !mime.startsWith("video/"))
                ) throw IOException("Unsupported media")
                // Count decoded HTTP bytes, including chunked and gzip bodies, before writing to disk.
                val limited = object : ForwardingSource(body.source()) {
                    var count = 0L
                    override fun read(sink: Buffer, byteCount: Long): Long {
                        val n = super.read(sink, minOf(byteCount, limit - count + 1))
                        if (n > 0) {
                            count += n
                            if (measured) bytes.addAndGet(n)
                            if (count > limit) throw IOException("Image too large")
                        } else if (n == -1L && measured && count >= 0) {
                            downloads.incrementAndGet()
                            count = -1
                        }
                        return n
                    }
                }.buffer()
                val wrapped = response.newBuilder().body(limited.asResponseBody(type, body.contentLength())).build()
                if (notification && mime?.startsWith("video/") == true) throw IOException("Invalid avatar")
                if (mime?.startsWith("video/") != true) {
                    var header = wrapped.peekBody(32 * 1024L).bytes()
                    val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(header, 0, header.size, info)
                    if (info.outWidth <= 0 && header.size == 32 * 1024) {
                        header = wrapped.peekBody(HEADER_BYTES).bytes()
                        BitmapFactory.decodeByteArray(header, 0, header.size, info)
                    }
                    val detected = info.outMimeType
                    if ((notification && maxOf(info.outWidth, info.outHeight) > 4096) || !validDimensions(info.outWidth, info.outHeight, detected == "image/gif") ||
                        (mime?.startsWith("image/") == true && mime != detected &&
                            mime !in setOf("image/jpg", "image/pjpeg", "image/x-png", "image/heif", "image/heic"))
                    ) throw IOException("Invalid image header")
                }
                wrapped
            } catch (e: Exception) {
                response.close()
                throw e
            }
        }
    }
}
