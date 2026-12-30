package com.shahriar.lumina

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import java.time.LocalDateTime

val Ink = Color(0xFF05060F)
val Panel = Color(0xFF12142B)
val Panel2 = Color(0xFF1B1E3D)
val Accent = Color(0xFF8B7CFF)
val Accent2 = Color(0xFF22D3EE)
val Muted = Color(0xFFA7ABC4)

@Composable
fun LuminaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, secondary = Accent2, background = Ink, surface = Panel,
            onBackground = Color.White, onSurface = Color.White, onPrimary = Color.White,
        ),
        content = content,
    )
}

enum class Screen { Home, Wallpaper, Editor, Customize, Permissions }

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        Channels.ensure(this)
        setContent { LuminaTheme { LuminaApp(resumeTick.intValue) } }
    }
    override fun onResume() { super.onResume(); resumeTick.intValue++ }
}

@Composable
fun LuminaApp(resumeTick: Int = 0) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    var screen by remember { mutableStateOf(Screen.Home) }
    val haptics = LocalHapticFeedback.current

    fun update(next: LuminaSettings) {
        val wasEnabled = settings.enabled
        settings = next.coerced()
        store.save(settings)
        if (settings.enabled != wasEnabled) {
            if (settings.enabled) runCatching { TriggerControl.start(context) }
            else TriggerControl.stop(context)
        }
    }
    // If the effect was left on, make sure the watcher is alive.
    LaunchedEffect(Unit) { if (settings.enabled) runCatching { TriggerControl.start(context) } }

    Surface(Modifier.fillMaxSize(), color = Ink) {
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF0B0E2A), Ink, Color(0xFF071826))))) {
            AnimatedContent(
                targetState = screen, label = "screen",
                transitionSpec = {
                    (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 320f)) { it / 5 } + fadeIn())
                        .togetherWith(slideOutHorizontally(spring(dampingRatio = 0.85f, stiffness = 320f)) { -it / 5 } + fadeOut())
                },
            ) { current ->
                when (current) {
                    Screen.Home -> HomeScreen(settings, { update(it) },
                        onNavigate = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); screen = it })
                    Screen.Wallpaper -> WallpaperScreen(settings, { update(it) }) { screen = Screen.Home }
                    Screen.Editor -> EditorScreen(settings, onApply = { update(it) }) { screen = Screen.Home }
                    Screen.Customize -> CustomizeScreen(settings, { update(it) }) { screen = Screen.Home }
                    Screen.Permissions -> PermissionsScreen(resumeTick) { screen = Screen.Home }
                }
            }
        }
    }
}

/* ---------------- shared pieces ---------------- */

@Composable
fun LivePreview(settings: LuminaSettings, modifier: Modifier = Modifier, replayKey: Any? = null) {
    val context = LocalContext.current
    val wallpaper = remember(settings.wallpaperId) { WallpaperStore.bitmap(context, settings) }
    val blurred = remember(settings.wallpaperId, settings.blur) { WallpaperStore.blurred(context, settings) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { now = LocalDateTime.now(); delay(ClockFormat.msToNextMinute(now)) }
    }
    val mask = remember(settings.wallpaperId, settings.effectArea, settings.depthEnabled) {
        if (settings.effectArea == 1 || settings.depthEnabled)
            WallpaperStore.loadMask(context, settings.wallpaperId) else null
    }
    val tilt = rememberTilt(settings.tiltEnabled, settings.dynamicEffect in intArrayOf(1, 2, 3, 5, 6) || settings.petEnabled,
        settings.wiggleBounciness, settings.tiltSensitivity)
    val flip = rememberFlip(settings, tilt)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(replayKey, settings.wallpaperId, settings.wallpaperSource) {
        progress.snapTo(0f)
        delay(if (settings.aodIntro) (450 / settings.animSpeed).toLong() else 60)
        progress.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 95f * settings.animSpeed))
    }
    val videoMode = settings.wallpaperSource == 2 && WallpaperStore.hasVideo(context)
    val effectiveWallpaper = if (settings.wallpaperSource == 1) flip.current ?: wallpaper else wallpaper
    Box(modifier) {
        if (videoMode) {
            VideoWallpaper(Modifier.fillMaxSize(),
                parallaxX = if (settings.tiltEnabled) -tilt.tiltX * 18f else 0f)
        }
        GlassClock(
            settings = settings, wallpaper = effectiveWallpaper, blurred = blurred,
            timeText = ClockFormat.time(now, settings.hour24),
            dateText = if (settings.showDate) ClockFormat.date(now, long = true) else null,
            amPm = if (settings.hour24) null else ClockFormat.amPm(now.hour),
            progress = progress.value, sweep = -1f, modifier = Modifier.fillMaxSize(),
            tiltX = tilt.tiltX, tiltY = tilt.tiltY, impulse = tilt.impulse,
            phase = tilt.phase, mask = mask,
            wiggleX = tilt.wiggleX, wiggleY = tilt.wiggleY,
            flipNext = flip.next, flipProgress = flip.progress, flipDirection = flip.direction,
            videoMode = videoMode, hour = now.hour,
        )
        if (settings.wallpaperSource == 1 && flip.bitmaps.size > 1) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                flip.bitmaps.indices.forEach { i ->
                    Box(Modifier.size(if (i == flip.index) 9.dp else 7.dp).clip(CircleShape)
                        .background(if (i == flip.index) Color.White else Color.White.copy(alpha = 0.45f)))
                }
            }
        }
    }
}

@Composable
internal fun TopBar(title: String, subtitle: String, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Panel2)
                .clickable { onBack() }.semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_back), null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.size(14.dp))
        }
        Column {
            Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(subtitle, fontSize = 13.sp, color = Muted)
        }
    }
}

@Composable
private fun NavRow(iconRes: Int, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
        .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(22.dp))
        .clickable { onClick() }.padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Accent, Accent2))), contentAlignment = Alignment.Center) {
            Icon(painterResource(iconRes), null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 13.sp, color = Muted)
        }
        Icon(painterResource(R.drawable.ic_chevron), null, tint = Muted, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
        .padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 12.sp, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Color.White))
    }
}

@Composable
internal fun SettingSlider(title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
        .padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(valueLabel, fontSize = 13.sp, color = Accent2, fontWeight = FontWeight.SemiBold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f)))
    }
}

/* ---------------- Home ---------------- */

@Composable
internal fun HomeScreen(settings: LuminaSettings, update: (LuminaSettings) -> Unit, onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(context,
            "Notifications are off — the lock clock may not appear. You can allow it in Permissions.",
            Toast.LENGTH_LONG).show()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .navigationBarsPadding().padding(bottom = 28.dp)) {
        TopBar("Lumina", "Liquid-glass lock clock for any phone")
        // Live hero preview — tap for the full-screen effect.
        Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().aspectRatio(0.80f)
            .clip(RoundedCornerShape(36.dp))
            .border(1.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(36.dp))
            .clickable {
                context.startActivity(Intent(context, LockActivity::class.java)
                    .putExtra(LockActivity.EXTRA_PREVIEW, true))
            }
            .semantics { contentDescription = "Live preview. Tap for full-screen preview" }) {
            LivePreview(settings, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text("Tap to preview full screen", fontSize = 12.sp, color = Color.White)
            }
        }
        Spacer(Modifier.height(18.dp))
        // Enable / disable with real status.
        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Panel2, Panel)))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (settings.enabled) "Effect is ON" else "Effect is OFF",
                    fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(if (settings.enabled)
                    "The glass clock appears when your screen turns on."
                    else "Turn it on to see the glass clock on wake.",
                    fontSize = 13.sp, color = Muted)
            }
            Switch(checked = settings.enabled, onCheckedChange = { on ->
                if (on && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                update(settings.copy(enabled = on))
            }, colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Color.White),
                modifier = Modifier.semantics { contentDescription = "Enable effect" })
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NavRow(R.drawable.ic_expand, "Full-screen preview", "Play the AOD-to-glass animation") {
                context.startActivity(Intent(context, LockActivity::class.java)
                    .putExtra(LockActivity.EXTRA_PREVIEW, true))
            }
            NavRow(R.drawable.ic_image, "Wallpaper", "Your photo or built-in art, zoom and dim") {
                onNavigate(Screen.Wallpaper)
            }
            NavRow(R.drawable.ic_expand, "Edit & decoration", "Drag clock, pinch crop, brush effects, tilt") {
                onNavigate(Screen.Editor)
            }
            NavRow(R.drawable.ic_tune, "Customize", "Glass, size, tint, format and motion") {
                onNavigate(Screen.Customize)
            }
            NavRow(R.drawable.ic_shield, "Permissions & how it works", "What Lumina can and cannot do") {
                onNavigate(Screen.Permissions)
            }
        }
    }
}

/* ---------------- Wallpaper ---------------- */

@Composable
internal fun WallpaperScreen(settings: LuminaSettings, update: (LuminaSettings) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            if (WallpaperStore.saveCustom(context, uri)) {
                update(settings.copy(wallpaperId = "custom", wallpaperSource = 0))
                Toast.makeText(context, "Wallpaper saved", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context, "Could not read that photo — try another", Toast.LENGTH_LONG).show()
        }
    }
    var flipRefresh by remember { mutableIntStateOf(0) }
    val flipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        if (uris.isNotEmpty()) {
            val count = WallpaperStore.addFlipPhotos(context, uris)
            flipRefresh++
            update(settings.copy(wallpaperSource = 1, flipCount = count))
            Toast.makeText(context, "Flip Cards: $count photo(s) saved", Toast.LENGTH_SHORT).show()
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            if (WallpaperStore.saveVideo(context, uri)) {
                update(settings.copy(wallpaperSource = 2, wallpaperId = "custom"))
                Toast.makeText(context, "Video wallpaper saved", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context, "Could not read that video — try another", Toast.LENGTH_LONG).show()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .navigationBarsPadding().padding(bottom = 28.dp)) {
        TopBar("Wallpaper", "The glass digits refract this image", onBack)
        Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().aspectRatio(0.72f)
            .clip(RoundedCornerShape(32.dp))
            .border(1.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(32.dp))) {
            LivePreview(settings, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(16.dp))
        // Wallpaper source: Photo / Flip Cards / Video (serial order)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
                listOf(0 to "Photo", 1 to "Flip Cards", 2 to "Video").forEach { (src, label) ->
                    val selected = settings.wallpaperSource == src
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (selected) Accent else Color.Transparent)
                        .clickable { update(settings.copy(wallpaperSource = src)) }
                        .semantics { contentDescription = "Wallpaper source $label" },
                        contentAlignment = Alignment.Center) {
                        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else Muted)
                    }
                }
            }
            if (settings.wallpaperSource == 1) {
                val count = remember(flipRefresh, settings.flipCount) { WallpaperStore.flipCount(context) }
                Text("Flip Cards — tilt the phone left or right to flip between your photos (2–4).",
                    fontSize = 13.sp, color = Muted, lineHeight = 19.sp)
                if (count == 0) {
                    Text("No flip photos yet. Add at least 2 of your own photos.",
                        fontSize = 13.sp, color = Accent2)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        (0 until count).forEach { i ->
                            val bmp = remember(i, flipRefresh) { WallpaperStore.flipBitmap(context, i) }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().aspectRatio(0.62f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp))) {
                                    if (bmp != null) Image(bmp.asImageBitmap(), "Flip photo ${i + 1}",
                                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Row {
                                    Text("‹", fontSize = 20.sp, color = Color.White,
                                        modifier = Modifier.size(48.dp)
                                            .clickable {
                                                WallpaperStore.moveFlipPhoto(context, i, -1); flipRefresh++
                                            }
                                            .semantics { contentDescription = "Move flip photo ${i + 1} left" }
                                            .padding(12.dp))
                                    Text("✕", fontSize = 15.sp, color = Color(0xFFFDA4AF),
                                        modifier = Modifier.size(48.dp)
                                            .clickable {
                                                val n = WallpaperStore.removeFlipPhoto(context, i)
                                                flipRefresh++
                                                update(settings.copy(flipCount = n))
                                            }
                                            .semantics { contentDescription = "Remove flip photo ${i + 1}" }
                                            .padding(14.dp))
                                    Text("›", fontSize = 20.sp, color = Color.White,
                                        modifier = Modifier.size(48.dp)
                                            .clickable {
                                                WallpaperStore.moveFlipPhoto(context, i, 1); flipRefresh++
                                            }
                                            .semantics { contentDescription = "Move flip photo ${i + 1} right" }
                                            .padding(12.dp))
                                }
                            }
                        }
                    }
                }
                Button(onClick = {
                    flipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                    Text(if (count == 0) "Add flip photos" else "Add more photos (max 4)",
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("Flip transition", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
                    LuminaSettings.FLIP_NAMES.forEachIndexed { i, label ->
                        val selected = settings.flipTransition == i
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(13.dp))
                            .background(if (selected) Accent else Color.Transparent)
                            .clickable { update(settings.copy(flipTransition = i)) }
                            .semantics { contentDescription = "Flip transition $label" },
                            contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                }
            }
            if (settings.wallpaperSource == 2) {
                Text("Video wallpaper plays muted and looping on the lock screen, with the glass " +
                    "clock and tilt parallax over it. It uses more battery than a photo while " +
                    "the screen is on. Jelly mesh effects (Wiggle) cannot deform a video, so " +
                    "they pause in Video mode; Glint and Glowing still work over it.",
                    fontSize = 13.sp, color = Muted, lineHeight = 19.sp)
                if (WallpaperStore.hasVideo(context)) {
                    Text("A video is saved and ready.", fontSize = 13.sp, color = Accent2)
                }
                Button(onClick = {
                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                    Text("Choose my video", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent),
        ) {
            Icon(painterResource(R.drawable.ic_image), null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(10.dp))
            Text("Choose my photo", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        if (settings.wallpaperId == "custom") {
            Text("Using your photo (saved inside Lumina, so it stays even if the original moves).",
                fontSize = 13.sp, color = Accent2, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("Built-in wallpapers", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.padding(horizontal = 20.dp).height(480.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false,
        ) {
            items(BUILTIN_WALLPAPERS) { wp ->
                val thumb = remember(wp.id) { WallpaperStore.generate(wp, 240, 420) }
                val selected = settings.wallpaperId == wp.id
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.57f).clip(RoundedCornerShape(18.dp))
                        .border(if (selected) 2.5.dp else 1.dp,
                            if (selected) Accent2 else Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .clickable { update(settings.copy(wallpaperId = wp.id, wallpaperSource = 0)) }
                        .semantics { contentDescription = wp.name }) {
                        Image(thumb.asImageBitmap(), contentDescription = wp.name,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (selected) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp)
                            .clip(CircleShape).background(Accent2), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_check), null, tint = Color.Black, modifier = Modifier.size(15.dp))
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(wp.name, fontSize = 11.sp, color = if (selected) Color.White else Muted)
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingSlider("Wallpaper zoom", "%.2f×".format(settings.zoom), settings.zoom, 1f..2f) {
                update(settings.copy(zoom = it))
            }
            SettingSlider("Wallpaper dim", "${(settings.dim * 100).toInt()}%", settings.dim, 0f..0.7f) {
                update(settings.copy(dim = it))
            }
        }
    }
}

/* ---------------- Customize ---------------- */

@Composable
internal fun CustomizeScreen(settings: LuminaSettings, update: (LuminaSettings) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .navigationBarsPadding().padding(bottom = 28.dp)) {
        TopBar("Customize", "Every change previews live and is saved", onBack)
        Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().aspectRatio(0.72f)
            .clip(RoundedCornerShape(32.dp))
            .border(1.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(32.dp))) {
            LivePreview(settings, Modifier.fillMaxSize(), replayKey = settings.aodIntro)
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingSlider("Clock size", "${(settings.clockSize * 100).toInt()}%", settings.clockSize, 0.7f..1.12f) {
                update(settings.copy(clockSize = it))
            }
            SettingSlider("Glass opacity", "${(settings.glassOpacity * 100).toInt()}%", settings.glassOpacity, 0.1f..0.9f) {
                update(settings.copy(glassOpacity = it))
            }
            SettingSlider("Glass brightness", "${(settings.glassBrightness * 100).toInt()}%", settings.glassBrightness, 0f..1f) {
                update(settings.copy(glassBrightness = it))
            }
            SettingSlider("Frosted blur", "${(settings.blur * 100).toInt()}%", settings.blur, 0f..1f) {
                update(settings.copy(blur = it))
            }
            // Tint swatches
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
                .padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Glass tint — ${LuminaSettings.TINT_NAMES[settings.tintIndex]}",
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    LuminaSettings.TINTS.forEachIndexed { index, argb ->
                        val selected = settings.tintIndex == index
                        Box(Modifier.size(44.dp).clip(CircleShape)
                            .background(if (index == 0) Color.White.copy(alpha = 0.85f) else Color(argb))
                            .border(if (selected) 3.dp else 1.dp,
                                if (selected) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                            .clickable { update(settings.copy(tintIndex = index)) }
                            .semantics { contentDescription = "Tint ${LuminaSettings.TINT_NAMES[index]}" },
                            contentAlignment = Alignment.Center) {
                            if (selected) Icon(painterResource(R.drawable.ic_check), null,
                                tint = Color.Black, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            // 12 / 24 hour segmented choice
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
                .padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Time format", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
                    listOf(true to "24-hour · 0216", false to "12-hour · 0216 AM").forEach { (is24, label) ->
                        val selected = settings.hour24 == is24
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(13.dp))
                            .background(if (selected) Accent else Color.Transparent)
                            .clickable { update(settings.copy(hour24 = is24)) }
                            .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                }
            }
            SettingSlider("Animation speed", "%.1f×".format(settings.animSpeed), settings.animSpeed, 0.6f..1.6f) {
                update(settings.copy(animSpeed = it))
            }
            SettingSwitch("Show date", "Date above the glass clock", settings.showDate) {
                update(settings.copy(showDate = it))
            }
            SettingSwitch("AOD intro", "Black screen, small clock, then the spring expansion", settings.aodIntro) {
                update(settings.copy(aodIntro = it))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
                .padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("AOD style", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f)).padding(4.dp)) {
                    LuminaSettings.AOD_NAMES.forEachIndexed { i, label ->
                        val selected = settings.aodStyle == i
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(13.dp))
                            .background(if (selected) Accent else Color.Transparent)
                            .clickable { update(settings.copy(aodStyle = i)) }
                            .semantics { contentDescription = "AOD style $label" },
                            contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                }
            }
            SettingSwitch("Light sweep", "A shine travels across the glass digits", settings.lightSweep) {
                update(settings.copy(lightSweep = it))
            }
            SettingSwitch("Phone & camera shortcuts", "Corner buttons on the lock clock", settings.shortcuts) {
                update(settings.copy(shortcuts = it))
            }
        }
    }
}

/* ---------------- Permissions ---------------- */

@Composable
internal fun PermissionsScreen(resumeTick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(resumeTick) { refresh++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    val notifGranted = remember(refresh) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
    }
    val fsiGranted = remember(refresh) {
        if (Build.VERSION.SDK_INT >= 34) {
            context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: false
        } else true
    }
    val batteryFree = remember(refresh) {
        context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .navigationBarsPadding().padding(bottom = 28.dp)) {
        TopBar("Permissions", "Real status, real buttons — nothing hidden", onBack)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PermissionRow(
                title = "Notifications",
                body = "Needed so Android lets Lumina show the clock the moment the screen turns on.",
                granted = notifGranted,
            ) {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else openAppSettings(context)
            }
            PermissionRow(
                title = "Full-screen clock",
                body = if (Build.VERSION.SDK_INT >= 34)
                    "Android 14+ asks separately before an app may appear full-screen over the lock screen."
                    else "Allowed automatically on this Android version.",
                granted = fsiGranted,
            ) {
                if (Build.VERSION.SDK_INT >= 34) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:${context.packageName}")))
                    }.onFailure { openAppSettings(context) }
                }
            }
            PermissionRow(
                title = "Battery — unrestricted",
                body = "Stops the phone from putting Lumina to sleep, so the clock still appears after hours idle.",
                granted = batteryFree,
            ) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")))
                }.onFailure { openAppSettings(context) }
            }
            OutlinedButton(onClick = { refresh++ }, modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp)) {
                Text("Refresh status", color = Color.White, fontSize = 15.sp)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
                .padding(20.dp)) {
                Text("How it works — honestly", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                listOf(
                    "Lumina cannot replace your phone's PIN, pattern or fingerprint lock, and no normal app can. Your real lock stays exactly as it is, underneath.",
                    "When the screen turns on, Lumina appears over the lock screen: a short black AOD-style intro, then the clock springs into huge liquid-glass digits over your wallpaper.",
                    "Swipe up (or tap the fingerprint ring) and Lumina steps aside — your phone's own unlock prompt appears. Your fingerprint also still works as usual.",
                    "The black intro is an AOD-style animation, not true always-on display: it does not keep the screen lit while the phone sleeps, so it costs almost no battery.",
                    "Some phone brands (Xiaomi, vivo, OPPO…) may need \"autostart\" / \"allow background\" enabled for Lumina in system settings if the clock ever stops appearing.",
                    "Your photo wallpaper is copied into Lumina's private storage. Nothing is uploaded anywhere; Lumina has no internet permission.",
                ).forEach { line ->
                    Row(Modifier.padding(vertical = 5.dp)) {
                        Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(Accent2))
                        Spacer(Modifier.size(10.dp))
                        Text(line, fontSize = 14.sp, color = Color(0xFFD8DAEA), lineHeight = 20.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, body: String, granted: Boolean, onRequest: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.weight(1f))
            Box(Modifier.clip(CircleShape)
                .background(if (granted) Color(0xFF14532D) else Color(0xFF5B21B6))
                .padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(if (granted) "Allowed" else "Not yet", fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(body, fontSize = 13.sp, color = Muted, lineHeight = 19.sp)
        if (!granted) {
            Spacer(Modifier.height(14.dp))
            Button(onClick = onRequest, modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text("Allow", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")))
    }
}
