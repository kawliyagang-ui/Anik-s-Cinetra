package com.example.ui.screens

import android.annotation.SuppressLint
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.util.ProviderUrlBuilder
import com.example.player.CinetraEngineSink
import com.example.player.CinetraMpvEngine
import com.example.player.DecoderPreference
import com.example.player.SubtitleStyleSettings
import com.example.player.UnifiedTrackInfo
import com.example.ui.player.NavigationDecision
import com.example.ui.player.SmartWebViewSecurityManager
import com.example.ui.player.WebViewSecurityProfile
import kotlinx.coroutines.delay

private const val INLINE_EMBED_TIMEOUT_MS = 18_000L

private class InlineEmbedFrameBridge(
    private val onReady: () -> Unit,
    private val onError: (String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onFrameEvent(event: String?) {
        val kind = event?.trim()?.lowercase().orEmpty()
        mainHandler.post {
            when (kind) {
                "load" -> onReady()
                "error" -> onError("Preview unavailable. Tap Watch Now below or Retry.")
            }
        }
    }
}

/**
 * 16:9 top inline autoplay player shared by MovieDetailScreen and TvSeriesDetailScreen.
 *
 * - Placed above the scrollable LazyColumn so scroll/recomposition never recreates the player.
 * - Uses existing direct-stream engine (CinetraMpvEngine) when the active source is direct media,
 *   or existing WebView + SmartWebViewSecurityManager when the active source is an HTTPS embed.
 * - Starts muted autoplay cleanly, exposes unmute / play-pause / seek (direct) / fullscreen controls,
 *   pauses on lifecycle ON_PAUSE/ON_STOP or scroll-away flag, and releases resources on dispose.
 */
@Composable
fun InlineTopPlayerArea(
    playbackKey: String,
    title: String,
    subtitle: String?,
    backdropUrl: String,
    posterUrl: String,
    activeSource: PlaybackServerOption?,
    pauseForScroll: Boolean = false,
    initialPositionMs: Long = 0L,
    onBack: () -> Unit,
    onExpandFullscreen: (PlaybackServerOption, Long) -> Unit,
    onDirectProgressSave: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onEmbedAutoplayStarted: (PlaybackServerOption) -> Unit = {},
) {
    val palette = CinetraTheme.palette
    val goldAccent = palette.goldStar
    val lifecycleOwner = LocalLifecycleOwner.current

    var isMuted by remember { mutableStateOf(true) }
    var isManuallyPaused by remember(playbackKey) { mutableStateOf(false) }
    var isLifecyclePaused by remember { mutableStateOf(false) }
    var positionMs by remember(playbackKey) { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }
    var durationMs by remember(playbackKey) { mutableLongStateOf(0L) }
    var pendingSeekTargetMs by remember(playbackKey) { mutableStateOf<Long?>(null) }
    var isLoading by remember(playbackKey) { mutableStateOf(activeSource != null) }
    var errorMessage by remember(playbackKey) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(playbackKey) { mutableIntStateOf(0) }

    val shouldPause = isManuallyPaused || isLifecyclePaused || pauseForScroll
    val latestOnEmbedStarted by rememberUpdatedState(onEmbedAutoplayStarted)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecyclePaused = true
                Lifecycle.Event.ON_RESUME -> isLifecyclePaused = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(playbackKey, activeSource?.url) {
        if (activeSource != null && activeSource.embedMode) {
            latestOnEmbedStarted(activeSource)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black)
            .testTag("details_top_player_area"),
    ) {
        when {
            activeSource == null -> {
                InlinePlayerPlaceholder(
                    title = title,
                    imageUrl = backdropUrl.ifBlank { posterUrl },
                    message = "Preview unavailable — use Watch Now below",
                )
            }

            !activeSource.embedMode -> {
                key(playbackKey, reloadNonce) {
                    InlineDirectStreamPlayer(
                        streamUrl = activeSource.url,
                        initialPositionMs = positionMs,
                        muted = isMuted,
                        paused = shouldPause,
                        seekRequestMs = pendingSeekTargetMs,
                        onSeekConsumed = { pendingSeekTargetMs = null },
                        onLoadingChange = { isLoading = it },
                        onError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        onProgress = { pos, dur ->
                            positionMs = pos
                            durationMs = dur
                        },
                        onSaveProgress = onDirectProgressSave,
                    )
                }
            }

            else -> {
                key(playbackKey, reloadNonce) {
                    InlineEmbedWebViewPlayer(
                        embedUrl = activeSource.url,
                        muted = isMuted,
                        paused = shouldPause,
                        onLoadingChange = { isLoading = it },
                        onError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                    )
                }
            }
        }

        // Top gradient scrim with floating back button & active episode/server label
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("detail_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Loading indicator
        if (activeSource != null && isLoading && errorMessage == null) {
            CircularProgressIndicator(
                color = goldAccent,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .testTag("details_player_loading"),
            )
        }

        // Error overlay with Retry
        errorMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            reloadNonce++
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(goldAccent.copy(alpha = 0.25f))
                            .border(1.dp, goldAccent, CircleShape)
                            .testTag("details_player_retry_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry preview", tint = goldAccent)
                    }
                }
            }
        }

        // Visible bottom controls bar (play/pause, mute/unmute, seek for direct, quality, fullscreen)
        if (activeSource != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isManuallyPaused = !isManuallyPaused },
                        modifier = Modifier.testTag("details_player_play_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (shouldPause) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (shouldPause) "Play preview" else "Pause preview",
                            tint = Color.White,
                        )
                    }
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.testTag("details_player_mute_button"),
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute preview" else "Mute preview",
                            tint = if (isMuted) goldAccent else Color.White,
                        )
                    }
                    if (!activeSource.embedMode && durationMs > 0L) {
                        IconButton(
                            onClick = { pendingSeekTargetMs = (positionMs - 10_000L).coerceAtLeast(0L) },
                            modifier = Modifier.testTag("details_player_seek_back_button"),
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "Seek back 10 seconds", tint = Color.White)
                        }
                        IconButton(
                            onClick = { pendingSeekTargetMs = (positionMs + 10_000L).coerceAtMost(durationMs) },
                            modifier = Modifier.testTag("details_player_seek_forward_button"),
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "Seek forward 10 seconds", tint = Color.White)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activeSource.quality.isNotBlank() && !activeSource.quality.equals("unknown", ignoreCase = true)) {
                        Text(
                            text = activeSource.quality,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(goldAccent)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = { onExpandFullscreen(activeSource, positionMs) },
                        modifier = Modifier.testTag("details_player_fullscreen_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = "Open fullscreen player",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlinePlayerPlaceholder(
    title: String,
    imageUrl: String,
    message: String,
) {
    val palette = CinetraTheme.palette
    Box(modifier = Modifier.fillMaxSize()) {
        if (imageUrl.isNotBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.72f)),
                    )
                ),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = palette.goldStar,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.70f))
                .border(1.dp, palette.goldStar.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun InlineDirectStreamPlayer(
    streamUrl: String,
    initialPositionMs: Long,
    muted: Boolean,
    paused: Boolean,
    seekRequestMs: Long?,
    onSeekConsumed: () -> Unit,
    onLoadingChange: (Boolean) -> Unit,
    onError: (String) -> Unit,
    onProgress: (Long, Long) -> Unit,
    onSaveProgress: (Long, Long) -> Unit,
) {
    val context = LocalContext.current
    val latestOnLoading by rememberUpdatedState(onLoadingChange)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
    var lastPosMs by remember(streamUrl) { mutableLongStateOf(initialPositionMs) }
    var lastDurMs by remember(streamUrl) { mutableLongStateOf(0L) }

    val engine = remember(streamUrl) {
        CinetraMpvEngine(
            context = context,
            sink = object : CinetraEngineSink {
                override fun onFileLoaded(generationId: Long, durationMs: Long) {
                    lastDurMs = durationMs
                    latestOnLoading(false)
                }

                override fun onPlaybackRestart(generationId: Long) {
                    latestOnLoading(false)
                }

                override fun onEndFile(
                    generationId: Long,
                    reason: Int,
                    errorCode: Int,
                    errorMessage: String?,
                ) {
                    if (reason == CinetraMpvEngine.END_FILE_REASON_ERROR) {
                        latestOnError(errorMessage?.takeIf { it.isNotBlank() } ?: "Stream preview unavailable.")
                    }
                }

                override fun onPauseChanged(generationId: Long, paused: Boolean) {}

                override fun onBufferingChanged(generationId: Long, buffering: Boolean, cacheBufferingPercent: Int) {
                    latestOnLoading(buffering)
                }

                override fun onPositionChanged(
                    generationId: Long,
                    positionMs: Long,
                    durationMs: Long,
                    demuxerCacheEndMs: Long,
                ) {
                    lastPosMs = positionMs
                    lastDurMs = durationMs
                    latestOnProgress(positionMs, durationMs)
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
    }

    LaunchedEffect(engine, streamUrl) {
        val ok = engine.initialize(
            generationId = 1L,
            decoderPreference = DecoderPreference.AUTOMATIC,
            subtitleSettings = SubtitleStyleSettings(),
            controlsInsetActive = false,
            subtitleDelayMs = 0L,
        )
        if (!ok) {
            latestOnError("Unable to initialize preview player.")
            return@LaunchedEffect
        }
        engine.setMuted(muted)
        engine.load(
            generationId = 1L,
            uri = Uri.parse(streamUrl),
            startPositionMs = initialPositionMs.coerceAtLeast(0L),
            playWhenReady = !paused,
            speed = 1.0f,
            httpHeaders = emptyMap(),
            externalSubtitles = emptyList(),
            decoderPreference = DecoderPreference.AUTOMATIC,
        )
    }

    LaunchedEffect(engine, muted) {
        engine.setMuted(muted)
    }

    LaunchedEffect(engine, paused) {
        if (paused) engine.pause() else engine.play()
    }

    LaunchedEffect(engine, seekRequestMs) {
        val target = seekRequestMs ?: return@LaunchedEffect
        engine.seekTo(target, exact = false)
        onSeekConsumed()
    }

    DisposableEffect(engine) {
        onDispose {
            if (lastPosMs > 0L) {
                latestOnSaveProgress(lastPosMs, lastDurMs)
            }
            engine.release()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            SurfaceView(ctx).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        engine.attachSurface(holder.surface, width.coerceAtLeast(1), height.coerceAtLeast(1))
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        engine.attachSurface(holder.surface, width.coerceAtLeast(1), height.coerceAtLeast(1))
                    }

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        engine.detachSurface()
                    }
                })
            }
        },
        onRelease = {
            engine.detachSurface()
        },
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InlineEmbedWebViewPlayer(
    embedUrl: String,
    muted: Boolean,
    paused: Boolean,
    onLoadingChange: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    val latestOnLoading by rememberUpdatedState(onLoadingChange)
    val latestOnError by rememberUpdatedState(onError)
    val securityManager = remember(embedUrl) {
        SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.VIDRIFT_PLAYER,
            initialUrl = embedUrl,
        )
    }
    var webViewRef by remember(embedUrl) { mutableStateOf<WebView?>(null) }
    val isVidRiftEmbed = remember(embedUrl) { embedUrl.startsWith(ProviderUrlBuilder.VIDRIFT_ORIGIN) }

    LaunchedEffect(embedUrl) {
        delay(INLINE_EMBED_TIMEOUT_MS)
        latestOnLoading(false)
    }

    LaunchedEffect(webViewRef, muted) {
        val wv = webViewRef ?: return@LaunchedEffect
        runCatching {
            wv.evaluateJavascript("window.__cinetraSetMuted && window.__cinetraSetMuted(${if (muted) "true" else "false"});", null)
        }
    }

    LaunchedEffect(webViewRef, paused) {
        val wv = webViewRef ?: return@LaunchedEffect
        runCatching {
            if (paused) {
                wv.evaluateJavascript("window.__cinetraSetPaused && window.__cinetraSetPaused(true);", null)
                wv.onPause()
            } else {
                wv.onResume()
                wv.evaluateJavascript("window.__cinetraSetPaused && window.__cinetraSetPaused(false);", null)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            SmartWebViewSecurityManager.disposeWebViewSafely(webViewRef)
            webViewRef = null
        }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag("details_inline_embed_webview"),
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                securityManager.configureWebView(
                    webView = this,
                    requireJavaScript = true,
                    allowMediaAutoplay = true,
                )
                addJavascriptInterface(
                    InlineEmbedFrameBridge(
                        onReady = { latestOnLoading(false) },
                        onError = { msg -> latestOnError(msg) },
                    ),
                    "CinetraFrameBridge",
                )
                webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?,
                    ): Boolean = false

                    override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                        result?.cancel(); return true
                    }

                    override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                        result?.cancel(); return true
                    }

                    override fun onJsPrompt(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        defaultValue: String?,
                        result: JsPromptResult?,
                    ): Boolean {
                        result?.cancel(); return true
                    }

                    override fun onGeolocationPermissionsShowPrompt(
                        origin: String?,
                        callback: GeolocationPermissions.Callback?,
                    ) {
                        callback?.invoke(origin, false, false)
                    }

                    override fun onPermissionRequest(request: PermissionRequest?) {
                        securityManager.handlePermissionRequest(request)
                    }

                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        if (securityManager.isEmbeddingRestrictionConsoleMessage(consoleMessage?.message())) {
                            latestOnError("Source blocks inline preview. Tap Watch Now below.")
                        }
                        return super.onConsoleMessage(consoleMessage)
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        callback?.onCustomViewHidden()
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? = securityManager.shouldBlockResourceRequest(request)

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!isVidRiftEmbed || (url != null && !url.startsWith(SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN))) {
                            latestOnLoading(false)
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (securityManager.isCriticalEmbedNavigation(request) && error?.errorCode != -3) {
                            latestOnError(securityManager.mapWebErrorToMessage(error))
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?,
                    ) {
                        val status = errorResponse?.statusCode ?: 200
                        if (securityManager.isCriticalEmbedNavigation(request) && status >= 400) {
                            latestOnError(SmartWebViewSecurityManager.mapHttpErrorToMessage(status))
                        }
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val target = request?.url?.toString().orEmpty()
                        return when (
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
                                Log.d("InlineTopPlayer", decision.reason)
                                true
                            }
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean {
                        SmartWebViewSecurityManager.disposeWebViewSafely(view)
                        if (webViewRef === view) webViewRef = null
                        latestOnError("Preview encountered a display issue. Tap Retry.")
                        return true
                    }
                }

                webViewRef = this
                loadDataWithBaseURL(
                    SmartWebViewSecurityManager.LOCAL_WRAPPER_ORIGIN,
                    DetailsRedesignLogic.buildInlineEmbedHostHtml(embedUrl = embedUrl, muted = muted),
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
        },
        onRelease = { view ->
            if (webViewRef === view) webViewRef = null
            SmartWebViewSecurityManager.disposeWebViewSafely(view)
        },
    )
}
