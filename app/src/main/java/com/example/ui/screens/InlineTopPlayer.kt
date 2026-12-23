package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.util.ProviderUrlBuilder
import com.example.player.CinetraEngineSink
import com.example.player.CinetraMpvEngine
import com.example.player.DecoderPreference
import com.example.player.SubtitleStyleSettings
import com.example.player.UnifiedTrackInfo
import com.example.ui.player.NavigationDecision
import com.example.ui.player.SmartWebViewSecurityManager
import com.example.ui.player.WebViewSecurityProfile
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay

private const val INLINE_PLAYER_LOG_TAG = "CinetraInlinePlayer"
private const val INLINE_JS_BRIDGE_NAME = "CinetraFrameBridge"
private const val INLINE_PREVIEW_TIMEOUT_MS = 9_000L

private class InlineEmbedFrameBridge(
    private val onReady: () -> Unit,
    private val onError: (InlinePreviewFailureReason) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val released = AtomicBoolean(false)

    @JavascriptInterface
    fun onFrameEvent(event: String?) {
        if (released.get()) return
        val kind = event?.trim()?.lowercase().orEmpty()
        try {
            mainHandler.post {
                if (released.get()) return@post
                when (kind) {
                    "load" -> onReady()
                    "error" -> onError(InlinePreviewFailureReason.LOAD_ERROR)
                }
            }
        } catch (t: Throwable) {
            Log.w(INLINE_PLAYER_LOG_TAG, "JS bridge dispatch failed", t)
        }
    }

    fun release() {
        if (released.compareAndSet(false, true)) {
            runCatching { mainHandler.removeCallbacksAndMessages(null) }
        }
    }
}

internal fun shouldPauseInlinePreview(
    isLifecyclePaused: Boolean,
    pauseForScroll: Boolean,
    isFullscreenActive: Boolean,
    isFallback: Boolean,
): Boolean = isLifecyclePaused || (pauseForScroll && !isFullscreenActive) || isFallback

@Stable
class InlineFullscreenController internal constructor(
    internal val activity: Activity?,
    internal val initialOrientation: Int,
) {
    var customView by mutableStateOf<View?>(null)
        private set

    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    val isFullscreen: Boolean
        get() = customView != null

    fun showCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
        if (view == null) {
            runCatching { callback?.onCustomViewHidden() }
            return
        }
        val previousView = customView
        val previousCallback = customViewCallback
        if (previousView === view) {
            customViewCallback = callback
            return
        }
        if (previousView != null) {
            customView = null
            customViewCallback = null
            runCatching { (previousView.parent as? ViewGroup)?.removeView(previousView) }
            runCatching { previousCallback?.onCustomViewHidden() }
        }
        runCatching { (view.parent as? ViewGroup)?.removeView(view) }
        customView = view
        customViewCallback = callback
    }

    fun hideCustomView(notifyWebKit: Boolean = true) {
        val existing = customView
        val cb = customViewCallback
        if (existing == null && cb == null) return
        customView = null
        customViewCallback = null
        if (existing != null) {
            runCatching { (existing.parent as? ViewGroup)?.removeView(existing) }
        }
        if (notifyWebKit) {
            runCatching { cb?.onCustomViewHidden() }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
fun rememberInlineFullscreenController(): InlineFullscreenController {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val initialOrientation = remember(activity) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    return remember(activity) {
        InlineFullscreenController(
            activity = activity,
            initialOrientation = initialOrientation,
        )
    }
}

@Composable
fun InlineFullscreenOverlay(
    controller: InlineFullscreenController,
    modifier: Modifier = Modifier,
) {
    val hostView = LocalView.current
    val activity = controller.activity
    val activeCustomView = controller.customView

    DisposableEffect(activity, hostView, activeCustomView) {
        val window = activity?.window
        if (window != null) {
            val insetsController = WindowCompat.getInsetsController(window, hostView)
            if (activeCustomView != null) {
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = controller.initialOrientation
            }
        }
        onDispose { }
    }

    DisposableEffect(controller) {
        onDispose {
            controller.hideCustomView(notifyWebKit = true)
            val window = activity?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, hostView)
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = controller.initialOrientation
            }
        }
    }

    if (activeCustomView != null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("inline_fullscreen_overlay"),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { container ->
                    val current = controller.customView
                    if (current != null && current.parent !== container) {
                        container.removeAllViews()
                        runCatching { (current.parent as? ViewGroup)?.removeView(current) }
                        container.addView(
                            current,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    } else if (current == null && container.childCount > 0) {
                        container.removeAllViews()
                    }
                },
                onRelease = { container ->
                    container.removeAllViews()
                },
            )
        }
    }
}

/**
 * Simple, fail-open inline top player shared by MovieDetailScreen and TvSeriesDetailScreen.
 *
 * - Taller than 16:9 (16:10.5 clamped to 250–290dp) and positioned slightly lower below status bar.
 * - ZERO custom overlay controls inside/on top of the player (no back, play/pause, mute, HD,
 *   or fullscreen icons) so the embed's own UI is shown cleanly and unobstructed.
 * - Minimal fail-open fallback: poster/backdrop image only (no extra buttons inside player;
 *   the Watch Now button below remains the primary action).
 * - Preserves full crash guards: try/catch on init/load/surface/lifecycle/dispose,
 *   onRenderProcessGone recovery returning true, main-frame error fallback, 9s timeout,
 *   single-dispose AtomicBoolean guards, CinetraInlinePlayer logging (no URLs/tokens).
 */
@Composable
fun InlineTopPlayerArea(
    playbackKey: String,
    title: String,
    backdropUrl: String,
    posterUrl: String,
    activeSource: PlaybackServerOption?,
    pauseForScroll: Boolean = false,
    isFullscreenActive: Boolean = false,
    initialPositionMs: Long = 0L,
    onDirectProgressSave: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onEmbedAutoplayStarted: (PlaybackServerOption) -> Unit = {},
    onShowCustomView: (View?, WebChromeClient.CustomViewCallback?) -> Unit = { view, callback ->
        if (view != null) runCatching { callback?.onCustomViewHidden() }
    },
    onHideCustomView: () -> Unit = {},
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    var previewState by remember(playbackKey) {
        mutableStateOf(DetailsRedesignLogic.resolveInitialInlinePreviewState(activeSource))
    }
    var isLifecyclePaused by remember { mutableStateOf(false) }

    val latestOnEmbedStarted by rememberUpdatedState(onEmbedAutoplayStarted)

    val triggerFallback: (InlinePreviewFailureReason, String?) -> Unit = remember(playbackKey) {
        { reason, detail ->
            Log.w(
                INLINE_PLAYER_LOG_TAG,
                "Inline preview fallback triggered (reason=$reason${if (!detail.isNullOrBlank()) ", detail=$detail" else ""})",
            )
            previewState = DetailsRedesignLogic.resolveFailureState(reason)
        }
    }

    val isCurrentlyFallback = previewState is InlinePreviewState.Fallback
    val effectivePaused = shouldPauseInlinePreview(
        isLifecyclePaused = isLifecyclePaused,
        pauseForScroll = pauseForScroll,
        isFullscreenActive = isFullscreenActive,
        isFallback = isCurrentlyFallback,
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            try {
                when (event) {
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecyclePaused = true
                    Lifecycle.Event.ON_RESUME -> isLifecyclePaused = false
                    else -> Unit
                }
            } catch (t: Throwable) {
                Log.w(INLINE_PLAYER_LOG_TAG, "Lifecycle observer error", t)
            }
        }
        runCatching { lifecycleOwner.lifecycle.addObserver(observer) }
            .onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "Failed adding lifecycle observer", it) }
        onDispose {
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
                .onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "Failed removing lifecycle observer", it) }
        }
    }

    // Fail-open timeout: if no ready/playback signal arrives within 9s, fall back to poster/backdrop.
    LaunchedEffect(playbackKey, previewState) {
        if (previewState is InlinePreviewState.Loading) {
            delay(INLINE_PREVIEW_TIMEOUT_MS)
            val fallback = DetailsRedesignLogic.resolveTimeoutFallback(
                isReady = previewState is InlinePreviewState.Ready,
                currentState = previewState,
            )
            if (fallback != null) {
                Log.w(INLINE_PLAYER_LOG_TAG, "Inline preview timeout reached (${INLINE_PREVIEW_TIMEOUT_MS}ms); showing poster fallback")
                previewState = fallback
            }
        }
    }

    LaunchedEffect(playbackKey, activeSource?.id, previewState) {
        if (activeSource != null && activeSource.embedMode && previewState is InlinePreviewState.Ready) {
            runCatching { latestOnEmbedStarted(activeSource) }
                .onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "onEmbedAutoplayStarted callback error", it) }
        }
    }

    val safeFallbackImage = backdropUrl.ifBlank { posterUrl }
    val validSource = activeSource?.takeIf { DetailsRedesignLogic.isValidInlineSourceUrl(it.url) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 12.dp)
            .heightIn(min = 250.dp, max = 290.dp)
            .aspectRatio(16f / 10.5f)
            .background(Color.Black)
            .testTag("details_top_player_area"),
    ) {
        when {
            activeSource == null || previewState is InlinePreviewState.Fallback -> {
                InlinePlayerPosterFallback(
                    title = title,
                    imageUrl = safeFallbackImage,
                )
            }

            validSource == null -> {
                LaunchedEffect(playbackKey) {
                    Log.w(INLINE_PLAYER_LOG_TAG, "Rejected invalid inline preview URL before load")
                }
                InlinePlayerPosterFallback(
                    title = title,
                    imageUrl = safeFallbackImage,
                )
            }

            !validSource.embedMode -> {
                key(playbackKey) {
                    InlineDirectStreamPlayer(
                        streamUrl = validSource.url,
                        initialPositionMs = initialPositionMs,
                        paused = effectivePaused,
                        onReady = {
                            if (previewState !is InlinePreviewState.Fallback) {
                                previewState = InlinePreviewState.Ready(muted = false)
                            }
                        },
                        onError = { reason, detail ->
                            triggerFallback(reason, detail)
                        },
                        onSaveProgress = onDirectProgressSave,
                    )
                }
            }

            else -> {
                key(playbackKey) {
                    InlineEmbedWebViewPlayer(
                        embedUrl = validSource.url,
                        paused = effectivePaused,
                        onReady = {
                            if (previewState !is InlinePreviewState.Fallback) {
                                previewState = InlinePreviewState.Ready(muted = false)
                            }
                        },
                        onError = { reason, detail ->
                            triggerFallback(reason, detail)
                        },
                        onShowCustomView = onShowCustomView,
                        onHideCustomView = onHideCustomView,
                    )
                }
            }
        }
    }
}

@Composable
private fun InlinePlayerPosterFallback(
    title: String,
    imageUrl: String,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("details_player_fallback"),
    ) {
        if (imageUrl.isNotBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                placeholder = painterResource(id = SharedR.drawable.img_hero_fallback),
                error = painterResource(id = SharedR.drawable.img_hero_fallback),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painter = painterResource(id = SharedR.drawable.img_hero_fallback),
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun InlineDirectStreamPlayer(
    streamUrl: String,
    initialPositionMs: Long,
    paused: Boolean,
    onReady: () -> Unit,
    onError: (InlinePreviewFailureReason, String?) -> Unit,
    onSaveProgress: (Long, Long) -> Unit,
) {
    val context = LocalContext.current
    val latestOnReady by rememberUpdatedState(onReady)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
    var lastPosMs by remember(streamUrl) { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }
    var lastDurMs by remember(streamUrl) { mutableLongStateOf(0L) }
    val released = remember(streamUrl) { AtomicBoolean(false) }

    val engine = remember(streamUrl) {
        try {
            CinetraMpvEngine(
                context = context,
                sink = object : CinetraEngineSink {
                    override fun onFileLoaded(generationId: Long, durationMs: Long) {
                        if (released.get()) return
                        lastDurMs = durationMs
                        latestOnReady()
                    }

                    override fun onPlaybackRestart(generationId: Long) {
                        if (released.get()) return
                        latestOnReady()
                    }

                    override fun onEndFile(
                        generationId: Long,
                        reason: Int,
                        errorCode: Int,
                        errorMessage: String?,
                    ) {
                        if (released.get()) return
                        if (reason == CinetraMpvEngine.END_FILE_REASON_ERROR) {
                            latestOnError(InlinePreviewFailureReason.LOAD_ERROR, "mpv_end_error_$errorCode")
                        }
                    }

                    override fun onPauseChanged(generationId: Long, paused: Boolean) {}

                    override fun onBufferingChanged(generationId: Long, buffering: Boolean, cacheBufferingPercent: Int) {}

                    override fun onPositionChanged(
                        generationId: Long,
                        positionMs: Long,
                        durationMs: Long,
                        demuxerCacheEndMs: Long,
                    ) {
                        if (released.get()) return
                        lastPosMs = positionMs
                        lastDurMs = durationMs
                        if (positionMs > 0L) {
                            latestOnReady()
                        }
                    }

                    override fun onVideoParamsChanged(
                        generationId: Long,
                        width: Int,
                        height: Int,
                        codec: String?,
                        fps: Float,
                        hwdecCurrent: String?,
                    ) {}

                    override fun onAudioParamsChanged(
                        generationId: Long,
                        codec: String?,
                        channelCount: Int,
                        sampleRate: Int,
                    ) {}

                    override fun onTracksChanged(
                        generationId: Long,
                        videoTracks: List<UnifiedTrackInfo>,
                        audioTracks: List<UnifiedTrackInfo>,
                        subtitleTracks: List<UnifiedTrackInfo>,
                    ) {}

                    override fun onLogWarningOrError(generationId: Long, level: Int, prefix: String, text: String) {}
                },
            )
        } catch (t: Throwable) {
            Log.e(INLINE_PLAYER_LOG_TAG, "CinetraMpvEngine construction failed", t)
            null
        }
    }

    LaunchedEffect(engine, streamUrl) {
        if (engine == null) {
            latestOnError(InlinePreviewFailureReason.INIT_FAILED, "engine_null")
            return@LaunchedEffect
        }
        try {
            if (!DetailsRedesignLogic.isValidInlineSourceUrl(streamUrl)) {
                latestOnError(InlinePreviewFailureReason.INVALID_URL, "invalid_direct_url")
                return@LaunchedEffect
            }
            val ok = engine.initialize(
                generationId = 1L,
                decoderPreference = DecoderPreference.AUTOMATIC,
                subtitleSettings = SubtitleStyleSettings(),
                controlsInsetActive = false,
                subtitleDelayMs = 0L,
            )
            if (!ok || released.get()) {
                if (!released.get()) {
                    latestOnError(InlinePreviewFailureReason.INIT_FAILED, "mpv_init_false")
                }
                return@LaunchedEffect
            }
            val parsedUri = Uri.parse(streamUrl)
            engine.load(
                generationId = 1L,
                uri = parsedUri,
                startPositionMs = initialPositionMs.coerceAtLeast(0L),
                playWhenReady = !paused,
                speed = 1.0f,
                httpHeaders = emptyMap(),
                externalSubtitles = emptyList(),
                decoderPreference = DecoderPreference.AUTOMATIC,
            )
        } catch (t: Throwable) {
            Log.e(INLINE_PLAYER_LOG_TAG, "Inline direct stream init/load threw", t)
            if (!released.get()) {
                latestOnError(InlinePreviewFailureReason.INIT_FAILED, t.javaClass.simpleName)
            }
        }
    }

    LaunchedEffect(engine, paused) {
        if (engine == null || released.get()) return@LaunchedEffect
        runCatching { if (paused) engine.pause() else engine.play() }
            .onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "play/pause failed", it) }
    }

    DisposableEffect(engine) {
        onDispose {
            if (released.compareAndSet(false, true)) {
                if (lastPosMs > 0L) {
                    runCatching { latestOnSaveProgress(lastPosMs, lastDurMs) }
                }
                runCatching { engine?.detachSurface() }
                runCatching { engine?.release() }
                    .onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "engine.release failed", it) }
            }
        }
    }

    if (engine != null) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .testTag("details_inline_direct_surface"),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            if (released.get() || holder.surface?.isValid != true) return
                            runCatching {
                                engine.attachSurface(holder.surface, width.coerceAtLeast(1), height.coerceAtLeast(1))
                            }.onFailure {
                                Log.e(INLINE_PLAYER_LOG_TAG, "attachSurface failed on create", it)
                                latestOnError(InlinePreviewFailureReason.INIT_FAILED, "surface_attach")
                            }
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            if (released.get() || holder.surface?.isValid != true) return
                            runCatching {
                                engine.attachSurface(holder.surface, width.coerceAtLeast(1), height.coerceAtLeast(1))
                            }.onFailure {
                                Log.w(INLINE_PLAYER_LOG_TAG, "attachSurface failed on change", it)
                            }
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            runCatching { engine.detachSurface() }
                                .onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "detachSurface failed", it) }
                        }
                    })
                }
            },
            onRelease = {
                runCatching { engine.detachSurface() }
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InlineEmbedWebViewPlayer(
    embedUrl: String,
    paused: Boolean,
    onReady: () -> Unit,
    onError: (InlinePreviewFailureReason, String?) -> Unit,
    onShowCustomView: (View?, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
) {
    val latestOnReady by rememberUpdatedState(onReady)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnShowCustomView by rememberUpdatedState(onShowCustomView)
    val latestOnHideCustomView by rememberUpdatedState(onHideCustomView)

    val securityManager = remember(embedUrl) {
        SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.VIDRIFT_PLAYER,
            initialUrl = embedUrl,
        )
    }
    var webViewRef by remember(embedUrl) { mutableStateOf<WebView?>(null) }
    val disposed = remember(embedUrl) { AtomicBoolean(false) }
    val bridge = remember(embedUrl) {
        InlineEmbedFrameBridge(
            onReady = {
                if (!disposed.get()) latestOnReady()
            },
            onError = { reason ->
                if (!disposed.get()) latestOnError(reason, "bridge_event")
            },
        )
    }
    val isVidRiftEmbed = remember(embedUrl) { embedUrl.startsWith(ProviderUrlBuilder.VIDRIFT_ORIGIN) }

    fun safeDisposeWebView(target: WebView?, skipClearHistory: Boolean = false) {
        if (disposed.compareAndSet(false, true)) {
            runCatching { latestOnHideCustomView() }
            bridge.release()
            webViewRef = null
            SmartWebViewSecurityManager.disposeWebViewSafely(
                webView = target,
                jsInterfaceName = INLINE_JS_BRIDGE_NAME,
                skipClearHistory = skipClearHistory,
            )
        }
    }

    LaunchedEffect(webViewRef, paused) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (disposed.get()) return@LaunchedEffect
        runCatching {
            if (paused) wv.onPause() else wv.onResume()
        }.onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "WebView pause/resume failed", it) }
    }

    DisposableEffect(embedUrl) {
        onDispose {
            safeDisposeWebView(webViewRef)
        }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag("details_inline_embed_webview"),
        factory = { ctx ->
            try {
                if (!DetailsRedesignLogic.isValidInlineSourceUrl(embedUrl)) {
                    latestOnError(InlinePreviewFailureReason.INVALID_URL, "invalid_embed_url")
                    return@AndroidView View(ctx)
                }
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    runCatching { setLayerType(View.LAYER_TYPE_HARDWARE, null) }
                    securityManager.configureWebView(
                        webView = this,
                        requireJavaScript = true,
                        allowMediaAutoplay = true,
                    )
                    runCatching { addJavascriptInterface(bridge, INLINE_JS_BRIDGE_NAME) }
                        .onFailure { Log.w(INLINE_PLAYER_LOG_TAG, "addJavascriptInterface failed", it) }
                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: Message?,
                        ): Boolean = false

                        override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                            runCatching { result?.cancel() }
                            return true
                        }

                        override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                            runCatching { result?.cancel() }
                            return true
                        }

                        override fun onJsPrompt(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            defaultValue: String?,
                            result: JsPromptResult?,
                        ): Boolean {
                            runCatching { result?.cancel() }
                            return true
                        }

                        override fun onGeolocationPermissionsShowPrompt(
                            origin: String?,
                            callback: GeolocationPermissions.Callback?,
                        ) {
                            runCatching { callback?.invoke(origin, false, false) }
                        }

                        override fun onPermissionRequest(request: PermissionRequest?) {
                            runCatching { securityManager.handlePermissionRequest(request) }
                        }

                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                            runCatching {
                                if (securityManager.isEmbeddingRestrictionConsoleMessage(consoleMessage?.message())) {
                                    latestOnError(InlinePreviewFailureReason.EMBEDDING_BLOCKED, "console_frame_block")
                                }
                            }
                            return false
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (disposed.get()) {
                                runCatching { callback?.onCustomViewHidden() }
                                return
                            }
                            latestOnShowCustomView(view, callback)
                        }

                        override fun onHideCustomView() {
                            latestOnHideCustomView()
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? = runCatching {
                            securityManager.shouldBlockResourceRequest(request)
                        }.getOrNull()

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (disposed.get()) return
                            if (!isVidRiftEmbed || (url != null && !url.startsWith(SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN))) {
                                latestOnReady()
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (disposed.get()) return
                            val isCritical = runCatching { securityManager.isCriticalEmbedNavigation(request) }.getOrDefault(false)
                            if (isCritical && error?.errorCode != -3) {
                                latestOnError(InlinePreviewFailureReason.LOAD_ERROR, "web_error_${error?.errorCode}")
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            if (disposed.get()) return
                            val status = errorResponse?.statusCode ?: 200
                            val isCritical = runCatching { securityManager.isCriticalEmbedNavigation(request) }.getOrDefault(false)
                            if (isCritical && status >= 400) {
                                latestOnError(InlinePreviewFailureReason.HTTP_ERROR, "http_$status")
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            return runCatching {
                                val target = request?.url?.toString().orEmpty()
                                when (
                                    val decision = securityManager.evaluateNavigation(
                                        url = target,
                                        currentPageHost = SmartWebViewSecurityManager.extractHost(embedUrl),
                                        isMainFrame = request?.isForMainFrame == true,
                                        hasUserGesture = request?.hasGesture() == true,
                                        isRedirect = request?.isRedirect == true,
                                    )
                                ) {
                                    NavigationDecision.Allow -> false
                                    NavigationDecision.TriggerAppExit -> true
                                    is NavigationDecision.Block -> {
                                        Log.d(INLINE_PLAYER_LOG_TAG, "Blocked navigation in inline preview")
                                        true
                                    }
                                }
                            }.getOrDefault(true)
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            val didCrash = runCatching { detail?.didCrash() == true }.getOrDefault(false)
                            Log.e(INLINE_PLAYER_LOG_TAG, "WebView render process gone (didCrash=$didCrash)")
                            Handler(Looper.getMainLooper()).post {
                                safeDisposeWebView(view, skipClearHistory = true)
                            }
                            latestOnError(InlinePreviewFailureReason.RENDER_PROCESS_GONE, "didCrash=$didCrash")
                            return true
                        }
                    }

                    webViewRef = this
                    loadDataWithBaseURL(
                        SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN,
                        DetailsRedesignLogic.buildInlineEmbedHostHtml(embedUrl = embedUrl),
                        "text/html",
                        "UTF-8",
                        null,
                    )
                }
            } catch (t: Throwable) {
                Log.e(INLINE_PLAYER_LOG_TAG, "Failed to initialize inline embed WebView", t)
                latestOnError(InlinePreviewFailureReason.INIT_FAILED, t.javaClass.simpleName)
                View(ctx)
            }
        },
        onRelease = { view ->
            if (view is WebView) {
                safeDisposeWebView(view)
            } else {
                bridge.release()
            }
        },
    )
}
