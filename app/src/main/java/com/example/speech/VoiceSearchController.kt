package com.example.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceSearchPhase {
    IDLE,
    CHECKING,
    LISTENING,
    PROCESSING,
    ERROR
}

data class VoiceSearchUiState(
    val phase: VoiceSearchPhase = VoiceSearchPhase.IDLE,
    val languageMode: VoiceLanguageMode = VoiceLanguageMode.AUTO_BN_EN,
    val partialTranscript: String = "",
    val errorMessage: String? = null,
    val rmsLevel: Float = 0f,
    val recognitionPath: RecognitionPath = RecognitionPath.ONLINE_SERVICE,
    val isSpeechDetected: Boolean = false
)

/**
 * Production voice-search controller supporting Bangla (bn-BD), English (en-US),
 * mixed Bangla-English queries, online/offline model verification, hardware AudioRecord
 * noise suppression + AEC (when supported on API 33+ on-device pipe), confidence gating,
 * end-of-speech waiting, and leak-free SpeechRecognizer lifecycle management.
 */
class VoiceSearchController(
    private val context: Context,
    private val knownVocabularyProvider: () -> Set<String> = { emptySet() },
    private val onFinalQueryAccepted: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioPipeline = SpeechAudioPipeline()
    private val voiceAnalyzer = VoiceActivityAnalyzer()

    private val _uiState = MutableStateFlow(VoiceSearchUiState())
    val uiState: StateFlow<VoiceSearchUiState> = _uiState.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var activeReadPipeFd: ParcelFileDescriptor? = null
    private var sessionGeneration: Long = 0L
    private var hasFinalizedCurrentSession: Boolean = false
    private var activeLanguageMode: VoiceLanguageMode = VoiceLanguageMode.AUTO_BN_EN
    private var activePath: RecognitionPath = RecognitionPath.ONLINE_SERVICE
    private var disablePipeForSession: Boolean = false
    private var retryBusyCount: Int = 0

    fun setLanguageMode(mode: VoiceLanguageMode) {
        if (activeLanguageMode == mode) return
        activeLanguageMode = mode
        _uiState.value = _uiState.value.copy(languageMode = mode)
        if (_uiState.value.phase == VoiceSearchPhase.LISTENING ||
            _uiState.value.phase == VoiceSearchPhase.CHECKING
        ) {
            startListening(mode)
        }
    }

    fun startListening(languageMode: VoiceLanguageMode = activeLanguageMode) {
        activeLanguageMode = languageMode
        stopInternal(resetPhase = false)

        val currentGen = ++sessionGeneration
        hasFinalizedCurrentSession = false
        retryBusyCount = 0
        voiceAnalyzer.reset()

        _uiState.value = VoiceSearchUiState(
            phase = VoiceSearchPhase.CHECKING,
            languageMode = languageMode,
            partialTranscript = "",
            errorMessage = null,
            rmsLevel = 0f,
            isSpeechDetected = false
        )

        val mainExecutor = ContextCompat.getMainExecutor(context)
        SpeechAvailabilityChecker.checkOfflineLanguagePackAsync(
            context = context,
            mode = languageMode,
            mainExecutor = mainExecutor
        ) { status ->
            if (currentGen != sessionGeneration) return@checkOfflineLanguagePackAsync

            if (status.path == RecognitionPath.UNAVAILABLE) {
                _uiState.value = _uiState.value.copy(
                    phase = VoiceSearchPhase.ERROR,
                    recognitionPath = RecognitionPath.UNAVAILABLE,
                    errorMessage = status.unavailableReason
                        ?: "Speech recognition is unavailable on this device."
                )
                return@checkOfflineLanguagePackAsync
            }

            activePath = status.path
            beginRecognizerSession(currentGen, languageMode, status)
        }
    }

    fun stopAndFinalizeOrCancel() {
        val currentGen = sessionGeneration
        val currentPhase = _uiState.value.phase
        if (currentPhase == VoiceSearchPhase.LISTENING && !hasFinalizedCurrentSession) {
            _uiState.value = _uiState.value.copy(phase = VoiceSearchPhase.PROCESSING)
            audioPipeline.stopAndRelease()
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
                if (currentGen == sessionGeneration) {
                    cancelAndReset()
                }
            }
        } else {
            cancelAndReset()
        }
    }

    fun cancelAndReset() {
        sessionGeneration++
        stopInternal(resetPhase = true)
    }

    fun release() {
        sessionGeneration++
        stopInternal(resetPhase = true)
    }

    private fun beginRecognizerSession(
        gen: Long,
        mode: VoiceLanguageMode,
        status: SpeechEnvironmentStatus
    ) {
        if (gen != sessionGeneration) return

        val isOnDevice = status.path == RecognitionPath.ON_DEVICE_OFFLINE &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        val recognizer = try {
            if (isOnDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (_: Exception) {
            null
        }

        if (recognizer == null) {
            _uiState.value = _uiState.value.copy(
                phase = VoiceSearchPhase.ERROR,
                recognitionPath = RecognitionPath.UNAVAILABLE,
                errorMessage = "Unable to initialize speech recognition engine."
            )
            return
        }

        speechRecognizer = recognizer
        recognizer.setRecognitionListener(createListener(gen, mode, isOnDevice))

        val intent = buildRecognitionIntent(mode, status)

        // Attach calibrated AudioRecord (NoiseSuppressor + AcousticEchoCanceler + AGC + RMS gate)
        // on Android 13+ OnDeviceSpeechRecognizer via EXTRA_AUDIO_SOURCE when enabled.
        if (isOnDevice && !disablePipeForSession && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val readFd = audioPipeline.startPipeCapture(
                analyzer = voiceAnalyzer,
                onRmsLevel = { level ->
                    mainHandler.post {
                        if (gen == sessionGeneration) {
                            _uiState.value = _uiState.value.copy(
                                rmsLevel = level,
                                isSpeechDetected = voiceAnalyzer.hasDetectedRealSpeech ||
                                    _uiState.value.isSpeechDetected
                            )
                        }
                    }
                },
                onPipeBroken = {
                    mainHandler.post {
                        if (gen == sessionGeneration && !hasFinalizedCurrentSession) {
                            disablePipeForSession = true
                            startListening(mode)
                        }
                    }
                }
            )
            if (readFd != null) {
                activeReadPipeFd = readFd
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                intent.putExtra(
                    RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,
                    SpeechAudioPipeline.AUDIO_ENCODING
                )
                intent.putExtra(
                    RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,
                    SpeechAudioPipeline.SAMPLE_RATE_HZ
                )
            }
        }

        try {
            _uiState.value = _uiState.value.copy(
                phase = VoiceSearchPhase.LISTENING,
                recognitionPath = status.path,
                errorMessage = null
            )
            recognizer.startListening(intent)
        } catch (_: Exception) {
            stopInternal(resetPhase = false)
            _uiState.value = _uiState.value.copy(
                phase = VoiceSearchPhase.ERROR,
                errorMessage = "Could not start microphone recognition. Check microphone access."
            )
        }
    }

    private fun buildRecognitionIntent(
        mode: VoiceLanguageMode,
        status: SpeechEnvironmentStatus
    ): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, mode.primaryLocaleTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, mode.primaryLocaleTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            // Keep wait window comfortable for natural Bangla & mixed English pauses,
            // waiting until speaker finishes before finalizing.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                mode == VoiceLanguageMode.AUTO_BN_EN
            ) {
                putExtra("android.speech.extra.ENABLE_LANGUAGE_SWITCH", "balanced")
            }

            if (status.path == RecognitionPath.ON_DEVICE_OFFLINE ||
                status.path == RecognitionPath.LEGACY_OFFLINE_FALLBACK
            ) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
    }

    private fun createListener(
        gen: Long,
        mode: VoiceLanguageMode,
        isPipeSession: Boolean
    ): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (gen != sessionGeneration) return
                _uiState.value = _uiState.value.copy(
                    phase = VoiceSearchPhase.LISTENING,
                    errorMessage = null
                )
            }

            override fun onBeginningOfSpeech() {
                if (gen != sessionGeneration) return
                _uiState.value = _uiState.value.copy(
                    phase = VoiceSearchPhase.LISTENING,
                    isSpeechDetected = true
                )
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (gen != sessionGeneration || isPipeSession) return
                val level = voiceAnalyzer.onEngineRmsChanged(rmsdB)
                _uiState.value = _uiState.value.copy(
                    rmsLevel = level,
                    isSpeechDetected = _uiState.value.isSpeechDetected ||
                        voiceAnalyzer.hasDetectedRealSpeech
                )
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (gen != sessionGeneration || hasFinalizedCurrentSession) return
                audioPipeline.stopAndRelease()
                _uiState.value = _uiState.value.copy(phase = VoiceSearchPhase.PROCESSING)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (gen != sessionGeneration || hasFinalizedCurrentSession) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                val preview = SpeechResultFilter.cleanPartialPreview(partial)
                if (preview.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        partialTranscript = preview,
                        isSpeechDetected = true
                    )
                }
            }

            override fun onResults(results: Bundle?) {
                if (gen != sessionGeneration || hasFinalizedCurrentSession) return
                hasFinalizedCurrentSession = true

                val hypotheses = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val speechSeen = _uiState.value.isSpeechDetected || voiceAnalyzer.hasDetectedRealSpeech

                val outcome = SpeechResultFilter.evaluateResults(
                    hypotheses = hypotheses,
                    confidenceScores = scores,
                    languageMode = mode,
                    speechDetectedByVad = speechSeen,
                    knownVocabulary = knownVocabularyProvider()
                )

                stopInternal(resetPhase = false)

                when (outcome) {
                    is FilteredSpeechOutcome.Accepted -> {
                        _uiState.value = _uiState.value.copy(
                            phase = VoiceSearchPhase.IDLE,
                            partialTranscript = outcome.query,
                            errorMessage = null
                        )
                        onFinalQueryAccepted(outcome.query)
                    }
                    is FilteredSpeechOutcome.RejectedLowConfidence -> {
                        _uiState.value = _uiState.value.copy(
                            phase = VoiceSearchPhase.ERROR,
                            errorMessage = outcome.reason
                        )
                    }
                    is FilteredSpeechOutcome.RejectedUnreliable -> {
                        _uiState.value = _uiState.value.copy(
                            phase = VoiceSearchPhase.ERROR,
                            errorMessage = outcome.reason
                        )
                    }
                }
            }

            override fun onError(error: Int) {
                if (gen != sessionGeneration || hasFinalizedCurrentSession) return

                // If pipe capture errored on an OEM device, transparently fall back to direct mic once
                if (isPipeSession && !disablePipeForSession &&
                    (error == SpeechRecognizer.ERROR_AUDIO || error == SpeechRecognizer.ERROR_CLIENT)
                ) {
                    disablePipeForSession = true
                    startListening(mode)
                    return
                }

                // Recover cleanly from transient recognizer busy once
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && retryBusyCount < 1) {
                    retryBusyCount++
                    stopInternal(resetPhase = false)
                    mainHandler.postDelayed({
                        if (gen == sessionGeneration) {
                            startListening(mode)
                        }
                    }, 350L)
                    return
                }

                hasFinalizedCurrentSession = true
                stopInternal(resetPhase = false)

                val message = mapSpeechErrorToUserMessage(
                    error = error,
                    mode = mode,
                    isOnline = SpeechAvailabilityChecker.isNetworkConnected(context)
                )
                _uiState.value = _uiState.value.copy(
                    phase = VoiceSearchPhase.ERROR,
                    errorMessage = message
                )
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    private fun stopInternal(resetPhase: Boolean) {
        mainHandler.removeCallbacksAndMessages(null)
        audioPipeline.stopAndRelease()
        try {
            activeReadPipeFd?.close()
        } catch (_: Exception) {}
        activeReadPipeFd = null

        val recognizer = speechRecognizer
        speechRecognizer = null
        if (recognizer != null) {
            try {
                recognizer.cancel()
            } catch (_: Exception) {}
            try {
                recognizer.destroy()
            } catch (_: Exception) {}
        }

        if (resetPhase) {
            _uiState.value = _uiState.value.copy(
                phase = VoiceSearchPhase.IDLE,
                partialTranscript = "",
                errorMessage = null,
                rmsLevel = 0f,
                isSpeechDetected = false
            )
        }
    }

    companion object {
        fun mapSpeechErrorToUserMessage(
            error: Int,
            mode: VoiceLanguageMode,
            isOnline: Boolean
        ): String {
            return when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Microphone permission is required for Voice Search."
                SpeechRecognizer.ERROR_AUDIO ->
                    "Microphone audio error. Close other apps using the mic and try again."
                SpeechRecognizer.ERROR_NO_MATCH ->
                    "Couldn't recognize any words clearly. Please speak again."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    "No speech detected. Tap the microphone and speak clearly."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    if (!isOnline) {
                        "No internet connection and offline ${mode.displayName} speech model is unavailable."
                    } else {
                        "Network error during voice recognition. Please check your connection and retry."
                    }
                11 -> // ERROR_SERVER_DISCONNECTED
                    "Speech recognition service disconnected. Please try again."
                12, 13 -> // ERROR_LANGUAGE_NOT_SUPPORTED / ERROR_LANGUAGE_UNAVAILABLE
                    if (!isOnline) {
                        "Offline ${mode.displayName} language model is not installed on this device."
                    } else {
                        "${mode.displayName} recognition is not supported by your device's speech engine."
                    }
                14 -> // ERROR_CANNOT_CHECK_SUPPORT
                    "Unable to verify speech language support on this device."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    "Microphone recognition is busy. Please wait a moment and try again."
                SpeechRecognizer.ERROR_SERVER,
                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
                    "Speech recognition service is temporarily unavailable. Please try again."
                SpeechRecognizer.ERROR_CLIENT ->
                    "Voice recognition session interrupted. Tap retry to speak again."
                else ->
                    "Voice recognition failed (error $error). Please try again."
            }
        }
    }
}
