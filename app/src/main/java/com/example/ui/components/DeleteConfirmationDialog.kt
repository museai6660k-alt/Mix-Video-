package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.player.PlayerPanelBackgroundColor
import com.example.ui.player.PlayerPanelBorder
import com.example.ui.player.PlayerPanelCardBackground
import com.example.ui.player.PlayerPanelGlassSheen
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeleteConfirmationDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    playerGlassStyle: Boolean = false
) {
    val theme = LocalThemeColors.current
    val strings = com.example.ui.language.LocalAppStrings.current

    if (playerGlassStyle) {
        BackHandler(onBack = onDismiss)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
                .testTag("player_delete_dialog_backdrop")
        ) {
            val isLandscape = maxWidth > maxHeight
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val navRight = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getRight(density, layoutDirection).toDp() }
            val cutoutRight = with(density) { WindowInsets.displayCutout.getRight(density, layoutDirection).toDp() }
            val topInset = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(density).toDp() }
            val bottomInset = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getBottom(density).toDp() }

            if (!isLandscape) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x40000000))
                )
            }

            val cardModifier = if (isLandscape) {
                val panelWidth = minOf(maxWidth * 0.45f, 380.dp).coerceAtLeast(310.dp)
                val panelEndMargin = maxOf(10.dp, navRight, cutoutRight)
                val panelTopMargin = maxOf(10.dp, topInset)
                val panelBottomMargin = maxOf(10.dp, bottomInset)
                val maxCardHeight = (maxHeight - panelTopMargin - panelBottomMargin).coerceAtLeast(180.dp)

                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        top = panelTopMargin,
                        bottom = panelBottomMargin,
                        end = panelEndMargin
                    )
                    .width(panelWidth)
                    .heightIn(max = maxCardHeight)
            } else {
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
            }

            val shape = RoundedCornerShape(16.dp)
            Box(
                modifier = cardModifier
                    .panel3DEnter()
                    .clip(shape)
                    .background(PlayerPanelBackgroundColor)
                    .background(PlayerPanelGlassSheen)
                    .border(1.dp, PlayerPanelBorder, shape)
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .padding(24.dp)
                    .testTag("player_delete_dialog_card"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = if (isLandscape) {
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    DeleteConfirmationContent(
                        title = title,
                        message = message,
                        cancelLabel = strings.cancel,
                        deleteLabel = strings.delete,
                        badgeBackground = Color(0x33EF4444),
                        titleColor = Color.White,
                        messageColor = Color.White.copy(alpha = 0.78f),
                        cancelBorderColor = PlayerPanelBorder,
                        cancelContainerColor = PlayerPanelCardBackground,
                        cancelTextColor = Color.White,
                        onConfirm = onConfirm,
                        onDismiss = onDismiss
                    )
                }
            }
        }
        return
    }

    Dialog(onDismissRequest = onDismiss) {
        val cornerShape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .panel3DEnter()
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 14.dp,
                            shape = cornerShape,
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1800A2FF)
                        )
                    } else Modifier
                )
                .clip(cornerShape)
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, cornerShape)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                DeleteConfirmationContent(
                    title = title,
                    message = message,
                    cancelLabel = strings.cancel,
                    deleteLabel = strings.delete,
                    badgeBackground = if (theme.isDark) Color(0xFF33181D) else Color(0xFFFEE2E2),
                    titleColor = theme.textPrimary,
                    messageColor = theme.textSecondary,
                    cancelBorderColor = theme.border,
                    cancelContainerColor = Color.Transparent,
                    cancelTextColor = theme.textPrimary,
                    onConfirm = onConfirm,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun DeleteConfirmationContent(
    title: String,
    message: String,
    cancelLabel: String,
    deleteLabel: String,
    badgeBackground: Color,
    titleColor: Color,
    messageColor: Color,
    cancelBorderColor: Color,
    cancelContainerColor: Color,
    cancelTextColor: Color,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(badgeBackground),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Delete,
            contentDescription = deleteLabel,
            tint = StatusDanger,
            modifier = Modifier.size(26.dp)
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = title,
        color = titleColor,
        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = message,
        color = messageColor,
        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
        fontSize = 13.5.sp,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
    )

    Spacer(modifier = Modifier.height(22.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onDismiss,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = cancelContainerColor,
                contentColor = cancelTextColor
            ),
            border = BorderStroke(1.dp, cancelBorderColor),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .press3D(style = Press3DStyle.BUTTON)
                .testTag("cancel_delete_button")
        ) {
            Text(
                cancelLabel,
                color = cancelTextColor,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontWeight = FontWeight.Medium
            )
        }

        Button(
            onClick = onConfirm,
            colors = ButtonDefaults.buttonColors(
                containerColor = StatusDanger,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .press3D(style = Press3DStyle.BUTTON)
                .testTag("confirm_delete_button")
        ) {
            Text(
                deleteLabel,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
