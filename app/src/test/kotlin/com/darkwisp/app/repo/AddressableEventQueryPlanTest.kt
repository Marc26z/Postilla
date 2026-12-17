package com.darkwisp.app.repo

import com.darkwisp.app.nostr.Nip99
import com.darkwisp.app.nostr.NostrEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressableEventQueryPlanTest {
    private val author = "374ee93a33f3b6f10143260183d357de1184ab5d31c65dab67749ce736623347"
    private val dTag = "961fb06f-8ed9-439f-a00c-5dcc68f07a39"

    @Test
    fun `NIP99 address read uses exact coordinate first and author storefront fallback second`() {
        val stages = buildAddressableEventQueryStages(Nip99.KIND_LISTING, author, dTag)

        assertEquals(2, stages.size)
        assertEquals("exact-coordinate", stages[0].mode)
        assertEquals(listOf(Nip99.KIND_LISTING), stages[0].filter.kinds)
        assertEquals(listOf(author), stages[0].filter.authors)
        assertEquals(listOf(dTag), stages[0].filter.dTags)

        assertEquals("seller-storefront-fallback", stages[1].mode)
        assertEquals(listOf(Nip99.KIND_LISTING), stages[1].filter.kinds)
        assertEquals(listOf(author), stages[1].filter.authors)
        assertNull(stages[1].filter.dTags)
        assertEquals(NIP99_STOREFRONT_PAGE_SIZE, stages[1].filter.limit)
    }


    @Test
    fun `storefront pagination filters by author and moves to the previous timestamp page`() {
        val firstPage = buildAddressableStorefrontPageFilter(author, null)
        assertEquals(listOf(Nip99.KIND_LISTING), firstPage.kinds)
        assertEquals(listOf(author), firstPage.authors)
        assertEquals(null, firstPage.until)
        assertEquals(NIP99_STOREFRONT_PAGE_SIZE, firstPage.limit)

        val olderPage = buildAddressableStorefrontPageFilter(author, 1_799_999_999L)
        assertEquals(1_799_999_999L, olderPage.until)

        assertEquals(
            1_799_999_999L,
            nextAddressableStorefrontPageUntil(listOf(1_800_000_000L, 1_800_000_000L), 2)
        )
        assertEquals(null, nextAddressableStorefrontPageUntil(listOf(1_800_000_000L), 2))
    }

    @Test
    fun `legacy NIP15 products also use exact address and seller history fallback`() {
        val stages = buildAddressableEventQueryStages(Nip99.KIND_LEGACY_PRODUCT, author, dTag)

        assertEquals(2, stages.size)
        assertEquals(listOf(Nip99.KIND_LEGACY_PRODUCT), stages[0].filter.kinds)
        assertEquals(listOf(author), stages[0].filter.authors)
        assertEquals(listOf(dTag), stages[0].filter.dTags)
        assertEquals(listOf(Nip99.KIND_LEGACY_PRODUCT), stages[1].filter.kinds)
        assertEquals(listOf(author), stages[1].filter.authors)
        assertNull(stages[1].filter.dTags)

        val legacyPage = buildAddressableStorefrontPageFilter(author, null, Nip99.KIND_LEGACY_PRODUCT)
        assertEquals(listOf(Nip99.KIND_LEGACY_PRODUCT), legacyPage.kinds)
        assertEquals(listOf(author), legacyPage.authors)
    }

    @Test
    fun `ordinary replaceable addresses omit d tag relay filter`() {
        for (kind in listOf(0, 3, 10002, 10012, 10050, 19999)) {
            val stage = buildAddressableEventQueryStages(kind, author, "").single()
            assertEquals(listOf(kind), stage.filter.kinds)
            assertEquals(listOf(author), stage.filter.authors)
            assertNull(stage.filter.dTags)
        }
    }

    @Test
    fun `favorite relay list without d tag matches empty coordinate`() {
        val list = NostrEvent(
            id = "synthetic", pubkey = author, created_at = 1_800_000_000L,
            kind = 10012, tags = listOf(listOf("relay", "wss://example.org")),
            content = "", sig = "synthetic"
        )
        assertTrue(matchesAddressableEventCoordinate(list, 10012, author, ""))
        assertTrue(matchesAddressableEventCoordinate(
            list.copy(tags = list.tags + listOf(listOf("d", "irrelevant"))), 10012, author, ""))
        assertFalse(matchesAddressableEventCoordinate(list, 10012, author, "nonempty"))
        assertFalse(matchesAddressableEventCoordinate(list, 10012, "11".repeat(32), ""))
        assertFalse(matchesAddressableEventCoordinate(list, 10002, author, ""))
    }

    @Test
    fun `non marketplace addressables do not trigger storefront fallback`() {
        val stages = buildAddressableEventQueryStages(30023, author, dTag)

        assertEquals(1, stages.size)
        assertEquals("exact-coordinate", stages.single().mode)
        assertEquals(listOf(dTag), stages.single().filter.dTags)
    }

    @Test
    fun `broad storefront results are matched by exact author kind and d tag locally`() {
        val wanted = NostrEvent(
            id = "wanted",
            pubkey = author,
            created_at = 1_800_000_000L,
            kind = Nip99.KIND_LISTING,
            tags = listOf(listOf("d", dTag)),
            content = "matching listing",
            sig = "signature"
        )
        val otherDTag = wanted.copy(
            id = "other",
            tags = listOf(listOf("d", "another-product"))
        )
        val otherAuthor = wanted.copy(
            id = "other-author",
            pubkey = "11".repeat(32)
        )
        val wrongKind = wanted.copy(
            id = "wrong-kind",
            kind = 30023
        )
        val duplicateDTag = wanted.copy(
            id = "duplicate-d",
            tags = listOf(listOf("d", dTag), listOf("d", "different-final-coordinate"))
        )

        assertTrue(matchesAddressableEventCoordinate(wanted, Nip99.KIND_LISTING, author, dTag))
        assertFalse(matchesAddressableEventCoordinate(otherDTag, Nip99.KIND_LISTING, author, dTag))
        assertFalse(matchesAddressableEventCoordinate(otherAuthor, Nip99.KIND_LISTING, author, dTag))
        assertFalse(matchesAddressableEventCoordinate(wrongKind, Nip99.KIND_LISTING, author, dTag))
        // NIP-99 readers that use the first d-tag must resolve this coordinate
        // consistently with Shopstr and the other interoperable readers.
        assertTrue(matchesAddressableEventCoordinate(duplicateDTag, Nip99.KIND_LISTING, author, dTag))
        assertFalse(matchesAddressableEventCoordinate(
            duplicateDTag,
            Nip99.KIND_LISTING,
            author,
            "different-final-coordinate"
        ))
    }
}
