package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.abs

/** One route-scoped directional state, shared by the bottom navigation and top chrome. */
val LocalGalleryDirectionalScrollHidden = compositionLocalOf<State<Boolean>?> { null }
val LocalGalleryTopBarScrollProgress = compositionLocalOf<State<Float>?> { null }

/** Distance in dp needed to reverse a fully snapped bar. High matches the former immediate response. */
fun scrollSnapThresholdDp(sensitivity: Int): Float = when (sensitivity.coerceIn(0, 4)) {
    0 -> 48f
    1 -> 24f
    2 -> 12f
    3 -> 0.5f
    else -> 0.1f
}

/**
 * Accumulates real consumed scroll, rather than reacting to every tiny reversal or every fling.
 * Continuous mode never snaps on release and has no sensitivity threshold.
 */
@Stable
class GalleryScrollCollapse {
    val progress = mutableFloatStateOf(0f)
    private var pending = 0f

    fun reset() {
        pending = 0f
        progress.floatValue = 0f
    }

    fun scroll(deltaY: Float, snap: Boolean, thresholdPx: Float, travelPx: Float) {
        if (!deltaY.isFinite() || deltaY == 0f) return
        val current = progress.floatValue
        if (!snap) {
            pending = 0f
            progress.floatValue = (current - deltaY / travelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            return
        }
        // A direction matching the settled state is not a reversal; don't let it accumulate.
        val hiding = deltaY < 0f
        if ((hiding && current == 1f) || (!hiding && current == 0f)) {
            pending = 0f
            return
        }
        if (pending != 0f && (pending < 0f) != hiding) pending = 0f
        pending += deltaY
        if (abs(pending) >= thresholdPx.coerceAtLeast(0.1f)) {
            progress.floatValue = if (hiding) 1f else 0f
            pending = 0f
        }
    }
}

@Composable
fun galleryTopBarHideProgress(autoHide: Boolean, isScrolling: Boolean): Float =
    if (!autoHide) 0f else LocalGalleryTopBarScrollProgress.current?.value
        ?: if (LocalGalleryDirectionalScrollHidden.current?.value ?: isScrolling) 1f else 0f

@Composable
fun galleryTopBarHidden(autoHide: Boolean, isScrolling: Boolean): Boolean =
    galleryTopBarHideProgress(autoHide, isScrolling) >= 1f
