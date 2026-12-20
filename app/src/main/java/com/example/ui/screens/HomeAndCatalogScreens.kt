package com.example.ui.screens

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.sp
import com.cinetra.shared.model.OttPlatform
import com.cinetra.shared.tmdb.TmdbGenreDto
import com.cinetra.shared.util.ReleaseEligibilityGate
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.BrandedPosterPlaceholder
import com.cinetra.shared.ui.CinetraLogoBadge
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.GlassSearchBar
import com.cinetra.shared.ui.PosterCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.DailyRotation
import com.cinetra.shared.util.UiState
import com.example.data.ContinueWatchingItem
import com.example.data.ContinueWatchingKind
import com.example.data.New24HourEntry
import com.example.security.ContentSafetyFilter
import com.example.ui.tour.TourAnchorKey
import com.example.ui.tour.tourAnchor
import com.example.viewmodel.BrowseDestination
import com.example.viewmodel.HomeSectionKind
import com.example.viewmodel.MainViewModel
import java.util.Locale

// 15 static genres for Section 2 (Categories & Genres) — independent of network data
private val STATIC_GENRES = listOf(
    TmdbGenreDto(28, "Action"),
    TmdbGenreDto(12, "Adventure"),
    TmdbGenreDto(16, "Animation"),
    TmdbGenreDto(35, "Comedy"),
    TmdbGenreDto(80, "Crime"),
    TmdbGenreDto(99, "Documentary"),
    TmdbGenreDto(18, "Drama"),
    TmdbGenreDto(10751, "Family"),
    TmdbGenreDto(14, "Fantasy"),
    TmdbGenreDto(27, "Horror"),
    TmdbGenreDto(9648, "Mystery"),
    TmdbGenreDto(10749, "Romance"),
    TmdbGenreDto(878, "Science Fiction"),
    TmdbGenreDto(53, "Thriller"),
    TmdbGenreDto(10752, "War"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    listState: LazyListState = rememberLazyListState(),
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenSection: (BrowseDestination.Section) -> Unit,
    onOpenPlatform: (OttPlatform) -> Unit,
    onOpenGenre: (Int, String) -> Unit,
    onOpenSearchTab: () -> Unit,
    onHeroWatchClick: (Movie) -> Unit = onOpenMovie,
    onOpenNew24Hours: () -> Unit = {},
    onOpenHomeLayoutCustomize: () -> Unit = {},
    onOpenPrivateZone: () -> Unit = {},
    onOpenLiveSports: () -> Unit = {},
    onOpenAiChat: () -> Unit = {},
    onOpenMatchCentre: () -> Unit = {},
    onContinueWatchingClick: (ContinueWatchingItem) -> Unit = {},
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.ensureHomeFreshness()
    }

    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val bannersState by viewModel.bannersState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
    val genresState by viewModel.genresState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenreFilter.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val homeLayout by viewModel.homeLayout.collectAsStateWithLifecycle()
    val newIn24Hours by viewModel.newIn24Hours.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val continueWatchingItems by viewModel.continueWatchingItems.collectAsStateWithLifecycle()
    var quickActionTarget by remember { mutableStateOf<PosterQuickActionTarget?>(null) }
    var continueWatchingRemoveTarget by remember { mutableStateOf<ContinueWatchingItem?>(null) }
    val posterWidth = homeLayout.posterSize.widthDp.dp

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val banners = (bannersState as? UiState.Success)?.data.orEmpty()
    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val firestoreGenres = (genresState as? UiState.Success)?.data.orEmpty()
    val seenUpdateKeys by viewModel.seenUpdateKeys.collectAsStateWithLifecycle()
    val unseenUpdatesCount by viewModel.unseenUpdatesCount.collectAsStateWithLifecycle()
    val unseen24hCount = remember(newIn24Hours, seenUpdateKeys) {
        newIn24Hours.count { it.uniqueKey !in seenUpdateKeys }
    }
    val downloadsList by viewModel.allDownloads.collectAsStateWithLifecycle()
    val downloadsBadgeCount = downloadsList.size

    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val today = remember(tmdb.fetchedDate) { java.time.LocalDate.now() }
    val todayIso = remember(today) { today.toString() }
    val unreleasedUpcomingTmdbIds = remember(tmdb.upcomingMovies, today) {
        tmdb.upcomingMovies
            .filter { !ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
            .map { it.id }
            .toSet()
    }

    val tmdbTrendingMovies = remember(tmdb.trendingMovies, tmdb.trending, genreMap, today) {
        val raw = tmdb.trendingMovies.ifEmpty {
            tmdb.trending.filter { it.resolvedMediaType == "movie" }
        }
        raw
            .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
            .map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbTrendingTv = remember(tmdb.trendingTv, tmdb.trending, genreMap, today) {
        val raw = tmdb.trendingTv.ifEmpty {
            tmdb.trending.filter { it.resolvedMediaType == "tv" }
        }
        raw
            .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
            .map { viewModel.tmdbDtoToTv(it, genreMap) }
    }
    val tmdbPopularMovies = remember(tmdb.popularMovies, genreMap, today) {
        tmdb.popularMovies
            .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
            .map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbLatestMovies = remember(tmdb.latestMovies, genreMap, today) {
        tmdb.latestMovies
            .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
            .map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbTopRatedMovies = remember(tmdb.topRatedMovies, genreMap, today) {
        tmdb.topRatedMovies
            .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
            .map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbLatestTv = remember(tmdb.latestTv, genreMap, today) {
        tmdb.latestTv
            .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
            .map { viewModel.tmdbDtoToTv(it, genreMap) }
    }
    val tmdbPopularTv = remember(tmdb.popularTv, genreMap, today) {
        tmdb.popularTv
            .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
            .map { viewModel.tmdbDtoToTv(it, genreMap) }
    }

    fun filterMovies(list: List<Movie>): List<Movie> {
        val safe = list.filter {
            ContentSafetyFilter.shouldShowMovie(
                movie = it,
                kidsProfileEnabled = securityState.kidsProfileEnabled,
                restrictAdultEnabled = securityState.restrictAdultEnabled,
            )
        }
        return if (selectedGenre == null) safe else safe.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }
    }

    fun filterTv(list: List<TvSeries>): List<TvSeries> {
        val safe = list.filter {
            ContentSafetyFilter.shouldShowTv(
                series = it,
                kidsProfileEnabled = securityState.kidsProfileEnabled,
                restrictAdultEnabled = securityState.restrictAdultEnabled,
            )
        }
        return if (selectedGenre == null) safe else safe.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }
    }

    val rawCatalogCount = firestoreMovies.size +
        tmdbPopularMovies.size +
        tmdbTrendingMovies.size +
        tmdbLatestMovies.size +
        firestoreTv.size +
        tmdbPopularTv.size +
        tmdbLatestTv.size

    val filteredCatalogCount = remember(
        firestoreMovies,
        tmdbPopularMovies,
        tmdbTrendingMovies,
        tmdbLatestMovies,
        firestoreTv,
        tmdbPopularTv,
        tmdbLatestTv,
        securityState,
        selectedGenre,
    ) {
        (firestoreMovies + tmdbPopularMovies + tmdbTrendingMovies + tmdbLatestMovies).count { movie ->
            ContentSafetyFilter.shouldShowMovie(
                movie = movie,
                kidsProfileEnabled = securityState.kidsProfileEnabled,
                restrictAdultEnabled = securityState.restrictAdultEnabled,
            ) && (selectedGenre == null || movie.genres.any { it.equals(selectedGenre, true) })
        } + (firestoreTv + tmdbPopularTv + tmdbLatestTv).count { series ->
            ContentSafetyFilter.shouldShowTv(
                series = series,
                kidsProfileEnabled = securityState.kidsProfileEnabled,
                restrictAdultEnabled = securityState.restrictAdultEnabled,
            ) && (selectedGenre == null || series.genres.any { it.equals(selectedGenre, true) })
        }
    }

    LaunchedEffect(
        rawCatalogCount,
        filteredCatalogCount,
        securityState.kidsProfileEnabled,
        securityState.restrictAdultEnabled,
    ) {
        if (rawCatalogCount > 0 && filteredCatalogCount == 0) {
            viewModel.selfHealEmptyHomeIfNeeded(rawCatalogCount, filteredCatalogCount)
        }
    }

    var selectedOttPlatform by remember { mutableStateOf("netflix") }
    val selectedLanguage by viewModel.selectedLanguageFilter.collectAsStateWithLifecycle()
    val rawLangMovies by viewModel.languageMoviesState.collectAsStateWithLifecycle()
    val rawLangTv by viewModel.languageTvState.collectAsStateWithLifecycle()

    val languageList = remember {
        listOf(
            "en" to "English",
            "hi" to "Hindi",
            "bn" to "Bengali",
            "ta" to "Tamil",
            "te" to "Telugu",
            "ml" to "Malayalam",
            "kn" to "Kannada",
            "ko" to "Korean",
            "ja" to "Japanese",
            "es" to "Spanish",
            "fr" to "French",
            "zh" to "Chinese",
            "ar" to "Arabic",
        )
    }

    val palette = CinetraTheme.palette
    val pillBrush = Brush.verticalGradient(
        colors = if (palette.isDark) {
            listOf(Color(0xB3160A10), Color(0xCC0D0609))
        } else {
            listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.78f))
        }
    )
    val pullToRefreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = tmdb.isRefreshing,
        onRefresh = { viewModel.forceRefreshHome() },
        state = pullToRefreshState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_pull_to_refresh"),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = tmdb.isRefreshing,
                color = palette.accentBright,
                containerColor = palette.surface,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
            )
        },
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val brandTitle = settings.appName.trim().let {
                    if (it.isBlank() || it.equals("CINETRA", ignoreCase = true)) "Cinetra" else it
                }
                CinetraLogoBadge(
                    title = brandTitle,
                    subtitle = "STREAMING",
                )
                // Dark glass pill Search Bar in top header
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBrush)
                        .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenSearchTab)
                        .padding(horizontal = 12.dp)
                        .tourAnchor(TourAnchorKey.HOME_SEARCH_BAR)
                        .testTag("header_search_bar"),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = palette.accentBright,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "Search movies & series",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenNew24Hours,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(pillBrush)
                            .border(1.dp, palette.glassBorder, CircleShape)
                            .testTag("home_24h_button"),
                    ) {
                        BadgedBox(
                            badge = {
                                if (unseen24hCount > 0) {
                                    Badge(containerColor = palette.accent) {
                                        Text(unseen24hCount.coerceAtMost(99).toString(), color = palette.onAccent)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "New in 24 Hours",
                                tint = palette.accentBright,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenLocalLibrary,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(pillBrush)
                            .border(1.dp, palette.glassBorder, CircleShape)
                            .testTag("home_local_player_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = "Local Video Player",
                            tint = palette.accentBright,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(pillBrush)
                            .border(1.dp, palette.glassBorder, CircleShape)
                            .tourAnchor(TourAnchorKey.HOME_UPDATES_BELL)
                            .testTag("notifications_button"),
                    ) {
                        BadgedBox(
                            badge = {
                                if (unseenUpdatesCount > 0) {
                                    Badge(containerColor = palette.accent) {
                                        Text(unseenUpdatesCount.coerceAtMost(99).toString(), color = palette.onAccent)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Notifications",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }

        item(key = "home_quick_controls_bar") {
            val context = androidx.compose.ui.platform.LocalContext.current
            val visitWebsite = {
                try {
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.cinetra.site/"))
                    context.startActivity(intent)
                } catch (_: Exception) {
                    android.widget.Toast.makeText(context, "No browser found to open cinetra.site", android.widget.Toast.LENGTH_SHORT).show()
                }
                Unit
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (securityState.kidsProfileEnabled) {
                    item(key = "chip_kids_active") {
                        StatusPill(label = "KIDS PROFILE ON", color = palette.emerald)
                    }
                } else if (securityState.restrictAdultEnabled) {
                    item(key = "chip_adult_restricted") {
                        StatusPill(label = "18+ HIDDEN", color = palette.amber)
                    }
                }
                item(key = "chip_new_24h") {
                    GlassChip(
                        selected = false,
                        onClick = onOpenNew24Hours,
                        leadingIcon = Icons.Default.Schedule,
                        label = if (unseen24hCount > 0) "24H Updates ($unseen24hCount)" else "24H Updates",
                        testTag = "home_24h_chip",
                    )
                }
                item(key = "chip_live_sports") {
                    Box(modifier = Modifier.tourAnchor(TourAnchorKey.HOME_LIVE_SPORTS_CHIP)) {
                        GlassChip(
                            selected = false,
                            onClick = onOpenLiveSports,
                            leadingIcon = Icons.Default.LiveTv,
                            label = "Live Sports",
                            testTag = "home_live_sports_chip",
                        )
                    }
                }
                item(key = "chip_match_centre") {
                    GlassChip(
                        selected = false,
                        onClick = onOpenMatchCentre,
                        leadingIcon = Icons.Default.Schedule,
                        label = "Match Centre",
                        testTag = "home_match_centre_chip",
                    )
                }
                item(key = "chip_ai_assistant") {
                    GlassChip(
                        selected = false,
                        onClick = onOpenAiChat,
                        leadingIcon = Icons.Outlined.AutoAwesome,
                        label = "Cinetra AI",
                        testTag = "home_ai_assistant_chip",
                    )
                }
                item(key = "chip_customize_home") {
                    GlassChip(
                        selected = false,
                        onClick = onOpenHomeLayoutCustomize,
                        leadingIcon = Icons.Default.Tune,
                        label = "Customize Home",
                        testTag = "home_customize_layout_button",
                    )
                }
                item(key = "chip_website") {
                    GlassChip(
                        selected = false,
                        onClick = visitWebsite,
                        leadingIcon = Icons.Default.Public,
                        label = "cinetra.site",
                        testTag = "home_visit_website_button",
                    )
                }
                if (ContentSafetyFilter.isPrivateZoneAvailable(
                        showPrivateZone = securityState.showPrivateZone,
                        kidsProfileEnabled = securityState.kidsProfileEnabled,
                    )
                ) {
                    item(key = "chip_private_zone") {
                        GlassChip(
                            selected = false,
                            onClick = onOpenPrivateZone,
                            leadingIcon = Icons.Default.Lock,
                            label = "Private Zone",
                            testTag = "home_private_zone_chip",
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Ordered Sections customized by user (with Admin visibility flags respected)
        val effectiveSettings = settings.normalized()
        val sectionKeys = homeLayout.sectionOrder.filter { it !in homeLayout.hiddenSections }
        val heroShownAbove = "hero" in sectionKeys && effectiveSettings.heroEnabled
        var renderedCatalogSectionsCount = 0

        if (!heroShownAbove && continueWatchingItems.isNotEmpty()) {
            item(key = "sec_continue_watching_top") {
                ContinueWatchingHomeSection(
                    items = continueWatchingItems,
                    onItemClick = onContinueWatchingClick,
                    onRemoveClick = { item -> viewModel.removeContinueWatchingEntry(item) },
                    onItemLongClick = { item -> continueWatchingRemoveTarget = item },
                )
            }
        }

        val renderForYouSection: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            // Honest "For You" recommendations row (real catalogue items only)
            item(key = "sec_ai_for_you") {
                val contextForAi = androidx.compose.ui.platform.LocalContext.current
                val providerSettings by viewModel.providerSettings.collectAsStateWithLifecycle()
                val hasHistory = favorites.isNotEmpty() || watchlist.isNotEmpty() || continueWatchingItems.isNotEmpty()
                val poolMovies = remember(firestoreMovies, tmdbTrendingMovies, tmdbPopularMovies) {
                    (firestoreMovies + tmdbTrendingMovies + tmdbPopularMovies)
                        .distinctBy { it.tmdbId?.takeIf { id -> id > 0L } ?: it.title.hashCode().toLong() }
                        .take(24)
                }
                var recommendedMovies by remember(poolMovies, hasHistory) {
                    mutableStateOf(poolMovies.take(10))
                }
                var forYouSubtitle by remember(hasHistory) {
                    mutableStateOf(
                        if (hasHistory) "Based on your My List, Favorites & Watch History"
                        else "Popular trending picks"
                    )
                }
                LaunchedEffect(hasHistory, poolMovies, providerSettings.ai_proxy_url) {
                    if (!hasHistory || poolMovies.isEmpty()) return@LaunchedEffect
                    val favTitles = (favorites.map { it.title } + watchlist.map { it.title } + continueWatchingItems.map { it.title })
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(12)
                    val preferredGenres = poolMovies
                        .filter { m -> favTitles.any { it.equals(m.title, ignoreCase = true) } }
                        .flatMap { it.genres }
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.value }
                        .take(4)
                        .map { it.key }
                    val aiClient = com.example.ai.AiProxyClient(com.example.ai.AiLocalStore(contextForAi))
                    if (aiClient.isConfigured(providerSettings)) {
                        val candidates = poolMovies.map {
                            com.example.ai.SafeCatalogSummary(
                                id = (it.tmdbId ?: 0L).toInt(),
                                mediaType = "movie",
                                title = it.title,
                                genres = it.genres.joinToString(", "),
                                year = it.releaseDate.take(4),
                            )
                        }
                        when (val res = aiClient.getRecommendations(
                            preferredGenres = preferredGenres.joinToString(", "),
                            historyTitles = favTitles.joinToString(", "),
                            candidates = candidates,
                            settings = providerSettings,
                        )) {
                            is com.example.ai.AiResult.Success -> {
                                val matched = res.data.mapNotNull { rec ->
                                    poolMovies.firstOrNull {
                                        (rec.id > 0 && it.tmdbId == rec.id.toLong()) ||
                                            it.title.equals(rec.title, ignoreCase = true)
                                    }
                                }.distinctBy { it.title }
                                if (matched.isNotEmpty()) {
                                    recommendedMovies = matched
                                    val firstReason = res.data.firstOrNull { it.reason.isNotBlank() }?.reason
                                    if (!firstReason.isNullOrBlank()) forYouSubtitle = firstReason
                                }
                            }
                            else -> { /* Honest local fallback keeps real catalogue picks */ }
                        }
                    } else if (preferredGenres.isNotEmpty()) {
                        val genreMatched = poolMovies.filter { m ->
                            m.genres.any { g -> preferredGenres.any { pg -> pg.equals(g, ignoreCase = true) } }
                        }
                        if (genreMatched.isNotEmpty()) {
                            recommendedMovies = genreMatched.take(10)
                            forYouSubtitle = "Matches your favorite genres: ${preferredGenres.take(2).joinToString(", ")}"
                        }
                    }
                }
                if (recommendedMovies.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("home_for_you_section"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "For You",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = forYouSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = onOpenAiChat,
                                modifier = Modifier.testTag("home_for_you_ask_ai_button"),
                            ) {
                                Text("Ask AI", color = palette.accentBright)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(recommendedMovies, key = { it.id.ifBlank { it.title } }) { movie ->
                                com.cinetra.shared.ui.PosterCard(
                                    title = movie.title,
                                    posterUrl = movie.posterUrl,
                                    rating = movie.rating,
                                    onClick = { onOpenMovie(movie) },
                                    width = posterWidth,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!heroShownAbove) {
            renderForYouSection()
        }

        sectionKeys.forEach { sectionKey ->
            when (sectionKey) {
                // Section 1: Hero Banner (trending/movie/day top 10 shuffled daily -> take 5, strict release gate)
                "hero" -> if (effectiveSettings.heroEnabled) {
                    item(key = "sec_hero") {
                        val heroCollection = remember(
                            firestoreMovies,
                            tmdbTrendingMovies,
                            unreleasedUpcomingTmdbIds,
                            today,
                            securityState,
                        ) {
                            val safeAdmin = filterMovies(firestoreMovies)
                            val safeTrending = filterMovies(tmdbTrendingMovies)
                            val adminFeatured = safeAdmin
                                .filter { it.featured && ReleaseEligibilityGate.isHeroEligible(it, unreleasedUpcomingTmdbIds, today) }
                                .filter { it.backdropUrl.isNotBlank() }
                            val tmdbTop10Trending = safeTrending
                                .filter { ReleaseEligibilityGate.isHeroEligible(it, unreleasedUpcomingTmdbIds, today) }
                                .filter { it.backdropUrl.isNotBlank() }
                                .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: m.id }
                                .take(10)
                            val dailyRotatedTrending = DailyRotation.shuffleForDate(
                                items = tmdbTop10Trending,
                                date = today,
                                salt = "hero",
                            ).take(5)
                            val adminFallback = if (adminFeatured.isEmpty() && dailyRotatedTrending.isEmpty()) {
                                safeAdmin
                                    .filter { ReleaseEligibilityGate.isHeroEligible(it, unreleasedUpcomingTmdbIds, today) }
                                    .filter { it.backdropUrl.isNotBlank() }
                            } else {
                                emptyList()
                            }
                            (adminFeatured + dailyRotatedTrending + adminFallback)
                                .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: m.id }
                                .take(5)
                        }
                        HeroMovieBanner(
                            movies = heroCollection,
                            unreleasedUpcomingTmdbIds = unreleasedUpcomingTmdbIds,
                            onWatchClick = { movie -> onHeroWatchClick(movie) },
                            onDetailsClick = { movie -> onOpenMovie(movie) },
                        )
                    }
                    // Directly below hero banner (single instance, hides without gap if empty)
                    renderForYouSection()
                    if (continueWatchingItems.isNotEmpty()) {
                        item(key = "sec_continue_watching") {
                            ContinueWatchingHomeSection(
                                items = continueWatchingItems,
                                onItemClick = onContinueWatchingClick,
                                onRemoveClick = { item -> viewModel.removeContinueWatchingEntry(item) },
                                onItemLongClick = { item -> continueWatchingRemoveTarget = item },
                            )
                        }
                    }
                }

                // Section 2: Categories & Genres (dark frosted-glass rounded square tiles)
                "categories" -> {
                    item(key = "sec_categories") {
                        Column(modifier = Modifier.padding(top = 20.dp)) {
                            HomeSectionHeader(
                                title = "Categories & Genres",
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                modifier = Modifier.tourAnchor(TourAnchorKey.HOME_CATEGORIES_ROW),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (categories.isNotEmpty()) {
                                    items(categories, key = { "cat_${it.id}" }) { cat ->
                                        StatusPill(label = cat.name, color = palette.accent)
                                    }
                                }
                                items(STATIC_GENRES, key = { "genre_${it.id}" }) { genre ->
                                    val isSelected = selectedGenre.equals(genre.name, ignoreCase = true)
                                    GenreSquareGlassTile(
                                        label = genre.name,
                                        icon = genreIconFor(genre.name),
                                        selected = isSelected,
                                        onClick = {
                                            onOpenGenre(genre.id, genre.name)
                                        },
                                    )
                                }
                                if (ContentSafetyFilter.isPrivateZoneAvailable(
                                        showPrivateZone = securityState.showPrivateZone,
                                        kidsProfileEnabled = securityState.kidsProfileEnabled,
                                    )
                                ) {
                                    item(key = "genre_private_zone") {
                                        GenreSquareGlassTile(
                                            label = "Private Zone",
                                            icon = Icons.Outlined.Shield,
                                            selected = false,
                                            onClick = onOpenPrivateZone,
                                            testTag = "home_genre_private_zone_tile",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                "last_24h" -> if (newIn24Hours.isNotEmpty()) {
                    renderedCatalogSectionsCount++
                    item(key = "sec_last_24h") {
                        Column(modifier = Modifier.padding(top = 22.dp)) {
                            HomeSectionHeader(
                                title = "New in 24 Hours",
                                subtitle = "Fresh additions & releases dated today",
                                onSeeAll = onOpenNew24Hours,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(newIn24Hours.take(20), key = { _, it -> "h24_${it.uniqueKey}" }) { index, entry ->
                                    val posterAnchorModifier = if (index == 0) {
                                        Modifier.tourAnchor(TourAnchorKey.HOME_POSTER_CARD)
                                    } else {
                                        Modifier
                                    }
                                    when (entry) {
                                        is New24HourEntry.MovieItem -> PosterCard(
                                            title = entry.movie.title,
                                            posterUrl = entry.movie.posterUrl,
                                            backdropUrl = entry.movie.backdropUrl,
                                            rating = entry.movie.rating,
                                            badgeLabel = "24H",
                                            year = entry.movie.releaseDate.take(4).ifBlank { null },
                                            width = posterWidth,
                                            showAdultBadge = viewModel.shouldShowAdultBadge(entry.movie.adult),
                                            modifier = posterAnchorModifier,
                                            onClick = { onOpenMovie(entry.movie) },
                                            onLongClick = {
                                                quickActionTarget = PosterQuickActionTarget(
                                                    mediaType = "movie",
                                                    targetId = entry.movie.id,
                                                    title = entry.movie.title,
                                                    posterUrl = entry.movie.posterUrl,
                                                    rating = entry.movie.rating,
                                                    onOpenDetails = { onOpenMovie(entry.movie) },
                                                )
                                            },
                                        )
                                        is New24HourEntry.TvItem -> PosterCard(
                                            title = entry.series.title,
                                            posterUrl = entry.series.posterUrl,
                                            backdropUrl = entry.series.backdropUrl,
                                            rating = entry.series.rating,
                                            badgeLabel = "24H TV",
                                            year = entry.series.firstAirDate.take(4).ifBlank { null },
                                            width = posterWidth,
                                            showAdultBadge = viewModel.shouldShowAdultBadge(entry.series.adult),
                                            modifier = posterAnchorModifier,
                                            onClick = { onOpenTv(entry.series) },
                                            onLongClick = {
                                                quickActionTarget = PosterQuickActionTarget(
                                                    mediaType = "tv",
                                                    targetId = entry.series.id,
                                                    title = entry.series.title,
                                                    posterUrl = entry.series.posterUrl,
                                                    rating = entry.series.rating,
                                                    onOpenDetails = { onOpenTv(entry.series) },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 3: Latest Releases (rolling date window, newest first, NOT shuffled)
                "latest" -> if (effectiveSettings.latestEnabled) {
                    val latestReleasedMovies = filterMovies(
                        (firestoreMovies.filter { it.latest && ReleaseEligibilityGate.isReleased(it.releaseDate, today) } + tmdbLatestMovies)
                            .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: m.id }
                            .sortedByDescending { it.releaseDate }
                    )
                    val latestReleasedTv = filterTv(
                        (firestoreTv.filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) } + tmdbLatestTv)
                            .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: tv.id }
                            .sortedByDescending { it.firstAirDate }
                    )
                    if (latestReleasedMovies.isNotEmpty()) {
                        renderedCatalogSectionsCount++
                        item(key = "sec_latest_movies") {
                            MovieRowSection(
                                title = "Latest Releases",
                                movies = latestReleasedMovies,
                                badgeLabel = "NEW",
                                posterWidth = posterWidth,
                                anchorFirstPoster = newIn24Hours.isEmpty(),
                                showAdultBadge = { viewModel.shouldShowAdultBadge(it.adult) },
                                onSeeAll = {
                                    onOpenSection(
                                        BrowseDestination.Section(
                                            kind = HomeSectionKind.LATEST_MOVIES,
                                            title = "Latest Releases",
                                            subtitle = "Recently released movies on Cinetra",
                                        )
                                    )
                                },
                                onOpenMovie = onOpenMovie,
                                onLongClickMovie = { movie ->
                                    quickActionTarget = PosterQuickActionTarget(
                                        mediaType = "movie",
                                        targetId = movie.id,
                                        title = movie.title,
                                        posterUrl = movie.posterUrl,
                                        rating = movie.rating,
                                        onOpenDetails = { onOpenMovie(movie) },
                                    )
                                },
                            )
                        }
                    }
                    if (latestReleasedTv.isNotEmpty()) {
                        renderedCatalogSectionsCount++
                        item(key = "sec_latest_tv") {
                            TvRowSection(
                                title = "Latest TV Series",
                                seriesList = latestReleasedTv,
                                posterWidth = posterWidth,
                                showAdultBadge = { viewModel.shouldShowAdultBadge(it.adult) },
                                onSeeAll = {
                                    onOpenSection(
                                        BrowseDestination.Section(
                                            kind = HomeSectionKind.LATEST_TV,
                                            title = "Latest TV Series",
                                            subtitle = "Newly premiered & currently airing series",
                                        )
                                    )
                                },
                                onOpenTv = onOpenTv,
                                onLongClickTv = { series ->
                                    quickActionTarget = PosterQuickActionTarget(
                                        mediaType = "tv",
                                        targetId = series.id,
                                        title = series.title,
                                        posterUrl = series.posterUrl,
                                        rating = series.rating,
                                        onOpenDetails = { onOpenTv(series) },
                                    )
                                },
                            )
                        }
                    }
                }

                // Section 4: Popular Movies & Popular TV Series (TMDB daily trending + daily rotation)
                "popular_movies_series", "trending", "popular_movies", "popular_tv" -> if (effectiveSettings.trendingEnabled) {
                    val adminPopularMovies = filterMovies(
                        firestoreMovies.filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                    )
                    val dailyTmdbPopularMovies = DailyRotation.shuffleForDate(
                        items = filterMovies(tmdbTrendingMovies.ifEmpty { tmdbPopularMovies }),
                        date = today,
                        salt = "popular_movies",
                    )
                    val popularMovies = (adminPopularMovies + dailyTmdbPopularMovies)
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: m.id }

                    val adminPopularTv = filterTv(
                        firestoreTv.filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                    )
                    val dailyTmdbPopularTv = DailyRotation.shuffleForDate(
                        items = filterTv(tmdbTrendingTv.ifEmpty { tmdbPopularTv }),
                        date = today,
                        salt = "popular_tv",
                    )
                    val popularTv = (adminPopularTv + dailyTmdbPopularTv)
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: tv.id }
                    if (popularMovies.isNotEmpty()) {
                        renderedCatalogSectionsCount++
                        item(key = "sec_popular_movies") {
                            MovieRowSection(
                                title = "Popular Movies",
                                movies = popularMovies,
                                badgeLabel = "HOT",
                                posterWidth = posterWidth,
                                showAdultBadge = { viewModel.shouldShowAdultBadge(it.adult) },
                                onSeeAll = {
                                    onOpenSection(
                                        BrowseDestination.Section(
                                            kind = HomeSectionKind.POPULAR_MOVIES,
                                            title = "Popular Movies",
                                            subtitle = "Popular cinema on Cinetra",
                                        )
                                    )
                                },
                                onOpenMovie = onOpenMovie,
                                onLongClickMovie = { movie ->
                                    quickActionTarget = PosterQuickActionTarget(
                                        mediaType = "movie",
                                        targetId = movie.id,
                                        title = movie.title,
                                        posterUrl = movie.posterUrl,
                                        rating = movie.rating,
                                        onOpenDetails = { onOpenMovie(movie) },
                                    )
                                },
                            )
                        }
                    }
                    if (popularTv.isNotEmpty()) {
                        renderedCatalogSectionsCount++
                        item(key = "sec_popular_tv_series") {
                            TvRowSection(
                                title = "Popular TV Series",
                                seriesList = popularTv,
                                posterWidth = posterWidth,
                                showAdultBadge = { viewModel.shouldShowAdultBadge(it.adult) },
                                onSeeAll = {
                                    onOpenSection(
                                        BrowseDestination.Section(
                                            kind = HomeSectionKind.POPULAR_TV,
                                            title = "Popular TV Series",
                                            subtitle = "Popular series on Cinetra",
                                        )
                                    )
                                },
                                onOpenTv = onOpenTv,
                                onLongClickTv = { series ->
                                    quickActionTarget = PosterQuickActionTarget(
                                        mediaType = "tv",
                                        targetId = series.id,
                                        title = series.title,
                                        posterUrl = series.posterUrl,
                                        rating = series.rating,
                                        onOpenDetails = { onOpenTv(series) },
                                    )
                                },
                            )
                        }
                    }
                }

                // Section 5: Trending on OTT (TMDB watch-provider availability + Admin curation across 9 platforms)
                "ott_trending" -> if (effectiveSettings.ottTrendingEnabled) {
                    val activePlatform = OttPlatform.fromKey(selectedOttPlatform) ?: OttPlatform.NETFLIX
                    val adminOttMovies = filterMovies(
                        firestoreMovies.filter {
                            it.ottPlatform.equals(activePlatform.key, ignoreCase = true) &&
                                ReleaseEligibilityGate.isReleased(it.releaseDate, today)
                        }
                    )
                    val adminOttTv = filterTv(
                        firestoreTv.filter {
                            it.ottPlatform.equals(activePlatform.key, ignoreCase = true) &&
                                ReleaseEligibilityGate.isReleased(it.firstAirDate, today)
                        }
                    )
                    val rawTmdbOttMovies = tmdb.ottMoviesByPlatform[activePlatform.key]?.takeIf { it.isNotEmpty() } ?: when (activePlatform.key) {
                        OttPlatform.NETFLIX.key -> tmdb.netflixMovies
                        OttPlatform.PRIME.key -> tmdb.primeMovies
                        OttPlatform.DISNEY.key -> tmdb.disneyMovies
                        else -> emptyList()
                    }
                    val tmdbOttMovies = DailyRotation.shuffleForDate(
                        items = filterMovies(
                            rawTmdbOttMovies
                                .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
                                .map { viewModel.tmdbDtoToMovie(it, genreMap) }
                        ),
                        date = today,
                        salt = "ott_${activePlatform.key}_movies",
                    )
                    val tmdbOttTv = DailyRotation.shuffleForDate(
                        items = filterTv(
                            tmdb.ottTvByPlatform[activePlatform.key].orEmpty()
                                .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
                                .map { viewModel.tmdbDtoToTv(it, genreMap) }
                        ),
                        date = today,
                        salt = "ott_${activePlatform.key}_tv",
                    )

                    val mergedOttMovies = (adminOttMovies + tmdbOttMovies)
                        .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: m.id }
                    val mergedOttTv = (adminOttTv + tmdbOttTv)
                        .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: tv.id }

                    val ottItems: List<OttMediaEntry> = buildList {
                        val maxCount = maxOf(mergedOttMovies.size, mergedOttTv.size)
                        for (i in 0 until maxCount) {
                            mergedOttMovies.getOrNull(i)?.let { add(OttMediaEntry.MovieItem(it)) }
                            mergedOttTv.getOrNull(i)?.let { add(OttMediaEntry.TvItem(it)) }
                        }
                    }
                    if (ottItems.isNotEmpty()) renderedCatalogSectionsCount++

                    item(key = "sec_ott_trending") {
                        Column(modifier = Modifier.padding(top = 22.dp)) {
                            HomeSectionHeader(
                                title = "Trending on OTT",
                                subtitle = "Popular streaming provider availability • Curated for Cinetra",
                                onSeeAll = { onOpenPlatform(activePlatform) },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(OttPlatform.all, key = { it.key }) { platform ->
                                    OttPlatformGlassTile(
                                        platformKey = platform.key,
                                        selected = activePlatform.key == platform.key,
                                        onClick = {
                                            selectedOttPlatform = platform.key
                                            onOpenPlatform(platform)
                                        },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            if (ottItems.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(ottItems, key = { "ott_${activePlatform.key}_${it.uniqueKey}" }) { entry ->
                                        when (entry) {
                                            is OttMediaEntry.MovieItem -> {
                                                PosterCard(
                                                    title = entry.movie.title,
                                                    posterUrl = entry.movie.posterUrl,
                                                    backdropUrl = entry.movie.backdropUrl,
                                                    rating = entry.movie.rating,
                                                    badgeLabel = activePlatform.badgeLabel,
                                                    year = entry.movie.releaseDate.take(4).ifBlank { null },
                                                    width = posterWidth,
                                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.movie.adult),
                                                    onClick = { onOpenMovie(entry.movie) },
                                                    onLongClick = {
                                                        quickActionTarget = PosterQuickActionTarget(
                                                            mediaType = "movie",
                                                            targetId = entry.movie.id,
                                                            title = entry.movie.title,
                                                            posterUrl = entry.movie.posterUrl,
                                                            rating = entry.movie.rating,
                                                            onOpenDetails = { onOpenMovie(entry.movie) },
                                                        )
                                                    },
                                                )
                                            }
                                            is OttMediaEntry.TvItem -> {
                                                PosterCard(
                                                    title = entry.series.title,
                                                    posterUrl = entry.series.posterUrl,
                                                    backdropUrl = entry.series.backdropUrl,
                                                    rating = entry.series.rating,
                                                    badgeLabel = activePlatform.badgeLabel,
                                                    year = entry.series.firstAirDate.take(4).ifBlank { null },
                                                    width = posterWidth,
                                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.series.adult),
                                                    onClick = { onOpenTv(entry.series) },
                                                    onLongClick = {
                                                        quickActionTarget = PosterQuickActionTarget(
                                                            mediaType = "tv",
                                                            targetId = entry.series.id,
                                                            title = entry.series.title,
                                                            posterUrl = entry.series.posterUrl,
                                                            rating = entry.series.rating,
                                                            onOpenDetails = { onOpenTv(entry.series) },
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (!tmdb.isLoading) {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    if (!tmdb.error.isNullOrBlank()) {
                                        EmptyStateView(
                                            title = "Unable to Load ${activePlatform.displayName}",
                                            subtitle = tmdb.error ?: "Unable to fetch titles right now. Please try again.",
                                        )
                                    } else {
                                        EmptyStateView(
                                            title = "No ${activePlatform.displayName} Titles",
                                            subtitle = "No available titles found on ${activePlatform.displayName} after checking multiple regions and filters.",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 6: Top 10 Movies (numbered 1–10, oversized ranking numbers, admin-curated taking precedence)
                "top_10_movies", "top_rated" -> if (effectiveSettings.top10MoviesEnabled) {
                    val adminTop10 = filterMovies(firestoreMovies.filter { it.top10Rank in 1..10 && ReleaseEligibilityGate.isReleased(it.releaseDate, today) }).sortedBy { it.top10Rank }
                    val sourceFallback = filterMovies((tmdbTopRatedMovies + tmdbTrendingMovies).filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }).distinctBy { it.id }
                    val top10Items = (adminTop10 + sourceFallback).distinctBy { it.id }.take(10)
                    if (top10Items.isNotEmpty()) {
                        renderedCatalogSectionsCount++
                        item(key = "sec_top_10_movies") {
                            Top10RowSection(
                                title = "Top 10 Movies Today",
                                subtitle = "Top ranked cinema on Cinetra",
                                movies = top10Items,
                                onSeeAll = {
                                    onOpenSection(
                                        BrowseDestination.Section(
                                            kind = HomeSectionKind.TOP_10_MOVIES,
                                            title = "Top 10 Movies Today",
                                            subtitle = "Top ranked cinema on Cinetra",
                                        )
                                    )
                                },
                                onOpenMovie = onOpenMovie,
                            )
                        }
                    }
                }

                // Section 7: Top 10 Series (numbered 1–10, oversized ranking numbers)
                "top_10_series", "recommended" -> if (effectiveSettings.top10TvEnabled) {
                    val adminTop10Tv = filterTv(firestoreTv.filter { it.top10Rank in 1..10 && ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }).sortedBy { it.top10Rank }
                    val sourceFallback = filterTv((tmdb.topRatedTv.map { viewModel.tmdbDtoToTv(it, genreMap) } + tmdbPopularTv).filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }).distinctBy { it.id }
                    val top10TvItems = (adminTop10Tv + sourceFallback).distinctBy { it.id }.take(10)
                    if (top10TvItems.isNotEmpty()) {
                        renderedCatalogSectionsCount++
                        item(key = "sec_top_10_series") {
                            Top10TvRowSection(
                                title = "Top 10 TV Shows Today",
                                subtitle = "Top ranked series on Cinetra",
                                seriesList = top10TvItems,
                                onSeeAll = {
                                    onOpenSection(
                                        BrowseDestination.Section(
                                            kind = HomeSectionKind.TOP_10_TV,
                                            title = "Top 10 TV Shows Today",
                                            subtitle = "Top ranked series on Cinetra",
                                        )
                                    )
                                },
                                onOpenTv = onOpenTv,
                            )
                        }
                    }
                }

                // Section 8: Browse by Language (Bengali, Hindi, English, Tamil, Telugu, Malayalam, Kannada, Korean, Japanese, Spanish, French, Chinese, Arabic)
                "browse_language" -> if (effectiveSettings.languageBrowseEnabled) {
                    val langMovies = filterMovies(rawLangMovies.filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }.map { viewModel.tmdbDtoToMovie(it, genreMap) })
                    val langTv = filterTv(rawLangTv.filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }.map { viewModel.tmdbDtoToTv(it, genreMap) })
                    val combinedLangItems = (langMovies + langTv.map { tv ->
                        Movie(
                            id = tv.id,
                            tmdbId = tv.tmdbId,
                            title = tv.title,
                            overview = tv.overview,
                            posterUrl = tv.posterUrl,
                            backdropUrl = tv.backdropUrl,
                            rating = tv.rating,
                            releaseDate = tv.firstAirDate,
                            genres = tv.genres,
                            published = true,
                            adult = tv.adult,
                        )
                    }).distinctBy { it.title }
                    if (combinedLangItems.isNotEmpty()) renderedCatalogSectionsCount++

                    item(key = "sec_browse_language") {
                        Column(modifier = Modifier.padding(top = 22.dp)) {
                            HomeSectionHeader(
                                title = "Browse by Language",
                                subtitle = "Explore cinema from across the globe",
                                onSeeAll = {
                                    val langName = languageList.firstOrNull { it.first == selectedLanguage }?.second
                                        ?: selectedLanguage.uppercase(Locale.US)
                                    onOpenSection(
                                        BrowseDestination.Section(
                                            kind = HomeSectionKind.LANGUAGE,
                                            title = "Browse by Language",
                                            subtitle = "Explore cinema from across the globe",
                                            languageCode = selectedLanguage,
                                            languageName = langName,
                                        )
                                    )
                                },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(languageList, key = { it.first }) { (code, name) ->
                                    val isSelected = selectedLanguage == code
                                    GlassChip(
                                        selected = isSelected,
                                        onClick = { viewModel.setLanguageFilter(code) },
                                        label = name,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            if (combinedLangItems.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(combinedLangItems, key = { "lang_${selectedLanguage}_${it.id}" }) { movie ->
                                        PosterCard(
                                            title = movie.title,
                                            posterUrl = movie.posterUrl,
                                            backdropUrl = movie.backdropUrl,
                                            rating = movie.rating,
                                            badgeLabel = selectedLanguage.uppercase(),
                                            year = movie.releaseDate.take(4).ifBlank { null },
                                            width = posterWidth,
                                            showAdultBadge = viewModel.shouldShowAdultBadge(movie.adult),
                                            onClick = { onOpenMovie(movie) },
                                            onLongClick = {
                                                quickActionTarget = PosterQuickActionTarget(
                                                    mediaType = "movie",
                                                    targetId = movie.id,
                                                    title = movie.title,
                                                    posterUrl = movie.posterUrl,
                                                    rating = movie.rating,
                                                    onOpenDetails = { onOpenMovie(movie) },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 9: Upcoming Movies & Series (chronological, release dates shown; includes Admin unreleased titles)
                "upcoming" -> if (effectiveSettings.upcomingEnabled) {
                    val adminUpcomingMovies = filterMovies(firestoreMovies.filter { ReleaseEligibilityGate.isUpcoming(it.releaseDate, today) })
                    val adminUpcomingTv = filterTv(firestoreTv.filter { ReleaseEligibilityGate.isUpcoming(it.firstAirDate, today) })
                    val upM = filterMovies(tmdb.upcomingMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) })
                    val upT = filterTv(tmdb.upcomingTv.map { viewModel.tmdbDtoToTv(it, genreMap) })
                    val upcomingEntries = (
                        (adminUpcomingMovies + upM).filter { ReleaseEligibilityGate.isUpcoming(it.releaseDate, today) }
                            .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: m.id }
                            .map { OttMediaEntry.MovieItem(it) } +
                            (adminUpcomingTv + upT).filter { ReleaseEligibilityGate.isUpcoming(it.firstAirDate, today) }
                                .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: tv.id }
                                .map { OttMediaEntry.TvItem(it) }
                        ).sortedBy { entry ->
                            when (entry) {
                                is OttMediaEntry.MovieItem -> entry.movie.releaseDate.ifBlank { "9999-99-99" }
                                is OttMediaEntry.TvItem -> entry.series.firstAirDate.ifBlank { "9999-99-99" }
                            }
                        }

                    if (upcomingEntries.isNotEmpty()) {
                        renderedCatalogSectionsCount++
                        item(key = "sec_upcoming") {
                            Column(modifier = Modifier.padding(top = 22.dp)) {
                                HomeSectionHeader(
                                    title = "Upcoming Movies & Series",
                                    subtitle = "Coming soon to theaters & streaming • Chronological order",
                                    onSeeAll = {
                                        onOpenSection(
                                            BrowseDestination.Section(
                                                kind = HomeSectionKind.UPCOMING,
                                                title = "Upcoming Movies & Series",
                                                subtitle = "Coming soon to theaters & streaming",
                                            )
                                        )
                                    },
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(upcomingEntries, key = { "up_${it.uniqueKey}" }) { entry ->
                                        when (entry) {
                                            is OttMediaEntry.MovieItem -> {
                                                val displayBadge = entry.movie.releaseDate.take(10).ifBlank { "COMING SOON" }
                                                PosterCard(
                                                    title = entry.movie.title,
                                                    posterUrl = entry.movie.posterUrl,
                                                    backdropUrl = entry.movie.backdropUrl,
                                                    rating = entry.movie.rating,
                                                    badgeLabel = displayBadge,
                                                    year = entry.movie.releaseDate.take(4).ifBlank { null },
                                                    width = posterWidth,
                                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.movie.adult),
                                                    onClick = { onOpenMovie(entry.movie) },
                                                    onLongClick = {
                                                        quickActionTarget = PosterQuickActionTarget(
                                                            mediaType = "movie",
                                                            targetId = entry.movie.id,
                                                            title = entry.movie.title,
                                                            posterUrl = entry.movie.posterUrl,
                                                            rating = entry.movie.rating,
                                                            onOpenDetails = { onOpenMovie(entry.movie) },
                                                        )
                                                    },
                                                )
                                            }
                                            is OttMediaEntry.TvItem -> {
                                                val displayBadge = entry.series.firstAirDate.take(10).ifBlank { "COMING SOON" }
                                                PosterCard(
                                                    title = entry.series.title,
                                                    posterUrl = entry.series.posterUrl,
                                                    backdropUrl = entry.series.backdropUrl,
                                                    rating = entry.series.rating,
                                                    badgeLabel = displayBadge,
                                                    year = entry.series.firstAirDate.take(4).ifBlank { null },
                                                    width = posterWidth,
                                                    showAdultBadge = viewModel.shouldShowAdultBadge(entry.series.adult),
                                                    onClick = { onOpenTv(entry.series) },
                                                    onLongClick = {
                                                        quickActionTarget = PosterQuickActionTarget(
                                                            mediaType = "tv",
                                                            targetId = entry.series.id,
                                                            title = entry.series.title,
                                                            posterUrl = entry.series.posterUrl,
                                                            rating = entry.series.rating,
                                                            onOpenDetails = { onOpenTv(entry.series) },
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rawCatalogCount == 0 && !tmdb.isLoading && !tmdb.isRefreshing) {
            item(key = "home_empty_catalog_fallback") {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EmptyStateView(
                        title = "Catalog Ready",
                        subtitle = tmdb.error ?: "Unable to load TMDB movies right now. Check your connection and retry.",
                    )
                    Button(
                        onClick = { viewModel.forceRefreshHome() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_retry_catalog_button"),
                    ) {
                        Text("Retry Loading Catalog")
                    }
                }
            }
        } else if (rawCatalogCount > 0 && renderedCatalogSectionsCount == 0) {
            item(key = "home_filtered_empty_fallback") {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EmptyStateView(
                        title = "Movies Hidden by Filters or Layout",
                        subtitle = if (securityState.kidsProfileEnabled) {
                            "Kids Profile or Home section settings hid all catalog rows."
                        } else {
                            "Home sections or filters hid all movies. Reset Home layout & filters to show all movies."
                        },
                    )
                    Button(
                        onClick = { viewModel.resetHomeSafetyAndLayoutFilters() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_reset_filters_button"),
                    ) {
                        Text("Show All Movies & Reset Home")
                    }
                }
            }
        }
    }
    }

    continueWatchingRemoveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { continueWatchingRemoveTarget = null },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "Remove from Continue Watching?",
                    color = palette.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = if (target.kind == ContinueWatchingKind.BUILT_IN_PLAYER) {
                        "\"${target.title}\" will be hidden from Continue Watching on Home. Your downloaded file and resume progress in Downloads stay safe."
                    } else {
                        "\"${target.title}\" will be removed from Continue Watching on Home."
                    },
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeContinueWatchingEntry(target)
                        continueWatchingRemoveTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    modifier = Modifier.testTag("continue_watching_confirm_remove_button"),
                ) {
                    Text("Remove", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { continueWatchingRemoveTarget = null },
                ) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }

    quickActionTarget?.let { target ->
        val inWatchlist = watchlist.any { it.targetId == target.targetId }
        val inFavorites = favorites.any { it.targetId == target.targetId }
        AlertDialog(
            onDismissRequest = { quickActionTarget = null },
            containerColor = palette.surface,
            title = {
                Text(
                    text = target.title,
                    color = palette.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.glassSurface)
                            .border(1.dp, palette.glassBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.toggleWatchlist(
                                    mediaType = target.mediaType,
                                    targetId = target.targetId,
                                    title = target.title,
                                    posterUrl = target.posterUrl,
                                    rating = target.rating,
                                )
                                quickActionTarget = null
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("quick_option_watchlist"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (inWatchlist) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = null,
                            tint = palette.goldStar,
                        )
                        Text(
                            text = if (inWatchlist) "Remove from Watchlist" else "Add to Watchlist",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.glassSurface)
                            .border(1.dp, palette.glassBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.toggleFavorite(
                                    mediaType = target.mediaType,
                                    targetId = target.targetId,
                                    title = target.title,
                                    posterUrl = target.posterUrl,
                                    rating = target.rating,
                                )
                                quickActionTarget = null
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("quick_option_favorites"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (inFavorites) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = palette.goldStar,
                        )
                        Text(
                            text = if (inFavorites) "Remove from Favorites" else "Add to Favorites",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent.copy(alpha = 0.16f))
                            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable {
                                quickActionTarget = null
                                target.onOpenDetails()
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("quick_option_details"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = palette.accentBright,
                        )
                        Text(
                            text = "Open Details",
                            color = palette.accentBright,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { quickActionTarget = null },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Close", color = palette.textSecondary)
                }
            },
            modifier = Modifier.testTag("poster_quick_options_dialog"),
        )
    }
}

private data class PosterQuickActionTarget(
    val mediaType: String,
    val targetId: String,
    val title: String,
    val posterUrl: String,
    val rating: Double,
    val onOpenDetails: () -> Unit,
)

@Composable
private fun HeroLoadingPlaceholder() {
    val palette = CinetraTheme.palette
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "hero_shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "hero_shimmer_alpha",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(350.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(palette.glassSurface)
            .border(1.2.dp, palette.accent.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
            .testTag("hero_loading_placeholder"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            palette.accent.copy(alpha = alpha * 0.14f),
                            Color(0xF208080A),
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 24.dp, start = 18.dp, end = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(100.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent.copy(alpha = alpha))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.60f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = alpha * 0.4f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = alpha * 0.25f))
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent.copy(alpha = alpha * 0.75f))
                )
                Box(
                    modifier = Modifier
                        .width(100.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, Color.White.copy(alpha = alpha * 0.35f), RoundedCornerShape(14.dp))
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HeroMovieBanner(
    movies: List<Movie>,
    unreleasedUpcomingTmdbIds: Set<Long> = emptySet(),
    onWatchClick: (Movie) -> Unit,
    onDetailsClick: (Movie) -> Unit,
) {
    val palette = CinetraTheme.palette
    val today = remember { java.time.LocalDate.now() }
    // Strict RELEASE GATE: Filter out unreleased, upcoming, or TBA titles across ALL sources
    val releasedMovies = remember(movies, unreleasedUpcomingTmdbIds, today) {
        movies
            .filter { ReleaseEligibilityGate.isHeroEligible(it, unreleasedUpcomingTmdbIds, today) }
            .filter { it.backdropUrl.isNotBlank() }
            .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: m.id }
            .take(10)
    }

    if (releasedMovies.isEmpty()) {
        // Never fall back to unfiltered/unreleased items — keep position 1 with shimmer placeholder
        HeroLoadingPlaceholder()
        return
    }

    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { releasedMovies.size })
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val latestIsResumed by rememberUpdatedState(isResumed)
    val latestPageCount by rememberUpdatedState(releasedMovies.size)

    var isPointerDown by remember { mutableStateOf(false) }
    var interactionResetNonce by remember { mutableIntStateOf(0) }
    var dotScrollJob by remember { mutableStateOf<Job?>(null) }

    // Keyed strictly on pagerState so currentPage crossing 0.5f, pointer touches,
    // or list re-emissions NEVER cancel an in-flight animateScrollToPage mid-flight.
    LaunchedEffect(pagerState) {
        val stepMs = 150L
        var idleElapsedMs = 0L
        var lastObservedSettledPage = pagerState.settledPage
        var lastObservedResetNonce = interactionResetNonce

        while (isActive) {
            delay(stepMs)
            val count = latestPageCount
            if (count <= 1) {
                idleElapsedMs = 0L
                continue
            }

            // Pause the timer while Home is not visible / app backgrounded (without cancelling in-flight transitions)
            if (!latestIsResumed) {
                idleElapsedMs = 0L
                continue
            }

            // Pause & reset timer while touching, manually swiping, or dot-scrolling
            if (isPointerDown || pagerState.isScrollInProgress || dotScrollJob?.isActive == true) {
                idleElapsedMs = 0L
                lastObservedSettledPage = pagerState.settledPage
                lastObservedResetNonce = interactionResetNonce
                continue
            }

            // Self-heal any fractional resting offset when idle and untouched
            if (kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.005f) {
                val snapTarget = pagerState.currentPage.coerceIn(0, count - 1)
                try {
                    pagerState.animateScrollToPage(
                        page = snapTarget,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = 350,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                    )
                } catch (c: CancellationException) {
                    if (!currentCoroutineContext().isActive) throw c
                }
                idleElapsedMs = 0L
                lastObservedSettledPage = pagerState.settledPage
                lastObservedResetNonce = interactionResetNonce
                continue
            }

            val settled = pagerState.settledPage
            val currentNonce = interactionResetNonce
            if (settled != lastObservedSettledPage || currentNonce != lastObservedResetNonce) {
                lastObservedSettledPage = settled
                lastObservedResetNonce = currentNonce
                idleElapsedMs = 0L
                continue
            }

            idleElapsedMs += stepMs
            if (idleElapsedMs >= 6000L) {
                val targetPage = (settled + 1) % count
                try {
                    pagerState.animateScrollToPage(
                        page = targetPage,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = 550,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                    )
                } catch (c: CancellationException) {
                    if (!currentCoroutineContext().isActive) throw c
                }
                idleElapsedMs = 0L
                lastObservedSettledPage = pagerState.settledPage
                lastObservedResetNonce = interactionResetNonce
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(340.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(1.2.dp, palette.accent.copy(alpha = 0.78f), RoundedCornerShape(24.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isPointerDown = true
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            isPointerDown = false
                            interactionResetNonce++
                        }
                    }
                },
        ) {
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                key = { page -> releasedMovies.getOrNull(page)?.id ?: page },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val movie = releasedMovies.getOrNull(page) ?: return@HorizontalPager
                HeroSlideContent(
                    movie = movie,
                    badge = "FEATURED",
                    onWatchClick = { onWatchClick(movie) },
                    onDetailsClick = { onDetailsClick(movie) },
                )
            }
        }

        // Small red/white page dots cleanly UNDER the hero card (driven by settledPage)
        if (releasedMovies.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                releasedMovies.indices.forEach { index ->
                    val selected = pagerState.settledPage == index
                    val dotWidth by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (selected) 20.dp else 7.dp,
                        animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
                        label = "dot_width",
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(7.dp)
                            .width(dotWidth)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) palette.accent
                                else if (palette.isDark) Color.White.copy(alpha = 0.45f) else palette.textMuted.copy(alpha = 0.45f)
                            )
                            .clickable {
                                interactionResetNonce++
                                dotScrollJob?.cancel()
                                dotScrollJob = coroutineScope.launch {
                                    pagerState.animateScrollToPage(
                                        page = index,
                                        animationSpec = androidx.compose.animation.core.tween(
                                            durationMillis = 500,
                                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                                        ),
                                    )
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun KenBurnsBackdropImage(url: String, title: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val imageRequest = remember(url, context) {
        coil.request.ImageRequest.Builder(context)
            .data(url)
            .crossfade(false)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .build()
    }
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "ken_burns")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.06f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(6000, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "kb_scale",
    )
    AsyncImage(
        model = imageRequest,
        contentDescription = title,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val s = scale
                scaleX = s
                scaleY = s
            },
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun HeroSlideContent(
    movie: Movie,
    badge: String,
    onWatchClick: () -> Unit,
    onDetailsClick: () -> Unit,
) {
    val palette = CinetraTheme.palette

    Box(modifier = Modifier.fillMaxSize()) {
        if (movie.backdropUrl.isNotBlank()) {
            KenBurnsBackdropImage(url = movie.backdropUrl, title = movie.title)
        } else {
            Image(
                painter = painterResource(id = SharedR.drawable.img_hero_fallback),
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.45f),
                            Color(0xF50A0608),
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (palette.isDark) Color.White else palette.onAccent,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = palette.accentBright,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", movie.rating),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                if (movie.releaseDate.isNotBlank()) {
                    Text(
                        text = "• ${movie.releaseDate.take(4)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = movie.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = movie.overview.ifBlank { "Stream curated cinema and trending masterpieces on Cinetra." },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFD6D6E0),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(14.dp))
            val watchContentColor = if (palette.isDark) Color.White else palette.onAccent
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onWatchClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = watchContentColor,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_watch_button"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = watchContentColor)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Watch Now", fontWeight = FontWeight.Bold, color = watchContentColor)
                }
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x9E140B10))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onDetailsClick)
                        .padding(horizontal = 18.dp)
                        .testTag("hero_details_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Details", fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleHeroCard(
    movie: Movie,
    badge: String,
    onWatchClick: () -> Unit,
    onDetailsClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(340.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.2.dp, palette.accent.copy(alpha = 0.78f), RoundedCornerShape(24.dp)),
    ) {
        if (movie.backdropUrl.isNotBlank()) {
            AsyncImage(
                model = movie.backdropUrl,
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painter = painterResource(id = SharedR.drawable.img_hero_fallback),
                contentDescription = movie.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.45f),
                            Color(0xF50A0608),
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (palette.isDark) Color.White else palette.onAccent,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = palette.accentBright,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", movie.rating),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                if (movie.releaseDate.isNotBlank()) {
                    Text(
                        text = "• ${movie.releaseDate.take(4)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = movie.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = movie.overview.ifBlank { "Stream curated cinema and trending masterpieces on Cinetra." },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFD6D6E0),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(14.dp))
            val watchContentColor = if (palette.isDark) Color.White else palette.onAccent
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onWatchClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = watchContentColor,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_watch_button"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = watchContentColor)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Watch Now", fontWeight = FontWeight.Bold, color = watchContentColor)
                }
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x9E140B10))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onDetailsClick)
                        .padding(horizontal = 18.dp)
                        .testTag("hero_details_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Details", fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    subtitle: String? = null,
    onSeeAll: (() -> Unit)? = null,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (subtitle.isNullOrBlank()) 20.dp else 28.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (onSeeAll != null) {
            Text(
                text = "See All ›",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.accentBright,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

internal fun genreIconFor(name: String): ImageVector = when (name.lowercase(Locale.US)) {
    "action" -> Icons.Outlined.LocalFireDepartment
    "adventure" -> Icons.Outlined.Explore
    "animation" -> Icons.Outlined.AutoAwesome
    "comedy" -> Icons.Outlined.SentimentSatisfied
    "crime" -> Icons.Outlined.Gavel
    "documentary" -> Icons.Outlined.MenuBook
    "drama" -> Icons.Outlined.Theaters
    "family" -> Icons.Outlined.FamilyRestroom
    "fantasy" -> Icons.Outlined.Bolt
    "horror" -> Icons.Outlined.NightsStay
    "mystery" -> Icons.Outlined.Psychology
    "romance" -> Icons.Outlined.FavoriteBorder
    "science fiction" -> Icons.Outlined.RocketLaunch
    "thriller" -> Icons.Outlined.FlashOn
    "war" -> Icons.Outlined.Shield
    else -> Icons.Outlined.Theaters
}

@Composable
private fun GenreSquareGlassTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    val palette = CinetraTheme.palette
    val shape = RoundedCornerShape(18.dp)
    val bgBrush = Brush.verticalGradient(
        colors = if (selected) {
            listOf(
                palette.accent.copy(alpha = if (palette.isDark) 0.42f else 0.22f),
                palette.accentDeep.copy(alpha = if (palette.isDark) 0.55f else 0.14f),
            )
        } else if (palette.isDark) {
            listOf(Color(0x9E1C0E14), Color(0xBD0E070A))
        } else {
            listOf(Color.White.copy(alpha = 0.90f), Color.White.copy(alpha = 0.78f))
        }
    )
    val borderColor = if (selected) palette.accentBright else palette.glassBorderAccent.copy(alpha = 0.42f)
    Column(
        modifier = Modifier
            .size(88.dp)
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) palette.accentBright else if (palette.isDark) Color.White else palette.textPrimary,
            modifier = Modifier.size(26.dp),
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private sealed interface OttMediaEntry {
    val uniqueKey: String

    data class MovieItem(val movie: Movie) : OttMediaEntry {
        override val uniqueKey: String
            get() = movie.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${movie.id}"
    }

    data class TvItem(val series: TvSeries) : OttMediaEntry {
        override val uniqueKey: String
            get() = series.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${series.id}"
    }
}

@Composable
private fun OttPlatformGlassTile(
    platformKey: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val shape = RoundedCornerShape(18.dp)
    val bgBrush = Brush.verticalGradient(
        colors = if (selected) {
            listOf(
                palette.accent.copy(alpha = if (palette.isDark) 0.30f else 0.16f),
                Color(if (palette.isDark) 0xCC12080D else 0xE6FFFFFF),
            )
        } else if (palette.isDark) {
            listOf(Color(0xA6190C12), Color(0xBF0E070A))
        } else {
            listOf(Color.White.copy(alpha = 0.90f), Color.White.copy(alpha = 0.78f))
        }
    )
    val borderColor = if (selected) palette.accent else palette.glassBorderAccent.copy(alpha = 0.45f)

    Row(
        modifier = Modifier
            .width(168.dp)
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OttPlatformWordmark(platformKey = platformKey)
            Text(
                text = "Trending",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) palette.accentBright else palette.textSecondary,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = if (selected) palette.accentBright else palette.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun OttPlatformWordmark(platformKey: String) {
    val palette = CinetraTheme.palette
    when (platformKey) {
        "netflix" -> Text(
            text = "NETFLIX",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
            ),
            color = Color(0xFFE50914),
            maxLines = 1,
        )
        "prime" -> Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = Color(0xFF00A8E1), fontWeight = FontWeight.ExtraBold)) {
                    append("prime ")
                }
                withStyle(
                    SpanStyle(
                        color = if (palette.isDark) Color.White else palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                ) {
                    append("video")
                }
            },
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
        )
        "disney" -> Text(
            text = "Disney+",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
            ),
            color = if (palette.isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8),
            maxLines = 1,
        )
        "max" -> Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = if (palette.isDark) Color(0xFF60A5FA) else Color(0xFF002BE7),
                        fontWeight = FontWeight.Black,
                    )
                ) {
                    append("max")
                }
                withStyle(
                    SpanStyle(
                        color = palette.textSecondary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                    )
                ) {
                    append(" • HBO")
                }
            },
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
        )
        "apple_tv" -> Text(
            text = "Apple TV+",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = if (palette.isDark) Color.White else palette.textPrimary,
            maxLines = 1,
        )
        "hulu" -> Text(
            text = "hulu",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 0.5.sp,
            ),
            color = Color(0xFF1CE783),
            maxLines = 1,
        )
        "paramount" -> Text(
            text = "Paramount+",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
            ),
            color = if (palette.isDark) Color(0xFF4C9AFF) else Color(0xFF0064FF),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        "peacock" -> Text(
            text = "peacock",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
            ),
            color = if (palette.isDark) Color(0xFFFACC15) else Color(0xFFD97706),
            maxLines = 1,
        )
        "crunchyroll" -> Text(
            text = "Crunchyroll",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
            ),
            color = Color(0xFFF47521),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        else -> Text(
            text = OttPlatform.fromKey(platformKey)?.displayName ?: platformKey,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MovieRowSection(
    title: String,
    movies: List<Movie>,
    badgeLabel: String?,
    posterWidth: Dp = 136.dp,
    anchorFirstPoster: Boolean = false,
    showAdultBadge: (Movie) -> Boolean = { false },
    onSeeAll: () -> Unit,
    onOpenMovie: (Movie) -> Unit,
    onLongClickMovie: ((Movie) -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(top = 22.dp)) {
        HomeSectionHeader(title = title, onSeeAll = onSeeAll)
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(movies, key = { _, it -> "${title}_${it.id}" }) { index, movie ->
                PosterCard(
                    title = movie.title,
                    posterUrl = movie.posterUrl,
                    backdropUrl = movie.backdropUrl,
                    rating = movie.rating,
                    badgeLabel = badgeLabel,
                    year = movie.releaseDate.take(4).ifBlank { null },
                    width = posterWidth,
                    showAdultBadge = showAdultBadge(movie),
                    modifier = if (anchorFirstPoster && index == 0) {
                        Modifier.tourAnchor(TourAnchorKey.HOME_POSTER_CARD)
                    } else {
                        Modifier
                    },
                    onClick = { onOpenMovie(movie) },
                    onLongClick = onLongClickMovie?.let { handler -> { handler(movie) } },
                )
            }
        }
    }
}

@Composable
private fun TvRowSection(
    title: String,
    seriesList: List<TvSeries>,
    posterWidth: Dp = 136.dp,
    showAdultBadge: (TvSeries) -> Boolean = { false },
    onSeeAll: () -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onLongClickTv: ((TvSeries) -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(top = 22.dp)) {
        HomeSectionHeader(title = title, onSeeAll = onSeeAll)
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(seriesList, key = { "tv_${it.id}" }) { series ->
                PosterCard(
                    title = series.title,
                    posterUrl = series.posterUrl,
                    backdropUrl = series.backdropUrl,
                    rating = series.rating,
                    badgeLabel = "TV",
                    year = series.firstAirDate.take(4).ifBlank { null },
                    width = posterWidth,
                    showAdultBadge = showAdultBadge(series),
                    onClick = { onOpenTv(series) },
                    onLongClick = onLongClickTv?.let { handler -> { handler(series) } },
                )
            }
        }
    }
}

@Composable
private fun Top10RowSection(
    title: String,
    subtitle: String? = null,
    movies: List<Movie>,
    onSeeAll: (() -> Unit)? = null,
    onOpenMovie: (Movie) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 22.dp)) {
        HomeSectionHeader(title = title, subtitle = subtitle, onSeeAll = onSeeAll)
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(movies.take(10), key = { index, m -> "${title}_${index}_${m.id}" }) { index, movie ->
                Top10Card(
                    rank = index + 1,
                    title = movie.title,
                    posterUrl = movie.posterUrl,
                    backdropUrl = movie.backdropUrl,
                    rating = movie.rating,
                    onClick = { onOpenMovie(movie) },
                )
            }
        }
    }
}

@Composable
private fun Top10TvRowSection(
    title: String,
    subtitle: String? = null,
    seriesList: List<TvSeries>,
    onSeeAll: (() -> Unit)? = null,
    onOpenTv: (TvSeries) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 22.dp)) {
        HomeSectionHeader(title = title, subtitle = subtitle, onSeeAll = onSeeAll)
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(seriesList.take(10), key = { index, tv -> "${title}_${index}_${tv.id}" }) { index, series ->
                Top10Card(
                    rank = index + 1,
                    title = series.title,
                    posterUrl = series.posterUrl,
                    backdropUrl = series.backdropUrl,
                    rating = series.rating,
                    onClick = { onOpenTv(series) },
                )
            }
        }
    }
}

@Composable
private fun Top10Card(
    rank: Int,
    title: String,
    posterUrl: String,
    backdropUrl: String = "",
    rating: Double,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val effectiveImageUrl = posterUrl.trim().ifBlank { backdropUrl.trim() }
    var loadFailed by remember(effectiveImageUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .width(172.dp)
            .height(210.dp)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 86.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-4).sp,
                color = palette.accentBright.copy(alpha = 0.90f),
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-4).dp, y = 14.dp),
        )
        Box(
            modifier = Modifier
                .width(132.dp)
                .height(190.dp)
                .align(Alignment.TopEnd)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                .background(Color(0xFF0E080B)),
        ) {
            if (effectiveImageUrl.isNotBlank() && !loadFailed) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val request = remember(effectiveImageUrl, context) {
                    coil.request.ImageRequest.Builder(context)
                        .data(effectiveImageUrl)
                        .placeholder(SharedR.drawable.ic_poster_placeholder)
                        .error(SharedR.drawable.ic_poster_placeholder)
                        .fallback(SharedR.drawable.ic_poster_placeholder)
                        .crossfade(false)
                        .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                        .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    onSuccess = { loadFailed = false },
                )
            } else {
                BrandedPosterPlaceholder(
                    title = title,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.70f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = palette.goldStar,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", rating),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun MoviesScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
) {
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenreFilter.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val homeLayout by viewModel.homeLayout.collectAsStateWithLifecycle()

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val today = remember { java.time.LocalDate.now() }
    val combined = remember(
        firestoreMovies,
        tmdb.popularMovies,
        tmdb.topRatedMovies,
        tmdb.moviesCatalogExtra,
        genreMap,
        selectedGenre,
        today,
        securityState,
    ) {
        val list = viewModel.filterMoviesForSafety(
            (firestoreMovies +
                tmdb.popularMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) } +
                tmdb.topRatedMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) } +
                tmdb.moviesCatalogExtra.map { viewModel.tmdbDtoToMovie(it, genreMap) }
            )
                .filter { m -> ReleaseEligibilityGate.isReleased(m.releaseDate, today) }
                .distinctBy { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" }
        )
        if (selectedGenre == null) list else list.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }
    }

    val palette = CinetraTheme.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding(),
    ) {
        Text(
            text = "Movies",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tmdb.genres.take(12), key = { it.id }) { g ->
                GlassChip(
                    selected = selectedGenre.equals(g.name, true),
                    onClick = { viewModel.setGenreFilter(g.name) },
                    label = g.name,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (combined.isEmpty() && !tmdb.isLoadingMoreMovies) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateView(
                    title = "No Movies Found",
                    subtitle = "Clear filters or publish movies from Cinetra Admin.",
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = homeLayout.posterSize.gridMinDp.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(
                    items = combined,
                    key = { m -> m.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${m.id}" },
                ) { movie ->
                    PosterCard(
                        title = movie.title,
                        posterUrl = movie.posterUrl,
                        backdropUrl = movie.backdropUrl,
                        rating = movie.rating,
                        year = movie.releaseDate.take(4).ifBlank { null },
                        showAdultBadge = viewModel.shouldShowAdultBadge(movie.adult),
                        onClick = { onOpenMovie(movie) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item(
                    key = "movies_load_more_footer",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    CatalogLoadMoreFooter(
                        isLoading = tmdb.isLoadingMoreMovies,
                        hasMore = tmdb.hasMoreMovies,
                        currentPage = tmdb.moviesPage,
                        errorMessage = tmdb.moviesLoadMoreError,
                        onLoadMore = viewModel::loadMoreMovies,
                        testTag = "movies_load_more_button",
                    )
                }
            }
        }
    }
}

@Composable
fun TvShowsScreen(
    viewModel: MainViewModel,
    onOpenTv: (TvSeries) -> Unit,
) {
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenreFilter.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val homeLayout by viewModel.homeLayout.collectAsStateWithLifecycle()

    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val today = remember { java.time.LocalDate.now() }
    val combined = remember(
        firestoreTv,
        tmdb.popularTv,
        tmdb.tvCatalogExtra,
        genreMap,
        selectedGenre,
        today,
        securityState,
    ) {
        val list = viewModel.filterTvForSafety(
            (firestoreTv +
                tmdb.popularTv.map { viewModel.tmdbDtoToTv(it, genreMap) } +
                tmdb.tvCatalogExtra.map { viewModel.tmdbDtoToTv(it, genreMap) }
            )
                .filter { tv -> ReleaseEligibilityGate.isReleased(tv.firstAirDate, today) }
                .distinctBy { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" }
        )
        if (selectedGenre == null) list else list.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }
    }

    val palette = CinetraTheme.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding(),
    ) {
        Text(
            text = "TV Shows",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tmdb.genres.take(12), key = { it.id }) { g ->
                GlassChip(
                    selected = selectedGenre.equals(g.name, true),
                    onClick = { viewModel.setGenreFilter(g.name) },
                    label = g.name,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (combined.isEmpty() && !tmdb.isLoadingMoreTv) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateView(
                    title = "No TV Series Found",
                    subtitle = "Clear filters or publish TV series from Cinetra Admin.",
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = homeLayout.posterSize.gridMinDp.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(
                    items = combined,
                    key = { tv -> tv.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${tv.id}" },
                ) { series ->
                    PosterCard(
                        title = series.title,
                        posterUrl = series.posterUrl,
                        backdropUrl = series.backdropUrl,
                        rating = series.rating,
                        badgeLabel = "TV",
                        year = series.firstAirDate.take(4).ifBlank { null },
                        showAdultBadge = viewModel.shouldShowAdultBadge(series.adult),
                        onClick = { onOpenTv(series) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item(
                    key = "tv_load_more_footer",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    CatalogLoadMoreFooter(
                        isLoading = tmdb.isLoadingMoreTv,
                        hasMore = tmdb.hasMoreTv,
                        currentPage = tmdb.tvPage,
                        errorMessage = tmdb.tvLoadMoreError,
                        onLoadMore = viewModel::loadMoreTv,
                        testTag = "tv_load_more_button",
                    )
                }
            }
        }
    }
}

@Composable
internal fun CatalogLoadMoreFooter(
    isLoading: Boolean,
    hasMore: Boolean,
    currentPage: Int,
    errorMessage: String?,
    onLoadMore: () -> Unit,
    testTag: String,
) {
    val palette = CinetraTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = "$errorMessage Tap More to retry.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.accentBright,
                textAlign = TextAlign.Center,
            )
        }
        if (hasMore || isLoading) {
            val shape = RoundedCornerShape(16.dp)
            val buttonBrush = Brush.verticalGradient(
                colors = listOf(
                    palette.accent.copy(alpha = if (palette.isDark) 0.34f else 0.18f),
                    palette.accentDeep.copy(alpha = if (palette.isDark) 0.50f else 0.12f),
                )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(shape)
                    .background(buttonBrush)
                    .border(1.2.dp, palette.accent.copy(alpha = if (isLoading) 0.45f else 0.85f), shape)
                    .clickable(enabled = !isLoading, onClick = onLoadMore)
                    .testTag(testTag),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.accentBright,
                        )
                        Text(
                            text = "Loading more...",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                    }
                } else {
                    Text(
                        text = "More",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.Bold,
                        color = palette.accentBright,
                    )
                }
            }
        } else if (currentPage > 1) {
            Text(
                text = "No more titles",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val tmdbResults by viewModel.tmdbSearchResults.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    var filterType by remember { mutableStateOf("All") }
    var genreFilter by remember { mutableStateOf<String?>(null) }

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }

    val matchingMovies = remember(query, firestoreMovies, tmdbResults, genreMap, filterType, genreFilter, securityState) {
        if (filterType == "TV Shows") emptyList()
        else {
            val local = firestoreMovies.filter {
                query.isBlank() || it.title.contains(query, ignoreCase = true)
            }
            val remote = tmdbResults.filter { it.resolvedMediaType == "movie" }
                .map { viewModel.tmdbDtoToMovie(it, genreMap) }
            viewModel.filterMoviesForSafety((local + remote).distinctBy { it.title }).filter { m ->
                genreFilter == null || m.genres.any { it.equals(genreFilter, true) }
            }
        }
    }

    val matchingTv = remember(query, firestoreTv, tmdbResults, genreMap, filterType, genreFilter, securityState) {
        if (filterType == "Movies") emptyList()
        else {
            val local = firestoreTv.filter {
                query.isBlank() || it.title.contains(query, ignoreCase = true)
            }
            val remote = tmdbResults.filter { it.resolvedMediaType == "tv" }
                .map { viewModel.tmdbDtoToTv(it, genreMap) }
            viewModel.filterTvForSafety((local + remote).distinctBy { it.title }).filter { s ->
                genreFilter == null || s.genres.any { it.equals(genreFilter, true) }
            }
        }
    }

    val palette = CinetraTheme.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
            )
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurface)
                        .border(1.dp, palette.glassBorder, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Search",
                        tint = palette.textPrimary,
                    )
                }
            }
        }
        GlassSearchBar(
            query = query,
            onQueryChange = viewModel::updateSearchQuery,
            onClear = { viewModel.updateSearchQuery("") },
            placeholder = "Search movies, TV series, titles...",
            modifier = Modifier.fillMaxWidth(),
            testTag = "search_input",
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Movies", "TV Shows").forEach { type ->
                GlassChip(
                    selected = filterType == type,
                    onClick = { filterType = type },
                    label = type,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tmdb.genres.take(10), key = { it.id }) { g ->
                GlassChip(
                    selected = genreFilter.equals(g.name, true),
                    onClick = { genreFilter = if (genreFilter == g.name) null else g.name },
                    label = g.name,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (matchingMovies.isEmpty() && matchingTv.isEmpty()) {
            EmptyStateView(
                title = "No matching titles",
                subtitle = "Try another title or adjust your genre filter.",
                icon = Icons.Default.Search,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(matchingMovies, key = { "sm_${it.id}" }) { movie ->
                    PosterCard(
                        title = movie.title,
                        posterUrl = movie.posterUrl,
                        backdropUrl = movie.backdropUrl,
                        rating = movie.rating,
                        year = movie.releaseDate.take(4).ifBlank { null },
                        showAdultBadge = viewModel.shouldShowAdultBadge(movie.adult),
                        onClick = { onOpenMovie(movie) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(matchingTv, key = { "st_${it.id}" }) { tv ->
                    PosterCard(
                        title = tv.title,
                        posterUrl = tv.posterUrl,
                        backdropUrl = tv.backdropUrl,
                        rating = tv.rating,
                        badgeLabel = "TV",
                        year = tv.firstAirDate.take(4).ifBlank { null },
                        showAdultBadge = viewModel.shouldShowAdultBadge(tv.adult),
                        onClick = { onOpenTv(tv) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingHomeSection(
    items: List<ContinueWatchingItem>,
    onItemClick: (ContinueWatchingItem) -> Unit,
    onRemoveClick: (ContinueWatchingItem) -> Unit,
    onItemLongClick: (ContinueWatchingItem) -> Unit,
) {
    if (items.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .testTag("home_continue_watching_section"),
    ) {
        HomeSectionHeader(
            title = "Continue Watching • দেখতে থাকুন",
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.dedupeKey }) { item ->
                ContinueWatchingHomeCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onRemoveClick = { onRemoveClick(item) },
                    onLongClick = { onItemLongClick(item) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueWatchingHomeCard(
    item: ContinueWatchingItem,
    onClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val isBuiltIn = item.kind == ContinueWatchingKind.BUILT_IN_PLAYER

    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("continue_watching_card_${item.dedupeKey}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(186.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceVariant)
                .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
        ) {
            if (item.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(id = SharedR.drawable.img_hero_fallback),
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }

            // Bottom readability gradient
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    ),
            )

            // Top-right X remove button (48.dp touch target around crisp 24.dp visual circle)
            IconButton(
                onClick = onRemoveClick,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("continue_watching_remove_${item.dedupeKey}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove from Continue Watching",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // Bottom overlay: built-in progress bar + remaining time OR neutral WATCH pill (no fake progress)
            if (isBuiltIn) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    item.remainingLabel?.takeIf { it.isNotBlank() }?.let { rem ->
                        Text(
                            text = rem,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { item.progressFraction.coerceIn(0.02f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = palette.accentBright,
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, palette.accentBright.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "WATCH",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

