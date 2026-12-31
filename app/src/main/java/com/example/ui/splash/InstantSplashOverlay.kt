package com.example.ui.splash

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.preferences.AppPreferences

data class StartupSplashSpec(
    val backgroundArgb: Int,
    val primaryArgb: Int,
    val textPrimaryArgb: Int,
    val textSecondaryArgb: Int,
    val isDark: Boolean,
    val appName: String,
    val subtitle: String,
    val fontWeightValue: Int,
    val fontSizeScale: Float
) {
    companion object {
        fun resolve(
            context: Context,
            themeName: String,
            isSystemDark: Boolean,
            language: String
        ): StartupSplashSpec {
            val useDark = when {
                themeName == AppPreferences.THEME_SYSTEM_DEFAULT ||
                    themeName.equals("System Default", ignoreCase = true) -> isSystemDark
                themeName == AppPreferences.THEME_PURE_DARK ||
                    themeName.contains("AMOLED", ignoreCase = true) ||
                    themeName.contains("Obsidian", ignoreCase = true) -> true
                themeName == AppPreferences.THEME_MIDNIGHT_NAVY ||
                    themeName.contains("Midnight", ignoreCase = true) ||
                    themeName.contains("Navy", ignoreCase = true) ||
                    themeName.contains("Dark", ignoreCase = true) -> true
                else -> isSystemDark && themeName.contains("Winter", ignoreCase = true)
            }

            val isPureBlack = themeName == AppPreferences.THEME_PURE_DARK ||
                themeName.contains("AMOLED", ignoreCase = true) ||
                themeName.contains("Obsidian", ignoreCase = true)

            val backgroundArgb = when {
                isPureBlack -> 0xFF000000.toInt()
                useDark -> 0xFF0B1220.toInt()
                else -> 0xFFFFFFFF.toInt()
            }
            val primaryArgb = if (useDark) 0xFF38B6FF.toInt() else 0xFF00A2FF.toInt()
            val textPrimaryArgb = if (useDark) 0xFFF8FAFC.toInt() else 0xFF0F1B2D.toInt()
            val textSecondaryArgb = if (useDark) 0xFF94A3B8.toInt() else 0xFF4A5A70.toInt()

            val subtitle = when (AppPreferences.normalizeLanguage(language)) {
                "Español" -> "Reproductores de Video y Audio"
                "Français" -> "Lecteurs Vidéo et Audio"
                "Deutsch" -> "Video- & Audioplayer"
                "日本語" -> "ビデオ＆オーディオプレーヤー"
                "Hindi" -> "वीडियो और ऑडियो प्लेयर"
                else -> "Video & Audio Players"
            }

            val fontPrefs = context.applicationContext
                .getSharedPreferences("mix_video_font_snapshot", Context.MODE_PRIVATE)
            val fontWeightValue = fontPrefs.getInt("font_weight_value", 400).coerceIn(100, 900)
            val fontSizeScale = when (fontPrefs.getString("font_size_name", null)) {
                "SMALL" -> 0.88f
                "LARGE" -> 1.12f
                "EXTRA_LARGE" -> 1.24f
                else -> 1.00f
            }

            return StartupSplashSpec(
                backgroundArgb = backgroundArgb,
                primaryArgb = primaryArgb,
                textPrimaryArgb = textPrimaryArgb,
                textSecondaryArgb = textSecondaryArgb,
                isDark = useDark,
                appName = "Mix Video",
                subtitle = subtitle,
                fontWeightValue = fontWeightValue,
                fontSizeScale = fontSizeScale
            )
        }
    }
}

/**
 * Ultra-lightweight native splash view rendered on Frame 0 before Compose initializes,
 * matching [SplashScreen] pixel-for-pixel in layout, colors, typography, scale entrance
 * (0.92f -> 1.0f over 160ms), and exact 4000ms display duration without pulling Compose/Material3
 * into MainActivity cold-start class loading.
 */
@SuppressLint("ViewConstructor")
class InstantSplashOverlay(
    context: Context,
    spec: StartupSplashSpec,
    private val onFinished: () -> Unit
) : FrameLayout(context) {

    private val contentColumn: LinearLayout
    private val mainHandler = Handler(Looper.getMainLooper())
    private val fastOutSlowIn = PathInterpolator(0.4f, 0f, 0.2f, 1f)

    private var entranceAnimator: ObjectAnimator? = null
    private var exitAnimator: ObjectAnimator? = null
    private var started = false
    private var dismissed = false
    private var isHomeContentReady = false
    private var hasDurationElapsed = false

    private val finishRunnable = Runnable {
        hasDurationElapsed = true
        maybeBeginFadeOut()
    }

    init {
        tag = "instant_splash_overlay"
        setBackgroundColor(spec.backgroundArgb)
        isClickable = true
        isFocusable = true

        contentColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            scaleX = 0.92f
            scaleY = 0.92f
            alpha = 1f
        }

        val badgeSizePx = dpToPx(78f)
        val badgeFrame = FrameLayout(context).apply {
            tag = "instant_splash_logo_icon"
            val circleBg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(spec.primaryArgb)
            }
            background = circleBg
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            if (!spec.isDark) {
                elevation = 18f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    outlineAmbientShadowColor = Color.argb(
                        (0.35f * 255).toInt(),
                        Color.red(spec.primaryArgb),
                        Color.green(spec.primaryArgb),
                        Color.blue(spec.primaryArgb)
                    )
                    outlineSpotShadowColor = Color.argb(
                        (0.45f * 255).toInt(),
                        Color.red(spec.primaryArgb),
                        Color.green(spec.primaryArgb),
                        Color.blue(spec.primaryArgb)
                    )
                }
            }
        }

        val iconSizePx = dpToPx(44f)
        val playIcon = ImageView(context).apply {
            tag = "instant_splash_play_arrow"
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_splash_play_arrow))
            contentDescription = spec.appName
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        badgeFrame.addView(
            playIcon,
            LayoutParams(iconSizePx, iconSizePx, Gravity.CENTER)
        )
        contentColumn.addView(
            badgeFrame,
            LinearLayout.LayoutParams(badgeSizePx, badgeSizePx)
        )

        contentColumn.addView(Space(context), LinearLayout.LayoutParams(1, dpToPx(20f)))

        val titleView = TextView(context).apply {
            tag = "instant_splash_title"
            text = spec.appName
            setTextColor(spec.textPrimaryArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * spec.fontSizeScale)
            typeface = createWeightedTypeface(
                weight = spec.fontWeightValue.coerceAtLeast(700),
                fallbackStyle = Typeface.BOLD
            )
            letterSpacing = -0.3f / 26f
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        contentColumn.addView(
            titleView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        contentColumn.addView(Space(context), LinearLayout.LayoutParams(1, dpToPx(4f)))

        val subtitleView = TextView(context).apply {
            tag = "instant_splash_subtitle"
            text = spec.subtitle
            setTextColor(spec.textSecondaryArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * spec.fontSizeScale)
            typeface = createWeightedTypeface(
                weight = spec.fontWeightValue.coerceAtLeast(500),
                fallbackStyle = Typeface.NORMAL
            )
            letterSpacing = 0.4f / 13f
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        contentColumn.addView(
            subtitleView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        addView(
            contentColumn,
            LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = true

    fun startSplashTimeline() {
        if (started || dismissed) return
        started = true
        entranceAnimator = ObjectAnimator.ofPropertyValuesHolder(
            contentColumn,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1f)
        ).apply {
            duration = 160L
            interpolator = fastOutSlowIn
            start()
        }
        mainHandler.postDelayed(finishRunnable, NATIVE_SPLASH_DURATION_MS)
    }

    fun markHomeContentReady() {
        if (isHomeContentReady) return
        isHomeContentReady = true
        maybeBeginFadeOut()
    }

    fun cancelAndDismissImmediately() {
        if (dismissed) return
        dismissed = true
        mainHandler.removeCallbacks(finishRunnable)
        entranceAnimator?.cancel()
        exitAnimator?.cancel()
        onFinished()
    }

    private fun maybeBeginFadeOut() {
        if (dismissed || !hasDurationElapsed || !isHomeContentReady) return
        if (exitAnimator != null) return
        exitAnimator = ObjectAnimator.ofFloat(this, View.ALPHA, alpha, 0f).apply {
            duration = 280L
            interpolator = fastOutSlowIn
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!dismissed) {
                        dismissed = true
                        onFinished()
                    }
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacks(finishRunnable)
        entranceAnimator?.cancel()
        exitAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun dpToPx(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            resources.displayMetrics
        ).toInt()
    }

    private fun createWeightedTypeface(weight: Int, fallbackStyle: Int): Typeface {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.SANS_SERIF, weight.coerceIn(100, 900), false)
        } else {
            Typeface.create(Typeface.SANS_SERIF, fallbackStyle)
        }
    }

    companion object {
        const val NATIVE_SPLASH_DURATION_MS = 4000L
    }
}
