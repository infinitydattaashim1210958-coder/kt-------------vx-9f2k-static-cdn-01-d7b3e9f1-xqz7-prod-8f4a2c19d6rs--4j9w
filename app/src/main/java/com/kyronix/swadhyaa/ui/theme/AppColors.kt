package com.kyronix.swadhyaa.ui.theme

import android.graphics.Color

/**
 * Unified Design Tokens — Swadhyay illuminated dark manuscript × Artefact Liquid Glass.
 *
 * Preserves every existing token (`bg`, `ivory`, `muted`, `mutedDim`, `vermilion`,
 * `black`, `gold`, `goldBright`, `saffron`, `border`, `surface`, `elevated`)
 * and adds Artefact-inspired Liquid Glass surfaces + Candy action hues so every
 * screen, floating dock, reader, and tool shares a coherent translucent aesthetic.
 */
object AppColors {

    // ── Base tokens ──────────────────────────────────────────────────────────
    var bg = Color.parseColor("#08090E"); private set            // deep obsidian glass void
    var ivory = Color.parseColor("#F2ECE0"); private set         // high-contrast parchment ink
    var muted = Color.parseColor("#9DA4B4"); private set         // cool frosted secondary text
    var mutedDim = Color.parseColor("#676E7F"); private set      // subtle metadata text
    var vermilion = Color.parseColor("#F27970"); private set     // destructive / tomato tint
    val black = Color.BLACK

    // ── Accent-dependent tokens — recomputed by applyAccent() ────────────────
    var gold = Color.parseColor("#E0B15A"); private set          // primary accent
    var goldBright = Color.parseColor("#F6CE7E"); private set    // bright accent highlight
    var saffron = gold; private set

    // Luminous glass border rim
    var border = Color.argb(66, 255, 245, 224); private set
    var accentGlow = Color.argb(85, 224, 177, 90); private set

    // Translucent frosted glass layers
    var glassFill = Color.argb(122, 24, 27, 38); private set
    var glassFillStrong = Color.argb(176, 20, 23, 33); private set
    var glassFillSoft = Color.argb(72, 255, 255, 255); private set
    var glassRim = Color.argb(74, 255, 255, 255); private set
    var glassRimSoft = Color.argb(38, 255, 255, 255); private set
    var glassSpecular = Color.argb(54, 255, 255, 255); private set
    var glassDivider = Color.argb(32, 255, 255, 255); private set

    // Legacy surface aliases — translucent to act as glass everywhere
    val surface: Int get() = glassFill
    val elevated: Int get() = glassFillStrong

    // ── Artefact Candy action palette (harmonized for dark glass) ────────────
    val candySky = Color.parseColor("#64B5F6")
    val candyMint = Color.parseColor("#5CD6A8")
    val candyLemon = Color.parseColor("#F6D46B")
    val candyTomato = Color.parseColor("#F27970")
    val candyLavender = Color.parseColor("#B392F0")
    val candyPeach = Color.parseColor("#F5A67A")

    // Ambient orb colors for GlassAmbientBackdrop (updated by applyAccent)
    var ambientOrbPrimary = Color.parseColor("#7A5AF8"); private set
    var ambientOrbSecondary = Color.parseColor("#2A7BB8"); private set
    var ambientOrbWarm = Color.parseColor("#D4A24C"); private set

    fun applyAccent(accent: String) {
        when (accent) {
            "emerald" -> {
                gold = Color.parseColor("#56C596")
                goldBright = Color.parseColor("#88E5BC")
                border = Color.argb(80, 136, 229, 188)
                accentGlow = Color.argb(85, 86, 197, 150)
                ambientOrbPrimary = Color.parseColor("#1D8F6B")
                ambientOrbSecondary = Color.parseColor("#2868A8")
                ambientOrbWarm = Color.parseColor("#56C596")
            }
            "indigo" -> {
                gold = Color.parseColor("#7B9CFF")
                goldBright = Color.parseColor("#ADC2FF")
                border = Color.argb(80, 173, 194, 255)
                accentGlow = Color.argb(85, 123, 156, 255)
                ambientOrbPrimary = Color.parseColor("#4B5CE0")
                ambientOrbSecondary = Color.parseColor("#7A44B8")
                ambientOrbWarm = Color.parseColor("#5CA8E6")
            }
            "violet" -> {
                gold = Color.parseColor("#B589F5")
                goldBright = Color.parseColor("#D6BBFF")
                border = Color.argb(82, 214, 187, 255)
                accentGlow = Color.argb(88, 181, 137, 245)
                ambientOrbPrimary = Color.parseColor("#7B3FC4")
                ambientOrbSecondary = Color.parseColor("#B83C7A")
                ambientOrbWarm = Color.parseColor("#6B72E8")
            }
            else -> { // "gold" default
                gold = Color.parseColor("#E0B15A")
                goldBright = Color.parseColor("#F6CE7E")
                border = Color.argb(72, 255, 245, 224)
                accentGlow = Color.argb(82, 224, 177, 90)
                ambientOrbPrimary = Color.parseColor("#5E3EA8")
                ambientOrbSecondary = Color.parseColor("#1E5F8A")
                ambientOrbWarm = Color.parseColor("#C89238")
            }
        }
        saffron = gold
    }
}
