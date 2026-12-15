package com.darkwisp.app.ui.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.CancellationException
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.nostr.Nip71
import com.darkwisp.app.nostr.Stories
import com.darkwisp.app.nostr.StoryArea
import com.darkwisp.app.nostr.StoryItem
import com.darkwisp.app.nostr.StoryPostLink
import com.darkwisp.app.nostr.StoryTextBackground
import com.darkwisp.app.nostr.StoryTextFont
import com.darkwisp.app.nostr.StoryTextOverlay
import com.darkwisp.app.repo.EventRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import com.darkwisp.app.R
import androidx.compose.ui.res.stringResource

private const val MAX_STORY_IMAGE_PICK_BYTES = 25 * 1024 * 1024
private const val MAX_STORY_VIDEO_PICK_BYTES = 80 * 1024 * 1024

/**
 * Reads picked media without trusting the provider's reported Content-Length.
 * The limit is enforced while streaming, so oversized files are never buffered
 * completely in memory.
 */
private fun readStoryBytesBounded(
    input: InputStream,
    maxBytes: Int,
    tooLargeMessage: String
): ByteArray {
    require(maxBytes > 0) { "Media size limit must be positive" }
    val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
    val buffer = ByteArray(16 * 1024)
    var totalBytes = 0

    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (read == 0) continue
        if (read > maxBytes - totalBytes) {
            throw IllegalStateException(tooLargeMessage)
        }
        output.write(buffer, 0, read)
        totalBytes += read
    }
    return output.toByteArray()
}

@Composable
fun StoryComposerDialog(
    eventRepo: EventRepository,
    defaultAutoDelete: Boolean,
    initialQuotedEvent: NostrEvent? = null,
    onPublish: suspend (
        rawBytes: ByteArray,
        sourceMime: String,
        isVideo: Boolean,
        dim: String?,
        durationSeconds: Double?,
        caption: String,
        title: String?,
        contentWarning: String?,
        overlays: List<StoryTextOverlay>,
        link: StoryPostLink?,
        keepStory: Boolean
    ) -> Result<StoryItem>,
    onPublished: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mediaBytes by remember { mutableStateOf<ByteArray?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourceMime by remember { mutableStateOf("image/jpeg") }
    var isVideo by remember { mutableStateOf(false) }
    var mediaDim by remember { mutableStateOf<String?>(null) }
    var videoDurationSec by remember { mutableStateOf<Double?>(null) }
    var postLink by remember { mutableStateOf<StoryPostLink?>(null) }

    var caption by remember { mutableStateOf("") }
    var sensitive by remember { mutableStateOf(false) }
    var keepStory by remember { mutableStateOf(!defaultAutoDelete) }
    var overlays by remember { mutableStateOf<List<StoryTextOverlay>>(emptyList()) }
    var editingOverlayIdx by remember { mutableStateOf<Int?>(null) }

    var publishing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val videoTooLargeText = stringResource(R.string.story_pick_video_too_large)
    val photoTooLargeText = stringResource(R.string.story_pick_photo_too_large)
    val unreadableText = stringResource(R.string.story_pick_unreadable)
    val pickFailedText = stringResource(R.string.story_pick_failed)
    val publishFailedText = stringResource(R.string.story_publish_failed)
    val defaultStickerText = stringResource(R.string.story_text_default)
    val cardFooterText = stringResource(R.string.story_quote_card_footer)

    val quoteGroups = remember(initialQuotedEvent?.id) {
        initialQuotedEvent?.takeUnless { event -> event.tags.any { it.firstOrNull() == "content-warning" } }
            ?.let(::storyQuotePhotoGroups).orEmpty()
    }
    var quoteSelection by remember(initialQuotedEvent?.id) { mutableIntStateOf(0) }
    var quoteLoading by remember(initialQuotedEvent?.id) { mutableStateOf(false) }
    // Pre-generate a MiaLuna-style 1080x1920 quote-card bitmap when sharing a post as a story
    LaunchedEffect(initialQuotedEvent?.id, quoteSelection) {
        val quoted = initialQuotedEvent ?: return@LaunchedEffect
        quoteLoading = true
        mediaBytes = null
        previewBitmap = null
        error = null
        try {
        val profile = eventRepo.getProfileData(quoted.pubkey)
        val authorName = profile?.displayString ?: quoted.pubkey.take(10)
        val hidden = quoted.tags.any { it.firstOrNull() == "content-warning" }
        val videoUrl = storyQuoteVideoUrl(quoted)
        val isSharedVideo = videoUrl != null || Nip71.isVideoKind(quoted.kind)
        val ordered = if (quoteGroups.isEmpty()) emptyList() else
            listOf(quoteGroups[quoteSelection.coerceIn(0, quoteGroups.lastIndex)]) +
                quoteGroups.filterIndexed { index, _ -> index != quoteSelection }
        var photoPreview: Bitmap? = null
        if (!hidden) {
            // Try the selected photo first; then another image or its mirror.
            for (candidate in ordered.flatten().distinct().take(4)) {
                photoPreview = loadStoryQuotePreview(candidate)
                if (photoPreview != null) break
            }
            if (photoPreview == null && videoUrl != null) photoPreview = loadStoryQuoteVideoFrame(context, videoUrl)
        }
        val missingMedia = !hidden && photoPreview == null && (quoteGroups.isNotEmpty() || isSharedVideo)
        if (missingMedia) error = unreadableText
        val avatar = profile?.picture?.let { loadStoryQuotePreview(it, 256) }
        val quoteText = if (hidden) "" else stripStoryMediaLinksForQuoteCard(quoted)
        val (cardBmp, cardBytes, area) = try {
            withContext(Dispatchers.Default) {
                renderQuotedNoteCard(authorName, quoteText, cardFooterText, photoPreview, avatar, isSharedVideo, hidden)
            }
        } finally {
            photoPreview?.recycle()
            avatar?.recycle()
        }
        previewBitmap = cardBmp
        mediaBytes = cardBytes
        sourceMime = "image/jpeg"
        isVideo = false
        mediaDim = "1080x1920"
        // MiaLuna spec: the `q` relay should be one the post was actually read from;
        // a guess at the author's relays can name one that does not carry it.
        val relayHint = eventRepo.getEventRelays(quoted.id)
            .firstOrNull { com.darkwisp.app.relay.RelayConfig.isValidUrl(it) }
            ?: eventRepo.relayHintStore?.getHints(quoted.pubkey)?.firstOrNull()
        postLink = StoryPostLink(
            eventId = quoted.id,
            relay = relayHint,
            author = quoted.pubkey,
            area = area
        )
        } finally {
            quoteLoading = false
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            error = null
            try {
                val detectedMime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val pickedIsVideo = detectedMime.startsWith("video/")
                val limit = if (pickedIsVideo) MAX_STORY_VIDEO_PICK_BYTES else MAX_STORY_IMAGE_PICK_BYTES
                val loaded = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        readStoryBytesBounded(
                            stream,
                            limit,
                            if (pickedIsVideo) videoTooLargeText else photoTooLargeText
                        )
                    } ?: throw IllegalStateException(unreadableText)
                }
                if (pickedIsVideo) {
                    val info = withContext(Dispatchers.IO) { extractVideoInfo(context, uri) }
                    previewBitmap = info.frame
                    mediaDim = info.dim
                    videoDurationSec = info.durationSec
                } else {
                    // Downsampled and EXIF-rotated, like the file MediaCompressor will upload;
                    // the repository writes the final `dim` from the uploaded bytes.
                    val bmp = withContext(Dispatchers.Default) { decodeStoryPreview(loaded) }
                    previewBitmap = bmp
                    mediaDim = bmp?.let { "${it.width}x${it.height}" }
                    videoDurationSec = null
                }
                mediaBytes = loaded
                sourceMime = detectedMime
                isVideo = pickedIsVideo
                postLink = null
            } catch (e: Exception) {
                error = e.message ?: pickFailedText
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!publishing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(com.darkwisp.app.ui.theme.PostillaPalette.Ebony)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(enabled = !publishing, onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.btn_close), tint = Color.White)
                }
                Text(
                    stringResource(R.string.story_new),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (overlays.size < Stories.MAX_TEXT_OVERLAYS && mediaBytes != null) {
                    TextButton(
                        enabled = !publishing,
                        onClick = {
                            val idx = overlays.size
                            overlays = overlays + StoryTextOverlay(
                                text = defaultStickerText,
                                x = 0.5,
                                y = 0.45
                            )
                            editingOverlayIdx = idx
                        }
                    ) {
                        Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.story_add_text))
                    }
                }
                Button(
                    enabled = mediaBytes != null && !publishing,
                    onClick = {
                        val bytes = mediaBytes ?: return@Button
                        scope.launch {
                            publishing = true
                            error = null
                            onPublish(
                                bytes,
                                sourceMime,
                                isVideo,
                                mediaDim,
                                videoDurationSec,
                                caption.trim(),
                                null,
                                if (sensitive) "sensitive content" else null,
                                overlays,
                                postLink,
                                keepStory
                            ).onSuccess {
                                publishing = false
                                onPublished()
                            }.onFailure { err ->
                                publishing = false
                                error = err.message ?: publishFailedText
                            }
                        }
                    }
                ) {
                    if (publishing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text(stringResource(R.string.story_publish))
                    }
                }
            }

            if (quoteGroups.size > 1) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.story_photo), color = Color.White)
                    quoteGroups.forEachIndexed { index, _ ->
                        FilterChip(selected = quoteSelection == index, enabled = !publishing,
                            onClick = { quoteSelection = index }, label = { Text((index + 1).toString()) })
                    }
                }
            }
            // Preview in the picture's own shape: sticker x / y are fractions of the
            // picture (as MiaLuna writes them), so the frame must be the picture.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                val previewAspect = storyAspect(mediaDim)
                    ?: bmp?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
                StoryMediaFrame(
                    aspect = previewAspect,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(com.darkwisp.app.ui.theme.PostillaPalette.EbonyRaised)
                    )
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.story_preview),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (quoteLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Text(
                                stringResource(R.string.story_pick_hint),
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = {
                                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) {
                                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.story_photo))
                                }
                                OutlinedButton(onClick = {
                                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                }) {
                                    Icon(Icons.Outlined.Videocam, contentDescription = null)
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.story_video))
                                }
                            }
                        }
                    }

                    // Draggable texts, drawn exactly as viewers will draw them.
                    val frameWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val frameHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    overlays.forEachIndexed { idx, sticker ->
                        PlacedStoryText(sticker) {
                            StoryTextSticker(
                                item = sticker,
                                mediaWidthPx = frameWidthPx,
                                modifier = Modifier
                                    .pointerInput(idx, overlays.size) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            val current = overlays.getOrNull(idx) ?: return@detectDragGestures
                                            val nextX = (current.x + drag.x / frameWidthPx).coerceIn(0.0, 1.0)
                                            val nextY = (current.y + drag.y / frameHeightPx).coerceIn(0.0, 1.0)
                                            overlays = overlays.toMutableList().also { list ->
                                                list[idx] = current.copy(x = nextX, y = nextY)
                                            }
                                        }
                                    }
                                    .clickable { editingOverlayIdx = idx }
                            )
                        }
                    }

                    if (mediaBytes != null && !publishing) {
                        Surface(
                            onClick = {
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            shape = CircleShape,
                            color = com.darkwisp.app.ui.theme.PostillaPalette.Ebony.copy(alpha = 0.7f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                stringResource(R.string.story_change_media),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            error?.let { msg ->
                Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            // Options row + caption
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = keepStory,
                    onClick = { keepStory = !keepStory },
                    leadingIcon = { Icon(Icons.Outlined.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.story_keep)) }
                )
                FilterChip(
                    selected = sensitive,
                    onClick = { sensitive = !sensitive },
                    leadingIcon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.story_sensitive_chip)) }
                )
            }

            OutlinedTextField(
                value = caption,
                onValueChange = { if (!NsecPasteGuard.blockIfNsec(caption, it)) caption = it.take(500) },
                placeholder = { Text(stringResource(R.string.story_caption_hint), color = Color.White.copy(alpha = 0.55f)) },
                singleLine = true,
                enabled = !publishing,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.30f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Full-screen text editor: keep the original story image visible while typing,
    // with the text style controls arranged below the canvas like the reference UI.
    editingOverlayIdx?.let { idx ->
        val current = overlays.getOrNull(idx) ?: return@let
        var draftText by remember(idx) { mutableStateOf(current.text) }
        var draftFont by remember(idx) { mutableStateOf(current.font) }
        var draftBg by remember(idx) { mutableStateOf(current.background) }
        var draftColor by remember(idx) { mutableIntStateOf(current.colorRgb) }
        var draftScale by remember(idx) { mutableDoubleStateOf(current.scale) }
        val focusRequester = remember(idx) { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current

        val fontFamily = when (draftFont) {
            StoryTextFont.SERIF -> FontFamily.Serif
            StoryTextFont.MONO -> FontFamily.Monospace
            else -> FontFamily.SansSerif
        }
        val fontWeight = when (draftFont) {
            StoryTextFont.BOLD -> FontWeight.Black
            StoryTextFont.SERIF -> FontWeight.Bold
            else -> FontWeight.SemiBold
        }
        val fontStyle = if (draftFont == StoryTextFont.ITALIC) FontStyle.Italic else FontStyle.Normal
        val selectedTextColor = if (draftBg == StoryTextBackground.SOLID) {
            val bg = Color(draftColor or 0xFF000000.toInt())
            if ((bg.luminance() + 0.05f) * (bg.luminance() + 0.05f) > 0.15f) Color.Black else Color.White
        } else {
            Color(draftColor or 0xFF000000.toInt())
        }
        val stickerBackground = when (draftBg) {
            StoryTextBackground.NONE -> Color.Transparent
            StoryTextBackground.SOLID -> Color(draftColor or 0xFF000000.toInt())
            StoryTextBackground.VEIL -> Color.Black.copy(alpha = 0.55f)
        }

        val saveDraft = {
            val clean = StoryTextOverlay.cleanText(draftText)
            overlays = if (clean.isEmpty()) {
                overlays.filterIndexed { i, _ -> i != idx }
            } else {
                overlays.toMutableList().also { list ->
                    list[idx] = current.copy(
                        text = clean,
                        colorRgb = draftColor,
                        font = draftFont,
                        background = draftBg,
                        scale = draftScale
                    )
                }
            }
            editingOverlayIdx = null
            keyboardController?.hide()
        }

        LaunchedEffect(idx) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }

        Dialog(
            onDismissRequest = {
                editingOverlayIdx = null
                keyboardController?.hide()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .imePadding()
            ) {
                previewBitmap?.let { bitmap ->
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.story_preview),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.34f))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            editingOverlayIdx = null
                            keyboardController?.hide()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.btn_cancel), tint = Color.White)
                        }
                        Text(
                            stringResource(R.string.story_text_edit_title),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { saveDraft() }) {
                            Text(stringResource(R.string.btn_done), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = {
                                if (!NsecPasteGuard.blockIfNsec(draftText, it)) {
                                    draftText = it.take(Stories.MAX_TEXT_LENGTH)
                                }
                            },
                            placeholder = {
                                Text(
                                    stringResource(R.string.story_text_field),
                                    color = selectedTextColor.copy(alpha = 0.68f),
                                    textAlign = TextAlign.Center
                                )
                            },
                            textStyle = TextStyle(
                                color = selectedTextColor,
                                fontSize = (28f * draftScale.toFloat()).sp,
                                fontFamily = fontFamily,
                                fontWeight = fontWeight,
                                fontStyle = fontStyle,
                                textAlign = TextAlign.Center
                            ),
                            minLines = 1,
                            maxLines = 5,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = selectedTextColor,
                                unfocusedTextColor = selectedTextColor,
                                cursorColor = selectedTextColor,
                                focusedBorderColor = Color.White.copy(alpha = 0.65f),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(stickerBackground)
                                .focusRequester(focusRequester)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 270.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.story_text_font), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StoryTextFont.entries.forEach { font ->
                                FilterChip(
                                    selected = draftFont == font,
                                    onClick = { draftFont = font },
                                    label = { Text(stringResource(storyFontLabel(font))) }
                                )
                            }
                        }

                        Text(stringResource(R.string.story_text_background), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StoryTextBackground.entries.forEach { bg ->
                                FilterChip(
                                    selected = draftBg == bg,
                                    onClick = { draftBg = bg },
                                    label = { Text(stringResource(storyBackgroundLabel(bg))) }
                                )
                            }
                        }

                        Text(stringResource(R.string.story_text_color), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0xFFFFFF, 0xF4EBDD, 0xF08A32, 0xFFD8B4, 0xB8AEA1, 0x1B1916).forEach { hex ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color(hex or 0xFF000000.toInt()),
                                    border = BorderStroke(
                                        width = if (draftColor == hex) 3.dp else 1.dp,
                                        color = if (draftColor == hex) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clickable { draftColor = hex }
                                ) {}
                            }
                        }

                        Text(stringResource(R.string.story_text_size), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = draftScale.toFloat(),
                            onValueChange = { draftScale = it.toDouble() },
                            valueRange = 0.6f..2.6f
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                overlays = overlays.filterIndexed { i, _ -> i != idx }
                                editingOverlayIdx = null
                                keyboardController?.hide()
                            }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color.White)
                                Text(stringResource(R.string.story_text_remove), color = Color.White)
                            }
                            TextButton(onClick = { saveDraft() }) {
                                Text(stringResource(R.string.btn_done), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
private data class PickedVideoInfo(
    val frame: Bitmap?,
    val dim: String?,
    val durationSec: Double?
)

private fun extractVideoInfo(context: Context, uri: Uri): PickedVideoInfo {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
        val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
        // Phones record portrait video as landscape frames plus a rotation flag.
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val swap = rotation % 180 != 0
        val w = if (swap) rawH else rawW
        val h = if (swap) rawW else rawH
        val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        val frame = retriever.getFrameAtTime(0)
        PickedVideoInfo(
            frame = frame,
            dim = if (w != null && h != null) "${w}x${h}" else null,
            durationSec = durMs?.let { it / 1000.0 }
        )
    } catch (_: Exception) {
        PickedVideoInfo(null, null, null)
    } finally {
        runCatching { retriever.release() }
    }
}

private fun storyFontLabel(font: StoryTextFont): Int = when (font) {
    StoryTextFont.CLASSIC -> R.string.story_font_classic
    StoryTextFont.BOLD -> R.string.story_font_bold
    StoryTextFont.SERIF -> R.string.story_font_serif
    StoryTextFont.MONO -> R.string.story_font_mono
    StoryTextFont.ITALIC -> R.string.story_font_italic
}

private fun storyBackgroundLabel(bg: StoryTextBackground): Int = when (bg) {
    StoryTextBackground.NONE -> R.string.story_bg_none
    StoryTextBackground.SOLID -> R.string.story_bg_solid
    StoryTextBackground.VEIL -> R.string.story_bg_veil
}

/**
 * Preview of a picked photo: decoded at most ~2048 px on its long side (a 25 MB
 * photo would not fit in memory at full size) and turned by its EXIF orientation,
 * as MediaCompressor does for the uploaded file.
 */
private fun decodeStoryPreview(bytes: ByteArray, maxDimension: Int = 2048): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) return null
    var sample = 1
    while (longest / sample > maxDimension * 2) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return null
    val degrees = runCatching {
        when (android.media.ExifInterface(java.io.ByteArrayInputStream(bytes)).getAttributeInt(
            android.media.ExifInterface.TAG_ORIENTATION,
            android.media.ExifInterface.ORIENTATION_NORMAL
        )) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)
    if (degrees == 0f) return decoded
    val matrix = android.graphics.Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        .also { if (it !== decoded) decoded.recycle() }
}

// Quote cards are generated only on explicit share, with bounded media reads.
// Use the existing HTTP stack; do not hand an untrusted remote URL to a native decoder.
private val storyQuoteNetworkClient by lazy {
    com.darkwisp.app.relay.HttpClientFactory.getDownloadClient().newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .connectionPool(okhttp3.ConnectionPool())
        .dns(object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                val addresses = okhttp3.Dns.SYSTEM.lookup(hostname)
                if (addresses.any { address ->
                    address.isAnyLocalAddress || address.isLoopbackAddress ||
                        address.isLinkLocalAddress || address.isSiteLocalAddress ||
                        address.isMulticastAddress ||
                        Stories.isLocalOrPrivateHost(address.hostAddress.orEmpty().substringBefore('%'))
                }) throw java.net.UnknownHostException("Non-public media address")
                return addresses
            }
        })
        .build()
}

// Validate every redirect before opening another connection.
private fun openStoryQuoteResponse(url: String, accept: String): okhttp3.Response? {
    var current = url
    repeat(4) {
        if (!isStoryQuoteHttpUrl(current)) return null
        val request = okhttp3.Request.Builder().url(current).header("Accept", accept).build()
        val call = storyQuoteNetworkClient.newCall(request)
        if (accept.startsWith("image/")) call.timeout().timeout(7, java.util.concurrent.TimeUnit.SECONDS)
        val response = call.execute()
        if (response.code !in setOf(301, 302, 303, 307, 308)) return response
        val next = response.header("Location")?.let { response.request.url.resolve(it)?.toString() }
        response.close()
        current = next ?: return null
    }
    return null
}

private suspend fun loadStoryQuotePreview(url: String, maxDimension: Int = 1080): Bitmap? = withContext(Dispatchers.IO) {
    if (!isStoryQuoteHttpUrl(url)) return@withContext null
    try {
        val response = openStoryQuoteResponse(url, "image/*, application/octet-stream") ?: return@withContext null
        response.use {
            val body = response.body ?: return@use null
            val type = body.contentType()
            if (!response.isSuccessful || (type != null && type.type != "image" && type.toString() != "application/octet-stream") ||
                body.contentLength() > 16L * 1024 * 1024) return@use null
            val bytes = body.byteStream().use { input ->
                com.darkwisp.app.ui.util.ImageOptimizer.readBounded(input, 16 * 1024 * 1024)
            } ?: return@use null
            decodeStoryPreview(bytes, maxDimension)
        }
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { null }
}

private val storyFrameLock = kotlinx.coroutines.sync.Mutex()

private suspend fun loadStoryQuoteVideoFrame(context: Context, url: String): Bitmap? =
    withContext(Dispatchers.IO) {
        if (!isStoryQuoteHttpUrl(url) || android.os.Build.VERSION.SDK_INT < 27) return@withContext null
        storyFrameLock.lock()
        try {
            val file = java.io.File.createTempFile("story_frame_", ".video", context.cacheDir)
            try {
                val limit = 80L * 1024 * 1024
                val response = openStoryQuoteResponse(url, "video/*, application/octet-stream") ?: return@withContext null
                val downloaded = response.use {
                    val body = response.body ?: return@use false
                    val type = body.contentType()
                    if (!response.isSuccessful || body.contentLength() > limit ||
                        (type != null && type.type != "video" && type.toString() != "application/octet-stream")) return@use false
                    body.byteStream().use { input ->
                        file.outputStream().use writeVideo@ { output ->
                            val buffer = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                if (total > limit) return@writeVideo false
                                output.write(buffer, 0, n)
                            }
                            total > 0
                        }
                    }
                }
                if (!downloaded) return@withContext null
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return@withContext null
                    val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return@withContext null
                    if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return@withContext null
                    val scale = minOf(1.0, 1080.0 / maxOf(width, height))
                    val w = (width * scale).toInt().coerceAtLeast(1)
                    val h = (height * scale).toInt().coerceAtLeast(1)
                    retriever.getScaledFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
                        ?: retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
                } finally {
                    runCatching { retriever.release() }
                }
            } finally {
                file.delete()
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
        finally { storyFrameLock.unlock() }
    }

private fun isStoryQuoteHttpUrl(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    return parsed.isHttps && parsed.username.isEmpty() && parsed.password.isEmpty() &&
        Stories.isUsableStoryMediaUrl(url)
}

// Layout inspired by MiaLuna's post_story.dart (MIT); independent Android Canvas
// implementation in Postilla's ivory/ebony/orange palette, without gradients.
private fun renderQuotedNoteCard(
    authorName: String,
    content: String,
    footer: String,
    photoPreview: Bitmap? = null,
    avatar: Bitmap? = null,
    video: Boolean = false,
    hidden: Boolean = false
): Triple<Bitmap, ByteArray, StoryArea> {
    val width = 1080
    val height = 1920
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val ebony = AndroidColor.rgb(0x29, 0x2B, 0x2A)
    val ivory = AndroidColor.rgb(0xF5, 0xF0, 0xE6)
    val orange = AndroidColor.rgb(0xB8, 0x73, 0x4F)
    val muted = AndroidColor.rgb(0x81, 0x7C, 0x70)
    canvas.drawColor(ebony)
    val left = 80f
    val right = 1000f
    val pad = 32f
    val header = 132f
    val mediaWidth = right - left - pad * 2
    val hasMedia = photoPreview != null || video || hidden
    val mediaHeight = if (!hasMedia) 0f else photoPreview?.let {
        (mediaWidth * it.height / it.width.coerceAtLeast(1)).coerceIn(220f, 1080f)
    } ?: 520f
    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ebony; textSize = 37f }
    val snippet = content.trim().take(420)
    val layout = if (snippet.isNotBlank()) StaticLayout.Builder.obtain(snippet, 0, snippet.length,
        bodyPaint, mediaWidth.toInt()).setLineSpacing(8f, 1f)
        .setEllipsize(android.text.TextUtils.TruncateAt.END).setMaxLines(if (hasMedia) 4 else 10).build() else null
    val bodyHeight = layout?.height?.toFloat()?.plus(28f) ?: 0f
    val cardHeight = header + mediaHeight + bodyHeight + 82f
    val top = (height - cardHeight) / 2
    val bottom = top + cardHeight
    val card = RectF(left, top, right, bottom)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.color = ivory
    canvas.drawRoundRect(card, 38f, 38f, paint)

    val face = RectF(left + pad, top + 28f, left + pad + 76f, top + 104f)
    paint.color = orange
    canvas.drawOval(face, paint)
    if (avatar != null) {
        val side = minOf(avatar.width, avatar.height)
        val x = (avatar.width - side) / 2
        val y = (avatar.height - side) / 2
        canvas.save()
        canvas.clipPath(Path().apply { addOval(face, Path.Direction.CW) })
        canvas.drawBitmap(avatar, Rect(x, y, x + side, y + side), face, paint)
        canvas.restore()
    } else {
        paint.color = ivory
        paint.textSize = 32f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(authorName.trim().take(1).uppercase(), face.centerX(), face.centerY() + 11f, paint)
    }
    paint.textAlign = Paint.Align.LEFT
    paint.color = ebony
    paint.textSize = 40f
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val namePaint = TextPaint(paint)
    val label = android.text.TextUtils.ellipsize(authorName, namePaint, right - face.right - 64f,
        android.text.TextUtils.TruncateAt.END)
    canvas.drawText(label.toString(), face.right + 24f, top + 80f, paint)
    paint.typeface = Typeface.DEFAULT

    if (hasMedia) {
        val frame = RectF(left + pad, top + header, right - pad, top + header + mediaHeight)
        paint.color = ebony
        canvas.drawRoundRect(frame, 22f, 22f, paint)
        if (photoPreview != null && !hidden) {
            // Contain, never crop the artwork or change its aspect ratio.
            val scale = minOf(frame.width() / photoPreview.width, frame.height() / photoPreview.height)
            val w = photoPreview.width * scale
            val h = photoPreview.height * scale
            val target = RectF(frame.centerX() - w / 2, frame.centerY() - h / 2,
                frame.centerX() + w / 2, frame.centerY() + h / 2)
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(frame, 22f, 22f, Path.Direction.CW) })
            canvas.drawBitmap(photoPreview, null, target, paint)
            canvas.restore()
        }
        if (video && !hidden) {
            paint.color = AndroidColor.argb(190, 41, 43, 42)
            canvas.drawCircle(frame.centerX(), frame.centerY(), 54f, paint)
            paint.color = ivory
            canvas.drawPath(Path().apply {
                moveTo(frame.centerX() - 15f, frame.centerY() - 24f)
                lineTo(frame.centerX() + 25f, frame.centerY())
                lineTo(frame.centerX() - 15f, frame.centerY() + 24f)
                close()
            }, paint)
        } else if (hidden) {
            paint.color = ivory
            paint.textSize = 78f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("!", frame.centerX(), frame.centerY() + 26f, paint)
            paint.textAlign = Paint.Align.LEFT
        }
    }
    layout?.let {
        canvas.save()
        canvas.translate(left + pad, top + header + mediaHeight + 20f)
        it.draw(canvas)
        canvas.restore()
    }
    paint.color = muted
    paint.textSize = 27f
    canvas.drawText(footer, left + pad, bottom - 28f, paint)
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 91, out)
    val area = StoryArea(left / width.toDouble(), top / height.toDouble(),
        (right - left) / width.toDouble(), cardHeight / height.toDouble())
    return Triple(bitmap, out.toByteArray(), area)
}
