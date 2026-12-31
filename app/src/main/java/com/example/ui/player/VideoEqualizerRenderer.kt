package com.example.ui.player

import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import com.example.playback.VideoEqualizerState

/**
 * Applies real-time GPU [VideoEqualizerState] adjustments (Brightness, Contrast, Saturation,
 * Hue, Sharpness) directly to a [TextureView] inside a player view hierarchy with zero
 * decoder restarts and zero CPU frame copies.
 *
 * - API 33+: Uses [RenderEffect.createColorFilterEffect] chained with an AGSL unsharp-mask
 *   [RuntimeShader] for genuine GPU sharpness.
 * - API 31–32: Uses [RenderEffect.createColorFilterEffect] with subtle micro-contrast lift
 *   for sharpness.
 * - API 24–30: Uses hardware-layer [Paint] with [ColorMatrixColorFilter].
 */
object VideoEqualizerRenderer {

    private const val SHARPNESS_AGSL = """
        uniform shader content;
        uniform float amount;
        half4 main(float2 coord) {
            half4 center = content.eval(coord);
            half4 left = content.eval(coord + float2(-1.0, 0.0));
            half4 right = content.eval(coord + float2(1.0, 0.0));
            half4 top = content.eval(coord + float2(0.0, -1.0));
            half4 bottom = content.eval(coord + float2(0.0, 1.0));
            half4 lap = center * 4.0 - (left + right + top + bottom);
            half3 sharpened = clamp(center.rgb + lap.rgb * amount, half3(0.0), half3(1.0));
            return half4(sharpened, center.a);
        }
    """

    private var cachedSharpnessShader: Any? = null

    fun applyToPlayerView(root: View?, state: VideoEqualizerState) {
        if (root == null) return
        val targetView: View = findFirstTextureView(root) ?: root
        if (state.isDefault) {
            clearEffects(targetView)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyApi31Plus(targetView, state)
        } else {
            applyLegacyColorMatrix(targetView, state)
        }
    }

    fun clearEffects(view: View?) {
        if (view == null) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.setRenderEffect(null)
            }
            view.setLayerType(View.LAYER_TYPE_NONE, null)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyApi31Plus(targetView: View, state: VideoEqualizerState) {
        runCatching {
            val useAgslSharpness = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                state.sharpness > 0.01f
            val matrix = state.buildColorMatrix(includeSharpnessContrastFallback = !useAgslSharpness)
            val colorEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))

            val finalEffect = if (useAgslSharpness) {
                buildChainedSharpnessEffect(colorEffect, state.sharpness) ?: colorEffect
            } else {
                colorEffect
            }
            targetView.setRenderEffect(finalEffect)
        }.onFailure {
            applyLegacyColorMatrix(targetView, state)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun buildChainedSharpnessEffect(
        colorEffect: RenderEffect,
        sharpness: Float
    ): RenderEffect? {
        return runCatching {
            val shader = (cachedSharpnessShader as? RuntimeShader)
                ?: RuntimeShader(SHARPNESS_AGSL).also { cachedSharpnessShader = it }
            shader.setFloatUniform("amount", (sharpness.coerceIn(0f, 1f) * 0.65f))
            val sharpEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
            RenderEffect.createChainEffect(sharpEffect, colorEffect)
        }.getOrNull()
    }

    private fun applyLegacyColorMatrix(targetView: View, state: VideoEqualizerState) {
        runCatching {
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(
                    state.buildColorMatrix(includeSharpnessContrastFallback = true)
                )
            }
            targetView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        }
    }

    private fun findFirstTextureView(root: View): TextureView? {
        if (root is TextureView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findFirstTextureView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }
}
