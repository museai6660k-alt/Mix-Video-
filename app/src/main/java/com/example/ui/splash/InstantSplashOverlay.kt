package com.example.ui.splash

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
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
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.theme.DeviceMotionProfile
import com.example.ui.theme.MotionPerformanceTier
import kotlin.math.PI
import kotlin.math.sin

data class StartupSplashSpec(
    val backgroundArgb: Int,
    val lightBlueAccentArgb: Int,
    val royalBlueArgb: Int,
    val royalBlueDeepArgb: Int,
    val electricBlueArgb: Int,
    val isDark: Boolean,
    val appName: String,
    val fontWeightValue: Int,
    val fontSizeScale: Float,
    val motionTier: MotionPerformanceTier
) {
    companion object {
        const val PURE_WHITE_BG = 0xFFFFFFFF.toInt()
        const val LIGHT_BLUE_ACCENT = 0xFFEAF4FF.toInt()
        const val ROYAL_BLUE = 0xFF2563EB.toInt()
        const val ROYAL_BLUE_DEEP = 0xFF1D4ED8.toInt()
        const val ELECTRIC_BLUE = 0xFF00A2FF.toInt()

        fun resolve(
            context: Context,
            themeName: String = "",
            isSystemDark: Boolean = false,
            language: String = ""
        ): StartupSplashSpec {
            val fontPrefs = context.applicationContext
                .getSharedPreferences("mix_video_font_snapshot", Context.MODE_PRIVATE)
            val fontWeightValue = fontPrefs.getInt("font_weight_value", 700).coerceIn(100, 900)
            val fontSizeScale = when (fontPrefs.getString("font_size_name", null)) {
                "SMALL" -> 0.90f
                "LARGE" -> 1.10f
                "EXTRA_LARGE" -> 1.18f
                else -> 1.00f
            }
            val motionTier = DeviceMotionProfile.resolve(context)

            return StartupSplashSpec(
                backgroundArgb = PURE_WHITE_BG,
                lightBlueAccentArgb = LIGHT_BLUE_ACCENT,
                royalBlueArgb = ROYAL_BLUE,
                royalBlueDeepArgb = ROYAL_BLUE_DEEP,
                electricBlueArgb = ELECTRIC_BLUE,
                isDark = false,
                appName = "Mix Video",
                fontWeightValue = fontWeightValue,
                fontSizeScale = fontSizeScale,
                motionTier = motionTier
            )
        }
    }
}

private fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

/**
 * Minimal, zero-allocation GPU canvas drawing only the soft blue ambient glow and
 * calm floor shadow directly behind the existing circular Mix Video logo.
 * Pre-builds both radial shaders once per size change to eliminate per-frame churn.
 */
@SuppressLint("ViewConstructor")
private class SoftBlueGlowCanvasView(
    context: Context,
    private val tier: MotionPerformanceTier
) : View(context) {

    var progress: Float = if (tier == MotionPerformanceTier.REDUCED) 1f else 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    var badgeCenterYOffsetPx: Float = 0f

    private val density = resources.displayMetrics.density
    private var badgeRadiusPx = 39f * density
    private var glowRadiusPx = 92f * density

    private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val softShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        tag = "instant_splash_energy_canvas"
        setWillNotDraw(false)
    }

    override fun hasOverlappingRendering(): Boolean = false

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        badgeRadiusPx = 39f * density
        glowRadiusPx = (minOf(w, h) * 0.28f).coerceIn(88f * density, 148f * density)

        outerGlowPaint.shader = RadialGradient(
            0f,
            0f,
            glowRadiusPx,
            intArrayOf(
                Color.argb(120, 0, 162, 255),
                Color.argb(95, 234, 244, 255),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        softShadowPaint.shader = RadialGradient(
            0f,
            0f,
            badgeRadiusPx * 1.38f,
            intArrayOf(
                Color.argb(56, 29, 78, 216),
                Color.argb(20, 37, 99, 235),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.60f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return

        val cx = width * 0.5f
        val cy = height * 0.5f + badgeCenterYOffsetPx
        val p = progress

        val glowAlpha: Float
        val glowScale: Float
        val shadowAlpha: Float

        if (tier == MotionPerformanceTier.REDUCED || p >= 0.75f) {
            glowAlpha = 0.34f
            glowScale = 1.0f
            shadowAlpha = 0.78f
        } else if (p < 0.25f) {
            // 0–1s: gentle logo fade-in with minimal glow warm-up
            val t = easeOutCubic(p / 0.25f)
            glowAlpha = lerpFloat(0f, 0.22f, t)
            glowScale = lerpFloat(0.82f, 0.94f, t)
            shadowAlpha = lerpFloat(0f, 0.65f, t)
        } else if (p < 0.50f) {
            // 1–2s: subtle 3D rotation accompanied by a soft blue glow swell
            val rotT = (p - 0.25f) / 0.25f
            val bell = sin(rotT * PI).toFloat()
            val baseEnd = lerpFloat(0.22f, 0.34f, rotT)
            glowAlpha = baseEnd + bell * 0.54f
            glowScale = lerpFloat(0.94f, 1.0f, rotT) + bell * 0.14f
            shadowAlpha = lerpFloat(0.65f, 0.78f, rotT) + bell * 0.14f
        } else {
            // 2–3s: calm steady hold behind logo during "Mix Video" reveal
            glowAlpha = 0.34f
            glowScale = 1.0f
            shadowAlpha = 0.78f
        }

        if (glowAlpha > 0.01f) {
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(glowScale, glowScale)
            outerGlowPaint.alpha = (glowAlpha * 255f).toInt().coerceIn(0, 255)
            canvas.drawCircle(0f, 0f, glowRadiusPx, outerGlowPaint)
            canvas.restore()
        }

        if (shadowAlpha > 0.01f) {
            canvas.save()
            canvas.translate(cx, cy + 7f * density)
            softShadowPaint.alpha = (shadowAlpha * 255f).toInt().coerceIn(0, 255)
            canvas.drawCircle(0f, 0f, badgeRadiusPx * 1.24f, softShadowPaint)
            canvas.restore()
        }
    }
}

/**
 * Lightweight native Frame-0 splash overlay implementing the exact 4-second
 * minimal 3D Logo Reveal on Mix Video's Premium White & Blue palette:
 * - 0–1s: Smooth fade-in of the existing circular Mix Video logo
 * - 1–2s: Subtle GPU 3D rotation (rotationY/rotationX + perspective cameraDistance) with soft blue glow
 * - 2–3s: Smooth upward fade-in reveal of "Mix Video" below the logo
 * - 3–4s: Centered stable hold, then smooth fade transition to Home Screen
 */
@SuppressLint("ViewConstructor")
class InstantSplashOverlay(
    context: Context,
    private val spec: StartupSplashSpec,
    private val onFinished: () -> Unit
) : FrameLayout(context) {

    private val glowCanvasView: SoftBlueGlowCanvasView
    private val contentColumn: LinearLayout
    private val badgeFrame: FrameLayout
    private val sheenOverlayView: View
    private val titleView: TextView
    private val loadingTrack: FrameLayout
    private val loadingPill: View

    private val mainHandler = Handler(Looper.getMainLooper())
    private val smoothDecel = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    private var timelineAnimator: ValueAnimator? = null
    private var loadingPulseAnimator: ObjectAnimator? = null
    private var exitAnimator: ObjectAnimator? = null
    private var started = false
    private var dismissed = false
    private var isHomeContentReady = false
    private var hasDurationElapsed = false

    private val finishRunnable = Runnable {
        hasDurationElapsed = true
        maybeBeginFadeOutOrShowLoader()
    }

    init {
        tag = "instant_splash_overlay"
        setBackgroundColor(spec.backgroundArgb)
        isClickable = true
        isFocusable = true

        val isReduced = spec.motionTier == MotionPerformanceTier.REDUCED

        // Full-screen minimal GPU canvas for the soft blue glow & floor shadow
        glowCanvasView = SoftBlueGlowCanvasView(context, spec.motionTier).apply {
            badgeCenterYOffsetPx = -dpToPx(32f).toFloat()
        }
        addView(
            glowCanvasView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        contentColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val badgeSizePx = dpToPx(78f)
        // Shadow is drawn directly by SoftBlueGlowCanvasView so badgeFrame can animate
        // pure GPU alpha/scale/rotationY/rotationX without dynamic elevation rasterization.
        badgeFrame = FrameLayout(context).apply {
            tag = "instant_splash_logo_icon"
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    StartupSplashSpec.ELECTRIC_BLUE,
                    StartupSplashSpec.ROYAL_BLUE,
                    StartupSplashSpec.ROYAL_BLUE_DEEP
                )
            ).apply {
                shape = GradientDrawable.OVAL
            }
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            cameraDistance = 12f * resources.displayMetrics.density * resources.displayMetrics.density
            alpha = if (isReduced) 1f else 0f
            scaleX = if (isReduced) 1f else 0.92f
            scaleY = if (isReduced) 1f else 0.92f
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

        // Subtle, minimal diagonal sheen synchronized with the 1–2s 3D tilt
        sheenOverlayView = object : View(context) {
            override fun hasOverlappingRendering(): Boolean = false
        }.apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(95, 255, 255, 255),
                    Color.TRANSPARENT
                )
            )
            rotation = 22f
            alpha = 0f
            translationX = -badgeSizePx.toFloat()
        }
        badgeFrame.addView(
            sheenOverlayView,
            LayoutParams(dpToPx(30f), badgeSizePx * 2, Gravity.CENTER)
        )

        contentColumn.addView(
            badgeFrame,
            LinearLayout.LayoutParams(badgeSizePx, badgeSizePx)
        )

        contentColumn.addView(Space(context), LinearLayout.LayoutParams(1, dpToPx(22f)))

        titleView = TextView(context).apply {
            tag = "instant_splash_title"
            text = spec.appName
            setTextColor(spec.royalBlueDeepArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f * spec.fontSizeScale)
            typeface = createWeightedTypeface(
                weight = spec.fontWeightValue.coerceAtLeast(700),
                fallbackStyle = Typeface.BOLD
            )
            letterSpacing = 0.035f
            gravity = Gravity.CENTER
            includeFontPadding = false
            alpha = if (isReduced) 1f else 0f
            translationY = if (isReduced) 0f else dpToPx(14f).toFloat()
            scaleX = if (isReduced) 1f else 0.965f
            scaleY = if (isReduced) 1f else 0.965f
        }
        contentColumn.addView(
            titleView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        contentColumn.addView(Space(context), LinearLayout.LayoutParams(1, dpToPx(16f)))

        // Subtle blue loading indicator only if initialization continues past 4s
        val loaderWidthPx = dpToPx(72f)
        val loaderHeightPx = dpToPx(3f)
        loadingTrack = FrameLayout(context).apply {
            tag = "instant_splash_loading_indicator"
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = loaderHeightPx * 0.5f
                setColor(spec.lightBlueAccentArgb)
            }
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            visibility = View.INVISIBLE
            alpha = 0f
        }
        loadingPill = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = loaderHeightPx * 0.5f
                setColor(spec.royalBlueArgb)
            }
        }
        loadingTrack.addView(
            loadingPill,
            LayoutParams(dpToPx(28f), loaderHeightPx, Gravity.START or Gravity.CENTER_VERTICAL)
        )
        contentColumn.addView(
            loadingTrack,
            LinearLayout.LayoutParams(loaderWidthPx, loaderHeightPx)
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

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val parentCenterY = (bottom - top) * 0.5f
        val badgeCenterY = contentColumn.top + badgeFrame.top + badgeFrame.height * 0.5f
        if (badgeFrame.height > 0) {
            glowCanvasView.badgeCenterYOffsetPx = badgeCenterY - parentCenterY
        }
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = true

    fun startSplashTimeline() {
        if (started || dismissed) return
        started = true

        if (spec.motionTier == MotionPerformanceTier.REDUCED) {
            glowCanvasView.progress = 1f
            badgeFrame.alpha = 1f
            badgeFrame.scaleX = 1f
            badgeFrame.scaleY = 1f
            badgeFrame.rotationY = 0f
            badgeFrame.rotationX = 0f
            titleView.alpha = 1f
            titleView.translationY = 0f
            titleView.scaleX = 1f
            titleView.scaleY = 1f
            sheenOverlayView.alpha = 0f
        } else {
            val badgeSizePx = dpToPx(78f).toFloat()
            val textSlidePx = dpToPx(14f).toFloat()
            val peakRotY = when (spec.motionTier) {
                MotionPerformanceTier.HIGH -> 18f
                MotionPerformanceTier.MID -> 11f
                MotionPerformanceTier.LOW -> 0f
                MotionPerformanceTier.REDUCED -> 0f
            }
            val peakRotX = if (spec.motionTier == MotionPerformanceTier.HIGH) 4f else 0f
            val allowSheen = spec.motionTier == MotionPerformanceTier.HIGH || spec.motionTier == MotionPerformanceTier.MID
            var lastPhaseSettled = false

            timelineAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = NATIVE_SPLASH_DURATION_MS
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    val p = anim.animatedValue as Float
                    // Skip redundant canvas invalidation during 3–4s stable hold once settled
                    if (p < 0.76f) {
                        glowCanvasView.progress = p
                        lastPhaseSettled = false
                    } else if (!lastPhaseSettled) {
                        glowCanvasView.progress = 1f
                        lastPhaseSettled = true
                    }

                    // 0–1s (0.00..0.25): Smooth Fade-In of existing logo
                    if (p <= 0.25f) {
                        val t = easeOutCubic(p / 0.25f)
                        val scale = lerpFloat(0.92f, 1f, t)
                        badgeFrame.alpha = t
                        badgeFrame.scaleX = scale
                        badgeFrame.scaleY = scale
                        badgeFrame.rotationY = 0f
                        badgeFrame.rotationX = 0f
                        sheenOverlayView.alpha = 0f
                    } else if (p <= 0.50f) {
                        // 1–2s (0.25..0.50): Subtle 3D rotation + soft blue glow + quiet sheen
                        val rotT = (p - 0.25f) / 0.25f
                        val bell = sin(rotT * PI).toFloat()
                        val scale = 1f + bell * 0.028f
                        badgeFrame.alpha = 1f
                        badgeFrame.scaleX = scale
                        badgeFrame.scaleY = scale
                        badgeFrame.rotationY = peakRotY * bell
                        badgeFrame.rotationX = peakRotX * bell
                        if (allowSheen) {
                            sheenOverlayView.alpha = bell * 0.65f
                            sheenOverlayView.translationX = lerpFloat(-badgeSizePx, badgeSizePx, rotT)
                        }
                    } else if (badgeFrame.rotationY != 0f || badgeFrame.rotationX != 0f || badgeFrame.scaleX != 1f || sheenOverlayView.alpha != 0f) {
                        badgeFrame.alpha = 1f
                        badgeFrame.scaleX = 1f
                        badgeFrame.scaleY = 1f
                        badgeFrame.rotationY = 0f
                        badgeFrame.rotationX = 0f
                        sheenOverlayView.alpha = 0f
                    }

                    // 2–3s (0.50..0.75): Smooth "Mix Video" text reveal below logo
                    if (p < 0.50f) {
                        if (titleView.alpha != 0f) {
                            titleView.alpha = 0f
                            titleView.translationY = textSlidePx
                            titleView.scaleX = 0.965f
                            titleView.scaleY = 0.965f
                        }
                    } else if (p <= 0.75f) {
                        val t = easeOutCubic((p - 0.50f) / 0.25f)
                        titleView.alpha = t
                        titleView.translationY = (1f - t) * textSlidePx
                        val ts = lerpFloat(0.965f, 1f, t)
                        titleView.scaleX = ts
                        titleView.scaleY = ts
                    } else if (titleView.alpha != 1f || titleView.translationY != 0f) {
                        // 3–4s (0.75..1.00): Centered & completely stable
                        titleView.alpha = 1f
                        titleView.translationY = 0f
                        titleView.scaleX = 1f
                        titleView.scaleY = 1f
                    }
                }
                start()
            }
        }

        mainHandler.postDelayed(finishRunnable, NATIVE_SPLASH_DURATION_MS)
    }

    fun markHomeContentReady() {
        if (isHomeContentReady) return
        isHomeContentReady = true
        maybeBeginFadeOutOrShowLoader()
    }

    fun cancelAndDismissImmediately() {
        if (dismissed) return
        dismissed = true
        mainHandler.removeCallbacks(finishRunnable)
        timelineAnimator?.cancel()
        loadingPulseAnimator?.cancel()
        exitAnimator?.cancel()
        onFinished()
    }

    fun cancelWithoutCallback() {
        dismissed = true
        mainHandler.removeCallbacks(finishRunnable)
        timelineAnimator?.cancel()
        loadingPulseAnimator?.cancel()
        exitAnimator?.cancel()
    }

    private fun maybeBeginFadeOutOrShowLoader() {
        if (dismissed || !hasDurationElapsed) return
        if (!isHomeContentReady) {
            if (loadingTrack.visibility != View.VISIBLE) {
                loadingTrack.visibility = View.VISIBLE
                loadingTrack.animate().alpha(1f).setDuration(140L).start()
                if (spec.motionTier != MotionPerformanceTier.REDUCED && loadingPulseAnimator == null) {
                    val travel = dpToPx(44f).toFloat()
                    loadingPulseAnimator = ObjectAnimator.ofFloat(loadingPill, View.TRANSLATION_X, 0f, travel).apply {
                        duration = 650L
                        repeatCount = ValueAnimator.INFINITE
                        repeatMode = ValueAnimator.REVERSE
                        interpolator = smoothDecel
                        start()
                    }
                }
            }
            return
        }
        if (exitAnimator != null) return
        loadingPulseAnimator?.cancel()
        val fadeDuration = when (spec.motionTier) {
            MotionPerformanceTier.REDUCED -> 0L
            MotionPerformanceTier.LOW -> 140L
            else -> EXIT_FADE_DURATION_MS
        }
        if (fadeDuration == 0L) {
            dismissed = true
            onFinished()
            return
        }
        exitAnimator = ObjectAnimator.ofFloat(this, View.ALPHA, alpha, 0f).apply {
            duration = fadeDuration
            interpolator = smoothDecel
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
        timelineAnimator?.cancel()
        loadingPulseAnimator?.cancel()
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
        const val EXIT_FADE_DURATION_MS = 260L
    }
}
