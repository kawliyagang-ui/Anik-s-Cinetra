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
import com.cinetra.shared.tmdb.TmdbRepository
import com.cinetra.shared.tmdb.TmdbSeasonDetailDto
import com.cinetra.shared.tmdb.TmdbTvDetailDto
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UiState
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TmdbDiscoveryState(
    val isLoading: Boolean = false,
    val trending: List<TmdbMediaDto> = emptyList(),
    val popularMovies: List<TmdbMediaDto> = emptyList(),
    val latestMovies: List<TmdbMediaDto> = emptyList(),
    val topRatedMovies: List<TmdbMediaDto> = emptyList(),
    val popularTv: List<TmdbMediaDto> = emptyList(),
    val genres: List<TmdbGenreDto> = emptyList(),
    val error: String? = null,
)

data class PendingStreamRipResolver(
    val spec: DownloadRequestSpec,
    val pageUrl: String,
    val explanation: String,
)

class MainViewModel(
    private val repository: CinetraMainRepository,
    private val localLibrary: LocalLibraryStore,
    private val downloadsRepository: DownloadsRepository,
    private val downloadManager: CinetraDownloadManager,
    private val localMediaRepository: LocalMediaRepository,
    private val playerSettingsStore: PlayerSettingsStore,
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

    val appSettings: StateFlow<AppSettings> = repository.observeAppSettings()
        .catch { e ->
            unwrapFirestoreOrThrow(e, "app settings")
            emit(AppSettings())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppSettings())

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

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        refreshTmdb()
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
            _tmdbState.value = _tmdbState.value.copy(isLoading = true, error = null)
            val trending = tmdbRepository.fetchTrending().getOrElse { emptyList() }
            val popular = tmdbRepository.fetchPopularMovies().getOrElse { emptyList() }
            val latest = tmdbRepository.fetchLatestMovies().getOrElse { emptyList() }
            val topRated = tmdbRepository.fetchTopRatedMovies().getOrElse { emptyList() }
            val popularTv = tmdbRepository.fetchPopularTv().getOrElse { emptyList() }
            val genres = tmdbRepository.fetchAllGenres().getOrElse { emptyList() }
            _tmdbState.value = TmdbDiscoveryState(
                isLoading = false,
                trending = trending,
                popularMovies = popular,
                latestMovies = latest,
                topRatedMovies = topRated,
                popularTv = popularTv,
                genres = genres,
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
    ) {
        viewModelScope.launch {
            localLibrary.updateNotificationPreferences(movies, series, episodes, announcements)
            _actionMessage.value = "Notification preferences saved"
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
