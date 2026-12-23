package com.example.adgate

import java.net.URI

enum class AdGateStage {
    NOTICE,
    WAITING,
}

enum class AdGateActionType {
    DETAILS,
    PLAY,
    DOWNLOAD,
    GENERIC,
}

enum class BrowserLaunchPlan {
    CHROME,
    DEFAULT_BROWSER,
    NONE,
}

data class PendingAdGateState(
    val smartLinkUrl: String,
    val stage: AdGateStage = AdGateStage.NOTICE,
    val launchedAtMs: Long = 0L,
    val actionType: AdGateActionType = AdGateActionType.GENERIC,
    val actionLabel: String = "",
    val resumeContentId: String = "",
    val resumeDownloadId: String = "",
    val resumeMediaType: String = "",
    val resumeEmbedUrl: String = "",
)

/**
 * Pure decision logic for the external Chrome Smart Link ad gate.
 * Keeps the 10-second return wait, 6-hour unlock window, strict http/https validation,
 * and fail-closed state transitions unit-testable without Android dependencies.
 */
object ExternalAdGateLogic {
    const val REQUIRED_WAIT_MS: Long = 10_000L
    const val REQUIRED_WAIT_SECONDS: Int = 10
    const val UNLOCK_WINDOW_MS: Long = 6 * 60 * 60 * 1000L
    const val CHROME_PACKAGE: String = "com.android.chrome"

    fun isValidHttpUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.trim().orEmpty()
        return host.isNotEmpty()
    }

    fun resolveLaunchPlan(
        chromeAvailable: Boolean,
        defaultBrowserAvailable: Boolean,
    ): BrowserLaunchPlan = when {
        chromeAvailable -> BrowserLaunchPlan.CHROME
        defaultBrowserAvailable -> BrowserLaunchPlan.DEFAULT_BROWSER
        else -> BrowserLaunchPlan.NONE
    }

    fun remainingWaitMs(
        launchedAtMs: Long,
        nowMs: Long,
        requiredWaitMs: Long = REQUIRED_WAIT_MS,
    ): Long {
        if (launchedAtMs <= 0L || nowMs < launchedAtMs) {
            return requiredWaitMs.coerceAtLeast(0L)
        }
        val elapsed = nowMs - launchedAtMs
        return (requiredWaitMs - elapsed).coerceIn(0L, requiredWaitMs.coerceAtLeast(0L))
    }

    fun remainingWaitSeconds(
        launchedAtMs: Long,
        nowMs: Long,
        requiredWaitMs: Long = REQUIRED_WAIT_MS,
    ): Int {
        val rem = remainingWaitMs(launchedAtMs, nowMs, requiredWaitMs)
        if (rem <= 0L) return 0
        return ((rem + 999L) / 1000L).toInt()
    }

    fun progressFraction(
        launchedAtMs: Long,
        nowMs: Long,
        requiredWaitMs: Long = REQUIRED_WAIT_MS,
    ): Float {
        if (requiredWaitMs <= 0L) return 1f
        val rem = remainingWaitMs(launchedAtMs, nowMs, requiredWaitMs)
        return ((requiredWaitMs - rem).toFloat() / requiredWaitMs.toFloat()).coerceIn(0f, 1f)
    }

    fun canContinue(
        state: PendingAdGateState,
        nowMs: Long,
        requiredWaitMs: Long = REQUIRED_WAIT_MS,
    ): Boolean =
        state.stage == AdGateStage.WAITING &&
            state.launchedAtMs > 0L &&
            remainingWaitMs(state.launchedAtMs, nowMs, requiredWaitMs) == 0L

    /**
     * Marks the gate as launched/re-launched in Chrome or fallback browser.
     * Reopening intentionally resets [launchedAtMs] to [nowMs] so each ad visit
     * enforces a fresh 10-second wait before Continue unlocks.
     */
    fun onBrowserLaunched(
        state: PendingAdGateState,
        nowMs: Long,
    ): PendingAdGateState = state.copy(
        stage = AdGateStage.WAITING,
        launchedAtMs = nowMs.coerceAtLeast(1L),
    )

    /**
     * Keeps the state locked (never sets launchedAtMs or grants unlock) when launch fails.
     */
    fun onLaunchFailed(state: PendingAdGateState): PendingAdGateState = state

    fun onCancelled(): PendingAdGateState? = null

    fun isUnlockActive(unlockUntilMs: Long, nowMs: Long): Boolean =
        unlockUntilMs > nowMs

    fun computeUnlockUntil(nowMs: Long, windowMs: Long = UNLOCK_WINDOW_MS): Long =
        nowMs + windowMs
}
