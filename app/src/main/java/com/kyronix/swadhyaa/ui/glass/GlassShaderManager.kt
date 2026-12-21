package com.kyronix.swadhyaa.ui.glass

import android.content.Context
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.kyronix.swadhyaa.R

/**
 * Loads and caches the AGSL shader source outside drawing loops.
 * Each glass surface obtains its own [RuntimeShader] instance once so sibling
 * surfaces never corrupt one another's uniforms on the deferred RenderThread.
 */
object GlassShaderManager {

    private const val TAG = "GlassShaderManager"

    @Volatile
    private var cachedSource: String? = null

    @Volatile
    private var compileFailed: Boolean = false

    fun loadSource(context: Context): String? {
        if (compileFailed) return null
        cachedSource?.let { return it }
        return synchronized(this) {
            cachedSource?.let { return@synchronized it }
            runCatching {
                context.resources.openRawResource(R.raw.liquid_glass)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                    .also { cachedSource = it }
            }.onFailure { err ->
                Log.w(TAG, "Failed to load liquid_glass.agsl", err)
                compileFailed = true
            }.getOrNull()
        }
    }

    /** Creates one reusable [RuntimeShader] per glass surface (API 33+ only). */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createShaderInstance(context: Context): RuntimeShader? {
        if (compileFailed) return null
        val src = loadSource(context) ?: return null
        return runCatching {
            RuntimeShader(src)
        }.onFailure { err ->
            Log.e(TAG, "AGSL RuntimeShader compilation failed — falling back to blur/layered glass", err)
            compileFailed = true
        }.getOrNull()
    }

    fun isShaderAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !compileFailed

    /**
     * Updates every declared uniform on [shader] with validated finite values.
     * Uniform names and types match `app/src/main/res/raw/liquid_glass.agsl` 1:1.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun bindUniforms(
        shader: RuntimeShader,
        widthPx: Float,
        heightPx: Float,
        offsetX: Float,
        offsetY: Float,
        backdropWidthPx: Float,
        backdropHeightPx: Float,
        cornerRadiusPx: Float,
        spec: GlassMaterialSpec,
        density: Float,
        tintRgb: Int,
        lightX: Float,
        lightY: Float,
        isDark: Boolean = com.kyronix.swadhyaa.ui.theme.AppColors.isDark
    ) {
        val safeW = widthPx.coerceAtLeast(2f)
        val safeH = heightPx.coerceAtLeast(2f)
        val safeBackdropW = backdropWidthPx.coerceAtLeast(safeW)
        val safeBackdropH = backdropHeightPx.coerceAtLeast(safeH)
        val maxR = minOf(safeW, safeH) * 0.5f
        val safeR = cornerRadiusPx.coerceIn(1f, maxR.coerceAtLeast(1f))

        shader.setFloatUniform("resolution", safeW, safeH)
        shader.setFloatUniform("contentOffset", offsetX, offsetY)
        shader.setFloatUniform("backdropSize", safeBackdropW, safeBackdropH)
        shader.setFloatUniform("cornerRadius", safeR)

        shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
        shader.setFloatUniform("clarity", spec.clarity.coerceIn(0f, 1f))
        shader.setFloatUniform("bezelWidth", (spec.bezelWidthDp * density).coerceAtLeast(1f))
        shader.setFloatUniform("refractionStrength", (spec.refractionStrengthDp * density).coerceAtLeast(0f))
        shader.setFloatUniform("centerMagnify", spec.centerMagnify.coerceIn(0f, 0.06f))
        shader.setFloatUniform("chromaticAberration", (spec.chromaticAberrationDp * density).coerceAtLeast(0f))
        shader.setFloatUniform("superellipseExponent", spec.superellipseExponent.coerceIn(2f, 4.5f))

        shader.setFloatUniform("saturation", spec.saturationBoost.coerceIn(0.6f, 1.8f))
        shader.setFloatUniform("contrast", spec.contrastBoost.coerceIn(0.85f, 1.25f))
        shader.setFloatUniform("vibrancy", spec.vibrancy.coerceIn(0f, 0.6f))

        shader.setFloatUniform("lightDir", lightX, lightY)
        shader.setFloatUniform(
            "tintColor",
            android.graphics.Color.red(tintRgb) / 255f,
            android.graphics.Color.green(tintRgb) / 255f,
            android.graphics.Color.blue(tintRgb) / 255f,
            1f
        )
        shader.setFloatUniform("tintAlpha", spec.tintAlpha.coerceIn(0f, 1f))
        shader.setFloatUniform("rimIntensity", spec.rimIntensity.coerceIn(0f, 2f))
        shader.setFloatUniform("rimWidth", (spec.rimWidthDp * density).coerceAtLeast(0.85f))
        shader.setFloatUniform("specularIntensity", spec.specularIntensity.coerceIn(0f, 2f))
        shader.setFloatUniform("fresnelStrength", spec.fresnelStrength.coerceIn(0f, 2f))
        shader.setFloatUniform("edgeContrast", spec.edgeContrast.coerceIn(0f, 1f))
        shader.setFloatUniform("innerShadowStrength", spec.innerShadowStrength.coerceIn(0f, 1.5f))
    }
}
