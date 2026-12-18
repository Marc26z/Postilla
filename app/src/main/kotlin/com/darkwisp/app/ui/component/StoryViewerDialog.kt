package com.darkwisp.app.ui.component

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.relay.HttpClientFactory
import com.darkwisp.app.repo.EventRepository
import com.darkwisp.app.repo.StoryAuthorGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import com.darkwisp.app.R

private const val PHOTO_STORY_DURATION_MS = 6000L

@Composable
fun StoryViewerDialog(
    groups: List<StoryAuthorGroup>,
    initialAuthorPubkey: String,
    currentUserPubkey: String?,
    eventRepo: EventRepository,
    onMarkSeen: (String) -> Unit,
    onReact: (NostrEvent, String) -> Unit,
    onQuickReply: suspend (authorPubkey: String, storyId: String, text: String) -> Result<Unit>,
    onZap: ((NostrEvent) -> Unit)? = null,
    onOpenProfile: (String) -> Unit,
    onOpenQuotedEvent: (eventId: String, relayHint: String?) -> Unit,
    onDeleteStory: suspend (String) -> Result<Boolean>,
    onToggleKeep: (storyId: String, keep: Boolean?) -> Unit,
    onDismiss: () -> Unit,
    initialStoryId: String? = null,
    onShareStory: ((NostrEvent) -> Unit)? = null,
    zapInProgress: Set<String> = emptySet(),
    zapAnimatingIds: Set<String> = emptySet()
) {
    if (groups.isEmpty()) {
        onDismiss()
        return
    }
    var groupIndex by remember(groups, initialAuthorPubkey) {
        mutableIntStateOf(groups.indexOfFirst { it.pubkey == initialAuthorPubkey }.coerceAtLeast(0))
    }
    val currentGroup = groups.getOrNull(groupIndex) ?: run {
        onDismiss()
        return
    }
    var storyIndex by remember(currentGroup.pubkey, initialStoryId) {
        val requestedIndex = initialStoryId?.let { id ->
            currentGroup.stories.indexOfFirst { it.id == id }
        } ?: -1
        val firstUnseen = currentGroup.stories.indexOfFirst {
            !eventRepo.storyRepo?.isSeen(it.id).let { seen -> seen == true }
        }
        mutableIntStateOf(
            if (requestedIndex >= 0) requestedIndex
            else if (firstUnseen >= 0) firstUnseen else 0
        )
    }
    val safeStoryIndex = storyIndex.coerceIn(0, currentGroup.stories.lastIndex)
    val story = currentGroup.stories[safeStoryIndex]

    var paused by remember { mutableStateOf(false) }
    var progress by remember(story.id) { mutableFloatStateOf(0f) }
    var revealSensitive by remember(story.id) { mutableStateOf(story.contentWarning == null) }
    var manualMediaApproved by remember(story.id) { mutableStateOf(false) }
    var replyDraft by remember(story.id) { mutableStateOf("") }
    var replyComposerFocused by remember(story.id) { mutableStateOf(false) }
    var sendingReply by remember(story.id) { mutableStateOf(false) }
    var replyError by remember(story.id) { mutableStateOf<String?>(null) }
    var replySent by remember(story.id) { mutableStateOf(false) }
    var floatingEmoji by remember { mutableStateOf<String?>(null) }
    val floatOffset = remember { Animatable(0f) }
    var confirmDelete by remember { mutableStateOf(false) }
    val replyComposerActive = replyComposerFocused || replyDraft.isNotBlank() || sendingReply
    val playbackPaused = paused || replyComposerActive || confirmDelete
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val replyFailedText = stringResource(R.string.story_reply_delivery_unconfirmed)
    var showStoryViewers by remember(story.id) { mutableStateOf(false) }
    var mediaReady by remember(story.id) { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val deleteFailedText = stringResource(R.string.story_delete_failed)
    var keptLocally by remember(story.id) { mutableStateOf(story.asksToBeKept) }
    // Texts and the shared-post card are fractions of the picture: learn its shape
    // from imeta `dim`, else from the decoded image / video once it is known.
    var loadedAspect by remember(story.id) { mutableStateOf<Float?>(null) }
    val mediaAspect = storyAspect(story.media.dim) ?: loadedAspect

    val autoLoad = LocalMediaSettings.current.autoLoadMedia
    val canLoadMedia = autoLoad || manualMediaApproved
    val scope = rememberCoroutineScope()

    val profile = remember(currentGroup.pubkey) { eventRepo.getProfileData(currentGroup.pubkey) }
    val isOwn = currentUserPubkey != null && currentGroup.pubkey == currentUserPubkey
    val storyViewsFlow = remember(eventRepo.storyRepo) {
        eventRepo.storyRepo?.storyViews ?: flowOf(emptyMap<String, List<com.darkwisp.app.repo.StoryViewer>>())
    }
    val storyViews by storyViewsFlow.collectAsState(initial = emptyMap())
    val profileVersion by eventRepo.profileVersion.collectAsState()
    val viewers = remember(storyViews[story.id], profileVersion) { storyViews[story.id].orEmpty() }

    LaunchedEffect(showStoryViewers, viewers) {
        if (showStoryViewers) {
            viewers.forEach { viewer ->
                if (eventRepo.getProfileData(viewer.pubkey) == null) {
                    eventRepo.requestProfileIfMissing(viewer.pubkey)
                }
            }
        }
    }

    fun advanceNext() {
        if (safeStoryIndex < currentGroup.stories.lastIndex) {
            storyIndex = safeStoryIndex + 1
        } else if (groupIndex < groups.lastIndex) {
            groupIndex++
            storyIndex = 0
        } else {
            onDismiss()
        }
    }

    fun stepPrevious() {
        if (safeStoryIndex > 0) {
            storyIndex = safeStoryIndex - 1
        } else if (groupIndex > 0) {
            groupIndex--
            val prevGroup = groups[groupIndex]
            storyIndex = prevGroup.stories.lastIndex.coerceAtLeast(0)
        } else {
            progress = 0f
        }
    }

    LaunchedEffect(story.id) {
        onMarkSeen(story.id)
    }

    // Send only after media is actually available and remains visible briefly.
    // Sensitive media, paused playback and the owner's own Stories are excluded.
    LaunchedEffect(story.id, playbackPaused, revealSensitive, canLoadMedia, mediaReady, currentUserPubkey) {
        if (!isOwn && !playbackPaused && revealSensitive && canLoadMedia && mediaReady) {
            delay(1_200L)
            if (!playbackPaused) eventRepo.storyRepo?.reportStoryViewed(story)
        }
    }

    // Pause story playback for the whole reply flow, including typing and relay confirmation.
    // Photo playback resumes from the same progress position only after the reply is sent
    // (or the draft is cleared and the composer loses focus).
    LaunchedEffect(story.id, playbackPaused, revealSensitive, canLoadMedia, story.media.isVideo) {
        if (story.media.isVideo || !revealSensitive || !canLoadMedia) return@LaunchedEffect
        val tickMs = 50L
        while (progress < 1f && !playbackPaused && !confirmDelete) {
            delay(tickMs)
            if (!playbackPaused && !confirmDelete) {
                progress = (progress + tickMs.toFloat() / PHOTO_STORY_DURATION_MS).coerceAtMost(1f)
            }
        }
        if (progress >= 1f && !playbackPaused && !confirmDelete) advanceNext()
    }

    LaunchedEffect(floatingEmoji) {
        if (floatingEmoji != null) {
            floatOffset.snapTo(0f)
            floatOffset.animateTo(1f, tween(750))
            floatingEmoji = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Media surface with tap-left / tap-right / hold-to-pause
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(story.id, replyComposerActive) {
                        detectTapGestures(
                            onPress = {
                                if (!replyComposerActive) {
                                    paused = true
                                    tryAwaitRelease()
                                    paused = false
                                } else {
                                    tryAwaitRelease()
                                }
                            },
                            onTap = { offset ->
                                if (!replyComposerActive) {
                                    if (offset.x < size.width * 0.30f) stepPrevious()
                                    else advanceNext()
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (!revealSensitive) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Outlined.VisibilityOff,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            stringResource(R.string.story_sensitive_label, story.contentWarning.orEmpty()),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Button(onClick = { revealSensitive = true }) {
                            Text(stringResource(R.string.story_show))
                        }
                    }
                } else if (!canLoadMedia) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            stringResource(R.string.story_autoload_off),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = { manualMediaApproved = true }) {
                            Text(stringResource(R.string.story_load))
                        }
                    }
                } else {
                    StoryMediaFrame(aspect = mediaAspect) {
                        if (story.media.isVideo) {
                            StoryVideoLayer(
                                url = story.media.url,
                                paused = playbackPaused,
                                onProgress = { if (!playbackPaused) progress = it },
                                onEnded = { if (!playbackPaused) advanceNext() },
                                onAspect = { loadedAspect = it },
                                onReady = { mediaReady = true }
                            )
                        } else if (com.darkwisp.app.nostr.Stories.isUsableStoryMediaUrl(story.media.url)) {
                            AsyncImage(
                                model = com.darkwisp.app.images.displayModel(story.media.url, 1440),
                                contentDescription = story.title ?: story.media.alt ?: stringResource(R.string.story_media_description),
                                contentScale = ContentScale.Fit,
                                onSuccess = { state ->
                                    val size = state.painter.intrinsicSize
                                    if (size.width > 0f && size.height > 0f) loadedAspect = size.width / size.height
                                    mediaReady = true
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // MiaLuna `story-text` stickers, placed on the picture.
                        StoryTextOverlayLayer(overlays = story.overlays)

                        // `story-card`: the part of the picture showing the shared post opens it.
                        val postLink = story.link
                        val area = postLink?.area
                        if (postLink != null && area != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = maxWidth * area.left.toFloat(), y = maxHeight * area.top.toFloat())
                                    .size(width = maxWidth * area.width.toFloat(), height = maxHeight * area.height.toFloat())
                                    .clickable {
                                        onDismiss()
                                        onOpenQuotedEvent(postLink.eventId, postLink.relay)
                                    }
                            )
                        }
                    }
                }
            }

            // Floating reaction animation
            floatingEmoji?.let { emoji ->
                val yOffset = (-120f * floatOffset.value).roundToInt()
                Text(
                    text = emoji,
                    fontSize = 44.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset { IntOffset(0, yOffset) }
                        .alpha(1f - floatOffset.value)
                )
            }

            // Top chrome (fades out gently while holding finger down)
            AnimatedVisibility(
                visible = !paused || replyComposerActive,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Flat ebony veil for legibility: Postilla uses no gradients.
                        .background(com.darkwisp.app.ui.theme.PostillaPalette.Ebony.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Segmented progress bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        currentGroup.stories.forEachIndexed { idx, _ ->
                            val segProgress = when {
                                idx < safeStoryIndex -> 1f
                                idx == safeStoryIndex -> progress
                                else -> 0f
                            }
                            LinearProgressIndicator(
                                progress = { segProgress },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.30f)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onDismiss()
                                    onOpenProfile(currentGroup.pubkey)
                                }
                        ) {
                            ProfilePicture(url = profile?.picture, size = 34)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = profile?.displayString ?: currentGroup.pubkey.take(10),
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.story_age_and_end, formatStoryRelativeAge(story.createdAt), formatRemainingShort(story.remainingSeconds())),
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        if (onShareStory != null) {
                            IconButton(onClick = { onShareStory(story.event) }) {
                                Icon(
                                    Icons.Outlined.Share,
                                    contentDescription = stringResource(R.string.story_share_send),
                                    tint = Color.White
                                )
                            }
                        }
                        if (isOwn) {
                            Row(
                                modifier = Modifier.clip(CircleShape).clickable {
                                    paused = true
                                    showStoryViewers = true
                                }.padding(horizontal = 7.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Visibility,
                                    contentDescription = stringResource(R.string.story_views_button),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(viewers.size.toString(), color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(
                                onClick = {
                                    val next = !keptLocally
                                    keptLocally = next
                                    onToggleKeep(story.id, next)
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.Bookmark,
                                    contentDescription = stringResource(R.string.story_keep),
                                    tint = if (keptLocally) com.darkwisp.app.ui.theme.PostillaPalette.Orange else Color.White
                                )
                            }
                            IconButton(onClick = { confirmDelete = true }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.story_delete),
                                    tint = Color.White
                                )
                            }
                        }

                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.btn_close), tint = Color.White)
                        }
                    }
                }
            }

            // Bottom chrome: caption, quoted-post pill, playful reaction strip & quick reply
            AnimatedVisibility(
                visible = !paused && revealSensitive,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.darkwisp.app.ui.theme.PostillaPalette.Ebony.copy(alpha = 0.66f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    story.link?.let { link ->
                        Surface(
                            onClick = {
                                onDismiss()
                                onOpenQuotedEvent(link.eventId, link.relay)
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    stringResource(R.string.story_open_post),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    if (story.caption.isNotBlank()) {
                        Text(
                            text = story.caption,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    deleteError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                    replyError?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (replySent) {
                        Text(
                            text = stringResource(R.string.story_reply_sent),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    if (currentUserPubkey != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf("🔥", "🧡", "⚡", "😂").forEach { emoji ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable {
                                            floatingEmoji = emoji
                                            onReact(story.event, emoji)
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, fontSize = 18.sp)
                                    }
                                }
                            }
                            if (!isOwn && onZap != null) {
                                val zapPending = story.id in zapInProgress
                                val zapConfirmed = story.id in zapAnimatingIds
                                Box(
                                    modifier = Modifier.size(44.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (zapPending) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.fillMaxSize(),
                                            color = com.darkwisp.app.ui.theme.PostillaPalette.Orange,
                                            trackColor = Color.White.copy(alpha = 0.22f),
                                            strokeWidth = 2.5.dp
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = com.darkwisp.app.ui.theme.PostillaPalette.Orange.copy(
                                            alpha = if (zapConfirmed) 1f else 0.85f
                                        ),
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clickable(enabled = !zapPending) { onZap(story.event) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Outlined.ElectricBolt,
                                                contentDescription = stringResource(R.string.story_zap),
                                                tint = if (zapConfirmed) Color.White else Color.Black,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (!isOwn) {
                                OutlinedTextField(
                                    value = replyDraft,
                                    onValueChange = {
                                        if (!NsecPasteGuard.blockIfNsec(replyDraft, it)) replyDraft = it
                                        replyError = null
                                        replySent = false
                                    },
                                    placeholder = {
                                        Text(stringResource(R.string.story_reply_hint), color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                                    },
                                    singleLine = true,
                                    enabled = !sendingReply,
                                    modifier = Modifier.weight(1f).onFocusChanged { state ->
                                        replyComposerFocused = state.isFocused
                                        if (state.isFocused) {
                                            replyError = null
                                            replySent = false
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Color.White.copy(alpha = 0.7f),
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                                    ),
                                    trailingIcon = {
                                        if (sendingReply) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = Color.White,
                                                strokeWidth = 2.dp
                                            )
                                        } else if (replyDraft.isNotBlank()) {
                                            IconButton(onClick = {
                                                val msg = replyDraft.trim()
                                                if (msg.isNotEmpty() && !sendingReply) {
                                                    scope.launch {
                                                        sendingReply = true
                                                        replyError = null
                                                        replySent = false
                                                        val result = try {
                                                            onQuickReply(currentGroup.pubkey, story.id, msg)
                                                        } catch (error: kotlinx.coroutines.CancellationException) {
                                                            throw error
                                                        } catch (error: Exception) {
                                                            Result.failure(error)
                                                        }
                                                        val failure = result.exceptionOrNull()
                                                        if (failure == null) {
                                                            replyDraft = ""
                                                            replySent = true
                                                            focusManager.clearFocus(force = true)
                                                            keyboardController?.hide()
                                                        } else {
                                                            replyError = failure.message?.takeIf { it.isNotBlank() } ?: replyFailedText
                                                        }
                                                        sendingReply = false
                                                    }
                                                }
                                            }, enabled = !sendingReply) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Send,
                                                    contentDescription = stringResource(R.string.story_send_dm),
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (showStoryViewers) {
                AlertDialog(
                    onDismissRequest = { showStoryViewers = false; paused = false },
                    title = { Text(stringResource(R.string.story_views_title, viewers.size)) },
                    text = {
                        if (viewers.isEmpty()) {
                            Text(stringResource(R.string.story_views_empty))
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                viewers.forEach { viewer ->
                                    val viewerProfile = eventRepo.getProfileData(viewer.pubkey)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ProfilePicture(url = viewerProfile?.picture, size = 36)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                viewerProfile?.displayString ?: viewer.pubkey.take(12),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                formatStoryRelativeAge(viewer.viewedAt),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showStoryViewers = false; paused = false }) {
                            Text(stringResource(R.string.btn_close))
                        }
                    }
                )
            }

            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { if (!deleting) confirmDelete = false },
                    title = { Text(stringResource(R.string.story_delete_confirm_title)) },
                    text = {
                        Text(stringResource(R.string.story_delete_confirm_body))
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !deleting,
                            onClick = {
                                scope.launch {
                                    deleting = true
                                    deleteError = null
                                    onDeleteStory(story.id)
                                        .onSuccess {
                                            deleting = false
                                            confirmDelete = false
                                            if (currentGroup.stories.size <= 1) onDismiss()
                                        }
                                        .onFailure { err ->
                                            deleting = false
                                            confirmDelete = false
                                            deleteError = err.message ?: deleteFailedText
                                        }
                                }
                            }
                        ) { Text(if (deleting) stringResource(R.string.story_deleting) else stringResource(R.string.btn_delete), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(enabled = !deleting, onClick = { confirmDelete = false }) {
                            Text(stringResource(R.string.btn_cancel))
                        }
                    }
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun StoryVideoLayer(
    url: String,
    paused: Boolean,
    onProgress: (Float) -> Unit,
    onEnded: () -> Unit,
    onAspect: (Float) -> Unit = {},
    onReady: () -> Unit = {}
) {
    val context = LocalContext.current
    val player = remember(url) {
        HttpClientFactory.createExoPlayer(context).apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            prepare()
            playWhenReady = !paused
        }
    }

    LaunchedEffect(paused, player) {
        player.playWhenReady = !paused
    }

    LaunchedEffect(player, paused) {
        while (true) {
            delay(80L)
            val dur = player.duration
            val pos = player.currentPosition
            if (dur > 0L) onProgress((pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f))
            if (player.playbackState == Player.STATE_ENDED) {
                onEnded()
                break
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) onReady()
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    onAspect(videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                this.player = player
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun formatStoryRelativeAge(createdAtSeconds: Long): String {
    val diff = (System.currentTimeMillis() / 1000L - createdAtSeconds).coerceAtLeast(0L)
    return when {
        diff < 60L -> stringResource(R.string.story_age_now)
        diff < 3600L -> stringResource(R.string.story_age_minutes, (diff / 60L).toInt())
        else -> stringResource(R.string.story_age_hours, (diff / 3600L).toInt())
    }
}