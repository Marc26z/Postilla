package com.darkwisp.app.repo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Breez moved its lightning addresses from `@breez.tips` to `@breez.cash`, and
 * the SDK keeps serving the address it cached at registration time. What the
 * wallet shows, QR-codes and publishes as `lud16` is the output of this
 * rewrite, so pin what it touches and - just as important - what it leaves
 * alone.
 */
class BreezLightningAddressTest {

    @Test
    fun `a legacy address moves to the current domain`() {
        assertEquals("marc@breez.cash", BreezLightningAddress.normalize("marc@breez.tips"))
    }

    @Test
    fun `the username keeps its case and the domain does not matter`() {
        assertEquals("Marc@breez.cash", BreezLightningAddress.normalize("Marc@BREEZ.Tips"))
    }

    @Test
    fun `a current address is returned as is`() {
        assertEquals("marc@breez.cash", BreezLightningAddress.normalize("marc@breez.cash"))
    }

    @Test
    fun `another provider's address is left alone`() {
        assertEquals("artist@getalby.com", BreezLightningAddress.normalize("artist@getalby.com"))
    }

    @Test
    fun `only the legacy domain itself is rewritten`() {
        assertEquals("marc@sub.breez.tips", BreezLightningAddress.normalize("marc@sub.breez.tips"))
        assertEquals("marc@breez.tips.org", BreezLightningAddress.normalize("marc@breez.tips.org"))
    }

    @Test
    fun `a string that is not an address is left alone`() {
        assertEquals("breez.tips", BreezLightningAddress.normalize("breez.tips"))
        assertEquals("@breez.tips", BreezLightningAddress.normalize("@breez.tips"))
        assertEquals("", BreezLightningAddress.normalize(""))
    }

    @Test
    fun `the last at sign separates the domain`() {
        assertEquals("a@b@breez.cash", BreezLightningAddress.normalize("a@b@breez.tips"))
    }

    @Test
    fun `the suffix shown while registering names the current domain`() {
        assertEquals("@breez.cash", BreezLightningAddress.SUFFIX)
    }

    // ---- Which profiles are offered a move ----

    @Test
    fun `a profile on the legacy form of the wallet's address is moved`() {
        assertEquals(
            "marc@breez.cash",
            BreezLightningAddress.profileMigration("marc@breez.cash", "marc@breez.tips")
        )
    }

    @Test
    fun `nothing is moved unless the profile carries the legacy form of this wallet's address`() {
        // Already on the current domain.
        assertNull(BreezLightningAddress.profileMigration("marc@breez.cash", "marc@breez.cash"))
        // Another username under the legacy domain belongs to someone else's wallet.
        assertNull(BreezLightningAddress.profileMigration("marc@breez.cash", "other@breez.tips"))
        // The wallet's address is served by someone else.
        assertNull(BreezLightningAddress.profileMigration("marc@getalby.com", "marc@breez.tips"))
        // Nothing to move between.
        assertNull(BreezLightningAddress.profileMigration("marc@breez.cash", null))
        assertNull(BreezLightningAddress.profileMigration("marc@breez.cash", " "))
        assertNull(BreezLightningAddress.profileMigration(null, "marc@breez.tips"))
    }

    @Test
    fun `only the legacy domain counts as needing a move`() {
        assertTrue(BreezLightningAddress.isLegacy("marc@breez.tips"))
        assertTrue(BreezLightningAddress.isLegacy("marc@Breez.Tips"))
        assertFalse(BreezLightningAddress.isLegacy("marc@breez.cash"))
        assertFalse(BreezLightningAddress.isLegacy("marc@sub.breez.tips"))
        assertFalse(BreezLightningAddress.isLegacy("breez.tips"))
    }

    // ---- Rewriting the profile ----

    @Test
    fun `the profile keeps every field and gains the address`() {
        val profile = """
            {"name":"marc","lud16":"marc@breez.tips","website":"https://example.com",
             "about":"builder","tags":["a","b"]}
        """.trimIndent()

        val updated = Json.parseToJsonElement(
            BreezLightningAddress.profileContentWithAddress(profile, "marc@breez.cash")
        ).jsonObject

        assertEquals(setOf("name", "lud16", "website", "about", "tags"), updated.keys)
        assertEquals("marc@breez.cash", updated["lud16"]!!.jsonPrimitive.content)
        assertEquals("marc", updated["name"]!!.jsonPrimitive.content)
        assertEquals("builder", updated["about"]!!.jsonPrimitive.content)
        assertEquals("https://example.com", updated["website"]!!.jsonPrimitive.content)
        assertEquals(listOf("a", "b"), updated["tags"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun `a profile without an address gains one`() {
        val updated = Json.parseToJsonElement(
            BreezLightningAddress.profileContentWithAddress("""{"name":"marc"}""", "marc@breez.cash")
        ).jsonObject

        assertEquals(setOf("name", "lud16"), updated.keys)
        assertEquals("marc@breez.cash", updated["lud16"]!!.jsonPrimitive.content)
    }

    @Test
    fun `content that is not a JSON object is treated as an empty profile`() {
        for (content in listOf("", "   ", "not json", "[1,2]", "\"text\"")) {
            val updated = Json.parseToJsonElement(
                BreezLightningAddress.profileContentWithAddress(content, "marc@breez.cash")
            ).jsonObject

            assertEquals(content, setOf("lud16"), updated.keys)
            assertEquals("marc@breez.cash", updated["lud16"]!!.jsonPrimitive.content)
        }
    }
}
