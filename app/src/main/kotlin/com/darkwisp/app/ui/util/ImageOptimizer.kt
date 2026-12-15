package com.darkwisp.app.ui.util

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

enum class ImageOptimizationMode(val quality: Int?) {
    ORIGINAL(null), LOSSLESS(100), BALANCED(92), LIGHT(80)
}

internal object ImageOptimizationPolicy {
    fun canDecode(w: Int, h: Int, available: Long, input: Int): Boolean {
        if (w <= 0 || h <= 0) return false
        val pixels = w.toLong() * h.toLong()
        return pixels <= 12_600_000L && pixels * 12 + input * 3L + 24L * 1024 * 1024 <= available
    }
    fun smaller(original: Int, candidate: Int) = candidate in 1 until original
}

object ImageOptimizer {
    const val MAX_PREVIEW_BYTES = 24 * 1024 * 1024
    const val MAX_UPLOAD_BYTES = 64 * 1024 * 1024
    private val lock = Mutex()
    fun readBounded(input: InputStream, limit: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return output.toByteArray()
            if (n > limit - output.size()) return null
            output.write(buffer, 0, n)
        }
    }
    suspend fun optimize(bytes: ByteArray, mime: String, ext: String, mode: ImageOptimizationMode): MediaCompressor.Result =
        withContext(Dispatchers.Default) { lock.withLock { encode(bytes, mime, ext, mode) } }

    private fun encode(bytes: ByteArray, mime: String, ext: String, mode: ImageOptimizationMode): MediaCompressor.Result {
        val original = MediaCompressor.Result(bytes, mime, ext)
        if (mode == ImageOptimizationMode.ORIGINAL || Build.VERSION.SDK_INT < 30 ||
            bytes.size > MAX_PREVIEW_BYTES || mime !in setOf("image/jpeg", "image/png")) return original
        if (mime == "image/png" && !safePng(bytes)) return original
        var source: Bitmap? = null
        var decoded: Bitmap? = null
        try {
            val runtime = Runtime.getRuntime()
            val available = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                require(!info.isAnimated && info.colorSpace?.isSrgb == true)
                require(ImageOptimizationPolicy.canDecode(info.size.width, info.size.height, available, bytes.size))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            source = bitmap
            // Preserve alpha and unusual color representations verbatim.
            if (bitmap.hasAlpha() || bitmap.config != Bitmap.Config.ARGB_8888) return original
            val out = ByteArrayOutputStream()
            val format = if (mode == ImageOptimizationMode.LOSSLESS) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
            if (!bitmap.compress(format, requireNotNull(mode.quality), out)) return original
            if (!ImageOptimizationPolicy.smaller(bytes.size, out.size())) return original
            val encoded = out.toByteArray()
            if (mode == ImageOptimizationMode.LOSSLESS) {
                val check = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(encoded))) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                decoded = check
                if (!bitmap.sameAs(check)) return original
            }
            return MediaCompressor.Result(encoded, "image/webp", "webp")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return original
        } finally {
            decoded?.recycle()
            source?.recycle()
        }
    }
    private fun safePng(bytes: ByteArray): Boolean {
        if (bytes.size < 33 || (bytes[24].toInt() and 255) != 8) return false
        var offset = 8
        while (offset <= bytes.size - 12) {
            val length = ByteBuffer.wrap(bytes, offset, 4).int
            if (length < 0 || length > bytes.size - offset - 12) return false
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            if (type == "acTL") return false
            if (type == "IEND") return true
            offset += length + 12
        }
        return false
    }
}
