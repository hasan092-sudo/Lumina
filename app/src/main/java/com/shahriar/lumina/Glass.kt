package com.shahriar.lumina

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/** Built-in original wallpapers, generated in code — no copyrighted images. */
data class BuiltinWallpaper(val id: String, val name: String, val top: Int, val mid: Int, val bottom: Int, val glows: List<Triple<Float, Float, Int>>)

val BUILTIN_WALLPAPERS = listOf(
    BuiltinWallpaper("aurora", "Aurora Violet", 0xFF12082E.toInt(), 0xFF3B1D8F.toInt(), 0xFF0A2A4A.toInt(),
        listOf(Triple(0.25f, 0.30f, 0xFF7C3AED.toInt()), Triple(0.80f, 0.55f, 0xFF06B6D4.toInt()), Triple(0.55f, 0.85f, 0xFFDB2777.toInt()))),
    BuiltinWallpaper("ember", "Ember Dusk", 0xFF1A0505.toInt(), 0xFF7C1D12.toInt(), 0xFF2A0A2E.toInt(),
        listOf(Triple(0.75f, 0.25f, 0xFFF97316.toInt()), Triple(0.20f, 0.60f, 0xFFDC2626.toInt()), Triple(0.60f, 0.90f, 0xFFF59E0B.toInt()))),
    BuiltinWallpaper("ocean", "Deep Ocean", 0xFF02131F.toInt(), 0xFF065A7A.toInt(), 0xFF031B2E.toInt(),
        listOf(Triple(0.30f, 0.25f, 0xFF22D3EE.toInt()), Triple(0.85f, 0.65f, 0xFF2563EB.toInt()), Triple(0.45f, 0.88f, 0xFF2DD4BF.toInt()))),
    BuiltinWallpaper("rose", "Rose Nebula", 0xFF1E0518.toInt(), 0xFF831843.toInt(), 0xFF1E1B4B.toInt(),
        listOf(Triple(0.70f, 0.30f, 0xFFF472B6.toInt()), Triple(0.15f, 0.55f, 0xFFA855F7.toInt()), Triple(0.55f, 0.85f, 0xFFFB7185.toInt()))),
    BuiltinWallpaper("graphite", "Graphite Glow", 0xFF0A0A0C.toInt(), 0xFF26262E.toInt(), 0xFF050507.toInt(),
        listOf(Triple(0.50f, 0.35f, 0xFF9CA3AF.toInt()), Triple(0.85f, 0.80f, 0xFF4B5563.toInt()), Triple(0.15f, 0.75f, 0xFF6B7280.toInt()))),
    BuiltinWallpaper("forest", "Emerald Mist", 0xFF02120B.toInt(), 0xFF065F46.toInt(), 0xFF022C22.toInt(),
        listOf(Triple(0.25f, 0.30f, 0xFF34D399.toInt()), Triple(0.80f, 0.60f, 0xFFA3E635.toInt()), Triple(0.50f, 0.88f, 0xFF0D9488.toInt()))),
)

object WallpaperStore {
    private var cacheKey: String? = null
    private var cacheBitmap: Bitmap? = null
    private var blurKey: String? = null
    private var blurBitmap: Bitmap? = null

    fun customFile(context: Context) = File(context.filesDir, "wallpaper.jpg")

    /** Brush mask per wallpaper (PNG alpha), persisted in private storage. */
    fun maskFile(context: Context, wallpaperId: String) =
        File(context.filesDir, "mask_" + wallpaperId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".png")

    fun loadMask(context: Context, wallpaperId: String): Bitmap {
        val f = maskFile(context, wallpaperId)
        if (f.exists()) {
            BitmapFactory.decodeFile(f.absolutePath)?.let {
                if (it.width == MaskLogic.MASK_W && it.height == MaskLogic.MASK_H) return it
            }
        }
        return Bitmap.createBitmap(MaskLogic.MASK_W, MaskLogic.MASK_H, Bitmap.Config.ARGB_8888)
    }

    fun saveMask(context: Context, wallpaperId: String, mask: Bitmap) {
        runCatching {
            FileOutputStream(maskFile(context, wallpaperId)).use {
                mask.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    /** Copy a picked photo into app storage (downscaled) so it survives. Returns true on success. */
    fun saveCustom(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val input = context.contentResolver.openInputStream(uri) ?: return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        input.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 2560) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return false
        FileOutputStream(customFile(context)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        cacheKey = null; blurKey = null
        true
    }.getOrDefault(false)

    fun bitmap(context: Context, settings: LuminaSettings): Bitmap {
        val key = settings.wallpaperId + ":" + (if (settings.wallpaperId == "custom") customFile(context).lastModified() else 0L)
        cacheBitmap?.let { if (cacheKey == key) return it }
        val bmp = if (settings.wallpaperId == "custom" && customFile(context).exists()) {
            BitmapFactory.decodeFile(customFile(context).absolutePath) ?: generate(BUILTIN_WALLPAPERS[0])
        } else generate(BUILTIN_WALLPAPERS.firstOrNull { it.id == settings.wallpaperId } ?: BUILTIN_WALLPAPERS[0])
        cacheKey = key; cacheBitmap = bmp; blurKey = null
        return bmp
    }

    /** Frosted version: heavy downscale + box blur, cached — never blurred per frame. */
    fun blurred(context: Context, settings: LuminaSettings): Bitmap {
        val src = bitmap(context, settings)
        val key = cacheKey + ":" + settings.blur
        blurBitmap?.let { if (blurKey == key) return it }
        val scale = 0.16f - settings.blur * 0.11f          // 0.16 .. 0.05
        val w = max(24, (src.width * scale).toInt()); val h = max(24, (src.height * scale).toInt())
        var small = Bitmap.createScaledBitmap(src, w, h, true)
        val passes = 1 + (settings.blur * 3).toInt()
        repeat(passes) { small = boxBlur(small, 2) }
        blurKey = key; blurBitmap = small
        return small
    }

    private fun boxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h); val out = IntArray(w * h)
        fun pass(from: IntArray, to: IntArray, horizontal: Boolean) {
            for (y in 0 until h) for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0; var n = 0
                for (d in -radius..radius) {
                    val xx = if (horizontal) (x + d).coerceIn(0, w - 1) else x
                    val yy = if (horizontal) y else (y + d).coerceIn(0, h - 1)
                    val c = from[yy * w + xx]; r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++
                }
                to[y * w + x] = Color.rgb(r / n, g / n, b / n)
            }
        }
        pass(px, tmp, true); pass(tmp, out, false)
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun generate(wp: BuiltinWallpaper, w: Int = 720, h: Int = 1280): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w * 0.3f, h.toFloat(),
                intArrayOf(wp.top, wp.mid, wp.bottom), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        wp.glows.forEach { (fx, fy, color) ->
            val r = w * 0.75f
            glow.shader = RadialGradient(w * fx, h * fy, r,
                intArrayOf(Color.argb(200, Color.red(color), Color.green(color), Color.blue(color)), Color.TRANSPARENT),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(w * fx, h * fy, r, glow)
        }
        // Fine diagonal light ribbons for depth (original, code-drawn).
        val ribbon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        for (i in 0..2) {
            ribbon.strokeWidth = 26f - i * 7f
            ribbon.color = Color.argb(38 - i * 9, 255, 255, 255)
            val p = Path().apply {
                moveTo(-w * 0.2f, h * (0.72f + i * 0.07f))
                cubicTo(w * 0.35f, h * (0.45f + i * 0.07f), w * 0.65f, h * (0.95f + i * 0.04f), w * 1.2f, h * (0.55f + i * 0.07f))
            }
            c.drawPath(p, ribbon)
        }
        // Vignette
        val vig = Paint().apply {
            shader = RadialGradient(w / 2f, h * 0.45f, h * 0.75f,
                intArrayOf(Color.TRANSPARENT, Color.argb(150, 0, 0, 0)), floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vig)
        return bmp
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * The liquid-glass clock. progress 0 = black AOD, small white condensed clock;
 * progress 1 = huge full-width glass digits over the wallpaper.
 * Digit shapes are a clip path: inside them the wallpaper is drawn blurred,
 * brightened, saturated and offset a few px (refraction), under a white
 * translucent gradient, with a bright top-edge highlight and soft shadow.
 */
@Composable
fun GlassClock(
    settings: LuminaSettings,
    wallpaper: Bitmap,
    blurred: Bitmap,
    timeText: String,
    dateText: String?,
    amPm: String?,
    progress: Float,
    sweep: Float,               // 0..1 light sweep position, <0 = off
    modifier: Modifier = Modifier,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    impulse: Float = 0f,
    phase: Float = 0f,
    mask: Bitmap? = null,       // custom effect-area mask, if any
) {
    val paints = remember { GlassPaints() }
    ComposeCanvas(modifier) {
        val w = size.width; val h = size.height
        if (w <= 0 || h <= 0) return@ComposeCanvas
        val c = drawContext.canvas.nativeCanvas
        val p = progress.coerceIn(0f, 1.06f)
        val fade = p.coerceIn(0f, 1f)

        c.drawColor(Color.BLACK)
        // Wallpaper: fades in, slight zoom-out as the clock springs up.
        if (fade > 0.01f) {
            val zoom = settings.zoom * lerp(1.10f, 1.0f, fade)
            val parX = if (settings.tiltEnabled) -tiltX * settings.tiltSensitivity * w * 0.035f else 0f
            val parY = if (settings.tiltEnabled) tiltY * settings.tiltSensitivity * h * 0.022f else 0f
            // Slight extra zoom so parallax never reveals an edge.
            drawCover(c, wallpaper, w, h, zoom * 1.09f,
                settings.wallpaperOffsetX * w + parX, settings.wallpaperOffsetY * h + parY,
                paints.bitmapPaint.apply { alpha = (255 * fade).toInt(); colorFilter = null })
            if (settings.dynamicEffect != 0) {
                drawDynamicEffect(c, paints, settings, wallpaper, blurred, w, h, fade,
                    tiltX, tiltY, impulse, phase, mask,
                    settings.wallpaperOffsetX * w + parX, settings.wallpaperOffsetY * h + parY, zoom * 1.09f)
            }
            paints.dimPaint.color = Color.argb((settings.dim * fade * 255).toInt(), 0, 0, 0)
            c.drawRect(0f, 0f, w, h, paints.dimPaint)
        }

        // Clock geometry: interpolate small AOD clock -> huge glass clock.
        val hugeWidth = w * 0.97f * settings.clockSize
        val smallWidth = w * 0.34f
        val targetWidth = lerp(smallWidth, hugeWidth, p)
        val centerY = lerp(h * 0.40f, h * 0.285f, fade) + settings.clockY * h * fade
        val paint = paints.textPaint
        paint.textSize = 100f
        val measured = paint.measureText(timeText) * 0.84f   // condensed X squeeze
        val textSize = 100f * targetWidth / max(1f, measured)
        paint.textSize = textSize
        val fm = paint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val baseline = centerY + textHeight / 2f - fm.descent
        val x = w * (0.5f + settings.clockX * fade)

        // Soft shadow under glass digits.
        if (fade > 0.05f) {
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((90 * fade).toInt(), 0, 0, 0)
            drawCondensedText(c, timeText, x, baseline + textSize * 0.035f, paint)
        }

        if (fade > 0.02f) {
            // Glass body: clip to digit shapes.
            paints.path.reset()
            paint.getTextPath(timeText, 0, timeText.length, 0f, 0f, paints.path)
            val m = android.graphics.Matrix().apply {
                setScale(0.84f, 1f)
                postTranslate(x, baseline)
            }
            paints.path.transform(m)
            val save = c.save()
            c.clipPath(paints.path)
            // Refracted frosted wallpaper inside digits (offset = lens shift).
            val zoom = settings.zoom * lerp(1.10f, 1.0f, fade)
            paints.glassBitmapPaint.alpha = (255 * fade).toInt()
            paints.glassBitmapPaint.colorFilter = paints.brightFilter(settings.glassBrightness)
            drawCover(c, blurred, w, h, zoom * 1.09f,
                settings.wallpaperOffsetX * w + w * 0.012f +
                    (if (settings.tiltEnabled) tiltX * settings.tiltSensitivity * settings.refraction * w * 0.02f else 0f),
                settings.wallpaperOffsetY * h - h * 0.006f -
                    (if (settings.tiltEnabled) tiltY * settings.tiltSensitivity * settings.refraction * h * 0.012f else 0f),
                paints.glassBitmapPaint)
            // White translucent vertical gradient.
            paints.fillPaint.shader = LinearGradient(0f, baseline - textHeight, 0f, baseline,
                intArrayOf(
                    Color.argb((settings.glassOpacity * 255 * fade).toInt(), 255, 255, 255),
                    Color.argb((settings.glassOpacity * 0.45f * 255 * fade).toInt(), 255, 255, 255),
                    Color.argb((settings.glassOpacity * 0.75f * 255 * fade).toInt(), 255, 255, 255)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, baseline - textHeight, w, baseline + textSize * 0.1f, paints.fillPaint)
            // Tint wash.
            val tint = LuminaSettings.TINTS[settings.tintIndex]
            if (Color.alpha(tint) > 0) {
                paints.tintPaint.color = Color.argb((70 * fade).toInt(), Color.red(tint), Color.green(tint), Color.blue(tint))
                c.drawRect(0f, baseline - textHeight, w, baseline + textSize * 0.1f, paints.tintPaint)
            }
            // Light sweep across the glass.
            val effectiveSweep = when {
                sweep in 0f..1f -> sweep
                settings.tiltEnabled && settings.lightSweep -> (0.5f + tiltX * 0.55f).coerceIn(0f, 1f)
                else -> -1f
            }
            if (effectiveSweep in 0f..1f) {
                val sx = lerp(-w * 0.35f, w * 1.35f, effectiveSweep)
                val sweepAlpha = if (sweep in 0f..1f) 120 else 52
                paints.sweepPaint.shader = LinearGradient(sx - w * 0.22f, 0f, sx + w * 0.22f, 0f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((sweepAlpha * fade).toInt(), 255, 255, 255), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(0f, baseline - textHeight, w, baseline + textSize * 0.1f, paints.sweepPaint)
            }
            c.restoreToCount(save)
            // Bright edge highlight + faint lower shade.
            paints.strokePaint.strokeWidth = max(1.2f, textSize * 0.012f)
            paints.strokePaint.color = Color.argb((235 * fade).toInt(), 255, 255, 255)
            c.drawPath(paints.path, paints.strokePaint)
            paints.strokePaint.color = Color.argb((60 * fade).toInt(), 0, 0, 0)
            paints.strokePaint.strokeWidth = max(1f, textSize * 0.008f)
            c.save(); c.translate(0f, textSize * 0.012f); c.drawPath(paints.path, paints.strokePaint); c.restore()
        }
        // Plain white AOD digits fade out as glass takes over.
        if (fade < 0.98f) {
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(((1f - fade) * 255).toInt(), 255, 255, 255)
            drawCondensedText(c, timeText, x, baseline, paint)
        }

        // Date: below the small AOD clock, above the huge glass clock.
        if (settings.showDate && dateText != null) {
            val dp = paints.datePaint
            dp.textSize = lerp(w * 0.038f, w * 0.042f, fade)
            val dy = lerp(baseline + textHeight * 0.62f, baseline - textHeight - h * 0.028f, fade)
            dp.color = Color.argb((lerp(200f, 245f, fade)).toInt(), 255, 255, 255)
            dp.setShadowLayer(w * 0.01f, 0f, 2f, Color.argb((120 * fade).toInt(), 0, 0, 0))
            c.drawText(dateText, x, dy, dp)
            dp.clearShadowLayer()
        }
        if (amPm != null && fade > 0.5f) {
            val dp = paints.datePaint
            dp.textSize = w * 0.034f
            dp.color = Color.argb(((fade - 0.5f) * 2 * 230).toInt(), 255, 255, 255)
            c.drawText(amPm, x, baseline + h * 0.045f, dp)
        }
    }
}

private fun drawCondensedText(c: Canvas, text: String, centerX: Float, baseline: Float, paint: Paint) {
    c.save()
    c.translate(centerX, baseline)
    c.scale(0.84f, 1f)
    c.drawText(text, 0f, 0f, paint)
    c.restore()
}

internal fun drawCover(c: Canvas, bmp: Bitmap, w: Float, h: Float, zoom: Float, dx: Float, dy: Float, paint: Paint) {
    val scale = max(w / bmp.width, h / bmp.height) * zoom
    val dw = bmp.width * scale; val dh = bmp.height * scale
    val left = (w - dw) / 2f + dx; val top = (h - dh) / 2f + dy
    c.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), paint)
}

class GlassPaints {
    val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val glassBitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val dimPaint = Paint()
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val tintPaint = Paint()
    val sweepPaint = Paint()
    val path = Path()
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.04f
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    val effectPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var filterKey = -1f
    private var filter: ColorMatrixColorFilter? = null
    fun brightFilter(brightness: Float): ColorMatrixColorFilter {
        if (filter == null || filterKey != brightness) {
            val b = 1f + brightness * 0.85f
            val lift = brightness * 42f
            val sat = 1f + brightness * 0.45f
            val cm = ColorMatrix().apply { setSaturation(sat) }
            val bright = ColorMatrix(floatArrayOf(
                b, 0f, 0f, 0f, lift, 0f, b, 0f, 0f, lift, 0f, 0f, b, 0f, lift, 0f, 0f, 0f, 1f, 0f))
            bright.preConcat(cm)
            filter = ColorMatrixColorFilter(bright); filterKey = brightness
        }
        return filter!!
    }
    @Suppress("unused") private val keepMin = min(1, 2)
}
