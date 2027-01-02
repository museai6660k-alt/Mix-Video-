package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.VideoItem
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.ui.theme.switch3DToggle
import kotlin.math.roundToInt

val PlayerPanelBackgroundColor = Color(0x99000000)
val PlayerPanelGlassSheen = Brush.verticalGradient(
    colors = listOf(Color(0x14FFFFFF), Color(0x03FFFFFF), Color(0x0D000000))
)
val PlayerPanelCardBackground = Color(0x26FFFFFF)
val PlayerPanelCardBorder = Color(0x2AFFFFFF)
val PlayerPanelBorder = Color(0x33FFFFFF)
private val PlayerPortraitBackdropColor = Color(0x66000000)

private val LocalPanelIsLandscape = compositionLocalOf { true }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RightSideFloatingPanelOverlay(
    onDismiss: () -> Unit,
    title: String,
    titleIcon: ImageVector? = null,
    titleIconTint: Color = MixBlue,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler(onBack = onDismiss)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { onDismiss() }
            }
    ) {
        val isLandscape = maxWidth > maxHeight
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val navLeft = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getLeft(density, layoutDirection).toDp() }
        val navRight = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getRight(density, layoutDirection).toDp() }
        val cutoutLeft = with(density) { WindowInsets.displayCutout.getLeft(density, layoutDirection).toDp() }
        val cutoutRight = with(density) { WindowInsets.displayCutout.getRight(density, layoutDirection).toDp() }
        val cutoutTop = with(density) { WindowInsets.displayCutout.getTop(density).toDp() }
        val cutoutBottom = with(density) { WindowInsets.displayCutout.getBottom(density).toDp() }
        val topInset = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(density).toDp() }
        val bottomInset = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getBottom(density).toDp() }

        // Apply clean distraction-free dark backdrop in portrait mode only (keep landscape unobstructed)
        if (!isLandscape) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PlayerPortraitBackdropColor)
            )
        }

        val panelModifier = if (isLandscape) {
            // Landscape Mode (16:9):
            // Anchor compact translucent panel on the right edge while keeping the video visible on the left.
            val panelStartSafeMargin = maxOf(12.dp, navLeft, cutoutLeft)
            val panelEndMargin = maxOf(12.dp, navRight, cutoutRight)
            val panelTopMargin = maxOf(12.dp, topInset, cutoutTop)
            val panelBottomMargin = maxOf(12.dp, bottomInset, cutoutBottom)
            val maxAllowedWidth = (maxWidth - panelEndMargin - panelStartSafeMargin).coerceAtLeast(0.dp)
            val panelWidth = minOf(maxWidth * 0.45f, 380.dp)
                .coerceAtLeast(minOf(310.dp, maxAllowedWidth))
                .coerceAtMost(maxAllowedWidth)

            Modifier
                .align(Alignment.CenterEnd)
                .padding(
                    top = panelTopMargin,
                    bottom = panelBottomMargin,
                    end = panelEndMargin
                )
                .width(panelWidth)
                .fillMaxHeight()
        } else {
            // Portrait Mode (9:16):
            // Center the translucent panel horizontally and vertically within balanced safe screen margins.
            val safeHorizontalMargin = maxOf(14.dp, navLeft, navRight, cutoutLeft, cutoutRight)
            val availableWidth = (maxWidth - safeHorizontalMargin * 2).coerceAtLeast(0.dp)
            val portraitPanelWidth = minOf(availableWidth, 400.dp)
            val safeTopMargin = maxOf(20.dp, topInset + 8.dp, cutoutTop + 8.dp)
            val safeBottomMargin = maxOf(20.dp, bottomInset + 8.dp, cutoutBottom + 8.dp)
            val availableHeight = (maxHeight - safeTopMargin - safeBottomMargin).coerceAtLeast(200.dp)
            val portraitMaxHeight = minOf(
                availableHeight,
                maxHeight * 0.84f
            ).coerceAtLeast(200.dp)

            Modifier
                .align(Alignment.Center)
                .padding(
                    start = safeHorizontalMargin,
                    end = safeHorizontalMargin,
                    top = safeTopMargin,
                    bottom = safeBottomMargin
                )
                .width(portraitPanelWidth)
                .heightIn(max = portraitMaxHeight)
        }

        Box(
            modifier = panelModifier
                .panel3DEnter()
                .clip(RoundedCornerShape(16.dp))
                .background(PlayerPanelBackgroundColor)
                .background(PlayerPanelGlassSheen)
                .border(1.dp, PlayerPanelBorder, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectTapGestures { }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .then(modifier)
        ) {
            CompositionLocalProvider(LocalPanelIsLandscape provides isLandscape) {
                Column(
                    modifier = if (isLandscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                ) {
                    // Header Row: Icon + Title + Close Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            if (titleIcon != null) {
                                Icon(
                                    imageVector = titleIcon,
                                    contentDescription = null,
                                    tint = titleIconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = title,
                                color = Color.White,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("panel_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    content()
                }
            }
        }
    }
}

internal val PLAYBACK_SPEED_OPTIONS = listOf(
    0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f
)

internal fun formatPlaybackSpeedLabel(speed: Float): String {
    val scaled = (speed * 100f).roundToInt()
    val whole = scaled / 100
    val frac = scaled % 100
    return when {
        frac == 0 -> "$whole.0x"
        frac % 10 == 0 -> "$whole.${frac / 10}x"
        else -> "$whole.${frac.toString().padStart(2, '0')}x"
    }
}

enum class ResizeModeOption(val label: String) {
    FIT("Fit Screen"),
    FILL("Fill"),
    ZOOM("Zoom 16:9")
}

@Composable
fun PlaybackSpeedBottomSheet(
    playbackSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current

    RightSideFloatingPanelOverlay(
        onDismiss = onDismiss,
        title = strings.playbackSpeed,
        titleIcon = Icons.Filled.Speed,
        titleIconTint = MixBlue,
        modifier = Modifier.testTag("playback_speed_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            val rows = PLAYBACK_SPEED_OPTIONS.chunked(5)
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rows.forEach { rowSpeeds ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowSpeeds.forEach { speed ->
                            val isSelected = kotlin.math.abs(playbackSpeed - speed) < 0.01f
                            val label = formatPlaybackSpeedLabel(speed)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) MixBlue else PlayerPanelCardBackground)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MixBlue else PlayerPanelCardBorder,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        onSpeedSelected(speed)
                                        onDismiss()
                                    }
                                    .testTag("speed_option_$label")
                                    .padding(horizontal = 2.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoreOptionsBottomSheet(
    playbackSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    isLooping: Boolean,
    onToggleLoop: (Boolean) -> Unit,
    resizeMode: ResizeModeOption,
    onResizeModeSelected: (ResizeModeOption) -> Unit,
    onOpenAudioTracks: () -> Unit,
    onOpenSubtitles: () -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    sleepTimerBadgeText: String? = null,
    onOpenVideoInfo: () -> Unit = {},
    onDeleteVideo: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val scrollState = rememberScrollState()
    val speedScrollState = rememberScrollState()

    RightSideFloatingPanelOverlay(
        onDismiss = onDismiss,
        title = strings.playerSettings,
        modifier = Modifier.testTag("player_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(scrollState)
        ) {
            // Playback Speed
            Text(
                text = strings.playbackSpeed,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(speedScrollState),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PLAYBACK_SPEED_OPTIONS.forEach { speed ->
                    val isSelected = kotlin.math.abs(playbackSpeed - speed) < 0.01f
                    Box(
                        modifier = Modifier
                            .press3D(style = Press3DStyle.BUTTON)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) MixBlue else PlayerPanelCardBackground)
                            .border(
                                1.dp,
                                if (isSelected) MixBlue else PlayerPanelCardBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSpeedSelected(speed) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatPlaybackSpeedLabel(speed),
                            color = Color.White,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Aspect Ratio
            Text(
                text = strings.aspectRatio,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResizeModeOption.entries.forEach { mode ->
                    val isSelected = mode == resizeMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .press3D(style = Press3DStyle.BUTTON)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) Color(0x330099FF) else PlayerPanelCardBackground)
                            .border(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) MixBlue else PlayerPanelCardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onResizeModeSelected(mode) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.resizeModeLabel(mode),
                            color = if (isSelected) MixBlue else Color.White,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Loop Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("player_setting_loop_card")
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Loop,
                        contentDescription = null,
                        tint = MixBlue,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.loopPlayback,
                        color = Color.White,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = isLooping,
                    onCheckedChange = onToggleLoop,
                    modifier = Modifier
                        .press3D(style = Press3DStyle.ICON)
                        .switch3DToggle(checked = isLooping)
                        .testTag("player_setting_loop_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MixBlue,
                        uncheckedTrackColor = Color(0x33FFFFFF),
                        uncheckedThumbColor = Color(0xFFCBD5E1),
                        uncheckedBorderColor = Color(0x40FFFFFF)
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Audio Track Option
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .press3D(style = Press3DStyle.CARD)
                    .testTag("player_setting_audio_track_card")
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        onOpenAudioTracks()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Audiotrack,
                        contentDescription = null,
                        tint = MixBlue,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.audioTrack,
                        color = Color.White,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = strings.select,
                    color = MixBlue,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Subtitle Manager Option
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .press3D(style = Press3DStyle.CARD)
                    .testTag("player_setting_subtitle_card")
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        onOpenSubtitles()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Subtitles,
                        contentDescription = null,
                        tint = MixBlue,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.subtitles,
                        color = Color.White,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = strings.select,
                    color = MixBlue,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sleep Timer Option
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .press3D(style = Press3DStyle.CARD)
                    .testTag("player_setting_sleep_timer_card")
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        onOpenSleepTimer()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bedtime,
                        contentDescription = null,
                        tint = MixBlue,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.sleepTimer,
                        color = Color.White,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = sleepTimerBadgeText ?: strings.sleepTimerOff,
                    color = if (sleepTimerBadgeText != null) MixBlue else Color.White.copy(alpha = 0.72f),
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Video Information Option
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .press3D(style = Press3DStyle.CARD)
                    .testTag("player_setting_info_card")
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        onOpenVideoInfo()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MixBlue,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.information,
                        color = Color.White,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = strings.view,
                    color = MixBlue,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Optional Delete Video Option directly in player
            if (onDeleteVideo != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .press3D(style = Press3DStyle.CARD)
                        .testTag("player_setting_delete_card")
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x33EF4444))
                        .border(1.dp, Color(0x55EF4444), RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onDeleteVideo()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = strings.deleteVideo,
                            color = Color(0xFFFCA5A5),
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        strings.delete,
                        color = Color(0xFFEF4444),
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

data class AudioTrackItem(
    val trackIndex: Int,
    val mediaTrackGroup: androidx.media3.common.TrackGroup,
    val language: String,
    val displayName: String,
    val channelInfo: String,
    val isSelected: Boolean,
    val languageCode: String = ""
)

@Composable
fun AudioTrackSelectionDialog(
    tracks: List<AudioTrackItem>,
    onSelectTrack: (AudioTrackItem) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current

    RightSideFloatingPanelOverlay(
        onDismiss = onDismiss,
        title = strings.audioTracks,
        titleIcon = Icons.Filled.Audiotrack,
        titleIconTint = MixBlue,
        modifier = Modifier.testTag("audio_tracks_dialog")
    ) {
        val isLandscapePanel = LocalPanelIsLandscape.current
        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isLandscapePanel) Modifier.weight(1f) else Modifier.heightIn(min = 120.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.noAudioTrackAvailable,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.defaultStereoSoundOnly,
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = isLandscapePanel),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tracks, key = { it.trackIndex }) { track ->
                    val isSelected = track.isSelected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.CARD)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Color(0x330099FF) else PlayerPanelCardBackground)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MixBlue else PlayerPanelCardBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                onSelectTrack(track)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.displayName,
                                color = if (isSelected) MixBlue else Color.White,
                                fontFamily = appFontFamilyFor(track.displayName),
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                            if (track.channelInfo.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = track.channelInfo,
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = strings.selected,
                                tint = MixBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SimpleTrackSelectionDialog(
    title: String,
    tracks: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current

    RightSideFloatingPanelOverlay(
        onDismiss = onDismiss,
        title = title
    ) {
        val isLandscapePanel = LocalPanelIsLandscape.current
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = isLandscapePanel),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tracks.size, key = { index -> "${index}_${tracks[index]}" }) { index ->
                val trackName = tracks[index]
                val isSelected = index == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .press3D(style = Press3DStyle.CARD)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) Color(0x330099FF) else PlayerPanelCardBackground)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MixBlue else PlayerPanelCardBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            onSelectIndex(index)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = trackName,
                        color = if (isSelected) MixBlue else Color.White,
                        fontFamily = appFontFamilyFor(trackName),
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                    if (isSelected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = strings.selected,
                            tint = MixBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoPlaylistBottomSheet(
    currentVideo: VideoItem,
    playlist: List<VideoItem>,
    onVideoSelected: (VideoItem) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current

    RightSideFloatingPanelOverlay(
        onDismiss = onDismiss,
        title = strings.formatVideoPlaylistCount(playlist.size),
        titleIcon = Icons.Filled.PlaylistPlay,
        titleIconTint = MixBlue,
        modifier = Modifier.testTag("video_playlist_sheet")
    ) {
        val isLandscapePanel = LocalPanelIsLandscape.current
        if (playlist.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isLandscapePanel) Modifier.weight(1f) else Modifier.heightIn(min = 120.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.noVideosFound,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = isLandscapePanel),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(playlist, key = { it.uri }) { video ->
                    val isPlaying = video.uri == currentVideo.uri
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.CARD)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isPlaying) Color(0x330099FF) else PlayerPanelCardBackground)
                            .border(
                                width = if (isPlaying) 1.5.dp else 1.dp,
                                color = if (isPlaying) MixBlue else PlayerPanelCardBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                onVideoSelected(video)
                                onDismiss()
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Resolution Badge
                        Box(
                            modifier = Modifier
                                .size(width = 68.dp, height = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isPlaying) MixBlue else Color(0x33FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = video.resolution,
                                color = Color.White,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.title,
                                color = if (isPlaying) MixBlue else Color.White,
                                fontFamily = appFontFamilyFor(video.title),
                                fontSize = 13.5.sp,
                                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = video.formattedDuration,
                                color = Color.White.copy(alpha = 0.65f),
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

