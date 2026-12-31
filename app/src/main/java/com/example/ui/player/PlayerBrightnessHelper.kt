package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.provider.Settings
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt

/**
 * Snapshot of the active brightness level inside the video player.
 *
 * Mirrors either the player's active [Window] override or the device's real system brightness
 * normalized against the device's reported raw brightness range.
 */
data class DeviceBrightnessState(
    val normalizedLevel: Float,
    val isAutoBrightness: Boolean,
    val isWindowOverride: Boolean,
    val rawMin: Int,
    val rawMax: Int
) {
    /** Nearest discrete step index (`0..16`) matching the predefined 16-step brightness scale. */
    val stepIndex: Int
        get() = PlayerBrightnessHelper.stepIndexForLevel(normalizedLevel)

    /** Normalized `[0f..1f]` progress bar fill corresponding to the discrete step (`stepIndex / 16f`). */
    val steppedFraction: Float
        get() = stepIndex.toFloat() / PlayerBrightnessHelper.BRIGHTNESS_STEP_COUNT.toFloat()

    /** Exact predefined percentage (`0, 6, 13, 19, 25, 31, 38, 44, 50, 56, 63, 69, 75, 81, 88, 94, 100`). */
    val percent: Int
        get() = PlayerBrightnessHelper.percentForStepIndex(stepIndex)
}

/**
 * Window-scoped brightness helpers that keep video player brightness gestures
 * strictly isolated to the player's own [Window]. Never writes to
 * [Settings.System.SCREEN_BRIGHTNESS].
 *
 * Automatically detects the device's native system brightness range (e.g., `0..255`,
 * `0..1023`, `0..4095`, or float brightness) instead of assuming every phone uses `0..255`.
 */
internal object PlayerBrightnessHelper {
    const val MIN_PLAYER_BRIGHTNESS: Float = 0.0f
    const val MAX_PLAYER_BRIGHTNESS: Float = 1.0f
    const val FALLBACK_BRIGHTNESS: Float = 0.5f
    const val SYSTEM_DEFAULT_BRIGHTNESS: Float = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    const val SCREEN_BRIGHTNESS_FLOAT_KEY: String = "screen_brightness_float"

    /** Exact 16-step (17-value) predefined brightness percentage levels inside the video player. */
    const val BRIGHTNESS_STEP_COUNT: Int = 16
    val BRIGHTNESS_STEP_PERCENTS: IntArray = intArrayOf(
        0, 6, 13, 19, 25, 31, 38, 44, 50, 56, 63, 69, 75, 81, 88, 94, 100
    )

    /** Maps any normalized `0f..1f` brightness level to the nearest discrete step index (`0..16`). */
    fun stepIndexForLevel(level: Float): Int {
        val safeLevel = if (level.isNaN()) FALLBACK_BRIGHTNESS else level.coerceIn(MIN_PLAYER_BRIGHTNESS, MAX_PLAYER_BRIGHTNESS)
        return (safeLevel * BRIGHTNESS_STEP_COUNT.toFloat()).roundToInt().coerceIn(0, BRIGHTNESS_STEP_COUNT)
    }

    /** Returns the exact predefined percentage integer for [stepIndex] (`0..16`). */
    fun percentForStepIndex(stepIndex: Int): Int =
        BRIGHTNESS_STEP_PERCENTS[stepIndex.coerceIn(0, BRIGHTNESS_STEP_COUNT)]

    /** Returns the normalized window brightness float (`0f..1f`) for [stepIndex] (`0..16`). */
    fun levelForStepIndex(stepIndex: Int): Float =
        percentForStepIndex(stepIndex) / 100f

    /** Moves from [initialStepIndex] along the 16-step scale using vertical gesture [dragFraction]. */
    fun computeTargetStepIndex(initialStepIndex: Int, dragFraction: Float): Int {
        val safeInitial = initialStepIndex.coerceIn(0, BRIGHTNESS_STEP_COUNT)
        val deltaSteps = dragFraction * BRIGHTNESS_STEP_COUNT.toFloat()
        return (safeInitial + deltaSteps).roundToInt().coerceIn(0, BRIGHTNESS_STEP_COUNT)
    }

    /** Advances to the next predefined brightness level (clamped at 100%). */
    fun stepUp(currentStepIndex: Int): Int =
        (currentStepIndex + 1).coerceIn(0, BRIGHTNESS_STEP_COUNT)

    /** Moves to the previous predefined brightness level (clamped at 0%). */
    fun stepDown(currentStepIndex: Int): Int =
        (currentStepIndex - 1).coerceIn(0, BRIGHTNESS_STEP_COUNT)

    /** Unwraps [ContextWrapper] chains safely to locate the hosting [Activity]. */
    fun findHostActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    /**
     * Resolves the [Window] owning [view]. When hosted inside a Compose [androidx.compose.ui.window.Dialog]
     * (such as the Private Vault video player), returns the Dialog's own Window so gestures never
     * mutate the underlying Activity Window.
     */
    fun findHostWindow(view: View, context: Context): Window? {
        var currentParent = view.parent
        while (currentParent != null) {
            if (currentParent is DialogWindowProvider) {
                return currentParent.window
            }
            currentParent = (currentParent as? View)?.parent
        }
        return findHostActivity(context)?.window
    }

    /**
     * Queries the device's native integer screen brightness bounds from system resources,
     * falling back cleanly to `0..255` when OEM resources are absent.
     */
    fun readRawBrightnessRange(): Pair<Int, Int> {
        val sysRes = Resources.getSystem()
        val minVal = runCatching {
            val id = sysRes.getIdentifier("config_screenBrightnessSettingMinimum", "integer", "android")
            if (id != 0) sysRes.getInteger(id) else 0
        }.getOrDefault(0).coerceAtLeast(0)

        val maxVal = runCatching {
            val id = sysRes.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
            if (id != 0) sysRes.getInteger(id) else 255
        }.getOrDefault(255)

        val safeMax = if (maxVal > minVal) maxVal else 255
        val safeMin = if (minVal < safeMax) minVal else 0
        return safeMin to safeMax
    }

    /** Normalizes a raw integer brightness reading against `[rawMin, rawMax]` into `0f..1f`. */
    fun normalizeRawBrightness(raw: Int, rawMin: Int, rawMax: Int): Float {
        if (rawMax <= rawMin) return FALLBACK_BRIGHTNESS
        return ((raw - rawMin).toFloat() / (rawMax - rawMin).toFloat())
            .coerceIn(MIN_PLAYER_BRIGHTNESS, MAX_PLAYER_BRIGHTNESS)
    }

    /** Returns whether the device currently has adaptive/automatic brightness enabled. */
    fun isAutoBrightnessEnabled(context: Context): Boolean {
        return runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }.getOrDefault(false)
    }

    /**
     * Performs a read-only lookup of the device's current system brightness using
     * `screen_brightness_float` when exposed by the platform, or normalized
     * `SCREEN_BRIGHTNESS` against the device's native raw range.
     */
    fun readSystemBrightness(context: Context, rawRange: Pair<Int, Int> = readRawBrightnessRange()): Float {
        val floatLevel = runCatching {
            Settings.System.getFloat(context.contentResolver, SCREEN_BRIGHTNESS_FLOAT_KEY, -1f)
        }.getOrDefault(-1f)
        if (!floatLevel.isNaN() && floatLevel in MIN_PLAYER_BRIGHTNESS..MAX_PLAYER_BRIGHTNESS) {
            return floatLevel
        }

        val intLevel = runCatching {
            val raw = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS
            )
            normalizeRawBrightness(raw, rawRange.first, rawRange.second)
        }.getOrNull()
        return intLevel ?: FALLBACK_BRIGHTNESS
    }

    /**
     * Reads the complete current player brightness state without modifying any system setting.
     */
    fun readDeviceBrightnessState(window: Window?, context: Context): DeviceBrightnessState {
        val rawRange = readRawBrightnessRange()
        val isAuto = isAutoBrightnessEnabled(context)
        val currentOverride = window?.attributes?.screenBrightness
        if (currentOverride != null && !currentOverride.isNaN() && currentOverride >= 0f) {
            return DeviceBrightnessState(
                normalizedLevel = currentOverride.coerceIn(MIN_PLAYER_BRIGHTNESS, MAX_PLAYER_BRIGHTNESS),
                isAutoBrightness = isAuto,
                isWindowOverride = true,
                rawMin = rawRange.first,
                rawMax = rawRange.second
            )
        }
        return DeviceBrightnessState(
            normalizedLevel = readSystemBrightness(context, rawRange),
            isAutoBrightness = isAuto,
            isWindowOverride = false,
            rawMin = rawRange.first,
            rawMax = rawRange.second
        )
    }

    /**
     * Samples the starting brightness for a player gesture without modifying any system setting.
     * Uses the active Window override when set, otherwise performs a read-only lookup of the
     * device's current system brightness.
     */
    fun readInitialBrightness(window: Window?, context: Context): Float =
        readDeviceBrightnessState(window, context).normalizedLevel

    /** Applies a player-only brightness override on [window] without touching system settings. */
    fun applyWindowBrightness(window: Window?, brightness: Float) {
        window ?: return
        val clamped = brightness.coerceIn(MIN_PLAYER_BRIGHTNESS, MAX_PLAYER_BRIGHTNESS)
        val lp = window.attributes
        if (lp.screenBrightness != clamped) {
            lp.screenBrightness = clamped
            window.attributes = lp
        }
    }

    /**
     * Applies a player-only brightness override on [window] and reads back the actual value
     * retained by [WindowManager.LayoutParams.screenBrightness] so the UI never displays a fake level.
     */
    fun applyWindowBrightnessAndReadBack(window: Window?, brightness: Float): Float {
        val clamped = brightness.coerceIn(MIN_PLAYER_BRIGHTNESS, MAX_PLAYER_BRIGHTNESS)
        window ?: return clamped
        applyWindowBrightness(window, clamped)
        val actual = window.attributes.screenBrightness
        return if (!actual.isNaN() && actual >= 0f) {
            actual.coerceIn(MIN_PLAYER_BRIGHTNESS, MAX_PLAYER_BRIGHTNESS)
        } else {
            clamped
        }
    }

    /** Restores [window] back to the device's system brightness default. */
    fun restoreSystemBrightness(window: Window?) {
        window ?: return
        val lp = window.attributes
        if (lp.screenBrightness != SYSTEM_DEFAULT_BRIGHTNESS) {
            lp.screenBrightness = SYSTEM_DEFAULT_BRIGHTNESS
            window.attributes = lp
        }
    }
}
