package com.example.speech

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.concurrent.Executor

enum class RecognitionPath {
    ONLINE_SERVICE,
    ON_DEVICE_OFFLINE,
    LEGACY_OFFLINE_FALLBACK,
    UNAVAILABLE
}

data class SpeechEnvironmentStatus(
    val isOnline: Boolean,
    val isRecognitionServiceAvailable: Boolean,
    val isOnDeviceEngineAvailable: Boolean,
    val path: RecognitionPath,
    val installedOfflineLanguages: Set<String> = emptySet(),
    val unavailableReason: String? = null
)

/**
 * Checks real device connectivity, RecognitionService presence, and API 33+ offline language pack
 * support (for bn-BD and en-US) without ever faking offline availability.
 */
object SpeechAvailabilityChecker {

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            } else {
                true
            }
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun checkSyncBaseline(
        context: Context,
        mode: VoiceLanguageMode
    ): SpeechEnvironmentStatus {
        val online = isNetworkConnected(context)
        val hasService = try {
            SpeechRecognizer.isRecognitionAvailable(context)
        } catch (_: Exception) {
            false
        }
        val hasOnDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        return when {
            online && hasService -> SpeechEnvironmentStatus(
                isOnline = true,
                isRecognitionServiceAvailable = true,
                isOnDeviceEngineAvailable = hasOnDevice,
                path = RecognitionPath.ONLINE_SERVICE
            )
            online && hasOnDevice -> SpeechEnvironmentStatus(
                isOnline = true,
                isRecognitionServiceAvailable = false,
                isOnDeviceEngineAvailable = true,
                path = RecognitionPath.ON_DEVICE_OFFLINE
            )
            online -> SpeechEnvironmentStatus(
                isOnline = true,
                isRecognitionServiceAvailable = false,
                isOnDeviceEngineAvailable = false,
                path = RecognitionPath.UNAVAILABLE,
                unavailableReason = "No speech recognition service is installed on this device (install or enable Google Speech Services)."
            )
            // Offline cases
            hasOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> SpeechEnvironmentStatus(
                isOnline = false,
                isRecognitionServiceAvailable = hasService,
                isOnDeviceEngineAvailable = true,
                path = RecognitionPath.ON_DEVICE_OFFLINE
            )
            hasService -> SpeechEnvironmentStatus(
                isOnline = false,
                isRecognitionServiceAvailable = true,
                isOnDeviceEngineAvailable = hasOnDevice,
                path = RecognitionPath.LEGACY_OFFLINE_FALLBACK
            )
            else -> SpeechEnvironmentStatus(
                isOnline = false,
                isRecognitionServiceAvailable = false,
                isOnDeviceEngineAvailable = false,
                path = RecognitionPath.UNAVAILABLE,
                unavailableReason = "No internet connection and no offline speech recognition engine available for ${mode.displayName}."
            )
        }
    }

    /**
     * On API 33+, verifies whether the requested Bangla (bn-BD) / English (en-US) offline model
     * is actually installed on-device before claiming offline readiness.
     */
    fun checkOfflineLanguagePackAsync(
        context: Context,
        mode: VoiceLanguageMode,
        mainExecutor: Executor,
        onResult: (SpeechEnvironmentStatus) -> Unit
    ) {
        val baseline = checkSyncBaseline(context, mode)
        if (baseline.isOnline || baseline.path == RecognitionPath.UNAVAILABLE) {
            onResult(baseline)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && baseline.isOnDeviceEngineAvailable) {
            var probeRecognizer: SpeechRecognizer? = null
            try {
                probeRecognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                val probeIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, mode.primaryLocaleTag)
                }
                probeRecognizer.checkRecognitionSupport(
                    probeIntent,
                    mainExecutor,
                    object : RecognitionSupportCallback {
                        override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                            try {
                                probeRecognizer?.destroy()
                            } catch (_: Exception) {}

                            val installed = recognitionSupport.installedOnDeviceLanguages
                                .map { it.lowercase() }
                                .toSet()
                            val supported = recognitionSupport.supportedOnDeviceLanguages
                                .map { it.lowercase() }
                                .toSet()

                            val hasRequestedInstalled = isLocalePresent(mode, installed)
                            val isSupportedForDownload = isLocalePresent(mode, supported)

                            if (hasRequestedInstalled) {
                                onResult(
                                    baseline.copy(
                                        path = RecognitionPath.ON_DEVICE_OFFLINE,
                                        installedOfflineLanguages = installed,
                                        unavailableReason = null
                                    )
                                )
                            } else if (isSupportedForDownload) {
                                onResult(
                                    baseline.copy(
                                        path = RecognitionPath.UNAVAILABLE,
                                        installedOfflineLanguages = installed,
                                        unavailableReason = "Offline ${mode.displayName} model is not downloaded. Connect to internet or download it in Android Speech Recognition settings."
                                    )
                                )
                            } else {
                                onResult(
                                    baseline.copy(
                                        path = RecognitionPath.UNAVAILABLE,
                                        installedOfflineLanguages = installed,
                                        unavailableReason = "Offline recognition for ${mode.displayName} is not supported on this device. Connect to internet to search by voice."
                                    )
                                )
                            }
                        }

                        override fun onError(error: Int) {
                            try {
                                probeRecognizer?.destroy()
                            } catch (_: Exception) {}
                            onResult(
                                baseline.copy(
                                    path = RecognitionPath.UNAVAILABLE,
                                    unavailableReason = "No internet connection and unable to verify offline ${mode.displayName} language pack (error $error)."
                                )
                            )
                        }
                    }
                )
            } catch (_: Exception) {
                try {
                    probeRecognizer?.destroy()
                } catch (_: Exception) {}
                onResult(
                    baseline.copy(
                        path = RecognitionPath.UNAVAILABLE,
                        unavailableReason = "No internet connection and on-device speech service is unavailable."
                    )
                )
            }
            return
        }

        // Pre-API 33 offline path: pass EXTRA_PREFER_OFFLINE=true if system service exists;
        // if offline pack is missing on device, RecognitionListener catches ERROR_LANGUAGE_UNAVAILABLE/ERROR_NETWORK cleanly.
        onResult(baseline)
    }

    internal fun isLocalePresent(mode: VoiceLanguageMode, installedTagsLower: Set<String>): Boolean {
        if (installedTagsLower.isEmpty()) return false
        return when (mode) {
            VoiceLanguageMode.BANGLA_BD ->
                installedTagsLower.any { it.startsWith("bn") }
            VoiceLanguageMode.ENGLISH_US ->
                installedTagsLower.any { it.startsWith("en") }
            VoiceLanguageMode.AUTO_BN_EN ->
                installedTagsLower.any { it.startsWith("bn") } || installedTagsLower.any { it.startsWith("en") }
        }
    }
}
