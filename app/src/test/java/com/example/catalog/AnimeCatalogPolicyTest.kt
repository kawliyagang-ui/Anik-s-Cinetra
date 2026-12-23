package com.example.catalog

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.tmdb.TmdbMediaDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeCatalogPolicyTest {

    @Test
    fun `mergeAndPrioritizeDtos deduplicates by id and places Japanese animation titles first`() {
        val jaPrimary = TmdbMediaDto(
            id = 1001L,
            title = "Spirited Away",
            genreIds = listOf(16, 14),
            originalLanguage = "ja",
        )
        val enFallback = TmdbMediaDto(
            id = 2001L,
            title = "Inside Out",
            genreIds = listOf(16, 10751),
            originalLanguage = "en",
        )
        val jaFromFallbackDuplicate = TmdbMediaDto(
            id = 1001L,
            title = "Spirited Away",
            genreIds = listOf(16, 14),
            originalLanguage = "ja",
        )
        val jaFromFallbackExtra = TmdbMediaDto(
            id = 1002L,
            title = "Your Name",
            genreIds = listOf(16, 18),
            originalLanguage = "ja",
        )

        val merged = AnimeCatalogPolicy.mergeAndPrioritizeDtos(
            japaneseItems = listOf(jaPrimary),
            fallbackAnimationItems = listOf(enFallback, jaFromFallbackDuplicate, jaFromFallbackExtra),
        )

        assertEquals(listOf(1001L, 1002L, 2001L), merged.map { it.id })
    }

    @Test
    fun `shouldFetchFallbackPage fetches broader animation only when japanese pool is small`() {
        assertTrue(AnimeCatalogPolicy.shouldFetchFallbackPage(japaneseCount = 0, page = 1))
        assertTrue(AnimeCatalogPolicy.shouldFetchFallbackPage(japaneseCount = 5, page = 1))
        assertFalse(AnimeCatalogPolicy.shouldFetchFallbackPage(japaneseCount = 6, page = 1))
        assertTrue(AnimeCatalogPolicy.shouldFetchFallbackPage(japaneseCount = 0, page = 2))
        assertFalse(AnimeCatalogPolicy.shouldFetchFallbackPage(japaneseCount = 1, page = 2))
    }

    @Test
    fun `isAnimeCandidate matches Animation genre, Anime genre, ja language, or anilist id`() {
        assertTrue(
            AnimeCatalogPolicy.isAnimeCandidateDto(
                TmdbMediaDto(id = 1L, genreIds = listOf(16), originalLanguage = "en")
            )
        )
        assertTrue(
            AnimeCatalogPolicy.isAnimeCandidateDto(
                TmdbMediaDto(id = 2L, genreIds = emptyList(), originalLanguage = "ja")
            )
        )
        assertFalse(
            AnimeCatalogPolicy.isAnimeCandidateDto(
                TmdbMediaDto(id = 3L, genreIds = listOf(28), originalLanguage = "en")
            )
        )

        assertTrue(AnimeCatalogPolicy.isAnimeCandidateMovie(Movie(id = "m1", genres = listOf("Animation"))))
        assertTrue(AnimeCatalogPolicy.isAnimeCandidateMovie(Movie(id = "m2", anilistId = 123L)))
        assertFalse(AnimeCatalogPolicy.isAnimeCandidateMovie(Movie(id = "m3", genres = listOf("Action"))))

        assertTrue(AnimeCatalogPolicy.isAnimeCandidateTv(TvSeries(id = "t1", genres = listOf("Animation"))))
        assertTrue(AnimeCatalogPolicy.isAnimeCandidateTv(TvSeries(id = "t2", anilistId = 456L)))
        assertFalse(AnimeCatalogPolicy.isAnimeCandidateTv(TvSeries(id = "t3", genres = listOf("Drama"))))
    }
}
