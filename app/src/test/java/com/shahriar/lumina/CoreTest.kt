package com.shahriar.lumina

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CoreTest {
    @Test fun time24VideoStyle() {
        assertEquals("0216", ClockFormat.time(2, 16, true))
        assertEquals("0000", ClockFormat.time(0, 0, true))
        assertEquals("2359", ClockFormat.time(23, 59, true))
    }
    @Test fun time12Hour() {
        assertEquals("1216", ClockFormat.time(0, 16, false))
        assertEquals("0216", ClockFormat.time(14, 16, false))
        assertEquals("1200", ClockFormat.time(12, 0, false))
        assertEquals("AM", ClockFormat.amPm(2)); assertEquals("PM", ClockFormat.amPm(14))
    }
    @Test fun dateFormats() {
        val t = LocalDateTime.of(2026, 12, 30, 2, 16)
        assertEquals("Wed, Dec 30", ClockFormat.date(t))
        assertEquals("Wednesday, December 30", ClockFormat.date(t, long = true))
    }
    @Test fun msToNextMinuteInRange() {
        val ms = ClockFormat.msToNextMinute(LocalDateTime.of(2026, 1, 1, 2, 16, 30))
        assertTrue(ms in 29_000..31_000)
    }
    @Test fun settingsCoerced() {
        val s = LuminaSettings(zoom = 9f, dim = -1f, clockSize = 0.1f, tintIndex = 99, animSpeed = 9f).coerced()
        assertEquals(2f, s.zoom); assertEquals(0f, s.dim)
        assertEquals(0.7f, s.clockSize); assertEquals(LuminaSettings.TINTS.lastIndex, s.tintIndex)
        assertEquals(1.6f, s.animSpeed)
    }
    @Test fun gestureDismissThresholds() {
        assertTrue(GestureLogic.shouldDismiss(-300f, 1000f, 0f))          // past 22%
        assertFalse(GestureLogic.shouldDismiss(-100f, 1000f, 0f))         // small drag springs back
        assertTrue(GestureLogic.shouldDismiss(-100f, 1000f, -2000f))      // fast fling
        assertFalse(GestureLogic.shouldDismiss(50f, 1000f, -3000f))       // downward never dismisses
        assertFalse(GestureLogic.shouldDismiss(-300f, 0f, 0f))            // degenerate height
    }
    @Test fun gestureClampAndResist() {
        assertEquals(0f, GestureLogic.clampDrag(100f, 1000f))
        assertEquals(-750f, GestureLogic.clampDrag(-900f, 1000f))
        val resisted = GestureLogic.resisted(-700f, 1000f)
        assertTrue(resisted > -700f && resisted < -350f)                   // rubber band
        assertEquals(-200f, GestureLogic.resisted(-200f, 1000f))          // free zone untouched
    }
    @Test fun wakeCycleOncePerCycle() {
        val c = WakeCycle()
        assertFalse(c.onScreenOn(enabled = false))                        // disabled: never
        c.onScreenOff()
        assertTrue(c.onScreenOn(enabled = true))                          // first wake shows
        assertFalse(c.onScreenOn(enabled = true))                         // no stacking
        c.onLockDismissed()
        assertFalse(c.onScreenOn(enabled = true))                         // dismissed: no relaunch
        c.onScreenOff()
        assertTrue(c.onScreenOn(enabled = true))                          // next cycle shows again
    }
    @Test fun wakeCycleUnlockSuppresses() {
        val c = WakeCycle()
        assertTrue(c.onScreenOn(enabled = true))
        c.onUserPresent()                                                 // user unlocked
        assertFalse(c.onScreenOn(enabled = true))                         // never reappear this cycle
        c.onScreenOff()
        assertTrue(c.onScreenOn(enabled = true))
    }
    @Test fun builtinWallpapersOriginalAndComplete() {
        assertTrue(BUILTIN_WALLPAPERS.size >= 4)
        assertEquals(BUILTIN_WALLPAPERS.size, BUILTIN_WALLPAPERS.map { it.id }.toSet().size)
    }
}

class TiltAndMaskTest {
    @org.junit.Test fun tiltSmoothingAndOffsets() {
        val m = TiltMath()
        repeat(60) { m.onAccelerometer(6f, 0f, 7.7f) }   // steady right tilt
        org.junit.Assert.assertTrue(m.tiltX > 0.45f)
        org.junit.Assert.assertTrue(m.parallaxX(1000f, 1f) < 0f)       // wallpaper shifts opposite
        org.junit.Assert.assertTrue(m.refractionX(1000f, 1f, 0.6f) > 0f)
        org.junit.Assert.assertTrue(m.sweepPosition() > 0.5f)
        val calm = TiltMath(); repeat(60) { calm.onAccelerometer(0f, 9.81f, 0f) }
        org.junit.Assert.assertTrue(kotlin.math.abs(calm.tiltX) < 0.02f)
        org.junit.Assert.assertEquals(1f, calm.effectAmplitude(), 0.001f)
    }
    @org.junit.Test fun shakeImpulseSpringsBack() {
        val m = TiltMath()
        repeat(10) { m.onAccelerometer(0f, 9.81f, 0f) }
        m.onAccelerometer(14f, 14f, 14f)                  // hard shake
        m.onGyroscope(4f, 0f, 0f)
        repeat(8) { m.step(1f / 60f) }
        org.junit.Assert.assertTrue("impulse should rise on shake", m.impulse > 0.05f)
        org.junit.Assert.assertTrue(m.effectAmplitude() > 1.05f)
        repeat(600) { m.step(1f / 60f) }                  // settles, no jitter forever
        org.junit.Assert.assertEquals(0f, m.impulse, 0.001f)
    }
    @org.junit.Test fun gentleTiltDoesNotTriggerShake() {
        val m = TiltMath()
        repeat(120) { m.onAccelerometer(3f, 9.3f, 1f); m.step(1f / 60f) }
        org.junit.Assert.assertEquals(0f, m.impulse, 0.001f)
    }
    @org.junit.Test fun maskLogic() {
        org.junit.Assert.assertEquals(180f, MaskLogic.toMaskX(0.5f), 0.01f)
        org.junit.Assert.assertEquals(0f, MaskLogic.toMaskY(-1f), 0.01f)
        org.junit.Assert.assertTrue(MaskLogic.brushRadius(1f) > MaskLogic.brushRadius(0f))
        val px = IntArray(700) { if (it % 2 == 0) 0xFF000000.toInt() else 0 }
        org.junit.Assert.assertTrue(MaskLogic.coverage(px) in 0.3f..0.7f)
        org.junit.Assert.assertEquals(0f, MaskLogic.coverage(IntArray(0)), 0.001f)
    }
}
