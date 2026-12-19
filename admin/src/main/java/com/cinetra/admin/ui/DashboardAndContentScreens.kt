package com.cinetra.admin.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.cinetra.admin.viewmodel.AdminTmdbSearchLogic
import com.cinetra.admin.viewmodel.AdminTmdbSearchUiState
import com.cinetra.admin.viewmodel.AdminViewModel
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.OttPlatform
import com.cinetra.shared.model.Season
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.tmdb.TmdbImageUrl
import com.cinetra.shared.tmdb.TmdbMediaDto
import com.cinetra.shared.ui.CinetraLogoBadge
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState
import java.util.Locale

@Composable
fun AdminDashboardScreen(
    viewModel: AdminViewModel,
    onOpenFanCardUsers: () -> Unit = {},
) {
    val moviesState by viewModel.movies.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeries.collectAsStateWithLifecycle()
    val episodesState by viewModel.episodes.collectAsStateWithLifecycle()
    val usersState by viewModel.users.collectAsStateWithLifecycle()
    val fanCardUsersState by viewModel.fanCardUsers.collectAsStateWithLifecycle()
    val watchState by viewModel.watchLinks.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadLinks.collectAsStateWithLifecycle()

    val movies = (moviesState as? UiState.Success)?.data.orEmpty()
    val tvList = (tvState as? UiState.Success)?.data.orEmpty()
    val episodes = (episodesState as? UiState.Success)?.data.orEmpty()
    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val fanCardUsersCount = (fanCardUsersState as? UiState.Success)?.data?.size
    val watchLinks = (watchState as? UiState.Success)?.data.orEmpty()
    val downloadLinks = (downloadState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            CinetraLogoBadge(title = "CINETRA ADMIN", subtitle = "BACKEND CONTROL CENTER")
        }

        val syncErrors = listOfNotNull(
            (moviesState as? UiState.Error)?.let { "Movies: ${it.message}" },
            (tvState as? UiState.Error)?.let { "TV: ${it.message}" },
            (episodesState as? UiState.Error)?.let { "Episodes: ${it.message}" },
            (usersState as? UiState.Error)?.let { "Users: ${it.message}" },
            (watchState as? UiState.Error)?.let { "Watch Links: ${it.message}" },
            (downloadState as? UiState.Error)?.let { "Download Links: ${it.message}" },
        )
        if (syncErrors.isNotEmpty()) {
            item(key = "dashboard_sync_errors_banner") {
                GlassCard(modifier = Modifier.fillMaxWidth().testTag("dashboard_sync_error_card"), accentBorder = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CinetraColors.RoseError)
                        Text("Data Synchronization Warning", style = MaterialTheme.typography.titleMedium, color = CinetraColors.RoseError, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    syncErrors.forEach { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = CinetraColors.Ash)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.retryAllSync() },
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.GoldStar),
                        modifier = Modifier.fillMaxWidth().testTag("dashboard_retry_sync_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = CinetraColors.Obsidian)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Sync & Re-Verify Privileges", color = CinetraColors.Obsidian, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            val moviesVal = when (moviesState) { is UiState.Error -> "ERR"; UiState.Loading -> "…"; is UiState.Success -> movies.size.toString() }
            val tvVal = when (tvState) { is UiState.Error -> "ERR"; UiState.Loading -> "…"; is UiState.Success -> tvList.size.toString() }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Total Movies", moviesVal, Icons.Default.Movie, Modifier.weight(1f))
                StatCard("TV Series", tvVal, Icons.Default.LiveTv, Modifier.weight(1f))
            }
        }
        item {
            val episodesVal = when (episodesState) { is UiState.Error -> "ERR"; UiState.Loading -> "…"; is UiState.Success -> episodes.size.toString() }
            val usersVal = when (usersState) { is UiState.Error -> "ERR"; UiState.Loading -> "…"; is UiState.Success -> users.size.toString() }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Episodes", episodesVal, Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.weight(1f))
                StatCard("Signed Users", usersVal, Icons.Default.People, Modifier.weight(1f))
            }
        }
        item {
            val fanCardLabel = when (val st = fanCardUsersState) {
                is UiState.Error -> "Fan Card Users — Error: ${st.message}"
                UiState.Loading -> "Fan Card Users (Loading...)"
                is UiState.Success -> "Fan Card Users (Tap to inspect)"
            }
            val fanCardValue = when (fanCardUsersState) {
                is UiState.Error -> "ERR"
                UiState.Loading -> "…"
                is UiState.Success -> fanCardUsersCount?.toString() ?: "0"
            }
            StatCard(
                label = fanCardLabel,
                value = fanCardValue,
                icon = Icons.Default.People,
                modifier = Modifier.fillMaxWidth().testTag("admin_dashboard_fan_users_card"),
                onClick = onOpenFanCardUsers,
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Content Statistics", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Spacer(modifier = Modifier.height(8.dp))
                val pubMoviesText = when (moviesState) {
                    UiState.Loading -> "Loading…"
                    is UiState.Error -> "Error (tap Retry above)"
                    is UiState.Success -> "${movies.count { it.published }} / ${movies.size}"
                }
                val pubTvText = when (tvState) {
                    UiState.Loading -> "Loading…"
                    is UiState.Error -> "Error (tap Retry above)"
                    is UiState.Success -> "${tvList.count { it.published }} / ${tvList.size}"
                }
                val watchLinksText = when (watchState) {
                    UiState.Loading -> "Loading…"
                    is UiState.Error -> "Error (tap Retry above)"
                    is UiState.Success -> "${watchLinks.count { it.published }} published (${watchLinks.size} total)"
                }
                val downloadLinksText = when (downloadState) {
                    UiState.Loading -> "Loading…"
                    is UiState.Error -> "Error (tap Retry above)"
                    is UiState.Success -> "${downloadLinks.count { it.published }} published (${downloadLinks.size} total)"
                }
                Text(
                    text = "Published Movies: $pubMoviesText",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
                Text(
                    text = "Published TV Series: $pubTvText",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
                Text(
                    text = "Streaming Watch Links: $watchLinksText",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
                Text(
                    text = "Download Sources: $downloadLinksText",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
            }
        }

        item {
            Text("Recently Added Movies", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
        }
        when (val st = moviesState) {
            UiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinetraColors.GoldStar, modifier = Modifier.size(28.dp))
                }
            }
            is UiState.Error -> item {
                Text("Could not load movies: ${st.message}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.RoseError)
            }
            is UiState.Success -> if (movies.isEmpty()) {
                item { EmptyStateView("No Movies Yet", "Open the Movies tab to add or import from TMDB.") }
            } else {
                items(movies.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(5), key = { it.id }) { m ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                                Text(m.releaseDate.ifBlank { "No release date" }, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                            }
                            StatusPill(
                                label = if (m.published) "PUBLISHED" else "DRAFT",
                                color = if (m.published) CinetraColors.Emerald else CinetraColors.Amber,
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Recently Added TV Series", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
        }
        when (val st = tvState) {
            UiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinetraColors.GoldStar, modifier = Modifier.size(28.dp))
                }
            }
            is UiState.Error -> item {
                Text("Could not load TV series: ${st.message}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.RoseError)
            }
            is UiState.Success -> if (tvList.isEmpty()) {
                item { EmptyStateView("No TV Series Yet", "Open the TV Series tab to add or import from TMDB.", Icons.Default.LiveTv) }
            } else {
                items(tvList.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(5), key = { it.id }) { tv ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tv.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                                Text("${tv.seasonCount} seasons", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                            }
                            StatusPill(
                                label = if (tv.published) "PUBLISHED" else "DRAFT",
                                color = if (tv.published) CinetraColors.Emerald else CinetraColors.Amber,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    GlassCard(modifier = modifier, onClick = onClick) {
        Icon(icon, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
    }
}

@Composable
fun AdminMoviesScreen(viewModel: AdminViewModel) {
    val moviesState by viewModel.movies.collectAsStateWithLifecycle()
    val searchState by viewModel.movieSearchState.collectAsStateWithLifecycle()
    val movies = (moviesState as? UiState.Success)?.data.orEmpty()
    var editingMovie by remember { mutableStateOf<Movie?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val moviesCountLabel = when (moviesState) {
                is UiState.Error -> "ERR"
                UiState.Loading -> "…"
                is UiState.Success -> movies.size.toString()
            }
            Text("Movies ($moviesCountLabel)", style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
            Button(
                onClick = { editingMovie = Movie() },
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                modifier = Modifier.testTag("add_movie_button"),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Movie", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        TmdbSearchBar(
            query = searchState.query,
            placeholder = "Search movie by name…",
            isLoading = searchState.isLoading,
            showMinLengthHint = searchState.showMinLengthHint,
            onQueryChange = viewModel::onMovieSearchQueryChange,
            onClear = viewModel::clearMovieSearch,
            onSearchAction = viewModel::retryMovieSearch,
            testTagPrefix = "movie",
        )

        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            tmdbSearchResultsItems(
                state = searchState,
                isAlreadyAdded = { item -> AdminTmdbSearchLogic.isMovieAlreadyAdded(item, movies) },
                yearProvider = { item -> AdminTmdbSearchLogic.releaseYear(item.releaseDate ?: item.displayDate) },
                onRetry = viewModel::retryMovieSearch,
                onClear = viewModel::clearMovieSearch,
                onSelect = { item ->
                    if (!AdminTmdbSearchLogic.isMovieAlreadyAdded(item, movies) && searchState.importingTmdbId == null) {
                        viewModel.importMovieFromTmdb(item.id, publishNow = true) { imported ->
                            editingMovie = imported
                        }
                    }
                },
                testTagPrefix = "movie",
            )

            when (val st = moviesState) {
                UiState.Loading -> {
                    item(key = "movies_loading_state") {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CinetraColors.GoldStar)
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "movies_error_state") {
                        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(12.dp),
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CinetraColors.RoseError, modifier = Modifier.size(36.dp))
                                Text("Failed to Load Movies", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk, fontWeight = FontWeight.Bold)
                                Text(st.message, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash, textAlign = TextAlign.Center)
                                Button(
                                    onClick = { viewModel.retryAllSync() },
                                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.GoldStar),
                                    modifier = Modifier.testTag("movies_retry_button"),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = CinetraColors.Obsidian)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry Loading", color = CinetraColors.Obsidian, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                is UiState.Success -> {
                    if (movies.isEmpty()) {
                        item(key = "movies_empty_state") {
                            EmptyStateView("No Movies Added", "Tap Add Movie or search by movie name above.")
                        }
                    } else {
                        if (searchState.results.isNotEmpty() || searchState.hasSearched) {
                            item(key = "movies_catalog_header") {
                                Text(
                                    text = "Your Movies (${movies.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CinetraColors.Ash,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                        items(movies, key = { it.id }) { movie ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TmdbThumbnailPoster(
                                title = movie.title,
                                posterUrl = movie.posterUrl,
                                backdropUrl = movie.backdropUrl,
                                modifier = Modifier.size(width = 56.dp, height = 82.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(movie.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${movie.releaseDate} • ${movie.rating}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(
                                        label = if (movie.published) "PUBLISHED" else "DRAFT",
                                        color = if (movie.published) CinetraColors.Emerald else CinetraColors.Amber,
                                    )
                                    if (movie.featured) StatusPill("FEATURED", CinetraColors.Crimson)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { viewModel.toggleMoviePublished(movie) }, modifier = Modifier.weight(1f)) {
                                Text(if (movie.published) "Unpublish" else "Publish", color = CinetraColors.Chalk)
                            }
                            IconButton(onClick = { viewModel.toggleMovieFeatured(movie) }) {
                                Icon(Icons.Default.Star, contentDescription = "Featured", tint = if (movie.featured) CinetraColors.GoldStar else CinetraColors.Ash)
                            }
                            IconButton(onClick = { editingMovie = movie }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = CinetraColors.Chalk)
                            }
                            IconButton(onClick = { viewModel.deleteMovie(movie.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                            }
                        }
                            }
                        }
                    }
                }
            }
        }
    }

    editingMovie?.let { initial ->
        MovieEditorDialog(
            initial = initial,
            onDismiss = { editingMovie = null },
            onSave = {
                viewModel.saveMovie(it)
                editingMovie = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MovieEditorDialog(
    initial: Movie,
    onDismiss: () -> Unit,
    onSave: (Movie) -> Unit,
) {
    var title by remember { mutableStateOf(initial.title) }
    var tmdbIdText by remember { mutableStateOf(initial.tmdbId?.toString().orEmpty()) }
    var anilistIdText by remember { mutableStateOf(initial.anilistId?.toString().orEmpty()) }
    var overview by remember { mutableStateOf(initial.overview) }
    var posterUrl by remember { mutableStateOf(initial.posterUrl) }
    var backdropUrl by remember { mutableStateOf(initial.backdropUrl) }
    var rating by remember { mutableStateOf(initial.rating.toString()) }
    var releaseDate by remember { mutableStateOf(initial.releaseDate) }
    var runtime by remember { mutableStateOf(initial.runtimeMinutes.toString()) }
    var genres by remember { mutableStateOf(initial.genres.joinToString(", ")) }
    var featured by remember { mutableStateOf(initial.featured) }
    var trending by remember { mutableStateOf(initial.trending) }
    var latest by remember { mutableStateOf(initial.latest) }
    var published by remember { mutableStateOf(initial.published) }
    var streamEnabled by remember { mutableStateOf(initial.streamEnabled) }
    var downloadEnabled by remember { mutableStateOf(initial.downloadEnabled) }
    var ottPlatform by remember { mutableStateOf(initial.ottPlatform) }
    var top10RankText by remember { mutableStateOf(if (initial.top10Rank > 0) initial.top10Rank.toString() else "") }
    var selectedLocalPreview by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedLocalPreview = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinetraColors.Charcoal,
        title = { Text(if (initial.id.isBlank()) "Add Movie" else "Edit Movie", color = CinetraColors.Chalk) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title*") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tmdbIdText,
                        onValueChange = { tmdbIdText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("TMDB ID") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = anilistIdText,
                        onValueChange = { anilistIdText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("AniList ID (Anime)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }
                OutlinedTextField(value = overview, onValueChange = { overview = it }, label = { Text("Overview") }, maxLines = 4)
                OutlinedTextField(value = posterUrl, onValueChange = { posterUrl = it }, label = { Text("Poster HTTPS URL") }, singleLine = true)
                OutlinedTextField(value = backdropUrl, onValueChange = { backdropUrl = it }, label = { Text("Backdrop HTTPS URL") }, singleLine = true)
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (selectedLocalPreview == null) "Pick Artwork Preview (Photo Picker)" else "Artwork Selected")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = rating, onValueChange = { rating = it }, label = { Text("Rating (0-10)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = runtime, onValueChange = { runtime = it }, label = { Text("Runtime (min)") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = releaseDate, onValueChange = { releaseDate = it }, label = { Text("Release Date (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(value = genres, onValueChange = { genres = it }, label = { Text("Genres (comma separated)") }, singleLine = true)

                Text("Curated OTT Platform & Top 10 Ranking", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val platformOptions = listOf("" to "None") + OttPlatform.all.map { it.key to it.displayName }
                    platformOptions.forEach { (key, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = ottPlatform.equals(key, ignoreCase = true),
                            onClick = { ottPlatform = key },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = top10RankText,
                    onValueChange = { top10RankText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Top 10 Rank (1-10, leave blank for none)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                ToggleLine("Published (Visible in Main App)", published) { published = it }
                ToggleLine("Watch Now / Streaming Enabled", streamEnabled) { streamEnabled = it }
                ToggleLine("Download Button Enabled", downloadEnabled) { downloadEnabled = it }
                ToggleLine("Featured Hero", featured) { featured = it }
                ToggleLine("Trending Section", trending) { trending = it }
                ToggleLine("Latest Releases", latest) { latest = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            tmdbId = tmdbIdText.toLongOrNull(),
                            anilistId = anilistIdText.toLongOrNull(),
                            title = title,
                            overview = overview,
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            rating = rating.toDoubleOrNull() ?: 0.0,
                            releaseDate = releaseDate,
                            runtimeMinutes = runtime.toIntOrNull() ?: 0,
                            genres = genres.split(",").map { it.trim() }.filter { it.isNotBlank() },
                            featured = featured,
                            trending = trending,
                            latest = latest,
                            published = published,
                            streamEnabled = streamEnabled,
                            downloadEnabled = downloadEnabled,
                            ottPlatform = ottPlatform,
                            top10Rank = top10RankText.toIntOrNull() ?: 0,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
            ) { Text("Save", color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = CinetraColors.Ash) } },
    )
}

@Composable
fun AdminTvSeriesScreen(viewModel: AdminViewModel) {
    val tvState by viewModel.tvSeries.collectAsStateWithLifecycle()
    val seasonsState by viewModel.seasons.collectAsStateWithLifecycle()
    val episodesState by viewModel.episodes.collectAsStateWithLifecycle()
    val searchState by viewModel.tvSearchState.collectAsStateWithLifecycle()

    val tvList = (tvState as? UiState.Success)?.data.orEmpty()
    val allSeasons = (seasonsState as? UiState.Success)?.data.orEmpty()
    val allEpisodes = (episodesState as? UiState.Success)?.data.orEmpty()

    var editingSeries by remember { mutableStateOf<TvSeries?>(null) }
    var managingSeries by remember { mutableStateOf<TvSeries?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tvCountLabel = when (tvState) {
                is UiState.Error -> "ERR"
                UiState.Loading -> "…"
                is UiState.Success -> tvList.size.toString()
            }
            Text("TV Series ($tvCountLabel)", style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
            Button(
                onClick = { editingSeries = TvSeries() },
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                modifier = Modifier.testTag("add_series_button"),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Series", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        TmdbSearchBar(
            query = searchState.query,
            placeholder = "Search series by name…",
            isLoading = searchState.isLoading,
            showMinLengthHint = searchState.showMinLengthHint,
            onQueryChange = viewModel::onTvSearchQueryChange,
            onClear = viewModel::clearTvSearch,
            onSearchAction = viewModel::retryTvSearch,
            testTagPrefix = "tv",
        )

        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            tmdbSearchResultsItems(
                state = searchState,
                isAlreadyAdded = { item -> AdminTmdbSearchLogic.isTvAlreadyAdded(item, tvList) },
                yearProvider = { item -> AdminTmdbSearchLogic.releaseYear(item.firstAirDate ?: item.displayDate) },
                onRetry = viewModel::retryTvSearch,
                onClear = viewModel::clearTvSearch,
                onSelect = { item ->
                    if (!AdminTmdbSearchLogic.isTvAlreadyAdded(item, tvList) && searchState.importingTmdbId == null) {
                        viewModel.importTvFromTmdb(item.id, publishNow = true)
                    }
                },
                testTagPrefix = "tv",
            )

            when (val st = tvState) {
                UiState.Loading -> {
                    item(key = "tv_loading_state") {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CinetraColors.GoldStar)
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "tv_error_state") {
                        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(12.dp),
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CinetraColors.RoseError, modifier = Modifier.size(36.dp))
                                Text("Failed to Load TV Series", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk, fontWeight = FontWeight.Bold)
                                Text(st.message, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash, textAlign = TextAlign.Center)
                                Button(
                                    onClick = { viewModel.retryAllSync() },
                                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.GoldStar),
                                    modifier = Modifier.testTag("tv_retry_button"),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = CinetraColors.Obsidian)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry Loading", color = CinetraColors.Obsidian, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                is UiState.Success -> {
                    if (tvList.isEmpty()) {
                        item(key = "tv_empty_state") {
                            EmptyStateView("No TV Series Added", "Add a series manually or search by series name above.", Icons.Default.LiveTv)
                        }
                    } else {
                        if (searchState.results.isNotEmpty() || searchState.hasSearched) {
                            item(key = "tv_catalog_header") {
                                Text(
                                    text = "Your TV Series (${tvList.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CinetraColors.Ash,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                        items(tvList, key = { it.id }) { series ->
                    val sLabel = when (seasonsState) {
                        is UiState.Error -> "seasons ERR"
                        UiState.Loading -> "… seasons"
                        is UiState.Success -> "${allSeasons.count { it.seriesId == series.id }} seasons"
                    }
                    val eLabel = when (episodesState) {
                        is UiState.Error -> "episodes ERR"
                        UiState.Loading -> "… episodes"
                        is UiState.Success -> "${allEpisodes.count { it.seriesId == series.id }} episodes"
                    }
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TmdbThumbnailPoster(
                                title = series.title,
                                posterUrl = series.posterUrl,
                                backdropUrl = series.backdropUrl,
                                modifier = Modifier.size(width = 56.dp, height = 82.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(series.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$sLabel • $eLabel", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusPill(
                                    label = if (series.published) "PUBLISHED" else "DRAFT",
                                    color = if (series.published) CinetraColors.Emerald else CinetraColors.Amber,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { viewModel.toggleTvPublished(series) }, modifier = Modifier.weight(1f)) {
                                Text(if (series.published) "Unpublish" else "Publish", color = CinetraColors.Chalk)
                            }
                            Button(
                                onClick = { managingSeries = series },
                                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.CrimsonDeep),
                            ) {
                                Text("Seasons", color = Color.White)
                            }
                            IconButton(onClick = { editingSeries = series }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = CinetraColors.Chalk)
                            }
                            IconButton(onClick = { viewModel.deleteTvSeries(series.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                            }
                        }
                            }
                        }
                    }
                }
            }
        }
    }

    editingSeries?.let { initial ->
        TvEditorDialog(
            initial = initial,
            onDismiss = { editingSeries = null },
            onSave = {
                viewModel.saveTvSeries(it)
                editingSeries = null
            },
        )
    }

    managingSeries?.let { series ->
        val seasons = allSeasons.filter { it.seriesId == series.id }.sortedBy { it.seasonNumber }
        val episodes = allEpisodes.filter { it.seriesId == series.id }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        SeasonsAndEpisodesDialog(
            series = series,
            seasons = seasons,
            episodes = episodes,
            onDismiss = { managingSeries = null },
            onSaveSeason = viewModel::saveSeason,
            onDeleteSeason = viewModel::deleteSeason,
            onSaveEpisode = viewModel::saveEpisode,
            onDeleteEpisode = viewModel::deleteEpisode,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvEditorDialog(initial: TvSeries, onDismiss: () -> Unit, onSave: (TvSeries) -> Unit) {
    var title by remember { mutableStateOf(initial.title) }
    var tmdbIdText by remember { mutableStateOf(initial.tmdbId?.toString().orEmpty()) }
    var anilistIdText by remember { mutableStateOf(initial.anilistId?.toString().orEmpty()) }
    var overview by remember { mutableStateOf(initial.overview) }
    var posterUrl by remember { mutableStateOf(initial.posterUrl) }
    var backdropUrl by remember { mutableStateOf(initial.backdropUrl) }
    var rating by remember { mutableStateOf(initial.rating.toString()) }
    var firstAirDate by remember { mutableStateOf(initial.firstAirDate) }
    var genres by remember { mutableStateOf(initial.genres.joinToString(", ")) }
    var popular by remember { mutableStateOf(initial.popular) }
    var featured by remember { mutableStateOf(initial.featured) }
    var published by remember { mutableStateOf(initial.published) }
    var streamEnabled by remember { mutableStateOf(initial.streamEnabled) }
    var downloadEnabled by remember { mutableStateOf(initial.downloadEnabled) }
    var ottPlatform by remember { mutableStateOf(initial.ottPlatform) }
    var top10RankText by remember { mutableStateOf(if (initial.top10Rank > 0) initial.top10Rank.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinetraColors.Charcoal,
        title = { Text(if (initial.id.isBlank()) "Add TV Series" else "Edit TV Series", color = CinetraColors.Chalk) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Series Title*") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tmdbIdText,
                        onValueChange = { tmdbIdText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("TMDB TV ID") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = anilistIdText,
                        onValueChange = { anilistIdText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("AniList ID (Anime)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }
                OutlinedTextField(value = overview, onValueChange = { overview = it }, label = { Text("Overview") }, maxLines = 4)
                OutlinedTextField(value = posterUrl, onValueChange = { posterUrl = it }, label = { Text("Poster HTTPS URL") }, singleLine = true)
                OutlinedTextField(value = backdropUrl, onValueChange = { backdropUrl = it }, label = { Text("Backdrop HTTPS URL") }, singleLine = true)
                OutlinedTextField(value = rating, onValueChange = { rating = it }, label = { Text("Rating (0-10)") }, singleLine = true)
                OutlinedTextField(value = firstAirDate, onValueChange = { firstAirDate = it }, label = { Text("First Air Date") }, singleLine = true)
                OutlinedTextField(value = genres, onValueChange = { genres = it }, label = { Text("Genres") }, singleLine = true)

                Text("Curated OTT Platform & Top 10 Ranking", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val platformOptions = listOf("" to "None") + OttPlatform.all.map { it.key to it.displayName }
                    platformOptions.forEach { (key, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = ottPlatform.equals(key, ignoreCase = true),
                            onClick = { ottPlatform = key },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = top10RankText,
                    onValueChange = { top10RankText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Top 10 Rank (1-10, leave blank for none)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                ToggleLine("Published", published) { published = it }
                ToggleLine("Series Streaming Enabled", streamEnabled) { streamEnabled = it }
                ToggleLine("Series Downloads Enabled", downloadEnabled) { downloadEnabled = it }
                ToggleLine("Popular TV Section", popular) { popular = it }
                ToggleLine("Featured", featured) { featured = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            tmdbId = tmdbIdText.toLongOrNull(),
                            anilistId = anilistIdText.toLongOrNull(),
                            title = title,
                            overview = overview,
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            rating = rating.toDoubleOrNull() ?: 0.0,
                            firstAirDate = firstAirDate,
                            genres = genres.split(",").map { it.trim() }.filter { it.isNotBlank() },
                            popular = popular,
                            featured = featured,
                            published = published,
                            streamEnabled = streamEnabled,
                            downloadEnabled = downloadEnabled,
                            ottPlatform = ottPlatform,
                            top10Rank = top10RankText.toIntOrNull() ?: 0,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
            ) { Text("Save", color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = CinetraColors.Ash) } },
    )
}

@Composable
private fun SeasonsAndEpisodesDialog(
    series: TvSeries,
    seasons: List<Season>,
    episodes: List<Episode>,
    onDismiss: () -> Unit,
    onSaveSeason: (Season) -> Unit,
    onDeleteSeason: (String) -> Unit,
    onSaveEpisode: (Episode) -> Unit,
    onDeleteEpisode: (String) -> Unit,
) {
    var seasonNum by remember { mutableStateOf((seasons.size + 1).toString()) }
    var seasonTitle by remember { mutableStateOf("Season ${seasons.size + 1}") }
    var epTitle by remember { mutableStateOf("") }
    var epOverview by remember { mutableStateOf("") }
    var epThumb by remember { mutableStateOf("") }
    var epNum by remember { mutableStateOf((episodes.size + 1).toString()) }
    var epAnilistId by remember { mutableStateOf("") }
    var epStreamEnabled by remember { mutableStateOf(true) }
    var epDownloadEnabled by remember { mutableStateOf(true) }
    var selectedSeasonId by remember(seasons) { mutableStateOf(seasons.firstOrNull()?.id.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinetraColors.Charcoal,
        title = { Text("${series.title} • Seasons & Episodes", color = CinetraColors.Chalk) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add Season", style = MaterialTheme.typography.titleMedium, color = CinetraColors.CrimsonBright)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = seasonNum, onValueChange = { seasonNum = it }, label = { Text("#") }, modifier = Modifier.width(64.dp), singleLine = true)
                    OutlinedTextField(value = seasonTitle, onValueChange = { seasonTitle = it }, label = { Text("Season Title") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Button(
                    onClick = {
                        onSaveSeason(Season(seriesId = series.id, seasonNumber = seasonNum.toIntOrNull() ?: 1, title = seasonTitle, published = true))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Create Season", color = Color.White) }

                seasons.forEach { s ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedSeasonId = s.id }) {
                            Text("${if (selectedSeasonId == s.id) "✓ " else ""}${s.title}", color = CinetraColors.Chalk)
                        }
                        IconButton(onClick = { onDeleteSeason(s.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Season", tint = CinetraColors.RoseError)
                        }
                    }
                }

                if (selectedSeasonId.isNotBlank()) {
                    val activeSeason = seasons.find { it.id == selectedSeasonId }
                    Text("Add Episode (${activeSeason?.title ?: ""})", style = MaterialTheme.typography.titleMedium, color = CinetraColors.CrimsonBright)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = epNum, onValueChange = { epNum = it.filter { c -> c.isDigit() } }, label = { Text("Ep #") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = epAnilistId, onValueChange = { epAnilistId = it.filter { c -> c.isDigit() } }, label = { Text("AniList ID") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = epTitle, onValueChange = { epTitle = it }, label = { Text("Episode Title") }, singleLine = true)
                    OutlinedTextField(value = epOverview, onValueChange = { epOverview = it }, label = { Text("Description") }, maxLines = 2)
                    OutlinedTextField(value = epThumb, onValueChange = { epThumb = it }, label = { Text("Thumbnail HTTPS URL") }, singleLine = true)
                    ToggleLine("Episode Streaming Enabled", epStreamEnabled) { epStreamEnabled = it }
                    ToggleLine("Episode Download Enabled", epDownloadEnabled) { epDownloadEnabled = it }
                    Button(
                        onClick = {
                            if (epTitle.isNotBlank()) {
                                onSaveEpisode(
                                    Episode(
                                        seriesId = series.id,
                                        seasonId = selectedSeasonId,
                                        seasonNumber = activeSeason?.seasonNumber ?: 1,
                                        episodeNumber = epNum.toIntOrNull() ?: 1,
                                        anilistId = epAnilistId.toLongOrNull(),
                                        title = epTitle,
                                        overview = epOverview,
                                        thumbnailUrl = epThumb,
                                        published = true,
                                        streamEnabled = epStreamEnabled,
                                        downloadEnabled = epDownloadEnabled,
                                    )
                                )
                                epTitle = ""
                                epOverview = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.CrimsonDeep),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Add Episode", color = Color.White) }
                }

                episodes.forEach { ep ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "S${ep.seasonNumber}E${ep.episodeNumber}: ${ep.title}",
                                color = CinetraColors.Chalk,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { onDeleteEpisode(ep.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Episode", tint = CinetraColors.RoseError)
                            }
                        }
                        ToggleLine("Stream", ep.streamEnabled) { enabled ->
                            onSaveEpisode(ep.copy(streamEnabled = enabled))
                        }
                        ToggleLine("Download", ep.downloadEnabled) { enabled ->
                            onSaveEpisode(ep.copy(downloadEnabled = enabled))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = CinetraColors.Chalk) } },
    )
}

@Composable
internal fun ToggleLine(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Chalk, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TmdbSearchBar(
    query: String,
    placeholder: String,
    isLoading: Boolean,
    showMinLengthHint: Boolean,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSearchAction: () -> Unit,
    testTagPrefix: String,
) {
    val focusManager = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(placeholder, color = CinetraColors.Ash, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search TMDB",
                    tint = CinetraColors.CrimsonBright,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_search_clear_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = CinetraColors.Ash,
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    onSearchAction()
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_search_input"),
        )
        AnimatedVisibility(visible = isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp)),
                color = CinetraColors.CrimsonBright,
                trackColor = CinetraColors.Charcoal,
            )
        }
        AnimatedVisibility(visible = showMinLengthHint) {
            Text(
                text = "Type at least ${AdminTmdbSearchLogic.MIN_QUERY_LENGTH} characters to search TMDB.",
                style = MaterialTheme.typography.bodySmall,
                color = CinetraColors.Ash,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.tmdbSearchResultsItems(
    state: AdminTmdbSearchUiState,
    isAlreadyAdded: (TmdbMediaDto) -> Boolean,
    yearProvider: (TmdbMediaDto) -> String,
    onRetry: () -> Unit,
    onClear: () -> Unit,
    onSelect: (TmdbMediaDto) -> Unit,
    testTagPrefix: String,
) {
    when {
        !state.error.isNullOrBlank() && state.trimmedQuery.length >= AdminTmdbSearchLogic.MIN_QUERY_LENGTH -> {
            item(key = "${testTagPrefix}_search_error") {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}_search_error_card"),
                    accentBorder = true,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Search error",
                            tint = CinetraColors.RoseError,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Search failed",
                                style = MaterialTheme.typography.titleSmall,
                                color = CinetraColors.Chalk,
                            )
                            Text(
                                text = state.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = CinetraColors.Ash,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onRetry,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_search_retry_button"),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = CinetraColors.CrimsonBright)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry", color = CinetraColors.Chalk)
                        }
                    }
                }
            }
        }

        state.hasSearched && !state.isLoading && state.results.isEmpty() && state.trimmedQuery.length >= AdminTmdbSearchLogic.MIN_QUERY_LENGTH -> {
            item(key = "${testTagPrefix}_search_empty") {
                EmptyStateView(
                    title = "No results for '${state.trimmedQuery}'",
                    subtitle = "Try another spelling or search in English or Bengali.",
                    icon = Icons.Default.Search,
                    modifier = Modifier.testTag("${testTagPrefix}_search_empty_state"),
                )
            }
        }

        state.results.isNotEmpty() -> {
            item(key = "${testTagPrefix}_search_results_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "TMDB Results (${state.results.size}) • Tap to import",
                        style = MaterialTheme.typography.labelLarge,
                        color = CinetraColors.CrimsonBright,
                    )
                    TextButton(
                        onClick = onClear,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text("Clear", color = CinetraColors.Ash)
                    }
                }
            }
            items(
                items = state.results,
                key = { item -> "${testTagPrefix}_result_${item.id}" },
            ) { item ->
                val added = isAlreadyAdded(item)
                val importing = state.importingTmdbId == item.id
                val busyOther = state.importingTmdbId != null && !importing
                TmdbSearchResultRow(
                    title = item.displayTitle,
                    posterUrl = TmdbImageUrl.posterWithFallback(item.posterPath, item.backdropPath),
                    backdropUrl = TmdbImageUrl.backdrop(item.backdropPath),
                    year = yearProvider(item),
                    rating = item.voteAverage,
                    isAdded = added,
                    isImporting = importing,
                    enabled = !added && !importing && !busyOther,
                    onClick = { onSelect(item) },
                    modifier = Modifier.testTag("${testTagPrefix}_search_result_${item.id}"),
                )
            }
        }
    }
}

@Composable
private fun TmdbSearchResultRow(
    title: String,
    posterUrl: String,
    backdropUrl: String,
    year: String,
    rating: Double,
    isAdded: Boolean,
    isImporting: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
        accentBorder = isImporting,
        contentPadding = PaddingValues(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TmdbThumbnailPoster(
                title = title,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                modifier = Modifier.size(width = 52.dp, height = 78.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isAdded) CinetraColors.Ash else CinetraColors.Chalk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (year.isNotBlank()) {
                        Text(
                            text = year,
                            style = MaterialTheme.typography.bodySmall,
                            color = CinetraColors.Ash,
                        )
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = CinetraColors.Ash,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = CinetraColors.GoldStar,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (rating > 0.0) String.format(Locale.US, "%.1f", rating) else "NR",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = CinetraColors.Chalk,
                    )
                }
            }
            when {
                isAdded -> StatusPill(label = "Added", color = CinetraColors.Emerald)
                isImporting -> CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = CinetraColors.CrimsonBright,
                )
                else -> Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = "Import $title",
                    tint = if (enabled) CinetraColors.CrimsonBright else CinetraColors.Ash.copy(alpha = 0.5f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun TmdbThumbnailPoster(
    title: String,
    posterUrl: String,
    backdropUrl: String,
    modifier: Modifier = Modifier,
) {
    val effectiveImageUrl = posterUrl.trim().ifBlank { backdropUrl.trim() }
    var loadFailed by remember(effectiveImageUrl) { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF0E080B))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (effectiveImageUrl.isNotBlank() && !loadFailed) {
            val context = LocalContext.current
            val request = remember(effectiveImageUrl, context) {
                ImageRequest.Builder(context)
                    .data(effectiveImageUrl)
                    .placeholder(SharedR.drawable.ic_poster_placeholder)
                    .error(SharedR.drawable.ic_poster_placeholder)
                    .fallback(SharedR.drawable.ic_poster_placeholder)
                    .crossfade(false)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF180A10), Color(0xFF0A0608))
                        )
                    )
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1C0910))
                            .border(1.dp, CinetraColors.Crimson.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "C",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = CinetraColors.Crimson,
                        )
                    }
                    Text(
                        text = title.ifBlank { "Cinetra" },
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
