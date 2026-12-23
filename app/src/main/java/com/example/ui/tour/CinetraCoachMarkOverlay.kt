package com.example.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.example.R

/**
 * Tracks real Compose layout bounds (in root window coordinates) for active spotlight tour targets.
 */
@Stable
class TourAnchorRegistry {
    private val boundsMap = mutableStateMapOf<TourAnchorKey, TourRect>()

    fun register(key: TourAnchorKey, rect: TourRect) {
        if (rect.isValid()) {
            boundsMap[key] = rect
        } else {
            boundsMap.remove(key)
        }
    }

    fun unregister(key: TourAnchorKey) {
        boundsMap.remove(key)
    }

    fun snapshot(): Map<TourAnchorKey, TourRect> = boundsMap.toMap()
}

val LocalTourAnchors = compositionLocalOf<TourAnchorRegistry?> { null }

/**
 * Marks a real UI element as a spotlight anchor without altering layout or touch behavior.
 */
@Composable
fun Modifier.tourAnchor(
    key: TourAnchorKey,
    registry: TourAnchorRegistry? = LocalTourAnchors.current,
): Modifier {
    if (registry == null) return this
    return this.onGloballyPositioned { coords ->
        if (!coords.isAttached) {
            registry.unregister(key)
            return@onGloballyPositioned
        }
        val b = coords.boundsInRoot()
        registry.register(
            key,
            TourRect(
                left = b.left,
                top = b.top,
                right = b.right,
                bottom = b.bottom,
            )
        )
    }
}

/**
 * Original Cinetra gold/glass spotlight coach-mark overlay with bundled Noto Sans Bengali
 * typography for crisp conjunct rendering.
 *
 * - Consumes stray taps outside the tooltip card so nothing harmful triggers beneath.
 * - System Back maps to Skip (persisting seen state).
 * - If an anchor is missing or off-screen, gracefully displays a centered card (never crashes).
 */
@Composable
fun CinetraCoachMarkOverlay(
    session: TourSessionState,
    registry: TourAnchorRegistry,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    testTagPrefix: String = "coach_mark",
) {
    val step = session.currentStep ?: return
    val palette = CinetraTheme.palette
    val density = LocalDensity.current
    val bengaliFont = remember {
        FontFamily(
            Font(R.font.noto_sans_bengali, weight = FontWeight.Normal),
            Font(R.font.noto_sans_bengali, weight = FontWeight.Medium),
            Font(R.font.noto_sans_bengali, weight = FontWeight.SemiBold),
            Font(R.font.noto_sans_bengali, weight = FontWeight.Bold),
        )
    }

    BackHandler(enabled = session.isActive) {
        onSkip()
    }

    val goldAccent = palette.accentBright
    val goldBorder = palette.accent

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(session.isActive) {
                // Absorb taps outside tooltip buttons so tapping outside does nothing harmful.
                detectTapGestures(onTap = { })
            }
            .testTag("${testTagPrefix}_overlay"),
    ) {
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val padPx = with(density) { 8.dp.toPx() }
        val cornerPx = with(density) { 16.dp.toPx() }
        val strokePx = with(density) { 2.dp.toPx() }
        val outerHaloPx = with(density) { 6.dp.toPx() }

        val anchors = registry.snapshot()
        val rawAnchor = CinetraTourEngine.resolveAnchorBounds(
            step = step,
            anchors = anchors,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
        )
        val spotlightRect = rawAnchor?.inflate(padPx)?.let { r ->
            TourRect(
                left = r.left.coerceAtLeast(4f),
                top = r.top.coerceAtLeast(4f),
                right = r.right.coerceAtMost((screenWidthPx - 4f).coerceAtLeast(8f)),
                bottom = r.bottom.coerceAtMost((screenHeightPx - 4f).coerceAtLeast(8f)),
            )
        }
        val placement = CinetraTourEngine.resolveCardPlacement(
            anchorBounds = spotlightRect,
            screenHeightPx = screenHeightPx,
        )

        // Dimmed scrim with transparent rounded cutout + gold glow border
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.78f))
            if (spotlightRect != null && spotlightRect.isValid()) {
                val topLeft = Offset(spotlightRect.left, spotlightRect.top)
                val boxSize = Size(spotlightRect.width, spotlightRect.height)
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = topLeft,
                    size = boxSize,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    blendMode = BlendMode.Clear,
                )
                drawRoundRect(
                    color = goldAccent.copy(alpha = 0.28f),
                    topLeft = Offset(topLeft.x - outerHaloPx / 2f, topLeft.y - outerHaloPx / 2f),
                    size = Size(boxSize.width + outerHaloPx, boxSize.height + outerHaloPx),
                    cornerRadius = CornerRadius(cornerPx + outerHaloPx / 2f, cornerPx + outerHaloPx / 2f),
                    style = Stroke(width = outerHaloPx),
                )
                drawRoundRect(
                    color = goldAccent,
                    topLeft = topLeft,
                    size = boxSize,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = strokePx),
                )
            }
        }

        val cardAlignment = when (placement) {
            TourCardPlacement.CENTERED -> Alignment.Center
            TourCardPlacement.BELOW -> Alignment.BottomCenter
            TourCardPlacement.ABOVE -> Alignment.TopCenter
        }

        val safeTopPadding = when (placement) {
            TourCardPlacement.BELOW -> {
                val belowDp = with(density) { (spotlightRect?.bottom ?: 0f).toDp() } + 16.dp
                belowDp.coerceIn(16.dp, (maxHeight - 230.dp).coerceAtLeast(16.dp))
            }
            else -> 20.dp
        }
        val safeBottomPadding = when (placement) {
            TourCardPlacement.ABOVE -> {
                val fromBottomDp = with(density) { (screenHeightPx - (spotlightRect?.top ?: 0f)).toDp() } + 16.dp
                fromBottomDp.coerceIn(16.dp, (maxHeight - 230.dp).coerceAtLeast(16.dp))
            }
            else -> 24.dp
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (placement == TourCardPlacement.BELOW) 16.dp else safeTopPadding,
                    bottom = if (placement == TourCardPlacement.ABOVE) safeBottomPadding else 20.dp,
                ),
            contentAlignment = cardAlignment,
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(180)))
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "coach_mark_step",
            ) { activeStep ->
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = if (palette.isDark) {
                                    listOf(Color(0xF516161B), Color(0xF70D0D10))
                                } else {
                                    listOf(Color(0xFAFFFFFF), Color(0xF5F2F2F7))
                                }
                            )
                        )
                        .border(1.4.dp, goldBorder.copy(alpha = 0.72f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .testTag("${testTagPrefix}_card_${activeStep.id}"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(goldBorder.copy(alpha = 0.16f))
                                .border(1.dp, goldBorder.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "${session.currentIndex + 1} / ${session.totalSteps}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = goldAccent,
                            )
                        }
                        if (spotlightRect == null && !activeStep.preferCentered) {
                            Text(
                                text = "গাইড",
                                fontFamily = bengaliFont,
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }

                    Text(
                        text = activeStep.titleBn,
                        fontFamily = bengaliFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        lineHeight = 26.sp,
                        color = palette.textPrimary,
                    )

                    Text(
                        text = activeStep.bodyBn,
                        fontFamily = bengaliFont,
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        color = palette.textSecondary,
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Progress dots
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (i in 0 until session.totalSteps) {
                            val active = i == session.currentIndex
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .height(6.dp)
                                    .width(if (active) 20.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) goldAccent
                                        else palette.textSecondary.copy(alpha = 0.35f)
                                    ),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("${testTagPrefix}_skip_button"),
                        ) {
                            Text(
                                text = "বাদ দিন",
                                fontFamily = bengaliFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = palette.textSecondary,
                            )
                        }

                        val nextContainer = CinetraColorMath.solidAccentContainer(palette)
                        val nextContent = CinetraColorMath.solidAccentContent(palette)
                        Button(
                            onClick = onNext,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = nextContainer,
                                contentColor = nextContent,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 104.dp, minHeight = 48.dp)
                                .testTag("${testTagPrefix}_next_button"),
                        ) {
                            Text(
                                text = if (session.isLastStep) "শেষ" else "পরবর্তী",
                                fontFamily = bengaliFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = nextContent,
                            )
                        }
                    }
                }
            }
        }
    }
}
