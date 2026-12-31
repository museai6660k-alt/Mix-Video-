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
    val ambientShadow = remember { SplashRoyalBlueDeep.copy(alpha = 0.35f) }
    val spotShadow = remember { SplashRoyalBlue.copy(alpha = 0.45f) }
    val haloBrushStops = remember {
        arrayOf(
            0f to SplashLightBlue.copy(alpha = 0.92f),
            0.55f to SplashLightBlue.copy(alpha = 0.45f),
            1f to Color.Transparent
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
    val microPeak = if (tier == MotionPerformanceTier.REDUCED) 0f else (sin(logoSettle * PI) * 0.018).toFloat()
    val logoScale = composeLerp(0.78f, 1f, logoSettle) + microPeak
    val textProgress = if (tier == MotionPerformanceTier.REDUCED) 1f else composeSmoothStep(0.65f, 0.90f, p)

    val showStage6Loader = animationFinished && !isHomeContentReady

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SplashPureWhite)
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        // GPU Canvas for Stage 1 (Blue Energy Ignition), Stage 2 (3D Energy Ring), Stage 3 (Light Streaks)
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
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = haloBrushStops,
                        center = Offset(cx, cy),
                        radius = badgeRadius * 1.65f
                    ),
                    radius = badgeRadius * 1.65f,
                    center = Offset(cx, cy),
                    alpha = 0.7f
                )
                return@Canvas
            }

            // Ambient #EAF4FF halo
            val haloAlpha = composeSmoothStep(0.01f, 0.14f, p) *
                (1f - 0.32f * composeSmoothStep(0.70f, 0.98f, p))
            val haloScale = 0.25f + 0.85f * composeSmoothStep(0.02f, 0.58f, p)
            if (haloAlpha > 0.01f) {
                val r = maxRingRadius * 1.75f * haloScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = haloBrushStops,
                        center = Offset(cx, cy),
                        radius = r.coerceAtLeast(1f)
                    ),
                    radius = r,
                    center = Offset(cx, cy),
                    alpha = haloAlpha
                )
            }

            // Stage 1: Blue energy point expanding cleanly from white
            val pointAlpha = composeSmoothStep(0.0f, 0.09f, p) * (1f - composeSmoothStep(0.16f, 0.30f, p))
            if (pointAlpha > 0.01f) {
                val ptR = composeLerp(2.5.dp.toPx(), 11.dp.toPx(), composeSmoothStep(0.0f, 0.22f, p))
                drawCircle(
                    color = SplashRoyalBlue.copy(alpha = 0.45f * pointAlpha),
                    radius = ptR * 1.75f,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = SplashElectricBlue.copy(alpha = pointAlpha),
                    radius = ptR,
                    center = Offset(cx, cy)
                )
            }

            // Stage 1 -> Stage 2: 3D tilted rotating energy ring
            val ringExpand = composeSmoothStep(0.06f, 0.26f, p)
            val ringAlpha = composeSmoothStep(0.06f, 0.16f, p) * (1f - composeSmoothStep(0.54f, 0.72f, p))
            val ringR = composeLerp(6.dp.toPx(), maxRingRadius, ringExpand)
            if (ringAlpha > 0.01f && ringR > 1f) {
                val tiltPhase = composeSmoothStep(0.16f, 0.58f, p)
                val perspectiveYScale = if (tier == MotionPerformanceTier.LOW) {
                    0.82f
                } else {
                    composeLerp(0.42f, 0.88f, tiltPhase)
                }
                val yawTiltDeg = if (tier == MotionPerformanceTier.LOW) 0f else composeLerp(-16f, 12f, tiltPhase)
                val spinDeg = p * 480f

                // Soft elliptical shadow beneath 3D ring on HIGH/MID
                if (tier == MotionPerformanceTier.HIGH || tier == MotionPerformanceTier.MID) {
                    val sw = ringR * 1.92f
                    val sh = ringR * 0.44f
                    drawOval(
                        color = SplashRoyalBlueDeep.copy(alpha = 0.14f * ringAlpha * tiltPhase),
                        topLeft = Offset(cx - sw * 0.5f, cy + ringR * 0.85f - sh * 0.5f),
                        size = Size(sw, sh)
                    )
                }

                val rx = ringR
                val ry = ringR * perspectiveYScale
                val ovalTopLeft = Offset(cx - rx, cy - ry)
                val ovalSize = Size(rx * 2f, ry * 2f)

                rotate(degrees = yawTiltDeg, pivot = Offset(cx, cy)) {
                    drawOval(
                        color = SplashLightBlue.copy(alpha = 0.75f * ringAlpha),
                        topLeft = ovalTopLeft,
                        size = ovalSize,
                        style = Stroke(width = 11.dp.toPx())
                    )
                    drawOval(
                        brush = sweepBrush,
                        topLeft = ovalTopLeft,
                        size = ovalSize,
                        alpha = ringAlpha,
                        style = Stroke(width = 4.2.dp.toPx())
                    )
                    if (tier != MotionPerformanceTier.LOW) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.84f * ringAlpha),
                            startAngle = spinDeg - 28f,
                            sweepAngle = 68f,
                            useCenter = false,
                            topLeft = ovalTopLeft,
                            size = ovalSize,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = SplashLightBlue.copy(alpha = 0.75f * ringAlpha),
                            startAngle = spinDeg + 152f,
                            sweepAngle = 44f,
                            useCenter = false,
                            topLeft = ovalTopLeft,
                            size = ovalSize,
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // Stage 3: Cinematic orbital light streaks converging into center logo
            val streakAlpha = composeSmoothStep(0.32f, 0.42f, p) * (1f - composeSmoothStep(0.64f, 0.76f, p))
            if (streakAlpha > 0.01f) {
                val streakCount = when (tier) {
                    MotionPerformanceTier.HIGH -> 6
                    MotionPerformanceTier.MID -> 4
                    MotionPerformanceTier.LOW -> 2
                    MotionPerformanceTier.REDUCED -> 0
                }
                val converge = composeSmoothStep(0.35f, 0.68f, p)
                val orbitShift = composeSmoothStep(0.32f, 0.72f, p) * 2.6f * PI.toFloat()
                val tiltCompress = composeLerp(0.68f, 0.96f, converge)

                for (i in 0 until streakCount) {
                    val baseAngle = i * (2f * PI.toFloat() / streakCount)
                    val headAngle = baseAngle + orbitShift
                    val headR = composeLerp(maxRingRadius, 5.dp.toPx(), converge)
                    val hx = cx + cos(headAngle) * headR
                    val hy = cy + sin(headAngle) * headR * tiltCompress

                    val tailAngle = headAngle - composeLerp(0.75f, 0.28f, converge)
                    val tailR = (headR + composeLerp(6.dp.toPx(), 24.dp.toPx(), converge))
                        .coerceAtMost(maxRingRadius * 1.15f)
                    val tx = cx + cos(tailAngle) * tailR
                    val ty = cy + sin(tailAngle) * tailR * tiltCompress

                    val mx = cx + cos((headAngle + tailAngle) * 0.5f) * (headR + tailR) * 0.52f
                    val my = cy + sin((headAngle + tailAngle) * 0.5f) * (headR + tailR) * 0.52f * tiltCompress

                    val glowWidth = 7.dp.toPx()
                    val coreWidth = 3.2.dp.toPx()
                    val coreColor = if (i % 2 == 0) SplashElectricBlue else SplashRoyalBlue

                    drawLine(
                        color = SplashLightBlue.copy(alpha = 0.65f * streakAlpha),
                        start = Offset(tx, ty),
                        end = Offset(mx, my),
                        strokeWidth = glowWidth,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = SplashLightBlue.copy(alpha = 0.65f * streakAlpha),
                        start = Offset(mx, my),
                        end = Offset(hx, hy),
                        strokeWidth = glowWidth,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = coreColor.copy(alpha = 0.95f * streakAlpha),
                        start = Offset(tx, ty),
                        end = Offset(mx, my),
                        strokeWidth = coreWidth,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = coreColor.copy(alpha = 0.95f * streakAlpha),
                        start = Offset(mx, my),
                        end = Offset(hx, hy),
                        strokeWidth = coreWidth,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f * streakAlpha),
                        radius = 2.8.dp.toPx(),
                        center = Offset(hx, hy)
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Stage 4: Original Mix Video circular logo with pure white Play symbol + subtle 3D settle & light sweep
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .graphicsLayer {
                        alpha = logoAlpha
                        scaleX = logoScale
                        scaleY = logoScale
                        if (tier == MotionPerformanceTier.HIGH || tier == MotionPerformanceTier.MID) {
                            cameraDistance = 16f * density
                            rotationX = (1f - logoSettle) * 14f
                            rotationY = (1f - logoSettle) * -10f
                        }
                        if (logoAlpha > 0.1f) {
                            shadowElevation = 16f
                            shape = CircleShape
                            ambientShadowColor = ambientShadow
                            spotShadowColor = spotShadow
                        }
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

                // Diagonal light sweep across completed logo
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
