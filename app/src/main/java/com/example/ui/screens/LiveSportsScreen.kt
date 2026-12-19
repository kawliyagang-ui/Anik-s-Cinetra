package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.util.M3uParser
import com.cinetra.shared.util.UiState
import com.example.R
import com.example.data.LiveSportsFavoritesStore
import com.example.data.LiveSportsRepository
import com.example.player.UniversalPlaybackItem
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Strictly read-only Live Sports screen for the main Cinetra app.
 * No playlist import, URL entry, or Firestore write paths exist here.
 */
@Composable
fun LiveSportsScreen(
    onPlayChannel: (UniversalPlaybackItem) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val palette = CinetraTheme.palette

    val db = remember {
        runCatching {
            val dbId = context.getString(R.string.firestore_database_id).trim()
            if (dbId.isNotEmpty()) FirebaseFirestore.getInstance(dbId) else null
        }.getOrNull()
    }
    val repository = remember(db) { LiveSportsRepository(db, context) }
    val favStore = remember { LiveSportsFavoritesStore(context) }

    val channelsState by repository.observeLiveSportsState().collectAsState(initial = UiState.Loading)
    val favorites by favStore.favorites.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("All") }
    var showFavoritesOnly by remember { mutableStateOf(false) }

    val allChannels = (channelsState as? UiState.Success)?.data.orEmpty()
    val groups = remember(allChannels) {
        listOf("All") + allChannels.map { it.groupTitle.ifBlank { M3uParser.DEFAULT_GROUP } }.distinct().sorted()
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
                            UiState.Loading -> "Loading channels..."
                            is UiState.Error -> "Unable to refresh"
                            is UiState.Success -> "${allChannels.size} channel${if (allChannels.size == 1) "" else "s"} available"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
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

            if (groups.size > 2) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(groups, key = { it }) { group ->
                        FilterChip(
                            selected = selectedGroup == group,
                            onClick = { selectedGroup = group },
                            label = { Text(group) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.accent,
                                selectedLabelColor = palette.onAccent,
                            ),
                            modifier = Modifier.testTag("live_sports_group_${group.lowercase().replace(' ', '_')}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        when (val state = channelsState) {
            UiState.Loading -> {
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

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("live_sports_error"),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateView(
                        title = "Unable to Load Live Sports",
                        subtitle = state.message,
                        icon = Icons.Filled.ErrorOutline,
                    )
                }
            }

            is UiState.Success -> {
                if (allChannels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("live_sports_empty"),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyStateView(
                            title = "No live sports channels yet",
                            subtitle = "Published channels will appear here automatically.",
                            icon = Icons.Filled.LiveTv,
                        )
                    }
                } else if (filteredChannels.isEmpty()) {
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
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("live_sports_channels_list"),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredChannels, key = { it.id }) { channel ->
                            val isFav = favorites.contains(channel.id)
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("channel_card_${channel.id}"),
                                onClick = {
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
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (channel.logoUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = channel.logoUrl,
                                            contentDescription = channel.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(palette.surfaceVariant),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(palette.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = null,
                                                tint = palette.accentBright,
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = channel.name,
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Surface(
                                            color = palette.accent.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Text(
                                                text = channel.groupTitle,
                                                color = palette.accentBright,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { favStore.toggleFavorite(channel.id) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("fav_button_${channel.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                                            tint = if (isFav) palette.accentBright else palette.textSecondary,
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
