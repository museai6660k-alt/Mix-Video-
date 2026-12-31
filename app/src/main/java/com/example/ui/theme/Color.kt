package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Core Brand & Soft Sky Blue Design System Palette (inspired by reference #00A2FF)
val SoftSkyBlue = Color(0xFF00A2FF)        // Primary Soft Sky Blue (Light Mode)
val SoftSkyBlueDarkMode = Color(0xFF38B6FF) // Primary Soft Sky Blue (Dark Mode)
val SoftSkyBlueLight = Color(0xFF5EC7FF)   // Secondary Light Sky Blue Accent
val SoftSkyBlueDeep = Color(0xFF0077CC)    // Accessible text accent on pale blue surfaces
val SoftSkyBlueGlow = Color(0x1F00A2FF)

// Backward-compatible token aliases mapped to Soft Sky Blue
val RoyalBlue = SoftSkyBlue
val RoyalBlueDarkMode = SoftSkyBlueDarkMode
val RoyalBlueLight = SoftSkyBlueLight
val RoyalBlueDark = SoftSkyBlueDeep
val RoyalBlueGlow = SoftSkyBlueGlow

val DeepNavy = Color(0xFF0F1B2D)         // Primary Text (Light) & Surface (Dark)
val DeepMidnight = Color(0xFF0B1220)     // Background (Dark Mode)
val SlateGray = Color(0xFF4A5A70)        // Secondary Dark Gray Text (Light)
val SoftBlueGray = Color(0xFFE5F5FF)     // Pale Sky Blue Tonal Surface / Chips (Light)

val MixBlue = SoftSkyBlue
val MixBlueLight = SoftSkyBlueLight
val MixBlueDark = SoftSkyBlueDeep
val MixBlueGlow = SoftSkyBlueGlow

val PureWhite = Color(0xFFFFFFFF)
val PureBlack = Color(0xFF000000)

// Default Light Mode Static Palette (Pure White & Soft Sky Blue)
val DefaultWhiteBackground = Color(0xFFFFFFFF)
val DefaultLightSurface = Color(0xFFF4FAFF)
val DefaultLightCard = Color(0xFFFFFFFF)
val DefaultLightCardElevated = Color(0xFFE5F5FF)
val DefaultLightBorder = Color(0xFFDCECF8)
val DefaultLightBorderSubtle = Color(0xFFEBF4FC)
val DefaultTextPrimary = Color(0xFF0F1B2D)
val DefaultTextSecondary = Color(0xFF4A5A70)
val DefaultTextMuted = Color(0xFF7B8CA3)

// Dynamic Theme-Reactive Properties
val WhiteBackground: Color @Composable get() = LocalThemeColors.current.background
val SoftBlueBackground = Color(0xFFF4F7FB)

val LightSurface: Color @Composable get() = LocalThemeColors.current.surface
val LightCard: Color @Composable get() = LocalThemeColors.current.card
val LightCardElevated: Color @Composable get() = LocalThemeColors.current.cardElevated
val LightBorder: Color @Composable get() = LocalThemeColors.current.border
val LightBorderSubtle: Color @Composable get() = LocalThemeColors.current.borderSubtle

// Backward-compatible alias mappings
val DarkSurface: Color @Composable get() = LocalThemeColors.current.surface
val DarkCard: Color @Composable get() = LocalThemeColors.current.card
val DarkCardElevated: Color @Composable get() = LocalThemeColors.current.cardElevated
val DarkBorder: Color @Composable get() = LocalThemeColors.current.border

// Dynamic Typography Colors
val TextPrimary: Color @Composable get() = LocalThemeColors.current.textPrimary
val TextSecondary: Color @Composable get() = LocalThemeColors.current.textSecondary
val TextMuted: Color @Composable get() = LocalThemeColors.current.textMuted

// Semantic Status Colors
val StatusHdr = Color(0xFFD97706)
val StatusLive = Color(0xFFDC2626)
val StatusSuccess = Color(0xFF10B981)
val StatusDanger = Color(0xFFDC2626)
val StatusFavorite = Color(0xFFE11D48)
