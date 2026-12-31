package com.shahriar.lumina

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * v1.2 navigation diagram (serial, nothing scattered):
 * Bottom bar: Home · Wallpaper · Effects · Decorate · Clock.
 * Every v1.1.0 control lives in exactly one tab (see ControlMap).
 */
enum class Tab(val label: String, val iconRes: Int) {
    Home("Home", R.drawable.ic_home),
    Wallpaper("Wallpaper", R.drawable.ic_image),
    Effects("Effects", R.drawable.ic_spark),
    Decorate("Decorate", R.drawable.ic_sticker),
    Clock("Clock", R.drawable.ic_clock),
}

/** Visit history for swipe-back / system back. Home is the root. */
class NavHistory {
    private val stack = mutableListOf(Tab.Home)
    val current: Tab get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1
    val depth: Int get() = stack.size

    fun visit(tab: Tab) {
        if (tab == current) return
        // Re-visiting a tab already in the stack pops back to it instead of
        // growing the stack forever (predictable back behaviour).
        val idx = stack.lastIndexOf(tab)
        if (idx >= 0) {
            while (stack.size > idx + 1) stack.removeAt(stack.lastIndex)
        } else {
            stack.add(tab)
            if (stack.size > 12) stack.removeAt(1) // keep Home root + recent
        }
    }

    /** Returns the tab to show, or null when already at root (system exits). */
    fun back(): Tab? {
        if (stack.size <= 1) return null
        stack.removeAt(stack.lastIndex)
        return stack.last()
    }
}

/** Pure swipe-back decision logic — unit tested without a device. */
object SwipeBackLogic {
    const val EDGE_DP = 28f
    /** Fraction of screen width the finger must travel to commit a back. */
    const val COMMIT_FRACTION = 0.26f
    /** A fast fling commits with less travel (px/s). */
    const val FLING_VELOCITY = 850f
    const val FLING_MIN_TRAVEL_FRACTION = 0.07f

    fun startsInEdge(xPx: Float, edgePx: Float): Boolean = xPx in 0f..edgePx

    /** +1 = left edge (swipe rightward), -1 = right edge (swipe leftward),
     *  0 = not in an edge zone. Both edges go back, like OriginOS. */
    fun edgeDirection(xPx: Float, widthPx: Float, edgePx: Float): Int = when {
        xPx in 0f..edgePx -> 1
        widthPx > 0f && xPx >= widthPx - edgePx && xPx <= widthPx -> -1
        else -> 0
    }

    /** Horizontal intent wins only when clearly more horizontal than vertical,
     *  so vertical scrolling near the edge is never hijacked. [direction]
     *  is +1 for the left edge, -1 for the right edge. */
    fun isHorizontalIntent(dx: Float, dy: Float, slopPx: Float, direction: Int = 1): Boolean {
        val travel = dx * direction
        return travel > slopPx && travel > abs(dy) * 1.4f
    }

    fun progress(dxPx: Float, widthPx: Float): Float =
        if (widthPx <= 0f) 0f else (abs(dxPx) / widthPx).coerceIn(0f, 1f)

    fun shouldCommit(dxPx: Float, velocityXPxPerSec: Float, widthPx: Float,
                     direction: Int = 1): Boolean {
        if (widthPx <= 0f) return false
        val travel = dxPx * direction
        if (travel >= widthPx * COMMIT_FRACTION) return true
        return velocityXPxPerSec * direction >= FLING_VELOCITY &&
            travel >= widthPx * FLING_MIN_TRAVEL_FRACTION
    }
}

/**
 * Audit map: every control from v1.1.0 appears exactly once, in this tab.
 * Home summary chips are navigation only, not duplicate controls.
 */
object ControlMap {
    val entries: List<Pair<String, Tab>> = listOf(
        // Home
        "Effect ON/OFF" to Tab.Home, "Full-screen preview" to Tab.Home,
        // Wallpaper ①②③
        "Wallpaper source" to Tab.Wallpaper, "Choose my photo" to Tab.Wallpaper,
        "Flip photos add/reorder/remove" to Tab.Wallpaper, "Flip transition" to Tab.Wallpaper,
        "Choose my video" to Tab.Wallpaper, "Built-in wallpapers" to Tab.Wallpaper,
        "Wallpaper zoom" to Tab.Wallpaper, "Wallpaper dim" to Tab.Wallpaper,
        "Pinch crop" to Tab.Wallpaper,
        "Reset position & crop" to Tab.Wallpaper,
        // Effects ①②③④⑤
        "Combinations presets" to Tab.Effects, "Dynamic effect picker" to Tab.Effects,
        "Wiggle strength" to Tab.Effects, "Bounciness" to Tab.Effects,
        "Test wiggle" to Tab.Effects, "Glint intensity" to Tab.Effects,
        "Breathing speed" to Tab.Effects, "Glow intensity" to Tab.Effects,
        "Effect area Full/Custom" to Tab.Effects, "Brush size" to Tab.Effects,
        "Eraser" to Tab.Effects, "Clear painted area" to Tab.Effects,
        "Depth clock behind subject" to Tab.Effects,
        // Decorate ①②③④
        "Wallpaper filter" to Tab.Decorate, "Filter intensity" to Tab.Decorate,
        "Sticker tray" to Tab.Decorate, "Sticker size" to Tab.Decorate,
        "Sticker rotation" to Tab.Decorate, "Delete sticker" to Tab.Decorate,
        "Pet companion" to Tab.Decorate, "Pet type" to Tab.Decorate,
        "Custom text" to Tab.Decorate, "Text style" to Tab.Decorate,
        "Text size" to Tab.Decorate, "Text colour" to Tab.Decorate,
        // Clock ①②③④
        "Clock size" to Tab.Clock, "Time format 12/24" to Tab.Clock,
        "Show date" to Tab.Clock,
        "Glass opacity" to Tab.Clock, "Glass brightness" to Tab.Clock,
        "Frosted blur" to Tab.Clock, "Glass tint" to Tab.Clock,
        "Refraction" to Tab.Clock,
        "Animation speed" to Tab.Clock, "AOD intro" to Tab.Clock,
        "AOD style" to Tab.Clock, "Light sweep" to Tab.Clock,
        "Phone & camera shortcuts" to Tab.Clock,
        "Tilt & shake effect" to Tab.Clock, "Tilt sensitivity" to Tab.Clock,
        "Permissions" to Tab.Clock, "Reset all" to Tab.Clock,
    )
}

/**
 * v1.4.1 sheet proportions (Shahriar's phone: sheet ate half the screen and
 * clipped the clock). Heights are fractions of the real screen height, never
 * fixed dp: peek shows handle + first section, canvas/clock stay dominant.
 */
object SheetLayout {
    const val PEEK_FRACTION = 0.42f // v2.2: title+tabs+tiles+slider fit fully, nothing clipped
    const val EXPANDED_FRACTION = 0.55f
    fun height(screenHeight: Dp, expanded: Boolean): Dp =
        screenHeight * (if (expanded) EXPANDED_FRACTION else PEEK_FRACTION)
    /** Canvas visible above sheet + bottom nav, as a screen fraction. */
    fun canvasVisibleFraction(navFraction: Float): Float =
        1f - PEEK_FRACTION - navFraction
}

/** Nav/segmented pill geometry: segment width is maxWidth/count exactly
 *  (container padding is already removed from maxWidth — subtracting it
 *  again drifted the pill left over the previous label), and the animated
 *  offset is clamped so spring overshoot can never leave the bar. */
object PillLayout {
    fun segmentWidth(containerWidth: Dp, count: Int): Dp =
        containerWidth / count.coerceAtLeast(1)
    fun clampedOffsetPx(offsetPx: Float, containerWidthPx: Float, segmentWidthPx: Float): Float =
        offsetPx.coerceIn(0f, (containerWidthPx - segmentWidthPx).coerceAtLeast(0f))
}

/* ---------------- shared organised pieces ---------------- */

/** Section body inside a panel sub-tab: plain tight container. The sheet
 *  title + underline sub-tab row carry the labels (video panel pattern) —
 *  no header text, no paragraphs. */
@Composable
fun SectionCard(
    number: Int,
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Entrance(number) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
    }
}

/** Underline text sub-tabs (Decoration panel pattern): one row, small
 *  labels, accent underline on the selected tab, 48dp targets. */
@Composable
fun PanelTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(
        androidx.compose.foundation.rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, label ->
            val isSel = i == selected
            Column(Modifier.height(48.dp)
                .pressScale { onSelect(i) }
                .semantics { contentDescription = "Panel tab $label" }
                .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                val tabColor by androidx.compose.animation.animateColorAsState(
                    if (isSel) Color.White else Muted,
                    androidx.compose.animation.core.spring(stiffness = 420f), label = "tabColor")
                Text(label, fontSize = 13.sp, maxLines = 1,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    color = tabColor)
                Spacer(Modifier.height(4.dp))
                val lineW by androidx.compose.animation.core.animateDpAsState(
                    if (isSel) 26.dp else 6.dp,
                    androidx.compose.animation.core.spring(
                        dampingRatio = 0.72f, stiffness = 420f), label = "tabLine")
                val lineA by androidx.compose.animation.core.animateFloatAsState(
                    if (isSel) 1f else 0f,
                    androidx.compose.animation.core.spring(stiffness = 420f), label = "tabLineA")
                Box(Modifier.size(width = lineW, height = 2.5.dp).clip(CircleShape)
                    .background(Accent2.copy(alpha = lineA)))
            }
        }
    }
}

/** Collapsed help: one small info row; paragraphs only on tap, at sheet end. */
@Composable
fun InfoRow(title: String, lines: List<String>) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(Color.White.copy(alpha = 0.04f))
        .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(16.dp))
        .padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp)
            .pressScale { open = !open }
            .semantics { contentDescription = title },
            verticalAlignment = Alignment.CenterVertically) {
            Text("ⓘ", fontSize = 15.sp, color = Accent2)
            Spacer(Modifier.size(8.dp))
            Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                color = Color.White, modifier = Modifier.weight(1f))
            Text(if (open) "▾" else "▸", fontSize = 14.sp, color = Muted)
        }
        if (open) {
            lines.forEach { line ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Box(Modifier.padding(top = 6.dp).size(5.dp).clip(CircleShape)
                        .background(Accent2))
                    Spacer(Modifier.size(8.dp))
                    Text(line, fontSize = 12.sp, color = Color(0xFFD8DAEA), lineHeight = 17.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Segmented choice row: spring-sliding gradient indicator, 48dp targets. */
@Composable
fun SegmentedRow(
    options: List<String>,
    selected: Int,
    descriptionPrefix: String,
    onSelect: (Int) -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, LuminaDesign.Hairline, RoundedCornerShape(17.dp))
            .padding(4.dp),
    ) {
        val segW = PillLayout.segmentWidth(maxWidth, options.size)
        val density = LocalDensity.current
        val target = with(density) { (segW * selected).toPx() }
        val offsetPx by animateFloatAsState(target,
            spring(dampingRatio = 0.72f, stiffness = 420f), label = "segment")
        Box(Modifier.offset { IntOffset(
                PillLayout.clampedOffsetPx(offsetPx,
                    with(density) { maxWidth.toPx() },
                    with(density) { segW.toPx() }).roundToInt(), 0) }
            .width(segW).height(48.dp).clip(RoundedCornerShape(14.dp))
            .background(LuminaDesign.AccentGradient)
            .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(14.dp)))
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val isSel = i == selected
                Box(
                    Modifier.weight(1f).height(48.dp)
                        .pressScale { onSelect(i) }
                        .semantics { contentDescription = "$descriptionPrefix $label" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontSize = 12.5.sp, maxLines = 1,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isSel) Color.White else Muted)
                }
            }
        }
    }
}

/** Bottom navigation: floating glass bar, animated pill, icon micro-motion. */
@Composable
fun BottomNav(current: Tab, onSelect: (Tab) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding()
        .padding(horizontal = 12.dp, vertical = 7.dp)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(
                    Color(0xFF1B1F4D).copy(alpha = 0.94f),
                    Color(0xFF0A2436).copy(alpha = 0.94f))))
                .border(1.dp, Brush.linearGradient(listOf(
                    Color.White.copy(alpha = 0.30f), Accent.copy(alpha = 0.25f),
                    Accent2.copy(alpha = 0.30f))), RoundedCornerShape(28.dp))
                .padding(6.dp),
        ) {
            val segW = PillLayout.segmentWidth(maxWidth, Tab.entries.size)
            val density = LocalDensity.current
            val target = with(density) { (segW * current.ordinal).toPx() }
            val offsetPx by animateFloatAsState(target,
                spring(dampingRatio = 0.68f, stiffness = 380f), label = "navPill")
            Box(Modifier.offset { IntOffset(
                    PillLayout.clampedOffsetPx(offsetPx,
                        with(density) { maxWidth.toPx() },
                        with(density) { segW.toPx() }).roundToInt(), 0) }
                .semantics { contentDescription = "Nav selection pill" }
                .width(segW).height(54.dp).clip(RoundedCornerShape(23.dp))
                .background(LuminaDesign.AccentGradient)
                .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(23.dp)))
            Row(Modifier.fillMaxWidth()) {
                Tab.entries.forEach { tab ->
                    val selected = tab == current
                    val iconScale by animateFloatAsState(if (selected) 1.14f else 1f,
                        spring(dampingRatio = 0.5f, stiffness = 460f), label = "navIcon")
                    Column(
                        Modifier.weight(1f).height(54.dp)
                            .pressScale { onSelect(tab) }
                            .semantics { contentDescription = "Tab ${tab.label}" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(painterResource(tab.iconRes), null,
                            tint = if (selected) Color.White else Muted,
                            modifier = Modifier.size(23.dp).graphicsLayer {
                                scaleX = iconScale; scaleY = iconScale
                                translationY = if (selected) -2f else 0f
                            })
                        Spacer(Modifier.height(3.dp))
                        Text(tab.label, fontSize = 11.sp, maxLines = 1,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else Muted)
                    }
                }
            }
        }
    }
}

/**
 * Both-edges swipe-back container: left edge swipes rightward, right edge
 * swipes leftward; finger-follow translation + slight scale,
 * a back pill grows in from the edge, release past threshold/fling commits,
 * otherwise springs back. Only touches starting in the 28dp edge zone are
 * claimed (Initial pass), so sliders, brush, crop and sticker drags in the
 * content are never fought.
 */
@Composable
fun SwipeBackContainer(
    enabled: Boolean,
    onBack: () -> Unit,
    testOffsetPx: Float? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val edgePx = with(density) { SwipeBackLogic.EDGE_DP.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shown = testOffsetPx ?: offset.value

    Box(
        Modifier.fillMaxSize()
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val slop = viewConfiguration.touchSlop
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent(PointerEventPass.Initial)
                            .changes.firstOrNull { it.pressed } ?: continue
                        val direction = SwipeBackLogic.edgeDirection(
                            down.position.x, size.width.toFloat(), edgePx)
                        if (direction == 0) continue
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var dx = 0f; var dy = 0f; var claimed = false; var up = false
                        while (!up) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) { up = true; break }
                            val delta = change.positionChange()
                            dx += delta.x; dy += delta.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!claimed && SwipeBackLogic.isHorizontalIntent(dx, dy, slop, direction)) {
                                claimed = true
                            }
                            if (claimed) {
                                change.consume()
                                scope.launch {
                                    offset.snapTo(if (direction > 0) dx.coerceAtLeast(0f)
                                        else dx.coerceAtMost(0f))
                                }
                            } else if (abs(dy) > slop && abs(dy) > abs(dx)) {
                                break // vertical scroll wins; stop tracking
                            }
                        }
                        if (claimed) {
                            val velocity = tracker.calculateVelocity().x
                            if (SwipeBackLogic.shouldCommit(dx, velocity, size.width.toFloat(), direction)) {
                                scope.launch {
                                    offset.animateTo(direction * size.width.toFloat(),
                                        spring(dampingRatio = 0.9f, stiffness = 380f))
                                    onBack()
                                    offset.snapTo(0f)
                                }
                            } else {
                                scope.launch {
                                    offset.animateTo(0f,
                                        spring(dampingRatio = 0.62f, stiffness = 420f))
                                }
                            }
                        }
                    }
                }
            },
    ) {
        // Back pill that grows in as the finger travels.
        val progress = SwipeBackLogic.progress(shown, 1000f)
        if (abs(shown) > 4f) {
            Box(
                Modifier.align(if (shown >= 0f) Alignment.CenterStart else Alignment.CenterEnd)
                    .offset { IntOffset(((shown * 0.35f) +
                        (if (shown >= 0f) -30f else 30f)).roundToInt(), 0) }
                    .size(52.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Accent, Accent2)))
                    .graphicsLayer { alpha = (progress * 3f).coerceIn(0f, 1f) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_back), null, tint = Color.White,
                    modifier = Modifier.size(24.dp)
                        .graphicsLayer { if (shown < 0f) scaleX = -1f })
            }
        }
        Box(
            Modifier.fillMaxSize()
                .offset { IntOffset(shown.roundToInt(), 0) }
                .graphicsLayer {
                    val p = SwipeBackLogic.progress(shown, size.width)
                    val s = 1f - 0.045f * p
                    scaleX = s; scaleY = s
                }
                .shadow(if (abs(shown) > 4f) 24.dp else 0.dp, RoundedCornerShape(28.dp)),
        ) { content() }
    }
}

/**
 * Add-photo from any tab: applying a photo changes ONLY the wallpaper
 * (source -> Photo). Effects, filters, stickers, pet, text and clock
 * settings are never touched; cancelling the picker changes nothing.
 */
object PhotoApply {
    fun applied(settings: LuminaSettings): LuminaSettings =
        // New picture = nothing selected yet: completely still until
        // he marks a Wiggle area (or explicitly chooses Full image).
        settings.copy(wallpaperId = "custom", wallpaperSource = 0,
            effectArea = 1, mediaRev = settings.mediaRev + 1)
    fun cancelled(settings: LuminaSettings): LuminaSettings = settings
}
