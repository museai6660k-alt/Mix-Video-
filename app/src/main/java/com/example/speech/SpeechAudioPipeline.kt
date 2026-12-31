package com.example.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure PCM/RMS voice-activity analyzer for adaptive noise-floor estimation,
 * voice activity gating, and preventing silent/background-noise false triggers.
 */
internal class VoiceActivityAnalyzer {
    private var ambientNoiseRms = 180.0
    private var peakSpeechRms = 0.0
    private var activeSpeechFrames = 0
    private var totalFrames = 0

    val hasDetectedRealSpeech: Boolean
        get() = activeSpeechFrames >= MIN_SPEECH_FRAMES && peakSpeechRms > ambientNoiseRms * 1.45

    fun reset() {
        ambientNoiseRms = 180.0
        peakSpeechRms = 0.0
        activeSpeechFrames = 0
        totalFrames = 0
    }

    /**
     * Evaluates a 16-bit signed mono PCM frame.
     * Returns normalized level 0f..1f for UI feedback and whether the frame exceeds the adaptive noise gate.
     */
    fun processPcmFrame(samples: ShortArray, count: Int): Pair<Float, Boolean> {
        if (count <= 0) return 0f to false
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        val rms = sqrt(sumSq / count)
        totalFrames++

        val speechThreshold = max(MIN_RMS_FLOOR, ambientNoiseRms * SPEECH_SNR_MULTIPLIER)
        val isSpeech = rms >= speechThreshold

        if (isSpeech) {
            activeSpeechFrames++
            if (rms > peakSpeechRms) peakSpeechRms = rms
        } else if (totalFrames <= 15 || rms < ambientNoiseRms * 1.25) {
            // Exponentially adapt ambient floor slowly when background noise is steady
            ambientNoiseRms = (ambientNoiseRms * 0.90) + (rms * 0.10)
        }

        val db = if (rms > 1.0) (20.0 * log10(rms / 32768.0)).toFloat() else -60f
        val normalized = ((db + 52f) / 38f).coerceIn(0f, 1f)
        return normalized to isSpeech
    }

    /**
     * Tracks SpeechRecognizer's onRmsChanged(rmsdB) callback in direct-mic mode.
     */
    fun onEngineRmsChanged(rmsdB: Float): Float {
        totalFrames++
        if (rmsdB > 4.2f) {
            activeSpeechFrames++
        }
        if (rmsdB > peakSpeechRms) {
            peakSpeechRms = rmsdB.toDouble()
        }
        return ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
    }

    fun applyNoiseGateAttenuation(samples: ShortArray, count: Int, isSpeech: Boolean) {
        if (isSpeech || count <= 0) return
        // Softly attenuate steady background hum while avoiding harsh digital clipping artifacts
        for (i in 0 until count) {
            val attenuated = (samples[i] * 0.35f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            samples[i] = attenuated.toShort()
        }
    }

    companion object {
        private const val MIN_RMS_FLOOR = 260.0
        private const val SPEECH_SNR_MULTIPLIER = 2.1
        private const val MIN_SPEECH_FRAMES = 3
    }
}

/**
 * Hardware-backed AudioRecord microphone capture pipeline configured for speech recognition
 * (16kHz Mono PCM_16BIT, VOICE_RECOGNITION source) with NoiseSuppressor, AcousticEchoCanceler,
 * and AutomaticGainControl when supported by device hardware.
 */
internal class SpeechAudioPipeline {
    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_ENCODING = AudioFormat.ENCODING_PCM_16BIT
        private const val TAG = "SpeechAudioPipeline"
    }

    private var audioRecord: AudioRecord? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var automaticGainControl: AutomaticGainControl? = null
    private var captureThread: Thread? = null
    private var writePipeFd: ParcelFileDescriptor? = null

    @Volatile
    private var isCapturing = false

    data class EffectCapabilities(
        val noiseSuppressorAttached: Boolean,
        val echoCancelerAttached: Boolean,
        val agcAttached: Boolean
    )

    var lastCapabilities = EffectCapabilities(false, false, false)
        private set

    /**
     * Starts AudioRecord + hardware DSP effects and streams processed 16kHz PCM16 into
     * the returned read-end [ParcelFileDescriptor] for Android 13+ EXTRA_AUDIO_SOURCE.
     * Returns null safely if AudioRecord fails to initialize (caller then uses direct SpeechRecognizer).
     */
    @SuppressLint("MissingPermission")
    fun startPipeCapture(
        analyzer: VoiceActivityAnalyzer,
        onRmsLevel: (Float) -> Unit,
        onPipeBroken: () -> Unit
    ): ParcelFileDescriptor? {
        stopAndRelease()
        analyzer.reset()

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE_HZ, CHANNEL_CONFIG, AUDIO_ENCODING)
        if (minBuf <= 0) return null
        val bufferSizeBytes = maxOf(minBuf * 2, SAMPLE_RATE_HZ / 5 * 2)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                CHANNEL_CONFIG,
                AUDIO_ENCODING,
                bufferSizeBytes
            )
        } catch (t: Throwable) {
            com.example.security.SafeLog.w(TAG, "AudioRecord creation failed", t)
            return null
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            try {
                recorder.release()
            } catch (_: Exception) {}
            return null
        }

        val sessionId = recorder.audioSessionId
        val ns = try {
            if (NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            } else null
        } catch (_: Exception) { null }

        val aec = try {
            if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            } else null
        } catch (_: Exception) { null }

        val agc = try {
            if (AutomaticGainControl.isAvailable()) {
                AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            } else null
        } catch (_: Exception) { null }

        lastCapabilities = EffectCapabilities(
            noiseSuppressorAttached = ns?.enabled == true,
            echoCancelerAttached = aec?.enabled == true,
            agcAttached = agc?.enabled == true
        )

        val pipe = try {
            ParcelFileDescriptor.createPipe()
        } catch (_: IOException) {
            releaseEffects(ns, aec, agc)
            try { recorder.release() } catch (_: Exception) {}
            return null
        }

        val readFd = pipe[0]
        val writeFd = pipe[1]

        audioRecord = recorder
        noiseSuppressor = ns
        echoCanceler = aec
        automaticGainControl = agc
        writePipeFd = writeFd

        try {
            recorder.startRecording()
        } catch (_: Throwable) {
            try { readFd.close() } catch (_: Exception) {}
            stopAndRelease()
            return null
        }

        isCapturing = true
        captureThread = thread(start = true, name = "MixVideoVoiceAudioPipe") {
            val shortChunk = ShortArray(640) // 40ms @ 16kHz
            val byteChunk = ByteArray(shortChunk.size * 2)
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(writeFd).use { outStream ->
                    writePipeFd = null
                    while (isCapturing) {
                        val readShorts = recorder.read(shortChunk, 0, shortChunk.size)
                        if (readShorts > 0) {
                            val (level, isSpeech) = analyzer.processPcmFrame(shortChunk, readShorts)
                            analyzer.applyNoiseGateAttenuation(shortChunk, readShorts, isSpeech)
                            onRmsLevel(level)

                            var bIdx = 0
                            for (i in 0 until readShorts) {
                                val v = shortChunk[i].toInt()
                                byteChunk[bIdx++] = (v and 0xFF).toByte()
                                byteChunk[bIdx++] = ((v ushr 8) and 0xFF).toByte()
                            }
                            outStream.write(byteChunk, 0, bIdx)
                        } else if (readShorts < 0) {
                            break
                        }
                    }
                }
            } catch (_: IOException) {
                if (isCapturing) {
                    onPipeBroken()
                }
            } catch (_: Throwable) {
                if (isCapturing) {
                    onPipeBroken()
                }
            }
        }

        return readFd
    }

    fun stopAndRelease() {
        isCapturing = false
        captureThread?.interrupt()
        captureThread = null

        val recorder = audioRecord
        audioRecord = null
        if (recorder != null) {
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            } catch (_: Exception) {}
            try {
                recorder.release()
            } catch (_: Exception) {}
        }

        releaseEffects(noiseSuppressor, echoCanceler, automaticGainControl)
        noiseSuppressor = null
        echoCanceler = null
        automaticGainControl = null

        try {
            writePipeFd?.close()
        } catch (_: Exception) {}
        writePipeFd = null
    }

    private fun releaseEffects(
        ns: NoiseSuppressor?,
        aec: AcousticEchoCanceler?,
        agc: AutomaticGainControl?
    ) {
        try { ns?.release() } catch (_: Exception) {}
        try { aec?.release() } catch (_: Exception) {}
        try { agc?.release() } catch (_: Exception) {}
    }
}
