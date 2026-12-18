package com.darkwisp.app.images

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.darkwisp.app.nostr.EncryptedMedia
import com.darkwisp.app.relay.HttpClientFactory
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.ByteString.Companion.toByteString

/** No process-wide bitmap cache, plaintext files or stable account identifiers. */
internal object PrivateImages {
    private val slots = Semaphore(1)
    private val budget = (Runtime.getRuntime().maxMemory() / 16).coerceIn(4 * MIB, 24 * MIB)

    private suspend fun fetch(url: String): ByteArray = suspendCancellableCoroutine { continuation ->
        val target = remoteImage(url) ?: throw IOException("Invalid attachment address")
        val call = HttpClientFactory.getDmMediaClient().newCall(Request.Builder().url(target).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(IOException("Attachment unavailable"))
            }

            override fun onResponse(call: Call, response: Response) {
                val bytes = try {
                    response.use {
                        val body = it.body ?: throw IOException()
                        if (!it.isSuccessful || body.contentLength() > budget) throw IOException()
                        val buffer = Buffer()
                        val source = body.source()
                        while (source.read(buffer, 8192) != -1L) {
                            if (buffer.size > budget) throw IOException()
                        }
                        buffer.readByteArray()
                    }
                } catch (_: Exception) {
                    continuation.resumeWithException(IOException("Invalid attachment"))
                    return
                }
                continuation.resume(bytes)
            }
        })
    }

    private fun verify(bytes: ByteArray, expected: String) {
        if (expected.isNotBlank()) {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).toByteString().hex()
            require(digest.equals(expected, ignoreCase = true))
        }
    }

    suspend fun <T> read(meta: EncryptedMedia.EncryptedFileMetadata,
                         use: suspend (ByteArray, String) -> T): T = slots.withPermit {
        withContext(Dispatchers.IO) {
            val encrypted = fetch(meta.fileUrl)
            verify(encrypted, meta.encryptedHash)
            val data = EncryptedMedia.decryptFile(encrypted, meta.keyHex, meta.nonceHex)
            try {
                verify(data, meta.originalHash)
                val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, info)
                require(validDimensions(info.outWidth, info.outHeight))
                val mime = requireNotNull(info.outMimeType)
                require(mime.startsWith("image/") && mime.substringAfter('/').matches(Regex("[a-z0-9.+-]+")))
                use(data, mime.substringAfter('/'))
            } finally {
                data.fill(0)
            }
        }
    }

    suspend fun preview(meta: EncryptedMedia.EncryptedFileMetadata, edge: Int): Bitmap =
        read(meta) { data, _ ->
            val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, info)
            info.inJustDecodeBounds = false
            info.inSampleSize = sampleFor(info.outWidth, info.outHeight, edge)
            requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size, info))
        }
}
