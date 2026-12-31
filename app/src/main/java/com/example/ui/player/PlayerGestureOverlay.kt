package com.example.ui.player

import android.content.Context
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.example.data.model.formatDuration
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.LocalMotionTier
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MotionPerformanceTier
import com.example.ui.theme.RoyalBlue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class PinchTransform(
    val scale: Float,
    val panX: Float,
    val panY: Float
)

/**
 * Returns true when horizontal coordinate lies in the left double-tap rewind zone (left 40%).
 */
internal fun isInLeftSeekZone(x: Float, viewportWidth: Float): Boolean {
    if (!x.isFinite() || !viewportWidth.isFinite() || viewportWidth <= 0f) return false
    return x >= 0f && x < viewportWidth * 0.40f
}

/**
 * Returns true when horizontal coordinate lies within the center playback toggle zone (middle 20%).
 */
internal fun isInCenterTapZone(x: Float, viewportWidth: Float): Boolean {
    if (!x.isFinite() || !viewportWidth.isFinite() || viewportWidth <= 0f) return false
    return x in (viewportWidth * 0.40f)..(viewportWidth * 0.60f)
}

/**
 * Returns true when horizontal coordinate lies in the right double-tap forward zone (right 40%).
 */
internal fun isInRightSeekZone(x: Float, viewportWidth: Float): Boolean {
    if (!x.isFinite() || !viewportWidth.isFinite() || viewportWidth <= 0f) return false
    return x > viewportWidth * 0.60f && x <= viewportWidth
}

internal fun isSameDoubleTapZone(x1: Float, x2: Float, viewportWidth: Float): Boolean {
    return (isInLeftSeekZone(x1, viewportWidth) && isInLeftSeekZone(x2, viewportWidth)) ||
        (isInCenterTapZone(x1, viewportWidth) && isInCenterTapZone(x2, viewportWidth)) ||
        (isInRightSeekZone(x1, viewportWidth) && isInRightSeekZone(x2, viewportWidth))
}

/**
 * Clamps translation offsets so a uniformly scaled video never drifts off-screen
 * in either portrait (9:16) or landscape (16:9) viewports.
 */
internal fun clampZoomPan(
    scale: Float,
    panX: Float,
    panY: Float,
    viewportWidth: Float,
    viewportHeight: Float
): Pair<Float, Float> {
    if (scale <= 1.0f || viewportWidth <= 0f || viewportHeight <= 0f) {
        return 0f to 0f
    }
    val maxPanX = (viewportWidth * (scale - 1f)) * 0.5f
    val maxPanY = (viewportHeight * (scale - 1f)) * 0.5f
    return panX.coerceIn(-maxPanX, maxPanX) to panY.coerceIn(-maxPanY, maxPanY)
}

/**
 * Continuous focal-point pinch transform for TransformOrigin.Center.
 * Anchors the exact video pixel between the two fingers while preserving aspect ratio
 * and smoothly clamping pan back to center as scale approaches 1.0f.
 */
internal fun calculatePinchTransform(
    currentScale: Float,
    currentPanX: Float,
    currentPanY: Float,
    scaleDelta: Float,
    prevCentroidX: Float,
    prevCentroidY: Float,
    currCentroidX: Float,
    currCentroidY: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    minScale: Float = 1.0f,
    maxScale: Float = 5.0f
): PinchTransform {
    val safeCurrentScale = currentScale.coerceIn(minScale, maxScale)
    if (!scaleDelta.isFinite() || scaleDelta <= 0f) {
        val (clampedX, clampedY) = clampZoomPan(safeCurrentScale, currentPanX, currentPanY, viewportWidth, viewportHeight)
        return PinchTransform(safeCurrentScale, clampedX, clampedY)
    }
    val newScale = (safeCurrentScale * scaleDelta).coerceIn(minScale, maxScale)
    val actualRatio = newScale / safeCurrentScale

    val centerX = viewportWidth * 0.5f
    val centerY = viewportHeight * 0.5f
    val prevRelX = prevCentroidX - centerX
    val prevRelY = prevCentroidY - centerY
    val currRelX = currCentroidX - centerX
    val currRelY = currCentroidY - centerY

    val rawPanX = currentPanX * actualRatio + (currRelX - prevRelX * actualRatio)
    val rawPanY = currentPanY * actualRatio + (currRelY - prevRelY * actualRatio)
    val (clampedX, clampedY) = clampZoomPan(newScale, rawPanX, rawPanY, viewportWidth, viewportHeight)

    return PinchTransform(newScale, clampedX, clampedY)
}

private const val MIN_PINCH_DISTANCE_PX = 8f
private const val HORIZONTAL_SWIPE_MAX_SPAN_MS = 90_000L
private const val HOLD_SPEED_ACTIVATION_DELAY_MS = 340L
private const val DOUBLE_TAP_WINDOW_MS = 300L
private const val SINGLE_TAP_CONFIRM_DELAY_MS = 240L

/**
 * Maps horizontal finger displacement across the video viewport to a smooth, clamped
 * target playback timestamp and signed delta in milliseconds.
 */
internal fun calculateHorizontalSeekPosition(
    initialPositionMs: Long,
    durationMs: Long,
    dragOriginX: Float,
    currentX: Float,
    viewportWidth: Float
): Pair<Long, Long> {
    val safeDuration = durationMs.coerceAtLeast(0L)
    val safeInitial = initialPositionMs.coerceIn(0L, safeDuration)
    if (safeDuration <= 0L || viewportWidth <= 0f || !dragOriginX.isFinite() || !currentX.isFinite()) {
        return safeInitial to 0L
    }
    val swipeSpanMs = safeDuration.coerceIn(1_000L, HORIZONTAL_SWIPE_MAX_SPAN_MS)
    val deltaPx = currentX - dragOriginX
    val rawDeltaMs = ((deltaPx / viewportWidth) * swipeSpanMs).toLong()
    val targetMs = (safeInitial + rawDeltaMs).coerceIn(0L, safeDuration)
    val actualDeltaMs = targetMs - safeInitial
    return targetMs to actualDeltaMs
}

internal fun formatSeekDelta(deltaMs: Long): String {
    val absMs = abs(deltaMs)
    val prefix = when {
        deltaMs > 0L -> "+"
        deltaMs < 0L -> "-"
        else -> ""
    }
    return "$prefix${formatDuration(absMs)}"
}

@Composable
fun PlayerGestureOverlay(
    isLocked: Boolean,
    seekSeconds: Int = 10,
    zoomScaleProvider: () -> Float = { 1.0f },
    isPlayingProvider: () -> Boolean = { true },
    onPinchTransform: (
        scaleDelta: Float,
        prevCentroidX: Float,
        prevCentroidY: Float,
        currCentroidX: Float,
        currCentroidY: Float
    ) -> Unit = { _, _, _, _, _ -> },
    onPanDelta: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onResetZoom: () -> Unit = {},
    onHorizontalSeekStart: () -> Pair<Long, Long> = { 0L to 0L },
    onHorizontalSeekUpdate: (targetMs: Long, deltaMs: Long) -> Unit = { _, _ -> },
    onHorizontalSeekEnd: (finalTargetMs: Long) -> Unit = {},
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (Boolean) -> Unit = {},
    onCenterDoubleTapPlayPause: () -> Unit = {},
    onHoldSpeedStart: () -> Unit = {},
    onHoldSpeedEnd: () -> Unit = {},
    onGestureActiveChanged: (Boolean) -> Unit = {},
    onNativeVolumeChanged: (state: DeviceMediaVolumeState, increased: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = LocalAppStrings.current
    val motionTier = LocalMotionTier.current
    val isReducedMotion = LocalReducedMotion.current
    val effectiveMotionTier = if (isReducedMotion) MotionPerformanceTier.REDUCED else motionTier
    val hostWindow = remember(hostView, context) {
        PlayerBrightnessHelper.findHostWindow(hostView, context)
    }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val topExclusionPx = with(density) { 36.dp.toPx() }
    val bottomExclusionPx = with(density) { 36.dp.toPx() }
    val sameTapSlopPx = with(density) { 100.dp.toPx() }

    val currentSeekSeconds by rememberUpdatedState(seekSeconds)
    val currentZoomScaleProvider by rememberUpdatedState(zoomScaleProvider)
    val currentIsPlayingProvider by rememberUpdatedState(isPlayingProvider)
    val currentOnPinchTransform by rememberUpdatedState(onPinchTransform)
    val currentOnPanDelta by rememberUpdatedState(onPanDelta)
    val currentOnResetZoom by rememberUpdatedState(onResetZoom)
    val currentOnHorizontalSeekStart by rememberUpdatedState(onHorizontalSeekStart)
    val currentOnHorizontalSeekUpdate by rememberUpdatedState(onHorizontalSeekUpdate)
    val currentOnHorizontalSeekEnd by rememberUpdatedState(onHorizontalSeekEnd)
    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val currentOnCenterDoubleTapPlayPause by rememberUpdatedState(onCenterDoubleTapPlayPause)
    val currentOnHoldSpeedStart by rememberUpdatedState(onHoldSpeedStart)
    val currentOnHoldSpeedEnd by rememberUpdatedState(onHoldSpeedEnd)
    val currentOnNativeVolumeChanged by rememberUpdatedState(onNativeVolumeChanged)

    var brightnessHudVisible by remember { mutableStateOf(false) }
    var brightnessState by remember(context, hostWindow) {
        mutableStateOf(PlayerBrightnessHelper.readDeviceBrightnessState(hostWindow, context))
    }
    var playerBrightnessOverride by rememberSaveable { mutableStateOf<Float?>(null) }
    var brightnessJob by remember { mutableStateOf<Job?>(null) }
    val latestHostWindow by rememberUpdatedState(hostWindow)
    val latestBrightnessOverride by rememberUpdatedState(playerBrightnessOverride)

    // Keep brightness strictly scoped to this player Window:
    // observe system brightness when following system default, reapply saved player
    // brightness across rotation/resume, and restore system default whenever leaving
    // the player or backgrounding the Activity.
    DisposableEffect(lifecycleOwner, hostWindow, context) {
        latestBrightnessOverride?.let { saved ->
            val applied = PlayerBrightnessHelper.applyWindowBrightnessAndReadBack(hostWindow, saved)
            brightnessState = PlayerBrightnessHelper.readDeviceBrightnessState(hostWindow, context)
                .copy(normalizedLevel = applied, isWindowOverride = true)
        } ?: run {
            brightnessState = PlayerBrightnessHelper.readDeviceBrightnessState(hostWindow, context)
        }
        val mainHandler = Handler(Looper.getMainLooper())
        val brightnessObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                if (latestBrightnessOverride == null) {
                    brightnessState = PlayerBrightnessHelper.readDeviceBrightnessState(
                        latestHostWindow,
                        context
                    )
                }
            }
        }
        runCatching {
            listOfNotNull(
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
                Settings.System.getUriFor(PlayerBrightnessHelper.SCREEN_BRIGHTNESS_FLOAT_KEY)
            ).forEach { uri ->
                context.contentResolver.registerContentObserver(uri, false, brightnessObserver)
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val saved = latestBrightnessOverride
                    if (saved != null) {
                        val applied = PlayerBrightnessHelper.applyWindowBrightnessAndReadBack(latestHostWindow, saved)
                        brightnessState = PlayerBrightnessHelper.readDeviceBrightnessState(
                            latestHostWindow,
                            context
                        ).copy(normalizedLevel = applied, isWindowOverride = true)
                    } else {
                        brightnessState = PlayerBrightnessHelper.readDeviceBrightnessState(
                            latestHostWindow,
                            context
                        )
                    }
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    PlayerBrightnessHelper.restoreSystemBrightness(latestHostWindow)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                context.contentResolver.unregisterContentObserver(brightnessObserver)
            }
            PlayerBrightnessHelper.restoreSystemBrightness(hostWindow)
        }
    }

    var volumeHudVisible by remember { mutableStateOf(false) }
    var volumeState by remember(audioManager) {
        mutableStateOf(DeviceMediaVolumeHelper.readState(audioManager))
    }
    var volumeJob by remember { mutableStateOf<Job?>(null) }

    // Keep player volume state synchronized with physical volume keys, system sliders,
    // and audio output switches (Bluetooth, wired headset, USB DAC, HDMI).
    fun refreshNativeVolumeState(notifyOnChange: Boolean) {
        val previous = volumeState
        val updated = DeviceMediaVolumeHelper.readState(audioManager)
        if (updated != previous) {
            volumeState = updated
            if (notifyOnChange) {
                val increased = updated.currentStep > previous.currentStep &&
                    updated.currentStep > updated.minStep
                currentOnNativeVolumeChanged(updated, increased)
                brightnessJob?.cancel()
                brightnessHudVisible = false
                volumeHudVisible = true
                volumeJob?.cancel()
                volumeJob = coroutineScope.launch {
                    delay(1000)
                    volumeHudVisible = false
                }
            }
        }
    }

    DisposableEffect(context, audioManager, lifecycleOwner) {
        refreshNativeVolumeState(notifyOnChange = false)
        val mainHandler = Handler(Looper.getMainLooper())
        val contentObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                refreshNativeVolumeState(notifyOnChange = true)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                contentObserver
            )
        }
        val deviceCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refreshNativeVolumeState(notifyOnChange = false)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refreshNativeVolumeState(notifyOnChange = false)
                }
            }.also { callback ->
                runCatching {
                    audioManager.registerAudioDeviceCallback(callback, mainHandler)
                }
            }
        } else {
            null
        }
        val volumeLifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshNativeVolumeState(notifyOnChange = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(volumeLifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(volumeLifecycleObserver)
            runCatching {
                context.contentResolver.unregisterContentObserver(contentObserver)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && deviceCallback != null) {
                runCatching {
                    audioManager.unregisterAudioDeviceCallback(deviceCallback)
                }
            }
        }
    }

    var doubleTapSeekForward by remember { mutableStateOf(false) }
    var doubleTapSeekBackward by remember { mutableStateOf(false) }
    var seekStreakCount by remember { androidx.compose.runtime.mutableIntStateOf(1) }
    var seekJob by remember { mutableStateOf<Job?>(null) }

    var centerPlayPauseHudVisible by remember { mutableStateOf(false) }
    var centerActionIsPlay by remember { mutableStateOf(true) }
    var centerPlayPauseJob by remember { mutableStateOf<Job?>(null) }

    var holdSpeedHudVisible by remember { mutableStateOf(false) }

    var horizontalSeekHudVisible by remember { mutableStateOf(false) }
    var horizontalPreviewPosMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var horizontalPreviewDurationMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var horizontalPreviewDeltaMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var horizontalSeekJob by remember { mutableStateOf<Job?>(null) }

    var lastTapTime by remember { mutableStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var singleTapJob by remember { mutableStateOf<Job?>(null) }

    // Report gesture active status to parent so player controls overlay can be hidden cleanly
    val isAnyGestureActive = brightnessHudVisible ||
        volumeHudVisible ||
        doubleTapSeekBackward ||
        doubleTapSeekForward ||
        centerPlayPauseHudVisible ||
        holdSpeedHudVisible ||
        horizontalSeekHudVisible
    LaunchedEffect(isAnyGestureActive) {
        onGestureActiveChanged(isAnyGestureActive)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // Key ONLY on isLocked so zoom/pan updates NEVER restart the active gesture coroutine
            .pointerInput(isLocked) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()

                    if (isLocked) {
                        var pointerUp = false
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) {
                                pointerUp = true
                            }
                        } while (!pointerUp)
                        currentOnSingleTap()
                        return@awaitEachGesture
                    }

                    val isInSystemExclusionZone = startPos.y < topExclusionPx || startPos.y > (height - bottomExclusionPx)

                    // Cancel pending single tap if second tap starts quickly at the same area
                    // or during an active rapid seek streak on the same side
                    val isSameSideQuickTap = lastTapTime > 0L &&
                        (down.uptimeMillis - lastTapTime < DOUBLE_TAP_WINDOW_MS) &&
                        (isSameDoubleTapZone(startPos.x, lastTapX, width) || abs(startPos.x - lastTapX) < sameTapSlopPx)
                    val isRapidStreakTap = (doubleTapSeekBackward && isInLeftSeekZone(startPos.x, width)) ||
                        (doubleTapSeekForward && isInRightSeekZone(startPos.x, width))
                    if (singleTapJob?.isActive == true && (isSameSideQuickTap || isRapidStreakTap)) {
                        singleTapJob?.cancel()
                    }

                    var isDrag = false
                    var isHorizontalSeekDrag = false
                    var horizontalOriginX = startPos.x
                    var horizontalStartPosMs = 0L
                    var horizontalTotalDurationMs = 0L
                    var latestHorizontalTargetMs = 0L
                    var isPinching = false
                    var isPanningZoom = false
                    var pinchId0: PointerId? = null
                    var pinchId1: PointerId? = null
                    var prevPinchDistance = 0f
                    var prevPinchCentroid = Offset.Zero
                    var panPointerId: PointerId = down.id
                    var lastPointerPos = startPos
                    var lastPointerUptimeMillis = down.uptimeMillis
                    val isLeftSide = startPos.x < width / 2f

                    // Sample live hardware states at start of gesture
                    val initialVolumeState = DeviceMediaVolumeHelper.readState(audioManager)
                    var lastAppliedVolumeState = initialVolumeState
                    volumeState = initialVolumeState

                    val initialBrightnessState = PlayerBrightnessHelper.readDeviceBrightnessState(
                        window = latestHostWindow,
                        context = context
                    )
                    val initialBrightnessStepIndex = initialBrightnessState.stepIndex
                    var lastAppliedBrightnessStepIndex = initialBrightnessStepIndex

                    val touchSlop = 16f

                    var hasMovedOrMultiTouch = false
                    var isHoldSpeedTriggered = false
                    var holdSpeedJob: Job? = null

                    if (!isInSystemExclusionZone) {
                        holdSpeedJob = coroutineScope.launch {
                            delay(HOLD_SPEED_ACTIVATION_DELAY_MS)
                            if (!hasMovedOrMultiTouch && !isLocked) {
                                singleTapJob?.cancel()
                                lastTapTime = 0L
                                isHoldSpeedTriggered = true
                                holdSpeedHudVisible = true
                                currentOnHoldSpeedStart()
                            }
                        }
                    }

                    try {
                        do {
                            val event = awaitPointerEvent()
                            val changes = event.changes
                            for (i in changes.indices) {
                                val u = changes[i].uptimeMillis
                                if (u > lastPointerUptimeMillis) {
                                    lastPointerUptimeMillis = u
                                }
                            }

                            // Count active pointers and track first two without list allocations
                            var pressedCount = 0
                            var firstPressed: androidx.compose.ui.input.pointer.PointerInputChange? = null
                            var secondPressed: androidx.compose.ui.input.pointer.PointerInputChange? = null
                            var tracked0: androidx.compose.ui.input.pointer.PointerInputChange? = null
                            var tracked1: androidx.compose.ui.input.pointer.PointerInputChange? = null

                            for (i in changes.indices) {
                                val c = changes[i]
                                if (c.pressed) {
                                    pressedCount++
                                    if (firstPressed == null) {
                                        firstPressed = c
                                    } else if (secondPressed == null) {
                                        secondPressed = c
                                    }
                                    if (c.id == pinchId0) tracked0 = c
                                    else if (c.id == pinchId1) tracked1 = c
                                }
                            }

                            if (pressedCount >= 2) {
                                hasMovedOrMultiTouch = true
                                holdSpeedJob?.cancel()
                                if (isHoldSpeedTriggered) {
                                    isHoldSpeedTriggered = false
                                    holdSpeedHudVisible = false
                                    currentOnHoldSpeedEnd()
                                }
                                // Continuous two-finger pinch zoom with exact PointerId tracking
                                if (!isPinching) {
                                    if (isHorizontalSeekDrag) {
                                        isHorizontalSeekDrag = false
                                        horizontalSeekHudVisible = false
                                        currentOnHorizontalSeekEnd(latestHorizontalTargetMs)
                                    }
                                    isPinching = true
                                    isDrag = false
                                    singleTapJob?.cancel()
                                    volumeJob?.cancel()
                                    volumeHudVisible = false
                                    brightnessJob?.cancel()
                                    brightnessHudVisible = false
                                    horizontalSeekJob?.cancel()
                                }

                                val pairStable = (tracked0 != null && tracked1 != null)
                                val p0 = if (pairStable) tracked0!! else firstPressed!!
                                val p1 = if (pairStable) tracked1!! else secondPressed!!

                                val dx = p0.position.x - p1.position.x
                                val dy = p0.position.y - p1.position.y
                                val currentDist = sqrt(dx * dx + dy * dy)
                                val currCx = (p0.position.x + p1.position.x) * 0.5f
                                val currCy = (p0.position.y + p1.position.y) * 0.5f

                                if (pairStable && prevPinchDistance >= MIN_PINCH_DISTANCE_PX && currentDist >= MIN_PINCH_DISTANCE_PX) {
                                    val scaleDelta = currentDist / prevPinchDistance
                                    currentOnPinchTransform(
                                        scaleDelta,
                                        prevPinchCentroid.x,
                                        prevPinchCentroid.y,
                                        currCx,
                                        currCy
                                    )
                                } else {
                                    // New pointer pair or tiny separation: re-seed cleanly with no jump
                                    pinchId0 = p0.id
                                    pinchId1 = p1.id
                                }

                                prevPinchDistance = currentDist
                                prevPinchCentroid = Offset(currCx, currCy)
                                for (i in changes.indices) {
                                    if (changes[i].pressed) changes[i].consume()
                                }
                            } else if (pressedCount == 1 && isHoldSpeedTriggered) {
                                // Keep 2x hold speed active until finger releases without triggering drags
                                firstPressed?.consume()
                            } else if (pressedCount == 1 && isPinching) {
                                // Lifting one finger after pinch: re-seed pan anchor cleanly so no jump occurs
                                val remaining = firstPressed!!
                                pinchId0 = null
                                pinchId1 = null
                                prevPinchDistance = 0f
                                panPointerId = remaining.id
                                lastPointerPos = remaining.position
                                remaining.consume()
                            } else if (pressedCount == 1 && currentZoomScaleProvider() > 1.02f && !isInSystemExclusionZone) {
                                // Smooth single-finger pan while zoomed in
                                val pointer = firstPressed!!
                                val startDx = pointer.position.x - startPos.x
                                val startDy = pointer.position.y - startPos.y
                                if (sqrt(startDx * startDx + startDy * startDy) > 12f) {
                                    hasMovedOrMultiTouch = true
                                    holdSpeedJob?.cancel()
                                }
                                if (pointer.id != panPointerId) {
                                    panPointerId = pointer.id
                                    lastPointerPos = pointer.position
                                } else {
                                    val dx = pointer.position.x - lastPointerPos.x
                                    val dy = pointer.position.y - lastPointerPos.y
                                    if (isPanningZoom) {
                                        if (dx != 0f || dy != 0f) {
                                            currentOnPanDelta(dx, dy)
                                        }
                                        lastPointerPos = pointer.position
                                        pointer.consume()
                                    } else {
                                        val dist = sqrt(dx * dx + dy * dy)
                                        if (dist > 4f) {
                                            isPanningZoom = true
                                            hasMovedOrMultiTouch = true
                                            holdSpeedJob?.cancel()
                                            singleTapJob?.cancel()
                                            currentOnPanDelta(dx, dy)
                                            lastPointerPos = pointer.position
                                            pointer.consume()
                                        }
                                    }
                                }
                            } else if (pressedCount == 1 && !isPinching && !isPanningZoom) {
                                val pointer = firstPressed!!
                                if (!isDrag && !isHorizontalSeekDrag && !isInSystemExclusionZone) {
                                    val dx = pointer.position.x - startPos.x
                                    val dy = pointer.position.y - startPos.y
                                    val dist = sqrt(dx * dx + dy * dy)

                                    if (dist > touchSlop) {
                                        hasMovedOrMultiTouch = true
                                        holdSpeedJob?.cancel()
                                        if (abs(dx) > abs(dy) * 1.2f) {
                                            isHorizontalSeekDrag = true
                                            singleTapJob?.cancel()
                                            volumeJob?.cancel()
                                            volumeHudVisible = false
                                            brightnessJob?.cancel()
                                            brightnessHudVisible = false
                                            centerPlayPauseJob?.cancel()
                                            centerPlayPauseHudVisible = false
                                            horizontalSeekJob?.cancel()

                                            horizontalOriginX = pointer.position.x
                                            val (initPos, totalDur) = currentOnHorizontalSeekStart()
                                            horizontalStartPosMs = initPos
                                            horizontalTotalDurationMs = totalDur
                                            latestHorizontalTargetMs = initPos
                                            horizontalPreviewPosMs = initPos
                                            horizontalPreviewDurationMs = totalDur
                                            horizontalPreviewDeltaMs = 0L
                                            horizontalSeekHudVisible = true
                                            pointer.consume()
                                        } else {
                                            isDrag = true
                                            singleTapJob?.cancel()
                                            pointer.consume()
                                        }
                                    }
                                }

                                if (isHorizontalSeekDrag) {
                                    pointer.consume()
                                    val (targetMs, deltaMs) = calculateHorizontalSeekPosition(
                                        initialPositionMs = horizontalStartPosMs,
                                        durationMs = horizontalTotalDurationMs,
                                        dragOriginX = horizontalOriginX,
                                        currentX = pointer.position.x,
                                        viewportWidth = width
                                    )
                                    latestHorizontalTargetMs = targetMs
                                    horizontalPreviewPosMs = targetMs
                                    horizontalPreviewDeltaMs = deltaMs
                                    horizontalSeekHudVisible = true
                                    currentOnHorizontalSeekUpdate(targetMs, deltaMs)
                                } else if (isDrag) {
                                    pointer.consume()
                                    val deltaY = startPos.y - pointer.position.y
                                    val dragFraction = deltaY / (height * 0.70f)

                                    if (isLeftSide) {
                                        volumeJob?.cancel()
                                        volumeHudVisible = false
                                        centerPlayPauseJob?.cancel()
                                        centerPlayPauseHudVisible = false

                                        val targetStepIndex = PlayerBrightnessHelper.computeTargetStepIndex(
                                            initialStepIndex = initialBrightnessStepIndex,
                                            dragFraction = dragFraction
                                        )
                                        if (targetStepIndex != lastAppliedBrightnessStepIndex) {
                                            val targetLevel = PlayerBrightnessHelper.levelForStepIndex(targetStepIndex)
                                            val appliedBrightness = PlayerBrightnessHelper.applyWindowBrightnessAndReadBack(
                                                latestHostWindow,
                                                targetLevel
                                            )
                                            lastAppliedBrightnessStepIndex = targetStepIndex
                                            playerBrightnessOverride = appliedBrightness
                                            brightnessState = brightnessState.copy(
                                                normalizedLevel = appliedBrightness,
                                                isWindowOverride = true
                                            )
                                        }
                                        brightnessHudVisible = true
                                    } else {
                                        brightnessJob?.cancel()
                                        brightnessHudVisible = false
                                        centerPlayPauseJob?.cancel()
                                        centerPlayPauseHudVisible = false

                                        val targetStep = DeviceMediaVolumeHelper.computeTargetStep(
                                            initialStep = initialVolumeState.currentStep,
                                            dragFraction = dragFraction,
                                            state = initialVolumeState
                                        )
                                        val appliedState = if (
                                            initialVolumeState.supportsAdjustableRange &&
                                            targetStep != lastAppliedVolumeState.currentStep
                                        ) {
                                            DeviceMediaVolumeHelper.applyVolumeStep(
                                                audioManager = audioManager,
                                                targetStep = targetStep,
                                                flags = 0
                                            )
                                        } else {
                                            DeviceMediaVolumeHelper.readState(audioManager)
                                        }
                                        val increased = appliedState.currentStep > lastAppliedVolumeState.currentStep &&
                                            appliedState.currentStep > appliedState.minStep
                                        if (appliedState != lastAppliedVolumeState) {
                                            lastAppliedVolumeState = appliedState
                                            volumeState = appliedState
                                            currentOnNativeVolumeChanged(appliedState, increased)
                                        } else if (volumeState != appliedState) {
                                            volumeState = appliedState
                                        }
                                        volumeHudVisible = true
                                    }
                                }
                            }
                        } while (changes.any { it.pressed })

                        holdSpeedJob?.cancel()

                        if (isHoldSpeedTriggered) {
                            isHoldSpeedTriggered = false
                            holdSpeedHudVisible = false
                            currentOnHoldSpeedEnd()
                            return@awaitEachGesture
                        }

                        if (isPinching || isPanningZoom) {
                            return@awaitEachGesture
                        }

                        if (isHorizontalSeekDrag) {
                            currentOnHorizontalSeekEnd(latestHorizontalTargetMs)
                            horizontalSeekJob?.cancel()
                            horizontalSeekJob = coroutineScope.launch {
                                delay(250)
                                horizontalSeekHudVisible = false
                            }
                        } else if (isDrag) {
                            // Drag completed: auto-hide HUD after 1000ms delay
                            if (isLeftSide) {
                                brightnessJob?.cancel()
                                brightnessJob = coroutineScope.launch {
                                    delay(1000)
                                    brightnessHudVisible = false
                                }
                            } else {
                                volumeJob?.cancel()
                                volumeJob = coroutineScope.launch {
                                    delay(1000)
                                    volumeHudVisible = false
                                }
                            }
                        } else {
                            // If touch started in the system exclusion area, skip tap processing
                            if (isInSystemExclusionZone) {
                                return@awaitEachGesture
                            }

                            // Gesture was a Tap or Double Tap
                            val now = lastPointerUptimeMillis
                            val isContinuingBackwardStreak = doubleTapSeekBackward && isInLeftSeekZone(startPos.x, width)
                            val isContinuingForwardStreak = doubleTapSeekForward && isInRightSeekZone(startPos.x, width)
                            val isDoubleTap = lastTapTime > 0L &&
                                (now - lastTapTime < DOUBLE_TAP_WINDOW_MS) &&
                                (isSameDoubleTapZone(startPos.x, lastTapX, width) || abs(startPos.x - lastTapX) < sameTapSlopPx)

                            if (isContinuingBackwardStreak || isContinuingForwardStreak) {
                                singleTapJob?.cancel()
                                lastTapTime = 0L
                                val isForward = isContinuingForwardStreak
                                seekStreakCount += 1
                                doubleTapSeekForward = isForward
                                doubleTapSeekBackward = !isForward
                                currentOnDoubleTapSeek(isForward)
                                seekJob?.cancel()
                                seekJob = coroutineScope.launch {
                                    delay(750L)
                                    doubleTapSeekForward = false
                                    doubleTapSeekBackward = false
                                    seekStreakCount = 1
                                }
                            } else if (isDoubleTap) {
                                singleTapJob?.cancel()
                                lastTapTime = 0L

                                brightnessJob?.cancel()
                                brightnessHudVisible = false
                                volumeJob?.cancel()
                                volumeHudVisible = false

                                val bothInLeft = isInLeftSeekZone(startPos.x, width) && isInLeftSeekZone(lastTapX, width)
                                val bothInRight = isInRightSeekZone(startPos.x, width) && isInRightSeekZone(lastTapX, width)
                                val bothInCenter = isInCenterTapZone(startPos.x, width) && isInCenterTapZone(lastTapX, width)

                                when {
                                    bothInLeft -> {
                                        seekStreakCount = 1
                                        doubleTapSeekForward = false
                                        doubleTapSeekBackward = true
                                        currentOnDoubleTapSeek(false)
                                        seekJob?.cancel()
                                        seekJob = coroutineScope.launch {
                                            delay(750L)
                                            doubleTapSeekForward = false
                                            doubleTapSeekBackward = false
                                            seekStreakCount = 1
                                        }
                                    }
                                    bothInRight -> {
                                        seekStreakCount = 1
                                        doubleTapSeekBackward = false
                                        doubleTapSeekForward = true
                                        currentOnDoubleTapSeek(true)
                                        seekJob?.cancel()
                                        seekJob = coroutineScope.launch {
                                            delay(750L)
                                            doubleTapSeekForward = false
                                            doubleTapSeekBackward = false
                                            seekStreakCount = 1
                                        }
                                    }
                                    bothInCenter -> {
                                        val willPlay = !currentIsPlayingProvider()
                                        centerActionIsPlay = willPlay
                                        currentOnCenterDoubleTapPlayPause()
                                        centerPlayPauseHudVisible = true
                                        centerPlayPauseJob?.cancel()
                                        centerPlayPauseJob = coroutineScope.launch {
                                            delay(650L)
                                            centerPlayPauseHudVisible = false
                                        }
                                    }
                                    isInCenterTapZone(startPos.x, width) || isInCenterTapZone(lastTapX, width) -> {
                                        // Do not trigger seeking when tapping the center play/pause area
                                        val willPlay = !currentIsPlayingProvider()
                                        centerActionIsPlay = willPlay
                                        currentOnCenterDoubleTapPlayPause()
                                        centerPlayPauseHudVisible = true
                                        centerPlayPauseJob?.cancel()
                                        centerPlayPauseJob = coroutineScope.launch {
                                            delay(650L)
                                            centerPlayPauseHudVisible = false
                                        }
                                    }
                                    else -> {
                                        // Ignore accidental cross-side taps (left -> right) so single-side double tap stays precise
                                    }
                                }
                            } else {
                                // Wait briefly to distinguish single tap from double tap
                                lastTapTime = now
                                lastTapX = startPos.x
                                singleTapJob?.cancel()
                                singleTapJob = coroutineScope.launch {
                                    delay(SINGLE_TAP_CONFIRM_DELAY_MS)
                                    currentOnSingleTap()
                                }
                            }
                        }
                    } finally {
                        holdSpeedJob?.cancel()
                        if (isHoldSpeedTriggered) {
                            isHoldSpeedTriggered = false
                            holdSpeedHudVisible = false
                            currentOnHoldSpeedEnd()
                        }
                    }
                }
            }
    ) {
        // Smooth alpha & scale states for flicker-free, non-duplicated HUD rendering
        val hudFadeMs = when (effectiveMotionTier) {
            MotionPerformanceTier.HIGH -> 160
            MotionPerformanceTier.MID -> 135
            MotionPerformanceTier.LOW -> 100
            MotionPerformanceTier.REDUCED -> 1
        }
        val hudFastMs = when (effectiveMotionTier) {
            MotionPerformanceTier.HIGH -> 140
            MotionPerformanceTier.MID -> 120
            MotionPerformanceTier.LOW -> 95
            MotionPerformanceTier.REDUCED -> 1
        }
        val brightnessAlpha by animateFloatAsState(
            targetValue = if (brightnessHudVisible) 1f else 0f,
            animationSpec = tween(durationMillis = hudFadeMs),
            label = "brightness_alpha"
        )

        val volumeAlpha by animateFloatAsState(
            targetValue = if (volumeHudVisible) 1f else 0f,
            animationSpec = tween(durationMillis = hudFadeMs),
            label = "volume_alpha"
        )

        val seekBackwardAlpha by animateFloatAsState(
            targetValue = if (doubleTapSeekBackward) 1f else 0f,
            animationSpec = tween(durationMillis = hudFastMs),
            label = "seek_backward_alpha"
        )
        val seekBackwardScale by animateFloatAsState(
            targetValue = if (doubleTapSeekBackward) 1f else 0.85f,
            animationSpec = tween(durationMillis = hudFastMs),
            label = "seek_backward_scale"
        )

        val seekForwardAlpha by animateFloatAsState(
            targetValue = if (doubleTapSeekForward) 1f else 0f,
            animationSpec = tween(durationMillis = hudFastMs),
            label = "seek_forward_alpha"
        )
        val seekForwardScale by animateFloatAsState(
            targetValue = if (doubleTapSeekForward) 1f else 0.85f,
            animationSpec = tween(durationMillis = hudFastMs),
            label = "seek_forward_scale"
        )

        val centerToggleAlpha by animateFloatAsState(
            targetValue = if (centerPlayPauseHudVisible) 1f else 0f,
            animationSpec = tween(durationMillis = hudFastMs),
            label = "center_toggle_alpha"
        )
        val centerToggleScale by animateFloatAsState(
            targetValue = if (centerPlayPauseHudVisible) 1f else 0.8f,
            animationSpec = tween(durationMillis = hudFastMs),
            label = "center_toggle_scale"
        )

        val holdSpeedAlpha by animateFloatAsState(
            targetValue = if (holdSpeedHudVisible) 1f else 0f,
            animationSpec = tween(durationMillis = hudFastMs),
            label = "hold_speed_alpha"
        )

        // Double-tap Seek Left Indicator (-Xs) — Icon & text only, no background box
        if (seekBackwardAlpha > 0.01f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 42.dp)
                    .graphicsLayer {
                        alpha = seekBackwardAlpha
                        scaleX = seekBackwardScale
                        scaleY = seekBackwardScale
                        if (effectiveMotionTier == MotionPerformanceTier.HIGH || effectiveMotionTier == MotionPerformanceTier.MID) {
                            cameraDistance = 14f * density.density
                            rotationY = 8f * (1f - seekBackwardAlpha)
                        }
                    }
                    .testTag("double_tap_seek_backward_hud")
            ) {
                Icon(
                    imageVector = Icons.Filled.FastRewind,
                    contentDescription = strings.formatRewindSec(currentSeekSeconds * seekStreakCount),
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "-${currentSeekSeconds * seekStreakCount}s",
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.75f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 6f
                        )
                    )
                )
            }
        }

        // Double-tap Seek Right Indicator (+Xs) — Icon & text only, no background box
        if (seekForwardAlpha > 0.01f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 42.dp)
                    .graphicsLayer {
                        alpha = seekForwardAlpha
                        scaleX = seekForwardScale
                        scaleY = seekForwardScale
                        if (effectiveMotionTier == MotionPerformanceTier.HIGH || effectiveMotionTier == MotionPerformanceTier.MID) {
                            cameraDistance = 14f * density.density
                            rotationY = -8f * (1f - seekForwardAlpha)
                        }
                    }
                    .testTag("double_tap_seek_forward_hud")
            ) {
                Icon(
                    imageVector = Icons.Filled.FastForward,
                    contentDescription = strings.formatForwardSec(currentSeekSeconds * seekStreakCount),
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "+${currentSeekSeconds * seekStreakCount}s",
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.75f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 6f
                        )
                    )
                )
            }
        }

        // Floating 2x speed indicator while holding anywhere on screen — Icon & text only, no background box
        if (holdSpeedAlpha > 0.01f) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 28.dp)
                    .graphicsLayer {
                        alpha = holdSpeedAlpha
                        if (effectiveMotionTier != MotionPerformanceTier.REDUCED) {
                            val s = 0.94f + 0.06f * holdSpeedAlpha
                            scaleX = s
                            scaleY = s
                            if (effectiveMotionTier == MotionPerformanceTier.HIGH) {
                                cameraDistance = 14f * density.density
                                rotationX = 5f * (1f - holdSpeedAlpha)
                            }
                        }
                    }
                    .testTag("player_hold_2x_indicator")
            ) {
                Text(
                    text = "2x",
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.75f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 6f
                        )
                    )
                )
                Icon(
                    imageVector = Icons.Filled.FastForward,
                    contentDescription = strings.speed2x,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Brief Center Double-Tap Play / Pause Icon Feedback
        if (centerToggleAlpha > 0.01f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .graphicsLayer {
                        alpha = centerToggleAlpha
                        scaleX = centerToggleScale
                        scaleY = centerToggleScale
                        if (effectiveMotionTier == MotionPerformanceTier.HIGH) {
                            cameraDistance = 14f * density.density
                            rotationX = 6f * (1f - centerToggleAlpha)
                        }
                    }
                    .clip(CircleShape)
                    .background(Color(0x55000000))
                    .testTag("center_double_tap_feedback_icon")
            ) {
                Icon(
                    imageVector = if (centerActionIsPlay) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = if (centerActionIsPlay) strings.play else strings.pause,
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // Clean Floating Brightness HUD (No background, transparent overlay)
        if (brightnessAlpha > 0.01f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        alpha = brightnessAlpha
                        if (effectiveMotionTier != MotionPerformanceTier.REDUCED) {
                            val s = 0.93f + 0.07f * brightnessAlpha
                            scaleX = s
                            scaleY = s
                            if (effectiveMotionTier == MotionPerformanceTier.HIGH || effectiveMotionTier == MotionPerformanceTier.MID) {
                                cameraDistance = 14f * density.density
                                rotationX = 5f * (1f - brightnessAlpha)
                            }
                        }
                    }
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.BrightnessMedium,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.formatBrightnessPct(brightnessState.percent),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("brightness_hud_label")
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { brightnessState.steppedFraction },
                    color = RoyalBlue,
                    trackColor = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier
                        .size(width = 130.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .testTag("brightness_hud_progress")
                )
            }
        }

        // Clean Floating Volume HUD (No background, transparent overlay)
        if (volumeAlpha > 0.01f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        alpha = volumeAlpha
                        if (effectiveMotionTier != MotionPerformanceTier.REDUCED) {
                            val s = 0.93f + 0.07f * volumeAlpha
                            scaleX = s
                            scaleY = s
                            if (effectiveMotionTier == MotionPerformanceTier.HIGH || effectiveMotionTier == MotionPerformanceTier.MID) {
                                cameraDistance = 14f * density.density
                                rotationX = 5f * (1f - volumeAlpha)
                            }
                        }
                    }
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = if (volumeState.isEffectivelyMuted) Icons.Filled.VolumeMute else Icons.Filled.VolumeUp,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.formatVolumePct(volumeState.percent),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("volume_hud_label")
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { volumeState.normalizedFraction },
                    color = RoyalBlue,
                    trackColor = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier
                        .size(width = 130.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .testTag("volume_hud_progress")
                )
            }
        }

        // Clean Floating Horizontal Swipe-to-Seek HUD
        val horizontalSeekAlpha by animateFloatAsState(
            targetValue = if (horizontalSeekHudVisible) 1f else 0f,
            animationSpec = tween(durationMillis = if (effectiveMotionTier == MotionPerformanceTier.REDUCED) 1 else 115),
            label = "horizontal_seek_alpha"
        )
        if (horizontalSeekAlpha > 0.01f) {
            val safeTotal = horizontalPreviewDurationMs.coerceAtLeast(1L)
            val progressFraction = (horizontalPreviewPosMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
            val deltaLabel = formatSeekDelta(horizontalPreviewDeltaMs)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        alpha = horizontalSeekAlpha
                        if (effectiveMotionTier != MotionPerformanceTier.REDUCED) {
                            val s = 0.94f + 0.06f * horizontalSeekAlpha
                            scaleX = s
                            scaleY = s
                            if (effectiveMotionTier == MotionPerformanceTier.HIGH) {
                                cameraDistance = 14f * density.density
                                rotationX = 4f * (1f - horizontalSeekAlpha)
                            }
                        }
                    }
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = if (horizontalPreviewDeltaMs < 0L) Icons.Filled.FastRewind else Icons.Filled.FastForward,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${formatDuration(horizontalPreviewPosMs)} / ${formatDuration(horizontalPreviewDurationMs)}",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "[$deltaLabel]",
                    color = RoyalBlue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = RoyalBlue,
                    trackColor = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier
                        .size(width = 156.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}
