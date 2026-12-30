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
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import java.time.LocalDateTime

val Ink = LuminaDesign.BgMid
val Panel = LuminaDesign.Card
val Panel2 = LuminaDesign.CardInner
val Accent = LuminaDesign.Violet
val Accent2 = LuminaDesign.Cyan
val Muted = LuminaDesign.TextMuted

@Composable
fun LuminaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, secondary = Accent2, background = Ink, surface = Panel,
            onBackground = Color.White, onSurface = Color.White, onPrimary = Color.White,
        ),
        typography = androidx.compose.material3.Typography(
            displayLarge = androidx.compose.ui.text.TextStyle(
                fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
            headlineLarge = androidx.compose.ui.text.TextStyle(
                fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
            titleLarge = androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Bold),
            bodyLarge = androidx.compose.ui.text.TextStyle(lineHeight = 24.sp),
            labelLarge = androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.SemiBold),
        ),
        content = content,
    )
}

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

/**
 * v1.2 shell: 5-tab bottom navigation, everything auto-saves instantly,
 * swipe-back from BOTH edges + system back walk the visit history.
 */
@Composable
fun LuminaApp(resumeTick: Int = 0, initialTab: Tab = Tab.Home) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    val history = remember { NavHistory() }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialTab) }
    val editor = remember { EditorState() }
    var sheetExpanded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val scrollStates = remember { Tab.entries.associateWith { ScrollState(0) } }

    fun update(next: LuminaSettings) {
        val wasEnabled = settings.enabled
        settings = next.coerced()
        store.save(settings)
        if (settings.enabled != wasEnabled) {
            if (settings.enabled) runCatching { TriggerControl.start(context) }
            else TriggerControl.stop(context)
        }
    }
    LaunchedEffect(Unit) { if (settings.enabled) runCatching { TriggerControl.start(context) } }

    fun goTo(next: Tab) {
        if (next == tab) { sheetExpanded = !sheetExpanded; return }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        history.visit(next)
        tab = next
    }
    fun goBack() {
        val prev = history.back()
        if (prev != null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            tab = prev
        }
    }
    BackHandler(enabled = history.canGoBack) { goBack() }

    val gesture = when {
        tab == Tab.Effects && editor.brushing -> PreviewGesture.Brush
        tab == Tab.Wallpaper && editor.cropMode -> PreviewGesture.Crop
        tab == Tab.Decorate -> PreviewGesture.DecorateDrag
        else -> PreviewGesture.None
    }
    val holder = rememberMaskHolder(settings.wallpaperId)
    var splashDone by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Ink) {
      Box(Modifier.fillMaxSize()) {
        SwipeBackContainer(enabled = history.canGoBack, onBack = { goBack() }) {
          BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = maxHeight
        // 1) Full-screen live canvas — the photo IS the screen (video pattern).
        CanvasPreview(
            settings, { update(it) }, gesture = gesture,
            hint = when (gesture) {
                PreviewGesture.Brush -> "Brush over the area for the effect"
                PreviewGesture.Crop -> "Pinch to crop · drag to reposition photo"
                PreviewGesture.DecorateDrag -> "Drag stickers, pet or text to move them"
                PreviewGesture.None -> null
            },
            maskHolder = holder, brushSize = editor.brushSize, eraser = editor.eraser,
            selectedSticker = editor.selectedSticker,
            testWiggleTrigger = editor.testTrigger,
            onTapCanvas = if (gesture == PreviewGesture.None) ({
                context.startActivity(Intent(context, LockActivity::class.java)
                    .putExtra(LockActivity.EXTRA_PREVIEW, true))
            }) else null,
        )
                // 2) Slim top bar over the canvas: logo + area + add-photo.
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding()
                        .background(Brush.verticalGradient(listOf(
                            Color.Black.copy(alpha = 0.42f), Color.Transparent)))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LogoMark(Modifier.size(38.dp))
                    Spacer(Modifier.size(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (tab == Tab.Home) "Lumina" else tab.label,
                            fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = Color.White,
                            letterSpacing = (-0.3).sp)
                        Text(when (tab) {
                            Tab.Home -> "Liquid-glass lock clock"
                            Tab.Wallpaper -> "Photo, flip cards or video"
                            Tab.Effects -> "Shake the phone to feel it"
                            Tab.Decorate -> "Filters, stickers, pet, words"
                            Tab.Clock -> "Glass · motion · permissions"
                        }, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = Color.White.copy(alpha = 0.82f))
                    }
                    AddPhotoButton(settings, { update(it) })
                }
                // 3) Bottom sheet of controls + slim toolbar (video pattern).
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    // v1.4.1: proportion-based — peek 25% / expanded 55% of the
                    // real screen height, so the clock is never clipped and the
                    // canvas stays dominant on tall phones.
                    val sheetH by androidx.compose.animation.core.animateDpAsState(
                        SheetLayout.height(screenH, sheetExpanded),
                        spring(dampingRatio = 0.85f, stiffness = 300f), label = "sheet")
                    Column(
                        Modifier.fillMaxWidth().height(sheetH)
                            .semantics { contentDescription = "Controls sheet" }
                            .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                            .background(Brush.verticalGradient(listOf(
                                Color(0xFF171B42).copy(alpha = 0.97f),
                                Color(0xFF0B0E26).copy(alpha = 0.97f))))
                            .border(1.dp, Brush.linearGradient(listOf(
                                Color.White.copy(alpha = 0.28f),
                                Accent2.copy(alpha = 0.22f))),
                                RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)),
                    ) {
                        var handleDrag by remember { mutableStateOf(0f) }
                        Box(Modifier.fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = { handleDrag = 0f },
                                    onVerticalDrag = { _, dy -> handleDrag += dy },
                                    onDragEnd = {
                                        if (handleDrag < -36f) sheetExpanded = true
                                        else if (handleDrag > 36f) sheetExpanded = false
                                    },
                                )
                            }
                            .pressScale { sheetExpanded = !sheetExpanded }
                            .semantics { contentDescription =
                                if (sheetExpanded) "Collapse controls" else "Expand controls" }
                            .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.size(width = 46.dp, height = 5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.38f)))
                        }
                        AnimatedContent(
                            targetState = tab, label = "sheet",
                            transitionSpec = {
                                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 320f)) { dir * it / 5 } + fadeIn())
                                    .togetherWith(slideOutHorizontally(
                                        spring(dampingRatio = 0.85f, stiffness = 320f)) { -dir * it / 5 } + fadeOut())
                            },
                        ) { current ->
                            Column(
                                Modifier.fillMaxSize()
                                    .verticalScroll(scrollStates.getValue(current))
                                    .padding(horizontal = 18.dp)
                                    .padding(top = 6.dp, bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                when (current) {
                                    Tab.Home -> HomeTab(settings, { update(it) },
                                        onGoTo = { goTo(it) },
                                        scrollState = scrollStates.getValue(Tab.Home))
                                    Tab.Wallpaper -> WallpaperTab(settings, { update(it) },
                                        scrollState = scrollStates.getValue(Tab.Wallpaper),
                                        editor = editor)
                                    Tab.Effects -> EffectsTab(settings, { update(it) },
                                        scrollState = scrollStates.getValue(Tab.Effects),
                                        editor = editor)
                                    Tab.Decorate -> DecorateTab(settings, { update(it) },
                                        scrollState = scrollStates.getValue(Tab.Decorate),
                                        editor = editor)
                                    Tab.Clock -> ClockTab(settings, { update(it) }, resumeTick,
                                        scrollState = scrollStates.getValue(Tab.Clock),
                                        onResetAll = {
                                            val keepEnabled = settings.enabled
                                            update(LuminaSettings(enabled = keepEnabled,
                                                mediaRev = settings.mediaRev))
                                            Toast.makeText(context, "Everything reset to defaults",
                                                Toast.LENGTH_SHORT).show()
                                        })
                                }
                            }
                        }
                    }
                    BottomNav(tab) { goTo(it) }
                }
            }
        }
        if (!splashDone) SplashOverlay { splashDone = true }
      }
    }
}

/* ---------------- shared pieces ---------------- */

@Composable
fun LivePreview(settings: LuminaSettings, modifier: Modifier = Modifier, replayKey: Any? = null) {
    val context = LocalContext.current
    val wallpaper = remember(settings.wallpaperId, settings.mediaRev) { WallpaperStore.bitmap(context, settings) }
    val blurred = remember(settings.wallpaperId, settings.mediaRev, settings.blur) { WallpaperStore.blurred(context, settings) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { now = LocalDateTime.now(); delay(ClockFormat.msToNextMinute(now)) }
    }
    val mask = remember(settings.wallpaperId, settings.mediaRev, settings.effectArea, settings.depthEnabled) {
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
                parallaxX = if (settings.tiltEnabled) -tilt.tiltX * 18f else 0f, rev = settings.mediaRev)
        }
        GlassClock(
            settings = settings.copy(clockY = 0.045f),
            wallpaper = effectiveWallpaper, blurred = blurred,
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
internal fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth()
        .padding(horizontal = 2.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 12.sp, color = Muted, lineHeight = 16.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = LuminaDesign.VioletDeep,
                checkedThumbColor = Color.White, checkedBorderColor = Accent2,
                uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                uncheckedThumbColor = Color(0xFFC9CCE4),
                uncheckedBorderColor = Color.White.copy(alpha = 0.25f)),
            modifier = Modifier.semantics { contentDescription = title })
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun SettingSlider(title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Box(Modifier.clip(CircleShape).background(Accent.copy(alpha = 0.20f))
                .border(1.dp, Accent.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text(valueLabel, fontSize = 13.sp, color = Color(0xFFA5F3FC),
                    fontWeight = FontWeight.Bold)
            }
        }
        Slider(value = value, onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White,
                activeTrackColor = LuminaDesign.VioletDeep,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)),
            thumb = {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White)
                    .border(3.dp, LuminaDesign.VioletDeep, CircleShape))
            },
            track = { state ->
                val frac = ((state.value - range.start) /
                    (range.endInclusive - range.start)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))) {
                    Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(CircleShape)
                        .background(LuminaDesign.AccentGradient))
                }
            },
            modifier = Modifier.height(40.dp)
                .semantics { contentDescription = title })
    }
}


/**
 * "Add / change photo" — present on EVERY tab (Shahriar's order).
 * Same picker flow everywhere; applies only the wallpaper photo and
 * leaves every other setting exactly as it was. Cancelling changes nothing.
 */
@Composable
internal fun AddPhotoButton(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) {
            // Cancelled: whatever wallpaper/settings were there stay as-is.
            update(PhotoApply.cancelled(settings))
        } else if (WallpaperStore.saveCustom(context, uri)) {
            val wasOtherSource = settings.wallpaperSource != 0
            update(PhotoApply.applied(settings))
            Toast.makeText(context,
                if (wasOtherSource)
                    "Photo wallpaper on — your Flip Cards / video stay saved in the Wallpaper tab"
                    else "Wallpaper photo updated",
                Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Could not read that photo — try another",
                Toast.LENGTH_LONG).show()
        }
    }
    Row(modifier.height(42.dp).clip(CircleShape)
        .background(Brush.linearGradient(listOf(
            Color(0xFF1E1B4B).copy(alpha = 0.82f), Color(0xFF083344).copy(alpha = 0.82f))))
        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
        .pressScale {
            picker.launch(PickVisualMediaRequest(
                ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        .semantics { contentDescription = "Add or change photo" }
        .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_image), null, tint = Color.White,
            modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(7.dp))
        Text("Add photo", fontSize = 13.sp, maxLines = 1,
            fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

/**
 * Set-as-wallpaper card (Home + Wallpaper areas): puts the effects ON the
 * real wallpaper via the live-wallpaper service. Status is read live from
 * WallpaperManager and refreshed on resume (returning from the picker).
 */
@Composable
internal fun SetWallpaperCard(settings: LuminaSettings) {
    val context = LocalContext.current
    var isCurrent by remember { mutableStateOf(isLuminaCurrentWallpaper(context)) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME)
                isCurrent = isLuminaCurrentWallpaper(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Panel2, Panel)))
        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(24.dp))
        .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Live wallpaper", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = Color.White)
                Text(if (isCurrent)
                    "Lumina is your wallpaper now — effects and clock are live on it. " +
                        "Change anything here and the wallpaper updates by itself."
                    else "Put your photo, effect and glass clock ON your real wallpaper — " +
                        "not just in this preview.",
                    fontSize = 13.sp, color = Muted, lineHeight = 18.sp)
            }
            if (isCurrent) {
                Text("Active", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.clip(CircleShape)
                        .background(Color(0xFF15803D))
                        .padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        GradientButton(if (isCurrent) "Set again / change home or lock" else "Set as wallpaper",
            modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "Set as wallpaper" }) {
            runCatching { context.startActivity(setAsWallpaperIntent(context)) }
                .onFailure {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                    }.onFailure {
                        Toast.makeText(context,
                            "Your phone did not open the wallpaper picker — " +
                                "long-press the home screen and choose Lumina under Live wallpapers.",
                            Toast.LENGTH_LONG).show()
                    }
                }
        }
        Text("Android asks whether to use it on the Home screen, Lock screen, or both — " +
            "pick there. Some phones (OriginOS) may word it differently." +
            if (settings.wallpaperSource == 2)
                " Video shows its poster frame on the wallpaper with effects and clock; " +
                    "the moving video plays on the lock overlay."
            else "",
            fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
    }
}

/* ---------------- Home tab ---------------- */

@Composable
internal fun HomeTab(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    onGoTo: (Tab) -> Unit,
    scrollState: ScrollState,
) {
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(context,
            "Notifications are off — the lock clock may not appear. You can allow it in the Clock tab.",
            Toast.LENGTH_LONG).show()
    }
    fun preview(simulation: Boolean) {
        context.startActivity(Intent(context, LockActivity::class.java)
            .putExtra(if (simulation) LockActivity.EXTRA_SIMULATION else LockActivity.EXTRA_PREVIEW, true))
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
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
            GradientButton("Preview — shake your device",
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(painterResource(R.drawable.ic_expand), null, tint = Color.White,
                    modifier = Modifier.size(22.dp)) }) { preview(true) }
            SetWallpaperCard(settings)
            Text("Your setup — tap to change", fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, color = Muted)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryChip("Wallpaper", when (settings.wallpaperSource) {
                    1 -> "Flip Cards ×${settings.flipCount}"
                    2 -> "Video"
                    else -> if (settings.wallpaperId == "custom") "My photo"
                        else BUILTIN_WALLPAPERS.firstOrNull { it.id == settings.wallpaperId }?.name ?: "Built-in"
                }) { onGoTo(Tab.Wallpaper) }
                SummaryChip("Effect", LuminaSettings.EFFECT_NAMES[settings.dynamicEffect]) { onGoTo(Tab.Effects) }
                SummaryChip("Filter", LuminaSettings.FILTER_NAMES[settings.filterIndex]) { onGoTo(Tab.Decorate) }
                SummaryChip("Clock", if (settings.hour24) "24-hour" else "12-hour") { onGoTo(Tab.Clock) }
            }
            Text("Swipe from either screen edge to go back. Everything saves instantly — no Apply button.",
                fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun SummaryChip(label: String, value: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(20.dp))
        .background(Brush.linearGradient(listOf(Panel2, Panel)))
        .border(1.dp, LuminaDesign.Hairline, RoundedCornerShape(20.dp))
        .pressScale { onClick() }
        .semantics { contentDescription = "Setup $label $value" }
        .padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, fontSize = 11.sp, color = Muted, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(value, fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

/* ---------------- Wallpaper tab ----------------
 * ① Source ② Choose ③ Frame */

@Composable
internal fun WallpaperTab(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    scrollState: ScrollState,
    editor: EditorState = remember { EditorState() },
) {
    val context = LocalContext.current
    var flipRefresh by remember { mutableIntStateOf(0) }
    val flipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        if (uris.isNotEmpty()) {
            val count = WallpaperStore.addFlipPhotos(context, uris)
            flipRefresh++
            update(settings.copy(wallpaperSource = 1, flipCount = count,
                mediaRev = settings.mediaRev + 1))
            Toast.makeText(context, "Flip Cards: $count photo(s) saved", Toast.LENGTH_SHORT).show()
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            if (WallpaperStore.saveVideo(context, uri)) {
                update(settings.copy(wallpaperSource = 2, wallpaperId = "custom",
                    mediaRev = settings.mediaRev + 1))
                Toast.makeText(context, "Video wallpaper saved", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context, "Could not read that video — try another", Toast.LENGTH_LONG).show()
        }
    }
    // Source segment: Photo / Flip Cards / Video / Built-in.
    // Built-in is source 0 with a built-in id; Photo is source 0 with "custom".
    val sourceIndex = when {
        settings.wallpaperSource == 1 -> 1
        settings.wallpaperSource == 2 -> 2
        settings.wallpaperId == "custom" -> 0
        else -> 3
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionCard(1, "Source", "Where your wallpaper comes from") {
                SegmentedRow(listOf("Photo", "Flip Cards", "Video", "Built-in"),
                    sourceIndex, "Wallpaper source") { i ->
                    when (i) {
                        0 -> update(settings.copy(wallpaperSource = 0, wallpaperId = "custom"))
                        1 -> update(settings.copy(wallpaperSource = 1))
                        2 -> update(settings.copy(wallpaperSource = 2))
                        else -> update(settings.copy(wallpaperSource = 0,
                            wallpaperId = if (settings.wallpaperId == "custom") "aurora"
                                else settings.wallpaperId))
                    }
                }
            }
        SetWallpaperCard(settings)
        SectionCard(2, "Choose", when (sourceIndex) {
                0 -> "Your own photo, saved inside Lumina"
                1 -> "2–4 photos — tilt the phone to flip between them"
                2 -> "Your own video, muted and looping"
                else -> "Original art generated in the app"
            }) {
                when (sourceIndex) {
                    0 -> {
                        Text("Use the Add photo button at the top — " +
                            "it is on every tab, and changing the photo never resets " +
                            "your effects or clock settings.",
                            fontSize = 13.sp, color = Muted, lineHeight = 19.sp)
                        Text(if (settings.wallpaperId == "custom")
                            "Using your photo (copied inside Lumina, so it stays even if the original moves)."
                            else "No photo chosen yet — pick one and it becomes your wallpaper instantly.",
                            fontSize = 13.sp, color = if (settings.wallpaperId == "custom") Accent2 else Muted,
                            lineHeight = 19.sp)
                    }
                    1 -> {
                        val count = remember(flipRefresh, settings.flipCount) {
                            WallpaperStore.flipCount(context) }
                        if (count == 0) {
                            Text("No flip photos yet. Add at least 2 of your own photos.",
                                fontSize = 13.sp, color = Accent2)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                (0 until count).forEach { i ->
                                    val bmp = remember(i, flipRefresh) {
                                        WallpaperStore.flipBitmap(context, i) }
                                    Column(Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.fillMaxWidth().aspectRatio(0.62f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(1.dp, Color.White.copy(alpha = 0.18f),
                                                RoundedCornerShape(14.dp))) {
                                            if (bmp != null) Image(bmp.asImageBitmap(),
                                                "Flip photo ${i + 1}", contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize())
                                        }
                                        Row {
                                            Text("‹", fontSize = 20.sp, color = Color.White,
                                                modifier = Modifier.size(48.dp)
                                                    .clickable {
                                                        WallpaperStore.moveFlipPhoto(context, i, -1)
                                                        flipRefresh++
                                                        update(settings.copy(
                                                            mediaRev = settings.mediaRev + 1))
                                                    }
                                                    .semantics {
                                                        contentDescription = "Move flip photo ${i + 1} left" }
                                                    .padding(12.dp))
                                            Text("✕", fontSize = 15.sp, color = Color(0xFFFDA4AF),
                                                modifier = Modifier.size(48.dp)
                                                    .clickable {
                                                        val n = WallpaperStore.removeFlipPhoto(context, i)
                                                        flipRefresh++
                                                        update(settings.copy(flipCount = n, mediaRev = settings.mediaRev + 1))
                                                    }
                                                    .semantics {
                                                        contentDescription = "Remove flip photo ${i + 1}" }
                                                    .padding(14.dp))
                                            Text("›", fontSize = 20.sp, color = Color.White,
                                                modifier = Modifier.size(48.dp)
                                                    .clickable {
                                                        WallpaperStore.moveFlipPhoto(context, i, 1)
                                                        flipRefresh++
                                                        update(settings.copy(
                                                            mediaRev = settings.mediaRev + 1))
                                                    }
                                                    .semantics {
                                                        contentDescription = "Move flip photo ${i + 1} right" }
                                                    .padding(12.dp))
                                        }
                                    }
                                }
                            }
                        }
                        Button(onClick = {
                            flipPicker.launch(PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                            Text(if (count == 0) "Add flip photos" else "Add more photos (max 4)",
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("Flip transition", fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, color = Color.White)
                        SegmentedRow(LuminaSettings.FLIP_NAMES, settings.flipTransition,
                            "Flip transition") { update(settings.copy(flipTransition = it)) }
                    }
                    2 -> {
                        Text("Video wallpaper plays muted and looping on the lock screen, with the " +
                            "glass clock and tilt parallax over it. It uses more battery than a " +
                            "photo while the screen is on. Jelly mesh effects (Wiggle) cannot " +
                            "deform a video, so they pause in Video mode; Glint and Glowing " +
                            "still work over it.",
                            fontSize = 13.sp, color = Muted, lineHeight = 19.sp)
                        if (WallpaperStore.hasVideo(context)) {
                            Text("A video is saved and ready.", fontSize = 13.sp, color = Accent2)
                        }
                        Button(onClick = {
                            videoPicker.launch(PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }, modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                            Text("Choose my video", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth().height(480.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            userScrollEnabled = false,
                        ) {
                            items(BUILTIN_WALLPAPERS) { wp ->
                                val thumb = remember(wp.id) { WallpaperStore.generate(wp, 240, 420) }
                                val selected = settings.wallpaperId == wp.id
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.fillMaxWidth().aspectRatio(0.57f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(if (selected) 2.5.dp else 1.dp,
                                            if (selected) Accent2 else Color.White.copy(alpha = 0.14f),
                                            RoundedCornerShape(18.dp))
                                        .clickable {
                                            update(settings.copy(wallpaperId = wp.id, wallpaperSource = 0))
                                        }
                                        .semantics { contentDescription = wp.name }) {
                                        Image(thumb.asImageBitmap(), contentDescription = wp.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize())
                                        if (selected) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)
                                            .size(24.dp).clip(CircleShape).background(Accent2),
                                            contentAlignment = Alignment.Center) {
                                            Icon(painterResource(R.drawable.ic_check), null,
                                                tint = Color.Black, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(5.dp))
                                    Text(wp.name, fontSize = 11.sp,
                                        color = if (selected) Color.White else Muted)
                                }
                            }
                        }
                    }
                }
            }
        SectionCard(3, "Frame", "Zoom, dim and crop — the clock stays centred by design") {
                SettingSlider("Wallpaper zoom", "%.2f×".format(settings.zoom), settings.zoom, 1f..2f) {
                    update(settings.copy(zoom = it))
                }
                SettingSlider("Wallpaper dim", "${(settings.dim * 100).toInt()}%", settings.dim, 0f..0.7f) {
                    update(settings.copy(dim = it))
                }
                GradientButton(
                    if (editor.cropMode) "Pinch crop on — tap to stop" else "Pinch crop",
                    modifier = Modifier.fillMaxWidth()) {
                    editor.cropMode = !editor.cropMode
                }
                Text(if (editor.cropMode)
                    "Pinch the canvas to crop, drag to reposition the photo."
                    else "The clock sits fixed in its designed position — only the photo moves.",
                    fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
                OutlinedButton(onClick = {
                    update(settings.copy(wallpaperOffsetX = 0f, wallpaperOffsetY = 0f, zoom = 1f))
                }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                    Text("Reset crop", color = Color.White)
                }
            }
    }
}

/* ---------------- Clock tab ----------------
 * ① Clock ② Glass ③ Animation ④ Permissions & how it works */

@Composable
internal fun ClockTab(
    settings: LuminaSettings,
    update: (LuminaSettings) -> Unit,
    resumeTick: Int,
    scrollState: ScrollState,
    onResetAll: () -> Unit,
) {
    var confirmReset by remember { mutableStateOf(false) }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = Panel, titleContentColor = Color.White, textContentColor = Muted,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Reset everything?") },
            text = { Text("Wallpaper, effects, stickers, pet, text and clock settings return " +
                "to defaults. Your saved photos and video stay in the app.") },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; onResetAll() }) {
                    Text("Reset all", color = Color(0xFFFDA4AF))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Keep my setup") }
            },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionCard(1, "Clock", "Size, format and date") {
                SettingSlider("Clock size", "${(settings.clockSize * 100).toInt()}%",
                    settings.clockSize, 0.7f..1.12f) { update(settings.copy(clockSize = it)) }
                Text("Time format", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                SegmentedRow(listOf("24-hour · 0216", "12-hour · 0216 AM"),
                    if (settings.hour24) 0 else 1, "Time format") {
                    update(settings.copy(hour24 = it == 0))
                }
                SettingSwitch("Show date", "Date above the glass clock", settings.showDate) {
                    update(settings.copy(showDate = it))
                }
                Text("The clock sits fixed and centred in its designed position.",
                    fontSize = 12.sp, color = Muted)
            }
        SectionCard(2, "Glass", "How the liquid-glass digits look") {
                SettingSlider("Glass opacity", "${(settings.glassOpacity * 100).toInt()}%",
                    settings.glassOpacity, 0.1f..0.9f) { update(settings.copy(glassOpacity = it)) }
                SettingSlider("Glass brightness", "${(settings.glassBrightness * 100).toInt()}%",
                    settings.glassBrightness, 0f..1f) { update(settings.copy(glassBrightness = it)) }
                SettingSlider("Frosted blur", "${(settings.blur * 100).toInt()}%",
                    settings.blur, 0f..1f) { update(settings.copy(blur = it)) }
                SettingSlider("Refraction", "${(settings.refraction * 100).toInt()}%",
                    settings.refraction, 0f..1f) { update(settings.copy(refraction = it)) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel2)
                    .padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Glass tint — ${LuminaSettings.TINT_NAMES[settings.tintIndex]}",
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        LuminaSettings.TINTS.forEachIndexed { index, argb ->
                            val selected = settings.tintIndex == index
                            Box(Modifier.size(48.dp).clip(CircleShape)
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
            }
        SectionCard(3, "Animation", "Motion, AOD intro and tilt") {
                SettingSlider("Animation speed", "%.1f×".format(settings.animSpeed),
                    settings.animSpeed, 0.6f..1.6f) { update(settings.copy(animSpeed = it)) }
                SettingSwitch("AOD intro",
                    "Black screen, small clock, then the spring expansion", settings.aodIntro) {
                    update(settings.copy(aodIntro = it))
                }
                Text("AOD style", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                SegmentedRow(LuminaSettings.AOD_NAMES, settings.aodStyle, "AOD style") {
                    update(settings.copy(aodStyle = it))
                }
                SettingSwitch("Light sweep", "A shine travels across the glass digits",
                    settings.lightSweep) { update(settings.copy(lightSweep = it)) }
                SettingSwitch("Phone & camera shortcuts", "Corner buttons on the lock clock",
                    settings.shortcuts) { update(settings.copy(shortcuts = it)) }
                SettingSwitch("Tilt & shake effect",
                    "Shake wobbles the Wiggle jelly; tilt bends it and moves parallax, refraction and light",
                    settings.tiltEnabled) { update(settings.copy(tiltEnabled = it)) }
                SettingSlider("Tilt sensitivity", "%.1f×".format(settings.tiltSensitivity),
                    settings.tiltSensitivity, 0.3f..2f) { update(settings.copy(tiltSensitivity = it)) }
            }
        SectionCard(4, "Permissions & how it works", "Real status, real buttons — nothing hidden") {
                PermissionsContent(resumeTick)
            }
            OutlinedButton(onClick = { confirmReset = true },
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Reset all settings", color = Color(0xFFFDA4AF), fontSize = 15.sp)
            }
    }
}

@Composable
internal fun PermissionsContent(resumeTick: Int) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(resumeTick) { refresh++ }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { refresh++ }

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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel2).padding(18.dp)) {
            Text("How it works — honestly", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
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

@Composable
private fun PermissionRow(title: String, body: String, granted: Boolean, onRequest: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel2).padding(18.dp)) {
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
