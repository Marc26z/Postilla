package com.darkwisp.app.performance

import android.content.ClipData
import android.content.ClipboardManager
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.darkwisp.app.R
import com.darkwisp.app.ui.component.PostillaSettingsTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OfflineNotice() {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(stringResource(R.string.perf_offline), Modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PerformanceScreen(back: () -> Unit, images: () -> Unit, relayHealth: () -> Unit, appearance: () -> Unit) {
    BackHandler(onBack = back)
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val selected by PerformanceMode.mode.collectAsState()
    var clips by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var report by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun refresh(clear: Boolean = false, reset: Boolean = false) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                error = false
                report = withContext(Dispatchers.IO) {
                    if (reset) PerformanceStats.reset()
                    PerformanceStats.report()
                }
                clips = withContext(Dispatchers.IO) {
                    PublicVideo.initialize(app)
                    if (clear) PublicVideo.clear()
                    PublicVideo.usage()
                }
            } catch (_: java.io.IOException) {
                error = true
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(selected) { refresh() }
    Scaffold(topBar = {
        TopAppBar(title = {
            PostillaSettingsTitle(stringResource(R.string.perf_title), Icons.Outlined.TrackChanges)
        }, navigationIcon = {
            IconButton(onClick = back) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.selectableGroup()) {
                listOf(R.string.image_smart, R.string.perf_save, R.string.perf_fast).forEachIndexed { i, label ->
                    val value = Mode.entries[i]
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(
                        selected == value, role = Role.RadioButton, enabled = !busy, onClick = {
                            scope.launch(Dispatchers.IO) { PerformanceMode.save(app, value) }
                        }), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected == value, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(label))
                    }
                }
            }
            Text(stringResource(R.string.perf_explain), style = MaterialTheme.typography.bodyMedium)
            listOf(R.string.image_settings to images, R.string.drawer_interface to appearance,
                R.string.drawer_relay_health to relayHealth).forEach { (label, action) ->
                OutlinedButton(onClick = action, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
            }
            clips?.let { (used, limit) ->
                HorizontalDivider()
                Text(stringResource(R.string.perf_clips), style = MaterialTheme.typography.titleMedium)
                Text(Formatter.formatShortFileSize(app, used) + " / " + Formatter.formatShortFileSize(app, limit))
                OutlinedButton(onClick = { confirm = true }, enabled = used > 0 && !busy) {
                    Text(stringResource(R.string.perf_clear))
                }
            }
            if (error) Text(stringResource(R.string.image_read_error), color = MaterialTheme.colorScheme.error)
            if (PerformanceStats.preview) {
                HorizontalDivider()
                Text(stringResource(R.string.perf_local), style = MaterialTheme.typography.titleMedium)
                Text(report, style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.perf_legend), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { refresh() }, enabled = !busy) { Text(stringResource(R.string.perf_refresh)) }
                OutlinedButton(onClick = {
                    app.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Postilla", report))
                }, enabled = report.isNotEmpty() && !busy) { Text(stringResource(android.R.string.copy)) }
                TextButton(onClick = { refresh(reset = true) }, enabled = !busy) { Text(stringResource(R.string.perf_reset)) }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.perf_clear)) },
        text = { Text(stringResource(R.string.perf_confirm)) },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(android.R.string.cancel)) } },
        confirmButton = { TextButton(onClick = { confirm = false; refresh(clear = true) }) { Text(stringResource(android.R.string.ok)) } })
}
