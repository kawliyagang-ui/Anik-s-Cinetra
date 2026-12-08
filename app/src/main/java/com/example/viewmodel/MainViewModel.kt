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
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UiState
import com.example.theme.AppThemeState
import com.example.theme.ThemePreferencesStore
import com.example.data.CinetraMainRepository
import com.example.data.LocalLibraryStore
import com.example.data.NotificationPreferences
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
import com.example.player.DecoderPreference
import com.example.player.PlaybackEnginePreference
import com.example.player.PlayerSettingsState
import com.example.player.PlayerSettingsStore
import com.example.player.ScreenOrientationPref
import com.example.player.UniversalPlaybackItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class TmdbDiscoveryState(
    val isLoading: Boolean = false,
    val trending: List<TmdbMediaDto> = emptyList(),
    val popularMovies: List<TmdbMediaDto> = emptyList(),
    val latestMovies: List<TmdbMediaDto> = emptyList(),
    val topRatedMovies: List<TmdbMediaDto> = emptyList(),
    val popularTv: List<TmdbMediaDto> = emptyList(),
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
    val error: String? = null,
) {
    val hasMoreMovies: Boolean get() = moviesPage < moviesTotalPages
    val hasMoreTv: Boolean get() = tvPage < tvTotalPages
}

data class PendingStreamRipResolver(
    val spec: DownloadRequestSpec,
    val pageUrl: String,
    val explanation: String,
)

data class AdGateCheckResult(
    val requiresGate: Boolean,
    val smartLinkUrl: String = "",
)

object AdGatePolicy {
    const val UNLOCK_WINDOW_MS: Long = 6 * 60 * 60 * 1000L

    fun evaluate(
        adSmartLink: String,
        adGateEnabled: Boolean,
        unlockUntilMs: Long,
        nowMs: Long,
    ): AdGateCheckResult {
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
) : ViewModel() {

    private companion object {
        const val TAG = "CinetraMainVM"
        const val STOP_TIMEOUT_MS = 5000L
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
            started = SharingStarted.Eagerly,
            initialValue = localLibrary.getAdUnlockUntilSync(),
        )

    val notificationPromptShown: StateFlow<Boolean> = localLibrary.notificationPromptShown
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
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
        val unlockUntil = System.currentTimeMillis() + (6 * 60 * 60 * 1000L) // 6 hours
        inMemoryAdUnlockUntilMs = unlockUntil
        localLibrary.setAdUnlockUntilSync(unlockUntil)
        viewModelScope.launch {
            localLibrary.setAdUnlockUntilMs(unlockUntil)
        }
    }

    /**
     * Single centralized gate check used by every Play and Download entry point.
     * Awaits live Firestore app_settings/global when not yet loaded (with cached fallback),
     * treats a fresh install as locked, and fails safe for the owner on partial parse errors.
     */
    suspend fun checkAdGateForAction(): AdGateCheckResult {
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
                val fetched = withTimeoutOrNull(4_000L) {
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

    private val initialThemeSnapshot: AppThemeState = themePreferencesStore.readInitialSync()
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

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        refreshTmdb()
        downloadManager.recoverInterruptedIfAny()
    }

    fun refreshTmdb() {
        if (!tmdbRepository.isConfigured()) {
            _tmdbState.value = TmdbDiscoveryState(
                isLoading = false,
                error = "Configure TMDB_API_KEY in AI Studio Secrets for live TMDB feeds.",
            )
            return
        }
        viewModelScope.launch {
            _tmdbState.value = _tmdbState.value.copy(
                isLoading = true,
                error = null,
                moviesLoadMoreError = null,
                tvLoadMoreError = null,
            )
            coroutineScope {
                val trendingDeferred = async { tmdbRepository.fetchTrending().getOrElse { emptyList() } }
                val popularMoviesDeferred = async {
                    tmdbRepository.fetchPopularMoviesPage(1).getOrElse { TmdbPagedResult(1, 1, emptyList()) }
                }
                val latestDeferred = async { tmdbRepository.fetchLatestMovies().getOrElse { emptyList() } }
                val topRatedDeferred = async { tmdbRepository.fetchTopRatedMovies().getOrElse { emptyList() } }
                val popularTvDeferred = async {
                    tmdbRepository.fetchPopularTvPage(1).getOrElse { TmdbPagedResult(1, 1, emptyList()) }
                }
                val topTvDeferred = async { tmdbRepository.fetchTopRatedTv().getOrElse { emptyList() } }
                val upMoviesDeferred = async { tmdbRepository.fetchUpcomingMovies().getOrElse { emptyList() } }
                val upTvDeferred = async { tmdbRepository.fetchUpcomingTv().getOrElse { emptyList() } }
                val genresDeferred = async { tmdbRepository.fetchAllGenres().getOrElse { emptyList() } }

                val ottDeferred = OttPlatform.all.map { platform ->
                    async {
                        val moviesRes = async {
                            tmdbRepository.discoverMoviesByProvider(platform.tmdbProviderId).getOrElse { emptyList() }
                        }
                        val tvRes = async {
                            tmdbRepository.discoverTvByProvider(platform.tmdbProviderId).getOrElse { emptyList() }
                        }
                        Triple(platform.key, moviesRes.await(), tvRes.await())
                    }
                }

                val trending = trendingDeferred.await()
                val popularMoviesPage = popularMoviesDeferred.await()
                val latest = latestDeferred.await()
                val topRated = topRatedDeferred.await()
                val popularTvPage = popularTvDeferred.await()
                val topTv = topTvDeferred.await()
                val upMovies = upMoviesDeferred.await()
                val upTv = upTvDeferred.await()
                val genres = genresDeferred.await()
                val ottResults = ottDeferred.awaitAll()

                val ottMoviesMap = ottResults.associate { (key, movies, _) -> key to movies }
                val ottTvMap = ottResults.associate { (key, _, tv) -> key to tv }

                _tmdbState.value = TmdbDiscoveryState(
                    isLoading = false,
                    trending = trending,
                    popularMovies = popularMoviesPage.items,
                    latestMovies = latest,
                    topRatedMovies = topRated,
                    popularTv = popularTvPage.items,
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
                )
            }
            setLanguageFilter(_selectedLanguageFilter.value)
        }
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

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            _tmdbSearchResults.value = emptyList()
            return
        }
        if (tmdbRepository.isConfigured()) {
            viewModelScope.launch {
                _tmdbSearchResults.value = tmdbRepository.search(query).getOrElse { emptyList() }
            }
        }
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
            )
        }
    }

    fun saveUniversalPlaybackPosition(
        playbackItem: UniversalPlaybackItem,
        positionMs: Long,
        durationMs: Long,
    ) {
        viewModelScope.launch {
            if (playbackItem.mediaType == "local") {
                localMediaRepository.updatePlaybackProgress(playbackItem.uri.toString(), positionMs, durationMs)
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
                )
            }
        }
    }

    suspend fun buildPlaybackItemFromDownload(
        entity: DownloadedMediaEntity,
        playlistEntities: List<DownloadedMediaEntity>,
    ): UniversalPlaybackItem {
        val autoSubs = if (playerSettings.value.autoDetectSubtitles && entity.localFilePath.isNotBlank()) {
            localMediaRepository.findMatchingExternalSubtitles(
                Uri.fromFile(File(entity.localFilePath)),
                entity.title,
            )
        } else {
            emptyList()
        }

        val mappedPlaylist = playlistEntities.map { ep ->
            UniversalPlaybackItem(
                playbackId = ep.id,
                uri = Uri.fromFile(File(ep.localFilePath)),
                title = ep.seriesTitle?.takeIf { it.isNotBlank() } ?: ep.title,
                subtitle = if (ep.mediaType == "episode" && ep.seasonNumber != null && ep.episodeNumber != null) {
                    "S${ep.seasonNumber} • E${ep.episodeNumber}: ${ep.title}"
                } else {
                    "Downloaded Offline"
                },
                posterUrl = ep.posterUrl,
                initialPositionMs = ep.lastPositionMs,
                durationMs = ep.durationMs,
                isLocalOffline = true,
                mediaType = ep.mediaType,
                contentId = ep.contentId,
                seriesId = ep.seriesId,
                seriesTitle = ep.seriesTitle,
                seasonNumber = ep.seasonNumber,
                episodeNumber = ep.episodeNumber,
            )
        }

        return UniversalPlaybackItem(
            playbackId = entity.id,
            uri = Uri.fromFile(File(entity.localFilePath)),
            title = entity.seriesTitle?.takeIf { it.isNotBlank() } ?: entity.title,
            subtitle = if (entity.mediaType == "episode" && entity.seasonNumber != null && entity.episodeNumber != null) {
                "S${entity.seasonNumber} • E${entity.episodeNumber}: ${entity.title}"
            } else {
                "Downloaded Offline"
            },
            posterUrl = entity.posterUrl,
            initialPositionMs = entity.lastPositionMs,
            durationMs = entity.durationMs,
            isLocalOffline = true,
            mediaType = entity.mediaType,
            contentId = entity.contentId,
            seriesId = entity.seriesId,
            seriesTitle = entity.seriesTitle,
            seasonNumber = entity.seasonNumber,
            episodeNumber = entity.episodeNumber,
            playlist = mappedPlaylist,
            externalSubtitles = autoSubs,
        )
    }

    suspend fun buildPlaybackItemFromLocalVideo(
        video: LocalVideoEntity,
        playlistVideos: List<LocalVideoEntity>,
    ): UniversalPlaybackItem {
        val uri = Uri.parse(video.uriString)
        val autoSubs = if (playerSettings.value.autoDetectSubtitles) {
            localMediaRepository.findMatchingExternalSubtitles(uri, video.title)
        } else {
            emptyList()
        }
        val mappedPlaylist = playlistVideos.map { v ->
            UniversalPlaybackItem(
                playbackId = v.uriString,
                uri = Uri.parse(v.uriString),
                title = v.title,
                subtitle = v.folderName,
                initialPositionMs = v.lastPositionMs,
                durationMs = v.durationMs,
                isLocalOffline = true,
                mediaType = "local",
                contentId = v.uriString,
            )
        }
        return UniversalPlaybackItem(
            playbackId = video.uriString,
            uri = uri,
            title = video.title,
            subtitle = video.folderName,
            initialPositionMs = video.lastPositionMs,
            durationMs = video.durationMs,
            isLocalOffline = true,
            mediaType = "local",
            contentId = video.uriString,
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

    fun updatePlayerEngine(pref: PlaybackEnginePreference) {
        viewModelScope.launch { playerSettingsStore.updateEngine(pref) }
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

    fun updateSubtitleStyle(sizeSp: Float, colorArgb: Long, bottomFraction: Float) {
        viewModelScope.launch { playerSettingsStore.updateSubtitleStyle(sizeSp, colorArgb, bottomFraction) }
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

    fun tmdbDtoToMovie(dto: TmdbMediaDto, genreMap: Map<Int, String>): Movie = Movie(
        id = "tmdb_${dto.id}",
        tmdbId = dto.id,
        title = dto.displayTitle,
        overview = dto.overview.orEmpty(),
        posterUrl = TmdbImageUrl.poster(dto.posterPath),
        backdropUrl = TmdbImageUrl.backdrop(dto.backdropPath),
        rating = dto.voteAverage,
        releaseDate = dto.displayDate,
        genres = dto.genreIds.mapNotNull { genreMap[it] },
        published = true,
    )

    fun tmdbDtoToTv(dto: TmdbMediaDto, genreMap: Map<Int, String>): TvSeries = TvSeries(
        id = "tmdb_tv_${dto.id}",
        tmdbId = dto.id,
        title = dto.displayTitle,
        overview = dto.overview.orEmpty(),
        posterUrl = TmdbImageUrl.poster(dto.posterPath),
        backdropUrl = TmdbImageUrl.backdrop(dto.backdropPath),
        rating = dto.voteAverage,
        firstAirDate = dto.displayDate,
        genres = dto.genreIds.mapNotNull { genreMap[it] },
        published = true,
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
