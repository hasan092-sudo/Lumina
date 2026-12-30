package com.shahriar.lumina

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext

/** Live tilt state snapshot for rendering. */
class TiltSnapshot {
    var tiltX by mutableFloatStateOf(0f)
    var tiltY by mutableFloatStateOf(0f)
    var impulse by mutableFloatStateOf(0f)
    var phase by mutableFloatStateOf(0f)   // seconds, drives waves/drops
    var sensorAvailable by mutableStateOf(false)
}

/**
 * Registers accelerometer + gyroscope only while this composable is on
 * screen (battery), unregisters on dispose/pause. A frame loop advances the
 * impulse spring and effect phase. When [enabled] is false or no sensor
 * exists, values stay at rest — the clock still renders normally.
 */
@Composable
fun rememberTilt(enabled: Boolean, animateEffect: Boolean): TiltSnapshot {
    val context = LocalContext.current
    val snapshot = remember { TiltSnapshot() }
    val math = remember { TiltMath() }

    DisposableEffect(enabled) {
        if (!enabled) {
            snapshot.tiltX = 0f; snapshot.tiltY = 0f; snapshot.impulse = 0f
            return@DisposableEffect onDispose { }
        }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        snapshot.sensorAvailable = accel != null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER ->
                        math.onAccelerometer(event.values[0], event.values[1], event.values[2])
                    Sensor.TYPE_GYROSCOPE ->
                        math.onGyroscope(event.values[0], event.values[1], event.values[2])
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && accel != null) {
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
            if (gyro != null) sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { sm?.unregisterListener(listener) }
    }

    LaunchedEffect(enabled, animateEffect) {
        if (!enabled && !animateEffect) return@LaunchedEffect
        var last = 0L
        var phaseAccum = 0f
        while (true) {
            withFrameNanos { frame ->
                if (last != 0L) {
                    val dt = (frame - last) / 1_000_000_000f
                    math.step(dt)
                    // Publish phase at ~30 fps: smooth effect, half the redraws.
                    if (animateEffect) {
                        phaseAccum += dt
                        if (phaseAccum >= 0.033f) {
                            snapshot.phase += phaseAccum
                            phaseAccum = 0f
                        }
                    }
                }
                last = frame
                // Only publish when meaningfully changed to avoid needless redraws.
                if (kotlin.math.abs(snapshot.tiltX - math.tiltX) > 0.0015f) snapshot.tiltX = math.tiltX
                if (kotlin.math.abs(snapshot.tiltY - math.tiltY) > 0.0015f) snapshot.tiltY = math.tiltY
                if (kotlin.math.abs(snapshot.impulse - math.impulse) > 0.004f) snapshot.impulse = math.impulse
            }
        }
    }
    return snapshot
}
