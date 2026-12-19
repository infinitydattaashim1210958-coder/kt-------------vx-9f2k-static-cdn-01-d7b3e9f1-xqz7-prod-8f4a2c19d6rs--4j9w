package com.liquidglass.kit

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * Global Liquid Glass configuration exposed via [LocalLiquidGlassConfig].
 * Adjust [glassClarity] live (0f = deeply frosted/tinted, 1f = crystal clear).
 */
@Stable
class LiquidGlassController(
    initialClarity: Float = 0.35f,
    val refractionDp: Dp = 14.dp,
    val bezelWidthDp: Dp = 22.dp,
    val chromaticAberrationDp: Dp = 1.6.dp,
    val rimWidthDp: Dp = 1.25.dp,
    val rimIntensity: Float = 0.92f,
    val reducedEffects: Boolean = false
) {
    /** 0.0f = frosted/tinted glass, 1.0f = crystal-clear refracting glass. */
    var glassClarity: Float by mutableFloatStateOf(initialClarity.coerceIn(0f, 1f))
}

val LocalLiquidGlassConfig = compositionLocalOf { LiquidGlassController() }

/**
 * Named spring physics presets calibrated for elastic, Apple-style Liquid Glass touch feel.
 * Pass these directly to `animate*AsState` so touch, morphs, and bars stay cohesive.
 */
object LiquidGlassMotion {
    /** Elastic tactile squeeze/release on glass pills, cards, and chips. */
    fun <T> elasticTouch(): SpringSpec<T> = spring(
        dampingRatio = 0.48f,
        stiffness = 460f
    )

    /** Gel-like expansion when a pill morphs into a menu or modal sheet. */
    fun <T> morphOpen(): SpringSpec<T> = spring(
        dampingRatio = 0.58f,
        stiffness = 340f
    )

    /** Snappier, minimal-overshoot collapse when closing a morphed container. */
    fun <T> morphClose(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 520f
    )

    /** Smooth compression/expansion for the scroll-linked floating tab & search bars. */
    fun <T> barCompression(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 380f
    )

    /** Balanced spring for floating cards & bottom sheets settling into place. */
    fun <T> sheetSettle(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

/**
 * Computed tint & high-contrast ink pair guaranteeing WCAG AA readability (>= 4.5:1)
 * over bright or dark content sampled underneath a glass surface.
 */
@Immutable
data class AdaptiveGlassPalette(
    val tintColor: Color,
    val tintAlpha: Float,
    val contentColor: Color,
    val secondaryContentColor: Color,
    val rimColor: Color
)

object AdaptiveLuminance {
    private val DarkInk = Color(0xFF0E1320)
    private val LightInk = Color(0xFFF5F7FF)

    /**
     * Computes tint opacity and foreground ink from [backdropLuma] (0f = pure black, 1f = pure white).
     * Automatically strengthens tint when [clarity] is high or surface luminance sits in the ambiguous mid-tone range.
     */
    fun resolve(backdropLuma: Float, clarity: Float): AdaptiveGlassPalette {
        val clampedLuma = backdropLuma.coerceIn(0f, 1f)
        val useDarkInk = clampedLuma > 0.54f

        val baseTint = if (useDarkInk) Color(0xFFF7F9FF) else Color(0xFF101522)
        val baseInk = if (useDarkInk) DarkInk else LightInk

        // Mid-tone backgrounds need slightly stronger tint to guarantee WCAG AA contrast.
        val midToneBoost = 1f - kotlin.math.abs(clampedLuma - 0.5f) * 2f // 1 at 0.5, 0 at 0/1
        val desiredAlpha = (0.34f + midToneBoost * 0.22f) * (1.1f - clarity * 0.48f)
        var alpha = desiredAlpha.coerceIn(0.16f, 0.74f)

        // Verify simulated contrast against blended surface; bump alpha until WCAG AA (4.5:1) holds.
        val approxBg = Color(clampedLuma, clampedLuma, clampedLuma)
        var attempts = 0
        while (attempts < 6) {
            val blended = blend(approxBg, baseTint, alpha)
            if (contrastRatio(baseInk, blended) >= 4.5f) break
            alpha = (alpha + 0.08f).coerceAtMost(0.84f)
            attempts++
        }

        return AdaptiveGlassPalette(
            tintColor = baseTint,
            tintAlpha = alpha,
            contentColor = baseInk,
            secondaryContentColor = baseInk.copy(alpha = 0.72f),
            rimColor = if (useDarkInk) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.38f)
        )
    }

    private fun blend(bg: Color, fg: Color, alpha: Float): Color = Color(
        red = bg.red * (1f - alpha) + fg.red * alpha,
        green = bg.green * (1f - alpha) + fg.green * alpha,
        blue = bg.blue * (1f - alpha) + fg.blue * alpha,
        alpha = 1f
    )

    fun contrastRatio(a: Color, b: Color): Float {
        val l1 = a.luminance()
        val l2 = b.luminance()
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05f) / (dark + 0.05f)
    }
}

@Composable
fun rememberLiquidGlassController(initialClarity: Float = 0.35f): LiquidGlassController =
    remember { LiquidGlassController(initialClarity = initialClarity) }
