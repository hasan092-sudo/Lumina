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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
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

/** What a finger drag on the sticky preview does right now. */
enum class PreviewGesture { None, Crop, Brush, DecorateDrag }

/** Brush mask holder: paints, erases, auto-saves on stroke end (no Apply). */
class MaskHolder(val bitmap: Bitmap) {
    var version by mutableIntStateOf(0)
    fun paint(fx: Float, fy: Float, brushSize: Float, eraser: Boolean) {
        val canvas = AndroidCanvas(bitmap)
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            if (eraser) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            else color = AndroidColor.WHITE
        }
        canvas.drawCircle(MaskLogic.toMaskX(fx), MaskLogic.toMaskY(fy),
            MaskLogic.brushRadius(brushSize), paint)
        version++
    }
    fun clear() {
        AndroidCanvas(bitmap).drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
        version++
    }
    fun coverage(): Float {
        val px = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return MaskLogic.coverage(px)
    }
    fun save(context: Context, wallpaperId: String) =
        WallpaperStore.saveMask(context, wallpaperId, bitmap)
}

@Composable
fun rememberMaskHolder(wallpaperId: String): MaskHolder {
    val context = LocalContext.current
    return remember(wallpaperId) { MaskHolder(WallpaperStore.loadMask(context, wallpaperId)) }
}

/**
 * Compact sticky live preview shared by Wallpaper / Effects / Decorate.
 * Auto-save model: every gesture writes through [update] immediately.
 */
@Composable
fun StickyPreview(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    gesture: PreviewGesture = PreviewGesture.None,
    hint: String? = null,
    maskHolder: MaskHolder? = null,
    brushSize: Float = 0.45f,
    eraser: Boolean = false,
    selectedSticker: Int = -1,
    testWiggleTrigger: Int = 0,
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(true) }
    val holder = maskHolder ?: rememberMaskHolder(settings.wallpaperId)
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { now = LocalDateTime.now(); delay(ClockFormat.msToNextMinute(now)) }
    }
    val wallpaper = remember(settings.wallpaperId) { WallpaperStore.bitmap(context, settings) }
    val blurred = remember(settings.wallpaperId, settings.blur) { WallpaperStore.blurred(context, settings) }
    val tilt = rememberTilt(settings.tiltEnabled,
        settings.dynamicEffect in intArrayOf(1, 2, 3, 5, 6) || settings.petEnabled,
        settings.wiggleBounciness, settings.tiltSensitivity)
    val flip = rememberFlip(settings, tilt)
    LaunchedEffect(testWiggleTrigger) { if (testWiggleTrigger > 0) tilt.testWiggle() }

    Column(Modifier.padding(horizontal = 20.dp)) {
        Box(
            Modifier.fillMaxWidth()
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 300f))
                .height(if (expanded) 318.dp else 168.dp)
                .clip(RoundedCornerShape(32.dp))
                .border(1.5.dp, Brush.linearGradient(listOf(
                    Color.White.copy(alpha = 0.5f), Accent.copy(alpha = 0.3f),
                    Accent2.copy(alpha = 0.4f))), RoundedCornerShape(32.dp))
                .onSizeChanged { previewSize = it }
                .pointerInput(gesture, selectedSticker) {
                    when (gesture) {
                        PreviewGesture.None -> Unit
                        PreviewGesture.Crop -> detectTransformGestures { _, pan, zoomChange, _ ->
                            if (previewSize.width > 0) update(settings.copy(
                                zoom = (settings.zoom * zoomChange).coerceIn(1f, 2f),
                                wallpaperOffsetX = (settings.wallpaperOffsetX + pan.x / previewSize.width)
                                    .coerceIn(-0.3f, 0.3f),
                                wallpaperOffsetY = (settings.wallpaperOffsetY + pan.y / previewSize.height)
                                    .coerceIn(-0.3f, 0.3f),
                            ))
                        }
                        PreviewGesture.Brush -> detectDragGestures(
                            onDragStart = { pos ->
                                if (previewSize.width > 0) holder.paint(
                                    pos.x / previewSize.width, pos.y / previewSize.height,
                                    brushSize, eraser)
                            },
                            onDragEnd = { holder.save(context, settings.wallpaperId) },
                            onDragCancel = { holder.save(context, settings.wallpaperId) },
                        ) { change, _ ->
                            change.consume()
                            if (previewSize.width > 0) holder.paint(
                                change.position.x / previewSize.width,
                                change.position.y / previewSize.height, brushSize, eraser)
                        }
                        PreviewGesture.DecorateDrag -> detectDragGestures { change, drag ->
                            change.consume()
                            if (previewSize.width > 0) {
                                val fx = drag.x / previewSize.width
                                val fy = drag.y / previewSize.height
                                val list = StickerLogic.decode(settings.stickerData)
                                when {
                                    selectedSticker in list.indices -> {
                                        val st = list[selectedSticker]
                                        val moved = list.toMutableList()
                                        moved[selectedSticker] = st.copy(
                                            x = (st.x + fx).coerceIn(0.03f, 0.97f),
                                            y = (st.y + fy).coerceIn(0.03f, 0.97f))
                                        update(settings.copy(stickerData = StickerLogic.encode(moved)))
                                    }
                                    settings.petEnabled -> update(settings.copy(
                                        petX = (settings.petX + fx).coerceIn(0.05f, 0.95f),
                                        petY = (settings.petY + fy).coerceIn(0.05f, 0.95f)))
                                    settings.customText.isNotBlank() -> update(settings.copy(
                                        textX = (settings.textX + fx).coerceIn(0.05f, 0.95f),
                                        textY = (settings.textY + fy).coerceIn(0.05f, 0.95f)))
                                }
                            }
                        }
                    }
                }
                .semantics { contentDescription = "Live preview" },
        ) {
            @Suppress("UNUSED_EXPRESSION") holder.version
            val videoMode = settings.wallpaperSource == 2 && WallpaperStore.hasVideo(context)
            if (videoMode) {
                VideoWallpaper(Modifier.fillMaxSize(),
                    parallaxX = if (settings.tiltEnabled) -tilt.tiltX * 14f else 0f)
            }
            GlassClock(
                settings = settings.copy(clockY = 0.10f, clockSize = settings.clockSize * 0.92f),
                wallpaper = if (settings.wallpaperSource == 1) flip.current ?: wallpaper else wallpaper,
                blurred = blurred,
                timeText = ClockFormat.time(now, settings.hour24),
                dateText = if (settings.showDate) ClockFormat.date(now, long = true) else null,
                amPm = if (settings.hour24) null else ClockFormat.amPm(now.hour),
                progress = 1f, sweep = -1f, modifier = Modifier.fillMaxSize(),
                tiltX = tilt.tiltX, tiltY = tilt.tiltY, impulse = tilt.impulse,
                phase = tilt.phase,
                mask = if (settings.effectArea == 1 || settings.depthEnabled) holder.bitmap else null,
                maskVersion = holder.version,
                wiggleX = tilt.wiggleX, wiggleY = tilt.wiggleY,
                flipNext = flip.next, flipProgress = flip.progress, flipDirection = flip.direction,
                videoMode = videoMode, hour = now.hour,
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
                Image(holder.bitmap.asImageBitmap(), contentDescription = "Painted effect area",
                    contentScale = ContentScale.FillBounds,
                    colorFilter = ColorFilter.tint(Color(0xFF22D3EE)),
                    modifier = Modifier.fillMaxSize().alpha(0.38f))
            }
            if (hint != null) {
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(hint, fontSize = 12.sp, color = Color.White)
                }
            }
            AddPhotoButton(settings, update,
                Modifier.align(Alignment.TopStart).padding(10.dp))
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(48.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable { expanded = !expanded }
                .semantics { contentDescription = if (expanded) "Shrink preview" else "Expand preview" },
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_expand), null, tint = Color.White,
                    modifier = Modifier.size(20.dp))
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
) {
    val context = LocalContext.current
    val holder = rememberMaskHolder(settings.wallpaperId)
    var brushSize by remember { mutableFloatStateOf(0.45f) }
    var eraser by remember { mutableStateOf(false) }
    var brushing by remember { mutableStateOf(false) }
    var testTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusBrushSignal) {
        if (focusBrushSignal > 0) {
            brushing = true
            if (settings.effectArea != 1) update(settings.copy(effectArea = 1))
        }
    }

    Column(Modifier.fillMaxSize()) {
        TabHeader("Effects", "Saved instantly — shake the phone to feel it")
        StickyPreview(
            settings, update,
            gesture = if (brushing) PreviewGesture.Brush else PreviewGesture.None,
            hint = if (brushing) "Brush over the area for the effect" else null,
            maskHolder = holder, brushSize = brushSize, eraser = eraser,
            testWiggleTrigger = testTrigger,
        )
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.weight(1f).verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(1, "Combinations", "One tap sets effect, filter and tint together") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Presets.ALL.forEach { preset ->
                        Column(Modifier.size(width = 140.dp, height = 108.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(listOf(Panel2, Panel)))
                            .border(1.dp, LuminaDesign.Hairline, RoundedCornerShape(20.dp))
                            .pressScale {
                                val next = preset.apply(settings)
                                update(next)
                                if (next.effectArea == 1) brushing = true
                                Toast.makeText(context, "${preset.name} on — tweak anything below",
                                    Toast.LENGTH_SHORT).show()
                            }
                            .semantics { contentDescription = "Combination ${preset.name}" }
                            .padding(14.dp)) {
                            Text(preset.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(Modifier.height(5.dp))
                            Text(preset.blurb, fontSize = 11.sp, color = Muted, lineHeight = 15.sp)
                        }
                    }
                }
            }
            SectionCard(2, "Dynamic effect", "What the wallpaper does when the phone moves") {
                if (settings.wallpaperSource == 2) {
                    Text("Video mode: Wiggle jelly cannot deform a video surface, so it pauses here. " +
                        "Glint, Glowing, filters, stickers and the pet still work over your video.",
                        fontSize = 12.sp, color = Accent2, lineHeight = 17.sp)
                }
                // Picker grid in diagram order: Wiggle, Glint, Flip is a source,
                // Glowing, Water Drop, Waves, Liquid Glass, None.
                val order = listOf(4, 5, 6, 1, 2, 3, 0)
                order.chunked(4).forEach { rowIdx ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowIdx.forEach { index ->
                            val name = LuminaSettings.EFFECT_NAMES[index]
                            val selected = settings.dynamicEffect == index
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().aspectRatio(0.85f).clip(RoundedCornerShape(16.dp))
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
                                        if (index == LuminaSettings.EFFECT_WIGGLE) testTrigger++
                                    }
                                    .semantics { contentDescription = "Effect $name" },
                                    contentAlignment = Alignment.Center) {
                                    EffectTileArt(index, Modifier.fillMaxSize().padding(8.dp))
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(name, fontSize = 11.sp, color = if (selected) Color.White else Muted)
                            }
                        }
                        repeat(4 - rowIdx.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text("Flip Cards lives in the Wallpaper tab (it switches your photos on tilt).",
                    fontSize = 12.sp, color = Muted)
            }
            SectionCard(3, "${LuminaSettings.EFFECT_NAMES[settings.dynamicEffect]} controls",
                "Only the selected effect's controls, live in the preview") {
                when (settings.dynamicEffect) {
                    LuminaSettings.EFFECT_WIGGLE -> {
                        SettingSlider("Wiggle strength", "${(settings.wiggleStrength * 100).toInt()}%",
                            settings.wiggleStrength, 0f..1f) { update(settings.copy(wiggleStrength = it)) }
                        SettingSlider("Bounciness", "${(settings.wiggleBounciness * 100).toInt()}%",
                            settings.wiggleBounciness, 0f..1f) { update(settings.copy(wiggleBounciness = it)) }
                        Button(onClick = { testTrigger++ },
                            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                            Text("Test wiggle — shake the jelly", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("On the lock screen: gently shake the phone, or drag the wallpaper and let go.",
                            fontSize = 12.sp, color = Muted)
                    }
                    LuminaSettings.EFFECT_GLINT -> {
                        SettingSlider("Glint intensity", "${(settings.glintIntensity * 100).toInt()}%",
                            settings.glintIntensity, 0f..1f) { update(settings.copy(glintIntensity = it)) }
                        Text("Tilt the phone — holographic light sweeps across the wallpaper.",
                            fontSize = 12.sp, color = Muted)
                    }
                    LuminaSettings.EFFECT_GLOWING -> {
                        SettingSlider("Breathing speed", "${(settings.glowSpeed * 100).toInt()}%",
                            settings.glowSpeed, 0f..1f) { update(settings.copy(glowSpeed = it)) }
                        SettingSlider("Glow intensity", "${(settings.glowIntensity * 100).toInt()}%",
                            settings.glowIntensity, 0f..1f) { update(settings.copy(glowIntensity = it)) }
                    }
                    0 -> Text("No dynamic effect. The glass clock and tilt parallax still work. " +
                        "Pick Wiggle above for the jelly wobble.", fontSize = 13.sp, color = Muted, lineHeight = 19.sp)
                    else -> Text("This effect follows your shake and tilt automatically. " +
                        "Refraction strength is in the Clock tab, under Glass.",
                        fontSize = 13.sp, color = Muted, lineHeight = 19.sp)
                }
            }
            SectionCard(4, "Effect area", "Full screen, or only where you brush") {
                SegmentedRow(listOf("Full screen", "Custom brush"), settings.effectArea,
                    "Effect area") { area ->
                    update(settings.copy(effectArea = area))
                    brushing = area == 1
                }
                if (settings.effectArea == 1) {
                    Text("Paint on the preview above — the effect renders only where you brush. " +
                        "Strokes save automatically.", fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
                    SettingSlider("Brush size", "${(brushSize * 100).toInt()}%", brushSize, 0f..1f) {
                        brushSize = it
                    }
                    SettingSwitch("Eraser", "Erase painted effect area instead of painting", eraser) {
                        eraser = it
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { brushing = !brushing },
                            modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (brushing) Accent2 else Accent)) {
                            Text(if (brushing) "Brushing… stop" else "Start brushing",
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                color = if (brushing) Color.Black else Color.White)
                        }
                        OutlinedButton(onClick = {
                            holder.clear(); holder.save(context, settings.wallpaperId)
                        }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp)) {
                            Text("Clear area", color = Color.White, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }
            }
            SectionCard(5, "Depth", "The clock sits behind your brushed subject") {
                SettingSwitch("Depth — clock behind subject",
                    "Brush your subject, and it stands in front of the glass clock",
                    settings.depthEnabled) { on ->
                    update(settings.copy(depthEnabled = on, effectArea = if (on) 1 else settings.effectArea))
                    if (on) brushing = true
                }
                if (settings.depthEnabled) {
                    val coverage = remember(holder.version) { holder.coverage() }
                    if (coverage < 0.005f) {
                        Text("Nothing brushed yet: paint over your subject (person, pet, flower) " +
                            "on the preview. That painted part will cover the clock.",
                            fontSize = 12.sp, color = Accent2, lineHeight = 17.sp)
                        Button(onClick = { brushing = true },
                            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                            Text("Brush my subject now", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Text("Subject painted. Tilt the phone — subject and background move at " +
                            "different rates, so the clock sits between them.",
                            fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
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
) {
    var selectedSticker by remember { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Decorate", "Filters, stickers, pet and your words")
        StickyPreview(
            settings, update,
            gesture = PreviewGesture.DecorateDrag,
            hint = "Drag stickers, pet or text to move them",
            selectedSticker = selectedSticker,
        )
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.weight(1f).verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(1, "Wallpaper filter", "Film and colour looks for your photo") {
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
            SectionCard(2, "Stickers", "Tap to add, then drag on the preview") {
                Text("My photo uses your wallpaper photo as a sticker.",
                    fontSize = 12.sp, color = Muted)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StickerLogic.NAMES.forEachIndexed { type, name ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(62.dp).clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(Panel2, Panel)))
                                .border(1.dp, LuminaDesign.Hairline, RoundedCornerShape(18.dp))
                                .pressScale {
                                    val list = StickerLogic.decode(settings.stickerData).toMutableList()
                                    list.add(Sticker(type, 0.5f, 0.55f, 1f, 0f))
                                    selectedSticker = list.lastIndex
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
                        fontSize = 13.sp, color = Muted)
                } else {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEachIndexed { i, st ->
                            val selected = selectedSticker == i
                            Box(Modifier.height(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Accent else Panel2)
                                .clickable { selectedSticker = i }
                                .semantics { contentDescription = "Select sticker ${i + 1}" }
                                .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center) {
                                Text("${i + 1}. ${StickerLogic.NAMES[st.type]}",
                                    fontSize = 13.sp, color = Color.White)
                            }
                        }
                    }
                    val sel = list.getOrNull(selectedSticker)
                    if (sel != null) {
                        SettingSlider("Sticker size", "%.1f×".format(sel.scale), sel.scale, 0.4f..2.5f) { v ->
                            val moved = list.toMutableList()
                            moved[selectedSticker] = sel.copy(scale = v)
                            update(settings.copy(stickerData = StickerLogic.encode(moved)))
                        }
                        SettingSlider("Sticker rotation", "${sel.rotation.toInt()}°",
                            sel.rotation, -180f..180f) { v ->
                            val moved = list.toMutableList()
                            moved[selectedSticker] = sel.copy(rotation = v)
                            update(settings.copy(stickerData = StickerLogic.encode(moved)))
                        }
                        OutlinedButton(onClick = {
                            val moved = list.toMutableList()
                            moved.removeAt(selectedSticker)
                            selectedSticker = -1
                            update(settings.copy(stickerData = StickerLogic.encode(moved)))
                        }, modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(16.dp)) {
                            Text("Delete selected sticker", color = Color(0xFFFDA4AF))
                        }
                    } else {
                        Text("Select a sticker above to resize, rotate or delete it.",
                            fontSize = 12.sp, color = Muted)
                    }
                }
            }
            SectionCard(3, "Pet companion", "A little pet that lives on your lock screen") {
                SettingSwitch("Show pet companion",
                    "Breathes, blinks, leans with tilt, bounces when shaken, " +
                        "sleeps at night and shows a bolt while charging",
                    settings.petEnabled) { update(settings.copy(petEnabled = it)) }
                if (settings.petEnabled) {
                    SegmentedRow(listOf("Cat", "Dog", "Bunny"), settings.petType, "Pet") {
                        update(settings.copy(petType = it))
                    }
                    Text("Drag the pet on the preview (deselect stickers first).",
                        fontSize = 12.sp, color = Muted)
                }
            }
            SectionCard(4, "Your text", "A signature or motto on the lock screen") {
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
                    Text("Drag the text on the preview to place it.",
                        fontSize = 12.sp, color = Muted)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
