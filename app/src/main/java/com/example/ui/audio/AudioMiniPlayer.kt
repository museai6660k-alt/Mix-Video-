package com.example.ui.audio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AudioItem
import com.example.data.model.formatDuration
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusFavorite
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Composable
fun AudioMiniPlayer(
    audio: AudioItem?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit,
    onClose: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (audio == null) return
    val staticProgress = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    AudioMiniPlayerContent(
        audio = audio,
        isPlaying = isPlaying,
        onPlayPause = onPlayPause,
        onPrevious = onPrevious,
        onNext = onNext,
        onClose = onClose,
        onClick = onClick,
        modifier = modifier,
        progressContent = { color, trackColor ->
            LinearProgressIndicator(
                progress = { staticProgress },
                color = color,
                trackColor = trackColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }
    )
}

@Composable
fun AudioMiniPlayer(
    audio: AudioItem?,
    isPlaying: Boolean,
    positionFlow: StateFlow<Long>,
    durationFlow: StateFlow<Long>,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit,
    onClose: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (audio == null) return
    AudioMiniPlayerContent(
        audio = audio,
        isPlaying = isPlaying,
        onPlayPause = onPlayPause,
        onPrevious = onPrevious,
        onNext = onNext,
        onClose = onClose,
        onClick = onClick,
        modifier = modifier,
        progressContent = { color, trackColor ->
            AudioMiniProgressBar(
                positionFlow = positionFlow,
                durationFlow = durationFlow,
                color = color,
                trackColor = trackColor
            )
        }
    )
}

@Composable
private fun AudioMiniProgressBar(
    positionFlow: StateFlow<Long>,
    durationFlow: StateFlow<Long>,
    color: Color,
    trackColor: Color
) {
    val currentPositionMs by positionFlow.collectAsState()
    val durationMs by durationFlow.collectAsState()
    val progress = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    LinearProgressIndicator(
        progress = { progress },
        color = color,
        trackColor = trackColor,
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
    )
}

@Composable
private fun AudioMiniPlayerContent(
    audio: AudioItem,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progressContent: @Composable (color: Color, trackColor: Color) -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val displayArtist = if (audio.formattedArtist == "Unknown Artist") strings.unknownArtist else audio.formattedArtist
    val cardShape = RoundedCornerShape(if (theme.isPremiumLight) 18.dp else 14.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("audio_mini_player_container"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(horizontal = if (theme.isPremiumLight) 16.dp else 12.dp, vertical = 4.dp)
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = cardShape,
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1600A2FF)
                        )
                    } else Modifier
                )
                .clip(cardShape)
                .background(theme.card)
                .border(1.dp, theme.border, cardShape)
                .press3D(style = Press3DStyle.CARD)
                .clickable(onClick = onClick)
                .testTag("audio_mini_player")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 34.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(theme.surface)
                            .border(1.dp, theme.border, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = theme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = audio.title,
                            color = theme.textPrimary,
                            fontFamily = appFontFamilyFor(audio.title),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayArtist,
                            color = theme.textSecondary,
                            fontFamily = appFontFamilyFor(displayArtist),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier
                            .press3D(style = Press3DStyle.ICON)
                            .testTag("audio_mini_player_previous_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = strings.previous,
                            tint = theme.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier.press3D(style = Press3DStyle.ICON)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) strings.pause else strings.play,
                            tint = theme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .press3D(style = Press3DStyle.ICON)
                            .testTag("audio_mini_player_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = strings.next,
                            tint = theme.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                progressContent(theme.primary, theme.borderSubtle)
            }

            // Clean circular Close (X) button neatly positioned inside the top-right corner of the card
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .size(28.dp)
                    .press3D(style = Press3DStyle.ICON)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, radius = 14.dp),
                        role = Role.Button,
                        onClick = onClose
                    )
                    .testTag("audio_mini_player_close_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(theme.surface)
                        .border(1.dp, theme.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = strings.closeMiniPlayer,
                        tint = theme.textPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FullAudioPlayerSheet(
    audio: AudioItem,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    isShuffle: Boolean,
    isRepeat: Boolean,
    isFavorite: Boolean,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val posFlow = remember { MutableStateFlow(currentPositionMs) }
    val durFlow = remember { MutableStateFlow(durationMs) }
    posFlow.value = currentPositionMs
    durFlow.value = durationMs

    FullAudioPlayerSheet(
        audio = audio,
        isPlaying = isPlaying,
        positionFlow = posFlow,
        durationFlow = durFlow,
        isShuffle = isShuffle,
        isRepeat = isRepeat,
        isFavorite = isFavorite,
        onPlayPause = onPlayPause,
        onSeekTo = onSeekTo,
        onPrevious = onPrevious,
        onNext = onNext,
        onToggleShuffle = onToggleShuffle,
        onToggleRepeat = onToggleRepeat,
        onToggleFavorite = onToggleFavorite,
        onOpenSleepTimer = onOpenSleepTimer,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullAudioPlayerSheet(
    audio: AudioItem,
    isPlaying: Boolean,
    positionFlow: StateFlow<Long>,
    durationFlow: StateFlow<Long>,
    isShuffle: Boolean,
    isRepeat: Boolean,
    isFavorite: Boolean,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val displayArtist = if (audio.formattedArtist == "Unknown Artist") strings.unknownArtist else audio.formattedArtist
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isReducedMotion = com.example.ui.theme.LocalReducedMotion.current
    val rotationState = if (isPlaying && !isReducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "vinyl_rot")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "vinyl_angle"
        )
    } else {
        null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = theme.dialogBackground,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(theme.border)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.nowPlaying,
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    var isPlayerMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { isPlayerMenuOpen = true },
                            modifier = Modifier
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("audio_player_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = strings.moreOptions,
                                tint = theme.textSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = isPlayerMenuOpen,
                            onDismissRequest = { isPlayerMenuOpen = false },
                            modifier = Modifier
                                .panel3DEnter(key = isPlayerMenuOpen)
                                .background(theme.dialogBackground)
                                .border(1.dp, theme.border, RoundedCornerShape(14.dp))
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = strings.sleepTimer,
                                        color = theme.textPrimary,
                                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Bedtime,
                                        contentDescription = null,
                                        tint = theme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    isPlayerMenuOpen = false
                                    onOpenSleepTimer()
                                },
                                modifier = Modifier
                                    .press3D(style = Press3DStyle.MENU_ITEM)
                                    .testTag("audio_player_menu_sleep_timer")
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.press3D(style = Press3DStyle.ICON)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = strings.close, tint = theme.textSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Clean, restrained disc artwork
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .clip(CircleShape)
                    .background(theme.surface)
                    .border(1.dp, theme.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(184.dp)
                        .graphicsLayer { rotationZ = rotationState?.value ?: 0f }
                        .clip(CircleShape)
                        .background(theme.surface)
                        .border(1.dp, theme.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(theme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = audio.title,
                        color = theme.textPrimary,
                        fontFamily = appFontFamilyFor(audio.title),
                        fontSize = 19.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = displayArtist,
                        color = theme.textSecondary,
                        fontFamily = appFontFamilyFor(displayArtist),
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.press3D(style = Press3DStyle.ICON)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = strings.favorite,
                        tint = if (isFavorite) StatusFavorite else theme.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FullAudioSeekSection(
                positionFlow = positionFlow,
                durationFlow = durationFlow,
                fallbackDurationMs = audio.durationMs,
                activeColor = theme.primary,
                inactiveColor = theme.primary.copy(alpha = 0.18f),
                textColor = theme.textSecondary,
                onSeekTo = onSeekTo
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.press3D(style = Press3DStyle.ICON)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = strings.shuffle,
                        tint = if (isShuffle) theme.primary else theme.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.press3D(style = Press3DStyle.ICON)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = strings.previous,
                        tint = theme.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .press3D(
                            style = Press3DStyle.PRIMARY_FAB,
                            shadowShape = CircleShape,
                            restingElevation = if (theme.isPremiumLight) 8.dp else 0.dp,
                            pressedElevation = if (theme.isPremiumLight) 3.dp else 0.dp
                        )
                        .clip(CircleShape)
                        .background(theme.primary)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) strings.pause else strings.play,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.press3D(style = Press3DStyle.ICON)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = strings.next,
                        tint = theme.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onToggleRepeat,
                    modifier = Modifier.press3D(style = Press3DStyle.ICON)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Repeat,
                        contentDescription = strings.repeat,
                        tint = if (isRepeat) theme.primary else theme.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FullAudioSeekSection(
    positionFlow: StateFlow<Long>,
    durationFlow: StateFlow<Long>,
    fallbackDurationMs: Long,
    activeColor: Color,
    inactiveColor: Color,
    textColor: Color,
    onSeekTo: (Long) -> Unit
) {
    val currentPositionMs by positionFlow.collectAsState()
    val durationMs by durationFlow.collectAsState()
    var isUserScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }

    val effectivePos = if (isUserScrubbing) scrubPositionMs.toLong() else currentPositionMs
    val effectiveDur = if (durationMs > 0) durationMs else fallbackDurationMs.coerceAtLeast(1000L)

    AudioProgressSeekBar(
        currentPositionMs = effectivePos,
        durationMs = effectiveDur,
        activeColor = activeColor,
        inactiveColor = inactiveColor,
        onScrubbingChanged = { scrubbing, posMs ->
            isUserScrubbing = scrubbing
            scrubPositionMs = posMs.toFloat()
        },
        onSeekTo = onSeekTo,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_progress_bar")
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = formatDuration(effectivePos),
            color = textColor,
            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
            fontSize = 11.5.sp
        )
        Text(
            text = formatDuration(effectiveDur),
            color = textColor,
            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
            fontSize = 11.5.sp
        )
    }
}

/**
 * Slim audio progress seekbar matching the video player timeline proportions
 * (3.dp track height, circular thumb, 48.dp vertical touch target, zero stop dot).
 */
@Composable
private fun AudioProgressSeekBar(
    currentPositionMs: Long,
    durationMs: Long,
    activeColor: Color,
    inactiveColor: Color,
    onScrubbingChanged: (Boolean, Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val latestDurationMs by rememberUpdatedState(durationMs.coerceAtLeast(1L))
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)

    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveFraction = (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isDragging) dragFraction else liveFraction
    val displayPosMs = (displayFraction * safeDuration).toLong()

    Box(
        modifier = modifier
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = displayPosMs.toFloat(),
                    range = 0f..safeDuration.toFloat()
                )
                setProgress { targetValue ->
                    val clampedMs = targetValue.toLong().coerceIn(0L, latestDurationMs)
                    latestOnScrubbingChanged(false, clampedMs)
                    latestOnSeekTo(clampedMs)
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val totalMs = latestDurationMs
                    val initialFraction = (down.position.x / width).coerceIn(0f, 1f)
                    isDragging = true
                    dragFraction = initialFraction
                    var currentMs = (initialFraction * totalMs).toLong()
                    down.consume()
                    latestOnScrubbingChanged(true, currentMs)

                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (pointer == null || !pointer.pressed) {
                            break
                        }
                        pointer.consume()
                        val fraction = (pointer.position.x / width).coerceIn(0f, 1f)
                        dragFraction = fraction
                        currentMs = (fraction * totalMs).toLong()
                        latestOnScrubbingChanged(true, currentMs)
                    }

                    isDragging = false
                    latestOnScrubbingChanged(false, currentMs)
                    latestOnSeekTo(currentMs)
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(48.dp)) {
            val centerY = size.height / 2f
            val trackHeight = 3.dp.toPx()
            val thumbRadius = if (isDragging) 7.5.dp.toPx() else 6.dp.toPx()
            val usableStart = thumbRadius
            val usableEnd = (size.width - thumbRadius).coerceAtLeast(usableStart)
            val thumbX = usableStart + (usableEnd - usableStart) * displayFraction

            drawLine(
                color = inactiveColor,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            if (thumbX > 0f) {
                drawLine(
                    color = activeColor,
                    start = Offset(0f, centerY),
                    end = Offset(thumbX, centerY),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round
                )
            }

            if (isDragging) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.30f),
                    radius = thumbRadius + 4.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }

            drawCircle(
                color = activeColor,
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )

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

