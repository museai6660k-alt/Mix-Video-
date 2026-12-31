package com.example.ui.theme

import android.graphics.Typeface
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.AppFontSizeOption
import com.example.data.preferences.AppFontWeightOption
import java.util.concurrent.ConcurrentHashMap

// Bundled local fallback fonts installed via font-util (Inter for English, Noto Sans Bengali for Bengali)
val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val NotoSansBengaliFontFamily = FontFamily(
    Font(R.font.noto_sans_bengali, FontWeight.Normal),
    Font(R.font.noto_sans_bengali, FontWeight.Medium),
    Font(R.font.noto_sans_bengali, FontWeight.SemiBold),
    Font(R.font.noto_sans_bengali, FontWeight.Bold)
)

private val weightedFontFamilyCache = ConcurrentHashMap<Int, FontFamily>()

/**
 * Resolves a cached multi-weight FontFamily (300..800) backed by the platform sans-serif
 * variable font and Bengali script fallback chain. Uses closest-weight fallback below API 28.
 */
fun fontFamilyForWeight(weightValue: Int): FontFamily {
    val clamped = weightValue.coerceIn(100, 900)
    return weightedFontFamilyCache.getOrPut(clamped) {
        val typeface = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Typeface.create(Typeface.SANS_SERIF, clamped, false)
            } else {
                val style = if (clamped >= 600) Typeface.BOLD else Typeface.NORMAL
                Typeface.create(Typeface.SANS_SERIF, style)
            }
        }.getOrNull()
        if (typeface != null) {
            FontFamily(typeface)
        } else {
            FontFamily.SansSerif
        }
    }
}

fun fontFamilyForWeight(option: AppFontWeightOption): FontFamily =
    fontFamilyForWeight(option.weightValue)

val LocalAppFontWeight = compositionLocalOf { AppFontWeightOption.MEDIUM }
val LocalAppFontSize = compositionLocalOf { AppFontSizeOption.NORMAL }
val LocalAppFontFamily = compositionLocalOf { fontFamilyForWeight(AppFontWeightOption.MEDIUM) }

/**
 * Returns the globally selected weight-aware FontFamily (supports both English and Bengali
 * scripts via Android system font fallback with weights 300..800).
 */
@Composable
fun appFontFamilyFor(text: String): FontFamily = LocalAppFontFamily.current

/**
 * Builds Material 3 Typography using the user's selected font weight (300..800)
 * while maintaining subtle hierarchy for headings where headroom exists.
 */
fun buildTypography(
    weightOption: AppFontWeightOption = AppFontWeightOption.MEDIUM
): Typography {
    val baseWeight = weightOption.weightValue
    val bodyFamily = fontFamilyForWeight(baseWeight)
    val headingWeight = when {
        baseWeight <= 500 -> baseWeight + 100
        baseWeight == 600 -> 700
        else -> baseWeight
    }.coerceIn(300, 800)
    val headingFamily = fontFamilyForWeight(headingWeight)
    val bodyComposeWeight = weightOption.composeWeight
    val headingComposeWeight = AppFontWeightOption.fromWeightValue(headingWeight).composeWeight

    return Typography(
        displaySmall = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingComposeWeight,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.4).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingComposeWeight,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.2).sp
        ),
        titleLarge = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingComposeWeight,
            fontSize = 19.sp,
            lineHeight = 25.sp,
            letterSpacing = (-0.1).sp
        ),
        titleMedium = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingComposeWeight,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        titleSmall = TextStyle(
            fontFamily = headingFamily,
            fontWeight = headingComposeWeight,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyComposeWeight,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyComposeWeight,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            letterSpacing = 0.sp
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyComposeWeight,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.1.sp
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyComposeWeight,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.1.sp
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyComposeWeight,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = bodyComposeWeight,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.2.sp
        )
    )
}

// Restrained, commercial Material 3 typography hierarchy (default Medium 500)
val Typography = buildTypography(AppFontWeightOption.MEDIUM)
