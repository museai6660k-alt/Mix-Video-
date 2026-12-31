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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.cos
import kotlin.math.sin

const val SPLASH_DURATION_MS = 1800L

private val SplashPureWhite = Color(0xFFFFFFFF)
private val SplashLightBlue = Color(0xFFEAF4FF)
private val SplashRoyalBlueDeep = Color(0xFF1D4ED8)
private val SplashRoyalBlue = Color(0xFF2563EB)
private val SplashElectricBlue = Color(0xFF00A2FF)

private fun composeSmoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

private fun composeLerp(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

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

    val badgeGradient = remember {
        Brush.linearGradient(
            colors = listOf(SplashElectricBlue, SplashRoyalBlue, SplashRoyalBlueDeep)
        )
    }
    // Cached unit-radius brushes (drawn at origin via translate/scale): zero per-frame allocations.
    val unitHaloBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0f to SplashLightBlue.copy(alpha = 0.88f),
                0.55f to SplashLightBlue.copy(alpha = 0.42f),
                1f to Color.Transparent
            ),
            center = Offset.Zero,
            radius = 100f
        )
    }
    val unitBadgeShadowBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0f to SplashRoyalBlueDeep.copy(alpha = 0.26f),
                0.62f to SplashRoyalBlue.copy(alpha = 0.10f),
                1f to Color.Transparent
            ),
            center = Offset.Zero,
            radius = 100f
        )
    }
    val sweepBrush = remember {
        Brush.sweepGradient(
            0f to SplashRoyalBlueDeep,
            0.25f to SplashElectricBlue,
            0.42f to Color.White,
            0.68f to SplashRoyalBlue,
            1f to SplashRoyalBlueDeep
        )
    }
    val sheenBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.72f),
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
    val logoAlpha = if (tier == MotionPerformanceTier.REDUCED) 1f else composeSmoothStep(0.48f, 0.70f, p)
    val logoSettle = if (tier == MotionPerformanceTier.REDUCED) 1f else composeSmoothStep(0.48f, 0.84f, p)
    val microPeak = if (tier == MotionPerformanceTier.REDUCED) 0f else (sin(logoSettle * PI) * 0.015).toFloat()
    val logoScale = composeLerp(0.80f, 1f, logoSettle) + microPeak
    val textProgress = if (tier == MotionPerformanceTier.REDUCED) 1f else composeSmoothStep(0.65f, 0.90f, p)

    val showStage6Loader = animationFinished && !isHomeContentReady

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SplashPureWhite)
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        // GPU 2.5D Canvas for Stage 1 (Blue Energy Ignition), Stage 2 (2.5D Energy Ring), Stage 3 (Light Streaks)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("splash_energy_canvas")
        ) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f - 24.dp.toPx()
            val maxRingRadius = (minOf(size.width, size.height) * 0.16f)
                .coerceIn(50.dp.toPx(), 74.dp.toPx())
            val badgeRadius = 39.dp.toPx()

            if (tier == MotionPerformanceTier.REDUCED || p >= 0.995f) {
                translate(left = cx, top = cy) {
                    val haloUnitScale = (badgeRadius * 1.55f) / 100f
                    scale(scale = haloUnitScale, pivot = Offset.Zero) {
                        drawCircle(brush = unitHaloBrush, radius = 100f, center = Offset.Zero, alpha = 0.7f)
                    }
                    translate(top = 6.dp.toPx()) {
                        val shadowUnitScale = (badgeRadius * 1.24f) / 100f
                        scale(scale = shadowUnitScale, pivot = Offset.Zero) {
                            drawCircle(brush = unitBadgeShadowBrush, radius = 100f, center = Offset.Zero, alpha = 0.7f)
                        }
                    }
                }
                return@Canvas
            }

            // Ambient #EAF4FF halo using cached unit brush scaled cleanly on GPU
            val haloAlpha = composeSmoothStep(0.01f, 0.14f, p) *
                (1f - 0.28f * composeSmoothStep(0.70f, 0.98f, p))
            val haloScale = 0.28f + 0.72f * composeSmoothStep(0.02f, 0.56f, p)
            if (haloAlpha > 0.01f) {
                val unitScale = (maxRingRadius * 1.65f * haloScale) / 100f
                translate(left = cx, top = cy) {
                    scale(scale = unitScale, pivot = Offset.Zero) {
                        drawCircle(
                            brush = unitHaloBrush,
                            radius = 100f,
                            center = Offset.Zero,
                            alpha = haloAlpha
                        )
                    }
                }
            }

            // Stage 1: Blue energy point expanding cleanly from white
            val pointAlpha = composeSmoothStep(0.0f, 0.09f, p) * (1f - composeSmoothStep(0.16f, 0.29f, p))
            if (pointAlpha > 0.01f) {
                val ptR = composeLerp(2.5.dp.toPx(), 10.5.dp.toPx(), composeSmoothStep(0.0f, 0.22f, p))
                drawCircle(
                    color = SplashRoyalBlue.copy(alpha = 0.42f * pointAlpha),
                    radius = ptR * 1.65f,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = SplashElectricBlue.copy(alpha = pointAlpha),
                    radius = ptR,
                    center = Offset(cx, cy)
                )
            }

            // Stage 1 -> Stage 2: Lightweight GPU 2.5D tilted rotating energy ring
            val ringExpand = composeSmoothStep(0.06f, 0.26f, p)
            val ringAlpha = composeSmoothStep(0.06f, 0.16f, p) * (1f - composeSmoothStep(0.54f, 0.72f, p))
            val ringR = composeLerp(6.dp.toPx(), maxRingRadius, ringExpand)
            if (ringAlpha > 0.01f && ringR > 1f) {
                val tiltPhase = composeSmoothStep(0.16f, 0.58f, p)
                val perspectiveYScale = if (tier == MotionPerformanceTier.LOW) {
                    0.82f
                } else {
                    composeLerp(0.46f, 0.88f, tiltPhase)
                }
                val yawTiltDeg = if (tier == MotionPerformanceTier.LOW) 0f else composeLerp(-18f, 14f, tiltPhase)
                val spinDeg = p * 460f

                if (tier == MotionPerformanceTier.HIGH || tier == MotionPerformanceTier.MID) {
                    val sw = ringR * 1.88f
                    val sh = ringR * 0.40f
                    drawOval(
                        color = SplashRoyalBlueDeep.copy(alpha = 0.12f * ringAlpha * tiltPhase),
                        topLeft = Offset(cx - sw * 0.5f, cy + ringR * 0.86f - sh * 0.5f),
                        size = Size(sw, sh)
                    )
                }

                // Pure 2.5D GPU transform stack: rotate(yaw) -> scale(1, yScale) -> rotate(spin) -> drawCircle
                translate(left = cx, top = cy) {
                    rotate(degrees = yawTiltDeg, pivot = Offset.Zero) {
                        scale(scaleX = 1f, scaleY = perspectiveYScale, pivot = Offset.Zero) {
                            rotate(degrees = spinDeg, pivot = Offset.Zero) {
                                drawCircle(
                                    color = SplashLightBlue.copy(alpha = 0.65f * ringAlpha),
                                    radius = ringR,
                                    center = Offset.Zero,
                                    style = Stroke(width = 9.5.dp.toPx())
                                )
                                drawCircle(
                                    brush = sweepBrush,
                                    radius = ringR,
                                    center = Offset.Zero,
                                    alpha = ringAlpha,
                                    style = Stroke(width = 4.0.dp.toPx())
                                )
                                if (tier != MotionPerformanceTier.LOW) {
                                    val arcTopLeft = Offset(-ringR, -ringR)
                                    val arcSize = Size(ringR * 2f, ringR * 2f)
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.82f * ringAlpha),
                                        startAngle = -28f,
                                        sweepAngle = 64f,
                                        useCenter = false,
                                        topLeft = arcTopLeft,
                                        size = arcSize,
                                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        color = SplashLightBlue.copy(alpha = 0.72f * ringAlpha),
                                        startAngle = 152f,
                                        sweepAngle = 40f,
                                        useCenter = false,
                                        topLeft = arcTopLeft,
                                        size = arcSize,
                                        style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Stage 3: Lightweight orbital light streaks converging into center logo
            val streakAlpha = composeSmoothStep(0.32f, 0.42f, p) * (1f - composeSmoothStep(0.64f, 0.76f, p))
            if (streakAlpha > 0.01f) {
                val streakCount = when (tier) {
                    MotionPerformanceTier.HIGH -> 5
                    MotionPerformanceTier.MID -> 4
                    MotionPerformanceTier.LOW -> 2
                    MotionPerformanceTier.REDUCED -> 0
                }
                val converge = composeSmoothStep(0.35f, 0.68f, p)
                val orbitShift = composeSmoothStep(0.32f, 0.72f, p) * 2.5f * PI.toFloat()
                val tiltCompress = composeLerp(0.68f, 0.96f, converge)
                val invCount = (2f * PI.toFloat()) / streakCount.coerceAtLeast(1)
                val glowWidth = 5.5.dp.toPx()
                val coreWidth = 2.8.dp.toPx()
                val sparkRadius = 2.5.dp.toPx()

                for (i in 0 until streakCount) {
                    val headAngle = (i * invCount) + orbitShift
                    val headR = composeLerp(maxRingRadius, 6.dp.toPx(), converge)
                    val hx = cx + cos(headAngle) * headR
                    val hy = cy + sin(headAngle) * headR * tiltCompress

                    val tailAngle = headAngle - composeLerp(0.72f, 0.26f, converge)
                    val tailR = (headR + composeLerp(6.dp.toPx(), 22.dp.toPx(), converge))
                        .coerceAtMost(maxRingRadius * 1.12f)
                    val tx = cx + cos(tailAngle) * tailR
                    val ty = cy + sin(tailAngle) * tailR * tiltCompress

                    val coreColor = if (i % 2 == 0) SplashElectricBlue else SplashRoyalBlue

                    drawLine(
                        color = SplashLightBlue.copy(alpha = 0.56f * streakAlpha),
                        start = Offset(tx, ty),
                        end = Offset(hx, hy),
                        strokeWidth = glowWidth,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = coreColor.copy(alpha = 0.94f * streakAlpha),
                        start = Offset(tx, ty),
                        end = Offset(hx, hy),
                        strokeWidth = coreWidth,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f * streakAlpha),
                        radius = sparkRadius,
                        center = Offset(hx, hy)
                    )
                }
            }

            // Soft badge floor shadow rendered directly in Canvas (avoids dynamic view shadowAllocation)
            if (logoAlpha > 0.02f) {
                val shadowScale = composeLerp(0.80f, 1f, logoSettle)
                val unitScale = (badgeRadius * 1.24f * shadowScale) / 100f
                translate(left = cx, top = cy + 6.dp.toPx() * logoSettle) {
                    scale(scale = unitScale, pivot = Offset.Zero) {
                        drawCircle(
                            brush = unitBadgeShadowBrush,
                            radius = 100f,
                            center = Offset.Zero,
                            alpha = logoAlpha * 0.72f
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Stage 4: Original Mix Video circular logo with pure white Play symbol + smooth 2.5D settle
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .graphicsLayer {
                        alpha = logoAlpha
                        scaleX = logoScale
                        scaleY = logoScale
                    }
                    .clip(CircleShape)
                    .background(badgeGradient)
                    .testTag("splash_logo_icon"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "MIX VIDEO",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )

                // Diagonal light sweep across completed logo (skipped on LOW/REDUCED tiers)
                val sheenAlpha = if (tier == MotionPerformanceTier.REDUCED || tier == MotionPerformanceTier.LOW) {
                    0f
                } else {
                    composeSmoothStep(0.60f, 0.68f, p) * (1f - composeSmoothStep(0.75f, 0.84f, p))
                }
                if (sheenAlpha > 0.01f) {
                    val sheenX = composeLerp(-78f, 78f, composeSmoothStep(0.60f, 0.84f, p))
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(140.dp)
                            .graphicsLayer {
                                alpha = sheenAlpha
                                translationX = sheenX.dp.toPx()
                                rotationZ = 24f
                            }
                            .background(sheenBrush)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Stage 5: Bold Royal Blue "MIX VIDEO" reveal with smooth fade-in & slight upward motion
            Text(
                text = "MIX VIDEO",
                color = SplashRoyalBlueDeep,
                fontFamily = LocalAppFontFamily.current,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.0.sp,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = textProgress
                        translationY = (1f - textProgress) * 12.dp.toPx()
                    }
                    .testTag("splash_title")
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Stage 6: Subtle blue loading indicator only if initialization is still running after 1.8s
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
