package com.example.ui.screens

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.StatusPill

/**
 * Multi-server embed player for Admin-entered links with automatic fallback on server error.
 * Leaves VidRiftPlayerScreen.kt completely untouched.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AdminMultiServerEmbedPlayer(
    title: String,
    subtitle: String,
    servers: List<PlaybackServerOption>,
    initialIndex: Int = 0,
    onExit: () -> Unit,
) {
    val fullscreenController = rememberInlineFullscreenController()
    BackHandler {
        if (fullscreenController.isFullscreen) {
            fullscreenController.hideCustomView(notifyWebKit = true)
        } else {
            onExit()
        }
    }
    val palette = CinetraTheme.palette
    var activeIndex by remember(servers, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, (servers.size - 1).coerceAtLeast(0)))
    }
    var triedIndices by remember(servers) { mutableStateOf(setOf(activeIndex)) }
    var isLoading by remember { mutableStateOf(true) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val activeServer = servers.getOrNull(activeIndex)

    fun switchToNextServerOnError(reason: String) {
        val nextIndex = servers.indices.firstOrNull { it !in triedIndices }
        if (nextIndex != null) {
            triedIndices = triedIndices + nextIndex
            activeIndex = nextIndex
            statusNotice = "${servers[nextIndex].label}: switched after $reason"
        } else {
            statusNotice = "All servers reported an error ($reason). Try selecting another manually."
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .testTag("admin_multi_server_embed_player"),
        ) {
            // Top Server Switcher Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xE60B0B0D))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onExit,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, palette.glassBorder, CircleShape)
                        .testTag("embed_player_back"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = statusNotice ?: subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (activeServer != null && activeServer.quality.isNotBlank()) {
                    StatusPill(label = activeServer.quality, color = palette.accentBright)
                }
            }

            if (servers.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E0E10))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    servers.forEachIndexed { idx, srv ->
                        GlassChip(
                            selected = idx == activeIndex,
                            onClick = {
                                fullscreenController.hideCustomView(notifyWebKit = true)
                                activeIndex = idx
                                statusNotice = "Switched to ${srv.label}"
                            },
                            label = srv.label,
                            modifier = Modifier.height(48.dp),
                            testTag = "embed_server_chip_$idx",
                        )
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = palette.accentBright,
                    trackColor = palette.trackBackground,
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (activeServer != null) {
                    var webViewRef by remember { mutableStateOf<WebView?>(null) }
                    DisposableEffect(Unit) {
                        onDispose {
                            fullscreenController.hideCustomView(notifyWebKit = false)
                            webViewRef?.apply {
                                stopLoading()
                                destroy()
                            }
                        }
                    }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(android.graphics.Color.BLACK)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        fullscreenController.showCustomView(view, callback)
                                    }

                                    override fun onHideCustomView() {
                                        fullscreenController.hideCustomView(notifyWebKit = false)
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
                                            switchToNextServerOnError("load failure")
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?,
                                    ) {
                                        if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                                            isLoading = false
                                            switchToNextServerOnError("HTTP ${errorResponse?.statusCode}")
                                        }
                                    }
                                }
                                webViewRef = this
                                loadUrl(activeServer.url)
                            }
                        },
                        update = { wv ->
                            if (wv.url != activeServer.url) {
                                isLoading = true
                                wv.loadUrl(activeServer.url)
                            }
                        },
                    )
                }
            }
        }

        InlineFullscreenOverlay(controller = fullscreenController)
    }
}
