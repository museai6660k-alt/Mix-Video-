package com.example.playback

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.amr.AmrExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor

enum class VideoEngineBackend(val badgeLabel: String, val detailLabel: String) {
    MEDIA3_EXOPLAYER("Media3", "Media3 ExoPlayer (Hardware Preferred)"),
    LIBVLC_HW("VLC-HW", "LibVLC Universal Engine (Hardware + FFmpeg Fallback)"),
    LIBVLC_SW_FFMPEG("FFmpeg", "LibVLC Universal Engine (Pure Software FFmpeg)")
}

enum class DecoderPlaybackMode(val badgeLabel: String, val detailLabel: String) {
    HARDWARE_PREFERRED("HW", "Hardware Decoder (Preferred)"),
    ALTERNATIVE_DECODER("ALT", "Alternative Decoder Fallback"),
    SOFTWARE_DECODER_PREFERRED("SW", "Software Decoder Fallback"),
    VIDEO_ONLY_AUDIO_MUTED("V-ONLY", "Video Only (Unsupported Audio Disabled)")
}

enum class FailureCategory {
    CONTAINER_UNSUPPORTED,
    CONTAINER_MALFORMED,
    VIDEO_DECODER_UNSUPPORTED,
    AUDIO_DECODER_UNSUPPORTED,
    IO_ERROR,
    UNKNOWN
}

data class PlaybackFailureDiagnosis(
    val category: FailureCategory,
    val title: String,
    val reason: String,
    val failingMime: String?,
    val containerLabel: String,
    val failedDecoderName: String?,
    val canTrySoftwareDecoder: Boolean,
    val canContinueWithoutAudio: Boolean
)

sealed class DecoderFallbackAction {
    data class RetryWithMode(
        val nextMode: DecoderPlaybackMode,
        val excludeDecoderName: String? = null,
        val notice: String
    ) : DecoderFallbackAction()

    data class ShowFailure(val diagnosis: PlaybackFailureDiagnosis) : DecoderFallbackAction()
}

/**
 * Pure, loop-safe state machine deciding the next real decoder fallback step
 * when ExoPlayer raises a [PlaybackException].
 *
 * Guarantees:
 * - Never retries infinitely on the same decoder mode.
 * - Handles audio and video failures independently.
 * - Never masks an unplayable format as success or leaves a silent black screen.
 */
class DecoderFallbackController {

    private val attemptedModes = mutableSetOf<DecoderPlaybackMode>()
    private val failedDecoders = mutableSetOf<String>()

    var currentMode: DecoderPlaybackMode = DecoderPlaybackMode.HARDWARE_PREFERRED
        private set

    val excludedDecoderNames: Set<String>
        get() = failedDecoders.toSet()

    fun reset() {
        attemptedModes.clear()
        failedDecoders.clear()
        currentMode = DecoderPlaybackMode.HARDWARE_PREFERRED
    }

    fun recordSuccessfulStart() {
        attemptedModes.add(currentMode)
    }

    fun evaluateFailure(
        errorCode: Int,
        errorCodeName: String,
        failingMime: String?,
        isVideoTrack: Boolean,
        isAudioTrack: Boolean,
        failedDecoderName: String?,
        fileNameOrUri: String,
        hasSoftwareDecoderForMime: Boolean,
        hasAlternateDecoderForMime: Boolean,
        isVideoOnlyAllowed: Boolean = true,
        rawMessage: String? = null
    ): DecoderFallbackAction {
        attemptedModes.add(currentMode)
        if (!failedDecoderName.isNullOrBlank()) {
            failedDecoders.add(failedDecoderName)
        }

        val ext = MediaFormatCatalog.extractExtension(fileNameOrUri)
        val containerSpec = MediaFormatCatalog.findContainerByExtension(ext)
        val containerLabel = containerSpec?.name ?: ext.uppercase().ifBlank { "Unknown" }
        val codecLabel = MediaFormatCatalog.humanReadableCodecName(failingMime)

        val category = classifyFailure(
            errorCode = errorCode,
            isVideoTrack = isVideoTrack,
            isAudioTrack = isAudioTrack,
            failingMime = failingMime
        )

        // Automatic fallback chain for decoder errors (strictly capped to prevent loops)
        if (category == FailureCategory.VIDEO_DECODER_UNSUPPORTED ||
            category == FailureCategory.AUDIO_DECODER_UNSUPPORTED
        ) {
            if (currentMode == DecoderPlaybackMode.HARDWARE_PREFERRED &&
                DecoderPlaybackMode.ALTERNATIVE_DECODER !in attemptedModes &&
                (!failedDecoderName.isNullOrBlank() || hasAlternateDecoderForMime)
            ) {
                currentMode = DecoderPlaybackMode.ALTERNATIVE_DECODER
                return DecoderFallbackAction.RetryWithMode(
                    nextMode = DecoderPlaybackMode.ALTERNATIVE_DECODER,
                    excludeDecoderName = failedDecoderName,
                    notice = "Retrying $codecLabel with an alternate decoder…"
                )
            }

            if (currentMode != DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED &&
                DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED !in attemptedModes &&
                hasSoftwareDecoderForMime
            ) {
                currentMode = DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED
                return DecoderFallbackAction.RetryWithMode(
                    nextMode = DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED,
                    excludeDecoderName = failedDecoderName,
                    notice = "Switched $codecLabel to software decoding."
                )
            }

            // Independent audio failure recovery: continue video without crashing into a black screen
            if (category == FailureCategory.AUDIO_DECODER_UNSUPPORTED &&
                isVideoOnlyAllowed &&
                currentMode != DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED &&
                DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED !in attemptedModes
            ) {
                currentMode = DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED
                return DecoderFallbackAction.RetryWithMode(
                    nextMode = DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED,
                    excludeDecoderName = failedDecoderName,
                    notice = "Audio codec ($codecLabel) isn't supported on this device — playing video only."
                )
            }
        }

        val diagnosis = buildDiagnosis(
            category = category,
            errorCodeName = errorCodeName,
            failingMime = failingMime,
            codecLabel = codecLabel,
            containerLabel = containerLabel,
            containerNotes = containerSpec?.notes,
            failedDecoderName = failedDecoderName,
            hasSoftwareDecoderForMime = hasSoftwareDecoderForMime,
            canMuteAudio = category == FailureCategory.AUDIO_DECODER_UNSUPPORTED &&
                isVideoOnlyAllowed &&
                currentMode != DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED,
            rawMessage = rawMessage
        )
        return DecoderFallbackAction.ShowFailure(diagnosis)
    }

    fun forceMode(mode: DecoderPlaybackMode) {
        currentMode = mode
        attemptedModes.add(mode)
    }

    private fun classifyFailure(
        errorCode: Int,
        isVideoTrack: Boolean,
        isAudioTrack: Boolean,
        failingMime: String?
    ): FailureCategory = when (errorCode) {
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> FailureCategory.CONTAINER_UNSUPPORTED
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> FailureCategory.CONTAINER_MALFORMED
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> {
            val mimeLower = failingMime?.lowercase().orEmpty()
            when {
                isAudioTrack || mimeLower.startsWith("audio/") -> FailureCategory.AUDIO_DECODER_UNSUPPORTED
                isVideoTrack || mimeLower.startsWith("video/") -> FailureCategory.VIDEO_DECODER_UNSUPPORTED
                else -> FailureCategory.VIDEO_DECODER_UNSUPPORTED
            }
        }
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> FailureCategory.IO_ERROR
        else -> {
            val mimeLower = failingMime?.lowercase().orEmpty()
            when {
                isAudioTrack || mimeLower.startsWith("audio/") -> FailureCategory.AUDIO_DECODER_UNSUPPORTED
                isVideoTrack || mimeLower.startsWith("video/") -> FailureCategory.VIDEO_DECODER_UNSUPPORTED
                else -> FailureCategory.UNKNOWN
            }
        }
    }

    private fun buildDiagnosis(
        category: FailureCategory,
        errorCodeName: String,
        failingMime: String?,
        codecLabel: String,
        containerLabel: String,
        containerNotes: String?,
        failedDecoderName: String?,
        hasSoftwareDecoderForMime: Boolean,
        canMuteAudio: Boolean,
        rawMessage: String?
    ): PlaybackFailureDiagnosis {
        val codecSpec = MediaFormatCatalog.findVideoCodecByMime(failingMime)
            ?: MediaFormatCatalog.findAudioCodecByMime(failingMime)
        val licensingHint = when (codecSpec?.status) {
            SupportStatus.DEVICE_OR_LICENSE_DEPENDENT ->
                " This codec requires a device-licensed decoder or an optional external FFmpeg build."
            SupportStatus.REQUIRES_EXTERNAL_FFMPEG ->
                " Stock Apache-2.0 Media3 does not include this proprietary/legacy decoder."
            else -> ""
        }

        val (title, reason) = when (category) {
            FailureCategory.CONTAINER_UNSUPPORTED -> {
                val extra = if (!containerNotes.isNullOrBlank()) " $containerNotes" else ""
                "Unsupported Container ($containerLabel)" to
                    "This $containerLabel file format isn't supported by the built-in Media3 demuxers.$extra"
            }
            FailureCategory.CONTAINER_MALFORMED -> {
                "Damaged or Unreadable File" to
                    "The $containerLabel container header or index could not be parsed ($errorCodeName)."
            }
            FailureCategory.VIDEO_DECODER_UNSUPPORTED -> {
                val decoderNote = if (!failedDecoderName.isNullOrBlank()) " (failed: $failedDecoderName)" else ""
                "Unsupported Video Codec ($codecLabel)" to
                    "No compatible decoder on this device could decode $codecLabel$decoderNote.$licensingHint"
            }
            FailureCategory.AUDIO_DECODER_UNSUPPORTED -> {
                val decoderNote = if (!failedDecoderName.isNullOrBlank()) " (failed: $failedDecoderName)" else ""
                "Unsupported Audio Codec ($codecLabel)" to
                    "No compatible decoder on this device could decode $codecLabel$decoderNote.$licensingHint"
            }
            FailureCategory.IO_ERROR -> {
                "File Access Error" to
                    "Could not read the media stream (${rawMessage?.takeIf { it.isNotBlank() } ?: errorCodeName})."
            }
            FailureCategory.UNKNOWN -> {
                "Playback Failed ($containerLabel)" to
                    (rawMessage?.takeIf { it.isNotBlank() } ?: "Unexpected playback error ($errorCodeName).")
            }
        }

        return PlaybackFailureDiagnosis(
            category = category,
            title = title,
            reason = reason,
            failingMime = failingMime,
            containerLabel = containerLabel,
            failedDecoderName = failedDecoderName,
            canTrySoftwareDecoder = hasSoftwareDecoderForMime,
            canContinueWithoutAudio = canMuteAudio
        )
    }
}

/**
 * Pure, loop-safe dual-engine video routing coordinator:
 * 1) Pre-routes non-Media3 containers (WMV, ASF, RM, RMVB, MXF, DVR-MS, WTV, VOB, etc.) directly to LibVLC HW.
 * 2) When Media3 encounters ANY container error, decoder failure, OR unsupported video track
 *    (audio-only black screen), automatically hands off to LibVLC HW (MediaCodec + FFmpeg).
 * 3) When LibVLC HW fails or outputs no video frames, automatically retries pure FFmpeg software decoding.
 * 4) If even pure FFmpeg fails, stops cleanly and emits an honest diagnosis (never loops or hides errors).
 */
class VideoEngineCoordinator {
    private val attemptedBackends = mutableSetOf<VideoEngineBackend>()

    var activeBackend: VideoEngineBackend = VideoEngineBackend.MEDIA3_EXOPLAYER
        private set

    fun selectInitialBackend(fileNameOrUri: String): VideoEngineBackend {
        attemptedBackends.clear()
        activeBackend = if (MediaFormatCatalog.shouldPreRouteToLibVlc(fileNameOrUri)) {
            VideoEngineBackend.LIBVLC_HW
        } else {
            VideoEngineBackend.MEDIA3_EXOPLAYER
        }
        return activeBackend
    }

    fun markSucceeded(backend: VideoEngineBackend) {
        attemptedBackends.add(backend)
    }

    fun forceBackend(backend: VideoEngineBackend) {
        activeBackend = backend
        attemptedBackends.add(backend)
    }

    fun nextFallbackBackendAfterFailure(current: VideoEngineBackend): VideoEngineBackend? {
        attemptedBackends.add(current)
        val next = when (current) {
            VideoEngineBackend.MEDIA3_EXOPLAYER -> VideoEngineBackend.LIBVLC_HW
            VideoEngineBackend.LIBVLC_HW -> VideoEngineBackend.LIBVLC_SW_FFMPEG
            VideoEngineBackend.LIBVLC_SW_FFMPEG -> null
        }
        return if (next != null && next !in attemptedBackends) {
            activeBackend = next
            next
        } else {
            null
        }
    }

    fun reset() {
        attemptedBackends.clear()
        activeBackend = VideoEngineBackend.MEDIA3_EXOPLAYER
    }
}

@OptIn(UnstableApi::class)
object MixVideoPlayerEngine {

    /**
     * Configures ExoPlayer's [DefaultExtractorsFactory] for the widest container & seeking support
     * available in Apache-2.0 AndroidX Media3 (MP4/MOV/M4V/3GP/3G2/MKV/WebM/AVI/FLV/TS/MTS/M2TS/PS/OGG/MP3/FLAC/WAV/AC3/E-AC3/AMR).
     */
    fun buildExtractorsFactory(): DefaultExtractorsFactory {
        return DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setAdtsExtractorFlags(AdtsExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setAmrExtractorFlags(AmrExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setTsExtractorMode(TsExtractor.MODE_MULTI_PMT)
            .setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 2)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                    DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS
            )
    }

    /**
     * Computes memory-safe streaming buffer parameters (never loads full files into RAM).
     */
    fun computeBufferConfig(isLowRamDevice: Boolean, audioOnly: Boolean): BufferConfig {
        return when {
            audioOnly && isLowRamDevice -> BufferConfig(
                minBufferMs = 4_000,
                maxBufferMs = 12_000,
                bufferForPlaybackMs = 200,
                bufferForPlaybackAfterRebufferMs = 400,
                backBufferMs = 6_000,
                targetBufferBytes = 4 * 1024 * 1024 // 4 MB cap
            )
            audioOnly -> BufferConfig(
                minBufferMs = 5_000,
                maxBufferMs = 15_000,
                bufferForPlaybackMs = 250,
                bufferForPlaybackAfterRebufferMs = 500,
                backBufferMs = 10_000,
                targetBufferBytes = 8 * 1024 * 1024 // 8 MB cap
            )
            isLowRamDevice -> BufferConfig(
                minBufferMs = 3_000,
                maxBufferMs = 10_000,
                bufferForPlaybackMs = 250,
                bufferForPlaybackAfterRebufferMs = 500,
                backBufferMs = 5_000,
                targetBufferBytes = 8 * 1024 * 1024 // 8 MB cap
            )
            else -> BufferConfig(
                minBufferMs = 4_000,
                maxBufferMs = 12_000,
                bufferForPlaybackMs = 250,
                bufferForPlaybackAfterRebufferMs = 500,
                backBufferMs = 6_000,
                targetBufferBytes = 24 * 1024 * 1024 // 24 MB cap
            )
        }
    }

    data class BufferConfig(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
        val backBufferMs: Int,
        val targetBufferBytes: Int
    )

    fun buildLoadControl(context: Context, audioOnly: Boolean): DefaultLoadControl {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val cfg = computeBufferConfig(isLowRamDevice = isLowRam, audioOnly = audioOnly)
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                cfg.minBufferMs,
                cfg.maxBufferMs,
                cfg.bufferForPlaybackMs,
                cfg.bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(cfg.targetBufferBytes)
            .setBackBuffer(cfg.backBufferMs, false)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }

    /**
     * Builds a real [MediaCodecSelector] honoring the requested fallback mode:
     * - [DecoderPlaybackMode.HARDWARE_PREFERRED]: default selector (HW first for battery & thermals).
     * - [DecoderPlaybackMode.ALTERNATIVE_DECODER]: excludes decoders that already failed.
     * - [DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED]: orders software decoders ahead of HW.
     */
    fun buildCodecSelector(
        mode: DecoderPlaybackMode,
        excludedDecoderNames: Set<String> = emptySet()
    ): MediaCodecSelector {
        if (mode == DecoderPlaybackMode.HARDWARE_PREFERRED && excludedDecoderNames.isEmpty()) {
            return MediaCodecSelector.DEFAULT
        }
        return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val allInfos: List<MediaCodecInfo> = MediaCodecSelector.DEFAULT
                .getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)

            val filtered = if (excludedDecoderNames.isNotEmpty()) {
                val withoutFailed = allInfos.filterNot { it.name in excludedDecoderNames }
                if (withoutFailed.isNotEmpty()) withoutFailed else allInfos
            } else {
                allInfos
            }

            when (mode) {
                DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED -> {
                    val sw = filtered.filter { MediaCodecCapabilityInspector.isSoftwareCodecName(it.name) || it.softwareOnly }
                    val hw = filtered.filterNot { MediaCodecCapabilityInspector.isSoftwareCodecName(it.name) || it.softwareOnly }
                    sw + hw
                }
                else -> filtered
            }
        }
    }

    fun buildRenderersFactory(
        context: Context,
        mode: DecoderPlaybackMode,
        excludedDecoderNames: Set<String> = emptySet(),
        stereoBalanceProcessor: StereoBalanceAudioProcessor? = null
    ): DefaultRenderersFactory {
        val extMode = when (mode) {
            DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }
        val factory = if (stereoBalanceProcessor != null) {
            object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink {
                    return DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(arrayOf(stereoBalanceProcessor))
                        .build()
                }
            }
        } else {
            DefaultRenderersFactory(context)
        }
        return factory
            .setExtensionRendererMode(extMode)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(buildCodecSelector(mode, excludedDecoderNames))
    }

    fun buildVideoPlayer(
        context: Context,
        mode: DecoderPlaybackMode = DecoderPlaybackMode.HARDWARE_PREFERRED,
        excludedDecoderNames: Set<String> = emptySet(),
        audioAttributes: AudioAttributes? = null,
        enableSubtitles: Boolean = true,
        stereoBalanceProcessor: StereoBalanceAudioProcessor? = null
    ): ExoPlayer {
        val attrs = audioAttributes ?: AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(context, buildExtractorsFactory())
        val renderersFactory = buildRenderersFactory(context, mode, excludedDecoderNames, stereoBalanceProcessor)
        val loadControl = buildLoadControl(context, audioOnly = false)

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(attrs, true)
            .build().apply {
                playWhenReady = true
                setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enableSubtitles)
                    .setTrackTypeDisabled(
                        C.TRACK_TYPE_AUDIO,
                        mode == DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED
                    )
                    .build()
            }
    }

    /**
     * Disables ONLY video track selection when entering background audio-only mode so hardware
     * video surface/decoder work is suspended cleanly without recreating the player or resetting
     * the audio clock/pipeline.
     */
    fun setVideoTrackDisabledForBackground(exoPlayer: ExoPlayer, disabled: Boolean) {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
            .build()
    }

    fun setSubtitlesEnabled(exoPlayer: ExoPlayer, enabled: Boolean) {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .build()
    }

    fun buildAudioPlayer(
        context: Context,
        mode: DecoderPlaybackMode = DecoderPlaybackMode.HARDWARE_PREFERRED,
        excludedDecoderNames: Set<String> = emptySet()
    ): ExoPlayer {
        val attrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(context, buildExtractorsFactory())
        val renderersFactory = buildRenderersFactory(context, mode, excludedDecoderNames)
        val loadControl = buildLoadControl(context, audioOnly = true)

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build().apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            }
    }

    /**
     * Detects the classic Media3 "silent black screen with audio" condition where a container has
     * at least one video track but NONE of them can be decoded by device MediaCodec/ExoPlayer.
     */
    fun findUnsupportedVideoMime(tracks: Tracks): String? {
        var sawVideoTrack = false
        var anyVideoSupported = false
        var firstUnsupportedVideoMime: String? = null

        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until group.length) {
                sawVideoTrack = true
                if (group.isTrackSupported(i)) {
                    anyVideoSupported = true
                } else if (firstUnsupportedVideoMime == null) {
                    firstUnsupportedVideoMime = group.getTrackFormat(i).sampleMimeType ?: "video/unknown"
                }
            }
        }
        return if (sawVideoTrack && !anyVideoSupported) firstUnsupportedVideoMime else null
    }

    /**
     * Builds a progressive [MediaItem] WITHOUT forcing a container MIME type on local files
     * so Media3's extractors always sniff actual magic bytes (prevents misnamed container failures).
     */
    fun createMediaItem(uriString: String, @Suppress("UNUSED_PARAMETER") fileNameHint: String = ""): MediaItem {
        return MediaItem.Builder()
            .setUri(Uri.parse(uriString))
            .setMediaId(uriString)
            .build()
    }

    /**
     * Extracts exact failing renderer/codec info from a Media3 [PlaybackException]
     * to feed into [DecoderFallbackController].
     */
    fun extractErrorDetails(error: PlaybackException): ErrorContext {
        val exoErr = error as? ExoPlaybackException
        val rendererFormat = exoErr?.rendererFormat
        val failingMime = rendererFormat?.sampleMimeType
        val isVideo = exoErr?.type == ExoPlaybackException.TYPE_RENDERER &&
            (failingMime?.startsWith("video/") == true || exoErr.rendererName?.contains("Video", ignoreCase = true) == true)
        val isAudio = exoErr?.type == ExoPlaybackException.TYPE_RENDERER &&
            (failingMime?.startsWith("audio/") == true || exoErr.rendererName?.contains("Audio", ignoreCase = true) == true)
        val failedDecoderName = extractDecoderNameFromCause(error.cause)

        return ErrorContext(
            errorCode = error.errorCode,
            errorCodeName = error.errorCodeName,
            failingMime = failingMime,
            isVideoTrack = isVideo,
            isAudioTrack = isAudio,
            failedDecoderName = failedDecoderName,
            rawMessage = error.localizedMessage ?: error.message
        )
    }

    private fun extractDecoderNameFromCause(cause: Throwable?): String? {
        var cur = cause
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is androidx.media3.exoplayer.mediacodec.MediaCodecRenderer.DecoderInitializationException) {
                return cur.codecInfo?.name
            }
            if (cur is androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException) {
                return cur.codecInfo?.name
            }
            cur = cur.cause
            depth++
        }
        return null
    }

    data class ErrorContext(
        val errorCode: Int,
        val errorCodeName: String,
        val failingMime: String?,
        val isVideoTrack: Boolean,
        val isAudioTrack: Boolean,
        val failedDecoderName: String?,
        val rawMessage: String?
    )
}
