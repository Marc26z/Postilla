package com.darkwisp.app

import android.content.Context
import androidx.core.view.doOnPreDraw
import com.darkwisp.app.performance.PerformanceMode
import com.darkwisp.app.performance.PerformanceStats
import com.darkwisp.app.performance.Mode
import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.darkwisp.app.repo.InterfacePreferences
import com.darkwisp.app.repo.PostillaUpdateManager
import com.darkwisp.app.repo.LocaleRepository
import com.darkwisp.app.relay.ConnectivityFlow
import com.darkwisp.app.ui.component.LocalMediaSettings
import com.darkwisp.app.ui.component.MediaSettings
import com.darkwisp.app.ui.component.PipController
import com.darkwisp.app.ui.component.PostillaUpdateBanner
import com.darkwisp.app.ui.theme.PostillaTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.os.Build
import android.provider.Settings
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

class MainActivity : FragmentActivity() {
    private val startupToken = Any()
    private var recoveryMode = false
    var deepLinkUri = mutableStateOf<String?>(null)
        private set
    var deepLinkFocusEventId = mutableStateOf<String?>(null)
        private set
    var deepLinkReferencedEventId = mutableStateOf<String?>(null)
        private set
    var deepLinkDmPeerPubkey = mutableStateOf<String?>(null)
        private set
    var deepLinkDmConversationKey = mutableStateOf<String?>(null)
        private set

    companion object {
        const val EXTRA_NOTIFICATION_TARGET_URI =
            "com.isolabellart.darkwispenhanced.extra.NOTIFICATION_TARGET_URI"
        const val EXTRA_NOTIFICATION_FOCUS_EVENT_ID =
            "com.isolabellart.darkwispenhanced.extra.NOTIFICATION_FOCUS_EVENT_ID"
        const val EXTRA_NOTIFICATION_REFERENCED_EVENT_ID =
            "com.isolabellart.darkwispenhanced.extra.NOTIFICATION_REFERENCED_EVENT_ID"
        const val EXTRA_NOTIFICATION_DM_PEER_PUBKEY =
            "com.isolabellart.darkwispenhanced.extra.NOTIFICATION_DM_PEER_PUBKEY"
        const val EXTRA_NOTIFICATION_DM_CONVERSATION_KEY =
            "com.isolabellart.darkwispenhanced.extra.NOTIFICATION_DM_CONVERSATION_KEY"
    }

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("wisp_settings", Context.MODE_PRIVATE)
        val language = prefs.getString("language", "system") ?: "system"
        super.attachBaseContext(LocaleRepository.wrapContext(newBase, language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        recoveryMode = SafeStartupGuard.shouldRecover(this)
        if (!recoveryMode) SafeStartupGuard.enterNormal(startupToken)
        // Recovery bypasses the previous navigation and composition state.
        super.onCreate(if (recoveryMode) null else savedInstanceState)
        if (recoveryMode) {
            showSafeStartupScreen()
            return
        }
        com.darkwisp.app.ui.component.NsecPasteGuard.setActivity(this)
        enableEdgeToEdge()
        deepLinkUri.value = intent?.getStringExtra(EXTRA_NOTIFICATION_TARGET_URI)
            ?: intent?.data?.toString()
        deepLinkFocusEventId.value = intent?.getStringExtra(EXTRA_NOTIFICATION_FOCUS_EVENT_ID)
        deepLinkReferencedEventId.value = intent?.getStringExtra(EXTRA_NOTIFICATION_REFERENCED_EVENT_ID)
        deepLinkDmPeerPubkey.value = intent?.getStringExtra(EXTRA_NOTIFICATION_DM_PEER_PUBKEY)
        deepLinkDmConversationKey.value = intent?.getStringExtra(EXTRA_NOTIFICATION_DM_CONVERSATION_KEY)
        if (PerformanceStats.preview) window.decorView.doOnPreDraw { PerformanceStats.drawn() }
        setContent {
            val updateOffer by PostillaUpdateManager.availableUpdate.collectAsState()
            var updateDownloading by remember { mutableStateOf(false) }
            val updateScope = rememberCoroutineScope()
            val lifecycleOwner = LocalLifecycleOwner.current

            // Restore a previously verified offer immediately, then query GitHub
            // every time the app moves into the foreground. The manager serializes
            // overlapping checks and forceCheck bypasses the 24-hour background interval.
            LaunchedEffect(Unit) {
                PostillaUpdateManager.refreshVisibleUpdate(this@MainActivity)
            }

            DisposableEffect(lifecycleOwner) {
                val updateCheckObserver = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_START) {
                        updateScope.launch {
                            PostillaUpdateManager.checkIfDue(this@MainActivity, forceCheck = true)
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(updateCheckObserver)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(updateCheckObserver)
                }
            }

            val prefs = remember { getSharedPreferences("wisp_settings", Context.MODE_PRIVATE) }
            val interfacePrefs = remember { InterfacePreferences(this@MainActivity) }
            var wifiAvailable by remember {
                mutableStateOf(ConnectivityFlow.isWifiConnected(this@MainActivity))
            }
            var offline by remember { mutableStateOf(false) }
            val mode by PerformanceMode.mode.collectAsState()
            val limited by PerformanceMode.restricted.collectAsState()
            val foreground by PerformanceMode.foreground.collectAsState()
            DisposableEffect(Unit) {
                val monitor = object : android.content.BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) = PerformanceMode.refresh(context)
                }
                androidx.core.content.ContextCompat.registerReceiver(
                    this@MainActivity, monitor, android.content.IntentFilter().apply {
                        addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                        addAction(android.net.ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED)
                    }, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
                )
                onDispose { unregisterReceiver(monitor) }
            }
            var cellularAvailable by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                ConnectivityFlow.observe(this@MainActivity).collect {
                    // Inspect Android's active default network, not merely any available
                    // Wi-Fi/cellular transport reported by NetworkCallback.
                    offline = it is com.darkwisp.app.relay.ConnectivityStatus.Off
                    PerformanceStats.offline = offline
                    wifiAvailable = ConnectivityFlow.isWifiConnected(this@MainActivity)
                    cellularAvailable = ConnectivityFlow.isCellularConnected(this@MainActivity)
                }
            }
            var isDarkTheme by rememberSaveable { mutableStateOf(prefs.getBoolean("dark_theme", true)) }
            var isLargeText by remember { mutableStateOf(interfacePrefs.isLargeText()) }
            var mediaSettings by remember {
                mutableStateOf(MediaSettings(
                    autoLoadMedia = interfacePrefs.isAutoLoadMedia(),
                    videoAutoPlay = interfacePrefs.isVideoAutoPlay(),
                    mediaLayoutStyle = interfacePrefs.getMediaLayoutStyle(),
                    allowCellularAutoLoad = interfacePrefs.isCellularMediaAutoLoadEnabled()
                ))
            }

            DisposableEffect(prefs) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == "media_auto_load_cellular" || key == "auto_load_media" ||
                        key == "video_auto_play" || key == "media_layout_style"
                    ) {
                        mediaSettings = MediaSettings(
                            autoLoadMedia = interfacePrefs.isAutoLoadMedia(),
                            videoAutoPlay = interfacePrefs.isVideoAutoPlay(),
                            mediaLayoutStyle = interfacePrefs.getMediaLayoutStyle(),
                            allowCellularAutoLoad = interfacePrefs.isCellularMediaAutoLoadEnabled()
                        )
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }

            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            val pipActive by PipController.pipState.collectAsState()
            val imageSettings by com.darkwisp.app.images.PublicImages.settings.collectAsState()
            val saveData = imageSettings.quality == com.darkwisp.app.images.Quality.SAVE || mode == Mode.SAVE
            val effectiveMediaSettings = mediaSettings.copy(
                autoLoadMedia = !saveData && mediaSettings.autoLoadMedia &&
                    (wifiAvailable || (cellularAvailable && mediaSettings.allowCellularAutoLoad)),
                videoAutoPlay = !saveData && !limited && foreground && mediaSettings.videoAutoPlay && wifiAvailable && pipActive == null
            )

            PostillaTheme(isDarkTheme = isDarkTheme, isLargeText = isLargeText) {
                CompositionLocalProvider(LocalMediaSettings provides effectiveMediaSettings) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (offline) com.darkwisp.app.performance.OfflineNotice()
                        updateOffer?.let { offer ->
                            PostillaUpdateBanner(
                                versionName = offer.versionName,
                                releaseNotes = offer.releaseNotes,
                                isDownloading = updateDownloading,
                                onLater = { PostillaUpdateManager.remindLater(this@MainActivity) },
                                onUpdateNow = {
                                    if (offer.previewOnly) {
                                        Toast.makeText(this@MainActivity, R.string.postilla_update_preview_only, Toast.LENGTH_LONG).show()
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                        !packageManager.canRequestPackageInstalls()
                                    ) {
                                        startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                Uri.parse("package:$packageName")
                                            )
                                        )
                                        Toast.makeText(this@MainActivity, R.string.postilla_update_allow_install, Toast.LENGTH_LONG).show()
                                    } else if (!updateDownloading) {
                                        updateScope.launch {
                                            updateDownloading = true
                                            try {
                                                PostillaUpdateManager.downloadAndLaunchInstaller(this@MainActivity, offer)
                                            } catch (error: Exception) {
                                                Toast.makeText(this@MainActivity, R.string.postilla_update_failed, Toast.LENGTH_LONG).show()
                                            } finally {
                                                updateDownloading = false
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            WispNavHost(
                        deepLinkUri = deepLinkUri.value,
                        deepLinkFocusEventId = deepLinkFocusEventId.value,
                        deepLinkReferencedEventId = deepLinkReferencedEventId.value,
                        deepLinkDmPeerPubkey = deepLinkDmPeerPubkey.value,
                        deepLinkDmConversationKey = deepLinkDmConversationKey.value,
                        onDeepLinkConsumed = {
                            deepLinkUri.value = null
                            deepLinkFocusEventId.value = null
                            deepLinkReferencedEventId.value = null
                            deepLinkDmPeerPubkey.value = null
                            deepLinkDmConversationKey.value = null
                        },
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = {
                            isDarkTheme = !isDarkTheme
                            prefs.edit().putBoolean("dark_theme", isDarkTheme).apply()
                        },
                        isLargeText = isLargeText,
                        onInterfaceChanged = {
                            isLargeText = interfacePrefs.isLargeText()
                            mediaSettings = MediaSettings(
                                autoLoadMedia = interfacePrefs.isAutoLoadMedia(),
                                videoAutoPlay = interfacePrefs.isVideoAutoPlay(),
                                mediaLayoutStyle = interfacePrefs.getMediaLayoutStyle(),
                                allowCellularAutoLoad = interfacePrefs.isCellularMediaAutoLoadEnabled()
                            )
                        }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        PerformanceMode.foreground.value = true
        if (!recoveryMode) PerformanceMode.refresh(this)
        if (!recoveryMode) SafeStartupGuard.enterNormal(startupToken)
    }

    override fun onStop() {
        PerformanceMode.foreground.value = false
        SafeStartupGuard.leaveNormal(startupToken)
        super.onStop()
    }

    override fun onDestroy() {
        SafeStartupGuard.leaveNormal(startupToken)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (recoveryMode) return
        setIntent(intent)
        deepLinkUri.value = intent.getStringExtra(EXTRA_NOTIFICATION_TARGET_URI)
            ?: intent.data?.toString()
        deepLinkFocusEventId.value = intent.getStringExtra(EXTRA_NOTIFICATION_FOCUS_EVENT_ID)
        deepLinkReferencedEventId.value = intent.getStringExtra(EXTRA_NOTIFICATION_REFERENCED_EVENT_ID)
        deepLinkDmPeerPubkey.value = intent.getStringExtra(EXTRA_NOTIFICATION_DM_PEER_PUBKEY)
        deepLinkDmConversationKey.value = intent.getStringExtra(EXTRA_NOTIFICATION_DM_CONVERSATION_KEY)
    }
}
