package com.dot.gallery.core.presentation.util

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.dot.gallery.core.presentation.components.justifiedMosaicGeometry
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toIntRect
import com.dot.gallery.domain.model.isHeaderKey
import com.dot.gallery.domain.model.isIgnoredKey



private val String?.mediaIdFromKey: Long?
    get() = this?.let {
        if (isHeaderKey || isIgnoredKey) null
        else if (it.startsWith("{")) removePrefix("{").substringBefore(",").toLongOrNull()
        else removePrefix("media_").substringBefore("_").toLongOrNull()
    }

/**
 * [androidx.compose.foundation.lazy.grid.LazyGridItemInfo.offset] is in the grid's *content*
 * coordinate space, which excludes the top content padding
 * (layoutInfo.viewportStartOffset == -beforeContentPadding). The pointer position, however,
 * is in the grid node's space where 0 is the top of the padding region, so we must shift it by
 * the content padding before comparing.
 *
 * The vertical padding is read *live* from [LazyGridState.layoutInfo] (beforeContentPadding)
 * rather than from a value captured once inside pointerInput { }, because the top padding can
 * resolve/animate (window insets, search bar) after the gesture modifier is first composed -
 * a stale captured value was the cause of hits landing on the wrong row.
 */
private fun LazyGridState.contentPointAt(raw: Offset, padL: Float): Offset =
    raw - Offset(padL, layoutInfo.beforeContentPadding.toFloat())

private fun LazyGridState.hitKeyAt(raw: Offset, padL: Float): String? {
    val point = contentPointAt(raw, padL).round()
    return layoutInfo.visibleItemsInfo
        .find { info -> info.size.toIntRect().contains(point - info.offset) }
        ?.key as? String
}

private data class HitInfo(val key: String, val normalizedX: Float, val normalizedY: Float, val width: Int)

private fun LazyGridState.hitInfoAt(raw: Offset, padL: Float): HitInfo? {
    val contentOffset = contentPointAt(raw, padL)
    val point = contentOffset.round()
    val info = layoutInfo.visibleItemsInfo
        .find { it.size.toIntRect().contains(point - it.offset) }
        ?: return null
    val key = info.key as? String ?: return null
    val rel = contentOffset - Offset(info.offset.x.toFloat(), info.offset.y.toFloat())
    return HitInfo(
        key = key,
        normalizedX = (rel.x / info.size.width).coerceIn(0f, 1f),
        normalizedY = (rel.y / info.size.height).coerceIn(0f, 1f),
        width = info.size.width,
    )
}

private fun resolveHitIds(
    hit: HitInfo,
    allIds: List<Long>
): List<Long> = when {
    hit.key.startsWith("mosaic_pair_") && allIds.size == 2 ->
        listOf(if (hit.normalizedY < 0.5f) allIds[0] else allIds[1])
    hit.key.startsWith("mosaic_quad_") && allIds.size == 4 -> {
        val col = if (hit.normalizedX < 0.5f) 0 else 1
        val row = if (hit.normalizedY < 0.5f) 0 else 1
        listOf(allIds[row * 2 + col])
    }
    else -> allIds
}

fun Modifier.mosaicGridDragHandler(
    lazyGridState: LazyGridState,
    haptics: HapticFeedback,
    selectedIds: State<Set<Long>>,
    updateSelectedIds: (Set<Long>) -> Unit,
    autoScrollSpeed: MutableState<Float>,
    autoScrollThreshold: Float,
    scrollGestureActive: MutableState<Boolean>,
    layoutDirection: LayoutDirection,
    contentPadding: PaddingValues,
    orderedGridKeys: List<String>,
    gridKeyToMediaIds: Map<String, List<Long>>,
    justifiedRowRatios: Map<String, List<Float>> = emptyMap(),
    justifiedColumns: Int = 4,
    justifiedSpacing: Dp = 1.dp,
) = pointerInput(orderedGridKeys, gridKeyToMediaIds, justifiedRowRatios, justifiedColumns, justifiedSpacing) {
    val padL = contentPadding.calculateLeftPadding(layoutDirection).toPx()

    var initialIndex: Int? = null
    var currentIndex: Int? = null
    var initialSelection = emptySet<Long>()
    val orderedIds = if (justifiedRowRatios.isNotEmpty()) orderedGridKeys.flatMap { gridKeyToMediaIds[it].orEmpty() }
        else emptyList()
    val idIndexes = orderedIds.withIndex().associate { it.value to it.index }
    fun rowIndexAt(raw: Offset): Int? {
        val hit = lazyGridState.hitInfoAt(raw, padL) ?: return null
        val ratios = justifiedRowRatios[hit.key] ?: return null
        val geometry = justifiedMosaicGeometry(hit.width, justifiedSpacing.roundToPx(), ratios, justifiedColumns)
        val x = if (layoutDirection == LayoutDirection.Rtl) (1f - hit.normalizedX) * hit.width - 1f
            else hit.normalizedX * hit.width
        val cell = geometry.cellAt(x) ?: return null
        return gridKeyToMediaIds[hit.key]?.getOrNull(cell)?.let { idIndexes[it] }
    }

    detectDragGesturesAfterLongPress(
        onDragStart = { raw ->
            scrollGestureActive.value = true
            if (justifiedRowRatios.isNotEmpty()) {
                rowIndexAt(raw)?.let { idx ->
                    initialSelection = selectedIds.value
                    val id = orderedIds[idx]
                    if (id !in initialSelection) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        updateSelectedIds(initialSelection + id)
                    }
                    initialIndex = idx
                    currentIndex = idx
                }
            } else lazyGridState.hitInfoAt(raw, padL)?.let { hit ->
                val idx = orderedGridKeys.indexOf(hit.key)
                val allIds = gridKeyToMediaIds[hit.key] ?: emptyList()
                if (idx >= 0 && allIds.isNotEmpty()) {
                    val hitIds = resolveHitIds(hit, allIds).toSet()
                    if (!selectedIds.value.containsAll(hitIds)) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        updateSelectedIds(selectedIds.value + hitIds)
                    }
                    initialIndex = idx
                    currentIndex = idx
                }
            }
        },
        onDragCancel = {
            scrollGestureActive.value = false
            initialIndex = null
            autoScrollSpeed.value = 0f
        },
        onDragEnd = {
            scrollGestureActive.value = false
            initialIndex = null
            autoScrollSpeed.value = 0f
        },
        onDrag = { change, _ ->
            val raw = change.position
            if (initialIndex != null) {
                val distB = lazyGridState.layoutInfo.viewportSize.height - raw.y
                val distT = raw.y
                autoScrollSpeed.value = when {
                    distB < autoScrollThreshold -> autoScrollThreshold - distB
                    distT < autoScrollThreshold -> -(autoScrollThreshold - distT)
                    else -> 0f
                }

                if (justifiedRowRatios.isNotEmpty()) {
                    rowIndexAt(raw)?.let { idx ->
                        if (idx != currentIndex) {
                            val start = initialIndex!!
                            val range = minOf(start, idx)..maxOf(start, idx)
                            updateSelectedIds(initialSelection + orderedIds.subList(range.first, range.last + 1))
                            currentIndex = idx
                        }
                    }
                } else lazyGridState.hitKeyAt(raw, padL)?.let { key ->
                    val newIdx = orderedGridKeys.indexOf(key)
                    if (newIdx >= 0 && newIdx != currentIndex) {
                        val start = initialIndex!!
                        val oldEnd = currentIndex!!
                        val oldRange = if (oldEnd >= start) start..oldEnd else oldEnd..start
                        val newRange = if (newIdx >= start) start..newIdx else newIdx..start

                        val oldIds = oldRange.flatMapTo(mutableSetOf()) {
                            gridKeyToMediaIds[orderedGridKeys.getOrNull(it)] ?: emptyList()
                        }
                        val newIds = newRange.flatMapTo(mutableSetOf()) {
                            gridKeyToMediaIds[orderedGridKeys.getOrNull(it)] ?: emptyList()
                        }

                        updateSelectedIds(selectedIds.value - oldIds + newIds)
                        currentIndex = newIdx
                    }
                }
            }
        },
    )
}

fun Modifier.photoGridDragHandler(
    lazyGridState: LazyGridState,
    haptics: HapticFeedback,
    selectedIds: State<Set<Long>>,
    updateSelectedIds: (Set<Long>) -> Unit,
    autoScrollSpeed: MutableState<Float>,
    autoScrollThreshold: Float,
    scrollGestureActive: MutableState<Boolean>,
    layoutDirection: LayoutDirection,
    contentPadding: PaddingValues,
    allKeys: List<String>
) = pointerInput(allKeys) {
    // pre-compute the corresponding IDs
    val mediaIdsInOrder = allKeys.mapNotNull { it.mediaIdFromKey }

    val padL = contentPadding.calculateLeftPadding(layoutDirection).toPx()

    var initialMediaIndex: Int? = null
    var currentMediaIndex: Int? = null

    detectDragGesturesAfterLongPress(
        onDragStart = { raw ->
            scrollGestureActive.value = true
            lazyGridState.hitKeyAt(raw, padL)?.let { key ->
                val idx = allKeys.indexOf(key)
                val id = key.mediaIdFromKey
                if (idx >= 0 && id != null) {
                    if (id !in selectedIds.value) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        updateSelectedIds(selectedIds.value + id)
                    }
                    initialMediaIndex = idx
                    currentMediaIndex = idx
                }
            }
        },
        onDragCancel = {
            scrollGestureActive.value = false
            initialMediaIndex = null
            autoScrollSpeed.value = 0f
        },
        onDragEnd = {
            scrollGestureActive.value = false
            initialMediaIndex = null
            autoScrollSpeed.value = 0f
        },
        onDrag = { change, _ ->
            val raw = change.position
            if (initialMediaIndex != null) {
                val distB = lazyGridState.layoutInfo.viewportSize.height - raw.y
                val distT = raw.y
                autoScrollSpeed.value = when {
                    distB < autoScrollThreshold -> autoScrollThreshold - distB
                    distT < autoScrollThreshold -> -(autoScrollThreshold - distT)
                    else -> 0f
                }

                lazyGridState.hitKeyAt(raw, padL)?.let { key ->
                    val newIdx = allKeys.indexOf(key)
                    if (newIdx >= 0 && newIdx != currentMediaIndex) {
                        val start = initialMediaIndex!!
                        val oldEnd = currentMediaIndex!!
                        val oldRange = if (oldEnd >= start) start..oldEnd else oldEnd..start
                        val newRange = if (newIdx >= start) start..newIdx else newIdx..start

                        // map to real IDs
                        val oldIds = oldRange.mapNotNull { mediaIdsInOrder.getOrNull(it) }.toSet()
                        val newIds = newRange.mapNotNull { mediaIdsInOrder.getOrNull(it) }.toSet()

                        // subtract oldRange, add newRange
                        updateSelectedIds(selectedIds.value - oldIds + newIds)
                        currentMediaIndex = newIdx
                    }
                }
            }
        },
    )
}