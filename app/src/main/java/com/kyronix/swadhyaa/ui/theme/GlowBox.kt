package com.kyronix.swadhyaa.ui.theme

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import com.kyronix.swadhyaa.ui.glass.LiquidGlass

/**
 * Upgraded to render authentic Artefact Liquid Glass surfaces everywhere.
 *
 * Keeps the exact original method signatures (`panel`, `chip`, `glowLine`,
 * `applyTo`, `DEFAULT_HALO_DP`) so every existing Activity (`ShellActivity`,
 * `ReaderActivity`, `GitaActivity`, `RamayanaActivity`, `MahabharataActivity`,
 * `LibraryActivity`, `LibraryDbBookReaderActivity`, etc.) upgrades cleanly to
 * translucent frosted glass with specular highlights and luminous rims.
 */
object GlowBox {

    const val DEFAULT_HALO_DP = 4

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun panel(
        context: Context,
        color: Int,
        fillColor: Int,
        cornerRadiusDp: Float = 18f
    ): LayerDrawable {
        val alpha = Color.alpha(fillColor).coerceIn(108, 186)
        val glassTint = Color.argb(alpha, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor))
        val rim = withAlpha(
            Color.rgb(
                (Color.red(color) + 255) / 2,
                (Color.green(color) + 255) / 2,
                (Color.blue(color) + 255) / 2
            ),
            92
        )
        return LiquidGlass.surface(
            context = context,
            tintColor = glassTint,
            rimColor = rim,
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 38,
            withAmbientHalo = false
        )
    }

    fun chip(
        context: Context,
        color: Int,
        cornerRadiusDp: Float = 16f,
        filled: Boolean = false
    ): LayerDrawable = LiquidGlass.pill(
        context = context,
        accentColor = color,
        filled = filled,
        cornerRadiusDp = cornerRadiusDp
    )

    fun glowLine(color: Int): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.TRANSPARENT, withAlpha(color, 130), Color.TRANSPARENT)
        ).apply { setShape(GradientDrawable.RECTANGLE) }

    fun applyTo(view: View, drawable: LayerDrawable, haloDp: Int = DEFAULT_HALO_DP) {
        view.background = drawable
        if (view.tag == GLOW_PADDED_TAG) return
        val density = view.resources.displayMetrics.density
        val extra = (haloDp * density).toInt()
        view.setPadding(
            view.paddingLeft + extra,
            view.paddingTop + extra,
            view.paddingRight + extra,
            view.paddingBottom + extra
        )
        view.tag = GLOW_PADDED_TAG
    }

    private const val GLOW_PADDED_TAG = "glow_box_padded"
}
