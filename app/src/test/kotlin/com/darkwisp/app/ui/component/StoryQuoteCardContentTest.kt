package com.darkwisp.app.ui.component

import com.darkwisp.app.nostr.NostrEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class StoryQuoteCardContentTest {
    @Test
    fun stripsImageAndVideoUrlsButKeepsOrdinaryLinks() {
        val content = "Look at this image: https://media.example/file.bin\n" +
            "And this clip: https://cdn.example/clip.mp4?token=abc\n" +
            "Read more: https://example.com/article"
        val event = NostrEvent(
            id = "a".repeat(64),
            pubkey = "b".repeat(64),
            created_at = 1L,
            kind = 1,
            tags = listOf(listOf("imeta", "url https://media.example/file.bin", "m image/jpeg")),
            content = content,
            sig = ""
        )

        assertEquals(
            "Look at this image:\nAnd this clip:\nRead more: https://example.com/article",
            stripStoryMediaLinksForQuoteCard(event)
        )
    }

    @Test
    fun stripsTaggedMediaUrlWithoutFileExtension() {
        val event = NostrEvent(
            id = "c".repeat(64),
            pubkey = "d".repeat(64),
            created_at = 1L,
            kind = 1,
            tags = listOf(listOf("imeta", "url https://media.example/watch?id=123", "m video/mp4")),
            content = "A video https://media.example/watch?id=123 is attached.",
            sig = ""
        )

        assertEquals("A video is attached.", stripStoryMediaLinksForQuoteCard(event))
    }

    @Test
    fun leavesNonMediaLinksAndTextUnchanged() {
        val event = NostrEvent(
            id = "e".repeat(64),
            pubkey = "f".repeat(64),
            created_at = 1L,
            kind = 1,
            tags = emptyList(),
            content = "A note with https://example.com/nostr and no media.",
            sig = ""
        )

        assertEquals(event.content, stripStoryMediaLinksForQuoteCard(event))
    }
    @Test
    fun findsTaggedVideoAndRejectsLocalAddress() {
        val event = NostrEvent(
            id = "a".repeat(64), pubkey = "b".repeat(64), created_at = 1L,
            kind = 1, tags = listOf(listOf("imeta", "url https://cdn.example/video", "m video/mp4")),
            content = "video", sig = ""
        )
        assertEquals("https://cdn.example/video", storyQuoteVideoUrl(event))
        assertEquals(null, storyQuoteVideoUrl(event.copy(tags = emptyList(), content = "https://127.0.0.1/movie.mp4")))
        assertEquals("https://cdn.example/movie.mp4?x=1", storyQuoteVideoUrl(event.copy(tags = emptyList(), content = "https://cdn.example/movie.mp4?x=1")))
    }
    @Test
    fun groupsMultiplePicturesAndMirrors() {
        val event = NostrEvent(
            id = "a".repeat(64), pubkey = "b".repeat(64), created_at = 1L,
            kind = 20, tags = listOf(
                listOf("imeta", "url https://cdn.example/one", "fallback https://mirror.example/one"),
                listOf("imeta", "url https://cdn.example/two", "m image/jpeg")
            ), content = "https://cdn.example/three.webp", sig = ""
        )
        assertEquals(listOf(
            listOf("https://cdn.example/one", "https://mirror.example/one"),
            listOf("https://cdn.example/two"),
            listOf("https://cdn.example/three.webp")
        ), storyQuotePhotoGroups(event))
    }

    @Test
    fun videoPosterIsNotMistakenForVideoFile() {
        val event = NostrEvent(
            id = "a".repeat(64), pubkey = "b".repeat(64), created_at = 1L,
            kind = 21, tags = listOf(listOf("imeta", "url https://cdn.example/clip.mp4",
                "m video/mp4", "image https://cdn.example/cover.jpg")), content = "", sig = ""
        )
        assertEquals(listOf(listOf("https://cdn.example/cover.jpg")), storyQuotePhotoGroups(event))
    }
}
