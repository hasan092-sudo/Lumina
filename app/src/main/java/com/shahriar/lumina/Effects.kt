package com.shahriar.lumina

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.cos

/**
 * Dynamic effects (original code): Water Drop lenses, Waves displacement,
 * Liquid Glass blobs. Amplitude grows with shake impulse and settles via the
 * TiltMath spring. With a custom brush mask the effect is composited through
 * it (DST_IN) so it renders only where the user painted.
 */
internal fun drawDynamicEffect(
    c: Canvas, paints: GlassPaints, settings: LuminaSettings,
    wallpaper: Bitmap, blurred: Bitmap, w: Float, h: Float, fade: Float,
    tiltX: Float, tiltY: Float, impulse: Float, phase: Float,
    mask: Bitmap?, baseDx: Float, baseDy: Float, zoom: Float,
) {
    val amp = (0.35f + settings.refraction) * (1f + impulse * 1.6f)
    val layer = if (mask != null && settings.effectArea == 1) c.saveLayer(0f, 0f, w, h, null) else -1
    when (settings.dynamicEffect) {
        1 -> { // Water Drop
            val drops = arrayOf(
                floatArrayOf(0.24f, 0.52f, 0.085f), floatArrayOf(0.72f, 0.44f, 0.065f),
                floatArrayOf(0.55f, 0.68f, 0.10f), floatArrayOf(0.33f, 0.82f, 0.055f),
                floatArrayOf(0.84f, 0.78f, 0.075f), floatArrayOf(0.14f, 0.30f, 0.045f),
            )
            drops.forEachIndexed { i, d ->
                val wobble = sin(phase * 1.7f + i * 1.9f) * 0.006f * amp
                val cx = w * (d[0] + tiltX * 0.018f * settings.tiltSensitivity)
                val cy = h * (d[1] + wobble - tiltY * 0.010f * settings.tiltSensitivity)
                val r = w * d[2] * (1f + impulse * 0.22f)
                val save = c.save()
                paints.path.reset(); paints.path.addCircle(cx, cy, r, Path.Direction.CW)
                c.clipPath(paints.path)
                paints.effectPaint.alpha = (205 * fade).toInt()
                paints.effectPaint.colorFilter = paints.brightFilter(0.35f + settings.refraction * 0.4f)
                drawCover(c, wallpaper, w, h, zoom * (1f + 0.10f * amp),
                    baseDx + (w / 2f - cx) * 0.06f * amp, baseDy + (h / 2f - cy) * 0.04f * amp,
                    paints.effectPaint)
                paints.fillPaint.shader = RadialGradient(cx - r * 0.35f, cy - r * 0.4f, r * 1.15f,
                    intArrayOf(Color.argb((48 * fade).toInt(), 255, 255, 255), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, r, paints.fillPaint)
                c.restoreToCount(save)
                paints.strokePaint.strokeWidth = max(1.2f, r * 0.045f)
                paints.strokePaint.color = Color.argb((95 * fade).toInt(), 255, 255, 255)
                c.drawCircle(cx, cy, r, paints.strokePaint)
                if (impulse > 0.05f) {
                    val ringR = r * (1.25f + (phase * 0.9f + i * 0.37f) % 1f * 0.9f)
                    paints.strokePaint.strokeWidth = max(1f, r * 0.03f)
                    paints.strokePaint.color =
                        Color.argb((110 * fade * impulse.coerceIn(0f, 1f)).toInt(), 255, 255, 255)
                    c.drawCircle(cx, cy, ringR, paints.strokePaint)
                }
                paints.dotPaint.color = Color.argb((130 * fade).toInt(), 255, 255, 255)
                c.drawCircle(cx - r * 0.38f, cy - r * 0.42f, r * 0.13f, paints.dotPaint)
            }
        }
        2 -> { // Waves
            val strips = 30
            val stripH = h / strips
            paints.effectPaint.alpha = (255 * fade).toInt()
            paints.effectPaint.colorFilter = paints.brightFilter(0.18f + settings.refraction * 0.3f)
            for (i in 0 until strips) {
                val y = i * stripH
                val dx = sin(y / h * 9f + phase * 2.6f + tiltX * 2.2f) * w * 0.016f * amp
                val save = c.save()
                c.clipRect(0f, y, w, y + stripH + 1f)
                drawCover(c, blurred, w, h, zoom, baseDx + dx, baseDy, paints.effectPaint)
                c.restoreToCount(save)
            }
            paints.strokePaint.strokeWidth = h * 0.006f
            for (k in 0..2) {
                paints.strokePaint.color = Color.argb(((46 - k * 12) * fade).toInt(), 255, 255, 255)
                paints.path.reset()
                var x = 0f
                while (x <= w) {
                    val y = h * (0.34f + k * 0.22f) +
                        sin(x / w * 6.28f + phase * 2.2f + k * 1.4f) * h * 0.018f * amp
                    if (x == 0f) paints.path.moveTo(x, y) else paints.path.lineTo(x, y)
                    x += w / 24f
                }
                c.drawPath(paints.path, paints.strokePaint)
            }
        }
        3 -> { // Liquid Glass blobs
            val blobs = arrayOf(
                floatArrayOf(0.28f, 0.58f, 0.30f), floatArrayOf(0.78f, 0.36f, 0.24f),
                floatArrayOf(0.60f, 0.86f, 0.34f),
            )
            blobs.forEachIndexed { i, b ->
                val cx = w * (b[0] + tiltX * 0.05f * settings.tiltSensitivity +
                    sin(phase * 0.6f + i * 2.1f) * 0.012f * amp)
                val cy = h * (b[1] - tiltY * 0.03f * settings.tiltSensitivity +
                    cos(phase * 0.5f + i * 1.7f) * 0.010f * amp)
                val r = w * b[2] * (1f + impulse * 0.10f)
                val save = c.save()
                paints.path.reset(); paints.path.addCircle(cx, cy, r, Path.Direction.CW)
                c.clipPath(paints.path)
                paints.effectPaint.alpha = (225 * fade).toInt()
                paints.effectPaint.colorFilter = paints.brightFilter(0.30f + settings.refraction * 0.45f)
                drawCover(c, blurred, w, h, zoom, baseDx + tiltX * w * 0.03f * amp,
                    baseDy - tiltY * h * 0.02f * amp, paints.effectPaint)
                paints.fillPaint.shader = LinearGradient(cx, cy - r, cx, cy + r,
                    intArrayOf(Color.argb((85 * fade).toInt(), 255, 255, 255),
                        Color.argb((18 * fade).toInt(), 255, 255, 255),
                        Color.argb((60 * fade).toInt(), 255, 255, 255)),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, r, paints.fillPaint)
                c.restoreToCount(save)
                paints.strokePaint.strokeWidth = max(1.4f, r * 0.012f)
                paints.strokePaint.color = Color.argb((170 * fade).toInt(), 255, 255, 255)
                c.drawCircle(cx, cy, r, paints.strokePaint)
            }
        }
    }
    if (layer >= 0 && mask != null) {
        paints.maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawBitmap(mask, null, RectF(0f, 0f, w, h), paints.maskPaint)
        paints.maskPaint.xfermode = null
        c.restoreToCount(layer)
    }
}
