package com.shahriar.lumina

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneUiTest {
    @Test fun framingCoverFillsScreenNoBlurBands() {
        // v2.5.5: picture COVERS the screen — no letterbox blur bands
        // top/bottom in editor or wallpaper, any aspect.
        for ((bw, bh) in listOf(900 to 1600, 1600 to 900, 1000 to 1000, 720 to 1280)) {
            val r = Framing.rect(bw, bh, 1080f, 2400f, 1f, 0f, 0f, fitWhole = false)
            assertTrue("$bw x $bh must cover", r.left <= 0.5f && r.right >= 1079.5f &&
                r.top <= 0.5f && r.bottom >= 2399.5f)
            assertEquals(bw.toFloat() / bh, r.width() / r.height(), 0.01f)
        }
        // Pan/parallax clamped: never opens an edge gap.
        val panned = Framing.rect(900, 1600, 1080f, 2400f, 1f, 500f, -500f, fitWhole = false)
        assertTrue(panned.left <= 0f && panned.right >= 1080f &&
            panned.top <= 0f && panned.bottom >= 2400f)
        // Pinch zoom enlarges beyond cover.
        val zoomed = Framing.rect(900, 1600, 1080f, 2400f, 1.5f, 0f, 0f, fitWhole = false)
        assertTrue(zoomed.width() > 1080f)
        assertTrue(!Framing.fitsWhole(LuminaSettings(wallpaperId = "custom")))
    }

    @Test fun paletteSuggestAndGenerativeAreReal() {
        val bmp = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(200, 40, 60))
        val colors = Palette.extract(bmp)
        assertTrue(colors.isNotEmpty())
        assertEquals(Color.WHITE, Palette.adaptiveColor(
            Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
                .apply { eraseColor(Color.BLACK) }))
        val suggested = Palette.suggest(LuminaSettings(), bmp)
        assertEquals(7, suggested.clockColorIndex)
        assertEquals(1, suggested.frameShape)
        LuminaSettings.GENERATIVE_NAMES.indices.forEach { theme ->
            val art = Generative.generate(theme)
            assertEquals(720, art.width); assertEquals(1280, art.height)
        }
    }

    @Test fun oneUiSettingsPersistRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(context)
        val s = LuminaSettings(clockStyle = 3, clockFont = 2, clockWeight = 0.4f,
            clockColorIndex = 7, clockTransparency = 0.3f, adaptiveClock = false,
            widgets = "music,battery,photo", nowBar = false, shortcutLeft = 2,
            shortcutRight = 3, frameShape = 2, variation = 2, dynamicLock = true,
            ambientWeather = 2, ambientTone = true, generativeTheme = 4,
            aodTapShow = true, notifStyle = 3, aodBattery = false,
            timerEndMs = 123456L, materialStyle = 0, glowAccents = false,
            vibrantWidgets = false, wallpaperId = "generative")
        store.save(s)
        val loaded = store.load()
        assertEquals(3, loaded.clockStyle); assertEquals(2, loaded.clockFont)
        assertEquals("music,battery,photo", loaded.widgets)
        assertEquals(2, loaded.shortcutLeft); assertEquals(3, loaded.shortcutRight)
        assertEquals(2, loaded.frameShape); assertTrue(loaded.dynamicLock)
        assertEquals(2, loaded.ambientWeather); assertEquals(4, loaded.generativeTheme)
        assertTrue(loaded.aodTapShow); assertEquals(3, loaded.notifStyle)
        assertEquals(123456L, loaded.timerEndMs); assertEquals(0, loaded.materialStyle)
        assertEquals("generative", loaded.wallpaperId)
    }

    @Test fun cleanWallpaperDefaultsOptInOnly() {
        // v2.1: wallpaper = clean picture+effect; phone's own clock runs.
        val d = LuminaSettings()
        assertTrue(!d.lockClock && !d.wallpaperClock && !d.wallpaperWidgets &&
            !d.wallpaperShortcuts && !d.wallpaperNowBar)
        assertTrue(d.widgets.isBlank() && !d.nowBar && !d.shortcuts)
        assertTrue(!d.lockChromeOn)
        assertTrue(d.copy(lockClock = true).lockChromeOn)
        assertTrue(d.copy(widgets = "battery").lockChromeOn)
        // Toggle-on persists.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(context)
        store.save(d.copy(wallpaperClock = true, lockClock = true))
        val loaded = store.load()
        assertTrue(loaded.wallpaperClock && loaded.lockClock)
        store.save(d)
    }

    @Test fun corruptSavedStateNeverCrashesLoad() {
        // v2.5.1 crash fix: type-mismatched prefs, corrupt mask and
        // corrupt custom photo must fall back, never exit the app.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = context.getSharedPreferences("lumina", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("zoom", "not-a-float").putString("mediaRev", "x")
            .putInt("wallpaperId", 42).commit()
        val loaded = SettingsStore(context).load() // must not throw
        org.junit.Assert.assertTrue(loaded.zoom in 1f..2f)
        prefs.edit().clear().commit()

        val maskFile = WallpaperStore.maskFile(context, "corrupt-test")
        maskFile.writeBytes(ByteArray(2048) { 0x55 })
        val mask = WallpaperStore.loadMask(context, "corrupt-test")
        org.junit.Assert.assertEquals(MaskLogic.MASK_W, mask.width)
        org.junit.Assert.assertEquals(MaskLogic.MASK_H, mask.height)
        maskFile.delete()

        WallpaperStore.customFile(context).writeBytes(ByteArray(4096) { 0x33 })
        val bmp = WallpaperStore.bitmap(context,
            LuminaSettings(wallpaperId = "custom", mediaRev = 999999L))
        org.junit.Assert.assertTrue(bmp.width > 0 && bmp.height > 0)
        WallpaperStore.customFile(context).delete()
    }

    @Test fun bigImageImportKeepsOriginalAndNeverCrashes() {
        // v2.5.2: any-size upload; stored file = original byte-for-byte
        // (same dimensions, same quality), display decode capped.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Sample math for a huge 12000x9000 image fits the display cap.
        val s = WallpaperStore.sampleSizeFor(12000, 9000)
        assertTrue(12000 / s <= 1440 && 9000 / s <= 2560)
        // Real large photo: stored bytes identical to source bytes.
        val src = java.io.File(context.cacheDir, "big-src.jpg")
        val big = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
        big.eraseColor(Color.rgb(20, 120, 200))
        src.outputStream().use { big.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        big.recycle()
        assertTrue(WallpaperStore.saveCustom(context, android.net.Uri.fromFile(src)))
        val stored = WallpaperStore.customFile(context)
        assertTrue("original preserved byte-for-byte",
            src.readBytes().contentEquals(stored.readBytes()))
        val bounds = android.graphics.BitmapFactory.Options()
            .apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(stored.absolutePath, bounds)
        assertEquals(4000, bounds.outWidth); assertEquals(3000, bounds.outHeight)
        // Display bitmap is capped to screen size, no OOM.
        val disp = WallpaperStore.bitmap(context,
            LuminaSettings(wallpaperId = "custom", mediaRev = 424242L))
        assertTrue(disp.width <= 1440 && disp.height <= 2560)
        // Corrupt file: clear failure, previous picture untouched.
        val bad = java.io.File(context.cacheDir, "bad.jpg")
        bad.writeBytes(ByteArray(8192) { 0x41 })
        val before = stored.readBytes()
        assertTrue(!WallpaperStore.saveCustom(context, android.net.Uri.fromFile(bad)))
        assertTrue(before.contentEquals(stored.readBytes()))
        src.delete(); bad.delete(); stored.delete()
    }

    @Test fun repeatImportsAlwaysWork() {
        // v2.5.3: second/tenth upload after background/process death
        // was refused or crashed. Import A -> B -> A, all byte-identical,
        // display bitmap always the latest picture.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun makePic(name: String, color: Int): java.io.File {
            val f = java.io.File(context.cacheDir, name)
            val b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
            b.eraseColor(color)
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            b.recycle(); return f
        }
        val a = makePic("rep-a.jpg", Color.rgb(220, 30, 30))
        val bPic = makePic("rep-b.jpg", Color.rgb(30, 30, 220))
        // Leftover temp from a killed process must not block imports.
        java.io.File(context.filesDir, "wallpaper.jpg.tmp").writeBytes(ByteArray(64))
        var rev = 500000L
        for (src in listOf(a, bPic, a, bPic)) {
            assertTrue(WallpaperStore.saveCustom(context, android.net.Uri.fromFile(src)))
            assertTrue("original preserved byte-for-byte",
                src.readBytes().contentEquals(WallpaperStore.customFile(context).readBytes()))
            val disp = WallpaperStore.bitmap(context,
                LuminaSettings(wallpaperId = "custom", mediaRev = ++rev))
            val px = disp.getPixel(disp.width / 2, disp.height / 2)
            val expectRed = src === a
            assertTrue("latest picture shown",
                if (expectRed) Color.red(px) > 150 && Color.blue(px) < 100
                else Color.blue(px) > 150 && Color.red(px) < 100)
        }
        // Simulated process death: fresh store load, import still works
        // and mediaRev keeps advancing from persisted state.
        val store = SettingsStore(context)
        val before = store.load()
        assertTrue(WallpaperStore.saveCustom(context, android.net.Uri.fromFile(a)))
        val next = PhotoApply.applied(store.load())
        store.save(next)
        assertEquals(before.mediaRev + 1, SettingsStore(context).load().mediaRev)
        assertEquals("custom", SettingsStore(context).load().wallpaperId)
        a.delete(); bPic.delete(); WallpaperStore.customFile(context).delete()
    }

    @Test fun selfHealRecoversPoisonedSavedState() {
        // v2.5.3: corrupt saved picture/mask crashed every fresh tap.
        // Upgrade must recover without clearing data.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(context)
        store.save(LuminaSettings(wallpaperId = "custom", mediaRev = 777L))
        WallpaperStore.customFile(context).writeBytes(ByteArray(8192) { 0x41 })
        WallpaperStore.maskFile(context, "custom").writeBytes(ByteArray(999999) { 0x55 })
        assertTrue(WallpaperStore.selfHeal(context))
        assertTrue(!WallpaperStore.customFile(context).exists())
        assertTrue(!WallpaperStore.maskFile(context, "custom").exists())
        val healed = SettingsStore(context).load()
        assertEquals("aurora", healed.wallpaperId)
        assertEquals(778L, healed.mediaRev)
        // Bitmap load after heal is clean, and a fresh import works.
        assertTrue(WallpaperStore.bitmap(context, healed).width > 0)
        val src = java.io.File(context.cacheDir, "heal-src.jpg")
        val b = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.GREEN)
        src.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        b.recycle()
        assertTrue(WallpaperStore.saveCustom(context, android.net.Uri.fromFile(src)))
        assertTrue(src.readBytes().contentEquals(
            WallpaperStore.customFile(context).readBytes()))
        src.delete(); WallpaperStore.customFile(context).delete()
        context.filesDir.listFiles { f -> f.name.contains(".bad-") }?.forEach { it.delete() }
    }

    @Test fun labelStickersAndPresetsExist() {
        assertTrue(StickerLogic.NAMES.contains("Label: Love"))
        val decoded = StickerLogic.decode("10,0.5,0.5,1.0,0.0")
        assertEquals(10, decoded.first().type)
        assertTrue(Presets.ALL.any { it.name == "Natural" })
        assertTrue(Presets.ALL.any { it.name == "Lights" })
    }

    @Test fun secondLaunchSafeModeAndCorruptEverything() {
        // v2.5.4: first launch OK, second cannot enter. Crash breadcrumb
        // + launch-incomplete both force safe mode exactly once.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        CrashGuard.clear(context)
        assertTrue(!CrashGuard.consumeAtLaunch(context)) // clean first launch
        CrashGuard.markLaunchOk(context)
        assertTrue(!CrashGuard.consumeAtLaunch(context)) // healthy second launch
        // Died during launch (never marked OK): next launch is safe.
        assertTrue(CrashGuard.consumeAtLaunch(context))
        CrashGuard.markLaunchOk(context)
        // Recorded crash: safe once, then consumed.
        context.getSharedPreferences("lumina_crash_guard",
            android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("crashed", true).commit()
        assertTrue(CrashGuard.previousRunCrashed(context))
        assertTrue(CrashGuard.consumeAtLaunch(context))
        CrashGuard.markLaunchOk(context)
        assertTrue(!CrashGuard.consumeAtLaunch(context))
        CrashGuard.markLaunchOk(context)
        CrashGuard.clear(context)

        // NaN/Infinity settings sanitise (coerceIn(NaN) used to stay NaN).
        val nan = LuminaSettings(zoom = Float.NaN, dim = Float.POSITIVE_INFINITY,
            wiggleStrength = Float.NaN, refraction = Float.NEGATIVE_INFINITY,
            wallpaperId = "", mediaRev = -5).coerced()
        assertTrue(nan.zoom.isFinite() && nan.dim.isFinite() &&
            nan.wiggleStrength.isFinite() && nan.refraction.isFinite())
        assertEquals("aurora", nan.wallpaperId)
        assertEquals(0L, nan.mediaRev)
        // NaN sensor input never poisons tilt/jelly.
        val m = TiltMath(); m.onAccelerometer(Float.NaN, 9.81f, 0f)
        m.onGyroscope(Float.NaN, 0f, 0f)
        assertTrue(m.tiltX.isFinite() && m.impulse.isFinite())
        val sim = WiggleSim(); sim.impulse(Float.NaN, 0f, 1f); sim.setPull(Float.NaN, 0f)
        sim.step(0.016f, 0.7f)
        assertTrue(sim.posX.isFinite() && sim.posY.isFinite())
        // Corrupt huge header dimensions cannot loop sampleSize forever.
        assertTrue(WallpaperStore.sampleSizeFor(Int.MAX_VALUE, Int.MAX_VALUE) <= 128)
        assertEquals(1, WallpaperStore.sampleSizeFor(0, 0))
        // Empty Custom mask = perfectly still, NEVER full-image fallback
        // (that jellied the whole picture when he painted his own area).
        val empty = Bitmap.createBitmap(MaskLogic.MASK_W, MaskLogic.MASK_H,
            Bitmap.Config.ARGB_8888)
        val emptyW = maskWeights(empty, 28, 48)
        assertTrue(emptyW != null && emptyW.max() == 0f)
        assertTrue(maskWeights(empty, 28, 48, invert = true) != null)
        // Truncated picture (valid header, cut body) refused on import,
        // previous picture untouched; new picture clears old mask.
        val src = java.io.File(context.cacheDir, "trunc-src.jpg")
        val b = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.rgb(10, 200, 90))
        src.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        b.recycle()
        assertTrue(WallpaperStore.saveCustom(context, android.net.Uri.fromFile(src)))
        WallpaperStore.maskFile(context, "custom").writeBytes(ByteArray(128) { 1 })
        val trunc = java.io.File(context.cacheDir, "trunc.jpg")
        trunc.writeBytes(src.readBytes().copyOf(400))
        val before = WallpaperStore.customFile(context).readBytes()
        assertTrue(!WallpaperStore.saveCustom(context, android.net.Uri.fromFile(trunc)))
        assertTrue(before.contentEquals(WallpaperStore.customFile(context).readBytes()))
        assertTrue(WallpaperStore.saveCustom(context, android.net.Uri.fromFile(src)))
        assertTrue("new picture clears old mask",
            !WallpaperStore.maskFile(context, "custom").exists())
        // Poisoned everything at once: load + bitmap + blur + mask survive.
        val prefs = context.getSharedPreferences("lumina",
            android.content.Context.MODE_PRIVATE)
        prefs.edit().putFloat("zoom", Float.NaN).putString("dim", "x")
            .putInt("wallpaperId", 7).commit()
        val loaded = SettingsStore(context).load()
        assertTrue(loaded.zoom.isFinite())
        prefs.edit().clear().commit()
        WallpaperStore.customFile(context).writeBytes(ByteArray(65536) { 0x41 })
        WallpaperStore.maskFile(context, "custom").writeBytes(ByteArray(65536) { 0x42 })
        assertTrue(WallpaperStore.selfHeal(context))
        assertTrue(WallpaperStore.bitmap(context,
            LuminaSettings(wallpaperId = "custom", mediaRev = 313131L)).width > 0)
        assertTrue(WallpaperStore.blurred(context,
            LuminaSettings(wallpaperId = "custom", mediaRev = 313131L)).width > 0)
        src.delete(); trunc.delete(); WallpaperStore.customFile(context).delete()
        context.filesDir.listFiles { f -> f.name.contains(".bad-") }?.forEach { it.delete() }
    }

    @Test fun stressUploadsAndKillRestoreCycles() {
        // Sell-ready stress: 12 uploads in a row (big/small/mixed),
        // recents-kill simulated between uploads (fresh store load +
        // self-heal + cold caches), wallpaper bitmap load each time.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun makePic(name: String, w: Int, h: Int, color: Int): java.io.File {
            val f = java.io.File(context.cacheDir, name)
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            b.eraseColor(color)
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            b.recycle(); return f
        }
        val pics = listOf(
            makePic("stress-big.jpg", 4000, 3000, Color.rgb(200, 40, 40)),
            makePic("stress-small.jpg", 320, 240, Color.rgb(40, 200, 40)),
            makePic("stress-tall.jpg", 1080, 2400, Color.rgb(40, 40, 220)),
            makePic("stress-wide.jpg", 3000, 1000, Color.rgb(220, 180, 30)))
        var rev = 900000L
        repeat(12) { i ->
            val src = pics[i % pics.size]
            assertTrue("upload $i", WallpaperStore.saveCustom(
                context, android.net.Uri.fromFile(src)))
            assertTrue("original byte-identical $i",
                src.readBytes().contentEquals(
                    WallpaperStore.customFile(context).readBytes()))
            val next = PhotoApply.applied(SettingsStore(context).load())
                .copy(mediaRev = ++rev, zoom = 1.4f,
                    wallpaperOffsetX = 0.2f, wallpaperOffsetY = -0.15f)
            SettingsStore(context).save(next, sync = true)
            // Kill-restore: cold caches, fresh load, self-heal, decode.
            WallpaperStore.clearCaches()
            WallpaperStore.selfHeal(context)
            val restored = SettingsStore(context).load()
            assertEquals("custom", restored.wallpaperId)
            assertTrue(restored.zoom.isFinite() &&
                restored.wallpaperOffsetX.isFinite())
            val disp = WallpaperStore.bitmap(context, restored)
            assertTrue(disp.width in 1..1440 && disp.height in 1..2560)
            assertTrue(WallpaperStore.blurred(context, restored).width > 0)
            // Launch breadcrumb cycle never sticks in safe mode.
            CrashGuard.clear(context)
            assertTrue(!CrashGuard.consumeAtLaunch(context))
            CrashGuard.markLaunchOk(context)
            assertTrue(!CrashGuard.previousRunCrashed(context))
        }
        pics.forEach { it.delete() }
        WallpaperStore.customFile(context).delete()
        CrashGuard.clear(context)
    }

    @Test fun launchStressCyclesAndIdleWallpaperFrames() {
        // v2.5.7: enter 3-4 times / background+lock+re-enter / kill ->
        // exits, then cannot enter at all. Stress the launch cycle:
        // healthy launch, kill during launch, recorded crash + safe-mode
        // heal persisted, repeated 10x — every cycle must end clean and
        // the next launch must be normal (no alternating crash loop).
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(context)
        repeat(10) { cycle ->
            CrashGuard.clear(context)
            // Poisoned saved state (custom picture + wild crop).
            store.save(LuminaSettings(wallpaperId = "custom", zoom = 2.5f,
                wallpaperOffsetX = 0.4f, wallpaperOffsetY = -0.4f,
                effectArea = 1, mediaRev = cycle.toLong()), sync = true)
            assertTrue(!CrashGuard.consumeAtLaunch(context)) // healthy entry
            CrashGuard.markLaunchOk(context)
            // Background + lock + process kill during next launch:
            assertTrue(!CrashGuard.consumeAtLaunch(context))
            // (killed before markLaunchOk) -> next entry is safe mode.
            assertTrue(CrashGuard.consumeAtLaunch(context))
            // Safe-mode heal persisted (MainActivity): clean defaults.
            store.save(store.load().copy(wallpaperId = "aurora",
                wallpaperSource = 0, zoom = 1f, wallpaperOffsetX = 0f,
                wallpaperOffsetY = 0f, effectArea = 1, enabled = false),
                sync = true)
            CrashGuard.markLaunchOk(context)
            // Next entry normal, healed state, defaults preserved.
            assertTrue(!CrashGuard.consumeAtLaunch(context))
            CrashGuard.markLaunchOk(context)
            val healed = store.load()
            assertEquals("aurora", healed.wallpaperId)
            assertEquals(0.65f, healed.refraction, 0.001f)       // video defaults
            assertEquals(0.82f, healed.wiggleStrength, 0.001f)
            assertEquals(0.82f, healed.wiggleBounciness, 0.001f)
            WallpaperStore.clearCaches(); GalleryCards.clear()
        }
        CrashGuard.clear(context)
        // Idle Wiggle wallpaper must NOT redraw at vsync forever
        // (shared-process pressure -> system kill after lock cycles);
        // active jelly still gets vsync frames.
        val wiggle = LuminaSettings()
        assertEquals(1000L, LiveWallpaperLogic.frameDelayMs(
            wiggle, visible = true, wiggleActive = false))
        assertEquals(0L, LiveWallpaperLogic.frameDelayMs(
            wiggle, visible = true, wiggleActive = true))
        assertEquals(-1L, LiveWallpaperLogic.frameDelayMs(
            wiggle, visible = false, wiggleActive = true))
    }
}
