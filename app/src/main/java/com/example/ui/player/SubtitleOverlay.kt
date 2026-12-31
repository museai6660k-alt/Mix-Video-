package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.playback.SubtitleDocument
import com.example.playback.SubtitleParser
import com.example.playback.SubtitleStyleConfig
import com.example.ui.theme.LocalAppFontFamily

@Composable
fun PlayerSubtitleOverlay(
    activeExternalSubtitleSelected: Boolean,
    externalSubtitleDoc: SubtitleDocument?,
    activeEmbeddedCueText: String?,
    positionMsProvider: () -> Long,
    timingOffsetMs: Long,
    styleConfig: SubtitleStyleConfig,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val resolvedSubtitleText = if (activeExternalSubtitleSelected && externalSubtitleDoc != null) {
        SubtitleParser.activeCueAt(
            cues = externalSubtitleDoc.cues,
            positionMs = positionMsProvider(),
            offsetMs = timingOffsetMs
        )
    } else {
        activeEmbeddedCueText
    }
    SubtitleOverlay(
        text = resolvedSubtitleText,
        styleConfig = styleConfig,
        controlsVisible = controlsVisible,
        modifier = modifier
    )
}

@Composable
fun SubtitleOverlay(
    text: String?,
    styleConfig: SubtitleStyleConfig,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier
) {
    if (text.isNullOrBlank()) return

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        val baseOffsetDp = (maxHeight * (styleConfig.bottomMarginPct.coerceIn(4, 40) / 100f))
        val controlsClearance = if (controlsVisible) 88.dp else 12.dp
        val bottomPadding = (baseOffsetDp + controlsClearance).coerceAtMost(maxHeight * 0.65f)
        val textColor = Color(styleConfig.textColorHex.toInt())

        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 0.dp)
                .padding(bottom = bottomPadding)
                .widthIn(max = minOf(maxWidth - 32.dp, 640.dp))
                .background(
                    color = Color(0xA6000000),
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                color = textColor,
                fontFamily = LocalAppFontFamily.current,
                fontSize = styleConfig.fontSizeSp.coerceIn(12f, 34f).sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                lineHeight = (styleConfig.fontSizeSp.coerceIn(12f, 34f) * 1.28f).sp,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black,
                        offset = Offset(1.5f, 1.5f),
                        blurRadius = 4f
                    )
                ),
                modifier = Modifier.testTag("subtitle_overlay_text")
            )
        }
    }
}
