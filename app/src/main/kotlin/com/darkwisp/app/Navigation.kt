package com.darkwisp.app

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import com.darkwisp.app.ui.screen.BroadcastStatusBar
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import com.darkwisp.app.nostr.Nip10
import com.darkwisp.app.nostr.Nip19
import com.darkwisp.app.nostr.hexToByteArray
import com.darkwisp.app.nostr.Nip23
import com.darkwisp.app.nostr.Nip51
import com.darkwisp.app.viewmodel.MarketplaceViewModel
import com.darkwisp.app.ui.screen.MarketplaceEditorScreen
import com.darkwisp.app.ui.screen.MarketplaceDetailScreen
import com.darkwisp.app.ui.screen.MarketplaceScreen
import com.darkwisp.app.nostr.Nip99
import com.darkwisp.app.nostr.Nip01EventOrder
import com.darkwisp.app.nostr.NostrUriData
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.nostr.DmProtocol
import com.darkwisp.app.nostr.ProfileData
import com.darkwisp.app.nostr.LocalSigner
import com.darkwisp.app.nostr.RemoteSigner
import com.darkwisp.app.nostr.SignerIntentBridge
import com.darkwisp.app.nostr.SignResult
import com.darkwisp.app.repo.SigningMode
import android.content.Context
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.darkwisp.app.ui.component.HapticHelper
import com.darkwisp.app.ui.component.NotifBlipSound
import com.darkwisp.app.ui.component.BottomTab
import com.darkwisp.app.ui.component.WispBottomBar
import com.darkwisp.app.ui.component.ZapDialog
import com.darkwisp.app.ui.component.pendingEmojiReactCallback
import com.darkwisp.app.ui.component.AuthApprovalDialog
import com.darkwisp.app.ui.screen.BlossomServersScreen
import com.darkwisp.app.ui.screen.MediaCenterScreen
import com.darkwisp.app.ui.screen.LivingMarkScreen
import com.darkwisp.app.ui.screen.AuthScreen
import com.darkwisp.app.ui.screen.SplashScreen
import com.darkwisp.app.ui.screen.SwipeTutorialScreen
import com.darkwisp.app.ui.screen.ComposeScreen
import com.darkwisp.app.ui.screen.ContactPickerScreen
import com.darkwisp.app.ui.screen.DmConversationScreen
import com.darkwisp.app.ui.screen.DmListScreen
import com.darkwisp.app.ui.screen.DraftsScreen
import com.darkwisp.app.ui.screen.FeedScreen
import com.darkwisp.app.ui.screen.ProfileEditScreen
import com.darkwisp.app.ui.screen.RelayScreen
import com.darkwisp.app.ui.screen.ThreadScreen
import com.darkwisp.app.ui.screen.NotificationsScreen
import com.darkwisp.app.ui.screen.SafetyScreen
import com.darkwisp.app.ui.screen.UserProfileScreen
import com.darkwisp.app.ui.screen.ConsoleScreen
import com.darkwisp.app.ui.screen.RelayHealthScreen
import com.darkwisp.app.ui.screen.CustomEmojiScreen
import com.darkwisp.app.ui.screen.PaymentTargetsScreen
import com.darkwisp.app.ui.screen.SearchScreen
import com.darkwisp.app.ui.screen.SocialGraphScreen
import com.darkwisp.app.ui.screen.BookmarkSetScreen
import com.darkwisp.app.ui.screen.ArticleScreen
import com.darkwisp.app.ui.screen.CurationSetScreen
import com.darkwisp.app.ui.screen.ArticleComposerScreen
import com.darkwisp.app.ui.screen.BookmarksScreen
import com.darkwisp.app.ui.screen.HashtagFeedScreen
import com.darkwisp.app.ui.screen.KeysScreen
import com.darkwisp.app.ui.screen.ListScreen
import com.darkwisp.app.ui.screen.LiveStreamScreen
import com.darkwisp.app.ui.screen.ExistingUserOnboardingScreen
import com.darkwisp.app.ui.screen.LoadingScreen
import com.darkwisp.app.ui.screen.ListsHubScreen
import com.darkwisp.app.ui.screen.InterfaceScreen
import com.darkwisp.app.ui.screen.SettingsHubScreen
import com.darkwisp.app.ui.screen.TranslationSettingsScreen
import com.darkwisp.app.ui.screen.NotificationSettingsScreen
import com.darkwisp.app.repo.NotificationServiceController
import com.darkwisp.app.ui.screen.PowSettingsScreen
import com.darkwisp.app.ui.screen.OnboardingScreen
import com.darkwisp.app.ui.component.AddNoteToListDialog
import com.darkwisp.app.ui.component.CrashReportDialog
import androidx.media3.exoplayer.ExoPlayer
import com.darkwisp.app.ui.component.FloatingAudioPlayer
import com.darkwisp.app.ui.component.FloatingVideoPlayer
import com.darkwisp.app.ui.component.PipController
import com.darkwisp.app.ui.component.FullScreenVideoPlayer
import com.darkwisp.app.ui.component.FullScreenVideoState
import com.darkwisp.app.ui.component.NsecPasteWarningOverlay
import com.darkwisp.app.ui.screen.OnboardingSuggestionsScreen
import com.darkwisp.app.ui.screen.OnboardingTopicsScreen
import com.darkwisp.app.ui.screen.OnboardingFirstPostScreen
import com.darkwisp.app.ui.screen.RelayDetailScreen
import com.darkwisp.app.ui.screen.WalletScreen
import com.darkwisp.app.viewmodel.BlossomServersViewModel
import com.darkwisp.app.viewmodel.ArticleViewModel
import com.darkwisp.app.viewmodel.ArticleComposerViewModel
import com.darkwisp.app.viewmodel.AuthViewModel
import com.darkwisp.app.viewmodel.ComposeViewModel
import com.darkwisp.app.viewmodel.DmConversationViewModel
import com.darkwisp.app.viewmodel.DmListViewModel
import com.darkwisp.app.viewmodel.FeedType
import com.darkwisp.app.viewmodel.FeedViewModel
import com.darkwisp.app.viewmodel.ProfileViewModel
import com.darkwisp.app.viewmodel.RelayViewModel
import com.darkwisp.app.viewmodel.ThreadViewModel
import com.darkwisp.app.viewmodel.UserProfileViewModel
import com.darkwisp.app.nostr.Nip88
import com.darkwisp.app.viewmodel.NotificationFilter
import com.darkwisp.app.viewmodel.NotificationsViewModel
import com.darkwisp.app.viewmodel.ConsoleViewModel
import com.darkwisp.app.viewmodel.RelayHealthViewModel
import com.darkwisp.app.viewmodel.DraftsViewModel
import com.darkwisp.app.viewmodel.SearchViewModel
import com.darkwisp.app.viewmodel.HashtagFeedViewModel
import com.darkwisp.app.viewmodel.OnboardingViewModel
import com.darkwisp.app.viewmodel.PowStatus
import com.darkwisp.app.viewmodel.SplashViewModel
import com.darkwisp.app.viewmodel.LiveStreamViewModel
import com.darkwisp.app.viewmodel.WalletViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

object Routes {
    const val SPLASH = "splash"
    const val AUTH = "auth"
    const val FEED = "feed"
    const val MARKETPLACE = "marketplace"
    const val MARKETPLACE_SELLER = "marketplace/seller/{pubkey}"
    const val MARKETPLACE_DETAIL = "marketplace/detail/{eventId}"
    const val MARKETPLACE_ADDRESS = "marketplace/address/{author}/{dTag}?relays={relays}&eventId={eventId}&kind={kind}"
    const val MARKETPLACE_EDITOR = "marketplace/edit?eventId={eventId}&author={author}&dTag={dTag}&kind={kind}"
    const val COMPOSE = "compose"
    const val ARTICLE_COMPOSER = "article_compose"
    const val RELAYS = "relays"
    const val PROFILE_EDIT = "profile/edit"
    const val USER_PROFILE = "profile/{pubkey}"
    const val THREAD = "thread/{eventId}?relays={relays}&focusId={focusId}"
    const val STORY_VIEW = "story_view/{eventId}"
    const val DM_LIST = "dms"
    const val DM_CONVERSATION = "dm/{pubkey}?prefill={prefill}&strictDm={strictDm}&protocol={protocol}"
    const val DM_CONVERSATION_GROUP = "dm/group/{conversationKey}"
    const val CONTACT_PICKER = "contact_picker?legacyDm={legacyDm}"
    const val GROUP_ROOM = "group_room/{encodedRelay}/{groupId}?scrollTo={scrollTo}&inviteCode={inviteCode}"
    const val GROUP_DETAIL = "group_detail/{encodedRelay}/{groupId}"
    const val COMMUNITIES = "communities"
    const val NOTIFICATIONS = "notifications"
    const val BLOSSOM_SERVERS = "blossom_servers"
    const val MEDIA_CENTER = "media_center"
    const val LIVING_MARK = "living_mark"
    const val WALLET = "wallet"
    const val SAFETY = "safety"
    const val SEARCH = "search"
    const val CONSOLE = "console"
    const val KEYS = "keys"
    const val LIST_DETAIL = "list/{pubkey}/{dTag}"
    const val LISTS_HUB = "lists"
    const val BOOKMARKS = "bookmarks"
    const val BOOKMARK_SET_DETAIL = "bookmark_set/{pubkey}/{dTag}"
    const val LOADING = "loading"
    const val ONBOARDING_PROFILE = "onboarding/profile"
    const val ONBOARDING_SUGGESTIONS = "onboarding/suggestions"
    const val ONBOARDING_TOPICS = "onboarding/topics"
    const val ONBOARDING_FIRST_POST = "onboarding/first-post"
    const val RELAY_DETAIL = "relay_detail/{relayUrl}"
    const val CUSTOM_EMOJIS = "custom_emojis"
    const val PAYMENT_TARGETS = "payment_targets"
    const val HASHTAG_FEED = "hashtag/{tag}"
    const val HASHTAG_SET_FEED = "hashtag_set/{name}/{tags}"
    const val EXISTING_USER_ONBOARDING = "onboarding/existing"
    const val DRAFTS = "drafts"
    const val SOCIAL_GRAPH = "social_graph"
    const val POW_SETTINGS = "pow_settings"
    const val SETTINGS = "settings"
    const val INTERFACE_SETTINGS = "interface_settings"
    const val TRANSLATION_SETTINGS = "translation_settings"
    const val NOTIFICATION_SETTINGS = "notification_settings"
    const val RELAY_HEALTH = "relay_health"
    const val ARTICLE = "article/{kind}/{author}/{dTag}"
    const val CURATION_SET = "curation/{author}/{dTag}?relayHints={relayHints}"
    const val LIVE_STREAM = "live_stream/{hostPubkey}/{dTag}?relayHint={relayHint}"
}

private fun curationSetRoute(author: String, dTag: String, relayHints: List<String>): String {
    val base = "curation/${android.net.Uri.encode(author)}/${android.net.Uri.encode(dTag)}"
    val safeHints = relayHints.map { it.trim() }
        .filter { it.startsWith("wss://") || it.startsWith("ws://") }
        .distinct()
    return if (safeHints.isEmpty()) base
    else "$base?relayHints=${android.net.Uri.encode(safeHints.joinToString(","))}"
}

private fun addressableContentRoute(kind: Int, author: String, dTag: String): String =
    if (kind == Nip51.KIND_CURATION_SET) {
        curationSetRoute(author, dTag, emptyList())
    } else {
        "article/$kind/$author/${java.net.URLEncoder.encode(dTag, "UTF-8")}"
    }

private fun marketplaceAddressRoute(event: NostrEvent): String {
    val base = "marketplace/address/${event.pubkey}/${android.net.Uri.encode(Nip99.dTag(event))}"
    val params = buildList {
        add("eventId=${android.net.Uri.encode(event.id)}")
        if (event.kind != Nip99.KIND_LISTING) add("kind=${event.kind}")
    }
    return "$base?${params.joinToString("&")}"
}

private fun marketplaceEditorRoute(event: NostrEvent): String = buildString {
    append("marketplace/edit?")
    append("eventId=${android.net.Uri.encode(event.id)}")
    append("&author=${android.net.Uri.encode(event.pubkey)}")
    append("&dTag=${android.net.Uri.encode(Nip99.dTag(event))}")
    append("&kind=${event.kind}")
}

/** Unknown profile counts as zappable — the zap send path surfaces the error. */
private fun zapRecipientHasLud16(
    feedViewModel: com.darkwisp.app.viewmodel.FeedViewModel,
    pubkey: String
): Boolean =
    feedViewModel.eventRepo.getProfileData(pubkey)?.let { !it.lud16.isNullOrBlank() } ?: true

/**
 * Map a decoded NIP-19 entity to a navigation route, or null if there is no
 * route for it (e.g. an addressable event whose kind we don't render).
 */
fun NostrUriData.toRoute(focusEventId: String? = null): String? = when (this) {
    is NostrUriData.ProfileRef -> "profile/$pubkey"
    is NostrUriData.NoteRef -> {
        val query = buildList {
            val safeRelays = relays.map { it.trim() }
                .filter { it.startsWith("wss://") || it.startsWith("ws://") }
                .distinct()
                .take(3)
            if (safeRelays.isNotEmpty()) {
                add("relays=${android.net.Uri.encode(safeRelays.joinToString(","))}")
            }
            focusEventId?.takeIf { it.matches(Regex("^[0-9a-fA-F]{64}$")) }?.let {
                add("focusId=${android.net.Uri.encode(it)}")
            }
        }.joinToString("&")
        "thread/$eventId${if (query.isNotEmpty()) "?$query" else ""}"
    }
    is NostrUriData.AddressRef ->
        when {
            Nip99.isMarketplaceKind(kind ?: -1) && author != null -> {
                val query = buildList {
                    if (relays.isNotEmpty()) add("relays=${android.net.Uri.encode(relays.joinToString(","))}")
                    if (kind != Nip99.KIND_LISTING) add("kind=$kind")
                }.joinToString("&")
                "marketplace/address/$author/${android.net.Uri.encode(dTag)}${if (query.isNotEmpty()) "?$query" else ""}"
            }
            (kind == Nip23.KIND_LONG_FORM || kind == com.darkwisp.app.nostr.CustomNip.KIND) && author != null ->
                "article/$kind/$author/${android.net.Uri.encode(dTag)}"
            else -> null
        }
}

@Composable
fun WispNavHost(
    deepLinkUri: String? = null,
    deepLinkFocusEventId: String? = null,
    deepLinkReferencedEventId: String? = null,
    deepLinkDmPeerPubkey: String? = null,
    deepLinkDmConversationKey: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    isLargeText: Boolean = false,
    onInterfaceChanged: () -> Unit = {}
) {
    val navController = rememberNavController()
    val storyReferenceScope = rememberCoroutineScope()
    val authViewModel: AuthViewModel = viewModel()
    val feedViewModel: FeedViewModel = viewModel()
    val marketplaceViewModel: MarketplaceViewModel = viewModel()
    val composeViewModel: ComposeViewModel = viewModel()
    val articleComposerViewModel: ArticleComposerViewModel = viewModel()
    val relayViewModel: RelayViewModel = viewModel()
    val profileViewModel: ProfileViewModel = viewModel()
    val dmListViewModel: DmListViewModel = viewModel()
    val groupListViewModel: com.darkwisp.app.viewmodel.GroupListViewModel = viewModel()
    val blossomServersViewModel: BlossomServersViewModel = viewModel()
    val appContext = LocalContext.current.applicationContext
    val walletViewModel: WalletViewModel = viewModel(
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return WalletViewModel(
                    feedViewModel.nwcRepo,
                    feedViewModel.sparkRepo,
                    feedViewModel.walletModeRepo,
                    feedViewModel.eventRepo,
                    feedViewModel.relayPool,
                    feedViewModel.keyRepo,
                    appContext.contentResolver,
                    paymentTargetRepo = feedViewModel.paymentTargetRepo,
                    getSigner = { feedViewModel.signer }
                ) as T
            }
        }
    )
    val notificationsViewModel: NotificationsViewModel = viewModel()
    val draftsViewModel: DraftsViewModel = viewModel()
    val searchViewModel: SearchViewModel = viewModel()
    val consoleViewModel: ConsoleViewModel = viewModel()
    val relayHealthViewModel: RelayHealthViewModel = viewModel()
    val onboardingViewModel: OnboardingViewModel = viewModel()
    val topicOnboardingViewModel: com.darkwisp.app.viewmodel.TopicOnboardingViewModel = viewModel()
    val splashViewModel: SplashViewModel = viewModel()

    relayViewModel.relayPool = feedViewModel.relayPool

    // On process death during anon mode, the ephemeral keypair is gone.
    // Clear the stale anon session flag so the app starts normally.
    LaunchedEffect(Unit) {
        if (feedViewModel.keyRepo.getAnonSessionPubkey() != null) {
            feedViewModel.keyRepo.clearAnonSession()
        }
    }

    // Unified signer — handles both LOCAL (nsec) and REMOTE (NIP-55) modes
    // Reactive: recomposes on login, logout, account switch, and anon mode toggle
    val context = LocalContext.current
    val signingMode by authViewModel.signingModeFlow.collectAsState()
    val npub by authViewModel.npub.collectAsState()
    val anonMode by feedViewModel.anonMode.collectAsState()
    val accountSwitching by feedViewModel.accountSwitching.collectAsState()
    val activeSigner = remember(signingMode, npub, anonMode) {
        if (anonMode != null) {
            LocalSigner(anonMode!!.keypair.privkey, anonMode!!.keypair.pubkey)
        } else when (signingMode) {
            SigningMode.REMOTE -> {
                val pubkey = authViewModel.keyRepo.getPubkeyHex() ?: ""
                val pkg = authViewModel.keyRepo.getSignerPackage() ?: ""
                RemoteSigner(pubkey, context.contentResolver, pkg)
            }
            SigningMode.LOCAL -> {
                authViewModel.keyRepo.getKeypair()?.let { LocalSigner(it.privkey, it.pubkey) }
            }
            SigningMode.READ_ONLY -> null
            null -> null
        }
    }

    val watchlistOwnerPubkey = feedViewModel.getUserPubkey()
    val marketplaceWatchlistPriceTracker = remember(watchlistOwnerPubkey) {
        com.darkwisp.app.repo.MarketplaceWatchlistPriceTracker(context.applicationContext, watchlistOwnerPubkey)
    }

    // Push signer into FeedViewModel when it becomes available
    LaunchedEffect(activeSigner, accountSwitching) {
        if (!accountSwitching) {
            if (activeSigner != null) feedViewModel.setSigner(activeSigner)
            else feedViewModel.clearSigner()
        }
    }

    // NIP-55 intent-based signing fallback — launches signer UI when ContentResolver fails
    val signerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val data = activityResult.data
            val signature = data?.getStringExtra("signature") ?: data?.getStringExtra("result") ?: ""
            val event = data?.getStringExtra("event")
            SignerIntentBridge.deliverResult(SignResult.Success(signature, event))
        } else {
            SignerIntentBridge.deliverResult(SignResult.Cancelled)
        }
    }

    val pendingSignRequest by SignerIntentBridge.pendingRequest.collectAsState()
    LaunchedEffect(pendingSignRequest) {
        pendingSignRequest?.let { request ->
            signerLauncher.launch(request.intent)
        }
    }

    var replyTarget by remember { mutableStateOf<NostrEvent?>(null) }
    var quoteTarget by remember { mutableStateOf<NostrEvent?>(null) }
    var scrollToTopTrigger by remember { mutableStateOf(0) }
    var addToListEventId by remember { mutableStateOf<String?>(null) }

    // Multi-account state
    val accounts by authViewModel.accountsFlow.collectAsState()
    var groupListInitKey by rememberSaveable { mutableStateOf(0) }

    val onSwitchAccount: (String) -> Unit = { pubkeyHex ->
        if (anonMode != null) feedViewModel.exitAnonMode()
        val started = feedViewModel.beginAccountSwitch(
            beforeKeySwap = {
                groupListViewModel.reset()
                walletViewModel.suspendForAccountSwitch()
            },
            swapKey = { authViewModel.switchAccount(pubkeyHex) }
        ) {
            relayViewModel.reload()
            blossomServersViewModel.reload()
            composeViewModel.reloadBlossomRepo()
            walletViewModel.refreshState()
        }
        if (started) {
            groupListInitKey++
            // initRelays() is called by the LOADING composable's LaunchedEffect
            navController.navigate(Routes.LOADING) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    val onAddAccount: () -> Unit = {
        if (anonMode != null) feedViewModel.exitAnonMode()
        authViewModel.previousAccountPubkey = authViewModel.keyRepo.getPubkeyHex()
        authViewModel.isAddingAccount = true
        feedViewModel.beginAccountSwitch(
            beforeKeySwap = {
                groupListViewModel.reset()
                walletViewModel.suspendForAccountSwitch()
            },
            swapKey = {}
        ) {
            navController.navigate(Routes.SPLASH) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    val onEnterAnonMode: () -> Unit = {
        feedViewModel.enterAnonMode()
        feedViewModel.resetForAnonSwitch()
        navController.navigate(Routes.LOADING) {
            popUpTo(0) { inclusive = true }
        }
    }

    val onExitAnonMode: () -> Unit = {
        feedViewModel.exitAnonMode()
        feedViewModel.resetForAccountSwitch()
        feedViewModel.reloadForNewAccount()
        navController.navigate(Routes.LOADING) {
            popUpTo(0) { inclusive = true }
        }
    }

    val startDestination = rememberSaveable {
        when {
            !authViewModel.isLoggedIn -> Routes.SPLASH
            !authViewModel.keyRepo.isOnboardingComplete() -> Routes.ONBOARDING_PROFILE
            else -> Routes.LOADING
        }
    }

    // Initialize relays when logged in and onboarding is complete
    if (authViewModel.isLoggedIn && startDestination == Routes.LOADING) {
        LaunchedEffect(Unit) {
            feedViewModel.initRelays()
        }
    }

    // App lifecycle observer — handles relay pause/resume regardless of which screen is active.
    // Previously lived in FeedScreen's DisposableEffect, which meant pauses/resumes on
    // Notifications, DMs, or any other screen were silently ignored.
    val activity = LocalContext.current as ComponentActivity
    DisposableEffect(activity) {
        var pausedAt = 0L
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    pausedAt = System.currentTimeMillis()
                    feedViewModel.onAppPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (pausedAt > 0L) {
                        val pausedMs = System.currentTimeMillis() - pausedAt
                        pausedAt = 0L
                        feedViewModel.onAppResume(pausedMs)
                    }
                }
                else -> {}
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    // Initialize compose viewmodel with shared repos
    LaunchedEffect(Unit) {
        composeViewModel.init(
            feedViewModel.profileRepo,
            feedViewModel.contactRepo,
            feedViewModel.relayPool,
            feedViewModel.eventRepo,
            feedViewModel.eventPersistence,
            feedViewModel.dmRepo,
            feedViewModel.relayListRepo
        )
    }

    // Initialize DM list viewmodel with shared repo
    LaunchedEffect(Unit) {
        dmListViewModel.init(
            feedViewModel.dmRepo, feedViewModel.muteRepo, feedViewModel.eventRepo,
            feedViewModel.notifRepo, feedViewModel.storyRepo
        )
    }

    // Initialize group list viewmodel with shared repo; key changes on account switch to re-init
    LaunchedEffect(groupListInitKey, npub) {
        feedViewModel.awaitAccountSwitch()
        if (feedViewModel.accountSwitching.value || npub == null || authViewModel.isAddingAccount) return@LaunchedEffect
        groupListViewModel.reset()
        feedViewModel.onGroupReconnect = { groupListViewModel.resubscribeNotifiedGroups() }
        groupListViewModel.init(feedViewModel.groupRepo, feedViewModel.relayPool, feedViewModel.eventRepo,
            feedViewModel.notifRepo, feedViewModel.getUserPubkey())
    }


    // Keep the native background notification service aligned with the active
    // account and its NIP-29 group notification subscriptions.
    val notifiedNip29GroupState by feedViewModel.groupRepo.notifiedGroups.collectAsState()
    LaunchedEffect(npub, groupListInitKey, notifiedNip29GroupState) {
        feedViewModel.awaitAccountSwitch()
        if (!authViewModel.isLoggedIn) {
            NotificationServiceController.stop(context)
            return@LaunchedEffect
        }
        val activePubkey = feedViewModel.getUserPubkey() ?: return@LaunchedEffect
        val readRelays = feedViewModel.relayListRepo.getReadRelays(activePubkey)
            ?: feedViewModel.getRelayUrls()
        val dmRelays = feedViewModel.relayListRepo.getDmRelays(activePubkey).orEmpty()
        NotificationServiceController.updateAccountSources(
            context,
            activePubkey,
            readRelays,
            dmRelays,
            feedViewModel.groupRepo.getNotifiedGroupKeys()
        )
    }

    // Initialize notifications viewmodel with shared repos
    LaunchedEffect(Unit) {
        notificationsViewModel.init(
            feedViewModel.notifRepo, feedViewModel.eventRepo, feedViewModel.contactRepo,
            feedViewModel.dmRepo, feedViewModel.relayPool, feedViewModel.relayListRepo,
            feedViewModel.powPrefs, feedViewModel.profileRepo, feedViewModel.eventPersistence
        )
    }

    // Resolve NIP-19 targets while preserving the optional reply that should be focused.
    // Notification reactions also carry the referenced event id: fetch it first so
    // reactions to Stories open the Story viewer instead of a normal thread.
    var deepLinkRoute by remember(
        deepLinkUri,
        deepLinkFocusEventId,
        deepLinkReferencedEventId,
        deepLinkDmPeerPubkey,
        deepLinkDmConversationKey
    ) { mutableStateOf<String?>(null) }
    LaunchedEffect(
        deepLinkUri,
        deepLinkFocusEventId,
        deepLinkReferencedEventId,
        deepLinkDmPeerPubkey,
        deepLinkDmConversationKey
    ) {
        if (deepLinkUri == Nip17Recovery.INBOX_TARGET) {
            deepLinkRoute = Routes.DM_LIST
            return@LaunchedEffect
        }
        val dmPeer = deepLinkDmPeerPubkey
            ?.lowercase()
            ?.takeIf { it.matches(Regex("^[0-9a-f]{64}$")) }
        if (dmPeer != null) {
            deepLinkRoute = "dm/$dmPeer?protocol=nip17"
            return@LaunchedEffect
        }

        val dmGroupParticipants = deepLinkDmConversationKey
            ?.split(",")
            ?.map { it.lowercase() }
            ?.takeIf { participants ->
                participants.size >= 3 &&
                    participants.distinct().size == participants.size &&
                    participants.all { it.matches(Regex("^[0-9a-f]{64}$")) }
            }
        if (dmGroupParticipants != null) {
            deepLinkRoute = "dm/group/" + dmGroupParticipants.sorted().joinToString("~")
            return@LaunchedEffect
        }

        val uri = deepLinkUri
        if (uri == null) {
            deepLinkRoute = null
            return@LaunchedEffect
        }
        val target = Nip19.decodeNostrUri(uri)
        if (target == null) {
            deepLinkRoute = null
            return@LaunchedEffect
        }

        val referencedId = deepLinkReferencedEventId
            ?.lowercase()
            ?.takeIf { it.matches(Regex("^[0-9a-f]{64}$")) }
        val referencedEvent = if (referencedId != null) {
            // Wait until the initial relay load has completed before requesting a missing
            // reference; otherwise a cold-start notification can spend its timeout offline.
            feedViewModel.loadingScreenComplete.first { it }
            feedViewModel.eventRepo.getEvent(referencedId) ?: run {
                val relayHints = (target as? NostrUriData.NoteRef)?.relays.orEmpty()
                feedViewModel.eventRepo.requestQuotedEvent(referencedId, relayHints)
                withTimeoutOrNull(12_000L) {
                    feedViewModel.eventRepo.observeEvent(referencedId).first { it != null }
                }
            }
        } else null

        deepLinkRoute = if (
            referencedId != null &&
            referencedEvent?.let { com.darkwisp.app.nostr.Stories.isStoryEvent(it) } == true
        ) {
            "story_view/${android.net.Uri.encode(referencedId)}"
        } else {
            target.toRoute(deepLinkFocusEventId)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var feedChromeVisible by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(currentRoute) {
        if (currentRoute != Routes.FEED) feedChromeVisible = true
    }

    // The normal feed already subscribes to NIP-99 kinds. Do not start a
    // global Marketplace query every time Home resumes (or reset the user's tab).
    LaunchedEffect(currentRoute) {
        if (currentRoute != Routes.MARKETPLACE && currentRoute != Routes.MARKETPLACE_SELLER) {
            marketplaceViewModel.stopLoading()
        }
    }

    val nonAppRoutes = setOf(Routes.SPLASH, Routes.AUTH, Routes.LOADING, Routes.ONBOARDING_PROFILE, Routes.ONBOARDING_SUGGESTIONS, Routes.ONBOARDING_TOPICS, Routes.ONBOARDING_FIRST_POST, Routes.EXISTING_USER_ONBOARDING)
    val hideBottomBarRoutes = nonAppRoutes + Routes.LIVING_MARK + Routes.WALLET + Routes.DM_CONVERSATION + Routes.DM_CONVERSATION_GROUP + Routes.CONTACT_PICKER + Routes.GROUP_ROOM + Routes.GROUP_DETAIL + Routes.LIVE_STREAM + Routes.THREAD
    val socialGraphDiscoveryState by feedViewModel.extendedNetworkRepo.discoveryState.collectAsState()
    val socialGraphComputing = currentRoute == Routes.SOCIAL_GRAPH && (
        socialGraphDiscoveryState is com.darkwisp.app.repo.DiscoveryState.FetchingFollowLists ||
        socialGraphDiscoveryState is com.darkwisp.app.repo.DiscoveryState.BuildingGraph ||
        socialGraphDiscoveryState is com.darkwisp.app.repo.DiscoveryState.ComputingNetwork ||
        socialGraphDiscoveryState is com.darkwisp.app.repo.DiscoveryState.Filtering ||
        socialGraphDiscoveryState is com.darkwisp.app.repo.DiscoveryState.FetchingRelayLists)
    val showBottomBar by remember(currentRoute, socialGraphComputing) {
        derivedStateOf { currentRoute != null && currentRoute !in hideBottomBarRoutes && !socialGraphComputing }
    }

    // After process death, Navigation restores the last screen but the ViewModel
    // is fresh (no relay connections, empty feed). Redirect to LOADING to re-fetch.
    val loadingComplete by feedViewModel.loadingScreenComplete.collectAsState()
    if (currentRoute != null && currentRoute !in nonAppRoutes && !loadingComplete) {
        LaunchedEffect(Unit) {
            feedViewModel.initRelays()
            navController.navigate(Routes.LOADING) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    // Keep notification links pending until authentication and initial relay loading
    // are complete. This handles both cold launches and taps while Postilla is open.
    LaunchedEffect(deepLinkRoute, currentRoute, loadingComplete, authViewModel.isLoggedIn) {
        val route = deepLinkRoute ?: return@LaunchedEffect
        if (!authViewModel.isLoggedIn || !loadingComplete) return@LaunchedEffect
        if (currentRoute == null || currentRoute in nonAppRoutes) return@LaunchedEffect
        onDeepLinkConsumed()
        navController.navigate(route) { launchSingleTop = true }
    }

    val newNoteCount by feedViewModel.newNoteCount.collectAsState()
    val hasUnreadDms by dmListViewModel.hasUnreadDms.collectAsState()
    val hasUnreadNotifications by notificationsViewModel.hasUnread.collectAsState()

    var isZapAnimating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        notificationsViewModel.zapReceived.collect {
            isZapAnimating = true
            kotlinx.coroutines.delay(900)
            isZapAnimating = false
        }
    }

    var isReplyAnimating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        notificationsViewModel.replyReceived.collect {
            if (NotificationFilter.REPLIES in notificationsViewModel.enabledTypes.value) {
                isReplyAnimating = true
                kotlinx.coroutines.delay(1000)
                isReplyAnimating = false
            }
        }
    }

    val notifPrefs = remember { context.getSharedPreferences("wisp_settings", Context.MODE_PRIVATE) }
    var notifSoundEnabled by rememberSaveable { mutableStateOf(notifPrefs.getBoolean("notif_sound_enabled", true)) }
    val notifBlipSound = remember { NotifBlipSound(context) }
    DisposableEffect(Unit) {
        onDispose { notifBlipSound.release() }
    }
    LaunchedEffect(Unit) {
        HapticHelper.init(context)
        HapticHelper.setEnabled(feedViewModel.interfacePrefs.isHapticFeedbackEnabled())
    }
    val currentNotifSoundEnabled by rememberUpdatedState(notifSoundEnabled)
    LaunchedEffect(Unit) {
        notificationsViewModel.notifReceived.collect { kind ->
            if (!currentNotifSoundEnabled) return@collect
            val enabled = notificationsViewModel.enabledTypes.value
            val filter = when (kind) {
                7 -> NotificationFilter.REACTIONS
                6, 16 -> NotificationFilter.REPOSTS
                1 -> NotificationFilter.MENTIONS
                Nip88.KIND_POLL_RESPONSE -> NotificationFilter.VOTES
                else -> null
            }
            if (filter == null || filter in enabled) {
                notifBlipSound.play()
                HapticHelper.blip()
            }
        }
    }
    LaunchedEffect(Unit) {
        notificationsViewModel.zapReceived.collect {
            if (currentNotifSoundEnabled && NotificationFilter.ZAPS in notificationsViewModel.enabledTypes.value) {
                HapticHelper.zapBuzz()
            }
        }
    }
    LaunchedEffect(Unit) {
        notificationsViewModel.replyReceived.collect {
            if (currentNotifSoundEnabled && NotificationFilter.REPLIES in notificationsViewModel.enabledTypes.value) {
                HapticHelper.pulse()
            }
        }
    }
    LaunchedEffect(Unit) {
        notificationsViewModel.dmReceived.collect {
            if (NotificationFilter.DMS in notificationsViewModel.enabledTypes.value) {
                isReplyAnimating = true
                kotlinx.coroutines.delay(1000)
                isReplyAnimating = false
            }
            if (currentNotifSoundEnabled && NotificationFilter.DMS in notificationsViewModel.enabledTypes.value) {
                HapticHelper.pulse()
            }
        }
    }
    // Background decryption of pending DM gift wraps (remote signer mode)
    val pendingDmCount by dmListViewModel.pendingDecryptCount.collectAsState()
    LaunchedEffect(pendingDmCount, activeSigner) {
        if (pendingDmCount > 0) {
            activeSigner?.let { dmListViewModel.decryptPending(it) }
        }
    }
    LaunchedEffect(Unit) {
        feedViewModel.reactionSent.collect { HapticHelper.blip() }
    }
    LaunchedEffect(Unit) {
        feedViewModel.zapSuccess.collect { HapticHelper.zapBuzz() }
    }
    LaunchedEffect(Unit) {
        var fired = false
        feedViewModel.relayPool.broadcastState.collect { state ->
            if (state != null && state.accepted > 0 && !fired) {
                fired = true
                HapticHelper.pulse()
            } else if (state == null) {
                fired = false
            }
        }
    }

    var lastInboxRefreshElapsedMs by rememberSaveable { mutableLongStateOf(0L) }
    fun refreshInboxSubscriptionsIfStale() {
        val now = SystemClock.elapsedRealtime()
        // Inbox subscriptions already stay live in the background; avoid re-sending the
        // same REQs every time the user bounces between top-level tabs.
        if (now - lastInboxRefreshElapsedMs < 30_000L) return
        lastInboxRefreshElapsedMs = now
        feedViewModel.refreshDmsAndNotifications()
    }

    // Crash report dialog — check on launch if a crash log exists.
    // Keep the local copy until at least one relay confirms the NIP-17 gift wrap.
    var showCrashDialog by remember { mutableStateOf(CrashHandler.hasCrashLog(context)) }
    var crashReportSending by remember { mutableStateOf(false) }
    var crashReportSendFailed by remember { mutableStateOf(false) }
    if (showCrashDialog) {
        val crashLog = remember { CrashHandler.getCrashLog(context) }
        CrashReportDialog(
            crashLog = crashLog,
            isSending = crashReportSending,
            sendError = if (crashReportSendFailed) context.getString(R.string.crash_report_send_failed) else null,
            onSend = {
                if (!crashReportSending) {
                    crashReportSending = true
                    crashReportSendFailed = false
                    kotlinx.coroutines.MainScope().launch {
                        val confirmed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            CrashHandler.sendCrashDm(authViewModel.keyRepo, feedViewModel.relayPool, crashLog)
                        }
                        crashReportSending = false
                        if (confirmed) {
                            CrashHandler.clearCrashLog(context)
                            showCrashDialog = false
                        } else {
                            crashReportSendFailed = true
                        }
                    }
                }
            },
            onDismiss = {
                if (!crashReportSending) {
                    showCrashDialog = false
                    CrashHandler.clearCrashLog(context)
                }
            }
        )
    }

    // Add Note to List dialog — shared across all screens
    if (addToListEventId != null) {
        val ownSets by feedViewModel.bookmarkSetRepo.ownSets.collectAsState()
        val bookmarkedIds by feedViewModel.bookmarkRepo.bookmarkedIds.collectAsState()
        AddNoteToListDialog(
            eventId = addToListEventId!!,
            bookmarkSets = ownSets,
            isBookmarked = addToListEventId!! in bookmarkedIds,
            onToggleBookmark = { eventId -> feedViewModel.toggleBookmark(eventId) },
            onAddToSet = { dTag, eventId -> feedViewModel.addNoteToBookmarkSet(dTag, eventId) },
            onRemoveFromSet = { dTag, eventId -> feedViewModel.removeNoteFromBookmarkSet(dTag, eventId) },
            onCreateSet = { name -> feedViewModel.createBookmarkSet(name) },
            onDismiss = { addToListEventId = null }
        )
    }

    // NIP-42 AUTH approval dialog — shown when a tier-2 relay (DM delivery or joined chat relay)
    // requests authentication so the user can decide whether to reveal their pubkey.
    val pendingAuth by feedViewModel.relayPool.pendingAuthRequest.collectAsState()
    pendingAuth?.let { request ->
        AuthApprovalDialog(
            relayUrl = request.relayUrl,
            onAllow = { feedViewModel.relayPool.approveAuth(request) },
            onDeny = { feedViewModel.relayPool.denyAuth(request) }
        )
    }

    // On non-FEED app screens: pop the back stack, falling back to FEED if empty.
    // On FEED: let the system handle back (minimizes the app).
    val isAppRoute = currentRoute != null && currentRoute !in nonAppRoutes
    BackHandler(enabled = isAppRoute && currentRoute != Routes.FEED) {
        val popped = navController.popBackStack()
        if (!popped) {
            navController.navigate(Routes.FEED) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Zero-height Scaffold slot: the real bottom chrome is placed over the
            // destination so scrolling content remains visible through its translucent surface.
            Column(
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(0, 0) {
                        placeable.place(0, -placeable.height)
                    }
                }
            ) {
                FloatingAudioPlayer()
                AnimatedVisibility(visible = showBottomBar && (currentRoute != Routes.FEED || feedChromeVisible)) {
                    WispBottomBar(
                        currentRoute = currentRoute,
                        hasUnreadHome = newNoteCount > 0,
                        hasUnreadMessages = hasUnreadDms,
                        hasUnreadNotifications = hasUnreadNotifications,
                        isZapAnimating = isZapAnimating,
                        isReplyAnimating = isReplyAnimating,
                        notifSoundEnabled = notifSoundEnabled,
                        hiddenTabs = if (anonMode != null) setOf(BottomTab.WALLET) else emptySet(),
                        onTabSelected = { tab ->
                            if (currentRoute == tab.route) {
                                scrollToTopTrigger++
                            } else {
                                if (tab == BottomTab.WALLET) walletViewModel.navigateHome()
                                navController.navigate(tab.route) {
                                    popUpTo(Routes.FEED) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { _ ->

    // Destinations now occupy the full viewport beneath the floating bottom chrome.
    val broadcastState by feedViewModel.relayPool.broadcastState.collectAsState()
    val powStatus by feedViewModel.powManager.status.collectAsState()
    var pipFullScreenVideoUrl by remember { mutableStateOf<String?>(null) }
    var pipFullScreenStartPosition by remember { mutableLongStateOf(0L) }
    var pipFullScreenPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var pipFullScreenAspectRatio by remember { mutableStateOf(16f / 9f) }

    // Every destination draws edge-to-edge beneath the same floating translucent bar.
    // Screen-level scroll and composer insets remain responsible for keeping controls reachable.
    Box(modifier = Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(Routes.SPLASH) {
            SplashScreen(
                viewModel = splashViewModel,
                onSignUp = {
                    if (authViewModel.signUp()) {
                        navController.navigate(Routes.ONBOARDING_PROFILE) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    }
                },
                onLogIn = {
                    navController.navigate(Routes.AUTH)
                },
                onToggleTor = { feedViewModel.setTorEnabled(it) },
                onCancel = if (authViewModel.isAddingAccount) {
                    {
                        val prev = authViewModel.previousAccountPubkey
                        authViewModel.isAddingAccount = false
                        authViewModel.previousAccountPubkey = null
                        if (anonMode != null) feedViewModel.exitAnonMode()
                        if (prev != null) onSwitchAccount(prev)
                    }
                } else null
            )
        }

        composable(Routes.AUTH) {
            AuthScreen(
                viewModel = authViewModel,
                showSignUp = false,
                onCancel = if (authViewModel.isAddingAccount) {
                    {
                        val previous = authViewModel.previousAccountPubkey
                        authViewModel.isAddingAccount = false
                        authViewModel.previousAccountPubkey = null
                        if (anonMode != null) feedViewModel.exitAnonMode()
                        if (previous != null) onSwitchAccount(previous) else navController.popBackStack()
                    }
                } else null,
                onAuthenticated = { isNewAccount ->
                    val wasAddingAccount = authViewModel.isAddingAccount
                    authViewModel.isAddingAccount = false

                    if (isNewAccount) {
                        // New key generation always goes through full onboarding
                        navController.navigate(Routes.ONBOARDING_PROFILE)
                    } else if (wasAddingAccount && authViewModel.keyRepo.isOnboardingComplete()) {
                        // Adding an existing account that already completed onboarding — skip straight to loading
                        feedViewModel.reloadForNewAccount()
                        relayViewModel.reload()
                        blossomServersViewModel.reload()
                        composeViewModel.reloadBlossomRepo()
                        feedViewModel.initRelays()
                        walletViewModel.refreshState()
                        navController.navigate(Routes.LOADING) {
                            popUpTo(Routes.AUTH) { inclusive = true }
                        }
                    } else if (authViewModel.keyRepo.isReadOnly()) {
                        feedViewModel.reloadForNewAccount()
                        relayViewModel.reload()
                        feedViewModel.initRelays()
                        authViewModel.keyRepo.markOnboardingComplete()
                        navController.navigate(Routes.LOADING) {
                            popUpTo(Routes.AUTH) { inclusive = true }
                        }
                    } else {
                        feedViewModel.reloadForNewAccount()
                        relayViewModel.reload()
                        blossomServersViewModel.reload()
                        composeViewModel.reloadBlossomRepo()
                        // Start relay connections immediately so TCP/TLS handshakes
                        // run in parallel with the onboarding welcome animation
                        feedViewModel.initRelays()
                        walletViewModel.refreshState()
                        authViewModel.keyRepo.markOnboardingComplete()
                        navController.navigate(Routes.EXISTING_USER_ONBOARDING) {
                            popUpTo(Routes.AUTH) { inclusive = true }
                        }
                    }
                },
                onToggleTor = { feedViewModel.setTorEnabled(it) }
            )
        }

        composable(Routes.LOADING) {
            // Ensure relays are initialized whenever the loading screen is shown —
            // covers both initial cold start and account switches (where initRelays()
            // is not called eagerly so old relay connections fully close first).
            // On account switch this awaits the off-main repo re-key started by
            // onSwitchAccount, so startup runs against the new account's state.
            LaunchedEffect(Unit) {
                feedViewModel.awaitAccountSwitch()
                feedViewModel.initRelays()
            }
            LoadingScreen(
                viewModel = feedViewModel,
                onReady = {
                    val target = deepLinkRoute
                    if (target != null) {
                        onDeepLinkConsumed()
                        // Navigate to Feed first (as backstack root), then to the deep link target
                        navController.navigate(Routes.FEED) {
                            popUpTo(Routes.LOADING) { inclusive = true }
                        }
                        navController.navigate(target)
                    } else {
                        navController.navigate(Routes.FEED) {
                            popUpTo(Routes.LOADING) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable("swipe_tutorial") {
            SwipeTutorialScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.EXISTING_USER_ONBOARDING) {
            ExistingUserOnboardingScreen(
                feedViewModel = feedViewModel,
                onReady = {
                    navController.navigate(Routes.FEED) {
                        popUpTo(Routes.EXISTING_USER_ONBOARDING) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.FEED) {
            LaunchedEffect(loadingComplete) {
                if (loadingComplete && !feedViewModel.interfacePrefs.isSwipeTutorialShown()) {
                    feedViewModel.interfacePrefs.setSwipeTutorialShown(true)
                    navController.navigate("swipe_tutorial") { launchSingleTop = true }
                }
            }
            val storyShareDmViewModel: DmConversationViewModel = viewModel()
            FeedScreen(
                viewModel = feedViewModel,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                scrollToTopTrigger = scrollToTopTrigger,
                onCompose = {
                    replyTarget = null
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onRepost = { event ->
                    feedViewModel.sendRepost(event)
                },
                onQuote = { event ->
                    quoteTarget = event
                    replyTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onRelays = {
                    navController.navigate(Routes.RELAYS)
                },
                onProfileEdit = {
                    val pubkey = feedViewModel.getUserPubkey()
                    if (pubkey != null) {
                        navController.navigate("profile/$pubkey")
                    }
                },
                onProfileClick = { pubkey ->
                    navController.navigate("profile/$pubkey")
                },
                onMyStorefront = {
                    feedViewModel.getUserPubkey()?.let { pubkey ->
                        navController.navigate("marketplace/seller/$pubkey")
                    }
                },
                onMarketplaceWatchlist = {
                    feedViewModel.getUserPubkey()?.let { pubkey ->
                        navController.navigate("bookmark_set/$pubkey/dark-wisp-marketplace-watchlist")
                    }
                },
                onCommunities = { navController.navigate(Routes.COMMUNITIES) },
                marketplaceWatchlistPriceTracker = marketplaceWatchlistPriceTracker,
                onListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                onDms = {
                    navController.navigate(Routes.DM_LIST)
                },
                onSendStoryDm = { recipientPubkey, message ->
                    storyShareDmViewModel.sendOneOffNip17(
                        recipientPubkey = recipientPubkey,
                        message = message,
                        dmRepository = feedViewModel.dmRepo,
                        relayListRepository = feedViewModel.relayListRepo,
                        relayPool = feedViewModel.relayPool,
                        powPreferences = feedViewModel.powPrefs,
                        myPubkeyHex = feedViewModel.getUserPubkey(),
                        signer = activeSigner
                    )
                },
                onReact = { event, emoji ->
                    feedViewModel.toggleReaction(event, emoji)
                },
                onNoteClick = { event ->
                    navController.navigate("thread/${event.id}")
                },
                onQuotedNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onScanResult = { route ->
                    navController.navigate(route)
                },
                onEnterAnonMode = onEnterAnonMode,
                onExitAnonMode = onExitAnonMode,
                accounts = accounts,
                onSwitchAccount = onSwitchAccount,
                onAddAccount = onAddAccount,
                onMoveAccount = { pubkeyHex, offset -> authViewModel.moveAccount(pubkeyHex, offset) },
                hasEmbeddedWallet = walletViewModel.walletMode.collectAsState().value == com.darkwisp.app.repo.WalletMode.SPARK,
                // Mini-wallet widget state (wisp-ios #474). The balance is
                // null whenever it's unknown so the stripe shows "…" rather
                // than a bogus "0".
                walletConfigured = walletViewModel.walletMode.collectAsState().value != com.darkwisp.app.repo.WalletMode.NONE,
                walletBalanceMsats = (walletViewModel.walletState.collectAsState().value as? com.darkwisp.app.viewmodel.WalletState.Connected)?.balanceMsats,
                onWalletRefresh = { walletViewModel.refreshState() },
                onLogout = {
                    var hasRemaining = false
                    feedViewModel.beginAccountSwitch(
                        beforeKeySwap = {
                            groupListViewModel.reset()
                            walletViewModel.suspendForAccountSwitch()
                            walletViewModel.nwcRepo.clearConnection()
                            walletViewModel.sparkRepo.clearMnemonic()
                            walletViewModel.walletModeRepo.setMode(com.darkwisp.app.repo.WalletMode.NONE)
                        },
                        swapKey = { hasRemaining = authViewModel.logOut() },
                        clearPersisted = true
                    ) {
                    groupListInitKey++
                    if (hasRemaining) {
                        // logOut() already switched to the first remaining account
                        feedViewModel.reloadForNewAccount()
                        relayViewModel.reload()
                        blossomServersViewModel.reload()
                        composeViewModel.reloadBlossomRepo()
                        walletViewModel.refreshState()
                        // initRelays() triggered by LOADING composable LaunchedEffect
                        navController.navigate(Routes.LOADING) {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        // Full logout — reset UI preferences and refresh in-memory theme state
                        com.darkwisp.app.repo.InterfacePreferences(context).reset()
                        onInterfaceChanged()
                        navController.navigate(Routes.SPLASH) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                    }
                },
                onMediaServers = {
                    navController.navigate(Routes.BLOSSOM_SERVERS)
                },
                onWallet = {
                    navController.navigate(Routes.WALLET)
                },
                onLists = {
                    navController.navigate(Routes.LISTS_HUB)
                },
                onDrafts = {
                    navController.navigate(Routes.DRAFTS)
                },
                onSafety = {
                    navController.navigate(Routes.SAFETY)
                },
                onSearch = {
                    navController.navigate(Routes.SEARCH) {
                        popUpTo(Routes.FEED) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onSocialGraph = {
                    navController.navigate(Routes.SOCIAL_GRAPH)
                },
                onCustomEmojis = {
                    navController.navigate(Routes.CUSTOM_EMOJIS)
                },
                onPaymentTargets = {
                    navController.navigate(Routes.PAYMENT_TARGETS)
                },
                onConsole = {
                    navController.navigate(Routes.CONSOLE)
                },
                onRelayHealth = {
                    navController.navigate(Routes.RELAY_HEALTH)
                },
                onKeys = {
                    navController.navigate(Routes.KEYS)
                },
                onPowSettings = {
                    navController.navigate(Routes.POW_SETTINGS)
                },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onInterfaceSettings = {
                    navController.navigate(Routes.INTERFACE_SETTINGS)
                },
                onFeedChromeVisibilityChanged = { feedChromeVisible = it },
                onAddToList = { eventId -> addToListEventId = eventId },
                onRelayDetail = { url ->
                    navController.navigate("relay_detail/${java.net.URLEncoder.encode(url, "UTF-8")}")
                },
                onHashtagClick = { tag ->
                    navController.navigate("hashtag/${java.net.URLEncoder.encode(tag, "UTF-8")}")
                },
                onViewSetFeed = { set ->
                    val encodedName = java.net.URLEncoder.encode(set.name, "UTF-8")
                    val encodedTags = java.net.URLEncoder.encode(set.hashtags.joinToString(","), "UTF-8")
                    navController.navigate("hashtag_set/$encodedName/$encodedTags")
                },
                onArticleClick = { kind, author, dTag ->
                    navController.navigate(addressableContentRoute(kind, author, dTag))
                },
                onCurationClick = { author, dTag, relayHints ->
                    navController.navigate(curationSetRoute(author, dTag, relayHints))
                },
                onGroupRoom = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                onLiveStreamClick = { hostPubkey, dTag, relayHint ->
                    val route = buildString {
                        append("live_stream/$hostPubkey/${android.net.Uri.encode(dTag)}")
                        if (relayHint != null) append("?relayHint=${android.net.Uri.encode(relayHint)}")
                    }
                    navController.navigate(route)
                },
                fetchGroupPreview = { relayUrl, groupId ->
                    groupListViewModel.fetchGroupPreview(relayUrl, groupId)
                }
            )
        }


        composable(Routes.MARKETPLACE) {
            val followedPubkeys = feedViewModel.contactRepo.getFollowList().map { it.pubkey }
            MarketplaceScreen(
                viewModel = marketplaceViewModel,
                relayPool = feedViewModel.relayPool,
                eventRepository = feedViewModel.eventRepo,
                relayListRepository = feedViewModel.relayListRepo,
                followedPubkeys = followedPubkeys,
                userPubkey = feedViewModel.getUserPubkey(),
                onBack = { navController.popBackStack() },
                onOpenListing = { event ->
                    // Preview events may live only in MarketplaceViewModel's cache.
                    // Hydrate the shared repository before entering detail/editor routes.
                    feedViewModel.eventRepo.cacheEvent(event)
                    navController.navigate(marketplaceAddressRoute(event))
                },
                onCreateListing = { navController.navigate("marketplace/edit") }
            )
        }

        composable(
            Routes.MARKETPLACE_SELLER,
            arguments = listOf(navArgument("pubkey") { type = NavType.StringType })
        ) { backStackEntry ->
            val sellerPubkey = backStackEntry.arguments?.getString("pubkey") ?: return@composable
            val sellerProfileVersion by feedViewModel.eventRepo.profileVersion.collectAsState(initial = 0)
            val sellerProfile = remember(sellerPubkey, sellerProfileVersion) { feedViewModel.eventRepo.getProfileData(sellerPubkey) }
            LaunchedEffect(sellerPubkey) { feedViewModel.eventRepo.requestProfileIfMissing(sellerPubkey) }
            MarketplaceScreen(
                viewModel = marketplaceViewModel,
                relayPool = feedViewModel.relayPool,
                eventRepository = feedViewModel.eventRepo,
                relayListRepository = feedViewModel.relayListRepo,
                followedPubkeys = feedViewModel.contactRepo.getFollowList().map { it.pubkey },
                userPubkey = feedViewModel.getUserPubkey(),
                onBack = { navController.popBackStack() },
                onOpenListing = { event ->
                    // Preview events may live only in MarketplaceViewModel's cache.
                    // Hydrate the shared repository before entering detail/editor routes.
                    feedViewModel.eventRepo.cacheEvent(event)
                    navController.navigate(marketplaceAddressRoute(event))
                },
                onCreateListing = { navController.navigate("marketplace/edit") },
                sellerPubkey = sellerPubkey,
                sellerName = sellerProfile?.displayString,
                canCreateListing = sellerPubkey == feedViewModel.getUserPubkey()
            )
        }

        composable(
            Routes.MARKETPLACE_DETAIL,
            arguments = listOf(navArgument("eventId") { type = NavType.StringType })
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId") ?: return@composable
            val event by feedViewModel.eventRepo
                .observeEvent(eventId)
                .collectAsState(initial = feedViewModel.eventRepo.peekEvent(eventId))
            val viewerPubkey = feedViewModel.getUserPubkey()
            val addressableEventFlow = remember(event?.kind, event?.pubkey, event?.let(Nip99::dTag)) {
                event?.takeIf { Nip99.isMarketplaceKind(it.kind) }?.let { listing ->
                    feedViewModel.eventRepo.observeAddressableEvent(listing.kind, listing.pubkey, Nip99.dTag(listing))
                } ?: kotlinx.coroutines.flow.flowOf(null)
            }
            val latestAddressableEvent by addressableEventFlow.collectAsState(initial = event)
            val latestListing = latestAddressableEvent ?: event
            val hiddenFromViewer = event?.let {
                !Nip99.isVisibleToViewer(it, viewerPubkey) ||
                    (Nip99.isMarketplaceKind(it.kind) && latestListing != null &&
                        !Nip99.isVisibleToViewer(latestListing, viewerPubkey))
            } == true
            LaunchedEffect(eventId) {
                if (feedViewModel.eventRepo.peekEvent(eventId) == null) {
                    feedViewModel.eventRepo.requestQuotedEvent(eventId)
                }
            }
            LaunchedEffect(event?.kind, event?.pubkey, event?.let(Nip99::dTag)) {
                event?.takeIf { Nip99.isMarketplaceKind(it.kind) }?.let { listing ->
                    feedViewModel.eventRepo.requestAddressableEvent(
                        listing.kind, listing.pubkey, Nip99.dTag(listing)
                    )
                }
            }
            if (hiddenFromViewer) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.marketplace_hidden_unavailable))
                    androidx.compose.material3.Button(onClick = { navController.popBackStack() }) {
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.cd_back))
                    }
                }
            } else if (event == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            } else {
                val listing = event!!
                val marketplaceSpamClassifier by feedViewModel.nspamClassifierState.collectAsState()
                MarketplaceDetailScreen(
                    event = listing,
                    userPubkey = feedViewModel.getUserPubkey(),
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { pubkey -> navController.navigate("profile/$pubkey") },
                    onBookmarkSetChanged = { bookmarkEvent ->
                        feedViewModel.bookmarkSetRepo.setOwner(bookmarkEvent.pubkey)
                        feedViewModel.bookmarkSetRepo.updateFromEvent(bookmarkEvent)
                    },
                    bookmarkSetRepository = feedViewModel.bookmarkSetRepo,
                    onEdit = { navController.navigate(marketplaceEditorRoute(listing)) },
                    onContactSeller = { message ->
                        val listingAddress = Nip19.naddrEncode(
                            dTag = Nip99.dTag(listing),
                            authorHex = listing.pubkey,
                            kind = event!!.kind
                        )
                        val messageWithReference = message.trim() + "\n\nnostr:" + listingAddress
                        val encodedMessage = android.net.Uri.encode(messageWithReference)
                        navController.navigate("dm/${listing.pubkey}?prefill=${encodedMessage}&strictDm=true")
                    },
                    eventRepository = feedViewModel.eventRepo,
                    relayPool = feedViewModel.relayPool,
                    signer = activeSigner,
                    onReact = { feedViewModel.sendReaction(listing) },
                    onZap = { amount, msg, anonymous, isPrivate ->
                        feedViewModel.sendZap(listing, amount, msg, anonymous, isPrivate, eventATag = Nip99.addressTag(listing))
                    },
                    isWalletConnected = feedViewModel.activeWalletProvider.hasConnection(),
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    recipientHasLud16 = zapRecipientHasLud16(feedViewModel, listing.pubkey),
                    profileLookup = { feedViewModel.profileRepo.get(it) },
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    translationRepository = feedViewModel.translationRepo,
                    spamClassifier = marketplaceSpamClassifier,
                    spamAuthorCache = feedViewModel.spamAuthorCache,
                    safetyPrefs = feedViewModel.safetyPrefs,
                    contactRepo = feedViewModel.contactRepo,
                    powPrefs = feedViewModel.powPrefs,
                    interfacePrefs = feedViewModel.interfacePrefs,
                    onReactComment = { comment -> feedViewModel.sendReaction(comment) },
                    onBoostListing = { listingReference ->
                        replyTarget = null
                        quoteTarget = null
                        navController.navigate("${Routes.COMPOSE}?prefillContent=${android.net.Uri.encode(listingReference)}")
                    }
                )
            }
        }

        composable(
            Routes.MARKETPLACE_ADDRESS,
            arguments = listOf(
                navArgument("author") { type = NavType.StringType },
                navArgument("dTag") { type = NavType.StringType },
                navArgument("eventId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("kind") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("relays") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val author = backStackEntry.arguments?.getString("author") ?: return@composable
            val dTag = backStackEntry.arguments?.getString("dTag") ?: return@composable
            val fallbackEventId = backStackEntry.arguments?.getString("eventId")
            val listingKind = backStackEntry.arguments?.getString("kind")?.toIntOrNull()
                ?.takeIf(Nip99::isMarketplaceKind) ?: Nip99.KIND_LISTING
            val relayHints = backStackEntry.arguments?.getString("relays")
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.startsWith("wss://") }
                ?: emptyList()
            val cachedFallbackEvent = Nip01EventOrder.newest(
                listOfNotNull(
                    fallbackEventId?.let { feedViewModel.eventRepo.getEvent(it) },
                    feedViewModel.eventRepo.findAddressableEvent(listingKind, author, dTag)
                ).filter { candidate ->
                    candidate.kind == listingKind &&
                        candidate.pubkey == author &&
                        Nip99.dTag(candidate) == dTag
                }
            )
            val addressableEvent by feedViewModel.eventRepo
                .observeAddressableEvent(listingKind, author, dTag)
                .collectAsState(initial = cachedFallbackEvent)
            // Keep the exact cached revision for withdrawn listings, but never let an
            // older address-index snapshot replace a newer event selected by its ID.
            val candidateEvent = Nip01EventOrder.newest(
                listOfNotNull(cachedFallbackEvent, addressableEvent).filter { candidate ->
                    candidate.kind == listingKind &&
                        candidate.pubkey == author &&
                        Nip99.dTag(candidate) == dTag
                }
            )
            val viewerPubkey = feedViewModel.getUserPubkey()
            val event = candidateEvent?.takeIf { Nip99.isVisibleToViewer(it, viewerPubkey) }
            val hiddenFromViewer = candidateEvent != null && event == null
            var detailLookupTimedOut by remember(listingKind, author, dTag) { mutableStateOf(false) }
            var detailRetryNonce by remember(listingKind, author, dTag) { mutableLongStateOf(0L) }
            LaunchedEffect(listingKind, author, dTag, relayHints, fallbackEventId, detailRetryNonce, viewerPubkey, hiddenFromViewer) {
                detailLookupTimedOut = false
                if (event != null || hiddenFromViewer) return@LaunchedEffect
                val resolved = withTimeoutOrNull(15_000L) {
                    val addressRequest = launch {
                        feedViewModel.eventRepo.requestAddressableEvent(
                            listingKind, author, dTag, relayHints
                        )
                    }
                    val idRequest = fallbackEventId?.let { eventId ->
                        launch { feedViewModel.eventRepo.requestQuotedEvent(eventId) }
                    }
                    try {
                        snapshotFlow { addressableEvent }.first { candidate ->
                            candidate != null &&
                                candidate.kind == listingKind &&
                                candidate.pubkey == author &&
                                Nip99.dTag(candidate) == dTag
                        }
                    } finally {
                        addressRequest.cancel()
                        idRequest?.cancel()
                    }
                }
                detailLookupTimedOut = resolved == null
            }
            if (hiddenFromViewer) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.marketplace_hidden_unavailable))
                    androidx.compose.material3.Button(onClick = { navController.popBackStack() }) {
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.cd_back))
                    }
                }
            } else if (event == null && detailLookupTimedOut) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    androidx.compose.material3.Text(
                        androidx.compose.ui.res.stringResource(R.string.marketplace_naddr_not_found)
                    )
                    androidx.compose.material3.Button(onClick = { detailRetryNonce++ }) {
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.retry))
                    }
                }
            } else if (event == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            } else {
                val marketplaceSpamClassifier by feedViewModel.nspamClassifierState.collectAsState()
                MarketplaceDetailScreen(
                    event = event!!,
                    userPubkey = feedViewModel.getUserPubkey(),
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { pubkey -> navController.navigate("profile/$pubkey") },
                    onBookmarkSetChanged = { bookmarkEvent ->
                        feedViewModel.bookmarkSetRepo.setOwner(bookmarkEvent.pubkey)
                        feedViewModel.bookmarkSetRepo.updateFromEvent(bookmarkEvent)
                    },
                    bookmarkSetRepository = feedViewModel.bookmarkSetRepo,
                    onEdit = { navController.navigate(marketplaceEditorRoute(event!!)) },
                    onContactSeller = { message ->
                        val listingAddress = Nip19.naddrEncode(
                            dTag = Nip99.dTag(event!!),
                            authorHex = event!!.pubkey,
                            kind = event!!.kind
                        )
                        val messageWithReference = message.trim() + "\n\nnostr:" + listingAddress
                        val encodedMessage = android.net.Uri.encode(messageWithReference)
                        navController.navigate("dm/${event!!.pubkey}?prefill=${encodedMessage}&strictDm=true")
                    },
                    eventRepository = feedViewModel.eventRepo,
                    relayPool = feedViewModel.relayPool,
                    signer = activeSigner,
                    onReact = { feedViewModel.sendReaction(event!!) },
                    onZap = { amount, msg, anonymous, isPrivate ->
                        feedViewModel.sendZap(event!!, amount, msg, anonymous, isPrivate, eventATag = Nip99.addressTag(event!!))
                    },
                    isWalletConnected = feedViewModel.activeWalletProvider.hasConnection(),
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    recipientHasLud16 = zapRecipientHasLud16(feedViewModel, event!!.pubkey),
                    profileLookup = { feedViewModel.profileRepo.get(it) },
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    translationRepository = feedViewModel.translationRepo,
                    spamClassifier = marketplaceSpamClassifier,
                    spamAuthorCache = feedViewModel.spamAuthorCache,
                    safetyPrefs = feedViewModel.safetyPrefs,
                    contactRepo = feedViewModel.contactRepo,
                    powPrefs = feedViewModel.powPrefs,
                    interfacePrefs = feedViewModel.interfacePrefs,
                    onReactComment = { comment -> feedViewModel.sendReaction(comment) },
                    onBoostListing = { listingReference ->
                        replyTarget = null
                        quoteTarget = null
                        navController.navigate("${Routes.COMPOSE}?prefillContent=${android.net.Uri.encode(listingReference)}")
                    }
                )
            }
        }

        composable(
            Routes.MARKETPLACE_EDITOR,
            arguments = listOf(
                navArgument("eventId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("author") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("dTag") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("kind") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId")
            val editorAuthor = backStackEntry.arguments?.getString("author")
            val editorDTag = backStackEntry.arguments?.getString("dTag")
            val editorKind = backStackEntry.arguments?.getString("kind")
                ?.toIntOrNull()?.takeIf(Nip99::isMarketplaceKind)
            val hasAddressLookup = editorKind != null &&
                !editorAuthor.isNullOrBlank() && !editorDTag.isNullOrBlank()
            val hasExistingTarget = eventId != null || hasAddressLookup

            val eventByIdFlow = remember(eventId) {
                eventId?.let { feedViewModel.eventRepo.observeEvent(it) }
                    ?: kotlinx.coroutines.flow.flowOf(null)
            }
            val eventById by eventByIdFlow.collectAsState(
                initial = eventId?.let { feedViewModel.eventRepo.peekEvent(it) }
            )
            val cachedAddressEvent = remember(editorKind, editorAuthor, editorDTag) {
                if (hasAddressLookup) {
                    feedViewModel.eventRepo.findAddressableEvent(
                        editorKind!!, editorAuthor!!, editorDTag!!
                    )
                } else null
            }
            val eventByAddressFlow = remember(editorKind, editorAuthor, editorDTag) {
                if (hasAddressLookup) {
                    feedViewModel.eventRepo.observeAddressableEvent(
                        editorKind!!, editorAuthor!!, editorDTag!!
                    )
                } else {
                    kotlinx.coroutines.flow.flowOf(null)
                }
            }
            val eventByAddress by eventByAddressFlow.collectAsState(initial = cachedAddressEvent)
            val existingEvent by remember(
                eventId, editorKind, editorAuthor, editorDTag,
                eventById, eventByAddress, cachedAddressEvent
            ) {
                derivedStateOf {
                    Nip01EventOrder.newest(
                        listOfNotNull(eventById, eventByAddress, cachedAddressEvent).filter { candidate ->
                            if (hasAddressLookup) {
                                candidate.kind == editorKind &&
                                    candidate.pubkey == editorAuthor &&
                                    Nip99.dTag(candidate) == editorDTag
                            } else {
                                candidate.id == eventId
                            }
                        }
                    )
                }
            }

            var editorLookupTimedOut by remember(eventId, editorAuthor, editorDTag, editorKind) {
                mutableStateOf(false)
            }
            var editorRetryNonce by remember(eventId, editorAuthor, editorDTag, editorKind) {
                mutableLongStateOf(0L)
            }
            LaunchedEffect(eventId, editorAuthor, editorDTag, editorKind, editorRetryNonce) {
                editorLookupTimedOut = false
                if (!hasExistingTarget || existingEvent != null) return@LaunchedEffect
                val resolved = withTimeoutOrNull(15_000L) {
                    val addressRequest = if (hasAddressLookup) {
                        launch {
                            feedViewModel.eventRepo.requestAddressableEvent(
                                editorKind!!, editorAuthor!!, editorDTag!!
                            )
                        }
                    } else null
                    val idRequest = eventId?.let { requestedId ->
                        launch { feedViewModel.eventRepo.requestQuotedEvent(requestedId) }
                    }
                    try {
                        snapshotFlow { existingEvent }.first { it != null }
                    } finally {
                        addressRequest?.cancel()
                        idRequest?.cancel()
                    }
                }
                editorLookupTimedOut = resolved == null
            }
            if (hasExistingTarget && existingEvent == null) {
                if (editorLookupTimedOut) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        androidx.compose.material3.Text(
                            androidx.compose.ui.res.stringResource(R.string.marketplace_naddr_not_found)
                        )
                        androidx.compose.material3.Button(onClick = { editorRetryNonce++ }) {
                            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.retry))
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
            } else {
                MarketplaceEditorScreen(
                    existingEvent = existingEvent,
                userPubkey = feedViewModel.getUserPubkey(),
                signer = activeSigner,
                relayPool = feedViewModel.relayPool,
                eventRepository = feedViewModel.eventRepo,
                onBack = { navController.popBackStack() },
                onPublished = { event ->
                    existingEvent?.takeIf { it.kind == Nip99.KIND_LEGACY_PRODUCT }?.let { oldListing ->
                        marketplaceViewModel.removeByExactAddress(
                            oldListing.kind,
                            oldListing.pubkey,
                            Nip99.dTag(oldListing)
                        )
                    }
                    marketplaceViewModel.addOrUpdate(event)

                    // The editor is opened on top of the source screen. After editing,
                    // remove both the editor and its stale detail destination before
                    // opening the newly published revision. Otherwise Back reveals the
                    // editor again, followed by the obsolete detail revision.
                    navController.popBackStack() // Remove MarketplaceEditorScreen.
                    if (existingEvent != null) {
                        navController.popBackStack() // Replace the detail screen being edited.
                    }

                    navController.navigate(
                        marketplaceAddressRoute(event)
                    ) {
                        launchSingleTop = true
                    }
                },
                onWithdrawn = {
                    existingEvent?.let {
                        marketplaceViewModel.removeByAddress(it.pubkey, Nip99.dTag(it))
                    }
                    if (!navController.popBackStack(Routes.MARKETPLACE, inclusive = false)) {
                        navController.navigate(Routes.MARKETPLACE) {
                            launchSingleTop = true
                        }
                    }
                }
                )
            }
        }

        composable(
            route = "${Routes.COMPOSE}?prefillContent={prefillContent}",
            arguments = listOf(
                navArgument("prefillContent") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val initialComposeContent = backStackEntry.arguments?.getString("prefillContent")
            val routeComposeViewModel = if (initialComposeContent != null) {
                viewModel<com.darkwisp.app.viewmodel.ComposeViewModel>(
                    viewModelStoreOwner = backStackEntry,
                    key = "marketplace-boost-compose"
                )
            } else {
                composeViewModel
            }
            // Initialize PoW toggle from persisted preferences
            LaunchedEffect(Unit) {
                routeComposeViewModel.initPowState(feedViewModel.powPrefs.isNotePowEnabled())
            }
            // Auto-save draft when leaving compose screen (back button, navigation, etc.)
            DisposableEffect(Unit) {
                onDispose {
                    if (routeComposeViewModel.content.value.text.isNotBlank()) {
                        routeComposeViewModel.saveDraft(feedViewModel.relayPool, replyTarget, activeSigner)
                    }
                }
            }
            ComposeScreen(
                viewModel = routeComposeViewModel,
                relayPool = feedViewModel.relayPool,
                replyTo = replyTarget,
                quoteTo = quoteTarget,
                initialContent = initialComposeContent,
                onBack = { navController.popBackStack() },
                onSaveDraft = {
                    routeComposeViewModel.saveDraft(feedViewModel.relayPool, replyTarget, activeSigner)
                    navController.popBackStack()
                },
                outboxRouter = feedViewModel.outboxRouter,
                eventRepo = feedViewModel.eventRepo,
                profileRepo = feedViewModel.profileRepo,
                userPubkey = feedViewModel.getUserPubkey(),
                signer = activeSigner,
                onNotePublished = { feedViewModel.refreshNotifRepliesEtag() },
                powManager = feedViewModel.powManager,
                powPrefs = feedViewModel.powPrefs,
                resolvedEmojis = feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState().value,
                onMarketplaceListingClick = { event ->
                    val dTag = Nip99.dTag(event)
                    if (dTag.isNotBlank()) {
                        navController.navigate(marketplaceAddressRoute(event))
                    }
                },
                onWriteArticle = {
                    replyTarget = null
                    quoteTarget = null
                    articleComposerViewModel.startNew()
                    navController.navigate(Routes.ARTICLE_COMPOSER)
                }
            )
        }

        composable(Routes.ARTICLE_COMPOSER) {
            DisposableEffect(articleComposerViewModel, activeSigner) {
                onDispose {
                    articleComposerViewModel.saveDraft(
                        feedViewModel.relayPool,
                        activeSigner,
                        feedViewModel.interfacePrefs.isClientTagEnabled()
                    )
                }
            }
            ArticleComposerScreen(
                viewModel = articleComposerViewModel,
                relayPool = feedViewModel.relayPool,
                signer = activeSigner,
                eventRepository = feedViewModel.eventRepo,
                includeClientTag = feedViewModel.interfacePrefs.isClientTagEnabled(),
                onBack = {
                    articleComposerViewModel.saveDraft(
                        feedViewModel.relayPool,
                        activeSigner,
                        feedViewModel.interfacePrefs.isClientTagEnabled()
                    )
                    navController.popBackStack()
                },
                onPublished = { event ->
                    navController.popBackStack()
                    navController.navigate(
                        "article/${event.kind}/${event.pubkey}/${android.net.Uri.encode(Nip23.dTag(event))}"
                    )
                }
            )
        }

        composable(Routes.DRAFTS) {
            LaunchedEffect(Unit) {
                draftsViewModel.loadDrafts(feedViewModel.relayPool, activeSigner, feedViewModel.deletedEventsRepo)
                draftsViewModel.loadScheduledPosts(feedViewModel.relayPool, activeSigner)
            }
            val profileVersion by feedViewModel.eventRepo.profileVersion.collectAsState()
            val userPubkey = feedViewModel.getUserPubkey()
            val userProfile = remember(userPubkey, profileVersion) {
                userPubkey?.let { feedViewModel.eventRepo.getProfileData(it) }
            }
            DraftsScreen(
                viewModel = draftsViewModel,
                onBack = { navController.popBackStack() },
                onDraftClick = { draft ->
                    if (draft.kind == Nip23.KIND_LONG_FORM) {
                        replyTarget = null
                        quoteTarget = null
                        articleComposerViewModel.loadDraft(draft)
                        navController.navigate(Routes.ARTICLE_COMPOSER)
                    } else {
                        val replyTag = draft.tags
                            .firstOrNull { it.size >= 4 && it[0] == "e" && it[3] == "reply" }
                            ?: draft.tags.firstOrNull { it.size >= 4 && it[0] == "e" && it[3] == "root" }
                        if (replyTag != null) {
                            val eventId = replyTag[1]
                            val cached = feedViewModel.eventRepo.getEvent(eventId)
                            replyTarget = cached ?: run {
                                val peerPubkey = draft.tags
                                    .firstOrNull { it.size >= 2 && it[0] == "p" }?.get(1) ?: ""
                                NostrEvent(
                                    id = eventId,
                                    pubkey = peerPubkey,
                                    created_at = 0L,
                                    kind = 1,
                                    tags = draft.tags.filter { it.firstOrNull() == "e" },
                                    content = "",
                                    sig = ""
                                )
                            }
                        } else {
                            replyTarget = null
                        }
                        quoteTarget = null
                        composeViewModel.loadDraft(draft)
                        navController.navigate(Routes.COMPOSE)
                    }
                },
                onDeleteDraft = { dTag ->
                    draftsViewModel.deleteDraft(dTag, feedViewModel.relayPool, activeSigner, feedViewModel.deletedEventsRepo)
                },
                onDeleteScheduled = { eventId ->
                    draftsViewModel.deleteScheduledPost(eventId, feedViewModel.relayPool, activeSigner)
                },
                userProfile = userProfile
            )
        }

        composable(Routes.RELAYS) {
            RelayScreen(
                viewModel = relayViewModel,
                relayPool = feedViewModel.relayPool,
                onBack = {
                    feedViewModel.refreshRelays()
                    navController.popBackStack()
                },
                signer = activeSigner
            )
        }

        composable(Routes.BLOSSOM_SERVERS) {
            LaunchedEffect(Unit) { blossomServersViewModel.refreshServers() }
            BlossomServersScreen(
                viewModel = blossomServersViewModel,
                relayPool = feedViewModel.relayPool,
                onBack = { navController.popBackStack() },
                signer = activeSigner
            )
        }

        composable(Routes.MEDIA_CENTER) {
            LaunchedEffect(Unit) { blossomServersViewModel.refreshServers() }
            MediaCenterScreen(
                viewModel = blossomServersViewModel,
                relayPool = feedViewModel.relayPool,
                onBack = { navController.popBackStack() },
                signer = activeSigner,
                onPublishInNote = { mediaUrl ->
                    replyTarget = null
                    quoteTarget = null
                    composeViewModel.clear()
                    composeViewModel.appendContent(mediaUrl)
                    navController.navigate(Routes.COMPOSE)
                }
            )
        }

        composable(Routes.LIVING_MARK) {
            LivingMarkScreen(
                feedViewModel = feedViewModel,
                onBack = { navController.popBackStack() },
                onGoToWallet = { navController.navigate(Routes.WALLET) }
            )
        }

        composable(Routes.WALLET) {
            WalletScreen(
                viewModel = walletViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.PROFILE_EDIT) {
            ProfileEditScreen(
                viewModel = profileViewModel,
                relayPool = feedViewModel.relayPool,
                onBack = { navController.popBackStack() },
                signer = activeSigner
            )
        }

        composable(
            Routes.USER_PROFILE,
            arguments = listOf(navArgument("pubkey") { type = NavType.StringType })
        ) { backStackEntry ->
            val pubkey = backStackEntry.arguments?.getString("pubkey") ?: return@composable
            val isOwnProfile = pubkey == feedViewModel.getUserPubkey()
            val userProfileViewModel: UserProfileViewModel = viewModel()
            val profileStoryDmViewModel: DmConversationViewModel = viewModel()
            val profileStoryContacts by feedViewModel.contactRepo.followList.collectAsState()
            var profileStoryShareEvent by remember { mutableStateOf<NostrEvent?>(null) }
            var profileStoryComposerQuotedEvent by remember { mutableStateOf<NostrEvent?>(null) }
            var showProfileStoryComposer by remember { mutableStateOf(false) }
            LaunchedEffect(pubkey) {
                userProfileViewModel.loadProfile(
                    pubkey = pubkey,
                    eventRepo = feedViewModel.eventRepo,
                    contactRepo = feedViewModel.contactRepo,
                    relayPool = feedViewModel.relayPool,
                    outboxRouter = feedViewModel.outboxRouter,
                    relayListRepo = feedViewModel.relayListRepo,
                    subManager = feedViewModel.subManager,
                    topRelayUrls = feedViewModel.getScoredRelays().take(5).map { it.url },
                    relayHintStore = feedViewModel.relayHintStore,
                    extendedNetworkRepo = feedViewModel.extendedNetworkRepo,
                    paymentTargetRepo = feedViewModel.paymentTargetRepo
                )
                feedViewModel.subscribeAuthorStories(pubkey)
            }
            val isBlockedState by feedViewModel.muteRepo.blockedPubkeys.collectAsState()
            val profileSetListedIds by feedViewModel.bookmarkSetRepo.allListedEventIds.collectAsState()
            val profileBookmarkedIds by feedViewModel.bookmarkRepo.bookmarkedIds.collectAsState()
            val profileListedIds = remember(profileSetListedIds, profileBookmarkedIds) { profileSetListedIds + profileBookmarkedIds }
            val profilePinnedIds by if (isOwnProfile) feedViewModel.pinRepo.pinnedIds.collectAsState() else userProfileViewModel.pinnedNoteIds.collectAsState()
            val profileZapInProgress by feedViewModel.zapInProgress.collectAsState()
            val profileResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val profileUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
            var showProfileEmojiLibrary by remember { mutableStateOf(false) }
            UserProfileScreen(
                viewModel = userProfileViewModel,
                contactRepo = feedViewModel.contactRepo,
                relayPool = feedViewModel.relayPool,
                onBack = { navController.popBackStack() },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onRepost = { event ->
                    feedViewModel.sendRepost(event)
                },
                onQuote = { event ->
                    quoteTarget = event
                    replyTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                eventRepo = feedViewModel.eventRepo,
                blossomRepository = feedViewModel.blossomRepo,
                onNavigateToProfile = { pubkey -> navController.navigate("profile/$pubkey") },
                onToggleFollow = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                isOwnProfile = isOwnProfile,
                onEditProfile = {
                    profileViewModel.loadCurrentProfile(feedViewModel.eventRepo, feedViewModel.relayPool)
                    navController.navigate(Routes.PROFILE_EDIT)
                },
                isBlocked = pubkey in isBlockedState,
                onBlockUser = {
                    feedViewModel.blockUser(pubkey)
                    navController.popBackStack()
                },
                onUnblockUser = { feedViewModel.unblockUser(pubkey) },
                onNoteClick = { event ->
                    val rootAddress = if (event.kind == com.darkwisp.app.nostr.Nip22.KIND_COMMENT) {
                        com.darkwisp.app.nostr.Nip22.getAddressableRootTag(event)
                    } else if (Nip99.isMarketplaceKind(event.kind)) {
                        Nip99.addressTag(event)
                    } else null
                    val parts = rootAddress?.split(":", limit = 3)
                    val rootKind = parts?.getOrNull(0)?.toIntOrNull()
                    if (parts?.size == 3 && rootKind != null && Nip99.isMarketplaceKind(rootKind)) {
                        val cachedListing = event.takeIf {
                            Nip99.isMarketplaceKind(it.kind) && it.pubkey == parts[1] && Nip99.dTag(it) == parts[2]
                        } ?: feedViewModel.eventRepo.findAddressableEvent(rootKind, parts[1], parts[2])
                        val route = cachedListing?.let(::marketplaceAddressRoute)
                            ?: "marketplace/address/${parts[1]}/${android.net.Uri.encode(parts[2])}?kind=$rootKind"
                        navController.navigate(route)
                    } else {
                        navController.navigate("thread/${event.id}")
                    }
                },
                onQuotedNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                onZap = { event, amountMsats, message, isAnonymous, isPrivate -> feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate) },
                onZapInstant = { event ->
                    if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                        val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                        val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                        feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                    }
                },
                zapPrefs = feedViewModel.zapPrefs,
                userPubkey = feedViewModel.getUserPubkey(),
                isWalletConnected = feedViewModel.activeWalletProvider.hasConnection(),
                onWallet = { navController.navigate(Routes.WALLET) },
                zapSuccess = feedViewModel.zapSuccess,
                zapError = feedViewModel.zapError,
                zapInProgressIds = profileZapInProgress,
                canPrivateZap = feedViewModel.hasLocalKeypair && feedViewModel.relayPool.hasDmRelays() && feedViewModel.relayListRepo.hasDmRelays(pubkey),
                fetchDmRelays = { pk -> feedViewModel.fetchDmRelaysIfMissing(pk) && feedViewModel.relayPool.hasDmRelays() },
                fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                ownLists = feedViewModel.listRepo.ownLists.collectAsState().value,
                onAddToList = { dTag, pk -> feedViewModel.addToList(dTag, pk) },
                onRemoveFromList = { dTag, pk -> feedViewModel.removeFromList(dTag, pk) },
                onCreateList = { name, isPrivate -> feedViewModel.createList(name, isPrivate) },
                profilePubkey = pubkey,
                relayInfoRepo = feedViewModel.relayInfoRepo,
                nip05Repo = feedViewModel.nip05Repo,
                listedIds = profileListedIds,
                pinnedIds = profilePinnedIds,
                onTogglePin = { eventId -> feedViewModel.togglePin(eventId) },
                onDeleteEvent = { eventId, kind -> feedViewModel.deleteEvent(eventId, kind) },
                onAddNoteToList = { eventId -> addToListEventId = eventId },
                onSendDm = if (!isOwnProfile) {{ navController.navigate("dm/$pubkey") }} else null,
                onZapProfile = if (!isOwnProfile) { { amountMsats, message, isAnonymous ->
                    feedViewModel.socialActions.sendZapToPubkey(pubkey, amountMsats, message, isAnonymous)
                } } else null,
                signer = activeSigner,
                translationRepo = feedViewModel.translationRepo,
                onArticleClick = { kind, articleAuthor, articleDTag ->
                    navController.navigate(addressableContentRoute(kind, articleAuthor, articleDTag))
                },
                onCurationClick = { author, dTag, relayHints ->
                    navController.navigate(curationSetRoute(author, dTag, relayHints))
                },
                onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                resolvedEmojis = profileResolvedEmojis,
                unicodeEmojis = profileUnicodeEmojis,
                onOpenEmojiLibrary = { showProfileEmojiLibrary = true },
                onSearchAuthor = {
                    val authorProfile = userProfileViewModel.profile.value
                        ?: ProfileData(pubkey = pubkey, name = null, displayName = null, about = null, picture = null, nip05 = null, banner = null, lud16 = null, updatedAt = 0)
                    searchViewModel.prepareAuthorSearch(authorProfile)
                    navController.navigate(Routes.SEARCH) {
                        popUpTo(Routes.FEED) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                onGroupRoom = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                onOpenStorefront = { navController.navigate("marketplace/seller/$pubkey") },
                onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                onShareAsStory = { event -> profileStoryShareEvent = event },
                storyRepo = feedViewModel.storyRepo,
                onReactStory = { storyEvent, emoji -> feedViewModel.toggleReaction(storyEvent, emoji) },
                onQuickReplyStory = { authorPubkey, message ->
                    profileStoryDmViewModel.sendOneOffNip17(
                        recipientPubkey = authorPubkey,
                        message = message,
                        dmRepository = feedViewModel.dmRepo,
                        relayListRepository = feedViewModel.relayListRepo,
                        relayPool = feedViewModel.relayPool,
                        powPreferences = feedViewModel.powPrefs,
                        myPubkeyHex = feedViewModel.getUserPubkey(),
                        signer = activeSigner
                    )
                },
                onDeleteStory = { storyId -> feedViewModel.deleteStoryNow(storyId) },
                onToggleKeepStory = { storyId, keep -> feedViewModel.setStoryKeepOverride(storyId, keep) },
                onLiveStreamClick = { hostPubkey, dTag, relayHint ->
                    val route = buildString {
                        append("live_stream/$hostPubkey/${android.net.Uri.encode(dTag)}")
                        if (relayHint != null) append("?relayHint=${android.net.Uri.encode(relayHint)}")
                    }
                    navController.navigate(route)
                },
                fetchGroupPreview = { relayUrl, groupId -> groupListViewModel.fetchGroupPreview(relayUrl, groupId) },
                onAddEmojiSet = { pk, dTag -> feedViewModel.addSetToEmojiList(pk, dTag) },
                onRemoveEmojiSet = { pk, dTag -> feedViewModel.removeSetFromEmojiList(pk, dTag) },
                isEmojiSetAdded = { pk, dTag ->
                    val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pk, dTag)
                    feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                }
            )
            profileStoryShareEvent?.let { sharedEvent ->
                com.darkwisp.app.ui.component.StoryShareSheet(
                    event = sharedEvent,
                    contacts = profileStoryContacts,
                    eventRepo = feedViewModel.eventRepo,
                    onSendToRecipient = { recipientPubkey, message ->
                        profileStoryDmViewModel.sendOneOffNip17(
                            recipientPubkey = recipientPubkey,
                            message = message,
                            dmRepository = feedViewModel.dmRepo,
                            relayListRepository = feedViewModel.relayListRepo,
                            relayPool = feedViewModel.relayPool,
                            powPreferences = feedViewModel.powPrefs,
                            myPubkeyHex = feedViewModel.getUserPubkey(),
                            signer = activeSigner
                        )
                    },
                    onAddToOwnStory = {
                        profileStoryComposerQuotedEvent = sharedEvent
                        profileStoryShareEvent = null
                        showProfileStoryComposer = true
                    },
                    onDismiss = { profileStoryShareEvent = null }
                )
            }
            if (showProfileStoryComposer) {
                com.darkwisp.app.ui.component.StoryComposerDialog(
                    eventRepo = feedViewModel.eventRepo,
                    defaultAutoDelete = feedViewModel.interfacePrefs.isAutoDeleteExpiredStories(),
                    initialQuotedEvent = profileStoryComposerQuotedEvent,
                    onPublish = { rawBytes, sourceMime, isVideo, dim, durationSeconds, caption, title, contentWarning, overlays, link, keepStory ->
                        feedViewModel.publishStory(
                            rawBytes = rawBytes,
                            sourceMime = sourceMime,
                            isVideo = isVideo,
                            dim = dim,
                            durationSeconds = durationSeconds,
                            caption = caption,
                            title = title,
                            contentWarning = contentWarning,
                            overlays = overlays,
                            link = link,
                            keepStory = keepStory
                        )
                    },
                    onPublished = {
                        showProfileStoryComposer = false
                        profileStoryComposerQuotedEvent = null
                        feedViewModel.refreshStories()
                    },
                    onDismiss = {
                        showProfileStoryComposer = false
                        profileStoryComposerQuotedEvent = null
                    }
                )
            }
            if (showProfileEmojiLibrary) {
                com.darkwisp.app.ui.component.EmojiLibrarySheet(
                    currentEmojis = profileUnicodeEmojis,
                    customEmojiMap = profileResolvedEmojis,
                    onAddEmojis = { emojis ->
                        emojis.forEach { feedViewModel.customEmojiRepo.addUnicodeEmoji(it) }
                        if (emojis.isNotEmpty()) pendingEmojiReactCallback?.invoke(emojis.first())
                        pendingEmojiReactCallback = null
                    },
                    onCustomEmojiPick = { shortcode ->
                        pendingEmojiReactCallback?.invoke(":$shortcode:")
                        pendingEmojiReactCallback = null
                        showProfileEmojiLibrary = false
                    },
                    onDismiss = { showProfileEmojiLibrary = false; pendingEmojiReactCallback = null }
                )
            }
        }

        composable(Routes.SEARCH) {
            val searchSetListedIds by feedViewModel.bookmarkSetRepo.allListedEventIds.collectAsState()
            val searchBookmarkedIds by feedViewModel.bookmarkRepo.bookmarkedIds.collectAsState()
            val searchListedIds = remember(searchSetListedIds, searchBookmarkedIds) { searchSetListedIds + searchBookmarkedIds }
            var searchZapTarget by remember { mutableStateOf<NostrEvent?>(null) }
            val searchZapInProgress by feedViewModel.zapInProgress.collectAsState()
            var searchZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    searchZapAnimatingIds = searchZapAnimatingIds + eventId
                    delay(1500)
                    searchZapAnimatingIds = searchZapAnimatingIds - eventId
                }
            }
            if (searchZapTarget != null) {
                val zapRecipient = searchZapTarget!!.pubkey
                val userHasDmRelays = feedViewModel.relayPool.hasDmRelays()
                var recipientHasDmRelays by remember(zapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(zapRecipient))
                }
                if (userHasDmRelays && !recipientHasDmRelays) {
                    LaunchedEffect(zapRecipient) {
                        recipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(zapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = feedViewModel.activeWalletProvider.hasConnection(),
                    onDismiss = { searchZapTarget = null },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = searchZapTarget ?: return@ZapDialog
                        searchZapTarget = null
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    canPrivateZap = feedViewModel.hasLocalKeypair && userHasDmRelays && recipientHasDmRelays,
                    recipientPubkey = searchZapTarget?.pubkey,
                    recipientHasLud16 = (searchZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }
            SearchScreen(
                viewModel = searchViewModel,
                relayPool = feedViewModel.relayPool,
                onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                eventRepo = feedViewModel.eventRepo,
                muteRepo = feedViewModel.muteRepo,
                contactRepo = feedViewModel.contactRepo,
                onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                onProfileClick = { pubkey ->
                    navController.navigate("profile/$pubkey")
                },
                onNoteClick = { event ->
                    navController.navigate("thread/${event.id}")
                },
                onQuotedNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onReact = { event, emoji ->
                    feedViewModel.toggleReaction(event, emoji)
                },
                onRepost = { event ->
                    feedViewModel.sendRepost(event)
                },
                onQuote = { event ->
                    quoteTarget = event
                    replyTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onZap = { event ->
                    searchZapTarget = event
                },
                onZapInstant = { event ->
                    if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                        val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                        val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                        feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                    } else {
                        searchZapTarget = event
                    }
                },
                zapInProgress = searchZapInProgress,
                zapAnimatingIds = searchZapAnimatingIds,
                onToggleFollow = { pubkey ->
                    feedViewModel.toggleFollow(pubkey)
                },
                onHashtagClick = { tag ->
                    navController.navigate("hashtag/${java.net.URLEncoder.encode(tag, "UTF-8")}")
                },
                onBlockUser = { pubkey ->
                    feedViewModel.blockUser(pubkey)
                },
                userPubkey = feedViewModel.getUserPubkey(),
                listedIds = searchListedIds,
                onAddToList = { eventId -> addToListEventId = eventId },
                onDeleteEvent = { eventId, kind -> feedViewModel.deleteEvent(eventId, kind) },
                translationRepo = feedViewModel.translationRepo,
                onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                onAddEmojiSet = { pubkey, dTag -> feedViewModel.addSetToEmojiList(pubkey, dTag) },
                onRemoveEmojiSet = { pubkey, dTag -> feedViewModel.removeSetFromEmojiList(pubkey, dTag) },
                isEmojiSetAdded = { pubkey, dTag ->
                    val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pubkey, dTag)
                    feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                },
                nip05Repo = feedViewModel.nip05Repo
            )
        }

        composable(Routes.DM_LIST) {
            val legacyDmEnabled by feedViewModel.interfacePrefs.legacyDmEnabled.collectAsState()
            LaunchedEffect(Unit) {
                refreshInboxSubscriptionsIfStale()
                // Decrypt pending gift wraps when signer is available
                activeSigner?.let { dmListViewModel.decryptPending(it) }
                // Fetch profile metadata for all DM peers
                val allParticipants = dmListViewModel.conversationList.value.flatMap { it.participants }
                for (pubkey in allParticipants) {
                    feedViewModel.metadataFetcher.queueProfileFetch(pubkey)
                }
            }
            DmListScreen(
                viewModel = dmListViewModel,
                eventRepo = feedViewModel.eventRepo,
                userPubkey = feedViewModel.getUserPubkey(),
                onBack = { navController.popBackStack() },
                onConversation = { convo ->
                    if (convo.isGroup) {
                        navController.navigate("dm/group/${convo.conversationKey.replace(",", "~")}")
                    } else {
                        navController.navigate("dm/${convo.peerPubkey}?protocol=${convo.protocol.key}")
                    }
                },
                onNewGroupDm = {
                    navController.navigate("contact_picker?legacyDm=false")
                },
                legacyDmEnabled = legacyDmEnabled,
                onNewLegacyDm = { navController.navigate("contact_picker?legacyDm=true") }
            )
        }

        composable(Routes.COMMUNITIES) {
            com.darkwisp.app.ui.screen.Nip29GroupsScreen(
                viewModel = groupListViewModel,
                relayPool = feedViewModel.relayPool,
                signer = activeSigner,
                contactRepo = feedViewModel.contactRepo,
                eventRepository = feedViewModel.eventRepo,
                onOpenGroup = { relayUrl, groupId, inviteCode ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}?inviteCode=${android.net.Uri.encode(inviteCode.orEmpty())}")
                }
            )
        }

        composable(
            Routes.GROUP_ROOM,
            arguments = listOf(
                navArgument("encodedRelay") { type = NavType.StringType },
                navArgument("groupId") { type = NavType.StringType },
                navArgument("scrollTo") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("inviteCode") { type = NavType.StringType; defaultValue = "" }
            )
        ) { backStackEntry ->
            val encodedRelay = backStackEntry.arguments?.getString("encodedRelay") ?: return@composable
            val groupId = backStackEntry.arguments?.getString("groupId") ?: return@composable
            val scrollToMessageId = backStackEntry.arguments?.getString("scrollTo")
            val initialInviteCode = backStackEntry.arguments?.getString("inviteCode")?.takeIf { it.isNotBlank() }
            val relayUrl = String(
                android.util.Base64.decode(encodedRelay, android.util.Base64.URL_SAFE),
                Charsets.UTF_8
            )
            val groupRoomViewModel: com.darkwisp.app.viewmodel.GroupRoomViewModel = viewModel()
            // Pre-compute from current repo state so the first composition doesn't flash
            // the join screen for groups the user has already joined.
            val initialRoom = remember(relayUrl, groupId) {
                feedViewModel.groupRepo.getRoom(relayUrl, groupId)
            }
            LaunchedEffect(relayUrl, groupId) {
                groupRoomViewModel.init(groupId, relayUrl, feedViewModel.groupRepo, feedViewModel.relayPool)
                feedViewModel.metadataFetcher.queueProfileFetch(feedViewModel.getUserPubkey() ?: "")
                groupListViewModel.markGroupRead(relayUrl, groupId)
            }
            // Only subscribe eagerly if the group is already joined locally —
            // otherwise messages arrive before the room exists in the repo and get
            // silently dropped.  joinGroup/silentJoin handle their own subscriptions.
            DisposableEffect(relayUrl, groupId) {
                if (initialRoom != null) {
                    groupListViewModel.subscribeToGroup(relayUrl, groupId)
                }
                onDispose {
                    groupListViewModel.markGroupRead(relayUrl, groupId)
                    groupListViewModel.unsubscribeFromGroup(relayUrl, groupId)
                }
            }
            val groupRoomContext = LocalContext.current
            val groupRoomUploadScope = rememberCoroutineScope()
            var groupRoomUploadProgress by remember { mutableStateOf<String?>(null) }
            var groupRoomZapTarget by remember { mutableStateOf<com.darkwisp.app.nostr.NostrEvent?>(null) }
            var groupRoomZapInitialSats by remember { mutableStateOf<Int?>(null) }
            var showGroupRoomEmojiLibrary by remember { mutableStateOf(false) }
            val groupRoomResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val groupRoomUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
            val groupRoomZapVersion by feedViewModel.eventRepo.zapVersion.collectAsState()
            val groupRoomZapInProgress by feedViewModel.zapInProgress.collectAsState()
            var groupRoomZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    groupRoomZapAnimatingIds = groupRoomZapAnimatingIds + eventId
                    kotlinx.coroutines.delay(1500)
                    groupRoomZapAnimatingIds = groupRoomZapAnimatingIds - eventId
                }
            }
            val isNwcConnected = feedViewModel.activeWalletProvider.hasConnection()

            if (groupRoomZapTarget != null) {
                val zapRecipient = groupRoomZapTarget!!.pubkey
                var recipientHasDmRelays by remember(zapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(zapRecipient))
                }
                if (feedViewModel.relayPool.hasDmRelays() && !recipientHasDmRelays) {
                    LaunchedEffect(zapRecipient) {
                        recipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(zapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = isNwcConnected,
                    onDismiss = {
                        groupRoomZapTarget = null
                        groupRoomZapInitialSats = null
                    },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = groupRoomZapTarget ?: return@ZapDialog
                        groupRoomZapTarget = null
                        groupRoomZapInitialSats = null
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    canPrivateZap = feedViewModel.hasLocalKeypair && feedViewModel.relayPool.hasDmRelays() && recipientHasDmRelays,
                    initialSatsHint = groupRoomZapInitialSats,
                    recipientPubkey = groupRoomZapTarget?.pubkey,
                    recipientHasLud16 = (groupRoomZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }
            val groupRoomMediaLauncher = rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    groupRoomUploadScope.launch {
                        val total = uris.size
                        for ((index, uri) in uris.withIndex()) {
                            try {
                                groupRoomUploadProgress = if (total > 1) "Uploading ${index + 1}/$total..." else "Uploading..."
                                val bytes = groupRoomContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                    ?: continue
                                val mimeType = groupRoomContext.contentResolver.getType(uri) ?: "application/octet-stream"
                                val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
                                val url = feedViewModel.blossomRepo.uploadMedia(bytes, mimeType, ext, activeSigner)
                                groupRoomViewModel.appendToText(url)
                            } catch (_: Exception) { }
                        }
                        groupRoomUploadProgress = null
                    }
                }
            }
            com.darkwisp.app.ui.screen.GroupRoomScreen(
                viewModel = groupRoomViewModel,
                initialRoom = initialRoom,
                scrollToMessageId = scrollToMessageId,
                initialInviteCode = initialInviteCode,
                relayPool = feedViewModel.relayPool,
                eventRepo = feedViewModel.eventRepo,
                translationRepo = feedViewModel.translationRepo,
                signer = activeSigner,
                onBack = { navController.popBackStack() },
                onProfileClick = { pk -> navController.navigate("profile/$pk") },
                onNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onGroupDetail = { navController.navigate("group_detail/$encodedRelay/${android.net.Uri.encode(groupId)}") },
                onJoin = { inviteCode -> groupListViewModel.joinGroup(relayUrl, groupId, activeSigner, inviteCode) },
                onAlreadyMember = { groupListViewModel.silentJoin(relayUrl, groupId, activeSigner) },
                fetchGroupPreview = { rUrl, gId -> groupListViewModel.fetchGroupPreview(rUrl, gId) },
                onPickMedia = {
                    groupRoomMediaLauncher.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
                        )
                    )
                },
                onUploadMedia = { uris, onUrl ->
                    groupRoomUploadScope.launch {
                        val total = uris.size
                        for ((index, uri) in uris.withIndex()) {
                            try {
                                groupRoomUploadProgress = if (total > 1) "Uploading ${index + 1}/$total..." else "Uploading..."
                                val bytes = groupRoomContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                    ?: continue
                                val mimeType = groupRoomContext.contentResolver.getType(uri) ?: "application/octet-stream"
                                val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
                                val url = feedViewModel.blossomRepo.uploadMedia(bytes, mimeType, ext, activeSigner)
                                onUrl(url)
                            } catch (_: Exception) { }
                        }
                        groupRoomUploadProgress = null
                    }
                },
                uploadProgress = groupRoomUploadProgress,
                myPubkey = feedViewModel.getUserPubkey(),
                onZap = { msgId, senderPubkey ->
                    groupRoomZapInitialSats = null
                    groupRoomZapTarget = com.darkwisp.app.nostr.NostrEvent(
                        id = msgId,
                        pubkey = senderPubkey,
                        created_at = 0L,
                        kind = com.darkwisp.app.nostr.Nip29.KIND_CHAT_MESSAGE,
                        tags = listOf(listOf("h", groupId)),
                        content = "",
                        sig = ""
                    )
                    feedViewModel.relayPool.sendToRelayOrEphemeral(
                        relayUrl,
                        com.darkwisp.app.nostr.ClientMessage.req(
                            subscriptionId = "zap-rcpt-grp-${msgId.take(12)}",
                            filter = com.darkwisp.app.nostr.Filter(kinds = listOf(9735), eTags = listOf(msgId))
                        ),
                        skipBadCheck = true
                    )
                },
                onZapPreset = { msgId, senderPubkey, sats ->
                    groupRoomZapInitialSats = sats
                    groupRoomZapTarget = com.darkwisp.app.nostr.NostrEvent(
                        id = msgId,
                        pubkey = senderPubkey,
                        created_at = 0L,
                        kind = com.darkwisp.app.nostr.Nip29.KIND_CHAT_MESSAGE,
                        tags = listOf(listOf("h", groupId)),
                        content = "",
                        sig = ""
                    )
                    feedViewModel.relayPool.sendToRelayOrEphemeral(
                        relayUrl,
                        com.darkwisp.app.nostr.ClientMessage.req(
                            subscriptionId = "zap-rcpt-grp-${msgId.take(12)}",
                            filter = com.darkwisp.app.nostr.Filter(kinds = listOf(9735), eTags = listOf(msgId))
                        ),
                        skipBadCheck = true
                    )
                },
                resolvedEmojis = groupRoomResolvedEmojis,
                unicodeEmojis = groupRoomUnicodeEmojis,
                zapVersion = groupRoomZapVersion,
                zapAnimatingIds = groupRoomZapAnimatingIds,
                zapInProgressIds = groupRoomZapInProgress,
                onOpenEmojiLibrary = { showGroupRoomEmojiLibrary = true },
                onFollowAuthor = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                onBlockAuthor = { pubkey -> feedViewModel.blockUser(pubkey) },
                isFollowing = { pubkey -> feedViewModel.contactRepo.isFollowing(pubkey) },
                noteActions = remember {
                    com.darkwisp.app.ui.component.NoteActions(
                        onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                        onArticleClick = { kind, author, dTag ->
                            navController.navigate(addressableContentRoute(kind, author, dTag))
                        },
                        onCurationClick = { author, dTag, relayHints ->
                            navController.navigate(curationSetRoute(author, dTag, relayHints))
                        },
                        nip05Repo = feedViewModel.nip05Repo,
                        onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                        onNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                        onAddEmojiSet = { pk, dTag -> feedViewModel.addSetToEmojiList(pk, dTag) },
                        onRemoveEmojiSet = { pk, dTag -> feedViewModel.removeSetFromEmojiList(pk, dTag) },
                        isEmojiSetAdded = { pk, dTag ->
                            val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pk, dTag)
                            feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                        },
                        resolvedEmojisProvider = { feedViewModel.customEmojiRepo.resolvedEmojis.value },
                        unicodeEmojisProvider = { feedViewModel.customEmojiRepo.sortedUnicodeEmojis.value },
                        onOpenEmojiLibrary = { showGroupRoomEmojiLibrary = true }
                    )
                },
                onEmojiUsed = { feedViewModel.customEmojiRepo.recordEmojiUsage(it) }
            )
            if (showGroupRoomEmojiLibrary) {
                val groupRoomSheetUnicodeEmojis by feedViewModel.customEmojiRepo.unicodeEmojis.collectAsState()
                val groupRoomSheetResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
                com.darkwisp.app.ui.component.EmojiLibrarySheet(
                    currentEmojis = groupRoomSheetUnicodeEmojis,
                    customEmojiMap = groupRoomSheetResolvedEmojis,
                    onAddEmojis = { emojis ->
                        emojis.forEach { feedViewModel.customEmojiRepo.addUnicodeEmoji(it) }
                        if (emojis.isNotEmpty()) pendingEmojiReactCallback?.invoke(emojis.first())
                        pendingEmojiReactCallback = null
                    },
                    onCustomEmojiPick = { shortcode ->
                        pendingEmojiReactCallback?.invoke(":$shortcode:")
                        pendingEmojiReactCallback = null
                        showGroupRoomEmojiLibrary = false
                    },
                    onDismiss = { showGroupRoomEmojiLibrary = false; pendingEmojiReactCallback = null }
                )
            }
        }

        composable(
            Routes.GROUP_DETAIL,
            arguments = listOf(
                navArgument("encodedRelay") { type = NavType.StringType },
                navArgument("groupId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val encodedRelay = backStackEntry.arguments?.getString("encodedRelay") ?: return@composable
            val groupId = backStackEntry.arguments?.getString("groupId") ?: return@composable
            val relayUrl = String(
                android.util.Base64.decode(encodedRelay, android.util.Base64.URL_SAFE),
                Charsets.UTF_8
            )
            val groupDetailContext = LocalContext.current
            val groupPictureUploadScope = rememberCoroutineScope()
            var pendingPictureCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            val groupPictureLauncher = rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                val callback = pendingPictureCallback ?: return@rememberLauncherForActivityResult
                pendingPictureCallback = null
                uri ?: run { callback(""); return@rememberLauncherForActivityResult }
                groupPictureUploadScope.launch {
                    try {
                        val bytes = groupDetailContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: return@launch
                        val mimeType = groupDetailContext.contentResolver.getType(uri) ?: "image/jpeg"
                        val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "jpg"
                        val url = feedViewModel.blossomRepo.uploadMedia(bytes, mimeType, ext, activeSigner)
                        callback(url)
                    } catch (_: Exception) { callback("") }
                }
            }
            com.darkwisp.app.ui.screen.GroupDetailScreen(
                groupId = groupId,
                relayUrl = relayUrl,
                groupListViewModel = groupListViewModel,
                eventRepo = feedViewModel.eventRepo,
                myPubkey = feedViewModel.getUserPubkey(),
                signer = activeSigner,
                relayPool = feedViewModel.relayPool,
                onBack = { navController.popBackStack() },
                onLeave = {
                    navController.navigate(Routes.DM_LIST) {
                        popUpTo(Routes.DM_LIST) { inclusive = false }
                    }
                },
                onDelete = {
                    navController.navigate(Routes.DM_LIST) {
                        popUpTo(Routes.DM_LIST) { inclusive = false }
                    }
                },
                onPickPicture = { callback ->
                    pendingPictureCallback = callback
                    groupPictureLauncher.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                }
            )
        }

        composable(
            Routes.CONTACT_PICKER,
            arguments = listOf(navArgument("legacyDm") { type = NavType.BoolType; defaultValue = false })
        ) { backStackEntry ->
            val legacyDm = backStackEntry.arguments?.getBoolean("legacyDm") ?: false
            val userPubkey = feedViewModel.getUserPubkey() ?: return@composable
            ContactPickerScreen(
                viewModel = dmListViewModel,
                eventRepo = feedViewModel.eventRepo,
                contactRepo = feedViewModel.contactRepo,
                onBack = { navController.popBackStack() },
                onConfirm = { conversationKey ->
                    navController.popBackStack()
                    if (legacyDm) {
                        navController.navigate("dm/$conversationKey?protocol=nip04")
                    } else {
                        navController.navigate("dm/group/${conversationKey.replace(",", "~")}")
                    }
                },
                myPubkey = userPubkey,
                legacyDm = legacyDm
            )
        }

        composable(
            Routes.DM_CONVERSATION,
            arguments = listOf(
                navArgument("pubkey") { type = NavType.StringType },
                navArgument("prefill") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("strictDm") { type = NavType.BoolType; defaultValue = false },
                navArgument("protocol") { type = NavType.StringType; defaultValue = "nip17" }
            )
        ) { backStackEntry ->
            val pubkey = backStackEntry.arguments?.getString("pubkey") ?: return@composable
            val prefill = backStackEntry.arguments?.getString("prefill")
            val strictDm = backStackEntry.arguments?.getBoolean("strictDm") ?: false
            val protocol = DmProtocol.fromKey(backStackEntry.arguments?.getString("protocol"))
            val dmConvoViewModel: DmConversationViewModel = viewModel()
            val userPubkey = feedViewModel.getUserPubkey()
            LaunchedEffect(pubkey, prefill, strictDm, protocol) {
                refreshInboxSubscriptionsIfStale()
                dmConvoViewModel.init(
                    peerPubkeyHex = pubkey,
                    dmRepository = feedViewModel.dmRepo,
                    relayListRepository = feedViewModel.relayListRepo,
                    relayPool = feedViewModel.relayPool,
                    powPreferences = feedViewModel.powPrefs,
                    myPubkeyHex = userPubkey,
                    initialMessage = prefill,
                    requireRecipientDmRelays = strictDm,
                    protocol = protocol
                )
                activeSigner?.let { dmConvoViewModel.decryptPending(it, feedViewModel.muteRepo, feedViewModel.eventRepo, feedViewModel.notifRepo, feedViewModel.storyRepo) }
            }
            val peerProfile = feedViewModel.eventRepo.getProfileData(pubkey)
            val userProfile = userPubkey?.let { feedViewModel.eventRepo.getProfileData(it) }
            val dmResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val dmUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
            var showDmEmojiLibrary by remember { mutableStateOf(false) }
            DmConversationScreen(
                viewModel = dmConvoViewModel,
                relayPool = feedViewModel.relayPool,
                peerProfile = peerProfile,
                userProfile = userProfile,
                userPubkey = userPubkey,
                eventRepo = feedViewModel.eventRepo,
                translationRepo = feedViewModel.translationRepo,
                relayInfoRepo = feedViewModel.relayInfoRepo,
                onBack = { navController.popBackStack() },
                onProfileClick = { pk -> navController.navigate("profile/$pk") },
                onNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                peerPubkey = pubkey,
                signer = activeSigner,
                protocol = protocol,
                socialActionManager = feedViewModel.socialActions,
                fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                ensureRecipientDmRelays = feedViewModel::fetchDmRelaysIfMissing,
                isWalletConnected = feedViewModel.activeWalletProvider.hasConnection(),
                onGoToWallet = { navController.navigate(Routes.WALLET) },
                zapPrefs = feedViewModel.zapPrefs,
                noteActions = remember {
                    com.darkwisp.app.ui.component.NoteActions(
                        nip05Repo = feedViewModel.nip05Repo,
                        onMarketplaceListingClick = { event ->
                            navController.navigate(marketplaceAddressRoute(event))
                        },
                        onArticleClick = { kind, author, dTag ->
                            navController.navigate(addressableContentRoute(kind, author, dTag))
                        },
                        onCurationClick = { author, dTag, relayHints ->
                            navController.navigate(curationSetRoute(author, dTag, relayHints))
                        },
                        onLiveStreamClick = { hostPubkey, dTag, relayHint ->
                            val route = buildString {
                                append("live_stream/$hostPubkey/${android.net.Uri.encode(dTag)}")
                                if (relayHint != null) append("?relayHint=${android.net.Uri.encode(relayHint)}")
                            }
                            navController.navigate(route)
                        },
                        onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                        onAddEmojiSet = { pk, dTag -> feedViewModel.addSetToEmojiList(pk, dTag) },
                        onRemoveEmojiSet = { pk, dTag -> feedViewModel.removeSetFromEmojiList(pk, dTag) },
                        isEmojiSetAdded = { pk, dTag ->
                            val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pk, dTag)
                            feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                        },
                        resolvedEmojisProvider = { feedViewModel.customEmojiRepo.resolvedEmojis.value },
                        unicodeEmojisProvider = { feedViewModel.customEmojiRepo.sortedUnicodeEmojis.value },
                        onOpenEmojiLibrary = { showDmEmojiLibrary = true }
                    )
                },
                resolvedEmojis = dmResolvedEmojis,
                unicodeEmojis = dmUnicodeEmojis,
                onOpenEmojiLibrary = { showDmEmojiLibrary = true },
                onEmojiUsed = { feedViewModel.customEmojiRepo.recordEmojiUsage(it) }
            )
            if (showDmEmojiLibrary) {
                val dmSheetUnicodeEmojis by feedViewModel.customEmojiRepo.unicodeEmojis.collectAsState()
                val dmSheetResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
                com.darkwisp.app.ui.component.EmojiLibrarySheet(
                    currentEmojis = dmSheetUnicodeEmojis,
                    customEmojiMap = dmSheetResolvedEmojis,
                    onAddEmojis = { emojis ->
                        emojis.forEach { feedViewModel.customEmojiRepo.addUnicodeEmoji(it) }
                        if (emojis.isNotEmpty()) pendingEmojiReactCallback?.invoke(emojis.first())
                        pendingEmojiReactCallback = null
                    },
                    onCustomEmojiPick = { shortcode ->
                        pendingEmojiReactCallback?.invoke(":$shortcode:")
                        pendingEmojiReactCallback = null
                        showDmEmojiLibrary = false
                    },
                    onDismiss = { showDmEmojiLibrary = false; pendingEmojiReactCallback = null }
                )
            }
        }

        composable(
            Routes.DM_CONVERSATION_GROUP,
            arguments = listOf(navArgument("conversationKey") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedKey = backStackEntry.arguments?.getString("conversationKey") ?: return@composable
            val convKey = encodedKey.replace("~", ",")
            val participantList = convKey.split(",").filter { it != feedViewModel.getUserPubkey() }
            val dmConvoViewModel: DmConversationViewModel = viewModel()
            val userPubkey = feedViewModel.getUserPubkey()
            LaunchedEffect(convKey) {
                refreshInboxSubscriptionsIfStale()
                dmConvoViewModel.init(
                    peerPubkeyHex = participantList.firstOrNull() ?: "",
                    dmRepository = feedViewModel.dmRepo,
                    relayListRepository = feedViewModel.relayListRepo,
                    relayPool = feedViewModel.relayPool,
                    powPreferences = feedViewModel.powPrefs,
                    myPubkeyHex = userPubkey,
                    participantPubkeys = participantList
                )
                activeSigner?.let { dmConvoViewModel.decryptPending(it, feedViewModel.muteRepo, feedViewModel.eventRepo, feedViewModel.notifRepo, feedViewModel.storyRepo) }
                for (pubkey in participantList) {
                    feedViewModel.metadataFetcher.queueProfileFetch(pubkey)
                }
            }
            val peerProfile = participantList.firstOrNull()?.let { feedViewModel.eventRepo.getProfileData(it) }
            val userProfile = userPubkey?.let { feedViewModel.eventRepo.getProfileData(it) }
            val dmGroupResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val dmGroupUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
            var showDmGroupEmojiLibrary by remember { mutableStateOf(false) }
            DmConversationScreen(
                viewModel = dmConvoViewModel,
                relayPool = feedViewModel.relayPool,
                peerProfile = peerProfile,
                userProfile = userProfile,
                userPubkey = userPubkey,
                eventRepo = feedViewModel.eventRepo,
                translationRepo = feedViewModel.translationRepo,
                relayInfoRepo = feedViewModel.relayInfoRepo,
                onBack = { navController.popBackStack() },
                onProfileClick = { pk -> navController.navigate("profile/$pk") },
                onNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                peerPubkey = participantList.firstOrNull() ?: "",
                participants = participantList,
                signer = activeSigner,
                socialActionManager = feedViewModel.socialActions,
                fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                ensureRecipientDmRelays = feedViewModel::fetchDmRelaysIfMissing,
                isWalletConnected = feedViewModel.activeWalletProvider.hasConnection(),
                onGoToWallet = { navController.navigate(Routes.WALLET) },
                zapPrefs = feedViewModel.zapPrefs,
                noteActions = remember {
                    com.darkwisp.app.ui.component.NoteActions(
                        nip05Repo = feedViewModel.nip05Repo,
                        onMarketplaceListingClick = { event ->
                            navController.navigate(marketplaceAddressRoute(event))
                        },
                        onArticleClick = { kind, author, dTag ->
                            navController.navigate(addressableContentRoute(kind, author, dTag))
                        },
                        onCurationClick = { author, dTag, relayHints ->
                            navController.navigate(curationSetRoute(author, dTag, relayHints))
                        },
                        onLiveStreamClick = { hostPubkey, dTag, relayHint ->
                            val route = buildString {
                                append("live_stream/$hostPubkey/${android.net.Uri.encode(dTag)}")
                                if (relayHint != null) append("?relayHint=${android.net.Uri.encode(relayHint)}")
                            }
                            navController.navigate(route)
                        },
                        onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                        onAddEmojiSet = { pk, dTag -> feedViewModel.addSetToEmojiList(pk, dTag) },
                        onRemoveEmojiSet = { pk, dTag -> feedViewModel.removeSetFromEmojiList(pk, dTag) },
                        isEmojiSetAdded = { pk, dTag ->
                            val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pk, dTag)
                            feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                        },
                        resolvedEmojisProvider = { feedViewModel.customEmojiRepo.resolvedEmojis.value },
                        unicodeEmojisProvider = { feedViewModel.customEmojiRepo.sortedUnicodeEmojis.value },
                        onOpenEmojiLibrary = { showDmGroupEmojiLibrary = true }
                    )
                },
                resolvedEmojis = dmGroupResolvedEmojis,
                unicodeEmojis = dmGroupUnicodeEmojis,
                onOpenEmojiLibrary = { showDmGroupEmojiLibrary = true },
                onEmojiUsed = { feedViewModel.customEmojiRepo.recordEmojiUsage(it) }
            )
            if (showDmGroupEmojiLibrary) {
                val dmGroupSheetUnicodeEmojis by feedViewModel.customEmojiRepo.unicodeEmojis.collectAsState()
                val dmGroupSheetResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
                com.darkwisp.app.ui.component.EmojiLibrarySheet(
                    currentEmojis = dmGroupSheetUnicodeEmojis,
                    customEmojiMap = dmGroupSheetResolvedEmojis,
                    onAddEmojis = { emojis ->
                        emojis.forEach { feedViewModel.customEmojiRepo.addUnicodeEmoji(it) }
                        if (emojis.isNotEmpty()) pendingEmojiReactCallback?.invoke(emojis.first())
                        pendingEmojiReactCallback = null
                    },
                    onCustomEmojiPick = { shortcode ->
                        pendingEmojiReactCallback?.invoke(":$shortcode:")
                        pendingEmojiReactCallback = null
                        showDmGroupEmojiLibrary = false
                    },
                    onDismiss = { showDmGroupEmojiLibrary = false; pendingEmojiReactCallback = null }
                )
            }
        }

        composable(
            Routes.STORY_VIEW,
            arguments = listOf(navArgument("eventId") { type = NavType.StringType })
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId") ?: return@composable
            val storyFlow = remember(eventId) { feedViewModel.eventRepo.observeEvent(eventId) }
            val storyEvent by storyFlow.collectAsState(
                initial = feedViewModel.eventRepo.getEvent(eventId)
            )
            var storyRetryNonce by remember(eventId) { mutableLongStateOf(0L) }
            var storyLookupFinished by remember(eventId) { mutableStateOf(false) }
            LaunchedEffect(eventId, storyRetryNonce) {
                storyLookupFinished = false
                if (storyEvent == null) feedViewModel.eventRepo.requestQuotedEvent(eventId)
                kotlinx.coroutines.withTimeoutOrNull(12_000L) {
                    snapshotFlow { storyEvent }.first { it != null }
                }
                storyLookupFinished = true
            }
            val story = remember(storyEvent) {
                storyEvent?.let { com.darkwisp.app.nostr.Stories.tryParse(it) }
                    ?.takeIf { it.remainingSeconds() > 0L }
            }
            if (story == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!storyLookupFinished) CircularProgressIndicator()
                        Text(
                            text = androidx.compose.ui.res.stringResource(
                                if (storyLookupFinished) R.string.story_original_unavailable else R.string.story_open_original
                            ),
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        TextButton(onClick = { storyRetryNonce++ }) {
                            Text(androidx.compose.ui.res.stringResource(R.string.retry))
                        }
                    }
                }
            } else {
                val storyReplyDmViewModel: DmConversationViewModel = viewModel()
                val directGroup = remember(story) {
                    com.darkwisp.app.repo.StoryAuthorGroup(
                        pubkey = story.author,
                        stories = listOf(story),
                        hasUnseen = !feedViewModel.storyRepo.isSeen(story.id),
                        latestCreatedAt = story.createdAt
                    )
                }
                com.darkwisp.app.ui.component.StoryViewerDialog(
                    groups = listOf(directGroup),
                    initialAuthorPubkey = story.author,
                    currentUserPubkey = feedViewModel.getUserPubkey(),
                    eventRepo = feedViewModel.eventRepo,
                    onMarkSeen = { storyId -> feedViewModel.markStorySeen(storyId) },
                    onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                    onQuickReply = { authorPubkey, storyId, text ->
                        val nevent = Nip19.neventEncode(
                            eventId = storyId.hexToByteArray(),
                            author = authorPubkey.hexToByteArray()
                        )
                        val message = context.getString(R.string.story_reply_prefix, nevent) + "\n" + text
                        storyReplyDmViewModel.sendOneOffNip17(
                            recipientPubkey = authorPubkey,
                            message = message,
                            dmRepository = feedViewModel.dmRepo,
                            relayListRepository = feedViewModel.relayListRepo,
                            relayPool = feedViewModel.relayPool,
                            powPreferences = feedViewModel.powPrefs,
                            myPubkeyHex = feedViewModel.getUserPubkey(),
                            signer = activeSigner
                        )
                    },
                    onOpenProfile = { pubkey -> navController.navigate("profile/$pubkey") },
                    onOpenQuotedEvent = { targetId, relayHint ->
                        val openResolvedTarget: (NostrEvent) -> Unit = { referencedEvent ->
                            if (com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                                navController.navigate("story_view/$targetId")
                            } else {
                                navController.navigate("thread/$targetId")
                            }
                        }
                        val cachedTarget = feedViewModel.eventRepo.getEvent(targetId)
                        if (cachedTarget != null) {
                            openResolvedTarget(cachedTarget)
                        } else {
                            feedViewModel.eventRepo.requestQuotedEvent(
                                eventId = targetId,
                                relayHints = listOfNotNull(relayHint)
                            )
                            storyReferenceScope.launch {
                                val resolved = withTimeoutOrNull(12_000L) {
                                    feedViewModel.eventRepo.observeEvent(targetId).first { it != null }
                                }
                                if (resolved != null) {
                                    openResolvedTarget(resolved)
                                } else {
                                    android.widget.Toast.makeText(
                                        context,
                                        context.getString(R.string.story_original_unavailable),
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    },
                    onDeleteStory = { storyId -> feedViewModel.deleteStoryNow(storyId) },
                    onToggleKeep = { storyId, keep -> feedViewModel.setStoryKeepOverride(storyId, keep) },
                    onDismiss = { navController.popBackStack() },
                    initialStoryId = story.id
                )
            }
        }

        composable(
            Routes.THREAD,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("relays") { type = NavType.StringType; defaultValue = "" },
                navArgument("focusId") { type = NavType.StringType; defaultValue = "" }
            )
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId") ?: return@composable
            val notificationRelayHints = backStackEntry.arguments?.getString("relays").orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.startsWith("wss://") || it.startsWith("ws://") }
                .distinct()
                .take(3)
            val focusEventId = backStackEntry.arguments?.getString("focusId")
                ?.takeIf { it.matches(Regex("^[0-9a-fA-F]{64}$")) }
            val threadViewModel: ThreadViewModel = viewModel()
            LaunchedEffect(eventId, notificationRelayHints, focusEventId) {
                feedViewModel.pauseEngagement()
                threadViewModel.loadThread(
                    eventId = eventId,
                    eventRepo = feedViewModel.eventRepo,
                    relayPool = feedViewModel.relayPool,
                    outboxRouter = feedViewModel.outboxRouter,
                    subManager = feedViewModel.subManager,
                    metadataFetcher = feedViewModel.metadataFetcher,
                    muteRepo = feedViewModel.muteRepo,
                    topRelayUrls = (notificationRelayHints + feedViewModel.getScoredRelays().take(5).map { it.url })
                        .distinct().take(8),
                    relayListRepo = feedViewModel.relayListRepo,
                    relayHintStore = feedViewModel.relayHintStore,
                    spamClassifier = feedViewModel.nspamClassifier,
                    spamAuthorCache = feedViewModel.spamAuthorCache,
                    safetyPrefs = feedViewModel.safetyPrefs,
                    contactRepo = feedViewModel.contactRepo,
                    focusEventId = focusEventId
                )
            }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { feedViewModel.resumeEngagement() }
            }
            var threadZapTarget by remember { mutableStateOf<NostrEvent?>(null) }
            val threadZapInProgress by feedViewModel.zapInProgress.collectAsState()
            var threadZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            val isNwcConnected = feedViewModel.activeWalletProvider.hasConnection()
            var showThreadEmojiLibrary by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    threadZapAnimatingIds = threadZapAnimatingIds + eventId
                    kotlinx.coroutines.delay(1500)
                    threadZapAnimatingIds = threadZapAnimatingIds - eventId
                }
            }

            if (threadZapTarget != null) {
                val threadZapRecipient = threadZapTarget!!.pubkey
                val threadUserHasDmRelays = feedViewModel.relayPool.hasDmRelays()
                var threadRecipientHasDmRelays by remember(threadZapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(threadZapRecipient))
                }
                if (threadUserHasDmRelays && !threadRecipientHasDmRelays) {
                    LaunchedEffect(threadZapRecipient) {
                        threadRecipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(threadZapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = isNwcConnected,
                    onDismiss = { threadZapTarget = null },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = threadZapTarget ?: return@ZapDialog
                        threadZapTarget = null
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    canPrivateZap = feedViewModel.hasLocalKeypair && threadUserHasDmRelays && threadRecipientHasDmRelays,
                    forcePrivate = threadZapTarget?.id?.let { feedViewModel.eventRepo.isPrivate(it) } == true,
                    recipientPubkey = threadZapTarget?.pubkey,
                    recipientHasLud16 = (threadZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }
            val threadSetListedIds by feedViewModel.bookmarkSetRepo.allListedEventIds.collectAsState()
            val threadBookmarkedIds by feedViewModel.bookmarkRepo.bookmarkedIds.collectAsState()
            val threadListedIds = remember(threadSetListedIds, threadBookmarkedIds) { threadSetListedIds + threadBookmarkedIds }
            val threadPinnedIds by feedViewModel.pinRepo.pinnedIds.collectAsState()
            val threadResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val threadUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
            ThreadScreen(
                viewModel = threadViewModel,
                eventRepo = feedViewModel.eventRepo,
                contactRepo = feedViewModel.contactRepo,
                relayInfoRepo = feedViewModel.relayInfoRepo,
                nip05Repo = feedViewModel.nip05Repo,
                userPubkey = feedViewModel.getUserPubkey(),
                onBack = { navController.popBackStack() },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onProfileClick = { pubkey ->
                    navController.navigate("profile/$pubkey")
                },
                onNoteClick = { event ->
                    navController.navigate("thread/${event.id}")
                },
                onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                onQuotedNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onReact = { event, emoji ->
                    feedViewModel.toggleReaction(event, emoji)
                },
                onRepost = { event ->
                    feedViewModel.sendRepost(event)
                },
                onQuote = { event ->
                    quoteTarget = event
                    replyTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onToggleFollow = { pubkey ->
                    feedViewModel.toggleFollow(pubkey)
                },
                onBlockUser = { pubkey ->
                    feedViewModel.blockUser(pubkey)
                },
                onZap = { event -> threadZapTarget = event },
                onZapInstant = { event ->
                    if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                        val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                        val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                        feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                    } else {
                        threadZapTarget = event
                    }
                },
                zapAnimatingIds = threadZapAnimatingIds,
                zapInProgressIds = threadZapInProgress,
                listedIds = threadListedIds,
                pinnedIds = threadPinnedIds,
                onTogglePin = { eventId -> feedViewModel.togglePin(eventId) },
                onDeleteEvent = { eventId, kind -> feedViewModel.deleteEvent(eventId, kind) },
                onAddToList = { eventId -> addToListEventId = eventId },
                onHashtagClick = { tag ->
                    navController.navigate("hashtag/${java.net.URLEncoder.encode(tag, "UTF-8")}")
                },
                onRelayClick = { url ->
                    feedViewModel.setSelectedRelay(url)
                    feedViewModel.setFeedType(FeedType.RELAY)
                    navController.popBackStack(Routes.FEED, inclusive = false)
                },
                onArticleClick = { kind, author, dTag ->
                    navController.navigate(addressableContentRoute(kind, author, dTag))
                },
                onCurationClick = { author, dTag, relayHints ->
                    navController.navigate(curationSetRoute(author, dTag, relayHints))
                },
                translationRepo = feedViewModel.translationRepo,
                resolvedEmojis = threadResolvedEmojis,
                unicodeEmojis = threadUnicodeEmojis,
                onOpenEmojiLibrary = { showThreadEmojiLibrary = true },
                onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                onGroupRoom = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                onLiveStreamClick = { hostPubkey, dTag, relayHint ->
                    val route = buildString {
                        append("live_stream/$hostPubkey/${android.net.Uri.encode(dTag)}")
                        if (relayHint != null) append("?relayHint=${android.net.Uri.encode(relayHint)}")
                    }
                    navController.navigate(route)
                },
                fetchGroupPreview = { relayUrl, groupId -> groupListViewModel.fetchGroupPreview(relayUrl, groupId) },
                onAddEmojiSet = { pubkey, dTag -> feedViewModel.addSetToEmojiList(pubkey, dTag) },
                onRemoveEmojiSet = { pubkey, dTag -> feedViewModel.removeSetFromEmojiList(pubkey, dTag) },
                isEmojiSetAdded = { pubkey, dTag ->
                    val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pubkey, dTag)
                    feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                },
                canPrivateZapFor = { event ->
                    feedViewModel.hasLocalKeypair &&
                        feedViewModel.relayPool.hasDmRelays() &&
                        feedViewModel.relayListRepo.hasDmRelays(event.pubkey)
                }
            )

            if (showThreadEmojiLibrary) {
                com.darkwisp.app.ui.component.EmojiLibrarySheet(
                    currentEmojis = threadUnicodeEmojis,
                    customEmojiMap = threadResolvedEmojis,
                    onAddEmojis = { emojis ->
                        emojis.forEach { feedViewModel.customEmojiRepo.addUnicodeEmoji(it) }
                        if (emojis.isNotEmpty()) pendingEmojiReactCallback?.invoke(emojis.first())
                        pendingEmojiReactCallback = null
                    },
                    onCustomEmojiPick = { shortcode ->
                        pendingEmojiReactCallback?.invoke(":$shortcode:")
                        pendingEmojiReactCallback = null
                        showThreadEmojiLibrary = false
                    },
                    onDismiss = { showThreadEmojiLibrary = false; pendingEmojiReactCallback = null }
                )
            }
        }

        composable(
            Routes.HASHTAG_FEED,
            arguments = listOf(navArgument("tag") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedTag = backStackEntry.arguments?.getString("tag") ?: return@composable
            val tag = java.net.URLDecoder.decode(encodedTag, "UTF-8")
            val hashtagFeedViewModel: HashtagFeedViewModel = viewModel()
            LaunchedEffect(tag) {
                hashtagFeedViewModel.loadHashtag(
                    tag = tag,
                    relayPool = feedViewModel.relayPool,
                    eventRepo = feedViewModel.eventRepo,
                    muteRepo = feedViewModel.muteRepo,
                    outboxRouter = feedViewModel.outboxRouter,
                    relayScoreBoard = feedViewModel.relayScoreBoard
                )
            }
            var hashtagZapTarget by remember { mutableStateOf<NostrEvent?>(null) }
            val hashtagZapInProgress by feedViewModel.zapInProgress.collectAsState()
            var hashtagZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            val isHashtagNwcConnected = feedViewModel.activeWalletProvider.hasConnection()

            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    hashtagZapAnimatingIds = hashtagZapAnimatingIds + eventId
                    kotlinx.coroutines.delay(1500)
                    hashtagZapAnimatingIds = hashtagZapAnimatingIds - eventId
                }
            }

            if (hashtagZapTarget != null) {
                val hashtagZapRecipient = hashtagZapTarget!!.pubkey
                val hashtagUserHasDmRelays = feedViewModel.relayPool.hasDmRelays()
                var hashtagRecipientHasDmRelays by remember(hashtagZapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(hashtagZapRecipient))
                }
                if (hashtagUserHasDmRelays && !hashtagRecipientHasDmRelays) {
                    LaunchedEffect(hashtagZapRecipient) {
                        hashtagRecipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(hashtagZapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = isHashtagNwcConnected,
                    onDismiss = { hashtagZapTarget = null },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = hashtagZapTarget ?: return@ZapDialog
                        hashtagZapTarget = null
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    canPrivateZap = feedViewModel.hasLocalKeypair && hashtagUserHasDmRelays && hashtagRecipientHasDmRelays,
                    recipientPubkey = hashtagZapTarget?.pubkey,
                    recipientHasLud16 = (hashtagZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }

            val hashtagNoteActions = remember {
                com.darkwisp.app.ui.component.NoteActions(
                    onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                    onReply = { event ->
                        replyTarget = event
                        quoteTarget = null
                        composeViewModel.clear()
                        navController.navigate(Routes.COMPOSE)
                    },
                    onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                    onRepost = { event -> feedViewModel.sendRepost(event) },
                    onQuote = { event ->
                        quoteTarget = event
                        replyTarget = null
                        composeViewModel.clear()
                        navController.navigate(Routes.COMPOSE)
                    },
                    onZap = { event -> hashtagZapTarget = event },
                    onZapInstant = { event ->
                        if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                            val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                            val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                            feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                        } else {
                            hashtagZapTarget = event
                        }
                    },
                    onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                    onNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                    onAddToList = { eventId -> addToListEventId = eventId },
                    onFollowAuthor = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                    onBlockAuthor = { pubkey -> feedViewModel.blockUser(pubkey) },
                    onPin = { eventId -> feedViewModel.togglePin(eventId) },
                    isFollowing = { pubkey -> feedViewModel.contactRepo.isFollowing(pubkey) },
                    userPubkey = feedViewModel.getUserPubkey(),
                    nip05Repo = feedViewModel.nip05Repo,
                    onHashtagClick = { clickedTag ->
                        navController.navigate("hashtag/${java.net.URLEncoder.encode(clickedTag, "UTF-8")}")
                    },
                    onRelayClick = { url ->
                        feedViewModel.setSelectedRelay(url)
                        feedViewModel.setFeedType(FeedType.RELAY)
                        navController.popBackStack(Routes.FEED, inclusive = false)
                    },
                    onArticleClick = { kind, author, dTag ->
                        navController.navigate(addressableContentRoute(kind, author, dTag))
                    },
                    onCurationClick = { author, dTag, relayHints ->
                        navController.navigate(curationSetRoute(author, dTag, relayHints))
                    },
                    onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                    onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                    onGroupRoom = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                    groupMetadataProvider = { relayUrl, groupId -> feedViewModel.groupRepo.getRoom(relayUrl, groupId)?.metadata },
                    fetchGroupPreview = { relayUrl, groupId -> groupListViewModel.fetchGroupPreview(relayUrl, groupId) },
                    onAddEmojiSet = { pubkey, dTag -> feedViewModel.addSetToEmojiList(pubkey, dTag) },
                    onRemoveEmojiSet = { pubkey, dTag -> feedViewModel.removeSetFromEmojiList(pubkey, dTag) },
                    isEmojiSetAdded = { pubkey, dTag ->
                        val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pubkey, dTag)
                        feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                    },
                    resolvedEmojisProvider = { feedViewModel.customEmojiRepo.resolvedEmojis.value },
                    unicodeEmojisProvider = { feedViewModel.customEmojiRepo.sortedUnicodeEmojis.value }
                )
            }
            val interestSets by feedViewModel.interestRepo.sets.collectAsState()
            val interestSetsFetched by feedViewModel.interestSetsFetched.collectAsState()
            LaunchedEffect(Unit) {
                feedViewModel.fetchInterestSetsIfMissing()
            }
            HashtagFeedScreen(
                viewModel = hashtagFeedViewModel,
                eventRepo = feedViewModel.eventRepo,
                userPubkey = feedViewModel.getUserPubkey(),
                noteActions = hashtagNoteActions,
                interestSets = interestSets,
                interestSetsLoaded = interestSetsFetched,
                onFollowHashtag = { dTag -> feedViewModel.followHashtag(tag, dTag) },
                onUnfollowHashtag = { dTag -> feedViewModel.unfollowHashtag(tag, dTag) },
                onCreateDefaultSet = {
                    feedViewModel.createInterestSet("Interests")
                    feedViewModel.followHashtag(tag, "interests")
                },
                nip05Repo = feedViewModel.nip05Repo,
                translationRepo = feedViewModel.translationRepo,
                onHashtagPicker = {
                    feedViewModel.requestHashtagPicker()
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() },
                onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                zapAnimatingIds = hashtagZapAnimatingIds,
                zapInProgressIds = hashtagZapInProgress
            )
        }

        composable(
            Routes.HASHTAG_SET_FEED,
            arguments = listOf(
                navArgument("name") { type = NavType.StringType },
                navArgument("tags") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val encodedName = backStackEntry.arguments?.getString("name") ?: return@composable
            val encodedTags = backStackEntry.arguments?.getString("tags") ?: return@composable
            val name = java.net.URLDecoder.decode(encodedName, "UTF-8")
            val tags = java.net.URLDecoder.decode(encodedTags, "UTF-8").split(",").filter { it.isNotBlank() }
            if (tags.isEmpty()) return@composable

            val hashtagFeedViewModel: HashtagFeedViewModel = viewModel()
            LaunchedEffect(tags) {
                hashtagFeedViewModel.loadHashtags(
                    tags = tags,
                    name = name,
                    relayPool = feedViewModel.relayPool,
                    eventRepo = feedViewModel.eventRepo,
                    muteRepo = feedViewModel.muteRepo,
                    outboxRouter = feedViewModel.outboxRouter,
                    relayScoreBoard = feedViewModel.relayScoreBoard
                )
            }
            var setFeedZapTarget by remember { mutableStateOf<NostrEvent?>(null) }
            val setFeedZapInProgress by feedViewModel.zapInProgress.collectAsState()
            var setFeedZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            val isSetFeedNwcConnected = feedViewModel.activeWalletProvider.hasConnection()

            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    setFeedZapAnimatingIds = setFeedZapAnimatingIds + eventId
                    kotlinx.coroutines.delay(1500)
                    setFeedZapAnimatingIds = setFeedZapAnimatingIds - eventId
                }
            }

            if (setFeedZapTarget != null) {
                val setFeedZapRecipient = setFeedZapTarget!!.pubkey
                val setFeedUserHasDmRelays = feedViewModel.relayPool.hasDmRelays()
                var setFeedRecipientHasDmRelays by remember(setFeedZapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(setFeedZapRecipient))
                }
                if (setFeedUserHasDmRelays && !setFeedRecipientHasDmRelays) {
                    LaunchedEffect(setFeedZapRecipient) {
                        setFeedRecipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(setFeedZapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = isSetFeedNwcConnected,
                    onDismiss = { setFeedZapTarget = null },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = setFeedZapTarget ?: return@ZapDialog
                        setFeedZapTarget = null
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    canPrivateZap = feedViewModel.hasLocalKeypair && setFeedUserHasDmRelays && setFeedRecipientHasDmRelays,
                    recipientPubkey = setFeedZapTarget?.pubkey,
                    recipientHasLud16 = (setFeedZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }

            val setFeedNoteActions = remember {
                com.darkwisp.app.ui.component.NoteActions(
                    onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                    onReply = { event ->
                        replyTarget = event
                        quoteTarget = null
                        composeViewModel.clear()
                        navController.navigate(Routes.COMPOSE)
                    },
                    onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                    onRepost = { event -> feedViewModel.sendRepost(event) },
                    onQuote = { event ->
                        quoteTarget = event
                        replyTarget = null
                        composeViewModel.clear()
                        navController.navigate(Routes.COMPOSE)
                    },
                    onZap = { event -> setFeedZapTarget = event },
                    onZapInstant = { event ->
                        if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                            val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                            val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                            feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                        } else {
                            setFeedZapTarget = event
                        }
                    },
                    onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                    onNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                    onAddToList = { eventId -> addToListEventId = eventId },
                    onFollowAuthor = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                    onBlockAuthor = { pubkey -> feedViewModel.blockUser(pubkey) },
                    onPin = { eventId -> feedViewModel.togglePin(eventId) },
                    isFollowing = { pubkey -> feedViewModel.contactRepo.isFollowing(pubkey) },
                    userPubkey = feedViewModel.getUserPubkey(),
                    nip05Repo = feedViewModel.nip05Repo,
                    onHashtagClick = { clickedTag ->
                        navController.navigate("hashtag/${java.net.URLEncoder.encode(clickedTag, "UTF-8")}")
                    },
                    onRelayClick = { url ->
                        feedViewModel.setSelectedRelay(url)
                        feedViewModel.setFeedType(FeedType.RELAY)
                        navController.popBackStack(Routes.FEED, inclusive = false)
                    },
                    onArticleClick = { kind, author, dTag ->
                        navController.navigate(addressableContentRoute(kind, author, dTag))
                    },
                    onCurationClick = { author, dTag, relayHints ->
                        navController.navigate(curationSetRoute(author, dTag, relayHints))
                    },
                    onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                    onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                    onGroupRoom = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                    groupMetadataProvider = { relayUrl, groupId -> feedViewModel.groupRepo.getRoom(relayUrl, groupId)?.metadata },
                    fetchGroupPreview = { relayUrl, groupId -> groupListViewModel.fetchGroupPreview(relayUrl, groupId) },
                    onAddEmojiSet = { pubkey, dTag -> feedViewModel.addSetToEmojiList(pubkey, dTag) },
                    onRemoveEmojiSet = { pubkey, dTag -> feedViewModel.removeSetFromEmojiList(pubkey, dTag) },
                    isEmojiSetAdded = { pubkey, dTag ->
                        val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pubkey, dTag)
                        feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                    },
                    resolvedEmojisProvider = { feedViewModel.customEmojiRepo.resolvedEmojis.value },
                    unicodeEmojisProvider = { feedViewModel.customEmojiRepo.sortedUnicodeEmojis.value }
                )
            }
            val interestSets by feedViewModel.interestRepo.sets.collectAsState()
            val interestSetsFetched by feedViewModel.interestSetsFetched.collectAsState()
            LaunchedEffect(Unit) {
                feedViewModel.fetchInterestSetsIfMissing()
            }
            HashtagFeedScreen(
                viewModel = hashtagFeedViewModel,
                eventRepo = feedViewModel.eventRepo,
                userPubkey = feedViewModel.getUserPubkey(),
                noteActions = setFeedNoteActions,
                interestSets = interestSets,
                interestSetsLoaded = interestSetsFetched,
                onFollowHashtag = { dTag -> tags.forEach { feedViewModel.followHashtag(it, dTag) } },
                onUnfollowHashtag = { dTag -> tags.forEach { feedViewModel.unfollowHashtag(it, dTag) } },
                onCreateDefaultSet = {
                    feedViewModel.createInterestSet("Interests")
                    tags.forEach { feedViewModel.followHashtag(it, "interests") }
                },
                nip05Repo = feedViewModel.nip05Repo,
                translationRepo = feedViewModel.translationRepo,
                onHashtagPicker = {
                    feedViewModel.requestHashtagPicker()
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() },
                onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                zapAnimatingIds = setFeedZapAnimatingIds,
                zapInProgressIds = setFeedZapInProgress
            )
        }


        composable(
            Routes.CURATION_SET,
            arguments = listOf(
                navArgument("author") { type = NavType.StringType },
                navArgument("dTag") { type = NavType.StringType },
                navArgument("relayHints") { type = NavType.StringType; defaultValue = "" }
            )
        ) { backStackEntry ->
            val author = backStackEntry.arguments?.getString("author") ?: return@composable
            val relayHints = backStackEntry.arguments?.getString("relayHints")
                ?.split(",")?.map { it.trim() }
                ?.filter { it.startsWith("wss://") || it.startsWith("ws://") }
                .orEmpty()
            val dTag = java.net.URLDecoder.decode(
                backStackEntry.arguments?.getString("dTag") ?: return@composable, "UTF-8"
            )
            CurationSetScreen(
                eventRepo = feedViewModel.eventRepo,
                author = author,
                dTag = dTag,
                relayHints = relayHints,
                onBack = { navController.popBackStack() },
                onOpenArticle = { kind, itemAuthor, itemDTag ->
                    navController.navigate(addressableContentRoute(kind, itemAuthor, itemDTag))
                },
                onOpenNote = { eventId -> navController.navigate("thread/$eventId") }
            )
        }

        composable(
            Routes.ARTICLE,
            arguments = listOf(
                navArgument("kind") { type = NavType.IntType },
                navArgument("author") { type = NavType.StringType },
                navArgument("dTag") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val kind = backStackEntry.arguments?.getInt("kind") ?: return@composable
            val author = backStackEntry.arguments?.getString("author") ?: return@composable
            val dTag = java.net.URLDecoder.decode(
                backStackEntry.arguments?.getString("dTag") ?: return@composable, "UTF-8"
            )
            val articleViewModel: ArticleViewModel = viewModel()
            LaunchedEffect(kind, author, dTag) {
                articleViewModel.loadArticle(kind, author, dTag, feedViewModel.eventRepo)
                var articleEvent = feedViewModel.eventRepo.findAddressableEvent(kind, author, dTag)
                var waitedMs = 0
                while (articleEvent == null && waitedMs < 8_500) {
                    kotlinx.coroutines.delay(200)
                    waitedMs += 200
                    articleEvent = feedViewModel.eventRepo.findAddressableEvent(kind, author, dTag)
                }
                articleViewModel.loadComments(
                    kind = kind,
                    author = author,
                    dTag = dTag,
                    articleEventId = articleEvent?.id,
                    eventRepo = feedViewModel.eventRepo,
                    relayPool = feedViewModel.relayPool,
                    outboxRouter = feedViewModel.outboxRouter,
                    subManager = feedViewModel.subManager,
                    metadataFetcher = feedViewModel.metadataFetcher,
                    topRelayUrls = feedViewModel.getScoredRelays().take(5).map { it.url },
                    relayListRepo = feedViewModel.relayListRepo,
                    relayHintStore = feedViewModel.relayHintStore
                )
            }
            var articleZapTarget by remember { mutableStateOf<com.darkwisp.app.nostr.NostrEvent?>(null) }
            val articleZapInProgress by feedViewModel.zapInProgress.collectAsState()
            var articleZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            val isNwcConnected = feedViewModel.activeWalletProvider.hasConnection()
            val articleSetListedIds by feedViewModel.bookmarkSetRepo.allListedEventIds.collectAsState()
            val articleBookmarkedIds by feedViewModel.bookmarkRepo.bookmarkedIds.collectAsState()
            val articleListedIds = remember(articleSetListedIds, articleBookmarkedIds) { articleSetListedIds + articleBookmarkedIds }
            val articlePinnedIds by feedViewModel.pinRepo.pinnedIds.collectAsState()
            val articleResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val articleUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
            var showArticleEmojiLibrary by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    articleZapAnimatingIds = articleZapAnimatingIds + eventId
                    kotlinx.coroutines.delay(1500)
                    articleZapAnimatingIds = articleZapAnimatingIds - eventId
                }
            }

            if (articleZapTarget != null) {
                val zapRecipient = articleZapTarget!!.pubkey
                val articleUserHasDmRelays = feedViewModel.relayPool.hasDmRelays()
                var articleRecipientHasDmRelays by remember(zapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(zapRecipient))
                }
                if (articleUserHasDmRelays && !articleRecipientHasDmRelays) {
                    LaunchedEffect(zapRecipient) {
                        articleRecipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(zapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = isNwcConnected,
                    onDismiss = { articleZapTarget = null },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = articleZapTarget ?: return@ZapDialog
                        articleZapTarget = null
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    canPrivateZap = feedViewModel.hasLocalKeypair && articleUserHasDmRelays && articleRecipientHasDmRelays,
                    recipientPubkey = articleZapTarget?.pubkey,
                    recipientHasLud16 = (articleZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }

            val articleNoteActions = remember {
                com.darkwisp.app.ui.component.NoteActions(
                    onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                    onReply = { event ->
                        replyTarget = event
                        quoteTarget = null
                        composeViewModel.clear()
                        navController.navigate(Routes.COMPOSE)
                    },
                    onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                    onRepost = { event -> feedViewModel.sendRepost(event) },
                    onQuote = { event ->
                        quoteTarget = event
                        replyTarget = null
                        composeViewModel.clear()
                        navController.navigate(Routes.COMPOSE)
                    },
                    onZap = { event -> articleZapTarget = event },
                    onZapInstant = { event ->
                        if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                            val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                            val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                            feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                        } else {
                            articleZapTarget = event
                        }
                    },
                    onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                    onNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                    onAddToList = { eventId -> addToListEventId = eventId },
                    onFollowAuthor = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                    onBlockAuthor = { pubkey -> feedViewModel.blockUser(pubkey) },
                    onPin = { eventId -> feedViewModel.togglePin(eventId) },
                    isFollowing = { pubkey -> feedViewModel.contactRepo.isFollowing(pubkey) },
                    userPubkey = feedViewModel.getUserPubkey(),
                    nip05Repo = feedViewModel.nip05Repo,
                    onHashtagClick = { tag ->
                        navController.navigate("hashtag/${java.net.URLEncoder.encode(tag, "UTF-8")}")
                    },
                    onArticleClick = { k, a, d ->
                        navController.navigate(addressableContentRoute(k, a, d))
                    },
                    onCurationClick = { author, dTag, relayHints ->
                        navController.navigate(curationSetRoute(author, dTag, relayHints))
                    },
                    onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                    onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                    onGroupRoom = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                    groupMetadataProvider = { relayUrl, groupId -> feedViewModel.groupRepo.getRoom(relayUrl, groupId)?.metadata },
                    fetchGroupPreview = { relayUrl, groupId -> groupListViewModel.fetchGroupPreview(relayUrl, groupId) },
                    onAddEmojiSet = { pubkey, dTag -> feedViewModel.addSetToEmojiList(pubkey, dTag) },
                    onRemoveEmojiSet = { pubkey, dTag -> feedViewModel.removeSetFromEmojiList(pubkey, dTag) },
                    isEmojiSetAdded = { pubkey, dTag ->
                        val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pubkey, dTag)
                        feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                    },
                    resolvedEmojisProvider = { feedViewModel.customEmojiRepo.resolvedEmojis.value },
                    unicodeEmojisProvider = { feedViewModel.customEmojiRepo.sortedUnicodeEmojis.value },
                    onOpenEmojiLibrary = { showArticleEmojiLibrary = true }
                )
            }

            ArticleScreen(
                viewModel = articleViewModel,
                eventRepo = feedViewModel.eventRepo,
                translationRepository = feedViewModel.translationRepo,
                onEditArticle = { event ->
                    articleComposerViewModel.loadExisting(event)
                    navController.navigate(Routes.ARTICLE_COMPOSER)
                },
                onBack = { navController.popBackStack() },
                onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                onHashtagClick = { tag ->
                    navController.navigate("hashtag/${java.net.URLEncoder.encode(tag, "UTF-8")}")
                },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                onRepost = { event -> feedViewModel.sendRepost(event) },
                onQuote = { event ->
                    quoteTarget = event
                    replyTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onZap = { event -> articleZapTarget = event },
                onZapInstant = { event ->
                    if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                        val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                        val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                        feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                    } else {
                        articleZapTarget = event
                    }
                },
                onAddToList = { eventId -> addToListEventId = eventId },
                noteActions = articleNoteActions,
                zapAnimatingIds = articleZapAnimatingIds,
                zapInProgressIds = articleZapInProgress,
                listedIds = articleListedIds,
                pinnedIds = articlePinnedIds,
                userPubkey = feedViewModel.getUserPubkey(),
                resolvedEmojis = articleResolvedEmojis,
                unicodeEmojis = articleUnicodeEmojis,
                onOpenEmojiLibrary = { showArticleEmojiLibrary = true }
            )

            if (showArticleEmojiLibrary) {
                com.darkwisp.app.ui.component.EmojiLibrarySheet(
                    currentEmojis = articleUnicodeEmojis,
                    customEmojiMap = articleResolvedEmojis,
                    onAddEmojis = { emojis ->
                        emojis.forEach { feedViewModel.customEmojiRepo.addUnicodeEmoji(it) }
                        if (emojis.isNotEmpty()) pendingEmojiReactCallback?.invoke(emojis.first())
                        pendingEmojiReactCallback = null
                    },
                    onCustomEmojiPick = { shortcode ->
                        pendingEmojiReactCallback?.invoke(":$shortcode:")
                        pendingEmojiReactCallback = null
                        showArticleEmojiLibrary = false
                    },
                    onDismiss = { showArticleEmojiLibrary = false; pendingEmojiReactCallback = null }
                )
            }
        }

        composable(
            Routes.LIVE_STREAM,
            arguments = listOf(
                navArgument("hostPubkey") { type = NavType.StringType },
                navArgument("dTag") { type = NavType.StringType },
                navArgument("relayHint") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val hostPubkey = backStackEntry.arguments?.getString("hostPubkey") ?: return@composable
            val dTag = java.net.URLDecoder.decode(
                backStackEntry.arguments?.getString("dTag") ?: return@composable, "UTF-8"
            )
            val relayHint = backStackEntry.arguments?.getString("relayHint")?.let {
                java.net.URLDecoder.decode(it, "UTF-8")
            }
            val naddrHints = listOfNotNull(relayHint)
            val liveStreamViewModel: LiveStreamViewModel = viewModel()
            LaunchedEffect(hostPubkey, dTag) {
                liveStreamViewModel.init(
                    hostPubkey, dTag, feedViewModel.liveStreamRepo,
                    feedViewModel.relayPool, feedViewModel.relayListRepo,
                    feedViewModel.outboxRouter, feedViewModel.subManager,
                    feedViewModel.contactRepo, naddrHints
                )
            }
            DisposableEffect(hostPubkey, dTag) {
                onDispose { liveStreamViewModel.cleanup(feedViewModel.relayPool) }
            }
            val liveResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val liveUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
            val liveZapVersion by feedViewModel.eventRepo.zapVersion.collectAsState()
            val liveZapInProgress by feedViewModel.zapInProgress.collectAsState()
            val liveStreamZapTotal by liveStreamViewModel.streamZapTotal.collectAsState()
            var liveZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            var liveZapTarget by remember { mutableStateOf<NostrEvent?>(null) }
            var liveZapRecipientOverride by remember { mutableStateOf<String?>(null) }
            var liveZapATag by remember { mutableStateOf<String?>(null) }
            var liveZapError by remember { mutableStateOf<String?>(null) }
            val isNwcConnected = feedViewModel.activeWalletProvider.hasConnection()
            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    liveZapAnimatingIds = liveZapAnimatingIds + eventId
                    kotlinx.coroutines.delay(1500)
                    liveZapAnimatingIds = liveZapAnimatingIds - eventId
                }
            }
            LaunchedEffect(Unit) {
                feedViewModel.zapError.collect { error ->
                    liveZapError = error
                }
            }
            if (liveZapError != null) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { liveZapError = null },
                    title = { androidx.compose.material3.Text("Zap Failed") },
                    text = { androidx.compose.material3.Text(liveZapError ?: "") },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { liveZapError = null }) {
                            androidx.compose.material3.Text("OK")
                        }
                    }
                )
            }
            if (liveZapTarget != null) {
                val zapRecipient = liveZapRecipientOverride ?: liveZapTarget!!.pubkey
                var recipientHasDmRelays by remember(zapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(zapRecipient))
                }
                if (feedViewModel.relayPool.hasDmRelays() && !recipientHasDmRelays) {
                    LaunchedEffect(zapRecipient) {
                        recipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(zapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = isNwcConnected,
                    onDismiss = { liveZapTarget = null; liveZapRecipientOverride = null; liveZapATag = null },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = liveZapTarget ?: return@ZapDialog
                        val recipientPubkey = liveZapRecipientOverride
                        val aTag = liveZapATag
                        liveZapTarget = null
                        liveZapRecipientOverride = null
                        liveZapATag = null
                        // Include stream chat relays so the receipt arrives on relays
                        // the streamer and chat room are subscribed to
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate,
                            extraRelayHints = liveStreamViewModel.chatRelays,
                            recipientOverride = recipientPubkey,
                            eventATag = aTag)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    // DIP-03 needs a concrete note id for the ephemeral key
                    // derivation; live-stream zaps target an addressable event
                    // (a-tag) instead, so private zaps don't apply here.
                    canPrivateZap = false,
                    // Live streams: use the streamer override pubkey when set
                    // (the chat host is what's interesting to identify), else
                    // fall back to the post author.
                    recipientPubkey = liveZapRecipientOverride ?: liveZapTarget?.pubkey,
                    recipientHasLud16 = (liveZapRecipientOverride ?: liveZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }
            val streamActivityEventId = remember(hostPubkey, dTag) {
                feedViewModel.eventRepo.findAddressableEvent(
                    com.darkwisp.app.nostr.Nip53.KIND_LIVE_ACTIVITY, hostPubkey, dTag
                )?.id
            }
            LiveStreamScreen(
                viewModel = liveStreamViewModel,
                eventRepo = feedViewModel.eventRepo,
                signer = activeSigner,
                myPubkey = feedViewModel.getUserPubkey(),
                onBack = { navController.popBackStack() },
                onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                onFullScreenVideo = { url, positionMs ->
                    pipFullScreenVideoUrl = url
                    pipFullScreenStartPosition = positionMs
                    pipFullScreenPlayer = null
                    pipFullScreenAspectRatio = 16f / 9f
                },
                resolvedEmojis = liveResolvedEmojis,
                unicodeEmojis = liveUnicodeEmojis,
                onFollowAuthor = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                onBlockAuthor = { pubkey -> feedViewModel.blockUser(pubkey) },
                isFollowing = { pubkey -> feedViewModel.contactRepo.isFollowing(pubkey) },
                onEmojiUsed = { feedViewModel.customEmojiRepo.recordEmojiUsage(it) },
                onZap = { messageId, senderPubkey ->
                    // Create a minimal event for the zap sender to target
                    val chatEvent = feedViewModel.eventRepo.getEvent(messageId)
                    if (chatEvent != null) liveZapTarget = chatEvent
                },
                onZapStream = {
                    // Target the 30311 activity event for stream-level zaps.
                    // The event pubkey is the stream provider — the actual streamer
                    // is in the p-tag with role "Host", so override the recipient.
                    // Per NIP-57, use "a" tag (not "e") for parameterized replaceable events.
                    val activityEvent = feedViewModel.eventRepo.findAddressableEvent(
                        com.darkwisp.app.nostr.Nip53.KIND_LIVE_ACTIVITY, hostPubkey, dTag
                    )
                    if (activityEvent != null) {
                        liveZapTarget = activityEvent
                        val activity = liveStreamViewModel.activity.value
                        liveZapRecipientOverride = activity?.streamerPubkey ?: activity?.hostPubkey
                        liveZapATag = com.darkwisp.app.nostr.Nip53.aTagValue(hostPubkey, dTag)
                    }
                },
                streamZapTotal = liveStreamZapTotal,
                streamActivityEventId = streamActivityEventId,
                zapVersion = liveZapVersion,
                zapAnimatingIds = liveZapAnimatingIds,
                zapInProgressIds = liveZapInProgress
            )
        }

        composable(Routes.SAFETY) {
            SafetyScreen(
                muteRepo = feedViewModel.muteRepo,
                profileRepo = feedViewModel.profileRepo,
                profileVersion = feedViewModel.eventRepo.profileVersion,
                fetchProfile = { feedViewModel.forceProfileFetch(it) },
                onBack = { navController.popBackStack() },
                onChanged = { feedViewModel.updateMutedWords() },
                safetyPrefs = feedViewModel.safetyPrefs,
                cachedNetwork = feedViewModel.extendedNetworkRepo.cachedNetwork,
                isNetworkReady = { feedViewModel.extendedNetworkRepo.isNetworkReady() },
                onNavigateToSocialGraph = { navController.navigate(Routes.SOCIAL_GRAPH) },
                onWotToggled = { feedViewModel.eventRepo.rebuildFeedFromCache() }
            )
        }

        composable(Routes.POW_SETTINGS) {
            PowSettingsScreen(
                powPrefs = feedViewModel.powPrefs,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SETTINGS) {
            SettingsHubScreen(
                onBack = { navController.popBackStack() },
                onInterface = { navController.navigate(Routes.INTERFACE_SETTINGS) },
                onTranslations = { navController.navigate(Routes.TRANSLATION_SETTINGS) },
                onNotifications = { navController.navigate(Routes.NOTIFICATION_SETTINGS) },
                onRelays = { navController.navigate(Routes.RELAYS) },
                onMediaServers = { navController.navigate(Routes.BLOSSOM_SERVERS) },
                onMediaCenter = { navController.navigate(Routes.MEDIA_CENTER) },
                onLivingMark = { navController.navigate(Routes.LIVING_MARK) },
                onKeys = { navController.navigate(Routes.KEYS) },
                onSafety = { navController.navigate(Routes.SAFETY) },
                onPow = { navController.navigate(Routes.POW_SETTINGS) },
                onSocialGraph = { navController.navigate(Routes.SOCIAL_GRAPH) },
                onCustomEmojis = { navController.navigate(Routes.CUSTOM_EMOJIS) },
                onPaymentTargets = { navController.navigate(Routes.PAYMENT_TARGETS) },
                onRelayHealth = { navController.navigate(Routes.RELAY_HEALTH) },
                onConsole = { navController.navigate(Routes.CONSOLE) }
            )
        }


        composable(Routes.NOTIFICATION_SETTINGS) {
            val currentPubkey = feedViewModel.getUserPubkey().orEmpty()
            val readRelays = if (currentPubkey.isNotBlank()) {
                feedViewModel.relayListRepo.getReadRelays(currentPubkey)
                    ?: feedViewModel.getRelayUrls()
            } else emptyList()
            val dmRelays = if (currentPubkey.isNotBlank()) {
                feedViewModel.relayListRepo.getDmRelays(currentPubkey)
                    ?: feedViewModel.keyRepo.getDmRelays()
            } else emptyList()
            val notifiedGroups = feedViewModel.groupRepo.getNotifiedGroupKeys()
            NotificationSettingsScreen(
                userPubkey = currentPubkey,
                readRelays = readRelays,
                dmRelays = dmRelays,
                notifiedNip29Groups = notifiedGroups,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.TRANSLATION_SETTINGS) {
            TranslationSettingsScreen(
                interfacePrefs = feedViewModel.interfacePrefs,
                translationRepository = feedViewModel.translationRepo,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.INTERFACE_SETTINGS) {
            val context = LocalContext.current
            val app = context.applicationContext as android.app.Application
            val interfacePrefs = feedViewModel.interfacePrefs
            InterfaceScreen(
                application = app,
                interfacePrefs = interfacePrefs,
                onBack = { navController.popBackStack() },
                onChanged = onInterfaceChanged,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onLegacyDmChanged = { feedViewModel.refreshDmsAndNotifications() },
                onReplaySwipeTutorial = { navController.navigate("swipe_tutorial") }
            )
        }

        composable(Routes.PAYMENT_TARGETS) {
            // State stays on WalletViewModel (already app-scoped above) so the
            // publish path is unchanged; only the entry point moved to Settings.
            PaymentTargetsScreen(
                targets = walletViewModel.paymentTargets.collectAsState().value,
                isLoading = walletViewModel.paymentTargetsLoading.collectAsState().value,
                error = walletViewModel.paymentTargetsError.collectAsState().value,
                isDirty = walletViewModel.paymentTargetsDirty.collectAsState().value,
                onLoad = { walletViewModel.loadPaymentTargets() },
                onAdd = { type, authority -> walletViewModel.addPaymentTarget(type, authority) },
                onRemove = { walletViewModel.removePaymentTarget(it) },
                onSave = { walletViewModel.publishPaymentTargets() },
                onBack = { navController.popBackStack() },
                profileLightningAddress = feedViewModel.getUserPubkey()
                    ?.let { feedViewModel.profileRepo.get(it)?.lud16 }
            )
        }

        composable(Routes.CUSTOM_EMOJIS) {
            val emojiUploadScope = androidx.compose.runtime.rememberCoroutineScope()
            CustomEmojiScreen(
                customEmojiRepo = feedViewModel.customEmojiRepo,
                onBack = { navController.popBackStack() },
                onCreateSet = { name, emojis -> feedViewModel.createEmojiSet(name, emojis) },
                onUpdateSet = { dTag, title, emojis -> feedViewModel.updateEmojiSet(dTag, title, emojis) },
                onDeleteSet = { dTag -> feedViewModel.deleteEmojiSet(dTag) },
                onPublishEmojiList = { emojis, refs -> feedViewModel.publishUserEmojiList(emojis, refs) },
                onAddSet = { pubkey, dTag -> feedViewModel.addSetToEmojiList(pubkey, dTag) },
                onRemoveSet = { pubkey, dTag -> feedViewModel.removeSetFromEmojiList(pubkey, dTag) },
                onUploadEmoji = { contentResolver, uri, onResult ->
                    emojiUploadScope.launch {
                        try {
                            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: throw Exception("Cannot read file")
                            val mimeType = contentResolver.getType(uri) ?: "image/png"
                            val ext = mimeType.substringAfter("/", "png")
                            val url = feedViewModel.blossomRepo.uploadMedia(bytes, mimeType, ext, feedViewModel.signer)
                            onResult(url)
                        } catch (e: Exception) {
                            android.util.Log.e("CustomEmoji", "Upload failed: ${e.message}")
                            onResult("")
                        }
                    }
                }
            )
        }

        composable(Routes.CONSOLE) {
            consoleViewModel.init(feedViewModel.relayPool)
            ConsoleScreen(
                viewModel = consoleViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.RELAY_HEALTH) {
            relayHealthViewModel.init(
                feedViewModel.relayPool,
                feedViewModel.healthTracker,
                feedViewModel.relayInfoRepo,
                feedViewModel.eventRepo,
                feedViewModel.relayScoreBoard
            )
            RelayHealthScreen(
                viewModel = relayHealthViewModel,
                onBack = { navController.popBackStack() },
                onRelayDetail = { url ->
                    navController.navigate("relay_detail/${java.net.URLEncoder.encode(url, "UTF-8")}")
                }
            )
        }

        composable(Routes.SOCIAL_GRAPH) {
            SocialGraphScreen(
                extendedNetworkRepo = feedViewModel.extendedNetworkRepo,
                profileRepo = feedViewModel.profileRepo,
                socialGraphDb = feedViewModel.socialGraphDb,
                userPubkey = feedViewModel.getUserPubkey(),
                onBack = { navController.popBackStack() },
                onNavigateToProfile = { pubkey ->
                    navController.navigate("profile/$pubkey")
                },
                onNetworkDiscovered = {
                    feedViewModel.integrateExtendedNetwork()
                }
            )
        }

        composable(
            Routes.RELAY_DETAIL,
            arguments = listOf(navArgument("relayUrl") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedUrl = backStackEntry.arguments?.getString("relayUrl") ?: return@composable
            val relayUrl = java.net.URLDecoder.decode(encodedUrl, "UTF-8")
            val consoleLog by feedViewModel.relayPool.consoleLog.collectAsState()
            val profileVersion by feedViewModel.eventRepo.profileVersion.collectAsState()
            val operatorPubkey = feedViewModel.relayInfoRepo.getInfo(relayUrl)?.pubkey
            val operatorProfile = remember(operatorPubkey, profileVersion) {
                operatorPubkey?.let { feedViewModel.eventRepo.getProfileData(it) }
            }
            // Queue profile fetch for operator if needed
            LaunchedEffect(operatorPubkey) {
                if (operatorPubkey != null && feedViewModel.eventRepo.getProfileData(operatorPubkey) == null) {
                    feedViewModel.forceProfileFetch(operatorPubkey)
                }
            }
            val favoriteRelays by feedViewModel.relaySetRepo.favoriteRelays.collectAsState()
            val relaySets by feedViewModel.relaySetRepo.ownRelaySets.collectAsState()
            RelayDetailScreen(
                relayUrl = relayUrl,
                relayInfoRepo = feedViewModel.relayInfoRepo,
                healthTracker = feedViewModel.healthTracker,
                consoleEntries = consoleLog,
                operatorProfile = operatorProfile,
                isFavorite = relayUrl in favoriteRelays,
                relaySets = relaySets,
                onBack = { navController.popBackStack() },
                onOperatorClick = if (operatorPubkey != null) {{ navController.navigate("profile/$operatorPubkey") }} else null,
                onToggleFavorite = { feedViewModel.toggleFavoriteRelay(relayUrl) },
                onAddToRelaySet = { dTag -> feedViewModel.addRelayToSet(relayUrl, dTag) },
                onCreateRelaySet = { name ->
                    feedViewModel.createRelaySet(name, setOf(relayUrl))
                }
            )
        }

        composable(Routes.KEYS) {
            KeysScreen(
                keyRepository = authViewModel.keyRepo,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            Routes.LIST_DETAIL,
            arguments = listOf(
                navArgument("pubkey") { type = NavType.StringType },
                navArgument("dTag") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val listPubkey = backStackEntry.arguments?.getString("pubkey") ?: return@composable
            val dTag = backStackEntry.arguments?.getString("dTag") ?: return@composable
            val isOwnList = listPubkey == feedViewModel.getUserPubkey()

            LaunchedEffect(listPubkey) {
                feedViewModel.fetchUserLists(listPubkey)
            }

            val ownLists by feedViewModel.listRepo.ownLists.collectAsState()
            val followSet = remember(ownLists, listPubkey, dTag) {
                feedViewModel.listRepo.getList(listPubkey, dTag)
            }

            ListScreen(
                followSet = followSet,
                eventRepo = feedViewModel.eventRepo,
                isOwnList = isOwnList,
                onBack = { navController.popBackStack() },
                onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                onRemoveMember = if (isOwnList) { pubkey ->
                    feedViewModel.removeFromList(dTag, pubkey)
                } else null,
                onAddMember = if (isOwnList) { pubkey ->
                    feedViewModel.addToList(dTag, pubkey)
                } else null,
                onUseAsFeed = {
                    followSet?.let {
                        feedViewModel.setSelectedList(it)
                        feedViewModel.setFeedType(FeedType.LIST)
                        navController.navigate(Routes.FEED) {
                            popUpTo(Routes.FEED) { inclusive = true }
                        }
                    }
                },
                onDeleteList = if (isOwnList) {{
                    feedViewModel.deleteList(dTag)
                    navController.popBackStack()
                }} else null,
                onFollowAll = if (!isOwnList) { members ->
                    feedViewModel.followAll(members)
                } else null,
                contactRepo = feedViewModel.contactRepo
            )
        }

        composable(Routes.LISTS_HUB) {
            ListsHubScreen(
                listRepo = feedViewModel.listRepo,
                bookmarkSetRepo = feedViewModel.bookmarkSetRepo,
                bookmarkRepo = feedViewModel.bookmarkRepo,
                eventRepo = feedViewModel.eventRepo,
                onBack = { navController.popBackStack() },
                onListDetail = { list ->
                    navController.navigate("list/${list.pubkey}/${list.dTag}")
                },
                onBookmarkSetDetail = { set ->
                    navController.navigate("bookmark_set/${set.pubkey}/${set.dTag}")
                },
                onBookmarksClick = { navController.navigate(Routes.BOOKMARKS) },
                onCreateList = { name, isPrivate -> feedViewModel.createList(name, isPrivate) },
                onCreateBookmarkSet = { name, isPrivate -> feedViewModel.createBookmarkSet(name, isPrivate) },
                onDeleteList = { dTag -> feedViewModel.deleteList(dTag) },
                onDeleteBookmarkSet = { dTag -> feedViewModel.deleteBookmarkSet(dTag) }
            )
        }

        composable(Routes.BOOKMARKS) {
            val bookmarkedIds by feedViewModel.bookmarkRepo.bookmarkedIds.collectAsState()

            LaunchedEffect(Unit) {
                feedViewModel.fetchBookmarkEvents()
            }

            BookmarksScreen(
                bookmarkedIds = bookmarkedIds,
                eventRepo = feedViewModel.eventRepo,
                userPubkey = feedViewModel.getUserPubkey(),
                onBack = { navController.popBackStack() },
                onNoteClick = { event -> navController.navigate("thread/${event.id}") },
                onQuotedNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                onRemoveBookmark = { eventId -> feedViewModel.removeBookmark(eventId) },
                onToggleFollow = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                onBlockUser = { pubkey -> feedViewModel.blockUser(pubkey) },
                translationRepo = feedViewModel.translationRepo,
                onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) }
            )
        }

        composable(
            Routes.BOOKMARK_SET_DETAIL,
            arguments = listOf(
                navArgument("pubkey") { type = NavType.StringType },
                navArgument("dTag") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val setPubkey = backStackEntry.arguments?.getString("pubkey") ?: return@composable
            val dTag = backStackEntry.arguments?.getString("dTag") ?: return@composable
            val isOwnList = setPubkey == feedViewModel.getUserPubkey()

            LaunchedEffect(dTag) {
                feedViewModel.fetchBookmarkSetEvents(dTag)
            }

            val ownSets by feedViewModel.bookmarkSetRepo.ownSets.collectAsState()
            val bookmarkSet = remember(ownSets, setPubkey, dTag) {
                feedViewModel.bookmarkSetRepo.getSet(setPubkey, dTag)
            }

            BookmarkSetScreen(
                bookmarkSet = bookmarkSet,
                eventRepo = feedViewModel.eventRepo,
                userPubkey = feedViewModel.getUserPubkey(),
                isOwnList = isOwnList,
                onBack = { navController.popBackStack() },
                onDeleteList = if (isOwnList) {{
                    feedViewModel.deleteBookmarkSet(dTag)
                    navController.popBackStack()
                }} else null,
                onNoteClick = { event -> navController.navigate("thread/${event.id}") },
                onQuotedNoteClick = { eventId ->
                    val referencedEvent = feedViewModel.eventRepo.getEvent(eventId)
                    if (referencedEvent != null && com.darkwisp.app.nostr.Stories.isStoryEvent(referencedEvent)) {
                        navController.navigate("story_view/$eventId")
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onReact = { event, emoji -> feedViewModel.toggleReaction(event, emoji) },
                onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                onRemoveFromSet = if (isOwnList) { eventId ->
                    feedViewModel.removeNoteFromBookmarkSet(dTag, eventId)
                } else null,
                onToggleFollow = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                onBlockUser = { pubkey -> feedViewModel.blockUser(pubkey) },
                translationRepo = feedViewModel.translationRepo,
                 onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                priceTracker = marketplaceWatchlistPriceTracker
            )
        }

        composable(Routes.ONBOARDING_PROFILE) {
            val onBack: () -> Unit = {
                authViewModel.keyRepo.clearKeypair()
                navController.popBackStack()
            }
            val scope = rememberCoroutineScope()
            BackHandler(onBack = onBack)
            LaunchedEffect(Unit) {
                onboardingViewModel.startDiscovery(feedViewModel.sparkRepo, feedViewModel.walletModeRepo)
            }
            OnboardingScreen(
                viewModel = onboardingViewModel,
                onContinue = {
                    scope.launch {
                        if (onboardingViewModel.finishProfile(
                                feedViewModel.relayPool,
                                sparkRepo = feedViewModel.sparkRepo,
                                walletModeRepo = feedViewModel.walletModeRepo,
                                signer = activeSigner
                            )) {
                            navController.navigate(Routes.ONBOARDING_SUGGESTIONS) {
                                popUpTo(Routes.ONBOARDING_PROFILE) { inclusive = true }
                            }
                        }
                    }
                },
                onBack = onBack,
                signer = activeSigner
            )
        }

        composable(Routes.ONBOARDING_SUGGESTIONS) {
            LaunchedEffect(Unit) {
                onboardingViewModel.loadSuggestions(feedViewModel.relayPool)
            }
            val activeNow by onboardingViewModel.activeNow.collectAsState()
            val creators by onboardingViewModel.creators.collectAsState()
            val news by onboardingViewModel.news.collectAsState()
            val selectedPubkeys by onboardingViewModel.selectedPubkeys.collectAsState()
            val scope = rememberCoroutineScope()

            OnboardingSuggestionsScreen(
                activeNow = activeNow,
                creators = creators,
                news = news,
                selectedPubkeys = selectedPubkeys,
                onToggleFollowAll = { section -> onboardingViewModel.toggleFollowAll(section) },
                onTogglePubkey = { pubkey -> onboardingViewModel.togglePubkey(pubkey) },
                totalSelected = selectedPubkeys.size,
                onContinue = {
                    scope.launch {
                        feedViewModel.setFeedType(FeedType.FOLLOWS)
                        feedViewModel.reloadForNewAccount()
                        relayViewModel.reload()
                        blossomServersViewModel.reload()
                        composeViewModel.reloadBlossomRepo()
                        walletViewModel.refreshState()
                        // finishOnboarding must run after reloadForNewAccount so contactRepo
                        // is already switched to the new pubkey-specific prefs file.
                        // Otherwise the follow list is saved to the null-keyed prefs and
                        // wiped when reloadForNewAccount reloads to the correct prefs.
                        onboardingViewModel.finishOnboarding(
                            relayPool = feedViewModel.relayPool,
                            contactRepo = feedViewModel.contactRepo,
                            selectedPubkeys = selectedPubkeys,
                            signer = activeSigner
                        )
                        navController.navigate(Routes.ONBOARDING_TOPICS)
                    }
                },
                onSkip = {
                    scope.launch {
                        feedViewModel.setFeedType(FeedType.EXTENDED_FOLLOWS)
                        feedViewModel.reloadForNewAccount()
                        relayViewModel.reload()
                        blossomServersViewModel.reload()
                        composeViewModel.reloadBlossomRepo()
                        walletViewModel.refreshState()
                        // Publish a kind 3 that at least follows the user themselves so
                        // their own posts land in their feed — finishOnboarding also
                        // marks onboarding complete.
                        onboardingViewModel.finishOnboarding(
                            relayPool = feedViewModel.relayPool,
                            contactRepo = feedViewModel.contactRepo,
                            selectedPubkeys = emptySet(),
                            signer = activeSigner
                        )
                        navController.navigate(Routes.ONBOARDING_TOPICS)
                    }
                }
            )
        }

        composable(Routes.ONBOARDING_TOPICS) {
            LaunchedEffect(Unit) {
                topicOnboardingViewModel.load(feedViewModel.relayPool)
            }
            OnboardingTopicsScreen(
                viewModel = topicOnboardingViewModel,
                onContinue = {
                    val selected = topicOnboardingViewModel.selectedTopics.value
                    if (selected.isNotEmpty()) {
                        // Publish a single kind 30015 with all selected tags. Per-tag
                        // followHashtag calls race on the same d-tag, so use the bulk
                        // API to produce one atomic event with a nice title.
                        feedViewModel.followHashtags(selected, dTag = "interests", setTitle = "Interests")
                    }
                    navController.navigate(Routes.ONBOARDING_FIRST_POST)
                },
                onSkip = {
                    navController.navigate(Routes.ONBOARDING_FIRST_POST)
                }
            )
        }

        composable(Routes.ONBOARDING_FIRST_POST) {
            LaunchedEffect(Unit) {
                // Kick off the feed subscription while the user composes their intro.
                feedViewModel.initRelays()
            }
            OnboardingFirstPostScreen(
                viewModel = composeViewModel,
                relayPool = feedViewModel.relayPool,
                outboxRouter = feedViewModel.outboxRouter,
                signer = activeSigner,
                onPosted = {
                    topicOnboardingViewModel.reset()
                    navController.navigate(Routes.FEED) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onSkip = {
                    topicOnboardingViewModel.reset()
                    navController.navigate(Routes.FEED) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.NOTIFICATIONS) {
            DisposableEffect(Unit) {
                feedViewModel.notifRepo.isViewing = true
                onDispose { feedViewModel.notifRepo.isViewing = false }
            }
            LaunchedEffect(Unit) {
                refreshInboxSubscriptionsIfStale()
                notificationsViewModel.markRead()
            }

            val notifReplyScope = rememberCoroutineScope()
            val notifInterfacePrefs = remember { com.darkwisp.app.repo.InterfacePreferences(context) }
            var notifZapTarget by remember { mutableStateOf<NostrEvent?>(null) }
            data class NotifDmZapInfo(val peerPubkey: String, val rumorId: String, val senderPubkey: String)
            var notifDmZapTarget by remember { mutableStateOf<NotifDmZapInfo?>(null) }
            var notifDmZapPendingSats by remember { mutableStateOf(0L) }
            var lastNotifDmZapSenderPubkey by remember { mutableStateOf<String?>(null) }
            var notifDmZapSatsMap by remember { mutableStateOf(mapOf<String, Long>()) }
            val notifZapInProgress by feedViewModel.zapInProgress.collectAsState()
            var notifZapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
            val notifSetListedIds by feedViewModel.bookmarkSetRepo.allListedEventIds.collectAsState()
            val notifBookmarkedIds by feedViewModel.bookmarkRepo.bookmarkedIds.collectAsState()
            val notifListedIds = remember(notifSetListedIds, notifBookmarkedIds) { notifSetListedIds + notifBookmarkedIds }
            val isNwcConnected = feedViewModel.activeWalletProvider.hasConnection()
            var showNotifEmojiLibrary by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                feedViewModel.zapSuccess.collect { eventId ->
                    notifZapAnimatingIds = notifZapAnimatingIds + eventId
                    if (eventId == lastNotifDmZapSenderPubkey && notifDmZapPendingSats > 0) {
                        notifDmZapSatsMap = notifDmZapSatsMap +
                            (eventId to (notifDmZapSatsMap.getOrDefault(eventId, 0L) + notifDmZapPendingSats))
                        lastNotifDmZapSenderPubkey = null
                        notifDmZapPendingSats = 0L
                    }
                    kotlinx.coroutines.delay(1500)
                    notifZapAnimatingIds = notifZapAnimatingIds - eventId
                }
            }

            if (notifZapTarget != null) {
                val notifZapRecipient = notifZapTarget!!.pubkey
                val notifUserHasDmRelays = feedViewModel.relayPool.hasDmRelays()
                var notifRecipientHasDmRelays by remember(notifZapRecipient) {
                    mutableStateOf(feedViewModel.relayListRepo.hasDmRelays(notifZapRecipient))
                }
                if (notifUserHasDmRelays && !notifRecipientHasDmRelays) {
                    LaunchedEffect(notifZapRecipient) {
                        notifRecipientHasDmRelays = feedViewModel.fetchDmRelaysIfMissing(notifZapRecipient)
                    }
                }
                ZapDialog(
                    isWalletConnected = isNwcConnected,
                    onDismiss = { notifZapTarget = null },
                    onZap = { amountMsats, message, isAnonymous, isPrivate ->
                        val event = notifZapTarget ?: return@ZapDialog
                        notifZapTarget = null
                        feedViewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    canPrivateZap = feedViewModel.hasLocalKeypair && notifUserHasDmRelays && notifRecipientHasDmRelays,
                    forcePrivate = notifZapTarget?.id?.let { feedViewModel.eventRepo.isPrivate(it) } == true,
                    recipientPubkey = notifZapTarget?.pubkey,
                    recipientHasLud16 = (notifZapTarget?.pubkey)?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }

            if (notifDmZapTarget != null) {
                ZapDialog(
                    isWalletConnected = isNwcConnected,
                    onDismiss = { notifDmZapTarget = null },
                    onZap = { amountMsats, message, isAnonymous, _ ->
                        val target = notifDmZapTarget ?: return@ZapDialog
                        notifDmZapTarget = null
                        notifDmZapPendingSats = amountMsats / 1000
                        lastNotifDmZapSenderPubkey = target.senderPubkey
                        feedViewModel.socialActions.sendZapToPubkey(
                            target.senderPubkey, amountMsats, message, isAnonymous,
                            rumorId = target.rumorId.ifEmpty { null }
                        )
                    },
                    onGoToWallet = { navController.navigate(Routes.WALLET) },
                    zapPrefsRepo = feedViewModel.zapPrefs,
                    recipientPubkey = notifDmZapTarget?.senderPubkey,
                    recipientHasLud16 = notifDmZapTarget?.senderPubkey
                        ?.let { zapRecipientHasLud16(feedViewModel, it) } ?: true,
                    fetchPaymentTargets = feedViewModel::fetchPaymentTargets,
                    profileLookup = { feedViewModel.profileRepo.get(it) }
                )
            }

            val notifResolvedEmojis by feedViewModel.customEmojiRepo.resolvedEmojis.collectAsState()
            val notifUnicodeEmojis by feedViewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()

            NotificationsScreen(
                viewModel = notificationsViewModel,
                scrollToTopTrigger = scrollToTopTrigger,
                userPubkey = feedViewModel.getUserPubkey(),
                notifSoundEnabled = notifSoundEnabled,
                onToggleNotifSound = {
                    notifSoundEnabled = !notifSoundEnabled
                    notifPrefs.edit().putBoolean("notif_sound_enabled", notifSoundEnabled).apply()
                },
                onBack = { navController.popBackStack() },
                onNoteClick = { eventId ->
                    val referenced = feedViewModel.eventRepo.getEvent(eventId)
                    val address = when {
                        Nip99.MARKETPLACE_KINDS.any { eventId.startsWith("$it:") } -> eventId
                        referenced != null && Nip99.isMarketplaceKind(referenced.kind) -> Nip99.addressTag(referenced)
                        referenced?.kind == com.darkwisp.app.nostr.Nip22.KIND_COMMENT ->
                            com.darkwisp.app.nostr.Nip22.getAddressableRootTag(referenced)
                        else -> null
                    }
                    val parts = address?.split(":", limit = 3)
                    val rootKind = parts?.getOrNull(0)?.toIntOrNull()
                    if (parts?.size == 3 && rootKind != null && Nip99.isMarketplaceKind(rootKind)) {
                        val cachedListing = referenced?.takeIf {
                            Nip99.isMarketplaceKind(it.kind) && it.pubkey == parts[1] && Nip99.dTag(it) == parts[2]
                        } ?: feedViewModel.eventRepo.findAddressableEvent(rootKind, parts[1], parts[2])
                        val route = cachedListing?.let(::marketplaceAddressRoute)
                            ?: "marketplace/address/${parts[1]}/${android.net.Uri.encode(parts[2])}?kind=$rootKind"
                        navController.navigate(route)
                    } else {
                        navController.navigate("thread/$eventId")
                    }
                },
                onStoryClick = { storyId -> navController.navigate("story_view/${android.net.Uri.encode(storyId)}") },
                onProfileClick = { pubkey ->
                    navController.navigate("profile/$pubkey")
                },
                onRefresh = { feedViewModel.refreshDmsAndNotifications() },
                onSendReply = { replyToEvent, content ->
                    val signer = activeSigner ?: return@NotificationsScreen
                    notifReplyScope.launch {
                        val hint = feedViewModel.outboxRouter?.getRelayHint(replyToEvent.pubkey) ?: ""
                        val tags = com.darkwisp.app.nostr.NostrClientTag.apply(
                            com.darkwisp.app.nostr.Nip10.buildReplyTags(replyToEvent, hint) +
                                com.darkwisp.app.nostr.Nip30.buildEmojiTagsForContent(content, notifResolvedEmojis),
                            notifInterfacePrefs.isClientTagEnabled()
                        )

                        // If the parent is a private reply we received, keep the thread encrypted
                        // by gift-wrapping this reply too. Otherwise fall through to the public path.
                        if (feedViewModel.eventRepo.isPrivate(replyToEvent.id)) {
                            val difficulty = if (feedViewModel.powPrefs.isNotePowEnabled()) feedViewModel.powPrefs.getNoteDifficulty() else 0
                            com.darkwisp.app.repo.PrivateReplyPublisher.send(
                                signer = signer,
                                relayPool = feedViewModel.relayPool,
                                dmRepo = feedViewModel.dmRepo,
                                relayListRepo = feedViewModel.relayListRepo,
                                eventRepo = feedViewModel.eventRepo,
                                replyTo = replyToEvent,
                                content = content,
                                baseTags = tags,
                                targetDifficulty = difficulty
                            )
                            return@launch
                        }

                        if (feedViewModel.powPrefs.isNotePowEnabled()) {
                            feedViewModel.powManager.submitNote(
                                signer = signer,
                                content = content,
                                tags = tags,
                                kind = 1,
                                replyToPubkey = replyToEvent.pubkey,
                                onPublished = {
                                    feedViewModel.eventRepo.addReplyCount(replyToEvent.id, "pow-pending")
                                    val rootId = com.darkwisp.app.nostr.Nip10.getRootId(replyToEvent)
                                    if (rootId != null && rootId != replyToEvent.id) {
                                        feedViewModel.eventRepo.addReplyCount(rootId, "pow-pending")
                                    }
                                }
                            )
                        } else {
                            val event = signer.signEvent(kind = 1, content = content, tags = tags)
                            val msg = com.darkwisp.app.nostr.ClientMessage.event(event)
                            if (feedViewModel.outboxRouter != null) {
                                feedViewModel.outboxRouter!!.publishToInbox(msg, replyToEvent.pubkey)
                            } else {
                                feedViewModel.relayPool.sendToWriteRelays(msg)
                            }
                            feedViewModel.eventRepo.cacheEvent(event)
                            feedViewModel.eventRepo.addReplyCount(replyToEvent.id, event.id)
                            val rootId = com.darkwisp.app.nostr.Nip10.getRootId(replyToEvent)
                            if (rootId != null && rootId != replyToEvent.id) {
                                feedViewModel.eventRepo.addReplyCount(rootId, event.id)
                            }
                        }
                    }
                },
                onReply = { event ->
                    replyTarget = event
                    quoteTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onReact = { event, emoji ->
                    feedViewModel.toggleReaction(event, emoji)
                },
                onRepost = { event ->
                    feedViewModel.sendRepost(event)
                },
                onQuote = { event ->
                    quoteTarget = event
                    replyTarget = null
                    composeViewModel.clear()
                    navController.navigate(Routes.COMPOSE)
                },
                onZap = { event -> notifZapTarget = event },
                onZapInstant = { event ->
                    if (feedViewModel.interfacePrefs.isQuickZapEnabled()) {
                        val sats = feedViewModel.interfacePrefs.getQuickZapAmountSats()
                        val msg = feedViewModel.interfacePrefs.getQuickZapMessage()
                        feedViewModel.sendZap(event, sats * 1000L, msg, false, false)
                    } else {
                        notifZapTarget = event
                    }
                },
                onFollowToggle = { pubkey -> feedViewModel.toggleFollow(pubkey) },
                onBlockUser = { pubkey -> feedViewModel.blockUser(pubkey) },
                onMuteThread = { rootEventId -> feedViewModel.muteThread(rootEventId) },
                onAddToList = { eventId -> addToListEventId = eventId },
                nip05Repo = feedViewModel.nip05Repo,
                isZapAnimating = { it in notifZapAnimatingIds },
                isZapInProgress = { it in notifZapInProgress },
                isInList = { it in notifListedIds },
                resolvedEmojis = notifResolvedEmojis,
                unicodeEmojis = notifUnicodeEmojis,
                onOpenEmojiLibrary = { showNotifEmojiLibrary = true },
                zapError = feedViewModel.zapError,
                translationRepo = feedViewModel.translationRepo,
                onMarketplaceListingClick = { event -> navController.navigate(marketplaceAddressRoute(event)) },
                onPollVote = { pollId, optionIds -> feedViewModel.publishPollVote(pollId, optionIds) },
                onUploadMedia = { uris, onUrl ->
                    notifReplyScope.launch {
                        for (uri in uris) {
                            try {
                                val inputStream = context.contentResolver.openInputStream(uri)
                                val bytes = inputStream?.use { it.readBytes() } ?: continue
                                val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
                                val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
                                val url = feedViewModel.blossomRepo.uploadMedia(bytes, mimeType, ext, activeSigner)
                                onUrl(url)
                            } catch (_: Exception) {}
                        }
                    }
                },
                onSendDm = { peerPubkey, content ->
                    notificationsViewModel.sendDm(peerPubkey, content, activeSigner)
                },
                onDmReact = { peerPubkey, rumorId, senderPubkey, emoji ->
                    notificationsViewModel.sendDmReaction(peerPubkey, rumorId, senderPubkey, emoji, activeSigner)
                },
                onDmZap = { peerPubkey, rumorId, senderPubkey ->
                    notifDmZapTarget = NotifDmZapInfo(peerPubkey, rumorId, senderPubkey)
                },
                dmZapSats = { senderPubkey -> notifDmZapSatsMap[senderPubkey] ?: 0L },
                onDmConversationClick = { conversationKey, protocol ->
                    if (conversationKey.contains(",")) {
                        navController.navigate("dm/group/${conversationKey.replace(",", "~")}")
                    } else {
                        navController.navigate("dm/$conversationKey?protocol=${protocol.key}")
                    }
                },
                onPayInvoice = { bolt11 -> feedViewModel.payInvoice(bolt11) },
                onGroupRoom = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                onGroupNotificationClick = { relayUrl, groupId ->
                    val encodedRelay = android.util.Base64.encodeToString(
                        relayUrl.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    navController.navigate("group_room/$encodedRelay/${android.net.Uri.encode(groupId)}")
                },
                resolveGroupMessage = { groupChatId, messageId ->
                    val result = feedViewModel.groupRepo.findGroupMessage(groupChatId, messageId)
                    Triple(result?.content, result?.groupName, result?.emojiTags ?: emptyMap())
                },
                fetchGroupPreview = { relayUrl, groupId -> groupListViewModel.fetchGroupPreview(relayUrl, groupId) },
                onAddEmojiSet = { pk, dTag -> feedViewModel.addSetToEmojiList(pk, dTag) },
                onRemoveEmojiSet = { pk, dTag -> feedViewModel.removeSetFromEmojiList(pk, dTag) },
                isEmojiSetAdded = { pk, dTag ->
                    val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pk, dTag)
                    feedViewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
                }
            )

            if (showNotifEmojiLibrary) {
                com.darkwisp.app.ui.component.EmojiLibrarySheet(
                    currentEmojis = notifUnicodeEmojis,
                    customEmojiMap = notifResolvedEmojis,
                    onAddEmojis = { emojis ->
                        emojis.forEach { feedViewModel.customEmojiRepo.addUnicodeEmoji(it) }
                        if (emojis.isNotEmpty()) pendingEmojiReactCallback?.invoke(emojis.first())
                        pendingEmojiReactCallback = null
                    },
                    onCustomEmojiPick = { shortcode ->
                        pendingEmojiReactCallback?.invoke(":$shortcode:")
                        pendingEmojiReactCallback = null
                        showNotifEmojiLibrary = false
                    },
                    onDismiss = { showNotifEmojiLibrary = false; pendingEmojiReactCallback = null }
                )
            }
        }
    }

    FloatingVideoPlayer(
        onExpandToFullScreen = { url, positionMs, player, aspectRatio ->
            pipFullScreenPlayer = player
            pipFullScreenAspectRatio = aspectRatio
            pipFullScreenVideoUrl = url
            pipFullScreenStartPosition = positionMs
        },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 12.dp, bottom = 72.dp)
    )

    if (pipFullScreenVideoUrl != null) {
        FullScreenVideoPlayer(
            videoUrl = pipFullScreenVideoUrl!!,
            startPositionMs = pipFullScreenStartPosition,
            existingPlayer = pipFullScreenPlayer,
            onMinimizeToPip = { player, _ ->
                PipController.enterPip(pipFullScreenVideoUrl!!, player, pipFullScreenAspectRatio)
            },
            onDismiss = {
                pipFullScreenVideoUrl = null
                pipFullScreenPlayer = null
            }
        )
    }

    val inlineFullScreenRequest by FullScreenVideoState.request.collectAsState()
    if (inlineFullScreenRequest != null) {
        FullScreenVideoPlayer(
            videoUrl = inlineFullScreenRequest!!.url,
            startPositionMs = inlineFullScreenRequest!!.startPositionMs,
            onDismiss = { FullScreenVideoState.dismiss() }
        )
    }

    BroadcastStatusBar(
        broadcastState = broadcastState,
        powStatus = powStatus,
        onCancelMining = { feedViewModel.powManager.cancel() },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 16.dp)
    )
    NsecPasteWarningOverlay()
    } // Box

    } // Scaffold
}
