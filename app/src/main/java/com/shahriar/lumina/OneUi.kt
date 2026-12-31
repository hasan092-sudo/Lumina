package com.shahriar.lumina

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.camera2.CameraManager
import android.media.session.MediaSessionManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * One UI lock-screen/wallpaper feature set (v2.0), rendered by the SAME
 * scene pipeline on preview, lock overlay and the live wallpaper.
 * Real data only: battery/charging from the sticky battery intent, music
 * from the active media session (needs the optional notification-access
 * grant), notifications from our listener when granted. Samsung's cloud
 * Galaxy AI cannot be cloned — Suggest/Generative here are procedural,
 * on-device, and labelled as such in the UI. No internet permission.
 */
data class SceneInfo(
    val batteryPct: Int = -1,
    val charging: Boolean = false,
    val musicTitle: String? = null,
    val musicPlaying: Boolean = false,
    val notifCount: Int = 0,
    val notifApps: List<String> = emptyList(),
    val timerLeftMs: Long = 0L,
    val showChrome: Boolean = true,   // widgets/now-bar/shortcuts (lock page)
    val aod: Boolean = false,
    val showClock: Boolean = true,    // false = clean picture+effect only
    val showWidgets: Boolean = true,
    val showNowBar: Boolean = true,
    val showShortcuts: Boolean = true,
)

object RealData {
    fun battery(context: Context): Pair<Int, Boolean> = runCatching {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        pct to (status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL)
    }.getOrDefault(-1 to false)

    /** Active media session title — only readable with notification access. */
    fun music(context: Context): Pair<String?, Boolean> = runCatching {
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val sessions = msm.getActiveSessions(
            android.content.ComponentName(context, LuminaNotifListener::class.java))
        val s = sessions.firstOrNull { it.playbackState?.state == 3 } ?: sessions.firstOrNull()
        val title = s?.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
        title to (s?.playbackState?.state == 3)
    }.getOrDefault(null to false)

    fun sceneInfo(context: Context, settings: LuminaSettings,
                  showChrome: Boolean = true, aod: Boolean = false): SceneInfo {
        val (pct, charging) = battery(context)
        val (title, playing) = if (settings.nowBar || "music" in settings.widgets)
            music(context) else null to false
        val timerLeft = (settings.timerEndMs - System.currentTimeMillis()).coerceAtLeast(0L)
        return SceneInfo(pct, charging, title, playing,
            NotifStore.count, NotifStore.apps, timerLeft, showChrome, aod)
    }
}

/** Notifications seen by our listener (only when user grants access). */
object NotifStore {
    @Volatile var count: Int = 0
    @Volatile var apps: List<String> = emptyList()
}

class LuminaNotifListener : NotificationListenerService() {
    override fun onListenerConnected() = refresh()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
    private fun refresh() = runCatching {
        val active = activeNotifications?.filter { it.isClearable } ?: emptyList()
        NotifStore.count = active.size
        NotifStore.apps = active.map {
            it.packageName.substringAfterLast('.').replaceFirstChar { c -> c.uppercase() }
        }.distinct().take(5)
    }.let { }
}

fun hasNotifAccess(context: Context): Boolean = runCatching {
    val flat = android.provider.Settings.Secure.getString(
        context.contentResolver, "enabled_notification_listeners") ?: ""
    flat.contains(context.packageName)
}.getOrDefault(false)

fun notifAccessIntent(): Intent =
    Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")

/* ---------------- shortcuts (real intents, real torch) ---------------- */
object Shortcuts {
    private var torchOn = false
    fun launch(context: Context, index: Int) {
        val intent: Intent? = when (index) {
            0 -> Intent(Intent.ACTION_DIAL)
            1 -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            2 -> { toggleTorch(context); null }
            3 -> Intent(Intent.ACTION_MAIN).setClassName(
                "com.android.calculator2", "com.android.calculator2.Calculator")
                .also { if (context.packageManager.resolveActivity(it, 0) == null)
                    it.setPackage(null).addCategory(Intent.CATEGORY_APP_CALCULATOR) }
            4 -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
            5 -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            else -> null
        }
        intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let { runCatching { context.startActivity(it) } }
    }
    fun toggleTorch(context: Context) = runCatching {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it)
                .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return@runCatching
        torchOn = !torchOn
        cm.setTorchMode(id, torchOn)
    }.let { }
    /** Glyph drawn inside the shortcut circle (canvas, no emoji). */
    fun glyph(index: Int): String = when (index) {
        0 -> "☎"; 1 -> "◎"; 2 -> "ϟ"; 3 -> "="; 4 -> "✉"; 5 -> "◷"; else -> ""
    }
}

/* ---------------- palette / suggest / generative (on-device) ---------------- */
object Palette {
    /** Dominant + accent colours sampled from the wallpaper bitmap. */
    fun extract(bmp: Bitmap): List<Int> {
        val small = Bitmap.createScaledBitmap(bmp, 24, 24, true)
        val buckets = HashMap<Int, Int>()
        for (x in 0 until 24) for (y in 0 until 24) {
            val px = small.getPixel(x, y)
            val key = Color.rgb(Color.red(px) / 32 * 32, Color.green(px) / 32 * 32,
                Color.blue(px) / 32 * 32)
            buckets[key] = (buckets[key] ?: 0) + 1
        }
        return buckets.entries.sortedByDescending { it.value }.take(5).map { it.key }
    }
    fun luminance(c: Int): Float =
        (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
    /** Adaptive clock colour: readable against the wallpaper's average. */
    fun adaptiveColor(bmp: Bitmap): Int {
        val avg = extract(bmp).firstOrNull() ?: Color.BLACK
        return if (luminance(avg) > 0.55f) Color.rgb(20, 20, 30) else Color.WHITE
    }
    /** Suggest: style combo generated from the photo's own colours. */
    fun suggest(settings: LuminaSettings, bmp: Bitmap): LuminaSettings {
        val colors = extract(bmp)
        val accent = colors.getOrNull(1) ?: colors.firstOrNull() ?: settings.paletteColor
        return settings.copy(paletteColor = accent, clockColorIndex = 7,
            tintIndex = nearestTint(accent), dynamicEffect = LuminaSettings.EFFECT_GLINT,
            filterIndex = 2, filterIntensity = 0.45f, frameShape = 1,
            frameColorIndex = nearestTint(accent).coerceIn(0, 5))
    }
    private fun nearestTint(c: Int): Int {
        var best = 0; var bestD = Int.MAX_VALUE
        LuminaSettings.TINTS.forEachIndexed { i, t ->
            if (Color.alpha(t) == 0) return@forEachIndexed
            val d = sq(Color.red(c) - Color.red(t)) + sq(Color.green(c) - Color.green(t)) +
                sq(Color.blue(c) - Color.blue(t))
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }
    private fun sq(v: Int) = v * v
}

/** Offline procedural "generative" wallpaper art (labelled on-device). */
object Generative {
    private val palettes = listOf(
        listOf(0xFF12082E, 0xFF7C3AED, 0xFF06B6D4, 0xFFDB2777),
        listOf(0xFF02131F, 0xFF065A7A, 0xFF22D3EE, 0xFF2DD4BF),
        listOf(0xFF2A0A1E, 0xFFF97316, 0xFFFDBA74, 0xFF831843),
        listOf(0xFF02120B, 0xFF065F46, 0xFF34D399, 0xFFA3E635),
        listOf(0xFF0A0A0C, 0xFF4B5563, 0xFFC4B5FD, 0xFF7DD3FC),
    ).map { list -> list.map { it.toInt() } }

    fun generate(theme: Int, seed: Long = theme * 7919L, w: Int = 720, h: Int = 1280): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val pal = palettes[theme.coerceIn(0, palettes.lastIndex)]
        val rnd = Random(seed)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(pal[0], pal[1]), null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (theme) {
            1 -> repeat(7) { i -> // ocean waves
                p.color = pal[2 + i % 2]; p.alpha = 60 + i * 22
                val path = Path(); val baseY = h * (0.35f + i * 0.09f)
                path.moveTo(0f, baseY)
                for (x in 0..w step 24) path.lineTo(x.toFloat(),
                    baseY + sin(x * 0.012f + i * 1.7f) * 46f)
                path.lineTo(w.toFloat(), h.toFloat()); path.lineTo(0f, h.toFloat()); path.close()
                c.drawPath(path, p)
            }
            2 -> repeat(6) { i -> // sunset dunes
                p.color = pal[1 + i % 3]; p.alpha = 90 + i * 26
                val path = Path(); val baseY = h * (0.42f + i * 0.10f)
                path.moveTo(0f, baseY)
                path.quadTo(w * (0.3f + rnd.nextFloat() * 0.4f), baseY - 130f, w.toFloat(), baseY + 40f)
                path.lineTo(w.toFloat(), h.toFloat()); path.lineTo(0f, h.toFloat()); path.close()
                c.drawPath(path, p)
            }
            4 -> repeat(26) { // crystal facets
                p.color = pal[1 + rnd.nextInt(3)]; p.alpha = 50 + rnd.nextInt(110)
                val cx = rnd.nextFloat() * w; val cy = rnd.nextFloat() * h; val r = 60f + rnd.nextFloat() * 190f
                val path = Path()
                repeat(3) { k ->
                    val a = rnd.nextFloat() * 6.28f
                    val x = cx + cos(a) * r; val y = cy + sin(a) * r
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close(); c.drawPath(path, p)
            }
            else -> repeat(34) { // nebula / forest glow orbs
                p.color = pal[1 + rnd.nextInt(3)]; p.alpha = 26 + rnd.nextInt(80)
                c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h,
                    40f + rnd.nextFloat() * 220f, p)
            }
        }
        p.color = Color.WHITE
        repeat(90) { p.alpha = 60 + rnd.nextInt(170)
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 1f + rnd.nextFloat() * 2.4f, p) }
        return bmp
    }
}

/* ---------------- scene overlay: widgets, Now Bar, shortcuts ---------------- */
internal fun drawOneUiOverlay(
    c: Canvas, w: Float, h: Float, s: LuminaSettings, info: SceneInfo,
    wallpaper: Bitmap, phase: Float, fade: Float, clockBaseline: Float,
    dateText: String?, timeText: String,
) {
    if (fade <= 0.02f) return
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    // Ambient weather particles (manual choice, no internet).
    if (s.ambientWeather != 0 && !info.aod) {
        val rnd = Random(42)
        p.color = Color.WHITE
        repeat(70) {
            val x0 = rnd.nextFloat(); val y0 = rnd.nextFloat(); val sp = 0.05f + rnd.nextFloat() * 0.1f
            val y = ((y0 + phase * sp) % 1f) * h
            val x = x0 * w + sin(phase * 1.4f + it) * w * 0.008f
            when (s.ambientWeather) {
                1 -> { p.alpha = (110 * fade).toInt(); p.strokeWidth = 2f
                    c.drawLine(x, y, x - w * 0.008f, y + h * 0.022f, p) }
                2 -> { p.alpha = (200 * fade).toInt()
                    c.drawCircle(x, y, w * 0.005f + rnd.nextFloat() * w * 0.004f, p) }
                else -> { p.alpha = (36 * fade).toInt()
                    c.drawCircle(w * 0.82f, h * 0.14f, w * (0.16f + 0.02f * sin(phase)), p) }
            }
        }
    }
    // Photo ambient: time-of-day tone.
    if (s.ambientTone && !info.aod) {
        val hour = LocalDateTime.now().hour
        val tone = when (hour) {
            in 5..8 -> Color.argb(46, 255, 170, 90)
            in 17..19 -> Color.argb(52, 255, 120, 70)
            in 20..23, in 0..4 -> Color.argb(64, 20, 30, 90)
            else -> Color.TRANSPARENT
        }
        if (tone != Color.TRANSPARENT) { p.color = tone; p.alpha = (Color.alpha(tone) * fade).toInt()
            c.drawRect(0f, 0f, w, h, p) }
    }
    // Frame cutout: outside colour + shaped border.
    if (s.frameShape != 0 && !info.aod) {
        val fc = LuminaSettings.TINTS.getOrNull(s.frameColorIndex)?.takeIf { Color.alpha(it) > 0 }
            ?: Color.rgb(16, 16, 24)
        val inset = w * 0.045f
        val rect = RectF(inset, h * 0.06f, w - inset, h * 0.94f)
        val path = Path()
        when (s.frameShape) {
            2 -> { path.moveTo(rect.left, rect.bottom); path.lineTo(rect.left, rect.top + rect.width() / 2)
                path.arcTo(RectF(rect.left, rect.top, rect.right, rect.top + rect.width()), 180f, 180f)
                path.lineTo(rect.right, rect.bottom); path.close() }
            3 -> path.addOval(RectF(inset, h * 0.16f, w - inset, h * 0.16f + (w - 2 * inset) * 1.5f),
                Path.Direction.CW)
            else -> path.addRoundRect(rect, w * 0.09f, w * 0.09f, Path.Direction.CW)
        }
        val outside = Path().apply { addRect(0f, 0f, w, h, Path.Direction.CW); op(path, Path.Op.DIFFERENCE) }
        p.color = fc; p.alpha = (235 * fade).toInt(); c.drawPath(outside, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.006f
        p.color = Color.WHITE; p.alpha = (160 * fade).toInt(); c.drawPath(path, p)
        p.style = Paint.Style.FILL
    }
    if (!info.showChrome) return

    // Widgets row under the clock (ordered by selection).
    val widgets = s.widgets.split(",").map { it.trim() }.filter { it in LuminaSettings.WIDGET_NAMES }
    if (info.showWidgets && widgets.isNotEmpty() && !info.aod) {
        val cellW = w * 0.20f; val cellH = h * 0.052f
        val totalW = widgets.size * cellW + (widgets.size - 1) * w * 0.02f
        var x = (w - totalW) / 2f
        val y = clockBaseline + h * 0.055f
        widgets.forEach { id ->
            val r = RectF(x, y, x + cellW, y + cellH)
            val matAlpha = when (s.materialStyle) { 0 -> 225; 1 -> 55; else -> 115 }
            if (s.vibrantWidgets) {
                p.shader = LinearGradient(r.left, r.top, r.right, r.bottom,
                    intArrayOf(Color.argb((matAlpha * fade).toInt(), 88, 40, 180),
                        Color.argb((matAlpha * fade).toInt(), 8, 120, 160)), null, Shader.TileMode.CLAMP)
            } else p.color = Color.argb((matAlpha * fade).toInt(), 10, 12, 26)
            if (s.glowAccents) p.setShadowLayer(w * 0.02f, 0f, 0f,
                Color.argb((150 * fade).toInt(), 80, 200, 255))
            c.drawRoundRect(r, cellH / 2.6f, cellH / 2.6f, p)
            p.shader = null; p.clearShadowLayer()
            p.color = Color.WHITE; p.alpha = (245 * fade).toInt()
            p.textSize = w * 0.030f; p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            val label = when (id) {
                "battery" -> if (info.batteryPct >= 0)
                    "${if (info.charging) "ϟ" else ""}${info.batteryPct}%" else "—%"
                "date" -> dateText?.substringBefore(',') ?: "Date"
                "photo" -> "▣ Photo"
                "music" -> if (info.musicTitle != null) "♪ ${info.musicTitle.take(9)}" else "♪ Music"
                else -> timeText
            }
            if (id == "photo") {
                val thumb = RectF(x + 6f, y + 6f, x + cellH - 6f, y + cellH - 6f)
                c.save(); val clip = Path().apply {
                    addRoundRect(thumb, cellH / 3.4f, cellH / 3.4f, Path.Direction.CW) }
                c.clipPath(clip); drawCover(c, wallpaper, thumb.width(), thumb.height(), 1f,
                    thumb.left, thumb.top, Paint(Paint.FILTER_BITMAP_FLAG).apply {
                        alpha = (255 * fade).toInt() }); c.restore()
                // drawCover centres on 0,0 of its box; redraw offset correctly:
                c.save(); c.clipPath(clip)
                val sc = max(thumb.width() / wallpaper.width, thumb.height() / wallpaper.height)
                c.drawBitmap(wallpaper, null, RectF(
                    thumb.centerX() - wallpaper.width * sc / 2, thumb.centerY() - wallpaper.height * sc / 2,
                    thumb.centerX() + wallpaper.width * sc / 2, thumb.centerY() + wallpaper.height * sc / 2),
                    Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (255 * fade).toInt() })
                c.restore()
                p.textAlign = Paint.Align.LEFT
                c.drawText("Photo", x + cellH + 4f, y + cellH / 2 + p.textSize * 0.36f, p)
                p.textAlign = Paint.Align.CENTER
            } else {
                c.drawText(label, r.centerX(), y + cellH / 2 + p.textSize * 0.36f, p)
            }
            x += cellW + w * 0.02f
        }
    }

    // Notification style (icons / dots / cards) — real count when granted.
    if (info.showWidgets && s.notifStyle != 0 && info.notifCount > 0) {
        val y = h * 0.60f
        when (s.notifStyle) {
            2 -> repeat(min(info.notifCount, 6)) { i ->
                p.color = Color.WHITE; p.alpha = (230 * fade).toInt()
                c.drawCircle(w / 2 + (i - (min(info.notifCount, 6) - 1) / 2f) * w * 0.045f,
                    y, w * 0.011f, p) }
            3 -> {
                val r = RectF(w * 0.10f, y - h * 0.026f, w * 0.90f, y + h * 0.026f)
                p.color = Color.argb((120 * fade).toInt(), 12, 14, 30)
                c.drawRoundRect(r, h * 0.02f, h * 0.02f, p)
                p.color = Color.WHITE; p.alpha = (245 * fade).toInt(); p.textSize = w * 0.032f
                p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                c.drawText("${info.notifCount} notification${if (info.notifCount > 1) "s" else ""}" +
                    if (info.notifApps.isNotEmpty()) " · ${info.notifApps.first()}" else "",
                    w / 2, y + p.textSize * 0.36f, p)
            }
            else -> info.notifApps.take(5).forEachIndexed { i, app ->
                val cx = w / 2 + (i - (min(info.notifApps.size, 5) - 1) / 2f) * w * 0.13f
                p.color = Color.argb((130 * fade).toInt(), 16, 18, 38)
                c.drawCircle(cx, y, w * 0.045f, p)
                p.color = Color.WHITE; p.alpha = (245 * fade).toInt(); p.textSize = w * 0.040f
                p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                c.drawText(app.take(1), cx, y + p.textSize * 0.36f, p)
            }
        }
    }

    // Now Bar pill (music / charging / timer — real activity only).
    if (info.showNowBar && s.nowBar && !info.aod) {
        val text = when {
            info.musicTitle != null -> "♪ ${info.musicTitle.take(26)}  ${if (info.musicPlaying) "❚❚" else "▶"}"
            info.timerLeftMs > 0 -> "◷ Timer ${info.timerLeftMs / 60000}:${"%02d".format(info.timerLeftMs / 1000 % 60)}"
            info.charging && info.batteryPct >= 0 -> "ϟ Charging · ${info.batteryPct}%"
            else -> null
        }
        if (text != null) {
            p.textSize = w * 0.033f; p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            val tw = min(p.measureText(text) + w * 0.14f, w * 0.88f)
            val r = RectF((w - tw) / 2, h * 0.845f, (w + tw) / 2, h * 0.845f + h * 0.052f)
            val matAlpha = when (s.materialStyle) { 0 -> 235; 1 -> 70; else -> 165 }
            p.color = Color.argb((matAlpha * fade).toInt(), 8, 10, 24)
            if (s.glowAccents) p.setShadowLayer(w * 0.022f, 0f, 0f,
                Color.argb((160 * fade).toInt(), 124, 58, 237))
            c.drawRoundRect(r, r.height() / 2, r.height() / 2, p)
            p.clearShadowLayer()
            p.color = Color.WHITE; p.alpha = (250 * fade).toInt()
            c.drawText(text, w / 2, r.centerY() + p.textSize * 0.36f, p)
        }
    }

    // Bottom-corner shortcuts.
    if (info.showShortcuts && s.shortcuts && !info.aod) {
        listOf(s.shortcutLeft to w * 0.13f, s.shortcutRight to w * 0.87f).forEach { (idx, cx) ->
            if (idx >= LuminaSettings.SHORTCUT_NAMES.lastIndex) return@forEach
            val cy = h * 0.935f; val r = w * 0.062f
            p.color = Color.argb((120 * fade).toInt(), 10, 12, 28)
            c.drawCircle(cx, cy, r, p)
            p.color = Color.WHITE; p.alpha = (250 * fade).toInt(); p.textSize = w * 0.052f
            p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            c.drawText(Shortcuts.glyph(idx), cx, cy + p.textSize * 0.36f, p)
        }
    }
    // AOD Live Updates: music / charging pill on the AOD page.
    if (info.aod && (info.musicTitle != null || info.charging)) {
        p.textSize = w * 0.032f; p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        val text = if (info.musicTitle != null) "♪ ${info.musicTitle.take(24)}"
            else "ϟ Charging · ${info.batteryPct}%"
        val tw = min(p.measureText(text) + w * 0.12f, w * 0.88f)
        val r = RectF((w - tw) / 2, h * 0.52f, (w + tw) / 2, h * 0.52f + h * 0.046f)
        p.color = Color.argb((150 * fade).toInt(), 18, 20, 36)
        c.drawRoundRect(r, r.height() / 2, r.height() / 2, p)
        p.color = Color.WHITE; p.alpha = (245 * fade).toInt()
        c.drawText(text, w / 2, r.centerY() + p.textSize * 0.36f, p)
    }
    // AOD battery.
    if (info.aod && s.aodBattery && info.batteryPct >= 0) {
        p.color = Color.WHITE; p.alpha = (220 * fade).toInt(); p.textSize = w * 0.034f
        p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        c.drawText("${if (info.charging) "ϟ " else ""}${info.batteryPct}%", w / 2, h * 0.62f, p)
    }
}

/** Alternative clock styles (digital/stacked/analog/outline/animated). */
internal fun drawAltClock(
    c: Canvas, w: Float, h: Float, s: LuminaSettings, timeText: String,
    centerY: Float, fade: Float, phase: Float, wallpaper: Bitmap,
): Float {
    val baseColor = when (s.clockColorIndex) {
        0 -> if (s.adaptiveClock) Palette.adaptiveColor(wallpaper) else Color.WHITE
        7 -> s.paletteColor
        else -> LuminaSettings.CLOCK_COLORS[s.clockColorIndex]
    }
    val alpha = ((1f - s.clockTransparency) * 255 * fade).toInt().coerceIn(0, 255)
    val color = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
    val typeface = when (s.clockFont) {
        1 -> Typeface.create("sans-serif", Typeface.BOLD)
        2 -> Typeface.create("serif", Typeface.BOLD)
        3 -> Typeface.create("monospace", Typeface.BOLD)
        else -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface; textAlign = Paint.Align.CENTER; this.color = color
        letterSpacing = 0.10f
    }
    val shrink = if (s.adaptiveClock) 0.92f else 1f
    when (s.clockStyle) {
        3 -> { // Analog
            val r = w * 0.30f * s.clockSize * shrink; val cy = centerY
            p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.008f + s.clockWeight * w * 0.010f
            c.drawCircle(w / 2, cy, r, p)
            repeat(12) { i ->
                val a = i * Math.PI / 6
                c.drawLine(w / 2 + sin(a).toFloat() * r * 0.86f, cy - cos(a).toFloat() * r * 0.86f,
                    w / 2 + sin(a).toFloat() * r * 0.95f, cy - cos(a).toFloat() * r * 0.95f, p)
            }
            val hh = timeText.take(2).toIntOrNull() ?: 0
            val mm = timeText.drop(2).take(2).toIntOrNull() ?: 0
            p.strokeWidth = w * 0.012f + s.clockWeight * w * 0.014f
            val ha = (hh % 12 + mm / 60f) * Math.PI / 6
            c.drawLine(w / 2, cy, w / 2 + sin(ha).toFloat() * r * 0.52f,
                cy - cos(ha).toFloat() * r * 0.52f, p)
            p.strokeWidth = w * 0.008f + s.clockWeight * w * 0.010f
            val ma = mm * Math.PI / 30
            c.drawLine(w / 2, cy, w / 2 + sin(ma).toFloat() * r * 0.78f,
                cy - cos(ma).toFloat() * r * 0.78f, p)
            p.style = Paint.Style.FILL; c.drawCircle(w / 2, cy, w * 0.014f, p)
            return cy + r
        }
        2 -> { // Stacked HH / MM
            p.textSize = w * 0.34f * s.clockSize * shrink
            if (s.clockWeight > 0.55f) { p.style = Paint.Style.FILL_AND_STROKE
                p.strokeWidth = (s.clockWeight - 0.55f) * w * 0.02f }
            c.drawText(timeText.take(2), w / 2, centerY - p.textSize * 0.08f, p)
            c.drawText(timeText.drop(2), w / 2, centerY + p.textSize * 0.94f, p)
            return centerY + p.textSize * 0.94f
        }
        else -> {
            val pulse = if (s.clockStyle == 5) 1f + 0.035f * sin(phase * 2.4f) else 1f
            p.textSize = w * 0.30f * s.clockSize * shrink * pulse
            // fit width
            val measured = p.measureText(timeText)
            if (measured > w * 0.92f) p.textSize *= w * 0.92f / measured
            when {
                s.clockStyle == 4 -> { p.style = Paint.Style.STROKE
                    p.strokeWidth = w * 0.004f + s.clockWeight * w * 0.010f }
                s.clockWeight > 0.55f -> { p.style = Paint.Style.FILL_AND_STROKE
                    p.strokeWidth = (s.clockWeight - 0.55f) * w * 0.018f }
            }
            if (s.clockStyle == 5) p.setShadowLayer(w * 0.03f, 0f, 0f, color)
            val baseline = centerY + p.textSize * 0.36f
            c.drawText(timeText, w / 2, baseline, p)
            p.clearShadowLayer()
            return baseline
        }
    }
}
