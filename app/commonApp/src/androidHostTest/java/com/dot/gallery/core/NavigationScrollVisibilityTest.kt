package com.dot.gallery.core

import com.dot.gallery.core.presentation.components.navigationHiddenAfterScroll
import com.dot.gallery.core.presentation.components.navigationHiddenForScroll
import com.dot.gallery.core.presentation.components.GalleryScrollCollapse
import com.dot.gallery.core.presentation.components.scrollSnapThresholdDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationScrollVisibilityTest {
    @Test
    fun defaultModeHidesOnlyWhileScrolling() {
        assertTrue(navigationHiddenForScroll(true, true, true, false))
        assertFalse(navigationHiddenForScroll(true, true, false, true))
    }

    @Test
    fun directionalModeStaysHiddenUntilReverseScroll() {
        val hidden = navigationHiddenAfterScroll(false, -12f, 0f, true)
        assertTrue(hidden)
        assertTrue(navigationHiddenForScroll(true, false, false, hidden))
        assertTrue(navigationHiddenAfterScroll(hidden, 0f, 0f, false))
        assertFalse(navigationHiddenAfterScroll(hidden, 12f, 0f, true))
        assertFalse(navigationHiddenAfterScroll(hidden, 0f, 12f, true))
    }

    @Test
    fun parentSettingOverridesBothModes() {
        assertFalse(navigationHiddenForScroll(false, true, true, true))
        assertFalse(navigationHiddenForScroll(false, false, true, true))
    }
    @Test
    fun mediumSnapAccumulatesDistanceAndRejectsTinyReversals() {
        val state = GalleryScrollCollapse()
        state.scroll(-6f, true, 12f, 80f)
        assertEquals(0f, state.progress.floatValue, 0.001f)
        state.scroll(-6f, true, 12f, 80f)
        assertEquals(1f, state.progress.floatValue, 0.001f)
        state.scroll(4f, true, 12f, 80f)
        assertEquals(1f, state.progress.floatValue, 0.001f)
        state.scroll(-1f, true, 12f, 80f)
        state.scroll(10f, true, 12f, 80f)
        assertEquals(1f, state.progress.floatValue, 0.001f)
        state.scroll(2f, true, 12f, 80f)
        assertEquals(0f, state.progress.floatValue, 0.001f)
    }

    @Test
    fun continuousModeRetainsPartialPositionAndClamps() {
        val state = GalleryScrollCollapse()
        state.scroll(-20f, false, 12f, 80f)
        assertEquals(0.25f, state.progress.floatValue, 0.001f)
        state.scroll(8f, false, 12f, 80f)
        assertEquals(0.15f, state.progress.floatValue, 0.001f)
        state.scroll(-1000f, false, 12f, 80f)
        assertEquals(1f, state.progress.floatValue, 0.001f)
        state.scroll(1000f, false, 12f, 80f)
        assertEquals(0f, state.progress.floatValue, 0.001f)
    }

    @Test
    fun higherSensitivityNeedsLessTravel() {
        for (i in 0..3) assertTrue(scrollSnapThresholdDp(i) > scrollSnapThresholdDp(i + 1))
    }
}
