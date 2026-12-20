package com.example.ui.player

import android.annotation.SuppressLint
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.cinetra.shared.util.UrlValidator
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class WebViewSecurityProfile {
    VIDRIFT_PLAYER,
    STREAMRIP_RESOLVER,
}

sealed interface NavigationDecision {
    data object Allow : NavigationDecision
    data object TriggerAppExit : NavigationDecision
    data class Block(val reason: String, val isEmbeddingBlocked: Boolean = false) : NavigationDecision
}

/**
 * Reusable WebView security, ad/pop-up filtering, redirect-loop guard, and lifecycle manager
 * shared across VidRift streaming and StreamRip interactive download resolution.
 */
class SmartWebViewSecurityManager(
    private val profile: WebViewSecurityProfile,
    initialUrl: String,
) {
    private val initialHost: String = extractHost(initialUrl)
    private val initialRegistrableDomain: String = registrableDomain(initialHost)
    private val redirectTimestampsMs = ArrayDeque<Long>()
    private val blockedHostCounts = ConcurrentHashMap<String, Int>()

    @Volatile
    var blockedCount: Int = 0
        private set

    @SuppressLint("SetJavaScriptEnabled")
    fun configureWebView(
        webView: WebView,
        requireJavaScript: Boolean,
        allowMediaAutoplay: Boolean,
    ) {
        webView.settings.apply {
            javaScriptEnabled = requireJavaScript
            domStorageEnabled = requireJavaScript
            mediaPlaybackRequiresUserGesture = !allowMediaAutoplay
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            // Setting supportMultipleWindows=true with WebChromeClient.onCreateWindow returning false
            // traps window.open() and target="_blank" popups cleanly without hijacking the main WebView.
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
        }
        runCatching {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        }
    }

    fun evaluateNavigation(
        url: String,
        currentPageHost: String?,
        isMainFrame: Boolean,
        hasUserGesture: Boolean,
        isRedirect: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): NavigationDecision {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return NavigationDecision.Block("Empty navigation target")

        if (profile == WebViewSecurityProfile.VIDRIFT_PLAYER && trimmed.startsWith("cinetra://exit")) {
            return NavigationDecision.TriggerAppExit
        }

        val parsed = runCatching { URI(trimmed) }.getOrNull()
            ?: return NavigationDecision.Block("Malformed navigation URL")
        val scheme = parsed.scheme?.lowercase(Locale.US).orEmpty()

        // Allow internal local host HTML wrapper URL only for VidRift iframe host
        if (profile == WebViewSecurityProfile.VIDRIFT_PLAYER &&
            trimmed.startsWith(LOCAL_WRAPPER_ORIGIN)
        ) {
            return NavigationDecision.Allow
        }

        // Strict scheme enforcement: block external intents, javascript:, file:, content:, market:, etc.
        if (scheme != "https") {
            recordBlocked(parsed.host.orEmpty().ifBlank { scheme })
            return NavigationDecision.Block("Blocked non-HTTPS or external scheme ($scheme)")
        }

        val targetHost = parsed.host?.lowercase(Locale.US).orEmpty()
        if (targetHost.isBlank()) {
            return NavigationDecision.Block("Missing host in HTTPS URL")
        }

        // Block known ad/popunder/tracker domains regardless of frame or gesture
        if (isBlockedAdOrPopupUrl(trimmed, targetHost, profile)) {
            recordBlocked(targetHost)
            return NavigationDecision.Block("Blocked advertising or pop-up domain: $targetHost")
        }

        // Protect against redirect loops
        if (isRedirect && !hasUserGesture && isRedirectLoop(nowMs)) {
            recordBlocked(targetHost)
            return NavigationDecision.Block("Blocked rapid redirect loop ($targetHost)")
        }

        return when (profile) {
            WebViewSecurityProfile.VIDRIFT_PLAYER -> {
                if (isMainFrame) {
                    val allowedMain = isSameSiteOrSubdomain(targetHost, initialRegistrableDomain) ||
                        targetHost == LOCAL_WRAPPER_HOST
                    if (!allowedMain) {
                        recordBlocked(targetHost)
                        NavigationDecision.Block("Blocked unexpected top-level redirect to $targetHost")
                    } else {
                        NavigationDecision.Allow
                    }
                } else {
                    // Sub-frames inside VidRift host video mirrors/sources; ad domains were already filtered above.
                    NavigationDecision.Allow
                }
            }

            WebViewSecurityProfile.STREAMRIP_RESOLVER -> {
                val activeDomain = registrableDomain(currentPageHost.orEmpty().ifBlank { initialHost })
                val isSameDomain = isSameSiteOrSubdomain(targetHost, initialRegistrableDomain) ||
                    isSameSiteOrSubdomain(targetHost, activeDomain)
                val isMediaOrCdn = isEssentialMediaOrCdnUrl(trimmed, targetHost)
                if (!isMainFrame && !isSameDomain && !isMediaOrCdn) {
                    // Prevent hidden cross-origin ad subframes on StreamRip
                    recordBlocked(targetHost)
                    NavigationDecision.Block("Blocked third-party subframe on resolver: $targetHost")
                } else if (isMainFrame && !isSameDomain && !hasUserGesture && !isMediaOrCdn) {
                    // Prevent automatic non-gesture redirect away from StreamRip to third-party pages
                    recordBlocked(targetHost)
                    NavigationDecision.Block("Blocked automatic cross-domain redirect to $targetHost")
                } else {
                    NavigationDecision.Allow
                }
            }
        }
    }

    fun shouldBlockResourceRequest(request: WebResourceRequest?): WebResourceResponse? {
        val uri = request?.url ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme == "http" && request.isForMainFrame) return null
        if (scheme != "http" && scheme != "https") return null

        val url = uri.toString()
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (host.isBlank()) return null

        if (isBlockedAdOrPopupUrl(url, host, profile)) {
            recordBlocked(host)
            return emptyBlockedResponse()
        }
        return null
    }

    fun handlePermissionRequest(request: PermissionRequest?) {
        if (request == null) return
        val originHost = request.origin?.host?.lowercase(Locale.US).orEmpty()
        val resources = request.resources ?: emptyArray()
        val safeMediaResources = resources.filter { res ->
            res == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
        }.toTypedArray()

        if (profile == WebViewSecurityProfile.VIDRIFT_PLAYER &&
            safeMediaResources.isNotEmpty() &&
            isSameSiteOrSubdomain(originHost, initialRegistrableDomain)
        ) {
            request.grant(safeMediaResources)
        } else {
            // Deny camera, microphone, MIDI, or deceptive site permissions
            request.deny()
        }
    }

    fun injectSafeHardeningShim(webView: WebView?) {
        webView ?: return
        runCatching {
            webView.evaluateJavascript(SAFE_SHIM_JS, null)
        }
    }

    fun isSameEmbedOrigin(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = extractHost(url)
        if (host.isBlank() || initialHost.isBlank()) return false
        return host == initialHost || isSameSiteOrSubdomain(host, initialRegistrableDomain)
    }

    fun isCriticalEmbedNavigation(request: WebResourceRequest?): Boolean {
        val reqUrl = request?.url?.toString().orEmpty()
        val accept = request?.requestHeaders?.get("Accept")
        return isCriticalEmbedRequest(
            url = reqUrl,
            isMainFrame = request?.isForMainFrame == true,
            acceptHeader = accept,
        )
    }

    fun isCriticalEmbedRequest(
        url: String?,
        isMainFrame: Boolean,
        acceptHeader: String? = null,
    ): Boolean {
        if (isMainFrame) return true
        if (url.isNullOrBlank() || !isSameEmbedOrigin(url)) return false
        val cleanPath = runCatching { URI(url).path.orEmpty().lowercase(Locale.US) }
            .getOrDefault(url.substringBefore('?').substringBefore('#').lowercase(Locale.US))
        if (NON_CRITICAL_ASSET_EXTENSIONS.any { cleanPath.endsWith(it) }) {
            return false
        }
        val acceptsHtml = acceptHeader?.lowercase(Locale.US)?.contains("text/html") == true
        return cleanPath.startsWith("/embed") || acceptsHtml
    }

    fun isEmbeddingRestrictionConsoleMessage(message: String?): Boolean {
        val m = message.orEmpty().lowercase(Locale.US)
        return m.contains("x-frame-options") ||
            m.contains("frame-ancestors") ||
            m.contains("refused to display") ||
            m.contains("refused to frame")
    }

    fun mapWebErrorToMessage(error: WebResourceError?): String {
        val code = error?.errorCode ?: WebViewClient.ERROR_UNKNOWN
        val desc = error?.description?.toString().orEmpty()
        return mapWebErrorCodeToMessage(code, desc)
    }

    private fun isRedirectLoop(nowMs: Long): Boolean {
        synchronized(redirectTimestampsMs) {
            while (redirectTimestampsMs.isNotEmpty() && nowMs - redirectTimestampsMs.first() > REDIRECT_WINDOW_MS) {
                redirectTimestampsMs.removeFirst()
            }
            redirectTimestampsMs.addLast(nowMs)
            return redirectTimestampsMs.size > MAX_RAPID_REDIRECTS
        }
    }

    private fun recordBlocked(host: String) {
        blockedCount++
        val key = host.ifBlank { "unknown" }
        blockedHostCounts[key] = (blockedHostCounts[key] ?: 0) + 1
        runCatching { Log.d(TAG, "[$profile] Blocked request #$blockedCount ($key)") }
    }

    private fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "No Content",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(ByteArray(0)),
        )

    companion object {
        private const val TAG = "SmartWebViewSec"
        const val LOCAL_WRAPPER_HOST = "app.cinetra.local"
        const val LOCAL_WRAPPER_ORIGIN = "https://$LOCAL_WRAPPER_HOST/"
        private const val REDIRECT_WINDOW_MS = 4_000L
        private const val MAX_RAPID_REDIRECTS = 5

        /**
         * Minimal runtime shim: blocks deceptive Notification.requestPermission prompts and window.open popups
         * without altering player UI elements, iframes, or legitimate click handlers.
         */
        private const val SAFE_SHIM_JS = """
            (function() {
              try {
                window.open = function() { return null; };
                if (window.Notification) {
                  try {
                    Object.defineProperty(window.Notification, 'permission', { get: function() { return 'denied'; } });
                  } catch (_) {}
                  window.Notification.requestPermission = function() {
                    return Promise.resolve('denied');
                  };
                }
              } catch (_) {}
            })();
        """

        private val ESSENTIAL_DOMAINS = setOf(
            "vidrift.net",
            "streamrip.fun",
            "tmdb.org",
            "themoviedb.org",
            "googleapis.com",
            "gstatic.com",
            "googleusercontent.com",
            "googlevideo.com",
            "cloudfront.net",
            "akamaized.net",
            "akamaihd.net",
            "fastly.net",
            "b-cdn.net",
            "bunny.net",
            "jsdelivr.net",
            "unpkg.com",
            "cdnjs.cloudflare.com",
            "challenges.cloudflare.com",
            "hcaptcha.com",
            "recaptcha.net",
            "jwplayer.com",
            "jwpcdn.com",
            "videojs.com",
            "plyr.io",
            "fonts.googleapis.com",
            "fonts.gstatic.com",
        )

        private val ESSENTIAL_MEDIA_EXTENSIONS = listOf(
            ".mp4", ".m4v", ".mkv", ".webm", ".m3u8", ".mpd", ".ts", ".m4s",
            ".aac", ".mp3", ".ogg", ".vtt", ".srt", ".ass", ".ssa",
            ".woff", ".woff2", ".ttf",
        )

        private val NON_CRITICAL_ASSET_EXTENSIONS = listOf(
            ".ico", ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
            ".css", ".map", ".woff", ".woff2", ".ttf", ".json",
        )

        private val AD_AND_POPUP_DOMAINS = setOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "adnxs.com",
            "popads.net",
            "popcash.net",
            "propellerads.com",
            "propellerclick.com",
            "acscdn.com",
            "onclkds.com",
            "onclickalgo.com",
            "onclickmax.com",
            "exoclick.com",
            "exosrv.com",
            "trafficjunky.net",
            "juicyads.com",
            "hilltopads.net",
            "adsterra.com",
            "adsterratools.com",
            "highrevenuegate.com",
            "effectivegatecpm.com",
            "profitablecpmrate.com",
            "profitableratecpm.com",
            "monetag.com",
            "alwingulla.com",
            "thaudray.com",
            "o333o.com",
            "pushame.com",
            "pushance.com",
            "pushwhy.com",
            "richpush.co",
            "mgid.com",
            "taboola.com",
            "outbrain.com",
            "revcontent.com",
            "adcolony.com",
            "applovin.com",
            "vungle.com",
            "unityads.unity3d.com",
            "chartboost.com",
            "mc.yandex.ru",
            "histats.com",
            "amung.us",
            "statcounter.com",
            "quantserve.com",
            "scorecardresearch.com",
            "criteo.com",
            "criteo.net",
            "rubiconproject.com",
            "pubmatic.com",
            "openx.net",
            "casalemedia.com",
            "sharethrough.com",
            "advertising.com",
            "smartadserver.com",
            "bidswitch.net",
            "tapad.com",
            "adform.net",
            "adroll.com",
            "bet365.com",
            "1xbet.com",
            "mostbet.com",
            "melbet.com",
            "chaturbate.com",
            "stripchat.com",
            "bongacams.com",
            "livejasmin.com",
        )

        private val BLOCKED_SUBDOMAIN_PREFIXES = listOf(
            "ads.",
            "ad.",
            "adserver.",
            "pop.",
            "popup.",
            "popunder.",
            "push.",
            "notify.",
            "tracker.",
            "tracking.",
            "telemetry.",
        )

        private val DECEPTIVE_PATH_FRAGMENTS = listOf(
            "/popunder",
            "/push-notification",
            "sw-check-permissions",
            "serviceworker-push",
        )

        fun isEssentialMediaOrCdnUrl(url: String, host: String): Boolean {
            val lowerHost = host.lowercase(Locale.US)
            if (ESSENTIAL_DOMAINS.any { domain -> lowerHost == domain || lowerHost.endsWith(".$domain") }) {
                return true
            }
            val cleanPath = runCatching { URI(url).path.orEmpty().lowercase(Locale.US) }
                .getOrDefault(url.substringBefore('?').substringBefore('#').lowercase(Locale.US))
            return ESSENTIAL_MEDIA_EXTENSIONS.any { ext -> cleanPath.endsWith(ext) }
        }

        fun isBlockedAdOrPopupUrl(
            url: String,
            host: String = extractHost(url),
            profile: WebViewSecurityProfile = WebViewSecurityProfile.VIDRIFT_PLAYER,
        ): Boolean {
            val lowerHost = host.lowercase(Locale.US)
            if (lowerHost.isBlank()) return false
            // Never block essential streaming, player, captcha, or media asset URLs
            if (isEssentialMediaOrCdnUrl(url, lowerHost)) return false

            if (AD_AND_POPUP_DOMAINS.any { adDomain ->
                    lowerHost == adDomain || lowerHost.endsWith(".$adDomain")
                }
            ) {
                return true
            }

            if (BLOCKED_SUBDOMAIN_PREFIXES.any { prefix -> lowerHost.startsWith(prefix) }) {
                return true
            }

            val lowerUrl = url.lowercase(Locale.US)
            if (DECEPTIVE_PATH_FRAGMENTS.any { frag -> lowerUrl.contains(frag) }) {
                return true
            }

            // Avoid breaking custom stream hosts, only apply stricter analytics keyword check on StreamRip/VidRift
            if (profile == WebViewSecurityProfile.STREAMRIP_RESOLVER &&
                (lowerHost.contains("popads") || lowerHost.contains("popcash") || lowerHost.contains("adclick"))
            ) {
                return true
            }
            return false
        }

        fun extractHost(url: String): String =
            runCatching { URI(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")

        fun registrableDomain(host: String): String {
            val clean = host.lowercase(Locale.US).trimEnd('.')
            if (clean.isBlank()) return ""
            val parts = clean.split('.')
            return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts.last()}" else clean
        }

        fun isSameSiteOrSubdomain(host: String, domainOrHost: String): Boolean {
            if (host.isBlank() || domainOrHost.isBlank()) return false
            val h = host.lowercase(Locale.US)
            val d = domainOrHost.lowercase(Locale.US)
            return h == d || h.endsWith(".$d")
        }

        fun mapWebErrorCodeToMessage(errorCode: Int, description: String): String {
            val descLower = description.lowercase(Locale.US)
            return when {
                errorCode == WebViewClient.ERROR_HOST_LOOKUP ||
                    errorCode == WebViewClient.ERROR_CONNECT ||
                    descLower.contains("err_internet_disconnected") ||
                    descLower.contains("err_name_not_resolved") ->
                    "Unable to reach streaming server. Check your internet connection and tap Retry."

                errorCode == WebViewClient.ERROR_TIMEOUT ||
                    descLower.contains("timed_out") ->
                    "Connection timed out while loading the player. Tap Retry."

                errorCode == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE ->
                    "Secure HTTPS connection failed while loading the stream."

                descLower.contains("blocked") || descLower.contains("x-frame-options") ->
                    "This streaming source restricts embedded playback. Try another source or tap Retry."

                description.isNotBlank() ->
                    "Stream failed to load ($description). Tap Retry."

                else ->
                    "Unable to load streaming source. Tap Retry."
            }
        }

        fun mapHttpErrorToMessage(statusCode: Int): String = when (statusCode) {
            401, 403 ->
                "This streaming source does not allow embedded playback here (HTTP $statusCode) or requires its own supported player."
            404 ->
                "This title or episode stream was not found on the server (HTTP 404)."
            429 ->
                "Too many requests to the streaming server (HTTP 429). Please wait a moment and tap Retry."
            in 500..599 ->
                "Streaming server is temporarily unavailable (HTTP $statusCode). Tap Retry."
            else ->
                "Streaming source returned an error (HTTP $statusCode)."
        }

        private val disposedWebViews: MutableSet<WebView> =
            java.util.Collections.synchronizedSet(
                java.util.Collections.newSetFromMap(java.util.WeakHashMap<WebView, Boolean>())
            )

        fun disposeWebViewSafely(
            webView: WebView?,
            jsInterfaceName: String? = null,
            skipClearHistory: Boolean = false,
        ) {
            webView ?: return
            if (!disposedWebViews.add(webView)) {
                return
            }
            runCatching { webView.stopLoading() }
            if (!jsInterfaceName.isNullOrBlank()) {
                runCatching { webView.removeJavascriptInterface(jsInterfaceName) }
            }
            runCatching { webView.setDownloadListener(null) }
            runCatching { webView.webChromeClient = null }
            runCatching { webView.webViewClient = WebViewClient() }
            runCatching { (webView.parent as? ViewGroup)?.removeView(webView) }
            if (!skipClearHistory) {
                runCatching { webView.clearHistory() }
            }
            runCatching { webView.destroy() }
        }
    }
}
