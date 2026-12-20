package com.example.viewmodel

import com.cinetra.shared.tmdb.TmdbDiscoveryQueryBuilder
import com.cinetra.shared.tmdb.TmdbImageUrl
import com.cinetra.shared.util.DailyRotation
import com.cinetra.shared.util.HomeCacheFreshnessPolicy
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFreshnessLogicTest {

    @Test
    fun `latest movies discovery params use 45 day rolling window and vote threshold`() {
        val today = LocalDate.of(2026, 12, 12)
        val params = TmdbDiscoveryQueryBuilder.latestMoviesParams(today)

        assertEquals("2026-10-28", params.primaryReleaseDateGte)
        assertEquals("2026-12-12", params.primaryReleaseDateLte)
        assertEquals("primary_release_date.desc", params.sortBy)
        assertEquals(5, params.voteCountGte)
    }

    @Test
    fun `latest tv discovery primary and fallback params use expected date windows`() {
        val today = LocalDate.of(2026, 12, 12)
        val primary = TmdbDiscoveryQueryBuilder.latestTvPrimaryParams(today)
        val fallback = TmdbDiscoveryQueryBuilder.latestTvFallbackParams(today)

        assertEquals("2026-09-13", primary.firstAirDateGte)
        assertEquals("2026-12-12", primary.firstAirDateLte)
        assertNull(primary.airDateGte)
        assertEquals("first_air_date.desc", primary.sortBy)

        assertEquals("2026-11-28", fallback.airDateGte)
        assertEquals("2026-12-12", fallback.airDateLte)
        assertNull(fallback.firstAirDateGte)
        assertEquals("popularity.desc", fallback.sortBy)
    }

    @Test
    fun `ott provider window params span 540 days ending today`() {
        val today = LocalDate.of(2026, 12, 12)
        val ott = TmdbDiscoveryQueryBuilder.ottProviderWindowParams(today)

        assertEquals(today.minusDays(540).toString(), ott.releaseDateGte)
        assertEquals("2026-12-12", ott.releaseDateLte)
        assertEquals("popularity.desc", ott.sortBy)
    }

    @Test
    fun `ott provider fallback steps try primary windowed, primary all-time, fallback regions, no-region, then unfiltered`() {
        val today = LocalDate.of(2026, 12, 20)
        val steps = TmdbDiscoveryQueryBuilder.ottProviderFallbackSteps(primaryRegion = "us", today = today)

        assertEquals(
            listOf(
                "primary_US_windowed",
                "primary_US_all_time",
                "fallback_GB_all_time",
                "fallback_IN_all_time",
                "global_no_region",
                "global_unfiltered",
            ),
            steps.map { it.label },
        )
        assertEquals("US", steps[0].watchRegion)
        assertEquals(today.minusDays(540).toString(), steps[0].dateGte)
        assertEquals(today.toString(), steps[0].dateLte)
        assertNull(steps[1].dateGte)
        assertEquals("GB", steps[2].watchRegion)
        assertEquals("IN", steps[3].watchRegion)
        assertNull(steps[4].watchRegion)
        assertEquals(today.toString(), steps[4].dateLte)
        assertFalse(steps[4].allowUndated)
        assertNull(steps[5].watchRegion)
        assertNull(steps[5].dateGte)
        assertNull(steps[5].dateLte)
        assertTrue(steps[5].allowUndated)
    }

    @Test
    fun `ott provider fallback steps deduplicate primary region when it matches a fallback region`() {
        val today = LocalDate.of(2026, 12, 20)
        val gbSteps = TmdbDiscoveryQueryBuilder.ottProviderFallbackSteps(primaryRegion = "GB", today = today)
        assertEquals("fallback_US_all_time", gbSteps[2].label)
        assertEquals("fallback_IN_all_time", gbSteps[3].label)

        val blankRegionSteps = TmdbDiscoveryQueryBuilder.ottProviderFallbackSteps(primaryRegion = "   ", today = today)
        assertEquals("fallback_US_all_time", blankRegionSteps[0].label)
        assertEquals("global_unfiltered", blankRegionSteps.last().label)
    }

    @Test
    fun `ott fallback continuation stops once page 1 reaches minimum or page 2 has any result`() {
        assertTrue(TmdbDiscoveryQueryBuilder.shouldContinueOttFallback(currentResultCount = 0, page = 1))
        assertTrue(TmdbDiscoveryQueryBuilder.shouldContinueOttFallback(currentResultCount = 5, page = 1))
        assertFalse(TmdbDiscoveryQueryBuilder.shouldContinueOttFallback(currentResultCount = 6, page = 1))

        assertTrue(TmdbDiscoveryQueryBuilder.shouldContinueOttFallback(currentResultCount = 0, page = 2))
        assertFalse(TmdbDiscoveryQueryBuilder.shouldContinueOttFallback(currentResultCount = 1, page = 2))
    }

    @Test
    fun `ott item eligibility blocks future dates even on unfiltered fallback and controls undated items`() {
        val today = LocalDate.of(2026, 12, 20)
        assertTrue(TmdbDiscoveryQueryBuilder.isOttItemEligible("2026-12-20", today, allowUndated = false))
        assertTrue(TmdbDiscoveryQueryBuilder.isOttItemEligible("2025-01-10", today, allowUndated = false))
        assertFalse(TmdbDiscoveryQueryBuilder.isOttItemEligible("2026-12-21", today, allowUndated = false))
        assertFalse(TmdbDiscoveryQueryBuilder.isOttItemEligible("2026-12-21", today, allowUndated = true))
        assertFalse(TmdbDiscoveryQueryBuilder.isOttItemEligible("", today, allowUndated = false))
        assertTrue(TmdbDiscoveryQueryBuilder.isOttItemEligible("", today, allowUndated = true))
        assertTrue(TmdbDiscoveryQueryBuilder.isOttItemEligible(null, today, allowUndated = true))
    }

    @Test
    fun `daily rotation shuffle is deterministic within a day and changes across days`() {
        val items = (1..20).toList()
        val dec12 = LocalDate.of(2026, 12, 12)
        val dec13 = LocalDate.of(2026, 12, 13)

        val run1 = DailyRotation.shuffleForDate(items, dec12, salt = "hero")
        val run2 = DailyRotation.shuffleForDate(items, dec12, salt = "hero")
        val nextDay = DailyRotation.shuffleForDate(items, dec13, salt = "hero")
        val differentSalt = DailyRotation.shuffleForDate(items, dec12, salt = "popular_movies")

        assertEquals(run1, run2)
        assertEquals(items.toSet(), run1.toSet())
        assertEquals(items.size, run1.size)
        assertFalse(run1.isEmpty())
        assertNotEquals(run1, nextDay)
        assertNotEquals(run1, differentSalt)
    }

    @Test
    fun `daily rotation shuffle never returns empty list for non-empty input`() {
        val singleItem = listOf("Movie A")
        val shuffledSingle = DailyRotation.shuffleForDate(singleItem)
        assertEquals(singleItem, shuffledSingle)

        val multiItems = listOf("Movie A", "Movie B", "Movie C")
        val shuffledMulti = DailyRotation.shuffleForDate(multiItems)
        assertFalse(shuffledMulti.isEmpty())
        assertEquals(multiItems.toSet(), shuffledMulti.toSet())
    }

    @Test
    fun `cache freshness policy expires on ttl or calendar day rollover`() {
        val today = LocalDate.of(2026, 12, 12)
        val tomorrow = LocalDate.of(2026, 12, 13)
        val fetchedAtMs = 1_700_000_000_000L

        assertFalse(
            HomeCacheFreshnessPolicy.isCacheExpired(
                fetchedAtMs = fetchedAtMs,
                fetchedDate = today.toString(),
                nowMs = fetchedAtMs + HomeCacheFreshnessPolicy.MAX_CACHE_AGE_MS - 1_000L,
                todayDate = today.toString(),
            )
        )

        assertTrue(
            HomeCacheFreshnessPolicy.isCacheExpired(
                fetchedAtMs = fetchedAtMs,
                fetchedDate = today.toString(),
                nowMs = fetchedAtMs + HomeCacheFreshnessPolicy.MAX_CACHE_AGE_MS,
                todayDate = today.toString(),
            )
        )

        assertTrue(
            HomeCacheFreshnessPolicy.isCacheExpired(
                fetchedAtMs = fetchedAtMs,
                fetchedDate = today.toString(),
                nowMs = fetchedAtMs + 60_000L,
                todayDate = tomorrow.toString(),
            )
        )

        assertTrue(
            HomeCacheFreshnessPolicy.isCacheExpired(
                fetchedAtMs = 0L,
                fetchedDate = today.toString(),
                nowMs = fetchedAtMs,
                todayDate = today.toString(),
            )
        )

        assertTrue(
            HomeCacheFreshnessPolicy.isCacheExpired(
                fetchedAtMs = fetchedAtMs,
                fetchedDate = "",
                nowMs = fetchedAtMs + 1_000L,
                todayDate = today.toString(),
            )
        )
    }

    @Test
    fun `posterWithFallback prefers poster, falls back to backdrop, or returns empty`() {
        assertEquals(
            "https://image.tmdb.org/t/p/w500/poster.jpg",
            TmdbImageUrl.posterWithFallback("/poster.jpg", "/backdrop.jpg"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w780/backdrop.jpg",
            TmdbImageUrl.posterWithFallback(null, "/backdrop.jpg"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w780/backdrop.jpg",
            TmdbImageUrl.posterWithFallback("   ", "/backdrop.jpg"),
        )
        assertEquals(
            "",
            TmdbImageUrl.posterWithFallback(null, null),
        )
    }
}
