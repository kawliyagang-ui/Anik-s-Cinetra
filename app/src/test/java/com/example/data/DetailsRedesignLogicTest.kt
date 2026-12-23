package com.example.data

import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.WatchLink
import com.example.ui.screens.DetailsRedesignLogic
import com.example.ui.screens.InlinePreviewFailureReason
import com.example.ui.screens.InlinePreviewState
import com.example.ui.screens.shouldPauseInlinePreview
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

    @Test
    fun `isValidInlineSourceUrl rejects blank malformed non-https and control-char urls`() {
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl(null))
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl(""))
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl("   "))
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl("http://example.com/v.mp4"))
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl("javascript:alert(1)"))
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl("file:///sdcard/a.mp4"))
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl("https://example.com/bad url.mp4"))
        assertFalse(DetailsRedesignLogic.isValidInlineSourceUrl("https://localhost/v.mp4"))
        assertTrue(DetailsRedesignLogic.isValidInlineSourceUrl("https://embed.vidrift.net/embed/movie/123"))
        assertTrue(DetailsRedesignLogic.isValidInlineSourceUrl("https://cdn.example.com/stream.m3u8"))
    }

    @Test
    fun `resolveInitialInlinePreviewState routes null invalid and valid sources properly`() {
        assertEquals(InlinePreviewState.Placeholder, DetailsRedesignLogic.resolveInitialInlinePreviewState(null))

        val bad = PlaybackServerOption(id = "bad", label = "Bad", provider = "T", quality = "HD", url = "http://insecure.example.com/a", embedMode = true)
        val badState = DetailsRedesignLogic.resolveInitialInlinePreviewState(bad)
        assertTrue(badState is InlinePreviewState.Fallback)
        assertEquals(InlinePreviewFailureReason.INVALID_URL, (badState as InlinePreviewState.Fallback).reason)
        assertFalse(badState.retryable)

        val valid = PlaybackServerOption(id = "ok", label = "S1", provider = "T", quality = "HD", url = "https://cdn.example.com/a.mp4", embedMode = false)
        assertEquals(InlinePreviewState.Loading(attemptUnmuted = true), DetailsRedesignLogic.resolveInitialInlinePreviewState(valid))
    }

    @Test
    fun `resolveFailureState returns Preview unavailable fallback for every failure reason`() {
        listOf(
            InlinePreviewFailureReason.RENDER_PROCESS_GONE,
            InlinePreviewFailureReason.LOAD_ERROR,
            InlinePreviewFailureReason.HTTP_ERROR,
            InlinePreviewFailureReason.INIT_FAILED,
            InlinePreviewFailureReason.TIMEOUT,
            InlinePreviewFailureReason.EMBEDDING_BLOCKED,
        ).forEach { reason ->
            val fb = DetailsRedesignLogic.resolveFailureState(reason)
            assertEquals("Preview unavailable", fb.message)
            assertEquals(reason, fb.reason)
            assertTrue(fb.retryable)
        }
        assertFalse(DetailsRedesignLogic.resolveFailureState(InlinePreviewFailureReason.INVALID_URL).retryable)
    }

    @Test
    fun `resolveTimeoutFallback triggers only when still loading and not ready`() {
        val timeout = DetailsRedesignLogic.resolveTimeoutFallback(
            isReady = false,
            currentState = InlinePreviewState.Loading(attemptUnmuted = true),
        )
        assertEquals(InlinePreviewFailureReason.TIMEOUT, timeout?.reason)
        assertEquals("Preview unavailable", timeout?.message)

        assertNull(
            DetailsRedesignLogic.resolveTimeoutFallback(
                isReady = true,
                currentState = InlinePreviewState.Loading(attemptUnmuted = true),
            )
        )
        assertNull(
            DetailsRedesignLogic.resolveTimeoutFallback(
                isReady = false,
                currentState = InlinePreviewState.Ready(muted = false),
            )
        )
    }

    @Test
    fun `unmuted fallback happens at most once and lifecycle resume respects manual pause`() {
        assertTrue(DetailsRedesignLogic.shouldFallbackToMutedOnAutoplayBlock(wasAttemptedUnmuted = true, alreadyFellBackToMuted = false))
        assertFalse(DetailsRedesignLogic.shouldFallbackToMutedOnAutoplayBlock(wasAttemptedUnmuted = true, alreadyFellBackToMuted = true))
        assertFalse(DetailsRedesignLogic.shouldFallbackToMutedOnAutoplayBlock(wasAttemptedUnmuted = false, alreadyFellBackToMuted = false))

        assertTrue(DetailsRedesignLogic.shouldResumeAfterLifecycleOrScroll(wasPlayingBeforePause = true, isManuallyPaused = false, isPageVisible = true, isScrolledAway = false))
        assertFalse(DetailsRedesignLogic.shouldResumeAfterLifecycleOrScroll(wasPlayingBeforePause = true, isManuallyPaused = true, isPageVisible = true, isScrolledAway = false))
        assertFalse(DetailsRedesignLogic.shouldResumeAfterLifecycleOrScroll(wasPlayingBeforePause = false, isManuallyPaused = false, isPageVisible = true, isScrolledAway = false))
        assertFalse(DetailsRedesignLogic.shouldResumeAfterLifecycleOrScroll(wasPlayingBeforePause = true, isManuallyPaused = false, isPageVisible = false, isScrolledAway = false))
        assertFalse(DetailsRedesignLogic.shouldResumeAfterLifecycleOrScroll(wasPlayingBeforePause = true, isManuallyPaused = false, isPageVisible = true, isScrolledAway = true))
    }

    @Test
    fun `buildDetailsServerOptions defaults to Server 1 embed and appends Admin links as Server 2+`() {
        val embedOnly = DetailsRedesignLogic.buildDetailsServerOptions(
            watchLinks = emptyList(),
            fallbackEmbedUrl = "https://embed.vidrift.net/embed/movie/550",
        )
        assertEquals(1, embedOnly.size)
        assertEquals("Server 1", embedOnly[0].label)
        assertTrue(embedOnly[0].embedMode)

        val withAdmin = DetailsRedesignLogic.buildDetailsServerOptions(
            watchLinks = listOf(
                WatchLink(id = "bad", label = "Bad", url = "http://insecure.example.com/a.mp4", embedMode = false),
                WatchLink(id = "adm1", label = "Admin Direct", provider = "Admin", url = "https://cdn.example.com/movie.mp4", embedMode = false, quality = "1080p"),
                WatchLink(id = "adm2", label = "Admin Mirror", provider = "Admin", url = "https://embed.example.com/m/550", embedMode = true, quality = "720p"),
            ),
            fallbackEmbedUrl = "https://embed.vidrift.net/embed/movie/550",
        )
        assertEquals(3, withAdmin.size)
        assertEquals("Server 1", withAdmin[0].label)
        assertTrue(withAdmin[0].embedMode)
        assertEquals("Server 2 (Admin)", withAdmin[1].label)
        assertFalse(withAdmin[1].embedMode)
        assertEquals("Server 3 (Admin)", withAdmin[2].label)
        assertTrue(withAdmin[2].embedMode)

        val adminOnly = DetailsRedesignLogic.buildDetailsServerOptions(
            watchLinks = listOf(
                WatchLink(id = "adm1", label = "Direct", provider = "Admin", url = "https://cdn.example.com/ep1.m3u8", embedMode = false),
            ),
            fallbackEmbedUrl = null,
        )
        assertEquals(1, adminOnly.size)
        assertEquals("Server 1 (Admin)", adminOnly[0].label)
        assertFalse(adminOnly[0].embedMode)
    }

    @Test
    fun `shouldPauseInlinePreview keeps playback active when fullscreen despite scroll state`() {
        assertTrue(
            shouldPauseInlinePreview(
                isLifecyclePaused = false,
                pauseForScroll = true,
                isFullscreenActive = false,
                isFallback = false,
            )
        )
        assertFalse(
            shouldPauseInlinePreview(
                isLifecyclePaused = false,
                pauseForScroll = true,
                isFullscreenActive = true,
                isFallback = false,
            )
        )
        assertTrue(
            shouldPauseInlinePreview(
                isLifecyclePaused = true,
                pauseForScroll = false,
                isFullscreenActive = true,
                isFallback = false,
            )
        )
        assertTrue(
            shouldPauseInlinePreview(
                isLifecyclePaused = false,
                pauseForScroll = false,
                isFullscreenActive = true,
                isFallback = true,
            )
        )
    }

    @Test
    fun `buildInlineEmbedHostHtml permits fullscreen inside embedded iframe`() {
        val html = DetailsRedesignLogic.buildInlineEmbedHostHtml("https://embed.vidrift.net/embed/movie/550")
        assertTrue(html.contains("allowfullscreen"))
        assertTrue(html.contains("fullscreen"))
    }
}
