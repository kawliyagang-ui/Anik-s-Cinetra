package com.cinetra.shared.util

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.OttPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReleaseEligibilityAndOttTest {

    private val fixedToday = LocalDate.of(2026, 5, 15)

    @Test
    fun `unreleased, blank, and malformed dates are rejected by ReleaseEligibilityGate`() {
        assertFalse(ReleaseEligibilityGate.isReleased("2026-09-11", fixedToday))
        assertFalse(ReleaseEligibilityGate.isReleased("2027-01-01", fixedToday))
        assertFalse(ReleaseEligibilityGate.isReleased("", fixedToday))
        assertFalse(ReleaseEligibilityGate.isReleased("   ", fixedToday))
        assertFalse(ReleaseEligibilityGate.isReleased(null, fixedToday))
        assertFalse(ReleaseEligibilityGate.isReleased("2026", fixedToday))
        assertFalse(ReleaseEligibilityGate.isReleased("TBA", fixedToday))
    }

    @Test
    fun `released dates on or before today pass ReleaseEligibilityGate`() {
        assertTrue(ReleaseEligibilityGate.isReleased("2026-05-15", fixedToday))
        assertTrue(ReleaseEligibilityGate.isReleased("2025-12-20", fixedToday))
        assertTrue(ReleaseEligibilityGate.isReleased("1999-10-15T00:00:00Z", fixedToday))
    }

    @Test
    fun `admin-featured unreleased movie and upcoming TMDB overlap are blocked from Hero`() {
        val adminFeaturedUnreleased = Movie(
            id = "admin_clayface",
            tmdbId = 1391046L,
            title = "Clayface",
            releaseDate = "2026-09-11",
            backdropUrl = "https://image.tmdb.org/t/p/w780/clayface.jpg",
            featured = true,
            published = true,
        )
        val adminFeaturedBlankDate = Movie(
            id = "admin_tba",
            title = "TBA Featured",
            releaseDate = "",
            backdropUrl = "https://image.tmdb.org/t/p/w780/tba.jpg",
            featured = true,
            published = true,
        )
        val tmdbUpcomingOverlap = Movie(
            id = "tmdb_999",
            tmdbId = 999L,
            title = "Crossed Upcoming Title",
            releaseDate = "2026-05-14",
            backdropUrl = "https://image.tmdb.org/t/p/w780/up.jpg",
            published = true,
        )
        val eligibleHero = Movie(
            id = "tmdb_550",
            tmdbId = 550L,
            title = "Fight Club",
            releaseDate = "1999-10-15",
            backdropUrl = "https://image.tmdb.org/t/p/w780/fc.jpg",
            featured = true,
            published = true,
        )

        assertFalse(ReleaseEligibilityGate.isHeroEligible(adminFeaturedUnreleased, setOf(1391046L), fixedToday))
        assertFalse(ReleaseEligibilityGate.isHeroEligible(adminFeaturedBlankDate, emptySet(), fixedToday))
        assertFalse(ReleaseEligibilityGate.isHeroEligible(tmdbUpcomingOverlap, setOf(999L), fixedToday))
        assertTrue(ReleaseEligibilityGate.isHeroEligible(eligibleHero, setOf(1391046L, 999L), fixedToday))
        assertTrue(ReleaseEligibilityGate.isUpcoming(adminFeaturedUnreleased.releaseDate, fixedToday))
        assertTrue(ReleaseEligibilityGate.isUpcoming(adminFeaturedBlankDate.releaseDate, fixedToday))
    }

    @Test
    fun `ott platform catalog includes all 9 expected platforms and TMDB provider IDs`() {
        val keys = OttPlatform.all.map { it.key }
        assertEquals(
            listOf("netflix", "prime", "disney", "max", "apple_tv", "hulu", "paramount", "peacock", "crunchyroll"),
            keys,
        )
        assertEquals("8", OttPlatform.NETFLIX.tmdbProviderId)
        assertEquals("9", OttPlatform.PRIME.tmdbProviderId)
        assertEquals("337", OttPlatform.DISNEY.tmdbProviderId)
        assertEquals("1899|384", OttPlatform.MAX.tmdbProviderId)
        assertEquals("350", OttPlatform.APPLE_TV.tmdbProviderId)
        assertEquals("15", OttPlatform.HULU.tmdbProviderId)
        assertEquals("531", OttPlatform.PARAMOUNT.tmdbProviderId)
        assertEquals("386|387", OttPlatform.PEACOCK.tmdbProviderId)
        assertEquals("283", OttPlatform.CRUNCHYROLL.tmdbProviderId)
    }
}
