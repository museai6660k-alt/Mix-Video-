package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.playback.AudioEqPreset
import com.example.playback.AudioEqualizerState
import com.example.playback.VideoEqPreset
import com.example.playback.VideoEqualizerState
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import kotlin.math.abs
import kotlin.math.roundToInt

enum class EqualizerTab {
    VIDEO,
    AUDIO
}

/**
 * Translucent black (non-glassmorphic) Video & Audio Equalizer panel matched to Player Settings.
 * Centered vertically in 9:16 portrait and docked to the right side in 16:9 landscape so the
 * video remains visible on the left and behind the panel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerEqualizerDialog(
    videoState: VideoEqualizerState,
    audioState: AudioEqualizerState,
    customVideoPresets: List<VideoEqPreset>,
    customAudioPresets: List<AudioEqPreset>,
    onVideoStateChange: (VideoEqualizerState) -> Unit,
    onAudioStateChange: (AudioEqualizerState) -> Unit,
    onResetVideo: () -> Unit,
    onResetAudio: () -> Unit,
    onSaveVideoPreset: (String) -> Unit,
    onDeleteVideoPreset: (String) -> Unit,
    onSaveAudioPreset: (String) -> Unit,
    onDeleteAudioPreset: (String) -> Unit,
    onDismiss: () -> Unit,
    initialTab: EqualizerTab = EqualizerTab.VIDEO
) {
    BackHandler(onBack = onDismiss)

    // Flat translucent black palette matching Player Settings (explicitly NO glassmorphism or blur)
    val panelSurface = PlayerPanelBackgroundColor
    val saveDialogSurface = Color(0xE60B0F14)
    val subtleSurface = PlayerPanelCardBackground
    val borderColor = PlayerPanelBorder
    val cardBorderColor = PlayerPanelCardBorder
    val trackInactiveColor = Color(0x40FFFFFF)
    val textPrimary = Color.White
    val textSecondary = Color.White.copy(alpha = 0.72f)
    val accentBlue = MixBlue

    var selectedTab by remember { mutableStateOf(initialTab) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var presetErrorText by remember { mutableStateOf<String?>(null) }
    val reservedErrorMsg = stringResource(R.string.equalizer_preset_name_reserved)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    if (!showSaveDialog) onDismiss()
                }
            }
            .testTag("equalizer_dialog_backdrop")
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

        // Dim lightly in portrait only; keep landscape video on the left completely unobstructed
        if (!isLandscape) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
            )
        }

        val panelModifier = if (isLandscape) {
            // Landscape Mode (16:9): dock compact translucent black panel on the RIGHT edge
            val panelStartSafeMargin = maxOf(12.dp, navLeft, cutoutLeft)
            val panelEndMargin = maxOf(12.dp, navRight, cutoutRight)
            val panelTopMargin = maxOf(8.dp, topInset, cutoutTop)
            val panelBottomMargin = maxOf(8.dp, bottomInset, cutoutBottom)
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
            // Portrait Mode (9:16): keep vertical Equalizer centered with balanced safe margins
            val safeHorizontalMargin = maxOf(14.dp, navLeft, navRight, cutoutLeft, cutoutRight)
            val availableWidth = (maxWidth - safeHorizontalMargin * 2).coerceAtLeast(0.dp)
            val portraitPanelWidth = minOf(availableWidth, 400.dp)
            val safeTopMargin = maxOf(20.dp, topInset + 8.dp, cutoutTop + 8.dp)
            val safeBottomMargin = maxOf(20.dp, bottomInset + 8.dp, cutoutBottom + 8.dp)
            val availableHeight = (maxHeight - safeTopMargin - safeBottomMargin).coerceAtLeast(200.dp)
            val portraitMaxHeight = minOf(
                availableHeight,
                maxHeight * 0.85f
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

        Surface(
            shape = RoundedCornerShape(if (isLandscape) 16.dp else 20.dp),
            color = panelSurface,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 0.dp,
            modifier = panelModifier
                .panel3DEnter()
                .pointerInput(Unit) {
                    detectTapGestures { }
                }
                .testTag("equalizer_dialog_card")
        ) {
            Column(
                modifier = (if (isLandscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .padding(
                        horizontal = if (isLandscape) 12.dp else 16.dp,
                        vertical = if (isLandscape) 8.dp else 14.dp
                    )
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isLandscape) 32.dp else 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accentBlue.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_equalizer),
                            contentDescription = null,
                            tint = accentBlue,
                            modifier = Modifier.size(if (isLandscape) 18.dp else 20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.equalizer_title),
                        color = textPrimary,
                        fontSize = if (isLandscape) 16.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .press3D(style = Press3DStyle.ICON)
                            .testTag("equalizer_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.equalizer_close),
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isLandscape) 2.dp else 6.dp))

                // Separate Video / Audio Segmented Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(subtleSurface)
                        .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                        .padding(if (isLandscape) 2.dp else 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    EqualizerTabButton(
                        label = stringResource(R.string.equalizer_tab_video),
                        icon = Icons.Filled.Videocam,
                        selected = selectedTab == EqualizerTab.VIDEO,
                        accentBlue = accentBlue,
                        unselectedTextColor = textSecondary,
                        onClick = { selectedTab = EqualizerTab.VIDEO },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("equalizer_tab_video")
                    )
                    EqualizerTabButton(
                        label = stringResource(R.string.equalizer_tab_audio),
                        icon = Icons.Filled.Audiotrack,
                        selected = selectedTab == EqualizerTab.AUDIO,
                        accentBlue = accentBlue,
                        unselectedTextColor = textSecondary,
                        onClick = { selectedTab = EqualizerTab.AUDIO },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("equalizer_tab_audio")
                    )
                }

                Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 10.dp))

                // Scrollable Content Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = isLandscape)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 10.dp)
                ) {
                    if (selectedTab == EqualizerTab.VIDEO) {
                        VideoEqualizerTabContent(
                            state = videoState,
                            customPresets = customVideoPresets,
                            accentBlue = accentBlue,
                            subtleSurface = subtleSurface,
                            borderColor = cardBorderColor,
                            trackInactiveColor = trackInactiveColor,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            compact = isLandscape,
                            onStateChange = onVideoStateChange,
                            onDeletePreset = onDeleteVideoPreset
                        )
                    } else {
                        AudioEqualizerTabContent(
                            state = audioState,
                            customPresets = customAudioPresets,
                            accentBlue = accentBlue,
                            subtleSurface = subtleSurface,
                            borderColor = cardBorderColor,
                            trackInactiveColor = trackInactiveColor,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            compact = isLandscape,
                            onStateChange = onAudioStateChange,
                            onDeletePreset = onDeleteAudioPreset
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 10.dp))
                HorizontalDivider(color = cardBorderColor, thickness = 1.dp)
                Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 10.dp))

                // Bottom Action Bar: Independent Reset, Save Preset, Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (selectedTab == EqualizerTab.VIDEO) {
                                onResetVideo()
                            } else {
                                onResetAudio()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = subtleSurface,
                            contentColor = textPrimary
                        ),
                        border = BorderStroke(1.dp, cardBorderColor),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .press3D(style = Press3DStyle.BUTTON)
                            .heightIn(min = 48.dp)
                            .testTag(
                                if (selectedTab == EqualizerTab.VIDEO) "equalizer_reset_video_button"
                                else "equalizer_reset_audio_button"
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                if (selectedTab == EqualizerTab.VIDEO) R.string.equalizer_reset_video
                                else R.string.equalizer_reset_audio
                            ),
                            color = textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            presetNameInput = ""
                            presetErrorText = null
                            showSaveDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = accentBlue.copy(alpha = 0.14f),
                            contentColor = accentBlue
                        ),
                        border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .press3D(style = Press3DStyle.BUTTON)
                            .heightIn(min = 48.dp)
                            .testTag("equalizer_save_preset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = accentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.equalizer_save_preset),
                            color = accentBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentBlue,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = if (isLandscape) 12.dp else 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .press3D(style = Press3DStyle.BUTTON)
                            .heightIn(min = 48.dp)
                            .testTag("equalizer_done_button")
                    ) {
                        Text(
                            text = stringResource(R.string.equalizer_done),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Save Custom Preset Inline Modal
        if (showSaveDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
                    .pointerInput(Unit) {
                        detectTapGestures { showSaveDialog = false }
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = saveDialogSurface,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = 20.dp,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(min = 260.dp, max = 380.dp)
                        .fillMaxWidth()
                        .panel3DEnter()
                        .pointerInput(Unit) {
                            detectTapGestures { }
                        }
                        .testTag("equalizer_save_preset_dialog")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.equalizer_save_preset_title),
                            color = textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = presetNameInput,
                            onValueChange = {
                                presetNameInput = it.take(28)
                                presetErrorText = null
                            },
                            singleLine = true,
                            placeholder = {
                                Text(stringResource(R.string.equalizer_preset_name_hint), color = textSecondary)
                            },
                            isError = presetErrorText != null,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accentBlue,
                                unfocusedBorderColor = borderColor,
                                focusedTextColor = textPrimary,
                                unfocusedTextColor = textPrimary,
                                cursorColor = accentBlue
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("equalizer_preset_name_input")
                        )
                        presetErrorText?.let { err ->
                            Text(
                                text = err,
                                color = Color(0xFFD93025),
                                fontSize = 12.sp
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { showSaveDialog = false },
                                modifier = Modifier
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.equalizer_cancel),
                                    color = textSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    val trimmed = presetNameInput.trim()
                                    if (trimmed.isEmpty()) {
                                        presetErrorText = reservedErrorMsg
                                        return@Button
                                    }
                                    val isReserved = if (selectedTab == EqualizerTab.VIDEO) {
                                        VideoEqualizerState.BUILT_IN_PRESETS.any {
                                            it.name.equals(trimmed, ignoreCase = true)
                                        }
                                    } else {
                                        AudioEqualizerState.BUILT_IN_PRESETS.any {
                                            it.name.equals(trimmed, ignoreCase = true)
                                        }
                                    }
                                    if (isReserved) {
                                        presetErrorText = reservedErrorMsg
                                        return@Button
                                    }
                                    if (selectedTab == EqualizerTab.VIDEO) {
                                        onSaveVideoPreset(trimmed)
                                    } else {
                                        onSaveAudioPreset(trimmed)
                                    }
                                    showSaveDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentBlue,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 48.dp)
                                    .testTag("equalizer_confirm_save_preset_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.equalizer_save),
                                    fontWeight = FontWeight.Bold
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
private fun EqualizerTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentBlue: Color,
    unselectedTextColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentBlue else Color.Transparent,
        animationSpec = tween(110),
        label = "eqTabBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else unselectedTextColor,
        animationSpec = tween(110),
        label = "eqTabContent"
    )

    Row(
        modifier = modifier
            .press3D(style = Press3DStyle.BUTTON)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun VideoEqualizerTabContent(
    state: VideoEqualizerState,
    customPresets: List<VideoEqPreset>,
    accentBlue: Color,
    subtleSurface: Color,
    borderColor: Color,
    trackInactiveColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    compact: Boolean,
    onStateChange: (VideoEqualizerState) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    val allPresets = remember(customPresets) {
        VideoEqualizerState.BUILT_IN_PRESETS + customPresets
    }

    Text(
        text = stringResource(R.string.equalizer_presets),
        color = textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        allPresets.forEach { preset ->
            EqualizerPresetChip(
                label = preset.name,
                selected = state.presetName.equals(preset.name, ignoreCase = true),
                isCustom = preset.isCustom,
                accentBlue = accentBlue,
                subtleSurface = subtleSurface,
                borderColor = borderColor,
                textPrimary = textPrimary,
                onClick = { onStateChange(preset.state.copy(presetName = preset.name)) },
                onDelete = { onDeletePreset(preset.name) },
                testTag = "video_eq_preset_${preset.name.lowercase().replace(' ', '_')}"
            )
        }
    }

    if (!compact) {
        Spacer(modifier = Modifier.height(2.dp))
    }

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_brightness),
        iconDrawableRes = R.drawable.ic_eq_brightness,
        valueText = formatSignedPercent(state.brightness * 100f),
        value = state.brightness,
        valueRange = VideoEqualizerState.MIN_BRIGHTNESS..VideoEqualizerState.MAX_BRIGHTNESS,
        onValueChange = {
            onStateChange(
                state.copy(brightness = it, presetName = VideoEqualizerState.CUSTOM_PRESET_NAME).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "video_eq_slider_brightness"
    )

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_contrast),
        iconDrawableRes = R.drawable.ic_eq_contrast,
        valueText = "${(state.contrast * 100f).roundToInt()}%",
        value = state.contrast,
        valueRange = VideoEqualizerState.MIN_CONTRAST..VideoEqualizerState.MAX_CONTRAST,
        onValueChange = {
            onStateChange(
                state.copy(contrast = it, presetName = VideoEqualizerState.CUSTOM_PRESET_NAME).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "video_eq_slider_contrast"
    )

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_saturation),
        icon = Icons.Filled.Palette,
        valueText = "${(state.saturation * 100f).roundToInt()}%",
        value = state.saturation,
        valueRange = VideoEqualizerState.MIN_SATURATION..VideoEqualizerState.MAX_SATURATION,
        onValueChange = {
            onStateChange(
                state.copy(saturation = it, presetName = VideoEqualizerState.CUSTOM_PRESET_NAME).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "video_eq_slider_saturation"
    )

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_hue),
        icon = Icons.Filled.Palette,
        valueText = "${if (state.hue.roundToInt() > 0) "+" else ""}${state.hue.roundToInt()}°",
        value = state.hue,
        valueRange = VideoEqualizerState.MIN_HUE..VideoEqualizerState.MAX_HUE,
        onValueChange = {
            onStateChange(
                state.copy(hue = it, presetName = VideoEqualizerState.CUSTOM_PRESET_NAME).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "video_eq_slider_hue"
    )

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_sharpness),
        iconDrawableRes = R.drawable.ic_eq_sharpness,
        valueText = "${(state.sharpness * 100f).roundToInt()}%",
        value = state.sharpness,
        valueRange = VideoEqualizerState.MIN_SHARPNESS..VideoEqualizerState.MAX_SHARPNESS,
        onValueChange = {
            onStateChange(
                state.copy(sharpness = it, presetName = VideoEqualizerState.CUSTOM_PRESET_NAME).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "video_eq_slider_sharpness"
    )
}

@Composable
private fun AudioEqualizerTabContent(
    state: AudioEqualizerState,
    customPresets: List<AudioEqPreset>,
    accentBlue: Color,
    subtleSurface: Color,
    borderColor: Color,
    trackInactiveColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    compact: Boolean,
    onStateChange: (AudioEqualizerState) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    val allPresets = remember(customPresets) {
        AudioEqualizerState.BUILT_IN_PRESETS + customPresets
    }

    Text(
        text = stringResource(R.string.equalizer_presets),
        color = textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        allPresets.forEach { preset ->
            EqualizerPresetChip(
                label = preset.name,
                selected = state.presetName.equals(preset.name, ignoreCase = true),
                isCustom = preset.isCustom,
                accentBlue = accentBlue,
                subtleSurface = subtleSurface,
                borderColor = borderColor,
                textPrimary = textPrimary,
                onClick = { onStateChange(preset.state.copy(presetName = preset.name)) },
                onDelete = { onDeletePreset(preset.name) },
                testTag = "audio_eq_preset_${preset.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
            )
        }
    }

    Text(
        text = stringResource(R.string.equalizer_ten_band),
        color = textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )

    // 10-Band Vertical Equalizer Container
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = subtleSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_eq_ten_band_container")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = if (compact) 8.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AudioEqualizerState.BAND_LABELS.forEachIndexed { idx, freqLabel ->
                val bandDb = state.bandLevelsDb.getOrNull(idx) ?: 0f
                VerticalEqBandSlider(
                    freqLabel = freqLabel,
                    valueDb = bandDb,
                    accentBlue = accentBlue,
                    trackInactiveColor = trackInactiveColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    onValueChange = { newDb ->
                        val updatedBands = state.bandLevelsDb.toMutableList().apply {
                            while (size < AudioEqualizerState.BAND_COUNT) add(0f)
                            this[idx] = newDb.coerceIn(
                                AudioEqualizerState.MIN_BAND_DB,
                                AudioEqualizerState.MAX_BAND_DB
                            )
                        }
                        onStateChange(
                            state.copy(
                                bandLevelsDb = updatedBands,
                                presetName = AudioEqualizerState.CUSTOM_PRESET_NAME
                            ).clamped()
                        )
                    },
                    modifier = Modifier.testTag("audio_eq_band_$idx")
                )
            }
        }
    }

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_bass_boost),
        icon = Icons.Filled.VolumeUp,
        valueText = "${(state.bassBoost / 10f).roundToInt()}%",
        value = state.bassBoost.toFloat(),
        valueRange = AudioEqualizerState.MIN_BASS_BOOST.toFloat()..AudioEqualizerState.MAX_BASS_BOOST.toFloat(),
        onValueChange = {
            onStateChange(
                state.copy(
                    bassBoost = it.roundToInt(),
                    presetName = AudioEqualizerState.CUSTOM_PRESET_NAME
                ).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "audio_eq_slider_bass_boost"
    )

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_treble),
        icon = Icons.Filled.Audiotrack,
        valueText = formatSignedDb(state.treble),
        value = state.treble,
        valueRange = AudioEqualizerState.MIN_TREBLE_DB..AudioEqualizerState.MAX_TREBLE_DB,
        onValueChange = {
            onStateChange(
                state.copy(
                    treble = it,
                    presetName = AudioEqualizerState.CUSTOM_PRESET_NAME
                ).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "audio_eq_slider_treble"
    )

    EqualizerLabeledSlider(
        label = stringResource(R.string.equalizer_balance),
        icon = Icons.Filled.VolumeUp,
        valueText = AudioEqualizerState.formatBalanceLabel(state.balance),
        value = state.balance,
        valueRange = AudioEqualizerState.MIN_BALANCE..AudioEqualizerState.MAX_BALANCE,
        onValueChange = {
            val snapped = if (abs(it) < 0.04f) 0f else it
            onStateChange(
                state.copy(
                    balance = snapped,
                    presetName = AudioEqualizerState.CUSTOM_PRESET_NAME
                ).clamped()
            )
        },
        accentBlue = accentBlue,
        subtleSurface = subtleSurface,
        borderColor = borderColor,
        trackInactiveColor = trackInactiveColor,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        compact = compact,
        testTag = "audio_eq_slider_balance"
    )
}

@Composable
private fun EqualizerPresetChip(
    label: String,
    selected: Boolean,
    isCustom: Boolean,
    accentBlue: Color,
    subtleSurface: Color,
    borderColor: Color,
    textPrimary: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentBlue else subtleSurface,
        border = BorderStroke(1.dp, if (selected) accentBlue else borderColor),
        modifier = Modifier
            .press3D(style = Press3DStyle.BUTTON)
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(
                start = 12.dp,
                end = if (isCustom) 4.dp else 12.dp,
                top = 6.dp,
                bottom = 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (isCustom) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .press3D(style = Press3DStyle.ICON)
                        .testTag("${testTag}_delete")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.equalizer_delete_preset_desc),
                        tint = if (selected) Color.White else textPrimary.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EqualizerLabeledSlider(
    label: String,
    icon: ImageVector? = null,
    iconDrawableRes: Int? = null,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentBlue: Color,
    subtleSurface: Color,
    borderColor: Color,
    trackInactiveColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    compact: Boolean,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = subtleSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (iconDrawableRes != null) {
                    Icon(
                        painter = painterResource(iconDrawableRes),
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    color = textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentBlue.copy(alpha = 0.22f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = valueText,
                        color = textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("${testTag}_value")
                    )
                }
            }

            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = accentBlue,
                    activeTrackColor = accentBlue,
                    inactiveTrackColor = trackInactiveColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(testTag)
            )
        }
    }
}

@Composable
private fun VerticalEqBandSlider(
    freqLabel: String,
    valueDb: Float,
    accentBlue: Color,
    trackInactiveColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val minDb = AudioEqualizerState.MIN_BAND_DB
    val maxDb = AudioEqualizerState.MAX_BAND_DB
    var trackHeightPx by remember { mutableStateOf(1f) }

    fun yToDb(yPx: Float): Float {
        val ratio = (1f - (yPx / trackHeightPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
        val raw = minDb + ratio * (maxDb - minDb)
        return (raw * 2f).roundToInt() / 2f
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(min = 48.dp)
            .semantics {
                contentDescription = "$freqLabel ${formatSignedDb(valueDb)}"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = valueDb,
                    range = minDb..maxDb
                )
            }
    ) {
        Text(
            text = formatShortDb(valueDb),
            color = if (abs(valueDb) >= 0.25f) accentBlue else textSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .width(48.dp)
                .height(126.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onValueChange(yToDb(offset.y))
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        onValueChange(yToDb(change.position.y))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val padY = 10.dp.toPx()
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val centerY = padY + usableH * 0.5f
                val norm = ((valueDb - minDb) / (maxDb - minDb)).coerceIn(0f, 1f)
                val thumbY = padY + (1f - norm) * usableH
                val trackW = 4.dp.toPx()

                // Inactive vertical track
                drawRoundRect(
                    color = trackInactiveColor,
                    topLeft = Offset(cx - trackW / 2f, padY),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                // Zero dB midpoint tick
                drawLine(
                    color = textSecondary.copy(alpha = 0.45f),
                    start = Offset(cx - 8.dp.toPx(), centerY),
                    end = Offset(cx + 8.dp.toPx(), centerY),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Active blue bar anchored at 0 dB center line
                val topY = minOf(centerY, thumbY)
                val barH = abs(centerY - thumbY)
                if (barH > 0.5f) {
                    drawRoundRect(
                        color = accentBlue,
                        topLeft = Offset(cx - trackW / 2f, topY),
                        size = Size(trackW, barH),
                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                    )
                }

                // Crisp circular thumb with white ring
                drawCircle(
                    color = Color.White,
                    radius = 8.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
                drawCircle(
                    color = accentBlue,
                    radius = 6.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = freqLabel,
            color = textPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

private fun formatSignedPercent(value: Float): String {
    val v = value.roundToInt()
    return if (v > 0) "+$v%" else "$v%"
}

private fun formatSignedDb(valueDb: Float): String {
    val rounded = (valueDb * 2f).roundToInt() / 2f
    val display = if (rounded % 1f == 0f) rounded.toInt().toString() else String.format("%.1f", rounded)
    return if (rounded > 0f) "+${display}dB" else "${display}dB"
}

private fun formatShortDb(valueDb: Float): String {
    val v = valueDb.roundToInt()
    return if (v > 0) "+$v" else "$v"
}
