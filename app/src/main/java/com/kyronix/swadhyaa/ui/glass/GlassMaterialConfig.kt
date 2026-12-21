package com.kyronix.swadhyaa.ui.glass

import android.graphics.Color
import com.kyronix.swadhyaa.ui.theme.AppColors

/**
 * Centralized optical material parameters for all Liquid Glass surfaces.
 * Synced with `/docs/ui-ux/swadhyay-design-tokens.json` so Web and Android
 * share identical clarity, refraction, bezel curvature, color vibrancy, and rim physics.
 */
data class GlassMaterialSpec(
    val clarity: Float,
    val blurRadiusDp: Float,
    val tintAlpha: Float,
    val refractionStrengthDp: Float,
    val bezelWidthDp: Float,
    val chromaticAberrationDp: Float,
    val rimWidthDp: Float,
    val rimIntensity: Float,
    val specularIntensity: Float,
    val cornerRadiusDp: Float,
    val reducedEffects: Boolean,
    val saturationBoost: Float = 1.18f,
    val contrastBoost: Float = 1.03f,
    val vibrancy: Float = 0.24f,
    val superellipseExponent: Float = 3.4f
)

/** Role-based glass tuning so toolbars, docks, cards, PDF controls, and sheets stay legible. */
enum class GlassRole {
    /** Floating top header bar & bottom navigation capsule. */
    CHROME_BAR,
    /** Primary interactive glass cards & quick-access panels. */
    PRIMARY_CARD,
    /** Floating search pill, chips, buttons, and icon controls. */
    CONTROL,
    /** Elevated sheets, drawers, and modal overlays. */
    OVERLAY_SHEET,
    /** High-transparency floating controls over PDFs, images, or rich reading canvases. */
    CLEAR_MEDIA
}

object GlassMaterialConfig {

    /**
     * Builds a concrete [GlassMaterialSpec] for the active [preset], [role], and theme mode.
     * Preserves Swadhyay's warm editorial Light mode and obsidian Dark mode identity.
     */
    fun resolve(
        preset: GlassPreset,
        role: GlassRole = GlassRole.CHROME_BAR,
        isDark: Boolean = AppColors.isDark,
        cornerRadiusDp: Float = defaultCornerRadius(role),
        powerSaveActive: Boolean = false
    ): GlassMaterialSpec {
        val base = when (if (powerSaveActive) GlassPreset.LITE else preset) {
            GlassPreset.DEFAULT -> if (isDark) {
                GlassMaterialSpec(
                    clarity = 0.56f,
                    blurRadiusDp = 16f,
                    tintAlpha = 0.54f,
                    refractionStrengthDp = 8.5f,
                    bezelWidthDp = 22f,
                    chromaticAberrationDp = 1.0f,
                    rimWidthDp = 1.2f,
                    rimIntensity = 0.85f,
                    specularIntensity = 0.85f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.18f,
                    contrastBoost = 1.03f,
                    vibrancy = 0.24f,
                    superellipseExponent = 3.4f
                )
            } else {
                GlassMaterialSpec(
                    clarity = 0.58f,
                    blurRadiusDp = 14f,
                    tintAlpha = 0.62f,
                    refractionStrengthDp = 7.5f,
                    bezelWidthDp = 22f,
                    chromaticAberrationDp = 0.85f,
                    rimWidthDp = 1.2f,
                    rimIntensity = 0.92f,
                    specularIntensity = 0.90f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.18f,
                    contrastBoost = 1.03f,
                    vibrancy = 0.24f,
                    superellipseExponent = 3.4f
                )
            }

            GlassPreset.CRYSTAL -> if (isDark) {
                GlassMaterialSpec(
                    clarity = 0.82f,
                    blurRadiusDp = 8f,
                    tintAlpha = 0.34f,
                    refractionStrengthDp = 12.5f,
                    bezelWidthDp = 26f,
                    chromaticAberrationDp = 1.55f,
                    rimWidthDp = 1.35f,
                    rimIntensity = 1.15f,
                    specularIntensity = 1.15f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.28f,
                    contrastBoost = 1.05f,
                    vibrancy = 0.34f,
                    superellipseExponent = 3.6f
                )
            } else {
                GlassMaterialSpec(
                    clarity = 0.84f,
                    blurRadiusDp = 7f,
                    tintAlpha = 0.42f,
                    refractionStrengthDp = 11.5f,
                    bezelWidthDp = 26f,
                    chromaticAberrationDp = 1.35f,
                    rimWidthDp = 1.35f,
                    rimIntensity = 1.18f,
                    specularIntensity = 1.15f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.28f,
                    contrastBoost = 1.05f,
                    vibrancy = 0.34f,
                    superellipseExponent = 3.6f
                )
            }

            GlassPreset.FROSTED -> if (isDark) {
                GlassMaterialSpec(
                    clarity = 0.28f,
                    blurRadiusDp = 24f,
                    tintAlpha = 0.68f,
                    refractionStrengthDp = 4.5f,
                    bezelWidthDp = 18f,
                    chromaticAberrationDp = 0.35f,
                    rimWidthDp = 1.15f,
                    rimIntensity = 0.72f,
                    specularIntensity = 0.65f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.12f,
                    contrastBoost = 1.02f,
                    vibrancy = 0.16f,
                    superellipseExponent = 3.2f
                )
            } else {
                GlassMaterialSpec(
                    clarity = 0.30f,
                    blurRadiusDp = 22f,
                    tintAlpha = 0.74f,
                    refractionStrengthDp = 4.0f,
                    bezelWidthDp = 18f,
                    chromaticAberrationDp = 0.30f,
                    rimWidthDp = 1.15f,
                    rimIntensity = 0.78f,
                    specularIntensity = 0.72f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.12f,
                    contrastBoost = 1.02f,
                    vibrancy = 0.16f,
                    superellipseExponent = 3.2f
                )
            }

            GlassPreset.LITE -> GlassMaterialSpec(
                clarity = 0.35f,
                blurRadiusDp = 0f,
                tintAlpha = if (isDark) 0.84f else 0.88f,
                refractionStrengthDp = 0f,
                bezelWidthDp = 0f,
                chromaticAberrationDp = 0f,
                rimWidthDp = 1.0f,
                rimIntensity = 0.50f,
                specularIntensity = 0.35f,
                cornerRadiusDp = cornerRadiusDp,
                reducedEffects = true,
                saturationBoost = 1.0f,
                contrastBoost = 1.0f,
                vibrancy = 0.0f,
                superellipseExponent = 2.0f
            )
        }

        return when (role) {
            GlassRole.CHROME_BAR -> base
            GlassRole.CONTROL -> base.copy(
                refractionStrengthDp = base.refractionStrengthDp * 0.8f,
                bezelWidthDp = base.bezelWidthDp * 0.75f,
                chromaticAberrationDp = base.chromaticAberrationDp * 0.7f
            )
            GlassRole.PRIMARY_CARD -> base.copy(
                blurRadiusDp = base.blurRadiusDp * 0.85f,
                tintAlpha = (base.tintAlpha + 0.08f).coerceAtMost(0.88f),
                refractionStrengthDp = base.refractionStrengthDp * 0.55f,
                chromaticAberrationDp = base.chromaticAberrationDp * 0.45f,
                specularIntensity = base.specularIntensity * 0.72f
            )
            GlassRole.OVERLAY_SHEET -> base.copy(
                blurRadiusDp = (base.blurRadiusDp * 1.15f).coerceAtMost(28f),
                tintAlpha = (base.tintAlpha + 0.14f).coerceAtMost(0.92f),
                refractionStrengthDp = base.refractionStrengthDp * 0.7f,
                chromaticAberrationDp = base.chromaticAberrationDp * 0.5f
            )
            GlassRole.CLEAR_MEDIA -> if (base.reducedEffects) {
                base.copy(tintAlpha = if (isDark) 0.82f else 0.86f)
            } else {
                base.copy(
                    clarity = (base.clarity + 0.16f).coerceAtMost(0.90f),
                    blurRadiusDp = (base.blurRadiusDp * 0.68f).coerceIn(6f, 16f),
                    tintAlpha = (base.tintAlpha - 0.14f).coerceAtLeast(0.32f),
                    refractionStrengthDp = (base.refractionStrengthDp * 1.05f).coerceAtMost(13f),
                    chromaticAberrationDp = base.chromaticAberrationDp * 0.65f,
                    rimIntensity = (base.rimIntensity * 1.08f).coerceAtMost(1.25f)
                )
            }
        }
    }

    /** Warm editorial ivory glass in light mode; obsidian charcoal glass in dark mode. */
    fun adaptiveTintColor(
        role: GlassRole = GlassRole.CHROME_BAR,
        isDark: Boolean = AppColors.isDark
    ): Int = if (isDark) {
        when (role) {
            GlassRole.OVERLAY_SHEET -> Color.rgb(18, 18, 22)
            GlassRole.PRIMARY_CARD -> Color.rgb(24, 24, 28)
            GlassRole.CLEAR_MEDIA -> Color.rgb(20, 20, 26)
            else -> Color.rgb(28, 28, 33)
        }
    } else {
        when (role) {
            GlassRole.OVERLAY_SHEET -> Color.rgb(252, 250, 245)
            GlassRole.PRIMARY_CARD -> Color.rgb(255, 254, 251)
            GlassRole.CLEAR_MEDIA -> Color.rgb(255, 252, 246)
            else -> Color.rgb(255, 253, 248)
        }
    }

    fun defaultCornerRadius(role: GlassRole): Float = when (role) {
        GlassRole.CHROME_BAR -> 24f
        GlassRole.PRIMARY_CARD -> 20f
        GlassRole.CONTROL -> 16f
        GlassRole.OVERLAY_SHEET -> 26f
        GlassRole.CLEAR_MEDIA -> 22f
    }

    /** Extra sampling margin (px) around a glass view so refraction/blur/chroma never clip edges. */
    fun samplingMarginPx(spec: GlassMaterialSpec, density: Float): Int {
        if (spec.reducedEffects) return 0
        val marginDp = spec.refractionStrengthDp + spec.chromaticAberrationDp + (spec.blurRadiusDp * 0.8f) + 6f
        return (marginDp * density).toInt().coerceIn(8, 160)
    }
}
