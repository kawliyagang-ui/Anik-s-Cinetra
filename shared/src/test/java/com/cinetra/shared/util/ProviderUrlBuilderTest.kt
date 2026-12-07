package com.cinetra.shared.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderUrlBuilderTest {

    @Test
    fun `movie urls generate expected VidRift and StreamRip templates`() {
        assertEquals(
            "https://embed.vidrift.net/embed/movie/550?brand=CINETRA&brandColor=E50914&exit=1",
            ProviderUrlBuilder.buildVidRiftMovieUrl(tmdbId = 550L),
        )
        assertEquals(
            "https://streamrip.fun/movie/550",
            ProviderUrlBuilder.buildStreamRipMovieUrl(tmdbId = 550L),
        )
    }

    @Test
    fun `tv episode urls generate expected VidRift and StreamRip templates`() {
        assertEquals(
            "https://embed.vidrift.net/embed/tv/1396/3/10?brand=CINETRA&brandColor=E50914&exit=1",
            ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(tmdbId = 1396L, seasonNumber = 3, episodeNumber = 10),
        )
        assertEquals(
            "https://streamrip.fun/tv/1396/3/10",
            ProviderUrlBuilder.buildStreamRipTvEpisodeUrl(tmdbId = 1396L, seasonNumber = 3, episodeNumber = 10),
        )
    }

    @Test
    fun `anime urls use anilist templates when anilistId is provided`() {
        assertEquals(
            "https://embed.vidrift.net/embed/anilist/21/5?brand=CINETRA&brandColor=E50914&exit=1",
            ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(
                tmdbId = 37854L,
                seasonNumber = 1,
                episodeNumber = 5,
                anilistId = 21L,
            ),
        )
        assertEquals(
            "https://streamrip.fun/anime/21/5",
            ProviderUrlBuilder.buildStreamRipTvEpisodeUrl(
                tmdbId = 37854L,
                seasonNumber = 1,
                episodeNumber = 5,
                anilistId = 21L,
            ),
        )
        assertEquals(
            "https://embed.vidrift.net/embed/anilist/16498/1?brand=CINETRA&brandColor=E50914&exit=1",
            ProviderUrlBuilder.buildVidRiftMovieUrl(tmdbId = null, anilistId = 16498L),
        )
        assertEquals(
            "https://streamrip.fun/anime/16498/1",
            ProviderUrlBuilder.buildStreamRipMovieUrl(tmdbId = null, anilistId = 16498L),
        )
    }

    @Test
    fun `resolveTmdbId handles explicit ids and prefixed firestore doc ids`() {
        assertEquals(550L, ProviderUrlBuilder.resolveTmdbId(550L, "custom_id"))
        assertEquals(550L, ProviderUrlBuilder.resolveTmdbId(null, "tmdb_550"))
        assertEquals(1396L, ProviderUrlBuilder.resolveTmdbId(null, "tmdb_tv_1396"))
        assertNull(ProviderUrlBuilder.resolveTmdbId(null, "manual_movie_abc"))
        assertNull(ProviderUrlBuilder.resolveTmdbId(0L, "invalid"))
    }

    @Test
    fun `missing or invalid ids return null instead of malformed urls`() {
        assertNull(ProviderUrlBuilder.buildVidRiftMovieUrl(tmdbId = null, anilistId = null))
        assertNull(ProviderUrlBuilder.buildStreamRipMovieUrl(tmdbId = 0L, anilistId = -5L))
        assertNull(ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(tmdbId = 1396L, seasonNumber = 1, episodeNumber = 0))
        assertNull(ProviderUrlBuilder.buildStreamRipTvEpisodeUrl(tmdbId = null, seasonNumber = 1, episodeNumber = 2))
    }
}
