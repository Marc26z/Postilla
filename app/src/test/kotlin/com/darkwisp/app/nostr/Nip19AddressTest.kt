package com.darkwisp.app.nostr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Nip19AddressTest {
    private val syntheticAuthor = "ab".repeat(32)

    @Test
    fun `replaceable addresses accept empty identifier and round trip`() {
        for (kind in listOf(0, 3, 10002, 10030, 19999)) {
            val encoded = Nip19.naddrEncode("", syntheticAuthor, kind, listOf("wss://example.org"))
            val decoded = Nip19.naddrDecode(encoded)
            assertEquals("", decoded.dTag)
            assertEquals(kind, decoded.kind)
            assertEquals(syntheticAuthor, decoded.author)
            assertEquals(listOf("wss://example.org"), decoded.relays)
            assertEquals(encoded, Nip19.naddrEncodeForPreview("", syntheticAuthor, kind, decoded.relays))
        }
    }

    @Test
    fun `addressable identifiers are preserved exactly`() {
        for (identifier in listOf("", " ", "  a  ", "example:coordinate", "caffè")) {
            val encoded = Nip19.naddrEncodeForPreview(identifier, syntheticAuthor, 30023)
            assertNotNull(encoded)
            assertEquals(identifier, Nip19.naddrDecode(encoded!!).dTag)
        }
    }

    @Test
    fun `malformed preview coordinates cannot crash or create broken links`() {
        assertNull(Nip19.naddrEncodeForPreview("", syntheticAuthor, -1))
        assertNull(Nip19.naddrEncodeForPreview("", "not-a-key", 10002))
        assertNull(Nip19.naddrEncodeForPreview("", "zz".repeat(32), 10002))
        assertNull(Nip19.naddrEncodeForPreview("a".repeat(256), syntheticAuthor, 30023))
        assertNull(Nip19.naddrEncodeForPreview("é".repeat(128), syntheticAuthor, 30023))
        assertNull(Nip19.naddrEncodeForPreview("", syntheticAuthor, 10002, listOf("a".repeat(256))))
        assertNotNull(Nip19.naddrEncodeForPreview("a".repeat(255), syntheticAuthor, 30023))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative kinds remain rejected by encoder`() {
        Nip19.naddrEncode("", syntheticAuthor, -1)
    }

    @Test
    fun `Conduit NIP99 address decodes author coordinate and every relay hint`() {
        val naddr = "naddr1qvzqqqrkcgpzqd6wayar8uak7yq5xfsps0f40hs3sj446vwxtk4kwayuuumxyv68qyd8wumn8ghj7un9d3shjtnrdahxgatfwshx6ctjddjhgqg4waehxw309aex2mrp0yhxg6t5w3hjuur4vgqs6amnwvaz7tmwdaejumr0dsq32amnwvaz7tmjv4kxz7fwdehhxarj9ehx2aqqysunvvtxvgcrve3d8pjkgwfdxsenje3dvycrqcedx4jxxcek8pnrqdmpxvusks2sqw"

        val decoded = Nip19.naddrDecode(naddr)

        assertEquals("961fb06f-8ed9-439f-a00c-5dcc68f07a39", decoded.dTag)
        assertEquals(
            "374ee93a33f3b6f10143260183d357de1184ab5d31c65dab67749ce736623347",
            decoded.author
        )
        assertEquals(Nip99.KIND_LISTING, decoded.kind)
        assertEquals(
            listOf(
                "wss://relay.conduit.market",
                "wss://relay.ditto.pub",
                "wss://nos.lol",
                "wss://relay.nostr.net"
            ),
            decoded.relays
        )
    }

    @Test
    fun `Conduit NIP99 address also decodes from a nostr URI`() {
        val naddr = "nostr:naddr1qvzqqqrkcgpzqd6wayar8uak7yq5xfsps0f40hs3sj446vwxtk4kwayuuumxyv68qyd8wumn8ghj7un9d3shjtnrdahxgatfwshx6ctjddjhgqg4waehxw309aex2mrp0yhxg6t5w3hjuur4vgqs6amnwvaz7tmwdaejumr0dsq32amnwvaz7tmjv4kxz7fwdehhxarj9ehx2aqqysunvvtxvgcrve3d8pjkgwfdxsenje3dvycrqcedx4jxxcek8pnrqdmpxvusks2sqw"

        val decoded = Nip19.decodeNostrUri(naddr)

        assertNotNull(decoded)
        val address = decoded as NostrUriData.AddressRef
        assertEquals(Nip99.KIND_LISTING, address.kind)
        assertEquals(4, address.relays.size)
    }
}
