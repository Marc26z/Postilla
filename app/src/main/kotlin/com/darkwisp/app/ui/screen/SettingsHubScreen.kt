package com.darkwisp.app.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.widget.Toast
import com.darkwisp.app.BuildConfig
import com.darkwisp.app.MainActivity
import com.darkwisp.app.SafeStartupGuard
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.darkwisp.app.R
import com.darkwisp.app.ui.component.PostillaSettingsTitle

private const val POSTILLA_PRIVACY_URL =
    "https://github.com/isolabellart/Postilla/blob/staging/postilla-v2.0.29-security-20261212/docs/PRIVACY.md"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHubScreen(
    onBack: () -> Unit,
    onInterface: () -> Unit,
    onTranslations: () -> Unit,
    onNotifications: () -> Unit,
    onRelays: () -> Unit,
    onMediaServers: () -> Unit,
    onMediaCenter: () -> Unit,
    onLivingMark: () -> Unit,
    onKeys: () -> Unit,
    onSafety: () -> Unit,
    onPow: () -> Unit,
    onSocialGraph: () -> Unit,
    onCustomEmojis: () -> Unit,
    onPaymentTargets: () -> Unit,
    onRelayHealth: () -> Unit,
    onConsole: () -> Unit
) {
    val performance = androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(false)
    }
    val images = androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(false)
    }
    if (images.value) {
        com.darkwisp.app.images.ImageSettingsScreen { images.value = false }
        return
    }
    if (performance.value) {
        com.darkwisp.app.performance.PerformanceScreen(
            back = { performance.value = false }, images = { images.value = true },
            relayHealth = onRelayHealth, appearance = onInterface
        )
        return
    }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    PostillaSettingsTitle(stringResource(R.string.drawer_settings), Icons.Outlined.Settings)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 88.dp)) {
            val entries = listOf(
                Triple(R.string.drawer_interface, Icons.Outlined.Tune, onInterface),
                Triple(R.string.perf_title, Icons.Outlined.TrackChanges, { performance.value = true }),
                Triple(R.string.image_settings, Icons.Outlined.Image, { images.value = true }),
                Triple(R.string.drawer_translations, Icons.Outlined.Translate, onTranslations),
                Triple(R.string.nav_notifications, Icons.Outlined.Notifications, onNotifications),
                Triple(R.string.drawer_relays, Icons.Outlined.WifiTethering, onRelays),
                Triple(R.string.drawer_media_servers, Icons.Outlined.Cloud, onMediaServers),
                Triple(R.string.drawer_media_center, Icons.Outlined.Cloud, onMediaCenter),
                Triple(R.string.living_mark_title, Icons.Outlined.EmojiEmotions, onLivingMark),
                Triple(R.string.drawer_keys, Icons.Outlined.Key, onKeys),
                Triple(R.string.drawer_safety, Icons.Outlined.Block, onSafety),
                Triple(R.string.drawer_proof_of_work, Icons.Outlined.Shield, onPow),
                Triple(R.string.drawer_social_graph, Icons.Outlined.Hub, onSocialGraph),
                Triple(R.string.drawer_custom_emojis, Icons.Outlined.EmojiEmotions, onCustomEmojis),
                Triple(R.string.drawer_payment_targets, Icons.Outlined.TrackChanges, onPaymentTargets),
                Triple(R.string.drawer_relay_health, Icons.Outlined.Router, onRelayHealth),
                Triple(R.string.drawer_console, Icons.Outlined.BugReport, onConsole),
                Triple(R.string.drawer_privacy_security, Icons.Outlined.Shield) {
                    uriHandler.openUri(POSTILLA_PRIVACY_URL)
                }
            )
            val visibleEntries = if (BuildConfig.BUILD_TYPE == "staging") entries + Triple(
                R.string.safe_start_test_title, Icons.Outlined.BugReport, {
                    if (SafeStartupGuard.requestPreviewTest(context)) {
                        context.startActivity(Intent(context, MainActivity::class.java)
                            .setAction(Intent.ACTION_MAIN)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    } else {
                        Toast.makeText(context, R.string.safe_start_retry_failed, Toast.LENGTH_LONG).show()
                    }
                }
            ) else entries
            visibleEntries.forEach { (labelRes, icon, action) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clickable(onClick = action)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = stringResource(labelRes),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
        }
    }
}
