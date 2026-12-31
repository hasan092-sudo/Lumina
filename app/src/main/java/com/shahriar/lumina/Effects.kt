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
    val layer = if (mask != null && settings.effectArea in 1..3) c.saveLayer(0f, 0f, w, h, null) else -1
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
        5 -> drawGlint(c, paints, settings, w, h, fade, tiltX, tiltY, phase)
        6 -> drawGlow(c, paints, settings, w, h, fade, phase, impulse)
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
        paints.maskPaint.xfermode = PorterDuffXfermode(if (settings.effectArea == 3) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN)
        c.drawBitmap(mask, null, RectF(0f, 0f, w, h), paints.maskPaint)
        paints.maskPaint.xfermode = null
        c.restoreToCount(layer)
    }
}

/**
 * Wiggle: the wallpaper photo itself deforms through a mesh (jelly/bubble),
 * driven by the WiggleSim spring. [weights] are per-vertex effect-area
 * weights (1 = full jelly, feathered to 0 outside the brushed area; null =
 * full screen). Vertices are reused buffers — no per-frame allocation.
 */
internal class WiggleMesh(val cols: Int = 28, val rows: Int = 48) {
    val verts = FloatArray((cols + 1) * (rows + 1) * 2)
}

internal fun drawWiggleWallpaper(
    c: Canvas, mesh: WiggleMesh, bmp: Bitmap, w: Float, h: Float,
    zoom: Float, dx: Float, dy: Float, paint: Paint,
    wiggleX: Float, wiggleY: Float, strength: Float, weights: FloatArray?,
    fitWhole: Boolean = false, refraction: Float = 0.5f,
) {
    if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return
    val scale = (if (fitWhole) kotlin.math.min(w / bmp.width, h / bmp.height) else max(w / bmp.width, h / bmp.height)) * zoom
    val dw = bmp.width * scale; val dh = bmp.height * scale
    var left = (w - dw) / 2f + dx; var top = (h - dh) / 2f + dy
    if (!fitWhole) { // cover: never open edge gaps
        left = if (dw >= w) left.coerceIn(w - dw, 0f) else (w - dw) / 2f
        top = if (dh >= h) top.coerceIn(h - dh, 0f) else (h - dh) / 2f
    }
    // Refraction slider visibly scales the jelly (was clock-only = dead
    // in the picture+Wiggle scope).
    val maxDisp = WiggleSim.maxDisplacementPx(w, strength) *
        (0.55f + refraction.coerceIn(0f, 1f) * 0.9f)
    val mag = kotlin.math.sqrt(wiggleX * wiggleX + wiggleY * wiggleY)
    // Bubble centre drifts with the throw direction.
    val bcx = 0.5f + wiggleX * 0.18f; val bcy = 0.48f + wiggleY * 0.14f
    var i = 0
    for (row in 0..mesh.rows) {
        val v = row.toFloat() / mesh.rows
        for (col in 0..mesh.cols) {
            val u = col.toFloat() / mesh.cols
            val env = WiggleSim.envelope(u, v)
            // Painted area: mask already localises, so envelope only
            // softens (0.55..1) instead of killing edge-painted jelly.
            // Mask was painted in SCREEN fractions; the mesh spans the
            // (larger) cover-fit bitmap rect. Sample weights at this
            // vertex's screen position so jelly lands exactly where he
            // painted, editor and wallpaper alike.
            val rawW = if (weights == null) 1f else {
                val sx = ((left + dw * u) / w).coerceIn(0f, 1f) * mesh.cols
                val sy = ((top + dh * v) / h).coerceIn(0f, 1f) * mesh.rows
                val x0 = sx.toInt().coerceIn(0, mesh.cols - 1)
                val y0 = sy.toInt().coerceIn(0, mesh.rows - 1)
                val fx = sx - x0; val fy = sy - y0
                val i00 = y0 * (mesh.cols + 1) + x0
                val topW = weights[i00] * (1f - fx) + weights[i00 + 1] * fx
                val botW = weights[i00 + mesh.cols + 1] * (1f - fx) +
                    weights[i00 + mesh.cols + 2] * fx
                topW * (1f - fy) + botW * fy
            }
            val weight = rawW * (if (weights != null) 0.8f + 0.2f * env else env)
            // Directional jelly shear, stronger mid-height, phase-shifted by row
            // so the photo ripples instead of translating rigidly.
            // Isotropic deformation (v2.5.7): both axes displace at full
            // strength everywhere in the painted area. The old oy factor
            // (0.72+0.28*cos(u*pi)) cancelled vertical motion at screen
            // centre, so a right-to-left stroke only moved right-left.
            val shear = 0.85f + 0.15f * sin(v * 3.14159f + wiggleX * 1.6f)
            var ox = wiggleX * maxDisp * weight * shear
            var oy = wiggleY * maxDisp * weight * (0.85f + 0.15f * cos(u * 3.14159f))
            // Bubble bulge: push vertices away from the bubble centre.
            val du = u - bcx; val dv = (v - bcy) * 0.62f
            val dist2 = du * du + dv * dv
            val bulge = mag * maxDisp * 0.85f * weight *
                kotlin.math.exp(-dist2 / 0.055f)
            val len = kotlin.math.sqrt(dist2) + 0.0001f
            ox += du / len * bulge
            oy += dv / len * bulge
            // Squash-and-stretch around the centre (jelly volume feel).
            val squashX = 1f - wiggleY * 0.07f * weight + kotlin.math.abs(wiggleX) * 0.035f * weight
            val squashY = 1f + wiggleY * 0.05f * weight - kotlin.math.abs(wiggleX) * 0.035f * weight
            val x = left + dw * (0.5f + (u - 0.5f) * squashX) + ox
            val y = top + dh * (0.5f + (v - 0.5f) * squashY) + oy
            mesh.verts[i++] = x; mesh.verts[i++] = y
        }
    }
    c.drawBitmapMesh(bmp, mesh.cols, mesh.rows, mesh.verts, 0, null, 0, paint)
}

/** Per-vertex mask weights with feathered edges (blurred grid). */
internal fun maskWeights(mask: Bitmap, cols: Int, rows: Int, invert: Boolean = false): FloatArray? {
    if (mask.isRecycled || mask.width <= 0 || mask.height <= 0) return null
    val px = IntArray(mask.width * mask.height)
    mask.getPixels(px, 0, mask.width, 0, 0, mask.width, mask.height)
    var weights = FloatArray((cols + 1) * (rows + 1))
    // Cell-MAX sampling: a thin painted stroke between grid vertices was
    // missed by point sampling, weights read empty, and the old fallback
    // jellied the WHOLE picture (his report). Sample the whole cell.
    for (row in 0..rows) for (col in 0..cols) {
        val x0 = ((col - 0.5f) / cols * mask.width).toInt().coerceIn(0, mask.width - 1)
        val x1 = ((col + 0.5f) / cols * mask.width).toInt().coerceIn(0, mask.width - 1)
        val y0 = ((row - 0.5f) / rows * mask.height).toInt().coerceIn(0, mask.height - 1)
        val y1 = ((row + 0.5f) / rows * mask.height).toInt().coerceIn(0, mask.height - 1)
        var a = 0f
        var y = y0
        while (y <= y1) {
            var x = x0
            while (x <= x1) {
                val v = (px[y * mask.width + x] ushr 24) / 255f
                if (v > a) a = v
                x += 2
            }
            y += 2
        }
        weights[row * (cols + 1) + col] = if (invert) 1f - a else a
    }
    // NO full-image fallback: Custom/Subject means ONLY the painted area
    // moves; nothing painted = perfectly still. Full image is area 0.
    // Two box-blur passes over the grid = feathered falloff, no hard seams.
    repeat(2) {
        val src = weights; val dst = FloatArray(src.size)
        for (row in 0..rows) for (col in 0..cols) {
            var sum = 0f; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = col + dx; val yy = row + dy
                if (xx in 0..cols && yy in 0..rows) { sum += src[yy * (cols + 1) + xx]; n++ }
            }
            dst[row * (cols + 1) + col] = sum / n
        }
        weights = dst
    }
    // Boost so a small painted area deforms at full strength (feathering
    // diluted it to invisibility); outside stays exactly 0 = still.
    if (!invert) for (i in weights.indices)
        weights[i] = (weights[i] * 1.9f).coerceAtMost(1f)
    return weights
}

/** Glint: holographic iridescent sheen + sparkle that follow tilt angle. */
internal fun drawGlint(
    c: Canvas, paints: GlassPaints, settings: LuminaSettings,
    w: Float, h: Float, fade: Float, tiltX: Float, tiltY: Float, phase: Float,
) {
    val centre = GlintLogic.sheenCentre(tiltX, tiltY)
    val strength = GlintLogic.sheenStrength(tiltX, tiltY, settings.glintIntensity)
    val cx = centre * w
    val band = w * 0.55f
    val a = (150 * fade * strength).toInt().coerceIn(0, 255)
    paints.fillPaint.shader = LinearGradient(cx - band, h * 0.15f, cx + band, h * 0.85f,
        intArrayOf(Color.TRANSPARENT,
            Color.argb(a / 3, 125, 211, 252), Color.argb(a, 255, 255, 255),
            Color.argb(a / 2, 249, 168, 212), Color.argb(a / 3, 167, 243, 208),
            Color.TRANSPARENT),
        floatArrayOf(0f, 0.32f, 0.5f, 0.66f, 0.8f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, paints.fillPaint)
    paints.fillPaint.shader = null
    // Deterministic sparkles whose brightness follows the sheen position.
    for (i in 0 until 46) {
        val fx = ((i * 2654435761L) % 1000) / 1000f
        val fy = ((i * 40503L + 7717) % 1000) / 1000f
        val near = 1f - kotlin.math.abs(fx - centre).coerceIn(0f, 1f)
        val twinkle = 0.55f + 0.45f * sin(phase * 2.4f + i * 1.71f)
        val alpha = (200 * fade * strength * near * near * twinkle).toInt().coerceIn(0, 255)
        if (alpha < 6) continue
        paints.dotPaint.color = Color.argb(alpha, 255, 255, 255)
        val r = w * (0.0022f + (i % 4) * 0.0011f)
        c.drawCircle(fx * w, fy * h, r, paints.dotPaint)
        paints.strokePaint.strokeWidth = max(1f, r * 0.55f)
        paints.strokePaint.color = Color.argb(alpha / 2, 255, 255, 255)
        c.drawLine(fx * w - r * 3.2f, fy * h, fx * w + r * 3.2f, fy * h, paints.strokePaint)
        c.drawLine(fx * w, fy * h - r * 3.2f, fx * w, fy * h + r * 3.2f, paints.strokePaint)
    }
}

/** Glowing: slow breathing light + drifting soft shadows over the wallpaper. */
internal fun drawGlow(
    c: Canvas, paints: GlassPaints, settings: LuminaSettings,
    w: Float, h: Float, fade: Float, phase: Float, impulse: Float,
) {
    val speed = 0.25f + settings.glowSpeed * 1.15f
    val breath = 0.5f + 0.5f * sin(phase * speed * 1.9f)
    val strength = settings.glowIntensity * (0.55f + 0.45f * breath) * (1f + impulse * 0.5f)
    val glows = arrayOf(
        floatArrayOf(0.28f, 0.34f, 0.62f, 255f, 214f, 165f),
        floatArrayOf(0.76f, 0.58f, 0.55f, 249f, 168f, 212f),
        floatArrayOf(0.5f, 0.86f, 0.6f, 167f, 243f, 208f),
    )
    glows.forEachIndexed { i, g ->
        val drift = sin(phase * speed * 0.6f + i * 2.1f) * 0.035f
        val cx = w * (g[0] + drift); val cy = h * (g[1] + cos(phase * speed * 0.5f + i) * 0.02f)
        val r = w * g[2] * (0.92f + 0.14f * breath)
        val a = (105 * fade * strength).toInt().coerceIn(0, 255)
        paints.fillPaint.shader = RadialGradient(cx, cy, r,
            intArrayOf(Color.argb(a, g[3].toInt(), g[4].toInt(), g[5].toInt()), Color.TRANSPARENT),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, paints.fillPaint)
    }
    paints.fillPaint.shader = null
    // Drifting soft shadow bands (light-and-shadow breathing).
    for (i in 0..1) {
        val y = h * (0.3f + i * 0.42f + sin(phase * speed * 0.45f + i * 2.6f) * 0.05f)
        val a = (52 * fade * settings.glowIntensity * (1f - breath * 0.6f)).toInt().coerceIn(0, 255)
        paints.fillPaint.shader = LinearGradient(0f, y - h * 0.16f, 0f, y + h * 0.16f,
            intArrayOf(Color.TRANSPARENT, Color.argb(a, 0, 0, 0), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, y - h * 0.16f, w, y + h * 0.16f, paints.fillPaint)
    }
    paints.fillPaint.shader = null
}
