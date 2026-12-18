package com.darkwisp.app.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.darkwisp.app.repo.EventRepository

/**
 * Inline carousel for posts containing two or more media items. Mirrors the
 * iOS `MediaGridView`: a horizontally paged row of 4:5 tiles, ~70% of the
 * post width with the next tile peeking from the right edge. Tap a tile to
 * open a full-screen viewer.
 *
 * Videos render as their thumbhash/blurhash placeholder with a play overlay;
 * tapping invokes [onFullScreenVideo] which routes to the existing single-
 * video full-screen player. Tapping an image tile invokes [onFullScreenImage]
 * with the image-only URL list and the position of the tapped item in that
 * list, letting the caller open a multi-image pager at the right page.
 */
internal sealed interface CarouselItem {
    val meta: MediaMeta
    data class Image(override val meta: MediaMeta) : CarouselItem
    data class Video(override val meta: MediaMeta) : CarouselItem
    data class Unknown(override val meta: MediaMeta) : CarouselItem
}

@Composable
internal fun MediaCarousel(
    items: List<CarouselItem>,
    onOpenPager: (startIndex: Int, resolvedMeta: MediaMeta) -> Unit,
    eventRepo: EventRepository? = null,
    authorPubkey: String? = null,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { items.size })

    // Tile is sized so the next one peeks ~48dp from the right edge. Using
    // PageSize.Fixed (rather than contentPadding) means the pager naturally
    // snaps the last page flush to the right edge instead of leaving an empty
    // strip after the final image.
    val pageSpacing = 8.dp

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (!constraints.hasBoundedWidth || maxWidth <= 0.dp) return@BoxWithConstraints
        val tileWidth = mediaCarouselTileWidth(maxWidth.value)
        HorizontalPager(
            state = pagerState,
            pageSize = tileWidth?.let { PageSize.Fixed(it.dp) } ?: PageSize.Fill,
            pageSpacing = if (tileWidth != null) pageSpacing else 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val item = items.getOrNull(page) ?: return@HorizontalPager
            CarouselTile(
                item = item,
                eventRepo = eventRepo,
                authorPubkey = authorPubkey,
                onTap = { resolvedMeta -> onOpenPager(page, resolvedMeta) }
            )
        }

        if (items.size > 1) {
            Text(
                text = "${pagerState.currentPage + 1} / ${items.size}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun CarouselTile(
    item: CarouselItem,
    eventRepo: EventRepository?,
    authorPubkey: String?,
    onTap: (MediaMeta) -> Unit
) {
    BlossomMediaAvailabilityGate(
        meta = item.meta,
        eventRepo = eventRepo,
        authorPubkey = authorPubkey
    ) { resolvedMeta ->
        val resolvedItem = when (item) {
            is CarouselItem.Image -> item.copy(meta = resolvedMeta)
            is CarouselItem.Video -> item.copy(meta = resolvedMeta)
            is CarouselItem.Unknown -> item.copy(meta = resolvedMeta)
        }
        CarouselTileContent(
            item = resolvedItem,
            onTap = { onTap(resolvedMeta) }
        )
    }
}

@Composable
private fun CarouselTileContent(
    item: CarouselItem,
    onTap: () -> Unit
) {
    val meta = item.meta
    val autoLoad = LocalMediaSettings.current.autoLoadMedia
    var loaded by remember(meta.url, autoLoad) { mutableStateOf(autoLoad) }
    val placeholder = rememberMediaPlaceholderPainter(meta.thumbhash, meta.blurhash, meta.dimension)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 5f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { if (loaded) onTap() else loaded = true },
        contentAlignment = Alignment.Center
    ) {
        if (loaded) {
            when (item) {
                is CarouselItem.Image, is CarouselItem.Unknown -> {
                    AsyncImage(
                        model = com.darkwisp.app.images.displayModel(meta.url),
                        contentDescription = meta.alt,
                        contentScale = ContentScale.Crop,
                        placeholder = placeholder,
                        error = placeholder,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                is CarouselItem.Video -> {
                    val poster = meta.image?.takeIf(String::isNotBlank)
                    if (poster != null) {
                        AsyncImage(
                            model = com.darkwisp.app.images.displayModel(poster, 480),
                            contentDescription = meta.alt,
                            contentScale = ContentScale.Crop,
                            placeholder = placeholder,
                            error = placeholder,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (placeholder != null) {
                        Image(
                            painter = placeholder,
                            contentDescription = meta.alt,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier.size(56.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play video",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        } else {
            if (placeholder != null) {
                Image(
                    painter = placeholder,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (item is CarouselItem.Video) Icons.Filled.PlayArrow else Icons.Filled.Image,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
                Text("Tap to load", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }

        if (!meta.alt.isNullOrBlank() && item !is CarouselItem.Video) {
            AltBadgeWithSheet(
                alt = meta.alt,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
            )
        }
    }
}
