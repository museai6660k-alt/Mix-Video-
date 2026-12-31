package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.LocalAppFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.util.MediaFileNameValidator

/**
 * Reusable Premium White & Blue Rename dialog.
 * Displays the current filename, automatically locks/preserves the original file extension,
 * validates empty/invalid/duplicate names in real time, and returns only the validated base name.
 */
@Composable
fun RenameMediaDialog(
    currentFileName: String,
    existingFileNamesLower: Set<String>,
    externalError: String? = null,
    onConfirm: (newBaseName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val parts = remember(currentFileName) {
        MediaFileNameValidator.splitBaseAndExtension(currentFileName)
    }
    var baseNameInput by remember(currentFileName) { mutableStateOf(parts.baseName) }
    var serverError by remember(externalError) { mutableStateOf(externalError) }

    val liveError = remember(baseNameInput, parts.extensionWithDot, existingFileNamesLower) {
        if (baseNameInput.trim().equals(parts.baseName.trim(), ignoreCase = false)) {
            null
        } else {
            MediaFileNameValidator.validateNewBaseName(
                rawBaseName = baseNameInput,
                originalExtensionWithDot = parts.extensionWithDot,
                existingFileNamesLower = existingFileNamesLower
            )
        }
    }
    val displayedError = liveError ?: serverError
    val canConfirm = baseNameInput.trim().isNotEmpty() && liveError == null

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .widthIn(max = 420.dp)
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
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(22.dp)
                .testTag("rename_media_dialog")
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(theme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = theme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = strings.renameFileTitle,
                        color = theme.textPrimary,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = strings.currentFileNameLabel,
                    color = theme.textMuted,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = currentFileName,
                    color = theme.textSecondary,
                    fontFamily = appFontFamilyFor(currentFileName),
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = baseNameInput,
                    onValueChange = {
                        baseNameInput = it
                        serverError = null
                    },
                    label = { Text(strings.newFileNameLabel, fontFamily = LocalAppFontFamily.current) },
                    isError = displayedError != null,
                    singleLine = true,
                    suffix = if (parts.extensionWithDot.isNotEmpty()) {
                        {
                            Text(
                                text = parts.extensionWithDot,
                                color = theme.primary,
                                fontFamily = LocalAppFontFamily.current,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(theme.primary.copy(alpha = 0.1f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("rename_extension_badge")
                            )
                        }
                    } else null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.primary,
                        unfocusedBorderColor = theme.border,
                        errorBorderColor = StatusDanger,
                        focusedLabelColor = theme.primary,
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        cursorColor = theme.primary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_input_field")
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (displayedError != null) {
                    Text(
                        text = displayedError,
                        color = StatusDanger,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("rename_error_text")
                    )
                } else if (parts.extensionWithDot.isNotEmpty()) {
                    Text(
                        text = strings.extensionPreservedHint,
                        color = theme.textMuted,
                        fontFamily = LocalAppFontFamily.current,
                        fontSize = 11.5.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .press3D(style = Press3DStyle.BUTTON)
                            .testTag("rename_cancel_button")
                    ) {
                        Text(
                            text = strings.cancel,
                            color = theme.textSecondary,
                            fontFamily = LocalAppFontFamily.current,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = { onConfirm(baseNameInput.trim()) },
                        enabled = canConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .press3D(style = Press3DStyle.BUTTON, enabled = canConfirm)
                            .testTag("rename_confirm_button")
                    ) {
                        Text(
                            text = strings.rename,
                            fontFamily = LocalAppFontFamily.current,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
