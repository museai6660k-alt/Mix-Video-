package com.example.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.model.VideoItem
import com.example.data.model.formatDuration
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.LocalMotionTier
import com.example.ui.theme.MixBlue
import com.example.ui.theme.MotionPerformanceTier
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.press3D
import kotlin.math.roundToInt

@Stable
private class PlayerSeekScrubState {
    var isUserScrubbing by mutableStateOf(false)
    var scrubPositionMs by mutableFloatStateOf(0f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerControlsOverlay(
    video: VideoItem,
    isPlaying: Boolean,
    isBuffering: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    isMuted: Boolean,
    isLocked: Boolean,
    playbackSpeed: Float,
    isFullscreen: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    controlsVisible: Boolean,
    seekSeconds: Int = 10,
    onPlayPause: () -> Unit,
    onSeekRewind: () -> Unit = {},
    onSeekForward: () -> Unit = {},
    onSeekTo: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleMute: () -> Unit,
    abRepeatState: ABRepeatState = ABRepeatState(),
    onToggleABRepeat: () -> Unit = {},
    onToggleLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleOrientation: () -> Unit,
    onEnterPiP: () -> Unit = {},
    onOpenTrimmer: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenAudioTracks: () -> Unit = {},
    onOpenSpeedSelector: () -> Unit = {},
    onOpenMoreOptions: () -> Unit,
    onBack: () -> Unit,
    isBackgroundPlayActive: Boolean = false,
    onToggleBackgroundPlay: () -> Unit = {},
    showTrimmerButton: Boolean = true,
    showPipButton: Boolean = true,
    showScreenshotButton: Boolean = true,
    isCapturingScreenshot: Boolean = false,
    onTakeScreenshot: () -> Unit = {},
    showEqualizerButton: Boolean = true,
    isEqualizerActive: Boolean = false,
    onOpenEqualizer: () -> Unit = {},
    seekPreviewThumbnailProvider: SeekPreviewThumbnailProvider? = null,
    seekPreviewAspectRatio: Float = 16f / 9f,
    onScrubStateChanged: (Boolean) -> Unit = {},
    onSeekFinished: (() -> Unit)? = null,
    positionMsProvider: (() -> Long)? = null,
    durationMsProvider: (() -> Long)? = null,
    bufferedPositionMsProvider: (() -> Long)? = null,
    snapHidden: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val motionTier = LocalMotionTier.current
    val scrubState = remember { PlayerSeekScrubState() }

    val controlsAlphaState = animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = tween(
            durationMillis = when {
                snapHidden && !controlsVisible -> 0
                motionTier == MotionPerformanceTier.HIGH -> if (controlsVisible) 105 else 85
                motionTier == MotionPerformanceTier.MID -> if (controlsVisible) 90 else 75
                motionTier == MotionPerformanceTier.LOW -> if (controlsVisible) 75 else 60
                else -> 1
            }
        ),
        label = "playerControlsAlpha"
    )
    val latestControlsVisible by rememberUpdatedState(controlsVisible)
    val isControlsPlaced by remember {
        derivedStateOf { latestControlsVisible || (!snapHidden && controlsAlphaState.value > 0.005f) }
    }

    LaunchedEffect(controlsVisible) {
        if (!controlsVisible && scrubState.isUserScrubbing) {
            scrubState.isUserScrubbing = false
            seekPreviewThumbnailProvider?.clearActiveRequest()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current

        val cutoutLeft = with(density) { WindowInsets.displayCutout.getLeft(density, layoutDirection).toDp() }
        val cutoutRight = with(density) { WindowInsets.displayCutout.getRight(density, layoutDirection).toDp() }
        val navLeft = if (isLandscape) {
            with(density) { WindowInsets.navigationBars.getLeft(density, layoutDirection).toDp() }
        } else {
            0.dp
        }
        val navRight = if (isLandscape) {
            with(density) { WindowInsets.navigationBars.getRight(density, layoutDirection).toDp() }
        } else {
            0.dp
        }

        val balancedCutoutSide = maxOf(cutoutLeft, cutoutRight)
        val groupStartPadding = if (isLandscape) {
            maxOf(16.dp, navLeft + 12.dp, balancedCutoutSide)
        } else {
            maxOf(16.dp, balancedCutoutSide)
        }
        val groupEndPadding = if (isLandscape) {
            maxOf(16.dp, navRight + 12.dp, balancedCutoutSide)
        } else {
            maxOf(16.dp, balancedCutoutSide)
        }

        val topSafeInsets = WindowInsets.statusBarsIgnoringVisibility
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Top)
        val bottomSafeInsets = WindowInsets.navigationBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Bottom)

        val lockedOverlayModifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                if (isControlsPlaced && isLocked) {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(0, 0) {}
                }
            }
            .graphicsLayer {
                val a = if (isLocked) controlsAlphaState.value else 0f
                alpha = a
                if (motionTier == MotionPerformanceTier.HIGH || motionTier == MotionPerformanceTier.MID) {
                    val s = 0.975f + 0.025f * a
                    scaleX = s
                    scaleY = s
                }
            }

        val unlockedOverlayModifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                if (isControlsPlaced && !isLocked) {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                } else {
                    layout(0, 0) {}
                }
            }
            .graphicsLayer {
                val a = if (!isLocked) controlsAlphaState.value else 0f
                alpha = a
                if (motionTier == MotionPerformanceTier.HIGH || motionTier == MotionPerformanceTier.MID) {
                    val s = 0.985f + 0.015f * a
                    scaleX = s
                    scaleY = s
                }
            }

        // Locked Mode: Kept mounted with zero teardown/rebuild when toggling Lock/Unlock
        Box(
            modifier = lockedOverlayModifier
                .padding(start = groupStartPadding, end = groupEndPadding, top = 16.dp, bottom = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            IconButton(
                onClick = onToggleLock,
                modifier = Modifier
                    .size(48.dp)
                    .press3D(style = Press3DStyle.ICON)
                    .testTag("player_unlock_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = strings.unlockControls,
                    tint = MixBlue,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Unlocked Controls Overlay: Persistent GPU-faded layer (zero composition teardown or relayout)
        Box(
            modifier = unlockedOverlayModifier
                .background(Color.Transparent)
                .padding(start = groupStartPadding, end = groupEndPadding)
        ) {


                // TOP CONTROLS BAR: Back button, scrolling title & badges on left, 4 action icons on right
                // Positioned slightly upward with proper safe-area spacing inside the unified group
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(topSafeInsets)
                        .padding(
                            top = if (isLandscape) 2.dp else 4.dp,
                            bottom = 4.dp
                        )
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Section: Back button + Scrolling Video Title + Resolution & HDR Badges
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back,
                                tint = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Video Title with smooth horizontal marquee
                        Text(
                            text = video.title,
                            color = Color.White,
                            fontSize = if (isLandscape) 15.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .basicMarquee(iterations = if (controlsVisible && !isLocked) Int.MAX_VALUE else 0)
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        // 2K QHD / Resolution - Clean text with transparent background
                        Text(
                            text = video.resolution,
                            color = MixBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )

                        if (video.isHdr) {
                            Spacer(modifier = Modifier.width(6.dp))
                            // HDR - Clean vibrant text with transparent background
                            Text(
                                text = "HDR",
                                color = Color(0xFFFFB020),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Right Section: 4 Action Icons (Playlist, Trim, PiP, More Options)
                    // Compact visual spacing while keeping full 48dp touch target heights/bounds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((-12).dp),
                        modifier = Modifier.testTag("player_top_right_controls_row")
                    ) {
                        val iconBtnSize = 48.dp
                        val iconSize = if (isLandscape) 22.dp else 20.dp

                        IconButton(
                            onClick = onOpenPlaylist,
                            modifier = Modifier
                                .size(iconBtnSize)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("player_playlist_button")
                        ) {
                            Icon(
                                Icons.Filled.PlaylistPlay,
                                contentDescription = strings.playlist,
                                tint = Color.White,
                                modifier = Modifier.size(iconSize + 2.dp)
                            )
                        }

                        if (showTrimmerButton) {
                            IconButton(
                                onClick = onOpenTrimmer,
                                modifier = Modifier
                                    .size(iconBtnSize)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_trim_button")
                            ) {
                                Icon(
                                    Icons.Filled.ContentCut,
                                    contentDescription = strings.trim,
                                    tint = Color.White,
                                    modifier = Modifier.size(iconSize)
                                )
                            }
                        }

                        if (showPipButton) {
                            IconButton(
                                onClick = onEnterPiP,
                                modifier = Modifier
                                    .size(iconBtnSize)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_pip_button")
                            ) {
                                Icon(
                                    Icons.Filled.PictureInPictureAlt,
                                    contentDescription = strings.popupPlayer,
                                    tint = Color.White,
                                    modifier = Modifier.size(iconSize)
                                )
                            }
                        }

                        IconButton(
                            onClick = onOpenMoreOptions,
                            modifier = Modifier
                                .size(iconBtnSize)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("player_more_button")
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = strings.moreOptions,
                                tint = Color.White,
                                modifier = Modifier.size(iconSize + 1.dp)
                            )
                        }
                    }
                }

                // CENTER PLAYBACK CONTROLS
                if (isLandscape) {
                    // Landscape: Lock and Background Play icons aligned with the unified group edge
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 1. Lock Button
                        IconButton(
                            onClick = onToggleLock,
                            modifier = Modifier
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("player_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockOpen,
                                contentDescription = strings.lock,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // 2. Background Play Toggle Button
                        IconButton(
                            onClick = onToggleBackgroundPlay,
                            modifier = Modifier
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("player_background_play_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Headphones,
                                contentDescription = if (isBackgroundPlayActive) strings.backgroundPlayOn else strings.backgroundPlayOff,
                                tint = if (isBackgroundPlayActive) MixBlue else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Previous Video - Clean floating button (no background)
                        IconButton(
                            onClick = onPrevious,
                            enabled = hasPrevious,
                            modifier = Modifier
                                .size(56.dp)
                                .press3D(style = Press3DStyle.ICON, enabled = hasPrevious)
                                .testTag("player_previous_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipPrevious,
                                contentDescription = strings.previousVideo,
                                tint = if (hasPrevious) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(40.dp)
                            )
                        }

                        // Center Play / Pause - Clean white icon without blue circular background
                        IconButton(
                            onClick = onPlayPause,
                            modifier = Modifier
                                .size(64.dp)
                                .press3D(style = Press3DStyle.BUTTON)
                                .testTag("player_play_pause_button")
                        ) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(36.dp),
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) strings.pause else strings.play,
                                    tint = Color.White,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }

                        // Next Video - Clean floating button (no background)
                        IconButton(
                            onClick = onNext,
                            enabled = hasNext,
                            modifier = Modifier
                                .size(56.dp)
                                .press3D(style = Press3DStyle.ICON, enabled = hasNext)
                                .testTag("player_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = strings.nextVideo,
                                tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                } else {
                    // Portrait:
                    // 1. Lock button and Background Play button aligned with the unified group edge
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Lock Button
                        IconButton(
                            onClick = onToggleLock,
                            modifier = Modifier
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("player_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockOpen,
                                contentDescription = strings.lock,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Background Play Toggle Button
                        IconButton(
                            onClick = onToggleBackgroundPlay,
                            modifier = Modifier
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("player_background_play_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Headphones,
                                contentDescription = if (isBackgroundPlayActive) strings.backgroundPlayOn else strings.backgroundPlayOff,
                                tint = if (isBackgroundPlayActive) MixBlue else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // 2. Playback controls: Previous, Play/Pause, Next (seek handled via left/right double-tap)
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Previous Video
                        IconButton(
                            onClick = onPrevious,
                            enabled = hasPrevious,
                            modifier = Modifier
                                .size(52.dp)
                                .press3D(style = Press3DStyle.ICON, enabled = hasPrevious)
                                .testTag("player_previous_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipPrevious,
                                contentDescription = strings.previousVideo,
                                tint = if (hasPrevious) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        // Center Play / Pause - Clean white icon without blue circular background
                        IconButton(
                            onClick = onPlayPause,
                            modifier = Modifier
                                .size(58.dp)
                                .press3D(style = Press3DStyle.BUTTON)
                                .testTag("player_play_pause_button")
                        ) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(34.dp),
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) strings.pause else strings.play,
                                    tint = Color.White,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                        }

                        // Next Video
                        IconButton(
                            onClick = onNext,
                            enabled = hasNext,
                            modifier = Modifier
                                .size(52.dp)
                                .press3D(style = Press3DStyle.ICON, enabled = hasNext)
                                .testTag("player_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = strings.nextVideo,
                                tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                // RIGHT-SIDE CONTROLS: Screenshot (upper) & Equalizer (lower)
                // Mirrors left-side Lock / Headphone vertical alignment, 48dp targets, and 6dp spacing in both 9:16 & 16:9
                if (showScreenshotButton || showEqualizerButton) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .testTag("player_right_side_controls"),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (showScreenshotButton) {
                            IconButton(
                                onClick = onTakeScreenshot,
                                enabled = !isCapturingScreenshot,
                                modifier = Modifier
                                    .size(48.dp)
                                    .press3D(style = Press3DStyle.ICON, enabled = !isCapturingScreenshot)
                                    .testTag("player_screenshot_button")
                            ) {
                                if (isCapturingScreenshot) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_screenshot_camera),
                                        contentDescription = stringResource(R.string.take_screenshot),
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        if (showEqualizerButton) {
                            IconButton(
                                onClick = onOpenEqualizer,
                                modifier = Modifier
                                    .size(48.dp)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_equalizer_button")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_equalizer),
                                    contentDescription = stringResource(R.string.equalizer_button_desc),
                                    tint = if (isEqualizerActive) MixBlue else Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                // BOTTOM CONTROLS: Progress Bar, Current & Total Time, Speed, Rotation, Fullscreen
                // Compact and professionally grouped together inside the unified group container
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(bottomSafeInsets)
                        .padding(
                            bottom = if (isLandscape) 12.dp else 14.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy((-10).dp)
                ) {
                    // Leaf-isolated Progress Bar & Smart Preview Seek (250ms ticks never recompose outer controls)
                    PlayerSeekProgressArea(
                        videoFallbackDurationMs = video.durationMs,
                        fallbackPositionMs = currentPositionMs,
                        fallbackDurationMs = durationMs,
                        fallbackBufferedMs = bufferedPositionMs,
                        positionMsProvider = positionMsProvider,
                        durationMsProvider = durationMsProvider,
                        bufferedPositionMsProvider = bufferedPositionMsProvider,
                        scrubState = scrubState,
                        abRepeatState = abRepeatState,
                        seekPreviewThumbnailProvider = seekPreviewThumbnailProvider,
                        seekPreviewAspectRatio = seekPreviewAspectRatio,
                        density = density,
                        onScrubStateChanged = onScrubStateChanged,
                        onSeekTo = onSeekTo,
                        onSeekFinished = onSeekFinished
                    )

                    // Time and Feature Controls Row - Compact and aligned close to progress bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerTimestampLabel(
                            videoFallbackDurationMs = video.durationMs,
                            fallbackPositionMs = currentPositionMs,
                            fallbackDurationMs = durationMs,
                            positionMsProvider = positionMsProvider,
                            durationMsProvider = durationMsProvider,
                            scrubState = scrubState,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(end = 6.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((-10).dp),
                            modifier = Modifier.testTag("player_right_controls_row")
                        ) {
                            // Mute button with instant touch response and generous 48dp touch target
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .size(48.dp)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Filled.VolumeMute else Icons.Filled.VolumeUp,
                                    contentDescription = strings.mute,
                                    tint = if (isMuted) MixBlue else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // A-B Repeat button positioned immediately to the left of Playback Speed
                            IconButton(
                                onClick = onToggleABRepeat,
                                modifier = Modifier
                                    .size(48.dp)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_ab_repeat_button")
                            ) {
                                ABRepeatIcon(
                                    phase = abRepeatState.phase,
                                    tint = if (abRepeatState.phase != ABRepeatPhase.OFF) MixBlue else Color.White
                                )
                            }

                            // Playback Speed button - fixed 48dp slot matching all other bottom controls
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_speed_button")
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenSpeedSelector),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = formatPlaybackSpeedLabel(playbackSpeed),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            // Screen Rotation optically matched to Volume, A-B, Speed, and Fullscreen
                            IconButton(
                                onClick = onToggleOrientation,
                                modifier = Modifier
                                    .size(48.dp)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_rotation_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ScreenRotation,
                                    contentDescription = strings.rotation,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Fullscreen optically matched to Volume, A-B, Speed, and Rotate
                            IconButton(
                                onClick = onToggleFullscreen,
                                modifier = Modifier
                                    .size(48.dp)
                                    .press3D(style = Press3DStyle.ICON)
                                    .testTag("player_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                    contentDescription = strings.fullscreen,
                                    tint = Color.White,
                                    modifier = Modifier.size(27.dp)
                                )
                            }
                        }
                    }
                }
        }
    }
}

@Composable
private fun PlayerSeekProgressArea(
    videoFallbackDurationMs: Long,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long,
    fallbackBufferedMs: Long,
    positionMsProvider: (() -> Long)?,
    durationMsProvider: (() -> Long)?,
    bufferedPositionMsProvider: (() -> Long)?,
    scrubState: PlayerSeekScrubState,
    abRepeatState: ABRepeatState,
    seekPreviewThumbnailProvider: SeekPreviewThumbnailProvider?,
    seekPreviewAspectRatio: Float,
    density: Density,
    onScrubStateChanged: (Boolean) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekFinished: (() -> Unit)?
) {
    val rawPos = positionMsProvider?.invoke() ?: fallbackPositionMs
    val rawDur = durationMsProvider?.invoke() ?: fallbackDurationMs
    val bufferedPos = bufferedPositionMsProvider?.invoke() ?: fallbackBufferedMs
    val effectivePosition = if (scrubState.isUserScrubbing) scrubState.scrubPositionMs.toLong() else rawPos
    val totalDuration = if (rawDur > 0L) rawDur else videoFallbackDurationMs.coerceAtLeast(1000L)

    var progressTrackWidthPx by remember { mutableIntStateOf(0) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(1f)
            .onSizeChanged { progressTrackWidthPx = it.width }
    ) {
        VideoProgressBar(
            positionMs = effectivePosition,
            durationMs = totalDuration,
            bufferedPositionMs = bufferedPos,
            abRepeatState = abRepeatState,
            seekOnReleaseOnly = true,
            onScrubbingChanged = { scrubbing, pos ->
                val wasScrubbing = scrubState.isUserScrubbing
                scrubState.isUserScrubbing = scrubbing
                scrubState.scrubPositionMs = pos.toFloat()
                if (scrubbing) {
                    seekPreviewThumbnailProvider?.requestFrame(pos)
                } else {
                    seekPreviewThumbnailProvider?.clearActiveRequest()
                }
                if (wasScrubbing != scrubbing) {
                    onScrubStateChanged(scrubbing)
                }
            },
            onSeekTo = onSeekTo,
            onSeekFinished = { onSeekFinished?.invoke() },
            modifier = Modifier.testTag("video_progress_slider")
        )

        if (scrubState.isUserScrubbing && progressTrackWidthPx > 0) {
            val safeAspect = seekPreviewAspectRatio.takeIf { it.isFinite() && it > 0.1f } ?: (16f / 9f)
            val previewThumbWidthDp = if (safeAspect >= 1f) {
                136.dp
            } else {
                (112f * safeAspect.coerceIn(0.45f, 1f)).dp.coerceIn(64.dp, 112.dp)
            }
            val previewThumbHeightDp = if (safeAspect >= 1f) {
                (136f / safeAspect.coerceIn(1f, 2.35f)).dp.coerceIn(60.dp, 112.dp)
            } else {
                112.dp
            }
            val timestampBarHeightDp = 24.dp
            val gapAboveTrackPx = with(density) { 10.dp.toPx() }

            val previewBitmap = seekPreviewThumbnailProvider?.currentThumbnail
            val previewSupported = seekPreviewThumbnailProvider?.hasPreviewSupport == true

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = 0,
                                minHeight = 0,
                                maxHeight = Constraints.Infinity
                            )
                        )
                        // Report zero layout size so showing the preview popup never shifts the progress bar.
                        layout(0, 0) {
                            val fraction = (scrubState.scrubPositionMs / totalDuration.toFloat()).coerceIn(0f, 1f)
                            val thumbCenterX = progressTrackWidthPx.toFloat() * fraction
                            val startOffsetPx = SeekPreviewMath.computePreviewStartOffsetPx(
                                thumbCenterX = thumbCenterX,
                                previewWidthPx = placeable.width.toFloat(),
                                trackWidthPx = progressTrackWidthPx.toFloat()
                            )
                            placeable.placeRelative(
                                x = startOffsetPx.roundToInt(),
                                y = -(placeable.height + gapAboveTrackPx.roundToInt())
                            )
                        }
                    }
                    .width(previewThumbWidthDp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xE60B1220))
                    .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .testTag("seek_preview_popup")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewThumbHeightDp)
                        .background(Color(0xFF0A0F1A)),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (!previewSupported) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(timestampBarHeightDp)
                        .background(Color(0xF2080E18)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatDuration(effectivePosition),
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("seek_preview_timestamp")
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTimestampLabel(
    videoFallbackDurationMs: Long,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long,
    positionMsProvider: (() -> Long)?,
    durationMsProvider: (() -> Long)?,
    scrubState: PlayerSeekScrubState,
    modifier: Modifier = Modifier
) {
    val rawPos = positionMsProvider?.invoke() ?: fallbackPositionMs
    val rawDur = durationMsProvider?.invoke() ?: fallbackDurationMs
    val effectivePosition = if (scrubState.isUserScrubbing) scrubState.scrubPositionMs.toLong() else rawPos
    val totalDuration = if (rawDur > 0L) rawDur else videoFallbackDurationMs.coerceAtLeast(1000L)

    Text(
        text = "${formatDuration(effectivePosition)} / ${formatDuration(totalDuration)}",
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Custom high-precision VideoProgressBar where the circular seek handle is mathematically drawn
 * on the exact same centerY as the progress track line via Canvas, guaranteeing 100% concentric
 * alignment with zero vertical offset.
 */
@Composable
fun VideoProgressBar(
    positionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long = 0L,
    abRepeatState: ABRepeatState = ABRepeatState(),
    seekOnReleaseOnly: Boolean = false,
    onScrubbingChanged: (Boolean, Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val totalMs = durationMs.coerceAtLeast(1000L)
    val displayFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }
    val bufferedFraction = (bufferedPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(totalMs, seekOnReleaseOnly) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val initialFraction = (down.position.x / width).coerceIn(0f, 1f)
                    dragFraction = initialFraction
                    isDragging = true
                    val targetMs = (initialFraction * totalMs).toLong()
                    onScrubbingChanged(true, targetMs)
                    if (!seekOnReleaseOnly) {
                        onSeekTo(targetMs)
                    }
                    down.consume()

                    var currentMs = targetMs
                    var lastSeekTimeMs = android.os.SystemClock.uptimeMillis()
                    var lastSeekedPosMs = if (seekOnReleaseOnly) -1L else targetMs
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (pointer == null || !pointer.pressed) {
                            break
                        }
                        pointer.consume()
                        val fraction = (pointer.position.x / width).coerceIn(0f, 1f)
                        dragFraction = fraction
                        currentMs = (fraction * totalMs).toLong()
                        onScrubbingChanged(true, currentMs)
                        if (!seekOnReleaseOnly) {
                            val now = android.os.SystemClock.uptimeMillis()
                            if (now - lastSeekTimeMs >= 110L && kotlin.math.abs(currentMs - lastSeekedPosMs) >= 250L) {
                                lastSeekTimeMs = now
                                lastSeekedPosMs = currentMs
                                onSeekTo(currentMs)
                            }
                        }
                    }
                    isDragging = false
                    onScrubbingChanged(false, currentMs)
                    if (seekOnReleaseOnly || currentMs != lastSeekedPosMs) {
                        onSeekTo(currentMs)
                    }
                    onSeekFinished()
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerY = size.height / 2f
            val trackHeight = 3.dp.toPx()
            val thumbRadius = if (isDragging) 7.5.dp.toPx() else 6.dp.toPx()
            val thumbX = (size.width * displayFraction).coerceIn(0f, size.width)

            // 1. Inactive background track line (translucent white)
            drawLine(
                color = Color(0x40FFFFFF),
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            // 2. Buffered track line (semi-translucent white)
            if (bufferedFraction > 0f) {
                val bufferedX = (size.width * bufferedFraction).coerceIn(0f, size.width)
                drawLine(
                    color = Color(0x66FFFFFF),
                    start = Offset(0f, centerY),
                    end = Offset(bufferedX, centerY),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round
                )
            }

            // 3. Active played track line (Royal Mix Blue)
            if (thumbX > 0f) {
                drawLine(
                    color = MixBlue,
                    start = Offset(0f, centerY),
                    end = Offset(thumbX, centerY),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round
                )
            }

            // 3b. A-B Repeat range highlight & marker ticks (subtle, unobtrusive)
            val markerA = abRepeatState.pointAMs
            val markerB = abRepeatState.pointBMs
            if (markerA != null && totalMs > 0L) {
                val ax = (size.width * (markerA.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f))
                if (markerB != null && markerB > markerA) {
                    val bx = (size.width * (markerB.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f))
                    drawLine(
                        color = Color(0xFF38BDF8),
                        start = Offset(ax, centerY),
                        end = Offset(bx, centerY),
                        strokeWidth = trackHeight + 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(bx, centerY - 5.dp.toPx()),
                        end = Offset(bx, centerY + 5.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                drawLine(
                    color = Color.White,
                    start = Offset(ax, centerY - 5.dp.toPx()),
                    end = Offset(ax, centerY + 5.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 4. Subtle glowing halo ring around seek handle during user touch/drag
            if (isDragging) {
                drawCircle(
                    color = MixBlue.copy(alpha = 0.35f),
                    radius = thumbRadius + 4.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }

            // 5. Perfectly centered circular seek handle (Royal Mix Blue)
            drawCircle(
                color = MixBlue,
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )

            // 6. Inner bright center dot when dragging for fine seeking feedback
            if (isDragging) {
                drawCircle(
                    color = Color.White,
                    radius = 2.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }
        }
    }
}
