package com.shahriar.lumina

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlinx.coroutines.launch

/** Flip Cards render state: current/next photo + transition progress. */
class FlipState {
    var index by mutableIntStateOf(0)
    var nextIndex by mutableIntStateOf(-1)
    var progress by mutableFloatStateOf(0f)
    var direction by mutableIntStateOf(1)
    var bitmaps by mutableStateOf<List<Bitmap>>(emptyList())
    val current: Bitmap? get() = bitmaps.getOrNull(index)
    val next: Bitmap? get() = if (nextIndex >= 0) bitmaps.getOrNull(nextIndex) else null
}

/**
 * Tilt left/right past the threshold flips to the next/previous photo.
 * Threshold/cooldown/order live in pure [FlipLogic] (unit-tested).
 */
@Composable
fun rememberFlip(settings: LuminaSettings, tilt: TiltSnapshot): FlipState {
    val context = LocalContext.current
    val state = remember { FlipState() }
    LaunchedEffect(settings.wallpaperSource, settings.flipCount, settings.mediaRev) {
        state.bitmaps = if (settings.wallpaperSource == 1) {
            (0 until WallpaperStore.flipCount(context))
                .mapNotNull { WallpaperStore.flipBitmap(context, it) }
        } else emptyList()
        if (state.index >= state.bitmaps.size) state.index = 0
    }
    LaunchedEffect(settings.wallpaperSource, settings.flipCount, settings.mediaRev, settings.tiltEnabled) {
        if (settings.wallpaperSource != 1 || !settings.tiltEnabled) return@LaunchedEffect
        val logic = FlipLogic(WallpaperStore.flipCount(context))
        logic.setIndex(state.index)
        val anim = Animatable(0f)
        var last = 0L
        while (true) {
            withFrameNanos { frame ->
                val dt = if (last == 0L) 0.016f
                    else ((frame - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                last = frame
                val dir = logic.onTilt(tilt.tiltX, dt, animating = state.nextIndex >= 0)
                if (dir != 0) {
                    state.direction = dir
                    state.nextIndex = logic.index
                    launch {
                        anim.snapTo(0f)
                        anim.animateTo(1f, tween(560)) { state.progress = value }
                        state.index = logic.index
                        state.nextIndex = -1
                        state.progress = 0f
                    }
                }
            }
        }
    }
    return state
}

/**
 * Video wallpaper: muted looping MediaPlayer on a TextureView, centre-crop.
 * Pauses when the host pauses or [visible] goes false; released on dispose.
 * Battery note is shown in the UI where the user picks a video.
 */
@Composable
fun VideoWallpaper(modifier: Modifier = Modifier, visible: Boolean = true, parallaxX: Float = 0f, rev: Long = 0) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var textureView by remember { mutableStateOf<TextureView?>(null) }

    fun applyCrop(view: TextureView, videoW: Int, videoH: Int) {
        if (view.width == 0 || view.height == 0 || videoW == 0 || videoH == 0) return
        val scale = maxOf(view.width.toFloat() / videoW, view.height.toFloat() / videoH)
        val matrix = Matrix()
        matrix.setScale(videoW * scale / view.width, videoH * scale / view.height,
            view.width / 2f, view.height / 2f)
        view.setTransform(matrix)
    }

    // key(rev): replacing the video rebuilds the player in place.
    androidx.compose.runtime.key(rev) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).also { view ->
                textureView = view
                view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, w: Int, h: Int) {
                        val file = WallpaperStore.videoFile(ctx)
                        if (!file.exists()) return
                        runCatching {
                            val mp = MediaPlayer()
                            mp.setDataSource(file.absolutePath)
                            mp.setSurface(android.view.Surface(surface))
                            mp.isLooping = true
                            mp.setVolume(0f, 0f)
                            mp.setOnVideoSizeChangedListener { _, vw, vh -> applyCrop(view, vw, vh) }
                            mp.setOnPreparedListener {
                                applyCrop(view, it.videoWidth, it.videoHeight)
                                if (visible) it.start()
                            }
                            mp.prepareAsync()
                            player = mp
                        }
                    }
                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, w: Int, h: Int) {
                        player?.let { applyCrop(view, it.videoWidth, it.videoHeight) }
                    }
                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        player?.let { runCatching { it.stop() }; it.release() }
                        player = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                }
            }
        },
        update = { view ->
            view.translationX = parallaxX
            val mp = player ?: return@AndroidView
            runCatching {
                if (visible && !mp.isPlaying) mp.start()
                if (!visible && mp.isPlaying) mp.pause()
            }
        },
    )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { player?.pause() }
                Lifecycle.Event.ON_RESUME -> if (visible) runCatching { player?.start() }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player?.let { runCatching { it.stop() }; it.release() }
            player = null
        }
    }
}
