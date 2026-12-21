package com.kyronix.swadhyaa.ui.glass

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import com.kyronix.swadhyaa.ui.theme.AppColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Adaptive Liquid Glass ambient mesh backdrop (Light warm-ivory OR pure-black Dark Mode).
 * Blurred on API 31+ with GPU RenderEffect so translucent glass docks/cards genuinely refract light.
 */
class GlassAmbientBackdrop(context: Context) : View(context) {

    private var phase: Float = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var basePaint: Paint? = null
    private var lastDarkState: Boolean = AppColors.isDark

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 28_000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            if (
                visibility == View.VISIBLE &&
                ArtefactGlassSettings.ambientMotionEnabled &&
                ArtefactGlassSettings.glassPreset != GlassPreset.LITE &&
                !GlassPerformanceController.isReducedMotion(context)
            ) {
                phase = it.animatedValue as Float
                invalidate()
            }
        }
    }

    private data class Orb(
        val xFrac: Float,
        val yFrac: Float,
        val radiusFrac: Float,
        val driftX: Float,
        val driftY: Float,
        val speed: Float,
        val offset: Float,
        val lightAlpha: Int,
        val darkAlpha: Int,
        val colorProvider: () -> Int
    )

    private val orbs = listOf(
        Orb(0.18f, 0.14f, 0.62f, 0.08f, 0.06f, 1f, 0.00f, 56, 86) { AppColors.ambientOrbPrimary },
        Orb(0.84f, 0.22f, 0.56f, 0.06f, 0.07f, 1f, 0.28f, 48, 68) { AppColors.ambientOrbSecondary },
        Orb(0.52f, 0.78f, 0.66f, 0.07f, 0.05f, 1f, 0.56f, 54, 78) { AppColors.ambientOrbWarm },
        Orb(0.16f, 0.86f, 0.48f, 0.06f, 0.06f, 1f, 0.82f, 38, 34) {
            if (AppColors.isDark) Color.parseColor("#2A2F42") else Color.parseColor("#E6DDD0")
        }
    )

    private fun rebuildBasePaint(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        lastDarkState = AppColors.isDark
        val colors = if (AppColors.isDark) {
            intArrayOf(
                Color.parseColor("#0A0A0D"),
                Color.parseColor("#040406"),
                Color.parseColor("#000000")
            )
        } else {
            intArrayOf(
                Color.parseColor("#FDFBF7"),
                Color.parseColor("#FAF8F3"),
                Color.parseColor("#F1ECE1")
            )
        }
        basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.35f, h * 0.18f, maxOf(w, h) * 1.15f,
                colors,
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildBasePaint(w, h)
        if (ArtefactGlassSettings.glassPreset != GlassPreset.LITE && !GlassPerformanceController.isPowerSaveMode(context)) {
            LiquidGlass.applyBlurIfSupported(this, radiusDp = 28f)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (lastDarkState != AppColors.isDark) rebuildBasePaint(width, height)

        basePaint?.let { canvas.drawRect(0f, 0f, w, h, it) }

        val twoPi = (Math.PI * 2.0).toFloat()
        val baseRad = maxOf(w, h)
        val dark = AppColors.isDark

        for (orb in orbs) {
            val angle = (phase * orb.speed + orb.offset) * twoPi
            val cx = w * (orb.xFrac + orb.driftX * sin(angle))
            val cy = h * (orb.yFrac + orb.driftY * cos(angle))
            val rad = baseRad * orb.radiusFrac
            val c = orb.colorProvider()
            val alpha = if (dark) orb.darkAlpha else orb.lightAlpha
            val inner = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
            val mid = Color.argb(alpha / 3, Color.red(c), Color.green(c), Color.blue(c))
            paint.shader = RadialGradient(
                cx, cy, rad,
                intArrayOf(inner, mid, Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, rad, paint)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == View.VISIBLE) {
            startIfAllowed()
        } else {
            animator.pause()
        }
    }

    private fun startIfAllowed() {
        val allowed = visibility == View.VISIBLE &&
            ArtefactGlassSettings.ambientMotionEnabled &&
            ArtefactGlassSettings.glassPreset != GlassPreset.LITE &&
            !GlassPerformanceController.isReducedMotion(context)
        if (allowed) {
            if (!animator.isStarted) animator.start() else if (animator.isPaused) animator.resume()
        } else {
            animator.pause()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (ArtefactGlassSettings.glassPreset != GlassPreset.LITE && !GlassPerformanceController.isPowerSaveMode(context)) {
            LiquidGlass.applyBlurIfSupported(this, radiusDp = 28f)
        }
        startIfAllowed()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
