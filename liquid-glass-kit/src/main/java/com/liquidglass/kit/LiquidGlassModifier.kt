package com.liquidglass.kit

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RawRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.min

/**
 * Holds a shared Compose [GraphicsLayer] capturing the scrollable/background content
 * positioned behind floating Liquid Glass components.
 */
@Stable
class LiquidGlassBackdropState(
    val layer: GraphicsLayer
) {
    var rootOrigin: Offset by mutableStateOf(Offset.Zero)
    var sizePx: Size by mutableStateOf(Size.Zero)
}

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

/**
 * Attach to the background / scrollable container sitting BEHIND your floating glass surfaces.
 * Records its draw pass into [backdrop.layer] so glass nodes can blur & refract it in real time.
 */
fun Modifier.liquidGlassBackdrop(backdrop: LiquidGlassBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        backdrop.rootOrigin = coords.positionInRoot()
        backdrop.sizePx = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
    }
    .drawWithContent {
        backdrop.layer.record {
            this@drawWithContent.drawContent()
        }
        drawLayer(backdrop.layer)
    }

/**
 * Core hardware-accelerated Liquid Glass modifier with automatic version guardrails:
 *  - **API 33+ (Android 13+):** Custom AGSL [RuntimeShader] (curved edge refraction, bezel
 *    chromatic aberration, gyroscope specular rim, adaptive tint) chained with Gaussian blur
 *    on a dedicated per-node [GraphicsLayer] so sibling surfaces never overwrite each other's
 *    shader uniforms on the deferred RenderThread.
 *  - **API 31–32 (Android 12–12L):** Per-node GPU [RenderEffect.createBlurEffect] clipped to
 *    rounded bounds + dynamic Canvas specular gradient rim border + adaptive tint.
 *  - **API 24–30 (Android 7–11):** Lightweight translucent frosted fill + diagonal sheen +
 *    dynamic 1.25dp specular gradient rim border (zero GPU stall).
 */
fun Modifier.liquidGlass(
    backdrop: LiquidGlassBackdropState,
    @RawRes shaderResId: Int,
    cornerRadius: Dp = 24.dp,
    backdropLuma: Float = 0.92f,
    elevation: Dp = 10.dp,
    clarityOverride: Float? = null,
    tintOverride: Color? = null,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier = composed {
    val context = LocalContext.current
    val density = LocalDensity.current
    val config = LocalLiquidGlassConfig.current
    val lightDirState = LocalGlassLightDirection.current

    val clarity = (clarityOverride ?: config.glassClarity).coerceIn(0f, 1f)
    val palette = AdaptiveLuminance.resolve(backdropLuma, clarity)
    val activeTint = tintOverride ?: palette.tintColor

    val nodeOrigin = remember { mutableStateOf(Offset.Zero) }
    val nodeBackdropLayer = rememberGraphicsLayer()
    val clipRoundedPath = remember { Path() }

    // Pre-compile RuntimeShader once per node on API 33+ (never per-frame, never shared mutably).
    val runtimeShader = remember(context, shaderResId, config.reducedEffects) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !config.reducedEffects) {
            loadRuntimeShader(context, shaderResId)
        } else {
            null
        }
    }

    val blurPx = with(density) {
        // Frosted (0.0) -> 28dp deep blur; Crystal clear (1.0) -> 1.5dp micro-blur
        val blurDp = (28f * (1f - clarity) + 1.5f).dp
        blurDp.toPx()
    }
    val cornerPx = with(density) { cornerRadius.toPx() }
    val bezelPx = with(density) { config.bezelWidthDp.toPx() }
    val refractPx = with(density) { config.refractionDp.toPx() }
    val chromaPx = with(density) { config.chromaticAberrationDp.toPx() }
    val rimPx = with(density) { config.rimWidthDp.toPx() }

    this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.34f),
            spotColor = Color.Black.copy(alpha = 0.28f),
            clip = false
        )
        .onGloballyPositioned { coords ->
            nodeOrigin.value = coords.positionInRoot()
        }
        .drawWithContent {
            val w = size.width
            val h = size.height
            val offsetInBackdrop = nodeOrigin.value - backdrop.rootOrigin
            val light = lightDirState.value
            val hasBackdrop = w >= 1f && h >= 1f && backdrop.sizePx.width >= 1f && backdrop.sizePx.height >= 1f
            val clampedCornerPx = min(cornerPx, min(w, h) * 0.5f)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null && hasBackdrop) {
                val layerSize = IntSize(ceil(w).toInt().coerceAtLeast(1), ceil(h).toInt().coerceAtLeast(1))
                // Record the exact region behind this node into its own GraphicsLayer so
                // multiple glass cards in the same frame keep isolated RenderEffects & uniforms.
                nodeBackdropLayer.record(size = layerSize) {
                    translate(left = -offsetInBackdrop.x, top = -offsetInBackdrop.y) {
                        drawLayer(backdrop.layer)
                    }
                }

                runtimeShader.setFloatUniform("resolution", w, h)
                runtimeShader.setFloatUniform("contentOffset", 0f, 0f)
                runtimeShader.setFloatUniform("backdropSize", w, h)
                runtimeShader.setFloatUniform("cornerRadius", clampedCornerPx)
                runtimeShader.setFloatUniform("clarity", clarity)
                runtimeShader.setFloatUniform("bezelWidth", bezelPx)
                runtimeShader.setFloatUniform("refractionStrength", refractPx)
                runtimeShader.setFloatUniform("chromaticAberration", chromaPx)
                runtimeShader.setFloatUniform("lightDir", light.x, light.y)
                runtimeShader.setFloatUniform(
                    "tintColor",
                    activeTint.red,
                    activeTint.green,
                    activeTint.blue,
                    activeTint.alpha
                )
                runtimeShader.setFloatUniform("tintAlpha", palette.tintAlpha)
                runtimeShader.setFloatUniform("rimIntensity", config.rimIntensity)
                runtimeShader.setFloatUniform("rimWidth", rimPx)

                val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                val shaderEffect = RenderEffect.createRuntimeShaderEffect(runtimeShader, "content")
                nodeBackdropLayer.renderEffect = RenderEffect
                    .createChainEffect(shaderEffect, blurEffect)
                    .asComposeRenderEffect()

                drawLayer(nodeBackdropLayer)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !config.reducedEffects && hasBackdrop) {
                // API 31–32 fallback: per-node hardware Gaussian blur clipped to rounded shape + dynamic rim.
                val layerSize = IntSize(ceil(w).toInt().coerceAtLeast(1), ceil(h).toInt().coerceAtLeast(1))
                nodeBackdropLayer.record(size = layerSize) {
                    translate(left = -offsetInBackdrop.x, top = -offsetInBackdrop.y) {
                        drawLayer(backdrop.layer)
                    }
                }
                nodeBackdropLayer.renderEffect = RenderEffect
                    .createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()

                clipRoundedPath.reset()
                clipRoundedPath.addRoundRect(
                    RoundRect(0f, 0f, w, h, CornerRadius(clampedCornerPx, clampedCornerPx))
                )
                clipPath(clipRoundedPath) {
                    drawLayer(nodeBackdropLayer)
                }

                drawRoundRect(
                    color = activeTint.copy(alpha = palette.tintAlpha),
                    cornerRadius = CornerRadius(clampedCornerPx, clampedCornerPx)
                )
                drawDynamicSpecularRim(light, clampedCornerPx, rimPx, palette.rimColor)
            } else {
                // API 24–30 or Power Saver fallback: frosted layered surface + sheen + dynamic rim.
                drawRoundRect(
                    color = activeTint.copy(alpha = (palette.tintAlpha + 0.16f).coerceAtMost(0.88f)),
                    cornerRadius = CornerRadius(clampedCornerPx, clampedCornerPx)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    ),
                    cornerRadius = CornerRadius(clampedCornerPx, clampedCornerPx)
                )
                drawDynamicSpecularRim(light, clampedCornerPx, rimPx, palette.rimColor)
            }

            // Draw foreground children crisply on top of glass.
            drawContent()
        }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDynamicSpecularRim(
    lightDir: Offset,
    cornerPx: Float,
    rimPx: Float,
    rimColor: Color
) {
    val start = Offset(
        x = size.width * (0.5f + lightDir.x * 0.5f),
        y = size.height * (0.5f + lightDir.y * 0.5f)
    )
    val end = Offset(size.width - start.x, size.height - start.y)
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                rimColor,
                Color.White.copy(alpha = 0.08f),
                rimColor.copy(alpha = 0.35f)
            ),
            start = start,
            end = end
        ),
        cornerRadius = CornerRadius(cornerPx, cornerPx),
        style = Stroke(width = rimPx)
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun loadRuntimeShader(context: Context, @RawRes resId: Int): RuntimeShader? = runCatching {
    val agsl = context.resources.openRawResource(resId).bufferedReader().use { it.readText() }
    RuntimeShader(agsl)
}.getOrNull()
