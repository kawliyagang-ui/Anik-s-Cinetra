package com.example

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.tmdb.TmdbRepository
import com.cinetra.shared.ui.OfflineBanner
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UiState
import com.cinetra.shared.util.observeNetworkConnected
import com.example.data.CinetraMainRepository
import com.example.data.LocalLibraryStore
import com.example.data.downloads.CinetraDatabase
import com.example.data.downloads.CinetraDownloadManager
import com.example.data.downloads.DownloadedMediaEntity
import com.example.data.downloads.DownloadsRepository
import com.example.data.localmedia.LocalMediaRepository
import com.example.data.localmedia.LocalVideoEntity
import com.example.player.PlayerSettingsStore
import com.example.player.UniversalPlaybackItem
import com.example.ui.player.CinetraUniversalPlayerScreen
import com.example.ui.player.ExternalDownloadLauncher
import com.example.ui.player.PlayerSettingsScreen
import com.example.ui.player.StreamRipResolverDialog
import com.example.ui.player.VidRiftPlayerScreen
import com.example.ui.screens.ActivePlayerRequest
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LocalLibraryScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.MoviesScreen
import com.example.ui.screens.MyDownloadsScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.TvSeriesDetailScreen
import com.example.ui.screens.TvShowsScreen
import com.example.viewmodel.MainViewModel
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    MOVIES("Movies", Icons.Filled.Movie, Icons.Outlined.Movie, "nav_movies"),
    TV("TV Shows", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_tv"),
    SEARCH("Search", Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile"),
}

class MainActivity : ComponentActivity() {

    private var isInPipModeState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CinetraTheme {
                CinetraMainRoot(isInPipMode = isInPipModeState)
            }
        }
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
fun CinetraMainRoot(isInPipMode: Boolean = false) {
    val context = LocalContext.current
    val isConnected by context.observeNetworkConnected().collectAsStateWithLifecycle(initialValue = true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian),
    ) {
        if (!isInPipMode) {
            OfflineBanner(isConnected = isConnected)
        }
        CinetraMainShell(isInPipMode = isInPipMode)
    }
}

@Composable
private fun CinetraMainShell(isInPipMode: Boolean) {
    val viewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val roomDb = CinetraDatabase.getInstance(app.applicationContext)
                val downloadsRepo = DownloadsRepository(roomDb.downloadsDao())
                val downloadMgr = CinetraDownloadManager(app.applicationContext, downloadsRepo)
                val localMediaRepo = LocalMediaRepository(app.applicationContext, roomDb.localMediaDao())
                val playerSettingsStore = PlayerSettingsStore(app.applicationContext)
                MainViewModel(
                    repository = CinetraMainRepository(db),
                    localLibrary = LocalLibraryStore(app.applicationContext),
                    downloadsRepository = downloadsRepo,
                    downloadManager = downloadMgr,
                    localMediaRepository = localMediaRepo,
                    playerSettingsStore = playerSettingsStore,
                    tmdbRepository = TmdbRepository(BuildConfig.TMDB_API_KEY),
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

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var selectedMovie by remember { mutableStateOf<Movie?>(null) }
    var selectedTv by remember { mutableStateOf<TvSeries?>(null) }
    var showDownloadsScreen by remember { mutableStateOf(false) }
    var showLocalLibrary by remember { mutableStateOf(false) }
    var showPlayerSettings by remember { mutableStateOf(false) }
    var activePlayer by remember { mutableStateOf<ActivePlayerRequest?>(null) }
    var activeUniversalPlayer by remember { mutableStateOf<UniversalPlaybackItem?>(null) }
    var showNotifications by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearActionMessage()
        }
    }

    val openMovie = { movie: Movie ->
        selectedTv = null
        selectedMovie = movie
    }
    val openTv = { series: TvSeries ->
        selectedMovie = null
        selectedTv = series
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

    // Unified Universal Video Player (Media3 ExoPlayer + LibVLC)
    val universalReq = activeUniversalPlayer
    if (universalReq != null) {
        CinetraUniversalPlayerScreen(
            item = universalReq,
            settings = playerSettings,
            isInPipMode = isInPipMode,
            onSaveProgress = viewModel::saveUniversalPlaybackPosition,
            onSelectNextItem = { nextItem ->
                activeUniversalPlayer = nextItem.copy(playlist = universalReq.playlist)
            },
            onUpdateLongPressSpeed = viewModel::updateLongPressSpeed,
            onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
            onExit = { activeUniversalPlayer = null },
        )
        return
    }

    // Dedicated Full-Screen VidRift Online Streaming Screen
    val playerReq = activePlayer
    if (playerReq != null) {
        VidRiftPlayerScreen(
            title = playerReq.title,
            subtitle = playerReq.subtitle,
            embedUrl = playerReq.embedUrl,
            episodes = playerReq.episodes,
            currentEpisodeId = playerReq.currentEpisodeId,
            onSelectEpisode = { nextEp: Episode ->
                val epAnilist = nextEp.anilistId ?: playerReq.seriesAnilistId
                val nextUrl = ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(
                    tmdbId = playerReq.seriesTmdbId,
                    seasonNumber = nextEp.seasonNumber,
                    episodeNumber = nextEp.episodeNumber,
                    anilistId = epAnilist,
                )
                if (nextUrl != null) {
                    activePlayer = playerReq.copy(
                        subtitle = "S${nextEp.seasonNumber} • E${nextEp.episodeNumber}: ${nextEp.title}",
                        embedUrl = nextUrl,
                        currentEpisodeId = nextEp.id,
                    )
                }
            },
            onExit = { activePlayer = null },
        )
        return
    }

    val isSubScreenOpen = selectedMovie != null ||
        selectedTv != null ||
        showDownloadsScreen ||
        showLocalLibrary ||
        showPlayerSettings

    Scaffold(
        containerColor = CinetraColors.Obsidian,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!isSubScreenOpen) {
                NavigationBar(
                    containerColor = CinetraColors.Charcoal.copy(alpha = 0.96f),
                    windowInsets = WindowInsets.navigationBars,
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CinetraColors.CrimsonBright,
                                selectedTextColor = CinetraColors.Chalk,
                                indicatorColor = CinetraColors.Crimson.copy(alpha = 0.22f),
                                unselectedIconColor = CinetraColors.Ash,
                                unselectedTextColor = CinetraColors.Ash,
                            ),
                            modifier = Modifier.testTag(tab.tag),
                        )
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
                    )
                }

                showDownloadsScreen -> {
                    MyDownloadsScreen(
                        viewModel = viewModel,
                        onPlayOffline = launchOfflineDownloadPlayer,
                        onBack = { showDownloadsScreen = false },
                    )
                }

                selectedMovie != null -> {
                    MovieDetailScreen(
                        movie = selectedMovie!!,
                        viewModel = viewModel,
                        onOpenPlayer = { activePlayer = it },
                        onPlayOffline = launchOfflineDownloadPlayer,
                        onBack = { selectedMovie = null },
                    )
                }

                selectedTv != null -> {
                    TvSeriesDetailScreen(
                        series = selectedTv!!,
                        viewModel = viewModel,
                        onOpenPlayer = { activePlayer = it },
                        onPlayOffline = launchOfflineDownloadPlayer,
                        onBack = { selectedTv = null },
                    )
                }

                else -> when (currentTab) {
                    MainTab.HOME -> HomeScreen(
                        viewModel = viewModel,
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                        onOpenNotifications = { showNotifications = true },
                        onOpenDownloads = { showDownloadsScreen = true },
                        onOpenLocalLibrary = { showLocalLibrary = true },
                        onOpenMoviesTab = { currentTab = MainTab.MOVIES },
                        onOpenTvTab = { currentTab = MainTab.TV },
                    )

                    MainTab.MOVIES -> MoviesScreen(
                        viewModel = viewModel,
                        onOpenMovie = openMovie,
                    )

                    MainTab.TV -> TvShowsScreen(
                        viewModel = viewModel,
                        onOpenTv = openTv,
                    )

                    MainTab.SEARCH -> SearchScreen(
                        viewModel = viewModel,
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                    )

                    MainTab.PROFILE -> ProfileScreen(
                        viewModel = viewModel,
                        onOpenMovie = openMovie,
                        onOpenTv = openTv,
                        onOpenDownloads = { showDownloadsScreen = true },
                        onOpenLocalLibrary = { showLocalLibrary = true },
                        onOpenPlayerSettings = { showPlayerSettings = true },
                    )
                }
            }
        }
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
        val list = (notificationsState as? UiState.Success)?.data.orEmpty()
        NotificationsSheet(
            notifications = list,
            onDismiss = { showNotifications = false },
            onSelectNotification = { notif ->
                showNotifications = false
                if (notif.targetType == "movie") {
                    (moviesState as? UiState.Success)?.data?.find { it.id == notif.targetId }?.let(openMovie)
                } else if (notif.targetType == "tv") {
                    (tvState as? UiState.Success)?.data?.find { it.id == notif.targetId }?.let(openTv)
                }
            },
        )
    }
}
