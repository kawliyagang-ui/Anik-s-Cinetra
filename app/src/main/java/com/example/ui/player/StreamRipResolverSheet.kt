package com.example.ui.player

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.util.Log
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.CinetraGlassBackground
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.util.UrlValidator
import kotlinx.coroutines.delay

private const val STREAMRIP_LOAD_TIMEOUT_MS = 22_000L

/**
 * In-app interactive download resolver shown ONLY when StreamRip returns an HTML webpage
 * requiring user mirror selection instead of serving a direct file URL.
 *
 * Protected by SmartWebViewSecurityManager to filter third-party ad networks, pop-ups,
 * deceptive notification prompts, and unauthorized external redirects while preserving
 * mirror navigation and direct video file interception.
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = CinetraTheme.palette
    var currentUrl by remember(pageUrl) { mutableStateOf(pageUrl) }
    var isLoading by remember(pageUrl) { mutableStateOf(true) }
    var pageError by remember(pageUrl) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var renderGeneration by remember { mutableIntStateOf(0) }
    var renderProcessDead by remember { mutableStateOf(false) }

    val securityManager = remember(pageUrl) {
        SmartWebViewSecurityManager(
            profile = WebViewSecurityProfile.STREAMRIP_RESOLVER,
            initialUrl = pageUrl,
        )
    }
    val latestCurrentUrl by rememberUpdatedState(currentUrl)
    val latestOnCaptured by rememberUpdatedState(onCapturedFileUrl)

    val webView = remember(pageUrl, renderGeneration) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#0A0A0D"))
            securityManager.configureWebView(
                webView = this,
                requireJavaScript = true,
                allowMediaAutoplay = false,
            )
        }
    }

    // Timeout guard so a stalled mirror page doesn't keep loading indefinitely
    LaunchedEffect(currentUrl, reloadNonce, isLoading, pageError) {
        if (isLoading && pageError == null) {
            delay(STREAMRIP_LOAD_TIMEOUT_MS)
            if (isLoading && pageError == null) {
                isLoading = false
                pageError = "StreamRip page timed out. Check your connection and tap Retry."
            }
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { webView.onPause() }
                Lifecycle.Event.ON_RESUME -> runCatching { webView.onResume() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            SmartWebViewSecurityManager.disposeWebViewSafely(webView)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler {
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                onDismiss()
            }
        }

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

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        key(pageUrl, renderGeneration) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = {
                                    webView.apply {
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                if (pageError == null) {
                                                    isLoading = newProgress < 100
                                                }
                                            }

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
                                            securityManager.handlePermissionRequest(request)
                                        }
                                    }

                                    webViewClient = object : WebViewClient() {
                                        override fun shouldInterceptRequest(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): WebResourceResponse? = securityManager.shouldBlockResourceRequest(request)

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            super.onPageStarted(view, url, favicon)
                                            pageError = null
                                            isLoading = true
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            securityManager.injectSafeHardeningShim(view)
                                            isLoading = false
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): Boolean {
                                            val target = request?.url?.toString().orEmpty()
                                            val decision = securityManager.evaluateNavigation(
                                                url = target,
                                                currentPageHost = SmartWebViewSecurityManager.extractHost(currentUrl),
                                                isMainFrame = request?.isForMainFrame == true,
                                                hasUserGesture = request?.hasGesture() == true,
                                                isRedirect = request?.isRedirect == true,
                                            )
                                            return when (decision) {
                                                NavigationDecision.Allow -> {
                                                    if (request?.isForMainFrame == true) {
                                                        currentUrl = target
                                                    }
                                                    false
                                                }
                                                NavigationDecision.TriggerAppExit -> true
                                                is NavigationDecision.Block -> {
                                                    Log.d("StreamRipResolver", decision.reason)
                                                    true
                                                }
                                            }
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?,
                                        ) {
                                            val code = error?.errorCode ?: ERROR_UNKNOWN
                                            if (request?.isForMainFrame == true && code != -3) {
                                                pageError = securityManager.mapWebErrorToMessage(error)
                                                isLoading = false
                                            }
                                        }

                                        override fun onReceivedHttpError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            errorResponse: WebResourceResponse?,
                                        ) {
                                            val status = errorResponse?.statusCode ?: 200
                                            if (request?.isForMainFrame == true && status >= 400) {
                                                pageError = SmartWebViewSecurityManager.mapHttpErrorToMessage(status)
                                                isLoading = false
                                            }
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?,
                                        ): Boolean {
                                            Log.w("StreamRipResolver", "WebView render process gone (crashed=${detail?.didCrash()})")
                                            renderProcessDead = true
                                            SmartWebViewSecurityManager.disposeWebViewSafely(view)
                                            isLoading = false
                                            pageError = "Download resolver restarted due to low memory. Tap Retry."
                                            return true
                                        }
                                    }

                                    setDownloadListener { downloadUrl, userAgent, _, _, _ ->
                                        val isValid = UrlValidator.isValidHttpsUrl(downloadUrl)
                                        val isBlockedAd = SmartWebViewSecurityManager.isBlockedAdOrPopupUrl(
                                            url = downloadUrl,
                                            profile = WebViewSecurityProfile.STREAMRIP_RESOLVER,
                                        )
                                        if (isValid && !isBlockedAd) {
                                            val cookie = try {
                                                CookieManager.getInstance().getCookie(downloadUrl)
                                            } catch (_: Exception) {
                                                null
                                            }
                                            latestOnCaptured(downloadUrl, userAgent, cookie, latestCurrentUrl)
                                        } else if (!isValid) {
                                            pageError = "Blocked non-HTTPS download URL: ${Uri.parse(downloadUrl).scheme ?: "unknown"}"
                                        } else {
                                            Log.w("StreamRipResolver", "Blocked deceptive ad download: $downloadUrl")
                                        }
                                    }

                                    tag = pageUrl
                                    loadUrl(currentUrl)
                                }
                            },
                        )
                        }

                        pageError?.let { err ->
                            GlassCard(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .widthIn(max = 520.dp)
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
                                                reloadNonce++
                                                if (renderProcessDead) {
                                                    renderProcessDead = false
                                                    renderGeneration++
                                                } else {
                                                    webView.loadUrl(currentUrl)
                                                }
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
