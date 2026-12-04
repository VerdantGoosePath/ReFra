package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot

/**
 * A nested grid inside a media grid. The outer pinch recognizer latches this target
 * when both pointers begin over it; the outer grid never changes its zoom for that
 * gesture. Coordinates are updated by layout, not by per-cell composition.
 */
class GridPinchRegion {
    var coordinates: LayoutCoordinates? = null
    var scale by mutableFloatStateOf(1f)
    var onCommit: (Float) -> Unit = {}

    fun contains(rootPoint: Offset): Boolean {
        val layout = coordinates ?: return false
        return layout.isAttached && layout.boundsInRoot().contains(rootPoint)
    }
}
