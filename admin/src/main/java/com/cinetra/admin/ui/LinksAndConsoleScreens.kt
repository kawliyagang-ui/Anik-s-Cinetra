package com.cinetra.admin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.admin.auth.signOutAdmin
import com.cinetra.admin.viewmodel.AdminViewModel
import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.Banner
import com.cinetra.shared.model.Category
import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Genre
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState
import com.cinetra.shared.util.UrlValidator

@Composable
fun AdminLinksScreen(viewModel: AdminViewModel) {
    val watchState by viewModel.watchLinks.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadLinks.collectAsStateWithLifecycle()
    val moviesState by viewModel.movies.collectAsStateWithLifecycle()
    val episodesState by viewModel.episodes.collectAsStateWithLifecycle()

    val watchLinks = (watchState as? UiState.Success)?.data.orEmpty()
    val downloadLinks = (downloadState as? UiState.Success)?.data.orEmpty()
    val movies = (moviesState as? UiState.Success)?.data.orEmpty()
    val episodes = (episodesState as? UiState.Success)?.data.orEmpty()

    var mode by remember { mutableStateOf("Watch") }
    var mediaType by remember { mutableStateOf("movie") }
    var targetId by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf("Streamrip") }
    var label by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("1080p") }
    var sizeLabel by remember { mutableStateOf("1.8 GB") }
    var url by remember { mutableStateOf("") }
    var embedMode by remember { mutableStateOf(true) }
    var urlError by remember { mutableStateOf<String?>(null) }

    val availableTargets = if (mediaType == "movie") {
        movies.map { it.id to it.title }
    } else {
        episodes.map { it.id to "S${it.seasonNumber}E${it.episodeNumber}: ${it.title}" }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Watch & Download Links", style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Watch", "Download").forEach { tab ->
                    FilterChip(
                        selected = mode == tab,
                        onClick = { mode = tab },
                        label = { Text("$tab Links") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinetraColors.Crimson,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }
            val linksError = if (mode == "Watch") (watchState as? UiState.Error)?.message else (downloadState as? UiState.Error)?.message
            if (!linksError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                PaneErrorCard(
                    title = "Failed to Load $mode Links",
                    message = linksError,
                    tagPrefix = "admin_links",
                    onRetry = { viewModel.retryAllSync() },
                )
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Add Authorized $mode Source", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("movie" to "Movie", "episode" to "Episode").forEach { (key, title) ->
                        FilterChip(
                            selected = mediaType == key,
                            onClick = { mediaType = key; targetId = "" },
                            label = { Text(title) },
                        )
                    }
                }
                if (availableTargets.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableTargets, key = { it.first }) { (id, title) ->
                            FilterChip(
                                selected = targetId == id,
                                onClick = { targetId = id },
                                label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = targetId,
                    onValueChange = { targetId = it },
                    label = { Text("Target Movie or Episode ID*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(UrlValidator.permittedProviders(), key = { it }) { p ->
                        FilterChip(selected = provider == p, onClick = { provider = p }, label = { Text(p) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = quality, onValueChange = { quality = it }, label = { Text("Quality") }, modifier = Modifier.weight(1f), singleLine = true)
                    if (mode == "Watch") {
                        OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, modifier = Modifier.weight(1f), singleLine = true)
                    } else {
                        OutlinedTextField(value = sizeLabel, onValueChange = { sizeLabel = it }, label = { Text("File Size") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; urlError = null },
                    label = { Text("HTTPS Stream / Download URL*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (mode == "Watch") {
                    ToggleLine("In-App Embed Player (Streamrip/VidRift)", embedMode) { embedMode = it }
                }
                if (!urlError.isNullOrBlank()) {
                    Text(urlError!!, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.RoseError)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (!UrlValidator.isValidHttpsUrl(url)) {
                            urlError = "URL must be a valid https:// link."
                            return@Button
                        }
                        if (targetId.isBlank()) {
                            urlError = "Select or enter a target movie/episode ID."
                            return@Button
                        }
                        if (mode == "Watch") {
                            viewModel.saveWatchLink(
                                WatchLink(
                                    mediaType = mediaType,
                                    targetId = targetId,
                                    provider = provider,
                                    label = label.ifBlank { "$provider $quality" },
                                    url = url,
                                    embedMode = embedMode,
                                    quality = quality,
                                    published = true,
                                )
                            )
                        } else {
                            viewModel.saveDownloadLink(
                                DownloadLink(
                                    mediaType = mediaType,
                                    targetId = targetId,
                                    provider = provider,
                                    quality = quality,
                                    fileSizeLabel = sizeLabel,
                                    url = url,
                                    published = true,
                                )
                            )
                        }
                        url = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    modifier = Modifier.fillMaxWidth().testTag("save_link_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Publish $mode Link", color = Color.White)
                }
            }
        }

        if (mode == "Watch") {
            if (watchState is UiState.Loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CinetraColors.GoldStar)
                    }
                }
            } else if (watchLinks.isEmpty() && watchState is UiState.Success) {
                item { EmptyStateView("No Watch Links", "Add Streamrip, VidRift, or HTTPS streaming links above.", Icons.Default.Link) }
            } else {
                items(watchLinks, key = { it.id }) { link ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${link.label} (${link.quality})", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                                Text("${link.mediaType} • ${link.targetId}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                                Text(link.url, style = MaterialTheme.typography.labelSmall, color = CinetraColors.Slate, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            StatusPill(if (link.published) "LIVE" else "HIDDEN", if (link.published) CinetraColors.Emerald else CinetraColors.Amber)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.toggleWatchLinkPublished(link) }, modifier = Modifier.weight(1f)) {
                                Text(if (link.published) "Unpublish" else "Publish", color = CinetraColors.Chalk)
                            }
                            IconButton(onClick = { viewModel.deleteWatchLink(link.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                            }
                        }
                    }
                }
            }
        } else {
            if (downloadState is UiState.Loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CinetraColors.GoldStar)
                    }
                }
            } else if (downloadLinks.isEmpty() && downloadState is UiState.Success) {
                item { EmptyStateView("No Download Links", "Add multi-quality HTTPS download sources above.", Icons.Default.Download) }
            } else {
                items(downloadLinks, key = { it.id }) { link ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${link.quality} • ${link.provider} ${link.fileSizeLabel}", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                                Text("${link.mediaType} • ${link.targetId}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                                Text(link.url, style = MaterialTheme.typography.labelSmall, color = CinetraColors.Slate, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            StatusPill(if (link.published) "LIVE" else "HIDDEN", if (link.published) CinetraColors.Emerald else CinetraColors.Amber)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.toggleDownloadLinkPublished(link) }, modifier = Modifier.weight(1f)) {
                                Text(if (link.published) "Unpublish" else "Publish", color = CinetraColors.Chalk)
                            }
                            IconButton(onClick = { viewModel.deleteDownloadLink(link.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminConsoleHubScreen(
    viewModel: AdminViewModel,
    selectedSubTab: String = "Homepage",
    onSelectSubTab: (String) -> Unit = {},
) {
    val subTabs = listOf("Homepage", "Categories", "Users", "Fan Users", "Alerts", "Settings")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding(),
    ) {
        Text(
            text = "Console Controls",
            style = MaterialTheme.typography.headlineMedium,
            color = CinetraColors.Chalk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(subTabs, key = { it }) { t ->
                FilterChip(
                    selected = selectedSubTab == t,
                    onClick = { onSelectSubTab(t) },
                    label = { Text(t) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinetraColors.Crimson,
                        selectedLabelColor = Color.White,
                    ),
                    modifier = Modifier.testTag("admin_console_tab_${t.lowercase().replace(' ', '_')}"),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        when (selectedSubTab) {
            "Homepage" -> HomepageManagerPane(viewModel)
            "Categories" -> CategoriesGenresPane(viewModel)
            "Users" -> UsersManagerPane(viewModel)
            "Fan Users" -> FanCardUsersPane(viewModel)
            "Alerts" -> NotificationsManagerPane(viewModel)
            "Settings" -> AppSettingsPane(viewModel)
        }
    }
}

@Composable
private fun HomepageManagerPane(viewModel: AdminViewModel) {
    val bannersState by viewModel.banners.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val banners = (bannersState as? UiState.Success)?.data.orEmpty()

    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var imageUrl by remember { mutableStateOf("") }
    var targetId by remember { mutableStateOf("") }
    var mediaType by remember { mutableStateOf("movie") }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        (bannersState as? UiState.Error)?.let { err ->
            item(key = "banners_error_card") {
                PaneErrorCard(
                    title = "Failed to Load Banners",
                    message = err.message,
                    tagPrefix = "banners",
                    onRetry = { viewModel.retryAllSync() },
                )
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Hero Banners", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Banner Title*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = imageUrl, onValueChange = { imageUrl = it }, label = { Text("Banner HTTPS Image URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetId, onValueChange = { targetId = it }, label = { Text("Target Movie/TV ID*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("movie", "tv").forEach { t ->
                        FilterChip(selected = mediaType == t, onClick = { mediaType = t }, label = { Text(t.uppercase()) })
                    }
                }
                Button(
                    onClick = {
                        if (title.isNotBlank() && targetId.isNotBlank()) {
                            viewModel.saveBanner(Banner(title = title, subtitle = subtitle, imageUrl = imageUrl, mediaType = mediaType, targetId = targetId, sortOrder = banners.size, published = true))
                            title = ""; subtitle = ""; imageUrl = ""; targetId = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Publish Banner", color = Color.White) }
            }
        }

        if (bannersState is UiState.Loading) {
            item(key = "banners_loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinetraColors.GoldStar)
                }
            }
        } else {
            items(banners, key = { it.id }) { b ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                            Text("${b.mediaType} • ${b.targetId}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                        }
                        OutlinedButton(onClick = { viewModel.toggleBannerPublished(b) }) {
                            Text(if (b.published) "Unpublish" else "Publish", color = CinetraColors.Chalk)
                        }
                        IconButton(onClick = { viewModel.deleteBanner(b.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriesGenresPane(viewModel: AdminViewModel) {
    val categoriesState by viewModel.categories.collectAsStateWithLifecycle()
    val genresState by viewModel.genres.collectAsStateWithLifecycle()
    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val genres = (genresState as? UiState.Success)?.data.orEmpty()

    var catName by remember { mutableStateOf("") }
    var genreName by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val catErr = (categoriesState as? UiState.Error)?.message ?: (genresState as? UiState.Error)?.message
        if (!catErr.isNullOrBlank()) {
            item(key = "categories_error_card") {
                PaneErrorCard(
                    title = "Failed to Load Categories / Genres",
                    message = catErr,
                    tagPrefix = "categories",
                    onRetry = { viewModel.retryAllSync() },
                )
            }
        } else if (categoriesState is UiState.Loading || genresState is UiState.Loading) {
            item(key = "categories_loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinetraColors.GoldStar)
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Categories", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = catName, onValueChange = { catName = it }, label = { Text("Category Name") }, modifier = Modifier.weight(1f), singleLine = true)
                    Button(
                        onClick = {
                            if (catName.isNotBlank()) {
                                viewModel.saveCategory(Category(name = catName, sortOrder = categories.size, published = true))
                                catName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    ) { Text("Add", color = Color.White) }
                }
                categories.forEach { cat ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(cat.name, color = CinetraColors.Chalk)
                        IconButton(onClick = { viewModel.deleteCategory(cat.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                        }
                    }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Genres", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = genreName, onValueChange = { genreName = it }, label = { Text("Genre Name") }, modifier = Modifier.weight(1f), singleLine = true)
                    Button(
                        onClick = {
                            if (genreName.isNotBlank()) {
                                viewModel.saveGenre(Genre(name = genreName, published = true))
                                genreName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    ) { Text("Add", color = Color.White) }
                }
                genres.forEach { g ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(g.name, color = CinetraColors.Chalk)
                        IconButton(onClick = { viewModel.deleteGenre(g.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsersManagerPane(viewModel: AdminViewModel) {
    val usersState by viewModel.users.collectAsStateWithLifecycle()
    val users = (usersState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        (usersState as? UiState.Error)?.let { err ->
            item(key = "users_error_card") {
                PaneErrorCard(
                    title = "Failed to Load Users",
                    message = err.message,
                    tagPrefix = "users",
                    onRetry = { viewModel.retryAllSync() },
                )
            }
        }
        item {
            val usersCountLabel = when (usersState) {
                is UiState.Error -> "ERR"
                UiState.Loading -> "…"
                is UiState.Success -> users.size.toString()
            }
            Text("Registered Users ($usersCountLabel)", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
        }
        if (usersState is UiState.Loading) {
            item(key = "users_loading_item") {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinetraColors.GoldStar)
                }
            }
        } else if (users.isEmpty() && usersState is UiState.Success) {
            item { EmptyStateView("No Registered Users", "Users who sign into Cinetra Main App will appear here.") }
        } else {
            items(users, key = { it.id }) { u ->
                val isSuspended = u.status == "suspended"
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(u.displayName.ifBlank { "Cinetra User" }, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                            Text("Alerts: ${if (u.notifyMovies) "Movies " else ""}${if (u.notifySeries) "Series" else ""}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                        }
                        StatusPill(
                            label = u.status.uppercase(),
                            color = if (isSuspended) CinetraColors.RoseError else CinetraColors.Emerald,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.setUserStatus(u.id, if (isSuspended) "active" else "suspended") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSuspended) CinetraColors.Emerald else CinetraColors.RoseError
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (isSuspended) "Reactivate User" else "Suspend User", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationsManagerPane(viewModel: AdminViewModel) {
    val notificationsState by viewModel.notifications.collectAsStateWithLifecycle()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()

    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("announcement") }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        (notificationsState as? UiState.Error)?.let { err ->
            item(key = "notifications_error_card") {
                PaneErrorCard(
                    title = "Failed to Load Notifications",
                    message = err.message,
                    tagPrefix = "notifications",
                    onRetry = { viewModel.retryAllSync() },
                )
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Broadcast Notification", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("announcement", "new_movie", "new_series", "new_episode"), key = { it }) { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Message*") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (title.isNotBlank() && message.isNotBlank()) {
                            viewModel.publishNotification(AppNotification(title = title, message = message, category = category, targetType = "none", published = true))
                            title = ""; message = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Publish Notification", color = Color.White)
                }
            }
        }

        if (notificationsState is UiState.Loading) {
            item(key = "notifications_loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinetraColors.GoldStar)
                }
            }
        } else if (notifications.isEmpty() && notificationsState is UiState.Success) {
            item(key = "notifications_empty") {
                EmptyStateView("No Notifications Sent", "Publish an alert above to broadcast to users.", Icons.Default.Notifications)
            }
        } else {
            items(notifications, key = { it.id }) { n ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(n.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                            Text(n.message, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                        }
                        IconButton(onClick = { viewModel.deleteNotification(n.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinetraColors.RoseError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppSettingsPane(viewModel: AdminViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val appSettingsState by viewModel.appSettingsState.collectAsStateWithLifecycle()
    val providerSettingsState by viewModel.providerSettingsState.collectAsStateWithLifecycle()
    val settings = (appSettingsState as? UiState.Success)?.data ?: viewModel.appSettings.collectAsStateWithLifecycle().value
    val providerSettings = (providerSettingsState as? UiState.Success)?.data ?: viewModel.providerSettings.collectAsStateWithLifecycle().value

    var appName by remember(settings.appName) { mutableStateOf(settings.appName) }
    var logoUrl by remember(settings.logoUrl) { mutableStateOf(settings.logoUrl) }
    var accentHex by remember(settings.accentColorHex) { mutableStateOf(settings.accentColorHex) }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val settingsError = (appSettingsState as? UiState.Error)?.message ?: (providerSettingsState as? UiState.Error)?.message
        if (!settingsError.isNullOrBlank()) {
            item(key = "settings_error_card") {
                PaneErrorCard(
                    title = "Failed to Load Settings",
                    message = settingsError,
                    tagPrefix = "settings",
                    onRetry = { viewModel.retryAllSync() },
                )
            }
        } else if (appSettingsState is UiState.Loading || providerSettingsState is UiState.Loading) {
            item(key = "settings_loading_card") {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinetraColors.GoldStar)
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Streaming & Download Providers", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Text(
                    text = "Synced live via Firestore (app_settings/providers) to the Main App.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CinetraColors.Ash,
                )
                Spacer(modifier = Modifier.height(6.dp))
                ToggleLine("Enable VidRift Streaming Player", providerSettings.vidrift_enabled) {
                    viewModel.saveProviderSettings(providerSettings.copy(vidrift_enabled = it))
                }
                ToggleLine("Enable StreamRip Download Provider", providerSettings.streamrip_enabled) {
                    viewModel.saveProviderSettings(providerSettings.copy(streamrip_enabled = it))
                }
                ToggleLine("Enable WATCH NOW Buttons", providerSettings.watch_now_enabled) {
                    viewModel.saveProviderSettings(providerSettings.copy(watch_now_enabled = it))
                }
                ToggleLine("Enable DOWNLOAD Buttons", providerSettings.download_enabled) {
                    viewModel.saveProviderSettings(providerSettings.copy(download_enabled = it))
                }
                ToggleLine("Enable Movies Playback & Downloads", providerSettings.movies_enabled) {
                    viewModel.saveProviderSettings(providerSettings.copy(movies_enabled = it))
                }
                ToggleLine("Enable TV Episodes Playback & Downloads", providerSettings.tv_episodes_enabled) {
                    viewModel.saveProviderSettings(providerSettings.copy(tv_episodes_enabled = it))
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Default Streaming Provider", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("vidrift" to "VidRift", "custom" to "Custom Links").forEach { (key, title) ->
                        FilterChip(
                            selected = providerSettings.default_streaming_provider == key,
                            onClick = { viewModel.saveProviderSettings(providerSettings.copy(default_streaming_provider = key)) },
                            label = { Text(title) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.Crimson,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Default Download Provider", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("streamrip" to "StreamRip", "custom" to "Custom Mirrors").forEach { (key, title) ->
                        FilterChip(
                            selected = providerSettings.default_download_provider == key,
                            onClick = { viewModel.saveProviderSettings(providerSettings.copy(default_download_provider = key)) },
                            label = { Text(title) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.Crimson,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Provider Priority Order", style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                val priorityList = providerSettings.provider_priority.ifEmpty { listOf("vidrift", "streamrip", "custom") }
                priorityList.forEachIndexed { index, key ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${index + 1}. ${key.uppercase()}", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Chalk)
                        Row {
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    val next = priorityList.toMutableList()
                                    next.removeAt(index)
                                    next.add(index - 1, key)
                                    viewModel.saveProviderSettings(providerSettings.copy(provider_priority = next))
                                },
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = CinetraColors.Chalk)
                            }
                            IconButton(
                                enabled = index < priorityList.lastIndex,
                                onClick = {
                                    val next = priorityList.toMutableList()
                                    next.removeAt(index)
                                    next.add(index + 1, key)
                                    viewModel.saveProviderSettings(providerSettings.copy(provider_priority = next))
                                },
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = CinetraColors.Chalk)
                            }
                        }
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Home Page OTT Sections & Ordering", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Text(
                    text = "Configure live visibility and ordering of the 9 OTT Home sections synced to Main App.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CinetraColors.Ash,
                )
                Spacer(modifier = Modifier.height(8.dp))

                val sectionDisplayNames = mapOf(
                    "hero" to "1. Hero Banner Slider",
                    "categories" to "2. Categories & Genres",
                    "latest" to "3. Latest Releases",
                    "popular_movies_series" to "4. Popular Movies & Series",
                    "ott_trending" to "5. Trending on OTT (Netflix, Prime, Disney+, Max, Apple TV+, Hulu, Paramount+, Peacock, Crunchyroll)",
                    "top_10_movies" to "6. Top 10 Movies",
                    "top_10_series" to "7. Top 10 Series",
                    "browse_language" to "8. Browse by Language",
                    "upcoming" to "9. Upcoming Movies & Series",
                )

                val currentOrder = settings.normalized().sectionOrder

                currentOrder.forEachIndexed { index, key ->
                    val displayName = sectionDisplayNames[key] ?: key
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(displayName, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Chalk, modifier = Modifier.weight(1f))
                        Row {
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    val next = currentOrder.toMutableList()
                                    next.removeAt(index)
                                    next.add(index - 1, key)
                                    viewModel.saveAppSettings(settings.copy(sectionOrder = next))
                                },
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = CinetraColors.Chalk)
                            }
                            IconButton(
                                enabled = index < currentOrder.lastIndex,
                                onClick = {
                                    val next = currentOrder.toMutableList()
                                    next.removeAt(index)
                                    next.add(index + 1, key)
                                    viewModel.saveAppSettings(settings.copy(sectionOrder = next))
                                },
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = CinetraColors.Chalk)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Section Visibility Toggles", style = MaterialTheme.typography.titleMedium, color = CinetraColors.CrimsonBright)
                ToggleLine("Hero Banner Slider", settings.heroEnabled) { viewModel.saveAppSettings(settings.copy(heroEnabled = it)) }
                ToggleLine("Latest Releases Section", settings.latestEnabled) { viewModel.saveAppSettings(settings.copy(latestEnabled = it)) }
                ToggleLine("Popular Movies & Series", settings.trendingEnabled) { viewModel.saveAppSettings(settings.copy(trendingEnabled = it)) }
                ToggleLine("Trending on OTT Section", settings.ottTrendingEnabled) { viewModel.saveAppSettings(settings.copy(ottTrendingEnabled = it)) }
                ToggleLine("Top 10 Movies", settings.top10MoviesEnabled) { viewModel.saveAppSettings(settings.copy(top10MoviesEnabled = it)) }
                ToggleLine("Top 10 Series", settings.top10TvEnabled) { viewModel.saveAppSettings(settings.copy(top10TvEnabled = it)) }
                ToggleLine("Browse by Language", settings.languageBrowseEnabled) { viewModel.saveAppSettings(settings.copy(languageBrowseEnabled = it)) }
                ToggleLine("Upcoming Movies & Series", settings.upcomingEnabled) { viewModel.saveAppSettings(settings.copy(upcomingEnabled = it)) }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Cinetra Branding & Global Toggles", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = logoUrl, onValueChange = { logoUrl = it }, label = { Text("Logo HTTPS URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = accentHex, onValueChange = { accentHex = it }, label = { Text("Accent Color Hex") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ToggleLine("Global Notifications Enabled", settings.notificationsEnabled) { viewModel.saveAppSettings(settings.copy(notificationsEnabled = it)) }
                ToggleLine("Public Catalog Visibility", settings.catalogPublic) { viewModel.saveAppSettings(settings.copy(catalogPublic = it)) }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.saveAppSettings(
                            settings.copy(
                                appName = appName.ifBlank { "Cinetra" },
                                logoUrl = logoUrl,
                                accentColorHex = accentHex.ifBlank { "#E50914" },
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save Branding Settings", color = Color.White) }
            }
        }

        item {
            var fbPage by remember(settings.facebookPageUrl) { mutableStateOf(settings.facebookPageUrl) }
            var fbGroup by remember(settings.facebookGroupUrl) { mutableStateOf(settings.facebookGroupUrl) }
            var telegram by remember(settings.telegramUrl) { mutableStateOf(settings.telegramUrl) }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Social Links", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Text("Configure official community links displayed in the Main App Settings screen.", style = MaterialTheme.typography.bodySmall, color = CinetraColors.Ash)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = fbPage, onValueChange = { fbPage = it }, label = { Text("Facebook Page URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = fbGroup, onValueChange = { fbGroup = it }, label = { Text("Facebook Group URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = telegram, onValueChange = { telegram = it }, label = { Text("Telegram Channel URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.saveAppSettings(
                            settings.copy(
                                facebookPageUrl = fbPage,
                                facebookGroupUrl = fbGroup,
                                telegramUrl = telegram.ifBlank { "https://t.me/cinetraup" },
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save Social Links", color = Color.White) }
            }
        }

        item {
            var smartLink by remember(settings.adSmartLink) { mutableStateOf(settings.adSmartLink) }
            var gateEnabled by remember(settings.adGateEnabled) { mutableStateOf(settings.adGateEnabled) }

            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Advertisement (Smart Link Ad Gate)", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                Text("Users watch a 10s ad before play or download. Unlocks ad-free playback for 6 hours.", style = MaterialTheme.typography.bodySmall, color = CinetraColors.Ash)
                Spacer(modifier = Modifier.height(8.dp))
                ToggleLine("Enable Ad Gate System", gateEnabled) { gateEnabled = it }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = smartLink,
                    onValueChange = { smartLink = it },
                    label = { Text("Smart Link Ad URL (HTTPS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.saveAppSettings(
                            settings.copy(
                                adSmartLink = smartLink,
                                adGateEnabled = gateEnabled,
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save Ad Gate Settings", color = Color.White) }
            }
        }

        item {
            OutlinedButton(
                onClick = { signOutAdmin(credentialManager, scope) },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CinetraColors.CrimsonBright)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out of Cinetra Admin", color = CinetraColors.Chalk)
            }
        }
    }
}

@Composable
private fun PaneErrorCard(
    title: String,
    message: String,
    tagPrefix: String,
    onRetry: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_error_card"),
        accentBorder = true,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = title,
                tint = CinetraColors.RoseError,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CinetraColors.Chalk,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = CinetraColors.Ash,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.GoldStar),
                modifier = Modifier.testTag("${tagPrefix}_retry_button"),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = CinetraColors.Obsidian)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry Loading", color = CinetraColors.Obsidian, fontWeight = FontWeight.Bold)
            }
        }
    }
}
