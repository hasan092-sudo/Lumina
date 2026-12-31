package com.shahriar.lumina

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lumina v1.3 design identity — "liquid glass at night".
 * One palette, one radius/spacing scale, spring motion everywhere.
 * The logo mark drawn here is the interim in-app mark; the launcher icon
 * pipeline (tools/make-icons.py) drops Shahriar's chosen art into the
 * adaptive icon + drawable-nodpi/lumina_logo.png without code changes.
 */
object LuminaDesign {
    val BgTop = Color(0xFF0D1030)
    val BgMid = Color(0xFF05060F)
    val BgBottom = Color(0xFF04141F)
    val Card = Color(0xFF141735)
    val CardInner = Color(0xFF1D2148)
    val Violet = Color(0xFF8B7CFF)
    val VioletDeep = Color(0xFF6D5DF6)
    val Cyan = Color(0xFF22D3EE)
    val Rose = Color(0xFFF472B6)
    val TextMuted = Color(0xFFB3B7D4)
    val Hairline = Color.White.copy(alpha = 0.10f)
    val AccentGradient = Brush.linearGradient(listOf(Violet, Cyan))
    val CardGradient = Brush.linearGradient(
        listOf(Color(0xFF1A1E47), Color(0xFF10122B)))
    val RadiusCard = 26.dp
    val RadiusInner = 19.dp
}

/** True when the user turned system animations off — we respect it. */
@Composable
fun animationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }.getOrDefault(true)
    }
}

/** Aurora night background: designed, never flat black. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    val enabled = animationsEnabled()
    val drift = if (enabled) {
        val t = rememberInfiniteTransition(label = "aurora")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(
            tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
        v
    } else 0.5f
    Canvas(modifier.fillMaxSize()
        .background(Brush.verticalGradient(
            listOf(LuminaDesign.BgTop, LuminaDesign.BgMid, LuminaDesign.BgBottom)))) {
        val w = size.width; val h = size.height
        fun orb(cx: Float, cy: Float, r: Float, color: Color, a: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(color.copy(alpha = a), Color.Transparent),
                    center = Offset(cx, cy), radius = r),
                radius = r, center = Offset(cx, cy))
        }
        orb(w * (0.12f + 0.10f * drift), h * 0.02f, w * 0.85f, LuminaDesign.VioletDeep, 0.34f)
        orb(w * (0.95f - 0.08f * drift), h * 0.30f, w * 0.70f, LuminaDesign.Cyan, 0.16f)
        orb(w * 0.85f, h * 0.92f, w * 0.80f, Color(0xFF0E7490), 0.22f)
        orb(w * 0.05f, h * 0.78f, w * 0.55f, LuminaDesign.Rose, 0.10f)
        // faint star dust
        val stars = listOf(
            0.16f to 0.12f, 0.82f to 0.08f, 0.64f to 0.20f, 0.30f to 0.34f,
            0.90f to 0.46f, 0.10f to 0.55f, 0.52f to 0.62f, 0.76f to 0.74f)
        stars.forEachIndexed { i, (fx, fy) ->
            drawCircle(Color.White.copy(alpha = 0.10f + 0.08f * ((i + drift) % 1f)),
                radius = 1.6f + (i % 3), center = Offset(w * fx, h * fy))
        }
    }
}

/** Press-scale feedback used on every tappable surface (spring, consistent). */
@Composable
fun Modifier.pressScale(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(dampingRatio = 0.55f, stiffness = 520f), label = "press")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null) { onClick() }
}

/** Staggered spring entrance for section cards (index = serial order). */
@Composable
fun Entrance(index: Int, content: @Composable () -> Unit) {
    val enabled = animationsEnabled()
    val p = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enabled) {
            delay(45L * index)
            p.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 260f))
        }
    }
    Box(Modifier.graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * 34f
        val s = 0.985f + 0.015f * p.value
        scaleX = s; scaleY = s
    }) { content() }
}

/**
 * The Lumina mark — Shahriar's chosen art (option 6): glass bird/wave
 * spiral clock, violet to cyan. Shipped as drawable-nodpi/lumina_logo.png
 * (transparent cutout from tools/make-icons.py); shine sweeps over it on
 * the splash.
 */
@Composable
fun LogoMark(modifier: Modifier = Modifier, shine: Float = -1f) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(
                listOf(LuminaDesign.Violet.copy(alpha = 0.40f), Color.Transparent),
                center = center, radius = size.minDimension * 0.52f),
                radius = size.minDimension * 0.52f, center = center)
        }
        Image(painterResource(R.drawable.lumina_logo), contentDescription = "Lumina logo",
            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        if (shine in 0f..1f) {
            Canvas(Modifier.fillMaxSize()) {
                val sx = -size.width * 0.3f + shine * size.width * 1.6f
                val band = Path().apply {
                    moveTo(sx - size.width * 0.16f, size.height)
                    lineTo(sx + size.width * 0.10f, 0f)
                    lineTo(sx + size.width * 0.30f, 0f)
                    lineTo(sx + size.width * 0.04f, size.height)
                    close()
                }
                clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(
                    center.x - size.minDimension * 0.5f, center.y - size.minDimension * 0.5f,
                    center.x + size.minDimension * 0.5f, center.y + size.minDimension * 0.5f)) }) {
                drawPath(band, Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                    start = Offset(sx - size.width * 0.16f, size.height),
                    end = Offset(sx + size.width * 0.30f, 0f)))
                }
            }
        }
    }
}

/** Splash: logo springs in, shine sweeps the glass, wordmark rises, fades. */
@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val enabled = animationsEnabled()
    var gone by remember { mutableStateOf(false) }
    val scale = remember { Animatable(if (enabled) 0.72f else 1f) }
    val alpha = remember { Animatable(1f) }
    val shine = remember { Animatable(-1f) }
    val rise = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enabled) {
            kotlinx.coroutines.coroutineScope {
                launch { scale.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 210f)) }
                launch { delay(160)
                    rise.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 300f)) }
                launch { delay(240); shine.snapTo(0f)
                    shine.animateTo(1f, tween(560, easing = FastOutSlowInEasing)) }
            }
            delay(180)
            alpha.animateTo(0f, tween(320))
        }
        gone = true; onDone()
    }
    if (!gone) {
        Box(Modifier.fillMaxSize().alpha(alpha.value), contentAlignment = Alignment.Center) {
            AuroraBackground()
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LogoMark(Modifier.size(196.dp).graphicsLayer {
                    scaleX = scale.value; scaleY = scale.value
                }, shine = shine.value)
                Spacer(Modifier.height(10.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        this.alpha = rise.value
                        translationY = (1f - rise.value) * 26f
                    }) {
                    Text("Lumina", fontSize = 40.sp, fontWeight = FontWeight.Bold,
                        color = Color.White, letterSpacing = 1.sp)
                    Text("LIQUID GLASS LOCK CLOCK", fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, color = LuminaDesign.TextMuted,
                        letterSpacing = 3.sp)
                }
            }
        }
    }
}

/** Premium gradient primary button with press spring. */
@Composable
fun GradientButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(modifier.height(50.dp).clip(RoundedCornerShape(19.dp))
        .background(LuminaDesign.AccentGradient)
        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(19.dp))
        .pressScale(onClick)
        .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center) {
        if (icon != null) { icon(); Spacer(Modifier.size(10.dp)) }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

/** Aurora backdrop as a modifier (screenshots / splash surfaces). */
@Composable
fun Modifier.androidxBackground(): Modifier =
    this.background(Brush.verticalGradient(
        listOf(LuminaDesign.BgTop, LuminaDesign.BgMid, LuminaDesign.BgBottom)))
