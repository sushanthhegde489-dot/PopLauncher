package com.sushanth.poplauncher.widgets

import com.sushanth.poplauncher.data.model.GestureActionType
import com.sushanth.poplauncher.data.model.GestureConfig
import com.sushanth.poplauncher.device.AppCandidate
import com.sushanth.poplauncher.device.DeviceVendor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizingTest {

    // Roughly a phone: 8 columns of ~48dp, 12 rows of ~60dp.
    private val cellW = 48f
    private val cellH = 60f

    @Test
    fun fixedSizeWidgetCannotResize() {
        val spec = WidgetSizeSpec(
            minWidthDp = 180f, minHeightDp = 110f,
            resizableHorizontally = false, resizableVertically = false
        )
        val limits = WidgetSizing.limitsFor(spec, cellW, cellH)
        assertTrue(limits.isFixedSize)
        assertEquals(limits.minSpanX, limits.maxSpanX)
        assertEquals(limits.minSpanY, limits.maxSpanY)
        assertEquals(4, limits.defaultSpanX) // ceil((180-8)/48) = 4
        assertEquals(2, limits.defaultSpanY) // ceil((110-8)/60) = 2
    }

    @Test
    fun minResizeSizeIsRespected() {
        val spec = WidgetSizeSpec(minWidthDp = 250f, minHeightDp = 110f, minResizeWidthDp = 140f, minResizeHeightDp = 50f)
        val limits = WidgetSizing.limitsFor(spec, cellW, cellH)
        assertEquals(3, limits.minSpanX) // ceil((140-8)/48)
        assertEquals(1, limits.minSpanY)
        assertEquals(WidgetManager.GRID_COLUMNS, limits.maxSpanX)
        assertEquals(WidgetManager.GRID_ROWS, limits.maxSpanY)
    }

    @Test
    fun minResizeLargerThanMinIsIgnored() {
        val spec = WidgetSizeSpec(minWidthDp = 100f, minHeightDp = 100f, minResizeWidthDp = 300f)
        val limits = WidgetSizing.limitsFor(spec, cellW, cellH)
        assertEquals(2, limits.minSpanX) // falls back to minWidth: ceil(92/48)
    }

    @Test
    fun maxResizeSizeCapsSpan() {
        val spec = WidgetSizeSpec(minWidthDp = 100f, minHeightDp = 100f, maxResizeWidthDp = 200f, maxResizeHeightDp = 180f)
        val limits = WidgetSizing.limitsFor(spec, cellW, cellH)
        assertEquals(4, limits.maxSpanX) // floor(208/48)
        assertEquals(3, limits.maxSpanY) // floor(188/60)
    }

    @Test
    fun oneAxisResizeLocksTheOther() {
        val spec = WidgetSizeSpec(minWidthDp = 180f, minHeightDp = 110f, resizableHorizontally = true, resizableVertically = false)
        val limits = WidgetSizing.limitsFor(spec, cellW, cellH)
        assertTrue(limits.canResizeX)
        assertFalse(limits.canResizeY)
    }

    @Test
    fun targetCellsMapToFineGrid() {
        val spec = WidgetSizeSpec(minWidthDp = 100f, minHeightDp = 100f, targetCellWidth = 4, targetCellHeight = 2)
        val limits = WidgetSizing.limitsFor(spec, cellW, cellH)
        assertEquals(8, limits.defaultSpanX)
        assertEquals(4, limits.defaultSpanY)
    }

    @Test
    fun clampLayoutSnapsFixedWidgetBackToItsSize() {
        val limits = WidgetSpanLimits(4, 4, 2, 2, 4, 2)
        val clamped = WidgetSizing.clampLayout(WidgetLayout("k", 6, 11, 8, 6), limits)
        assertEquals(4, clamped.spanX)
        assertEquals(2, clamped.spanY)
        assertEquals(4, clamped.gridX) // pulled back inside the 8-column grid
        assertEquals(10, clamped.gridY)
    }

    @Test
    fun resizeFromLeftKeepsRightEdge() {
        val limits = WidgetSpanLimits.unconstrained()
        val start = WidgetLayout("k", 4, 0, 2, 2)
        val grown = WidgetSizing.resize(start, ResizeEdges(left = true), -3, 0, limits)
        assertEquals(1, grown.gridX)
        assertEquals(5, grown.spanX)
        assertEquals(start.gridX + start.spanX, grown.gridX + grown.spanX)
    }

    @Test
    fun resizeStopsAtMinAndGridEdge() {
        val limits = WidgetSpanLimits(2, 8, 2, 12, 4, 4)
        val start = WidgetLayout("k", 4, 0, 4, 4)
        assertEquals(2, WidgetSizing.resize(start, ResizeEdges(right = true), -10, 0, limits).spanX)
        assertEquals(4, WidgetSizing.resize(start, ResizeEdges(right = true), 10, 0, limits).spanX) // only 4 columns left
    }

    @Test
    fun resizeIgnoresLockedAxis() {
        val limits = WidgetSpanLimits(4, 4, 2, 6, 4, 2)
        val start = WidgetLayout("k", 0, 0, 4, 2)
        val result = WidgetSizing.resize(start, ResizeEdges(right = true, bottom = true), 3, 3, limits)
        assertEquals(4, result.spanX)
        assertEquals(5, result.spanY)
    }

    @Test
    fun overlapDetection() {
        val others = listOf(WidgetLayout("a", 0, 0, 4, 4), WidgetLayout("b", 4, 4, 4, 4))
        assertTrue(WidgetSizing.overlapsOthers("c", 2, 2, 4, 4, others))
        assertFalse(WidgetSizing.overlapsOthers("c", 4, 0, 4, 4, others))
        assertFalse(WidgetSizing.overlapsOthers("a", 0, 0, 4, 4, others)) // ignores itself
    }

    @Test
    fun vendorDetection() {
        assertEquals(DeviceVendor.NOTHING, DeviceVendor.fromBuild("Nothing", "Nothing"))
        assertEquals(DeviceVendor.SAMSUNG, DeviceVendor.fromBuild("samsung", "samsung"))
        assertEquals(DeviceVendor.OTHER, DeviceVendor.fromBuild("Google", "google"))
        assertTrue(DeviceVendor.NOTHING.ownsPackage("com.nothing.launcher"))
        assertTrue(DeviceVendor.SAMSUNG.ownsPackage(DeviceVendor.SAMSUNG_CLOCK_PACKAGE))
        assertFalse(DeviceVendor.SAMSUNG.ownsPackage("com.google.android.deskclock"))
        assertEquals(0, DeviceVendor.SAMSUNG.featuredRank(DeviceVendor.SAMSUNG_CLOCK_PACKAGE))
        assertEquals(1, DeviceVendor.SAMSUNG.featuredRank(DeviceVendor.SAMSUNG_GALLERY_PACKAGE))
    }

    @Test
    fun moreBrandsAreDetected() {
        assertEquals(DeviceVendor.ONEPLUS, DeviceVendor.fromBuild("OnePlus", "OnePlus"))
        assertEquals(DeviceVendor.OPPO, DeviceVendor.fromBuild("realme", "realme"))
        assertEquals(DeviceVendor.XIAOMI, DeviceVendor.fromBuild("Xiaomi", "Redmi"))
        assertEquals(DeviceVendor.VIVO, DeviceVendor.fromBuild("vivo", "iQOO"))
        assertEquals(DeviceVendor.HUAWEI, DeviceVendor.fromBuild("HONOR", "HONOR"))
    }

    @Test
    fun makerClockBeatsGoogleClock() {
        val google = AppCandidate("com.google.android.deskclock", "DeskClock", isSystemApp = true)
        val samsung = AppCandidate(DeviceVendor.SAMSUNG_CLOCK_PACKAGE, "ClockPackage", isSystemApp = true)
        val picked = DeviceVendor.SAMSUNG.pickPreferred(listOf(google, samsung), DeviceVendor.SAMSUNG.clockPackages)
        assertEquals(samsung, picked)
    }

    @Test
    fun preinstalledNonGoogleAppCountsAsMakerApp() {
        val nothingWallpaper = AppCandidate("com.nothing.wallpaper", "Main", isSystemApp = true)
        val oemOther = AppCandidate("com.someoem.wallpapers", "Main", isSystemApp = true)
        val googleWallpaper = AppCandidate("com.google.android.apps.wallpaper", "Main", isSystemApp = true)
        val photos = AppCandidate("com.example.photos", "Main", isSystemApp = false)
        assertTrue(DeviceVendor.NOTHING.isMakerApp(nothingWallpaper))
        assertTrue(DeviceVendor.NOTHING.isMakerApp(oemOther))
        assertFalse(DeviceVendor.NOTHING.isMakerApp(googleWallpaper))
        assertFalse(DeviceVendor.NOTHING.isMakerApp(photos))
        assertFalse(DeviceVendor.OTHER.isMakerApp(oemOther))
    }

    @Test
    fun noPreferenceOnStockPhones() {
        val google = AppCandidate("com.google.android.deskclock", "DeskClock", isSystemApp = true)
        assertEquals(null, DeviceVendor.OTHER.pickPreferred(listOf(google)))
        assertEquals(null, DeviceVendor.MOTOROLA.pickPreferred(listOf(google)))
    }

    @Test
    fun screenOffGestureRoundTrips() {
        val config = GestureConfig(actionType = GestureActionType.TURN_SCREEN_OFF)
        assertEquals(GestureActionType.TURN_SCREEN_OFF, GestureConfig.fromSerialized(config.toSerialized()).actionType)
    }
}
