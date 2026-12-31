package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import kotlinx.coroutines.delay

const val DEFAULT_ZOOM_INDICATOR_HIDE_DELAY_MS = 2500L

/**
 * Lifecycle-safe state holder controlling the auto-hiding zoom indicator overlay.
 * Hiding the overlay never alters or resets the actual video zoom transform.
 */
@Stable
class ZoomIndicatorController {
    var isVisible by mutableStateOf(false)
        private set

    var interactionTick by mutableIntStateOf(0)
        private set

    fun showAndRestartTimer() {
        isVisible = true
        interactionTick += 1
    }

    fun hide() {
        isVisible = false
    }
}

@Composable
fun rememberZoomIndicatorController(): ZoomIndicatorController = remember {
    ZoomIndicatorController()
}

/**
 * Reference-styled floating zoom indicator (replay icon + zoom level + Reset) with no
 * background pill. Automatically cancels and restarts a single coroutine timer on every
 * zoom/reset action and hides only the overlay after [autoHideDelayMs] milliseconds.
 */
@Composable
fun AutoHideZoomIndicator(
    controller: ZoomIndicatorController,
    zoomLabelTenths: Int,
    canDisplay: Boolean,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier,
    autoHideDelayMs: Long = DEFAULT_ZOOM_INDICATOR_HIDE_DELAY_MS
) {
    val strings = LocalAppStrings.current
    val activeTick = controller.interactionTick
    val isCurrentlyVisible = controller.isVisible
    LaunchedEffect(isCurrentlyVisible, activeTick, autoHideDelayMs) {
        if (isCurrentlyVisible) {
            delay(autoHideDelayMs)
            // Guard against stale timers: only hide if no newer zoom/reset interaction occurred
            if (controller.interactionTick == activeTick) {
                controller.hide()
            }
        }
    }

    AnimatedVisibility(
        visible = canDisplay && controller.isVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .press3D(style = Press3DStyle.BUTTON)
                .panel3DEnter(key = isCurrentlyVisible)
                .clickable(onClick = onResetClick)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("zoom_indicator_reset_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("zoom_indicator_overlay")
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay,
                    contentDescription = strings.resetZoom,
                    tint = MixBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = strings.formatResetZoomDesc("${zoomLabelTenths / 10}.${zoomLabelTenths % 10}x"),
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.75f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 6f
                        )
                    )
                )
            }
        }
    }
}
