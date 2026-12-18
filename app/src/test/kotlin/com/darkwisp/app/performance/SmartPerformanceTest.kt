package com.darkwisp.app.performance

import com.darkwisp.app.db.BatchWriter
import com.darkwisp.app.nostr.Keys
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.nostr.Nip01EventOrder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.*
import org.junit.Test

class SmartPerformanceTest {
    private val now = 1_800_000_000L
    private fun fixture(kind: Int = 1, tags: List<List<String>> = emptyList()): NostrEvent {
        val testKey = ByteArray(32) { 1 }
        return NostrEvent.create(testKey, Keys.xOnlyPubkey(testKey), kind, "local", tags, now)
    }

    @Test fun signedDiskRoundTripAndTampering() {
        val event = fixture()
        val stored = NostrEvent.parseVerifiedOrNull(event.toJson())!!
        assertTrue(RuntimePolicy.verified(stored, now))
        assertFalse(RuntimePolicy.verified(stored.copy(content = "changed"), now))
        assertFalse(RuntimePolicy.verified(stored.copy(sig = "00".repeat(64)), now))
        assertFalse(RuntimePolicy.verified(stored.copy(id = "00".repeat(32)), now))
    }

    @Test fun expiredAndMalformedExpirationStayOut() {
        val event = fixture(tags = listOf(listOf("expiration", (now + 1).toString())))
        assertTrue(RuntimePolicy.verified(event, now))
        assertFalse(RuntimePolicy.verified(event, now + 1))
        assertFalse(RuntimePolicy.current(event.copy(tags = listOf(listOf("expiration", "?"))), now))
    }

    @Test fun ephemeralAndPrivateKindsAreNeverPublicCacheEntries() {
        val event = fixture()
        for (kind in listOf(4, 13, 14, 15, 1059, 1060, 20000, 23194, 23195, 29999))
            assertFalse(RuntimePolicy.cacheable(event.copy(kind = kind), now))
        for (kind in listOf(0, 1, 7, 9735, 10050, 30023, 30402))
            assertTrue(RuntimePolicy.cacheable(event.copy(kind = kind), now))
    }

    @Test fun malformedOversizedAndFutureDated() {
        val event = fixture()
        assertFalse(RuntimePolicy.cacheable(event.copy(content = "x".repeat(1_048_577)), now))
        assertFalse(RuntimePolicy.cacheable(event.copy(tags = List(8193) { emptyList() }), now))
        assertFalse(RuntimePolicy.cacheable(event.copy(sig = ""), now))
        assertFalse(RuntimePolicy.cacheable(event.copy(created_at = now + 31), now))
    }

    @Test fun tieBreakingIsIndependentOfArrivalAndProfileDTags() {
        val a = fixture(0, listOf(listOf("d", "a")))
        val b = fixture(0, listOf(listOf("d", "b")))
        assertEquals(minOf(a.id, b.id), Nip01EventOrder.newest(listOf(a, b))?.id)
        assertEquals(minOf(a.id, b.id), Nip01EventOrder.newest(listOf(b, a))?.id)
    }

    @Test fun simultaneousCacheAdmissionIsBounded() {
        val budget = CacheBudget(32)
        val pool = Executors.newFixedThreadPool(4)
        val accepted = AtomicInteger()
        try {
            repeat(1000) { pool.submit { if (budget.reserve(2)) accepted.incrementAndGet() } }
        } finally {
            pool.shutdown()
        }
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(16, accepted.get())
        assertFalse(budget.reserve(Long.MAX_VALUE))
        budget.release(32)
        assertTrue(budget.reserve(32))
    }

    @Test fun writeBarrierAndClosedWriterDoNotLoseAdmissionAccounting() = runBlocking {
        val failures = AtomicInteger()
        val persisted = mutableListOf<Int>()
        val writer = BatchWriter<Int>(1, 2, { failures.incrementAndGet() }) { persisted.addAll(it) }
        repeat(5) { assertTrue(writer.tryEnqueue(it)) }
        writer.shutdown()
        assertEquals((0..4).toList(), persisted)
        assertFalse(writer.tryEnqueue(7))
        assertEquals(1, failures.get())
    }

    @Test fun sameConnectionOpeningCoalescesOnlyMatchingFrames() {
        val opening = OpeningRequests()
        opening.opened()
        opening.recorded("feed", "A")
        assertFalse(opening.needsReplay("feed", "A"))
        assertTrue(opening.needsReplay("feed", "B"))
        assertTrue(opening.needsReplay("dm", "A"))
        opening.finished()
        assertFalse(opening.needsReplay("feed", "A"))
        opening.opened()
        assertTrue(opening.needsReplay("feed", "A"))
    }

    @Test fun backoffHonoursCooldownAndCapsJitter() {
        assertEquals(3000L, RuntimePolicy.retryMillis(0, -1, 0))
        assertEquals(6400L, RuntimePolicy.retryMillis(1, 400, 0))
        assertEquals(30750L, RuntimePolicy.retryMillis(Int.MAX_VALUE, 5000, 0))
        assertEquals(90000L, RuntimePolicy.retryMillis(2, 200, 90000))
    }

    @Test fun readingPositionDoesNotCrossAccountOrFilter() {
        val key = positionKey("alice", listOf("ab", "c"))
        assertNotEquals(key, positionKey("bob", listOf("ab", "c")))
        assertNotEquals(key, positionKey("alice", listOf("a", "bc")))
        assertNotEquals(positionKey("a", listOf(null)), positionKey("a", listOf("")))
        assertEquals(key, positionKey("alice", listOf("ab", "c")))
    }

    private val url = "https://media.invalid/" + "a".repeat(64) + ".mp4"
    private fun request(uri: String = url) = Request.Builder().url(uri).build()
    private fun clip() = Response.Builder().request(request()).code(200).message("OK")
        .protocol(Protocol.HTTP_1_1).header("Cache-Control", "public, max-age=60")
        .header("Content-Length", "128").header("Content-Type", "video/mp4")

    @Test fun privateAndRangeRequestsBypassVideoCache() {
        assertTrue(PublicVideo.eligible(request()))
        for (header in listOf("Authorization", "Cookie", "Range", "X-Token"))
            assertFalse(PublicVideo.eligible(request().newBuilder().header(header, "fixture").build()))
        for (uri in listOf("$url?access=test", url.replace("https:", "http:"), "https://media.invalid/a.mp4"))
            assertFalse(PublicVideo.eligible(request(uri)))
    }

    @Test fun onlyPublicBoundedCompleteResponsesMayBeStored() {
        assertTrue(PublicVideo.storable(clip().build(), request().url))
        for (policy in listOf("private", "no-store", "max-age=20", "public, no-cache"))
            assertFalse(PublicVideo.storable(clip().header("Cache-Control", policy).build(), request().url))
        for (code in listOf(206, 301, 404))
            assertFalse(PublicVideo.storable(clip().code(code).build(), request().url))
        assertFalse(PublicVideo.storable(clip().header("Content-Length", "99999999").build(), request().url))
        assertFalse(PublicVideo.storable(clip().header("Set-Cookie", "test").build(), request().url))
        assertFalse(PublicVideo.storable(clip().build(), request("$url?x").url))
    }
}
