package com.kyronix.swadhyaa.ui.theme

import android.graphics.Color

/**
 * Unified Design Tokens — Swadhyay (স্বাধ্যায়) Liquid Glass Editorial.
 *
 * Matches the right-side web preview & root DESIGN.md token-for-token:
 *   • Light canvas: warm sunlit ivory paper (#FAF8F3)
 *   • Elevated card: crisp white (#FFFFFF) with warm hairline (#E2DACB)
 *   • Sunken band: soft parchment (#F1ECE1)
 *   • Primary ink: deep archival charcoal (#1C1A16)
 *   • Body text: warm ink (#343028) & muted metadata (#635D52)
 *   • Primary accent: earthy terracotta-saffron (#B44C1E / hover #943C16)
 *   • Grounded status: forest ink (#1F6E4A), warning amber (#9A5B0C), error (#B42318)
 */
object AppColors {

    // ── Base tokens (Paper / Editorial Light) ────────────────────────────────
    var bg = Color.parseColor("#FAF8F3"); private set            // warm sunlit ivory paper canvas
    var ivory = Color.parseColor("#1C1A16"); private set         // deep archival charcoal ink
    var body = Color.parseColor("#343028"); private set          // readable prose ink
    var muted = Color.parseColor("#635D52"); private set         // warm muted secondary text (AA+)
    var mutedDim = Color.parseColor("#787166"); private set      // subtle caption text
    var vermilion = Color.parseColor("#B42318"); private set     // semantic error / destructive
    val black = Color.parseColor("#1C1A16")

    // ── Semantic Editorial Palette ───────────────────────────────────────────
    val primaryTerracotta = Color.parseColor("#B44C1E")
    val primaryTerracottaHover = Color.parseColor("#943C16")
    val groundedGreen = Color.parseColor("#1F6E4A")
    val warningAmber = Color.parseColor("#9A5B0C")
    val accentGold = Color.parseColor("#9A6B1A")
    val sunkenSurface = Color.parseColor("#F1ECE1")
    val hairlineBorder = Color.parseColor("#E2DACB")
    val strongBorder = Color.parseColor("#CFC4B0")

    // ── Accent-dependent tokens — recomputed by applyAccent() ────────────────
    var gold = Color.parseColor("#B44C1E"); private set          // primary terracotta-saffron accent
    var goldBright = Color.parseColor("#9A6B1A"); private set    // muted archival gold highlight
    var saffron = gold; private set

    // Crisp warm hairline border (zero cool-slate clash)
    var border = Color.parseColor("#E2DACB"); private set
    var accentGlow = Color.argb(38, 180, 76, 30); private set

    // Calm editorial card & restrained translucent glass chrome
    var glassFill = Color.argb(248, 255, 255, 255); private set         // crisp reading card (#FFFFFF)
    var glassFillStrong = Color.argb(214, 255, 253, 248); private set   // frosted sticky chrome
    var glassFillSoft = Color.argb(240, 241, 236, 225); private set     // sunken parchment (#F1ECE1)
    var glassRim = Color.parseColor("#CFC4B0"); private set
    var glassRimSoft = Color.parseColor("#E2DACB"); private set
    var glassSpecular = Color.argb(90, 255, 253, 248); private set
    var glassDivider = Color.parseColor("#E2DACB"); private set

    // Legacy surface aliases — clean editorial surfaces everywhere
    val surface: Int get() = glassFill
    val elevated: Int get() = glassFillStrong

    // ── Action palette mapped to cohesive Swadhyay editorial tokens ──────────
    val candySky = Color.parseColor("#B44C1E")        // primary terracotta-saffron
    val candyMint = Color.parseColor("#1F6E4A")       // grounded forest ink
    val candyLemon = Color.parseColor("#9A6B1A")      // archival gold
    val candyTomato = Color.parseColor("#B42318")     // vermilion error
    val candyLavender = Color.parseColor("#635D52")   // warm neutral muted
    val candyPeach = Color.parseColor("#943C16")      // deep terracotta hover

    // Subtle warm parchment light pools for GlassAmbientBackdrop (zero neon/blue/purple)
    var ambientOrbPrimary = Color.parseColor("#E8DDD0"); private set
    var ambientOrbSecondary = Color.parseColor("#EFE7DA"); private set
    var ambientOrbWarm = Color.parseColor("#E6D3C3"); private set

    fun applyAccent(accent: String) {
        when (accent) {
            "emerald" -> {
                gold = Color.parseColor("#1F6E4A")
                goldBright = Color.parseColor("#2A835B")
                border = Color.parseColor("#D5E1DA")
                accentGlow = Color.argb(36, 31, 110, 74)
                ambientOrbPrimary = Color.parseColor("#DFE8E2")
                ambientOrbSecondary = Color.parseColor("#EDE7DC")
                ambientOrbWarm = Color.parseColor("#E5DDD0")
            }
            "indigo", "sky" -> {
                // Kept warm archival terracotta instead of Apple blue to stay true to DESIGN.md
                gold = Color.parseColor("#943C16")
                goldBright = Color.parseColor("#B44C1E")
                border = Color.parseColor("#E2DACB")
                accentGlow = Color.argb(38, 180, 76, 30)
                ambientOrbPrimary = Color.parseColor("#E8DDD0")
                ambientOrbSecondary = Color.parseColor("#EFE7DA")
                ambientOrbWarm = Color.parseColor("#E6D3C3")
            }
            "violet" -> {
                // Mapped to calm archival charcoal ink
                gold = Color.parseColor("#343028")
                goldBright = Color.parseColor("#635D52")
                border = Color.parseColor("#DDD6C8")
                accentGlow = Color.argb(28, 52, 48, 40)
                ambientOrbPrimary = Color.parseColor("#E7E2D9")
                ambientOrbSecondary = Color.parseColor("#EFEAE0")
                ambientOrbWarm = Color.parseColor("#E2DBD0")
            }
            else -> { // "gold" / default — Swadhyay terracotta-saffron editorial accent
                gold = Color.parseColor("#B44C1E")
                goldBright = Color.parseColor("#9A6B1A")
                border = Color.parseColor("#E2DACB")
                accentGlow = Color.argb(38, 180, 76, 30)
                ambientOrbPrimary = Color.parseColor("#E8DDD0")
                ambientOrbSecondary = Color.parseColor("#EFE7DA")
                ambientOrbWarm = Color.parseColor("#E6D3C3")
            }
        }
        saffron = gold
    }
}
