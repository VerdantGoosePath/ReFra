package com.dot.gallery.app.presentation.common.components

import com.dot.gallery.core.presentation.components.justifiedMosaicRowSizes
import com.dot.gallery.core.presentation.components.justifiedMosaicGeometry
import com.dot.gallery.core.presentation.components.mosaicLayoutRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JustifiedMosaicLayoutTest {
    @Test fun everyItemAppearsOnceAndPlanIsDeterministic() {
        val ratios = List(2003) { listOf(0.56f, 1.78f, 1f, 0.75f, 3.5f, 0.4f)[it % 6] }
        for (columns in 3..6) {
            val sizes = justifiedMosaicRowSizes(ratios, columns)
            assertEquals(ratios.size, sizes.sum())
            assertTrue(sizes.all { it in 1..columns * 3 })
            assertEquals(sizes, justifiedMosaicRowSizes(ratios, columns))
        }
    }

    @Test fun balancedTailDoesNotLeaveAnOrphan() {
        val sizes = justifiedMosaicRowSizes(List(9) { 1f }, 4)
        assertEquals(9, sizes.sum())
        assertTrue(sizes.all { it >= 3 })
    }

    @Test fun fullRowsFillEveryPixelAndHitTheCorrectCell() {
        val geometry = justifiedMosaicGeometry(1081, 3, listOf(0.75f, 1.5f, 1f, 2f), 4)
        assertEquals(0, geometry.start)
        assertEquals(1081, geometry.widths.sum() + geometry.gap * 3)
        var x = geometry.start
        geometry.widths.forEachIndexed { i, width ->
            assertEquals(i, geometry.cellAt(x + width / 2f))
            x += width + geometry.gap
        }
    }

    @Test fun narrowOrphanIsStartAlignedWithoutExcessiveHeight() {
        val geometry = justifiedMosaicGeometry(1000, 3, listOf(0.2f), 4)
        assertEquals(606, geometry.height)
        assertEquals(300, geometry.widths.single())
        assertEquals(0, geometry.start)
        assertEquals(0, geometry.cellAt(100f))
        assertEquals(null, geometry.cellAt(300f))
    }

    @Test fun additionalZoomLevelsIncreaseSinglePortraitSize() {
        val heights = (3 downTo 0).map { justifiedMosaicGeometry(1000, 1, listOf(0.4f), it).height }
        assertTrue(heights.zipWithNext().all { (a, b) -> a < b })
        assertTrue(justifiedMosaicRowSizes(List(10) { 1f }, 0).all { it == 1 })
    }

    @Test fun extremelyNarrowRowsStillHaveUsableThumbnailWidths() {
        val ratios = List(12) { 0.12f }
        for (columns in 0..6) {
            var start = 0
            for (size in justifiedMosaicRowSizes(ratios, columns)) {
                val geometry = justifiedMosaicGeometry(1000, 3, ratios.subList(start, start + size), columns)
                assertTrue(geometry.widths.all { it >= 260 })
                assertTrue(geometry.height >= 180)
                start += size
            }
            assertEquals(ratios.size, start)
        }
    }

    @Test fun portraitScreenshotRowsNeverPackFourOrMoreAtAnyZoom() {
        for (ratio in listOf(0.40f, 0.44f, 0.56f, 0.75f)) {
            val ratios = List(51) { ratio }
            for (zoom in 0..6) {
                val rows = justifiedMosaicRowSizes(ratios, zoom)
                assertEquals(ratios.size, rows.sum())
                assertTrue(rows.all { it <= 3 })
                for (count in rows) {
                    val geometry = justifiedMosaicGeometry(1000, 1, List(count) { ratio }, zoom)
                    assertTrue(geometry.widths.all { it >= 258 })
                }
            }
        }
    }

    @Test fun invalidAndExtremeRatiosHaveSafeGeometry() {
        assertEquals(1f, mosaicLayoutRatio(Float.NaN), 0f)
        assertEquals(1f, mosaicLayoutRatio(0f), 0f)
        assertEquals(1f, mosaicLayoutRatio(Float.POSITIVE_INFINITY), 0f)
        assertEquals(8f, mosaicLayoutRatio(100f), 0f)
        assertTrue(justifiedMosaicRowSizes(emptyList(), 4).isEmpty())
        assertEquals(listOf(1), justifiedMosaicRowSizes(listOf(0.1f), 4))
    }
}


