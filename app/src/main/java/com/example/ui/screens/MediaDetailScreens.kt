package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import android.net.Uri
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.model.PosterSizePreference
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.tmdb.TmdbImageUrl
import com.cinetra.shared.tmdb.TmdbSeasonDetailDto
import com.cinetra.shared.tmdb.TmdbTvDetailDto
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.PosterCard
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
import com.example.ui.player.ExternalDownloadLauncher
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
    BackHandler(onBack = onBack)
    val context = LocalContext.current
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
    val localDownload = remember(allDownloads, movieDownloadId) {
        allDownloads.find { it.id == movieDownloadId }
    }

    var enrichedMovie by remember(movie.id) { mutableStateOf(movie) }
    var showCustomWatchSheet by remember { mutableStateOf(false) }
    var showCustomDownloadSheet by remember { mutableStateOf(false) }

    val similarMovies = remember(moviesState, tmdbState, enrichedMovie.id, enrichedMovie.genres, securityState) {
        val genreMap = tmdbState.genres.associate { it.id to it.name }
        val pool = (
            (moviesState as? UiState.Success)?.data.orEmpty() +
                tmdbState.popularMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) }
            ).distinctBy { it.id }
            .filter { it.id != enrichedMovie.id && it.published }
        val filtered = viewModel.filterMoviesForSafety(pool)
        if (enrichedMovie.genres.isNotEmpty()) {
            filtered.sortedByDescending { candidate ->
                candidate.genres.count { g -> enrichedMovie.genres.any { it.equals(g, ignoreCase = true) } }
            }.take(10)
        } else {
            filtered.take(10)
        }
    }

    LaunchedEffect(movie.id) {
        viewModel.recordViewed("movie", movie.id, movie.title, movie.posterUrl, movie.rating)
        val tmdbId = ProviderUrlBuilder.resolveTmdbId(movie.tmdbId, movie.id)
        if (tmdbId != null && (movie.runtimeMinutes == 0 || movie.genres.isEmpty())) {
            viewModel.loadTmdbMovieDetail(tmdbId)?.let { detail ->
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
    val isInWatchlist = watchlist.any { it.targetId == movie.id }

    fun launchWatchNow() {
        val preferVidRift = providerSettings.default_streaming_provider == "vidrift" && providerSettings.vidrift_enabled
        val vidriftUrl = ProviderUrlBuilder.buildVidRiftMovieUrl(effectiveTmdbId, effectiveAnilistId)
        val hasAnilist = effectiveAnilistId != null && effectiveAnilistId > 0L
        when (
            val decision = AdGateLaunchPolicy.resolveMovieWatchNow(
                preferVidRift = preferVidRift,
                vidriftEnabled = providerSettings.vidrift_enabled,
                vidriftUrl = vidriftUrl,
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
                        mediaType = "movie",
                        contentId = enrichedMovie.id,
                        posterUrl = enrichedMovie.posterUrl,
                        tmdbId = effectiveTmdbId,
                        anilistId = effectiveAnilistId,
                    )
                )
            }
            WatchNowDecision.OpenCustomSheet -> {
                showCustomWatchSheet = true
            }
            is WatchNowDecision.ShowUnavailable -> {
                viewModel.showMessage(decision.message)
            }
        }
    }

    fun launchDownload() {
        if (localDownload?.isCompletedPlayable == true && File(localDownload.localFilePath).exists()) {
            onPlayOffline(localDownload, listOf(localDownload))
            return
        }
        viewModel.requestMovieDownload(
            movie = enrichedMovie,
            customLinks = downloadLinks,
            providerSettings = providerSettings,
        )
    }

    val palette = CinetraTheme.palette
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item(key = "movie_hero") {
            DetailHeroHeader(
                title = enrichedMovie.title,
                backdropUrl = enrichedMovie.backdropUrl.ifBlank { enrichedMovie.posterUrl },
                posterUrl = enrichedMovie.posterUrl,
                rating = enrichedMovie.rating,
                metaText = buildString {
                    if (enrichedMovie.releaseDate.isNotBlank()) append(enrichedMovie.releaseDate)
                    if (enrichedMovie.runtimeMinutes > 0) {
                        if (isNotEmpty()) append("  •  ")
                        append("${enrichedMovie.runtimeMinutes / 60}h ${enrichedMovie.runtimeMinutes % 60}m")
                    }
                },
                isAdultBadge = viewModel.shouldShowAdultBadge(enrichedMovie.adult),
                posterWidthDp = heroPosterW,
                posterHeightDp = heroPosterH,
                onBack = onBack,
            )
        }

        if (enrichedMovie.genres.isNotEmpty()) {
            item(key = "movie_genres") {
                FlowRow(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    enrichedMovie.genres.forEach { genre ->
                        StatusPill(label = genre, color = palette.textSecondary)
                    }
                }
            }
        }

        val readyMovieDownload = localDownload?.takeIf { it.isCompletedPlayable && File(it.localFilePath).exists() }
        val isMovieOfflineReady = readyMovieDownload != null

        detailsLayout.orderedVisibleKeys().forEach { sectionKey ->
            when (sectionKey) {
                "actions" -> item(key = "movie_sec_actions") {
                    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                        if (readyMovieDownload != null) {
                            Button(
                                onClick = { onPlayOffline(readyMovieDownload, listOf(readyMovieDownload)) },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.emerald),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("movie_play_offline_button"),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("PLAY OFFLINE (Built-in Player)", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (canWatchNow || canDownload) {
                            val watchContentColor = if (palette.isDark) Color.White else palette.onAccent
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (canWatchNow) {
                                    GlassButton(
                                        onClick = { launchWatchNow() },
                                        accentGlow = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .testTag("movie_watch_button"),
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = watchContentColor)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("WATCH NOW", fontWeight = FontWeight.Bold, color = watchContentColor)
                                    }
                                }
                                if (canDownload) {
                                    GlassButton(
                                        onClick = { onRequireAdGate { launchDownload() } },
                                        accentGlow = false,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .testTag("movie_download_button"),
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, tint = palette.textPrimary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isMovieOfflineReady) "DOWNLOADED" else "DOWNLOAD",
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary,
                                        )
                                    }
                                }
                            }
                        } else {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Playback and downloads are currently disabled for this title.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassButton(
                                onClick = {
                                    viewModel.toggleFavorite("movie", movie.id, enrichedMovie.title, enrichedMovie.posterUrl, enrichedMovie.rating)
                                },
                                accentGlow = false,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("movie_favorite_button"),
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFav) palette.accentBright else palette.textPrimary,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isFav) "Favorited" else "Favorite", color = palette.textPrimary)
                            }
                            GlassButton(
                                onClick = {
                                    viewModel.toggleWatchlist("movie", movie.id, enrichedMovie.title, enrichedMovie.posterUrl, enrichedMovie.rating)
                                },
                                accentGlow = false,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("movie_watchlist_button"),
                            ) {
                                Icon(
                                    imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "Watchlist",
                                    tint = if (isInWatchlist) palette.goldStar else palette.textPrimary,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isInWatchlist) "In Watchlist" else "Watchlist", color = palette.textPrimary)
                            }
                        }
                    }
                }

                "content" -> if ((localDownload != null && !isMovieOfflineReady) || watchLinks.isNotEmpty() || downloadLinks.isNotEmpty()) {
                    item(key = "movie_sec_content") {
                        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                            if (localDownload != null && !isMovieOfflineReady) {
                                InlineDownloadProgressCard(
                                    entity = localDownload,
                                    onPause = { viewModel.pauseDownload(localDownload.id) },
                                    onResume = { onRequireAdGate { viewModel.resumeDownload(localDownload.id) } },
                                    onRetry = { onRequireAdGate { viewModel.retryDownload(localDownload.id) } },
                                    onCancel = { viewModel.cancelDownload(localDownload.id) },
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            if (watchLinks.isNotEmpty() || downloadLinks.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (watchLinks.isNotEmpty() && canWatchNow) {
                                        GlassButton(
                                            onClick = { showCustomWatchSheet = true },
                                            accentGlow = false,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) {
                                            Text("More Servers (${watchLinks.size})", color = palette.textPrimary)
                                        }
                                    }
                                    if (downloadLinks.isNotEmpty() && canDownload) {
                                        GlassButton(
                                            onClick = { showCustomDownloadSheet = true },
                                            accentGlow = false,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) {
                                            Text("Mirror Downloads (${downloadLinks.size})", color = palette.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "overview" -> item(key = "movie_sec_overview") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    ) {
                        Text("Overview", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = enrichedMovie.overview.ifBlank { "No overview provided yet." },
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textSecondary,
                        )
                    }
                }

                "reviews" -> item(key = "movie_sec_reviews") {
                    Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                        MediaReviewsSection(
                            tmdbIdKey = effectiveTmdbId?.toString() ?: movie.id,
                            mediaType = "movie",
                            viewModel = viewModel,
                        )
                    }
                }

                "similar" -> if (similarMovies.isNotEmpty()) {
                    item(key = "movie_sec_similar") {
                        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                            Text(
                                text = "Similar & Recommended",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(similarMovies, key = { it.id }) { sim ->
                                    PosterCard(
                                        title = sim.title,
                                        posterUrl = sim.posterUrl,
                                        rating = sim.rating,
                                        badgeLabel = if (viewModel.shouldShowAdultBadge(sim.adult)) "18+" else null,
                                        onClick = { onOpenMovie(sim) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomWatchSheet) {
        val fallbackVidRift = if (providerSettings.vidrift_enabled) {
            ProviderUrlBuilder.buildVidRiftMovieUrl(effectiveTmdbId, effectiveAnilistId)
        } else null
        val serverOptions = buildPlaybackServerOptions(watchLinks, fallbackVidRift)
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
    BackHandler(onBack = onBack)
    val context = LocalContext.current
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
    var selectedFocusTab by remember(series.id, detailsLayout.defaultTvFirstTab) {
        mutableStateOf(detailsLayout.defaultTvFirstTab)
    }

    var tmdbDetail by remember(series.id) { mutableStateOf<TmdbTvDetailDto?>(null) }
    var tmdbSeasonDetail by remember(series.id) { mutableStateOf<TmdbSeasonDetailDto?>(null) }
    var selectedSeasonNumber by remember(series.id) { mutableIntStateOf(1) }

    var watchTargetEpisode by remember { mutableStateOf<Episode?>(null) }
    var downloadTargetEpisode by remember { mutableStateOf<Episode?>(null) }

    val seriesCompletedDownloads = remember(allDownloads, series.id) {
        allDownloads
            .filter { it.seriesId == series.id && it.isCompletedPlayable && File(it.localFilePath).exists() }
            .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
    }
    val lastWatchedHistory = remember(seriesHistory, series.id) {
        seriesHistory.find { it.seriesId == series.id }
    }

    val effectiveTmdbId = ProviderUrlBuilder.resolveTmdbId(series.tmdbId, series.id)

    LaunchedEffect(series.id) {
        viewModel.recordViewed("tv", series.id, series.title, series.posterUrl, series.rating)
        effectiveTmdbId?.let { tmdbId ->
            tmdbDetail = viewModel.loadTmdbTvDetail(tmdbId)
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

    val isFav = favorites.any { it.targetId == series.id }
    val isInWatchlist = watchlist.any { it.targetId == series.id }
    val seriesFollowKey = if ((effectiveTmdbId ?: 0L) > 0L) "tv_${effectiveTmdbId}" else series.id
    val isFollowed = remember(followedSeries, seriesFollowKey, effectiveTmdbId) {
        followedSeries.any { it.seriesKey == seriesFollowKey || ((effectiveTmdbId ?: 0L) > 0L && it.tmdbId == effectiveTmdbId) }
    }
    val similarTvShows = remember(tvState, tmdbState, series.id, series.genres, securityState) {
        val genreMap = tmdbState.genres.associate { it.id to it.name }
        val pool = (
            (tvState as? UiState.Success)?.data.orEmpty() +
                tmdbState.popularTv.map { viewModel.tmdbDtoToTv(it, genreMap) }
            ).distinctBy { it.id }
            .filter { it.id != series.id && it.published }
        val filtered = viewModel.filterTvForSafety(pool)
        if (series.genres.isNotEmpty()) {
            filtered.sortedByDescending { candidate ->
                candidate.genres.count { g -> series.genres.any { it.equals(g, ignoreCase = true) } }
            }.take(10)
        } else {
            filtered.take(10)
        }
    }

    val palette = CinetraTheme.palette
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item(key = "tv_hero") {
            DetailHeroHeader(
                title = tmdbDetail?.name?.ifBlank { series.title } ?: series.title,
                backdropUrl = series.backdropUrl.ifBlank { TmdbImageUrl.backdrop(tmdbDetail?.backdropPath) },
                posterUrl = series.posterUrl.ifBlank { TmdbImageUrl.poster(tmdbDetail?.posterPath) },
                rating = series.rating,
                metaText = buildString {
                    val date = series.firstAirDate.ifBlank { tmdbDetail?.firstAirDate.orEmpty() }
                    if (date.isNotBlank()) append(date)
                    val seasonsCount = maxOf(series.seasonCount, tmdbDetail?.numberOfSeasons ?: 0)
                    if (seasonsCount > 0) {
                        if (isNotEmpty()) append("  •  ")
                        append("$seasonsCount Seasons")
                    }
                },
                isAdultBadge = viewModel.shouldShowAdultBadge(series.adult),
                posterWidthDp = heroPosterW,
                posterHeightDp = heroPosterH,
                onBack = onBack,
            )
        }

        val genres = series.genres.ifEmpty { tmdbDetail?.genres?.map { it.name }.orEmpty() }
        if (genres.isNotEmpty()) {
            item(key = "tv_genres") {
                FlowRow(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    genres.forEach { StatusPill(label = it, color = palette.textSecondary) }
                }
            }
        }

        item(key = "tv_focus_tabs") {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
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

        val orderedTvKeys = detailsLayout.orderedVisibleKeys().let { base ->
            if (selectedFocusTab == TvDefaultTab.EPISODES && "content" in base && "overview" in base) {
                listOf("content") + base.filter { it != "content" }
            } else {
                base
            }
        }

        orderedTvKeys.forEach { sectionKey ->
            when (sectionKey) {
                "actions" -> item(key = "tv_sec_actions") {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassButton(
                            onClick = { viewModel.toggleFavorite("tv", series.id, series.title, series.posterUrl, series.rating) },
                            accentGlow = false,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tv_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFav) palette.accentBright else palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isFav) "Favorited" else "Favorite", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        GlassButton(
                            onClick = { viewModel.toggleWatchlist("tv", series.id, series.title, series.posterUrl, series.rating) },
                            accentGlow = false,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tv_watchlist_button"),
                        ) {
                            Icon(
                                imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Watchlist",
                                tint = if (isInWatchlist) palette.goldStar else palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isInWatchlist) "Saved" else "Watchlist", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tv_follow_button"),
                        ) {
                            Icon(
                                imageVector = if (isFollowed) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                contentDescription = if (isFollowed) "Following series" else "Follow series",
                                tint = if (isFollowed) Color.White else palette.accentBright,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isFollowed) "Following" else "Follow",
                                color = if (isFollowed) Color.White else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                "overview" -> item(key = "tv_sec_overview") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp),
                    ) {
                        Text("Series Overview", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = series.overview.ifBlank { tmdbDetail?.overview.orEmpty() }.ifBlank { "No overview available." },
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textSecondary,
                        )
                    }
                }

                "content" -> {
                    item(key = "tv_sec_seasons_header") {
                        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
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
                                    Spacer(modifier = Modifier.height(14.dp))
                                }
                            }
                            Text("Seasons", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(seasonNumbers, key = { it }) { num ->
                                    GlassChip(
                                        selected = selectedSeasonNumber == num,
                                        onClick = { selectedSeasonNumber = num },
                                        label = "Season $num",
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Episodes", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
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
                            val epCanWatch = providerSettings.watch_now_enabled &&
                                providerSettings.tv_episodes_enabled &&
                                series.streamEnabled &&
                                ep.streamEnabled
                            val epCanDownload = providerSettings.download_enabled &&
                                providerSettings.tv_episodes_enabled &&
                                series.downloadEnabled &&
                                ep.downloadEnabled
                            val epAnilist = ep.anilistId ?: series.anilistId
                            val epDownloadId = DownloadValidator.buildDownloadIdForEpisode(series.id, ep.seasonNumber, ep.episodeNumber)
                            val epDownload = allDownloads.find { it.id == epDownloadId }
                            val readyEpDownload = epDownload?.takeIf { it.isCompletedPlayable && File(it.localFilePath).exists() }
                            val epOfflineReady = readyEpDownload != null

                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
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
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "S${ep.seasonNumber} • E${ep.episodeNumber}  ${if (ep.runtimeMinutes > 0) "• ${ep.runtimeMinutes}m" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accentBright,
                                        )
                                        Text(
                                            text = ep.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = ep.overview.ifBlank { "Episode details available." },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                if (readyEpDownload != null) {
                                    Spacer(modifier = Modifier.height(10.dp))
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
                                        Text("Play Offline (Built-in Player)", fontWeight = FontWeight.SemiBold, color = Color.White)
                                    }
                                }

                                if (epCanWatch || epCanDownload) {
                                    val watchContentColor = if (palette.isDark) Color.White else palette.onAccent
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (epCanWatch) {
                                            GlassButton(
                                                onClick = {
                                                    val preferVidRift = providerSettings.default_streaming_provider == "vidrift" && providerSettings.vidrift_enabled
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
                                                                mediaType = "episode",
                                                                contentId = ep.id,
                                                                seriesId = series.id,
                                                                seasonNumber = ep.seasonNumber,
                                                                episodeNumber = ep.episodeNumber,
                                                                posterUrl = series.posterUrl.ifBlank { ep.thumbnailUrl },
                                                                tmdbId = effectiveTmdbId,
                                                                anilistId = epAnilist,
                                                            )
                                                        )
                                                    } else {
                                                        watchTargetEpisode = ep
                                                    }
                                                },
                                                accentGlow = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("ep_watch_${ep.seasonNumber}_${ep.episodeNumber}"),
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp), tint = watchContentColor)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Watch Now", fontWeight = FontWeight.SemiBold, color = watchContentColor)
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
                }

                "reviews" -> item(key = "tv_sec_reviews") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        MediaReviewsSection(
                            tmdbIdKey = effectiveTmdbId?.toString() ?: series.id,
                            mediaType = "tv",
                            viewModel = viewModel,
                        )
                    }
                }

                "similar" -> if (similarTvShows.isNotEmpty()) {
                    item(key = "tv_sec_similar") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = "Similar & Recommended Shows",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(similarTvShows, key = { it.id }) { sim ->
                                    PosterCard(
                                        title = sim.title,
                                        posterUrl = sim.posterUrl,
                                        rating = sim.rating,
                                        badgeLabel = if (viewModel.shouldShowAdultBadge(sim.adult)) "18+" else null,
                                        onClick = { onOpenTv(sim) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
                        posterUrl = series.posterUrl.ifBlank { targetEp.thumbnailUrl },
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
                                    posterUrl = ep.thumbnailUrl.ifBlank { series.posterUrl },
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
                                posterUrl = series.posterUrl.ifBlank { ep.thumbnailUrl },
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
        if (entity.totalBytes > 0L) {
            LinearProgressIndicator(
                progress = { entity.progressFraction },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = palette.accent,
                trackColor = palette.trackBackground,
            )
        } else if (entity.status == DownloadStatus.DOWNLOADING || entity.status == DownloadStatus.VERIFYING) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = palette.accent,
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent,
                        ),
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent,
                        ),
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
    PosterSizePreference.LARGE -> 120.dp to 172.dp
}

@Composable
private fun DetailHeroHeader(
    title: String,
    backdropUrl: String,
    posterUrl: String,
    rating: Double,
    metaText: String,
    isAdultBadge: Boolean = false,
    posterWidthDp: Dp = 96.dp,
    posterHeightDp: Dp = 140.dp,
    onBack: () -> Unit,
) {
    val palette = CinetraTheme.palette
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp),
    ) {
        if (backdropUrl.isNotBlank()) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painter = painterResource(id = SharedR.drawable.img_hero_fallback),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.40f), Color(0xEC08080A))
                    )
                )
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(12.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f))
                .testTag("detail_back_button"),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (posterUrl.isNotBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    modifier = Modifier
                        .size(width = posterWidthDp, height = posterHeightDp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, palette.glassBorder, RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = palette.goldStar, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f", rating),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                    if (isAdultBadge) {
                        StatusPill(label = "18+", color = palette.roseError)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                if (metaText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = metaText, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD2D2DC))
                }
            }
        }
    }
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
        containerColor = if (palette.isDark) Color(0xF2140A10) else palette.surface,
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
        containerColor = if (palette.isDark) Color(0xF2140A10) else palette.surface,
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
