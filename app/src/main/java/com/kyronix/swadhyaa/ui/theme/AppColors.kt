package com.kyronix.swadhyaa.ui.theme

import android.graphics.Color

/**
 * Unified Design Tokens — Pure White Artefact Liquid Glass.
 *
 * Preserves every existing token (`bg`, `ivory`, `muted`, `mutedDim`, `vermilion`,
 * `black`, `gold`, `goldBright`, `saffron`, `border`, `surface`, `elevated`)
 * mapped to a luminous ice-white canvas, deep charcoal ink, frosted translucent
 * white glass surfaces, and crisp Apple/Artefact accents (zero dark/purple tones).
 */
object AppColors {

    // ── Base tokens ──────────────────────────────────────────────────────────
    var bg = Color.parseColor("#F5F7FB"); private set            // luminous pearl-white canvas
    var ivory = Color.parseColor("#111827"); private set         // deep crisp charcoal ink
    var muted = Color.parseColor("#526071"); private set         // balanced slate secondary text
    var mutedDim = Color.parseColor("#7A8699"); private set      // subtle metadata text
    var vermilion = Color.parseColor("#D93E46"); private set     // destructive / coral accent
    val black = Color.BLACK

    // ── Accent-dependent tokens — recomputed by applyAccent() ────────────────
    var gold = Color.parseColor("#B8760A"); private set          // refined warm amber accent (AA legible on white & with black ink)
    var goldBright = Color.parseColor("#D69624"); private set    // warm honey highlight
    var saffron = gold; private set

    // Crisp hairline glass border rim (subtle cool-slate edge against white canvas)
    var border = Color.argb(30, 15, 23, 42); private set
    var accentGlow = Color.argb(52, 10, 132, 255); private set

    // Luminous translucent frosted WHITE glass layers
    var glassFill = Color.argb(202, 255, 255, 255); private set
    var glassFillStrong = Color.argb(232, 255, 255, 255); private set
    var glassFillSoft = Color.argb(148, 255, 255, 255); private set
    var glassRim = Color.argb(235, 255, 255, 255); private set
    var glassRimSoft = Color.argb(22, 15, 23, 42); private set
    var glassSpecular = Color.argb(180, 255, 255, 255); private set
    var glassDivider = Color.argb(20, 15, 23, 42); private set

    // Legacy surface aliases — frosted white glass everywhere
    val surface: Int get() = glassFill
    val elevated: Int get() = glassFillStrong

    // ── Artefact Candy action palette (crisp on white glass) ─────────────────
    val candySky = Color.parseColor("#0A84FF")
    val candyMint = Color.parseColor("#0D9488")
    val candyLemon = Color.parseColor("#F5B749")
    val candyTomato = Color.parseColor("#E5484D")
    val candyLavender = Color.parseColor("#475569")   // cool slate instead of purple
    val candyPeach = Color.parseColor("#D97706")

    // Soft airy ambient orb colors for GlassAmbientBackdrop (zero purple!)
    var ambientOrbPrimary = Color.parseColor("#0A84FF"); private set
    var ambientOrbSecondary = Color.parseColor("#0D9488"); private set
    var ambientOrbWarm = Color.parseColor("#F5B749"); private set

    fun applyAccent(accent: String) {
        when (accent) {
            "emerald" -> {
                gold = Color.parseColor("#0D9488")
                goldBright = Color.parseColor("#14B8A6")
                border = Color.argb(46, 13, 148, 136)
                accentGlow = Color.argb(48, 13, 148, 136)
                ambientOrbPrimary = Color.parseColor("#14B8A6")
                ambientOrbSecondary = Color.parseColor("#38BDF8")
                ambientOrbWarm = Color.parseColor("#34D399")
            }
            "indigo", "sky" -> {
                gold = Color.parseColor("#0070E0")
                goldBright = Color.parseColor("#0A84FF")
                border = Color.argb(46, 10, 132, 255)
                accentGlow = Color.argb(48, 10, 132, 255)
                ambientOrbPrimary = Color.parseColor("#0A84FF")
                ambientOrbSecondary = Color.parseColor("#38BDF8")
                ambientOrbWarm = Color.parseColor("#0D9488")
            }
            "violet" -> {
                // Mapped to crisp Artefact Slate-Blue instead of purple
                gold = Color.parseColor("#334155")
                goldBright = Color.parseColor("#475569")
                border = Color.argb(40, 15, 23, 42)
                accentGlow = Color.argb(38, 100, 116, 139)
                ambientOrbPrimary = Color.parseColor("#94A3B8")
                ambientOrbSecondary = Color.parseColor("#38BDF8")
                ambientOrbWarm = Color.parseColor("#CBD5E1")
            }
            else -> { // "gold" default — bright warm amber on pure white glass
                gold = Color.parseColor("#B8760A")
                goldBright = Color.parseColor("#D69624")
                border = Color.argb(34, 15, 23, 42)
                accentGlow = Color.argb(46, 245, 183, 73)
                ambientOrbPrimary = Color.parseColor("#0A84FF")
                ambientOrbSecondary = Color.parseColor("#0D9488")
                ambientOrbWarm = Color.parseColor("#F5B749")
            }
        }
        saffron = gold
    }
}
