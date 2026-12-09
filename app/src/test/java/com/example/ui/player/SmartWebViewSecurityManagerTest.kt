package com.example.ui.player

import android.webkit.WebViewClient
import com.cinetra.shared.util.ProviderUrlBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartWebViewSecurityManagerTest {

    @Test
    fun `vidrift profile allows movie and tv episode embed urls and exit trigger`() {
        val movieUrl = ProviderUrlBuilder.buildVidRiftMovieUrl(tmdbId = 550L)!!
        val tvUrl = ProviderUrlBuilder.buildVidRiftTvEpisodeUrl(tmdbId = 1396L, seasonNumber = 3, episodeNumber = 10)!!
        val manager = SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.VIDRIFT_PLAYER,
            initialUrl = movieUrl,
        )

        assertEquals(
            NavigationDecision.Allow,
            manager.evaluateNavigation(
                url = SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN,
                currentPageHost = SmartWebViewSecurityManager.LOCAL_WRAPPER_HOST,
                isMainFrame = true,
                hasUserGesture = false,
                isRedirect = false,
            ),
        )
        assertEquals(
            NavigationDecision.Allow,
            manager.evaluateNavigation(
                url = tvUrl,
                currentPageHost = "embed.vidrift.net",
                isMainFrame = false,
                hasUserGesture = false,
                isRedirect = false,
            ),
        )
        assertEquals(
            NavigationDecision.TriggerAppExit,
            manager.evaluateNavigation(
                url = "cinetra://exit",
                currentPageHost = "embed.vidrift.net",
                isMainFrame = true,
                hasUserGesture = true,
                isRedirect = false,
            ),
        )
    }

    @Test
    fun `blocks external schemes and popunder or ad domains without blocking cdn media`() {
        val embedUrl = ProviderUrlBuilder.buildVidRiftMovieUrl(tmdbId = 603L)!!
        val manager = SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.VIDRIFT_PLAYER,
            initialUrl = embedUrl,
        )

        assertTrue(
            manager.evaluateNavigation(
                url = "intent://open#Intent;scheme=https;end",
                currentPageHost = "embed.vidrift.net",
                isMainFrame = true,
                hasUserGesture = true,
                isRedirect = false,
            ) is NavigationDecision.Block,
        )
        assertTrue(
            manager.evaluateNavigation(
                url = "javascript:alert(1)",
                currentPageHost = "embed.vidrift.net",
                isMainFrame = true,
                hasUserGesture = true,
                isRedirect = false,
            ) is NavigationDecision.Block,
        )
        assertTrue(
            manager.evaluateNavigation(
                url = "https://cdn.popads.net/pop.js",
                currentPageHost = "embed.vidrift.net",
                isMainFrame = false,
                hasUserGesture = false,
                isRedirect = false,
            ) is NavigationDecision.Block,
        )
        assertTrue(
            manager.evaluateNavigation(
                url = "https://malicious.example.org/watch",
                currentPageHost = "embed.vidrift.net",
                isMainFrame = true,
                hasUserGesture = false,
                isRedirect = true,
            ) is NavigationDecision.Block,
        )

        // Essential CDN and media extensions remain allowed
        assertFalse(SmartWebViewSecurityManager.isBlockedAdOrPopupUrl("https://vz-123.b-cdn.net/playlist.m3u8"))
        assertFalse(SmartWebViewSecurityManager.isBlockedAdOrPopupUrl("https://d123.cloudfront.net/video/1080p.mp4"))
        assertFalse(SmartWebViewSecurityManager.isBlockedAdOrPopupUrl("https://rr1---sn.googlevideo.com/videoplayback"))
        assertFalse(SmartWebViewSecurityManager.isBlockedAdOrPopupUrl("https://challenges.cloudflare.com/turnstile/v0/api.js"))
        assertTrue(SmartWebViewSecurityManager.isBlockedAdOrPopupUrl("https://googleads.g.doubleclick.net/pagead/js"))
        assertTrue(SmartWebViewSecurityManager.isBlockedAdOrPopupUrl("https://ads.randomnetwork.net/script.js"))
        assertTrue(SmartWebViewSecurityManager.isBlockedAdOrPopupUrl("https://cdn.example.net/sw-check-permissions.js"))
    }

    @Test
    fun `streamrip profile allows internal navigation and user tapped mirrors while blocking ad redirects`() {
        val startUrl = ProviderUrlBuilder.buildStreamRipTvEpisodeUrl(tmdbId = 1396L, seasonNumber = 1, episodeNumber = 1)!!
        val manager = SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.STREAMRIP_RESOLVER,
            initialUrl = startUrl,
        )

        // Normal StreamRip navigation
        assertEquals(
            NavigationDecision.Allow,
            manager.evaluateNavigation(
                url = "https://streamrip.fun/mirrors/1396",
                currentPageHost = "streamrip.fun",
                isMainFrame = true,
                hasUserGesture = true,
                isRedirect = false,
            ),
        )
        // Automatic non-gesture third-party redirect is blocked
        assertTrue(
            manager.evaluateNavigation(
                url = "https://untrusted-redirect.example.com/offer",
                currentPageHost = "streamrip.fun",
                isMainFrame = true,
                hasUserGesture = false,
                isRedirect = true,
            ) is NavigationDecision.Block,
        )
        // User-tapped legitimate mirror page is allowed (unless on ad blocklist)
        assertEquals(
            NavigationDecision.Allow,
            manager.evaluateNavigation(
                url = "https://mirror-host.example.org/file/movie.mp4",
                currentPageHost = "streamrip.fun",
                isMainFrame = true,
                hasUserGesture = true,
                isRedirect = false,
            ),
        )
        // Hidden third-party ad subframe is blocked
        assertTrue(
            manager.evaluateNavigation(
                url = "https://tracker-frame.example.org/pixel",
                currentPageHost = "streamrip.fun",
                isMainFrame = false,
                hasUserGesture = false,
                isRedirect = false,
            ) is NavigationDecision.Block,
        )
    }

    @Test
    fun `rapid automatic redirect loop is blocked`() {
        val manager = SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.STREAMRIP_RESOLVER,
            initialUrl = "https://streamrip.fun/movie/550",
        )
        var lastDecision: NavigationDecision = NavigationDecision.Allow
        for (i in 1..6) {
            lastDecision = manager.evaluateNavigation(
                url = "https://streamrip.fun/hop/$i",
                currentPageHost = "streamrip.fun",
                isMainFrame = true,
                hasUserGesture = false,
                isRedirect = true,
                nowMs = 1_000L + (i * 100L),
            )
        }
        assertTrue(lastDecision is NavigationDecision.Block)
    }

    @Test
    fun `critical embed request ignores non critical subresource 404s like favicon`() {
        val embedUrl = ProviderUrlBuilder.buildVidRiftMovieUrl(tmdbId = 550L)!!
        val manager = SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.VIDRIFT_PLAYER,
            initialUrl = embedUrl,
        )

        assertTrue(manager.isCriticalEmbedRequest(url = embedUrl, isMainFrame = false))
        assertTrue(manager.isCriticalEmbedRequest(url = "https://any-frame.example/watch", isMainFrame = true))
        assertFalse(manager.isCriticalEmbedRequest(url = "https://embed.vidrift.net/favicon.ico", isMainFrame = false))
        assertFalse(manager.isCriticalEmbedRequest(url = "https://embed.vidrift.net/assets/logo.png", isMainFrame = false))
        assertFalse(manager.isCriticalEmbedRequest(url = "https://embed.vidrift.net/app.css", isMainFrame = false))
    }

    @Test
    fun `maps web errors http embedding errors and console frame restrictions clearly`() {
        val manager = SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.VIDRIFT_PLAYER,
            initialUrl = "https://embed.vidrift.net/embed/movie/550",
        )

        assertTrue(
            SmartWebViewSecurityManager.mapWebErrorCodeToMessage(
                WebViewClient.ERROR_HOST_LOOKUP,
                "net::ERR_NAME_NOT_RESOLVED",
            ).contains("internet connection", ignoreCase = true),
        )
        assertTrue(
            SmartWebViewSecurityManager.mapWebErrorCodeToMessage(
                WebViewClient.ERROR_TIMEOUT,
                "net::ERR_TIMED_OUT",
            ).contains("timed out", ignoreCase = true),
        )
        assertTrue(
            SmartWebViewSecurityManager.mapHttpErrorToMessage(403).contains("embedded playback", ignoreCase = true),
        )
        assertTrue(
            manager.isEmbeddingRestrictionConsoleMessage("Refused to display 'https://embed.vidrift.net/' in a frame because it set 'X-Frame-Options' to 'deny'."),
        )
        assertTrue(
            manager.isEmbeddingRestrictionConsoleMessage("Framing violates Content Security Policy directive: frame-ancestors 'none'."),
        )
    }
}
