package com.example.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdGateLaunchPolicyTest {

    @Test
    fun `resolveTap runs directly inside approved callback instead of dropping`() {
        assertEquals(
            AdGateTapAction.RUN_DIRECT_ALREADY_APPROVED,
            AdGateLaunchPolicy.resolveTap(isChecking = true, insideApprovedCallback = true),
        )
        assertEquals(
            AdGateTapAction.RUN_DIRECT_ALREADY_APPROVED,
            AdGateLaunchPolicy.resolveTap(isChecking = false, insideApprovedCallback = true),
        )
    }

    @Test
    fun `resolveTap returns busy feedback on concurrent duplicate tap`() {
        assertEquals(
            AdGateTapAction.IGNORE_BUSY_WITH_FEEDBACK,
            AdGateLaunchPolicy.resolveTap(isChecking = true, insideApprovedCallback = false),
        )
    }

    @Test
    fun `resolveTap starts check when idle and outside callback`() {
        assertEquals(
            AdGateTapAction.START_CHECK,
            AdGateLaunchPolicy.resolveTap(isChecking = false, insideApprovedCallback = false),
        )
    }

    @Test
    fun `resolveMovieWatchNow opens embed when VidRift URL exists and falls back cleanly`() {
        val embed = AdGateLaunchPolicy.resolveMovieWatchNow(
            preferVidRift = true,
            vidriftEnabled = true,
            vidriftUrl = "https://embed.vidrift.net/embed/movie/550",
            hasAnilistId = false,
            customWatchLinksCount = 0,
        )
        assertTrue(embed is WatchNowDecision.OpenEmbed)
        assertEquals("https://embed.vidrift.net/embed/movie/550", (embed as WatchNowDecision.OpenEmbed).embedUrl)

        val customSheet = AdGateLaunchPolicy.resolveMovieWatchNow(
            preferVidRift = false,
            vidriftEnabled = true,
            vidriftUrl = "https://embed.vidrift.net/embed/movie/550",
            hasAnilistId = false,
            customWatchLinksCount = 2,
        )
        assertEquals(WatchNowDecision.OpenCustomSheet, customSheet)

        val fallbackEmbed = AdGateLaunchPolicy.resolveMovieWatchNow(
            preferVidRift = false,
            vidriftEnabled = true,
            vidriftUrl = "https://embed.vidrift.net/embed/movie/550",
            hasAnilistId = true,
            customWatchLinksCount = 0,
        )
        assertTrue(fallbackEmbed is WatchNowDecision.OpenEmbed)
        assertTrue((fallbackEmbed as WatchNowDecision.OpenEmbed).isAnime)

        val unavailable = AdGateLaunchPolicy.resolveMovieWatchNow(
            preferVidRift = false,
            vidriftEnabled = false,
            vidriftUrl = null,
            hasAnilistId = false,
            customWatchLinksCount = 0,
        )
        assertTrue(unavailable is WatchNowDecision.ShowUnavailable)
    }

    @Test
    fun `resolveEpisodeWatchNow prefers VidRift then custom sheet then unavailable`() {
        val embed = AdGateLaunchPolicy.resolveEpisodeWatchNow(
            preferVidRift = true,
            vidriftEnabled = true,
            vidriftUrl = "https://embed.vidrift.net/embed/tv/1399/1/1",
            hasAnilistId = false,
            customWatchLinksCount = 1,
        )
        assertTrue(embed is WatchNowDecision.OpenEmbed)

        val sheet = AdGateLaunchPolicy.resolveEpisodeWatchNow(
            preferVidRift = false,
            vidriftEnabled = true,
            vidriftUrl = "https://embed.vidrift.net/embed/tv/1399/1/1",
            hasAnilistId = false,
            customWatchLinksCount = 1,
        )
        assertEquals(WatchNowDecision.OpenCustomSheet, sheet)

        val missing = AdGateLaunchPolicy.resolveEpisodeWatchNow(
            preferVidRift = true,
            vidriftEnabled = true,
            vidriftUrl = null,
            hasAnilistId = false,
            customWatchLinksCount = 0,
        )
        assertTrue(missing is WatchNowDecision.ShowUnavailable)
    }
}
