package com.example.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.util.Log
import com.example.data.preferences.AppPreferences
import com.example.playback.AudioEqualizerState

object EqualizerManager {
    private const val TAG = "EqualizerManager"

    private var currentSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentPreset: String = AppPreferences.DEFAULT_EQUALIZER
    private var lastAppliedPreset: String? = null
    private var lastAppliedTenBandState: AudioEqualizerState? = null
    private var cachedNumBands: Int = 0
    private var cachedMinRange: Short = 0
    private var cachedMaxRange: Short = 0
    private var cachedCenterFreqs: IntArray? = null
    internal var hardwareQueryCount: Int = 0
        private set
    internal var hardwareApplyCount: Int = 0
        private set

    private fun isFlatPreset(preset: String): Boolean =
        preset == "Flat / Neutral"

    private fun isFlatState(state: AudioEqualizerState): Boolean =
        state.bassBoost <= 0 &&
            kotlin.math.abs(state.treble) < 0.01f &&
            state.bandLevelsDb.all { kotlin.math.abs(it) < 0.01f }

    private fun ensureHardwareParamsCached(eq: Equalizer) {
        if (cachedNumBands > 0 && cachedCenterFreqs != null) return
        val numBands = eq.numberOfBands.toInt()
        if (numBands <= 0) return
        val range = eq.bandLevelRange
        cachedNumBands = numBands
        cachedMinRange = range[0]
        cachedMaxRange = range[1]
        cachedCenterFreqs = IntArray(numBands) { idx ->
            runCatching { eq.getCenterFreq(idx.toShort()) }.getOrDefault(1_000_000)
        }
        hardwareQueryCount++
    }

    fun currentPresetName(): String = currentPreset

    @Synchronized
    fun attachAudioSession(sessionId: Int, preset: String = currentPreset) {
        if (sessionId <= 0) return
        currentPreset = preset

        if (currentSessionId == sessionId) {
            if (equalizer != null) {
                if (lastAppliedPreset != preset) {
                    applyPreset(preset)
                }
                return
            }
            if (isFlatPreset(preset)) {
                lastAppliedPreset = preset
                return
            }
        }

        if (isFlatPreset(preset) && currentSessionId != sessionId) {
            release()
            currentSessionId = sessionId
            currentPreset = preset
            lastAppliedPreset = preset
            return
        }

        release()
        currentSessionId = sessionId
        currentPreset = preset

        try {
            val eq = Equalizer(0, sessionId)
            equalizer = eq
            ensureHardwareParamsCached(eq)

            val bb = BassBoost(0, sessionId)
            bassBoost = bb

            applyPreset(preset)
            com.example.security.SafeLog.d(TAG, "Attached Equalizer & BassBoost to audio session (preset: $preset)")
        } catch (e: Exception) {
            com.example.security.SafeLog.w(TAG, "Equalizer/BassBoost hardware attachment warning", e)
        }
    }

    /**
     * Attaches (or reuses) hardware Equalizer & BassBoost on [sessionId] and applies
     * the real-time 10-band [AudioEqualizerState] with safe headroom clamping.
     */
    @Synchronized
    fun attachAudioSessionWithState(sessionId: Int, state: AudioEqualizerState) {
        if (sessionId <= 0) return
        val safe = state.clamped()
        currentPreset = safe.presetName

        if (currentSessionId == sessionId) {
            if (lastAppliedTenBandState == safe && (equalizer != null || isFlatState(safe))) {
                return
            }
            if (equalizer != null) {
                applyTenBandState(safe)
                return
            }
            if (isFlatState(safe)) {
                lastAppliedTenBandState = safe
                return
            }
        }

        if (isFlatState(safe)) {
            release()
            currentSessionId = sessionId
            currentPreset = safe.presetName
            lastAppliedTenBandState = safe
            return
        }

        release()
        currentSessionId = sessionId
        currentPreset = safe.presetName
        lastAppliedTenBandState = null

        try {
            val eq = Equalizer(0, sessionId)
            equalizer = eq
            ensureHardwareParamsCached(eq)
            bassBoost = BassBoost(0, sessionId)
            applyTenBandState(safe)
            com.example.security.SafeLog.d(TAG, "Attached 10-band Equalizer to audio session (preset: ${safe.presetName})")
        } catch (e: Exception) {
            com.example.security.SafeLog.w(TAG, "10-band Equalizer hardware attachment warning", e)
        }
    }

    /**
     * Applies a real-time 10-band [AudioEqualizerState] (bands + treble + bass boost)
     * onto the attached hardware Equalizer & BassBoost without interrupting playback.
     * Bypasses DSP cleanly when flat to save CPU/battery and eliminate idle noise.
     */
    @Synchronized
    fun applyTenBandState(state: AudioEqualizerState) {
        val safe = state.clamped()
        if (lastAppliedTenBandState == safe && (equalizer != null || isFlatState(safe))) {
            currentPreset = safe.presetName
            return
        }
        lastAppliedTenBandState = safe
        lastAppliedPreset = null
        currentPreset = safe.presetName

        val eq = equalizer ?: return
        val bb = bassBoost

        try {
            ensureHardwareParamsCached(eq)
            val numBands = cachedNumBands
            val centerFreqs = cachedCenterFreqs ?: return
            if (numBands <= 0) return
            val minRange = cachedMinRange
            val maxRange = cachedMaxRange

            val mappedLevels = safe.mapToHardwareBands(
                centerFreqsMilliHz = centerFreqs,
                minBandLevelMb = minRange,
                maxBandLevelMb = maxRange
            )

            val allBandsFlat = mappedLevels.all { it.toInt() == 0 }
            if (allBandsFlat) {
                for (i in 0 until numBands) {
                    eq.setBandLevel(i.toShort(), 0)
                }
                eq.enabled = false
            } else {
                eq.enabled = true
                for (i in 0 until numBands) {
                    eq.setBandLevel(i.toShort(), mappedLevels[i])
                }
            }

            bb?.let {
                if (safe.bassBoost <= 0) {
                    if (it.strengthSupported) it.setStrength(0)
                    it.enabled = false
                } else {
                    it.enabled = true
                    if (it.strengthSupported) {
                        it.setStrength(safe.bassBoost.coerceIn(0, 1000).toShort())
                    }
                }
            }
            hardwareApplyCount++
        } catch (e: Exception) {
            com.example.security.SafeLog.w(TAG, "Failed applying 10-band equalizer state", e)
        }
    }

    @Synchronized
    fun applyPreset(preset: String) {
        currentPreset = preset
        val eq = equalizer
        if (eq == null) {
            if (isFlatPreset(preset)) {
                lastAppliedPreset = preset
                return
            }
            val activeSession = AudioPlayerManager.activeAudioSessionId
            if (activeSession != null && activeSession > 0) {
                attachAudioSession(activeSession, preset)
                return
            }
            return
        }
        if (lastAppliedPreset == preset && lastAppliedTenBandState == null) {
            return
        }
        val bb = bassBoost

        try {
            ensureHardwareParamsCached(eq)
            val numBands = cachedNumBands
            val minRange = cachedMinRange
            val maxRange = cachedMaxRange
            lastAppliedTenBandState = null
            lastAppliedPreset = preset
            hardwareApplyCount++

            when (preset) {
                "Normal Sound" -> {
                    eq.enabled = true
                    // Balanced natural acoustic curve with slight warmth and pleasant clarity
                    if (numBands > 0) eq.setBandLevel(0, (maxRange * 0.15f).toInt().toShort())
                    if (numBands > 1) eq.setBandLevel(1, (maxRange * 0.10f).toInt().toShort())
                    if (numBands > 2) eq.setBandLevel(2, 0)
                    if (numBands > 3) eq.setBandLevel(3, (maxRange * 0.08f).toInt().toShort())
                    if (numBands > 4) eq.setBandLevel(4, (maxRange * 0.12f).toInt().toShort())
                    bb?.let {
                        if (it.strengthSupported) it.setStrength(150)
                        it.enabled = true
                    }
                }
                "Flat / Neutral" -> {
                    for (i in 0 until numBands) {
                        eq.setBandLevel(i.toShort(), 0)
                    }
                    eq.enabled = false
                    bb?.let {
                        if (it.strengthSupported) it.setStrength(0)
                        it.enabled = false
                    }
                }
                "Bass Boost" -> {
                    eq.enabled = true
                    // Maximum bass enhancement across low frequencies
                    if (numBands > 0) eq.setBandLevel(0, (maxRange * 0.75f).toInt().toShort())
                    if (numBands > 1) eq.setBandLevel(1, (maxRange * 0.45f).toInt().toShort())
                    if (numBands > 2) eq.setBandLevel(2, 0)
                    if (numBands > 3) eq.setBandLevel(3, 0)
                    if (numBands > 4) eq.setBandLevel(4, 0)
                    bb?.let {
                        it.enabled = true
                        if (it.strengthSupported) it.setStrength(850)
                    }
                }
                "Vocal Clarity" -> {
                    eq.enabled = true
                    // Attenuate deep rumble, boost mid vocal frequencies (1kHz - 4kHz)
                    if (numBands > 0) eq.setBandLevel(0, (minRange * 0.25f).toInt().toShort())
                    if (numBands > 1) eq.setBandLevel(1, (maxRange * 0.2f).toInt().toShort())
                    if (numBands > 2) eq.setBandLevel(2, (maxRange * 0.7f).toInt().toShort())
                    if (numBands > 3) eq.setBandLevel(3, (maxRange * 0.6f).toInt().toShort())
                    if (numBands > 4) eq.setBandLevel(4, (maxRange * 0.25f).toInt().toShort())
                    bb?.let {
                        if (it.strengthSupported) it.setStrength(0)
                        it.enabled = false
                    }
                }
                "Rock & Metal" -> {
                    eq.enabled = true
                    // Classic V-curve with heavy low-end punch and aggressive treble bite
                    if (numBands > 0) eq.setBandLevel(0, (maxRange * 0.65f).toInt().toShort())
                    if (numBands > 1) eq.setBandLevel(1, (maxRange * 0.35f).toInt().toShort())
                    if (numBands > 2) eq.setBandLevel(2, (minRange * 0.25f).toInt().toShort())
                    if (numBands > 3) eq.setBandLevel(3, (maxRange * 0.4f).toInt().toShort())
                    if (numBands > 4) eq.setBandLevel(4, (maxRange * 0.7f).toInt().toShort())
                    bb?.let {
                        it.enabled = true
                        if (it.strengthSupported) it.setStrength(450)
                    }
                }
                "Electronic / Pop" -> {
                    eq.enabled = true
                    // Deep energetic sub-bass, crisp mids, and brilliant airy highs
                    if (numBands > 0) eq.setBandLevel(0, (maxRange * 0.8f).toInt().toShort())
                    if (numBands > 1) eq.setBandLevel(1, (maxRange * 0.5f).toInt().toShort())
                    if (numBands > 2) eq.setBandLevel(2, 0)
                    if (numBands > 3) eq.setBandLevel(3, (maxRange * 0.45f).toInt().toShort())
                    if (numBands > 4) eq.setBandLevel(4, (maxRange * 0.65f).toInt().toShort())
                    bb?.let {
                        it.enabled = true
                        if (it.strengthSupported) it.setStrength(650)
                    }
                }
                else -> {
                    for (i in 0 until numBands) {
                        eq.setBandLevel(i.toShort(), 0)
                    }
                    eq.enabled = false
                    bb?.let {
                        if (it.strengthSupported) it.setStrength(0)
                        it.enabled = false
                    }
                }
            }
            com.example.security.SafeLog.d(TAG, "Applied audio equalizer preset: $preset")
        } catch (e: Exception) {
            com.example.security.SafeLog.w(TAG, "Failed applying equalizer preset", e)
        }
    }

    @Synchronized
    fun release() {
        try {
            equalizer?.release()
        } catch (e: Exception) {
            // Ignore
        }
        equalizer = null

        try {
            bassBoost?.release()
        } catch (e: Exception) {
            // Ignore
        }
        bassBoost = null
        currentSessionId = 0
        lastAppliedPreset = null
        lastAppliedTenBandState = null
        cachedNumBands = 0
        cachedMinRange = 0
        cachedMaxRange = 0
        cachedCenterFreqs = null
    }
}
