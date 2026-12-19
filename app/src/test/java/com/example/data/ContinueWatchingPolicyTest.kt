package com.example.data

import com.example.data.downloads.DownloadStatus
import com.example.data.downloads.DownloadedMediaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinueWatchingPolicyTest {

    private fun downloadMovie(
        id: String,
        contentId: String,
        tmdbId: Long?,
        title: String,
        posMs: Long,
        durMs: Long,
        watchedAtMs: Long,
    ) = DownloadedMediaEntity(
        id = id,
        mediaType = "movie",
        contentId = contentId,
        tmdbId = tmdbId,
        title = title,
        sourceUrl = "https://example.com/$id.mp4",
        localFilePath = "/tmp/$id.mp4",
        status = DownloadStatus.COMPLETED,
        lastPositionMs = posMs,
        durationMs = durMs,
        lastWatchedAtMs = watchedAtMs,
        updatedAtMs = watchedAtMs,
    )

    private fun downloadEpisode(
        id: String,
        seriesId: String,
        seriesTitle: String,
        season: Int,
        ep: Int,
        posMs: Long,
        durMs: Long,
        watchedAtMs: Long,
    ) = DownloadedMediaEntity(
        id = id,
        mediaType = "episode",
        contentId = "${seriesId}_s${season}_e$ep",
        seriesId = seriesId,
        seriesTitle = seriesTitle,
        seasonNumber = season,
        episodeNumber = ep,
        title = "Ep $ep",
        sourceUrl = "https://example.com/$id.mp4",
        localFilePath = "/tmp/$id.mp4",
        status = DownloadStatus.COMPLETED,
        lastPositionMs = posMs,
        durationMs = durMs,
        lastWatchedAtMs = watchedAtMs,
        updatedAtMs = watchedAtMs,
    )

    @Test
    fun `mergeAndBuild sorts most recent first and keeps embed neutral without fake progress`() {
        val builtIn = downloadMovie(
            id = "dl_1",
            contentId = "tmdb_101",
            tmdbId = 101L,
            title = "Movie One",
            posMs = 30 * 60_000L,
            durMs = 120 * 60_000L,
            watchedAtMs = 1_000L,
        )
        val embed = EmbedWatchHistoryEntry(
            entryKey = "movie:202",
            mediaType = "movie",
            contentId = "tmdb_202",
            tmdbId = 202L,
            title = "Embed Movie",
            embedUrl = "https://embed.vidrift.net/embed/movie/202",
            lastWatchedAtMs = 2_000L,
        )

        val result = ContinueWatchingPolicy.mergeAndBuild(
            downloads = listOf(builtIn),
            embedHistory = listOf(embed),
        )

        assertEquals(2, result.size)
        assertEquals("Embed Movie", result[0].title)
        assertEquals(ContinueWatchingKind.EMBED_PLAYER, result[0].kind)
        assertEquals(0f, result[0].progressFraction, 0.0001f)
        assertEquals(0L, result[0].positionMs)
        assertEquals(0L, result[0].durationMs)
        assertNull(result[0].remainingLabel)

        assertEquals("Movie One", result[1].title)
        assertEquals(ContinueWatchingKind.BUILT_IN_PLAYER, result[1].kind)
        assertEquals(0.25f, result[1].progressFraction, 0.01f)
        assertEquals("1h 30m left", result[1].remainingLabel)
    }

    @Test
    fun `mergeAndBuild drops completed titles using 95 percent and final 30 second rules`() {
        val pctCompleted = downloadMovie(
            id = "dl_pct",
            contentId = "tmdb_1",
            tmdbId = 1L,
            title = "Almost Done Pct",
            posMs = 95_000L,
            durMs = 100_000L,
            watchedAtMs = 5_000L,
        )
        val last30sCompleted = downloadMovie(
            id = "dl_30s",
            contentId = "tmdb_2",
            tmdbId = 2L,
            title = "Almost Done 30s",
            posMs = 575_000L,
            durMs = 600_000L, // 25s remaining
            watchedAtMs = 6_000L,
        )
        val tooEarly = downloadMovie(
            id = "dl_early",
            contentId = "tmdb_3",
            tmdbId = 3L,
            title = "Just Started",
            posMs = 4_000L, // <= 5s
            durMs = 600_000L,
            watchedAtMs = 7_000L,
        )
        val active = downloadMovie(
            id = "dl_active",
            contentId = "tmdb_4",
            tmdbId = 4L,
            title = "In Progress",
            posMs = 120_000L,
            durMs = 600_000L,
            watchedAtMs = 4_000L,
        )

        val result = ContinueWatchingPolicy.mergeAndBuild(
            downloads = listOf(pctCompleted, last30sCompleted, tooEarly, active),
            embedHistory = emptyList(),
        )

        assertEquals(1, result.size)
        assertEquals("In Progress", result[0].title)
    }

    @Test
    fun `mergeAndBuild deduplicates same movie and prefers most recent or built-in tie break`() {
        val builtIn = downloadMovie(
            id = "dl_550",
            contentId = "tmdb_550",
            tmdbId = 550L,
            title = "Fight Club",
            posMs = 20 * 60_000L,
            durMs = 120 * 60_000L,
            watchedAtMs = 5_000L,
        )
        val embedOlder = EmbedWatchHistoryEntry(
            entryKey = "movie:550",
            mediaType = "movie",
            contentId = "tmdb_550",
            tmdbId = 550L,
            title = "Fight Club",
            embedUrl = "https://embed.vidrift.net/embed/movie/550",
            lastWatchedAtMs = 3_000L,
        )
        val result1 = ContinueWatchingPolicy.mergeAndBuild(listOf(builtIn), listOf(embedOlder))
        assertEquals(1, result1.size)
        assertEquals(ContinueWatchingKind.BUILT_IN_PLAYER, result1[0].kind)

        val embedTie = embedOlder.copy(lastWatchedAtMs = 5_000L)
        val resultTie = ContinueWatchingPolicy.mergeAndBuild(listOf(builtIn), listOf(embedTie))
        assertEquals(1, resultTie.size)
        assertEquals(ContinueWatchingKind.BUILT_IN_PLAYER, resultTie[0].kind)

        val embedNewer = embedOlder.copy(lastWatchedAtMs = 8_000L)
        val resultNewer = ContinueWatchingPolicy.mergeAndBuild(listOf(builtIn), listOf(embedNewer))
        assertEquals(1, resultNewer.size)
        assertEquals(ContinueWatchingKind.EMBED_PLAYER, resultNewer[0].kind)
    }

    @Test
    fun `mergeAndBuild keeps distinct episodes separate and hides dismissed until watched again`() {
        val ep1 = downloadEpisode("e1", "series_a", "Show A", 1, 1, 10 * 60_000L, 40 * 60_000L, 1_000L)
        val ep2 = downloadEpisode("e2", "series_a", "Show A", 1, 2, 5 * 60_000L, 40 * 60_000L, 2_000L)
        val ep1Key = ContinueWatchingPolicy.buildDedupeKey("episode", ep1.contentId, "series_a", null, 1, 1)

        val dismissed = mapOf(ep1Key to 1_500L)
        val filtered = ContinueWatchingPolicy.mergeAndBuild(listOf(ep1, ep2), emptyList(), dismissed)
        assertEquals(1, filtered.size)
        assertEquals("S1 • E2", filtered[0].subtitle)

        // Watching ep1 again after dismissal brings it back
        val ep1Rewatched = ep1.copy(lastWatchedAtMs = 3_000L)
        val restored = ContinueWatchingPolicy.mergeAndBuild(listOf(ep1Rewatched, ep2), emptyList(), dismissed)
        assertEquals(2, restored.size)
        assertEquals("S1 • E1", restored[0].subtitle)
    }

    @Test
    fun `recordEmbedEntry and removeEmbedEntry upsert and delete cleanly`() {
        val e1 = EmbedWatchHistoryEntry("movie:1", "movie", "1", tmdbId = 1L, title = "One", lastWatchedAtMs = 100L)
        val e2 = EmbedWatchHistoryEntry("movie:2", "movie", "2", tmdbId = 2L, title = "Two", lastWatchedAtMs = 200L)
        val list1 = ContinueWatchingPolicy.recordEmbedEntry(listOf(e1), e2)
        assertEquals(listOf("movie:2", "movie:1"), list1.map { it.entryKey })

        val e1Updated = e1.copy(lastWatchedAtMs = 300L)
        val list2 = ContinueWatchingPolicy.recordEmbedEntry(list1, e1Updated)
        assertEquals(listOf("movie:1", "movie:2"), list2.map { it.entryKey })

        val removed = ContinueWatchingPolicy.removeEmbedEntry(list2, "movie:1")
        assertEquals(listOf("movie:2"), removed.map { it.entryKey })
        assertTrue(ContinueWatchingPolicy.removeEmbedEntry(removed, "movie:2").isEmpty())
    }
}
