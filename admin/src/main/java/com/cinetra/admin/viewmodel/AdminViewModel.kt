package com.cinetra.admin.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cinetra.admin.BuildConfig
import com.cinetra.admin.data.CinetraAdminRepository
import com.cinetra.shared.model.AdminRecord
import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.AppSettings
import com.cinetra.shared.model.Banner
import com.cinetra.shared.model.Category
import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Genre
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.LiveSportsConfig
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.ProviderSettings
import com.cinetra.shared.model.Season
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.UserProfile
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.tmdb.TmdbImageUrl
import com.cinetra.shared.tmdb.TmdbRepository
import com.cinetra.shared.util.M3uParser
import com.cinetra.shared.util.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed interface AdminVerificationState {
    data object Checking : AdminVerificationState
    data class Authorized(val record: AdminRecord) : AdminVerificationState
    data class Unauthorized(val reason: String) : AdminVerificationState
}

class AdminViewModel(
    private val repository: CinetraAdminRepository,
    private val tmdbRepository: TmdbRepository,
    val currentUserId: String,
) : ViewModel() {

    private companion object {
        const val TAG = "CinetraAdminVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private val _verificationState = MutableStateFlow<AdminVerificationState>(AdminVerificationState.Checking)
    val verificationState: StateFlow<AdminVerificationState> = _verificationState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // ==========================================
    // TMDB SEARCH CONTROLLERS
    // ==========================================

    private val movieSearchController = AdminTmdbSearchController(
        scope = viewModelScope,
        searchCall = tmdbRepository::searchMovies,
    )
    val movieSearchState: StateFlow<AdminTmdbSearchUiState> = movieSearchController.state

    private val tvSearchController = AdminTmdbSearchController(
        scope = viewModelScope,
        searchCall = tmdbRepository::searchTv,
    )
    val tvSearchState: StateFlow<AdminTmdbSearchUiState> = tvSearchController.state

    private val _syncEpoch = MutableStateFlow(0)

    // ==========================================
    // REACTIVE CONTENT FLOWS (15s BOUNDED)
    // ==========================================

    val movies: StateFlow<UiState<List<Movie>>> = repository.observeMovies().toState("movies")
    val tvSeries: StateFlow<UiState<List<TvSeries>>> = repository.observeTvSeries().toState("tv_series")
    val seasons: StateFlow<UiState<List<Season>>> = repository.observeSeasons().toState("seasons")
    val episodes: StateFlow<UiState<List<Episode>>> = repository.observeEpisodes().toState("episodes")
    val categories: StateFlow<UiState<List<Category>>> = repository.observeCategories().toState("categories")
    val genres: StateFlow<UiState<List<Genre>>> = repository.observeGenres().toState("genres")
    val banners: StateFlow<UiState<List<Banner>>> = repository.observeBanners().toState("banners")
    val watchLinks: StateFlow<UiState<List<WatchLink>>> = repository.observeWatchLinks().toState("watch_links")
    val downloadLinks: StateFlow<UiState<List<DownloadLink>>> = repository.observeDownloadLinks().toState("download_links")
    val users: StateFlow<UiState<List<UserProfile>>> = repository.observeUsers().toState("users")
    val notifications: StateFlow<UiState<List<AppNotification>>> = repository.observeNotifications().toState("notifications")

    // ==========================================
    // FAN CARD USERS (CLEAN BOUNDED STATE)
    // ==========================================

    private val _fanUsersState = MutableStateFlow<FanUsersUiState>(FanUsersUiState.Loading)
    val fanUsersState: StateFlow<FanUsersUiState> = _fanUsersState.asStateFlow()

    private val _isRefreshingFanCardUsers = MutableStateFlow(false)
    val isRefreshingFanCardUsers: StateFlow<Boolean> = _isRefreshingFanCardUsers.asStateFlow()

    private val _fanCardUsersRefreshError = MutableStateFlow<String?>(null)
    val fanCardUsersRefreshError: StateFlow<String?> = _fanCardUsersRefreshError.asStateFlow()

    private var fanUsersFetchJob: Job? = null

    // Backward-compatible UiState mapping for screens relying on UiState
    val fanCardUsers: StateFlow<UiState<List<AdminFanCardUserItem>>> = _fanUsersState
        .map { state ->
            when (state) {
                FanUsersUiState.Loading -> UiState.Loading
                is FanUsersUiState.Success -> UiState.Success(state.users)
                is FanUsersUiState.Error -> UiState.Error(state.message)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    fun loadFanCardUsers(forceTokenRefresh: Boolean = false) {
        if (verificationState.value !is AdminVerificationState.Authorized) {
            val msg = "Access denied: administrator sign-in required (${CinetraAdminRepository.BOOTSTRAP_ADMIN_EMAIL})."
            _fanUsersState.value = FanUsersUiState.Error(msg, canRetry = false)
            _fanCardUsersRefreshError.value = msg
            return
        }
        if (!forceTokenRefresh && fanUsersFetchJob?.isActive == true) {
            return
        }
        if (forceTokenRefresh) {
            fanUsersFetchJob?.cancel()
        }

        fanUsersFetchJob = viewModelScope.launch {
            if (_fanUsersState.value !is FanUsersUiState.Success) {
                _fanUsersState.value = FanUsersUiState.Loading
            }
            _isRefreshingFanCardUsers.value = true
            _fanCardUsersRefreshError.value = null
            try {
                val result = repository.fetchFanCardUsers(forceTokenRefresh = forceTokenRefresh)
                val resolved = FanCardUsersLogic.resolveLoadResult(result)
                _fanUsersState.value = resolved
                if (resolved is FanUsersUiState.Error) {
                    _fanCardUsersRefreshError.value = resolved.message
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val detail = repository.describeError(e, "Failed to load Fan Card users")
                _fanUsersState.value = FanUsersUiState.Error(detail, canRetry = true)
                _fanCardUsersRefreshError.value = detail
            } finally {
                _isRefreshingFanCardUsers.value = false
            }
        }
    }

    fun refreshFanCardUsers() {
        loadFanCardUsers(forceTokenRefresh = true)
    }

    // ==========================================
    // LIVE SPORTS MANAGER
    // ==========================================

    private val _liveSportsConfigError = MutableStateFlow<String?>(null)
    val liveSportsConfigError: StateFlow<String?> = _liveSportsConfigError.asStateFlow()

    private val _optimisticLiveSportsConfig = MutableStateFlow<LiveSportsConfig?>(null)
    private val _clearedOptimisticConfig = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val liveSportsConfig: StateFlow<LiveSportsConfig?> = combine(verificationState, _syncEpoch) { state, _ -> state }
        .flatMapLatest { state ->
            if (state !is AdminVerificationState.Authorized) {
                flowOf(null)
            } else {
                channelFlow<LiveSportsConfig?> {
                    var received = false
                    val collectorJob = launch {
                        repository.observeLiveSportsConfig()
                            .catch { e ->
                                val fe = unwrapOrThrow(e, "live_sports/config")
                                _liveSportsConfigError.value = repository.describeError(
                                    fe ?: e,
                                    "Unable to read Live Sports status from Firestore.",
                                )
                                send(null)
                            }
                            .collect { snap ->
                                received = true
                                _liveSportsConfigError.value = null
                                if (snap != null) {
                                    _optimisticLiveSportsConfig.value = null
                                    _clearedOptimisticConfig.value = false
                                } else if (_clearedOptimisticConfig.value) {
                                    _optimisticLiveSportsConfig.value = null
                                }
                                send(snap)
                            }
                    }
                    launch {
                        delay(CinetraAdminRepository.DEFAULT_OP_TIMEOUT_MS)
                        if (!received) {
                            _liveSportsConfigError.value =
                                "[TIMEOUT] Loading Live Sports status timed out after 15s. Please tap Retry."
                            collectorJob.cancel()
                            send(null)
                            close()
                        }
                    }
                }
            }
        }
        .combine(_optimisticLiveSportsConfig) { remote, optimistic ->
            optimistic ?: remote
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _liveSportsPublishState = MutableStateFlow<LiveSportsPublishState>(LiveSportsPublishState.Idle)
    val liveSportsPublishState: StateFlow<LiveSportsPublishState> = _liveSportsPublishState.asStateFlow()

    private val _isRemovingLiveSports = MutableStateFlow(false)
    val isRemovingLiveSports: StateFlow<Boolean> = _isRemovingLiveSports.asStateFlow()

    private val _liveSportsRemoveError = MutableStateFlow<String?>(null)
    val liveSportsRemoveError: StateFlow<String?> = _liveSportsRemoveError.asStateFlow()

    private val _parsedLiveSportsChannels = MutableStateFlow<List<LiveSportsChannel>>(emptyList())
    val parsedLiveSportsChannels: StateFlow<List<LiveSportsChannel>> = _parsedLiveSportsChannels.asStateFlow()

    private val _liveSportsSkippedCount = MutableStateFlow(0)
    val liveSportsSkippedCount: StateFlow<Int> = _liveSportsSkippedCount.asStateFlow()

    private val _liveSportsSourceType = MutableStateFlow("file")
    val liveSportsSourceType: StateFlow<String> = _liveSportsSourceType.asStateFlow()

    private val _isParsingLiveSports = MutableStateFlow(false)
    val isParsingLiveSports: StateFlow<Boolean> = _isParsingLiveSports.asStateFlow()

    private val _liveSportsParseError = MutableStateFlow<String?>(null)
    val liveSportsParseError: StateFlow<String?> = _liveSportsParseError.asStateFlow()

    fun parseM3uContent(content: String, sourceType: String) {
        viewModelScope.launch {
            _isParsingLiveSports.value = true
            _liveSportsParseError.value = null
            _liveSportsPublishState.value = LiveSportsPublishState.Idle
            _liveSportsRemoveError.value = null
            try {
                val result = withContext(Dispatchers.Default) {
                    M3uParser.parseWithStats(content)
                }
                _parsedLiveSportsChannels.value = result.channels
                _liveSportsSkippedCount.value = result.skippedEntries
                _liveSportsSourceType.value = if (sourceType.equals("url", ignoreCase = true)) "url" else "file"
                if (result.channels.isEmpty()) {
                    _liveSportsParseError.value = "No valid channels found in M3U content."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _parsedLiveSportsChannels.value = emptyList()
                _liveSportsSkippedCount.value = 0
                _liveSportsParseError.value = "Failed to parse M3U: ${e.localizedMessage ?: "Invalid format"}"
            } finally {
                _isParsingLiveSports.value = false
            }
        }
    }

    fun fetchM3uFromUrl(urlString: String) {
        val trimmed = urlString.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            _liveSportsParseError.value = "Enter a valid http:// or https:// playlist URL."
            return
        }
        viewModelScope.launch {
            _isParsingLiveSports.value = true
            _liveSportsParseError.value = null
            _liveSportsPublishState.value = LiveSportsPublishState.Idle
            _liveSportsRemoveError.value = null
            try {
                val content = withTimeout(CinetraAdminRepository.DEFAULT_OP_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) {
                        val conn = (java.net.URL(trimmed).openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 10_000
                            readTimeout = 12_000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "CinetraAdmin/${BuildConfig.VERSION_NAME}")
                        }
                        try {
                            val code = conn.responseCode
                            if (code !in 200..299) {
                                throw IllegalStateException("Server returned HTTP $code")
                            }
                            conn.inputStream.bufferedReader().use { it.readText() }
                        } finally {
                            conn.disconnect()
                        }
                    }
                }
                val result = withContext(Dispatchers.Default) {
                    M3uParser.parseWithStats(content)
                }
                _parsedLiveSportsChannels.value = result.channels
                _liveSportsSkippedCount.value = result.skippedEntries
                _liveSportsSourceType.value = "url"
                if (result.channels.isEmpty()) {
                    _liveSportsParseError.value = "Playlist fetched, but no valid channels were found."
                }
            } catch (te: TimeoutCancellationException) {
                _parsedLiveSportsChannels.value = emptyList()
                _liveSportsSkippedCount.value = 0
                _liveSportsParseError.value = "[TIMEOUT] Playlist URL fetch timed out after 15s. Please tap Retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _parsedLiveSportsChannels.value = emptyList()
                _liveSportsSkippedCount.value = 0
                _liveSportsParseError.value = "Failed to fetch playlist: ${e.localizedMessage ?: "Network error"}"
            } finally {
                _isParsingLiveSports.value = false
            }
        }
    }

    fun clearLiveSportsPreview() {
        _parsedLiveSportsChannels.value = emptyList()
        _liveSportsSkippedCount.value = 0
        _liveSportsParseError.value = null
        _liveSportsPublishState.value = LiveSportsPublishState.Idle
    }

    fun dismissLiveSportsPublishStatus() {
        if (_liveSportsPublishState.value !is LiveSportsPublishState.Publishing) {
            _liveSportsPublishState.value = LiveSportsPublishState.Idle
        }
    }

    fun publishLiveSports(
        channels: List<LiveSportsChannel>,
        sourceType: String,
    ) {
        if (_liveSportsPublishState.value is LiveSportsPublishState.Publishing || _isRemovingLiveSports.value) {
            return
        }
        if (verificationState.value !is AdminVerificationState.Authorized) {
            val msg = "Access denied: administrator sign-in required (${LiveSportsPublishLogic.BOOTSTRAP_ADMIN_EMAIL})."
            _liveSportsPublishState.value = LiveSportsPublishState.Error(msg, canRetry = false)
            _toastMessage.value = msg
            return
        }
        if (channels.isEmpty()) {
            _liveSportsPublishState.value = LiveSportsPublishState.Error("No valid channels to publish.", canRetry = false)
            return
        }
        val expectedChunks = M3uParser.chunkChannels(channels).size
        viewModelScope.launch {
            val finalState = LiveSportsPublishLogic.runPublishFlow(
                totalChunks = expectedChunks,
                databaseId = repository.databaseId,
                userEmail = repository.currentAdminEmail(),
                onState = { _liveSportsPublishState.value = it },
                execute = { onProgress ->
                    repository.publishLiveSportsPlaylist(
                        channels = channels,
                        sourceType = sourceType,
                        onProgress = onProgress,
                    ).onSuccess { outcome ->
                        _clearedOptimisticConfig.value = false
                        _liveSportsConfigError.value = null
                        _optimisticLiveSportsConfig.value = LiveSportsPublishLogic.buildOptimisticConfig(outcome)
                    }
                },
            )
            when (finalState) {
                is LiveSportsPublishState.Success -> {
                    _toastMessage.value = "Published ${finalState.channelCount} Live Sports channels (${finalState.chunksCount} chunks)!"
                }
                is LiveSportsPublishState.Error -> {
                    _toastMessage.value = finalState.message
                }
                else -> Unit
            }
        }
    }

    fun removeLiveSports() {
        if (_isRemovingLiveSports.value || _liveSportsPublishState.value is LiveSportsPublishState.Publishing) {
            return
        }
        if (verificationState.value !is AdminVerificationState.Authorized) {
            val msg = "Access denied: administrator sign-in required (${LiveSportsPublishLogic.BOOTSTRAP_ADMIN_EMAIL})."
            _liveSportsRemoveError.value = msg
            _toastMessage.value = msg
            return
        }
        viewModelScope.launch {
            _isRemovingLiveSports.value = true
            _liveSportsRemoveError.value = null
            try {
                val result = repository.removeLiveSportsPlaylist()
                result.onSuccess {
                    _clearedOptimisticConfig.value = true
                    _optimisticLiveSportsConfig.value = null
                    _liveSportsConfigError.value = null
                    _liveSportsPublishState.value = LiveSportsPublishState.Idle
                    _parsedLiveSportsChannels.value = emptyList()
                    _liveSportsSkippedCount.value = 0
                    _toastMessage.value = "Live Sports playlist unpublished."
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Failed to remove playlist."
                    _liveSportsRemoveError.value = msg
                    _toastMessage.value = msg
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to remove playlist."
                _liveSportsRemoveError.value = msg
                _toastMessage.value = msg
            } finally {
                _isRemovingLiveSports.value = false
            }
        }
    }

    // ==========================================
    // SETTINGS (BOUNDED + UNSWALLOWED ERRORS)
    // ==========================================

    val appSettingsState: StateFlow<UiState<AppSettings>> =
        repository.observeAppSettings().toSingleBoundedState("app_settings/global")

    val providerSettingsState: StateFlow<UiState<ProviderSettings>> =
        repository.observeProviderSettings().toSingleBoundedState("app_settings/providers")

    val appSettings: StateFlow<AppSettings> = appSettingsState
        .map { (it as? UiState.Success)?.data ?: AppSettings() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppSettings())

    val providerSettings: StateFlow<ProviderSettings> = providerSettingsState
        .map { (it as? UiState.Success)?.data ?: ProviderSettings() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ProviderSettings())

    // ==========================================
    // INITIALIZATION & ADMIN ACCESS
    // ==========================================

    init {
        verifyAccess()
    }

    fun verifyAccess(forceTokenRefresh: Boolean = false) {
        viewModelScope.launch {
            _verificationState.value = AdminVerificationState.Checking
            val res = repository.verifyBackendAdminAccess(forceTokenRefresh = forceTokenRefresh)
            val outcome = res.fold(
                onSuccess = { record -> AdminVerificationState.Authorized(record) },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Permission denied"
                    AdminVerificationState.Unauthorized(msg)
                },
            )
            _verificationState.value = outcome
            when (outcome) {
                is AdminVerificationState.Authorized -> loadFanCardUsers(forceTokenRefresh = false)
                is AdminVerificationState.Unauthorized -> {
                    _fanUsersState.value = FanUsersUiState.Error(outcome.reason, canRetry = true)
                }
                AdminVerificationState.Checking -> Unit
            }
        }
    }

    fun retryAllSync() {
        _syncEpoch.value += 1
        verifyAccess(forceTokenRefresh = true)
    }

    // ==========================================
    // TMDB ACTIONS
    // ==========================================

    fun onMovieSearchQueryChange(query: String) = movieSearchController.onQueryChange(query)
    fun retryMovieSearch() = movieSearchController.retry()
    fun clearMovieSearch() = movieSearchController.clear()

    fun onTvSearchQueryChange(query: String) = tvSearchController.onQueryChange(query)
    fun retryTvSearch() = tvSearchController.retry()
    fun clearTvSearch() = tvSearchController.clear()

    fun importMovieFromTmdb(tmdbId: Long, publishNow: Boolean, onLoaded: (Movie) -> Unit) {
        viewModelScope.launch {
            movieSearchController.setImporting(tmdbId)
            try {
                val res = try {
                    kotlinx.coroutines.withTimeout(15_000L) {
                        tmdbRepository.fetchMovieDetails(tmdbId)
                    }
                } catch (t: kotlinx.coroutines.TimeoutCancellationException) {
                    Result.failure(IllegalStateException("TMDB movie fetch timed out after 15s.", t))
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Result.failure(e)
                }
                res.fold(
                    onSuccess = { detail ->
                        val movie = Movie(
                            tmdbId = detail.id,
                            title = detail.title,
                            overview = detail.overview,
                            posterUrl = TmdbImageUrl.poster(detail.posterPath),
                            backdropUrl = TmdbImageUrl.backdrop(detail.backdropPath),
                            rating = detail.voteAverage,
                            releaseDate = detail.releaseDate.orEmpty(),
                            runtimeMinutes = detail.runtime ?: 0,
                            genres = detail.genres.map { it.name },
                            latest = true,
                            published = publishNow,
                        )
                        onLoaded(movie)
                        _toastMessage.value = "Imported '${movie.title}' from TMDB"
                    },
                    onFailure = { err ->
                        _toastMessage.value = err.localizedMessage ?: "Failed to import TMDB movie"
                    },
                )
            } finally {
                movieSearchController.setImporting(null)
            }
        }
    }

    fun importTvFromTmdb(tmdbId: Long, publishNow: Boolean) {
        viewModelScope.launch {
            tvSearchController.setImporting(tmdbId)
            try {
                val res = try {
                    kotlinx.coroutines.withTimeout(15_000L) {
                        tmdbRepository.fetchTvDetails(tmdbId)
                    }
                } catch (t: kotlinx.coroutines.TimeoutCancellationException) {
                    Result.failure(IllegalStateException("TMDB TV fetch timed out after 15s.", t))
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Result.failure(e)
                }
                res.fold(
                    onSuccess = { detail ->
                        val series = TvSeries(
                            tmdbId = detail.id,
                            title = detail.name,
                            overview = detail.overview,
                            posterUrl = TmdbImageUrl.poster(detail.posterPath),
                            backdropUrl = TmdbImageUrl.backdrop(detail.backdropPath),
                            rating = detail.voteAverage,
                            firstAirDate = detail.firstAirDate.orEmpty(),
                            genres = detail.genres.map { it.name },
                            popular = true,
                            published = publishNow,
                            seasonCount = detail.numberOfSeasons,
                        )
                        val seriesRes = repository.saveTvSeries(series)
                        val seriesId = seriesRes.getOrNull()
                        if (seriesId != null) {
                            detail.seasons.filter { it.seasonNumber > 0 }.take(5).forEach { sSummary ->
                                val seasonId = repository.saveSeason(
                                    Season(
                                        seriesId = seriesId,
                                        seasonNumber = sSummary.seasonNumber,
                                        title = sSummary.name.ifBlank { "Season ${sSummary.seasonNumber}" },
                                        overview = sSummary.overview,
                                        posterUrl = TmdbImageUrl.poster(sSummary.posterPath),
                                        episodeCount = sSummary.episodeCount,
                                        published = publishNow,
                                    )
                                ).getOrNull()
                                if (seasonId != null) {
                                    val seasonDetailsRes = runCatching {
                                        kotlinx.coroutines.withTimeout(15_000L) {
                                            tmdbRepository.fetchSeasonDetails(tmdbId, sSummary.seasonNumber)
                                        }
                                    }.getOrNull()?.getOrNull()
                                    seasonDetailsRes?.episodes?.forEach { ep ->
                                        repository.saveEpisode(
                                            Episode(
                                                seriesId = seriesId,
                                                seasonId = seasonId,
                                                seasonNumber = ep.seasonNumber,
                                                episodeNumber = ep.episodeNumber,
                                                title = ep.name.ifBlank { "Episode ${ep.episodeNumber}" },
                                                overview = ep.overview,
                                                thumbnailUrl = TmdbImageUrl.poster(ep.stillPath),
                                                runtimeMinutes = ep.runtime ?: 0,
                                                airDate = ep.airDate.orEmpty(),
                                                published = publishNow,
                                            )
                                        )
                                    }
                                }
                            }
                            _toastMessage.value = "Imported '${series.title}' with seasons & episodes"
                        } else {
                            _toastMessage.value = seriesRes.exceptionOrNull()?.localizedMessage ?: "Failed saving series"
                        }
                    },
                    onFailure = { err ->
                        _toastMessage.value = err.localizedMessage ?: "Failed to import TMDB TV series"
                    },
                )
            } finally {
                tvSearchController.setImporting(null)
            }
        }
    }

    // ==========================================
    // CONTENT MUTATIONS
    // ==========================================

    fun saveMovie(movie: Movie) = launchAction("Movie saved") { repository.saveMovie(movie) }
    fun toggleMoviePublished(movie: Movie) = launchAction("Updated movie visibility") { repository.toggleMoviePublished(movie) }
    fun toggleMovieFeatured(movie: Movie) = launchAction("Updated featured flag") { repository.toggleMovieFeatured(movie) }
    fun deleteMovie(id: String) = launchAction("Movie deleted") { repository.deleteMovie(id) }

    fun saveTvSeries(series: TvSeries) = launchAction("TV series saved") { repository.saveTvSeries(series) }
    fun toggleTvPublished(series: TvSeries) = launchAction("Updated series visibility") { repository.toggleTvPublished(series) }
    fun deleteTvSeries(id: String) = launchAction("TV series deleted") { repository.deleteTvSeries(id) }

    fun saveSeason(season: Season) = launchAction("Season saved") { repository.saveSeason(season) }
    fun deleteSeason(id: String) = launchAction("Season deleted") { repository.deleteSeason(id) }

    fun saveEpisode(episode: Episode) = launchAction("Episode saved") { repository.saveEpisode(episode) }
    fun deleteEpisode(id: String) = launchAction("Episode deleted") { repository.deleteEpisode(id) }

    fun saveWatchLink(link: WatchLink) = launchAction("Watch link saved") { repository.saveWatchLink(link) }
    fun toggleWatchLinkPublished(link: WatchLink) = launchAction("Watch link updated") { repository.toggleWatchLinkPublished(link) }
    fun deleteWatchLink(id: String) = launchAction("Watch link deleted") { repository.deleteWatchLink(id) }

    fun saveDownloadLink(link: DownloadLink) = launchAction("Download link saved") { repository.saveDownloadLink(link) }
    fun toggleDownloadLinkPublished(link: DownloadLink) = launchAction("Download link updated") { repository.toggleDownloadLinkPublished(link) }
    fun deleteDownloadLink(id: String) = launchAction("Download link deleted") { repository.deleteDownloadLink(id) }

    fun saveBanner(banner: Banner) = launchAction("Banner saved") { repository.saveBanner(banner) }
    fun toggleBannerPublished(banner: Banner) = launchAction("Banner updated") { repository.toggleBannerPublished(banner) }
    fun deleteBanner(id: String) = launchAction("Banner deleted") { repository.deleteBanner(id) }

    fun saveCategory(category: Category) = launchAction("Category saved") { repository.saveCategory(category) }
    fun deleteCategory(id: String) = launchAction("Category deleted") { repository.deleteCategory(id) }

    fun saveGenre(genre: Genre) = launchAction("Genre saved") { repository.saveGenre(genre) }
    fun deleteGenre(id: String) = launchAction("Genre deleted") { repository.deleteGenre(id) }

    fun setUserStatus(userId: String, status: String) = launchAction("User status set to $status") {
        repository.setUserStatus(userId, status)
    }

    fun publishNotification(notification: AppNotification) = launchAction("Notification published") {
        repository.publishNotification(notification)
    }
    fun deleteNotification(id: String) = launchAction("Notification deleted") { repository.deleteNotification(id) }

    fun saveAppSettings(settings: AppSettings) = launchAction("Settings saved") {
        repository.saveAppSettings(settings)
    }

    fun saveProviderSettings(settings: ProviderSettings) = launchAction("Provider settings synced") {
        repository.saveProviderSettings(settings)
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    private fun launchAction(successMsg: String, block: suspend () -> Result<*>) {
        viewModelScope.launch {
            val res = block()
            _toastMessage.value = if (res.isSuccess) {
                successMsg
            } else {
                val err = res.exceptionOrNull()
                if (err != null) repository.describeError(err, "Operation failed") else "Operation failed"
            }
        }
    }

    private fun <T> Flow<List<T>>.toState(label: String): StateFlow<UiState<List<T>>> =
        toSingleBoundedState(label)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> Flow<T>.toSingleBoundedState(label: String): StateFlow<UiState<T>> {
        val sourceFlow = this
        return _syncEpoch
            .flatMapLatest {
                channelFlow<UiState<T>> {
                    send(UiState.Loading)
                    var received = false
                    val collectorJob = launch {
                        sourceFlow
                            .catch { e ->
                                val fe = unwrapOrThrow(e, label)
                                send(UiState.Error(repository.describeError(fe ?: e, "Failed to load $label")))
                            }
                            .collect { item ->
                                received = true
                                send(UiState.Success(item))
                            }
                    }
                    launch {
                        delay(CinetraAdminRepository.DEFAULT_OP_TIMEOUT_MS)
                        if (!received) {
                            val msg = "[TIMEOUT] Loading $label timed out after 15s. Please tap Retry."
                            Log.e(TAG, msg)
                            collectorJob.cancel()
                            send(UiState.Error(msg))
                            close()
                        }
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
    }

    private fun unwrapOrThrow(error: Throwable, label: String): FirebaseFirestoreException? {
        val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fe == null && error is CancellationException) throw error
        Log.w(TAG, "Error observing $label", fe ?: error)
        return fe
    }
}
