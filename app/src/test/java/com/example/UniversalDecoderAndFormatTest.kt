package com.example

import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.example.playback.DecoderFallbackAction
import com.example.playback.DecoderFallbackController
import com.example.playback.DecoderPlaybackMode
import com.example.playback.FailureCategory
import com.example.playback.MediaCodecCapabilityInspector
import com.example.playback.MediaFormatCatalog
import com.example.playback.MixVideoPlayerEngine
import com.example.playback.SupportStatus
import com.example.playback.VideoEngineBackend
import com.example.playback.VideoEngineCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UniversalDecoderAndFormatTest {

    @Test
    fun catalog_containsAllRequestedVideoContainers() {
        val expectedExtensions = listOf(
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp", "3g2", "m4v",
            "mpeg", "mpg", "mpe", "mpv", "ts", "mts", "m2ts", "vob", "ogv", "ogg",
            "asf", "rm", "rmvb", "divx", "f4v", "mxf", "dvr-ms", "wtv", "nsv", "y4m",
            "nut", "ivf", "amv", "mod", "tod", "vro", "r3d", "gxf", "pva"
        )
        expectedExtensions.forEach { ext ->
            val spec = MediaFormatCatalog.findContainerByExtension(ext)
            assertNotNull("Expected container catalog entry for .$ext", spec)
        }
    }

    @Test
    fun catalog_honestlyClassifiesNativeVsLibVlcFfmpegFormats() {
        assertEquals(SupportStatus.NATIVE_SUPPORTED, MediaFormatCatalog.findContainerByExtension("mp4")?.extractorStatus)
        assertEquals(SupportStatus.NATIVE_SUPPORTED, MediaFormatCatalog.findContainerByExtension("mkv")?.extractorStatus)
        assertEquals(SupportStatus.NATIVE_SUPPORTED, MediaFormatCatalog.findContainerByExtension("avi")?.extractorStatus)
        assertEquals(SupportStatus.NATIVE_SUPPORTED, MediaFormatCatalog.findContainerByExtension("flv")?.extractorStatus)
        assertEquals(SupportStatus.NATIVE_SUPPORTED, MediaFormatCatalog.findContainerByExtension("ts")?.extractorStatus)
        assertEquals(SupportStatus.NATIVE_SUPPORTED, MediaFormatCatalog.findContainerByExtension("m2ts")?.extractorStatus)
        assertEquals(SupportStatus.LIBVLC_FFMPEG_SUPPORTED, MediaFormatCatalog.findContainerByExtension("wmv")?.extractorStatus)
        assertEquals(SupportStatus.LIBVLC_FFMPEG_SUPPORTED, MediaFormatCatalog.findContainerByExtension("rmvb")?.extractorStatus)
        assertEquals(SupportStatus.LIBVLC_FFMPEG_SUPPORTED, MediaFormatCatalog.findContainerByExtension("mxf")?.extractorStatus)
        assertEquals(SupportStatus.LIBVLC_FFMPEG_SUPPORTED, MediaFormatCatalog.findContainerByExtension("vob")?.extractorStatus)
        assertEquals(SupportStatus.UNSUPPORTED, MediaFormatCatalog.findContainerByExtension("r3d")?.extractorStatus)
    }

    @Test
    fun catalog_preRouteAndFileNameHintWorkWithMediaStoreTitles() {
        assertTrue(MediaFormatCatalog.shouldPreRouteToLibVlc("movie.wmv"))
        assertTrue(MediaFormatCatalog.shouldPreRouteToLibVlc("clip.RMVB"))
        assertTrue(MediaFormatCatalog.shouldPreRouteToLibVlc("dvd.vob"))
        assertFalse(MediaFormatCatalog.shouldPreRouteToLibVlc("clip.mp4"))
        assertFalse(MediaFormatCatalog.shouldPreRouteToLibVlc("clip.mkv"))

        val hint = MediaFormatCatalog.resolveFileNameHint(
            displayName = "sample_movie.rmvb",
            path = "",
            title = "sample_movie",
            uri = "content://media/external/video/media/99"
        )
        assertEquals("sample_movie.rmvb", hint)
        assertTrue(MediaFormatCatalog.shouldPreRouteToLibVlc(hint))
    }

    @Test
    fun engineCoordinator_transitionsMedia3ToLibVlcHwToSwFfmpegWithoutLoops() {
        val coordinator = VideoEngineCoordinator()
        assertEquals(VideoEngineBackend.MEDIA3_EXOPLAYER, coordinator.selectInitialBackend("sample.mkv"))

        val next1 = coordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.MEDIA3_EXOPLAYER)
        assertEquals(VideoEngineBackend.LIBVLC_HW, next1)

        val next2 = coordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.LIBVLC_HW)
        assertEquals(VideoEngineBackend.LIBVLC_SW_FFMPEG, next2)

        val next3 = coordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.LIBVLC_SW_FFMPEG)
        assertNull("Must stop after pure FFmpeg fails", next3)

        assertEquals(VideoEngineBackend.LIBVLC_HW, coordinator.selectInitialBackend("legacy.wmv"))
        val wmvFallback = coordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.LIBVLC_HW)
        assertEquals(VideoEngineBackend.LIBVLC_SW_FFMPEG, wmvFallback)
        assertNull(coordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.LIBVLC_SW_FFMPEG))
    }

    @Test
    fun findUnsupportedVideoMime_detectsSilentBlackScreenTracks() {
        val unsupportedVideoGroup = Tracks.Group(
            TrackGroup(Format.Builder().setSampleMimeType("video/x-ms-wmv").build()),
            false,
            intArrayOf(C.FORMAT_UNSUPPORTED_SUBTYPE),
            booleanArrayOf(false)
        )
        val supportedAudioGroup = Tracks.Group(
            TrackGroup(Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AAC).build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(true)
        )
        val tracks = Tracks(listOf(unsupportedVideoGroup, supportedAudioGroup))
        assertEquals("video/x-ms-wmv", MixVideoPlayerEngine.findUnsupportedVideoMime(tracks))

        val supportedVideoGroup = Tracks.Group(
            TrackGroup(Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(true)
        )
        val okTracks = Tracks(listOf(supportedVideoGroup, supportedAudioGroup))
        assertNull(MixVideoPlayerEngine.findUnsupportedVideoMime(okTracks))
    }

    @Test
    fun createMediaItem_doesNotForceMimeTypeForMagicByteSniffing() {
        val item = MixVideoPlayerEngine.createMediaItem("content://media/external/video/media/42", "misnamed.mkv")
        assertNull(item.localConfiguration?.mimeType)
    }

    @Test
    fun catalog_extractExtensionHandlesContentAndQueryUris() {
        assertEquals("mkv", MediaFormatCatalog.extractExtension("content://media/external/video/sample.MKV?foo=bar"))
        assertEquals("m2ts", MediaFormatCatalog.extractExtension("/storage/emulated/0/Movies/clip.m2ts#t=10"))
        assertEquals("", MediaFormatCatalog.extractExtension("content://media/external/video/media/42"))
    }

    @Test
    fun catalog_safeMimeHintNeverFakesUnrelatedContainer() {
        assertEquals(MimeTypes.VIDEO_MATROSKA, MediaFormatCatalog.safeContainerMimeHint("clip.mkv"))
        assertEquals(MimeTypes.VIDEO_AVI, MediaFormatCatalog.safeContainerMimeHint("clip.avi"))
        assertNull(MediaFormatCatalog.safeContainerMimeHint("clip.wmv"))
        assertNull(MediaFormatCatalog.safeContainerMimeHint("clip.rmvb"))
    }

    @Test
    fun hdrClassification_neverFalselyLabelsSdrAsHdr() {
        val sdrBt709 = MediaCodecCapabilityInspector.classifyDynamicRange(
            mimeType = MimeTypes.VIDEO_H264,
            colorTransfer = C.COLOR_TRANSFER_SDR,
            colorSpace = C.COLOR_SPACE_BT709,
            hasHdrStaticInfo = false
        )
        assertEquals("SDR", sdrBt709)

        val unknownSdr = MediaCodecCapabilityInspector.classifyDynamicRange(
            mimeType = MimeTypes.VIDEO_H264,
            colorTransfer = Format.NO_VALUE,
            colorSpace = Format.NO_VALUE,
            hasHdrStaticInfo = false
        )
        assertEquals("SDR", unknownSdr)
    }

    @Test
    fun hdrClassification_accuratelyDetectsHdr10HlgAndDolbyVision() {
        assertEquals(
            "HDR10",
            MediaCodecCapabilityInspector.classifyDynamicRange(
                mimeType = MimeTypes.VIDEO_H265,
                colorTransfer = C.COLOR_TRANSFER_ST2084,
                colorSpace = C.COLOR_SPACE_BT2020,
                hasHdrStaticInfo = true
            )
        )
        assertEquals(
            "HLG",
            MediaCodecCapabilityInspector.classifyDynamicRange(
                mimeType = MimeTypes.VIDEO_H265,
                colorTransfer = C.COLOR_TRANSFER_HLG,
                colorSpace = C.COLOR_SPACE_BT2020,
                hasHdrStaticInfo = false
            )
        )
        assertEquals(
            "Dolby Vision",
            MediaCodecCapabilityInspector.classifyDynamicRange(
                mimeType = MimeTypes.VIDEO_DOLBY_VISION,
                colorTransfer = C.COLOR_TRANSFER_ST2084,
                colorSpace = C.COLOR_SPACE_BT2020,
                hasHdrStaticInfo = true,
                codecsString = "dvhe.08.06"
            )
        )
    }

    @Test
    fun hdrClassification_fromColorInfoReadsRealBitDepth() {
        val hdr10Format = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_H265)
            .setColorInfo(
                ColorInfo.Builder()
                    .setColorSpace(C.COLOR_SPACE_BT2020)
                    .setColorTransfer(C.COLOR_TRANSFER_ST2084)
                    .setLumaBitdepth(10)
                    .setHdrStaticInfo(ByteArray(25) { 1 })
                    .build()
            )
            .build()

        assertEquals("HDR10", MediaCodecCapabilityInspector.classifyDynamicRangeFromColorInfo(hdr10Format))
        assertEquals("10-bit", MediaCodecCapabilityInspector.formatBitDepth(hdr10Format.sampleMimeType, null, hdr10Format.colorInfo, hdr10Format.codecs))
        assertEquals("BT.2020 (WCG)", MediaCodecCapabilityInspector.classifyColorSpace(C.COLOR_SPACE_BT2020))
    }

    @Test
    fun softwareCodecDetection_distinguishesHwAndSwNames() {
        assertTrue(MediaCodecCapabilityInspector.isSoftwareCodecName("c2.android.hevc.decoder"))
        assertTrue(MediaCodecCapabilityInspector.isSoftwareCodecName("OMX.google.h264.decoder"))
        assertTrue(MediaCodecCapabilityInspector.isSoftwareCodecName("c2.ffmpeg.ac3.decoder"))
        assertFalse(MediaCodecCapabilityInspector.isSoftwareCodecName("c2.qti.hevc.decoder"))
        assertFalse(MediaCodecCapabilityInspector.isSoftwareCodecName("OMX.Exynos.AVC.Decoder"))
    }

    @Test
    fun bufferConfig_scalesDownForLowRamDevices() {
        val normalVideo = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = false, audioOnly = false)
        val lowRamVideo = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = true, audioOnly = false)
        assertTrue(lowRamVideo.maxBufferMs < normalVideo.maxBufferMs)
        assertTrue(lowRamVideo.backBufferMs < normalVideo.backBufferMs)

        val normalAudio = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = false, audioOnly = true)
        assertTrue(normalAudio.maxBufferMs >= normalVideo.maxBufferMs)
    }

    @Test
    fun fallbackController_videoFailureTransitionsHwToAltToSwThenHonestFailure() {
        val controller = DecoderFallbackController()
        assertEquals(DecoderPlaybackMode.HARDWARE_PREFERRED, controller.currentMode)

        val step1 = controller.evaluateFailure(
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            errorCodeName = "ERROR_CODE_DECODER_INIT_FAILED",
            failingMime = MimeTypes.VIDEO_H265,
            isVideoTrack = true,
            isAudioTrack = false,
            failedDecoderName = "c2.qti.hevc.decoder",
            fileNameOrUri = "movie.mkv",
            hasSoftwareDecoderForMime = true,
            hasAlternateDecoderForMime = true
        )
        assertTrue(step1 is DecoderFallbackAction.RetryWithMode)
        assertEquals(DecoderPlaybackMode.ALTERNATIVE_DECODER, (step1 as DecoderFallbackAction.RetryWithMode).nextMode)
        assertTrue("c2.qti.hevc.decoder" in controller.excludedDecoderNames)

        val step2 = controller.evaluateFailure(
            errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
            errorCodeName = "ERROR_CODE_DECODING_FAILED",
            failingMime = MimeTypes.VIDEO_H265,
            isVideoTrack = true,
            isAudioTrack = false,
            failedDecoderName = "c2.vendor.hevc.decoder",
            fileNameOrUri = "movie.mkv",
            hasSoftwareDecoderForMime = true,
            hasAlternateDecoderForMime = true
        )
        assertTrue(step2 is DecoderFallbackAction.RetryWithMode)
        assertEquals(DecoderPlaybackMode.SOFTWARE_DECODER_PREFERRED, (step2 as DecoderFallbackAction.RetryWithMode).nextMode)

        val step3 = controller.evaluateFailure(
            errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
            errorCodeName = "ERROR_CODE_DECODING_FAILED",
            failingMime = MimeTypes.VIDEO_H265,
            isVideoTrack = true,
            isAudioTrack = false,
            failedDecoderName = "c2.android.hevc.decoder",
            fileNameOrUri = "movie.mkv",
            hasSoftwareDecoderForMime = true,
            hasAlternateDecoderForMime = true
        )
        assertTrue("Must stop retrying and report honest error instead of looping", step3 is DecoderFallbackAction.ShowFailure)
        val diag = (step3 as DecoderFallbackAction.ShowFailure).diagnosis
        assertEquals(FailureCategory.VIDEO_DECODER_UNSUPPORTED, diag.category)
        assertTrue(diag.title.contains("HEVC"))
        assertEquals("MKV", diag.containerLabel)
    }

    @Test
    fun fallbackController_audioFailureCanRecoverToVideoOnly() {
        val controller = DecoderFallbackController()
        val step = controller.evaluateFailure(
            errorCode = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            errorCodeName = "ERROR_CODE_DECODING_FORMAT_UNSUPPORTED",
            failingMime = MimeTypes.AUDIO_DTS,
            isVideoTrack = false,
            isAudioTrack = true,
            failedDecoderName = null,
            fileNameOrUri = "bluray.m2ts",
            hasSoftwareDecoderForMime = false,
            hasAlternateDecoderForMime = false,
            isVideoOnlyAllowed = true
        )
        assertTrue(step is DecoderFallbackAction.RetryWithMode)
        assertEquals(DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED, (step as DecoderFallbackAction.RetryWithMode).nextMode)

        val stepAfterMute = controller.evaluateFailure(
            errorCode = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            errorCodeName = "ERROR_CODE_DECODING_FORMAT_UNSUPPORTED",
            failingMime = MimeTypes.AUDIO_DTS,
            isVideoTrack = false,
            isAudioTrack = true,
            failedDecoderName = null,
            fileNameOrUri = "bluray.m2ts",
            hasSoftwareDecoderForMime = false,
            hasAlternateDecoderForMime = false,
            isVideoOnlyAllowed = true
        )
        assertTrue(stepAfterMute is DecoderFallbackAction.ShowFailure)
    }

    @Test
    fun fallbackController_unsupportedContainerReportsImmediateDiagnosisWithoutLoop() {
        val controller = DecoderFallbackController()
        val action = controller.evaluateFailure(
            errorCode = PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            errorCodeName = "ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED",
            failingMime = null,
            isVideoTrack = false,
            isAudioTrack = false,
            failedDecoderName = null,
            fileNameOrUri = "clip.rmvb",
            hasSoftwareDecoderForMime = false,
            hasAlternateDecoderForMime = false
        )
        assertTrue(action is DecoderFallbackAction.ShowFailure)
        val diag = (action as DecoderFallbackAction.ShowFailure).diagnosis
        assertEquals(FailureCategory.CONTAINER_UNSUPPORTED, diag.category)
        assertTrue(diag.reason.contains("FFmpeg", ignoreCase = true))
    }

    @Test
    fun formattingHelpers_produceAccurateLabels() {
        assertEquals("2 ch (Stereo)", MediaCodecCapabilityInspector.formatChannels(2))
        assertEquals("6 ch (5.1)", MediaCodecCapabilityInspector.formatChannels(6))
        assertEquals("8 ch (7.1)", MediaCodecCapabilityInspector.formatChannels(8))
        assertEquals("23.98 fps", MediaCodecCapabilityInspector.formatFrameRate(23.976f))
        assertEquals("60 fps", MediaCodecCapabilityInspector.formatFrameRate(60.0f))
    }
}
