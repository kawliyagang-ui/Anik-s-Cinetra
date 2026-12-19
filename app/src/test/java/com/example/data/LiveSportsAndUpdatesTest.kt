package com.example.data

import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Date

@RunWith(RobolectricTestRunner::class)
class LiveSportsAndUpdatesTest {

    @Test
    fun cacheCodecRoundTripsValidChannelsAndSkipsInvalidUrls() {
        val input = listOf(
            LiveSportsChannel(
                id = "c1",
                name = "Test Cricket",
                logoUrl = "https://example.invalid/c1.png",
                groupTitle = "Cricket",
                streamUrl = "https://example.invalid/c1.m3u8",
            ),
            LiveSportsChannel(
                id = "bad",
                name = "Invalid Entry",
                logoUrl = "",
                groupTitle = "Other",
                streamUrl = "not-a-stream-url",
            ),
        )
        val encoded = LiveSportsCacheCodec.encode(input)
        val decoded = LiveSportsCacheCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals("Test Cricket", decoded[0].name)
        assertEquals("https://example.invalid/c1.m3u8", decoded[0].streamUrl)
    }

    @Test
    fun cacheCodecHandlesBlankAndCorruptJsonSafely() {
        assertTrue(LiveSportsCacheCodec.decode(null).isEmpty())
        assertTrue(LiveSportsCacheCodec.decode("").isEmpty())
        assertTrue(LiveSportsCacheCodec.decode("{not-json").isEmpty())
    }

    @Test
    fun favoritesToggleAddsRemovesAndIgnoresBlankIds() {
        val initial = emptySet<String>()
        val added = LiveSportsFavoritesLogic.toggle(initial, "ch_1")
        assertEquals(setOf("ch_1"), added)
        val stillSame = LiveSportsFavoritesLogic.toggle(added, "   ")
        assertEquals(setOf("ch_1"), stillSame)
        val removed = LiveSportsFavoritesLogic.toggle(added, "ch_1")
        assertTrue(removed.isEmpty())
    }

    @Test
    fun updatesFeedUnifierCombinesRecentTitlesAndAnnouncementsSortedDescending() {
        val nowMs = 1_700_000_000_000L
        val movieEntry = New24HourEntry.MovieItem(
            movie = Movie(id = "m1", tmdbId = 101L, title = "Sample Movie", releaseDate = "2026-12-19", posterUrl = "https://example.invalid/p1.jpg"),
            addedOrReleasedMs = nowMs - 120_000L, // 2m ago
        )
        val tvEntry = New24HourEntry.TvItem(
            series = TvSeries(id = "t1", tmdbId = 202L, title = "Sample Series", firstAirDate = "2026-12-19", posterUrl = "https://example.invalid/p2.jpg"),
            addedOrReleasedMs = nowMs - 7_200_000L, // 2h ago
        )
        val announcement = AppNotification(
            id = "a1",
            title = "Maintenance Notice",
            message = "Scheduled check completed.",
            category = "system_update",
            createdAt = Timestamp(Date(nowMs - 30_000L)), // Just now
        )

        val unified = UpdatesFeedUnifier.buildUnifiedUpdates(
            recentEntries = listOf(tvEntry, movieEntry),
            announcements = listOf(announcement),
        )
        assertEquals(3, unified.size)
        assertEquals("Maintenance Notice", unified[0].title)
        assertEquals("SYSTEM UPDATE", unified[0].badgeLabel)
        assertEquals("Sample Movie", unified[1].title)
        assertEquals("MOVIE", unified[1].badgeLabel)
        assertEquals("Sample Series", unified[2].title)
        assertEquals("SERIES", unified[2].badgeLabel)

        assertEquals(3, UpdatesFeedUnifier.computeUnseenCount(unified, emptySet()))
        assertEquals(1, UpdatesFeedUnifier.computeUnseenCount(unified, setOf("movie_101", "tv_202")))
        assertEquals(0, UpdatesFeedUnifier.computeUnseenCount(unified, unified.map { it.uniqueKey }.toSet()))

        assertEquals("Just now", UpdatesFeedUnifier.formatRelativeTime(unified[0].addedAtMs, nowMs))
        assertEquals("2m ago", UpdatesFeedUnifier.formatRelativeTime(unified[1].addedAtMs, nowMs))
        assertEquals("2h ago", UpdatesFeedUnifier.formatRelativeTime(unified[2].addedAtMs, nowMs))
        assertEquals("Today", UpdatesFeedUnifier.formatRelativeTime(0L, nowMs))
    }
}
