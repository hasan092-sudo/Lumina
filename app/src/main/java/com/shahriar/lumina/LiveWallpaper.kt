package com.shahriar.lumina

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.time.LocalDateTime

/** Pure live-wallpaper rules (unit-tested). */
object LiveWallpaperLogic {
    /** Effects that need continuous frames; others redraw on change/minute. */
    fun needsAnimation(s: LuminaSettings): Boolean =
        // Wiggle (4) included: with tilt off, touch/shake jelly still
        // needs frames — it used to freeze on the wallpaper.
        s.dynamicEffect in intArrayOf(1, 2, 3, 4, 5, 6) || s.petEnabled ||
            s.wallpaperSource == 1 || s.tiltEnabled

    /** Frame interval: 0 = vsync-paced (Choreographer, display refresh
     *  60/90/120 Hz — v2.2, was a drifting 33 ms timer ≈30 fps), else 1 s.
     *  v2.5.7: Wiggle only needs vsync while the jelly is actually
     *  moving/pulling. Redrawing the full mesh at 120 fps forever (same
     *  process as the app) heated/pressured memory until the system
     *  killed the process after a few background/lock cycles — then
     *  relaunch + engine restart decoded concurrently and died again.
     *  Idle = 1 fps heartbeat; shake/touch/tilt wakes vsync frames. */
    fun frameDelayMs(s: LuminaSettings, visible: Boolean, wiggleActive: Boolean = true): Long = when {
        !visible -> -1L                       // paused: no frames at all
        s.dynamicEffect == LuminaSettings.EFFECT_WIGGLE && !s.petEnabled &&
            s.wallpaperSource != 1 && !wiggleActive -> 1000L
        needsAnimation(s) -> 0L
        else -> 1000L
    }

    fun isLuminaWallpaper(packageName: String?, className: String?): Boolean =
        packageName == "com.shahriar.lumina" &&
            className == "com.shahriar.lumina.LuminaWallpaperService"

    /** Media identity: any change here must reload bitmaps in the engine. */
    fun mediaKey(s: LuminaSettings): String =
        "${s.wallpaperId}:${s.wallpaperSource}:${s.flipCount}:${s.mediaRev}:${s.blur}:${s.effectArea}"
}

/** True when Lumina is the currently-set live wallpaper. */
fun isLuminaCurrentWallpaper(context: Context): Boolean = runCatching {
    val info = WallpaperManager.getInstance(context).wallpaperInfo
    info != null && LiveWallpaperLogic.isLuminaWallpaper(
        info.packageName, info.serviceName)
}.getOrDefault(false)

/** Opens the system live-wallpaper picker pre-set to Lumina (real preview). */
fun setAsWallpaperIntent(context: Context): Intent =
    Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
        ComponentName(context, LuminaWallpaperService::class.java))

/**
 * Real live wallpaper: renders the SAME scene as the editor preview/lock
 * screen (drawGlassScene) on the actual home/lock wallpaper — photo or
 * built-in art, dynamic effect (Wiggle mesh, Glint, Glowing, Water, Waves,
 * Liquid), Flip Cards, filter, stickers, pet, custom text, glass clock +
 * date, sensor tilt/shake. Settings changes apply live via a preferences
 * listener — no need to re-set the wallpaper. Video source shows its poster
 * frame with effects/clock (a video surface cannot be composited under the
 * glass clock; the lock overlay still plays the real video).
 */
class LuminaWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = LuminaEngine()

    inner class LuminaEngine : Engine(), SensorEventListener,
        SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private val store = SettingsStore(this@LuminaWallpaperService)
        private val prefs = getSharedPreferences("lumina", Context.MODE_PRIVATE)
        private var settings = loadSettings()

        /** Crash breadcrumb present: render built-in art, never saved
         *  media, so an engine crash loop breaks itself. */
        private fun loadSettings(): LuminaSettings =
            if (CrashGuard.previousRunCrashed(this@LuminaWallpaperService))
                LuminaSettings()
            else runCatching { store.load() }.getOrDefault(LuminaSettings())
        private var visible = false
        private var surfaceW = 0
        private var surfaceH = 0
        private var offsetX = 0.5f
        private var touchStartX = 0f
        private var touchStartY = 0f

        private val paints = GlassPaints()
        private val mesh = WiggleMesh()
        private var wallpaper: Bitmap? = null
        private var blurred: Bitmap? = null
        private var mask: Bitmap? = null
        private var weights: FloatArray? = null
        private var loadedMediaKey = ""
        private var flipBitmaps: List<Bitmap> = emptyList()
        private var flipLogic = FlipLogic(0)
        private var flipIndex = 0
        private var flipNextIndex = -1
        private var flipProgress = 0f
        private var flipDirection = 1

        private val math = TiltMath()
        private val wiggle = WiggleSim()
        private var phase = 0f
        private var lastFrameNs = 0L
        private var sensorsOn = false

        private val choreographer = android.view.Choreographer.getInstance()
        private var framePosted = false
        private val frame = object : Runnable,
            android.view.Choreographer.FrameCallback {
            override fun run() = doFrame(0L)
            override fun doFrame(frameTimeNanos: Long) {
                framePosted = false
                if (!visible) return
                draw()
                schedule()
            }
        }
        private fun schedule() {
            if (framePosted || !visible) return
            val delay = LiveWallpaperLogic.frameDelayMs(settings, visible, wiggle.active)
            framePosted = true
            if (delay <= 0L) choreographer.postFrameCallback(frame)
            else handler.postDelayed(frame, delay)
        }
        private fun unschedule() {
            handler.removeCallbacks(frame)
            choreographer.removeFrameCallback(frame)
            framePosted = false
        }
        // Cached per-second data (was: battery+music queries + sticker
        // decode on EVERY frame — main-thread jank on the wallpaper).
        private var cachedInfo: SceneInfo? = null
        private var cachedInfoAtMs = 0L
        private var cachedStickers: List<Sticker> = emptyList()
        private var cachedStickerData: String? = null

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            runCatching {
                if (!CrashGuard.previousRunCrashed(this@LuminaWallpaperService))
                    WallpaperStore.selfHeal(this@LuminaWallpaperService)
                settings = loadSettings()
                prefs.registerOnSharedPreferenceChangeListener(this)
                reloadMedia(force = true)
            }
        }

        override fun onDestroy() {
            runCatching { handler.removeCallbacks(prefsReload) }
            runCatching { unschedule() }
            runCatching { prefs.unregisterOnSharedPreferenceChangeListener(this) }
            runCatching { setSensors(false) }
            super.onDestroy()
        }

        // SettingsStore.save writes ~60 keys; Android fires this listener
        // per key. Reloading settings+mask 60x on the main thread per
        // Apply/import piled up work in the shared app+wallpaper process.
        // Coalesce into one reload after the burst settles.
        private val prefsReload = Runnable { runCatching { onPrefsChanged() } }
        override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
            handler.removeCallbacks(prefsReload)
            handler.postDelayed(prefsReload, 120L)
        }

        private fun onPrefsChanged() {
            // Editor saved something: apply live, no re-setting needed.
            settings = loadSettings()
            // Brush mask edits save no settings key the mediaKey sees:
            // always reload mask+weights so the wallpaper jellies exactly
            // where he painted (v2.5, was stale until picture changed).
            if (LiveWallpaperLogic.mediaKey(settings) != loadedMediaKey) reloadMedia()
            else reloadMask()
            if (visible) { setSensors(settings.tiltEnabled); draw() }
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            runCatching {
                unschedule()
                setSensors(isVisible && settings.tiltEnabled)
                if (isVisible) {
                    settings = loadSettings()
                    if (settings.dynamicLock && flipBitmaps.size > 1)
                        flipIndex = (flipIndex + 1) % flipBitmaps.size
                    if (LiveWallpaperLogic.mediaKey(settings) != loadedMediaKey) reloadMedia()
                    else reloadMask()
                    lastFrameNs = 0L
                    schedule()
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            surfaceW = w; surfaceH = h
            if (visible) draw()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            runCatching { super.onSurfaceCreated(holder) }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            unschedule()
            setSensors(false)
        }

        override fun onTouchEvent(event: android.view.MotionEvent) {
            runCatching { onTouchUnsafe(event) }
            super.onTouchEvent(event)
        }

        private fun onTouchUnsafe(event: android.view.MotionEvent) {
            if (visible) schedule() // wake vsync frames for tap/pull jelly
            // Touch the wallpaper: tap throws the jelly, drag pulls it,
            // release springs back — same as the editor. Corner shortcuts
            // only when he actually enabled them (clean wallpaper default).
            if (surfaceW > 0 && surfaceH > 0) {
                val fx = event.x / surfaceW; val fy = event.y / surfaceH
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        touchStartX = event.x; touchStartY = event.y
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = (event.x - touchStartX) / surfaceW
                        val dy = (event.y - touchStartY) / surfaceH
                        if (kotlin.math.hypot(dx, dy) > 0.02f)
                            wiggle.setPull(dx * 1.7f, dy * 1.7f)
                    }
                    android.view.MotionEvent.ACTION_UP,
                    android.view.MotionEvent.ACTION_CANCEL -> {
                        val dx = (event.x - touchStartX) / surfaceW
                        val dy = (event.y - touchStartY) / surfaceH
                        if (kotlin.math.hypot(dx, dy) <= 0.02f) {
                            wiggle.releasePull()
                            wiggle.impulse(if (fx < 0.5f) 0.85f else -0.85f,
                                if (fy < 0.5f) 0.5f else -0.5f, 0.9f)
                            if (settings.wallpaperShortcuts) {
                                val ctx = this@LuminaWallpaperService
                                when {
                                    fy > 0.88f && fx < 0.28f ->
                                        Shortcuts.launch(ctx, settings.shortcutLeft)
                                    fy > 0.88f && fx > 0.72f ->
                                        Shortcuts.launch(ctx, settings.shortcutRight)
                                }
                            }
                        } else wiggle.releasePull()
                    }
                }
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float, xStep: Float, yStep: Float,
            xPixels: Int, yPixels: Int,
        ) {
            offsetX = if (xOffset.isFinite()) xOffset else 0.5f
            if (visible) draw()
        }

        private fun setSensors(on: Boolean) {
            if (on == sensorsOn) return
            val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
            runCatching {
                if (on) {
                    sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                        sm.registerListener(this, it, 8000)
                    }
                    sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
                        sm.registerListener(this, it, 8000)
                    }
                } else sm.unregisterListener(this)
            }
            sensorsOn = on
        }

        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 3) return
            runCatching { onSensorUnsafe(event) }
        }

        private fun onSensorUnsafe(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER ->
                    math.onAccelerometer(event.values[0], event.values[1], event.values[2])
                Sensor.TYPE_GYROSCOPE ->
                    math.onGyroscope(event.values[0], event.values[1], event.values[2])
            }
            // Idle wallpaper runs at 1 fps; a shake/tilt wakes vsync
            // frames immediately so the jelly never feels delayed.
            if (visible && (math.shakeStrength > 0f || wiggle.active)) schedule()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        private fun reloadMedia(force: Boolean = false) {
            runCatching { reloadMediaUnsafe(force) }
        }

        private fun reloadMediaUnsafe(force: Boolean = false) {
            val ctx = this@LuminaWallpaperService
            loadedMediaKey = LiveWallpaperLogic.mediaKey(settings)
            wallpaper = WallpaperStore.bitmap(ctx, settings)
            blurred = WallpaperStore.blurred(ctx, settings)
            reloadMask()
            flipBitmaps = if (settings.wallpaperSource == 1)
                (0 until WallpaperStore.flipCount(ctx))
                    .mapNotNull { WallpaperStore.flipBitmap(ctx, it) }
            else emptyList()
            flipLogic = FlipLogic(flipBitmaps.size).also { it.setIndex(flipIndex) }
            if (flipIndex >= flipBitmaps.size) flipIndex = 0
            flipNextIndex = -1; flipProgress = 0f
            if (force) { /* first load */ }
        }

        private var maskStamp = ""
        private fun reloadMask(force: Boolean = false) {
            runCatching {
                val ctx = this@LuminaWallpaperService
                if (settings.effectArea !in 1..3 && !settings.depthEnabled) {
                    mask = null; weights = null; maskStamp = ""; return
                }
                // Every prefs key change used to re-decode the mask PNG +
                // weights (slider drags = dozens). Only when file changed.
                val f = WallpaperStore.maskFile(ctx, settings.wallpaperId)
                val stamp = "${settings.wallpaperId}:${settings.effectArea}:" +
                    "${f.length()}:${f.lastModified()}"
                if (!force && stamp == maskStamp && mask != null) return
                maskStamp = stamp
                mask = WallpaperStore.loadMask(ctx, settings.wallpaperId)
                weights = if (settings.effectArea in 1..3)
                    maskWeights(mask!!, mesh.cols, mesh.rows,
                        settings.effectArea == 3) else null
            }
        }

        private fun draw() {
            // A draw failure must never kill the wallpaper/app process.
            runCatching { drawUnsafe() }
        }

        private fun drawUnsafe() {
            val holder = surfaceHolder ?: return
            if (surfaceW <= 0 || surfaceH <= 0) return
            val nowNs = System.nanoTime()
            val dt = if (lastFrameNs == 0L) 0.033f
                else ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastFrameNs = nowNs

            // Advance the same springs/phase as the preview.
            math.step(dt)
            val shake = math.consumeShake()
            if (shake > 0f) wiggle.impulse(
                math.shakeDirX, math.shakeDirY,
                shake * settings.tiltSensitivity.coerceIn(0.4f, 1.6f))
            val bendX = if (settings.tiltEnabled)
                WiggleSim.bendX(math.tiltX, settings.tiltSensitivity) else 0f
            val bendY = if (settings.tiltEnabled)
                WiggleSim.bendY(math.tiltY, settings.tiltSensitivity) else 0f
            wiggle.step(dt, settings.wiggleBounciness, bendX, bendY)
            phase += dt

            // Flip Cards: tilt flips, 560 ms transition (same as preview).
            if (settings.wallpaperSource == 1 && flipBitmaps.size > 1) {
                if (flipNextIndex >= 0) {
                    flipProgress += dt / 0.56f
                    if (flipProgress >= 1f) {
                        flipIndex = flipNextIndex; flipNextIndex = -1; flipProgress = 0f
                    }
                } else if (settings.tiltEnabled) {
                    val dir = flipLogic.onTilt(math.tiltX, dt, animating = false)
                    if (dir != 0) {
                        flipDirection = dir; flipNextIndex = flipLogic.index; flipProgress = 0f
                    }
                }
            }

            val wp = (if (settings.wallpaperSource == 1)
                flipBitmaps.getOrNull(flipIndex) else null) ?: wallpaper ?: return
            val blur = blurred ?: wp
            val now = LocalDateTime.now()
            // Home-screen page offset = gentle parallax (0.5 = centred).
            val pageShift = (0.5f - offsetX) * 0.04f
            val sceneSettings = settings.copy(
                wallpaperOffsetX = (settings.wallpaperOffsetX + pageShift).coerceIn(-0.3f, 0.3f))

            val canvas = try {
                holder.lockCanvas()
            } catch (e: Exception) { null } ?: return
            try {
                drawGlassScene(
                    canvas, surfaceW.toFloat(), surfaceH.toFloat(),
                    paints, mesh, weights,
                    if (cachedStickerData == settings.stickerData) cachedStickers
                    else StickerLogic.decode(settings.stickerData).also {
                        cachedStickers = it; cachedStickerData = settings.stickerData },
                    sceneSettings, wp, blur,
                    ClockFormat.time(now, settings.hour24),
                    if (settings.showDate) ClockFormat.date(now, long = true) else null,
                    if (settings.hour24) null else ClockFormat.amPm(now.hour),
                    progress = 1f, sweep = -1f,
                    tiltX = math.tiltX, tiltY = math.tiltY,
                    impulse = math.impulse, phase = phase,
                    mask = mask, wiggleX = wiggle.posX, wiggleY = wiggle.posY,
                    flipNext = if (flipNextIndex >= 0)
                        flipBitmaps.getOrNull(flipNextIndex) else null,
                    flipProgress = flipProgress, flipDirection = flipDirection,
                    videoMode = false,
                    charging = RealData.battery(this@LuminaWallpaperService).second,
                    hour = now.hour,
                    info = (cachedInfo?.takeIf {
                        System.currentTimeMillis() - cachedInfoAtMs < 1000L }
                        ?: RealData.sceneInfo(this@LuminaWallpaperService, settings).also {
                            cachedInfo = it; cachedInfoAtMs = System.currentTimeMillis() }).copy(
                        // v2.1: wallpaper = clean picture+effect by default;
                        // clock/widgets/Now Bar/shortcuts only if he added them.
                        showClock = settings.wallpaperClock,
                        showWidgets = settings.wallpaperWidgets,
                        showNowBar = settings.wallpaperNowBar,
                        showShortcuts = settings.wallpaperShortcuts,
                        showChrome = settings.wallpaperWidgets ||
                            settings.wallpaperNowBar || settings.wallpaperShortcuts),
                )
            } finally {
                try { holder.unlockCanvasAndPost(canvas) } catch (e: Exception) { /* surface gone */ }
            }
        }
    }
}
