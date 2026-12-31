package com.example.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val PressDownSpec = tween<Float>(durationMillis = 85, easing = FastOutSlowInEasing)
private val ReleaseSpringSpec = spring<Float>(
    dampingRatio = 0.62f,
    stiffness = Spring.StiffnessMediumLow
)

/**
 * Provides whether Android's Reduce Motion accessibility preference is active
 * (Settings.Global.ANIMATOR_DURATION_SCALE == 0f).
 */
val LocalReducedMotion = compositionLocalOf { false }

internal fun readReducedMotionSetting(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
} catch (_: Exception) {
    false
}

@Composable
fun rememberIsReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var reducedMotion by remember(context) {
        mutableStateOf(readReducedMotionSetting(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reducedMotion = readReducedMotionSetting(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return reducedMotion
}

/**
 * Presets for subtle, GPU-accelerated 3D press/tilt/depth micro-animations.
 * Resting state is exact identity (scale=1f, rotationX=0f, translationY=0f).
 */
enum class Press3DStyle(
    val pressedScale: Float,
    val pressedRotationX: Float,
    val pressedTranslationYDp: Float
) {
    BUTTON(pressedScale = 0.945f, pressedRotationX = 4.5f, pressedTranslationYDp = 1.0f),
    ICON(pressedScale = 0.88f, pressedRotationX = 6.0f, pressedTranslationYDp = 0.75f),
    CARD(pressedScale = 0.975f, pressedRotationX = 2.0f, pressedTranslationYDp = 1.0f),
    MENU_ITEM(pressedScale = 0.965f, pressedRotationX = 3.0f, pressedTranslationYDp = 0.5f),
    PRIMARY_FAB(pressedScale = 0.91f, pressedRotationX = 5.5f, pressedTranslationYDp = 1.5f)
}

fun themeMotionShadowColor(theme: AppThemeColors): Color =
    if (theme.isDark) Color(0x8A000000) else Color(0x1E0F1B2D)

fun themeMotionSpotColor(theme: AppThemeColors): Color =
    if (theme.isDark) Color(0x3838B6FF) else Color(0x2800A2FF)

/**
 * Applies a lightweight, non-consuming, GPU-only 3D press & spring-release animation.
 *
 * - Observes pointer events on [PointerEventPass.Initial] without calling consume(),
 *   preserving exact ripple, click, long-press, focus, and accessibility behavior.
 * - Reads the animated progress inside [graphicsLayer] only, avoiding per-frame recomposition.
 * - Pass [shadowShape] only for surfaced shapes (never transparent icons) to avoid box halos.
 * - Respects [LocalReducedMotion] by becoming a no-op when disabled.
 */
@Composable
fun Modifier.press3D(
    style: Press3DStyle = Press3DStyle.BUTTON,
    enabled: Boolean = true,
    shadowShape: Shape? = null,
    restingElevation: Dp = 0.dp,
    pressedElevation: Dp = 0.dp
): Modifier {
    if (!enabled || LocalReducedMotion.current) {
        return this
    }

    val progress = remember { Animatable(0f) }

    val ambientColor: Color
    val spotColor: Color
    if (shadowShape != null) {
        val theme = LocalThemeColors.current
        ambientColor = remember(theme.isDark) { themeMotionShadowColor(theme) }
        spotColor = remember(theme.isDark) { themeMotionSpotColor(theme) }
    } else {
        ambientColor = Color.Transparent
        spotColor = Color.Transparent
    }

    return this
        .pointerInput(style) {
            val maxSlopSq = viewConfiguration.touchSlop * viewConfiguration.touchSlop
            coroutineScope {
                val animScope = this
                var activeAnim: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    val downPos = down.position
                    activeAnim?.cancel()
                    activeAnim = animScope.launch {
                        progress.animateTo(
                            targetValue = 1f,
                            animationSpec = PressDownSpec
                        )
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pointer = event.changes.firstOrNull { it.id == down.id }
                            if (pointer == null || !pointer.pressed) {
                                break
                            }
                            val dx = pointer.position.x - downPos.x
                            val dy = pointer.position.y - downPos.y
                            if (dx * dx + dy * dy > maxSlopSq) {
                                break
                            }
                        }
                    } finally {
                        activeAnim?.cancel()
                        activeAnim = animScope.launch {
                            progress.animateTo(
                                targetValue = 0f,
                                animationSpec = ReleaseSpringSpec
                            )
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            val p = progress.value
            if (p <= 0.001f) {
                scaleX = 1f
                scaleY = 1f
                rotationX = 0f
                translationY = 0f
                if (shadowShape != null) {
                    shape = shadowShape
                    clip = false
                    shadowElevation = restingElevation.toPx().coerceAtLeast(0f)
                    ambientShadowColor = ambientColor
                    spotShadowColor = spotColor
                }
            } else {
                val scale = 1f - (1f - style.pressedScale) * p
                scaleX = scale
                scaleY = scale
                rotationX = style.pressedRotationX * p
                translationY = style.pressedTranslationYDp.dp.toPx() * p
                cameraDistance = 12f * density
                if (shadowShape != null) {
                    shape = shadowShape
                    clip = false
                    val restPx = restingElevation.toPx()
                    val pressPx = pressedElevation.toPx()
                    shadowElevation = (restPx + (pressPx - restPx) * p).coerceAtLeast(0f)
                    ambientShadowColor = ambientColor
                    spotShadowColor = spotColor
                }
            }
        }
}

/**
 * One-shot smooth 3D depth, scale, and fade entry animation for popup dialogs, sheets, and panels.
 * Runs exclusively on the GPU [graphicsLayer] and reaches exact resting identity after ~190ms.
 * Respects [LocalReducedMotion] by becoming a no-op when disabled.
 */
@Composable
fun Modifier.panel3DEnter(key: Any = Unit): Modifier {
    if (LocalReducedMotion.current) {
        return this
    }

    val progress = remember(key) { Animatable(0f) }

    LaunchedEffect(key) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
        )
    }

    return this.graphicsLayer {
        val p = progress.value
        val inv = 1f - p
        alpha = p
        val scale = 0.93f + 0.07f * p
        scaleX = scale
        scaleY = scale
        rotationX = inv * 4.5f
        translationY = inv * 10.dp.toPx()
        cameraDistance = 12f * density
    }
}
