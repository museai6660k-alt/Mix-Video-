package com.example.ui.player

import android.media.AudioManager
import android.os.Build
import kotlin.math.roundToInt

/**
 * Immutable snapshot of the device's actual hardware/system media volume (`STREAM_MUSIC`).
 *
 * Never synthesizes a fixed 0..100 scale — always mirrors the real `[minStep, maxStep]`
 * range and current integer step reported by Android's [AudioManager].
 */
data class DeviceMediaVolumeState(
    val currentStep: Int,
    val minStep: Int,
    val maxStep: Int,
    val isFixedVolume: Boolean,
    val isMuted: Boolean
) {
    /** Total number of discrete hardware steps across `[minStep, maxStep]` (minimum 1 for division safety). */
    val stepRange: Int
        get() = (maxStep - minStep).coerceAtLeast(1)

    /** True when the device allows software/hardware adjustment across more than one step. */
    val supportsAdjustableRange: Boolean
        get() = !isFixedVolume && maxStep > minStep

    /** Normalized `[0f, 1f]` fill ratio corresponding directly to the real device volume step. */
    val normalizedFraction: Float
        get() = if (maxStep <= minStep) {
            0f
        } else {
            ((currentStep - minStep).toFloat() / stepRange.toFloat()).coerceIn(0f, 1f)
        }

    /** Real device media volume expressed as a rounded integer percentage (`0..100`) of `[minStep, maxStep]`. */
    val percent: Int
        get() = (normalizedFraction * 100f).roundToInt().coerceIn(0, 100)

    /** True when muted by Android audio policy or resting at the device's minimum media step. */
    val isEffectivelyMuted: Boolean
        get() = isMuted || currentStep <= minStep

    /** Native device volume ratio string (e.g., `10/15`, `18/25`, `30/30`). */
    fun formatStepRatio(): String = "$currentStep/$maxStep"
}

/**
 * Device-aware helper for reading, observing, and adjusting native `AudioManager.STREAM_MUSIC`.
 *
 * - Queries live `minStep`, `maxStep`, `currentStep`, `isVolumeFixed`, and mute state on every call
 *   so Bluetooth/headset/HDMI/USB output switches immediately adopt the active output's true scale.
 * - Never imposes an artificial cap below `getStreamMaxVolume(STREAM_MUSIC)`.
 * - Always reads back the actual system volume after `setStreamVolume(...)` so the UI never shows
 *   a fake volume level when DND, safe-media-volume, or fixed-volume policies block or clamp a change.
 */
object DeviceMediaVolumeHelper {

    fun readState(audioManager: AudioManager): DeviceMediaVolumeState {
        val maxStep = runCatching {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(1).coerceAtLeast(1)

        val minStep = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
            }.getOrDefault(0).coerceIn(0, maxStep)
        } else {
            0
        }

        val isFixedVolume = runCatching {
            audioManager.isVolumeFixed
        }.getOrDefault(false)

        val currentStep = runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(minStep).coerceIn(minStep, maxStep)

        val streamMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
            }.getOrDefault(false)
        } else {
            false
        }

        return DeviceMediaVolumeState(
            currentStep = currentStep,
            minStep = minStep,
            maxStep = maxStep,
            isFixedVolume = isFixedVolume,
            isMuted = streamMuted || currentStep <= minStep
        )
    }

    /**
     * Maps a vertical drag gesture fraction (`[-1f..+1f]` of the active gesture range) onto the
     * device's real `[minStep, maxStep]` integer media volume scale.
     */
    fun computeTargetStep(
        initialStep: Int,
        dragFraction: Float,
        state: DeviceMediaVolumeState
    ): Int {
        if (!state.supportsAdjustableRange) {
            return state.currentStep
        }
        val safeInitial = initialStep.coerceIn(state.minStep, state.maxStep)
        val deltaSteps = dragFraction * state.stepRange.toFloat()
        return (safeInitial + deltaSteps).roundToInt().coerceIn(state.minStep, state.maxStep)
    }

    /**
     * Requests a native media volume change on `STREAM_MUSIC` and returns the **actual** state
     * subsequently reported by Android's [AudioManager].
     */
    fun applyVolumeStep(
        audioManager: AudioManager,
        targetStep: Int,
        flags: Int = 0
    ): DeviceMediaVolumeState {
        val currentState = readState(audioManager)
        if (!currentState.supportsAdjustableRange) {
            return currentState
        }

        val clampedStep = targetStep.coerceIn(currentState.minStep, currentState.maxStep)
        if (clampedStep != currentState.currentStep || (currentState.isMuted && clampedStep > currentState.minStep)) {
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clampedStep, flags)
            }
        }
        return readState(audioManager)
    }
}
