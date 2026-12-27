package com.hafif.launcher.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSpanCalculatorTest {

    @Test
    fun usesTargetCellDimensionsWhenProvidedOnApi31Plus() {
        val (sx, sy) = computeWidgetSpan(
            minWidthPx = 999,
            minHeightPx = 999,
            targetCellWidth = 2,
            targetCellHeight = 1,
            density = 3.0f,
            gridCols = 4,
            gridRows = 5,
        )
        assertEquals(2 to 1, sx to sy)
    }

    @Test
    fun convertsMinWidthPxToDpAcrossScreenDensities() {
        // 110dp x 40dp widget -> 2x1 in standard 70dp formula
        val dpW = 110
        val dpH = 40
        for (density in listOf(1.0f, 2.0f, 2.75f, 3.0f, 4.0f)) {
            val (sx, sy) = computeWidgetSpan(
                minWidthPx = (dpW * density).toInt(),
                minHeightPx = (dpH * density).toInt(),
                targetCellWidth = 0,
                targetCellHeight = 0,
                density = density,
                gridCols = 4,
                gridRows = 5,
            )
            assertEquals("density=$density should keep 2x1", 2 to 1, sx to sy)
        }
    }

    @Test
    fun usesMeasuredWorkspaceCellSizeDpWhenAvailable() {
        // 220dp widget on 88dp-wide cell -> ceil(220/88) = 3 cols
        // 90dp widget on 110dp-tall cell -> ceil(90/110) = 1 row
        val (sx, sy) = computeWidgetSpan(
            minWidthPx = (220f * 2.75f).toInt(),
            minHeightPx = (90f * 2.75f).toInt(),
            targetCellWidth = 0,
            targetCellHeight = 0,
            density = 2.75f,
            gridCols = 4,
            gridRows = 5,
            cellWidthDp = 88f,
            cellHeightDp = 110f,
        )
        assertEquals(3 to 1, sx to sy)
    }

    @Test
    fun clampsSpanWithinGridBoundsAndGuardsInvalidDensity() {
        val (sx, sy) = computeWidgetSpan(
            minWidthPx = 4000,
            minHeightPx = 4000,
            targetCellWidth = 8,
            targetCellHeight = 10,
            density = 0f,
            gridCols = 4,
            gridRows = 5,
        )
        assertEquals(4 to 5, sx to sy)
    }
}
