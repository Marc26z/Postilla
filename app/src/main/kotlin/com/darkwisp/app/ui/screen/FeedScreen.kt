package com.darkwisp.app.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import com.darkwisp.app.ui.component.horizontalSectionSwipe
import com.darkwisp.app.ui.component.PostillaNavigationTab
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import com.darkwisp.app.ui.component.PostillaDropdownMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import com.darkwisp.app.nostr.FollowSet
import com.darkwisp.app.nostr.Nip10
import com.darkwisp.app.nostr.Nip99
import com.darkwisp.app.nostr.Nip69
import com.darkwisp.app.nostr.NostrEvent
import com.darkwisp.app.R
import com.darkwisp.app.relay.TorManager
import com.darkwisp.app.ui.component.NoteActions
import com.darkwisp.app.ui.component.EmojiLibrarySheet
import com.darkwisp.app.ui.component.pendingEmojiReactCallback
import com.darkwisp.app.ui.component.GalleryCard
import com.darkwisp.app.ui.component.isGalleryEvent
import com.darkwisp.app.ui.component.PostCard
import com.darkwisp.app.ui.component.ProfilePicture
import com.darkwisp.app.ui.component.RelayIcon
import com.darkwisp.app.ui.component.WispDrawerContent
import com.darkwisp.app.ui.component.ZapDialog
import com.darkwisp.app.ui.component.ZapSoundFeedback
import com.darkwisp.app.repo.RelayInfoRepository
import com.darkwisp.app.repo.InterfacePreferences
import com.darkwisp.app.relay.ScoredRelay
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import com.darkwisp.app.nostr.RelaySet
import com.darkwisp.app.relay.BroadcastState
import com.darkwisp.app.viewmodel.FeedContentFilter
import com.darkwisp.app.viewmodel.FeedType
import com.darkwisp.app.viewmodel.FeedViewModel
import com.darkwisp.app.viewmodel.InitLoadingState
import com.darkwisp.app.viewmodel.PowStatus
import com.darkwisp.app.viewmodel.RelayFeedStatus
import com.darkwisp.app.viewmodel.TrendingMetric
import com.darkwisp.app.viewmodel.TrendingMode
import com.darkwisp.app.viewmodel.TrendingTimeframe
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.itemsIndexed
import com.darkwisp.app.ui.theme.WispThemeColors
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.CurrencyBitcoin
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Schedule
import com.darkwisp.app.ui.component.PostillaBrandMark
import com.darkwisp.app.ui.component.PostillaWordmark
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.darkwisp.app.nostr.ProfileData
import com.darkwisp.app.repo.AccountInfo
import com.darkwisp.app.ui.component.FollowButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel,
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    onCompose: () -> Unit,
    onReply: (NostrEvent) -> Unit,
    onRelays: () -> Unit,
    onProfileEdit: () -> Unit = {},
    onProfileClick: (String) -> Unit = {},
    onMyStorefront: () -> Unit = {},
    onMarketplaceWatchlist: () -> Unit = {},
    onCommunities: () -> Unit = {},
    marketplaceWatchlistPriceTracker: com.darkwisp.app.repo.MarketplaceWatchlistPriceTracker? = null,
    onListingClick: (NostrEvent) -> Unit = {},
    onDms: () -> Unit = {},
    onReact: (NostrEvent, String) -> Unit = { _, _ -> },
    onRepost: (NostrEvent) -> Unit = {},
    onQuote: (NostrEvent) -> Unit = {},
    onNoteClick: (NostrEvent) -> Unit = {},
    onQuotedNoteClick: ((String) -> Unit)? = null,
    onSearch: () -> Unit = {},
    accounts: List<AccountInfo> = emptyList(),
    onSwitchAccount: (String) -> Unit = {},
    onAddAccount: () -> Unit = {},
    onMoveAccount: (pubkeyHex: String, offset: Int) -> Unit = { _, _ -> },
    onLogout: () -> Unit = {},
    hasEmbeddedWallet: Boolean = false,
    onMediaServers: () -> Unit = {},
    onWallet: () -> Unit = {},
    onLists: () -> Unit = {},
    onDrafts: () -> Unit = {},
    onSocialGraph: () -> Unit = {},
    onSafety: () -> Unit = {},
    onCustomEmojis: () -> Unit = {},
    onPaymentTargets: () -> Unit = {},
    onConsole: () -> Unit = {},
    onRelayHealth: () -> Unit = {},
    onKeys: () -> Unit = {},
    onPowSettings: () -> Unit = {},
    onSettings: () -> Unit = {},
    onInterfaceSettings: () -> Unit = {},
    onFeedChromeVisibilityChanged: (Boolean) -> Unit = {},
    onAddToList: (String) -> Unit = {},
    onRelayDetail: (String) -> Unit = {},
    onHashtagClick: ((String) -> Unit)? = null,
    onViewSetFeed: ((com.darkwisp.app.nostr.InterestSet) -> Unit)? = null,
    onArticleClick: ((Int, String, String) -> Unit)? = null,
    onGroupRoom: ((String, String) -> Unit)? = null,
    onLiveStreamClick: ((String, String, String?) -> Unit)? = null,
    fetchGroupPreview: (suspend (String, String) -> com.darkwisp.app.repo.GroupPreview?)? = null,
    scrollToTopTrigger: Int = 0,
    onScanResult: (String) -> Unit = {},
    onEnterAnonMode: () -> Unit = {},
    onExitAnonMode: () -> Unit = {},
    // Mini-wallet widget (wisp-ios #474 port). The drawer observes the
    // shared WalletViewModel's state via these; onWalletRefresh is the
    // startIfConfigured analog fired each time the drawer opens.
    walletConfigured: Boolean = false,
    walletBalanceMsats: Long? = null,
    onWalletRefresh: () -> Unit = {},
    onCurationClick: ((String, String, List<String>) -> Unit)? = null,
    onSendStoryDm: (suspend (String, String) -> Result<Unit>)? = null,
) {
    val feed by viewModel.feed.collectAsState()
    val feedType by viewModel.feedType.collectAsState()
    val contentFilter by viewModel.feedContentFilter.collectAsState()
    // Apply the same category selection to relay/trending feeds too; the repository's
    // kind filter directly rebuilds the standard feed, while these sources are separate.
    val visibleFeed = remember(feed, feedType, contentFilter) {
        if (feedType == FeedType.WITH_REPLIES) feed
        else contentFilter.postKinds?.let { kinds -> feed.filter { it.kind in kinds } } ?: feed
    }
    val sectionOnlyFilter = feedType != FeedType.WITH_REPLIES &&
        contentFilter in setOf(FeedContentFilter.STORIES_ONLY, FeedContentFilter.LIVE_STREAMS_ONLY)

    val drawerPrefsContext = LocalContext.current.applicationContext
    val interfacePrefs = remember(drawerPrefsContext) { InterfacePreferences(drawerPrefsContext) }
    var drawerOnRight by remember { mutableStateOf(interfacePrefs.isDrawerOnRight()) }
    var storiesHidden by remember { mutableStateOf(interfacePrefs.isStoriesHidden()) }
    var liveStreamsHidden by remember { mutableStateOf(interfacePrefs.isLiveStreamsHidden()) }
    var autoDeleteStoriesDefault by remember { mutableStateOf(interfacePrefs.isAutoDeleteExpiredStories()) }
    val drawerSharedPreferences = remember(drawerPrefsContext) {
        drawerPrefsContext.getSharedPreferences("wisp_settings", android.content.Context.MODE_PRIVATE)
    }
    DisposableEffect(drawerSharedPreferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                InterfacePreferences.KEY_DRAWER_ON_RIGHT -> drawerOnRight = interfacePrefs.isDrawerOnRight()
                InterfacePreferences.KEY_STORIES_HIDDEN -> storiesHidden = interfacePrefs.isStoriesHidden()
                InterfacePreferences.KEY_LIVE_STREAMS_HIDDEN -> liveStreamsHidden = interfacePrefs.isLiveStreamsHidden()
                "delete_expired_stories" -> autoDeleteStoriesDefault = interfacePrefs.isAutoDeleteExpiredStories()
            }
        }
        drawerSharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { drawerSharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val selectedRelay by viewModel.selectedRelay.collectAsState()
    val selectedRelaySet by viewModel.selectedRelaySet.collectAsState()
    // Engagement/profile/metadata versions are collected per feed item (against the
    // specific event/author), NOT here — collecting global counters at screen level
    // recomposes every visible card on every reaction, zap, or profile event.
    val followList by viewModel.contactRepo.followList.collectAsState()
    val statusVersion by viewModel.eventRepo.statusVersion.collectAsState()
    val connectedCount by viewModel.relayPool.connectedCount.collectAsState()
    val liveNowStreams by viewModel.liveNowStreams.collectAsState()
    val storyGroups by viewModel.storyGroups.collectAsState()
    val latestStoryEventIds by rememberUpdatedState(
        storyGroups.flatMap { group -> group.stories.map { it.id } }.toSet()
    )
    val trackedOwnStories by viewModel.trackedOwnStories.collectAsState()
    val showStoriesStrip = (feedType != FeedType.WITH_REPLIES && contentFilter == FeedContentFilter.STORIES_ONLY) ||
        (contentFilter == FeedContentFilter.ALL && !storiesHidden && feedType != FeedType.TRENDING)
    val showLiveStreamsStrip = (feedType != FeedType.WITH_REPLIES && contentFilter == FeedContentFilter.LIVE_STREAMS_ONLY) ||
        (contentFilter == FeedContentFilter.ALL && !liveStreamsHidden)
    var viewingStoryAuthorPubkey by remember { mutableStateOf<String?>(null) }
    var viewingStoryId by remember { mutableStateOf<String?>(null) }
    var storyShareEvent by remember { mutableStateOf<NostrEvent?>(null) }
    var showStoryComposer by remember { mutableStateOf(false) }
    var storyComposerQuotedEvent by remember { mutableStateOf<NostrEvent?>(null) }
    var showStoryManager by remember { mutableStateOf(false) }
    val storyReplyPrefix = stringResource(R.string.story_reply_prefix)
    val anonMode by viewModel.anonMode.collectAsState()
    var autoHideFeedChrome by remember { mutableStateOf(interfacePrefs.isFeedChromeAutoHideEnabled()) }
    var feedChromeVisible by rememberSaveable { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val chromeDensity = LocalDensity.current
    val hideChromeThresholdPx = with(chromeDensity) { 112.dp.toPx() }
    val showChromeThresholdPx = with(chromeDensity) { 72.dp.toPx() }
    LaunchedEffect(listState, autoHideFeedChrome) {
        if (!autoHideFeedChrome) {
            feedChromeVisible = true
            return@LaunchedEffect
        }
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        var downDistance = 0f
        var upDistance = 0f
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { current ->
                val atTop = current.first == 0 && current.second == 0
                if (atTop) {
                    downDistance = 0f
                    upDistance = 0f
                    feedChromeVisible = true
                } else {
                    val down = current.first > previousIndex ||
                        (current.first == previousIndex && current.second > previousOffset)
                    val up = current.first < previousIndex ||
                        (current.first == previousIndex && current.second < previousOffset)
                    val movement = if (current.first != previousIndex) {
                        kotlin.math.abs(current.first - previousIndex) * with(chromeDensity) { 80.dp.toPx() }
                    } else {
                        kotlin.math.abs(current.second - previousOffset).toFloat()
                    }
                    when {
                        down -> {
                            downDistance += movement
                            upDistance = 0f
                            if (downDistance >= hideChromeThresholdPx) feedChromeVisible = false
                        }
                        up -> {
                            upDistance += movement
                            downDistance = 0f
                            if (upDistance >= showChromeThresholdPx) feedChromeVisible = true
                        }
                    }
                }
                previousIndex = current.first
                previousOffset = current.second
            }
    }
    LaunchedEffect(autoHideFeedChrome, feedChromeVisible) {
        onFeedChromeVisibilityChanged(!autoHideFeedChrome || feedChromeVisible)
    }

    var handledScrollTrigger by rememberSaveable { mutableStateOf(scrollToTopTrigger) }
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger != handledScrollTrigger) {
            handledScrollTrigger = scrollToTopTrigger
            listState.scrollToItem(0)
        }
    }
    val userPubkey = viewModel.getUserPubkey()
    val selectedList by viewModel.selectedList.collectAsState()
    val trendingMetric by viewModel.trendingMetric.collectAsState()
    val trendingTimeframe by viewModel.trendingTimeframe.collectAsState()
    val trendingMode by viewModel.trendingMode.collectAsState()
    val trendingUsers by viewModel.trendingUsers.collectAsState()
    val trendingUsersLoading by viewModel.trendingUsersLoading.collectAsState()
    // Jump to top only when feed type, selected list, selected relay, or trending filters actually change
    // (not on recomposition after back-navigation from thread/compose)
    var prevCategory by rememberSaveable { mutableStateOf(contentFilter.name) }
    var prevFeedType by rememberSaveable { mutableStateOf(feedType.name) }
    var prevSelectedListId by rememberSaveable { mutableStateOf(selectedList?.dTag) }
    var prevSelectedRelay by rememberSaveable { mutableStateOf(selectedRelay) }
    var prevSelectedRelaySet by rememberSaveable { mutableStateOf(selectedRelaySet?.name) }
    var prevTrendingMetric by rememberSaveable { mutableStateOf(trendingMetric.name) }
    var prevTrendingTimeframe by rememberSaveable { mutableStateOf(trendingTimeframe.name) }
    var prevTrendingMode by rememberSaveable { mutableStateOf(trendingMode.name) }

    LaunchedEffect(feedType, contentFilter, selectedList, selectedRelay, selectedRelaySet, trendingMetric, trendingTimeframe, trendingMode) {
        val feedTypeChanged = feedType.name != prevFeedType
        val listChanged = selectedList?.dTag != prevSelectedListId
        val relayChanged = selectedRelay != prevSelectedRelay
        val relaySetChanged = selectedRelaySet?.name != prevSelectedRelaySet
        val metricChanged = trendingMetric.name != prevTrendingMetric
        val timeframeChanged = trendingTimeframe.name != prevTrendingTimeframe
        val modeChanged = trendingMode.name != prevTrendingMode

        if (prevCategory != contentFilter.name || feedTypeChanged || listChanged || relayChanged || relaySetChanged || metricChanged || timeframeChanged || modeChanged) {
            prevCategory = contentFilter.name
            prevFeedType = feedType.name
            prevSelectedListId = selectedList?.dTag
            prevSelectedRelay = selectedRelay
            prevSelectedRelaySet = selectedRelaySet?.name
            prevTrendingMetric = trendingMetric.name
            prevTrendingTimeframe = trendingTimeframe.name
            prevTrendingMode = trendingMode.name
            listState.scrollToItem(0)
        }
    }
    val ownLists by viewModel.listRepo.ownLists.collectAsState()
    val ownBookmarkSets by viewModel.bookmarkSetRepo.ownSets.collectAsState()
    val marketplaceWatchlist = remember(ownBookmarkSets) {
        ownBookmarkSets.firstOrNull { it.dTag == "dark-wisp-marketplace-watchlist" }
    }
    val watchlistCoordinates = remember(marketplaceWatchlist) {
        marketplaceWatchlist?.coordinates.orEmpty().filter { it.startsWith("30402:") }.toSet()
    }
    val watchlistEventIds = remember(marketplaceWatchlist) {
        marketplaceWatchlist?.eventIds.orEmpty()
    }
    val emptyWatchlistPriceChanges = remember {
        mutableStateOf<Map<String, com.darkwisp.app.repo.MarketplaceWatchlistPriceTracker.PriceChange>>(emptyMap())
    }
    val marketplaceWatchlistPriceChanges by (
        marketplaceWatchlistPriceTracker?.priceChanges?.collectAsState() ?: emptyWatchlistPriceChanges
    )
    LaunchedEffect(watchlistCoordinates) {
        watchlistCoordinates.forEach { address ->
            val parts = address.split(":", limit = 3)
            if (parts.size == 3) {
                parts[0].toIntOrNull()?.let { kind ->
                    viewModel.eventRepo.requestAddressableEvent(kind, parts[1], parts[2])
                }
            }
        }
    }
    // The cache version changes frequently. Do not subscribe the entire screen
    // to it or perform a full cache scan for every incoming relay event.
    LaunchedEffect(watchlistCoordinates, watchlistEventIds, marketplaceWatchlistPriceTracker, userPubkey) {
        val tracker = marketplaceWatchlistPriceTracker ?: return@LaunchedEffect
        if (watchlistCoordinates.isEmpty() && watchlistEventIds.isEmpty()) return@LaunchedEffect
        viewModel.eventRepo.eventCacheVersion.collect {
            withContext(Dispatchers.IO) {
                watchlistCoordinates.forEach { address ->
                    if (viewModel.accountSwitching.value || viewModel.getUserPubkey() != userPubkey) return@withContext
                    val parts = address.split(":", limit = 3)
                    if (parts.size == 3) {
                        val kind = parts[0].toIntOrNull() ?: return@forEach
                        viewModel.eventRepo.findAddressableEvent(kind, parts[1], parts[2])?.let(tracker::inspect)
                    }
                }
                watchlistEventIds.forEach { id ->
                    if (viewModel.accountSwitching.value || viewModel.getUserPubkey() != userPubkey) return@withContext
                    viewModel.eventRepo.getEvent(id)?.let(tracker::inspect)
                }
            }
            delay(500)
        }
    }
    val marketplaceWatchlistCount = watchlistCoordinates.size + watchlistEventIds.size
    var showRelayPicker by remember { mutableStateOf(false) }
    var showListPicker by remember { mutableStateOf(false) }
    val interestSets by viewModel.interestRepo.sets.collectAsState()
    val hashtagPickerRequested by viewModel.hashtagPickerRequested.collectAsState()
    var showHashtagPicker by remember { mutableStateOf(false) }
    LaunchedEffect(hashtagPickerRequested) {
        if (hashtagPickerRequested) {
            showHashtagPicker = true
            viewModel.clearHashtagPickerRequest()
        }
    }
    var showRelayDropdown by remember { mutableStateOf(false) }
    var showOnlineSheet by remember { mutableStateOf(false) }
    val onlinePubkeys by viewModel.eventRepo.onlinePubkeys.collectAsState()
    var showFeedTypeDropdown by remember { mutableStateOf(false) }
    var showContentFilterDropdown by remember { mutableStateOf(false) }
    var showSocialGraphDialog by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var settingsExpanded by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    // A restored destination can resume with an empty repository after a relay
    // transition. Do not reset the selected tab or display another account's cache.
    val latestFeedEmpty by rememberUpdatedState(visibleFeed.isEmpty() && !sectionOnlyFilter)
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && latestFeedEmpty) viewModel.recoverEmptyFeed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(visibleFeed.isEmpty(), feedType, contentFilter) {
        if (visibleFeed.isEmpty() && !sectionOnlyFilter) {
            delay(1500)
            viewModel.recoverEmptyFeed()
        }
    }
    // Drawer destinations are real navigation destinations: close the drawer
    // and keep it closed while the user visits settings and their sub-pages.
    val closeSettingsDrawerForNavigation = {
        settingsExpanded = false
        scope.launch { drawerState.close() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                autoHideFeedChrome = interfacePrefs.isFeedChromeAutoHideEnabled()
                feedChromeVisible = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val myProfileVersion by remember(viewModel, userPubkey) {
        userPubkey?.let { viewModel.eventRepo.profileVersionFor(it) } ?: MutableStateFlow(0)
    }.collectAsState(initial = 0)
    val userProfile = remember(viewModel, myProfileVersion, userPubkey) {
        userPubkey?.let { viewModel.eventRepo.getProfileData(it) }
    }

    // Watch-only accounts can't run a wallet — hide the mini-wallet widget
    // and skip its refresh, mirroring wisp-ios #474.
    val isWatchOnly = remember(userPubkey) { viewModel.keyRepo.isReadOnly() }

    // Bring the configured wallet up (and refresh its balance) when the
    // drawer opens, so the mini-wallet's figure is live rather than only
    // as fresh as the last wallet-tab visit. Keyed off targetValue, which
    // flips as soon as the drawer starts opening. refreshState() is
    // idempotent — an already-connected wallet just gets a balance refresh,
    // and a wallet the user never opens never spins up its connection at
    // app launch.
    val drawerOpening by remember {
        derivedStateOf { drawerState.targetValue == DrawerValue.Open }
    }
    LaunchedEffect(drawerOpening) {
        if (drawerOpening && !isWatchOnly) onWalletRefresh()
    }

    val newNoteCount by viewModel.newNoteCount.collectAsState()
    val newNotesButtonHidden by viewModel.newNotesButtonHidden.collectAsState()
    val initLoadingState by viewModel.initLoadingState.collectAsState()
    val relayFeedStatus by viewModel.relayFeedStatus.collectAsState()
    val localRelayConfig by viewModel.keyRepo.localRelayFlow.collectAsState()
    val pendingFirstFollow by viewModel.pendingFirstFollow.collectAsState()
    val firstFollowCheckDone by viewModel.firstFollowCheckDone.collectAsState()
    val zapInProgress by viewModel.zapInProgress.collectAsState()
    val setListedIds by viewModel.bookmarkSetRepo.allListedEventIds.collectAsState()
    val bookmarkedIds by viewModel.bookmarkRepo.bookmarkedIds.collectAsState()
    val listedIds = remember(setListedIds, bookmarkedIds) { setListedIds + bookmarkedIds }
    val pinnedIds by viewModel.pinRepo.pinnedIds.collectAsState()

    var zapTargetEvent by remember { mutableStateOf<NostrEvent?>(null) }
    var zapPollTarget by remember { mutableStateOf<Pair<NostrEvent, Int>?>(null) }
    var zapAnimatingIds by remember { mutableStateOf(emptySet<String>()) }
    var zapErrorMessage by remember { mutableStateOf<String?>(null) }
    var showEmojiLibrary by remember { mutableStateOf(false) }

    val isWalletConnected = viewModel.activeWalletProvider.hasConnection()

    // Set up emoji removal bridge so long-press in reaction popup can remove emojis
    DisposableEffect(Unit) {
        com.darkwisp.app.ui.component.emojiRemoveCallback = { emoji ->
            viewModel.customEmojiRepo.removeUnicodeEmoji(emoji)
        }
        onDispose { com.darkwisp.app.ui.component.emojiRemoveCallback = null }
    }

    val noteActions = remember(
        viewModel, userPubkey, followList, onReply, onReact, onRepost, onQuote,
        onProfileClick, onQuotedNoteClick, onListingClick, onAddToList, onHashtagClick,
        onArticleClick, onCurationClick, onGroupRoom, onLiveStreamClick, fetchGroupPreview
    ) {
        NoteActions(
            onReply = onReply,
            onReact = onReact,
            onRepost = onRepost,
            onQuote = onQuote,
            onZap = { event -> zapTargetEvent = event },
            onZapInstant = { event ->
                if (viewModel.interfacePrefs.isQuickZapEnabled()) {
                    val sats = viewModel.interfacePrefs.getQuickZapAmountSats()
                    val msg = viewModel.interfacePrefs.getQuickZapMessage()
                    viewModel.sendZap(event, sats * 1000L, msg, false, false)
                } else {
                    zapTargetEvent = event
                }
            },
            onProfileClick = onProfileClick,
            onNoteClick = { eventId -> onQuotedNoteClick?.invoke(eventId) },
            onMarketplaceListingClick = onListingClick,
            onAddToList = onAddToList,
            onFollowAuthor = { pubkey -> viewModel.toggleFollow(pubkey) },
            onBlockAuthor = { pubkey -> viewModel.blockUser(pubkey) },
            onPin = { eventId -> viewModel.togglePin(eventId) },
            onDelete = { eventId, kind -> viewModel.deleteEvent(eventId, kind) },
            isFollowing = { pubkey -> viewModel.contactRepo.isFollowing(pubkey) },
            userPubkey = userPubkey,
            nip05Repo = viewModel.nip05Repo,
            onHashtagClick = onHashtagClick,
            onRelayClick = { url ->
                viewModel.setSelectedRelay(url)
                viewModel.setFeedType(FeedType.RELAY)
            },
            onArticleClick = onArticleClick,
            onCurationClick = onCurationClick,
            onPayInvoice = { bolt11 -> viewModel.payInvoice(bolt11) },
            onGroupRoom = onGroupRoom,
            onLiveStreamClick = onLiveStreamClick,
            groupMetadataProvider = { relayUrl, groupId -> viewModel.groupRepo.getRoom(relayUrl, groupId)?.metadata },
            fetchGroupPreview = fetchGroupPreview,
            onAddEmojiSet = { pubkey, dTag -> viewModel.addSetToEmojiList(pubkey, dTag) },
            onRemoveEmojiSet = { pubkey, dTag -> viewModel.removeSetFromEmojiList(pubkey, dTag) },
            isEmojiSetAdded = { pubkey, dTag ->
                val ref = com.darkwisp.app.nostr.Nip30.buildSetReference(pubkey, dTag)
                viewModel.customEmojiRepo.userEmojiList.value?.setReferences?.contains(ref) ?: false
            },
            onPollVote = { pollId, optionIds -> viewModel.publishPollVote(pollId, optionIds) },
            resolvedEmojisProvider = { viewModel.customEmojiRepo.resolvedEmojis.value },
            unicodeEmojisProvider = { viewModel.customEmojiRepo.sortedUnicodeEmojis.value },
            onOpenEmojiLibrary = { showEmojiLibrary = true }
        )
    }

    // Collect zap success events for animation
    LaunchedEffect(Unit) {
        viewModel.zapSuccess.collect { eventId ->
            if (eventId in latestStoryEventIds) {
                ZapSoundFeedback.play(drawerPrefsContext)
            }
            zapAnimatingIds = zapAnimatingIds + eventId
            delay(1500)
            zapAnimatingIds = zapAnimatingIds - eventId
        }
    }

    // Collect zap errors
    LaunchedEffect(Unit) {
        viewModel.zapError.collect { error ->
            zapErrorMessage = error
        }
    }


    val isAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }


    val initialLoadDone by viewModel.initialLoadDone.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    LaunchedEffect(isAtTop) {
        if (isAtTop) viewModel.resetNewNoteCount()
    }


    val favoriteRelays by viewModel.relaySetRepo.favoriteRelays.collectAsState()
    val ownRelaySets by viewModel.relaySetRepo.ownRelaySets.collectAsState()

    if (showOnlineSheet) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showOnlineSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    stringResource(R.string.online_now),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                val greenColor = WispThemeColors.repostColor
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.size(8.dp)) {
                        drawCircle(color = greenColor)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.online_in_network, onlinePubkeys.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(Modifier.height(16.dp))
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    onlinePubkeys.forEach { pubkey ->
                        val profile = viewModel.eventRepo.getProfileData(pubkey)
                        ProfilePicture(
                            url = profile?.picture,
                            size = 44,
                            onClick = {
                                showOnlineSheet = false
                                onProfileClick(pubkey)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showRelayPicker) {
        RelayPickerDialog(
            scoredRelays = viewModel.getScoredRelays(),
            favoriteRelays = favoriteRelays,
            relaySets = ownRelaySets,
            relayInfoRepo = viewModel.relayInfoRepo,
            localRelayUrl = localRelayConfig?.let { if (it.enabled) it.url else null },
            onSelect = { url ->
                viewModel.setSelectedRelay(url)
                viewModel.setFeedType(FeedType.RELAY)
                showRelayPicker = false
            },
            onSelectRelaySet = { relaySet ->
                viewModel.setSelectedRelaySet(relaySet)
                viewModel.setFeedType(FeedType.RELAY)
                showRelayPicker = false
            },
            onCreateRelaySet = { name -> viewModel.createRelaySet(name) },
            onProbe = { domain -> viewModel.probeRelay(domain) },
            onDismiss = { showRelayPicker = false }
        )
    }

    if (showHashtagPicker) {
        val interestSetsLoaded by viewModel.interestSetsFetched.collectAsState()
        LaunchedEffect(Unit) {
            viewModel.fetchInterestSetsIfMissing()
        }
        HashtagPickerDialog(
            sets = interestSets,
            isLoading = !interestSetsLoaded && interestSets.isEmpty(),
            onSelectHashtag = { tag ->
                showHashtagPicker = false
                onHashtagClick?.invoke(tag)
            },
            onViewSetFeed = { set ->
                showHashtagPicker = false
                onViewSetFeed?.invoke(set)
            },
            onAddHashtag = { tag, dTag -> viewModel.followHashtag(tag, dTag) },
            onRemoveHashtag = { tag, dTag -> viewModel.unfollowHashtag(tag, dTag) },
            onCreateSet = { name -> viewModel.createInterestSet(name) },
            onRenameSet = { dTag, name -> viewModel.renameInterestSet(dTag, name) },
            onDeleteSet = { dTag -> viewModel.deleteInterestSet(dTag) },
            onDismiss = { showHashtagPicker = false }
        )
    }

    if (showListPicker) {
        ListPickerDialog(
            lists = ownLists,
            selectedList = selectedList,
            onSelect = { list ->
                viewModel.setSelectedList(list)
                viewModel.setFeedType(FeedType.LIST)
                showListPicker = false
            },
            onCreate = { name ->
                viewModel.createList(name)
            },
            onDismiss = { showListPicker = false }
        )
    }

    if (zapTargetEvent != null) {
        val zapRecipient = zapTargetEvent!!.pubkey
        val userHasDmRelays = viewModel.relayPool.hasDmRelays()
        var recipientHasDmRelays by remember(zapRecipient) {
            mutableStateOf(viewModel.relayListRepo.hasDmRelays(zapRecipient))
        }
        if (userHasDmRelays && !recipientHasDmRelays) {
            LaunchedEffect(zapRecipient) {
                recipientHasDmRelays = viewModel.fetchDmRelaysIfMissing(zapRecipient)
            }
        }
        ZapDialog(
            isWalletConnected = isWalletConnected,
            onDismiss = { zapTargetEvent = null },
            onZap = { amountMsats, message, isAnonymous, isPrivate ->
                val event = zapTargetEvent ?: return@ZapDialog
                zapTargetEvent = null
                viewModel.sendZap(event, amountMsats, message, isAnonymous, isPrivate)
            },
            onGoToWallet = onWallet,
            zapPrefsRepo = viewModel.zapPrefs,
            canPrivateZap = userHasDmRelays && recipientHasDmRelays,
            recipientPubkey = zapTargetEvent?.pubkey,
            // Unknown profile -> assume zappable; the send path surfaces the error.
            recipientHasLud16 = zapTargetEvent?.pubkey?.let { pk ->
                viewModel.eventRepo.getProfileData(pk)?.let { !it.lud16.isNullOrBlank() }
            } ?: true,
            fetchPaymentTargets = viewModel::fetchPaymentTargets,
            profileLookup = { viewModel.profileRepo.get(it) }
        )
    }

    // Zap poll vote dialog
    if (zapPollTarget != null) {
        val (pollEvent, optionIndex) = zapPollTarget!!
        val minSats = remember(pollEvent.id) { Nip69.parseValueMinimum(pollEvent) }
        val maxSats = remember(pollEvent.id) { Nip69.parseValueMaximum(pollEvent) }
        val optionLabel = remember(pollEvent.id, optionIndex) {
            Nip69.parseZapPollOptions(pollEvent).firstOrNull { it.index == optionIndex }?.label ?: "Option $optionIndex"
        }
        ZapDialog(
            isWalletConnected = isWalletConnected,
            onDismiss = { zapPollTarget = null },
            onZap = { amountMsats, message, isAnonymous, _ ->
                val sats = amountMsats / 1000
                if (minSats != null && sats < minSats) {
                    zapErrorMessage = "Minimum vote is $minSats sats"
                    return@ZapDialog
                }
                if (maxSats != null && sats > maxSats) {
                    zapErrorMessage = "Maximum vote is $maxSats sats"
                    return@ZapDialog
                }
                zapPollTarget = null
                viewModel.sendZapPollVote(pollEvent, optionIndex, amountMsats, message, isAnonymous)
            },
            onGoToWallet = onWallet,
            zapPrefsRepo = viewModel.zapPrefs,
            recipientPubkey = pollEvent.pubkey,
            profileLookup = { viewModel.profileRepo.get(it) }
        )
    }

    if (zapErrorMessage != null) {
        AlertDialog(
            onDismissRequest = { zapErrorMessage = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.zap_failed)) },
            text = { Text(zapErrorMessage ?: "") },
            confirmButton = {
                TextButton(onClick = { zapErrorMessage = null }) { Text(stringResource(R.string.btn_ok)) }
            }
        )
    }


    if (pendingFirstFollow != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissFirstFollow() },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (firstFollowCheckDone) "No follow list found" else "Checking follow list") },
            text = {
                if (!firstFollowCheckDone) {
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = androidx.compose.ui.Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = androidx.compose.ui.Modifier.width(12.dp))
                        Text(stringResource(R.string.postilla_follow_list_checking))
                    }
                } else {
                    Text(stringResource(R.string.postilla_follow_list_not_found))
                }
            },
            confirmButton = {
                if (firstFollowCheckDone) {
                    TextButton(onClick = { viewModel.confirmFirstFollow() }) { Text(stringResource(R.string.postilla_follow_anyway)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissFirstFollow() }) { Text("Cancel") }
            }
        )
    }

    if (showSocialGraphDialog) {
        AlertDialog(
            onDismissRequest = { showSocialGraphDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.error_social_graph_required)) },
            text = {
                Text(stringResource(R.string.error_extended_feed_description))
            },
            confirmButton = {
                Button(onClick = {
                    showSocialGraphDialog = false
                    onSocialGraph()
                }) {
                    Text(stringResource(R.string.btn_go_to_social_graph))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSocialGraphDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    var showAnonTorDialog by remember { mutableStateOf(false) }

    if (showAnonTorDialog) {
        val torState by TorManager.state.collectAsState()
        AlertDialog(
            onDismissRequest = { showAnonTorDialog = false },
            title = { Text(stringResource(R.string.postilla_tor_enable_title)) },
            text = {
                Text(stringResource(R.string.postilla_tor_enable_message))
            },
            confirmButton = {
                TextButton(onClick = {
                    showAnonTorDialog = false
                    if (torState is TorManager.State.Off || torState is TorManager.State.Error) {
                        viewModel.setTorEnabled(true)
                    }
                    scope.launch { drawerState.close() }
                    onEnterAnonMode()
                }) {
                    Text(stringResource(R.string.postilla_tor_enable_action))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAnonTorDialog = false
                    scope.launch { drawerState.close() }
                    onEnterAnonMode()
                }) {
                    Text(stringResource(R.string.postilla_tor_enable_decline))
                }
            }
        )
    }

    val handleEnterAnonMode: () -> Unit = {
        val currentTorState = TorManager.state.value
        if (currentTorState is TorManager.State.Off || currentTorState is TorManager.State.Error) {
            showAnonTorDialog = true
        } else {
            scope.launch { drawerState.close() }
            onEnterAnonMode()
        }
    }

    val handleExitAnonMode: () -> Unit = {
        scope.launch { drawerState.close() }
        onExitAnonMode()
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides if (drawerOnRight) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            val torState by TorManager.state.collectAsState()
            val torContext = LocalContext.current
            // The Tor foreground service runs without this permission; requesting it
            // just makes the status notification visible on API 33+.
            val notifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) {}
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            WispDrawerContent(
                onSettings = {
                    settingsExpanded = false
                    scope.launch { drawerState.close() }
                    onSettings()
                },
                settingsExpanded = settingsExpanded,
                onSettingsExpandedChange = { settingsExpanded = it },
                profile = userProfile,
                pubkey = userPubkey,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                accounts = accounts,
                anonModeActive = anonMode != null,
                anonName = anonMode?.name,
                onEnterAnonMode = handleEnterAnonMode,
                onExitAnonMode = handleExitAnonMode,
                onSwitchAccount = { pubkeyHex ->
                    scope.launch { drawerState.close() }
                    onSwitchAccount(pubkeyHex)
                },
                onAddAccount = {
                    scope.launch { drawerState.close() }
                    onAddAccount()
                },
                onMoveAccount = onMoveAccount,
                onProfile = {
                    scope.launch { drawerState.close() }
                    onProfileEdit()
                },
                onFeed = {
                    scope.launch { drawerState.close() }
                },
                onMyStorefront = {
                    scope.launch { drawerState.close() }
                    onMyStorefront()
                },
                onMarketplaceWatchlist = {
                    scope.launch { drawerState.close() }
                    onMarketplaceWatchlist()
                },
                onCommunities = {
                    scope.launch { drawerState.close() }
                    onCommunities()
                },
                marketplaceWatchlistExists = marketplaceWatchlist != null,
                marketplaceWatchlistCount = marketplaceWatchlistCount,
                marketplaceWatchlistAlertCount = marketplaceWatchlistPriceChanges.size,
                onSearch = {
                    scope.launch { drawerState.close() }
                    onSearch()
                },
                onMessages = {
                    scope.launch { drawerState.close() }
                    onDms()
                },
                onWallet = {
                    scope.launch { drawerState.close() }
                    onWallet()
                },
                onLists = {
                    scope.launch { drawerState.close() }
                    onLists()
                },
                onDrafts = {
                    scope.launch { drawerState.close() }
                    onDrafts()
                },
                onMediaServers = {
                    closeSettingsDrawerForNavigation()
                    onMediaServers()
                },
                onSocialGraph = {
                    closeSettingsDrawerForNavigation()
                    onSocialGraph()
                },
                onSafety = {
                    closeSettingsDrawerForNavigation()
                    onSafety()
                },
                onCustomEmojis = {
                    closeSettingsDrawerForNavigation()
                    onCustomEmojis()
                },
                onPaymentTargets = {
                    closeSettingsDrawerForNavigation()
                    onPaymentTargets()
                },
                onKeys = {
                    closeSettingsDrawerForNavigation()
                    onKeys()
                },
                onPowSettings = {
                    closeSettingsDrawerForNavigation()
                    onPowSettings()
                },
                onConsole = {
                    closeSettingsDrawerForNavigation()
                    onConsole()
                },
                onRelayHealth = {
                    closeSettingsDrawerForNavigation()
                    onRelayHealth()
                },
                onRelaySettings = {
                    closeSettingsDrawerForNavigation()
                    onRelays()
                },
                onInterfaceSettings = {
                    closeSettingsDrawerForNavigation()
                    onInterfaceSettings()
                },
                onLogout = {
                    scope.launch { drawerState.close() }
                    onLogout()
                },
                torState = torState,
                onToggleTor = {
                    val enable = torState is TorManager.State.Off || torState is TorManager.State.Error
                    if (enable && android.os.Build.VERSION.SDK_INT >= 33 &&
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            torContext, android.Manifest.permission.POST_NOTIFICATIONS
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.setTorEnabled(enable)
                },
                hasEmbeddedWallet = hasEmbeddedWallet,
                walletConfigured = walletConfigured,
                walletBalanceMsats = walletBalanceMsats,
                isWatchOnly = isWatchOnly,
                onlineCount = onlinePubkeys.size,
                connectedRelayCount = connectedCount,
                onOnlineClick = {
                    scope.launch {
                        drawerState.close()
                        showOnlineSheet = true
                    }
                },
                onConnectedRelaysClick = { showRelayDropdown = true },
                connectedRelayMenu = {
                    DropdownMenu(
                        expanded = showRelayDropdown,
                        onDismissRequest = { showRelayDropdown = false }
                    ) {
                        val connectedUrls = viewModel.relayPool.getAllConnectedUrls()
                        if (connectedUrls.isEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.postilla_no_relays_connected),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                leadingIcon = { Icon(Icons.Outlined.Hub, contentDescription = null) },
                                onClick = {}
                            )
                        } else {
                            val coverageCounts = viewModel.getRelayCoverageCounts()
                            connectedUrls.forEach { url ->
                                val count = coverageCounts[url]
                                val label = buildString {
                                    append(url.removePrefix("wss://").removeSuffix("/"))
                                    if (count != null && count > 0) append(" ($count)")
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(label, style = MaterialTheme.typography.bodyMedium)
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.Hub, contentDescription = null) },
                                    onClick = {
                                        showRelayDropdown = false
                                        viewModel.setSelectedRelay(url)
                                        viewModel.setFeedType(FeedType.RELAY)
                                    }
                                )
                            }
                        }
                    }
                },
                userStatus = statusVersion.let { userPubkey?.let { viewModel.eventRepo.getUserStatus(it) } },
                onUpdateStatus = { status ->
                    viewModel.publishUserStatus(status)
                },
                onScanResult = { route ->
                    scope.launch { drawerState.close() }
                    onScanResult(route)
                }
            )
            }
        }
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!drawerOnRight) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.size(48.dp)
                            ) {
                                ProfilePicture(url = userProfile?.picture, size = 34)
                            }
                            Spacer(Modifier.width(10.dp))
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PostillaBrandMark(size = 32.dp)
                            Spacer(Modifier.width(10.dp))
                            PostillaWordmark(fontSize = 23.sp)
                        }

                        IconButton(
                            onClick = onSearch,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.nav_search),
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showContentFilterDropdown = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = stringResource(R.string.tab_all),
                                    modifier = Modifier.size(24.dp),
                                    tint = if (contentFilter == FeedContentFilter.ALL) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                            DropdownMenu(
                                expanded = showContentFilterDropdown,
                                onDismissRequest = { showContentFilterDropdown = false },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tab_all)) },
                                    leadingIcon = { Icon(Icons.Outlined.GridView, contentDescription = null) },
                                    onClick = {
                                        viewModel.setFeedContentFilter(FeedContentFilter.ALL)
                                        showContentFilterDropdown = false
                                    },
                                    trailingIcon = if (contentFilter == FeedContentFilter.ALL) {{
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }} else null
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tab_text)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Article, contentDescription = null) },
                                    onClick = {
                                        viewModel.setFeedContentFilter(FeedContentFilter.TEXT_ONLY)
                                        showContentFilterDropdown = false
                                    },
                                    trailingIcon = if (contentFilter == FeedContentFilter.TEXT_ONLY) {{
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }} else null
                                )
                                if (feedType != FeedType.WITH_REPLIES) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_articles)) },
                                        leadingIcon = { Icon(Icons.Outlined.MenuBook, contentDescription = null) },
                                        onClick = {
                                            viewModel.setFeedContentFilter(FeedContentFilter.ARTICLES_ONLY)
                                            showContentFilterDropdown = false
                                        },
                                        trailingIcon = if (contentFilter == FeedContentFilter.ARTICLES_ONLY) {{
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }} else null
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_gallery)) },
                                        leadingIcon = { Icon(Icons.Outlined.Photo, contentDescription = null) },
                                        onClick = {
                                            viewModel.setFeedContentFilter(FeedContentFilter.GALLERY_ONLY)
                                            showContentFilterDropdown = false
                                        },
                                        trailingIcon = if (contentFilter == FeedContentFilter.GALLERY_ONLY) {{
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }} else null
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_polls)) },
                                        leadingIcon = { Icon(Icons.Outlined.HowToVote, contentDescription = null) },
                                        onClick = {
                                            viewModel.setFeedContentFilter(FeedContentFilter.POLLS_ONLY)
                                            showContentFilterDropdown = false
                                        },
                                        trailingIcon = if (contentFilter == FeedContentFilter.POLLS_ONLY) {{
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }} else null
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_marketplace)) },
                                        leadingIcon = { Icon(Icons.Outlined.Storefront, contentDescription = null) },
                                        onClick = {
                                            viewModel.setFeedContentFilter(FeedContentFilter.MARKETPLACE_ONLY)
                                            showContentFilterDropdown = false
                                        },
                                        trailingIcon = if (contentFilter == FeedContentFilter.MARKETPLACE_ONLY) {{
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }} else null
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_stories)) },
                                        leadingIcon = { Icon(Icons.Outlined.AutoStories, contentDescription = null) },
                                        onClick = {
                                            viewModel.setFeedContentFilter(FeedContentFilter.STORIES_ONLY)
                                            showContentFilterDropdown = false
                                        },
                                        trailingIcon = if (contentFilter == FeedContentFilter.STORIES_ONLY) {{
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }} else null
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_live)) },
                                        leadingIcon = { Icon(Icons.Outlined.LiveTv, contentDescription = null) },
                                        onClick = {
                                            viewModel.setFeedContentFilter(FeedContentFilter.LIVE_STREAMS_ONLY)
                                            showContentFilterDropdown = false
                                        },
                                        trailingIcon = if (contentFilter == FeedContentFilter.LIVE_STREAMS_ONLY) {{
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }} else null
                                    )
                                }
                            }
                        }

                        if (drawerOnRight) {
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.size(48.dp)
                            ) {
                                ProfilePicture(url = userProfile?.picture, size = 34)
                            }
                        }
                    }
                    }

                    AnimatedVisibility(visible = !autoHideFeedChrome || feedChromeVisible) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PostillaFeedModeTab(
                            label = stringResource(R.string.tab_for_you),
                            glyph = PostillaFeedGlyph.PERSON,
                            selected = feedType == FeedType.FOR_YOU,
                            onClick = { viewModel.setFeedType(FeedType.FOR_YOU) },
                            modifier = Modifier.weight(1f)
                        )
                        PostillaFeedModeTab(
                            label = stringResource(R.string.tab_following),
                            glyph = PostillaFeedGlyph.FOLLOWING,
                            selected = feedType == FeedType.FOLLOWS,
                            onClick = { viewModel.setFeedType(FeedType.FOLLOWS) },
                            modifier = Modifier.weight(1f)
                        )
                        PostillaFeedModeTab(
                            label = stringResource(R.string.tab_conversations),
                            glyph = PostillaFeedGlyph.CONVERSATIONS,
                            selected = feedType == FeedType.WITH_REPLIES,
                            onClick = { viewModel.setFeedType(FeedType.WITH_REPLIES) },
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            PostillaFeedModeTab(
                                label = stringResource(R.string.tab_more),
                                glyph = PostillaFeedGlyph.GRID,
                                selected = feedType == FeedType.RELAY ||
                                    feedType == FeedType.LIST || feedType == FeedType.TRENDING ||
                                    feedType == FeedType.EXTENDED_FOLLOWS,
                                onClick = { showFeedTypeDropdown = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                            DropdownMenu(
                                expanded = showFeedTypeDropdown,
                                onDismissRequest = { showFeedTypeDropdown = false },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tab_trending)) },
                                    leadingIcon = { Icon(Icons.Outlined.FavoriteBorder, contentDescription = null) },
                                    onClick = {
                                        showFeedTypeDropdown = false
                                        viewModel.setFeedType(FeedType.TRENDING)
                                    },
                                    trailingIcon = if (feedType == FeedType.TRENDING) {{
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }} else null
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tab_relay)) },
                                    leadingIcon = { Icon(Icons.Outlined.WifiTethering, contentDescription = null) },
                                    onClick = {
                                        showFeedTypeDropdown = false
                                        showRelayPicker = true
                                    },
                                    trailingIcon = if (feedType == FeedType.RELAY) {{
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }} else null
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tab_list)) },
                                    leadingIcon = { Icon(Icons.Outlined.FormatListBulleted, contentDescription = null) },
                                    onClick = {
                                        showFeedTypeDropdown = false
                                        showListPicker = true
                                    },
                                    trailingIcon = if (feedType == FeedType.LIST) {{
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }} else null
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tab_hashtags)) },
                                    leadingIcon = { Icon(Icons.Outlined.Tag, contentDescription = null) },
                                    onClick = {
                                        showFeedTypeDropdown = false
                                        showHashtagPicker = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tab_extended)) },
                                    leadingIcon = { Icon(Icons.Outlined.Hub, contentDescription = null) },
                                    onClick = {
                                        showFeedTypeDropdown = false
                                        if (viewModel.extendedNetworkRepo.cachedNetwork.value == null) {
                                            showSocialGraphDialog = true
                                        } else {
                                            viewModel.setFeedType(FeedType.EXTENDED_FOLLOWS)
                                        }
                                    },
                                    trailingIcon = if (feedType == FeedType.EXTENDED_FOLLOWS) {{
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }} else null
                                )
                            }
                        }
                    }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            },
            floatingActionButton = {
                val isScrolling = listState.isScrollInProgress
                val fabAlpha by animateFloatAsState(
                    targetValue = if (isScrolling) 0.3f else 1f,
                    animationSpec = tween(
                        durationMillis = if (isScrolling) 150 else 400
                    ),
                    label = "fabAlpha"
                )
                val navigationBarBottomInset = with(LocalDensity.current) {
                    NavigationBarDefaults.windowInsets.getBottom(this).toDp()
                }
                FloatingActionButton(
                    onClick = onCompose,
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    // Match the compose action to the bottom bar's actual system inset.
                    // 72dp preserves the existing 12dp gap with the bar's 64dp height,
                    // 6dp vertical padding on each side, and Scaffold's 16dp FAB spacing.
                    modifier = Modifier
                        .offset(y = -(navigationBarBottomInset + 72.dp))
                        .graphicsLayer { alpha = fabAlpha }
                ) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.postilla_new_post))
                }
            }
        ) { padding ->
            val feedSectionIndex = if (showFeedTypeDropdown) 3 else when (feedType) {
                FeedType.FOR_YOU -> 0
                FeedType.FOLLOWS -> 1
                FeedType.WITH_REPLIES -> 2
                else -> 3
            }
            val hapticView = LocalView.current
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .horizontalSectionSwipe(
                        selectedIndex = feedSectionIndex,
                        itemCount = 4,
                        onSelectionChanged = { index ->
                            when (index) {
                                0 -> { showFeedTypeDropdown = false; viewModel.setFeedType(FeedType.FOR_YOU) }
                                1 -> { showFeedTypeDropdown = false; viewModel.setFeedType(FeedType.FOLLOWS) }
                                2 -> { showFeedTypeDropdown = false; viewModel.setFeedType(FeedType.WITH_REPLIES) }
                                3 -> { showFeedTypeDropdown = true }
                            }
                        },
                        onHaptic = { hapticView.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE) }
                    )
            ) {
            // Relay feed header bar
            if (feedType == FeedType.RELAY && selectedRelay != null) {
                RelayFeedBar(
                    relayUrl = selectedRelay!!,
                    relayInfoRepo = viewModel.relayInfoRepo,
                    relayFeedStatus = relayFeedStatus,
                    isFavorite = selectedRelay!! in favoriteRelays,
                    relaySets = ownRelaySets,
                    onViewDetails = { onRelayDetail(selectedRelay!!) },
                    onToggleFavorite = { viewModel.toggleFavoriteRelay(selectedRelay!!) },
                    onAddToRelaySet = { dTag -> viewModel.addRelayToSet(selectedRelay!!, dTag) },
                    onCreateRelaySet = { name -> viewModel.createRelaySet(name, setOf(selectedRelay!!)) }
                )
            }
            if (feedType == FeedType.RELAY && selectedRelaySet != null && selectedRelay == null) {
                RelaySetFeedBar(
                    relaySet = selectedRelaySet!!,
                    relayFeedStatus = relayFeedStatus
                )
            }
            if (feedType == FeedType.TRENDING) {
                TrendingFilterBar(
                    metric = trendingMetric,
                    timeframe = trendingTimeframe,
                    mode = trendingMode,
                    onMetricChange = { viewModel.setTrendingMetric(it) },
                    onTimeframeChange = { viewModel.setTrendingTimeframe(it) },
                    onModeChange = { viewModel.setTrendingMode(it) }
                )
            }
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                if (feedType == FeedType.TRENDING && trendingMode == TrendingMode.USERS && contentFilter == FeedContentFilter.ALL) {
                    TrendingUsersContent(
                        users = trendingUsers,
                        isLoading = trendingUsersLoading,
                        relayFeedStatus = relayFeedStatus,
                        contactRepo = viewModel.contactRepo,
                        onProfileClick = onProfileClick,
                        onToggleFollow = { viewModel.toggleFollow(it) },
                        onFollowAll = { viewModel.followAll(it) },
                        onRetry = { viewModel.setTrendingMode(TrendingMode.USERS) }
                    )
                } else if (visibleFeed.isEmpty() && !sectionOnlyFilter) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            feedType == FeedType.FOLLOWS && viewModel.contactRepo.getFollowList().isEmpty() -> {
                                Text(
                                    stringResource(R.string.postilla_feed_empty_follow),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            feedType == FeedType.EXTENDED_FOLLOWS && viewModel.extendedNetworkRepo.cachedNetwork.value == null -> {
                                // Shouldn't normally reach here since the dropdown intercepts,
                                // but handle it as a fallback
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        stringResource(R.string.postilla_feed_empty_wot),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { onSocialGraph() }) {
                                        Text(stringResource(R.string.btn_go_to_social_graph))
                                    }
                                }
                            }
                            feedType == FeedType.LIST && selectedList == null -> {
                                Text(
                                    stringResource(R.string.postilla_feed_select_list),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            feedType == FeedType.LIST && selectedList != null && selectedList!!.members.isEmpty() -> {
                                Text(
                                    stringResource(R.string.postilla_feed_list_empty),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            feedType == FeedType.RELAY -> {
                                RelayFeedEmptyState(
                                    status = relayFeedStatus,
                                    relayUrl = selectedRelay ?: "",
                                    onRetry = { viewModel.retryRelayFeed() }
                                )
                            }
                            feedType == FeedType.TRENDING -> {
                                RelayFeedEmptyState(
                                    status = relayFeedStatus,
                                    relayUrl = "Nostr.wine",
                                    onRetry = { viewModel.setFeedType(FeedType.TRENDING) }
                                )
                            }
                            initLoadingState != InitLoadingState.Done -> {
                                FeedSkeleton()
                            }
                            contentFilter != FeedContentFilter.ALL && feedType != FeedType.WITH_REPLIES -> {
                                // Content filter active but no matching posts
                                Text(
                                    when (contentFilter) {
                                        FeedContentFilter.GALLERY_ONLY -> stringResource(R.string.postilla_feed_no_gallery)
                                        FeedContentFilter.POLLS_ONLY -> stringResource(R.string.postilla_feed_no_polls)
                                        FeedContentFilter.TEXT_ONLY -> stringResource(R.string.postilla_feed_no_notes)
                                        FeedContentFilter.ARTICLES_ONLY -> stringResource(R.string.postilla_feed_no_articles)
                                        FeedContentFilter.MARKETPLACE_ONLY -> stringResource(R.string.postilla_feed_no_marketplace)
                                        FeedContentFilter.STORIES_ONLY -> stringResource(R.string.postilla_feed_no_stories)
                                        FeedContentFilter.LIVE_STREAMS_ONLY -> stringResource(R.string.postilla_feed_no_live)
                                        FeedContentFilter.ALL -> stringResource(R.string.postilla_feed_no_posts)
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            else -> {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(stringResource(R.string.postilla_feed_no_posts), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { viewModel.refreshFeed(); viewModel.refreshStories() }) {
                                        Text(stringResource(R.string.image_opt_feed_retry))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            viewModel.refreshFeed()
                            viewModel.refreshStories()
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (anonMode != null) {
                                item(key = "anon-banner", contentType = "anon-banner") {
                                    val anonAccent = MaterialTheme.colorScheme.primary
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { onExitAnonMode() }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("🕶️", fontSize = MaterialTheme.typography.bodyLarge.fontSize)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.postilla_anon_mode),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = anonAccent
                                            )
                                            val anonName = anonMode?.name ?: ""
                                            Text(
                                                text = stringResource(R.string.postilla_anon_mode_exit, anonName),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = {
                                            onExitAnonMode()
                                        }) {
                                            Text(stringResource(R.string.postilla_exit), color = anonAccent)
                                        }
                                    }
                                }
                            }
                            if (showStoriesStrip) {
                                item(key = "home-stories-strip", contentType = "stories-strip") {
                                    com.darkwisp.app.ui.component.StoryRail(
                                        storyGroups = storyGroups,
                                        trackedOwnStories = trackedOwnStories,
                                        currentUserPubkey = userPubkey,
                                        eventRepo = viewModel.eventRepo,
                                        onOpenGroup = { group -> viewingStoryAuthorPubkey = group.pubkey },
                                        onAddStory = {
                                            storyComposerQuotedEvent = null
                                            showStoryComposer = true
                                        },
                                        onOpenManager = { showStoryManager = true }
                                    )
                                }
                            }
                            if (showLiveStreamsStrip && liveNowStreams.isNotEmpty() && onLiveStreamClick != null) {
                                item(key = "home-live-strip", contentType = "live-now") {
                                    com.darkwisp.app.ui.component.LiveNowRow(
                                        streams = liveNowStreams,
                                        eventRepo = viewModel.eventRepo,
                                        onStreamClick = onLiveStreamClick
                                    )
                                }
                            }
                            if (contentFilter == FeedContentFilter.STORIES_ONLY && storyGroups.isEmpty() && userPubkey == null) {
                                item(key = "stories-empty", contentType = "empty-state") {
                                    Text(
                                        stringResource(R.string.postilla_feed_no_stories),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                                    )
                                }
                            }
                            if (contentFilter == FeedContentFilter.LIVE_STREAMS_ONLY && (liveNowStreams.isEmpty() || onLiveStreamClick == null)) {
                                item(key = "live-empty", contentType = "empty-state") {
                                    Text(
                                        stringResource(R.string.postilla_feed_no_live),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                                    )
                                }
                            }
                            items(items = visibleFeed, key = { it.id }, contentType = {
                                when (it.kind) {
                                    30023 -> "article"
                                    Nip99.KIND_LISTING, Nip99.KIND_LEGACY_PRODUCT -> "marketplace-listing"
                                    else -> "post"
                                }
                            }) { event ->
                                val itemOnReply = { onReply(event) }
                                val itemOnProfileClick = { onProfileClick(event.pubkey) }
                                val itemOnNoteClick = { onNoteClick(event) }
                                val itemOnReact = { emoji: String -> onReact(event, emoji) }
                                val itemOnRepost = { onRepost(event) }
                                val itemOnQuote = { onQuote(event) }
                                val itemOnZap = { zapTargetEvent = event }
                                val itemOnAddToList = { onAddToList(event.id) }
                                val itemOnOpenEmojiLibrary = { showEmojiLibrary = true }
                                if (Nip99.isMarketplaceKind(event.kind)) {
                                    MarketplaceFeedItem(
                                        event = event,
                                        eventRepository = viewModel.eventRepo,
                                        onOpen = { onListingClick(event) },
                                        onProfileClick = onProfileClick
                                    )
                                } else if (event.kind == 30023) {
                                    FeedArticleItem(
                                        event = event,
                                        viewModel = viewModel,
                                        userPubkey = userPubkey,
                                        isZapAnimating = event.id in zapAnimatingIds,
                                        isZapInProgress = event.id in zapInProgress,
                                        isInList = event.id in listedIds,
                                        onArticleClick = onArticleClick,
                                        onProfileClick = onProfileClick,
                                        onReply = itemOnReply,
                                        onReact = itemOnReact,
                                        onRepost = itemOnRepost,
                                        onQuote = itemOnQuote,
                                        onShareAsStory = {
                                            storyShareEvent = event
                                        },
                                        onZap = itemOnZap,
                                        onAddToList = itemOnAddToList,
                                        onOpenEmojiLibrary = itemOnOpenEmojiLibrary
                                    )
                                } else {
                                    androidx.compose.runtime.CompositionLocalProvider(
                                        com.darkwisp.app.performance.LocalPublicVideo provides
                                            (anonMode == null && !viewModel.eventRepo.isPrivate(event.id))
                                    ) {
                                        FeedItem(
                                            event = event,
                                            viewModel = viewModel,
                                            userPubkey = userPubkey,
                                            followList = followList,
                                            isZapAnimating = event.id in zapAnimatingIds,
                                            isZapInProgress = event.id in zapInProgress,
                                            isInList = event.id in listedIds,
                                            isPinned = event.id in pinnedIds,
                                            onReply = itemOnReply,
                                            onProfileClick = itemOnProfileClick,
                                            onNavigateToProfile = onProfileClick,
                                            onNoteClick = itemOnNoteClick,
                                            onQuotedNoteClick = onQuotedNoteClick,
                                            onReact = itemOnReact,
                                            onRepost = itemOnRepost,
                                            onQuote = itemOnQuote,
                                            onShareAsStory = {
                                                storyShareEvent = event
                                            },
                                            onZap = itemOnZap,
                                            onZapLongPress = { noteActions.onZapInstant(event) },
                                            onAddToList = itemOnAddToList,
                                            onPin = { viewModel.togglePin(event.id) },
                                            onDelete = { viewModel.deleteEvent(event.id, event.kind) },
                                            onRelayClick = { url ->
                                                viewModel.setSelectedRelay(url)
                                                viewModel.setFeedType(FeedType.RELAY)
                                            },
                                            noteActions = noteActions,
                                            onOpenEmojiLibrary = itemOnOpenEmojiLibrary,
                                            onPollVote = { optionIds -> viewModel.publishPollVote(event.id, optionIds) },
                                            onZapPollVote = { optionIndex -> zapPollTarget = Pair(event, optionIndex) }
                                        )
                                    }
                                }
                            }
                            if (initialLoadDone && !sectionOnlyFilter) {
                                item(key = "load-more", contentType = "loader") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (feedType == FeedType.WITH_REPLIES) {
                                            Text(
                                                text = stringResource(R.string.feed_conversations_end),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            TextButton(onClick = { viewModel.loadMore() }) {
                                                Text(stringResource(R.string.btn_load_more))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val headerCount = (if (anonMode != null) 1 else 0) +
                            (if (showStoriesStrip) 1 else 0) +
                            (if (showLiveStreamsStrip && liveNowStreams.isNotEmpty() && onLiveStreamClick != null) 1 else 0)
                        val switchingOwner by viewModel.accountSwitching.collectAsState()
                        if (!sectionOnlyFilter && !switchingOwner && userPubkey != null && anonMode == null) {
                            com.darkwisp.app.performance.ReadingPosition(
                                listState, userPubkey, listOf(feedType.name, contentFilter.name, selectedList?.dTag,
                                    selectedRelay, selectedRelaySet?.name, trendingMetric.name, trendingTimeframe.name,
                                    trendingMode.name), visibleFeed, headerCount
                            )
                        }
                        val imagePrefs by com.darkwisp.app.images.PublicImages.settings.collectAsState()
                        val allowCellular = com.darkwisp.app.ui.component.LocalMediaSettings.current.allowCellularAutoLoad
                        val autoMedia = com.darkwisp.app.ui.component.LocalMediaSettings.current.autoLoadMedia
                        // Keys exclude headers/loaders and stay correct when the displayed feed changes.
                        LaunchedEffect(
                            listState, viewModel, visibleFeed, feedType, contentFilter, headerCount, imagePrefs, autoMedia, allowCellular,
                            selectedList, selectedRelay, selectedRelaySet,
                            trendingMetric, trendingTimeframe, trendingMode
                        ) {
                            snapshotFlow {
                                val layout = listState.layoutInfo
                                layout.visibleItemsInfo.mapNotNull { item ->
                                    val i = item.index - headerCount
                                    if (item.offset < layout.viewportEndOffset &&
                                        item.offset + item.size > layout.viewportStartOffset &&
                                        visibleFeed.getOrNull(i)?.id == item.key) i else null
                                }
                            }.distinctUntilChanged().collectLatest { indices ->
                                if (indices.isNotEmpty()) com.darkwisp.app.performance.PerformanceStats.paint()
                                viewModel.onViewportChanged(indices.map { visibleFeed[it].id })
                                val last = indices.lastOrNull()
                                if (autoMedia && last != null && last < visibleFeed.lastIndex) {
                                    val urls = visibleFeed.subList(last + 1, minOf(last + 3, visibleFeed.size))
                                        .mapNotNull { viewModel.profileRepo.get(it.pubkey)?.picture }
                                    if (urls.isNotEmpty()) com.darkwisp.app.images.PublicImages.prefetch(
                                        drawerPrefsContext, urls, allowCellular
                                    )
                                }
                            }
                        }
                        DisposableEffect(listState, viewModel) {
                            onDispose { viewModel.onViewportChanged(emptyList()) }
                        }

                        NewNotesButton(
                            visible = newNoteCount > 0 && !newNotesButtonHidden,
                            count = newNoteCount,
                            listState = listState,
                            onClick = {
                                scope.launch {
                                    listState.scrollToItem(0)
                                    viewModel.resetNewNoteCount()
                                }
                            },
                            onHide = { permanent -> viewModel.hideNewNotesButton(permanent) },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        )

                    }
                }
            }
            } // Column
        }
        } // Scaffold layout-direction provider
    }
    } // Drawer layout-direction provider

    val storyAuthor = viewingStoryAuthorPubkey
    if (storyAuthor != null) {
        if (storyGroups.any { it.pubkey == storyAuthor }) {
            com.darkwisp.app.ui.component.StoryViewerDialog(
                groups = storyGroups,
                initialAuthorPubkey = storyAuthor,
                currentUserPubkey = userPubkey,
                eventRepo = viewModel.eventRepo,
                onMarkSeen = { storyId -> viewModel.markStorySeen(storyId) },
                onReact = { event, emoji -> viewModel.toggleReaction(event, emoji) },
                onQuickReply = { authorPubkey, storyId, text ->
                    val nevent = runCatching {
                        com.darkwisp.app.nostr.Nip19.neventEncode(
                            eventId = storyId.hexToByteArray(),
                            author = authorPubkey.hexToByteArray()
                        )
                    }.getOrNull()
                    val message = if (nevent != null) storyReplyPrefix.format(nevent) + "\n" + text else text
                    onSendStoryDm?.invoke(authorPubkey, message)
                        ?: Result.failure(IllegalStateException("NIP-17 story replies are unavailable"))
                },
                onZap = { storyEvent -> zapTargetEvent = storyEvent },
                zapInProgress = zapInProgress,
                zapAnimatingIds = zapAnimatingIds,
                onOpenProfile = { pk ->
                    viewingStoryAuthorPubkey = null
                    onProfileClick(pk)
                },
                onOpenQuotedEvent = { eventId, relayHint ->
                    val targetGroup = storyGroups.firstOrNull { group ->
                        group.stories.any { it.id == eventId }
                    }
                    if (targetGroup != null) {
                        viewingStoryAuthorPubkey = targetGroup.pubkey
                        viewingStoryId = eventId
                    } else {
                        viewingStoryAuthorPubkey = null
                        viewingStoryId = null
                        scope.launch {
                            viewModel.eventRepo.requestQuotedEvent(
                                eventId = eventId,
                                relayHints = listOfNotNull(relayHint)
                            )
                            withTimeoutOrNull(12_000L) {
                                viewModel.eventRepo.observeEvent(eventId).first { it != null }
                            }
                            onQuotedNoteClick?.invoke(eventId)
                        }
                    }
                },
                onDeleteStory = { storyId -> viewModel.deleteStoryNow(storyId) },
                onToggleKeep = { storyId, keep -> viewModel.setStoryKeepOverride(storyId, keep) },
                onDismiss = {
                    viewingStoryAuthorPubkey = null
                    viewingStoryId = null
                },
                initialStoryId = viewingStoryId,
                onShareStory = { sharedStory ->
                    viewingStoryAuthorPubkey = null
                    viewingStoryId = null
                    storyShareEvent = sharedStory
                }
            )
        } else {
            viewingStoryAuthorPubkey = null
        }
    }

    storyShareEvent?.let { sharedEvent ->
        com.darkwisp.app.ui.component.StoryShareSheet(
            event = sharedEvent,
            contacts = followList,
            eventRepo = viewModel.eventRepo,
            onSendToRecipient = { recipientPubkey, message ->
                onSendStoryDm?.invoke(recipientPubkey, message)
                    ?: Result.failure(IllegalStateException("NIP-17 story sharing is unavailable"))
            },
            onAddToOwnStory = {
                storyComposerQuotedEvent = sharedEvent
                storyShareEvent = null
                showStoryComposer = true
            },
            onDismiss = { storyShareEvent = null }
        )
    }

    if (showStoryComposer) {
        com.darkwisp.app.ui.component.StoryComposerDialog(
            eventRepo = viewModel.eventRepo,
            defaultAutoDelete = autoDeleteStoriesDefault,
            initialQuotedEvent = storyComposerQuotedEvent,
            onPublish = { rawBytes, sourceMime, isVideo, dim, durationSeconds, caption, title, contentWarning, overlays, link, keepStory ->
                viewModel.publishStory(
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
                showStoryComposer = false
                storyComposerQuotedEvent = null
                viewModel.refreshStories()
            },
            onDismiss = {
                showStoryComposer = false
                storyComposerQuotedEvent = null
            }
        )
    }

    if (showStoryManager) {
        com.darkwisp.app.ui.component.StoryManagementSheet(
            trackedStories = trackedOwnStories,
            autoDeleteDefault = autoDeleteStoriesDefault,
            onToggleAutoDeleteDefault = { enabled ->
                autoDeleteStoriesDefault = enabled
                interfacePrefs.setAutoDeleteExpiredStories(enabled)
            },
            onSetKeepOverride = { storyId, keep ->
                viewModel.setStoryKeepOverride(storyId, keep)
            },
            onDeleteNow = { storyId -> viewModel.deleteStoryNow(storyId) },
            onCleanAllExpired = { viewModel.runExpiredStoriesCleanup() },
            onDismiss = { showStoryManager = false }
        )
    }

    if (showEmojiLibrary) {
        val sheetUnicodeEmojis by viewModel.customEmojiRepo.unicodeEmojis.collectAsState()
        EmojiLibrarySheet(
            currentEmojis = sheetUnicodeEmojis,
            onAddEmojis = { emojis ->
                emojis.forEach { viewModel.customEmojiRepo.addUnicodeEmoji(it) }
                if (emojis.isNotEmpty()) {
                    pendingEmojiReactCallback?.invoke(emojis.first())
                }
                pendingEmojiReactCallback = null
            },
            onDismiss = { showEmojiLibrary = false; pendingEmojiReactCallback = null }
        )
    }
}

/**
 * Extracted per-item composable so that version-keyed `remember` blocks
 * prevent recomputing data for items whose values haven't actually changed.
 */
@Composable
private fun FeedItem(
    event: NostrEvent,
    viewModel: FeedViewModel,
    userPubkey: String?,
    followList: List<com.darkwisp.app.nostr.Nip02.FollowEntry> = emptyList(),
    isZapAnimating: Boolean,
    isZapInProgress: Boolean = false,
    isInList: Boolean = false,
    isPinned: Boolean = false,
    onReply: () -> Unit,
    onProfileClick: () -> Unit,
    onNavigateToProfile: (String) -> Unit,
    onNoteClick: () -> Unit,
    onQuotedNoteClick: ((String) -> Unit)? = null,
    onReact: (String) -> Unit,
    onRepost: () -> Unit,
    onQuote: () -> Unit,
    onShareAsStory: (() -> Unit)? = null,
    onZap: () -> Unit,
    onZapLongPress: (() -> Unit)? = null,
    onAddToList: () -> Unit = {},
    onPin: () -> Unit = {},
    onDelete: () -> Unit = {},
    onRelayClick: (String) -> Unit = {},
    noteActions: NoteActions? = null,
    onOpenEmojiLibrary: (() -> Unit)? = null,
    onPollVote: (List<String>) -> Unit = {},
    onZapPollVote: (Int) -> Unit = {}
) {
    // Fine-grained invalidation: engagementVersion bumps only when engagement for
    // THIS event arrives, profileVersionFor only when THIS author's profile arrives.
    // Engagement on another post never recomposes this item.
    val engagement by remember(viewModel, event.id) {
        viewModel.eventRepo.engagementVersion(event.id)
    }.collectAsState(initial = 0)
    val profileVersion by remember(viewModel, event.pubkey) {
        viewModel.eventRepo.profileVersionFor(event.pubkey)
    }.collectAsState(initial = 0)
    val translationState by remember(viewModel, event.id) {
        viewModel.translationRepo.stateFor(event.id)
    }.collectAsState(initial = viewModel.translationRepo.getState(event.id))
    val profileData = remember(viewModel, profileVersion, event.pubkey) {
        viewModel.eventRepo.getProfileData(event.pubkey)
    }
    val likeCount = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getReactionCount(event.id)
    }
    val replyCount = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getReplyCount(event.id)
    }
    val zapSats = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getZapSats(event.id)
    }
    val userEmojis = remember(viewModel, engagement, event.id, userPubkey) {
        userPubkey?.let { viewModel.eventRepo.getUserReactionEmojis(event.id, it) } ?: emptySet()
    }
    val relayIcons = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getEventRelays(event.id).map { url ->
            url to viewModel.relayInfoRepo.getIconUrl(url)
        }
    }
    val repostTime = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getRepostTime(event.id)
    }
    // Category revisions are sampled, not collected, so unrelated posts do not invalidate this item.
    val reactionRevision = remember(viewModel, engagement, event.id) { viewModel.eventRepo.reactionVersion.value }
    val zapRevision = remember(viewModel, engagement, event.id) { viewModel.eventRepo.zapVersion.value }
    val reactionDetails = remember(viewModel, reactionRevision, event.id) {
        viewModel.eventRepo.getReactionDetails(event.id)
    }
    val zapDetails = remember(viewModel, zapRevision, event.id) {
        viewModel.eventRepo.getZapDetails(event.id)
    }
    val repostCount = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getRepostCount(event.id)
    }
    val repostPubkeys = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getReposterPubkeys(event.id)
    }
    val hasUserReposted = remember(viewModel, engagement, event.id, userPubkey) {
        viewModel.eventRepo.hasUserReposted(event.id)
    }
    val hasUserZapped = remember(viewModel, engagement, event.id, userPubkey) {
        viewModel.eventRepo.hasUserZapped(event.id)
    }
    val isFollowing = remember(viewModel, followList, event.pubkey) {
        viewModel.contactRepo.isFollowing(event.pubkey)
    }
    val resolvedEmojis by viewModel.customEmojiRepo.resolvedEmojis.collectAsState()
    val unicodeEmojis by viewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
    val eventReactionEmojiUrls = remember(viewModel, reactionRevision, event.id) {
        viewModel.eventRepo.getReactionEmojiUrls(event.id)
    }
    val pollVoteCounts = remember(viewModel, engagement, event.id) {
        if (event.kind == 1068) viewModel.eventRepo.getPollVoteCounts(event.id) else emptyMap()
    }
    val pollTotalVotes = remember(viewModel, engagement, event.id) {
        if (event.kind == 1068) viewModel.eventRepo.getPollTotalVotes(event.id) else 0
    }
    val userPollVotes = remember(viewModel, engagement, event.id, userPubkey) {
        if (event.kind == 1068) viewModel.eventRepo.getUserPollVotes(event.id) else emptyList()
    }
    val zapPollSatsCounts = remember(viewModel, engagement, event.id) {
        if (event.kind == 6969) viewModel.eventRepo.getZapPollSatsCounts(event.id) else emptyMap()
    }
    val zapPollTotalSats = remember(viewModel, engagement, event.id) {
        if (event.kind == 6969) viewModel.eventRepo.getZapPollTotalSats(event.id) else 0L
    }
    val userZapPollVote = remember(viewModel, engagement, event.id, userPubkey) {
        if (event.kind == 6969) viewModel.eventRepo.getUserZapPollVote(event.id) else null
    }
    val onFollowAuthorCb = { viewModel.toggleFollow(event.pubkey) }
    val onBlockAuthorCb = { viewModel.blockUser(event.pubkey) }
    val onMuteThreadCb = {
        val rootId = Nip10.getRootId(event) ?: Nip10.getReplyTarget(event) ?: event.id
        viewModel.muteThread(rootId)
    }
    val onTranslateCb = { viewModel.translateEvent(event.id, event.content) }
    if (isGalleryEvent(event)) {
        GalleryCard(
            event = event,
            profile = profileData,
            onReply = onReply,
            onProfileClick = onProfileClick,
            onNavigateToProfile = onNavigateToProfile,
            onNoteClick = onNoteClick,
            onReact = onReact,
            userReactionEmojis = userEmojis,
            onRepost = onRepost,
            onQuote = onQuote,
            onShareAsStory = onShareAsStory,
            hasUserReposted = hasUserReposted,
            repostCount = repostCount,
            onZap = onZap,
            hasUserZapped = hasUserZapped,
            likeCount = likeCount,
            replyCount = replyCount,
            zapSats = zapSats,
            isZapAnimating = isZapAnimating,
            isZapInProgress = isZapInProgress,
            eventRepo = viewModel.eventRepo,
            relayIcons = relayIcons,
            onRelayClick = onRelayClick,
            repostPubkeys = repostPubkeys,
            repostTime = repostTime,
            reactionDetails = reactionDetails,
            zapDetails = zapDetails,
            repostDetails = repostPubkeys,
            onNavigateToProfileFromDetails = onNavigateToProfile,
            onFollowAuthor = onFollowAuthorCb,
            onBlockAuthor = onBlockAuthorCb,
            isFollowingAuthor = isFollowing,
            isOwnEvent = event.pubkey == userPubkey,
            onQuotedNoteClick = onQuotedNoteClick,
            noteActions = noteActions,
            reactionEmojiUrls = eventReactionEmojiUrls,
            resolvedEmojis = resolvedEmojis,
            unicodeEmojis = unicodeEmojis,
            onOpenEmojiLibrary = onOpenEmojiLibrary,
            onAddToList = onAddToList,
            isInList = isInList,
            onPin = onPin,
            isPinned = isPinned,
            onDelete = onDelete,
            translationState = translationState,
            onTranslate = onTranslateCb,
            nip05Repo = viewModel.nip05Repo
        )
    } else {
        PostCard(
            event = event,
            profile = profileData,
            onReply = onReply,
            onProfileClick = onProfileClick,
            onNavigateToProfile = onNavigateToProfile,
            onNoteClick = onNoteClick,
            onReact = onReact,
            userReactionEmojis = userEmojis,
            onRepost = onRepost,
            onQuote = onQuote,
            onShareAsStory = onShareAsStory,
            hasUserReposted = hasUserReposted,
            repostCount = repostCount,
            onZap = onZap,
            onZapLongPress = onZapLongPress,
            hasUserZapped = hasUserZapped,
            likeCount = likeCount,
            replyCount = replyCount,
            zapSats = zapSats,
            isZapAnimating = isZapAnimating,
            isZapInProgress = isZapInProgress,
            eventRepo = viewModel.eventRepo,
            relayIcons = relayIcons,
            repostPubkeys = repostPubkeys,
            repostTime = repostTime,
            reactionDetails = reactionDetails,
            zapDetails = zapDetails,
            repostDetails = repostPubkeys,
            onNavigateToProfileFromDetails = onNavigateToProfile,
            onRelayClick = onRelayClick,
            onFollowAuthor = onFollowAuthorCb,
            onBlockAuthor = onBlockAuthorCb,
            onMuteThread = onMuteThreadCb,
            isFollowingAuthor = isFollowing,
            isOwnEvent = event.pubkey == userPubkey,
            nip05Repo = viewModel.nip05Repo,
            onAddToList = onAddToList,
            isInList = isInList,
            onPin = onPin,
            isPinned = isPinned,
            onDelete = onDelete,
            onQuotedNoteClick = onQuotedNoteClick,
            noteActions = noteActions,
            reactionEmojiUrls = eventReactionEmojiUrls,
            resolvedEmojis = resolvedEmojis,
            unicodeEmojis = unicodeEmojis,
            onOpenEmojiLibrary = onOpenEmojiLibrary,
            pollVoteCounts = pollVoteCounts,
            pollTotalVotes = pollTotalVotes,
            userPollVotes = userPollVotes,
            onPollVote = onPollVote,
            zapPollSatsCounts = zapPollSatsCounts,
            zapPollTotalSats = zapPollTotalSats,
            userZapPollVote = userZapPollVote,
            onZapPollVote = onZapPollVote,
            translationState = translationState,
            onTranslate = onTranslateCb
        )
    }
}


@Composable
private fun MarketplaceFeedItem(
    event: NostrEvent,
    eventRepository: com.darkwisp.app.repo.EventRepository,
    onOpen: () -> Unit,
    onProfileClick: (String) -> Unit
) {
    val profileVersion by eventRepository.profileVersionFor(event.pubkey).collectAsState(initial = 0)
    val sellerProfile = remember(event.pubkey, profileVersion) {
        eventRepository.getProfileData(event.pubkey)
    }
    LaunchedEffect(event.pubkey) {
        eventRepository.requestProfileIfMissing(event.pubkey)
    }
    val image = Nip99.images(event).firstOrNull()
    val title = Nip99.title(event)
    val summary = Nip99.summary(event)
    val price = Nip99.priceLabel(event)
    val location = Nip99.location(event)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfilePicture(
                    url = sellerProfile?.picture,
                    size = 30,
                    onClick = { onProfileClick(event.pubkey) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        sellerProfile?.displayString ?: event.pubkey.take(8) + "…" + event.pubkey.takeLast(4),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.marketplace_seller_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (Nip99.isSold(event)) {
                    Text(
                        stringResource(R.string.marketplace_sold),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (image != null) {
                AsyncImage(
                    model = com.darkwisp.app.images.displayModel(image, 720),
                    contentDescription = title,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (!price.isNullOrBlank()) {
                Text(price, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            if (summary.isNotBlank()) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (location.isNotBlank()) {
                Text(location, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FeedArticleItem(
    event: NostrEvent,
    viewModel: FeedViewModel,
    userPubkey: String?,
    isZapAnimating: Boolean,
    isZapInProgress: Boolean = false,
    isInList: Boolean = false,
    onArticleClick: ((Int, String, String) -> Unit)?,
    onProfileClick: (String) -> Unit,
    onReply: () -> Unit,
    onReact: (String) -> Unit,
    onRepost: () -> Unit,
    onQuote: () -> Unit,
    onShareAsStory: (() -> Unit)? = null,
    onZap: () -> Unit,
    onAddToList: () -> Unit = {},
    onOpenEmojiLibrary: (() -> Unit)? = null
) {
    // Per-item invalidation — see FeedItem for the rationale.
    val engagement by remember(viewModel, event.id) {
        viewModel.eventRepo.engagementVersion(event.id)
    }.collectAsState(initial = 0)
    val profileVersion by remember(viewModel, event.pubkey) {
        viewModel.eventRepo.profileVersionFor(event.pubkey)
    }.collectAsState(initial = 0)
    val title = remember(event) { event.tags.firstOrNull { it.size >= 2 && it[0] == "title" }?.get(1) }
    val summary = remember(event) { event.tags.firstOrNull { it.size >= 2 && it[0] == "summary" }?.get(1) }
    val image = remember(event) { event.tags.firstOrNull { it.size >= 2 && it[0] == "image" }?.get(1) }
    val dTag = remember(event) { event.tags.firstOrNull { it.size >= 2 && it[0] == "d" }?.get(1) ?: "" }
    val publishedAt = remember(event) {
        event.tags.firstOrNull { it.size >= 2 && it[0] == "published_at" }?.get(1)?.toLongOrNull()
    }
    val profileData = remember(viewModel, profileVersion, event.pubkey) {
        viewModel.eventRepo.getProfileData(event.pubkey)
    }
    val likeCount = remember(viewModel, engagement, event.id) { viewModel.eventRepo.getReactionCount(event.id) }
    val replyCount = remember(viewModel, engagement, event.id) { viewModel.eventRepo.getReplyCount(event.id) }
    val zapSats = remember(viewModel, engagement, event.id) { viewModel.eventRepo.getZapSats(event.id) }
    val userEmojis = remember(viewModel, engagement, event.id, userPubkey) {
        userPubkey?.let { viewModel.eventRepo.getUserReactionEmojis(event.id, it) } ?: emptySet()
    }
    val repostCount = remember(viewModel, engagement, event.id) { viewModel.eventRepo.getRepostCount(event.id) }
    val hasUserReposted = remember(viewModel, engagement, event.id, userPubkey) { viewModel.eventRepo.hasUserReposted(event.id) }
    val hasUserZapped = remember(viewModel, engagement, event.id, userPubkey) { viewModel.eventRepo.hasUserZapped(event.id) }
    val resolvedEmojis by viewModel.customEmojiRepo.resolvedEmojis.collectAsState()
    val unicodeEmojis by viewModel.customEmojiRepo.sortedUnicodeEmojis.collectAsState()
    val eventReactionEmojiUrls = remember(viewModel, engagement, event.id) {
        viewModel.eventRepo.getReactionEmojiUrls(event.id)
    }

    val displayName = profileData?.displayString
        ?: "${event.pubkey.take(8)}...${event.pubkey.takeLast(4)}"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .then(
                if (onArticleClick != null) Modifier.clickable { onArticleClick(30023, event.pubkey, dTag) }
                else Modifier
            )
    ) {
        Column {
            if (image != null) {
                coil3.compose.AsyncImage(
                    model = com.darkwisp.app.images.displayModel(image, 720),
                    contentDescription = title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                )
            }
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                // Author row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    ProfilePicture(
                        url = profileData?.picture,
                        size = 28,
                        modifier = Modifier.clickable { onProfileClick(event.pubkey) }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onProfileClick(event.pubkey) }
                    )
                    val timestamp = publishedAt ?: event.created_at
                    Text(
                        text = formatFeedArticleTimestamp(timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                // Article badge + title
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.article_draft_label).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = title ?: "Untitled Article",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            // Action bar
            com.darkwisp.app.ui.component.ActionBar(
                onReply = onReply,
                onReact = onReact,
                userReactionEmojis = userEmojis,
                onRepost = onRepost,
                onQuote = onQuote,
                onShareAsStory = onShareAsStory,
                hasUserReposted = hasUserReposted,
                onZap = onZap,
                hasUserZapped = hasUserZapped,
                onAddToList = onAddToList,
                isInList = isInList,
                likeCount = likeCount,
                repostCount = repostCount,
                replyCount = replyCount,
                zapSats = zapSats,
                isZapAnimating = isZapAnimating,
                isZapInProgress = isZapInProgress,
                reactionEmojiUrls = eventReactionEmojiUrls,
                resolvedEmojis = resolvedEmojis,
                unicodeEmojis = unicodeEmojis,
                onOpenEmojiLibrary = onOpenEmojiLibrary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun RelayPickerDialog(
    scoredRelays: List<ScoredRelay>,
    favoriteRelays: List<String>,
    relaySets: List<RelaySet>,
    relayInfoRepo: RelayInfoRepository,
    localRelayUrl: String? = null,
    onSelect: (String) -> Unit,
    onSelectRelaySet: (RelaySet) -> Unit,
    onCreateRelaySet: (String) -> Unit,
    onProbe: suspend (String) -> String?,
    onDismiss: () -> Unit
) {
    var urlInput by remember { mutableStateOf("") }
    var isProbing by remember { mutableStateOf(false) }
    var probeError by remember { mutableStateOf<String?>(null) }
    var expandedSetDTag by remember { mutableStateOf<String?>(null) }
    var showCreateSet by remember { mutableStateOf(false) }
    var newSetName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val couldntConnectError = stringResource(R.string.error_couldnt_connect_relay)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.menu_select_relay)) },
        text = {
            Column {
                // URL bar
                androidx.compose.material3.OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        probeError = null
                    },
                    placeholder = { Text(stringResource(R.string.placeholder_relay_example)) },
                    singleLine = true,
                    enabled = !isProbing,
                    trailingIcon = {
                        if (isProbing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            IconButton(
                                onClick = {
                                    val input = urlInput.trim().removeSuffix("/")
                                    val domain = input
                                        .removePrefix("wss://")
                                        .removePrefix("ws://")
                                    if (domain.isNotBlank()) {
                                        isProbing = true
                                        probeError = null
                                        scope.launch {
                                            // If the user specified a protocol, try only that
                                            val result = when {
                                                input.startsWith("ws://") || input.startsWith("wss://") ->
                                                    onProbe(input)
                                                else -> onProbe(domain)
                                            }
                                            isProbing = false
                                            if (result != null) {
                                                onSelect(result)
                                            } else {
                                                probeError = couldntConnectError
                                            }
                                        }
                                    }
                                },
                                enabled = urlInput.isNotBlank()
                            ) {
                                Text(stringResource(R.string.btn_go), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (probeError != null) {
                    Text(
                        probeError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(Modifier.size(12.dp))

                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    // Local relay — always first when configured
                    if (localRelayUrl != null) {
                        item(key = "local-relay") {
                            Surface(
                                onClick = { onSelect(localRelayUrl) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Home,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            stringResource(R.string.local_relay_my_relay),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            localRelayUrl.removePrefix("ws://").removePrefix("wss://").removeSuffix("/"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Favorites section
                    if (favoriteRelays.isNotEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.tab_favorites),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        items(favoriteRelays) { url ->
                            Surface(
                                onClick = { onSelect(url) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RelayIcon(
                                        iconUrl = relayInfoRepo.getIconUrl(url),
                                        relayUrl = url,
                                        size = 24.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        url.removePrefix("wss://").removePrefix("ws://").removeSuffix("/"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }

                    // Relay Sets section — always shown so user can create their first set
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.tab_relay_sets),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = { showCreateSet = !showCreateSet },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    stringResource(R.string.btn_new_set),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    if (showCreateSet) {
                        item(key = "create-set-input") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = newSetName,
                                    onValueChange = { newSetName = it },
                                    placeholder = { Text(stringResource(R.string.placeholder_set_name)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    textStyle = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    onClick = {
                                        if (newSetName.isNotBlank()) {
                                            onCreateRelaySet(newSetName.trim())
                                            newSetName = ""
                                            showCreateSet = false
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (newSetName.isNotBlank()) MaterialTheme.colorScheme.primary
                                           else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        stringResource(R.string.btn_create),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (newSetName.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                                               else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                    for (relaySet in relaySets) {
                        item(key = "set-${relaySet.dTag}") {
                            Surface(
                                onClick = { expandedSetDTag = if (expandedSetDTag == relaySet.dTag) null else relaySet.dTag },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        relaySet.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        stringResource(R.string.relay_count_format, relaySet.relays.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        Icons.Filled.ArrowDropDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        if (expandedSetDTag == relaySet.dTag) {
                            // Combined feed button
                            item(key = "set-combined-${relaySet.dTag}") {
                                Surface(
                                    onClick = { onSelectRelaySet(relaySet) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 2.dp, bottom = 2.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.tab_combined_feed),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                            // Individual relays in the set
                            items(relaySet.relays.toList(), key = { "set-relay-${relaySet.dTag}-$it" }) { url ->
                                Surface(
                                    onClick = { onSelect(url) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 2.dp, bottom = 2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RelayIcon(
                                            iconUrl = relayInfoRepo.getIconUrl(url),
                                            relayUrl = url,
                                            size = 20.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            url.removePrefix("wss://").removePrefix("ws://").removeSuffix("/"),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (relaySets.isNotEmpty() || showCreateSet) {
                        item { Spacer(Modifier.height(8.dp)) }
                    }

                    // All Relays section
                    if (scoredRelays.isNotEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.tab_all_relays),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        items(scoredRelays) { scored ->
                            Surface(
                                onClick = { onSelect(scored.url) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        scored.url.removePrefix("wss://").removePrefix("ws://").removeSuffix("/"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        stringResource(R.string.relay_covers_format, scored.coverCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else if (favoriteRelays.isEmpty() && relaySets.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.error_no_relay_scores),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ListPickerDialog(
    lists: List<FollowSet>,
    selectedList: FollowSet?,
    onSelect: (FollowSet) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newListName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.postilla_select_list_title)) },
        text = {
            Column {
                if (lists.isEmpty()) {
                    Text(
                        stringResource(R.string.postilla_feed_no_lists),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                } else {
                    lists.forEach { list ->
                        Surface(
                            onClick = { onSelect(list) },
                            color = if (selectedList?.dTag == list.dTag)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    list.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${list.members.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = newListName,
                        onValueChange = { newListName = it },
                        placeholder = { Text(stringResource(R.string.postilla_list_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            if (newListName.isNotBlank()) {
                                onCreate(newListName.trim())
                                newListName = ""
                            }
                        },
                        enabled = newListName.isNotBlank()
                    ) {
                        Text(stringResource(R.string.postilla_list_create))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun HashtagPickerDialog(
    sets: List<com.darkwisp.app.nostr.InterestSet>,
    isLoading: Boolean = false,
    onSelectHashtag: (String) -> Unit,
    onViewSetFeed: (com.darkwisp.app.nostr.InterestSet) -> Unit,
    onAddHashtag: (tag: String, dTag: String) -> Unit,
    onRemoveHashtag: (tag: String, dTag: String) -> Unit,
    onCreateSet: (String) -> Unit,
    onRenameSet: (String, String) -> Unit,
    onDeleteSet: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newSetName by remember { mutableStateOf("") }
    var addingToDTag by remember { mutableStateOf<String?>(null) }
    var newHashtagText by remember { mutableStateOf("") }
    var renamingDTag by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var confirmDeleteDTag by remember { mutableStateOf<String?>(null) }
    var showNewSetField by remember { mutableStateOf(false) }
    val newSetFocusRequester = remember { FocusRequester() }
    var expandedDTags by remember(sets.size) {
        mutableStateOf(emptySet<String>())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.tab_hashtags))
                TextButton(onClick = { showNewSetField = true }) {
                    Text(stringResource(R.string.tab_new_set))
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.btn_close),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(12.dp))
                        Text(
                            stringResource(R.string.postilla_feed_loading_interests),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (sets.isEmpty()) {
                    Text(
                        stringResource(R.string.no_interest_sets),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                } else {
                    sets.forEach { set ->
                        // Set header
                        if (renamingDTag == set.dTag) {
                            val renameFocusRequester = remember { FocusRequester() }
                            LaunchedEffect(Unit) { try { renameFocusRequester.requestFocus() } catch (_: IllegalStateException) {} }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = renameText,
                                    onValueChange = { renameText = it },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).focusRequester(renameFocusRequester)
                                )
                                TextButton(onClick = {
                                    if (renameText.isNotBlank()) {
                                        onRenameSet(set.dTag, renameText.trim())
                                        renamingDTag = null
                                    }
                                }) { Text(stringResource(R.string.btn_save)) }
                                IconButton(
                                    onClick = { confirmDeleteDTag = set.dTag },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.btn_delete),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else {
                            val isExpanded = set.dTag in expandedDTags
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Icon(
                                    if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    set.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .combinedClickable(
                                            onClick = {
                                                expandedDTags = if (isExpanded) expandedDTags - set.dTag else expandedDTags + set.dTag
                                            },
                                            onLongClick = {
                                                renamingDTag = set.dTag
                                                renameText = set.name
                                            }
                                        )
                                )
                                if (set.hashtags.isNotEmpty()) {
                                    TextButton(
                                        onClick = { onViewSetFeed(set) },
                                        modifier = Modifier.heightIn(min = 32.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text(stringResource(R.string.tab_feed), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (isExpanded) {
                                    IconButton(
                                        onClick = {
                                            addingToDTag = if (addingToDTag == set.dTag) null else set.dTag
                                            newHashtagText = ""
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = stringResource(R.string.cd_add_hashtag),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                        val isExpanded = renamingDTag == set.dTag || set.dTag in expandedDTags
                        if (isExpanded) {
                            // Add hashtag input for this set
                            if (addingToDTag == set.dTag) {
                                val focusRequester = remember { FocusRequester() }
                                LaunchedEffect(Unit) { try { focusRequester.requestFocus() } catch (_: IllegalStateException) {} }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 4.dp)
                                ) {
                                    androidx.compose.material3.OutlinedTextField(
                                        value = newHashtagText,
                                        onValueChange = { input ->
                                            newHashtagText = input.removePrefix("#").filter { c -> c.isLetterOrDigit() || c == '_' }
                                        },
                                        placeholder = { Text(stringResource(R.string.placeholder_hashtag)) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).focusRequester(focusRequester)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(
                                        onClick = {
                                            val cleaned = newHashtagText.lowercase()
                                            if (cleaned.isNotBlank()) {
                                                onAddHashtag(cleaned, set.dTag)
                                                newHashtagText = ""
                                                addingToDTag = null
                                            }
                                        },
                                        enabled = newHashtagText.isNotBlank()
                                    ) { Text(stringResource(R.string.btn_add)) }
                                }
                            }
                            // Hashtags in this set
                            if (set.hashtags.isEmpty()) {
                                Text(
                                    stringResource(R.string.no_hashtags_yet),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
                                )
                            } else {
                                FlowRow(
                                    modifier = Modifier.padding(start = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    set.hashtags.sorted().forEach { tag ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.combinedClickable(
                                                onClick = { onSelectHashtag(tag) },
                                                onLongClick = { onRemoveHashtag(tag, set.dTag) }
                                            )
                                        ) {
                                            Text(
                                                "#$tag",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.size(6.dp))
                    }
                }
                if (showNewSetField) {
                    LaunchedEffect(Unit) { try { newSetFocusRequester.requestFocus() } catch (_: IllegalStateException) {} }
                }
                Spacer(Modifier.size(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = newSetName,
                        onValueChange = { newSetName = it },
                        placeholder = { Text(stringResource(R.string.placeholder_new_set_name)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).focusRequester(newSetFocusRequester)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            if (newSetName.isNotBlank()) {
                                onCreateSet(newSetName.trim())
                                newSetName = ""
                                showNewSetField = false
                            }
                        },
                        enabled = newSetName.isNotBlank()
                    ) {
                        Text(stringResource(R.string.btn_create))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )

    // Delete confirmation
    if (confirmDeleteDTag != null) {
        val dTag = confirmDeleteDTag!!
        val setName = sets.find { it.dTag == dTag }?.name ?: dTag
        AlertDialog(
            onDismissRequest = { confirmDeleteDTag = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.delete_set)) },
            text = { Text(stringResource(R.string.error_delete_set_hashtags, setName)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSet(dTag)
                    confirmDeleteDTag = null
                }) { Text(stringResource(R.string.btn_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteDTag = null }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
/**
 * Static post-card placeholders shown while the feed is loading. Intentionally not
 * animated: the initial load is CPU/relay-bound, and a shimmer would add per-frame
 * work exactly when the device is busiest.
 */
@Composable
private fun FeedSkeleton(
    cardCount: Int = 4
) {
    val boxColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val wideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Column(modifier = Modifier.fillMaxSize()) {
        repeat(cardCount) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(wideColor)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Box(
                            modifier = Modifier
                                .width(130.dp)
                                .height(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(wideColor)
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(60.dp)
                                .height(9.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(boxColor)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(11.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(boxColor)
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(boxColor)
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(boxColor)
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(boxColor)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NewNotesButton(
    visible: Boolean,
    count: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onClick: () -> Unit,
    onHide: (permanent: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    // Read scroll state inside this scope so start/stop recomposes only the button,
    // not the LazyColumn content scope that contains it.
    val isScrolling = listState.isScrollInProgress
    val atTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
    }
    val buttonAlpha by animateFloatAsState(
        targetValue = if (isScrolling) 0.3f else 1f,
        animationSpec = tween(durationMillis = if (isScrolling) 150 else 400),
        label = "newNotesAlpha"
    )

    androidx.compose.animation.AnimatedVisibility(
        visible = visible && !atTop,
        enter = slideInVertically { -it },
        exit = slideOutVertically { -it },
        modifier = modifier.graphicsLayer { alpha = buttonAlpha }
    ) {
        Box {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 4.dp,
                modifier = Modifier.combinedClickable(
                    onClick = onClick,
                    onLongClick = { showMenu = true }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.new_notes_button, count),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.new_notes_hide_temporary)) },
                    leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onHide(false)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.new_notes_hide_forever)) },
                    leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onHide(true)
                    }
                )
            }
        }
    }
}

@Composable
private fun TrendingFilterBar(
    metric: TrendingMetric,
    timeframe: TrendingTimeframe,
    mode: TrendingMode,
    onMetricChange: (TrendingMetric) -> Unit,
    onTimeframeChange: (TrendingTimeframe) -> Unit,
    onModeChange: (TrendingMode) -> Unit
) {
    val metricIcon = @Composable { m: TrendingMetric ->
        when (m) {
            TrendingMetric.REACTIONS -> Icon(Icons.Outlined.FavoriteBorder, contentDescription = m.label, modifier = Modifier.size(16.dp))
            TrendingMetric.REPLIES -> Icon(Icons.AutoMirrored.Outlined.Reply, contentDescription = m.label, modifier = Modifier.size(16.dp))
            TrendingMetric.REPOSTS -> Icon(Icons.Outlined.Repeat, contentDescription = m.label, modifier = Modifier.size(16.dp))
            TrendingMetric.ZAPS -> Icon(painter = androidx.compose.ui.res.painterResource(com.darkwisp.app.R.drawable.ic_bolt), contentDescription = m.label, modifier = Modifier.size(14.dp))
        }
    }

    var showTimeframeDropdown by remember { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = mode == TrendingMode.USERS,
                    onClick = { onModeChange(TrendingMode.USERS) },
                    label = { Icon(Icons.Outlined.Person, contentDescription = stringResource(R.string.postilla_people), modifier = Modifier.size(16.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
                // Vertical divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .padding(vertical = 2.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ) {}
                }
                TrendingMetric.entries.forEach { m ->
                    FilterChip(
                        selected = mode == TrendingMode.NOTES && m == metric,
                        onClick = { onMetricChange(m) },
                        label = { metricIcon(m) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(visible = mode == TrendingMode.NOTES) {
                    Box {
                        Surface(
                            onClick = { showTimeframeDropdown = true },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    timeframe.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = stringResource(R.string.postilla_change_timeframe),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showTimeframeDropdown,
                            onDismissRequest = { showTimeframeDropdown = false }
                        ) {
                            TrendingTimeframe.entries.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text(t.label) },
                                    leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
                                    onClick = {
                                        showTimeframeDropdown = false
                                        onTimeframeChange(t)
                                    },
                                    trailingIcon = if (t == timeframe) {{
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }} else null
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        }
    }
}

@Composable
private fun TrendingUsersContent(
    users: List<ProfileData>,
    isLoading: Boolean,
    relayFeedStatus: RelayFeedStatus,
    contactRepo: com.darkwisp.app.repo.ContactRepository,
    onProfileClick: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onFollowAll: (Set<String>) -> Unit,
    onRetry: () -> Unit
) {
    if (isLoading && users.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    if (users.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            RelayFeedEmptyState(
                status = relayFeedStatus,
                relayUrl = "Nostr.wine",
                onRetry = onRetry
            )
        }
        return
    }

    val followList by contactRepo.followList.collectAsState()
    val followingPubkeys = remember(followList) {
        followList.map { it.pubkey }.toSet()
    }
    val unfollowedPubkeys = remember(users, followingPubkeys) {
        users.map { it.pubkey }.filter { it !in followingPubkeys }.toSet()
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.postilla_feed_trending),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (unfollowedPubkeys.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { onFollowAll(unfollowedPubkeys) }
                    ) {
                        Text(stringResource(R.string.postilla_follow_all, unfollowedPubkeys.size))
                    }
                }
            }
        }

        itemsIndexed(
            items = users,
            key = { _, profile -> profile.pubkey }
        ) { index, profile ->
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(300, delayMillis = index * 50)) +
                        slideInVertically(tween(300, delayMillis = index * 50)) { it / 2 }
            ) {
                val isFollowing = profile.pubkey in followingPubkeys
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { onProfileClick(profile.pubkey) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfilePicture(
                            url = profile.picture,
                            size = 56,
                            onClick = { onProfileClick(profile.pubkey) }
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                profile.displayString,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!profile.nip05.isNullOrBlank()) {
                                Text(
                                    profile.nip05,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!profile.about.isNullOrBlank()) {
                                Text(
                                    profile.about,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        FollowButton(
                            isFollowing = isFollowing,
                            onClick = { onToggleFollow(profile.pubkey) }
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(80.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun RelayFeedBar(
    relayUrl: String,
    relayInfoRepo: RelayInfoRepository,
    relayFeedStatus: RelayFeedStatus,
    isFavorite: Boolean = false,
    relaySets: List<RelaySet> = emptyList(),
    onViewDetails: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onAddToRelaySet: (String) -> Unit = {},
    onCreateRelaySet: (String) -> Unit = {}
) {
    val info = remember(relayUrl) { relayInfoRepo.getInfo(relayUrl) }
    val iconUrl = remember(relayUrl) { relayInfoRepo.getIconUrl(relayUrl) }
    val sourceName = remember(relayUrl) {
        relayUrl.removePrefix("wss://").removePrefix("ws://")
            .removePrefix("https://").removePrefix("http://")
            .substringBefore("/").substringBefore("?")
            .ifBlank { relayUrl }
    }
    var showSetPicker by remember { mutableStateOf(false) }
    var newSetName by remember { mutableStateOf("") }

    val statusColor = when (relayFeedStatus) {
        is RelayFeedStatus.Streaming -> WispThemeColors.repostColor
        is RelayFeedStatus.Connecting, is RelayFeedStatus.Subscribing -> WispThemeColors.paidColor
        is RelayFeedStatus.Disconnected, is RelayFeedStatus.ConnectionFailed,
        is RelayFeedStatus.TimedOut -> MaterialTheme.colorScheme.error
        is RelayFeedStatus.RateLimited, is RelayFeedStatus.BadRelay,
        is RelayFeedStatus.Cooldown -> WispThemeColors.zapColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = MaterialTheme.colorScheme.surface
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    RelayIcon(
                        iconUrl = iconUrl,
                        relayUrl = relayUrl,
                        size = 28.dp
                    )
                    // Connection status dot overlay
                    if (relayFeedStatus !is RelayFeedStatus.Idle) {
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier
                                .size(10.dp)
                                .align(Alignment.BottomEnd)
                        ) {
                            drawCircle(color = androidx.compose.ui.graphics.Color.Black, radius = size.minDimension / 2)
                            drawCircle(color = statusColor, radius = size.minDimension / 2 - 1.dp.toPx())
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = info?.name ?: sourceName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (info?.name != null) {
                        Text(
                            text = sourceName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                // Favorite star
                Surface(
                    onClick = onToggleFavorite,
                    shape = RoundedCornerShape(16.dp),
                    color = androidx.compose.ui.graphics.Color.Transparent
                ) {
                    Text(
                        if (isFavorite) "\u2605" else "\u2606",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isFavorite) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(4.dp))
                // Add to set pill
                Surface(
                    onClick = { showSetPicker = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        stringResource(R.string.btn_add_to_set),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(4.dp))
                // Details pill
                Surface(
                    onClick = onViewDetails,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        stringResource(R.string.btn_details),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        }
    }

    if (showSetPicker) {
        AlertDialog(
            onDismissRequest = { showSetPicker = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.menu_add_to_relay_set)) },
            text = {
                Column {
                    if (relaySets.isNotEmpty()) {
                        for (set in relaySets) {
                            val contains = relayUrl in set.relays
                            Surface(
                                onClick = {
                                    onAddToRelaySet(set.dTag)
                                    showSetPicker = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        set.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (contains) {
                                        Text(
                                            "\u2713",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    }
                    androidx.compose.material3.OutlinedTextField(
                        value = newSetName,
                        onValueChange = { newSetName = it },
                        placeholder = { Text(stringResource(R.string.placeholder_new_set_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            if (newSetName.isNotBlank()) {
                                IconButton(onClick = {
                                    onCreateRelaySet(newSetName.trim())
                                    newSetName = ""
                                    showSetPicker = false
                                }) {
                                    Text(stringResource(R.string.btn_create), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSetPicker = false }) { Text(stringResource(R.string.btn_cancel)) }
            }
        )
    }
}

@Composable
private fun RelaySetFeedBar(
    relaySet: RelaySet,
    relayFeedStatus: RelayFeedStatus
) {
    val statusColor = when (relayFeedStatus) {
        is RelayFeedStatus.Streaming -> WispThemeColors.repostColor
        is RelayFeedStatus.Connecting, is RelayFeedStatus.Subscribing -> WispThemeColors.paidColor
        is RelayFeedStatus.Disconnected, is RelayFeedStatus.ConnectionFailed,
        is RelayFeedStatus.TimedOut -> androidx.compose.ui.graphics.Color(0xFFFF5252)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = MaterialTheme.colorScheme.surface
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status dot
                if (relayFeedStatus !is RelayFeedStatus.Idle) {
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier.size(10.dp)
                    ) {
                        drawCircle(color = statusColor, radius = size.minDimension / 2)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = relaySet.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${relaySet.relays.size} relays",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        }
    }
}

@Composable
private fun RelayFeedEmptyState(
    status: RelayFeedStatus,
    relayUrl: String,
    onRetry: () -> Unit
) {
    val domain = remember(relayUrl) {
        relayUrl.removePrefix("wss://").removePrefix("ws://").removeSuffix("/")
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp)
    ) {
        when (status) {
            is RelayFeedStatus.Connecting -> {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.postilla_source_contacting, domain),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            is RelayFeedStatus.Subscribing -> {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.postilla_source_loading, domain),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            is RelayFeedStatus.NoEvents -> {
                Text(
                    stringResource(R.string.postilla_source_no_results, domain),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            is RelayFeedStatus.TimedOut -> {
                Text(
                    stringResource(R.string.postilla_source_timeout),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.postilla_source_retry)) }
            }
            is RelayFeedStatus.RateLimited -> {
                Text(
                    stringResource(R.string.postilla_source_rate_limited),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.postilla_source_retry)) }
            }
            is RelayFeedStatus.BadRelay -> {
                Text(
                    stringResource(R.string.postilla_source_unreliable),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    status.reason,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.postilla_source_try_anyway)) }
            }
            is RelayFeedStatus.Cooldown -> {
                Text(
                    stringResource(R.string.postilla_source_cooldown),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${status.remainingSeconds}s remaining",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            is RelayFeedStatus.ConnectionFailed -> {
                Text(
                    stringResource(R.string.postilla_source_connection_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    status.message,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.postilla_source_retry)) }
            }
            is RelayFeedStatus.Disconnected -> {
                Text(
                    stringResource(R.string.postilla_source_disconnected),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.postilla_source_reconnect)) }
            }
            is RelayFeedStatus.Streaming, is RelayFeedStatus.Idle -> {
                // Streaming with empty feed shouldn't normally happen, show spinner
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun BroadcastStatusBar(
    broadcastState: BroadcastState?,
    powStatus: PowStatus = PowStatus.Idle,
    onCancelMining: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showPow = powStatus !is PowStatus.Idle
    val showBroadcast = broadcastState != null && !showPow

    AnimatedVisibility(
        visible = showPow || showBroadcast,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (powStatus) {
                    is PowStatus.Mining -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.5.dp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.broadcast_mining, powStatus.attempts / 1000),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (onCancelMining != null) {
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = onCancelMining,
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.broadcast_cancel_mining),
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    is PowStatus.Done -> {
                        Text(
                            text = powStatus.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is PowStatus.Failed -> {
                        Text(
                            text = powStatus.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    is PowStatus.Idle -> {
                        // Show broadcast state
                        val state = broadcastState ?: return@Row
                        if (state.accepted < state.sent) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.5.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = if (state.accepted < state.sent) {
                                stringResource(R.string.broadcast_broadcasting, state.accepted, state.sent)
                            } else {
                                if (state.accepted != 1) stringResource(R.string.broadcast_published_plural, state.accepted)
                                else stringResource(R.string.broadcast_published, state.accepted)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private enum class PostillaFeedGlyph {
    PERSON,
    FOLLOWING,
    CONVERSATIONS,
    GRID
}

@Composable
private fun PostillaFeedModeTab(
    label: String,
    glyph: PostillaFeedGlyph,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    PostillaNavigationTab(
        label = label,
        selected = selected,
        modifier = modifier,
        onClick = onClick
    ) {
        Canvas(Modifier.size(22.dp)) {
            val u = size.minDimension / 28f
            val stroke = Stroke(
                width = 1.9f * u,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )

            when (glyph) {
                PostillaFeedGlyph.PERSON -> {
                    drawCircle(
                        color = tint,
                        radius = 3.4f * u,
                        center = Offset(9f * u, 8f * u),
                        style = stroke
                    )
                    val shoulders = Path().apply {
                        moveTo(2.5f * u, 23f * u)
                        cubicTo(2.5f * u, 17.6f * u, 5.4f * u, 15f * u, 9f * u, 15f * u)
                        cubicTo(12.8f * u, 15f * u, 15.8f * u, 17.7f * u, 15.8f * u, 23f * u)
                    }
                    drawPath(shoulders, tint, style = stroke)

                    val sparkle = Path().apply {
                        moveTo(22f * u, 1.5f * u)
                        lineTo(23.5f * u, 5f * u)
                        lineTo(27f * u, 6.5f * u)
                        lineTo(23.5f * u, 8f * u)
                        lineTo(22f * u, 11.5f * u)
                        lineTo(20.5f * u, 8f * u)
                        lineTo(17f * u, 6.5f * u)
                        lineTo(20.5f * u, 5f * u)
                        close()
                    }
                    drawPath(sparkle, tint)
                }

                PostillaFeedGlyph.FOLLOWING -> {
                    drawCircle(tint, 3f * u, Offset(7.2f * u, 6.7f * u), style = stroke)
                    drawCircle(tint, 3f * u, Offset(20.2f * u, 6.7f * u), style = stroke)

                    val leftPerson = Path().apply {
                        moveTo(1.2f * u, 22f * u)
                        cubicTo(1.2f * u, 17.1f * u, 3.8f * u, 14.7f * u, 7.2f * u, 14.7f * u)
                        cubicTo(10.6f * u, 14.7f * u, 12.4f * u, 17f * u, 12.4f * u, 21.4f * u)
                    }
                    val rightPerson = Path().apply {
                        moveTo(15.2f * u, 21.4f * u)
                        cubicTo(15.2f * u, 17f * u, 17f * u, 14.7f * u, 20.2f * u, 14.7f * u)
                        cubicTo(23.5f * u, 14.7f * u, 26f * u, 17.2f * u, 26f * u, 22f * u)
                    }
                    drawPath(leftPerson, tint, style = stroke)
                    drawPath(rightPerson, tint, style = stroke)

                    val connection = Path().apply {
                        moveTo(9.2f * u, 18f * u)
                        cubicTo(11.4f * u, 21f * u, 15f * u, 21f * u, 17.7f * u, 18f * u)
                    }
                    drawPath(connection, tint, style = stroke)
                }

                PostillaFeedGlyph.CONVERSATIONS -> {
                    drawRoundRect(
                        color = tint.copy(alpha = 0.8f),
                        topLeft = Offset(1.8f * u, 2f * u),
                        size = Size(16f * u, 11.5f * u),
                        cornerRadius = CornerRadius(4f * u),
                        style = stroke
                    )
                    val rearTail = Path().apply {
                        moveTo(5f * u, 13.4f * u)
                        lineTo(3.2f * u, 17f * u)
                        lineTo(9f * u, 13.4f * u)
                    }
                    drawPath(rearTail, tint.copy(alpha = 0.8f), style = stroke)

                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(9.5f * u, 10f * u),
                        size = Size(16.5f * u, 12.5f * u),
                        cornerRadius = CornerRadius(4.5f * u),
                        style = stroke
                    )
                    val frontTail = Path().apply {
                        moveTo(20f * u, 22.1f * u)
                        lineTo(22.6f * u, 26f * u)
                        lineTo(22.2f * u, 22f * u)
                    }
                    drawPath(frontTail, tint, style = stroke)

                    listOf(5.4f, 9.6f, 13.8f).forEach { x ->
                        drawCircle(tint, 0.9f * u, Offset(x * u, 7.8f * u))
                    }
                    listOf(14f, 18f, 22f).forEach { x ->
                        drawCircle(tint, 0.95f * u, Offset(x * u, 16.1f * u))
                    }
                }

                PostillaFeedGlyph.GRID -> {
                    val positions = listOf(
                        Offset(2.1f * u, 2.1f * u),
                        Offset(14.4f * u, 2.1f * u),
                        Offset(2.1f * u, 14.4f * u),
                        Offset(14.4f * u, 14.4f * u)
                    )
                    positions.forEach { topLeft ->
                        drawRoundRect(
                            color = tint,
                            topLeft = topLeft,
                            size = Size(9.4f * u, 9.4f * u),
                            cornerRadius = CornerRadius(2.4f * u),
                            style = stroke
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedContentFilterIconTab(
    filter: FeedContentFilter,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, description) = when (filter) {
        FeedContentFilter.ALL -> Icons.Outlined.GridView to stringResource(R.string.tab_all)
        FeedContentFilter.TEXT_ONLY -> Icons.AutoMirrored.Outlined.Article to stringResource(R.string.tab_text)
        FeedContentFilter.ARTICLES_ONLY -> Icons.Outlined.MenuBook to stringResource(R.string.tab_articles)
        FeedContentFilter.GALLERY_ONLY -> Icons.Outlined.Photo to stringResource(R.string.tab_gallery)
        FeedContentFilter.POLLS_ONLY -> Icons.Outlined.HowToVote to stringResource(R.string.tab_polls)
        FeedContentFilter.MARKETPLACE_ONLY -> Icons.Outlined.Storefront to stringResource(R.string.tab_marketplace)
        FeedContentFilter.STORIES_ONLY -> Icons.Outlined.AutoStories to stringResource(R.string.tab_stories)
        FeedContentFilter.LIVE_STREAMS_ONLY -> Icons.Outlined.LiveTv to stringResource(R.string.tab_live)
    }
    Column(
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(22.dp),
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (selected) {
            Spacer(Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

private fun formatFeedArticleTimestamp(epoch: Long): String {
    val now = System.currentTimeMillis() / 1000
    val diff = now - epoch
    return when {
        diff < 60 -> "now"
        diff < 3600 -> "${diff / 60}m"
        diff < 86400 -> "${diff / 3600}h"
        diff < 604800 -> "${diff / 86400}d"
        else -> java.text.SimpleDateFormat("MMM d", java.util.Locale.US)
            .format(java.util.Date(epoch * 1000))
    }
}
