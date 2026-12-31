package com.example.playback

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class CodecCapabilityReport(
    val mimeType: String,
    val hardwareDecoders: List<String>,
    val softwareDecoders: List<String>,
    val supports10Bit: Boolean,
    val maxWidth: Int,
    val maxHeight: Int
) {
    val hasHardwareDecoder: Boolean get() = hardwareDecoders.isNotEmpty()
    val hasSoftwareDecoder: Boolean get() = softwareDecoders.isNotEmpty()
    val isPlayable: Boolean get() = hasHardwareDecoder || hasSoftwareDecoder

    val preferredModeLabel: String
        get() = when {
            hasHardwareDecoder && hasSoftwareDecoder -> "Hardware (SW fallback ready)"
            hasHardwareDecoder -> "Hardware"
            hasSoftwareDecoder -> "Software"
            else -> "Unavailable on this device"
        }
}

data class DetectedStreamInfo(
    val title: String,
    val isVideo: Boolean,
    val mimeType: String?,
    val codecName: String,
    val profileLevel: String? = null,
    val resolution: String? = null,
    val frameRate: String? = null,
    val bitDepth: String? = null,
    val dynamicRange: String? = null,
    val colorSpace: String? = null,
    val bitrate: String? = null,
    val language: String? = null,
    val channels: String? = null,
    val sampleRate: String? = null,
    val decoderSupport: String? = null
)

data class DetectedMediaInfo(
    val containerMime: String?,
    val containerLabel: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frameRateLabel: String?,
    val overallBitrateLabel: String?,
    val dateLabel: String?,
    val dynamicRangeLabel: String?,
    val colorSpaceLabel: String?,
    val bitDepthLabel: String?,
    val hasAudio: Boolean,
    val streams: List<DetectedStreamInfo>
)

/**
 * Inspects real Android MediaCodec capabilities and extracts genuine container, codec,
 * bit-depth, HDR/SDR, color-space, profile/level, and audio stream metadata.
 */
object MediaCodecCapabilityInspector {

    private val capabilityCache = ConcurrentHashMap<String, CodecCapabilityReport>()

    fun clearCache() {
        capabilityCache.clear()
    }

    /**
     * Classifies whether a MediaCodec decoder name corresponds to a software implementation.
     */
    fun isSoftwareCodecName(codecName: String): Boolean {
        val lower = codecName.lowercase(Locale.US)
        return lower.startsWith("omx.google.") ||
            lower.startsWith("c2.android.") ||
            lower.startsWith("c2.google.") ||
            lower.contains(".sw.") ||
            lower.contains("software") ||
            lower.contains("ffmpeg")
    }

    fun probeMimeCapability(mimeType: String?): CodecCapabilityReport {
        if (mimeType.isNullOrBlank()) {
            return CodecCapabilityReport(
                mimeType = "unknown",
                hardwareDecoders = emptyList(),
                softwareDecoders = emptyList(),
                supports10Bit = false,
                maxWidth = 0,
                maxHeight = 0
            )
        }
        val key = mimeType.lowercase(Locale.US)
        capabilityCache[key]?.let { return it }

        val hw = mutableListOf<String>()
        val sw = mutableListOf<String>()
        var supports10Bit = false
        var maxW = 0
        var maxH = 0

        runCatching {
            val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
            for (info in codecList.codecInfos) {
                if (info.isEncoder) continue
                val supportedTypes = runCatching { info.supportedTypes }.getOrNull() ?: continue
                if (supportedTypes.none { it.equals(key, ignoreCase = true) }) continue

                val isSw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isSoftwareOnly || !info.isHardwareAccelerated || isSoftwareCodecName(info.name)
                } else {
                    isSoftwareCodecName(info.name)
                }
                if (isSw) {
                    sw.add(info.name)
                } else {
                    hw.add(info.name)
                }

                runCatching {
                    val caps = info.getCapabilitiesForType(key)
                    caps.videoCapabilities?.let { vc ->
                        val w = vc.supportedWidths.upper
                        val h = vc.supportedHeights.upper
                        if (w > maxW) maxW = w
                        if (h > maxH) maxH = h
                    }
                    if (!supports10Bit) {
                        supports10Bit = has10BitProfile(key, caps)
                    }
                }
            }
        }

        val report = CodecCapabilityReport(
            mimeType = key,
            hardwareDecoders = hw.distinct(),
            softwareDecoders = sw.distinct(),
            supports10Bit = supports10Bit,
            maxWidth = maxW,
            maxHeight = maxH
        )
        capabilityCache[key] = report
        return report
    }

    private fun has10BitProfile(mime: String, caps: MediaCodecInfo.CodecCapabilities): Boolean {
        val levels = caps.profileLevels ?: return false
        return when (mime) {
            MimeTypes.VIDEO_H265 -> levels.any {
                it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                    it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus)
            }
            MimeTypes.VIDEO_VP9 -> levels.any {
                it.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2 ||
                    it.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        it.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR10Plus)
            }
            MimeTypes.VIDEO_AV1 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                levels.any {
                    it.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10 ||
                        it.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 ||
                        it.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus
                }
            } else {
                false
            }
            MimeTypes.VIDEO_DOLBY_VISION -> true
            else -> false
        }
    }

    /**
     * Strictly classifies dynamic range from real metadata.
     * NEVER falsely labels SDR or unknown streams as HDR!
     */
    fun classifyDynamicRange(
        mimeType: String?,
        colorTransfer: Int,
        colorSpace: Int,
        hasHdrStaticInfo: Boolean,
        codecsString: String? = null,
        profileInt: Int? = null
    ): String {
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        val codecLower = codecsString?.lowercase(Locale.US).orEmpty()

        if (mime == MimeTypes.VIDEO_DOLBY_VISION ||
            codecLower.startsWith("dvhe") ||
            codecLower.startsWith("dvh1") ||
            codecLower.startsWith("dva1") ||
            codecLower.startsWith("dvav")
        ) {
            return "Dolby Vision"
        }

        // MediaCodec HDR10+ profiles (explicitly signalled)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && profileInt != null) {
            val isHdr10PlusProfile =
                (mime == MimeTypes.VIDEO_H265 && profileInt == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus) ||
                    (mime == MimeTypes.VIDEO_VP9 && profileInt == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR10Plus) ||
                    (mime == MimeTypes.VIDEO_AV1 && profileInt == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus)
            if (isHdr10PlusProfile) return "HDR10+"
        }

        return when (colorTransfer) {
            C.COLOR_TRANSFER_ST2084 -> if (hasHdrStaticInfo || colorSpace == C.COLOR_SPACE_BT2020) "HDR10" else "HDR (PQ)"
            C.COLOR_TRANSFER_HLG -> "HLG"
            C.COLOR_TRANSFER_SDR, C.COLOR_TRANSFER_LINEAR, C.COLOR_TRANSFER_SRGB, C.COLOR_TRANSFER_GAMMA_2_2 -> "SDR"
            else -> if (colorSpace == C.COLOR_SPACE_BT709 || colorSpace == C.COLOR_SPACE_BT601) {
                "SDR"
            } else {
                "SDR"
            }
        }
    }

    fun classifyDynamicRangeFromColorInfo(format: Format): String {
        val color: ColorInfo? = format.colorInfo
        return classifyDynamicRange(
            mimeType = format.sampleMimeType,
            colorTransfer = color?.colorTransfer ?: Format.NO_VALUE,
            colorSpace = color?.colorSpace ?: Format.NO_VALUE,
            hasHdrStaticInfo = color?.hdrStaticInfo != null && color.hdrStaticInfo!!.isNotEmpty(),
            codecsString = format.codecs
        )
    }

    fun classifyColorSpace(colorSpace: Int): String? = when (colorSpace) {
        C.COLOR_SPACE_BT2020 -> "BT.2020 (WCG)"
        C.COLOR_SPACE_BT709 -> "BT.709"
        C.COLOR_SPACE_BT601 -> "BT.601"
        else -> null
    }

    private fun mapMediaFormatColorStandard(std: Int): Int = when (std) {
        MediaFormat.COLOR_STANDARD_BT2020 -> C.COLOR_SPACE_BT2020
        MediaFormat.COLOR_STANDARD_BT709 -> C.COLOR_SPACE_BT709
        MediaFormat.COLOR_STANDARD_BT601_NTSC, MediaFormat.COLOR_STANDARD_BT601_PAL -> C.COLOR_SPACE_BT601
        else -> Format.NO_VALUE
    }

    private fun mapMediaFormatColorTransfer(transfer: Int): Int = when (transfer) {
        MediaFormat.COLOR_TRANSFER_ST2084 -> C.COLOR_TRANSFER_ST2084
        MediaFormat.COLOR_TRANSFER_HLG -> C.COLOR_TRANSFER_HLG
        MediaFormat.COLOR_TRANSFER_SDR_VIDEO -> C.COLOR_TRANSFER_SDR
        MediaFormat.COLOR_TRANSFER_LINEAR -> C.COLOR_TRANSFER_LINEAR
        else -> Format.NO_VALUE
    }

    fun formatBitDepth(
        mimeType: String?,
        profileInt: Int?,
        colorInfo: ColorInfo?,
        codecsString: String? = null
    ): String? {
        if (colorInfo != null && colorInfo.lumaBitdepth != Format.NO_VALUE && colorInfo.lumaBitdepth > 0) {
            return "${colorInfo.lumaBitdepth}-bit"
        }
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        val lowerCodecs = codecsString?.lowercase(Locale.US).orEmpty()
        if (mime == MimeTypes.VIDEO_DOLBY_VISION) return "10-bit"
        if (lowerCodecs.startsWith("hvc1.2") || lowerCodecs.startsWith("hev1.2") ||
            lowerCodecs.startsWith("av01.0.08m.10") || lowerCodecs.contains(".10.")
        ) {
            return "10-bit"
        }
        if (lowerCodecs.contains(".12.")) return "12-bit"

        if (profileInt != null) {
            return when (mime) {
                MimeTypes.VIDEO_H265 -> when (profileInt) {
                    MediaCodecInfo.CodecProfileLevel.HEVCProfileMain -> "8-bit"
                    MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10,
                    MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 -> "10-bit"
                    else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        profileInt == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus
                    ) "10-bit" else null
                }
                MimeTypes.VIDEO_VP9 -> when (profileInt) {
                    MediaCodecInfo.CodecProfileLevel.VP9Profile0,
                    MediaCodecInfo.CodecProfileLevel.VP9Profile1 -> "8-bit"
                    MediaCodecInfo.CodecProfileLevel.VP9Profile2,
                    MediaCodecInfo.CodecProfileLevel.VP9Profile3,
                    MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR,
                    MediaCodecInfo.CodecProfileLevel.VP9Profile3HDR -> "10-bit"
                    else -> null
                }
                MimeTypes.VIDEO_AV1 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    when (profileInt) {
                        MediaCodecInfo.CodecProfileLevel.AV1ProfileMain8 -> "8-bit"
                        MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10,
                        MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10,
                        MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus -> "10-bit"
                        else -> null
                    }
                } else null
                MimeTypes.VIDEO_H264 -> when (profileInt) {
                    MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10 -> "10-bit"
                    MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline,
                    MediaCodecInfo.CodecProfileLevel.AVCProfileMain,
                    MediaCodecInfo.CodecProfileLevel.AVCProfileHigh -> "8-bit"
                    else -> null
                }
                else -> null
            }
        }
        return null
    }

    fun formatProfileLabel(mimeType: String?, profileInt: Int?): String? {
        if (profileInt == null || mimeType.isNullOrBlank()) return null
        val mime = mimeType.lowercase(Locale.US)
        return when (mime) {
            MimeTypes.VIDEO_H264 -> when (profileInt) {
                MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline -> "Baseline"
                MediaCodecInfo.CodecProfileLevel.AVCProfileMain -> "Main"
                MediaCodecInfo.CodecProfileLevel.AVCProfileExtended -> "Extended"
                MediaCodecInfo.CodecProfileLevel.AVCProfileHigh -> "High"
                MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10 -> "High 10"
                MediaCodecInfo.CodecProfileLevel.AVCProfileHigh422 -> "High 4:2:2"
                MediaCodecInfo.CodecProfileLevel.AVCProfileHigh444 -> "High 4:4:4"
                else -> "Profile $profileInt"
            }
            MimeTypes.VIDEO_H265 -> when (profileInt) {
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain -> "Main"
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 -> "Main 10"
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 -> "Main 10 HDR10"
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    profileInt == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus
                ) "Main 10 HDR10+" else "Profile $profileInt"
            }
            MimeTypes.VIDEO_VP9 -> when (profileInt) {
                MediaCodecInfo.CodecProfileLevel.VP9Profile0 -> "Profile 0 (8-bit)"
                MediaCodecInfo.CodecProfileLevel.VP9Profile1 -> "Profile 1 (8-bit 4:2:2/4:4:4)"
                MediaCodecInfo.CodecProfileLevel.VP9Profile2 -> "Profile 2 (10-bit)"
                MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR -> "Profile 2 HDR10"
                else -> "Profile $profileInt"
            }
            MimeTypes.VIDEO_AV1 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                when (profileInt) {
                    MediaCodecInfo.CodecProfileLevel.AV1ProfileMain8 -> "Main 8-bit"
                    MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10 -> "Main 10-bit"
                    MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 -> "Main 10 HDR10"
                    MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus -> "Main 10 HDR10+"
                    else -> "Profile $profileInt"
                }
            } else "Profile $profileInt"
            else -> "Profile $profileInt"
        }
    }

    fun formatChannels(count: Int): String? = when (count) {
        1 -> "1 ch (Mono)"
        2 -> "2 ch (Stereo)"
        6 -> "6 ch (5.1)"
        8 -> "8 ch (7.1)"
        else -> if (count > 0) "$count ch" else null
    }

    fun formatFrameRate(fps: Float): String? {
        if (!fps.isFinite() || fps <= 0f) return null
        val formatted = String.format(Locale.US, "%.2f", fps).trimEnd('0').trimEnd('.')
        return "$formatted fps"
    }

    /**
     * Inspects a media URI using MediaMetadataRetriever + MediaExtractor (always streaming headers,
     * never loading full file into RAM) to produce genuine stream metadata & decoder availability.
     */
    fun inspectMedia(
        context: Context,
        uriString: String,
        titleHint: String,
        fallbackWidth: Int = 0,
        fallbackHeight: Int = 0,
        fallbackDurationMs: Long = 0L
    ): DetectedMediaInfo {
        val uri = Uri.parse(uriString)
        val ext = MediaFormatCatalog.extractExtension(titleHint.ifBlank { uriString })
        val containerSpec = MediaFormatCatalog.findContainerByExtension(ext)

        var width = fallbackWidth
        var height = fallbackHeight
        var durationMs = fallbackDurationMs
        var mime: String? = containerSpec?.primaryMime
        var overallBitrateStr: String? = null
        var frameRateStr: String? = null
        var dateStr: String? = null
        var hasAudio = false
        var detectedDynamicRange: String? = null
        var detectedColorSpace: String? = null
        var detectedBitDepth: String? = null

        val scheme = uri.scheme?.lowercase(Locale.US)
        val rawFilePath = when {
            scheme == "file" -> uri.path?.takeIf { it.isNotBlank() }
            scheme.isNullOrBlank() && uriString.startsWith("/") -> uriString
            else -> null
        }

        if (scheme == "content") {
            runCatching { context.contentResolver.getType(uri) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) }
                ?.let { mime = it }
        }

        val retriever = MediaMetadataRetriever()
        try {
            if (rawFilePath != null) {
                retriever.setDataSource(rawFilePath)
            } else {
                retriever.setDataSource(context, uri)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.let {
                if (it > 0) width = it
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.let {
                if (it > 0) height = it
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                if (it > 0) durationMs = it
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let {
                if (it.isNotBlank()) mime = it
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { bps ->
                if (bps > 0) overallBitrateStr = "${bps / 1000} kbps"
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.let { fps ->
                frameRateStr = formatFrameRate(fps)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)?.let {
                if (it.isNotBlank()) dateStr = it
            }
            val audioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            hasAudio = audioMeta == "yes" || audioMeta == "true"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val colorTransfer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull()
                val colorStandard = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_STANDARD)?.toIntOrNull()
                if (colorTransfer != null || colorStandard != null) {
                    val mappedSpace = mapMediaFormatColorStandard(colorStandard ?: -1)
                    val mappedTransfer = mapMediaFormatColorTransfer(colorTransfer ?: -1)
                    detectedDynamicRange = classifyDynamicRange(
                        mimeType = mime,
                        colorTransfer = mappedTransfer,
                        colorSpace = mappedSpace,
                        hasHdrStaticInfo = false
                    )
                    detectedColorSpace = classifyColorSpace(mappedSpace)
                }
            }
        } catch (_: Exception) {
            // Non-framework container (e.g. some MKV/AVI/FLV/TS); fallback below keeps container info honest.
        } finally {
            runCatching { retriever.release() }
        }

        val streams = mutableListOf<DetectedStreamInfo>()
        val extractor = MediaExtractor()
        try {
            if (rawFilePath != null) {
                extractor.setDataSource(rawFilePath)
            } else {
                extractor.setDataSource(context, uri, null)
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = runCatching { format.getString(MediaFormat.KEY_MIME) }.getOrNull() ?: continue
                val isVideo = trackMime.startsWith("video/")
                val isAudio = trackMime.startsWith("audio/")
                if (!isVideo && !isAudio) continue

                val codecLabel = MediaFormatCatalog.humanReadableCodecName(trackMime)
                val capsReport = probeMimeCapability(trackMime)

                val trackBitrate = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    runCatching { format.getInteger(MediaFormat.KEY_BIT_RATE) }.getOrNull()
                        ?.takeIf { it > 0 }?.let { "${it / 1000} kbps" }
                } else null

                val lang = if (format.containsKey(MediaFormat.KEY_LANGUAGE)) {
                    runCatching { format.getString(MediaFormat.KEY_LANGUAGE) }.getOrNull()
                        ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                        ?.let { code ->
                            runCatching {
                                Locale.forLanguageTag(code).displayLanguage
                                    .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                            }.getOrNull() ?: code.uppercase(Locale.US)
                        }
                } else null

                if (isVideo) {
                    val w = if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                        runCatching { format.getInteger(MediaFormat.KEY_WIDTH) }.getOrNull()
                    } else width.takeIf { it > 0 }
                    val h = if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        runCatching { format.getInteger(MediaFormat.KEY_HEIGHT) }.getOrNull()
                    } else height.takeIf { it > 0 }
                    if (w != null && w > 0) width = w
                    if (h != null && h > 0) height = h

                    val fps = if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        val f = runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull()
                            ?: runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                        f?.let { formatFrameRate(it) } ?: frameRateStr
                    } else frameRateStr
                    if (fps != null) frameRateStr = fps

                    val profileInt = if (format.containsKey(MediaFormat.KEY_PROFILE)) {
                        runCatching { format.getInteger(MediaFormat.KEY_PROFILE) }.getOrNull()
                    } else null
                    val profileLabel = formatProfileLabel(trackMime, profileInt)

                    val colorStd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        format.containsKey(MediaFormat.KEY_COLOR_STANDARD)
                    ) mapMediaFormatColorStandard(runCatching { format.getInteger(MediaFormat.KEY_COLOR_STANDARD) }.getOrDefault(-1))
                    else Format.NO_VALUE

                    val colorTransfer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)
                    ) mapMediaFormatColorTransfer(runCatching { format.getInteger(MediaFormat.KEY_COLOR_TRANSFER) }.getOrDefault(-1))
                    else Format.NO_VALUE

                    val hasHdrStatic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        format.containsKey(MediaFormat.KEY_HDR_STATIC_INFO) &&
                        runCatching { format.getByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO)?.hasRemaining() == true }.getOrDefault(false)

                    val dynRange = classifyDynamicRange(
                        mimeType = trackMime,
                        colorTransfer = colorTransfer,
                        colorSpace = colorStd,
                        hasHdrStaticInfo = hasHdrStatic,
                        profileInt = profileInt
                    )
                    val colorSpaceLabel = classifyColorSpace(colorStd)
                    val bitDepth = formatBitDepth(trackMime, profileInt, null)

                    detectedDynamicRange = dynRange
                    if (colorSpaceLabel != null) detectedColorSpace = colorSpaceLabel
                    if (bitDepth != null) detectedBitDepth = bitDepth

                    streams.add(
                        DetectedStreamInfo(
                            title = "Video Stream ${streams.count { it.isVideo } + 1}",
                            isVideo = true,
                            mimeType = trackMime,
                            codecName = codecLabel,
                            profileLevel = profileLabel,
                            resolution = if (w != null && h != null && w > 0 && h > 0) "${w}x${h}" else null,
                            frameRate = fps,
                            bitDepth = bitDepth,
                            dynamicRange = dynRange,
                            colorSpace = colorSpaceLabel,
                            bitrate = trackBitrate ?: overallBitrateStr,
                            decoderSupport = capsReport.preferredModeLabel
                        )
                    )
                } else {
                    hasAudio = true
                    val ch = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrNull()
                            ?.let { formatChannels(it) }
                    } else null
                    val sr = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrNull()
                            ?.takeIf { it > 0 }?.let { "${it / 1000.0} kHz".replace(".0 kHz", " kHz") }
                    } else null

                    streams.add(
                        DetectedStreamInfo(
                            title = "Audio Stream ${streams.count { !it.isVideo } + 1}",
                            isVideo = false,
                            mimeType = trackMime,
                            codecName = codecLabel,
                            language = lang,
                            bitrate = trackBitrate,
                            channels = ch,
                            sampleRate = sr,
                            decoderSupport = capsReport.preferredModeLabel
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Extractor cannot parse non-framework containers; ExoPlayer Tracks enrichment supplies details during playback.
        } finally {
            runCatching { extractor.release() }
        }

        val finalContainerLabel = containerSpec?.name
            ?: mime?.substringAfter('/')?.uppercase(Locale.US)?.takeIf { it.isNotBlank() && it != "*" }
            ?: ext.uppercase(Locale.US)

        return DetectedMediaInfo(
            containerMime = mime,
            containerLabel = finalContainerLabel,
            width = width,
            height = height,
            durationMs = durationMs.coerceAtLeast(fallbackDurationMs),
            frameRateLabel = frameRateStr,
            overallBitrateLabel = overallBitrateStr,
            dateLabel = dateStr,
            dynamicRangeLabel = detectedDynamicRange,
            colorSpaceLabel = detectedColorSpace,
            bitDepthLabel = detectedBitDepth,
            hasAudio = hasAudio,
            streams = streams
        )
    }

    /**
     * Converts live ExoPlayer [Tracks] into genuine [DetectedStreamInfo] entries (works for MKV,
     * AVI, FLV, TS, M2TS, AC3, E-AC3, DTS, Opus, etc. even when Android's MediaExtractor cannot parse them).
     */
    fun extractStreamInfoFromTracks(tracks: Tracks): List<DetectedStreamInfo> {
        val result = mutableListOf<DetectedStreamInfo>()
        var videoCount = 0
        var audioCount = 0

        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO && group.type != C.TRACK_TYPE_AUDIO) continue
            val isVideo = group.type == C.TRACK_TYPE_VIDEO
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val mime = format.sampleMimeType
                val codecName = MediaFormatCatalog.humanReadableCodecName(mime)
                val caps = probeMimeCapability(mime)
                val bitrate = format.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" }

                if (isVideo) {
                    videoCount++
                    val dynRange = classifyDynamicRangeFromColorInfo(format)
                    val colorSpace = format.colorInfo?.let { classifyColorSpace(it.colorSpace) }
                    val bitDepth = formatBitDepth(mime, null, format.colorInfo, format.codecs)
                    result.add(
                        DetectedStreamInfo(
                            title = "Video Stream $videoCount",
                            isVideo = true,
                            mimeType = mime,
                            codecName = codecName,
                            profileLevel = format.codecs?.takeIf { it.isNotBlank() },
                            resolution = if (format.width > 0 && format.height > 0) "${format.width}x${format.height}" else null,
                            frameRate = formatFrameRate(format.frameRate),
                            bitDepth = bitDepth,
                            dynamicRange = dynRange,
                            colorSpace = colorSpace,
                            bitrate = bitrate,
                            decoderSupport = if (group.isTrackSupported(i)) caps.preferredModeLabel else "Unsupported by device decoder"
                        )
                    )
                } else {
                    audioCount++
                    val rawLang = format.language?.trim().orEmpty()
                    val lang = if (rawLang.isNotBlank() && !rawLang.equals("und", ignoreCase = true)) {
                        runCatching {
                            Locale.forLanguageTag(rawLang).displayLanguage
                                .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                        }.getOrNull() ?: rawLang.uppercase(Locale.US)
                    } else null
                    val sr = format.sampleRate.takeIf { it > 0 }
                        ?.let { "${it / 1000.0} kHz".replace(".0 kHz", " kHz") }
                    result.add(
                        DetectedStreamInfo(
                            title = "Audio Stream $audioCount",
                            isVideo = false,
                            mimeType = mime,
                            codecName = codecName,
                            language = lang,
                            bitrate = bitrate,
                            channels = formatChannels(format.channelCount),
                            sampleRate = sr,
                            decoderSupport = if (group.isTrackSupported(i)) caps.preferredModeLabel else "Unsupported by device decoder"
                        )
                    )
                }
            }
        }
        return result
    }
}
