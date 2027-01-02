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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import androidx.compose.ui.node.invalidateMeasurement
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
import kotlinx.coroutines.delay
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

// Brief delay before promoting scrollable list/menu rows to a hardware graphicsLayer on ACTION_DOWN,
// eliminating Animatable + RenderNode layer churn at the start of every scroll swipe while preserving
// instant click dispatch and smooth press feedback on intentional taps/holds.
internal const val SCROLLABLE_PRESS_DELAY_MS = 52L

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

    fun resolve(
        context: Context,
        isReducedMotion: Boolean = readReducedMotionSetting(context)
    ): MotionPerformanceTier {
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
 * Performance guarantees:
 * - Pure [ModifierNodeElement] (zero slot-table, coroutine, or `Animatable` overhead while idle).
 * - Checks pointer-down BEFORE reading any CompositionLocal so scroll frames incur near-zero cost.
 * - Guards [LocalMotionTier] lookup in `measure()` behind `shadowShape != null && restingElevation > 0.dp`
 *   so resting buttons and list rows never perform per-pass CompositionLocal reads.
 * - Uses a brief [SCROLLABLE_PRESS_DELAY_MS] confirmation delay on [Press3DStyle.CARD] and
 *   [Press3DStyle.MENU_ITEM] so scroll swipes never allocate `Animatable` or promote list cards
 *   to hardware layers before touch slop is exceeded.
 * - Detaches its `placeWithLayer` wrapper via `invalidateMeasurement()` when returning to rest.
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
    private var activePressTier: MotionPerformanceTier = MotionPerformanceTier.HIGH
    private var activeTouchSlopSq: Float = 0f
    private var downPosition: Offset = Offset.Zero
    private var hasActiveLayer: Boolean = false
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
            animJob?.cancel()
            animJob = null
            if (progress > 0f) {
                animateProgress(target = 0f, tier = MotionPerformanceTier.LOW, delayMs = 0L)
            }
        }
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        activePointerId = null
        progress = 0f
        hasActiveLayer = false
        animatable = null
    }

    override fun onCancelPointerInput() {
        if (activePointerId != null || animJob != null || progress > 0f) {
            activePointerId = null
            if (progress <= 0.0005f) {
                animJob?.cancel()
                animJob = null
                return
            }
            animateProgress(target = 0f, tier = activePressTier, delayMs = 0L)
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        if (pass != PointerEventPass.Initial || !enabled || !isAttached) return

        val currentId = activePointerId
        if (currentId == null) {
            // Fast exit for every scroll/move/hover event without reading any CompositionLocal.
            val down = pointerEvent.changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: return
            val reduced = currentValueOf(LocalReducedMotion)
            val tier = currentValueOf(LocalMotionTier)
            if (reduced || tier == MotionPerformanceTier.REDUCED) {
                if (progress != 0f) {
                    progress = 0f
                    if (hasActiveLayer) invalidateMeasurement()
                }
                return
            }
            val slop = currentValueOf(LocalViewConfiguration).touchSlop
            activeTouchSlopSq = slop * slop
            activePressTier = tier
            activePointerId = down.id
            downPosition = down.position
            tiltDirection = if (bounds.height > 0) {
                val normalizedY = ((down.position.y / bounds.height.toFloat()) - 0.5f).coerceIn(-0.5f, 0.5f)
                if (kotlin.math.abs(normalizedY) < 0.14f) -0.75f else (-normalizedY * 2f).coerceIn(-1f, 1f)
            } else {
                -0.75f
            }
            val pressDelayMs = if (style == Press3DStyle.CARD || style == Press3DStyle.MENU_ITEM) {
                SCROLLABLE_PRESS_DELAY_MS
            } else {
                0L
            }
            animateProgress(target = 1f, tier = tier, delayMs = pressDelayMs)
        } else {
            val pointer = pointerEvent.changes.firstOrNull { it.id == currentId }
            if (pointer == null || !pointer.pressed) {
                activePointerId = null
                if (progress <= 0.0005f) {
                    animJob?.cancel()
                    animJob = null
                } else {
                    animateProgress(target = 0f, tier = activePressTier, delayMs = 0L)
                }
                return
            }
            val dx = pointer.position.x - downPosition.x
            val dy = pointer.position.y - downPosition.y
            if (dx * dx + dy * dy > activeTouchSlopSq) {
                activePointerId = null
                if (progress <= 0.0005f) {
                    animJob?.cancel()
                    animJob = null
                } else {
                    animateProgress(target = 0f, tier = activePressTier, delayMs = 0L)
                }
            }
        }
    }

    private fun animateProgress(target: Float, tier: MotionPerformanceTier, delayMs: Long) {
        if (!isAttached) return
        if (tier == MotionPerformanceTier.REDUCED) {
            animJob?.cancel()
            animJob = null
            progress = 0f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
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
            if (delayMs > 0L) {
                delay(delayMs)
                if (!isAttached || activePointerId == null) {
                    animJob = null
                    return@launch
                }
            }
            val anim = animatable ?: Animatable(progress).also { animatable = it }
            if (kotlin.math.abs(anim.value - progress) > 0.001f) {
                anim.snapTo(progress)
            }
            if (!hasActiveLayer && target > 0.5f) {
                progress = progress.coerceAtLeast(0.001f)
                invalidateMeasurement()
            }
            anim.animateTo(targetValue = target, animationSpec = spec) {
                progress = value
                if (isAttached) {
                    if (!hasActiveLayer) invalidateMeasurement() else invalidatePlacement()
                }
            }
            progress = anim.value
            if (target == 0f && kotlin.math.abs(progress) < 0.001f) {
                progress = 0f
                if (isAttached && hasActiveLayer) {
                    invalidateMeasurement()
                }
            } else if (isAttached) {
                invalidatePlacement()
            }
            animJob = null
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val p = progress
        val hasPotentialRestingShadow = shadowShape != null && restingElevation > 0.dp
        if (p <= 0.0005f && !hasPotentialRestingShadow) {
            hasActiveLayer = false
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }

        val tier = currentValueOf(LocalMotionTier)
        val hasRestingShadow = hasPotentialRestingShadow && tier == MotionPerformanceTier.HIGH
        if (p <= 0.0005f && !hasRestingShadow) {
            hasActiveLayer = false
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }

        val use3DPerspective = tier == MotionPerformanceTier.HIGH &&
            style != Press3DStyle.CARD &&
            style != Press3DStyle.MENU_ITEM
        val theme = if (shadowShape != null && tier == MotionPerformanceTier.HIGH) {
            currentValueOf(LocalThemeColors)
        } else {
            null
        }
        hasActiveLayer = true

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
                    if (use3DPerspective) {
                        cameraDistance = 16f * density
                        rotationX = style.pressedRotationX * tiltDirection * p
                    } else {
                        rotationX = 0f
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
 * Lightweight one-shot GPU entry animation for popup dialogs, menus, and floating panels.
 * Implemented as a pure [ModifierNodeElement] so there is zero slot-table overhead,
 * zero modifier-chain swapping on settle, and automatic GPU layer release when settled.
 */
fun Modifier.panel3DEnter(key: Any = Unit): Modifier = this.then(Panel3DEnterElement(key = key))

private data class Panel3DEnterElement(
    val key: Any
) : ModifierNodeElement<Panel3DEnterNode>() {
    override fun create(): Panel3DEnterNode = Panel3DEnterNode(key = key)
    override fun update(node: Panel3DEnterNode) = node.updateKey(key)
    override fun InspectorInfo.inspectableProperties() {
        name = "panel3DEnter"
        properties["key"] = key
    }
}

private class Panel3DEnterNode(
    private var key: Any
) : Modifier.Node(),
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private var progress: Float = 1f
    private var activeTier: MotionPerformanceTier = MotionPerformanceTier.HIGH
    private var hasActiveLayer: Boolean = false
    private var animatable: Animatable<Float, *>? = null
    private var animJob: Job? = null

    override fun onAttach() {
        startTransition()
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        animatable = null
        progress = 1f
        hasActiveLayer = false
    }

    fun updateKey(newKey: Any) {
        if (newKey != key) {
            key = newKey
            if (isAttached) {
                startTransition()
            }
        }
    }

    private fun startTransition() {
        val reduced = currentValueOf(LocalReducedMotion)
        val tier = currentValueOf(LocalMotionTier)
        activeTier = tier
        animJob?.cancel()
        if (reduced || tier == MotionPerformanceTier.REDUCED) {
            progress = 1f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
        val durationMs = when (tier) {
            MotionPerformanceTier.HIGH -> 180
            MotionPerformanceTier.MID -> 155
            MotionPerformanceTier.LOW -> 115
            MotionPerformanceTier.REDUCED -> 0
        }
        if (durationMs <= 0) {
            progress = 1f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
        progress = 0f
        invalidateMeasurement()
        animJob = coroutineScope.launch {
            val anim = animatable ?: Animatable(0f).also { animatable = it }
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
            ) {
                progress = value
                if (isAttached) {
                    if (!hasActiveLayer) invalidateMeasurement() else invalidatePlacement()
                }
            }
            progress = 1f
            animJob = null
            if (isAttached && hasActiveLayer) invalidateMeasurement()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val p = progress
        if (p >= 0.999f) {
            hasActiveLayer = false
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }
        val tier = activeTier
        hasActiveLayer = true
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val cur = progress
                if (cur >= 0.999f) {
                    alpha = 1f
                    scaleX = 1f
                    scaleY = 1f
                    rotationX = 0f
                    translationY = 0f
                    return@placeWithLayer
                }
                val inv = 1f - cur
                alpha = cur
                when (tier) {
                    MotionPerformanceTier.HIGH -> {
                        val scale = 0.945f + 0.055f * cur
                        scaleX = scale
                        scaleY = scale
                        cameraDistance = 15f * density
                        rotationX = 4.0f * inv
                        translationY = inv * 10.dp.toPx()
                    }
                    MotionPerformanceTier.MID -> {
                        val scale = 0.955f + 0.045f * cur
                        scaleX = scale
                        scaleY = scale
                        rotationX = 0f
                        translationY = inv * 7.dp.toPx()
                    }
                    MotionPerformanceTier.LOW -> {
                        val scale = 0.972f + 0.028f * cur
                        scaleX = scale
                        scaleY = scale
                        rotationX = 0f
                        translationY = inv * 4.dp.toPx()
                    }
                    MotionPerformanceTier.REDUCED -> Unit
                }
            }
        }
    }
}

/**
 * Lightweight one-shot slide + subtle depth transition for switching tabs, folders,
 * and full-screen routes.
 *
 * Key regression fix:
 * - Pure [ModifierNodeElement] so `InstantTabPane` keeps a stable modifier chain across tab switches.
 * - Avoids full-screen `alpha < 1f` and 3D `rotationY` perspective warping, which forced HWUI to
 *   allocate full-viewport offscreen `saveLayer` FBOs across every thumbnail and card on each frame.
 * - Automatically detaches its GPU layer once settled (`progress >= 0.999f`).
 * - Pass `key = null` to remain completely idle on initial/inactive panes.
 */
fun Modifier.screen3DEnter(
    key: Any? = Unit,
    direction: Int = 1
): Modifier = this.then(Screen3DEnterElement(key = key, direction = direction))

private data class Screen3DEnterElement(
    val key: Any?,
    val direction: Int
) : ModifierNodeElement<Screen3DEnterNode>() {
    override fun create(): Screen3DEnterNode = Screen3DEnterNode(key = key, direction = direction)
    override fun update(node: Screen3DEnterNode) = node.updateParams(key, direction)
    override fun InspectorInfo.inspectableProperties() {
        name = "screen3DEnter"
        properties["key"] = key
        properties["direction"] = direction
    }
}

private class Screen3DEnterNode(
    private var key: Any?,
    private var direction: Int
) : Modifier.Node(),
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private var progress: Float = 1f
    private var activeTier: MotionPerformanceTier = MotionPerformanceTier.HIGH
    private var hasActiveLayer: Boolean = false
    private var animatable: Animatable<Float, *>? = null
    private var animJob: Job? = null

    override fun onAttach() {
        if (key != null) {
            startTransition()
        }
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        animatable = null
        progress = 1f
        hasActiveLayer = false
    }

    fun updateParams(newKey: Any?, newDirection: Int) {
        direction = newDirection
        if (newKey != key) {
            key = newKey
            if (isAttached) {
                if (newKey == null) {
                    animJob?.cancel()
                    animJob = null
                    progress = 1f
                    if (hasActiveLayer) invalidateMeasurement()
                } else {
                    startTransition()
                }
            }
        }
    }

    private fun startTransition() {
        val reduced = currentValueOf(LocalReducedMotion)
        val tier = currentValueOf(LocalMotionTier)
        activeTier = tier
        animJob?.cancel()
        if (reduced || tier == MotionPerformanceTier.REDUCED) {
            progress = 1f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
        val durationMs = when (tier) {
            MotionPerformanceTier.HIGH -> 185
            MotionPerformanceTier.MID -> 160
            MotionPerformanceTier.LOW -> 125
            MotionPerformanceTier.REDUCED -> 0
        }
        if (durationMs <= 0) {
            progress = 1f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
        progress = 0f
        invalidateMeasurement()
        animJob = coroutineScope.launch {
            val anim = animatable ?: Animatable(0f).also { animatable = it }
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
            ) {
                progress = value
                if (isAttached) {
                    if (!hasActiveLayer) invalidateMeasurement() else invalidatePlacement()
                }
            }
            progress = 1f
            animJob = null
            if (isAttached && hasActiveLayer) invalidateMeasurement()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val p = progress
        if (p >= 0.999f) {
            hasActiveLayer = false
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }
        val tier = activeTier
        val dir = if (direction >= 0) 1f else -1f
        hasActiveLayer = true
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val cur = progress
                if (cur >= 0.999f) {
                    scaleX = 1f
                    scaleY = 1f
                    translationX = 0f
                    return@placeWithLayer
                }
                val inv = 1f - cur
                when (tier) {
                    MotionPerformanceTier.HIGH -> {
                        val scale = 0.982f + 0.018f * cur
                        scaleX = scale
                        scaleY = scale
                        translationX = dir * inv * 18.dp.toPx()
                    }
                    MotionPerformanceTier.MID -> {
                        val scale = 0.988f + 0.012f * cur
                        scaleX = scale
                        scaleY = scale
                        translationX = dir * inv * 12.dp.toPx()
                    }
                    MotionPerformanceTier.LOW -> {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = dir * inv * 8.dp.toPx()
                    }
                    MotionPerformanceTier.REDUCED -> Unit
                }
            }
        }
    }
}

/**
 * Lightweight one-shot GPU scale + Y-axis pulse when an icon transitions active/selected state.
 * Pure [ModifierNodeElement]: zero slot-table allocations, skips initial composition, and
 * detaches its GPU layer immediately when settled.
 */
fun Modifier.icon3DSelect(selected: Boolean): Modifier =
    this.then(StatePulse3DElement(active = selected, isSwitch = false))

/**
 * Lightweight one-shot GPU toggle pulse when a Switch changes checked state.
 * Pure [ModifierNodeElement]: zero slot-table allocations, skips initial composition, and
 * detaches its GPU layer immediately when settled.
 */
fun Modifier.switch3DToggle(checked: Boolean): Modifier =
    this.then(StatePulse3DElement(active = checked, isSwitch = true))

private data class StatePulse3DElement(
    val active: Boolean,
    val isSwitch: Boolean
) : ModifierNodeElement<StatePulse3DNode>() {
    override fun create(): StatePulse3DNode = StatePulse3DNode(active = active, isSwitch = isSwitch)
    override fun update(node: StatePulse3DNode) = node.updateState(active = active, isSwitch = isSwitch)
    override fun InspectorInfo.inspectableProperties() {
        name = if (isSwitch) "switch3DToggle" else "icon3DSelect"
        properties["active"] = active
    }
}

private class StatePulse3DNode(
    private var active: Boolean,
    private var isSwitch: Boolean
) : Modifier.Node(),
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private var progress: Float = 1f
    private var activeTier: MotionPerformanceTier = MotionPerformanceTier.HIGH
    private var hasActiveLayer: Boolean = false
    private var animatable: Animatable<Float, *>? = null
    private var animJob: Job? = null

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        animatable = null
        progress = 1f
        hasActiveLayer = false
    }

    fun updateState(active: Boolean, isSwitch: Boolean) {
        val changed = this.active != active
        this.active = active
        this.isSwitch = isSwitch
        if (!changed || !isAttached) return
        val reduced = currentValueOf(LocalReducedMotion)
        val tier = currentValueOf(LocalMotionTier)
        activeTier = tier
        animJob?.cancel()
        if (reduced || tier == MotionPerformanceTier.REDUCED) {
            progress = 1f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
        val durationMs = if (isSwitch) {
            when (tier) {
                MotionPerformanceTier.HIGH -> 150
                MotionPerformanceTier.MID -> 125
                MotionPerformanceTier.LOW -> 100
                MotionPerformanceTier.REDUCED -> 0
            }
        } else {
            when (tier) {
                MotionPerformanceTier.HIGH -> 175
                MotionPerformanceTier.MID -> 145
                MotionPerformanceTier.LOW -> 110
                MotionPerformanceTier.REDUCED -> 0
            }
        }
        if (durationMs <= 0) {
            progress = 1f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
        progress = 0f
        invalidateMeasurement()
        animJob = coroutineScope.launch {
            val anim = animatable ?: Animatable(0f).also { animatable = it }
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
            ) {
                progress = value
                if (isAttached) {
                    if (!hasActiveLayer) invalidateMeasurement() else invalidatePlacement()
                }
            }
            progress = 1f
            animJob = null
            if (isAttached && hasActiveLayer) invalidateMeasurement()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val p = progress
        if (p >= 0.999f) {
            hasActiveLayer = false
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }
        val tier = activeTier
        val dir = if (active) 1f else -1f
        val switchMode = isSwitch
        hasActiveLayer = true
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val cur = progress
                if (cur >= 0.999f) {
                    scaleX = 1f
                    scaleY = 1f
                    rotationY = 0f
                    return@placeWithLayer
                }
                val wave = kotlin.math.sin(cur * kotlin.math.PI).toFloat()
                val scaleBoost = if (switchMode) {
                    if (tier == MotionPerformanceTier.LOW) 0.03f else 0.055f
                } else {
                    when (tier) {
                        MotionPerformanceTier.HIGH -> 0.14f
                        MotionPerformanceTier.MID -> 0.10f
                        MotionPerformanceTier.LOW -> 0.06f
                        MotionPerformanceTier.REDUCED -> 0f
                    }
                }
                val scale = 1f + scaleBoost * wave
                scaleX = scale
                scaleY = scale
                if (tier == MotionPerformanceTier.HIGH) {
                    cameraDistance = 12f * density
                    rotationY = dir * (if (switchMode) 8f else 12f) * wave
                } else {
                    rotationY = 0f
                }
            }
        }
    }
}

/**
 * Lightweight one-shot lift entrance for headings.
 * Pure [ModifierNodeElement] without nested 3D perspective warping or offscreen `alpha` layers.
 */
fun Modifier.heading3DEnter(key: Any = Unit): Modifier = this.then(Heading3DEnterElement(key = key))

private data class Heading3DEnterElement(
    val key: Any
) : ModifierNodeElement<Heading3DEnterNode>() {
    override fun create(): Heading3DEnterNode = Heading3DEnterNode(key = key)
    override fun update(node: Heading3DEnterNode) = node.updateKey(key)
    override fun InspectorInfo.inspectableProperties() {
        name = "heading3DEnter"
        properties["key"] = key
    }
}

private class Heading3DEnterNode(
    private var key: Any
) : Modifier.Node(),
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private var progress: Float = 1f
    private var activeTier: MotionPerformanceTier = MotionPerformanceTier.HIGH
    private var hasActiveLayer: Boolean = false
    private var animatable: Animatable<Float, *>? = null
    private var animJob: Job? = null

    override fun onAttach() {
        startTransition()
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        animatable = null
        progress = 1f
        hasActiveLayer = false
    }

    fun updateKey(newKey: Any) {
        if (newKey != key) {
            key = newKey
            if (isAttached) {
                startTransition()
            }
        }
    }

    private fun startTransition() {
        val reduced = currentValueOf(LocalReducedMotion)
        val tier = currentValueOf(LocalMotionTier)
        activeTier = tier
        animJob?.cancel()
        if (reduced || tier == MotionPerformanceTier.REDUCED) {
            progress = 1f
            if (hasActiveLayer) invalidateMeasurement()
            return
        }
        val durationMs = when (tier) {
            MotionPerformanceTier.HIGH -> 170
            MotionPerformanceTier.MID -> 145
            MotionPerformanceTier.LOW -> 115
            MotionPerformanceTier.REDUCED -> 0
        }
        progress = 0f
        invalidateMeasurement()
        animJob = coroutineScope.launch {
            val anim = animatable ?: Animatable(0f).also { animatable = it }
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = SmoothDecelEasing)
            ) {
                progress = value
                if (isAttached) {
                    if (!hasActiveLayer) invalidateMeasurement() else invalidatePlacement()
                }
            }
            progress = 1f
            animJob = null
            if (isAttached && hasActiveLayer) invalidateMeasurement()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val p = progress
        if (p >= 0.999f) {
            hasActiveLayer = false
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }
        val tier = activeTier
        hasActiveLayer = true
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val cur = progress
                if (cur >= 0.999f) {
                    translationY = 0f
                    return@placeWithLayer
                }
                val inv = 1f - cur
                val offsetDp = when (tier) {
                    MotionPerformanceTier.HIGH -> 6f
                    MotionPerformanceTier.MID -> 4f
                    MotionPerformanceTier.LOW -> 2.5f
                    MotionPerformanceTier.REDUCED -> 0f
                }
                translationY = inv * offsetDp.dp.toPx()
            }
        }
    }
}
