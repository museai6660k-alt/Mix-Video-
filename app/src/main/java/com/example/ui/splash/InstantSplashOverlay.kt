package com.example.ui.splash

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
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
 * Hardware-accelerated, zero-per-frame-allocation Canvas view rendering:
 * - Stage 1: Blue Energy core ignition expanding into a luminous ring
 * - Stage 2: 3D tilted rotating energy ring with studio rim lighting & soft floor shadow
 * - Stage 3: Multiple orbital blue light streaks converging inward to form the logo + diagonal sheen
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
    private val camera = Camera()
    private val ringMatrix = Matrix()
    private val shaderMatrix = Matrix()
    private val ringOval = RectF()
    private val shadowOval = RectF()
    private val sweepRect = RectF()

    private var centerX = 0f
    private var centerY = 0f
    private var maxRingRadiusPx = 56f * density
    private var badgeRadiusPx = 39f * density

    private var haloShader: RadialGradient? = null
    private var ringSweepShader: SweepGradient? = null
    private var logoSweepShader: LinearGradient? = null

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(36, 29, 78, 216)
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
    }
    private val logoSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        tag = "instant_splash_energy_canvas"
        setWillNotDraw(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w * 0.5f
        centerY = h * 0.5f + badgeCenterYOffsetPx
        maxRingRadiusPx = (minOf(w, h) * 0.16f).coerceIn(50f * density, 74f * density)
        badgeRadiusPx = 39f * density

        haloShader = RadialGradient(
            0f,
            0f,
            maxRingRadiusPx * 1.9f,
            intArrayOf(
                Color.argb(235, 234, 244, 255),
                Color.argb(120, 234, 244, 255),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        haloPaint.shader = haloShader

        ringSweepShader = SweepGradient(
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
        ringStrokePaint.shader = ringSweepShader

        logoSweepShader = LinearGradient(
            -badgeRadiusPx * 1.3f,
            -badgeRadiusPx * 0.5f,
            badgeRadiusPx * 1.3f,
            badgeRadiusPx * 0.5f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(150, 234, 244, 255),
                Color.argb(210, 255, 255, 255),
                Color.argb(130, 234, 244, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.35f, 0.5f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        logoSheenPaint.shader = logoSweepShader
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val cy = height * 0.5f + badgeCenterYOffsetPx
        val cx = width * 0.5f
        val p = progress

        if (tier == MotionPerformanceTier.REDUCED || p >= 0.995f) {
            // Subtle static ambient #EAF4FF halo behind settled logo
            canvas.save()
            canvas.translate(cx, cy)
            haloPaint.alpha = 180
            canvas.drawCircle(0f, 0f, badgeRadiusPx * 1.65f, haloPaint)
            canvas.restore()
            return
        }

        // Ambient #EAF4FF soft halo
        val haloScale = 0.25f + 0.85f * smoothStep(0.02f, 0.58f, p)
        val haloAlpha = (230f * smoothStep(0.01f, 0.14f, p) * (1f - 0.32f * smoothStep(0.70f, 0.98f, p))).toInt()
        if (haloAlpha > 2) {
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(haloScale, haloScale)
            haloPaint.alpha = haloAlpha
            canvas.drawCircle(0f, 0f, maxRingRadiusPx * 1.75f, haloPaint)
            canvas.restore()
        }

        // Stage 1: Blue energy point ignition at center
        val pointAlpha = smoothStep(0.00f, 0.09f, p) * (1f - smoothStep(0.16f, 0.30f, p))
        if (pointAlpha > 0.01f) {
            val ptRadius = lerpFloat(2.5f * density, 11f * density, smoothStep(0.0f, 0.22f, p))
            pointPaint.alpha = (pointAlpha * 115f).toInt()
            canvas.drawCircle(cx, cy, ptRadius * 1.75f, pointPaint)
            pointCorePaint.alpha = (pointAlpha * 255f).toInt()
            canvas.drawCircle(cx, cy, ptRadius, pointCorePaint)
        }

        // Stage 1 -> Stage 2: Expanding 3D energy ring
        val ringExpand = smoothStep(0.06f, 0.26f, p)
        val ringAlpha = smoothStep(0.06f, 0.16f, p) * (1f - smoothStep(0.54f, 0.72f, p))
        val ringR = lerpFloat(6f * density, maxRingRadiusPx, ringExpand)

        if (ringAlpha > 0.01f && ringR > 1f) {
            val tiltPhase = smoothStep(0.16f, 0.58f, p)
            val tiltXDeg = if (tier == MotionPerformanceTier.LOW) 24f else lerpFloat(60f, 22f, tiltPhase)
            val rotYDeg = if (tier == MotionPerformanceTier.LOW) 0f else lerpFloat(-26f, 20f, tiltPhase)
            val spinDeg = p * 480f

            // Subtle floor shadow under floating 3D ring on HIGH/MID
            if (tier == MotionPerformanceTier.HIGH || tier == MotionPerformanceTier.MID) {
                val shadowW = ringR * 0.96f
                val shadowH = ringR * 0.24f
                shadowOval.set(
                    cx - shadowW,
                    cy + ringR * 0.88f - shadowH,
                    cx + shadowW,
                    cy + ringR * 0.88f + shadowH
                )
                shadowPaint.alpha = (ringAlpha * 34f * tiltPhase).toInt()
                canvas.drawOval(shadowOval, shadowPaint)
            }

            canvas.save()
            canvas.translate(cx, cy)

            ringMatrix.reset()
            camera.save()
            camera.setLocation(0f, 0f, -14f * density)
            camera.rotateX(tiltXDeg)
            if (rotYDeg != 0f) {
                camera.rotateY(rotYDeg)
            }
            camera.getMatrix(ringMatrix)
            camera.restore()
            canvas.concat(ringMatrix)

            ringOval.set(-ringR, -ringR, ringR, ringR)

            // Outer soft #EAF4FF energy ring aura
            ringGlowPaint.strokeWidth = 11f * density
            ringGlowPaint.alpha = (ringAlpha * 185f).toInt()
            canvas.drawOval(ringOval, ringGlowPaint)

            // Crisp rotating royal/electric blue metallic ring
            shaderMatrix.setRotate(spinDeg)
            ringSweepShader?.setLocalMatrix(shaderMatrix)
            ringStrokePaint.strokeWidth = 4.2f * density
            ringStrokePaint.alpha = (ringAlpha * 255f).toInt()
            canvas.drawOval(ringOval, ringStrokePaint)

            // Bright rotating rim highlight arc
            if (tier != MotionPerformanceTier.LOW) {
                ringHighlightPaint.strokeWidth = 2.4f * density
                ringHighlightPaint.alpha = (ringAlpha * 215f).toInt()
                canvas.drawArc(ringOval, spinDeg - 28f, 68f, false, ringHighlightPaint)
                canvas.drawArc(ringOval, spinDeg + 152f, 44f, false, ringHighlightPaint)
            }

            canvas.restore()
        }

        // Stage 3: Cinematic orbital light streaks traveling inward to assemble the Mix Video badge
        val streakAlpha = smoothStep(0.32f, 0.42f, p) * (1f - smoothStep(0.64f, 0.76f, p))
        if (streakAlpha > 0.01f) {
            val streakCount = when (tier) {
                MotionPerformanceTier.HIGH -> 6
                MotionPerformanceTier.MID -> 4
                MotionPerformanceTier.LOW -> 2
                MotionPerformanceTier.REDUCED -> 0
            }
            val converge = smoothStep(0.35f, 0.68f, p)
            val orbitShift = smoothStep(0.32f, 0.72f, p) * 2.6f * PI.toFloat()
            val tiltCompress = lerpFloat(0.68f, 0.96f, converge)

            for (i in 0 until streakCount) {
                val baseAngle = (i * (2f * PI.toFloat() / streakCount))
                val headAngle = baseAngle + orbitShift
                val headR = lerpFloat(maxRingRadiusPx, 5f * density, converge)
                val hx = cx + cos(headAngle) * headR
                val hy = cy + sin(headAngle) * headR * tiltCompress

                val tailAngle = headAngle - lerpFloat(0.75f, 0.28f, converge)
                val tailR = (headR + lerpFloat(6f * density, 24f * density, converge)).coerceAtMost(maxRingRadiusPx * 1.15f)
                val tx = cx + cos(tailAngle) * tailR
                val ty = cy + sin(tailAngle) * tailR * tiltCompress

                val midAngle = (headAngle + tailAngle) * 0.5f
                val midR = (headR + tailR) * 0.52f
                val mx = cx + cos(midAngle) * midR
                val my = cy + sin(midAngle) * midR * tiltCompress

                // Soft #EAF4FF streak glow
                streakPaint.color = StartupSplashSpec.LIGHT_BLUE_ACCENT
                streakPaint.strokeWidth = 7f * density
                streakPaint.alpha = (streakAlpha * 165f).toInt()
                canvas.drawLine(tx, ty, mx, my, streakPaint)
                canvas.drawLine(mx, my, hx, hy, streakPaint)

                // Vibrant royal / electric blue streak core
                streakPaint.color = if (i % 2 == 0) StartupSplashSpec.ELECTRIC_BLUE else StartupSplashSpec.ROYAL_BLUE
                streakPaint.strokeWidth = 3.2f * density
                streakPaint.alpha = (streakAlpha * 245f).toInt()
                canvas.drawLine(tx, ty, mx, my, streakPaint)
                canvas.drawLine(mx, my, hx, hy, streakPaint)

                // Bright specular head spark
                streakHeadPaint.color = Color.WHITE
                streakHeadPaint.alpha = (streakAlpha * 235f).toInt()
                canvas.drawCircle(hx, hy, 2.8f * density, streakHeadPaint)
            }
        }

        // Stage 3/4 finish: Subtle radial light sweep burst behind logo right as badge locks in
        val sweepAlpha = smoothStep(0.60f, 0.68f, p) * (1f - smoothStep(0.74f, 0.84f, p))
        if (sweepAlpha > 0.01f && tier != MotionPerformanceTier.LOW) {
            val sweepTravel = smoothStep(0.60f, 0.82f, p)
            val offset = lerpFloat(-badgeRadiusPx * 1.4f, badgeRadiusPx * 1.4f, sweepTravel)
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(-28f)
            sweepRect.set(-badgeRadiusPx * 1.25f, -badgeRadiusPx * 1.25f, badgeRadiusPx * 1.25f, badgeRadiusPx * 1.25f)
            shaderMatrix.setTranslate(offset, 0f)
            logoSweepShader?.setLocalMatrix(shaderMatrix)
            logoSheenPaint.alpha = (sweepAlpha * 200f).toInt()
            canvas.drawCircle(0f, 0f, badgeRadiusPx * 1.16f, logoSheenPaint)
            canvas.restore()
        }
    }
}

/**
 * Lightweight native splash overlay rendered on Frame 0 before Compose initializes:
 * - Pure White (#FFFFFF) background with #EAF4FF + Royal Blue 3D energy ring & light streak reveal
 * - Centered Mix Video circular blue badge + pure white Play symbol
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
    private val fastOutSlowIn = PathInterpolator(0.4f, 0f, 0.2f, 1f)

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
        val density = resources.displayMetrics.density

        // Full-screen GPU canvas drawing the 3D Blue Energy Ring & Converging Light Streaks
        energyCanvasView = BlueEnergyCanvasView(context, spec.motionTier).apply {
            // Center the canvas energy focal point on the logo badge (slightly above column center due to text below)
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
        badgeFrame = FrameLayout(context).apply {
            tag = "instant_splash_logo_icon"
            val circleBg = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    StartupSplashSpec.ELECTRIC_BLUE,
                    StartupSplashSpec.ROYAL_BLUE,
                    StartupSplashSpec.ROYAL_BLUE_DEEP
                )
            ).apply {
                shape = GradientDrawable.OVAL
            }
            background = circleBg
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            elevation = 16f * (density / 2f).coerceAtLeast(1f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                outlineAmbientShadowColor = Color.argb(90, 29, 78, 216)
                outlineSpotShadowColor = Color.argb(125, 37, 99, 235)
            }
            cameraDistance = 16f * density * resources.displayMetrics.densityDpi.coerceAtLeast(160)
            alpha = if (isReduced) 1f else 0f
            scaleX = if (isReduced) 1f else 0.78f
            scaleY = if (isReduced) 1f else 0.78f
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
        sheenOverlayView = View(context).apply {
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
            badgeFrame.rotationX = 0f
            badgeFrame.rotationY = 0f
            titleView.alpha = 1f
            titleView.translationY = 0f
            sheenOverlayView.alpha = 0f
        } else {
            val badgeSizePx = dpToPx(78f).toFloat()
            val textSlidePx = dpToPx(12f).toFloat()
            timelineAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = NATIVE_SPLASH_DURATION_MS
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    val p = anim.animatedValue as Float
                    energyCanvasView.progress = p

                    // Stage 3/4: Mix Video badge materializes smoothly with subtle 3D tilt settle
                    val logoAlpha = smoothStep(0.48f, 0.70f, p)
                    val logoSettle = smoothStep(0.48f, 0.84f, p)
                    val microPeak = (sin(logoSettle * PI) * 0.018).toFloat()
                    val logoScale = lerpFloat(0.78f, 1f, logoSettle) + microPeak

                    badgeFrame.alpha = logoAlpha
                    badgeFrame.scaleX = logoScale
                    badgeFrame.scaleY = logoScale
                    if (spec.motionTier == MotionPerformanceTier.HIGH || spec.motionTier == MotionPerformanceTier.MID) {
                        badgeFrame.rotationX = (1f - logoSettle) * 14f
                        badgeFrame.rotationY = (1f - logoSettle) * -10f
                    }

                    // Diagonal specular light sweep across logo
                    val sheenVis = smoothStep(0.60f, 0.68f, p) * (1f - smoothStep(0.75f, 0.84f, p))
                    sheenOverlayView.alpha = sheenVis
                    sheenOverlayView.translationX = lerpFloat(-badgeSizePx, badgeSizePx, smoothStep(0.60f, 0.84f, p))

                    // Stage 5: Bold royal blue "MIX VIDEO" reveal + slight upward settle
                    val textProgress = smoothStep(0.65f, 0.90f, p)
                    titleView.alpha = textProgress
                    titleView.translationY = (1f - textProgress) * textSlidePx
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
        exitAnimator = ObjectAnimator.ofFloat(this, View.ALPHA, alpha, 0f).apply {
            duration = EXIT_FADE_DURATION_MS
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
        const val EXIT_FADE_DURATION_MS = 240L
    }
}
