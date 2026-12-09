package com.example.notifications

import com.example.data.NotificationPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDeepLinkParserTest {

    @Test
    fun `parseRaw resolves valid movie payload`() {
        val target = NotificationDeepLinkParser.parseRaw(
            rawTmdbId = " 550 ",
            rawMediaType = "MOVIE",
            title = "Fight Club",
            posterUrl = "https://image.tmdb.org/t/p/w500/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
        )
        assertEquals(550L, target?.tmdbId)
        assertEquals("movie", target?.mediaType)
        assertEquals("Fight Club", target?.title)
    }

    @Test
    fun `parseRaw normalizes tv and series aliases`() {
        assertEquals("tv", NotificationDeepLinkParser.parseRaw("1396", "tv")?.mediaType)
        assertEquals("tv", NotificationDeepLinkParser.parseRaw("1396", "series")?.mediaType)
        assertEquals("tv", NotificationDeepLinkParser.parseRaw("1396", "tv_series")?.mediaType)
    }

    @Test
    fun `parseRaw rejects invalid id or unsupported mediaType`() {
        assertNull(NotificationDeepLinkParser.parseRaw("0", "movie"))
        assertNull(NotificationDeepLinkParser.parseRaw("-5", "tv"))
        assertNull(NotificationDeepLinkParser.parseRaw("abc", "movie"))
        assertNull(NotificationDeepLinkParser.parseRaw("550", "person"))
        assertNull(NotificationDeepLinkParser.parseRaw(null, "movie"))
    }

    @Test
    fun `new release alerts default to enabled on first launch`() {
        val defaults = NotificationPreferences()
        assertTrue(defaults.notifyNewReleaseAlerts)
        assertEquals("latest_releases", ReleaseNotificationHelper.TOPIC_LATEST_RELEASES)
        assertEquals("cinetra_new_releases", ReleaseNotificationHelper.CHANNEL_ID)
    }
}
