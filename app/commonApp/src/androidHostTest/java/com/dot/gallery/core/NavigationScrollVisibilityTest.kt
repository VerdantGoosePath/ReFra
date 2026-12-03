package com.dot.gallery.core

import com.dot.gallery.core.presentation.components.navigationHiddenAfterScroll
import com.dot.gallery.core.presentation.components.navigationHiddenForScroll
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
}
