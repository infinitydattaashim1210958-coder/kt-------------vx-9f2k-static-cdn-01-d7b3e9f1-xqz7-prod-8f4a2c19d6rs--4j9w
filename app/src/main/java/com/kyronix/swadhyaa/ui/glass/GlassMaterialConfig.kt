package com.kyronix.swadhyaa.ui.glass

import android.graphics.Color
import com.kyronix.swadhyaa.ui.theme.AppColors

/**
 * Centralized optical material parameters for all Liquid Glass surfaces.
 *
 * Calibrated INDEPENDENTLY for Light Mode and Dark Mode:
 * - Light Mode uses low tint opacity + mineral-slate Fresnel edge contour + inner bevel depth
 *   so glass never dissolves into #FAF8F3 / #FFFFFF backgrounds.
 * - Dark Mode uses low tint opacity (no muddy grey slabs!) + restrained cool-silver Fresnel
 *   highlights + internal thickness shading.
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
    val saturationBoost: Float = 1.24f,
    val contrastBoost: Float = 1.04f,
    val vibrancy: Float = 0.30f,
    val superellipseExponent: Float = 3.6f,
    val centerMagnify: Float = 0.025f,
    val fresnelStrength: Float = 0.85f,
    val edgeContrast: Float = 0.42f,
    val innerShadowStrength: Float = 0.65f
)

/** Distinct optical material roles so surfaces feel purposefully differentiated. */
enum class GlassRole {
    /** Floating top header bar & bottom navigation capsule (Clear + Meniscus Optics). */
    CHROME_BAR,
    /** Interactive library & dockyard glass cards (Soft Glass). */
    PRIMARY_CARD,
    /** Floating buttons, search capsules, chips (Crisp Control Glass). */
    CONTROL,
    /** Navigation drawer, menus, dialogs & sheets (Menu / Overlay Glass). */
    OVERLAY_SHEET,
    /** High-transparency floating controls over PDFs, images, or scripture canvases. */
    CLEAR_MEDIA,
    /** Calm secondary translucent surface for settings groups & panels (Soft Glass). */
    SOFT_GLASS
}

object GlassMaterialConfig {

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
                    clarity = 0.72f,
                    blurRadiusDp = 8.5f,
                    tintAlpha = 0.22f,
                    refractionStrengthDp = 15.5f,
                    bezelWidthDp = 24f,
                    chromaticAberrationDp = 1.45f,
                    rimWidthDp = 1.3f,
                    rimIntensity = 1.10f,
                    specularIntensity = 1.08f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.26f,
                    contrastBoost = 1.05f,
                    vibrancy = 0.34f,
                    superellipseExponent = 3.6f,
                    centerMagnify = 0.026f,
                    fresnelStrength = 0.92f,
                    edgeContrast = 0.32f,
                    innerShadowStrength = 0.72f
                )
            } else {
                GlassMaterialSpec(
                    clarity = 0.74f,
                    blurRadiusDp = 7.5f,
                    tintAlpha = 0.24f,
                    refractionStrengthDp = 14.5f,
                    bezelWidthDp = 24f,
                    chromaticAberrationDp = 1.25f,
                    rimWidthDp = 1.3f,
                    rimIntensity = 1.05f,
                    specularIntensity = 1.05f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.24f,
                    contrastBoost = 1.05f,
                    vibrancy = 0.32f,
                    superellipseExponent = 3.6f,
                    centerMagnify = 0.024f,
                    fresnelStrength = 0.88f,
                    edgeContrast = 0.56f,
                    innerShadowStrength = 0.78f
                )
            }

            GlassPreset.CRYSTAL -> if (isDark) {
                GlassMaterialSpec(
                    clarity = 0.90f,
                    blurRadiusDp = 3.5f,
                    tintAlpha = 0.14f,
                    refractionStrengthDp = 20.0f,
                    bezelWidthDp = 28f,
                    chromaticAberrationDp = 1.95f,
                    rimWidthDp = 1.45f,
                    rimIntensity = 1.30f,
                    specularIntensity = 1.28f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.32f,
                    contrastBoost = 1.06f,
                    vibrancy = 0.40f,
                    superellipseExponent = 3.8f,
                    centerMagnify = 0.036f,
                    fresnelStrength = 1.08f,
                    edgeContrast = 0.38f,
                    innerShadowStrength = 0.82f
                )
            } else {
                GlassMaterialSpec(
                    clarity = 0.92f,
                    blurRadiusDp = 3.0f,
                    tintAlpha = 0.15f,
                    refractionStrengthDp = 18.5f,
                    bezelWidthDp = 28f,
                    chromaticAberrationDp = 1.70f,
                    rimWidthDp = 1.45f,
                    rimIntensity = 1.22f,
                    specularIntensity = 1.24f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.30f,
                    contrastBoost = 1.06f,
                    vibrancy = 0.38f,
                    superellipseExponent = 3.8f,
                    centerMagnify = 0.034f,
                    fresnelStrength = 1.04f,
                    edgeContrast = 0.66f,
                    innerShadowStrength = 0.86f
                )
            }

            GlassPreset.FROSTED -> if (isDark) {
                GlassMaterialSpec(
                    clarity = 0.42f,
                    blurRadiusDp = 16.5f,
                    tintAlpha = 0.38f,
                    refractionStrengthDp = 8.0f,
                    bezelWidthDp = 20f,
                    chromaticAberrationDp = 0.55f,
                    rimWidthDp = 1.2f,
                    rimIntensity = 0.88f,
                    specularIntensity = 0.82f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.16f,
                    contrastBoost = 1.03f,
                    vibrancy = 0.22f,
                    superellipseExponent = 3.3f,
                    centerMagnify = 0.012f,
                    fresnelStrength = 0.72f,
                    edgeContrast = 0.28f,
                    innerShadowStrength = 0.58f
                )
            } else {
                GlassMaterialSpec(
                    clarity = 0.44f,
                    blurRadiusDp = 15.0f,
                    tintAlpha = 0.42f,
                    refractionStrengthDp = 7.5f,
                    bezelWidthDp = 20f,
                    chromaticAberrationDp = 0.45f,
                    rimWidthDp = 1.2f,
                    rimIntensity = 0.88f,
                    specularIntensity = 0.82f,
                    cornerRadiusDp = cornerRadiusDp,
                    reducedEffects = false,
                    saturationBoost = 1.16f,
                    contrastBoost = 1.03f,
                    vibrancy = 0.20f,
                    superellipseExponent = 3.3f,
                    centerMagnify = 0.010f,
                    fresnelStrength = 0.72f,
                    edgeContrast = 0.48f,
                    innerShadowStrength = 0.62f
                )
            }

            GlassPreset.LITE -> GlassMaterialSpec(
                clarity = 0.35f,
                blurRadiusDp = 0f,
                tintAlpha = if (isDark) 0.74f else 0.78f,
                refractionStrengthDp = 0f,
                bezelWidthDp = 0f,
                chromaticAberrationDp = 0f,
                rimWidthDp = 1.15f,
                rimIntensity = 0.60f,
                specularIntensity = 0.45f,
                cornerRadiusDp = cornerRadiusDp,
                reducedEffects = true,
                saturationBoost = 1.0f,
                contrastBoost = 1.0f,
                vibrancy = 0.0f,
                superellipseExponent = 2.0f,
                centerMagnify = 0f,
                fresnelStrength = 0.4f,
                edgeContrast = if (isDark) 0.28f else 0.45f,
                innerShadowStrength = 0.35f
            )
        }

        if (base.reducedEffects) return base

        return when (role) {
            GlassRole.CHROME_BAR -> base
            GlassRole.CONTROL -> base.copy(
                blurRadiusDp = (base.blurRadiusDp * 0.78f).coerceAtLeast(2.5f),
                refractionStrengthDp = (base.refractionStrengthDp * 1.15f).coerceAtMost(22f),
                bezelWidthDp = base.bezelWidthDp * 0.82f,
                centerMagnify = (base.centerMagnify * 1.18f).coerceAtMost(0.05f),
                chromaticAberrationDp = base.chromaticAberrationDp * 0.85f
            )
            GlassRole.PRIMARY_CARD -> base.copy(
                blurRadiusDp = (base.blurRadiusDp * 1.25f).coerceAtMost(18f),
                tintAlpha = (base.tintAlpha + 0.10f).coerceAtMost(0.48f),
                refractionStrengthDp = base.refractionStrengthDp * 0.65f,
                chromaticAberrationDp = base.chromaticAberrationDp * 0.50f,
                specularIntensity = base.specularIntensity * 0.78f,
                centerMagnify = base.centerMagnify * 0.45f
            )
            GlassRole.SOFT_GLASS -> base.copy(
                blurRadiusDp = (base.blurRadiusDp * 1.4f).coerceAtMost(20f),
                tintAlpha = (base.tintAlpha + 0.12f).coerceAtMost(0.50f),
                refractionStrengthDp = base.refractionStrengthDp * 0.55f,
                chromaticAberrationDp = base.chromaticAberrationDp * 0.40f,
                specularIntensity = base.specularIntensity * 0.70f,
                centerMagnify = 0f
            )
            GlassRole.OVERLAY_SHEET -> base.copy(
                blurRadiusDp = (base.blurRadiusDp * 1.55f).coerceAtMost(20f),
                tintAlpha = (base.tintAlpha + 0.14f).coerceAtMost(0.46f),
                refractionStrengthDp = base.refractionStrengthDp * 0.82f,
                chromaticAberrationDp = base.chromaticAberrationDp * 0.65f,
                edgeContrast = (base.edgeContrast * 1.08f).coerceAtMost(0.75f)
            )
            GlassRole.CLEAR_MEDIA -> base.copy(
                clarity = (base.clarity + 0.12f).coerceAtMost(0.95f),
                blurRadiusDp = (base.blurRadiusDp * 0.62f).coerceIn(2.5f, 10f),
                tintAlpha = (base.tintAlpha - 0.06f).coerceAtLeast(0.12f),
                refractionStrengthDp = (base.refractionStrengthDp * 1.12f).coerceAtMost(21f),
                chromaticAberrationDp = base.chromaticAberrationDp * 0.75f,
                rimIntensity = (base.rimIntensity * 1.10f).coerceAtMost(1.38f),
                edgeContrast = (base.edgeContrast * 1.15f).coerceAtMost(0.78f)
            )
        }
    }

    /** Subtle mineral-ivory tint in Light Mode (never flat pure white!); deep cool-obsidian in Dark Mode. */
    fun adaptiveTintColor(
        role: GlassRole = GlassRole.CHROME_BAR,
        isDark: Boolean = AppColors.isDark
    ): Int = if (isDark) {
        when (role) {
            GlassRole.OVERLAY_SHEET -> Color.rgb(16, 18, 24)
            GlassRole.PRIMARY_CARD, GlassRole.SOFT_GLASS -> Color.rgb(20, 22, 28)
            GlassRole.CLEAR_MEDIA -> Color.rgb(14, 16, 22)
            else -> Color.rgb(22, 25, 32)
        }
    } else {
        when (role) {
            GlassRole.OVERLAY_SHEET -> Color.rgb(245, 244, 240)
            GlassRole.PRIMARY_CARD, GlassRole.SOFT_GLASS -> Color.rgb(248, 247, 243)
            GlassRole.CLEAR_MEDIA -> Color.rgb(244, 245, 247)
            else -> Color.rgb(246, 246, 244)
        }
    }

    fun defaultCornerRadius(role: GlassRole): Float = when (role) {
        GlassRole.CHROME_BAR -> 24f
        GlassRole.PRIMARY_CARD -> 20f
        GlassRole.SOFT_GLASS -> 18f
        GlassRole.CONTROL -> 18f
        GlassRole.OVERLAY_SHEET -> 26f
        GlassRole.CLEAR_MEDIA -> 22f
    }

    /** Extra sampling margin (px) around a glass view so refraction/blur/chroma never clip edges. */
    fun samplingMarginPx(spec: GlassMaterialSpec, density: Float): Int {
        if (spec.reducedEffects) return 0
        val marginDp = spec.refractionStrengthDp + spec.chromaticAberrationDp + (spec.blurRadiusDp * 0.9f) + 8f
        return (marginDp * density).toInt().coerceIn(10, 176)
    }
}
