package com.example.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEnhancementsPolicyTest {

    // ---- Tag chip query mapping ----

    @Test
    fun `default quick tags include Trending Bangla and Anime`() {
        val labels = SearchQuickTagsPolicy.DEFAULT_TAGS.map { it.label }
        assertTrue(labels.contains("Trending"))
        assertTrue(labels.contains("Bangla"))
        assertTrue(labels.contains("Anime"))
        assertTrue(SearchQuickTagsPolicy.DEFAULT_TAGS.all { it.effectiveQueryLabel.isNotBlank() })
        assertTrue(SearchQuickTagsPolicy.DEFAULT_TAGS.map { it.id }.distinct().size == SearchQuickTagsPolicy.DEFAULT_TAGS.size)
        assertTrue(SearchQuickTagsPolicy.DEFAULT_TAGS.map { it.testTag }.distinct().size == SearchQuickTagsPolicy.DEFAULT_TAGS.size)
    }

    @Test
    fun `placeholder matches requested copy`() {
        assertEquals("Ki dekhba ajke?", SearchQuickTagsPolicy.SEARCH_PLACEHOLDER)
    }

    @Test
    fun `Bangla and Anime tags map to valid TMDB discover criteria`() {
        val bangla = SearchQuickTagsPolicy.resolveTagById("tag_bangla")
        assertNotNull(bangla)
        assertEquals("bn", bangla!!.chip.languageCode)

        val anime = SearchQuickTagsPolicy.resolveTagById("tag_anime")
        assertNotNull(anime)
        assertEquals(16, anime!!.chip.genreId)

        val trending = SearchQuickTagsPolicy.resolveTagById("tag_trending")
        assertNotNull(trending)
        assertTrue(SearchQuickTagsPolicy.isTrendingChip(trending!!.chip))
        assertFalse(SearchQuickTagsPolicy.isTrendingChip(bangla.chip))
        assertFalse(SearchQuickTagsPolicy.isTrendingChip(null))
    }

    // ---- Voice search result & locale fallback ----

    @Test
    fun `voice search prefers bn-BD initially and falls back to en-US on language error`() {
        assertEquals(VoiceSearchPolicy.LOCALE_BANGLA, VoiceSearchPolicy.resolveInitialLocale())
        assertEquals(VoiceSearchPolicy.LOCALE_ENGLISH, VoiceSearchPolicy.resolveInitialLocale(preferBangla = false))

        assertEquals(
            VoiceSearchPolicy.LOCALE_ENGLISH,
            VoiceSearchPolicy.resolveFallbackLocale(
                failedLocale = VoiceSearchPolicy.LOCALE_BANGLA,
                errorCode = VoiceSearchPolicy.ERROR_LANGUAGE_NOT_SUPPORTED,
            ),
        )
        assertEquals(
            VoiceSearchPolicy.LOCALE_ENGLISH,
            VoiceSearchPolicy.resolveFallbackLocale(
                failedLocale = VoiceSearchPolicy.LOCALE_BANGLA,
                errorCode = VoiceSearchPolicy.ERROR_LANGUAGE_UNAVAILABLE,
            ),
        )
    }

    @Test
    fun `voice search does not loop fallback from en-US or on non-language errors`() {
        assertNull(
            VoiceSearchPolicy.resolveFallbackLocale(
                failedLocale = VoiceSearchPolicy.LOCALE_ENGLISH,
                errorCode = VoiceSearchPolicy.ERROR_LANGUAGE_NOT_SUPPORTED,
            ),
        )
        assertNull(
            VoiceSearchPolicy.resolveFallbackLocale(
                failedLocale = VoiceSearchPolicy.LOCALE_BANGLA,
                errorCode = VoiceSearchPolicy.ERROR_NO_MATCH,
            ),
        )
        assertNull(
            VoiceSearchPolicy.resolveFallbackLocale(
                failedLocale = VoiceSearchPolicy.LOCALE_BANGLA,
                errorCode = VoiceSearchPolicy.ERROR_NETWORK,
            ),
        )
    }

    @Test
    fun `extractBestSpokenQuery trims collapses whitespace and ignores blanks`() {
        assertNull(VoiceSearchPolicy.extractBestSpokenQuery(null))
        assertNull(VoiceSearchPolicy.extractBestSpokenQuery(emptyList()))
        assertNull(VoiceSearchPolicy.extractBestSpokenQuery(listOf("", "   \t  ")))

        assertEquals(
            "Dune Part Two",
            VoiceSearchPolicy.extractBestSpokenQuery(listOf("   ", "  Dune   Part\nTwo  ", "Dune")),
        )
        assertEquals(
            "বাংলা সিনেমা",
            VoiceSearchPolicy.extractBestSpokenQuery(listOf("  বাংলা   সিনেমা  ")),
        )
    }

    @Test
    fun `voice error messages are bilingual and non-blank`() {
        val codes = listOf(
            VoiceSearchPolicy.ERROR_INSUFFICIENT_PERMISSIONS,
            VoiceSearchPolicy.ERROR_NO_MATCH,
            VoiceSearchPolicy.ERROR_SPEECH_TIMEOUT,
            VoiceSearchPolicy.ERROR_NETWORK,
            VoiceSearchPolicy.ERROR_AUDIO,
            VoiceSearchPolicy.ERROR_RECOGNIZER_BUSY,
            VoiceSearchPolicy.ERROR_LANGUAGE_NOT_SUPPORTED,
            VoiceSearchPolicy.ERROR_SERVER,
        )
        codes.forEach { code ->
            val msg = VoiceSearchPolicy.userMessageForError(code)
            assertTrue("Message for code $code should be non-blank", msg.isNotBlank())
            assertTrue("Message for code $code should include bilingual separator '/'", msg.contains("/"))
        }
    }

    // ---- 6-tab bottom-nav routing table ----

    @Test
    fun `bottom navigation has exactly 6 tabs in expected order with unique routes`() {
        val expected = listOf(
            AppNavRoute.HOME,
            AppNavRoute.MOVIES,
            AppNavRoute.TV,
            AppNavRoute.SEARCH,
            AppNavRoute.DOWNLOADS,
            AppNavRoute.SETTINGS,
        )
        assertEquals(6, MainTabRoutingPolicy.orderedTabs.size)
        assertEquals(expected, MainTabRoutingPolicy.orderedTabs)
        assertEquals(6, MainTabRoutingPolicy.orderedTabs.map { it.routeKey }.distinct().size)
        assertEquals(6, MainTabRoutingPolicy.orderedTabs.map { it.testTag }.distinct().size)
    }

    @Test
    fun `every bottom nav tab resolves to its own route and only Downloads shows badge`() {
        MainTabRoutingPolicy.orderedTabs.forEach { tab ->
            assertEquals(tab, MainTabRoutingPolicy.resolveRouteForTap(tab))
            if (tab == AppNavRoute.DOWNLOADS) {
                assertTrue(MainTabRoutingPolicy.shouldShowDownloadsBadge(tab, 1))
                assertFalse(MainTabRoutingPolicy.shouldShowDownloadsBadge(tab, 0))
            } else {
                assertFalse(MainTabRoutingPolicy.shouldShowDownloadsBadge(tab, 5))
            }
        }
        assertEquals(AppNavRoute.HOME, MainTabRoutingPolicy.backTargetFrom(AppNavRoute.SEARCH))
        assertEquals(AppNavRoute.HOME, MainTabRoutingPolicy.backTargetFrom(AppNavRoute.DOWNLOADS))
    }
}
