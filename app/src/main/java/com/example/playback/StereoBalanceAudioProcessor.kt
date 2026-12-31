package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lightweight, allocation-free stereo L/R balance processor for Media3 ExoPlayer.
 * Acts as a fast passthrough when centered (balance == 0f) and never amplifies above 1.0f
 * so adjusting balance cannot introduce digital clipping or interrupt playback.
 */
@UnstableApi
class StereoBalanceAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var balanceValue: Float = 0f

    @Volatile
    private var leftGain: Float = 1f

    @Volatile
    private var rightGain: Float = 1f

    fun setBalance(balance: Float) {
        val clamped = balance.coerceIn(AudioEqualizerState.MIN_BALANCE, AudioEqualizerState.MAX_BALANCE)
        balanceValue = clamped
        val (l, r) = AudioEqualizerState.computeStereoGains(clamped)
        leftGain = l
        rightGain = r
    }

    fun currentBalance(): Float = balanceValue

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val position = inputBuffer.position()
        val limit = inputBuffer.limit()
        val size = limit - position
        if (size <= 0) return

        val outputBuffer = replaceOutputBuffer(size)
        val lGain = leftGain
        val rGain = rightGain

        if (abs(lGain - 1f) < 0.001f && abs(rGain - 1f) < 0.001f) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        var idx = position
        while (idx + 3 < limit) {
            val leftSample = inputBuffer.getShort(idx)
            val rightSample = inputBuffer.getShort(idx + 2)
            val outLeft = (leftSample * lGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            val outRight = (rightSample * rGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outputBuffer.putShort(outLeft)
            outputBuffer.putShort(outRight)
            idx += 4
        }
        // Copy any trailing partial frame safely
        while (idx < limit) {
            outputBuffer.put(inputBuffer.get(idx))
            idx++
        }
        inputBuffer.position(limit)
        outputBuffer.flip()
    }
}
