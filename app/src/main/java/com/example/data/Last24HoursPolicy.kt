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
