package com.dot.gallery.app.presentation.common.components

import com.dot.gallery.core.presentation.components.justifiedMosaicRowSizes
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

    @Test fun invalidAndExtremeRatiosHaveSafeGeometry() {
        assertEquals(1f, mosaicLayoutRatio(Float.NaN), 0f)
        assertEquals(1f, mosaicLayoutRatio(0f), 0f)
        assertEquals(1f, mosaicLayoutRatio(Float.POSITIVE_INFINITY), 0f)
        assertEquals(8f, mosaicLayoutRatio(100f), 0f)
        assertTrue(justifiedMosaicRowSizes(emptyList(), 4).isEmpty())
        assertEquals(listOf(1), justifiedMosaicRowSizes(listOf(0.1f), 4))
    }
}
