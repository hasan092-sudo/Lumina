package com.shahriar.lumina

import android.app.WallpaperManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WallpaperTest {

    @Test fun animatedEffectsNeedFrames() {
        for (effect in intArrayOf(1, 2, 3, 4, 5, 6)) {
            assertTrue("effect $effect",
                LiveWallpaperLogic.needsAnimation(LuminaSettings(dynamicEffect = effect)))
        }
        assertTrue(LiveWallpaperLogic.needsAnimation(
            LuminaSettings(dynamicEffect = 0, petEnabled = true)))
        assertTrue(LiveWallpaperLogic.needsAnimation(
            LuminaSettings(dynamicEffect = 0, wallpaperSource = 1)))
        assertFalse(LiveWallpaperLogic.needsAnimation(
            LuminaSettings(dynamicEffect = 0, tiltEnabled = false)))
    }

    @Test fun frameDelayPausesWhenHidden() {
        val animated = LuminaSettings(dynamicEffect = 4)
        assertEquals(-1L, LiveWallpaperLogic.frameDelayMs(animated, visible = false))
        assertEquals(0L, LiveWallpaperLogic.frameDelayMs(animated, visible = true)) // vsync-paced
        val still = LuminaSettings(dynamicEffect = 0, tiltEnabled = false)
        assertEquals(1000L, LiveWallpaperLogic.frameDelayMs(still, visible = true))
    }

    @Test fun currentWallpaperIdentity() {
        assertTrue(LiveWallpaperLogic.isLuminaWallpaper(
            "com.shahriar.lumina", "com.shahriar.lumina.LuminaWallpaperService"))
        assertFalse(LiveWallpaperLogic.isLuminaWallpaper(
            "com.shahriar.lumina", "com.shahriar.lumina.TriggerService"))
        assertFalse(LiveWallpaperLogic.isLuminaWallpaper(null, null))
        assertFalse(LiveWallpaperLogic.isLuminaWallpaper("com.other", null))
    }

    @Test fun mediaKeyChangesWithMedia() {
        val base = LuminaSettings()
        assertEquals(LiveWallpaperLogic.mediaKey(base),
            LiveWallpaperLogic.mediaKey(base.copy(dim = 0.5f))) // dim: no reload
        assertFalse(LiveWallpaperLogic.mediaKey(base) ==
            LiveWallpaperLogic.mediaKey(base.copy(mediaRev = 1)))
        assertFalse(LiveWallpaperLogic.mediaKey(base) ==
            LiveWallpaperLogic.mediaKey(base.copy(wallpaperId = "custom")))
        assertFalse(LiveWallpaperLogic.mediaKey(base) ==
            LiveWallpaperLogic.mediaKey(base.copy(wallpaperSource = 1, flipCount = 3)))
    }

    @Test fun setIntentTargetsLuminaService() {
        val context = RuntimeEnvironment.getApplication()
        val intent = setAsWallpaperIntent(context)
        assertEquals(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER, intent.action)
        @Suppress("DEPRECATION")
        val component = intent.getParcelableExtra<android.content.ComponentName>(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT)
        assertEquals("com.shahriar.lumina", component?.packageName)
        assertEquals("com.shahriar.lumina.LuminaWallpaperService", component?.className)
    }

    @Test fun notCurrentByDefaultAndSettingsRoundTrip() {
        val context = RuntimeEnvironment.getApplication()
        assertFalse(isLuminaCurrentWallpaper(context))
        val store = SettingsStore(context)
        store.save(LuminaSettings(dynamicEffect = 5, wallpaperId = "custom", mediaRev = 7))
        val loaded = store.load()
        assertEquals(5, loaded.dynamicEffect)
        assertEquals("custom", loaded.wallpaperId)
        assertEquals(7L, loaded.mediaRev)
    }
}
