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
}
