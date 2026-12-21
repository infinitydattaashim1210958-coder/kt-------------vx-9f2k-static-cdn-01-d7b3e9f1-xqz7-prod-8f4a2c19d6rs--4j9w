package com.kyronix.swadhyaa.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import com.kyronix.swadhyaa.ui.theme.AppColors
import kotlin.math.abs

/**
 * Reusable optical Liquid Glass container View.
 *
 * Rendering path depends strictly on opt-in toggle + device capability:
 *  - OFF (`liquidGlassEnabled == false`): behaves as a plain zero-overhead FrameLayout
 *    using the classic [LiquidGlass] drawable background.
 *  - ON + API 33+: per-surface [RenderNode] draws the aligned backdrop slice (with sampling
 *    margins) through a chained Gaussian blur + AGSL [RuntimeShader] (`liquid_glass.agsl`).
 *  - ON + API 31–32: per-surface [RenderNode] draws the aligned backdrop slice through
 *    hardware [RenderEffect.createBlurEffect] with rounded clip + adaptive tint + specular rim.
 *  - ON + API 24–30 or ULTRA_LITE / Power Saver: lightweight translucent layered drawable.
 */
class GlassSurfaceLayout @JvmOverloads constructor(
    context: Context,
    var role: GlassRole = GlassRole.CHROME_BAR,
    var cornerRadiusDp: Float = GlassMaterialConfig.defaultCornerRadius(role),
    var accentTintOverride: Int? = null,
    var useAmbientHalo: Boolean = true
) : FrameLayout(context), GlassGyroSensor.Listener {

    private val density = context.resources.displayMetrics.density
    private val clipPath = Path()
    private val boundsRect = RectF()
    private val hostLoc = IntArray(2)
    private val selfLoc = IntArray(2)

    private val fallbackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var hostRef: GlassBackdropHost? = null
    private var surfaceNode: Any? = null      // RenderNode on API 29+
    private var runtimeShader: Any? = null    // RuntimeShader on API 33+
    private var cachedBlurEffect: Any? = null // RenderEffect on API 31+
    private var cachedBlurPx: Float = -1f
    private var lastEffectSignature: Long = 0L

    private var lightX: Float = GlassGyroSensor.DEFAULT_LIGHT_X
    private var lightY: Float = GlassGyroSensor.DEFAULT_LIGHT_Y
    private var lastDarkState: Boolean = AppColors.isDark
    private var lastPreset: GlassPreset = ArtefactGlassSettings.glassPreset
    private var lastEnabled: Boolean = ArtefactGlassSettings.liquidGlassEnabled
    private var classicApplied = false

    private var cachedShadowRimColor = Color.TRANSPARENT
    private var touchLightBiasX = 0f
    private var touchLightBiasY = 0f

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                if (view.width <= 0 || view.height <= 0) return
                val r = (cornerRadiusDp * density).coerceIn(1f, minOf(view.width, view.height) * 0.5f)
                outline.setRoundRect(0, 0, view.width, view.height, r)
            }
        }
        applyClassicIfNeeded()
    }

    fun attachToHost(host: GlassBackdropHost?) {
        if (hostRef === host) return
        hostRef?.unregisterSurface(this)
        hostRef = host
        if (isAttachedToWindow && ArtefactGlassSettings.liquidGlassEnabled) {
            host?.registerSurface(this)
        }
        invalidate()
    }

    fun setGlassCornerRadius(dp: Float) {
        if (abs(cornerRadiusDp - dp) < 0.25f) return
        cornerRadiusDp = dp
        rebuildClipPath(width, height)
        invalidateOutline()
        if (!ArtefactGlassSettings.liquidGlassEnabled) {
            classicApplied = false
            applyClassicIfNeeded()
        }
        lastEffectSignature = 0L
        invalidate()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ArtefactGlassSettings.liquidGlassEnabled && width > 0 && height > 0) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val nx = ((ev.x / width) - 0.5f) * 1.4f
                    val ny = ((ev.y / height) - 0.5f) * 1.4f
                    touchLightBiasX = nx.coerceIn(-0.85f, 0.85f)
                    touchLightBiasY = ny.coerceIn(-0.85f, 0.85f)
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touchLightBiasX = 0f
                    touchLightBiasY = 0f
                    invalidate()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    fun onBackdropUpdated() {
        if (visibility == View.VISIBLE) {
            invalidate()
        }
    }

    override fun onLightDirectionChanged(x: Float, y: Float) {
        if (abs(x - lightX) < 0.014f && abs(y - lightY) < 0.014f) return
        lightX = x
        lightY = y
        if (ArtefactGlassSettings.liquidGlassEnabled && visibility == View.VISIBLE) {
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (hostRef == null) {
            hostRef = findAncestorHost()
        }
        if (ArtefactGlassSettings.liquidGlassEnabled) {
            hostRef?.registerSurface(this)
            GlassGyroSensor.register(context, this)
        }
        applyClassicIfNeeded()
    }

    override fun onDetachedFromWindow() {
        GlassGyroSensor.unregister(this)
        hostRef?.unregisterSurface(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (surfaceNode as? RenderNode)?.discardDisplayList()
        }
        surfaceNode = null
        cachedBlurEffect = null
        cachedBlurPx = -1f
        lastEffectSignature = 0L
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildClipPath(w, h)
        invalidateOutline()
        updateFallbackShaders(w, h)
        lastEffectSignature = 0L
    }

    private fun findAncestorHost(): GlassBackdropHost? {
        var child: View = this
        var p: ViewGroup? = parent as? ViewGroup
        while (p != null) {
            if (p is GlassBackdropHost) {
                return if (child === p.overlayContainer) p else null
            }
            child = p
            p = p.parent as? ViewGroup
        }
        return null
    }

    private fun rebuildClipPath(w: Int, h: Int) {
        clipPath.reset()
        if (w <= 0 || h <= 0) return
        val r = (cornerRadiusDp * density).coerceIn(1f, minOf(w, h) * 0.5f)
        boundsRect.set(0f, 0f, w.toFloat(), h.toFloat())
        clipPath.addRoundRect(boundsRect, r, r, Path.Direction.CW)
    }

    private fun updateFallbackShaders(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val dark = AppColors.isDark
        val tint = accentTintOverride ?: GlassMaterialConfig.adaptiveTintColor(role, dark)
        val spec = GlassMaterialConfig.resolve(
            preset = ArtefactGlassSettings.glassPreset,
            role = role,
            isDark = dark,
            cornerRadiusDp = cornerRadiusDp,
            powerSaveActive = GlassPerformanceController.isPowerSaveMode(context)
        )
        val alphaTop = (spec.tintAlpha * 255f + 16f).toInt().coerceIn(85, 244)
        val alphaBot = (spec.tintAlpha * 255f).toInt().coerceIn(72, 236)
        fallbackFillPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            Color.argb(alphaTop, (Color.red(tint) + 12).coerceAtMost(255), (Color.green(tint) + 12).coerceAtMost(255), (Color.blue(tint) + 12).coerceAtMost(255)),
            Color.argb(alphaBot, Color.red(tint), Color.green(tint), Color.blue(tint)),
            Shader.TileMode.CLAMP
        )
        lipPaint.shader = LinearGradient(
            0f, 0f, 0f, (h * 0.42f).coerceAtLeast(12f),
            Color.argb(if (dark) 48 else 120, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        cachedShadowRimColor = if (dark) Color.argb(72, 255, 255, 255) else Color.argb(175, 226, 218, 203)
        rimPaint.strokeWidth = (spec.rimWidthDp * density).coerceAtLeast(1f)
    }

    private fun applyClassicIfNeeded() {
        val enabled = ArtefactGlassSettings.liquidGlassEnabled
        if (enabled) {
            if (classicApplied || !lastEnabled) {
                background = null
                classicApplied = false
            }
            lastEnabled = true
            return
        }
        if (!classicApplied || lastEnabled || lastDarkState != AppColors.isDark || lastPreset != ArtefactGlassSettings.glassPreset) {
            background = when (role) {
                GlassRole.CHROME_BAR, GlassRole.CLEAR_MEDIA -> LiquidGlass.dock(context, cornerRadiusDp = cornerRadiusDp)
                GlassRole.CONTROL -> LiquidGlass.pill(context, accentColor = accentTintOverride ?: AppColors.gold, filled = accentTintOverride != null, cornerRadiusDp = cornerRadiusDp)
                GlassRole.OVERLAY_SHEET, GlassRole.PRIMARY_CARD, GlassRole.SOFT_GLASS -> LiquidGlass.surface(
                    context = context,
                    tintColor = accentTintOverride ?: AppColors.glassFill,
                    rimColor = AppColors.glassRimSoft,
                    cornerRadiusDp = cornerRadiusDp,
                    withAmbientHalo = useAmbientHalo
                )
            }
            classicApplied = true
            lastEnabled = false
            lastDarkState = AppColors.isDark
            lastPreset = ArtefactGlassSettings.glassPreset
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        applyClassicIfNeeded()
        val tier = GlassPerformanceController.resolveTier(context, canvas.isHardwareAccelerated)
        if (tier == GlassTier.OFF_CLASSIC || width <= 0 || height <= 0) {
            super.dispatchDraw(canvas)
            return
        }

        if (lastDarkState != AppColors.isDark || lastPreset != ArtefactGlassSettings.glassPreset) {
            lastDarkState = AppColors.isDark
            lastPreset = ArtefactGlassSettings.glassPreset
            updateFallbackShaders(width, height)
            lastEffectSignature = 0L
        }

        val spec = GlassMaterialConfig.resolve(
            preset = ArtefactGlassSettings.glassPreset,
            role = role,
            isDark = AppColors.isDark,
            cornerRadiusDp = cornerRadiusDp,
            powerSaveActive = (tier == GlassTier.ULTRA_LITE)
        )
        val radiusPx = (cornerRadiusDp * density).coerceIn(1f, minOf(width, height) * 0.5f)
        val host = hostRef

        val drewOptical = when {
            host != null && host.isRecordingBackdropNow() -> false
            tier == GlassTier.API_33_AGSL && host != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                drawApi33Optical(canvas, host, spec, radiusPx)
            (tier == GlassTier.API_31_BLUR || (tier == GlassTier.API_33_AGSL && !GlassShaderManager.isShaderAvailable())) &&
                host != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                drawApi31Blur(canvas, host, spec, radiusPx)
            else -> false
        }

        if (!drewOptical) {
            drawLayeredFallback(canvas, spec, radiusPx)
        }

        // Sharp foreground children above the glass surface.
        super.dispatchDraw(canvas)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawApi33Optical(
        canvas: Canvas,
        host: GlassBackdropHost,
        spec: GlassMaterialSpec,
        radiusPx: Float
    ): Boolean {
        val backdrop = host.getRecordedBackdropNode() ?: return false
        val shader = (runtimeShader as? RuntimeShader)
            ?: GlassShaderManager.createShaderInstance(context)?.also { runtimeShader = it }
            ?: return false

        val margin = GlassMaterialConfig.samplingMarginPx(spec, density)
        val nodeW = width + margin * 2
        val nodeH = height + margin * 2

        val node = (surfaceNode as? RenderNode) ?: RenderNode("SwadhyayGlass").also {
            surfaceNode = it
        }
        node.setPosition(0, 0, nodeW, nodeH)

        // Compute exact offset relative to GlassBackdropHost without allocations.
        host.getLocationInWindow(hostLoc)
        getLocationInWindow(selfLoc)
        val offsetX = (selfLoc[0] - hostLoc[0]).toFloat()
        val offsetY = (selfLoc[1] - hostLoc[1]).toFloat()

        // Record the real backdrop slice INCLUDING the surrounding sampling margin.
        val rec = node.beginRecording(nodeW, nodeH)
        try {
            rec.translate(-offsetX + margin.toFloat(), -offsetY + margin.toFloat())
            rec.drawRenderNode(backdrop)
        } finally {
            node.endRecording()
        }

        val blurPx = (spec.blurRadiusDp * density).coerceAtLeast(0f)
        val tintRgb = accentTintOverride ?: GlassMaterialConfig.adaptiveTintColor(role, AppColors.isDark)

        val effLightX = (lightX + touchLightBiasX * 0.65f).coerceIn(-1f, 1f)
        val effLightY = (lightY + touchLightBiasY * 0.65f).coerceIn(-1f, 1f)
        val dark = AppColors.isDark

        // Rebuild RenderEffect graph ONLY when optical inputs change past a small epsilon.
        val sig = computeSignature(
            nodeW, nodeH, radiusPx, blurPx, tintRgb,
            spec.clarity, spec.refractionStrengthDp, spec.vibrancy, spec.superellipseExponent, effLightX, effLightY, dark
        )
        if (sig != lastEffectSignature) {
            lastEffectSignature = sig
            GlassShaderManager.bindUniforms(
                shader = shader,
                widthPx = width.toFloat(),
                heightPx = height.toFloat(),
                offsetX = margin.toFloat(),
                offsetY = margin.toFloat(),
                backdropWidthPx = nodeW.toFloat(),
                backdropHeightPx = nodeH.toFloat(),
                cornerRadiusPx = radiusPx,
                spec = spec,
                density = density,
                tintRgb = tintRgb,
                lightX = effLightX,
                lightY = effLightY,
                isDark = dark
            )
            val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
            val finalEffect = if (blurPx >= 0.75f) {
                val blurEffect = if (abs(blurPx - cachedBlurPx) > 0.4f || cachedBlurEffect == null) {
                    cachedBlurPx = blurPx
                    RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP).also {
                        cachedBlurEffect = it
                    }
                } else {
                    cachedBlurEffect as RenderEffect
                }
                RenderEffect.createChainEffect(shaderEffect, blurEffect)
            } else {
                shaderEffect
            }
            node.setRenderEffect(finalEffect)
        }

        val save = canvas.save()
        canvas.translate(-margin.toFloat(), -margin.toFloat())
        canvas.drawRenderNode(node)
        canvas.restoreToCount(save)
        return true
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun drawApi31Blur(
        canvas: Canvas,
        host: GlassBackdropHost,
        spec: GlassMaterialSpec,
        radiusPx: Float
    ): Boolean {
        val backdrop = host.getRecordedBackdropNode() ?: return false
        val margin = GlassMaterialConfig.samplingMarginPx(spec, density).coerceAtLeast(12)
        val nodeW = width + margin * 2
        val nodeH = height + margin * 2

        val node = (surfaceNode as? RenderNode) ?: RenderNode("SwadhyayGlassBlur").also {
            surfaceNode = it
        }
        node.setPosition(0, 0, nodeW, nodeH)

        host.getLocationInWindow(hostLoc)
        getLocationInWindow(selfLoc)
        val offsetX = (selfLoc[0] - hostLoc[0]).toFloat()
        val offsetY = (selfLoc[1] - hostLoc[1]).toFloat()

        val rec = node.beginRecording(nodeW, nodeH)
        try {
            rec.translate(-offsetX + margin.toFloat(), -offsetY + margin.toFloat())
            rec.drawRenderNode(backdrop)
        } finally {
            node.endRecording()
        }

        val blurPx = (spec.blurRadiusDp * density).coerceAtLeast(1f)
        if (abs(blurPx - cachedBlurPx) > 0.4f || cachedBlurEffect == null) {
            cachedBlurPx = blurPx
            val effect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            cachedBlurEffect = effect
            node.setRenderEffect(effect)
        }

        if (clipPath.isEmpty) rebuildClipPath(width, height)
        val save = canvas.save()
        canvas.clipPath(clipPath)
        canvas.translate(-margin.toFloat(), -margin.toFloat())
        canvas.drawRenderNode(node)
        canvas.restoreToCount(save)

        // Overlay adaptive tint, upper sheen lip & directional specular rim on top of the blurred slice.
        drawTintAndRim(canvas, spec, radiusPx)
        return true
    }

    private fun drawLayeredFallback(canvas: Canvas, spec: GlassMaterialSpec, radiusPx: Float) {
        if (boundsRect.isEmpty) rebuildClipPath(width, height)
        if (fallbackFillPaint.shader == null) updateFallbackShaders(width, height)
        canvas.drawRoundRect(boundsRect, radiusPx, radiusPx, fallbackFillPaint)
        drawTintAndRim(canvas, spec, radiusPx)
    }

    private fun drawTintAndRim(canvas: Canvas, spec: GlassMaterialSpec, radiusPx: Float) {
        val dark = AppColors.isDark
        val tint = accentTintOverride ?: GlassMaterialConfig.adaptiveTintColor(role, dark)
        val tintA = (spec.tintAlpha * if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 145f else 185f)
            .toInt().coerceIn(32, 200)

        val save = canvas.save()
        if (clipPath.isEmpty) rebuildClipPath(width, height)
        canvas.clipPath(clipPath)
        canvas.drawColor(Color.argb(tintA, Color.red(tint), Color.green(tint), Color.blue(tint)))
        if (lipPaint.shader != null && !spec.reducedEffects) {
            canvas.drawRect(0f, 0f, width.toFloat(), height * 0.45f, lipPaint)
        }
        canvas.restoreToCount(save)

        val inset = rimPaint.strokeWidth * 0.5f
        if (!dark) {
            // Light Mode outer mineral-slate hairline so glass separates clearly on white paper/PDFs.
            val prevW = rimPaint.strokeWidth
            rimPaint.strokeWidth = (1.1f * density).coerceAtLeast(1f)
            rimPaint.color = Color.argb((74 * spec.edgeContrast + 28).toInt().coerceIn(36, 98), 46, 52, 64)
            canvas.drawRoundRect(inset, inset, width - inset, height - inset, radiusPx, radiusPx, rimPaint)
            // Inner crisp specular highlight lip just inside the outer contour
            val innerInset = inset + rimPaint.strokeWidth
            rimPaint.strokeWidth = prevW
            rimPaint.color = Color.argb((195 * spec.rimIntensity).toInt().coerceIn(110, 235), 255, 255, 255)
            canvas.drawRoundRect(innerInset, innerInset, width - innerInset, height - innerInset, (radiusPx - innerInset).coerceAtLeast(2f), (radiusPx - innerInset).coerceAtLeast(2f), rimPaint)
        } else {
            val rimAlpha = (118 * spec.rimIntensity).toInt().coerceIn(54, 165)
            rimPaint.color = Color.argb(rimAlpha, 238, 244, 255)
            canvas.drawRoundRect(inset, inset, width - inset, height - inset, radiusPx, radiusPx, rimPaint)
        }
    }

    private fun computeSignature(
        nodeW: Int,
        nodeH: Int,
        radiusPx: Float,
        blurPx: Float,
        tintRgb: Int,
        clarity: Float,
        refractDp: Float,
        vibrancy: Float,
        superellipse: Float,
        lx: Float,
        ly: Float,
        isDark: Boolean
    ): Long {
        var h = 17L
        h = 31L * h + nodeW
        h = 31L * h + nodeH
        h = 31L * h + (radiusPx * 2f).toInt()
        h = 31L * h + (blurPx * 2f).toInt()
        h = 31L * h + tintRgb
        h = 31L * h + (clarity * 100f).toInt()
        h = 31L * h + (refractDp * 10f).toInt()
        h = 31L * h + (vibrancy * 100f).toInt()
        h = 31L * h + (superellipse * 10f).toInt()
        h = 31L * h + (lx * 64f).toInt()
        h = 31L * h + (ly * 64f).toInt()
        h = 31L * h + if (isDark) 1 else 0
        return h
    }

    /**
     * Adaptive luminance helper (View equivalent of Compose rememberGlassInk).
     * Computes Rec.709 relative luminance so text/icons over translucent glass chrome
     * always maintain high contrast across Day, Sepia, Night, and Dark modes.
     */
    object GlassLuminanceHelper {
        fun relativeLuminance(color: Int): Float {
            val r = Color.red(color) / 255f
            val g = Color.green(color) / 255f
            val b = Color.blue(color) / 255f
            return 0.2126f * r + 0.7152f * g + 0.0722f * b
        }

        fun recommendedInkColor(
            backdropColor: Int,
            isDarkTheme: Boolean = AppColors.isDark
        ): Int {
            val lum = relativeLuminance(backdropColor)
            return if (lum > 0.52f || (!isDarkTheme && lum > 0.44f)) {
                Color.rgb(28, 26, 22) // Swadhyay warm editorial ink
            } else {
                Color.rgb(244, 240, 232) // Swadhyay obsidian ivory ink
            }
        }
    }
}
