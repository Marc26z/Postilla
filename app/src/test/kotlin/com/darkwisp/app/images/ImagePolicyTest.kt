package com.darkwisp.app.images

import coil3.disk.DiskCache
import java.net.InetAddress
import java.nio.file.Files
import kotlinx.coroutines.*
import okio.Path.Companion.toOkioPath
import org.junit.Assert.*
import org.junit.Test

class ImagePolicyTest {
    @Test fun qualityScalesOnlyPreviews() {
        assertEquals(1080, ImageSettings().pixels(1440, 1080))
        assertEquals(720, ImageSettings(Quality.SAVE).pixels(1440, 1080))
        assertEquals(1440, ImageSettings(Quality.HIGH).pixels(1440, 1080))
        assertEquals(48, ImageSettings().pixels(48, 128))
    }

    @Test fun rejectOversizeAndCorruptBounds() {
        assertFalse(validDimensions(0, 1024))
        assertFalse(validDimensions(-1, 4))
        assertFalse(validDimensions(Int.MAX_VALUE, Int.MAX_VALUE))
        assertFalse(validDimensions(8000, 8000, animated = true))
        assertEquals(8, sampleFor(8000, 4000, 1024))
        assertEquals(1, sampleFor(128, 128, 128))
    }

    @Test fun reserveSpaceAndRespectLimit() {
        assertEquals(0L, ImageSettings().bytes(70 * MIB))
        assertEquals(128 * MIB, ImageSettings().bytes(640 * MIB))
        for (limit in listOf(256, 512, 1024, 2048)) {
            assertEquals(limit * MIB, ImageSettings(limitMb = limit).bytes(16000 * MIB))
        }
    }

    @Test fun doNotPrefetchOfflineOrUnderRestrictions() {
        val wifi = ImageSettings()
        assertFalse(wifi.allowPrefetch(false, false, false))
        assertFalse(wifi.allowPrefetch(false, true, false))
        assertTrue(wifi.copy(wifiOnly = false).allowPrefetch(false, true, false))
        assertFalse(wifi.copy(quality = Quality.SAVE).allowPrefetch(true, true, false))
        assertFalse(wifi.allowPrefetch(true, false, true))
        assertTrue(wifi.allowPrefetch(true, false, false))
    }

    @Test fun publicAndPrivateSources() {
        for (address in listOf("127.0.0.1", "10.0.0.1", "192.168.0.1", "169.254.1.1",
                "100.64.5.3", "::1", "fc00::1", "fe80::1")) {
            assertFalse(publicAddress(InetAddress.getByName(address)))
        }
        assertTrue(publicAddress(InetAddress.getByName("1.1.1.1")))
        assertNull(remoteImage("file:///data/local"))
        assertNull(remoteImage("content://local/image"))
        assertNull(remoteImage("http://example.org"))
        assertNull(remoteImage("https://a:b@example.org"))
        assertTrue(remoteImage("https://example.org/a?X-Amz-Signature=fixture")!!.hasCredentials())
        assertFalse(remoteImage("https://example.org/a?width=42")!!.hasCredentials())
    }

    @Test fun neverReusePublicStorageForEitherPrivateAccountOrCredentials() {
        val public = requireNotNull(remoteImage("https://example.org/image"))
        assertTrue(sharedImage(public, privateContext = false, authorized = false))
        assertFalse(sharedImage(public, privateContext = true, authorized = false))
        assertFalse(sharedImage(public, privateContext = false, authorized = true))
        assertFalse(sharedImage(requireNotNull(remoteImage("https://example.org/?token=test")), false, false))
    }

    @Test fun diskBudgetEvictsLeastRecentlyUsedEntry() {
        val parent = Files.createTempDirectory("evict-test").toFile()
        try {
            fun open() = DiskCache.Builder().directory(parent.toOkioPath()).maxSizeBytes(8192L).build()
            val disk = open()
            fun write(key: String) {
                val edit = requireNotNull(disk.openEditor(key))
                disk.fileSystem.write(edit.metadata) { writeUtf8("public") }
                disk.fileSystem.write(edit.data) { write(ByteArray(3500)) }
                edit.commit()
            }
            write("frequent")
            write("old")
            requireNotNull(disk.openSnapshot("frequent")).close()
            write("new")
            disk.shutdown()
            val reopened = open()
            assertNull(reopened.openSnapshot("old"))
            requireNotNull(reopened.openSnapshot("frequent")).close()
            requireNotNull(reopened.openSnapshot("new")).close()
            reopened.shutdown()
        } finally { parent.deleteRecursively() }
    }

    @Test fun refreshOnlyNewerMetadataWithSamePicture() {
        assertFalse(sameAvatarUpdated(null, 0, "a", 1))
        assertFalse(sameAvatarUpdated("a", 2, "a", 2))
        assertFalse(sameAvatarUpdated("a", 2, "a", 1))
        assertFalse(sameAvatarUpdated("a", 2, "b", 3))
        assertTrue(sameAvatarUpdated("a", 2, "a", 3))
    }

    @Test fun concurrentConsumersRecheckAfterOneWrite() = runBlocking {
        val gate = ImageFlights()
        var downloads = 0
        var cached = false
        coroutineScope {
            repeat(10) {
                launch {
                    gate.run("public") {
                        if (!cached) {
                            downloads++
                            yield()
                            cached = true
                        }
                    }
                }
            }
        }
        assertEquals(1, downloads)
        assertTrue(gate.joined.get() > 0)
    }

    @Test fun cancellationAndFailureReleaseWaiters() = runBlocking {
        val gate = ImageFlights()
        val first = launch(start = CoroutineStart.UNDISPATCHED) { gate.run("a") { awaitCancellation() } }
        val waiting = launch(start = CoroutineStart.UNDISPATCHED) { gate.run("a") { fail() } }
        waiting.cancelAndJoin()
        first.cancelAndJoin()
        runCatching { gate.run("a") { error("interrupted") } }
        assertEquals("ok", gate.run("a") { "ok" })
    }

    @Test fun publicDiskSurvivesReopenAndClearsOnlyItsDirectory() {
        val parent = Files.createTempDirectory("image-test").toFile()
        try {
            val original = parent.resolve("original").apply { writeText("unchanged") }
            fun open() = DiskCache.Builder().directory(parent.resolve("cache").toOkioPath())
                .maxSizeBytes(1024 * 1024L).build()
            val disk = open()
            val editor = requireNotNull(disk.openEditor("avatar"))
            disk.fileSystem.write(editor.metadata) { writeUtf8("metadata") }
            disk.fileSystem.write(editor.data) { writeUtf8("public") }
            editor.commit()
            disk.shutdown()
            val next = open()
            val hit = requireNotNull(next.openSnapshot("avatar"))
            try { assertEquals("public", next.fileSystem.read(hit.data) { readUtf8() }) }
            finally { hit.close() }
            next.clear()
            assertNull(next.openSnapshot("avatar"))
            next.shutdown()
            assertEquals("unchanged", original.readText())
        } finally { parent.deleteRecursively() }
    }
}
