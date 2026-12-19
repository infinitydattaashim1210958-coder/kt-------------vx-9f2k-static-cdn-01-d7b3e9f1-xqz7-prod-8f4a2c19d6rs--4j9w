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
 * Artefact-inspired ambient light mesh backdrop for Liquid Glass surfaces.
 *
 * Translucent glass panels only look genuinely like frosted glass when rich,
 * soft light flows beneath them. This view draws a deep obsidian base plus
 * four slow-drifting radial light orbs tuned to the active [AppColors] accent
 * (low alpha so text legibility stays well above WCAG contrast targets).
 */
class GlassAmbientBackdrop(context: Context) : View(context) {

    private var phase: Float = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var basePaint: Paint? = null

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 38_000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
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
        val alpha: Int,
        val colorProvider: () -> Int
    )

    private val orbs = listOf(
        Orb(0.18f, 0.14f, 0.62f, 0.08f, 0.05f, 1f, 0.00f, 68) { AppColors.ambientOrbPrimary },
        Orb(0.84f, 0.22f, 0.54f, 0.06f, 0.07f, 1f, 0.28f, 54) { AppColors.ambientOrbSecondary },
        Orb(0.52f, 0.78f, 0.66f, 0.07f, 0.05f, 1f, 0.56f, 50) { AppColors.ambientOrbWarm },
        Orb(0.12f, 0.86f, 0.44f, 0.05f, 0.06f, 1f, 0.82f, 40) { AppColors.candySky }
    )

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.35f, h * 0.20f, maxOf(w, h) * 1.15f,
                intArrayOf(
                    Color.parseColor("#141724"),
                    Color.parseColor("#0B0D14"),
                    Color.parseColor("#06070B")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        basePaint?.let { canvas.drawRect(0f, 0f, w, h, it) }

        val twoPi = (Math.PI * 2.0).toFloat()
        val baseRad = maxOf(w, h)

        for (orb in orbs) {
            val angle = (phase * orb.speed + orb.offset) * twoPi
            val cx = w * (orb.xFrac + orb.driftX * sin(angle))
            val cy = h * (orb.yFrac + orb.driftY * cos(angle))
            val rad = baseRad * orb.radiusFrac
            val c = orb.colorProvider()
            val inner = Color.argb(orb.alpha, Color.red(c), Color.green(c), Color.blue(c))
            val mid = Color.argb(orb.alpha / 3, Color.red(c), Color.green(c), Color.blue(c))
            paint.shader = RadialGradient(
                cx, cy, rad,
                intArrayOf(inner, mid, Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, rad, paint)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
