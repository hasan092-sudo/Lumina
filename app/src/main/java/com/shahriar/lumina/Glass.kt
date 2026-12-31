package com.shahriar.lumina

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/** Built-in original wallpapers, generated in code — no copyrighted images. */
data class BuiltinWallpaper(val id: String, val name: String, val top: Int, val mid: Int, val bottom: Int, val glows: List<Triple<Float, Float, Int>>)

val BUILTIN_WALLPAPERS = listOf(
    BuiltinWallpaper("aurora", "Aurora Violet", 0xFF12082E.toInt(), 0xFF3B1D8F.toInt(), 0xFF0A2A4A.toInt(),
        listOf(Triple(0.25f, 0.30f, 0xFF7C3AED.toInt()), Triple(0.80f, 0.55f, 0xFF06B6D4.toInt()), Triple(0.55f, 0.85f, 0xFFDB2777.toInt()))),
    BuiltinWallpaper("ember", "Ember Dusk", 0xFF1A0505.toInt(), 0xFF7C1D12.toInt(), 0xFF2A0A2E.toInt(),
        listOf(Triple(0.75f, 0.25f, 0xFFF97316.toInt()), Triple(0.20f, 0.60f, 0xFFDC2626.toInt()), Triple(0.60f, 0.90f, 0xFFF59E0B.toInt()))),
    BuiltinWallpaper("ocean", "Deep Ocean", 0xFF02131F.toInt(), 0xFF065A7A.toInt(), 0xFF031B2E.toInt(),
        listOf(Triple(0.30f, 0.25f, 0xFF22D3EE.toInt()), Triple(0.85f, 0.65f, 0xFF2563EB.toInt()), Triple(0.45f, 0.88f, 0xFF2DD4BF.toInt()))),
    BuiltinWallpaper("rose", "Rose Nebula", 0xFF1E0518.toInt(), 0xFF831843.toInt(), 0xFF1E1B4B.toInt(),
        listOf(Triple(0.70f, 0.30f, 0xFFF472B6.toInt()), Triple(0.15f, 0.55f, 0xFFA855F7.toInt()), Triple(0.55f, 0.85f, 0xFFFB7185.toInt()))),
    BuiltinWallpaper("graphite", "Graphite Glow", 0xFF0A0A0C.toInt(), 0xFF26262E.toInt(), 0xFF050507.toInt(),
        listOf(Triple(0.50f, 0.35f, 0xFF9CA3AF.toInt()), Triple(0.85f, 0.80f, 0xFF4B5563.toInt()), Triple(0.15f, 0.75f, 0xFF6B7280.toInt()))),
    BuiltinWallpaper("floral-dawn", "Floral Dawn", 0xFF2A0A1E.toInt(), 0xFF8A2A5B.toInt(), 0xFF1E3A2A.toInt(),
        listOf(Triple(0.30f, 0.35f, 0xFFF9A8D4.toInt()), Triple(0.78f, 0.62f, 0xFFFDBA74.toInt()), Triple(0.55f, 0.88f, 0xFF86EFAC.toInt()))),
    BuiltinWallpaper("floral-dusk", "Floral Dusk", 0xFF12082E.toInt(), 0xFF5B21B6.toInt(), 0xFF0F2A1E.toInt(),
        listOf(Triple(0.72f, 0.30f, 0xFFC4B5FD.toInt()), Triple(0.22f, 0.66f, 0xFFF472B6.toInt()), Triple(0.60f, 0.90f, 0xFF5EEAD4.toInt()))),
    BuiltinWallpaper("forest", "Emerald Mist", 0xFF02120B.toInt(), 0xFF065F46.toInt(), 0xFF022C22.toInt(),
        listOf(Triple(0.25f, 0.30f, 0xFF34D399.toInt()), Triple(0.80f, 0.60f, 0xFFA3E635.toInt()), Triple(0.50f, 0.88f, 0xFF0D9488.toInt()))),
)

object WallpaperStore {
    @Volatile private var cacheKey: String? = null
    @Volatile private var cacheBitmap: Bitmap? = null
    @Volatile private var blurKey: String? = null
    @Volatile private var blurBitmap: Bitmap? = null

    fun customFile(context: Context) = File(context.filesDir, "wallpaper.jpg")

    /** Drop cached display bitmaps (low memory / safe mode). Refs only:
     *  a surface may still be drawing them, so never recycle here. */
    @Synchronized
    fun clearCaches() {
        cacheKey = null; cacheBitmap = null; blurKey = null; blurBitmap = null
    }

    /** True if [file] is a decodable image (header + tiny decode). */
    internal fun isReadableImage(file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            // Header alone can lie (truncated file): tiny decode must work.
            return runCatching {
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
                    inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, 64, 64)
                })?.recycle() != null
            }.getOrDefault(false)
        }
        if (android.os.Build.VERSION.SDK_INT < 28) return false
        return runCatching {
            android.graphics.ImageDecoder.decodeBitmap(
                android.graphics.ImageDecoder.createSource(file)) { d, info, _ ->
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSampleSize(sampleSizeFor(info.size.width, info.size.height, 64, 64))
            }.recycle(); true
        }.getOrDefault(false)
    }

    /**
     * Self-heal poisoned saved state (v2.5.3): a corrupt/truncated saved
     * picture or mask from a previous crash must not crash every fresh
     * launch/tap. Quarantine bad files, reset a dangling "custom"
     * wallpaper to a built-in, clear caches. His install recovers on
     * upgrade without clearing data. Never throws.
     */
    @Synchronized
    fun selfHeal(context: Context): Boolean {
        var healed = false
        runCatching {
            val cf = customFile(context)
            if (cf.exists() && !isReadableImage(cf)) {
                val bad = File(cf.parentFile, cf.name + ".bad-" + System.currentTimeMillis())
                if (!cf.renameTo(bad)) cf.delete()
                healed = true
            }
            // Corrupt/oversized masks for any wallpaper.
            context.filesDir.listFiles { f -> f.name.startsWith("mask_") }?.forEach { f ->
                val ok = f.length() in 1..4_000_000 && runCatching {
                    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, b)
                    b.outWidth == MaskLogic.MASK_W && b.outHeight == MaskLogic.MASK_H
                }.getOrDefault(false)
                if (!ok) { f.delete(); healed = true }
            }
            // Leftover temps from killed processes — but ONLY stale ones:
            // deleting a fresh .tmp killed an in-progress import/mask save
            // when the wallpaper engine started mid-import.
            val staleBefore = System.currentTimeMillis() - 10 * 60 * 1000L
            context.filesDir.listFiles { f -> f.name.contains(".tmp") }
                ?.filter { it.lastModified() < staleBefore }
                ?.forEach { it.delete() }
            // Quarantined files must not accumulate forever.
            context.filesDir.listFiles { f -> f.name.contains(".bad-") }
                ?.forEach { it.delete() }
            if (healed) {
                cacheKey = null; cacheBitmap = null; blurKey = null; blurBitmap = null
                val store = SettingsStore(context)
                val s = store.load()
                if (s.wallpaperId == "custom" && !cf.exists())
                    store.save(s.copy(wallpaperId = "aurora", mediaRev = s.mediaRev + 1))
            }
        }
        return healed
    }

    /** Brush mask per wallpaper (PNG alpha), persisted in private storage. */
    fun maskFile(context: Context, wallpaperId: String) =
        File(context.filesDir, "mask_" + wallpaperId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".png")

    fun loadMask(context: Context, wallpaperId: String): Bitmap {
        // Guarded: a corrupt/oversized mask file must never crash load.
        runCatching {
            val f = maskFile(context, wallpaperId)
            if (f.exists() && f.length() in 1..4_000_000) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, bounds)
                if (bounds.outWidth == MaskLogic.MASK_W && bounds.outHeight == MaskLogic.MASK_H) {
                    BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
                }
            }
        }
        return Bitmap.createBitmap(MaskLogic.MASK_W, MaskLogic.MASK_H, Bitmap.Config.ARGB_8888)
    }

    /** Decode a file capped to [maxW]x[maxH] (sampled) — a huge saved
     * photo/video frame decoded full-size was an OOM crash on load. */
    /** Power-of-two sample so a [w]x[h] image decodes within the cap. */
    internal fun sampleSizeFor(w: Int, h: Int, maxW: Int = 1440, maxH: Int = 2560): Int {
        if (w <= 0 || h <= 0) return 1
        var sample = 1
        // Cap: a corrupt header claiming gigantic dimensions must not
        // overflow sample into a negative infinite loop.
        while (sample < 128 && (w / sample > maxW || h / sample > maxH)) sample *= 2
        return sample
    }

    /** Exact-fit downscale (sampled decode can still overshoot the cap). */
    internal fun fitWithin(bmp: Bitmap, maxW: Int = 1440, maxH: Int = 2560): Bitmap {
        if (bmp.width <= maxW && bmp.height <= maxH) return bmp
        val scale = min(maxW.toFloat() / bmp.width, maxH.toFloat() / bmp.height)
        val out = Bitmap.createScaledBitmap(bmp,
            max(1, (bmp.width * scale).toInt()), max(1, (bmp.height * scale).toInt()), true)
        if (out !== bmp) bmp.recycle()
        return out
    }

    internal fun decodeCapped(file: File, maxW: Int = 1440, maxH: Int = 2560): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // HEIC/HEIF original: display-decode via ImageDecoder.
            if (android.os.Build.VERSION.SDK_INT < 28) return null
            var s = 1
            while (s <= 128) {
                try {
                    val bmp = android.graphics.ImageDecoder.decodeBitmap(
                        android.graphics.ImageDecoder.createSource(file)) { decoder, info, _ ->
                        decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.setTargetSampleSize(
                            max(s, sampleSizeFor(info.size.width, info.size.height, maxW, maxH)))
                    }
                    return fitWithin(bmp, maxW, maxH)
                } catch (e: OutOfMemoryError) { s *= 2 }
                catch (e: Throwable) { return null }
            }
            return null
        }
        var sample = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxW, maxH)
        // OOM-safe: keep doubling the sample until it fits in memory.
        while (sample <= 128) {
            try {
                val bmp = BitmapFactory.decodeFile(file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
                return fitWithin(exifRotatedFile(file, bmp), maxW, maxH)
            } catch (e: OutOfMemoryError) { sample *= 2 }
            catch (e: Throwable) { return null }
        }
        return null
    }

    /** EXIF-rotate a display bitmap decoded from the stored original. */
    internal fun exifRotatedFile(file: File, bmp: Bitmap): Bitmap =
        runCatching {
            val exif = file.inputStream().use { android.media.ExifInterface(it) }
            val deg = when (exif.getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (deg == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height,
                android.graphics.Matrix().apply { postRotate(deg) }, true)
                .also { if (it !== bmp) bmp.recycle() }
        }.getOrDefault(bmp)

    /** Decode a picked image of ANY size/format capped to 1440x2560.
     * Primary: sampled BitmapFactory (JPEG/PNG/WebP) + manual EXIF.
     * Fallback: ImageDecoder (HEIC/HEIF and anything BitmapFactory
     * rejects — those used to be silently refused / crash upload). */
    internal fun decodeUriCapped(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = sampleSizeFor(bounds.outWidth, bounds.outHeight)
            while (sample <= 128) {
                try {
                    val bmp = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null,
                            BitmapFactory.Options().apply { inSampleSize = sample })
                    } ?: break
                    return fitWithin(exifRotated(context, uri, bmp))
                } catch (e: OutOfMemoryError) { sample *= 2 }
                catch (e: Throwable) { break }
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            var sample = 1
            while (sample <= 128) {
                try {
                    val source = android.graphics.ImageDecoder.createSource(
                        context.contentResolver, uri)
                    val bmp = android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.setTargetSampleSize(
                            max(sample, sampleSizeFor(info.size.width, info.size.height)))
                    }
                    return fitWithin(bmp)
                } catch (e: OutOfMemoryError) { sample *= 2 }
                catch (e: Throwable) { return null }
            }
        }
        return null
    }

    @Synchronized
    fun saveMask(context: Context, wallpaperId: String, mask: Bitmap) {
        // Atomic: write temp then rename, so an interrupted/concurrent
        // save can never leave a truncated PNG that breaks next load.
        runCatching {
            val target = maskFile(context, wallpaperId)
            val tmp = File(target.parentFile,
                target.name + "." + System.nanoTime() + ".tmp")
            FileOutputStream(tmp).use { mask.compress(Bitmap.CompressFormat.PNG, 100, it) }
            try {
                if (!tmp.renameTo(target)) tmp.copyTo(target, overwrite = true)
            } finally { tmp.delete() }
        }
    }

    /** Rotate per EXIF so portrait phone photos don't land sideways. */
    internal fun exifRotated(context: Context, uri: Uri, bmp: Bitmap): Bitmap =
        runCatching {
            val exif = context.contentResolver.openInputStream(uri)?.use {
                android.media.ExifInterface(it) } ?: return bmp
            val deg = when (exif.getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (deg == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height,
                android.graphics.Matrix().apply { postRotate(deg) }, true)
        }.getOrDefault(bmp)

    /** Copy a picked photo into app storage so it survives. The ORIGINAL
     * file is stored byte-for-byte — never shrunk, never recompressed,
     * quality identical whatever size he gives. Only display decoding
     * is sampled to screen resolution (decodeCapped), so a huge image
     * cannot OOM the editor/wallpaper. Any size/format; never throws.
     * Call OFF the main thread. (Photo-picker URIs are not persistable
     * — asking threw and the whole upload silently failed.) */
    // Serialized: repeat imports (2nd, 10th, after background/process
    // death) must never overlap on the same temp file or cache state.
    @Synchronized
    fun saveCustom(context: Context, uri: Uri): Boolean {
        // Validate it is a real image first (header only, no full decode),
        // so a corrupt/unsupported file gives an error, not a crash, and
        // the previous picture is left untouched.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // Formats BitmapFactory cannot read (HEIC/HEIF): verify via
            // ImageDecoder at a tiny sample instead of refusing the file.
            val ok = android.os.Build.VERSION.SDK_INT >= 28 && runCatching {
                val source = android.graphics.ImageDecoder.createSource(
                    context.contentResolver, uri)
                android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSampleSize(
                        sampleSizeFor(info.size.width, info.size.height, 64, 64))
                }.recycle()
                true
            }.getOrDefault(false)
            if (!ok) return false
        }
        return try {
            val target = customFile(context)
            // Unique temp per import: a leftover .tmp from a killed
            // process or an overlapping import can never collide.
            val tmp = File(target.parentFile,
                target.name + "." + System.nanoTime() + ".tmp")
            try {
                val input = context.contentResolver.openInputStream(uri) ?: return false
                input.use { inp ->
                    FileOutputStream(tmp).use { out -> inp.copyTo(out, 64 * 1024) }
                }
                if (tmp.length() == 0L) return false
                // Verify the copy itself is a readable image before it
                // replaces the good picture (truncated copy = refused).
                val check = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                runCatching { BitmapFactory.decodeFile(tmp.absolutePath, check) }
                if (check.outWidth <= 0 || check.outHeight <= 0) {
                    // HEIC/HEIF: BitmapFactory can't read the header.
                    val ok = android.os.Build.VERSION.SDK_INT >= 28 && runCatching {
                        android.graphics.ImageDecoder.decodeBitmap(
                            android.graphics.ImageDecoder.createSource(tmp)) { d, info, _ ->
                            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                            d.setTargetSampleSize(
                                sampleSizeFor(info.size.width, info.size.height, 64, 64))
                        }.recycle(); true
                    }.getOrDefault(false)
                    if (!ok) return false
                }
                // Header-only check accepted truncated files, which then
                // poisoned every later launch. Tiny decode must succeed.
                if (!isReadableImage(tmp)) return false
                if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true) }
                // A new picture must not inherit the previous picture's
                // brush mask (Wiggle in the wrong place / nowhere).
                runCatching { maskFile(context, "custom").delete() }
                // Drop cached display bitmaps so the next decode is fresh
                // and the old huge bitmap is freed before it (no recycle:
                // preview/wallpaper may still be drawing it).
                cacheKey = null; cacheBitmap = null
                blurKey = null; blurBitmap = null
                true
            } finally { tmp.delete() }
        } catch (e: Throwable) { false }
    }

    private fun cacheKeyFor(context: Context, settings: LuminaSettings): String {
        // mediaRev + length + mtime: a second import in the same
        // millisecond can never hit the previous picture's cache.
        val cf = customFile(context)
        return settings.wallpaperId + ":" + settings.generativeTheme + ":" + settings.variation +
            ":" + settings.mediaRev +
            ":" + (if (settings.wallpaperId == "custom") "${cf.length()}:${cf.lastModified()}" else "0")
    }

    /** Cached display bitmap if already decoded, else null (no decode). */
    fun peekCached(context: Context, settings: LuminaSettings): Bitmap? =
        cacheBitmap?.takeIf { cacheKey == cacheKeyFor(context, settings) }

    fun bitmap(context: Context, settings: LuminaSettings): Bitmap {
        val key = cacheKeyFor(context, settings)
        cacheBitmap?.let { if (cacheKey == key) return it }
        // Decode OUTSIDE the lock: the wallpaper engine decoding a huge
        // picture must never block the UI thread (recents-kill relaunch
        // with wallpaper running froze/died on this lock).
        synchronized(this) {
            cacheBitmap?.let { if (cacheKey == key) return it }
            // Free the old display bitmaps BEFORE decoding the new one:
            // holding both huge bitmaps (+blur) OOM-crashed repeat imports.
            cacheBitmap = null; cacheKey = null; blurBitmap = null; blurKey = null
        }
        var bmp = runCatching {
            when {
                settings.wallpaperId == "generative" -> Generative.generate(settings.generativeTheme)
                settings.wallpaperId == "custom" && customFile(context).exists() ->
                    // Stored original is untouched; display decode is
                    // sampled to screen size and EXIF-rotated here.
                    decodeCapped(customFile(context))
                        ?: generate(BUILTIN_WALLPAPERS[0])
                else -> generate(BUILTIN_WALLPAPERS.firstOrNull { it.id == settings.wallpaperId } ?: BUILTIN_WALLPAPERS[0])
            }
        }.getOrElse { generate(BUILTIN_WALLPAPERS[0]) }
        if (settings.variation > 0 && settings.wallpaperId != "custom")
            bmp = runCatching { hueShift(bmp, settings.variation * 45f) }.getOrDefault(bmp)
        synchronized(this) { cacheKey = key; cacheBitmap = bmp; blurKey = null }
        return bmp
    }

    /** Colour variation of built-in/generated art (hue rotation). */
    fun hueShift(src: Bitmap, degrees: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val cm = ColorMatrix().apply { setRotate(0, degrees); postConcat(ColorMatrix().apply { setRotate(1, degrees) }); postConcat(ColorMatrix().apply { setRotate(2, degrees) }) }
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    /** Frosted version: heavy downscale + box blur, cached — never blurred per frame. */
    @Synchronized
    fun blurred(context: Context, settings: LuminaSettings): Bitmap {
        val src = bitmap(context, settings)
        // Blur failure (OOM) falls back to the picture itself, never crash:
        // this runs in composition and in the wallpaper engine.
        return runCatching { blurredUnsafe(src, settings) }.getOrDefault(src)
    }

    private fun blurredUnsafe(src: Bitmap, settings: LuminaSettings): Bitmap {
        val key = cacheKey + ":" + settings.blur
        blurBitmap?.let { if (blurKey == key) return it }
        val scale = 0.16f - settings.blur * 0.11f          // 0.16 .. 0.05
        val w = max(24, (src.width * scale).toInt()); val h = max(24, (src.height * scale).toInt())
        var small = Bitmap.createScaledBitmap(src, w, h, true)
        val passes = 1 + (settings.blur * 3).toInt()
        repeat(passes) { small = boxBlur(small, 2) }
        blurKey = key; blurBitmap = small
        return small
    }

    private fun boxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h); val out = IntArray(w * h)
        fun pass(from: IntArray, to: IntArray, horizontal: Boolean) {
            for (y in 0 until h) for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0; var n = 0
                for (d in -radius..radius) {
                    val xx = if (horizontal) (x + d).coerceIn(0, w - 1) else x
                    val yy = if (horizontal) y else (y + d).coerceIn(0, h - 1)
                    val c = from[yy * w + xx]; r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++
                }
                to[y * w + x] = Color.rgb(r / n, g / n, b / n)
            }
        }
        pass(px, tmp, true); pass(tmp, out, false)
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /* ---- Flip Cards photos (flip_0.jpg .. flip_3.jpg) ---- */
    fun flipFile(context: Context, index: Int) = File(context.filesDir, "flip_$index.jpg")
    fun flipCount(context: Context): Int {
        var n = 0; while (n < 4 && flipFile(context, n).exists()) n++; return n
    }
    fun flipBitmap(context: Context, index: Int): Bitmap? =
        flipFile(context, index).takeIf { it.exists() }?.let { decodeCapped(it) }
    /** Append picked photos (max 4 total). Returns new count, or -1 on failure. */
    fun addFlipPhotos(context: Context, uris: List<Uri>): Int {
        var count = flipCount(context)
        for (uri in uris) {
            if (count >= 4) break
            val ok = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 2560) sample *= 2
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null,
                        BitmapFactory.Options().apply { inSampleSize = sample }) }
                    ?: return@runCatching false
                FileOutputStream(flipFile(context, count)).use {
                    exifRotated(context, uri, bmp).compress(Bitmap.CompressFormat.JPEG, 90, it) }
                true
            }.getOrDefault(false)
            if (ok) count++
        }
        return count
    }
    fun removeFlipPhoto(context: Context, index: Int): Int {
        val count = flipCount(context)
        if (index !in 0 until count) return count
        for (i in index until count - 1) {
            flipFile(context, i + 1).copyTo(flipFile(context, i), overwrite = true)
        }
        flipFile(context, count - 1).delete()
        return count - 1
    }
    fun moveFlipPhoto(context: Context, index: Int, delta: Int): Int {
        val count = flipCount(context)
        val target = index + delta
        if (index !in 0 until count || target !in 0 until count) return index
        val tmp = File(context.filesDir, "flip_tmp.jpg")
        flipFile(context, index).copyTo(tmp, overwrite = true)
        flipFile(context, target).copyTo(flipFile(context, index), overwrite = true)
        tmp.copyTo(flipFile(context, target), overwrite = true)
        tmp.delete()
        return target
    }

    /* ---- Video wallpaper ---- */
    fun videoFile(context: Context) = File(context.filesDir, "wallpaper.mp4")
    fun hasVideo(context: Context) = videoFile(context).exists() && videoFile(context).length() > 0
    /** Copy picked video in + extract a poster frame for glass refraction. */
    fun saveVideo(context: Context, uri: Uri): Boolean = runCatching {
        val input = context.contentResolver.openInputStream(uri) ?: return false
        FileOutputStream(videoFile(context)).use { out -> input.use { it.copyTo(out) } }
        val retriever = android.media.MediaMetadataRetriever()
        retriever.setDataSource(videoFile(context).absolutePath)
        val frame = retriever.getFrameAtTime(0)
        retriever.release()
        if (frame != null) {
            FileOutputStream(customFile(context)).use { frame.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            cacheKey = null; blurKey = null
        }
        true
    }.getOrDefault(false)

    fun generate(wp: BuiltinWallpaper, w: Int = 720, h: Int = 1280): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w * 0.3f, h.toFloat(),
                intArrayOf(wp.top, wp.mid, wp.bottom), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        wp.glows.forEach { (fx, fy, color) ->
            val r = w * 0.75f
            glow.shader = RadialGradient(w * fx, h * fy, r,
                intArrayOf(Color.argb(200, Color.red(color), Color.green(color), Color.blue(color)), Color.TRANSPARENT),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(w * fx, h * fy, r, glow)
        }
        // Fine diagonal light ribbons for depth (original, code-drawn).
        val ribbon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        for (i in 0..2) {
            ribbon.strokeWidth = 26f - i * 7f
            ribbon.color = Color.argb(38 - i * 9, 255, 255, 255)
            val p = Path().apply {
                moveTo(-w * 0.2f, h * (0.72f + i * 0.07f))
                cubicTo(w * 0.35f, h * (0.45f + i * 0.07f), w * 0.65f, h * (0.95f + i * 0.04f), w * 1.2f, h * (0.55f + i * 0.07f))
            }
            c.drawPath(p, ribbon)
        }
        if (wp.id.startsWith("floral")) {
            // Original code-drawn glowing flowers: layered petals + bright core.
            val petal = Paint(Paint.ANTI_ALIAS_FLAG)
            val flowers = listOf(
                Triple(0.28f, 0.36f, 0.16f), Triple(0.74f, 0.58f, 0.20f),
                Triple(0.45f, 0.80f, 0.13f), Triple(0.85f, 0.22f, 0.10f),
                Triple(0.15f, 0.68f, 0.11f))
            flowers.forEachIndexed { fi, (fx, fy, fr) ->
                val cx = w * fx; val cy = h * fy; val r = w * fr
                val base = wp.glows[fi % wp.glows.size].third
                for (layer in 2 downTo 0) {
                    val lr = r * (0.55f + layer * 0.28f)
                    petal.color = Color.argb(70 + layer * 45, Color.red(base), Color.green(base), Color.blue(base))
                    for (k in 0 until 6) {
                        val ang = (k * 60 + layer * 24 + fi * 17) * Math.PI / 180.0
                        c.drawCircle(cx + (kotlin.math.cos(ang) * lr * 0.62f).toFloat(),
                            cy + (kotlin.math.sin(ang) * lr * 0.62f).toFloat(), lr * 0.52f, petal)
                    }
                }
                petal.color = Color.argb(235, 255, 240, 200)
                c.drawCircle(cx, cy, r * 0.20f, petal)
                petal.color = Color.argb(120, 255, 255, 255)
                c.drawCircle(cx - r * 0.07f, cy - r * 0.07f, r * 0.08f, petal)
            }
        }
        // Vignette
        val vig = Paint().apply {
            shader = RadialGradient(w / 2f, h * 0.45f, h * 0.75f,
                intArrayOf(Color.TRANSPARENT, Color.argb(150, 0, 0, 0)), floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vig)
        return bmp
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * Display bitmaps loaded OFF the main thread. Cold start after
 * recents-kill used to decode the huge picture (+blur) inside first
 * composition while the wallpaper engine decoded in the same process:
 * freeze/OOM on re-entry. Placeholder shows instantly, picture swaps
 * in when decoded; cached bitmaps return immediately.
 */
@Composable
fun rememberDisplayBitmaps(settings: LuminaSettings): Pair<Bitmap, Bitmap> {
    val context = LocalContext.current
    val placeholder = remember {
        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFF14141F.toInt()) } }
    val blurStep = kotlin.math.round(settings.blur * 20f) / 20f
    val state by produceState(
        initialValue = WallpaperStore.peekCached(context, settings)
            ?.let { it to it } ?: (placeholder to placeholder),
        settings.wallpaperId, settings.mediaRev, blurStep) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bmp = WallpaperStore.bitmap(context, settings)
                bmp to WallpaperStore.blurred(context, settings.copy(blur = blurStep))
            }.getOrDefault(placeholder to placeholder)
        }
    }
    return state
}

/**
 * The liquid-glass clock. progress 0 = black AOD, small white condensed clock;
 * progress 1 = huge full-width glass digits over the wallpaper.
 * Digit shapes are a clip path: inside them the wallpaper is drawn blurred,
 * brightened, saturated and offset a few px (refraction), under a white
 * translucent gradient, with a bright top-edge highlight and soft shadow.
 */
@Composable
fun GlassClock(
    settings: LuminaSettings,
    wallpaper: Bitmap,
    blurred: Bitmap,
    timeText: String,
    dateText: String?,
    amPm: String?,
    progress: Float,
    sweep: Float,               // 0..1 light sweep position, <0 = off
    modifier: Modifier = Modifier,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    impulse: Float = 0f,
    phase: Float = 0f,
    mask: Bitmap? = null,       // custom effect-area / depth subject mask
    maskVersion: Int = 0,       // bump when mask pixels change (editor brush)
    wiggleX: Float = 0f,        // jelly spring position from TiltSnapshot
    wiggleY: Float = 0f,
    flipNext: Bitmap? = null,   // Flip Cards incoming photo
    flipProgress: Float = 0f,   // 0..1 transition progress
    flipDirection: Int = 1,
    videoMode: Boolean = false, // video surface behind; skip bitmap wallpaper
    charging: Boolean = false,
    hour: Int = 12,
    info: SceneInfo = SceneInfo(),
    // v2.2: when given, tilt/flip state is read inside the DRAW phase only,
    // so per-frame sensor updates redraw the canvas without recomposing
    // the whole editor (the main preview jank source).
    tiltSnapshot: TiltSnapshot? = null,
    flipState: FlipState? = null,
) {
    val paints = remember { GlassPaints() }
    val mesh = remember { WiggleMesh() }
    val weights = remember(mask, maskVersion, settings.effectArea) {
        if (mask != null && settings.effectArea in 1..3) maskWeights(mask, mesh.cols, mesh.rows, settings.effectArea == 3) else null
    }
    val stickers = remember(settings.stickerData) { StickerLogic.decode(settings.stickerData) }
    ComposeCanvas(modifier) {
        val ts = tiltSnapshot; val fs = flipState
        drawGlassScene(drawContext.canvas.nativeCanvas, size.width, size.height,
            paints, mesh, weights, stickers, settings, wallpaper, blurred,
            timeText, dateText, amPm, progress, sweep,
            ts?.tiltX ?: tiltX, ts?.tiltY ?: tiltY, ts?.impulse ?: impulse,
            ts?.phase ?: phase, mask, ts?.wiggleX ?: wiggleX, ts?.wiggleY ?: wiggleY,
            fs?.next ?: flipNext, fs?.progress ?: flipProgress,
            fs?.direction ?: flipDirection,
            videoMode, charging, hour, info)
    }
}

/**
 * The full scene as a plain Canvas draw — shared by the Compose preview/lock
 * screen AND the live-wallpaper engine, so the wallpaper renders exactly
 * what the preview shows (same pipeline, no fake copy).
 */
internal fun drawGlassScene(
    c: Canvas, w: Float, h: Float,
    paints: GlassPaints, mesh: WiggleMesh, weights: FloatArray?,
    stickers: List<Sticker>,
    settings: LuminaSettings, wallpaper: Bitmap, blurred: Bitmap,
    timeText: String, dateText: String?, amPm: String?,
    progress: Float, sweep: Float,
    tiltX: Float, tiltY: Float, impulse: Float, phase: Float,
    mask: Bitmap?, wiggleX: Float, wiggleY: Float,
    flipNext: Bitmap?, flipProgress: Float, flipDirection: Int,
    videoMode: Boolean, charging: Boolean, hour: Int, info: SceneInfo = SceneInfo(),
) {
        if (w <= 0 || h <= 0) return
        val p = progress.coerceIn(0f, 1.06f)
        val fade = p.coerceIn(0f, 1f)

        if (!videoMode) c.drawColor(Color.BLACK)
        // Wallpaper: fades in, slight zoom-out as the clock springs up.
        if (fade > 0.01f) {
            val zoom = settings.zoom
            val depthOn = settings.depthEnabled && mask != null
            val parX = if (settings.tiltEnabled && settings.effectArea == 0)
                (if (depthOn) DepthLogic.backgroundShift(tiltX, w, settings.tiltSensitivity)
                 else -tiltX * settings.tiltSensitivity * w * 0.035f) else 0f
            val parY = if (settings.tiltEnabled && settings.effectArea == 0) tiltY * settings.tiltSensitivity * h * 0.022f else 0f
            val baseDx = settings.wallpaperOffsetX * w + parX
            val baseDy = settings.wallpaperOffsetY * h + parY
            paints.bitmapPaint.alpha = (255 * fade).toInt()
            paints.bitmapPaint.colorFilter =
                paints.filterFilter(settings.filterIndex, settings.filterIntensity)
            if (!videoMode) {
                if (Framing.fitsWhole(settings)) {
                    // Blurred backdrop fills the screen; the WHOLE photo sits on it.
                    paints.effectPaint.alpha = (255 * fade).toInt()
                    paints.effectPaint.colorFilter =
                        paints.filterFilter(settings.filterIndex, settings.filterIntensity)
                    drawCover(c, blurred, w, h, 1.15f, 0f, 0f, paints.effectPaint)
                }
                val flipping = flipNext != null && flipProgress > 0.001f && flipProgress < 0.999f
                if (settings.dynamicEffect == LuminaSettings.EFFECT_WIGGLE && !flipping) {
                    // TRUE Wiggle: the photo itself deforms through the mesh.
                    drawWiggleWallpaper(c, mesh, wallpaper, w, h, zoom, baseDx, baseDy,
                        paints.bitmapPaint, wiggleX, wiggleY, settings.wiggleStrength, weights, Framing.fitsWhole(settings), settings.refraction)
                } else if (flipping && flipNext != null) {
                    drawFlipTransition(c, wallpaper, flipNext, w, h, zoom, baseDx, baseDy,
                        paints.bitmapPaint, flipProgress, flipDirection, settings.flipTransition,
                        Framing.fitsWhole(settings))
                } else {
                    drawCover(c, wallpaper, w, h, zoom, baseDx, baseDy, paints.bitmapPaint, Framing.fitsWhole(settings))
                }
            }
            if (settings.dynamicEffect != 0 &&
                settings.dynamicEffect != LuminaSettings.EFFECT_WIGGLE) {
                drawDynamicEffect(c, paints, settings, wallpaper, blurred, w, h, fade,
                    tiltX, tiltY, impulse, phase, mask, baseDx, baseDy, zoom)
            }
            paints.dimPaint.color = Color.argb((settings.dim * fade * 255).toInt(), 0, 0, 0)
            c.drawRect(0f, 0f, w, h, paints.dimPaint)
        }

        // Clock geometry: interpolate small AOD clock -> huge glass clock.
        val hugeWidth = w * 0.82f * settings.clockSize
        val smallWidth = w * 0.34f
        val targetWidth = lerp(smallWidth, hugeWidth, p)
        // Fixed designed position; clockY here is only an internal per-surface
        // layout offset set by previews (user drag was removed in v1.3 and
        // saved offsets are zeroed on load/coerce).
        val centerY = lerp(h * 0.40f, h * 0.285f, fade) + settings.clockY * h * fade
        val paint = paints.textPaint
        // Per-digit layout with a real inter-digit gap: glyphs can never
        // overlap at huge sizes, whatever font the phone maps
        // sans-serif-condensed to (v1.6 fix — outlines crossed on-device).
        val layout = ClockLayout.layout(timeText, targetWidth) { ch ->
            paint.textSize = 100f
            val bounds = android.graphics.Rect()
            paint.getTextBounds(ch, 0, ch.length, bounds)
            max(paint.measureText(ch), bounds.width().toFloat()) / 100f
        }
        val textSize = layout.textSize
        paint.textSize = textSize
        val fm = paint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val baseline = centerY + textHeight / 2f - fm.descent
        val x = w * 0.5f // always centred

        val altClock = info.showClock && settings.clockStyle != 0 && fade > 0.5f
        // Soft shadow under glass digits.
        if (info.showClock && !altClock && fade > 0.05f) {
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((90 * fade).toInt(), 0, 0, 0)
            drawClockDigits(c, timeText, layout, x, baseline + textSize * 0.035f, paint)
        }

        if (info.showClock && !altClock && fade > 0.02f) {
            // Glass body: clip to digit shapes.
            paints.path.reset()
            timeText.forEachIndexed { i, ch ->
                val glyph = Path()
                paint.getTextPath(ch.toString(), 0, 1, 0f, 0f, glyph)
                val m = android.graphics.Matrix().apply {
                    setScale(ClockLayout.SQUEEZE, 1f)
                    postTranslate(x + layout.centers[i], baseline)
                }
                glyph.transform(m)
                paints.path.addPath(glyph)
            }
            val save = c.save()
            c.clipPath(paints.path)
            // Refracted frosted wallpaper inside digits (offset = lens shift).
            val zoom = settings.zoom
            paints.glassBitmapPaint.alpha = (255 * fade).toInt()
            paints.glassBitmapPaint.colorFilter = paints.combinedFilter(
                settings.glassBrightness, settings.filterIndex, settings.filterIntensity)
            drawCover(c, blurred, w, h, zoom,
                settings.wallpaperOffsetX * w + w * 0.012f +
                    (if (settings.tiltEnabled) tiltX * settings.tiltSensitivity * settings.refraction * w * 0.02f else 0f),
                settings.wallpaperOffsetY * h - h * 0.006f -
                    (if (settings.tiltEnabled) tiltY * settings.tiltSensitivity * settings.refraction * h * 0.012f else 0f),
                paints.glassBitmapPaint)
            // White translucent vertical gradient.
            paints.fillPaint.shader = LinearGradient(0f, baseline - textHeight, 0f, baseline,
                intArrayOf(
                    Color.argb((settings.glassOpacity * 255 * fade).toInt(), 255, 255, 255),
                    Color.argb((settings.glassOpacity * 0.45f * 255 * fade).toInt(), 255, 255, 255),
                    Color.argb((settings.glassOpacity * 0.75f * 255 * fade).toInt(), 255, 255, 255)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, baseline - textHeight, w, baseline + textSize * 0.1f, paints.fillPaint)
            // Tint wash.
            val tint = LuminaSettings.TINTS[settings.tintIndex]
            if (Color.alpha(tint) > 0) {
                paints.tintPaint.color = Color.argb((70 * fade).toInt(), Color.red(tint), Color.green(tint), Color.blue(tint))
                c.drawRect(0f, baseline - textHeight, w, baseline + textSize * 0.1f, paints.tintPaint)
            }
            // Light sweep across the glass.
            val effectiveSweep = when {
                sweep in 0f..1f -> sweep
                settings.tiltEnabled && settings.lightSweep -> (0.5f + tiltX * 0.55f).coerceIn(0f, 1f)
                else -> -1f
            }
            if (effectiveSweep in 0f..1f) {
                val sx = lerp(-w * 0.35f, w * 1.35f, effectiveSweep)
                val sweepAlpha = if (sweep in 0f..1f) 120 else 52
                paints.sweepPaint.shader = LinearGradient(sx - w * 0.22f, 0f, sx + w * 0.22f, 0f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((sweepAlpha * fade).toInt(), 255, 255, 255), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(0f, baseline - textHeight, w, baseline + textSize * 0.1f, paints.sweepPaint)
            }
            c.restoreToCount(save)
            // Bright edge highlight + faint lower shade.
            paints.strokePaint.strokeWidth = max(1.2f, textSize * 0.009f)
            paints.strokePaint.color = Color.argb((235 * fade).toInt(), 255, 255, 255)
            c.drawPath(paints.path, paints.strokePaint)
            paints.strokePaint.color = Color.argb((60 * fade).toInt(), 0, 0, 0)
            paints.strokePaint.strokeWidth = max(1f, textSize * 0.008f)
            c.save(); c.translate(0f, textSize * 0.012f); c.drawPath(paints.path, paints.strokePaint); c.restore()
        }
        // Plain AOD digits fade out as glass takes over (style per setting).
        if (info.showClock && fade < 0.98f) {
            val tint = LuminaSettings.TINTS[settings.tintIndex]
            val aodColor = if (Color.alpha(tint) > 0) tint else Color.WHITE
            val a = ((1f - fade) * 255).toInt()
            if (settings.aodStyle == 1) {
                // Big outline clock: huge hollow digits on black.
                val bigPaint = paints.textPaint
                val saveSize = bigPaint.textSize
                val bigLayout = ClockLayout.layout(timeText, w * 0.82f * settings.clockSize) { ch ->
                    bigPaint.textSize = 100f
                    val bounds = android.graphics.Rect()
                    bigPaint.getTextBounds(ch, 0, ch.length, bounds)
                    max(bigPaint.measureText(ch), bounds.width().toFloat()) / 100f
                }
                bigPaint.textSize = bigLayout.textSize
                bigPaint.style = Paint.Style.STROKE
                bigPaint.strokeWidth = max(1.5f, bigPaint.textSize * 0.011f)
                bigPaint.color = Color.argb(a, Color.red(aodColor), Color.green(aodColor), Color.blue(aodColor))
                drawClockDigits(c, timeText, bigLayout, w / 2f, h * 0.36f, bigPaint)
                bigPaint.style = Paint.Style.FILL
                bigPaint.textSize = saveSize
            } else {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(a, Color.red(aodColor), Color.green(aodColor), Color.blue(aodColor))
                drawClockDigits(c, timeText, layout, x, baseline, paint)
            }
        }

        var clockBottom = baseline
        if (altClock) clockBottom = drawAltClock(c, w, h, settings, timeText, centerY, fade, phase, wallpaper)
        // Date: below the small AOD clock, above the huge glass clock.
        if (info.showClock && settings.showDate && dateText != null) {
            val dp = paints.datePaint
            dp.textSize = lerp(w * 0.038f, w * 0.042f, fade)
            val dy = if (settings.aodStyle == 2 && fade < 0.5f)
                baseline + textHeight * 0.85f
                else lerp(baseline + textHeight * 0.62f, baseline - textHeight - h * 0.028f, fade)
            dp.color = Color.argb((lerp(200f, 245f, fade)).toInt(), 255, 255, 255)
            dp.setShadowLayer(w * 0.01f, 0f, 2f, Color.argb((120 * fade).toInt(), 0, 0, 0))
            c.drawText(dateText, x, dy, dp)
            dp.clearShadowLayer()
        }
        if (info.showClock && amPm != null && fade > 0.5f) {
            val dp = paints.datePaint
            dp.textSize = w * 0.034f
            dp.color = Color.argb(((fade - 0.5f) * 2 * 230).toInt(), 255, 255, 255)
            c.drawText(amPm, x, baseline + h * 0.045f, dp)
        }

        if (fade > 0.05f) {
            // Depth: brushed subject layer in FRONT of the clock, shifting
            // faster than the background -> clock sits behind the subject.
            if (info.showClock && settings.depthEnabled && mask != null && !videoMode) {
                val zoom = settings.zoom
                val fgX = if (settings.tiltEnabled)
                    DepthLogic.foregroundShift(tiltX, w, settings.tiltSensitivity) else 0f
                val fgY = if (settings.tiltEnabled)
                    tiltY * settings.tiltSensitivity * h * 0.035f else 0f
                val layerPaint = Paint().apply {
                    maskFilter = android.graphics.BlurMaskFilter(
                        max(2f, w * 0.008f), android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                val layer = c.saveLayer(0f, 0f, w, h, layerPaint)
                paints.bitmapPaint.alpha = (255 * fade).toInt()
                paints.bitmapPaint.colorFilter =
                    paints.filterFilter(settings.filterIndex, settings.filterIntensity)
                drawCover(c, wallpaper, w, h, zoom,
                    settings.wallpaperOffsetX * w + fgX, settings.wallpaperOffsetY * h + fgY,
                    paints.bitmapPaint, Framing.fitsWhole(settings))
                paints.maskPaint.xfermode =
                    android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                c.drawBitmap(mask, null, RectF(0f, 0f, w, h), paints.maskPaint)
                paints.maskPaint.xfermode = null
                c.restoreToCount(layer)
            }
            // Custom text
            if (settings.customText.isNotBlank()) {
                val tp = paints.customTextPaint(settings.textStyle)
                tp.textSize = w * (0.035f + settings.textSize * 0.075f)
                val col = LuminaSettings.TEXT_COLORS[settings.textColorIndex]
                tp.color = Color.argb((245 * fade).toInt(), Color.red(col), Color.green(col), Color.blue(col))
                tp.setShadowLayer(w * 0.012f, 0f, 2f, Color.argb((140 * fade).toInt(), 0, 0, 0))
                c.drawText(settings.customText, settings.textX * w, settings.textY * h, tp)
                tp.clearShadowLayer()
            }
            // Stickers (wiggle slightly with the jelly when Wiggle is on)
            val stickerWiggle = if (settings.dynamicEffect == LuminaSettings.EFFECT_WIGGLE)
                wiggleX * w * 0.012f else 0f
            stickers.forEach { st ->
                drawSticker(c, paints, st, w, h, fade, stickerWiggle, wallpaper)
            }
            // Pet companion
            if (settings.petEnabled) {
                drawPet(c, paints, settings, w, h, fade, phase, tiltX, impulse, charging, hour, info.musicPlaying)
            }
        }
        // One UI overlay: widgets / Now Bar / shortcuts / frame / ambient —
        // same draw on preview, lock overlay and live wallpaper.
        drawOneUiOverlay(c, w, h, settings, info, wallpaper, phase,
            if (info.aod) (1f - fade).coerceAtLeast(0.85f) else fade,
            clockBottom, dateText, timeText)
}

/** Flip Cards transition between two photos. */
internal fun drawFlipTransition(
    c: Canvas, current: Bitmap, next: Bitmap, w: Float, h: Float,
    zoom: Float, dx: Float, dy: Float, paint: Paint,
    progress: Float, direction: Int, transition: Int, fitWhole: Boolean = false,
) {
    val p = progress.coerceIn(0f, 1f)
    val baseAlpha = paint.alpha
    when (transition) {
        1 -> { // Slide
            drawCover(c, current, w, h, zoom, dx - direction * p * w, dy, paint, fitWhole)
            drawCover(c, next, w, h, zoom, dx + direction * (1f - p) * w, dy, paint, fitWhole)
        }
        2 -> { // Fade
            drawCover(c, current, w, h, zoom, dx, dy, paint, fitWhole)
            paint.alpha = (baseAlpha * p).toInt()
            drawCover(c, next, w, h, zoom, dx, dy, paint, fitWhole)
            paint.alpha = baseAlpha
        }
        3 -> { // Zoom
            paint.alpha = (baseAlpha * (1f - p)).toInt()
            drawCover(c, current, w, h, zoom * (1f + p * 0.25f), dx, dy, paint, fitWhole)
            paint.alpha = (baseAlpha * p).toInt()
            drawCover(c, next, w, h, zoom * (1.25f - p * 0.25f), dx, dy, paint, fitWhole)
            paint.alpha = baseAlpha
        }
        else -> { // Flip 3D: squash around vertical centre axis
            val firstHalf = p < 0.5f
            val t = if (firstHalf) p * 2f else (p - 0.5f) * 2f
            val squash = if (firstHalf) 1f - t else t
            val bmp = if (firstHalf) current else next
            val save = c.save()
            c.translate(w / 2f, 0f)
            c.scale(max(0.02f, squash), 1f)
            c.translate(-w / 2f, 0f)
            drawCover(c, bmp, w, h, zoom, dx, dy, paint, fitWhole)
            c.restoreToCount(save)
            // Edge shading sells the 3D turn.
            val shade = (1f - squash) * 130f
            paintsShade(c, w, h, shade, direction, firstHalf)
        }
    }
}

private fun paintsShade(c: Canvas, w: Float, h: Float, alpha: Float, direction: Int, firstHalf: Boolean) {
    if (alpha < 4f) return
    val p = Paint()
    val fromLeft = (direction > 0) == firstHalf
    p.shader = LinearGradient(if (fromLeft) 0f else w, 0f, if (fromLeft) w else 0f, 0f,
        intArrayOf(Color.argb(alpha.toInt(), 0, 0, 0), Color.TRANSPARENT),
        floatArrayOf(0f, 0.7f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p)
}

/**
 * Clock digit geometry: each glyph gets its measured advance plus a fixed
 * gap (in em), then the whole row is squeezed and scaled to the target
 * width. Adjacent glyph boxes are separated by construction — no overlap
 * at any clock size or font mapping.
 */
object ClockLayout {
    const val SQUEEZE = 0.76f
    const val GAP_EM = 0.20f
    class Layout(val textSize: Float, val centers: FloatArray, val totalWidth: Float)
    /** [advanceEm] = glyph advance as a fraction of text size. */
    fun layout(text: String, targetWidth: Float, advanceEm: (String) -> Float): Layout {
        val advances = FloatArray(text.length) { advanceEm(text[it].toString()) }
        val units = advances.sum() + GAP_EM * max(0, text.length - 1)
        val textSize = targetWidth / max(0.01f, SQUEEZE * units)
        val centers = FloatArray(text.length)
        var cursor = -targetWidth / 2f
        for (i in advances.indices) {
            val w = SQUEEZE * advances[i] * textSize
            centers[i] = cursor + w / 2f
            cursor += w + SQUEEZE * GAP_EM * textSize
        }
        return Layout(textSize, centers, targetWidth)
    }
}

private fun drawClockDigits(
    c: Canvas, text: String, layout: ClockLayout.Layout,
    centerX: Float, baseline: Float, paint: Paint,
) {
    text.forEachIndexed { i, ch ->
        c.save()
        c.translate(centerX + layout.centers[i], baseline)
        c.scale(ClockLayout.SQUEEZE, 1f)
        c.drawText(ch.toString(), 0f, 0f, paint)
        c.restore()
    }
}

/** Photo framing (v2.0 phone bug: photo cropped + auto-zoomed by itself).
 * User photos FIT WHOLE by default — no auto crop, no auto zoom; only his
 * manual pinch zoom (settings.zoom) enlarges. Built-in art covers. Same
 * math on preview, lock and live wallpaper (WYSIWYG). */
object Framing {
    fun rect(bw: Int, bh: Int, w: Float, h: Float, zoom: Float,
             dx: Float, dy: Float, fitWhole: Boolean): RectF {
        if (bw <= 0 || bh <= 0 || w <= 0 || h <= 0 || !zoom.isFinite())
            return RectF(0f, 0f, max(0f, w), max(0f, h))
        val scale = (if (fitWhole) min(w / bw, h / bh) else max(w / bw, h / bh)) * zoom
        val dw = bw * scale; val dh = bh * scale
        var left = (w - dw) / 2f + dx; var top = (h - dh) / 2f + dy
        // Cover-fit: pan/parallax may never open a gap at the edges.
        if (!fitWhole) {
            left = if (dw >= w) left.coerceIn(w - dw, 0f) else (w - dw) / 2f
            top = if (dh >= h) top.coerceIn(h - dh, 0f) else (h - dh) / 2f
        }
        return RectF(left, top, left + dw, top + dh)
    }
    // v2.5.5: picture fills the screen (cover-fit) in editor AND
    // wallpaper — no letterbox blur bands. Original file untouched;
    // pinch adjusts crop. (Fit-whole made huge blurred bars top/bottom.)
    fun fitsWhole(settings: LuminaSettings): Boolean = false
}

internal fun drawCover(c: Canvas, bmp: Bitmap, w: Float, h: Float, zoom: Float,
                       dx: Float, dy: Float, paint: Paint, fitWhole: Boolean = false) {
    if (bmp.isRecycled) return
    c.drawBitmap(bmp, null, Framing.rect(bmp.width, bmp.height, w, h, zoom, dx, dy, fitWhole), paint)
}

class GlassPaints {
    val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val glassBitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val dimPaint = Paint()
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val tintPaint = Paint()
    val sweepPaint = Paint()
    val path = Path()
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.04f
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    val effectPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var filterKey = -1f
    private var filter: ColorMatrixColorFilter? = null
    private var wallFilterKey = ""
    private var wallFilter: ColorMatrixColorFilter? = null
    private var combinedKey = ""
    private var combined: ColorMatrixColorFilter? = null
    fun filterFilter(index: Int, intensity: Float): ColorMatrixColorFilter? {
        if (index == 0 || intensity <= 0.01f) return null
        val key = "$index:$intensity"
        if (wallFilter == null || wallFilterKey != key) {
            wallFilter = ColorMatrixColorFilter(ColorMatrix(FilterLogic.matrix(index, intensity)))
            wallFilterKey = key
        }
        return wallFilter
    }
    fun combinedFilter(brightness: Float, index: Int, intensity: Float): ColorMatrixColorFilter {
        val key = "$brightness:$index:$intensity"
        if (combined == null || combinedKey != key) {
            val cm = ColorMatrix(FilterLogic.matrix(index, intensity))
            val b = 1f + brightness * 0.85f; val lift = brightness * 42f
            val sat = 1f + brightness * 0.45f
            val bright = ColorMatrix().apply { setSaturation(sat) }
            val bm = ColorMatrix(floatArrayOf(
                b, 0f, 0f, 0f, lift, 0f, b, 0f, 0f, lift, 0f, 0f, b, 0f, lift, 0f, 0f, 0f, 1f, 0f))
            bm.preConcat(bright); bm.preConcat(cm)
            combined = ColorMatrixColorFilter(bm); combinedKey = key
        }
        return combined!!
    }
    private val textPaints = arrayOfNulls<Paint>(4)
    fun customTextPaint(style: Int): Paint {
        val i = style.coerceIn(0, 3)
        return textPaints[i] ?: Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = when (i) {
                1 -> Typeface.create("serif", Typeface.BOLD)
                2 -> Typeface.create("monospace", Typeface.BOLD)
                3 -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
                else -> Typeface.create("sans-serif", Typeface.BOLD)
            }
            textAlign = Paint.Align.CENTER
        }.also { textPaints[i] = it }
    }
    fun brightFilter(brightness: Float): ColorMatrixColorFilter {
        if (filter == null || filterKey != brightness) {
            val b = 1f + brightness * 0.85f
            val lift = brightness * 42f
            val sat = 1f + brightness * 0.45f
            val cm = ColorMatrix().apply { setSaturation(sat) }
            val bright = ColorMatrix(floatArrayOf(
                b, 0f, 0f, 0f, lift, 0f, b, 0f, 0f, lift, 0f, 0f, b, 0f, lift, 0f, 0f, 0f, 1f, 0f))
            bright.preConcat(cm)
            filter = ColorMatrixColorFilter(bright); filterKey = brightness
        }
        return filter!!
    }
    @Suppress("unused") private val keepMin = min(1, 2)
}
