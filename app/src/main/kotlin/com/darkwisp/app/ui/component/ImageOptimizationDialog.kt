package com.darkwisp.app.ui.component

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.darkwisp.app.R
import com.darkwisp.app.ui.util.ImageOptimizationMode
import com.darkwisp.app.ui.util.ImageOptimizer
import com.darkwisp.app.ui.util.ImageOptimizationOutcome
import com.darkwisp.app.ui.util.ImageOptimizationStatus
import com.darkwisp.app.ui.util.MediaCompressor
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ImageOptimizationDialog(uris: List<Uri>, onDismiss: () -> Unit,
    onUpload: (ImageOptimizationMode, Pair<Uri, MediaCompressor.Result>?) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("postilla_image_optimization", 0) }
    val modes = ImageOptimizationMode.entries
    var mode by remember(uris) {
        mutableStateOf(modes.firstOrNull { it.name == prefs.getString("mode", null) } ?: ImageOptimizationMode.BALANCED)
    }
    val first = remember(uris) { uris.firstOrNull { context.contentResolver.getType(it)?.let { mime -> mime.startsWith("image/") && mime != "image/gif" } == true } }
    var preview by remember(uris, mode) { mutableStateOf<Pair<Int, ImageOptimizationOutcome>?>(null) }
    var calculating by remember(uris, mode) { mutableStateOf(true) }
    LaunchedEffect(first, mode) {
        calculating = true
        delay(220)
        preview = try {
            withContext(Dispatchers.IO) {
                val uri = first ?: return@withContext null
                val mime = context.contentResolver.getType(uri) ?: return@withContext null
                val bytes = context.contentResolver.openInputStream(uri)?.use {
                    ImageOptimizer.readBounded(it, ImageOptimizer.MAX_PREVIEW_BYTES)
                } ?: return@withContext null
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
                val result = ImageOptimizer.optimizeDetailed(bytes, mime, ext, mode)
                bytes.size to result
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
        calculating = false
    }
    val label = when (mode) {
        ImageOptimizationMode.ORIGINAL -> R.string.image_opt_original
        ImageOptimizationMode.LOSSLESS -> R.string.image_opt_lossless
        ImageOptimizationMode.BALANCED -> R.string.image_opt_balanced
        ImageOptimizationMode.LIGHT -> R.string.image_opt_light
        ImageOptimizationMode.STORY_SIZE -> R.string.image_opt_story_size
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.image_opt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncImage(model = first, contentDescription = null, modifier = Modifier.fillMaxWidth().height(110.dp), contentScale = ContentScale.Fit)
                Text(stringResource(label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                Slider(value = mode.ordinal.toFloat(), onValueChange = { mode = modes[it.roundToInt().coerceIn(0, modes.lastIndex)] }, valueRange = 0f..modes.lastIndex.toFloat(), steps = modes.size - 2)
                val measured = preview
                Text(when {
                    calculating -> stringResource(R.string.image_opt_calculating)
                    measured == null -> stringResource(R.string.image_opt_unavailable)
                    else -> stringResource(R.string.image_opt_size,
                        android.text.format.Formatter.formatFileSize(context, measured.first.toLong()),
                        android.text.format.Formatter.formatFileSize(context, measured.second.result.bytes.size.toLong()))
                })
                if (!calculating && measured != null) {
                    val outcome = measured.second
                    val mime = outcome.result.mimeType.substringAfter('/').uppercase(java.util.Locale.ROOT)
                    Text(stringResource(R.string.image_opt_actual_format, mime), style = MaterialTheme.typography.labelMedium)
                    val reason = when (outcome.status) {
                        ImageOptimizationStatus.NOT_SMALLER -> R.string.image_opt_not_smaller
                        ImageOptimizationStatus.MEMORY_LIMIT -> R.string.image_opt_memory_limit
                        ImageOptimizationStatus.UNSUPPORTED -> R.string.image_opt_unsupported
                        ImageOptimizationStatus.FAILED -> R.string.image_opt_failed
                        else -> null
                    }
                    if (reason != null) Text(stringResource(reason), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(if (mode == ImageOptimizationMode.STORY_SIZE) R.string.image_opt_story_explanation else R.string.image_opt_explanation), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { prefs.edit().putString("mode", mode.name).apply(); onUpload(mode, first?.let { uri -> preview?.second?.result?.let { uri to it } }) }, enabled = !calculating) { Text(stringResource(R.string.image_opt_upload)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}
