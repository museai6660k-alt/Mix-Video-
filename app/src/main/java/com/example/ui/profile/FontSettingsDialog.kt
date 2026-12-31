package com.example.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.preferences.AppFontSizeOption
import com.example.data.preferences.AppFontWeightOption
import com.example.data.preferences.FontPreferences
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.fontFamilyForWeight
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D

private val DialogCardShape = RoundedCornerShape(22.dp)
private val OptionCardShape = RoundedCornerShape(14.dp)
private val ActionButtonShape = RoundedCornerShape(14.dp)
private val HeaderIconShape = RoundedCornerShape(12.dp)

@Composable
fun FontStyleWeightDialog(
    initialWeight: AppFontWeightOption,
    initialSize: AppFontSizeOption,
    onApply: (AppFontWeightOption, AppFontSizeOption) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = com.example.ui.language.LocalAppStrings.current
    var draftWeight by remember(initialWeight) { mutableStateOf(initialWeight) }
    var draftSize by remember(initialSize) { mutableStateOf(initialSize) }
    val draftFontFamily = remember(draftWeight) { fontFamilyForWeight(draftWeight) }
    val weightRows = remember { AppFontWeightOption.entries.chunked(2) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .panel3DEnter()
                    .clip(DialogCardShape)
                    .background(theme.dialogBackground)
                    .border(1.dp, theme.border, DialogCardShape)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .testTag("font_style_weight_dialog")
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(HeaderIconShape)
                            .background(theme.tonalSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TextFields,
                            contentDescription = null,
                            tint = theme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.fontStyleAndWeight,
                            color = theme.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.fontDialogSubtitle,
                            color = theme.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Font Weight Selection (clean 2x3 equal-size grid: 300 - 800)
                Text(
                    text = strings.fontWeightHeading,
                    color = theme.primary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    weightRows.forEach { rowOptions ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowOptions.forEach { option ->
                                val isSelected = option == draftWeight
                                val optionFamily = remember(option) { fontFamilyForWeight(option) }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .press3D(style = Press3DStyle.BUTTON)
                                        .clip(OptionCardShape)
                                        .background(if (isSelected) theme.primary else theme.surface)
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) theme.primary else theme.border,
                                            shape = OptionCardShape
                                        )
                                        .clickable { draftWeight = option }
                                        .padding(horizontal = 10.dp)
                                        .testTag("font_weight_option_${option.weightValue}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = strings.fontWeightBadge(option),
                                            color = if (isSelected) Color.White else theme.textPrimary,
                                            fontFamily = optionFamily,
                                            fontWeight = option.composeWeight,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (rowOptions.size < 2) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Font Size Selection (clean 4x1 equal-size grid: Small, Normal, Large, X-Large)
                Text(
                    text = strings.fontSizeHeading,
                    color = theme.primary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppFontSizeOption.entries.forEach { sizeOption ->
                        val isSelected = sizeOption == draftSize
                        val sizeScaleRatio = sizeOption.scale / initialSize.scale.coerceAtLeast(0.5f)
                        val previewSp = (13f * sizeScaleRatio).coerceIn(10f, 19f).sp
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(70.dp)
                                .press3D(style = Press3DStyle.BUTTON)
                                .clip(OptionCardShape)
                                .background(if (isSelected) theme.primary else theme.surface)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) theme.primary else theme.border,
                                    shape = OptionCardShape
                                )
                                .clickable { draftSize = sizeOption }
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                                .testTag("font_size_option_${sizeOption.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Aa",
                                    color = if (isSelected) Color.White else theme.textPrimary,
                                    fontFamily = draftFontFamily,
                                    fontWeight = draftWeight.composeWeight,
                                    fontSize = previewSp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.fontSizeLabel(sizeOption),
                                    color = if (isSelected) Color.White else theme.textSecondary,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Professionally aligned equal-height bottom actions: Reset, Cancel, Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            // Restore Medium (500) default weight while preserving user's selected font size
                            draftWeight = FontPreferences.DEFAULT_WEIGHT
                        },
                        shape = ActionButtonShape,
                        border = BorderStroke(1.dp, theme.border),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .press3D(style = Press3DStyle.BUTTON)
                            .testTag("font_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = null,
                            tint = theme.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.reset,
                            color = theme.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = ActionButtonShape,
                        border = BorderStroke(1.dp, theme.border),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .press3D(style = Press3DStyle.BUTTON)
                            .testTag("font_cancel_button")
                    ) {
                        Text(
                            text = strings.cancel,
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { onApply(draftWeight, draftSize) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primary,
                            contentColor = Color.White
                        ),
                        shape = ActionButtonShape,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .press3D(style = Press3DStyle.BUTTON)
                            .testTag("font_apply_button")
                    ) {
                        Text(
                            text = strings.done,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
