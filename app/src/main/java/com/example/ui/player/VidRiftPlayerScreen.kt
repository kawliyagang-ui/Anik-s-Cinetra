package com.example.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinetra.shared.model.Episode
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.CinetraGlassBackground
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UrlValidator
import kotlinx.coroutines.delay
import org.json.JSONObject

private const val PLAYER_LOAD_TIMEOUT_MS = 20_000L

private class VidRiftJsBridge(
    private val onValidatedExit: () -> Unit,
    private val onValidatedError: (String) -> Unit,
    private val onValidatedReady: () -> Unit,
    private val onValidatedEpisodeSync: (season: Int, episode: Int) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onFrameEvent(event: String?) {
        val kind = event?.trim()?.lowercase().orEmpty()
        mainHandler.post {
            when (kind) {
                "load" -> onValidatedReady()
                "error" -> onValidatedError("Stream failed to initialize in player. Tap Retry.")
            }
        }
    }

    @JavascriptInterface
    fun onPlayerMessage(origin: String?, rawPayload: String?) {
        // Strictly reject messages from any origin other than https://embed.vidrift.net
        if (origin != ProviderUrlBuilder.VIDRIFT_ORIGIN) {
            Log.w("VidRiftBridge", "Ignored message from untrusted origin: $origin")
            return
        }
        val payload = rawPayload?.trim().orEmpty()
        if (payload.isEmpty()) return

        mainHandler.post {
            onValidatedReady()
            try {
                if (payload.startsWith("{")) {
                    val json = JSONObject(payload)
                    val type = json.optString("type").ifBlank {
                        json.optString("event").ifBlank { json.optString("action") }
                    }.lowercase()

                    when {
                        type in listOf("exit", "close", "back", "player_exit", "on_exit") -> {
                            onValidatedExit()
                        }
                        type in listOf("error", "player_error", "source_unavailable", "unavailable") -> {
                            val msg = json.optString("message").ifBlank { "Stream source is currently unavailable." }
                            onValidatedError(msg)
                        }
                        json.has("season") && json.has("episode") -> {
                            val s = json.optInt("season", -1)
                            val e = json.optInt("episode", -1)
                            if (s >= 0 && e > 0) onValidatedEpisodeSync(s, e)
                        }
                    }
                } else {
                    val normalized = payload.lowercase()
                    if (normalized == "exit" || normalized == "close" || normalized == "back") {
                        onValidatedExit()
                    }
                }
            } catch (e: Exception) {
                Log.w("VidRiftBridge", "Malformed player message ignored", e)
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VidRiftPlayerScreen(
    title: String,
    subtitle: String,
    embedUrl: String,
    episodes: List<Episode> = emptyList(),
    currentEpisodeId: String? = null,
    onSelectEpisode: ((Episode) -> Unit)? = null,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent

    var isLoading by remember(embedUrl) { mutableStateOf(true) }
    var errorMessage by remember(embedUrl) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var renderGeneration by remember { mutableIntStateOf(0) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val securityManager = remember(embedUrl) {
        SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.VIDRIFT_PLAYER,
            initialUrl = embedUrl,
        )
    }
    val currentSecurityManager by rememberUpdatedState(securityManager)
    val currentEmbedUrl by rememberUpdatedState(embedUrl)
    val currentEpisodes by rememberUpdatedState(episodes)
    val latestEpisodeId by rememberUpdatedState(currentEpisodeId)
    val latestOnSelectEpisode by rememberUpdatedState(onSelectEpisode)
    val latestOnExit by rememberUpdatedState(onExit)

    // Timeout watchdog so broken/stalled embeds never leave an infinite spinner
    LaunchedEffect(embedUrl, reloadNonce, isLoading, errorMessage) {
        if (isLoading && errorMessage == null) {
            delay(PLAYER_LOAD_TIMEOUT_MS)
            if (isLoading && errorMessage == null) {
                isLoading = false
                errorMessage = "Player timed out while loading the stream. Check your connection and tap Retry."
            }
        }
    }

    // Pause/resume WebView safely with Android lifecycle
    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { webViewRef?.onPause() }
                Lifecycle.Event.ON_RESUME -> runCatching { webViewRef?.onResume() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Apply immersive bars & dynamic landscape/sensor orientation
    DisposableEffect(isLandscapeLocked, customFullscreenView) {
        val activity = context.findActivity()
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, hostView) else null
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation = if (isLandscapeLocked || customFullscreenView != null) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR
        }
        onDispose { }
    }

    // Restore system bars, orientation, and dispose WebView when leaving VidRiftPlayerScreen
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, hostView) else null
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = originalOrientation
            runCatching { customViewCallback?.onCustomViewHidden() }
            customViewCallback = null
            customFullscreenView = null
            SmartWebViewSecurityManager.disposeWebViewSafely(webViewRef)
            webViewRef = null
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                runCatching { customViewCallback?.onCustomViewHidden() }
                customFullscreenView = null
                customViewCallback = null
            }
            webViewRef?.canGoBack() == true -> {
                webViewRef?.goBack()
            }
            else -> onExit()
        }
    }

    if (!UrlValidator.isValidHttpsUrl(embedUrl)) {
        PlayerErrorOverlay(
            title = title,
            message = "Invalid or missing HTTPS stream URL.",
            onRetry = onExit,
            onExit = onExit,
            showRetry = false,
        )
        return
    }

    val isVidRiftEmbed = embedUrl.startsWith(ProviderUrlBuilder.VIDRIFT_ORIGIN)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("vidrift_player_screen"),
    ) {
        key(renderGeneration) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        currentSecurityManager.configureWebView(
                            webView = this,
                            requireJavaScript = true,
                            allowMediaAutoplay = true,
                        )

                        addJavascriptInterface(
                            VidRiftJsBridge(
                                onValidatedExit = { latestOnExit() },
                                onValidatedError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                onValidatedReady = {
                                    isLoading = false
                                },
                                onValidatedEpisodeSync = { s, e ->
                                    val matched = currentEpisodes.firstOrNull {
                                        it.seasonNumber == s && it.episodeNumber == e
                                    }
                                    if (matched != null && matched.id != latestEpisodeId) {
                                        latestOnSelectEpisode?.invoke(matched)
                                    }
                                },
                            ),
                            "CinetraPlayerBridge",
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?,
                            ): Boolean = false

                            override fun onJsAlert(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?,
                            ): Boolean {
                                result?.cancel()
                                return true
                            }

                            override fun onJsConfirm(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?,
                            ): Boolean {
                                result?.cancel()
                                return true
                            }

                            override fun onJsPrompt(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                defaultValue: String?,
                                result: JsPromptResult?,
                            ): Boolean {
                                result?.cancel()
                                return true
                            }

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String?,
                                callback: GeolocationPermissions.Callback?,
                            ) {
                                callback?.invoke(origin, false, false)
                            }

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                currentSecurityManager.handlePermissionRequest(request)
                            }

                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                if (currentSecurityManager.isEmbeddingRestrictionConsoleMessage(consoleMessage?.message())) {
                                    isLoading = false
                                    errorMessage = "This streaming source blocks embedded playback or requires its own supported player."
                                }
                                return super.onConsoleMessage(consoleMessage)
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) return
                                runCatching { customViewCallback?.onCustomViewHidden() }
                                customFullscreenView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                runCatching { customViewCallback?.onCustomViewHidden() }
                                customFullscreenView = null
                                customViewCallback = null
                            }

                            override fun onCloseWindow(window: WebView?) {
                                latestOnExit()
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? = currentSecurityManager.shouldBlockResourceRequest(request)

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                if (url != null && !url.startsWith(SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN)) {
                                    errorMessage = null
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                currentSecurityManager.injectSafeHardeningShim(view)
                                // For local iframe host wrapper, wait for iframe onload / postMessage
                                // instead of hiding loading immediately when local HTML parses.
                                val activeIsVidRift = currentEmbedUrl.startsWith(ProviderUrlBuilder.VIDRIFT_ORIGIN)
                                if (!activeIsVidRift || (url != null && !url.startsWith(SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN))) {
                                    isLoading = false
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                val code = error?.errorCode ?: ERROR_UNKNOWN
                                // Ignore transient aborts (-3) from redirects/blocked subresources
                                if (currentSecurityManager.isCriticalEmbedNavigation(request) && code != -3) {
                                    isLoading = false
                                    errorMessage = currentSecurityManager.mapWebErrorToMessage(error)
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?,
                            ) {
                                val status = errorResponse?.statusCode ?: 200
                                if (currentSecurityManager.isCriticalEmbedNavigation(request) && status >= 400) {
                                    isLoading = false
                                    errorMessage = SmartWebViewSecurityManager.mapHttpErrorToMessage(status)
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString().orEmpty()
                                val decision = currentSecurityManager.evaluateNavigation(
                                    url = target,
                                    currentPageHost = SmartWebViewSecurityManager.extractHost(currentEmbedUrl),
                                    isMainFrame = request?.isForMainFrame == true,
                                    hasUserGesture = request?.hasGesture() == true,
                                    isRedirect = request?.isRedirect == true,
                                )
                                return when (decision) {
                                    NavigationDecision.Allow -> false
                                    NavigationDecision.TriggerAppExit -> {
                                        latestOnExit()
                                        true
                                    }
                                    is NavigationDecision.Block -> {
                                        Log.d("VidRiftPlayer", decision.reason)
                                        true
                                    }
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?,
                            ): Boolean {
                                Log.w("VidRiftPlayer", "WebView render process gone (crashed=${detail?.didCrash()})")
                                SmartWebViewSecurityManager.disposeWebViewSafely(view)
                                if (webViewRef === view) webViewRef = null
                                isLoading = false
                                errorMessage = "Video player encountered a display issue. Tap Retry to reload."
                                return true
                            }
                        }

                        webViewRef = this
                        val initialTag = "$embedUrl#$reloadNonce#$renderGeneration"
                        tag = initialTag
                        if (isVidRiftEmbed) {
                            loadDataWithBaseURL(
                                SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN,
                                buildUnsandboxedEmbedHtml(embedUrl),
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        } else {
                            loadUrl(embedUrl)
                        }
                    }
                },
                update = { webView ->
                    val tagKey = "$embedUrl#$reloadNonce#$renderGeneration"
                    if (webView.tag != tagKey) {
                        webView.tag = tagKey
                        isLoading = true
                        errorMessage = null
                        if (isVidRiftEmbed) {
                            webView.loadDataWithBaseURL(
                                SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN,
                                buildUnsandboxedEmbedHtml(embedUrl),
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        } else {
                            webView.loadUrl(embedUrl)
                        }
                    }
                },
                onRelease = { view ->
                    if (webViewRef === view) webViewRef = null
                    SmartWebViewSecurityManager.disposeWebViewSafely(view)
                },
            )
        }

        // HTML5 Fullscreen custom view host (landscape/fullscreen video expansion)
        customFullscreenView?.let { fsView ->
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
                onRelease = { container ->
                    container.removeAllViews()
                },
            )
        }

        // Compact non-obstructive top header & synced episode switcher
        if (customFullscreenView == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xCC1E0E16), Color(0xCC10080D))
                                )
                            )
                            .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                            .padding(end = 14.dp),
                    ) {
                        IconButton(
                            onClick = onExit,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_exit_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Exit player",
                                tint = Color.White,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB6B6C2),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { isLandscapeLocked = !isLandscapeLocked },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC180B12))
                            .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.55f), CircleShape)
                            .testTag("player_fullscreen_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isLandscapeLocked) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isLandscapeLocked) "Exit landscape fullscreen" else "Landscape fullscreen",
                            tint = Color.White,
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            if (webViewRef == null) {
                                renderGeneration++
                            } else {
                                reloadNonce++
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC180B12))
                            .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.55f), CircleShape)
                            .testTag("player_reload_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload player", tint = Color.White)
                    }
                }

                if (episodes.size > 1 && onSelectEpisode != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(episodes, key = { it.id }) { ep ->
                            val selected = ep.id == currentEpisodeId
                            GlassChip(
                                selected = selected,
                                onClick = { onSelectEpisode(ep) },
                                label = "E${ep.episodeNumber}",
                            )
                        }
                    }
                }
            }
        }

        if (isLoading && errorMessage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xD9140A10))
                        .border(1.dp, hudAccent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                ) {
                    CircularProgressIndicator(color = hudAccent)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Loading Cinetra Player...", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFF5F5F7))
                }
            }
        }

        errorMessage?.let { msg ->
            PlayerErrorOverlay(
                title = title,
                message = msg,
                onRetry = {
                    errorMessage = null
                    isLoading = true
                    if (webViewRef == null) {
                        renderGeneration++
                    } else {
                        reloadNonce++
                    }
                },
                onExit = onExit,
                showRetry = true,
            )
        }
    }
}

@Composable
private fun PlayerErrorOverlay(
    title: String,
    message: String,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    showRetry: Boolean,
) {
    val palette = CinetraTheme.palette
    CinetraGlassBackground(scrimAlpha = 0.35f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(
                modifier = Modifier.widthIn(max = 520.dp),
                accentBorder = true,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Playback Error",
                        tint = palette.accentBright,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(title, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        if (showRetry) {
                            GlassButton(
                                onClick = onRetry,
                                accentGlow = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("player_retry_button"),
                            ) {
                                val fg = if (palette.isDark) Color.White else palette.onAccent
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", color = fg)
                            }
                        }
                        GlassButton(
                            onClick = onExit,
                            accentGlow = false,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_error_exit_button"),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exit", color = palette.textPrimary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Generates an unsandboxed responsive iframe host as required by VidRift,
 * with strict origin checking ("https://embed.vidrift.net") on window.postMessage.
 */
private fun buildUnsandboxedEmbedHtml(embedUrl: String): String {
    val safeUrl = embedUrl
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <style>
            html, body {
              margin: 0;
              padding: 0;
              width: 100%;
              height: 100%;
              background-color: #000000;
              overflow: hidden;
            }
            iframe {
              border: 0;
              width: 100%;
              height: 100%;
              display: block;
              background-color: #000000;
            }
          </style>
        </head>
        <body>
          <iframe
            id="vidrift-player"
            src="$safeUrl"
            allowfullscreen
            webkitallowfullscreen
            mozallowfullscreen
            allow="autoplay; fullscreen; picture-in-picture; encrypted-media; clipboard-write"
            referrerpolicy="origin">
          </iframe>
          <script>
            (function() {
              var TRUSTED_ORIGIN = "${ProviderUrlBuilder.VIDRIFT_ORIGIN}";
              var frame = document.getElementById("vidrift-player");
              if (frame) {
                frame.addEventListener("load", function() {
                  if (window.CinetraPlayerBridge && window.CinetraPlayerBridge.onFrameEvent) {
                    window.CinetraPlayerBridge.onFrameEvent("load");
                  }
                });
                frame.addEventListener("error", function() {
                  if (window.CinetraPlayerBridge && window.CinetraPlayerBridge.onFrameEvent) {
                    window.CinetraPlayerBridge.onFrameEvent("error");
                  }
                });
              }
              window.addEventListener("message", function(event) {
                if (event.origin !== TRUSTED_ORIGIN) {
                  return;
                }
                var payload = typeof event.data === "string" ? event.data : JSON.stringify(event.data || {});
                if (window.CinetraPlayerBridge && window.CinetraPlayerBridge.onPlayerMessage) {
                  window.CinetraPlayerBridge.onPlayerMessage(event.origin, payload);
                }
              });
            })();
          </script>
        </body>
        </html>
    """.trimIndent()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
