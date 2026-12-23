package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.model.PosterSizePreference
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.tmdb.TmdbImageUrl
import com.cinetra.shared.tmdb.TmdbSeasonDetailDto
import com.cinetra.shared.tmdb.TmdbTvDetailDto
import com.cinetra.shared.ui.BrandedPosterPlaceholder
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UiState
import com.cinetra.shared.util.UrlValidator
import com.example.data.TvDefaultTab
import com.example.data.downloads.DownloadStatus
import com.example.data.downloads.DownloadValidator
import com.example.data.downloads.DownloadedMediaEntity
import com.example.player.MediaFormatCatalog
import com.example.player.UniversalPlaybackItem
import com.example.viewmodel.AdGateLaunchPolicy
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.WatchNowDecision
import java.io.File
import java.util.Locale

data class ActivePlayerRequest(
    val title: String,
    val subtitle: String,
    val embedUrl: String,
    val episodes: List<Episode> = emptyList(),
    val currentEpisodeId: String? = null,
    val seriesTmdbId: Long? = null,
    val seriesAnilistId: Long? = null,
    val serverOptions: List<PlaybackServerOption> = emptyList(),
    val activeServerIndex: Int = 0,
    val mediaType: String = "movie",
    val contentId: String = "",
    val seriesId: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val posterUrl: String = "",
    val tmdbId: Long? = null,
    val anilistId: Long? = null,
)

internal fun isLikelyDirectStreamUrl(url: String, embedMode: Boolean): Boolean {
    if (!embedMode) return true
    val lower = url.lowercase(Locale.US).substringBefore('?').substringBefore('#')
    return lower.endsWith(".mp4") ||
        lower.endsWith(".mkv") ||
        lower.endsWith(".m3u8") ||
        lower.endsWith(".mpd") ||
        lower.endsWith(".webm")
}

internal fun buildPlaybackServerOptions(
    watchLinks: List<WatchLink>,
    fallbackVidRiftUrl: String? = null,
): List<PlaybackServerOption> {
    val mapped = watchLinks
        .filter { UrlValidator.isValidHttpsUrl(it.url) }
        .sortedWith(compareBy<WatchLink> { !isLikelyDirectStreamUrl(it.url, it.embedMode) }.thenBy { it.label })
        .mapIndexed { idx, link ->
            PlaybackServerOption(
                id = link.id.ifBlank { "srv_$idx" },
                label = link.label.ifBlank { "Server ${idx + 1}" },
                provider = link.provider,
                quality = link.quality,
                url = link.url,
                embedMode = link.embedMode && !isLikelyDirectStreamUrl(link.url, link.embedMode),
            )
        }
        .toMutableList()
    if (!fallbackVidRiftUrl.isNullOrBlank() && mapped.none { it.url == fallbackVidRiftUrl }) {
        mapped.add(
            PlaybackServerOption(
                id = "vidrift_default",
                label = if (mapped.isEmpty()) "VidRift HD" else "Server ${mapped.size + 1} (VidRift)",
                provider = "VidRift",
                quality = "HD",
                url = fallbackVidRiftUrl,
                embedMode = true,
            )
        )
    }
    return mapped
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieDetailScreen(
    movie: Movie,
    viewModel: MainViewModel,
    onOpenPlayer: (ActivePlayerRequest) -> Unit,
    onPlayOffline: (DownloadedMediaEntity, List<DownloadedMediaEntity>) -> Unit,
    onBack: () -> Unit,
    onRequireAdGate: (() -> Unit) -> Unit = { it() },
    onOpenUniversalPlayer: (UniversalPlaybackItem) -> Unit = {},
    onOpenMovie: (Movie) -> Unit = {},
) {
    val fullscreenController = rememberInlineFullscreenController()
    BackHandler {
        if (fullscreenController.isFullscreen) {
            fullscreenController.hideCustomView(notifyWebKit = true)
        } else {
            onBack()
        }
    }
    val context = LocalContext.current
    val palette = CinetraTheme.palette
    val accentContainer = CinetraColorMath.solidAccentContainer(palette)
    val accentContent = CinetraColorMath.solidAccentContent(palette)

    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val providerSettings by viewModel.providerSettings.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val appUiPrefs by viewModel.appUiPrefs.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tmdbState by viewModel.tmdbState.collectAsStateWithLifecycle()
    val watchLinks by viewModel.observeWatchLinks("movie", movie.id).collectAsStateWithLifecycle(emptyList())
    val downloadLinks by viewModel.observeDownloadLinks("movie", movie.id).collectAsStateWithLifecycle(emptyList())

    val detailsLayout = appUiPrefs.detailsLayout
    val (heroPosterW, heroPosterH) = remember(detailsLayout.posterSize) { detailsPosterDimensions(detailsLayout.posterSize) }
    val movieDownloadId = remember(movie.id) { DownloadValidator.buildDownloadIdForMovie(movie.id) }
    val localDownload = remember(allDownloads, movieDownloadId) { allDownloads.find { it.id == movieDownloadId } }

    var enrichedMovie by remember(movie.id) { mutableStateOf(movie) }
    var movieLanguageCode by remember(movie.id) { mutableStateOf<String?>(null) }
    var activeServerIndex by remember(movie.id) { mutableIntStateOf(0) }
    var synopsisExpanded by remember(movie.id) { mutableStateOf(false) }
    var showCustomWatchSheet by remember { mutableStateOf(false) }
    var showCustomDownloadSheet by remember { mutableStateOf(false) }
    val movieListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pauseMoviePreviewForScroll by remember {
        androidx.compose.runtime.derivedStateOf {
            movieListState.firstVisibleItemIndex > 0 || movieListState.firstVisibleItemScrollOffset > 360
        }
    }

    val tmdbLanguageById = remember(tmdbState) {
        buildMap {
            (tmdbState.trendingMovies + tmdbState.latestMovies + tmdbState.popularMovies + tmdbState.topRatedMovies + tmdbState.upcomingMovies)
                .forEach { dto ->
                    val code = dto.originalLanguage?.trim().orEmpty()
                    if (code.isNotEmpty()) put("tmdb_${dto.id}", code)
                }
        }
    }

    LaunchedEffect(movie.id) {
        viewModel.recordViewed("movie", movie.id, movie.title, movie.posterUrl, movie.rating)
        val tmdbId = ProviderUrlBuilder.resolveTmdbId(movie.tmdbId, movie.id)
        if (tmdbId != null) {
            movieLanguageCode = tmdbLanguageById["tmdb_$tmdbId"]
            viewModel.loadTmdbMovieDetail(tmdbId)?.let { detail ->
                movieLanguageCode = detail.originalLanguage?.takeIf { it.isNotBlank() } ?: movieLanguageCode
                enrichedMovie = movie.copy(
                    tmdbId = movie.tmdbId ?: tmdbId,
                    overview = movie.overview.ifBlank { detail.overview },
                    runtimeMinutes = if (movie.runtimeMinutes > 0) movie.runtimeMinutes else (detail.runtime ?: 0),
                    releaseDate = movie.releaseDate.ifBlank { detail.releaseDate.orEmpty() },
                    genres = movie.genres.ifEmpty { detail.genres.map { it.name } },
                    posterUrl = movie.posterUrl.ifBlank { TmdbImageUrl.poster(detail.posterPath) },
                    backdropUrl = movie.backdropUrl.ifBlank { TmdbImageUrl.backdrop(detail.backdropPath) },
                )
            }
        }
    }

    val effectiveTmdbId = ProviderUrlBuilder.resolveTmdbId(enrichedMovie.tmdbId, enrichedMovie.id)
    val effectiveAnilistId = enrichedMovie.anilistId
    val canWatchNow = providerSettings.watch_now_enabled && providerSettings.movies_enabled && enrichedMovie.streamEnabled
    val canDownload = providerSettings.download_enabled && providerSettings.movies_enabled && enrichedMovie.downloadEnabled
    val isFav = favorites.any { it.targetId == movie.id }
    val isInMyList = watchlist.any { it.targetId == movie.id }
    val readyMovieDownload = localDownload?.takeIf { it.isCompletedPlayable && File(it.localFilePath).exists() }
    val isMovieOfflineReady = readyMovieDownload != null
    val primaryQualityBadge = remember(watchLinks, downloadLinks) {
        DetailsRedesignLogic.resolvePrimaryQualityBadge(watchLinks, downloadLinks)
    }
    val yearLabel = remember(enrichedMovie.releaseDate) { DetailsRedesignLogic.resolveYearLabel(enrichedMovie.releaseDate) }
    val cleanedGenres = remember(enrichedMovie.genres) { DetailsRedesignLogic.cleanGenres(enrichedMovie.genres) }
    val metaTokens = remember(yearLabel, enrichedMovie.runtimeMinutes, movieLanguageCode) {
        DetailsRedesignLogic.buildMetaTokens(
            year = yearLabel,
            runtimeMinutes = enrichedMovie.runtimeMinutes,
            languageCode = movieLanguageCode,
        )
    }

    val fallbackVidRiftUrl = remember(effectiveTmdbId, effectiveAnilistId, providerSettings.vidrift_enabled) {
        if (providerSettings.vidrift_enabled) {
            ProviderUrlBuilder.buildVidRiftMovieUrl(effectiveTmdbId, effectiveAnilistId)
        } else null
    }
    val serverOptions = remember(watchLinks, fallbackVidRiftUrl) {
        buildPlaybackServerOptions(watchLinks, fallbackVidRiftUrl)
    }
    val detailsServerOptions = remember(watchLinks, fallbackVidRiftUrl) {
        DetailsRedesignLogic.buildDetailsServerOptions(watchLinks, fallbackVidRiftUrl)
    }
    val activeTopSource = remember(canWatchNow, detailsServerOptions, activeServerIndex) {
        if (!canWatchNow) null else DetailsRedesignLogic.resolveTopPlayerSource(detailsServerOptions, activeServerIndex)
    }

    val moreLikeThisMovies = remember(moviesState, tmdbState, enrichedMovie.id, enrichedMovie.genres, securityState, tmdbLanguageById) {
        val genreMap = tmdbState.genres.associate { it.id to it.name }
        val pool = (
            (moviesState as? UiState.Success)?.data.orEmpty() +
                tmdbState.popularMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) }
            ).distinctBy { it.id }
        val safePool = viewModel.filterMoviesForSafety(pool)
        DetailsRedesignLogic.buildSimilarMovieItems(
            currentMovieId = enrichedMovie.id,
            currentGenres = enrichedMovie.genres,
            candidates = safePool,
            languageByMovieId = tmdbLanguageById,
            qualityByMovieId = emptyMap(),
            shouldShowAdultBadge = { viewModel.shouldShowAdultBadge(it) },
            limit = 10,
        )
    }

    fun launchWatchNow() {
        val preferVidRift = providerSettings.default_streaming_provider == "vidrift" && providerSettings.vidrift_enabled
        val hasAnilist = effectiveAnilistId != null && effectiveAnilistId > 0L
        when (
            val decision = AdGateLaunchPolicy.resolveMovieWatchNow(
                preferVidRift = preferVidRift,
                vidriftEnabled = providerSettings.vidrift_enabled,
                vidriftUrl = fallbackVidRiftUrl,
                hasAnilistId = hasAnilist,
                customWatchLinksCount = watchLinks.size,
            )
        ) {
            is WatchNowDecision.OpenEmbed -> {
                onOpenPlayer(
                    ActivePlayerRequest(
                        title = enrichedMovie.title,
                        subtitle = if (decision.isAnime) "Anime Stream" else "VidRift HD Stream",
                        embedUrl = decision.embedUrl,
                        serverOptions = serverOptions,
                        activeServerIndex = activeServerIndex.coerceIn(0, (serverOptions.size - 1).coerceAtLeast(0)),
                        mediaType = "movie",
                        contentId = enrichedMovie.id,
                        posterUrl = enrichedMovie.posterUrl,
                        tmdbId = effectiveTmdbId,
                        anilistId = effectiveAnilistId,
                    )
                )
            }
            WatchNowDecision.OpenCustomSheet -> showCustomWatchSheet = true
            is WatchNowDecision.ShowUnavailable -> viewModel.showMessage(decision.message)
        }
    }

    fun launchDownload() {
        if (readyMovieDownload != null) {
            onPlayOffline(readyMovieDownload, listOf(readyMovieDownload))
            return
        }
        viewModel.requestMovieDownload(
            movie = enrichedMovie,
            customLinks = downloadLinks,
            providerSettings = providerSettings,
        )
    }

    fun shareMovie() {
        val text = DetailsRedesignLogic.buildShareText(
            title = enrichedMovie.title,
            year = yearLabel,
            isSeries = false,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share ${enrichedMovie.title}")) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .navigationBarsPadding(),
        ) {
            // 1) TALLER EMBED-ONLY TOP PLAYER (no custom overlays inside player)
            InlineTopPlayerArea(
                playbackKey = "movie_${enrichedMovie.id}_${activeTopSource?.id ?: "none"}_${activeTopSource?.url?.hashCode() ?: 0}",
                title = enrichedMovie.title,
                backdropUrl = enrichedMovie.backdropUrl,
                posterUrl = enrichedMovie.posterUrl,
                activeSource = activeTopSource,
                pauseForScroll = pauseMoviePreviewForScroll && !fullscreenController.isFullscreen,
                isFullscreenActive = fullscreenController.isFullscreen,
                initialPositionMs = localDownload?.lastPositionMs ?: 0L,
                onDirectProgressSave = { posMs, durMs ->
                    activeTopSource?.let { src ->
                        val parsedUri = runCatching { Uri.parse(src.url) }.getOrNull() ?: return@let
                        viewModel.saveUniversalPlaybackPosition(
                            playbackItem = UniversalPlaybackItem(
                                playbackId = "stream_movie_${enrichedMovie.id}",
                                uri = parsedUri,
                                title = enrichedMovie.title,
                                subtitle = src.label,
                                posterUrl = enrichedMovie.posterUrl,
                                isLocalOffline = false,
                                mediaType = "movie",
                                contentId = enrichedMovie.id,
                            ),
                            positionMs = posMs,
                            durationMs = durMs,
                        )
                    }
                },
                onEmbedAutoplayStarted = { src ->
                    viewModel.recordEmbedWatch(
                        mediaType = "movie",
                        contentId = enrichedMovie.id,
                        seriesId = null,
                        tmdbId = effectiveTmdbId,
                        anilistId = effectiveAnilistId,
                        title = enrichedMovie.title,
                        subtitle = src.label,
                        posterUrl = enrichedMovie.posterUrl,
                        seasonNumber = null,
                        episodeNumber = null,
                        embedUrl = src.url,
                    )
                },
                onShowCustomView = fullscreenController::showCustomView,
                onHideCustomView = { fullscreenController.hideCustomView(notifyWebKit = false) },
            )

        // External Server Selector row (outside/below player — default Server 1 embed, Admin links if present)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("movie_top_server_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.textPrimary,
                )
            }
            if (canWatchNow && detailsServerOptions.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(detailsServerOptions, key = { idx, opt -> "${opt.id}_$idx" }) { idx, option ->
                        GlassChip(
                            selected = idx == activeServerIndex.coerceIn(0, (detailsServerOptions.size - 1).coerceAtLeast(0)),
                            onClick = {
                                if (activeServerIndex != idx) {
                                    android.util.Log.i("CinetraInlinePlayer", "Switched movie inline server (embedMode=${option.embedMode}, index=$idx)")
                                    activeServerIndex = idx
                                }
                            },
                            label = option.label,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("movie_server_chip_$idx"),
                        )
                    }
                    if (watchLinks.size > 1) {
                        item(key = "movie_more_servers") {
                            GlassChip(
                                selected = false,
                                onClick = { showCustomWatchSheet = true },
                                label = "All (${watchLinks.size})",
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            state = movieListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            // 2) POSTER + TITLE + RATING / YEAR / LANGUAGE + GOLD GENRE CHIPS
            item(key = "movie_info_header") {
                DetailsMetadataHeader(
                    title = enrichedMovie.title,
                    posterUrl = enrichedMovie.posterUrl,
                    rating = enrichedMovie.rating,
                    metaTokens = metaTokens,
                    qualityBadge = primaryQualityBadge,
                    isAdultBadge = viewModel.shouldShowAdultBadge(enrichedMovie.adult),
                    genres = cleanedGenres,
                    posterWidthDp = heroPosterW,
                    posterHeightDp = heroPosterH,
                )
            }

            // 3) WATCH NOW (GOLD) + MY LIST / DOWNLOAD / SHARE
            item(key = "movie_primary_actions") {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (readyMovieDownload != null) {
                        Button(
                            onClick = { onPlayOffline(readyMovieDownload, listOf(readyMovieDownload)) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.emerald),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("movie_play_offline_button"),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PLAY OFFLINE", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    Button(
                        onClick = {
                            if (canWatchNow) launchWatchNow()
                            else viewModel.showMessage("Streaming is currently unavailable for this title.")
                        },
                        enabled = canWatchNow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentContainer,
                            contentColor = accentContent,
                            disabledContainerColor = palette.surfaceVariant,
                            disabledContentColor = palette.textMuted,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("movie_watch_button"),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (canWatchNow) "Watch Now" else "Watch Now Unavailable",
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DetailsActionButton(
                            icon = if (isInMyList) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            label = if (isInMyList) "In My List" else "My List",
                            contentDescription = if (isInMyList) "Remove from My List" else "Add to My List",
                            highlighted = isInMyList,
                            onClick = {
                                viewModel.toggleWatchlist("movie", movie.id, enrichedMovie.title, enrichedMovie.posterUrl, enrichedMovie.rating)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("movie_my_list_button"),
                        )
                        DetailsActionButton(
                            icon = Icons.Default.Download,
                            label = when {
                                isMovieOfflineReady -> "Downloaded"
                                !canDownload -> "Unavailable"
                                else -> "Download"
                            },
                            contentDescription = if (canDownload) "Download movie" else "Download disabled for this title",
                            enabled = canDownload || isMovieOfflineReady,
                            highlighted = isMovieOfflineReady,
                            onClick = { onRequireAdGate { launchDownload() } },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("movie_download_button"),
                        )
                        DetailsActionButton(
                            icon = Icons.Default.Share,
                            label = "Share",
                            contentDescription = "Share ${enrichedMovie.title}",
                            onClick = { shareMovie() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("movie_share_button"),
                        )
                    }

                    if (!canDownload && !isMovieOfflineReady) {
                        Text(
                            text = "Download disabled for this title.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassButton(
                            onClick = {
                                viewModel.toggleFavorite("movie", movie.id, enrichedMovie.title, enrichedMovie.posterUrl, enrichedMovie.rating)
                            },
                            accentGlow = false,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("movie_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                                tint = if (isFav) palette.accentBright else palette.textPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isFav) "Favorited" else "Favorite", color = palette.textPrimary, maxLines = 1)
                        }
                        if (downloadLinks.isNotEmpty() && canDownload) {
                            GlassButton(
                                onClick = { showCustomDownloadSheet = true },
                                accentGlow = false,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text("Mirrors (${downloadLinks.size})", color = palette.textPrimary, maxLines = 1)
                            }
                        }
                    }

                    if (localDownload != null && !isMovieOfflineReady) {
                        InlineDownloadProgressCard(
                            entity = localDownload,
                            onPause = { viewModel.pauseDownload(localDownload.id) },
                            onResume = { onRequireAdGate { viewModel.resumeDownload(localDownload.id) } },
                            onRetry = { onRequireAdGate { viewModel.retryDownload(localDownload.id) } },
                            onCancel = { viewModel.cancelDownload(localDownload.id) },
                        )
                    }
                }
            }

            // Server chips moved directly under the top player (outside player area)

            // 4) SYNOPSIS / OVERVIEW (expandable)
            item(key = "movie_synopsis") {
                SynopsisSection(
                    title = "Synopsis",
                    overview = enrichedMovie.overview,
                    expanded = synopsisExpanded,
                    onToggleExpanded = { synopsisExpanded = !synopsisExpanded },
                )
            }

            item(key = "movie_bangla_summary") {
                BanglaSummarySection(
                    mediaType = "movie",
                    tmdbId = (effectiveTmdbId ?: 0L).toInt(),
                    title = enrichedMovie.title,
                    year = enrichedMovie.releaseDate.take(4),
                    genres = enrichedMovie.genres.joinToString(", "),
                    overview = enrichedMovie.overview,
                    providerSettings = providerSettings,
                )
            }

            // 5) MORE LIKE THIS (literal heading, horizontal poster cards with quality + language badges)
            if (moreLikeThisMovies.isNotEmpty()) {
                item(key = "movie_more_like_this") {
                    MoreLikeThisRow(
                        items = moreLikeThisMovies,
                        onItemClick = { item -> item.movie?.let(onOpenMovie) },
                    )
                }
            }

            // Reviews (preserved)
            item(key = "movie_reviews") {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    MediaReviewsSection(
                        tmdbIdKey = effectiveTmdbId?.toString() ?: movie.id,
                        mediaType = "movie",
                        viewModel = viewModel,
                    )
                }
            }
        }
        }
        InlineFullscreenOverlay(controller = fullscreenController)
    }

    if (showCustomWatchSheet) {
        WatchLinksSheet(
            title = enrichedMovie.title,
            links = watchLinks,
            onDismiss = { showCustomWatchSheet = false },
            onOpenUrl = { url, embed ->
                showCustomWatchSheet = false
                if (!embed || isLikelyDirectStreamUrl(url, embed)) {
                    val idx = serverOptions.indexOfFirst { it.url == url }.coerceAtLeast(0)
                    onRequireAdGate {
                        onOpenUniversalPlayer(
                            UniversalPlaybackItem(
                                playbackId = "stream_movie_${movie.id}",
                                uri = Uri.parse(url),
                                title = enrichedMovie.title,
                                subtitle = serverOptions.getOrNull(idx)?.label ?: "Direct Stream",
                                posterUrl = enrichedMovie.posterUrl,
                                isLocalOffline = false,
                                mediaType = "movie",
                                contentId = movie.id,
                                knownMimeType = MediaFormatCatalog.extractExtension(url)?.let { MediaFormatCatalog.mimeTypeForExtension(it) },
                                serverOptions = serverOptions,
                                activeServerIndex = idx,
                            )
                        )
                    }
                } else {
                    val embedIdx = serverOptions.indexOfFirst { it.url == url }.coerceAtLeast(0)
                    onOpenPlayer(
                        ActivePlayerRequest(
                            title = enrichedMovie.title,
                            subtitle = serverOptions.getOrNull(embedIdx)?.label ?: "Authorized Server",
                            embedUrl = url,
                            serverOptions = serverOptions,
                            activeServerIndex = embedIdx,
                            mediaType = "movie",
                            contentId = enrichedMovie.id,
                            posterUrl = enrichedMovie.posterUrl,
                            tmdbId = effectiveTmdbId,
                            anilistId = effectiveAnilistId,
                        )
                    )
                }
            },
        )
    }

    if (showCustomDownloadSheet) {
        DownloadLinksSheet(
            title = enrichedMovie.title,
            links = downloadLinks,
            onDismiss = { showCustomDownloadSheet = false },
            onDownloadUrl = { url ->
                showCustomDownloadSheet = false
                onRequireAdGate {
                    viewModel.requestMovieDownload(
                        movie = enrichedMovie,
                        customLinks = downloadLinks,
                        providerSettings = providerSettings,
                        explicitUrl = url,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvSeriesDetailScreen(
    series: TvSeries,
    viewModel: MainViewModel,
    onOpenPlayer: (ActivePlayerRequest) -> Unit,
    onPlayOffline: (DownloadedMediaEntity, List<DownloadedMediaEntity>) -> Unit,
    onBack: () -> Unit,
    onRequireAdGate: (() -> Unit) -> Unit = { it() },
    onOpenUniversalPlayer: (UniversalPlaybackItem) -> Unit = {},
    onOpenTv: (TvSeries) -> Unit = {},
) {
    val fullscreenController = rememberInlineFullscreenController()
    BackHandler {
        if (fullscreenController.isFullscreen) {
            fullscreenController.hideCustomView(notifyWebKit = true)
        } else {
            onBack()
        }
    }
    val context = LocalContext.current
    val palette = CinetraTheme.palette
    val accentContainer = CinetraColorMath.solidAccentContainer(palette)
    val accentContent = CinetraColorMath.solidAccentContent(palette)

    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val followedSeries by viewModel.followedSeries.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val appUiPrefs by viewModel.appUiPrefs.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val tmdbState by viewModel.tmdbState.collectAsStateWithLifecycle()
    val providerSettings by viewModel.providerSettings.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val seriesHistory by viewModel.seriesWatchHistory.collectAsStateWithLifecycle()
    val firestoreSeasons by viewModel.observeSeasonsForSeries(series.id).collectAsStateWithLifecycle(emptyList())
    val firestoreEpisodes by viewModel.observeEpisodesForSeries(series.id).collectAsStateWithLifecycle(emptyList())

    val detailsLayout = appUiPrefs.detailsLayout
    val (heroPosterW, heroPosterH) = remember(detailsLayout.posterSize) { detailsPosterDimensions(detailsLayout.posterSize) }
    var selectedFocusTab by remember(series.id, detailsLayout.defaultTvFirstTab) { mutableStateOf(detailsLayout.defaultTvFirstTab) }
    var tmdbDetail by remember(series.id) { mutableStateOf<TmdbTvDetailDto?>(null) }
    var tmdbSeasonDetail by remember(series.id) { mutableStateOf<TmdbSeasonDetailDto?>(null) }
    var selectedSeasonNumber by remember(series.id) { mutableIntStateOf(1) }
    var explicitEpisodeId by remember(series.id) { mutableStateOf<String?>(null) }
    var activeServerIndex by remember(series.id) { mutableIntStateOf(0) }
    var synopsisExpanded by remember(series.id) { mutableStateOf(false) }
    var watchTargetEpisode by remember { mutableStateOf<Episode?>(null) }
    var downloadTargetEpisode by remember { mutableStateOf<Episode?>(null) }
    val tvListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pauseTvPreviewForScroll by remember {
        androidx.compose.runtime.derivedStateOf {
            tvListState.firstVisibleItemIndex > 0 || tvListState.firstVisibleItemScrollOffset > 360
        }
    }

    val seriesCompletedDownloads = remember(allDownloads, series.id) {
        allDownloads
            .filter { it.seriesId == series.id && it.isCompletedPlayable && File(it.localFilePath).exists() }
            .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
    }
    val lastWatchedHistory = remember(seriesHistory, series.id) { seriesHistory.find { it.seriesId == series.id } }
    val effectiveTmdbId = ProviderUrlBuilder.resolveTmdbId(series.tmdbId, series.id)

    val tmdbTvLanguageById = remember(tmdbState) {
        buildMap {
            (tmdbState.trendingTv + tmdbState.popularTv + tmdbState.upcomingTv).forEach { dto ->
                val code = dto.originalLanguage?.trim().orEmpty()
                if (code.isNotEmpty()) put("tmdb_tv_${dto.id}", code)
            }
        }
    }
    var seriesLanguageCode by remember(series.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(series.id) {
        viewModel.recordViewed("tv", series.id, series.title, series.posterUrl, series.rating)
        effectiveTmdbId?.let { tmdbId ->
            seriesLanguageCode = tmdbTvLanguageById["tmdb_tv_$tmdbId"]
            tmdbDetail = viewModel.loadTmdbTvDetail(tmdbId)?.also { detail ->
                seriesLanguageCode = detail.originalLanguage?.takeIf { it.isNotBlank() } ?: seriesLanguageCode
            }
        }
    }

    LaunchedEffect(series.id, selectedSeasonNumber, tmdbDetail) {
        effectiveTmdbId?.let { tmdbId ->
            tmdbSeasonDetail = viewModel.loadTmdbSeasonDetail(tmdbId, selectedSeasonNumber)
        }
    }

    val seasonNumbers = remember(firestoreSeasons, tmdbDetail) {
        val localNums = firestoreSeasons.map { it.seasonNumber }
        val remoteNums = tmdbDetail?.seasons?.map { it.seasonNumber }?.filter { it > 0 }.orEmpty()
        (localNums + remoteNums).distinct().sorted().ifEmpty { listOf(1) }
    }

    val episodesForSeason = remember(firestoreEpisodes, tmdbSeasonDetail, selectedSeasonNumber, series.id) {
        val local = firestoreEpisodes.filter { it.seasonNumber == selectedSeasonNumber }
        if (local.isNotEmpty()) local
        else tmdbSeasonDetail?.episodes?.map { ep ->
            Episode(
                id = "tmdb_ep_${series.id}_s${ep.seasonNumber}_e${ep.episodeNumber}",
                seriesId = series.id,
                seasonId = "season_${ep.seasonNumber}",
                seasonNumber = ep.seasonNumber,
                episodeNumber = ep.episodeNumber,
                anilistId = series.anilistId,
                title = ep.name,
                overview = ep.overview,
                thumbnailUrl = TmdbImageUrl.poster(ep.stillPath),
                runtimeMinutes = ep.runtime ?: 0,
                airDate = ep.airDate.orEmpty(),
                published = true,
            )
        }.orEmpty()
    }

    val activeEpisode = remember(episodesForSeason, explicitEpisodeId, lastWatchedHistory) {
        DetailsRedesignLogic.resolveActiveEpisodeForTopPlayer(
            episodes = episodesForSeason,
            explicitSelectedEpisodeId = explicitEpisodeId,
            lastWatchedSeason = lastWatchedHistory?.lastSeasonNumber,
            lastWatchedEpisode = lastWatchedHistory?.lastEpisodeNumber,
        )
    }

    val activeEpWatchLinks by viewModel.observeWatchLinks("episode", activeEpisode?.id ?: "__none__")
        .collectAsStateWithLifecycle(emptyList())
    val activeEpDownloadLinks by viewModel.observeDownloadLinks("episode", activeEpisode?.id ?: "__none__")
        .collectAsStateWithLifecycle(emptyList())

    val activeEpAnilist = activeEpisode?.anilistId ?: series.anilistId
    val canWatchSeries = providerSettings.watch_now_enabled &&
        providerSettings.tv_episodes_enabled &&
        series.streamEnabled &&
        (activeEpisode?.streamEnabled != false)
    val canDownloadActiveEp = providerSettings.download_enabled &&
        providerSettings.tv_episodes_enabled &&
        series.downloadEnabled &&
        (activeEpisode?.downloadEnabled != false)

    val activeFallbackVidRift = remember(effectiveTmdbId, activeEpisode?.seasonNumber, activeEpisode?.episodeNumber, activeEpAnilist, providerSettings.vidrift_enabled) {
        if (providerSettings.vidrift_enabled && activeEpisode != null) {
            ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(
                tmdbId = effectiveTmdbId,
                seasonNumber = activeEpisode.seasonNumber,
                episodeNumber = activeEpisode.episodeNumber,
                anilistId = activeEpAnilist,
            )
        } else null
    }
    val activeServerOptions = remember(activeEpWatchLinks, activeFallbackVidRift) {
        buildPlaybackServerOptions(activeEpWatchLinks, activeFallbackVidRift)
    }
    val detailsTvServerOptions = remember(activeEpWatchLinks, activeFallbackVidRift) {
        DetailsRedesignLogic.buildDetailsServerOptions(activeEpWatchLinks, activeFallbackVidRift)
    }
    val activeTopSource = remember(canWatchSeries, detailsTvServerOptions, activeServerIndex) {
        if (!canWatchSeries) null else DetailsRedesignLogic.resolveTopPlayerSource(detailsTvServerOptions, activeServerIndex)
    }

    val displayTitle = tmdbDetail?.name?.ifBlank { series.title } ?: series.title
    val displayPosterUrl = series.posterUrl.ifBlank { TmdbImageUrl.poster(tmdbDetail?.posterPath) }
    val displayBackdropUrl = series.backdropUrl.ifBlank { TmdbImageUrl.backdrop(tmdbDetail?.backdropPath) }
    val yearLabel = remember(series.firstAirDate, tmdbDetail?.firstAirDate) {
        DetailsRedesignLogic.resolveYearLabel(series.firstAirDate.ifBlank { tmdbDetail?.firstAirDate })
    }
    val seasonsCount = maxOf(series.seasonCount, tmdbDetail?.numberOfSeasons ?: 0)
    val metaTokens = remember(yearLabel, seasonsCount, seriesLanguageCode) {
        DetailsRedesignLogic.buildMetaTokens(
            year = yearLabel,
            seasonsCount = seasonsCount,
            languageCode = seriesLanguageCode,
        )
    }
    val cleanedGenres = remember(series.genres, tmdbDetail?.genres) {
        DetailsRedesignLogic.cleanGenres(series.genres.ifEmpty { tmdbDetail?.genres?.map { it.name }.orEmpty() })
    }
    val primaryQualityBadge = remember(activeEpWatchLinks, activeEpDownloadLinks) {
        DetailsRedesignLogic.resolvePrimaryQualityBadge(activeEpWatchLinks, activeEpDownloadLinks)
    }

    val isFav = favorites.any { it.targetId == series.id }
    val isInMyList = watchlist.any { it.targetId == series.id }
    val seriesFollowKey = if ((effectiveTmdbId ?: 0L) > 0L) "tv_${effectiveTmdbId}" else series.id
    val isFollowed = remember(followedSeries, seriesFollowKey, effectiveTmdbId) {
        followedSeries.any { it.seriesKey == seriesFollowKey || ((effectiveTmdbId ?: 0L) > 0L && it.tmdbId == effectiveTmdbId) }
    }

    val moreLikeThisTv = remember(tvState, tmdbState, series.id, series.genres, securityState, tmdbTvLanguageById) {
        val genreMap = tmdbState.genres.associate { it.id to it.name }
        val pool = (
            (tvState as? UiState.Success)?.data.orEmpty() +
                tmdbState.popularTv.map { viewModel.tmdbDtoToTv(it, genreMap) }
            ).distinctBy { it.id }
        val safePool = viewModel.filterTvForSafety(pool)
        DetailsRedesignLogic.buildSimilarTvItems(
            currentSeriesId = series.id,
            currentGenres = series.genres,
            candidates = safePool,
            languageBySeriesId = tmdbTvLanguageById,
            qualityBySeriesId = emptyMap(),
            shouldShowAdultBadge = { viewModel.shouldShowAdultBadge(it) },
            limit = 10,
        )
    }

    fun openEpisodePlayer(ep: Episode) {
        val preferVidRift = providerSettings.default_streaming_provider == "vidrift" && providerSettings.vidrift_enabled
        val epAnilist = ep.anilistId ?: series.anilistId
        val embedUrl = ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(
            tmdbId = effectiveTmdbId,
            seasonNumber = ep.seasonNumber,
            episodeNumber = ep.episodeNumber,
            anilistId = epAnilist,
        )
        if (preferVidRift && embedUrl != null) {
            onOpenPlayer(
                ActivePlayerRequest(
                    title = series.title,
                    subtitle = "S${ep.seasonNumber} • E${ep.episodeNumber}: ${ep.title}",
                    embedUrl = embedUrl,
                    episodes = episodesForSeason,
                    currentEpisodeId = ep.id,
                    seriesTmdbId = effectiveTmdbId,
                    seriesAnilistId = epAnilist,
                    serverOptions = activeServerOptions,
                    activeServerIndex = activeServerIndex.coerceIn(0, (activeServerOptions.size - 1).coerceAtLeast(0)),
                    mediaType = "episode",
                    contentId = ep.id,
                    seriesId = series.id,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    posterUrl = displayPosterUrl.ifBlank { ep.thumbnailUrl },
                    tmdbId = effectiveTmdbId,
                    anilistId = epAnilist,
                )
            )
        } else {
            watchTargetEpisode = ep
        }
    }

    fun shareSeries() {
        val text = DetailsRedesignLogic.buildShareText(
            title = displayTitle,
            year = yearLabel,
            isSeries = true,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share $displayTitle")) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .navigationBarsPadding(),
        ) {
            // 1) TALLER EMBED-ONLY TOP PLAYER (no custom overlays inside player)
            InlineTopPlayerArea(
                playbackKey = "tv_${series.id}_${activeEpisode?.id ?: "none"}_${activeTopSource?.id ?: "none"}_${activeTopSource?.url?.hashCode() ?: 0}",
                title = displayTitle,
                backdropUrl = activeEpisode?.thumbnailUrl?.ifBlank { displayBackdropUrl } ?: displayBackdropUrl,
                posterUrl = displayPosterUrl,
                activeSource = activeTopSource,
                pauseForScroll = pauseTvPreviewForScroll && !fullscreenController.isFullscreen,
                isFullscreenActive = fullscreenController.isFullscreen,
                onDirectProgressSave = { posMs, durMs ->
                    val ep = activeEpisode ?: return@InlineTopPlayerArea
                    activeTopSource?.let { src ->
                        val parsedUri = runCatching { Uri.parse(src.url) }.getOrNull() ?: return@let
                        viewModel.saveUniversalPlaybackPosition(
                            playbackItem = UniversalPlaybackItem(
                                playbackId = "stream_ep_${ep.id}",
                                uri = parsedUri,
                                title = ep.title,
                                subtitle = "S${ep.seasonNumber} • E${ep.episodeNumber}",
                                posterUrl = ep.thumbnailUrl.ifBlank { displayPosterUrl },
                                isLocalOffline = false,
                                mediaType = "episode",
                                contentId = ep.id,
                                seriesId = series.id,
                                seriesTitle = series.title,
                                seasonNumber = ep.seasonNumber,
                                episodeNumber = ep.episodeNumber,
                            ),
                            positionMs = posMs,
                            durationMs = durMs,
                        )
                    }
                },
                onEmbedAutoplayStarted = { src ->
                    val ep = activeEpisode ?: return@InlineTopPlayerArea
                    viewModel.recordEmbedWatch(
                        mediaType = "episode",
                        contentId = ep.id,
                        seriesId = series.id,
                        tmdbId = effectiveTmdbId,
                        anilistId = activeEpAnilist,
                        title = series.title,
                        subtitle = "S${ep.seasonNumber} • E${ep.episodeNumber}",
                        posterUrl = displayPosterUrl.ifBlank { ep.thumbnailUrl },
                        seasonNumber = ep.seasonNumber,
                        episodeNumber = ep.episodeNumber,
                        embedUrl = src.url,
                    )
                },
                onShowCustomView = fullscreenController::showCustomView,
                onHideCustomView = { fullscreenController.hideCustomView(notifyWebKit = false) },
            )

        // External Server Selector row (outside/below player — default Server 1 embed, Admin links if present)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("tv_top_server_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.textPrimary,
                )
            }
            if (canWatchSeries && detailsTvServerOptions.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(detailsTvServerOptions, key = { idx, opt -> "${opt.id}_$idx" }) { idx, opt ->
                        GlassChip(
                            selected = idx == activeServerIndex.coerceIn(0, (detailsTvServerOptions.size - 1).coerceAtLeast(0)),
                            onClick = {
                                if (activeServerIndex != idx) {
                                    android.util.Log.i("CinetraInlinePlayer", "Switched tv inline server (embedMode=${opt.embedMode}, index=$idx)")
                                    activeServerIndex = idx
                                }
                            },
                            label = opt.label,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("tv_server_chip_$idx"),
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = tvListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            // 2) POSTER + TITLE + RATING / YEAR / LANGUAGE + GOLD GENRE CHIPS
            item(key = "tv_info_header") {
                DetailsMetadataHeader(
                    title = displayTitle,
                    posterUrl = displayPosterUrl,
                    rating = series.rating,
                    metaTokens = metaTokens,
                    qualityBadge = primaryQualityBadge,
                    isAdultBadge = viewModel.shouldShowAdultBadge(series.adult),
                    genres = cleanedGenres,
                    posterWidthDp = heroPosterW,
                    posterHeightDp = heroPosterH,
                )
            }

            // 3) WATCH NOW (GOLD) + MY LIST / DOWNLOAD / SHARE
            item(key = "tv_primary_actions") {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            val target = activeEpisode
                            if (canWatchSeries && target != null) {
                                openEpisodePlayer(target)
                            } else {
                                viewModel.showMessage("No playable episode source available yet.")
                            }
                        },
                        enabled = canWatchSeries && activeEpisode != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentContainer,
                            contentColor = accentContent,
                            disabledContainerColor = palette.surfaceVariant,
                            disabledContentColor = palette.textMuted,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("tv_watch_button"),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = activeEpisode?.let { "Watch Now • S${it.seasonNumber}E${it.episodeNumber}" } ?: "Watch Now",
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DetailsActionButton(
                            icon = if (isInMyList) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            label = if (isInMyList) "In My List" else "My List",
                            contentDescription = if (isInMyList) "Remove from My List" else "Add to My List",
                            highlighted = isInMyList,
                            onClick = {
                                viewModel.toggleWatchlist("tv", series.id, series.title, displayPosterUrl, series.rating)
                            },
                            modifier = Modifier.weight(1f).testTag("tv_my_list_button"),
                        )
                        DetailsActionButton(
                            icon = Icons.Default.Download,
                            label = if (canDownloadActiveEp && activeEpisode != null) "Download" else "Unavailable",
                            contentDescription = "Download selected episode",
                            enabled = canDownloadActiveEp && activeEpisode != null,
                            onClick = {
                                val target = activeEpisode ?: return@DetailsActionButton
                                onRequireAdGate { downloadTargetEpisode = target }
                            },
                            modifier = Modifier.weight(1f).testTag("tv_download_button"),
                        )
                        DetailsActionButton(
                            icon = Icons.Default.Share,
                            label = "Share",
                            contentDescription = "Share $displayTitle",
                            onClick = { shareSeries() },
                            modifier = Modifier.weight(1f).testTag("tv_share_button"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassButton(
                            onClick = { viewModel.toggleFavorite("tv", series.id, series.title, displayPosterUrl, series.rating) },
                            accentGlow = false,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("tv_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                                tint = if (isFav) palette.accentBright else palette.textPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isFav) "Favorited" else "Favorite", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val followContentColor = if (isFollowed) {
                            if (palette.isDark) Color.White else palette.onAccent
                        } else {
                            palette.textPrimary
                        }
                        GlassButton(
                            onClick = {
                                val lastEp = tmdbDetail?.lastEpisodeToAir
                                viewModel.toggleFollowSeries(
                                    series = series,
                                    lastSeasonNumber = lastEp?.seasonNumber ?: selectedSeasonNumber,
                                    lastEpisodeNumber = lastEp?.episodeNumber ?: (episodesForSeason.maxOfOrNull { it.episodeNumber } ?: 0),
                                    lastEpisodeTitle = lastEp?.name.orEmpty(),
                                )
                            },
                            accentGlow = isFollowed,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("tv_follow_button"),
                        ) {
                            Icon(
                                imageVector = if (isFollowed) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                contentDescription = if (isFollowed) "Following series" else "Follow series",
                                tint = if (isFollowed) followContentColor else palette.accentBright,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isFollowed) "Following" else "Follow",
                                color = followContentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Active episode server chips moved directly under the top player (outside player area)

            // 4) SYNOPSIS / OVERVIEW (expandable)
            item(key = "tv_synopsis") {
                SynopsisSection(
                    title = "Synopsis",
                    overview = series.overview.ifBlank { tmdbDetail?.overview.orEmpty() },
                    expanded = synopsisExpanded,
                    onToggleExpanded = { synopsisExpanded = !synopsisExpanded },
                )
            }

            item(key = "tv_bangla_summary") {
                BanglaSummarySection(
                    mediaType = "tv",
                    tmdbId = (effectiveTmdbId ?: 0L).toInt(),
                    title = series.title,
                    year = series.firstAirDate.take(4),
                    genres = series.genres.joinToString(", "),
                    overview = series.overview.ifBlank { tmdbDetail?.overview.orEmpty() },
                    providerSettings = providerSettings,
                )
            }

            // Focus tabs + Seasons & Episodes (preserved, tapping selects top player episode!)
            item(key = "tv_focus_tabs") {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvDefaultTab.entries.forEach { tab ->
                        GlassChip(
                            selected = selectedFocusTab == tab,
                            onClick = { selectedFocusTab = tab },
                            label = tab.label,
                            modifier = Modifier.height(48.dp).testTag("tv_detail_tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            item(key = "tv_sec_seasons_header") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    lastWatchedHistory?.let { history ->
                        val resumeTarget = seriesCompletedDownloads.find {
                            it.seasonNumber == history.lastSeasonNumber && it.episodeNumber == history.lastEpisodeNumber
                        }
                        if (resumeTarget != null) {
                            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Continue Offline", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                        Text(
                                            text = "S${history.lastSeasonNumber}E${history.lastEpisodeNumber}: ${history.lastEpisodeTitle}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Button(
                                        onClick = { onPlayOffline(resumeTarget, seriesCompletedDownloads) },
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.emerald),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Play", color = Color.White)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                    Text("Seasons", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(seasonNumbers, key = { it }) { num ->
                            GlassChip(
                                selected = selectedSeasonNumber == num,
                                onClick = {
                                    selectedSeasonNumber = num
                                    explicitEpisodeId = null
                                    activeServerIndex = 0
                                },
                                label = "Season $num",
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Episodes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                }
            }

            if (episodesForSeason.isEmpty()) {
                item(key = "tv_sec_no_episodes") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        EmptyStateView(
                            title = "No Published Episodes",
                            subtitle = "Episodes for Season $selectedSeasonNumber will appear here once published.",
                        )
                    }
                }
            } else {
                items(episodesForSeason, key = { it.id }) { ep ->
                    val isSelectedForTopPlayer = activeEpisode?.id == ep.id
                    val epCanWatch = providerSettings.watch_now_enabled &&
                        providerSettings.tv_episodes_enabled &&
                        series.streamEnabled &&
                        ep.streamEnabled
                    val epCanDownload = providerSettings.download_enabled &&
                        providerSettings.tv_episodes_enabled &&
                        series.downloadEnabled &&
                        ep.downloadEnabled
                    val epDownloadId = DownloadValidator.buildDownloadIdForEpisode(series.id, ep.seasonNumber, ep.episodeNumber)
                    val epDownload = allDownloads.find { it.id == epDownloadId }
                    val readyEpDownload = epDownload?.takeIf { it.isCompletedPlayable && File(it.localFilePath).exists() }
                    val epOfflineReady = readyEpDownload != null

                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("ep_card_${ep.seasonNumber}_${ep.episodeNumber}"),
                        accentBorder = isSelectedForTopPlayer,
                        onClick = {
                            explicitEpisodeId = ep.id
                            activeServerIndex = 0
                        },
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(width = 112.dp, height = 68.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surfaceVariant),
                            ) {
                                if (ep.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ep.thumbnailUrl,
                                        contentDescription = ep.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = SharedR.drawable.img_hero_fallback),
                                        contentDescription = ep.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                                if (isSelectedForTopPlayer) {
                                    Text(
                                        text = "Playing",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accentContent,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(accentContainer)
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        append("S${ep.seasonNumber} • E${ep.episodeNumber}")
                                        if (ep.runtimeMinutes > 0) append(" • ${ep.runtimeMinutes}m")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accentBright,
                                )
                                Text(
                                    text = ep.title.ifBlank { "Episode ${ep.episodeNumber}" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ep.overview.isNotBlank()) {
                                    Text(
                                        text = ep.overview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (readyEpDownload != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { onPlayOffline(readyEpDownload, seriesCompletedDownloads.ifEmpty { listOf(readyEpDownload) }) },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.emerald),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("ep_play_offline_${ep.seasonNumber}_${ep.episodeNumber}"),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play Offline", fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }

                        if (epCanWatch || epCanDownload) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (epCanWatch) {
                                    Button(
                                        onClick = { openEpisodePlayer(ep) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accentContainer,
                                            contentColor = accentContent,
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("ep_watch_${ep.seasonNumber}_${ep.episodeNumber}"),
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Watch Now", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (epCanDownload) {
                                    GlassButton(
                                        onClick = {
                                            if (readyEpDownload != null) {
                                                onPlayOffline(readyEpDownload, seriesCompletedDownloads.ifEmpty { listOf(readyEpDownload) })
                                            } else {
                                                onRequireAdGate { downloadTargetEpisode = ep }
                                            }
                                        },
                                        accentGlow = false,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("ep_download_${ep.seasonNumber}_${ep.episodeNumber}"),
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.textPrimary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (epOfflineReady) "Saved" else "Download", fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                    }
                                }
                            }
                        }

                        if (epDownload != null && !epOfflineReady) {
                            Spacer(modifier = Modifier.height(8.dp))
                            InlineDownloadProgressCard(
                                entity = epDownload,
                                onPause = { viewModel.pauseDownload(epDownload.id) },
                                onResume = { onRequireAdGate { viewModel.resumeDownload(epDownload.id) } },
                                onRetry = { onRequireAdGate { viewModel.retryDownload(epDownload.id) } },
                                onCancel = { viewModel.cancelDownload(epDownload.id) },
                            )
                        }
                    }
                }
            }

            // 5) MORE LIKE THIS (literal heading, horizontal poster cards with quality + language badges)
            if (moreLikeThisTv.isNotEmpty()) {
                item(key = "tv_more_like_this") {
                    MoreLikeThisRow(
                        items = moreLikeThisTv,
                        onItemClick = { item -> item.tvSeries?.let(onOpenTv) },
                    )
                }
            }

            // Reviews (preserved)
            item(key = "tv_reviews") {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    MediaReviewsSection(
                        tmdbIdKey = effectiveTmdbId?.toString() ?: series.id,
                        mediaType = "tv",
                        viewModel = viewModel,
                    )
                }
            }
        }
        }
        InlineFullscreenOverlay(controller = fullscreenController)
    }

    watchTargetEpisode?.let { ep ->
        val epWatchLinks by viewModel.observeWatchLinks("episode", ep.id).collectAsStateWithLifecycle(emptyList())
        val epAnilist = ep.anilistId ?: series.anilistId
        val fallbackVidRift = if (providerSettings.vidrift_enabled) {
            ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(effectiveTmdbId, ep.seasonNumber, ep.episodeNumber, epAnilist)
        } else null
        val epServerOptions = buildPlaybackServerOptions(epWatchLinks, fallbackVidRift)

        if (epWatchLinks.isEmpty() && fallbackVidRift == null) {
            LaunchedEffect(ep.id) {
                viewModel.showMessage("Cannot play episode: No valid TMDB/AniList ID or published stream source found.")
                watchTargetEpisode = null
            }
        } else if (epWatchLinks.isEmpty() && fallbackVidRift != null) {
            LaunchedEffect(ep.id) {
                val targetEp = ep
                watchTargetEpisode = null
                onOpenPlayer(
                    ActivePlayerRequest(
                        title = series.title,
                        subtitle = "S${targetEp.seasonNumber} • E${targetEp.episodeNumber}: ${targetEp.title}",
                        embedUrl = fallbackVidRift,
                        episodes = episodesForSeason,
                        currentEpisodeId = targetEp.id,
                        seriesTmdbId = effectiveTmdbId,
                        seriesAnilistId = epAnilist,
                        mediaType = "episode",
                        contentId = targetEp.id,
                        seriesId = series.id,
                        seasonNumber = targetEp.seasonNumber,
                        episodeNumber = targetEp.episodeNumber,
                        posterUrl = displayPosterUrl.ifBlank { targetEp.thumbnailUrl },
                        tmdbId = effectiveTmdbId,
                        anilistId = epAnilist,
                    )
                )
            }
        } else {
            WatchLinksSheet(
                title = "S${ep.seasonNumber}E${ep.episodeNumber}: ${ep.title}",
                links = epWatchLinks,
                onDismiss = { watchTargetEpisode = null },
                onOpenUrl = { url, embed ->
                    watchTargetEpisode = null
                    if (!embed || isLikelyDirectStreamUrl(url, embed)) {
                        val idx = epServerOptions.indexOfFirst { it.url == url }.coerceAtLeast(0)
                        onRequireAdGate {
                            onOpenUniversalPlayer(
                                UniversalPlaybackItem(
                                    playbackId = "stream_ep_${ep.id}",
                                    uri = Uri.parse(url),
                                    title = series.title,
                                    subtitle = "S${ep.seasonNumber} • E${ep.episodeNumber}: ${ep.title}",
                                    posterUrl = ep.thumbnailUrl.ifBlank { displayPosterUrl },
                                    isLocalOffline = false,
                                    mediaType = "episode",
                                    contentId = ep.id,
                                    seriesId = series.id,
                                    seriesTitle = series.title,
                                    seasonNumber = ep.seasonNumber,
                                    episodeNumber = ep.episodeNumber,
                                    knownMimeType = MediaFormatCatalog.extractExtension(url)?.let { MediaFormatCatalog.mimeTypeForExtension(it) },
                                    serverOptions = epServerOptions,
                                    activeServerIndex = idx,
                                )
                            )
                        }
                    } else {
                        val embedIdx = epServerOptions.indexOfFirst { it.url == url }.coerceAtLeast(0)
                        onOpenPlayer(
                            ActivePlayerRequest(
                                title = series.title,
                                subtitle = "S${ep.seasonNumber} • E${ep.episodeNumber}: ${ep.title}",
                                embedUrl = url,
                                episodes = episodesForSeason,
                                currentEpisodeId = ep.id,
                                seriesTmdbId = effectiveTmdbId,
                                seriesAnilistId = epAnilist,
                                serverOptions = epServerOptions,
                                activeServerIndex = embedIdx,
                                mediaType = "episode",
                                contentId = ep.id,
                                seriesId = series.id,
                                seasonNumber = ep.seasonNumber,
                                episodeNumber = ep.episodeNumber,
                                posterUrl = displayPosterUrl.ifBlank { ep.thumbnailUrl },
                                tmdbId = effectiveTmdbId,
                                anilistId = epAnilist,
                            )
                        )
                    }
                },
            )
        }
    }

    downloadTargetEpisode?.let { ep ->
        val epDownloads by viewModel.observeDownloadLinks("episode", ep.id).collectAsStateWithLifecycle(emptyList())
        LaunchedEffect(ep.id, epDownloads) {
            val target = ep
            downloadTargetEpisode = null
            viewModel.requestEpisodeDownload(
                series = series,
                episode = target,
                customLinks = epDownloads,
                providerSettings = providerSettings,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsMetadataHeader(
    title: String,
    posterUrl: String,
    rating: Double,
    metaTokens: List<String>,
    qualityBadge: String?,
    isAdultBadge: Boolean,
    genres: List<String>,
    posterWidthDp: Dp,
    posterHeightDp: Dp,
) {
    val palette = CinetraTheme.palette
    val accentContainer = CinetraColorMath.solidAccentContainer(palette)
    val accentContent = CinetraColorMath.solidAccentContent(palette)
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(width = posterWidthDp, height = posterHeightDp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surfaceVariant)
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(14.dp)),
            ) {
                if (posterUrl.isNotBlank()) {
                    val req = remember(posterUrl, context) {
                        ImageRequest.Builder(context)
                            .data(posterUrl)
                            .placeholder(SharedR.drawable.ic_poster_placeholder)
                            .error(SharedR.drawable.ic_poster_placeholder)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = "$title poster",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    BrandedPosterPlaceholder(title = title, modifier = Modifier.fillMaxSize())
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (rating > 0.0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.glassSurface)
                                .border(0.8.dp, palette.glassBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(Icons.Default.Star, contentDescription = "Rating", tint = palette.goldStar, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f", rating),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                        }
                    }
                    if (!qualityBadge.isNullOrBlank()) {
                        Text(
                            text = qualityBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentContent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accentContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (isAdultBadge) {
                        StatusPill(label = "18+", color = palette.roseError)
                    }
                }

                if (metaTokens.isNotEmpty()) {
                    Text(
                        text = metaTokens.joinToString("  •  "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("details_genre_chips"),
                    ) {
                        genres.forEach { genre ->
                            Text(
                                text = genre,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (palette.isDark) Color.White.copy(alpha = 0.08f) else palette.surfaceVariant)
                                    .border(0.8.dp, palette.glassBorder, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsActionButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val palette = CinetraTheme.palette
    val accent = palette.accentBright
    val contentColor = when {
        !enabled -> palette.textMuted
        highlighted -> accent
        else -> palette.textPrimary
    }
    Column(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) accent.copy(alpha = 0.14f) else palette.glassSurface)
            .border(
                width = 0.8.dp,
                color = if (highlighted) accent.copy(alpha = 0.55f) else palette.glassBorder,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = contentColor, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SynopsisSection(
    title: String,
    overview: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val cleanOverview = overview.trim()
    val isLong = cleanOverview.length > 180
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("details_synopsis_section"),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = cleanOverview.ifBlank { "No synopsis available yet." },
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            maxLines = if (expanded || !isLong) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (isLong) {
            TextButton(
                onClick = onToggleExpanded,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                modifier = Modifier.height(48.dp).testTag("details_synopsis_toggle"),
            ) {
                Text(
                    text = if (expanded) "Show less" else "Read more",
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun MoreLikeThisRow(
    items: List<SimilarTitleItem>,
    onItemClick: (SimilarTitleItem) -> Unit,
) {
    val palette = CinetraTheme.palette
    val accentContainer = CinetraColorMath.solidAccentContainer(palette)
    val accentContent = CinetraColorMath.solidAccentContent(palette)
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 8.dp)
            .testTag("details_more_like_this_section"),
    ) {
        Text(
            text = "More Like This",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id }) { item ->
                Column(
                    modifier = Modifier
                        .width(128.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onItemClick(item) }
                        .testTag("more_like_this_card_${item.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surfaceVariant)
                            .border(0.8.dp, palette.glassBorder, RoundedCornerShape(14.dp)),
                    ) {
                        val imgUrl = item.posterUrl.ifBlank { item.backdropUrl }
                        if (imgUrl.isNotBlank()) {
                            val req = remember(imgUrl, context) {
                                ImageRequest.Builder(context)
                                    .data(imgUrl)
                                    .placeholder(SharedR.drawable.ic_poster_placeholder)
                                    .error(SharedR.drawable.ic_poster_placeholder)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = item.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            BrandedPosterPlaceholder(title = item.title, modifier = Modifier.fillMaxSize())
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                                        startY = 120f,
                                    )
                                ),
                        )

                        // Quality + Language badges (hidden when unknown)
                        if (!item.qualityBadge.isNullOrBlank() || !item.languageBadge.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                item.qualityBadge?.let { q ->
                                    Text(
                                        text = q,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accentContent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(accentContainer)
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                    )
                                }
                                item.languageBadge?.let { lang ->
                                    Text(
                                        text = lang,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .border(0.6.dp, palette.glassBorder, RoundedCornerShape(5.dp))
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        if (item.rating > 0.0) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.70f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = palette.goldStar, modifier = Modifier.size(11.dp))
                                Text(
                                    text = String.format(Locale.US, "%.1f", item.rating),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                        if (item.isAdultBadge) {
                            Text(
                                text = "18+",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xD9991B1B))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineDownloadProgressCard(
    entity: DownloadedMediaEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val palette = CinetraTheme.palette
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${entity.status}: ${formatBytes(entity.downloadedBytes)} / ${if (entity.totalBytes > 0) formatBytes(entity.totalBytes) else "..."}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
            )
            StatusPill(
                label = entity.status,
                color = if (entity.status == DownloadStatus.FAILED) palette.roseError else palette.accentBright,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        val accentContainer = CinetraColorMath.solidAccentContainer(palette)
        val accentContent = CinetraColorMath.solidAccentContent(palette)
        if (entity.totalBytes > 0L) {
            LinearProgressIndicator(
                progress = { entity.progressFraction },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = palette.accentBright,
                trackColor = palette.trackBackground,
            )
        } else if (entity.status == DownloadStatus.DOWNLOADING || entity.status == DownloadStatus.VERIFYING) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = palette.accentBright,
                trackColor = palette.trackBackground,
            )
        }
        if (!entity.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(entity.errorMessage, style = MaterialTheme.typography.bodySmall, color = palette.roseError)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (entity.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.PROBING -> {
                    GlassButton(onClick = onPause, accentGlow = false, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Pause, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause", color = palette.textPrimary)
                    }
                }
                DownloadStatus.PAUSED -> {
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(containerColor = accentContainer, contentColor = accentContent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                }
                DownloadStatus.FAILED -> {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = accentContainer, contentColor = accentContent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry")
                    }
                }
            }
            GlassButton(onClick = onCancel, accentGlow = false, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Close, contentDescription = null, tint = palette.roseError, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cancel", color = palette.roseError)
            }
        }
    }
}

private fun detailsPosterDimensions(size: PosterSizePreference): Pair<Dp, Dp> = when (size) {
    PosterSizePreference.SMALL -> 84.dp to 122.dp
    PosterSizePreference.MEDIUM -> 96.dp to 140.dp
    PosterSizePreference.LARGE -> 114.dp to 166.dp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchLinksSheet(
    title: String,
    links: List<WatchLink>,
    onDismiss: () -> Unit,
    onOpenUrl: (String, Boolean) -> Unit,
) {
    val palette = CinetraTheme.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) Color(0xF2121216) else palette.surface,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Watch: $title", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            if (links.isEmpty()) {
                EmptyStateView(
                    title = "No Published Watch Sources",
                    subtitle = "Streaming providers for this title have not been published yet.",
                )
            } else {
                links.forEach { link ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (UrlValidator.isValidHttpsUrl(link.url)) {
                                onOpenUrl(link.url, link.embedMode)
                            }
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(link.label.ifBlank { link.provider }, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("${link.provider} • ${link.quality}", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            }
                            Icon(
                                imageVector = if (link.embedMode) Icons.Default.PlayArrow else Icons.Default.OpenInBrowser,
                                contentDescription = "Play",
                                tint = palette.accentBright,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadLinksSheet(
    title: String,
    links: List<DownloadLink>,
    onDismiss: () -> Unit,
    onDownloadUrl: (String) -> Unit,
) {
    val palette = CinetraTheme.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) Color(0xF2121216) else palette.surface,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Download: $title", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            if (links.isEmpty()) {
                EmptyStateView(
                    title = "No Published Downloads",
                    subtitle = "Download sources for this title have not been published yet.",
                    icon = Icons.Default.Download,
                )
            } else {
                links.forEach { link ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (UrlValidator.isValidHttpsUrl(link.url)) {
                                onDownloadUrl(link.url)
                            }
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${link.quality} • ${link.provider}", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                if (link.fileSizeLabel.isNotBlank()) {
                                    Text(link.fileSizeLabel, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                                }
                            }
                            Icon(Icons.Default.Download, contentDescription = "Download", tint = palette.accentBright)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
