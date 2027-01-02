package com.example.ui.vault

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.playback.DecoderFallbackAction
import com.example.playback.DecoderFallbackController
import com.example.playback.DecoderPlaybackMode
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
import com.example.playback.AudioEqualizerState
import com.example.playback.CustomEqualizerPresetStore
import com.example.playback.StereoBalanceAudioProcessor
import com.example.playback.VideoEngineBackend
import com.example.playback.VideoEngineCoordinator
import com.example.playback.VideoEqualizerState
import com.example.security.VaultMediaItem
import com.example.ui.components.VideoInformationDialog
import com.example.ui.components.VideoSleepTimerPanel
import com.example.ui.language.LocalAppStrings
import com.example.ui.player.ABRepeatState
import com.example.ui.player.PlayerEqualizerDialog
import com.example.ui.player.VideoEqualizerRenderer
import com.example.ui.player.AutoHideZoomIndicator
import com.example.ui.player.AudioTrackItem
import com.example.ui.player.AudioTrackSelectionDialog
import com.example.playback.AudioEqPreset
import com.example.playback.VideoEqPreset
import com.example.ui.player.PlayerSubtitleOverlay
import com.example.ui.player.MoreOptionsBottomSheet
import com.example.ui.player.PlaybackSpeedBottomSheet
import com.example.ui.player.PlayerControlsOverlay
import com.example.ui.player.PlayerGestureOverlay
import com.example.ui.player.ResizeModeOption
import com.example.ui.player.SeekCoordinator
import com.example.ui.player.SeekPreviewThumbnailProvider
import com.example.ui.player.SubtitleOverlay
import com.example.ui.player.SubtitleSettingsPanel
import com.example.ui.player.VideoPlaylistBottomSheet
import com.example.ui.player.calculatePinchTransform
import com.example.ui.player.clampZoomPan
import com.example.ui.player.rememberZoomIndicatorController
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun configureFullscreenPlayerDialogWindow(window: android.view.Window) {
    window.volumeControlStream = android.media.AudioManager.STREAM_MUSIC
    window.addFlags(
        WindowManager.LayoutParams.FLAG_SECURE or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
    )
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
    @Suppress("DEPRECATION")
    run {
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
    }
    window.setLayout(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )
    WindowCompat.setDecorFitsSystemWindows(window, false)
    val lp = window.attributes
    lp.width = ViewGroup.LayoutParams.MATCH_PARENT
    lp.height = ViewGroup.LayoutParams.MATCH_PARENT
    lp.gravity = android.view.Gravity.FILL
    lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        lp.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        // Prevent WindowManager from shifting/clipping the Dialog frame downward when statusBars/navigationBars appear
        lp.fitInsetsTypes = 0
        lp.fitInsetsSides = 0
    }
    window.attributes = lp
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
    }
}

internal fun resolveVaultStatusBarVisible(
    controlsVisible: Boolean,
    isAudioMode: Boolean,
    isAnyOverlayOpen: Boolean,
    isGestureActive: Boolean,
    hasPlaybackError: Boolean
): Boolean = !hasPlaybackError && !isGestureActive && (controlsVisible || isAudioMode || isAnyOverlayOpen)

internal fun resolveVaultNavBarVisible(
    controlsVisible: Boolean,
    isAudioMode: Boolean,
    isAnyOverlayOpen: Boolean,
    isFullscreen: Boolean,
    isLandscape: Boolean,
    hasPlaybackError: Boolean
): Boolean = !hasPlaybackError && !isFullscreen && !isLandscape && (controlsVisible || isAudioMode || isAnyOverlayOpen)

private fun VaultMediaItem.toVideoItem(
    uri: String,
    path: String,
    width: Int = 0,
    height: Int = 0,
    durationOverrideMs: Long = 0L
): VideoItem = VideoItem(
    id = id.hashCode().toLong(),
    uri = uri,
    title = title,
    displayName = title,
    durationMs = if (durationOverrideMs > 0L) durationOverrideMs else durationMs,
    sizeBytes = sizeBytes,
    width = if (width > 0) width else this.width,
    height = if (height > 0) height else this.height,
    dateAdded = dateAdded,
    path = path,
    bucketId = "private_vault",
    bucketName = "Private Folder"
)

@OptIn(UnstableApi::class)
@Composable
internal fun VaultVideoPlayerDialog(
    item: VaultMediaItem,
    file: File,
    videoPlaylist: List<VaultMediaItem>,
    isSwitchingVideo: Boolean = false,
    onSelectVideo: (VaultMediaItem) -> Unit,
    onDeleteItem: (VaultMediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val coroutineScope = rememberCoroutineScope()
    val seekSeconds by AppPreferences.seekSeconds.collectAsState()
    val subtitlesEnabled by AppPreferences.subtitlesEnabled.collectAsState()
    val subtitleFontSizeSp by AppPreferences.subtitleFontSizeSp.collectAsState()
    val subtitleColorHex by AppPreferences.subtitleColorHex.collectAsState()
    val subtitleBottomOffsetPct by AppPreferences.subtitleBottomOffsetPct.collectAsState()
    val sleepTimerState by SleepTimerManager.state.collectAsState()

    val fileUriString = remember(item.id, file.absolutePath) { Uri.fromFile(file).toString() }
    val fileNameHint = remember(item.title, file.absolutePath) {
        MediaFormatCatalog.resolveFileNameHint(
            displayName = item.title,
            path = file.absolutePath,
            title = item.title,
            uri = fileUriString
        )
    }

    val engineCoordinator = remember(item.id, file.absolutePath) { VideoEngineCoordinator() }
    var activeBackend by remember(item.id, file.absolutePath) {
        mutableStateOf(engineCoordinator.selectInitialBackend(fileNameHint))
    }
    val isUsingLibVlc = activeBackend != VideoEngineBackend.MEDIA3_EXOPLAYER
    var vlcController by remember(item.id, file.absolutePath) {
        mutableStateOf<LibVlcVideoPlayerController?>(null)
    }
    val fallbackController = remember(item.id, file.absolutePath) { DecoderFallbackController() }
    var activeMode by remember(item.id, file.absolutePath) { mutableStateOf(DecoderPlaybackMode.HARDWARE_PREFERRED) }
    var rebuildKey by remember(item.id, file.absolutePath) { mutableIntStateOf(0) }
    var resumePosMs by remember(item.id, file.absolutePath) { mutableLongStateOf(0L) }
    var playbackError by remember(item.id, file.absolutePath) { mutableStateOf<PlaybackFailureDiagnosis?>(null) }

    // Real video & UI state matching VideoPlayerScreen
    val seekCoordinator = remember(item.id, file.absolutePath) { SeekCoordinator() }
    var isPlaying by remember(item.id, file.absolutePath) { mutableStateOf(true) }
    var isBuffering by remember(item.id, file.absolutePath) { mutableStateOf(false) }
    var currentPositionMs by remember(item.id, file.absolutePath) { mutableLongStateOf(0L) }
    var durationMs by remember(item.id, file.absolutePath) { mutableLongStateOf(item.durationMs) }
    var bufferedPositionMs by remember(item.id, file.absolutePath) { mutableLongStateOf(0L) }
    var videoWidth by remember(item.id, file.absolutePath) { mutableIntStateOf(0) }
    var videoHeight by remember(item.id, file.absolutePath) { mutableIntStateOf(0) }

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsInteractionTick by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isHoldSpeedActive by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(false) }
    var abRepeatState by remember(item.id, file.absolutePath) { mutableStateOf(ABRepeatState()) }
    val latestABRepeatState by rememberUpdatedState(abRepeatState)
    val lastAbLoopSeekAtMs = remember { longArrayOf(0L) }
    var isVaultScrubbing by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var isAudioMode by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableStateOf(ResizeModeOption.FIT) }
    var isGestureActive by remember { mutableStateOf(false) }

    // Pinch-to-zoom state
    var videoScale by remember(item.id, file.absolutePath) { mutableFloatStateOf(1.0f) }
    var videoPanX by remember(item.id, file.absolutePath) { mutableFloatStateOf(0f) }
    var videoPanY by remember(item.id, file.absolutePath) { mutableFloatStateOf(0f) }
    var viewportWidth by remember { mutableFloatStateOf(0f) }
    var viewportHeight by remember { mutableFloatStateOf(0f) }
    val zoomIndicatorController = rememberZoomIndicatorController()
    val zoomLabelTenths = (videoScale * 10f).roundToInt()

    // Modals & Subtitle state
    var subtitleTimingOffsetMs by remember(item.id, file.absolutePath) { mutableLongStateOf(0L) }
    var externalSubtitleDoc by remember(item.id, file.absolutePath) { mutableStateOf<SubtitleDocument?>(null) }
    var embeddedExoSubtitleTracks by remember(item.id, file.absolutePath) { mutableStateOf<List<SubtitleTrackOption>>(emptyList()) }
    var embeddedVlcSubtitleTracks by remember(item.id, file.absolutePath) { mutableStateOf<List<SubtitleTrackOption>>(emptyList()) }
    var activeExternalSubtitleSelected by remember(item.id, file.absolutePath) { mutableStateOf(false) }
    var activeEmbeddedCueText by remember(item.id, file.absolutePath) { mutableStateOf<String?>(null) }

    var showSpeedSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showAudioTrackDialog by remember { mutableStateOf(false) }
    var showSubtitleSettingsPanel by remember { mutableStateOf(false) }
    var showSleepTimerPanel by remember { mutableStateOf(false) }
    var showVideoInfoDialog by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var videoEqState by remember { mutableStateOf(VideoEqualizerState()) }
    var audioEqState by remember {
        mutableStateOf(AudioEqualizerState.forPreset(AppPreferences.equalizerPreset.value))
    }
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
    var vaultPlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var vaultVlcLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }
    var audioTracks by remember(item.id, file.absolutePath) { mutableStateOf<List<AudioTrackItem>>(emptyList()) }

    var wasPlayingBeforeSwipe by remember { mutableStateOf(false) }
    var wasPlayingBeforeScrub by remember { mutableStateOf(false) }
    var lastSwipePreviewSeekAtMs by remember { mutableLongStateOf(0L) }
    var lastSwipePreviewSeekPosMs by remember { mutableLongStateOf(-1L) }
    var lastSwitchTriggerAtMs by remember { mutableLongStateOf(0L) }

    val currentIsLooping by rememberUpdatedState(isLooping)
    val currentPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val currentIsHoldSpeedActive by rememberUpdatedState(isHoldSpeedActive)

    // Reset transient overlays and gesture states cleanly when switching to a different private video
    LaunchedEffect(item.id, file.absolutePath) {
        isHoldSpeedActive = false
        isGestureActive = false
        showSpeedSheet = false
        showMoreSheet = false
        showPlaylistSheet = false
        showAudioTrackDialog = false
        showSubtitleSettingsPanel = false
        showSleepTimerPanel = false
        showVideoInfoDialog = false
        showEqualizerDialog = false
        playbackError = null
        controlsVisible = true
        controlsInteractionTick++
    }

    val exoPlayer = remember(item.id, file.absolutePath, rebuildKey) {
        MixVideoPlayerEngine.buildVideoPlayer(
            context = context,
            mode = activeMode,
            excludedDecoderNames = fallbackController.excludedDecoderNames,
            enableSubtitles = AppPreferences.subtitlesEnabled.value,
            stereoBalanceProcessor = stereoBalanceProcessor
        ).apply {
            setSeekParameters(SeekParameters.CLOSEST_SYNC)
            if (!isUsingLibVlc) {
                val mediaItem = MixVideoPlayerEngine.createMediaItem(
                    uriString = fileUriString,
                    fileNameHint = fileNameHint
                )
                setMediaItem(mediaItem, resumePosMs.coerceAtLeast(0L))
                setPlaybackSpeed(playbackSpeed)
                volume = if (isMuted) 0f else 1f
                repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                prepare()
                playWhenReady = true
            }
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
                        AppPreferences.setSubtitlesEnabled(context, true)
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

    fun activeIsPlaying(): Boolean = if (isUsingLibVlc) vlcController?.isPlaying == true else exoPlayer.isPlaying
    fun activeCurrentPositionMs(): Long = if (isUsingLibVlc) vlcController?.currentPositionMs ?: currentPositionMs else exoPlayer.currentPosition.coerceAtLeast(0L)
    fun activeDurationMs(): Long = if (isUsingLibVlc) vlcController?.durationMs ?: durationMs else exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: durationMs

    fun activePlay() {
        if (isUsingLibVlc) vlcController?.play() else exoPlayer.play()
        isPlaying = true
    }

    fun activePause() {
        if (isUsingLibVlc) vlcController?.pause() else exoPlayer.pause()
        isPlaying = false
    }

    fun activeSeekTo(targetMs: Long) {
        if (isUsingLibVlc) {
            vlcController?.seekTo(targetMs)
        } else {
            exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            exoPlayer.seekTo(targetMs)
        }
    }

    fun applySpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        if (isUsingLibVlc) vlcController?.setSpeed(clamped) else exoPlayer.setPlaybackSpeed(clamped)
    }

    fun applyMute(muted: Boolean) {
        isMuted = muted
        if (isUsingLibVlc) vlcController?.setMuted(muted) else exoPlayer.volume = if (muted) 0f else 1f
    }

    fun performStepSeek(isForward: Boolean) {
        val deltaMs = (if (isForward) 1L else -1L) * (seekSeconds * 1000L)
        val target = seekCoordinator.computeStepSeekTarget(
            playerCurrentPosMs = activeCurrentPositionMs(),
            durationMs = activeDurationMs(),
            fallbackDurationMs = item.durationMs,
            deltaMs = deltaMs
        )
        val wasPlaying = activeIsPlaying() || (!isUsingLibVlc && exoPlayer.playWhenReady)
        activeSeekTo(target)
        currentPositionMs = target
        if (wasPlaying) {
            activePlay()
        }
    }

    val currentIndex = remember(videoPlaylist, item.id) {
        videoPlaylist.indexOfFirst { it.id == item.id }
    }
    val hasPrevious = currentIndex > 0
    val hasNext = currentIndex in 0 until videoPlaylist.lastIndex

    fun triggerVideoSwitch(target: VaultMediaItem) {
        if (isSwitchingVideo || target.id == item.id) return
        val now = SystemClock.uptimeMillis()
        if (now - lastSwitchTriggerAtMs < 250L) return
        lastSwitchTriggerAtMs = now
        onSelectVideo(target)
    }

    // Sync LibVLC lifecycle when fallback switches away from Media3
    DisposableEffect(item.id, file.absolutePath, activeBackend) {
        if (!isUsingLibVlc) {
            onDispose {}
        } else {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            val useSwOnly = activeBackend == VideoEngineBackend.LIBVLC_SW_FFMPEG
            val controller = LibVlcVideoPlayerController(
                context = context,
                useSoftwareOnly = useSwOnly,
                callbacks = LibVlcPlaybackCallbacks(
                    onStateChanged = { playing, buffering ->
                        isPlaying = playing
                        isBuffering = buffering
                        if (playing) {
                            playbackError = null
                            engineCoordinator.markSucceeded(activeBackend)
                        }
                    },
                    onTimeAndLength = { posMs, durMs ->
                        val resolvedPos = seekCoordinator.resolveDisplayPosition(posMs)
                        val abState = latestABRepeatState
                        if (!isVaultScrubbing && abState.shouldLoopAt(resolvedPos)) {
                            val now = SystemClock.uptimeMillis()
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
                            videoWidth = w
                            videoHeight = h
                        }
                    },
                    onTracksUpdated = { tracks, _ ->
                        audioTracks = tracks
                    },
                    onEnded = {
                        if (currentIsLooping) {
                            activeSeekTo(0L)
                            activePlay()
                        } else {
                            isPlaying = false
                        }
                    },
                    onError = { reason, failingCodec, _ ->
                        val next = engineCoordinator.nextFallbackBackendAfterFailure(activeBackend)
                        if (next == VideoEngineBackend.LIBVLC_SW_FFMPEG) {
                            resumePosMs = currentPositionMs.coerceAtLeast(0L)
                            activeBackend = next
                        } else {
                            val ext = MediaFormatCatalog.extractExtension(fileNameHint)
                            val spec = MediaFormatCatalog.findContainerByExtension(ext)
                            playbackError = PlaybackFailureDiagnosis(
                                category = com.example.playback.FailureCategory.VIDEO_DECODER_UNSUPPORTED,
                                title = strings.formatCannotPlayVideo(spec?.name ?: ext.uppercase().ifBlank { strings.unknown }),
                                reason = strings.formatDualEngineAttempted(reason),
                                failingMime = failingCodec,
                                containerLabel = spec?.name ?: ext.uppercase().ifBlank { strings.unknown },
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
            controller.setMuted(isMuted)
            controller.setSpeed(if (currentIsHoldSpeedActive) 2.0f else currentPlaybackSpeed)
            vlcController = controller
            controller.openAndPlay(
                uriString = fileUriString,
                displayHint = fileNameHint,
                startPositionMs = resumePosMs.coerceAtLeast(0L)
            )
            onDispose {
                if (vlcController === controller) {
                    vlcController = null
                }
                controller.release()
            }
        }
    }

    // ExoPlayer listener & disposal
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (isUsingLibVlc) return
                isBuffering = playbackState == Player.STATE_BUFFERING
                val dur = exoPlayer.duration
                if (dur > 0L && dur != C.TIME_UNSET) {
                    durationMs = dur
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (isUsingLibVlc) return
                isPlaying = playing
                if (playing) {
                    playbackError = null
                    fallbackController.recordSuccessfulStart()
                }
            }

            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                val joined = cueGroup.cues
                    .mapNotNull { it.text?.toString()?.trim()?.takeIf { t -> t.isNotBlank() } }
                    .joinToString("\n")
                    .takeIf { it.isNotBlank() }
                activeEmbeddedCueText = joined
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (isUsingLibVlc) return
                val list = mutableListOf<AudioTrackItem>()
                val textList = mutableListOf<SubtitleTrackOption>()
                for ((gIdx, group) in tracks.groups.withIndex()) {
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val rawLang = (fmt.language ?: "").trim()
                            val displayLang = if (rawLang.isNotBlank() && !rawLang.equals("und", ignoreCase = true)) {
                                runCatching { Locale.forLanguageTag(rawLang).displayLanguage }.getOrNull()
                                    ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                    ?: rawLang.uppercase(Locale.US)
                            } else {
                                strings.formatTrackNumber(list.size + 1)
                            }
                            list.add(
                                AudioTrackItem(
                                    trackIndex = i,
                                    mediaTrackGroup = group.mediaTrackGroup,
                                    language = displayLang,
                                    displayName = fmt.label?.takeIf { it.isNotBlank() } ?: displayLang,
                                    channelInfo = if (fmt.channelCount > 0) "${fmt.channelCount}ch" else "",
                                    isSelected = group.isTrackSelected(i),
                                    languageCode = rawLang
                                )
                            )
                        }
                    } else if (group.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val rawLang = (fmt.language ?: "").trim()
                            val hasRealLang = rawLang.isNotBlank() && !rawLang.equals("und", ignoreCase = true)
                            val displayLang = if (hasRealLang) {
                                runCatching { Locale.forLanguageTag(rawLang).displayLanguage }.getOrNull()
                                    ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                    ?: rawLang.uppercase(Locale.US)
                            } else {
                                "Subtitle ${textList.size + 1}"
                            }
                            textList.add(
                                SubtitleTrackOption(
                                    id = "exo_${gIdx}_$i",
                                    label = fmt.label?.takeIf { it.isNotBlank() } ?: displayLang,
                                    languageCode = if (hasRealLang) rawLang.lowercase(Locale.US) else "",
                                    isSelected = group.isTrackSelected(i) && !activeExternalSubtitleSelected,
                                    trackIndex = i,
                                    groupIndex = gIdx
                                )
                            )
                        }
                    }
                }
                audioTracks = list
                embeddedExoSubtitleTracks = textList

                val unsupportedMime = MixVideoPlayerEngine.findUnsupportedVideoMime(tracks)
                if (unsupportedMime != null) {
                    val next = engineCoordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.MEDIA3_EXOPLAYER)
                    if (next != null) {
                        resumePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        activeBackend = next
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isUsingLibVlc) return
                val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val errCtx = MixVideoPlayerEngine.extractErrorDetails(error)
                val isContainerOrVideoError =
                    errCtx.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                        errCtx.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                        errCtx.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                        errCtx.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                        errCtx.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        errCtx.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                        errCtx.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
                if (isContainerOrVideoError) {
                    val nextEngine = engineCoordinator.nextFallbackBackendAfterFailure(VideoEngineBackend.MEDIA3_EXOPLAYER)
                    if (nextEngine != null) {
                        resumePosMs = savedPos
                        activeBackend = nextEngine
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
                    fileNameOrUri = item.title.ifBlank { file.name },
                    hasSoftwareDecoderForMime = caps.hasSoftwareDecoder,
                    hasAlternateDecoderForMime = (caps.hardwareDecoders.size + caps.softwareDecoders.size) > 1,
                    isVideoOnlyAllowed = true,
                    rawMessage = errCtx.rawMessage
                )
                when (action) {
                    is DecoderFallbackAction.RetryWithMode -> {
                        resumePosMs = savedPos
                        activeMode = action.nextMode
                        rebuildKey++
                    }
                    is DecoderFallbackAction.ShowFailure -> {
                        playbackError = action.diagnosis
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            exoPlayer.release()
        }
    }

    // Register shared SleepTimerManager video pause hook
    DisposableEffect(exoPlayer) {
        SleepTimerManager.registerVideoPauseCallback("vault_video_player") {
            activePause()
        }
        onDispose {
            SleepTimerManager.unregisterVideoPauseCallback("vault_video_player")
        }
    }

    // Position ticker for ExoPlayer (skips unchanged writes and slows down when paused)
    LaunchedEffect(exoPlayer, isUsingLibVlc) {
        while (!isUsingLibVlc) {
            val playing = exoPlayer.isPlaying
            if (playing || currentPositionMs == 0L) {
                val resolvedPos = seekCoordinator.resolveDisplayPosition(exoPlayer.currentPosition.coerceAtLeast(0L))
                val abState = latestABRepeatState
                if (!isVaultScrubbing && abState.shouldLoopAt(resolvedPos)) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastAbLoopSeekAtMs[0] >= 400L) {
                        lastAbLoopSeekAtMs[0] = now
                        val pointA = abState.pointAMs!!
                        activeSeekTo(pointA)
                        if (currentPositionMs != pointA) currentPositionMs = pointA
                    }
                } else if (currentPositionMs != resolvedPos) {
                    currentPositionMs = resolvedPos
                }
                val dur = exoPlayer.duration
                if (dur > 0L && dur != C.TIME_UNSET && durationMs != dur) durationMs = dur
                val nextBuf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                if (bufferedPositionMs != nextBuf) bufferedPositionMs = nextBuf
            }
            val nextDelay = when {
                !playing -> 500L
                subtitlesEnabled && activeExternalSubtitleSelected -> 180L
                else -> 250L
            }
            delay(nextDelay)
        }
    }

    // Real-time Video & Audio Equalizer updates inside Private Vault Player
    LaunchedEffect(audioEqState, exoPlayer, isUsingLibVlc) {
        stereoBalanceProcessor.setBalance(audioEqState.balance)
        if (!isUsingLibVlc) {
            val sid = exoPlayer.audioSessionId
            if (sid != C.AUDIO_SESSION_ID_UNSET && sid > 0) {
                com.example.audio.EqualizerManager.attachAudioSessionWithState(sid, audioEqState)
            }
        }
    }

    LaunchedEffect(videoEqState, vaultPlayerView, vaultVlcLayout, isUsingLibVlc) {
        val targetView: View? = if (isUsingLibVlc) vaultVlcLayout else vaultPlayerView
        VideoEqualizerRenderer.applyToPlayerView(targetView, videoEqState)
    }

    // Auto-hide controls cleanly during playback (never hides when locked, audio mode, or any panel/dialog open)
    val isAnyVaultOverlayOpen = showSpeedSheet || showMoreSheet || showPlaylistSheet ||
        showAudioTrackDialog || showSubtitleSettingsPanel || showSleepTimerPanel ||
        showVideoInfoDialog || showEqualizerDialog
    LaunchedEffect(controlsVisible, isPlaying, isLocked, isAudioMode, controlsInteractionTick, isAnyVaultOverlayOpen, isSwitchingVideo) {
        if (controlsVisible && isPlaying && !isLocked && !isAudioMode && !isAnyVaultOverlayOpen && !isSwitchingVideo) {
            delay(3500L)
            controlsVisible = false
        }
    }

    // Allow rotation only while vault video player is open; restore portrait & system bars on exit
    DisposableEffect(activity) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.statusBars())
                controller.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    val currentVideoItem = remember(item, fileUriString, videoWidth, videoHeight, durationMs) {
        item.toVideoItem(
            uri = fileUriString,
            path = item.originalFolderLabel.ifBlank { "Private Folder" },
            width = videoWidth,
            height = videoHeight,
            durationOverrideMs = durationMs
        )
    }
    val vaultPreviewAspectRatio = if (videoWidth > 0 && videoHeight > 0) {
        videoWidth.toFloat() / videoHeight.toFloat()
    } else {
        16f / 9f
    }
    val seekPreviewProvider = remember(fileUriString) {
        SeekPreviewThumbnailProvider(
            context = context,
            videoUriString = fileUriString,
            initialDurationMs = item.durationMs,
            initialVideoWidth = videoWidth,
            initialVideoHeight = videoHeight
        )
    }
    LaunchedEffect(seekPreviewProvider) {
        snapshotFlow {
            Triple(durationMs.coerceAtLeast(item.durationMs), videoWidth, videoHeight)
        }.collect { (dur, w, h) ->
            seekPreviewProvider.updateVideoMetadata(
                durationMs = dur,
                videoWidth = w,
                videoHeight = h
            )
        }
    }
    LaunchedEffect(seekPreviewProvider, isAnyVaultOverlayOpen) {
        seekPreviewProvider.setPrewarmPaused(isAnyVaultOverlayOpen)
    }
    DisposableEffect(seekPreviewProvider) {
        onDispose {
            seekPreviewProvider.release()
        }
    }
    val mappedPlaylist = remember(videoPlaylist) {
        videoPlaylist.map { entry ->
            entry.toVideoItem(
                uri = "vault://${entry.id}",
                path = entry.originalFolderLabel.ifBlank { "Private Folder" }
            )
        }
    }

    val effectiveResizeMode = when {
        resizeMode == ResizeModeOption.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        resizeMode == ResizeModeOption.ZOOM || isFullscreen -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    Dialog(
        onDismissRequest = {
            when {
                showVideoInfoDialog -> {
                    showVideoInfoDialog = false
                    controlsVisible = true
                    controlsInteractionTick++
                }
                showSubtitleSettingsPanel -> {
                    showSubtitleSettingsPanel = false
                    controlsVisible = true
                    controlsInteractionTick++
                }
                showSleepTimerPanel -> {
                    showSleepTimerPanel = false
                    controlsVisible = true
                    controlsInteractionTick++
                }
                showAudioTrackDialog -> {
                    showAudioTrackDialog = false
                    controlsVisible = true
                    controlsInteractionTick++
                }
                showPlaylistSheet -> {
                    showPlaylistSheet = false
                    controlsVisible = true
                    controlsInteractionTick++
                }
                showMoreSheet -> {
                    showMoreSheet = false
                    controlsVisible = true
                    controlsInteractionTick++
                }
                showSpeedSheet -> {
                    showSpeedSheet = false
                    controlsVisible = true
                    controlsInteractionTick++
                }
                else -> onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn
        )
    ) {
        // Strictly enforce FLAG_SECURE, full-bleed window bounds, cutout support & dynamic bars on the Dialog's own Window!
        val dialogView = LocalView.current
        val isLandscapeNow = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val shouldShowDialogStatusBar = resolveVaultStatusBarVisible(
            controlsVisible = controlsVisible,
            isAudioMode = isAudioMode,
            isAnyOverlayOpen = isAnyVaultOverlayOpen,
            isGestureActive = isGestureActive,
            hasPlaybackError = playbackError != null
        )
        val shouldShowDialogNavBar = resolveVaultNavBarVisible(
            controlsVisible = controlsVisible,
            isAudioMode = isAudioMode,
            isAnyOverlayOpen = isAnyVaultOverlayOpen,
            isFullscreen = isFullscreen,
            isLandscape = isLandscapeNow,
            hasPlaybackError = playbackError != null
        )
        val lastDialogStatusBarVisible = remember(dialogView) { arrayOfNulls<Boolean>(1) }
        val lastDialogNavBarVisible = remember(dialogView) { arrayOfNulls<Boolean>(1) }

        DisposableEffect(dialogView) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                configureFullscreenPlayerDialogWindow(window)
                val ctrl = WindowCompat.getInsetsController(window, dialogView)
                ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctrl.isAppearanceLightStatusBars = false
                ctrl.isAppearanceLightNavigationBars = false
            }
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                com.example.ui.player.PlayerBrightnessHelper.restoreSystemBrightness(window)
            }
        }
        LaunchedEffect(dialogView, shouldShowDialogStatusBar, shouldShowDialogNavBar) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
            val statusChanged = lastDialogStatusBarVisible[0] != shouldShowDialogStatusBar
            val navChanged = lastDialogNavBarVisible[0] != shouldShowDialogNavBar
            if (!statusChanged && !navChanged) return@LaunchedEffect
            val ctrl = WindowCompat.getInsetsController(window, dialogView)
            if (statusChanged) {
                lastDialogStatusBarVisible[0] = shouldShowDialogStatusBar
                if (shouldShowDialogStatusBar) {
                    ctrl.show(WindowInsetsCompat.Type.statusBars())
                } else {
                    ctrl.hide(WindowInsetsCompat.Type.statusBars())
                }
            }
            if (navChanged) {
                lastDialogNavBarVisible[0] = shouldShowDialogNavBar
                if (shouldShowDialogNavBar) {
                    ctrl.show(WindowInsetsCompat.Type.navigationBars())
                } else {
                    ctrl.hide(WindowInsetsCompat.Type.navigationBars())
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack)
                .onSizeChanged { sz ->
                    viewportWidth = sz.width.toFloat()
                    viewportHeight = sz.height.toFloat()
                }
        ) {
            // Video Surface (hidden cleanly when in Audio-Only Mode)
            if (!isAudioMode) {
                val transformModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = videoScale
                        scaleY = videoScale
                        translationX = videoPanX
                        translationY = videoPanY
                    }

                if (!isUsingLibVlc) {
                    AndroidView(
                        factory = { ctx ->
                            val inflated = android.view.LayoutInflater.from(ctx)
                                .inflate(com.example.R.layout.mix_player_texture_view, null, false) as PlayerView
                            inflated.apply {
                                player = exoPlayer
                                useController = false
                                keepScreenOn = true
                                setShowNextButton(false)
                                setShowPreviousButton(false)
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                setKeepContentOnPlayerReset(true)
                                subtitleView?.visibility = View.GONE
                                this.resizeMode = effectiveResizeMode
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                vaultPlayerView = this
                                VideoEqualizerRenderer.applyToPlayerView(this, videoEqState)
                            }
                        },
                        update = { pv ->
                            if (vaultPlayerView !== pv) vaultPlayerView = pv
                            if (pv.player !== exoPlayer) pv.player = exoPlayer
                            if (pv.useController) pv.useController = false
                            if (pv.resizeMode != effectiveResizeMode) pv.resizeMode = effectiveResizeMode
                            if (pv.subtitleView?.visibility != View.GONE) pv.subtitleView?.visibility = View.GONE
                        },
                        onRelease = { pv ->
                            VideoEqualizerRenderer.clearEffects(pv)
                            vaultPlayerView = null
                        },
                        modifier = transformModifier
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            VLCVideoLayout(ctx).apply {
                                keepScreenOn = true
                                vaultVlcLayout = this
                                vlcController?.attachVideoLayout(this)
                            }
                        },
                        update = { layout ->
                            if (vaultVlcLayout !== layout) vaultVlcLayout = layout
                            if (layout.keepScreenOn != isPlaying) layout.keepScreenOn = isPlaying
                            vlcController?.attachVideoLayout(layout)
                        },
                        onRelease = { layout ->
                            VideoEqualizerRenderer.clearEffects(layout)
                            vaultVlcLayout = null
                            vlcController?.detachVideoLayout()
                        },
                        modifier = transformModifier
                    )
                }
            } else {
                // In-Vault Secure Audio-Only Mode
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PureBlack)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(MixBlue.copy(alpha = 0.16f))
                            .border(1.5.dp, MixBlue, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = strings.audioMode,
                            tint = MixBlue,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.privateAudioModeActive,
                        color = MixBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (!isAudioMode && subtitlesEnabled) {
                val styleCfg = SubtitleStyleConfig(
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
                    styleConfig = styleCfg,
                    controlsVisible = controlsVisible && !isAnyVaultOverlayOpen
                )
            }

            // Full Gesture Overlay (identical double-tap seek, 2x hold, swipe brightness/volume/seek, pinch-zoom)
            if (playbackError == null && !isSwitchingVideo) {
                PlayerGestureOverlay(
                    isLocked = isLocked,
                    seekSeconds = seekSeconds,
                    zoomScaleProvider = { videoScale },
                    isPlayingProvider = { activeIsPlaying() },
                    onPinchTransform = { scaleDelta, prevCx, prevCy, currCx, currCy ->
                        if (!isAudioMode) {
                            val result = calculatePinchTransform(
                                currentScale = videoScale,
                                currentPanX = videoPanX,
                                currentPanY = videoPanY,
                                scaleDelta = scaleDelta,
                                prevCentroidX = prevCx,
                                prevCentroidY = prevCy,
                                currCentroidX = currCx,
                                currCentroidY = currCy,
                                viewportWidth = viewportWidth,
                                viewportHeight = viewportHeight
                            )
                            videoScale = result.scale
                            videoPanX = result.panX
                            videoPanY = result.panY
                            zoomIndicatorController.showAndRestartTimer()
                        }
                    },
                    onPanDelta = { dx, dy ->
                        if (!isAudioMode) {
                            val (cx, cy) = clampZoomPan(
                                scale = videoScale,
                                panX = videoPanX + dx,
                                panY = videoPanY + dy,
                                viewportWidth = viewportWidth,
                                viewportHeight = viewportHeight
                            )
                            videoPanX = cx
                            videoPanY = cy
                            if (videoScale > 1.01f) {
                                zoomIndicatorController.showAndRestartTimer()
                            }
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
                        if (activeIsPlaying()) activePause()
                        val dur = activeDurationMs().coerceAtLeast(1000L)
                        val startPos = activeCurrentPositionMs().coerceIn(0L, dur)
                        lastSwipePreviewSeekAtMs = SystemClock.uptimeMillis()
                        lastSwipePreviewSeekPosMs = startPos
                        startPos to dur
                    },
                    onHorizontalSeekUpdate = { targetMs, _ ->
                        currentPositionMs = targetMs
                        val now = SystemClock.uptimeMillis()
                        if (now - lastSwipePreviewSeekAtMs >= 90L && abs(targetMs - lastSwipePreviewSeekPosMs) >= 250L) {
                            lastSwipePreviewSeekAtMs = now
                            lastSwipePreviewSeekPosMs = targetMs
                            val clamped = seekCoordinator.markDirectSeek(targetMs, activeDurationMs(), item.durationMs)
                            activeSeekTo(clamped)
                        }
                    },
                    onHorizontalSeekEnd = { finalTargetMs ->
                        val clamped = seekCoordinator.markDirectSeek(finalTargetMs, activeDurationMs(), item.durationMs)
                        activeSeekTo(clamped)
                        currentPositionMs = clamped
                        lastSwipePreviewSeekPosMs = -1L
                        if (wasPlayingBeforeSwipe) activePlay()
                    },
                    onSingleTap = {
                        if (!isGestureActive) controlsVisible = !controlsVisible
                    },
                    onDoubleTapSeek = { isForward ->
                        performStepSeek(isForward)
                    },
                    onCenterDoubleTapPlayPause = {
                        if (activeIsPlaying()) activePause() else activePlay()
                    },
                    onHoldSpeedStart = {
                        if (!isHoldSpeedActive && !isLocked) {
                            isHoldSpeedActive = true
                            applySpeed(2.0f)
                        }
                    },
                    onHoldSpeedEnd = {
                        if (isHoldSpeedActive) {
                            isHoldSpeedActive = false
                            applySpeed(playbackSpeed)
                        }
                    },
                    onGestureActiveChanged = { isGestureActive = it },
                    onNativeVolumeChanged = { state, increased ->
                        if (increased && !state.isEffectivelyMuted && isMuted) {
                            applyMute(false)
                        }
                    },
                    modifier = Modifier.testTag("vault_player_gesture_overlay")
                )
            }

            // Floating Auto-Hide Zoom Indicator (hides overlay after 2500ms without resetting video zoom)
            AutoHideZoomIndicator(
                controller = zoomIndicatorController,
                zoomLabelTenths = zoomLabelTenths,
                canDisplay = !isAudioMode,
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

            // Identical Mix Video PlayerControlsOverlay (kept mounted; faded when any panel overlay is open)
            PlayerControlsOverlay(
                video = currentVideoItem,
                isPlaying = isPlaying,
                isBuffering = isBuffering || isSwitchingVideo,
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
                controlsVisible = (controlsVisible || isAudioMode) && !isGestureActive && !isAnyVaultOverlayOpen && playbackError == null,
                snapHidden = isAnyVaultOverlayOpen,
                seekSeconds = seekSeconds,
                isBackgroundPlayActive = isAudioMode,
                showTrimmerButton = false,
                showPipButton = false,
                showScreenshotButton = false,
                showEqualizerButton = true,
                isEqualizerActive = !videoEqState.isDefault || !audioEqState.isDefault,
                onOpenEqualizer = {
                    controlsInteractionTick++
                    showSpeedSheet = false
                    showMoreSheet = false
                    showPlaylistSheet = false
                    showAudioTrackDialog = false
                    showSubtitleSettingsPanel = false
                    showSleepTimerPanel = false
                    showVideoInfoDialog = false
                    showEqualizerDialog = true
                },
                seekPreviewThumbnailProvider = seekPreviewProvider,
                seekPreviewAspectRatio = vaultPreviewAspectRatio,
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
                    isVaultScrubbing = scrubbing
                    controlsInteractionTick++
                    if (scrubbing) {
                        wasPlayingBeforeScrub = false
                    }
                },
                onSeekTo = { pos ->
                    val target = seekCoordinator.markDirectSeek(pos, activeDurationMs(), item.durationMs)
                    activeSeekTo(target)
                    currentPositionMs = target
                },
                onSeekFinished = {
                    isVaultScrubbing = false
                    controlsVisible = true
                    controlsInteractionTick++
                },
                onPrevious = {
                    controlsInteractionTick++
                    if (hasPrevious) {
                        triggerVideoSwitch(videoPlaylist[currentIndex - 1])
                    } else {
                        activeSeekTo(0L)
                        currentPositionMs = 0L
                    }
                },
                onNext = {
                    controlsInteractionTick++
                    if (hasNext) {
                        triggerVideoSwitch(videoPlaylist[currentIndex + 1])
                    }
                },
                onToggleMute = {
                    controlsInteractionTick++
                    applyMute(!isMuted)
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
                        lastAbLoopSeekAtMs[0] = SystemClock.uptimeMillis()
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
                    val nextLocked = !isLocked
                    isLocked = nextLocked
                    if (nextLocked) {
                        showSpeedSheet = false
                        showMoreSheet = false
                        showPlaylistSheet = false
                        showAudioTrackDialog = false
                        showSubtitleSettingsPanel = false
                        showSleepTimerPanel = false
                        showVideoInfoDialog = false
                        showEqualizerDialog = false
                    }
                    controlsVisible = true
                    controlsInteractionTick++
                },
                onToggleFullscreen = {
                    controlsInteractionTick++
                    isFullscreen = !isFullscreen
                },
                onToggleOrientation = {
                    controlsInteractionTick++
                    activity?.let { act ->
                        val isCurrentlyLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                        act.requestedOrientation = if (isCurrentlyLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                    }
                },
                onToggleBackgroundPlay = {
                    controlsInteractionTick++
                    isAudioMode = !isAudioMode
                    controlsVisible = true
                },
                onOpenTrimmer = {},
                onOpenPlaylist = {
                    controlsInteractionTick++
                    showSpeedSheet = false
                    showMoreSheet = false
                    showAudioTrackDialog = false
                    showVideoInfoDialog = false
                    showPlaylistSheet = true
                },
                onOpenAudioTracks = {
                    controlsInteractionTick++
                    showSpeedSheet = false
                    showMoreSheet = false
                    showPlaylistSheet = false
                    showVideoInfoDialog = false
                    showAudioTrackDialog = true
                },
                onOpenSpeedSelector = {
                    controlsInteractionTick++
                    showMoreSheet = false
                    showPlaylistSheet = false
                    showAudioTrackDialog = false
                    showVideoInfoDialog = false
                    showSpeedSheet = true
                },
                onOpenMoreOptions = {
                    controlsInteractionTick++
                    showSpeedSheet = false
                    showPlaylistSheet = false
                    showAudioTrackDialog = false
                    showVideoInfoDialog = false
                    showMoreSheet = true
                },
                onBack = onDismiss,
                modifier = Modifier.testTag("vault_player_controls_overlay")
            )

            // Playback loading overlay while decrypting next/prev vault video
            if (isSwitchingVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MixBlue, strokeWidth = 3.dp)
                }
            }

            // Playback Failure Diagnosis Overlay (preserves existing FFmpeg fallback & mute-video options)
            playbackError?.let { failure ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xEE000000))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .panel3DEnter()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF141416))
                            .border(1.dp, Color(0xFF28282C), RoundedCornerShape(18.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp)
                    ) {
                        Text(
                            text = failure.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = failure.reason,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (activeBackend != VideoEngineBackend.LIBVLC_SW_FFMPEG) {
                            Button(
                                onClick = {
                                    playbackError = null
                                    resumePosMs = currentPositionMs.coerceAtLeast(0L)
                                    engineCoordinator.forceBackend(VideoEngineBackend.LIBVLC_SW_FFMPEG)
                                    activeBackend = VideoEngineBackend.LIBVLC_SW_FFMPEG
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(strings.switchToFfmpegSoftware, textAlign = TextAlign.Center)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (!isUsingLibVlc && failure.canContinueWithoutAudio) {
                            OutlinedButton(
                                onClick = {
                                    playbackError = null
                                    fallbackController.forceMode(DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED)
                                    activeMode = DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED
                                    rebuildKey++
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(strings.playVideoWithoutAudio, color = Color.White, textAlign = TextAlign.Center)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .press3D(style = Press3DStyle.BUTTON)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(strings.close, color = Color.White, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            // All floating panels & dialogs MUST live inside the Dialog's own Window so they render
            // cleanly on top of the video surface with FLAG_SECURE and proper system bar insets.
            if (showVideoInfoDialog) {
                VideoInformationDialog(
                    video = currentVideoItem,
                    activeDecoderLabel = activeBackend.badgeLabel,
                    onDismiss = {
                        showVideoInfoDialog = false
                        controlsVisible = true
                        controlsInteractionTick++
                    },
                    playerGlassStyle = true
                )
            }

            if (showSpeedSheet) {
                PlaybackSpeedBottomSheet(
                    playbackSpeed = playbackSpeed,
                    onSpeedSelected = { speed ->
                        playbackSpeed = speed
                        if (!isHoldSpeedActive) applySpeed(speed)
                    },
                    onDismiss = {
                        showSpeedSheet = false
                        controlsVisible = true
                        controlsInteractionTick++
                    }
                )
            }

            if (showMoreSheet) {
                MoreOptionsBottomSheet(
                    playbackSpeed = playbackSpeed,
                    onSpeedSelected = { speed ->
                        playbackSpeed = speed
                        if (!isHoldSpeedActive) applySpeed(speed)
                    },
                    isLooping = isLooping,
                    onToggleLoop = { loop ->
                        isLooping = loop
                        if (!isUsingLibVlc) {
                            exoPlayer.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        }
                    },
                    resizeMode = resizeMode,
                    onResizeModeSelected = { mode ->
                        resizeMode = mode
                        isFullscreen = mode == ResizeModeOption.ZOOM
                    },
                    onOpenAudioTracks = {
                        showMoreSheet = false
                        showAudioTrackDialog = true
                    },
                    onOpenSubtitles = {
                        showMoreSheet = false
                        showSubtitleSettingsPanel = true
                    },
                    onOpenSleepTimer = {
                        showMoreSheet = false
                        showSleepTimerPanel = true
                    },
                    sleepTimerBadgeText = if (sleepTimerState.isActive) {
                        SleepTimerManager.formatRemainingTime(sleepTimerState.remainingMs)
                    } else {
                        null
                    },
                    onOpenVideoInfo = {
                        showMoreSheet = false
                        showVideoInfoDialog = true
                    },
                    onDeleteVideo = {
                        showMoreSheet = false
                        onDeleteItem(item)
                    },
                    onDismiss = {
                        showMoreSheet = false
                        controlsVisible = true
                        controlsInteractionTick++
                    }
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
                        AppPreferences.setSubtitlesEnabled(context, enabled)
                        if (!enabled) {
                            MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, false)
                            vlcController?.selectSubtitleTrack(-1)
                            activeEmbeddedCueText = null
                        } else if (!activeExternalSubtitleSelected) {
                            MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, true)
                        }
                    },
                    tracks = allSubtitleTracks,
                    onSelectTrack = { track ->
                        when {
                            track.isOff -> {
                                activeExternalSubtitleSelected = false
                                activeEmbeddedCueText = null
                                AppPreferences.setSubtitlesEnabled(context, false)
                                MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, false)
                                vlcController?.selectSubtitleTrack(-1)
                                embeddedExoSubtitleTracks = embeddedExoSubtitleTracks.map { it.copy(isSelected = false) }
                            }
                            track.isExternal -> {
                                activeExternalSubtitleSelected = true
                                activeEmbeddedCueText = null
                                AppPreferences.setSubtitlesEnabled(context, true)
                                MixVideoPlayerEngine.setSubtitlesEnabled(exoPlayer, false)
                                vlcController?.selectSubtitleTrack(-1)
                                embeddedExoSubtitleTracks = embeddedExoSubtitleTracks.map { it.copy(isSelected = false) }
                            }
                            isUsingLibVlc -> {
                                activeExternalSubtitleSelected = false
                                activeEmbeddedCueText = null
                                AppPreferences.setSubtitlesEnabled(context, true)
                                vlcController?.selectSubtitleTrack(track.trackIndex)
                            }
                            else -> {
                                activeExternalSubtitleSelected = false
                                AppPreferences.setSubtitlesEnabled(context, true)
                                val targetGroup = exoPlayer.currentTracks.groups.getOrNull(track.groupIndex)
                                if (targetGroup != null && targetGroup.type == C.TRACK_TYPE_TEXT &&
                                    track.trackIndex in 0 until targetGroup.length
                                ) {
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                        .setOverrideForType(
                                            TrackSelectionOverride(
                                                targetGroup.mediaTrackGroup,
                                                track.trackIndex
                                            )
                                        )
                                        .build()
                                    embeddedExoSubtitleTracks = embeddedExoSubtitleTracks.map {
                                        it.copy(isSelected = it.id == track.id)
                                    }
                                }
                            }
                        }
                    },
                    onLoadExternalSubtitle = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
                    styleConfig = SubtitleStyleConfig(
                        fontSizeSp = subtitleFontSizeSp,
                        textColorHex = subtitleColorHex,
                        bottomMarginPct = subtitleBottomOffsetPct,
                        timingOffsetMs = subtitleTimingOffsetMs
                    ),
                    onFontSizeChange = { AppPreferences.setSubtitleFontSizeSp(context, it) },
                    onColorChange = { AppPreferences.setSubtitleColorHex(context, it) },
                    onBottomPositionChange = { AppPreferences.setSubtitleBottomOffsetPct(context, it) },
                    onTimingOffsetChange = { subtitleTimingOffsetMs = it },
                    onDismiss = {
                        showSubtitleSettingsPanel = false
                        controlsVisible = true
                        controlsInteractionTick++
                    }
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
                    onDismiss = {
                        showSleepTimerPanel = false
                        controlsVisible = true
                        controlsInteractionTick++
                    }
                )
            }

            if (showPlaylistSheet) {
                VideoPlaylistBottomSheet(
                    currentVideo = mappedPlaylist.getOrNull(currentIndex) ?: currentVideoItem,
                    playlist = mappedPlaylist,
                    onVideoSelected = { selected ->
                        val idx = mappedPlaylist.indexOfFirst { it.id == selected.id }
                        showPlaylistSheet = false
                        controlsVisible = true
                        controlsInteractionTick++
                        if (idx >= 0) {
                            triggerVideoSwitch(videoPlaylist[idx])
                        }
                    },
                    onDismiss = {
                        showPlaylistSheet = false
                        controlsVisible = true
                        controlsInteractionTick++
                    }
                )
            }

            if (showAudioTrackDialog) {
                AudioTrackSelectionDialog(
                    tracks = audioTracks,
                    onSelectTrack = { selected ->
                        if (isUsingLibVlc) {
                            vlcController?.selectAudioTrack(selected)
                        } else {
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                .addOverride(TrackSelectionOverride(selected.mediaTrackGroup, listOf(selected.trackIndex)))
                                .build()
                        }
                        audioTracks = audioTracks.map { track ->
                            track.copy(
                                isSelected = track.trackIndex == selected.trackIndex &&
                                    track.mediaTrackGroup == selected.mediaTrackGroup
                            )
                        }
                        showAudioTrackDialog = false
                        controlsVisible = true
                        controlsInteractionTick++
                    },
                    onDismiss = {
                        showAudioTrackDialog = false
                        controlsVisible = true
                        controlsInteractionTick++
                    }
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
                    onResetAudio = { audioEqState = AudioEqualizerState.forPreset(AppPreferences.DEFAULT_EQUALIZER) },
                    onSaveVideoPreset = { presetName ->
                        val snapshot = videoEqState
                        videoEqState = snapshot.copy(presetName = presetName)
                        coroutineScope.launch {
                            customVideoPresets = withContext(Dispatchers.IO) {
                                CustomEqualizerPresetStore.saveVideoPreset(context, presetName, snapshot)
                            }
                            android.widget.Toast.makeText(
                                context,
                                context.getString(com.example.R.string.equalizer_preset_saved),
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
                                context.getString(com.example.R.string.equalizer_preset_deleted),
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
                                context.getString(com.example.R.string.equalizer_preset_saved),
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
                                context.getString(com.example.R.string.equalizer_preset_deleted),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onDismiss = {
                        showEqualizerDialog = false
                        controlsVisible = true
                        controlsInteractionTick++
                    }
                )
            }
        }
    }
}
