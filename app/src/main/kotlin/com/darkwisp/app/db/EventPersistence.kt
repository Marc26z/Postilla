package com.darkwisp.app.db

import android.util.Log
import com.darkwisp.app.performance.CacheBudget
import com.darkwisp.app.performance.PerformanceStats
import com.darkwisp.app.performance.RuntimePolicy
import com.darkwisp.app.nostr.Nip01EventOrder
import com.darkwisp.app.nostr.Nip22
import com.darkwisp.app.nostr.Nip71
import com.darkwisp.app.nostr.Nip99
import com.darkwisp.app.nostr.NostrEvent
import io.objectbox.Box
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

class EventPersistence(
    var currentUserPubkey: String?
) : AutoCloseable {
    private val box: Box<EventEntity> = WispObjectBox.store.boxFor(EventEntity::class.java)
    private val json = Json { ignoreUnknownKeys = true }
    private data class Entry(val event: NostrEvent, val charge: Long)
    private val budget = CacheBudget((Runtime.getRuntime().maxMemory() / 32).coerceIn(2L shl 20, 12L shl 20))
    private val writer = BatchWriter<Entry>(
        onFailure = { Log.w("EventPersistence", "Batch write failed", it) }
    ) { batch ->
        try {
            writeBatch(batch.map { it.event }.distinctBy { it.id })
        } finally {
            budget.release(batch.sumOf { it.charge })
        }
    }

    private fun writeBatch(unique: List<NostrEvent>) {
        // Checking and inserting must share the write transaction, including across writer instances.
        WispObjectBox.store.runInTx {
            val existing = box.query(
                EventEntity_.eventId.oneOf(unique.map { it.id }.toTypedArray(), StringOrder.CASE_SENSITIVE)
            ).build().use { query ->
                query.property(EventEntity_.eventId).findStrings().toHashSet()
            }
            val novel = unique.filterNot { it.id in existing }.map { it.toEntity() }
            if (novel.isNotEmpty()) box.put(novel)
        }
    }

    fun shouldPersist(event: NostrEvent): Boolean {
        if (!RuntimePolicy.cacheable(event, System.currentTimeMillis() / 1000)) return false
        // Private envelopes and ephemeral events never enter this public store.
        if (event.pubkey == currentUserPubkey) return true
        // Persist notes (kind 1), profiles (kind 0), reactions (kind 7), zap receipts (kind 9735)
        return event.kind in PERSISTED_KINDS || Nip99.marketplaceDeletedAddresses(event).isNotEmpty()
    }

    fun persistEvent(event: NostrEvent) {
        if (!shouldPersist(event)) return
        // Limit only reproducible feed traffic. Never throttle receipts, account
        // state, Marketplace, deletions, or the separate conversation writer.
        val charge = if (event.pubkey != currentUserPubkey && event.kind in DISPLAY_KINDS) {
            2048L + 2L * event.content.length + event.tags.sumOf { tag ->
                96L + tag.sumOf { 64L + it.length * 2L }
            }
        } else 0L
        if (charge > 0 && !budget.reserve(charge)) {
            PerformanceStats.skipped()
            return
        }
        if (!writer.tryEnqueue(Entry(event, charge))) budget.release(charge)
    }

    suspend fun flush() = writer.flush()

    /** Stops accepting events and drains the queue asynchronously; does not close the shared DB. */
    override fun close() = writer.close()

    suspend fun shutdown() = writer.shutdown()

    /**
     * Newest events for feed seeding on startup / account switch. When [authors] is
     * provided, posts are restricted to those authors. Profiles have a separate bounded
     * budget and are restricted to seed authors, so metadata cannot crowd out display events.
     * Fetch only the profiles needed by this slice, retaining the newest valid revision.
     */
    fun seedCache(limit: Int = 2000, authors: Set<String>? = null, offset: Long = 0): List<NostrEvent> {
        if (limit <= 0 || authors?.isEmpty() == true) return emptyList()
        return try {
            val displayKinds = EventEntity_.kind.oneOf(DISPLAY_KINDS)
            val cond = if (authors == null) displayKinds else displayKinds.and(
                EventEntity_.pubkey.oneOf(authors.toTypedArray(), StringOrder.CASE_SENSITIVE)
            )
            val entities = box.query(cond)
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(offset.coerceAtLeast(0L), limit.toLong()) }
            val valid = entities.mapNotNull { it.toNostrEvent() }
            val profileAuthors = valid.mapTo(linkedSetOf()) { it.pubkey }
            val profiles = if (profileAuthors.isEmpty()) emptyList() else box.query(
                EventEntity_.kind.equal(0).and(
                    EventEntity_.pubkey.oneOf(profileAuthors.toTypedArray(), StringOrder.CASE_SENSITIVE)
                )
            ).order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build().use { it.find(0, minOf(2000L, limit * 2L)) }
            val newest = HashMap<String, NostrEvent>()
            for (entity in profiles) {
                val previous = newest[entity.pubkey]
                if (previous != null && entity.createdAt < previous.created_at) continue
                val profile = entity.toNostrEvent() ?: continue
                if (previous == null || Nip01EventOrder.isNewer(profile, previous)) newest[profile.pubkey] = profile
            }
            valid + newest.values
        } catch (e: Exception) {
            Log.w("EventPersistence", "seedCache failed: ${e.message}")
            emptyList()
        }
    }

    fun searchProfiles(query: String, limit: Int = 500): List<NostrEvent> {
        if (query.isBlank()) return emptyList()
        return try {
            val entities = box.query(
                EventEntity_.kind.equal(0)
                    .and(EventEntity_.content.contains(query, StringOrder.CASE_INSENSITIVE))
            )
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(0, limit.toLong()) }
            entities.mapNotNull { it.toNostrEvent() }
        } catch (e: Exception) {
            Log.w("EventPersistence", "searchProfiles failed: ${e.message}")
            emptyList()
        }
    }

    fun searchNotes(query: String, limit: Int = 50): List<NostrEvent> {
        if (query.isBlank()) return emptyList()
        return try {
            val entities = box.query(
                EventEntity_.kind.equal(1)
                    .and(EventEntity_.content.contains(query, StringOrder.CASE_INSENSITIVE))
            )
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(0, limit.toLong()) }
            entities.mapNotNull { it.toNostrEvent() }
        } catch (e: Exception) {
            Log.w("EventPersistence", "searchNotes failed: ${e.message}")
            emptyList()
        }
    }

    fun hasEvent(eventId: String): Boolean {
        return try {
            box.query(EventEntity_.eventId.equal(eventId))
                .build()
                .use { it.count() > 0 }
        } catch (e: Exception) {
            false
        }
    }

    fun getEvent(eventId: String): NostrEvent? {
        return try {
            box.query(EventEntity_.eventId.equal(eventId))
                .build()
                .use { it.findFirst() }
                ?.toNostrEvent()
        } catch (e: Exception) {
            null
        }
    }

    fun getEventsByAuthorAndKind(pubkey: String, kind: Int, limit: Int = 100): List<NostrEvent> {
        return try {
            val entities = box.query(
                EventEntity_.pubkey.equal(pubkey)
                    .and(EventEntity_.kind.equal(kind))
            )
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(0, limit.toLong()) }
            entities.mapNotNull { it.toNostrEvent() }
        } catch (e: Exception) {
            Log.w("EventPersistence", "getEventsByAuthorAndKind failed: ${e.message}")
            emptyList()
        }
    }

    /** Query a bounded, newest-first slice for a single event kind. */
    fun getRecentEventsByKind(kind: Int, limit: Int = 500): List<NostrEvent> {
        if (limit <= 0) return emptyList()
        return try {
            val entities = box.query(EventEntity_.kind.equal(kind))
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(0, limit.toLong()) }
            entities.mapNotNull { it.toNostrEvent() }
        } catch (e: Exception) {
            Log.w("EventPersistence", "getRecentEventsByKind($kind) failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * Read a bounded history slice for one author across several event kinds.
     * Used to paint profile timelines from local storage before relay responses arrive.
     */
    fun getEventsByAuthorAndKinds(pubkey: String, kinds: Set<Int>, limit: Int = 200): List<NostrEvent> {
        if (pubkey.isBlank() || kinds.isEmpty() || limit <= 0) return emptyList()
        return try {
            val entities = box.query(
                EventEntity_.pubkey.equal(pubkey)
                    .and(EventEntity_.kind.oneOf(kinds.toIntArray()))
            )
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(0, limit.toLong()) }
            entities.mapNotNull { it.toNostrEvent() }
        } catch (e: Exception) {
            Log.w("EventPersistence", "getEventsByAuthorAndKinds failed: ${e.message}")
            emptyList()
        }
    }

    /** Query recent notification-relevant events (kinds 1, 6, 7, 1111, 9735) for seeding NotificationRepository. */
    fun getRecentNotificationEvents(limit: Int = 500): List<NostrEvent> {
        return try {
            val entities = box.query(
                EventEntity_.kind.oneOf(intArrayOf(1, 6, 7, Nip22.KIND_COMMENT, 9735))
            )
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(0, limit.toLong()) }
            entities.mapNotNull { it.toNostrEvent() }
        } catch (e: Exception) {
            Log.w("EventPersistence", "getRecentNotificationEvents failed: ${e.message}")
            emptyList()
        }
    }

    /** Query all zap receipt events (kind 9735) from ObjectBox. */
    fun getZapReceipts(limit: Int = 500): List<NostrEvent> {
        return try {
            val entities = box.query(EventEntity_.kind.equal(9735))
                .order(EventEntity_.createdAt, io.objectbox.query.QueryBuilder.DESCENDING)
                .build()
                .use { it.find(0, limit.toLong()) }
            entities.mapNotNull { it.toNostrEvent() }
        } catch (e: Exception) {
            Log.w("EventPersistence", "getZapReceipts failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * Prune old events to keep the database size bounded.
     * Never prunes the current user's own events.
     */
    fun prune(maxEvents: Long = 50_000, maxAgeDays: Int = 90) {
        try {
            val count = box.count()
            if (count <= maxEvents) return

            val cutoff = System.currentTimeMillis() / 1000 - maxAgeDays * 86400L
            // This table also holds receipts, lists and marketplace state. Only
            // expire public feed entries for which a relay refresh is meaningful.
            val disposable = EventEntity_.kind.oneOf(DISPLAY_KINDS).and(EventEntity_.createdAt.less(cutoff))
            val query = if (currentUserPubkey != null) {
                box.query(
                    disposable.and(EventEntity_.pubkey.notEqual(currentUserPubkey))
                ).build()
            } else {
                box.query(disposable).build()
            }
            val removed = query.use { it.remove() }
            Log.d("EventPersistence", "Pruned $removed old events (total was $count)")
        } catch (e: Exception) {
            Log.w("EventPersistence", "prune failed: ${e.message}")
        }
    }

    private fun NostrEvent.toEntity(): EventEntity {
        val tagsJson = json.encodeToString(tags)
        return EventEntity(
            eventId = id,
            pubkey = pubkey,
            createdAt = created_at,
            kind = kind,
            content = content,
            tags = tagsJson,
            sig = sig
        )
    }

    private fun EventEntity.toNostrEvent(): NostrEvent? {
        return try {
            if (tags.length > 2_097_152 || content.length > 1_048_576) return null
            val parsedTags: List<List<String>> = json.decodeFromString(tags)
            NostrEvent(
                id = eventId,
                pubkey = pubkey,
                created_at = createdAt,
                kind = kind,
                content = content,
                tags = parsedTags,
                sig = sig
            ).takeIf { RuntimePolicy.verified(it, System.currentTimeMillis() / 1000) }
        } catch (e: Exception) {
            Log.w("EventPersistence", "Rejected malformed cached event")
            null
        }
    }

    companion object {
        private val DISPLAY_KINDS = intArrayOf(1, 20, 21, 22, Nip71.KIND_VIDEO_ADDRESSABLE_HORIZONTAL, Nip71.KIND_VIDEO_ADDRESSABLE_VERTICAL, 1068, 6969, Nip22.KIND_COMMENT, 30023)
        // 1111 = NIP-22 comments — persisted so thread replies and notifications survive restarts
        private val PERSISTED_KINDS = setOf(0, 1, 6, 7, 9735, 20, 21, 22, Nip71.KIND_VIDEO_ADDRESSABLE_HORIZONTAL, Nip71.KIND_VIDEO_ADDRESSABLE_VERTICAL, 1068, 6969, Nip22.KIND_COMMENT, 30023, Nip99.KIND_LISTING, Nip99.KIND_LEGACY_PRODUCT)
    }
}
