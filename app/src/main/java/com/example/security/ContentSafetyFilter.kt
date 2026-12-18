package com.example.security

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.tmdb.TmdbMediaDto
import java.util.Locale

/**
 * Pure filtering & badge evaluation for Kids Profile and 18+ Restriction Mode across all surfaces.
 */
object ContentSafetyFilter {
    // TMDB family/kids-friendly genre IDs: Animation (16), Family (10751), Kids (10762)
    val KIDS_ALLOWED_GENRE_IDS: Set<Int> = setOf(16, 10751, 10762)
    val KIDS_ALLOWED_GENRE_NAMES: Set<String> = setOf("animation", "family", "kids", "children")

    // Mature genres excluded when Kids Profile is active even if co-tagged with Animation (e.g., adult horror anime)
    private val KIDS_DISALLOWED_GENRE_IDS: Set<Int> = setOf(27, 80, 53, 10752)
    private val KIDS_DISALLOWED_GENRE_NAMES: Set<String> = setOf("horror", "crime", "thriller", "war")

    private val ADULT_KEYWORDS: Set<String> = setOf(
        "nc-17", "18+", "adult film", "adult video", "adults only", "erotica", "porn", "xxx", "hentai", "softcore",
    )

    fun isExplicitlyAdult(
        adultFlag: Boolean,
        title: String = "",
        overview: String = "",
        genres: List<String> = emptyList(),
    ): Boolean {
        if (adultFlag) return true
        val normGenres = genres.map { it.trim().lowercase(Locale.US) }
        if (normGenres.any { it in setOf("adult", "erotica", "nc-17", "18+") }) return true
        val haystack = "${title.lowercase(Locale.US)} ${overview.lowercase(Locale.US)}"
        return ADULT_KEYWORDS.any { token ->
            Regex("\\b${Regex.escape(token)}\\b").containsMatchIn(haystack)
        }
    }

    fun isMovieAdult(movie: Movie): Boolean =
        isExplicitlyAdult(movie.adult, movie.title, movie.overview, movie.genres)

    fun isTvAdult(series: TvSeries): Boolean =
        isExplicitlyAdult(series.adult, series.title, series.overview, series.genres)

    fun isDtoAdult(dto: TmdbMediaDto): Boolean =
        isExplicitlyAdult(dto.adult, dto.displayTitle, dto.overview.orEmpty(), emptyList())

    fun isKidFriendly(
        adultFlag: Boolean,
        genreIds: List<Int> = emptyList(),
        genreNames: List<String> = emptyList(),
        title: String = "",
        overview: String = "",
    ): Boolean {
        if (isExplicitlyAdult(adultFlag, title, overview, genreNames)) return false
        val normNames = genreNames.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
        if (genreIds.any { it in KIDS_DISALLOWED_GENRE_IDS } || normNames.any { it in KIDS_DISALLOWED_GENRE_NAMES }) {
            return false
        }
        return genreIds.any { it in KIDS_ALLOWED_GENRE_IDS } || normNames.any { it in KIDS_ALLOWED_GENRE_NAMES }
    }

    fun shouldShowMovie(
        movie: Movie,
        kidsProfileEnabled: Boolean,
        restrictAdultEnabled: Boolean,
    ): Boolean {
        val isAdult = isMovieAdult(movie)
        if (kidsProfileEnabled) {
            return !isAdult && isKidFriendly(
                adultFlag = movie.adult,
                genreNames = movie.genres,
                title = movie.title,
                overview = movie.overview,
            )
        }
        if (restrictAdultEnabled && isAdult) return false
        return true
    }

    fun shouldShowTv(
        series: TvSeries,
        kidsProfileEnabled: Boolean,
        restrictAdultEnabled: Boolean,
    ): Boolean {
        val isAdult = isTvAdult(series)
        if (kidsProfileEnabled) {
            return !isAdult && isKidFriendly(
                adultFlag = series.adult,
                genreNames = series.genres,
                title = series.title,
                overview = series.overview,
            )
        }
        if (restrictAdultEnabled && isAdult) return false
        return true
    }

    fun shouldShowDto(
        dto: TmdbMediaDto,
        kidsProfileEnabled: Boolean,
        restrictAdultEnabled: Boolean,
    ): Boolean {
        val isAdult = isDtoAdult(dto)
        if (kidsProfileEnabled) {
            return !isAdult && isKidFriendly(
                adultFlag = dto.adult,
                genreIds = dto.genreIds,
                title = dto.displayTitle,
                overview = dto.overview.orEmpty(),
            )
        }
        if (restrictAdultEnabled && isAdult) return false
        return true
    }

    fun shouldShowAdultBadge(
        isAdultTitle: Boolean,
        kidsProfileEnabled: Boolean,
        restrictAdultEnabled: Boolean,
    ): Boolean = isAdultTitle && !kidsProfileEnabled && !restrictAdultEnabled

    fun isPrivateZoneAvailable(
        showPrivateZone: Boolean,
        kidsProfileEnabled: Boolean,
    ): Boolean = showPrivateZone && !kidsProfileEnabled

    fun shouldShowInPrivateZoneMovie(
        movie: Movie,
        showPrivateZone: Boolean,
        kidsProfileEnabled: Boolean,
    ): Boolean = isPrivateZoneAvailable(showPrivateZone, kidsProfileEnabled) && isMovieAdult(movie)

    fun shouldShowInPrivateZoneTv(
        series: TvSeries,
        showPrivateZone: Boolean,
        kidsProfileEnabled: Boolean,
    ): Boolean = isPrivateZoneAvailable(showPrivateZone, kidsProfileEnabled) && isTvAdult(series)

    fun shouldShowInPrivateZoneDto(
        dto: TmdbMediaDto,
        showPrivateZone: Boolean,
        kidsProfileEnabled: Boolean,
    ): Boolean = isPrivateZoneAvailable(showPrivateZone, kidsProfileEnabled) && isDtoAdult(dto)
}
