package com.darkwisp.app.relay

import android.content.SharedPreferences
import android.util.Log
import android.util.LruCache
import com.darkwisp.app.nostr.ClientMessage
import com.darkwisp.app.repo.DiagnosticLogger
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.nostr.RelayMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.CopyOnWriteArrayList

data class RelayEvent(val event: NostrEvent, val relayUrl: String, val subscriptionId: String)

/** Remove a relay mapping only while it still points at the instance that failed. */
internal fun <T : Any> removeIfExpectedInstance(
    relays: java.util.concurrent.ConcurrentHashMap<String, T>,
    url: String,
    expected: T
): Boolean = relays.remove(url, expected)
data class RelayEoseSignal(val subscriptionId: String, val relayUrl: String)
data class PublishResult(val relayUrl: String, val eventId: String, val accepted: Boolean, val message: String)
data class PublishOutcome(val sentCount: Int, val confirmed: Boolean)
data class BroadcastState(val accepted: Int, val sent: Int)

enum class EventBroadcastFailure {
    NO_WRITE_RELAYS,
    PRIVATE_EVENT,
    INVALID_SIGNATURE,
    UNAVAILABLE
}

enum class EventBroadcastStatus {
    ACCEPTED,
    ALREADY_PRESENT,
    REJECTED,
    NOT_SENT,
    NO_ACK
}

data class EventBroadcastRelayResult(
    val relayUrl: String,
    val status: EventBroadcastStatus,
    val detail: String = ""
)

data class EventBroadcastReport(
    val eventId: String,
    val relayResults: List<EventBroadcastRelayResult>,
    val failureReason: EventBroadcastFailure? = null
) {
    val acceptedCount: Int get() = relayResults.count { it.status == EventBroadcastStatus.ACCEPTED }
    val alreadyPresentCount: Int get() = relayResults.count { it.status == EventBroadcastStatus.ALREADY_PRESENT }
}

internal fun classifyEventBroadcastStatus(
    sent: Boolean,
    result: PublishResult?
): EventBroadcastStatus = when {
    !sent -> EventBroadcastStatus.NOT_SENT
    result == null -> EventBroadcastStatus.NO_ACK
    result.accepted -> EventBroadcastStatus.ACCEPTED
    result.message.contains("duplicate", ignoreCase = true) ||
        result.message.contains("already have", ignoreCase = true) ||
        result.message.contains("already exists", ignoreCase = true) -> EventBroadcastStatus.ALREADY_PRESENT
    else -> EventBroadcastStatus.REJECTED
}

/** Retry only when a relay gave no response; explicit OK responses are final. */
internal fun shouldRetryEventBroadcast(result: PublishResult?): Boolean = result == null

class RelayPool(private var prefs: SharedPreferences? = null) {
    /** Point AUTH storage at another account, clearing the old signer/trust first.
     * Configure pinned/DM/group AUTH targets and the new signer AFTER this call. */
    fun rekeyAuthPrefs(newPrefs: SharedPreferences?) {
        synchronized(authLock) {
            clearAccountAuthState()
            prefs = newPrefs
            newPrefs?.getStringSet(PREF_APPROVED_AUTH_RELAYS, emptySet())?.let { userApprovedAuthRelays.addAll(it) }
        }
    }

    /** Incremented on every reconnectAll()/forceReconnectAll(). Allows SubscriptionManager
     *  to detect stale EOSE signals from pre-reconnect subscriptions. */
    @Volatile var reconnectGeneration: Long = 0
        private set

    /** Resolved by each Relay on every (re)connect, so a Tor toggle's rebuilt
     *  client is picked up without recreating Relay instances. */
    private val clientProvider: () -> OkHttpClient = { HttpClientFactory.getRelayClient() }
    private val relays = CopyOnWriteArrayList<Relay>()
    private val dmRelays = CopyOnWriteArrayList<Relay>()
    /** Persistent connections for NIP-29 group chat relays — auto-reconnect enabled. */
    private val groupRelays = java.util.concurrent.ConcurrentHashMap<String, Relay>()
    private val ephemeralRelays = java.util.concurrent.ConcurrentHashMap<String, Relay>()
    private val ephemeralLastUsed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val relayCooldowns = java.util.concurrent.ConcurrentHashMap<String, Long>()
    @Volatile private var pinnedRelayUrls = emptySet<String>()
    private var blockedUrls = emptySet<String>()
    fun getBlockedUrls(): Set<String> = blockedUrls

    // --- Local relay ---
    private var localRelay: Relay? = null
    private var localRelayConfig: LocalRelayConfig? = null
    @Volatile var localRelayUserPubkey: String? = null

    /** URLs tagged as recipient DM delivery relays (tier 2 for AUTH). */
    private val dmDeliveryTargets: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Mark a relay URL as a DM delivery target (tier 2 AUTH). */
    fun markDmDeliveryTarget(url: String) { dmDeliveryTargets.add(url) }

    /** URLs of NIP-29 chat relays the user has intentionally joined (tier 2 for AUTH).
     *  Populated by [ensureGroupRelay] — AUTH challenges from these relays trigger a
     *  one-time user approval prompt and are persisted via [userApprovedAuthRelays]. */
    private val groupRelayAuthTargets: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Relay URLs the user has approved for AUTH — persisted across sessions. */
    private val userApprovedAuthRelays: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet<String>().also { set ->
        prefs?.getStringSet(PREF_APPROVED_AUTH_RELAYS, emptySet())?.let { set.addAll(it) }
    }

    data class PendingAuthRequest(val relayUrl: String, val challenge: String)

    private val _pendingAuthRequest = MutableStateFlow<PendingAuthRequest?>(null)
    /** Emitted when a tier-2 relay (DM delivery or joined chat relay) needs user approval to authenticate. */
    val pendingAuthRequest: StateFlow<PendingAuthRequest?> = _pendingAuthRequest

    /** Approve a pending AUTH request — signs and sends AUTH, persists approval. */
    fun approveAuth(request: PendingAuthRequest) {
        synchronized(authLock) {
            if (_pendingAuthRequest.value !== request || authSessions[request.relayUrl] !== request) return
            userApprovedAuthRelays.add(request.relayUrl)
            prefs?.edit()?.putStringSet(PREF_APPROVED_AUTH_RELAYS, userApprovedAuthRelays.toSet())?.apply()
            _pendingAuthRequest.value = null
        }
        scope.launch { sendAuth(request) }
    }

    /** Deny a pending AUTH request. */
    fun denyAuth(request: PendingAuthRequest) {
        synchronized(authLock) {
            if (_pendingAuthRequest.value !== request) return
            _pendingAuthRequest.value = null
            authSessions.remove(request.relayUrl)
        }
        Log.d("RelayPool", "AUTH denied for ${request.relayUrl}")
    }

    fun isAuthenticated(url: String): Boolean = url in authenticatedRelays

    /**
     * Pre-approve auth for a relay (e.g. scheduler relay) so that when it sends an AUTH
     * challenge it is auto-signed without prompting the user. Must be called before connecting.
     */
    fun autoApproveRelayAuth(url: String) {
        dmDeliveryTargets.add(url)
        userApprovedAuthRelays.add(url)
    }

    @Volatile var appIsActive = false
        set(value) {
            field = value
            // Suppress/enable auto-reconnect on all relays based on app state.
            // When backgrounded, relays that drop shouldn't waste resources retrying —
            // onAppResume handles reconnection.
            setReconnectEnabled(value)
        }
    /** True while reconnectAll/forceReconnectAll is in progress — guards health tracker
     *  from recording disconnect churn as real failures. */
    @Volatile var isReconnecting = false
    var healthTracker: RelayHealthTracker? = null

    companion object {
        const val MAX_PERSISTENT = 30
        const val MAX_DM_RELAYS = 10
        const val MAX_EPHEMERAL = 20
        private const val SIGNATURE_CACHE_MAX_WEIGHT_BYTES = 1L * 1024 * 1024
        /** How long publishWithConfirmation waits for the first accepted OK. */
        const val PUBLISH_OK_TIMEOUT_MS = 8000L
        const val COOLDOWN_DOWN_MS = 10 * 60 * 1000L    // 10 min — 5xx, connection failures (ephemeral only)
        const val COOLDOWN_REJECTED_MS = 1 * 60 * 1000L // 1 min — 4xx like 401/403/429
        const val COOLDOWN_NETWORK_MS = 5_000L           // 5s — DNS/network failures on persistent relays
        private const val UNSUPPORTED_THRESHOLD = 3      // Disconnect after N "unsupported" notices
        const val PREF_APPROVED_AUTH_RELAYS = "approved_auth_relays"
    }

    /** Tracks consecutive "unsupported message" NOTICEs per relay URL. */
    private val unsupportedCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // NostrEvent equality includes the complete payload and signature, not just the supplied ID.
    private val signatureVerifier = BoundedVerification<NostrEvent>(
        scope,
        cacheSize = 256,
        // One MiB per worker (four workers): retain small-event verification results,
        // but do not keep large article/media metadata payloads pinned by the LRU cache.
        maxCacheWeightBytes = SIGNATURE_CACHE_MAX_WEIGHT_BYTES,
        cacheWeightOf = ::estimateNostrEventCacheWeightBytes,
        verify = NostrEvent::verifySignature
    )
    val subscriptionTracker = SubscriptionTracker()
    private val seenEvents = LruCache<String, Boolean>(10000)
    private val seenLock = Any()
    @Volatile private var feedEventCounter = 0
    @Volatile private var feedEventDedupCounter = 0
    private val subEventCounts = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    private val subStartTimes  = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Relay URL → Relay index for O(1) lookup across all pools. */
    private val relayIndex = java.util.concurrent.ConcurrentHashMap<String, Relay>()

    /** Relay URL → parent Job for all collector coroutines on that relay. */
    private val relayJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()

    /** Last REQ message per subscription ID per relay URL, for re-sync on reconnect. */
    private val activeSubscriptions = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.ConcurrentHashMap<String, String>>()

    /** Subscription prefixes that bypass event deduplication. */
    private val dedupBypassPrefixes = java.util.concurrent.CopyOnWriteArrayList(
        RelayEventDedupPolicy.defaultBypassPrefixes
    )

    private val authLock = Any()
    /** Signing lambda for NIP-42 AUTH, guarded by [authLock]. */
    private var authSigner: (suspend (relayUrl: String, challenge: String) -> NostrEvent)? = null
    private val authSessions = mutableMapOf<String, PendingAuthRequest>()
    private val authenticatedRelays = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Register a signer for NIP-42 AUTH challenges.
     * The lambda receives the relay URL and challenge string and must return a signed kind-22242 event.
     * Null disables signing and invalidates in-flight challenges, but keeps account approvals.
     */
    fun setAuthSigner(signer: (suspend (relayUrl: String, challenge: String) -> NostrEvent)?) {
        synchronized(authLock) {
            clearAuthSessions()
            authSigner = signer
        }
    }

    /** Call BEFORE changing accounts or logging out. Disables the old signer and clears
     * account-specific trust/session state in memory, without deleting persisted approvals.
     * Then disconnect old sockets, rekeyAuthPrefs, configure targets, and install the new signer. */
    fun clearAccountAuthState() {
        synchronized(authLock) {
            authSigner = null
            clearAuthSessions()
            dmDeliveryTargets.clear()
            groupRelayAuthTargets.clear()
            userApprovedAuthRelays.clear()
            pinnedRelayUrls = emptySet()
        }
    }

    private fun clearAuthSessions() {
        synchronized(authLock) {
            authSessions.clear()
            authenticatedRelays.clear()
            _pendingAuthRequest.value = null
        }
    }

    private fun clearRelayAuthSession(url: String) {
        synchronized(authLock) {
            authSessions.remove(url)
            authenticatedRelays.remove(url)
            if (_pendingAuthRequest.value?.relayUrl == url) _pendingAuthRequest.value = null
        }
    }

    private suspend fun sendAuth(request: PendingAuthRequest) {
        val (signer, relay) = synchronized(authLock) {
            if (authSessions[request.relayUrl] !== request) return
            (authSigner ?: return) to (relayIndex[request.relayUrl] ?: return)
        }
        try {
            val event = signer(request.relayUrl, request.challenge)
            synchronized(authLock) {
                // A suspended external signer may return after account switch or disconnect.
                if (authSigner !== signer || authSessions[request.relayUrl] !== request ||
                    relayIndex[request.relayUrl] !== relay || !relay.isConnected) return
                if (relay.send(ClientMessage.auth(event))) {
                    authenticatedRelays.add(request.relayUrl)
                    _authCompleted.tryEmit(request.relayUrl)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("RelayPool", "AUTH failed for ${request.relayUrl}: ${e.message}")
        }
    }

    fun registerDedupBypass(prefix: String) {
        if (prefix !in dedupBypassPrefixes) dedupBypassPrefixes.add(prefix)
    }

    private val _events = MutableSharedFlow<NostrEvent>(extraBufferCapacity = 4096)
    val events: SharedFlow<NostrEvent> = _events

    private val _relayEvents = MutableSharedFlow<RelayEvent>(extraBufferCapacity = 4096)
    val relayEvents: SharedFlow<RelayEvent> = _relayEvents

    private val _eoseSignals = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val eoseSignals: SharedFlow<String> = _eoseSignals

    // URL-aware EOSE signals let Marketplace count distinct responding relays.
    // The original subscription-only stream remains unchanged for existing callers.
    private val _relayEoseSignals = MutableSharedFlow<RelayEoseSignal>(extraBufferCapacity = 256)
    val relayEoseSignals: SharedFlow<RelayEoseSignal> = _relayEoseSignals

    /** Retraction stream for already-delivered invalid events. Verification now precedes delivery,
     * so rejected network payloads MUST NOT emit here: a forged ID could retract a valid event. */
    private val _invalidEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val invalidEvents: SharedFlow<String> = _invalidEvents

    /** Emitted when a relay sends CLOSED for a group subscription (subId starts with "grp-"). */
    val groupRelayErrors = MutableSharedFlow<Triple<String, String, String>>(
        extraBufferCapacity = 16,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )

    private val _connectedCount = MutableStateFlow(0)
    val connectedCount: StateFlow<Int> = _connectedCount

    private val _authCompleted = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** Emits the relay URL after successful NIP-42 AUTH. */
    val authCompleted: SharedFlow<String> = _authCompleted

    private val _publishResults = MutableSharedFlow<PublishResult>(extraBufferCapacity = 64)
    val publishResults: SharedFlow<PublishResult> = _publishResults

    private val _broadcastState = MutableStateFlow<BroadcastState?>(null)
    val broadcastState: StateFlow<BroadcastState?> = _broadcastState

    private val _consoleLog = MutableStateFlow<List<ConsoleLogEntry>>(emptyList())
    val consoleLog: StateFlow<List<ConsoleLogEntry>> = _consoleLog

    fun clearConsoleLog() {
        _consoleLog.value = emptyList()
    }

    private fun addConsoleEntry(entry: ConsoleLogEntry) {
        _consoleLog.update { entries ->
            (entries + entry).let { if (it.size > 200) it.drop(it.size - 200) else it }
        }
    }

    fun updateBlockedUrls(urls: List<String>) {
        blockedUrls = urls.toSet()
        // Disconnect any currently-connected relays that are now blocked
        relays.filter { it.config.url in blockedUrls }.forEach {
            it.disconnect(); relays.remove(it); relayIndex.remove(it.config.url)
            subscriptionTracker.untrackRelay(it.config.url); cancelRelayJobs(it.config.url)
        }
        dmRelays.filter { it.config.url in blockedUrls }.forEach {
            it.disconnect(); dmRelays.remove(it); relayIndex.remove(it.config.url)
            subscriptionTracker.untrackRelay(it.config.url); cancelRelayJobs(it.config.url)
        }
        ephemeralRelays.keys.filter { it in blockedUrls }.forEach { url ->
            ephemeralRelays.remove(url)?.disconnect()
            ephemeralLastUsed.remove(url)
            relayIndex.remove(url)
            subscriptionTracker.untrackRelay(url)
            cancelRelayJobs(url)
        }
    }

    fun updateRelays(configs: List<RelayConfig>) {
        val badRelays = healthTracker?.getBadRelays() ?: emptySet()
        val filtered = configs.filter {
            it.url !in blockedUrls && it.url !in badRelays && RelayConfig.isValidUrl(it.url)
        }.take(MAX_PERSISTENT)

        // Disconnect removed relays
        val currentUrls = filtered.map { it.url }.toSet()
        val toRemove = relays.filter { it.config.url !in currentUrls }
        toRemove.forEach {
            it.disconnect()
            relays.remove(it)
            relayIndex.remove(it.config.url)
            subscriptionTracker.untrackRelay(it.config.url)
            cancelRelayJobs(it.config.url)
        }

        // Add new relays
        val existingUrls = relays.map { it.config.url }.toSet()
        for (config in filtered) {
            if (config.url !in existingUrls) {
                val relay = Relay(config, clientProvider, scope)
                wireByteTracking(relay)
                relays.add(relay)
                relayIndex[config.url] = relay
                collectMessages(relay)
                relay.connect()
            }
        }
    }

    fun updateDmRelays(urls: List<String>) {
        val filtered = urls.filter { it !in blockedUrls && RelayConfig.isValidUrl(it) }.take(MAX_DM_RELAYS)
        val currentUrls = filtered.toSet()
        dmRelays.filter { it.config.url !in currentUrls }.forEach {
            it.disconnect()
            dmRelays.remove(it)
            relayIndex.remove(it.config.url)
            subscriptionTracker.untrackRelay(it.config.url)
            cancelRelayJobs(it.config.url)
        }

        val existingUrls = dmRelays.map { it.config.url }.toSet()
        // Bootstrap subscriptions for new relays from an existing DM relay so that
        // resyncSubscriptions() sends the "dms" subscription when the relay connects.
        val templateSubs = dmRelays.firstOrNull()?.config?.url?.let { activeSubscriptions[it] }
        for (url in filtered) {
            if (url !in existingUrls) {
                if (!templateSubs.isNullOrEmpty()) {
                    activeSubscriptions.getOrPut(url) { java.util.concurrent.ConcurrentHashMap() }
                        .putAll(templateSubs)
                }
                val relay = Relay(RelayConfig(url, read = true, write = true), clientProvider, scope)
                wireByteTracking(relay)
                dmRelays.add(relay)
                relayIndex[url] = relay
                collectMessages(relay)
                relay.connect()
            }
        }
    }

    /**
     * Ensure a persistent (auto-reconnect) connection to a group chat relay exists.
     * Must be called before sending subscriptions so the relay survives disconnection.
     */
    fun ensureGroupRelay(url: String) {
        if (url in blockedUrls || !RelayConfig.isValidUrl(url)) return
        // Chat relay AUTH challenges route through the tier-2 prompt flow so the user
        // can decide to reveal their pubkey for private/hidden group access.
        groupRelayAuthTargets.add(url)
        if (groupRelays.containsKey(url)) return
        // Remove any stale ephemeral relay for this URL — otherwise sendToRelayOrEphemeral
        // will skip the group relay fast-path and send REQs on the disconnected ephemeral.
        ephemeralRelays.remove(url)?.disconnect()
        ephemeralLastUsed.remove(url)
        val relay = Relay(RelayConfig(url, read = true, write = true), clientProvider, scope)
        // autoReconnect defaults to true — subscriptions will be re-sent on reconnect
        wireByteTracking(relay)
        groupRelays[url] = relay
        relayIndex[url] = relay
        collectMessages(relay)
        relay.connect()
        updateConnectedCount()
    }

    fun removeGroupRelay(url: String) {
        groupRelays.remove(url)?.disconnect()
        relayIndex.remove(url)
        cancelRelayJobs(url)
        activeSubscriptions.remove(url)
        subscriptionTracker.untrackRelay(url)
        updateConnectedCount()
    }

    fun sendToDmRelays(message: String) {
        val subId = extractSubId(message)
        for (relay in dmRelays) {
            if (subId != null) trackSubscription(relay.config.url, subId, message)
            relay.send(message)
        }
    }

    fun hasDmRelays(): Boolean = dmRelays.isNotEmpty()

    private fun wireByteTracking(relay: Relay) {
        relay.onBytesReceived = { url, size ->
            if (appIsActive) healthTracker?.onBytesReceived(url, size)
        }
        relay.onBytesSent = { url, size ->
            if (appIsActive) healthTracker?.onBytesSent(url, size)
        }
    }

    private fun setReconnectEnabled(enabled: Boolean) {
        for (relay in relays) relay.reconnectEnabled = enabled
        for (relay in dmRelays) relay.reconnectEnabled = enabled
        for (relay in groupRelays.values) relay.reconnectEnabled = enabled
        for (relay in ephemeralRelays.values.toList()) relay.reconnectEnabled = enabled
        if (!enabled) Log.d("RLC", "[Pool] auto-reconnect suppressed (app backgrounded)")
    }

    private fun cancelRelayJobs(url: String) {
        clearRelayAuthSession(url)
        relayJobs.remove(url)?.cancel()
    }

    private fun collectMessages(relay: Relay) {
        clearRelayAuthSession(relay.config.url)
        val parentJob = SupervisorJob()
        relayJobs[relay.config.url]?.cancel()
        relayJobs[relay.config.url] = parentJob

        scope.launch(parentJob) {
            relay.messages.collect { msg ->
                when (msg) {
                    is RelayMessage.EventMsg -> {
                        // Validate independently of delivery dedup, including bypass subscriptions.
                        // Awaiting admission/results also preserves EVENT-before-EOSE ordering.
                        if (!signatureVerifier.verify(msg.event)) {
                            Log.w("RelayPool", "Invalid signature: id=${msg.event.id.take(12)} kind=${msg.event.kind} relay=${relay.config.url}")
                            return@collect
                        }
                        // Some subscriptions bypass dedup since events may already
                        // have been seen during feed loading
                        val bypassDedup = RelayEventDedupPolicy.shouldBypass(msg.subscriptionId, dedupBypassPrefixes)
                        val shouldEmit = if (bypassDedup) {
                            true
                        } else {
                            // Atomic check-then-put to prevent duplicate events from concurrent relays
                            synchronized(seenLock) {
                                if (seenEvents.get(msg.event.id) == null) {
                                    seenEvents.put(msg.event.id, true)
                                    true
                                } else {
                                    false
                                }
                            }
                        }
                        if (shouldEmit) {
                            if (msg.event.kind == 1018) {
                                Log.d("POLL", "[Pool] emit kind 1018 id=${msg.event.id.take(12)} sub=${msg.subscriptionId} relay=${relay.config.url}")
                            }
                            _events.emit(msg.event)
                            val relayEvent = RelayEvent(msg.event, relay.config.url, msg.subscriptionId)
                            _relayEvents.emit(relayEvent)
                            // Forward to local relay (fire-and-forget)
                            if (localRelay != null && relay !== localRelay && shouldForwardToLocalRelay(msg.event)) {
                                localRelay?.send(ClientMessage.event(msg.event))
                            }
                            subEventCounts.getOrPut(msg.subscriptionId) { java.util.concurrent.atomic.AtomicInteger(0) }.incrementAndGet()
                            if (msg.subscriptionId.startsWith("feed")) {
                                val count = ++feedEventCounter
                                if (count == 1 || count % 50 == 0) {
                                    Log.d("RLC", "[Pool] feed event #$count: kind=${msg.event.kind} from=${msg.event.pubkey.take(8)} relay=${relay.config.url}")
                                }
                            }
                        } else if (msg.subscriptionId.startsWith("feed")) {
                            val count = ++feedEventDedupCounter
                            if (count == 1 || count % 50 == 0) {
                                Log.d("RLC", "[Pool] feed event DEDUPED #$count: kind=${msg.event.kind} from=${msg.event.pubkey.take(8)}")
                            }
                        }
                        if (appIsActive) healthTracker?.onEventReceived(relay.config.url, 0)
                        unsupportedCounts.remove(relay.config.url) // Relay works, clear counter
                    }
                    is RelayMessage.Eose -> {
                        val count   = subEventCounts[msg.subscriptionId]?.get() ?: 0
                        val elapsed = subStartTimes[msg.subscriptionId]?.let { System.currentTimeMillis() - it } ?: -1L
                        Log.d("SUBLOG", "EOSE sub=${msg.subscriptionId} relay=${relay.config.url}: $count events in ${elapsed}ms")
                        _eoseSignals.tryEmit(msg.subscriptionId)
                        _relayEoseSignals.tryEmit(RelayEoseSignal(msg.subscriptionId, relay.config.url))
                        unsupportedCounts.remove(relay.config.url) // Relay works, clear counter
                    }
                    is RelayMessage.Ok -> {
                        _publishResults.tryEmit(PublishResult(
                            relayUrl = relay.config.url,
                            eventId = msg.eventId,
                            accepted = msg.accepted,
                            message = msg.message
                        ))
                        if (!msg.accepted) {
                            addConsoleEntry(ConsoleLogEntry(
                                relayUrl = relay.config.url,
                                type = ConsoleLogType.OK_REJECTED,
                                message = msg.message
                            ))
                        }
                    }
                    is RelayMessage.Notice -> {
                        addConsoleEntry(ConsoleLogEntry(
                            relayUrl = relay.config.url,
                            type = ConsoleLogType.NOTICE,
                            message = msg.message
                        ))
                        if (appIsActive && isRateLimitMessage(msg.message)) {
                            healthTracker?.onRateLimitHit(relay.config.url)
                        }
                        // Detect relays that don't support standard Nostr protocol
                        // (e.g., push notification relays like notify.damus.io)
                        if (isUnsupportedMessage(msg.message)) {
                            val count = unsupportedCounts.merge(relay.config.url, 1) { a, b -> a + b } ?: 1
                            if (count >= UNSUPPORTED_THRESHOLD) {
                                Log.w("RelayPool", "Relay ${relay.config.url} doesn't support standard protocol ($count unsupported notices), disconnecting")
                                addConsoleEntry(ConsoleLogEntry(
                                    relayUrl = relay.config.url,
                                    type = ConsoleLogType.NOTICE,
                                    message = "Disconnected: relay does not support standard Nostr protocol"
                                ))
                                disconnectRelay(relay.config.url)
                                blockedUrls = blockedUrls + relay.config.url
                            }
                        }
                    }
                    is RelayMessage.Closed -> {
                        addConsoleEntry(ConsoleLogEntry(
                            relayUrl = relay.config.url,
                            type = ConsoleLogType.NOTICE,
                            message = "CLOSED [${msg.subscriptionId}]: ${msg.message}"
                        ))
                        if (DiagnosticLogger.isEnabled &&
                            (msg.subscriptionId.startsWith("notif") || msg.subscriptionId == "dms")) {
                            DiagnosticLogger.log("CLOSED", "sub=${msg.subscriptionId} relay=${relay.config.url} " +
                                "msg=${msg.message}")
                        }
                        if (appIsActive && isRateLimitMessage(msg.message)) {
                            healthTracker?.onRateLimitHit(relay.config.url)
                        }
                        if (msg.subscriptionId.startsWith("grp-")) {
                            scope.launch {
                                groupRelayErrors.emit(Triple(relay.config.url, msg.subscriptionId, msg.message))
                            }
                        }
                    }
                    else -> {}
                }
            }
        }
        scope.launch(parentJob) {
            relay.connectionErrors.collect { if (appIsActive) addConsoleEntry(it) }
        }
        scope.launch(parentJob) {
            relay.connectionState.collect { connected ->
                if (relayIndex[relay.config.url] !== relay) return@collect
                Log.d("RLC", "[Pool] connectionState=$connected for ${relay.config.url} | relay.isConnected=${relay.isConnected} appIsActive=$appIsActive isReconnecting=$isReconnecting")
                updateConnectedCount()
                if (connected) {
                    // Always resync regardless of appIsActive — relays that connect
                    // during the awaitAnyConnected window (before appIsActive=true)
                    // would otherwise miss their subscriptions entirely.
                    resyncSubscriptions(relay)
                    if (appIsActive && !isReconnecting) healthTracker?.onRelayConnected(relay.config.url)
                } else {
                    if (appIsActive && !isReconnecting) healthTracker?.closeSession(relay.config.url)
                    clearRelayAuthSession(relay.config.url)
                    subscriptionTracker.untrackRelay(relay.config.url)
                }
            }
        }
        collectRelayFailures(relay, parentJob)
        collectAuthChallenges(relay, parentJob)
    }

    private fun collectAuthChallenges(relay: Relay, parentJob: Job) {
        scope.launch(parentJob) {
            relay.authChallenges.collect { challenge ->
                val url = relay.config.url
                val request = synchronized(authLock) {
                    if (authSigner == null || relayIndex[url] !== relay || !relay.isConnected) {
                        null
                    } else {
                        clearRelayAuthSession(url)
                        val trusted = url in pinnedRelayUrls || dmRelays.any { it.config.url == url }
                        val needsApproval = url in dmDeliveryTargets || url in groupRelayAuthTargets
                        when {
                            trusted && !relay.config.auth -> null
                            !trusted && !needsApproval -> null
                            else -> {
                                val pending = PendingAuthRequest(url, challenge)
                                authSessions[url] = pending
                                if (!trusted && url !in userApprovedAuthRelays) {
                                    _pendingAuthRequest.value = pending
                                    null
                                } else {
                                    pending
                                }
                            }
                        }
                    }
                }
                if (request != null) sendAuth(request)
            }
        }
    }

    /** Number of persistent relays watched by startup recovery (ephemeral relays are demand-driven). */
    fun getManagedRelayCount(): Int = relays.size + dmRelays.size + groupRelays.size

    /** Connected persistent, DM and group relays; excludes demand-driven ephemeral sockets. */
    fun getManagedConnectedCount(): Int =
        relays.count { it.isConnected } +
            dmRelays.count { it.isConnected } +
            groupRelays.values.count { it.isConnected }

    /**
     * Recycle only relays that have stopped making progress. A valid retry or
     * deliberate cooldown is left untouched by Relay.recoverIfStalled().
     */
    fun recoverStalledConnections(staleAfterMs: Long = 30_000L): Int {
        if (torSwitchInProgress || isReconnecting) return 0
        val candidates = (relays + dmRelays + groupRelays.values).distinct()
        val recovered = candidates.count { it.recoverIfStalled(staleAfterMs = staleAfterMs) }
        if (recovered > 0) {
            Log.w("RLC", "[Pool] watchdog recovered $recovered/${candidates.size} stalled relay connections")
            if (DiagnosticLogger.isEnabled) {
                DiagnosticLogger.log("WATCHDOG_POOL_RECOVERY", "recovered=$recovered managed=${candidates.size} managedConnected=${getManagedConnectedCount()} totalConnected=${connectedCount.value}")
            }
        }
        updateConnectedCount()
        return recovered
    }

    private fun updateConnectedCount() {
        val permanent = relays.count { it.isConnected }
        val dm = dmRelays.count { it.isConnected }
        val group = groupRelays.values.count { it.isConnected }
        val ephemeral = ephemeralRelays.values.count { it.isConnected }
        val total = permanent + dm + group + ephemeral
        val prev = _connectedCount.value
        _connectedCount.value = total
        if (total != prev) {
            Log.d("RLC", "[Pool] connectedCount $prev → $total (persistent=$permanent/${relays.size} dm=$dm/${dmRelays.size} group=$group/${groupRelays.size} ephemeral=$ephemeral/${ephemeralRelays.size}) appIsActive=$appIsActive")
        }
    }

    fun getAllConnectedUrls(): List<String> {
        val urls = mutableListOf<String>()
        for (relay in relays) {
            if (relay.isConnected) urls.add(relay.config.url)
        }
        for ((url, relay) in ephemeralRelays) {
            if (relay.isConnected) urls.add(url)
        }
        return urls
    }

    fun sendToWriteRelays(message: String): Int {
        val isEvent = message.startsWith("[\"EVENT\"")
        var sentCount = 0
        for (relay in relays) {
            if (relay.config.write) {
                if (relay.send(message)) sentCount++
                if (isEvent && appIsActive) healthTracker?.onEventSent(relay.config.url, message.length)
            }
        }
        // Also forward to local relay for own published events
        if (isEvent && localRelay != null && localRelayConfig?.enabled == true) {
            localRelay?.send(message)
        }
        return sentCount
    }

    /**
     * Publish to the curated public NIP-99 relay set, without changing a user's
     * configured NIP-65 read/write permissions. User write relays are sent separately.
     */
    fun sendToMarketplaceWriteRelays(message: String, urls: List<String>): Int {
        val personalWriteUrls = getWriteRelayUrls().toSet()
        val isEvent = message.startsWith("[\"EVENT\"")
        var sentCount = 0
        for (url in urls.distinct()) {
            if (url in personalWriteUrls) continue
            val relay = relayIndex[url] ?: continue
            if (!relay.config.write || !relay.isConnected) continue
            if (relay.send(message)) {
                sentCount++
                if (isEvent && appIsActive) healthTracker?.onEventSent(url, message.length)
            }
        }
        return sentCount
    }

    /** Send an EVENT message to all relays (read + write) so every relay gets it. */
    fun sendToAllRelays(message: String): Int {
        var sentCount = 0
        for (relay in relays) {
            if (relay.send(message)) sentCount++
        }
        return sentCount
    }

    /**
     * Reconnects every disconnected user-configured write relay and waits for the
     * full writable set or the timeout. Returns the number actually connected.
     */
    suspend fun ensureWriteRelaysConnected(timeoutMs: Long = 8000): Int {
        val writeRelays = relays.filter { it.config.write }
        if (writeRelays.isEmpty()) return 0

        val disconnected = writeRelays.filterNot { it.isConnected }
        if (disconnected.isNotEmpty()) {
            Log.d("RLC", "[Pool] ensureWriteRelaysConnected — reconnecting ${disconnected.size}/${writeRelays.size} write relays")
            for (relay in disconnected) {
                relay.resetBackoff()
                relay.connect()
            }
        }

        // Wait for the full writable set, not merely the first connected relay.
        // If one relay stays offline, the timeout still allows publishing to those
        // that are ready instead of blocking the listing indefinitely.
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val connected = writeRelays.count { it.isConnected }
            if (connected == writeRelays.size) return connected
            delay(200)
        }
        val final = writeRelays.count { it.isConnected }
        Log.d("RLC", "[Pool] ensureWriteRelaysConnected — timed out, $final/${writeRelays.size} connected")
        return final
    }

    /**
     * Re-send an existing signed event to configured public write relays.
     * The event is not re-signed or wrapped in a repost, and the app's separate
     * local relay is deliberately excluded because it may already hold the event.
     * Every relay's NIP-20 OK is collected so the caller can distinguish accepted,
     * duplicate, rejected, offline and unconfirmed destinations.
     */
    suspend fun broadcastEvent(
        event: NostrEvent,
        connectTimeoutMs: Long = 5_000L,
        acknowledgementTimeoutMs: Long = 8_000L
    ): EventBroadcastReport {
        if (event.kind in setOf(4, 13, 14, 15, 1059)) {
            return EventBroadcastReport(event.id, emptyList(), EventBroadcastFailure.PRIVATE_EVENT)
        }
        if (!kotlinx.coroutines.withContext(Dispatchers.Default) { event.verifySignature() }) {
            return EventBroadcastReport(event.id, emptyList(), EventBroadcastFailure.INVALID_SIGNATURE)
        }

        val localUrl = localRelayConfig?.takeIf { it.enabled }?.url
        val targets = relays
            .filter { it.config.write && it.config.url !in blockedUrls && it.config.url != localUrl }
            .distinctBy { it.config.url }
        if (targets.isEmpty()) {
            return EventBroadcastReport(event.id, emptyList(), EventBroadcastFailure.NO_WRITE_RELAYS)
        }

        // Recover relays already known to be disconnected before the first attempt.
        ensureWriteRelaysConnected(timeoutMs = connectTimeoutMs)

        val targetUrls = targets.map { it.config.url }.toSet()
        val acknowledgements = java.util.concurrent.ConcurrentHashMap<String, PublishResult>()
        val collector = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            publishResults
                .filter { it.eventId == event.id && it.relayUrl in targetUrls }
                .collect { result -> acknowledgements.putIfAbsent(result.relayUrl, result) }
        }

        try {
            // Keep one immutable EVENT frame for both attempts: same event ID and signature.
            val message = ClientMessage.event(event)
            val sentUrls = mutableSetOf<String>()

            fun sendToRelay(relay: Relay): Boolean {
                val url = relay.config.url
                // An OK may arrive while reconnecting; never resend after it has been observed.
                if (acknowledgements.containsKey(url)) return false
                val sent = relay.send(message, queueIfDisconnected = false)
                if (sent) {
                    sentUrls.add(url)
                    if (appIsActive) healthTracker?.onEventSent(url, message.length)
                }
                return sent
            }

            fun pendingUrls(relayUrls: Collection<String>): Boolean =
                relayUrls.any { !acknowledgements.containsKey(it) }

            suspend fun awaitAcknowledgements(relayUrls: Collection<String>, timeoutMs: Long) {
                if (relayUrls.isEmpty()) return
                val deadline = System.currentTimeMillis() + timeoutMs
                while (pendingUrls(relayUrls) && System.currentTimeMillis() < deadline) {
                    delay(50)
                }
            }

            targets.forEach { relay -> sendToRelay(relay) }
            awaitAcknowledgements(sentUrls, acknowledgementTimeoutMs)

            // OkHttp can accept a WebSocket write on a half-open socket. If a relay
            // did not answer, recycle only that relay and retry the exact same event.
            // If the first write actually arrived, the relay's second OK will normally
            // identify the event as a duplicate instead of creating another publication.
            val retryTargets = targets.filter { shouldRetryEventBroadcast(acknowledgements[it.config.url]) }
            if (retryTargets.isNotEmpty()) {
                Log.w("RLC", "[Pool] Broadcast received no OK from ${retryTargets.size}/${targets.size} relay(s); reconnecting and retrying the same event")
                retryTargets.forEach { relay ->
                    relay.forceDisconnect()
                    relay.resetBackoff()
                    relay.connect()
                }

                val reconnectDeadline = System.currentTimeMillis() + connectTimeoutMs
                while (retryTargets.any { !it.isConnected } && System.currentTimeMillis() < reconnectDeadline) {
                    delay(200)
                }

                val retriedUrls = mutableSetOf<String>()
                retryTargets.forEach { relay ->
                    val url = relay.config.url
                    if (!acknowledgements.containsKey(url) && relay.isConnected && sendToRelay(relay)) {
                        retriedUrls.add(url)
                    }
                }
                awaitAcknowledgements(retriedUrls, acknowledgementTimeoutMs)
            }

            val relayResults = targets.map { relay ->
                val result = acknowledgements[relay.config.url]
                EventBroadcastRelayResult(
                    relayUrl = relay.config.url,
                    status = classifyEventBroadcastStatus(relay.config.url in sentUrls, result),
                    detail = result?.message.orEmpty()
                )
            }
            return EventBroadcastReport(eventId = event.id, relayResults = relayResults)
        } finally {
            collector.cancel()
        }
    }

    /**
     * Bring up temporary writable connections to the public marketplace relay set.
     * Existing personal read-only relays are never promoted: only a temporary
     * connection created specifically for this NIP-99 destination is writable.
     */
    suspend fun ensureMarketplaceWriteRelaysConnected(
        urls: List<String>,
        timeoutMs: Long = 8000,
        forceReconnect: Boolean = false
    ): Int {
        val requested = urls.distinct().filter {
            it !in blockedUrls && RelayConfig.isValidUrl(it)
        }

        for (url in requested) {
            var existing = relayIndex[url]

            // An earlier lookup may have left a read-only ephemeral connection.
            // Replace that temporary socket so this marketplace target can be written to.
            if (existing != null && ephemeralRelays.containsKey(url) && !existing.config.write) {
                ephemeralRelays.remove(url)
                ephemeralLastUsed.remove(url)
                if (relayIndex[url] === existing) relayIndex.remove(url)
                existing.disconnect()
                cancelRelayJobs(url)
                activeSubscriptions.remove(url)
                subscriptionTracker.untrackRelay(url)
                existing = null
            }

            // Do not override an explicit read-only setting on a persistent user relay.
            // Existing writable marketplace sockets are explicitly reconnected on retry.
            if (existing != null) {
                if (ephemeralRelays.containsKey(url) && existing.config.write) {
                    if (forceReconnect) {
                        existing.forceDisconnect()
                        existing.resetBackoff()
                        existing.connect()
                    } else if (!existing.isConnected) {
                        existing.resetBackoff()
                        existing.connect()
                    }
                }
                continue
            }

            cleanupEphemeralRelays()
            if (ephemeralRelays.size >= MAX_EPHEMERAL) {
                // Reclaim only an idle, non-target temporary socket; never evict a
                // live subscription or a requested Marketplace writer to publish.
                val idle = ephemeralLastUsed.entries
                    .filter { it.key !in requested && activeSubscriptions[it.key].isNullOrEmpty() }
                    .minByOrNull { it.value }?.key
                if (idle != null) {
                    ephemeralRelays.remove(idle)?.disconnect()
                    ephemeralLastUsed.remove(idle)
                    relayIndex.remove(idle)
                    cancelRelayJobs(idle)
                    activeSubscriptions.remove(idle)
                    subscriptionTracker.untrackRelay(idle)
                    authenticatedRelays.remove(idle)
                }
                if (ephemeralRelays.size >= MAX_EPHEMERAL) {
                    Log.w("RLC", "[Pool] Marketplace write relay skipped: ephemeral capacity reached ($url)")
                    continue
                }
            }

            val relay = Relay(RelayConfig(url, read = true, write = true), clientProvider, scope)
            relay.autoReconnect = true
            wireByteTracking(relay)
            relayIndex[url] = relay
            collectMessages(relay)
            ephemeralRelays[url] = relay
            ephemeralLastUsed[url] = System.currentTimeMillis()
            relay.connect()
        }

        val writableTargets = requested.filter { relayIndex[it]?.config?.write == true }
        if (writableTargets.isEmpty()) return 0

        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val connected = writableTargets.count { relayIndex[it]?.isConnected == true }
            if (connected == writableTargets.size) {
                updateConnectedCount()
                return connected
            }
            delay(200)
        }
        val final = writableTargets.count { relayIndex[it]?.isConnected == true }
        updateConnectedCount()
        Log.d("RLC", "[Pool] Marketplace write relays ready: $final/${writableTargets.size}")
        return final
    }

    /** Ensure all persistent relays are connected, reconnecting any that are down. */
    suspend fun ensureAllRelaysConnected(timeoutMs: Long = 5000): Int {
        val disconnected = relays.filter { !it.isConnected }
        if (disconnected.isEmpty()) return relays.size

        Log.d("RLC", "[Pool] ensureAllRelaysConnected — ${relays.size - disconnected.size}/${relays.size} connected, reconnecting ${disconnected.size}")
        for (relay in disconnected) {
            relay.resetBackoff()
            relay.connect()
        }

        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val connected = relays.count { it.isConnected }
            if (connected >= relays.size) {
                Log.d("RLC", "[Pool] ensureAllRelaysConnected — all $connected relay(s) connected")
                return connected
            }
            delay(200)
        }
        val final = relays.count { it.isConnected }
        Log.d("RLC", "[Pool] ensureAllRelaysConnected — timed out, $final/${relays.size} connected")
        return final
    }

    /**
     * Start tracking OK responses for a published event.
     * Updates [broadcastState] as relays respond, then auto-clears after all respond or timeout.
     */
    fun trackPublish(eventId: String, sentCount: Int) {
        _broadcastState.value = BroadcastState(accepted = 0, sent = sentCount)
        scope.launch {
            var accepted = 0
            var received = 0
            withTimeoutOrNull(5000L) {
                _publishResults
                    .filter { it.eventId == eventId }
                    .collect {
                        if (it.accepted) accepted++
                        received++
                        _broadcastState.value = BroadcastState(accepted = accepted, sent = sentCount)
                        if (received >= sentCount) return@collect
                    }
            }
            delay(1500)
            _broadcastState.value = null
        }
    }

    /**
     * Runs [send] and waits for the first accepted NIP-20 OK for [eventId].
     *
     * The OK collector is started BEFORE [send] runs so a fast acknowledgment
     * cannot be missed. While waiting it also drives [broadcastState] for the
     * broadcast pill, replacing [trackPublish] for callers of this method.
     *
     * Returns the sent count from [send] plus whether any relay accepted the
     * event within [timeoutMs]. An unconfirmed outcome means no relay
     * acknowledged the event; with a half-open socket (e.g. after device
     * sleep) OkHttp still reports the enqueue as successful, so this is the
     * only reliable delivery signal.
     */
    suspend fun publishWithConfirmation(
        eventId: String,
        timeoutMs: Long = PUBLISH_OK_TIMEOUT_MS,
        send: suspend () -> Int
    ): PublishOutcome {
        val firstAccepted = CompletableDeferred<Unit>()
        var accepted = 0
        var sent = 0
        val collector = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            publishResults
                .filter { it.eventId == eventId }
                .collect { result ->
                    if (result.accepted) {
                        accepted++
                        if (!firstAccepted.isCompleted) firstAccepted.complete(Unit)
                    }
                    _broadcastState.value = BroadcastState(accepted = accepted, sent = sent)
                }
        }
        sent = send()
        if (sent == 0) {
            collector.cancel()
            return PublishOutcome(0, false)
        }
        _broadcastState.value = BroadcastState(accepted = accepted, sent = sent)
        val confirmed = withTimeoutOrNull(timeoutMs) {
            firstAccepted.await()
            true
        } ?: false
        // Keep counting straggler OKs for the pill briefly, then clear it
        // (mirrors trackPublish's lifecycle).
        scope.launch {
            delay(4000)
            collector.cancel()
            delay(1500)
            _broadcastState.value = null
        }
        return PublishOutcome(sent, confirmed)
    }

    /**
     * Force-reconnects all write relays by tearing down their sockets and
     * reconnecting. Unlike [ensureWriteRelaysConnected], this also recycles
     * relays whose [Relay.isConnected] flag is stale (half-open TCP after
     * device sleep, where OkHttp has not yet noticed the dead socket).
     * Returns the number of write relays connected after waiting up to
     * [timeoutMs].
     */
    suspend fun cycleWriteRelays(timeoutMs: Long = 8000): Int {
        val writeRelays = relays.filter { it.config.write }
        if (writeRelays.isEmpty()) return 0
        Log.d("RLC", "[Pool] cycleWriteRelays — recycling ${writeRelays.size} write relay socket(s)")
        for (relay in writeRelays) {
            relay.forceDisconnect()
            relay.resetBackoff()
            relay.connect()
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val connected = writeRelays.count { it.isConnected }
            if (connected == writeRelays.size) return connected
            delay(200)
        }
        return writeRelays.count { it.isConnected }
    }

    fun sendToReadRelays(message: String) {
        val subId = extractSubId(message)
        var sentCount = 0
        for (relay in relays) {
            if (relay.config.read) {
                if (subId != null) {
                    if (!subscriptionTracker.hasCapacity(relay.config.url, subId)) continue
                    subscriptionTracker.track(relay.config.url, subId)
                    trackSubscription(relay.config.url, subId, message)
                }
                relay.send(message)
                sentCount++
            }
        }
        if (subId != null) {
            logSubStart(subId, message)
            Log.d("RLC", "[Pool] sendToReadRelays sub=$subId → $sentCount relays")
        }
    }

    fun sendToAll(message: String) {
        val subId = extractSubId(message)
        var sentCount = 0
        for (relay in relays) {
            if (subId != null) {
                if (!subscriptionTracker.hasCapacity(relay.config.url, subId)) continue
                subscriptionTracker.track(relay.config.url, subId)
                trackSubscription(relay.config.url, subId, message)
            }
            relay.send(message)
            sentCount++
        }
        if (subId != null) {
            logSubStart(subId, message)
            Log.d("RLC", "[Pool] sendToAll sub=$subId → $sentCount relays")
        }
    }

    /** Mark which relay URLs are the user's own pinned relays (from NIP-65). */
    fun setPinnedRelays(urls: Set<String>) {
        pinnedRelayUrls = urls
    }

    fun getPinnedRelayUrls(): Set<String> = pinnedRelayUrls

    /**
     * Send to only the first [maxRelays] connected relays (prioritizing pinned relays).
     * Used for metadata fetches where full broadcast is wasteful.
     */
    fun sendToTopRelays(message: String, maxRelays: Int = 10): Int {
        val subId = extractSubId(message)
        var sentCount = 0
        // Send to pinned relays first
        for (relay in relays) {
            if (sentCount >= maxRelays) break
            if (relay.config.url in pinnedRelayUrls && relay.isConnected) {
                if (subId != null) {
                    if (!subscriptionTracker.hasCapacity(relay.config.url, subId)) continue
                    subscriptionTracker.track(relay.config.url, subId)
                    trackSubscription(relay.config.url, subId, message)
                }
                relay.send(message)
                sentCount++
            }
        }
        // Fill remaining slots with other connected relays
        for (relay in relays) {
            if (sentCount >= maxRelays) break
            if (relay.config.url !in pinnedRelayUrls && relay.isConnected) {
                if (subId != null) {
                    if (!subscriptionTracker.hasCapacity(relay.config.url, subId)) continue
                    subscriptionTracker.track(relay.config.url, subId)
                    trackSubscription(relay.config.url, subId, message)
                }
                relay.send(message)
                sentCount++
            }
        }
        if (subId != null) {
            logSubStart(subId, message)
            Log.d("RLC", "[Pool] sendToTopRelays sub=$subId → $sentCount/$maxRelays relays")
        }
        return sentCount
    }

    fun sendToRelay(url: String, message: String) {
        val subId = extractSubId(message)
        if (subId != null) {
            if (!subscriptionTracker.hasCapacity(url, subId)) {
                Log.d("RLC", "[Pool] sendToRelay($url) SKIPPED sub=$subId — no capacity")
                return
            }
            subscriptionTracker.track(url, subId)
            trackSubscription(url, subId, message)
        }
        val relay = relayIndex[url]
        if (relay == null) {
            Log.d("RLC", "[Pool] sendToRelay($url) SKIPPED — not in relayIndex")
        } else {
            val sent = relay.send(message)
            if (subId != null) {
                logSubStart(subId, message)
                Log.d("RLC", "[Pool] sendToRelay($url) sub=$subId sent=$sent connected=${relay.isConnected}")
            }
        }
    }

    /** Extracts subscription ID from a REQ message: ["REQ","subId",...] */
    private fun extractSubId(message: String): String? {
        if (!message.startsWith("[\"REQ\",\"")) return null
        val start = 8 // after ["REQ","
        val end = message.indexOf('"', start)
        return if (end > start) message.substring(start, end) else null
    }

    private fun logSubStart(subId: String, message: String) {
        if (subStartTimes.putIfAbsent(subId, System.currentTimeMillis()) != null) return // already logged
        // message format: ["REQ","subId",{filter...}]
        val filterStart = 8 + subId.length + 2  // skip past ["REQ","<subId>",
        val filterSummary = if (filterStart < message.length) message.substring(filterStart).take(300) else "(none)"
        Log.d("SUBLOG", "NEW sub=$subId | $filterSummary")
    }

    /** Track a REQ message for a relay so it can be re-sent on reconnect. */
    private fun trackSubscription(relayUrl: String, subId: String, message: String) {
        activeSubscriptions.getOrPut(relayUrl) {
            java.util.concurrent.ConcurrentHashMap()
        }[subId] = message
    }

    /** Remove a tracked subscription for a relay. */
    private fun untrackSubscription(relayUrl: String, subId: String) {
        activeSubscriptions[relayUrl]?.remove(subId)
    }

    /**
     * Open a connection to a relay without sending any messages — useful to trigger the AUTH
     * handshake before sending an event that requires authentication.
     */
    fun connectEphemeralRelay(url: String) {
        if (url in blockedUrls) return
        if (!RelayConfig.isValidUrl(url) && !RelayConfig.isLocalRelayUrl(url)) return
        if (ephemeralRelays.containsKey(url) || relayIndex.containsKey(url)) return
        if (ephemeralRelays.size >= MAX_EPHEMERAL) return
        ephemeralRelays.computeIfAbsent(url) {
            val relay = Relay(RelayConfig(url, read = true, write = false), clientProvider, scope)
            relay.autoReconnect = false
            wireByteTracking(relay)
            relayIndex[url] = relay
            collectMessages(relay)
            relay.connect()
            relay
        }
        ephemeralLastUsed[url] = System.currentTimeMillis()
    }

    fun sendToRelayOrEphemeral(
        url: String,
        message: String,
        skipBadCheck: Boolean = false,
        write: Boolean = false,
        autoReconnect: Boolean = false,
    ): Boolean {
        if (url in blockedUrls) return false
        if (!skipBadCheck && healthTracker?.isBad(url) == true) return false
        if (!RelayConfig.isValidUrl(url) && !RelayConfig.isLocalRelayUrl(url)) return false

        // Check cooldown for failed relays
        val cooldownUntil = relayCooldowns[url]
        if (cooldownUntil != null && System.currentTimeMillis() < cooldownUntil) return false

        // O(1) lookup in persistent/DM relay index
        relayIndex[url]?.let { existing ->
            // Don't use this path for ephemeral relays (they're in relayIndex too)
            if (!ephemeralRelays.containsKey(url)) {
                val subId = extractSubId(message)
                if (subId != null) {
                    if (!subscriptionTracker.hasCapacity(url, subId)) {
                        Log.d("RLC", "[Pool] sendToRelayOrEphemeral($url) SKIPPED sub=$subId — no capacity")
                        return false
                    }
                    subscriptionTracker.track(url, subId)
                    trackSubscription(url, subId, message)
                }
                existing.send(message)
                return true
            }
        }

        // Cap ephemeral relays to prevent connection explosion.
        // Evict the least-recently-used ephemeral relay to make room — user-initiated
        // connections (relay feed, thread views) shouldn't fail because stale outbox
        // routing connections filled the pool.
        if (!ephemeralRelays.containsKey(url) && ephemeralRelays.size >= MAX_EPHEMERAL) {
            val lruEntry = ephemeralLastUsed.minByOrNull { it.value }
            if (lruEntry != null) {
                val evictUrl = lruEntry.key
                Log.d("RLC", "[Pool] ephemeral cap reached — evicting LRU ephemeral $evictUrl")
                ephemeralRelays.remove(evictUrl)?.disconnect()
                ephemeralLastUsed.remove(evictUrl)
                relayIndex.remove(evictUrl)
                cancelRelayJobs(evictUrl)
                activeSubscriptions.remove(evictUrl)
                subscriptionTracker.untrackRelay(evictUrl)
                updateConnectedCount()
            } else {
                Log.d("RLC", "[Pool] sendToRelayOrEphemeral($url) SKIPPED — ephemeral cap ($MAX_EPHEMERAL) reached")
                return false
            }
        }

        // Create ephemeral relay if needed — computeIfAbsent is atomic on ConcurrentHashMap
        var isNew = false
        val ephemeral = ephemeralRelays.computeIfAbsent(url) {
            isNew = true
            val relay = Relay(RelayConfig(url, read = true, write = write), clientProvider, scope)
            relay.autoReconnect = autoReconnect
            wireByteTracking(relay)
            relayIndex[url] = relay
            collectMessages(relay)
            relay.connect()
            relay
        }
        // Upgrade existing ephemeral to writable/reconnectable if requested
        if (!isNew && autoReconnect && !ephemeral.autoReconnect) {
            ephemeral.autoReconnect = true
        }
        val subId = extractSubId(message)
        if (subId != null) {
            if (!subscriptionTracker.hasCapacity(url, subId)) return false
            subscriptionTracker.track(url, subId)
            trackSubscription(url, subId, message)
            logSubStart(subId, message)
        }
        ephemeralLastUsed[url] = System.currentTimeMillis()
        val sent = ephemeral.send(message)
        return sent || isNew
    }

    private fun cooldownForFailure(httpCode: Int?): Long {
        return if (httpCode != null && httpCode in 400..499) COOLDOWN_REJECTED_MS else COOLDOWN_DOWN_MS
    }

    private fun collectRelayFailures(relay: Relay, parentJob: Job) {
        scope.launch(parentJob) {
            relay.failures.collect { failure ->
                val url = relay.config.url
                // Match by instance, not URL alone: a delayed failure from an evicted
                // relay must never remove a newer connection created for the same URL.
                val isEphemeral = ephemeralRelays[url] === relay
                // Never mark ephemeral relays bad in the health tracker — they're user-initiated
                // (search, outbox routing) and already have an in-memory cooldown. Persisting them
                // as bad would silently block search and outbox queries across sessions.
                if (appIsActive && !isEphemeral) {
                    when {
                        failure.httpCode == 429 -> healthTracker?.onRateLimitHit(url)
                        failure.httpCode != null && failure.httpCode in 500..599 ->
                            healthTracker?.onServerError(url, failure.httpCode)
                    }
                }
                // Only apply cooldowns to ephemeral relays.
                // Persistent/DM relays just use the default 3s retry in Relay.reconnect()
                // with no additional cooldown — avoids cascading delays on app resume.
                if (isEphemeral) {
                    val cooldownMs = cooldownForFailure(failure.httpCode)
                    val until = System.currentTimeMillis() + cooldownMs
                    relay.cooldownUntil = until
                    relayCooldowns[url] = until

                    // The WebSocket may already have scheduled an auto-reconnect before this
                    // collector receives the failure. Retire this exact instance and cancel its
                    // socket/retry/collector lifecycle; leave any replacement for the same URL
                    // untouched.
                    val removedFromEphemeral = removeIfExpectedInstance(ephemeralRelays, url, relay)
                    relay.autoReconnect = false
                    relay.reconnectEnabled = false
                    relay.disconnect()

                    if (removedFromEphemeral && removeIfExpectedInstance(relayIndex, url, relay)) {
                        ephemeralLastUsed.remove(url)
                        activeSubscriptions.remove(url)
                        subscriptionTracker.untrackRelay(url)
                        clearRelayAuthSession(url)
                        updateConnectedCount()
                    }
                    if (relayJobs.remove(url, parentJob)) parentJob.cancel()

                    Log.d("RelayPool", "Cooldown ${cooldownMs / 1000}s for ephemeral $url (http=${failure.httpCode}); socket and collector retired")
                } else {
                    Log.d("RelayPool", "Failure on persistent relay $url (http=${failure.httpCode}), will retry in 3s")
                }
            }
        }
    }

    /**
     * Re-send all tracked subscriptions for a relay after it reconnects.
     * This ensures data flows immediately instead of the relay sitting idle.
     */
    private fun resyncSubscriptions(relay: Relay) {
        val subs = activeSubscriptions[relay.config.url] ?: run {
            Log.d("RLC", "[Pool] resync ${relay.config.url}: no tracked subscriptions")
            return
        }
        // Snapshot to avoid ConcurrentModificationException — reconnectAll can clear
        // activeSubscriptions on a different thread while we iterate here.
        val snapshot = try { subs.entries.toList() } catch (e: Exception) {
            Log.w("RLC", "[Pool] resync ${relay.config.url}: snapshot failed (concurrent modification)")
            return
        }
        if (snapshot.isEmpty()) {
            Log.d("RLC", "[Pool] resync ${relay.config.url}: 0 subscriptions (empty map)")
            return
        }
        Log.d("RLC", "[Pool] resync ${relay.config.url}: sending ${snapshot.size} subs: ${snapshot.map { it.key }}")
        if (DiagnosticLogger.isEnabled) {
            DiagnosticLogger.log("RESYNC", "relay=${relay.config.url} subs=${snapshot.map { it.key }}")
        }
        for ((_, message) in snapshot) {
            relay.send(message)
        }
    }

    private fun isRateLimitMessage(message: String): Boolean {
        return message.contains("rate", ignoreCase = true) ||
            message.contains("throttle", ignoreCase = true) ||
            message.contains("slow down", ignoreCase = true) ||
            message.contains("too many", ignoreCase = true)
    }

    private fun isUnsupportedMessage(message: String): Boolean {
        return message.contains("unsupported", ignoreCase = true) ||
            message.contains("not supported", ignoreCase = true) ||
            message.contains("unknown message", ignoreCase = true)
    }

    /** Loopback/LAN hosts get the never-proxied client — Tor refuses private
     *  network targets, and they can't leak the user's IP anyway. */
    private fun clientProviderFor(url: String): () -> OkHttpClient {
        val host = url.substringAfter("://").substringBefore("/").substringBefore(":")
        val isPrivate = host == "localhost" || host == "127.0.0.1" || host == "[::1]" ||
            host.startsWith("10.") || host.startsWith("192.168.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(host)
        return if (isPrivate) ({ HttpClientFactory.getLoopbackClient() }) else clientProvider
    }

    /** True while a Tor toggle is replacing the relay client — blocks reconnect
     *  storms against a SOCKS port that isn't up yet (which would trip the
     *  per-relay 5-minute connection-attempt cooldown). */
    @Volatile var torSwitchInProgress = false
        private set

    /** Immediately tears down every WebSocket and suppresses all reconnect paths.
     *  Call before starting/stopping the Tor daemon. */
    fun suspendForTorSwitch() {
        torSwitchInProgress = true
        val all = relays + dmRelays + groupRelays.values + ephemeralRelays.values + listOfNotNull(localRelay)
        for (relay in all) {
            relay.reconnectEnabled = false
            relay.forceDisconnect()
        }
        updateConnectedCount()
        Log.d("RLC", "[Pool] suspendForTorSwitch — dropped ${all.size} relay sockets")
    }

    /** Re-enables connections after a Tor switch; relays resolve the new client
     *  through their provider on connect. */
    fun resumeAfterTorSwitch() {
        torSwitchInProgress = false
        localRelay?.let { if (it.config.url == localRelayConfig?.url) { it.reconnectEnabled = true; it.connect() } }
        reconnectAll()
        Log.d("RLC", "[Pool] resumeAfterTorSwitch — reconnect issued")
    }

    fun reconnectAll(): Int {
        if (torSwitchInProgress) {
            Log.d("RLC", "[Pool] reconnectAll() skipped — Tor switch in progress")
            return 0
        }
        clearAuthSessions()
        Log.d("RLC", "[Pool] reconnectAll() START — persistent=${relays.size} dm=${dmRelays.size} groups=${groupRelays.size} ephemeral=${ephemeralRelays.size} activeSubs=${activeSubscriptions.size}")
        reconnectGeneration++
        isReconnecting = true
        // Clear all cooldowns — background failures shouldn't block reconnection
        relayCooldowns.clear()
        // Only keep long-lived subscriptions that won't be re-established by onReconnected.
        // Feed, engagement, loadmore, etc. are transient and will be resent fresh.
        val keepPrefixes = listOf("dms", "notif", "grp-")
        for (relayMap in activeSubscriptions.values) {
            relayMap.keys.retainAll { subId -> keepPrefixes.any { subId.startsWith(it) } }
        }
        // Always tear down and reconnect — we cannot trust isConnected after
        // an OS sleep; the socket may be dead even though the flag says true.
        for (relay in relays) {
            relay.resetBackoff()
            relay.disconnect()
            subscriptionTracker.untrackRelay(relay.config.url)
            relay.reconnectEnabled = true
            relay.connect()
        }
        for (relay in dmRelays) {
            relay.resetBackoff()
            relay.disconnect()
            subscriptionTracker.untrackRelay(relay.config.url)
            relay.reconnectEnabled = true
            relay.connect()
        }
        for (relay in groupRelays.values) {
            relay.resetBackoff()
            relay.disconnect()
            subscriptionTracker.untrackRelay(relay.config.url)
            relay.reconnectEnabled = true
            relay.connect()
        }
        // Evict ALL ephemeral relays — they'll be recreated on demand.
        // Even "connected" ephemerals may be stale and have autoReconnect=false.
        for ((url, relay) in ephemeralRelays) {
            relay.reconnectEnabled = false  // Suppress onFailure errors from disconnect()
            relay.disconnect()
            relayIndex.remove(url)
            cancelRelayJobs(url)
            activeSubscriptions.remove(url)
            subscriptionTracker.untrackRelay(url)
            authenticatedRelays.remove(url)
        }
        ephemeralRelays.clear()
        ephemeralLastUsed.clear()
        isReconnecting = false
        val total = relays.size + dmRelays.size + groupRelays.size
        Log.d("RLC", "[Pool] reconnectAll() END — reconnect requested for $total managed relays, activeSubs remaining=${activeSubscriptions.size}")
        if (DiagnosticLogger.isEnabled) {
            val retainedSubs = activeSubscriptions.values.flatMap { it.keys }.distinct()
            DiagnosticLogger.log("RECONNECT", "reconnectAll completed — $total relays, retainedSubs=$retainedSubs")
        }
        updateConnectedCount()
        return total
    }

    /**
     * Force-reconnects ALL relays by tearing down every WebSocket (even "connected" ones)
     * and rebuilding from scratch. Use this after a long background pause where server-side
     * subscriptions have been silently dropped.
     */
    fun forceReconnectAll() {
        if (torSwitchInProgress) {
            Log.d("RLC", "[Pool] forceReconnectAll() skipped — Tor switch in progress")
            return
        }
        clearAuthSessions()
        Log.d("RLC", "[Pool] forceReconnectAll() START — persistent=${relays.size} dm=${dmRelays.size} groups=${groupRelays.size} ephemeral=${ephemeralRelays.size}")
        reconnectGeneration++
        isReconnecting = true
        // Server-side subscriptions are dead — clear tracker so fresh REQs are sent
        subscriptionTracker.clear()
        activeSubscriptions.clear()
        // Clear all cooldowns — background failures shouldn't block reconnection
        relayCooldowns.clear()
        // Tear down and reconnect persistent relays
        for (relay in relays) {
            relay.resetBackoff()
            relay.disconnect() // Invalidates the old socket callback before enabling the new attempt.
            relay.reconnectEnabled = true
            relay.connect()
        }
        // Tear down and reconnect DM relays
        for (relay in dmRelays) {
            relay.resetBackoff()
            relay.disconnect()
            relay.reconnectEnabled = true
            relay.connect()
        }
        // Tear down and reconnect group chat relays
        for (relay in groupRelays.values) {
            relay.resetBackoff()
            relay.disconnect()
            relay.reconnectEnabled = true
            relay.connect()
        }
        // Evict all ephemeral relays — they'll be recreated on demand
        for ((url, relay) in ephemeralRelays) {
            relay.reconnectEnabled = false  // Suppress onFailure errors from disconnect()
            relay.disconnect()
            relayIndex.remove(url)
            cancelRelayJobs(url)
            authenticatedRelays.remove(url)
        }
        ephemeralRelays.clear()
        ephemeralLastUsed.clear()
        isReconnecting = false
        Log.d("RLC", "[Pool] forceReconnectAll() END — all subs/trackers cleared")
        if (DiagnosticLogger.isEnabled) {
            DiagnosticLogger.log("RECONNECT", "forceReconnectAll completed — all subs cleared")
        }
        updateConnectedCount()
    }

    /**
     * Suspends until at least [minCount] relays are connected, or [timeoutMs] elapses.
     * Returns the connected count at the time of resolution.
     */
    suspend fun awaitAnyConnected(minCount: Int = 1, timeoutMs: Long = 10_000): Int {
        val current = _connectedCount.value
        if (current >= minCount) {
            Log.d("RLC", "[Pool] awaitAnyConnected($minCount) — already at $current, returning immediately")
            return current
        }
        Log.d("RLC", "[Pool] awaitAnyConnected($minCount) — currently $current, waiting up to ${timeoutMs}ms...")
        withTimeoutOrNull(timeoutMs) {
            _connectedCount.first { it >= minCount }
        }
        val result = _connectedCount.value
        Log.d("RLC", "[Pool] awaitAnyConnected($minCount) — resolved with $result")
        return result
    }

    fun closeOnAllRelays(subscriptionId: String) {
        Log.d("RLC", "[Pool] closeOnAllRelays($subscriptionId)")
        if (subscriptionId.startsWith("feed")) {
            Log.d("RLC", "[Pool] closing feed sub — total events=$feedEventCounter deduped=$feedEventDedupCounter")
            feedEventCounter = 0
            feedEventDedupCounter = 0
        }
        subscriptionTracker.untrackAll(subscriptionId)
        subEventCounts.remove(subscriptionId)
        subStartTimes.remove(subscriptionId)
        for (relayMap in activeSubscriptions.values) {
            relayMap.remove(subscriptionId)
        }
        val msg = ClientMessage.close(subscriptionId)
        for (relay in relays) relay.send(msg)
        for (relay in dmRelays) relay.send(msg)
        for (relay in groupRelays.values) relay.send(msg)
        for (relay in ephemeralRelays.values) relay.send(msg)
    }

    fun cleanupEphemeralRelays() {
        val now = System.currentTimeMillis()
        val stale = ephemeralLastUsed.filter { now - it.value > 5 * 60 * 1000 }.keys
        for (url in stale) {
            ephemeralRelays.remove(url)?.disconnect()
            ephemeralLastUsed.remove(url)
            relayIndex.remove(url)
            cancelRelayJobs(url)
            activeSubscriptions.remove(url)
            subscriptionTracker.untrackRelay(url)
            authenticatedRelays.remove(url)
        }
        // Clear expired cooldowns
        val expiredCooldowns = relayCooldowns.filter { now >= it.value }.keys
        for (url in expiredCooldowns) {
            relayCooldowns.remove(url)
        }
    }

    /**
     * Pre-connect an ephemeral relay without sending a message. Use this to start
     * the WebSocket connection early so it's ready when the first REQ arrives.
     */
    fun preConnectEphemeral(url: String) {
        if (url in blockedUrls) return
        if (!RelayConfig.isValidUrl(url) && !RelayConfig.isLocalRelayUrl(url)) return
        if (ephemeralRelays.containsKey(url)) return
        if (ephemeralRelays.size >= MAX_EPHEMERAL) return
        val relay = Relay(RelayConfig(url, read = true, write = false), clientProvider, scope)
        relay.autoReconnect = false
        wireByteTracking(relay)
        relayIndex[url] = relay
        collectMessages(relay)
        ephemeralRelays[url] = relay
        ephemeralLastUsed[url] = System.currentTimeMillis()
        relay.connect()
        Log.d("RLC", "[Pool] preConnectEphemeral($url)")
    }

    fun disconnectRelay(url: String) {
        relayIndex.remove(url)?.disconnect()
        relays.removeAll { it.config.url == url }
        dmRelays.removeAll { it.config.url == url }
        ephemeralRelays.remove(url)
        ephemeralLastUsed.remove(url)
        authenticatedRelays.remove(url)
        subscriptionTracker.untrackRelay(url)
        cancelRelayJobs(url)
        updateConnectedCount()
    }

    fun getRelayUrls(): List<String> = relays.map { it.config.url }

    fun getDmRelayUrls(): List<String> = dmRelays.map { it.config.url }

    fun getReadRelayUrls(): List<String> = relays.filter { it.config.read }.map { it.config.url }

    fun getWriteRelayUrls(): List<String> = relays.filter { it.config.write }.map { it.config.url }

    fun getEphemeralCount(): Int = ephemeralRelays.size

    fun getEphemeralRelayUrls(): List<String> = ephemeralRelays.keys.toList()

    fun getAllRelayUrls(): List<String> {
        val urls = mutableListOf<String>()
        urls.addAll(relays.map { it.config.url })
        urls.addAll(dmRelays.map { it.config.url })
        urls.addAll(ephemeralRelays.keys)
        return urls
    }

    fun isRelayConnected(url: String): Boolean = relayIndex[url]?.isConnected == true

    /** Clear cooldown for a specific relay so it can be retried immediately. */
    fun clearCooldown(url: String) {
        relayCooldowns.remove(url)
    }

    /** Returns remaining cooldown in seconds, or 0 if not on cooldown. */
    fun getRelayCooldownRemaining(url: String): Int {
        val until = relayCooldowns[url] ?: return 0
        val remaining = until - System.currentTimeMillis()
        return if (remaining > 0) (remaining / 1000).toInt() + 1 else 0
    }

    /** Disable auto-reconnect on ephemeral relays so they can be evicted naturally. */
    fun releaseEphemeralRelays(urls: List<String>) {
        for (url in urls) {
            ephemeralRelays[url]?.autoReconnect = false
        }
    }

    fun clearSeenEvents() {
        synchronized(seenLock) {
            seenEvents.evictAll()
        }
    }

    // --- Local relay management ---

    fun updateLocalRelay(config: LocalRelayConfig?, userPubkey: String?) {
        localRelayUserPubkey = userPubkey
        val oldRelay = localRelay
        val oldUrl = oldRelay?.config?.url

        if (config == null || !config.enabled) {
            // Remove local relay
            if (oldRelay != null) {
                oldRelay.forceDisconnect()
                cancelRelayJobs(oldRelay.config.url)
                relayIndex.remove(oldRelay.config.url)
                localRelay = null
                localRelayConfig = null
                Log.d("RLC", "[Pool] local relay removed: $oldUrl")
            }
            return
        }

        localRelayConfig = config

        if (oldUrl == config.url && oldRelay != null) {
            // URL unchanged — just update config, reconnect if needed
            if (!oldRelay.isConnected) oldRelay.connect()
            return
        }

        // Disconnect old if URL changed
        if (oldRelay != null) {
            oldRelay.forceDisconnect()
            cancelRelayJobs(oldRelay.config.url)
            relayIndex.remove(oldRelay.config.url)
        }

        // Create new local relay connection
        val relayConfig = RelayConfig(config.url, read = true, write = true)
        val relay = Relay(relayConfig, clientProviderFor(config.url))
        localRelay = relay
        relayIndex[config.url] = relay
        collectMessages(relay)

        relay.connect()
        Log.d("RLC", "[Pool] local relay connected: ${config.url}")
    }

    fun getLocalRelayUrl(): String? = localRelayConfig?.url

    /** Send a message to the local relay if configured and connected. Fire-and-forget. */
    fun sendToLocalRelay(message: String): Boolean {
        val relay = localRelay ?: return false
        if (localRelayConfig?.enabled != true) return false
        return relay.send(message)
    }

    private fun shouldForwardToLocalRelay(event: NostrEvent): Boolean {
        val config = localRelayConfig ?: return false
        if (!config.enabled) return false
        if (localRelay == null) return false
        if (event.kind !in config.kinds) return false
        return when (config.writePolicy) {
            LocalRelayWritePolicy.OWN_NOTES -> event.pubkey == localRelayUserPubkey
            LocalRelayWritePolicy.TAGGED -> {
                event.pubkey == localRelayUserPubkey ||
                    event.tags.any { it.size >= 2 && it[0] == "p" && it[1] == localRelayUserPubkey }
            }
            LocalRelayWritePolicy.ALL_NOTES -> true
        }
    }

    fun disconnectAll() {
        clearAuthSessions()
        relays.forEach { it.forceDisconnect() }
        relays.clear()
        dmRelays.forEach { it.forceDisconnect() }
        dmRelays.clear()
        groupRelays.values.forEach { it.forceDisconnect() }
        groupRelays.clear()
        ephemeralRelays.values.forEach { it.forceDisconnect() }
        ephemeralRelays.clear()
        ephemeralLastUsed.clear()
        relayCooldowns.clear()
        localRelay?.forceDisconnect()
        localRelay = null
        localRelayConfig = null
        relayIndex.clear()
        relayJobs.values.forEach { it.cancel() }
        relayJobs.clear()
        subscriptionTracker.clear()
        activeSubscriptions.clear()
        unsupportedCounts.clear()
        _connectedCount.value = 0
    }
}

private fun estimateNostrEventCacheWeightBytes(event: NostrEvent): Long {
    var weight = 256L
    weight += (event.id.length + event.pubkey.length + event.sig.length + event.content.length).toLong() * 2L
    for (tag in event.tags) {
        weight += 24L
        for (value in tag) {
            weight += 24L + value.length.toLong() * 2L
        }
    }
    return weight
}
