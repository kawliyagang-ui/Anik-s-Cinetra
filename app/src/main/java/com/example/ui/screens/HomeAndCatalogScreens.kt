package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.ui.CinetraLogoBadge
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.PosterCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState
import com.example.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenMoviesTab: () -> Unit,
    onOpenTvTab: () -> Unit,
) {
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val bannersState by viewModel.bannersState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
    val genresState by viewModel.genresState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenreFilter.collectAsStateWithLifecycle()

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val banners = (bannersState as? UiState.Success)?.data.orEmpty()
    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val firestoreGenres = (genresState as? UiState.Success)?.data.orEmpty()
    val notificationCount = (notificationsState as? UiState.Success)?.data?.size ?: 0
    val downloadsList by viewModel.allDownloads.collectAsStateWithLifecycle()
    val downloadsBadgeCount = downloadsList.size

    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val tmdbTrendingMovies = remember(tmdb.trending, genreMap) {
        tmdb.trending.filter { it.resolvedMediaType == "movie" }.map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbPopularMovies = remember(tmdb.popularMovies, genreMap) {
        tmdb.popularMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbLatestMovies = remember(tmdb.latestMovies, genreMap) {
        tmdb.latestMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbTopRatedMovies = remember(tmdb.topRatedMovies, genreMap) {
        tmdb.topRatedMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) }
    }
    val tmdbPopularTv = remember(tmdb.popularTv, genreMap) {
        tmdb.popularTv.map { viewModel.tmdbDtoToTv(it, genreMap) }
    }

    val allGenres = remember(firestoreGenres, tmdb.genres) {
        (firestoreGenres.map { it.name } + tmdb.genres.map { it.name }).distinct().take(16)
    }

    fun filterMovies(list: List<Movie>): List<Movie> =
        if (selectedGenre == null) list else list.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }

    fun filterTv(list: List<TvSeries>): List<TvSeries> =
        if (selectedGenre == null) list else list.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }

    val heroBanner = banners.firstOrNull()
    val heroMovie = remember(heroBanner, firestoreMovies, tmdbTrendingMovies, tmdbPopularMovies) {
        if (heroBanner?.mediaType == "movie") {
            firestoreMovies.find { it.id == heroBanner.targetId }
        } else {
            firestoreMovies.firstOrNull { it.featured }
                ?: firestoreMovies.firstOrNull()
                ?: tmdbTrendingMovies.firstOrNull()
                ?: tmdbPopularMovies.firstOrNull()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinetraLogoBadge(
                    title = settings.appName.ifBlank { "CINETRA" },
                    subtitle = "STREAMING",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onOpenLocalLibrary,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CinetraColors.GlassSurface)
                            .border(1.dp, CinetraColors.GlassBorder, CircleShape)
                            .testTag("home_local_player_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = "Local Video Player",
                            tint = CinetraColors.CrimsonBright,
                        )
                    }
                    IconButton(
                        onClick = onOpenDownloads,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CinetraColors.GlassSurface)
                            .border(1.dp, CinetraColors.GlassBorder, CircleShape)
                            .testTag("home_downloads_button"),
                    ) {
                        BadgedBox(
                            badge = {
                                if (downloadsBadgeCount > 0) {
                                    Badge(containerColor = CinetraColors.Emerald) {
                                        Text(downloadsBadgeCount.coerceAtMost(99).toString(), color = Color.White)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "My Downloads",
                                tint = CinetraColors.Chalk,
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CinetraColors.GlassSurface)
                            .border(1.dp, CinetraColors.GlassBorder, CircleShape)
                            .testTag("notifications_button"),
                    ) {
                        BadgedBox(
                            badge = {
                                if (notificationCount > 0) {
                                    Badge(containerColor = CinetraColors.Crimson) {
                                        Text(notificationCount.coerceAtMost(99).toString(), color = Color.White)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Notifications",
                                tint = CinetraColors.Chalk,
                            )
                        }
                    }
                }
            }
        }

        if (settings.heroEnabled) {
            item {
                HeroMovieBanner(
                    title = heroBanner?.title ?: heroMovie?.title ?: "Cinetra Cinema",
                    subtitle = heroBanner?.subtitle?.ifBlank { heroMovie?.overview.orEmpty() }
                        ?: heroMovie?.overview.orEmpty().ifBlank { "Stream curated cinema and trending series." },
                    imageUrl = heroBanner?.imageUrl?.ifBlank { heroMovie?.backdropUrl.orEmpty() }
                        ?: heroMovie?.backdropUrl.orEmpty(),
                    rating = heroMovie?.rating ?: 8.5,
                    onWatchClick = {
                        if (heroBanner?.mediaType == "tv") {
                            val tv = firestoreTv.find { it.id == heroBanner.targetId }
                            if (tv != null) onOpenTv(tv)
                        } else if (heroMovie != null) {
                            onOpenMovie(heroMovie)
                        }
                    },
                    onDetailsClick = {
                        if (heroBanner?.mediaType == "tv") {
                            val tv = firestoreTv.find { it.id == heroBanner.targetId }
                            if (tv != null) onOpenTv(tv)
                        } else if (heroMovie != null) {
                            onOpenMovie(heroMovie)
                        }
                    },
                )
            }
        }

        if (allGenres.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    Text(
                        text = "Categories & Genres",
                        style = MaterialTheme.typography.titleMedium,
                        color = CinetraColors.Chalk,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(categories, key = { "cat_${it.id}" }) { cat ->
                            StatusPill(label = cat.name, color = CinetraColors.CrimsonBright)
                        }
                        items(allGenres, key = { "genre_$it" }) { genre ->
                            val selected = selectedGenre.equals(genre, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setGenreFilter(genre) },
                                label = { Text(genre) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CinetraColors.Crimson,
                                    selectedLabelColor = Color.White,
                                    containerColor = CinetraColors.GlassSurface,
                                    labelColor = CinetraColors.Chalk,
                                ),
                            )
                        }
                    }
                }
            }
        }

        val sectionKeys = settings.sectionOrder.ifEmpty {
            listOf("trending", "popular_movies", "latest", "popular_tv", "top_rated", "recommended")
        }

        sectionKeys.forEach { sectionKey ->
            when (sectionKey) {
                "trending" -> if (settings.trendingEnabled) {
                    val items = filterMovies((firestoreMovies.filter { it.trending } + tmdbTrendingMovies).distinctBy { it.title })
                    if (items.isNotEmpty()) {
                        item(key = "sec_trending") {
                            MovieRowSection(
                                title = "Trending Now",
                                movies = items,
                                badgeLabel = "HOT",
                                onSeeAll = onOpenMoviesTab,
                                onOpenMovie = onOpenMovie,
                            )
                        }
                    }
                }

                "popular_movies" -> {
                    val items = filterMovies((firestoreMovies + tmdbPopularMovies).distinctBy { it.title })
                    if (items.isNotEmpty()) {
                        item(key = "sec_popular_movies") {
                            MovieRowSection(
                                title = "Popular Movies",
                                movies = items,
                                badgeLabel = null,
                                onSeeAll = onOpenMoviesTab,
                                onOpenMovie = onOpenMovie,
                            )
                        }
                    }
                }

                "latest" -> if (settings.latestEnabled) {
                    val items = filterMovies((firestoreMovies.filter { it.latest } + tmdbLatestMovies).distinctBy { it.title })
                    if (items.isNotEmpty()) {
                        item(key = "sec_latest") {
                            MovieRowSection(
                                title = "Latest Releases",
                                movies = items,
                                badgeLabel = "NEW",
                                onSeeAll = onOpenMoviesTab,
                                onOpenMovie = onOpenMovie,
                            )
                        }
                    }
                }

                "popular_tv" -> if (settings.popularTvEnabled) {
                    val items = filterTv((firestoreTv + tmdbPopularTv).distinctBy { it.title })
                    if (items.isNotEmpty()) {
                        item(key = "sec_popular_tv") {
                            TvRowSection(
                                title = "Popular TV Series",
                                seriesList = items,
                                onSeeAll = onOpenTvTab,
                                onOpenTv = onOpenTv,
                            )
                        }
                    }
                }

                "top_rated" -> if (settings.topRatedEnabled) {
                    val items = filterMovies((firestoreMovies.sortedByDescending { it.rating } + tmdbTopRatedMovies).distinctBy { it.title })
                    if (items.isNotEmpty()) {
                        item(key = "sec_top_rated") {
                            MovieRowSection(
                                title = "Top Rated Movies",
                                movies = items,
                                badgeLabel = "TOP",
                                onSeeAll = onOpenMoviesTab,
                                onOpenMovie = onOpenMovie,
                            )
                        }
                    }
                }

                "recommended" -> if (settings.recommendedEnabled) {
                    val items = filterMovies((firestoreMovies.filter { it.featured } + tmdbTopRatedMovies.reversed()).distinctBy { it.title })
                    if (items.isNotEmpty()) {
                        item(key = "sec_recommended") {
                            MovieRowSection(
                                title = "Recommended For You",
                                movies = items,
                                badgeLabel = null,
                                onSeeAll = onOpenMoviesTab,
                                onOpenMovie = onOpenMovie,
                            )
                        }
                    }
                }
            }
        }

        if (firestoreMovies.isEmpty() && tmdbPopularMovies.isEmpty() && firestoreTv.isEmpty() && tmdbPopularTv.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateView(
                        title = "Catalog Ready",
                        subtitle = tmdb.error ?: "Publish movies or TV shows from Cinetra Admin or configure TMDB_API_KEY in Secrets.",
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMovieBanner(
    title: String,
    subtitle: String,
    imageUrl: String,
    rating: Double,
    onWatchClick: () -> Unit,
    onDetailsClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(340.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, CinetraColors.GlassBorder, RoundedCornerShape(24.dp)),
    ) {
        if (imageUrl.isNotBlank()) {
            AsyncImage(
                model = imageUrl,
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
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.45f),
                            CinetraColors.Obsidian.copy(alpha = 0.96f),
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(label = "FEATURED", color = CinetraColors.Crimson)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = CinetraColors.GoldStar,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", rating),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = CinetraColors.Chalk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = CinetraColors.Ash,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onWatchClick,
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_watch_button"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Watch Now", color = Color.White)
                }
                OutlinedButton(
                    onClick = onDetailsClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_details_button"),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = CinetraColors.Chalk)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Details", color = CinetraColors.Chalk)
                }
            }
        }
    }
}

@Composable
private fun MovieRowSection(
    title: String,
    movies: List<Movie>,
    badgeLabel: String?,
    onSeeAll: () -> Unit,
    onOpenMovie: (Movie) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 22.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
            Text(
                text = "See all",
                style = MaterialTheme.typography.labelLarge,
                color = CinetraColors.CrimsonBright,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(movies, key = { "${title}_${it.id}" }) { movie ->
                PosterCard(
                    title = movie.title,
                    posterUrl = movie.posterUrl,
                    rating = movie.rating,
                    badgeLabel = badgeLabel,
                    onClick = { onOpenMovie(movie) },
                )
            }
        }
    }
}

@Composable
private fun TvRowSection(
    title: String,
    seriesList: List<TvSeries>,
    onSeeAll: () -> Unit,
    onOpenTv: (TvSeries) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 22.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
            Text(
                text = "See all",
                style = MaterialTheme.typography.labelLarge,
                color = CinetraColors.CrimsonBright,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(seriesList, key = { "tv_${it.id}" }) { series ->
                PosterCard(
                    title = series.title,
                    posterUrl = series.posterUrl,
                    rating = series.rating,
                    badgeLabel = "TV",
                    onClick = { onOpenTv(series) },
                )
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

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val combined = remember(firestoreMovies, tmdb.popularMovies, tmdb.topRatedMovies, genreMap, selectedGenre) {
        val list = (firestoreMovies +
            tmdb.popularMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) } +
            tmdb.topRatedMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) }
        ).distinctBy { it.title }
        if (selectedGenre == null) list else list.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding(),
    ) {
        Text(
            text = "Movies",
            style = MaterialTheme.typography.headlineMedium,
            color = CinetraColors.Chalk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tmdb.genres.take(12), key = { it.id }) { g ->
                FilterChip(
                    selected = selectedGenre.equals(g.name, true),
                    onClick = { viewModel.setGenreFilter(g.name) },
                    label = { Text(g.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinetraColors.Crimson,
                        selectedLabelColor = Color.White,
                        containerColor = CinetraColors.GlassSurface,
                        labelColor = CinetraColors.Chalk,
                    ),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (combined.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateView(
                    title = "No Movies Found",
                    subtitle = "Clear filters or publish movies from Cinetra Admin.",
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 124.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(combined, key = { it.id }) { movie ->
                    PosterCard(
                        title = movie.title,
                        posterUrl = movie.posterUrl,
                        rating = movie.rating,
                        onClick = { onOpenMovie(movie) },
                        modifier = Modifier.fillMaxWidth(),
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

    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }
    val combined = remember(firestoreTv, tmdb.popularTv, genreMap, selectedGenre) {
        val list = (firestoreTv + tmdb.popularTv.map { viewModel.tmdbDtoToTv(it, genreMap) }).distinctBy { it.title }
        if (selectedGenre == null) list else list.filter { it.genres.any { g -> g.equals(selectedGenre, true) } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding(),
    ) {
        Text(
            text = "TV Shows",
            style = MaterialTheme.typography.headlineMedium,
            color = CinetraColors.Chalk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(tmdb.genres.take(12), key = { it.id }) { g ->
                FilterChip(
                    selected = selectedGenre.equals(g.name, true),
                    onClick = { viewModel.setGenreFilter(g.name) },
                    label = { Text(g.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinetraColors.Crimson,
                        selectedLabelColor = Color.White,
                        containerColor = CinetraColors.GlassSurface,
                        labelColor = CinetraColors.Chalk,
                    ),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (combined.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateView(
                    title = "No TV Series Found",
                    subtitle = "Clear filters or publish TV series from Cinetra Admin.",
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 124.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(combined, key = { it.id }) { series ->
                    PosterCard(
                        title = series.title,
                        posterUrl = series.posterUrl,
                        rating = series.rating,
                        badgeLabel = "TV",
                        onClick = { onOpenTv(series) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val tmdbResults by viewModel.tmdbSearchResults.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()
    var filterType by remember { mutableStateOf("All") }
    var genreFilter by remember { mutableStateOf<String?>(null) }

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }

    val matchingMovies = remember(query, firestoreMovies, tmdbResults, genreMap, filterType, genreFilter) {
        if (filterType == "TV Shows") emptyList()
        else {
            val local = firestoreMovies.filter {
                query.isBlank() || it.title.contains(query, ignoreCase = true)
            }
            val remote = tmdbResults.filter { it.resolvedMediaType == "movie" }
                .map { viewModel.tmdbDtoToMovie(it, genreMap) }
            (local + remote).distinctBy { it.title }.filter { m ->
                genreFilter == null || m.genres.any { it.equals(genreFilter, true) }
            }
        }
    }

    val matchingTv = remember(query, firestoreTv, tmdbResults, genreMap, filterType, genreFilter) {
        if (filterType == "Movies") emptyList()
        else {
            val local = firestoreTv.filter {
                query.isBlank() || it.title.contains(query, ignoreCase = true)
            }
            val remote = tmdbResults.filter { it.resolvedMediaType == "tv" }
                .map { viewModel.tmdbDtoToTv(it, genreMap) }
            (local + remote).distinctBy { it.title }.filter { s ->
                genreFilter == null || s.genres.any { it.equals(genreFilter, true) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            color = CinetraColors.Chalk,
            modifier = Modifier.padding(vertical = 12.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::updateSearchQuery,
            placeholder = { Text("Search movies, TV series, titles...", color = CinetraColors.Ash) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CinetraColors.CrimsonBright) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CinetraColors.Crimson,
                unfocusedBorderColor = CinetraColors.GlassBorder,
                focusedContainerColor = CinetraColors.GlassSurface,
                unfocusedContainerColor = CinetraColors.GlassSurface,
                focusedTextColor = CinetraColors.Chalk,
                unfocusedTextColor = CinetraColors.Chalk,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Movies", "TV Shows").forEach { type ->
                FilterChip(
                    selected = filterType == type,
                    onClick = { filterType = type },
                    label = { Text(type) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinetraColors.Crimson,
                        selectedLabelColor = Color.White,
                        containerColor = CinetraColors.GlassSurface,
                        labelColor = CinetraColors.Chalk,
                    ),
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tmdb.genres.take(10), key = { it.id }) { g ->
                FilterChip(
                    selected = genreFilter.equals(g.name, true),
                    onClick = { genreFilter = if (genreFilter == g.name) null else g.name },
                    label = { Text(g.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinetraColors.CrimsonDeep,
                        selectedLabelColor = Color.White,
                        containerColor = CinetraColors.Charcoal,
                        labelColor = CinetraColors.Ash,
                    ),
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
                        rating = movie.rating,
                        onClick = { onOpenMovie(movie) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(matchingTv, key = { "st_${it.id}" }) { tv ->
                    PosterCard(
                        title = tv.title,
                        posterUrl = tv.posterUrl,
                        rating = tv.rating,
                        badgeLabel = "TV",
                        onClick = { onOpenTv(tv) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
