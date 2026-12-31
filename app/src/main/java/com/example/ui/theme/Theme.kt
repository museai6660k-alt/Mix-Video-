package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences

data class AppThemeColors(
    val name: String,
    val isDark: Boolean,
    val background: Color,
    val backgroundBrush: Brush,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val tonalSurface: Color,
    val border: Color,
    val borderSubtle: Color,
    val borderBrush: Brush,
    val borderSubtleBrush: Brush,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primary: Color,
    val primaryLight: Color,
    val primaryGlow: Color,
    val ambientOrb1: Color,
    val ambientOrb2: Color,
    val navBackground: Color,
    val dialogBackground: Color
) {
    /** True exclusively for the Premium White Light Mode (excludes Dark and AMOLED). */
    val isPremiumLight: Boolean
        get() = !isDark
}

// 1. Light Mode – Clean Pure White & Soft Sky Blue (#FFFFFF, #00A2FF)
val WhiteBlueThemeColors = AppThemeColors(
    name = AppPreferences.THEME_WHITE_BLUE,
    isDark = false,
    background = Color(0xFFFFFFFF),
    backgroundBrush = SolidColor(Color(0xFFFFFFFF)),
    surface = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFFFFFFF),
    tonalSurface = Color(0xFFE5F5FF),
    border = Color(0xFFE5EDF5),
    borderSubtle = Color(0xFFF1F5F9),
    borderBrush = SolidColor(Color(0xFFE5EDF5)),
    borderSubtleBrush = SolidColor(Color(0xFFF1F5F9)),
    textPrimary = Color(0xFF0F1B2D),
    textSecondary = Color(0xFF4A5A70),
    textMuted = Color(0xFF7B8CA3),
    primary = Color(0xFF00A2FF),
    primaryLight = Color(0xFF5EC7FF),
    primaryGlow = Color(0x1F00A2FF),
    ambientOrb1 = Color.Transparent,
    ambientOrb2 = Color.Transparent,
    navBackground = Color(0xFFFFFFFF),
    dialogBackground = Color(0xFFFFFFFF)
)

// 2. Dark Mode – Deep Midnight with Soft Sky Blue accent (#0B1220, #172033, #38B6FF)
val DeepMidnightNavyThemeColors = AppThemeColors(
    name = AppPreferences.THEME_MIDNIGHT_NAVY,
    isDark = true,
    background = Color(0xFF0B1220),
    backgroundBrush = SolidColor(Color(0xFF0B1220)),
    surface = Color(0xFF111A2E),
    card = Color(0xFF172033),
    cardElevated = Color(0xFF1F2B42),
    tonalSurface = Color(0xFF1F2B42),
    border = Color(0xFF26334D),
    borderSubtle = Color(0xFF1C2740),
    borderBrush = SolidColor(Color(0xFF26334D)),
    borderSubtleBrush = SolidColor(Color(0xFF1C2740)),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    primary = Color(0xFF38B6FF),
    primaryLight = Color(0xFF7AD0FF),
    primaryGlow = Color(0x2438B6FF),
    ambientOrb1 = Color.Transparent,
    ambientOrb2 = Color.Transparent,
    navBackground = Color(0xFF0E1626),
    dialogBackground = Color(0xFF172033)
)

// Preserved Pure Dark (AMOLED Black) with Soft Sky Blue accent
val PureDarkAmoledThemeColors = AppThemeColors(
    name = AppPreferences.THEME_PURE_DARK,
    isDark = true,
    background = Color(0xFF000000),
    backgroundBrush = SolidColor(Color(0xFF000000)),
    surface = Color(0xFF0E1117),
    card = Color(0xFF141820),
    cardElevated = Color(0xFF1C222D),
    tonalSurface = Color(0xFF1C222D),
    border = Color(0xFF262D3B),
    borderSubtle = Color(0xFF1A202B),
    borderBrush = SolidColor(Color(0xFF262D3B)),
    borderSubtleBrush = SolidColor(Color(0xFF1A202B)),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    primary = Color(0xFF38B6FF),
    primaryLight = Color(0xFF7AD0FF),
    primaryGlow = Color(0x2238B6FF),
    ambientOrb1 = Color.Transparent,
    ambientOrb2 = Color.Transparent,
    navBackground = Color(0xFF0B0E14),
    dialogBackground = Color(0xFF141820)
)

val LocalThemeColors = compositionLocalOf { WhiteBlueThemeColors }

fun getThemeColors(themeName: String, isSystemDark: Boolean = false): AppThemeColors {
    if (themeName == AppPreferences.THEME_SYSTEM_DEFAULT || themeName.equals("System Default", ignoreCase = true)) {
        return if (isSystemDark) DeepMidnightNavyThemeColors else WhiteBlueThemeColors
    }
    return when {
        themeName == AppPreferences.THEME_PURE_DARK ||
        themeName.contains("AMOLED", ignoreCase = true) ||
        themeName.contains("Obsidian", ignoreCase = true) -> PureDarkAmoledThemeColors

        themeName == AppPreferences.THEME_MIDNIGHT_NAVY ||
        themeName.contains("Midnight", ignoreCase = true) ||
        themeName.contains("Navy", ignoreCase = true) ||
        themeName.contains("Dark", ignoreCase = true) -> DeepMidnightNavyThemeColors

        else -> if (isSystemDark && themeName.contains("Winter", ignoreCase = true)) {
            DeepMidnightNavyThemeColors
        } else {
            WhiteBlueThemeColors
        }
    }
}

data class VideoInfoDialogColors(
    val background: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val border: Color,
    val shadowColor: Color
)

val WhiteBlueVideoInfoDialogColors = VideoInfoDialogColors(
    background = Color(0xFFFFFFFF),
    primaryText = Color(0xFF000000),
    secondaryText = Color(0xFF475569),
    accent = WhiteBlueThemeColors.primary,
    border = WhiteBlueThemeColors.borderSubtle,
    shadowColor = Color(0x24000000)
)

val DeepMidnightVideoInfoDialogColors = VideoInfoDialogColors(
    background = DeepMidnightNavyThemeColors.background,
    primaryText = Color(0xFFFFFFFF),
    secondaryText = DeepMidnightNavyThemeColors.textSecondary,
    accent = DeepMidnightNavyThemeColors.primaryLight,
    border = DeepMidnightNavyThemeColors.border,
    shadowColor = Color(0x66000000)
)

fun resolveVideoInfoDialogColors(themeColors: AppThemeColors): VideoInfoDialogColors = when {
    themeColors.isDark -> DeepMidnightVideoInfoDialogColors
    else -> WhiteBlueVideoInfoDialogColors
}

fun getVideoInfoDialogColors(themeName: String, isSystemDark: Boolean = false): VideoInfoDialogColors =
    resolveVideoInfoDialogColors(getThemeColors(themeName, isSystemDark))

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val MixVideoColorScheme = lightColorScheme(
    primary = Color(0xFF00A2FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5F5FF),
    onPrimaryContainer = Color(0xFF0F1B2D),
    secondary = Color(0xFF5EC7FF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5F5FF),
    onSecondaryContainer = Color(0xFF0F1B2D),
    tertiary = Color(0xFF00A2FF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F1B2D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1B2D),
    surfaceVariant = Color(0xFFE5F5FF),
    onSurfaceVariant = Color(0xFF4A5A70),
    outline = Color(0xFFDCECF8),
    outlineVariant = Color(0xFFEBF4FC),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val MixVideoDarkColorScheme = darkColorScheme(
    primary = Color(0xFF38B6FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1F2B42),
    onPrimaryContainer = Color(0xFFF8FAFC),
    secondary = Color(0xFF7AD0FF),
    onSecondary = Color(0xFF0B1220),
    secondaryContainer = Color(0xFF172033),
    onSecondaryContainer = Color(0xFFF8FAFC),
    tertiary = Color(0xFF38B6FF),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF111A2E),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF172033),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF26334D),
    outlineVariant = Color(0xFF1C2740),
    error = Color(0xFFEF4444),
    onError = Color.White
)

private fun buildColorScheme(themeColors: AppThemeColors) = if (themeColors.isDark) {
    darkColorScheme(
        primary = themeColors.primary,
        onPrimary = Color.White,
        primaryContainer = themeColors.cardElevated,
        onPrimaryContainer = themeColors.textPrimary,
        secondary = themeColors.primaryLight,
        onSecondary = themeColors.background,
        secondaryContainer = themeColors.surface,
        onSecondaryContainer = themeColors.textPrimary,
        tertiary = themeColors.primary,
        background = themeColors.background,
        onBackground = themeColors.textPrimary,
        surface = themeColors.surface,
        onSurface = themeColors.textPrimary,
        surfaceVariant = themeColors.card,
        onSurfaceVariant = themeColors.textSecondary,
        outline = themeColors.border,
        outlineVariant = themeColors.borderSubtle,
        error = Color(0xFFEF4444),
        onError = Color.White
    )
} else {
    lightColorScheme(
        primary = themeColors.primary,
        onPrimary = Color.White,
        primaryContainer = themeColors.tonalSurface,
        onPrimaryContainer = themeColors.textPrimary,
        secondary = themeColors.primaryLight,
        onSecondary = Color.White,
        secondaryContainer = themeColors.tonalSurface,
        onSecondaryContainer = themeColors.textPrimary,
        tertiary = themeColors.primary,
        background = themeColors.background,
        onBackground = themeColors.textPrimary,
        surface = themeColors.surface,
        onSurface = themeColors.textPrimary,
        surfaceVariant = themeColors.tonalSurface,
        onSurfaceVariant = themeColors.textSecondary,
        outline = themeColors.border,
        outlineVariant = themeColors.borderSubtle,
        error = Color(0xFFDC2626),
        onError = Color.White
    )
}

private val WhiteBlueColorScheme = buildColorScheme(WhiteBlueThemeColors)
private val DeepMidnightNavyColorScheme = buildColorScheme(DeepMidnightNavyThemeColors)
private val PureDarkAmoledColorScheme = buildColorScheme(PureDarkAmoledThemeColors)

private fun getColorSchemeFor(themeColors: AppThemeColors) = when {
    themeColors === PureDarkAmoledThemeColors -> PureDarkAmoledColorScheme
    themeColors === DeepMidnightNavyThemeColors -> DeepMidnightNavyColorScheme
    else -> WhiteBlueColorScheme
}

@Composable
fun MixVideoTheme(
    themeName: String = AppPreferences.DEFAULT_THEME,
    isSystemDark: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    fontWeightOption: com.example.data.preferences.AppFontWeightOption = com.example.data.preferences.FontPreferences.DEFAULT_WEIGHT,
    fontSizeOption: com.example.data.preferences.AppFontSizeOption = com.example.data.preferences.FontPreferences.DEFAULT_SIZE,
    content: @Composable () -> Unit
) {
    val themeColors = remember(themeName, isSystemDark) {
        getThemeColors(themeName, isSystemDark)
    }
    val colorScheme = remember(themeColors) {
        getColorSchemeFor(themeColors)
    }
    val activeFontFamily = remember(fontWeightOption) {
        fontFamilyForWeight(fontWeightOption)
    }
    val activeTypography = remember(fontWeightOption) {
        buildTypography(fontWeightOption)
    }
    val baseDensity = androidx.compose.ui.platform.LocalDensity.current
    val scaledDensity = remember(baseDensity, fontSizeOption) {
        androidx.compose.ui.unit.Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * fontSizeOption.scale
        )
    }

    val reducedMotion = rememberIsReducedMotionEnabled()
    val motionTier = rememberDeviceMotionTier(reducedMotion)

    CompositionLocalProvider(
        LocalThemeColors provides themeColors,
        LocalReducedMotion provides reducedMotion,
        LocalMotionTier provides motionTier,
        LocalAppFontWeight provides fontWeightOption,
        LocalAppFontSize provides fontSizeOption,
        LocalAppFontFamily provides activeFontFamily,
        androidx.compose.ui.platform.LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = activeTypography,
            shapes = AppShapes,
            content = {
                androidx.compose.material3.ProvideTextStyle(
                    value = androidx.compose.ui.text.TextStyle(
                        fontFamily = activeFontFamily,
                        fontWeight = fontWeightOption.composeWeight
                    ),
                    content = content
                )
            }
        )
    }
}

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) = MixVideoTheme(content = content)
