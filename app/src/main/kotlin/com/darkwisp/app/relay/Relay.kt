package com.darkwisp.app.relay

import com.darkwisp.app.performance.PerformanceStats

import android.util.Log
import com.darkwisp.app.repo.DiagnosticLogger
import com.darkwisp.app.nostr.RelayMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

data class RelayFailure(val relayUrl: String, val httpCode: Int?, val message: String)

class Relay(
    val config: RelayConfig,
    /** Resolved on every (re)connect so a Tor toggle's new client is picked up
     *  without recreating the Relay. */
    private val clientProvider: () -> OkHttpClient,
    private val scope: CoroutineScope? = null
) {
    @Volatile private var webSocket: WebSocket? = null
    private val connectLock = Any()
    @Volatile var isConnected = false
        private set
    @Volatile var autoReconnect = true
    /** Set to false when app is backgrounded to suppress reconnect attempts. */
    @Volatile var reconnectEnabled = true
    @Volatile var cooldownUntil: Long = 0L
    @Volatile private var lastConnectAttemptAt: Long = 0L
    /** Prevents duplicate executor tasks while a connection request is queued. */
    @Volatile private var connectTaskPending = false
    @Volatile private var connectTaskPendingSince = 0L
    /** Invalidates callbacks and queued work from sockets explicitly torn down by the app. */
    @Volatile private var connectGeneration = 0L

    // Connection attempt tracking for automatic backoff
    private val connectAttempts = mutableListOf<Long>()
    private val attemptLock = Any()

    companion object {
        private const val ATTEMPT_WINDOW_MS = 60_000L       // Track attempts in the last 60s
        private const val MAX_ATTEMPTS_IN_WINDOW = 20        // Threshold before backing off
        private const val BACKOFF_COOLDOWN_MS = 5 * 60_000L  // 5 min cooldown when threshold hit

        /** Shared scheduler for non-blocking reconnect delays (avoids blocking OkHttp dispatcher threads). */
        private val reconnectScheduler = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "relay-reconnect").apply { isDaemon = true }
        }

        /** OkHttpClient.newWebSocket() can block on the shared TaskRunner lock for several
         *  seconds under contention — running it on the main thread causes ANRs. Dispatch
         *  connect() through this pool so callers (UI handlers, RelayPool.sendToRelayOrEphemeral)
         *  never wait on it. Sized to allow a few parallel connects without unbounded thread growth. */
        private val connectExecutor = Executors.newFixedThreadPool(4) { r ->
            Thread(r, "relay-connect").apply { isDaemon = true }
        }

        fun createClient(): OkHttpClient = HttpClientFactory.createRelayClient()
    }

    private val sendLock = Any()
    private val opening = com.darkwisp.app.performance.OpeningRequests()
    private val reconnects = java.util.concurrent.atomic.AtomicInteger()
    private val pendingMessages = ConcurrentLinkedQueue<String>()
    private val maxPendingMessages = 50

    private val _messages = MutableSharedFlow<RelayMessage>(extraBufferCapacity = 512)
    val messages: SharedFlow<RelayMessage> = _messages

    private val _connectionState = MutableSharedFlow<Boolean>(replay = 1, extraBufferCapacity = 4)
    val connectionState: SharedFlow<Boolean> = _connectionState

    private val _connectionErrors = MutableSharedFlow<ConsoleLogEntry>(extraBufferCapacity = 16)
    val connectionErrors: SharedFlow<ConsoleLogEntry> = _connectionErrors

    private val _failures = MutableSharedFlow<RelayFailure>(extraBufferCapacity = 16)
    val failures: SharedFlow<RelayFailure> = _failures

    private val _authChallenges = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val authChallenges: SharedFlow<String> = _authChallenges
    @Volatile var lastChallenge: String? = null
        private set

    /** Optional hooks for byte-level tracking (set by RelayPool). */
    var onBytesReceived: ((url: String, size: Int) -> Unit)? = null
    var onBytesSent: ((url: String, size: Int) -> Unit)? = null

    fun connect() {
        val generation = synchronized(connectLock) {
            if (isConnected || webSocket != null || connectTaskPending) return
            connectTaskPending = true
            connectTaskPendingSince = System.currentTimeMillis()
            connectGeneration
        }
        try {
            connectExecutor.execute {
                try {
                    connectBlocking(generation)
                } catch (e: Exception) {
                    val stillCurrent = synchronized(connectLock) { generation == connectGeneration }
                    val detail = "${e.javaClass.simpleName}: ${e.message ?: "connection setup failed"}"
                    Log.e("RLC", "[Relay] connect setup failed for ${config.url}: $detail current=$stillCurrent", e)
                    if (DiagnosticLogger.isEnabled) {
                        DiagnosticLogger.log("CONNECT_EXCEPTION", "relay=${config.url} error=$detail current=$stillCurrent")
                    }
                    if (stillCurrent) reconnect()
                } finally {
                    synchronized(connectLock) {
                        if (generation == connectGeneration) {
                            connectTaskPending = false
                            connectTaskPendingSince = 0L
                        }
                    }
                }
            }
        } catch (e: Exception) {
            val stillCurrent = synchronized(connectLock) {
                if (generation == connectGeneration) {
                    connectTaskPending = false
                    connectTaskPendingSince = 0L
                }
                generation == connectGeneration
            }
            Log.e("RLC", "[Relay] could not queue connection for ${config.url}: ${e.message} current=$stillCurrent", e)
            if (DiagnosticLogger.isEnabled) {
                DiagnosticLogger.log("CONNECT_QUEUE_FAILURE", "relay=${config.url} error=${e.javaClass.simpleName}: ${e.message} current=$stillCurrent")
            }
            if (stillCurrent) reconnect()
        }
    }

    private fun connectBlocking(generation: Long) {
        synchronized(connectLock) {
            if (generation != connectGeneration || isConnected || webSocket != null) return

            // Check if we're in a cooldown period
            val now = System.currentTimeMillis()
            if (now < cooldownUntil) {
                val remainingMs = cooldownUntil - now
                Log.d("Relay", "Skipping connect to ${config.url} — cooled down for ${remainingMs / 1000}s more")
                if (DiagnosticLogger.isEnabled) {
                    DiagnosticLogger.log("CONNECT_COOLDOWN", "relay=${config.url} remainingMs=$remainingMs")
                }
                reconnect()
                return
            }

            // Track this attempt and check for excessive reconnections
            synchronized(attemptLock) {
                connectAttempts.add(now)
                // Prune old attempts outside the window
                connectAttempts.removeAll { now - it > ATTEMPT_WINDOW_MS }
                if (connectAttempts.size >= MAX_ATTEMPTS_IN_WINDOW) {
                    cooldownUntil = now + BACKOFF_COOLDOWN_MS
                    connectAttempts.clear()
                    Log.w("Relay", "Too many connection attempts to ${config.url} " +
                        "(${MAX_ATTEMPTS_IN_WINDOW} in ${ATTEMPT_WINDOW_MS / 1000}s), " +
                        "backing off for ${BACKOFF_COOLDOWN_MS / 1000 / 60} min")
                    if (DiagnosticLogger.isEnabled) {
                        DiagnosticLogger.log("CONNECT_BACKOFF", "relay=${config.url} attempts=$MAX_ATTEMPTS_IN_WINDOW cooldownMs=$BACKOFF_COOLDOWN_MS")
                    }
                    // A capped relay must have a retry queued for the end of its cooldown.
                    reconnect()
                    _connectionErrors.tryEmit(ConsoleLogEntry(
                        relayUrl = config.url,
                        type = ConsoleLogType.CONN_FAILURE,
                        message = "Too many reconnect attempts — cooling off for ${BACKOFF_COOLDOWN_MS / 1000 / 60} min"
                    ))
                    return
                }
            }

            lastConnectAttemptAt = now
            if (DiagnosticLogger.isEnabled) {
                val attemptNumber = synchronized(attemptLock) { connectAttempts.size }
                DiagnosticLogger.log("CONNECT_ATTEMPT", "relay=${config.url} attempt=$attemptNumber")
            }

            val request = try {
                Request.Builder()
                    .url(config.url)
                    .header("User-Agent", "Wisp/1.0 (Android; Nostr)")
                    .build()
            } catch (e: IllegalArgumentException) {
                Log.w("Relay", "Invalid relay URL: ${config.url}")
                if (DiagnosticLogger.isEnabled) {
                    DiagnosticLogger.log("CONNECT_INVALID_URL", "relay=${config.url}")
                }
                return
            }
            val socketId = System.nanoTime()
            Log.d("RLC", "[Relay] connect() creating ws#$socketId for ${config.url}")
            webSocket = clientProvider().newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val isCurrent = synchronized(connectLock) {
                        if (generation != connectGeneration || this@Relay.webSocket !== webSocket) {
                            false
                        } else {
                            synchronized(sendLock) { opening.opened() }
                            reconnects.set(0)
                            isConnected = true
                            true
                        }
                    }
                    Log.d("RLC", "[Relay] ws#$socketId onOpen ${config.url} | current=$isCurrent")
                    if (!isCurrent) {
                        webSocket.cancel()
                        return
                    }
                    lastChallenge = null
                    cooldownUntil = 0L
                    synchronized(attemptLock) { connectAttempts.clear() }
                    if (DiagnosticLogger.isEnabled) {
                        DiagnosticLogger.log("CONNECTED", "relay=${config.url} http=${response.code}")
                    }
                    PerformanceStats.opened()
                    drainPendingMessages(webSocket)
                    _connectionState.tryEmit(true)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (generation != connectGeneration || this@Relay.webSocket !== webSocket) return
                    if (!RelayPayloadGuard.accepts(text.length)) {
                        Log.w("RLC", "[Relay] Dropping oversized message from ${config.url}: ${text.length} chars")
                        return
                    }
                    PerformanceStats.received(text.length)
                    onBytesReceived?.invoke(config.url, text.length)
                    val msg = RelayMessage.parse(text) ?: return
                    if (msg is RelayMessage.Auth) {
                        if (lastChallenge != msg.challenge) {
                            lastChallenge = msg.challenge
                            _authChallenges.tryEmit(msg.challenge)
                        }
                    } else {
                        if (!_messages.tryEmit(msg)) PerformanceStats.dropped()
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val isCurrent = synchronized(connectLock) {
                        if (generation != connectGeneration || this@Relay.webSocket !== webSocket) {
                            false
                        } else {
                            isConnected = false
                            this@Relay.webSocket = null
                            true
                        }
                    }
                    val detail = "${t.javaClass.simpleName}: ${t.message ?: "connection failed"}"
                    Log.e("RLC", "[Relay] ws#$socketId onFailure ${config.url}: $detail | httpCode=${response?.code} | isCurrent=$isCurrent")
                    if (DiagnosticLogger.isEnabled) {
                        DiagnosticLogger.log("CONNECT_FAILURE", "relay=${config.url} error=$detail httpCode=${response?.code} current=$isCurrent")
                    }
                    // Stale callbacks must never mutate a replacement socket or schedule retries.
                    if (isCurrent) {
                        _connectionState.tryEmit(false)
                        if (reconnectEnabled) {
                            _connectionErrors.tryEmit(ConsoleLogEntry(
                                relayUrl = config.url,
                                type = ConsoleLogType.CONN_FAILURE,
                                message = t.message ?: t.javaClass.simpleName
                            ))
                            _failures.tryEmit(RelayFailure(config.url, response?.code, t.message ?: t.javaClass.simpleName))
                        }
                        reconnect()
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    val isCurrent = synchronized(connectLock) {
                        if (generation != connectGeneration || this@Relay.webSocket !== webSocket) {
                            false
                        } else {
                            isConnected = false
                            this@Relay.webSocket = null
                            true
                        }
                    }
                    Log.d("RLC", "[Relay] ws#$socketId onClosed ${config.url} code=$code reason=$reason | isCurrent=$isCurrent")
                    if (DiagnosticLogger.isEnabled) {
                        DiagnosticLogger.log("REMOTE_CLOSED", "relay=${config.url} code=$code reason=$reason current=$isCurrent")
                    }
                    if (isCurrent) {
                        _connectionState.tryEmit(false)
                        if (reconnectEnabled) {
                            _connectionErrors.tryEmit(ConsoleLogEntry(
                                relayUrl = config.url,
                                type = ConsoleLogType.CONN_CLOSED,
                                message = "Code $code: $reason"
                            ))
                        }
                        // A remote clean close (1000) is still a dropped connection.
                        // App-initiated disconnects invalidate the generation above.
                        reconnect()
                    }
                }
            })
        }
    }

    internal fun sendTracked(id: String, message: String, register: () -> Unit): Boolean =
        synchronized(sendLock) {
            register()
            if (!isConnected) return@synchronized false
            val ok = webSocket?.send(message) == true
            if (ok) {
                onBytesSent?.invoke(config.url, message.length)
                opening.recorded(id, message)
                PerformanceStats.request()
            }
            ok
        }

    internal fun replayTracked(requests: Map<String, String>) = synchronized(sendLock) {
        val socket = webSocket ?: return@synchronized
        if (!isConnected) return@synchronized
        for ((id, frame) in requests) {
            if (requests[id] != frame) continue
            if (!opening.needsReplay(id, frame)) {
                PerformanceStats.coalesced()
            } else if (socket.send(frame)) {
                onBytesSent?.invoke(config.url, frame.length)
                PerformanceStats.request()
            }
        }
        opening.finished()
    }

    fun send(message: String, queueIfDisconnected: Boolean = true): Boolean {
        val ws = webSocket
        if (ws != null && isConnected) {
            onBytesSent?.invoke(config.url, message.length)
            // Serialize all writes — OkHttp's WebSocket writer is not thread-safe.
            // Also prevents cancel() (which acquires sendLock) from racing with send().
            synchronized(sendLock) {
                return ws.send(message)
            }
        }
        // Queue message for delivery when connected
        if (queueIfDisconnected && pendingMessages.size < maxPendingMessages) {
            pendingMessages.add(message)
        }
        return false
    }

    fun clearPendingMessages() {
        pendingMessages.clear()
    }

    suspend fun awaitConnected(timeoutMs: Long = 10_000): Boolean {
        if (isConnected) return true
        return withTimeoutOrNull(timeoutMs) {
            connectionState.first { it }
            true
        } ?: false
    }

    private fun drainPendingMessages(ws: WebSocket) {
        synchronized(sendLock) {
            var count = 0
            var msg = pendingMessages.poll()
            while (msg != null) {
                ws.send(msg)
                count++
                msg = pendingMessages.poll()
            }
            if (count > 0) {
                Log.d("RLC", "[Relay] drainPendingMessages(${config.url}): $count msgs drained")
            }
        }
    }

    fun disconnect() {
        synchronized(connectLock) {
            val ws = webSocket
            val wasConnected = isConnected
            Log.d("RLC", "[Relay] disconnect() ${config.url} | wasConnected=$wasConnected hasSocket=${ws != null}")
            connectGeneration++
            connectTaskPending = false
            connectTaskPendingSince = 0L
            isConnected = false
            webSocket = null
            pendingReconnect?.cancel(false)
            pendingReconnect = null
            pendingReconnectJob?.cancel()
            pendingReconnectJob = null
            // Acquire sendLock before cancel() to ensure no in-flight send() or
            // drainPendingMessages() is using the WebSocket when we tear it down.
            // Without this, cancel() can null OkHttp's internal writer mid-send → NPE.
            if (ws != null) {
                synchronized(sendLock) { ws.cancel() }
            }
        }
    }

    /** Immediate TCP teardown — no graceful close handshake. Use when replacing the
     *  OkHttpClient (e.g. Tor switch) to avoid duplicate connections from the server's
     *  perspective while the graceful close waits for server ACK. */
    fun forceDisconnect() {
        synchronized(connectLock) {
            val ws = webSocket
            connectGeneration++
            connectTaskPending = false
            connectTaskPendingSince = 0L
            isConnected = false
            webSocket = null
            pendingReconnect?.cancel(false)
            pendingReconnect = null
            pendingReconnectJob?.cancel()
            pendingReconnectJob = null
            if (ws != null) {
                synchronized(sendLock) { ws.cancel() }
            }
        }
    }

    /** Reset backoff state — call when user explicitly reconnects or a stale socket is recovered. */
    fun resetBackoff() {
        reconnects.set(0)
        cooldownUntil = 0L
        synchronized(attemptLock) { connectAttempts.clear() }
    }

    @Volatile private var pendingReconnect: ScheduledFuture<*>? = null
    @Volatile private var pendingReconnectJob: Job? = null

    /**
     * Recover a relay whose connection attempt has stopped making progress.
     * Active retries and deliberate cooldowns are respected; only a genuinely
     * stalled socket/relay is recycled.
     */
    fun recoverIfStalled(now: Long = System.currentTimeMillis(), staleAfterMs: Long = 30_000L): Boolean {
        var staleSocket: WebSocket? = null
        val shouldRecover = synchronized(connectLock) {
            val retryPending = pendingReconnectJob?.isActive == true ||
                pendingReconnect?.let { !it.isDone } == true
            if (!RelayRecoveryPolicy.shouldRecycleStalledRelay(
                    isConnected = isConnected,
                    connectTaskPending = connectTaskPending,
                    connectTaskPendingSinceMs = connectTaskPendingSince,
                    nowMs = now,
                    cooldownUntilMs = cooldownUntil,
                    retryPending = retryPending,
                    lastConnectAttemptAtMs = lastConnectAttemptAt,
                    staleAfterMs = staleAfterMs
                )
            ) return false
            staleSocket = webSocket
            connectGeneration++
            connectTaskPending = false
            connectTaskPendingSince = 0L
            webSocket = null
            isConnected = false
            true
        }
        if (!shouldRecover) return false
        staleSocket?.cancel()
        resetBackoff()
        if (DiagnosticLogger.isEnabled) {
            DiagnosticLogger.log("WATCHDOG_RELAY_RECOVERY", "relay=${config.url} staleAfterMs=$staleAfterMs")
        }
        connect()
        return true
    }

    private fun reconnect() {
        if (!autoReconnect || !reconnectEnabled) return
        val now = System.currentTimeMillis()
        PerformanceStats.retry()
        val delayMs = com.darkwisp.app.performance.RuntimePolicy.retryMillis(
            reconnects.getAndIncrement(), kotlin.random.Random.nextLong(751), cooldownUntil - now
        )
        if (scope != null) {
            pendingReconnectJob?.cancel()
            pendingReconnectJob = scope.launch {
                delay(delayMs)
                if (!isConnected && autoReconnect && reconnectEnabled) connect()
            }
        } else {
            // Fallback for relays created without a scope — use scheduler instead of
            // blocking a thread from the shared OkHttp dispatcher pool.
            pendingReconnect?.cancel(false)
            pendingReconnect = reconnectScheduler.schedule({
                if (!isConnected && autoReconnect && reconnectEnabled) connect()
            }, delayMs, TimeUnit.MILLISECONDS)
        }
    }

}
