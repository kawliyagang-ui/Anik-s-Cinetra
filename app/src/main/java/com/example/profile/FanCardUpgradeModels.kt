package com.example.profile

import androidx.compose.ui.graphics.Color
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.model.TvSeries
import com.example.data.downloads.SeriesWatchHistoryEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Member tier progression calculated deterministically from unique watched titles in History.
 * Thresholds:
 * - Silver: 0..24 unique watched titles
 * - Gold: 25..99 unique watched titles
 * - Platinum: 100..299 unique watched titles
 * - Black: 300+ unique watched titles
 */
enum class FanCardTier(
    val label: String,
    val minWatched: Int,
    val nextThreshold: Int?,
    val badgeColor: Color,
    val badgeTextColor: Color,
) {
    SILVER(
        label = "Silver",
        minWatched = 0,
        nextThreshold = 25,
        badgeColor = Color(0xFFD0D7E2),
        badgeTextColor = Color(0xFF14171C),
    ),
    GOLD(
        label = "Gold",
        minWatched = 25,
        nextThreshold = 100,
        badgeColor = Color(0xFFFFC107),
        badgeTextColor = Color(0xFF1A1200),
    ),
    PLATINUM(
        label = "Platinum",
        minWatched = 100,
        nextThreshold = 300,
        badgeColor = Color(0xFFE8F1FA),
        badgeTextColor = Color(0xFF0E1824),
    ),
    BLACK(
        label = "Black",
        minWatched = 300,
        nextThreshold = null,
        badgeColor = Color(0xFF15161D),
        badgeTextColor = Color(0xFFFFD54F),
    );

    companion object {
        fun fromWatchedCount(watchedCount: Int): FanCardTier {
            val safe = watchedCount.coerceAtLeast(0)
            return when {
                safe >= BLACK.minWatched -> BLACK
                safe >= PLATINUM.minWatched -> PLATINUM
                safe >= GOLD.minWatched -> GOLD
                else -> SILVER
            }
        }
    }
}

data class FanCardTierProgress(
    val currentTier: FanCardTier,
    val nextTier: FanCardTier?,
    val watchedCount: Int,
    val remainingToNext: Int,
    val progressFraction: Float,
) {
    fun statusText(): String =
        nextTier?.let { "$remainingToNext more to ${it.label}" }
            ?: "Max tier unlocked ($watchedCount watched)"
}

object FanCardTierCalculator {
    fun evaluate(watchedCount: Int): FanCardTierProgress {
        val count = watchedCount.coerceAtLeast(0)
        val current = FanCardTier.fromWatchedCount(count)
        val entries = FanCardTier.entries
        val idx = entries.indexOf(current)
        val next = entries.getOrNull(idx + 1)
        return if (next == null) {
            FanCardTierProgress(
                currentTier = current,
                nextTier = null,
                watchedCount = count,
                remainingToNext = 0,
                progressFraction = 1f,
            )
        } else {
            val span = (next.minWatched - current.minWatched).coerceAtLeast(1)
            val into = (count - current.minWatched).coerceIn(0, span)
            FanCardTierProgress(
                currentTier = current,
                nextTier = next,
                watchedCount = count,
                remainingToNext = (next.minWatched - count).coerceAtLeast(0),
                progressFraction = (into.toFloat() / span.toFloat()).coerceIn(0f, 1f),
            )
        }
    }
}

data class WatchedCategoryBreakdown(
    val movies: Int = 0,
    val series: Int = 0,
    val drama: Int = 0,
    val anime: Int = 0,
) {
    val totalWatched: Int get() = (movies + series).coerceAtLeast(0)

    companion object {
        fun compute(
            recentlyViewed: List<RecentlyViewedEntry>,
            seriesHistory: List<SeriesWatchHistoryEntity>,
            knownMovies: Map<String, Movie> = emptyMap(),
            knownTv: Map<String, TvSeries> = emptyMap(),
        ): WatchedCategoryBreakdown {
            val seenMovieIds = linkedSetOf<String>()
            val seenTvIds = linkedSetOf<String>()
            var drama = 0
            var anime = 0

            recentlyViewed.forEach { entry ->
                val uniqueId = entry.targetId.ifBlank { entry.id }.trim()
                if (uniqueId.isNotEmpty()) {
                    if (entry.mediaType == "tv") {
                        if (seenTvIds.add(uniqueId)) {
                            val tv = knownTv[uniqueId]
                            val genres = tv?.genres.orEmpty().map { it.lowercase(Locale.US) }
                            if (tv?.anilistId != null || genres.any { it.contains("animation") || it.contains("anime") }) {
                                anime++
                            }
                            if (genres.any { it.contains("drama") }) {
                                drama++
                            }
                        }
                    } else if (seenMovieIds.add(uniqueId)) {
                        val movie = knownMovies[uniqueId]
                        val genres = movie?.genres.orEmpty().map { it.lowercase(Locale.US) }
                        if (movie?.anilistId != null || genres.any { it.contains("animation") || it.contains("anime") }) {
                            anime++
                        }
                        if (genres.any { it.contains("drama") }) {
                            drama++
                        }
                    }
                }
            }

            seriesHistory.forEach { hist ->
                val uniqueId = hist.seriesId.ifBlank { hist.lastEpisodeId }.trim()
                if (uniqueId.isNotEmpty() && seenTvIds.add(uniqueId)) {
                    val tv = knownTv[uniqueId]
                    val genres = tv?.genres.orEmpty().map { it.lowercase(Locale.US) }
                    if (tv?.anilistId != null || genres.any { it.contains("animation") || it.contains("anime") }) {
                        anime++
                    }
                    if (genres.any { it.contains("drama") }) {
                        drama++
                    }
                }
            }

            return WatchedCategoryBreakdown(
                movies = seenMovieIds.size,
                series = seenTvIds.size,
                drama = drama,
                anime = anime,
            )
        }
    }
}

enum class FanCardColorTheme(
    val key: String,
    val label: String,
    val gradientStart: Color,
    val gradientMid: Color,
    val gradientEnd: Color,
    val swatchColor: Color,
    val borderAccent: Color,
) {
    DEEP_RED(
        key = "deep_red",
        label = "Deep Red",
        gradientStart = Color(0xFF4F0E19),
        gradientMid = Color(0xFF28080F),
        gradientEnd = Color(0xFF130509),
        swatchColor = Color(0xFF9E1B32),
        borderAccent = Color(0xFFFFC107),
    ),
    ROYAL_BLUE(
        key = "royal_blue",
        label = "Royal Blue",
        gradientStart = Color(0xFF102A5C),
        gradientMid = Color(0xFF0A1838),
        gradientEnd = Color(0xFF060C1C),
        swatchColor = Color(0xFF1E4FA8),
        borderAccent = Color(0xFFFFC107),
    ),
    EMERALD(
        key = "emerald",
        label = "Emerald",
        gradientStart = Color(0xFF0D4433),
        gradientMid = Color(0xFF07261D),
        gradientEnd = Color(0xFF04130F),
        swatchColor = Color(0xFF168262),
        borderAccent = Color(0xFFFFC107),
    ),
    GRAPHITE(
        key = "graphite",
        label = "Graphite",
        gradientStart = Color(0xFF2A2D36),
        gradientMid = Color(0xFF171920),
        gradientEnd = Color(0xFF0C0D12),
        swatchColor = Color(0xFF464B59),
        borderAccent = Color(0xFFFFC107),
    );

    companion object {
        fun fromKey(key: String?): FanCardColorTheme =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: DEEP_RED
    }
}

enum class AvatarCategory(val label: String) {
    CINEMA("Cinema"),
    ACTION_SCIFI("Sci-Fi & Action"),
    CLASSIC("Classic"),
    MINIMAL("Minimal"),
}

enum class AvatarEmblemKind {
    FILM_REEL,
    DIRECTOR_CAM,
    CLAPPER,
    POPCORN_STAR,
    CYBER_VISOR,
    GALAXY_ORBIT,
    BOLT_HERO,
    MECHA_SHIELD,
    NOIR_HAT,
    CROWN_VIP,
    VINYL_WAVE,
    LANTERN_MYSTERY,
    MONOGRAM_C,
    GOLD_DIAMOND,
    PRISM_WAVE,
    AURORA_RING,
}

data class BuiltInAvatar(
    val id: String,
    val label: String,
    val category: AvatarCategory,
    val backgroundColor: Color,
    val secondaryColor: Color,
    val glyphColor: Color,
    val emblem: AvatarEmblemKind,
)

object FanCardAvatarCatalog {
    val ALL: List<BuiltInAvatar> = listOf(
        // Cinema
        BuiltInAvatar("cinema_reel", "Film Reel", AvatarCategory.CINEMA, Color(0xFF3E1019), Color(0xFF7B1B2E), Color(0xFFFFC107), AvatarEmblemKind.FILM_REEL),
        BuiltInAvatar("cinema_cam", "Director", AvatarCategory.CINEMA, Color(0xFF251A36), Color(0xFF53337D), Color(0xFFFFD54F), AvatarEmblemKind.DIRECTOR_CAM),
        BuiltInAvatar("cinema_slate", "Clapper", AvatarCategory.CINEMA, Color(0xFF1F2733), Color(0xFF3C4D63), Color(0xFFFFC107), AvatarEmblemKind.CLAPPER),
        BuiltInAvatar("cinema_star", "Premiere", AvatarCategory.CINEMA, Color(0xFF42270A), Color(0xFF7E4912), Color(0xFFFFE082), AvatarEmblemKind.POPCORN_STAR),
        // Sci-Fi & Action
        BuiltInAvatar("scifi_visor", "Cyber", AvatarCategory.ACTION_SCIFI, Color(0xFF0B2C3D), Color(0xFF176085), Color(0xFF76E7FF), AvatarEmblemKind.CYBER_VISOR),
        BuiltInAvatar("scifi_orbit", "Cosmos", AvatarCategory.ACTION_SCIFI, Color(0xFF16133B), Color(0xFF392B87), Color(0xFFFFC107), AvatarEmblemKind.GALAXY_ORBIT),
        BuiltInAvatar("action_bolt", "Strike", AvatarCategory.ACTION_SCIFI, Color(0xFF3A1A0B), Color(0xFF8C3914), Color(0xFFFFD54F), AvatarEmblemKind.BOLT_HERO),
        BuiltInAvatar("action_shield", "Vanguard", AvatarCategory.ACTION_SCIFI, Color(0xFF0E3429), Color(0xFF1C6E56), Color(0xFFFFC107), AvatarEmblemKind.MECHA_SHIELD),
        // Classic
        BuiltInAvatar("classic_noir", "Noir", AvatarCategory.CLASSIC, Color(0xFF1A1A20), Color(0xFF3B3C47), Color(0xFFEAECEF), AvatarEmblemKind.NOIR_HAT),
        BuiltInAvatar("classic_crown", "Royalty", AvatarCategory.CLASSIC, Color(0xFF332207), Color(0xFF6B480C), Color(0xFFFFCA28), AvatarEmblemKind.CROWN_VIP),
        BuiltInAvatar("classic_score", "Score", AvatarCategory.CLASSIC, Color(0xFF2E122B), Color(0xFF682661), Color(0xFFFFC107), AvatarEmblemKind.VINYL_WAVE),
        BuiltInAvatar("classic_lantern", "Mystery", AvatarCategory.CLASSIC, Color(0xFF102A2E), Color(0xFF205A63), Color(0xFFFFD54F), AvatarEmblemKind.LANTERN_MYSTERY),
        // Minimal
        BuiltInAvatar("minimal_c", "Cinetra C", AvatarCategory.MINIMAL, Color(0xFF1F160A), Color(0xFF47310D), Color(0xFFFFC107), AvatarEmblemKind.MONOGRAM_C),
        BuiltInAvatar("minimal_diamond", "Facet", AvatarCategory.MINIMAL, Color(0xFF1B2330), Color(0xFF37475E), Color(0xFFFFD54F), AvatarEmblemKind.GOLD_DIAMOND),
        BuiltInAvatar("minimal_prism", "Prism", AvatarCategory.MINIMAL, Color(0xFF2A1424), Color(0xFF612852), Color(0xFFFFE082), AvatarEmblemKind.PRISM_WAVE),
        BuiltInAvatar("minimal_aurora", "Halo", AvatarCategory.MINIMAL, Color(0xFF122624), Color(0xFF22524D), Color(0xFFFFC107), AvatarEmblemKind.AURORA_RING),
    )

    val QUICK_ROW: List<BuiltInAvatar> = listOf(
        ALL[0], ALL[4], ALL[9], ALL[12], ALL[5], ALL[1], ALL[7], ALL[13],
    )

    fun findById(id: String?): BuiltInAvatar? =
        id?.takeIf { it.isNotBlank() }?.let { target -> ALL.firstOrNull { it.id == target } }
}

object FanCardIdFormatter {
    /**
     * Formats CT-AB12CD into grouped presentation: "CT • AB1 • 2CD".
     */
    fun formatGrouped(profileId: String): String {
        val cleaned = profileId.trim().uppercase(Locale.US)
        if (cleaned.isBlank()) return "CT • --- • ---"
        val body = cleaned.removePrefix("CT-").filter { it.isLetterOrDigit() }
        if (body.length < 4) return cleaned
        val first = body.take(3)
        val rest = body.drop(3)
        return "CT • $first • $rest"
    }

    fun formatMemberSince(createdAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val ts = if (createdAtMs > 0L) createdAtMs else nowMs
        return SimpleDateFormat("MM/yy", Locale.US).format(Date(ts))
    }
}
