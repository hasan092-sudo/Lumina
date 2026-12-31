package com.shahriar.lumina

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** What a finger drag on the full-screen canvas does right now. */
enum class PreviewGesture { None, Crop, Brush, DecorateDrag }

/** Brush mask holder: paints, erases, auto-saves on stroke end (no Apply).
 * v2.5: reused canvas/paint, thick round-cap line strokes (no per-point
 * circle allocation), ONE version bump per stroke segment — the old code
 * bumped version per interpolated point, recomposing the whole preview
 * dozens of times per stroke (the "not smooth" jank). */
class MaskHolder(val bitmap: Bitmap) {
    companion object {
        private val saveExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor { r ->
                Thread(r, "lumina-mask-save").apply { isDaemon = true }
            }
    }
    var version by mutableIntStateOf(0)
    private val canvas = AndroidCanvas(bitmap)
    private val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    private fun setup(brushSize: Float, eraser: Boolean) {
        paint.strokeWidth = MaskLogic.brushRadius(brushSize) * 2f
        if (eraser) {
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            paint.color = AndroidColor.TRANSPARENT
        } else {
            paint.xfermode = null
            paint.color = AndroidColor.WHITE
        }
    }
    fun paint(fx: Float, fy: Float, brushSize: Float, eraser: Boolean) {
        setup(brushSize, eraser)
        val x = MaskLogic.toMaskX(fx); val y = MaskLogic.toMaskY(fy)
        canvas.drawLine(x, y, x + 0.01f, y, paint) // round cap = dot
        version++
    }
    /** Continuous stroke segment: one thick line, no gaps at speed. */
    fun paintLine(x0: Float, y0: Float, x1: Float, y1: Float,
                  brushSize: Float, eraser: Boolean) {
        setup(brushSize, eraser)
        canvas.drawLine(MaskLogic.toMaskX(x0), MaskLogic.toMaskY(y0),
            MaskLogic.toMaskX(x1), MaskLogic.toMaskY(y1), paint)
        version++
    }
    fun clear() {
        canvas.drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
        version++
    }
    fun coverage(): Float {
        val px = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return MaskLogic.coverage(px)
    }
    fun save(context: Context, wallpaperId: String) {
        // PNG encode off the UI thread (was a hitch at every stroke end);
        // copy first so the next stroke can't race the encoder.
        val copy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }
            .getOrNull() ?: return
        // Serialized: overlapping stroke-end threads used to write the
        // same PNG concurrently, corrupting it (crash on next load).
        saveExecutor.execute {
            WallpaperStore.saveMask(context, wallpaperId, copy)
            copy.recycle()
        }
    }
}

@Composable
fun rememberMaskHolder(wallpaperId: String, mediaRev: Long = 0L): MaskHolder {
    val context = LocalContext.current
    // mediaRev in the key: a newly imported picture (same "custom" id)
    // must not keep the previous picture's mask holder.
    return remember(wallpaperId, mediaRev) {
        MaskHolder(WallpaperStore.loadMask(context, wallpaperId)) }
}

/** Editor gesture state, hoisted to the shell so the full-screen canvas
 * and the bottom-sheet controls share one source of truth. */
class EditorState {
    var brushing by mutableStateOf(false)
    var brushSize by mutableFloatStateOf(0.35f)
    var eraser by mutableStateOf(false)
    var testTrigger by mutableIntStateOf(0)
    var selectedSticker by mutableIntStateOf(-1)
    var cropMode by mutableStateOf(false)
}

/**
 * Full-screen live canvas (v1.4, like Shahriar's reference video): the
 * photo fills the whole screen, glass clock/date overlaid, controls live
 * in the bottom toolbar + sheet. Gestures write through [update] at once.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CanvasPreview(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    gesture: PreviewGesture = PreviewGesture.None,
    hint: String? = null,
    maskHolder: MaskHolder? = null,
    brushSize: Float = 0.35f,
    eraser: Boolean = false,
    selectedSticker: Int = -1,
    testWiggleTrigger: Int = 0,
    onTapCanvas: (() -> Unit)? = null,
    infoOverride: SceneInfo? = null,
    aodPage: Boolean = false,
    homePage: Boolean = false,
) {
    val context = LocalContext.current
    val holder = maskHolder ?: rememberMaskHolder(settings.wallpaperId)
    // v2.5 root-cause fix: pointerInput does NOT restart when brushSize /
    // eraser change, so the gesture closure kept the values from when the
    // brush screen opened — slider and eraser appeared dead. Read the
    // LATEST values through updatedState inside every gesture callback.
    val brushSizeNow by rememberUpdatedState(brushSize)
    val eraserNow by rememberUpdatedState(eraser)
    val settingsNow by rememberUpdatedState(settings)
    val updateNow by rememberUpdatedState(update)
    var brushCursor by remember { mutableStateOf<Offset?>(null) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { now = LocalDateTime.now(); delay(ClockFormat.msToNextMinute(now)) }
    }
    val wallpaper = remember(settings.wallpaperId, settings.mediaRev) { WallpaperStore.bitmap(context, settings) }
    val blurStep = kotlin.math.round(settings.blur * 20f) / 20f
    val blurred = remember(settings.wallpaperId, settings.mediaRev, blurStep) {
        WallpaperStore.blurred(context, settings.copy(blur = blurStep)) }
    val tilt = rememberTilt(settings.tiltEnabled,
        settings.dynamicEffect in intArrayOf(1, 2, 3, 5, 6) || settings.petEnabled,
        settings.wiggleBounciness, settings.tiltSensitivity)
    val flip = rememberFlip(settings, tilt)
    LaunchedEffect(testWiggleTrigger) { if (testWiggleTrigger > 0) tilt.testWiggle() }

    Box(
            Modifier.fillMaxSize()
                .onSizeChanged { previewSize = it }
                .pointerInput(gesture, selectedSticker, onTapCanvas != null) {
                    when (gesture) {
                        PreviewGesture.None -> if (onTapCanvas != null) {
                            // Touch the picture: tap = throw the jelly,
                            // drag = pull it, release = spring overshoot.
                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitPointerEvent(PointerEventPass.Initial)
                                        .changes.firstOrNull { it.changedToDown() } ?: continue
                                    val start = down.position; var last = start
                                    var moved = 0f
                                    var pinching = false
                                    var prevDist = 0f; var prevCentroid = start
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                        val pressed = ev.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break
                                        if (pressed.size >= 2 && previewSize.width > 0) {
                                            // Pinch to crop the cover-fit picture.
                                            pinching = true
                                            val a = pressed[0].position; val b = pressed[1].position
                                            val dist = (a - b).getDistance()
                                            val centroid = (a + b) / 2f
                                            if (prevDist > 0f) {
                                                val s = settingsNow
                                                updateNow(s.copy(
                                                    zoom = (s.zoom * dist / prevDist)
                                                        .coerceIn(1f, 2.5f),
                                                    wallpaperOffsetX = (s.wallpaperOffsetX +
                                                        (centroid.x - prevCentroid.x) /
                                                        previewSize.width).coerceIn(-0.4f, 0.4f),
                                                    wallpaperOffsetY = (s.wallpaperOffsetY +
                                                        (centroid.y - prevCentroid.y) /
                                                        previewSize.height).coerceIn(-0.4f, 0.4f),
                                                ))
                                            }
                                            prevDist = dist; prevCentroid = centroid
                                            continue
                                        }
                                        if (pinching) continue
                                        val ch = pressed.firstOrNull { it.id == down.id } ?: break
                                        moved = maxOf(moved, (ch.position - start).getDistance())
                                        if (previewSize.width > 0 && moved > 12f)
                                            tilt.pullWiggle(
                                                (ch.position.x - start.x) / previewSize.width * 1.7f,
                                                (ch.position.y - start.y) / previewSize.height * 1.7f)
                                        last = ch.position
                                    }
                                    if (!pinching) {
                                        if (moved <= 12f) onTapCanvas() else tilt.releaseWiggle()
                                    }
                                }
                            }
                        }
                        PreviewGesture.Crop -> detectTransformGestures { _, pan, zoomChange, _ ->
                            if (previewSize.width > 0) updateNow(settingsNow.copy(
                                zoom = (settings.zoom * zoomChange).coerceIn(1f, 2f),
                                wallpaperOffsetX = (settingsNow.wallpaperOffsetX + pan.x / previewSize.width)
                                    .coerceIn(-0.3f, 0.3f),
                                wallpaperOffsetY = (settingsNow.wallpaperOffsetY + pan.y / previewSize.height)
                                    .coerceIn(-0.3f, 0.3f),
                            ))
                        }
                        PreviewGesture.Brush -> {
                            // No touch-slop delay: paint from the first
                            // down, follow historical points, consume in
                            // Initial pass so edges/sliders never steal it.
                            // Brush size + eraser read live per segment, so
                            // switching mid-session works immediately.
                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitPointerEvent(PointerEventPass.Initial)
                                        .changes.firstOrNull { it.changedToDown() } ?: continue
                                    down.consume()
                                    brushCursor = down.position
                                    var last = down.position
                                    if (previewSize.width > 0) holder.paint(
                                        last.x / previewSize.width,
                                        last.y / previewSize.height,
                                        brushSizeNow, eraserNow)
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) { ch.consume(); break }
                                        if (previewSize.width > 0) {
                                            for (h in ch.historical) {
                                                holder.paintLine(
                                                    last.x / previewSize.width,
                                                    last.y / previewSize.height,
                                                    h.position.x / previewSize.width,
                                                    h.position.y / previewSize.height,
                                                    brushSizeNow, eraserNow)
                                                last = h.position
                                            }
                                            holder.paintLine(
                                                last.x / previewSize.width,
                                                last.y / previewSize.height,
                                                ch.position.x / previewSize.width,
                                                ch.position.y / previewSize.height,
                                                brushSizeNow, eraserNow)
                                        }
                                        last = ch.position
                                        brushCursor = last
                                        ch.consume()
                                    }
                                    holder.save(context, settingsNow.wallpaperId)
                                }
                            }
                        }
                        PreviewGesture.DecorateDrag -> detectDragGestures { change, drag ->
                            change.consume()
                            if (previewSize.width > 0) {
                                val fx = drag.x / previewSize.width
                                val fy = drag.y / previewSize.height
                                val list = StickerLogic.decode(settingsNow.stickerData)
                                when {
                                    selectedSticker in list.indices -> {
                                        val st = list[selectedSticker]
                                        val moved = list.toMutableList()
                                        moved[selectedSticker] = st.copy(
                                            x = (st.x + fx).coerceIn(0.03f, 0.97f),
                                            y = (st.y + fy).coerceIn(0.03f, 0.97f))
                                        updateNow(settingsNow.copy(stickerData = StickerLogic.encode(moved)))
                                    }
                                    settingsNow.petEnabled -> updateNow(settingsNow.copy(
                                        petX = (settingsNow.petX + fx).coerceIn(0.05f, 0.95f),
                                        petY = (settingsNow.petY + fy).coerceIn(0.05f, 0.95f)))
                                    settingsNow.customText.isNotBlank() -> updateNow(settingsNow.copy(
                                        textX = (settingsNow.textX + fx).coerceIn(0.05f, 0.95f),
                                        textY = (settingsNow.textY + fy).coerceIn(0.05f, 0.95f)))
                                }
                            }
                        }
                    }
                }
                .semantics { contentDescription = "Live preview" },
        ) {
            val videoMode = settings.wallpaperSource == 2 && WallpaperStore.hasVideo(context)
            if (videoMode) {
                VideoWallpaper(Modifier.fillMaxSize(),
                    parallaxX = 0f, rev = settings.mediaRev)
            }
            GlassClock(
                settings = settings.copy(clockY = 0.13f, clockSize = settings.clockSize * 0.94f),
                wallpaper = if (settings.wallpaperSource == 1) flip.current ?: wallpaper else wallpaper,
                blurred = blurred,
                timeText = ClockFormat.time(now, settings.hour24),
                dateText = if (settings.showDate) ClockFormat.date(now, long = true) else null,
                amPm = if (settings.hour24) null else ClockFormat.amPm(now.hour),
                progress = if (aodPage) 0f else 1f, sweep = -1f, modifier = Modifier.fillMaxSize(),
                mask = if (settings.effectArea in 1..3 || settings.depthEnabled) holder.bitmap else null,
                // While brushing, don't recompute mask weights per stroke
                // event (jank); they refresh when the brush screen closes.
                maskVersion = if (gesture == PreviewGesture.Brush) 0 else holder.version, // read only when not brushing: no per-stroke recomposition
                tiltSnapshot = tilt, flipState = flip,
                videoMode = videoMode, hour = now.hour,
                info = infoOverride ?: RealData.sceneInfo(context, settings),
            )
            if (settings.wallpaperSource == 1 && flip.bitmaps.size > 1) {
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    flip.bitmaps.indices.forEach { i ->
                        Box(Modifier.size(if (i == flip.index) 9.dp else 7.dp).clip(CircleShape)
                            .background(if (i == flip.index) Color.White else Color.White.copy(alpha = 0.45f)))
                    }
                }
            }
            if (gesture == PreviewGesture.Brush) {
                // Drawn in the draw phase keyed on holder.version: the mask
                // bitmap is mutated in place, so an Image would keep showing
                // the stale frame ("dagano jai na" — nothing appeared).
                Canvas(Modifier.fillMaxSize()
                    .semantics { contentDescription = "Painted effect area" }) {
                    @Suppress("UNUSED_EXPRESSION") holder.version // redraw per stroke
                            val paint = AndroidPaint().apply {
                        alpha = 120
                        colorFilter = android.graphics.PorterDuffColorFilter(
                            0xFF22D3EE.toInt(), PorterDuff.Mode.SRC_IN)
                    }
                    drawContext.canvas.nativeCanvas.drawBitmap(holder.bitmap, null,
                        android.graphics.RectF(0f, 0f, size.width, size.height), paint)
                    // Brush-size preview ring at the finger (cyan = paint,
                    // red = eraser): diameter tracks the slider live.
                    val cursor = brushCursor
                    if (cursor != null) {
                        val r = MaskLogic.brushRadius(brushSizeNow) /
                            MaskLogic.MASK_W * size.width
                        drawCircle(
                            color = if (eraserNow) Color(0xFFFF5252) else Color(0xFF22D3EE),
                            radius = r, center = cursor,
                            style = Stroke(width = 2.5f))
                        drawCircle(
                            color = if (eraserNow) Color(0x33FF5252) else Color(0x3322D3EE),
                            radius = r, center = cursor)
                    }
                }
            }
            if (hint != null) {
                // Below the top bar, clear of the date line above the clock.
                Box(Modifier.align(Alignment.TopCenter).padding(top = 86.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(hint, fontSize = 12.sp, color = Color.White)
                }
            }

    }
}

/** Tab header: logo mark + gradient title + subtitle. */
@Composable
fun TabHeader(title: String, subtitle: String) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        LogoMark(Modifier.size(52.dp))
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White,
                letterSpacing = (-0.4).sp)
            Text(subtitle, fontSize = 13.sp, color = Muted)
        }
    }
}

/** Animated mini-preview art inside each effect tile (drawn, no emoji). */
@Composable
fun EffectTileArt(index: Int, modifier: Modifier = Modifier) {
    val enabled = animationsEnabled()
    val phase = if (enabled) {
        val t = rememberInfiniteTransition(label = "tile$index")
        val v by t.animateFloat(0f, 6.283f,
            infiniteRepeatable(tween(2600), RepeatMode.Restart), label = "phase")
        v
    } else 1.2f
    Canvas(modifier) {
        val w = size.width; val h = size.height; val cx = w / 2f; val cy = h / 2f
        val white = Color.White
        when (index) {
            4 -> { // Wiggle: jelly wave lines
                for (row in 0..2) {
                    val path = Path()
                    for (i in 0..24) {
                        val fx = i / 24f
                        val y = h * (0.32f + row * 0.18f) +
                            sin(fx * 6.28f + phase + row) * h * 0.07f
                        if (i == 0) path.moveTo(w * 0.14f + fx * w * 0.72f, y)
                        else path.lineTo(w * 0.14f + fx * w * 0.72f, y)
                    }
                    drawPath(path, white.copy(alpha = 0.95f - row * 0.22f),
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round))
                }
            }
            5 -> { // Glint: sparkles
                fun spark(sx: Float, sy: Float, sr: Float, a: Float) {
                    val p = Path().apply {
                        moveTo(sx, sy - sr); lineTo(sx + sr * 0.22f, sy - sr * 0.22f)
                        lineTo(sx + sr, sy); lineTo(sx + sr * 0.22f, sy + sr * 0.22f)
                        lineTo(sx, sy + sr); lineTo(sx - sr * 0.22f, sy + sr * 0.22f)
                        lineTo(sx - sr, sy); lineTo(sx - sr * 0.22f, sy - sr * 0.22f); close()
                    }
                    drawPath(p, white.copy(alpha = a))
                }
                val pulse = 0.85f + 0.25f * sin(phase)
                spark(cx, cy, w * 0.20f * pulse, 0.95f)
                spark(cx - w * 0.28f, cy + h * 0.22f, w * 0.10f, 0.7f)
                spark(cx + w * 0.28f, cy - h * 0.20f, w * 0.08f, 0.8f)
            }
            6 -> { // Glowing: breathing flower
                val breathe = 0.9f + 0.12f * sin(phase * 0.7f)
                for (i in 0 until 6) {
                    val a = phase * 0.15f + i * 1.047f
                    drawCircle(white.copy(alpha = 0.55f), w * 0.13f * breathe,
                        Offset(cx + cos(a) * w * 0.17f, cy + sin(a) * w * 0.17f))
                }
                drawCircle(Color(0xFFFDE68A), w * 0.10f * breathe, Offset(cx, cy))
            }
            1 -> { // Water Drop: droplet + ripple
                val p = Path().apply {
                    moveTo(cx, cy - h * 0.30f)
                    cubicTo(cx + w * 0.20f, cy - h * 0.02f, cx + w * 0.20f, cy + h * 0.10f,
                        cx + w * 0.20f, cy + h * 0.16f)
                    cubicTo(cx + w * 0.20f, cy + h * 0.30f, cx + w * 0.10f, cy + h * 0.36f, cx, cy + h * 0.36f)
                    cubicTo(cx - w * 0.10f, cy + h * 0.36f, cx - w * 0.20f, cy + h * 0.30f,
                        cx - w * 0.20f, cy + h * 0.16f)
                    cubicTo(cx - w * 0.20f, cy + h * 0.10f, cx - w * 0.20f, cy - h * 0.02f,
                        cx, cy - h * 0.30f)
                    close()
                }
                drawPath(p, white.copy(alpha = 0.9f))
                drawCircle(white.copy(alpha = 0.35f), w * (0.30f + 0.05f * sin(phase)),
                    Offset(cx, cy + h * 0.36f), style = Stroke(width = 3f))
            }
            2 -> { // Waves
                for (row in 0..1) {
                    val path = Path()
                    for (i in 0..24) {
                        val fx = i / 24f
                        val y = h * (0.42f + row * 0.2f) + sin(fx * 9.4f - phase * 1.6f) * h * 0.08f
                        if (i == 0) path.moveTo(w * 0.12f + fx * w * 0.76f, y)
                        else path.lineTo(w * 0.12f + fx * w * 0.76f, y)
                    }
                    drawPath(path, white.copy(alpha = 0.95f - row * 0.3f),
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round))
                }
            }
            3 -> { // Liquid Glass: lens rings
                drawCircle(white.copy(alpha = 0.9f), w * 0.24f, Offset(cx, cy),
                    style = Stroke(width = 5f))
                drawCircle(white.copy(alpha = 0.45f), w * 0.15f, Offset(cx, cy),
                    style = Stroke(width = 4f))
                drawCircle(white, w * 0.045f, Offset(cx - w * 0.10f, cy - h * 0.14f))
            }
            else -> drawLine(white.copy(alpha = 0.7f), Offset(w * 0.32f, cy),
                Offset(w * 0.68f, cy), strokeWidth = 5f, cap = StrokeCap.Round)
        }
    }
}

/* ---------------- Effects tab ----------------
 * ① Combinations ② Effect picker ③ Selected controls ④ Effect area ⑤ Depth */

@Composable
fun EffectsTab(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    scrollState: androidx.compose.foundation.ScrollState,
    focusBrushSignal: Int = 0,
    editor: EditorState = remember { EditorState() },
    initialSub: Int = -1,
    combinationsOnly: Boolean = false,
) {
    val context = LocalContext.current
    val holder = rememberMaskHolder(settings.wallpaperId)
    LaunchedEffect(focusBrushSignal) {
        if (focusBrushSignal > 0) {
            editor.brushing = true
            if (settings.effectArea != 1) update(settings.copy(effectArea = 1))
        }
    }

    var sub by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableIntStateOf(if (initialSub >= 0) initialSub else 1) }
    // Video: Decoration panel has ONLY Effect area | Dynamic effects.
    val tab = if (combinationsOnly) 0 else if (sub == 0) 2 else 1
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!combinationsOnly)
            PanelTabs(listOf("Effect area", "Dynamic effects"), sub) { sub = it }
        // v2.2: tab content slides/fades with spring (was instant swap).
        androidx.compose.animation.AnimatedContent(targetState = tab, label = "panelTab",
            transitionSpec = {
                val dir = if (targetState >= initialState) 1 else -1
                (androidx.compose.animation.slideInHorizontally(
                    spring(dampingRatio = 0.88f, stiffness = 380f)) { dir * it / 3 } +
                    androidx.compose.animation.fadeIn(spring(stiffness = 380f)))
                    .togetherWith(androidx.compose.animation.slideOutHorizontally(
                        spring(dampingRatio = 0.9f, stiffness = 420f)) { -dir * it / 3 } +
                        androidx.compose.animation.fadeOut(spring(stiffness = 420f)))
            }) { s ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s == 0) SectionCard(1, "Combinations", "One tap sets effect, filter and tint together") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Presets.ALL.forEach { preset ->
                        Column(Modifier.size(width = 108.dp, height = 152.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.verticalGradient(listOf(
                                LuminaDesign.VioletDeep.copy(alpha = 0.55f), Panel)))
                            .border(1.dp, LuminaDesign.Hairline, RoundedCornerShape(20.dp))
                            .pressScale {
                                val next = preset.apply(settings)
                                update(next)
                                if (next.effectArea == 1) editor.brushing = true
                                Toast.makeText(context, "${preset.name} on — tweak anything below",
                                    Toast.LENGTH_SHORT).show()
                            }
                            .semantics { contentDescription = "Combination ${preset.name}" }
                            .padding(11.dp)) {
                            Text("09:40", fontSize = 19.sp, fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.92f))
                            Spacer(Modifier.weight(1f))
                            Text(preset.name, fontSize = 13.sp, maxLines = 1, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(Modifier.height(3.dp))
                            Text(preset.blurb, fontSize = 10.5.sp, color = Muted, lineHeight = 14.sp, maxLines = 2)
                        }
                    }
                }
            }
        if (s == 1) SectionCard(2, "Dynamic effect", "When the phone moves") {
                if (settings.wallpaperSource == 2) {
                    Text("Video mode: Wiggle pauses; Glint/Glowing still work.",
                        fontSize = 11.5.sp, color = Accent2)
                }
                // Picker grid in diagram order: Wiggle, Glint, Flip is a source,
                // Glowing, Water Drop, Waves, Liquid Glass, None.
                val order = listOf(4, 5, 6, 1, 2, 3, 0)
                // ONE tile row like the video panel (scrolls sideways).
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        order.forEach { index ->
                            val name = LuminaSettings.EFFECT_NAMES[index]
                            val selected = settings.dynamicEffect == index
                            Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(when (index) {
                                        4 -> listOf(Color(0xFF831843), Color(0xFFF472B6))
                                        5 -> listOf(Color(0xFF164E63), Color(0xFFA5F3FC))
                                        6 -> listOf(Color(0xFF7C2D12), Color(0xFFF59E0B))
                                        1 -> listOf(Color(0xFF0E4A6E), Color(0xFF22D3EE))
                                        2 -> listOf(Color(0xFF123B7A), Color(0xFF38BDF8))
                                        3 -> listOf(Color(0xFF3B1D8F), Color(0xFFDB2777))
                                        else -> listOf(Color(0xFF26262E), Color(0xFF3A3A44))
                                    }))
                                    .border(if (selected) 2.5.dp else 1.dp,
                                        if (selected) Accent2 else Color.White.copy(alpha = 0.15f),
                                        RoundedCornerShape(16.dp))
                                    .pressScale {
                                        update(settings.copy(dynamicEffect = index))
                                        if (index == LuminaSettings.EFFECT_WIGGLE) editor.testTrigger++
                                    }
                                    .semantics { contentDescription = "Effect $name" },
                                    contentAlignment = Alignment.Center) {
                                    EffectTileArt(index, Modifier.fillMaxSize().padding(8.dp))
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(name, fontSize = 11.sp, color = if (selected) Color.White else Muted)
                            }
                        }
                    }
            }
        if (s == 1) SectionCard(3, "${LuminaSettings.EFFECT_NAMES[settings.dynamicEffect]} controls",
                "Only the selected effect's controls, live in the preview") {
                when (settings.dynamicEffect) {
                    LuminaSettings.EFFECT_WIGGLE -> {
                        SettingSlider("Wiggle strength", "${(settings.wiggleStrength * 100).toInt()}%",
                            settings.wiggleStrength, 0f..1f) { update(settings.copy(wiggleStrength = it)) }
                        SettingSlider("Bounciness", "${(settings.wiggleBounciness * 100).toInt()}%",
                            settings.wiggleBounciness, 0f..1f) { update(settings.copy(wiggleBounciness = it)) }
                        Button(onClick = { editor.testTrigger++ },
                            modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                            Text("Test wiggle — shake the jelly", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("Shake gently, or drag the wallpaper and let go.",
                            fontSize = 11.5.sp, color = Muted)
                    }
                    LuminaSettings.EFFECT_GLINT -> {
                        SettingSlider("Glint intensity", "${(settings.glintIntensity * 100).toInt()}%",
                            settings.glintIntensity, 0f..1f) { update(settings.copy(glintIntensity = it)) }
                        Text("Tilt — holographic light sweeps across.",
                            fontSize = 11.5.sp, color = Muted)
                    }
                    LuminaSettings.EFFECT_GLOWING -> {
                        SettingSlider("Breathing speed", "${(settings.glowSpeed * 100).toInt()}%",
                            settings.glowSpeed, 0f..1f) { update(settings.copy(glowSpeed = it)) }
                        SettingSlider("Glow intensity", "${(settings.glowIntensity * 100).toInt()}%",
                            settings.glowIntensity, 0f..1f) { update(settings.copy(glowIntensity = it)) }
                    }
                    0 -> Text("No dynamic effect — pick Wiggle above for the jelly wobble.",
                        fontSize = 12.sp, color = Muted, lineHeight = 16.sp)
                    else -> Text("Follows shake and tilt. Refraction is in Clock → Glass.",
                        fontSize = 12.sp, color = Muted, lineHeight = 16.sp)
                }
            }
        if (s == 2) SectionCard(4, "Effect area", "Full screen or brushed") {
                SegmentedRow(listOf("Full image", "Custom"), settings.effectArea,
                    "Effect area") { area ->
                    update(settings.copy(effectArea = area))
                    editor.brushing = area == 1
                }
                if (settings.effectArea == 1) {
                    Text("Paint on the canvas — effect only where you brush.",
                        fontSize = 11.5.sp, color = Muted)
                    SettingSlider("Brush size", "${(editor.brushSize * 100).toInt()}%",
                        editor.brushSize, 0f..1f, waveEnds = true) { editor.brushSize = it }
                    SettingSwitch("Eraser", "Erase painted effect area instead of painting", editor.eraser) {
                        editor.eraser = it
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { editor.brushing = !editor.brushing },
                            modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (editor.brushing) Accent2 else Accent)) {
                            Text(if (editor.brushing) "Brushing… stop" else "Start brushing",
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                color = if (editor.brushing) Color.Black else Color.White)
                        }
                        OutlinedButton(onClick = {
                            holder.clear(); holder.save(context, settings.wallpaperId)
                        }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp)) {
                            Text("Clear area", color = Color.White, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }
            }
        if (s == 2) SectionCard(5, "Depth", "Clock behind subject") {
                SettingSwitch("Depth — clock behind subject",
                    "Brush your subject, and it stands in front of the glass clock",
                    settings.depthEnabled) { on ->
                    update(settings.copy(depthEnabled = on, effectArea = if (on) 1 else settings.effectArea))
                    if (on) editor.brushing = true
                }
                if (settings.depthEnabled) {
                    val coverage = remember(holder.version) { holder.coverage() }
                    if (coverage < 0.005f) {
                        Text("Paint over your subject on the canvas — it will cover the clock.",
                            fontSize = 11.5.sp, color = Accent2, lineHeight = 15.sp)
                        Button(onClick = { editor.brushing = true },
                            modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                            Text("Brush my subject now", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Text("Subject painted — tilt to see the clock sit behind it.",
                            fontSize = 11.5.sp, color = Muted)
                    }
                }
            }
        }
        }
    }
}

/* ---------------- Decorate tab ----------------
 * ① Filters ② Stickers ③ Pet companion ④ Your text */

@Composable
fun DecorateTab(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    scrollState: androidx.compose.foundation.ScrollState,
    editor: EditorState = remember { EditorState() },
    initialSub: Int = -1,
) {
    var sub by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableIntStateOf(if (initialSub >= 0) initialSub else 0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelTabs(listOf("Filters", "Stickers", "Pet", "Text"), sub) { sub = it }
        if (sub == 0) SectionCard(1, "Wallpaper filter", "Film and colour looks for your photo") {
                LuminaSettings.FILTER_NAMES.chunked(4).forEach { rowNames ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowNames.forEach { name ->
                            val index = LuminaSettings.FILTER_NAMES.indexOf(name)
                            val selected = settings.filterIndex == index
                            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(15.dp))
                                .background(if (selected) LuminaDesign.AccentGradient
                                    else Brush.linearGradient(listOf(Panel2, Panel2)))
                                .border(1.dp, LuminaDesign.Hairline, RoundedCornerShape(15.dp))
                                .pressScale { update(settings.copy(filterIndex = index)) }
                                .semantics { contentDescription = "Filter $name" },
                                contentAlignment = Alignment.Center) {
                                Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else Muted)
                            }
                        }
                        repeat(4 - rowNames.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (settings.filterIndex != 0) {
                    SettingSlider("Filter intensity", "${(settings.filterIntensity * 100).toInt()}%",
                        settings.filterIntensity, 0f..1f) { update(settings.copy(filterIntensity = it)) }
                }
            }
        if (sub == 1) SectionCard(2, "Stickers", "Tap to add, drag on canvas") {
                Text("My photo = your wallpaper photo as a sticker.",
                    fontSize = 11.5.sp, color = Muted)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StickerLogic.NAMES.forEachIndexed { type, name ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(54.dp).clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(Panel2, Panel)))
                                .border(1.dp, LuminaDesign.Hairline, RoundedCornerShape(18.dp))
                                .pressScale {
                                    val list = StickerLogic.decode(settings.stickerData).toMutableList()
                                    list.add(Sticker(type, 0.5f, 0.55f, 1f, 0f))
                                    editor.selectedSticker = list.lastIndex
                                    update(settings.copy(stickerData = StickerLogic.encode(list)))
                                }
                                .semantics { contentDescription = "Add sticker $name" },
                                contentAlignment = Alignment.Center) {
                                Text(when (type) {
                                    0 -> "★"; 1 -> "♥"; 2 -> "❀"; 3 -> "❋"; 4 -> "☾"
                                    5 -> "☀"; 6 -> "⋈"; 7 -> "♛"; else -> "◍"
                                }, fontSize = 24.sp, color = Color.White)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(name, fontSize = 10.sp, color = Muted)
                        }
                    }
                }
                val list = StickerLogic.decode(settings.stickerData)
                if (list.isEmpty()) {
                    Text("No stickers yet — tap one above to place it.",
                        fontSize = 12.sp, color = Muted)
                } else {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEachIndexed { i, st ->
                            val selected = editor.selectedSticker == i
                            Box(Modifier.height(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Accent else Panel2)
                                .clickable { editor.selectedSticker = i }
                                .semantics { contentDescription = "Select sticker ${i + 1}" }
                                .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center) {
                                Text("${i + 1}. ${StickerLogic.NAMES[st.type]}",
                                    fontSize = 13.sp, color = Color.White)
                            }
                        }
                    }
                    val sel = list.getOrNull(editor.selectedSticker)
                    if (sel != null) {
                        SettingSlider("Sticker size", "%.1f×".format(sel.scale), sel.scale, 0.4f..2.5f) { v ->
                            val moved = list.toMutableList()
                            moved[editor.selectedSticker] = sel.copy(scale = v)
                            update(settings.copy(stickerData = StickerLogic.encode(moved)))
                        }
                        SettingSlider("Sticker rotation", "${sel.rotation.toInt()}°",
                            sel.rotation, -180f..180f) { v ->
                            val moved = list.toMutableList()
                            moved[editor.selectedSticker] = sel.copy(rotation = v)
                            update(settings.copy(stickerData = StickerLogic.encode(moved)))
                        }
                        OutlinedButton(onClick = {
                            val moved = list.toMutableList()
                            moved.removeAt(editor.selectedSticker)
                            editor.selectedSticker = -1
                            update(settings.copy(stickerData = StickerLogic.encode(moved)))
                        }, modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(16.dp)) {
                            Text("Delete selected sticker", color = Color(0xFFFDA4AF))
                        }
                    } else {
                        Text("Select a sticker to resize, rotate or delete.",
                            fontSize = 11.5.sp, color = Muted)
                    }
                }
            }
        if (sub == 2) SectionCard(3, "Pet companion", "On your lock screen") {
                SettingSwitch("Show pet companion",
                    "Breathes, blinks, leans with tilt, sleeps at night",
                    settings.petEnabled) { update(settings.copy(petEnabled = it)) }
                if (settings.petEnabled) {
                    SegmentedRow(listOf("Cat", "Dog", "Bunny"), settings.petType, "Pet") {
                        update(settings.copy(petType = it))
                    }
                    Text("Drag the pet on the canvas.", fontSize = 11.5.sp, color = Muted)
                }
            }
        if (sub == 3) SectionCard(4, "Your text", "Signature or motto") {
                OutlinedTextField(
                    value = settings.customText,
                    onValueChange = { update(settings.copy(customText = it.take(40))) },
                    label = { Text("Text on lock screen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                        .semantics { contentDescription = "Custom text input" },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = Accent2, unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        focusedLabelColor = Accent2, unfocusedLabelColor = Muted),
                )
                if (settings.customText.isNotBlank()) {
                    SegmentedRow(listOf("Sans", "Serif", "Mono", "Condensed"),
                        settings.textStyle, "Text style") { update(settings.copy(textStyle = it)) }
                    SettingSlider("Text size", "${(settings.textSize * 100).toInt()}%",
                        settings.textSize, 0f..1f) { update(settings.copy(textSize = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        LuminaSettings.TEXT_COLORS.forEachIndexed { i, argb ->
                            val selected = settings.textColorIndex == i
                            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(argb))
                                .border(if (selected) 3.dp else 1.dp,
                                    if (selected) Accent2 else Color.White.copy(alpha = 0.25f), CircleShape)
                                .clickable { update(settings.copy(textColorIndex = i)) }
                                .semantics { contentDescription = "Text colour ${i + 1}" })
                        }
                    }
                    Text("Drag the text on the canvas.", fontSize = 11.5.sp, color = Muted)
                }
            }
    }
}
