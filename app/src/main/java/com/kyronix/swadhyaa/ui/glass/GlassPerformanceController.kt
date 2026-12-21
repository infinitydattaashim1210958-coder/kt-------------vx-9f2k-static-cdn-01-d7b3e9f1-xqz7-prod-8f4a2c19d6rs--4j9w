package com.kyronix.swadhyaa.ui.glass

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Runtime rendering tier determined by user opt-in toggle, Android API level,
 * hardware acceleration, Power Saver state, and selected preset.
 */
enum class GlassTier(val shortLabel: String, val detailLabel: String) {
    /** User toggle is OFF — exact classic lightweight drawable UI, zero GPU shader/sensor overhead. */
    OFF_CLASSIC(
        shortLabel = "Classic (Off)",
        detailLabel = "Original lightweight UI — zero shader or sensor overhead"
    ),
    /** API 33+ hardware-accelerated AGSL RuntimeShader + real RenderNode backdrop refraction. */
    API_33_AGSL(
        shortLabel = "AGSL Optical (API 33+)",
        detailLabel = "Full curved refraction, backdrop blur & subtle chromatic dispersion"
    ),
    /** API 31–32 hardware RenderEffect Gaussian blur + rounded clipping + adaptive tint. */
    API_31_BLUR(
        shortLabel = "GPU Blur (API 31–32)",
        detailLabel = "Hardware backdrop blur & specular edge highlights (AGSL requires Android 13+)"
    ),
    /** API 24–30 lightweight layered translucent material (no RenderEffect/RuntimeShader). */
    API_24_LAYERED(
        shortLabel = "Lightweight Glass (API 24–30)",
        detailLabel = "Translucent layered sheen without GPU blur for older Android versions"
    ),
    /** Active when Ultra Lite preset or Power Saver mode is enabled. */
    ULTRA_LITE(
        shortLabel = "Ultra Lite (Reduced Effects)",
        detailLabel = "Low-cost translucent glass — shaders, blur & tilt lighting paused"
    )
}

object GlassPerformanceController {

    fun isPowerSaveMode(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isPowerSaveMode == true
    }

    /** Respects system "Remove animations" / animator duration scale == 0. */
    fun isReducedMotion(context: Context): Boolean {
        if (isPowerSaveMode(context)) return true
        return runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale <= 0.01f
        }.getOrDefault(false)
    }

    /** Hardware tier the device itself can support when Liquid Glass is enabled. */
    fun deviceCapabilityTier(): GlassTier = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GlassTier.API_33_AGSL
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> GlassTier.API_31_BLUR
        else -> GlassTier.API_24_LAYERED
    }

    /**
     * Resolves the active rendering tier for a view.
     * Strictly returns [GlassTier.OFF_CLASSIC] when the user has not opted in.
     */
    fun resolveTier(context: Context, hardwareAccelerated: Boolean = true): GlassTier {
        if (!ArtefactGlassSettings.liquidGlassEnabled) return GlassTier.OFF_CLASSIC
        if (!hardwareAccelerated) return GlassTier.API_24_LAYERED
        if (ArtefactGlassSettings.glassPreset == GlassPreset.LITE || isPowerSaveMode(context)) {
            return GlassTier.ULTRA_LITE
        }
        return deviceCapabilityTier()
    }

    fun shouldUseOpticalBackdrop(context: Context, hardwareAccelerated: Boolean = true): Boolean {
        val tier = resolveTier(context, hardwareAccelerated)
        return tier == GlassTier.API_33_AGSL || tier == GlassTier.API_31_BLUR
    }
}
