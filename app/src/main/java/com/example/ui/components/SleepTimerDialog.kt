package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.playback.SleepTimerManager
import com.example.playback.SleepTimerState
import com.example.ui.language.LocalAppStrings
import com.example.ui.player.PlayerPanelCardBackground
import com.example.ui.player.PlayerPanelCardBorder
import com.example.ui.player.RightSideFloatingPanelOverlay
import com.example.ui.theme.AppThemeColors
import com.example.ui.theme.LocalAppFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D

internal data class SleepTimerPalette(
    val containerBackground: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val closeIconTint: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val bannerBackground: Color,
    val accent: Color,
    val cancelTint: Color
)

internal fun resolveSleepTimerPalette(
    theme: AppThemeColors,
    isDarkGlassTheme: Boolean
): SleepTimerPalette = when {
    isDarkGlassTheme -> SleepTimerPalette(
        containerBackground = Color.Transparent,
        primaryText = Color.White,
        secondaryText = Color.White.copy(alpha = 0.72f),
        closeIconTint = Color.White.copy(alpha = 0.85f),
        cardBackground = PlayerPanelCardBackground,
        cardBorder = PlayerPanelCardBorder,
        bannerBackground = Color(0x330099FF),
        accent = MixBlue,
        cancelTint = Color(0xFFEF4444)
    )
    theme.isDark -> SleepTimerPalette(
        containerBackground = theme.dialogBackground,
        primaryText = theme.textPrimary,
        secondaryText = theme.textSecondary,
        closeIconTint = theme.textSecondary,
        cardBackground = theme.surface,
        cardBorder = theme.border,
        bannerBackground = theme.primary.copy(alpha = 0.16f),
        accent = theme.primary,
        cancelTint = Color(0xFFF87171)
    )
    else -> SleepTimerPalette(
        containerBackground = Color.White,
        primaryText = Color(0xFF0F172A),
        secondaryText = Color(0xFF64748B),
        closeIconTint = Color(0xFF475569),
        cardBackground = Color(0xFFF1F5F9),
        cardBorder = Color(0xFFE2E8F0),
        bannerBackground = Color(0xFFE0F2FE),
        accent = MixBlue,
        cancelTint = Color(0xFFEF4444)
    )
}

/**
 * Video Player Sleep Timer panel — styled with the translucent dark glass player aesthetic.
 */
@Composable
fun VideoSleepTimerPanel(
    onTimerStarted: (Int) -> Unit = {},
    onTimerCancelled: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val timerState by SleepTimerManager.state.collectAsState()
    var customInput by remember { mutableStateOf("") }

    RightSideFloatingPanelOverlay(
        onDismiss = onDismiss,
        title = strings.sleepTimer,
        titleIcon = Icons.Filled.Bedtime,
        titleIconTint = MixBlue,
        modifier = Modifier.testTag("video_sleep_timer_panel")
    ) {
        SleepTimerBody(
            timerState = timerState,
            customInput = customInput,
            onCustomInputChange = { raw ->
                customInput = raw.filter { it.isDigit() }.take(3)
            },
            isDarkGlassTheme = true,
            onSelectPreset = { mins ->
                SleepTimerManager.startTimer(mins)
                onTimerStarted(mins)
                onDismiss()
            },
            onSetCustom = { mins ->
                SleepTimerManager.startTimer(mins)
                onTimerStarted(mins)
                onDismiss()
            },
            onCancelTimer = {
                SleepTimerManager.cancelTimer()
                onTimerCancelled()
                onDismiss()
            }
        )
    }
}

/**
 * Audio Player Sleep Timer dialog — follows Light/Dark app theme immediately.
 */
@Composable
fun AudioSleepTimerDialog(
    onTimerStarted: (Int) -> Unit = {},
    onTimerCancelled: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val theme = LocalThemeColors.current
    val palette = resolveSleepTimerPalette(theme = theme, isDarkGlassTheme = false)
    val timerState by SleepTimerManager.state.collectAsState()
    var customInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.containerBackground,
            border = if (theme.isDark) BorderStroke(1.dp, palette.cardBorder) else null,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .panel3DEnter()
                .testTag("audio_sleep_timer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.containerBackground)
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Bedtime,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.sleepTimer,
                            color = palette.primaryText,
                            fontFamily = LocalAppFontFamily.current,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .press3D(style = Press3DStyle.ICON)
                            .testTag("audio_sleep_timer_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = strings.close,
                            tint = palette.closeIconTint
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                SleepTimerBody(
                    timerState = timerState,
                    customInput = customInput,
                    onCustomInputChange = { raw ->
                        customInput = raw.filter { it.isDigit() }.take(3)
                    },
                    isDarkGlassTheme = false,
                    onSelectPreset = { mins ->
                        SleepTimerManager.startTimer(mins)
                        onTimerStarted(mins)
                        onDismiss()
                    },
                    onSetCustom = { mins ->
                        SleepTimerManager.startTimer(mins)
                        onTimerStarted(mins)
                        onDismiss()
                    },
                    onCancelTimer = {
                        SleepTimerManager.cancelTimer()
                        onTimerCancelled()
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun SleepTimerBody(
    timerState: SleepTimerState,
    customInput: String,
    onCustomInputChange: (String) -> Unit,
    isDarkGlassTheme: Boolean,
    onSelectPreset: (Int) -> Unit,
    onSetCustom: (Int) -> Unit,
    onCancelTimer: () -> Unit
) {
    val strings = LocalAppStrings.current
    val theme = LocalThemeColors.current
    val palette = resolveSleepTimerPalette(theme = theme, isDarkGlassTheme = isDarkGlassTheme)
    val primaryTextColor = palette.primaryText
    val secondaryTextColor = palette.secondaryText
    val cardBg = palette.cardBackground
    val cardBorder = palette.cardBorder
    val accentColor = palette.accent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (timerState.isActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.bannerBackground)
                    .border(
                        1.dp,
                        accentColor.copy(alpha = 0.6f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("sleep_timer_countdown_card"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.activeTimer,
                    color = primaryTextColor,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = SleepTimerManager.formatRemainingTime(timerState.remainingMs),
                    color = accentColor,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("sleep_timer_countdown_text")
                )
            }
        }

        val rows = SleepTimerManager.PRESET_MINUTES.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { mins ->
                        val isSelected = timerState.isActive && timerState.totalMinutes == mins
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .press3D(style = Press3DStyle.BUTTON)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isSelected -> accentColor
                                        else -> cardBg
                                    }
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) accentColor else cardBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectPreset(mins) }
                                .testTag("sleep_preset_${mins}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$mins ${strings.minutesShort}",
                                color = if (isSelected) Color.White else primaryTextColor,
                                fontFamily = LocalAppFontFamily.current,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = strings.customTime,
                color = secondaryTextColor,
                fontFamily = LocalAppFontFamily.current,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = onCustomInputChange,
                    placeholder = {
                        Text(
                            text = strings.enterMinutes,
                            color = secondaryTextColor,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = primaryTextColor,
                        unfocusedTextColor = primaryTextColor,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = cardBorder,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        cursorColor = accentColor
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sleep_custom_minutes_input")
                )

                val parsedCustom = customInput.toIntOrNull()
                val isValidCustom = parsedCustom != null &&
                    parsedCustom in SleepTimerManager.MIN_MINUTES..SleepTimerManager.MAX_MINUTES
                Button(
                    onClick = {
                        if (isValidCustom && parsedCustom != null) {
                            onSetCustom(parsedCustom)
                        }
                    },
                    enabled = isValidCustom,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.White,
                        disabledContainerColor = cardBg,
                        disabledContentColor = secondaryTextColor
                    ),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .press3D(style = Press3DStyle.BUTTON, enabled = isValidCustom)
                        .testTag("sleep_custom_set_button")
                ) {
                    Text(
                        text = strings.startTimer,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        if (timerState.isActive) {
            OutlinedButton(
                onClick = onCancelTimer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.cancelTint.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = palette.cancelTint
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .press3D(style = Press3DStyle.BUTTON)
                    .testTag("sleep_cancel_button")
            ) {
                Text(
                    text = strings.cancelTimer,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
