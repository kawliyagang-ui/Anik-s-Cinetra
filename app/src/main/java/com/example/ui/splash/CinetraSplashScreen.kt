package com.example.ui.splash

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class HomeBootstrapDecision {
    RENDER_CACHE_IDLE,
    RENDER_CACHE_REFRESH_BG,
    SHOW_SKELETON_FETCH,
}

/**
 * Pure Kotlin policy constants for deferring non-critical launch work after first frame.
 * Keeps cold-start main thread free of network, WorkManager, profile sync, and update checks.
 */
object StartupDeferralPolicy {
    const val FIRST_FRAME_IDLE_DELAY_MS = 350L
    const val PROFILE_SYNC_DELAY_MS = 800L
    const val NOTIFICATION_PROMPT_DELAY_MS = 900L
    const val WORKMANAGER_SYNC_DELAY_MS = 1_500L
    const val FOLLOWED_SYNC_DELAY_MS = 1_700L
    const val UPDATE_CHECK_DELAY_MS = 2_500L

    fun resolveHomeBootstrapDecision(
        hasFreshCache: Boolean,
        hasStaleCache: Boolean,
    ): HomeBootstrapDecision = when {
        hasFreshCache -> HomeBootstrapDecision.RENDER_CACHE_IDLE
        hasStaleCache -> HomeBootstrapDecision.RENDER_CACHE_REFRESH_BG
        else -> HomeBootstrapDecision.SHOW_SKELETON_FETCH
    }
}

object CinetraAnimationPolicy {
    const val MIN_SPLASH_DURATION_MS = 550L
    const val MAX_SPLASH_DURATION_MS = 850L
    const val HARD_MAX_SPLASH_DURATION_MS = 1_200L
    const val FADE_OUT_DURATION_MS = 220L
    const val POLL_INTERVAL_MS = 25L

    /**
     * Returns true when the splash should begin fading out and dismiss.
     * - Reduced motion: dismiss immediately.
     * - Never flashes away before [minDurationMs].
     * - Once [minDurationMs] has passed, dismisses immediately if Home first frame is ready.
     * - Never waits past [hardMaxMs] even if Home readiness signal is delayed.
     */
    fun shouldDismissSplash(
        homeReady: Boolean,
        elapsedMs: Long,
        reducedMotion: Boolean,
        minDurationMs: Long = MIN_SPLASH_DURATION_MS,
        targetMaxMs: Long = MAX_SPLASH_DURATION_MS,
        hardMaxMs: Long = HARD_MAX_SPLASH_DURATION_MS,
    ): Boolean {
        if (reducedMotion) return true
        if (elapsedMs < minDurationMs) return false
        if (homeReady) return true
        if (elapsedMs >= hardMaxMs) return true
        return false
    }

    fun isReducedMotionEnabled(context: Context): Boolean {
        return runCatching {
            val resolver = context.contentResolver
            val durationScale = Settings.Global.getFloat(
                resolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f,
            )
            val transitionScale = Settings.Global.getFloat(
                resolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1.0f,
            )
            durationScale == 0f || transitionScale == 0f
        }.getOrDefault(false)
    }
}

/**
 * Fast Opening Animation for Cinetra:
 * - Pure black background (#000000)
 * - Uses the app's ORIGINAL Cinetra logo asset (R.drawable.cinetra_logo — safe raster drawable)
 * - Scaled & faded in with a radiant gold ring glow (no expensive offscreen blur pass)
 * - "CINETRA" letters slide/fade up + "STREAMING ELEVATED" tagline + subtle shimmer sweep
 * - Dismisses as soon as Home first frame is ready after 550ms min (~770ms incl. 220ms fade);
 *   1.2s hard safety cap; tap to skip instantly; never waits for network/profile/tour/update checks
 * - Respects system reduced-motion settings
 */
@Composable
fun CinetraAppOpeningSplash(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isHomeReady: Boolean = true,
) {
    val context = LocalContext.current
    val isReducedMotion = remember { CinetraAnimationPolicy.isReducedMotionEnabled(context) }
    val currentHomeReady by rememberUpdatedState(isHomeReady)
    var dismissed by remember { mutableStateOf(false) }

    val dismissOnce = remember(onDismiss) {
        {
            if (!dismissed) {
                dismissed = true
                onDismiss()
            }
        }
    }

    // If reduced motion is enabled, dismiss immediately
    if (isReducedMotion) {
        LaunchedEffect(Unit) {
            dismissOnce()
        }
        return
    }

    val overlayAlpha = remember { Animatable(1f) }
    val logoScale = remember { Animatable(0.78f) }
    val logoAlpha = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.88f) }
    val ringAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(18f) }
    val textAlpha = remember { Animatable(0f) }
    val taglineAlpha = remember { Animatable(0f) }
    val shimmerOffset = remember { Animatable(-120f) }

    LaunchedEffect(Unit) {
        val startMs = SystemClock.elapsedRealtime()

        // Phase 1 (0ms - 320ms): Logo fades and scales in briskly
        launch {
            logoAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            )
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            )
        }

        // Phase 2 (50ms - 520ms): Gold radiating ring glow expands
        launch {
            delay(50)
            ringAlpha.animateTo(
                targetValue = 0.88f,
                animationSpec = tween(durationMillis = 190, easing = LinearEasing),
            )
            ringScale.animateTo(
                targetValue = 1.28f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            )
            ringAlpha.animateTo(
                targetValue = 0.3f,
                animationSpec = tween(durationMillis = 180, easing = LinearEasing),
            )
        }

        // Phase 3 (110ms - 420ms): "CINETRA" letters slide up and fade in
        launch {
            delay(110)
            textAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(110)
            textOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            )
        }

        // Phase 4 (220ms - 480ms): Tagline appears
        launch {
            delay(220)
            taglineAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
        }

        // Phase 5 (240ms - 580ms): Subtle shimmer light sweep across logo
        launch {
            delay(240)
            shimmerOffset.animateTo(
                targetValue = 140f,
                animationSpec = tween(durationMillis = 340, easing = LinearEasing),
            )
        }

        // Wait only until min splash duration has elapsed AND Home first frame is ready (or hard cap)
        while (!dismissed) {
            val elapsed = SystemClock.elapsedRealtime() - startMs
            if (CinetraAnimationPolicy.shouldDismissSplash(
                    homeReady = currentHomeReady,
                    elapsedMs = elapsed,
                    reducedMotion = false,
                )
            ) {
                break
            }
            delay(CinetraAnimationPolicy.POLL_INTERVAL_MS)
        }
        if (dismissed) return@LaunchedEffect

        // Smooth quick exit fade into Home
        launch {
            logoScale.animateTo(
                targetValue = 1.04f,
                animationSpec = tween(durationMillis = CinetraAnimationPolicy.FADE_OUT_DURATION_MS.toInt(), easing = FastOutSlowInEasing),
            )
        }
        overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = CinetraAnimationPolicy.FADE_OUT_DURATION_MS.toInt(), easing = FastOutSlowInEasing),
        )
        dismissOnce()
    }

    val goldGlowColor = Color(0xFFFFC837)
    val goldDeepColor = Color(0xFFD49A24)

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(overlayAlpha.value)
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissOnce,
            )
            .testTag("app_opening_splash"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Logo container with radiant gold ring and shimmer
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(170.dp),
            ) {
                // Soft radial gold halo (no offscreen GPU blur layer for fast mid-range startup)
                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .scale(ringScale.value)
                        .alpha(ringAlpha.value)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    goldGlowColor.copy(alpha = 0.55f),
                                    goldDeepColor.copy(alpha = 0.25f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )

                // Golden ring border
                Box(
                    modifier = Modifier
                        .size(118.dp)
                        .scale(ringScale.value)
                        .alpha(ringAlpha.value * 0.9f)
                        .border(
                            width = 1.5.dp,
                            brush = Brush.sweepGradient(
                                listOf(
                                    goldGlowColor.copy(alpha = 0.9f),
                                    Color(0xFFFFEAA7),
                                    goldDeepColor.copy(alpha = 0.7f),
                                    goldGlowColor.copy(alpha = 0.9f),
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )

                // Original Cinetra Logo Asset (R.drawable.cinetra_logo — 192x192 raster)
                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .scale(logoScale.value)
                        .alpha(logoAlpha.value)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(1.5.dp, goldGlowColor.copy(alpha = 0.75f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.cinetra_logo),
                        contentDescription = "Cinetra Logo",
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape),
                    )

                    // Subtle film-strip shimmer bar sweeping across the logo
                    Box(
                        modifier = Modifier
                            .size(108.dp)
                            .clip(CircleShape),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(shimmerOffset.value.dp.roundToPx(), 0) }
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color(0x35FFF3C4),
                                            Color(0x60FFE885),
                                            Color(0x35FFF3C4),
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // "CINETRA" Brand Name
            Text(
                text = "CINETRA",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 7.sp,
                color = goldGlowColor,
                modifier = Modifier
                    .offset { IntOffset(0, textOffsetY.value.dp.roundToPx()) }
                    .alpha(textAlpha.value),
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Subtitle Tagline
            Text(
                text = "STREAMING ELEVATED",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 4.sp,
                color = Color(0xFFC7B282),
                modifier = Modifier.alpha(taglineAlpha.value),
            )
        }

        // Tap to skip hint at bottom
        Text(
            text = "Tap to skip",
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.35f),
            letterSpacing = 1.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
                .alpha(taglineAlpha.value * 0.7f),
        )
    }
}
