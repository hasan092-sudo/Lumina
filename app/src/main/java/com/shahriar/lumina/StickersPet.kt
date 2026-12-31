package com.shahriar.lumina

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Original code-drawn stickers + pet companion. No copied art, no emoji:
 * every shape is vector paths drawn here.
 */
internal fun drawSticker(
    c: Canvas, paints: GlassPaints, st: Sticker,
    w: Float, h: Float, fade: Float, wiggleOffsetX: Float, photo: Bitmap,
) {
    val cx = st.x * w + wiggleOffsetX
    val cy = st.y * h
    val r = w * 0.055f * st.scale
    val p = paints.dotPaint
    val save = c.save()
    c.translate(cx, cy)
    c.rotate(st.rotation + wiggleOffsetX * 0.35f)
    // Soft shadow disc behind every sticker.
    p.color = Color.argb((70 * fade).toInt(), 0, 0, 0)
    c.drawCircle(r * 0.08f, r * 0.14f, r * 1.02f, p)
    fun col(argb: Int, alphaScale: Float = 1f): Int =
        Color.argb((Color.alpha(argb) * fade * alphaScale).toInt(),
            Color.red(argb), Color.green(argb), Color.blue(argb))
    when (st.type) {
        0 -> { // Star
            val path = Path()
            for (i in 0 until 10) {
                val ang = -Math.PI / 2 + i * Math.PI / 5
                val rad = if (i % 2 == 0) r else r * 0.48f
                val x = (cos(ang) * rad).toFloat(); val y = (sin(ang) * rad).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            p.color = col(0xFFFBBF24.toInt()); c.drawPath(path, p)
            p.color = col(0xFFFDE68A.toInt()); c.drawCircle(-r * 0.2f, -r * 0.25f, r * 0.18f, p)
        }
        1 -> { // Heart
            val path = Path().apply {
                moveTo(0f, r * 0.85f)
                cubicTo(-r * 1.25f, r * 0.1f, -r * 0.85f, -r * 0.95f, 0f, -r * 0.35f)
                cubicTo(r * 0.85f, -r * 0.95f, r * 1.25f, r * 0.1f, 0f, r * 0.85f)
            }
            p.color = col(0xFFF43F5E.toInt()); c.drawPath(path, p)
            p.color = col(0xFFFDA4AF.toInt()); c.drawCircle(-r * 0.38f, -r * 0.3f, r * 0.2f, p)
        }
        2 -> { // Flower
            for (k in 0 until 6) {
                val ang = k * Math.PI / 3
                p.color = col(0xFFF9A8D4.toInt())
                c.drawCircle((cos(ang) * r * 0.58f).toFloat(), (sin(ang) * r * 0.58f).toFloat(), r * 0.5f, p)
            }
            p.color = col(0xFFFDE68A.toInt()); c.drawCircle(0f, 0f, r * 0.42f, p)
            p.color = col(0xFFF59E0B.toInt()); c.drawCircle(0f, 0f, r * 0.2f, p)
        }
        3 -> { // Paw
            p.color = col(0xFFC4B5FD.toInt())
            c.drawOval(RectF(-r * 0.62f, -r * 0.1f, r * 0.62f, r * 0.85f), p)
            listOf(-0.78f to -0.35f, -0.28f to -0.68f, 0.28f to -0.68f, 0.78f to -0.35f).forEach { (fx, fy) ->
                c.drawOval(RectF(r * fx - r * 0.26f, r * fy - r * 0.34f, r * fx + r * 0.26f, r * fy + r * 0.34f), p)
            }
        }
        4 -> { // Moon
            p.color = col(0xFFFDE68A.toInt()); c.drawCircle(0f, 0f, r, p)
            val save2 = c.save()
            val path = Path().apply { addCircle(0f, 0f, r, Path.Direction.CW) }
            c.clipPath(path)
            p.color = col(0xFF1E1B4B.toInt()); c.drawCircle(r * 0.55f, -r * 0.3f, r * 0.85f, p)
            c.restoreToCount(save2)
            p.color = col(0xFFFFFFFF.toInt()); c.drawCircle(r * 0.62f, r * 0.55f, r * 0.12f, p)
        }
        5 -> { // Sun
            paints.strokePaint.strokeWidth = r * 0.16f
            paints.strokePaint.strokeCap = Paint.Cap.ROUND
            paints.strokePaint.color = col(0xFFFBBF24.toInt())
            for (k in 0 until 8) {
                val ang = k * Math.PI / 4
                c.drawLine((cos(ang) * r * 0.78f).toFloat(), (sin(ang) * r * 0.78f).toFloat(),
                    (cos(ang) * r * 1.12f).toFloat(), (sin(ang) * r * 1.12f).toFloat(), paints.strokePaint)
            }
            p.color = col(0xFFF59E0B.toInt()); c.drawCircle(0f, 0f, r * 0.68f, p)
            p.color = col(0xFFFDE68A.toInt()); c.drawCircle(-r * 0.2f, -r * 0.2f, r * 0.24f, p)
        }
        6 -> { // Butterfly
            p.color = col(0xFF38BDF8.toInt())
            c.drawOval(RectF(-r * 1.05f, -r * 0.85f, -r * 0.05f, r * 0.05f), p)
            c.drawOval(RectF(r * 0.05f, -r * 0.85f, r * 1.05f, r * 0.05f), p)
            p.color = col(0xFF818CF8.toInt())
            c.drawOval(RectF(-r * 0.85f, r * 0.0f, -r * 0.05f, r * 0.8f), p)
            c.drawOval(RectF(r * 0.05f, r * 0.0f, r * 0.85f, r * 0.8f), p)
            p.color = col(0xFF1E293B.toInt())
            c.drawOval(RectF(-r * 0.13f, -r * 0.75f, r * 0.13f, r * 0.85f), p)
            p.color = col(0xFFFFFFFF.toInt())
            c.drawCircle(-r * 0.55f, -r * 0.4f, r * 0.14f, p)
            c.drawCircle(r * 0.55f, -r * 0.4f, r * 0.14f, p)
        }
        7 -> { // Crown
            val path = Path().apply {
                moveTo(-r, r * 0.65f); lineTo(-r, -r * 0.45f); lineTo(-r * 0.45f, r * 0.05f)
                lineTo(0f, -r * 0.85f); lineTo(r * 0.45f, r * 0.05f); lineTo(r, -r * 0.45f)
                lineTo(r, r * 0.65f); close()
            }
            p.color = col(0xFFFBBF24.toInt()); c.drawPath(path, p)
            p.color = col(0xFFF43F5E.toInt()); c.drawCircle(0f, r * 0.28f, r * 0.18f, p)
            p.color = col(0xFF38BDF8.toInt())
            c.drawCircle(-r * 0.55f, r * 0.32f, r * 0.13f, p)
            c.drawCircle(r * 0.55f, r * 0.32f, r * 0.13f, p)
        }
        in 9..11 -> { // Trendy label sticker (pill + word)
            val words = listOf("LOVE", "COOL", "WOW")
            val cols = listOf(0xFFF43F5E.toInt(), 0xFF2563EB.toInt(), 0xFFF59E0B.toInt())
            p.color = col(cols[st.type - 9])
            c.drawRoundRect(RectF(-r * 1.5f, -r * 0.52f, r * 1.5f, r * 0.52f), r * 0.52f, r * 0.52f, p)
            p.color = col(0xFFFFFFFF.toInt())
            p.textAlign = Paint.Align.CENTER; p.textSize = r * 0.62f
            p.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            c.drawText(words[st.type - 9], 0f, r * 0.22f, p)
        }
        else -> { // Photo sticker: user's photo in a blob mask with white rim
            val path = Path()
            for (i in 0..24) {
                val ang = i * Math.PI * 2 / 24
                val rad = r * (1f + 0.10f * sin(ang * 3).toFloat())
                val x = (cos(ang) * rad).toFloat(); val y = (sin(ang) * rad).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            p.color = col(0xFFFFFFFF.toInt()); c.drawPath(path, p)
            val save2 = c.save()
            c.scale(0.88f, 0.88f)
            c.clipPath(path)
            val scale = max(r * 2 / photo.width, r * 2 / photo.height)
            val dw = photo.width * scale; val dh = photo.height * scale
            paints.effectPaint.alpha = (255 * fade).toInt()
            paints.effectPaint.colorFilter = null
            c.drawBitmap(photo, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), paints.effectPaint)
            c.restoreToCount(save2)
        }
    }
    c.restoreToCount(save)
}

/**
 * Pet companion (cat/dog/bunny), drawn in code: breathing, blinking, tail
 * wag, leans with tilt, startled bounce on shake, sleepy at night, charging
 * bolt from the real battery state.
 */
internal fun drawPet(
    c: Canvas, paints: GlassPaints, settings: LuminaSettings,
    w: Float, h: Float, fade: Float, phase: Float,
    tiltX: Float, impulse: Float, charging: Boolean, hour: Int, musicPlaying: Boolean = false,
) {
    val pose = PetLogic.pose(hour, charging, impulse)
    val bounce = when {
        pose == "startled" -> kotlin.math.abs(sin(phase * 14f)) * h * 0.02f * impulse
        musicPlaying -> kotlin.math.abs(sin(phase * 6.5f)) * h * 0.012f // dances to music
        else -> 0f
    }
    val cx = settings.petX * w + tiltX * w * 0.015f
    val cy = settings.petY * h - bounce
    val r = w * 0.085f
    val breath = 1f + sin(phase * 2.2f) * 0.025f
    val blink = (phase % 3.7f) > 3.55f || pose == "sleepy"
    val p = paints.dotPaint
    fun col(argb: Int): Int = Color.argb((Color.alpha(argb) * fade).toInt(),
        Color.red(argb), Color.green(argb), Color.blue(argb))
    val body = when (settings.petType) {
        1 -> 0xFFD6A35C.toInt(); 2 -> 0xFFE5E7EB.toInt(); else -> 0xFF9CA3AF.toInt()
    }
    val dark = when (settings.petType) {
        1 -> 0xFF92400E.toInt(); 2 -> 0xFFF9A8D4.toInt(); else -> 0xFF4B5563.toInt()
    }
    val save = c.save()
    c.translate(cx, cy)
    c.rotate(tiltX * 7f)
    // Shadow + tail
    p.color = Color.argb((80 * fade).toInt(), 0, 0, 0)
    c.drawOval(RectF(-r * 0.95f, r * 0.92f, r * 0.95f, r * 1.22f), p)
    paints.strokePaint.strokeWidth = r * 0.20f
    paints.strokePaint.strokeCap = Paint.Cap.ROUND
    paints.strokePaint.color = col(dark)
    val wag = sin(phase * if (pose == "startled") 16f else if (musicPlaying) 11f else 5f) * r * 0.35f
    val tail = Path().apply {
        moveTo(r * 0.75f, r * 0.75f)
        quadTo(r * 1.5f, r * 0.55f + wag * 0.4f, r * 1.45f, -r * 0.25f + wag)
    }
    c.drawPath(tail, paints.strokePaint)
    // Body + belly
    p.color = col(body)
    c.drawOval(RectF(-r * 0.95f * breath, r * 0.05f, r * 0.95f * breath, r * 1.15f), p)
    p.color = col(0xFFFFFFFF.toInt())
    c.drawOval(RectF(-r * 0.52f, r * 0.38f, r * 0.52f, r * 1.08f), p)
    // Ears per species
    p.color = col(body)
    when (settings.petType) {
        1 -> { // Dog floppy ears
            c.drawOval(RectF(-r * 1.05f, -r * 1.15f, -r * 0.45f, -r * 0.05f), p)
            c.drawOval(RectF(r * 0.45f, -r * 1.15f, r * 1.05f, -r * 0.05f), p)
        }
        2 -> { // Bunny long ears
            val flop = if (pose == "sleepy") r * 0.25f else 0f
            c.drawOval(RectF(-r * 0.62f, -r * 2.15f + flop, -r * 0.18f, -r * 0.75f), p)
            c.drawOval(RectF(r * 0.18f, -r * 2.15f + flop, r * 0.62f, -r * 0.75f), p)
            p.color = col(dark)
            c.drawOval(RectF(-r * 0.5f, -r * 1.95f + flop, -r * 0.3f, -r * 0.95f), p)
            c.drawOval(RectF(r * 0.3f, -r * 1.95f + flop, r * 0.5f, -r * 0.95f), p)
            p.color = col(body)
        }
        else -> { // Cat triangle ears
            val earL = Path().apply {
                moveTo(-r * 0.78f, -r * 0.72f); lineTo(-r * 0.82f, -r * 1.5f); lineTo(-r * 0.18f, -r * 1.02f); close()
            }
            val earR = Path().apply {
                moveTo(r * 0.78f, -r * 0.72f); lineTo(r * 0.82f, -r * 1.5f); lineTo(r * 0.18f, -r * 1.02f); close()
            }
            c.drawPath(earL, p); c.drawPath(earR, p)
            p.color = col(0xFFF9A8D4.toInt())
            c.drawCircle(-r * 0.55f, -r * 1.05f, r * 0.14f, p)
            c.drawCircle(r * 0.55f, -r * 1.05f, r * 0.14f, p)
            p.color = col(body)
        }
    }
    // Head
    c.drawCircle(0f, -r * 0.55f, r * 0.92f * breath, p)
    // Muzzle + nose + mouth
    p.color = col(0xFFFFFFFF.toInt())
    c.drawOval(RectF(-r * 0.42f, -r * 0.48f, r * 0.42f, r * 0.08f), p)
    p.color = col(0xFFF43F5E.toInt())
    c.drawOval(RectF(-r * 0.13f, -r * 0.42f, r * 0.13f, -r * 0.22f), p)
    paints.strokePaint.strokeWidth = max(1.4f, r * 0.045f)
    paints.strokePaint.color = col(0xFF374151.toInt())
    if (pose == "startled") {
        p.color = col(0xFF374151.toInt())
        c.drawCircle(0f, -r * 0.02f, r * 0.13f, p) // little "o" mouth
    } else {
        c.drawArc(RectF(-r * 0.24f, -r * 0.3f, 0f, r * 0.02f), 20f, 120f, false, paints.strokePaint)
        c.drawArc(RectF(0f, -r * 0.3f, r * 0.24f, r * 0.02f), 40f, 120f, false, paints.strokePaint)
    }
    // Eyes (blink / sleepy closed / startled wide)
    if (blink) {
        paints.strokePaint.strokeWidth = max(1.8f, r * 0.06f)
        c.drawArc(RectF(-r * 0.55f, -r * 0.85f, -r * 0.2f, -r * 0.55f), 15f, 150f, false, paints.strokePaint)
        c.drawArc(RectF(r * 0.2f, -r * 0.85f, r * 0.55f, -r * 0.55f), 15f, 150f, false, paints.strokePaint)
    } else {
        val eyeR = if (pose == "startled") r * 0.17f else r * 0.115f
        p.color = col(0xFF111827.toInt())
        c.drawCircle(-r * 0.37f, -r * 0.72f, eyeR, p)
        c.drawCircle(r * 0.37f, -r * 0.72f, eyeR, p)
        p.color = col(0xFFFFFFFF.toInt())
        c.drawCircle(-r * 0.41f, -r * 0.78f, eyeR * 0.38f, p)
        c.drawCircle(r * 0.33f, -r * 0.78f, eyeR * 0.38f, p)
    }
    // Cheeks
    p.color = Color.argb((110 * fade).toInt(), 249, 168, 212)
    c.drawCircle(-r * 0.66f, -r * 0.35f, r * 0.17f, p)
    c.drawCircle(r * 0.66f, -r * 0.35f, r * 0.17f, p)
    // Paws
    p.color = col(body)
    c.drawOval(RectF(-r * 0.78f, r * 0.95f, -r * 0.22f, r * 1.28f), p)
    c.drawOval(RectF(r * 0.22f, r * 0.95f, r * 0.78f, r * 1.28f), p)
    if (charging) {
        // Real charging state: gold bolt badge.
        val bx = r * 0.95f; val by = -r * 1.35f
        p.color = col(0xFFFBBF24.toInt()); c.drawCircle(bx, by, r * 0.42f, p)
        val bolt = Path().apply {
            moveTo(bx + r * 0.08f, by - r * 0.3f); lineTo(bx - r * 0.18f, by + r * 0.05f)
            lineTo(bx - r * 0.01f, by + r * 0.05f); lineTo(bx - r * 0.08f, by + r * 0.3f)
            lineTo(bx + r * 0.18f, by - r * 0.05f); lineTo(bx + r * 0.01f, by - r * 0.05f); close()
        }
        p.color = col(0xFFFFFFFF.toInt()); c.drawPath(bolt, p)
    }
    if (pose == "sleepy") {
        // Floating Z letters
        val tp = paints.customTextPaint(0)
        tp.textSize = r * 0.55f
        tp.color = Color.argb((200 * fade).toInt(), 255, 255, 255)
        val floatY = sin(phase * 1.6f) * r * 0.12f
        c.drawText("z", r * 1.05f, -r * 1.5f + floatY, tp)
        tp.textSize = r * 0.38f
        c.drawText("z", r * 1.35f, -r * 1.85f - floatY, tp)
    }
    c.restoreToCount(save)
}
