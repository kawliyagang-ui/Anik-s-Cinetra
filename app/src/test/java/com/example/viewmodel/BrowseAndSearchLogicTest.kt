package com.example.viewmodel

import com.cinetra.shared.model.OttPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseAndSearchLogicTest {

    @Test
    fun `browse destination feed keys are unique across sections languages platforms and genres`() {
        val keys = setOf(
            BrowseDestination.Section(HomeSectionKind.LATEST_MOVIES, "Latest Releases").feedKey,
            BrowseDestination.Section(HomeSectionKind.LATEST_TV, "Latest TV Series").feedKey,
            BrowseDestination.Section(HomeSectionKind.POPULAR_MOVIES, "Popular Movies").feedKey,
            BrowseDestination.Section(HomeSectionKind.POPULAR_TV, "Popular TV Series").feedKey,
            BrowseDestination.Section(HomeSectionKind.TOP_10_MOVIES, "Top 10 Movies Today").feedKey,
            BrowseDestination.Section(HomeSectionKind.TOP_10_TV, "Top 10 TV Shows Today").feedKey,
            BrowseDestination.Section(HomeSectionKind.LANGUAGE, "Browse by Language", languageCode = "en").feedKey,
            BrowseDestination.Section(HomeSectionKind.LANGUAGE, "Browse by Language", languageCode = "ko").feedKey,
            BrowseDestination.Section(HomeSectionKind.UPCOMING, "Upcoming Movies & Series").feedKey,
            BrowseDestination.Platform(OttPlatform.NETFLIX.key).feedKey,
            BrowseDestination.Platform(OttPlatform.PRIME.key).feedKey,
            BrowseDestination.Genre(28, "Action").feedKey,
            BrowseDestination.Genre(35, "Comedy").feedKey,
        )
        assertEquals(13, keys.size)
        assertNotEquals(
            BrowseDestination.Section(HomeSectionKind.LANGUAGE, "Browse by Language", languageCode = "en").feedKey,
            BrowseDestination.Section(HomeSectionKind.LANGUAGE, "Browse by Language", languageCode = "hi").feedKey,
        )
    }

    @Test
    fun `browse genre mapper resolves shared and combined TMDB TV genre ids`() {
        assertEquals(10759, BrowseGenreMapper.tvGenreIdFor(28, "Action"))
        assertEquals(10759, BrowseGenreMapper.tvGenreIdFor(12, "Adventure"))
        assertEquals(10765, BrowseGenreMapper.tvGenreIdFor(14, "Fantasy"))
        assertEquals(10765, BrowseGenreMapper.tvGenreIdFor(878, "Science Fiction"))
        assertEquals(10768, BrowseGenreMapper.tvGenreIdFor(10752, "War"))

        assertEquals(16, BrowseGenreMapper.tvGenreIdFor(16, "Animation"))
        assertEquals(35, BrowseGenreMapper.tvGenreIdFor(35, "Comedy"))
        assertEquals(80, BrowseGenreMapper.tvGenreIdFor(80, "Crime"))
        assertEquals(18, BrowseGenreMapper.tvGenreIdFor(18, "Drama"))
        assertEquals(9648, BrowseGenreMapper.tvGenreIdFor(9648, "Mystery"))

        assertNull(BrowseGenreMapper.tvGenreIdFor(27, "Horror"))
        assertNull(BrowseGenreMapper.tvGenreIdFor(10749, "Romance"))
        assertNull(BrowseGenreMapper.tvGenreIdFor(53, "Thriller"))
    }

    @Test
    fun `paged browse feed state tracks movie tv and combined pagination flags`() {
        val bothRemaining = PagedBrowseFeedState(
            feedKey = "platform:netflix",
            moviePage = 1,
            movieTotalPages = 5,
            tvPage = 1,
            tvTotalPages = 3,
        )
        assertTrue(bothRemaining.hasMoreMovies)
        assertTrue(bothRemaining.hasMoreTv)
        assertTrue(bothRemaining.hasMoreAny)

        val onlyTvRemaining = PagedBrowseFeedState(
            feedKey = "platform:netflix",
            moviePage = 5,
            movieTotalPages = 5,
            tvPage = 2,
            tvTotalPages = 3,
        )
        assertFalse(onlyTvRemaining.hasMoreMovies)
        assertTrue(onlyTvRemaining.hasMoreTv)
        assertTrue(onlyTvRemaining.hasMoreAny)

        val exhausted = PagedBrowseFeedState(
            feedKey = "genre:27",
            moviePage = 4,
            movieTotalPages = 4,
            tvPage = 0,
            tvTotalPages = 0,
        )
        assertFalse(exhausted.hasMoreMovies)
        assertFalse(exhausted.hasMoreTv)
        assertFalse(exhausted.hasMoreAny)
    }

    @Test
    fun `search ui state starts clean and idle`() {
        val initial = SearchUiState()
        assertEquals("", initial.query)
        assertFalse(initial.isLoading)
        assertTrue(initial.results.isEmpty())
        assertNull(initial.error)
        assertFalse(initial.hasSearchedRemote)
    }
}
