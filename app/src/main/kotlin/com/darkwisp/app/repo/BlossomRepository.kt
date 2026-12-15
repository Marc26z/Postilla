package com.darkwisp.app.repo

import com.darkwisp.app.relay.boundedMetadata
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.darkwisp.app.R
import com.darkwisp.app.nostr.Blossom
import com.darkwisp.app.nostr.EncryptedMedia
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.nostr.NostrSigner
import com.darkwisp.app.relay.ConnectivityFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.darkwisp.app.nostr.RemoteSigner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable
data class BlossomPendingMirror(
    val sha256Hex: String,
    val sourceUrl: String,
    val destinationServer: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class BlossomUploadedMedia(
    val sha256Hex: String,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val uploadedAtMillis: Long = System.currentTimeMillis(),
    val blurhash: String? = null,
    val thumbhash: String? = null,
    val previewUrl: String? = null
)

class BlossomRepository(
    private val context: Context,
    pubkeyHex: String? = null,
    prefsNameOverride: String? = null
) {
    private var currentPrefsName: String = prefsNameOverride ?: prefsName(pubkeyHex)
    private var prefs: SharedPreferences =
        context.getSharedPreferences(currentPrefsName, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val _pendingMirrors = MutableStateFlow(loadPendingMirrors())
    val pendingMirrors: StateFlow<List<BlossomPendingMirror>> = _pendingMirrors
    private val _uploadedMedia = MutableStateFlow(loadUploadedMedia())
    val uploadedMedia: StateFlow<List<BlossomUploadedMedia>> = _uploadedMedia
    private val _automaticMirroringEnabled = MutableStateFlow(loadAutomaticMirroringEnabled())
    val automaticMirroringEnabled: StateFlow<Boolean> = _automaticMirroringEnabled
    private val keyRepo = KeyRepository(context)

    private val _servers = MutableStateFlow(loadServers())
    val servers: StateFlow<List<String>> = _servers

    // Strong reference to prevent GC — syncs flow when prefs change from any instance
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "blossom_servers") _servers.value = loadServers()
        if (key == "blossom_pending_mirrors_v1") _pendingMirrors.value = loadPendingMirrors()
        if (key == "blossom_uploaded_media_v1") _uploadedMedia.value = loadUploadedMedia()
        if (key == "blossom_auto_mirroring_v1") {
            _automaticMirroringEnabled.value = loadAutomaticMirroringEnabled()
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    private val httpClient
        get() = com.darkwisp.app.relay.HttpClientFactory.getBlossomUploadClient()

    fun updateFromEvent(event: NostrEvent) {
        if (event.kind != Blossom.KIND_SERVER_LIST) return
        val urls = Blossom.parseServerList(event)
        saveBlossomServers(urls)
    }

    /**
     * Persists the exact list, including an intentionally empty one received from kind:10063.
     * First-run defaults are applied only when this preference has never been stored.
     */
    fun saveBlossomServers(urls: List<String>) {
        prefs.edit().putString("blossom_servers", json.encodeToString(urls)).apply()
        _servers.value = urls
    }

    // In-memory reset only. `prefs` is shared with KeyRepository
    // (`wisp_prefs_{pubkey}`), so `prefs.edit().clear()` would also wipe
    // `local_relay`, `relays`, `dm_relays`, etc. `reload(newPubkey)` below
    // repoints to the new account's file.
    fun clear() {
        _servers.value = Blossom.DEFAULT_SERVERS
    }

    fun reload(pubkeyHex: String?) {
        clear()
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        currentPrefsName = prefsName(pubkeyHex)
        prefs = context.getSharedPreferences(currentPrefsName, Context.MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        _servers.value = loadServers()
        _pendingMirrors.value = loadPendingMirrors()
        _uploadedMedia.value = loadUploadedMedia()
        _automaticMirroringEnabled.value = loadAutomaticMirroringEnabled()
    }

    fun refreshFromPrefs() {
        _servers.value = loadServers()
        _pendingMirrors.value = loadPendingMirrors()
        _uploadedMedia.value = loadUploadedMedia()
        _automaticMirroringEnabled.value = loadAutomaticMirroringEnabled()
    }

    private fun loadServers(): List<String> {
        val str = prefs.getString("blossom_servers", null) ?: return Blossom.DEFAULT_SERVERS
        return try {
            json.decodeFromString<List<String>>(str)
        } catch (_: Exception) {
            Blossom.DEFAULT_SERVERS
        }
    }

    private fun loadAutomaticMirroringEnabled(): Boolean =
        prefs.getBoolean("blossom_auto_mirroring_v1", false)

    fun setAutomaticMirroringEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("blossom_auto_mirroring_v1", enabled).apply()
        _automaticMirroringEnabled.value = enabled
        if (enabled && _pendingMirrors.value.isNotEmpty()) {
            val pubkey = keyRepo.getPubkeyHex()
            if (pubkey != null && keyRepo.getKeypair() != null) scheduleMirrorWorker(pubkey)
        }
    }

    private fun loadUploadedMedia(): List<BlossomUploadedMedia> {
        val raw = prefs.getString("blossom_uploaded_media_v1", null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<BlossomUploadedMedia>>(raw)
                .sortedByDescending { it.uploadedAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun recordUploadedMedia(
        url: String,
        mimeType: String,
        sizeBytes: Long,
        fileName: String?
    ) {
        val hash = Blossom.extractSha256FromUrl(url) ?: return
        val item = BlossomUploadedMedia(
            sha256Hex = hash,
            url = url,
            fileName = fileName?.takeIf { it.isNotBlank() } ?: hash.take(16),
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            sizeBytes = sizeBytes.coerceAtLeast(0L)
        )
        synchronized(pendingMirrorLock) {
            val updated = (listOf(item) + loadUploadedMedia().filterNot { it.sha256Hex == hash })
                
            prefs.edit().putString("blossom_uploaded_media_v1", json.encodeToString(updated)).apply()
            _uploadedMedia.value = updated
        }
    }

    suspend fun uploadMedia(
        fileBytes: ByteArray,
        mimeType: String,
        ext: String,
        signer: NostrSigner? = null,
        fileName: String? = null,
        preserveBytes: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val uploadStarted = android.os.SystemClock.elapsedRealtime()
        val sha256Hex = Blossom.sha256Hex(fileBytes)
        val mediaAuthHeader = if (preserveBytes) null else if (signer != null) {
            Blossom.createMediaAuth(signer, sha256Hex)
        } else {
            val keypair = keyRepo.getKeypair() ?: throw IllegalStateException("Not logged in")
            Blossom.createMediaAuth(keypair.privkey, keypair.pubkey, sha256Hex)
        }
        var uploadAuthHeader: String? = null
        suspend fun getUploadAuthHeader(): String {
            uploadAuthHeader?.let { return it }
            val header = if (signer != null) {
                Blossom.createUploadAuth(signer, sha256Hex)
            } else {
                val keypair = keyRepo.getKeypair() ?: throw IllegalStateException("Not logged in")
                Blossom.createUploadAuth(keypair.privkey, keypair.pubkey, sha256Hex)
            }
            uploadAuthHeader = header
            Log.d("PostillaUpload", "Authorization ready after ${android.os.SystemClock.elapsedRealtime() - uploadStarted} ms")
            return header
        }
        val mediaType = mimeType.toMediaType()
        val body = fileBytes.toRequestBody(mediaType)

        // Build ordered server list with Primal as final fallback
        // nostr.build uses blossom.band for their Blossom endpoint — substitute transparently
        val serverList = loadServers().map { url ->
            if (url.trimEnd('/').equals("https://nostr.build", ignoreCase = true)) {
                "https://blossom.band"
            } else url
        }
        val candidates = (serverList + Blossom.DEFAULT_SERVER).distinct()

        var lastException: Exception? = null
        for ((index, server) in candidates.withIndex()) {
            try {
                val attemptStarted = android.os.SystemClock.elapsedRealtime()
                val uploadedUrl = if (preserveBytes) {
                    uploadToServerRaw(server, body, getUploadAuthHeader(), mimeType).also { url ->
                        check(Blossom.extractSha256FromUrl(url)?.equals(sha256Hex, ignoreCase = true) == true) {
                            "Blossom server did not return the original image hash"
                        }
                    }
                } else uploadToServer(
                    server, body, requireNotNull(mediaAuthHeader), mimeType, ::getUploadAuthHeader
                )
                Log.d("PostillaUpload", "Primary attempt ${index + 1} accepted after ${android.os.SystemClock.elapsedRealtime() - attemptStarted} ms")
                invalidateMediaAvailability(uploadedUrl)
                recordUploadedMedia(
                    url = uploadedUrl,
                    mimeType = mimeType,
                    sizeBytes = fileBytes.size.toLong(),
                    fileName = fileName ?: "${sha256Hex.take(16)}.$ext"
                )
                try {
                    replicateUploadedBlob(uploadedUrl, serverList, signer, approvedHash = sha256Hex, approvedAuth = uploadAuthHeader)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("BlossomRepository", "Primary upload succeeded but replication setup failed", error)
                }
                Log.d("PostillaUpload", "Upload complete after ${android.os.SystemClock.elapsedRealtime() - uploadStarted} ms")
                return@withContext uploadedUrl
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.d("PostillaUpload", "Primary attempt ${index + 1} failed: ${e.javaClass.simpleName}")
                lastException = e
            }
        }
        throw lastException ?: Exception("Upload failed: no servers available")
    }

    private suspend fun uploadToServer(
        server: String,
        body: okhttp3.RequestBody,
        mediaAuthHeader: String,
        mimeType: String,
        getUploadAuthHeader: suspend () -> String
    ): String {
        // BUD-05 uses a distinct kind 24242 action (t=media) from BUD-02 (t=upload).
        // If the server does not implement /media, fall back to /upload with its own token.
        val mediaUrl = server.trimEnd('/') + "/media"
        val mediaResult = uploadToEndpoint(
            mediaUrl,
            body,
            mediaAuthHeader,
            mimeType,
            unsupportedStatusCodes = setOf(404, 405, 501)
        )
        if (mediaResult != null) return mediaResult

        val uploadUrl = server.trimEnd('/') + "/upload"
        return uploadToEndpoint(uploadUrl, body, getUploadAuthHeader(), mimeType)
            ?: throw Exception("Upload failed: unsupported /upload endpoint")
    }

    private fun uploadToEndpoint(
        url: String,
        body: okhttp3.RequestBody,
        authHeader: String,
        mimeType: String,
        unsupportedStatusCodes: Set<Int> = emptySet()
    ): String? {
        val request = Request.Builder()
            .url(url)
            .put(body)
            .header("Authorization", authHeader)
            .header("Content-Type", mimeType)
            .build()

        return httpClient.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> {
                    val responseBody = response.body?.boundedMetadata()
                        ?: throw Exception("Empty response")
                    val responseJson = json.parseToJsonElement(responseBody)
                    (responseJson as? kotlinx.serialization.json.JsonObject)
                        ?.get("url")
                        ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                        ?: throw Exception("No url in response")
                }
                response.code in unsupportedStatusCodes -> null
                else -> throw Exception("Upload failed: ${response.code} ${response.message}")
            }
        }
    }

    data class EncryptedUploadResult(
        val url: String,
        val keyHex: String,
        val nonceHex: String,
        val originalSha256Hex: String,
        val encryptedSha256Hex: String,
        val originalSize: Long
    )

    /**
     * Encrypt a file with AES-256-GCM and upload the encrypted blob to Blossom.
     * Always uses /upload (not /media) since media processing would corrupt the ciphertext.
     */
    suspend fun uploadEncryptedMedia(
        fileBytes: ByteArray,
        mimeType: String,
        signer: NostrSigner? = null
    ): EncryptedUploadResult = withContext(Dispatchers.IO) {
        val encrypted = EncryptedMedia.encryptFile(fileBytes)
        val sha256Hex = encrypted.encryptedSha256Hex
        val authHeader = if (signer != null) {
            Blossom.createUploadAuth(signer, sha256Hex)
        } else {
            val keypair = keyRepo.getKeypair() ?: throw IllegalStateException("Not logged in")
            Blossom.createUploadAuth(keypair.privkey, keypair.pubkey, sha256Hex)
        }
        val body = encrypted.encryptedBytes.toRequestBody("application/octet-stream".toMediaType())

        val serverList = loadServers().map { url ->
            if (url.trimEnd('/').equals("https://nostr.build", ignoreCase = true)) {
                "https://blossom.band"
            } else url
        }
        val candidates = (serverList + Blossom.DEFAULT_SERVER).distinct()

        var lastException: Exception? = null
        for (server in candidates) {
            try {
                val url = uploadToServerRaw(server, body, authHeader)
                invalidateMediaAvailability(url)
                try {
                    replicateUploadedBlob(url, serverList, signer, approvedHash = sha256Hex, approvedAuth = authHeader)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("BlossomRepository", "Encrypted upload succeeded but replication setup failed", error)
                }
                return@withContext EncryptedUploadResult(
                    url = url,
                    keyHex = encrypted.keyHex,
                    nonceHex = encrypted.nonceHex,
                    originalSha256Hex = encrypted.originalSha256Hex,
                    encryptedSha256Hex = encrypted.encryptedSha256Hex,
                    originalSize = fileBytes.size.toLong()
                )
            } catch (e: Exception) {
                lastException = e
            }
        }
        throw lastException ?: Exception("Upload failed: no servers available")
    }

    /**
     * Upload directly to /upload endpoint only (no /media fallback).
     * Used for encrypted blobs where media processing would corrupt the data.
     */
    private fun uploadToServerRaw(
        server: String,
        body: okhttp3.RequestBody,
        authHeader: String,
        mimeType: String = "application/octet-stream"
    ): String {
        val url = server.trimEnd('/') + "/upload"
        val request = Request.Builder()
            .url(url)
            .put(body)
            .header("Authorization", authHeader)
            .header("Content-Type", mimeType)
            .build()

        return httpClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                val responseBody = response.body?.boundedMetadata()
                    ?: throw Exception("Empty response")
                val responseJson = json.parseToJsonElement(responseBody)
                (responseJson as? kotlinx.serialization.json.JsonObject)
                    ?.get("url")
                    ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                    ?: throw Exception("No url in response")
            } else {
                throw Exception("Upload failed: ${response.code} ${response.message}")
            }
        }
    }


    /**
     * Stream a file through OkHttp instead of loading the whole video into RAM.
     * The same repeatable file body is reused for failover to the next primary server.
     */
    suspend fun uploadMediaFile(
        file: File,
        mimeType: String,
        signer: NostrSigner? = null,
        displayName: String? = null
    ): String = withContext(Dispatchers.IO) {
        require(file.isFile && file.canRead()) { "Media file is not readable" }
        val sha256Hex = sha256File(file)
        val authHeader = if (signer != null) {
            Blossom.createUploadAuth(signer, sha256Hex)
        } else {
            val keypair = keyRepo.getKeypair() ?: throw IllegalStateException("Not logged in")
            Blossom.createUploadAuth(keypair.privkey, keypair.pubkey, sha256Hex)
        }

        // Videos use BUD-02 /upload so the server does not transform their bytes.
        val body = file.asRequestBody(mimeType.toMediaType())
        val serverList = loadServers().map { url ->
            if (url.trimEnd('/').equals("https://nostr.build", ignoreCase = true)) {
                "https://blossom.band"
            } else url
        }
        val candidates = (serverList + Blossom.DEFAULT_SERVER).distinct()
        var lastException: Exception? = null
        for (server in candidates) {
            try {
                val uploadedUrl = uploadToServerRaw(server, body, authHeader, mimeType)
                invalidateMediaAvailability(uploadedUrl)
                val returnedHash = Blossom.extractSha256FromUrl(uploadedUrl)
                if (returnedHash != null && !returnedHash.equals(sha256Hex, ignoreCase = true)) {
                    throw IllegalStateException("Blossom server returned a different video hash")
                }
                recordUploadedMedia(
                    url = uploadedUrl,
                    mimeType = mimeType,
                    sizeBytes = file.length(),
                    fileName = displayName ?: file.name
                )
                try {
                    replicateUploadedBlob(uploadedUrl, serverList, signer, approvedHash = sha256Hex, approvedAuth = authHeader)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("BlossomRepository", "Primary video upload succeeded but replication setup failed", error)
                }
                return@withContext uploadedUrl
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastException = error
            }
        }
        throw lastException ?: Exception("Upload failed: no servers available")
    }

    private fun invalidateMediaAvailability(url: String) {
        val hash = Blossom.extractSha256FromUrl(url) ?: return
        runCatching {
            BlossomAvailabilityRepository.getInstance(context.applicationContext).invalidate(hash)
        }.onFailure {
            Log.w("BlossomRepository", "Could not invalidate cached media availability for hash=$hash", it)
        }
    }

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun loadPendingMirrors(): List<BlossomPendingMirror> = synchronized(pendingMirrorLock) {
        val raw = prefs.getString("blossom_pending_mirrors_v1", null) ?: return@synchronized emptyList()
        runCatching { json.decodeFromString<List<BlossomPendingMirror>>(raw) }.getOrDefault(emptyList())
    }

    private fun savePendingMirrors(items: List<BlossomPendingMirror>) = synchronized(pendingMirrorLock) {
        val bounded = items.distinctBy { "${it.sha256Hex}|${it.destinationServer}" }.takeLast(100)
        prefs.edit().putString("blossom_pending_mirrors_v1", json.encodeToString(bounded)).apply()
        _pendingMirrors.value = bounded
    }

    private fun enqueuePendingMirror(item: BlossomPendingMirror) {
        synchronized(pendingMirrorLock) {
            val current = loadPendingMirrors()
            savePendingMirrors(current.filterNot {
                it.sha256Hex == item.sha256Hex && it.destinationServer == item.destinationServer
            } + item)
        }
    }

    private fun removePendingMirror(item: BlossomPendingMirror) {
        synchronized(pendingMirrorLock) {
            savePendingMirrors(loadPendingMirrors().filterNot {
                it.sha256Hex == item.sha256Hex && it.destinationServer == item.destinationServer
            })
        }
    }

    private fun normalizeMirrorServer(raw: String): String? {
        val parsed = raw.trim().toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps || parsed.host.isBlank() ||
            parsed.username.isNotEmpty() || parsed.password.isNotEmpty() ||
            com.darkwisp.app.nostr.Stories.isLocalOrPrivateHost(parsed.host)
        ) return null
        return parsed.newBuilder()
            .encodedPath(if (parsed.encodedPath == "/") "/" else parsed.encodedPath.trimEnd('/') + "/")
            .query(null)
            .fragment(null)
            .build()
            .toString()
            .trimEnd('/')
    }

    /** Probe every configured server; whether it accepts mirroring is learned per request. */
    private fun supportsMirroring(server: String): Boolean =
        normalizeMirrorServer(server) != null

    /**
     * Persist replicas before returning the primary upload. Never drain the queue
     * or wait for another server in the automatic upload path.
     */
    private suspend fun replicateUploadedBlob(
        sourceUrl: String,
        configuredServers: List<String>,
        signer: NostrSigner?,
        force: Boolean = false,
        approvedHash: String? = null,
        approvedAuth: String? = null
    ) {
        if (!force && !loadAutomaticMirroringEnabled()) return
        val hash = Blossom.extractSha256FromUrl(sourceUrl) ?: return
        val source = sourceUrl.toHttpUrlOrNull() ?: return
        if (!source.isHttps || source.username.isNotEmpty() || source.password.isNotEmpty() ||
            com.darkwisp.app.nostr.Stories.isLocalOrPrivateHost(source.host)) return
        val pubkey = signer?.pubkeyHex ?: keyRepo.getPubkeyHex() ?: return
        if (keyRepo.getPubkeyHex() != pubkey) return
        val namespace = currentPrefsName
        val destinations = (configuredServers + Blossom.DEFAULT_SERVER)
            .mapNotNull(::normalizeMirrorServer)
            .distinctBy { normalized ->
                normalized.toHttpUrlOrNull()?.let { "${it.host}:${it.port}" } ?: normalized
            }
            .filter { destination ->
                destination.toHttpUrlOrNull()?.let { it.host != source.host || it.port != source.port } == true
            }
        val items = destinations.map { BlossomPendingMirror(hash, sourceUrl, it) }
        synchronized(pendingMirrorLock) {
            if (currentPrefsName != namespace || keyRepo.getPubkeyHex() != pubkey) return
            savePendingMirrors(loadPendingMirrors() + items)
        }
        if (force) {
            // Explicit manual request: only this blob, never unrelated old uploads.
            for (item in items) {
                val auth = if (signer != null) Blossom.createUploadAuth(signer, hash)
                else keyRepo.getKeypair()?.let { Blossom.createUploadAuth(it.privkey, it.pubkey, hash) }
                if (auth != null) mirrorPending(item, auth, pubkey, namespace, automatic = false)
            }
            return
        }

        if (items.isEmpty()) return
        if (keyRepo.getKeypair() != null) {
            scheduleMirrorWorker(pubkey)
            return
        }
        // NIP-55: the primary upload already authorized this exact hash, or the
        // user has granted silent SIGN_EVENT access. Never launch signer UI from
        // a background job, and never persist an authorization header.
        if (signer !is RemoteSigner || !ConnectivityFlow.isWifiConnected(context.applicationContext)) return
        val reusableAuth = approvedAuth?.takeIf { approvedHash == hash }
        mirrorScope.launch {
            try {
                if (!mirrorAccountActive(pubkey, namespace) || !loadAutomaticMirroringEnabled()) return@launch
                val auth = reusableAuth ?: Blossom.createUploadAuthSilently(signer, hash) ?: return@launch
                for (item in items) {
                    if (!mirrorAccountActive(pubkey, namespace) || !loadAutomaticMirroringEnabled()) break
                    mirrorPending(item, auth, pubkey, namespace, automatic = true)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the durable queue for an explicit retry in Media Center.
            }
        }
    }

    private fun mirrorAccountActive(pubkey: String, namespace: String): Boolean =
        currentPrefsName == namespace && keyRepo.getPubkeyHex() == pubkey

    private suspend fun mirrorPending(
        item: BlossomPendingMirror, auth: String, pubkey: String, namespace: String, automatic: Boolean
    ): Boolean = mirrorTransferLock.withLock {
        if (!mirrorAccountActive(pubkey, namespace) ||
            (automatic && !loadAutomaticMirroringEnabled()) ||
            !ConnectivityFlow.isWifiConnected(context.applicationContext) ||
            loadPendingMirrors().none { it.sha256Hex == item.sha256Hex && it.destinationServer == item.destinationServer }
        ) return@withLock false
        val success = mirrorToServer(item.destinationServer, item.sha256Hex, item.sourceUrl, auth)
        if (success && mirrorAccountActive(pubkey, namespace)) removePendingMirror(item)
        success
    }

    private suspend fun mirrorToServer(
        destination: String,
        hash: String,
        sourceUrl: String,
        authHeader: String
    ): Boolean = withContext(Dispatchers.IO) {
        val client = com.darkwisp.app.relay.HttpClientFactory.createHttpClient(
            connectTimeoutSeconds = 5,
            readTimeoutSeconds = 10,
            writeTimeoutSeconds = 10,
            followRedirects = false
        )
        try {
            val blobUrl = destination.trimEnd('/') + "/" + hash
            val existing = runCatching {
                client.newCall(Request.Builder().url(blobUrl).head().build()).execute().use { it.code }
            }.getOrDefault(-1)
            if (existing in 200..299) return@withContext true

            val postBody = sourceUrl.toRequestBody("text/plain; charset=utf-8".toMediaType())
            val postRequest = Request.Builder()
                .url(blobUrl)
                .post(postBody)
                .header("Authorization", authHeader)
                .header("Content-Type", "text/plain; charset=utf-8")
                .build()
            var status = client.newCall(postRequest).execute().use { it.code }

            if (status == 405 || status == 501) {
                val legacyBody = JSONObject().put("url", sourceUrl)
                    .toString().toRequestBody("application/json".toMediaType())
                val legacyRequest = Request.Builder()
                    .url(destination.trimEnd('/') + "/mirror")
                    .put(legacyBody)
                    .header("Authorization", authHeader)
                    .header("Content-Type", "application/json")
                    .build()
                status = client.newCall(legacyRequest).execute().use { it.code }
            }

            if (status !in 200..299) return@withContext false

            val verifyHead = runCatching {
                client.newCall(Request.Builder().url(blobUrl).head().build()).execute().use { it.code }
            }.getOrDefault(-1)
            if (verifyHead in 200..299) return@withContext true
            if (verifyHead != 405 && verifyHead != 501) return@withContext false

            val rangeRequest = Request.Builder()
                .url(blobUrl)
                .get()
                .header("Range", "bytes=0-0")
                .build()
            client.newCall(rangeRequest).execute().use { it.isSuccessful }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("BlossomRepository", "Mirror request failed for $destination hash=$hash", error)
            false
        } finally {
            com.darkwisp.app.relay.HttpClientFactory.safeShutdownClient(client)
        }
    }

    /**
     * Resolve the direct URL on the primary Blossom server if the replica exists there.
     * A HEAD-only probe avoids downloading media just to copy a link; servers without
     * HEAD support fall back to the original URL rather than a potentially large GET.
     */
    suspend fun resolvePrimaryMediaUrl(media: BlossomUploadedMedia): String = withContext(Dispatchers.IO) {
        val primary = loadServers().firstOrNull()?.trim()?.trimEnd('/')
            ?.takeIf { it.isNotBlank() } ?: return@withContext media.url
        val hash = media.sha256Hex.lowercase()
        if (!Regex("^[0-9a-f]{64}$").matches(hash)) return@withContext media.url
        val candidate = "$primary/$hash"
        val client = com.darkwisp.app.relay.HttpClientFactory.createHttpClient(
            connectTimeoutSeconds = 5,
            readTimeoutSeconds = 5,
            writeTimeoutSeconds = 5,
            followRedirects = false
        )
        try {
            val headCode = runCatching {
                client.newCall(Request.Builder().url(candidate).head().build()).execute().use { it.code }
            }.getOrDefault(-1)
            if (headCode in 200..299) candidate else media.url
        } finally {
            com.darkwisp.app.relay.HttpClientFactory.safeShutdownClient(client)
        }
    }

    private fun scheduleMirrorWorker(pubkey: String) {
        val data = androidx.work.Data.Builder()
            .putString(BlossomMirrorWorker.KEY_PUBKEY, pubkey)
            .putString(BlossomMirrorWorker.KEY_PREFS_NAME, currentPrefsName)
            .build()
        val request = OneTimeWorkRequestBuilder<BlossomMirrorWorker>()
            .setInputData(data)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "postilla-blossom-mirror-$pubkey",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    /** Force-mirror one catalogued upload even when automatic mirroring is disabled. */
    suspend fun mirrorUploadedMedia(
        media: BlossomUploadedMedia,
        signer: NostrSigner? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (!ConnectivityFlow.isWifiConnected(context.applicationContext)) {
            throw IllegalStateException(context.getString(R.string.blossom_media_wifi_required))
        }
        val serverList = loadServers().map { url ->
            if (url.trimEnd('/').equals("https://nostr.build", ignoreCase = true)) {
                "https://blossom.band"
            } else url
        }
        val source = media.url.toHttpUrlOrNull() ?: return@withContext false
        val hasOtherServer = (serverList + Blossom.DEFAULT_SERVER)
            .mapNotNull { it.toHttpUrlOrNull() }
            .any { it.host != source.host || it.port != source.port }
        if (!hasOtherServer) {
            throw IllegalStateException(context.getString(R.string.blossom_media_center_no_destination))
        }
        replicateUploadedBlob(media.url, serverList, signer, force = true)
        loadPendingMirrors().none { it.sha256Hex == media.sha256Hex }
    }

    /** Retries the visible pending queue using the active signer, or the local key when available. */
    suspend fun retryPendingMirrors(signer: NostrSigner? = null): Int = withContext(Dispatchers.IO) {
        if (!ConnectivityFlow.isWifiConnected(context.applicationContext)) {
            throw IllegalStateException(context.getString(R.string.blossom_media_wifi_required))
        }
        val pubkey = signer?.pubkeyHex ?: keyRepo.getPubkeyHex() ?: return@withContext loadPendingMirrors().size
        val namespace = currentPrefsName
        for (item in loadPendingMirrors()) {
            if (!mirrorAccountActive(pubkey, namespace)) break
            if (!supportsMirroring(item.destinationServer)) {
                removePendingMirror(item)
                continue
            }
            val auth = try {
                if (signer != null) Blossom.createUploadAuth(signer, item.sha256Hex)
                else {
                    val keypair = keyRepo.getKeypair()
                    if (keypair == null) null
                    else Blossom.createUploadAuth(keypair.privkey, keypair.pubkey, item.sha256Hex)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("BlossomRepository", "Could not authorize manual mirror retry", error)
                null
            }
            if (auth != null) mirrorPending(item, auth, pubkey, namespace, automatic = false)
        }
        loadPendingMirrors().size
    }

    suspend fun retryPendingMirrorsForWorker(pubkey: String): Boolean = withContext(Dispatchers.IO) {
        if (!ConnectivityFlow.isWifiConnected(context.applicationContext)) return@withContext true
        if (!_automaticMirroringEnabled.value) return@withContext false
        if (keyRepo.getPubkeyHex() != pubkey) return@withContext false
        val keypair = keyRepo.getKeypair() ?: return@withContext false
        val namespace = currentPrefsName
        val pending = loadPendingMirrors()
        for (item in pending) {
            if (!mirrorAccountActive(pubkey, namespace) || !loadAutomaticMirroringEnabled()) break
            if (!supportsMirroring(item.destinationServer)) {
                removePendingMirror(item)
                continue
            }
            val auth = Blossom.createUploadAuth(keypair.privkey, keypair.pubkey, item.sha256Hex)
            mirrorPending(item, auth, pubkey, namespace, automatic = true)
        }
        loadPendingMirrors().isNotEmpty()
    }

    suspend fun deleteBlob(
        serverBaseUrl: String,
        sha256Hex: String,
        signer: NostrSigner? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val normalizedServer = serverBaseUrl.trim().trimEnd('/')
        val parsedServer = normalizedServer.toHttpUrlOrNull() ?: return@withContext false
        if (!parsedServer.isHttps ||
            parsedServer.host.isBlank() ||
            parsedServer.username.isNotEmpty() ||
            parsedServer.password.isNotEmpty() ||
            com.darkwisp.app.nostr.Stories.isLocalOrPrivateHost(parsedServer.host)
        ) return@withContext false
        val normalizedHash = sha256Hex.lowercase()
        if (!Regex("^[0-9a-f]{64}$").matches(normalizedHash)) return@withContext false
        val authHeader = if (signer != null) {
            Blossom.createDeleteAuth(signer, normalizedHash)
        } else {
            val keypair = keyRepo.getKeypair() ?: return@withContext false
            Blossom.createDeleteAuth(keypair.privkey, keypair.pubkey, normalizedHash)
        }
        val request = Request.Builder()
            .url("$normalizedServer/$normalizedHash")
            .delete()
            .header("Authorization", authHeader)
            .build()
        val deletionClient = com.darkwisp.app.relay.HttpClientFactory.createHttpClient(
            connectTimeoutSeconds = 30,
            readTimeoutSeconds = 60,
            writeTimeoutSeconds = 60,
            followRedirects = false
        )
        try {
            runCatching {
                deletionClient.newCall(request).execute().use { response ->
                    response.isSuccessful || response.code == 404
                }
            }.getOrDefault(false)
        } finally {
            com.darkwisp.app.relay.HttpClientFactory.safeShutdownClient(deletionClient)
        }
    }

    /**
     * Delete every known copy of a catalogued file. A missing copy (404) is already
     * gone; any other failure keeps the item in the library so the user can retry.
     * This deliberately never sends NIP-09 and never edits the referencing events.
     */
    suspend fun deleteUploadedMedia(
        media: BlossomUploadedMedia,
        signer: NostrSigner? = null
    ): Boolean = withContext(Dispatchers.IO) {
        mirrorTransferLock.withLock {
        val hash = media.sha256Hex.lowercase()
        if (!Regex("^[0-9a-f]{64}$").matches(hash)) return@withLock false
        val sourceHost = media.url.toHttpUrlOrNull()?.host
        val candidates = (loadServers() + Blossom.DEFAULT_SERVER + listOfNotNull(sourceHost?.let { "https://$it" }))
            .mapNotNull(::normalizeMirrorServer)
            .distinctBy { it.toHttpUrlOrNull()?.host }
        var allRemoved = true
        for (server in candidates) {
            if (!deleteBlob(server, hash, signer)) allRemoved = false
        }
        if (allRemoved) {
            synchronized(pendingMirrorLock) {
                val updated = loadUploadedMedia().filterNot { it.sha256Hex.equals(hash, true) }
                prefs.edit().putString("blossom_uploaded_media_v1", json.encodeToString(updated)).apply()
                _uploadedMedia.value = updated
                val pending = loadPendingMirrors().filterNot { it.sha256Hex.equals(hash, true) }
                prefs.edit().putString("blossom_pending_mirrors_v1", json.encodeToString(pending)).apply()
                _pendingMirrors.value = pending
            }
        }
        allRemoved
        }
    }

    companion object {
        // Shared by UI repositories and WorkManager instances in this process.
        private val pendingMirrorLock = Any()
        private val mirrorTransferLock = Mutex()
        private val mirrorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun prefsName(pubkeyHex: String?): String =
            if (pubkeyHex != null) "wisp_prefs_$pubkeyHex" else "wisp_prefs"
    }
}
