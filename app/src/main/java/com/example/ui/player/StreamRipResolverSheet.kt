package com.example.ui.player

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.CinetraGlassBackground
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.util.UrlValidator

/**
 * In-app interactive download resolver shown ONLY when StreamRip returns an HTML webpage
 * requiring user mirror selection instead of serving a direct file URL.
 *
 * When the user taps a mirror's download link inside the WebView and Android fires
 * `setDownloadListener`, Cinetra intercepts the resolved HTTPS file URL + cookies + User-Agent
 * and passes it to Cinetra's native resumable downloader so the video is saved locally
 * and played offline via Media3 ExoPlayer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StreamRipResolverDialog(
    title: String,
    pageUrl: String,
    explanation: String,
    onCapturedFileUrl: (fileUrl: String, userAgent: String?, cookie: String?, referer: String?) -> Unit,
    onFallbackExternalBrowser: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val palette = CinetraTheme.palette
    var currentUrl by remember(pageUrl) { mutableStateOf(pageUrl) }
    var isLoading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf<String?>(null) }

    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#0A0A0D"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
        ) {
            CinetraGlassBackground(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    if (palette.isDark) {
                                        listOf(Color(0xD91A0C14), Color(0xCC10080D))
                                    } else {
                                        listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.80f))
                                    }
                                )
                            )
                            .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "StreamRip Download: $title",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = currentUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        GlassButton(
                            onClick = { onFallbackExternalBrowser(currentUrl) },
                            accentGlow = false,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = palette.textPrimary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Browser", color = palette.textPrimary)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_resolver_button"),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary)
                        }
                    }

                // Clear, honest notice explaining why StreamRip requires interactive selection
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.accent.copy(alpha = 0.14f))
                        .border(1.dp, palette.accent.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = palette.accentBright)
                    Text(
                        text = "$explanation Pick a mirror below—when the video download starts, Cinetra saves it directly to My Downloads.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.accent,
                        trackColor = palette.surface,
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            webView.apply {
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        isLoading = newProgress < 100
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        if (!UrlValidator.isValidHttpsUrl(target)) {
                                            return true
                                        }
                                        // Keep main frame HTTPS navigation inside Cinetra resolver
                                        if (request?.isForMainFrame == true) {
                                            currentUrl = target
                                        }
                                        return false
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            pageError = error?.description?.toString() ?: "Unable to load StreamRip page."
                                            isLoading = false
                                        }
                                    }
                                }
                                setDownloadListener { downloadUrl, userAgent, _, _, _ ->
                                    if (UrlValidator.isValidHttpsUrl(downloadUrl)) {
                                        val cookie = try {
                                            CookieManager.getInstance().getCookie(downloadUrl)
                                        } catch (_: Exception) {
                                            null
                                        }
                                        onCapturedFileUrl(downloadUrl, userAgent, cookie, currentUrl)
                                    } else {
                                        pageError = "Blocked non-HTTPS download URL: ${Uri.parse(downloadUrl).scheme ?: "unknown"}"
                                    }
                                }
                                loadUrl(pageUrl)
                            }
                        },
                    )

                    pageError?.let { err ->
                        GlassCard(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            accentBorder = true,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("StreamRip Page Unavailable", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text(err, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassButton(
                                        onClick = {
                                            pageError = null
                                            isLoading = true
                                            webView.loadUrl(currentUrl)
                                        },
                                        accentGlow = true,
                                    ) {
                                        Text(
                                            "Retry",
                                            color = if (palette.isDark) Color.White else palette.onAccent,
                                        )
                                    }
                                    GlassButton(
                                        onClick = { onFallbackExternalBrowser(currentUrl) },
                                        accentGlow = false,
                                    ) {
                                        Text("Open Browser", color = palette.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
