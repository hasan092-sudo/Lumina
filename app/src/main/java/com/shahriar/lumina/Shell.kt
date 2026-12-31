package com.shahriar.lumina

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * v2.4 — Shahriar's final scope: "Khali ami pic select korbo ar oikhane
 * wiggle effect bosabo ar kisu na." Select a picture, put the Wiggle
 * effect where he wants (brush-painted area), Apply sets the live
 * wallpaper (clean picture + Wiggle, phone's own clock). Nothing else
 * in the interface.
 */
enum class EditorPanel { Combinations, Wallpapers, Decoration, Depth, Clock, Widgets, Shortcuts, Aod, Decorate }

@Composable
fun LuminaShell(resumeTick: Int = 0, startInEditor: Boolean = false,
                startPanel: EditorPanel? = null, startPage: Int = 0,
                safeMode: Boolean = false) {
    val context = LocalContext.current
    // Self-heal poisoned saved picture/mask before anything loads it.
    // Safe mode (previous run crashed): defaults only, saved media and
    // settings are not loaded at all, so launch cannot die the same way.
    val store = remember {
        if (!safeMode) runCatching { WallpaperStore.selfHeal(context) }
        SettingsStore(context)
    }
    var settings by remember {
        mutableStateOf(
            (if (safeMode) LuminaSettings() else store.load()).wiggleOnly())
    }
    // First screen composed = healthy launch; clear the breadcrumb.
    LaunchedEffect(Unit) { CrashGuard.markLaunchOk(context) }
    var applied by remember { mutableStateOf(settings) }
    // NOT saveable: after recents-kill/process death the app always
    // starts clean on Select picture. Restoring straight into the
    // editor forced a cold huge-bitmap+mask load during first
    // composition (with the wallpaper engine decoding in the same
    // process) and the app died on re-entry. Rotation is handled by
    // configChanges, so nothing is lost there.
    var inEditor by remember { mutableStateOf(startInEditor) }
    var brushScreen by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) } // 0 Effect area, 1 Dynamic effects
    val editor = remember { EditorState() }
    val holder = rememberMaskHolder(settings.wallpaperId, settings.mediaRev)
    var splashDone by remember { mutableStateOf(false) }

    // Returning from background / process death: reload persisted
    // settings (an import saved while backgrounded must show up),
    // unless he is mid-edit with unapplied changes.
    LaunchedEffect(resumeTick) {
        if (resumeTick > 0 && !inEditor && !safeMode) {
            // Only adopt persisted settings when the picture actually
            // changed while backgrounded; reloading + recomposing on
            // every resume/lock cycle piled work onto re-entry.
            val fresh = store.load().wiggleOnly()
            if (fresh.mediaRev != settings.mediaRev ||
                fresh.wallpaperId != settings.wallpaperId) {
                settings = fresh; applied = fresh
            }
        }
    }

    fun update(next: LuminaSettings) { settings = next.wiggleOnly() }
    fun cancel() { settings = applied; brushScreen = false; editor.brushing = false; inEditor = false }
    fun apply() {
        val next = settings.wiggleOnly().copy(enabled = true)
        applied = next; settings = next; store.save(next, sync = true)
        // Picture+Wiggle scope: phone's own clock runs, no trigger service.
        runCatching { TriggerControl.stop(context) }
        brushScreen = false; editor.brushing = false; inEditor = false
        // Launch after the editor-exit transition settles, with no window
        // animation: the system Apply sheet showed ghost/duplicated rows
        // over our still-animating editor.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        runCatching { context.startActivity(setAsWallpaperIntent(context)
            .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
            .onFailure {
                runCatching { context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
                    .onFailure { Toast.makeText(context,
                        "Long-press the home screen and choose Lumina under Live wallpapers.",
                        Toast.LENGTH_LONG).show() }
            }
        }, 380)
    }
    BackHandler(enabled = inEditor) {
        if (brushScreen) { brushScreen = false; editor.brushing = false } else cancel()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AnimatedContent(targetState = inEditor, label = "shell",
            transitionSpec = {
                (fadeIn(spring(stiffness = 260f)) +
                    scaleIn(spring(stiffness = 260f), initialScale = 0.96f))
                    .togetherWith(fadeOut(spring(stiffness = 320f)))
            }) { editorOpen ->
            if (!editorOpen) {
                PickPicture(settings) { next ->
                    // Import is already persisted: Cancel must not revert
                    // to a previous picture that no longer exists on disk.
                    update(next); applied = next.wiggleOnly()
                    tab = 0; inEditor = true
                }
            } else {
                WiggleEditor(settings, ::update, editor, holder, tab,
                    onTab = { tab = it },
                    brushScreen = brushScreen,
                    onBrush = { brushScreen = it; editor.brushing = it },
                    onCancel = ::cancel, onApply = ::apply)
            }
        }
        if (!splashDone) SplashOverlay { splashDone = true }
    }
}

/** Clean picture + Wiggle only, whatever legacy settings were saved. */
private fun LuminaSettings.wiggleOnly() = copy(
    dynamicEffect = LuminaSettings.EFFECT_WIGGLE, wallpaperSource = 0,
    lockClock = false, wallpaperClock = false, wallpaperWidgets = false,
    wallpaperShortcuts = false, wallpaperNowBar = false,
    widgets = "", nowBar = false, shortcuts = false,
    stickerData = "", petEnabled = false, customText = "",
    filterIndex = 0, frameShape = 0, ambientWeather = 0, variation = 0,
    // Picture exactly as given: no legacy dim/zoom/crop darkening it.
    dim = 0f, // zoom/offsets kept: his pinch crop of the cover-fit picture
    depthEnabled = effectArea == 2,
).coerced()

/* ---------------- Select picture ---------------- */

@Composable
private fun PickPicture(settings: LuminaSettings, onPick: (LuminaSettings) -> Unit) {
    val context = LocalContext.current
    var importing by remember { mutableStateOf(false) }
    // Fresh entry (incl. after background/process death) always starts
    // un-blocked: a stuck "importing" refused every later picture.
    LaunchedEffect(Unit) { importing = false }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) importing = false
        else if (!importing) {
            // Import OFF the main thread: a big picture decoded/copied
            // on the UI thread froze and crashed the app. Use the
            // application context + persist immediately, so background
            // reclaim / process death cannot lose the import or leave
            // the callback writing into a dead composition.
            importing = true
            val appContext = context.applicationContext
            Thread {
              try {
                val ok = WallpaperStore.saveCustom(appContext, uri)
                val next = if (ok) {
                    val store = SettingsStore(appContext)
                    PhotoApply.applied(store.load()).also {
                        store.save(it, sync = true)
                        // Warm the display cache off-thread so tapping
                        // into the editor never decodes huge on UI thread.
                        runCatching { WallpaperStore.bitmap(appContext, it) }
                        runCatching { WallpaperStore.blurred(appContext, it) }
                    }
                } else null
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    importing = false
                    if (next != null) onPick(next)
                    else Toast.makeText(appContext,
                        "Could not load that picture. Try another one.",
                        Toast.LENGTH_LONG).show()
                }
              } catch (t: Throwable) {
                // A dead import thread must never leave importing stuck
                // true, silently refusing every later picture.
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    importing = false
                    Toast.makeText(appContext,
                        "Could not load that picture. Try another one.",
                        Toast.LENGTH_LONG).show()
                }
              }
            }.start()
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(Modifier.size(46.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Select picture", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, maxLines = 1, softWrap = false)
                Text("Wiggle effect on your picture", fontSize = 12.5.sp, color = Muted,
                    maxLines = 1, softWrap = false)
            }
        }
        Spacer(Modifier.height(18.dp))
        // Own photo — the main path.
        Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp))
            .background(LuminaDesign.AccentGradient)
            .pressScale {
                if (!importing) runCatching {
                    photoPicker.launch(PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly))
                }.onFailure {
                    Toast.makeText(context,
                        "Your phone did not open the picture picker.",
                        Toast.LENGTH_LONG).show()
                }
            }
            .semantics { contentDescription = "Your photo" }
            .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (importing) {
                androidx.compose.material3.CircularProgressIndicator(
                    color = Color.White, modifier = Modifier.size(26.dp))
            } else {
                Icon(painterResource(R.drawable.ic_image), null, tint = Color.White,
                    modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(if (importing) "Loading picture…" else "Your photo",
                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.height(16.dp))
        BUILTIN_WALLPAPERS.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { wp ->
                    // Thumbnails generate OFF the main thread: six
                    // procedural bitmaps synchronously in first
                    // composition made cold launch heavy exactly when
                    // the wallpaper engine was also decoding.
                    var bmp by remember(wp.id) {
                        mutableStateOf(GalleryCards.peek(wp.id))
                    }
                    LaunchedEffect(wp.id) {
                        if (bmp == null) bmp = kotlinx.coroutines.withContext(
                            kotlinx.coroutines.Dispatchers.Default) {
                            GalleryCards.bitmap(context, wp.id)
                        }
                    }
                    Box(Modifier.weight(1f).aspectRatio(0.52f)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .pressScale {
                            onPick(settings.copy(wallpaperId = wp.id, wallpaperSource = 0, effectArea = 1))
                        }
                        .semantics { contentDescription = "Picture ${wp.name}" }) {
                        bmp?.let {
                            Image(it.asImageBitmap(), wp.name, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize())
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}

/* ---------------- Wiggle editor ---------------- */

@Composable
private fun WiggleEditor(
    settings: LuminaSettings, update: (LuminaSettings) -> Unit,
    editor: EditorState, holder: MaskHolder, tab: Int, onTab: (Int) -> Unit,
    brushScreen: Boolean, onBrush: (Boolean) -> Unit,
    onCancel: () -> Unit, onApply: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val screenH = maxHeight
        // Inset rounded card on black, neighbouring cards peeking (video).
        Box(Modifier.align(Alignment.CenterStart).padding(top = 40.dp)
            .size(width = 24.dp, height = screenH * 0.52f)
            .clip(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3B2F4A), Color(0xFF14141F)))))
        Box(Modifier.align(Alignment.CenterEnd).padding(top = 40.dp)
            .size(width = 24.dp, height = screenH * 0.52f)
            .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3B2F4A), Color(0xFF14141F)))))
        // Clean picture card: no clock/date/widgets/shortcuts, ever.
        Box(Modifier.fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, top = 92.dp,
                bottom = if (brushScreen) 168.dp else 316.dp)
            .clip(RoundedCornerShape(32.dp))) {
            CanvasPreview(settings, update,
                gesture = if (brushScreen) PreviewGesture.Brush else PreviewGesture.None,
                maskHolder = holder, brushSize = editor.brushSize, eraser = editor.eraser,
                testWiggleTrigger = editor.testTrigger,
                onTapCanvas = if (brushScreen) null else ({ editor.testTrigger++ }),
                infoOverride = SceneInfo(showChrome = false, showClock = false,
                    showWidgets = false, showNowBar = false, showShortcuts = false))
        }

        // Top bar: Cancel · Apply — always fully visible, nothing cut.
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            if (brushScreen) {
                PillButton("Cancel", "Cancel brush") { onBrush(false) }
                Text("Brush", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White, maxLines = 1)
                PillButton("Done", "Done brush", blue = true) { onBrush(false) }
            } else {
                PillButton("Cancel", "Cancel editing") { onCancel() }
                Text("Wiggle", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White, maxLines = 1)
                PillButton("Apply", "Apply wallpaper", blue = true) { onApply() }
            }
        }

        if (brushScreen) {
            // Brush controls: one slider + eraser, fully visible.
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xE61C1C28))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingSlider("Brush size", "${(editor.brushSize * 100).toInt()}%",
                    editor.brushSize, 0f..1f, waveEnds = true) { editor.brushSize = it }
                // Clear Brush | Eraser switch: selected side is obvious,
                // switching mid-session keeps the mask and applies at once.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF12121C)).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(false to "Brush", true to "Eraser").forEach { (isEraser, label) ->
                        val selected = editor.eraser == isEraser
                        Box(Modifier.weight(1f).height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) {
                                if (isEraser) Color(0xFFFF5252) else Color(0xFF2F6BFF)
                            } else Color.Transparent)
                            .pressScale { editor.eraser = isEraser }
                            .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Muted)
                        }
                    }
                }
            }
        } else {
            // Decoration panel (video): tabs + one tile row + one slider.
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .navigationBarsPadding().padding(horizontal = 10.dp, vertical = 10.dp)
                .height(296.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(
                    Color(0xE62A2A38), Color(0xE9161622))))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(26.dp))
                .semantics { contentDescription = "Panel Decoration" }
                .padding(horizontal = 16.dp, vertical = 8.dp)) {
                Box(Modifier.fillMaxWidth().height(40.dp)) {
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)
                        .size(width = 44.dp, height = 4.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f)))
                    Text("Decoration", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        color = Color.White, modifier = Modifier.align(Alignment.Center))
                }
                PanelTabs(listOf("Effect area", "Dynamic effects"), tab) { onTab(it) }
                AnimatedContent(targetState = tab, label = "panelTab",
                    transitionSpec = {
                        val dir = if (targetState >= initialState) 1 else -1
                        (slideInHorizontally(spring(dampingRatio = 0.88f, stiffness = 380f)) { dir * it / 3 } +
                            fadeIn(spring(stiffness = 380f)))
                            .togetherWith(slideOutHorizontally(
                                spring(dampingRatio = 0.9f, stiffness = 420f)) { -dir * it / 3 } +
                                fadeOut(spring(stiffness = 420f)))
                    }) { t ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (t == 0) {
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf("Custom" to 1, "Subject" to 2,
                                    "Background" to 3, "Full image" to 0).forEach { (label, area) ->
                                    AreaTile(label, settings.effectArea == area,
                                        Modifier.weight(1f)) {
                                        update(settings.copy(effectArea = area))
                                        if (area != 0) onBrush(true)
                                    }
                                }
                            }
                            SettingSlider("Refraction",
                                "${(settings.refraction * 100).toInt()}%",
                                settings.refraction, 0f..1f, waveEnds = true) {
                                update(settings.copy(refraction = it))
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AreaTile("Wiggle", true, Modifier.width(76.dp)) {
                                    editor.testTrigger++
                                }
                            }
                            SettingSlider("Wiggle strength",
                                "${(settings.wiggleStrength * 100).toInt()}%",
                                settings.wiggleStrength, 0f..1f) {
                                update(settings.copy(wiggleStrength = it))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AreaTile(label: String, selected: Boolean, modifier: Modifier,
                     onClick: () -> Unit) {
    Column(modifier.pressScale { onClick() }
        .semantics { contentDescription = "Effect area $label" },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(
                if (label == "Wiggle") listOf(Color(0xFF831843), Color(0xFFF472B6))
                else listOf(Color(0xFF1E3A8A), Color(0xFF0EA5E9))))
            .border(if (selected) 2.5.dp else 1.dp,
                if (selected) Accent2 else Color.White.copy(alpha = 0.15f),
                RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center) {
            if (label == "Wiggle") EffectTileArt(4, Modifier.fillMaxSize().padding(8.dp))
            else AreaTileArt(label, Modifier.fillMaxSize().padding(13.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) Color.White else Muted)
    }
}

/** Original tile icons (video arrangement): brush / person / background
 *  frame / full-image corners — drawn, no copied artwork, no letters. */
@Composable
private fun AreaTileArt(label: String, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val ink = Color.White
        val stroke = Stroke(width = w * 0.075f, cap = StrokeCap.Round)
        when (label) {
            "Custom" -> { // paint brush diagonal + droplet
                drawLine(ink, Offset(w * 0.30f, h * 0.78f), Offset(w * 0.66f, h * 0.34f), w * 0.13f, StrokeCap.Round)
                drawLine(ink, Offset(w * 0.66f, h * 0.34f), Offset(w * 0.80f, h * 0.16f), w * 0.075f, StrokeCap.Round)
                drawCircle(ink, w * 0.10f, Offset(w * 0.24f, h * 0.84f))
                drawCircle(ink.copy(alpha = 0.55f), w * 0.06f, Offset(w * 0.44f, h * 0.88f))
            }
            "Subject" -> { // person silhouette
                drawCircle(ink, w * 0.17f, Offset(w * 0.5f, h * 0.32f))
                val p = Path().apply {
                    moveTo(w * 0.18f, h * 0.88f)
                    cubicTo(w * 0.22f, h * 0.60f, w * 0.36f, h * 0.52f, w * 0.5f, h * 0.52f)
                    cubicTo(w * 0.64f, h * 0.52f, w * 0.78f, h * 0.60f, w * 0.82f, h * 0.88f)
                    close()
                }
                drawPath(p, ink)
            }
            "Background" -> { // framed landscape, dashed focus corners
                drawRoundRect(ink, Offset(w * 0.10f, h * 0.16f),
                    androidx.compose.ui.geometry.Size(w * 0.80f, h * 0.68f),
                    androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = stroke)
                drawCircle(ink, w * 0.09f, Offset(w * 0.70f, h * 0.36f))
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.80f); lineTo(w * 0.40f, h * 0.48f)
                    lineTo(w * 0.56f, h * 0.66f); lineTo(w * 0.68f, h * 0.54f)
                    lineTo(w * 0.86f, h * 0.80f); close()
                }
                drawPath(p, ink.copy(alpha = 0.85f))
            }
            else -> { // Full image: expand corners
                val a = w * 0.14f; val b = w * 0.86f; val len = w * 0.26f
                listOf(
                    Offset(a, a + len) to Offset(a, a), Offset(a, a) to Offset(a + len, a),
                    Offset(b - len, a) to Offset(b, a), Offset(b, a) to Offset(b, a + len),
                    Offset(b, b - len) to Offset(b, b), Offset(b, b) to Offset(b - len, b),
                    Offset(a + len, b) to Offset(a, b), Offset(a, b) to Offset(a, b - len),
                ).forEach { (p1, p2) -> drawLine(ink, p1, p2, w * 0.085f, StrokeCap.Round) }
                drawCircle(ink, w * 0.09f, Offset(w * 0.5f, h * 0.5f))
            }
        }
    }
}

@Composable
private fun PillButton(label: String, desc: String, blue: Boolean = false,
                       onClick: () -> Unit) {
    Box(Modifier.height(42.dp).clip(CircleShape)
        .background(if (blue) Color(0xFF2F6BFF) else Color(0xFF2A2A36))
        .pressScale { onClick() }
        .semantics { contentDescription = desc }
        .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center) {
        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
            color = Color.White, maxLines = 1, softWrap = false)
    }
}

/** Small generated card art for the picture picker (original, on-device). */
object GalleryCards {
    private val cache = HashMap<String, android.graphics.Bitmap>()
    fun peek(id: String): android.graphics.Bitmap? = synchronized(cache) { cache[id] }
    fun clear() = synchronized(cache) { cache.clear() }
    fun bitmap(context: android.content.Context, id: String): android.graphics.Bitmap =
        synchronized(cache) { cache.getOrPut(id) {
            runCatching {
                WallpaperStore.generate(
                    BUILTIN_WALLPAPERS.firstOrNull { it.id == id } ?: BUILTIN_WALLPAPERS[0],
                    208, 400)
            }.getOrElse {
                android.graphics.Bitmap.createBitmap(2, 2,
                    android.graphics.Bitmap.Config.ARGB_8888)
            }
        } }
}
