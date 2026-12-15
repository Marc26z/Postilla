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
    ORIGINAL(null), LOSSLESS(100), BALANCED(92), LIGHT(80), STORY_SIZE(80)
}

internal object ImageOptimizationPolicy {
    fun canDecode(w: Int, h: Int, available: Long, input: Int, lossless: Boolean = false): Boolean {
        if (w !in 1..16383 || h !in 1..16383 || input < 0) return false
        val pixels = w.toLong() * h.toLong()
        // The lossless comparison keeps a second full-size bitmap. Lossy encoding does not.
        val bitmapBudget = if (lossless) 10L else 6L
        return pixels <= 60_000_000L &&
            pixels * bitmapBudget + input * 3L + 32L * 1024 * 1024 <= available
    }
    fun smaller(original: Int, candidate: Int) = candidate in 1 until original
}

enum class ImageOptimizationStatus { ORIGINAL, CONVERTED, NOT_SMALLER, UNSUPPORTED, MEMORY_LIMIT, FAILED }

data class ImageOptimizationOutcome(val result: MediaCompressor.Result, val status: ImageOptimizationStatus)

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
        optimizeDetailed(bytes, mime, ext, mode).result

    suspend fun optimizeDetailed(bytes: ByteArray, mime: String, ext: String, mode: ImageOptimizationMode): ImageOptimizationOutcome =
        withContext(Dispatchers.Default) { lock.withLock { encode(bytes, mime, ext, mode) } }

    private class MemoryLimit : Exception()
    private class UnsupportedImage : Exception()

    private fun encode(bytes: ByteArray, mime: String, ext: String, mode: ImageOptimizationMode): ImageOptimizationOutcome {
        val original = MediaCompressor.Result(bytes, mime, ext)
        fun keep(status: ImageOptimizationStatus) = ImageOptimizationOutcome(original, status)
        if (mode == ImageOptimizationMode.ORIGINAL) return keep(ImageOptimizationStatus.ORIGINAL)
        if (Build.VERSION.SDK_INT < 30 || mime !in setOf("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif"))
            return keep(ImageOptimizationStatus.UNSUPPORTED)
        if (bytes.size > MAX_PREVIEW_BYTES) return keep(ImageOptimizationStatus.MEMORY_LIMIT)
        if (mime == "image/png" && !safePng(bytes)) return keep(ImageOptimizationStatus.UNSUPPORTED)
        var source: Bitmap? = null
        var decoded: Bitmap? = null
        try {
            val runtime = Runtime.getRuntime()
            val available = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                if (info.isAnimated) throw UnsupportedImage()
                val resize = mode == ImageOptimizationMode.STORY_SIZE
                if (!resize && info.colorSpace?.isSrgb == false) throw UnsupportedImage()
                val w = info.size.width
                val h = info.size.height
                val scale = if (resize) minOf(1.0, 1920.0 / maxOf(w, h).coerceAtLeast(1)) else 1.0
                val targetW = (w * scale).toInt().coerceAtLeast(1)
                val targetH = (h * scale).toInt().coerceAtLeast(1)
                if (!ImageOptimizationPolicy.canDecode(targetW, targetH, available, bytes.size,
                        mode == ImageOptimizationMode.LOSSLESS)) throw MemoryLimit()
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                if (resize) {
                    decoder.setTargetSize(targetW, targetH)
                    decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
                }
            }
            source = bitmap
            // Preserve alpha and unusual color representations verbatim.
            if (bitmap.colorSpace?.isSrgb != true || bitmap.config != Bitmap.Config.ARGB_8888 ||
                (bitmap.hasAlpha() && mime != "image/jpeg" && mode != ImageOptimizationMode.LOSSLESS)) return keep(ImageOptimizationStatus.UNSUPPORTED)
            val out = ByteArrayOutputStream()
            val format = if (mode == ImageOptimizationMode.LOSSLESS) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
            if (!bitmap.compress(format, requireNotNull(mode.quality), out)) return keep(ImageOptimizationStatus.FAILED)
            if (!ImageOptimizationPolicy.smaller(bytes.size, out.size())) return keep(ImageOptimizationStatus.NOT_SMALLER)
            val encoded = out.toByteArray()
            if (mode == ImageOptimizationMode.LOSSLESS) {
                val check = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(encoded))) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                decoded = check
                if (!bitmap.sameAs(check)) return keep(ImageOptimizationStatus.UNSUPPORTED)
            }
            return ImageOptimizationOutcome(MediaCompressor.Result(encoded, "image/webp", "webp"), ImageOptimizationStatus.CONVERTED)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: MemoryLimit) {
            return keep(ImageOptimizationStatus.MEMORY_LIMIT)
        } catch (_: UnsupportedImage) {
            return keep(ImageOptimizationStatus.UNSUPPORTED)
        } catch (_: OutOfMemoryError) {
            return keep(ImageOptimizationStatus.MEMORY_LIMIT)
        } catch (_: Exception) {
            return keep(ImageOptimizationStatus.FAILED)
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
