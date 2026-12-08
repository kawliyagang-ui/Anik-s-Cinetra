package com.cinetra.shared.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val status: String = "active",
    val notifyMovies: Boolean = true,
    val notifySeries: Boolean = true,
    val notifyEpisodes: Boolean = true,
    val notifyAnnouncements: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "super_admin",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Movie(
    @DocumentId val id: String = "",
    val tmdbId: Long? = null,
    val anilistId: Long? = null,
    val title: String = "",
    val overview: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val rating: Double = 0.0,
    val releaseDate: String = "",
    val runtimeMinutes: Int = 0,
    val genres: List<String> = emptyList(),
    val featured: Boolean = false,
    val trending: Boolean = false,
    val latest: Boolean = false,
    val published: Boolean = false,
    val streamEnabled: Boolean = true,
    val downloadEnabled: Boolean = true,
    val ottPlatform: String = "",
    val top10Rank: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TvSeries(
    @DocumentId val id: String = "",
    val tmdbId: Long? = null,
    val anilistId: Long? = null,
    val title: String = "",
    val overview: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val rating: Double = 0.0,
    val firstAirDate: String = "",
    val genres: List<String> = emptyList(),
    val featured: Boolean = false,
    val popular: Boolean = false,
    val published: Boolean = false,
    val seasonCount: Int = 0,
    val streamEnabled: Boolean = true,
    val downloadEnabled: Boolean = true,
    val ottPlatform: String = "",
    val top10Rank: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Season(
    @DocumentId val id: String = "",
    val seriesId: String = "",
    val seasonNumber: Int = 1,
    val title: String = "",
    val overview: String = "",
    val posterUrl: String = "",
    val episodeCount: Int = 0,
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Episode(
    @DocumentId val id: String = "",
    val seriesId: String = "",
    val seasonId: String = "",
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1,
    val anilistId: Long? = null,
    val title: String = "",
    val overview: String = "",
    val thumbnailUrl: String = "",
    val runtimeMinutes: Int = 0,
    val airDate: String = "",
    val published: Boolean = true,
    val streamEnabled: Boolean = true,
    val downloadEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val name: String = "",
    val slug: String = "",
    val sortOrder: Int = 0,
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Genre(
    @DocumentId val id: String = "",
    val tmdbGenreId: Int = 0,
    val name: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Banner(
    @DocumentId val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val imageUrl: String = "",
    val mediaType: String = "movie",
    val targetId: String = "",
    val sortOrder: Int = 0,
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WatchLink(
    @DocumentId val id: String = "",
    val mediaType: String = "movie",
    val targetId: String = "",
    val provider: String = "Streamrip",
    val label: String = "",
    val url: String = "",
    val embedMode: Boolean = true,
    val quality: String = "1080p",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DownloadLink(
    @DocumentId val id: String = "",
    val mediaType: String = "movie",
    val targetId: String = "",
    val provider: String = "Direct CDN",
    val quality: String = "1080p",
    val fileSizeLabel: String = "",
    val url: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppSettings(
    @DocumentId val id: String = "",
    val appName: String = "Cinetra",
    val logoUrl: String = "",
    val accentColorHex: String = "#E50914",
    val heroEnabled: Boolean = true,
    val trendingEnabled: Boolean = true,
    val latestEnabled: Boolean = true,
    val popularTvEnabled: Boolean = true,
    val topRatedEnabled: Boolean = true,
    val recommendedEnabled: Boolean = true,
    val ottTrendingEnabled: Boolean = true,
    val top10MoviesEnabled: Boolean = true,
    val top10TvEnabled: Boolean = true,
    val languageBrowseEnabled: Boolean = true,
    val upcomingEnabled: Boolean = true,
    val sectionOrder: List<String> = listOf(
        "hero",
        "categories",
        "latest",
        "popular_movies_series",
        "ott_trending",
        "top_10_movies",
        "top_10_series",
        "browse_language",
        "upcoming"
    ),
    val streamripEnabled: Boolean = true,
    val vidriftEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val catalogPublic: Boolean = true,
    val facebookPageUrl: String = "",
    val facebookGroupUrl: String = "",
    val telegramUrl: String = "https://t.me/cinetraup",
    val adSmartLink: String = "",
    val adGateEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        val CANONICAL_SECTION_ORDER: List<String> = listOf(
            "hero",
            "categories",
            "latest",
            "popular_movies_series",
            "ott_trending",
            "top_10_movies",
            "top_10_series",
            "browse_language",
            "upcoming"
        )
    }

    fun normalized(): AppSettings {
        val hasCompleteOrder = sectionOrder.isNotEmpty() &&
            sectionOrder.contains("hero") &&
            sectionOrder.contains("categories") &&
            sectionOrder.contains("ott_trending")

        val effectiveOrder = if (hasCompleteOrder) {
            val ordered = sectionOrder.filter { it in CANONICAL_SECTION_ORDER }.toMutableList()
            CANONICAL_SECTION_ORDER.forEach { sec ->
                if (!ordered.contains(sec)) ordered.add(sec)
            }
            ordered
        } else {
            CANONICAL_SECTION_ORDER
        }

        return if (!hasCompleteOrder) {
            copy(
                heroEnabled = true,
                trendingEnabled = true,
                latestEnabled = true,
                popularTvEnabled = true,
                topRatedEnabled = true,
                recommendedEnabled = true,
                ottTrendingEnabled = true,
                top10MoviesEnabled = true,
                top10TvEnabled = true,
                languageBrowseEnabled = true,
                upcomingEnabled = true,
                sectionOrder = effectiveOrder,
            )
        } else {
            copy(sectionOrder = effectiveOrder)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ProviderSettings(
    @DocumentId val id: String = "providers",
    val streamrip_enabled: Boolean = true,
    val vidrift_enabled: Boolean = true,
    val watch_now_enabled: Boolean = true,
    val download_enabled: Boolean = true,
    val default_streaming_provider: String = "vidrift",
    val default_download_provider: String = "streamrip",
    val provider_priority: List<String> = listOf("vidrift", "streamrip", "custom"),
    val movies_enabled: Boolean = true,
    val tv_episodes_enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "announcement",
    val targetType: String = "none",
    val targetId: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserMediaEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mediaType: String = "movie",
    val targetId: String = "",
    val title: String = "",
    val posterUrl: String = "",
    val rating: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RecentlyViewedEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mediaType: String = "movie",
    val targetId: String = "",
    val title: String = "",
    val posterUrl: String = "",
    val rating: Double = 0.0,
    @ServerTimestamp val viewedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ContentStatusEntry(
    @DocumentId val id: String = "",
    val tmdbId: Long = 0L,
    val mediaType: String = "movie", // "movie" or "tv"
    val releaseDate: String = "",
    val releaseStatus: String = "unknown", // "released", "upcoming", "unknown"
    val originalLanguage: String = "en",
    val manualOverride: Boolean = false,
    @ServerTimestamp val lastCheckedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
