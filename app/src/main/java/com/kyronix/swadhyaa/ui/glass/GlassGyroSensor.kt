package com.kyronix.swadhyaa.ui.glass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import kotlin.math.hypot

/**
 * Shared, lifecycle-aware, battery-conscious gyroscope light direction tracker.
 *
 * Adapted from `liquid-glass-kit/GyroShimmerSensor.kt` for native Android Views:
 *  - Only active when the user has opted into Liquid Glass AND gyro lighting is enabled.
 *  - Single shared SensorEventListener across all glass surfaces (zero duplicate sensors).
 *  - Prefers fused [Sensor.TYPE_ROTATION_VECTOR] with fallback to [Sensor.TYPE_GRAVITY].
 *  - Throttles updates to ~30 Hz (33 ms) with exponential low-pass smoothing.
 *  - Remaps axes for screen rotation (0°, 90°, 180°, 270°).
 *  - Auto-pauses when no listeners are active or during Power Saver / reduced motion.
 */
object GlassGyroSensor {

    fun interface Listener {
        fun onLightDirectionChanged(x: Float, y: Float)
    }

    const val DEFAULT_LIGHT_X = -0.45f
    const val DEFAULT_LIGHT_Y = -0.89f
    private const val MIN_INTERVAL_NS = 33_000_000L // ~30 Hz cap
    private const val SMOOTHING = 0.16f

    @Volatile
    var currentX: Float = DEFAULT_LIGHT_X
        private set

    @Volatile
    var currentY: Float = DEFAULT_LIGHT_Y
        private set

    private val listeners = linkedSetOf<Listener>()
    private var appContext: Context? = null
    private var sensorManager: SensorManager? = null
    private var activeSensor: Sensor? = null
    private var registered = false

    private val rotMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var lastEmitNs = 0L

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!ArtefactGlassSettings.liquidGlassEnabled || !ArtefactGlassSettings.gyroEnabled) {
                stopInternal()
                return
            }
            val now = event.timestamp
            if (now - lastEmitNs < MIN_INTERVAL_NS) return
            lastEmitNs = now

            val ctx = appContext
            val rotation = if (ctx != null) displayRotation(ctx) else Surface.ROTATION_0

            val rawX: Float
            val rawY: Float
            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                val (axisX, axisY) = remapAxes(rotation)
                SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)
                SensorManager.getOrientation(remappedMatrix, orientation)
                rawX = (-orientation[2] * 1.35f - 0.32f).coerceIn(-1f, 1f)
                rawY = (orientation[1] * 1.15f - 0.72f).coerceIn(-1f, 1f)
            } else {
                val gx = event.values[0]
                val gy = event.values[1]
                val (rx, ry) = when (rotation) {
                    Surface.ROTATION_90 -> -gy to gx
                    Surface.ROTATION_180 -> -gx to -gy
                    Surface.ROTATION_270 -> gy to -gx
                    else -> gx to gy
                }
                rawX = (-rx / 9.81f - 0.25f).coerceIn(-1f, 1f)
                rawY = (-ry / 9.81f - 0.45f).coerceIn(-1f, 1f)
            }

            // Exponential low-pass smoothing + normalize
            var nx = currentX + (rawX - currentX) * SMOOTHING
            var ny = currentY + (rawY - currentY) * SMOOTHING
            val len = hypot(nx, ny).coerceAtLeast(1e-4f)
            nx /= len
            ny /= len
            currentX = nx
            currentY = ny

            for (listener in listeners.toList()) {
                listener.onLightDirectionChanged(nx, ny)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun register(context: Context, listener: Listener) {
        appContext = context.applicationContext
        listeners.add(listener)
        listener.onLightDirectionChanged(currentX, currentY)
        updateRegistration()
    }

    fun unregister(listener: Listener) {
        listeners.remove(listener)
        if (listeners.isEmpty()) {
            stopInternal()
        }
    }

    fun refreshState(context: Context) {
        appContext = context.applicationContext
        updateRegistration()
    }

    fun pause() {
        stopInternal()
    }

    fun resume(context: Context) {
        appContext = context.applicationContext
        updateRegistration()
    }

    private fun updateRegistration() {
        val ctx = appContext ?: return
        val allowed = ArtefactGlassSettings.liquidGlassEnabled &&
            ArtefactGlassSettings.gyroEnabled &&
            ArtefactGlassSettings.glassPreset != GlassPreset.LITE &&
            !GlassPerformanceController.isReducedMotion(ctx) &&
            listeners.isNotEmpty()

        if (!allowed) {
            stopInternal()
            currentX = DEFAULT_LIGHT_X
            currentY = DEFAULT_LIGHT_Y
            for (listener in listeners.toList()) {
                listener.onLightDirectionChanged(currentX, currentY)
            }
            return
        }

        if (registered) return
        val sm = sensorManager ?: (ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
            ?.also { sensorManager = it }
            ?: return
        val sensor = activeSensor ?: (sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GRAVITY))
            ?.also { activeSensor = it }
            ?: return

        registered = runCatching {
            sm.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }.getOrDefault(false)
    }

    private fun stopInternal() {
        if (!registered) return
        runCatching { sensorManager?.unregisterListener(sensorListener) }
        registered = false
    }

    private fun remapAxes(rotation: Int): Pair<Int, Int> = when (rotation) {
        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
    }

    @Suppress("DEPRECATION")
    private fun displayRotation(context: Context): Int = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_0
        } else {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    }.getOrDefault(Surface.ROTATION_0)
}
