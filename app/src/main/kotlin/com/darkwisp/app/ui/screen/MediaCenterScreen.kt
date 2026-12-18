package com.darkwisp.app.ui.screen

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.darkwisp.app.R
import com.darkwisp.app.nostr.NostrSigner
import com.darkwisp.app.relay.ConnectivityFlow
import com.darkwisp.app.relay.ConnectivityStatus
import com.darkwisp.app.relay.RelayPool
import com.darkwisp.app.repo.BlossomUploadedMedia
import com.darkwisp.app.ui.component.PostillaSettingsTitle
import com.darkwisp.app.ui.component.rememberMediaPlaceholderPainter
import com.darkwisp.app.viewmodel.BlossomServersViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.collect
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private enum class MediaCatalogCategory { ALL, IMAGES, VIDEOS, AUDIO, OTHER }
private enum class MediaCatalogAction { VIEW, DOWNLOAD, PUBLISH_NOTE, COPY_HASH, COPY_URL, MIRROR, DELETE }

private fun enqueueBlossomDownload(context: Context, media: BlossomUploadedMedia) {
    val parsedUrl = media.url.toHttpUrlOrNull()
    if (parsedUrl == null || !parsedUrl.isHttps || parsedUrl.username.isNotEmpty() ||
        parsedUrl.password.isNotEmpty() || com.darkwisp.app.nostr.Stories.isLocalOrPrivateHost(parsedUrl.host)
    ) {
        Toast.makeText(context, context.getString(R.string.media_download_failed), Toast.LENGTH_LONG).show()
        return
    }

    val fileName = media.fileName.substringAfterLast('/')
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .ifBlank { media.sha256Hex.take(12) + ".bin" }
    runCatching {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: error("Download service unavailable")
        val request = DownloadManager.Request(Uri.parse(parsedUrl.toString()))
            .setTitle(fileName)
            .setDescription(context.getString(R.string.blossom_media_center_title))
            .setMimeType(media.mimeType)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        manager.enqueue(request)
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.media_download_failed), Toast.LENGTH_LONG).show()
    }
}

private fun mediaYear(media: BlossomUploadedMedia): Int =
    Calendar.getInstance().apply { timeInMillis = media.uploadedAtMillis }.get(Calendar.YEAR)

private fun mediaSizeLabel(size: Long): String = when {
    size <= 0L -> "—"
    size >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", size / (1024.0 * 1024.0))
    size >= 1024L -> String.format(Locale.getDefault(), "%.0f KB", size / 1024.0)
    else -> "$size B"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaCenterScreen(
    viewModel: BlossomServersViewModel,
    relayPool: RelayPool,
    onBack: () -> Unit,
    signer: NostrSigner? = null,
    onPublishInNote: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uploadedMedia by viewModel.uploadedMedia.collectAsState()
    val historicalMedia by viewModel.historicalMedia.collectAsState()
    val servers by viewModel.servers.collectAsState()
    val pendingMirrors by viewModel.pendingMirrors.collectAsState()
    val autoMirroring by viewModel.automaticMirroringEnabled.collectAsState()
    val isScanning by viewModel.isScanningHistory.collectAsState()
    val scanEventCount by viewModel.scanEventCount.collectAsState()
    val historyScanProgress by viewModel.historyScanProgress.collectAsState()
    val scanIncomplete by viewModel.scanIncomplete.collectAsState()
    val mirrorFailures by viewModel.mirrorFailures.collectAsState()
    val mirroringHash by viewModel.mirroringMediaHash.collectAsState()
    val deletingHashes by viewModel.deletingMediaHashes.collectAsState()
    val error by viewModel.error.collectAsState()

    var wifiConnected by remember { mutableStateOf(ConnectivityFlow.isWifiConnected(context)) }
    var category by remember { mutableStateOf(MediaCatalogCategory.ALL) }
    var selectedYear by remember { mutableStateOf<Int?>(null) }
    var selectedHashes by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<BlossomUploadedMedia?>(null) }
    var previewMedia by remember { mutableStateOf<BlossomUploadedMedia?>(null) }

    LaunchedEffect(context) {
        ConnectivityFlow.observe(context).collect { status ->
            wifiConnected = (status as? ConnectivityStatus.Active)
                ?.let { it.isWifi && it.isValidated } == true
        }
    }
    // Opening the Media Center on Wi-Fi starts the historical scan automatically.
    LaunchedEffect(wifiConnected, historicalMedia.size) {
        if (wifiConnected && historicalMedia.isEmpty()) viewModel.scanHistoricalMedia(relayPool)
    }

    val allMedia = remember(uploadedMedia, historicalMedia) {
        (uploadedMedia + historicalMedia)
            .distinctBy { it.sha256Hex.lowercase() }
            .sortedByDescending { it.uploadedAtMillis }
    }
    val years = remember(allMedia) { allMedia.map(::mediaYear).distinct().sortedDescending() }
    val visibleMedia = remember(allMedia, category, selectedYear) {
        allMedia.filter { media ->
            val typeMatches = when (category) {
                MediaCatalogCategory.ALL -> true
                MediaCatalogCategory.IMAGES -> media.mimeType.startsWith("image/")
                MediaCatalogCategory.VIDEOS -> media.mimeType.startsWith("video/")
                MediaCatalogCategory.AUDIO -> media.mimeType.startsWith("audio/")
                MediaCatalogCategory.OTHER -> !media.mimeType.startsWith("image/") &&
                    !media.mimeType.startsWith("video/") && !media.mimeType.startsWith("audio/")
            }
            typeMatches && (selectedYear == null || mediaYear(media) == selectedYear)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false; deleteTarget = null },
            title = { Text(stringResource(R.string.blossom_media_delete_confirm_title)) },
            text = {
                Text(stringResource(
                    R.string.blossom_media_delete_confirm_message,
                    if (deleteTarget != null) 1 else selectedHashes.size
                ))
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = deleteTarget
                    val selected = if (target != null) listOf(target)
                        else allMedia.filter { it.sha256Hex in selectedHashes }
                    confirmDelete = false
                    deleteTarget = null
                    selectedHashes = emptySet()
                    viewModel.deleteUploadedMedia(selected, signer)
                }) { Text(stringResource(R.string.btn_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false; deleteTarget = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    previewMedia?.let { media ->
        Dialog(
            onDismissRequest = { previewMedia = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 640.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        media.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AsyncImage(
                        model = media.url,
                        contentDescription = media.fileName,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                    TextButton(
                        onClick = { previewMedia = null },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text(stringResource(R.string.btn_cancel)) }
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { PostillaSettingsTitle(stringResource(R.string.blossom_media_center_title), Icons.Filled.Cloud) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 116.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text(
                        text = stringResource(R.string.media_catalog_count, allMedia.size),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(if (wifiConnected) R.string.media_catalog_wifi_ready else R.string.blossom_media_wifi_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (wifiConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                    )

                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.blossom_media_center_auto_title), style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.blossom_media_center_auto_description),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(checked = autoMirroring, onCheckedChange = viewModel::setAutomaticMirroringEnabled)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.mirrorAllMedia(allMedia, signer) },
                        enabled = wifiConnected && allMedia.isNotEmpty() && mirroringHash == null
                    ) {
                        if (mirroringHash != null) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.blossom_media_center_mirror_now))
                    }

                    if (mirrorFailures.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.blossom_media_mirror_failed_servers), color = MaterialTheme.colorScheme.error)
                        mirrorFailures.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    if (pendingMirrors.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.blossom_media_center_pending_count, pendingMirrors.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        pendingMirrors.map { it.destinationServer }.distinct().forEach {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(
                            onClick = { viewModel.retryPendingMirrors(signer) },
                            enabled = wifiConnected
                        ) { Text(stringResource(R.string.blossom_media_center_retry)) }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.media_catalog_scan_title),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (isScanning) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }
                    Text(
                        when {
                            isScanning -> stringResource(R.string.media_catalog_scanning, scanEventCount)
                            historyScanProgress.complete -> stringResource(R.string.media_catalog_scan_complete)
                            else -> stringResource(R.string.media_catalog_scan_description)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (scanIncomplete) {
                        Text(
                            stringResource(R.string.media_catalog_incomplete),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Button(
                        onClick = { viewModel.scanHistoricalMedia(relayPool) },
                        enabled = wifiConnected && !isScanning && !historyScanProgress.complete,
                        modifier = Modifier.padding(top = 6.dp)
                    ) { Text(stringResource(R.string.media_catalog_scan_button)) }
                    error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    if (selectedHashes.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.blossom_media_selected_count, selectedHashes.size),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge
                            )
                            TextButton(onClick = { selectedHashes = emptySet() }) {
                                Text(stringResource(R.string.btn_cancel))
                            }
                            TextButton(
                                onClick = { confirmDelete = true },
                                enabled = deletingHashes.isEmpty()
                            ) {
                                if (deletingHashes.isNotEmpty()) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                else Text(stringResource(R.string.blossom_media_delete_selected))
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.media_catalog_category_title), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(category == MediaCatalogCategory.ALL, { category = MediaCatalogCategory.ALL },
                            label = { Text(stringResource(R.string.media_category_all)) })
                        FilterChip(category == MediaCatalogCategory.IMAGES, { category = MediaCatalogCategory.IMAGES },
                            label = { Text(stringResource(R.string.media_category_images)) })
                        FilterChip(category == MediaCatalogCategory.VIDEOS, { category = MediaCatalogCategory.VIDEOS },
                            label = { Text(stringResource(R.string.media_category_videos)) })
                        FilterChip(category == MediaCatalogCategory.AUDIO, { category = MediaCatalogCategory.AUDIO },
                            label = { Text(stringResource(R.string.media_category_audio)) })
                        FilterChip(category == MediaCatalogCategory.OTHER, { category = MediaCatalogCategory.OTHER },
                            label = { Text(stringResource(R.string.media_category_other)) })
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.media_catalog_year_title), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(selectedYear == null, { selectedYear = null },
                            label = { Text(stringResource(R.string.media_catalog_all_years)) })
                        years.forEach { year ->
                            FilterChip(selectedYear == year, { selectedYear = year }, label = { Text(year.toString()) })
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            if (visibleMedia.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        stringResource(R.string.media_catalog_empty),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(visibleMedia, key = { it.sha256Hex }) { media ->
                    MediaCatalogCard(
                        media = media,
                        wifiConnected = wifiConnected,
                        selected = media.sha256Hex in selectedHashes,
                        onSelected = { checked ->
                            selectedHashes = if (checked) selectedHashes + media.sha256Hex
                                else selectedHashes - media.sha256Hex
                        },
                        onMenuAction = { action ->
                            when (action) {
                                MediaCatalogAction.VIEW -> previewMedia = media
                                MediaCatalogAction.DOWNLOAD -> enqueueBlossomDownload(context, media)
                                MediaCatalogAction.PUBLISH_NOTE -> onPublishInNote(media.url)
                                MediaCatalogAction.COPY_HASH -> clipboard.setText(AnnotatedString(media.sha256Hex))
                                MediaCatalogAction.COPY_URL -> viewModel.resolvePrimaryMediaUrl(media) { url ->
                                    clipboard.setText(AnnotatedString(url))
                                }
                                MediaCatalogAction.MIRROR -> viewModel.mirrorUploadedMedia(media, signer)
                                MediaCatalogAction.DELETE -> {
                                    deleteTarget = media
                                    confirmDelete = true
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaCatalogCard(
    media: BlossomUploadedMedia,
    wifiConnected: Boolean,
    selected: Boolean,
    onSelected: (Boolean) -> Unit,
    onMenuAction: (MediaCatalogAction) -> Unit
) {
    val isImage = media.mimeType.startsWith("image/")
    val isVideo = media.mimeType.startsWith("video/")
    var manuallyLoaded by remember(media.sha256Hex, wifiConnected) { mutableStateOf(wifiConnected) }
    val blurPainter = rememberMediaPlaceholderPainter(media.thumbhash, media.blurhash, null)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().height(116.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (isImage || isVideo) {
                    val previewUrl = if (isVideo) media.previewUrl else media.url
                    if ((wifiConnected || manuallyLoaded) && previewUrl != null) {
                        AsyncImage(
                            model = com.darkwisp.app.images.displayModel(previewUrl, if (isVideo) 480 else 720),
                            contentDescription = media.fileName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                        if (isVideo) {
                            Icon(
                                Icons.Filled.PlayCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.align(Alignment.Center).size(38.dp)
                            )
                        }
                    } else if (!wifiConnected && !manuallyLoaded) {
                        if (blurPainter != null) {
                            Image(
                                painter = blurPainter,
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                if (isVideo) Icons.Filled.PlayCircle else Icons.Filled.ImageIcon,
                                contentDescription = null,
                                tint = if (blurPainter != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            if (!isVideo || media.previewUrl != null) {
                                TextButton(onClick = { manuallyLoaded = true }) {
                                    Text(
                                        stringResource(R.string.media_catalog_tap_to_load),
                                        color = if (blurPainter != null) Color.White else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    } else if (isVideo) {
                        Icon(
                            Icons.Filled.PlayCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                } else {
                    Icon(
                        if (media.mimeType.startsWith("audio/")) Icons.Filled.AudioFile else Icons.Filled.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Checkbox(
                    checked = selected,
                    onCheckedChange = onSelected,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                media.fileName,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${media.mimeType} · ${mediaSizeLabel(media.sizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(media.uploadedAtMillis)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                Box {
                    var menuExpanded by remember(media.sha256Hex) { mutableStateOf(false) }
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.media_menu_more_options)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        fun select(action: MediaCatalogAction) {
                            menuExpanded = false
                            onMenuAction(action)
                        }
                        if (isImage) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.media_menu_view)) },
                                onClick = { select(MediaCatalogAction.VIEW) },
                                trailingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.media_menu_download)) },
                            onClick = { select(MediaCatalogAction.DOWNLOAD) },
                            trailingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) }
                        )
                        if (isImage) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.media_menu_publish_note)) },
                                onClick = { select(MediaCatalogAction.PUBLISH_NOTE) },
                                trailingIcon = { Icon(Icons.Filled.Share, contentDescription = null) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.media_menu_copy_hash)) },
                            onClick = { select(MediaCatalogAction.COPY_HASH) },
                            trailingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.media_menu_copy_url)) },
                            onClick = { select(MediaCatalogAction.COPY_URL) },
                            trailingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.media_menu_mirror)) },
                            onClick = { select(MediaCatalogAction.MIRROR) },
                            trailingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.media_menu_delete), color = MaterialTheme.colorScheme.error) },
                            onClick = { select(MediaCatalogAction.DELETE) },
                            trailingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                        )
                    }
                }
            }
        }
    }
}
