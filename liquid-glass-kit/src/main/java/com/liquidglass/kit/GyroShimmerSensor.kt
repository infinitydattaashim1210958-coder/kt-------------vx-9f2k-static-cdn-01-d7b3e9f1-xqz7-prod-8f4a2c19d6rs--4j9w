package com.liquidglass.kit

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.hypot

/**
 * Provides normalized XY light vector derived from the device's Rotation Vector / Gravity sensor.
 * Read this inside `drawWithContent {}` or `graphicsLayer {}` to avoid triggering recomposition.
 */
val LocalGlassLightDirection = compositionLocalOf<State<Offset>> {
    mutableStateOf(Offset(-0.45f, -0.89f))
}

/**
 * Lifecycle-aware, battery-conscious gyroscope light shimmer tracker.
 *
 * Optimizations:
 *  - Prefers fused [Sensor.TYPE_ROTATION_VECTOR] (fallback: [Sensor.TYPE_GRAVITY]).
 *  - Throttles updates to ~30 Hz (33 ms) — smooth for specular shimmer while slashing CPU wakeups.
 *  - Applies exponential low-pass smoothing to remove micro-jitter.
 *  - Auto-pauses in [Lifecycle.Event.ON_PAUSE] and during Android Power Saver mode.
 */
@Composable
fun rememberGlassLightDirection(
    minUpdateIntervalMs: Long = 33L,
    smoothingFactor: Float = 0.16f
): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val defaultLight = Offset(-0.45f, -0.89f)
    val state = remember { mutableStateOf(defaultLight) }

    DisposableEffect(context, lifecycleOwner) {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager?.isPowerSaveMode == true) {
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose { }
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: return@DisposableEffect onDispose { }

        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var lastEmitNs = 0L
        val minIntervalNs = minUpdateIntervalMs * 1_000_000L
        var currentX = defaultLight.x
        var currentY = defaultLight.y

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val now = event.timestamp
                if (now - lastEmitNs < minIntervalNs) return
                lastEmitNs = now

                val rawX: Float
                val rawY: Float
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    SensorManager.getOrientation(rotMatrix, orientation)
                    // Roll drives horizontal specular shift; pitch drives vertical shift.
                    rawX = (-orientation[2] * 1.4f - 0.35f).coerceIn(-1f, 1f)
                    rawY = (orientation[1] * 1.2f - 0.72f).coerceIn(-1f, 1f)
                } else {
                    rawX = (-event.values[0] / 9.81f - 0.25f).coerceIn(-1f, 1f)
                    rawY = (-event.values[1] / 9.81f - 0.45f).coerceIn(-1f, 1f)
                }

                // Exponential low-pass smoothing + normalize
                currentX += (rawX - currentX) * smoothingFactor
                currentY += (rawY - currentY) * smoothingFactor
                val len = hypot(currentX, currentY).coerceAtLeast(1e-4f)
                state.value = Offset(currentX / len, currentY / len)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    sensorManager.unregisterListener(listener)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensorManager.unregisterListener(listener)
        }
    }

    return state
}
