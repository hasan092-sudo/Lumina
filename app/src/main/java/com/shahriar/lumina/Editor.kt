package com.shahriar.lumina

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime

private enum class EditMode { MoveClock, Crop, Brush, Stickers }

/**
 * Editor with Cancel/Apply semantics: all changes live in a draft (settings +
 * brush mask copy) and only persist on Apply. Works on the user's own photo
 * exactly as on built-in wallpapers.
 */
@Composable
fun EditorScreen(settings: LuminaSettings, onApply: (LuminaSettings) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(settings) }
    var mode by remember { mutableStateOf(EditMode.MoveClock) }
    var brushSize by remember { mutableFloatStateOf(0.45f) }
    var eraser by remember { mutableStateOf(false) }
    var maskVersion by remember { mutableIntStateOf(0) }
    var selectedSticker by remember { mutableIntStateOf(-1) }
    val mask: Bitmap = remember(settings.wallpaperId) {
        WallpaperStore.loadMask(context, settings.wallpaperId)
    }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { now = LocalDateTime.now(); delay(ClockFormat.msToNextMinute(now)) }
    }
    val wallpaper = remember(draft.wallpaperId) { WallpaperStore.bitmap(context, draft) }
    val blurred = remember(draft.wallpaperId, draft.blur) { WallpaperStore.blurred(context, draft) }
    val tilt = rememberTilt(draft.tiltEnabled, draft.dynamicEffect in intArrayOf(1, 2, 3, 5, 6) || draft.petEnabled,
        draft.wiggleBounciness, draft.tiltSensitivity)
    val flip = rememberFlip(draft, tilt)

    fun paintAt(position: Offset) {
        if (previewSize.width == 0) return
        val fx = position.x / previewSize.width
        val fy = position.y / previewSize.height
        val canvas = AndroidCanvas(mask)
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            if (eraser) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            } else color = AndroidColor.WHITE
        }
        canvas.drawCircle(MaskLogic.toMaskX(fx), MaskLogic.toMaskY(fy),
            MaskLogic.brushRadius(brushSize), paint)
        maskVersion++
    }

    fun apply() {
        WallpaperStore.saveMask(context, draft.wallpaperId, mask)
        onApply(draft)
        Toast.makeText(context, "Applied", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .navigationBarsPadding().padding(bottom = 28.dp)) {
        // Cancel / title / Apply — like a real lock-screen editor.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = Color.White)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Edit lock screen", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Decoration · dynamic effects", fontSize = 12.sp, color = Muted)
            }
            Button(onClick = { apply(); onBack() }, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text("Apply", fontWeight = FontWeight.SemiBold)
            }
        }

        Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().aspectRatio(0.62f)
            .clip(RoundedCornerShape(36.dp))
            .border(1.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(36.dp))
            .onSizeChanged { previewSize = it }
            .pointerInput(mode) {
                when (mode) {
                    EditMode.MoveClock -> detectDragGestures { change, drag ->
                        change.consume()
                        if (previewSize.width > 0) {
                            draft = draft.copy(
                                clockX = (draft.clockX + drag.x / previewSize.width).coerceIn(-0.25f, 0.25f),
                                clockY = (draft.clockY + drag.y / previewSize.height).coerceIn(-0.25f, 0.25f),
                            ).coerced()
                        }
                    }
                    EditMode.Crop -> detectTransformGestures { _, pan, zoomChange, _ ->
                        if (previewSize.width > 0) {
                            draft = draft.copy(
                                zoom = (draft.zoom * zoomChange).coerceIn(1f, 2f),
                                wallpaperOffsetX = (draft.wallpaperOffsetX + pan.x / previewSize.width)
                                    .coerceIn(-0.3f, 0.3f),
                                wallpaperOffsetY = (draft.wallpaperOffsetY + pan.y / previewSize.height)
                                    .coerceIn(-0.3f, 0.3f),
                            ).coerced()
                        }
                    }
                    EditMode.Brush -> detectDragGestures(
                        onDragStart = { paintAt(it) },
                    ) { change, _ ->
                        change.consume()
                        paintAt(change.position)
                    }
                    EditMode.Stickers -> detectDragGestures { change, drag ->
                        change.consume()
                        if (previewSize.width > 0) {
                            val fx = drag.x / previewSize.width
                            val fy = drag.y / previewSize.height
                            val list = StickerLogic.decode(draft.stickerData)
                            when {
                                selectedSticker in list.indices -> {
                                    val st = list[selectedSticker]
                                    val moved = list.toMutableList()
                                    moved[selectedSticker] = st.copy(
                                        x = (st.x + fx).coerceIn(0.03f, 0.97f),
                                        y = (st.y + fy).coerceIn(0.03f, 0.97f))
                                    draft = draft.copy(stickerData = StickerLogic.encode(moved))
                                }
                                draft.petEnabled -> draft = draft.copy(
                                    petX = (draft.petX + fx).coerceIn(0.05f, 0.95f),
                                    petY = (draft.petY + fy).coerceIn(0.05f, 0.95f)).coerced()
                                draft.customText.isNotBlank() -> draft = draft.copy(
                                    textX = (draft.textX + fx).coerceIn(0.05f, 0.95f),
                                    textY = (draft.textY + fy).coerceIn(0.05f, 0.95f)).coerced()
                            }
                        }
                    }
                }
            }
            .semantics { contentDescription = "Editor preview" }) {
            // Read maskVersion so brush strokes redraw the effect + overlay.
            @Suppress("UNUSED_EXPRESSION") maskVersion
            val videoMode = draft.wallpaperSource == 2 && WallpaperStore.hasVideo(context)
            if (videoMode) {
                VideoWallpaper(Modifier.fillMaxSize(),
                    parallaxX = if (draft.tiltEnabled) -tilt.tiltX * 14f else 0f)
            }
            GlassClock(
                settings = draft,
                wallpaper = if (draft.wallpaperSource == 1) flip.current ?: wallpaper else wallpaper,
                blurred = blurred,
                timeText = ClockFormat.time(now, draft.hour24),
                dateText = if (draft.showDate) ClockFormat.date(now, long = true) else null,
                amPm = if (draft.hour24) null else ClockFormat.amPm(now.hour),
                progress = 1f, sweep = -1f, modifier = Modifier.fillMaxSize(),
                tiltX = tilt.tiltX, tiltY = tilt.tiltY, impulse = tilt.impulse,
                phase = tilt.phase,
                mask = if (draft.effectArea == 1 || draft.depthEnabled) mask else null,
                maskVersion = maskVersion,
                wiggleX = tilt.wiggleX, wiggleY = tilt.wiggleY,
                flipNext = flip.next, flipProgress = flip.progress, flipDirection = flip.direction,
                videoMode = videoMode, hour = now.hour,
            )
            if (draft.wallpaperSource == 1 && flip.bitmaps.size > 1) {
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 52.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    flip.bitmaps.indices.forEach { i ->
                        Box(Modifier.size(if (i == flip.index) 9.dp else 7.dp).clip(CircleShape)
                            .background(if (i == flip.index) Color.White else Color.White.copy(alpha = 0.45f)))
                    }
                }
            }
            if (mode == EditMode.Brush) {
                Image(mask.asImageBitmap(), contentDescription = "Painted effect area",
                    contentScale = ContentScale.FillBounds,
                    colorFilter = ColorFilter.tint(Color(0xFF22D3EE)),
                    modifier = Modifier.fillMaxSize().alpha(0.38f))
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                .padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text(when (mode) {
                    EditMode.MoveClock -> "Hold and drag the clock to adjust position"
                    EditMode.Crop -> "Pinch to crop · drag to reposition photo"
                    EditMode.Brush -> "Brush over the area for the dynamic effect"
                    EditMode.Stickers -> "Drag stickers, pet or text to move them"
                }, fontSize = 12.sp, color = Color.White)
            }
        }
        Spacer(Modifier.height(14.dp))

        // Mode tabs
        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
            listOf(EditMode.MoveClock to "Move clock", EditMode.Crop to "Crop photo",
                EditMode.Brush to "Brush area", EditMode.Stickers to "Stickers").forEach { (m, label) ->
                val selected = mode == m
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (selected) Accent else Color.Transparent)
                    .clickable { mode = m }
                    .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color.White else Muted)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Combinations", fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = Color.White)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Presets.ALL.forEach { preset ->
                    Column(Modifier.size(width = 132.dp, height = 104.dp)
                        .clip(RoundedCornerShape(18.dp)).background(Panel)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                        .clickable {
                            draft = preset.apply(draft).coerced()
                            if (draft.effectArea == 1) mode = EditMode.Brush
                            Toast.makeText(context, "${preset.name} applied — tweak anything, then Apply",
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
            Text("Decoration — dynamic effects", fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = Color.White)
            if (draft.wallpaperSource == 2) {
                Text("Video mode: Wiggle jelly cannot deform a video surface, so it pauses here. " +
                    "Glint, Glowing, filters, stickers and the pet still work over your video.",
                    fontSize = 12.sp, color = Accent2, lineHeight = 17.sp)
            }
            LuminaSettings.EFFECT_NAMES.chunked(4).forEach { rowNames ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowNames.forEach { name ->
                        val index = LuminaSettings.EFFECT_NAMES.indexOf(name)
                        val selected = draft.dynamicEffect == index
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(when (index) {
                                    1 -> listOf(Color(0xFF0E4A6E), Color(0xFF22D3EE))
                                    2 -> listOf(Color(0xFF123B7A), Color(0xFF38BDF8))
                                    3 -> listOf(Color(0xFF3B1D8F), Color(0xFFDB2777))
                                    4 -> listOf(Color(0xFF7C2D12), Color(0xFFF59E0B))
                                    5 -> listOf(Color(0xFF164E63), Color(0xFFA5F3FC))
                                    6 -> listOf(Color(0xFF831843), Color(0xFFF9A8D4))
                                    else -> listOf(Color(0xFF26262E), Color(0xFF3A3A44))
                                }))
                                .border(if (selected) 2.5.dp else 1.dp,
                                    if (selected) Accent2 else Color.White.copy(alpha = 0.15f),
                                    RoundedCornerShape(16.dp))
                                .clickable {
                                    draft = draft.copy(dynamicEffect = index)
                                    if (index == LuminaSettings.EFFECT_WIGGLE) tilt.testWiggle()
                                }
                                .semantics { contentDescription = "Effect $name" },
                                contentAlignment = Alignment.Center) {
                                Text(when (index) {
                                    1 -> "◍"; 2 -> "≈"; 3 -> "◎"; 4 -> "∿"; 5 -> "✦"; 6 -> "❀"; else -> "—"
                                }, fontSize = 26.sp, color = Color.White)
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(name, fontSize = 11.sp, color = if (selected) Color.White else Muted)
                        }
                    }
                    repeat(4 - rowNames.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            // Effect-specific controls (only the chosen effect's, live in preview)
            when (draft.dynamicEffect) {
                LuminaSettings.EFFECT_WIGGLE -> {
                    SettingSlider("Wiggle strength", "${(draft.wiggleStrength * 100).toInt()}%",
                        draft.wiggleStrength, 0f..1f) { draft = draft.copy(wiggleStrength = it) }
                    SettingSlider("Bounciness", "${(draft.wiggleBounciness * 100).toInt()}%",
                        draft.wiggleBounciness, 0f..1f) { draft = draft.copy(wiggleBounciness = it) }
                    Button(onClick = { tilt.testWiggle() },
                        modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                        Text("Test wiggle — shake the jelly", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text("On the lock screen: gently shake the phone, or drag the wallpaper and let go.",
                        fontSize = 12.sp, color = Muted)
                }
                LuminaSettings.EFFECT_GLINT -> {
                    SettingSlider("Glint intensity", "${(draft.glintIntensity * 100).toInt()}%",
                        draft.glintIntensity, 0f..1f) { draft = draft.copy(glintIntensity = it) }
                    Text("Tilt the phone — holographic light sweeps across the wallpaper.",
                        fontSize = 12.sp, color = Muted)
                }
                LuminaSettings.EFFECT_GLOWING -> {
                    SettingSlider("Breathing speed", "${(draft.glowSpeed * 100).toInt()}%",
                        draft.glowSpeed, 0f..1f) { draft = draft.copy(glowSpeed = it) }
                    SettingSlider("Glow intensity", "${(draft.glowIntensity * 100).toInt()}%",
                        draft.glowIntensity, 0f..1f) { draft = draft.copy(glowIntensity = it) }
                }
            }
            // Effect area: Full / Custom (Subject/Background omitted — no fake segmentation)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
                .padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Effect area", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
                    listOf(0 to "Full screen", 1 to "Custom brush").forEach { (area, label) ->
                        val selected = draft.effectArea == area
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(13.dp))
                            .background(if (selected) Accent else Color.Transparent)
                            .clickable {
                                draft = draft.copy(effectArea = area)
                                if (area == 1) mode = EditMode.Brush
                            }
                            .semantics { contentDescription = "Effect area $label" },
                            contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                }
                if (draft.effectArea == 1) {
                    Spacer(Modifier.height(8.dp))
                    Text("The effect renders only where you brush. Switch to Brush area above and paint on the preview.",
                        fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
                }
            }
            if (mode == EditMode.Brush || draft.effectArea == 1) {
                SettingSlider("Brush size", "${(brushSize * 100).toInt()}%", brushSize, 0f..1f) {
                    brushSize = it
                }
                SettingSwitch("Eraser", "Erase painted effect area instead of painting", eraser) {
                    eraser = it
                }
                OutlinedButton(onClick = {
                    AndroidCanvas(mask).drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    maskVersion++
                }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                    Text("Clear painted area", color = Color.White)
                }
            }
            // Depth: clock behind brushed subject
            SettingSwitch("Depth — clock behind subject",
                "Brush your subject, and it stands in front of the glass clock",
                draft.depthEnabled) {
                draft = draft.copy(depthEnabled = it)
                if (it) mode = EditMode.Brush
            }
            if (draft.depthEnabled) {
                val coverage = remember(maskVersion) {
                    val px = IntArray(mask.width * mask.height)
                    mask.getPixels(px, 0, mask.width, 0, 0, mask.width, mask.height)
                    MaskLogic.coverage(px)
                }
                if (coverage < 0.005f) {
                    Text("Nothing brushed yet: switch to Brush area above and paint over your " +
                        "subject (person, pet, flower). That painted part will cover the clock.",
                        fontSize = 12.sp, color = Accent2, lineHeight = 17.sp)
                } else {
                    Text("Subject painted. Tilt the phone — subject and background move at " +
                        "different rates, so the clock sits between them.",
                        fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
                }
            }
            // Film / colourful filters
            Text("Wallpaper filter", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            LuminaSettings.FILTER_NAMES.chunked(4).forEach { rowNames ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowNames.forEach { name ->
                        val index = LuminaSettings.FILTER_NAMES.indexOf(name)
                        val selected = draft.filterIndex == index
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Accent else Panel)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .clickable { draft = draft.copy(filterIndex = index) }
                            .semantics { contentDescription = "Filter $name" },
                            contentAlignment = Alignment.Center) {
                            Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                    repeat(4 - rowNames.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (draft.filterIndex != 0) {
                SettingSlider("Filter intensity", "${(draft.filterIntensity * 100).toInt()}%",
                    draft.filterIntensity, 0f..1f) { draft = draft.copy(filterIntensity = it) }
            }
            // Stickers tray
            Text("Stickers", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text("Tap to add, then drag on the preview (Stickers tab). My photo uses your wallpaper photo.",
                fontSize = 12.sp, color = Muted)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StickerLogic.NAMES.forEachIndexed { type, name ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(62.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                            .clickable {
                                val list = StickerLogic.decode(draft.stickerData).toMutableList()
                                list.add(Sticker(type, 0.5f, 0.55f, 1f, 0f))
                                selectedSticker = list.lastIndex
                                draft = draft.copy(stickerData = StickerLogic.encode(list))
                                mode = EditMode.Stickers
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
            run {
                val list = StickerLogic.decode(draft.stickerData)
                if (list.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEachIndexed { i, st ->
                            val selected = selectedSticker == i
                            Box(Modifier.height(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Accent else Panel)
                                .clickable { selectedSticker = i; mode = EditMode.Stickers }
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
                            draft = draft.copy(stickerData = StickerLogic.encode(moved))
                        }
                        SettingSlider("Sticker rotation", "${sel.rotation.toInt()}°",
                            sel.rotation, -180f..180f) { v ->
                            val moved = list.toMutableList()
                            moved[selectedSticker] = sel.copy(rotation = v)
                            draft = draft.copy(stickerData = StickerLogic.encode(moved))
                        }
                        OutlinedButton(onClick = {
                            val moved = list.toMutableList()
                            moved.removeAt(selectedSticker)
                            selectedSticker = -1
                            draft = draft.copy(stickerData = StickerLogic.encode(moved))
                        }, modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(16.dp)) {
                            Text("Delete selected sticker", color = Color(0xFFFDA4AF))
                        }
                    }
                }
            }
            // Pet companion
            SettingSwitch("Pet companion",
                "A little pet lives on your lock screen — it breathes, blinks, leans with tilt, " +
                    "bounces when shaken, sleeps at night and shows a bolt while charging",
                draft.petEnabled) { draft = draft.copy(petEnabled = it) }
            if (draft.petEnabled) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
                    listOf("Cat", "Dog", "Bunny").forEachIndexed { i, label ->
                        val selected = draft.petType == i
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(13.dp))
                            .background(if (selected) Accent else Color.Transparent)
                            .clickable { draft = draft.copy(petType = i) }
                            .semantics { contentDescription = "Pet $label" },
                            contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                }
                Text("Drag the pet on the preview with the Stickers tab (deselect stickers first).",
                    fontSize = 12.sp, color = Muted)
            }
            // Custom text
            Text("Your text", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            OutlinedTextField(
                value = draft.customText,
                onValueChange = { draft = draft.copy(customText = it.take(40)) },
                label = { Text("Text on lock screen") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
                    .semantics { contentDescription = "Custom text input" },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Accent2, unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    focusedLabelColor = Accent2, unfocusedLabelColor = Muted),
            )
            if (draft.customText.isNotBlank()) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
                    listOf("Sans", "Serif", "Mono", "Condensed").forEachIndexed { i, label ->
                        val selected = draft.textStyle == i
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(13.dp))
                            .background(if (selected) Accent else Color.Transparent)
                            .clickable { draft = draft.copy(textStyle = i) }
                            .semantics { contentDescription = "Text style $label" },
                            contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                }
                SettingSlider("Text size", "${(draft.textSize * 100).toInt()}%",
                    draft.textSize, 0f..1f) { draft = draft.copy(textSize = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    LuminaSettings.TEXT_COLORS.forEachIndexed { i, argb ->
                        val selected = draft.textColorIndex == i
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(argb))
                            .border(if (selected) 3.dp else 1.dp,
                                if (selected) Accent2 else Color.White.copy(alpha = 0.25f), CircleShape)
                            .clickable { draft = draft.copy(textColorIndex = i) }
                            .semantics { contentDescription = "Text colour ${i + 1}" })
                    }
                }
                Text("Drag the text on the preview with the Stickers tab.",
                    fontSize = 12.sp, color = Muted)
            }
            SettingSlider("Refraction", "${(draft.refraction * 100).toInt()}%", draft.refraction, 0f..1f) {
                draft = draft.copy(refraction = it)
            }
            SettingSwitch("Tilt & shake effect",
                "Shake wobbles the Wiggle jelly; tilt bends it and moves parallax, refraction and light",
                draft.tiltEnabled) {
                draft = draft.copy(tiltEnabled = it)
            }
            SettingSlider("Tilt sensitivity", "%.1f×".format(draft.tiltSensitivity),
                draft.tiltSensitivity, 0.3f..2f) {
                draft = draft.copy(tiltSensitivity = it)
            }
            Button(onClick = {
                apply()
                context.startActivity(Intent(context, LockActivity::class.java)
                    .putExtra(LockActivity.EXTRA_SIMULATION, true))
            }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text("Apply & preview — tilt your device", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(onClick = {
                draft = draft.copy(clockX = 0f, clockY = 0f, wallpaperOffsetX = 0f, wallpaperOffsetY = 0f, zoom = 1f)
            }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Reset position & crop", color = Color.White)
            }
        }
    }
}
