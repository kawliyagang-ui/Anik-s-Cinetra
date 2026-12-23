package com.example

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.ui.CinetraGlassBackground
import com.cinetra.shared.ui.LocalCompactChipsEnabled
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.OttPlatform
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.tmdb.TmdbRepository
import com.cinetra.shared.ui.OfflineBanner
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UiState
import com.cinetra.shared.util.observeNetworkConnected
import com.example.data.AppUiPreferencesStore
import com.example.data.CinetraMainRepository
import com.cinetra.shared.theme.CinetraColorMath
import com.example.data.HomeCatalogCacheStore
import com.example.data.HomeLayoutPreferencesStore
import com.example.data.LocalLibraryStore
import com.example.data.ProfileAndSyncRepository
import com.example.data.ReviewsRepository
import com.example.data.downloads.CinetraDatabase
import com.example.data.downloads.CinetraDownloadManager
import com.example.data.downloads.DownloadNotificationHelper
import com.example.data.downloads.DownloadedMediaEntity
import com.example.data.downloads.DownloadsRepository
import com.example.data.localmedia.LocalMediaRepository
import com.example.data.localmedia.LocalVideoEntity
import com.example.notifications.FollowedSeriesStore
import com.example.notifications.FollowedSeriesWorkScheduler
import com.example.notifications.LatestReleasesWorkScheduler
import com.example.notifications.NotificationDeepLinkParser
import com.example.notifications.NotificationDeepLinkTarget
import com.example.notifications.ReleaseNotificationHelper
import com.example.player.PlayerSettingsStore
import com.example.player.UniversalPlaybackItem
import com.example.security.SecurityPreferencesStore
import com.example.update.AppInstaller
import com.example.update.AppUpdateCheckErrorDialog
import com.example.update.AppUpdateDialog
import com.example.update.AppUpdatePolicy
import com.example.update.AppUpdatePreferences
import com.example.update.GithubReleaseInfo
import com.example.update.GithubUpdater
import com.example.update.UpdateCheckException
import com.example.update.UpdateDownloadState
import kotlinx.coroutines.Job
import com.example.ui.player.ChromelessEmbedPlayerScreen
import com.example.ui.player.CinetraUniversalPlayerScreen
import com.example.ui.player.ExternalDownloadLauncher
import com.example.ui.player.PlayerSettingsScreen
import com.example.ui.player.StreamRipResolverDialog
import com.example.theme.ThemePreferencesStore
import com.example.theme.AppThemeState
import com.example.ui.splash.CinetraAppOpeningSplash
import com.example.ui.splash.StartupDeferralPolicy
import com.example.ui.recovery.CinetraStartupRecoveryScreen
import com.example.ui.recovery.StartupRecoveryHelper
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.screens.ActivePlayerRequest
import com.example.ui.screens.AdminMultiServerEmbedPlayer
import com.example.ui.screens.AppearanceAndThemeScreen
import com.example.ui.screens.CatalogBrowseScreen
import com.example.ui.tour.CinetraCoachMarkOverlay
import com.example.ui.tour.CinetraTourEngine
import com.example.ui.tour.LocalTourAnchors
import com.example.ui.tour.TourAnchorKey
import com.example.ui.tour.TourAnchorRegistry
import com.example.ui.tour.TourSessionState
import com.example.ui.tour.TourTransitionResult
import com.example.ui.tour.tourAnchor
import com.example.ui.screens.DetailsLayoutCustomizeSheet
import com.example.ui.screens.FirstOpenFanCardDialog
import com.example.ui.screens.HomeLayoutCustomizeSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LegalDocType
import com.example.ui.screens.LegalDocumentScreen
import com.example.ui.screens.AiChatMode
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.LiveSportsScreen
import com.example.ui.screens.LocalLibraryScreen
import com.example.ui.screens.MatchCentreScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.MoviesScreen
import com.example.ui.screens.MyDownloadsScreen
import com.example.ui.screens.New24HoursScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.screens.PrivateZoneScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.adgate.AdGateActionType
import com.example.adgate.AdGateStage
import com.example.adgate.ExternalAdGateLogic
import com.example.adgate.ExternalAdLaunchResult
import com.example.adgate.ExternalAdLauncher
import com.example.adgate.PendingAdGateState
import com.example.adgate.PendingAdGateStore
import com.example.audio.TapSoundManager
import android.view.MotionEvent
import com.example.ui.screens.SmartLinkAdGateScreen
import com.example.ui.screens.StandaloneSearchScreen
import com.example.ui.screens.TvSeriesDetailScreen
import com.example.ui.screens.TvShowsScreen
import com.example.ui.security.AppLockOverlay
import com.example.data.ContinueWatchingItem
import com.example.data.ContinueWatchingKind
import com.example.viewmodel.AdGateLaunchPolicy
import com.example.viewmodel.AdGateSurface
import com.example.viewmodel.AdGateTapAction
import com.example.viewmodel.BrowseDestination
import com.example.viewmodel.MainViewModel
import com.google.firebase.firestore.FirebaseFirestore
import androidx.compose.runtime.withFrameNanos
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    SEARCH("Search", Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
    DOWNLOADS("Downloads", Icons.Filled.Download, Icons.Outlined.Download, "nav_downloads"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
}

internal fun shouldShowCatalogOfflineBanner(
    isInPipMode: Boolean,
    isOpeningSplashVisible: Boolean,
    isAppLocked: Boolean,
    hasActiveAdGate: Boolean,
    hasActivePlayer: Boolean,
    hasActiveUniversalPlayer: Boolean,
    showAppearanceSettings: Boolean,
    showPlayerSettings: Boolean,
    showLocalLibrary: Boolean,
    showDownloadsScreen: Boolean,
    showNew24HoursScreen: Boolean,
    showAiChatScreen: Boolean,
    showMatchCentreScreen: Boolean,
    showLiveSportsScreen: Boolean,
    showPrivacyPolicy: Boolean,
    showTermsAndConditions: Boolean,
    showSecurityPolicy: Boolean,
    hasSelectedMovie: Boolean,
    hasSelectedTv: Boolean,
    showPrivateZoneScreen: Boolean,
    showSearchScreen: Boolean,
    hasActiveBrowseDestination: Boolean,
    currentTab: MainTab,
): Boolean {
    if (
        isInPipMode ||
        isOpeningSplashVisible ||
        isAppLocked ||
        hasActiveAdGate ||
        hasActivePlayer ||
        hasActiveUniversalPlayer
    ) {
        return false
    }
    return when {
        showAppearanceSettings ||
            showPlayerSettings ||
            showLocalLibrary ||
            showDownloadsScreen ||
            showNew24HoursScreen ||
            showAiChatScreen ||
            showMatchCentreScreen ||
            showLiveSportsScreen ||
            showPrivacyPolicy ||
            showTermsAndConditions ||
            showSecurityPolicy -> false
        hasSelectedMovie || hasSelectedTv -> true
        showPrivateZoneScreen -> false
        showSearchScreen || hasActiveBrowseDestination -> true
        else -> currentTab == MainTab.HOME ||
            currentTab == MainTab.SEARCH
    }
}

class MainActivity : ComponentActivity() {

    private var isInPipModeState by mutableStateOf(false)
    private var openDownloadsSignal by mutableStateOf(0)
    private var notificationDeepLinkTarget by mutableStateOf<NotificationDeepLinkTarget?>(null)
    private var notificationDeepLinkSignal by mutableStateOf(0)
    private var fatalStartupError by mutableStateOf<Throwable?>(null)
    private var tapSoundManager: TapSoundManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        runCatching { consumeOpenDownloadsIntent(intent) }
        runCatching { consumeNotificationDeepLinkIntent(intent) }
        val themeStore = runCatching { ThemePreferencesStore(applicationContext) }.getOrNull()
        val initialTheme = themeStore?.readInitialSync() ?: AppThemeState()
        val uiPrefsStore = runCatching { AppUiPreferencesStore(applicationContext) }.getOrNull()
        tapSoundManager = runCatching {
            TapSoundManager(
                context = applicationContext,
                initialEnabled = uiPrefsStore?.isTapSoundEnabledSync() ?: true,
            )
        }.getOrNull()
        setContent {
            val fatalError = fatalStartupError
            if (fatalError != null) {
                CinetraStartupRecoveryScreen(
                    error = fatalError,
                    onRetry = {
                        fatalStartupError = null
                        recreate()
                    },
                    onResetAppCache = {
                        StartupRecoveryHelper.resetAppCache(applicationContext)
                        fatalStartupError = null
                        recreate()
                    },
                )
            } else {
                val activeTheme = themeStore?.themeState?.collectAsStateWithLifecycle(initialValue = initialTheme)?.value ?: initialTheme
                CinetraTheme(
                    themeMode = activeTheme.themeMode,
                    accentColor = activeTheme.accentColor,
                ) {
                    val palette = CinetraTheme.palette
                    val view = LocalView.current
                    if (!view.isInEditMode) {
                        SideEffect {
                            val window = (view.context as? Activity)?.window
                            if (window != null) {
                                val controller = WindowCompat.getInsetsController(window, view)
                                controller.isAppearanceLightStatusBars = !palette.isDark
                                controller.isAppearanceLightNavigationBars = !palette.isDark
                            }
                        }
                    }
                    CinetraMainRoot(
                        isInPipMode = isInPipModeState,
                        themePreferencesStore = themeStore,
                        initialTheme = initialTheme,
                        openDownloadsSignal = openDownloadsSignal,
                        notificationDeepLinkTarget = notificationDeepLinkTarget,
                        notificationDeepLinkSignal = notificationDeepLinkSignal,
                        onNotificationDeepLinkConsumed = { notificationDeepLinkTarget = null },
                        onTapSoundEnabledChanged = { enabled -> tapSoundManager?.setEnabled(enabled) },
                        onFatalError = { err -> fatalStartupError = err },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenDownloadsIntent(intent)
        consumeNotificationDeepLinkIntent(intent)
    }

    private fun consumeOpenDownloadsIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(DownloadNotificationHelper.EXTRA_OPEN_DOWNLOADS, false) == true) {
            intent.removeExtra(DownloadNotificationHelper.EXTRA_OPEN_DOWNLOADS)
            openDownloadsSignal += 1
        }
    }

    private fun consumeNotificationDeepLinkIntent(intent: Intent?) {
        val parsed = NotificationDeepLinkParser.parse(intent) ?: return
        NotificationDeepLinkParser.clearFromIntent(intent)
        notificationDeepLinkTarget = parsed
        notificationDeepLinkSignal += 1
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        tapSoundManager?.onDispatchTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onDestroy() {
        tapSoundManager?.release()
        tapSoundManager = null
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }
}

@Composable
fun CinetraMainRoot(
    isInPipMode: Boolean = false,
    themePreferencesStore: ThemePreferencesStore? = null,
    initialTheme: AppThemeState? = null,
    openDownloadsSignal: Int = 0,
    notificationDeepLinkTarget: NotificationDeepLinkTarget? = null,
    notificationDeepLinkSignal: Int = 0,
    onNotificationDeepLinkConsumed: () -> Unit = {},
    onTapSoundEnabledChanged: (Boolean) -> Unit = {},
    onFatalError: (Throwable) -> Unit = {},
) {
    val context = LocalContext.current
    val palette = CinetraTheme.palette
    val resolvedThemeStore = remember(context, themePreferencesStore) {
        themePreferencesStore ?: ThemePreferencesStore(context.applicationContext)
    }
    val isConnected by context.observeNetworkConnected().collectAsStateWithLifecycle(initialValue = true)
    var splashOpeningVisible by remember { mutableStateOf(!isInPipMode) }
    var homeFirstFrameReady by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        CinetraMainShell(
            isInPipMode = isInPipMode,
            isConnected = isConnected,
            isOpeningSplashVisible = splashOpeningVisible,
            themePreferencesStore = resolvedThemeStore,
            initialTheme = initialTheme,
            openDownloadsSignal = openDownloadsSignal,
            notificationDeepLinkTarget = notificationDeepLinkTarget,
            notificationDeepLinkSignal = notificationDeepLinkSignal,
            onNotificationDeepLinkConsumed = onNotificationDeepLinkConsumed,
            onTapSoundEnabledChanged = onTapSoundEnabledChanged,
            onFirstFrameRendered = { homeFirstFrameReady = true },
        )

        if (splashOpeningVisible) {
            CinetraAppOpeningSplash(
                isHomeReady = homeFirstFrameReady,
                onDismiss = { splashOpeningVisible = false },
            )
        }
    }
}

@Composable
private fun CinetraMainShell(
    isInPipMode: Boolean,
    isConnected: Boolean,
    isOpeningSplashVisible: Boolean = false,
    themePreferencesStore: ThemePreferencesStore,
    initialTheme: AppThemeState? = null,
    openDownloadsSignal: Int = 0,
    notificationDeepLinkTarget: NotificationDeepLinkTarget? = null,
    notificationDeepLinkSignal: Int = 0,
    onNotificationDeepLinkConsumed: () -> Unit = {},
    onTapSoundEnabledChanged: (Boolean) -> Unit = {},
    onFirstFrameRendered: () -> Unit = {},
) {
    val viewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = runCatching { app.getString(R.string.firestore_database_id) }.getOrNull()
                val db = runCatching {
                    if (!dbId.isNullOrBlank()) FirebaseFirestore.getInstance(dbId) else FirebaseFirestore.getInstance()
                }.getOrElse { FirebaseFirestore.getInstance() }
                val roomDb = CinetraDatabase.getInstance(app.applicationContext)
                val downloadsRepo = DownloadsRepository(roomDb.downloadsDao())
                val downloadMgr = CinetraDownloadManager.getInstance(app.applicationContext)
                val localMediaRepo = LocalMediaRepository(app.applicationContext, roomDb.localMediaDao())
                val playerSettingsStore = PlayerSettingsStore(app.applicationContext)
                MainViewModel(
                    repository = CinetraMainRepository(db),
                    localLibrary = LocalLibraryStore(app.applicationContext),
                    downloadsRepository = downloadsRepo,
                    downloadManager = downloadMgr,
                    localMediaRepository = localMediaRepo,
                    playerSettingsStore = playerSettingsStore,
                    themePreferencesStore = themePreferencesStore,
                    tmdbRepository = TmdbRepository(BuildConfig.TMDB_API_KEY),
                    homeCatalogCacheStore = HomeCatalogCacheStore(app.applicationContext),
                    onNewReleaseAlertsSync = { enabled ->
                        LatestReleasesWorkScheduler.sync(app.applicationContext, enabled)
                    },
                    securityStore = SecurityPreferencesStore(app.applicationContext),
                    homeLayoutStore = HomeLayoutPreferencesStore(app.applicationContext),
                    followedSeriesStore = FollowedSeriesStore(app.applicationContext),
                    reviewsRepository = ReviewsRepository(db),
                    profileAndSyncRepository = ProfileAndSyncRepository(app.applicationContext, db),
                    appUiPreferencesStore = AppUiPreferencesStore(app.applicationContext),
                    onFollowedSeriesSync = { hasShows ->
                        FollowedSeriesWorkScheduler.sync(app.applicationContext, hasShows)
                    },
                    initialThemeSnapshotOverride = initialTheme,
                )
            }
        },
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val resolverRequest by viewModel.activeResolverRequest.collectAsStateWithLifecycle()
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val fanProfileState by viewModel.fanProfileState.collectAsStateWithLifecycle()
    val homeLayout by viewModel.homeLayout.collectAsStateWithLifecycle()
    val appUiPrefs by viewModel.appUiPrefs.collectAsStateWithLifecycle()
    val appUiPrefsLoaded by viewModel.appUiPrefsLoaded.collectAsStateWithLifecycle()
    val newIn24Hours by viewModel.newIn24Hours.collectAsStateWithLifecycle()
    val downloadsBadgeCount = allDownloads.size

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    val homeListState = rememberLazyListState()
    val searchGridState = rememberLazyGridState()
    var activeBrowseDestination by remember { mutableStateOf<BrowseDestination?>(null) }
    val browseGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val browseFilters = remember { mutableMapOf<String, String>() }
    var searchFilterType by remember { mutableStateOf("All") }
    var searchGenreFilter by remember { mutableStateOf<String?>(null) }
    var selectedMovie by remember { mutableStateOf<Movie?>(null) }
    var selectedTv by remember { mutableStateOf<TvSeries?>(null) }
    var showDownloadsScreen by remember { mutableStateOf(false) }
    var showLocalLibrary by remember { mutableStateOf(false) }
    var showSearchScreen by remember { mutableStateOf(false) }
    var searchAutoFocusPending by remember { mutableStateOf(false) }
    var showNew24HoursScreen by remember { mutableStateOf(false) }
    var showLiveSportsScreen by remember { mutableStateOf(false) }
    var showMatchCentreScreen by remember { mutableStateOf(false) }
    var showAiChatScreen by remember { mutableStateOf(false) }
    var aiChatInitialMode by remember { mutableStateOf(AiChatMode.ASSISTANT) }
    var showPrivateZoneScreen by remember { mutableStateOf(false) }
    var showHomeLayoutSheet by remember { mutableStateOf(false) }
    var showDetailsLayoutSheet by remember { mutableStateOf(false) }
    val homeTourRegistry = remember { TourAnchorRegistry() }
    var homeTourSession by remember { mutableStateOf(TourSessionState()) }
    var autoHomeTourTriggered by remember { mutableStateOf(false) }
    var pendingReplayPlayerTour by remember { mutableStateOf(false) }
    var showPlayerSettings by remember { mutableStateOf(false) }
    var showAppearanceSettings by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var showTermsAndConditions by remember { mutableStateOf(false) }
    var showSecurityPolicy by remember { mutableStateOf(false) }
    var activePlayer by remember { mutableStateOf<ActivePlayerRequest?>(null) }
    var activeUniversalPlayer by remember { mutableStateOf<UniversalPlaybackItem?>(null) }
    var miniPlayerSession by remember { mutableStateOf<Pair<UniversalPlaybackItem, Long>?>(null) }
    val pendingAdGateStore = remember(context) { PendingAdGateStore(context.applicationContext) }
    var activeAdGate by remember { mutableStateOf<PendingAdGateState?>(pendingAdGateStore.load()) }
    var pendingAdCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var adGateLaunchError by remember { mutableStateOf<String?>(null) }
    var isCheckingAdGate by remember { mutableStateOf(false) }
    val insideApprovedAdGateCallback = remember { AtomicBoolean(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var offlineNoticeDismissed by rememberSaveable { mutableStateOf(false) }

    val invokeApprovedAction: (() -> Unit) -> Unit = { action ->
        insideApprovedAdGateCallback.set(true)
        try {
            action()
        } catch (err: Exception) {
            viewModel.showMessage(err.localizedMessage ?: "Unable to open title right now.")
        } finally {
            insideApprovedAdGateCallback.set(false)
        }
    }

    val runWithAdGateMeta: (
        actionType: AdGateActionType,
        actionLabel: String,
        resumeContentId: String,
        resumeDownloadId: String,
        resumeMediaType: String,
        resumeEmbedUrl: String,
        action: () -> Unit,
    ) -> Unit = { actionType, actionLabel, resumeContentId, resumeDownloadId, resumeMediaType, resumeEmbedUrl, action ->
        if (!isConnected) {
            invokeApprovedAction(action)
        } else {
            when (
                AdGateLaunchPolicy.resolveTap(
                    isChecking = isCheckingAdGate,
                    insideApprovedCallback = insideApprovedAdGateCallback.get(),
                )
            ) {
                AdGateTapAction.RUN_DIRECT_ALREADY_APPROVED -> {
                    invokeApprovedAction(action)
                }
                AdGateTapAction.IGNORE_BUSY_WITH_FEEDBACK -> {
                    viewModel.showMessage("Checking access… please wait")
                }
                AdGateTapAction.START_CHECK -> {
                    scope.launch {
                        isCheckingAdGate = true
                        var pendingGateUrl: String? = null
                        try {
                            val gateCheck = viewModel.checkAdGateForAction(
                                isOnline = isConnected,
                                surface = AdGateSurface.DETAILS_ENTRY,
                            )
                            if (gateCheck.requiresGate && gateCheck.smartLinkUrl.isNotBlank()) {
                                pendingGateUrl = gateCheck.smartLinkUrl
                            }
                        } catch (e: CancellationException) {
                            isCheckingAdGate = false
                            throw e
                        } catch (_: Exception) {
                            if (isConnected) {
                                val fallbackSettings = viewModel.appSettings.value
                                val fallbackLink = fallbackSettings.adSmartLink.trim()
                                if (fallbackSettings.adGateEnabled && fallbackLink.isNotBlank()) {
                                    pendingGateUrl = fallbackLink
                                }
                            }
                        } finally {
                            isCheckingAdGate = false
                        }

                        if (isConnected && !pendingGateUrl.isNullOrBlank()) {
                            val newState = PendingAdGateState(
                                smartLinkUrl = pendingGateUrl,
                                stage = AdGateStage.NOTICE,
                                launchedAtMs = 0L,
                                actionType = actionType,
                                actionLabel = actionLabel,
                                resumeContentId = resumeContentId,
                                resumeDownloadId = resumeDownloadId,
                                resumeMediaType = resumeMediaType,
                                resumeEmbedUrl = resumeEmbedUrl,
                            )
                            pendingAdGateStore.save(newState)
                            pendingAdCallback = action
                            adGateLaunchError = null
                            activeAdGate = newState
                        } else {
                            invokeApprovedAction(action)
                        }
                    }
                }
            }
        }
    }

    val openMovie: (Movie) -> Unit = { movie ->
        runWithAdGateMeta(
            AdGateActionType.DETAILS,
            movie.title,
            movie.id,
            "",
            "movie",
            "",
        ) {
            selectedTv = null
            selectedMovie = movie
        }
    }
    val openTv: (TvSeries) -> Unit = { series ->
        runWithAdGateMeta(
            AdGateActionType.DETAILS,
            series.title,
            series.id,
            "",
            "tv",
            "",
        ) {
            selectedMovie = null
            selectedTv = series
        }
    }

    LaunchedEffect(isConnected) {
        if (isConnected) {
            offlineNoticeDismissed = false
        }
    }

    LaunchedEffect(isConnected, activeAdGate) {
        if (!isConnected && activeAdGate != null) {
            val proceed = pendingAdCallback
            pendingAdGateStore.clear()
            activeAdGate = null
            pendingAdCallback = null
            adGateLaunchError = null
            if (proceed != null) {
                invokeApprovedAction(proceed)
            }
        }
    }

    LaunchedEffect(appUiPrefs.tapSoundEnabled) {
        onTapSoundEnabledChanged(appUiPrefs.tapSoundEnabled)
    }

    LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0) {
            selectedMovie = null
            selectedTv = null
            activeBrowseDestination = null
            showLocalLibrary = false
            showSearchScreen = false
            showNew24HoursScreen = false
            showLiveSportsScreen = false
            showMatchCentreScreen = false
            showAiChatScreen = false
            showPrivateZoneScreen = false
            showPlayerSettings = false
            showAppearanceSettings = false
            showPrivacyPolicy = false
            showTermsAndConditions = false
            showSecurityPolicy = false
            showDownloadsScreen = false
            currentTab = MainTab.DOWNLOADS
        }
    }

    LaunchedEffect(notificationDeepLinkSignal, notificationDeepLinkTarget) {
        val target = notificationDeepLinkTarget ?: return@LaunchedEffect
        onNotificationDeepLinkConsumed()
        activeBrowseDestination = null
        showLocalLibrary = false
        showSearchScreen = false
        showNew24HoursScreen = false
        showLiveSportsScreen = false
        showMatchCentreScreen = false
        showAiChatScreen = false
        showPrivateZoneScreen = false
        showPlayerSettings = false
        showAppearanceSettings = false
        showPrivacyPolicy = false
        showTermsAndConditions = false
        showSecurityPolicy = false
        showDownloadsScreen = false
        showNotifications = false
        currentTab = MainTab.HOME

        val (resolvedMovie, resolvedTv) = viewModel.resolveNotificationDeepLink(target)
        when {
            resolvedMovie != null -> openMovie(resolvedMovie)
            resolvedTv != null -> openTv(resolvedTv)
            else -> {
                selectedMovie = null
                selectedTv = null
                currentTab = MainTab.HOME
            }
        }
    }

    var showFirstLaunchDialog by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.setNotificationPromptShown(true)
    }

    var availableUpdate by remember { mutableStateOf<GithubReleaseInfo?>(null) }
    var updateCheckErrorMessage by remember { mutableStateOf<String?>(null) }
    var updateDownloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var isCheckingForUpdates by remember { mutableStateOf(false) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    needsInstallPermission = !AppInstaller.canInstallPackages(context)
                    viewModel.retryPendingFanProfileRemoteSync()
                }
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    viewModel.checkAppLockOnForeground()
                }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    viewModel.recordAppBackgrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val checkForAppUpdate: (Boolean) -> Unit = { manual ->
        if (!isCheckingForUpdates) {
            val nowMs = System.currentTimeMillis()
            val shouldRun = manual || AppUpdatePolicy.shouldAutoCheck(
                lastCheckMs = AppUpdatePreferences.getLastCheckTime(context),
                nowMs = nowMs,
            )
            if (shouldRun) {
                scope.launch {
                    isCheckingForUpdates = true
                    if (manual) {
                        updateCheckErrorMessage = null
                    }
                    try {
                        val result = GithubUpdater.fetchLatestRelease(appVersion = BuildConfig.VERSION_NAME)
                        result.onSuccess { release ->
                            AppUpdatePreferences.saveLastKnownRelease(
                                context = context,
                                release = release,
                                checkedAtMs = System.currentTimeMillis(),
                            )
                            val today = java.time.LocalDate.now().toString()
                            val shouldOffer = AppUpdatePolicy.shouldOfferUpdate(
                                remoteVersion = release.versionName,
                                installedVersion = BuildConfig.VERSION_NAME,
                                dismissedVersion = AppUpdatePreferences.getDismissedVersion(context),
                                dismissedDate = AppUpdatePreferences.getDismissedDate(context),
                                todayDate = today,
                                manualCheck = manual,
                                installedVersionCode = BuildConfig.VERSION_CODE,
                            )
                            if (shouldOffer) {
                                updateCheckErrorMessage = null
                                updateDownloadState = UpdateDownloadState.Idle
                                needsInstallPermission = !AppInstaller.canInstallPackages(context)
                                availableUpdate = release
                            } else if (manual) {
                                viewModel.showMessage("You're up to date (v${BuildConfig.VERSION_NAME})")
                            }
                        }.onFailure { err ->
                            if (manual) {
                                updateCheckErrorMessage = (err as? UpdateCheckException)?.userMessage
                                    ?: "Unable to check for updates right now. Please try again or open the download page directly."
                            }
                        }
                    } finally {
                        isCheckingForUpdates = false
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        onFirstFrameRendered()
    }

    LaunchedEffect(Unit) {
        viewModel.attachUpdatesSeenPrefsAsync(context)
        launch(Dispatchers.IO) {
            delay(StartupDeferralPolicy.FIRST_FRAME_IDLE_DELAY_MS)
            runCatching { ReleaseNotificationHelper.ensureChannel(context.applicationContext) }
        }
        launch {
            delay(StartupDeferralPolicy.PROFILE_SYNC_DELAY_MS)
            viewModel.ensureAutoFanProfile()
        }
        launch {
            delay(StartupDeferralPolicy.NOTIFICATION_PROMPT_DELAY_MS)
            val permissionAlreadyGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            if (permissionAlreadyGranted) {
                viewModel.setNotificationPromptShown(true)
                showFirstLaunchDialog = false
            } else if (viewModel.shouldShowNotificationPrompt()) {
                showFirstLaunchDialog = true
            }
        }
        launch {
            delay(StartupDeferralPolicy.UPDATE_CHECK_DELAY_MS)
            checkForAppUpdate(false)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearActionMessage()
        }
    }

    val openEmbedPlayerWithHistory: (ActivePlayerRequest) -> Unit = { req ->
        viewModel.recordEmbedWatch(
            mediaType = req.mediaType,
            contentId = req.contentId.ifBlank { req.currentEpisodeId ?: req.title },
            seriesId = req.seriesId,
            tmdbId = req.tmdbId ?: req.seriesTmdbId,
            anilistId = req.anilistId ?: req.seriesAnilistId,
            title = req.title,
            subtitle = if (req.mediaType == "episode" && req.seasonNumber != null && req.episodeNumber != null) {
                "S${req.seasonNumber} • E${req.episodeNumber}"
            } else {
                req.subtitle
            },
            posterUrl = req.posterUrl,
            seasonNumber = req.seasonNumber,
            episodeNumber = req.episodeNumber,
            embedUrl = req.embedUrl,
        )
        activePlayer = req
    }

    val launchOfflineDownloadPlayer = { item: DownloadedMediaEntity, playlist: List<DownloadedMediaEntity> ->
        scope.launch {
            activeUniversalPlayer = viewModel.buildPlaybackItemFromDownload(item, playlist)
        }
        Unit
    }
    val launchLocalVideoPlayer = { video: LocalVideoEntity, playlist: List<LocalVideoEntity> ->
        scope.launch {
            activeUniversalPlayer = viewModel.buildPlaybackItemFromLocalVideo(video, playlist)
        }
        Unit
    }

    // Full-screen App Lock Overlay (takes priority over all screens)
    if (isAppLocked) {
        AppLockOverlay(
            biometricEnabled = securityState.appLockBiometricEnabled,
            attemptState = securityState.appLockAttempts,
            onVerifyPin = viewModel::unlockAppWithPin,
            onBiometricSuccess = viewModel::unlockAppWithBiometric,
            onRecoverWithCode = viewModel::recoverAppLockWithCode,
            onEmergencyReset = viewModel::emergencyResetLocksSafely,
        )
        return
    }

    // Full-screen External Chrome Smart Link Ad Gate (persisted across rotation & process death)
    val adGateReq = activeAdGate
    if (adGateReq != null) {
        val cancelGate: () -> Unit = {
            pendingAdGateStore.clear()
            activeAdGate = ExternalAdGateLogic.onCancelled()
            pendingAdCallback = null
            adGateLaunchError = null
        }
        BackHandler(onBack = cancelGate)
        SmartLinkAdGateScreen(
            pendingState = adGateReq,
            launchError = adGateLaunchError,
            onOpenAdInChrome = {
                when (ExternalAdLauncher.launch(context, adGateReq.smartLinkUrl)) {
                    ExternalAdLaunchResult.LAUNCHED_CHROME,
                    ExternalAdLaunchResult.LAUNCHED_DEFAULT_BROWSER -> {
                        val updated = ExternalAdGateLogic.onBrowserLaunched(adGateReq, System.currentTimeMillis())
                        pendingAdGateStore.save(updated)
                        adGateLaunchError = null
                        activeAdGate = updated
                    }
                    ExternalAdLaunchResult.INVALID_URL -> {
                        activeAdGate = ExternalAdGateLogic.onLaunchFailed(adGateReq)
                        adGateLaunchError = "অবৈধ বিজ্ঞাপন লিংক। এখন আনলক করা যাবে না। • Invalid ad link. Cannot open or unlock."
                    }
                    ExternalAdLaunchResult.NO_BROWSER -> {
                        activeAdGate = ExternalAdGateLogic.onLaunchFailed(adGateReq)
                        adGateLaunchError = "Chrome বা কোনো ব্রাউজার পাওয়া যায়নি। দয়া করে একটি ব্রাউজার ইনস্টল করুন। • No browser found on this device. Cannot unlock."
                    }
                }
            },
            onContinue = {
                if (ExternalAdGateLogic.canContinue(adGateReq, System.currentTimeMillis())) {
                    val proceed = pendingAdCallback
                    val resumeDownloadId = adGateReq.resumeDownloadId
                    val resumeContentId = adGateReq.resumeContentId
                    val resumeMediaType = adGateReq.resumeMediaType
                    val label = adGateReq.actionLabel
                    viewModel.markAdUnlocked()
                    pendingAdGateStore.clear()
                    activeAdGate = null
                    pendingAdCallback = null
                    adGateLaunchError = null
                    if (proceed != null) {
                        invokeApprovedAction(proceed)
                    } else if (resumeDownloadId.isNotBlank()) {
                        viewModel.resumeDownload(resumeDownloadId)
                    } else if (adGateReq.actionType == AdGateActionType.DETAILS && resumeContentId.isNotBlank()) {
                        val restoredMovie = if (resumeMediaType == "movie") {
                            (moviesState as? UiState.Success)?.data?.firstOrNull { it.id == resumeContentId }
                        } else null
                        val restoredTv = if (resumeMediaType == "tv") {
                            (tvState as? UiState.Success)?.data?.firstOrNull { it.id == resumeContentId }
                        } else null
                        when {
                            restoredMovie != null -> {
                                selectedTv = null
                                selectedMovie = restoredMovie
                            }
                            restoredTv != null -> {
                                selectedMovie = null
                                selectedTv = restoredTv
                            }
                            else -> {
                                val suffix = if (label.isNotBlank()) " for $label" else ""
                                viewModel.showMessage("6-hour ad-free access unlocked. Tap title again$suffix.")
                            }
                        }
                    } else {
                        val suffix = if (label.isNotBlank()) " for $label" else ""
                        viewModel.showMessage("6-hour ad-free access unlocked. Tap title again$suffix.")
                    }
                }
            },
            onCancel = cancelGate,
        )
        return
    }

    // Cinetra Player (single FFmpeg / libmpv core)
    val universalReq = activeUniversalPlayer
    if (universalReq != null) {
        CinetraUniversalPlayerScreen(
            item = universalReq,
            settings = playerSettings,
            isInPipMode = isInPipMode,
            initialSubtitleDelayMs = viewModel.lookupPerFileSubtitleDelay(universalReq),
            onSaveProgress = viewModel::saveUniversalPlaybackPosition,
            onSelectNextItem = { nextItem ->
                activeUniversalPlayer = nextItem.copy(playlist = universalReq.playlist)
            },
            onUpdateDecoder = viewModel::updatePlayerDecoder,
            onUpdateLongPressSpeed = viewModel::updateLongPressSpeed,
            onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
            onResetSubtitleStyle = viewModel::resetSubtitleStyle,
            onSavePerFileSubtitleDelay = viewModel::savePerFileSubtitleDelay,
            onUpdateDefaultScaleMode = viewModel::updateDefaultScaleMode,
            onUpdateDataSaver = viewModel::updateDataSaverEnabled,
            onSwitchToEmbedServer = { srv ->
                val current = activeUniversalPlayer
                activeUniversalPlayer = null
                miniPlayerSession = null
                if (current != null) {
                    val idx = current.serverOptions.indexOfFirst { it.url == srv.url }.coerceAtLeast(0)
                    activePlayer = ActivePlayerRequest(
                        title = current.title,
                        subtitle = srv.label,
                        embedUrl = srv.url,
                        serverOptions = current.serverOptions,
                        activeServerIndex = idx,
                    )
                }
            },
            onMinimizeToMiniPlayer = if (playerSettings.miniPlayerEnabled) {
                { minimizedItem, posMs ->
                    miniPlayerSession = minimizedItem to posMs
                    activeUniversalPlayer = null
                }
            } else null,
            playerTourSeenV187 = appUiPrefs.playerTourSeenV187,
            playerTourPrefsLoaded = appUiPrefsLoaded,
            forceReplayPlayerTour = pendingReplayPlayerTour,
            onMarkPlayerTourSeen = viewModel::markPlayerTourSeenV187,
            onReplayPlayerTourConsumed = { pendingReplayPlayerTour = false },
            onExit = {
                miniPlayerSession = null
                activeUniversalPlayer = null
            },
        )
        return
    }

    // Dedicated Full-Screen Embed Streaming Screen (Admin multi-server or VidRift)
    val playerReq = activePlayer
    if (playerReq != null) {
        if (playerReq.serverOptions.size > 1) {
            AdminMultiServerEmbedPlayer(
                title = playerReq.title,
                subtitle = playerReq.subtitle,
                servers = playerReq.serverOptions,
                initialIndex = playerReq.activeServerIndex,
                onExit = { activePlayer = null },
            )
        } else {
            ChromelessEmbedPlayerScreen(
                title = playerReq.title,
                embedUrl = playerReq.embedUrl,
                onExit = { activePlayer = null },
            )
        }
        return
    }

    val palette = CinetraTheme.palette
    val isSubScreenOpen = selectedMovie != null ||
        selectedTv != null ||
        showDownloadsScreen ||
        showLocalLibrary ||
        showNew24HoursScreen ||
        showLiveSportsScreen ||
        showMatchCentreScreen ||
        showAiChatScreen ||
        showPrivateZoneScreen ||
        showPlayerSettings ||
        showAppearanceSettings ||
        showPrivacyPolicy ||
        showTermsAndConditions ||
        showSecurityPolicy

    val handleHomeTourResult: (TourTransitionResult) -> Unit = { result ->
        homeTourSession = result.nextState
        if (result.finished && result.shouldPersistSeen) {
            viewModel.markHomeTourSeenV187()
        }
    }

    val startHomeTour: (Boolean) -> Unit = { replay ->
        selectedMovie = null
        selectedTv = null
        activeBrowseDestination = null
        showLocalLibrary = false
        showDownloadsScreen = false
        showSearchScreen = false
        showNew24HoursScreen = false
        showLiveSportsScreen = false
        showMatchCentreScreen = false
        showAiChatScreen = false
        showPrivateZoneScreen = false
        showPlayerSettings = false
        showAppearanceSettings = false
        showPrivacyPolicy = false
        showTermsAndConditions = false
        showSecurityPolicy = false
        showNotifications = false
        currentTab = MainTab.HOME
        homeTourSession = CinetraTourEngine.startTour(CinetraTourEngine.HOME_TOUR_STEPS, replay = replay)
    }

    LaunchedEffect(
        isOpeningSplashVisible,
        appUiPrefsLoaded,
        appUiPrefs.appTourSeenV187,
        isAppLocked,
        showFirstLaunchDialog,
        fanProfileState.firstRevealPendingPin,
        availableUpdate,
        isSubScreenOpen,
        currentTab,
    ) {
        if (autoHomeTourTriggered || homeTourSession.isActive) return@LaunchedEffect
        val blocked = isOpeningSplashVisible ||
            isAppLocked ||
            showFirstLaunchDialog ||
            fanProfileState.firstRevealPendingPin != null ||
            availableUpdate != null ||
            activeAdGate != null ||
            activeUniversalPlayer != null ||
            activePlayer != null ||
            isSubScreenOpen ||
            currentTab != MainTab.HOME
        if (CinetraTourEngine.shouldAutoShowTour(
                prefsLoaded = appUiPrefsLoaded,
                seenFlag = appUiPrefs.appTourSeenV187,
                isBlockedByOtherOverlay = blocked,
            )
        ) {
            autoHomeTourTriggered = true
            kotlinx.coroutines.delay(250L)
            homeTourSession = CinetraTourEngine.startTour(CinetraTourEngine.HOME_TOUR_STEPS, replay = false)
        }
    }

    val canShowOfflineBanner = shouldShowCatalogOfflineBanner(
        isInPipMode = isInPipMode,
        isOpeningSplashVisible = isOpeningSplashVisible,
        isAppLocked = isAppLocked,
        hasActiveAdGate = activeAdGate != null,
        hasActivePlayer = activePlayer != null,
        hasActiveUniversalPlayer = activeUniversalPlayer != null,
        showAppearanceSettings = showAppearanceSettings,
        showPlayerSettings = showPlayerSettings,
        showLocalLibrary = showLocalLibrary,
        showDownloadsScreen = showDownloadsScreen,
        showNew24HoursScreen = showNew24HoursScreen,
        showAiChatScreen = showAiChatScreen,
        showMatchCentreScreen = showMatchCentreScreen,
        showLiveSportsScreen = showLiveSportsScreen,
        showPrivacyPolicy = showPrivacyPolicy,
        showTermsAndConditions = showTermsAndConditions,
        showSecurityPolicy = showSecurityPolicy,
        hasSelectedMovie = selectedMovie != null,
        hasSelectedTv = selectedTv != null,
        showPrivateZoneScreen = showPrivateZoneScreen,
        showSearchScreen = showSearchScreen,
        hasActiveBrowseDestination = activeBrowseDestination != null,
        currentTab = currentTab,
    )

    CompositionLocalProvider(
        LocalCompactChipsEnabled provides appUiPrefs.compactChipsEnabled,
        LocalTourAnchors provides homeTourRegistry,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    CinetraGlassBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            if (canShowOfflineBanner) {
                OfflineBanner(
                    isConnected = isConnected,
                    acknowledged = offlineNoticeDismissed,
                    onAcknowledge = { offlineNoticeDismissed = true },
                )
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                val miniSession = miniPlayerSession?.takeIf { playerSettings.miniPlayerEnabled }
                if (!isSubScreenOpen || miniSession != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (miniSession != null) {
                            val (miniItem, miniPosMs) = miniSession
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 520.dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (palette.isDark) Color(0xF016161B) else Color.White.copy(alpha = 0.96f))
                                    .border(1.dp, palette.glassBorderAccent, RoundedCornerShape(16.dp))
                                    .clickable {
                                        miniPlayerSession = null
                                        activeUniversalPlayer = miniItem.copy(initialPositionMs = miniPosMs)
                                    }
                                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                    .testTag("mini_player_bar"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = miniItem.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Tap to resume player",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accentBright,
                                        maxLines = 1,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        miniPlayerSession = null
                                        activeUniversalPlayer = miniItem.copy(initialPositionMs = miniPosMs)
                                    },
                                    modifier = Modifier.size(48.dp).testTag("mini_player_resume"),
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Resume playback", tint = palette.accentBright)
                                }
                                IconButton(
                                    onClick = { miniPlayerSession = null },
                                    modifier = Modifier.size(48.dp).testTag("mini_player_close"),
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close mini player", tint = palette.textSecondary)
                                }
                            }
                        }
                        if (!isSubScreenOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val navShape = RoundedCornerShape(28.dp)
                        Box(
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 16.dp,
                                    shape = navShape,
                                    ambientColor = palette.accent.copy(alpha = 0.45f),
                                    spotColor = palette.accent.copy(alpha = 0.45f),
                                )
                                .clip(navShape)
                                .background(
                                    Brush.verticalGradient(
                                        colors = if (palette.isDark) {
                                            listOf(
                                                Color(0xE8141418),
                                                Color(0xF20A0A0D),
                                            )
                                        } else {
                                            listOf(
                                                Color.White.copy(alpha = 0.96f),
                                                Color.White.copy(alpha = 0.88f),
                                            )
                                        }
                                    )
                                )
                                .border(
                                    width = 1.2.dp,
                                    color = palette.glassBorderAccent,
                                    shape = navShape,
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val activeColor = palette.accentBright
                                    val inactiveColor = palette.textSecondary
                                    val tint = if (selected) activeColor else inactiveColor
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable {
                                                showAppearanceSettings = false
                                                showPlayerSettings = false
                                                showLocalLibrary = false
                                                showDownloadsScreen = false
                                                showSearchScreen = false
                                                searchAutoFocusPending = false
                                                showNew24HoursScreen = false
                                                showLiveSportsScreen = false
                                                showMatchCentreScreen = false
                                                showAiChatScreen = false
                                                showPrivateZoneScreen = false
                                                activeBrowseDestination = null
                                                showPrivacyPolicy = false
                                                showTermsAndConditions = false
                                                showSecurityPolicy = false
                                                currentTab = tab
                                            }
                                            .padding(vertical = 6.dp, horizontal = 1.dp)
                                            .then(
                                                when (tab) {
                                                    MainTab.SETTINGS -> Modifier.tourAnchor(TourAnchorKey.HOME_BOTTOM_SETTINGS)
                                                    MainTab.DOWNLOADS -> Modifier.tourAnchor(TourAnchorKey.HOME_BOTTOM_DOWNLOADS_BAR)
                                                    else -> Modifier
                                                }
                                            )
                                            .testTag(tab.tag),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        if (tab == MainTab.DOWNLOADS && downloadsBadgeCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = CinetraColorMath.solidAccentContainer(palette)) {
                                                        Text(
                                                            text = downloadsBadgeCount.coerceAtMost(99).toString(),
                                                            color = CinetraColorMath.solidAccentContent(palette),
                                                            fontSize = 8.sp,
                                                        )
                                                    }
                                                },
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                    tint = tint,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                tint = tint,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Text(
                                            text = tab.label,
                                            fontSize = 9.sp,
                                            letterSpacing = (-0.2).sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = tint,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(if (selected) 16.dp else 0.dp)
                                                .height(2.5.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) activeColor else Color.Transparent),
                                        )
                                    }
                                }
                            }
                        }
                    }
                        }
                    }
                }
            },
        ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                showAppearanceSettings -> {
                    AppearanceAndThemeScreen(
                        viewModel = viewModel,
                        onBack = { showAppearanceSettings = false },
                    )
                }

                showPlayerSettings -> {
                    PlayerSettingsScreen(
                        viewModel = viewModel,
                        onBack = { showPlayerSettings = false },
                    )
                }

                showLocalLibrary -> {
                    LocalLibraryScreen(
                        viewModel = viewModel,
                        onPlayLocalVideo = launchLocalVideoPlayer,
                        onOpenPlayerSettings = { showPlayerSettings = true },
                        onBack = { showLocalLibrary = false },
                        onOpenZipPlayback = { zipItem -> activeUniversalPlayer = zipItem },
                    )
                }

                showDownloadsScreen -> {
                    MyDownloadsScreen(
                        viewModel = viewModel,
                        onPlayOffline = launchOfflineDownloadPlayer,
                        onBack = { showDownloadsScreen = false },
                        onOpenZipPlayback = { zipItem -> activeUniversalPlayer = zipItem },
                    )
                }

                showNew24HoursScreen -> {
                    New24HoursScreen(
                        viewModel = viewModel,
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                        onBack = { showNew24HoursScreen = false },
                    )
                }

                showAiChatScreen -> {
                    AiChatScreen(
                        viewModel = viewModel,
                        initialMode = aiChatInitialMode,
                        onOpenMovie = { movie ->
                            showAiChatScreen = false
                            openMovie(movie)
                        },
                        onOpenTv = { tv ->
                            showAiChatScreen = false
                            openTv(tv)
                        },
                        onPlayChannel = { item -> activeUniversalPlayer = item },
                        onBack = { showAiChatScreen = false },
                    )
                }

                showMatchCentreScreen -> {
                    MatchCentreScreen(
                        onPlayChannel = { item -> activeUniversalPlayer = item },
                        onOpenChannelFinder = {
                            showMatchCentreScreen = false
                            aiChatInitialMode = AiChatMode.CHANNEL_FINDER
                            showAiChatScreen = true
                        },
                        onBack = { showMatchCentreScreen = false },
                    )
                }

                showLiveSportsScreen -> {
                    LiveSportsScreen(
                        onPlayChannel = { item -> activeUniversalPlayer = item },
                        onBack = { showLiveSportsScreen = false },
                        onOpenMatchCentre = { showMatchCentreScreen = true },
                        onOpenChannelFinder = {
                            aiChatInitialMode = AiChatMode.CHANNEL_FINDER
                            showAiChatScreen = true
                        },
                    )
                }

                showPrivacyPolicy -> {
                    LegalDocumentScreen(
                        docType = LegalDocType.PRIVACY_POLICY,
                        onBack = { showPrivacyPolicy = false },
                    )
                }

                showTermsAndConditions -> {
                    LegalDocumentScreen(
                        docType = LegalDocType.TERMS_AND_CONDITIONS,
                        onBack = { showTermsAndConditions = false },
                    )
                }

                showSecurityPolicy -> {
                    LegalDocumentScreen(
                        docType = LegalDocType.SECURITY,
                        onBack = { showSecurityPolicy = false },
                    )
                }

                selectedMovie != null -> {
                    MovieDetailScreen(
                        movie = selectedMovie!!,
                        viewModel = viewModel,
                        onOpenPlayer = openEmbedPlayerWithHistory,
                        onPlayOffline = launchOfflineDownloadPlayer,
                        onBack = { selectedMovie = null },
                        onOpenUniversalPlayer = { item -> activeUniversalPlayer = item },
                        onOpenMovie = openMovie,
                    )
                }

                selectedTv != null -> {
                    TvSeriesDetailScreen(
                        series = selectedTv!!,
                        viewModel = viewModel,
                        onOpenPlayer = openEmbedPlayerWithHistory,
                        onPlayOffline = launchOfflineDownloadPlayer,
                        onBack = { selectedTv = null },
                        onOpenUniversalPlayer = { item -> activeUniversalPlayer = item },
                        onOpenTv = openTv,
                    )
                }

                showPrivateZoneScreen -> {
                    PrivateZoneScreen(
                        viewModel = viewModel,
                        onOpenMovie = openMovie,
                        onBack = { showPrivateZoneScreen = false },
                    )
                }

                showSearchScreen -> {
                    StandaloneSearchScreen(
                        viewModel = viewModel,
                        filterType = searchFilterType,
                        onFilterTypeChange = { searchFilterType = it },
                        genreFilter = searchGenreFilter,
                        onGenreFilterChange = { searchGenreFilter = it },
                        gridState = searchGridState,
                        autoFocus = searchAutoFocusPending,
                        onAutoFocusConsumed = { searchAutoFocusPending = false },
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                        onOpenAiChat = {
                            aiChatInitialMode = AiChatMode.ASSISTANT
                            showAiChatScreen = true
                        },
                        onBack = {
                            showSearchScreen = false
                            currentTab = MainTab.HOME
                        },
                    )
                }

                activeBrowseDestination != null -> {
                    val dest = activeBrowseDestination!!
                    when (dest) {
                        is BrowseDestination.Movies -> {
                            MoviesScreen(
                                viewModel = viewModel,
                                onOpenMovie = openMovie,
                                onBack = { activeBrowseDestination = null },
                            )
                        }
                        is BrowseDestination.Tv -> {
                            TvShowsScreen(
                                viewModel = viewModel,
                                onOpenTv = openTv,
                                onBack = { activeBrowseDestination = null },
                            )
                        }
                        else -> {
                            val browseGridState = remember(dest.feedKey) {
                                browseGridStates.getOrPut(dest.feedKey) { LazyGridState() }
                            }
                            var filterForDest by remember(dest.feedKey) {
                                mutableStateOf(browseFilters[dest.feedKey] ?: "All")
                            }
                            CatalogBrowseScreen(
                                destination = dest,
                                viewModel = viewModel,
                                mediaTypeFilter = filterForDest,
                                onMediaTypeFilterChange = { nextFilter ->
                                    filterForDest = nextFilter
                                    browseFilters[dest.feedKey] = nextFilter
                                },
                                gridState = browseGridState,
                                onOpenMovie = openMovie,
                                onOpenTv = openTv,
                                onBack = {
                                    browseGridStates.remove(dest.feedKey)
                                    browseFilters.remove(dest.feedKey)
                                    activeBrowseDestination = null
                                },
                            )
                        }
                    }
                }

                else -> when (currentTab) {
                    MainTab.HOME -> HomeScreen(
                        viewModel = viewModel,
                        listState = homeListState,
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                        onOpenNotifications = { showNotifications = true },
                        onOpenDownloads = { showDownloadsScreen = true },
                        onOpenLocalLibrary = { showLocalLibrary = true },
                        onOpenSection = { sectionDest ->
                            currentTab = MainTab.HOME
                            activeBrowseDestination = sectionDest
                        },
                        onOpenPlatform = { platform: OttPlatform ->
                            currentTab = MainTab.HOME
                            activeBrowseDestination = BrowseDestination.Platform(
                                platformKey = platform.key,
                            )
                        },
                        onOpenGenre = { genreId: Int, genreName: String ->
                            currentTab = MainTab.HOME
                            activeBrowseDestination = BrowseDestination.Genre(
                                genreId = genreId,
                                genreName = genreName,
                            )
                        },
                        onOpenSearchTab = {
                            showSearchScreen = false
                            searchAutoFocusPending = true
                            currentTab = MainTab.SEARCH
                        },
                        onHeroWatchClick = openMovie,
                        onOpenNew24Hours = { showNew24HoursScreen = true },
                        onOpenHomeLayoutCustomize = { showHomeLayoutSheet = true },
                        onOpenPrivateZone = { showPrivateZoneScreen = true },
                        onOpenMoviesBrowse = {
                            currentTab = MainTab.HOME
                            activeBrowseDestination = BrowseDestination.Movies
                        },
                        onOpenTvBrowse = {
                            currentTab = MainTab.HOME
                            activeBrowseDestination = BrowseDestination.Tv
                        },
                        onOpenAnimeBrowse = {
                            currentTab = MainTab.HOME
                            activeBrowseDestination = BrowseDestination.Anime
                        },
                        onOpenLiveSports = { showLiveSportsScreen = true },
                        onOpenAiChat = {
                            aiChatInitialMode = AiChatMode.ASSISTANT
                            showAiChatScreen = true
                        },
                        onOpenMatchCentre = { showMatchCentreScreen = true },
                        onContinueWatchingClick = { item: ContinueWatchingItem ->
                            if (item.kind == ContinueWatchingKind.BUILT_IN_PLAYER && !item.downloadId.isNullOrBlank()) {
                                val entity = allDownloads.firstOrNull { it.id == item.downloadId }
                                if (entity != null) {
                                    val playlist = if (entity.mediaType == "episode" && !entity.seriesId.isNullOrBlank()) {
                                        allDownloads.filter {
                                            it.isCompletedPlayable && it.mediaType == "episode" && it.seriesId == entity.seriesId
                                        }.sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
                                    } else {
                                        listOf(entity)
                                    }
                                    launchOfflineDownloadPlayer(entity, playlist.ifEmpty { listOf(entity) })
                                } else {
                                    viewModel.showMessage("Offline file is no longer available.")
                                }
                            } else {
                                val embedUrl = item.embedUrl
                                if (!embedUrl.isNullOrBlank()) {
                                    openEmbedPlayerWithHistory(
                                        ActivePlayerRequest(
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            embedUrl = embedUrl,
                                            mediaType = item.mediaType,
                                            contentId = item.contentId,
                                            seriesId = item.seriesId,
                                            seasonNumber = item.seasonNumber,
                                            episodeNumber = item.episodeNumber,
                                            posterUrl = item.posterUrl,
                                            tmdbId = item.tmdbId,
                                            anilistId = item.anilistId,
                                        )
                                    )
                                } else if (item.mediaType == "episode") {
                                    val tv = (tvState as? UiState.Success)?.data?.firstOrNull {
                                        it.id == item.seriesId || (item.tmdbId != null && it.tmdbId == item.tmdbId)
                                    }
                                    if (tv != null) openTv(tv) else viewModel.showMessage("Open series details to watch again.")
                                } else {
                                    val mv = (moviesState as? UiState.Success)?.data?.firstOrNull {
                                        it.id == item.contentId || (item.tmdbId != null && it.tmdbId == item.tmdbId)
                                    }
                                    if (mv != null) openMovie(mv) else viewModel.showMessage("Open movie details to watch again.")
                                }
                            }
                        },
                    )

                    MainTab.SEARCH -> StandaloneSearchScreen(
                        viewModel = viewModel,
                        filterType = searchFilterType,
                        onFilterTypeChange = { searchFilterType = it },
                        genreFilter = searchGenreFilter,
                        onGenreFilterChange = { searchGenreFilter = it },
                        gridState = searchGridState,
                        autoFocus = searchAutoFocusPending,
                        onAutoFocusConsumed = { searchAutoFocusPending = false },
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                        onOpenAiChat = {
                            aiChatInitialMode = AiChatMode.ASSISTANT
                            showAiChatScreen = true
                        },
                        onBack = { currentTab = MainTab.HOME },
                    )

                    MainTab.DOWNLOADS -> MyDownloadsScreen(
                        viewModel = viewModel,
                        onPlayOffline = launchOfflineDownloadPlayer,
                        onBack = { currentTab = MainTab.HOME },
                        onOpenZipPlayback = { zipItem -> activeUniversalPlayer = zipItem },
                    )

                    MainTab.SETTINGS -> SettingsScreen(
                        viewModel = viewModel,
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                        onOpenDownloads = { showDownloadsScreen = true },
                        onOpenLocalLibrary = { showLocalLibrary = true },
                        onOpenPlayerSettings = { showPlayerSettings = true },
                        onOpenAppearanceSettings = { showAppearanceSettings = true },
                        onOpenPrivacyPolicy = { showPrivacyPolicy = true },
                        onOpenTerms = { showTermsAndConditions = true },
                        onOpenSecurity = { showSecurityPolicy = true },
                        onCheckForUpdates = { checkForAppUpdate(true) },
                        isCheckingForUpdates = isCheckingForUpdates,
                        onOpenHomeLayoutCustomize = { showHomeLayoutSheet = true },
                        onOpenDetailsLayoutCustomize = { showDetailsLayoutSheet = true },
                        onOpenAppTour = { startHomeTour(true) },
                        onReplayPlayerTour = {
                            pendingReplayPlayerTour = true
                            viewModel.showMessage("Player Tour will start next time you open a video")
                        },
                        onOpenPrivateZone = { showPrivateZoneScreen = true },
                    )
                }
            }
        }
    }
    }
    }
    if (homeTourSession.isActive) {
        CinetraCoachMarkOverlay(
            session = homeTourSession,
            registry = homeTourRegistry,
            onNext = { handleHomeTourResult(CinetraTourEngine.nextStep(homeTourSession)) },
            onSkip = { handleHomeTourResult(CinetraTourEngine.skipTour(homeTourSession)) },
            testTagPrefix = "home_tour",
        )
    }
    }
    }

    if (showHomeLayoutSheet) {
        HomeLayoutCustomizeSheet(
            layoutPrefs = homeLayout,
            onMoveSection = viewModel::moveHomeSection,
            onToggleSection = viewModel::setHomeSectionVisibility,
            onSelectPosterSize = viewModel::setPosterSizePreference,
            onResetDefault = viewModel::resetHomeLayoutToDefault,
            onDismiss = { showHomeLayoutSheet = false },
        )
    }

    if (showDetailsLayoutSheet) {
        DetailsLayoutCustomizeSheet(
            layoutPrefs = appUiPrefs.detailsLayout,
            onMoveSection = viewModel::moveDetailsSection,
            onToggleSection = viewModel::setDetailsSectionVisibility,
            onSelectTvDefaultTab = viewModel::setDetailsTvDefaultTab,
            onSelectPosterSize = viewModel::setDetailsPosterSize,
            onResetDefault = viewModel::resetDetailsLayoutToDefault,
            onDismiss = { showDetailsLayoutSheet = false },
        )
    }

    val pendingFirstPin = fanProfileState.firstRevealPendingPin
    if (pendingFirstPin != null && !isAppLocked && !showFirstLaunchDialog) {
        FirstOpenFanCardDialog(
            profileId = fanProfileState.profileId,
            oneTimePin = pendingFirstPin,
            onDismissSaved = viewModel::acknowledgeFirstFanCard,
        )
    }

    resolverRequest?.let { pending ->
        StreamRipResolverDialog(
            title = pending.spec.title,
            pageUrl = pending.pageUrl,
            explanation = pending.explanation,
            onCapturedFileUrl = viewModel::submitCapturedResolverUrl,
            onFallbackExternalBrowser = { url ->
                viewModel.dismissResolver()
                ExternalDownloadLauncher.openDownloadPage(context, url) { err ->
                    viewModel.showMessage(err)
                }
            },
            onDismiss = viewModel::dismissResolver,
        )
    }

    if (showNotifications) {
        val unifiedUpdates by viewModel.unifiedUpdates.collectAsStateWithLifecycle()
        val seenUpdateKeys by viewModel.seenUpdateKeys.collectAsStateWithLifecycle()
        NotificationsSheet(
            updates = unifiedUpdates,
            seenKeys = seenUpdateKeys,
            new24hCount = newIn24Hours.size,
            onOpenNew24Hours = {
                viewModel.markAllUpdatesSeen()
                showNotifications = false
                showNew24HoursScreen = true
            },
            onDismiss = {
                viewModel.markAllUpdatesSeen()
                showNotifications = false
            },
            onMarkAllSeen = { viewModel.markAllUpdatesSeen() },
            onSelectUpdate = { item ->
                viewModel.markAllUpdatesSeen()
                showNotifications = false
                when {
                    item.movie != null -> openMovie(item.movie)
                    item.series != null -> openTv(item.series)
                    item.notification?.targetType == "movie" -> {
                        (moviesState as? UiState.Success)?.data?.find { it.id == item.notification.targetId }?.let(openMovie)
                    }
                    item.notification?.targetType == "tv" -> {
                        (tvState as? UiState.Success)?.data?.find { it.id == item.notification.targetId }?.let(openTv)
                    }
                }
            },
        )
    }

    if (showFirstLaunchDialog) {
        Dialog(
            onDismissRequest = {
                showFirstLaunchDialog = false
                viewModel.setNotificationPromptShown(true)
            },
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (palette.isDark) {
                                listOf(
                                    Color(0xF216161A),
                                    Color(0xF50D0D10),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.96f),
                                    Color.White.copy(alpha = 0.90f),
                                )
                            }
                        )
                    )
                    .border(1.dp, palette.glassBorderAccent, RoundedCornerShape(24.dp))
                    .padding(24.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.15f))
                            .border(1.5.dp, palette.accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(32.dp),
                        )
                    }

                    Text(
                        text = "Stay Updated!",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center,
                    )

                    Text(
                        text = "Get notified about new movies & series, and see your download progress in the notification bar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            showFirstLaunchDialog = false
                            viewModel.setNotificationPromptShown(true)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinetraColorMath.solidAccentContainer(palette),
                            contentColor = CinetraColorMath.solidAccentContent(palette),
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_allow_notifications_btn"),
                    ) {
                        Text("Allow Notifications", fontWeight = FontWeight.SemiBold)
                    }

                    TextButton(
                        onClick = {
                            showFirstLaunchDialog = false
                            viewModel.setNotificationPromptShown(true)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_not_now_notifications_btn"),
                    ) {
                        Text("Not Now", color = palette.textSecondary)
                    }
                }
            }
        }
    }

    val pendingUpdate = availableUpdate
    if (pendingUpdate != null && !showFirstLaunchDialog) {
        AppUpdateDialog(
            release = pendingUpdate,
            installedVersion = BuildConfig.VERSION_NAME,
            downloadState = updateDownloadState,
            needsInstallPermission = needsInstallPermission,
            onStartDownload = {
                updateDownloadJob?.cancel()
                updateDownloadState = UpdateDownloadState.Downloading(0, 0L, pendingUpdate.apkSize)
                updateDownloadJob = scope.launch {
                    val result = AppInstaller.downloadApk(
                        context = context,
                        downloadUrl = pendingUpdate.apkDownloadUrl,
                        expectedSize = pendingUpdate.apkSize,
                        onProgress = { pct, dlBytes, totalBytes ->
                            updateDownloadState = UpdateDownloadState.Downloading(pct, dlBytes, totalBytes)
                        },
                    )
                    result.onSuccess { file ->
                        val canInstall = AppInstaller.canInstallPackages(context)
                        needsInstallPermission = !canInstall
                        updateDownloadState = UpdateDownloadState.ReadyToInstall(file)
                        if (canInstall) {
                            runCatching { AppInstaller.launchInstaller(context, file) }
                                .onFailure { err ->
                                    updateDownloadState = UpdateDownloadState.Error(
                                        err.message ?: "Unable to launch Android installer."
                                    )
                                }
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) {
                            updateDownloadState = UpdateDownloadState.Idle
                        } else {
                            updateDownloadState = UpdateDownloadState.Error(
                                err.message ?: "Download failed. Please try again."
                            )
                        }
                    }
                }
            },
            onCancelDownload = {
                updateDownloadJob?.cancel()
                updateDownloadJob = null
                updateDownloadState = UpdateDownloadState.Idle
            },
            onInstallReadyApk = {
                val ready = updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return@AppUpdateDialog
                val canInstall = AppInstaller.canInstallPackages(context)
                needsInstallPermission = !canInstall
                if (canInstall) {
                    runCatching { AppInstaller.launchInstaller(context, ready.file) }
                        .onFailure { err ->
                            updateDownloadState = UpdateDownloadState.Error(
                                err.message ?: "Unable to launch Android installer."
                            )
                        }
                } else {
                    AppInstaller.openUnknownAppSourcesSettings(context)
                }
            },
            onOpenUnknownSourcesSettings = {
                AppInstaller.openUnknownAppSourcesSettings(context)
            },
            onLater = {
                updateDownloadJob?.cancel()
                updateDownloadJob = null
                AppUpdatePreferences.dismissVersionToday(context, pendingUpdate.versionName)
                updateDownloadState = UpdateDownloadState.Idle
                availableUpdate = null
            },
        )
    }

    val checkErrMsg = updateCheckErrorMessage
    if (checkErrMsg != null && !showFirstLaunchDialog && pendingUpdate == null) {
        AppUpdateCheckErrorDialog(
            message = checkErrMsg,
            onRetry = {
                updateCheckErrorMessage = null
                checkForAppUpdate(true)
            },
            onOpenDownloadPage = {
                updateCheckErrorMessage = null
                AppInstaller.openReleasesPage(context)
            },
            onDismiss = { updateCheckErrorMessage = null },
        )
    }
}
