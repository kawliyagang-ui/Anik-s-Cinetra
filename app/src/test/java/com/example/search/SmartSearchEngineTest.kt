package com.example.search

import com.example.viewmodel.SearchUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmartSearchEngineTest {

    @Test
    fun `debouncer waits 300ms and cancels stale requests`() = runTest {
        val debouncer = SearchDebouncer(debounceMs = 300L)
        val executed = mutableListOf<String>()

        debouncer.submit(this) { _, isLatest ->
            if (isLatest()) executed += "a"
        }
        advanceTimeBy(150L)
        debouncer.submit(this) { _, isLatest ->
            if (isLatest()) executed += "ab"
        }
        advanceTimeBy(150L)
        debouncer.submit(this) { _, isLatest ->
            if (isLatest()) executed += "abc"
        }

        // Not fired yet at 150ms after latest keystroke
        advanceTimeBy(200L)
        runCurrent()
        assertTrue(executed.isEmpty())

        // Fires only the latest query after full debounce window
        advanceTimeBy(150L)
        runCurrent()
        assertEquals(listOf("abc"), executed)
    }

    @Test
    fun `debouncer cancel suppresses pending request and immediate runs right away`() = runTest {
        val debouncer = SearchDebouncer(debounceMs = 300L)
        val executed = mutableListOf<String>()

        debouncer.submit(this) { _, _ -> executed += "pending" }
        advanceTimeBy(100L)
        debouncer.cancel()
        advanceTimeBy(500L)
        runCurrent()
        assertTrue(executed.isEmpty())

        debouncer.submit(this, immediate = true) { _, _ -> executed += "now" }
        runCurrent()
        assertEquals(listOf("now"), executed)
    }

    @Test
    fun `year parser extracts year when combined with text and keeps standalone year`() {
        val withYear = SmartSearchRanker.parseQuery("  Avengers   2019 ")
        assertEquals("Avengers", withYear.textQuery)
        assertEquals(2019, withYear.yearFilter)

        val standaloneYear = SmartSearchRanker.parseQuery("2019")
        assertEquals("2019", standaloneYear.textQuery)
        assertNull(standaloneYear.yearFilter)

        val noYear = SmartSearchRanker.parseQuery("  interstellar  ")
        assertEquals("interstellar", noYear.textQuery)
        assertNull(noYear.yearFilter)
    }

    @Test
    fun `bengali script and romanized bangla queries are detected and boosted`() {
        val bnScript = SmartSearchRanker.parseQuery("পথের পাঁচালী")
        assertTrue(bnScript.isBengaliScript)
        assertTrue(bnScript.isBanglaIntent)

        val romanized = SmartSearchRanker.parseQuery("Bangla thriller")
        assertFalse(romanized.isBengaliScript)
        assertTrue(romanized.isBanglaIntent)

        val bnItem = SearchRankableItem(
            id = "1", tmdbId = 1, mediaType = "movie", title = "Byomkesh", languageCode = "bn", rating = 7.5, popularity = 10.0,
        )
        val enItem = SearchRankableItem(
            id = "2", tmdbId = 2, mediaType = "movie", title = "Byomkesh", languageCode = "en", rating = 7.5, popularity = 10.0,
        )
        assertTrue(SmartSearchRanker.scoreCandidate(bnItem, romanized) > SmartSearchRanker.scoreCandidate(enItem, romanized))
    }

    @Test
    fun `fuzzy ranking prioritizes exact then original then alt then prefix then typo tolerance`() {
        val parsed = SmartSearchRanker.parseQuery("avatar")
        val exact = SearchRankableItem("1", 1, "movie", title = "Avatar", rating = 7.6, popularity = 80.0, hasImage = true)
        val original = SearchRankableItem("2", 2, "movie", title = "Localized Name", originalTitle = "Avatar", rating = 7.6, popularity = 80.0, hasImage = true)
        val alt = SearchRankableItem("3", 3, "movie", title = "Blue World", alternativeTitles = listOf("Avatar"), rating = 7.6, popularity = 80.0, hasImage = true)
        val prefix = SearchRankableItem("4", 4, "movie", title = "Avatar: The Way of Water", rating = 7.6, popularity = 80.0, hasImage = true)
        val contains = SearchRankableItem("5", 5, "movie", title = "The Avatar Chronicles", rating = 7.6, popularity = 80.0, hasImage = true)
        val weak = SearchRankableItem("6", 6, "movie", title = "Unrelated Film", rating = 9.0, popularity = 100.0, hasImage = true)

        val ranked = SmartSearchRanker.filterAndSort(
            items = listOf(weak, contains, prefix, alt, original, exact),
            mediaFilter = SearchMediaFilter.ALL,
            genreFilter = null,
            yearFilter = null,
            sortOption = SearchSortOption.RELEVANCE,
            parsedQuery = parsed,
        )
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), ranked.map { it.id })

        // Typo tolerance: "avngers" matches "Avengers" above unrelated title
        val typoParsed = SmartSearchRanker.parseQuery("avngers")
        val avengers = SearchRankableItem("10", 10, "movie", title = "Avengers", rating = 8.0, popularity = 90.0)
        val other = SearchRankableItem("11", 11, "movie", title = "Inception", rating = 8.0, popularity = 90.0)
        assertTrue(SmartSearchRanker.scoreCandidate(avengers, typoParsed) > SmartSearchRanker.scoreCandidate(other, typoParsed))
    }

    @Test
    fun `spelling suggestion returns closest match for near-miss typos`() {
        val candidates = listOf("Avengers: Endgame", "Interstellar", "Oppenheimer", "Stranger Things")
        assertEquals("Interstellar", SmartSearchRanker.suggestSpelling("interstelar", candidates))
        assertEquals("Avengers: Endgame", SmartSearchRanker.suggestSpelling("avngers", candidates))
        assertNull(SmartSearchRanker.suggestSpelling("xz", candidates))
        assertNull(SmartSearchRanker.suggestSpelling("zzzzqqqq", candidates))
    }

    @Test
    fun `highlight ranges find and merge matched spans case-insensitively`() {
        val ranges = SmartSearchRanker.highlightRanges("Avengers: Endgame", "aveng end")
        assertEquals(2, ranges.size)
        assertEquals("Aveng", "Avengers: Endgame".substring(ranges[0]))
        assertEquals("End", "Avengers: Endgame".substring(ranges[1]))
    }

    @Test
    fun `dedupe keeps unique tmdbId and mediaType pairs`() {
        val movie1 = SearchRankableItem("local_1", 100L, "movie", title = "Dune")
        val movie1Dup = SearchRankableItem("tmdb_100", 100L, "movie", title = "Dune (TMDB)")
        val tv1 = SearchRankableItem("tmdb_tv_100", 100L, "tv", title = "Dune Series")

        val deduped = SmartSearchRanker.dedupeByIdentity(listOf(movie1, movie1Dup, tv1)) { it.dedupeKey }
        assertEquals(2, deduped.size)
        assertEquals(listOf("movie_100", "tv_100"), deduped.map { it.dedupeKey })
    }

    @Test
    fun `filter and sort handles All Movies TV genre year and sort options`() {
        val parsed = SmartSearchRanker.parseQuery("dune")
        val items = listOf(
            SearchRankableItem("m1", 1, "movie", "Dune", year = 2021, rating = 8.0, popularity = 50.0, genres = listOf("Sci-Fi")),
            SearchRankableItem("m2", 2, "movie", "Dune: Part Two", year = 2024, rating = 8.7, popularity = 120.0, genres = listOf("Sci-Fi", "Action")),
            SearchRankableItem("t1", 3, "tv", "Dune: Prophecy", year = 2024, rating = 7.4, popularity = 90.0, genres = listOf("Drama")),
        )

        val moviesOnly = SmartSearchRanker.filterAndSort(items, SearchMediaFilter.MOVIES, null, null, SearchSortOption.RELEVANCE, parsed)
        assertEquals(listOf("m1", "m2"), moviesOnly.map { it.id })

        val tvOnly = SmartSearchRanker.filterAndSort(items, SearchMediaFilter.TV, null, null, SearchSortOption.RELEVANCE, parsed)
        assertEquals(listOf("t1"), tvOnly.map { it.id })

        val actionOnly = SmartSearchRanker.filterAndSort(items, SearchMediaFilter.ALL, "Action", null, SearchSortOption.RELEVANCE, parsed)
        assertEquals(listOf("m2"), actionOnly.map { it.id })

        val byRating = SmartSearchRanker.filterAndSort(items, SearchMediaFilter.ALL, null, null, SearchSortOption.RATING, parsed)
        assertEquals(listOf("m2", "m1", "t1"), byRating.map { it.id })

        val byNewest = SmartSearchRanker.filterAndSort(items, SearchMediaFilter.ALL, null, 2024, SearchSortOption.NEWEST, parsed)
        assertEquals(listOf("m2", "t1"), byNewest.map { it.id })

        val byPopular = SmartSearchRanker.filterAndSort(items, SearchMediaFilter.ALL, null, null, SearchSortOption.POPULAR, parsed)
        assertEquals(listOf("m2", "t1", "m1"), byPopular.map { it.id })
    }

    @Test
    fun `search history policy adds promotes case-insensitively caps at 30 deletes and clears`() {
        var history = emptyList<SearchHistoryItem>()
        for (i in 1..35) {
            history = SearchHistoryPolicy.addOrPromote(history, "Query $i", timestampMs = i.toLong())
        }
        assertEquals(SearchHistoryPolicy.MAX_ITEMS, history.size)
        assertEquals("Query 35", history.first().query)
        assertEquals("Query 6", history.last().query)

        // Repeat with different casing/extra spaces promotes to top without duplicate
        history = SearchHistoryPolicy.addOrPromote(
            history,
            "  query   10 ",
            timestampMs = 100L,
            resultType = "movie",
            resultTitle = "Movie Ten",
            tmdbId = 10L,
        )
        assertEquals(SearchHistoryPolicy.MAX_ITEMS, history.size)
        assertEquals("query 10", history.first().query)
        assertEquals("movie", history.first().resultType)
        assertEquals("Movie Ten", history.first().resultTitle)
        assertEquals(1, history.count { SearchHistoryPolicy.normalizeKey(it.query) == "query 10" })

        // Delete one
        history = SearchHistoryPolicy.deleteOne(history, "QUERY 10")
        assertEquals(SearchHistoryPolicy.MAX_ITEMS - 1, history.size)
        assertTrue(history.none { SearchHistoryPolicy.normalizeKey(it.query) == "query 10" })

        // Clear all
        history = SearchHistoryPolicy.clearAll()
        assertTrue(history.isEmpty())
    }

    @Test
    fun `suggestion cache returns cached hit before ttl and expires after ttl`() {
        var now = 1_000L
        val cache = SearchSuggestionCache<String>(maxEntries = 2, ttlMs = 5_000L, clockMs = { now })

        cache.put("a", "alpha")
        cache.put("b", "beta")
        assertEquals("alpha", cache.get("a"))

        // Evicts least recently used ("b") when exceeding capacity
        cache.put("c", "gamma")
        assertNull(cache.get("b"))
        assertEquals("alpha", cache.get("a"))
        assertEquals("gamma", cache.get("c"))

        // TTL expiry
        now += 6_000L
        assertNull(cache.get("a"))
        assertNull(cache.get("c"))
    }

    @Test
    fun `search ui state defaults cover empty offline error and pagination flags`() {
        val empty = SearchUiState()
        assertEquals("", empty.query)
        assertFalse(empty.isLoading)
        assertFalse(empty.isOffline)
        assertFalse(empty.hasMorePages)
        assertNull(empty.error)
        assertNull(empty.spellingSuggestion)

        val paged = SearchUiState(page = 1, totalPages = 3)
        assertTrue(paged.hasMorePages)

        val offline = SearchUiState(isOffline = true, error = "Offline")
        assertTrue(offline.isOffline)
        assertNotNull(offline.error)
    }
}
