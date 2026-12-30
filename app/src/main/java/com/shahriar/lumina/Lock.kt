package com.shahriar.lumina

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.roundToInt

class LockActivity : ComponentActivity() {
    private var preview = false
    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> finish()   // phone unlocked behind us
                Intent.ACTION_SCREEN_OFF -> finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preview = intent.getBooleanExtra(EXTRA_PREVIEW, false) || intent.getBooleanExtra(EXTRA_SIMULATION, false)
        val simulation = intent.getBooleanExtra(EXTRA_SIMULATION, false)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true); setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        registerReceiver(systemReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_OFF)
        })
        val settings = SettingsStore(this).load()
        setContent {
            LuminaTheme {
                if (simulation) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        LockScreen(settings = settings, onDismiss = { finish() },
                            onShortcut = { openShortcut(it) }, startExpanded = true)
                        androidx.compose.material3.Text(
                            "Preview — tilt your device",
                            color = Color.White, fontSize = 15.sp,
                            modifier = Modifier.align(Alignment.TopCenter)
                                .padding(top = 54.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                .padding(horizontal = 16.dp, vertical = 8.dp))
                        Box(Modifier.align(Alignment.TopEnd).padding(top = 44.dp, end = 20.dp)
                            .size(52.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                            .clickable { finish() }
                            .semantics { contentDescription = "Close preview" },
                            contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Text("✕", color = Color.White, fontSize = 20.sp)
                        }
                    }
                } else {
                    LockScreen(
                        settings = settings,
                        onDismiss = { dismissToSystemLock() },
                        onShortcut = { openShortcut(it) },
                    )
                }
            }
        }
        // Do not hold the screen forever: close quietly after 90 s untouched.
        window.decorView.postDelayed({ if (!isFinishing) finish() }, 90_000)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(systemReceiver) }
        super.onDestroy()
    }

    private fun dismissToSystemLock() {
        if (preview) { finish(); return }
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && km.isKeyguardLocked) {
            // Ask Android to show its own PIN/fingerprint prompt — Lumina
            // never replaces the phone's real lock.
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { finish() }
                override fun onDismissCancelled() { /* stay; user can swipe again */ }
                override fun onDismissError() { finish() }
            })
        } else finish()
    }

    private fun openShortcut(which: String) {
        val intent = when (which) {
            "phone" -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
            else -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        }
        runCatching { startActivity(intent) }
            .onFailure {
                val fallback = if (which == "camera") Intent("android.media.action.STILL_IMAGE_CAMERA") else null
                if (fallback == null || runCatching { startActivity(fallback) }.isFailure) {
                    Toast.makeText(this, "No app found for this shortcut", Toast.LENGTH_SHORT).show()
                }
            }
    }

    companion object { const val EXTRA_PREVIEW = "preview"; const val EXTRA_SIMULATION = "simulation" }
}

/**
 * Full lock-clock experience: AOD-style intro -> spring expansion into the
 * huge glass clock -> swipe up / tap ring to dismiss.
 * [fixedTime] is used by screenshot tests for a deterministic render.
 */
@Composable
fun LockScreen(
    settings: LuminaSettings,
    onDismiss: () -> Unit,
    onShortcut: (String) -> Unit,
    fixedTime: LocalDateTime? = null,
    startExpanded: Boolean = false,
) {
    val context = LocalContext.current
    val wallpaper = remember(settings.wallpaperId) { WallpaperStore.bitmap(context, settings) }
    val mask = remember(settings.wallpaperId, settings.effectArea) {
        if (settings.effectArea == 1) WallpaperStore.loadMask(context, settings.wallpaperId) else null
    }
    val tilt = rememberTilt(settings.tiltEnabled, settings.dynamicEffect != 0)
    val blurred = remember(settings.wallpaperId, settings.blur) { WallpaperStore.blurred(context, settings) }
    var now by remember { mutableStateOf(fixedTime ?: LocalDateTime.now()) }
    LaunchedEffect(fixedTime) {
        if (fixedTime != null) return@LaunchedEffect
        while (true) {
            now = LocalDateTime.now()
            delay(ClockFormat.msToNextMinute(now))
        }
    }

    val progress = remember { Animatable(if (startExpanded || !settings.aodIntro) 1f else 0f) }
    val sweep = remember { Animatable(-1f) }
    val dragY = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    var dismissing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    fun dismiss() {
        if (dismissing) return
        dismissing = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            launch { dragY.animateTo(-1400f, spring(dampingRatio = 0.9f, stiffness = 260f)) }
            exitAlpha.animateTo(0f, tween(280))
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        if (!startExpanded && settings.aodIntro) {
            delay((650 / settings.animSpeed).toLong())
        }
        if (progress.value < 1f) {
            progress.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 95f * settings.animSpeed))
        }
        if (settings.lightSweep) {
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween((950 / settings.animSpeed).toInt()))
            sweep.snapTo(-1f)
        }
    }

    var heightPx by remember { mutableFloatStateOf(2000f) }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .alpha(exitAlpha.value)
            .offset { IntOffset(0, dragY.value.roundToInt()) }
            .pointerInput(Unit) {
                heightPx = size.height.toFloat()
                val tracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().y
                        if (GestureLogic.shouldDismiss(dragY.value, heightPx, velocity)) dismiss()
                        else scope.launch {
                            dragY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 320f))
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 320f)) }
                    },
                ) { change, dragAmount ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    scope.launch {
                        dragY.snapTo(GestureLogic.resisted(dragY.value + dragAmount, heightPx))
                    }
                }
            }
    ) {
        GlassClock(
            settings = settings, wallpaper = wallpaper, blurred = blurred,
            timeText = ClockFormat.time(now, settings.hour24),
            dateText = if (settings.showDate) ClockFormat.date(now, long = true) else null,
            amPm = if (settings.hour24) null else ClockFormat.amPm(now.hour),
            progress = progress.value, sweep = sweep.value,
            modifier = Modifier.fillMaxSize(),
            tiltX = tilt.tiltX, tiltY = tilt.tiltY, impulse = tilt.impulse,
            phase = tilt.phase, mask = mask,
        )

        val chromeAlpha = ((progress.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
        // Fingerprint ring: tap to go to the phone's own unlock.
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 118.dp)
                .size(72.dp).alpha(chromeAlpha)
                .clip(CircleShape)
                .border(1.6.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                .background(Color.White.copy(alpha = 0.08f), CircleShape)
                .clickable { dismiss() }
                .semantics { contentDescription = "Unlock" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_fingerprint), contentDescription = null,
                tint = Color.White, modifier = Modifier.size(36.dp))
        }

        if (settings.shortcuts) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxSize()
                    .padding(horizontal = 34.dp, vertical = 40.dp).alpha(chromeAlpha),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                ShortcutButton(R.drawable.ic_phone, "Phone") { onShortcut("phone") }
                ShortcutButton(R.drawable.ic_camera, "Camera") { onShortcut("camera") }
            }
        }
        // Swipe hint bar
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                .size(width = 134.dp, height = 5.dp).alpha(chromeAlpha * 0.9f)
                .clip(CircleShape).background(Color.White.copy(alpha = 0.85f))
        )
    }
    DisposableEffect(Unit) { onDispose { } }
    @Suppress("UNUSED_EXPRESSION") density
}

@Composable
private fun ShortcutButton(iconRes: Int, label: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.size(58.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.38f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), contentDescription = null, tint = Color.White, modifier = Modifier.size(27.dp))
    }
}
