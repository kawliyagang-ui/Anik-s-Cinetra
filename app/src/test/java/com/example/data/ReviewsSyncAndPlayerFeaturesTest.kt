package com.example.data

import com.cinetra.shared.model.FollowedSeriesRecord
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.model.TitleReview
import com.cinetra.shared.model.UserMediaEntry
import com.cinetra.shared.tmdb.TmdbLastEpisodeDto
import com.example.notifications.FollowedSeriesEpisodeChecker
import com.example.player.DataSaverQualityPolicy
import com.example.player.UnifiedTrackInfo
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewsSyncAndPlayerFeaturesTest {

    @Test
    fun `ReviewValidator validates rating bounds and blocks URLs, domains, and competitor terms`() {
        val ok = ReviewValidator.validate("Anik Hasan", 5, "Awesome sound design and action pacing.")
        assertTrue(ok is ReviewValidationResult.Valid)

        assertTrue(ReviewValidator.validate("Anik", 0, "Good") is ReviewValidationResult.Invalid)
        assertTrue(ReviewValidator.validate("Anik", 6, "Good") is ReviewValidationResult.Invalid)
        assertTrue(ReviewValidator.validate("A", 4, "Good") is ReviewValidationResult.Invalid)
        assertTrue(ReviewValidator.validate("Anik", 4, "ok") is ReviewValidationResult.Invalid)

        assertTrue(ReviewValidator.validate("Anik", 4, "Check https://bad.example.com for more") is ReviewValidationResult.Invalid)
        assertTrue(ReviewValidator.validate("Anik", 4, "Better on moviebox.ng today") is ReviewValidationResult.Invalid)
        assertTrue(ReviewValidator.validate("Anik", 4, "Try Movie Link BD instead") is ReviewValidationResult.Invalid)
        assertTrue(ReviewValidator.validate("CinePulse", 4, "Pretty solid film") is ReviewValidationResult.Invalid)
        assertTrue(ReviewValidator.validate("Anik", 4, "Download torrent via magnet:?xt") is ReviewValidationResult.Invalid)

        val avgAndCount = ReviewValidator.computeAverageAndCount(
            listOf(
                TitleReview(id = "1", rating = 5, archived = false),
                TitleReview(id = "2", rating = 3, archived = false),
                TitleReview(id = "3", rating = 1, archived = true),
            )
        )
        assertEquals(4.0, avgAndCount.first, 0.001)
        assertEquals(2, avgAndCount.second)
    }

    @Test
    fun `FollowedSeriesEpisodeChecker sets baseline quietly and alerts only on strictly newer episodes`() {
        val initial = FollowedSeriesRecord(seriesKey = "tv_10", tmdbId = 10L, title = "Severance")
        val ep3 = TmdbLastEpisodeDto(id = 1L, name = "Half Loop", seasonNumber = 1, episodeNumber = 3)

        // First baseline sync does not trigger notification
        val (baselined, firstAlert) = FollowedSeriesEpisodeChecker.evaluateUpdate(initial, ep3, nowMs = 1000L)
        assertNull(firstAlert)
        assertEquals(1, baselined.lastKnownSeason)
        assertEquals(3, baselined.lastKnownEpisode)

        // Re-check same episode -> no duplicate alert
        val (_, repeatAlert) = FollowedSeriesEpisodeChecker.evaluateUpdate(baselined, ep3, nowMs = 2000L)
        assertNull(repeatAlert)

        // Newer episode in same season -> alert
        val ep4 = TmdbLastEpisodeDto(id = 2L, name = "The You You Are", seasonNumber = 1, episodeNumber = 4)
        val (updatedEp4, alertEp4) = FollowedSeriesEpisodeChecker.evaluateUpdate(baselined, ep4, nowMs = 3000L)
        assertNotNull(alertEp4)
        assertEquals(1, alertEp4?.newSeason)
        assertEquals(4, alertEp4?.newEpisode)
        assertTrue(FollowedSeriesEpisodeChecker.formatEpisodeAlertTitle(alertEp4!!).contains("Severance"))
        assertTrue(FollowedSeriesEpisodeChecker.formatEpisodeAlertBody(alertEp4).contains("S1E4"))

        // Season rollover S2E1 -> alert
        val s2e1 = TmdbLastEpisodeDto(id = 3L, name = "Hello, Ms. Cobel", seasonNumber = 2, episodeNumber = 1)
        val (updatedS2, alertS2) = FollowedSeriesEpisodeChecker.evaluateUpdate(updatedEp4, s2e1, nowMs = 4000L)
        assertNotNull(alertS2)
        assertEquals(2, updatedS2.lastKnownSeason)
        assertEquals(1, updatedS2.lastKnownEpisode)
    }

    @Test
    fun `DataSaverQualityPolicy caps metered online streams at 720p while leaving offline and WiFi uncapped`() {
        assertTrue(DataSaverQualityPolicy.shouldApplyDataSaverCap(true, isMeteredConnection = true, isLocalOffline = false))
        assertFalse(DataSaverQualityPolicy.shouldApplyDataSaverCap(true, isMeteredConnection = false, isLocalOffline = false))
        assertFalse(DataSaverQualityPolicy.shouldApplyDataSaverCap(true, isMeteredConnection = true, isLocalOffline = true))
        assertFalse(DataSaverQualityPolicy.shouldApplyDataSaverCap(false, isMeteredConnection = true, isLocalOffline = false))

        val tracks = listOf(
            UnifiedTrackInfo(id = "v1", index = 1, label = "1080p", codec = "h264", width = 1920, height = 1080),
            UnifiedTrackInfo(id = "v2", index = 2, label = "720p", codec = "h264", width = 1280, height = 720),
            UnifiedTrackInfo(id = "v3", index = 3, label = "480p", codec = "h264", width = 854, height = 480),
            UnifiedTrackInfo(id = "v4", index = 4, label = "cover.jpg", codec = "mjpeg", width = 600, height = 600, isAlbumArt = true),
        )
        val chosen = DataSaverQualityPolicy.chooseDataSaverVideoTrack(tracks)
        assertEquals(720, chosen?.height)
    }

    @Test
    fun `CinetraProfileCodec generates valid CT IDs and performs union newest-wins library merge`() {
        val id = CinetraProfileCodec.generateProfileId()
        assertTrue(Regex("^CT-[A-Z0-9]{6}$").matches(id))
        assertTrue(CinetraProfileCodec.isValidProfileId("  ct-ab12cd  "))
        assertFalse(CinetraProfileCodec.isValidProfileId("USER-123"))

        val mergedWatchlist = CinetraProfileCodec.mergeWatchlist(
            local = listOf(
                UserMediaEntry(targetId = "10", mediaType = "movie", title = "Old Title", updatedAt = Timestamp(100, 0)),
                UserMediaEntry(targetId = "20", mediaType = "tv", title = "Local Show", updatedAt = Timestamp(150, 0)),
            ),
            remote = listOf(
                UserMediaEntry(targetId = "10", mediaType = "movie", title = "Updated Title", updatedAt = Timestamp(200, 0)),
                UserMediaEntry(targetId = "30", mediaType = "movie", title = "Remote Movie", updatedAt = Timestamp(180, 0)),
            ),
        )
        assertEquals(3, mergedWatchlist.size)
        assertEquals("Updated Title", mergedWatchlist.first { it.targetId == "10" }.title)

        val mergedHistory = CinetraProfileCodec.mergeHistory(
            local = listOf(RecentlyViewedEntry(targetId = "1", mediaType = "movie", title = "A", viewedAt = Timestamp(500, 0))),
            remote = listOf(
                RecentlyViewedEntry(targetId = "1", mediaType = "movie", title = "A-old", viewedAt = Timestamp(100, 0)),
                RecentlyViewedEntry(targetId = "2", mediaType = "tv", title = "B", viewedAt = Timestamp(600, 0)),
            ),
        )
        assertEquals(listOf("2", "1"), mergedHistory.map { it.targetId })
        assertEquals("A", mergedHistory.first { it.targetId == "1" }.title)

        val localSettings = NonSecuritySyncSettings(themeModeName = "DARK", updatedAtMs = 100L)
        val remoteSettings = NonSecuritySyncSettings(themeModeName = "LIGHT", updatedAtMs = 250L)
        assertEquals("LIGHT", CinetraProfileCodec.mergeNonSecuritySettings(localSettings, remoteSettings).themeModeName)
    }
}
