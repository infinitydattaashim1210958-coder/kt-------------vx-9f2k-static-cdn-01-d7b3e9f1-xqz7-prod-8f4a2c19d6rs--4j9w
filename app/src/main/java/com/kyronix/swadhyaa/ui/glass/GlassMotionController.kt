package com.kyronix.swadhyaa.ui.glass

import android.content.Context
import android.view.animation.Interpolator
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-dependency damped harmonic spring motion controller.
 * Avoids adding androidx.dynamicanimation while delivering controlled, iOS-inspired
 * spring feel that respects [MotionPreset] and Android reduced-motion settings.
 */
object GlassMotionController {

    data class SpringSpec(
        val dampingRatio: Float,
        val stiffness: Float,
        val durationMs: Long
    )

    val pressSpec = SpringSpec(dampingRatio = 0.78f, stiffness = 520f, durationMs = 110L)
    val releaseSpec = SpringSpec(dampingRatio = 0.62f, stiffness = 360f, durationMs = 260L)
    val selectionSpec = SpringSpec(dampingRatio = 0.72f, stiffness = 380f, durationMs = 240L)
    val morphSpec = SpringSpec(dampingRatio = 0.76f, stiffness = 320f, durationMs = 280L)
    val barCompressionSpec = SpringSpec(dampingRatio = 0.85f, stiffness = 340f, durationMs = 220L)
    val drawerSpec = SpringSpec(dampingRatio = 0.88f, stiffness = 300f, durationMs = 260L)

    /** Returns an [Interpolator] approximating a physical damped spring. */
    fun springInterpolator(spec: SpringSpec, preset: MotionPreset = ArtefactGlassSettings.motionPreset): Interpolator {
        val damping = (spec.dampingRatio * (1.28f - preset.bounce * 0.56f)).coerceIn(0.42f, 1.0f)
        val omega = sqrt(spec.stiffness.coerceAtLeast(60f))
        return Interpolator { input ->
            val x = input.coerceIn(0f, 1f)
            if (x == 0f || x == 1f) return@Interpolator x
            val t = x * (spec.durationMs / 1000f) * 1.9f
            if (damping < 0.999f) {
                val omegaD = omega * sqrt(1f - damping * damping)
                val decay = exp(-damping * omega * t)
                val c = cos(omegaD * t)
                val s = sin(omegaD * t)
                (1f - decay * (c + (damping * omega / omegaD) * s)).toFloat()
            } else {
                val decay = exp(-omega * t)
                (1f - decay * (1f + omega * t)).toFloat()
            }
        }
    }

    fun effectiveDuration(context: Context, baseMs: Long, preset: MotionPreset = ArtefactGlassSettings.motionPreset): Long {
        if (GlassPerformanceController.isReducedMotion(context)) return 0L
        return (baseMs / preset.speed.coerceAtLeast(0.4f)).toLong().coerceIn(60L, 600L)
    }

    fun pressScale(context: Context, preset: MotionPreset = ArtefactGlassSettings.motionPreset): Float {
        if (GlassPerformanceController.isReducedMotion(context)) return 0.99f
        return preset.pressScale.coerceIn(0.92f, 0.99f)
    }
}
