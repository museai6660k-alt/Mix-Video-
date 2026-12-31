package com.example.playback

import androidx.media3.common.MimeTypes
import java.util.Locale

enum class SupportStatus(val label: String) {
    NATIVE_SUPPORTED("Supported (Media3 HW + LibVLC FFmpeg Fallback)"),
    HARDWARE_PREFERRED("Hardware Preferred (MediaCodec + LibVLC Fallback)"),
    SOFTWARE_FALLBACK("Software Fallback (FFmpeg / MediaCodec SW)"),
    LIBVLC_FFMPEG_SUPPORTED("Supported (LibVLC FFmpeg Native Engine)"),
    DEVICE_OR_LICENSE_DEPENDENT("Device / License Dependent"),
    REQUIRES_EXTERNAL_FFMPEG("Requires External Codec / SDK"),
    UNSUPPORTED("Unsupported")
}

data class ContainerFormatSpec(
    val name: String,
    val extensions: List<String>,
    val primaryMime: String?,
    val extractorStatus: SupportStatus,
    val extractorName: String,
    val notes: String
)

data class CodecFormatSpec(
    val name: String,
    val mimeTypes: List<String>,
    val isVideo: Boolean,
    val status: SupportStatus,
    val notes: String
)

data class HdrFormatSpec(
    val name: String,
    val status: SupportStatus,
    val notes: String
)

/**
 * Honest, licensing-aware capability catalog for Mix Video's dual VIDEO playback engine:
 * 1) AndroidX Media3 ExoPlayer 1.9.0 (Apache-2.0) — primary fast HW + HDR10/HDR10+/Dolby Vision engine.
 * 2) VideoLAN LibVLC 3.6.5 (LGPL-2.1-or-later) — bundled native FFmpeg + dav1d + libvpx + libmpeg2
 *    demuxer and video decoder engine for universal containers & codecs with HW -> SW FFmpeg fallback.
 *
 * Audio playback remains unchanged and separate.
 */
object MediaFormatCatalog {

    val LIBVLC_PRE_ROUTE_EXTENSIONS: Set<String> = setOf(
        "wmv", "asf", "rm", "rmvb", "mxf", "dvr-ms", "wtv", "nsv", "y4m", "nut",
        "ivf", "amv", "gxf", "pva", "ogv", "vob", "mod", "tod", "vro", "divx",
        "mpe", "mpv"
    )

    val VIDEO_CONTAINERS: List<ContainerFormatSpec> = listOf(
        ContainerFormatSpec("MP4", listOf("mp4"), MimeTypes.VIDEO_MP4, SupportStatus.NATIVE_SUPPORTED, "Media3 Mp4Extractor + LibVLC Fallback", "Full seeking, HDR, multi-audio."),
        ContainerFormatSpec("M4V", listOf("m4v"), MimeTypes.VIDEO_MP4, SupportStatus.NATIVE_SUPPORTED, "Media3 Mp4Extractor + LibVLC Fallback", "iTunes/MP4 video container."),
        ContainerFormatSpec("MOV", listOf("mov", "qt"), MimeTypes.VIDEO_MP4, SupportStatus.NATIVE_SUPPORTED, "Media3 Mp4Extractor + LibVLC Fallback", "QuickTime MOV incl. ProRes/DNxHD via LibVLC FFmpeg."),
        ContainerFormatSpec("MKV", listOf("mkv", "mk3d"), MimeTypes.VIDEO_MATROSKA, SupportStatus.NATIVE_SUPPORTED, "Media3 MatroskaExtractor + LibVLC Fallback", "Multi-track audio, HDR, Hi10P/MPEG-2/VC-1 fallback."),
        ContainerFormatSpec("WebM", listOf("webm"), MimeTypes.VIDEO_WEBM, SupportStatus.NATIVE_SUPPORTED, "Media3 MatroskaExtractor + LibVLC Fallback", "VP8/VP9/AV1 via HW or dav1d/FFmpeg."),
        ContainerFormatSpec("AVI", listOf("avi"), MimeTypes.VIDEO_AVI, SupportStatus.NATIVE_SUPPORTED, "Media3 AviExtractor + LibVLC Fallback", "DivX/Xvid/MJPEG/H.264/MPEG-4 Part 2."),
        ContainerFormatSpec("DivX", listOf("divx"), MimeTypes.VIDEO_AVI, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (AVI/DivX)", "Direct FFmpeg demuxing & MPEG-4/DivX decoding."),
        ContainerFormatSpec("FLV", listOf("flv"), MimeTypes.VIDEO_FLV, SupportStatus.NATIVE_SUPPORTED, "Media3 FlvExtractor + LibVLC Fallback", "H.264/Sorenson/VP6 FLV streams."),
        ContainerFormatSpec("F4V", listOf("f4v"), MimeTypes.VIDEO_MP4, SupportStatus.NATIVE_SUPPORTED, "Media3 Mp4Extractor + LibVLC Fallback", "Flash MP4-based container."),
        ContainerFormatSpec("3GP", listOf("3gp", "3gpp"), MimeTypes.VIDEO_H263, SupportStatus.NATIVE_SUPPORTED, "Media3 Mp4Extractor + LibVLC Fallback", "Mobile 3GPP container."),
        ContainerFormatSpec("3G2", listOf("3g2", "3gp2"), MimeTypes.VIDEO_MP4, SupportStatus.NATIVE_SUPPORTED, "Media3 Mp4Extractor + LibVLC Fallback", "3GPP2 container."),
        ContainerFormatSpec("TS", listOf("ts"), MimeTypes.VIDEO_MP2T, SupportStatus.NATIVE_SUPPORTED, "Media3 TsExtractor + LibVLC Fallback", "Broadcast MPEG-TS (multi-PMT)."),
        ContainerFormatSpec("MTS", listOf("mts"), MimeTypes.VIDEO_MP2T, SupportStatus.NATIVE_SUPPORTED, "Media3 TsExtractor + LibVLC Fallback", "AVCHD camcorder transport stream."),
        ContainerFormatSpec("M2TS", listOf("m2ts"), MimeTypes.VIDEO_MP2T, SupportStatus.NATIVE_SUPPORTED, "Media3 TsExtractor + LibVLC Fallback", "Blu-ray transport stream."),
        ContainerFormatSpec("MPEG", listOf("mpeg", "mpg"), MimeTypes.VIDEO_PS, SupportStatus.NATIVE_SUPPORTED, "Media3 PsExtractor + LibVLC Fallback", "MPEG-1/2 program stream via HW or LibVLC FFmpeg."),
        ContainerFormatSpec("MPE / MPV", listOf("mpe", "mpv"), MimeTypes.VIDEO_PS, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (MPEG-PS/ES)", "Pre-routed to LibVLC FFmpeg demuxer & MPEG-1/2 decoder."),
        ContainerFormatSpec("VOB", listOf("vob"), MimeTypes.VIDEO_PS, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (DVD VOB)", "Unencrypted DVD MPEG-2 video via LibVLC FFmpeg."),
        ContainerFormatSpec("MOD / TOD / VRO", listOf("mod", "tod", "vro"), MimeTypes.VIDEO_PS, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (MPEG-2)", "Camcorder/DVD MPEG-2 formats via LibVLC FFmpeg."),
        ContainerFormatSpec("OGV / OGG", listOf("ogv", "ogg", "ogm"), "video/ogg", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (Ogg/Theora)", "Theora/VP8/Dirac video via LibVLC."),
        ContainerFormatSpec("WMV", listOf("wmv"), "video/x-ms-wmv", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (ASF/WMV)", "Real WMV1/WMV2/WMV3/VC-1 decoding via bundled FFmpeg."),
        ContainerFormatSpec("ASF", listOf("asf"), "video/x-ms-asf", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (ASF)", "Microsoft ASF container via bundled FFmpeg."),
        ContainerFormatSpec("RM / RMVB", listOf("rm", "rmvb"), "application/vnd.rn-realmedia", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (RealMedia)", "RealVideo RV10-RV40 decoding via bundled FFmpeg."),
        ContainerFormatSpec("MXF", listOf("mxf"), "application/mxf", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (MXF)", "Broadcast MXF demuxing via bundled FFmpeg."),
        ContainerFormatSpec("DVR-MS / WTV", listOf("dvr-ms", "wtv"), "video/x-ms-wtv", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (DVR-MS/WTV)", "Windows TV recorded formats via bundled FFmpeg."),
        ContainerFormatSpec("NSV", listOf("nsv"), "video/x-nsv", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (NSV)", "Nullsoft Streaming Video via LibVLC FFmpeg when supported by build."),
        ContainerFormatSpec("Y4M", listOf("y4m"), "video/x-yuv4mpeg", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (YUV4MPEG2)", "Raw YUV4MPEG2 via bundled FFmpeg."),
        ContainerFormatSpec("NUT", listOf("nut"), "video/x-nut", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (NUT)", "Open NUT container via bundled FFmpeg."),
        ContainerFormatSpec("IVF", listOf("ivf"), "video/x-ivf", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (IVF)", "VP8/VP9/AV1 elementary IVF via bundled FFmpeg/dav1d."),
        ContainerFormatSpec("AMV", listOf("amv"), "video/x-amv", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (AMV)", "Action Media Video via bundled FFmpeg."),
        ContainerFormatSpec("R3D", listOf("r3d"), "video/x-red-r3d", SupportStatus.UNSUPPORTED, "None", "Proprietary RED RAW cinema format requires RED SDK."),
        ContainerFormatSpec("GXF", listOf("gxf"), "application/gxf", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (GXF)", "Broadcast GXF via bundled FFmpeg."),
        ContainerFormatSpec("PVA", listOf("pva"), "video/x-pva", SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg (PVA)", "DVB PVA transport format via bundled FFmpeg.")
    )

    val AUDIO_CONTAINERS: List<ContainerFormatSpec> = listOf(
        ContainerFormatSpec("MP3", listOf("mp3"), MimeTypes.AUDIO_MPEG, SupportStatus.NATIVE_SUPPORTED, "Mp3Extractor", "Full CBR/VBR seeking enabled."),
        ContainerFormatSpec("M4A / AAC", listOf("m4a", "m4b", "aac", "adts"), MimeTypes.AUDIO_AAC, SupportStatus.NATIVE_SUPPORTED, "Mp4Extractor / AdtsExtractor", "AAC-LC, HE-AAC v1/v2, ALAC (in M4A if supported)."),
        ContainerFormatSpec("FLAC", listOf("flac"), MimeTypes.AUDIO_FLAC, SupportStatus.NATIVE_SUPPORTED, "FlacExtractor", "Lossless FLAC supported natively on Android 12+ and MediaCodec."),
        ContainerFormatSpec("WAV / PCM", listOf("wav", "wave", "pcm"), MimeTypes.AUDIO_WAV, SupportStatus.NATIVE_SUPPORTED, "WavExtractor", "Uncompressed PCM (8/16/24/32-bit float) and mu-law/a-law."),
        ContainerFormatSpec("OGG / Opus", listOf("ogg", "oga", "opus"), MimeTypes.AUDIO_OGG, SupportStatus.NATIVE_SUPPORTED, "OggExtractor", "Vorbis & Opus native extraction."),
        ContainerFormatSpec("AC3 / E-AC3", listOf("ac3", "ec3", "eac3"), MimeTypes.AUDIO_AC3, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Ac3Extractor / Ac4Extractor", "Extracted natively; decoding requires device Dolby decoder or external FFmpeg."),
        ContainerFormatSpec("AMR", listOf("amr", "awb"), MimeTypes.AUDIO_AMR, SupportStatus.NATIVE_SUPPORTED, "AmrExtractor", "AMR-NB and AMR-WB supported with CBR seeking."),
        ContainerFormatSpec("WMA", listOf("wma"), "audio/x-ms-wma", SupportStatus.REQUIRES_EXTERNAL_FFMPEG, "None in Apache Media3", "Windows Media Audio requires ASF demuxer + WMA decoder."),
        ContainerFormatSpec("AIFF", listOf("aiff", "aif", "aifc"), "audio/aiff", SupportStatus.REQUIRES_EXTERNAL_FFMPEG, "None in Apache Media3", "Apple AIFF container is not extracted by stock Media3 WavExtractor."),
        ContainerFormatSpec("APE", listOf("ape"), "audio/x-ape", SupportStatus.REQUIRES_EXTERNAL_FFMPEG, "None in Apache Media3", "Monkey's Audio requires external FFmpeg decoder."),
        ContainerFormatSpec("Musepack / TTA / WavPack", listOf("mpc", "tta", "wv"), "audio/x-wavpack", SupportStatus.REQUIRES_EXTERNAL_FFMPEG, "None in Apache Media3", "Audiophile niche formats require external FFmpeg build."),
        ContainerFormatSpec("MIDI", listOf("mid", "midi", "smf"), "audio/midi", SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Platform MediaPlayer only", "Not extracted by core Media3 without media3-exoplayer-midi.")
    )

    val VIDEO_CODECS: List<CodecFormatSpec> = listOf(
        CodecFormatSpec("H.264 / AVC", listOf(MimeTypes.VIDEO_H264), true, SupportStatus.HARDWARE_PREFERRED, "Media3 HW + c2.android.avc + LibVLC FFmpeg (incl. 10-bit Hi10P)."),
        CodecFormatSpec("H.265 / HEVC", listOf(MimeTypes.VIDEO_H265), true, SupportStatus.HARDWARE_PREFERRED, "Media3 HW + LibVLC FFmpeg (8/10/12-bit)."),
        CodecFormatSpec("H.266 / VVC", listOf("video/vvc"), true, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Device MediaCodec VVC when present; otherwise LibVLC build-dependent."),
        CodecFormatSpec("AV1", listOf(MimeTypes.VIDEO_AV1), true, SupportStatus.SOFTWARE_FALLBACK, "HW on newer SoCs + c2.android.av1 + LibVLC dav1d software decoder."),
        CodecFormatSpec("VP8", listOf(MimeTypes.VIDEO_VP8), true, SupportStatus.HARDWARE_PREFERRED, "HW + SW + LibVLC libvpx/FFmpeg."),
        CodecFormatSpec("VP9", listOf(MimeTypes.VIDEO_VP9), true, SupportStatus.HARDWARE_PREFERRED, "HW + SW + LibVLC libvpx/FFmpeg (incl. 10-bit Profile 2)."),
        CodecFormatSpec("MPEG-1 Video", listOf("video/mpeg1"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Decoded via LibVLC bundled FFmpeg/libmpeg2."),
        CodecFormatSpec("MPEG-2 Video", listOf(MimeTypes.VIDEO_MPEG2), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "HW when available, otherwise LibVLC FFmpeg/libmpeg2."),
        CodecFormatSpec("MPEG-4 Part 2", listOf(MimeTypes.VIDEO_MP4V), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "SW MediaCodec or LibVLC FFmpeg."),
        CodecFormatSpec("DivX / Xvid", listOf("video/divx", "video/x-divx", "video/xvid", MimeTypes.VIDEO_MP4V), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Full DivX/Xvid (incl. GMC/Qpel) via LibVLC FFmpeg."),
        CodecFormatSpec("MJPEG", listOf(MimeTypes.VIDEO_MJPEG, "video/mjpeg"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Decoded via MediaCodec or LibVLC FFmpeg."),
        CodecFormatSpec("JPEG 2000", listOf("video/jp2", "video/mj2"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "LibVLC FFmpeg decoder (build-dependent)."),
        CodecFormatSpec("Theora", listOf("video/theora", "video/x-theora"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Decoded via LibVLC Theora/FFmpeg."),
        CodecFormatSpec("VC-1 / WMV1/2/3", listOf(MimeTypes.VIDEO_VC1, "video/wvc1", "video/x-ms-wmv"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Decoded via LibVLC bundled FFmpeg."),
        CodecFormatSpec("RealVideo", listOf("video/x-pn-realvideo", "video/rv40"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Decoded via LibVLC bundled FFmpeg."),
        CodecFormatSpec("ProRes", listOf("video/prores", "video/x-prores"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Apple ProRes via LibVLC FFmpeg software decoder."),
        CodecFormatSpec("DNxHD / DNxHR", listOf("video/dnxhd", "video/dnxhr"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "Broadcast DNxHD/DNxHR via LibVLC FFmpeg."),
        CodecFormatSpec("CineForm", listOf("video/cineform"), true, SupportStatus.LIBVLC_FFMPEG_SUPPORTED, "CineForm via LibVLC FFmpeg (build-dependent)."),
        CodecFormatSpec("FFV1 / HuffYUV / Lagarith / HAP", listOf("video/ffv1", "video/huffyuv", "video/lagarith", "video/hap"), true, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "FFV1/HuffYUV/Lagarith handled by LibVLC FFmpeg where compiled; HAP depends on GPU/FFmpeg build.")
    )

    val AUDIO_CODECS: List<CodecFormatSpec> = listOf(
        CodecFormatSpec("MP3", listOf(MimeTypes.AUDIO_MPEG), false, SupportStatus.HARDWARE_PREFERRED, "Universal Android support."),
        CodecFormatSpec("AAC / HE-AAC", listOf(MimeTypes.AUDIO_AAC), false, SupportStatus.HARDWARE_PREFERRED, "Universal Android support (LC, HE-AAC v1/v2, xHE-AAC on Android 9+)."),
        CodecFormatSpec("FLAC", listOf(MimeTypes.AUDIO_FLAC), false, SupportStatus.SOFTWARE_FALLBACK, "Native Android software decoder on API 24+."),
        CodecFormatSpec("ALAC", listOf(MimeTypes.AUDIO_ALAC), false, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Supported on devices exposing c2.android.alac/OEM ALAC decoder."),
        CodecFormatSpec("WAV / PCM", listOf(MimeTypes.AUDIO_RAW, MimeTypes.AUDIO_WAV, MimeTypes.AUDIO_MLAW, MimeTypes.AUDIO_ALAW), false, SupportStatus.NATIVE_SUPPORTED, "Handled directly by Media3 AudioTrack PCM pipeline."),
        CodecFormatSpec("Vorbis", listOf(MimeTypes.AUDIO_VORBIS), false, SupportStatus.SOFTWARE_FALLBACK, "Universal Android software decoder."),
        CodecFormatSpec("Opus", listOf(MimeTypes.AUDIO_OPUS), false, SupportStatus.SOFTWARE_FALLBACK, "Universal Android software decoder."),
        CodecFormatSpec("AMR-NB / AMR-WB", listOf(MimeTypes.AUDIO_AMR_NB, MimeTypes.AUDIO_AMR_WB), false, SupportStatus.SOFTWARE_FALLBACK, "Universal Android software decoder."),
        CodecFormatSpec("AC3 (Dolby Digital)", listOf(MimeTypes.AUDIO_AC3), false, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Supported on licensed Dolby devices or external FFmpeg."),
        CodecFormatSpec("E-AC3 (Dolby Digital Plus)", listOf(MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC), false, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Supported on licensed Dolby devices or external FFmpeg."),
        CodecFormatSpec("Dolby TrueHD", listOf(MimeTypes.AUDIO_TRUEHD), false, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Requires HDMI passthrough/licensed decoder or external FFmpeg."),
        CodecFormatSpec("DTS / DTS-HD / DTS:X", listOf(MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS, MimeTypes.AUDIO_DTS_X), false, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "M2TS HDMV flag enabled; decoding requires licensed device codec or external FFmpeg."),
        CodecFormatSpec("WMA", listOf("audio/x-ms-wma"), false, SupportStatus.REQUIRES_EXTERNAL_FFMPEG, "Requires external FFmpeg build."),
        CodecFormatSpec("AIFF / APE / Musepack / TTA / WavPack", listOf("audio/aiff", "audio/x-ape", "audio/x-musepack", "audio/x-tta", "audio/x-wavpack"), false, SupportStatus.REQUIRES_EXTERNAL_FFMPEG, "Requires external FFmpeg build."),
        CodecFormatSpec("MIDI", listOf("audio/midi", "audio/x-midi"), false, SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Not decoded by core ExoPlayer MediaCodec pipeline.")
    )

    val HDR_FORMATS: List<HdrFormatSpec> = listOf(
        HdrFormatSpec("SDR (BT.709 / BT.601, 8-bit)", SupportStatus.NATIVE_SUPPORTED, "Standard dynamic range preserved without false HDR labeling."),
        HdrFormatSpec("HDR10 (BT.2020, ST2084 PQ, 10-bit)", SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Requires 10-bit HEVC/AV1/VP9 MediaCodec and HDR display."),
        HdrFormatSpec("HDR10+ (Dynamic Metadata)", SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Played as HDR10 base layer on non-HDR10+ displays; native on supported OEM hardware."),
        HdrFormatSpec("HLG (Hybrid Log-Gamma, BT.2020)", SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Requires HLG-capable decoder and display."),
        HdrFormatSpec("Dolby Vision", SupportStatus.DEVICE_OR_LICENSE_DEPENDENT, "Only on devices shipping licensed Dolby Vision MediaCodec; no software emulation.")
    )

    fun extractExtension(nameOrUri: String): String {
        val cleaned = nameOrUri.substringBefore('?').substringBefore('#')
        val lastSegment = cleaned.substringAfterLast('/')
        return if (lastSegment.contains('.')) {
            lastSegment.substringAfterLast('.').lowercase(Locale.US)
        } else {
            ""
        }
    }

    /**
     * Picks the best source carrying the real file extension (preferring displayName or path
     * over title, since MediaStore TITLE often strips file extensions!).
     */
    fun resolveFileNameHint(
        displayName: String = "",
        path: String = "",
        title: String = "",
        uri: String = ""
    ): String {
        val candidates = listOf(displayName, path, title, uri)
        return candidates.firstOrNull { extractExtension(it).isNotBlank() }
            ?: candidates.firstOrNull { it.isNotBlank() }
            ?: ""
    }

    /**
     * Returns true when a video container should bypass stock Media3 extractors and start
     * directly on the bundled LibVLC FFmpeg engine for instant playback without error flashes.
     */
    fun shouldPreRouteToLibVlc(fileNameOrUri: String): Boolean {
        val ext = extractExtension(fileNameOrUri)
        return ext in LIBVLC_PRE_ROUTE_EXTENSIONS
    }

    fun findContainerByExtension(ext: String): ContainerFormatSpec? {
        val normalized = ext.lowercase(Locale.US).removePrefix(".")
        if (normalized.isBlank()) return null
        return VIDEO_CONTAINERS.firstOrNull { normalized in it.extensions }
            ?: AUDIO_CONTAINERS.firstOrNull { normalized in it.extensions }
    }

    fun findVideoCodecByMime(mime: String?): CodecFormatSpec? {
        if (mime.isNullOrBlank()) return null
        val lower = mime.lowercase(Locale.US)
        return VIDEO_CODECS.firstOrNull { spec -> spec.mimeTypes.any { it.equals(lower, ignoreCase = true) } }
    }

    fun findAudioCodecByMime(mime: String?): CodecFormatSpec? {
        if (mime.isNullOrBlank()) return null
        val lower = mime.lowercase(Locale.US)
        return AUDIO_CODECS.firstOrNull { spec -> spec.mimeTypes.any { it.equals(lower, ignoreCase = true) } }
    }

    fun humanReadableCodecName(mimeType: String?): String {
        if (mimeType.isNullOrBlank()) return "Unknown"
        return when (val lower = mimeType.lowercase(Locale.US)) {
            MimeTypes.VIDEO_H264 -> "H.264 (AVC)"
            MimeTypes.VIDEO_H265 -> "H.265 (HEVC)"
            MimeTypes.VIDEO_AV1 -> "AV1"
            MimeTypes.VIDEO_VP9 -> "VP9"
            MimeTypes.VIDEO_VP8 -> "VP8"
            MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
            MimeTypes.VIDEO_MP4V -> "MPEG-4 Part 2"
            MimeTypes.VIDEO_H263 -> "H.263"
            MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
            MimeTypes.VIDEO_VC1, "video/wvc1" -> "VC-1"
            MimeTypes.VIDEO_MJPEG, "video/mjpeg" -> "MJPEG"
            "video/vvc" -> "H.266 (VVC)"
            "video/theora", "video/x-theora" -> "Theora"
            "video/x-ms-wmv" -> "WMV"
            "video/prores", "video/x-prores" -> "ProRes"
            MimeTypes.AUDIO_AAC -> "AAC"
            MimeTypes.AUDIO_MPEG -> "MP3"
            MimeTypes.AUDIO_MPEG_L2 -> "MP2"
            MimeTypes.AUDIO_FLAC -> "FLAC"
            MimeTypes.AUDIO_ALAC -> "ALAC"
            MimeTypes.AUDIO_VORBIS -> "Vorbis"
            MimeTypes.AUDIO_OPUS -> "Opus"
            MimeTypes.AUDIO_AC3 -> "AC3 (Dolby Digital)"
            MimeTypes.AUDIO_E_AC3 -> "E-AC3 (Dolby Digital Plus)"
            MimeTypes.AUDIO_E_AC3_JOC -> "E-AC3 JOC (Dolby Atmos)"
            MimeTypes.AUDIO_AC4 -> "AC-4"
            MimeTypes.AUDIO_TRUEHD -> "Dolby TrueHD"
            MimeTypes.AUDIO_DTS -> "DTS"
            MimeTypes.AUDIO_DTS_HD -> "DTS-HD"
            MimeTypes.AUDIO_DTS_X -> "DTS:X"
            MimeTypes.AUDIO_RAW, MimeTypes.AUDIO_WAV -> "PCM / WAV"
            MimeTypes.AUDIO_AMR_NB -> "AMR-NB"
            MimeTypes.AUDIO_AMR_WB -> "AMR-WB"
            MimeTypes.AUDIO_MLAW -> "PCM mu-law"
            MimeTypes.AUDIO_ALAW -> "PCM A-law"
            "audio/x-ms-wma" -> "WMA"
            "audio/x-ape" -> "APE"
            else -> lower.substringAfter('/').uppercase(Locale.US)
        }
    }

    /**
     * Returns an explicit MIME hint ONLY for formats where Media3 benefits from disambiguation
     * (never guesses a fake MIME type like MP4 for MKV/WMV!).
     */
    fun safeContainerMimeHint(nameOrUri: String): String? {
        val ext = extractExtension(nameOrUri)
        return when (ext) {
            "mp4", "m4v", "mov" -> MimeTypes.VIDEO_MP4
            "mkv" -> MimeTypes.VIDEO_MATROSKA
            "webm" -> MimeTypes.VIDEO_WEBM
            "avi" -> MimeTypes.VIDEO_AVI
            "flv" -> MimeTypes.VIDEO_FLV
            "ts", "mts", "m2ts" -> MimeTypes.VIDEO_MP2T
            "mp3" -> MimeTypes.AUDIO_MPEG
            "flac" -> MimeTypes.AUDIO_FLAC
            "wav" -> MimeTypes.AUDIO_WAV
            "ogg", "oga", "opus" -> MimeTypes.AUDIO_OGG
            "ac3" -> MimeTypes.AUDIO_AC3
            "ec3", "eac3" -> MimeTypes.AUDIO_E_AC3
            else -> null
        }
    }
}
