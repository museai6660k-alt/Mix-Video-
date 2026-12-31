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
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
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
import kotlin.math.cos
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
                appName = "MIX VIDEO",
                fontWeightValue = fontWeightValue,
                fontSizeScale = fontSizeScale,
                motionTier = motionTier
            )
        }
    }
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

/**
 * Hardware-accelerated, zero-per-frame-allocation 2.5D Canvas view rendering:
 * - Stage 1: Blue Energy core ignition expanding cleanly into a ring
 * - Stage 2: Smooth GPU 2.5D tilted rotating energy ring with soft ambient shadow (no android.graphics.Camera)
 * - Stage 3: Converging orbital blue light streaks + soft badge backing shadow (no per-frame setLocalMatrix)
 */
@SuppressLint("ViewConstructor")
private class BlueEnergyCanvasView(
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
    private val shadowOval = RectF()
    private val ringSweepRect = RectF()

    private var maxRingRadiusPx = 56f * density
    private var badgeRadiusPx = 39f * density

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val badgeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(30, 29, 78, 216)
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = StartupSplashSpec.ROYAL_BLUE
    }
    private val pointCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = StartupSplashSpec.ELECTRIC_BLUE
    }
    private val ringGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = StartupSplashSpec.LIGHT_BLUE_ACCENT
        strokeCap = Paint.Cap.ROUND
    }
    private val ringStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val ringHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }
    private val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val streakHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    init {
        tag = "instant_splash_energy_canvas"
        setWillNotDraw(false)
    }

    override fun hasOverlappingRendering(): Boolean = false

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        maxRingRadiusPx = (minOf(w, h) * 0.16f).coerceIn(50f * density, 74f * density)
        badgeRadiusPx = 39f * density

        // Pre-built fixed-origin shaders: never mutated with setLocalMatrix inside onDraw().
        haloPaint.shader = RadialGradient(
            0f,
            0f,
            maxRingRadiusPx * 1.65f,
            intArrayOf(
                Color.argb(225, 234, 244, 255),
                Color.argb(110, 234, 244, 255),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        badgeShadowPaint.shader = RadialGradient(
            0f,
            0f,
            badgeRadiusPx * 1.38f,
            intArrayOf(
                Color.argb(66, 29, 78, 216),
                Color.argb(24, 37, 99, 235),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )

        ringStrokePaint.shader = SweepGradient(
            0f,
            0f,
            intArrayOf(
                StartupSplashSpec.ROYAL_BLUE_DEEP,
                StartupSplashSpec.ELECTRIC_BLUE,
                Color.WHITE,
                StartupSplashSpec.ROYAL_BLUE,
                StartupSplashSpec.ROYAL_BLUE_DEEP
            ),
            floatArrayOf(0f, 0.25f, 0.42f, 0.68f, 1f)
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return

        val cy = height * 0.5f + badgeCenterYOffsetPx
        val cx = width * 0.5f
        val p = progress

        if (tier == MotionPerformanceTier.REDUCED || p >= 0.995f) {
            canvas.save()
            canvas.translate(cx, cy)
            haloPaint.alpha = 175
            canvas.drawCircle(0f, 0f, badgeRadiusPx * 1.55f, haloPaint)
            canvas.translate(0f, 6f * density)
            badgeShadowPaint.alpha = 170
            canvas.drawCircle(0f, 0f, badgeRadiusPx * 1.24f, badgeShadowPaint)
            canvas.restore()
            return
        }

        // Ambient #EAF4FF soft halo using pure GPU scale (zero shader churn)
        val haloScale = 0.28f + 0.72f * smoothStep(0.02f, 0.56f, p)
        val haloAlpha = (215f * smoothStep(0.01f, 0.14f, p) * (1f - 0.28f * smoothStep(0.70f, 0.98f, p))).toInt()
        if (haloAlpha > 2) {
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(haloScale, haloScale)
            haloPaint.alpha = haloAlpha
            canvas.drawCircle(0f, 0f, maxRingRadiusPx * 1.65f, haloPaint)
            canvas.restore()
        }

        // Stage 1: Blue energy point ignition at center
        val pointAlpha = smoothStep(0.00f, 0.09f, p) * (1f - smoothStep(0.16f, 0.29f, p))
        if (pointAlpha > 0.01f) {
            val ptRadius = lerpFloat(2.5f * density, 10.5f * density, smoothStep(0.0f, 0.22f, p))
            pointPaint.alpha = (pointAlpha * 105f).toInt()
            canvas.drawCircle(cx, cy, ptRadius * 1.65f, pointPaint)
            pointCorePaint.alpha = (pointAlpha * 255f).toInt()
            canvas.drawCircle(cx, cy, ptRadius, pointCorePaint)
        }

        // Stage 1 -> Stage 2: Lightweight GPU 2.5D tilted rotating energy ring
        val ringExpand = smoothStep(0.06f, 0.26f, p)
        val ringAlpha = smoothStep(0.06f, 0.16f, p) * (1f - smoothStep(0.54f, 0.72f, p))
        val ringR = lerpFloat(6f * density, maxRingRadiusPx, ringExpand)

        if (ringAlpha > 0.01f && ringR > 1f) {
            val tiltPhase = smoothStep(0.16f, 0.58f, p)
            val perspectiveYScale = if (tier == MotionPerformanceTier.LOW) {
                0.82f
            } else {
                lerpFloat(0.46f, 0.88f, tiltPhase)
            }
            val yawDeg = if (tier == MotionPerformanceTier.LOW) 0f else lerpFloat(-18f, 14f, tiltPhase)
            val spinDeg = p * 460f

            if (tier == MotionPerformanceTier.HIGH || tier == MotionPerformanceTier.MID) {
                val shadowW = ringR * 0.94f
                val shadowH = ringR * 0.20f
                shadowOval.set(
                    cx - shadowW,
                    cy + ringR * 0.86f - shadowH,
                    cx + shadowW,
                    cy + ringR * 0.86f + shadowH
                )
                shadowPaint.alpha = (ringAlpha * 30f * tiltPhase).toInt()
                canvas.drawOval(shadowOval, shadowPaint)
            }

            // Pure 2.5D GPU transform stack: rotate(yaw) -> scale(1, yScale) -> rotate(spin) -> drawCircle
            // Avoids android.graphics.Camera AND avoids mutating SweepGradient.setLocalMatrix().
            canvas.save()
            canvas.translate(cx, cy)
            if (yawDeg != 0f) {
                canvas.rotate(yawDeg)
            }
            canvas.scale(1f, perspectiveYScale)
            canvas.rotate(spinDeg)

            ringGlowPaint.strokeWidth = 9.5f * density
            ringGlowPaint.alpha = (ringAlpha * 165f).toInt()
            canvas.drawCircle(0f, 0f, ringR, ringGlowPaint)

            ringStrokePaint.strokeWidth = 4.0f * density
            ringStrokePaint.alpha = (ringAlpha * 255f).toInt()
            canvas.drawCircle(0f, 0f, ringR, ringStrokePaint)

            if (tier != MotionPerformanceTier.LOW) {
                ringSweepRect.set(-ringR, -ringR, ringR, ringR)
                ringHighlightPaint.strokeWidth = 2.2f * density
                ringHighlightPaint.alpha = (ringAlpha * 210f).toInt()
                canvas.drawArc(ringSweepRect, -28f, 64f, false, ringHighlightPaint)
                canvas.drawArc(ringSweepRect, 152f, 40f, false, ringHighlightPaint)
            }

            canvas.restore()
        }

        // Stage 3: Lightweight orbital blue light streaks converging inward (single clean glow + core pass)
        val streakAlpha = smoothStep(0.32f, 0.42f, p) * (1f - smoothStep(0.64f, 0.76f, p))
        if (streakAlpha > 0.01f) {
            val streakCount = when (tier) {
                MotionPerformanceTier.HIGH -> 5
                MotionPerformanceTier.MID -> 4
                MotionPerformanceTier.LOW -> 2
                MotionPerformanceTier.REDUCED -> 0
            }
            val converge = smoothStep(0.35f, 0.68f, p)
            val orbitShift = smoothStep(0.32f, 0.72f, p) * 2.5f * PI.toFloat()
            val tiltCompress = lerpFloat(0.68f, 0.96f, converge)
            val invCount = (2f * PI.toFloat()) / streakCount.coerceAtLeast(1)

            for (i in 0 until streakCount) {
                val headAngle = (i * invCount) + orbitShift
                val headR = lerpFloat(maxRingRadiusPx, 6f * density, converge)
                val hx = cx + cos(headAngle) * headR
                val hy = cy + sin(headAngle) * headR * tiltCompress

                val tailAngle = headAngle - lerpFloat(0.72f, 0.26f, converge)
                val tailR = (headR + lerpFloat(6f * density, 22f * density, converge))
                    .coerceAtMost(maxRingRadiusPx * 1.12f)
                val tx = cx + cos(tailAngle) * tailR
                val ty = cy + sin(tailAngle) * tailR * tiltCompress

                // Single compact glow stroke + crisp blue core + head spark (minimal overdraw)
                streakPaint.color = StartupSplashSpec.LIGHT_BLUE_ACCENT
                streakPaint.strokeWidth = 5.5f * density
                streakPaint.alpha = (streakAlpha * 145f).toInt()
                canvas.drawLine(tx, ty, hx, hy, streakPaint)

                streakPaint.color = if (i % 2 == 0) StartupSplashSpec.ELECTRIC_BLUE else StartupSplashSpec.ROYAL_BLUE
                streakPaint.strokeWidth = 2.8f * density
                streakPaint.alpha = (streakAlpha * 240f).toInt()
                canvas.drawLine(tx, ty, hx, hy, streakPaint)

                streakHeadPaint.alpha = (streakAlpha * 235f).toInt()
                canvas.drawCircle(hx, hy, 2.5f * density, streakHeadPaint)
            }
        }

        // Pre-rendered soft badge floor shadow drawn directly on GPU canvas instead of HWUI view elevation
        // (avoids offscreen saveLayer + dynamic shadow rasterization while badgeFrame fades/scales).
        val logoAlpha = smoothStep(0.48f, 0.70f, p)
        if (logoAlpha > 0.02f) {
            val logoSettle = smoothStep(0.48f, 0.84f, p)
            val shadowScale = lerpFloat(0.78f, 1.0f, logoSettle)
            canvas.save()
            canvas.translate(cx, cy + 6f * density * logoSettle)
            canvas.scale(shadowScale, shadowScale)
            badgeShadowPaint.alpha = (logoAlpha * 175f).toInt()
            canvas.drawCircle(0f, 0f, badgeRadiusPx * 1.24f, badgeShadowPaint)
            canvas.restore()
        }
    }
}

/**
 * Lightweight native splash overlay rendered on Frame 0 before Compose initializes:
 * - Pure White (#FFFFFF) background with #EAF4FF + Royal Blue 2.5D energy ring & light streak reveal
 * - Centered Mix Video circular blue badge + pure white Play symbol (zero HWUI offscreen shadow pass)
 * - Bold Royal Blue "MIX VIDEO" typography with fade-in & upward settle
 * - Subtle blue loading indicator only if initialization continues past the ~1.8s animation
 */
@SuppressLint("ViewConstructor")
class InstantSplashOverlay(
    context: Context,
    private val spec: StartupSplashSpec,
    private val onFinished: () -> Unit
) : FrameLayout(context) {

    private val energyCanvasView: BlueEnergyCanvasView
    private val contentColumn: LinearLayout
    private val badgeFrame: FrameLayout
    private val sheenOverlayView: View
    private val titleView: TextView
    private val loadingTrack: FrameLayout
    private val loadingPill: View

    private val mainHandler = Handler(Looper.getMainLooper())
    private val fastOutSlowIn = PathInterpolator(0.22f, 1f, 0.36f, 1f)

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

        // Full-screen GPU canvas drawing the 2.5D Blue Energy Ring, Light Streaks & badge shadow
        energyCanvasView = BlueEnergyCanvasView(context, spec.motionTier).apply {
            badgeCenterYOffsetPx = -dpToPx(24f).toFloat()
        }
        addView(
            energyCanvasView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        contentColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val badgeSizePx = dpToPx(78f)
        // Shadow is drawn directly by BlueEnergyCanvasView so badgeFrame can animate scale/alpha
        // on the GPU with zero dynamic elevation shadow re-rasterization or offscreen saveLayer churn.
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
            alpha = if (isReduced) 1f else 0f
            scaleX = if (isReduced) 1f else 0.80f
            scaleY = if (isReduced) 1f else 0.80f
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

        // Diagonal specular light sweep across the circular Mix Video badge (Stage 3)
        sheenOverlayView = object : View(context) {
            override fun hasOverlappingRendering(): Boolean = false
        }.apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(175, 255, 255, 255),
                    Color.TRANSPARENT
                )
            )
            rotation = 24f
            alpha = 0f
            translationX = -badgeSizePx.toFloat()
        }
        badgeFrame.addView(
            sheenOverlayView,
            LayoutParams(dpToPx(34f), badgeSizePx * 2, Gravity.CENTER)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * spec.fontSizeScale)
            typeface = createWeightedTypeface(
                weight = spec.fontWeightValue.coerceAtLeast(800),
                fallbackStyle = Typeface.BOLD
            )
            letterSpacing = 0.085f
            gravity = Gravity.CENTER
            includeFontPadding = false
            alpha = if (isReduced) 1f else 0f
            translationY = if (isReduced) 0f else dpToPx(12f).toFloat()
        }
        contentColumn.addView(
            titleView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        contentColumn.addView(Space(context), LinearLayout.LayoutParams(1, dpToPx(16f)))

        // Stage 6 subtle loading indicator (stays invisible unless init runs past 1.8s)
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

    override fun onTouchEvent(event: MotionEvent?): Boolean = true

    fun startSplashTimeline() {
        if (started || dismissed) return
        started = true

        if (spec.motionTier == MotionPerformanceTier.REDUCED) {
            energyCanvasView.progress = 1f
            badgeFrame.alpha = 1f
            badgeFrame.scaleX = 1f
            badgeFrame.scaleY = 1f
            titleView.alpha = 1f
            titleView.translationY = 0f
            sheenOverlayView.alpha = 0f
        } else {
            val badgeSizePx = dpToPx(78f).toFloat()
            val textSlidePx = dpToPx(12f).toFloat()
            val allowSheen = spec.motionTier != MotionPerformanceTier.LOW
            var lastLogoAlpha = -1f
            var lastSheenAlpha = -1f
            var lastTextProgress = -1f

            timelineAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = NATIVE_SPLASH_DURATION_MS
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    val p = anim.animatedValue as Float
                    energyCanvasView.progress = p

                    // Stage 3/4: Mix Video badge materializes smoothly via pure 2.5D scale + fade
                    val logoAlpha = smoothStep(0.48f, 0.70f, p)
                    if (logoAlpha != lastLogoAlpha || logoAlpha in 0.001f..0.999f) {
                        lastLogoAlpha = logoAlpha
                        val logoSettle = smoothStep(0.48f, 0.84f, p)
                        val microPeak = (sin(logoSettle * PI) * 0.015).toFloat()
                        val logoScale = lerpFloat(0.80f, 1f, logoSettle) + microPeak
                        badgeFrame.alpha = logoAlpha
                        badgeFrame.scaleX = logoScale
                        badgeFrame.scaleY = logoScale
                    }

                    // Diagonal specular light sweep across logo (skipped on LOW tier to save GPU fill)
                    if (allowSheen) {
                        val sheenVis = smoothStep(0.60f, 0.68f, p) * (1f - smoothStep(0.75f, 0.84f, p))
                        if (sheenVis != lastSheenAlpha) {
                            lastSheenAlpha = sheenVis
                            sheenOverlayView.alpha = sheenVis
                            sheenOverlayView.translationX = lerpFloat(-badgeSizePx, badgeSizePx, smoothStep(0.60f, 0.84f, p))
                        }
                    }

                    // Stage 5: Bold royal blue "MIX VIDEO" reveal + slight upward settle
                    val textProgress = smoothStep(0.65f, 0.90f, p)
                    if (textProgress != lastTextProgress) {
                        lastTextProgress = textProgress
                        titleView.alpha = textProgress
                        titleView.translationY = (1f - textProgress) * textSlidePx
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
                        interpolator = fastOutSlowIn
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
            MotionPerformanceTier.LOW -> 100L
            else -> EXIT_FADE_DURATION_MS
        }
        if (fadeDuration == 0L) {
            dismissed = true
            onFinished()
            return
        }
        exitAnimator = ObjectAnimator.ofFloat(this, View.ALPHA, alpha, 0f).apply {
            duration = fadeDuration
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
        const val NATIVE_SPLASH_DURATION_MS = 1800L
        const val EXIT_FADE_DURATION_MS = 160L
    }
}
