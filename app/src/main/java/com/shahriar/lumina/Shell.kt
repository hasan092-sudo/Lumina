package com.shahriar.lumina

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/**
 * v2.0 shell — exactly Shahriar's video arrangement, nothing self-added:
 * "More themes" gallery (circular categories + section card rows) →
 * full-screen editor (Cancel · ‹ Lock/Home/AOD › · Apply, eye preview,
 * bottom circular buttons Combinations/Wallpapers/Decoration/Depth) →
 * short tile panels sliding up over the wallpaper. One UI + OriginOS
 * feature sets map into these categories/panels; every effect renders in
 * the live wallpaper + lock overlay via the shared scene.
 */
enum class EditorPanel { Combinations, Wallpapers, Decoration, Depth, Clock, Widgets, Shortcuts, Aod, Decorate }

@Composable
fun LuminaShell(resumeTick: Int = 0, startInEditor: Boolean = false,
                startPanel: EditorPanel? = null, startPage: Int = 0) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    var applied by remember { mutableStateOf(settings) }
    var inEditor by remember { mutableStateOf(startInEditor) }
    var panel by remember { mutableStateOf(startPanel) }
    var page by remember { mutableIntStateOf(startPage) } // 0 Lock 1 Home 2 AOD
    var cleanPreview by remember { mutableStateOf(false) }
    var brushScreen by remember { mutableStateOf(false) }
    var nowBarExpanded by remember { mutableStateOf(false) }
    val editor = remember { EditorState() }
    val holder = rememberMaskHolder(settings.wallpaperId)
    var splashDone by remember { mutableStateOf(false) }
    val scroll = remember { ScrollState(0) }

    fun update(next: LuminaSettings) { settings = next.coerced() }
    fun commit(next: LuminaSettings = settings) {
        val was = applied.enabled
        applied = next.coerced(); settings = applied; store.save(applied)
        if (applied.enabled != was) {
            if (applied.enabled) runCatching { TriggerControl.start(context) }
            else TriggerControl.stop(context)
        }
    }
    LaunchedEffect(Unit) { if (settings.enabled) runCatching { TriggerControl.start(context) } }

    fun openEditor(transform: (LuminaSettings) -> LuminaSettings = { it },
                   openPanel: EditorPanel? = null, openPage: Int = 0) {
        update(transform(settings)); panel = openPanel; page = openPage
        cleanPreview = false; inEditor = true
    }
    fun cancelEditor() { settings = applied; panel = null; brushScreen = false; inEditor = false }
    fun applyEditor() {
        commit(settings.copy(enabled = true))
        panel = null; inEditor = false
        runCatching { context.startActivity(setAsWallpaperIntent(context)) }
            .onFailure {
                runCatching { context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
                    .onFailure { Toast.makeText(context,
                        "Long-press the home screen and choose Lumina under Live wallpapers.",
                        Toast.LENGTH_LONG).show() }
            }
    }

    BackHandler(enabled = inEditor) {
        when {
            brushScreen -> brushScreen = false
            cleanPreview -> cleanPreview = false
            panel != null -> panel = null
            else -> cancelEditor()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AnimatedContent(targetState = inEditor, label = "shell",
            transitionSpec = {
                (fadeIn(spring(stiffness = 260f)) + scaleIn(spring(stiffness = 260f), initialScale = 0.94f))
                    .togetherWith(fadeOut(spring(stiffness = 320f)))
            }) { editorOpen ->
            if (!editorOpen) {
                Gallery(settings, ::update,
                    onOpen = { t, p -> openEditor(t, p) },
                    onApplyDirect = { commit(it) })
            } else {
                EditorScreen(settings, ::update, editor, holder, page,
                    onPage = { page = it }, panel = panel,
                    onPanel = { panel = if (panel == it) null else it },
                    cleanPreview = cleanPreview, onClean = { cleanPreview = it },
                    brushScreen = brushScreen, onBrush = { brushScreen = it },
                    nowBarExpanded = nowBarExpanded, onNowBar = { nowBarExpanded = it },
                    onCancel = ::cancelEditor, onApply = ::applyEditor,
                    resumeTick = resumeTick, scroll = scroll,
                    onResetAll = {
                        update(LuminaSettings(enabled = settings.enabled, mediaRev = settings.mediaRev))
                        Toast.makeText(context, "Everything reset to defaults", Toast.LENGTH_SHORT).show()
                    })
            }
        }
        if (!splashDone) SplashOverlay { splashDone = true }
    }
}

/* ---------------- Gallery: "More themes" (video) ---------------- */

private data class Category(val label: String, val icon: Int, val colors: List<Color>,
                            val open: (LuminaSettings) -> Pair<(LuminaSettings) -> LuminaSettings, EditorPanel?>)

@Composable
private fun Gallery(settings: LuminaSettings, update: (LuminaSettings) -> Unit,
                    onOpen: ((LuminaSettings) -> LuminaSettings, EditorPanel?) -> Unit,
                    onApplyDirect: (LuminaSettings) -> Unit) {
    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null && WallpaperStore.saveCustom(context, uri)) {
            onOpen({ PhotoApply.applied(it) }, null)
        }
    }
    val categories = listOf(
        Category("Albums", R.drawable.ic_image, listOf(Color(0xFF2563EB), Color(0xFF38BDF8))) {
            ({ s: LuminaSettings -> s }) to EditorPanel.Wallpapers },
        Category("Wiggle", R.drawable.ic_spark, listOf(Color(0xFFF97316), Color(0xFFF43F5E))) {
            ({ s: LuminaSettings -> s.copy(dynamicEffect = 4, wallpaperSource = 0) }) to EditorPanel.Decoration },
        Category("Flip cards", R.drawable.ic_expand, listOf(Color(0xFF374151), Color(0xFF9CA3AF))) {
            ({ s: LuminaSettings -> s.copy(wallpaperSource = 1) }) to EditorPanel.Wallpapers },
        Category("Glint", R.drawable.ic_spark, listOf(Color(0xFF7C3AED), Color(0xFFC4B5FD))) {
            ({ s: LuminaSettings -> s.copy(dynamicEffect = 5) }) to EditorPanel.Decoration },
        Category("Origin sticker", R.drawable.ic_sticker, listOf(Color(0xFFF59E0B), Color(0xFFFDE68A))) {
            ({ s: LuminaSettings -> s }) to EditorPanel.Decorate },
        Category("Colorful", R.drawable.ic_image, listOf(Color(0xFFDB2777), Color(0xFFF472B6))) {
            ({ s: LuminaSettings -> s.copy(filterIndex = 2, filterIntensity = 0.9f) }) to EditorPanel.Decorate },
        Category("Film filter", R.drawable.ic_image, listOf(Color(0xFFBE185D), Color(0xFFF9A8D4))) {
            ({ s: LuminaSettings -> s.copy(filterIndex = 1, filterIntensity = 0.85f) }) to EditorPanel.Decorate },
        Category("Pet pals", R.drawable.ic_sticker, listOf(Color(0xFF0F766E), Color(0xFF5EEAD4))) {
            ({ s: LuminaSettings -> s.copy(petEnabled = true) }) to EditorPanel.Decorate },
        Category("Clock", R.drawable.ic_clock, listOf(Color(0xFF1D4ED8), Color(0xFF7DD3FC))) {
            ({ s: LuminaSettings -> s }) to EditorPanel.Clock },
        Category("Widgets", R.drawable.ic_tune, listOf(Color(0xFF6D28D9), Color(0xFFA78BFA))) {
            ({ s: LuminaSettings -> s }) to EditorPanel.Widgets },
    )
    Box(Modifier.fillMaxSize().background(Color.Black)) {
    Column(Modifier.fillMaxSize().statusBarsPadding()
        .verticalScroll(rememberScrollState()).padding(bottom = 76.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 26.sp, color = Color.White,
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Back" }
                    .padding(start = 8.dp, top = 6.dp))
            Text("More themes", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.weight(1f))
            // Effect on/off lives here (no extra tab in the video arrangement).
            Text(if (settings.enabled) "ON" else "OFF", fontSize = 12.sp,
                fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.clip(CircleShape)
                    .background(if (settings.enabled) Color(0xFF15803D) else Color(0xFF2A2A36))
                    .pressScale { onApplyDirect(settings.copy(enabled = !settings.enabled)) }
                    .semantics { contentDescription = "Effect on off" }
                    .padding(horizontal = 14.dp, vertical = 9.dp))
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            categories.forEach { cat ->
                Column(Modifier.width(62.dp).pressScale {
                    if (cat.label == "Albums") {
                        photoPicker.launch(PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    } else {
                        val (t, p) = cat.open(settings); onOpen(t, p)
                    }
                }.semantics { contentDescription = "Category ${cat.label}" },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(54.dp).clip(CircleShape)
                        .background(Brush.linearGradient(cat.colors)),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(cat.icon), null, tint = Color.White,
                            modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(cat.label, fontSize = 10.5.sp, color = Color(0xFFD1D5DB),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Sections (video): title + small description + tall card row.
        GallerySection("OriginOS", "Liquid-glass digits over your photo",
            BUILTIN_WALLPAPERS.take(4).map { it.id to it.name }) { id ->
            onOpen({ it.copy(wallpaperId = id, wallpaperSource = 0, clockStyle = 0) }, null) }
        GallerySection("Glowing flowers", "Breathing light and shadow, floral art",
            listOf("floral-dawn" to "Floral Dawn", "floral-dusk" to "Floral Dusk",
                "rose" to "Rose Nebula", "forest" to "Emerald Mist")) { id ->
            onOpen({ it.copy(wallpaperId = id, wallpaperSource = 0,
                dynamicEffect = LuminaSettings.EFFECT_GLOWING) }, EditorPanel.Decoration) }
        GallerySection("Wiggle", "Touch and shake — the photo wobbles like jelly",
            BUILTIN_WALLPAPERS.drop(2).take(4).map { it.id to it.name }) { id ->
            onOpen({ it.copy(wallpaperId = id, wallpaperSource = 0, dynamicEffect = 4) },
                EditorPanel.Decoration) }
        GallerySection("Dynamic lock screen", "Your photos rotate on every wake",
            listOf("flip" to "My album rotation")) {
            onOpen({ it.copy(dynamicLock = true, wallpaperSource = 1) }, EditorPanel.Wallpapers) }
        GallerySection("Photo ambient", "Time-of-day tone, rain, snow, sunshine",
            listOf("rain" to "Rain", "snow" to "Snow", "sun" to "Sunshine")) { id ->
            onOpen({ it.copy(ambientTone = true,
                ambientWeather = when (id) { "rain" -> 1; "snow" -> 2; else -> 3 }) },
                EditorPanel.Wallpapers) }
        GallerySection("Generative wallpaper", "Created on your phone, no internet",
            LuminaSettings.GENERATIVE_NAMES.mapIndexed { i, n -> "gen$i" to n }) { id ->
            onOpen({ it.copy(wallpaperId = "generative", wallpaperSource = 0,
                generativeTheme = id.removePrefix("gen").toInt()) }, EditorPanel.Wallpapers) }
        GallerySection("Combinations", "Natural and Lights clock layouts, one tap",
            Presets.ALL.take(4).map { it.name to it.name }) { name ->
            val preset = Presets.ALL.first { it.name == name }
            onOpen({ preset.apply(it) }, EditorPanel.Combinations) }
    }
    // Floating "More themes" pill at bottom (video).
    Text("More themes", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(bottom = 18.dp).clip(CircleShape)
            .background(Color(0xE62A2A36))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .semantics { contentDescription = "More themes pill" }
            .padding(horizontal = 26.dp, vertical = 12.dp))
    }
}

@Composable
private fun GallerySection(title: String, desc: String, cards: List<Pair<String, String>>,
                           onCard: (String) -> Unit) {
    val context = LocalContext.current
    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White,
        modifier = Modifier.padding(start = 16.dp, top = 22.dp))
    Text(desc, fontSize = 11.5.sp, color = Color(0xFF9CA3AF),
        modifier = Modifier.padding(start = 16.dp, top = 2.dp, end = 16.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        cards.forEach { (id, name) ->
            val bmp = remember(id) { GalleryCards.bitmap(context, id) }
            Box(Modifier.width(104.dp).aspectRatio(0.46f).clip(RoundedCornerShape(16.dp))
                .pressScale { onCard(id) }
                .semantics { contentDescription = "Theme $name" }) {
                Image(bmp.asImageBitmap(), name, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("09:40", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(name, fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/* ---------------- Editor (video) ---------------- */

@Composable
private fun EditorScreen(
    settings: LuminaSettings, update: (LuminaSettings) -> Unit,
    editor: EditorState, holder: MaskHolder, page: Int, onPage: (Int) -> Unit,
    panel: EditorPanel?, onPanel: (EditorPanel?) -> Unit,
    cleanPreview: Boolean, onClean: (Boolean) -> Unit,
    brushScreen: Boolean, onBrush: (Boolean) -> Unit,
    nowBarExpanded: Boolean, onNowBar: (Boolean) -> Unit,
    onCancel: () -> Unit, onApply: () -> Unit,
    resumeTick: Int, scroll: ScrollState, onResetAll: () -> Unit,
) {
    val context = LocalContext.current
    // Panel is SHORT by default (~1/4 screen, like the video); drag the
    // title bar up to expand (scrollable), down to collapse/close.
    var panelExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(panel) { panelExpanded = false }
    val info = remember(settings, page, resumeTick) {
        RealData.sceneInfo(context, settings,
            showChrome = page == 0, aod = page == 2)
    }
    val gesture = when {
        brushScreen || editor.brushing -> PreviewGesture.Brush
        editor.cropMode -> PreviewGesture.Crop
        panel == EditorPanel.Decorate -> PreviewGesture.DecorateDrag
        else -> PreviewGesture.None
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val screenH = maxHeight
        // Wallpaper canvas: FULL-BLEED photo filling the whole screen
        // behind Cancel/Lock screen/Apply and the bottom buttons (v2.1
        // phone-recording fix — no inset card, no black bars).
        // Neighbouring page cards peeking at the edges (video).
        Box(Modifier.align(Alignment.CenterStart).padding(top = 60.dp)
            .size(width = 26.dp, height = screenH * 0.60f)
            .clip(RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3B2F4A), Color(0xFF14141F)))))
        Box(Modifier.align(Alignment.CenterEnd).padding(top = 60.dp)
            .size(width = 26.dp, height = screenH * 0.60f)
            .clip(RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3B2F4A), Color(0xFF14141F)))))
        // INSET rounded phone card centred on black (his OriginOS video;
        // v2.2 primary reference overrides the earlier full-bleed order).
        Box(Modifier.fillMaxSize()
            .padding(start = 34.dp, end = 34.dp, top = 104.dp, bottom = 116.dp)
            .clip(RoundedCornerShape(34.dp))
            // Gesture audit (phone bug: brushing exited the screen): while
            // brush/crop/sticker-drag is active, tap zones + page swipe are
            // NOT attached at all — strokes anywhere incl. edges only paint,
            // Cancel/Done are the only exit.
            .pointerInput(page, cleanPreview, gesture) {
                if (gesture != PreviewGesture.None) return@pointerInput
                detectTapGestures(
                    onTap = { pos ->
                        if (cleanPreview) { onClean(false); return@detectTapGestures }
                        val fx = pos.x / size.width; val fy = pos.y / size.height
                        when {
                            fy in 0.16f..0.42f -> onPanel(EditorPanel.Clock)          // tap clock
                            fy in 0.42f..0.52f -> onPanel(EditorPanel.Widgets)        // add widgets
                            fy > 0.88f && fx < 0.28f -> onPanel(EditorPanel.Shortcuts)
                            fy > 0.88f && fx > 0.72f -> onPanel(EditorPanel.Shortcuts)
                            fy in 0.78f..0.88f -> onNowBar(!nowBarExpanded)     // Now Bar
                        }
                    },
                    onLongPress = { if (!cleanPreview) onClean(true) },
                )
            }
            .pointerInput(page, gesture) {
                if (gesture != PreviewGesture.None) return@pointerInput
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onHorizontalDrag = { _, dx -> total += dx },
                    onDragEnd = {
                        if (total < -70f && page < 2) onPage(page + 1)
                        else if (total > 70f && page > 0) onPage(page - 1)
                    },
                )
            }) {
            AnimatedContent(targetState = page, label = "page",
                transitionSpec = {
                    val dir = if (targetState >= initialState) 1 else -1
                    (slideInHorizontally(spring(stiffness = 300f)) { dir * it } + fadeIn())
                        .togetherWith(slideOutHorizontally(spring(stiffness = 300f)) { -dir * it } + fadeOut())
                }) { p ->
                val pageSettings = when (p) {
                    1 -> settings.copy(showDate = false)
                    else -> settings
                }
                CanvasPreview(pageSettings, update, gesture = gesture,
                    hint = when {
                        brushScreen -> "Brush over the subject"
                        editor.cropMode -> "Pinch to crop"
                        else -> null
                    },
                    maskHolder = holder, brushSize = editor.brushSize, eraser = editor.eraser,
                    selectedSticker = editor.selectedSticker,
                    testWiggleTrigger = editor.testTrigger,
                    infoOverride = when (p) {
                        // Lock: Lumina clock only if opted in (phone's own
                        // clock otherwise). Home: clean picture+effect
                        // unless he added clock/widgets/shortcuts/Now Bar.
                        0 -> info.copy(showChrome = true, aod = false,
                            showClock = settings.lockClock,
                            showWidgets = true, showNowBar = true, showShortcuts = true)
                        1 -> info.copy(aod = false,
                            showClock = settings.wallpaperClock,
                            showWidgets = settings.wallpaperWidgets,
                            showNowBar = settings.wallpaperNowBar,
                            showShortcuts = settings.wallpaperShortcuts,
                            showChrome = settings.wallpaperWidgets ||
                                settings.wallpaperNowBar || settings.wallpaperShortcuts)
                        else -> info.copy(showChrome = false, aod = true, showClock = true,
                            showWidgets = false, showNowBar = false, showShortcuts = false)
                    },
                    aodPage = p == 2, homePage = p == 1)
            }
            if (page == 1) HomeIconsOverlay()
            if (page == 0 && !cleanPreview && panel == null) {
                // Clock selection frame (video) — visual only, clock drag
                // stays removed per his explicit order.
                Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)
                    .fillMaxWidth(0.88f).height(196.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(18.dp)))
                // "+ Add kit" dashed box under the clock (video).
                Box(Modifier.align(Alignment.TopCenter).padding(top = 272.dp)
                    .fillMaxWidth(0.88f).height(54.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .pressScale { onPanel(EditorPanel.Widgets) }
                    .semantics { contentDescription = "Add widgets" },
                    contentAlignment = Alignment.Center) {
                    Text("+ Add kit", fontSize = 13.sp, color = Color.White)
                }
                Text("Pinch to crop", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
            }
        }

        if (!cleanPreview) {
            // Top bar: Cancel · ‹ page › · Apply (video).
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (brushScreen) {
                    PillButton("Cancel", "Cancel brush") { onBrush(false); editor.brushing = false }
                    Spacer(Modifier.weight(1f))
                    PillButton("Done", "Done brush", blue = true) {
                        onBrush(false); editor.brushing = false
                        update(settings.copy(effectArea = 1))
                    }
                } else {
                    PillButton("Cancel", "Cancel editing") { onCancel() }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("‹", fontSize = 22.sp, color = if (page > 0) Color.White else Color.Gray,
                            modifier = Modifier.size(48.dp).pressScale { if (page > 0) onPage(page - 1) }
                                .semantics { contentDescription = "Previous page" }
                                .padding(start = 16.dp, top = 8.dp))
                        Text(listOf("Lock screen", "Home screen", "AOD")[page],
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text("›", fontSize = 22.sp, color = if (page < 2) Color.White else Color.Gray,
                            modifier = Modifier.size(48.dp).pressScale { if (page < 2) onPage(page + 1) }
                                .semantics { contentDescription = "Next page" }
                                .padding(start = 16.dp, top = 8.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    PillButton("Apply", "Apply wallpaper", blue = true) { onApply() }
                }
            }
            if (page == 0 && panel == null && !brushScreen && !settings.lockClock) Text(
                "Phone's own clock runs here — tap to add Lumina clock",
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(top = 56.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .pressScale { onPanel(EditorPanel.Clock) }
                    .semantics { contentDescription = "Add Lumina lock clock" }
                    .padding(horizontal = 14.dp, vertical = 9.dp))
            // Home page: wallpaper is clean picture+effect; he can add
            // clock/widgets/shortcuts/Now Bar later if he wants (v2.1).
            if (page == 1 && panel == null && !brushScreen) Row(
                Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(top = 56.dp).horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("Clock", settings.wallpaperClock) { v: Boolean ->
                        update(settings.copy(wallpaperClock = v)) },
                    Triple("Widgets", settings.wallpaperWidgets) { v: Boolean ->
                        update(settings.copy(wallpaperWidgets = v,
                            widgets = if (v && settings.widgets.isBlank()) "battery,date"
                                else settings.widgets)) },
                    Triple("Shortcuts", settings.wallpaperShortcuts) { v: Boolean ->
                        update(settings.copy(wallpaperShortcuts = v,
                            shortcuts = if (v) true else settings.shortcuts)) },
                    Triple("Now Bar", settings.wallpaperNowBar) { v: Boolean ->
                        update(settings.copy(wallpaperNowBar = v,
                            nowBar = if (v) true else settings.nowBar)) },
                ).forEach { (label, on, set) ->
                    Text((if (on) "✓ " else "+ ") + label, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (on) Color.White else Color(0xFFE5E7EB),
                        modifier = Modifier.clip(CircleShape)
                            .background(if (on) Color(0xFF2F6BFF)
                                else Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .pressScale { set(!on) }
                            .semantics { contentDescription = "Wallpaper $label toggle" }
                            .padding(horizontal = 14.dp, vertical = 9.dp))
                }
            }
            // Eye preview bottom-centre (video).
            if (panel == null && !brushScreen) Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 152.dp)
                    .size(48.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.38f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .pressScale { onClean(true) }
                    .semantics { contentDescription = "Preview — tilt your device" },
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_eye), null, tint = Color.White,
                    modifier = Modifier.size(24.dp))
            }
            // Now Bar expanded controls.
            AnimatedVisibility(nowBarExpanded && panel == null,
                enter = slideInVertically(spring(stiffness = 320f)) { it / 2 } + fadeIn(),
                exit = slideOutVertically(spring(stiffness = 320f)) { it / 2 } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 176.dp)) {
                Row(Modifier.clip(CircleShape).background(Color(0xE61A1A26))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    Text("⏮", fontSize = 18.sp, color = Color.White,
                        modifier = Modifier.semantics { contentDescription = "Previous track" }
                            .pressScale { mediaKey(context, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS) })
                    Text(if (info.musicPlaying) "❚❚" else "▶", fontSize = 18.sp, color = Color.White,
                        modifier = Modifier.semantics { contentDescription = "Play pause" }
                            .pressScale { mediaKey(context, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) })
                    Text("⏭", fontSize = 18.sp, color = Color.White,
                        modifier = Modifier.semantics { contentDescription = "Next track" }
                            .pressScale { mediaKey(context, android.view.KeyEvent.KEYCODE_MEDIA_NEXT) })
                }
            }
            // Bottom circular buttons (video): Combinations/Wallpapers/Decoration/Depth.
            if (!brushScreen && panel == null) Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                EditorButton(R.drawable.ic_tune, "Combinations", panel == EditorPanel.Combinations) {
                    onPanel(EditorPanel.Combinations) }
                EditorButton(R.drawable.ic_image, "Wallpapers", panel == EditorPanel.Wallpapers) {
                    onPanel(EditorPanel.Wallpapers) }
                EditorButton(R.drawable.ic_spark, "Decoration", panel == EditorPanel.Decoration) {
                    onPanel(EditorPanel.Decoration) }
                EditorButton(R.drawable.ic_expand, "Depth effect", panel == EditorPanel.Depth) {
                    onPanel(EditorPanel.Depth) }
            }
            // Panel slides up over wallpaper (video).
            AnimatedVisibility(panel != null,
                enter = slideInVertically(spring(dampingRatio = 0.88f, stiffness = 320f)) { it } + fadeIn(),
                exit = slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 340f)) { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp, vertical = 10.dp)) {
                val current = panel ?: EditorPanel.Decoration
                // v2.2: height springs between peek/expanded (was an instant
                // jump); peek is tall enough that title+tabs+tiles+slider
                // all fit fully — nothing half-cut at the bottom edge.
                val panelH by animateDpAsState(
                    screenH * if (panelExpanded) SheetLayout.EXPANDED_FRACTION
                        else SheetLayout.PEEK_FRACTION,
                    spring(dampingRatio = 0.88f, stiffness = 320f), label = "panelH")
                Column(Modifier.fillMaxWidth().height(panelH)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.verticalGradient(listOf(
                        Color(0xD92A2A38), Color(0xD9161622))))
                    .semantics { contentDescription = "Panel ${current.name}" }) {
                    Box(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 12.dp)
                        .pointerInput(current, panelExpanded) {
                            var total = 0f
                            detectVerticalDragGestures(
                                onDragStart = { total = 0f },
                                onVerticalDrag = { _, dy -> total += dy },
                                onDragEnd = {
                                    when {
                                        total < -40f -> panelExpanded = true
                                        total > 40f && panelExpanded -> panelExpanded = false
                                        total > 40f -> onPanel(null)
                                    }
                                })
                        }
                        .semantics { contentDescription = "Panel drag handle" }) {
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                            .size(width = 44.dp, height = 4.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.35f)))
                        Text(when (current) {
                            EditorPanel.Combinations -> "Select combination"
                            EditorPanel.Wallpapers -> "Select wallpaper"
                            EditorPanel.Decoration -> "Decoration"
                            EditorPanel.Depth -> "Depth effect"
                            EditorPanel.Clock -> "Clock"
                            EditorPanel.Widgets -> "Add widgets"
                            EditorPanel.Shortcuts -> "Shortcuts"
                            EditorPanel.Aod -> "AOD"
                            EditorPanel.Decorate -> "Decorate"
                        }, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White,
                            modifier = Modifier.align(Alignment.Center))
                        Box(Modifier.align(Alignment.CenterEnd).size(48.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .pressScale { onPanel(null) }
                            .semantics { contentDescription = "Close panel" },
                            contentAlignment = Alignment.Center) {
                            Text("✕", fontSize = 15.sp, color = Color.White)
                        }
                    }
                    Column(Modifier.fillMaxSize()
                        .then(if (panelExpanded) Modifier.verticalScroll(scroll) else Modifier)
                        .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (current) {
                            EditorPanel.Combinations -> EffectsTab(settings, update, scroll,
                                editor = editor, initialSub = 0)
                            EditorPanel.Wallpapers -> {
                                WallpaperTools(settings, update)
                                WallpaperTab(settings, update, scroll, editor = editor)
                            }
                            EditorPanel.Decoration ->
                                EffectsTab(settings, update, scroll, editor = editor, initialSub = 1)
                            EditorPanel.Depth -> DepthPanel(settings, update, editor) { onBrush(true) }
                            EditorPanel.Clock -> ClockPanel(settings, update, resumeTick, scroll, onResetAll)
                            EditorPanel.Widgets -> WidgetsPanel(settings, update)
                            EditorPanel.Shortcuts -> ShortcutsPanel(settings, update)
                            EditorPanel.Aod -> AodPanel(settings, update)
                            EditorPanel.Decorate -> DecorateTab(settings, update, scroll, editor = editor)
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

private fun mediaKey(context: android.content.Context, code: Int) {
    val am = context.getSystemService(android.content.Context.AUDIO_SERVICE)
        as android.media.AudioManager
    am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
}

@Composable
private fun PillButton(label: String, desc: String, blue: Boolean = false, onClick: () -> Unit) {
    Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
        modifier = Modifier.height(40.dp).clip(CircleShape)
            .background(if (blue) Color(0xFF2F6BFF) else Color(0xFF2A2A36))
            .pressScale { onClick() }
            .semantics { contentDescription = desc }
            .padding(horizontal = 18.dp, vertical = 10.dp))
}

@Composable
private fun EditorButton(icon: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(76.dp).pressScale { onClick() }
        .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape)
            .background(if (selected) Brush.linearGradient(
                listOf(Color(0xFF7C3AED), Color(0xFF06B6D4)))
                else Brush.linearGradient(listOf(Color(0xFF2A2A36), Color(0xFF2A2A36))))
            .border(1.dp, if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.18f),
                CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 10.5.sp, color = Color(0xFFE5E7EB), maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HomeIconsOverlay() {
    Column(Modifier.fillMaxSize().padding(start = 26.dp, end = 26.dp, top = 128.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp))
            .background(Color.White.copy(alpha = 0.28f)))
        repeat(4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(4) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.30f)))
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

/* ---------------- One UI / OriginOS panels ---------------- */

@Composable
private fun TileRow(labels: List<String>, selected: Int, descPrefix: String,
                    onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        labels.forEachIndexed { i, label ->
            Column(Modifier.width(76.dp).pressScale { onSelect(i) }
                .semantics { contentDescription = "$descPrefix $label" },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(
                        Color(0xFF1E3A8A), Color(0xFF0EA5E9))))
                    .border(if (i == selected) 2.5.dp else 1.dp,
                        if (i == selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.15f),
                        RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center) {
                    Text(label.take(2), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        color = Color.White)
                }
                Spacer(Modifier.height(4.dp))
                Text(label, fontSize = 10.5.sp,
                    color = if (i == selected) Color.White else Muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ClockPanel(settings: LuminaSettings, update: (LuminaSettings) -> Unit,
                       resumeTick: Int, scroll: ScrollState, onResetAll: () -> Unit) {
    var sub by remember { mutableIntStateOf(0) }
    SettingSwitch("Lumina lock clock",
        "Off = your phone's own clock runs. On = add Lumina clock to lock screen",
        settings.lockClock) { update(settings.copy(lockClock = it)) }
    PanelTabs(listOf("Font and colour", "Style", "Glass", "More"), sub) { sub = it }
    when (sub) {
        0 -> {
            TileRow(LuminaSettings.CLOCK_FONT_NAMES, settings.clockFont, "Clock font") {
                update(settings.copy(clockFont = it)) }
            SettingSlider("Thickness", "${(settings.clockWeight * 100).toInt()}%",
                settings.clockWeight, 0f..1f) { update(settings.copy(clockWeight = it)) }
            Text("Colour", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LuminaSettings.CLOCK_COLOR_NAMES.forEachIndexed { i, name ->
                    val col = when (i) {
                        0 -> Color(0xFF9CA3AF); 7 -> Color(settings.paletteColor)
                        else -> Color(LuminaSettings.CLOCK_COLORS[i])
                    }
                    Column(Modifier.width(56.dp).pressScale {
                        update(settings.copy(clockColorIndex = i)) }
                        .semantics { contentDescription = "Clock colour $name" },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(col)
                            .border(if (settings.clockColorIndex == i) 3.dp else 1.dp,
                                if (settings.clockColorIndex == i) Color(0xFF38BDF8)
                                else Color.White.copy(alpha = 0.25f), CircleShape))
                        Text(name, fontSize = 10.sp, color = Muted, maxLines = 1)
                    }
                }
            }
            SettingSlider("Transparency", "${(settings.clockTransparency * 100).toInt()}%",
                settings.clockTransparency, 0f..0.8f) {
                update(settings.copy(clockTransparency = it)) }
            SettingSwitch("Adaptive clock", "Colour and size adjust to your photo",
                settings.adaptiveClock) { update(settings.copy(adaptiveClock = it)) }
        }
        1 -> {
            TileRow(LuminaSettings.CLOCK_STYLE_NAMES, settings.clockStyle, "Clock style") {
                update(settings.copy(clockStyle = it)) }
            SettingSlider("Clock size", "${(settings.clockSize * 100).toInt()}%",
                settings.clockSize, 0.7f..1.12f) { update(settings.copy(clockSize = it)) }
            SegmentedRow(listOf("24-hour", "12-hour"), if (settings.hour24) 0 else 1, "Time format") {
                update(settings.copy(hour24 = it == 0)) }
            SettingSwitch("Show date", "Date above the clock", settings.showDate) {
                update(settings.copy(showDate = it)) }
            SettingSwitch("Weather (ambient)", "Manual weather particles, no internet",
                settings.ambientWeather != 0) {
                update(settings.copy(ambientWeather = if (it) 1 else 0)) }
        }
        2 -> ClockTab(settings, update, resumeTick, scroll, onResetAll, initialSub = 1)
        else -> ClockTab(settings, update, resumeTick, scroll, onResetAll, initialSub = 2)
    }
    if (sub == 1) {
        Text("Permissions and reset are in Glass → Permissions.", fontSize = 11.sp, color = Muted)
    }
}

@Composable
private fun WidgetsPanel(settings: LuminaSettings, update: (LuminaSettings) -> Unit) {
    val selected = settings.widgets.split(",").map { it.trim() }
        .filter { it in LuminaSettings.WIDGET_NAMES }
    Text("Tap to add or remove — order follows your taps", fontSize = 11.5.sp, color = Muted)
    LuminaSettings.WIDGET_NAMES.forEach { (id, name) ->
        val on = id in selected
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Panel2).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.weight(1f))
            if (on) Text("−", fontSize = 20.sp, color = Color(0xFFFDA4AF),
                modifier = Modifier.size(48.dp).pressScale {
                    update(settings.copy(widgets = (selected - id).joinToString(","))) }
                    .semantics { contentDescription = "Remove widget $name" }
                    .padding(start = 18.dp, top = 8.dp))
            else Text("+", fontSize = 20.sp, color = Accent2,
                modifier = Modifier.size(48.dp).pressScale {
                    update(settings.copy(widgets = (selected + id).joinToString(","))) }
                    .semantics { contentDescription = "Add widget $name" }
                    .padding(start = 18.dp, top = 8.dp))
        }
    }
    SettingSwitch("Vibrant widgets", "Colourful widget pills", settings.vibrantWidgets) {
        update(settings.copy(vibrantWidgets = it)) }
    SettingSwitch("Now Bar", "Music, charging and timer pill at the bottom",
        settings.nowBar) { update(settings.copy(nowBar = it)) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(1, 5, 10).forEach { min ->
            Text("Timer ${min}m", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White, modifier = Modifier.clip(CircleShape)
                    .background(Panel2).pressScale {
                        update(settings.copy(timerEndMs =
                            System.currentTimeMillis() + min * 60_000L, nowBar = true)) }
                    .semantics { contentDescription = "Start timer $min minutes" }
                    .padding(horizontal = 14.dp, vertical = 10.dp))
        }
        if (settings.timerEndMs > System.currentTimeMillis())
            Text("Stop timer", fontSize = 12.5.sp, color = Color(0xFFFDA4AF),
                modifier = Modifier.clip(CircleShape).background(Panel2)
                    .pressScale { update(settings.copy(timerEndMs = 0L)) }
                    .semantics { contentDescription = "Stop timer" }
                    .padding(horizontal = 14.dp, vertical = 10.dp))
    }
}

@Composable
private fun ShortcutsPanel(settings: LuminaSettings, update: (LuminaSettings) -> Unit) {
    Text("Left shortcut", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    TileRow(LuminaSettings.SHORTCUT_NAMES, settings.shortcutLeft, "Left shortcut") {
        update(settings.copy(shortcutLeft = it, shortcuts = true)) }
    Text("Right shortcut", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    TileRow(LuminaSettings.SHORTCUT_NAMES, settings.shortcutRight, "Right shortcut") {
        update(settings.copy(shortcutRight = it, shortcuts = true)) }
    SettingSwitch("Show shortcuts", "Bottom-corner buttons on lock and wallpaper",
        settings.shortcuts) { update(settings.copy(shortcuts = it)) }
}

@Composable
private fun DepthPanel(settings: LuminaSettings, update: (LuminaSettings) -> Unit,
                       editor: EditorState, onBrush: () -> Unit) {
    // Primary action first: visible in short peek panel (v2.1 audit).
    GradientButton("Brush my subject", modifier = Modifier.fillMaxWidth()
        .semantics { contentDescription = "Brush my subject" }) {
        editor.brushing = true; onBrush()
    }
    SettingSwitch("Depth — clock behind subject",
        "Brush your subject; it covers the clock (brush-based, no fake cutout)",
        settings.depthEnabled) { update(settings.copy(depthEnabled = it)) }
    SegmentedRow(listOf("Full image", "Custom"), settings.effectArea, "Effect area") {
        update(settings.copy(effectArea = it)) }
    SettingSlider("Brush size", "${(editor.brushSize * 100).toInt()}%",
        editor.brushSize, 0.1f..1f, waveEnds = true) { editor.brushSize = it }
    SettingSwitch("Eraser", "Erase painted area instead of painting", editor.eraser) {
        editor.eraser = it }
    SettingSlider("Refraction", "${(settings.refraction * 100).toInt()}%",
        settings.refraction, 0f..1f, waveEnds = true) {
        update(settings.copy(refraction = it)) }
}

@Composable
private fun AodPanel(settings: LuminaSettings, update: (LuminaSettings) -> Unit) {
    Text("AOD style", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    TileRow(LuminaSettings.AOD_NAMES, settings.aodStyle, "AOD style") {
        update(settings.copy(aodStyle = it)) }
    SettingSwitch("AOD intro", "Black AOD clock springs into the glass clock",
        settings.aodIntro) { update(settings.copy(aodIntro = it)) }
    SettingSwitch("Tap to show", "AOD preview waits for a tap", settings.aodTapShow) {
        update(settings.copy(aodTapShow = it)) }
    SettingSwitch("Battery on AOD", "Real battery percentage", settings.aodBattery) {
        update(settings.copy(aodBattery = it)) }
    Text("Notification style", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
        color = Color.White)
    TileRow(LuminaSettings.NOTIF_STYLE_NAMES, settings.notifStyle, "Notification style") {
        update(settings.copy(notifStyle = it)) }
    val context = LocalContext.current
    if (!hasNotifAccess(context)) {
        GradientButton("Allow notification access", modifier = Modifier.fillMaxWidth()
            .semantics { contentDescription = "Allow notification access" }) {
            runCatching { context.startActivity(notifAccessIntent()) }
        }
        Text("Optional — shows real notification icons/dots/cards and music. " +
            "Nothing leaves your phone.", fontSize = 11.sp, color = Muted)
    }
}

@Composable
private fun WallpaperTools(settings: LuminaSettings, update: (LuminaSettings) -> Unit) {
    val context = LocalContext.current
    var tool by remember { mutableIntStateOf(0) }
    // One UI order: Suggest | Gallery | Frame | Effect
    PanelTabs(listOf("Suggest", "Gallery", "Frame", "Effect"), tool) { tool = it }
    when (tool) {
        0 -> {
            Text("Style combos from your photo colours (on-device)",
                fontSize = 11.5.sp, color = Muted)
            GradientButton("Suggest a style", modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "Suggest a style" }) {
                val bmp = WallpaperStore.bitmap(context, settings)
                update(Palette.suggest(settings, bmp))
                Toast.makeText(context, "Suggested style applied", Toast.LENGTH_SHORT).show()
            }
            val palette = remember(settings.wallpaperId, settings.mediaRev) {
                Palette.extract(WallpaperStore.bitmap(context, settings)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                palette.forEach { c ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(c))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                        .pressScale { update(settings.copy(paletteColor = c, clockColorIndex = 7)) }
                        .semantics { contentDescription = "Palette colour" })
                }
            }
            Text("Tap a colour to use it for the clock and widgets.",
                fontSize = 11.sp, color = Muted)
        }
        1 -> {
            SettingSwitch("Dynamic lock screen", "Rotate your album photos on every wake",
                settings.dynamicLock) {
                update(settings.copy(dynamicLock = it,
                    wallpaperSource = if (it) 1 else settings.wallpaperSource)) }
            SettingSwitch("Photo ambient tone", "Tone shifts with time of day",
                settings.ambientTone) { update(settings.copy(ambientTone = it)) }
            Text("Ambient weather", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White)
            TileRow(LuminaSettings.WEATHER_NAMES, settings.ambientWeather, "Ambient weather") {
                update(settings.copy(ambientWeather = it)) }
            Text("Generative wallpaper (on-device)", fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold, color = Color.White)
            TileRow(LuminaSettings.GENERATIVE_NAMES, settings.generativeTheme, "Generative theme") {
                update(settings.copy(wallpaperId = "generative", wallpaperSource = 0,
                    generativeTheme = it, mediaRev = settings.mediaRev + 1)) }
            Text("Variations", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White)
            TileRow(listOf("Original", "Variant 1", "Variant 2", "Variant 3"),
                settings.variation, "Variation") {
                update(settings.copy(variation = it, mediaRev = settings.mediaRev + 1)) }
        }
        2 -> {
            TileRow(LuminaSettings.FRAME_NAMES, settings.frameShape, "Frame shape") {
                update(settings.copy(frameShape = it)) }
            Text("Outside colour", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LuminaSettings.TINT_NAMES.forEachIndexed { i, name ->
                    val col = LuminaSettings.TINTS[i]
                    Box(Modifier.size(42.dp).clip(CircleShape)
                        .background(if (android.graphics.Color.alpha(col) > 0) Color(col)
                            else Color(0xFF101018))
                        .border(if (settings.frameColorIndex == i) 3.dp else 1.dp,
                            if (settings.frameColorIndex == i) Color(0xFF38BDF8)
                            else Color.White.copy(alpha = 0.25f), CircleShape)
                        .pressScale { update(settings.copy(frameColorIndex = i)) }
                        .semantics { contentDescription = "Frame colour $name" })
                }
            }
        }
        else -> {
            TileRow(LuminaSettings.FILTER_NAMES, settings.filterIndex, "Wallpaper effect") {
                update(settings.copy(filterIndex = it)) }
            SettingSlider("Effect intensity", "${(settings.filterIntensity * 100).toInt()}%",
                settings.filterIntensity, 0f..1f) {
                update(settings.copy(filterIntensity = it)) }
            SettingSlider("Blur", "${(settings.blur * 100).toInt()}%",
                settings.blur, 0f..1f) { update(settings.copy(blur = it)) }
            Text("Material", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White)
            TileRow(LuminaSettings.MATERIAL_NAMES, settings.materialStyle, "Material style") {
                update(settings.copy(materialStyle = it)) }
            SettingSwitch("Dynamic glow accents", "Glow around widgets and Now Bar",
                settings.glowAccents) { update(settings.copy(glowAccents = it)) }
        }
    }
}


/** Cached small gallery card previews (full-size art per card OOMs). */
object GalleryCards {
    private val cache = HashMap<String, android.graphics.Bitmap>()
    fun bitmap(context: android.content.Context, id: String): android.graphics.Bitmap =
        cache.getOrPut(id) {
            when {
                id.startsWith("gen") ->
                    Generative.generate(id.removePrefix("gen").toInt(), w = 208, h = 452)
                else -> WallpaperStore.generate(
                    BUILTIN_WALLPAPERS.firstOrNull { it.id == id } ?: BUILTIN_WALLPAPERS[0],
                    208, 452)
            }
        }
}
