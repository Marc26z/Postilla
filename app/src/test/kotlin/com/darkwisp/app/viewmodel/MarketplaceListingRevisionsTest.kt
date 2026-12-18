package com.darkwisp.app.viewmodel

import com.darkwisp.app.nostr.Nip99
import com.darkwisp.app.nostr.NostrEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketplaceListingRevisionsTest {
    private val owner = "11".repeat(32)
    private val visitor = "22".repeat(32)

    private fun listing(id: String, timestamp: Long, hidden: Boolean = false, d: String = "painting", author: String = owner, kind: Int = Nip99.KIND_LISTING) = NostrEvent(
        id = id, pubkey = author, created_at = timestamp, kind = kind,
        tags = listOf(listOf("d", d), listOf("visibility", if (hidden) "hidden" else "on-sale")),
        content = "", sig = ""
    )

    private fun reconcile(vararg events: NostrEvent): Map<String, NostrEvent> =
        linkedMapOf<String, NostrEvent>().also { cache ->
            events.forEach { mergeMarketplaceRevision(cache, it, 5000) }
        }

    private fun visible(cache: Map<String, NostrEvent>, viewer: String? = visitor) =
        visibleMarketplaceRevisions(cache.values, viewer) { true }

    @Test
    fun `newer hidden revision suppresses stale public copies regardless of arrival order`() {
        val old = listing("a", 100)
        val hidden = listing("b", 101, hidden = true)
        for (cache in listOf(reconcile(old, hidden), reconcile(hidden, old))) {
            assertEquals(listOf(hidden), cache.values.toList())
            assertEquals(listOf(hidden), visible(cache, owner))
            assertTrue(visible(cache).isEmpty())
            assertTrue(visible(cache, null).isEmpty())
        }
    }

    @Test
    fun `old relay copy cannot resurrect a persisted hidden listing after switching account`() {
        val hidden = listing("b", 101, hidden = true)
        val cache = reconcile(hidden).toMutableMap()
        assertEquals(listOf(hidden), visible(cache, owner))
        assertFalse(mergeMarketplaceRevision(cache, listing("a", 100), 5000))
        assertTrue(visible(cache, visitor).isEmpty())
        assertEquals(listOf(hidden), visible(cache, owner))
    }

    @Test
    fun `only newer public revision can restore the card`() {
        val hidden = listing("b", 101, hidden = true)
        val restored = listing("c", 102)
        val cache = reconcile(restored, hidden, listing("a", 100))
        assertEquals(listOf(restored), visible(cache, owner))
        assertEquals(listOf(restored), visible(cache, visitor))
    }

    @Test
    fun `equal timestamp uses lowest event ID and not relay arrival order`() {
        val hidden = listing("a", 100, hidden = true)
        val publicRevision = listing("b", 100)
        assertTrue(visible(reconcile(publicRevision, hidden)).isEmpty())
        assertTrue(visible(reconcile(hidden, publicRevision)).isEmpty())
    }

    @Test
    fun `same d tag on different authors or kinds remains independent`() {
        val hidden = listing("a", 101, hidden = true)
        val otherAuthor = listing("b", 100, author = visitor)
        val legacy = listing("c", 100, kind = Nip99.KIND_LEGACY_PRODUCT)
        val cache = reconcile(hidden, otherAuthor, legacy)
        assertEquals(3, cache.size)
        assertEquals(setOf(otherAuthor, legacy), visible(cache).toSet())
    }

    @Test
    fun `moderation filters current revision without falling back to older event`() {
        val old = listing("a", 100)
        val current = listing("b", 101)
        val cache = reconcile(old, current)
        assertTrue(visibleMarketplaceRevisions(cache.values, visitor) { it.id != current.id }.isEmpty())
    }

    @Test
    fun `hide hidden option is owner only and leaves the signed revision unchanged`() {
        val hidden = listing("b", 101, hidden = true)
        val public = listing("c", 102, d = "other")
        assertTrue(Nip99.canFilterHidden(owner, owner))
        assertFalse(Nip99.canFilterHidden(visitor, owner))
        assertFalse(Nip99.canFilterHidden(null, owner))
        assertFalse(Nip99.canFilterHidden(owner, null))
        assertTrue(Nip99.matchesHiddenFilter(hidden, owner, owner, false))
        assertFalse(Nip99.matchesHiddenFilter(hidden, owner, owner, true))
        assertFalse(Nip99.matchesHiddenFilter(hidden, visitor, owner, false))
        assertFalse(Nip99.matchesHiddenFilter(hidden, visitor, owner, true))
        assertTrue(Nip99.matchesHiddenFilter(public, owner, owner, true))
        assertTrue(Nip99.matchesHiddenFilter(hidden, owner, null, true))
        assertEquals("hidden", Nip99.visibility(hidden))
    }

    @Test
    fun `legacy hidden status also obeys visitor and owner filters`() {
        val hidden = listing("b", 101).copy(tags = listOf(listOf("d", "painting"), listOf("status", "hidden")))
        assertTrue(Nip99.isHidden(hidden))
        assertTrue(Nip99.matchesHiddenFilter(hidden, owner, owner, false))
        assertFalse(Nip99.matchesHiddenFilter(hidden, owner, owner, true))
        assertFalse(Nip99.matchesHiddenFilter(hidden, visitor, owner, false))
    }

    @Test
    fun `seller outbox and common writers keep their temporary connection slots`() {
        val priority = listOf("seller", "shared", "shared", "indexer1", "indexer2", "configured")
        val actual = marketplaceStorefrontRelayTargets(priority, listOf("configured", "personal"), 2)
        assertEquals(setOf("seller", "shared", "configured", "personal"), actual.toSet())
        assertFalse("indexer1" in actual)
        assertEquals(actual.size, actual.distinct().size)
    }

    @Test
    fun `legacy migration death of an address is authoritative only from its author`() {
        val legacy = "${Nip99.KIND_LEGACY_PRODUCT}:$owner:painting"
        val other = "${Nip99.KIND_LEGACY_PRODUCT}:$visitor:painting"
        val unrelated = "30023:$owner:article"
        val deletion = listing("d", 103).copy(kind = 5, tags = listOf(
            listOf("a", legacy), listOf("a", other), listOf("a", unrelated), listOf("a", "${Nip99.KIND_LISTING}:$owner:")
        ))
        assertEquals(setOf(legacy), Nip99.marketplaceDeletedAddresses(deletion))
        val tombstones = mutableMapOf<String, Long>()
        assertTrue(mergeMarketplaceDeletion(tombstones, deletion))
        assertFalse(mergeMarketplaceDeletion(tombstones, deletion))
        assertTrue(isMarketplaceRevisionDeleted(tombstones, listing("a", 100, kind = Nip99.KIND_LEGACY_PRODUCT)))
        assertFalse(isMarketplaceRevisionDeleted(tombstones, listing("b", 104, kind = Nip99.KIND_LEGACY_PRODUCT)))
        assertFalse(isMarketplaceRevisionDeleted(tombstones, listing("c", 100)))
        assertTrue(Nip99.marketplaceDeletedAddresses(deletion.copy(kind = Nip99.KIND_LISTING)).isEmpty())
    }
}
