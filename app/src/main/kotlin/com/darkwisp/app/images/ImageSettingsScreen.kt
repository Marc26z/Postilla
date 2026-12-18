package com.darkwisp.app.images

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import com.darkwisp.app.BuildConfig
import com.darkwisp.app.R
import com.darkwisp.app.ui.component.PostillaSettingsTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImageSettingsScreen(back: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val settings by PublicImages.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var used by remember { mutableStateOf<Long?>(null) }
    var maximum by remember { mutableLongStateOf(0L) }
    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf("") }
    fun save(value: ImageSettings) {
        PublicImages.save(context, value)
    }
    suspend fun refresh() {
        val values = withContext(Dispatchers.IO) {
            val cache = SingletonImageLoader.get(context).diskCache
            (cache?.size ?: 0L) to (cache?.maxSize ?: 0L)
        }
        used = values.first
        maximum = values.second
        if (BuildConfig.BUILD_TYPE == "staging") snapshot = with(ImageTraffic) {
            val average = elapsed.get() / samples.get().coerceAtLeast(1L)
            listOf(
                "RAM / Disk / Miss    ${ram.get()} / ${disk.get()} / ${misses.get()}",
                "HTTP / If-* / 304    ${calls.get()} / ${conditional.get()} / ${unchanged.get()}",
                "HTTP 200 ↓    ${downloads.get()} · ${Formatter.formatShortFileSize(context, bytes.get())}",
                "Avatar    ${reused.get()} / ${avatars.get()}",
                "∅ / Decode    ${failures.get()} / ${decodeErrors.get()}",
                "⇉    ${flights.joined.get()}     Ø    $average ms"
            ).joinToString("\n")
        }
    }
    LaunchedEffect(Unit) {
        try { refresh() } catch (_: java.io.IOException) { failed = true }
    }
    BackHandler(onBack = back)
    Scaffold(topBar = {
        TopAppBar(
            title = { PostillaSettingsTitle(stringResource(R.string.image_settings), Icons.Outlined.Image) },
            navigationIcon = {
                IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
                }
            }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.image_storage), style = MaterialTheme.typography.titleMedium)
            used?.let {
                Text("%.1f MB / %d MB".format(it.toDouble() / MIB, maximum / MIB),
                    style = MaterialTheme.typography.headlineSmall)
                LinearProgressIndicator(
                    progress = { (it.toFloat() / maximum.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(stringResource(R.string.image_quality), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.selectableGroup()) {
                listOf(R.string.image_smart, R.string.image_save, R.string.image_high).forEachIndexed { i, id ->
                    val option = Quality.entries[i]
                    ImageChoice(stringResource(id), settings.quality == option) { save(settings.copy(quality = option)) }
                }
            }
            Text(stringResource(R.string.image_hint), style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text(stringResource(R.string.image_limit), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.selectableGroup()) {
                listOf(256, 512, 1024, 2048).forEach {
                    ImageChoice(if (it < 1024) "$it MB" else "${it / 1024} GB", settings.limitMb == it) {
                        save(settings.copy(limitMb = it))
                    }
                }
            }
            Text(stringResource(R.string.image_restart), style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(
                value = settings.wifiOnly, role = Role.Switch,
                onValueChange = { save(settings.copy(wifiOnly = it)) }
            ), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.image_wifi), Modifier.weight(1f))
                Switch(checked = settings.wifiOnly, onCheckedChange = null)
            }
            OutlinedButton(onClick = { confirming = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.image_clear))
            }
            if (failed) Text(stringResource(R.string.image_read_error), color = MaterialTheme.colorScheme.error)
            if (BuildConfig.BUILD_TYPE == "staging") {
                HorizontalDivider()
                Text(stringResource(R.string.image_diagnostics), style = MaterialTheme.typography.titleMedium)
                Text(snapshot, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.image_legend), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.image_clear)) },
        text = { Text(stringResource(R.string.image_confirm)) },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(android.R.string.cancel)) } },
        confirmButton = {
            TextButton(onClick = {
                confirming = false
                busy = true
                scope.launch {
                    try {
                        PublicImages.clear(context)
                        refresh()
                        failed = false
                    } catch (_: java.io.IOException) { failed = true }
                    finally { busy = false }
                }
            }) { Text(stringResource(android.R.string.ok)) }
        }
    )
}

@Composable
private fun ImageChoice(label: String, selected: Boolean, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .selectable(selected, role = Role.RadioButton, onClick = action),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(14.dp))
        Text(label)
    }
}
