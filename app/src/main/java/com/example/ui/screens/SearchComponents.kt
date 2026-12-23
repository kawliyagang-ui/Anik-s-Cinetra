package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.tmdb.TmdbMediaDto
import com.cinetra.shared.ui.BrandedPosterPlaceholder
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.StatusPill
import com.example.search.PopularSearchChip
import com.example.search.SearchHistoryItem
import com.example.search.SearchMediaFilter
import com.example.search.SearchSortOption
import com.example.search.SmartSearchRanker
import java.util.Locale

@Composable
internal fun HighlightedQueryText(
    text: String,
    query: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    val palette = CinetraTheme.palette
    val ranges = remember(text, query) { SmartSearchRanker.highlightRanges(text, query) }
    val annotated = remember(text, ranges, palette.accentBright, palette.textPrimary) {
        buildAnnotatedString {
            var cursor = 0
            for (range in ranges) {
                if (range.first > cursor && cursor < text.length) {
                    append(text.substring(cursor, range.first.coerceAtMost(text.length)))
                }
                val start = range.first.coerceIn(0, text.length)
                val end = (range.last + 1).coerceIn(start, text.length)
                if (end > start) {
                    withStyle(
                        SpanStyle(
                            color = palette.accentBright,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    ) {
                        append(text.substring(start, end))
                    }
                }
                cursor = end
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.titleSmall,
        color = palette.textPrimary,
        fontWeight = FontWeight.SemiBold,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
internal fun InstantSuggestionRow(
    item: TmdbMediaDto,
    query: String,
    genreMap: Map<Int, String>,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val type = item.resolvedMediaType
    val badgeLabel = when (type) {
        "tv" -> "TV"
        "person" -> "PERSON"
        else -> "MOVIE"
    }
    val badgeColor = when (type) {
        "tv" -> palette.textSecondary
        "person" -> palette.emerald
        else -> palette.accentBright
    }
    val imageUrl = item.displayImageUrl
    val genreLabel = remember(item.genreIds, genreMap) {
        item.genreIds.mapNotNull { genreMap[it] }.take(2).joinToString(" • ")
    }
    val metaLine = remember(item, genreLabel) {
        buildList {
            if (item.displayYear.isNotBlank()) add(item.displayYear)
            if (type == "person") {
                item.knownForDepartment?.takeIf { it.isNotBlank() }?.let(::add)
                val topKnown = item.knownFor.firstOrNull()?.displayTitle
                if (!topKnown.isNullOrBlank()) add("Known for $topKnown")
            } else {
                item.originalLanguage?.takeIf { it.isNotBlank() }?.let { add(it.uppercase(Locale.US)) }
                if (genreLabel.isNotBlank()) add(genreLabel)
            }
        }.joinToString(" • ")
    }
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.glassSurface.copy(alpha = 0.72f))
            .border(1.dp, palette.glassBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics {
                contentDescription = "$badgeLabel: ${item.displayTitle}${if (metaLine.isNotBlank()) ", $metaLine" else ""}"
            }
            .testTag("search_suggestion_${type}_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(if (type == "person") 46.dp else 44.dp)
                .height(if (type == "person") 46.dp else 62.dp)
                .clip(if (type == "person") CircleShape else RoundedCornerShape(8.dp))
                .background(Color(0xFF141418))
                .border(1.dp, palette.glassBorder.copy(alpha = 0.5f), if (type == "person") CircleShape else RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (imageUrl.isNotBlank() && !imageFailed) {
                val context = LocalContext.current
                val request = remember(imageUrl, context) {
                    ImageRequest.Builder(context)
                        .data(imageUrl)
                        .placeholder(SharedR.drawable.ic_poster_placeholder)
                        .error(SharedR.drawable.ic_poster_placeholder)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = item.displayTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                )
            } else if (type == "person") {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                BrandedPosterPlaceholder(title = item.displayTitle, modifier = Modifier.fillMaxSize())
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(label = badgeLabel, color = badgeColor)
                if (item.voteAverage > 0.0 && type != "person") {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = palette.goldStar,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f", item.voteAverage),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                }
            }
            HighlightedQueryText(text = item.displayTitle, query = query, maxLines = 1)
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Icon(
            imageVector = when (type) {
                "tv" -> Icons.Default.Tv
                "person" -> Icons.Default.Person
                else -> Icons.Default.Movie
            },
            contentDescription = null,
            tint = palette.textSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SearchHistorySection(
    history: List<SearchHistoryItem>,
    onSelectQuery: (SearchHistoryItem) -> Unit,
    onDeleteOne: (SearchHistoryItem) -> Unit,
    onClearAll: () -> Unit,
) {
    if (history.isEmpty()) return
    val palette = CinetraTheme.palette
    var confirmClear by remember { mutableStateOf(false) }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Color(0xFF17171B),
            title = { Text("Clear search history?", color = palette.textPrimary) },
            text = {
                Text(
                    "All ${history.size} recent searches stored on this device will be removed. Search history is never uploaded.",
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearAll()
                    },
                    modifier = Modifier.testTag("search_history_confirm_clear_btn"),
                ) {
                    Text("Clear All", color = palette.accentBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = palette.accentBright,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Recent Searches",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            }
            TextButton(
                onClick = { confirmClear = true },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("search_history_clear_all_btn"),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = null,
                    tint = palette.accentBright,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear All", color = palette.accentBright, style = MaterialTheme.typography.labelLarge)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            history.take(8).forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.glassSurface.copy(alpha = 0.65f))
                        .border(1.dp, palette.glassBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = { onSelectQuery(entry) },
                            onLongClick = { onDeleteOne(entry) },
                        )
                        .padding(start = 12.dp, end = 4.dp)
                        .semantics { contentDescription = "Recent search: ${entry.query}. Double tap to search, long press to remove." }
                        .testTag("search_history_item_${entry.query.hashCode()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(
                            text = entry.query,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            entry.resultType?.uppercase(Locale.US)?.takeIf { it != "DISCOVER" },
                            entry.resultTitle?.takeIf { !it.equals(entry.query, ignoreCase = true) },
                        ).joinToString(" • ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDeleteOne(entry) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("search_history_delete_${entry.query.hashCode()}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove ${entry.query} from history",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PopularGenreChipsRow(
    activeChip: PopularSearchChip?,
    onChipClick: (PopularSearchChip) -> Unit,
) {
    val palette = CinetraTheme.palette
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = palette.accentBright,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Explore Genres",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PopularSearchChip.DEFAULT_CHIPS, key = { it.id }) { chip ->
                GlassChip(
                    selected = activeChip?.id == chip.id,
                    onClick = { onChipClick(chip) },
                    label = chip.label,
                    testTag = "search_quick_chip_${chip.label.lowercase(Locale.US)}",
                )
            }
        }
    }
}

@Composable
internal fun TrendingQueryPillsRow(
    trendingTitles: List<String>,
    onSelectTitle: (String) -> Unit,
) {
    if (trendingTitles.isEmpty()) return
    val palette = CinetraTheme.palette
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.TrendingUp,
                contentDescription = null,
                tint = palette.accentBright,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Trending Searches Today",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(trendingTitles.take(10), key = { "trend_$it" }) { title ->
                GlassChip(
                    selected = false,
                    onClick = { onSelectTitle(title) },
                    label = title,
                    testTag = "search_trending_pill_${title.hashCode()}",
                )
            }
        }
    }
}

@Composable
internal fun SearchFilterSortBar(
    mediaFilter: SearchMediaFilter,
    onMediaFilterChange: (SearchMediaFilter) -> Unit,
    sortOption: SearchSortOption,
    onSortOptionChange: (SearchSortOption) -> Unit,
    yearFilter: Int?,
    availableYears: List<Int>,
    onYearFilterChange: (Int?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchMediaFilter.entries) { filter ->
                GlassChip(
                    selected = mediaFilter == filter,
                    onClick = { onMediaFilterChange(filter) },
                    label = filter.label,
                    testTag = "search_filter_${filter.name.lowercase(Locale.US)}",
                )
            }
            items(SearchSortOption.entries) { sort ->
                GlassChip(
                    selected = sortOption == sort,
                    onClick = { onSortOptionChange(sort) },
                    label = "Sort: ${sort.label}",
                    testTag = "search_sort_${sort.name.lowercase(Locale.US)}",
                )
            }
        }
        if (availableYears.isNotEmpty() || yearFilter != null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (yearFilter != null) {
                    item(key = "year_all") {
                        GlassChip(
                            selected = false,
                            onClick = { onYearFilterChange(null) },
                            label = "Any Year",
                            testTag = "search_year_clear",
                        )
                    }
                }
                items(availableYears.take(8), key = { "yr_$it" }) { year ->
                    GlassChip(
                        selected = yearFilter == year,
                        onClick = { onYearFilterChange(year) },
                        label = year.toString(),
                        testTag = "search_year_$year",
                    )
                }
            }
        }
    }
}

@Composable
internal fun SearchShimmerSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "search_shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "search_shimmer_shift",
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF18181D),
            Color(0xFF282830),
            Color(0xFF18181D),
        ),
        start = Offset(shift - 300f, 0f),
        end = Offset(shift + 300f, 300f),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("search_loading_shimmer"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(brush)
                    .height(74.dp)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 42.dp, height = 54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.10f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.07f)),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(brush),
                )
            }
        }
    }
}

@Composable
internal fun SearchOfflineBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("search_offline_banner"),
        accentBorder = true,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = "Offline",
                tint = palette.accentBright,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun SearchNoResultsCard(
    query: String,
    spellingSuggestion: String?,
    onApplySuggestion: (String) -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("search_no_results_card"),
        accentBorder = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = palette.accentBright,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = "No results for \"$query\"",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Text(
                text = "Try a shorter title, check spelling, or clear active filters.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
            if (!spellingSuggestion.isNullOrBlank()) {
                GlassChip(
                    selected = true,
                    onClick = { onApplySuggestion(spellingSuggestion) },
                    label = "Did you mean \"$spellingSuggestion\"?",
                    testTag = "search_did_you_mean_chip",
                )
            }
            GlassButton(
                onClick = onClearSearch,
                accentGlow = false,
                modifier = Modifier.testTag("search_clear_filters_button"),
            ) {
                Text("Clear Search", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
