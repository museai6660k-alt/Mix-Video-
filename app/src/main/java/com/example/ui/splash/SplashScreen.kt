package com.example.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppFontFamily
import com.example.ui.theme.LocalMotionTier
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MotionPerformanceTier
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

const val SPLASH_DURATION_MS = 4000L

private val SplashPureWhite = Color(0xFFFFFFFF)
private val SplashLightBlue = Color(0xFFEAF4FF)
private val SplashRoyalBlueDeep = Color(0xFF1D4ED8)
private val SplashRoyalBlue = Color(0xFF2563EB)
private val SplashElectricBlue = Color(0xFF00A2FF)

private fun composeEaseOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun composeLerp(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

/**
 * Minimal, GPU-accelerated 4-second 3D Logo Reveal splash screen:
 * - 0–1s: Smooth fade-in of the existing circular Mix Video logo
 * - 1–2s: Subtle GPU 3D rotation (rotationY/rotationX + perspective) with soft blue glow
 * - 2–3s: Smooth reveal of "Mix Video" below the logo
 * - 3–4s: Centered stable hold, then smooth transition to Home Screen
 */
@Composable
fun SplashScreen(
    onFinishSplash: () -> Unit,
    modifier: Modifier = Modifier,
    isHomeContentReady: Boolean = true
) {
    val isReducedMotion = LocalReducedMotion.current
    val rawTier = LocalMotionTier.current
    val tier = if (isReducedMotion) MotionPerformanceTier.REDUCED else rawTier

    val timeline = remember(tier) {
        Animatable(if (tier == MotionPerformanceTier.REDUCED) 1f else 0f)
    }
    var animationFinished by remember { mutableStateOf(false) }
    var badgeCenterYOffsetPx by remember { mutableFloatStateOf(0f) }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    var columnTopPx by remember { mutableFloatStateOf(0f) }
    var badgeLocalCenterYPx by remember { mutableFloatStateOf(0f) }

    val badgeGradient = remember {
        Brush.linearGradient(
            colors = listOf(SplashElectricBlue, SplashRoyalBlue, SplashRoyalBlueDeep)
        )
    }
    // Cached unit-radius brushes scaled via GPU transforms (zero per-frame shader allocations).
    val unitGlowBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0f to SplashElectricBlue.copy(alpha = 0.46f),
                0.52f to SplashLightBlue.copy(alpha = 0.40f),
                1f to Color.Transparent
            ),
            center = Offset.Zero,
            radius = 100f
        )
    }
    val unitBadgeShadowBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0f to SplashRoyalBlueDeep.copy(alpha = 0.22f),
                0.60f to SplashRoyalBlue.copy(alpha = 0.08f),
                1f to Color.Transparent
            ),
            center = Offset.Zero,
            radius = 100f
        )
    }
    val sheenBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.36f),
                Color.Transparent
            )
        )
    }

    LaunchedEffect(tier) {
        if (tier == MotionPerformanceTier.REDUCED) {
            timeline.snapTo(1f)
            delay(SPLASH_DURATION_MS)
        } else {
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SPLASH_DURATION_MS.toInt(),
                    easing = LinearEasing
                )
            )
        }
        animationFinished = true
    }

    LaunchedEffect(animationFinished, isHomeContentReady) {
        if (animationFinished && isHomeContentReady) {
            onFinishSplash()
        }
    }

    val p = timeline.value
    val isReduced = tier == MotionPerformanceTier.REDUCED

    // 0–1s (0.00..0.25): Smooth Fade-In of existing Mix Video logo
    val logoAlpha = when {
        isReduced -> 1f
        p <= 0.25f -> composeEaseOutCubic(p / 0.25f)
        else -> 1f
    }

    // 1–2s (0.25..0.50): Subtle 3D rotation + soft blue glow swell
    val rotT = if (!isReduced && p in 0.25f..0.50f) (p - 0.25f) / 0.25f else 0f
    val rotBell = if (!isReduced && p in 0.25f..0.50f) sin(rotT * PI).toFloat() else 0f
    val peakRotY = when (tier) {
        MotionPerformanceTier.HIGH -> 18f
        MotionPerformanceTier.MID -> 11f
        MotionPerformanceTier.LOW -> 0f
        MotionPerformanceTier.REDUCED -> 0f
    }
    val peakRotX = if (tier == MotionPerformanceTier.HIGH) 4f else 0f
    val logoRotY = peakRotY * rotBell
    val logoRotX = peakRotX * rotBell
    val logoScale = when {
        isReduced -> 1f
        p <= 0.25f -> composeLerp(0.92f, 1f, composeEaseOutCubic(p / 0.25f))
        p <= 0.50f -> 1f + rotBell * 0.028f
        else -> 1f
    }

    // Soft blue glow curve across the 4s timeline
    val glowAlpha = when {
        isReduced || p >= 0.50f -> 0.34f
        p < 0.25f -> composeLerp(0f, 0.22f, composeEaseOutCubic(p / 0.25f))
        else -> composeLerp(0.22f, 0.34f, rotT) + rotBell * 0.54f
    }
    val glowScale = when {
        isReduced || p >= 0.50f -> 1.0f
        p < 0.25f -> composeLerp(0.82f, 0.94f, composeEaseOutCubic(p / 0.25f))
        else -> composeLerp(0.94f, 1.0f, rotT) + rotBell * 0.14f
    }
    val shadowAlpha = when {
        isReduced || p >= 0.50f -> 0.78f
        p < 0.25f -> composeLerp(0f, 0.65f, composeEaseOutCubic(p / 0.25f))
        else -> composeLerp(0.65f, 0.78f, rotT) + rotBell * 0.14f
    }

    // 2–3s (0.50..0.75): Clean smooth "Mix Video" text reveal below logo
    val textProgress = when {
        isReduced -> 1f
        p < 0.50f -> 0f
        p <= 0.75f -> composeEaseOutCubic((p - 0.50f) / 0.25f)
        else -> 1f
    }

    val showStage6Loader = animationFinished && !isHomeContentReady

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SplashPureWhite)
            .onGloballyPositioned { coords ->
                containerHeightPx = coords.size.height.toFloat()
                if (containerHeightPx > 0f && badgeLocalCenterYPx > 0f) {
                    badgeCenterYOffsetPx = (columnTopPx + badgeLocalCenterYPx) - containerHeightPx * 0.5f
                }
            }
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        // Minimal GPU Canvas rendering only the soft blue ambient glow & floor shadow
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("splash_energy_canvas")
        ) {
            val cx = size.width * 0.5f
            val cy = if (badgeCenterYOffsetPx != 0f) {
                size.height * 0.5f + badgeCenterYOffsetPx
            } else {
                size.height * 0.5f - 32.dp.toPx()
            }
            val glowRadius = (minOf(size.width, size.height) * 0.28f)
                .coerceIn(88.dp.toPx(), 148.dp.toPx())
            val badgeRadius = 39.dp.toPx()

            if (glowAlpha > 0.01f) {
                val unitScale = (glowRadius * glowScale) / 100f
                translate(left = cx, top = cy) {
                    scale(scale = unitScale, pivot = Offset.Zero) {
                        drawCircle(
                            brush = unitGlowBrush,
                            radius = 100f,
                            center = Offset.Zero,
                            alpha = glowAlpha
                        )
                    }
                }
            }

            if (shadowAlpha > 0.01f) {
                val unitScale = (badgeRadius * 1.24f) / 100f
                translate(left = cx, top = cy + 7.dp.toPx()) {
                    scale(scale = unitScale, pivot = Offset.Zero) {
                        drawCircle(
                            brush = unitBadgeShadowBrush,
                            radius = 100f,
                            center = Offset.Zero,
                            alpha = shadowAlpha
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.onGloballyPositioned { coords ->
                columnTopPx = coords.positionInParent().y
                if (containerHeightPx > 0f && badgeLocalCenterYPx > 0f) {
                    badgeCenterYOffsetPx = (columnTopPx + badgeLocalCenterYPx) - containerHeightPx * 0.5f
                }
            }
        ) {
            // Existing Mix Video circular logo (unchanged size, gradient, and Play symbol)
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .onGloballyPositioned { coords ->
                        badgeLocalCenterYPx = coords.positionInParent().y + coords.size.height * 0.5f
                        if (containerHeightPx > 0f) {
                            badgeCenterYOffsetPx = (columnTopPx + badgeLocalCenterYPx) - containerHeightPx * 0.5f
                        }
                    }
                    .graphicsLayer {
                        alpha = logoAlpha
                        scaleX = logoScale
                        scaleY = logoScale
                        cameraDistance = 12f * density
                        rotationY = logoRotY
                        rotationX = logoRotX
                    }
                    .clip(CircleShape)
                    .background(badgeGradient)
                    .testTag("splash_logo_icon"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Mix Video",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )

                // Subtle sheen gliding calmly across the logo during the 1–2s 3D rotation
                val allowSheen = tier == MotionPerformanceTier.HIGH || tier == MotionPerformanceTier.MID
                if (allowSheen && rotBell > 0.01f) {
                    val sheenX = composeLerp(-78f, 78f, rotT)
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .height(140.dp)
                            .graphicsLayer {
                                alpha = rotBell * 0.65f
                                translationX = sheenX.dp.toPx()
                                rotationZ = 22f
                            }
                            .background(sheenBrush)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 2–3s: Clean smooth reveal of "Mix Video" below the logo (pure GPU transforms)
            Text(
                text = "Mix Video",
                color = SplashRoyalBlueDeep,
                fontFamily = LocalAppFontFamily.current,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = textProgress
                        translationY = (1f - textProgress) * 14.dp.toPx()
                        val ts = composeLerp(0.965f, 1f, textProgress)
                        scaleX = ts
                        scaleY = ts
                    }
                    .testTag("splash_title")
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Subtle blue loading indicator only if initialization is still running after 4s
            if (showStage6Loader) {
                val loaderAnim = rememberInfiniteTransition(label = "splash_stage6_loader")
                val pillOffset by loaderAnim.animateFloat(
                    initialValue = 0f,
                    targetValue = 44f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "splash_loader_x"
                )
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(SplashLightBlue)
                        .testTag("splash_loading_indicator"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .offset(x = if (isReducedMotion) 22.dp else pillOffset.dp)
                            .width(28.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(SplashRoyalBlue)
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(3.dp))
            }
        }
    }
}
