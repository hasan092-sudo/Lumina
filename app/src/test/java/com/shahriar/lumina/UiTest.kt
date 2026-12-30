package com.shahriar.lumina

import androidx.compose.foundation.layout.fillMaxSize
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
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class UiTest {
    @get:Rule val composeRule = createComposeRule()
    private val shotDir = File("../screenshots").apply { mkdirs() }
    private val fixed = LocalDateTime.of(2026, 12, 30, 2, 16)

    @Test fun homeScreenshotAndNavigationTapThrough() {
        var nav: Screen? = null
        composeRule.setContent { LuminaTheme {
            HomeScreen(LuminaSettings(dynamicEffect = 0, tiltEnabled = false), update = {}, onNavigate = { nav = it })
        } }
        composeRule.mainClock.advanceTimeBy(3000)
        composeRule.onRoot().captureRoboImage(File(shotDir, "home.png"))
        composeRule.onNodeWithText("Lumina").assertExists()
        composeRule.onNodeWithText("Effect is OFF").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Wallpaper").performScrollTo().performClick()
        assertEquals(Screen.Wallpaper, nav)
        composeRule.onNodeWithText("Edit & decoration").performScrollTo().performClick()
        assertEquals(Screen.Editor, nav)
        composeRule.onNodeWithText("Customize").performScrollTo().performClick()
        assertEquals(Screen.Customize, nav)
        composeRule.onNodeWithText("Permissions & how it works").performScrollTo().performClick()
        assertEquals(Screen.Permissions, nav)
    }

    @Test fun wallpaperCustomizePermissionsTapThrough() {
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            WallpaperScreen(s, update = { s = it }) {}
        } }
        composeRule.onNodeWithText("Choose my photo").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Deep Ocean").performClick()
        composeRule.onNodeWithText("Wallpaper zoom").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "wallpaper.png"))
    }

    @Test fun customizeTapThrough() {
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            CustomizeScreen(s, update = { s = it }) {}
        } }
        composeRule.onNodeWithText("Clock size").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tint Sky").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("12-hour · 0216 AM").performScrollTo().performClick()
        composeRule.onNodeWithText("Show date").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AOD intro").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Light sweep").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Phone & camera shortcuts").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "customize.png"))
    }

    @Test fun permissionsTapThrough() {
        composeRule.setContent { LuminaTheme { PermissionsScreen(0) {} } }
        composeRule.onNodeWithText("Notifications").assertIsDisplayed()
        composeRule.onNodeWithText("Full-screen clock").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("How it works — honestly").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "permissions.png"))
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
        assertEquals(0.12f, loaded2.clockX); assertEquals(2, loaded2.dynamicEffect)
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

    @Test fun editorTapThroughApplyCancel() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        var applied: LuminaSettings? = null
        var backed = false
        composeRule.setContent { LuminaTheme {
            EditorScreen(LuminaSettings(dynamicEffect = 0, tiltEnabled = false),
                onApply = { applied = it }, onBack = { backed = true })
        } }
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeRule.onNodeWithText("Apply").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Effect Waves").assertExists()
        composeRule.onNodeWithContentDescription("Effect Water Drop").assertExists()
        composeRule.onNodeWithContentDescription("Effect Liquid Glass").assertExists()
        composeRule.onNodeWithContentDescription("Effect area Custom brush").performScrollTo().performClick()
        composeRule.onNodeWithText("Brush size").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Clear painted area").performScrollTo().performClick()
        composeRule.onNodeWithText("Refraction").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tilt & shake effect").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "editor.png"))
        // Cancel discards the draft.
        composeRule.onNodeWithText("Cancel").performScrollTo().performClick()
        assertTrue(backed)
        assertEquals(null, applied)
        // Apply persists draft choices through the callback.
        composeRule.onNodeWithText("Apply").performScrollTo().performClick()
        assertEquals(1, applied?.effectArea)
        WallpaperStore.maskFile(context, "aurora").delete()
    }

    @Test fun editorEffectChoiceScreenshot() {
        // Choosing a dynamic effect starts the live loop: manual clock, capture, done.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { LuminaTheme {
            EditorScreen(LuminaSettings(dynamicEffect = 2, tiltEnabled = false),
                onApply = {}, onBack = {})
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

    @Test fun editorWiggleAndCombinationsTapThrough() {
        var applied: LuminaSettings? = null
        composeRule.setContent { LuminaTheme {
            EditorScreen(LuminaSettings(dynamicEffect = 0, tiltEnabled = false),
                onApply = { applied = it }, onBack = {})
        } }
        composeRule.onNodeWithText("Combinations").assertExists()
        composeRule.onNodeWithContentDescription("Combination Wiggle Pop")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Effect Wiggle").performScrollTo().performClick()
        composeRule.onNodeWithText("Wiggle strength").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Bounciness").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Test wiggle — shake the jelly").performScrollTo().performClick()
        composeRule.onNodeWithText("Depth — clock behind subject").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Filter Film").performScrollTo().performClick()
        // Sticker tray sits in a horizontal row: scroll the page by its heading
        // first, otherwise performScrollTo only scrolls the row sideways.
        composeRule.onNodeWithText("Pet companion").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add sticker Star").performClick()
        composeRule.onNodeWithText("Delete selected sticker").assertExists()
        composeRule.onNodeWithText("Pet companion").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Custom text input").performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(File(shotDir, "editor-wiggle.png"))
        composeRule.onNodeWithText("Apply").performScrollTo().performClick()
        assertEquals(4, applied?.dynamicEffect)
        assertEquals(1, applied?.filterIndex)
        assertTrue((applied?.stickerData ?: "").isNotBlank())
    }

    @Test fun wallpaperSourceTapThrough() {
        composeRule.setContent { LuminaTheme {
            var s by remember { mutableStateOf(LuminaSettings(dynamicEffect = 0, tiltEnabled = false)) }
            WallpaperScreen(s, update = { s = it }) {}
        } }
        composeRule.onNodeWithContentDescription("Wallpaper source Flip Cards")
            .performScrollTo().performClick()
        composeRule.onNodeWithText("Add flip photos").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Flip transition Zoom")
            .performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Wallpaper source Video")
            .performScrollTo().performClick()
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
}
