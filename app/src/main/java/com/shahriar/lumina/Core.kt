package com.shahriar.lumina

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** All user-facing settings. Every field is wired to a control and persisted. */
data class LuminaSettings(
    val enabled: Boolean = false,
    val wallpaperId: String = "aurora",   // built-in id or "custom"
    val zoom: Float = 1.0f,               // 1.0 .. 2.0
    val dim: Float = 0.28f,               // 0 .. 0.7 wallpaper dim behind glass
    val clockSize: Float = 1.0f,          // 0.7 .. 1.12 of full width
    val glassOpacity: Float = 0.42f,      // 0.1 .. 0.9 white fill inside digits
    val glassBrightness: Float = 0.65f,   // 0 .. 1 brightening inside digits
    val blur: Float = 0.7f,               // 0 .. 1 frosted blur strength
    val tintIndex: Int = 0,
    val hour24: Boolean = true,
    val showDate: Boolean = true,
    val aodIntro: Boolean = true,
    val animSpeed: Float = 1.0f,          // 0.6 .. 1.6
    val lightSweep: Boolean = true,
    val shortcuts: Boolean = true,
    val clockX: Float = 0f,               // -0.25..0.25 of width (editor drag)
    val clockY: Float = 0f,               // -0.25..0.25 of height
    val wallpaperOffsetX: Float = 0f,     // -0.3..0.3 pinch-crop pan
    val wallpaperOffsetY: Float = 0f,
    val tiltEnabled: Boolean = true,
    val tiltSensitivity: Float = 1f,      // 0.3..2
    val refraction: Float = 0.6f,         // 0..1 dynamic-effect refraction
    val dynamicEffect: Int = 1,           // 0 None, 1 Water Drop, 2 Waves, 3 Liquid Glass
    val effectArea: Int = 0,              // 0 Full screen, 1 Custom brush mask
) {
    fun coerced() = copy(
        zoom = zoom.coerceIn(1f, 2f), dim = dim.coerceIn(0f, 0.7f),
        clockSize = clockSize.coerceIn(0.7f, 1.12f),
        glassOpacity = glassOpacity.coerceIn(0.1f, 0.9f),
        glassBrightness = glassBrightness.coerceIn(0f, 1f),
        blur = blur.coerceIn(0f, 1f), tintIndex = tintIndex.coerceIn(0, TINTS.lastIndex),
        animSpeed = animSpeed.coerceIn(0.6f, 1.6f),
        clockX = clockX.coerceIn(-0.25f, 0.25f), clockY = clockY.coerceIn(-0.25f, 0.25f),
        wallpaperOffsetX = wallpaperOffsetX.coerceIn(-0.3f, 0.3f),
        wallpaperOffsetY = wallpaperOffsetY.coerceIn(-0.3f, 0.3f),
        tiltSensitivity = tiltSensitivity.coerceIn(0.3f, 2f),
        refraction = refraction.coerceIn(0f, 1f),
        dynamicEffect = dynamicEffect.coerceIn(0, 3), effectArea = effectArea.coerceIn(0, 1),
    )
    companion object {
        /** Tint colours (ARGB) offered in Customize. Index 0 = clear glass. */
        val TINTS = listOf(
            0x00FFFFFF.toInt(), 0xFF7DD3FC.toInt(), 0xFFC4B5FD.toInt(),
            0xFFF9A8D4.toInt(), 0xFFFDE68A.toInt(), 0xFF6EE7B7.toInt(),
        )
        val TINT_NAMES = listOf("Clear", "Sky", "Violet", "Rose", "Amber", "Mint")
        val EFFECT_NAMES = listOf("None", "Water Drop", "Waves", "Liquid Glass")
    }
}

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("lumina", Context.MODE_PRIVATE)

    fun load(): LuminaSettings = LuminaSettings(
        enabled = prefs.getBoolean("enabled", false),
        wallpaperId = prefs.getString("wallpaperId", "aurora") ?: "aurora",
        zoom = prefs.getFloat("zoom", 1f), dim = prefs.getFloat("dim", 0.28f),
        clockSize = prefs.getFloat("clockSize", 1f),
        glassOpacity = prefs.getFloat("glassOpacity", 0.42f),
        glassBrightness = prefs.getFloat("glassBrightness", 0.65f),
        blur = prefs.getFloat("blur", 0.7f),
        tintIndex = prefs.getInt("tintIndex", 0),
        hour24 = prefs.getBoolean("hour24", true),
        showDate = prefs.getBoolean("showDate", true),
        aodIntro = prefs.getBoolean("aodIntro", true),
        animSpeed = prefs.getFloat("animSpeed", 1f),
        lightSweep = prefs.getBoolean("lightSweep", true),
        shortcuts = prefs.getBoolean("shortcuts", true),
        clockX = prefs.getFloat("clockX", 0f), clockY = prefs.getFloat("clockY", 0f),
        wallpaperOffsetX = prefs.getFloat("wpOffX", 0f), wallpaperOffsetY = prefs.getFloat("wpOffY", 0f),
        tiltEnabled = prefs.getBoolean("tiltEnabled", true),
        tiltSensitivity = prefs.getFloat("tiltSensitivity", 1f),
        refraction = prefs.getFloat("refraction", 0.6f),
        dynamicEffect = prefs.getInt("dynamicEffect", 1),
        effectArea = prefs.getInt("effectArea", 0),
    ).coerced()

    fun save(s: LuminaSettings) {
        val c = s.coerced()
        prefs.edit()
            .putBoolean("enabled", c.enabled).putString("wallpaperId", c.wallpaperId)
            .putFloat("zoom", c.zoom).putFloat("dim", c.dim)
            .putFloat("clockSize", c.clockSize).putFloat("glassOpacity", c.glassOpacity)
            .putFloat("glassBrightness", c.glassBrightness).putFloat("blur", c.blur)
            .putInt("tintIndex", c.tintIndex).putBoolean("hour24", c.hour24)
            .putBoolean("showDate", c.showDate).putBoolean("aodIntro", c.aodIntro)
            .putFloat("animSpeed", c.animSpeed).putBoolean("lightSweep", c.lightSweep)
            .putBoolean("shortcuts", c.shortcuts)
            .putFloat("clockX", c.clockX).putFloat("clockY", c.clockY)
            .putFloat("wpOffX", c.wallpaperOffsetX).putFloat("wpOffY", c.wallpaperOffsetY)
            .putBoolean("tiltEnabled", c.tiltEnabled).putFloat("tiltSensitivity", c.tiltSensitivity)
            .putFloat("refraction", c.refraction).putInt("dynamicEffect", c.dynamicEffect)
            .putInt("effectArea", c.effectArea).apply()
    }
}

/** Pure time formatting — video style: no colon, zero-padded ("0216"). */
object ClockFormat {
    fun time(hour: Int, minute: Int, hour24: Boolean): String {
        val h = if (hour24) hour else when { hour == 0 -> 12; hour > 12 -> hour - 12; else -> hour }
        return "%02d%02d".format(Locale.US, h, minute)
    }
    fun time(now: LocalDateTime, hour24: Boolean) = time(now.hour, now.minute, hour24)
    fun amPm(hour: Int): String = if (hour < 12) "AM" else "PM"
    private val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val dateFmtLong = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)
    fun date(now: LocalDateTime, long: Boolean = false): String =
        now.format(if (long) dateFmtLong else dateFmt)
    /** Milliseconds until the next minute boundary (clock refresh scheduling). */
    fun msToNextMinute(now: LocalDateTime): Long =
        ((60 - now.second) * 1000L - now.nano / 1_000_000L).coerceIn(50L, 60_050L)
}

/** Swipe-up dismiss decision, kept pure for unit tests. */
object GestureLogic {
    /** dragPx is negative when swiping up. Dismiss past 22% of height or a fast fling. */
    fun shouldDismiss(dragPx: Float, heightPx: Float, velocityPxPerSec: Float): Boolean {
        if (heightPx <= 0f) return false
        return dragPx < -heightPx * 0.22f || (dragPx < -heightPx * 0.06f && velocityPxPerSec < -1400f)
    }
    fun clampDrag(dragPx: Float, heightPx: Float): Float =
        max(-heightPx * 0.75f, min(0f, dragPx))
    /** Rubber-band resistance so the sheet feels physical past the threshold. */
    fun resisted(dragPx: Float, heightPx: Float): Float {
        val c = clampDrag(dragPx, heightPx)
        val free = -heightPx * 0.35f
        return if (c >= free) c else free + (c - free) * 0.45f
    }
}

/**
 * Wake-cycle state machine for the trigger service: show Lumina at most once
 * per screen-on cycle, never again after the user has unlocked in that cycle,
 * and reset fully when the screen goes off.
 */
class WakeCycle {
    private var shownThisCycle = false
    private var unlockedThisCycle = false
    var screenOn = false; private set

    /** Returns true when the lock clock should be launched now. */
    fun onScreenOn(enabled: Boolean): Boolean {
        screenOn = true
        if (!enabled || shownThisCycle || unlockedThisCycle) return false
        shownThisCycle = true
        return true
    }
    fun onUserPresent() { unlockedThisCycle = true }
    fun onScreenOff() {
        screenOn = false; shownThisCycle = false; unlockedThisCycle = false
    }
    /** LockActivity finished (swipe/tap) — do not relaunch until next cycle. */
    fun onLockDismissed() { /* shownThisCycle stays true on purpose */ }
}

/**
 * Pure tilt/shake math (fake-sensor unit tested). Accelerometer gravity is
 * low-pass smoothed so motion feels liquid; shake adds an impulse that
 * springs/decays back to rest instead of jittering.
 */
class TiltMath(private val smoothing: Float = 0.12f) {
    var tiltX = 0f; private set   // -1..1, right tilt positive
    var tiltY = 0f; private set   // -1..1, top toward user positive
    var impulse = 0f; private set // 0..~1.5 shake energy, decays
    private var impulseVelocity = 0f
    private var lastMagnitude = 9.81f

    fun onAccelerometer(ax: Float, ay: Float, az: Float) {
        val targetX = (ax / 9.81f).coerceIn(-1f, 1f)
        val targetY = (ay / 9.81f).coerceIn(-1f, 1f)
        tiltX += (targetX - tiltX) * smoothing
        tiltY += (targetY - tiltY) * smoothing
        val magnitude = kotlin.math.sqrt(ax * ax + ay * ay + az * az)
        val jerk = kotlin.math.abs(magnitude - lastMagnitude)
        lastMagnitude = magnitude
        // A real shake deviates strongly from gravity; gentle tilt does not.
        val shake = ((kotlin.math.abs(magnitude - 9.81f) - 2.2f) / 9f).coerceIn(0f, 1f)
        if (shake > 0f || jerk > 6f) {
            impulseVelocity += max(shake, (jerk - 6f) / 18f) * 3.2f
        }
    }
    fun onGyroscope(rx: Float, ry: Float, rz: Float) {
        val spin = kotlin.math.sqrt(rx * rx + ry * ry + rz * rz)
        if (spin > 2.6f) impulseVelocity += (spin - 2.6f) * 0.55f
    }
    /** Advance the impulse spring. dtSeconds ~ frame time. */
    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val stiffness = 42f; val damping = 7.5f
        val accel = -stiffness * impulse - damping * impulseVelocity
        impulseVelocity += accel * dt
        impulse = (impulse + impulseVelocity * dt).coerceIn(0f, 1.6f)
        if (impulse < 0.001f && kotlin.math.abs(impulseVelocity) < 0.01f) {
            impulse = 0f; impulseVelocity = 0f
        }
    }
    /** Wallpaper parallax shift in px for a given surface width. */
    fun parallaxX(widthPx: Float, sensitivity: Float) =
        -tiltX * sensitivity * widthPx * 0.035f
    fun parallaxY(heightPx: Float, sensitivity: Float) =
        tiltY * sensitivity * heightPx * 0.022f
    /** Extra refraction offset inside the glass digits, px. */
    fun refractionX(widthPx: Float, sensitivity: Float, refraction: Float) =
        tiltX * sensitivity * refraction * widthPx * 0.02f
    /** Light-sweep centre 0..1 follows tilt. */
    fun sweepPosition() = (0.5f + tiltX * 0.55f).coerceIn(0f, 1f)
    /** Dynamic-effect amplitude multiplier: calm 1, shaken up to ~3.4. */
    fun effectAmplitude() = 1f + impulse * 1.6f
}

/** Brush-mask geometry, pure for tests. Mask is stored at fixed resolution. */
object MaskLogic {
    const val MASK_W = 360
    const val MASK_H = 640
    fun toMaskX(fractionX: Float) = (fractionX.coerceIn(0f, 1f) * MASK_W)
    fun toMaskY(fractionY: Float) = (fractionY.coerceIn(0f, 1f) * MASK_H)
    /** Brush radius in mask px from the UI slider value (0..1). */
    fun brushRadius(slider: Float) = 14f + slider.coerceIn(0f, 1f) * 86f
    /** Fraction of mask pixels painted (alpha > 0), sampled for speed. */
    fun coverage(pixels: IntArray): Float {
        if (pixels.isEmpty()) return 0f
        var painted = 0; var total = 0
        var i = 0
        while (i < pixels.size) {
            if ((pixels[i] ushr 24) > 0) painted++
            total++; i += 7
        }
        return painted.toFloat() / total
    }
}
