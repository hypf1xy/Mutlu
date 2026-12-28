package com.hafif.launcher.ui

import androidx.compose.ui.geometry.Offset
import com.hafif.launcher.bridge.IconShape
import com.hafif.launcher.cache.IconRenderConfig
import com.hafif.launcher.cache.computeAdaptiveInsetFraction
import com.hafif.launcher.cache.computeTransparentBorderRatio
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.ui.home.classifySplitSwipeDown
import com.hafif.launcher.ui.home.hitTestExternalDragCell
import com.hafif.launcher.ui.home.moveControlPanelTile
import com.hafif.launcher.ui.home.resolveDockSurfaceAlpha
import com.hafif.launcher.ui.home.resolveFolderOpenLabelsVisible
import com.hafif.launcher.ui.home.shouldRenderDockRow
import com.hafif.launcher.ui.home.shouldShowOpenFolderChrome
import com.hafif.launcher.ui.home.toggleControlPanelTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1FeaturesUnitTest {

    @Test
    fun adaptiveNormalizationComputesInsetAndCacheSignature() {
        val w = 16
        val h = 16
        val opaque = IntArray(w * h) { 0xFF112233.toInt() }
        assertEquals(0f, computeTransparentBorderRatio(opaque, w, h), 0.001f)
        assertEquals(0f, computeAdaptiveInsetFraction(true, false, 0f), 0.001f)

        val padded = IntArray(w * h) { 0x00000000 }
        for (y in 4 until 12) {
            for (x in 4 until 12) {
                padded[y * w + x] = 0xFF112233.toInt()
            }
        }
        val ratio = computeTransparentBorderRatio(padded, w, h)
        assertTrue(ratio > 0.9f)
        assertEquals(0.06f, computeAdaptiveInsetFraction(true, true, ratio), 0.001f)
        assertEquals(0f, computeAdaptiveInsetFraction(false, true, ratio), 0.001f)

        val normalizedCfg = IconRenderConfig(shape = IconShape.Squircle, adaptiveNormalizeIcons = true)
        val rawCfg = IconRenderConfig(shape = IconShape.Squircle, adaptiveNormalizeIcons = false)
        assertNotEquals(normalizedCfg.signature, rawCfg.signature)
    }

    @Test
    fun minimalOpenFolderChromeAndGlobalLabelVisibility() {
        assertFalse(shouldShowOpenFolderChrome(showFolderChromeInOpen = false, studioOpen = false, manageAppsOpen = false))
        assertTrue(shouldShowOpenFolderChrome(showFolderChromeInOpen = true, studioOpen = false, manageAppsOpen = false))
        assertTrue(shouldShowOpenFolderChrome(showFolderChromeInOpen = false, studioOpen = true, manageAppsOpen = false))
        assertTrue(shouldShowOpenFolderChrome(showFolderChromeInOpen = false, studioOpen = false, manageAppsOpen = true))

        assertTrue(resolveFolderOpenLabelsVisible(folderShowLabelsInOpen = null, hideAllLabels = false))
        assertFalse(resolveFolderOpenLabelsVisible(folderShowLabelsInOpen = true, hideAllLabels = true))
        assertFalse(resolveFolderOpenLabelsVisible(folderShowLabelsInOpen = false, hideAllLabels = false))
    }

    @Test
    fun dockVisibilityAndAlphaScalingRespectAllModes() {
        assertFalse(shouldRenderDockRow(DockStyle.Hidden))
        assertTrue(shouldRenderDockRow(DockStyle.Glass))
        assertTrue(shouldRenderDockRow(DockStyle.Dark))
        assertTrue(shouldRenderDockRow(DockStyle.Transparent))
        assertTrue(shouldRenderDockRow(DockStyle.Pill))

        assertEquals(0f, resolveDockSurfaceAlpha(DockStyle.Transparent, 0), 0.001f)
        assertEquals(1f, resolveDockSurfaceAlpha(DockStyle.Transparent, 100), 0.001f)
        assertEquals(0.5f, resolveDockSurfaceAlpha(DockStyle.Transparent, 50), 0.001f)
        assertEquals(0f, resolveDockSurfaceAlpha(DockStyle.Hidden, 100), 0.001f)
    }

    @Test
    fun splitSwipeDownClassifiesLeftMidpointRightAndRejectsHorizontal() {
        assertEquals(true, classifySplitSwipeDown(startX = 100f, containerWidth = 1000f, totalDx = 10f, totalDy = 80f))
        assertEquals(false, classifySplitSwipeDown(startX = 500f, containerWidth = 1000f, totalDx = 10f, totalDy = 80f))
        assertEquals(false, classifySplitSwipeDown(startX = 900f, containerWidth = 1000f, totalDx = 10f, totalDy = 80f))
        assertNull(classifySplitSwipeDown(startX = 100f, containerWidth = 1000f, totalDx = 90f, totalDy = 70f))
        assertNull(classifySplitSwipeDown(startX = 100f, containerWidth = 1000f, totalDx = 0f, totalDy = 30f))
    }

    @Test
    fun externalDragHitTestMapsCellsAndDetectsEdges() {
        val bounds = AnchorRect(left = 0f, top = 100f, right = 400f, bottom = 600f)
        val (centerCell, centerEdge) = hitTestExternalDragCell(Offset(200f, 350f), bounds, cols = 4, rows = 5, edgePx = 28f)
        assertEquals(2 to 2, centerCell)
        assertEquals(0, centerEdge)

        val (leftCell, leftEdge) = hitTestExternalDragCell(Offset(10f, 110f), bounds, cols = 4, rows = 5, edgePx = 28f)
        assertEquals(0 to 0, leftCell)
        assertEquals(-1, leftEdge)

        val (rightCell, rightEdge) = hitTestExternalDragCell(Offset(390f, 590f), bounds, cols = 4, rows = 5, edgePx = 28f)
        assertEquals(3 to 4, rightCell)
        assertEquals(1, rightEdge)

        val (outsideCell, outsideEdge) = hitTestExternalDragCell(Offset(200f, 10f), bounds, cols = 4, rows = 5, edgePx = 28f)
        assertNull(outsideCell)
        assertEquals(0, outsideEdge)
    }

    @Test
    fun controlPanelTilesToggleAndReorderSafely() {
        val initial = listOf("torch", "wifi", "lock")
        val added = toggleControlPanelTile(initial, "restart")
        assertEquals(listOf("torch", "wifi", "lock", "restart"), added)

        val removed = toggleControlPanelTile(added, "wifi")
        assertEquals(listOf("torch", "lock", "restart"), removed)

        // Cannot remove the last remaining tile
        assertEquals(listOf("torch"), toggleControlPanelTile(listOf("torch"), "torch"))

        // Reorder left/right with clamping
        assertEquals(listOf("lock", "torch", "restart"), moveControlPanelTile(removed, "lock", -1))
        assertEquals(listOf("torch", "restart", "lock"), moveControlPanelTile(removed, "lock", 5))
    }
}
