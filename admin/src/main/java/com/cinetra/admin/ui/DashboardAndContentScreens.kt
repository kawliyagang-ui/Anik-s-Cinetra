package com.cinetra.admin.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.cinetra.admin.viewmodel.AdminViewModel
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.OttPlatform
import com.cinetra.shared.model.Season
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.ui.CinetraLogoBadge
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState

@Composable
fun AdminDashboardScreen(viewModel: AdminViewModel) {
    val moviesState by viewModel.movies.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeries.collectAsStateWithLifecycle()
    val episodesState by viewModel.episodes.collectAsStateWithLifecycle()
    val usersState by viewModel.users.collectAsStateWithLifecycle()
    val watchState by viewModel.watchLinks.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadLinks.collectAsStateWithLifecycle()

    val movies = (moviesState as? UiState.Success)?.data.orEmpty()
    val tvList = (tvState as? UiState.Success)?.data.orEmpty()
    val episodes = (episodesState as? UiState.Success)?.data.orEmpty()
    val users = (usersState as? UiState.Success)?.data.orEmpty()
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

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Total Movies", movies.size.toString(), Icons.Default.Movie, Modifier.weight(1f))
                StatCard("TV Series", tvList.size.toString(), Icons.Default.LiveTv, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Episodes", episodes.size.toString(), Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.weight(1f))
                StatCard("Users", users.size.toString(), Icons.Default.People, Modifier.weight(1f))
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Content Statistics", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Published Movies: ${movies.count { it.published }} / ${movies.size}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
                Text(
                    text = "Published TV Series: ${tvList.count { it.published }} / ${tvList.size}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
                Text(
                    text = "Streaming Watch Links: ${watchLinks.count { it.published }} published (${watchLinks.size} total)",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
                Text(
                    text = "Download Sources: ${downloadLinks.count { it.published }} published (${downloadLinks.size} total)",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CinetraColors.Ash,
                )
            }
        }

        item {
            Text("Recently Added Movies", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
        }
        if (movies.isEmpty()) {
            item {
                EmptyStateView("No Movies Yet", "Open the Movies tab to add or import from TMDB.")
            }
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

        item {
            Text("Recently Added TV Series", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
        }
        if (tvList.isEmpty()) {
            item {
                EmptyStateView("No TV Series Yet", "Open the TV Series tab to add or import from TMDB.", Icons.Default.LiveTv)
            }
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

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier) {
        Icon(icon, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
    }
}

@Composable
fun AdminMoviesScreen(viewModel: AdminViewModel) {
    val moviesState by viewModel.movies.collectAsStateWithLifecycle()
    val movies = (moviesState as? UiState.Success)?.data.orEmpty()
    var editingMovie by remember { mutableStateOf<Movie?>(null) }
    var tmdbInput by remember { mutableStateOf("") }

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
            Text("Movies (${movies.size})", style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = tmdbInput,
                onValueChange = { tmdbInput = it.filter { ch -> ch.isDigit() } },
                label = { Text("TMDB Movie ID (e.g. 550)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    val id = tmdbInput.toLongOrNull() ?: return@Button
                    viewModel.importMovieFromTmdb(id, publishNow = true) { imported ->
                        editingMovie = imported
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.CrimsonDeep),
                modifier = Modifier.height(54.dp),
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = "Import TMDB")
                Spacer(modifier = Modifier.width(4.dp))
                Text("Import", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        if (movies.isEmpty()) {
            EmptyStateView("No Movies Added", "Tap Add Movie or enter a TMDB Movie ID above.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(movies, key = { it.id }) { movie ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (movie.posterUrl.isNotBlank()) {
                                AsyncImage(
                                    model = movie.posterUrl,
                                    contentDescription = movie.title,
                                    modifier = Modifier.size(width = 56.dp, height = 82.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            }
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

    val tvList = (tvState as? UiState.Success)?.data.orEmpty()
    val allSeasons = (seasonsState as? UiState.Success)?.data.orEmpty()
    val allEpisodes = (episodesState as? UiState.Success)?.data.orEmpty()

    var editingSeries by remember { mutableStateOf<TvSeries?>(null) }
    var managingSeries by remember { mutableStateOf<TvSeries?>(null) }
    var tmdbTvInput by remember { mutableStateOf("") }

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
            Text("TV Series (${tvList.size})", style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
            Button(
                onClick = { editingSeries = TvSeries() },
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Series", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = tmdbTvInput,
                onValueChange = { tmdbTvInput = it.filter { ch -> ch.isDigit() } },
                label = { Text("TMDB TV ID (e.g. 1396)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    val id = tmdbTvInput.toLongOrNull() ?: return@Button
                    viewModel.importTvFromTmdb(id, publishNow = true)
                    tmdbTvInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.CrimsonDeep),
                modifier = Modifier.height(54.dp),
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Import", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        if (tvList.isEmpty()) {
            EmptyStateView("No TV Series Added", "Add a series manually or import seasons & episodes by TMDB TV ID.", Icons.Default.LiveTv)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(tvList, key = { it.id }) { series ->
                    val sCount = allSeasons.count { it.seriesId == series.id }
                    val eCount = allEpisodes.count { it.seriesId == series.id }
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(series.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                                Text("$sCount seasons • $eCount episodes", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                            }
                            StatusPill(
                                label = if (series.published) "PUBLISHED" else "DRAFT",
                                color = if (series.published) CinetraColors.Emerald else CinetraColors.Amber,
                            )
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
