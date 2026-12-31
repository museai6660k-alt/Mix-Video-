package com.example.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.formatDuration
import kotlin.math.abs

enum class ABRepeatPhase {
    OFF,
    POINT_A_SET,
    ACTIVE
}

data class ABRepeatTransition(
    val nextState: ABRepeatState,
    val message: String,
    val seekTargetMs: Long? = null
)

/**
 * Immutable state machine for one-tap A-B Repeat looping:
 * OFF -> Point A set -> Point B set (Active A-B Loop) -> Reset/OFF.
 */
data class ABRepeatState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null
) {
    val phase: ABRepeatPhase
        get() = when {
            pointAMs != null && pointBMs != null && pointBMs > pointAMs -> ABRepeatPhase.ACTIVE
            pointAMs != null -> ABRepeatPhase.POINT_A_SET
            else -> ABRepeatPhase.OFF
        }

    val isActive: Boolean
        get() = phase == ABRepeatPhase.ACTIVE

    fun shouldLoopAt(currentPosMs: Long): Boolean {
        val b = pointBMs ?: return false
        return isActive && currentPosMs >= b
    }

    fun nextOnTap(currentPosMs: Long, durationMs: Long): ABRepeatTransition {
        val safePos = currentPosMs.coerceAtLeast(0L).let { pos ->
            if (durationMs > 0L) pos.coerceAtMost(durationMs) else pos
        }
        return when (phase) {
            ABRepeatPhase.OFF -> ABRepeatTransition(
                nextState = ABRepeatState(pointAMs = safePos, pointBMs = null),
                message = "Point A set: ${formatDuration(safePos)}"
            )
            ABRepeatPhase.POINT_A_SET -> {
                val a = pointAMs ?: 0L
                if (abs(safePos - a) < MIN_LOOP_INTERVAL_MS) {
                    ABRepeatTransition(
                        nextState = this,
                        message = "Move playback further to set Point B"
                    )
                } else {
                    val start = minOf(a, safePos)
                    val end = maxOf(a, safePos)
                    val shouldJumpBack = safePos >= end
                    ABRepeatTransition(
                        nextState = ABRepeatState(pointAMs = start, pointBMs = end),
                        message = "A-B Repeat: ${formatDuration(start)} – ${formatDuration(end)}",
                        seekTargetMs = if (shouldJumpBack) start else null
                    )
                }
            }
            ABRepeatPhase.ACTIVE -> ABRepeatTransition(
                nextState = ABRepeatState(),
                message = "A-B Repeat off"
            )
        }
    }

    companion object {
        const val MIN_LOOP_INTERVAL_MS: Long = 300L
    }
}

/**
 * Crisp, compact A-B Repeat icon matched visually to the 22dp Volume and Rotate icons.
 * Shows rounded top/bottom repeat arrows framing "A-B" (or "A" when waiting for Point B).
 */
@Composable
fun ABRepeatIcon(
    phase: ABRepeatPhase,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val label = when (phase) {
        ABRepeatPhase.OFF -> "A·B"
        ABRepeatPhase.POINT_A_SET -> "A"
        ABRepeatPhase.ACTIVE -> "A-B"
    }

    Box(
        modifier = modifier.size(width = 24.dp, height = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val stroke = 1.6.dp.toPx()
            val arrowLen = 3.2.dp.toPx()
            val arrowH = 2.4.dp.toPx()
            val topY = 2.6.dp.toPx()
            val bottomY = h - 2.6.dp.toPx()
            val leftX = 2.0.dp.toPx()
            val rightX = w - 2.0.dp.toPx()

            // Top horizontal bar curving down slightly on the left, arrow pointing right
            val topPath = Path().apply {
                moveTo(leftX, topY + 2.5.dp.toPx())
                quadraticTo(leftX, topY, leftX + 2.5.dp.toPx(), topY)
                lineTo(rightX - 1.2.dp.toPx(), topY)
            }
            drawPath(
                path = topPath,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Top right arrowhead
            val topArrow = Path().apply {
                moveTo(rightX - arrowLen, topY - arrowH)
                lineTo(rightX, topY)
                lineTo(rightX - arrowLen, topY + arrowH)
            }
            drawPath(
                path = topArrow,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Bottom horizontal bar curving up slightly on the right, arrow pointing left
            val bottomPath = Path().apply {
                moveTo(rightX, bottomY - 2.5.dp.toPx())
                quadraticTo(rightX, bottomY, rightX - 2.5.dp.toPx(), bottomY)
                lineTo(leftX + 1.2.dp.toPx(), bottomY)
            }
            drawPath(
                path = bottomPath,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Bottom left arrowhead
            val bottomArrow = Path().apply {
                moveTo(leftX + arrowLen, bottomY - arrowH)
                lineTo(leftX, bottomY)
                lineTo(leftX + arrowLen, bottomY + arrowH)
            }
            drawPath(
                path = bottomArrow,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            if (phase == ABRepeatPhase.ACTIVE) {
                drawRoundRect(
                    color = tint.copy(alpha = 0.22f),
                    topLeft = Offset(0.5.dp.toPx(), 5.2.dp.toPx()),
                    size = Size(w - 1.dp.toPx(), h - 10.4.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
        }

        Text(
            text = label,
            color = tint,
            fontSize = if (phase == ABRepeatPhase.POINT_A_SET) 9.5.sp else 7.8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.offset(y = (-0.2).dp)
        )
    }
}
