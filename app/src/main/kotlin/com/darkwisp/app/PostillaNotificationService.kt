package com.darkwisp.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import com.darkwisp.app.images.hasCredentials
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.maxBitmapSize
import coil3.size.Size
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.util.LruCache
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.darkwisp.app.repo.NotificationServiceController
import com.darkwisp.app.repo.BackgroundSpamFilter
import com.darkwisp.app.repo.isSpamModerationCandidate
import com.darkwisp.app.repo.KeyRepository
import com.darkwisp.app.repo.SigningMode
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.nostr.Nip17
import com.darkwisp.app.nostr.DmNotificationTargetResolver
import com.darkwisp.app.nostr.RemoteSigner
import com.darkwisp.app.nostr.Nip19
import com.darkwisp.app.nostr.Nip10
import com.darkwisp.app.nostr.Nip22
import com.darkwisp.app.nostr.NotificationEventLink
import com.darkwisp.app.nostr.hexToByteArray
import com.darkwisp.app.nostr.toHex
import com.darkwisp.app.nostr.validateRemoteSignedEvent
import com.darkwisp.app.relay.HttpClientFactory
import com.darkwisp.app.relay.RelayPayloadGuard
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.darkwisp.app.repo.PostillaNotificationConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Native Postilla notification relay. No FCM, server gateway or external push app.
 * Private NIP-17 messages are decrypted locally or through a silent NIP-55 capability.
 * Group subscriptions are exclusively NIP-29.
 */
class PostillaNotificationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var client: OkHttpClient? = null
    private val sockets = linkedMapOf<String, WebSocket>()
    private val reconnectAttempts = mutableMapOf<String, Int>()
    private val reconnectCallbacks = mutableMapOf<String, Runnable>()
    private var config = PostillaNotificationConfig()
    private var stopped = false
    private var foregroundReady = false
    @Volatile private var connectionGeneration = 0L
    private val relayAuthStates = mutableMapOf<String, Nip42RelayAuthState>()
    private val inboxRecovery = mutableMapOf<String, Nip17Recovery>()
    private var deliveryGate = Nip17DeliveryGate()
    private val unwrapSlots = Semaphore(2)

    // Fixed labels only. No relay URL, account, event, challenge or message data.
    private fun dmTrace(label: String) {
        if (com.darkwisp.app.repo.DiagnosticLogger.isEnabled) {
            serviceScope.launch(Dispatchers.IO) {
                com.darkwisp.app.repo.DiagnosticLogger.log("NIP17", label)
            }
        }
    }

    private fun clearInboxState() {
        inboxRecovery.values.forEach { it.pending?.let(handler::removeCallbacks) }
        inboxRecovery.clear()
        deliveryGate = Nip17DeliveryGate()
    }

    private var backgroundSpamFilter: BackgroundSpamFilter? = null

    private data class NotificationPayload(
        val eventId: String,
        val kind: Int,
        val actorPubkey: String?,
        val timestamp: Long,
        val actionResId: Int,
        val preview: String?,
        val zapSats: Long,
        val targetUri: String?,
        val focusEventId: String?,
        val referencedEventId: String?,
        val dmPeerPubkey: String? = null,
        val dmConversationKey: String? = null
    )

    private data class NotificationProfile(
        val displayName: String,
        val pictureUrl: String?
    )

    private data class PendingProfileLookup(
        val relayUrl: String,
        val subscriptionId: String,
        val notifications: MutableList<NotificationPayload>
    )

    private data class PendingAvatarNotification(
        val payload: NotificationPayload,
        val profile: NotificationProfile
    )

    private val notificationProfiles = LruCache<String, NotificationProfile>(MAX_PROFILE_CACHE_ENTRIES)
    private val profileLookups = LinkedHashMap<String, PendingProfileLookup>()
    private val profileLookupTimeouts = mutableMapOf<String, Runnable>()
    private val avatarLoads = mutableSetOf<String>()
    private val avatarDownloadSemaphore = Semaphore(MAX_PARALLEL_AVATAR_DOWNLOADS)
    private val pendingAvatarNotifications =
        LinkedHashMap<String, MutableList<PendingAvatarNotification>>()
    private var nextProfileSubscriptionId = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this, SERVICE_NOTIFICATION_ID, buildServiceNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(SERVICE_NOTIFICATION_ID, buildServiceNotification())
            }
            foregroundReady = true
            serviceScope.launch {
                HttpClientFactory.torSocksFlow.drop(1).collect {
                    handler.post {
                        if (config.enabled && foregroundReady) {
                            Log.i(TAG, "Tor proxy mode changed; rebuilding notification relay sockets")
                            reconnectAll()
                        }
                    }
                }
            }
        } catch (error: Exception) {
            Log.e(TAG, "Unable to enter foreground state", error)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foregroundReady) {
            stopSelf()
            return START_NOT_STICKY
        }
        val next = NotificationServiceController.load(this)
        // Repeated kind 10050 and settings refreshes must not interrupt silent signing.
        if (!stopped && next == config && sockets.isNotEmpty() &&
            config.dmRelays.none { inboxRecovery[it]?.exhausted == true }) return START_STICKY
        config = next
        if (!config.enabled || config.userPubkey.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        reconnectAll()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopped = true
        connectionGeneration++
        clearProfileLookups()
        clearInboxState()
        serviceScope.cancel()
        reconnectCallbacks.values.forEach(handler::removeCallbacks)
        reconnectCallbacks.clear()
        sockets.values.forEach { runCatching { it.close(1000, "service stopped") } }
        sockets.clear()
        client?.let { shutdownClientInBackground(it, "service lifecycle") }
        client = null
        backgroundSpamFilter?.close()
        backgroundSpamFilter = null
        super.onDestroy()
    }

    /**
     * Connection-pool eviction can perform TLS socket I/O; keep it off the main thread.
     */
    private fun shutdownClientInBackground(target: okhttp3.OkHttpClient, reason: String) {
        kotlin.concurrent.thread(name = "postilla-notification-client-shutdown", isDaemon = true) {
            runCatching { HttpClientFactory.safeShutdownClient(target) }
                .onFailure { Log.w(TAG, "Unable to shut down notification client ($reason)", it) }
        }
    }

    private fun reconnectAll() {
        stopped = true
        clearProfileLookups()
        connectionGeneration++
        val generation = connectionGeneration
        closeConnections()
        backgroundSpamFilter?.close()
        backgroundSpamFilter = null
        client?.let { shutdownClientInBackground(it, "service lifecycle") }
        client = null
        relayAuthStates.clear()
        clearInboxState()
        if (config.directMessages && config.dmRelays.isEmpty()) dmTrace("no_dm_relays")
        if (!config.enabled || config.userPubkey.isBlank()) return
        val relayClient = HttpClientFactory.createRelayClient()
        client = relayClient
        backgroundSpamFilter = BackgroundSpamFilter(
            applicationContext,
            config.userPubkey,
            relayClient,
            config.readRelays
        )
        val groupsByRelay = config.notifiedNip29Groups.groupBy({ it.first }, { it.second })
        val relayUrls = buildSet {
            if (config.mentions || config.replies || config.reactions || config.reposts || config.zaps || config.directMessages) addAll(config.readRelays)
            if (config.directMessages) addAll(config.dmRelays)
            addAll(groupsByRelay.keys)
        }.filter { it.startsWith("wss://") || it.startsWith("ws://") }.distinct()
        stopped = false
        relayUrls.forEach { connectRelay(it, groupsByRelay[it].orEmpty().distinct(), generation) }
        Log.i(TAG, "Background notifications connected to \${relayUrls.size} relay(s)")
    }

    private fun closeConnections() {
        reconnectCallbacks.values.forEach(handler::removeCallbacks)
        reconnectCallbacks.clear()
        sockets.values.forEach { runCatching { it.close(1000, "configuration changed") } }
        sockets.clear()
    }

    private fun connectRelay(relayUrl: String, groupIds: List<String>, generation: Long) {
        if (stopped || generation != connectionGeneration || sockets.containsKey(relayUrl)) return
        relayAuthStates[relayUrl] = Nip42RelayAuthState()
        if (config.directMessages && relayUrl in config.dmRelays) {
            val inbox = inboxRecovery.getOrPut(relayUrl) { Nip17Recovery() }
            inbox.pending?.let(handler::removeCallbacks)
            inbox.onNewSocket()
        }
        val request = runCatching { Request.Builder().url(relayUrl).build() }.getOrNull() ?: return
        val relayClient = client ?: HttpClientFactory.createRelayClient().also { client = it }
        val socket = relayClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                handler.post {
                    if (stopped || generation != connectionGeneration || sockets[relayUrl] !== webSocket) {
                        webSocket.close(1000, "service reconfigured")
                        return@post
                    }
                    reconnectAttempts[relayUrl] = 0
                    sockets[relayUrl] = webSocket
                    sendSubscriptions(webSocket, relayUrl, groupIds)
                    if (relayUrl in inboxRecovery) dmTrace("socket_open")
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!RelayPayloadGuard.accepts(text.length)) {
                    Log.w(TAG, "Dropping oversized notification relay message")
                    return
                }
                if (generation == connectionGeneration) handleRelayMessage(relayUrl, webSocket, text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handler.post {
                    if (generation != connectionGeneration) return@post
                    if (sockets[relayUrl] !== webSocket) return@post
                    sockets.remove(relayUrl)
                    relayAuthStates.remove(relayUrl)
                    scheduleReconnect(relayUrl, groupIds, generation)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                handler.post {
                    if (generation != connectionGeneration) return@post
                    if (sockets[relayUrl] !== webSocket) return@post
                    sockets.remove(relayUrl)
                    relayAuthStates.remove(relayUrl)
                    if (relayUrl in inboxRecovery) dmTrace("socket_failed")
                    Log.w(TAG, "Notification relay connection failed")
                    scheduleReconnect(relayUrl, groupIds, generation)
                }
            }
        })
        sockets[relayUrl] = socket
    }

    private fun scheduleReconnect(relayUrl: String, groupIds: List<String>, generation: Long) {
        if (stopped || generation != connectionGeneration || !config.enabled || reconnectCallbacks.containsKey(relayUrl)) return
        val attempt = (reconnectAttempts[relayUrl] ?: 0) + 1
        reconnectAttempts[relayUrl] = attempt
        val delayMs = min(300_000L, 1_000L * (1 shl min(attempt, 8)).toLong())
        val retry = Runnable {
            reconnectCallbacks.remove(relayUrl)
            connectRelay(relayUrl, groupIds, generation)
        }
        reconnectCallbacks[relayUrl] = retry
        handler.postDelayed(retry, delayMs)
    }

    private fun sendSubscriptions(
        webSocket: WebSocket,
        relayUrl: String,
        groupIds: List<String>,
        includeNip17: Boolean = true
    ) {
        val sinceSocial = (System.currentTimeMillis() / 1000L - 90L).coerceAtLeast(0L)
        val filters = JSONArray()
        if (config.mentions || config.replies) {
            filters.put(JSONObject().put("kinds", JSONArray().put(1).put(1111))
                .put("#p", JSONArray().put(config.userPubkey)).put("since", sinceSocial))
            if (config.replies) {
                // NIP-22 root authors are identified by uppercase P; this must
                // be a separate REQ filter so relays OR it with the #p filter.
                filters.put(JSONObject().put("kinds", JSONArray().put(1111))
                    .put("#P", JSONArray().put(config.userPubkey)).put("since", sinceSocial))
            }
        }
        if (config.reactions) {
            filters.put(JSONObject().put("kinds", JSONArray().put(7))
                .put("#p", JSONArray().put(config.userPubkey)).put("since", sinceSocial))
        }
        if (config.reposts) {
            filters.put(JSONObject().put("kinds", JSONArray().put(6).put(16))
                .put("#p", JSONArray().put(config.userPubkey)).put("since", sinceSocial))
        }
        if (config.zaps) {
            filters.put(JSONObject().put("kinds", JSONArray().put(9735))
                .put("#p", JSONArray().put(config.userPubkey)).put("since", sinceSocial))
        }
        if (config.directMessages && config.readRelays.contains(relayUrl)) {
            // NIP-04 stays on the ordinary read-relay subscription, separate from NIP-17.
            filters.put(JSONObject().put("kinds", JSONArray().put(4))
                .put("#p", JSONArray().put(config.userPubkey)).put("since", sinceSocial))
        }
        if (groupIds.isNotEmpty()) {
            filters.put(JSONObject().put("kinds", JSONArray().put(9))
                .put("#h", JSONArray(groupIds)).put("since", sinceSocial))
            if (config.reactions) {
                filters.put(JSONObject().put("kinds", JSONArray().put(7))
                    .put("#h", JSONArray(groupIds)).put("since", sinceSocial))
            }
        }
        if (filters.length() > 0) {
            val request = JSONArray().put("REQ").put(SUBSCRIPTION_ID)
            for (index in 0 until filters.length()) request.put(filters.get(index))
            webSocket.send(request.toString())
        }

        // Kind-1059 Gift Wraps use their own subscription ID so an auth-required
        // response cannot close the ordinary read subscription (including NIP-04).
        if (includeNip17) sendNip17Subscription(webSocket, relayUrl)
    }

    private fun sendNip17Subscription(webSocket: WebSocket, relayUrl: String) {
        if (!config.directMessages || !config.dmRelays.contains(relayUrl)) return
        val sinceDm = (System.currentTimeMillis() / 1000L - 2L * 24L * 60L * 60L).coerceAtLeast(0L)
        val request = JSONArray()
            .put("REQ")
            .put(SUBSCRIPTION_ID_NIP17)
            .put(JSONObject().put("kinds", JSONArray().put(1059))
                .put("#p", JSONArray().put(config.userPubkey))
                .put("since", sinceDm))
        if (webSocket.send(request.toString())) {
            dmTrace("inbox_requested")
        } else {
            dmTrace("request_send_failed")
            webSocket.cancel()
        }
    }

    private fun recoverInbox(relayUrl: String, socket: WebSocket, needsAuth: Boolean) {
        val inbox = inboxRecovery[relayUrl] ?: return
        if (needsAuth) inbox.waitForAuth()
        val (task, delay) = inbox.schedule(needsAuth) {
            if (!stopped && sockets[relayUrl] === socket && inboxRecovery[relayUrl] === inbox) {
                if (needsAuth) {
                    // A timed-out auth handshake cannot be reused. Request a fresh challenge.
                    dmTrace("auth_timeout_reconnect")
                    socket.cancel()
                } else {
                    dmTrace("inbox_retry")
                    sendNip17Subscription(socket, relayUrl)
                }
            }
        } ?: return
        handler.postDelayed(task, delay)
    }

    private fun handleRelayMessage(relayUrl: String, socket: WebSocket, raw: String) {
        try {
            val frame = JSONArray(raw)
            when (frame.optString(0)) {
                "AUTH" -> {
                    val challenge = frame.optString(1)
                    if (challenge.isNotBlank()) requestRelayAuthentication(relayUrl, socket, challenge)
                    return
                }
                "CLOSED" -> {
                    if (frame.length() >= 2) {
                        val subscriptionId = frame.optString(1)
                        if (subscriptionId.startsWith(PROFILE_SUBSCRIPTION_PREFIX)) {
                            handler.post { finishProfileLookup(relayUrl, subscriptionId, closeRelaySubscription = false) }
                            return
                        }
                    }
                    if (frame.length() >= 3) {
                        val subscriptionId = frame.optString(1)
                        val reason = frame.optString(2)
                        handler.post {
                            if (stopped || sockets[relayUrl] !== socket) return@post
                            val authState = relayAuthStates[relayUrl] ?: return@post
                            if (subscriptionId == SUBSCRIPTION_ID_NIP17) dmTrace("inbox_closed")
                            when (authState.onSubscriptionClosed(
                                subscriptionId,
                                setOf(SUBSCRIPTION_ID, SUBSCRIPTION_ID_NIP17),
                                reason
                            )) {
                                Nip42RelayAuthState.SubscriptionAction.WAIT_FOR_AUTH -> {
                                    if (subscriptionId == SUBSCRIPTION_ID_NIP17) {
                                        dmTrace("inbox_wait_auth")
                                        recoverInbox(relayUrl, socket, needsAuth = true)
                                    }
                                }
                                Nip42RelayAuthState.SubscriptionAction.RESUBSCRIBE -> {
                                    if (subscriptionId == SUBSCRIPTION_ID_NIP17) {
                                        recoverInbox(relayUrl, socket, needsAuth = false)
                                    } else retryNotificationSubscriptions(relayUrl, listOf(subscriptionId))
                                }
                                null -> if (subscriptionId == SUBSCRIPTION_ID_NIP17) {
                                    if (Nip17Recovery.permanent(reason)) {
                                        inboxRecovery[relayUrl]?.onDenied()
                                        dmTrace("inbox_restricted")
                                    } else recoverInbox(relayUrl, socket, needsAuth = false)
                                }
                            }
                        }
                    }
                    return
                }
                "EOSE" -> {
                    if (frame.length() >= 2) {
                        val subscriptionId = frame.optString(1)
                        if (subscriptionId.startsWith(PROFILE_SUBSCRIPTION_PREFIX)) {
                            handler.post { finishProfileLookup(relayUrl, subscriptionId, closeRelaySubscription = true) }
                            return
                        }
                    }
                    val subscriptionId = frame.optString(1)
                    val hints = frame.optJSONArray(2)
                    val authHint = hints != null && (0 until hints.length())
                        .any { index -> hints.optString(index) == "auth" }
                    handler.post {
                        if (stopped || sockets[relayUrl] !== socket) return@post
                        val inbox = subscriptionId == SUBSCRIPTION_ID_NIP17
                        if (!authHint) {
                            if (inbox) {
                                inboxRecovery[relayUrl]?.onReady()
                                dmTrace("inbox_eose")
                            }
                            return@post
                        }
                        val authState = relayAuthStates[relayUrl] ?: return@post
                        when (authState.onEoseAuthHint(subscriptionId, setOf(SUBSCRIPTION_ID, SUBSCRIPTION_ID_NIP17))) {
                            Nip42RelayAuthState.SubscriptionAction.WAIT_FOR_AUTH -> {
                                if (inbox) recoverInbox(relayUrl, socket, needsAuth = true)
                            }
                            Nip42RelayAuthState.SubscriptionAction.RESUBSCRIBE -> {
                                if (inbox) recoverInbox(relayUrl, socket, needsAuth = false)
                                else retryNotificationSubscriptions(relayUrl, listOf(subscriptionId))
                            }
                            null -> Unit
                        }
                    }
                    return
                }
                "OK" -> {
                    if (frame.length() >= 4) {
                        val eventId = frame.optString(1)
                        val accepted = frame.optBoolean(2, false)
                        handler.post {
                            if (stopped || sockets[relayUrl] !== socket) return@post
                            val authState = relayAuthStates[relayUrl] ?: return@post
                            when (authState.onAuthOk(eventId, accepted)) {
                                Nip42RelayAuthState.AuthResult.ACCEPTED_AND_RETRY_SUBSCRIPTION,
                                Nip42RelayAuthState.AuthResult.ACCEPTED -> {
                                    val retries = authState.takePendingSubscriptionRetries().toMutableSet()
                                    // Some inboxes return an empty EOSE before AUTH without a CLOSED hint.
                                    inboxRecovery[relayUrl]?.let {
                                        it.afterAuth()
                                        retries.add(SUBSCRIPTION_ID_NIP17)
                                        dmTrace("auth_ok")
                                    }
                                    retryNotificationSubscriptions(relayUrl, retries.toList())
                                }
                                Nip42RelayAuthState.AuthResult.REJECTED -> {
                                    inboxRecovery[relayUrl]?.onDenied()
                                    if (relayUrl in inboxRecovery) dmTrace("auth_rejected")
                                }
                                null -> Unit
                            }
                        }
                    }
                    return
                }
                "EVENT" -> Unit
                else -> return
            }
            if (frame.length() < 3) return
            val subscriptionId = frame.optString(1)
            val eventObject = frame.optJSONObject(2) ?: return
            // Direct relay sockets bypass RelayPool, so verify the event ID and
            // Schnorr signature before trusting metadata, tags or notifications.
            val verifiedEvent = runCatching { NostrEvent.fromJson(eventObject.toString()) }.getOrNull()
                ?: return
            if (!verifiedEvent.verifySignature()) return
            if (subscriptionId.startsWith(PROFILE_SUBSCRIPTION_PREFIX)) {
                handler.post { acceptProfileEvent(relayUrl, subscriptionId, verifiedEvent) }
                return
            }
            handler.post {
                if (stopped || sockets[relayUrl] !== socket) return@post
                if (verifiedEvent.kind == 1059) {
                    if (subscriptionId != SUBSCRIPTION_ID_NIP17 || relayUrl !in inboxRecovery) return@post
                    inboxRecovery[relayUrl]?.onReady()
                }
                if (verifiedEvent.kind != 9735) {
                    processNotificationEvent(relayUrl, verifiedEvent)
                } else {
                    val account = config.userPubkey
                    val generation = connectionGeneration
                    serviceScope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            val rawProfile = getSharedPreferences("wisp_profiles", MODE_PRIVATE)
                                .getString("p_$account", null) ?: return@withContext false
                            val address = runCatching { JSONObject(rawProfile).optString("lud16") }.getOrNull()
                                ?: return@withContext false
                            com.darkwisp.app.nostr.ZapReceipts.authenticate(verifiedEvent, account, address, true)
                        }
                        if (ok && !stopped && account == config.userPubkey && generation == connectionGeneration) {
                            processNotificationEvent(relayUrl, verifiedEvent)
                        }
                    }
                }
            }
        } catch (error: Exception) {
            Log.d(TAG, "Ignoring malformed notification relay frame", error)
        }
    }

    private fun requestRelayAuthentication(relayUrl: String, source: WebSocket, challenge: String) {
        handler.post {
            if (stopped || sockets[relayUrl] !== source) return@post
            val authState = relayAuthStates.getOrPut(relayUrl) { Nip42RelayAuthState() }
            if (!authState.onChallengeReceived(challenge)) return@post
            if (relayUrl in inboxRecovery) dmTrace("auth_challenge")

            serviceScope.launch(Dispatchers.IO) {
                val signedEvent = runCatching { createBackgroundAuthEvent(relayUrl, challenge) }
                    .onFailure {
                        Log.w(TAG, "NIP-42 authentication could not be signed for relay")
                    }
                    .getOrNull()

                if (signedEvent == null) {
                    handler.post {
                        if (relayAuthStates[relayUrl] === authState) {
                            authState.onAuthSigningFailed(challenge)
                            if (relayUrl in inboxRecovery) dmTrace("silent_signature_unavailable")
                            Log.w(TAG, "NIP-42 authentication unavailable; background subscription remains closed")
                        }
                    }
                    return@launch
                }

                handler.post {
                    if (relayAuthStates[relayUrl] !== authState) return@post
                    if (stopped || sockets[relayUrl] !== source) return@post
                    val frame = authState.prepareAuthFrame(challenge, signedEvent) ?: return@post

                    // A subscription closed with auth-required is reopened only after
                    // the relay confirms this exact kind-22242 event through an OK frame.
                    val sent = source.send(frame)
                    if (!sent) {
                        authState.onAuthEventSendFailed(challenge, signedEvent.id)
                        source.cancel()
                        Log.w(TAG, "NIP-42 authentication event could not be sent to relay")
                    } else {
                        Log.d(TAG, "NIP-42 authentication event sent; waiting for relay OK")
                    }
                }
            }
        }
    }

    private fun retryNotificationSubscriptions(relayUrl: String, subscriptionIds: List<String>) {
        if (subscriptionIds.isEmpty()) return
        val socket = sockets[relayUrl] ?: return
        val groupIds = config.notifiedNip29Groups
            .filter { it.first == relayUrl }
            .map { it.second }
            .distinct()
        if (SUBSCRIPTION_ID in subscriptionIds) {
            sendSubscriptions(socket, relayUrl, groupIds, includeNip17 = false)
        }
        if (SUBSCRIPTION_ID_NIP17 in subscriptionIds) {
            sendNip17Subscription(socket, relayUrl)
        }
    }

    private suspend fun createBackgroundAuthEvent(
        relayUrl: String,
        challenge: String
    ): NostrEvent? {
        val keyRepository = KeyRepository(applicationContext)
        if (keyRepository.getPubkeyHex() != config.userPubkey) return null
        val tags = listOf(
            listOf("relay", relayUrl),
            listOf("challenge", challenge)
        )
        val now = System.currentTimeMillis() / 1000L
        return when (keyRepository.getSigningMode()) {
            SigningMode.LOCAL -> {
                val keypair = keyRepository.getKeypair() ?: return null
                try {
                    if (keypair.pubkey.toHex() != config.userPubkey) return null
                    NostrEvent.create(
                        privkey = keypair.privkey,
                        pubkey = keypair.pubkey,
                        kind = 22242,
                        content = "",
                        tags = tags,
                        createdAt = now
                    )
                } finally {
                    keypair.wipe()
                }
            }
            SigningMode.REMOTE -> {
                val signerPackage = keyRepository.getSignerPackage() ?: return null
                val unsigned = NostrEvent.createUnsigned(
                    pubkeyHex = config.userPubkey,
                    kind = 22242,
                    content = "",
                    tags = tags,
                    createdAt = now
                )
                signWithRemoteContentResolver(signerPackage, unsigned)
            }
            SigningMode.READ_ONLY -> null
        }
    }

    /**
     * NIP-55 silent signing only. The intent fallback is intentionally excluded:
     * background notification delivery must never open a signer UI unexpectedly.
     */
    private suspend fun signWithRemoteContentResolver(
        signerPackage: String,
        unsigned: NostrEvent
    ): NostrEvent? = withContext(Dispatchers.IO) {
        val uri = Uri.parse("content://$signerPackage.SIGN_EVENT")
        val npub = Nip19.npubEncode(unsigned.pubkey.hexToByteArray())
        val cursor = contentResolver.query(
            uri,
            arrayOf(unsigned.toJson(), "", npub),
            null,
            null,
            null
        ) ?: return@withContext null

        cursor.use {
            if (!it.moveToFirst()) return@withContext null
            if (it.getColumnIndex("rejected") >= 0) return@withContext null
            val eventColumn = it.getColumnIndex("event")
            if (eventColumn >= 0) {
                val signedJson = it.getString(eventColumn)
                if (!signedJson.isNullOrBlank()) {
                    return@withContext validateRemoteSignedEvent(
                        unsigned,
                        NostrEvent.fromJson(signedJson)
                    )
                }
            }
            val signatureColumn = it.getColumnIndex("signature")
                .takeIf { index -> index >= 0 }
                ?: it.getColumnIndex("result").takeIf { index -> index >= 0 }
                ?: return@withContext null
            val signature = it.getString(signatureColumn)
                ?.takeIf { value -> value.isNotBlank() }
                ?: return@withContext null
            validateRemoteSignedEvent(unsigned, unsigned.withSignature(signature))
        }
    }

    @Synchronized
    private fun rememberEventId(eventId: String): Boolean {
        val prefs = getSharedPreferences(DEDUP_PREFS + "_" + config.userPubkey, MODE_PRIVATE)
        val saved = prefs.getStringSet(DEDUP_IDS, emptySet()).orEmpty()
        if (eventId in saved) return false
        val next = LinkedHashSet(saved)
        next.add(eventId)
        while (next.size > MAX_DEDUP_IDS) next.remove(next.first())
        prefs.edit().putStringSet(DEDUP_IDS, next).apply()
        return true
    }

    private fun processGiftWrapNotification(relayUrl: String, event: NostrEvent, pTagged: Boolean) {
        if (event.pubkey == config.userPubkey || !config.directMessages || !pTagged) return
        val activeUser = config.userPubkey
        val generation = connectionGeneration
        val gate = deliveryGate
        val seen = getSharedPreferences(DEDUP_PREFS + "_" + activeUser, MODE_PRIVATE)
            .getStringSet(DEDUP_IDS, emptySet()).orEmpty()
        if (!gate.begin(event.id, event.id in seen)) return
        serviceScope.launch {
            try {
                val result = unwrapSlots.withPermit {
                    if (stopped || connectionGeneration != generation) return@launch
                    unwrapGiftWrapForNotification(activeUser, event)
                }
                if (stopped || connectionGeneration != generation || config.userPubkey != activeUser) return@launch
                val payload = when (result) {
                    is Nip17.GiftWrapUnwrapResult.Success -> {
                        val target = DmNotificationTargetResolver.resolve(result.rumor, activeUser)
                            ?: return@launch
                        NotificationPayload(
                            eventId = event.id, kind = 1059, actorPubkey = result.rumor.pubkey,
                            timestamp = result.rumor.createdAt, actionResId = R.string.notification_action_dm,
                            preview = null, zapSats = 0L, targetUri = null,
                            focusEventId = null, referencedEventId = null,
                            dmPeerPubkey = target.peerPubkeyHex, dmConversationKey = target.groupConversationKey
                        )
                    }
                    Nip17.GiftWrapUnwrapResult.DecryptionUnavailable -> {
                        // Only the envelope is known. Its author and randomized date are not the sender and time.
                        dmTrace("silent_decryption_unavailable")
                        NotificationPayload(
                            eventId = event.id, kind = 1059, actorPubkey = null,
                            timestamp = System.currentTimeMillis() / 1000L,
                            actionResId = R.string.nip17_private_activity, preview = null, zapSats = 0L,
                            targetUri = Nip17Recovery.INBOX_TARGET, focusEventId = null, referencedEventId = null
                        )
                    }
                    Nip17.GiftWrapUnwrapResult.Invalid -> {
                        dmTrace("invalid_envelope")
                        return@launch
                    }
                }
                val manager = getSystemService(NotificationManager::class.java) ?: return@launch
                if (!manager.areNotificationsEnabled() ||
                    manager.getNotificationChannel(MESSAGE_CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
                ) {
                    dmTrace("android_notifications_disabled")
                    return@launch
                }
                showNotificationForActor(relayUrl, payload)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                dmTrace("delivery_failed")
            } finally {
                gate.finish(event.id)
            }
        }
    }

    private suspend fun unwrapGiftWrapForNotification(
        expectedUserPubkey: String,
        event: NostrEvent
    ): Nip17.GiftWrapUnwrapResult = withContext(Dispatchers.IO) {
        try {
            val keyRepository = KeyRepository(applicationContext)
            if (keyRepository.getPubkeyHex() != expectedUserPubkey) {
                return@withContext Nip17.GiftWrapUnwrapResult.DecryptionUnavailable
            }

            when (keyRepository.getSigningMode()) {
                SigningMode.LOCAL -> {
                    val keypair = keyRepository.getKeypair()
                        ?: return@withContext Nip17.GiftWrapUnwrapResult.DecryptionUnavailable
                    try {
                        if (keypair.pubkey.toHex() != expectedUserPubkey) {
                            Nip17.GiftWrapUnwrapResult.Invalid
                        } else {
                            Nip17.unwrapGiftWrap(keypair.privkey, event)?.let {
                                Nip17.GiftWrapUnwrapResult.Success(it)
                            } ?: Nip17.GiftWrapUnwrapResult.Invalid
                        }
                    } finally {
                        keypair.privkey.fill(0)
                    }
                }
                SigningMode.REMOTE -> {
                    val signerPackage = keyRepository.getSignerPackage()
                        ?.takeIf { it.isNotBlank() }
                        ?: return@withContext Nip17.GiftWrapUnwrapResult.DecryptionUnavailable
                    val signer = RemoteSigner(expectedUserPubkey, contentResolver, signerPackage)
                    Nip17.unwrapGiftWrapWithDecrypt(event) { ciphertext, peerPubkey ->
                        signer.nip44DecryptSilently(ciphertext, peerPubkey)
                    }
                }
                SigningMode.READ_ONLY -> Nip17.GiftWrapUnwrapResult.DecryptionUnavailable
            }
        } catch (_: Exception) {
            Nip17.GiftWrapUnwrapResult.DecryptionUnavailable
        }
    }

    private fun processNotificationEvent(relayUrl: String, event: NostrEvent) {
        val eventId = event.id
        val kind = event.kind
        val pTagged = event.tags.any { it.size >= 2 && it[0] == "p" && it[1] == config.userPubkey }

        if (kind == 1059) {
            processGiftWrapNotification(relayUrl, event, pTagged)
            return
        }
        if (eventId.isBlank() || event.pubkey == config.userPubkey || !rememberEventId(eventId)) return

        val bigPTagged = event.kind == Nip22.KIND_COMMENT &&
            event.tags.any { it.size >= 2 && it[0] == "P" && it[1] == config.userPubkey }
        val groupId = event.tags.firstOrNull { it.size >= 2 && it[0] == "h" }?.get(1).orEmpty()
        val isReply = when (kind) {
            1 -> Nip10.isReply(event)
            Nip22.KIND_COMMENT -> bigPTagged || pTagged ||
                Nip22.getRootScopeId(event) != null || Nip22.getParentCommentId(event) != null
            else -> false
        }
        val isQuote = kind == 1 && event.tags.any { it.size >= 2 && it[0] == "q" }

        val zapRequest = if (kind == 9735) parseZapRequest(event) ?: return else null
        if (kind == 9735) {
            val payment = com.darkwisp.app.nostr.ZapReceipts.payment(event) ?: return
            if (!rememberEventId("zap-$payment")) return
        }
        val actionResId = when (kind) {
            1 -> when {
                !pTagged -> null
                isReply && config.replies -> R.string.notification_action_reply
                isReply -> null
                isQuote && config.mentions -> R.string.notification_action_quote
                config.mentions -> R.string.notification_action_mention
                else -> null
            }
            Nip22.KIND_COMMENT -> when {
                !(pTagged || bigPTagged) -> null
                config.replies -> R.string.notification_action_comment
                else -> null
            }
            6, 16 -> if (config.reposts && pTagged) R.string.notification_action_repost else null
            7 -> {
                val configuredGroupReaction = config.notifiedNip29Groups.any {
                    it.first == relayUrl && it.second == groupId
                }
                if (config.reactions && (pTagged || configuredGroupReaction)) {
                    R.string.notification_action_reaction
                } else null
            }
            9735 -> if (config.zaps && pTagged) R.string.notification_action_zap else null
            4 -> if (config.directMessages && pTagged) R.string.notification_action_dm else null
            9 -> {
                val configuredGroup = config.notifiedNip29Groups.any {
                    it.first == relayUrl && it.second == groupId
                }
                if (configuredGroup && groupId.isNotBlank()) R.string.notification_action_group else null
            }
            else -> null
        } ?: return

        val isPrivateMessage = kind == 4 || kind == 1059
        val target = if (isPrivateMessage || kind == 9) null
        else NotificationEventLink.resolve(event, relayUrl, zapRequest)
        val actorPubkey = when {
            kind == 9735 -> zapRequest?.pubkey
            kind == 1059 -> null // A Gift Wrap author is not the sender's identity.
            else -> event.pubkey
        }
        val previewSource = when (kind) {
            1, Nip22.KIND_COMMENT, 7 -> event.content
            9735 -> zapRequest?.content
            else -> null // Never expose encrypted DM content in Android notifications.
        }
        val payload = NotificationPayload(
            eventId = eventId,
            kind = kind,
            actorPubkey = actorPubkey,
            timestamp = event.created_at,
            actionResId = actionResId,
            preview = previewSource.toNotificationPreview(),
            zapSats = if (kind == 9735) com.darkwisp.app.nostr.ZapReceipts.amount(event) else 0L,
            targetUri = target?.nostrUri,
            focusEventId = target?.focusEventId,
            referencedEventId = target?.referencedEventId
        )
        deliverNotificationWithSpamModeration(relayUrl, event, payload)
    }

    /**
     * Keep Android shade notifications consistent with the in-app NSpam decision.
     * The moderation work runs off the main thread; missing history/model fails open.
     */
    private fun deliverNotificationWithSpamModeration(
        relayUrl: String,
        event: NostrEvent,
        payload: NotificationPayload
    ) {
        if (!isSpamModerationCandidate(event)) {
            showNotificationForActor(relayUrl, payload)
            return
        }
        val spamFilter = backgroundSpamFilter
        if (spamFilter == null) {
            showNotificationForActor(relayUrl, payload)
            return
        }
        val generation = connectionGeneration
        serviceScope.launch {
            val suppress = try {
                spamFilter.shouldSuppress(event, relayUrl)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Background spam moderation failed open", error)
                false
            }
            if (stopped || generation != connectionGeneration || config.userPubkey.isBlank()) return@launch
            if (suppress) {
                Log.d(TAG, "Suppressed Android notification classified as spam")
            } else {
                showNotificationForActor(relayUrl, payload)
            }
        }
    }

    private fun parseZapRequest(receipt: NostrEvent): NostrEvent? {
        val description = receipt.tags.firstOrNull { it.size >= 2 && it[0] == "description" }
            ?.get(1)
            ?.takeIf { it.isNotBlank() && it.length <= MAX_ZAP_REQUEST_JSON_LENGTH }
            ?: return null
        val request = runCatching { NostrEvent.fromJson(description) }.getOrNull() ?: return null
        if (request.kind != 9734 || !request.verifySignature()) return null
        if (request.tags.none {
                it.size >= 2 && it[0] == "p" && it[1] == config.userPubkey
            }
        ) return null
        return request
    }

    private fun String?.toNotificationPreview(): String? = this
        ?.replace(Regex("[\\r\\n\\t]+"), " ")
        ?.replace(Regex("\\s{2,}"), " ")
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.take(MAX_NOTIFICATION_PREVIEW_CHARS)

    private fun showNotificationForActor(relayUrl: String, payload: NotificationPayload) {
        val pubkey = payload.actorPubkey
        if (pubkey.isNullOrBlank()) {
            postNativeNotification(payload, profile = null, isUpdate = false)
            return
        }
        val cached = notificationProfiles.get(pubkey)
        if (cached != null) {
            postNativeNotification(payload, cached, isUpdate = false)
            return
        }

        // Do not delay delivery while fetching kind-0: show a useful fallback first.
        postNativeNotification(payload, profile = null, isUpdate = false)
        requestProfileMetadata(relayUrl, pubkey, payload)
    }

    private fun requestProfileMetadata(relayUrl: String, pubkey: String, payload: NotificationPayload) {
        val existing = profileLookups[pubkey]
        if (existing != null) {
            if (existing.notifications.size < MAX_PENDING_NOTIFICATIONS_PER_PROFILE &&
                existing.notifications.none { it.eventId == payload.eventId }
            ) existing.notifications.add(payload)
            return
        }
        if (profileLookups.size >= MAX_PROFILE_LOOKUPS) return
        val socket = sockets[relayUrl] ?: return

        nextProfileSubscriptionId++
        val subscriptionId = PROFILE_SUBSCRIPTION_PREFIX + nextProfileSubscriptionId
        val lookup = PendingProfileLookup(relayUrl, subscriptionId, mutableListOf(payload))
        profileLookups[pubkey] = lookup
        val timeout = Runnable { closeProfileLookup(pubkey) }
        profileLookupTimeouts[pubkey] = timeout
        handler.postDelayed(timeout, PROFILE_LOOKUP_TIMEOUT_MS)

        val filter = JSONObject()
            .put("kinds", JSONArray().put(0))
            .put("authors", JSONArray().put(pubkey))
            .put("limit", 1)
        val request = JSONArray().put("REQ").put(subscriptionId).put(filter)
        if (!socket.send(request.toString())) closeProfileLookup(pubkey)
    }

    private fun findProfileLookup(relayUrl: String, subscriptionId: String): Pair<String, PendingProfileLookup>? =
        profileLookups.entries.firstOrNull {
            it.value.relayUrl == relayUrl && it.value.subscriptionId == subscriptionId
        }?.let { it.key to it.value }

    private fun finishProfileLookup(pubkey: String): PendingProfileLookup? {
        profileLookupTimeouts.remove(pubkey)?.let(handler::removeCallbacks)
        return profileLookups.remove(pubkey)
    }

    private fun finishProfileLookup(relayUrl: String, subscriptionId: String, closeRelaySubscription: Boolean) {
        val lookup = findProfileLookup(relayUrl, subscriptionId) ?: return
        finishProfileLookup(lookup.first)
        if (closeRelaySubscription) {
            sockets[relayUrl]?.send(JSONArray().put("CLOSE").put(subscriptionId).toString())
        }
    }

    private fun closeProfileLookup(pubkey: String) {
        val lookup = finishProfileLookup(pubkey) ?: return
        sockets[lookup.relayUrl]?.send(
            JSONArray().put("CLOSE").put(lookup.subscriptionId).toString()
        )
    }

    private fun clearProfileLookups() {
        profileLookupTimeouts.values.forEach(handler::removeCallbacks)
        profileLookupTimeouts.clear()
        profileLookups.values.forEach { lookup ->
            sockets[lookup.relayUrl]?.send(
                JSONArray().put("CLOSE").put(lookup.subscriptionId).toString()
            )
        }
        profileLookups.clear()
        pendingAvatarNotifications.clear()
        avatarLoads.clear()
    }

    private fun acceptProfileEvent(relayUrl: String, subscriptionId: String, event: NostrEvent) {
        val (pubkey, lookup) = findProfileLookup(relayUrl, subscriptionId) ?: return
        if (event.kind != 0 || event.pubkey != pubkey) return
        val metadata = runCatching { JSONObject(event.content) }.getOrNull() ?: return
        val displayName = sequenceOf(
            metadata.optString("display_name"),
            metadata.optString("name")
        ).map { it.trim().replace(Regex("\\s+"), " ").take(48) }
            .firstOrNull { it.isNotBlank() } ?: "@${pubkey.take(10)}"
        val pictureUrl = metadata.optString("picture").trim().takeIf { raw ->
            raw.length <= MAX_AVATAR_URL_LENGTH &&
                runCatching {
                    val uri = Uri.parse(raw)
                    uri.scheme == "https" && !uri.host.isNullOrBlank()
                }.getOrDefault(false)
        }
        val profile = NotificationProfile(displayName, pictureUrl)
        notificationProfiles.put(pubkey, profile)
        finishProfileLookup(pubkey)
        sockets[relayUrl]?.send(JSONArray().put("CLOSE").put(subscriptionId).toString())
        lookup.notifications.forEach { postNativeNotification(it, profile, isUpdate = true) }
    }

    private fun postNativeNotification(
        payload: NotificationPayload,
        profile: NotificationProfile?,
        isUpdate: Boolean,
        allowAvatarFetch: Boolean = true,
        avatar: Bitmap? = null
    ) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val actorName = profile?.displayName
            ?: payload.actorPubkey?.takeIf { it.length >= 8 }?.let { "@${it.take(10)}" }
            ?: if (payload.kind == 1059) getString(R.string.app_name)
            else getString(R.string.notification_actor_unknown)
        val action = getString(payload.actionResId)
        val zapAmount = payload.zapSats.takeIf { it > 0L }
            ?.let { getString(R.string.notification_zap_amount, it.toString()) }
        val contentText = listOfNotNull(action, zapAmount).joinToString(" · ")
        val bigText = listOfNotNull(action, zapAmount, payload.preview)
            .joinToString("\n")
        val pendingIntent = buildNotificationPendingIntent(payload)

        val publicVersion = NotificationCompat.Builder(this, MESSAGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_postilla)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_private_preview))
            .build()

        val builder = NotificationCompat.Builder(this, MESSAGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_postilla)
            .setColor(0xFFF08331.toInt())
            .setContentTitle(actorName)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setSubText(getString(R.string.app_name))
            .setLargeIcon(avatar)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(isUpdate || (payload.kind == 1059 && payload.actorPubkey == null))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setShowWhen(payload.timestamp > 0L)
            .setWhen(payload.timestamp * 1000L)
            .setCategory(
                if (payload.kind == 4 || payload.kind == 1059) {
                    NotificationCompat.CATEGORY_MESSAGE
                } else {
                    NotificationCompat.CATEGORY_SOCIAL
                }
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        if ((payload.kind == 1 || payload.kind == Nip22.KIND_COMMENT) &&
            !payload.actorPubkey.isNullOrBlank() &&
            payload.actorPubkey != config.userPubkey
        ) {
            val reportIntent = Intent(this, NSpamFeedbackReceiver::class.java).apply {
                setAction(NSpamFeedbackReceiver.ACTION_REPORT_SPAM)
                setData(Uri.parse("postilla://nspam/report/${payload.eventId}"))
                putExtra(NSpamFeedbackReceiver.EXTRA_EVENT_ID, payload.eventId)
                putExtra(NSpamFeedbackReceiver.EXTRA_AUTHOR_PUBKEY, payload.actorPubkey)
                putExtra(NSpamFeedbackReceiver.EXTRA_USER_PUBKEY, config.userPubkey)
                putExtra(NSpamFeedbackReceiver.EXTRA_PREVIEW, payload.preview)
            }
            val reportPendingIntent = PendingIntent.getBroadcast(
                this,
                payload.eventId.hashCode(),
                reportIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_dialog_alert,
                    getString(R.string.nspam_report_spam),
                    reportPendingIntent
                ).build()
            )
        }

        // Collapse opaque envelopes into one inbox notice. Never attribute them to a sender.
        val notificationId = if (payload.kind == 1059 && payload.actorPubkey == null) {
            ("private-inbox:" + config.userPubkey).hashCode()
        } else payload.eventId.hashCode()
        manager.notify(notificationId, builder.build())
        if (!isUpdate && payload.kind == 1059) {
            rememberEventId(payload.eventId)
            dmTrace(if (payload.actorPubkey == null) "inbox_notice_posted" else "dm_posted")
        }

        if (allowAvatarFetch && profile?.pictureUrl != null && avatar == null) {
            queueAvatarDownload(profile.pictureUrl, payload, profile)
        }
    }

    private fun buildNotificationPendingIntent(payload: NotificationPayload): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            action = "$packageName.POSTILLA_NOTIFICATION.${payload.eventId}"
            // Unique data makes each activity PendingIntent distinct even if
            // multiple people react to the same original post.
            data = Uri.parse("postilla://notification/${payload.eventId}")
            payload.targetUri?.let { putExtra(MainActivity.EXTRA_NOTIFICATION_TARGET_URI, it) }
            payload.focusEventId?.let {
                putExtra(MainActivity.EXTRA_NOTIFICATION_FOCUS_EVENT_ID, it)
            }
            payload.referencedEventId?.let {
                putExtra(MainActivity.EXTRA_NOTIFICATION_REFERENCED_EVENT_ID, it)
            }
            payload.dmPeerPubkey?.let {
                putExtra(MainActivity.EXTRA_NOTIFICATION_DM_PEER_PUBKEY, it)
            }
            payload.dmConversationKey?.let {
                putExtra(MainActivity.EXTRA_NOTIFICATION_DM_CONVERSATION_KEY, it)
            }
        }
        return PendingIntent.getActivity(
            this,
            payload.eventId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun queueAvatarDownload(
        pictureUrl: String,
        payload: NotificationPayload,
        profile: NotificationProfile
    ) {
        if (pendingAvatarNotifications.size >= MAX_PENDING_AVATAR_URLS &&
            pictureUrl !in pendingAvatarNotifications
        ) return
        val pending = pendingAvatarNotifications.getOrPut(pictureUrl) { mutableListOf() }
        if (pending.size < MAX_PENDING_NOTIFICATIONS_PER_AVATAR &&
            pending.none { it.payload.eventId == payload.eventId }
        ) pending.add(PendingAvatarNotification(payload, profile))
        if (!avatarLoads.add(pictureUrl)) return

        serviceScope.launch {
            val bitmap = avatarDownloadSemaphore.withPermit {
                downloadAvatarBitmap(pictureUrl)
            }
            avatarLoads.remove(pictureUrl)
            val waiting = pendingAvatarNotifications.remove(pictureUrl).orEmpty()
            if (bitmap != null) {
                waiting.forEach {
                    postNativeNotification(it.payload, it.profile, isUpdate = true, allowAvatarFetch = false, avatar = bitmap)
                }
            }
        }
    }

    private suspend fun downloadAvatarBitmap(pictureUrl: String): Bitmap? {
        val url = com.darkwisp.app.images.remoteImage(pictureUrl) ?: return null
        if (url.hasCredentials()) return null
        val request = ImageRequest.Builder(applicationContext)
            .data(pictureUrl).size(128).maxBitmapSize(Size(128, 128)).allowHardware(false)
            .memoryCacheKeyExtra("avatar", "notification")
            .httpHeaders(NetworkHeaders.Builder().add("X-Postilla-Avatar-Limit", "1").build())
            .build()
        val result = SingletonImageLoader.get(applicationContext).execute(request)
        return (result.image as? BitmapImage)?.bitmap
    }

    private fun buildServiceNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.notification_service_active))
            .setContentText(getString(R.string.notification_service_active_description))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(
            SERVICE_CHANNEL_ID, getString(R.string.notification_service_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = getString(R.string.notification_service_channel_description) })
        manager.createNotificationChannel(NotificationChannel(
            MESSAGE_CHANNEL_ID, getString(R.string.notification_messages_channel),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = getString(R.string.notification_messages_channel_description) })
    }

    private fun JSONArray.anyTag(name: String, value: String): Boolean {
        for (index in 0 until length()) {
            val tag = optJSONArray(index) ?: continue
            if (tag.optString(0) == name && tag.optString(1) == value) return true
        }
        return false
    }

    private fun JSONArray.firstTagValue(name: String): String {
        for (index in 0 until length()) {
            val tag = optJSONArray(index) ?: continue
            if (tag.optString(0) == name) return tag.optString(1)
        }
        return ""
    }

    companion object {
        private const val TAG = "PostillaNotifService"
        private const val PROFILE_SUBSCRIPTION_PREFIX = "postilla_profile_"
        private const val MAX_PROFILE_CACHE_ENTRIES = 128
        private const val MAX_PARALLEL_AVATAR_DOWNLOADS = 3
        private const val MAX_AVATAR_URL_LENGTH = 2048
        private const val MAX_PROFILE_LOOKUPS = 48
        private const val PROFILE_LOOKUP_TIMEOUT_MS = 8_000L
        private const val MAX_PENDING_NOTIFICATIONS_PER_PROFILE = 8
        private const val MAX_PENDING_AVATAR_URLS = 24
        private const val MAX_PENDING_NOTIFICATIONS_PER_AVATAR = 6
        private const val MAX_ZAP_REQUEST_JSON_LENGTH = 64 * 1024
        private const val MAX_NOTIFICATION_PREVIEW_CHARS = 220
        private const val MAX_NOTIFICATION_ZAP_SATS = 2_100_000_000_000_000L
        private const val SERVICE_NOTIFICATION_ID = 7001
        private const val SERVICE_CHANNEL_ID = "postilla_background_service"
        private const val MESSAGE_CHANNEL_ID = "postilla_background_messages"
        private const val SUBSCRIPTION_ID = "postilla_background"
        private const val SUBSCRIPTION_ID_NIP17 = "postilla_background_nip17"
        private const val DEDUP_PREFS = "postilla_notification_dedup"
        private const val DEDUP_IDS = "seen_event_ids"
        private const val MAX_DEDUP_IDS = 1200
    }
}
