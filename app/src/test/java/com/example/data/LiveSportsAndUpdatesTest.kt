package com.example.data

import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.util.M3uParser
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
    fun adminPublishPlanParsesEndToEndIntoMainAppChannelsWithStreamUrls() = runTest {
        val publishedInput = listOf(
            LiveSportsChannel("ch_1", "Premier Feed HD", "https://example.invalid/1.png", "Football", "https://example.invalid/live1.m3u8"),
            LiveSportsChannel("ch_2", "Cricket World", "https://example.invalid/2.png", "Cricket", "https://example.invalid/live2.m3u8"),
            LiveSportsChannel("ch_3", "Sports Arena", "", "General", "rtmp://example.invalid/live/3"),
        )
        val plan = M3uParser.buildPublishPlan(
            channels = publishedInput,
            sourceType = "url",
            maxChannelsPerChunk = 2,
        )
        val rawConfig = plan.configFields.toMutableMap<String, Any?>().apply {
            // Firestore stores numbers as Long
            put("chunksCount", (plan.configFields["chunksCount"] as Int).toLong())
            put("channelCount", (plan.configFields["channelCount"] as Int).toLong())
        }
        val chunkPayloads = plan.chunks.reversed().map { (id, payload) ->
            LiveSportsLoadLogic.ChunkDocPayload(id = id, data = payload)
        } + LiveSportsLoadLogic.ChunkDocPayload(
            id = "chunk_99",
            data = mapOf(
                "chunkIndex" to 99L,
                "channels" to listOf(
                    mapOf("id" to "stale", "name" to "Stale Channel", "streamUrl" to "https://example.invalid/stale.m3u8")
                ),
            ),
        )

        var cachedList = emptyList<LiveSportsChannel>()
        val state = LiveSportsLoadLogic.executeBoundedLoad(
            databaseId = "test-db",
            cachedChannelsProvider = { cachedList },
            onCacheUpdated = { cachedList = it },
            fetchConfig = { LiveSportsLoadLogic.parseConfigMeta(exists = true, raw = rawConfig) },
            fetchChunks = { chunkPayloads },
        )

        assertTrue(state is LiveSportsUiState.Success)
        val channels = (state as LiveSportsUiState.Success).channels
        assertEquals(3, channels.size)
        assertEquals(listOf("Premier Feed HD", "Cricket World", "Sports Arena"), channels.map { it.name })
        assertEquals(
            listOf("https://example.invalid/live1.m3u8", "https://example.invalid/live2.m3u8", "rtmp://example.invalid/live/3"),
            channels.map { it.streamUrl },
        )
        assertEquals(channels, cachedList)
    }

    @Test
    fun emptyPublishedStateReturnsEmptySuccessWithoutOverwritingGoodCache() = runTest {
        val lastGood = listOf(
            LiveSportsChannel("c1", "Saved Sports", "", "Cricket", "https://example.invalid/saved.m3u8")
        )
        var cacheStore = lastGood
        var cacheWriteCalled = false

        val notPublishedState = LiveSportsLoadLogic.executeBoundedLoad(
            cachedChannelsProvider = { cacheStore },
            onCacheUpdated = {
                cacheWriteCalled = true
                cacheStore = it
            },
            fetchConfig = { LiveSportsLoadLogic.parseConfigMeta(exists = false, raw = null) },
            fetchChunks = { emptyList() },
        )

        assertTrue(notPublishedState is LiveSportsUiState.Success)
        assertTrue((notPublishedState as LiveSportsUiState.Success).channels.isEmpty())
        assertFalse(cacheWriteCalled)
        assertEquals(lastGood, cacheStore)

        val zeroConfigState = LiveSportsLoadLogic.executeBoundedLoad(
            cachedChannelsProvider = { cacheStore },
            onCacheUpdated = {
                cacheWriteCalled = true
                cacheStore = it
            },
            fetchConfig = {
                LiveSportsLoadLogic.parseConfigMeta(
                    exists = true,
                    raw = mapOf("chunksCount" to 0L, "channelCount" to 0L),
                )
            },
            fetchChunks = { emptyList() },
        )
        assertTrue(zeroConfigState is LiveSportsUiState.Success)
        assertTrue((zeroConfigState as LiveSportsUiState.Success).channels.isEmpty())
        assertFalse(cacheWriteCalled)
        assertEquals(lastGood, cacheStore)
    }

    @Test
    fun missingOrMalformedChunksReturnErrorAndPreserveCache() = runTest {
        val lastGood = listOf(
            LiveSportsChannel("c1", "Saved Sports", "", "Cricket", "https://example.invalid/saved.m3u8")
        )
        var cacheWriteCalled = false

        // Missing chunk docs when metadata says chunksCount=2
        val missingChunksState = LiveSportsLoadLogic.executeBoundedLoad(
            cachedChannelsProvider = { lastGood },
            onCacheUpdated = { cacheWriteCalled = true },
            fetchConfig = {
                LiveSportsLoadLogic.parseConfigMeta(
                    exists = true,
                    raw = mapOf("chunksCount" to 2L, "channelCount" to 20L),
                )
            },
            fetchChunks = { emptyList() },
        )
        assertTrue(missingChunksState is LiveSportsUiState.Error)
        assertEquals(lastGood, (missingChunksState as LiveSportsUiState.Error).cachedChannels)
        assertFalse(cacheWriteCalled)

        // Malformed chunk docs containing zero valid channels
        val corruptChunksState = LiveSportsLoadLogic.executeBoundedLoad(
            cachedChannelsProvider = { lastGood },
            onCacheUpdated = { cacheWriteCalled = true },
            fetchConfig = {
                LiveSportsLoadLogic.parseConfigMeta(
                    exists = true,
                    raw = mapOf("chunksCount" to 1L, "channelCount" to 5L),
                )
            },
            fetchChunks = {
                listOf(
                    LiveSportsLoadLogic.ChunkDocPayload(
                        id = "chunk_0",
                        data = mapOf(
                            "chunkIndex" to 0L,
                            "channels" to listOf("corrupt-string", mapOf("name" to "Missing Url")),
                        ),
                    )
                )
            },
        )
        assertTrue(corruptChunksState is LiveSportsUiState.Error)
        assertEquals(lastGood, (corruptChunksState as LiveSportsUiState.Error).cachedChannels)
        assertFalse(cacheWriteCalled)

        // Mixed chunk: 1 corrupt chunk + 1 valid chunk still loads valid channels
        val mixedState = LiveSportsLoadLogic.executeBoundedLoad(
            cachedChannelsProvider = { lastGood },
            onCacheUpdated = { cacheWriteCalled = true },
            fetchConfig = {
                LiveSportsLoadLogic.parseConfigMeta(
                    exists = true,
                    raw = mapOf("chunksCount" to 2L, "channelCount" to 2L),
                )
            },
            fetchChunks = {
                listOf(
                    LiveSportsLoadLogic.ChunkDocPayload("chunk_0", mapOf("chunkIndex" to 0L, "channels" to "not-json")),
                    LiveSportsLoadLogic.ChunkDocPayload(
                        "chunk_1",
                        mapOf(
                            "chunkIndex" to 1L,
                            "channels" to listOf(
                                mapOf("id" to "v1", "name" to "Valid Live", "streamUrl" to "https://example.invalid/v1.m3u8")
                            ),
                        ),
                    ),
                )
            },
        )
        assertTrue(mixedState is LiveSportsUiState.Success)
        assertEquals(listOf("Valid Live"), (mixedState as LiveSportsUiState.Success).channels.map { it.name })
        assertTrue(cacheWriteCalled)
    }

    @Test
    fun hangingLoadTimesOutAt15SecondsAndPreservesCachedFallback() = runTest {
        val lastGood = listOf(
            LiveSportsChannel("c1", "Cached Live", "", "Sports", "https://example.invalid/cached.m3u8")
        )
        var cacheWriteCalled = false

        val state = LiveSportsLoadLogic.executeBoundedLoad(
            timeoutMs = LiveSportsLoadLogic.LOAD_TIMEOUT_MS,
            databaseId = "test-db",
            cachedChannelsProvider = { lastGood },
            onCacheUpdated = { cacheWriteCalled = true },
            fetchConfig = {
                delay(LiveSportsLoadLogic.LOAD_TIMEOUT_MS + 5_000L)
                LiveSportsLoadLogic.ConfigMeta(exists = true, chunksCount = 1, channelCount = 1)
            },
            fetchChunks = { emptyList() },
        )

        assertTrue(state is LiveSportsUiState.Error)
        val err = state as LiveSportsUiState.Error
        assertTrue("Expected [TIMEOUT] in ${err.message}", err.message.contains("TIMEOUT"))
        assertEquals(lastGood, err.cachedChannels)
        assertFalse(cacheWriteCalled)
    }

    @Test
    fun firestoreExceptionSurfacesCodeAndPreservesCache() = runTest {
        val lastGood = listOf(
            LiveSportsChannel("c1", "Cached Live", "", "Sports", "https://example.invalid/cached.m3u8")
        )
        var cacheWriteCalled = false

        val state = LiveSportsLoadLogic.executeBoundedLoad(
            databaseId = "test-db",
            cachedChannelsProvider = { lastGood },
            onCacheUpdated = { cacheWriteCalled = true },
            fetchConfig = {
                LiveSportsLoadLogic.ConfigMeta(exists = true, chunksCount = 1, channelCount = 1)
            },
            fetchChunks = {
                throw FirebaseFirestoreException(
                    "Offline or unavailable",
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                )
            },
        )

        assertTrue(state is LiveSportsUiState.Error)
        val err = state as LiveSportsUiState.Error
        assertTrue(err.message.contains("UNAVAILABLE"))
        assertEquals(lastGood, err.cachedChannels)
        assertFalse(cacheWriteCalled)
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
