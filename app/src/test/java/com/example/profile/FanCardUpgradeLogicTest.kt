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
    fun `FanCardTier evaluates boundaries 0 24 25 99 100 299 and 300 deterministically`() {
        assertEquals(FanCardTier.SILVER, FanCardTier.fromWatchedCount(-5))
        assertEquals(FanCardTier.SILVER, FanCardTier.fromWatchedCount(0))
        assertEquals(FanCardTier.SILVER, FanCardTier.fromWatchedCount(24))

        assertEquals(FanCardTier.GOLD, FanCardTier.fromWatchedCount(25))
        assertEquals(FanCardTier.GOLD, FanCardTier.fromWatchedCount(99))

        assertEquals(FanCardTier.PLATINUM, FanCardTier.fromWatchedCount(100))
        assertEquals(FanCardTier.PLATINUM, FanCardTier.fromWatchedCount(299))

        assertEquals(FanCardTier.BLACK, FanCardTier.fromWatchedCount(300))
        assertEquals(FanCardTier.BLACK, FanCardTier.fromWatchedCount(500))
    }

    @Test
    fun `FanCardTierCalculator returns exact remaining count fraction and statusText at all boundaries`() {
        val silver0 = FanCardTierCalculator.evaluate(0)
        assertEquals(FanCardTier.SILVER, silver0.currentTier)
        assertEquals(FanCardTier.GOLD, silver0.nextTier)
        assertEquals(25, silver0.remainingToNext)
        assertEquals(0f, silver0.progressFraction, 0.001f)
        assertEquals("25 more to Gold", silver0.statusText())

        val silver24 = FanCardTierCalculator.evaluate(24)
        assertEquals(FanCardTier.SILVER, silver24.currentTier)
        assertEquals(FanCardTier.GOLD, silver24.nextTier)
        assertEquals(1, silver24.remainingToNext)
        assertEquals(24f / 25f, silver24.progressFraction, 0.001f)
        assertEquals("1 more to Gold", silver24.statusText())

        val gold25 = FanCardTierCalculator.evaluate(25)
        assertEquals(FanCardTier.GOLD, gold25.currentTier)
        assertEquals(FanCardTier.PLATINUM, gold25.nextTier)
        assertEquals(75, gold25.remainingToNext)
        assertEquals(0f, gold25.progressFraction, 0.001f)
        assertEquals("75 more to Platinum", gold25.statusText())

        val gold99 = FanCardTierCalculator.evaluate(99)
        assertEquals(FanCardTier.GOLD, gold99.currentTier)
        assertEquals(FanCardTier.PLATINUM, gold99.nextTier)
        assertEquals(1, gold99.remainingToNext)
        assertEquals(74f / 75f, gold99.progressFraction, 0.001f)
        assertEquals("1 more to Platinum", gold99.statusText())

        val platinum100 = FanCardTierCalculator.evaluate(100)
        assertEquals(FanCardTier.PLATINUM, platinum100.currentTier)
        assertEquals(FanCardTier.BLACK, platinum100.nextTier)
        assertEquals(200, platinum100.remainingToNext)
        assertEquals(0f, platinum100.progressFraction, 0.001f)
        assertEquals("200 more to Black", platinum100.statusText())

        val platinum299 = FanCardTierCalculator.evaluate(299)
        assertEquals(FanCardTier.PLATINUM, platinum299.currentTier)
        assertEquals(FanCardTier.BLACK, platinum299.nextTier)
        assertEquals(1, platinum299.remainingToNext)
        assertEquals(199f / 200f, platinum299.progressFraction, 0.001f)
        assertEquals("1 more to Black", platinum299.statusText())

        val black300 = FanCardTierCalculator.evaluate(300)
        assertEquals(FanCardTier.BLACK, black300.currentTier)
        assertNull(black300.nextTier)
        assertEquals(0, black300.remainingToNext)
        assertEquals(1f, black300.progressFraction, 0.001f)
        assertEquals("Max tier unlocked (300 watched)", black300.statusText())
        assertFalse(black300.statusText().contains("more to"))
    }

    @Test
    fun `WatchedCategoryBreakdown deduplicates movies and TV series across sources and tracks Drama and Anime`() {
        val recentlyViewed = listOf(
            RecentlyViewedEntry(id = "r1", mediaType = "movie", targetId = "m1", title = "Movie 1"),
            RecentlyViewedEntry(id = "r1_dup", mediaType = "movie", targetId = "m1", title = "Movie 1"),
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
