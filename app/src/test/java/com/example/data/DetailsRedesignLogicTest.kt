package com.example.data

import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.WatchLink
import com.example.ui.screens.DetailsRedesignLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailsRedesignLogicTest {

    @Test
    fun `formatLanguageBadge normalizes known codes and hides unknown or blank`() {
        assertEquals("EN", DetailsRedesignLogic.formatLanguageBadge("en"))
        assertEquals("BN", DetailsRedesignLogic.formatLanguageBadge(" BN "))
        assertEquals("HI", DetailsRedesignLogic.formatLanguageBadge("hi"))
        assertEquals("KO", DetailsRedesignLogic.formatLanguageBadge("ko"))
        assertNull(DetailsRedesignLogic.formatLanguageBadge(null))
        assertNull(DetailsRedesignLogic.formatLanguageBadge(""))
        assertNull(DetailsRedesignLogic.formatLanguageBadge("xx"))
        assertNull(DetailsRedesignLogic.formatLanguageBadge("und"))
        assertNull(DetailsRedesignLogic.formatLanguageBadge("null"))
    }

    @Test
    fun `resolvePrimaryQualityBadge ranks highest available quality and hides unknown`() {
        val watchLinks = listOf(
            WatchLink(id = "1", quality = "720p"),
            WatchLink(id = "2", quality = "4K UHD"),
            WatchLink(id = "3", quality = "1080p"),
        )
        assertEquals("4K UHD", DetailsRedesignLogic.resolvePrimaryQualityBadge(watchLinks))

        val downloadOnly = listOf(DownloadLink(id = "d1", quality = "1080p"))
        assertEquals("1080p", DetailsRedesignLogic.resolvePrimaryQualityBadge(emptyList(), downloadOnly))

        assertNull(DetailsRedesignLogic.resolvePrimaryQualityBadge(listOf(WatchLink(id = "x", quality = "unknown"))))
        assertNull(DetailsRedesignLogic.resolvePrimaryQualityBadge(emptyList(), emptyList()))
    }

    @Test
    fun `buildMetaTokens and cleanGenres omit missing or literal null values`() {
        val tokens = DetailsRedesignLogic.buildMetaTokens(
            year = DetailsRedesignLogic.resolveYearLabel("2025-11-01"),
            runtimeMinutes = 135,
            languageCode = "en",
        )
        assertEquals(listOf("2025", "2h 15m", "EN"), tokens)

        val missing = DetailsRedesignLogic.buildMetaTokens(
            year = DetailsRedesignLogic.resolveYearLabel("null"),
            runtimeMinutes = 0,
            seasonsCount = 0,
            languageCode = "und",
        )
        assertTrue(missing.isEmpty())

        assertEquals(listOf("Action", "Sci-Fi"), DetailsRedesignLogic.cleanGenres(listOf(" Action ", "null", "", "action", "Sci-Fi")))
    }

    @Test
    fun `buildSimilarMovieItems ranks by genre overlap, excludes self and unpublished, and hides unknown badges`() {
        val candidates = listOf(
            Movie(id = "self", title = "Self", genres = listOf("Action", "Thriller"), published = true),
            Movie(id = "unpub", title = "Draft", genres = listOf("Action", "Thriller"), published = false),
            Movie(id = "low", title = "RomCom", genres = listOf("Comedy"), published = true, rating = 6.2),
            Movie(id = "high", title = "Action Max", genres = listOf("Action", "Thriller"), published = true, rating = 8.4),
        )
        val result = DetailsRedesignLogic.buildSimilarMovieItems(
            currentMovieId = "self",
            currentGenres = listOf("Action", "Thriller"),
            candidates = candidates,
            languageByMovieId = mapOf("high" to "hi", "low" to "xx"),
            qualityByMovieId = mapOf("high" to "1080p", "low" to "unknown"),
        )
        assertEquals(listOf("high", "low"), result.map { it.id })
        assertEquals("1080p", result[0].qualityBadge)
        assertEquals("HI", result[0].languageBadge)
        assertNull(result[1].qualityBadge)
        assertNull(result[1].languageBadge)
    }

    @Test
    fun `buildSimilarTvItems handles genre overlap and adult badge callback`() {
        val candidates = listOf(
            TvSeries(id = "s1", title = "Current", genres = listOf("Drama"), published = true),
            TvSeries(id = "s2", title = "Match", genres = listOf("Drama"), published = true, adult = true),
        )
        val result = DetailsRedesignLogic.buildSimilarTvItems(
            currentSeriesId = "s1",
            currentGenres = listOf("Drama"),
            candidates = candidates,
            languageBySeriesId = mapOf("s2" to "bn"),
            shouldShowAdultBadge = { it },
        )
        assertEquals(1, result.size)
        assertEquals("BN", result[0].languageBadge)
        assertTrue(result[0].isAdultBadge)
    }

    @Test
    fun `resolveActiveEpisodeForTopPlayer prefers explicit pick then last watched then first`() {
        val eps = listOf(
            Episode(id = "ep1", seasonNumber = 1, episodeNumber = 1, title = "Pilot"),
            Episode(id = "ep2", seasonNumber = 1, episodeNumber = 2, title = "Next"),
            Episode(id = "ep3", seasonNumber = 1, episodeNumber = 3, title = "Third"),
        )
        assertEquals("ep3", DetailsRedesignLogic.resolveActiveEpisodeForTopPlayer(eps, "ep3", 1, 2)?.id)
        assertEquals("ep2", DetailsRedesignLogic.resolveActiveEpisodeForTopPlayer(eps, null, 1, 2)?.id)
        assertEquals("ep1", DetailsRedesignLogic.resolveActiveEpisodeForTopPlayer(eps, "missing", 9, 9)?.id)
        assertNull(DetailsRedesignLogic.resolveActiveEpisodeForTopPlayer(emptyList(), null, null, null))
    }

    @Test
    fun `resolveTopPlayerSource filters non-HTTPS and picks valid active server`() {
        val options = listOf(
            PlaybackServerOption(id = "bad", label = "Bad", provider = "Test", quality = "720p", url = "http://insecure.example.com/v.mp4", embedMode = false),
            PlaybackServerOption(id = "good1", label = "S1", provider = "Test", quality = "1080p", url = "https://cdn.example.com/1.mp4", embedMode = false),
            PlaybackServerOption(id = "good2", label = "S2", provider = "Embed", quality = "Auto", url = "https://embed.example.com/2", embedMode = true),
        )
        assertEquals("good1", DetailsRedesignLogic.resolveTopPlayerSource(options, 0)?.id)
        assertEquals("good2", DetailsRedesignLogic.resolveTopPlayerSource(options, 1)?.id)
        assertEquals("good1", DetailsRedesignLogic.resolveTopPlayerSource(options, 99)?.id)
        assertNull(DetailsRedesignLogic.resolveTopPlayerSource(options.take(1), 0))
    }

    @Test
    fun `buildShareText includes title and year without leaking stream URLs`() {
        val text = DetailsRedesignLogic.buildShareText(title = "Interstellar", year = "2014", isSeries = false)
        assertTrue(text.contains("Interstellar"))
        assertTrue(text.contains("2014"))
        assertTrue(text.contains("https://www.cinetra.site/"))
        assertFalse(text.contains(".m3u8"))
        assertFalse(text.contains("embed.vidrift.net"))
    }
}
