package com.shahriar.lumina

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** All user-facing settings. Every field is wired to a control and persisted. */
data class LuminaSettings(
    val enabled: Boolean = false,
    val wallpaperId: String = "aurora",   // built-in id or "custom"
    val zoom: Float = 1.0f,               // 1.0 .. 2.0
    val dim: Float = 0.28f,               // 0 .. 0.7 wallpaper dim behind glass
    val clockSize: Float = 1.0f,          // 0.7 .. 1.12 of full width
    val glassOpacity: Float = 0.42f,      // 0.1 .. 0.9 white fill inside digits
    val glassBrightness: Float = 0.65f,   // 0 .. 1 brightening inside digits
    val blur: Float = 0.7f,               // 0 .. 1 frosted blur strength
    val tintIndex: Int = 0,
    val hour24: Boolean = true,
    val showDate: Boolean = true,
    val aodIntro: Boolean = true,
    val animSpeed: Float = 1.0f,          // 0.6 .. 1.6
    val lightSweep: Boolean = true,
    val shortcuts: Boolean = false, // opt-in (v2.1: phone's own by default)
    // Clock position is fixed by design (v1.3): no drag offsets. Legacy
    // saved offsets are ignored on load so upgraders get the centred clock.
    val clockX: Float = 0f,
    val clockY: Float = 0f,
    val wallpaperOffsetX: Float = 0f,     // -0.3..0.3 pinch-crop pan
    val wallpaperOffsetY: Float = 0f,
    val tiltEnabled: Boolean = true,
    val tiltSensitivity: Float = 1f,      // 0.3..2
    val refraction: Float = 0.55f,         // 0..1 dynamic-effect refraction
    val dynamicEffect: Int = 4,           // 0 None,1 Water Drop,2 Waves,3 Liquid Glass,4 Wiggle,5 Glint,6 Glowing
    val effectArea: Int = 1,              // 0 Full image, 1 Custom, 2 Subject, 3 Background (brush mask)
    val wiggleStrength: Float = 0.72f,    // 0..1 jelly deformation (v2.5.8: matched to his video)
    val wiggleBounciness: Float = 0.62f,   // 0..1, higher = more wobbles before settling
    val glintIntensity: Float = 0.7f,     // 0..1 holographic sheen strength
    val glowSpeed: Float = 0.5f,          // 0..1 breathing speed
    val glowIntensity: Float = 0.7f,      // 0..1 breathing light strength
    val depthEnabled: Boolean = false,    // clock behind brushed subject
    val filterIndex: Int = 0,             // 0 None..7 Vivid (see FILTER_NAMES)
    val filterIntensity: Float = 0.8f,    // 0..1
    val wallpaperSource: Int = 0,         // 0 Photo/built-in, 1 Flip Cards, 2 Video
    val flipTransition: Int = 0,          // 0 Flip 3D, 1 Slide, 2 Fade, 3 Zoom
    val flipCount: Int = 0,               // stored flip photos 0..4
    val stickerData: String = "",         // encoded sticker list (StickerLogic)
    val petEnabled: Boolean = false,
    val petType: Int = 0,                 // 0 Cat, 1 Dog, 2 Bunny
    val petX: Float = 0.78f, val petY: Float = 0.72f,  // 0..1 position
    val customText: String = "",
    val textStyle: Int = 0,               // 0 Sans,1 Serif,2 Mono,3 Condensed
    val textSize: Float = 0.5f,           // 0..1
    val textColorIndex: Int = 0,
    val textX: Float = 0.5f, val textY: Float = 0.62f, // 0..1 position
    val aodStyle: Int = 0,                // 0 Small clock,1 Big outline,2 Clock+date
    // Bumped on EVERY media change (photo/flip/video). Previews key their
    // bitmap remembers on this, so replacing a photo refreshes in place
    // even though wallpaperId stays "custom" (v1.3 stale-preview bug).
    val mediaRev: Long = 0,
    // --- One UI feature set (v2.0) ---
    val clockStyle: Int = 0,        // 0 Glass,1 Digital,2 Stacked,3 Analog,4 Outline,5 Animated
    val clockFont: Int = 0,         // 0 Condensed,1 Sans,2 Serif,3 Mono
    val clockWeight: Float = 0.7f,  // 0..1 thickness
    val clockColorIndex: Int = 0,   // 0 Adaptive,1 White,2 Sky,3 Violet,4 Rose,5 Amber,6 Mint,7 Palette
    val clockTransparency: Float = 0f, // 0..0.8
    val adaptiveClock: Boolean = true,
    val paletteColor: Int = 0xFF7DD3FC.toInt(),
    val widgets: String = "", // ordered widget ids, opt-in
    val nowBar: Boolean = false, // opt-in
    val shortcutLeft: Int = 0,      // see SHORTCUT_NAMES
    val shortcutRight: Int = 1,
    val frameShape: Int = 0,        // 0 None,1 Rounded,2 Arch,3 Circle
    val frameColorIndex: Int = 0,
    val variation: Int = 0,         // 0..3 hue variants of built-in art
    val dynamicLock: Boolean = false,
    val ambientWeather: Int = 0,    // 0 Off,1 Rain,2 Snow,3 Sunshine
    val ambientTone: Boolean = false,
    val generativeTheme: Int = 0,   // procedural on-device art theme
    val aodTapShow: Boolean = false,
    val notifStyle: Int = 1,        // 0 Off,1 Icons,2 Dots,3 Cards
    val aodBattery: Boolean = true,
    val timerEndMs: Long = 0L,
    val materialStyle: Int = 2,     // 0 Opaque,1 Transparent,2 Glass (panels/widgets)
    val glowAccents: Boolean = true,
    val vibrantWidgets: Boolean = true,
    // v2.1 (Shahriar): wallpaper = clean picture+effect, phone's own
    // clock/widgets/shortcuts run by default. Lumina clock/chrome is
    // opt-in everywhere, added later only if he wants.
    val lockClock: Boolean = false,
    val wallpaperClock: Boolean = false,
    val wallpaperWidgets: Boolean = false,
    val wallpaperShortcuts: Boolean = false,
    val wallpaperNowBar: Boolean = false,
) {
    /** Lock overlay only launches when he opted into Lumina lock chrome. */
    val lockChromeOn: Boolean
        get() = lockClock || widgets.isNotBlank() || nowBar || shortcuts
    fun coerced(): LuminaSettings {
        // Corrupt prefs can hold NaN/Infinity: coerceIn(NaN) stays NaN and
        // NaN sliders/draw crash Compose. Every float is sanitised first.
        fun f(v: Float, d: Float, lo: Float, hi: Float) =
            (if (v.isFinite()) v else d).coerceIn(lo, hi)
        return copy(
            zoom = f(zoom, 1f, 1f, 2.5f), dim = f(dim, 0f, 0f, 0.7f),
            clockSize = f(clockSize, 1f, 0.7f, 1.12f),
            glassOpacity = f(glassOpacity, 0.42f, 0.1f, 0.9f),
            glassBrightness = f(glassBrightness, 0.65f, 0f, 1f),
            blur = f(blur, 0.7f, 0f, 1f), tintIndex = tintIndex.coerceIn(0, TINTS.lastIndex),
            animSpeed = f(animSpeed, 1f, 0.6f, 1.6f),
            clockX = 0f, clockY = 0f,
            wallpaperOffsetX = f(wallpaperOffsetX, 0f, -0.4f, 0.4f),
            wallpaperOffsetY = f(wallpaperOffsetY, 0f, -0.4f, 0.4f),
            tiltSensitivity = f(tiltSensitivity, 1f, 0.3f, 2f),
            refraction = f(refraction, 0.55f, 0f, 1f),
            dynamicEffect = dynamicEffect.coerceIn(0, 6), effectArea = effectArea.coerceIn(0, 3),
            wiggleStrength = f(wiggleStrength, 0.72f, 0f, 1f),
            wiggleBounciness = f(wiggleBounciness, 0.62f, 0f, 1f),
            glintIntensity = f(glintIntensity, 0.7f, 0f, 1f),
            glowSpeed = f(glowSpeed, 0.5f, 0f, 1f), glowIntensity = f(glowIntensity, 0.7f, 0f, 1f),
            filterIndex = filterIndex.coerceIn(0, FILTER_NAMES.lastIndex),
            filterIntensity = f(filterIntensity, 0.8f, 0f, 1f),
            wallpaperSource = wallpaperSource.coerceIn(0, 2),
            flipTransition = flipTransition.coerceIn(0, 3), flipCount = flipCount.coerceIn(0, 4),
            petType = petType.coerceIn(0, 2),
            petX = f(petX, 0.78f, 0.05f, 0.95f), petY = f(petY, 0.72f, 0.05f, 0.95f),
            customText = customText.take(40), textStyle = textStyle.coerceIn(0, 3),
            textSize = f(textSize, 0.5f, 0f, 1f),
            textColorIndex = textColorIndex.coerceIn(0, TEXT_COLORS.lastIndex),
            textX = f(textX, 0.5f, 0.05f, 0.95f), textY = f(textY, 0.62f, 0.05f, 0.95f),
            aodStyle = aodStyle.coerceIn(0, 2),
            clockStyle = clockStyle.coerceIn(0, 5), clockFont = clockFont.coerceIn(0, 3),
            clockWeight = f(clockWeight, 0.7f, 0f, 1f),
            clockColorIndex = clockColorIndex.coerceIn(0, 7),
            clockTransparency = f(clockTransparency, 0f, 0f, 0.8f),
            shortcutLeft = shortcutLeft.coerceIn(0, SHORTCUT_NAMES.lastIndex),
            shortcutRight = shortcutRight.coerceIn(0, SHORTCUT_NAMES.lastIndex),
            frameShape = frameShape.coerceIn(0, 3), frameColorIndex = frameColorIndex.coerceIn(0, 5),
            variation = variation.coerceIn(0, 3), ambientWeather = ambientWeather.coerceIn(0, 3),
            generativeTheme = generativeTheme.coerceIn(0, GENERATIVE_NAMES.lastIndex),
            notifStyle = notifStyle.coerceIn(0, 3), materialStyle = materialStyle.coerceIn(0, 2),
            wallpaperId = wallpaperId.take(64).ifBlank { "aurora" },
            stickerData = stickerData.take(4000), widgets = widgets.take(200),
            mediaRev = if (mediaRev < 0) 0 else mediaRev,
            timerEndMs = if (timerEndMs < 0) 0 else timerEndMs,
        )
    }
    companion object {
        /** Tint colours (ARGB) offered in Customize. Index 0 = clear glass. */
        val TINTS = listOf(
            0x00FFFFFF.toInt(), 0xFF7DD3FC.toInt(), 0xFFC4B5FD.toInt(),
            0xFFF9A8D4.toInt(), 0xFFFDE68A.toInt(), 0xFF6EE7B7.toInt(),
        )
        val TINT_NAMES = listOf("Clear", "Sky", "Violet", "Rose", "Amber", "Mint")
        val EFFECT_NAMES = listOf("None", "Water Drop", "Waves", "Liquid Glass", "Wiggle", "Glint", "Glowing")
        val FILTER_NAMES = listOf("None", "Film", "Colorful", "Mono", "Warm", "Cool", "Vintage", "Vivid")
        val FLIP_NAMES = listOf("Flip 3D", "Slide", "Fade", "Zoom")
        val TEXT_COLORS = listOf(0xFFFFFFFF.toInt(), 0xFF22D3EE.toInt(), 0xFFF9A8D4.toInt(),
            0xFFFDE68A.toInt(), 0xFF6EE7B7.toInt(), 0xFF111111.toInt())
        val AOD_NAMES = listOf("Small clock", "Big outline clock", "Clock + date")
        const val EFFECT_WIGGLE = 4; const val EFFECT_GLINT = 5; const val EFFECT_GLOWING = 6
        val CLOCK_STYLE_NAMES = listOf("Glass", "Digital", "Stacked", "Analog", "Outline", "Animated")
        val CLOCK_FONT_NAMES = listOf("Condensed", "Sans", "Serif", "Mono")
        val CLOCK_COLOR_NAMES = listOf("Adaptive", "White", "Sky", "Violet", "Rose", "Amber", "Mint", "Palette")
        val CLOCK_COLORS = listOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF7DD3FC.toInt(),
            0xFFC4B5FD.toInt(), 0xFFF9A8D4.toInt(), 0xFFFDE68A.toInt(), 0xFF6EE7B7.toInt(), 0xFFFFFFFF.toInt())
        val WIDGET_NAMES = mapOf("battery" to "Battery", "date" to "Date", "photo" to "Photo",
            "music" to "Music", "clock" to "Clock")
        val SHORTCUT_NAMES = listOf("Phone", "Camera", "Torch", "Calculator", "Messages", "Clock", "None")
        val FRAME_NAMES = listOf("None", "Rounded", "Arch", "Circle")
        val WEATHER_NAMES = listOf("Off", "Rain", "Snow", "Sunshine")
        val GENERATIVE_NAMES = listOf("Nebula", "Ocean waves", "Sunset dunes", "Forest mist", "Crystal")
        val NOTIF_STYLE_NAMES = listOf("Off", "Icons", "Dots", "Cards")
        val MATERIAL_NAMES = listOf("Opaque", "Transparent", "Glass")
    }
}

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("lumina", Context.MODE_PRIVATE)

    /** Never crash on load: corrupt or type-mismatched saved prefs
     * (upgrades, interrupted writes) fall back to defaults. */
    fun load(): LuminaSettings =
        runCatching { loadUnsafe() }.getOrDefault(LuminaSettings().coerced())

    private fun loadUnsafe(): LuminaSettings {
        // v1.1 migration: Wiggle is the headline effect. New installs default
        // to it; upgraders whose saved effect was None get it once (flag so a
        // later deliberate "None" choice is respected). A chosen effect stays.
        val migrated = prefs.getBoolean("wiggleMigrated", false)
        var effect = prefs.getInt("dynamicEffect", LuminaSettings.EFFECT_WIGGLE)
        if (!migrated && effect == 0) effect = LuminaSettings.EFFECT_WIGGLE
        if (!migrated) prefs.edit().putBoolean("wiggleMigrated", true).apply()
        // v2.5.6: video-feel defaults (stretch + side-to-side wobble).
        // Untouched old defaults upgrade once; changed sliders respected.
        var refraction = prefs.getFloat("refraction", 0.55f)
        var wiggleStrength = prefs.getFloat("wiggleStrength", 0.72f)
        var wiggleBounciness = prefs.getFloat("wiggleBounciness", 0.62f)
        if (!prefs.getBoolean("wiggleFeelV256", false)) {
            prefs.edit().putBoolean("wiggleFeelV256", true).apply()
            if (refraction == 0.6f && wiggleStrength == 0.75f && wiggleBounciness == 0.7f) {
                refraction = 0.65f; wiggleStrength = 0.82f; wiggleBounciness = 0.82f
            }
        }
        // v2.5.8: defaults re-matched to his OriginOS video (frame-measured:
        // subject shift ~4% of width, ~1.15 Hz wobble, settles in ~1 s).
        // Untouched v2.5.6/2.5.7 defaults upgrade once; changed sliders kept.
        if (!prefs.getBoolean("wiggleFeelV258", false)) {
            prefs.edit().putBoolean("wiggleFeelV258", true).apply()
            if (refraction == 0.65f && wiggleStrength == 0.82f && wiggleBounciness == 0.82f) {
                refraction = 0.55f; wiggleStrength = 0.72f; wiggleBounciness = 0.62f
            }
        }
        return LuminaSettings(
        enabled = prefs.getBoolean("enabled", false),
        wallpaperId = prefs.getString("wallpaperId", "aurora") ?: "aurora",
        zoom = prefs.getFloat("zoom", 1f), dim = prefs.getFloat("dim", 0.28f),
        clockSize = prefs.getFloat("clockSize", 1f),
        glassOpacity = prefs.getFloat("glassOpacity", 0.42f),
        glassBrightness = prefs.getFloat("glassBrightness", 0.65f),
        blur = prefs.getFloat("blur", 0.7f),
        tintIndex = prefs.getInt("tintIndex", 0),
        hour24 = prefs.getBoolean("hour24", true),
        showDate = prefs.getBoolean("showDate", true),
        aodIntro = prefs.getBoolean("aodIntro", true),
        animSpeed = prefs.getFloat("animSpeed", 1f),
        lightSweep = prefs.getBoolean("lightSweep", true),
        shortcuts = prefs.getBoolean("shortcuts", false),
        clockX = 0f, clockY = 0f, // legacy drag offsets migrated away (v1.3)
        wallpaperOffsetX = prefs.getFloat("wpOffX", 0f), wallpaperOffsetY = prefs.getFloat("wpOffY", 0f),
        tiltEnabled = prefs.getBoolean("tiltEnabled", true),
        tiltSensitivity = prefs.getFloat("tiltSensitivity", 1f),
        refraction = refraction,
        dynamicEffect = effect,
        effectArea = prefs.getInt("effectArea", 1),
        wiggleStrength = wiggleStrength,
        wiggleBounciness = wiggleBounciness,
        glintIntensity = prefs.getFloat("glintIntensity", 0.7f),
        glowSpeed = prefs.getFloat("glowSpeed", 0.5f),
        glowIntensity = prefs.getFloat("glowIntensity", 0.7f),
        depthEnabled = prefs.getBoolean("depthEnabled", false),
        filterIndex = prefs.getInt("filterIndex", 0),
        filterIntensity = prefs.getFloat("filterIntensity", 0.8f),
        wallpaperSource = prefs.getInt("wallpaperSource", 0),
        flipTransition = prefs.getInt("flipTransition", 0),
        flipCount = prefs.getInt("flipCount", 0),
        stickerData = prefs.getString("stickerData", "") ?: "",
        petEnabled = prefs.getBoolean("petEnabled", false),
        petType = prefs.getInt("petType", 0),
        petX = prefs.getFloat("petX", 0.78f), petY = prefs.getFloat("petY", 0.72f),
        customText = prefs.getString("customText", "") ?: "",
        textStyle = prefs.getInt("textStyle", 0),
        textSize = prefs.getFloat("textSize", 0.5f),
        textColorIndex = prefs.getInt("textColorIndex", 0),
        textX = prefs.getFloat("textX", 0.5f), textY = prefs.getFloat("textY", 0.62f),
        aodStyle = prefs.getInt("aodStyle", 0),
        mediaRev = prefs.getLong("mediaRev", 0L),
        clockStyle = prefs.getInt("clockStyle", 0), clockFont = prefs.getInt("clockFont", 0),
        clockWeight = prefs.getFloat("clockWeight", 0.7f),
        clockColorIndex = prefs.getInt("clockColorIndex", 0),
        clockTransparency = prefs.getFloat("clockTransparency", 0f),
        adaptiveClock = prefs.getBoolean("adaptiveClock", true),
        paletteColor = prefs.getInt("paletteColor", 0xFF7DD3FC.toInt()),
        widgets = prefs.getString("widgets", "") ?: "",
        nowBar = prefs.getBoolean("nowBar", false),
        shortcutLeft = prefs.getInt("shortcutLeft", 0), shortcutRight = prefs.getInt("shortcutRight", 1),
        frameShape = prefs.getInt("frameShape", 0), frameColorIndex = prefs.getInt("frameColorIndex", 0),
        variation = prefs.getInt("variation", 0),
        dynamicLock = prefs.getBoolean("dynamicLock", false),
        ambientWeather = prefs.getInt("ambientWeather", 0),
        ambientTone = prefs.getBoolean("ambientTone", false),
        generativeTheme = prefs.getInt("generativeTheme", 0),
        aodTapShow = prefs.getBoolean("aodTapShow", false),
        notifStyle = prefs.getInt("notifStyle", 1),
        aodBattery = prefs.getBoolean("aodBattery", true),
        timerEndMs = prefs.getLong("timerEndMs", 0L),
        materialStyle = prefs.getInt("materialStyle", 2),
        glowAccents = prefs.getBoolean("glowAccents", true),
        vibrantWidgets = prefs.getBoolean("vibrantWidgets", true),
        lockClock = prefs.getBoolean("lockClock", false),
        wallpaperClock = prefs.getBoolean("wallpaperClock", false),
        wallpaperWidgets = prefs.getBoolean("wallpaperWidgets", false),
        wallpaperShortcuts = prefs.getBoolean("wallpaperShortcuts", false),
        wallpaperNowBar = prefs.getBoolean("wallpaperNowBar", false),
    ).let { loaded ->
        // v2.1 one-time migration: clear forced clock chrome from <=v2.0
        // so wallpaper/lock are clean and the phone's own clock runs.
        if (!prefs.getBoolean("cleanChromeV21", false)) {
            prefs.edit().putBoolean("cleanChromeV21", true).apply()
            loaded.copy(widgets = "", nowBar = false, shortcuts = false,
                lockClock = false, wallpaperClock = false, wallpaperWidgets = false,
                wallpaperShortcuts = false, wallpaperNowBar = false)
        } else loaded
    }.coerced()
    }

    fun save(s: LuminaSettings, sync: Boolean = false) {
        val c = s.coerced()
        prefs.edit()
            .putBoolean("enabled", c.enabled).putString("wallpaperId", c.wallpaperId)
            .putFloat("zoom", c.zoom).putFloat("dim", c.dim)
            .putFloat("clockSize", c.clockSize).putFloat("glassOpacity", c.glassOpacity)
            .putFloat("glassBrightness", c.glassBrightness).putFloat("blur", c.blur)
            .putInt("tintIndex", c.tintIndex).putBoolean("hour24", c.hour24)
            .putBoolean("showDate", c.showDate).putBoolean("aodIntro", c.aodIntro)
            .putFloat("animSpeed", c.animSpeed).putBoolean("lightSweep", c.lightSweep)
            .putBoolean("shortcuts", c.shortcuts)
            .putFloat("clockX", c.clockX).putFloat("clockY", c.clockY)
            .putFloat("wpOffX", c.wallpaperOffsetX).putFloat("wpOffY", c.wallpaperOffsetY)
            .putBoolean("tiltEnabled", c.tiltEnabled).putFloat("tiltSensitivity", c.tiltSensitivity)
            .putFloat("refraction", c.refraction).putInt("dynamicEffect", c.dynamicEffect)
            .putInt("effectArea", c.effectArea)
            .putFloat("wiggleStrength", c.wiggleStrength).putFloat("wiggleBounciness", c.wiggleBounciness)
            .putFloat("glintIntensity", c.glintIntensity)
            .putFloat("glowSpeed", c.glowSpeed).putFloat("glowIntensity", c.glowIntensity)
            .putBoolean("depthEnabled", c.depthEnabled)
            .putInt("filterIndex", c.filterIndex).putFloat("filterIntensity", c.filterIntensity)
            .putInt("wallpaperSource", c.wallpaperSource)
            .putInt("flipTransition", c.flipTransition).putInt("flipCount", c.flipCount)
            .putString("stickerData", c.stickerData)
            .putBoolean("petEnabled", c.petEnabled).putInt("petType", c.petType)
            .putFloat("petX", c.petX).putFloat("petY", c.petY)
            .putString("customText", c.customText).putInt("textStyle", c.textStyle)
            .putFloat("textSize", c.textSize).putInt("textColorIndex", c.textColorIndex)
            .putFloat("textX", c.textX).putFloat("textY", c.textY)
            .putInt("aodStyle", c.aodStyle).putLong("mediaRev", c.mediaRev)
            .putInt("clockStyle", c.clockStyle).putInt("clockFont", c.clockFont)
            .putFloat("clockWeight", c.clockWeight).putInt("clockColorIndex", c.clockColorIndex)
            .putFloat("clockTransparency", c.clockTransparency)
            .putBoolean("adaptiveClock", c.adaptiveClock).putInt("paletteColor", c.paletteColor)
            .putString("widgets", c.widgets).putBoolean("nowBar", c.nowBar)
            .putInt("shortcutLeft", c.shortcutLeft).putInt("shortcutRight", c.shortcutRight)
            .putInt("frameShape", c.frameShape).putInt("frameColorIndex", c.frameColorIndex)
            .putInt("variation", c.variation).putBoolean("dynamicLock", c.dynamicLock)
            .putInt("ambientWeather", c.ambientWeather).putBoolean("ambientTone", c.ambientTone)
            .putInt("generativeTheme", c.generativeTheme).putBoolean("aodTapShow", c.aodTapShow)
            .putInt("notifStyle", c.notifStyle).putBoolean("aodBattery", c.aodBattery)
            .putLong("timerEndMs", c.timerEndMs)
            .putInt("materialStyle", c.materialStyle)
            .putBoolean("glowAccents", c.glowAccents)
            .putBoolean("vibrantWidgets", c.vibrantWidgets)
            .putBoolean("lockClock", c.lockClock)
            .putBoolean("wallpaperClock", c.wallpaperClock)
            .putBoolean("wallpaperWidgets", c.wallpaperWidgets)
            .putBoolean("wallpaperShortcuts", c.wallpaperShortcuts)
            .putBoolean("wallpaperNowBar", c.wallpaperNowBar)
            .putBoolean("cleanChromeV21", true)
            .putBoolean("wiggleMigrated", true)
            .also { if (sync) it.commit() else it.apply() }
    }
}

/** Pure time formatting — video style: no colon, zero-padded ("0216"). */
object ClockFormat {
    fun time(hour: Int, minute: Int, hour24: Boolean): String {
        val h = if (hour24) hour else when { hour == 0 -> 12; hour > 12 -> hour - 12; else -> hour }
        return "%02d%02d".format(Locale.US, h, minute)
    }
    fun time(now: LocalDateTime, hour24: Boolean) = time(now.hour, now.minute, hour24)
    fun amPm(hour: Int): String = if (hour < 12) "AM" else "PM"
    private val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val dateFmtLong = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)
    fun date(now: LocalDateTime, long: Boolean = false): String =
        now.format(if (long) dateFmtLong else dateFmt)
    /** Milliseconds until the next minute boundary (clock refresh scheduling). */
    fun msToNextMinute(now: LocalDateTime): Long =
        ((60 - now.second) * 1000L - now.nano / 1_000_000L).coerceIn(50L, 60_050L)
}

/** Swipe-up dismiss decision, kept pure for unit tests. */
object GestureLogic {
    /** dragPx is negative when swiping up. Dismiss past 22% of height or a fast fling. */
    fun shouldDismiss(dragPx: Float, heightPx: Float, velocityPxPerSec: Float): Boolean {
        if (heightPx <= 0f) return false
        return dragPx < -heightPx * 0.22f || (dragPx < -heightPx * 0.06f && velocityPxPerSec < -1400f)
    }
    fun clampDrag(dragPx: Float, heightPx: Float): Float =
        max(-heightPx * 0.75f, min(0f, dragPx))
    /** Rubber-band resistance so the sheet feels physical past the threshold. */
    fun resisted(dragPx: Float, heightPx: Float): Float {
        val c = clampDrag(dragPx, heightPx)
        val free = -heightPx * 0.35f
        return if (c >= free) c else free + (c - free) * 0.45f
    }
}

/**
 * Wake-cycle state machine for the trigger service: show Lumina at most once
 * per screen-on cycle, never again after the user has unlocked in that cycle,
 * and reset fully when the screen goes off.
 */
class WakeCycle {
    private var shownThisCycle = false
    private var unlockedThisCycle = false
    var screenOn = false; private set

    /** Returns true when the lock clock should be launched now. */
    fun onScreenOn(enabled: Boolean): Boolean {
        screenOn = true
        if (!enabled || shownThisCycle || unlockedThisCycle) return false
        shownThisCycle = true
        return true
    }
    fun onUserPresent() { unlockedThisCycle = true }
    fun onScreenOff() {
        screenOn = false; shownThisCycle = false; unlockedThisCycle = false
    }
    /** LockActivity finished (swipe/tap) — do not relaunch until next cycle. */
    fun onLockDismissed() { /* shownThisCycle stays true on purpose */ }
}

/**
 * Pure tilt/shake math (fake-sensor unit tested). Accelerometer gravity is
 * low-pass smoothed so motion feels liquid; shake adds an impulse that
 * springs/decays back to rest instead of jittering.
 */
class TiltMath(private val smoothing: Float = 0.12f) {
    var tiltX = 0f; private set   // -1..1, right tilt positive
    var tiltY = 0f; private set   // -1..1, top toward user positive
    var impulse = 0f; private set // 0..~1.5 shake energy, decays
    private var impulseVelocity = 0f
    private var lastMagnitude = 9.81f
    /** Last shake direction (unit-ish, screen axes) + strength, for Wiggle. */
    var shakeDirX = 0f; private set
    var shakeDirY = 0f; private set
    var shakeStrength = 0f; private set
    private var lastAx = 0f; private var lastAy = 9.81f; private var lastAz = 0f
    private var shakeCooldown = 0f

    fun onAccelerometer(ax: Float, ay: Float, az: Float) {
        if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return
        val targetX = (ax / 9.81f).coerceIn(-1f, 1f)
        val targetY = (ay / 9.81f).coerceIn(-1f, 1f)
        tiltX += (targetX - tiltX) * smoothing
        tiltY += (targetY - tiltY) * smoothing
        val magnitude = kotlin.math.sqrt(ax * ax + ay * ay + az * az)
        val jerk = kotlin.math.abs(magnitude - lastMagnitude)
        lastMagnitude = magnitude
        // v2.5 force-proportional (his video): gentle shake = gentle jelly,
        // hard shake = strong jelly. Strength is the measured force above
        // gravity/jerk thresholds — NO fixed-strength floor/trigger.
        val force = ((kotlin.math.abs(magnitude - 9.81f) - 0.8f) / 8f +
            (jerk - 1.8f).coerceAtLeast(0f) / 22f).coerceIn(0f, 2.2f)
        if (force > 0f) {
            impulseVelocity += force * 3.2f
            // Direction the phone was thrown: acceleration delta in screen axes.
            val dx = ax - lastAx; val dy = -(ay - lastAy)
            val len = kotlin.math.sqrt(dx * dx + dy * dy)
            // A stronger follow-up within the cooldown replaces the weaker
            // pending shake instead of being discarded.
            if (len > 1.0f && (shakeCooldown <= 0f || force > shakeStrength)) {
                shakeDirX = dx / len; shakeDirY = dy / len
                shakeStrength = force
                shakeCooldown = 0.10f
            }
        }
        lastAx = ax; lastAy = ay; lastAz = az
    }
    /** Consume a pending directional shake (returns strength, 0 if none). */
    fun consumeShake(): Float { val v = shakeStrength; shakeStrength = 0f; return v }

    fun onGyroscope(rx: Float, ry: Float, rz: Float) {
        if (!rx.isFinite() || !ry.isFinite() || !rz.isFinite()) return
        val spin = kotlin.math.sqrt(rx * rx + ry * ry + rz * rz)
        // Force-proportional flick: faster spin = stronger jelly, no floor.
        val force = ((spin - 1.2f) / 3.5f).coerceIn(0f, 2.2f)
        if (force > 0f) {
            impulseVelocity += force * 2.2f
            if (shakeCooldown <= 0f || force > shakeStrength) {
                // Rotation about Y = sideways flick; about X = up/down flick.
                if (kotlin.math.abs(ry) >= kotlin.math.abs(rx)) {
                    shakeDirX = if (ry > 0) 1f else -1f; shakeDirY = 0f
                } else { shakeDirX = 0f; shakeDirY = if (rx > 0) 1f else -1f }
                shakeStrength = force
                shakeCooldown = 0.10f
            }
        }
    }
    /** Advance the impulse spring. dtSeconds ~ frame time. */
    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        if (shakeCooldown > 0f) shakeCooldown -= dt
        val stiffness = 42f; val damping = 7.5f
        val accel = -stiffness * impulse - damping * impulseVelocity
        impulseVelocity += accel * dt
        impulse = (impulse + impulseVelocity * dt).coerceIn(0f, 1.6f)
        if (impulse < 0.001f && kotlin.math.abs(impulseVelocity) < 0.01f) {
            impulse = 0f; impulseVelocity = 0f
        }
    }
    /** Wallpaper parallax shift in px for a given surface width. */
    fun parallaxX(widthPx: Float, sensitivity: Float) =
        -tiltX * sensitivity * widthPx * 0.035f
    fun parallaxY(heightPx: Float, sensitivity: Float) =
        tiltY * sensitivity * heightPx * 0.022f
    /** Extra refraction offset inside the glass digits, px. */
    fun refractionX(widthPx: Float, sensitivity: Float, refraction: Float) =
        tiltX * sensitivity * refraction * widthPx * 0.02f
    /** Light-sweep centre 0..1 follows tilt. */
    fun sweepPosition() = (0.5f + tiltX * 0.55f).coerceIn(0f, 1f)
    /** Dynamic-effect amplitude multiplier: calm 1, shaken up to ~3.4. */
    fun effectAmplitude() = 1f + impulse * 1.6f
}

/** Brush-mask geometry, pure for tests. Mask is stored at fixed resolution. */
object MaskLogic {
    const val MASK_W = 360
    const val MASK_H = 640
    fun toMaskX(fractionX: Float) = (fractionX.coerceIn(0f, 1f) * MASK_W)
    fun toMaskY(fractionY: Float) = (fractionY.coerceIn(0f, 1f) * MASK_H)
    /** Brush radius in mask px from the UI slider value (0..1).
     * v2.5.1: minimum was 14 (diameter ~7.8% of card, and the slider
     * itself started at 0.1 = ~12.5%) — far too big for detail.
     * Exponential map: min radius 2.5 (diameter ~1.4% of card width,
     * fine detail), max 90, low end truly small. */
    fun brushRadius(slider: Float): Float {
        val t = if (slider.isFinite()) slider.coerceIn(0f, 1f) else 0f
        return 2.5f * Math.pow(36.0, t.toDouble()).toFloat()
    }
    /** Fraction of mask pixels painted (alpha > 0), sampled for speed. */
    fun coverage(pixels: IntArray): Float {
        if (pixels.isEmpty()) return 0f
        var painted = 0; var total = 0
        var i = 0
        while (i < pixels.size) {
            if ((pixels[i] ushr 24) > 0) painted++
            total++; i += 7
        }
        return painted.toFloat() / total
    }
}

/**
 * Wiggle jelly simulation (pure, unit-tested). A 2D under-damped spring:
 * shake/tilt/touch injects velocity or a pull target; the wallpaper mesh
 * vertices follow [posX]/[posY] (roughly -1..1) weighted by the effect-area
 * mask, overshooting 2-4 times before settling to exactly zero.
 */
class WiggleSim {
    var posX = 0f; private set
    var posY = 0f; private set
    var velX = 0f; private set
    var velY = 0f; private set
    var pullX = 0f; private set   // touch-drag target while held
    var pullY = 0f; private set
    var pulling = false; private set
    val active: Boolean get() = pulling ||
        kotlin.math.abs(posX) > 0.0015f || kotlin.math.abs(posY) > 0.0015f ||
        kotlin.math.abs(velX) > 0.01f || kotlin.math.abs(velY) > 0.01f

    /** Throw the jelly: direction follows the shake, strength 0..1. */
    fun impulse(dirX: Float, dirY: Float, strength: Float) {
        if (!dirX.isFinite() || !dirY.isFinite() || !strength.isFinite()) return
        val s = strength.coerceIn(0f, 2.4f)
        velX += dirX * s * 6.8f
        velY += dirY * s * 6.8f
    }
    /** Synthetic impulse for the editor "Test wiggle" button. */
    fun testImpulse() = impulse(0.85f, -0.55f, 0.9f)
    fun setPull(x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        pulling = true
        pullX = x.coerceIn(-1f, 1f); pullY = y.coerceIn(-1f, 1f)
    }
    fun releasePull() { pulling = false; pullX = 0f; pullY = 0f }

    /**
     * Advance. [bounciness] 0..1 maps to damping ratio 0.42..0.07: at the
     * 0.82 default the jelly stretches, wobbles side-to-side ~4 times and
     * settles naturally, like Shahriar's OriginOS video. [tiltBendX/Y] is the
     * gentle continuous bend while the phone is held tilted.
     */
    fun step(dtSeconds: Float, bounciness: Float, tiltBendX: Float = 0f, tiltBendY: Float = 0f) {
        val dt = dtSeconds.coerceIn(0.001f, 0.033f)
        val omega = 7.4f                      // ~1.18 Hz elastic wobble (measured in his video)
        val zeta = 0.50f - bounciness.coerceIn(0f, 1f) * 0.38f // default 0.62 -> zeta 0.26, settles ~1 s like video
        val targetX = if (pulling) pullX else tiltBendX.coerceIn(-0.35f, 0.35f)
        val targetY = if (pulling) pullY else tiltBendY.coerceIn(-0.35f, 0.35f)
        // Sub-step for stability at low frame rates.
        // v2.5.7 isotropic jelly: axes are cross-coupled, so motion in one
        // axis excites wobble in the other. A horizontal brush stroke (or a
        // sideways shake) no longer moves ONLY right-left — the painted
        // area jellies up-down too, and vice versa, like real jelly.
        // Stroke direction never constrains the motion axis.
        val coupling = 0.30f * omega * omega
        val steps = 2; val h = dt / steps
        repeat(steps) {
            val ax = -omega * omega * (posX - targetX) - 2f * zeta * omega * velX +
                coupling * (posY - targetY)
            val ay = -omega * omega * (posY - targetY) - 2f * zeta * omega * velY +
                coupling * (posX - targetX)
            velX += ax * h; velY += ay * h
            posX += velX * h; posY += velY * h
        }
        posX = posX.coerceIn(-1.8f, 1.8f); posY = posY.coerceIn(-1.8f, 1.8f)
        if (!pulling && tiltBendX == 0f && tiltBendY == 0f &&
            kotlin.math.abs(posX) < 0.004f && kotlin.math.abs(posY) < 0.004f &&
            kotlin.math.abs(velX) < 0.04f && kotlin.math.abs(velY) < 0.04f) {
            posX = 0f; posY = 0f; velX = 0f; velY = 0f
        }
    }
    /** Peak pixel displacement for a surface width at a strength setting. */
    companion object {
        fun maxDisplacementPx(widthPx: Float, strength: Float) =
            widthPx * (0.02f + strength.coerceIn(0f, 1f) * 0.10f) // v2.5.8: video-measured ~4% shift
        /** Tilt bend targets, proportional to how far the phone is tilted
         *  (upright = neutral). Same mapping in editor and wallpaper. */
        fun bendX(tiltX: Float, sensitivity: Float) =
            tiltX * 0.24f * sensitivity.coerceIn(0.4f, 1.6f)
        fun bendY(tiltY: Float, sensitivity: Float) =
            (0.92f - tiltY) * 0.18f * sensitivity.coerceIn(0.4f, 1.6f)
        /** Spatial envelope: edges stay anchored so no gaps open at borders. */
        fun envelope(u: Float, v: Float): Float {
            val ex = kotlin.math.sin(Math.PI.toFloat() * u.coerceIn(0f, 1f))
            val ey = kotlin.math.sin(Math.PI.toFloat() * v.coerceIn(0f, 1f))
            return kotlin.math.sqrt(max(0f, ex)) * (0.35f + 0.65f * kotlin.math.sqrt(max(0f, ey)))
        }
    }
}

/** Wallpaper colour filters as 4x5 colour matrices (pure, unit-tested). */
object FilterLogic {
    private fun sat(s: Float): FloatArray {
        val r = 0.213f; val g = 0.715f; val b = 0.072f
        return floatArrayOf(
            r + (1 - r) * s, g - g * s, b - b * s, 0f, 0f,
            r - r * s, g + (1 - g) * s, b - b * s, 0f, 0f,
            r - r * s, g - g * s, b + (1 - b) * s, 0f, 0f,
            0f, 0f, 0f, 1f, 0f)
    }
    private fun target(index: Int): FloatArray = when (index) {
        1 -> floatArrayOf( // Film: lifted blacks, gentle fade, warm highlights
            0.92f, 0.06f, 0.02f, 0f, 14f, 0.03f, 0.90f, 0.04f, 0f, 12f,
            0.02f, 0.05f, 0.88f, 0f, 8f, 0f, 0f, 0f, 1f, 0f)
        2 -> sat(1.65f)                                     // Colorful
        3 -> sat(0f)                                        // Mono
        4 -> floatArrayOf(1.12f, 0f, 0f, 0f, 10f, 0f, 1.02f, 0f, 0f, 4f,
            0f, 0f, 0.82f, 0f, -6f, 0f, 0f, 0f, 1f, 0f)    // Warm
        5 -> floatArrayOf(0.84f, 0f, 0f, 0f, -6f, 0f, 1.0f, 0f, 0f, 2f,
            0f, 0f, 1.16f, 0f, 12f, 0f, 0f, 0f, 1f, 0f)    // Cool
        6 -> floatArrayOf( // Vintage sepia fade
            0.55f, 0.35f, 0.12f, 0f, 18f, 0.38f, 0.48f, 0.10f, 0f, 14f,
            0.28f, 0.30f, 0.32f, 0f, 6f, 0f, 0f, 0f, 1f, 0f)
        7 -> floatArrayOf( // Vivid: saturation + contrast
            1.28f, -0.10f, -0.06f, 0f, -14f, -0.08f, 1.24f, -0.05f, 0f, -12f,
            -0.05f, -0.10f, 1.30f, 0f, -14f, 0f, 0f, 0f, 1f, 0f)
        else -> floatArrayOf(1f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,1f,0f,0f, 0f,0f,0f,1f,0f)
    }
    /** Identity lerped toward the filter by [intensity] 0..1. */
    fun matrix(index: Int, intensity: Float): FloatArray {
        val t = target(index); val k = intensity.coerceIn(0f, 1f)
        val id = target(0)
        return FloatArray(20) { id[it] + (t[it] - id[it]) * k }
    }
}

/** One sticker on the lock screen. type 0..7 drawn shapes, 8 = photo sticker. */
data class Sticker(val type: Int, val x: Float, val y: Float, val scale: Float, val rotation: Float)

object StickerLogic {
    val NAMES = listOf("Star", "Heart", "Flower", "Paw", "Moon", "Sun", "Butterfly", "Crown", "My photo", "Label: Love", "Label: Cool", "Label: Wow")
    fun encode(list: List<Sticker>): String = list.joinToString(";") {
        "%d,%.3f,%.3f,%.3f,%.1f".format(java.util.Locale.US, it.type, it.x, it.y, it.scale, it.rotation)
    }
    fun decode(data: String): List<Sticker> {
        if (data.isBlank()) return emptyList()
        return data.take(4000).split(";").take(50).mapNotNull { part ->
            val f = part.split(",")
            if (f.size != 5) null else runCatching {
                val v = f.drop(1).map { it.toFloat() }
                if (v.any { !it.isFinite() }) null else
                Sticker(f[0].toInt().coerceIn(0, 11), v[0].coerceIn(0f, 1f),
                    v[1].coerceIn(0f, 1f), v[2].coerceIn(0.4f, 2.5f),
                    v[3].coerceIn(-180f, 180f))
            }.getOrNull()
        }
    }
}

/** One-tap combination presets: really set effect+filter+tint+extras. */
object Presets {
    data class Preset(val name: String, val blurb: String, val apply: (LuminaSettings) -> LuminaSettings)
    val ALL = listOf(
        Preset("Natural", "Album photo, soft glass clock") {
            it.copy(dynamicEffect = 4, filterIndex = 0, tintIndex = 0, clockStyle = 0,
                clockSize = 1f, dim = 0.22f, wiggleStrength = 0.6f)
        },
        Preset("Lights", "Glowing light, bright glass") {
            it.copy(dynamicEffect = 6, filterIndex = 7, filterIntensity = 0.6f, tintIndex = 4,
                clockStyle = 0, glassBrightness = 0.85f, glowIntensity = 0.9f)
        },
        Preset("Wiggle Pop", "Jelly wallpaper, vivid colour") {
            it.copy(dynamicEffect = 4, filterIndex = 7, filterIntensity = 0.7f, tintIndex = 1,
                wiggleStrength = 0.85f, wiggleBounciness = 0.8f, clockSize = 1f)
        },
        Preset("Glint Concert", "Holographic sheen on tilt") {
            it.copy(dynamicEffect = 5, filterIndex = 2, filterIntensity = 0.6f, tintIndex = 2,
                glintIntensity = 0.9f, dim = 0.35f)
        },
        Preset("Flip Memories", "Tilt to flip your photos") {
            it.copy(wallpaperSource = 1, flipTransition = 0, dynamicEffect = 4,
                filterIndex = 0, tintIndex = 0)
        },
        Preset("Glowing Garden", "Breathing floral light") {
            it.copy(dynamicEffect = 6, wallpaperSource = 0, wallpaperId = "floral-dawn",
                filterIndex = 4, filterIntensity = 0.5f, tintIndex = 3,
                glowSpeed = 0.45f, glowIntensity = 0.85f)
        },
        Preset("Depth Portrait", "Clock behind your subject") {
            it.copy(depthEnabled = true, effectArea = 1, dynamicEffect = 4,
                filterIndex = 1, filterIntensity = 0.55f, tintIndex = 0)
        },
        Preset("Film Classic", "Faded film, quiet glass") {
            it.copy(dynamicEffect = 0, filterIndex = 1, filterIntensity = 0.9f,
                tintIndex = 4, glassOpacity = 0.35f, dim = 0.32f)
        },
    )
}

/** Flip Cards tilt logic (pure): threshold crossing flips once, with cooldown. */
class FlipLogic(val count: Int) {
    var index = 0; private set
    private var armed = true
    private var cooldown = 0f
    /** Feed tiltX each frame; returns +1/-1 when a flip should start, else 0. */
    fun onTilt(tiltX: Float, dt: Float, animating: Boolean): Int {
        if (cooldown > 0f) cooldown -= dt
        if (count < 2 || animating || cooldown > 0f) return 0
        if (kotlin.math.abs(tiltX) < 0.22f) { armed = true; return 0 }
        if (!armed) return 0
        if (tiltX > 0.55f) { armed = false; cooldown = 0.7f; index = (index + 1) % count; return 1 }
        if (tiltX < -0.55f) { armed = false; cooldown = 0.7f; index = (index - 1 + count) % count; return -1 }
        return 0
    }
    fun setIndex(i: Int) { if (count > 0) index = ((i % count) + count) % count }
}

/** Glint sheen mapping (pure): tilt angle -> sheen centre/strength. */
object GlintLogic {
    fun sheenCentre(tiltX: Float, tiltY: Float) =
        (0.5f + tiltX * 0.85f + tiltY * 0.25f).coerceIn(-0.2f, 1.2f)
    fun sheenStrength(tiltX: Float, tiltY: Float, intensity: Float) =
        (0.25f + kotlin.math.abs(tiltX) * 0.9f + kotlin.math.abs(tiltY) * 0.4f)
            .coerceIn(0f, 1.3f) * intensity.coerceIn(0f, 1f)
}

/** Depth layer offsets (pure): foreground moves more than background. */
object DepthLogic {
    fun backgroundShift(tilt: Float, widthPx: Float, sensitivity: Float) =
        -tilt * sensitivity * widthPx * 0.02f
    fun foregroundShift(tilt: Float, widthPx: Float, sensitivity: Float) =
        -tilt * sensitivity * widthPx * 0.055f
}

/** Video wallpaper state rules (pure, fake-tested). */
object VideoLogic {
    fun shouldPlay(source: Int, visible: Boolean, hasVideo: Boolean) =
        source == 2 && visible && hasVideo
    /** Mesh deformation cannot run over a video surface — UI must say so. */
    fun meshEffectsAvailable(source: Int) = source != 2
}

/** Pet companion state from real clock/battery (pure). */
object PetLogic {
    fun isSleepy(hour: Int) = hour >= 23 || hour < 6
    fun pose(hour: Int, charging: Boolean, impulse: Float): String = when {
        impulse > 0.35f -> "startled"
        charging -> "charging"
        isSleepy(hour) -> "sleepy"
        else -> "idle"
    }
}
