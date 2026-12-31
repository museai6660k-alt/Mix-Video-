package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Backwards-compatible design tokens aligned with Mix Video's restrained commercial palette
val ElectricBlue: Color
    @Composable get() = LocalThemeColors.current.primary

val ElectricBlueGlow = Color(0x1F00A2FF)
val NeonCyan: Color
    @Composable get() = LocalThemeColors.current.primaryLight

val DeepNavyDark = Color(0xFF0F1B2D)
val DeepNavyMid = Color(0xFF172033)
val ObsidianBlack = Color(0xFFE5F5FF)

// Surface aliases
val GlassFillLight = Color(0xFFFFFFFF)
val GlassFillNormal = Color(0xFFFFFFFF)
val GlassFillDark = Color(0xFF172033)
val GlassFillPanel = Color(0xFFFFFFFF)
val GlassFillNav = Color(0xFFFFFFFF)

// Crisp solid hairline border brushes (replaces excessive gradient/glow borders)
val GlassBorderBrush: Brush = SolidColor(Color(0xFFDCECF8))
val GlassBorderSubtleBrush: Brush = SolidColor(Color(0xFFEBF4FC))
val GlassBorderActiveBrush: Brush = SolidColor(Color(0xFF00A2FF))

val GlassBackgroundGradient: Brush = SolidColor(Color(0xFFFFFFFF))

/**
 * Clean, commercial app background surface.
 */
@Composable
fun GlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalThemeColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(theme.backgroundBrush)
    ) {
        content()
    }
}

/**
 * Standardized clean surface card with consistent corner radius, hairline border,
 * and subtle elevation in light mode only.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    borderBrush: Brush? = null,
    fillColor: Color? = null,
    elevation: Dp? = null,
    glowColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalThemeColors.current
    val effectiveBorderBrush = borderBrush ?: theme.borderBrush
    val effectiveFillColor = fillColor ?: theme.card
    val effectiveElevation = elevation ?: 0.dp
    val effectiveShadowColor = glowColor ?: Color.Transparent

    val clickableModifier = if (onClick != null) {
        Modifier
            .press3D(style = Press3DStyle.CARD)
            .clickable(onClick = onClick)
    } else Modifier

    Box(
        modifier = modifier
            .then(
                if (effectiveElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = effectiveElevation,
                        shape = shape,
                        ambientColor = effectiveShadowColor,
                        spotColor = effectiveShadowColor
                    )
                } else Modifier
            )
            .clip(shape)
            .background(effectiveFillColor)
            .border(1.dp, effectiveBorderBrush, shape)
            .then(clickableModifier)
    ) {
        content()
    }
}

/**
 * Standardized badge for resolution, duration, and status tags without background clutter.
 */
@Composable
fun GlassBadge(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp),
    fillColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val effectiveBg = fillColor ?: Color.Transparent
    val effectiveBorder = borderColor ?: Color.Transparent

    Box(
        modifier = modifier
            .clip(shape)
            .background(effectiveBg)
            .then(
                if (effectiveBorder != Color.Transparent) {
                    Modifier.border(0.75.dp, effectiveBorder, shape)
                } else {
                    Modifier
                }
            )
    ) {
        content()
    }
}
