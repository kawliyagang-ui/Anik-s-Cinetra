package com.example.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.cinetra.shared.model.Episode
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.CinetraGlassBackground
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.util.ProviderUrlBuilder
import com.cinetra.shared.util.UrlValidator
import org.json.JSONObject

private class VidRiftJsBridge(
    private val onValidatedExit: () -> Unit,
    private val onValidatedError: (String) -> Unit,
    private val onValidatedEpisodeSync: (season: Int, episode: Int) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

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
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent

    var isLoading by remember(embedUrl) { mutableStateOf(true) }
    var errorMessage by remember(embedUrl) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    // Configure immersive fullscreen playback & restore orientation/bars on exit
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, hostView) else null
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            customViewCallback?.onCustomViewHidden()
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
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
            onRetry = { onExit() },
            onExit = onExit,
            showRetry = false,
        )
        return
    }

    val isVidRiftEmbed = embedUrl.startsWith(ProviderUrlBuilder.VIDRIFT_ORIGIN)
    val wrapperHtml = remember(embedUrl) {
        buildUnsandboxedEmbedHtml(embedUrl)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("vidrift_player_screen"),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        loadsImagesAutomatically = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        allowFileAccess = false
                        allowContentAccess = false
                        setSupportMultipleWindows(false)
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    addJavascriptInterface(
                        VidRiftJsBridge(
                            onValidatedExit = onExit,
                            onValidatedError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            onValidatedEpisodeSync = { s, e ->
                                val matched = episodes.firstOrNull { it.seasonNumber == s && it.episodeNumber == e }
                                if (matched != null && matched.id != currentEpisodeId) {
                                    onSelectEpisode?.invoke(matched)
                                }
                            },
                        ),
                        "CinetraPlayerBridge",
                    )

                    webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) return
                            customViewCallback?.onCustomViewHidden()
                            customFullscreenView = view
                            customViewCallback = callback
                        }

                        override fun onHideCustomView() {
                            customViewCallback?.onCustomViewHidden()
                            customFullscreenView = null
                            customViewCallback = null
                        }

                        override fun onCloseWindow(window: WebView?) {
                            onExit()
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            isLoading = false
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                isLoading = false
                                errorMessage = error?.description?.toString()
                                    ?: "Unable to load streaming source."
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                isLoading = false
                                errorMessage = "Player returned HTTP ${errorResponse?.statusCode}."
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val next = request?.url?.toString().orEmpty()
                            if (next.startsWith("cinetra://exit")) {
                                onExit()
                                return true
                            }
                            return !next.startsWith("https://")
                        }
                    }

                    webViewRef = this
                    if (isVidRiftEmbed) {
                        loadDataWithBaseURL("https://app.cinetra.local/", wrapperHtml, "text/html", "UTF-8", null)
                    } else {
                        loadUrl(embedUrl)
                    }
                }
            },
            update = { webView ->
                val tagKey = "$embedUrl#$reloadNonce"
                if (webView.tag != tagKey) {
                    webView.tag = tagKey
                    isLoading = true
                    errorMessage = null
                    if (isVidRiftEmbed) {
                        webView.loadDataWithBaseURL(
                            "https://app.cinetra.local/",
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
        )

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
            )
        }

        // Compact non-obstructive top header & synced episode switcher
        if (customFullscreenView == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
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
                                .size(44.dp)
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
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            reloadNonce++
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC180B12))
                            .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.55f), CircleShape),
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
                    reloadNonce++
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
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(accentBorder = true) {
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
                                modifier = Modifier.weight(1f),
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
                            modifier = Modifier.weight(1f),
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
