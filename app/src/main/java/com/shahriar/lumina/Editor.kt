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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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

private enum class EditMode { MoveClock, Crop, Brush }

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
    val tilt = rememberTilt(draft.tiltEnabled, draft.dynamicEffect != 0)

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
                }
            }
            .semantics { contentDescription = "Editor preview" }) {
            // Read maskVersion so brush strokes redraw the effect + overlay.
            @Suppress("UNUSED_EXPRESSION") maskVersion
            GlassClock(
                settings = draft, wallpaper = wallpaper, blurred = blurred,
                timeText = ClockFormat.time(now, draft.hour24),
                dateText = if (draft.showDate) ClockFormat.date(now, long = true) else null,
                amPm = if (draft.hour24) null else ClockFormat.amPm(now.hour),
                progress = 1f, sweep = -1f, modifier = Modifier.fillMaxSize(),
                tiltX = tilt.tiltX, tiltY = tilt.tiltY, impulse = tilt.impulse,
                phase = tilt.phase, mask = if (draft.effectArea == 1) mask else null,
            )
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
                }, fontSize = 12.sp, color = Color.White)
            }
        }
        Spacer(Modifier.height(14.dp))

        // Mode tabs
        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
            listOf(EditMode.MoveClock to "Move clock", EditMode.Crop to "Crop photo",
                EditMode.Brush to "Brush area").forEach { (m, label) ->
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
            Text("Decoration — dynamic effects", fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LuminaSettings.EFFECT_NAMES.forEachIndexed { index, name ->
                    val selected = draft.dynamicEffect == index
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(when (index) {
                                1 -> listOf(Color(0xFF0E4A6E), Color(0xFF22D3EE))
                                2 -> listOf(Color(0xFF123B7A), Color(0xFF38BDF8))
                                3 -> listOf(Color(0xFF3B1D8F), Color(0xFFDB2777))
                                else -> listOf(Color(0xFF26262E), Color(0xFF3A3A44))
                            }))
                            .border(if (selected) 2.5.dp else 1.dp,
                                if (selected) Accent2 else Color.White.copy(alpha = 0.15f),
                                RoundedCornerShape(16.dp))
                            .clickable { draft = draft.copy(dynamicEffect = index) }
                            .semantics { contentDescription = "Effect $name" },
                            contentAlignment = Alignment.Center) {
                            Text(when (index) { 1 -> "◍"; 2 -> "≈"; 3 -> "◎"; else -> "—" },
                                fontSize = 26.sp, color = Color.White)
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(name, fontSize = 11.sp, color = if (selected) Color.White else Muted)
                    }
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
            SettingSlider("Refraction", "${(draft.refraction * 100).toInt()}%", draft.refraction, 0f..1f) {
                draft = draft.copy(refraction = it)
            }
            SettingSwitch("Tilt & shake effect",
                "Tilt moves parallax, refraction and light; shake ripples the effect", draft.tiltEnabled) {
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
