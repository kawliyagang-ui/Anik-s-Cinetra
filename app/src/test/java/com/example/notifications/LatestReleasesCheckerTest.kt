package com.example.notifications

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestReleasesCheckerTest {

    private val today = LocalDate.of(2026, 12, 13)

    private fun movie(id: Long, title: String, date: String) = ReleaseCandidate(
        tmdbId = id,
        mediaType = "movie",
        title = title,
        releaseDate = date,
    )

    private fun tv(id: Long, title: String, date: String) = ReleaseCandidate(
        tmdbId = id,
        mediaType = "tv",
        title = title,
        releaseDate = date,
    )

    @Test
    fun `first successful run seeds silently without posting notifications`() {
        val initial = listOf(
            movie(101, "Alpha", "2026-12-10"),
            tv(202, "Beta Show", "2026-12-01"),
        )
        val eval = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = initial,
            alreadySeenKeys = emptySet(),
            isSeeded = false,
            today = today,
        )
        assertTrue(eval.shouldMarkSeeded)
        assertEquals(2, eval.newToSeedOnly.size)
        assertTrue(eval.toNotifyIndividually.isEmpty())
        assertEquals(0, eval.extraOverflowCount)
        assertTrue("movie_101" in eval.allNextSeenKeys)
        assertTrue("tv_202" in eval.allNextSeenKeys)
    }

    @Test
    fun `subsequent check notifies only genuinely new released entry`() {
        val nextDay = today.plusDays(1)
        val candidates = listOf(
            movie(101, "Alpha", "2026-12-10"),
            movie(102, "Fresh Premiere", "2026-12-14"),
        )
        val eval = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = candidates,
            alreadySeenKeys = setOf("movie_101", "tv_202"),
            isSeeded = true,
            today = nextDay,
        )
        assertFalse(eval.shouldMarkSeeded)
        assertEquals(1, eval.toNotifyIndividually.size)
        assertEquals(102L, eval.toNotifyIndividually.first().tmdbId)
        assertEquals(0, eval.extraOverflowCount)
        assertTrue("movie_102" in eval.allNextSeenKeys)
    }

    @Test
    fun `upcoming title is ignored before release date and notifies once released`() {
        val upcoming = movie(303, "Future Hit", "2026-12-20")

        val beforeRelease = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = listOf(upcoming),
            alreadySeenKeys = setOf("movie_101"),
            isSeeded = true,
            today = LocalDate.of(2026, 12, 19),
        )
        assertTrue(beforeRelease.toNotifyIndividually.isEmpty())
        assertFalse("movie_303" in beforeRelease.allNextSeenKeys)

        val onReleaseDay = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = listOf(upcoming),
            alreadySeenKeys = beforeRelease.allNextSeenKeys,
            isSeeded = true,
            today = LocalDate.of(2026, 12, 20),
        )
        assertEquals(1, onReleaseDay.toNotifyIndividually.size)
        assertEquals(303L, onReleaseDay.toNotifyIndividually.first().tmdbId)
    }

    @Test
    fun `duplicate entries and already seen items never trigger repeat alerts`() {
        val candidates = listOf(
            movie(404, "Dup Movie", "2026-12-12"),
            movie(404, "Dup Movie", "2026-12-12"),
            tv(505, "Already Seen Show", "2026-12-11"),
        )
        val eval = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = candidates,
            alreadySeenKeys = setOf("tv_505"),
            isSeeded = true,
            today = today,
        )
        assertEquals(1, eval.toNotifyIndividually.size)
        assertEquals(404L, eval.toNotifyIndividually.first().tmdbId)

        val rerun = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = candidates,
            alreadySeenKeys = eval.allNextSeenKeys,
            isSeeded = true,
            today = today,
        )
        assertTrue(rerun.toNotifyIndividually.isEmpty())
        assertEquals(0, rerun.extraOverflowCount)
    }

    @Test
    fun `more than three new releases caps individual alerts at three and reports overflow count`() {
        val candidates = (1L..5L).map { movie(it, "Movie $it", "2026-12-12") }
        val eval = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = candidates,
            alreadySeenKeys = setOf("movie_999"),
            isSeeded = true,
            today = today,
            maxIndividual = 3,
        )
        assertEquals(3, eval.toNotifyIndividually.size)
        assertEquals(2, eval.extraOverflowCount)
    }

    @Test
    fun `titles older than latest window are excluded`() {
        val oldMovie = movie(777, "Old Release", "2026-09-01")
        val eval = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = listOf(oldMovie),
            alreadySeenKeys = setOf("movie_101"),
            isSeeded = true,
            today = today,
        )
        assertTrue(eval.toNotifyIndividually.isEmpty())
        assertFalse("movie_777" in eval.allNextSeenKeys)
    }

    @Test
    fun `notification posting respects toggle and runtime permission`() {
        assertTrue(LatestReleasesCheckerLogic.shouldPostLocalNotification(alertsEnabled = true, hasPermission = true))
        assertFalse(LatestReleasesCheckerLogic.shouldPostLocalNotification(alertsEnabled = false, hasPermission = true))
        assertFalse(LatestReleasesCheckerLogic.shouldPostLocalNotification(alertsEnabled = true, hasPermission = false))
    }

    @Test
    fun `notification copy includes Latest Releases source, title, year, and type`() {
        val sample = movie(888, "Skyfall Dawn", "2026-12-12")
        assertEquals("🎬 New in Latest Releases", LatestReleasesCheckerLogic.formatReleaseNotificationTitle(sample))
        assertEquals("Skyfall Dawn (2026) • Movie", LatestReleasesCheckerLogic.formatReleaseNotificationBody(sample))
        val tvSample = tv(889, "Starline", "2026-12-10")
        assertEquals("Starline (2026) • TV Series", LatestReleasesCheckerLogic.formatReleaseNotificationBody(tvSample))
    }
}
