package com.darkwisp.app.performance

import com.darkwisp.app.nostr.NostrEvent

/** One per socket, accessed only under Relay.sendLock. Explicit requests (including
 * retries after AUTH) are never suppressed. Only the opening replay is coalesced. */
internal class OpeningRequests {
    private var sent: MutableMap<String, String>? = null
    fun opened() { sent = HashMap() }
    fun recorded(id: String, request: String) { sent?.set(id, request) }
    fun needsReplay(id: String, request: String): Boolean = sent?.let { it[id] != request } ?: false
    fun finished() { sent = null }
}

internal fun positionKey(account: String, filters: List<String?>): String {
    val framed = (listOf(account) + filters).joinToString("") { if (it == null) "-" else "${it.length}:$it" }
    return java.math.BigInteger(1, java.security.MessageDigest.getInstance("SHA-256")
        .digest(framed.toByteArray())).toString(16)
}

internal object RuntimePolicy {
    fun retryMillis(attempt: Int, jitter: Long, cooldown: Long): Long =
        maxOf(cooldown, minOf(30_000L, 3_000L shl attempt.coerceIn(0, 4)) + jitter.coerceIn(0, 750))

    fun current(event: NostrEvent, now: Long): Boolean =
        event.tags.none {
            it.firstOrNull() == "expiration" && (it.getOrNull(1)?.toLongOrNull() ?: 0) <= now
        }

    fun cacheable(event: NostrEvent, now: Long): Boolean {
        if (event.kind in 20000..29999 || event.kind !in 0..65535) return false
        when (event.kind) {
            4, 13, 14, 15, 1059, 1060 -> return false
        }
        return event.created_at in 0L..(now + 30) && event.id.length == 64 && event.pubkey.length == 64 && event.sig.length == 128 &&
            event.tags.size <= 8192 && event.content.length <= 1_048_576 && current(event, now)
    }

    fun verified(event: NostrEvent, now: Long): Boolean =
        cacheable(event, now) && event.verifySignature()
}

/** Backpressure for recoverable public cache entries only. Personal writes bypass it. */
internal class CacheBudget(private val maxUnits: Long) {
    private var used = 0L
    @Synchronized fun reserve(units: Long): Boolean {
        if (units <= 0 || units > maxUnits - used) return false
        used += units
        return true
    }
    @Synchronized fun release(units: Long) { used -= units }
}
