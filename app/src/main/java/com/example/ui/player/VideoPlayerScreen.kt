package com.example.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.MainActivity
import com.example.ui.components.VideoInformationDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.model.VideoItem
import com.example.data.model.formatDuration
import com.example.data.repository.MediaRepository
import com.example.playback.DecoderFallbackAction
import com.example.playback.DecoderFallbackController
import com.example.playback.DecoderPlaybackMode
import com.example.playback.DetectedStreamInfo
import com.example.playback.LibVlcPlaybackCallbacks
import com.example.playback.LibVlcVideoPlayerController
import com.example.playback.MediaCodecCapabilityInspector
import com.example.playback.MediaFormatCatalog
import com.example.playback.MixVideoPlayerEngine
import com.example.playback.PlaybackFailureDiagnosis
import com.example.playback.SleepTimerManager
import com.example.playback.SubtitleDocument
import com.example.playback.SubtitleParser
import com.example.playback.SubtitleStyleConfig
import com.example.playback.SubtitleTrackOption
import com.example.playback.AudioEqPreset
import com.example.playback.AudioEqualizerState
import com.example.playback.BackgroundVideoCallbacks
import com.example.playback.CustomEqualizerPresetStore
import com.example.playback.StereoBalanceAudioProcessor
import com.example.playback.VideoBackgroundPlaybackService
import com.example.playback.VideoEngineBackend
import com.example.playback.VideoEngineCoordinator
import com.example.playback.VideoEqPreset
import com.example.playback.VideoEqualizerState
import org.videolan.libvlc.util.VLCVideoLayout
import com.example.ui.components.VideoSleepTimerPanel
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.R
import android.Manifest
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates rapid, repeated, and scrub video seeks so targets never drift,
 * overshoot duration, or flicker back to stale ExoPlayer positions mid-seek.
 */
internal class SeekCoordinator {
    var pendingSeekTargetMs: Long? = null
        private set
    var pendingSeekIssuedAtMs: Long = 0L
        private set

    fun computeStepSeekTarget(
        playerCurrentPosMs: Long,
        durationMs: Long,
        fallbackDurationMs: Long,
        deltaMs: Long,
        nowMs: Long = android.os.SystemClock.uptimeMillis()
    ): Long {
        val effectiveDuration = when {
            durationMs > 0L && durationMs != C.TIME_UNSET -> durationMs
            fallbackDurationMs > 0L -> fallbackDurationMs
            else -> Long.MAX_VALUE
        }
        val activePending = pendingSeekTargetMs?.takeIf { (nowMs - pendingSeekIssuedAtMs) < SEEK_PENDING_WINDOW_MS }
        val basePos = (activePending ?: playerCurrentPosMs).coerceAtLeast(0L)
        val target = (basePos + deltaMs).coerceIn(0L, effectiveDuration)
        pendingSeekTargetMs = target
        pendingSeekIssuedAtMs = nowMs
        return target
    }

    fun markDirectSeek(
        targetMs: Long,
        durationMs: Long,
        fallbackDurationMs: Long,
        nowMs: Long = android.os.SystemClock.uptimeMillis()
    ): Long {
        val effectiveDuration = when {
            durationMs > 0L && durationMs != C.TIME_UNSET -> durationMs
            fallbackDurationMs > 0L -> fallbackDurationMs
            else -> Long.MAX_VALUE
        }
        val clamped = targetMs.coerceIn(0L, effectiveDuration)
        pendingSeekTargetMs = clamped
        pendingSeekIssuedAtMs = nowMs
        return clamped
    }

    fun resolveDisplayPosition(
        playerPosMs: Long,
        nowMs: Long = android.os.SystemClock.uptimeMillis()
    ): Long {
        val pending = pendingSeekTargetMs
        if (pending != null) {
            if (kotlin.math.abs(playerPosMs - pending) <= SEEK_CONVERGENCE_MS ||
                (nowMs - pendingSeekIssuedAtMs) >= SEEK_PENDING_WINDOW_MS
            ) {
                pendingSeekTargetMs = null
                return playerPosMs.coerceAtLeast(0L)
            }
            return pending
        }
        return playerPosMs.coerceAtLeast(0L)
    }

    fun onSeekDiscontinuity(actualPosMs: Long) {
        val pending = pendingSeekTargetMs ?: return
        if (kotlin.math.abs(actualPosMs - pending) <= SEEK_CONVERGENCE_MS) {
            pendingSeekTargetMs = null
        }
    }

    fun reset() {
        pendingSeekTargetMs = null
        pendingSeekIssuedAtMs = 0L
    }

    companion object {
        private const val SEEK_PENDING_WINDOW_MS = 650L
        private const val SEEK_CONVERGENCE_MS = 1600L
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    video: VideoItem,
    playlist: List<VideoItem>,
    initialPositionMs: Long = 0L,
    isInPipMode: Boolean = false,
    onVideoChange: (VideoItem) -> Unit,
    onBack: () -> Unit,
    onDeleteVideo: ((VideoItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val activity = context as? Activity
    val mainActivity = activity as? MainActivity
    DisposableEffect(activity) {
        val previousStream = activity?.volumeControlStream
        activity?.volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        onDispose {
            if (activity != null && previousStream != null) {
                activity.volumeControlStream = previousStream
            }
        }
    }
    val coroutineScope = rememberCoroutineScope()
    val repository = remember { MediaRepository(context) }

    var currentVideo by remember { mutableStateOf(video) }
    var isInitialVideoLoad by remember { mutableStateOf(true) }
    val seekCoordinator = remember { SeekCoordinator() }

    val effectivePipMode = isInPipMode ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true)
    var isEnteringPipTransition by remember { mutableStateOf(false) }
    val hideOverlaysForPip = effectivePipMode || isEnteringPipTransition
    var wasInPipSession by remember { mutableStateOf(false) }
    var decodedVideoWidth by remember(currentVideo.uri) { mutableIntStateOf(currentVideo.width) }
    var decodedVideoHeight by remember(currentVideo.uri) { mutableIntStateOf(currentVideo.height) }
    var videoSourceRectHint by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(isEnteringPipTransition, effectivePipMode) {
        if (isEnteringPipTransition && !effectivePipMode) {
            delay(1200L)
            if (!effectivePipMode) {
                isEnteringPipTransition = false
            }
        }
    }

    // Playlist indices
    val currentPlaylistIndex = remember(playlist, currentVideo.uri) {
        playlist.indexOfFirst { it.uri == currentVideo.uri }
    }
    val hasNext = currentPlaylistIndex >= 0 && currentPlaylistIndex < playlist.size - 1
    val hasPrevious = currentPlaylistIndex > 0
    val nextVideo = if (hasNext) playlist[currentPlaylistIndex + 1] else null

    // Player State
    var isPlaying by remember { mutableStateOf(true) }
    var isPlayRequested by remember { mutableStateOf(true) }
    var isPlayerForeground by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedPositionMs by remember { mutableLongStateOf(0L) }
    var isMuted by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isHoldSpeedActive by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLooping by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableStateOf(ResizeModeOption.FIT) }
    var isGestureActive by remember { mutableStateOf(false) }
    var wasPlayingBeforeScrub by remember { mutableStateOf(false) }
    var wasPlayingBeforeSwipe by remember { mutableStateOf(false) }
    var lastSwipePreviewSeekAtMs by remember { mutableLongStateOf(0L) }
    var lastSwipePreviewSeekPosMs by remember { mutableLongStateOf(-1L) }

    // Two-Finger Pinch Zoom and Pan State (read strictly in graphicsLayer / derivedStateOf)
    var videoScale by remember { mutableFloatStateOf(1.0f) }
    var videoPanX by remember { mutableFloatStateOf(0f) }
    var videoPanY by remember { mutableFloatStateOf(0f) }
    var playerViewportWidth by remember { mutableFloatStateOf(0f) }
    var playerViewportHeight by remember { mutableFloatStateOf(0f) }
    val zoomIndicatorController = rememberZoomIndicatorController()
    val zoomLabelTenths by remember {
        androidx.compose.runtime.derivedStateOf { kotlin.math.round(videoScale * 10f).toInt() }
    }

    remember(context) {
        com.example.data.preferences.AppPreferences.init(context)
        true
    }
    var controlsInteractionTick by remember { mutableIntStateOf(0) }
    val seekSeconds by com.example.data.preferences.AppPreferences.seekSeconds.collectAsState()
    val currentEqualizerPreset by com.example.data.preferences.AppPreferences.equalizerPreset.collectAsState()
    val backgroundAudioActive by com.example.data.preferences.AppPreferences.backgroundAudio.collectAsState()
    val subtitlesEnabled by com.example.data.preferences.AppPreferences.subtitlesEnabled.collectAsState()
    val subtitleFontSizeSp by com.example.data.preferences.AppPreferences.subtitleFontSizeSp.collectAsState()
    val subtitleColorHex by com.example.data.preferences.AppPreferences.subtitleColorHex.collectAsState()
    val subtitleBottomOffsetPct by com.example.data.preferences.AppPreferences.subtitleBottomOffsetPct.collectAsState()
    val sleepTimerState by SleepTimerManager.state.collectAsState()

    // Background audio & view surface state
    var isInBackgroundAudioMode by remember { mutableStateOf(false) }
    var activePlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var activeVlcLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }
    var isProgressScrubbing by remember { mutableStateOf(false) }
    var isCapturingScreenshot by remember { mutableStateOf(false) }

    // Video Ended & Auto Next State
    var isVideoEnded by remember { mutableStateOf(false) }
    var countdownSeconds by remember { mutableIntStateOf(5) }
    var isCountdownActive by remember { mutableStateOf(false) }

    // Subtitle State
    var subtitleTimingOffsetMs by remember(currentVideo.uri) { mutableLongStateOf(0L) }
    var abRepeatState by remember(currentVideo.uri) { mutableStateOf(ABRepeatState()) }
    val latestABRepeatState by rememberUpdatedState(abRepeatState)
    val lastAbLoopSeekAtMs = remember { longArrayOf(0L) }
    var externalSubtitleDoc by remember(currentVideo.uri) { mutableStateOf<SubtitleDocument?>(null) }
    var embeddedExoSubtitleTracks by remember(currentVideo.uri) { mutableStateOf<List<SubtitleTrackOption>>(emptyList()) }
    var embeddedVlcSubtitleTracks by remember(currentVideo.uri) { mutableStateOf<List<SubtitleTrackOption>>(emptyList()) }
    var activeExternalSubtitleSelected by remember(currentVideo.uri) { mutableStateOf(false) }
    var activeEmbeddedCueText by remember(currentVideo.uri) { mutableStateOf<String?>(null) }

    // Dialog sheets
    var showTrimmerDialog by remember { mutableStateOf(false) }
    var showSpeedSelector by remember { mutableStateOf(false) }
    var showMoreOptionsSheet by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showAudioTracksDialog by remember { mutableStateOf(false) }
    var showSubtitleSettingsPanel by remember { mutableStateOf(false) }
    var showSleepTimerPanel by remember { mutableStateOf(false) }
    var showVideoInfoDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var videoEqState by remember { mutableStateOf(VideoEqualizerState()) }
    var audioEqState by remember { mutableStateOf(AudioEqualizerState.forPreset(currentEqualizerPreset)) }
    var customVideoPresets by remember(context) {
        mutableStateOf<List<VideoEqPreset>>(emptyList())
    }
    var customAudioPresets by remember(context) {
        mutableStateOf<List<AudioEqPreset>>(emptyList())
    }
    LaunchedEffect(context) {
        val (videoPresets, audioPresets) = withContext(Dispatchers.IO) {
            CustomEqualizerPresetStore.loadVideoPresets(context) to
                CustomEqualizerPresetStore.loadAudioPresets(context)
        }
        customVideoPresets = videoPresets
        customAudioPresets = audioPresets
    }
    val stereoBalanceProcessor = remember { StereoBalanceAudioProcessor() }
    val isAnyPrimaryOverlayOpen = showSpeedSelector || showMoreOptionsSheet || showPlaylistSheet ||
        showTrimmerDialog || showVideoInfoDialog || showDeleteConfirmation ||
        showSubtitleSettingsPanel || showSleepTimerPanel || showEqualizerDialog

    // Resolve real filename hint carrying the true container extension (MediaStore TITLE strips extensions!)
    val currentFileNameHint = remember(currentVideo.uri, currentVideo.displayName, currentVideo.path, currentVideo.title) {
        MediaFormatCatalog.resolveFileNameHint(
            displayName = currentVideo.displayName,
            path = currentVideo.path,
            title = currentVideo.title,
            uri = currentVideo.uri
        )
    }

    // Real audio tracks & live codec metadata from active engine
    var availableAudioTracks by remember { mutableStateOf<List<AudioTrackItem>>(emptyList()) }
    var liveStreamInfo by remember(currentVideo.uri) { mutableStateOf<List<DetectedStreamInfo>>(emptyList()) }

    // Dual-Engine Video Coordinator: Media3 ExoPlayer -> LibVLC HW -> LibVLC Pure FFmpeg SW
    val engineCoordinator = remember(currentVideo.uri) { VideoEngineCoordinator() }
    var activeBackend by remember(currentVideo.uri) {
        mutableStateOf(engineCoordinator.selectInitialBackend(currentFileNameHint))
    }
    val isUsingLibVlc = activeBackend != VideoEngineBackend.MEDIA3_EXOPLAYER
    var vlcController by remember { mutableStateOf<LibVlcVideoPlayerController?>(null) }

    // Smart Decoder Fallback & Playback Error State (Media3)
    val fallbackController = remember { DecoderFallbackController() }
    var activeDecoderMode by remember { mutableStateOf(DecoderPlaybackMode.HARDWARE_PREFERRED) }
    var decoderRebuildKey by remember { mutableIntStateOf(0) }
    var pendingFallbackPositionMs by remember { mutableLongStateOf(-1L) }
    var isDecoderRebuilding by remember { mutableStateOf(false) }
    var playbackFailure by remember(currentVideo.uri) { mutableStateOf<PlaybackFailureDiagnosis?>(null) }

    val movieAudioAttributes = remember {
        androidx.media3.common.AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
    }

    // Create ExoPlayer with MixVideoPlayerEngine: HW-preferred MediaCodec, widest Media3 extractors,
    // adaptive streaming buffers, real-time stereo balance processor, and clean HW -> ALT -> SW -> LibVLC FFmpeg handoff.
    val exoPlayer = remember(context, decoderRebuildKey) {
        MixVideoPlayerEngine.buildVideoPlayer(
            context = context,
            mode = activeDecoderMode,
            excludedDecoderNames = fallbackController.excludedDecoderNames,
            audioAttributes = movieAudioAttributes,
            enableSubtitles = com.example.data.preferences.AppPreferences.subtitlesEnabled.value,
            stereoBalanceProcessor = stereoBalanceProcessor
        ).apply {
            setPlaybackSpeed(if (isHoldSpeedActive) 2.0f else playbackSpeed)
            repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (isMuted) 0f else 1f
        }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val doc = SubtitleParser.loadFromUri(context, uri)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (doc != null && doc.cues.isNotEmpty()) {
                        externalSubtitleDoc = doc
                        activeExternalSubtitleSelected = true
                        com.example.data.preferences.AppPreferences.setSubtitlesEnabled(context, true)
                        MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, false)
                        vlcController?.selectSubtitleTrack(-1)
                        activeEmbeddedCueText = null
                        android.widget.Toast.makeText(
                            context,
                            strings.subtitleLoadedFmt.format(doc.displayName),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            strings.subtitleLoadError,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    fun applyActivePlaybackSpeed(speed: Float) {
        exoPlayer.setPlaybackSpeed(speed)
        vlcController?.setSpeed(speed)
    }

    LaunchedEffect(isLocked, effectivePipMode, isVideoEnded) {
        if ((isLocked || effectivePipMode || isVideoEnded) && isHoldSpeedActive) {
            isHoldSpeedActive = false
            applyActivePlaybackSpeed(playbackSpeed)
        }
    }

    fun switchToLibVlcFallback(
        targetBackend: VideoEngineBackend,
        resumePosMs: Long,
        notice: String
    ) {
        runCatching {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        pendingFallbackPositionMs = resumePosMs.coerceAtLeast(0L)
        playbackFailure = null
        isBuffering = true
        engineCoordinator.forceBackend(targetBackend)
        activeBackend = targetBackend
        android.widget.Toast.makeText(context, notice, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun activeCurrentPositionMs(): Long {
        return if (isUsingLibVlc) {
            vlcController?.currentPositionMs ?: currentPositionMs
        } else {
            exoPlayer.currentPosition.coerceAtLeast(0L)
        }
    }

    fun activeDurationMs(): Long {
        return if (isUsingLibVlc) {
            val d = vlcController?.durationMs ?: 0L
            if (d > 0L) d else durationMs
        } else {
            val d = exoPlayer.duration
            if (d > 0L && d != C.TIME_UNSET) d else durationMs
        }
    }

    fun activeIsPlaying(): Boolean {
        return if (isUsingLibVlc) vlcController?.isPlaying == true else exoPlayer.isPlaying
    }

    fun activePlay() {
        if (isUsingLibVlc) {
            vlcController?.play()
        } else {
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        }
    }

    fun activePause() {
        if (isUsingLibVlc) {
            vlcController?.pause()
        } else {
            exoPlayer.pause()
        }
    }

    fun activeSeekTo(targetMs: Long) {
        if (isUsingLibVlc) {
            vlcController?.seekTo(targetMs)
        } else {
            exoPlayer.seekTo(targetMs)
        }
    }

    // Real-time 10-band Audio Equalizer & stereo L/R balance updates (never interrupts playback)
    LaunchedEffect(audioEqState, exoPlayer, isUsingLibVlc) {
        stereoBalanceProcessor.setBalance(audioEqState.balance)
        if (!isUsingLibVlc) {
            val sid = exoPlayer.audioSessionId
            if (sid != C.AUDIO_SESSION_ID_UNSET && sid > 0) {
                com.example.audio.EqualizerManager.attachAudioSessionWithState(sid, audioEqState)
            }
        }
    }

    // Real-time GPU Video Equalizer updates (Brightness, Contrast, Saturation, Hue, Sharpness)
    LaunchedEffect(videoEqState, activePlayerView, activeVlcLayout, isUsingLibVlc) {
        val targetView: android.view.View? = if (isUsingLibVlc) activeVlcLayout else activePlayerView
        VideoEqualizerRenderer.applyToPlayerView(targetView, videoEqState)
    }

    // Real ExoPlayer audio & embedded subtitle tracks listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                val joined = cueGroup.cues
                    .mapNotNull { it.text?.toString()?.trim()?.takeIf { t -> t.isNotBlank() } }
                    .joinToString("\n")
                    .takeIf { it.isNotBlank() }
                activeEmbeddedCueText = joined
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audioList = mutableListOf<AudioTrackItem>()
                val textList = mutableListOf<SubtitleTrackOption>()

                for ((gIdx, group) in tracks.groups.withIndex()) {
                    val mediaTrackGroup = group.mediaTrackGroup
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val isSelected = group.isTrackSelected(i)
                            val rawLang = (format.language ?: "").trim()
                            val hasRealLang = rawLang.isNotBlank() && !rawLang.equals("und", ignoreCase = true)
                            val displayLang = if (hasRealLang) {
                                try {
                                    java.util.Locale.forLanguageTag(rawLang).displayLanguage
                                        .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                        ?: rawLang.uppercase(java.util.Locale.US)
                                } catch (_: Exception) {
                                    rawLang.uppercase(java.util.Locale.US)
                                }
                            } else {
                                strings.formatAudioTrackNumber(audioList.size + 1)
                            }
                            val langCode = if (hasRealLang) rawLang.lowercase(java.util.Locale.US) else ""
                            val label = format.label ?: ""
                            val channelStr = strings.channelCountLabel(format.channelCount)
                            val mime = format.sampleMimeType?.substringAfterLast("/")?.uppercase()?.replace("MP4A-LATM", "AAC") ?: ""
                            val baseTitle = if (hasRealLang) "$displayLang [$langCode]" else displayLang
                            val title = if (label.isNotBlank() && !label.equals(displayLang, ignoreCase = true)) {
                                "$baseTitle • $label"
                            } else {
                                baseTitle
                            }
                            val detail = listOf(channelStr, mime).filter { it.isNotBlank() }.joinToString(" • ")
                            audioList.add(
                                AudioTrackItem(
                                    trackIndex = i,
                                    mediaTrackGroup = mediaTrackGroup,
                                    language = displayLang,
                                    displayName = title,
                                    channelInfo = detail,
                                    isSelected = isSelected,
                                    languageCode = langCode
                                )
                            )
                        }
                    } else if (group.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val rawLang = (format.language ?: "").trim()
                            val hasRealLang = rawLang.isNotBlank() && !rawLang.equals("und", ignoreCase = true)
                            val displayLang = if (hasRealLang) {
                                try {
                                    java.util.Locale.forLanguageTag(rawLang).displayLanguage
                                        .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                        ?: rawLang.uppercase(java.util.Locale.US)
                                } catch (_: Exception) {
                                    rawLang.uppercase(java.util.Locale.US)
                                }
                            } else {
                                "Subtitle ${textList.size + 1}"
                            }
                            val label = format.label?.takeIf { it.isNotBlank() && !it.equals(displayLang, ignoreCase = true) }
                            val title = if (label != null) "$displayLang • $label" else displayLang
                            textList.add(
                                SubtitleTrackOption(
                                    id = "exo_${gIdx}_$i",
                                    label = title,
                                    languageCode = if (hasRealLang) rawLang.lowercase(java.util.Locale.US) else "",
                                    isExternal = false,
                                    isSelected = group.isTrackSelected(i) && !activeExternalSubtitleSelected,
                                    trackIndex = i,
                                    groupIndex = gIdx
                                )
                            )
                        }
                    }
                }
                availableAudioTracks = audioList
                embeddedExoSubtitleTracks = textList
                liveStreamInfo = MediaCodecCapabilityInspector.extractStreamInfoFromTracks(tracks)

                // Catch the classic Media3 "black screen with audio" bug: video track exists
                // in the file, but NO device MediaCodec decoder can play it -> hand off to LibVLC FFmpeg!
                if (!isUsingLibVlc) {
                    val unsupportedVideoMime = MixVideoPlayerEngine.findUnsupportedVideoMime(tracks)
                    if (unsupportedVideoMime != null) {
                        val savedPos = exoPlayer.currentPosition.coerceAtLeast(currentPositionMs).coerceAtLeast(0L)
                        val codecName = MediaFormatCatalog.humanReadableCodecName(unsupportedVideoMime)
                        switchToLibVlcFallback(
                            targetBackend = VideoEngineBackend.LIBVLC_HW,
                            resumePosMs = savedPos,
                            notice = strings.formatSwitchingCodecFfmpeg(codecName)
                        )
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    fun selectAudioTrack(track: AudioTrackItem) {
        if (isUsingLibVlc) {
            vlcController?.selectAudioTrack(track)
            return
        }
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(
                androidx.media3.common.TrackSelectionOverride(track.mediaTrackGroup, track.trackIndex)
            )
            .build()
        availableAudioTracks = availableAudioTracks.map {
            it.copy(isSelected = it.mediaTrackGroup == track.mediaTrackGroup && it.trackIndex == track.trackIndex)
        }
    }

    fun selectSubtitleTrack(option: SubtitleTrackOption) {
        when {
            option.isOff -> {
                activeExternalSubtitleSelected = false
                activeEmbeddedCueText = null
                com.example.data.preferences.AppPreferences.setSubtitlesEnabled(context, false)
                MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, false)
                vlcController?.selectSubtitleTrack(-1)
                embeddedExoSubtitleTracks = embeddedExoSubtitleTracks.map { it.copy(isSelected = false) }
            }
            option.isExternal -> {
                activeExternalSubtitleSelected = true
                activeEmbeddedCueText = null
                com.example.data.preferences.AppPreferences.setSubtitlesEnabled(context, true)
                MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, false)
                vlcController?.selectSubtitleTrack(-1)
                embeddedExoSubtitleTracks = embeddedExoSubtitleTracks.map { it.copy(isSelected = false) }
            }
            isUsingLibVlc -> {
                activeExternalSubtitleSelected = false
                activeEmbeddedCueText = null
                com.example.data.preferences.AppPreferences.setSubtitlesEnabled(context, true)
                vlcController?.selectSubtitleTrack(option.trackIndex)
            }
            else -> {
                activeExternalSubtitleSelected = false
                com.example.data.preferences.AppPreferences.setSubtitlesEnabled(context, true)
                val targetGroup = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex)
                if (targetGroup != null && targetGroup.type == C.TRACK_TYPE_TEXT &&
                    option.trackIndex in 0 until targetGroup.length
                ) {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(
                            androidx.media3.common.TrackSelectionOverride(
                                targetGroup.mediaTrackGroup,
                                option.trackIndex
                            )
                        )
                        .build()
                    embeddedExoSubtitleTracks = embeddedExoSubtitleTracks.map {
                        it.copy(isSelected = it.id == option.id)
                    }
                }
            }
        }
    }

    // Dynamic Status Bar & Navigation Bar management:
    // Show status bar (time, battery, network) when player controls are visible.
    // Hide it when controls disappear. Show it again on screen tap.
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val shouldShowStatusBar = !effectivePipMode && controlsVisible && !isGestureActive && !isVideoEnded && !isAnyPrimaryOverlayOpen
    val shouldShowNavigationBar = !effectivePipMode && !isLandscape && !isFullscreen && !isAnyPrimaryOverlayOpen

    val lastStatusBarVisible = remember(activity) { arrayOfNulls<Boolean>(1) }
    val lastNavBarVisible = remember(activity) { arrayOfNulls<Boolean>(1) }

    LaunchedEffect(shouldShowStatusBar, shouldShowNavigationBar, effectivePipMode) {
        if (effectivePipMode) return@LaunchedEffect
        val currentWindow = activity?.window ?: return@LaunchedEffect
        val statusChanged = lastStatusBarVisible[0] != shouldShowStatusBar
        val navChanged = lastNavBarVisible[0] != shouldShowNavigationBar
        if (!statusChanged && !navChanged) return@LaunchedEffect
        val insetsController = WindowCompat.getInsetsController(currentWindow, currentWindow.decorView)
        if (statusChanged) {
            lastStatusBarVisible[0] = shouldShowStatusBar
            if (shouldShowStatusBar) {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            } else {
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
            }
        }
        if (navChanged) {
            lastNavBarVisible[0] = shouldShowNavigationBar
            if (shouldShowNavigationBar) {
                insetsController.show(WindowInsetsCompat.Type.navigationBars())
            } else {
                insetsController.hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    val isSystemDarkForBars = androidx.compose.foundation.isSystemInDarkTheme()
    val latestSystemDarkForBars by rememberUpdatedState(isSystemDarkForBars)
    DisposableEffect(activity) {
        val enterWindow = activity?.window
        val previousCutoutMode = if (enterWindow != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            enterWindow.attributes.layoutInDisplayCutoutMode
        } else {
            null
        }
        if (enterWindow != null) {
            WindowCompat.setDecorFitsSystemWindows(enterWindow, false)
            val insetsController = WindowCompat.getInsetsController(enterWindow, enterWindow.decorView)
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.isAppearanceLightStatusBars = false // Crisp white status text/icons on dark player
            enterWindow.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                val lp = enterWindow.attributes
                lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                enterWindow.attributes = lp
            }
            @Suppress("DEPRECATION")
            run {
                enterWindow.statusBarColor = android.graphics.Color.TRANSPARENT
                enterWindow.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                enterWindow.isNavigationBarContrastEnforced = false
            }
        }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        onDispose {
            val currentWindow = activity?.window
            if (currentWindow != null) {
                PlayerBrightnessHelper.restoreSystemBrightness(currentWindow)
                if (previousCutoutMode != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    val lp = currentWindow.attributes
                    lp.layoutInDisplayCutoutMode = previousCutoutMode
                    currentWindow.attributes = lp
                }
                val insetsController = WindowCompat.getInsetsController(currentWindow, currentWindow.decorView)
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                insetsController.show(WindowInsetsCompat.Type.statusBars())
                insetsController.show(WindowInsetsCompat.Type.navigationBars())
                val isDarkTheme = com.example.ui.theme.getThemeColors(
                    com.example.data.preferences.AppPreferences.theme.value,
                    latestSystemDarkForBars
                ).isDark
                insetsController.isAppearanceLightStatusBars = !isDarkTheme
                insetsController.isAppearanceLightNavigationBars = !isDarkTheme
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    // Keep screen awake while actively playing or buffering (outside PiP)
    val window = activity?.window
    DisposableEffect(activity, isPlaying, isBuffering, effectivePipMode) {
        val shouldKeepOn = !effectivePipMode && (isPlaying || isBuffering)
        if (shouldKeepOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // PiP & Background Play lifecycle separation with VideoBackgroundPlaybackService:
    // Handles all 4 combinations of Headphone (backgroundAudioActive) x Square (PiP) seamlessly
    // without recreating the player or resetting decoders.
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestBackgroundAudioActive by rememberUpdatedState(backgroundAudioActive)
    val latestEffectivePipMode by rememberUpdatedState(effectivePipMode)
    val latestCurrentVideo by rememberUpdatedState(currentVideo)
    val latestIsUsingLibVlc by rememberUpdatedState(isUsingLibVlc)
    val latestVlcController by rememberUpdatedState(vlcController)
    val latestCurrentPositionMs by rememberUpdatedState(currentPositionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestIsVideoEnded by rememberUpdatedState(isVideoEnded)
    val latestActivePlayerView by rememberUpdatedState(activePlayerView)
    val latestActiveVlcLayout by rememberUpdatedState(activeVlcLayout)

    fun enterBackgroundAudioEngineMode(
        currentVideoItem: VideoItem,
        usingVlc: Boolean,
        vlc: LibVlcVideoPlayerController?,
        playingNow: Boolean,
        posMs: Long,
        durMs: Long
    ) {
        isInBackgroundAudioMode = true
        if (usingVlc) {
            vlc?.enterBackgroundAudioMode()
        } else {
            MixVideoPlayerEngine.setVideoTrackDisabledForBackground(exoPlayer, true)
            latestActivePlayerView?.player = null
        }
        VideoBackgroundPlaybackService.startOrUpdate(
            context = context,
            title = currentVideoItem.title,
            subtitle = currentVideoItem.bucketName.ifBlank { strings.backgroundPlayOn },
            isPlaying = playingNow,
            positionMs = posMs,
            durationMs = durMs
        )
    }

    fun exitBackgroundAudioEngineMode(usingVlc: Boolean, vlc: LibVlcVideoPlayerController?) {
        if (isInBackgroundAudioMode) {
            isInBackgroundAudioMode = false
            VideoBackgroundPlaybackService.stop(context)
            if (usingVlc) {
                vlc?.exitBackgroundAudioMode(latestActiveVlcLayout)
            } else {
                MixVideoPlayerEngine.setVideoTrackDisabledForBackground(exoPlayer, false)
                latestActivePlayerView?.let { pv ->
                    if (pv.player !== exoPlayer) pv.player = exoPlayer
                }
            }
        } else {
            VideoBackgroundPlaybackService.stop(context)
        }
    }

    // Keep background foreground service notification & WakeLock synced while active in background
    LaunchedEffect(isInBackgroundAudioMode, isPlaying, currentVideo.uri) {
        if (isInBackgroundAudioMode) {
            VideoBackgroundPlaybackService.startOrUpdate(
                context = context,
                title = currentVideo.title,
                subtitle = currentVideo.bucketName.ifBlank { strings.backgroundPlayOn },
                isPlaying = isPlaying,
                positionMs = activeCurrentPositionMs(),
                durationMs = activeDurationMs()
            )
        }
    }

    // Register shared SleepTimerManager video pause hook
    DisposableEffect(exoPlayer) {
        SleepTimerManager.registerVideoPauseCallback("video_player") {
            activePause()
            isPlayRequested = false
            if (isInBackgroundAudioMode) {
                VideoBackgroundPlaybackService.startOrUpdate(
                    context = context,
                    title = latestCurrentVideo.title,
                    subtitle = latestCurrentVideo.bucketName.ifBlank { strings.backgroundPlayOn },
                    isPlaying = false,
                    positionMs = activeCurrentPositionMs(),
                    durationMs = activeDurationMs()
                )
            }
        }
        onDispose {
            SleepTimerManager.unregisterVideoPauseCallback("video_player")
            VideoBackgroundPlaybackService.stop(context)
        }
    }

    // Keep SleepTimer synced with external subtitle cues or screen wake state
    LaunchedEffect(subtitlesEnabled, activeExternalSubtitleSelected, externalSubtitleDoc, isPlaying) {
        if (subtitlesEnabled && activeExternalSubtitleSelected && externalSubtitleDoc != null) {
            while (true) {
                val nextPos = seekCoordinator.resolveDisplayPosition(activeCurrentPositionMs())
                if (currentPositionMs != nextPos) {
                    currentPositionMs = nextPos
                }
                delay(if (isPlaying) 250L else 500L)
            }
        }
    }

    // Handle screen turn-off while in PiP or foreground playback so Headphone x Square behaves cleanly
    DisposableEffect(context, exoPlayer) {
        val screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_SCREEN_OFF) return
                val currentlyInPip = latestEffectivePipMode ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true)
                val usingVlc = latestIsUsingLibVlc
                val vlc = latestVlcController
                if (latestBackgroundAudioActive) {
                    val playingNow = if (usingVlc) vlc?.isPlaying == true else (exoPlayer.isPlaying || exoPlayer.playWhenReady)
                    if (playingNow && !isInBackgroundAudioMode) {
                        enterBackgroundAudioEngineMode(
                            currentVideoItem = latestCurrentVideo,
                            usingVlc = usingVlc,
                            vlc = vlc,
                            playingNow = true,
                            posMs = if (usingVlc) vlc?.currentPositionMs ?: latestCurrentPositionMs else exoPlayer.currentPosition,
                            durMs = if (usingVlc) vlc?.durationMs ?: latestDurationMs else exoPlayer.duration.coerceAtLeast(0L)
                        )
                    }
                } else if (currentlyInPip) {
                    // Case 3: Square ON + Headphone OFF -> locking screen pauses playback cleanly
                    if (usingVlc) vlc?.pause() else exoPlayer.pause()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(screenOffReceiver) }
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    exitBackgroundAudioEngineMode(latestIsUsingLibVlc, latestVlcController)
                }
                Lifecycle.Event.ON_RESUME -> {
                    isPlayerForeground = true
                    exitBackgroundAudioEngineMode(latestIsUsingLibVlc, latestVlcController)
                    val currentlyInPip = latestEffectivePipMode ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true)
                    if (!currentlyInPip) {
                        isEnteringPipTransition = false
                        wasInPipSession = false
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isPlayerForeground = false
                }
                Lifecycle.Event.ON_STOP -> {
                    isPlayerForeground = false
                    window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    val currentlyInPip = latestEffectivePipMode ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true)
                    val interactive = isScreenInteractive(context)
                    val usingVlc = latestIsUsingLibVlc
                    val vlc = latestVlcController
                    val playingNow = if (usingVlc) {
                        vlc?.isPlaying == true
                    } else {
                        exoPlayer.isPlaying || exoPlayer.playWhenReady
                    }

                    when (
                        resolveStopTransitionAction(
                            isInPip = currentlyInPip,
                            wasInPipSession = wasInPipSession,
                            backgroundAudioActive = latestBackgroundAudioActive,
                            isScreenInteractive = interactive
                        )
                    ) {
                        StopTransitionAction.KEEP_IN_PIP -> {
                            // If screen actually turned off while in PiP, transition cleanly to audio service or pause
                            if (!interactive) {
                                if (latestBackgroundAudioActive && playingNow) {
                                    enterBackgroundAudioEngineMode(
                                        currentVideoItem = latestCurrentVideo,
                                        usingVlc = usingVlc,
                                        vlc = vlc,
                                        playingNow = true,
                                        posMs = if (usingVlc) vlc?.currentPositionMs ?: latestCurrentPositionMs else exoPlayer.currentPosition,
                                        durMs = if (usingVlc) vlc?.durationMs ?: latestDurationMs else exoPlayer.duration.coerceAtLeast(0L)
                                    )
                                } else if (!latestBackgroundAudioActive) {
                                    if (usingVlc) vlc?.pause() else if (exoPlayer.isPlaying || exoPlayer.playWhenReady) exoPlayer.pause()
                                }
                            }
                        }
                        StopTransitionAction.ENTER_BACKGROUND_AUDIO -> {
                            isEnteringPipTransition = false
                            if (!interactive && wasInPipSession) {
                                wasInPipSession = false
                            }
                            if (playingNow && !latestIsVideoEnded) {
                                enterBackgroundAudioEngineMode(
                                    currentVideoItem = latestCurrentVideo,
                                    usingVlc = usingVlc,
                                    vlc = vlc,
                                    playingNow = true,
                                    posMs = if (usingVlc) vlc?.currentPositionMs ?: latestCurrentPositionMs else exoPlayer.currentPosition,
                                    durMs = if (usingVlc) vlc?.durationMs ?: latestDurationMs else exoPlayer.duration.coerceAtLeast(0L)
                                )
                            }
                        }
                        StopTransitionAction.PAUSE_PLAYBACK -> {
                            isEnteringPipTransition = false
                            if (wasInPipSession) {
                                wasInPipSession = false
                            }
                            if (usingVlc) {
                                if (vlc?.isPlaying == true) vlc.pause()
                            } else if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
                                exoPlayer.pause()
                            }
                            val pos = when {
                                latestIsVideoEnded -> 0L
                                usingVlc -> vlc?.currentPositionMs ?: latestCurrentPositionMs
                                exoPlayer.playbackState == Player.STATE_ENDED -> 0L
                                else -> exoPlayer.currentPosition
                            }
                            if (pos > 0) {
                                coroutineScope.launch {
                                    repository.savePlaybackHistory(latestCurrentVideo, pos)
                                }
                            }
                        }
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun playSelectedVideo(targetVideo: VideoItem) {
        seekCoordinator.reset()
        isVideoEnded = false
        isCountdownActive = false
        videoScale = 1.0f
        videoPanX = 0f
        videoPanY = 0f
        availableAudioTracks = emptyList()
        embeddedExoSubtitleTracks = emptyList()
        embeddedVlcSubtitleTracks = emptyList()
        activeEmbeddedCueText = null
        liveStreamInfo = emptyList()
        playbackFailure = null
        fallbackController.reset()
        pendingFallbackPositionMs = -1L
        if (targetVideo.uri == currentVideo.uri) {
            val hint = MediaFormatCatalog.resolveFileNameHint(
                displayName = targetVideo.displayName,
                path = targetVideo.path,
                title = targetVideo.title,
                uri = targetVideo.uri
            )
            engineCoordinator.reset()
            activeBackend = engineCoordinator.selectInitialBackend(hint)
        }
        if (activeDecoderMode != DecoderPlaybackMode.HARDWARE_PREFERRED) {
            isDecoderRebuilding = true
            activeDecoderMode = DecoderPlaybackMode.HARDWARE_PREFERRED
            decoderRebuildKey++
        }
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .build()
        isInitialVideoLoad = false
        currentVideo = targetVideo
        onVideoChange(targetVideo)
    }

    val latestPlaySelectedVideo by rememberUpdatedState(::playSelectedVideo)
    val latestPlaylist by rememberUpdatedState(playlist)
    val latestPlaylistIndex by rememberUpdatedState(currentPlaylistIndex)
    val latestHasPrevious by rememberUpdatedState(hasPrevious)
    val latestHasNext by rememberUpdatedState(hasNext)
    val latestNextVideo by rememberUpdatedState(nextVideo)

    // Register callbacks so lockscreen notification & headset media keys control the live video engine
    DisposableEffect(exoPlayer) {
        val bgCallbacks = object : BackgroundVideoCallbacks {
            override fun onPlay() {
                if (latestIsUsingLibVlc) {
                    latestVlcController?.play()
                } else {
                    if (exoPlayer.playbackState == Player.STATE_IDLE) exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
            }

            override fun onPause() {
                if (latestIsUsingLibVlc) {
                    latestVlcController?.pause()
                } else {
                    exoPlayer.pause()
                }
            }

            override fun onNext() {
                val targetNext = latestNextVideo
                if (latestHasNext && targetNext != null) {
                    latestPlaySelectedVideo(targetNext)
                }
            }

            override fun onPrevious() {
                if (latestHasPrevious) {
                    val idx = latestPlaylistIndex
                    if (idx > 0 && idx - 1 < latestPlaylist.size) {
                        latestPlaySelectedVideo(latestPlaylist[idx - 1])
                    }
                } else {
                    if (latestIsUsingLibVlc) {
                        latestVlcController?.seekTo(0L)
                    } else {
                        exoPlayer.seekTo(0L)
                    }
                }
            }

            override fun onStop() {
                onPause()
                isInBackgroundAudioMode = false
            }
        }
        VideoBackgroundPlaybackService.registerCallbacks(bgCallbacks)
        onDispose {
            VideoBackgroundPlaybackService.unregisterCallbacks(bgCallbacks)
        }
    }

    // BroadcastReceiver for the 3 floating PiP RemoteActions (Previous, Play/Pause, Next)
    DisposableEffect(context, exoPlayer) {
        val pipReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != PipController.ACTION_PIP_CONTROL) return
                when (intent.getIntExtra(PipController.EXTRA_PIP_CONTROL_TYPE, -1)) {
                    PipController.PIP_CONTROL_PREVIOUS -> {
                        if (latestHasPrevious) {
                            val idx = latestPlaylistIndex
                            if (idx > 0 && idx - 1 < latestPlaylist.size) {
                                latestPlaySelectedVideo(latestPlaylist[idx - 1])
                            }
                        } else {
                            if (latestIsUsingLibVlc) {
                                latestVlcController?.seekTo(0L)
                                latestVlcController?.play()
                            } else {
                                exoPlayer.seekTo(0L)
                                exoPlayer.playWhenReady = true
                                if (!exoPlayer.isPlaying) exoPlayer.play()
                            }
                        }
                    }
                    PipController.PIP_CONTROL_PLAY_PAUSE -> {
                        if (latestIsUsingLibVlc) {
                            val vlc = latestVlcController
                            if (vlc?.isPlaying == true) {
                                vlc.pause()
                            } else {
                                if (latestIsVideoEnded) {
                                    vlc?.seekTo(0L)
                                    isVideoEnded = false
                                }
                                vlc?.play()
                            }
                        } else if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                exoPlayer.seekTo(0L)
                                isVideoEnded = false
                            }
                            exoPlayer.playWhenReady = true
                            exoPlayer.play()
                        }
                    }
                    PipController.PIP_CONTROL_NEXT -> {
                        val targetNext = latestNextVideo
                        if (latestHasNext && targetNext != null) {
                            latestPlaySelectedVideo(targetNext)
                        }
                    }
                }
            }
        }
        val filter = IntentFilter(PipController.ACTION_PIP_CONTROL)
        ContextCompat.registerReceiver(context, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            try {
                context.unregisterReceiver(pipReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            }
        }
    }

    // Sync PictureInPictureParams (strictly 3 floating actions, aspect ratio, manual-only activation)
    val buildPipParamsNow: () -> PictureInPictureParams? = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && PipController.supportsPictureInPicture(context)) {
            PipController.buildPictureInPictureParams(
                context = context,
                isPlaying = isPlaying,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                videoWidth = decodedVideoWidth,
                videoHeight = decodedVideoHeight,
                sourceRectHint = videoSourceRectHint
            )
        } else null
    }

    LaunchedEffect(
        mainActivity,
        isPlaying,
        hasPrevious,
        hasNext,
        decodedVideoWidth,
        decodedVideoHeight
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && PipController.supportsPictureInPicture(context)) {
            buildPipParamsNow()?.let { params ->
                try {
                    activity?.setPictureInPictureParams(params)
                } catch (_: Exception) {
                    // Ignore if windowing state cannot update PiP params yet
                }
            }
        }
    }

    DisposableEffect(mainActivity, exoPlayer) {
        mainActivity?.onBeforeEnterPipCallback = {
            wasInPipSession = true
            isEnteringPipTransition = false
            controlsVisible = false
            showTrimmerDialog = false
            showSpeedSelector = false
            showMoreOptionsSheet = false
            showPlaylistSheet = false
            showAudioTracksDialog = false
            showSubtitleSettingsPanel = false
            showSleepTimerPanel = false
            showVideoInfoDialog = false
        }
        mainActivity?.onPipExpandedToFullscreenCallback = {
            wasInPipSession = false
            isEnteringPipTransition = false
            controlsVisible = true
            exitBackgroundAudioEngineMode(latestIsUsingLibVlc, latestVlcController)
        }
        mainActivity?.onPipClosedInBackgroundCallback = {
            wasInPipSession = false
            isEnteringPipTransition = false
            val usingVlc = latestIsUsingLibVlc
            val vlc = latestVlcController
            val action = resolvePipClosedAction(
                backgroundAudioActive = latestBackgroundAudioActive,
                isScreenInteractive = isScreenInteractive(context)
            )
            if (action == StopTransitionAction.ENTER_BACKGROUND_AUDIO && !latestIsVideoEnded) {
                enterBackgroundAudioEngineMode(
                    currentVideoItem = latestCurrentVideo,
                    usingVlc = usingVlc,
                    vlc = vlc,
                    playingNow = if (usingVlc) vlc?.isPlaying == true else (exoPlayer.isPlaying || exoPlayer.playWhenReady),
                    posMs = if (usingVlc) vlc?.currentPositionMs ?: latestCurrentPositionMs else exoPlayer.currentPosition,
                    durMs = if (usingVlc) vlc?.durationMs ?: latestDurationMs else exoPlayer.duration.coerceAtLeast(0L)
                )
            } else {
                if (usingVlc) {
                    vlc?.pause()
                } else if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
                    exoPlayer.pause()
                }
                val pos = when {
                    latestIsVideoEnded -> 0L
                    usingVlc -> vlc?.currentPositionMs ?: latestCurrentPositionMs
                    exoPlayer.playbackState == Player.STATE_ENDED -> 0L
                    else -> exoPlayer.currentPosition
                }
                if (pos > 0) {
                    coroutineScope.launch {
                        repository.savePlaybackHistory(latestCurrentVideo, pos)
                    }
                }
            }
        }
        onDispose {
            mainActivity?.onBeforeEnterPipCallback = null
            mainActivity?.onPipExpandedToFullscreenCallback = null
            mainActivity?.onPipClosedInBackgroundCallback = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && PipController.supportsPictureInPicture(context)) {
                try {
                    activity?.setPictureInPictureParams(
                        PictureInPictureParams.Builder()
                            .setAutoEnterEnabled(false)
                            .build()
                    )
                } catch (_: Exception) {
                    // Ignore during teardown
                }
            }
        }
    }

    fun performStepSeek(isForward: Boolean) {
        val effectiveSeconds = com.example.data.preferences.AppPreferences.seekSeconds.value
        val deltaMs = (if (isForward) 1L else -1L) * (effectiveSeconds * 1000L)
        val target = seekCoordinator.computeStepSeekTarget(
            playerCurrentPosMs = activeCurrentPositionMs(),
            durationMs = activeDurationMs(),
            fallbackDurationMs = currentVideo.durationMs,
            deltaMs = deltaMs
        )
        isVideoEnded = false
        isCountdownActive = false
        val wasPlaying = activeIsPlaying() || (!isUsingLibVlc && exoPlayer.playWhenReady)
        if (!isUsingLibVlc) {
            // Use closest sync frame for near-instant seeking without multi-frame decode stalls
            exoPlayer.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
        }
        activeSeekTo(target)
        currentPositionMs = target
        if (wasPlaying) {
            activePlay()
        }
    }

    // Auto Next Countdown Ticker when video ends
    LaunchedEffect(isCountdownActive, countdownSeconds) {
        if (isCountdownActive && countdownSeconds > 0) {
            delay(1000)
            countdownSeconds -= 1
            if (countdownSeconds == 0) {
                if (hasNext && nextVideo != null) {
                    playSelectedVideo(nextVideo)
                }
            }
        }
    }

    // Handle back button
    BackHandler {
        if (isLocked) {
            isLocked = false
        } else {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                val insetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
                insetsController.show(WindowInsetsCompat.Type.statusBars())
                insetsController.show(WindowInsetsCompat.Type.navigationBars())
                val isDarkTheme = com.example.ui.theme.getThemeColors(
                    com.example.data.preferences.AppPreferences.theme.value,
                    isSystemDarkForBars
                ).isDark
                insetsController.isAppearanceLightStatusBars = !isDarkTheme
                insetsController.isAppearanceLightNavigationBars = !isDarkTheme
            }
            val pos = when {
                isVideoEnded -> 0L
                isUsingLibVlc -> activeCurrentPositionMs()
                exoPlayer.playbackState == Player.STATE_ENDED -> 0L
                else -> exoPlayer.currentPosition
            }
            coroutineScope.launch {
                repository.savePlaybackHistory(currentVideo, pos)
            }
            onBack()
        }
    }

    // Smart Preview Seek thumbnail provider (single LRU-cached worker per video URI)
    val effectiveVideoWidth = if (decodedVideoWidth > 0) decodedVideoWidth else currentVideo.width
    val effectiveVideoHeight = if (decodedVideoHeight > 0) decodedVideoHeight else currentVideo.height
    val seekPreviewAspectRatio = if (effectiveVideoWidth > 0 && effectiveVideoHeight > 0) {
        effectiveVideoWidth.toFloat() / effectiveVideoHeight.toFloat()
    } else {
        16f / 9f
    }
    val seekPreviewProvider = remember(currentVideo.uri) {
        SeekPreviewThumbnailProvider(
            context = context,
            videoUriString = currentVideo.uri,
            initialDurationMs = currentVideo.durationMs,
            initialVideoWidth = effectiveVideoWidth,
            initialVideoHeight = effectiveVideoHeight
        )
    }
    LaunchedEffect(seekPreviewProvider) {
        snapshotFlow {
            Triple(durationMs.coerceAtLeast(currentVideo.durationMs), effectiveVideoWidth, effectiveVideoHeight)
        }.collect { (dur, w, h) ->
            seekPreviewProvider.updateVideoMetadata(
                durationMs = dur,
                videoWidth = w,
                videoHeight = h
            )
        }
    }
    LaunchedEffect(seekPreviewProvider, isAnyPrimaryOverlayOpen) {
        seekPreviewProvider.setPrewarmPaused(isAnyPrimaryOverlayOpen)
    }
    DisposableEffect(seekPreviewProvider) {
        onDispose {
            seekPreviewProvider.release()
        }
    }

    val executeVideoScreenshot: () -> Unit = {
        if (!isCapturingScreenshot && VideoScreenshotHelper.canStartCapture()) {
            isCapturingScreenshot = true
            controlsInteractionTick++
            val captureRoot: android.view.View? = if (isUsingLibVlc) activeVlcLayout else activePlayerView
            val captureUri = currentVideo.uri
            val capturePosMs = activeCurrentPositionMs().coerceAtLeast(currentPositionMs)
            val captureW = effectiveVideoWidth
            val captureH = effectiveVideoHeight
            coroutineScope.launch {
                try {
                    val result = VideoScreenshotHelper.captureAndSaveToGallery(
                        context = context,
                        playerRootView = captureRoot,
                        videoUriString = captureUri,
                        currentPositionMs = capturePosMs,
                        videoWidth = captureW,
                        videoHeight = captureH
                    )
                    when (result) {
                        is VideoScreenshotResult.Success -> {
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.screenshot_saved),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        is VideoScreenshotResult.Failure -> {
                            android.widget.Toast.makeText(
                                context,
                                result.reason.ifBlank { context.getString(R.string.screenshot_failed) },
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        VideoScreenshotResult.DuplicateIgnored -> Unit
                    }
                } finally {
                    isCapturingScreenshot = false
                }
            }
        }
    }

    val legacyScreenshotPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            executeVideoScreenshot()
        } else {
            android.widget.Toast.makeText(
                context,
                context.getString(R.string.screenshot_failed),
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    val onTakeScreenshotClick: () -> Unit = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
        ) {
            legacyScreenshotPermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            executeVideoScreenshot()
        }
    }

    // Auto-hide controls timer (4s) — paused while scrubbing or any primary overlay is open
    LaunchedEffect(controlsVisible, isPlaying, isLocked, isVideoEnded, controlsInteractionTick, isAnyPrimaryOverlayOpen, isProgressScrubbing) {
        if (controlsVisible && isPlaying && !isLocked && !isVideoEnded && !isAnyPrimaryOverlayOpen && !isProgressScrubbing) {
            delay(4000)
            controlsVisible = false
        }
    }

    // Periodic playback progress save (every 3 seconds while actively playing, skipping unchanged positions)
    LaunchedEffect(exoPlayer, isPlaying, isUsingLibVlc) {
        var lastPeriodicSavedPos = -1L
        while (isPlaying) {
            delay(3000L)
            val activelyPlaying = activeIsPlaying()
            val isEnded = isVideoEnded || (!isUsingLibVlc && exoPlayer.playbackState == Player.STATE_ENDED)
            if (activelyPlaying && !isEnded) {
                val pos = activeCurrentPositionMs()
                if (pos > 0 && kotlin.math.abs(pos - lastPeriodicSavedPos) >= 1_000L) {
                    lastPeriodicSavedPos = pos
                    repository.savePlaybackHistory(currentVideo, pos)
                }
            }
        }
    }

    // Update current position ticker: single stable coroutine (never cancelled/restarted on tap)
    val latestControlsVisibleForTicker by rememberUpdatedState(controlsVisible)
    LaunchedEffect(exoPlayer, isUsingLibVlc) {
        if (!isUsingLibVlc) {
            while (true) {
                if (exoPlayer.isPlaying) {
                    val nextPos = seekCoordinator.resolveDisplayPosition(exoPlayer.currentPosition)
                    val abState = latestABRepeatState
                    if (!isProgressScrubbing && abState.shouldLoopAt(nextPos)) {
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - lastAbLoopSeekAtMs[0] >= 400L) {
                            lastAbLoopSeekAtMs[0] = now
                            val pointA = abState.pointAMs!!
                            activeSeekTo(pointA)
                            currentPositionMs = pointA
                        }
                    } else if (currentPositionMs != nextPos) {
                        currentPositionMs = nextPos
                    }
                    val playerDur = exoPlayer.duration
                    if (playerDur > 0L && playerDur != C.TIME_UNSET && durationMs != playerDur) {
                        durationMs = playerDur
                    }
                    val nextBuf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                    if (bufferedPositionMs != nextBuf) {
                        bufferedPositionMs = nextBuf
                    }
                }
                delay(if (latestControlsVisibleForTicker) 250L else 1000L)
            }
        }
    }

    // Immediate sync when controls appear (only write changed values to avoid extra recomposition)
    LaunchedEffect(controlsVisible, isUsingLibVlc) {
        if (controlsVisible) {
            val nextPos = seekCoordinator.resolveDisplayPosition(activeCurrentPositionMs())
            if (currentPositionMs != nextPos) {
                currentPositionMs = nextPos
            }
            val playerDur = activeDurationMs()
            if (playerDur > 0L && playerDur != C.TIME_UNSET && durationMs != playerDur) {
                durationMs = playerDur
            }
            if (!isUsingLibVlc) {
                val nextBuf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                if (bufferedPositionMs != nextBuf) {
                    bufferedPositionMs = nextBuf
                }
            }
        }
    }

    // Single source of truth for loading the active video URI & restoring its resume position on Media3
    LaunchedEffect(currentVideo.uri, decoderRebuildKey, activeBackend) {
        if (isUsingLibVlc) {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            return@LaunchedEffect
        }
        seekCoordinator.reset()
        playbackFailure = null
        val targetPos = when {
            pendingFallbackPositionMs >= 0L -> pendingFallbackPositionMs.also { pendingFallbackPositionMs = -1L }
            isInitialVideoLoad && initialPositionMs > 0 -> initialPositionMs
            currentVideo.lastPositionMs > 0 -> currentVideo.lastPositionMs
            else -> repository.getSavedPosition(currentVideo.uri)
        }
        isDecoderRebuilding = false
        isInitialVideoLoad = false
        val mediaItem = MixVideoPlayerEngine.createMediaItem(currentVideo.uri, currentFileNameHint)
        exoPlayer.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
        exoPlayer.setMediaItem(mediaItem, targetPos)
        exoPlayer.prepare()
        exoPlayer.play()
    }

    // Real LGPL LibVLC 3.6.5 (FFmpeg + dav1d + libvpx + MediaCodec) lifecycle when activeBackend is LibVLC
    DisposableEffect(currentVideo.uri, activeBackend) {
        if (!isUsingLibVlc) {
            onDispose {}
        } else {
            val useSwOnly = activeBackend == VideoEngineBackend.LIBVLC_SW_FFMPEG
            val controller = LibVlcVideoPlayerController(
                context = context,
                useSoftwareOnly = useSwOnly,
                callbacks = LibVlcPlaybackCallbacks(
                    onStateChanged = { playing, buffering ->
                        isPlaying = playing
                        isBuffering = buffering
                        if (playing) {
                            playbackFailure = null
                            engineCoordinator.markSucceeded(activeBackend)
                        }
                    },
                    onTimeAndLength = { posMs, durMs ->
                        val resolvedPos = seekCoordinator.resolveDisplayPosition(posMs)
                        val abState = latestABRepeatState
                        if (!isProgressScrubbing && abState.shouldLoopAt(resolvedPos)) {
                            val now = android.os.SystemClock.uptimeMillis()
                            if (now - lastAbLoopSeekAtMs[0] >= 400L) {
                                lastAbLoopSeekAtMs[0] = now
                                val pointA = abState.pointAMs!!
                                activeSeekTo(pointA)
                                currentPositionMs = pointA
                            }
                        } else {
                            currentPositionMs = resolvedPos
                        }
                        if (durMs > 0L) durationMs = durMs
                    },
                    onVideoSizeChanged = { w, h ->
                        if (w > 0 && h > 0) {
                            decodedVideoWidth = w
                            decodedVideoHeight = h
                        }
                    },
                    onTracksUpdated = { audioList, streamList ->
                        if (audioList.isNotEmpty()) availableAudioTracks = audioList
                        if (streamList.isNotEmpty()) liveStreamInfo = streamList
                    },
                    onEnded = {
                        seekCoordinator.reset()
                        coroutineScope.launch {
                            repository.savePlaybackHistory(currentVideo, 0L)
                        }
                        if (latestEffectivePipMode) {
                            val targetNext = latestNextVideo
                            if (latestHasNext && targetNext != null) {
                                latestPlaySelectedVideo(targetNext)
                            } else {
                                isVideoEnded = true
                            }
                        } else {
                            isVideoEnded = true
                            if (hasNext) {
                                countdownSeconds = 5
                                isCountdownActive = true
                            }
                        }
                    },
                    onError = { reason, failingCodec, isNoVideoOutput ->
                        val nextBackend = engineCoordinator.nextFallbackBackendAfterFailure(activeBackend)
                        if (nextBackend == VideoEngineBackend.LIBVLC_SW_FFMPEG) {
                            val resumePos = currentPositionMs.coerceAtLeast(0L)
                            pendingFallbackPositionMs = resumePos
                            android.widget.Toast.makeText(
                                context,
                                if (isNoVideoOutput) {
                                    strings.switchingFfmpegNoVideo
                                } else {
                                    strings.retryingFfmpegSoftware
                                },
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                            activeBackend = nextBackend
                        } else {
                            isBuffering = false
                            isPlaying = false
                            val ext = MediaFormatCatalog.extractExtension(currentFileNameHint)
                            val containerSpec = MediaFormatCatalog.findContainerByExtension(ext)
                            val containerName = containerSpec?.name ?: ext.uppercase().ifBlank { strings.unknown }
                            playbackFailure = PlaybackFailureDiagnosis(
                                category = com.example.playback.FailureCategory.VIDEO_DECODER_UNSUPPORTED,
                                title = strings.formatCannotPlayVideo(containerName),
                                reason = strings.formatDualEngineAttempted(reason),
                                failingMime = failingCodec,
                                containerLabel = containerName,
                                failedDecoderName = activeBackend.badgeLabel,
                                canTrySoftwareDecoder = false,
                                canContinueWithoutAudio = false
                            )
                        }
                    },
                    onSubtitleTracksUpdated = { subTracks ->
                        embeddedVlcSubtitleTracks = subTracks
                    }
                )
            )
            vlcController = controller
            coroutineScope.launch {
                val targetPos = when {
                    pendingFallbackPositionMs >= 0L -> pendingFallbackPositionMs.also { pendingFallbackPositionMs = -1L }
                    isInitialVideoLoad && initialPositionMs > 0 -> initialPositionMs
                    currentVideo.lastPositionMs > 0 -> currentVideo.lastPositionMs
                    else -> repository.getSavedPosition(currentVideo.uri)
                }
                isInitialVideoLoad = false
                controller.openAndPlay(
                    uriString = currentVideo.uri,
                    displayHint = currentFileNameHint,
                    startPositionMs = targetPos,
                    speed = if (isHoldSpeedActive) 2.0f else playbackSpeed,
                    muted = isMuted,
                    looping = isLooping,
                    resizeMode = resizeMode
                )
            }
            onDispose {
                val finalPos = controller.currentPositionMs
                if (finalPos > 0L) {
                    coroutineScope.launch {
                        repository.savePlaybackHistory(currentVideo, finalPos)
                    }
                }
                if (vlcController === controller) {
                    vlcController = null
                }
                controller.release()
            }
        }
    }

    // ExoPlayer Listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (isUsingLibVlc) return
                val savedPos = exoPlayer.currentPosition.coerceAtLeast(currentPositionMs).coerceAtLeast(0L)
                val errCtx = MixVideoPlayerEngine.extractErrorDetails(error)

                // Immediately hand off container/video decoder failures to bundled LibVLC FFmpeg engine!
                val isContainerOrVideoError = errCtx.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                    errCtx.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                    errCtx.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    errCtx.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                    errCtx.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    errCtx.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                    errCtx.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES

                if (isContainerOrVideoError) {
                    val nextEngine = engineCoordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.MEDIA3_EXOPLAYER)
                    if (nextEngine != null) {
                        val codecLabel = MediaFormatCatalog.humanReadableCodecName(errCtx.failingMime)
                        switchToLibVlcFallback(
                            targetBackend = nextEngine,
                            resumePosMs = savedPos,
                            notice = strings.formatSwitchingCodecFfmpeg(codecLabel)
                        )
                        return
                    }
                }

                val caps = MediaCodecCapabilityInspector.probeMimeCapability(errCtx.failingMime)
                val action = fallbackController.evaluateFailure(
                    errorCode = errCtx.errorCode,
                    errorCodeName = errCtx.errorCodeName,
                    failingMime = errCtx.failingMime,
                    isVideoTrack = errCtx.isVideoTrack,
                    isAudioTrack = errCtx.isAudioTrack,
                    failedDecoderName = errCtx.failedDecoderName,
                    fileNameOrUri = currentFileNameHint,
                    hasSoftwareDecoderForMime = caps.hasSoftwareDecoder,
                    hasAlternateDecoderForMime = (caps.hardwareDecoders.size + caps.softwareDecoders.size) > 1,
                    isVideoOnlyAllowed = true,
                    rawMessage = errCtx.rawMessage
                )
                when (action) {
                    is DecoderFallbackAction.RetryWithMode -> {
                        android.widget.Toast.makeText(
                            context,
                            action.notice,
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        pendingFallbackPositionMs = savedPos
                        isDecoderRebuilding = true
                        activeDecoderMode = action.nextMode
                        decoderRebuildKey++
                    }
                    is DecoderFallbackAction.ShowFailure -> {
                        isBuffering = false
                        isPlaying = false
                        playbackFailure = action.diagnosis
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (latestIsUsingLibVlc) return
                isPlaying = playing
                if (playing) {
                    playbackFailure = null
                    fallbackController.recordSuccessfulStart()
                }
                if (!playing && exoPlayer.playbackState != Player.STATE_ENDED && seekCoordinator.pendingSeekTargetMs == null) {
                    val pos = exoPlayer.currentPosition
                    if (pos > 0) {
                        coroutineScope.launch {
                            repository.savePlaybackHistory(currentVideo, pos)
                        }
                    }
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (latestIsUsingLibVlc) return
                isPlayRequested = playWhenReady
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (latestIsUsingLibVlc) return
                if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                    seekCoordinator.onSeekDiscontinuity(newPosition.positionMs)
                    currentPositionMs = seekCoordinator.resolveDisplayPosition(newPosition.positionMs)
                    bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                    if (exoPlayer.playWhenReady && exoPlayer.playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
                        exoPlayer.play()
                    }
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (latestIsUsingLibVlc) return
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    com.example.audio.EqualizerManager.attachAudioSession(audioSessionId, currentEqualizerPreset)
                }
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    decodedVideoWidth = videoSize.width
                    decodedVideoHeight = videoSize.height
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // Only show spinner if actually buffering away from an active instant seek settle
                isBuffering = playbackState == Player.STATE_BUFFERING && seekCoordinator.pendingSeekTargetMs == null
                if (playbackState == Player.STATE_READY) {
                    val playerDur = exoPlayer.duration
                    if (playerDur > 0L && playerDur != C.TIME_UNSET) {
                        durationMs = playerDur
                    }
                    currentPositionMs = seekCoordinator.resolveDisplayPosition(exoPlayer.currentPosition)
                    isVideoEnded = false
                    isCountdownActive = false
                    if (exoPlayer.playWhenReady && !exoPlayer.isPlaying) {
                        exoPlayer.play()
                    }
                    val sessionId = exoPlayer.audioSessionId
                    if (sessionId != C.AUDIO_SESSION_ID_UNSET) {
                        com.example.audio.EqualizerManager.attachAudioSessionWithState(sessionId, audioEqState)
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    seekCoordinator.reset()
                    // Video completely finished: reset saved resume position to beginning
                    coroutineScope.launch {
                        repository.savePlaybackHistory(currentVideo, 0L)
                    }
                    if (latestEffectivePipMode) {
                        val targetNext = latestNextVideo
                        if (latestHasNext && targetNext != null) {
                            latestPlaySelectedVideo(targetNext)
                        } else {
                            exoPlayer.playWhenReady = false
                            isVideoEnded = true
                        }
                    } else {
                        isVideoEnded = true
                        if (hasNext) {
                            countdownSeconds = 5
                            isCountdownActive = true
                        }
                    }
                }
            }
        }

        exoPlayer.addListener(listener)

        onDispose {
            val wasRebuilding = isDecoderRebuilding
            if (!wasRebuilding && !latestIsUsingLibVlc) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val finalPos = if (exoPlayer.playbackState == Player.STATE_ENDED) 0L else exoPlayer.currentPosition
                coroutineScope.launch {
                    repository.savePlaybackHistory(latestCurrentVideo, finalPos)
                }
            }
            exoPlayer.removeListener(listener)
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            exoPlayer.release()
        }
    }

    // PURE BLACK AMOLED CONTAINER (NO GLASSMORPHISM)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
    ) {
        val surfaceModifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                val r = Rect(
                    bounds.left.toInt(),
                    bounds.top.toInt(),
                    bounds.right.toInt(),
                    bounds.bottom.toInt()
                )
                if (!r.isEmpty && r != videoSourceRectHint) {
                    videoSourceRectHint = r
                }
            }
            .onSizeChanged { size ->
                playerViewportWidth = size.width.toFloat()
                playerViewportHeight = size.height.toFloat()
                val (cx, cy) = clampZoomPan(
                    scale = videoScale,
                    panX = videoPanX,
                    panY = videoPanY,
                    viewportWidth = playerViewportWidth,
                    viewportHeight = playerViewportHeight
                )
                videoPanX = cx
                videoPanY = cy
            }
            .graphicsLayer {
                val s = if (hideOverlaysForPip) 1.0f else videoScale
                scaleX = s
                scaleY = s
                translationX = if (hideOverlaysForPip) 0f else videoPanX
                translationY = if (hideOverlaysForPip) 0f else videoPanY
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
            }

        if (!isUsingLibVlc) {
            // Primary Engine: AndroidX Media3 ExoPlayer View backed by TextureView for GPU Video Equalizer
            AndroidView(
                factory = { ctx ->
                    val inflated = android.view.LayoutInflater.from(ctx)
                        .inflate(com.example.R.layout.mix_player_texture_view, null, false) as PlayerView
                    inflated.apply {
                        player = if (isInBackgroundAudioMode) null else exoPlayer
                        useController = false
                        keepScreenOn = true
                        setKeepContentOnPlayerReset(true)
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        subtitleView?.visibility = android.view.View.GONE
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        this.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        activePlayerView = this
                        VideoEqualizerRenderer.applyToPlayerView(this, videoEqState)
                    }
                },
                update = { playerView ->
                    if (activePlayerView !== playerView) {
                        activePlayerView = playerView
                    }
                    val targetPlayer = if (isInBackgroundAudioMode) null else exoPlayer
                    if (playerView.player !== targetPlayer) {
                        playerView.player = targetPlayer
                    }
                    val targetKeepOn = !isInBackgroundAudioMode && (isPlaying || isBuffering)
                    if (playerView.keepScreenOn != targetKeepOn) {
                        playerView.keepScreenOn = targetKeepOn
                    }
                    if (playerView.subtitleView?.visibility != android.view.View.GONE) {
                        playerView.subtitleView?.visibility = android.view.View.GONE
                    }
                    val targetResize = when (resizeMode) {
                        ResizeModeOption.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        ResizeModeOption.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        ResizeModeOption.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                    if (playerView.resizeMode != targetResize) {
                        playerView.resizeMode = targetResize
                    }
                },
                onRelease = { view ->
                    VideoEqualizerRenderer.clearEffects(view)
                    activePlayerView = null
                },
                modifier = surfaceModifier
            )
        } else {
            // Universal Fallback Engine: VideoLAN LibVLC 3.6.5 (FFmpeg + dav1d + libvpx + MediaCodec)
            AndroidView(
                factory = { ctx ->
                    VLCVideoLayout(ctx).apply {
                        keepScreenOn = true
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        activeVlcLayout = this
                        if (!isInBackgroundAudioMode) {
                            vlcController?.attachVideoLayout(this)
                        }
                    }
                },
                update = { layout ->
                    if (activeVlcLayout !== layout) {
                        activeVlcLayout = layout
                    }
                    val targetKeepOn = !isInBackgroundAudioMode && (isPlaying || isBuffering)
                    if (layout.keepScreenOn != targetKeepOn) {
                        layout.keepScreenOn = targetKeepOn
                    }
                    if (!isInBackgroundAudioMode) {
                        vlcController?.let { ctrl ->
                            ctrl.attachVideoLayout(layout)
                            ctrl.applyResizeMode(resizeMode)
                        }
                    }
                },
                onRelease = {
                    activeVlcLayout = null
                    vlcController?.detachVideoLayout()
                },
                modifier = surfaceModifier
            )
        }

        // Styled Subtitle Overlay (hidden during PiP; external cue lookups isolated from root recomposition)
        if (!hideOverlaysForPip && subtitlesEnabled) {
            val activeSubtitleStyle = SubtitleStyleConfig(
                fontSizeSp = subtitleFontSizeSp,
                textColorHex = subtitleColorHex,
                bottomMarginPct = subtitleBottomOffsetPct,
                timingOffsetMs = subtitleTimingOffsetMs
            )
            PlayerSubtitleOverlay(
                activeExternalSubtitleSelected = activeExternalSubtitleSelected,
                externalSubtitleDoc = externalSubtitleDoc,
                activeEmbeddedCueText = activeEmbeddedCueText,
                positionMsProvider = remember { { currentPositionMs } },
                timingOffsetMs = subtitleTimingOffsetMs,
                styleConfig = activeSubtitleStyle,
                controlsVisible = controlsVisible && !isVideoEnded && !isAnyPrimaryOverlayOpen
            )
        }

        // Gesture Overlay (Hidden in PiP so floating video window stays completely clean)
        if (!hideOverlaysForPip) {
            PlayerGestureOverlay(
            isLocked = isLocked,
            seekSeconds = seekSeconds,
            zoomScaleProvider = { videoScale },
            isPlayingProvider = { activeIsPlaying() },
            onPinchTransform = { scaleDelta, prevCx, prevCy, currCx, currCy ->
                val result = calculatePinchTransform(
                    currentScale = videoScale,
                    currentPanX = videoPanX,
                    currentPanY = videoPanY,
                    scaleDelta = scaleDelta,
                    prevCentroidX = prevCx,
                    prevCentroidY = prevCy,
                    currCentroidX = currCx,
                    currCentroidY = currCy,
                    viewportWidth = playerViewportWidth,
                    viewportHeight = playerViewportHeight
                )
                videoScale = result.scale
                videoPanX = result.panX
                videoPanY = result.panY
                zoomIndicatorController.showAndRestartTimer()
            },
            onPanDelta = { dx, dy ->
                val (clampedX, clampedY) = clampZoomPan(
                    scale = videoScale,
                    panX = videoPanX + dx,
                    panY = videoPanY + dy,
                    viewportWidth = playerViewportWidth,
                    viewportHeight = playerViewportHeight
                )
                videoPanX = clampedX
                videoPanY = clampedY
                if (videoScale > 1.01f) {
                    zoomIndicatorController.showAndRestartTimer()
                }
            },
            onResetZoom = {
                videoScale = 1.0f
                videoPanX = 0f
                videoPanY = 0f
                zoomIndicatorController.showAndRestartTimer()
            },
            onHorizontalSeekStart = {
                wasPlayingBeforeSwipe = activeIsPlaying() || (!isUsingLibVlc && exoPlayer.playWhenReady)
                if (activeIsPlaying()) {
                    activePause()
                }
                if (!isUsingLibVlc) {
                    exoPlayer.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
                }
                val playerDur = activeDurationMs()
                val safeTotal = when {
                    playerDur > 0L && playerDur != C.TIME_UNSET -> playerDur
                    durationMs > 0L -> durationMs
                    else -> currentVideo.durationMs.coerceAtLeast(1000L)
                }
                val startPos = activeCurrentPositionMs().coerceIn(0L, safeTotal)
                lastSwipePreviewSeekAtMs = android.os.SystemClock.uptimeMillis()
                lastSwipePreviewSeekPosMs = startPos
                startPos to safeTotal
            },
            onHorizontalSeekUpdate = { targetMs, _ ->
                currentPositionMs = targetMs
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastSwipePreviewSeekAtMs >= 110L &&
                    kotlin.math.abs(targetMs - lastSwipePreviewSeekPosMs) >= 250L
                ) {
                    lastSwipePreviewSeekAtMs = now
                    lastSwipePreviewSeekPosMs = targetMs
                    val clamped = seekCoordinator.markDirectSeek(
                        targetMs = targetMs,
                        durationMs = activeDurationMs(),
                        fallbackDurationMs = currentVideo.durationMs
                    )
                    activeSeekTo(clamped)
                }
            },
            onHorizontalSeekEnd = { finalTargetMs ->
                isVideoEnded = false
                isCountdownActive = false
                if (!isUsingLibVlc) {
                    exoPlayer.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
                }
                val finalTarget = seekCoordinator.markDirectSeek(
                    targetMs = finalTargetMs,
                    durationMs = activeDurationMs(),
                    fallbackDurationMs = currentVideo.durationMs
                )
                activeSeekTo(finalTarget)
                currentPositionMs = finalTarget
                lastSwipePreviewSeekPosMs = -1L
                if (wasPlayingBeforeSwipe) {
                    activePlay()
                }
            },
            onSingleTap = {
                if (!isGestureActive) {
                    controlsVisible = !controlsVisible
                }
            },
            onDoubleTapSeek = { isForward ->
                performStepSeek(isForward)
            },
            onCenterDoubleTapPlayPause = {
                if (activeIsPlaying()) activePause() else activePlay()
            },
            onHoldSpeedStart = {
                if (!isHoldSpeedActive && !isLocked && !isVideoEnded) {
                    isHoldSpeedActive = true
                    applyActivePlaybackSpeed(2.0f)
                }
            },
            onHoldSpeedEnd = {
                if (isHoldSpeedActive) {
                    isHoldSpeedActive = false
                    applyActivePlaybackSpeed(playbackSpeed)
                }
            },
            onGestureActiveChanged = { isGestureActive = it },
            onNativeVolumeChanged = { state, increased ->
                if (increased && !state.isEffectivelyMuted && isMuted) {
                    isMuted = false
                    if (isUsingLibVlc) {
                        vlcController?.setMuted(false)
                    } else {
                        exoPlayer.volume = 1f
                    }
                }
            }
            )
        }

        // Floating Auto-Hide Zoom Indicator (hides overlay after 2500ms without resetting video zoom)
        AutoHideZoomIndicator(
            controller = zoomIndicatorController,
            zoomLabelTenths = zoomLabelTenths,
            canDisplay = !hideOverlaysForPip,
            onResetClick = {
                videoScale = 1.0f
                videoPanX = 0f
                videoPanY = 0f
                zoomIndicatorController.showAndRestartTimer()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        )



        // Full-Screen Controls Overlay: Kept mounted across overlay popups; position ticks isolated in leaf nodes
        if (!hideOverlaysForPip) {
            PlayerControlsOverlay(
            video = currentVideo,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            currentPositionMs = 0L,
            durationMs = 0L,
            bufferedPositionMs = 0L,
            positionMsProvider = remember { { currentPositionMs } },
            durationMsProvider = remember { { durationMs } },
            bufferedPositionMsProvider = remember { { bufferedPositionMs } },
            isMuted = isMuted,
            isLocked = isLocked,
            playbackSpeed = playbackSpeed,
            isFullscreen = isFullscreen,
            hasPrevious = hasPrevious,
            hasNext = hasNext,
            controlsVisible = controlsVisible && !isVideoEnded && !isGestureActive && !isAnyPrimaryOverlayOpen,
            seekSeconds = seekSeconds,
            showScreenshotButton = true,
            isCapturingScreenshot = isCapturingScreenshot,
            onTakeScreenshot = onTakeScreenshotClick,
            showEqualizerButton = true,
            isEqualizerActive = !videoEqState.isDefault || !audioEqState.isDefault,
            onOpenEqualizer = {
                controlsInteractionTick++
                showEqualizerDialog = true
            },
            seekPreviewThumbnailProvider = seekPreviewProvider,
            seekPreviewAspectRatio = seekPreviewAspectRatio,
            onPlayPause = {
                controlsInteractionTick++
                if (activeIsPlaying()) activePause() else activePlay()
            },
            onSeekRewind = {
                controlsInteractionTick++
                performStepSeek(false)
            },
            onSeekForward = {
                controlsInteractionTick++
                performStepSeek(true)
            },
            onScrubStateChanged = { scrubbing ->
                isProgressScrubbing = scrubbing
                controlsInteractionTick++
                if (!isUsingLibVlc) {
                    exoPlayer.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
                }
            },
            onSeekTo = { pos ->
                val target = seekCoordinator.markDirectSeek(
                    targetMs = pos,
                    durationMs = activeDurationMs(),
                    fallbackDurationMs = currentVideo.durationMs
                )
                isVideoEnded = false
                isCountdownActive = false
                activeSeekTo(target)
                currentPositionMs = target
            },
            onSeekFinished = {
                isProgressScrubbing = false
                wasPlayingBeforeScrub = false
                controlsVisible = false
            },
            onPrevious = {
                if (hasPrevious) {
                    val prev = playlist[currentPlaylistIndex - 1]
                    playSelectedVideo(prev)
                } else {
                    activeSeekTo(0)
                }
            },
            onNext = {
                if (hasNext && nextVideo != null) {
                    playSelectedVideo(nextVideo)
                }
            },
            onToggleMute = {
                isMuted = !isMuted
                if (isUsingLibVlc) {
                    vlcController?.setMuted(isMuted)
                } else {
                    exoPlayer.volume = if (isMuted) 0f else 1f
                }
            },
            abRepeatState = abRepeatState,
            onToggleABRepeat = {
                controlsInteractionTick++
                val transition = abRepeatState.nextOnTap(
                    currentPosMs = activeCurrentPositionMs(),
                    durationMs = activeDurationMs()
                )
                abRepeatState = transition.nextState
                transition.seekTargetMs?.let { targetA ->
                    lastAbLoopSeekAtMs[0] = android.os.SystemClock.uptimeMillis()
                    activeSeekTo(targetA)
                    currentPositionMs = targetA
                }
                android.widget.Toast.makeText(
                    context,
                    transition.message,
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onToggleLock = {
                isLocked = !isLocked
                controlsVisible = true
            },
            isBackgroundPlayActive = backgroundAudioActive,
            onToggleBackgroundPlay = {
                val newState = !backgroundAudioActive
                com.example.data.preferences.AppPreferences.setBackgroundAudio(context, newState)
                val toastMsg = if (newState) strings.backgroundPlayToastOn else strings.backgroundPlayToastOff
                android.widget.Toast.makeText(context, toastMsg, android.widget.Toast.LENGTH_SHORT).show()
            },
            onToggleFullscreen = {
                isFullscreen = !isFullscreen
            },
            onToggleOrientation = {
                activity?.let { act ->
                    act.requestedOrientation = if (isLandscape) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    }
                }
            },
            onOpenTrimmer = { showTrimmerDialog = true },
            onOpenPlaylist = { showPlaylistSheet = true },
            onOpenAudioTracks = { showAudioTracksDialog = true },
            onOpenSpeedSelector = { showSpeedSelector = true },
            onOpenMoreOptions = { showMoreOptionsSheet = true },
            onEnterPiP = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && PipController.supportsPictureInPicture(context)) {
                    val wasPlayingNow = activeIsPlaying() || (!isUsingLibVlc && exoPlayer.playWhenReady)
                    isEnteringPipTransition = true
                    wasInPipSession = true
                    controlsVisible = false
                    showTrimmerDialog = false
                    showSpeedSelector = false
                    showMoreOptionsSheet = false
                    showPlaylistSheet = false

                    showAudioTracksDialog = false
                    showSubtitleSettingsPanel = false
                    showSleepTimerPanel = false
                    showVideoInfoDialog = false
                    showEqualizerDialog = false
                    val params = buildPipParamsNow()
                    if (params != null) {
                        try {
                            val entered = activity?.enterPictureInPictureMode(params) ?: false
                            if (!entered) {
                                isEnteringPipTransition = false
                                wasInPipSession = false
                            } else if (wasPlayingNow && !activeIsPlaying() && !isVideoEnded) {
                                activePlay()
                            }
                        } catch (_: Exception) {
                            isEnteringPipTransition = false
                            wasInPipSession = false
                        }
                    } else {
                        isEnteringPipTransition = false
                        wasInPipSession = false
                    }
                } else {
                    android.widget.Toast.makeText(
                        context,
                        strings.pipNotSupported,
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onBack = {
                activity?.let { act ->
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    val insetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
                    insetsController.show(WindowInsetsCompat.Type.statusBars())
                    insetsController.show(WindowInsetsCompat.Type.navigationBars())
                    val isDarkTheme = com.example.ui.theme.getThemeColors(
                        com.example.data.preferences.AppPreferences.theme.value,
                        isSystemDarkForBars
                    ).isDark
                    insetsController.isAppearanceLightStatusBars = !isDarkTheme
                    insetsController.isAppearanceLightNavigationBars = !isDarkTheme
                }
                val savedPos = if (isVideoEnded) 0L else activeCurrentPositionMs()
                coroutineScope.launch {
                    repository.savePlaybackHistory(currentVideo, savedPos)
                }
                onBack()
            }
            )
        }

        // END OF VIDEO / PLAYLIST OVERLAY (Pure Black Minimal, Hidden in PiP and when any primary overlay is open)
        if (!hideOverlaysForPip && isVideoEnded && !isAnyPrimaryOverlayOpen) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEE000000))
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                val isLandscapeEndOverlay = maxWidth > maxHeight
                val endOverlayCardModifier = if (isLandscapeEndOverlay) {
                    // Landscape 16:9: Constrain Next Video panel strictly to the red-marked area in Reference Image 3 (~48% width, centered)
                    val cardWidth = minOf(maxWidth * 0.48f, 400.dp).coerceAtLeast(280.dp)
                    Modifier.width(cardWidth)
                } else {
                    // Portrait 9:16: Keep existing layout completely unchanged
                    Modifier
                        .widthIn(min = 280.dp, max = 480.dp)
                        .fillMaxWidth()
                }

                if (hasNext && nextVideo != null) {
                    // Next Video in Playlist Overlay
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = endOverlayCardModifier
                            .panel3DEnter()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF141416))
                            .border(1.dp, Color(0xFF28282C), RoundedCornerShape(20.dp))
                            .padding(horizontal = 20.dp, vertical = 24.dp)
                            .testTag("next_video_overlay_card")
                    ) {
                        Text(
                            text = strings.formatNextVideoIn(countdownSeconds),
                            color = MixBlue,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = nextVideo.title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "${nextVideo.resolution} • ${nextVideo.formattedDuration}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    isCountdownActive = false
                                    activeSeekTo(0)
                                    activePlay()
                                    isVideoEnded = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF1E2024),
                                    contentColor = Color.White
                                ),
                                border = BorderStroke(1.dp, Color(0xFF333842)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Replay,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.replay,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Button(
                                onClick = { playSelectedVideo(nextVideo) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MixBlue,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.playNow,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                } else {
                    // End of Playlist Overlay
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = endOverlayCardModifier
                            .panel3DEnter()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF141416))
                            .border(1.dp, Color(0xFF28282C), RoundedCornerShape(20.dp))
                            .padding(horizontal = 20.dp, vertical = 24.dp)
                    ) {
                        Text(
                            text = strings.endOfPlaylist,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = strings.endOfPlaylistDesc,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    activeSeekTo(0)
                                    activePlay()
                                    isVideoEnded = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF1E2024),
                                    contentColor = Color.White
                                ),
                                border = BorderStroke(1.dp, Color(0xFF333842)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Replay,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.replay,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Button(
                                onClick = {
                                    val first = playlist.firstOrNull() ?: currentVideo
                                    playSelectedVideo(first)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MixBlue,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Replay,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.replayAll,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // DECODER / FORMAT ERROR DIAGNOSTIC OVERLAY (Never silently leaves a black screen)
        val activeFailure = playbackFailure
        if (!hideOverlaysForPip && activeFailure != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF0000000))
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(min = 280.dp, max = 480.dp)
                        .panel3DEnter()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF141416))
                        .border(1.dp, Color(0xFF28282C), RoundedCornerShape(20.dp))
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                ) {
                    Text(
                        text = activeFailure.title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = activeFailure.reason,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = listOfNotNull(
                            strings.formatContainerLabel(activeFailure.containerLabel),
                            activeFailure.failingMime?.let { "MIME: $it" }
                        ).joinToString(" • "),
                        color = MixBlue,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    if (activeBackend != VideoEngineBackend.LIBVLC_SW_FFMPEG) {
                        Button(
                            onClick = {
                                switchToLibVlcFallback(
                                    targetBackend = VideoEngineBackend.LIBVLC_SW_FFMPEG,
                                    resumePosMs = currentPositionMs.coerceAtLeast(0L),
                                    notice = strings.switchingFfmpegDecoder
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MixBlue, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .press3D(style = Press3DStyle.BUTTON)
                                .height(48.dp)
                        ) {
                            Text(strings.switchToFfmpegSoftware, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (!isUsingLibVlc &&
                        activeFailure.canContinueWithoutAudio &&
                        activeDecoderMode != DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED
                    ) {
                        OutlinedButton(
                            onClick = {
                                playbackFailure = null
                                fallbackController.forceMode(DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED)
                                pendingFallbackPositionMs = currentPositionMs.coerceAtLeast(0L)
                                isDecoderRebuilding = true
                                activeDecoderMode = DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED
                                decoderRebuildKey++
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MixBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .press3D(style = Press3DStyle.BUTTON)
                                .height(48.dp)
                        ) {
                            Text(strings.playVideoWithoutAudio, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                playbackFailure = null
                                onBack()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF333842)),
                            modifier = Modifier
                                .weight(1f)
                                .press3D(style = Press3DStyle.BUTTON)
                                .height(48.dp)
                        ) {
                            Text(strings.back, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        if (hasNext && nextVideo != null) {
                            Button(
                                onClick = { playSelectedVideo(nextVideo) },
                                colors = ButtonDefaults.buttonColors(containerColor = MixBlue, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .height(48.dp)
                            ) {
                                Text(strings.nextVideo, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Dialogs & Bottom Sheets (Hidden when in PiP mode)
        if (!hideOverlaysForPip) {
            if (showTrimmerDialog) {
                VideoTrimmerDialog(
                    video = currentVideo,
                    totalDurationMs = durationMs,
                    currentPositionMs = currentPositionMs,
                    onSeekTo = { activeSeekTo(it) },
                    onDismiss = { showTrimmerDialog = false }
                )
            }

            if (showSpeedSelector) {
                PlaybackSpeedBottomSheet(
                    playbackSpeed = playbackSpeed,
                    onSpeedSelected = { speed ->
                        playbackSpeed = speed
                        isHoldSpeedActive = false
                        applyActivePlaybackSpeed(speed)
                        showSpeedSelector = false
                    },
                    onDismiss = { showSpeedSelector = false }
                )
            }

            if (showMoreOptionsSheet) {
                MoreOptionsBottomSheet(
                    playbackSpeed = playbackSpeed,
                    onSpeedSelected = { speed ->
                        playbackSpeed = speed
                        isHoldSpeedActive = false
                        applyActivePlaybackSpeed(speed)
                        showMoreOptionsSheet = false
                    },
                    isLooping = isLooping,
                    onToggleLoop = { loop ->
                        isLooping = loop
                        exoPlayer.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        vlcController?.setLooping(loop)
                    },
                    resizeMode = resizeMode,
                    onResizeModeSelected = { mode ->
                        resizeMode = mode
                        vlcController?.applyResizeMode(mode)
                        showMoreOptionsSheet = false
                    },
                    onOpenAudioTracks = { showAudioTracksDialog = true },
                    onOpenSubtitles = { showSubtitleSettingsPanel = true },
                    onOpenSleepTimer = { showSleepTimerPanel = true },
                    sleepTimerBadgeText = if (sleepTimerState.isActive) {
                        SleepTimerManager.formatRemainingTime(sleepTimerState.remainingMs)
                    } else {
                        null
                    },
                    onOpenVideoInfo = { showVideoInfoDialog = true },
                    onDeleteVideo = if (onDeleteVideo != null) { { showDeleteConfirmation = true } } else null,
                    onDismiss = { showMoreOptionsSheet = false }
                )
            }

            if (showSubtitleSettingsPanel) {
                val baseTracks = if (isUsingLibVlc) embeddedVlcSubtitleTracks else embeddedExoSubtitleTracks
                val allSubtitleTracks = remember(
                    subtitlesEnabled,
                    activeExternalSubtitleSelected,
                    externalSubtitleDoc,
                    baseTracks,
                    strings.subtitleOff
                ) {
                    buildList {
                        add(
                            SubtitleTrackOption(
                                id = "off",
                                label = strings.subtitleOff,
                                isSelected = !subtitlesEnabled,
                                isOff = true
                            )
                        )
                        externalSubtitleDoc?.let { extDoc ->
                            add(
                                SubtitleTrackOption(
                                    id = "external",
                                    label = extDoc.displayName,
                                    isExternal = true,
                                    isSelected = subtitlesEnabled && activeExternalSubtitleSelected
                                )
                            )
                        }
                        addAll(
                            baseTracks.map { t ->
                                t.copy(isSelected = subtitlesEnabled && !activeExternalSubtitleSelected && t.isSelected)
                            }
                        )
                    }
                }
                SubtitleSettingsPanel(
                    subtitlesEnabled = subtitlesEnabled,
                    onToggleSubtitles = { enabled ->
                        com.example.data.preferences.AppPreferences.setSubtitlesEnabled(context, enabled)
                        if (!enabled) {
                            MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, false)
                            vlcController?.selectSubtitleTrack(-1)
                            activeEmbeddedCueText = null
                        } else if (!activeExternalSubtitleSelected) {
                            MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, true)
                        }
                    },
                    tracks = allSubtitleTracks,
                    onSelectTrack = { track -> selectSubtitleTrack(track) },
                    onLoadExternalSubtitle = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
                    styleConfig = SubtitleStyleConfig(
                        fontSizeSp = subtitleFontSizeSp,
                        textColorHex = subtitleColorHex,
                        bottomMarginPct = subtitleBottomOffsetPct,
                        timingOffsetMs = subtitleTimingOffsetMs
                    ),
                    onFontSizeChange = { sizeSp ->
                        com.example.data.preferences.AppPreferences.setSubtitleFontSizeSp(context, sizeSp)
                    },
                    onColorChange = { hex ->
                        com.example.data.preferences.AppPreferences.setSubtitleColorHex(context, hex)
                    },
                    onBottomPositionChange = { pct ->
                        com.example.data.preferences.AppPreferences.setSubtitleBottomOffsetPct(context, pct)
                    },
                    onTimingOffsetChange = { offsetMs ->
                        subtitleTimingOffsetMs = offsetMs
                    },
                    onDismiss = { showSubtitleSettingsPanel = false }
                )
            }

            if (showSleepTimerPanel) {
                VideoSleepTimerPanel(
                    onTimerStarted = { mins ->
                        android.widget.Toast.makeText(
                            context,
                            strings.sleepTimerSetFmt.format(mins),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    },
                    onDismiss = { showSleepTimerPanel = false }
                )
            }

            if (showVideoInfoDialog) {
                VideoInformationDialog(
                    video = currentVideo,
                    liveStreams = liveStreamInfo,
                    activeDecoderLabel = if (isUsingLibVlc) {
                        activeBackend.detailLabel
                    } else {
                        "${activeBackend.badgeLabel} • ${activeDecoderMode.detailLabel}"
                    },
                    onDismiss = { showVideoInfoDialog = false },
                    playerGlassStyle = true
                )
            }

            if (showDeleteConfirmation) {
                com.example.ui.components.DeleteConfirmationDialog(
                    title = strings.deleteVideoQuestion,
                    message = strings.formatDeleteVideoMessage(currentVideo.title),
                    onConfirm = {
                        showDeleteConfirmation = false
                        onDeleteVideo?.invoke(currentVideo)
                    },
                    onDismiss = { showDeleteConfirmation = false },
                    playerGlassStyle = true
                )
            }

            if (showAudioTracksDialog) {
                AudioTrackSelectionDialog(
                    tracks = availableAudioTracks,
                    onSelectTrack = { track -> selectAudioTrack(track) },
                    onDismiss = { showAudioTracksDialog = false }
                )
            }

            if (showPlaylistSheet) {
                VideoPlaylistBottomSheet(
                    currentVideo = currentVideo,
                    playlist = playlist,
                    onVideoSelected = { selected ->
                        playSelectedVideo(selected)
                    },
                    onDismiss = { showPlaylistSheet = false }
                )
            }

            if (showEqualizerDialog) {
                PlayerEqualizerDialog(
                    videoState = videoEqState,
                    audioState = audioEqState,
                    customVideoPresets = customVideoPresets,
                    customAudioPresets = customAudioPresets,
                    onVideoStateChange = { updated -> videoEqState = updated },
                    onAudioStateChange = { updated -> audioEqState = updated },
                    onResetVideo = { videoEqState = VideoEqualizerState() },
                    onResetAudio = { audioEqState = AudioEqualizerState.forPreset(com.example.data.preferences.AppPreferences.DEFAULT_EQUALIZER) },
                    onSaveVideoPreset = { presetName ->
                        val snapshot = videoEqState
                        videoEqState = snapshot.copy(presetName = presetName)
                        coroutineScope.launch {
                            customVideoPresets = withContext(Dispatchers.IO) {
                                CustomEqualizerPresetStore.saveVideoPreset(context, presetName, snapshot)
                            }
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.equalizer_preset_saved),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onDeleteVideoPreset = { presetName ->
                        if (videoEqState.presetName.equals(presetName, ignoreCase = true)) {
                            videoEqState = videoEqState.copy(presetName = VideoEqualizerState.CUSTOM_PRESET_NAME)
                        }
                        coroutineScope.launch {
                            customVideoPresets = withContext(Dispatchers.IO) {
                                CustomEqualizerPresetStore.deleteVideoPreset(context, presetName)
                            }
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.equalizer_preset_deleted),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onSaveAudioPreset = { presetName ->
                        val snapshot = audioEqState
                        audioEqState = snapshot.copy(presetName = presetName)
                        coroutineScope.launch {
                            customAudioPresets = withContext(Dispatchers.IO) {
                                CustomEqualizerPresetStore.saveAudioPreset(context, presetName, snapshot)
                            }
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.equalizer_preset_saved),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onDeleteAudioPreset = { presetName ->
                        if (audioEqState.presetName.equals(presetName, ignoreCase = true)) {
                            audioEqState = audioEqState.copy(presetName = AudioEqualizerState.CUSTOM_PRESET_NAME)
                        }
                        coroutineScope.launch {
                            customAudioPresets = withContext(Dispatchers.IO) {
                                CustomEqualizerPresetStore.deleteAudioPreset(context, presetName)
                            }
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.equalizer_preset_deleted),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onDismiss = { showEqualizerDialog = false }
                )
            }
        }
    }
}

internal enum class StopTransitionAction {
    KEEP_IN_PIP,
    ENTER_BACKGROUND_AUDIO,
    PAUSE_PLAYBACK
}

internal fun isScreenInteractive(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
    return pm?.isInteractive ?: true
}

internal fun resolveStopTransitionAction(
    isInPip: Boolean,
    wasInPipSession: Boolean,
    backgroundAudioActive: Boolean,
    isScreenInteractive: Boolean
): StopTransitionAction {
    if (isInPip) return StopTransitionAction.KEEP_IN_PIP
    if (wasInPipSession) {
        return if (backgroundAudioActive && !isScreenInteractive) {
            StopTransitionAction.ENTER_BACKGROUND_AUDIO
        } else {
            StopTransitionAction.PAUSE_PLAYBACK
        }
    }
    return if (backgroundAudioActive) {
        StopTransitionAction.ENTER_BACKGROUND_AUDIO
    } else {
        StopTransitionAction.PAUSE_PLAYBACK
    }
}

internal fun resolvePipClosedAction(
    backgroundAudioActive: Boolean,
    isScreenInteractive: Boolean
): StopTransitionAction {
    return if (backgroundAudioActive && !isScreenInteractive) {
        StopTransitionAction.ENTER_BACKGROUND_AUDIO
    } else {
        StopTransitionAction.PAUSE_PLAYBACK
    }
}

internal fun shouldPauseVideoOnStop(
    isInPip: Boolean,
    wasInPipSession: Boolean,
    backgroundAudioActive: Boolean
): Boolean {
    if (isInPip) return false
    if (wasInPipSession) return true
    return !backgroundAudioActive
}
