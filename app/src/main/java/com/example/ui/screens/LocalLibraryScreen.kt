package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.example.data.localmedia.LocalVideoEntity
import com.example.data.localmedia.LocalVideoThumbnailLoader
import com.example.ui.player.formatDurationMs
import com.example.viewmodel.MainViewModel

private enum class LocalFilterTab(val label: String) {
    ALL("All Videos"),
    FOLDERS("Folders"),
    CONTINUE("Continue Watching"),
    FAVORITES("Favorites"),
    RECENT("Recently Played"),
}

private enum class LocalSortMode(val label: String) {
    DATE_ADDED("Newest"),
    NAME("Name"),
    DURATION("Duration"),
    SIZE("Size"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalLibraryScreen(
    viewModel: MainViewModel,
    onPlayLocalVideo: (LocalVideoEntity, List<LocalVideoEntity>) -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val videos by viewModel.localVideos.collectAsStateWithLifecycle()
    val folders by viewModel.localSafFolders.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(LocalFilterTab.ALL) }
    var sortMode by remember { mutableStateOf(LocalSortMode.DATE_ADDED) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolderFilter by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshLocalLibrary(silent = true)
    }

    val importVideosLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importLocalVideos(uris)
        }
    }

    val importFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.importLocalFolder(treeUri)
        }
    }

    val displayedVideos = remember(videos, activeTab, sortMode, searchQuery, selectedFolderFilter) {
        val tabFiltered = when (activeTab) {
            LocalFilterTab.ALL -> videos
            LocalFilterTab.FOLDERS -> if (selectedFolderFilter == null) videos else videos.filter { it.folderName == selectedFolderFilter }
            LocalFilterTab.CONTINUE -> videos.filter { it.lastPositionMs > 2_000L && (it.durationMs <= 0L || it.lastPositionMs < it.durationMs - 5_000L) }
                .sortedByDescending { it.lastPlayedAtMs ?: 0L }
            LocalFilterTab.FAVORITES -> videos.filter { it.isFavorite }
            LocalFilterTab.RECENT -> videos.filter { (it.lastPlayedAtMs ?: 0L) > 0L }.sortedByDescending { it.lastPlayedAtMs ?: 0L }
        }
        val queryFiltered = if (searchQuery.isBlank()) {
            tabFiltered
        } else {
            val q = searchQuery.trim()
            tabFiltered.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.folderName.contains(q, ignoreCase = true) ||
                    it.codecSummary.contains(q, ignoreCase = true)
            }
        }
        when (sortMode) {
            LocalSortMode.DATE_ADDED -> queryFiltered.sortedByDescending { it.addedAtMs }
            LocalSortMode.NAME -> queryFiltered.sortedBy { it.title.lowercase() }
            LocalSortMode.DURATION -> queryFiltered.sortedByDescending { it.durationMs }
            LocalSortMode.SIZE -> queryFiltered.sortedByDescending { it.sizeBytes }
        }
    }

    val folderGroups = remember(videos) {
        videos.groupBy { it.folderName }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CinetraColors.GlassSurface)
                            .testTag("local_library_back"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CinetraColors.Chalk)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Local Video Player", style = MaterialTheme.typography.headlineSmall, color = CinetraColors.Chalk)
                        Text("${videos.size} accessible videos • ExoPlayer + LibVLC", style = MaterialTheme.typography.bodySmall, color = CinetraColors.Ash)
                    }
                }
                Row {
                    IconButton(onClick = { viewModel.refreshLocalLibrary(silent = false) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan Library", tint = CinetraColors.Chalk)
                    }
                    IconButton(onClick = onOpenPlayerSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Player Settings", tint = CinetraColors.CrimsonBright)
                    }
                }
            }
        }

        // Import Videos & Add Folder (Scoped Storage SAF - zero broad permissions needed)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { importVideosLauncher.launch(arrayOf("video/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("import_videos_saf_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Videos", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { importFolderLauncher.launch(null) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("import_folder_saf_button"),
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = CinetraColors.CrimsonBright)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Folder", color = CinetraColors.Chalk)
                }
            }
        }

        // Search
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search filename, folder, HEVC, MKV, AV1...", color = CinetraColors.Ash) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CinetraColors.Ash) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinetraColors.Crimson,
                    unfocusedBorderColor = CinetraColors.GlassBorder,
                    focusedTextColor = CinetraColors.Chalk,
                    unfocusedTextColor = CinetraColors.Chalk,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Library Tabs
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LocalFilterTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = {
                            activeTab = tab
                            if (tab != LocalFilterTab.FOLDERS) selectedFolderFilter = null
                        },
                        label = { Text(tab.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinetraColors.Crimson,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }
        }

        // Sort Chips
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sort:", color = CinetraColors.Ash, modifier = Modifier.align(Alignment.CenterVertically))
                LocalSortMode.entries.forEach { mode ->
                    FilterChip(
                        selected = sortMode == mode,
                        onClick = { sortMode = mode },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinetraColors.Charcoal,
                            selectedLabelColor = CinetraColors.CrimsonBright,
                        ),
                    )
                }
            }
        }

        if (activeTab == LocalFilterTab.FOLDERS && folderGroups.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFolderFilter == null,
                            onClick = { selectedFolderFilter = null },
                            label = { Text("All (${videos.size})") },
                        )
                    }
                    items(folderGroups.keys.toList()) { folder ->
                        FilterChip(
                            selected = selectedFolderFilter == folder,
                            onClick = { selectedFolderFilter = if (selectedFolderFilter == folder) null else folder },
                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("$folder (${folderGroups[folder]?.size ?: 0})") },
                        )
                    }
                }
            }
        }

        if (folders.isNotEmpty() && activeTab == LocalFilterTab.FOLDERS) {
            items(folders, key = { it.treeUriString }) { safFolder ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = CinetraColors.CrimsonBright)
                            Column {
                                Text(safFolder.folderName, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                                Text("SAF Persisted Folder", style = MaterialTheme.typography.bodySmall, color = CinetraColors.Ash)
                            }
                        }
                        IconButton(onClick = { viewModel.removeSafFolder(safFolder.treeUriString) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Unlink folder", tint = CinetraColors.RoseError)
                        }
                    }
                }
            }
        }

        if (displayedVideos.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No Local Videos Found",
                    subtitle = "Tap Import Videos or Add Folder to load MP4, MKV, HEVC, WebM, AVI, MOV, TS, or AV1 files via Android Scoped Storage.",
                    icon = Icons.Default.Movie,
                )
            }
        } else {
            items(displayedVideos, key = { it.uriString }) { video ->
                LocalVideoRowCard(
                    video = video,
                    context = context,
                    onPlay = { onPlayLocalVideo(video, displayedVideos) },
                    onToggleFavorite = { viewModel.toggleLocalVideoFavorite(video.uriString, video.isFavorite) },
                    onDelete = { viewModel.removeLocalVideo(video.uriString) },
                )
            }
        }
    }
}

@Composable
private fun LocalVideoRowCard(
    video: LocalVideoEntity,
    context: android.content.Context,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    val uri = remember(video.uriString) { Uri.parse(video.uriString) }
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = video.uriString) {
        value = LocalVideoThumbnailLoader.loadThumbnail(context, uri)
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onPlay,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 112.dp, height = 68.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CinetraColors.Obsidian)
                    .border(1.dp, CinetraColors.GlassBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = video.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(Icons.Default.Movie, contentDescription = null, tint = CinetraColors.Ash, modifier = Modifier.size(28.dp))
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = CinetraColors.Chalk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    if (video.durationMs > 0L) append(formatDurationMs(video.durationMs))
                    if (video.sizeBytes > 0L) {
                        if (isNotEmpty()) append(" • ")
                        append(formatBytes(video.sizeBytes))
                    }
                    append(" • ${video.folderName}")
                }
                Text(meta, style = MaterialTheme.typography.bodySmall, color = CinetraColors.Ash, maxLines = 1, overflow = TextOverflow.Ellipsis)

                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (video.resolutionLabel.isNotBlank()) {
                        StatusPill(label = video.resolutionLabel, color = CinetraColors.CrimsonBright)
                    }
                    if (video.codecSummary.isNotBlank()) {
                        Text(
                            text = video.codecSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = CinetraColors.Ash,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (video.resumeFraction > 0.01f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { video.resumeFraction },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = CinetraColors.CrimsonBright,
                        trackColor = CinetraColors.Obsidian,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (video.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (video.isFavorite) CinetraColors.CrimsonBright else CinetraColors.Ash,
                    )
                }
                if (video.sourceKind == "SAF_FILE") {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = CinetraColors.Ash, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
