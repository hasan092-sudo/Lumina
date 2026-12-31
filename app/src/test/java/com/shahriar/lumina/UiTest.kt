package com.shahriar.lumina

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class UiTest {
    @get:Rule val composeRule = createComposeRule()
    private val shotDir = File("../screenshots").apply { mkdirs() }
    private val fixed = LocalDateTime.of(2026, 12, 30, 2, 16)

    /** Sheet content scrolls in the real shell; mirror that in tab tests. */
    @androidx.compose.runtime.Composable
    private fun SheetScroll(content: @androidx.compose.runtime.Composable () -> Unit) {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(18.dp)) { content() }
    }

    @Test fun homeTabScreenshotChipsAndAddPhoto() {
        var goTo: Tab? = null
        composeRule.setContent { LuminaTheme {
            SheetScroll { HomeTab(LuminaSettings(dynamicEffect = 4, tiltEnabled = false),
                update = {}, onGoTo = { goTo = it },
                scrollState = androidx.compose.foundation.ScrollState(0)) }
        } }
        composeRule.mainClock.advanceTimeBy(3000)
        composeRule.onRoot().captureRoboImage(File(shotDir, "tab-home.png"))
        composeRule.onNodeWithText("Effect is OFF").assertExists()
        composeRule.onNodeWithText("Effect is OFF").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Preview — shake your device").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Live wallpaper").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Set as wallpaper")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Setup Effect Wiggle").performScrollTo().performClick()
        assertEquals(Tab.Effects, goTo)
        composeRule.onNodeWithContentDescription("Setup Clock 24-hour").performScrollTo().performClick()
        assertEquals(Tab.Clock, goTo)
    }

    @Test fun bottomNavAndSwipeBackContainerScreenshot() {
        var selected: Tab? = null
        composeRule.setContent { LuminaTheme {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                    SwipeBackContainer(enabled = true, onBack = {}, testOffsetPx = 260f) {
                        SheetScroll { HomeTab(LuminaSettings(dynamicEffect = 0, tiltEnabled = false),
                            update = {}, onGoTo = {},
                            scrollState = androidx.compose.foundation.ScrollState(0)) }
                    }
                }
                BottomNav(Tab.Effects) { selected = it }
            }
        } }
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.onRoot().captureRoboImage(File(shotDir, "swipe-back-mid.png"))
        listOf("Home", "Wallpaper", "Effects", "Decorate", "Clock").forEach { label ->
            composeRule.onNodeWithContentDescription("Tab $label").assertIsDisplayed()
        }
        composeRule.onNodeWithContentDescription("Tab Decorate").performClick()
        assertEquals(Tab.Decorate, selected)
    }

    @Test fun wallpaperTabTapThrough() {
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            SheetScroll { WallpaperTab(s, update = { s = it },
                scrollState = androidx.compose.foundation.ScrollState(0)) }
        } }
        composeRule.onNodeWithText("Source").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Wallpaper source Built-in")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Panel tab Choose").performClick()
        composeRule.onNodeWithContentDescription("Deep Ocean").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Panel tab Frame").performClick()
        composeRule.onNodeWithText("Wallpaper zoom").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pinch crop").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reset crop").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "tab-wallpaper.png"))
    }

    @Test fun clockTabTapThrough() {
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            SheetScroll { ClockTab(s, update = { s = it }, resumeTick = 0,
                scrollState = androidx.compose.foundation.ScrollState(0), onResetAll = {}) }
        } }
        composeRule.onNodeWithText("Clock size").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Time format 12-hour")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Panel tab Glass").performClick()
        composeRule.onNodeWithText("Glass opacity").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tint Sky").performScrollTo().performClick()
        composeRule.onNodeWithText("Refraction").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Panel tab Animation").performClick()
        composeRule.onNodeWithText("AOD intro").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tilt & shake effect").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Panel tab Permissions").performClick()
        composeRule.onNodeWithText("Notifications").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("How it works — honestly").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reset all settings").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "tab-clock.png"))
    }

    @Test fun splashAndLogoScreenshot() {
        var done = false
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { LuminaTheme { SplashOverlay { done = true } } }
        composeRule.mainClock.advanceTimeBy(700)
        composeRule.onNodeWithText("Lumina").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "splash.png"))
        composeRule.mainClock.advanceTimeBy(4000)
        assertTrue("splash finishes and hands over", done)
    }

    @Test fun logoMarkLargeScreenshot() {
        composeRule.setContent { LuminaTheme {
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().androidxBackground(),
                contentAlignment = androidx.compose.ui.Alignment.Center) {
                LogoMark(Modifier.fillMaxSize())
            }
        } }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onRoot().captureRoboImage(File(shotDir, "logo-large.png"))
    }

    @Test fun settingsPersistRoundTrip() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(context)
        val s = LuminaSettings(enabled = true, wallpaperId = "ocean", zoom = 1.4f, hour24 = false,
            tintIndex = 2, aodIntro = false)
        store.save(s)
        val loaded = store.load()
        assertTrue(loaded.enabled); assertEquals("ocean", loaded.wallpaperId)
        assertEquals(1.4f, loaded.zoom); assertFalse(loaded.hour24)
        assertEquals(2, loaded.tintIndex); assertFalse(loaded.aodIntro)
        val s2 = LuminaSettings(clockX = 0.12f, clockY = -0.08f, wallpaperOffsetX = 0.1f,
            tiltEnabled = false, tiltSensitivity = 1.5f, refraction = 0.9f,
            dynamicEffect = 2, effectArea = 1)
        store.save(s2); val loaded2 = store.load()
        // v1.3: legacy clock drag offsets migrate to the fixed centred clock.
        assertEquals(0f, loaded2.clockX); assertEquals(0f, loaded2.clockY)
        assertEquals(2, loaded2.dynamicEffect)
        assertEquals(1, loaded2.effectArea); assertFalse(loaded2.tiltEnabled)
        assertEquals(0.9f, loaded2.refraction)
        store.save(LuminaSettings()) // leave clean state for other tests
    }

    @Test fun lockClockGlassScreenshot() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            LuminaTheme {
                LockScreen(settings = LuminaSettings(), onDismiss = {}, onShortcut = {},
                    fixedTime = fixed, startExpanded = true)
            }
        }
        composeRule.onNodeWithContentDescription("Unlock").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Phone").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Camera").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-glass.png"))
    }

    @Test fun lockClockAodScreenshot() {
        // AOD phase: progress starts at 0, screenshot before expansion finishes.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            LuminaTheme {
                LockScreen(settings = LuminaSettings(aodIntro = true), onDismiss = {}, onShortcut = {},
                    fixedTime = fixed, startExpanded = false)
            }
        }
        composeRule.mainClock.advanceTimeBy(120)
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-aod.png"))
    }

    @Test fun lockClockCustomPhotoTintScreenshot() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            LuminaTheme {
                LockScreen(settings = LuminaSettings(wallpaperId = "rose", tintIndex = 3, hour24 = false),
                    onDismiss = {}, onShortcut = {}, fixedTime = LocalDateTime.of(2026, 12, 30, 14, 16),
                    startExpanded = true)
            }
        }
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-rose-12h.png"))
    }

    @Test fun effectsTabAutoSaveTapThrough() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        var saved: LuminaSettings? = null
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            SheetScroll { EffectsTab(s, update = { s = it; saved = it },
                scrollState = androidx.compose.foundation.ScrollState(0)) }
        } }
        composeRule.onNodeWithText("Combinations").assertExists()
        composeRule.onNodeWithContentDescription("Effect Waves").assertExists()
        composeRule.onNodeWithContentDescription("Effect Water Drop").assertExists()
        composeRule.onNodeWithContentDescription("Effect Liquid Glass").assertExists()
        // Auto-save: choosing an effect writes through immediately, no Apply.
        composeRule.onNodeWithContentDescription("Panel tab Effect area").performClick()
        composeRule.onNodeWithContentDescription("Effect area Custom")
            .performScrollTo().performClick()
        assertEquals(1, saved?.effectArea)
        composeRule.onNodeWithText("Brush size").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Clear area").performScrollTo().performClick()
        composeRule.onNodeWithText("Depth — clock behind subject").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "tab-effects.png"))
        WallpaperStore.maskFile(context, "aurora").delete()
    }

    @Test fun effectsWiggleScreenshot() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { LuminaTheme {
            SheetScroll { EffectsTab(LuminaSettings(dynamicEffect = 2, tiltEnabled = false),
                update = {}, scrollState = androidx.compose.foundation.ScrollState(0)) }
        } }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.onRoot().captureRoboImage(File(shotDir, "editor-waves.png"))
    }

    @Test fun maskPersistRoundTrip() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val mask = WallpaperStore.loadMask(context, "ocean")
        val canvas = android.graphics.Canvas(mask)
        canvas.drawCircle(180f, 320f, 60f, android.graphics.Paint().apply { color = android.graphics.Color.WHITE })
        WallpaperStore.saveMask(context, "ocean", mask)
        val reloaded = WallpaperStore.loadMask(context, "ocean")
        val px = IntArray(reloaded.width * reloaded.height)
        reloaded.getPixels(px, 0, reloaded.width, 0, 0, reloaded.width, reloaded.height)
        assertTrue(MaskLogic.coverage(px) > 0.005f)
        // clean up
        WallpaperStore.maskFile(context, "ocean").delete()
    }


    private fun checkerBitmap(): android.graphics.Bitmap {
        val bmp = android.graphics.Bitmap.createBitmap(720, 1280, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint()
        val cell = 90
        for (y in 0 until 1280 step cell) for (x in 0 until 720 step cell) {
            paint.color = if (((x / cell) + (y / cell)) % 2 == 0)
                android.graphics.Color.rgb(245, 158, 11) else android.graphics.Color.rgb(30, 27, 75)
            c.drawRect(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat(), paint)
        }
        paint.color = android.graphics.Color.WHITE
        c.drawCircle(360f, 640f, 150f, paint)
        return bmp
    }

    @Test fun lockWiggleMidDeformScreenshot() {
        // Checker pattern makes mesh deformation provable: straight grid bends.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { LuminaTheme {
            LockScreen(settings = LuminaSettings(dynamicEffect = 4, wiggleStrength = 1f,
                effectArea = 0, dim = 0.05f),
                onDismiss = {}, onShortcut = {}, fixedTime = fixed, startExpanded = true,
                testWiggleX = 0.95f, testWiggleY = -0.55f, testWallpaper = checkerBitmap())
        } }
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-wiggle.png"))
    }

    @Test fun lockGlintGlowFilmScreenshots() {
        composeRule.mainClock.autoAdvance = false
        var effect by mutableStateOf(5)
        composeRule.setContent { LuminaTheme {
            LockScreen(settings = LuminaSettings(dynamicEffect = effect, glintIntensity = 1f,
                glowIntensity = 1f, filterIndex = if (effect == 0) 1 else 0, filterIntensity = 1f,
                wallpaperId = "floral-dawn"),
                onDismiss = {}, onShortcut = {}, fixedTime = fixed, startExpanded = true)
        } }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-glint.png"))
        effect = 6
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-glowing.png"))
        effect = 0
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-film.png"))
    }

    @Test fun lockDepthStickersPetTextScreenshot() {
        composeRule.mainClock.autoAdvance = false
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // Paint a subject mask (centre blob) so depth foreground covers clock.
        val mask = WallpaperStore.loadMask(context, "aurora")
        val mc = android.graphics.Canvas(mask)
        mc.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        mc.drawCircle(180f, 300f, 130f, android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE })
        WallpaperStore.saveMask(context, "aurora", mask)
        composeRule.setContent { LuminaTheme {
            LockScreen(settings = LuminaSettings(dynamicEffect = 4, depthEnabled = true,
                effectArea = 1, petEnabled = true, petType = 0, petX = 0.8f, petY = 0.74f,
                customText = "Shahriar", textY = 0.56f,
                stickerData = StickerLogic.encode(listOf(
                    Sticker(0, 0.16f, 0.52f, 1.1f, 12f), Sticker(1, 0.86f, 0.44f, 1f, -10f),
                    Sticker(2, 0.2f, 0.82f, 1.2f, 0f)))),
                onDismiss = {}, onShortcut = {}, fixedTime = fixed, startExpanded = true,
                testWiggleX = 0.5f, testWiggleY = 0.3f)
        } }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-depth-pet.png"))
        WallpaperStore.maskFile(context, "aurora").delete()
    }

    @Test fun flipTransitionScreenshot() {
        composeRule.mainClock.autoAdvance = false
        val a = WallpaperStore.generate(BUILTIN_WALLPAPERS[0])
        val b = WallpaperStore.generate(BUILTIN_WALLPAPERS[2])
        composeRule.setContent { LuminaTheme {
            GlassClock(settings = LuminaSettings(dynamicEffect = 0, wallpaperSource = 1,
                flipTransition = 0),
                wallpaper = a, blurred = a, timeText = "0216",
                dateText = "Wednesday, December 30", amPm = null,
                progress = 1f, sweep = -1f, modifier = Modifier.fillMaxSize(),
                flipNext = b, flipProgress = 0.35f, flipDirection = 1)
        } }
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-flip.png"))
    }

    @Test fun effectsWiggleCombinationsAndDecorateTapThrough() {
        var saved: LuminaSettings? = null
        var decorate by mutableStateOf(false)
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            if (!decorate) {
                SheetScroll { EffectsTab(s, update = { s = it; saved = it },
                    scrollState = androidx.compose.foundation.ScrollState(0)) }
            } else {
                SheetScroll { DecorateTab(s, update = { s = it; saved = it },
                    scrollState = androidx.compose.foundation.ScrollState(0)) }
            }
        } }
        composeRule.onNodeWithContentDescription("Panel tab Combinations").performClick()
        composeRule.onNodeWithContentDescription("Combination Wiggle Pop")
            .performScrollTo().performClick()
        assertEquals(4, saved?.dynamicEffect)
        composeRule.onNodeWithContentDescription("Panel tab Dynamic effects").performClick()
        composeRule.onNodeWithContentDescription("Effect Wiggle").performScrollTo().performClick()
        composeRule.onNodeWithText("Wiggle strength").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Bounciness").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Test wiggle — shake the jelly").performScrollTo().performClick()
        composeRule.onRoot().captureRoboImage(File(shotDir, "editor-wiggle.png"))
        decorate = true
        composeRule.onNodeWithContentDescription("Filter Film").performScrollTo().performClick()
        assertEquals(1, saved?.filterIndex)
        composeRule.onNodeWithContentDescription("Panel tab Pet").performClick()
        composeRule.onNodeWithText("Show pet companion").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Panel tab Stickers").performClick()
        composeRule.onNodeWithContentDescription("Add sticker Star")
            .performScrollTo().performClick()
        assertTrue((saved?.stickerData ?: "").isNotBlank())
        composeRule.onNodeWithText("Delete selected sticker").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Panel tab Text").performClick()
        composeRule.onNodeWithContentDescription("Custom text input").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "tab-decorate.png"))
    }

    @Test fun wallpaperSourceTapThrough() {
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            SheetScroll { WallpaperTab(s, update = { s = it },
                scrollState = androidx.compose.foundation.ScrollState(0)) }
        } }
        composeRule.onNodeWithContentDescription("Wallpaper source Flip Cards")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Panel tab Choose").performClick()
        composeRule.onNodeWithText("Add flip photos").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Flip transition Zoom")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Panel tab Source").performClick()
        composeRule.onNodeWithContentDescription("Wallpaper source Video")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Panel tab Choose").performClick()
        composeRule.onNodeWithText("Choose my video").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "wallpaper-sources.png"))
    }

    @Test fun newSettingsPersistRoundTrip() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(context)
        val s = LuminaSettings(dynamicEffect = 5, wiggleStrength = 0.33f, wiggleBounciness = 0.9f,
            glintIntensity = 0.4f, glowSpeed = 0.8f, depthEnabled = true, filterIndex = 6,
            wallpaperSource = 1, flipTransition = 3, flipCount = 3,
            stickerData = StickerLogic.encode(listOf(Sticker(2, 0.3f, 0.3f, 1.4f, 20f))),
            petEnabled = true, petType = 2, customText = "Hello", textStyle = 1, aodStyle = 2)
        store.save(s)
        val loaded = store.load()
        assertEquals(5, loaded.dynamicEffect)
        assertEquals(0.33f, loaded.wiggleStrength)
        assertTrue(loaded.depthEnabled)
        assertEquals(6, loaded.filterIndex)
        assertEquals(1, loaded.wallpaperSource)
        assertEquals(3, loaded.flipCount)
        assertEquals(1, StickerLogic.decode(loaded.stickerData).size)
        assertTrue(loaded.petEnabled); assertEquals(2, loaded.petType)
        assertEquals("Hello", loaded.customText)
        assertEquals(2, loaded.aodStyle)
        // Deliberate None after migration is respected (not forced back to Wiggle).
        store.save(LuminaSettings(dynamicEffect = 0))
        assertEquals(0, store.load().dynamicEffect)
        store.save(LuminaSettings())
    }

    @Test fun manifestDeclaresLockAndService() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val pm = context.packageManager
        val lock = pm.getActivityInfo(android.content.ComponentName(context, LockActivity::class.java), 0)
        assertFalse(lock.exported)
        val perms = pm.getPackageInfo(context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions?.toList() ?: emptyList()
        assertTrue(perms.contains("android.permission.USE_FULL_SCREEN_INTENT"))
        assertTrue(perms.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
        assertFalse("Lumina must have no internet permission", perms.contains("android.permission.INTERNET"))
    }

    // v1.4: full-screen canvas + bottom sheet + toolbar, per area.
    private fun canvasShot(tab: Tab, file: String, sheetText: String) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { LuminaTheme { LuminaApp(initialTab = tab) } }
        composeRule.mainClock.advanceTimeBy(4000)
        composeRule.onNodeWithContentDescription("Live preview").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add or change photo").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Expand controls").assertIsDisplayed()
        listOf("Home", "Wallpaper", "Effects", "Decorate", "Clock").forEach { label ->
            composeRule.onNodeWithContentDescription("Tab $label").assertIsDisplayed()
        }
        composeRule.onNodeWithText(sheetText).assertExists()
        // v1.6 density gate: first controls visible inside the peek panel,
        // no help paragraphs in peek.
        val sheetBounds = composeRule.onNodeWithContentDescription("Controls sheet")
            .fetchSemanticsNode().boundsInRoot
        val controlBounds = composeRule.onNodeWithText(sheetText)
            .fetchSemanticsNode().boundsInRoot
        assertTrue("peek control $sheetText $controlBounds must be inside sheet $sheetBounds",
            controlBounds.top >= sheetBounds.top - 1f &&
            controlBounds.bottom <= sheetBounds.bottom + 1f)
        composeRule.onNodeWithText("How it works — honestly").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Close panel").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Preview — tilt your device").assertIsDisplayed()
        // v1.4.1 layout gates at real tall-phone aspect (1080x2400):
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val sheet = composeRule.onNodeWithContentDescription("Controls sheet")
            .fetchSemanticsNode().boundsInRoot
        val sheetFrac = sheet.height / root.height
        assertTrue("sheet peek fraction $sheetFrac must be ~0.28",
            sheetFrac in 0.24f..0.32f)
        val pill = composeRule.onNodeWithContentDescription("Nav selection pill")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("nav pill $pill must stay inside root $root",
            pill.left >= root.left - 1f && pill.right <= root.right + 1f)
        val tabNode = composeRule.onNodeWithContentDescription("Tab ${tab.label}")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("pill $pill must align with selected tab $tabNode",
            kotlin.math.abs(pill.left - tabNode.left) < 4f &&
            kotlin.math.abs(pill.width - tabNode.width) < 4f)
        composeRule.onRoot().captureRoboImage(File(shotDir, file))
        // Expanded panel shot for the same area.
        composeRule.onNodeWithContentDescription("Expand controls").performClick()
        composeRule.mainClock.advanceTimeBy(3000)
        composeRule.onRoot().captureRoboImage(
            File(shotDir, file.replace(".png", "-expanded.png")))
        composeRule.onNodeWithContentDescription("Collapse controls").performClick()
        composeRule.mainClock.advanceTimeBy(3000)
    }

    @Test fun canvasHomeScreenshot() = canvasShot(Tab.Home, "canvas-home.png", "Effect is OFF")
    @Test fun canvasWallpaperScreenshot() = canvasShot(Tab.Wallpaper, "canvas-wallpaper.png", "Source")
    @Test fun canvasEffectsScreenshot() = canvasShot(Tab.Effects, "canvas-effects.png", "Dynamic effects")
    @Test fun canvasDecorateScreenshot() = canvasShot(Tab.Decorate, "canvas-decorate.png", "Filters")
    @Test fun canvasClockScreenshot() = canvasShot(Tab.Clock, "canvas-clock.png", "Clock size")

    @Test fun lockClockDigitsNoOverlapScreenshot() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            LuminaTheme {
                LockScreen(settings = LuminaSettings(clockSize = 1.12f, tiltEnabled = false),
                    onDismiss = {}, onShortcut = {},
                    fixedTime = LocalDateTime.of(2026, 12, 31, 6, 42),
                    startExpanded = true)
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onRoot().captureRoboImage(File(shotDir, "lock-0642.png"))
    }

    @Test fun canvasClockSheetExpandedScreenshot() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { LuminaTheme { LuminaApp(initialTab = Tab.Clock) } }
        composeRule.mainClock.advanceTimeBy(4000)
        composeRule.onNodeWithContentDescription("Expand controls").performClick()
        composeRule.mainClock.advanceTimeBy(3000)
        composeRule.onNodeWithContentDescription("Collapse controls").assertIsDisplayed()
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val sheet = composeRule.onNodeWithContentDescription("Controls sheet")
            .fetchSemanticsNode().boundsInRoot
        val frac = sheet.height / root.height
        assertTrue("expanded sheet fraction $frac must be ~0.55", frac in 0.50f..0.60f)
        composeRule.onRoot().captureRoboImage(File(shotDir, "canvas-clock-expanded.png"))
        // Collapse back to peek.
        composeRule.onNodeWithContentDescription("Collapse controls").performClick()
        composeRule.mainClock.advanceTimeBy(3000)
        composeRule.onNodeWithContentDescription("Expand controls").assertIsDisplayed()
    }
}
