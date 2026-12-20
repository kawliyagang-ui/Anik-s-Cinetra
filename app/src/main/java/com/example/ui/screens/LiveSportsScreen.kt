package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.util.M3uParser
import com.example.R
import com.example.data.LiveSportsFavoritesStore
import com.example.data.LiveSportsRepository
import com.example.data.LiveSportsUiState
import com.example.player.UniversalPlaybackItem
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import kotlinx.coroutines.CancellationException

/**
 * Strictly read-only Live Sports screen for the main Cinetra app.
 * No playlist import, URL entry, or Firestore write paths exist here.
 */
@Composable
fun LiveSportsScreen(
    onPlayChannel: (UniversalPlaybackItem) -> Unit,
    onBack: () -> Unit,
    onOpenMatchCentre: () -> Unit = {},
    onOpenChannelFinder: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val palette = CinetraTheme.palette

    val databaseId = remember {
        runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    }
    val db = remember(databaseId) {
        runCatching {
            if (databaseId.isNotEmpty()) FirebaseFirestore.getInstance(databaseId) else null
        }.getOrNull()
    }
    val repository = remember(db, databaseId) { LiveSportsRepository(db, context, databaseId) }
    val favStore = remember { LiveSportsFavoritesStore(context) }

    var refreshTrigger by remember { mutableIntStateOf(0) }
    var channelsState by remember(repository) {
        mutableStateOf<LiveSportsUiState>(
            LiveSportsUiState.Loading(cachedChannels = repository.loadCachedChannels())
        )
    }

    LaunchedEffect(repository, refreshTrigger) {
        channelsState = LiveSportsUiState.Loading(cachedChannels = repository.loadCachedChannels())
        var resolved: LiveSportsUiState? = null
        try {
            resolved = repository.loadLiveSports()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            resolved = LiveSportsUiState.Error(
                message = e.localizedMessage ?: "Unable to load Live Sports right now.",
                cachedChannels = repository.loadCachedChannels(),
            )
        } finally {
            channelsState = resolved ?: LiveSportsUiState.Error(
                message = "Loading interrupted. Tap Retry.",
                cachedChannels = repository.loadCachedChannels(),
            )
        }
    }

    val favorites by favStore.favorites.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("All") }
    var showFavoritesOnly by remember { mutableStateOf(false) }

    val allChannels = when (val st = channelsState) {
        is LiveSportsUiState.Loading -> st.cachedChannels
        is LiveSportsUiState.Success -> st.channels
        is LiveSportsUiState.Error -> st.cachedChannels
    }

    val groups = remember(allChannels) {
        M3uParser.extractGroupChips(allChannels)
    }

    LaunchedEffect(groups) {
        if (groups.none { it.equals(selectedGroup, ignoreCase = true) }) {
            selectedGroup = "All"
        }
    }

    val filteredChannels = remember(allChannels, searchQuery, selectedGroup, showFavoritesOnly, favorites) {
        M3uParser.filterChannels(
            channels = allChannels,
            query = searchQuery,
            selectedGroup = selectedGroup,
            favoritesOnly = showFavoritesOnly,
            favoriteIds = favorites,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .testTag("live_sports_screen"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurface)
                        .border(1.dp, palette.glassBorder, CircleShape)
                        .testTag("live_sports_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Live Sports",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.accentBright,
                    )
                    Text(
                        text = when (channelsState) {
                            is LiveSportsUiState.Loading ->
                                if (allChannels.isNotEmpty()) "Refreshing ${allChannels.size} channels..."
                                else "Loading channels..."
                            is LiveSportsUiState.Error ->
                                if (allChannels.isNotEmpty()) "${allChannels.size} saved • Refresh failed"
                                else "Unable to load channels"
                            is LiveSportsUiState.Success ->
                                "${allChannels.size} channel${if (allChannels.size == 1) "" else "s"} available"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { refreshTrigger++ },
                    enabled = channelsState !is LiveSportsUiState.Loading,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("live_sports_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh channels",
                        tint = if (channelsState is LiveSportsUiState.Loading) palette.textSecondary.copy(alpha = 0.4f) else palette.accentBright,
                    )
                }
                IconButton(
                    onClick = { showFavoritesOnly = !showFavoritesOnly },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("filter_favorites_button"),
                ) {
                    Icon(
                        imageVector = if (showFavoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Show favorites only",
                        tint = if (showFavoritesOnly) palette.accentBright else palette.textSecondary,
                    )
                }
            }
        }

        // Compact Match Centre & AI Channel Finder entry chips (grid + group chips untouched below)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onOpenMatchCentre,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("live_sports_match_centre_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsSoccer,
                    contentDescription = "Open Match Centre",
                    tint = palette.accentBright,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Match Centre", color = palette.accentBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onOpenChannelFinder,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("live_sports_ai_finder_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Ask AI Channel Finder",
                    tint = palette.accentBright,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ask AI", color = palette.accentBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (channelsState is LiveSportsUiState.Loading && allChannels.isNotEmpty()) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = palette.accentBright,
                trackColor = palette.glassSurface,
            )
        }

        if (channelsState is LiveSportsUiState.Error && allChannels.isNotEmpty()) {
            val errState = channelsState as LiveSportsUiState.Error
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("live_sports_cached_error_banner"),
                accentBorder = true,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = "Refresh error",
                        tint = palette.roseError,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Showing saved channels",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = errState.message,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { refreshTrigger++ },
                        border = BorderStroke(1.dp, palette.accentBright),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_sports_retry_button"),
                    ) {
                        Text("Retry", color = palette.accentBright)
                    }
                }
            }
        }

        if (allChannels.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search channels or groups...") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "Search", tint = palette.accentBright)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_sports_search_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.glassBorder,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                ),
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (groups.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_sports_group_chips"),
                ) {
                    items(groups, key = { it }) { group ->
                        FilterChip(
                            selected = selectedGroup.equals(group, ignoreCase = true),
                            onClick = { selectedGroup = group },
                            label = { Text(group, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.accent,
                                selectedLabelColor = palette.onAccent,
                            ),
                            modifier = Modifier.testTag(
                                "live_sports_group_${group.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")}"
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (filteredChannels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateView(
                        title = if (showFavoritesOnly) "No Favorite Channels" else "No Matching Channels",
                        subtitle = if (showFavoritesOnly) {
                            "Tap the heart icon on any channel to save it here."
                        } else {
                            "Try another search query or group filter."
                        },
                        icon = Icons.Filled.Search,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("live_sports_channels_grid"),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = filteredChannels,
                        key = { it.id },
                        contentType = { "live_channel" },
                    ) { channel ->
                        val isFav = favorites.contains(channel.id)
                        LiveSportsChannelGridTile(
                            channel = channel,
                            isFavorite = isFav,
                            onPlay = {
                                val playbackItem = UniversalPlaybackItem(
                                    playbackId = channel.id,
                                    uri = Uri.parse(channel.streamUrl),
                                    title = channel.name,
                                    subtitle = channel.groupTitle,
                                    posterUrl = channel.logoUrl,
                                    isLocalOffline = false,
                                    mediaType = "live_sports",
                                )
                                onPlayChannel(playbackItem)
                            },
                            onToggleFavorite = { favStore.toggleFavorite(channel.id) },
                        )
                    }
                }
            }
        } else {
            when (val state = channelsState) {
                is LiveSportsUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("live_sports_loading"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = palette.accentBright)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Loading Live Sports...", color = palette.textSecondary)
                        }
                    }
                }

                is LiveSportsUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("live_sports_error"),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentBorder = true,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = "Error",
                                    tint = palette.roseError,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = "Unable to Load Live Sports",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                    textAlign = TextAlign.Center,
                                )
                                Button(
                                    onClick = { refreshTrigger++ },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accentBright,
                                        contentColor = palette.onAccent,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("live_sports_retry_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                is LiveSportsUiState.Success -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("live_sports_empty"),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LiveTv,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = "এখনো কোনো চ্যানেল নেই • No channels yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Published channels will appear here automatically.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                    textAlign = TextAlign.Center,
                                )
                                OutlinedButton(
                                    onClick = { refreshTrigger++ },
                                    border = BorderStroke(1.dp, palette.accentBright),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("live_sports_empty_retry_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = palette.accentBright)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Refresh", color = palette.accentBright)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSportsChannelGridTile(
    channel: LiveSportsChannel,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val context = LocalContext.current
    val tileShape = RoundedCornerShape(14.dp)
    val logoShape = RoundedCornerShape(10.dp)
    val logoContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val initials = remember(channel.name) { computeChannelInitials(channel.name) }
    val groupLabel = remember(channel.groupTitle) {
        M3uParser.splitChannelGroups(channel.groupTitle).joinToString(" • ")
    }

    val imageRequest = remember(channel.logoUrl, context) {
        if (channel.logoUrl.isBlank()) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(channel.logoUrl)
                .memoryCacheKey(channel.logoUrl)
                .diskCacheKey(channel.logoUrl)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(256, 256)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }
    val painter = rememberAsyncImagePainter(model = imageRequest)
    val showImage = imageRequest != null && painter.state is AsyncImagePainter.State.Success

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_card_${channel.id}"),
        shape = tileShape,
        contentPadding = PaddingValues(8.dp),
        onClick = onPlay,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .clip(logoShape)
                        .background(logoContainerColor)
                        .border(0.8.dp, palette.glassBorder, logoShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!showImage) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.18f))
                                .border(1.dp, palette.accentBright.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentBright,
                                maxLines = 1,
                            )
                        }
                    }
                    if (imageRequest != null) {
                        Image(
                            painter = painter,
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = channel.name,
                    color = palette.textPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Surface(
                    color = palette.accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = groupLabel,
                        color = palette.accentBright,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .testTag("fav_button_${channel.id}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(palette.surface.copy(alpha = 0.78f))
                        .border(0.75.dp, palette.glassBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                        tint = if (isFavorite) palette.accentBright else palette.textSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

private fun computeChannelInitials(name: String): String {
    val words = name.trim()
        .split(Regex("[\\s\\-_|:]+"))
        .map { word -> word.filter { it.isLetterOrDigit() } }
        .filter { it.isNotEmpty() }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
        words.size == 1 -> words[0].take(2).uppercase(Locale.US)
        else -> "TV"
    }
}
