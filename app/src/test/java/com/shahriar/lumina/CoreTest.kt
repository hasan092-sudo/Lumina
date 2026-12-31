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
        assertEquals(2.5f, s.zoom); assertEquals(0f, s.dim)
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
        // v2.5.1: minimum brush is fine detail (~1.4% of card width),
        // low end truly small, mapping monotonic.
        val minDiameterFraction = MaskLogic.brushRadius(0f) * 2f / MaskLogic.MASK_W
        org.junit.Assert.assertTrue("min brush too big: $minDiameterFraction",
            minDiameterFraction < 0.02f)
        org.junit.Assert.assertTrue(MaskLogic.brushRadius(0.25f) < 8f)
        var prev = 0f
        for (i in 0..10) {
            val r = MaskLogic.brushRadius(i / 10f)
            org.junit.Assert.assertTrue(r > prev); prev = r
        }
        val px = IntArray(700) { if (it % 2 == 0) 0xFF000000.toInt() else 0 }
        org.junit.Assert.assertTrue(MaskLogic.coverage(px) in 0.3f..0.7f)
        org.junit.Assert.assertEquals(0f, MaskLogic.coverage(IntArray(0)), 0.001f)
    }
}

class WiggleEffectsTest {
    @org.junit.Test fun wiggleImpulseWobblesAndSettles() {
        val sim = WiggleSim()
        sim.impulse(1f, 0f, 0.9f)
        var peak = 0f; var signChanges = 0; var lastSign = 0
        repeat(60 * 4) {
            sim.step(1f / 60f, bounciness = 0.7f)
            peak = maxOf(peak, kotlin.math.abs(sim.posX))
            val sign = when { sim.posX > 0.02f -> 1; sim.posX < -0.02f -> -1; else -> 0 }
            if (sign != 0 && lastSign != 0 && sign != lastSign) signChanges++
            if (sign != 0) lastSign = sign
        }
        org.junit.Assert.assertTrue("jelly must visibly deform, peak=$peak", peak > 0.35f)
        org.junit.Assert.assertTrue("must overshoot/wobble, signChanges=$signChanges", signChanges >= 2)
        org.junit.Assert.assertEquals(0f, sim.posX, 0.01f)   // settles to rest
        org.junit.Assert.assertFalse(sim.active)
    }
    @org.junit.Test fun wiggleDirectionAndBounciness() {
        val left = WiggleSim(); left.impulse(-1f, 0.5f, 0.8f)
        repeat(12) { left.step(1f / 60f, 0.7f) }
        org.junit.Assert.assertTrue(left.posX < 0f)          // follows shake direction
        org.junit.Assert.assertTrue(left.posY > 0f)
        fun wobbles(b: Float): Int {
            val sim = WiggleSim(); sim.impulse(1f, 0f, 0.9f)
            var n = 0; var last = 0
            repeat(60 * 5) {
                sim.step(1f / 60f, b)
                val sign = when { sim.posX > 0.03f -> 1; sim.posX < -0.03f -> -1; else -> 0 }
                if (sign != 0 && last != 0 && sign != last) n++
                if (sign != 0) last = sign
            }
            return n
        }
        org.junit.Assert.assertTrue(wobbles(0.95f) > wobbles(0.05f)) // bouncier = more wobbles
    }
    @org.junit.Test fun wigglePullAndRelease() {
        val sim = WiggleSim()
        sim.setPull(0.7f, -0.4f)
        repeat(90) { sim.step(1f / 60f, 0.7f) }
        org.junit.Assert.assertEquals(0.7f, sim.posX, 0.08f) // held pull follows finger
        sim.releasePull()
        var overshot = false
        repeat(60 * 4) { sim.step(1f / 60f, 0.7f); if (sim.posX < -0.05f) overshot = true }
        org.junit.Assert.assertTrue("release must spring past rest", overshot)
        org.junit.Assert.assertEquals(0f, sim.posX, 0.01f)
    }
    @org.junit.Test fun wiggleStrengthAndEnvelope() {
        org.junit.Assert.assertTrue(
            WiggleSim.maxDisplacementPx(1000f, 1f) > WiggleSim.maxDisplacementPx(1000f, 0.2f) * 2)
        org.junit.Assert.assertTrue(WiggleSim.maxDisplacementPx(1000f, 0.72f) in 80f..100f) // video-measured
        // v2.5.8 defaults frame-matched to his video: subject shift
        // ~4% of width, ~1.15 Hz wobble, settles in ~1 s.
        val d = LuminaSettings()
        org.junit.Assert.assertEquals(0.55f, d.refraction, 0.001f)
        org.junit.Assert.assertEquals(0.72f, d.wiggleStrength, 0.001f)
        org.junit.Assert.assertEquals(0.62f, d.wiggleBounciness, 0.001f)
        // Default impulse peak displacement lands in the measured band.
        val sim = WiggleSim(); sim.impulse(1f, 0f, 0.9f)
        var pk = 0f; var crossings = 0; var last = 0
        repeat(60 * 3) { sim.step(1f / 60f, d.wiggleBounciness)
            pk = maxOf(pk, kotlin.math.abs(sim.posX))
            val sign = when { sim.posX > 0.02f -> 1; sim.posX < -0.02f -> -1; else -> 0 }
            if (sign != 0 && last != 0 && sign != last) crossings++
            if (sign != 0) last = sign }
        val dispFrac = pk * WiggleSim.maxDisplacementPx(1000f, d.wiggleStrength) *
            (0.55f + d.refraction * 0.9f) / 1000f
        org.junit.Assert.assertTrue("peak shift frac $dispFrac", dispFrac in 0.03f..0.09f)
        org.junit.Assert.assertTrue("wobble crossings $crossings", crossings in 2..6)
        org.junit.Assert.assertEquals(0f, WiggleSim.envelope(0f, 0.5f), 0.001f)     // edges anchored
        org.junit.Assert.assertTrue(WiggleSim.envelope(0.5f, 0.5f) > 0.9f)
    }
    @org.junit.Test fun wiggleForceProportionalMonotonic() {
        // Gentle force = gentle jelly, hard force = strong jelly (his video).
        fun peak(strength: Float): Float {
            val sim = WiggleSim(); sim.impulse(1f, 0f, strength)
            var pk = 0f
            repeat(60 * 3) { sim.step(1f / 60f, 0.7f)
                pk = maxOf(pk, kotlin.math.abs(sim.posX)) }
            return pk
        }
        val gentle = peak(0.2f); val medium = peak(0.6f); val hard = peak(1.2f)
        org.junit.Assert.assertTrue("gentle $gentle medium $medium hard $hard",
            gentle < medium && medium < hard)
        org.junit.Assert.assertTrue(gentle > 0.03f)   // gentle still moves a little
        org.junit.Assert.assertTrue(hard > gentle * 3f)
        // Sensor force mapping: harder shake -> larger strength, no floor.
        fun shakeStrength(ax: Float, ay: Float, az: Float): Float {
            val m = TiltMath(); repeat(10) { m.onAccelerometer(0f, 9.81f, 0f) }
            m.onAccelerometer(ax, ay, az); return m.consumeShake()
        }
        val soft = shakeStrength(4f, 11f, 1f)
        val strong = shakeStrength(16f, 16f, 10f)
        org.junit.Assert.assertTrue("soft $soft strong $strong", strong > soft)
        org.junit.Assert.assertTrue(soft < 0.5f)
        // Tilt bend proportional to tilt angle, upright neutral.
        org.junit.Assert.assertTrue(
            kotlin.math.abs(WiggleSim.bendX(0.8f, 1f)) >
                kotlin.math.abs(WiggleSim.bendX(0.2f, 1f)))
        org.junit.Assert.assertEquals(0f, WiggleSim.bendY(0.92f, 1f), 0.001f)
    }
    @org.junit.Test fun wiggleIsotropicAllDirections() {
        // v2.5.7: painted area jellies in ALL directions regardless of
        // stroke/shake axis. Horizontal impulse must produce clear
        // vertical (up-down) motion, and vertical impulse clear
        // horizontal motion — stroke direction never constrains axis.
        fun peaks(dirX: Float, dirY: Float): Pair<Float, Float> {
            val sim = WiggleSim(); sim.impulse(dirX, dirY, 0.9f)
            var px = 0f; var py = 0f
            repeat(60 * 3) { sim.step(1f / 60f, 0.82f)
                px = maxOf(px, kotlin.math.abs(sim.posX))
                py = maxOf(py, kotlin.math.abs(sim.posY)) }
            return px to py
        }
        val (hx, hy) = peaks(1f, 0f)   // right-left stroke/shake
        org.junit.Assert.assertTrue("horizontal peak $hx", hx > 0.3f)
        org.junit.Assert.assertTrue("up-down must move too, hy=$hy hx=$hx", hy > hx * 0.35f)
        val (vx, vy) = peaks(0f, 1f)   // up-down stroke/shake
        org.junit.Assert.assertTrue("vertical peak $vy", vy > 0.3f)
        org.junit.Assert.assertTrue("right-left must move too, vx=$vx vy=$vy", vx > vy * 0.35f)
        // Still settles to exact rest (no perpetual cross-axis drift).
        val sim = WiggleSim(); sim.impulse(1f, 0f, 0.9f)
        repeat(60 * 6) { sim.step(1f / 60f, 0.82f) }
        org.junit.Assert.assertEquals(0f, sim.posX, 0.01f)
        org.junit.Assert.assertEquals(0f, sim.posY, 0.01f)
        org.junit.Assert.assertFalse(sim.active)
    }
    @org.junit.Test fun directionalShakeConsumedOnce() {
        val m = TiltMath()
        repeat(10) { m.onAccelerometer(0f, 9.81f, 0f) }
        m.onAccelerometer(16f, 2f, 2f)                       // hard sideways shake
        val s = m.consumeShake()
        org.junit.Assert.assertTrue("shake strength $s", s > 0f)
        org.junit.Assert.assertTrue(m.shakeDirX > 0.5f)      // direction tracked
        org.junit.Assert.assertEquals(0f, m.consumeShake(), 0.001f)
        val calm = TiltMath()
        repeat(60) { calm.onAccelerometer(2f, 9.6f, 0f) }   // gentle tilt: no throw
        org.junit.Assert.assertEquals(0f, calm.consumeShake(), 0.001f)
    }
    @org.junit.Test fun filterMatrices() {
        val id = FilterLogic.matrix(0, 1f)
        org.junit.Assert.assertEquals(1f, id[0], 0.001f)
        val mono = FilterLogic.matrix(3, 1f)
        // Mono rows identical -> grey
        org.junit.Assert.assertEquals(mono[0], mono[5], 0.001f)
        org.junit.Assert.assertEquals(mono[1], mono[6], 0.001f)
        val half = FilterLogic.matrix(3, 0.5f)
        org.junit.Assert.assertTrue(half[0] > mono[0] && half[0] < 1f) // intensity lerps
        val film = FilterLogic.matrix(1, 1f)
        org.junit.Assert.assertTrue(film[4] > 0f)            // lifted blacks
        org.junit.Assert.assertEquals(20, FilterLogic.matrix(7, 0.8f).size)
    }
    @org.junit.Test fun stickerEncodeDecodeRoundTrip() {
        val list = listOf(Sticker(0, 0.25f, 0.4f, 1.2f, 30f), Sticker(8, 0.7f, 0.6f, 0.8f, -45f))
        val back = StickerLogic.decode(StickerLogic.encode(list))
        org.junit.Assert.assertEquals(2, back.size)
        org.junit.Assert.assertEquals(0, back[0].type)
        org.junit.Assert.assertEquals(0.25f, back[0].x, 0.002f)
        org.junit.Assert.assertEquals(8, back[1].type)
        org.junit.Assert.assertEquals(-45f, back[1].rotation, 0.2f)
        org.junit.Assert.assertTrue(StickerLogic.decode("").isEmpty())
        org.junit.Assert.assertTrue(StickerLogic.decode("garbage;;1,2").isEmpty())
    }
    @org.junit.Test fun presetsReallyApply() {
        val base = LuminaSettings()
        val wiggle = Presets.ALL.first { it.name == "Wiggle Pop" }.apply(base)
        org.junit.Assert.assertEquals(4, wiggle.dynamicEffect)
        org.junit.Assert.assertEquals(7, wiggle.filterIndex)
        val flip = Presets.ALL.first { it.name == "Flip Memories" }.apply(base)
        org.junit.Assert.assertEquals(1, flip.wallpaperSource)
        val depth = Presets.ALL.first { it.name == "Depth Portrait" }.apply(base)
        org.junit.Assert.assertTrue(depth.depthEnabled)
        org.junit.Assert.assertEquals(1, depth.effectArea)
        org.junit.Assert.assertEquals(8, Presets.ALL.size)
    }
    @org.junit.Test fun flipLogicThresholdOrderCooldown() {
        val f = FlipLogic(3)
        org.junit.Assert.assertEquals(0, f.onTilt(0.3f, 0.016f, false))  // below threshold
        org.junit.Assert.assertEquals(1, f.onTilt(0.7f, 0.016f, false))  // tilt right -> next
        org.junit.Assert.assertEquals(1, f.index)
        org.junit.Assert.assertEquals(0, f.onTilt(0.7f, 0.016f, false))  // held: no repeat
        repeat(60) { f.onTilt(0f, 0.016f, false) }                        // re-arm + cooldown
        org.junit.Assert.assertEquals(-1, f.onTilt(-0.7f, 0.016f, false))
        org.junit.Assert.assertEquals(0, f.index)
        repeat(60) { f.onTilt(0f, 0.016f, false) }
        org.junit.Assert.assertEquals(-1, f.onTilt(-0.7f, 0.016f, false))
        org.junit.Assert.assertEquals(2, f.index)                         // wraps
        org.junit.Assert.assertEquals(0, FlipLogic(1).onTilt(0.9f, 0.016f, false)) // needs 2+
        org.junit.Assert.assertEquals(0, f.onTilt(0.9f, 0.016f, true))   // animating: locked
    }
    @org.junit.Test fun glintAndDepthMapping() {
        org.junit.Assert.assertTrue(GlintLogic.sheenCentre(0.8f, 0f) > GlintLogic.sheenCentre(-0.8f, 0f))
        org.junit.Assert.assertTrue(
            GlintLogic.sheenStrength(0.9f, 0f, 1f) > GlintLogic.sheenStrength(0f, 0f, 1f))
        org.junit.Assert.assertEquals(0f, GlintLogic.sheenStrength(0.9f, 0f, 0f), 0.001f)
        val bg = kotlin.math.abs(DepthLogic.backgroundShift(0.6f, 1000f, 1f))
        val fg = kotlin.math.abs(DepthLogic.foregroundShift(0.6f, 1000f, 1f))
        org.junit.Assert.assertTrue("foreground must move more: fg=$fg bg=$bg", fg > bg * 2)
    }
    @org.junit.Test fun videoAndPetLogic() {
        org.junit.Assert.assertTrue(VideoLogic.shouldPlay(2, visible = true, hasVideo = true))
        org.junit.Assert.assertFalse(VideoLogic.shouldPlay(2, visible = false, hasVideo = true))
        org.junit.Assert.assertFalse(VideoLogic.shouldPlay(0, visible = true, hasVideo = true))
        org.junit.Assert.assertFalse(VideoLogic.meshEffectsAvailable(2))
        org.junit.Assert.assertTrue(VideoLogic.meshEffectsAvailable(1))
        org.junit.Assert.assertEquals("sleepy", PetLogic.pose(23, false, 0f))
        org.junit.Assert.assertEquals("charging", PetLogic.pose(12, true, 0f))
        org.junit.Assert.assertEquals("startled", PetLogic.pose(12, true, 0.8f))
        org.junit.Assert.assertEquals("idle", PetLogic.pose(12, false, 0f))
    }
    @org.junit.Test fun newSettingsCoercedAndDefaults() {
        val d = LuminaSettings()
        org.junit.Assert.assertEquals(4, d.dynamicEffect)     // Wiggle default
        org.junit.Assert.assertTrue(d.wiggleStrength >= 0.7f) // obvious by default
        val c = LuminaSettings(wiggleStrength = 9f, filterIndex = 99, wallpaperSource = 9,
            flipCount = 99, aodStyle = 9, customText = "x".repeat(80)).coerced()
        org.junit.Assert.assertEquals(1f, c.wiggleStrength)
        org.junit.Assert.assertEquals(LuminaSettings.FILTER_NAMES.lastIndex, c.filterIndex)
        org.junit.Assert.assertEquals(2, c.wallpaperSource)
        org.junit.Assert.assertEquals(4, c.flipCount)
        org.junit.Assert.assertEquals(40, c.customText.length)
    }
}
