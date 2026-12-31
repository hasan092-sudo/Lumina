package com.shahriar.lumina

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import org.junit.Test

/** v1.2: tab history, both-edge swipe-back, control map, add-photo rules. */
class NavTest {

    @Test fun historyWalksBackThroughVisits() {
        val h = NavHistory()
        assertEquals(Tab.Home, h.current)
        assertFalse(h.canGoBack)
        assertNull(h.back())
        h.visit(Tab.Wallpaper); h.visit(Tab.Effects); h.visit(Tab.Decorate)
        assertEquals(Tab.Decorate, h.current)
        assertEquals(Tab.Effects, h.back())
        assertEquals(Tab.Wallpaper, h.back())
        assertEquals(Tab.Home, h.back())
        assertNull(h.back())
    }

    @Test fun revisitingTabPopsToItAndSameTabIsNoOp() {
        val h = NavHistory()
        h.visit(Tab.Wallpaper); h.visit(Tab.Effects); h.visit(Tab.Effects)
        assertEquals(3, h.depth)
        h.visit(Tab.Wallpaper) // already in stack: pop back to it
        assertEquals(Tab.Wallpaper, h.current)
        assertEquals(Tab.Home, h.back())
    }

    @Test fun bothEdgesStartSwipeBack() {
        val width = 1080f; val edge = 84f // ~28dp at 3x
        assertEquals(1, SwipeBackLogic.edgeDirection(0f, width, edge))
        assertEquals(1, SwipeBackLogic.edgeDirection(84f, width, edge))
        assertEquals(-1, SwipeBackLogic.edgeDirection(width, width, edge))
        assertEquals(-1, SwipeBackLogic.edgeDirection(width - 84f, width, edge))
        assertEquals(0, SwipeBackLogic.edgeDirection(width / 2, width, edge))
        assertEquals(0, SwipeBackLogic.edgeDirection(200f, width, edge))
        assertEquals(0, SwipeBackLogic.edgeDirection(width - 200f, width, edge))
    }

    @Test fun horizontalIntentBothDirectionsAndVerticalWins() {
        val slop = 24f
        assertTrue(SwipeBackLogic.isHorizontalIntent(80f, 10f, slop, direction = 1))
        assertTrue(SwipeBackLogic.isHorizontalIntent(-80f, 10f, slop, direction = -1))
        // Wrong-way travel from an edge is not a back gesture.
        assertFalse(SwipeBackLogic.isHorizontalIntent(-80f, 10f, slop, direction = 1))
        assertFalse(SwipeBackLogic.isHorizontalIntent(80f, 10f, slop, direction = -1))
        // Vertical scroll near the edge is never hijacked.
        assertFalse(SwipeBackLogic.isHorizontalIntent(40f, 120f, slop, direction = 1))
        assertFalse(SwipeBackLogic.isHorizontalIntent(-40f, 120f, slop, direction = -1))
        // Under slop: not claimed yet (sliders/brush keep their touches).
        assertFalse(SwipeBackLogic.isHorizontalIntent(10f, 2f, slop, direction = 1))
    }

    @Test fun commitThresholdAndFlingBothDirections() {
        val width = 1080f
        // Past 26% travel commits, either edge.
        assertTrue(SwipeBackLogic.shouldCommit(300f, 0f, width, direction = 1))
        assertTrue(SwipeBackLogic.shouldCommit(-300f, 0f, width, direction = -1))
        // Short travel springs back.
        assertFalse(SwipeBackLogic.shouldCommit(120f, 0f, width, direction = 1))
        assertFalse(SwipeBackLogic.shouldCommit(-120f, 0f, width, direction = -1))
        // Fast fling commits with less travel, direction must match.
        assertTrue(SwipeBackLogic.shouldCommit(90f, 1200f, width, direction = 1))
        assertTrue(SwipeBackLogic.shouldCommit(-90f, -1200f, width, direction = -1))
        assertFalse(SwipeBackLogic.shouldCommit(90f, -1200f, width, direction = 1))
        assertFalse(SwipeBackLogic.shouldCommit(-90f, 1200f, width, direction = -1))
        // Progress is symmetric.
        assertEquals(0.5f, SwipeBackLogic.progress(540f, width), 0.001f)
        assertEquals(0.5f, SwipeBackLogic.progress(-540f, width), 0.001f)
    }

    @Test fun everyControlMappedExactlyOnce() {
        val names = ControlMap.entries.map { it.first }
        assertEquals("duplicate controls in map", names.size, names.distinct().size)
        assertTrue("map should cover the whole app", names.size >= 45)
        // Every tab owns controls; nothing is orphaned.
        Tab.entries.forEach { tab ->
            assertTrue("$tab has no controls",
                ControlMap.entries.any { it.second == tab })
        }
    }

    @Test fun addPhotoChangesOnlyWallpaper() {
        val before = LuminaSettings(
            enabled = true, wallpaperId = "ocean", wallpaperSource = 1, flipCount = 3,
            dynamicEffect = 5, filterIndex = 6, filterIntensity = 0.4f,
            stickerData = "0:0.5:0.5:1.0:0", petEnabled = true, petType = 2,
            customText = "Shahriar", clockSize = 0.9f, tintIndex = 3,
            hour24 = false, wiggleStrength = 0.33f, depthEnabled = true,
        )
        val after = PhotoApply.applied(before)
        assertEquals("custom", after.wallpaperId)
        assertEquals(0, after.wallpaperSource)
        // Everything else untouched.
        assertEquals(before.copy(wallpaperId = "custom", wallpaperSource = 0,
            mediaRev = after.mediaRev), after)
        assertEquals(3, after.flipCount) // flip photos stay saved
        assertTrue(after.mediaRev > before.mediaRev)
    }

    @Test fun replacingPhotoAgainStillChangesState() {
        // v1.3 bug: wallpaperId stayed "custom", so remember(wallpaperId)
        // never reloaded and the new photo only showed after re-entering.
        val first = PhotoApply.applied(LuminaSettings(wallpaperId = "custom"))
        val second = PhotoApply.applied(first)
        assertTrue(second.mediaRev > first.mediaRev)
        assertTrue(second != first)
    }

    @Test fun cancelPickerChangesNothing() {
        val before = LuminaSettings(wallpaperId = "rose", wallpaperSource = 2,
            dynamicEffect = 4, customText = "Hi", petEnabled = true)
        assertEquals(before, PhotoApply.cancelled(before))
    }

    @Test fun sheetHeightsAreScreenProportions() {
        // Tall phone 914dp: peek 25%, expanded 55% — clock never clipped.
        assertEquals(255.92f, SheetLayout.height(914.dp, false).value, 0.01f)
        assertEquals(502.7f, SheetLayout.height(914.dp, true).value, 0.01f)
        assertTrue(SheetLayout.PEEK_FRACTION in 0.25f..0.31f)
        assertTrue(SheetLayout.EXPANDED_FRACTION in 0.50f..0.60f)
        // Canvas above peek sheet + ~10% nav stays dominant.
        assertTrue(SheetLayout.canvasVisibleFraction(0.10f) >= 0.60f)
    }

    @Test fun pillGeometryStaysInsideBar() {
        val seg = PillLayout.segmentWidth(383.dp, 5)
        assertEquals(76.6f, seg.value, 0.01f)
        // Spring overshoot beyond either end is clamped inside.
        assertEquals(0f, PillLayout.clampedOffsetPx(-40f, 1005f, 201f), 0.01f)
        assertEquals(804f, PillLayout.clampedOffsetPx(900f, 1005f, 201f), 0.01f)
        assertEquals(402f, PillLayout.clampedOffsetPx(402f, 1005f, 201f), 0.01f)
    }

    @Test fun clockDigitsNeverOverlap() {
        // Wide glyphs (like a phone font with negative side bearings):
        // boxes must still be separated by the fixed gap at max size.
        for (time in listOf("0642", "2322", "8888", "1031", "1036")) {
            val layout = ClockLayout.layout(time, 1080f * 0.97f * 1.12f) { 0.62f }
            val half = ClockLayout.SQUEEZE * 0.62f * layout.textSize / 2f
            for (i in 0 until time.length - 1) {
                val gap = (layout.centers[i + 1] - half) - (layout.centers[i] + half)
                assertTrue("digits $i/${i + 1} of $time overlap: gap=$gap", gap > 24f)
            }
            assertTrue(layout.centers.first() - half >= -1080f * 0.97f * 1.12f / 2f - 1f)
            assertTrue(layout.centers.last() + half <= 1080f * 0.97f * 1.12f / 2f + 1f)
        }
    }
}
