package com.example.playback

import android.content.Context
import android.graphics.ColorMatrix
import com.example.data.preferences.AppPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Immutable real-time video equalizer adjustments.
 * All defaults represent an untouched, zero-overhead identity image.
 */
data class VideoEqualizerState(
    val brightness: Float = DEFAULT_BRIGHTNESS,
    val contrast: Float = DEFAULT_CONTRAST,
    val saturation: Float = DEFAULT_SATURATION,
    val hue: Float = DEFAULT_HUE,
    val sharpness: Float = DEFAULT_SHARPNESS,
    val presetName: String = DEFAULT_PRESET_NAME
) {
    val isDefault: Boolean
        get() = abs(brightness - DEFAULT_BRIGHTNESS) < EPSILON &&
            abs(contrast - DEFAULT_CONTRAST) < EPSILON &&
            abs(saturation - DEFAULT_SATURATION) < EPSILON &&
            abs(hue - DEFAULT_HUE) < EPSILON &&
            abs(sharpness - DEFAULT_SHARPNESS) < EPSILON

    fun clamped(): VideoEqualizerState = copy(
        brightness = brightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS),
        contrast = contrast.coerceIn(MIN_CONTRAST, MAX_CONTRAST),
        saturation = saturation.coerceIn(MIN_SATURATION, MAX_SATURATION),
        hue = hue.coerceIn(MIN_HUE, MAX_HUE),
        sharpness = sharpness.coerceIn(MIN_SHARPNESS, MAX_SHARPNESS)
    )

    /**
     * Builds a combined 4x5 [ColorMatrix] for Hue -> Saturation -> Contrast/Brightness.
     * When [includeSharpnessContrastFallback] is true (pre-API 33 without AGSL unsharp mask),
     * adds a gentle luminance-preserving micro-contrast lift scaled by [sharpness].
     */
    fun buildColorMatrixArray(includeSharpnessContrastFallback: Boolean = false): FloatArray {
        val safe = clamped()
        val result = identity4x5()

        if (abs(safe.hue) >= EPSILON) {
            multiply4x5(buildHueMatrixArray(safe.hue), result, result)
        }
        if (abs(safe.saturation - 1f) >= EPSILON) {
            multiply4x5(buildSaturationMatrixArray(safe.saturation), result, result)
        }
        val sharpnessLift = if (includeSharpnessContrastFallback) safe.sharpness * 0.24f else 0f
        val effectiveContrast = safe.contrast * (1f + sharpnessLift)
        if (abs(effectiveContrast - 1f) >= EPSILON || abs(safe.brightness) >= EPSILON) {
            multiply4x5(buildContrastBrightnessMatrixArray(effectiveContrast, safe.brightness), result, result)
        }
        return result
    }

    fun buildColorMatrix(includeSharpnessContrastFallback: Boolean = false): ColorMatrix {
        return ColorMatrix(buildColorMatrixArray(includeSharpnessContrastFallback))
    }

    companion object {
        const val DEFAULT_PRESET_NAME = "Default"
        const val CUSTOM_PRESET_NAME = "Custom"

        const val MIN_BRIGHTNESS = -1.0f
        const val MAX_BRIGHTNESS = 1.0f
        const val DEFAULT_BRIGHTNESS = 0.0f

        const val MIN_CONTRAST = 0.5f
        const val MAX_CONTRAST = 1.8f
        const val DEFAULT_CONTRAST = 1.0f

        const val MIN_SATURATION = 0.0f
        const val MAX_SATURATION = 2.0f
        const val DEFAULT_SATURATION = 1.0f

        const val MIN_HUE = -180.0f
        const val MAX_HUE = 180.0f
        const val DEFAULT_HUE = 0.0f

        const val MIN_SHARPNESS = 0.0f
        const val MAX_SHARPNESS = 1.0f
        const val DEFAULT_SHARPNESS = 0.0f

        private const val EPSILON = 0.005f

        val BUILT_IN_PRESETS: List<VideoEqPreset> = listOf(
            VideoEqPreset(
                name = DEFAULT_PRESET_NAME,
                state = VideoEqualizerState()
            ),
            VideoEqPreset(
                name = "Cinema",
                state = VideoEqualizerState(
                    brightness = -0.05f,
                    contrast = 1.15f,
                    saturation = 0.92f,
                    hue = 4f,
                    sharpness = 0.25f,
                    presetName = "Cinema"
                )
            ),
            VideoEqPreset(
                name = "Vivid",
                state = VideoEqualizerState(
                    brightness = 0.06f,
                    contrast = 1.18f,
                    saturation = 1.35f,
                    hue = 0f,
                    sharpness = 0.45f,
                    presetName = "Vivid"
                )
            ),
            VideoEqPreset(
                name = "Night",
                state = VideoEqualizerState(
                    brightness = -0.18f,
                    contrast = 0.95f,
                    saturation = 0.85f,
                    hue = -6f,
                    sharpness = 0.1f,
                    presetName = "Night"
                )
            ),
            VideoEqPreset(
                name = "Warm",
                state = VideoEqualizerState(
                    brightness = 0.04f,
                    contrast = 1.05f,
                    saturation = 1.1f,
                    hue = 14f,
                    sharpness = 0.15f,
                    presetName = "Warm"
                )
            ),
            VideoEqPreset(
                name = "Cool",
                state = VideoEqualizerState(
                    brightness = 0.02f,
                    contrast = 1.08f,
                    saturation = 1.02f,
                    hue = -14f,
                    sharpness = 0.2f,
                    presetName = "Cool"
                )
            )
        )

        private fun identity4x5(): FloatArray = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )

        private fun buildContrastBrightnessMatrixArray(contrast: Float, brightness: Float): FloatArray {
            val translate = (-0.5f * contrast + 0.5f) * 255f + brightness * 100f
            return floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        }

        private fun buildSaturationMatrixArray(saturation: Float): FloatArray {
            val invSat = 1f - saturation
            val r = 0.213f * invSat
            val g = 0.715f * invSat
            val b = 0.072f * invSat
            return floatArrayOf(
                r + saturation, g, b, 0f, 0f,
                r, g + saturation, b, 0f, 0f,
                r, g, b + saturation, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        }

        /**
         * Standard luminance-preserving RGB hue rotation (Rec.709 weights).
         */
        private fun buildHueMatrixArray(hueDegrees: Float): FloatArray {
            val rad = Math.toRadians(hueDegrees.toDouble())
            val cosVal = cos(rad).toFloat()
            val sinVal = sin(rad).toFloat()
            val lumR = 0.213f
            val lumG = 0.715f
            val lumB = 0.072f
            return floatArrayOf(
                lumR + cosVal * (1f - lumR) + sinVal * (-lumR),
                lumG + cosVal * (-lumG) + sinVal * (-lumG),
                lumB + cosVal * (-lumB) + sinVal * (1f - lumB),
                0f, 0f,
                lumR + cosVal * (-lumR) + sinVal * 0.143f,
                lumG + cosVal * (1f - lumG) + sinVal * 0.140f,
                lumB + cosVal * (-lumB) + sinVal * (-0.283f),
                0f, 0f,
                lumR + cosVal * (-lumR) + sinVal * (-(1f - lumR)),
                lumG + cosVal * (-lumG) + sinVal * lumG,
                lumB + cosVal * (1f - lumB) + sinVal * lumB,
                0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        }

        /** Computes out = a * b for Android 4x5 color matrices (in-place safe). */
        private fun multiply4x5(a: FloatArray, b: FloatArray, out: FloatArray) {
            val tmp = FloatArray(20)
            for (row in 0 until 4) {
                val r = row * 5
                for (col in 0 until 5) {
                    var sum = a[r] * b[col] +
                        a[r + 1] * b[5 + col] +
                        a[r + 2] * b[10 + col] +
                        a[r + 3] * b[15 + col]
                    if (col == 4) {
                        sum += a[r + 4]
                    }
                    tmp[r + col] = sum
                }
            }
            System.arraycopy(tmp, 0, out, 0, 20)
        }
    }
}

data class VideoEqPreset(
    val name: String,
    val state: VideoEqualizerState,
    val isCustom: Boolean = false
)

/**
 * Immutable 10-band audio equalizer state with Bass Boost, Treble, and Left/Right stereo balance.
 */
data class AudioEqualizerState(
    val bandLevelsDb: List<Float> = List(BAND_COUNT) { 0f },
    val bassBoost: Int = 0,
    val treble: Float = 0f,
    val balance: Float = 0f,
    val presetName: String = AppPreferences.DEFAULT_EQUALIZER
) {
    val isDefault: Boolean
        get() = bandLevelsDb.all { abs(it) < EPSILON } &&
            bassBoost <= 0 &&
            abs(treble) < EPSILON &&
            abs(balance) < EPSILON

    fun clamped(): AudioEqualizerState {
        val safeBands = List(BAND_COUNT) { idx ->
            (bandLevelsDb.getOrNull(idx) ?: 0f).coerceIn(MIN_BAND_DB, MAX_BAND_DB)
        }
        return copy(
            bandLevelsDb = safeBands,
            bassBoost = bassBoost.coerceIn(MIN_BASS_BOOST, MAX_BASS_BOOST),
            treble = treble.coerceIn(MIN_TREBLE_DB, MAX_TREBLE_DB),
            balance = balance.coerceIn(MIN_BALANCE, MAX_BALANCE)
        )
    }

    /**
     * Maps the 10 canonical bands (+ treble shelving lift above 1kHz) to ANY device
     * hardware Equalizer's band center frequencies using log-frequency interpolation.
     * Applies safe soft headroom clamping to prevent clipping/distortion.
     */
    fun mapToHardwareBands(
        centerFreqsMilliHz: IntArray,
        minBandLevelMb: Short,
        maxBandLevelMb: Short
    ): ShortArray {
        val safe = clamped()
        val result = ShortArray(centerFreqsMilliHz.size)
        if (centerFreqsMilliHz.isEmpty()) return result

        val minMb = minBandLevelMb.toFloat()
        val maxMb = maxBandLevelMb.toFloat()
        val maxAllowedBoostMb = minOf(maxMb, MAX_SAFE_HARDWARE_BOOST_MB)
        val rawLevelsMb = FloatArray(centerFreqsMilliHz.size)
        var peakMb = 0f

        for (i in centerFreqsMilliHz.indices) {
            val freqHz = (centerFreqsMilliHz[i] / 1000f).coerceIn(20f, 20_000f)
            val baseDb = interpolateBandDb(safe.bandLevelsDb, freqHz)
            val trebleWeight = computeTrebleWeight(freqHz)
            val combinedDb = (baseDb + safe.treble * trebleWeight).coerceIn(MIN_BAND_DB, MAX_BAND_DB)
            val mb = combinedDb * 100f
            rawLevelsMb[i] = mb
            if (mb > peakMb) peakMb = mb
        }

        // Prevent harsh clipping/distortion when multiple high boosts stack (e.g. +12dB bands + +12dB treble)
        val positiveScale = if (peakMb > maxAllowedBoostMb && peakMb > 0f) {
            maxAllowedBoostMb / peakMb
        } else {
            1f
        }

        for (i in rawLevelsMb.indices) {
            val scaled = if (rawLevelsMb[i] > 0f) rawLevelsMb[i] * positiveScale else rawLevelsMb[i]
            result[i] = scaled.roundToInt().toFloat().coerceIn(minMb, maxAllowedBoostMb).roundToInt().toShort()
        }
        return result
    }

    companion object {
        const val BAND_COUNT = 10
        const val CUSTOM_PRESET_NAME = "Custom"

        const val MIN_BAND_DB = -12f
        const val MAX_BAND_DB = 12f
        const val MIN_BASS_BOOST = 0
        const val MAX_BASS_BOOST = 1000
        const val MIN_TREBLE_DB = -12f
        const val MAX_TREBLE_DB = 12f
        const val MIN_BALANCE = -1f
        const val MAX_BALANCE = 1f

        private const val EPSILON = 0.05f
        private const val MAX_SAFE_HARDWARE_BOOST_MB = 1200f

        val BAND_FREQUENCIES_HZ: List<Int> = listOf(
            31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000
        )

        val BAND_LABELS: List<String> = listOf(
            "31Hz", "62Hz", "125Hz", "250Hz", "500Hz",
            "1kHz", "2kHz", "4kHz", "8kHz", "16kHz"
        )

        val BUILT_IN_PRESETS: List<AudioEqPreset> = listOf(
            AudioEqPreset(
                name = "Flat / Neutral",
                state = AudioEqualizerState(
                    bandLevelsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
                    bassBoost = 0,
                    treble = 0f,
                    balance = 0f,
                    presetName = "Flat / Neutral"
                )
            ),
            AudioEqPreset(
                name = "Normal Sound",
                state = AudioEqualizerState(
                    bandLevelsDb = listOf(2f, 1.5f, 1f, 0.5f, 0f, 0f, 1f, 1.5f, 2f, 1.5f),
                    bassBoost = 150,
                    treble = 0.5f,
                    balance = 0f,
                    presetName = "Normal Sound"
                )
            ),
            AudioEqPreset(
                name = "Bass Boost",
                state = AudioEqualizerState(
                    bandLevelsDb = listOf(9f, 8f, 6f, 3f, 1f, 0f, 0f, 0f, 0f, 0f),
                    bassBoost = 800,
                    treble = 0f,
                    balance = 0f,
                    presetName = "Bass Boost"
                )
            ),
            AudioEqPreset(
                name = "Vocal Clarity",
                state = AudioEqualizerState(
                    bandLevelsDb = listOf(-3f, -2f, 0f, 2f, 5f, 6f, 6f, 4f, 2f, 1f),
                    bassBoost = 0,
                    treble = 2f,
                    balance = 0f,
                    presetName = "Vocal Clarity"
                )
            ),
            AudioEqPreset(
                name = "Rock & Metal",
                state = AudioEqualizerState(
                    bandLevelsDb = listOf(6f, 5f, 3f, 1f, -2f, -1f, 2f, 4f, 6f, 7f),
                    bassBoost = 450,
                    treble = 2f,
                    balance = 0f,
                    presetName = "Rock & Metal"
                )
            ),
            AudioEqPreset(
                name = "Electronic / Pop",
                state = AudioEqualizerState(
                    bandLevelsDb = listOf(7f, 6f, 4f, 1f, 0f, 1f, 3f, 4.5f, 6f, 6.5f),
                    bassBoost = 600,
                    treble = 1.5f,
                    balance = 0f,
                    presetName = "Electronic / Pop"
                )
            )
        )

        fun forPreset(presetName: String): AudioEqualizerState {
            return BUILT_IN_PRESETS.firstOrNull { it.name == presetName }?.state
                ?: BUILT_IN_PRESETS.first().state
        }

        /**
         * Stereo L/R gain pair never exceeding 1.0f to prevent digital clipping.
         */
        fun computeStereoGains(balance: Float): Pair<Float, Float> {
            val clamped = balance.coerceIn(MIN_BALANCE, MAX_BALANCE)
            return if (clamped < 0f) {
                1f to (1f + clamped).coerceIn(0f, 1f)
            } else {
                (1f - clamped).coerceIn(0f, 1f) to 1f
            }
        }

        fun formatBalanceLabel(balance: Float): String {
            val pct = (balance.coerceIn(-1f, 1f) * 100f).roundToInt()
            return when {
                pct == 0 -> "Center"
                pct < 0 -> "L ${abs(pct)}"
                else -> "R $pct"
            }
        }

        private fun computeTrebleWeight(freqHz: Float): Float {
            if (freqHz <= 1000f) return 0f
            val logLow = ln(1000.0)
            val logHigh = ln(16000.0)
            val logFreq = ln(freqHz.toDouble().coerceIn(1000.0, 16000.0))
            return ((logFreq - logLow) / (logHigh - logLow)).toFloat().coerceIn(0f, 1f)
        }

        private fun interpolateBandDb(bands: List<Float>, freqHz: Float): Float {
            if (freqHz <= BAND_FREQUENCIES_HZ.first()) return bands.firstOrNull() ?: 0f
            if (freqHz >= BAND_FREQUENCIES_HZ.last()) return bands.lastOrNull() ?: 0f

            for (idx in 0 until BAND_FREQUENCIES_HZ.size - 1) {
                val f0 = BAND_FREQUENCIES_HZ[idx].toDouble()
                val f1 = BAND_FREQUENCIES_HZ[idx + 1].toDouble()
                if (freqHz >= f0 && freqHz <= f1) {
                    val t = ((ln(freqHz.toDouble()) - ln(f0)) / (ln(f1) - ln(f0))).toFloat()
                    val v0 = bands.getOrNull(idx) ?: 0f
                    val v1 = bands.getOrNull(idx + 1) ?: 0f
                    return v0 + (v1 - v0) * t
                }
            }
            return 0f
        }
    }
}

data class AudioEqPreset(
    val name: String,
    val state: AudioEqualizerState,
    val isCustom: Boolean = false
)

/**
 * Persists user-created Video & Audio custom equalizer presets independently in
 * a dedicated SharedPreferences file without altering any existing app settings or defaults.
 */
object CustomEqualizerPresetStore {
    private const val PREFS_NAME = "mix_video_equalizer_prefs"
    private const val KEY_CUSTOM_VIDEO_PRESETS = "custom_video_eq_presets_json"
    private const val KEY_CUSTOM_AUDIO_PRESETS = "custom_audio_eq_presets_json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadVideoPresets(context: Context): List<VideoEqPreset> {
        val raw = prefs(context).getString(KEY_CUSTOM_VIDEO_PRESETS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    add(
                        VideoEqPreset(
                            name = name,
                            isCustom = true,
                            state = VideoEqualizerState(
                                brightness = obj.optDouble("brightness", 0.0).toFloat(),
                                contrast = obj.optDouble("contrast", 1.0).toFloat(),
                                saturation = obj.optDouble("saturation", 1.0).toFloat(),
                                hue = obj.optDouble("hue", 0.0).toFloat(),
                                sharpness = obj.optDouble("sharpness", 0.0).toFloat(),
                                presetName = name
                            ).clamped()
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveVideoPreset(context: Context, name: String, state: VideoEqualizerState): List<VideoEqPreset> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return loadVideoPresets(context)
        val safe = state.clamped().copy(presetName = cleanName)
        val current = loadVideoPresets(context).filterNot { it.name.equals(cleanName, ignoreCase = true) }
        val updated = current + VideoEqPreset(name = cleanName, state = safe, isCustom = true)
        writeVideoPresets(context, updated)
        return updated
    }

    fun deleteVideoPreset(context: Context, name: String): List<VideoEqPreset> {
        val updated = loadVideoPresets(context).filterNot { it.name.equals(name, ignoreCase = true) }
        writeVideoPresets(context, updated)
        return updated
    }

    private fun writeVideoPresets(context: Context, list: List<VideoEqPreset>) {
        val arr = JSONArray()
        for (item in list) {
            val s = item.state.clamped()
            arr.put(
                JSONObject()
                    .put("name", item.name)
                    .put("brightness", s.brightness.toDouble())
                    .put("contrast", s.contrast.toDouble())
                    .put("saturation", s.saturation.toDouble())
                    .put("hue", s.hue.toDouble())
                    .put("sharpness", s.sharpness.toDouble())
            )
        }
        prefs(context).edit().putString(KEY_CUSTOM_VIDEO_PRESETS, arr.toString()).apply()
    }

    fun loadAudioPresets(context: Context): List<AudioEqPreset> {
        val raw = prefs(context).getString(KEY_CUSTOM_AUDIO_PRESETS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    val bandsJson = obj.optJSONArray("bands")
                    val bands = List(AudioEqualizerState.BAND_COUNT) { idx ->
                        bandsJson?.optDouble(idx, 0.0)?.toFloat() ?: 0f
                    }
                    add(
                        AudioEqPreset(
                            name = name,
                            isCustom = true,
                            state = AudioEqualizerState(
                                bandLevelsDb = bands,
                                bassBoost = obj.optInt("bassBoost", 0),
                                treble = obj.optDouble("treble", 0.0).toFloat(),
                                balance = obj.optDouble("balance", 0.0).toFloat(),
                                presetName = name
                            ).clamped()
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAudioPreset(context: Context, name: String, state: AudioEqualizerState): List<AudioEqPreset> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return loadAudioPresets(context)
        val safe = state.clamped().copy(presetName = cleanName)
        val current = loadAudioPresets(context).filterNot { it.name.equals(cleanName, ignoreCase = true) }
        val updated = current + AudioEqPreset(name = cleanName, state = safe, isCustom = true)
        writeAudioPresets(context, updated)
        return updated
    }

    fun deleteAudioPreset(context: Context, name: String): List<AudioEqPreset> {
        val updated = loadAudioPresets(context).filterNot { it.name.equals(name, ignoreCase = true) }
        writeAudioPresets(context, updated)
        return updated
    }

    private fun writeAudioPresets(context: Context, list: List<AudioEqPreset>) {
        val arr = JSONArray()
        for (item in list) {
            val s = item.state.clamped()
            val bandsArr = JSONArray()
            for (b in s.bandLevelsDb) bandsArr.put(b.toDouble())
            arr.put(
                JSONObject()
                    .put("name", item.name)
                    .put("bands", bandsArr)
                    .put("bassBoost", s.bassBoost)
                    .put("treble", s.treble.toDouble())
                    .put("balance", s.balance.toDouble())
            )
        }
        prefs(context).edit().putString(KEY_CUSTOM_AUDIO_PRESETS, arr.toString()).apply()
    }
}
