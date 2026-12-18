package com.example.profile

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.model.TvSeries
import com.example.data.CinetraProfileCodec
import com.example.data.downloads.SeriesWatchHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FanCardUpgradeLogicTest {

    @Test
    fun `FanCardTier evaluates thresholds deterministically for Silver Gold Platinum Black`() {
        assertEquals(FanCardTier.SILVER, FanCardTier.fromWatchedCount(-5))
        assertEquals(FanCardTier.SILVER, FanCardTier.fromWatchedCount(0))
        assertEquals(FanCardTier.SILVER, FanCardTier.fromWatchedCount(9))

        assertEquals(FanCardTier.GOLD, FanCardTier.fromWatchedCount(10))
        assertEquals(FanCardTier.GOLD, FanCardTier.fromWatchedCount(29))

        assertEquals(FanCardTier.PLATINUM, FanCardTier.fromWatchedCount(30))
        assertEquals(FanCardTier.PLATINUM, FanCardTier.fromWatchedCount(74))

        assertEquals(FanCardTier.BLACK, FanCardTier.fromWatchedCount(75))
        assertEquals(FanCardTier.BLACK, FanCardTier.fromWatchedCount(250))
    }

    @Test
    fun `FanCardTierCalculator returns accurate next tier remaining count and fraction`() {
        val silver = FanCardTierCalculator.evaluate(0)
        assertEquals(FanCardTier.SILVER, silver.currentTier)
        assertEquals(FanCardTier.GOLD, silver.nextTier)
        assertEquals(10, silver.remainingToNext)
        assertEquals(0f, silver.progressFraction, 0.001f)

        val goldMid = FanCardTierCalculator.evaluate(20)
        assertEquals(FanCardTier.GOLD, goldMid.currentTier)
        assertEquals(FanCardTier.PLATINUM, goldMid.nextTier)
        assertEquals(10, goldMid.remainingToNext)
        assertEquals(0.5f, goldMid.progressFraction, 0.001f)

        val blackMax = FanCardTierCalculator.evaluate(100)
        assertEquals(FanCardTier.BLACK, blackMax.currentTier)
        assertNull(blackMax.nextTier)
        assertEquals(0, blackMax.remainingToNext)
        assertEquals(1f, blackMax.progressFraction, 0.001f)
    }

    @Test
    fun `WatchedCategoryBreakdown deduplicates TV series across sources and tracks Drama and Anime`() {
        val recentlyViewed = listOf(
            RecentlyViewedEntry(id = "r1", mediaType = "movie", targetId = "m1", title = "Movie 1"),
            RecentlyViewedEntry(id = "r2", mediaType = "movie", targetId = "m2", title = "Movie 2"),
            RecentlyViewedEntry(id = "r3", mediaType = "tv", targetId = "tv1", title = "Show 1"),
        )
        val seriesHistory = listOf(
            SeriesWatchHistoryEntity(
                seriesId = "tv1", // duplicate with r3 -> must not double count
                seriesTitle = "Show 1",
                lastEpisodeId = "ep1",
                lastSeasonNumber = 1,
                lastEpisodeNumber = 2,
                lastEpisodeTitle = "Ep 2",
            ),
            SeriesWatchHistoryEntity(
                seriesId = "tv2",
                seriesTitle = "Anime Show",
                lastEpisodeId = "ep5",
                lastSeasonNumber = 1,
                lastEpisodeNumber = 5,
                lastEpisodeTitle = "Ep 5",
            ),
        )
        val knownMovies = mapOf(
            "m1" to Movie(id = "m1", title = "Movie 1", genres = listOf("Action", "Drama")),
            "m2" to Movie(id = "m2", title = "Movie 2", genres = listOf("Animation"), anilistId = 1001L),
        )
        val knownTv = mapOf(
            "tv1" to TvSeries(id = "tv1", title = "Show 1", genres = listOf("Drama", "Thriller")),
            "tv2" to TvSeries(id = "tv2", title = "Anime Show", genres = listOf("Animation", "Action"), anilistId = 2002L),
        )

        val breakdown = WatchedCategoryBreakdown.compute(
            recentlyViewed = recentlyViewed,
            seriesHistory = seriesHistory,
            knownMovies = knownMovies,
            knownTv = knownTv,
        )

        assertEquals(2, breakdown.movies)
        assertEquals(2, breakdown.series)
        assertEquals(2, breakdown.drama)
        assertEquals(2, breakdown.anime)
        assertEquals(4, breakdown.totalWatched)
    }

    @Test
    fun `FanCardIdFormatter formats CT-ID into grouped triplets`() {
        assertEquals("CT • AB1 • 2CD", FanCardIdFormatter.formatGrouped("CT-AB12CD"))
        assertEquals("CT • XY9 • 8ZW", FanCardIdFormatter.formatGrouped("  ct-xy98zw  "))
        assertEquals("CT • --- • ---", FanCardIdFormatter.formatGrouped(""))
    }

    @Test
    fun `FanCardAvatarCatalog has 16 zero-emoji built-in avatars across all 4 categories`() {
        assertEquals(16, FanCardAvatarCatalog.ALL.size)
        assertEquals(8, FanCardAvatarCatalog.QUICK_ROW.size)
        assertEquals(4, AvatarCategory.entries.size)
        AvatarCategory.entries.forEach { cat ->
            assertEquals(4, FanCardAvatarCatalog.ALL.count { it.category == cat })
        }
        FanCardAvatarCatalog.ALL.forEach { avatar ->
            assertFalse("Avatar label must not contain surrogate pairs/emojis", avatar.label.any { Character.isSurrogate(it) })
            assertNotNull(FanCardAvatarCatalog.findById(avatar.id))
        }
    }

    @Test
    fun `FanCardColorTheme resolves known keys and falls back to DEEP_RED`() {
        assertEquals(FanCardColorTheme.DEEP_RED, FanCardColorTheme.fromKey("deep_red"))
        assertEquals(FanCardColorTheme.ROYAL_BLUE, FanCardColorTheme.fromKey("ROYAL_BLUE"))
        assertEquals(FanCardColorTheme.EMERALD, FanCardColorTheme.fromKey("emerald"))
        assertEquals(FanCardColorTheme.GRAPHITE, FanCardColorTheme.fromKey("graphite"))
        assertEquals(FanCardColorTheme.DEEP_RED, FanCardColorTheme.fromKey("unknown_theme"))
        assertEquals(FanCardColorTheme.DEEP_RED, FanCardColorTheme.fromKey(null))
    }

    @Test
    fun `CinetraProfileCodec caps devices at 4`() {
        assertEquals(4, CinetraProfileCodec.MAX_DEVICES)
    }
}
