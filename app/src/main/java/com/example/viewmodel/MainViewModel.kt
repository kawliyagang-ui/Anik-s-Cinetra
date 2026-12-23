package com.example.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.AppSettings
import com.cinetra.shared.model.Banner
import com.cinetra.shared.model.Category
import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Genre
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.OttPlatform
import com.cinetra.shared.model.ProviderSettings
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.model.Season
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.UserMediaEntry
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.tmdb.TmdbGenreDto
import com.cinetra.shared.tmdb.TmdbImageUrl
import com.cinetra.shared.tmdb.TmdbMediaDto
import com.cinetra.shared.tmdb.TmdbMovieDetailDto
import com.cinetra.shared.tmdb.TmdbPagedResult
import com.cinetra.shared.tmdb.TmdbRepository
import com.cinetra.shared.tmdb.TmdbSeasonDetailDto
import com.cinetra.shared.tmdb.TmdbTvDetailDto
import com.cinetra.shared.theme.CinetraThemeMode
import com.cinetra.shared.util.HomeCacheFreshnessPolicy
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UiState
import com.example.theme.AppThemeState
import com.example.theme.ThemePreferencesStore
import com.example.catalog.AnimeCatalogPolicy
import com.example.data.AppUiPreferencesState
import com.example.data.AppUiPreferencesStore
import com.example.data.CachedHomeCatalogSnapshot
import com.example.data.CinetraMainRepository
import com.example.data.CinetraProfileCodec
import com.example.data.ConnectionsPerFileOption
import com.example.data.ContinueWatchingItem
import com.example.data.ContinueWatchingKind
import com.example.data.ContinueWatchingPolicy
import com.example.data.EmbedWatchHistoryEntry
import com.example.data.DownloadLocationMode
import com.example.data.HomeCatalogCacheStore
import com.example.data.HomeLayoutPreferences
import com.example.data.HomeLayoutPreferencesStore
import com.example.data.Last24HoursPolicy
import com.example.data.LocalFanProfileState
import com.example.data.LocalLibraryStore
import com.example.data.New24HourEntry
import com.example.data.NonSecuritySyncSettings
import com.example.data.NotificationPreferences
import com.example.data.ProfileAndSyncRepository
import com.example.data.ReviewsRepository
import com.example.data.TvDefaultTab
import com.example.data.ZipArchiveBrowser
import com.example.data.ZipVideoEntry
import com.example.data.downloads.CinetraDownloadManager
import com.example.data.downloads.DownloadRequestSpec
import com.example.data.downloads.DownloadStartOutcome
import com.example.data.downloads.DownloadValidator
import com.example.data.downloads.DownloadedMediaEntity
import com.example.data.downloads.DownloadsRepository
import com.example.data.downloads.SeriesWatchHistoryEntity
import com.example.data.localmedia.LocalMediaRepository
import com.example.data.localmedia.LocalSafFolderEntity
import com.example.data.localmedia.LocalVideoEntity
import com.example.notifications.FollowedSeriesStore
import com.example.player.DecoderPreference
import com.example.player.DefaultQualityOption
import com.example.player.MediaFormatCatalog
import com.example.player.PlayerSettingsState
import com.example.player.PlayerSettingsStore
import com.example.player.ScreenOrientationPref
import com.example.player.SubtitleStyleSettings
import com.example.profile.FanCardColorTheme
import com.example.player.UniversalPlaybackItem
import com.example.player.VideoScaleMode
import com.example.search.PopularSearchChip
import com.example.search.SearchDebouncer
import com.example.search.SearchHistoryItem
import com.example.search.SearchMediaFilter
import com.example.search.SearchSortOption
import com.example.search.SearchSuggestionCache
import com.example.search.SmartSearchRanker
import com.example.security.ContentSafetyFilter
import com.example.security.PinSecurityHelper
import com.example.security.SecurityPinScope
import com.example.security.SecurityPreferencesState
import com.example.security.SecurityPreferencesStore
import com.example.notifications.NotificationDeepLinkTarget
import com.example.notifications.ReleaseNotificationHelper
import com.cinetra.shared.model.FollowedSeriesRecord
import com.cinetra.shared.model.PosterSizePreference
import com.cinetra.shared.model.TitleReview
import com.example.ui.splash.HomeBootstrapDecision
import com.example.ui.splash.StartupDeferralPolicy
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class HomeSectionKind {
    LATEST_MOVIES,
    LATEST_TV,
    POPULAR_MOVIES,
    POPULAR_TV,
    TOP_10_MOVIES,
    TOP_10_TV,
    LANGUAGE,
    UPCOMING,
}

sealed interface BrowseDestination {
    val feedKey: String

    data class Section(
        val kind: HomeSectionKind,
        val title: String,
        val subtitle: String? = null,
        val languageCode: String? = null,
        val languageName: String? = null,
    ) : BrowseDestination {
        override val feedKey: String
            get() = "section:${kind.name}:${languageCode.orEmpty()}"
    }

    data class Platform(
        val platformKey: String,
    ) : BrowseDestination {
        override val feedKey: String get() = "platform:$platformKey"
    }

    data class Genre(
        val genreId: Int,
        val genreName: String,
    ) : BrowseDestination {
        override val feedKey: String get() = "genre:$genreId"
    }

    data object Movies : BrowseDestination {
        override val feedKey: String get() = "browse:movies"
    }

    data object Tv : BrowseDestination {
        override val feedKey: String get() = "browse:tv"
    }

    data object Anime : BrowseDestination {
        override val feedKey: String get() = "browse:anime"
    }
}

data class PagedBrowseFeedState(
    val feedKey: String,
    val extraMovies: List<TmdbMediaDto> = emptyList(),
    val extraTv: List<TmdbMediaDto> = emptyList(),
    val moviePage: Int = 0,
    val movieTotalPages: Int = 1,
    val tvPage: Int = 0,
    val tvTotalPages: Int = 1,
    val isLoading: Boolean = false,
    val error: String? = null,
    val initialized: Boolean = false,
) {
    val hasMoreMovies: Boolean get() = moviePage < movieTotalPages
    val hasMoreTv: Boolean get() = tvPage < tvTotalPages
    val hasMoreAny: Boolean get() = hasMoreMovies || hasMoreTv
}

data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isOffline: Boolean = false,
    val results: List<TmdbMediaDto> = emptyList(),
    val suggestions: List<TmdbMediaDto> = emptyList(),
    val error: String? = null,
    val hasSearchedRemote: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 1,
    val activeChip: PopularSearchChip? = null,
    val spellingSuggestion: String? = null,
    val sortOption: SearchSortOption = SearchSortOption.RELEVANCE,
    val yearFilter: Int? = null,
    val mediaFilter: SearchMediaFilter = SearchMediaFilter.ALL,
    val isUsingCache: Boolean = false,
) {
    val hasMorePages: Boolean get() = page < totalPages
}

object BrowseGenreMapper {
    fun tvGenreIdFor(movieGenreId: Int, genreName: String): Int? = when (movieGenreId) {
        28, 12 -> 10759 // Action / Adventure -> Action & Adventure
        16 -> 16        // Animation
        35 -> 35        // Comedy
        80 -> 80        // Crime
        99 -> 99        // Documentary
        18 -> 18        // Drama
        10751 -> 10751  // Family
        14, 878 -> 10765 // Fantasy / Sci-Fi -> Sci-Fi & Fantasy
        9648 -> 9648    // Mystery
        10752 -> 10768  // War -> War & Politics
        else -> when {
            genreName.equals("Action", true) || genreName.equals("Adventure", true) -> 10759
            genreName.equals("Fantasy", true) || genreName.equals("Science Fiction", true) -> 10765
            genreName.equals("War", true) -> 10768
            else -> null
        }
    }
}

data class TmdbDiscoveryState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val fetchedAtMs: Long = 0L,
    val fetchedDate: String = "",
    val trending: List<TmdbMediaDto> = emptyList(),
    val trendingMovies: List<TmdbMediaDto> = emptyList(),
    val trendingTv: List<TmdbMediaDto> = emptyList(),
    val popularMovies: List<TmdbMediaDto> = emptyList(),
    val latestMovies: List<TmdbMediaDto> = emptyList(),
    val topRatedMovies: List<TmdbMediaDto> = emptyList(),
    val popularTv: List<TmdbMediaDto> = emptyList(),
    val latestTv: List<TmdbMediaDto> = emptyList(),
    val netflixMovies: List<TmdbMediaDto> = emptyList(),
    val primeMovies: List<TmdbMediaDto> = emptyList(),
    val disneyMovies: List<TmdbMediaDto> = emptyList(),
    val ottMoviesByPlatform: Map<String, List<TmdbMediaDto>> = emptyMap(),
    val ottTvByPlatform: Map<String, List<TmdbMediaDto>> = emptyMap(),
    val topRatedTv: List<TmdbMediaDto> = emptyList(),
    val upcomingMovies: List<TmdbMediaDto> = emptyList(),
    val upcomingTv: List<TmdbMediaDto> = emptyList(),
    val genres: List<TmdbGenreDto> = emptyList(),
    val moviesPage: Int = 1,
    val moviesTotalPages: Int = 1,
    val moviesCatalogExtra: List<TmdbMediaDto> = emptyList(),
    val isLoadingMoreMovies: Boolean = false,
    val moviesLoadMoreError: String? = null,
    val tvPage: Int = 1,
    val tvTotalPages: Int = 1,
    val tvCatalogExtra: List<TmdbMediaDto> = emptyList(),
    val isLoadingMoreTv: Boolean = false,
    val tvLoadMoreError: String? = null,
    val todayReleasedMovies: List<TmdbMediaDto> = emptyList(),
    val todayReleasedTv: List<TmdbMediaDto> = emptyList(),
    val error: String? = null,
) {
    val hasMoreMovies: Boolean get() = moviesPage < moviesTotalPages
    val hasMoreTv: Boolean get() = tvPage < tvTotalPages
}

sealed interface PinActionResult {
    data object Success : PinActionResult
    data class Failed(val message: String, val cooldownSeconds: Int = 0) : PinActionResult
}

object AppLockTimeoutPolicy {
    const val BACKGROUND_LOCK_THRESHOLD_MS = 60_000L

    fun shouldLockOnForeground(
        appLockEnabled: Boolean,
        lastBackgroundedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!appLockEnabled) return false
        if (lastBackgroundedAtMs <= 0L) return false
        return (nowMs - lastBackgroundedAtMs) >= BACKGROUND_LOCK_THRESHOLD_MS
    }
}

data class PendingStreamRipResolver(
    val spec: DownloadRequestSpec,
    val pageUrl: String,
    val explanation: String,
)

enum class AdGateSurface {
    DETAILS_ENTRY,
    WATCH_NOW,
    DOWNLOAD,
}

data class AdGateCheckResult(
    val requiresGate: Boolean,
    val smartLinkUrl: String = "",
)

object AdGatePolicy {
    const val UNLOCK_WINDOW_MS: Long = com.example.adgate.ExternalAdGateLogic.UNLOCK_WINDOW_MS

    fun evaluate(
        adSmartLink: String,
        adGateEnabled: Boolean,
        unlockUntilMs: Long,
        nowMs: Long,
        isOnline: Boolean = true,
        surface: AdGateSurface = AdGateSurface.DETAILS_ENTRY,
    ): AdGateCheckResult {
        if (surface != AdGateSurface.DETAILS_ENTRY) {
            return AdGateCheckResult(requiresGate = false)
        }
        if (!isOnline) {
            return AdGateCheckResult(requiresGate = false)
        }
        if (unlockUntilMs > nowMs) {
            return AdGateCheckResult(requiresGate = false)
        }
        val rawLink = adSmartLink.trim()
        val resolvedUrl = when {
            rawLink.isBlank() -> ""
            rawLink.startsWith("https://", ignoreCase = true) ||
                rawLink.startsWith("http://", ignoreCase = true) -> rawLink
            else -> "https://$rawLink"
        }
        val shouldShow = adGateEnabled && resolvedUrl.isNotBlank()
        return AdGateCheckResult(
            requiresGate = shouldShow,
            smartLinkUrl = if (shouldShow) resolvedUrl else "",
        )
    }
}

class MainViewModel(
    private val repository: CinetraMainRepository,
    private val localLibrary: LocalLibraryStore,
    private val downloadsRepository: DownloadsRepository,
    private val downloadManager: CinetraDownloadManager,
    private val localMediaRepository: LocalMediaRepository,
    private val playerSettingsStore: PlayerSettingsStore,
    private val themePreferencesStore: ThemePreferencesStore,
    private val tmdbRepository: TmdbRepository,
    private val homeCatalogCacheStore: HomeCatalogCacheStore? = null,
    private val onNewReleaseAlertsSync: (Boolean) -> Unit = {},
    private val securityStore: SecurityPreferencesStore? = null,
    private val homeLayoutStore: HomeLayoutPreferencesStore? = null,
    private val followedSeriesStore: FollowedSeriesStore? = null,
    private val reviewsRepository: ReviewsRepository? = null,
    private val profileAndSyncRepository: ProfileAndSyncRepository? = null,
    private val onFollowedSeriesSync: (Boolean) -> Unit = {},
    private val appUiPreferencesStore: AppUiPreferencesStore? = null,
    private val initialThemeSnapshotOverride: AppThemeState? = null,
) : ViewModel() {

    private companion object {
        const val TAG = "CinetraMainVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val CLOUD_SYNC_DEBOUNCE_MS = 2000L
    }

    val moviesState: StateFlow<UiState<List<Movie>>> =
        repository.observePublishedMovies().toUiStateFlow("movies")

    val tvSeriesState: StateFlow<UiState<List<TvSeries>>> =
        repository.observePublishedTvSeries().toUiStateFlow("tv series")

    val bannersState: StateFlow<UiState<List<Banner>>> =
        repository.observePublishedBanners().toUiStateFlow("banners")

    val categoriesState: StateFlow<UiState<List<Category>>> =
        repository.observePublishedCategories().toUiStateFlow("categories")

    val genresState: StateFlow<UiState<List<Genre>>> =
        repository.observePublishedGenres().toUiStateFlow("genres")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observePublishedNotifications().toUiStateFlow("notifications")

    private val _appSettingsLoaded = MutableStateFlow(false)
    @Volatile
    private var inMemoryAdUnlockUntilMs: Long = localLibrary.getAdUnlockUntilSync()

    val appSettings: StateFlow<AppSettings> = repository.observeAppSettings()
        .onEach { loaded ->
            _appSettingsLoaded.value = true
            localLibrary.saveCachedAdSettingsSync(loaded.adSmartLink, loaded.adGateEnabled)
        }
        .catch { e ->
            unwrapFirestoreOrThrow(e, "app settings")
            val cached = localLibrary.getCachedAdSettingsSync()
            if (cached != null) {
                emit(AppSettings(adSmartLink = cached.first, adGateEnabled = cached.second))
            } else {
                emit(AppSettings())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = localLibrary.getCachedAdSettingsSync()?.let { (link, enabled) ->
                AppSettings(adSmartLink = link, adGateEnabled = enabled)
            } ?: AppSettings(),
        )

    val providerSettings: StateFlow<ProviderSettings> = repository.observeProviderSettings()
        .catch { e ->
            unwrapFirestoreOrThrow(e, "provider settings")
            emit(ProviderSettings())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ProviderSettings())

    val favorites: StateFlow<List<UserMediaEntry>> = localLibrary.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val watchlist: StateFlow<List<UserMediaEntry>> = localLibrary.watchlist
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val recentlyViewed: StateFlow<List<RecentlyViewedEntry>> = localLibrary.recentlyViewed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val notificationPrefs: StateFlow<NotificationPreferences> = localLibrary.notificationPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), NotificationPreferences())

    val adUnlockUntilMs: StateFlow<Long> = localLibrary.adUnlockUntilMs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = localLibrary.getAdUnlockUntilSync(),
        )

    val notificationPromptShown: StateFlow<Boolean> = localLibrary.notificationPromptShown
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = localLibrary.isNotificationPromptCompletedSync(),
        )

    val wifiOnlyDownloads: StateFlow<Boolean> = localLibrary.wifiOnlyDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    fun setWifiOnlyDownloads(enabled: Boolean) {
        viewModelScope.launch {
            localLibrary.setWifiOnlyDownloads(enabled)
        }
    }

    fun markAdUnlocked() {
        val unlockUntil = com.example.adgate.ExternalAdGateLogic.computeUnlockUntil(System.currentTimeMillis()) // 6 hours
        inMemoryAdUnlockUntilMs = unlockUntil
        localLibrary.setAdUnlockUntilSync(unlockUntil)
        viewModelScope.launch {
            localLibrary.setAdUnlockUntilMs(unlockUntil)
        }
    }

    /**
     * Centralized gate check used when entering Movie / TV / Anime details pages.
     * Watch Now and Download never trigger this gate, and offline devices bypass it completely.
     */
    suspend fun checkAdGateForAction(
        isOnline: Boolean = true,
        surface: AdGateSurface = AdGateSurface.DETAILS_ENTRY,
    ): AdGateCheckResult {
        if (surface != AdGateSurface.DETAILS_ENTRY || !isOnline) {
            return AdGateCheckResult(requiresGate = false)
        }
        val nowMs = System.currentTimeMillis()
        val storedUnlockMs = maxOf(
            inMemoryAdUnlockUntilMs,
            localLibrary.getAdUnlockUntilSync(),
            runCatching { localLibrary.adUnlockUntilMs.first() }.getOrDefault(0L),
        )
        if (storedUnlockMs > nowMs) {
            return AdGateCheckResult(requiresGate = false)
        }

        val effectiveSettings: AppSettings = try {
            if (_appSettingsLoaded.value) {
                appSettings.value
            } else {
                val fetched = withTimeoutOrNull(2_500L) {
                    repository.fetchAppSettingsOnce()
                }
                if (fetched != null) {
                    _appSettingsLoaded.value = true
                    localLibrary.saveCachedAdSettingsSync(fetched.adSmartLink, fetched.adGateEnabled)
                    fetched
                } else if (_appSettingsLoaded.value) {
                    appSettings.value
                } else {
                    localLibrary.getCachedAdSettingsSync()?.let { (link, enabled) ->
                        AppSettings(adSmartLink = link, adGateEnabled = enabled)
                    } ?: appSettings.value
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Ad gate settings resolution failed, applying fail-safe check", e)
            val current = appSettings.value
            val cached = localLibrary.getCachedAdSettingsSync()
            val fallbackLink = current.adSmartLink.trim().ifBlank { cached?.first.orEmpty().trim() }
            val fallbackEnabled = if (current.adSmartLink.isNotBlank()) current.adGateEnabled else (cached?.second ?: true)
            AppSettings(adSmartLink = fallbackLink, adGateEnabled = fallbackEnabled)
        }

        return AdGatePolicy.evaluate(
            adSmartLink = effectiveSettings.adSmartLink,
            adGateEnabled = effectiveSettings.adGateEnabled,
            unlockUntilMs = storedUnlockMs,
            nowMs = nowMs,
            isOnline = isOnline,
            surface = surface,
        )
    }

    suspend fun shouldShowNotificationPrompt(): Boolean {
        if (localLibrary.isNotificationPromptCompletedSync()) return false
        val persistedInDataStore = localLibrary.notificationPromptShown.first()
        if (persistedInDataStore) {
            localLibrary.markNotificationPromptCompletedSync()
            return false
        }
        return true
    }

    fun setNotificationPromptShown(shown: Boolean) {
        if (shown) {
            localLibrary.markNotificationPromptCompletedSync()
        }
        viewModelScope.launch {
            localLibrary.setNotificationPromptShown(shown)
        }
    }

    val allDownloads: StateFlow<List<DownloadedMediaEntity>> = downloadsRepository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val completedDownloads: StateFlow<List<DownloadedMediaEntity>> = downloadsRepository.completedDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val seriesWatchHistory: StateFlow<List<SeriesWatchHistoryEntity>> = downloadsRepository.allSeriesHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val localVideos: StateFlow<List<LocalVideoEntity>> = localMediaRepository.allLocalVideos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val localSafFolders: StateFlow<List<LocalSafFolderEntity>> = localMediaRepository.safFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val playerSettings: StateFlow<PlayerSettingsState> = playerSettingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlayerSettingsState())

    val embedWatchHistory: StateFlow<List<EmbedWatchHistoryEntry>> = localLibrary.embedWatchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val dismissedContinueWatching: StateFlow<Map<String, Long>> = localLibrary.dismissedContinueWatching
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val continueWatchingItems: StateFlow<List<ContinueWatchingItem>> = combine(
        completedDownloads,
        embedWatchHistory,
        dismissedContinueWatching,
    ) { downloads, embeds, dismissed ->
        ContinueWatchingPolicy.mergeAndBuild(
            downloads = downloads,
            embedHistory = embeds,
            dismissedAtByKey = dismissed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    fun recordEmbedWatch(
        mediaType: String,
        contentId: String,
        seriesId: String?,
        tmdbId: Long?,
        anilistId: Long?,
        title: String,
        subtitle: String,
        posterUrl: String,
        seasonNumber: Int?,
        episodeNumber: Int?,
        embedUrl: String,
    ) {
        if (title.isBlank() || embedUrl.isBlank()) return
        val key = ContinueWatchingPolicy.buildDedupeKey(
            mediaType = mediaType,
            contentId = contentId,
            seriesId = seriesId,
            tmdbId = tmdbId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
        )
        val entry = EmbedWatchHistoryEntry(
            entryKey = key,
            mediaType = mediaType,
            contentId = contentId,
            seriesId = seriesId,
            tmdbId = tmdbId,
            anilistId = anilistId,
            title = title,
            subtitle = subtitle,
            posterUrl = posterUrl,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            embedUrl = embedUrl,
            lastWatchedAtMs = System.currentTimeMillis(),
        )
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { localLibrary.recordEmbedWatch(entry) }
        }
    }

    fun removeContinueWatchingEntry(item: ContinueWatchingItem) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                localLibrary.removeContinueWatchingEntry(
                    dedupeKey = item.dedupeKey,
                    kind = item.kind,
                )
            }
        }
    }

    val perFileSubtitleDelays: StateFlow<Map<String, Long>> =
        playerSettingsStore.perFileSubtitleDelays
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    private val initialThemeSnapshot: AppThemeState =
        initialThemeSnapshotOverride ?: themePreferencesStore.readInitialSync()
    val themeState: StateFlow<AppThemeState> = themePreferencesStore.themeState
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialThemeSnapshot)

    private val _activeResolverRequest = MutableStateFlow<PendingStreamRipResolver?>(null)
    val activeResolverRequest: StateFlow<PendingStreamRipResolver?> = _activeResolverRequest.asStateFlow()

    private val _tmdbState = MutableStateFlow(TmdbDiscoveryState(isLoading = true))
    val tmdbState: StateFlow<TmdbDiscoveryState> = _tmdbState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _tmdbSearchResults = MutableStateFlow<List<TmdbMediaDto>>(emptyList())
    val tmdbSearchResults: StateFlow<List<TmdbMediaDto>> = _tmdbSearchResults.asStateFlow()

    private val _searchUiState = MutableStateFlow(SearchUiState())
    val searchUiState: StateFlow<SearchUiState> = _searchUiState.asStateFlow()
    private val searchDebouncer = SearchDebouncer(debounceMs = SearchDebouncer.DEFAULT_DEBOUNCE_MS)
    private val searchCache = SearchSuggestionCache<TmdbPagedResult>(maxEntries = 40, ttlMs = 3 * 60 * 1000L)

    val searchHistory: StateFlow<List<SearchHistoryItem>> = localLibrary.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _browseFeedsState = MutableStateFlow<Map<String, PagedBrowseFeedState>>(emptyMap())
    val browseFeedsState: StateFlow<Map<String, PagedBrowseFeedState>> = _browseFeedsState.asStateFlow()

    private val _selectedGenreFilter = MutableStateFlow<String?>(null)
    val selectedGenreFilter: StateFlow<String?> = _selectedGenreFilter.asStateFlow()

    private val _selectedLanguageFilter = MutableStateFlow("en")
    val selectedLanguageFilter: StateFlow<String> = _selectedLanguageFilter.asStateFlow()

    private val _languageMoviesState = MutableStateFlow<List<TmdbMediaDto>>(emptyList())
    val languageMoviesState: StateFlow<List<TmdbMediaDto>> = _languageMoviesState.asStateFlow()

    private val _languageTvState = MutableStateFlow<List<TmdbMediaDto>>(emptyList())
    val languageTvState: StateFlow<List<TmdbMediaDto>> = _languageTvState.asStateFlow()

    fun setLanguageFilter(langCode: String) {
        _selectedLanguageFilter.value = langCode
        if (tmdbRepository.isConfigured()) {
            viewModelScope.launch {
                val m = tmdbRepository.discoverMoviesByLanguage(langCode).getOrElse { emptyList() }
                val t = tmdbRepository.discoverTvByLanguage(langCode).getOrElse { emptyList() }
                _languageMoviesState.value = m
                _languageTvState.value = t
            }
        }
    }

    val securityState: StateFlow<SecurityPreferencesState> =
        securityStore?.stateFlow?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = SecurityPreferencesState(),
        ) ?: MutableStateFlow(SecurityPreferencesState()).asStateFlow()

    val homeLayout: StateFlow<HomeLayoutPreferences> =
        homeLayoutStore?.layoutFlow?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = HomeLayoutPreferences(),
        ) ?: MutableStateFlow(HomeLayoutPreferences()).asStateFlow()

    val followedSeries: StateFlow<List<FollowedSeriesRecord>> =
        followedSeriesStore?.followedSeries?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        ) ?: MutableStateFlow<List<FollowedSeriesRecord>>(emptyList()).asStateFlow()

    val fanProfileState: StateFlow<LocalFanProfileState> =
        profileAndSyncRepository?.profileStateFlow?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = LocalFanProfileState(),
        ) ?: MutableStateFlow(LocalFanProfileState()).asStateFlow()

    private val _appUiPrefsLoaded = MutableStateFlow(appUiPreferencesStore == null)
    val appUiPrefsLoaded: StateFlow<Boolean> = _appUiPrefsLoaded.asStateFlow()

    val appUiPrefs: StateFlow<AppUiPreferencesState> =
        appUiPreferencesStore?.stateFlow?.onEach {
            _appUiPrefsLoaded.value = true
        }?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AppUiPreferencesState(),
        ) ?: MutableStateFlow(AppUiPreferencesState()).asStateFlow()

    private val _privateZoneMovies = MutableStateFlow<UiState<List<Movie>>>(UiState.Success(emptyList()))
    val privateZoneMovies: StateFlow<UiState<List<Movie>>> = _privateZoneMovies.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _isSyncingCloud = MutableStateFlow(false)
    val isSyncingCloud: StateFlow<Boolean> = _isSyncingCloud.asStateFlow()

    @Volatile
    private var isApplyingCloudSync = false
    private var cloudSyncDebounceJob: Job? = null
    private var coldStartLockChecked = false

    val newIn24Hours: StateFlow<List<New24HourEntry>> = combine(
        moviesState,
        tvSeriesState,
        _tmdbState,
        securityState,
    ) { mState, tState, tmdbSnapshot, sec ->
        val fsMovies = (mState as? UiState.Success)?.data.orEmpty()
        val fsTv = (tState as? UiState.Success)?.data.orEmpty()
        val genreMap = tmdbSnapshot.genres.associate { it.id to it.name }
        val todayMovies = tmdbSnapshot.todayReleasedMovies.map { tmdbDtoToMovie(it, genreMap) }
        val todayTv = tmdbSnapshot.todayReleasedTv.map { tmdbDtoToTv(it, genreMap) }
        val combined = Last24HoursPolicy.collectRecentEntries(
            firestoreMovies = fsMovies,
            firestoreTv = fsTv,
            tmdbTodayMovies = todayMovies,
            tmdbTodayTv = todayTv,
        )
        combined.filter { entry ->
            when (entry) {
                is New24HourEntry.MovieItem -> ContentSafetyFilter.shouldShowMovie(
                    entry.movie,
                    kidsProfileEnabled = sec.kidsProfileEnabled,
                    restrictAdultEnabled = sec.restrictAdultEnabled,
                )
                is New24HourEntry.TvItem -> ContentSafetyFilter.shouldShowTv(
                    entry.series,
                    kidsProfileEnabled = sec.kidsProfileEnabled,
                    restrictAdultEnabled = sec.restrictAdultEnabled,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _seenUpdateKeys = MutableStateFlow<Set<String>>(emptySet())
    val seenUpdateKeys: StateFlow<Set<String>> = _seenUpdateKeys.asStateFlow()
    private var updatesPrefs: android.content.SharedPreferences? = null

    fun attachUpdatesSeenPrefs(context: android.content.Context) {
        if (updatesPrefs != null) return
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences("cinetra_updates_seen", android.content.Context.MODE_PRIVATE)
        }.getOrNull() ?: return
        updatesPrefs = prefs
        val saved = runCatching { prefs.getStringSet("seen_keys", emptySet())?.toSet().orEmpty() }.getOrDefault(emptySet())
        _seenUpdateKeys.value = saved
    }

    fun attachUpdatesSeenPrefsAsync(context: android.content.Context) {
        if (updatesPrefs != null) return
        val appContext = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { attachUpdatesSeenPrefs(appContext) }
        }
    }

    val unifiedUpdates: StateFlow<List<com.example.data.UnifiedUpdateItem>> = combine(
        newIn24Hours,
        notificationsState,
    ) { recent, notifState ->
        val announcements = (notifState as? UiState.Success)?.data.orEmpty()
        com.example.data.UpdatesFeedUnifier.buildUnifiedUpdates(
            recentEntries = recent,
            announcements = announcements,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val unseenUpdatesCount: StateFlow<Int> = combine(
        unifiedUpdates,
        _seenUpdateKeys,
    ) { items, seen ->
        com.example.data.UpdatesFeedUnifier.computeUnseenCount(items, seen)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    fun markAllUpdatesSeen() {
        val currentItems = unifiedUpdates.value
        if (currentItems.isEmpty()) return
        val merged = (_seenUpdateKeys.value + currentItems.map { it.uniqueKey })
            .toList()
            .takeLast(500)
            .toSet()
        _seenUpdateKeys.value = merged
        runCatching {
            updatesPrefs?.edit()?.putStringSet("seen_keys", merged)?.apply()
        }
    }

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var refreshTmdbJob: Job? = null
    private var fanProfileEnsureJob: Job? = null

    init {
        refreshTmdb(force = false)
        // Security fail-safe & App Lock check run immediately on IO so lock never flashes open
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                securityStore?.migrateSafetyDefaultsIfNeeded()
                homeLayoutStore?.selfHealIfAllCatalogSectionsHiddenOnce()
                val sec = securityStore?.stateFlow?.first()
                if (sec != null && !coldStartLockChecked) {
                    coldStartLockChecked = true
                    if (sec.appLockEnabled && sec.hasAppLockPin) {
                        _isAppLocked.value = true
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "Safety migration or app lock check failed on startup: ${e.message}")
            }
        }
        // Defer interrupted download recovery briefly past first frame
        viewModelScope.launch(Dispatchers.IO) {
            delay(StartupDeferralPolicy.FIRST_FRAME_IDLE_DELAY_MS)
            runCatching { downloadManager.recoverInterruptedIfAny() }
                .onFailure { e -> Log.w(TAG, "Interrupted download recovery failed: ${e.message}") }
        }
        // Defer WorkManager / FCM topic sync until after Home settles
        viewModelScope.launch(Dispatchers.IO) {
            delay(StartupDeferralPolicy.WORKMANAGER_SYNC_DELAY_MS)
            runCatching {
                val alertsEnabled = runCatching {
                    localLibrary.notificationPreferences.first().notifyNewReleaseAlerts
                }.getOrDefault(true)
                ReleaseNotificationHelper.syncTopicSubscription(alertsEnabled)
                onNewReleaseAlertsSync(alertsEnabled)
            }.onFailure { e ->
                Log.w(TAG, "Topic subscription sync failed on startup: ${e.message}")
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            delay(StartupDeferralPolicy.FOLLOWED_SYNC_DELAY_MS)
            runCatching {
                val followed = followedSeriesStore?.getSnapshot().orEmpty()
                onFollowedSeriesSync(followed.isNotEmpty())
            }.onFailure { e ->
                Log.w(TAG, "Followed series sync failed on startup: ${e.message}")
            }
        }
        // Debounced (~2s) automatic Google Cinetra Sync whenever local library or non-PIN settings change
        if (profileAndSyncRepository != null) {
            viewModelScope.launch(Dispatchers.IO) {
                delay(StartupDeferralPolicy.PROFILE_SYNC_DELAY_MS)
                runCatching {
                    combine(
                        watchlist,
                        recentlyViewed,
                        followedSeries,
                        homeLayout,
                        themeState,
                    ) { _, _, _, _, _ -> Unit }
                        .drop(1)
                        .collect {
                            if (!isApplyingCloudSync && !fanProfileState.value.googleUid.isNullOrBlank()) {
                                scheduleCloudSync()
                            }
                        }
                }.onFailure { e ->
                    Log.w(TAG, "Cloud sync observer encountered error: ${e.message}")
                }
            }
        }
    }

    fun forceRefreshHome() {
        refreshTmdb(force = true)
    }

    fun ensureHomeFreshness() {
        val current = _tmdbState.value
        if (current.isLoading || current.isRefreshing) return
        if (HomeCacheFreshnessPolicy.isCacheExpired(current.fetchedAtMs, current.fetchedDate)) {
            refreshTmdb(force = true)
        }
    }

    fun selfHealEmptyHomeIfNeeded(rawCatalogCount: Int, visibleCatalogCount: Int) {
        if (rawCatalogCount <= 0 || visibleCatalogCount > 0) return
        viewModelScope.launch {
            val healedSafety = securityStore?.selfHealSafetyForEmptyHomeOnce(
                rawMovieCount = rawCatalogCount,
                visibleMovieCount = visibleCatalogCount,
            ) ?: false
            val healedLayout = homeLayoutStore?.selfHealIfAllCatalogSectionsHiddenOnce() ?: false
            if (healedSafety || healedLayout) {
                _selectedGenreFilter.value = null
            }
        }
    }

    fun resetHomeSafetyAndLayoutFilters() {
        viewModelScope.launch {
            _selectedGenreFilter.value = null
            homeLayoutStore?.resetToDefault()
            val sec = securityState.value
            if (sec.kidsProfileEnabled && !sec.hasKidsPin) {
                securityStore?.setKidsProfileEnabled(false)
            }
            if (sec.restrictAdultEnabled && !sec.hasAdultRestrictionPin) {
                securityStore?.setRestrictAdultEnabled(false)
            }
            refreshTmdb(force = true)
        }
    }

    fun refreshTmdb(force: Boolean = false) {
        if (!tmdbRepository.isConfigured()) {
            _tmdbState.value = TmdbDiscoveryState(
                isLoading = false,
                isRefreshing = false,
                error = "Configure TMDB_API_KEY in AI Studio Secrets for live TMDB feeds.",
            )
            return
        }
        if (force) {
            refreshTmdbJob?.cancel()
        } else if (refreshTmdbJob?.isActive == true) {
            return
        }

        refreshTmdbJob = viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val todayIso = today.toString()
            val nowMs = System.currentTimeMillis()

            if (!force) {
                val memState = _tmdbState.value
                if (memState.fetchedAtMs > 0L &&
                    !HomeCacheFreshnessPolicy.isCacheExpired(memState.fetchedAtMs, memState.fetchedDate, nowMs, todayIso) &&
                    (memState.trendingMovies.isNotEmpty() || memState.latestMovies.isNotEmpty() || memState.popularMovies.isNotEmpty())
                ) {
                    return@launch
                }

                val lookup = homeCatalogCacheStore?.readAnyCached(nowMs = nowMs, todayDate = todayIso)
                val cached = lookup?.snapshot
                val hasCachedItems = cached != null && (
                    cached.trendingMovies.isNotEmpty() ||
                        cached.latestMovies.isNotEmpty() ||
                        cached.popularMovies.isNotEmpty()
                )
                val decision = StartupDeferralPolicy.resolveHomeBootstrapDecision(
                    hasFreshCache = hasCachedItems && !lookup.isExpired,
                    hasStaleCache = hasCachedItems && lookup.isExpired,
                )
                when (decision) {
                    HomeBootstrapDecision.RENDER_CACHE_IDLE -> {
                        applyCachedHomeSnapshot(cached!!, isRefreshing = false)
                        if (_languageMoviesState.value.isEmpty() && _languageTvState.value.isEmpty()) {
                            setLanguageFilter(_selectedLanguageFilter.value)
                        }
                        return@launch
                    }
                    HomeBootstrapDecision.RENDER_CACHE_REFRESH_BG -> {
                        applyCachedHomeSnapshot(cached!!, isRefreshing = true)
                        if (_languageMoviesState.value.isEmpty() && _languageTvState.value.isEmpty()) {
                            setLanguageFilter(_selectedLanguageFilter.value)
                        }
                        // Continue below to refresh TMDB in background without flashing skeleton
                    }
                    HomeBootstrapDecision.SHOW_SKELETON_FETCH -> Unit
                }
            } else {
                _browseFeedsState.value = emptyMap()
            }

            val hasExistingData = _tmdbState.value.trendingMovies.isNotEmpty() ||
                _tmdbState.value.latestMovies.isNotEmpty() ||
                _tmdbState.value.popularMovies.isNotEmpty()

            _tmdbState.value = _tmdbState.value.copy(
                isLoading = !hasExistingData,
                isRefreshing = force,
                error = null,
                moviesLoadMoreError = null,
                tvLoadMoreError = null,
            )

            try {
                coroutineScope {
                    val trendingMoviesDeferred = async { tmdbRepository.fetchTrendingMoviesDay().getOrElse { emptyList() } }
                    val trendingTvDeferred = async { tmdbRepository.fetchTrendingTvDay().getOrElse { emptyList() } }
                    val trendingAllDeferred = async { tmdbRepository.fetchTrending().getOrElse { emptyList() } }
                    val popularMoviesDeferred = async {
                        tmdbRepository.fetchPopularMoviesPage(1).getOrElse { TmdbPagedResult(1, 1, emptyList()) }
                    }
                    val latestDeferred = async { tmdbRepository.fetchLatestMovies(today).getOrElse { emptyList() } }
                    val topRatedDeferred = async { tmdbRepository.fetchTopRatedMovies().getOrElse { emptyList() } }
                    val popularTvDeferred = async {
                        tmdbRepository.fetchPopularTvPage(1).getOrElse { TmdbPagedResult(1, 1, emptyList()) }
                    }
                    val latestTvDeferred = async { tmdbRepository.fetchLatestTv(today).getOrElse { emptyList() } }
                    val topTvDeferred = async { tmdbRepository.fetchTopRatedTv().getOrElse { emptyList() } }
                    val upMoviesDeferred = async { tmdbRepository.fetchUpcomingMovies().getOrElse { emptyList() } }
                    val upTvDeferred = async { tmdbRepository.fetchUpcomingTv().getOrElse { emptyList() } }
                    val todayMoviesDeferred = async { tmdbRepository.fetchTodayReleasedMovies(today).getOrElse { emptyList() } }
                    val todayTvDeferred = async { tmdbRepository.fetchTodayReleasedTv(today).getOrElse { emptyList() } }
                    val genresDeferred = async { tmdbRepository.fetchAllGenres().getOrElse { emptyList() } }

                    val ottDeferred = OttPlatform.all.map { platform ->
                        async {
                            val moviesRes = async {
                                tmdbRepository.discoverMoviesByProvider(platform.tmdbProviderId, today = today)
                                    .getOrElse { emptyList() }
                            }
                            val tvRes = async {
                                tmdbRepository.discoverTvByProvider(platform.tmdbProviderId, today = today)
                                    .getOrElse { emptyList() }
                            }
                            Triple(platform.key, moviesRes.await(), tvRes.await())
                        }
                    }

                    val trendingMovies = trendingMoviesDeferred.await()
                    val trendingTv = trendingTvDeferred.await()
                    val trendingAll = trendingAllDeferred.await()
                    val popularMoviesPage = popularMoviesDeferred.await()
                    val latest = latestDeferred.await()
                    val topRated = topRatedDeferred.await()
                    val popularTvPage = popularTvDeferred.await()
                    val latestTv = latestTvDeferred.await()
                    val topTv = topTvDeferred.await()
                    val upMovies = upMoviesDeferred.await()
                    val upTv = upTvDeferred.await()
                    val todayMovies = todayMoviesDeferred.await()
                    val todayTv = todayTvDeferred.await()
                    val genres = genresDeferred.await()
                    val ottResults = ottDeferred.awaitAll()

                    val mergedTrending = buildList {
                        val maxLen = maxOf(trendingMovies.size, trendingTv.size)
                        for (i in 0 until maxLen) {
                            trendingMovies.getOrNull(i)?.let { add(it) }
                            trendingTv.getOrNull(i)?.let { add(it) }
                        }
                        addAll(trendingAll)
                    }.distinctBy { "${it.resolvedMediaType}_${it.id}" }

                    val ottMoviesMap = ottResults.associate { (key, movies, _) -> key to movies }
                    val ottTvMap = ottResults.associate { (key, _, tv) -> key to tv }
                    val completedMs = System.currentTimeMillis()
                    val completedDate = java.time.LocalDate.now().toString()

                    val hasAnyCatalog = mergedTrending.isNotEmpty() ||
                        latest.isNotEmpty() ||
                        latestTv.isNotEmpty() ||
                        popularMoviesPage.items.isNotEmpty() ||
                        popularTvPage.items.isNotEmpty()

                    if (hasAnyCatalog) {
                        homeCatalogCacheStore?.write(
                            CachedHomeCatalogSnapshot(
                                fetchedAtMs = completedMs,
                                fetchedDate = completedDate,
                                trending = mergedTrending,
                                trendingMovies = trendingMovies,
                                trendingTv = trendingTv,
                                popularMovies = popularMoviesPage.items,
                                latestMovies = latest,
                                topRatedMovies = topRated,
                                popularTv = popularTvPage.items,
                                latestTv = latestTv,
                                topRatedTv = topTv,
                                upcomingMovies = upMovies,
                                upcomingTv = upTv,
                                ottMoviesByPlatform = ottMoviesMap,
                                ottTvByPlatform = ottTvMap,
                                genres = genres,
                                moviesTotalPages = popularMoviesPage.totalPages,
                                tvTotalPages = popularTvPage.totalPages,
                                todayReleasedMovies = todayMovies,
                                todayReleasedTv = todayTv,
                            )
                        )
                        _tmdbState.value = TmdbDiscoveryState(
                            isLoading = false,
                            isRefreshing = false,
                            fetchedAtMs = completedMs,
                            fetchedDate = completedDate,
                            trending = mergedTrending,
                            trendingMovies = trendingMovies,
                            trendingTv = trendingTv,
                            popularMovies = popularMoviesPage.items,
                            latestMovies = latest,
                            topRatedMovies = topRated,
                            popularTv = popularTvPage.items,
                            latestTv = latestTv,
                            netflixMovies = ottMoviesMap[OttPlatform.NETFLIX.key].orEmpty(),
                            primeMovies = ottMoviesMap[OttPlatform.PRIME.key].orEmpty(),
                            disneyMovies = ottMoviesMap[OttPlatform.DISNEY.key].orEmpty(),
                            ottMoviesByPlatform = ottMoviesMap,
                            ottTvByPlatform = ottTvMap,
                            topRatedTv = topTv,
                            upcomingMovies = upMovies,
                            upcomingTv = upTv,
                            genres = genres,
                            moviesPage = popularMoviesPage.page,
                            moviesTotalPages = popularMoviesPage.totalPages,
                            moviesCatalogExtra = emptyList(),
                            tvPage = popularTvPage.page,
                            tvTotalPages = popularTvPage.totalPages,
                            tvCatalogExtra = emptyList(),
                            todayReleasedMovies = todayMovies,
                            todayReleasedTv = todayTv,
                        )
                    } else {
                        val current = _tmdbState.value
                        val stillHasInMemory = current.trendingMovies.isNotEmpty() ||
                            current.latestMovies.isNotEmpty() ||
                            current.popularMovies.isNotEmpty() ||
                            current.trending.isNotEmpty()
                        if (stillHasInMemory) {
                            _tmdbState.value = current.copy(isLoading = false, isRefreshing = false)
                        } else {
                            val diskFallback = homeCatalogCacheStore?.readAnyCached(nowMs = nowMs, todayDate = todayIso)?.snapshot
                            if (diskFallback != null && (diskFallback.trendingMovies.isNotEmpty() || diskFallback.latestMovies.isNotEmpty() || diskFallback.popularMovies.isNotEmpty())) {
                                applyCachedHomeSnapshot(diskFallback, isRefreshing = false)
                            } else {
                                _tmdbState.value = current.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    error = "Unable to load TMDB catalog right now. Tap Retry.",
                                )
                            }
                        }
                    }
                }
                setLanguageFilter(_selectedLanguageFilter.value)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Log.w(TAG, "Failed refreshing Home TMDB catalog", e)
                val current = _tmdbState.value
                val hasData = current.trendingMovies.isNotEmpty() || current.latestMovies.isNotEmpty() || current.popularMovies.isNotEmpty() || current.trending.isNotEmpty()
                if (hasData) {
                    _tmdbState.value = current.copy(isLoading = false, isRefreshing = false, error = null)
                } else {
                    val diskFallback = homeCatalogCacheStore?.readAnyCached(nowMs = nowMs, todayDate = todayIso)?.snapshot
                    if (diskFallback != null && (diskFallback.trendingMovies.isNotEmpty() || diskFallback.latestMovies.isNotEmpty())) {
                        applyCachedHomeSnapshot(diskFallback, isRefreshing = false)
                    } else {
                        _tmdbState.value = current.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = if (!tmdbRepository.isConfigured()) "Configure TMDB_API_KEY in AI Studio Secrets for live TMDB feeds."
                                    else (e.localizedMessage ?: "Failed to load catalog. Tap Retry."),
                        )
                    }
                }
            } finally {
                if (_tmdbState.value.isRefreshing || _tmdbState.value.isLoading) {
                    _tmdbState.value = _tmdbState.value.copy(isLoading = false, isRefreshing = false)
                }
            }
        }
    }

    private fun applyCachedHomeSnapshot(cached: CachedHomeCatalogSnapshot, isRefreshing: Boolean) {
        _tmdbState.value = TmdbDiscoveryState(
            isLoading = false,
            isRefreshing = isRefreshing,
            fetchedAtMs = cached.fetchedAtMs,
            fetchedDate = cached.fetchedDate,
            trending = cached.trending,
            trendingMovies = cached.trendingMovies,
            trendingTv = cached.trendingTv,
            popularMovies = cached.popularMovies,
            latestMovies = cached.latestMovies,
            topRatedMovies = cached.topRatedMovies,
            popularTv = cached.popularTv,
            latestTv = cached.latestTv,
            netflixMovies = cached.ottMoviesByPlatform[OttPlatform.NETFLIX.key].orEmpty(),
            primeMovies = cached.ottMoviesByPlatform[OttPlatform.PRIME.key].orEmpty(),
            disneyMovies = cached.ottMoviesByPlatform[OttPlatform.DISNEY.key].orEmpty(),
            ottMoviesByPlatform = cached.ottMoviesByPlatform,
            ottTvByPlatform = cached.ottTvByPlatform,
            topRatedTv = cached.topRatedTv,
            upcomingMovies = cached.upcomingMovies,
            upcomingTv = cached.upcomingTv,
            genres = cached.genres,
            moviesPage = 1,
            moviesTotalPages = cached.moviesTotalPages.coerceAtLeast(1),
            tvPage = 1,
            tvTotalPages = cached.tvTotalPages.coerceAtLeast(1),
            todayReleasedMovies = cached.todayReleasedMovies,
            todayReleasedTv = cached.todayReleasedTv,
            error = null,
        )
    }

    fun loadMoreMovies() {
        val current = _tmdbState.value
        if (current.isLoadingMoreMovies || !current.hasMoreMovies || !tmdbRepository.isConfigured()) return

        val nextPage = current.moviesPage + 1
        _tmdbState.value = current.copy(isLoadingMoreMovies = true, moviesLoadMoreError = null)

        viewModelScope.launch {
            val result = tmdbRepository.fetchPopularMoviesPage(nextPage)
            result.fold(
                onSuccess = { pageResult ->
                    val stateNow = _tmdbState.value
                    val seenKeys = (stateNow.popularMovies + stateNow.topRatedMovies + stateNow.moviesCatalogExtra)
                        .map { "${it.resolvedMediaType}_${it.id}" }
                        .toHashSet()
                    val uniqueAdditions = pageResult.items.filter { dto ->
                        seenKeys.add("${dto.resolvedMediaType}_${dto.id}")
                    }
                    _tmdbState.value = stateNow.copy(
                        moviesPage = pageResult.page,
                        moviesTotalPages = pageResult.totalPages,
                        moviesCatalogExtra = stateNow.moviesCatalogExtra + uniqueAdditions,
                        isLoadingMoreMovies = false,
                        moviesLoadMoreError = null,
                    )
                },
                onFailure = { error ->
                    _tmdbState.value = _tmdbState.value.copy(
                        isLoadingMoreMovies = false,
                        moviesLoadMoreError = error.localizedMessage ?: "Failed to load more movies.",
                    )
                },
            )
        }
    }

    fun loadMoreTv() {
        val current = _tmdbState.value
        if (current.isLoadingMoreTv || !current.hasMoreTv || !tmdbRepository.isConfigured()) return

        val nextPage = current.tvPage + 1
        _tmdbState.value = current.copy(isLoadingMoreTv = true, tvLoadMoreError = null)

        viewModelScope.launch {
            val result = tmdbRepository.fetchPopularTvPage(nextPage)
            result.fold(
                onSuccess = { pageResult ->
                    val stateNow = _tmdbState.value
                    val seenKeys = (stateNow.popularTv + stateNow.tvCatalogExtra)
                        .map { "${it.resolvedMediaType}_${it.id}" }
                        .toHashSet()
                    val uniqueAdditions = pageResult.items.filter { dto ->
                        seenKeys.add("${dto.resolvedMediaType}_${dto.id}")
                    }
                    _tmdbState.value = stateNow.copy(
                        tvPage = pageResult.page,
                        tvTotalPages = pageResult.totalPages,
                        tvCatalogExtra = stateNow.tvCatalogExtra + uniqueAdditions,
                        isLoadingMoreTv = false,
                        tvLoadMoreError = null,
                    )
                },
                onFailure = { error ->
                    _tmdbState.value = _tmdbState.value.copy(
                        isLoadingMoreTv = false,
                        tvLoadMoreError = error.localizedMessage ?: "Failed to load more TV shows.",
                    )
                },
            )
        }
    }

    fun ensureBrowseFeedLoaded(destination: BrowseDestination) {
        val key = destination.feedKey
        val existing = _browseFeedsState.value[key]
        if (existing?.initialized == true || existing?.isLoading == true) return

        val initialState = when (destination) {
            is BrowseDestination.Section -> when (destination.kind) {
                HomeSectionKind.LATEST_MOVIES -> PagedBrowseFeedState(
                    feedKey = key,
                    moviePage = 1,
                    movieTotalPages = 10,
                    tvPage = 0,
                    tvTotalPages = 0,
                    initialized = true,
                )
                HomeSectionKind.LATEST_TV -> PagedBrowseFeedState(
                    feedKey = key,
                    moviePage = 0,
                    movieTotalPages = 0,
                    tvPage = 1,
                    tvTotalPages = _tmdbState.value.tvTotalPages.coerceAtLeast(2),
                    initialized = true,
                )
                HomeSectionKind.POPULAR_MOVIES -> PagedBrowseFeedState(
                    feedKey = key,
                    moviePage = 1,
                    movieTotalPages = _tmdbState.value.moviesTotalPages.coerceAtLeast(2),
                    tvPage = 0,
                    tvTotalPages = 0,
                    initialized = true,
                )
                HomeSectionKind.POPULAR_TV -> PagedBrowseFeedState(
                    feedKey = key,
                    moviePage = 0,
                    movieTotalPages = 0,
                    tvPage = 1,
                    tvTotalPages = _tmdbState.value.tvTotalPages.coerceAtLeast(2),
                    initialized = true,
                )
                HomeSectionKind.TOP_10_MOVIES -> PagedBrowseFeedState(
                    feedKey = key,
                    moviePage = 1,
                    movieTotalPages = 10,
                    tvPage = 0,
                    tvTotalPages = 0,
                    initialized = true,
                )
                HomeSectionKind.TOP_10_TV -> PagedBrowseFeedState(
                    feedKey = key,
                    moviePage = 0,
                    movieTotalPages = 0,
                    tvPage = 1,
                    tvTotalPages = 10,
                    initialized = true,
                )
                HomeSectionKind.LANGUAGE -> {
                    val lang = destination.languageCode ?: _selectedLanguageFilter.value
                    if (lang == _selectedLanguageFilter.value &&
                        (_languageMoviesState.value.isNotEmpty() || _languageTvState.value.isNotEmpty())
                    ) {
                        PagedBrowseFeedState(
                            feedKey = key,
                            extraMovies = _languageMoviesState.value,
                            extraTv = _languageTvState.value,
                            moviePage = 1,
                            movieTotalPages = 10,
                            tvPage = 1,
                            tvTotalPages = 10,
                            initialized = true,
                        )
                    } else {
                        PagedBrowseFeedState(feedKey = key, moviePage = 0, movieTotalPages = 1, tvPage = 0, tvTotalPages = 1)
                    }
                }
                HomeSectionKind.UPCOMING -> PagedBrowseFeedState(
                    feedKey = key,
                    moviePage = 1,
                    movieTotalPages = 10,
                    tvPage = 1,
                    tvTotalPages = 10,
                    initialized = true,
                )
            }
            is BrowseDestination.Platform -> PagedBrowseFeedState(
                feedKey = key,
                moviePage = 1,
                movieTotalPages = 10,
                tvPage = 1,
                tvTotalPages = 10,
                initialized = true,
            )
            is BrowseDestination.Genre -> PagedBrowseFeedState(
                feedKey = key,
                moviePage = 0,
                movieTotalPages = 1,
                tvPage = 0,
                tvTotalPages = if (BrowseGenreMapper.tvGenreIdFor(destination.genreId, destination.genreName) != null) 1 else 0,
            )
            BrowseDestination.Movies -> PagedBrowseFeedState(
                feedKey = key,
                moviePage = 1,
                movieTotalPages = 1,
                tvPage = 0,
                tvTotalPages = 0,
                initialized = true,
            )
            BrowseDestination.Tv -> PagedBrowseFeedState(
                feedKey = key,
                moviePage = 0,
                movieTotalPages = 0,
                tvPage = 1,
                tvTotalPages = 1,
                initialized = true,
            )
            BrowseDestination.Anime -> PagedBrowseFeedState(
                feedKey = key,
                moviePage = 0,
                movieTotalPages = 1,
                tvPage = 0,
                tvTotalPages = 1,
            )
        }

        _browseFeedsState.value = _browseFeedsState.value + (key to initialState)
        if (!initialState.initialized) {
            loadMoreBrowseFeed(destination, mediaTypeFilter = "All")
        }
    }

    fun loadMoreBrowseFeed(
        destination: BrowseDestination,
        mediaTypeFilter: String = "All",
    ) {
        if (!tmdbRepository.isConfigured()) return
        val key = destination.feedKey
        val current = _browseFeedsState.value[key] ?: PagedBrowseFeedState(feedKey = key)
        if (current.isLoading) return

        val wantMovies = mediaTypeFilter != "TV Shows" && current.hasMoreMovies
        val wantTv = mediaTypeFilter != "Movies" && current.hasMoreTv
        if (current.initialized && !wantMovies && !wantTv) return

        _browseFeedsState.value = _browseFeedsState.value + (key to current.copy(isLoading = true, error = null))

        viewModelScope.launch {
            val nextMoviePage = if (current.moviePage == 0) 1 else current.moviePage + 1
            val nextTvPage = if (current.tvPage == 0) 1 else current.tvPage + 1
            val tmdbSnapshot = _tmdbState.value

            var updatedMoviePage = current.moviePage
            var updatedMovieTotal = current.movieTotalPages
            var updatedTvPage = current.tvPage
            var updatedTvTotal = current.tvTotalPages
            val newMovies = mutableListOf<TmdbMediaDto>()
            val newTv = mutableListOf<TmdbMediaDto>()
            var firstError: String? = null

            val seenKeys = buildSeedKeysForDestination(destination, tmdbSnapshot, current)

            coroutineScope {
                val movieDeferred = if (wantMovies || !current.initialized && current.moviePage == 0) {
                    async {
                        when (destination) {
                            is BrowseDestination.Section -> when (destination.kind) {
                                HomeSectionKind.LATEST_MOVIES -> tmdbRepository.fetchLatestMoviesPage(nextMoviePage)
                                HomeSectionKind.POPULAR_MOVIES -> tmdbRepository.fetchTrendingMoviesDayPage(nextMoviePage)
                                HomeSectionKind.TOP_10_MOVIES -> tmdbRepository.fetchTopRatedMoviesPage(nextMoviePage)
                                HomeSectionKind.LANGUAGE -> tmdbRepository.discoverMoviesByLanguagePage(
                                    destination.languageCode ?: _selectedLanguageFilter.value,
                                    nextMoviePage,
                                )
                                HomeSectionKind.UPCOMING -> tmdbRepository.fetchUpcomingMoviesPage(nextMoviePage)
                                HomeSectionKind.LATEST_TV, HomeSectionKind.POPULAR_TV, HomeSectionKind.TOP_10_TV -> null
                            }
                            is BrowseDestination.Platform -> {
                                val providerId = OttPlatform.fromKey(destination.platformKey)?.tmdbProviderId
                                providerId?.let { tmdbRepository.discoverMoviesByProviderPage(it, nextMoviePage) }
                            }
                            is BrowseDestination.Genre -> tmdbRepository.discoverMoviesByGenrePage(destination.genreId, nextMoviePage)
                            BrowseDestination.Anime -> fetchAnimeMoviesPage(nextMoviePage)
                            BrowseDestination.Movies, BrowseDestination.Tv -> null
                        }
                    }
                } else null

                val tvDeferred = if (wantTv || (!current.initialized && current.tvPage == 0 && current.tvTotalPages > 0)) {
                    async {
                        when (destination) {
                            is BrowseDestination.Section -> when (destination.kind) {
                                HomeSectionKind.LATEST_TV -> tmdbRepository.fetchLatestTvPage(nextTvPage)
                                HomeSectionKind.POPULAR_TV -> tmdbRepository.fetchTrendingTvDayPage(nextTvPage)
                                HomeSectionKind.TOP_10_TV -> tmdbRepository.fetchTopRatedTvPage(nextTvPage)
                                HomeSectionKind.LANGUAGE -> tmdbRepository.discoverTvByLanguagePage(
                                    destination.languageCode ?: _selectedLanguageFilter.value,
                                    nextTvPage,
                                )
                                HomeSectionKind.UPCOMING -> tmdbRepository.fetchUpcomingTvPage(nextTvPage)
                                HomeSectionKind.LATEST_MOVIES, HomeSectionKind.POPULAR_MOVIES, HomeSectionKind.TOP_10_MOVIES -> null
                            }
                            is BrowseDestination.Platform -> {
                                val providerId = OttPlatform.fromKey(destination.platformKey)?.tmdbProviderId
                                providerId?.let { tmdbRepository.discoverTvByProviderPage(it, nextTvPage) }
                            }
                            is BrowseDestination.Genre -> {
                                val tvGenreId = BrowseGenreMapper.tvGenreIdFor(destination.genreId, destination.genreName)
                                tvGenreId?.let { tmdbRepository.discoverTvByGenrePage(it, nextTvPage) }
                            }
                            BrowseDestination.Anime -> fetchAnimeTvPage(nextTvPage)
                            BrowseDestination.Movies, BrowseDestination.Tv -> null
                        }
                    }
                } else null

                movieDeferred?.await()?.fold(
                    onSuccess = { pageRes ->
                        updatedMoviePage = pageRes.page
                        updatedMovieTotal = pageRes.totalPages
                        pageRes.items.forEach { dto ->
                            if (seenKeys.add("movie_${dto.id}")) newMovies += dto
                        }
                    },
                    onFailure = { err -> firstError = err.localizedMessage ?: "Failed to load titles." },
                )

                tvDeferred?.await()?.fold(
                    onSuccess = { pageRes ->
                        updatedTvPage = pageRes.page
                        updatedTvTotal = pageRes.totalPages
                        pageRes.items.forEach { dto ->
                            if (seenKeys.add("tv_${dto.id}")) newTv += dto
                        }
                    },
                    onFailure = { err -> if (firstError == null) firstError = err.localizedMessage ?: "Failed to load TV titles." },
                )
            }

            val latest = _browseFeedsState.value[key] ?: current
            _browseFeedsState.value = _browseFeedsState.value + (
                key to latest.copy(
                    extraMovies = latest.extraMovies + newMovies,
                    extraTv = latest.extraTv + newTv,
                    moviePage = updatedMoviePage,
                    movieTotalPages = updatedMovieTotal,
                    tvPage = updatedTvPage,
                    tvTotalPages = updatedTvTotal,
                    isLoading = false,
                    error = if (newMovies.isEmpty() && newTv.isEmpty()) firstError else null,
                    initialized = true,
                )
            )
        }
    }

    private fun buildSeedKeysForDestination(
        destination: BrowseDestination,
        tmdb: TmdbDiscoveryState,
        current: PagedBrowseFeedState,
    ): HashSet<String> {
        val set = HashSet<String>()
        when (destination) {
            is BrowseDestination.Section -> when (destination.kind) {
                HomeSectionKind.LATEST_MOVIES -> tmdb.latestMovies.forEach { set.add("movie_${it.id}") }
                HomeSectionKind.LATEST_TV -> tmdb.latestTv.forEach { set.add("tv_${it.id}") }
                HomeSectionKind.POPULAR_TV -> {
                    tmdb.trendingTv.forEach { set.add("tv_${it.id}") }
                    tmdb.popularTv.forEach { set.add("tv_${it.id}") }
                }
                HomeSectionKind.POPULAR_MOVIES -> {
                    tmdb.trendingMovies.forEach { set.add("movie_${it.id}") }
                    tmdb.popularMovies.forEach { set.add("movie_${it.id}") }
                }
                HomeSectionKind.TOP_10_MOVIES -> {
                    tmdb.topRatedMovies.forEach { set.add("movie_${it.id}") }
                    tmdb.trending.filter { it.resolvedMediaType == "movie" }.forEach { set.add("movie_${it.id}") }
                }
                HomeSectionKind.TOP_10_TV -> {
                    tmdb.topRatedTv.forEach { set.add("tv_${it.id}") }
                    tmdb.popularTv.forEach { set.add("tv_${it.id}") }
                }
                HomeSectionKind.UPCOMING -> {
                    tmdb.upcomingMovies.forEach { set.add("movie_${it.id}") }
                    tmdb.upcomingTv.forEach { set.add("tv_${it.id}") }
                }
                HomeSectionKind.LANGUAGE -> Unit
            }
            is BrowseDestination.Platform -> {
                tmdb.ottMoviesByPlatform[destination.platformKey].orEmpty().forEach { set.add("movie_${it.id}") }
                tmdb.ottTvByPlatform[destination.platformKey].orEmpty().forEach { set.add("tv_${it.id}") }
            }
            is BrowseDestination.Genre -> Unit
            BrowseDestination.Movies -> Unit
            BrowseDestination.Tv -> Unit
            BrowseDestination.Anime -> Unit
        }
        current.extraMovies.forEach { set.add("movie_${it.id}") }
        current.extraTv.forEach { set.add("tv_${it.id}") }
        return set
    }

    private suspend fun fetchAnimeMoviesPage(page: Int): Result<TmdbPagedResult> {
        val jaRes = tmdbRepository.discoverMoviesFilteredPage(
            genreId = AnimeCatalogPolicy.TMDB_ANIMATION_GENRE_ID,
            languageCode = AnimeCatalogPolicy.JAPANESE_LANGUAGE_CODE,
            sortBy = "popularity.desc",
            page = page,
        )
        val jaPage = jaRes.getOrNull()
        val jaItems = jaPage?.items.orEmpty()
        if (!AnimeCatalogPolicy.shouldFetchFallbackPage(jaItems.size, page) && jaPage != null) {
            return Result.success(jaPage)
        }
        val animRes = tmdbRepository.discoverMoviesFilteredPage(
            genreId = AnimeCatalogPolicy.TMDB_ANIMATION_GENRE_ID,
            languageCode = null,
            sortBy = "popularity.desc",
            page = page,
        )
        val animPage = animRes.getOrNull()
        if (jaPage == null && animPage == null) {
            return Result.failure(
                jaRes.exceptionOrNull()
                    ?: animRes.exceptionOrNull()
                    ?: IllegalStateException("Failed to load anime movies.")
            )
        }
        val merged = AnimeCatalogPolicy.mergeAndPrioritizeDtos(
            japaneseItems = jaItems,
            fallbackAnimationItems = animPage?.items.orEmpty(),
        )
        val totalPages = maxOf(jaPage?.totalPages ?: 1, animPage?.totalPages ?: 1, page)
        return Result.success(TmdbPagedResult(page = page, totalPages = totalPages, items = merged))
    }

    private suspend fun fetchAnimeTvPage(page: Int): Result<TmdbPagedResult> {
        val jaRes = tmdbRepository.discoverTvFilteredPage(
            genreId = AnimeCatalogPolicy.TMDB_ANIMATION_GENRE_ID,
            languageCode = AnimeCatalogPolicy.JAPANESE_LANGUAGE_CODE,
            sortBy = "popularity.desc",
            page = page,
        )
        val jaPage = jaRes.getOrNull()
        val jaItems = jaPage?.items.orEmpty()
        if (!AnimeCatalogPolicy.shouldFetchFallbackPage(jaItems.size, page) && jaPage != null) {
            return Result.success(jaPage)
        }
        val animRes = tmdbRepository.discoverTvFilteredPage(
            genreId = AnimeCatalogPolicy.TMDB_ANIMATION_GENRE_ID,
            languageCode = null,
            sortBy = "popularity.desc",
            page = page,
        )
        val animPage = animRes.getOrNull()
        if (jaPage == null && animPage == null) {
            return Result.failure(
                jaRes.exceptionOrNull()
                    ?: animRes.exceptionOrNull()
                    ?: IllegalStateException("Failed to load anime series.")
            )
        }
        val merged = AnimeCatalogPolicy.mergeAndPrioritizeDtos(
            japaneseItems = jaItems,
            fallbackAnimationItems = animPage?.items.orEmpty(),
        )
        val totalPages = maxOf(jaPage?.totalPages ?: 1, animPage?.totalPages ?: 1, page)
        return Result.success(TmdbPagedResult(page = page, totalPages = totalPages, items = merged))
    }

    fun updateSearchQuery(
        query: String,
        immediate: Boolean = false,
        commitToHistory: Boolean = false,
    ) {
        _searchQuery.value = query
        searchDebouncer.cancel()

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _tmdbSearchResults.value = emptyList()
            _searchUiState.value = SearchUiState(
                query = "",
                sortOption = _searchUiState.value.sortOption,
                mediaFilter = _searchUiState.value.mediaFilter,
            )
            return
        }

        if (commitToHistory) {
            recordSearchHistory(query = trimmed)
        }

        val parsed = SmartSearchRanker.parseQuery(trimmed)
        val effectiveYear = _searchUiState.value.yearFilter ?: parsed.yearFilter
        val effectiveMediaFilter = _searchUiState.value.mediaFilter
        val cacheKey = buildSearchCacheKey(parsed.normalized, effectiveMediaFilter, effectiveYear, page = 1)

        if (!tmdbRepository.isConfigured()) {
            _tmdbSearchResults.value = emptyList()
            _searchUiState.value = _searchUiState.value.copy(
                query = query,
                isLoading = false,
                isLoadingMore = false,
                isOffline = false,
                activeChip = null,
                results = emptyList(),
                suggestions = emptyList(),
                error = "Configure TMDB_API_KEY in Secrets to search TMDB.",
                hasSearchedRemote = true,
                spellingSuggestion = computeSpellingSuggestion(trimmed, emptyList()),
            )
            return
        }

        // Instant zero-flicker cache hit
        searchCache.get(cacheKey)?.let { cached ->
            val mediaOnly = cached.items.filter { it.resolvedMediaType in setOf("movie", "tv") }
            _tmdbSearchResults.value = mediaOnly
            _searchUiState.value = _searchUiState.value.copy(
                query = query,
                isLoading = false,
                isLoadingMore = false,
                isOffline = false,
                activeChip = null,
                results = mediaOnly,
                suggestions = cached.items.take(10),
                error = null,
                hasSearchedRemote = true,
                page = cached.page,
                totalPages = cached.totalPages,
                spellingSuggestion = if (mediaOnly.size <= 2) computeSpellingSuggestion(trimmed, mediaOnly) else null,
                isUsingCache = true,
            )
            return
        }

        // Keep previous suggestions/results softly while loading to avoid jarring flicker.
        _searchUiState.value = _searchUiState.value.copy(
            query = query,
            isLoading = true,
            isLoadingMore = false,
            isOffline = false,
            activeChip = null,
            error = null,
            isUsingCache = false,
        )

        searchDebouncer.submit(viewModelScope, immediate = immediate) { _, isLatest ->
            val remoteQuery = parsed.textQuery.ifBlank { trimmed }
            val result = when {
                effectiveMediaFilter == SearchMediaFilter.MOVIES ->
                    tmdbRepository.searchMoviesPage(remoteQuery, page = 1, year = effectiveYear)
                effectiveMediaFilter == SearchMediaFilter.TV ->
                    tmdbRepository.searchTvPage(remoteQuery, page = 1, firstAirDateYear = effectiveYear)
                else ->
                    tmdbRepository.searchMultiPage(remoteQuery, page = 1, includePeople = true)
            }

            if (!isLatest()) return@submit

            result.fold(
                onSuccess = { paged ->
                    var items = paged.items
                    var effectivePaged = paged

                    // Graceful fallback for Bengali-script or Romanized Bangla intent when multi-search returns empty
                    if (items.isEmpty() && parsed.isBanglaIntent) {
                        val bnMovies = tmdbRepository.discoverMoviesFilteredPage(languageCode = "bn", page = 1)
                            .getOrNull()?.items.orEmpty()
                        val bnTv = tmdbRepository.discoverTvFilteredPage(languageCode = "bn", page = 1)
                            .getOrNull()?.items.orEmpty()
                        val bnMerged = (bnMovies + bnTv).distinctBy { "${it.resolvedMediaType}_${it.id}" }
                        if (bnMerged.isNotEmpty()) {
                            items = bnMerged
                            effectivePaged = TmdbPagedResult(page = 1, totalPages = 1, items = bnMerged)
                        }
                    }

                    if (!isLatest()) return@fold

                    searchCache.put(cacheKey, effectivePaged)
                    val mediaOnly = items.filter { it.resolvedMediaType in setOf("movie", "tv") }
                    _tmdbSearchResults.value = mediaOnly
                    _searchUiState.value = _searchUiState.value.copy(
                        query = query,
                        isLoading = false,
                        isLoadingMore = false,
                        isOffline = false,
                        activeChip = null,
                        results = mediaOnly,
                        suggestions = items.take(10),
                        error = null,
                        hasSearchedRemote = true,
                        page = effectivePaged.page,
                        totalPages = effectivePaged.totalPages,
                        spellingSuggestion = if (mediaOnly.size <= 2) {
                            computeSpellingSuggestion(trimmed, mediaOnly)
                        } else {
                            null
                        },
                        isUsingCache = false,
                    )
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    if (!isLatest()) return@fold
                    val offline = isNetworkOfflineError(err)
                    _searchUiState.value = _searchUiState.value.copy(
                        query = query,
                        isLoading = false,
                        isLoadingMore = false,
                        isOffline = offline,
                        error = if (offline) {
                            "You're offline. Showing cached history and trending picks."
                        } else {
                            err.localizedMessage ?: "Search failed. Check your connection and retry."
                        },
                        hasSearchedRemote = true,
                        spellingSuggestion = computeSpellingSuggestion(trimmed, emptyList()),
                    )
                },
            )
        }
    }

    fun searchByQuickChip(chip: PopularSearchChip) {
        searchDebouncer.cancel()
        _searchQuery.value = chip.label
        recordSearchHistory(query = chip.label, resultType = "discover", resultTitle = chip.label)

        val current = _searchUiState.value
        val sortOption = current.sortOption
        val effectiveYear = current.yearFilter
        val effectiveMediaFilter = current.mediaFilter

        if (!tmdbRepository.isConfigured()) {
            _searchUiState.value = current.copy(
                query = chip.label,
                activeChip = chip,
                isLoading = false,
                isLoadingMore = false,
                error = "Configure TMDB_API_KEY in Secrets to browse by genre.",
                hasSearchedRemote = true,
            )
            return
        }

        _searchUiState.value = current.copy(
            query = chip.label,
            activeChip = chip,
            isLoading = true,
            isLoadingMore = false,
            isOffline = false,
            error = null,
            spellingSuggestion = null,
        )

        searchDebouncer.submit(viewModelScope, immediate = true) { _, isLatest ->
            val result = fetchDiscoverChipPage(
                chip = chip,
                mediaFilter = effectiveMediaFilter,
                yearFilter = effectiveYear,
                sortOption = sortOption,
                page = 1,
            )
            if (!isLatest()) return@submit
            result.fold(
                onSuccess = { paged ->
                    val mediaOnly = paged.items.filter { it.resolvedMediaType in setOf("movie", "tv") }
                    _tmdbSearchResults.value = mediaOnly
                    _searchUiState.value = _searchUiState.value.copy(
                        query = chip.label,
                        activeChip = chip,
                        isLoading = false,
                        isLoadingMore = false,
                        isOffline = false,
                        results = mediaOnly,
                        suggestions = emptyList(),
                        error = null,
                        hasSearchedRemote = true,
                        page = paged.page,
                        totalPages = paged.totalPages,
                        spellingSuggestion = null,
                    )
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    if (!isLatest()) return@fold
                    val offline = isNetworkOfflineError(err)
                    _searchUiState.value = _searchUiState.value.copy(
                        query = chip.label,
                        activeChip = chip,
                        isLoading = false,
                        isLoadingMore = false,
                        isOffline = offline,
                        error = if (offline) {
                            "You're offline. Showing cached history and trending picks."
                        } else {
                            err.localizedMessage ?: "Failed to load ${chip.label} titles."
                        },
                        hasSearchedRemote = true,
                    )
                },
            )
        }
    }

    fun loadMoreSearchResults() {
        val current = _searchUiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMorePages) return
        val nextPage = current.page + 1

        _searchUiState.value = current.copy(isLoadingMore = true, error = null)

        viewModelScope.launch {
            val activeChip = current.activeChip
            val parsed = SmartSearchRanker.parseQuery(current.query.trim())
            val effectiveYear = current.yearFilter ?: parsed.yearFilter

            val result = if (activeChip != null) {
                fetchDiscoverChipPage(
                    chip = activeChip,
                    mediaFilter = current.mediaFilter,
                    yearFilter = effectiveYear,
                    sortOption = current.sortOption,
                    page = nextPage,
                )
            } else {
                val remoteQuery = parsed.textQuery.ifBlank { current.query.trim() }
                when (current.mediaFilter) {
                    SearchMediaFilter.MOVIES ->
                        tmdbRepository.searchMoviesPage(remoteQuery, page = nextPage, year = effectiveYear)
                    SearchMediaFilter.TV ->
                        tmdbRepository.searchTvPage(remoteQuery, page = nextPage, firstAirDateYear = effectiveYear)
                    SearchMediaFilter.ALL ->
                        tmdbRepository.searchMultiPage(remoteQuery, page = nextPage, includePeople = false)
                }
            }

            result.fold(
                onSuccess = { paged ->
                    val incoming = paged.items.filter { it.resolvedMediaType in setOf("movie", "tv") }
                    val merged = (current.results + incoming).distinctBy { "${it.resolvedMediaType}_${it.id}" }
                    _tmdbSearchResults.value = merged
                    _searchUiState.value = _searchUiState.value.copy(
                        isLoadingMore = false,
                        results = merged,
                        page = paged.page,
                        totalPages = paged.totalPages,
                        error = null,
                    )
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    val offline = isNetworkOfflineError(err)
                    _searchUiState.value = _searchUiState.value.copy(
                        isLoadingMore = false,
                        isOffline = offline,
                        error = if (offline) "Offline — couldn't load more results." else err.localizedMessage,
                    )
                },
            )
        }
    }

    fun updateSearchMediaFilter(filter: SearchMediaFilter) {
        if (_searchUiState.value.mediaFilter == filter) return
        val chip = _searchUiState.value.activeChip
        _searchUiState.value = _searchUiState.value.copy(mediaFilter = filter)
        if (chip != null) {
            searchByQuickChip(chip)
        } else if (_searchQuery.value.isNotBlank()) {
            updateSearchQuery(_searchQuery.value, immediate = true)
        }
    }

    fun updateSearchSortOption(sort: SearchSortOption) {
        _searchUiState.value = _searchUiState.value.copy(sortOption = sort)
    }

    fun updateSearchYearFilter(year: Int?) {
        val next = if (_searchUiState.value.yearFilter == year) null else year
        val chip = _searchUiState.value.activeChip
        _searchUiState.value = _searchUiState.value.copy(yearFilter = next)
        if (chip != null) {
            searchByQuickChip(chip)
        } else if (_searchQuery.value.isNotBlank()) {
            updateSearchQuery(_searchQuery.value, immediate = true)
        }
    }

    fun clearSearchState() {
        searchDebouncer.cancel()
        _searchQuery.value = ""
        _tmdbSearchResults.value = emptyList()
        _searchUiState.value = SearchUiState()
    }

    fun retrySearch() {
        val activeChip = _searchUiState.value.activeChip
        if (activeChip != null) {
            searchByQuickChip(activeChip)
        } else {
            updateSearchQuery(_searchQuery.value, immediate = true)
        }
    }

    fun recordSearchHistory(
        query: String,
        resultType: String? = null,
        resultTitle: String? = null,
        tmdbId: Long? = null,
    ) {
        if (query.isBlank()) return
        viewModelScope.launch {
            localLibrary.recordSearchHistory(
                query = query,
                resultType = resultType,
                resultTitle = resultTitle,
                tmdbId = tmdbId,
            )
        }
    }

    fun removeSearchHistoryItem(query: String) {
        viewModelScope.launch {
            localLibrary.removeSearchHistoryItem(query)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            localLibrary.clearSearchHistory()
            _actionMessage.value = "Search history cleared"
        }
    }

    private suspend fun fetchDiscoverChipPage(
        chip: PopularSearchChip,
        mediaFilter: SearchMediaFilter,
        yearFilter: Int?,
        sortOption: SearchSortOption,
        page: Int,
    ): Result<TmdbPagedResult> = coroutineScope {
        val movieSort = sortOption.tmdbDiscoverSortBy
        val tvSort = sortOption.tmdbTvDiscoverSortBy()
        val tvGenreId = chip.genreId?.let { BrowseGenreMapper.tvGenreIdFor(it, chip.label) }

        val fetchMovies = mediaFilter != SearchMediaFilter.TV
        val isTrendingChip = chip.id == com.example.search.SearchQuickTagsPolicy.TRENDING_CHIP_ID
        val fetchTv = mediaFilter != SearchMediaFilter.MOVIES && (isTrendingChip || chip.languageCode != null || tvGenreId != null)

        val movieDeferred = if (fetchMovies) {
            async {
                tmdbRepository.discoverMoviesFilteredPage(
                    genreId = chip.genreId,
                    languageCode = chip.languageCode,
                    year = yearFilter,
                    sortBy = movieSort,
                    page = page,
                )
            }
        } else null

        val tvDeferred = if (fetchTv) {
            async {
                tmdbRepository.discoverTvFilteredPage(
                    genreId = tvGenreId,
                    languageCode = chip.languageCode,
                    year = yearFilter,
                    sortBy = tvSort,
                    page = page,
                )
            }
        } else null

        val movieRes = movieDeferred?.await()
        val tvRes = tvDeferred?.await()

        val firstFailure = movieRes?.exceptionOrNull() ?: tvRes?.exceptionOrNull()
        val movies = movieRes?.getOrNull()?.items.orEmpty()
        val tv = tvRes?.getOrNull()?.items.orEmpty()
        if (movies.isEmpty() && tv.isEmpty() && firstFailure != null) {
            return@coroutineScope Result.failure(firstFailure)
        }

        val merged = buildList {
            val maxLen = maxOf(movies.size, tv.size)
            for (i in 0 until maxLen) {
                movies.getOrNull(i)?.let(::add)
                tv.getOrNull(i)?.let(::add)
            }
        }.distinctBy { "${it.resolvedMediaType}_${it.id}" }

        val totalPages = maxOf(
            movieRes?.getOrNull()?.totalPages ?: 1,
            tvRes?.getOrNull()?.totalPages ?: 1,
        ).coerceAtLeast(page)

        Result.success(TmdbPagedResult(page = page, totalPages = totalPages, items = merged))
    }

    private fun buildSearchCacheKey(
        normalizedQuery: String,
        mediaFilter: SearchMediaFilter,
        yearFilter: Int?,
        page: Int,
    ): String = "$normalizedQuery|${mediaFilter.name}|${yearFilter ?: "any"}|$page"

    private fun computeSpellingSuggestion(
        rawQuery: String,
        remoteItems: List<TmdbMediaDto>,
    ): String? {
        val localMovieTitles = (moviesState.value as? UiState.Success)?.data.orEmpty().map { it.title }
        val localTvTitles = (tvSeriesState.value as? UiState.Success)?.data.orEmpty().map { it.title }
        val tmdb = _tmdbState.value
        val candidatePool = buildList {
            addAll(remoteItems.map { it.displayTitle })
            addAll(tmdb.trending.map { it.displayTitle })
            addAll(tmdb.popularMovies.map { it.displayTitle })
            addAll(tmdb.popularTv.map { it.displayTitle })
            addAll(localMovieTitles)
            addAll(localTvTitles)
        }.distinct()
        return SmartSearchRanker.suggestSpelling(rawQuery, candidatePool)
    }

    private fun isNetworkOfflineError(error: Throwable): Boolean {
        val msg = error.message.orEmpty().lowercase()
        return error is UnknownHostException ||
            error is ConnectException ||
            error is SocketTimeoutException ||
            msg.contains("unable to resolve host") ||
            msg.contains("network is unreachable") ||
            msg.contains("failed to connect")
    }

    fun setGenreFilter(genre: String?) {
        _selectedGenreFilter.value = if (_selectedGenreFilter.value == genre) null else genre
    }

    fun observeSeasonsForSeries(seriesId: String): Flow<List<Season>> =
        repository.observePublishedSeasons(seriesId).catch { e ->
            unwrapFirestoreOrThrow(e, "seasons")
            emit(emptyList())
        }

    fun observeEpisodesForSeries(seriesId: String): Flow<List<Episode>> =
        repository.observePublishedEpisodes(seriesId).catch { e ->
            unwrapFirestoreOrThrow(e, "episodes")
            emit(emptyList())
        }

    fun observeWatchLinks(mediaType: String, targetId: String): Flow<List<WatchLink>> =
        repository.observeWatchLinks(mediaType, targetId).catch { e ->
            unwrapFirestoreOrThrow(e, "watch links")
            emit(emptyList())
        }

    fun observeDownloadLinks(mediaType: String, targetId: String): Flow<List<DownloadLink>> =
        repository.observeDownloadLinks(mediaType, targetId).catch { e ->
            unwrapFirestoreOrThrow(e, "download links")
            emit(emptyList())
        }

    suspend fun loadTmdbMovieDetail(tmdbId: Long): TmdbMovieDetailDto? =
        tmdbRepository.fetchMovieDetails(tmdbId).getOrNull()

    suspend fun loadTmdbTvDetail(tmdbId: Long): TmdbTvDetailDto? =
        tmdbRepository.fetchTvDetails(tmdbId).getOrNull()

    suspend fun loadTmdbSeasonDetail(tmdbId: Long, seasonNumber: Int): TmdbSeasonDetailDto? =
        tmdbRepository.fetchSeasonDetails(tmdbId, seasonNumber).getOrNull()

    fun toggleFavorite(
        mediaType: String,
        targetId: String,
        title: String,
        posterUrl: String,
        rating: Double,
    ) {
        val exists = favorites.value.any { it.targetId == targetId }
        viewModelScope.launch {
            localLibrary.toggleFavorite(exists, mediaType, targetId, title, posterUrl, rating)
            _actionMessage.value = if (exists) "Removed from Favorites" else "Added to Favorites"
        }
    }

    fun toggleWatchlist(
        mediaType: String,
        targetId: String,
        title: String,
        posterUrl: String,
        rating: Double,
    ) {
        val exists = watchlist.value.any { it.targetId == targetId }
        viewModelScope.launch {
            localLibrary.toggleWatchlist(exists, mediaType, targetId, title, posterUrl, rating)
            _actionMessage.value = if (exists) "Removed from Watchlist" else "Added to Watchlist"
        }
    }

    fun recordViewed(
        mediaType: String,
        targetId: String,
        title: String,
        posterUrl: String,
        rating: Double,
    ) {
        viewModelScope.launch {
            localLibrary.recordRecentlyViewed(mediaType, targetId, title, posterUrl, rating)
        }
    }

    fun updateNotificationPrefs(
        movies: Boolean,
        series: Boolean,
        episodes: Boolean,
        announcements: Boolean,
        downloadComplete: Boolean = true,
    ) {
        viewModelScope.launch {
            localLibrary.updateNotificationPreferences(movies, series, episodes, announcements, downloadComplete)
            _actionMessage.value = "Notification preferences saved"
        }
    }

    fun updateNewReleaseAlerts(enabled: Boolean) {
        viewModelScope.launch {
            localLibrary.setNewReleaseAlertsEnabled(enabled)
            ReleaseNotificationHelper.syncTopicSubscription(enabled)
            onNewReleaseAlertsSync(enabled)
            _actionMessage.value = if (enabled) {
                "New release alerts enabled"
            } else {
                "New release alerts disabled"
            }
        }
    }

    suspend fun resolveNotificationDeepLink(target: NotificationDeepLinkTarget): Pair<Movie?, TvSeries?> {
        if (target.tmdbId <= 0L) return null to null
        val tmdbSnapshot = _tmdbState.value
        val genreMap = tmdbSnapshot.genres.associate { it.id to it.name }

        return if (target.mediaType == "tv") {
            val fromFirestore = (tvSeriesState.value as? UiState.Success)?.data
                ?.firstOrNull { it.tmdbId == target.tmdbId }
            if (fromFirestore != null) {
                return null to fromFirestore
            }
            val fromCache = (
                tmdbSnapshot.latestTv +
                    tmdbSnapshot.trendingTv +
                    tmdbSnapshot.popularTv +
                    tmdbSnapshot.topRatedTv +
                    tmdbSnapshot.upcomingTv +
                    tmdbSnapshot.tvCatalogExtra
                )
                .firstOrNull { it.id == target.tmdbId }
                ?.let { tmdbDtoToTv(it, genreMap) }
            if (fromCache != null) {
                return null to fromCache
            }
            val detail = loadTmdbTvDetail(target.tmdbId) ?: return null to null
            null to TvSeries(
                id = "tmdb_tv_${detail.id}",
                tmdbId = detail.id,
                title = detail.name.ifBlank { target.title.ifBlank { "Untitled" } },
                overview = detail.overview,
                posterUrl = TmdbImageUrl.posterWithFallback(detail.posterPath, detail.backdropPath).ifBlank { target.posterUrl },
                backdropUrl = TmdbImageUrl.backdrop(detail.backdropPath),
                rating = detail.voteAverage,
                firstAirDate = detail.firstAirDate.orEmpty(),
                genres = detail.genres.map { it.name },
                seasonCount = detail.numberOfSeasons,
                published = true,
                adult = detail.adult,
            )
        } else {
            val fromFirestore = (moviesState.value as? UiState.Success)?.data
                ?.firstOrNull { it.tmdbId == target.tmdbId }
            if (fromFirestore != null) {
                return fromFirestore to null
            }
            val fromCache = (
                tmdbSnapshot.latestMovies +
                    tmdbSnapshot.trendingMovies +
                    tmdbSnapshot.popularMovies +
                    tmdbSnapshot.topRatedMovies +
                    tmdbSnapshot.upcomingMovies +
                    tmdbSnapshot.moviesCatalogExtra
                )
                .firstOrNull { it.id == target.tmdbId }
                ?.let { tmdbDtoToMovie(it, genreMap) }
            if (fromCache != null) {
                return fromCache to null
            }
            val detail = loadTmdbMovieDetail(target.tmdbId) ?: return null to null
            Movie(
                id = "tmdb_${detail.id}",
                tmdbId = detail.id,
                title = detail.title.ifBlank { target.title.ifBlank { "Untitled" } },
                overview = detail.overview,
                posterUrl = TmdbImageUrl.posterWithFallback(detail.posterPath, detail.backdropPath).ifBlank { target.posterUrl },
                backdropUrl = TmdbImageUrl.backdrop(detail.backdropPath),
                rating = detail.voteAverage,
                releaseDate = detail.releaseDate.orEmpty(),
                runtimeMinutes = detail.runtime ?: 0,
                genres = detail.genres.map { it.name },
                published = true,
                adult = detail.adult,
            ) to null
        }
    }

    fun updateNewReleasesNotification(enabled: Boolean) {
        val cur = notificationPrefs.value
        updateNotificationPrefs(
            movies = enabled,
            series = enabled,
            episodes = enabled,
            announcements = cur.notifyAnnouncements,
            downloadComplete = cur.notifyDownloadComplete,
        )
    }

    fun updateDownloadCompleteNotification(enabled: Boolean) {
        val cur = notificationPrefs.value
        updateNotificationPrefs(
            movies = cur.notifyMovies,
            series = cur.notifySeries,
            episodes = cur.notifyEpisodes,
            announcements = cur.notifyAnnouncements,
            downloadComplete = enabled,
        )
    }

    fun updateAutoplayNext(enabled: Boolean) {
        viewModelScope.launch {
            playerSettingsStore.updateAutoplayNext(enabled)
        }
    }

    fun showMessage(message: String) {
        _actionMessage.value = message
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun requestMovieDownload(
        movie: Movie,
        customLinks: List<DownloadLink>,
        providerSettings: ProviderSettings,
        explicitUrl: String? = null,
    ) {
        val effectiveTmdbId = ProviderUrlBuilder.resolveTmdbId(movie.tmdbId, movie.id)
        val streamRipUrl = if (providerSettings.streamrip_enabled) {
            ProviderUrlBuilder.buildStreamRipMovieUrl(effectiveTmdbId, movie.anilistId)
        } else {
            null
        }
        val candidates = buildList {
            if (!explicitUrl.isNullOrBlank()) {
                add(explicitUrl)
            } else {
                if (providerSettings.default_download_provider == "streamrip") {
                    streamRipUrl?.let(::add)
                    customLinks.forEach { add(it.url) }
                } else {
                    customLinks.forEach { add(it.url) }
                    streamRipUrl?.let(::add)
                }
            }
        }
        if (candidates.isEmpty()) {
            _actionMessage.value = "Cannot download movie: No valid TMDB/AniList ID or published download source is available."
            return
        }
        val spec = DownloadRequestSpec(
            id = DownloadValidator.buildDownloadIdForMovie(movie.id),
            mediaType = "movie",
            contentId = movie.id,
            tmdbId = effectiveTmdbId,
            anilistId = movie.anilistId,
            title = movie.title,
            overview = movie.overview,
            posterUrl = movie.posterUrl,
            backdropUrl = movie.backdropUrl,
            providerName = if (explicitUrl != null) "Authorized Mirror" else "StreamRip",
            candidateUrls = candidates,
        )
        launchDownloadProbe(spec)
    }

    fun requestEpisodeDownload(
        series: TvSeries,
        episode: Episode,
        customLinks: List<DownloadLink>,
        providerSettings: ProviderSettings,
        explicitUrl: String? = null,
    ) {
        val effectiveTmdbId = ProviderUrlBuilder.resolveTmdbId(series.tmdbId, series.id)
        val epAnilist = episode.anilistId ?: series.anilistId
        val streamRipUrl = if (providerSettings.streamrip_enabled) {
            ProviderUrlBuilder.buildStreamRipTvEpisodeUrl(
                tmdbId = effectiveTmdbId,
                seasonNumber = episode.seasonNumber,
                episodeNumber = episode.episodeNumber,
                anilistId = epAnilist,
            )
        } else {
            null
        }
        val candidates = buildList {
            if (!explicitUrl.isNullOrBlank()) {
                add(explicitUrl)
            } else {
                if (providerSettings.default_download_provider == "streamrip") {
                    streamRipUrl?.let(::add)
                    customLinks.forEach { add(it.url) }
                } else {
                    customLinks.forEach { add(it.url) }
                    streamRipUrl?.let(::add)
                }
            }
        }
        if (candidates.isEmpty()) {
            _actionMessage.value = "Cannot download episode: No valid TMDB/AniList ID or published download source is available."
            return
        }
        val spec = DownloadRequestSpec(
            id = DownloadValidator.buildDownloadIdForEpisode(series.id, episode.seasonNumber, episode.episodeNumber),
            mediaType = "episode",
            contentId = episode.id,
            tmdbId = effectiveTmdbId,
            anilistId = epAnilist,
            seriesId = series.id,
            seriesTitle = series.title,
            seasonNumber = episode.seasonNumber,
            episodeNumber = episode.episodeNumber,
            title = episode.title,
            overview = episode.overview,
            posterUrl = episode.thumbnailUrl.ifBlank { series.posterUrl },
            backdropUrl = series.backdropUrl,
            providerName = if (explicitUrl != null) "Authorized Mirror" else "StreamRip",
            candidateUrls = candidates,
        )
        launchDownloadProbe(spec)
    }

    private fun launchDownloadProbe(spec: DownloadRequestSpec) {
        viewModelScope.launch {
            _actionMessage.value = "Resolving download source for ${spec.title}..."
            when (val outcome = downloadManager.initiateDownload(spec)) {
                is DownloadStartOutcome.Started -> {
                    _actionMessage.value = "Downloading ${spec.title} inside Cinetra..."
                }

                is DownloadStartOutcome.RequiresInteractiveBrowser -> {
                    _activeResolverRequest.value = PendingStreamRipResolver(
                        spec = spec,
                        pageUrl = outcome.pageUrl,
                        explanation = outcome.reason,
                    )
                }

                is DownloadStartOutcome.Failed -> {
                    _actionMessage.value = outcome.reason
                }
            }
        }
    }

    fun submitCapturedResolverUrl(
        fileUrl: String,
        userAgent: String?,
        cookie: String?,
        referer: String?,
    ) {
        val pending = _activeResolverRequest.value ?: return
        _activeResolverRequest.value = null
        viewModelScope.launch {
            val capturedSpec = pending.spec.copy(
                candidateUrls = listOf(fileUrl),
                userAgent = userAgent,
                cookieHeader = cookie,
                referer = referer,
            )
            when (val outcome = downloadManager.initiateDownload(capturedSpec)) {
                is DownloadStartOutcome.Started -> {
                    _actionMessage.value = "Downloading ${capturedSpec.title} to My Downloads..."
                }

                is DownloadStartOutcome.RequiresInteractiveBrowser -> {
                    _actionMessage.value = "Selected link returned an HTML webpage instead of a direct video file."
                }

                is DownloadStartOutcome.Failed -> {
                    _actionMessage.value = outcome.reason
                }
            }
        }
    }

    fun dismissResolver() {
        _activeResolverRequest.value = null
    }

    fun pauseDownload(id: String) = downloadManager.pauseDownload(id)
    fun resumeDownload(id: String) = downloadManager.resumeDownload(id)
    fun retryDownload(id: String) = downloadManager.retryDownload(id)
    fun cancelDownload(id: String) = downloadManager.cancelDownload(id)
    fun deleteDownload(id: String) {
        downloadManager.deleteCompletedOrAny(id)
        _actionMessage.value = "Removed from My Downloads"
    }

    fun saveOfflinePlaybackPosition(
        downloadId: String,
        positionMs: Long,
        durationMs: Long,
        item: DownloadedMediaEntity,
        explicitSeekToStart: Boolean = false,
        completed: Boolean = false,
    ) {
        viewModelScope.launch {
            downloadsRepository.savePlaybackPosition(
                downloadId = downloadId,
                positionMs = positionMs,
                durationMs = durationMs,
                seriesId = item.seriesId,
                seriesTitle = item.seriesTitle,
                episodeId = item.contentId,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                episodeTitle = item.title,
                explicitSeekToStart = explicitSeekToStart,
                completed = completed,
                allowNaturalCompletion = false,
            )
        }
    }

    fun saveUniversalPlaybackPosition(
        playbackItem: UniversalPlaybackItem,
        positionMs: Long,
        durationMs: Long,
        explicitSeekToStart: Boolean = false,
        completed: Boolean = false,
    ) {
        viewModelScope.launch {
            if (playbackItem.mediaType == "local") {
                localMediaRepository.updatePlaybackProgress(
                    uriString = playbackItem.uri.toString(),
                    positionMs = positionMs,
                    durationMs = durationMs,
                    explicitSeekToStart = explicitSeekToStart,
                    completed = completed,
                    allowNaturalCompletion = false,
                )
            } else {
                downloadsRepository.savePlaybackPosition(
                    downloadId = playbackItem.playbackId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    seriesId = playbackItem.seriesId,
                    seriesTitle = playbackItem.seriesTitle,
                    episodeId = playbackItem.contentId,
                    seasonNumber = playbackItem.seasonNumber,
                    episodeNumber = playbackItem.episodeNumber,
                    episodeTitle = playbackItem.title,
                    explicitSeekToStart = explicitSeekToStart,
                    completed = completed,
                    allowNaturalCompletion = false,
                )
            }
        }
    }

    suspend fun buildPlaybackItemFromDownload(
        entity: DownloadedMediaEntity,
        playlistEntities: List<DownloadedMediaEntity>,
    ): UniversalPlaybackItem {
        val freshEntity = downloadsRepository.getDownload(entity.id) ?: entity
        val autoSubs = if (playerSettings.value.autoDetectSubtitles && freshEntity.localFilePath.isNotBlank()) {
            localMediaRepository.findMatchingExternalSubtitles(
                Uri.fromFile(File(freshEntity.localFilePath)),
                freshEntity.title,
            )
        } else {
            emptyList()
        }

        val mappedPlaylist = playlistEntities.map { ep ->
            val freshEp = downloadsRepository.getDownload(ep.id) ?: ep
            UniversalPlaybackItem(
                playbackId = freshEp.id,
                uri = Uri.fromFile(File(freshEp.localFilePath)),
                title = freshEp.seriesTitle?.takeIf { it.isNotBlank() } ?: freshEp.title,
                subtitle = if (freshEp.mediaType == "episode" && freshEp.seasonNumber != null && freshEp.episodeNumber != null) {
                    "S${freshEp.seasonNumber} • E${freshEp.episodeNumber}: ${freshEp.title}"
                } else {
                    "Downloaded Offline"
                },
                posterUrl = freshEp.posterUrl,
                initialPositionMs = freshEp.lastPositionMs,
                durationMs = freshEp.durationMs,
                isLocalOffline = true,
                mediaType = freshEp.mediaType,
                contentId = freshEp.contentId,
                seriesId = freshEp.seriesId,
                seriesTitle = freshEp.seriesTitle,
                seasonNumber = freshEp.seasonNumber,
                episodeNumber = freshEp.episodeNumber,
                knownMimeType = freshEp.mimeType.takeIf { it.isNotBlank() },
            )
        }

        return UniversalPlaybackItem(
            playbackId = freshEntity.id,
            uri = Uri.fromFile(File(freshEntity.localFilePath)),
            title = freshEntity.seriesTitle?.takeIf { it.isNotBlank() } ?: freshEntity.title,
            subtitle = if (freshEntity.mediaType == "episode" && freshEntity.seasonNumber != null && freshEntity.episodeNumber != null) {
                "S${freshEntity.seasonNumber} • E${freshEntity.episodeNumber}: ${freshEntity.title}"
            } else {
                "Downloaded Offline"
            },
            posterUrl = freshEntity.posterUrl,
            initialPositionMs = freshEntity.lastPositionMs,
            durationMs = freshEntity.durationMs,
            isLocalOffline = true,
            mediaType = freshEntity.mediaType,
            contentId = freshEntity.contentId,
            seriesId = freshEntity.seriesId,
            seriesTitle = freshEntity.seriesTitle,
            seasonNumber = freshEntity.seasonNumber,
            episodeNumber = freshEntity.episodeNumber,
            knownMimeType = freshEntity.mimeType.takeIf { it.isNotBlank() },
            playlist = mappedPlaylist,
            externalSubtitles = autoSubs,
        )
    }

    suspend fun buildPlaybackItemFromLocalVideo(
        video: LocalVideoEntity,
        playlistVideos: List<LocalVideoEntity>,
    ): UniversalPlaybackItem {
        val freshVideo = localMediaRepository.getByUri(video.uriString) ?: video
        val uri = Uri.parse(freshVideo.uriString)
        val autoSubs = if (playerSettings.value.autoDetectSubtitles) {
            localMediaRepository.findMatchingExternalSubtitles(uri, freshVideo.title)
        } else {
            emptyList()
        }
        val mappedPlaylist = playlistVideos.map { v ->
            val freshItem = localMediaRepository.getByUri(v.uriString) ?: v
            UniversalPlaybackItem(
                playbackId = freshItem.uriString,
                uri = Uri.parse(freshItem.uriString),
                title = freshItem.title,
                subtitle = freshItem.folderName,
                initialPositionMs = freshItem.lastPositionMs,
                durationMs = freshItem.durationMs,
                isLocalOffline = true,
                mediaType = "local",
                contentId = freshItem.uriString,
                knownMimeType = freshItem.mimeType.takeIf { it.isNotBlank() },
            )
        }
        return UniversalPlaybackItem(
            playbackId = freshVideo.uriString,
            uri = uri,
            title = freshVideo.title,
            subtitle = freshVideo.folderName,
            initialPositionMs = freshVideo.lastPositionMs,
            durationMs = freshVideo.durationMs,
            isLocalOffline = true,
            mediaType = "local",
            contentId = freshVideo.uriString,
            knownMimeType = freshVideo.mimeType.takeIf { it.isNotBlank() },
            playlist = mappedPlaylist,
            externalSubtitles = autoSubs,
        )
    }

    fun refreshLocalLibrary(silent: Boolean = false) {
        viewModelScope.launch {
            val count = localMediaRepository.refreshAccessibleLibrary()
            if (!silent) {
                _actionMessage.value = "Scanned $count accessible video(s)"
            }
        }
    }

    fun importLocalVideos(uris: List<Uri>) {
        viewModelScope.launch {
            val count = localMediaRepository.importVideoUris(uris)
            if (count > 0) _actionMessage.value = "Imported $count video(s) into Local Library"
        }
    }

    fun importLocalFolder(treeUri: Uri) {
        viewModelScope.launch {
            val count = localMediaRepository.importFolderTree(treeUri)
            _actionMessage.value = "Added folder with $count video(s)"
        }
    }

    fun removeSafFolder(treeUriString: String) {
        viewModelScope.launch {
            localMediaRepository.removeFolderTree(treeUriString)
            _actionMessage.value = "Removed folder from Local Library"
        }
    }

    fun toggleLocalVideoFavorite(uriString: String, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            localMediaRepository.toggleFavorite(uriString, currentlyFavorite)
        }
    }

    fun removeLocalVideo(uriString: String) {
        viewModelScope.launch {
            localMediaRepository.deleteLocalVideoEntry(uriString)
        }
    }

    fun lookupPerFileSubtitleDelay(item: UniversalPlaybackItem): Long {
        val key = com.example.player.PlaybackProgressPolicy.buildItemProgressKey(
            mediaType = item.mediaType,
            playbackId = item.playbackId,
            seriesId = item.seriesId,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
        )
        return com.example.player.PerFileSubtitleDelayPolicy.lookup(perFileSubtitleDelays.value, key)
    }

    fun savePerFileSubtitleDelay(item: UniversalPlaybackItem, delayMs: Long) {
        val key = com.example.player.PlaybackProgressPolicy.buildItemProgressKey(
            mediaType = item.mediaType,
            playbackId = item.playbackId,
            seriesId = item.seriesId,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
        )
        viewModelScope.launch { playerSettingsStore.savePerFileSubtitleDelay(key, delayMs) }
    }

    fun updatePlayerDecoder(pref: DecoderPreference) {
        viewModelScope.launch { playerSettingsStore.updateDecoder(pref) }
    }

    fun updateDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch { playerSettingsStore.updateDefaultSpeed(speed) }
    }

    fun updateLongPressSpeed(speed: Float) {
        viewModelScope.launch { playerSettingsStore.updateLongPressSpeed(speed) }
    }

    fun updateResumePlayback(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateResumePlayback(enabled) }
    }

    fun updateAutoFullscreen(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateAutoFullscreen(enabled) }
    }

    fun updatePlayerOrientation(pref: ScreenOrientationPref) {
        viewModelScope.launch { playerSettingsStore.updateOrientation(pref) }
    }

    fun updateSubtitleStyle(style: SubtitleStyleSettings) {
        viewModelScope.launch { playerSettingsStore.updateSubtitleStyle(style) }
    }

    fun resetSubtitleStyle() {
        viewModelScope.launch { playerSettingsStore.resetSubtitleStyle() }
    }

    fun updateAutoDetectSubtitles(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateAutoDetectSubtitles(enabled) }
    }

    fun updatePreferredAudioLanguage(lang: String) {
        viewModelScope.launch { playerSettingsStore.updatePreferredAudioLanguage(lang) }
    }

    fun updateSafeAudioBoost(percent: Int) {
        viewModelScope.launch { playerSettingsStore.updateSafeAudioBoost(percent) }
    }

    fun setThemeMode(mode: CinetraThemeMode) {
        viewModelScope.launch { themePreferencesStore.updateThemeMode(mode) }
    }

    fun selectAccentPreset(color: androidx.compose.ui.graphics.Color) {
        viewModelScope.launch { themePreferencesStore.updateAccentColor(color, isCustom = false) }
    }

    fun applyCustomAccentColor(color: androidx.compose.ui.graphics.Color) {
        viewModelScope.launch {
            themePreferencesStore.updateAccentColor(color, isCustom = true)
            _actionMessage.value = "Accent color applied"
        }
    }

    fun resetThemeToDefault() {
        viewModelScope.launch {
            themePreferencesStore.resetToDefault()
            _actionMessage.value = "Theme reset to Cinetra Red"
        }
    }

    fun updateDefaultScaleMode(mode: VideoScaleMode) {
        viewModelScope.launch { playerSettingsStore.updateDefaultScaleMode(mode) }
    }

    fun updateDataSaverEnabled(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateDataSaverEnabled(enabled) }
    }

    fun updateAutoplayOnOpen(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateAutoplayOnOpen(enabled) }
    }

    fun updatePipEnabled(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updatePipEnabled(enabled) }
    }

    fun updateBackgroundPlayEnabled(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateBackgroundPlayEnabled(enabled) }
    }

    fun updateMiniPlayerEnabled(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateMiniPlayerEnabled(enabled) }
    }

    fun updateDefaultQuality(quality: DefaultQualityOption) {
        viewModelScope.launch { playerSettingsStore.updateDefaultQuality(quality) }
    }

    fun updateSkipStepSeconds(seconds: Int) {
        viewModelScope.launch { playerSettingsStore.updateSkipStepSeconds(seconds) }
    }

    fun updateDefaultAudioSyncMs(delayMs: Long) {
        viewModelScope.launch { playerSettingsStore.updateDefaultAudioSyncMs(delayMs) }
    }

    fun updateShowTimeLeft(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateShowTimeLeft(enabled) }
    }

    fun updateRotationLockEnabled(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateRotationLockEnabled(enabled) }
    }

    fun updateSubtitlesDefaultEnabled(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateSubtitlesDefaultEnabled(enabled) }
    }

    fun updateGestureBrightness(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateGestureBrightness(enabled) }
    }

    fun updateGestureVolume(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateGestureVolume(enabled) }
    }

    fun updateGestureSwipeSeek(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateGestureSwipeSeek(enabled) }
    }

    fun updateGestureDoubleTapSkip(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateGestureDoubleTapSkip(enabled) }
    }

    fun updateGestureHoldSpeed(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateGestureHoldSpeed(enabled) }
    }

    fun updateGesturePinchZoom(enabled: Boolean) {
        viewModelScope.launch { playerSettingsStore.updateGesturePinchZoom(enabled) }
    }

    fun resetAllPlayerSettings() {
        viewModelScope.launch {
            playerSettingsStore.resetAllToDefaults()
            _actionMessage.value = "Player settings reset to defaults"
        }
    }

    // ---- Downloads & App UI Preferences (v1.8.2) ----

    fun updateCompactChips(enabled: Boolean) {
        viewModelScope.launch { appUiPreferencesStore?.setCompactChipsEnabled(enabled) }
    }

    fun updateTapSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { appUiPreferencesStore?.setTapSoundEnabled(enabled) }
    }

    fun markAppTourCompleted() {
        viewModelScope.launch {
            appUiPreferencesStore?.setAppTourCompleted(true)
            appUiPreferencesStore?.setAppTourSeenV187(true)
        }
    }

    fun markHomeTourSeenV187() {
        viewModelScope.launch { appUiPreferencesStore?.setAppTourSeenV187(true) }
    }

    fun markPlayerTourSeenV187() {
        viewModelScope.launch { appUiPreferencesStore?.setPlayerTourSeenV187(true) }
    }

    fun updateDownloadWithScreenOff(enabled: Boolean) {
        viewModelScope.launch { appUiPreferencesStore?.setDownloadWithScreenOff(enabled) }
    }

    fun selectConnectionsPerFile(option: ConnectionsPerFileOption) {
        viewModelScope.launch {
            appUiPreferencesStore?.setConnectionsPerFile(option)
            downloadManager.applyConnectionsSetting()
        }
    }

    fun selectDownloadLocation(mode: DownloadLocationMode) {
        viewModelScope.launch {
            appUiPreferencesStore?.setDownloadLocationMode(mode)
            _actionMessage.value = "New downloads will save to ${mode.label}"
        }
    }

    fun moveDetailsSection(sectionKey: String, direction: Int) {
        val store = appUiPreferencesStore ?: return
        viewModelScope.launch {
            val order = appUiPrefs.value.detailsLayout.normalizedOrder().toMutableList()
            val idx = order.indexOf(sectionKey)
            val targetIdx = idx + direction
            if (idx in order.indices && targetIdx in order.indices) {
                val item = order.removeAt(idx)
                order.add(targetIdx, item)
                store.saveDetailsSectionOrder(order)
            }
        }
    }

    fun setDetailsSectionVisibility(sectionKey: String, visible: Boolean) {
        viewModelScope.launch {
            appUiPreferencesStore?.setDetailsSectionVisibility(sectionKey, visible)
        }
    }

    fun setDetailsTvDefaultTab(tab: TvDefaultTab) {
        viewModelScope.launch {
            appUiPreferencesStore?.setDetailsTvFirstTab(tab)
        }
    }

    fun setDetailsPosterSize(size: PosterSizePreference) {
        viewModelScope.launch {
            appUiPreferencesStore?.setDetailsPosterSize(size)
        }
    }

    fun resetDetailsLayoutToDefault() {
        viewModelScope.launch {
            appUiPreferencesStore?.resetDetailsLayout()
            _actionMessage.value = "Details page layout reset to default"
        }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            localLibrary.clearRecentlyViewed()
            downloadsRepository.clearAllSeriesHistory()
            _actionMessage.value = "Watch history cleared"
        }
    }

    // ---- Parental Control, Kids Profile, 18+ Restriction & App Lock ----

    fun filterMoviesForSafety(list: List<Movie>): List<Movie> {
        val sec = securityState.value
        return list.filter { ContentSafetyFilter.shouldShowMovie(it, sec.kidsProfileEnabled, sec.restrictAdultEnabled) }
    }

    fun filterTvForSafety(list: List<TvSeries>): List<TvSeries> {
        val sec = securityState.value
        return list.filter { ContentSafetyFilter.shouldShowTv(it, sec.kidsProfileEnabled, sec.restrictAdultEnabled) }
    }

    fun filterDtosForSafety(list: List<TmdbMediaDto>): List<TmdbMediaDto> {
        val sec = securityState.value
        return list.filter { ContentSafetyFilter.shouldShowDto(it, sec.kidsProfileEnabled, sec.restrictAdultEnabled) }
    }

    fun shouldShowAdultBadge(isAdultTitle: Boolean): Boolean {
        val sec = securityState.value
        return ContentSafetyFilter.shouldShowAdultBadge(isAdultTitle, sec.kidsProfileEnabled, sec.restrictAdultEnabled)
    }

    suspend fun enableKidsProfile(newPin: String? = null): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (newPin != null) {
            if (!PinSecurityHelper.isValidFourDigitPin(newPin)) {
                return PinActionResult.Failed("Enter a 4-digit PIN.")
            }
            store.setKidsPin(newPin)
        }
        store.setKidsProfileEnabled(true)
        _actionMessage.value = "Kids Profile enabled"
        return PinActionResult.Success
    }

    suspend fun exitKidsProfileWithPin(candidatePin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        val current = securityState.value
        val cooldown = current.kidsPinAttempts.remainingCooldownSeconds()
        if (cooldown > 0) {
            return PinActionResult.Failed("Too many wrong attempts. Try again in ${cooldown}s.", cooldown)
        }
        val ok = store.verifyScopedPin(SecurityPinScope.KIDS_PROFILE, candidatePin)
        return if (ok) {
            store.setKidsProfileEnabled(false)
            _actionMessage.value = "Kids Profile turned off"
            PinActionResult.Success
        } else {
            val updated = securityStore.stateFlow.first()
            val nextCooldown = updated.kidsPinAttempts.remainingCooldownSeconds()
            PinActionResult.Failed(
                if (nextCooldown > 0) "Too many wrong PINs. Wait ${nextCooldown}s." else "Incorrect Kids Profile PIN.",
                nextCooldown,
            )
        }
    }

    suspend fun changeKidsPin(currentPin: String, newPin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (!PinSecurityHelper.isValidFourDigitPin(newPin)) return PinActionResult.Failed("New PIN must be 4 digits.")
        if (!store.verifyScopedPin(SecurityPinScope.KIDS_PROFILE, currentPin)) {
            return PinActionResult.Failed("Current Kids PIN is incorrect.")
        }
        store.setKidsPin(newPin)
        _actionMessage.value = "Kids Profile PIN updated"
        return PinActionResult.Success
    }

    suspend fun removeKidsPin(currentPin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (!store.verifyScopedPin(SecurityPinScope.KIDS_PROFILE, currentPin)) {
            return PinActionResult.Failed("Incorrect Kids PIN.")
        }
        store.removeKidsPin()
        _actionMessage.value = "Kids Profile PIN removed"
        return PinActionResult.Success
    }

    suspend fun setupAdultRestrictionPin(newPin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (!PinSecurityHelper.isValidFourDigitPin(newPin)) return PinActionResult.Failed("Enter a 4-digit PIN.")
        store.setAdultRestrictionPin(newPin)
        _actionMessage.value = "18+ restriction PIN saved"
        return PinActionResult.Success
    }

    suspend fun setAdultRestrictionWithPin(candidatePin: String?, enabled: Boolean): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        val current = securityState.value
        if (current.hasAdultRestrictionPin) {
            val cooldown = current.adultPinAttempts.remainingCooldownSeconds()
            if (cooldown > 0) {
                return PinActionResult.Failed("Too many attempts. Wait ${cooldown}s.", cooldown)
            }
            if (candidatePin.isNullOrBlank() || !store.verifyScopedPin(SecurityPinScope.ADULT_RESTRICTION, candidatePin)) {
                val updated = store.stateFlow.first()
                val nextCooldown = updated.adultPinAttempts.remainingCooldownSeconds()
                return PinActionResult.Failed(
                    if (nextCooldown > 0) "Too many wrong PINs. Wait ${nextCooldown}s." else "Incorrect 18+ restriction PIN.",
                    nextCooldown,
                )
            }
        }
        store.setRestrictAdultEnabled(enabled)
        _actionMessage.value = if (enabled) "18+ restriction enabled" else "18+ titles allowed (badged 18+)"
        return PinActionResult.Success
    }

    suspend fun setupAppLock(newPin: String): Result<String> {
        val store = securityStore ?: return Result.failure(IllegalStateException("Security unavailable."))
        if (!PinSecurityHelper.isValidFourDigitPin(newPin)) {
            return Result.failure(IllegalArgumentException("PIN must be 4 digits."))
        }
        val recoveryCode = store.setAppLockPin(newPin, enableImmediately = true)
            ?: return Result.failure(IllegalStateException("Failed to save PIN."))
        _actionMessage.value = "App Lock enabled"
        return Result.success(recoveryCode)
    }

    suspend fun disableAppLockWithPin(candidatePin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (!store.verifyScopedPin(SecurityPinScope.APP_LOCK, candidatePin)) {
            val updated = store.stateFlow.first()
            val cd = updated.appLockAttempts.remainingCooldownSeconds()
            return PinActionResult.Failed(
                if (cd > 0) "Too many attempts. Wait ${cd}s." else "Incorrect App Lock PIN.",
                cd,
            )
        }
        store.removeAppLock()
        _isAppLocked.value = false
        _actionMessage.value = "App Lock disabled"
        return PinActionResult.Success
    }

    suspend fun unlockAppWithPin(candidatePin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        val current = securityState.value
        val cd = current.appLockAttempts.remainingCooldownSeconds()
        if (cd > 0) {
            return PinActionResult.Failed("Cooldown active. Try again in ${cd}s.", cd)
        }
        val ok = store.verifyScopedPin(SecurityPinScope.APP_LOCK, candidatePin)
        return if (ok) {
            _isAppLocked.value = false
            PinActionResult.Success
        } else {
            val updated = store.stateFlow.first()
            val nextCd = updated.appLockAttempts.remainingCooldownSeconds()
            PinActionResult.Failed(
                if (nextCd > 0) "Too many wrong PINs. Wait ${nextCd}s." else "Incorrect PIN.",
                nextCd,
            )
        }
    }

    fun unlockAppWithBiometric() {
        _isAppLocked.value = false
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStore?.setAppLockBiometricEnabled(enabled)
        }
    }

    suspend fun recoverAppLockWithCode(code: String): Boolean {
        val store = securityStore ?: return false
        val ok = store.verifyAppLockRecoveryCode(code)
        if (ok) {
            _isAppLocked.value = false
            _actionMessage.value = "App Lock reset with recovery code"
        }
        return ok
    }

    fun emergencyResetLocksSafely() {
        viewModelScope.launch {
            securityStore?.resetAllSecurityLocksSafely()
            _isAppLocked.value = false
            _actionMessage.value = "Security PIN locks reset safely"
        }
    }

    fun recordAppBackgrounded() {
        viewModelScope.launch {
            securityStore?.recordBackgroundedAt(System.currentTimeMillis())
        }
    }

    fun checkAppLockOnForeground() {
        viewModelScope.launch {
            val sec = securityStore?.stateFlow?.first() ?: return@launch
            if (sec.hasAppLockPin && AppLockTimeoutPolicy.shouldLockOnForeground(
                    appLockEnabled = sec.appLockEnabled,
                    lastBackgroundedAtMs = sec.lastBackgroundedAtMs,
                )
            ) {
                _isAppLocked.value = true
            }
        }
    }

    // ---- Private Zone PIN & Catalog ----

    fun setShowPrivateZone(enabled: Boolean) {
        val store = securityStore ?: return
        viewModelScope.launch {
            if (enabled && securityState.value.kidsProfileEnabled) {
                _actionMessage.value = "Turn off Kids Profile before enabling Private Zone"
                return@launch
            }
            store.setShowPrivateZone(enabled)
            _actionMessage.value = if (enabled) "Private Zone visible on Home" else "Private Zone hidden"
            if (enabled) {
                loadPrivateZoneContent()
            } else {
                _privateZoneMovies.value = UiState.Success(emptyList())
            }
        }
    }

    suspend fun setLockPrivateZoneWithPin(candidatePin: String?, enabled: Boolean): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        val current = securityState.value
        if (current.hasPrivateZonePin && !enabled) {
            val cd = current.privateZonePinAttempts.remainingCooldownSeconds()
            if (cd > 0) return PinActionResult.Failed("Too many attempts. Wait ${cd}s.", cd)
            if (candidatePin.isNullOrBlank() || !store.verifyScopedPin(SecurityPinScope.PRIVATE_ZONE, candidatePin)) {
                val updated = store.stateFlow.first()
                val nextCd = updated.privateZonePinAttempts.remainingCooldownSeconds()
                return PinActionResult.Failed(
                    if (nextCd > 0) "Too many wrong PINs. Wait ${nextCd}s." else "Incorrect Private Zone PIN.",
                    nextCd,
                )
            }
        }
        store.setLockPrivateZoneWithPin(enabled)
        _actionMessage.value = if (enabled) "Private Zone PIN lock enabled" else "Private Zone PIN lock disabled"
        return PinActionResult.Success
    }

    suspend fun setupPrivateZonePin(newPin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (!PinSecurityHelper.isValidFourDigitPin(newPin)) return PinActionResult.Failed("Enter a 4-digit PIN.")
        store.setPrivateZonePin(newPin)
        _actionMessage.value = "Private Zone PIN saved"
        return PinActionResult.Success
    }

    suspend fun verifyPrivateZonePin(candidatePin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        val current = securityState.value
        val cd = current.privateZonePinAttempts.remainingCooldownSeconds()
        if (cd > 0) {
            return PinActionResult.Failed("Too many attempts. Wait ${cd}s.", cd)
        }
        val ok = store.verifyScopedPin(SecurityPinScope.PRIVATE_ZONE, candidatePin)
        return if (ok) {
            PinActionResult.Success
        } else {
            val updated = store.stateFlow.first()
            val nextCd = updated.privateZonePinAttempts.remainingCooldownSeconds()
            PinActionResult.Failed(
                if (nextCd > 0) "Too many wrong PINs. Wait ${nextCd}s." else "Incorrect Private Zone PIN.",
                nextCd,
            )
        }
    }

    suspend fun changePrivateZonePin(currentPin: String, newPin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (!PinSecurityHelper.isValidFourDigitPin(newPin)) return PinActionResult.Failed("New PIN must be 4 digits.")
        if (!store.verifyScopedPin(SecurityPinScope.PRIVATE_ZONE, currentPin)) {
            return PinActionResult.Failed("Current Private Zone PIN is incorrect.")
        }
        store.setPrivateZonePin(newPin)
        _actionMessage.value = "Private Zone PIN updated"
        return PinActionResult.Success
    }

    suspend fun removePrivateZonePin(currentPin: String): PinActionResult {
        val store = securityStore ?: return PinActionResult.Failed("Security unavailable.")
        if (!store.verifyScopedPin(SecurityPinScope.PRIVATE_ZONE, currentPin)) {
            return PinActionResult.Failed("Incorrect Private Zone PIN.")
        }
        store.removePrivateZonePin()
        _actionMessage.value = "Private Zone PIN removed"
        return PinActionResult.Success
    }

    fun loadPrivateZoneContent(query: String = "") {
        val sec = securityState.value
        if (!ContentSafetyFilter.isPrivateZoneAvailable(sec.showPrivateZone, sec.kidsProfileEnabled)) {
            _privateZoneMovies.value = UiState.Success(emptyList())
            return
        }
        viewModelScope.launch {
            _privateZoneMovies.value = UiState.Loading
            val fsMovies = (moviesState.value as? UiState.Success)?.data.orEmpty()
                .filter { ContentSafetyFilter.shouldShowInPrivateZoneMovie(it, sec.showPrivateZone, sec.kidsProfileEnabled) }
                .filter { m -> query.isBlank() || m.title.contains(query.trim(), ignoreCase = true) }

            val genreMap = _tmdbState.value.genres.associate { it.id to it.name }
            val remoteList = if (tmdbRepository.isConfigured()) {
                val res = if (query.isBlank()) {
                    tmdbRepository.discoverMoviesFilteredPage(
                        sortBy = "popularity.desc",
                        page = 1,
                        includeAdult = true,
                    )
                } else {
                    tmdbRepository.searchMultiPage(
                        query = query.trim(),
                        page = 1,
                        includePeople = false,
                        includeAdult = true,
                    )
                }
                res.getOrNull()?.items.orEmpty()
                    .filter { it.resolvedMediaType == "movie" }
                    .filter { ContentSafetyFilter.shouldShowInPrivateZoneDto(it, sec.showPrivateZone, sec.kidsProfileEnabled) }
                    .map { tmdbDtoToMovie(it, genreMap) }
            } else {
                emptyList()
            }

            val merged = (fsMovies + remoteList).distinctBy { m ->
                m.tmdbId?.takeIf { it > 0L }?.let { "tmdb_$it" } ?: m.id
            }
            _privateZoneMovies.value = UiState.Success(merged)
        }
    }

    // ---- Home Layout Customize ----

    fun moveHomeSection(sectionKey: String, direction: Int) {
        val store = homeLayoutStore ?: return
        viewModelScope.launch {
            val order = homeLayout.value.sectionOrder.toMutableList()
            val idx = order.indexOf(sectionKey)
            val targetIdx = idx + direction
            if (idx in order.indices && targetIdx in order.indices) {
                val item = order.removeAt(idx)
                order.add(targetIdx, item)
                store.saveSectionOrder(order)
            }
        }
    }

    fun setHomeSectionVisibility(sectionKey: String, visible: Boolean) {
        val store = homeLayoutStore ?: return
        viewModelScope.launch {
            store.setSectionVisibility(sectionKey, visible)
        }
    }

    fun setPosterSizePreference(size: PosterSizePreference) {
        val store = homeLayoutStore ?: return
        viewModelScope.launch {
            store.setPosterSize(size)
        }
    }

    fun resetHomeLayoutToDefault() {
        val store = homeLayoutStore ?: return
        viewModelScope.launch {
            store.resetToDefault()
            _actionMessage.value = "Home layout reset to default"
        }
    }

    // ---- Follow TV Series ----

    fun toggleFollowSeries(
        series: TvSeries,
        lastSeasonNumber: Int = 0,
        lastEpisodeNumber: Int = 0,
        lastEpisodeTitle: String = "",
    ) {
        val store = followedSeriesStore ?: return
        val tmdbId = ProviderUrlBuilder.resolveTmdbId(series.tmdbId, series.id) ?: 0L
        val seriesKey = if (tmdbId > 0L) "tv_$tmdbId" else series.id
        viewModelScope.launch {
            val existing = followedSeries.value.any { it.seriesKey == seriesKey || (tmdbId > 0L && it.tmdbId == tmdbId) }
            if (existing) {
                store.unfollow(seriesKey, tmdbId)
                _actionMessage.value = "Unfollowed ${series.title}"
            } else {
                store.followOrUpdate(
                    FollowedSeriesRecord(
                        seriesKey = seriesKey,
                        tmdbId = tmdbId,
                        firestoreId = series.id,
                        title = series.title,
                        posterUrl = series.posterUrl,
                        followedAtMs = System.currentTimeMillis(),
                        lastKnownSeason = lastSeasonNumber.coerceAtLeast(1),
                        lastKnownEpisode = lastEpisodeNumber.coerceAtLeast(0),
                        lastKnownEpisodeTitle = lastEpisodeTitle,
                        lastCheckedMs = System.currentTimeMillis(),
                    )
                )
                _actionMessage.value = "Following ${series.title} for new episodes"
            }
            val updated = store.getSnapshot()
            onFollowedSeriesSync(updated.isNotEmpty())
        }
    }

    fun unfollowSeries(record: FollowedSeriesRecord) {
        val store = followedSeriesStore ?: return
        viewModelScope.launch {
            store.unfollow(record.seriesKey, record.tmdbId)
            val updated = store.getSnapshot()
            onFollowedSeriesSync(updated.isNotEmpty())
            _actionMessage.value = "Unfollowed ${record.title}"
        }
    }

    // ---- Reviews & Ratings ----

    fun currentReviewAuthorKey(): String {
        val profile = fanProfileState.value
        val uid = profile.googleUid?.takeIf { it.isNotBlank() }
        if (uid != null) return "g_$uid"
        val pid = profile.profileId.takeIf { it.isNotBlank() }
        return pid ?: "device_guest"
    }

    fun observeReviews(tmdbIdKey: String): Flow<List<TitleReview>> =
        reviewsRepository?.observeReviews(tmdbIdKey) ?: kotlinx.coroutines.flow.flowOf(emptyList())

    suspend fun submitReview(
        tmdbIdKey: String,
        mediaType: String,
        displayName: String,
        rating: Int,
        text: String,
    ): Result<Unit> {
        val repo = reviewsRepository ?: return Result.failure(IllegalStateException("Reviews unavailable."))
        return repo.upsertReview(
            tmdbIdKey = tmdbIdKey,
            mediaType = mediaType,
            authorKey = currentReviewAuthorKey(),
            displayName = displayName,
            rating = rating,
            text = text,
        )
    }

    suspend fun deleteOwnReview(tmdbIdKey: String): Result<Unit> {
        val repo = reviewsRepository ?: return Result.failure(IllegalStateException("Reviews unavailable."))
        return repo.deleteOwnReview(
            tmdbIdKey = tmdbIdKey,
            authorKey = currentReviewAuthorKey(),
        )
    }

    // ---- Auto Fan Profile & Google Cinetra Sync ----

    fun ensureAutoFanProfile() {
        val repo = profileAndSyncRepository ?: return
        if (fanProfileEnsureJob?.isActive == true) return
        fanProfileEnsureJob = viewModelScope.launch {
            repo.ensureAutoCreatedProfile(
                watchlistCount = watchlist.value.size,
                historyCount = recentlyViewed.value.size,
                followedCount = followedSeries.value.size,
            )
        }
    }

    fun retryPendingFanProfileRemoteSync() {
        val current = fanProfileState.value
        if (current.profileId.isBlank() || !current.remoteProfileSynced) {
            ensureAutoFanProfile()
        }
    }

    fun acknowledgeFirstFanCard() {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch { repo.acknowledgeFirstFanCardReveal() }
    }

    suspend fun updateFanDisplayName(newName: String): Result<Unit> =
        profileAndSyncRepository?.updateDisplayName(newName)
            ?: Result.failure(IllegalStateException("Profile unavailable."))

    suspend fun regenerateFanPin(): Result<String> =
        profileAndSyncRepository?.regenerateProfilePin()
            ?: Result.failure(IllegalStateException("Profile unavailable."))

    suspend fun changeFanPin(currentPin: String, newPin: String): Result<Unit> =
        profileAndSyncRepository?.changeProfilePin(currentPin, newPin)
            ?: Result.failure(IllegalStateException("Profile unavailable."))

    suspend fun restoreFanProfile(rawId: String, pin: String): Result<LocalFanProfileState> =
        profileAndSyncRepository?.restoreProfileByIdAndPin(rawId, pin)
            ?: Result.failure(IllegalStateException("Profile unavailable."))

    fun refreshFanDevices() {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch { repo.refreshRemoteDevices() }
    }

    fun removeFanDevice(deviceId: String) {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch {
            repo.removeDevice(deviceId)
            _actionMessage.value = "Device removed from Fan Card"
        }
    }

    fun updateCardColor(theme: FanCardColorTheme) {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch {
            repo.updateCardColor(theme).onFailure { err ->
                _actionMessage.value = err.message ?: "Failed to update card color"
            }
        }
    }

    fun updateAvatarId(avatarId: String) {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch {
            repo.updateAvatarId(avatarId).onFailure { err ->
                _actionMessage.value = err.message ?: "Failed to update avatar"
            }
        }
    }

    fun saveCustomAvatarPhoto(sourceUri: Uri) {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch {
            repo.saveLocalAvatarPhoto(sourceUri).onSuccess {
                _actionMessage.value = "Profile photo updated"
            }.onFailure { err ->
                _actionMessage.value = err.message ?: "Could not save photo"
            }
        }
    }

    fun clearCustomAvatarPhoto() {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch {
            repo.clearLocalAvatarPhoto()
            _actionMessage.value = "Custom photo removed"
        }
    }

    fun signInWithGoogle(activityContext: android.content.Context, webClientId: String) {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch {
            _isSyncingCloud.value = true
            try {
                val res = repo.signInWithGoogle(activityContext, webClientId)
                res.onSuccess { label ->
                    _actionMessage.value = "Signed in as $label"
                    syncCloudNowInternal(silent = false)
                }.onFailure { err ->
                    _actionMessage.value = err.message ?: "Google Sign-In failed."
                }
            } finally {
                _isSyncingCloud.value = false
            }
        }
    }

    fun signOutGoogle(activityContext: android.content.Context) {
        val repo = profileAndSyncRepository ?: return
        viewModelScope.launch {
            cloudSyncDebounceJob?.cancel()
            repo.signOutGoogle(activityContext)
            _actionMessage.value = "Signed out of Cinetra Sync"
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch { syncCloudNowInternal(silent = false) }
    }

    private fun scheduleCloudSync() {
        cloudSyncDebounceJob?.cancel()
        cloudSyncDebounceJob = viewModelScope.launch {
            kotlinx.coroutines.delay(CLOUD_SYNC_DEBOUNCE_MS)
            syncCloudNowInternal(silent = true)
        }
    }

    private suspend fun syncCloudNowInternal(silent: Boolean) {
        val repo = profileAndSyncRepository ?: return
        if (_isSyncingCloud.value && !silent) return
        _isSyncingCloud.value = true
        try {
            val layout = homeLayout.value
            val currentTheme = themeState.value
            val localSettings = NonSecuritySyncSettings(
                themeModeName = currentTheme.themeMode.name,
                posterSizeName = layout.posterSize.name,
                hiddenSections = layout.hiddenSections,
                sectionOrder = layout.sectionOrder,
                updatedAtMs = layout.updatedAtMs,
            )
            val result = repo.syncLibraryWithCloud(
                localWatchlist = watchlist.value,
                localHistory = recentlyViewed.value,
                localFollowed = followedSeries.value,
                localSettings = localSettings,
            )
            result.onSuccess { (mergedWatchlist, historyAndFollowed, mergedSettings) ->
                isApplyingCloudSync = true
                try {
                    localLibrary.replaceWatchlist(mergedWatchlist)
                    localLibrary.replaceRecentlyViewed(historyAndFollowed.first)
                    followedSeriesStore?.replaceAll(historyAndFollowed.second)
                    if (mergedSettings.updatedAtMs > layout.updatedAtMs) {
                        homeLayoutStore?.applyCloudSettings(
                            order = mergedSettings.sectionOrder,
                            hiddenSections = mergedSettings.hiddenSections,
                            posterSizeName = mergedSettings.posterSizeName,
                            updatedAtMs = mergedSettings.updatedAtMs,
                        )
                        runCatching { CinetraThemeMode.valueOf(mergedSettings.themeModeName) }
                            .getOrNull()
                            ?.let { themePreferencesStore.updateThemeMode(it) }
                    }
                    repo.updateRemoteSummaryCounts(
                        watchlistCount = mergedWatchlist.size,
                        historyCount = historyAndFollowed.first.size,
                        followedCount = historyAndFollowed.second.size,
                    )
                } finally {
                    isApplyingCloudSync = false
                }
                if (!silent) {
                    _actionMessage.value = "Cinetra Cloud Sync complete"
                }
            }.onFailure { err ->
                if (!silent) {
                    _actionMessage.value = err.message ?: "Cloud sync failed."
                }
            }
        } finally {
            _isSyncingCloud.value = false
        }
    }

    // ---- Local ZIP Browser ----

    suspend fun extractZipEntryForPlayback(
        context: android.content.Context,
        zipUri: Uri,
        entry: ZipVideoEntry,
    ): Result<UniversalPlaybackItem> {
        return ZipArchiveBrowser.extractEntryToPlayableCache(context, zipUri, entry.entryName).map { file ->
            UniversalPlaybackItem(
                playbackId = "zip_${file.absolutePath}",
                uri = Uri.fromFile(file),
                title = entry.displayName.substringBeforeLast('.'),
                subtitle = "Extracted from ZIP Archive",
                isLocalOffline = true,
                mediaType = "local",
                contentId = file.absolutePath,
                knownMimeType = entry.extension.takeIf { it.isNotBlank() }?.let { MediaFormatCatalog.mimeTypeForExtension(it) },
            )
        }
    }

    fun tmdbDtoToMovie(dto: TmdbMediaDto, genreMap: Map<Int, String>): Movie = Movie(
        id = "tmdb_${dto.id}",
        tmdbId = dto.id,
        title = dto.displayTitle,
        overview = dto.overview.orEmpty(),
        posterUrl = TmdbImageUrl.posterWithFallback(dto.posterPath, dto.backdropPath),
        backdropUrl = TmdbImageUrl.backdrop(dto.backdropPath),
        rating = dto.voteAverage,
        releaseDate = dto.displayDate,
        genres = dto.genreIds.mapNotNull { genreMap[it] },
        published = true,
        adult = dto.adult,
    )

    fun tmdbDtoToTv(dto: TmdbMediaDto, genreMap: Map<Int, String>): TvSeries = TvSeries(
        id = "tmdb_tv_${dto.id}",
        tmdbId = dto.id,
        title = dto.displayTitle,
        overview = dto.overview.orEmpty(),
        posterUrl = TmdbImageUrl.posterWithFallback(dto.posterPath, dto.backdropPath),
        backdropUrl = TmdbImageUrl.backdrop(dto.backdropPath),
        rating = dto.voteAverage,
        firstAirDate = dto.displayDate,
        genres = dto.genreIds.mapNotNull { genreMap[it] },
        published = true,
        adult = dto.adult,
    )

    private fun <T> Flow<List<T>>.toUiStateFlow(label: String): StateFlow<UiState<List<T>>> =
        this.map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreOrThrow(error, label)
                val root = firestoreError ?: error
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    private fun unwrapFirestoreOrThrow(error: Throwable, label: String): FirebaseFirestoreException? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Error observing $label", firestoreError ?: error)
        return firestoreError
    }
}
