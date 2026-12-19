package com.cinetra.admin.viewmodel

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.tmdb.TmdbMediaDto
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdminTmdbSearchControllerTest {

    private fun movieDto(
        id: Long,
        title: String,
        releaseDate: String? = "2024-05-01",
    ) = TmdbMediaDto(
        id = id,
        title = title,
        releaseDate = releaseDate,
        mediaType = "movie",
    )

    private fun tvDto(
        id: Long,
        name: String,
        firstAirDate: String? = "2023-01-15",
    ) = TmdbMediaDto(
        id = id,
        name = name,
        firstAirDate = firstAirDate,
        mediaType = "tv",
    )

    @Test
    fun `queries shorter than 2 characters clear results and do not call search`() = runTest {
        val calledQueries = mutableListOf<String>()
        val controller = AdminTmdbSearchController(
            scope = backgroundScope,
            searchCall = { q ->
                calledQueries.add(q)
                Result.success(listOf(movieDto(1L, "Test")))
            },
            debounceMs = 400L,
        )

        controller.onQueryChange("a")
        advanceTimeBy(1_000L)
        runCurrent()

        assertTrue(calledQueries.isEmpty())
        assertTrue(controller.state.value.showMinLengthHint)
        assertFalse(controller.state.value.isLoading)
        assertFalse(controller.state.value.hasSearched)
        assertTrue(controller.state.value.results.isEmpty())

        controller.onQueryChange("   ")
        advanceTimeBy(1_000L)
        runCurrent()

        assertTrue(calledQueries.isEmpty())
        assertFalse(controller.state.value.showMinLengthHint)
        assertTrue(controller.state.value.results.isEmpty())
    }

    @Test
    fun `debounce waits 400ms and only executes latest typed query`() = runTest {
        val calledQueries = mutableListOf<String>()
        val controller = AdminTmdbSearchController(
            scope = backgroundScope,
            searchCall = { q ->
                calledQueries.add(q)
                Result.success(listOf(movieDto(550L, "Fight Club", "1999-10-15")))
            },
            debounceMs = 400L,
        )

        controller.onQueryChange("fi")
        advanceTimeBy(200L)
        controller.onQueryChange("fig")
        advanceTimeBy(200L)
        controller.onQueryChange("fight club")
        advanceTimeBy(399L)
        runCurrent()

        assertTrue(calledQueries.isEmpty())

        advanceTimeBy(1L)
        runCurrent()

        assertEquals(listOf("fight club"), calledQueries)
        assertEquals(1, controller.state.value.results.size)
        assertEquals("Fight Club", controller.state.value.results.first().displayTitle)
        assertFalse(controller.state.value.isLoading)
        assertTrue(controller.state.value.hasSearched)
        assertNull(controller.state.value.error)
    }

    @Test
    fun `bengali query is passed through as typed after trimming`() = runTest {
        val calledQueries = mutableListOf<String>()
        val controller = AdminTmdbSearchController(
            scope = backgroundScope,
            searchCall = { q ->
                calledQueries.add(q)
                Result.success(listOf(movieDto(999L, "পথের পাঁচালী", "1955-08-26")))
            },
            debounceMs = 400L,
        )

        controller.onQueryChange("  পথের পাঁচালী  ")
        advanceTimeBy(400L)
        runCurrent()

        assertEquals(listOf("পথের পাঁচালী"), calledQueries)
        assertEquals("পথের পাঁচালী", controller.state.value.results.first().displayTitle)
    }

    @Test
    fun `in-flight request is cancelled when a newer query arrives and cannot overwrite results`() = runTest {
        val firstRequest = CompletableDeferred<Result<List<TmdbMediaDto>>>()
        val secondRequest = CompletableDeferred<Result<List<TmdbMediaDto>>>()
        val calledQueries = mutableListOf<String>()

        val controller = AdminTmdbSearchController(
            scope = backgroundScope,
            searchCall = { q ->
                calledQueries.add(q)
                if (q == "old") firstRequest.await() else secondRequest.await()
            },
            debounceMs = 400L,
        )

        controller.onQueryChange("old")
        advanceTimeBy(400L)
        runCurrent()
        assertEquals(listOf("old"), calledQueries)
        assertTrue(controller.state.value.isLoading)

        controller.onQueryChange("new")
        advanceTimeBy(400L)
        runCurrent()
        assertEquals(listOf("old", "new"), calledQueries)

        firstRequest.complete(Result.success(listOf(movieDto(1L, "Stale Movie"))))
        runCurrent()
        assertTrue(controller.state.value.isLoading)
        assertTrue(controller.state.value.results.isEmpty())

        secondRequest.complete(Result.success(listOf(movieDto(2L, "Fresh Movie"))))
        runCurrent()
        assertFalse(controller.state.value.isLoading)
        assertEquals(listOf(2L), controller.state.value.results.map { it.id })
    }

    @Test
    fun `network failure sets error state and retry re-executes immediately`() = runTest {
        var attempt = 0
        val controller = AdminTmdbSearchController(
            scope = backgroundScope,
            searchCall = {
                attempt++
                if (attempt == 1) {
                    Result.failure(IOException("Network unavailable"))
                } else {
                    Result.success(listOf(tvDto(1396L, "Breaking Bad", "2008-01-20")))
                }
            },
            debounceMs = 400L,
        )

        controller.onQueryChange("breaking")
        advanceTimeBy(400L)
        runCurrent()

        assertFalse(controller.state.value.isLoading)
        assertTrue(controller.state.value.hasSearched)
        assertEquals("Network unavailable", controller.state.value.error)
        assertTrue(controller.state.value.results.isEmpty())

        controller.retry()
        runCurrent()

        assertEquals(2, attempt)
        assertNull(controller.state.value.error)
        assertFalse(controller.state.value.isLoading)
        assertEquals(listOf("Breaking Bad"), controller.state.value.results.map { it.displayTitle })
    }

    @Test
    fun `clear cancels active search and resets query results and errors`() = runTest {
        val pending = CompletableDeferred<Result<List<TmdbMediaDto>>>()
        val controller = AdminTmdbSearchController(
            scope = backgroundScope,
            searchCall = { pending.await() },
            debounceMs = 400L,
        )

        controller.onQueryChange("avatar")
        advanceTimeBy(400L)
        runCurrent()
        assertTrue(controller.state.value.isLoading)

        controller.clear()
        pending.complete(Result.success(listOf(movieDto(19995L, "Avatar"))))
        runCurrent()

        assertEquals("", controller.state.value.query)
        assertFalse(controller.state.value.isLoading)
        assertFalse(controller.state.value.hasSearched)
        assertNull(controller.state.value.error)
        assertTrue(controller.state.value.results.isEmpty())
    }

    @Test
    fun `movie already-added detection matches by tmdb id or manual title and year`() {
        val existing = listOf(
            Movie(id = "m1", tmdbId = 550L, title = "Fight Club", releaseDate = "1999-10-15"),
            Movie(id = "m2", tmdbId = null, title = "  Dune  ", releaseDate = "2021-10-22"),
        )

        assertTrue(AdminTmdbSearchLogic.isMovieAlreadyAdded(movieDto(550L, "Fight Club (Renamed)", "1999-10-15"), existing))
        assertTrue(AdminTmdbSearchLogic.isMovieAlreadyAdded(movieDto(438631L, "dune", "2021-09-15"), existing))
        assertFalse(AdminTmdbSearchLogic.isMovieAlreadyAdded(movieDto(841L, "Dune", "1984-12-14"), existing))
        assertFalse(AdminTmdbSearchLogic.isMovieAlreadyAdded(movieDto(680L, "Pulp Fiction", "1994-09-10"), existing))
    }

    @Test
    fun `tv already-added detection matches by tmdb id or manual title and year`() {
        val existing = listOf(
            TvSeries(id = "t1", tmdbId = 1396L, title = "Breaking Bad", firstAirDate = "2008-01-20"),
            TvSeries(id = "t2", tmdbId = null, title = "Dark", firstAirDate = "2017-12-01"),
        )

        assertTrue(AdminTmdbSearchLogic.isTvAlreadyAdded(tvDto(1396L, "Breaking Bad", "2008-01-20"), existing))
        assertTrue(AdminTmdbSearchLogic.isTvAlreadyAdded(tvDto(70523L, "dark", "2017-12-01"), existing))
        assertFalse(AdminTmdbSearchLogic.isTvAlreadyAdded(tvDto(1400L, "Dark", "2024-01-01"), existing))
        assertFalse(AdminTmdbSearchLogic.isTvAlreadyAdded(tvDto(1399L, "Game of Thrones", "2011-04-17"), existing))
    }

    @Test
    fun `hanging search times out at 15s and sets error while stopping loading`() = runTest {
        val controller = AdminTmdbSearchController(
            scope = backgroundScope,
            searchCall = {
                kotlinx.coroutines.awaitCancellation()
            },
            debounceMs = 400L,
        )

        controller.onQueryChange("inception")
        advanceTimeBy(400L)
        runCurrent()
        assertTrue(controller.state.value.isLoading)

        advanceTimeBy(15_000L)
        runCurrent()

        assertFalse(controller.state.value.isLoading)
        assertTrue(controller.state.value.hasSearched)
        assertTrue(controller.state.value.error.orEmpty().contains("timed out", ignoreCase = true))
    }
}
