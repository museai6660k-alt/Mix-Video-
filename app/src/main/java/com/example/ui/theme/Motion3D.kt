package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val SmoothDecelEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val PressDownHighSpec = tween<Float>(durationMillis = 58, easing = FastOutSlowInEasing)
private val PressDownLowSpec = tween<Float>(durationMillis = 44, easing = FastOutSlowInEasing)
private val ReleaseSpringHighSpec = spring<Float>(
    dampingRatio = 0.92f,
    stiffness = 1000f
)
private val ReleaseSpringMidSpec = tween<Float>(durationMillis = 120, easing = SmoothDecelEasing)
private val ReleaseLowSpec = tween<Float>(durationMillis = 85, easing = SmoothDecelEasing)

/**
 * Hardware-adaptive motion fidelity tier.
 */
enum class MotionPerformanceTier {
    HIGH,
    MID,
    LOW,
    REDUCED
}

/**
 * Provides whether Android's Reduce Motion accessibility preference is active
 * (Settings.Global.ANIMATOR_DURATION_SCALE == 0f).
 */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * Provides the adaptive device motion tier for scaling 3D perspective & shadows cleanly.
 */
val LocalMotionTier = compositionLocalOf { MotionPerformanceTier.HIGH }

internal fun readReducedMotionSetting(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
} catch (_: Exception) {
    false
}

object DeviceMotionProfile {
    fun classify(
        totalRamMb: Long,
        cpuCores: Int,
        isLowRamDevice: Boolean,
        isReducedMotion: Boolean
    ): MotionPerformanceTier {
        if (isReducedMotion) return MotionPerformanceTier.REDUCED
        if (isLowRamDevice) return MotionPerformanceTier.LOW
        if (totalRamMb in 1L until 3072L || cpuCores <= 4) return MotionPerformanceTier.LOW
        if (totalRamMb in 1L until 5632L) return MotionPerformanceTier.MID
        return MotionPerformanceTier.HIGH
    }

    fun resolve(context: Context, isReducedMotion: Boolean = readReducedMotionSetting(context)): MotionPerformanceTier {
        if (isReducedMotion) return MotionPerformanceTier.REDUCED
        val am = try {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        } catch (_: Exception) {
            null
        }
        val isLowRam = try {
            am?.isLowRamDevice == true
        } catch (_: Exception) {
            false
        }
        val totalRamMb = try {
            if (am != null) {
                val memInfo = ActivityManager.MemoryInfo()
                am.getMemoryInfo(memInfo)
                memInfo.totalMem / (1024L * 1024L)
            } else {
                0L
            }
        } catch (_: Exception) {
            0L
        }
        val cores = try {
            Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        } catch (_: Exception) {
            4
        }
        return classify(
            totalRamMb = totalRamMb,
            cpuCores = cores,
            isLowRamDevice = isLowRam,
            isReducedMotion = false
        )
    }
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

@Composable
fun rememberDeviceMotionTier(
    reducedMotion: Boolean = rememberIsReducedMotionEnabled()
): MotionPerformanceTier {
    val context = LocalContext.current
    return remember(context, reducedMotion) {
        DeviceMotionProfile.resolve(context, isReducedMotion = reducedMotion)
    }
}

/**
 * Presets for subtle, GPU-accelerated 3D press/depth micro-animations.
 * Resting state is exact identity (scale=1f, rotationX=0f, translationY=0f).
 */
enum class Press3DStyle(
    val pressedScale: Float,
    val pressedRotationX: Float,
    val pressedTranslationYDp: Float
) {
    BUTTON(pressedScale = 0.948f, pressedRotationX = 2.4f, pressedTranslationYDp = 1.0f),
    ICON(pressedScale = 0.94f, pressedRotationX = 1.8f, pressedTranslationYDp = 0.6f),
    CARD(pressedScale = 0.968f, pressedRotationX = 1.6f, pressedTranslationYDp = 0.8f),
    MENU_ITEM(pressedScale = 0.968f, pressedRotationX = 1.4f, pressedTranslationYDp = 0.5f),
    PRIMARY_FAB(pressedScale = 0.94f, pressedRotationX = 2.6f, pressedTranslationYDp = 1.1f),
    NAV_TAB(pressedScale = 0.942f, pressedRotationX = 2.0f, pressedTranslationYDp = 0.7f)
}

fun themeMotionShadowColor(theme: AppThemeColors): Color =
    if (theme.isDark) Color(0x8A000000) else Color(0x1E0F1B2D)

fun themeMotionSpotColor(theme: AppThemeColors): Color =
    if (theme.isDark) Color(0x3838B6FF) else Color(0x2800A2FF)

/**
 * Applies a zero-allocation-at-rest, non-consuming, GPU-only 3D press & spring-release animation.
 *
 * - Implemented as a pure [ModifierNodeElement] so lazy lists and buttons incur zero slot-table,
 *   coroutine, or `Animatable` overhead while idle or scrolling.
 * - Observes pointer events on [PointerEventPass.Initial] without calling `consume()`,
 *   preserving immediate click, long-click, scroll, slider drag, ripple, and test behavior.
 * - Scales 3D perspective (`rotationX` + `cameraDistance`), shadow elevation, and spring physics
 *   automatically according to [LocalMotionTier] and [LocalReducedMotion].
 */
fun Modifier.press3D(
    style: Press3DStyle = Press3DStyle.BUTTON,
    enabled: Boolean = true,
    shadowShape: Shape? = null,
    restingElevation: Dp = 0.dp,
    pressedElevation: Dp = 0.dp
): Modifier = this.then(
    Press3DElement(
        style = style,
        enabled = enabled,
        shadowShape = shadowShape,
        restingElevation = restingElevation,
        pressedElevation = pressedElevation
    )
)

private data class Press3DElement(
    val style: Press3DStyle,
    val enabled: Boolean,
    val shadowShape: Shape?,
    val restingElevation: Dp,
    val pressedElevation: Dp
) : ModifierNodeElement<Press3DNode>() {
    override fun create(): Press3DNode = Press3DNode(
        style = style,
        enabled = enabled,
        shadowShape = shadowShape,
        restingElevation = restingElevation,
        pressedElevation = pressedElevation
    )

    override fun update(node: Press3DNode) {
        node.updateParams(
            style = style,
            enabled = enabled,
            shadowShape = shadowShape,
            restingElevation = restingElevation,
            pressedElevation = pressedElevation
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "press3D"
        properties["style"] = style
        properties["enabled"] = enabled
        properties["restingElevation"] = restingElevation
        properties["pressedElevation"] = pressedElevation
    }
}

private class Press3DNode(
    private var style: Press3DStyle,
    private var enabled: Boolean,
    private var shadowShape: Shape?,
    private var restingElevation: Dp,
    private var pressedElevation: Dp
) : Modifier.Node(),
    PointerInputModifierNode,
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private var progress: Float = 0f
    private var tiltDirection: Float = -0.8f
    private var activePointerId: PointerId? = null
    private var downPosition: Offset = Offset.Zero
    private var animatable: Animatable<Float, *>? = null
    private var animJob: Job? = null

    fun updateParams(
        style: Press3DStyle,
        enabled: Boolean,
        shadowShape: Shape?,
        restingElevation: Dp,
        pressedElevation: Dp
    ) {
        val wasEnabled = this.enabled
        this.style = style
        this.enabled = enabled
        this.shadowShape = shadowShape
        this.restingElevation = restingElevation
        this.pressedElevation = pressedElevation
        if (wasEnabled && !enabled) {
            activePointerId = null
            if (progress > 0f) {
                animateProgress(target = 0f, tier = MotionPerformanceTier.LOW)
            }
        }
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        activePointerId = null
        progress = 0f
        animatable = null
    }

    override fun onCancelPointerInput() {
        if (activePointerId != null || progress > 0f) {
            activePointerId = null
            val tier = if (isAttached) currentValueOf(LocalMotionTier) else MotionPerformanceTier.LOW
            animateProgress(target = 0f, tier = tier)
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        if (pass != PointerEventPass.Initial || !enabled || !isAttached) return
        val reduced = currentValueOf(LocalReducedMotion)
        val tier = currentValueOf(LocalMotionTier)
        if (reduced || tier == MotionPerformanceTier.REDUCED) {
            if (progress != 0f) {
                progress = 0f
                invalidatePlacement()
            }
            activePointerId = null
            return
        }

        val currentId = activePointerId
        if (currentId == null) {
            val down = pointerEvent.changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: return
            activePointerId = down.id
            downPosition = down.position
            tiltDirection = if (bounds.height > 0) {
                val normalizedY = ((down.position.y / bounds.height.toFloat()) - 0.5f).coerceIn(-0.5f, 0.5f)
                // Upper touches tilt forward (+), lower/center touches press inward (-).
                if (kotlin.math.abs(normalizedY) < 0.14f) -0.75f else (-normalizedY * 2f).coerceIn(-1f, 1f)
            } else {
                -0.75f
            }
            animateProgress(target = 1f, tier = tier)
        } else {
            val pointer = pointerEvent.changes.firstOrNull { it.id == currentId }
            if (pointer == null || !pointer.pressed) {
                activePointerId = null
                animateProgress(target = 0f, tier = tier)
                return
            }
            val slop = currentValueOf(LocalViewConfiguration).touchSlop
            val dx = pointer.position.x - downPosition.x
            val dy = pointer.position.y - downPosition.y
            if (dx * dx + dy * dy > slop * slop) {
                activePointerId = null
                animateProgress(target = 0f, tier = tier)
            }
        }
    }

    private fun animateProgress(target: Float, tier: MotionPerformanceTier) {
        if (!isAttached) return
        if (tier == MotionPerformanceTier.REDUCED) {
            animJob?.cancel()
            progress = 0f
            invalidatePlacement()
            return
        }
        val anim = animatable ?: Animatable(progress).also { animatable = it }
        animJob?.cancel()
        val spec = when {
            target > 0.5f -> when (tier) {
                MotionPerformanceTier.LOW -> PressDownLowSpec
                else -> PressDownHighSpec
            }
            tier == MotionPerformanceTier.LOW -> ReleaseLowSpec
            tier == MotionPerformanceTier.MID -> ReleaseSpringMidSpec
            else -> ReleaseSpringHighSpec
        }
        animJob = coroutineScope.launch {
            if (kotlin.math.abs(anim.value - progress) > 0.001f) {
                anim.snapTo(progress)
            }
            anim.animateTo(targetValue = target, animationSpec = spec) {
                progress = value
                if (isAttached) invalidatePlacement()
            }
            progress = anim.value
            if (target == 0f && kotlin.math.abs(progress) < 0.001f) {
                progress = 0f
            }
            if (isAttached) invalidatePlacement()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val p = progress
        val tier = currentValueOf(LocalMotionTier)
        val hasRestingShadow = shadowShape != null && restingElevation > 0.dp && tier == MotionPerformanceTier.HIGH
        if (p <= 0.0005f && !hasRestingShadow) {
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }

        val theme = if (shadowShape != null && tier == MotionPerformanceTier.HIGH) {
            currentValueOf(LocalThemeColors)
        } else {
            null
        }

        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                if (p <= 0.0005f) {
                    scaleX = 1f
                    scaleY = 1f
                    rotationX = 0f
                    translationY = 0f
                    if (shadowShape != null && theme != null) {
                        shape = shadowShape!!
                        clip = false
                        shadowElevation = restingElevation.toPx().coerceAtLeast(0f)
                        ambientShadowColor = themeMotionShadowColor(theme)
                        spotShadowColor = themeMotionSpotColor(theme)
                    }
                } else {
                    val scaleDepthFactor = if (tier == MotionPerformanceTier.LOW) 0.7f else 1f
                    val scale = 1f - (1f - style.pressedScale) * scaleDepthFactor * p
                    scaleX = scale
                    scaleY = scale
                    translationY = if (tier == MotionPerformanceTier.LOW) {
                        0f
                    } else {
                        style.pressedTranslationYDp.dp.toPx() * p
                    }
                    when (tier) {
                        MotionPerformanceTier.HIGH -> {
                            cameraDistance = 16f * density
                            rotationX = style.pressedRotationX * tiltDirection * p
                        }
                        MotionPerformanceTier.MID -> {
                            rotationX = 0f
                        }
                        MotionPerformanceTier.LOW, MotionPerformanceTier.REDUCED -> {
                            rotationX = 0f
                        }
                    }
                    if (shadowShape != null && theme != null && tier == MotionPerformanceTier.HIGH) {
                        shape = shadowShape!!
                        clip = false
                        val restPx = restingElevation.toPx()
                        val pressPx = pressedElevation.toPx()
                        shadowElevation = (restPx + (pressPx - restPx) * p).coerceAtLeast(0f)
                        ambientShadowColor = themeMotionShadowColor(theme)
                        spotShadowColor = themeMotionSpotColor(theme)
                    }
                }
            }
        }
    }
}

/**
 * One-shot fast GPU 3D scale, tilt, elevation, and fade entry animation for popup dialogs,
 * menus, and floating panels (~115–180ms adaptive). Runs exclusively on [graphicsLayer].
 * Respects [LocalReducedMotion] and [LocalMotionTier].
 */
@Composable
fun Modifier.panel3DEnter(key: Any = Unit): Modifier {
    val tier = LocalMotionTier.current
    if (LocalReducedMotion.current || tier == MotionPerformanceTier.REDUCED) {
        return this
    }

    val durationMs = when (tier) {
        MotionPerformanceTier.HIGH -> 180
        MotionPerformanceTier.MID -> 155
        MotionPerformanceTier.LOW -> 115
        MotionPerformanceTier.REDUCED -> 0
    }
    val progress = remember(key) { Animatable(0f) }
    var settled by remember(key) { mutableStateOf(durationMs <= 0) }

    LaunchedEffect(key, durationMs) {
        if (durationMs <= 0) {
            progress.snapTo(1f)
            settled = true
        } else {
            settled = false
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
            )
            settled = true
        }
    }

    if (settled) {
        return this
    }

    return this.graphicsLayer {
        val p = progress.value
        if (p >= 0.999f) {
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
            rotationX = 0f
            translationY = 0f
            return@graphicsLayer
        }
        val inv = 1f - p
        alpha = p
        when (tier) {
            MotionPerformanceTier.HIGH -> {
                val scale = 0.94f + 0.06f * p
                scaleX = scale
                scaleY = scale
                cameraDistance = 15f * density
                rotationX = 5.5f * inv
                translationY = inv * 10.dp.toPx()
            }
            MotionPerformanceTier.MID -> {
                val scale = 0.955f + 0.045f * p
                scaleX = scale
                scaleY = scale
                cameraDistance = 14f * density
                rotationX = 3.2f * inv
                translationY = inv * 7.dp.toPx()
            }
            MotionPerformanceTier.LOW -> {
                val scale = 0.972f + 0.028f * p
                scaleX = scale
                scaleY = scale
                rotationX = 0f
                translationY = inv * 4.dp.toPx()
            }
            MotionPerformanceTier.REDUCED -> Unit
        }
    }
}

/**
 * Lightweight one-shot 3D perspective slide + depth transition for switching tabs, folders,
 * and full-screen routes (~140–210ms adaptive). Reaches exact resting identity cleanly
 * and detaches its graphicsLayer wrapper once settled.
 */
@Composable
fun Modifier.screen3DEnter(
    key: Any = Unit,
    direction: Int = 1
): Modifier {
    val tier = LocalMotionTier.current
    if (LocalReducedMotion.current || tier == MotionPerformanceTier.REDUCED) {
        return this
    }

    val durationMs = when (tier) {
        MotionPerformanceTier.HIGH -> 210
        MotionPerformanceTier.MID -> 180
        MotionPerformanceTier.LOW -> 135
        MotionPerformanceTier.REDUCED -> 0
    }
    val progress = remember(key) { Animatable(0f) }
    var settled by remember(key) { mutableStateOf(durationMs <= 0) }

    LaunchedEffect(key, durationMs) {
        if (durationMs <= 0) {
            progress.snapTo(1f)
            settled = true
        } else {
            settled = false
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
            )
            settled = true
        }
    }

    if (settled) {
        return this
    }

    val dir = if (direction >= 0) 1f else -1f

    return this.graphicsLayer {
        val p = progress.value
        if (p >= 0.999f) {
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
            rotationY = 0f
            translationX = 0f
            return@graphicsLayer
        }
        val inv = 1f - p
        alpha = (0.2f + 0.8f * p).coerceIn(0f, 1f)
        when (tier) {
            MotionPerformanceTier.HIGH -> {
                val scale = 0.968f + 0.032f * p
                scaleX = scale
                scaleY = scale
                cameraDistance = 18f * density
                rotationY = -dir * 4.5f * inv
                translationX = dir * inv * 24.dp.toPx()
            }
            MotionPerformanceTier.MID -> {
                val scale = 0.98f + 0.02f * p
                scaleX = scale
                scaleY = scale
                cameraDistance = 18f * density
                rotationY = -dir * 2.2f * inv
                translationX = dir * inv * 16.dp.toPx()
            }
            MotionPerformanceTier.LOW -> {
                scaleX = 1f
                scaleY = 1f
                rotationY = 0f
                translationX = dir * inv * 10.dp.toPx()
            }
            MotionPerformanceTier.REDUCED -> Unit
        }
    }
}

/**
 * Lightweight one-shot GPU 3D scale + Y-axis tilt when an icon transitions active/selected state.
 * Skips animation on initial composition and detaches its [graphicsLayer] wrapper once settled.
 */
@Composable
fun Modifier.icon3DSelect(selected: Boolean): Modifier {
    val tier = LocalMotionTier.current
    if (LocalReducedMotion.current || tier == MotionPerformanceTier.REDUCED) {
        return this
    }

    val durationMs = when (tier) {
        MotionPerformanceTier.HIGH -> 185
        MotionPerformanceTier.MID -> 155
        MotionPerformanceTier.LOW -> 120
        MotionPerformanceTier.REDUCED -> 0
    }
    var initialized by remember { mutableStateOf(false) }
    var lastSelected by remember { mutableStateOf(selected) }
    val progress = remember { Animatable(1f) }
    var settled by remember { mutableStateOf(true) }

    LaunchedEffect(selected, durationMs) {
        if (!initialized) {
            initialized = true
            lastSelected = selected
            return@LaunchedEffect
        }
        if (selected == lastSelected || durationMs <= 0) {
            lastSelected = selected
            return@LaunchedEffect
        }
        lastSelected = selected
        settled = false
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
        )
        settled = true
    }

    if (settled) {
        return this
    }

    val dir = if (selected) 1f else -1f
    return this.graphicsLayer {
        val p = progress.value
        if (p >= 0.999f) {
            scaleX = 1f
            scaleY = 1f
            rotationY = 0f
            return@graphicsLayer
        }
        val wave = kotlin.math.sin(p * kotlin.math.PI).toFloat()
        val scaleBoost = when (tier) {
            MotionPerformanceTier.HIGH -> 0.14f
            MotionPerformanceTier.MID -> 0.10f
            MotionPerformanceTier.LOW -> 0.06f
            MotionPerformanceTier.REDUCED -> 0f
        }
        val scale = 1f + scaleBoost * wave
        scaleX = scale
        scaleY = scale
        if (tier == MotionPerformanceTier.HIGH) {
            cameraDistance = 12f * density
            rotationY = dir * 14f * wave
        } else {
            rotationY = 0f
        }
    }
}

/**
 * Lightweight one-shot GPU 3D toggle flip-tilt when a Switch changes checked state.
 * Skips initial composition and detaches its [graphicsLayer] wrapper once settled.
 */
@Composable
fun Modifier.switch3DToggle(checked: Boolean): Modifier {
    val tier = LocalMotionTier.current
    if (LocalReducedMotion.current || tier == MotionPerformanceTier.REDUCED) {
        return this
    }

    val durationMs = when (tier) {
        MotionPerformanceTier.HIGH -> 160
        MotionPerformanceTier.MID -> 135
        MotionPerformanceTier.LOW -> 105
        MotionPerformanceTier.REDUCED -> 0
    }
    var initialized by remember { mutableStateOf(false) }
    var lastChecked by remember { mutableStateOf(checked) }
    val progress = remember { Animatable(1f) }
    var settled by remember { mutableStateOf(true) }

    LaunchedEffect(checked, durationMs) {
        if (!initialized) {
            initialized = true
            lastChecked = checked
            return@LaunchedEffect
        }
        if (checked == lastChecked || durationMs <= 0) {
            lastChecked = checked
            return@LaunchedEffect
        }
        lastChecked = checked
        settled = false
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
        )
        settled = true
    }

    if (settled) {
        return this
    }

    val dir = if (checked) 1f else -1f
    return this.graphicsLayer {
        val p = progress.value
        if (p >= 0.999f) {
            scaleX = 1f
            scaleY = 1f
            rotationY = 0f
            return@graphicsLayer
        }
        val wave = kotlin.math.sin(p * kotlin.math.PI).toFloat()
        val scale = 1f + (if (tier == MotionPerformanceTier.LOW) 0.03f else 0.055f) * wave
        scaleX = scale
        scaleY = scale
        when (tier) {
            MotionPerformanceTier.HIGH -> {
                cameraDistance = 12f * density
                rotationY = dir * 10f * wave
            }
            MotionPerformanceTier.MID -> {
                cameraDistance = 12f * density
                rotationY = dir * 5f * wave
            }
            MotionPerformanceTier.LOW, MotionPerformanceTier.REDUCED -> {
                rotationY = 0f
            }
        }
    }
}

/**
 * Subtle one-shot GPU 3D lift + fade entrance for top-level screen headings.
 * Reaches exact resting identity cleanly and detaches its [graphicsLayer] once settled.
 */
@Composable
fun Modifier.heading3DEnter(key: Any = Unit): Modifier {
    val tier = LocalMotionTier.current
    if (LocalReducedMotion.current || tier == MotionPerformanceTier.REDUCED) {
        return this
    }

    val durationMs = when (tier) {
        MotionPerformanceTier.HIGH -> 200
        MotionPerformanceTier.MID -> 170
        MotionPerformanceTier.LOW -> 130
        MotionPerformanceTier.REDUCED -> 0
    }
    val progress = remember(key) { Animatable(0f) }
    var settled by remember(key) { mutableStateOf(durationMs <= 0) }

    LaunchedEffect(key, durationMs) {
        if (durationMs <= 0) {
            progress.snapTo(1f)
            settled = true
        } else {
            settled = false
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
            )
            settled = true
        }
    }

    if (settled) {
        return this
    }

    return this.graphicsLayer {
        val p = progress.value
        if (p >= 0.999f) {
            alpha = 1f
            rotationX = 0f
            translationY = 0f
            return@graphicsLayer
        }
        val inv = 1f - p
        alpha = (0.25f + 0.75f * p).coerceIn(0f, 1f)
        when (tier) {
            MotionPerformanceTier.HIGH -> {
                cameraDistance = 14f * density
                rotationX = 8f * inv
                translationY = inv * 6.dp.toPx()
            }
            MotionPerformanceTier.MID -> {
                rotationX = 0f
                translationY = inv * 4.dp.toPx()
            }
            MotionPerformanceTier.LOW -> {
                rotationX = 0f
                translationY = inv * 2.5.dp.toPx()
            }
            MotionPerformanceTier.REDUCED -> Unit
        }
    }
}

