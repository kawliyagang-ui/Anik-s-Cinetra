package com.example.catalog

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.tmdb.TmdbMediaDto

/**
 * Pure Kotlin helpers for Anime browse using existing TMDB + Firestore catalog data only.
 * Targets TMDB Animation genre (16) and prioritizes Japanese ("ja") titles across movies & series.
 */
object AnimeCatalogPolicy {
    const val TMDB_ANIMATION_GENRE_ID = 16
    const val JAPANESE_LANGUAGE_CODE = "ja"
    const val MIN_PRIMARY_RESULTS_FOR_SKIP_FALLBACK = 6

    fun isJapaneseLanguage(languageCode: String?): Boolean =
        languageCode?.trim().equals(JAPANESE_LANGUAGE_CODE, ignoreCase = true)

    fun isAnimeCandidateDto(dto: TmdbMediaDto): Boolean =
        TMDB_ANIMATION_GENRE_ID in dto.genreIds || isJapaneseLanguage(dto.originalLanguage)

    fun isAnimeCandidateMovie(movie: Movie): Boolean =
        movie.anilistId != null || movie.genres.any { genre ->
            genre.equals("Animation", ignoreCase = true) || genre.equals("Anime", ignoreCase = true)
        }

    fun isAnimeCandidateTv(series: TvSeries): Boolean =
        series.anilistId != null || series.genres.any { genre ->
            genre.equals("Animation", ignoreCase = true) || genre.equals("Anime", ignoreCase = true)
        }

    /**
     * Merges Japanese animation results with broader Animation fallback results,
     * keeping unique TMDB IDs and prioritizing originalLanguage == "ja" titles first.
     */
    fun mergeAndPrioritizeDtos(
        japaneseItems: List<TmdbMediaDto>,
        fallbackAnimationItems: List<TmdbMediaDto>,
    ): List<TmdbMediaDto> {
        val seenIds = HashSet<Long>()
        val combined = ArrayList<TmdbMediaDto>(japaneseItems.size + fallbackAnimationItems.size)
        for (item in japaneseItems) {
            if (seenIds.add(item.id)) {
                combined += item
            }
        }
        for (item in fallbackAnimationItems) {
            if (seenIds.add(item.id)) {
                combined += item
            }
        }
        return combined.sortedWith(
            compareByDescending<TmdbMediaDto> { isJapaneseLanguage(it.originalLanguage) }
        )
    }

    fun shouldFetchFallbackPage(
        japaneseCount: Int,
        page: Int,
    ): Boolean = japaneseCount < if (page <= 1) MIN_PRIMARY_RESULTS_FOR_SKIP_FALLBACK else 1
}
