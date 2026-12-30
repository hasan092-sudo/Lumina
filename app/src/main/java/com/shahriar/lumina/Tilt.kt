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

/** Live tilt + wiggle state snapshot for rendering. */
class TiltSnapshot {
    var tiltX by mutableFloatStateOf(0f)
    var tiltY by mutableFloatStateOf(0f)
    var impulse by mutableFloatStateOf(0f)
    var phase by mutableFloatStateOf(0f)   // seconds, drives waves/drops/glow/pet
    var sensorAvailable by mutableStateOf(false)
    var wiggleX by mutableFloatStateOf(0f) // jelly spring position, ~-1..1
    var wiggleY by mutableFloatStateOf(0f)
    val wiggle = WiggleSim()
    var bounciness = 0.7f
    var sensitivity = 1f
    /** Wakes the frame loop from true idle (no polling, no battery cost). */
    val wake = kotlinx.coroutines.channels.Channel<Unit>(
        kotlinx.coroutines.channels.Channel.CONFLATED)
    /** Editor "Test wiggle": real synthetic impulse into the same spring. */
    fun testWiggle() { wiggle.testImpulse(); wake.trySend(Unit) }
    /** Touch-drag pulls the jelly; release springs back with overshoot. */
    fun pullWiggle(x: Float, y: Float) { wiggle.setPull(x, y); wake.trySend(Unit) }
    fun releaseWiggle() = wiggle.releasePull()
}

/**
 * Registers accelerometer + gyroscope only while this composable is on
 * screen (battery), unregisters on dispose/pause. A frame loop advances the
 * impulse spring, the Wiggle jelly spring and the effect phase. Directional
 * shakes throw the jelly; holding the phone tilted bends it gently.
 */
@Composable
fun rememberTilt(
    enabled: Boolean,
    animateEffect: Boolean,
    wiggleBounciness: Float = 0.7f,
    tiltSensitivity: Float = 1f,
): TiltSnapshot {
    val context = LocalContext.current
    val snapshot = remember { TiltSnapshot() }
    val math = remember { TiltMath() }
    snapshot.bounciness = wiggleBounciness
    snapshot.sensitivity = tiltSensitivity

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
        var last = 0L
        var phaseAccum = 0f
        while (true) {
            // Nothing moving and no sensors: poll slowly so a "Test wiggle"
            // impulse or touch pull still animates, without burning frames.
            if (!enabled && !animateEffect && !snapshot.wiggle.active) {
                last = 0L
                snapshot.wake.receive()   // true idle until Test wiggle / pull
                continue
            }
            withFrameNanos { frame ->
                if (last != 0L) {
                    val dt = ((frame - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    math.step(dt)
                    // Directional shake -> throw the jelly that way.
                    val shake = math.consumeShake()
                    if (shake > 0f) {
                        snapshot.wiggle.impulse(
                            math.shakeDirX, math.shakeDirY,
                            shake * snapshot.sensitivity.coerceIn(0.4f, 1.6f))
                    }
                    val bendX = if (enabled) math.tiltX * 0.16f * snapshot.sensitivity else 0f
                    val bendY = if (enabled) -math.tiltY * 0.10f * snapshot.sensitivity else 0f
                    snapshot.wiggle.step(dt, snapshot.bounciness, bendX, bendY)
                    if (animateEffect) {
                        phaseAccum += dt
                        if (phaseAccum >= 0.033f) {
                            snapshot.phase += phaseAccum
                            phaseAccum = 0f
                        }
                    }
                }
                last = frame
                if (kotlin.math.abs(snapshot.tiltX - math.tiltX) > 0.0015f) snapshot.tiltX = math.tiltX
                if (kotlin.math.abs(snapshot.tiltY - math.tiltY) > 0.0015f) snapshot.tiltY = math.tiltY
                if (kotlin.math.abs(snapshot.impulse - math.impulse) > 0.004f) snapshot.impulse = math.impulse
                // Wiggle publishes every frame while moving (smooth jelly),
                // and snaps to exact rest so redraws stop when settled.
                val wx = snapshot.wiggle.posX; val wy = snapshot.wiggle.posY
                if (kotlin.math.abs(snapshot.wiggleX - wx) > 0.0008f) snapshot.wiggleX = wx
                if (kotlin.math.abs(snapshot.wiggleY - wy) > 0.0008f) snapshot.wiggleY = wy
            }
        }
    }
    return snapshot
}
