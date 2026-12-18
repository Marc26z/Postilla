package com.darkwisp.app.viewmodel

import com.darkwisp.app.nostr.Nip01EventOrder
import com.darkwisp.app.nostr.Nip99
import com.darkwisp.app.nostr.NostrEvent

/**
 * Reconcile signed NIP-99 revisions by their exact kind:author:d coordinate.
 * Hidden is a revision, not an ingestion filter. Arrival order and viewer identity
 * cannot change which revision wins. Callers apply moderation and visibility afterwards.
 * The caller owns synchronization for the mutable cache.
 */
internal fun mergeMarketplaceRevision(
    cache: MutableMap<String, NostrEvent>,
    candidate: NostrEvent,
    limit: Int
): Boolean {
    if (!Nip99.isMarketplaceKind(candidate.kind) || Nip99.dTag(candidate).isBlank()) return false
    val coordinate = Nip99.addressTag(candidate)
    val previous = cache[coordinate]
    if (previous != null && !Nip01EventOrder.isNewer(candidate, previous)) return false
    cache[coordinate] = candidate
    while (cache.size > limit) {
        val oldest = cache.entries.minWithOrNull(compareBy<Map.Entry<String, NostrEvent>> { it.value.created_at }
            .thenByDescending { it.value.id }) ?: break
        cache.remove(oldest.key)
    }
    return true
}

/** Only current revisions are passed here; never fall back to an older public copy. */
internal fun visibleMarketplaceRevisions(
    currentRevisions: Iterable<NostrEvent>,
    viewerPubkey: String?,
    isEventVisibleToUser: (NostrEvent) -> Boolean
): List<NostrEvent> = currentRevisions.filter {
    Nip99.isVisibleToViewer(it, viewerPubkey) && isEventVisibleToUser(it)
}

/** Bound the number of temporary sockets in one storefront request. Configured
 * relays do not consume ephemeral slots; seller outbox and shared writers precede
 * secondary indexers so the final REQ cannot evict the earlier prioritized REQs. */
internal fun marketplaceStorefrontRelayTargets(
    prioritized: List<String>,
    configured: List<String>,
    ephemeralCapacity: Int
): List<String> {
    val persistent = configured.toSet()
    val temporary = prioritized.distinct().filterNot { it in persistent }.take(ephemeralCapacity)
    return (prioritized.filter { it in persistent } + temporary + configured).distinct()
}

/** NIP-09 only removes revisions at or before the timestamp of an authorized deletion. */
internal fun mergeMarketplaceDeletion(cache: MutableMap<String, Long>, deletion: NostrEvent): Boolean {
    var changed = false
    for (coordinate in Nip99.marketplaceDeletedAddresses(deletion)) {
        val previous = cache[coordinate]
        if (previous == null || deletion.created_at > previous) {
            cache[coordinate] = deletion.created_at
            changed = true
        }
    }
    return changed
}

internal fun isMarketplaceRevisionDeleted(cache: Map<String, Long>, revision: NostrEvent): Boolean =
    cache[Nip99.addressTag(revision)]?.let { revision.created_at <= it } == true
