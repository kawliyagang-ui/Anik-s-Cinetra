package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.OttPlatform
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.BrandedPosterPlaceholder
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.PosterCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.DailyRotation
import com.cinetra.shared.util.ReleaseEligibilityGate
import com.cinetra.shared.util.UiState
import com.example.search.SearchMediaFilter
import com.example.search.SearchQuickTagsPolicy
import com.example.search.SearchRankableItem
import com.example.search.SmartSearchRanker
import com.example.ui.search.DStyleSearchBarCard
import com.example.ui.search.rememberVoiceSearchController
import com.example.catalog.AnimeCatalogPolicy
import com.example.security.ContentSafetyFilter
import com.example.viewmodel.BrowseDestination
import com.example.viewmodel.HomeSectionKind
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PagedBrowseFeedState
import java.util.Locale
import kotlinx.coroutines.launch

private sealed interface BrowseGridEntry {
    val key: String
    val title: String
    val posterUrl: String
    val rating: Double
    val year: String?
    val badgeLabel: String?
    val overview: String
    val mediaTypeLabel: String

    data class MovieEntry(
        val movie: Movie,
        override val badgeLabel: String? = null,
        val customKey: String? = null,
    ) : BrowseGridEntry {
        override val key: String
            get() = customKey ?: (movie.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${movie.id}")
        override val title: String get() = movie.title
        override val posterUrl: String get() = movie.posterUrl
        val backdropUrl: String get() = movie.backdropUrl
        override val rating: Double get() = movie.rating
        override val year: String? get() = movie.releaseDate.take(4).ifBlank { null }
        override val overview: String get() = movie.overview
        override val mediaTypeLabel: String get() = "MOVIE"
    }

    data class TvEntry(
        val series: TvSeries,
        override val badgeLabel: String? = "TV",
        val customKey: String? = null,
    ) : BrowseGridEntry {
        override val key: String
            get() = customKey ?: (series.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${series.id}")
        override val title: String get() = series.title
        override val posterUrl: String get() = series.posterUrl
        val backdropUrl: String get() = series.backdropUrl
        override val rating: Double get() = series.rating
        override val year: String? get() = series.firstAirDate.take(4).ifBlank { null }
        override val overview: String get() = series.overview
        override val mediaTypeLabel: String get() = "TV"
    }
}

@Composable
fun CatalogBrowseScreen(
    destination: BrowseDestination,
    viewModel: MainViewModel,
    mediaTypeFilter: String,
    onMediaTypeFilterChange: (String) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val palette = CinetraTheme.palette
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    val browseFeeds by viewModel.browseFeedsState.collectAsStateWithLifecycle()
    val rawLangMovies by viewModel.languageMoviesState.collectAsStateWithLifecycle()
    val rawLangTv by viewModel.languageTvState.collectAsStateWithLifecycle()
    val selectedLang by viewModel.selectedLanguageFilter.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val homeLayout by viewModel.homeLayout.collectAsStateWithLifecycle()

    LaunchedEffect(destination.feedKey) {
        viewModel.ensureBrowseFeedLoaded(destination)
    }

    val feed = browseFeeds[destination.feedKey] ?: PagedBrowseFeedState(feedKey = destination.feedKey)
    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val today = remember { java.time.LocalDate.now() }

    val supportsTypeFilter = when (destination) {
        is BrowseDestination.Platform,
        is BrowseDestination.Genre,
        BrowseDestination.Anime -> true
        is BrowseDestination.Section -> destination.kind == HomeSectionKind.LANGUAGE ||
            destination.kind == HomeSectionKind.UPCOMING
        BrowseDestination.Movies,
        BrowseDestination.Tv -> false
    }

    val activeFilter = if (supportsTypeFilter) mediaTypeFilter else "All"

    val entries: List<BrowseGridEntry> = remember(
        destination,
        activeFilter,
        firestoreMovies,
        firestoreTv,
        tmdb,
        feed.extraMovies,
        feed.extraTv,
        rawLangMovies,
        rawLangTv,
        selectedLang,
        genreMap,
        today,
        securityState,
    ) {
        val rawEntries: List<BrowseGridEntry> = when (destination) {
            is BrowseDestination.Section -> when (destination.kind) {
                HomeSectionKind.LATEST_MOVIES -> {
                    val page1 = (firestoreMovies.filter { it.latest && ReleaseEligibilityGate.isReleased(it.releaseDate, today) } +
                        tmdb.latestMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) })
                        .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                        .sortedByDescending { it.releaseDate }
                    val extra = feed.extraMovies
                        .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                        .map { viewModel.tmdbDtoToMovie(it, genreMap) }
                    (page1 + extra)
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                        .map { BrowseGridEntry.MovieEntry(it, badgeLabel = "NEW") }
                }

                HomeSectionKind.LATEST_TV -> {
                    val page1 = (firestoreTv.filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) } +
                        tmdb.latestTv.map { viewModel.tmdbDtoToTv(it, genreMap) })
                        .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                        .sortedByDescending { it.firstAirDate }
                    val extra = feed.extraTv
                        .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                        .map { viewModel.tmdbDtoToTv(it, genreMap) }
                    (page1 + extra)
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                        .map { BrowseGridEntry.TvEntry(it, badgeLabel = "TV") }
                }

                HomeSectionKind.POPULAR_MOVIES -> {
                    val adminPage1 = firestoreMovies.filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                    val tmdbDailyMovies = DailyRotation.shuffleForDate(
                        items = tmdb.trendingMovies.ifEmpty { tmdb.popularMovies }
                            .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                            .map { viewModel.tmdbDtoToMovie(it, genreMap) },
                        date = today,
                        salt = "popular_movies",
                    )
                    val extra = feed.extraMovies
                        .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                        .map { viewModel.tmdbDtoToMovie(it, genreMap) }
                    (adminPage1 + tmdbDailyMovies + extra)
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                        .map { BrowseGridEntry.MovieEntry(it, badgeLabel = "HOT") }
                }

                HomeSectionKind.POPULAR_TV -> {
                    val adminPage1 = firestoreTv.filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                    val tmdbDailyTv = DailyRotation.shuffleForDate(
                        items = tmdb.trendingTv.ifEmpty { tmdb.popularTv }
                            .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                            .map { viewModel.tmdbDtoToTv(it, genreMap) },
                        date = today,
                        salt = "popular_tv",
                    )
                    val extra = feed.extraTv
                        .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                        .map { viewModel.tmdbDtoToTv(it, genreMap) }
                    (adminPage1 + tmdbDailyTv + extra)
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                        .map { BrowseGridEntry.TvEntry(it, badgeLabel = "TV") }
                }

                HomeSectionKind.TOP_10_MOVIES -> {
                    val adminTop10 = firestoreMovies
                        .filter { it.top10Rank in 1..10 && ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                        .sortedBy { it.top10Rank }
                    val tmdbFallback = (tmdb.topRatedMovies + tmdb.trending.filter { it.resolvedMediaType == "movie" } + feed.extraMovies)
                        .map { viewModel.tmdbDtoToMovie(it, genreMap) }
                        .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                    (adminTop10 + tmdbFallback)
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                        .mapIndexed { index, m ->
                            BrowseGridEntry.MovieEntry(
                                movie = m,
                                badgeLabel = if (index < 10) "#${index + 1}" else null,
                            )
                        }
                }

                HomeSectionKind.TOP_10_TV -> {
                    val adminTop10Tv = firestoreTv
                        .filter { it.top10Rank in 1..10 && ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                        .sortedBy { it.top10Rank }
                    val tmdbTop = (tmdb.topRatedTv + tmdb.popularTv + feed.extraTv)
                        .map { viewModel.tmdbDtoToTv(it, genreMap) }
                        .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                    (adminTop10Tv + tmdbTop)
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                        .mapIndexed { index, tv ->
                            BrowseGridEntry.TvEntry(
                                series = tv,
                                badgeLabel = if (index < 10) "#${index + 1}" else "TV",
                            )
                        }
                }

                HomeSectionKind.LANGUAGE -> {
                    val langCode = destination.languageCode ?: selectedLang
                    val badge = langCode.uppercase(Locale.US)
                    val movieDtos = if (feed.extraMovies.isNotEmpty()) feed.extraMovies
                    else if (langCode == selectedLang) rawLangMovies else emptyList()
                    val tvDtos = if (feed.extraTv.isNotEmpty()) feed.extraTv
                    else if (langCode == selectedLang) rawLangTv else emptyList()

                    val movies = if (activeFilter == "TV Shows") emptyList() else movieDtos
                        .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                        .map { viewModel.tmdbDtoToMovie(it, genreMap) }
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                        .map { BrowseGridEntry.MovieEntry(it, badgeLabel = badge) }

                    val tvList = if (activeFilter == "Movies") emptyList() else tvDtos
                        .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                        .map { viewModel.tmdbDtoToTv(it, genreMap) }
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                        .map { BrowseGridEntry.TvEntry(it, badgeLabel = "TV • $badge") }

                    interleaveEntries(movies, tvList)
                }

                HomeSectionKind.UPCOMING -> {
                    val upMovies = if (activeFilter == "TV Shows") emptyList() else (
                        firestoreMovies.filter { ReleaseEligibilityGate.isUpcoming(it.releaseDate, today) } +
                            (tmdb.upcomingMovies + feed.extraMovies)
                                .map { viewModel.tmdbDtoToMovie(it, genreMap) }
                                .filter { ReleaseEligibilityGate.isUpcoming(it.releaseDate, today) }
                        )
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                        .map { m ->
                            BrowseGridEntry.MovieEntry(
                                movie = m,
                                badgeLabel = m.releaseDate.take(10).ifBlank { "COMING SOON" },
                            )
                        }

                    val upTv = if (activeFilter == "Movies") emptyList() else (
                        firestoreTv.filter { ReleaseEligibilityGate.isUpcoming(it.firstAirDate, today) } +
                            (tmdb.upcomingTv + feed.extraTv)
                                .map { viewModel.tmdbDtoToTv(it, genreMap) }
                                .filter { ReleaseEligibilityGate.isUpcoming(it.firstAirDate, today) }
                        )
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                        .map { tv ->
                            BrowseGridEntry.TvEntry(
                                series = tv,
                                badgeLabel = tv.firstAirDate.take(10).ifBlank { "COMING SOON" },
                            )
                        }

                    (upMovies + upTv).sortedBy { entry ->
                        when (entry) {
                            is BrowseGridEntry.MovieEntry -> entry.movie.releaseDate.ifBlank { "9999-99-99" }
                            is BrowseGridEntry.TvEntry -> entry.series.firstAirDate.ifBlank { "9999-99-99" }
                        }
                    }
                }
            }

            is BrowseDestination.Platform -> {
                val platform = OttPlatform.fromKey(destination.platformKey) ?: OttPlatform.NETFLIX
                val badge = platform.badgeLabel
                val rawTmdbMovies = tmdb.ottMoviesByPlatform[platform.key]?.takeIf { it.isNotEmpty() } ?: when (platform.key) {
                    OttPlatform.NETFLIX.key -> tmdb.netflixMovies
                    OttPlatform.PRIME.key -> tmdb.primeMovies
                    OttPlatform.DISNEY.key -> tmdb.disneyMovies
                    else -> emptyList()
                }
                val adminMovies = firestoreMovies.filter {
                    it.ottPlatform.equals(platform.key, ignoreCase = true) &&
                        ReleaseEligibilityGate.isReleased(it.releaseDate, today)
                }
                val tmdbPage1Movies = DailyRotation.shuffleForDate(
                    items = rawTmdbMovies
                        .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                        .map { viewModel.tmdbDtoToMovie(it, genreMap) },
                    date = today,
                    salt = "ott_${platform.key}_movies",
                )
                val tmdbExtraMovies = feed.extraMovies
                    .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                    .map { viewModel.tmdbDtoToMovie(it, genreMap) }

                val movies = if (activeFilter == "TV Shows") emptyList() else (adminMovies + tmdbPage1Movies + tmdbExtraMovies)
                    .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                    .map { BrowseGridEntry.MovieEntry(it, badgeLabel = badge) }

                val adminTv = firestoreTv.filter {
                    it.ottPlatform.equals(platform.key, ignoreCase = true) &&
                        ReleaseEligibilityGate.isReleased(it.firstAirDate, today)
                }
                val tmdbPage1Tv = DailyRotation.shuffleForDate(
                    items = tmdb.ottTvByPlatform[platform.key].orEmpty()
                        .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                        .map { viewModel.tmdbDtoToTv(it, genreMap) },
                    date = today,
                    salt = "ott_${platform.key}_tv",
                )
                val tmdbExtraTv = feed.extraTv
                    .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                    .map { viewModel.tmdbDtoToTv(it, genreMap) }

                val tvList = if (activeFilter == "Movies") emptyList() else (adminTv + tmdbPage1Tv + tmdbExtraTv)
                    .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                    .map { BrowseGridEntry.TvEntry(it, badgeLabel = badge) }

                interleaveEntries(movies, tvList)
            }

            is BrowseDestination.Genre -> {
                val adminMovies = firestoreMovies.filter {
                    it.genres.any { g -> g.equals(destination.genreName, ignoreCase = true) } &&
                        ReleaseEligibilityGate.isReleased(it.releaseDate, today)
                }
                val tmdbMovies = feed.extraMovies
                    .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                    .map { viewModel.tmdbDtoToMovie(it, genreMap) }

                val movies = if (activeFilter == "TV Shows") emptyList() else (adminMovies + tmdbMovies)
                    .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                    .map { BrowseGridEntry.MovieEntry(it, badgeLabel = null) }

                val adminTv = firestoreTv.filter {
                    it.genres.any { g -> g.equals(destination.genreName, ignoreCase = true) } &&
                        ReleaseEligibilityGate.isReleased(it.firstAirDate, today)
                }
                val tmdbTv = feed.extraTv
                    .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                    .map { viewModel.tmdbDtoToTv(it, genreMap) }

                val tvList = if (activeFilter == "Movies") emptyList() else (adminTv + tmdbTv)
                    .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                    .map { BrowseGridEntry.TvEntry(it, badgeLabel = "TV") }

                interleaveEntries(movies, tvList)
            }

            BrowseDestination.Anime -> {
                val adminMovies = firestoreMovies.filter {
                    AnimeCatalogPolicy.isAnimeCandidateMovie(it) &&
                        ReleaseEligibilityGate.isReleased(it.releaseDate, today)
                }
                val feedMoviesJaFirst = AnimeCatalogPolicy.mergeAndPrioritizeDtos(
                    japaneseItems = feed.extraMovies.filter { AnimeCatalogPolicy.isJapaneseLanguage(it.originalLanguage) },
                    fallbackAnimationItems = feed.extraMovies,
                )
                    .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                    .map { viewModel.tmdbDtoToMovie(it, genreMap) }
                val cachedTmdbAnimMovies = (
                    tmdb.trendingMovies +
                        tmdb.popularMovies +
                        tmdb.topRatedMovies +
                        tmdb.latestMovies
                    )
                    .filter { AnimeCatalogPolicy.isAnimeCandidateDto(it) }
                val cachedMoviesSorted = AnimeCatalogPolicy.mergeAndPrioritizeDtos(
                    japaneseItems = cachedTmdbAnimMovies.filter { AnimeCatalogPolicy.isJapaneseLanguage(it.originalLanguage) },
                    fallbackAnimationItems = cachedTmdbAnimMovies,
                )
                    .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                    .map { viewModel.tmdbDtoToMovie(it, genreMap) }

                val movies = if (activeFilter == "TV Shows") emptyList() else (
                    feedMoviesJaFirst + adminMovies + cachedMoviesSorted
                    )
                    .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
                    .map { BrowseGridEntry.MovieEntry(it, badgeLabel = "ANIME") }

                val adminTv = firestoreTv.filter {
                    AnimeCatalogPolicy.isAnimeCandidateTv(it) &&
                        ReleaseEligibilityGate.isReleased(it.firstAirDate, today)
                }
                val feedTvJaFirst = AnimeCatalogPolicy.mergeAndPrioritizeDtos(
                    japaneseItems = feed.extraTv.filter { AnimeCatalogPolicy.isJapaneseLanguage(it.originalLanguage) },
                    fallbackAnimationItems = feed.extraTv,
                )
                    .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                    .map { viewModel.tmdbDtoToTv(it, genreMap) }
                val cachedTmdbAnimTv = (
                    tmdb.trendingTv +
                        tmdb.popularTv +
                        tmdb.topRatedTv +
                        tmdb.latestTv
                    )
                    .filter { AnimeCatalogPolicy.isAnimeCandidateDto(it) }
                val cachedTvSorted = AnimeCatalogPolicy.mergeAndPrioritizeDtos(
                    japaneseItems = cachedTmdbAnimTv.filter { AnimeCatalogPolicy.isJapaneseLanguage(it.originalLanguage) },
                    fallbackAnimationItems = cachedTmdbAnimTv,
                )
                    .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                    .map { viewModel.tmdbDtoToTv(it, genreMap) }

                val tvList = if (activeFilter == "Movies") emptyList() else (
                    feedTvJaFirst + adminTv + cachedTvSorted
                    )
                    .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
                    .map { BrowseGridEntry.TvEntry(it, badgeLabel = "ANIME • TV") }

                interleaveEntries(tvList, movies)
            }

            BrowseDestination.Movies -> firestoreMovies
                .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                .map { BrowseGridEntry.MovieEntry(it, badgeLabel = null) }

            BrowseDestination.Tv -> firestoreTv
                .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                .map { BrowseGridEntry.TvEntry(it, badgeLabel = "TV") }
        }
        rawEntries.filter { entry ->
            when (entry) {
                is BrowseGridEntry.MovieEntry -> ContentSafetyFilter.shouldShowMovie(
                    movie = entry.movie,
                    kidsProfileEnabled = securityState.kidsProfileEnabled,
                    restrictAdultEnabled = securityState.restrictAdultEnabled,
                )
                is BrowseGridEntry.TvEntry -> ContentSafetyFilter.shouldShowTv(
                    series = entry.series,
                    kidsProfileEnabled = securityState.kidsProfileEnabled,
                    restrictAdultEnabled = securityState.restrictAdultEnabled,
                )
            }
        }
    }

    val hasMoreForFilter = when (activeFilter) {
        "Movies" -> feed.hasMoreMovies
        "TV Shows" -> feed.hasMoreTv
        else -> feed.hasMoreAny
    }
    val currentPageForFooter = when (activeFilter) {
        "Movies" -> feed.moviePage
        "TV Shows" -> feed.tvPage
        else -> maxOf(feed.moviePage, feed.tvPage)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .testTag("catalog_browse_screen"),
    ) {
        BrowsePageHeader(
            destination = destination,
            onBack = onBack,
        )

        if (supportsTypeFilter) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("All", "Movies", "TV Shows").forEach { type ->
                    GlassChip(
                        selected = activeFilter == type,
                        onClick = { onMediaTypeFilterChange(type) },
                        label = type,
                        testTag = "browse_filter_${type.lowercase(Locale.US).replace(' ', '_')}",
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        when {
            entries.isEmpty() && feed.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = palette.accentBright)
                        Text(
                            text = "Loading titles...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            entries.isEmpty() && !feed.error.isNullOrBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassCard(
                        modifier = Modifier.widthIn(max = 460.dp),
                        accentBorder = true,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = palette.accentBright,
                                modifier = Modifier.size(34.dp),
                            )
                            Text(
                                text = "Could not load titles",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = feed.error.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                            GlassButton(
                                onClick = { viewModel.loadMoreBrowseFeed(destination, activeFilter) },
                                accentGlow = true,
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", color = Color.White)
                            }
                        }
                    }
                }
            }

            entries.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                ) {
                    EmptyStateView(
                        title = "No Titles Available",
                        subtitle = "No released titles match this filter right now.",
                    )
                }
            }

            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = homeLayout.posterSize.gridMinDp.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(
                        items = entries,
                        key = { it.key },
                    ) { entry ->
                        when (entry) {
                            is BrowseGridEntry.MovieEntry -> {
                                PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.movie.adult),
                                    onClick = { onOpenMovie(entry.movie) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            is BrowseGridEntry.TvEntry -> {
                                PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.series.adult),
                                    onClick = { onOpenTv(entry.series) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    item(
                        key = "browse_load_more_footer",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        CatalogLoadMoreFooter(
                            isLoading = feed.isLoading,
                            hasMore = hasMoreForFilter,
                            currentPage = currentPageForFooter,
                            errorMessage = feed.error,
                            onLoadMore = { viewModel.loadMoreBrowseFeed(destination, activeFilter) },
                            testTag = "browse_load_more_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowsePageHeader(
    destination: BrowseDestination,
    onBack: () -> Unit,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(palette.glassSurface)
                .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.55f), CircleShape)
                .testTag("browse_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = palette.textPrimary,
            )
        }

        when (destination) {
            is BrowseDestination.Platform -> {
                val platform = OttPlatform.fromKey(destination.platformKey) ?: OttPlatform.NETFLIX
                Column(modifier = Modifier.weight(1f)) {
                    OttPlatformWordmark(platformKey = platform.key)
                    Text(
                        text = "Streaming provider availability • Curated for Cinetra",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            is BrowseDestination.Genre -> {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent.copy(alpha = 0.18f))
                            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = genreIconFor(destination.genreName),
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = destination.genreName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Movies & TV series in ${destination.genreName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            is BrowseDestination.Section -> {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.accent),
                    )
                    Column {
                        val headerTitle = if (destination.kind == HomeSectionKind.LANGUAGE && !destination.languageName.isNullOrBlank()) {
                            "${destination.title} • ${destination.languageName}"
                        } else {
                            destination.title
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!destination.subtitle.isNullOrBlank()) {
                            Text(
                                text = destination.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            BrowseDestination.Anime -> {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent.copy(alpha = 0.18f))
                            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Animation,
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Anime",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Anime movies & series • TMDB Animation",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            BrowseDestination.Movies -> {
                Text(
                    text = "Movies",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }

            BrowseDestination.Tv -> {
                Text(
                    text = "TV Shows",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun StandaloneSearchScreen(
    viewModel: MainViewModel,
    filterType: String,
    onFilterTypeChange: (String) -> Unit,
    genreFilter: String?,
    onGenreFilterChange: (String?) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
    autoFocus: Boolean = false,
    onAutoFocusConsumed: () -> Unit = {},
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onOpenAiChat: () -> Unit = {},
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val palette = CinetraTheme.palette
    val searchState by viewModel.searchUiState.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val providerSettings by viewModel.providerSettings.collectAsStateWithLifecycle()
    val searchContext = androidx.compose.ui.platform.LocalContext.current
    val aiScope = androidx.compose.runtime.rememberCoroutineScope()
    val aiClient = remember(searchContext) { com.example.ai.AiProxyClient(com.example.ai.AiLocalStore(searchContext)) }
    var aiSearchEnabled by remember { mutableStateOf(false) }
    var aiSearchStatus by remember { mutableStateOf<String?>(null) }
    var isAiParsing by remember { mutableStateOf(false) }

    val voiceController = rememberVoiceSearchController(
        onResult = { spokenQuery ->
            focusManager.clearFocus()
            onGenreFilterChange(null)
            viewModel.updateSearchQuery(spokenQuery, immediate = true, commitToHistory = true)
        },
        onMessage = { message ->
            viewModel.showMessage(message)
        },
    )

    LaunchedEffect(Unit) {
        // Keep ViewModel mediaFilter aligned with remembered parent tab state.
        viewModel.updateSearchMediaFilter(SearchMediaFilter.fromLegacy(filterType))
    }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
            onAutoFocusConsumed()
        }
    }

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val today = remember { java.time.LocalDate.now() }
    val trimmedQuery = searchState.query.trim()
    val parsedQuery = remember(trimmedQuery) { SmartSearchRanker.parseQuery(trimmedQuery) }
    val mediaFilter = searchState.mediaFilter

    val popularSuggestions: List<BrowseGridEntry> = remember(
        tmdb.trending,
        tmdb.popularMovies,
        firestoreMovies,
        genreMap,
        today,
        securityState,
    ) {
        val trendingMovies = viewModel.filterDtosForSafety(
            tmdb.trending.filter { it.resolvedMediaType == "movie" && ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
        ).map { BrowseGridEntry.MovieEntry(viewModel.tmdbDtoToMovie(it, genreMap), badgeLabel = "MOVIE") }
        val trendingTv = viewModel.filterDtosForSafety(
            tmdb.trending.filter { it.resolvedMediaType == "tv" && ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
        ).map { BrowseGridEntry.TvEntry(viewModel.tmdbDtoToTv(it, genreMap), badgeLabel = "TV") }
        val fallbackMovies = viewModel.filterMoviesForSafety(
            (firestoreMovies + tmdb.popularMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) })
                .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
        ).map { BrowseGridEntry.MovieEntry(it, badgeLabel = "MOVIE") }
        (interleaveEntries(trendingMovies, trendingTv) + fallbackMovies)
            .distinctBy { it.key }
            .take(12)
    }

    val trendingQueryTitles: List<String> = remember(tmdb.trending, tmdb.popularMovies, securityState) {
        viewModel.filterDtosForSafety(tmdb.trending + tmdb.popularMovies)
            .map { it.displayTitle }
            .filter { it.isNotBlank() }
            .distinct()
            .take(10)
    }

    // Build combined rankable pool (local Firestore + TMDB search/discover results) deduplicated by tmdbId + mediaType
    val rankedPairList: List<Pair<SearchRankableItem, BrowseGridEntry>> = remember(
        trimmedQuery,
        searchState.activeChip,
        firestoreMovies,
        firestoreTv,
        searchState.results,
        genreMap,
        mediaFilter,
        genreFilter,
        searchState.yearFilter,
        searchState.sortOption,
        securityState,
    ) {
        if (trimmedQuery.isBlank() && searchState.activeChip == null) return@remember emptyList()
        val currentChip = searchState.activeChip

        val byKey = LinkedHashMap<String, Pair<SearchRankableItem, BrowseGridEntry>>()

        val localMovieMatches = viewModel.filterMoviesForSafety(
            if (currentChip != null) {
                firestoreMovies.filter { m ->
                    SearchQuickTagsPolicy.isTrendingChip(currentChip) ||
                        currentChip.label.equals("Bangla", true) ||
                        m.genres.any { it.equals(currentChip.label, ignoreCase = true) }
                }
            } else {
                firestoreMovies.filter { m ->
                    SmartSearchRanker.scoreCandidate(
                        SearchRankableItem(
                            id = m.id,
                            tmdbId = m.tmdbId,
                            mediaType = "movie",
                            title = m.title,
                            year = m.releaseDate.take(4).toIntOrNull(),
                            rating = m.rating,
                            genres = m.genres,
                            hasImage = m.posterUrl.isNotBlank(),
                        ),
                        parsedQuery,
                    ) >= 200.0 || m.title.contains(parsedQuery.textQuery, ignoreCase = true)
                }
            }
        )
        localMovieMatches.forEach { movie ->
            val rankItem = SearchRankableItem(
                id = movie.id,
                tmdbId = movie.tmdbId,
                mediaType = "movie",
                title = movie.title,
                year = movie.releaseDate.take(4).toIntOrNull(),
                rating = movie.rating,
                popularity = if (movie.featured) 50.0 else 10.0,
                genres = movie.genres,
                hasImage = movie.posterUrl.isNotBlank(),
            )
            byKey.putIfAbsent(rankItem.dedupeKey, rankItem to BrowseGridEntry.MovieEntry(movie, badgeLabel = "MOVIE"))
        }

        val localTvMatches = viewModel.filterTvForSafety(
            if (currentChip != null) {
                firestoreTv.filter { s ->
                    SearchQuickTagsPolicy.isTrendingChip(currentChip) ||
                        currentChip.label.equals("Bangla", true) ||
                        s.genres.any { it.equals(currentChip.label, ignoreCase = true) }
                }
            } else {
                firestoreTv.filter { s ->
                    SmartSearchRanker.scoreCandidate(
                        SearchRankableItem(
                            id = s.id,
                            tmdbId = s.tmdbId,
                            mediaType = "tv",
                            title = s.title,
                            year = s.firstAirDate.take(4).toIntOrNull(),
                            rating = s.rating,
                            genres = s.genres,
                            hasImage = s.posterUrl.isNotBlank(),
                        ),
                        parsedQuery,
                    ) >= 200.0 || s.title.contains(parsedQuery.textQuery, ignoreCase = true)
                }
            }
        )
        localTvMatches.forEach { tv ->
            val rankItem = SearchRankableItem(
                id = tv.id,
                tmdbId = tv.tmdbId,
                mediaType = "tv",
                title = tv.title,
                year = tv.firstAirDate.take(4).toIntOrNull(),
                rating = tv.rating,
                popularity = if (tv.featured) 50.0 else 10.0,
                genres = tv.genres,
                hasImage = tv.posterUrl.isNotBlank(),
            )
            byKey.putIfAbsent(rankItem.dedupeKey, rankItem to BrowseGridEntry.TvEntry(tv, badgeLabel = "TV"))
        }

        viewModel.filterDtosForSafety(searchState.results).forEach { dto ->
            when (dto.resolvedMediaType) {
                "movie" -> {
                    val movie = viewModel.tmdbDtoToMovie(dto, genreMap)
                    val rankItem = SearchRankableItem(
                        id = movie.id,
                        tmdbId = dto.id,
                        mediaType = "movie",
                        title = dto.displayTitle,
                        originalTitle = dto.displayOriginalTitle,
                        year = dto.displayYear.toIntOrNull(),
                        rating = dto.voteAverage,
                        popularity = dto.popularity,
                        languageCode = dto.originalLanguage.orEmpty(),
                        genres = movie.genres,
                        hasImage = dto.posterPath != null || dto.backdropPath != null,
                    )
                    byKey.putIfAbsent(rankItem.dedupeKey, rankItem to BrowseGridEntry.MovieEntry(movie, badgeLabel = "MOVIE"))
                }
                "tv" -> {
                    val tv = viewModel.tmdbDtoToTv(dto, genreMap)
                    val rankItem = SearchRankableItem(
                        id = tv.id,
                        tmdbId = dto.id,
                        mediaType = "tv",
                        title = dto.displayTitle,
                        originalTitle = dto.displayOriginalTitle,
                        year = dto.displayYear.toIntOrNull(),
                        rating = dto.voteAverage,
                        popularity = dto.popularity,
                        languageCode = dto.originalLanguage.orEmpty(),
                        genres = tv.genres,
                        hasImage = dto.posterPath != null || dto.backdropPath != null,
                    )
                    byKey.putIfAbsent(rankItem.dedupeKey, rankItem to BrowseGridEntry.TvEntry(tv, badgeLabel = "TV"))
                }
            }
        }

        val sortedRankables = SmartSearchRanker.filterAndSort(
            items = byKey.values.map { it.first },
            mediaFilter = mediaFilter,
            genreFilter = genreFilter,
            yearFilter = searchState.yearFilter,
            sortOption = searchState.sortOption,
            parsedQuery = parsedQuery,
        )
        sortedRankables.mapNotNull { r -> byKey[r.dedupeKey] }
    }

    val rankedResults: List<BrowseGridEntry> = remember(rankedPairList) { rankedPairList.map { it.second } }

    val availableYears: List<Int> = remember(searchState.results) {
        searchState.results
            .mapNotNull { it.displayYear.toIntOrNull() }
            .distinct()
            .sortedDescending()
            .take(8)
    }

    // Show instant suggestions panel while typing a non-chip query
    val instantSuggestions = remember(searchState.suggestions, mediaFilter, trimmedQuery, securityState) {
        if (trimmedQuery.isBlank() || searchState.activeChip != null) {
            emptyList()
        } else {
            viewModel.filterDtosForSafety(searchState.suggestions)
                .filter { dto ->
                    when (mediaFilter) {
                        SearchMediaFilter.ALL -> dto.resolvedMediaType in setOf("movie", "tv", "person")
                        SearchMediaFilter.MOVIES -> dto.resolvedMediaType == "movie"
                        SearchMediaFilter.TV -> dto.resolvedMediaType == "tv"
                    }
                }
                .distinctBy { "${it.resolvedMediaType}_${it.id}" }
                .take(5)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .testTag("standalone_search_screen"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.glassSurface)
                    .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.55f), CircleShape)
                    .testTag("search_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.textPrimary,
                )
            }
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (searchState.activeChip != null) {
                StatusPill(label = searchState.activeChip!!.label.uppercase(Locale.US), color = palette.accentBright)
            }
            GlassChip(
                selected = aiSearchEnabled,
                onClick = {
                    aiSearchEnabled = !aiSearchEnabled
                    aiSearchStatus = if (aiSearchEnabled && !aiClient.isConfigured(providerSettings)) {
                        "AI unavailable — using normal keyword search."
                    } else null
                },
                label = "AI Search",
                testTag = "search_ai_mode_chip",
            )
            Spacer(modifier = Modifier.width(6.dp))
            GlassChip(
                selected = false,
                onClick = onOpenAiChat,
                label = "Ask AI",
                testTag = "search_open_ai_chat_chip",
            )
        }

        if (!aiSearchStatus.isNullOrBlank()) {
            Text(
                text = aiSearchStatus.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = palette.accentBright,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        DStyleSearchBarCard(
            query = searchState.query,
            activeChip = searchState.activeChip,
            isListening = voiceController.isListening,
            activeVoiceLocale = voiceController.activeLocale,
            focusRequester = focusRequester,
            onQueryChange = { viewModel.updateSearchQuery(it) },
            onSearch = {
                focusManager.clearFocus()
                val raw = searchState.query.trim()
                if (aiSearchEnabled && raw.isNotBlank() && aiClient.isConfigured(providerSettings)) {
                    isAiParsing = true
                    aiSearchStatus = "Understanding query..."
                    aiScope.launch {
                        when (val res = aiClient.parseSearchIntent(raw, providerSettings)) {
                            is com.example.ai.AiResult.Success -> {
                                val effective = com.example.ai.AiSearchIntentMapper.buildEffectiveQuery(res.data, raw)
                                aiSearchStatus = res.data.explanation.ifBlank { "Searching: $effective" }
                                if (res.data.mediaType != "all") {
                                    viewModel.updateSearchMediaFilter(SearchMediaFilter.fromLegacy(res.data.mediaType))
                                }
                                viewModel.updateSearchQuery(effective, immediate = true, commitToHistory = true)
                            }
                            is com.example.ai.AiResult.LimitReached -> {
                                aiSearchStatus = res.message
                                viewModel.updateSearchQuery(raw, immediate = true, commitToHistory = true)
                            }
                            is com.example.ai.AiResult.Unavailable -> {
                                aiSearchStatus = res.reason
                                viewModel.updateSearchQuery(raw, immediate = true, commitToHistory = true)
                            }
                            is com.example.ai.AiResult.Error -> {
                                aiSearchStatus = "AI unavailable — showing keyword results."
                                viewModel.updateSearchQuery(raw, immediate = true, commitToHistory = true)
                            }
                        }
                        isAiParsing = false
                    }
                } else {
                    if (aiSearchEnabled && raw.isNotBlank()) {
                        aiSearchStatus = "AI unavailable — showing keyword results."
                    }
                    viewModel.updateSearchQuery(raw, immediate = true, commitToHistory = true)
                }
            },
            onClear = {
                voiceController.stop()
                onGenreFilterChange(null)
                aiSearchStatus = null
                viewModel.clearSearchState()
            },
            onVoiceClick = {
                focusManager.clearFocus()
                voiceController.toggle()
            },
            onTagClick = { tag ->
                voiceController.stop()
                focusManager.clearFocus()
                onGenreFilterChange(null)
                viewModel.searchByQuickChip(tag.chip)
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (isAiParsing) {
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)),
                color = palette.accentBright,
                trackColor = palette.glassSurface,
            )
        }

        if (searchState.isLoading) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp)),
                color = palette.accentBright,
                trackColor = palette.glassSurface,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        SearchFilterSortBar(
            mediaFilter = mediaFilter,
            onMediaFilterChange = { next ->
                onFilterTypeChange(next.legacyKey)
                viewModel.updateSearchMediaFilter(next)
            },
            sortOption = searchState.sortOption,
            onSortOptionChange = { viewModel.updateSearchSortOption(it) },
            yearFilter = searchState.yearFilter,
            availableYears = availableYears,
            onYearFilterChange = { viewModel.updateSearchYearFilter(it) },
        )

        if (tmdb.genres.isNotEmpty() && trimmedQuery.isNotBlank() && searchState.activeChip == null) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tmdb.genres.take(10), key = { it.id }) { g ->
                    GlassChip(
                        selected = genreFilter.equals(g.name, ignoreCase = true),
                        onClick = { onGenreFilterChange(if (genreFilter == g.name) null else g.name) },
                        label = g.name,
                        testTag = "search_genre_filter_${g.id}",
                    )
                }
            }
        }

        if (searchState.isOffline) {
            Spacer(modifier = Modifier.height(8.dp))
            SearchOfflineBanner(
                message = "You're offline. Cached recent searches and trending titles remain available below.",
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            trimmedQuery.isBlank() && searchState.activeChip == null -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (searchHistory.isNotEmpty()) {
                        item(key = "history_section", span = { GridItemSpan(maxLineSpan) }) {
                            SearchHistorySection(
                                history = searchHistory,
                                onSelectQuery = { entry ->
                                    focusManager.clearFocus()
                                    viewModel.updateSearchQuery(entry.query, immediate = true, commitToHistory = true)
                                },
                                onDeleteOne = { entry -> viewModel.removeSearchHistoryItem(entry.query) },
                                onClearAll = { viewModel.clearSearchHistory() },
                            )
                        }
                    }

                    if (trendingQueryTitles.isNotEmpty()) {
                        item(key = "trending_pills", span = { GridItemSpan(maxLineSpan) }) {
                            TrendingQueryPillsRow(
                                trendingTitles = trendingQueryTitles,
                                onSelectTitle = { title ->
                                    focusManager.clearFocus()
                                    viewModel.updateSearchQuery(title, immediate = true, commitToHistory = true)
                                },
                            )
                        }
                    }

                    if (popularSuggestions.isNotEmpty()) {
                        item(key = "popular_header", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Popular Right Now",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        items(popularSuggestions, key = { "sug_${it.key}" }) { entry ->
                            when (entry) {
                                is BrowseGridEntry.MovieEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.movie.adult),
                                    onClick = { onOpenMovie(entry.movie) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                is BrowseGridEntry.TvEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.series.adult),
                                    onClick = { onOpenTv(entry.series) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            searchState.isLoading && rankedResults.isEmpty() && instantSuggestions.isEmpty() -> {
                SearchShimmerSkeleton()
            }

            !searchState.error.isNullOrBlank() && rankedResults.isEmpty() && instantSuggestions.isEmpty() -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 520.dp),
                            accentBorder = true,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(34.dp),
                                )
                                Text(
                                    text = if (searchState.isOffline) "You're Offline" else "Search Failed",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = searchState.error.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                                GlassButton(
                                    onClick = { viewModel.retrySearch() },
                                    accentGlow = true,
                                    modifier = Modifier.testTag("search_retry_button"),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry", color = Color.White)
                                }
                            }
                        }
                    }

                    if (searchState.isOffline && searchHistory.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SearchHistorySection(
                                history = searchHistory,
                                onSelectQuery = { viewModel.updateSearchQuery(it.query, immediate = true) },
                                onDeleteOne = { viewModel.removeSearchHistoryItem(it.query) },
                                onClearAll = { viewModel.clearSearchHistory() },
                            )
                        }
                    }

                    if (searchState.isOffline && popularSuggestions.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Cached Trending",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                        }
                        items(popularSuggestions.take(6), key = { "off_${it.key}" }) { entry ->
                            when (entry) {
                                is BrowseGridEntry.MovieEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    onClick = { onOpenMovie(entry.movie) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                is BrowseGridEntry.TvEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    onClick = { onOpenTv(entry.series) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            rankedResults.isEmpty() && instantSuggestions.isEmpty() -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SearchNoResultsCard(
                            query = trimmedQuery,
                            spellingSuggestion = searchState.spellingSuggestion,
                            onApplySuggestion = { suggested ->
                                viewModel.updateSearchQuery(suggested, immediate = true, commitToHistory = true)
                            },
                            onClearSearch = {
                                onGenreFilterChange(null)
                                viewModel.clearSearchState()
                            },
                        )
                    }
                    if (popularSuggestions.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Trending Instead",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                        }
                        items(popularSuggestions.take(6), key = { "empty_tr_${it.key}" }) { entry ->
                            when (entry) {
                                is BrowseGridEntry.MovieEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    onClick = { onOpenMovie(entry.movie) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                is BrowseGridEntry.TvEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    onClick = { onOpenTv(entry.series) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                val contentAlpha = if (searchState.isLoading) 0.72f else 1.0f
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.alpha(contentAlpha),
                ) {
                    if (instantSuggestions.isNotEmpty()) {
                        item(key = "instant_sug_header", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Instant Suggestions",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textSecondary,
                            )
                        }
                        item(key = "instant_sug_list", span = { GridItemSpan(maxLineSpan) }) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                instantSuggestions.forEach { dto ->
                                    InstantSuggestionRow(
                                        item = dto,
                                        query = trimmedQuery,
                                        genreMap = genreMap,
                                        onClick = {
                                            focusManager.clearFocus()
                                            when (dto.resolvedMediaType) {
                                                "movie" -> {
                                                    viewModel.recordSearchHistory(
                                                        query = trimmedQuery.ifBlank { dto.displayTitle },
                                                        resultType = "movie",
                                                        resultTitle = dto.displayTitle,
                                                        tmdbId = dto.id,
                                                    )
                                                    onOpenMovie(viewModel.tmdbDtoToMovie(dto, genreMap))
                                                }
                                                "tv" -> {
                                                    viewModel.recordSearchHistory(
                                                        query = trimmedQuery.ifBlank { dto.displayTitle },
                                                        resultType = "tv",
                                                        resultTitle = dto.displayTitle,
                                                        tmdbId = dto.id,
                                                    )
                                                    onOpenTv(viewModel.tmdbDtoToTv(dto, genreMap))
                                                }
                                                else -> {
                                                    // Person result: open top known-for title if available, otherwise search name.
                                                    val knownTop = dto.knownFor.firstOrNull {
                                                        it.resolvedMediaType in setOf("movie", "tv")
                                                    }
                                                    viewModel.recordSearchHistory(
                                                        query = dto.displayTitle,
                                                        resultType = "person",
                                                        resultTitle = knownTop?.displayTitle ?: dto.knownForDepartment,
                                                        tmdbId = dto.id,
                                                    )
                                                    if (knownTop?.resolvedMediaType == "movie") {
                                                        onOpenMovie(viewModel.tmdbDtoToMovie(knownTop, genreMap))
                                                    } else if (knownTop?.resolvedMediaType == "tv") {
                                                        onOpenTv(viewModel.tmdbDtoToTv(knownTop, genreMap))
                                                    } else {
                                                        viewModel.updateSearchQuery(dto.displayTitle, immediate = true, commitToHistory = true)
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (!searchState.spellingSuggestion.isNullOrBlank() && rankedResults.size <= 2) {
                        item(key = "did_you_mean_banner", span = { GridItemSpan(maxLineSpan) }) {
                            GlassChip(
                                selected = true,
                                onClick = {
                                    viewModel.updateSearchQuery(
                                        searchState.spellingSuggestion!!,
                                        immediate = true,
                                        commitToHistory = true,
                                    )
                                },
                                label = "Did you mean \"${searchState.spellingSuggestion}\"?",
                                testTag = "search_did_you_mean_inline",
                            )
                        }
                    }

                    if (rankedResults.isNotEmpty()) {
                        val topResult = rankedResults.first()
                        val restResults = rankedResults.drop(1)

                        item(
                            key = "top_result_${topResult.key}",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            TopSearchResultCard(
                                entry = topResult,
                                onClick = {
                                    focusManager.clearFocus()
                                    when (topResult) {
                                        is BrowseGridEntry.MovieEntry -> {
                                            viewModel.recordSearchHistory(
                                                query = trimmedQuery.ifBlank { topResult.title },
                                                resultType = "movie",
                                                resultTitle = topResult.title,
                                                tmdbId = topResult.movie.tmdbId,
                                            )
                                            onOpenMovie(topResult.movie)
                                        }
                                        is BrowseGridEntry.TvEntry -> {
                                            viewModel.recordSearchHistory(
                                                query = trimmedQuery.ifBlank { topResult.title },
                                                resultType = "tv",
                                                resultTitle = topResult.title,
                                                tmdbId = topResult.series.tmdbId,
                                            )
                                            onOpenTv(topResult.series)
                                        }
                                    }
                                },
                            )
                        }

                        items(restResults, key = { it.key }) { entry ->
                            when (entry) {
                                is BrowseGridEntry.MovieEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.movie.adult),
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.recordSearchHistory(
                                            query = trimmedQuery.ifBlank { entry.title },
                                            resultType = "movie",
                                            resultTitle = entry.title,
                                            tmdbId = entry.movie.tmdbId,
                                        )
                                        onOpenMovie(entry.movie)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                is BrowseGridEntry.TvEntry -> PosterCard(
                                    title = entry.title,
                                    posterUrl = entry.posterUrl,
                                    backdropUrl = entry.backdropUrl,
                                    rating = entry.rating,
                                    badgeLabel = entry.badgeLabel,
                                    year = entry.year,
                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.series.adult),
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.recordSearchHistory(
                                            query = trimmedQuery.ifBlank { entry.title },
                                            resultType = "tv",
                                            resultTitle = entry.title,
                                            tmdbId = entry.series.tmdbId,
                                        )
                                        onOpenTv(entry.series)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        item(
                            key = "search_load_more_footer",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            CatalogLoadMoreFooter(
                                isLoading = searchState.isLoadingMore,
                                hasMore = searchState.hasMorePages,
                                currentPage = searchState.page,
                                errorMessage = searchState.error.takeIf { rankedResults.isNotEmpty() },
                                onLoadMore = { viewModel.loadMoreSearchResults() },
                                testTag = "search_load_more_button",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopSearchResultCard(
    entry: BrowseGridEntry,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    GlassCard(
        accentBorder = true,
        contentPadding = PaddingValues(12.dp),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_top_result_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val topImageUrl = when (entry) {
                is BrowseGridEntry.MovieEntry -> entry.posterUrl.ifBlank { entry.backdropUrl }
                is BrowseGridEntry.TvEntry -> entry.posterUrl.ifBlank { entry.backdropUrl }
            }
            var topImageFailed by remember(topImageUrl) { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0E0E12))
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (topImageUrl.isNotBlank() && !topImageFailed) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val request = remember(topImageUrl, context) {
                        coil.request.ImageRequest.Builder(context)
                            .data(topImageUrl)
                            .placeholder(SharedR.drawable.ic_poster_placeholder)
                            .error(SharedR.drawable.ic_poster_placeholder)
                            .fallback(SharedR.drawable.ic_poster_placeholder)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = entry.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        onError = { topImageFailed = true },
                        onSuccess = { topImageFailed = false },
                    )
                } else {
                    BrandedPosterPlaceholder(
                        title = entry.title,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(label = "TOP RESULT", color = palette.accent)
                    StatusPill(label = entry.mediaTypeLabel, color = palette.textSecondary)
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    entry.year?.let { y ->
                        Text(
                            text = y,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                    if (entry.rating > 0.0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = palette.goldStar,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", entry.rating),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                        }
                    }
                }
                if (entry.overview.isNotBlank()) {
                    Text(
                        text = entry.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun interleaveEntries(
    movies: List<BrowseGridEntry>,
    tv: List<BrowseGridEntry>,
): List<BrowseGridEntry> = buildList {
    val maxCount = maxOf(movies.size, tv.size)
    for (i in 0 until maxCount) {
        movies.getOrNull(i)?.let { add(it) }
        tv.getOrNull(i)?.let { add(it) }
    }
}
