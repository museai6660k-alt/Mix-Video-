package com.example.ui.player

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.model.VideoItem
import com.example.data.model.formatDuration
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D

@Composable
fun VideoTrimmerDialog(
    video: VideoItem,
    totalDurationMs: Long,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val duration = if (totalDurationMs > 0) totalDurationMs else video.durationMs.coerceAtLeast(1000L)

    var trimRange by remember {
        mutableStateOf(0f..duration.toFloat())
    }

    val startMs = trimRange.start.toLong()
    val endMs = trimRange.endInclusive.toLong()
    val trimmedDurationMs = (endMs - startMs).coerceAtLeast(0L)

    val strings = LocalAppStrings.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        val isLandscapeConfig = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        DisposableEffect(dialogView, isLandscapeConfig) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                window.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                WindowCompat.setDecorFitsSystemWindows(window, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val lp = window.attributes
                    lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    window.attributes = lp
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        if (!isLandscapeConfig && window.windowManager.isCrossWindowBlurEnabled) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                            val lp = window.attributes
                            lp.blurBehindRadius = 18
                            window.attributes = lp
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        }
                    }
                }
            }
            onDispose { }
        }
        LaunchedEffect(dialogView) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, dialogView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
                .testTag("trim_video_dialog_backdrop")
        ) {
            val isLandscape = maxWidth > maxHeight
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val navRight = with(density) { WindowInsets.navigationBars.getRight(density, layoutDirection).toDp() }
            val cutoutRight = with(density) { WindowInsets.displayCutout.getRight(density, layoutDirection).toDp() }
            val topInset = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
            val bottomInset = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }

            if (!isLandscape) {
                // Keep exact portrait 9:16 backdrop unchanged
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x40000000))
                )
            }

            val cardModifier = if (isLandscape) {
                // Landscape 16:9: Position Trim Video on the right side matching Reference Image 1
                // so the video remains clearly visible on the left side.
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
                // Portrait 9:16: Keep existing centered card layout completely unchanged
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
            }

            Box(
                modifier = cardModifier
                    .panel3DEnter()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xA6000000))
                    .border(1.dp, PlayerPanelBorder, RoundedCornerShape(20.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .padding(20.dp)
                    .testTag("trim_video_dialog_card")
            ) {
                Column(
                    modifier = if (isLandscape) {
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x330099FF))
                                .border(1.dp, Color(0x550099FF), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCut,
                                contentDescription = null,
                                tint = MixBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.trimVideo,
                            color = Color.White,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.press3D(Press3DStyle.ICON)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = strings.close,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Time indicators row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PlayerPanelCardBackground)
                        .border(1.dp, PlayerPanelCardBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(strings.startTime, color = Color.White.copy(alpha = 0.7f), fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatDuration(startMs),
                            color = MixBlue,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(strings.infoDuration, color = Color.White.copy(alpha = 0.7f), fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatDuration(trimmedDurationMs),
                            color = Color.White,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(strings.endTime, color = Color.White.copy(alpha = 0.7f), fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatDuration(endMs),
                            color = MixBlue,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                RangeSlider(
                    value = trimRange,
                    onValueChange = { range ->
                        trimRange = range
                        onSeekTo(range.start.toLong())
                    },
                    valueRange = 0f..duration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MixBlue,
                        activeTrackColor = MixBlue,
                        inactiveTrackColor = Color(0x40FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSeekTo(startMs) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PlayerPanelCardBackground,
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.dp, PlayerPanelCardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .press3D(Press3DStyle.BUTTON)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp), tint = MixBlue)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.preview, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    }

                    Button(
                        onClick = {
                            Toast.makeText(
                                context,
                                strings.formatVideoTrimmed(formatDuration(startMs), formatDuration(endMs)),
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MixBlue, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .press3D(Press3DStyle.BUTTON)
                    ) {
                        Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.apply, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        }
    }
}
