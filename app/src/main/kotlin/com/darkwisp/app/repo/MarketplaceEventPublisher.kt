package com.darkwisp.app.repo

import com.darkwisp.app.nostr.ClientMessage
import com.darkwisp.app.nostr.MarketplaceRelays
import com.darkwisp.app.nostr.Nip99
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.relay.RelayPool
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal data class MarketplacePublishCoverage(val sharedConfirmed: Boolean)

/** Preserve the existing publishing contract for other Marketplace operations. */
internal suspend fun publishMarketplaceEvent(
    relayPool: RelayPool,
    event: NostrEvent,
    failureMessage: String = "Marketplace update was not confirmed by any relay"
) {
    publishMarketplaceEventWithCoverage(relayPool, event, failureMessage)
}

/**
 * Publish the exact same signed revision to personal and shared Marketplace writers.
 * A personal ACK is sufficient to retain the signed update locally, but does not
 * establish that another account can discover it. Try the shared group again if
 * needed, then report partial coverage rather than lose an already accepted update.
 */
internal suspend fun publishMarketplaceEventWithCoverage(
    relayPool: RelayPool,
    event: NostrEvent,
    failureMessage: String = "Marketplace update was not confirmed by any relay"
): MarketplacePublishCoverage = coroutineScope {
    val message = ClientMessage.event(event)
    val listing = Nip99.isMarketplaceKind(event.kind)
    val sharedTargets = MarketplaceRelays.WRITE.toSet()
    val sharedAccepted = CompletableDeferred<Unit>()
    val collector = launch(start = CoroutineStart.UNDISPATCHED) {
        relayPool.publishResults.filter {
            it.eventId == event.id && it.accepted && it.relayUrl in sharedTargets
        }.collect { sharedAccepted.complete(Unit) }
    }

    suspend fun prepareRelays(forceReconnect: Boolean) = coroutineScope {
        val personal = async {
            if (forceReconnect) relayPool.cycleWriteRelays(timeoutMs = 2_000)
            else relayPool.ensureWriteRelaysConnected(timeoutMs = 2_000)
        }
        val marketplace = async {
            relayPool.ensureMarketplaceWriteRelaysConnected(
                MarketplaceRelays.WRITE, timeoutMs = 2_000, forceReconnect = forceReconnect
            )
        }
        personal.await()
        marketplace.await()
    }

    suspend fun sendRevision() = relayPool.publishWithConfirmation(event.id, timeoutMs = 4_000) {
        relayPool.sendToWriteRelays(message) +
            relayPool.sendToMarketplaceWriteRelays(message, MarketplaceRelays.WRITE)
    }

    suspend fun awaitShared() {
        if (listing && !sharedAccepted.isCompleted) {
            withTimeoutOrNull(4_000L) { sharedAccepted.await() }
        }
    }

    try {
        prepareRelays(forceReconnect = false)
        val first = sendRevision()
        if (first.confirmed) awaitShared()
        var anyConfirmed = first.confirmed || sharedAccepted.isCompleted
        if (!anyConfirmed || (listing && !sharedAccepted.isCompleted)) {
            prepareRelays(forceReconnect = true)
            val retry = sendRevision()
            anyConfirmed = anyConfirmed || retry.confirmed || sharedAccepted.isCompleted
            if (anyConfirmed) awaitShared()
        }
        if (!anyConfirmed && !sharedAccepted.isCompleted) throw IllegalStateException(failureMessage)
        MarketplacePublishCoverage(sharedConfirmed = sharedAccepted.isCompleted)
    } finally {
        collector.cancel()
    }
}
