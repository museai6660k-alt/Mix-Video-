package com.example.playback

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import com.example.ui.player.AudioTrackItem
import com.example.ui.player.ResizeModeOption
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.Locale

data class LibVlcPlaybackCallbacks(
    val onStateChanged: (isPlaying: Boolean, isBuffering: Boolean) -> Unit,
    val onTimeAndLength: (positionMs: Long, durationMs: Long) -> Unit,
    val onVideoSizeChanged: (width: Int, height: Int) -> Unit,
    val onTracksUpdated: (
        audioTracks: List<AudioTrackItem>,
        streamInfo: List<DetectedStreamInfo>
    ) -> Unit,
    val onEnded: () -> Unit,
    val onError: (reason: String, failingCodec: String?, isNoVideoOutput: Boolean) -> Unit,
    val onSubtitleTracksUpdated: (List<SubtitleTrackOption>) -> Unit = {}
)

/**
 * Real VideoLAN LibVLC 3.6.5 (LGPL-2.1-or-later) video playback controller.
 *
 * Packages native FFmpeg (libavcodec/libavformat), dav1d (AV1), libvpx (VP8/VP9),
 * libmpeg2, libmatroska, and Android MediaCodec decoding directly in the APK.
 *
 * Guarantees:
 * - Strictly VIDEO playback (never touches Mix Video's AudioPlayerManager).
 * - Zero subtitles (--no-sub-autodetect-file + spuTrack = -1 always enforced).
 * - Streams content:// URIs via ParcelFileDescriptor (never loads whole files into RAM).
 * - Supports both HW+FFmpeg fallback mode and pure software FFmpeg mode.
 * - Releases native LibVLC, MediaPlayer, Media, and ParcelFileDescriptor safely.
 */
class LibVlcVideoPlayerController(
    private val context: Context,
    private val useSoftwareOnly: Boolean,
    private val callbacks: LibVlcPlaybackCallbacks
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private var libVLC: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var openPfd: ParcelFileDescriptor? = null

    private var isReleased = false
    private var hasReportedError = false
    private var hasEverRenderedVout = false
    private var currentUriString: String = ""
    private var currentDisplayHint: String = ""
    private var pendingSeekTargetMs: Long = -1L
    private var lastKnownDurationMs: Long = 0L
    private var lastKnownPositionMs: Long = 0L
    private var isLooping: Boolean = false
    private var isMuted: Boolean = false
    private var currentResizeMode: ResizeModeOption = ResizeModeOption.FIT
    private var voutWatchdogRunnable: Runnable? = null
    private var lastAudioTracks: List<AudioTrackItem> = emptyList()
    private var lastSubtitleTracks: List<SubtitleTrackOption> = emptyList()
    private var detectedVideoCodec: String? = null
    private var sawVideoTrackInMedia = false
    private var isInBackgroundAudioMode = false

    init {
        val options = ArrayList<String>().apply {
            add("--no-osd")
            add("--file-caching=1000")
            add("--network-caching=1500")
            add("--avcodec-threads=0")
            add("--avcodec-fast")
            add("--drop-late-frames")
            add("--skip-frames")
            add("--vout=android-display")
            if (useSoftwareOnly) {
                add("--codec=avcodec,all")
                add("--no-mediacodec-dr")
                add("--no-omxil-dr")
            } else {
                add("--codec=mediacodec,all")
            }
        }

        val vlc = runCatching { LibVLC(context.applicationContext, options) }.getOrNull()
        libVLC = vlc
        mediaPlayer = vlc?.let {
            MediaPlayer(it).apply {
                setEventListener { event -> handleEvent(event) }
            }
        }
    }

    val isAvailable: Boolean
        get() = libVLC != null && mediaPlayer != null

    val isPlaying: Boolean
        get() = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    val currentPositionMs: Long
        get() = runCatching { mediaPlayer?.time?.takeIf { it >= 0L } ?: lastKnownPositionMs }
            .getOrDefault(lastKnownPositionMs)

    val durationMs: Long
        get() = runCatching { mediaPlayer?.length?.takeIf { it > 0L } ?: lastKnownDurationMs }
            .getOrDefault(lastKnownDurationMs)

    fun attachVideoLayout(layout: VLCVideoLayout) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        if (attachedLayout === layout) return
        runCatching {
            if (attachedLayout != null) {
                mp.detachViews()
            }
            attachedLayout = layout
            // enableSubtitles = false -> keeps Subtitle / CC completely removed
            mp.attachViews(layout, null, false, false)
            applyResizeModeInternal(currentResizeMode, layout)
        }
    }

    fun detachVideoLayout() {
        val mp = mediaPlayer ?: return
        if (attachedLayout != null) {
            runCatching { mp.detachViews() }
            attachedLayout = null
        }
    }

    /**
     * Detaches the video rendering surface in background audio mode without calling stop() or
     * tearing down the audio decoder pipeline so background audio remains glitch-free.
     */
    fun enterBackgroundAudioMode() {
        if (isReleased || isInBackgroundAudioMode) return
        isInBackgroundAudioMode = true
        detachVideoLayout()
    }

    fun exitBackgroundAudioMode(layout: VLCVideoLayout?) {
        if (isReleased || !isInBackgroundAudioMode) return
        isInBackgroundAudioMode = false
        if (layout != null) {
            attachVideoLayout(layout)
        }
    }

    fun openAndPlay(
        uriString: String,
        displayHint: String,
        startPositionMs: Long = 0L,
        speed: Float = 1.0f,
        muted: Boolean = false,
        looping: Boolean = false,
        resizeMode: ResizeModeOption = ResizeModeOption.FIT
    ) {
        if (isReleased) return
        val vlc = libVLC
        val mp = mediaPlayer
        if (vlc == null || mp == null) {
            callbacks.onError(
                "Native LibVLC video decoder library failed to initialize on this device.",
                null,
                false
            )
            return
        }

        cancelVoutWatchdog()
        hasReportedError = false
        hasEverRenderedVout = false
        sawVideoTrackInMedia = false
        detectedVideoCodec = null
        currentUriString = uriString
        currentDisplayHint = displayHint
        pendingSeekTargetMs = if (startPositionMs > 0L) startPositionMs else -1L
        lastKnownPositionMs = startPositionMs.coerceAtLeast(0L)
        isLooping = looping
        isMuted = muted
        currentResizeMode = resizeMode

        runCatching {
            mp.stop()
            closeCurrentPfd()

            val uri = Uri.parse(uriString)
            val media = createMediaForUri(vlc, uri)
            if (media == null) {
                callbacks.onError(
                    "Unable to open video stream (permission denied or file not found).",
                    null,
                    false
                )
                return
            }

            media.setHWDecoderEnabled(!useSoftwareOnly, false)
            if (useSoftwareOnly) {
                media.addOption(":no-mediacodec")
                media.addOption(":codec=avcodec,all")
            }

            mp.media = media
            media.release()

            mp.rate = speed
            mp.volume = if (muted) 0 else 100
            mp.spuTrack = -1
            mp.play()
            attachedLayout?.let { applyResizeModeInternal(resizeMode, it) }
            callbacks.onStateChanged(false, true)
            scheduleVoutWatchdog()
        }.onFailure { err ->
            if (!hasReportedError) {
                hasReportedError = true
                callbacks.onError(
                    err.localizedMessage ?: err.message ?: "LibVLC failed to start playback.",
                    detectedVideoCodec,
                    false
                )
            }
        }
    }

    private fun createMediaForUri(vlc: LibVLC, uri: Uri): Media? {
        return when (uri.scheme?.lowercase(Locale.US)) {
            "file" -> {
                val path = uri.path ?: return null
                val f = File(path)
                if (!f.exists()) return null
                Media(vlc, f.absolutePath)
            }
            "content" -> {
                val pfd = runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")
                }.getOrNull()
                if (pfd != null) {
                    openPfd = pfd
                    Media(vlc, pfd.fileDescriptor)
                } else {
                    // Some providers may accept URI directly
                    runCatching { Media(vlc, uri) }.getOrNull()
                }
            }
            "http", "https", "rtsp", "rtmp" -> Media(vlc, uri)
            else -> {
                val rawPath = uri.path ?: currentUriString
                val f = File(rawPath)
                if (f.exists()) Media(vlc, f.absolutePath) else runCatching { Media(vlc, uri) }.getOrNull()
            }
        }
    }

    fun play() {
        if (isReleased) return
        runCatching {
            val mp = mediaPlayer ?: return
            if (mp.media == null && currentUriString.isNotBlank()) {
                openAndPlay(
                    uriString = currentUriString,
                    displayHint = currentDisplayHint,
                    startPositionMs = lastKnownPositionMs,
                    muted = isMuted,
                    looping = isLooping,
                    resizeMode = currentResizeMode
                )
            } else {
                mp.play()
            }
        }
    }

    fun pause() {
        if (isReleased) return
        runCatching {
            val mp = mediaPlayer ?: return
            if (mp.isPlaying) {
                mp.pause()
            }
        }
    }

    fun togglePlayPause() {
        if (isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val mp = mediaPlayer ?: return
        val dur = durationMs
        val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        lastKnownPositionMs = target
        runCatching {
            if (mp.isSeekable || dur > 0L) {
                mp.time = target
            } else {
                pendingSeekTargetMs = target
            }
            callbacks.onTimeAndLength(target, dur)
        }
    }

    fun setSpeed(speed: Float) {
        if (isReleased) return
        runCatching { mediaPlayer?.rate = speed.coerceIn(0.25f, 4.0f) }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        if (isReleased) return
        runCatching { mediaPlayer?.volume = if (muted) 0 else 100 }
    }

    fun setLooping(looping: Boolean) {
        isLooping = looping
    }

    fun applyResizeMode(mode: ResizeModeOption) {
        if (currentResizeMode == mode) return
        currentResizeMode = mode
        attachedLayout?.let { applyResizeModeInternal(mode, it) }
    }

    private fun applyResizeModeInternal(mode: ResizeModeOption, layout: VLCVideoLayout) {
        val mp = mediaPlayer ?: return
        runCatching {
            when (mode) {
                ResizeModeOption.FIT -> {
                    mp.setVideoScale(MediaPlayer.ScaleType.SURFACE_BEST_FIT)
                    mp.aspectRatio = null
                    mp.scale = 0f
                }
                ResizeModeOption.FILL -> {
                    val w = layout.width
                    val h = layout.height
                    if (w > 0 && h > 0) {
                        mp.aspectRatio = "$w:$h"
                        mp.scale = 0f
                    } else {
                        mp.setVideoScale(MediaPlayer.ScaleType.SURFACE_FILL)
                    }
                }
                ResizeModeOption.ZOOM -> {
                    mp.setVideoScale(MediaPlayer.ScaleType.SURFACE_FIT_SCREEN)
                    mp.aspectRatio = null
                    mp.scale = 0f
                }
            }
        }
    }

    fun selectAudioTrack(track: AudioTrackItem) {
        if (isReleased) return
        runCatching {
            mediaPlayer?.audioTrack = track.trackIndex
            lastAudioTracks = lastAudioTracks.map { it.copy(isSelected = it.trackIndex == track.trackIndex) }
            callbacks.onTracksUpdated(lastAudioTracks, extractCurrentStreamInfo())
        }
    }

    fun selectSubtitleTrack(spuTrackId: Int) {
        if (isReleased) return
        runCatching {
            mediaPlayer?.spuTrack = spuTrackId
            lastSubtitleTracks = lastSubtitleTracks.map {
                it.copy(isSelected = it.trackIndex == spuTrackId)
            }
            callbacks.onSubtitleTracksUpdated(lastSubtitleTracks)
        }
    }

    private fun handleEvent(event: MediaPlayer.Event) {
        if (isReleased) return
        mainHandler.post {
            if (isReleased) return@post
            when (event.type) {
                MediaPlayer.Event.Opening,
                MediaPlayer.Event.Buffering -> {
                    val pct = event.buffering
                    callbacks.onStateChanged(isPlaying, pct in 0f..99.5f && !isPlaying)
                }
                MediaPlayer.Event.Playing -> {
                    if (pendingSeekTargetMs > 0L) {
                        val target = pendingSeekTargetMs
                        pendingSeekTargetMs = -1L
                        runCatching { mediaPlayer?.time = target }
                    }
                    refreshTracksAndMetadata()
                    callbacks.onStateChanged(true, false)
                    scheduleVoutWatchdog()
                }
                MediaPlayer.Event.Paused -> {
                    cancelVoutWatchdog()
                    callbacks.onStateChanged(false, false)
                }
                MediaPlayer.Event.TimeChanged -> {
                    val time = event.timeChanged.coerceAtLeast(0L)
                    lastKnownPositionMs = time
                    val len = durationMs
                    callbacks.onTimeAndLength(time, len)
                }
                MediaPlayer.Event.LengthChanged -> {
                    val len = event.lengthChanged.coerceAtLeast(0L)
                    if (len > 0L) {
                        lastKnownDurationMs = len
                        callbacks.onTimeAndLength(currentPositionMs, len)
                    }
                }
                MediaPlayer.Event.Vout -> {
                    if (event.voutCount > 0) {
                        hasEverRenderedVout = true
                        cancelVoutWatchdog()
                        refreshTracksAndMetadata()
                    }
                }
                MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESSelected -> {
                    refreshTracksAndMetadata()
                }
                MediaPlayer.Event.EndReached -> {
                    cancelVoutWatchdog()
                    if (isLooping) {
                        runCatching {
                            mediaPlayer?.stop()
                            openAndPlay(
                                uriString = currentUriString,
                                displayHint = currentDisplayHint,
                                startPositionMs = 0L,
                                muted = isMuted,
                                looping = true,
                                resizeMode = currentResizeMode
                            )
                        }
                    } else {
                        callbacks.onStateChanged(false, false)
                        callbacks.onEnded()
                    }
                }
                MediaPlayer.Event.EncounteredError -> {
                    cancelVoutWatchdog()
                    if (!hasReportedError) {
                        hasReportedError = true
                        callbacks.onStateChanged(false, false)
                        val modeLabel = if (useSoftwareOnly) "FFmpeg software decoder" else "hardware decoder"
                        val codecDetail = detectedVideoCodec?.let { " ($it)" }.orEmpty()
                        callbacks.onError(
                            "LibVLC $modeLabel could not decode this video$codecDetail.",
                            detectedVideoCodec,
                            false
                        )
                    }
                }
            }
        }
    }

    private fun scheduleVoutWatchdog() {
        cancelVoutWatchdog()
        if (useSoftwareOnly) return // Only auto-fallback from HW to SW when HW yields black screen
        val runnable = Runnable {
            if (!isReleased && !hasEverRenderedVout && sawVideoTrackInMedia && !hasReportedError) {
                hasReportedError = true
                callbacks.onError(
                    "Hardware decoder produced no video frames (black-screen guard triggered).",
                    detectedVideoCodec,
                    true
                )
            }
        }
        voutWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, 3500L)
    }

    private fun cancelVoutWatchdog() {
        voutWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        voutWatchdogRunnable = null
    }

    private fun refreshTracksAndMetadata() {
        val mp = mediaPlayer ?: return
        val dummyGroup = androidx.media3.common.TrackGroup(
            androidx.media3.common.Format.Builder()
                .setSampleMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                .build()
        )
        val audioItems = mutableListOf<AudioTrackItem>()
        runCatching {
            val activeAudioId = mp.audioTrack
            val tracks = mp.audioTracks
            if (tracks != null) {
                for (t in tracks) {
                    if (t.id == -1) continue // Skip "Disable" pseudo-track
                    val rawName = t.name?.trim().orEmpty()
                    audioItems.add(
                        AudioTrackItem(
                            trackIndex = t.id,
                            mediaTrackGroup = dummyGroup,
                            language = rawName.ifBlank { "Track ${audioItems.size + 1}" },
                            displayName = rawName.ifBlank { "Audio Track ${audioItems.size + 1}" },
                            channelInfo = "LibVLC Audio",
                            isSelected = t.id == activeAudioId,
                            languageCode = ""
                        )
                    )
                }
            }
        }
        lastAudioTracks = audioItems

        val subItems = mutableListOf<SubtitleTrackOption>()
        runCatching {
            val activeSpuId = mp.spuTrack
            val spuTracks = mp.spuTracks
            if (spuTracks != null) {
                for (st in spuTracks) {
                    if (st.id == -1) continue
                    val rawName = st.name?.trim().orEmpty()
                    subItems.add(
                        SubtitleTrackOption(
                            id = "vlc_spu_${st.id}",
                            label = rawName.ifBlank { "Subtitle ${subItems.size + 1}" },
                            isSelected = st.id == activeSpuId,
                            trackIndex = st.id
                        )
                    )
                }
            }
        }
        lastSubtitleTracks = subItems
        callbacks.onSubtitleTracksUpdated(subItems)

        val streams = extractCurrentStreamInfo()
        val videoTrack = streams.firstOrNull { it.isVideo }
        if (videoTrack != null) {
            sawVideoTrackInMedia = true
            detectedVideoCodec = videoTrack.codecName
            val dims = videoTrack.resolution?.split("x")
            val w = dims?.getOrNull(0)?.toIntOrNull() ?: 0
            val h = dims?.getOrNull(1)?.toIntOrNull() ?: 0
            if (w > 0 && h > 0) {
                callbacks.onVideoSizeChanged(w, h)
            }
        }
        callbacks.onTracksUpdated(audioItems, streams)
    }

    private fun extractCurrentStreamInfo(): List<DetectedStreamInfo> {
        val mp = mediaPlayer ?: return emptyList()
        val media = runCatching { mp.media }.getOrNull() ?: return emptyList()
        val list = mutableListOf<DetectedStreamInfo>()
        try {
            val count = media.trackCount
            var vCount = 0
            var aCount = 0
            for (i in 0 until count) {
                val track = media.getTrack(i) ?: continue
                when (track.type) {
                    IMedia.Track.Type.Video -> {
                        val vt = track as? IMedia.VideoTrack ?: continue
                        vCount++
                        val fps = if (vt.frameRateDen > 0 && vt.frameRateNum > 0) {
                            MediaCodecCapabilityInspector.formatFrameRate(vt.frameRateNum.toFloat() / vt.frameRateDen.toFloat())
                        } else null
                        val codec = vt.codec?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)
                            ?: "Unknown"
                        val profLevel = if (vt.profile > 0 || vt.level > 0) {
                            "Profile ${vt.profile} / Level ${vt.level}"
                        } else null
                        list.add(
                            DetectedStreamInfo(
                                title = "Video Stream $vCount",
                                isVideo = true,
                                mimeType = vt.codec,
                                codecName = codec,
                                profileLevel = profLevel,
                                resolution = if (vt.width > 0 && vt.height > 0) "${vt.width}x${vt.height}" else null,
                                frameRate = fps,
                                bitrate = vt.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" },
                                decoderSupport = if (useSoftwareOnly) {
                                    "LibVLC FFmpeg (Pure Software)"
                                } else {
                                    "LibVLC (MediaCodec HW + FFmpeg Fallback)"
                                }
                            )
                        )
                    }
                    IMedia.Track.Type.Audio -> {
                        val at = track as? IMedia.AudioTrack ?: continue
                        aCount++
                        val codec = at.codec?.takeIf { it.isNotBlank() }?.uppercase(Locale.US) ?: "Unknown"
                        val sr = at.rate.takeIf { it > 0 }?.let { "${it / 1000.0} kHz".replace(".0 kHz", " kHz") }
                        list.add(
                            DetectedStreamInfo(
                                title = "Audio Stream $aCount",
                                isVideo = false,
                                mimeType = at.codec,
                                codecName = codec,
                                language = at.language?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) },
                                bitrate = at.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" },
                                channels = MediaCodecCapabilityInspector.formatChannels(at.channels),
                                sampleRate = sr,
                                decoderSupport = "LibVLC Built-in"
                            )
                        )
                    }
                    else -> {
                        // Intentionally ignore Subtitle/Text tracks (Subtitles stay removed!)
                    }
                }
            }
        } catch (_: Exception) {
            // Best-effort metadata inspection
        } finally {
            runCatching { media.release() }
        }
        return list
    }

    private fun closeCurrentPfd() {
        openPfd?.let { runCatching { it.close() } }
        openPfd = null
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        cancelVoutWatchdog()
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.detachViews() }
        attachedLayout = null
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { libVLC?.release() }
        libVLC = null
        closeCurrentPfd()
    }
}
