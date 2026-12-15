package com.darkwisp.app.ui.component

import com.darkwisp.app.nostr.NostrEvent

private val storyQuoteUrlPattern = Regex("""https?://[^\s<>"']+""")
private val storyQuoteMediaExtensions = setOf(
    "jpg", "jpeg", "png", "gif", "webp", "avif", "heic", "bmp",
    "mp4", "m4v", "mov", "webm", "m3u8", "mkv", "avi",
    "mp3", "m4a", "aac", "ogg", "wav", "flac"
)

/**
 * The image/video itself is already represented by the visual preview on a
 * Story quote card. Remove media URLs from the printed note text, including
 * extension-less URLs whose imeta tag declares an image/video/audio MIME type.
 * Ordinary web links remain part of the quoted note.
 */
internal fun stripStoryMediaLinksForQuoteCard(event: NostrEvent): String {
    val taggedMediaUrls = buildSet {
        event.tags.asSequence()
            .filter { it.firstOrNull() == "imeta" }
            .forEach { tag ->
                val fields = mutableMapOf<String, String>()
                tag.drop(1).forEach { field ->
                    val separator = field.indexOf(' ')
                    if (separator > 0) {
                        fields[field.substring(0, separator)] = field.substring(separator + 1)
                    }
                }
                val mime = fields["m"].orEmpty()
                if (mime.startsWith("image/", true) ||
                    mime.startsWith("video/", true) ||
                    mime.startsWith("audio/", true)
                ) {
                    listOf("url", "image", "thumb").mapNotNullTo(this) { fields[it] }
                }
            }
    }

    val withoutMedia = storyQuoteUrlPattern.replace(event.content) { match ->
        val url = match.value.trimEnd('.', ',', ')', ']', '"', ';', '!')
        val extension = url.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "").lowercase()
        if (url in taggedMediaUrls || extension in storyQuoteMediaExtensions) "" else match.value
    }

    return withoutMedia
        .replace(Regex("""[ \t]+([.,;:!?])"""), "$1")
        .replace(Regex("""[ \t]{2,}"""), " ")
        .replace(Regex("""[ \t]*\n[ \t]*"""), "\n")
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()
}


/** Identify an actual media URL, not an ordinary web page mentioned in a note. */
internal fun storyQuoteVideoUrl(event: NostrEvent): String? {
    fun usable(url: String): Boolean =
        url.startsWith("https://", true) && com.darkwisp.app.nostr.Stories.isUsableStoryMediaUrl(url)
    fun hasVideoExtension(url: String): Boolean =
        url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase() in
            setOf("mp4", "webm", "mov", "m4v")
    val tagged = com.darkwisp.app.nostr.Nip71.parseVideoMeta(event).firstOrNull {
        usable(it.url) && (it.mimeType?.startsWith("video/", true) == true ||
            hasVideoExtension(it.url) || com.darkwisp.app.nostr.Nip71.isVideoKind(event.kind))
    }?.url
    if (tagged != null) return tagged
    event.tags.firstOrNull { it.size > 1 && it[0] == "url" }?.get(1)
        ?.takeIf { usable(it) && hasVideoExtension(it) }?.let { return it }
    return storyQuoteUrlPattern.findAll(event.content).map { it.value.trimEnd('.', ',', ')', ']') }
        .firstOrNull { usable(it) && hasVideoExtension(it) }
}

/** Ordered groups: one photo plus its mirrors, or a video poster. */
internal fun storyQuotePhotoGroups(event: NostrEvent): List<List<String>> {
    val extensions = setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "heic", "bmp")
    fun isImage(url: String) = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase() in extensions
    fun usable(url: String) = url.startsWith("https://", true) && com.darkwisp.app.nostr.Stories.isUsableStoryMediaUrl(url)
    val groups = mutableListOf<List<String>>()
    val seen = mutableSetOf<String>()
    fun add(urls: List<String>) {
        val valid = urls.map { it.trim() }.filter(::usable).distinct()
        if (valid.isNotEmpty() && valid.first() !in seen) {
            groups += valid.take(3)
            seen.addAll(valid)
        }
    }
    for (tag in event.tags.filter { it.firstOrNull() == "imeta" }) {
        val fields = tag.drop(1).mapNotNull {
            val i = it.indexOf(' ')
            if (i <= 0) null else it.substring(0, i) to it.substring(i + 1).trim()
        }
        val url = fields.firstOrNull { it.first == "url" }?.second ?: continue
        val mime = fields.firstOrNull { it.first == "m" }?.second
        val video = mime?.startsWith("video/", true) == true || url == storyQuoteVideoUrl(event)
        if (video) {
            add(fields.filter { it.first in setOf("image", "thumb") }.map { it.second })
        } else if (mime?.startsWith("image/", true) == true || isImage(url) ||
            (mime.isNullOrBlank() && (event.kind == 20 || com.darkwisp.app.nostr.Stories.isStoryEvent(event)))) {
            add(listOf(url) + fields.filter { it.first == "fallback" }.map { it.second })
        } else if (mime.isNullOrBlank() && url.substringBefore('?').substringAfterLast('/').matches(Regex("[0-9a-fA-F]{64}"))) {
            add(listOf(url) + fields.filter { it.first == "fallback" }.map { it.second })
        }
    }
    for (tag in event.tags) {
        val url = tag.getOrNull(1) ?: continue
        if (tag.firstOrNull() in setOf("image", "thumb") ||
            (tag.firstOrNull() == "url" && (isImage(url) || (com.darkwisp.app.nostr.Stories.isStoryEvent(event) && storyQuoteVideoUrl(event) == null)))) {
            add(listOf(url))
        }
    }
    storyQuoteUrlPattern.findAll(event.content).map { it.value.trimEnd('.', ',', ')', ']', ';', '!') }
        .filter(::isImage).forEach { add(listOf(it)) }
    return groups.take(12)
}
