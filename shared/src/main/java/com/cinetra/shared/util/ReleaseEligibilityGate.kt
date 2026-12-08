package com.cinetra.shared.util

import com.cinetra.shared.model.Movie
import java.time.LocalDate

/**
 * Shared strict release-eligibility gate used across Hero Banner, Home sections,
 * Movies tab, and TV Shows tab so unreleased or TBA titles never leak out of Upcoming.
 */
object ReleaseEligibilityGate {

    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun parseDate(dateStr: String?): LocalDate? {
        val raw = dateStr?.trim().orEmpty()
        if (raw.length < 10) return null
        val prefix = raw.take(10)
        if (!ISO_DATE_REGEX.matches(prefix)) return null
        return runCatching { LocalDate.parse(prefix) }.getOrNull()
    }

    fun isReleased(dateStr: String?, today: LocalDate = LocalDate.now()): Boolean {
        val parsed = parseDate(dateStr) ?: return false
        return !parsed.isAfter(today)
    }

    fun isUpcoming(dateStr: String?, today: LocalDate = LocalDate.now()): Boolean {
        val parsed = parseDate(dateStr) ?: return true
        return parsed.isAfter(today)
    }

    fun isHeroEligible(
        movie: Movie,
        unreleasedUpcomingTmdbIds: Set<Long> = emptySet(),
        today: LocalDate = LocalDate.now(),
    ): Boolean {
        if (!isReleased(movie.releaseDate, today)) return false
        val tmdbId = movie.tmdbId
        if (tmdbId != null && tmdbId > 0L && tmdbId in unreleasedUpcomingTmdbIds) return false
        return true
    }
}
