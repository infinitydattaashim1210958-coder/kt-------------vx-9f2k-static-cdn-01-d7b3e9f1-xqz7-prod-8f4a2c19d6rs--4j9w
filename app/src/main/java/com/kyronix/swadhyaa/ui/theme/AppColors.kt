package com.kyronix.swadhyaa.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/**
 * Unified Design Tokens — Swadhyay (স্বাধ্যায়) Liquid Glass Editorial.
 *
 * Dark mode rule: turns ONLY white/light surfaces to deep black/charcoal and dark ink to
 * crisp light ink — every accent hue, badge tint, and layout proportion stays identical.
 */
object AppColors {

    @Volatile
    var isDark: Boolean = false
        private set

    // ── Base surface & ink tokens (recomputed by applyTheme) ─────────────────
    var bg = Color.parseColor("#FAF8F3"); private set            // canvas (#FAF8F3 light | #000000 dark)
    var ivory = Color.parseColor("#1C1A16"); private set         // primary ink (#1C1A16 light | #F5F5F7 dark)
    var body = Color.parseColor("#343028"); private set          // readable prose ink
    var muted = Color.parseColor("#635D52"); private set         // secondary text
    var mutedDim = Color.parseColor("#787166"); private set      // subtle caption text
    var vermilion = Color.parseColor("#B42318"); private set     // semantic error / destructive
    val black = Color.parseColor("#1C1A16")

    // ── Semantic Editorial Palette (constant across light & dark) ────────────
    val primaryTerracotta = Color.parseColor("#B44C1E")
    val primaryTerracottaHover = Color.parseColor("#943C16")
    val groundedGreen = Color.parseColor("#1F6E4A")
    val warningAmber = Color.parseColor("#9A5B0C")
    val accentGold = Color.parseColor("#9A6B1A")

    // ── Neutral surface & border tokens (flipped in dark mode) ───────────────
    var sunkenSurface = Color.parseColor("#F1ECE1"); private set
    var hairlineBorder = Color.parseColor("#E2DACB"); private set
    var strongBorder = Color.parseColor("#CFC4B0"); private set

    // ── Accent-dependent tokens — recomputed by applyAccent() ────────────────
    private var currentAccent: String = "gold"
    var gold = Color.parseColor("#B44C1E"); private set
    var goldBright = Color.parseColor("#9A6B1A"); private set
    var saffron = gold; private set

    var border = Color.parseColor("#E2DACB"); private set
    var accentGlow = Color.argb(38, 180, 76, 30); private set

    // Calm editorial card & translucent Liquid Glass chrome
    var glassFill = Color.argb(242, 255, 255, 255); private set
    var glassFillStrong = Color.argb(208, 255, 253, 248); private set
    var glassFillSoft = Color.argb(232, 241, 236, 225); private set
    var glassRim = Color.parseColor("#CFC4B0"); private set
    var glassRimSoft = Color.parseColor("#E2DACB"); private set
    var glassSpecular = Color.argb(115, 255, 255, 255); private set
    var glassDivider = Color.parseColor("#E2DACB"); private set

    val surface: Int get() = glassFill
    val elevated: Int get() = glassFillStrong

    // ── Action palette (preserved identically in Light & Dark) ───────────────
    val candySky = Color.parseColor("#B44C1E")
    val candyMint = Color.parseColor("#1F6E4A")
    val candyLemon = Color.parseColor("#9A6B1A")
    val candyTomato = Color.parseColor("#B42318")
    val candyLavender = Color.parseColor("#635D52")
    val candyPeach = Color.parseColor("#943C16")

    // Ambient backdrop light pools
    var ambientOrbPrimary = Color.parseColor("#E8DDD0"); private set
    var ambientOrbSecondary = Color.parseColor("#EFE7DA"); private set
    var ambientOrbWarm = Color.parseColor("#E6D3C3"); private set

    fun isSystemDark(context: Context): Boolean {
        val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * Applies "light" | "dark" | "auto" theme.
     * Only white/light surfaces flip to black/dark (and dark ink flips to white/light).
     * Accent colors and icon hues remain untouched.
     */
    fun applyTheme(theme: String, systemDark: Boolean = false) {
        val dark = when (theme) {
            "dark" -> true
            "light" -> false
            else -> systemDark
        }
        isDark = dark
        if (dark) {
            bg = Color.parseColor("#000000")
            ivory = Color.parseColor("#F5F5F7")
            body = Color.parseColor("#D4D4D8")
            muted = Color.parseColor("#9A9AA2")
            mutedDim = Color.parseColor("#7A7A82")
            vermilion = Color.parseColor("#EF4444")

            sunkenSurface = Color.parseColor("#1C1C1F")
            hairlineBorder = Color.parseColor("#2A2A2F")
            strongBorder = Color.parseColor("#3A3A42")

            glassFill = Color.argb(214, 22, 22, 25)
            glassFillStrong = Color.argb(198, 28, 28, 32)
            glassFillSoft = Color.argb(210, 34, 34, 39)
            glassRim = Color.argb(72, 255, 255, 255)
            glassRimSoft = Color.argb(46, 255, 255, 255)
            glassSpecular = Color.argb(54, 255, 255, 255)
            glassDivider = Color.argb(48, 255, 255, 255)
        } else {
            bg = Color.parseColor("#FAF8F3")
            ivory = Color.parseColor("#1C1A16")
            body = Color.parseColor("#343028")
            muted = Color.parseColor("#635D52")
            mutedDim = Color.parseColor("#787166")
            vermilion = Color.parseColor("#B42318")

            sunkenSurface = Color.parseColor("#F1ECE1")
            hairlineBorder = Color.parseColor("#E2DACB")
            strongBorder = Color.parseColor("#CFC4B0")

            glassFill = Color.argb(236, 255, 255, 255)
            glassFillStrong = Color.argb(206, 255, 253, 248)
            glassFillSoft = Color.argb(228, 241, 236, 225)
            glassRim = Color.parseColor("#CFC4B0")
            glassRimSoft = Color.parseColor("#E2DACB")
            glassSpecular = Color.argb(130, 255, 255, 255)
            glassDivider = Color.parseColor("#E2DACB")
        }
        applyAccent(currentAccent)
    }

    fun applyAccent(accent: String) {
        currentAccent = accent
        when (accent) {
            "emerald" -> {
                gold = Color.parseColor("#1F6E4A")
                goldBright = if (isDark) Color.parseColor("#34D399") else Color.parseColor("#2A835B")
                border = if (isDark) Color.parseColor("#23332B") else Color.parseColor("#D5E1DA")
                accentGlow = Color.argb(42, 31, 110, 74)
                ambientOrbPrimary = if (isDark) Color.parseColor("#11261C") else Color.parseColor("#DFE8E2")
                ambientOrbSecondary = if (isDark) Color.parseColor("#141C18") else Color.parseColor("#EDE7DC")
                ambientOrbWarm = if (isDark) Color.parseColor("#1A1916") else Color.parseColor("#E5DDD0")
            }
            "indigo", "sky" -> {
                gold = Color.parseColor("#943C16")
                goldBright = if (isDark) Color.parseColor("#E07A4D") else Color.parseColor("#B44C1E")
                border = hairlineBorder
                accentGlow = Color.argb(42, 180, 76, 30)
                ambientOrbPrimary = if (isDark) Color.parseColor("#231510") else Color.parseColor("#E8DDD0")
                ambientOrbSecondary = if (isDark) Color.parseColor("#181513") else Color.parseColor("#EFE7DA")
                ambientOrbWarm = if (isDark) Color.parseColor("#1F140E") else Color.parseColor("#E6D3C3")
            }
            "violet" -> {
                gold = if (isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#343028")
                goldBright = if (isDark) Color.parseColor("#E4E4E7") else Color.parseColor("#635D52")
                border = hairlineBorder
                accentGlow = Color.argb(34, 161, 161, 170)
                ambientOrbPrimary = if (isDark) Color.parseColor("#1C1C20") else Color.parseColor("#E7E2D9")
                ambientOrbSecondary = if (isDark) Color.parseColor("#151518") else Color.parseColor("#EFEAE0")
                ambientOrbWarm = if (isDark) Color.parseColor("#1A1A1E") else Color.parseColor("#E2DBD0")
            }
            else -> {
                gold = Color.parseColor("#B44C1E")
                goldBright = if (isDark) Color.parseColor("#E59A4B") else Color.parseColor("#9A6B1A")
                border = hairlineBorder
                accentGlow = Color.argb(42, 180, 76, 30)
                ambientOrbPrimary = if (isDark) Color.parseColor("#24150E") else Color.parseColor("#E8DDD0")
                ambientOrbSecondary = if (isDark) Color.parseColor("#171513") else Color.parseColor("#EFE7DA")
                ambientOrbWarm = if (isDark) Color.parseColor("#1E140F") else Color.parseColor("#E6D3C3")
            }
        }
        saffron = gold
    }
}
