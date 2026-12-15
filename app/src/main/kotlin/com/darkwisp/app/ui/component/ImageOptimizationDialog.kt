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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ImageOptimizationDialog(uris: List<Uri>, onDismiss: () -> Unit, onUpload: (ImageOptimizationMode) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("postilla_image_optimization", 0) }
    val modes = ImageOptimizationMode.entries
    var mode by remember(uris) {
        mutableStateOf(modes.firstOrNull { it.name == prefs.getString("mode", null) } ?: ImageOptimizationMode.BALANCED)
    }
    val first = remember(uris) { uris.firstOrNull { context.contentResolver.getType(it)?.let { mime -> mime.startsWith("image/") && mime != "image/gif" } == true } }
    var sizes by remember(uris, mode) { mutableStateOf<Pair<Int, Int>?>(null) }
    var calculating by remember(uris, mode) { mutableStateOf(true) }
    LaunchedEffect(first, mode) {
        calculating = true
        delay(220)
        sizes = try {
            withContext(Dispatchers.IO) {
                val uri = first ?: return@withContext null
                val mime = context.contentResolver.getType(uri) ?: return@withContext null
                val bytes = context.contentResolver.openInputStream(uri)?.use {
                    ImageOptimizer.readBounded(it, ImageOptimizer.MAX_PREVIEW_BYTES)
                } ?: return@withContext null
                val result = ImageOptimizer.optimize(bytes, mime, "", mode)
                bytes.size to result.bytes.size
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
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.image_opt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncImage(model = first, contentDescription = null, modifier = Modifier.fillMaxWidth().height(110.dp), contentScale = ContentScale.Fit)
                Text(stringResource(label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                Slider(value = mode.ordinal.toFloat(), onValueChange = { mode = modes[it.roundToInt().coerceIn(0, modes.lastIndex)] }, valueRange = 0f..3f, steps = 2)
                val measured = sizes
                Text(when {
                    calculating -> stringResource(R.string.image_opt_calculating)
                    measured == null -> stringResource(R.string.image_opt_unavailable)
                    else -> stringResource(R.string.image_opt_size,
                        android.text.format.Formatter.formatFileSize(context, measured.first.toLong()),
                        android.text.format.Formatter.formatFileSize(context, measured.second.toLong()))
                })
                Text(stringResource(R.string.image_opt_explanation), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { prefs.edit().putString("mode", mode.name).apply(); onUpload(mode) }, enabled = !calculating) { Text(stringResource(R.string.image_opt_upload)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}
