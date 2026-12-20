package com.example.ai

import com.cinetra.shared.model.LiveSportsChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiIntegrationLogicTest {

    private fun epochDhaka(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun dailyLimit_resetsAtDhakaMidnight() {
        val beforeMidnight = epochDhaka(2026, Calendar.DECEMBER, 20, 23, 59)
        val afterMidnight = epochDhaka(2026, Calendar.DECEMBER, 21, 0, 1)

        val dateBefore = AiDailyLimitTracker.dhakaDateKey(beforeMidnight)
        val stateAtLimit = AiDailyLimitTracker.evaluate(dateBefore, 30, 30, beforeMidnight)
        assertTrue(stateAtLimit.isReached)
        assertFalse(AiDailyLimitTracker.canConsume(stateAtLimit))
        assertTrue(stateAtLimit.limitMessage().contains("30/30"))
        assertTrue(stateAtLimit.limitMessage().contains("Asia/Dhaka"))

        val resetState = AiDailyLimitTracker.evaluate(dateBefore, 30, 30, afterMidnight)
        assertEquals(0, resetState.used)
        assertEquals(30, resetState.remaining)
        assertTrue(AiDailyLimitTracker.canConsume(resetState))
        val afterOne = AiDailyLimitTracker.recordUse(resetState)
        assertEquals(1, afterOne.used)
    }

    @Test
    fun cachePolicy_honorsTtlAndNormalizedKey() {
        val k1 = AiCachePolicy.buildKey("search_intent", "  Ekta  Bhalo Movie ")
        val k2 = AiCachePolicy.buildKey("search_intent", "ekta bhalo movie")
        assertEquals(k1, k2)

        val entry = AiCacheEntry(value = """{"keywords":"action"}""", savedAtMs = 10_000L, ttlMs = 60_000L)
        assertTrue(AiCachePolicy.isValid(entry, 50_000L))
        assertFalse(AiCachePolicy.isValid(entry, 70_000L))
        assertFalse(AiCachePolicy.isValid(entry, 5_000L))
        assertFalse(AiCachePolicy.isValid(null, 50_000L))
    }

    @Test
    fun payloadSanitizer_stripsStreamUrlsAndTokens() {
        val channels = listOf(
            LiveSportsChannel(
                id = "c1",
                name = "T Sports HD https://secret.example/live.m3u8",
                groupTitle = "Cricket",
                streamUrl = "https://private-stream.example/token=abc123",
            ),
            LiveSportsChannel(
                id = "c2",
                name = "admin link secret token",
                groupTitle = "Hidden",
                streamUrl = "https://should-never-leak.example/stream.mpd",
            ),
        )
        val safe = AiPayloadSanitizer.sanitizeChannels(channels)
        assertEquals(1, safe.size)
        assertEquals("T Sports HD", safe.first().name)
        assertFalse(safe.first().name.contains("https://"))

        val jsonArr = AiPayloadSanitizer.sanitizeChannelJsonArray(channels).toString()
        assertFalse(jsonArr.contains("private-stream"))
        assertFalse(jsonArr.contains("streamUrl"))
        assertFalse(jsonArr.contains("token=abc123"))
    }

    @Test
    fun responseParser_parsesBanglaSummarySearchIntentAndStripsUrls() {
        val summary = AiResponseParser.parseBanglaSummary(
            """{"summaryBn":"এটি একটি দুর্দান্ত অ্যাকশন সিনেমা। https://evil.example/a.m3u8"}"""
        )
        assertTrue(summary.contains("অ্যাকশন"))
        assertFalse(summary.contains("https://"))

        val intent = AiResponseParser.parseSearchIntent(
            """{"keywords":"action movie","mediaType":"movie","genres":["Action"],"language":"en","explanation":"Top action picks"}""",
            fallbackQuery = "ekta bhalo action movie dao",
        )
        assertEquals("action movie", intent.keywords)
        assertEquals("movie", intent.mediaType)
        assertEquals("action movie", AiSearchIntentMapper.buildEffectiveQuery(intent, "fallback"))

        val malformed = AiResponseParser.parseSearchIntent("not-json", fallbackQuery = "batman")
        assertEquals("batman", malformed.keywords)
        assertTrue(AiSearchIntentMapper.shouldFallbackToKeywordSearch(aiEnabled = true, proxyConfigured = false, quotaReached = false))
        assertTrue(AiSearchIntentMapper.shouldFallbackToKeywordSearch(aiEnabled = true, proxyConfigured = true, quotaReached = true))
        assertFalse(AiSearchIntentMapper.shouldFallbackToKeywordSearch(aiEnabled = true, proxyConfigured = true, quotaReached = false))
    }

    @Test
    fun channelMatcher_exactFuzzyAndNoMatchRules() {
        val channels = listOf(
            LiveSportsChannel(id = "1", name = "T Sports HD", groupTitle = "Bangladesh", streamUrl = "https://x/1.m3u8"),
            LiveSportsChannel(id = "2", name = "Star Sports 1 Hindi", groupTitle = "Cricket", streamUrl = "https://x/2.m3u8"),
            LiveSportsChannel(id = "3", name = "Sony Sports Ten 2", groupTitle = "Football", streamUrl = "https://x/3.m3u8"),
        )
        assertEquals("1", AiChannelMatcher.matchConfident("T Sports HD", channels)?.id)
        assertEquals("1", AiChannelMatcher.matchConfident("t sports", channels)?.id)
        assertEquals("2", AiChannelMatcher.matchConfident("Star Sports 1", channels)?.id)
        assertNull(AiChannelMatcher.matchConfident("NonExistent XYZ Channel 999", channels))

        val localCricket = AiChannelMatcher.findSimilarLocal("cricket kon channel e?", channels)
        assertTrue(localCricket.isNotEmpty())
        assertNotNull(localCricket.firstOrNull { it.id == "1" || it.id == "2" })
    }

    @Test
    fun responseParser_parsesChatChannelFinderAndRecommendationsWithoutUrls() {
        val chat = AiResponseParser.parseChat(
            """{"reply":"Try Inception https://bad.example/s.m3u8","suggestedTitles":[{"id":27205,"mediaType":"movie","title":"Inception"}],"suggestedChannels":[{"name":"T Sports HD","group":"Cricket"}]}"""
        )
        assertFalse(chat.reply.contains("https://"))
        assertEquals(1, chat.suggestedTitles.size)
        assertEquals(1, chat.suggestedChannels.size)

        val finder = AiResponseParser.parseChannelFinder(
            """{"reply":"Match is on T Sports","matchedChannels":[{"name":"T Sports HD","group":"Cricket","confidence":"high"}],"note":""}"""
        )
        assertEquals("T Sports HD", finder.matchedChannels.first().name)

        val recs = AiResponseParser.parseRecommendations(
            """{"items":[{"id":1,"mediaType":"movie","title":"Interstellar","reason":"Matches your sci-fi favorites"}]}"""
        )
        assertEquals(1, recs.size)
        assertEquals("Interstellar", recs.first().title)
    }

    @Test
    fun authTokenCoordinator_signsInAnonymouslyOnlyWhenNoUserExists() = kotlinx.coroutines.test.runTest {
        var signedInUser = false
        var signInCalls = 0
        val refreshFlags = mutableListOf<Boolean>()

        val anonToken = AiAuthTokenCoordinator.ensureIdToken(
            hasCurrentUser = { signedInUser },
            signInAnonymously = {
                signInCalls++
                signedInUser = true
                true
            },
            fetchIdToken = { refresh ->
                refreshFlags.add(refresh)
                if (signedInUser) "anon-id-token" else null
            },
        )
        assertEquals("anon-id-token", anonToken)
        assertEquals(1, signInCalls)
        assertEquals(listOf(false), refreshFlags)

        // Existing real user must NEVER trigger anonymous sign-in
        var realSignInCalls = 0
        val realToken = AiAuthTokenCoordinator.ensureIdToken(
            hasCurrentUser = { true },
            signInAnonymously = {
                realSignInCalls++
                true
            },
            fetchIdToken = { "real-user-token" },
        )
        assertEquals("real-user-token", realToken)
        assertEquals(0, realSignInCalls)
    }

    @Test
    fun authTokenCoordinator_refreshesOnExpiredOrBlankAndFailsClosed() = kotlinx.coroutines.test.runTest {
        val attempts = mutableListOf<Boolean>()
        val refreshed = AiAuthTokenCoordinator.ensureIdToken(
            hasCurrentUser = { true },
            signInAnonymously = { false },
            fetchIdToken = { refresh ->
                attempts.add(refresh)
                if (refresh) "fresh-token" else null
            },
        )
        assertEquals("fresh-token", refreshed)
        assertEquals(listOf(false, true), attempts)

        // Anonymous sign-in failure must fail closed (null -> never send token-less request)
        val failed = AiAuthTokenCoordinator.ensureIdToken(
            hasCurrentUser = { false },
            signInAnonymously = { false },
            fetchIdToken = { "should-not-be-called" },
        )
        assertNull(failed)

        assertTrue(AiAuthTokenCoordinator.shouldRetryUnauthorized(401, alreadyRetried = false))
        assertFalse(AiAuthTokenCoordinator.shouldRetryUnauthorized(401, alreadyRetried = true))
        assertFalse(AiAuthTokenCoordinator.shouldRetryUnauthorized(429, alreadyRetried = false))
    }
}
