package com.example.data

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.util.ReleaseEligibilityGate
import java.time.LocalDate

sealed interface New24HourEntry {
    val uniqueKey: String
    val addedOrReleasedMs: Long
    val title: String
    val isAdult: Boolean

    data class MovieItem(
        val movie: Movie,
        override val addedOrReleasedMs: Long,
    ) : New24HourEntry {
        override val uniqueKey: String
            get() = movie.tmdbId?.takeIf { it > 0L }?.let { "movie_$it" } ?: "movie_${movie.id}"
        override val title: String get() = movie.title
        override val isAdult: Boolean get() = movie.adult
    }

    data class TvItem(
        val series: TvSeries,
        override val addedOrReleasedMs: Long,
    ) : New24HourEntry {
        override val uniqueKey: String
            get() = series.tmdbId?.takeIf { it > 0L }?.let { "tv_$it" } ?: "tv_${series.id}"
        override val title: String get() = series.title
        override val isAdult: Boolean get() = series.adult
    }
}

/**
 * Combines Firestore catalog entries created in the last 24 hours with TMDB releases dated today.
 */
object Last24HoursPolicy {
    const val WINDOW_MS: Long = 24L * 60L * 60L * 1000L

    fun collectRecentEntries(
        firestoreMovies: List<Movie>,
        firestoreTv: List<TvSeries>,
        tmdbTodayMovies: List<Movie>,
        tmdbTodayTv: List<TvSeries>,
        nowMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): List<New24HourEntry> {
        val cutoffMs = nowMs - WINDOW_MS
        val todayIso = today.toString()

        val collected = mutableListOf<New24HourEntry>()

        firestoreMovies.forEach { m ->
            val createdMs = m.createdAt?.toDate()?.time ?: 0L
            val isTodayRelease = m.releaseDate.trim().take(10) == todayIso
            if ((createdMs in cutoffMs..nowMs || isTodayRelease) &&
                ReleaseEligibilityGate.isReleased(m.releaseDate, today)
            ) {
                collected.add(New24HourEntry.MovieItem(m, if (createdMs > 0L) createdMs else nowMs))
            }
        }

        firestoreTv.forEach { tv ->
            val createdMs = tv.createdAt?.toDate()?.time ?: 0L
            val isTodayRelease = tv.firstAirDate.trim().take(10) == todayIso
            if ((createdMs in cutoffMs..nowMs || isTodayRelease) &&
                ReleaseEligibilityGate.isReleased(tv.firstAirDate, today)
            ) {
                collected.add(New24HourEntry.TvItem(tv, if (createdMs > 0L) createdMs else nowMs))
            }
        }

        tmdbTodayMovies.forEach { m ->
            if (m.releaseDate.trim().take(10) == todayIso && ReleaseEligibilityGate.isReleased(m.releaseDate, today)) {
                collected.add(New24HourEntry.MovieItem(m, nowMs - 1_000L))
            }
        }

        tmdbTodayTv.forEach { tv ->
            if (tv.firstAirDate.trim().take(10) == todayIso && ReleaseEligibilityGate.isReleased(tv.firstAirDate, today)) {
                collected.add(New24HourEntry.TvItem(tv, nowMs - 1_000L))
            }
        }

        return collected
            .distinctBy { it.uniqueKey }
            .sortedByDescending { it.addedOrReleasedMs }
    }
}

/**
 * Single unified entry rendered by the "Cinetra Updates" sheet and counted by badges/chips.
 */
data class UnifiedUpdateItem(
    val uniqueKey: String,
    val title: String,
    val subtitle: String,
    val posterUrl: String,
    val mediaType: String, // "movie", "tv", or "announcement"
    val badgeLabel: String,
    val addedAtMs: Long,
    val movie: Movie? = null,
    val series: TvSeries? = null,
    val notification: com.cinetra.shared.model.AppNotification? = null,
)

object UpdatesFeedUnifier {
    fun buildUnifiedUpdates(
        recentEntries: List<New24HourEntry>,
        announcements: List<com.cinetra.shared.model.AppNotification>,
    ): List<UnifiedUpdateItem> {
        val items = mutableListOf<UnifiedUpdateItem>()

        announcements.forEach { n ->
            val ts = n.createdAt?.toDate()?.time ?: n.updatedAt?.toDate()?.time ?: 0L
            items.add(
                UnifiedUpdateItem(
                    uniqueKey = "notif_${n.id.ifBlank { n.title }}",
                    title = n.title,
                    subtitle = n.message,
                    posterUrl = "",
                    mediaType = when (n.targetType) {
                        "movie" -> "movie"
                        "tv" -> "tv"
                        else -> "announcement"
                    },
                    badgeLabel = n.category.replace("_", " ").uppercase(),
                    addedAtMs = ts,
                    notification = n,
                )
            )
        }

        recentEntries.forEach { entry ->
            when (entry) {
                is New24HourEntry.MovieItem -> items.add(
                    UnifiedUpdateItem(
                        uniqueKey = entry.uniqueKey,
                        title = entry.movie.title,
                        subtitle = entry.movie.releaseDate.take(10).ifBlank { "Recently added" },
                        posterUrl = entry.movie.posterUrl,
                        mediaType = "movie",
                        badgeLabel = "MOVIE",
                        addedAtMs = entry.addedOrReleasedMs,
                        movie = entry.movie,
                    )
                )
                is New24HourEntry.TvItem -> items.add(
                    UnifiedUpdateItem(
                        uniqueKey = entry.uniqueKey,
                        title = entry.series.title,
                        subtitle = entry.series.firstAirDate.take(10).ifBlank { "Recently added" },
                        posterUrl = entry.series.posterUrl,
                        mediaType = "tv",
                        badgeLabel = "SERIES",
                        addedAtMs = entry.addedOrReleasedMs,
                        series = entry.series,
                    )
                )
            }
        }

        return items
            .distinctBy { it.uniqueKey }
            .sortedByDescending { it.addedAtMs }
    }

    fun computeUnseenCount(
        items: List<UnifiedUpdateItem>,
        seenKeys: Set<String>,
    ): Int = items.count { it.uniqueKey !in seenKeys }

    fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L) return "Today"
        val deltaMs = (nowMs - timestampMs).coerceAtLeast(0L)
        val minutes = deltaMs / 60_000L
        val hours = deltaMs / 3_600_000L
        return when {
            minutes < 1L -> "Just now"
            minutes < 60L -> "${minutes}m ago"
            hours < 24L -> "${hours}h ago"
            else -> "Today"
        }
    }
}

