package com.dot.gallery.app.presentation.mediaview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ViewerSwipeOrderTest {
    private val source = (1L..8L).toList()
    private val ratios = mapOf(1L to 0.6f, 2L to 1.6f, 3L to 0.8f, 4L to 1.4f,
        5L to 1f, 6L to 0.5f, 7L to 2f)

    @Test fun orientationPartitionPreservesSortWithinBothGroups() {
        val portrait = buildViewerSwipeOrder(source, ViewerSwipeOrder.PORTRAIT_FIRST, ratios = ratios) { it }
        val landscape = buildViewerSwipeOrder(source, ViewerSwipeOrder.LANDSCAPE_FIRST, ratios = ratios) { it }
        assertEquals(listOf(1L, 3L, 6L, 2L, 4L, 5L, 7L, 8L), portrait)
        assertEquals(listOf(2L, 4L, 5L, 7L, 1L, 3L, 6L, 8L), landscape)
        assertEquals(2, portrait.indexOf(6L))
        assertEquals(1, landscape.indexOf(4L))
        assertEquals(source, buildViewerSwipeOrder(source, ViewerSwipeOrder.ORIGINAL) { it })
    }

    @Test fun shuffleIsStableBijectiveAndRestoresOriginalOrder() {
        val seed = 95L
        val shuffled = buildViewerSwipeOrder(source, ViewerSwipeOrder.SHUFFLED, seed) { it }
        assertNotEquals(source, shuffled)
        assertEquals(source.toSet(), shuffled.toSet())
        assertEquals(source.size, shuffled.size)
        assertEquals(shuffled, buildViewerSwipeOrder(source, ViewerSwipeOrder.SHUFFLED, seed) { it })
        assertEquals(shuffled.filter { it != 4L },
            buildViewerSwipeOrder(source.filter { it != 4L }, ViewerSwipeOrder.SHUFFLED, seed) { it })
        assertEquals(source, buildViewerSwipeOrder(source, ViewerSwipeOrder.ORIGINAL) { it })
    }
}
