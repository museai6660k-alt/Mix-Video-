package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.speech.RecognitionPath
import com.example.speech.VoiceLanguageMode
import com.example.speech.VoiceSearchPhase
import com.example.speech.VoiceSearchUiState
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D

@Composable
fun VoiceSearchDialog(
    state: VoiceSearchUiState,
    onSelectLanguageMode: (VoiceLanguageMode) -> Unit,
    onRetry: () -> Unit,
    onDoneSpeaking: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = com.example.ui.language.LocalAppStrings.current

    val pulseScale by animateFloatAsState(
        targetValue = if (state.phase == VoiceSearchPhase.LISTENING) {
            1.0f + (state.rmsLevel * 0.28f)
        } else {
            1.0f
        },
        animationSpec = tween(durationMillis = 90),
        label = "voice_rms_pulse"
    )

    val (modeBadgeLabel, modeBadgeIcon, modeBadgeTint) = when (state.recognitionPath) {
        RecognitionPath.ONLINE_SERVICE -> Triple(strings.voiceOnline, Icons.Filled.CloudDone, theme.primary)
        RecognitionPath.ON_DEVICE_OFFLINE -> Triple(strings.voiceOfflineModel, Icons.Filled.OfflinePin, theme.primary)
        RecognitionPath.LEGACY_OFFLINE_FALLBACK -> Triple(strings.voiceOfflineCheck, Icons.Filled.CloudOff, theme.textSecondary)
        RecognitionPath.UNAVAILABLE -> Triple(strings.voiceUnavailable, Icons.Filled.CloudOff, StatusDanger)
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .panel3DEnter()
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1800A2FF)
                        )
                    } else Modifier
                )
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 22.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 22.dp))
                .padding(20.dp)
                .testTag("voice_search_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header + Online/Offline status badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.voiceSearch,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = modeBadgeIcon,
                        contentDescription = modeBadgeLabel,
                        tint = modeBadgeTint,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = modeBadgeLabel,
                        color = modeBadgeTint,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("voice_mode_badge")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Language Switcher: Mixed Bangla + English, Bangla (bn-BD), English (en-US)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceLanguageMode.entries.forEach { mode ->
                    val isSelected = mode == state.languageMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .press3D(style = Press3DStyle.BUTTON)
                            .clip(RoundedCornerShape(if (theme.isPremiumLight) 14.dp else 10.dp))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) theme.primary else theme.border,
                                shape = RoundedCornerShape(if (theme.isPremiumLight) 14.dp else 10.dp)
                            )
                            .clickable { onSelectLanguageMode(mode) }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("voice_lang_${mode.name}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.chipLabel,
                            color = if (isSelected) theme.primary else theme.textSecondary,
                            fontFamily = appFontFamilyFor(mode.chipLabel),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Animated Microphone Visual Feedback
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(96.dp)
            ) {
                if (state.phase == VoiceSearchPhase.LISTENING) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                            }
                            .clip(CircleShape)
                            .background(theme.primary.copy(alpha = 0.16f))
                    )
                }

                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .press3D(
                            style = Press3DStyle.PRIMARY_FAB,
                            enabled = state.phase == VoiceSearchPhase.ERROR || state.phase == VoiceSearchPhase.LISTENING
                        )
                        .clip(CircleShape)
                        .background(
                            when (state.phase) {
                                VoiceSearchPhase.ERROR -> StatusDanger.copy(alpha = 0.15f)
                                VoiceSearchPhase.LISTENING -> theme.primary
                                else -> theme.tonalSurface
                            }
                        )
                        .clickable(
                            enabled = state.phase == VoiceSearchPhase.ERROR ||
                                state.phase == VoiceSearchPhase.LISTENING
                        ) {
                            if (state.phase == VoiceSearchPhase.ERROR) {
                                onRetry()
                            } else if (state.phase == VoiceSearchPhase.LISTENING) {
                                onDoneSpeaking()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when (state.phase) {
                        VoiceSearchPhase.CHECKING,
                        VoiceSearchPhase.PROCESSING -> CircularProgressIndicator(
                            color = theme.primary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        VoiceSearchPhase.ERROR -> Icon(
                            imageVector = if (state.recognitionPath == RecognitionPath.UNAVAILABLE) {
                                Icons.Filled.MicOff
                            } else {
                                Icons.Filled.ErrorOutline
                            },
                            contentDescription = strings.voiceRecognitionIssue,
                            tint = StatusDanger,
                            modifier = Modifier.size(30.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = strings.listeningMicrophone,
                            tint = if (state.phase == VoiceSearchPhase.LISTENING) Color.White else theme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Status / Live Partial Transcript / Clear Error Message
            val statusText = when (state.phase) {
                VoiceSearchPhase.CHECKING -> strings.voiceCheckingEngine
                VoiceSearchPhase.LISTENING -> {
                    if (state.partialTranscript.isNotBlank()) {
                        state.partialTranscript
                    } else if (state.isSpeechDetected) {
                        strings.voiceListening
                    } else {
                        strings.voiceSpeakNow
                    }
                }
                VoiceSearchPhase.PROCESSING -> {
                    if (state.partialTranscript.isNotBlank()) {
                        state.partialTranscript
                    } else {
                        strings.voiceFinalizing
                    }
                }
                VoiceSearchPhase.ERROR -> state.errorMessage ?: strings.voiceCouldNotHear
                VoiceSearchPhase.IDLE -> strings.voiceReady
            }

            Text(
                text = statusText,
                color = if (state.phase == VoiceSearchPhase.ERROR) StatusDanger else theme.textPrimary,
                fontFamily = appFontFamilyFor(statusText),
                fontSize = if (state.partialTranscript.isNotBlank() && state.phase != VoiceSearchPhase.ERROR) 16.sp else 13.5.sp,
                fontWeight = if (state.partialTranscript.isNotBlank()) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_status_text")
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .press3D(style = Press3DStyle.BUTTON)
                        .testTag("voice_cancel_button")
                ) {
                    Text(
                        text = strings.cancel,
                        color = theme.textSecondary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (state.phase == VoiceSearchPhase.ERROR) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .press3D(style = Press3DStyle.BUTTON)
                            .testTag("voice_retry_button")
                    ) {
                        Text(
                            text = strings.voiceSpeakAgain,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else if (state.phase == VoiceSearchPhase.LISTENING && state.partialTranscript.isNotBlank()) {
                    Button(
                        onClick = onDoneSpeaking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .press3D(style = Press3DStyle.BUTTON)
                            .testTag("voice_done_button")
                    ) {
                        Text(
                            text = strings.search,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
