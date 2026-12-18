package com.example.ui.splash

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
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

object CinetraAnimationPolicy {
    const val MAX_SPLASH_DURATION_MS = 1800L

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
 * Beautiful Opening Animation for Cinetra:
 * - Pure black background (#000000)
 * - Uses the app's ORIGINAL Cinetra logo asset (R.mipmap.ic_launcher)
 * - Scaled & faded in with an expanding radiant gold ring glow
 * - "CINETRA" letters slide/fade up with tracking + "STREAMING ELEVATED" tagline
 * - Subtle gold shimmer effect across the emblem
 * - Max duration 1.8s, tap to skip instantly, non-blocking (Home loads behind it)
 * - Respects system reduced-motion settings
 */
@Composable
fun CinetraAppOpeningSplash(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isReducedMotion = remember { CinetraAnimationPolicy.isReducedMotionEnabled(context) }

    // If reduced motion is enabled, dismiss immediately
    if (isReducedMotion) {
        LaunchedEffect(Unit) {
            onDismiss()
        }
        return
    }

    val overlayAlpha = remember { Animatable(1f) }
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.85f) }
    val ringAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(24f) }
    val textAlpha = remember { Animatable(0f) }
    val taglineAlpha = remember { Animatable(0f) }
    val shimmerOffset = remember { Animatable(-120f) }

    LaunchedEffect(Unit) {
        // Phase 1 (0ms - 550ms): Logo fades and scales in
        launch {
            logoAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
            )
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            )
        }

        // Phase 2 (200ms - 900ms): Gold radiating ring glow expands
        launch {
            delay(150)
            ringAlpha.animateTo(
                targetValue = 0.85f,
                animationSpec = tween(durationMillis = 350, easing = LinearEasing),
            )
            ringScale.animateTo(
                targetValue = 1.32f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            )
            ringAlpha.animateTo(
                targetValue = 0.25f,
                animationSpec = tween(durationMillis = 400, easing = LinearEasing),
            )
        }

        // Phase 3 (350ms - 900ms): "CINETRA" letters slide up and fade in
        launch {
            delay(300)
            textAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(300)
            textOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            )
        }

        // Phase 4 (600ms - 1000ms): Tagline appears
        launch {
            delay(550)
            taglineAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
            )
        }

        // Phase 5 (700ms - 1300ms): Subtle shimmer light sweep across logo
        launch {
            delay(650)
            shimmerOffset.animateTo(
                targetValue = 140f,
                animationSpec = tween(durationMillis = 600, easing = LinearEasing),
            )
        }

        // Phase 6 (1400ms - 1800ms): Smooth fade out into Home
        delay(1400)
        launch {
            logoScale.animateTo(
                targetValue = 1.05f,
                animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
            )
        }
        overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        )
        onDismiss()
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
                onClick = onDismiss,
            )
            .testTag("app_opening_splash"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Logo container with pulsating gold ring and shimmer
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(170.dp),
            ) {
                // Expanding gold halo / glow blur
                Box(
                    modifier = Modifier
                        .size(130.dp)
                        .scale(ringScale.value)
                        .alpha(ringAlpha.value)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    goldGlowColor.copy(alpha = 0.65f),
                                    goldDeepColor.copy(alpha = 0.35f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .blur(16.dp),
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

                // Original Cinetra Logo Asset (R.drawable.cinetra_logo with fail-open fallback)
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
