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
