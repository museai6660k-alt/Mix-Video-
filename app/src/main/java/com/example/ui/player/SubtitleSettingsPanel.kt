package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.playback.SubtitleStyleConfig
import com.example.playback.SubtitleTrackOption
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.LocalAppFontFamily
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.press3D
import com.example.ui.theme.switch3DToggle
import java.util.Locale
import kotlin.math.roundToInt

private val SUBTITLE_COLOR_PRESETS = listOf(
    0xFFFFFFFFL, // Crisp White
    0xFFFACC15L, // Warm Yellow
    0xFF38BDF8L, // Sky Cyan
    0xFF4ADE80L, // Mint Green
    0xFFFB7185L  // Soft Rose
)

@Composable
fun SubtitleSettingsPanel(
    subtitlesEnabled: Boolean,
    onToggleSubtitles: (Boolean) -> Unit,
    tracks: List<SubtitleTrackOption>,
    onSelectTrack: (SubtitleTrackOption) -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    styleConfig: SubtitleStyleConfig,
    onFontSizeChange: (Float) -> Unit,
    onColorChange: (Long) -> Unit,
    onBottomPositionChange: (Int) -> Unit,
    onTimingOffsetChange: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current

    RightSideFloatingPanelOverlay(
        onDismiss = onDismiss,
        title = strings.subtitles,
        titleIcon = Icons.Filled.Subtitles,
        titleIconTint = MixBlue,
        modifier = Modifier.testTag("subtitle_settings_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Enable / Disable Subtitle Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.subtitleEnable,
                    color = Color.White,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = subtitlesEnabled,
                    onCheckedChange = onToggleSubtitles,
                    modifier = Modifier
                        .press3D(style = Press3DStyle.ICON)
                        .switch3DToggle(checked = subtitlesEnabled)
                        .testTag("subtitle_enable_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MixBlue,
                        uncheckedTrackColor = Color(0x33FFFFFF),
                        uncheckedThumbColor = Color(0xFFCBD5E1),
                        uncheckedBorderColor = Color(0x40FFFFFF)
                    )
                )
            }

            // Load External Subtitle File (.srt / .vtt / .ass / .sub)
            Button(
                onClick = onLoadExternalSubtitle,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MixBlue,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .press3D(style = Press3DStyle.BUTTON)
                    .heightIn(min = 48.dp)
                    .testTag("subtitle_load_file_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.loadSubtitleFile,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Subtitle Tracks List
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.subtitleTrack,
                    color = Color.White.copy(alpha = 0.72f),
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (tracks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PlayerPanelCardBackground)
                            .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = strings.noSubtitlesFound,
                            color = Color.White.copy(alpha = 0.7f),
                            fontFamily = LocalAppFontFamily.current,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    tracks.forEach { track ->
                        val isSelected = track.isSelected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .press3D(style = Press3DStyle.CARD)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) Color(0x330099FF) else PlayerPanelCardBackground)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) MixBlue else PlayerPanelCardBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTrack(track) }
                                .testTag("subtitle_track_${track.id}")
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.label,
                                    color = if (isSelected) MixBlue else Color.White,
                                    fontFamily = LocalAppFontFamily.current,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (track.languageCode.isNotBlank()) {
                                    Text(
                                        text = track.languageCode.uppercase(Locale.US),
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontFamily = LocalAppFontFamily.current,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = strings.selected,
                                    tint = MixBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Font Size Slider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.subtitleFontSize,
                        color = Color.White,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${styleConfig.fontSizeSp.roundToInt()} sp",
                        color = MixBlue,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = styleConfig.fontSizeSp.coerceIn(12f, 32f),
                    onValueChange = { onFontSizeChange(it.roundToInt().toFloat()) },
                    valueRange = 12f..32f,
                    modifier = Modifier.testTag("subtitle_font_size_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = MixBlue,
                        activeTrackColor = MixBlue,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    )
                )
            }

            // Text Color Picker
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = strings.subtitleTextColor,
                    color = Color.White,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SUBTITLE_COLOR_PRESETS.forEachIndexed { idx, hex ->
                        val isSelected = styleConfig.textColorHex == hex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                                .clip(CircleShape)
                                .clickable { onColorChange(hex) }
                                .testTag("subtitle_color_swatch_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex.toInt()))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.5.dp,
                                        color = if (isSelected) MixBlue else Color.White.copy(alpha = 0.6f),
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }
            }

            // Vertical Position Slider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.subtitlePosition,
                        color = Color.White,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${styleConfig.bottomMarginPct}%",
                        color = MixBlue,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = styleConfig.bottomMarginPct.toFloat().coerceIn(4f, 35f),
                    onValueChange = { onBottomPositionChange(it.roundToInt()) },
                    valueRange = 4f..35f,
                    modifier = Modifier.testTag("subtitle_position_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = MixBlue,
                        activeTrackColor = MixBlue,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    )
                )
            }

            // Timing Sync Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPanelCardBackground)
                    .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.subtitleTimingSync,
                        color = Color.White,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    val sec = styleConfig.timingOffsetMs / 1000.0
                    val sign = if (sec > 0.0) "+" else ""
                    Text(
                        text = String.format(Locale.US, "%s%.1fs", sign, sec),
                        color = MixBlue,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("subtitle_sync_value")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val steps = listOf(
                        "-0.5s" to -500L,
                        "-0.1s" to -100L,
                        "0s" to Long.MIN_VALUE,
                        "+0.1s" to 100L,
                        "+0.5s" to 500L
                    )
                    steps.forEach { (label, delta) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .press3D(style = Press3DStyle.BUTTON)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x33FFFFFF))
                                .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    if (delta == Long.MIN_VALUE) {
                                        onTimingOffsetChange(0L)
                                    } else {
                                        onTimingOffsetChange(
                                            (styleConfig.timingOffsetMs + delta).coerceIn(-60_000L, 60_000L)
                                        )
                                    }
                                }
                                .testTag("subtitle_sync_btn_$label"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontFamily = LocalAppFontFamily.current,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
